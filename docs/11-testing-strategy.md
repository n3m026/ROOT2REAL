# ROOT//TO//REAL — Testing Strategy

**Version:** 0.1 (Phase 0 draft) · Related: [02 SRS §6 traceability](02-srs.md) · [12 Milestones](12-milestones.md)

---

## 1. Principles

1. **Most of the logic is pure, so most of the tests are fast.** Scheduling, evaluation, spaced repetition, scoring, validation and diffing all live in pure Kotlin modules. They're tested on the JVM in seconds, with a fake clock.
2. **Determinism is a test asset.** The same roadmap + action script + dates always produce the same state, so whole journeys can be replayed and compared.
3. **Platform behaviour is tested on platforms.** Alarms, widgets, accessibility and OEM battery management are verified on emulators *and* physical devices, with recorded results. Mocks never stand in for this.
4. **Every bug gets a test first.** A failing test reproduces the bug before the fix.
5. **Tests are part of "done".** A phase isn't complete without its tests, known limitations and updated docs (brief §22).

## 2. Test layers

| Layer | Scope | Tooling | Runs |
|---|---|---|---|
| Engine unit tests | Every rule in RTR §16, 06, 07, VALIDATION.md | JUnit 4, kotlin.test | Every PR |
| Property tests | Normalizer idempotence, evaluator symmetry (reverse cards), SR monotonicity, ledger invariants, closing idempotence | Hand-rolled generators with fixed seeds (no extra dependency) | Every PR |
| Spec conformance | `spec/conformance/valid|invalid` against the JSON Schema *and* the Kotlin validator | Node + Ajv (CI only); JUnit | Every PR |
| Engine scenarios | Human-readable scripts (§4) → expected missions, states and scores | JUnit + JSON scenario files | Every PR |
| **186-day simulation** | The real roadmap, end to end, under several behaviour profiles (§3) | JUnit (JVM), fake clock | Every PR (fast profile); nightly (all profiles) |
| Data layer | DAOs, transactions, constraints (unique source keys, cascades, foreign keys) | Robolectric + in-memory Room | Every PR |
| Migrations | Each released schema → current, with seeded progress | `MigrationTestHelper` (instrumented) | Every PR touching `:core:database`; nightly |
| Use cases / ViewModels | Orchestration with fakes; UI state streams | kotlinx-coroutines-test, Turbine | Every PR |
| Compose UI | Import → preview → activate; Today complete/undo; Recite each question type; Focus setup; Settings | Compose UI test (instrumented) | Nightly; before release |
| Widget | Snapshot mapping (unit); rendering per size; tap targets | Glance testing utilities + instrumented | Nightly |
| Notifications / alarms | Planner (unit); receiver flows; reboot and time-zone recovery | JVM + instrumented (`adb` time/zone changes on emulator) | Nightly |
| F\*CK//DISTRACTIONS | Provider logic (unit); service + overlay on devices | JVM + **manual device matrix** (§6) | Phase 7, before each release |
| Performance | Startup, Today load, import, recite latency (SRS §4.1) | Macrobenchmark + baseline profile on a physical device | Before release |
| Accessibility | Semantics checks, 200 % font, TalkBack script, contrast | Compose semantics assertions + manual checklist | Before release |
| Security | Hostile fixtures (TB1/TB2), manifest assertions, PendingIntent lint | JUnit + lint + a manifest test | Every PR |

Coverage targets: ≥ 90 % lines in `:engine:*` and `:domain` (MNT-01). Android modules aren't measured, because coverage there is a poor signal. Critical flows are covered by the UI and device tests instead.

## 3. The 186-day simulation (acceptance criterion 15)

The simulation imports the converted roadmap, activates it on a fixed start date, and steps a fake clock day by day. A scripted learner acts on each day according to a behaviour profile.

| Profile | Behaviour |
|---|---|
| **Perfect** | Completes everything every day, answers recall per a fixed accuracy curve |
| **Realistic** | Misses ~1 day in 8, does 70–100 % of tasks, recall accuracy 75 % |
| **Holiday** | Pauses for 14 days mid-way, then resumes |
| **Lapsed** | Stops for 30 days without pausing, then returns |
| **Traveller** | Changes time zone (+5:30 → −5:00 → +1:00) across DST boundaries |
| **Late joiner** | Activates on day 42 ("already on day 42") |
| **Updater** | Imports a revised version on day 90 (added, removed, renamed and significantly changed tasks) |

