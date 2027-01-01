# F\*CK//DISTRACTIONS — Focus and App-Blocking Architecture

**Version:** 0.1 (Phase 0 draft) · **Platform facts verified:** 2026-11-28 (sources in §11) · Related: [02 SRS FOC-*](02-srs.md) · [10 Threat model](10-security-threat-model.md)

---

## 1. What is (and isn't) possible

**On an ordinary personal Android phone, an ordinary app can:**

- detect which app comes to the foreground, through an Accessibility service the user turns on, or through Usage access with polling;
- immediately cover a blocked app with a block screen and send the user home;
- keep doing this through process death and reboots, for as long as the user leaves the service enabled.

**It can't, and F\*CK//DISTRACTIONS won't pretend to:**

- stop the user from turning the service off, force-stopping the app or uninstalling it. Google Play forbids preventing users from disabling or uninstalling apps or services through the Accessibility API, except for parental-control and enterprise-management apps. It would also be unsafe.
- lock the whole phone, block system UI, settings, the dialer or emergency calls;
- work while the user's **Advanced Protection Mode** is on. On Android 17, Advanced Protection revokes Accessibility access from apps that aren't real accessibility tools. F\*CK//DISTRACTIONS isn't one, and must never claim to be;
- read what you write or watch. It can see window content (needed for the Reels and Shorts blocks, §4.2), but it only uses the window list to tell which app is in front and, in Instagram and YouTube, looks for the Reels or Shorts player by view id. It reads no text and stores nothing it sees.

**Therefore F\*CK//DISTRACTIONS is a *commitment device*, not a cage.** The strength of each mode comes from friction, pre-commitment and honest consequences (session marked broken, no focus XP), not from making the phone unusable.

## 2. Mechanisms evaluated

| Mechanism | What it gives | Requirements | Verdict |
|---|---|---|---|
| **AccessibilityService** (window-state events) | Instant foreground-app detection (≈ 100–300 ms). Can show an accessibility overlay without the overlay permission, and send the user home with a global action. | User enables it in Settings → Accessibility. On Play: separate in-app prominent disclosure, affirmative consent, Play Console declaration with a video, and a listing note. Sideloaded installs on Android 13+ may need "Allow restricted settings" first. | **Primary provider (MVP).** |
| **UsageStatsManager** (usage events polling) | Foreground detection with 1–2 s latency. | Usage access (special permission) + "Display over other apps" for the block screen + a foreground service (`specialUse`, needs Play justification) while a session runs. Higher battery cost. | **Fallback provider (v1.x)** for users who decline accessibility, or when Advanced Protection blocks it. Needs a device spike. |
| **Do Not Disturb / Modes** (`ACCESS_NOTIFICATION_POLICY`, automatic zen rules) | Silences notifications during focus. Newer Android versions can add device effects such as grayscale to a rule. | User grants notification-policy access. | **Optional assist (v1.x).** Complements blocking, doesn't replace it. Verify device-effect APIs on target versions. |
| **Device owner / managed device** (`setPackagesSuspended`, lock task) | True suspension of apps, kiosk mode. | Provisioning on a factory-reset device with no accounts. Not available to apps on a normal personal phone. | **Not in v1.** Possible future "dedicated study device" mode, documented as research. |
| **Foreground service as a "lock"** | Nothing by itself. It only keeps a process alive. | Type declaration, Play review for `specialUse`. | Only used inside the UsageStats provider. The focus **timer needs no service** (§6). |

## 3. Modes

The modes differ in *how hard it is to get out*, never in *how much of the phone is taken away*.

| | **Normal** | **Strict** | **Iron** |
|---|---|---|---|
| Opening a blocked app | Block screen. "Open anyway" by holding 5 s, logged as a bypass. | Block screen. No bypass. | Block screen. No bypass. |
| Ending the session early | Tap + confirm. | Confirm + choose a reason. The session earns no focus XP. | Only **Emergency exit**: a cooling-off screen (default 3 min, 1–10 configurable), then type a confirmation phrase. Logged. No focus XP. |
| Changing the session while it runs | Anything. Shortening counts as ending early. | Add apps or extend only. | Locked until the end. |
| Changing F\*CK//DISTRACTIONS settings while it runs | Allowed. | Changes apply after the session. | Changes apply after the session. |
| Turning the service off in system Settings | Always possible. Session recorded as *enforcement lost*. | Same. | Same, and the session is marked **Iron broken** in history. |
| Uninstalling or force-stopping the app | Always possible. | Always possible. | Always possible. |
| Phone, emergency calls, system UI, Settings | Never blocked. | Never blocked. | Never blocked. |

