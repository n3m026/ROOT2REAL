# ROOT//TO//REAL — Security Threat Model

**Version:** 0.1 (Phase 0 draft) · Method: assets → trust boundaries → STRIDE per boundary → mitigations → residual risk.
Related: [RTR §15.3](../spec/RTR-SPEC.md) · [VALIDATION.md](../spec/VALIDATION.md) · [08 F\*CK//DISTRACTIONS](08-block-it.md) · [02 SRS SEC/PRIV](02-srs.md)

---

## 1. Assets

| Asset | Why it matters |
|---|---|
| Learning progress, history, XP | Months of the user's effort. Losing it destroys trust. |
| Journal entries and attachments | May contain sensitive material: lab screenshots, logs, notes about work or employers. |
| Accessibility privilege | A powerful capability. If abused, it could observe app usage. |
| Usage access (screen time) | Android's record of which apps were open and when. Reveals habits if it leaked. |
| Device usability and safety | F\*CK//DISTRACTIONS must never prevent emergency calls or normal device control. |
| The user's trust in claims | "Offline", "no tracking", "only reads package names" must be verifiably true. |
| Release signing key / package identity | Needed to ship updates and for Android developer verification. Loss is unrecoverable. |

## 2. Adversaries and accidents

| Actor | Capability |
|---|---|
| Malicious or sloppy roadmap author | Crafts RTR files shared online, or an AI tool produces a broken one. |
| Other apps on the device | Send intents, query exported components, read shared storage. |
| Someone with brief physical access | Reads the unlocked screen or the widget. |
| Supply-chain attacker | Compromises a dependency or the build pipeline. |
| The user against themselves | Tries to farm XP, or gets locked out by their own settings. |
| Platform behaviour | OEM killing services, migrations failing, storage full. |

## 3. Data flow and trust boundaries

```mermaid
flowchart LR
    subgraph EXT["Untrusted"]
        FILE["RTR files and fragments"]
        ARCH["Progress archives (.rtrp.zip)"]
        PICK["Picked attachments"]
        APPS["Other apps"]
    end
    subgraph APPBOUND["App sandbox (trusted)"]
        IMP["Import pipeline"]
        RES["Restore pipeline"]
        ATT["Attachment intake"]
        CORE["Engines + database"]
        A11Y["Accessibility service"]
        WID["Widget + notifications"]
    end
    subgraph SYS["Android system"]
        OS["System server, launcher, Settings"]
    end
    FILE -->|TB1 parse and validate| IMP
    ARCH -->|TB2 verify and validate| RES
    PICK -->|TB3 type and size checks| ATT
    APPS -->|TB4 intents to exported components| CORE
    OS -->|TB5 window-state events| A11Y
    WID -->|TB6 PendingIntents and RemoteViews| OS
    IMP --> CORE
    RES --> CORE
    ATT --> CORE
    A11Y --> CORE
```

## 4. STRIDE analysis

### TB1 — RTR import (highest exposure)

| Threat | Example | Mitigation | Test |
|---|---|---|---|
| **DoS** via size | 2 GB file, 10⁶ days | Size checked before reading (20 MiB). Count limits (RTR §17). Streaming reader | Hostile fixtures |
| **DoS** via structure | Nesting 10⁵ levels deep, 10 MB strings | Depth ≤ 32 and string ≤ 20 000 enforced while tokenizing | Hostile fixtures |
| **DoS** via computation | Dependency graph cycles, 20 000-node chains | Iterative cycle detection, O(V+E). No recursion on input depth | Property tests |
| **ReDoS** | Regex answer patterns | RTR 1.0 has **no** regex. Validator patterns are fixed and linear | Spec review |
| **Tampering / ambiguity** | Duplicate JSON members, so different parsers see different files | Duplicate members rejected (E106) | Fixture |
| **Elevation** | Executing content | No eval, scripting, template engine or WebView. RTR Text is rendered with a fixed, small renderer | Code review checklist |
| **Spoofing via links** | `javascript:`, `intent:`, look-alike domains | http/https only. The domain is shown before opening. Never opened automatically | Unit tests |
| **Tracking** | Remote images in text (tracking pixels) | No image rendering, no remote loading, no INTERNET permission | Manifest test |
| **Spoofing via Unicode** | Bidi overrides in titles that disguise content | Bidi controls neutralized when displayed (W382) | Fixture |
| **Abuse of app capabilities** | A roadmap that enables blocking or spams notifications | Roadmaps can't select apps or start enforcement. Notification suggestions need approval and are capped | Integration test |
| **Score manipulation** | XP values of 10⁹ | Clamped (VALIDATION.md §6) | Unit tests |

### TB2 — Progress archive restore

| Threat | Mitigation |
|---|---|
| Zip-slip (`../` entries), absolute paths | Entries are normalized and must stay inside the target directory. Otherwise refused |
| Zip bomb | Per-entry and total uncompressed limits, ratio check. Streaming extraction |
| Forged or corrupted data | Manifest hashes verified. Full validation of the contained roadmaps. Referential checks before replacing anything |
| Silent data replacement | Preview + explicit confirmation. Backup taken before restore |

### TB3 — Attachments

| Threat | Mitigation |
|---|---|
| Disguised file types | The document vault takes any type (students keep .docx LOMs), but the app never parses or previews a vault file: it only stores the bytes and hands them to the app the user chooses to open them with |
| Path tricks in file names | Names are reduced to one safe segment (letters, digits, `._- ()`, at most 80 characters); each file also gets a random id prefix, so names never collide or escape the vault folder |
| Oversized files / storage exhaustion | 25 MiB per file, checked before the file is read. Write errors are shown, not swallowed |
| Image decoder exploits | Vision-board photos: platform decoders only, shrunk on import, no third-party image library |
| Leakage via shared storage | Files are copied to app-private storage (`vault/`). Opening one grants the chosen app read access to that one file only (FileKit's non-exported FileProvider) |
| Loss on uninstall | Vault files are not in JSON backups and go with the app. The vault card and SWIGO's tour say so and offer **Export vault (.zip)** |
| Sensitive metadata (EXIF location) | Location metadata is stripped by default when a photo is imported (setting) |

### TB4 — Exported components and intents

| Threat | Mitigation |
|---|---|
| Other apps launching deep screens with forged extras | Exported: launcher activity, widget receiver, boot/time receivers, accessibility service (bound by the system with its permission). No custom URI scheme. Navigation extras are only accepted from our own explicit PendingIntents (verified by an unguessable per-install token) |
| PendingIntent hijacking | `FLAG_IMMUTABLE`, explicit component on every PendingIntent |
| Broadcast spoofing | Alarm and internal receivers aren't exported. Boot/time receivers ignore extras and only trigger idempotent replanning |
| Leaking data via logs | No personal content in logs. Release builds strip debug logs |

### TB5 — Accessibility service (privilege we hold)

| Threat | Mitigation |
|---|---|
| Over-collection (screen content, keystrokes) | Window content is readable, but only the window list (front app) and, for enabled Reels/Shorts blocks, player view ids in those apps are looked up. No text is read, nothing seen is stored, no network permission |
| Misuse if the app were compromised | No INTERNET permission, so even a compromised app can't send data out. Small, isolated module, reviewed separately |
| Locking the user out (safety) | Protected packages (08 §5). No mode prevents disabling the service or uninstalling. Emergency calls always available |
| Policy violation (misdeclaration) | `isAccessibilityTool = false`. Disclosure and consent per Play policy text |

### TB5b — Usage access (screen time, Android)

| Threat | Mitigation |
|---|---|
| Over-collection | Only app package names and foreground times are read (`UsageStatsManager`), on the phone. One total per day is kept in the private "screen" preferences, plus the baseline; per-app times are shown and then dropped |
| Leaking the usage record | No INTERNET permission. The per-day totals are not in the app's backup file or exports |
| Granted without understanding | The permission can only be switched on by the user in Settings > Usage access, after a plain disclosure screen. Revocable any time from the same screen |

### TB6 — Widget, notifications and the lock screen

| Threat | Mitigation |
|---|---|
| Shoulder surfing (task titles on the home screen or in notifications) | Notification visibility `PRIVATE` (content hidden on a secure lock screen). v1.x setting: "Hide task names on widget" |
| Stale or incorrect info | Logical-date check, dims stale data (09 §3.3) |

### Local data at rest

| Threat | Mitigation |
|---|---|
| Other apps reading the data | App sandbox. Nothing in shared storage except files the user explicitly exports |
| Device theft | Relies on device encryption (on by default on supported Android versions). Optional app lock (biometric) is a v1.x candidate |
| Backup exposure | Decision D10: Android device-to-device transfer allowed. Cloud backup of the database is end-to-end encrypted by Android when a screen lock is set. Attachments are excluded from cloud backup |
| Data loss | Pre-migration and pre-update backups, integrity check, export/restore (04 §7) |

### Build and supply chain

| Threat | Mitigation |
|---|---|
| Malicious dependency update | Minimal dependency set. Gradle dependency verification (checksums), pinned versions, update PRs reviewed by hand |
| Compromised CI | No signing keys in CI for the first releases (local signing). Later: protected environment secrets, required reviews |
| Signing key loss | Offline encrypted backup of the keystore in two places. Developer-verification registration uses this key |
| Reproducibility | Deterministic build settings, so F-Droid-style reproducible builds are possible (decision D2) |

### The user against themselves

| Threat | Mitigation |
|---|---|
| XP farming | Ledger idempotency, caps and rules ([07 §2.2](07-championship-scoring.md)) |
| Clock manipulation | Per-logical-date caps. Closed days are never reopened. Anomalies logged |
| Self-lockout | No mode can block system functions. Iron Mode always has an emergency exit |

## 5. Security requirements checklist (per release)

- [ ] Hostile-fixture suite passes (all of TB1 and TB2).
- [ ] Manifest check: no `INTERNET`, no `QUERY_ALL_PACKAGES`, no `USE_EXACT_ALARM`, exported components match the list in TB4.
- [ ] Every PendingIntent is immutable and explicit (lint rule).
- [ ] The accessibility service config matches 08 §4.2.
- [ ] No `fallbackToDestructiveMigration`.
- [ ] Dependency verification metadata updated and reviewed.
- [ ] Privacy statement in the README and store listing matches the implementation.

## 6. Residual risks (accepted)

| Risk | Why accepted |
|---|---|
| A user can always disable F\*CK//DISTRACTIONS | Required by policy and safety. Communicated honestly |
| Self-reported completion can be false | Unverifiable offline. Mitigated by making cheating pointless |
| Data on a rooted or compromised device can be read | Outside the app's control |
| Notification and widget timing depends on OEMs | Platform reality. Mitigated by catch-up and an explanation |
