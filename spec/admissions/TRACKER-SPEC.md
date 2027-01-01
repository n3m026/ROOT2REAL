# Admissions tracker workbook (schema 1.1)

ROOT//TO//REAL can import a university-application workbook (`.xlsx`). It turns it into:
- a document vault
- per-university checklists with readiness
- a deadline calendar
- reminders until each application is submitted

Everything is worked out on the device, and nothing is uploaded.

Start from **[Germany_Masters_Tracker_Template_v1.1.xlsx](Germany_Masters_Tracker_Template_v1.1.xlsx)**. The data in it is fictional: replace it with yours, and **always take dates from the official university pages**. The app ships no deadline data.

The parser and its rules live in [`admissions/`](../../admissions/src/commonMain/kotlin/io/github/luffy016/apply).

## Sheets

Sheets 1–4 use row 1 as exact `snake_case` headers, with no merged cells. Sheets are matched by name. Dates can be Excel dates or `YYYY-MM-DD` text.

| Sheet | Import | Key | Notes |
|---|---|---|---|
| `0_Dashboard_&_Schema` | ignored | — | For people only |
| `1_Student_Profile` | key → value | `config_key` | See below |
| `2_Global_Docs_Bucket` | yes | `doc_id` | One status per document, shared by every university that reuses it |
| `3_Uni_Shortlist` | **required** | `uni_id` | `docs_ready`, `docs_total` and `doc_readiness_pct` are recomputed, never read |
| `4_Uni_Doc_Checklist` | yes, optional | `checklist_id` | `university_name`, `effective_status` and `due_by_date` are recomputed |
| `5_Calendar_Triggers` | ignored | — | Recomputed from sheets 1 and 3 |
| `6_Custom_Events` | yes, optional | `event_id` | Your own calendar events: `title`, `event_date`, `uni_id`, `remind_days_before` (e.g. `3,0`), `color`, `notes`, `done` |
| `7_My_Checklists` | yes, optional | `list_id` + `item_id` | Your own checklists, one row per item: `list_title`, `color`, `item_text`, `done` |

Sheets 6 and 7 are written by the app's export; you don't need them in your own workbook.

### 1_Student_Profile

| `config_key` | Type | Default |
|---|---|---|
| `schema_version` | `1.0` or `1.1` | `1.0` |
| `student_name`, `target_country`, `target_intake`, `ielts_exam_or_score`, `vfs_jurisdiction` | text | `target_country` is Germany |
| `semester_start_date` | date | — (needed for expiry warnings) |
| `bachelors_cgpa`, `german_grade_bavarian` | number | — |
| `ielts_status` | `NOT_BOOKED`, `SCHEDULED`, `COMPLETED` | `NOT_BOOKED` |
| `gre_status` | `NOT_TAKING`, `SCHEDULED`, `COMPLETED` | `NOT_TAKING` |
| `aps_status` | `NOT_STARTED`, `APPLIED`, `VERIFIED` | `NOT_STARTED` |
| `remind_before_open_days` | int | 7 |
| `remind_before_vpd_days` | int | 14 |
| `nag_cadence_days` | e.g. `14,7,3,1` | `14,7,3,1` |
| `reminder_channel` | `APP_PUSH`, `EMAIL`, `WHATSAPP`, `APP_PUSH+EMAIL` | `APP_PUSH` |

The app is offline, so every channel becomes a device notification. A **Share** button sends the text to WhatsApp or email, and you press send yourself.

### 2_Global_Docs_Bucket
- **Required columns:** `doc_id` and `doc_name`.
- **Optional columns:** `category`, `required_for`, `status`, `expiry_date`, `file_name_or_url`, `notes`.
- **`status` values:** `NOT_STARTED`, `IN_PROGRESS`, `READY`, `VERIFIED`, `NOT_APPLICABLE`.

### 3_Uni_Shortlist
- **Required columns:** `uni_id`, `university_name`, `hard_deadline`. Every other column is optional:
  - `program_name`, `priority_tier`, `admission_mode`, `channel`, `fee_eur`, `min_ielts`
  - `moi_accepted` and `vpd_required` (`YES`/`NO`), `vpd_order_by_date`
  - `portal_open_date`, `target_apply_date`, `expected_decision_date`
  - `app_status`, `submitted_date`, `portal_url`, `key_gate_notes`
  - **new in 1.1:** `action_due_date`
- **`app_status` values:** `SHORTLISTED`, `DOCS_PENDING`, `VPD_ORDERED`, `VPD_RECEIVED`, `READY_TO_SUBMIT`, `SUBMITTED`, `ACTION_NEEDED` (1.1), `INTERVIEW_TEST`, `ADMITTED`, `REJECTED`, `SKIPPED`.
  - `ACTION_NEEDED` covers a fix requested after submitting: a faulty document, or uploading the VPD to a second portal. Its deadline is `action_due_date`.
- If `vpd_required` is `YES` and `vpd_order_by_date` is blank, the app estimates it as 8 weeks before `hard_deadline` and labels it "estimated".

