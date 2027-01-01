# ROOT//TO//REAL — Notification and Widget Design

**Version:** 0.1 (Phase 0 draft) · **Platform facts verified:** 2026-11-28 (§6) · Related: [02 SRS NOT-*, WID-*](02-srs.md)

---

## 1. Notification kinds

| Kind | Example | Channel (importance) | Trigger | Suppressed when |
|---|---|---|---|---|
| `dailyMission` | "Day 042 / 186 is ready: TCP flags and 5 more" | Daily mission (default) | Scheduled time | Day already complete, or paused |
| `studyReminder` | "Your networking session is scheduled" | Study reminders (default) | Scheduled time, only on days the linked routine occurs | Linked routine done |
| `reciteReminder` | "Your Daily Recite is waiting (20 cards)" | Recall (default) | Scheduled time | Recite done, or nothing due |
| `focusPrompt` | "Time for a focused study session" | Focus (default) | Scheduled time | A session is running, or today's focus target is met |
| `focusOngoing` | "Focus: 23:41 left · 5 apps blocked" | Focus session (low, ongoing) | Session running | — |
| `focusComplete` | "Session complete · +10 XP" | Focus session (default) | End alarm | — |
| `milestone` | "Milestone: Foundations complete" | Achievements (default) | Event, immediately after commit | Quiet hours (deferred to the end of quiet hours) |
| `deadline` | "Exam registration closes in 7 days" | Deadlines (high) | `remindDaysBefore` at the mission time | Deadline task completed |
| `dailySummary` | "Today's progress: 82 %" | Summary (low) | Scheduled time | Nothing happened today, or the user turned it off |

Every channel is visible in system settings, so the user stays in control. The app never uses full-screen intents or alarm-style sounds.

## 2. Scheduling

### 2.1 Design

```mermaid
flowchart TD
    subgraph PURE["Domain (pure)"]
        PL["NotificationPlanner: schedules + mission state + quiet hours + cap + log → next due events"]
    end
    subgraph PLAT["Platform"]
        AS["AlarmScheduler: one alarm for the earliest event, plus the day-start alarm"]
        RCV["AlarmReceiver"]
        POST["Poster: channel, content, explicit PendingIntent"]
    end
    TRIG["Replan triggers: commit signal, app start, boot, package replaced, time set, time-zone changed, exact-alarm permission changed"] --> PL
    PL --> AS
    AS -->|alarm fires| RCV
    RCV --> CL["Run day closing catch-up"]
    CL --> RE["Re-evaluate the event with current state"]
    RE -->|still relevant| LOGW["Insert notification_log row (UNIQUE schedule, date, ref)"]
    LOGW -->|inserted| POST
    LOGW -->|duplicate| SKIP["Do nothing"]
    RE -->|done or quiet or capped| SUP["Log suppressed outcome"]
    POST --> PL
    SUP --> PL
    SKIP --> PL
```

- **Only the next event is armed.** The planner is a pure function. When an alarm fires, the receiver re-checks relevance against the *current* state (re-evaluation), posts at most once (the database-enforced log), then arms the next event. Nothing piles up and nothing is duplicated.
- **Day-start alarm.** A second alarm at the next logical-day boundary (`dayStartsAt`) runs day closing, refreshes the widget and re-plans.
- **Alarm types.** If the user granted *Alarms & reminders* (`canScheduleExactAlarms()`), `setExactAndAllowWhileIdle` is used. Otherwise `setWindow` with a 10-minute window: on time within about 10 minutes, but deferred while the phone is in Doze. Settings explains this and offers the permission ("On-time reminders"). `USE_EXACT_ALARM` is **not** declared: Play reserves it for alarm-clock and calendar apps.
- **Local times.** Schedules are stored as local wall-clock minutes. A trigger instant is recomputed from the current time zone at every replan, so DST shifts and travel are handled. A local time that doesn't exist (DST gap) fires at the first valid minute after it.

### 2.2 Rules that always win over roadmap suggestions

1. **Quiet hours** (default 22:00–06:30, user-editable; suggestions inside them are flagged at activation). Events in quiet hours are dropped, except `milestone` and `deadline`, which are deferred to the end of quiet hours.
2. **Daily cap** (default 6 posts per logical date, not counting the ongoing focus notification). Lower-priority kinds are dropped first: summary, then focus prompt, then study reminder.
3. **Suppress when done** (NOT-05).
4. **At most one post per (schedule, logical date, reference)**, enforced by a UNIQUE index (NOT-03).

### 2.3 Recovery after reboot, updates and clock changes (NOT-06)

On `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED` and `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`:

1. Run day closing catch-up.
2. For each event whose time has passed today without a log row, post it **once** (outcome `recovered`) if it's still within its grace window and still relevant. Otherwise log `dropped_stale`.
3. Re-arm the next alarm and the day-start alarm.

| Kind | Grace window |
|---|---|
| `dailyMission` | until 12:00 local |
| `studyReminder` | 30 min |
| `reciteReminder` | 2 h |
| `focusPrompt` | 15 min |
| `deadline` | until the end of the logical day |
| `dailySummary` | 1 h |

At most two recovered notifications are posted at once. Older ones are dropped.

### 2.4 Permissions (NOT-07)