**Invariants checked after every simulated day:**

1. Every task scheduled for roadmap day *d* appears in the mission on the logical date that resolves to *d* (or is accounted for as carried, backlog, missed or before enrollment). Nothing appears twice, and nothing vanishes.
2. Carried work never exceeds `maxCarriedTasks` or `maxCarriedMinutes` on any day.
3. Each task instance has net XP of 0 or one award, and the total XP equals the sum of the ledger.
4. `card_state` equals a replay of the attempts (06 §7).
5. Day closing is idempotent: closing the same date twice changes nothing.
6. Catch-up equivalence: closing 30 days at once gives the same result as closing them one by one.
7. Day records cover every logical date since activation exactly once.
8. After the last day: maintenance starts, the routines marked `continueInMaintenance` continue, and roadmap completion stays fixed.
9. Updater profile: no completed task is lost or silently re-completed (COMPATIBILITY.md §6).

The fast profile set (Perfect, Realistic) runs on every PR in under 30 s. All profiles run nightly.

## 4. Engine scenario format

```json
{
  "name": "carry-forward caps at 60 minutes",
  "roadmap": "fixtures/roadmaps/carry-caps.rtr.json",
  "activate": { "startDate": "2027-01-04", "zone": "Europe/Berlin", "dayStartsAt": "04:00" },
  "steps": [
    { "at": "2027-01-04T19:00", "do": "complete", "task": "d001-a" },
    { "at": "2027-01-05T05:00", "expect": { "day": 2, "mission": ["d001-b@carried", "d002-a", "d002-b"], "backlog": ["d001-c"] } }
  ]
}
```

Scenarios double as executable documentation of the policies in RTR §6.4 and §16.

## 5. Determinism checks

- **Replay:** recomputing card states, streak records and day scores from ledgers equals the stored values.
- **Golden diffs:** `RoadmapDiffer` output for fixture version pairs is snapshot-tested.
- **Seeds:** quiz sessions rebuilt from their stored seed produce the same card order.

## 6. Device matrix (manual, recorded)

| Device class | Android | Why |
|---|---|---|
| Pixel (or stock-like) | 17 and 16 | Reference behaviour, Android 17 changes |
| Samsung (One UI) | latest available | Battery manager, accessibility quirks |
| Xiaomi / Redmi (HyperOS) | latest available | Strictest background limits, autostart |
| Older device | 10–12 | Lower bound behaviour, Doze differences |
| Emulators | 26, 30, 34, 36, 37 | API boundaries for CI |

Each release runs a written checklist per device: notifications at time/after reboot/after time-zone change, widget refresh at the day boundary, F\*CK//DISTRACTIONS detection and overlay over 50 switches, survival after reboot and app update, Advanced Protection behaviour (where available), restricted-settings flow for sideloaded installs. Results are kept in `docs/testing/device-matrix.md` with the date, build and pass/fail per row.

## 7. Continuous integration (GitHub Actions)

| Pipeline | Steps |
|---|---|
| **PR** | Build debug + release (minified) · JVM tests (engines, domain, Robolectric data tests) · fast simulation · conformance suite (Ajv + Kotlin) · hostile fixtures · lint, detekt, ktlint · manifest assertions · dependency verification |
| **Nightly** | Emulator matrix (API 26, 30, 34, 37): instrumented Room migration, Compose UI, widget and alarm tests · full simulation profiles |
| **Release** | Everything above + manual device matrix sign-off + macrobenchmark on the reference device + accessibility checklist + changelog check |

## 8. Phase exit checklist (applies to every phase)

- [ ] Working implementation of the phase scope. Nothing mocked is presented as done.
- [ ] Tests for every new requirement id, linked in the PR.
- [ ] `docs/` updated (architecture changes, decisions, known limitations).
- [ ] Known limitations listed in `CHANGELOG.md` under the phase.
- [ ] Git commit (tag `phase-N`) with green CI.
