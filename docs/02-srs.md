# ROOT//TO//REAL — Software Requirements Specification

**Version:** 0.1 (Phase 0 draft) · **Date:** 2026-11-28
Related: [01 PRD](01-prd.md) · [03 Architecture](03-architecture.md) · [RTR spec](../spec/RTR-SPEC.md) · [11 Testing](11-testing-strategy.md)

Each requirement is atomic and testable. **MUST** requirements are needed for v1.0 unless marked *(v1.x)*. Ids are stable: removed requirements are marked *withdrawn*, never renumbered.

---

## 1. Definitions

| Term | Meaning |
|---|---|
| Roadmap | An imported RTR document (all fragments merged). Identified by `roadmap.id`. |
| Version | One imported content version of a roadmap. Immutable once stored. |
| Enrollment | A learner's run through one roadmap: start date, overrides, progress. |
| Logical date | The date an action counts for, using the day boundary (RTR §16.1). |
| Roadmap day | Position in the journey (1…N), resolved per RTR §16.2. |
| Task instance | A task occurrence on a day: a task id, or `routine@day`. |
| Card | One recall direction of a question. |
| Day closing | Deterministic processing of a finished logical date (RTR §16.5). |

## 2. Functional requirements

### 2.1 Import (IMP)

| Id | Requirement |
|---|---|
| IMP-01 | The user MUST be able to select one or more files with the system file picker (no storage permission). |
| IMP-02 | The importer MUST apply the RTR input limits (file size before reading; depth, string length, member duplication while parsing) and refuse violating files with the matching code. |
| IMP-03 | The importer MUST validate per [VALIDATION.md](../spec/VALIDATION.md) and present every finding with severity, plain-language message, item title and location. |
| IMP-04 | The importer MUST support main + fragment packages, report missing fragments by index, and merge them per RTR §3.2. |
| IMP-05 | The importer MUST use lenient mode for newer minor spec versions and list unsupported features before confirmation. |
| IMP-06 | The importer MUST show a preview before storing: title, author, version, duration, tracks, phases, task/routine/question counts, minutes per day (min/avg/max), warnings. |
| IMP-07 | Nothing MUST be written to the database until the user confirms. Storing a version MUST be a single transaction. |
| IMP-08 | The importer MUST store the original file bytes (compressed) alongside the parsed version, for faithful export and re-validation. |
| IMP-09 | The error screen MUST offer "Copy report" producing the repair report (VALIDATION.md §8). |
| IMP-10 | Importing a file whose `roadmap.id` exists MUST start the update flow (VER), with an option to import as a separate roadmap. |
| IMP-11 | Import of a 5 MiB roadmap MUST complete within the budget in §4.1, with visible progress and cancellation. |

### 2.2 Activation (ACT)

| Id | Requirement |
|---|---|
| ACT-01 | Activation MUST let the user set start date, time zone mode (follow device / fixed), day start time, daily minutes, schedule mode and missed-day overrides, prefilled from `settings`. |
| ACT-02 | Activation MUST support joining mid-way ("I'm on day *k*"). Earlier days are recorded as before-enrollment (RTR §16.6). |
| ACT-03 | Activation MUST list roadmap notification suggestions individually. None is scheduled without explicit approval. |
| ACT-04 | v1.0 MUST allow exactly one active enrollment. Other roadmaps can be stored, inactive. *(Decision D4.)* |
| ACT-05 | The user MUST be able to pause and resume an enrollment within `maxPauseDays`, and to abandon or restart it (restart creates a new enrollment; old progress stays in history). |

### 2.3 Daily engine (DAY)

| Id | Requirement |
|---|---|
| DAY-01 | The engine MUST compute the current roadmap day per RTR §16.2 for both schedule modes, including pauses and maintenance. |
| DAY-02 | The engine MUST build the daily mission per RTR §16.3 (carried → day tasks → routines → backlog on buffer days). |
| DAY-03 | Day closing MUST be deterministic, idempotent and catch up all unprocessed logical dates in order (RTR §16.5), independent of background execution. |
| DAY-04 | Carry-forward MUST respect `carryForward`, `maxCarriedTasks`, `maxCarriedMinutes`, `carryExpiresAfterDays` and `backlog` (RTR §6.4). A day's mission MUST never exceed its own tasks plus the caps. |
| DAY-05 | Tasks with unmet dependencies MUST be locked and show which tasks unlock them. |
| DAY-06 | Each closed date MUST produce a day record: status (complete / partial / missed / rest / paused / before-enrollment), required done/total, study minutes, score. |
| DAY-07 | Every recorded action MUST store its UTC instant and its logical date at the time of the action. Later time-zone changes MUST NOT alter stored records. |
| DAY-08 | In sequential mode, the user MUST be able to close the current day explicitly, choosing what happens to unfinished tasks within the policy. |
| DAY-09 | Upcoming milestones (next 14 days) and deadlines (per `remindDaysBefore`) MUST be shown on Today. |
| DAY-10 | When the last day closes, the enrollment MUST enter maintenance mode per RTR §14 and show a completion summary. |

