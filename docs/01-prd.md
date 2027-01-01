# ROOT//TO//REAL — Product Requirements Document

**Version:** 0.1 (Phase 0 draft for review) · **Date:** 2026-11-28 · **Owner:** Luffy016
**Tagline:** *From zero to genuinely skilled.*

Related: [00 Review packet](00-architecture-review.md) · [02 SRS](02-srs.md) · [RTR spec](../spec/RTR-SPEC.md)

---

## 1. Summary

ROOT//TO//REAL is an open-source, offline Android app that **executes learning roadmaps**. A roadmap is a data file in the open RTR format. It is written by hand, generated with an external AI tool, or downloaded from the community. The app turns it into a daily mission, a spaced-repetition recall routine, focus sessions that block distractions, a work journal and honest progress statistics, plus a game layer that rewards consistency without lying about competence.

The first real-world roadmap is the owner's 186-day cybersecurity journey. The product itself contains no cybersecurity logic.

## 2. Problem

Self-directed learners already have plans: course syllabi, AI-generated schedules, spreadsheets, PDFs. Plans fail in **execution**:

- A plan in a document doesn't tell you what to do *today*, or adapt when you miss a day.
- Missing a day turns into a double workload, then into abandonment.
- Reading isn't remembering. Without scheduled recall, early material is forgotten by the time it's needed.
- Phones are the main distraction and also the device that holds the plan.
- Progress is guessed. People confuse "I spent time" with "I can do it".
- Generic habit or to-do apps don't understand phases, dependencies, reviews, labs or milestones. Subject-specific apps only cover their own content.

## 3. Vision and principles

> **A roadmap defines what someone wants to achieve. ROOT//TO//REAL turns that roadmap into an interactive daily execution system.**

| Principle | Meaning in practice |
|---|---|
| Engine, not content | Every subject comes from data. No cyber, language or exam logic in code. |
| Execute, don't display | The app decides *today's* work from the roadmap, the calendar and the learner's history. |
| Honest numbers | XP, progress, performance and mastery are four separate measures. Untested knowledge is never shown as mastered. |
| Forgiving by design | Missed days follow the roadmap's declared policy. Workload is capped, never doubled. |
| Offline and owned | Works without a network. All data lives on the device and can be exported. |
| Deterministic | Same roadmap + same history + same date = same result. No AI, no hidden randomness. |
| Truthful platform claims | F\*CK//DISTRACTIONS does only what Android allows, and says so. |

## 4. Users

| Persona | Need | First release? |
|---|---|---|
| **The executor** (primary, includes the owner): a self-directed learner on a long roadmap (90–365 days), studying 1–4 h/day around work or school. | Know exactly what to do today, keep going after bad days, remember what they learned, resist the phone. | ✔ |
| **The author**: writes or generates roadmaps for themselves or others. | A clear format, fast validation with understandable errors, and the ability to update a roadmap without wiping learners' progress. | ✔ (spec, validator, prompts) |
| **The community learner**: downloads a shared roadmap (German A1–B1, Python, IELTS…). | Import, adjust start date and daily time, go. | ✔ |
| **The returning learner**: paused for weeks. | Resume without guilt or a mountain of overdue work. | ✔ |
| **Teams and classrooms** | Shared progress, leaderboards. | ✘ (future, optional online) |

## 5. Goals and non-goals for v1.0

**Goals**

1. Any valid RTR roadmap can be imported, previewed, activated and executed from day 1 to the last day and into maintenance.
2. The owner's 186-day roadmap runs faithfully end to end. This is the first integration test.
3. Daily Recite with spaced repetition becomes a daily habit (fast, with real answer evaluation).
4. Focus sessions block selected apps on ordinary phones, using a supported Android mechanism, with clear limits.
5. Progress survives app updates, database migrations and roadmap updates.
6. Everything works offline. Everything can be exported.

**Non-goals for v1.0**

- AI features of any kind inside the app (product rule).
- Accounts, cloud sync, online leaderboards (future, optional).
- iOS, desktop or web clients.
- A built-in roadmap editor (authors use files and the CLI validator; an editor may come later).
- Hosting or streaming learning content.
- Verifying off-app work. The app makes cheating pointless, not impossible.

## 6. Non-negotiable product rules

The 15 rules in the master brief apply unchanged: no AI in the app, offline, subject-agnostic, importable/exportable, user-owned data, progress survives updates, nothing simulated, minimal dependencies. Two consequences are worth stating explicitly:

- **Imported roadmaps are data.** They can never select apps to block, change settings or schedule notifications without the user's approval ([RTR §15.3](../spec/RTR-SPEC.md)).
- **No fake functionality.** A screen that isn't built yet doesn't appear in navigation. Empty states are honest ("No roadmap active — import one").

