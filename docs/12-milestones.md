# ROOT//TO//REAL — MVP, Milestones and Implementation Sequence

**Version:** 0.1 (Phase 0 draft) · Related: [01 PRD §8 priorities](01-prd.md) · [11 Testing §8 exit checklist](11-testing-strategy.md)

---

## 1. MVP definition

The brief defines the MVP as **all 17 acceptance criteria passing** (SRS §6). That makes the MVP equal to **v1.0**. To keep v1.0 achievable, each feature has an MVP cut (PRD §8). These items are deliberately deferred to **v1.x**:

- Random Challenge, Perfect Score Challenge and Championship Challenge quiz modes (the engine supports them; only the UI is deferred)
- UsageStats blocking fallback and Do Not Disturb assist (after the device spike confirms behaviour)
- Large widget, journal full-text search, journal Markdown export, scheduled Iron windows
- Several simultaneous active roadmaps (the data model is ready)

## 2. Proposed changes to the brief's sequence (need your approval)

The ten phases stay as written. Three adjustments reduce risk:

| # | Change | Why |
|---|---|---|
| S1 | **Convert your real 186-day roadmap during Phase 2**, not only in Phase 9 | RTR 1.0 should be frozen only after it has represented the real thing. Finding a missing concept in Phase 9 would force a breaking spec change. Phase 9 remains the full execution test. |
| S2 | **F\*CK//DISTRACTIONS feasibility spike (2–3 days) inside Phase 1** | It's the riskiest unknown, and it decides distribution (D2) and mode semantics (D3) early. The spike code is thrown away. Phase 7 builds the real thing. |
| S3 | **Progress export/backup lands in Phase 3**, not Phase 10 | You'll want to use the app for your own roadmap as soon as Today and Recite work. Your data needs an escape hatch before that. |

## 3. Phases

| Phase | Scope | Exit criteria (in addition to the 11 §8 checklist) | Size |
|---|---|---|---|
| **0 — Specification** | PRD, SRS, architecture, RTR 1.0-draft, schema, flows, threat model, test strategy | Architecture approved. Decisions D1–D12 answered | — |
| **1 — Foundation** | Repo, build-logic, CI, `:app` shell with 5 tabs and honest empty states, theme and design tokens, Room v1 skeleton with schema export, DataStore, `TimeSource`, diagnostic log. **S2: F\*CK//DISTRACTIONS spike** | App builds and installs. CI green. Spike report in `docs/spikes/` | M |
| **2 — RTR and importer** | `:engine:rtr` (reader, validators, merger, hasher, decoder, writer), conformance suite, import UI (picker → findings → preview → store), `rtr-cli validate`. **S1: real-roadmap conversion**, then the RTR 1.0 freeze | AC 1, 2. Your roadmap imports cleanly. Spec frozen as 1.0 | L |
| **3 — Daily execution** | `:engine:schedule`, activation (incl. join mid-way), Today, Roadmap browser, task states/timers/checklists, carry-forward, backlog, pause, day closing and catch-up, milestones, deadlines. **S3: export/restore** | AC 3, 4, 16 (progress part). Scenario tests and fast simulation green | L |
| **4 — Quiz and mastery** | `:engine:quiz`, all question types, Daily Recite, Topic Practice, Weak Questions, Speed Round, authored quizzes/assessments, SR, mastery, overrides | AC 5, 6, 7. Replay check green | L |
| → **v0.1 "Engine alpha"** | Personal use on your real roadmap begins | Your own data backed up via export | |
| **5 — Championship** | `:engine:scoring`, XP ledger, levels, scores, streaks and freezes, achievements, records, Championship tab, Progress dashboard with drill-downs | AC 8, 9 | M |
| **6 — Notifications and widget** | Planner, AlarmScheduler, receivers, channels, quiet hours, cap, recovery. Glance small/medium widgets, refresher, day-start alarm | AC 10, 11 on the emulator matrix and ≥ 2 physical devices | M |
| → **v0.2** | Daily loop complete | | |
| **7 — F\*CK//DISTRACTIONS** | Providers (accessibility; timer-only), controller, overlay, protected packages, modes, setup and consent flow, session lifecycle, logs. Full device matrix | AC 12, 13. Limitations documented | L |
| → **v0.3** | Focus available | | |
| **8 — Journal and projects** | Templates (built-in + roadmap), entries, fields, attachments (photo picker, private storage, FileProvider), projects, links to tasks | JRN-* requirements | M |
| **9 — Cyber roadmap integration** | Final conversion review with you. 186-day simulation, all profiles, on your file. Update scenario (v1.0.0 → revised). Fixes | AC 14, 15 | M |
| → **v0.9 release candidate** | Feature complete | | |
| **10 — Quality and release** | Accessibility pass, performance (baseline profiles, macrobenchmark), privacy review, threat-model checklist, docs, store/F-Droid metadata, signing, reproducible build | All 17 AC. Release checklist | M |
| → **v1.0** | Public open-source release | | |

Sizes are relative effort (S < M < L), not calendar promises. A solo developer working with AI assistance should treat each L as a multi-week phase.

## 4. Dependency view

```mermaid
flowchart LR
    P0["Phase 0 spec"] --> P1["Phase 1 foundation + spike"]
    P1 --> P2["Phase 2 RTR + importer + roadmap conversion"]
    P2 --> P3["Phase 3 daily engine + export"]
    P3 --> P4["Phase 4 quiz + mastery"]
    P4 --> A01(["v0.1 engine alpha"])
    P3 --> P5["Phase 5 championship"]
    P4 --> P5
    P3 --> P6["Phase 6 notifications + widget"]
    P5 --> A02(["v0.2"])
    P6 --> A02
    P1 --> P7["Phase 7 F*CK//DISTRACTIONS"]
    P3 --> P7
    P7 --> A03(["v0.3"])
    P3 --> P8["Phase 8 journal"]
    P2 --> P9["Phase 9 cyber integration"]
    P4 --> P9
    P5 --> P9
    P6 --> P9
    P7 --> P9
    P8 --> P9
    P9 --> RC(["v0.9 RC"])
    RC --> P10["Phase 10 quality + release"]
    P10 --> V1(["v1.0"])
```

Phases 5, 6, 7 and 8 depend mainly on Phase 3, so their order can be changed. The brief's order is kept as the default.

## 5. What Phase 1 will produce first (preview, after approval)

1. Gradle setup with `build-logic` convention plugins, version catalog with verified stable versions, and dependency verification.
2. Modules `:app`, `:core:model`, `:core:common`, `:core:designsystem`, `:core:ui`, `:core:database`, `:core:datastore`, `:domain`, `:engine:rtr` (empty but wired).
3. Compose shell: 5 bottom tabs, each with an honest empty state, the dark theme, typography and tokens.
4. Room database v1 with `roadmap`, `roadmap_version` and `enrollment`, plus exported schema and a migration-test harness (no migrations yet).
5. CI: build, tests, lint, detekt.
6. Spike app (separate throwaway module or repo): accessibility detection + overlay, measured on your phone.
