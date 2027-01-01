<div align="center">

# ROOT//TO//REAL

**From zero to genuinely skilled.**

An offline app for Android, iPhone, Windows, macOS and Linux that turns any learning roadmap into a daily dungeon run,
plus a one-file blueprint that lets any AI build that roadmap for you.

`v0.10.0` · Android · iOS · Windows · macOS · Linux · offline · your data stays on your device · open source

</div>

---

## How it fits together

ROOT//TO//REAL has two halves. **The blueprint builds the level, and the app runs the game.**

```mermaid
flowchart LR
    U(["You: I want to…"]) --> B["ROADMAP_BLUEPRINT.md<br/>uploaded to any AI chat"]
    B --> AI{{"AI follows the blueprint<br/>interview · test · plan · audit"}}
    AI --> F["JSON in the chat reply<br/>main + 'next' blocks"]
    F --> APP["ROOT//TO//REAL app<br/>Paste from AI chat"]
    APP --> D(["Daily quests · recall ·<br/>boss gates · progress"])
    D -. "retest at gates,<br/>adapt the plan" .-> AI
```

| | What it is | Who uses it |
|---|---|---|
| **[ROADMAP_BLUEPRINT.md](ROADMAP_BLUEPRINT.md)** | One self-contained instruction manual for an AI. It interviews you, tests where you stand, finds your real gaps and builds a plan that fits your time. It then exports a file the app is guaranteed to accept | You and your AI (ChatGPT, Claude, Gemini, …), free tier included |
| **The app** | A deterministic engine that runs the plan day by day: quests, spaced-repetition recall, focus blocking, castles and boss gates, streaks and honest statistics | You, every day, offline |

---

## Quick start

1. **Get the app:**
   - **Android:** the APK from [Releases](../../releases). Allow "install unknown apps" once.
   - **Windows, macOS, Linux:** the installer from Releases, or from the latest [build](../../actions) run.
   - **iPhone/iPad:** build it from source on a Mac (below) until there's a TestFlight build.
2. **Get the blueprint:** download [ROADMAP_BLUEPRINT.md](ROADMAP_BLUEPRINT.md).
3. **Make your roadmap:** upload the blueprint to your AI chat and say what you want to achieve. Answer at most two rounds of questions and a 10-item quick check.
4. **Import:** copy the AI's reply and tap **Paste roadmap from AI chat** in the app. If the AI sent more replies, tap **Paste the next AI reply** for each. (Choosing `.json` files works too.)
5. **Play:** open Quests every day.

> Chat getting long? Type **"resume card"**, start a new chat, upload the blueprint again and paste the card. Nothing has to be repeated.

---

## The blueprint: four messages to a roadmap

The blueprint is a method, not a prompt: **measure first, then plan.** It's deliberately short (about 2,700 words) and strict, so even a small free model follows it without getting lost in questions.

```mermaid
flowchart LR
    M1["M1 · Questions<br/>at most 7, one message"] --> M2["M2 · Target + quick check<br/>at most 10 items"]
    M2 --> M3["M3 · Plan<br/>gaps, cheat sheet, phases, gates, week"]
    M3 -->|"you reply OK"| M4[["M4 · JSON<br/>reply 'next' for more days"]]
```

| Rule | Why |
|---|---|
| **At most 2 question rounds**, then defaults | No endless interviewing |
| **Quick check before planning** (≤ 10 items) | Plans come from evidence, not a generic syllabus |
| **Gates with numbers**, on working days | Progress you can prove |
| **Routines for anything repeating** | Small output that fits a free AI's reply limit |
| **One format:** main block, then plain `days` blocks | Nothing to count, nothing to get wrong |
| **Resume card** | A long chat continues in a new one |

It adapts to the goal type:

| Goal type | Quick check | Proof of work |
|---|---|---|
| Knowledge (exams, theory) | 8–10 short questions | Timed sets, mock exams |
| Practical skill (code, labs, music) | 3 questions + 1 small task | Repos, recordings, write-ups |
| Language | Words, grammar, reading, writing, 30 s speaking | Recordings, texts |
| Physical | Safety check + one simple test | Logged, retested numbers |
| Career / outcome | Score against 2–3 real requirements | Applications, portfolio |