## 7. The core experience

```mermaid
flowchart LR
    A["Get a roadmap file"] --> B["Import and preview"]
    B --> C["Activate: start date, daily time, reminders"]
    C --> D["Today: mission for the current day"]
    D --> E["Work: tasks, timers, labs, journal"]
    D --> F["Daily Recite"]
    D --> G["F*CK//DISTRACTIONS focus session"]
    E --> H["Day closes: carry-forward rules, streak, score"]
    F --> H
    G --> H
    H --> D
    H --> I["Last day closed"]
    I --> J["Maintenance mode: routines and recall continue"]
```

A typical day: the morning notification says *"Day 042 / 186 is ready"*. Today shows six items with time estimates. The learner starts a 50-minute focus session for the networking task, with Instagram and YouTube blocked. They log the SOC lab in the journal with a screenshot, finish 20 recall cards on the bus, and the widget shows 5/6 done with a 23-day streak.

## 8. Feature requirements

Priorities: **MVP** = required for v1.0 (the acceptance criteria). **v1.x** = planned soon after. **Later** = direction, not committed. Detailed, testable requirements are in [02-srs.md](02-srs.md).

### 8.1 Roadmap engine

| Feature | Priority |
|---|---|
| Import single file or main + fragments; strict/lenient validation; human-readable errors; copyable repair report | MVP |
| Preview: summary, tracks, phases, calendar projection, warnings, unsupported features | MVP |
| Activation: start date (also mid-roadmap: "I'm on day 42"), time zone, daily time, day start, policy overrides, reminder approval | MVP |
| Calendar and sequential schedule modes; pause/holiday; rest, buffer, review and assessment days | MVP |
| Carry-forward with task/minute caps, expiry and backlog | MVP |
| Dependencies with locking; milestones; deadlines; projects | MVP |
| Versioned updates with dry-run diff, per-task decisions, rollback | MVP |
| Export roadmap (single merged file) | MVP |
| Several active roadmaps at once | Later (data model ready) |

### 8.2 Learning engine

| Feature | Priority |
|---|---|
| Task states: locked, available, in progress, completed, skipped, carried, missed | MVP |
| Completion modes: manual, checklist, timer, quiz, recite, journal | MVP |
| Study timer per task (survives process death); manual time entry flagged as manual | MVP |
| Resource list per task (opens only on tap; shows domain) | MVP |
| Backlog screen | MVP |

### 8.3 Quiz and mastery engine

| Feature | Priority |
|---|---|
| Question types: recall, reverse recall, flashcard (self-graded), MCQ (single/multi), true/false, matching, ordering, cloze, numeric | MVP |
| Deterministic answer evaluation with configurable normalization; no fuzzy matching | MVP |
| Modes: Daily Recite, Topic Practice, Random Challenge, Speed Round, Weak Questions, Perfect Score Challenge, Championship Challenge | MVP: Daily Recite, Topic Practice, Weak Questions, Speed Round · v1.x: the rest |
| Spaced repetition (deterministic, preset-based, per card) | MVP |
| Mastery levels with coverage; weak-topic detection | MVP |
| "I was right" override (audited) | MVP |

### 8.4 Championship

| Feature | Priority |
|---|---|
| XP ledger (immutable, idempotent), levels, level titles from roadmap | MVP |
| Daily score; weekly and monthly scores; personal records | MVP |
| Streaks with optional freezes; pause-aware | MVP |
| Built-in achievements + roadmap achievements | MVP |
| Online leaderboards | Later (optional online version) |

### 8.5 F\*CK//DISTRACTIONS