### 4_Uni_Doc_Checklist
- **Required columns:** `checklist_id`, `uni_id`, `doc_id`.
- **Optional columns:** `requirement_name`, `source_type`, `mandatory`, `custom_status`, `spec_or_notes`.
- **`source_type`:**
  - `GLOBAL_REUSE`: the item takes its status from sheet 2, so changing a document there updates every university.
  - `UNI_CUSTOM`: the item uses its own `custom_status` (`NOT_STARTED`, `IN_PROGRESS`, `DRAFTING`, `READY`, `UPLOADED`, `NA`).
- **Readiness:** only `mandatory = YES` items count, and items marked not applicable are left out. An item is done when its status is `READY`, `VERIFIED` or `UPLOADED`.
- **No sheet, or no rows:** every university gets the 7 baseline documents (`DOC_APS`, `DOC_PASSPORT`, `DOC_PROVISIONAL_OD`, `DOC_TRANSCRIPTS`, `DOC_GRADING_SCALE`, `DOC_IELTS`, `DOC_CV`), plus a VPD item when `vpd_required = YES`.

## Validation

- **Errors stop the import:**
  - sheet 3 is missing
  - a required column or value is missing
  - an ID is duplicated
  - a hard deadline can't be read
  - the schema version is 2 or later
- **Warnings are shown, and the import goes ahead:**
  - unknown status words, which fall back to a default
  - checklist rows that point to unknown universities (skipped)
  - dates out of order, such as an expected decision before the deadline
  - estimated VPD dates

## Calendar and reminders

| Event | Date | Reminders | Stops when |
|---|---|---|---|
| Order VPD | `vpd_order_by_date` | `remind_before_vpd_days` before, and on the day | VPD ordered or received, or applied |
| Portal opens | `portal_open_date` | `remind_before_open_days` before, and on the day | applied, or the date has passed |
| Target submit | `target_apply_date` | `remind_before_open_days` before, and on the day | applied |
| Hard deadline | `hard_deadline` | on each `nag_cadence_days` day, on the day, then every 3 days for up to 30 days | applied (`SUBMITTED` or later, or a `submitted_date`) |
| Fix due | `action_due_date` | like the hard deadline | the status leaves `ACTION_NEEDED` |

All of a day's reminders arrive as one notification at 09:00. The calendar can be exported as an `.ics` file for Google, Apple or Outlook calendars.

## Any spreadsheet, through your AI

A student's sheet rarely matches this template. The app can take any layout through the student's own AI chat, without itself sending anything anywhere:

1. **Use any spreadsheet (with your AI)** shows the prompt and copies it (`TrackerAi.PROMPT` in `admissions/.../AiImport.kt`).
2. The student attaches or pastes their spreadsheet in any AI chat, adds the prompt, and sends it.
3. They copy the whole reply and tap **Paste reply**.

The prompt asks for one JSON object:

```json
{ "rtr_tracker": 1,
  "profile": { "student_name": "…", "target_intake": "Winter 2027", "semester_start_date": "2027-10-01" },
  "universities": [ { "uni_id": "U01", "university_name": "…", "program_name": "…", "hard_deadline": "2027-05-31", "priority_tier": "Core", "channel": "uni-assist" } ],
  "documents": [ { "doc_type_code": "PASSPORT", "doc_status": "READY" } ],
  "checklist": [ { "uni_id": "U01", "doc_type_code": "PASSPORT", "mandatory": "YES" } ],
  "events": [ { "event_id": "E01", "title": "…", "event_date": "2027-03-01" } ],
  "skipped": [ { "university_name": "…", "reason": "no deadline in the sheet" } ],
  "notes": [ "…" ] }
```

Keys are the column names of the sheets above, and values use the same codes. The reader finds the JSON anywhere in the pasted text (code fences, comments, trailing commas and curly quotes are fine), turns each list into its sheet, and runs the same validation as a workbook. Problems name the reply's own items ("universities #3"), "skipped" and "notes" come back as warnings, and the result merges exactly like a re-import. The AI is told to copy only what the sheet says and never invent a date.

## Re-importing and exporting

- **Re-import:** the new workbook merges into the app's data by ID.
  - New rows are added and every field is updated, **except what you changed in the app**: statuses, university dates, the profile, and universities you added by hand.
  - Your own events and checklists are kept; new ones from the file are added.
  - Rows missing from the new file are kept and reported, never silently deleted.
- **Export:** writes the same format back, with the recomputed columns filled in as values.
- **Backups:** the app's full backup includes the tracker.

## Document vault

- **Files, not just statuses:** any checklist item can keep files (up to 25 MB each, any type), stored in the app's private folder under `vault/`, with `vault/index.json` listing them.
- **Linking:** a file on a shared document (`doc_id` from 2_Global_Docs_Bucket) shows in every university whose checklist reuses that document (`GLOBAL_REUSE`). A file on a university's own item (`UNI_CUSTOM`) belongs to that checklist row only.
- **Not in the workbook or backups:** exports and JSON backups carry no file bytes. Re-imports keep vault files; a file whose document or row is gone stays in the vault and exports under `Other/`.
- **Export vault (.zip):** every file, in folders `Shared documents/<document>/` and `<university>/<requirement>/`, uncompressed.
- **Uninstalling or clearing the app's data deletes the vault.** The app says so on the Shared documents page and the first time a file is attached.