**Legitimate ways Iron Mode gets stronger** (v1.x, all user-configured):

- *Pre-commitment*: Iron windows scheduled in advance (e.g. weekdays 06:30–08:30) that start automatically.
- *Accountability*: an exportable focus log showing broken sessions honestly.

The strongest *technical* lock (app suspension) requires device-owner mode on a dedicated device, which is out of scope for a personal phone.

## 4. Enforcement architecture

```mermaid
flowchart TB
    subgraph APP["App process"]
        UC["StartFocusSessionUseCase"] --> REPO[("focus_session, focus_session_app")]
        UC --> CTRL["BlockingController"]
        CTRL --> CAP["CapabilityDetector"]
        CTRL --> SNAP["ActiveSessionSnapshot: blocked packages, end instant, mode"]
        CTRL --> PROV{"Selected provider"}
        PROV --> A11Y["AccessibilityBlockingProvider"]
        PROV --> USAGE["UsageStatsBlockingProvider (v1.x)"]
        PROV --> NONE["TimerOnlyProvider: no enforcement, says so"]
        EVT["Enforcement events: blocked, bypassed, lost"] --> LOG[("block_event, focus_session.end_reason")]
        A11Y --> EVT
        USAGE --> EVT
    end

    subgraph SYS["System-bound components"]
        SVC["BlockItAccessibilityService: front app from the window list, Reels/Shorts player by view id"]
        OVL["Block overlay: accessibility overlay window"]
        FGS["Foreground service specialUse (UsageStats provider only)"]
    end

    A11Y <--> SVC
    SVC --> OVL
    USAGE <--> FGS
    ALARM["End alarm"] --> DONE["Session complete notification + XP"]
    SNAP -.->|cached in memory, refreshed by Flow| SVC
```

### 4.1 Provider contract

```kotlin
interface BlockingProvider {
    val id: ProviderId                                  // ACCESSIBILITY, USAGE_STATS, TIMER_ONLY
    fun capability(): ProviderCapability                // Ready | NeedsSetup(steps) | Unavailable(reason)
    suspend fun start(session: ActiveSessionSnapshot)
    suspend fun stop()
    val events: Flow<EnforcementEvent>                  // Blocked(pkg, at) | Bypassed(pkg, at) | Lost(reason, at)
}
```

`BlockingController` picks the strongest *Ready* provider. If the best available is TimerOnly, it says before the session starts that apps won't be blocked (FOC-02).

### 4.2 Accessibility provider (primary)

Service configuration (FOC-09):

```xml
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged|typeWindowsChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagRetrieveInteractiveWindows|flagReportViewIds"
    android:canRetrieveWindowContent="true"
    android:notificationTimeout="100"
    android:isAccessibilityTool="false"
    android:description="@string/blockit_service_description" />
```

Window content is on for two reasons only:

- **The front app comes from the window list**, not from the package that sent the event. Before, a heads-up notification, the notification shade or a keyboard sent an event from another package and lifted the cover. Now the cover follows the *active* window: it stays while the blocked app is in front, steps aside while system UI (shade, power menu, volume) is active, and comes back when that closes (`typeWindowsChanged`). It never shows over the lock screen, so its emergency button stays reachable.
- **Reels and Shorts blocks.** Instagram Reels and YouTube Shorts live inside the same apps as messages and normal videos, so only the screen can tell them apart. While a block is on, the service also listens to content and scroll events (added at run time), and in those apps only looks up the players' view ids (`Feed` in Focus.kt: `clips_viewer_view_pager`, `reel_recycler` and their older names, taken from other open-source blockers' dumps). A big, visible player means Back, and Home if Back doesn't leave it after three tries. Reels inside Instagram's newer Home ("For you") are left alone, because Back there would close all of Instagram.

Turning a Reels, Shorts or Earn-your-scroll block off waits 3 minutes (a second tap cancels): a commitment, not a lock.