---

## Admissions tracker

The graduation-cap icon opens a tracker for university applications, starting with Germany. It works for any non-EU applicant: country steps such as APS are rows in your sheet, not rules built into the app.

On first launch you choose what the app is for: the study roadmap, university applications, or both. You can change it any time in Settings.

### Get started with the tracker

1. **Get the template:** download [APPLICATION_TRACKER_TEMPLATE.xlsx](APPLICATION_TRACKER_TEMPLATE.xlsx), or tap **Get the Excel template** in the tracker (also in its Settings). The rows in it are fictional examples that show the format.
2. **Fill it in:** replace the examples with your profile, documents and shortlisted universities, in Excel, Google Sheets or LibreOffice. Keep the sheet and column names; every column is explained in [TRACKER-SPEC.md](spec/admissions/TRACKER-SPEC.md).
3. **Import it:** tap **Import workbook**. The app checks the file and lists anything it can't read. Changed your sheet later? **Update from Excel** merges it and keeps what you edited in the app.

Your sheet has its own layout? Tap **Use any spreadsheet (with your AI)**. Copy the prompt the app gives you, paste it into any AI chat (ChatGPT, Gemini, Claude…) together with your spreadsheet, then copy the AI's reply and tap **Paste reply**. The reply goes through the same checks as a workbook, and anything the AI couldn't place is listed. The app itself uploads nothing: the AI only sees what you give it.

No workbook? Tap **Start from scratch** and add universities with +.

- **Import:** import your shortlist workbook ([template and format](spec/admissions/TRACKER-SPEC.md)), or any spreadsheet through your own AI chat and the prompt the app gives you.
- **Documents:** a shared vault, where updating a document updates every university that uses it. Expiry warnings check documents against the semester start (the passport needs 12 more months).
- **Document vault:** tap the clip on any checklist item to keep the file itself (passport scan, transcripts, LOMs). A shared document's file shows up in every university that needs it; a university's own items (an LOM, a motivation letter) keep theirs. Open a file, save a copy, or export the whole vault as one .zip in folders by university. Files stay in the app's private folder, up to 25 MB each. **They are not in backups and are deleted if you uninstall the app or clear its data, so export the vault now and then and keep your originals.**
- **Universities:** a checklist per university, readiness %, and a status pipeline including fixes and interviews.
- **Home:** overall progress, the next dates with a countdown, and shortcuts. The tracker has its own floating bar: Home, Universities, + (add an event, checklist or university), Checklists, Progress.
- **Dream board:** the tracker opens like a film: out of warp, the camera rushes in on a 3D Earth from the Moon's distance while the sun rises over it, locks onto your destination and drops a pin on it (tap the globe to fly to your next country). It's built from photos of popular study destinations that ship inside the app (free-licence photos from Wikimedia Commons, and NASA maps of Earth by day and by night; all credited in the app).
- **Vision board:** its own space, not part of the tracker: pick it as what the app is for, or open it from the top bar of the roadmap or the tracker. One dream per screen: the photo edge to edge, the days to go, the dream in big letters and why it matters; swipe between dreams. Any dream works: use one of the bundled place photos or your own picture, and set a date to count down to. On Android the first dream is also a home-screen widget. Your pictures stay in the app's private folder and are not included in backups.
- **Your own:** add universities by hand, make checklists ("Visa and funds"), add calendar events with their own reminders, and change any university date.
- **Calendar:** a month grid with your events plus VPD order dates, portal openings, targets and hard deadlines. Reminders follow your cadence (14, 7, 3 and 1 days before) until you mark the application submitted. Export to `.ics` for any calendar app.
- **Quests:** the next application step stays on the Quests screen every day.
- **Excel:** re-importing an edited workbook keeps what you changed in the app, and export writes the same format back (plus your events and checklists).

All of it runs on the device. Your workbook never leaves it.

## The app: one day in the dungeon

