# My UPSC Journey — app scan audit

Scan date: 2026-12-19

Branch: `arena/e5217a4c-my-upsc-journey`

Status: the current branch contains the audit/fix. The last verified published release remains `v1.0.81`; this change set has not been published as a new release.

## Content found

### Catalog and study metadata

- 2 default exams: UPSC and GPSC.
- 12 subjects and 225 microthemes, localized in Gujarati with English search aliases.
- `historicalQuestionCount` metadata totals **1,994**. This is catalog metadata, **not** a claim that 1,994 questions are bundled in the app.
- 7 default library folders and 8 dashboard tiles.

### PYQ content and provenance

- **20 curated Mains practice records** are bundled in `MainsPyqSeedBank` and remain available offline.
  - GS1: 5; GS2: 5; GS3: 5; GS4: 3 (including one practice case study); Essay: 2.
  - Years: 2019 (2), 2020 (1), 2021 (1), 2022 (1), 2023 (7), 2024 (8).
  - These are **not automatically official UPSC PYQs**. Their source/year claims require independent verification. The records use `sourceReviewStatus=PENDING`, `isOfficial=false`; the practice case uses `PRACTICE` and is explicitly labeled as not an official PYQ.
- **Bundled Prelims/MCQ questions: 0.** There is no `app/src/main/assets/upsc_pyq_seed.json`; a fresh database therefore starts with an empty user PYQ bank. The app provides manual entry and offline PDF text, bulk-text and structured-batch import instead of inventing questions.
- The Mains practice bank is visible without sign-in; cloud synchronization and AI model-answer generation still use the authenticated cloud path.

### Reference PDFs in the repository

These files are under `public/assets/aistudio`, **not** under `app/src/main/assets`, so they are not automatically packaged or imported by the Android app:

- `Prelims_Microthemes__2008-26__Civilsdaily__1__de947dc2.pdf` — 14 pages, 5,147,408 bytes.
- `UPSC_PRE_12_YEARS_2013-24__SOLVED_PAPER_HINDI_STUDY_WITH_DJpdf__1__987b47ad.pdf` — 404 pages, 30,795,777 bytes.

Static inspection found analysis/index content in the 14-page PDF and empty/garbled sampled pages in the Hindi PDF. Text extraction from these files is **not verified**. No questions were invented, extracted into a seed, seeded into Room, or exposed as official reference material. Any future import must be manual and remain reviewable rather than being labeled official automatically.

## Fixes included

- Prevented Firebase Auth, Credential Manager and Firestore error-reporting failures from crashing offline screens.
- Made direct Mains evaluation initialize Firestore only when a signed-in cloud operation needs it.
- Added independent, logged startup seed/worker failure handling instead of an uncaught coroutine failure.
- Added DataStore corrupted-file recovery so a damaged preferences file does not prevent app launch.
- Exposed the bundled Mains practice bank while Firestore is loading or unavailable.
- Corrected the inaccurate Prelims dashboard claim for both new and existing installs without overwriting custom tile titles.
- Removed crash-prone nullable assertions in PDF metadata, update validation and library note creation.
- Added CI unit/Robolectric tests to both debug and release workflows. Tests use SDK 35 because the installed Robolectric runtime does not support SDK 36; the app target SDK remains 36.
- Replaced the official-sounding Mains seed/API/UI labels with practice/provenance labels. Bundled records default to unverified; the practice case is separately identified.
- Added separate source-review and admin-verification controls. A new record can be labeled official only after explicit source review and admin verification.
- Made cloud/bundled merging non-destructive: existing cloud records win by ID and their stored verification flags are not overwritten by the bundled fallback. Admin seeding is additive only and does not overwrite existing cloud documents.
- Legacy cloud documents without the new review field retain their stored flag but are shown as **legacy/review recommended**, not as explicitly verified. New pending records cannot be promoted by storage normalization.

## Version and release metadata

- The active app updater uses the public Updates repository:
  - API: `https://api.github.com/repos/3055ary/My-UPSC-Journey-Updates/releases/latest`
  - Metadata: `https://github.com/3055ary/My-UPSC-Journey-Updates/releases/latest/download/version.json`
  - APK: `https://github.com/3055ary/My-UPSC-Journey-Updates/releases/latest/download/app-release.apk`
- Verified public `v1.0.81` metadata reports `versionCode: 81` and `versionName: "1.0.81"`. The verified signed release run was `50500882076` (job `155823743219`) at commit `28564f182c36e5b4410f877463c8d5fee7e2065a`; the debug run was `50500372297` (job `155822167022`).
- The tracked root `version.json` still contains the stale legacy values `versionCode: 20` / `versionName: "1.0.20"`; `app/applet/version.json` contains `1` / `"1.0.1"`. The legacy `app/applet` updater references the raw root URL. These are stale legacy snapshots, **not** the active app's update source. They were not used to alter the verified `v1.0.81` updater or its assets.
- The release workflow generates `version.json` from the built APK and uploads it to the private and public release repositories. No new release was requested or published for the current working-tree changes.

## Verification

- Previously verified debug CI run `50500372297`, job `155822167022`: tests, debug APK assembly and artifact upload passed.
- Previously verified signed release run `50500882076`, workflow #81, job `155823743219`: tests, signing, APK verification, metadata creation and private/public publishing passed.
- Current branch CI run `50503508661`, job `155831833188`, commit `df153f4878841a83d9d266258bdbe572f8b27bc8`: **success**; unit/Robolectric tests, debug APK assembly and artifact upload all passed.
- Local Java/Android SDK/device verification is unavailable in this environment; the CI result above is the verified build/test path for these changes.
- No device/emulator crash has been reproduced. Firebase, Credential Manager and navigation issues remain audit leads rather than proven crashes.