On each window-state event:

1. If there's no active session, or `now ≥ plannedEnd`, ignore. Enforcement stops exactly on time, even if the end alarm is delayed.
2. Read only `event.packageName`. If the package is protected (§5) or not blocked, ignore.
3. Show the **block overlay** (accessibility overlay window): app name, time remaining, *Go home*, *Phone*, and in Normal mode *Open anyway* (hold 5 s).
4. *Go home* calls the global Home action. The overlay hides when a non-blocked package comes to the front.
5. Log a `block_event`, debounced to one per package per 30 s.

The overlay is drawn by the service itself, so no activity is started from the background. That avoids background-activity-launch rules, including the stricter rules for apps targeting Android 17. This must still be verified on an Android 17 device in the Phase 7 spike.

### 4.3 UsageStats provider (v1.x)

During a session it runs a `specialUse` foreground service with an ongoing notification. Every 1 s it queries usage events for an activity resumed since the last poll. Blocked packages get the overlay, shown through "Display over other apps". The latency and battery cost are disclosed during setup. It's only offered when accessibility is unavailable or declined.

## 5. Protected packages (never blockable)

Computed at runtime, and the picker hides them (FOC-03):

- this app;
- the default dialer (dialer role holder) and the system emergency dialer / emergency information apps;
- System UI, Settings, the current launcher(s) and every enabled input method (keyboard);
- the default SMS app. It is protected by default because emergency texts and one-time codes matter; this can be revisited (decision D3).

The picker lists launchable apps through a `<queries>` launcher intent. `QUERY_ALL_PACKAGES` isn't used.

## 6. Session lifecycle and timer

```mermaid
stateDiagram-v2
    state "Pre-flight" as Preflight
    state "Cooling off" as CoolingOff
    state "Ended early" as EndedEarly
    state "Emergency exit" as EmergencyExit
    state "Enforcement lost" as Lost
    [*] --> Configuring
    Configuring --> Preflight : start
    Preflight --> Configuring : setup needed
    Preflight --> Running : provider ready, or timer-only accepted
    Running --> Completed : end instant reached
    Running --> EndedEarly : end early, Normal or Strict
    Running --> CoolingOff : emergency exit, Iron
    CoolingOff --> Running : cancel
    CoolingOff --> EmergencyExit : wait elapsed and phrase typed
    Running --> Lost : service disabled or revoked
    Completed --> Summary
    EndedEarly --> Summary
    EmergencyExit --> Summary
    Lost --> Summary
    Summary --> [*]
```

- **Timer without a service.** The session stores `started_at` and `planned_end_at`. The UI and the ongoing notification (a countdown chronometer) are computed from them. An alarm at `planned_end_at` posts "Session complete" and finalizes XP. If the alarm is delayed, the app finalizes the session the next time it runs. Enforcement still ends on time (§4.2).
- **Reboot.** The boot receiver re-arms the end alarm if the session is still running. The accessibility service reconnects on its own and reloads the snapshot from the database.
- **Enforcement lost.** Detected when the service unbinds or disconnects during a session, or at the next app start (service not enabled while a session is active). The user gets a notification.

## 7. Setup and consent flow

```mermaid
flowchart TD
    A["Open Focus"] --> B["CapabilityDetector"]
    B -->|ready| R["Configure session"]
    B -->|needs setup| D["Prominent disclosure screen (separate, in-app)"]
    D -->|Not now| T["Offer timer-only focus, clearly labelled"]
    D -->|I agree| S["Open system Accessibility settings"]
    S --> C{"Toggle greyed out as restricted setting?"}
    C -->|yes| H["Guide: App info, menu, Allow restricted settings, then back"]
    C -->|no| E["User enables F*CK//DISTRACTIONS service"]
    H --> E
    E --> V["Return to app, verify the service is connected"]
    V -->|connected| R
    V -->|not connected| X["Explain what went wrong, OEM-specific tips"]
    B -->|Advanced Protection on| AP["Explain: Advanced Protection blocks this. Offer usage-access fallback (v1.x) or timer-only"]
```