```mermaid
flowchart LR
    M["Morning<br/>SWIGO notification"] --> Q["Quests<br/>today's floor"]
    Q --> R["Training<br/>Daily Recite (spaced repetition)"]
    R --> T["Tick quests<br/>XP, streak, floor progress"]
    T --> FC{"All required<br/>quests done?"}
    FC -->|yes| FL(["Floor cleared ✦"])
    FC -->|"no, day closes"| CF["Carry-forward<br/>(capped, never doubled)"]
    FL --> G{"Gate day?"}
    G -->|"pass"| CA(["Castle conquered"])
    G -->|"fail"| RP["Replay the last days,<br/>then a gate rematch"]
```

| Feature | What you get |
|---|---|
| **Quests** | Today's floor as a bento board: next encounter, checklists, dependencies that unlock in order, carry-forward and backlog, buffer and rest days |
| **Training** | Daily Recite with all 7 question types, exact answer checking, spaced repetition, weak-card and 60-second speed drills, SWIGO feedback |
| **World map** | Phases become castles, from uncharted and discovered to current, conquered and mastered; boss gates, reveals and environmental memory |
| **Hero and Log** | Levels, ranks, 23 achievements, an expedition log with a weekly story, personal records and milestones |
| **Journal and Camp** | A one-line end-of-day journal; Camp pauses the plan without breaking the streak or causing guilt |
| **SWIGO** | A companion on the home-screen widget and in notifications that reacts to real events (floors, castles, training, camp), with story chapters that unlock as you clear floors |
| **Reminders that pull you back** | On by default, 15 minutes before your usual first quest (learned, or a time you pick). If nothing is done: a streak warning at 8:30 pm and a last call at 10 pm, at most 3 a day, none at night. Each has "Start 5 min" and "Remind me at 9 pm". After a day away SWIGO waits at the door; after a week he stops and later offers one fresh start on a Monday or the 1st |
| **Keeping the streak** | A 10-minute focus keeps the day. One missed day between two active days is forgiven once a week. Streak freezes are spent automatically. After 8 pm an hourglass shows the time left; the flame grows with the streak, with celebrations at 7, 30, 100 and 365 days |
| **Chests and coins** | A chest after each quest (coins, XP, a freeze, an outfit for SWIGO, a widget skin or a double-XP hour; a rare one at least every 7 chests), a big chest every 7 streak days, and a daily bonus quest that ends with the day. Coins buy freezes, outfits, widget skins and two extra looks |
| **Pledge, share cards and Wrapped** | Sign a pledge with your finger on day 1; it comes back when you slip. Share a streak, a boss gate, a week or your Monthly Wrapped as a picture. The app never posts: you pick where it goes |
| **Heatmap** | The last 12 months on the Log tab, the last 6 months as an Android widget |
| **F\*CK//DISTRACTIONS** | Focus sessions that block distracting apps (Normal, Strict and Iron modes). Block Instagram Reels and YouTube Shorts on their own, always on, while messages and normal videos keep working. Optional "Earn your scroll": the apps you chose ask for a quest first each day, with "Start 5 min" and "Open anyway" after 10 seconds (or no way around it in strict mode). Turning a block off takes 3 minutes; a notification or the shade can't lift the cover. Every stopped attempt counts as a dodge on the scoreboard, "Go home" on a cover pays 2 coins (3 times a day), and a finished session gets its own celebration |
| **Screen time** (Android) | With Usage access, your screen time before ROOT//TO//REAL against now: hours won back, days in a row under your old average (each pays 5 coins), milestones from 1 to 250 hours, today's top apps with a Block button, and the last 7 days against your old line. Read on the phone from Android's own counts; only one number per day is kept |
| **Looks** | Six themes (Graphite default) plus two from the shop, text size, reduced motion respected. Optional autoplay of the next quest |
| **Your data** | Offline. Automatic weekly backup to Downloads, export and restore, roadmap updates that keep progress |

---

## The RTR format and the forgiving importer

Roadmaps are plain JSON in the open **RTR 1.0** format. The importer is built for AI output: it pulls JSON out of any pasted text, merges every block, ignores unknown fields and repairs common mistakes. Each fix is listed as a warning.

