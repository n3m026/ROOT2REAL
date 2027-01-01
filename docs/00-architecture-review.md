# ROOT//TO//REAL — Phase 0 Architecture Review Packet

**Status:** For review · **Date:** 2026-11-28 · **Prepared for:** Luffy016 (owner)

This packet is the entry point to the Phase 0 deliverables. It summarizes the analysis, lists technical risks and requirements the brief didn't cover, and collects the **decisions only you can make**. Nothing in Phase 1 starts until you approve.

## 1. Deliverables and reading order

| # | Brief §21 deliverable | Where |
|---|---|---|
| 1 | Product Requirements Document | [01-prd.md](01-prd.md) |
| 2 | Software Requirements Specification | [02-srs.md](02-srs.md) |
| 3–5 | High-level architecture, component architecture, module dependency diagram | [03-architecture.md](03-architecture.md) |
| 6 | Database ER diagram | [04-database.md](04-database.md) |
| 7 | Roadmap JSON Schema | [../spec/schema/rtr-1.0.schema.json](../spec/schema/rtr-1.0.schema.json) |
| — | RTR specification, validation rules, compatibility, generation prompts, examples | [../spec/](../spec/RTR-SPEC.md) |
| 8–10 | Import flowchart, daily task lifecycle, quiz lifecycle | [05-engine-flows.md](05-engine-flows.md) |
| 11 | Spaced repetition design | [06-spaced-repetition.md](06-spaced-repetition.md) |
| 12 | Championship scoring design | [07-championship-scoring.md](07-championship-scoring.md) |
| 13 | F\*CK//DISTRACTIONS enforcement architecture | [08-block-it.md](08-block-it.md) |
| 14–15 | Notification scheduling flow, widget update flow | [09-notifications-and-widget.md](09-notifications-and-widget.md) |
| 16 | Roadmap versioning flow | [05-engine-flows.md §4](05-engine-flows.md) + [../spec/COMPATIBILITY.md](../spec/COMPATIBILITY.md) |
| 17 | Security threat model | [10-security-threat-model.md](10-security-threat-model.md) |
| 18 | Testing strategy | [11-testing-strategy.md](11-testing-strategy.md) |
| 19 | Development milestones | [12-milestones.md](12-milestones.md) |
| 20 | GitHub repository structure | [13-repository-structure.md](13-repository-structure.md) |