### 2.4 Tasks and learning (TSK)

| Id | Requirement |
|---|---|
| TSK-01 | Tasks MUST support states locked, available, in progress, completed, skipped, carried, missed (and before-enrollment), with transitions per [05-engine-flows.md](05-engine-flows.md) §2. |
| TSK-02 | Completion MUST be enforced per mode: manual, checklist (all items), timer (≥ minMinutes), quiz (score ≥ min), recite (count or all available), journal (linked complete entry). |
| TSK-03 | A completed task MAY be reopened on the same logical date. Reopening MUST reverse its XP through a compensating ledger entry. |
| TSK-04 | Every state change MUST append to the task event log (who/what caused it: user, closing, migration). |
| TSK-05 | The study timer MUST survive process death and reboot, because it's computed from stored start instants. |
| TSK-06 | Manual time entries MUST be flagged as manual in all statistics. |
| TSK-07 | Resources MUST open only on tap, show the destination domain, and accept only http/https. |
| TSK-08 | A backlog screen MUST list backlog tasks with origin day, allowing complete, skip or "move to today". |

### 2.5 Quiz and evaluation (QZ)

| Id | Requirement |
|---|---|
| QZ-01 | The app MUST support question types recall (incl. numeric and reverse), flashcard, mcq (single/multi), truefalse, match, order and cloze per RTR §11. |
| QZ-02 | Evaluation MUST be a pure function of (question definition, effective normalization, response) and follow RTR §11.3 and VALIDATION.md §5 exactly, with no fuzzy matching. |
| QZ-03 | After answering, the app MUST show correct/incorrect, the canonical answer, and the author's explanation if present. |
| QZ-04 | The "I was right" override MUST be available on auto-graded wrong answers, recorded as a separate append-only override record, and shown separately in accuracy statistics. |
| QZ-05 | Modes in v1.0: Daily Recite, Topic Practice, Weak Questions, Speed Round, authored quizzes and assessments. *(v1.x: Random Challenge, Perfect Score Challenge, Championship Challenge.)* |
| QZ-06 | Pool draws MUST use a seeded PRNG, with the seed stored on the session. |
| QZ-07 | Only unlocked questions (RTR §11.1 `unlock`) MUST appear in Daily Recite and pool quizzes. |
| QZ-08 | Assessments MUST enforce `passPercent`, `maxAttempts` and `timeLimitSeconds`. An attempt interrupted by process death resumes or is scored as submitted, never silently discarded. |
| QZ-09 | Every answer attempt MUST be stored, append-only, with response text, result, response time, mode and whether the card was due. |
| QZ-10 | The answer UI MUST respond to input within one frame and show the evaluation in under 100 ms (§4.1). |

### 2.6 Spaced repetition and mastery (SR)

| Id | Requirement |
|---|---|
| SR-01 | Scheduling MUST follow [06-spaced-repetition.md](06-spaced-repetition.md) and be fully deterministic. Replaying a card's attempts MUST reproduce its stored state. |
| SR-02 | Per card the app MUST store: attempts, correct, incorrect, last attempt, next review, last response time, lapses, state and mastery level. |
| SR-03 | Wrong answers MUST shorten the card's next interval. Repeated lapses MUST flag the card as weak. |
| SR-04 | Correct answers on due cards over separate days MUST lengthen intervals, up to `maxIntervalDays`. |
| SR-05 | Mastery MUST require demonstrated performance per 06 §5. A card or topic with no attempts MUST show "Not assessed", never mastered. |
| SR-06 | Topic mastery MUST report coverage (attempted / total cards) alongside the level. |
| SR-07 | Daily Recite MUST respect `questionsPerDay` and `maxNewPerDay` and order cards per RTR §12.3. |

### 2.7 Championship (CH)

