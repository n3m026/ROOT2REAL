# ADR-0007: Lean first implementation

**Status:** Accepted · **Date:** 2026-11-28

## Context

The architecture docs (03, 04) describe the full target design. The first implementation aims for an app the owner can use daily as soon as possible, with less code to maintain.

## Decisions (deviations from 03-architecture and 04-database)

| Design doc | Implemented | Why | Revisit when |
|---|---|---|---|
| ~20 Gradle modules | `:app` + `:engine` (pure Kotlin/JVM) | The key property, rules testable on the JVM without Android, needs only one pure module. | Build times or ownership make a split worthwhile. |
| Hilt | One `Repo` per process, held by `RtrApp` and shared by the ViewModel, receivers and widget | Three consumers of one object do not need a DI framework. | Many components need different scoped instances. |
| Normalized definition tables | Original RTR files stored in app-private storage, parsed on load. Progress lives in Room tables keyed by stable author ids. | Smaller schema. Progress safety is the same, because it never referenced definition rows. | SQL analytics over definitions are needed. |
| `card_state` cache table | Card state is replayed from `answer_attempt` | Replay is deterministic and cheap at this scale. It's also the single source of truth. | Recite start becomes slow (tens of thousands of attempts). |
| DataStore | SharedPreferences for the reminder settings | Two values do not need DataStore. | Settings grow beyond a handful of keys. |
| Glance widget | Plain `RemoteViews` `AppWidgetProvider` (Glance tried 2026-11-28, removed) | Glance runs updates as WorkManager jobs; OnePlus froze and delayed them, so SWIGO reacted seconds late. Plain RemoteViews give responsive sizes (API 31 size map) and instant broadcast taps. | Only if Glance stops depending on background jobs. |
| Notification log table | Last-posted logical date in SharedPreferences | One reminder kind posts at most once per day. | More reminder kinds (study, recite, deadline). |

## Not implemented yet (shown honestly in the UI or listed here)

- Sequential schedule mode (calendar mode only). Pause UI. Update rollback (a database safety copy is taken before every update instead).
- Reminder kinds other than the daily mission; exact-alarm opt-in. journal, F\*CK//DISTRACTIONS usage-access fallback and Do Not Disturb assist, milestones/achievements evaluation, timer/quiz/journal completion checks (confirmed manually, labelled as such), the Markdown renderer for RTR Text, quiz modes other than Daily Recite.
- "Missed gate: repeat that stage for a week" (RTR has no construct for it yet).