- `POST_NOTIFICATIONS` (Android 13+) is requested at the end of activation, after a one-sentence explanation of what will be sent. If the user denies it, the app works fully and shows a dismissible hint on Today.
- `SCHEDULE_EXACT_ALARM` is only requested from Settings → Reminders → "On-time reminders", with an explanation.
- `RECEIVE_BOOT_COMPLETED` is a normal permission.

### 2.5 Notification text

Text comes from approved roadmap templates (placeholders only, RTR §13.3) or the app's defaults. Templates never contain links or actions. Each notification has at most two actions. As built (v0.9), the reminder ladder (daily reminder, 20:30, 22:00 last call) offers *Start 5 min*, which opens a 5-minute sprint on the next quest, and *Remind me at 9 pm*, which moves tonight's 20:30 reminder to 21:00. That second action only appears before 21:00 and never on the last call. The monthly Wrapped notification (the 1st, 10:00) is posted only when last month had activity.

## 3. Widget (Jetpack Glance)

### 3.1 Content and sizes

| Size | Content |
|---|---|
| **Small** (2×1 cells) | `DAY 042/186`, progress bar, `4/6`, streak |
| **Medium** (4×2 cells) | Roadmap title, day and phase, progress bar, done/remaining, streak, next task with track and duration, two action targets (Today, Recite) |
| **Large** (4×4, v1.x) | Medium + the full task list (state icons) |
| **No active roadmap** | "No roadmap active", plus a target that opens Import |

The widget uses responsive size mode, so each size adapts within its range. It uses text, shapes and the vector icons the platform supports. **No bitmaps**, which sidesteps the Android 17 RemoteViews bitmap memory budget (WID-06). Dark and light variants follow the system.

### 3.2 Data

`WidgetSnapshot` is a small immutable value: roadmap title, current day, total days, phase, done, total, streak, next task title/track/minutes, logical date, maintenance flag. It is produced by a domain use case from Room. The widget never runs business logic itself.

### 3.3 Update flow

```mermaid
sequenceDiagram
    participant UC as Use case (commit)
    participant WR as WidgetRefresher
    participant GL as Glance widget
    participant DB as Room
    participant AL as Day-start alarm
    participant WM as WorkManager (6 h safety)

    UC->>WR: refresh() after commit
    Note over WR: Debounce 1 s, coalesce bursts
    WR->>GL: updateAll()
    GL->>DB: load WidgetSnapshot
    DB-->>GL: snapshot
    GL-->>GL: render
    AL->>WR: logical day started (after day closing)
    WR->>GL: updateAll()
    WM->>WR: periodic safety refresh
    WR->>GL: updateAll()
```

- `updatePeriodMillis = 0`: no system-driven periodic updates. The day-start alarm is the only time-based trigger that matters. The 6-hour WorkManager job is a safety net for missed alarms.
- If the snapshot's logical date isn't today when the widget renders (for example, after a missed alarm), it shows the data dimmed, with "Open to refresh", instead of showing a stale day as current.
- Taps use explicit intents with a typed destination (Today, Recite, a task) and immutable PendingIntents (SEC-03).
- v1.0 has no "complete task" action on the widget. Completing work stays a deliberate in-app action, and the widget stays a mirror of state.

## 4. Background work summary

| Work | Mechanism | Why |
|---|---|---|
| Timed notifications | AlarmManager (exact if granted, else 10-min window) | Wall-clock delivery |
| Day start (closing, widget, replan) | AlarmManager, same policy | Wall-clock boundary |
| Focus session end | AlarmManager, same policy | Wall-clock. Enforcement itself ends on time regardless (08 §4.2) |
| Daily maintenance (catch-up, orphan file sweep, backup rotation, replan) | WorkManager periodic, 24 h, idle + battery-not-low | Deferrable |
| Widget safety refresh | WorkManager periodic, 6 h | Deferrable |
| Import, export, update | Coroutines in the foreground with progress | User-initiated, visible |

No foreground service is used, except the optional UsageStats blocking provider (v1.x, 08 §4.3).

## 5. Failure modes

| Failure | Effect | Mitigation |
|---|---|---|
| Alarm deferred by Doze | Reminder late | Exact option, honest explanation, grace windows |
| App force-stopped by the user or an OEM | Alarms cancelled until the next app start | Catch-up on next start, OEM setup tips |
| Device off at reminder time | Missed | Recovery within grace on boot |
| Time-zone change mid-day | Times shift | Replan on change. Stored logical dates are never rewritten |
| Notification permission denied | No notifications | Full function in-app, gentle hint |
| Widget not refreshed | Stale numbers | Logical-date check dims stale data |

## 6. Sources (checked 2026-11-28)

- Android Developers, *Schedule alarms*: https://developer.android.com/develop/background-work/services/alarms/schedule. Inexact alarms are delivered "within one hour of the supplied trigger time, unless any battery-saving restrictions are in effect"; the minimum `setWindow` length is 10 minutes; alarms are cancelled on shutdown.
- Android Developers, *Schedule exact alarms are denied by default* (Android 14): https://developer.android.com/about/versions/14/changes/schedule-exact-alarms
- Android Developers, *Behavior changes: Android 17* (widget RemoteViews bitmap budget, large-screen resizability): https://developer.android.com/about/versions/17/behavior-changes-17