| Feature | Priority |
|---|---|
| Focus session with duration, linked task, remaining time, summary | MVP |
| App picker (launcher apps only; protected system apps can't be selected) | MVP |
| Modes Normal / Strict / Iron with honest semantics ([08-block-it.md](08-block-it.md)) | MVP |
| Accessibility-based enforcement provider | MVP |
| Usage-access fallback provider (for Advanced Protection or when accessibility is declined) | v1.x (after device spike) |
| Blocked-attempt log | MVP |
| Optional Do Not Disturb during focus (user-granted) | v1.x |

### 8.6 Notifications and widget

| Feature | Priority |
|---|---|
| Daily mission, study, recite, focus, milestone, deadline, daily summary notifications; channels; quiet hours; daily cap; recovery after reboot or time-zone change | MVP |
| Home-screen widget: roadmap, day, progress, done/remaining, streak, next task; open-screen actions; small and medium sizes | MVP |
| Large widget (task list) | v1.x |

### 8.7 Journal and projects

| Feature | Priority |
|---|---|
| Entries with universal fields + template fields (built-in and roadmap templates) | MVP |
| Attachments and screenshots (picker-based, no storage permission), stored privately | MVP |
| Link entries to tasks and projects; completion and write-up status | MVP |
| User-created projects (not from a roadmap) | MVP |
| Full-text search | v1.x |
| Export a single entry as Markdown | v1.x |

### 8.8 Progress and analytics

| Feature | Priority |
|---|---|
| Dashboard: completion, current day, tasks done/pending, study and focus hours, accuracy, mastery distribution, weak topics, labs/projects, streak history, milestones, history | MVP |
| Drill-down from every number to the underlying records | MVP |
| Full data export (JSON archive + CSV) and restore | MVP |

## 9. Information architecture

**Bottom navigation (5):** Today · Recite · Championship · Roadmap · Progress.
**Secondary:** Focus (F\*CK//DISTRACTIONS, reachable from Today and from any task) · Journal (from Today, Roadmap and tasks) · Import/Export (from Roadmap and Settings) · Settings (from the top bar).

```text
┌──────────────────────────────────────┐
│ ROOT//TO//REAL              ⚙        │
│ DAY 042 / 186 · Foundations          │
│ ███████████░░░░  4 / 6   🔥 23       │
├──────────────────────────────────────┤
│ ▸ Networking  TCP flags        45m  │
│ ✓ Linux       grep and find    30m  │
│ ▸ SOC         Auth log invest. 60m ⚑│
│ ▸ Daily Recite 12 / 20         15m  │
│ ✓ Threat Watch                 20m  │
│ ▸ German                       30m  │
│   carried from day 041: 1 task       │
├──────────────────────────────────────┤
│ [ Start focus · 50 min ]             │
├──────────────────────────────────────┤
│ Today  Recite  Champ  Roadmap  Prog  │
└──────────────────────────────────────┘
```

## 10. Design language

- **Dark-first**, near-black neutral surfaces with one restrained accent (proposed: signal green for "done/active", amber for "carried/attention"). Light theme supported. Dynamic color is optional and off by default, to keep the identity.
- **Type:** a clean sans for UI and a monospace for *data*: day counters (`DAY 042 / 186`), timers, XP. The `//` motif appears in headers and dividers, not everywhere. No fake terminal screens.
- **Few cards.** Lists, dividers and whitespace instead of card grids. One primary action per screen.
- **Motion:** short, functional transitions (completion tick, progress fill). The system "remove animations" setting is respected.
- **Accessibility:** WCAG 2.2 AA contrast, TalkBack labels for every control, layouts that survive 200 % font scale, touch targets ≥ 48 dp, no information carried by color alone.
- Fonts are bundled (OFL licensed) to keep the app offline and consistent.

## 11. Platform and distribution

- Android only. Proposed **minSdk 26** (Android 8.0) and target the latest stable API at each release (API 37 / Android 17 today).
- Kotlin, Jetpack Compose, Material 3, Room, DataStore, WorkManager, Glance, Hilt, Navigation Compose, kotlinx.serialization. Deviations are explained in [03-architecture.md](03-architecture.md) §6.
- Distribution: **GitHub Releases + F-Droid first**, Google Play possibly later ([ADR-0002](adr/0002-distribution.md)). The package and signing key are registered for Android developer verification before it goes global in 2027.

## 12. Success measures

The app collects no analytics (privacy rule), so success is measured in ways that don't need telemetry:

| Measure | How |
|---|---|
| The 186-day roadmap runs end to end | Automated simulation test + the owner's real use |
| Recall is a daily habit | Owner's own stats (Daily Recite completion rate ≥ 80 % of days) |
| Import works for others | Community roadmaps in the repo pass the validator; issue reports with repair reports |
| Reliability | Zero data-loss bugs; migration tests for every schema version; crash reports only when users choose to send them |
| Performance | Budgets in [02-srs.md](02-srs.md) §4.1 met on a mid-range reference device |

## 13. Release criteria (v1.0)

v1.0 ships only when all 17 acceptance criteria of the master brief pass, each traced to requirements and tests in [02-srs.md](02-srs.md) §6. F\*CK//DISTRACTIONS is tested on real devices, with limitations documented.

## 14. Assumptions and dependencies

- The owner supplies the original 186-day roadmap (format: any) before RTR 1.0 is frozen.
- At least two physical Android devices from different manufacturers are available for F\*CK//DISTRACTIONS, notification and widget testing (one should be Samsung or Xiaomi, as their battery management is the strictest).
- Fonts and icons are open-licensed.

## 15. Open questions

Tracked as decisions D1–D10 in [00-architecture-review.md](00-architecture-review.md) §5.