| Id | Requirement |
|---|---|
| CH-01 | XP MUST be recorded in an append-only ledger. Rows are never updated or deleted. Corrections are compensating entries. |
| CH-02 | Every award MUST carry a unique source key. A second award for the same source MUST be impossible (database constraint, not just app logic). |
| CH-03 | XP rules MUST follow [07-championship-scoring.md](07-championship-scoring.md) with roadmap settings clamped to VALIDATION.md §6. |
| CH-04 | Level MUST be derived from total XP only. Progress, performance and mastery MUST NOT be derived from XP. |
| CH-05 | Daily, weekly and monthly scores, streak (with freezes), and personal records MUST be computed from stored records and be recomputable. |
| CH-06 | Achievements MUST unlock at most once per scope, with the unlock instant recorded. |

### 2.8 Focus and F\*CK//DISTRACTIONS (FOC)

| Id | Requirement |
|---|---|
| FOC-01 | The user MUST be able to configure duration, blocked apps, mode (Normal / Strict / Iron) and an optional linked task, then start a session. |
| FOC-02 | Before starting, the app MUST show which enforcement provider will be used, its permissions and status, and what it can't do. |
| FOC-03 | The app picker MUST list launchable apps only (no `QUERY_ALL_PACKAGES`), and MUST exclude protected packages (dialer, emergency, system UI, settings, launcher, keyboards, this app). |
| FOC-04 | During a session, opening a blocked app MUST show the block screen within 1 s with the provider active (accessibility provider target ≤ 300 ms). |
| FOC-05 | The session timer MUST be based on stored instants and survive process death and reboot. Completion MUST be signalled by notification even if the app isn't running. |
| FOC-06 | Mode semantics MUST follow [08-block-it.md](08-block-it.md) §3. No mode may prevent disabling the service, uninstalling the app, calling emergency services or using system UI. |
| FOC-07 | Each blocked attempt MUST be logged (package, instant, action), with no other screen content collected. |
| FOC-08 | If enforcement is lost mid-session (service disabled, Advanced Protection), the session MUST be marked accordingly and the user told. |
| FOC-09 | The accessibility service MAY retrieve window content only to find the front app from the window list and, in the apps of an enabled Reels or Shorts block, to find those players by view id. It MUST NOT read text or store anything it sees, and MUST NOT cover the lock screen or system UI. |

### 2.9 Notifications (NOT)

| Id | Requirement |
|---|---|
| NOT-01 | The app MUST support kinds dailyMission, studyReminder, reciteReminder, focusPrompt, milestone, deadline and dailySummary, each in its own channel. |
| NOT-02 | Schedules MUST be expressed in local time and recomputed on boot, app update, time change, time-zone change and exact-alarm permission change. |
| NOT-03 | Each (schedule, logical date, reference) MUST be posted at most once (database-enforced). |
| NOT-04 | Quiet hours and a global daily cap (default 6) MUST always win over roadmap suggestions. |
| NOT-05 | Reminders for work already done MUST be suppressed (e.g. no recite reminder after recite is complete). |
| NOT-06 | Missed notifications (device off or deferred) MUST be recovered at most once, within a per-kind grace window. Stale ones are dropped, never sent in a burst. |
| NOT-07 | Without notification permission, the app MUST work fully and show an in-app hint instead. |
| NOT-08 | Exact alarms MUST be used only when the user has granted them. Otherwise inexact delivery is used and the expected delay is explained in settings. |

### 2.10 Widget (WID)

| Id | Requirement |
|---|---|
| WID-01 | The widget MUST show roadmap title, current day / total, progress, completed and remaining counts, streak and next task, from stored data. |
| WID-02 | The widget MUST update within 5 s of a relevant change while the app is running, and at each logical-day start. |
| WID-03 | Tapping widget areas MUST open Today, Recite or the specific task via explicit intents. |
| WID-04 | Small (2×1) and medium (4×2) sizes MUST be provided, responsive within their range. *(v1.x: large list.)* |
| WID-05 | The widget MUST show a clear state when no roadmap is active. |
| WID-06 | The widget MUST use no bitmaps (Android 17 RemoteViews budget) and no periodic update more frequent than the day-start alarm and a 6-hour safety refresh. |

### 2.11 Journal and projects (JRN)

