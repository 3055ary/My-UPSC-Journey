# My UPSC Journey — app scan audit

Scan date: 2026-12-19  
Branch: `arena/e5217a4c-my-upsc-journey`

## Content found

### Catalog and study metadata

- 2 default exams: UPSC and GPSC.
- 12 subjects and 225 microthemes, localized in Gujarati with English search aliases.
- `historicalQuestionCount` metadata totals **1,994**. This is catalog metadata, **not** a claim that 1,994 questions are bundled in the app.
- 7 default library folders and 8 dashboard tiles.

### PYQ content

- **20 curated Mains PYQ records** are bundled in `MainsPyqSeedBank` and are available offline.
  - GS1: 5
  - GS2: 5
  - GS3: 5
  - GS4: 3 (including one practice case study)
  - Essay: 2
  - Years: 2019 (2), 2020 (1), 2021 (1), 2022 (1), 2023 (7), 2024 (8).
- **Bundled Prelims/MCQ questions: 0.** There is no `app/src/main/assets/upsc_pyq_seed.json`; a fresh database therefore starts with an empty user PYQ bank. The app provides manual entry and offline PDF text, bulk-text and structured-batch import instead of inventing questions.
- The Mains PYQ bank is now visible without sign-in; cloud synchronization and AI model-answer generation still use the authenticated cloud path.

### Reference PDFs in the repository

These files are under `public/assets/aistudio`, **not** under `app/src/main/assets`, so they are not automatically packaged or imported by the Android app:

- `Prelims_Microthemes__2008-26__Civilsdaily__1__de947dc2.pdf` — 14 pages, 5,147,408 bytes.
- `UPSC_PRE_12_YEARS_2013-24__SOLVED_PAPER_HINDI_STUDY_WITH_DJpdf__1__987b47ad.pdf` — 404 pages, 30,795,777 bytes.

### Other implemented modules

Flashcards/Leitner review, planner and revisions, MCQ tests, OMR sheets, study library and PDF thumbnails, Mains answer writing, offline/online Mains AI evaluation, mock tests, smart notes, analytics and JSON backup/restore are present.

## Fixes included

- Prevented Firebase Auth, Credential Manager and Firestore error-reporting failures from crashing offline screens.
- Made direct Mains evaluation initialize Firestore only when a signed-in cloud operation needs it.
- Added independent, logged startup seed/worker failure handling instead of an uncaught coroutine failure.
- Added DataStore corrupted-file recovery so a damaged preferences file does not prevent app launch.
- Exposed the bundled Mains PYQ bank while Firestore is loading or unavailable.
- Corrected the inaccurate Prelims dashboard claim for both new and existing installs without overwriting custom tile titles.
- Removed crash-prone nullable assertions in PDF metadata, update validation and library note creation.
- Added CI unit/Robolectric tests to both debug and release workflows. Tests use SDK 35 because the installed Robolectric runtime does not support SDK 36; the app target SDK remains 36.

## Verification

- `testDebugUnitTest`: **59 tests passed** in GitHub Actions run `50496813884`.
- Debug APK assembly and artifact upload passed in the same run.
- Signed release is published through `.github/workflows/release.yml`, which runs the tests again before building and verifying the signed APK.