**Suggested reading order:** this file → PRD → RTR spec → 03 → 08 (F\*CK//DISTRACTIONS) → the rest as needed. All diagrams are Mermaid. They render on GitHub, or in VS Code with a Mermaid preview extension.

## 2. Analysis: what the product really is

1. **ROOT//TO//REAL is an interpreter.** An RTR file is a declarative program about a journey. The app is a deterministic runtime that executes it against a clock and a learner's history. Everything follows from that: a closed rule vocabulary instead of code, stable ids, strict validation with good errors, and replayable state.
2. **Definition and progress must be separate worlds.** Imported versions are immutable. Progress hangs off author-assigned ids, so a roadmap can be revised without touching what the learner did. This is the core answer to "progress must survive updates".
3. **Nothing important may depend on background execution.** Android can and does delay or kill background work. Day closing therefore works as a *deterministic catch-up*: whenever the app runs, it processes any unclosed days in order, with the same result as if it had run at midnight. Alarms exist to make reminders and the widget *timely*. They're never needed for correctness.
4. **The four measures need four separate pipelines.** XP (ledger), progress (task states), performance (day records, attempts) and mastery (card states) are stored and computed independently. That makes "never interchangeable" a structural property, not a promise.
5. **The AI-generation workflow shapes the format.** External AI tools have output limits and make predictable mistakes (typos in member names, invented URLs, forward dependencies). RTR answers this with fragments, a strict schema that catches typos, validation codes, and a copyable repair report that loops back into the AI tool, without any AI in the app.
6. **F\*CK//DISTRACTIONS has to be honest to be shippable.** A user can always turn off an accessibility service, and Google Play forbids preventing it. So the modes are designed as escalating *commitment*, not escalating *lock-down* (§3, R1).

## 3. Technical risks

Likelihood/impact: H = high, M = medium, L = low.

| # | Risk | L | I | Mitigation | Owner doc |
|---|---|---|---|---|---|
| R1 | **A true "can't escape" Iron Mode isn't possible** on personal phones. Play forbids blocking disable/uninstall via the Accessibility API, and only device-owner mode can suspend apps | H | H | Modes redefined as commitment + friction + consequences (decision D3). Device-owner mode documented as future research | 08 §1, §3 |
| R2 | **Accessibility access is lost**: Android 17 Advanced Protection revokes it for non-accessibility apps; sideloaded installs hit "restricted settings"; OEMs disable services | M | H | Capability detection, guided setup, honest timer-only fallback, UsageStats fallback (v1.x), early device spike (S2) | 08 §2, §7, §10 |
| R3 | **Google Play policy friction**: separate disclosure, consent, a Console declaration with video, review and policy drift | M | H | Disclosure built to Play's standard from day one. Distribution decision D2 | 08 §7 |
| R4 | **Android developer verification goes global in 2027** for apps on certified devices, *including sideloaded ones* (enforced in 4 countries since 2026-09-30). Unregistered apps then need the advanced flow (developer mode, 24 h wait) or adb | H | M | Register the package name and signing key (a full-distribution account is needed for public distribution). Reproducible builds so F-Droid can ship the developer-signed APK under one key. Protect the signing key | 10, D2, D11 |
| R5 | **Background limits and OEM battery killers** delay reminders, freeze the widget and stop services | H | M | Catch-up architecture (§2.3), minimal alarms, OEM setup guides, device matrix | 09 §5, 11 §6 |
| R6 | **Exact alarms are denied by default** (Android 14+). Inexact ones may be up to an hour late | H | M | 10-minute windowed alarms by default, opt-in exact alarms, grace windows, honest settings text | 09 §2 |
| R7 | **Widget limits**: update throttling, the Android 17 RemoteViews bitmap budget, process death | M | L | Bitmap-free widget, snapshot model, day-start alarm, stale-data dimming | 09 §3 |
| R8 | **The spec is designed before seeing the real roadmap.** A missing concept would force a breaking change later | M | H | Convert the real roadmap in Phase 2, before the RTR 1.0 freeze (S1). Needs your file (D1) | 12 §2 |
| R9 | **AI-generated files are large and error-prone** | H | M | Fragments, strict schema with typo hints, repair report, prompts A/B/C | spec |
| R10 | **Progress loss** via roadmap updates or database migrations | L | H | Keyed progress, dry-run diffs, user decisions, backups before every migration/update, migration tests from every version, rollback | 04 §7, COMPATIBILITY §6 |
| R11 | **Time-zone, DST and clock bugs** (wrong day, doubled or skipped days) | M | M | Logical dates stored at action time, one time source, traveller simulation profile | 05 §3, 11 §3 |
| R12 | **Answer evaluation errors** (false accepts or rejects) | M | M | Exact matching after documented normalization, validator ambiguity warnings, audited override, property tests | RTR §11.3, VALIDATION §5 |
| R13 | **Scope vs. a single developer's capacity** (ten engines) | H | H | Phase gates, MVP cuts and a v1.x list, engine alpha after Phase 4 so you start using it early | 12 |
| R14 | **Android 17 per-app memory limits** kill the long-lived service | L | M | Tiny in-memory snapshot, no database work per event | 08 §9 |
| R15 | **Signing key loss** (can't update, can't verify the package) | L | H | Offline encrypted backups in two places | 10 |

## 4. Missing requirements found (and where they're now specified)

| Area | Gap in the brief | Proposed resolution |
|---|---|---|
| Time | When does a "day" end for a night owl? | Configurable `dayStartsAt`, default 04:00 (D7) · RTR §6.1, §16.1 |
| Time | Travel and time-zone changes | Logical dates stored per action and never rewritten · RTR §16.1, DAY-07 |
| Schedule | Starting mid-way ("I'm on day 42 already") | Join day *k*. Earlier days are *before enrollment*, not missed · RTR §16.6, ACT-02 |
| Schedule | Holidays and illness | Pause with `maxPauseDays`. Streaks frozen · RTR §6.2, ACT-05 |
| Schedule | Fixed-date vs. self-paced journeys | `calendar` and `sequential` modes · RTR §6.2 |
| Schedule | What counts as a completed day | `dayCompletion` rule · RTR §6.3 |
| Schedule | Where overflow work goes | Backlog, buffer days, carry caps · RTR §6.4, §8.1 |
| Schedule | Rest and catch-up days | Day types `rest`, `buffer`, `review`, `assessment` · RTR §8.1 |
| Schedule | Absolute vs. relative deadlines | Both. Absolute dates never move · RTR §10.3 |
| Schedule | What maintenance mode contains | `maintenance` section + routines that continue · RTR §14 |
| Format | AI output limits vs. a 186-day roadmap with hundreds of questions | Main file + fragments · RTR §3.2 |
| Format | Older apps meeting newer files | Feature negotiation, strict/lenient validation · RTR §15.1, COMPATIBILITY §1 |
| Format | Content licensing for shared roadmaps | `roadmap.license` (SPDX) and repo rules (D6) |
| Format | Two authors choosing the same id | "Import as separate roadmap" · COMPATIBILITY §2 |
| Format | Renaming tasks without losing progress | `renamedFrom` · COMPATIBILITY §4 |
| Quiz | Answers that can't be auto-graded ("explain …") | Self-graded `flashcard` type · RTR §11.2 |
| Quiz | Being asked about untaught material | `unlock` by day or task · RTR §11.1 |
| Quiz | "My answer was right" (typos, missing variants) | Audited override, no XP · QZ-04, 06 §3 |
| Quiz | Partial answers, numeric formats, German umlauts and articles | Defined rules · RTR §11.3, VALIDATION §5 |
| Quiz | Coming back to 300 overdue cards | Overdue-wall protection · 06 §4.3 |
| Data | Restore on a new phone (export alone isn't enough) | Progress Archive export and restore · EXP-02/03, 04 §9 |
| Data | Deleting data; journal entries surviving deletion of a roadmap | EXP-04, JRN-04 |
| Data | Android backup policy | Decision D10 |
| Data | Attachment limits, EXIF location | SEC-04, 10 TB3 |
| Product | One or several active roadmaps at once | Decision D4 |
| Product | UI language and translations | Decision D12 |
| Product | Crash reporting without analytics | User-initiated diagnostic report · PRIV-03 |
| Product | Honesty about self-reported completion | Stated in the spec. Anti-inflation instead of anti-cheat · RTR §8.3, 07 §2.2 |
| Product | Comparability of XP for future leaderboards | Needs a normalized measure. Out of scope · 07 §8 |
| Platform | Distribution channel, developer verification, app id, min SDK | Decisions D2, D11, D8 |
| Platform | Test devices for F\*CK//DISTRACTIONS, notifications and the widget | **Input needed**: which phones you have (§6) |

## 5. Decisions needed

Each decision becomes an ADR (`docs/adr/`) once answered.

| # | Decision | Options | Recommendation |
|---|---|---|---|
| **D1** | Freeze RTR 1.0 only after converting your real roadmap (sequence change S1) | Freeze now / freeze after conversion | **After conversion.** Please share the roadmap in any format (doc, sheet, PDF, notes) |
| **D2** | Distribution | GitHub Releases + F-Droid first, Play later · Play first · all three at once | ✅ **Decided 2026-11-28 ([ADR-0002](adr/0002-distribution.md)): GitHub Releases + F-Droid first.** Builds from source fit an open-source app, there's no Play review risk for the Accessibility API, and reproducible builds give one signing key. Register the package for developer verification before the 2027 global rollout. Play stays possible later, because the disclosure is built to Play's standard |
| **D3** | Iron Mode meaning | Commitment + friction (never a lock) · try a harder lock (block Settings or uninstall) · Iron only on dedicated devices (device owner) | ✅ **Decided 2026-11-28 ([ADR-0003](adr/0003-iron-mode.md)): commitment + friction, never a lock.** Still open: keep the default SMS app always unblockable? (Recommended: yes) |
| **D4** | Simultaneous roadmaps in v1.0 | One active (others stored) · several active | ✅ **Decided 2026-11-28 ([ADR-0004](adr/0004-one-active-roadmap.md)): one active**, with the data model ready for several |
| **D5** | Network access in v1.0 | No `INTERNET` permission · allow it | **No `INTERNET` permission.** It's an OS-enforced, verifiable privacy guarantee. Consequences: import from files only (not URLs), crash reports shared manually |
| **D6** | Licenses | App: GPL-3.0-or-later or Apache-2.0 · Spec + schema: CC0 or MIT · Examples: CC-BY-4.0 | ✅ **Decided 2026-11-28 ([ADR-0006](adr/0006-licenses.md)): app GPL-3.0-or-later, spec + schema CC0-1.0, examples CC-BY-4.0** |
| **D7** | Default day start | 00:00 · 04:00 | **04:00**, configurable |
| **D8** | Minimum Android version | 26 (8.0) · 29 (10) · higher | **26**, for native `java.time` and the broadest reach |
| **D9** | Spaced-repetition algorithm | `rtr-sr-1` (SM-2 variant) · FSRS now · Leitner | **`rtr-sr-1` now**, FSRS later behind the same interface |
| **D10** | Android backup | Device-to-device transfer + cloud backup of the database and settings, attachments excluded from cloud · export only | **Device-to-device + cloud for the database and settings.** Android encrypts the backup end to end when a screen lock is set. Manual export stays the guaranteed path |
| **D11** | Application id and repository name (permanent after first release and verification) | e.g. `io.github.luffy016.roottoreal`, repo `root-to-real` | Proposed as shown. Confirm or choose |
| **D12** | UI language for v1.0 | English, translation-ready · English + German | **English**, with all strings externalized. Translations come later |

Sequence changes S1–S3 ([12 §2](12-milestones.md)) also need your approval.

## 6. Inputs needed from you

1. **Your original 186-day roadmap** (any format). It's the source of truth for Phase 2's conversion and the RTR 1.0 freeze. Nothing in these documents invents its content.
2. **Your test phones**: manufacturer, model and Android version. At least one is needed for the Phase 1 F\*CK//DISTRACTIONS spike.
3. **Answers to D1–D12**, plus approval of S1–S3 and of the architecture as a whole.

## 7. Verification status of this packet

| Item | Status |
|---|---|
| Platform facts (Play Accessibility policy, Android 17 changes, Advanced Protection, alarms, developer verification) | Checked against official pages and reporting on 2026-11-28. Sources are listed in 08 §11 and 09 §6 |
| JSON Schema and examples | Written to validate against each other. **Not yet machine-checked**: the shell was blocked in this session. To be run with Ajv (draft 2020-12) as the first step after your approval |
| Mermaid diagrams | Written to conservative syntax. Visual check pending (GitHub or a VS Code preview) |
| Library versions | Not pinned yet, deliberately. Verified at the start of Phase 1 |

## 8. Deviations from the brief (summary)

All are explained in [03 §6](03-architecture.md):

1. AlarmManager instead of WorkManager for wall-clock reminders.
2. No foreground service for the focus timer.
3. A hand-written runtime validator, with the JSON Schema as the public contract.
4. Test-only additions (Robolectric, Turbine).
5. Iron Mode defined as commitment, not lock-down (D3).

None of these changes a fundamental requirement. D3 changes *how* a requirement is met, which is why it's a decision, not an assumption.