| Id | Requirement |
|---|---|
| JRN-01 | Entries MUST have universal fields (title, date, notes, status, write-up status, links to task/project) plus template fields. |
| JRN-02 | Built-in templates `rtr.lab`, `rtr.project`, `rtr.reflection` and `rtr.note` MUST exist. Roadmap templates are added on import. |
| JRN-03 | Attachments MUST be selected via the system picker or photo picker, copied into app-private storage, hashed (SHA-256), and limited in size and type (§4.3). |
| JRN-04 | Deleting an enrollment MUST NOT delete journal entries. They're unlinked and kept. |
| JRN-05 | The user MUST be able to create projects that don't come from a roadmap. |

### 2.12 Progress and analytics (PRG)

| Id | Requirement |
|---|---|
| PRG-01 | The dashboard MUST show the measures listed in PRD §8.8, each computed from stored records. |
| PRG-02 | Every displayed number MUST offer a drill-down listing the underlying records. |
| PRG-03 | XP, progress, performance and mastery MUST be visually and verbally distinct and never combined into a single number. |
| PRG-04 | Weak topics MUST be derived from SR state (06 §6) and need a minimum number of attempts. |

### 2.13 Versioning (VER)

| Id | Requirement |
|---|---|
| VER-01 | Updating a roadmap MUST run as a dry run producing a diff (added / removed / changed-significant / changed-minor per item type) before any write. |
| VER-02 | Significantly changed completed tasks MUST require an explicit user decision (keep / reopen), per task or in bulk. |
| VER-03 | The update MUST follow COMPATIBILITY.md §6. All preservation rules are test-covered. |
| VER-04 | Applying an update MUST be atomic and reversible (rollback to the previous version). |
| VER-05 | The app MUST take a database backup before applying an update. |

### 2.14 Export, backup and data control (EXP)

| Id | Requirement |
|---|---|
| EXP-01 | The user MUST be able to export any stored roadmap version as a single merged RTR file. |
| EXP-02 | The user MUST be able to export all personal data as an RTR Progress Archive (JSON + attachments + CSV tables), via the system file picker. |
| EXP-03 | The user MUST be able to restore a Progress Archive on a new install, with validation and preview. |
| EXP-04 | The user MUST be able to delete a roadmap (with its enrollments, after confirmation and an export offer) and delete all app data. |

## 3. External interfaces

- **Files:** RTR 1.0 (spec folder). Progress Archive (defined in Phase 2; outline in [04-database.md](04-database.md) §9).
- **Android system:** Storage Access Framework, photo picker, AlarmManager, WorkManager, NotificationManager, AppWidgetManager (Glance), AccessibilityService, UsageStatsManager *(v1.x)*, RoleManager / PackageManager (protected packages), Android backup (D2D / cloud, decision D10).
- **No network interfaces** in v1.0 (decision D5).

## 4. Non-functional requirements

### 4.1 Performance (PERF), on a mid-range reference device (to be fixed in Phase 1, e.g. a 2023 mid-range phone)

| Id | Requirement |
|---|---|
| PERF-01 | Cold start to interactive Today ≤ 1.5 s (median of 10). |
| PERF-02 | Today data ready ≤ 150 ms after the screen opens with the 186-day roadmap active. |
| PERF-03 | Answer evaluation and feedback ≤ 100 ms. Next card ≤ 50 ms. |
| PERF-04 | Import of a 5 MiB roadmap (≈ 2 000 tasks, 5 000 questions) ≤ 10 s. |
| PERF-05 | Day closing catch-up for 30 days ≤ 2 s. |
| PERF-06 | Frame jank: no frame over 32 ms during list scrolling on Today and Roadmap. |

### 4.2 Reliability (REL)

| Id | Requirement |
|---|---|
| REL-01 | No user data loss on app update: every Room migration has a test from every released schema version. |
| REL-02 | The database is copied before each migration and before each roadmap update. The last two copies are kept. |
| REL-03 | Destructive migration fallbacks MUST NOT be enabled in release builds. |
| REL-04 | All multi-row writes that belong together (progress + XP + achievements) happen in one transaction. |
| REL-05 | Process death at any point leaves the database consistent, and is recoverable on next start. |
| REL-06 | A corrupted database is detected (integrity check on failure) and the user is offered restore from the last backup or an export. |

### 4.3 Security (SEC) and privacy (PRIV)