```mermaid
flowchart LR
    T["Pasted AI replies<br/>or .json files"] --> X["Extract every JSON block<br/>(prose and fences ignored)"]
    X --> MG["Merge all blocks<br/>no part counting"]
    MG --> RP["Repair<br/>ids, links, dates, rest days,<br/>ungradable questions"]
    RP --> V{"Validate"}
    V -->|"OK"| OK(["Preview → choose start date → run"])
    V -->|"no tasks at all / broken JSON"| ER(["Plain report → Copy → back to the AI"])
```

| Reference | |
|---|---|
| Specification | [spec/RTR-SPEC.md](spec/RTR-SPEC.md) |
| JSON Schema | [spec/schema/rtr-1.0.schema.json](spec/schema/rtr-1.0.schema.json) |
| Validation rules and error codes | [spec/VALIDATION.md](spec/VALIDATION.md) |
| Updating a roadmap without losing progress | [spec/COMPATIBILITY.md](spec/COMPATIBILITY.md) |
| Convert or fix an existing roadmap with AI | [spec/prompts/generate-roadmap.md](spec/prompts/generate-roadmap.md) |
| Examples | [spec/examples/](spec/examples/) |

---

## Build from source

One Kotlin codebase builds every app. The engine and the screens are shared; only small platform pieces differ.

```mermaid
flowchart TB
    subgraph engine [":engine · pure Kotlin"]
      LD["Loader + Repair + Validator"] --> SC["Schedule · spaced repetition · scoring"]
    end
    subgraph shared [":shared · Compose Multiplatform"]
      DB[("Room database<br/>on the device")] --> UI["App(): every screen, SWIGO, themes"]
      PF{{"Platform<br/>storage · reminders · backups"}}
    end
    engine --> shared
    shared --> AND["Android<br/>widget · F*CK//DISTRACTIONS · alarms"]
    shared --> IOS["iOS<br/>local notifications · Files app"]
    shared --> DSK["Windows / macOS / Linux<br/>tray reminders"]
```

Requirements: JDK 21. Android also needs the Android SDK; iOS also needs a Mac with Xcode.

| Platform | Command |
|---|---|
| Tests (all) | `./gradlew :engine:jvmTest :admissions:jvmTest :shared:desktopTest :app:testDebugUnitTest` |
| Android | `./gradlew :app:assembleDebug` (release: `:app:assembleRelease`, key settings in `local.properties`) |
| Desktop, run | `./gradlew :desktop:run` |
| Desktop, installer | `./gradlew :desktop:packageDistributionForCurrentOS` (msi/exe on Windows, dmg on macOS, deb on Linux) |
| iOS (on a Mac) | `brew install xcodegen && cd iosApp && xcodegen && open iosApp.xcodeproj`, then Run |

Every push runs all of this in [GitHub Actions](.github/workflows/build.yml), including an iOS simulator build on macOS.

**Privacy by design:** no platform has network code, accounts or analytics. Data lives in the app's private storage:
- **Android:** app storage.
- **iOS:** Application Support, with backups in the Files app.
- **Desktop:** the user data folder, with backups in Documents/ROOT2REAL.

Design documents are in [docs/](docs/): the product requirements, architecture, database, engine flows, spaced repetition, scoring, F\*CK//DISTRACTIONS, notifications and widget, threat model and testing.

---

## Principles

- **No AI inside the app.** AI helps you *write* a roadmap; the app itself is deterministic and runs offline.
- **Measure first, then plan.** Plans come from evidence, not generic syllabi.
- **Honest numbers.** XP, progress, performance and mastery are separate; nothing untested shows as mastered.
- **Forgiving by design.** Missed work is capped and carried, never doubled. Bad days are planned for.
- **Proof beats claims.** Gates are measurable; tasks say when they're done.
- **Yours.** No accounts, no analytics, everything exportable.

## License

The app is GPL-3.0-or-later; the RTR specification and JSON Schema are CC0-1.0; the example roadmaps are CC-BY-4.0 ([ADR-0006](docs/adr/0006-licenses.md)).