**Draft disclosure text** (written to satisfy Google Play's disclosure rules even if the app is first distributed outside Play):

> **F\*CK//DISTRACTIONS needs Accessibility access**
> While a focus session is running, F\*CK//DISTRACTIONS uses Android's Accessibility service to see **which app** you open, so it can cover the apps you chose to block.
> It only reads the app's name (for example `com.example.video`). It **doesn't** read what's on your screen, type or tap for you, or record anything outside focus sessions. Nothing leaves your phone: this app has no internet access.
> You can turn it off any time in **Settings → Accessibility**.
> **[ I agree, open settings ]  [ Not now ]**

### 7.1 As built (v0.9): the reward loop

- **Dodges.** Each cover shown and each Reels/Shorts back-out counts once per app per 30 s, in the `focus` preferences (today and all-time). The focus screen opens on that number; the cover shows "Dodge #N today".
- **Going home pays.** "Go home" on a cover gives 2 coins, at most 3 times a day, so backing out is rewarded but can't be farmed.
- **Session counter.** During a session, "distractions blocked" counts only `blocked` events; a Normal-mode hold-to-open is logged as `bypassed` and isn't counted.
- **The win.** A session that reaches zero is celebrated once on the focus screen, also when the end alarm finished it in the background; the "complete" notification opens it.
- **Quitting early** asks once ("Keep going" is the big button) and says what's lost: no focus XP, and the blocked apps open again.

## 8. Privacy commitments

- Processed: the front app's package name, and in Instagram and YouTube only, whether a Reels or Shorts player view id is on screen. Only blocked-attempt events during focus sessions (package, instant, action) are stored; Reels and Shorts blocks store nothing.
- Window content is readable (§4.2), but no text is read, nothing seen is kept, and the only actions are Back and Home. No key events.
- No network permission (D5), so nothing can leave the device.
- The service code is small, isolated in `:platform:blocking`, and open source, so anyone can check these claims.

## 9. OEM and reliability notes

| Risk | Mitigation |
|---|---|
| Aggressive battery managers (Samsung "deep sleeping apps", Xiaomi autostart, etc.) kill or disable services | Setup checklist per manufacturer. The app detects the service isn't connected and tells the user. Documented in the device matrix. |
| The service gets disabled after an app update on some devices | Check on every app start. Notify if a scheduled session is near. |
| Android 17 per-app memory limits | The service holds only a tiny snapshot and doesn't touch the database on each event. |
| Android 17 ignores orientation and resizability restrictions on large screens | The overlay layout is adaptive. |
| Accessibility overlay can't appear over some secure system surfaces | Expected. Those surfaces are protected anyway. |

## 10. Phase 7 device test plan (and an earlier spike)

**Recommendation:** run a **2–3 day feasibility spike during Phase 1** on your own phone. A throwaway app with the service plus the overlay answers the riskiest unknowns before the architecture depends on them:

1. Detection latency and reliability over 50 app switches.
2. Overlay behaviour: covers the app, Home works, nothing system-level is blocked.
3. Survival across process death, reboot, app update and battery-saver mode.
4. Sideload restricted-settings flow on your Android version.
5. Behaviour with Advanced Protection on (expect: revoked) and detection of that state.

Full Phase 7 matrix: Pixel (stock Android 16 and 17), Samsung One UI, Xiaomi HyperOS, and one older device (Android 10–12). Each run is recorded in `docs/testing/device-matrix.md`, with pass/fail per scenario and the observed limits.

## 11. Sources (checked 2026-11-28)

- Google Play Console Help, *Use of the AccessibilityService API*: https://support.google.com/googleplay/android-developer/answer/10964491
- Google Play Policy Center, *Permissions and APIs that Access Sensitive Information*: https://support.google.com/googleplay/android-developer/answer/16585319
- Android Developers, *Behavior changes: Android 17*: https://developer.android.com/about/versions/17/behavior-changes-all and https://developer.android.com/about/versions/17/behavior-changes-17
- Google, *Advanced Protection for Android*: https://support.google.com/android/answer/16339980
- Reporting on the Android 17 Advanced Protection accessibility restriction: The Hacker News (Mar 2026) https://thehackernews.com/2026/03/android-17-blocks-non-accessibility.html · Android Authority https://www.androidauthority.com/android-17-beta-2-advanced-protection-mode-accessibility-apps-3648860