| Id | Requirement |
|---|---|
| SEC-01 | Imported data is never executed. All RTR safety rules (RTR §15.3) are implemented and tested with hostile fixtures. |
| SEC-02 | Exported components are limited to the launcher activity, the widget receiver, the accessibility service (system-bound, permission-protected) and receivers that need to be exported (boot/time). None accepts untrusted data. |
| SEC-03 | All PendingIntents are immutable unless mutability is required, and explicit. |
| SEC-04 | Attachments: allowed types are images, PDF and plain text. 25 MiB per file, 2 GiB total by default. They're opened read-only through a FileProvider scoped to the attachments directory. |
| SEC-05 | Release builds are minified, signed with a key kept outside the repository, and use dependency verification. |
| PRIV-01 | No analytics, advertising or tracking SDKs. No network permission in v1.0 (D5). |
| PRIV-02 | The accessibility service processes package names and, for Reels and Shorts blocks, player view ids in those apps only. It never reads text or stores screen content. It acts during focus sessions, Earn your scroll and Reels/Shorts blocks the user turned on. Disclosure and consent meet Google Play's policy text. |
| PRIV-03 | Crash reports are only shared by the user, explicitly (copy or share a diagnostic report). |

### 4.4 Accessibility (A11Y)

| Id | Requirement |
|---|---|
| A11Y-01 | WCAG 2.2 AA contrast in dark and light themes. |
| A11Y-02 | Every interactive element has a TalkBack label. Quiz types (match, order) have accessible alternatives (select-to-pair, move up/down actions). |
| A11Y-03 | Layouts work at 200 % font scale and on screens from 320 dp wide up to tablets and foldables (Android 17 ignores orientation locks on large screens). |
| A11Y-04 | Timed modes offer a "no time pressure" accommodation. |

### 4.5 Maintainability and compatibility (MNT / CMP)

| Id | Requirement |
|---|---|
| MNT-01 | Engine modules (rtr, schedule, quiz, scoring) are pure Kotlin/JVM with no Android dependencies, and ≥ 90 % line coverage. |
| MNT-02 | Module dependency rules ([03-architecture.md](03-architecture.md) §3) are enforced by the build. |
| MNT-03 | Room schemas are exported and committed. |
| CMP-01 | minSdk 26 (D8), targetSdk = latest stable at release. |
| CMP-02 | Works on stock Android, Samsung One UI and Xiaomi HyperOS, with documented OEM-specific setup steps. |

## 5. Constraints

No backend; no AI; offline; one developer plus AI assistance; minimal dependencies (every new dependency needs a written justification in the PR).

## 6. Acceptance criteria traceability

| # | Acceptance criterion (master brief §24) | Requirements | Verified by |
|---|---|---|---|
| 1 | Import a valid roadmap | IMP-01..08, ACT-01 | Conformance suite, import UI test |
| 2 | Invalid roadmap → understandable errors | IMP-02, IMP-03, IMP-09 | Invalid-fixture suite with message snapshots |
| 3 | Correct daily mission | DAY-01, DAY-02, DAY-05 | Engine scenario tests, 186-day simulation |
| 4 | Tasks complete and persist | TSK-01..05, REL-04/05 | DAO + use-case tests, process-death test |
| 5 | Quizzes offline | QZ-01, PRIV-01 | Airplane-mode instrumented test |
| 6 | Answers evaluated correctly | QZ-02, QZ-03 | Evaluator unit + property tests |
| 7 | Weak questions scheduled | SR-01, SR-03, SR-07 | SR replay tests |
| 8 | XP without duplicates | CH-01, CH-02 | Ledger constraint tests, double-tap/race tests |
| 9 | Stats reflect stored data | PRG-01, PRG-02 | Drill-down equality tests |
| 10 | Notifications work under supported conditions | NOT-01..08 | Device matrix, alarm/boot tests |
| 11 | Widget shows real data | WID-01..05 | Glance tests, device matrix |
| 12 | Focus session start → complete | FOC-01, FOC-05 | Instrumented + device test |
| 13 | F\*CK//DISTRACTIONS tested on devices, limits communicated | FOC-02..09 | Device matrix, documented limitations |
| 14 | Updates don't destroy progress | VER-01..05 | Versioning scenario tests, migration tests |
| 15 | Original cyber roadmap imports and runs | IMP-*, DAY-*, Phase 9 | Converted file + 186-day simulation + owner usage |
| 16 | Export roadmap and progress | EXP-01..03 | Round-trip tests (export → wipe → restore → equality) |
| 17 | Fully offline | PRIV-01 | No `INTERNET` permission (manifest test) |
