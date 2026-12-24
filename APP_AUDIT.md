# My UPSC Journey — app scan audit

Scan date: 2026-12-19

Branch: `arena/e5217a4c-my-upsc-journey`

Status: the current branch contains the audit/fix and a non-destructive restoration merge from `v1.0.79`. Restoration release `v1.0.83` was published from commit `a93d0aa57056974ae2018c808c8e42afe6f592ad`; subsequent documentation-only updates do not change the published APK.

## Content found

### Catalog and study metadata

- 2 default exams: UPSC and GPSC.
- 12 subjects and 225 microthemes, localized in Gujarati with English search aliases. (Update: the bundled seed port adds subjects 13 `તર્ક` and 14 `કરંટ અફેર્સ`, bringing the catalog to 14 subjects; microthemes stay at 225.)
- `historicalQuestionCount` metadata totals **1,994**. This is catalog metadata, **not** a claim that 1,994 questions are bundled in the app.
- 7 default library folders and 8 dashboard tiles.

### PYQ content and provenance

- **20 curated Mains practice records** are bundled in `MainsPyqSeedBank` and remain available offline.
  - GS1: 5; GS2: 5; GS3: 5; GS4: 3 (including one practice case study); Essay: 2.
  - Years: 2019 (2), 2020 (1), 2021 (1), 2022 (1), 2023 (7), 2024 (8).
  - These are **not automatically official UPSC PYQs**. Their source/year claims require independent verification. The records use `sourceReviewStatus=PENDING`, `isOfficial=false`; the practice case uses `PRACTICE` and is explicitly labeled as not an official PYQ.
- **Bundled Prelims/MCQ questions: 0 at scan date.** There was no `app/src/main/assets/upsc_pyq_seed.json`, so a fresh database started with an empty user PYQ bank. (Update: the seed port adds `app/src/main/assets/upsc_pyq_seed.json` with 2,091 reviewable rows — 1,085 GPSC Reasoning rows (`NEEDS_REVIEW`/`VERIFIED`, no fabricated answers) plus 1,006 UPSC Prelims 2013–24 rows, all `NEEDS_REVIEW` and microtheme-linked — loaded by `PyqSeedLoader` at seed version 9 with content-hash dedupe. The manual entry and offline PDF text, bulk-text and structured-batch import paths are unchanged.)
- The Mains practice bank is visible without sign-in; cloud synchronization and AI model-answer generation still use the authenticated cloud path.

### Reference PDFs in the repository

These files are under `public/assets/aistudio`, **not** under `app/src/main/assets`, so they are not automatically packaged or imported by the Android app:

- `Prelims_Microthemes__2008-26__Civilsdaily__1__de947dc2.pdf` — 14 pages, 5,147,408 bytes.
- `UPSC_PRE_12_YEARS_2013-24__SOLVED_PAPER_HINDI_STUDY_WITH_DJpdf__1__987b47ad.pdf` — 404 pages, 30,795,777 bytes.

Static inspection found analysis/index content in the 14-page PDF and empty/garbled sampled pages in the Hindi PDF. Text extraction from these files is **not verified**. No questions were invented, extracted into a seed, seeded into Room, or exposed as official reference material. Any future import must be manual and remain reviewable rather than being labeled official automatically.

## Fixes included

- Restored the feature-rich `v1.0.79` tree non-destructively: document translation, live 3D mind map, box-based study planning, verbatim PDF/photo PYQ import and sanitization, background tasks/installer receiver, Gemini fallback/API-key UI, and the complete Likho evaluation workflow with annotated sheets, PDF export and local history.
- Restored navigation/dashboard entry points and retained the newer Auth, offline, provenance and updater fixes; no `v1.0.79` file is missing from the restored tree.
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
- Current public `v1.0.83` metadata reports `versionCode: 83` and `versionName: "1.0.83"`. The verified signed release run was `50511733770` (job `155857322890`, workflow #83) at commit `a93d0aa57056974ae2018c808c8e42afe6f592ad`.
- Current private release: `https://github.com/3055ary/My-UPSC-Journey/releases/tag/v1.0.83`. Public Updates release: `https://github.com/3055ary/My-UPSC-Journey-Updates/releases/tag/v1.0.83`. Both API records report APK size 8,662,878 bytes and SHA-256 `08d324fa589f8d095ff4d644a9ef612cc219cb32bf98ae9be1c6dd81424abe61`; `version.json` is 261 bytes with SHA-256 `34e8356768efdf38e1488ec771d398d35304bb9b613d34beba236ead99262245`.
- Previous public `v1.0.82` metadata reported `versionCode: 82` and `versionName: "1.0.82"`; its signed release run was `50505225191` at commit `c732927242e639c882b216daf1e42cb20889ac2c`.
- The tracked root `version.json` still contains the stale legacy values `versionCode: 20` / `versionName: "1.0.20"`; `app/applet/version.json` contains `1` / `"1.0.1"`. The legacy `app/applet` updater references the raw root URL. These are stale legacy snapshots, **not** the active app's update source. They were not used to alter the active updater or its release assets.
- The release workflow generates `version.json` from the built APK and uploads it to the private and public release repositories. `v1.0.83` was published through run `50511733770`; the tag points to the exact built commit `a93d0aa57056974ae2018c808c8e42afe6f592ad`, and a later audit-documentation commit does not alter that release.

## Verification

- Published restoration release run `50511733770`, job `155857322890`, commit `a93d0aa57056974ae2018c808c8e42afe6f592ad` (`v1.0.83`): **success**; unit/Robolectric tests, signed release build, APK signature/version verification, metadata creation and private/public publishing all passed. Public `version.json` was independently fetched and confirmed as code `83` / name `"1.0.83"`.
- Restoration debug CI run `50509357144`, job `155849970614`, commit `974947c692f0c6e5df3c2ae3e7f73b6bed636604`: **success**; all 151 unit/Robolectric tests, debug APK assembly and artifact upload passed. The restoration merge is commit `0857a2f`; follow-up commits only fixed restored updater cleanup/test SDK compatibility and added test diagnostics.
- Previously verified debug CI run `50500372297`, job `155822167022`: tests, debug APK assembly and artifact upload passed.
- Previously verified signed release run `50500882076`, workflow #81, job `155823743219` (`v1.0.81`): tests, signing, APK verification, metadata creation and private/public publishing passed.
- Current branch debug CI run `50503508661`, job `155831833188`, commit `df153f4878841a83d9d266258bdbe572f8b27bc8`: **success**; unit/Robolectric tests, debug APK assembly and artifact upload all passed.
- Published release run `50505225191`, job `155837170261`, commit `c732927242e639c882b216daf1e42cb20889ac2c`: **success**; tests, signing, APK verification, metadata creation and private/public publishing all passed for `v1.0.82`.
- Local Java/Android SDK/device verification is unavailable in this environment; the CI results above are the verified build/test path for these changes.
- No device/emulator crash has been reproduced. Firebase, Credential Manager and navigation issues remain audit leads rather than proven crashes.

## Notebook Digitization + Global TTS (Modules 1–10)

- Added a new **"મારી ચોપડી / Notebook Digitization"** section (MoreHub category 6): hub list with create/rename/delete, offline search screen (Room FTS4 + LIKE fallback, Unicode NFC), and a privacy/settings screen with OCR-engine badges and an explicit free-cloud consent toggle (default OFF, persisted).
- Offline OCR engine abstraction: `OcrEngine` interface with `TesseractOcrEngine` (tesseract4android 4.9.0, `guj`/`hin`/`eng` traineddata assets shipped in APK, copied to app-private filesDir) and optional `CloudVisionOcrEngine` wrapping the existing free-tier `MainsAiService.extractHandwrittenText` (App Check path, no API key in APK). The WorkManager worker (`NotebookOcrWorker`) tries cloud only with per-run consent and always falls back to offline so pages are never lost.
- Pipeline: Import (camera intent via existing FileProvider / SAF multi-image / PDF render) → Preprocess (`ImagePreprocessor`: resolution, smoothing, grayscale+contrast, conservative deskew) → OCR → Normalize (NFC + lowercase for search) → Store (Room) → Export. Batch progress (total/completed/pending/failed/deferred), retry of failed pages, cancel, offline-safe.
- Room v11 migration is additive only (`MIGRATION_10_11`): `notebooks`, `notebook_pages` (FK → notebooks, ON DELETE CASCADE), FTS4 content-table `notebook_search` with `tokenize=unicode61` (Gujarati/Hindi words must tokenize) and insert/update/delete sync triggers. No existing table, index, or PYQ data is touched; no destructive migration.
- Side-by-side verification screen (image + editable text, view/edit modes, undo/redo history kept in the ViewModel, reset-to-original, original `extractedText` never overwritten, low-confidence warning with engine confidence).
- Genuine searchable PDF export (`SearchablePdfGenerator`): preserves every original page image in order at its own size and overlays an invisible (alpha 0) Unicode text layer positioned from stored OCR word boxes, using bundled Noto Sans Gujarati/Devanagari fonts. Also TXT and DOCX (hand-built minimal OOXML) exports preserving headings/paragraphs/page markers. Exported files are shared via the existing FileProvider.
- ONE global `GlobalTtsManager` (native `android.speech.tts`): single session (new read stops old), pause/resume/replay/stop, speed 0.5–2.0× applied live and persisted, gu-IN/hi-IN/en-IN selection with voice-missing state + install intent, sentence-level highlight (`TtsReadableText`), chunked batches of sentences, init-failure retry. The flashcards screen's private `TextToSpeech` instance was removed and now uses the global manager. Speakers now cover all nine reading-surface types from the spec: PYQ detail (question + options + answer + explanation), flashcards, notebook page reader (view mode with sentence highlight), microtheme detail (name + notes), history capsules, current-affairs cards, previous-papers/model-paper groups, the active mock-test question, and the AI smart-notes viewer. List cards use a compact play/pause speaker; detail surfaces use the full control row (play/pause, replay, speed, language). Reading language defaults to ગુજરાતી; when the device is online the natural neural (AI) voice for the selected language is preferred (local voice offline). All text is centrally sanitized by `TtsTextSanitizer` before speech — markdown/heading/list markers, links, HTML, URLs, emoji and symbol glyphs are stripped so only real words and sentences are spoken, while Gujarati/Hindi matras and the danda are preserved. Outside-app reading: an ongoing `mediaPlayback` foreground service + low-importance notification (status bar / lock screen) with play-pause, replay-from-start and stop controls, master switch in Settings ("વાંચન બહાર પણ દેખાય", POST_NOTIFICATIONS requested on first read). Tap-to-read: tapping any sentence in the notebook page reader starts reading exactly from that sentence; pause resumes in place, replay starts over. Speakers also cover PYQ pack practice, MCQ tests, the mistake notebook and translated document pages.
- TTS speed lives in `GlobalTtsManager`'s own `SharedPreferences` (single source of truth) rather than `UserPreferencesRepository`, to avoid two preferences for one value.
- Tests: `NotebookDigitizationTest` (Robolectric) covers Unicode normalization stability, FTS query building, sentence chunking, script/language mapping, TXT/DOCX structure and XML escaping, word-box serialization, and executes `MIGRATION_10_11` against a fresh DB verifying tables, indexes, triggers, FTS round-trip on UPDATE/DELETE and Gujarati unicode61 tokenization. Native OCR libraries are never loaded in unit tests (fake/pre-check only).
- Manual/device validation still required (no local device in this environment): camera capture flow, PDF import of a multi-page file, end-to-end OCR accuracy per language, searchable-PDF text selection in a PDF viewer, DOCX opening in Word/LibreOffice, and TTS voice availability prompts on a device without Gujarati voices.

## Unified Question Bank & Verification (2026-12-22)

- **PYQ Bank** (`pyq_bank`, entry from the PYQ hub) is the single place showing **all** questions — seeded and imported — with filters for search, exam, subject, microtheme, topic, year, attempt status, and verified/unverified status chips (`matchesVerificationFilter`, unit-tested in `PyqVerificationFilterTest`).
- `verificationStatus` (VERIFIED / NEEDS_REVIEW / NOT_VERIFIED / UNVERIFIED) can be set on any question from the bank card quick-toggle, by tapping the badge on the question detail screen, or via the bulk-edit dialog; `needsReview` stays in sync.
- The same state is visible everywhere through the shared `VerificationBadge`: PYQ bank, question detail (incl. linked PYQs), pack practice, MCQ tests, mistake notebook, previous papers, and the standalone linked-PYQs screen.

## Stability, Icon & Read-Aloud Fixes (2026-12-22)

- **Crash fix**: `TtsReadingService` now starts the foreground service at most once (first show, while foreground); every later sentence/pause update only re-posts the notification. A refused background start (Android 12+ `ForegroundServiceStartNotAllowedException`) falls back to a plain notification whose actions still work (user taps are exempt). `hide`/`requestStop` also catch and clean up.
- **Resume-in-place fix**: TTS progress callbacks (`onStart`/`onDone`/`onError`) are ignored while user-paused (no more stale callbacks flipping state), and resume flushes the engine queue before re-enqueueing from the exact paused sentence.
- **Tap-to-read extended**: notebook page reader (view mode) and PYQ detail (question text + explanation) start reading from the tapped sentence via `TtsReadableText` (same session key as the speaker button).
- **App icon**: launcher icons (legacy PNGs for API 24–25, adaptive icon for26+) replaced with the provided "Exam PREPARATION" badge artwork; adaptive background is the sampled deep purple `#3A1E5C`, foreground `@mipmap/ic_launcher_fg` at all densities.
- Verification quick-row (બધા / ✓ વેરિફાઇડ / ✕ અનવેરિફાઇડ / … ચકાસણી) now sits directly under the PYQ bank search field (synced with the status chips row), and `VerificationBadge` covers the MCQ review list, practice results, microtheme linked-PYQ cards and the microtheme link picker as well — 15+ question surfaces total.

## 2026-12-22 — Practice annotations + verification defaults

- **Practice annotations (PR #22):** in the instant-check practice review state
  (after the option is ticked and answer + explanation show), the question,
  options and explanation accept sentence highlights (4 colors), freehand pen
  strokes (4 colors) and attached photos. Toolbar appears only in that revealed
  state; annotations persist per question (`question_annotations`, migration
  11→12) and reappear on every attempt. Photo files live in app-private
  `filesDir/q_annotations/`.
- **Verification defaults:** all existing questions are reset to
  `NOT_VERIFIED` (migration 12→13); every creation path (bundled seed, PDF
  importer, offline drafts, manual add dialog) now inserts `NOT_VERIFIED`.
  `VERIFIED` is reachable only through the user's explicit action (editor
  checkbox, quick-toggle, bulk edit).

## 2026-12-22 — Annotation v2: selection highlights, palette + light/dark, per-item remove

- **Select-to-highlight**: with the highlight tool active, dragging across the
  question / options / explanation highlights exactly the selected characters
  (word/sentence/line). Tap removes the highlight under the finger; tapping
  plain text adds a whole-sentence highlight. Ranges are stored per block with
  alpha; pre-range (sentence) records still render and stay removable.
- **Palette + shade**: 6 colors — blue, કેસરી (saffron), yellow, red, green,
  black — with an આછું–ઘાટું alpha slider (0.2–1.0) for both highlight and pen.
- **Per-item remove**: tap a pen stroke to delete just that stroke; ✕ on a
  photo thumbnail removes that photo; toolbar ✕ કાઢો still clears everything.
- **Surfaces**: practice instant-check review (post-tick), MCQ test reveal card,
  MCQ result review list, practice result cards — all persist per question.

## 2026-12-22 — TTS resume/tap fixes + app-wide crash sweep

- **Tap-to-read starts at the tapped sentence**: speech now splits the RAW
  text first (identical to the UI's sentence split) and sanitizes each
  sentence afterwards. The old pipeline sanitized the whole text before
  splitting, which collapsed newlines, shifted sentence indices, and made
  taps/highlights land on the wrong sentence.
- **Pause→resume and tap actually start**: speak() calls issued immediately
  after stop() can be swallowed by Google's engine; enqueues are now posted
  80ms after the stop with a sequence guard (start, resume, replay, speed and
  language re-queues all covered).
- **Crash sweep (whole app)**:
  - annotation highlight ranges are exclusive-end and clamped to the text
    length — a drag to the end of text could style one char past the end and
    crash text layout on recomposition/scroll;
  - practice & MCQ phases no longer index an empty question list
    (`coerceIn(0, -1)` IllegalArgumentException when the bank emptied);
  - Mains AI evaluation guards an empty result list (no `first()` on empty);
  - audited remaining `!!`, `.first()`, `.lastIndex` and index sites — all
    other hits are guarded (documented in session notes).

## 2026-12-22 — Mains AI: topper-copy study (learned benchmark) + diagram-mandated model answers
- **Feature (user request):** upload a topper's answer copy → AI studies it → its characteristics/keywords/strengths/shortcomings are extracted and persisted → every future evaluation and model answer is calibrated against that learned benchmark (evaluation method keeps upgrading).
- New `data/mains/MainsTopperInsightStore.kt`: file-JSON store (mutex, latest-per-paperType, MAX 8, offline-first) holding `TopperCopyInsights` (summary, styleTraits, keywords, strengths, weaknesses, structureNotes, presentationFeatures, diagramUsage) + pure `promptBlockFor()` for prompt injection.
- `MainsAiService`: `topperStudySchema` + dedicated system prompt + primary/fallback vision models; `analyzeTopperCopy(pages, paperTypeCode, onStatus)` (user-API direct path or Gemini stream, blank-response guard) + top-level `parseTopperInsightsJson()` (markdown-fence tolerant, org.json). Learned benchmark injected into **both** evaluation prompts (handwritten vision eval + typed `evaluateAnswer`) at user-prompt level: calibrate marks/gaps/beforeAfterUpgrades/diagramSuggestion/modelAnswer vs the topper standard. `MainsEvaluationWorker` model answers benefit automatically.
- **Model answers upgraded:** extracted top-level `buildMainsModelAnswerPrompt()` now MANDATES ≥1 clearly labeled diagram inside a fenced ```text box with a title (📊 flowchart/hub-spoke/timeline/table/map), subheadings + bold keywords + exam-grade structure, and mirrors the learned topper benchmark when present; same diagram mandate added to vision + text evaluation `modelAnswer` instructions. Prompt version `v3.0-topper-benchmark-2026` → `v3.1-topper-copy-study-2026`.
- **Rendering:** `parseMarkdownAnnotatedString` now renders fenced code blocks as monospace (fence markers hidden) so diagram boxes display as real boxes in model answers/feedback (existing markdown test unaffected — no fences in its input).
- **UI:** "🏆 ટોપર કોપી અધ્યયન (વૈકલ્પિક)" card on the Mains evaluation Upload step — 6-photo picker (`PickMultipleVisualMedia`), live progress/error, persisted insight summary + 🔑 keywords + ✅ strengths + ⚠ shortcomings, "upgrades future evaluations" note. VM: `TopperStudyState` in eval bundle, init-load of stored insights, `analyzeTopperCopy(uris, paperType)` via `MainsVisionOcrService.loadBitmapsFromImageUris`.
- **Tests:** `MainsTopperInsightTest` (Robolectric) — store save/latestFor/latestAny roundtrip, `promptBlockFor` content, `parseTopperInsightsJson` full-field + malformed-failure, `buildMainsModelAnswerPrompt` diagram-fence/📊/learned-benchmark presence and absence.

## 2026-12-22 — Language Papers in SELECT PAPER CATEGORY + language-bound verification (ભાષા પ્રમાણે ચકાસણી)
- **User request:** add Language Papers to "SELECT UPSC PAPER CATEGORY" — (1) English, (2) Gujarati — with verification that follows the selected language.
- **New category:** `PaperCategory.LANGUAGE` + `MainsPaperType.LANG_EN` (Paper B • English) / `LANG_GU` (Paper A • Gujarati). Category grid is now 2×2 (GS / Essay / Optional / 🌐 Language); Step-2 shows the two paper pills plus a teal "ભાષા પ્રમાણે ચકાસણે: <lang>" info card. `safeSelectedPaper` no longer coerces language papers to GS1 (was a hard blocker).
- **Language binding (core):** `EvaluationSetupConfig.languageOption` now derives from the paper for LANGUAGE category (LANG_EN→EN, LANG_GU→GU) — stale/manual `languageCode` cannot win. This single override drives OCR language, typed `evaluateAnswer(languageOption=…)`, vision eval `config.languageOption`, model-answer language, and the Step-1 language chips highlight.
- **Language-aware prompts:** new top-level `languagePaperSectionFor(paperType)` injected into BOTH evaluation prompts (vision + typed): LANGUAGE PAPER MODE block — grammar/spelling/syntax/vocabulary/idiom/register as core criteria, comprehension/précis/translation fidelity + word-limit + format checks, all feedback/modelAnswer in the paper's language. `buildMainsModelAnswerPrompt` gained `languagePaperNote` (default "") so model answers follow the same rules; `generateEvaluationModelAnswer` resolves `record.paperType` string → enum and passes it.
- **Scoring:** `expectedRubricSpec` LANGUAGE branch (Language Accuracy 30 / Comprehension-Demand 25 / Vocabulary-Idiom 20 / Structure 15 / Word-Limit-Format 10 = 100); `topperBenchmarkBand` LANG_EN/LANG_GU → 0.48–0.62; `resultToRecord` default `paperCategory` now maps LANG_* → "LANGUAGE"; `resolvedPaperDisplay` + `contextBadge` + `effectivePaperTypeForFirestore` + wizard scope heading handle the new category; deep-link `initialCategory` maps LANG_* → LANGUAGE.
- **Tests:** `MainsLanguagePaperTest` (6 tests) — language binding (incl. stale languageCode override), firestore/badge/display mapping, language-focused rubric = 100, topper band sanity, section language-specificity, model-answer prompt note presence/absence.

## 2026-12-22 — PYQ Bank: "🔁 ડુપ્લિકેટ" separate-view toggle button
- **User request:** if duplicate questions exist, add a selectable button that shows them separately.
- **Detection (pure, unit-tested):** `pyqDuplicateKey()` normalizes question text (lowercase, punctuation→space, whitespace collapse) and `pyqDuplicateIds()` groups clusters of ≥2 with the same normalized text (blank texts ignored) — catches imports saved with `DuplicateResolution.SAVE_SEPARATE`.
- **UI (PyqBankScreen):** conditional FilterPill **"🔁 ડુપ્લિકેટ (n)"** (appears only when the current filtered list contains duplicates; testTag `dup_separate_toggle`). OFF → identical to today's flat list. ON → list splits: normal questions first, then a pink-accent **section header card** ("ડુપ્લિકેટ પ્રશ્નો (n) — અલગ બતાવેલા" + delete hint pointing at select mode), followed by the duplicate questions, each card badged "🔁 ડુપ્લિકેટ — આ પ્રશ્નની બીજી કોપી અલગ બતાવેલી છે". Implementation: `displayMain`/`displayDup` split over `filtered` (all other filters/search/sort still apply), header as its own LazyColumn item, stable distinct keys (`id` vs `dup_<id>` vs header).
- **Tests:** `PyqDuplicateFilterTest` (5 tests) — key normalization (case/punct/whitespace), distinct questions → no dups, mixed cluster → only cluster members, blank texts ignored, cluster-of-three.

## 2026-12-22 — .txt pack import: crash guard + option-capture fix + verbatim guarantee
- **User request (3 parts):** (1) find & fix the cause of the ongoing app crash, (2) in pack import, attaching a .txt file fails to capture some questions' options, (3) make it so whatever is in the file gets uploaded exactly as-is.
- **Crash cause (code-audit; no device logs available):** `UpscApplication.applicationScope` was a bare `CoroutineScope(SupervisorJob() + Dispatchers.IO)` with **no CoroutineExceptionHandler**, and the pack-import save paths (`saveSelectedOfflineDrafts`, `approveAndImportPreview`) ran unguarded — any exception while building/saving imported drafts (Room transaction, JSON encoding, hashing) reached the default uncaught handler and **killed the process**: the "app crashes during/after import" class of reports. Fix: (a) global `backgroundErrorHandler` installed on applicationScope (Log.e + main-thread toast — failure is surfaced, never fatal), (b) both import-save bodies wrapped in `try / catch CancellationException / catch Exception` with a user-visible Gujarati error and proper background-task error completion (no stuck notification).
- **Option-capture fix (both offline parsers, `OfflinePyqParsers`):** one shared option-line regex now accepts `A:` / `A -` / `A –` / `A —` and numbered `(1)` / `1.` / `1)` markers in addition to `(A)` / `A.` / `A)` / `(a)` / Gujarati `(ક)`; the block parser's no-space `A)text` gap (`\s+` requirement) is gone. Numbered markers are only trusted in an explicit OPTIONS/OPT section or when the record has **no letter options and no statements lead-in** — so numbered statement lists (`1. First statement` … with (a)–(d) options) and question numbers are never eaten as options, and STATEMENTS sections stay letter-only. `recordHasLetterOptions` stops at the first ANSWER/EXPLANATION/NOTES marker so an "A." inside an explanation cannot mask a numbered-option record.
- **Verbatim guarantee:** captured text is the raw line minus its marker — `optionTextFromMatch` only edge-trims; no new normalization/rewording anywhere. Structured-text path never ran the cleaner; bulk paste runs `preserveVerbatim=true` (cleaner skipped, only newline normalization + inline split).
- **Tests:** `PyqTxtOptionCaptureTest` (9 plain-JVM tests): colon/dash/no-space letter markers captured verbatim; numbered options captured when the record has no letters; tagged STATEMENTS keep numbered lines out of options; tagless statement lists stay inside the question; Gujarati `(ક)` slot mapping; ₹/parenthesis text byte-identical; block parser no-space `A)Mars` (the reported gap); block numbered options; classic `(a)`/`A.` regression after the regex refactor.

## 2026-12-22 — .txt import follow-up: bare-digit options erased by page-noise heuristic
- **User's exact sample failed:** `QUESTION: 60. …` / `OPTIONS:` / `A. 1 … B. 3 … C. 5 … D. 4` / `ANSWER: B` / `END QUESTION` imported with **all four options empty**.
- **Root cause:** `PyqOptionAndNoiseSanitizer.standalonePagePatterns` treats a line that is only `\d{1,4}` as a page marker — so `cleanNoiseFromText("1")` silently erased every option value that is a bare number. Counting/crore/lakh questions (options `1`, `4`, `500`…) lost ALL options on every path (structured .txt, bulk paste, PDF, AI — all run `sanitizeDraft`).
- **Fix:** `cleanNoiseFromText` now early-returns verbatim when the **whole value** is only a number (`^\s*\d{1,4}\s*$`) — a whole-field bare number is an answer choice, never a page marker. Multi-line values are untouched: stray page digits *inside* a longer option/question/explanation are still stripped exactly as before (page numbers appear beside content, not as the entire value).
- **Test:** `PyqTxtOptionCaptureTest.structuredUserSampleWithBareNumberOptionsIsNotEatenByPageNoiseHeuristic` — the user's sample verbatim (Gujarati stem, blank-line-separated tags, `END QUESTION`) asserting options `1/3/5/4` + answer B survive import.

## 2026-12-23 — PYQ preview: "ડુપ્લિકેટ નથી (ઉમેરો)" confirm → save as a successful new question
- **User request:** the preview correctly flags duplicate questions, but after the user confirms a flagged question is NOT a duplicate it must become addable as a successful question.
- **New resolution:** `DuplicateResolution.NOT_DUPLICATE("ડુપ્લિકેટ નથી (ઉમેરો)")`, shown as the first pill of the dup-action row. `finalizeDraftStatus`: NOT_DUPLICATE (like SAVE_SEPARATE) no longer yields `DUPLICATE_QUESTION` — the chip flips to "સફળ (Parsed)", the stats line updates (પસંદ/સફળ counts), and the reason line becomes "✓ ડુપ્લિકેટ નહીં — નિશ્ચિત; નવા પ્રશ્ન તરીકે ઉમેરાશે". Non-SKIP resolutions auto-select (existing `setDuplicateResolution` policy).
- **Save path:** new `OfflinePyqDraft.forceSaveAsSeparate` (`isDuplicate && resolution ∈ {SAVE_SEPARATE, NOT_DUPLICATE}`) now drives `saveSelectedOfflineDrafts` — on a content-hash collision the import inserts a NEW row (modified hash) instead of skipping, so the confirmed question actually lands in the bank; non-colliding hashes insert normally.
- **UI:** the "ડુપ્લિકેટ ક્રિયા" pill row moved from the card bottom to directly under the badge/status reasons so the confirm action is visible without scrolling past options/answer.
- **Tests:** `PyqDuplicateResolutionTest` (6 plain-JVM): NOT_DUPLICATE → SUCCESS + selected + force-separate + confirmation reason; SAVE_SEPARATE regression; SKIP stays blocked/unselected; REVIEW keeps status + selection; manual deselection survives re-finalization (checkbox stays authoritative); plain questions never force separate.

## 2026-12-23 — CI: release runs #119/#120 failed on Robolectric dependency-fetch flakes → retry + cache
- **User report:** GitHub run #120 ("Merge pull request #30" → Automatic Release, 5617cab) failed at "Run unit and Robolectric tests" (annotation: "Process completed with exit code 1").
- **Root cause:** Robolectric 4.16.1 downloads `android-all` jars from Maven Central **at test runtime** via `MavenArtifactFetcher` (plain `HttpURLConnection`) into `~/.m2` — a transient network failure fails the entire job. The identical signature was captured on PR run 51288807227 (`MavenArtifactFetcher.java:129` + `java.io.IOException at HttpURLConnection.java`), and release runs failed twice (#119 on `3badc28`, #120 on `5617cab`) while same-SHA build runs passed both times — a per-runner network flake, **not** a code/test failure (the same 232 tests are green on the same content).
- **Fix (both `release.yml` and `android-build.yml`):**
  - `actions/cache` for `~/.m2/repository/org/robolectric` (keyed on `gradle/libs.versions.toml`, restore-prefix) — warm runs skip the download entirely.
  - The test step now retries **only** when the failure matches a dependency-fetch signature (`MavenArtifactFetcher|UnknownHostException|SocketTimeoutException|Connection reset|Connection refused|repo1.maven.org`), up to 3 attempts with 15s backoff; genuine test failures fail fast and are surfaced as `::error::` annotations (the release workflow previously surfaced no test errors at all).
  - `release.yml` gains `gradle/actions/setup-gradle@v6` for parity with the build workflow.

## 2026-12-23 — Bundled PYQ bank removed (seed-only purge) + analysis: multi-exam, TOP80/coverage, year graph
- **User request (4 parts):** (1) delete the questions that ship with the app — clarified via Q&A: **only the bundled seed**, user-added/imported rows stay; (2) counts shown after the user adds questions must be accurate; (3) Exam multi-select + top 10/20/80% syllabus coverage — clarified: on the **PyqMicrothemeAnalysis** screen; (4) year-wise graph showing the differences across years (ANALYSIS).
- **Seed removal (bundled rows only):** `upsc_pyq_seed.json` moved from `app/src/main/assets` to `app/src/test/resources` (no longer packaged in the APK); `PyqSeedLoader.seedVerifiedPyqsIfPresent` and `resolveSeededPyqTopicIds` deleted. `ensureInitialSeedData` now gates on `BundledSeedHashes.PURGE_VERSION` (10): once per device it runs `purgeBundledSeedQuestions()` — chunked `DELETE … WHERE contentHash IN (…)` over the 2,091 bundled-row hashes (registry generated from the asset with the exact import normalization; cascade FKs clear microtheme links, annotations and practice answers with the rows). User imports and manual adds carry other hashes (force-saves carry a suffixed hash) and are never matched. `computeQuestionHash` extracted to `QuestionHashes.compute` (byte-identical; repository delegates so every call site is unchanged).
- **Accurate counts:** the analysis screen no longer falls back to `microtheme.historicalQuestionCount` when a theme has zero linked questions — `PyqAnalysisLogic.buildStats` always reports the real linked-question count, so numbers track what the user actually adds. Catalog screens that explicitly label values "historical/PDF metadata" are untouched (honest metadata).
- **Analysis screen:** (a) **Exam multi-select** pills (`selectedExamIds`, empty = all exams; rows without examId match by examName/shortCode) scoping stats, coverage and the year graph; (b) hero-card coverage line "સિલેબસ કવરેજ: X% (Y/Z થીમ્સ • 80% ટાર્ગેટ)" (green at ≥80%); (c) new **TOP80** chip + header label (chip row now horizontally scrollable); (d) `YearDistributionCard` — Canvas bar chart per examYear with count labels (≤16 years), thinned year labels and an avg/peak summary line, showing year-to-year differences for the current exam selection.
- **Tests:** `PyqAnalysisLogicTest` (7 plain-JVM: actual-counts-only, attempt stats, multi-exam narrowing, legacy label matching, TOP80/ALL, coverage rounding, year distribution incl. exam filter + year-0 exclusion); `ReasoningSeedTest` → registry completeness (every one of the 2,091 asset rows hashes into `BundledSeedHashes.ALL`; asset now read from test/resources); comprehensive Robolectric test rewritten (fresh install ships **0** PYQs; user rows survive forced purge re-runs; a bundled-hash row IS purged).

## 2026-12-23 — Settings: "APK + પૂર્ણ Clone" (APK download button + complete clone ZIP export/import)
- **User request:** a button on the Settings & Data Backup screen that yields a downloadable APK carrying their complete data — an exact clone of their installed app for a friend, "nothing left out". Clarified via Q&A: since an APK can never contain runtime user data (and baking it via CI would expose personal data through public-repo artifacts), the chosen approach is **two files**: the release APK + a complete **Clone ZIP**.
- **APK button:** `APK ડાઉનલોડ` opens `https://github.com/3055ary/My-UPSC-Journey/releases/latest/download/app-release.apk` (GitHub's `/latest/download/…` redirect — verified 302 → current tag) in the browser.
- **Clone ZIP (export):** new `AppRepository.exportCloneZip(OutputStream)` writes `snapshot.json` (the full `UpscFullBackup`) + `README.txt` (Gujarati friend-setup steps) + **every file under filesDir** (library PDFs, images, thumbnails, notebook page photos, annotation photos). Saved via SAF `CreateDocument("application/zip")` (`my_upsc_clone_<date>.zip`) — stays on-device/share-sheet, never uploaded.
- **Clone ZIP (import):** `AppRepository.restoreCloneZip(InputStream)` extracts `files/**` into filesDir (zip-slip guarded), rewrites **foreign device paths** (`/data/data/…/files/` and `/data/user/<id>/…/files/`) anywhere inside snapshot.json — library rows, notebook `originalImagePath`, question `imagePathsJson`/`richMediaJson`, annotation `photosJson` — to this device's filesDir (idempotent on same device), then runs the full DB restore.
- **Backup completeness gaps closed:** `UpscFullBackup` now also carries `questionAnnotations` (highlights/strokes/photos), `notebooks`, `notebookPages` (FTS `notebook_search` rebuilds via content-entity triggers); new DAO sync getters (`QuestionAnnotationDao.getAllSync/upsertAll`, `NotebookDao.getAllSync`, `NotebookPageDao.getAllSync`). Older JSON backups still decode (new fields default).
- **UI:** new gold-accented card on Settings: "APK + પૂર્ણ Clone (આખી એપ મિત્રને આપો)" with `APK ડાઉનલોડ` / `Clone ZIP બનાવો` / `Clone ZIP રિસ્ટોર કરો` (testTags `apk_download_btn`, `clone_zip_export_btn`, `clone_zip_restore_btn`); background-task progress via existing `AppBackgroundTaskType.BACKUP_RESTORE`.
- **Honest scope note:** UI settings (theme/font/targets/reminders — DataStore preferences) are NOT in the pack; the ZIP README says so.
- **Test:** `ClonePackRoundTripTest` (3 Robolectric): full round-trip (PYQ + annotation + notebook/page + library PDF/thumbnail → zip entries → wipe blobs → restore → rows + bytes back), foreign-path remap + idempotency, old-JSON backward decode.

## 2026-12-23 — PYQ microtheme analysis: subject multi-select, year filter, per-card breakdowns + comparison, Top-N box
- **User request (Gujarati, screenshot of "સંપૂર્ણ PYQ માઇક્રો થીમ એનાલિસિસ"):** (1) subjects selectable along with the exams; (2) every microtheme card carries complete info comparable across cards (which years, which exams, how many questions, from where, what type); (3) a box where the microtheme count is written — based on the selected exams AND years — showing how many questions those themes contain and what % of the selection they cover, with the list sorted most→least questions.
- **Year multi-select pills:** distinct `examYear`s (desc) from the loaded bank, empty = all. Narrows `buildStats` linked questions, the year graph and the top-N scope denominator.
- **Subject multi-select:** `selectedSubjectIds: Set<Long>` (empty = all) replaces the single-select strip; pills toggle independently of the exam pills.
- **Per-card breakdown:** `MicrothemePyqStat` gains defaulted `yearCounts`/`examCounts`/`sourceCounts`/`typeCounts` (value → count, desc; blank source → "અન્ય", blank type → MCQ, year 0 excluded) + `distinctQuestionIds`; each card renders labeled rows (`વર્ષો / પરીક્ષા / ક્યાંથી / કેવા` with counts, `BreakdownLine` ellipsizes) so two cards can be read side by side.
- **Comparison:** per-card `⇄ સરખાવો` pill pins up to 3 themes → pinned bar with `સરખાવો` button → AlertDialog table (rows = metrics, columns = themes, horizontally scrollable; dismiss clears the selection).
- **Top-N box:** numeric `OutlinedTextField` (testTag `top_n_input`) overrides the preset chips; summary line = distinct questions inside the shown themes / scope total = % (`scopeQuestions` = exam × year × subject selection; `topCovered` dedupes a question linked to several themes, half-up rounding). List stays sorted most→least.
- **Tests:** +5 plain-JVM in `PyqAnalysisLogicTest` (12 total): year narrowing of stats, breakdown aggregation, scope questions (exam×year×subject incl. null-subject rows), `topCovered` distinct/rounding/zero-scope, `yearDistribution` year filter.

## 2026-12-23 — Syllabus card: exam + year selection drives the questions and microthemes shown
- **User request (Gujarati, screenshot of the "સિલેબસ & માઇક્રોથીમ્સ" card):** exam and year should be selectable right there, and only that selection's questions and microthemes should show — everywhere the card leads.
- **Shared scope state:** `HomeAndSyllabusViewModel` gains `scopeExamIds` / `scopeYears` (Compose `mutableStateOf`, empty = all) with `toggleScopeExam/toggleScopeYear/clearScopeExams/clearScopeYears`. NavHost builds one `SyllabusScopeUi` (state + toggles) and passes it to SyllabusScreen, SubjectDetailScreen, MicrothemeListScreen and MicrothemeDetailScreen — so one selection governs every screen opened from the card (and stays put while navigating).
- **Pure derivation:** `PyqAnalysisLogic.syllabusScope(questions, links, microthemes, exams, examIds, years)` → active flag + scoped question ids + microtheme ids (linked to those questions) + subject ids (owners of scoped microthemes ∪ subjects of scoped questions, so a subject with scoped questions but no links stays visible). Inactive (nothing selected) = everything shows as before.
- **Syllabus card:** new pill rows inside the card — "પરીક્ષા પસંદગી (એક થી વધુ)" (બધી + every exam, tags `syllabus_scope_exam_*`) and "વર્ષ પસંદગી (એક થી વધુ)" (બધા + distinct dated years desc, tags `syllabus_scope_year_*`). Under a selection the header line reads "X વિષયો • Y માઇક્રોથીમ્સ • Z પ્રશ્નો (પસંદગી મુજબ)" (real linked questions, never historical metadata), the button reads "બધી Y માઇક્રોથીમ્સ", subject cards outside the scope disappear, and each card shows only its scoped microtheme count + scoped linked-PYQ count (the unscopeable "PDF પ્રશ્નો: historical" line hides). Syllabus progress bars keep using the full mastery data — scope never distorts progress.
- **Downstream screens:** microtheme list filters its base list (subject-pill counts, "બધા (N)" and the "X / Y" subtitle all reflect the scope); subject detail filters its microtheme + linked-PYQ counts and swaps the header line to "પસંદગીના પ્રશ્નો"; microtheme detail lists only in-scope linked questions and its empty state says so ("પસંદ કરેલા પરીક્ષા/વર્ષમાં કોઈ પ્રશ્નો નથી"). Linking/adding actions still see the full bank — the scope is a display filter.
- **Tests:** +2 plain-JVM in `PyqAnalysisLogicTest` (14 total): inactive flag when nothing selected; exam/year narrowing of question/microtheme/subject ids incl. the subject-visible-without-links case.

## 2026-12-23 — Home: mission card + quote card merged into ONE card-sized block
- **User request (Gujarati, screenshot of the two stacked home cards):** merge "તમારી UPSC તૈયારી" and the date/quote/daily-goal cards into one, sized like a single card, with everything rearranged to fit.
- **Merged `DashboardMissionCard`** (LearningScreens): one `GradientHeroCard` with a two-column top block — left: title, date + "UPSC • GPSC મિશન" badge, quote (maxLines 3, ellipsis) + one-line motivation, today/week minutes, પ્રયાસ/ચોકસાઈ/કૅપ્સ્યૂલ mini-stats; right: Today ring (68dp) + "નવો વિચાર" pill + readiness "સજ્જતા" ring (68dp). Below: પ્રતિસાદ સ્તર + વિગતવાર એનાલિટિક્સ, the four action chips (horizontal scroll), and the દૈનિક લક્ષ્ય + સમય ઉમેરો row. Rings shrank (88/78 → 68dp) and the quote subtitle is one line so the whole block lands at roughly one card's height.
- **Preference preserved:** `showQuoteCard = false` passes `quote = null` → the quote half (date/badge/quote/Today ring/નવો વિચાર/goal row) hides exactly like the old separate card, leaving the compact mission card; `HomeDashboardScreen` now renders ONE item instead of two.

## 2026-12-23 — PYQ analysis screen: extended charts (bars, donut, line graph)
- **User request (Gujarati, analysis screenshot):** at the analysis screen, show every kind of detailed exam analysis — charts, graphs, bars etc. — arranged so it is easy to see and understand; "continue all".
- **New "વિસ્તૃત વિશ્લેષણ — ચાર્ટ • ગ્રાફ • બાર" section** between the exam/year pills and the Top-N controls, all scoped to the selected exams + years + subjects (`scopeQuestions` with the subject pills too, so charts always match the pills):
  - **પરીક્ષા પ્રમાણે પ્રશ્નો** — horizontal bars per exam with count + share % (`chart_exam_bars`).
  - **વર્ષ ટ્રેન્ડ — લાઇન ગ્રાફ** — Canvas polyline with points, value labels and thinned year labels (renders only with ≥2 dated years; `chart_year_trend_line`), next to the existing year bar card.
  - **વિષય પ્રમાણે પ્રશ્નો** — top-8 subject bars (`chart_subject_bars`).
  - **પ્રશ્ન પ્રકાર મિશ્રણ** — donut (Canvas arcs, 20dp stroke, center total) + legend with counts and share % (`chart_type_donut`).
  - **સ્રોત પ્રમાણે પ્રશ્નો** — top-6 source bars (`chart_source_bars`).
  - **ટોપ 10 માઇક્રો થીમ્સ** — visual ranking bars feeding the list below (`chart_top_themes_bars`).
- **Logic:** `PyqAnalysisLogic.countsBy(questions, key)` (count desc, name asc ties) and `examLabel(question, examById)` (linked exam name → row label → "UPSC"); `buildStats` now reuses `examLabel` (same behaviour, one code path). Empty selections render an honest "પસંદગીમાં પ્રશ્નો નથી" state.
- **Tests:** +2 plain-JVM (16 total): `countsBy` ordering/tie-break + blank-type fallback, `examLabel` linked/legacy/unknown-id fallbacks.

## 2026-12-23 — PYQ analysis: topper/coaching stat boxes, insight strip, overlap fixes
- **User request (Gujarati, analysis screenshot):** show complete topper/coaching-institute-style analysis with figures in boxes, and fix text that is invisible, half-visible or truncated on the analysis screen.
- **Overlap fixes (5 headers):** every `Row(SpaceBetween)` header now weights the left child and ellipsizes the title (`maxLines = 1`) — year-distribution header (the screenshot bug where "…પ્રશ્નો • 2021…" was drawn over the title), the Top-N list header, bars/donut card titles, and the year-trend line-graph title. Right-hand counts keep their intrinsic width; titles truncate instead of colliding.
- **New "એક નજરમાં — આંકડાના ખાના"** (`analysis_stat_grid`) — a 2-column box grid right under the section header: scoped question count, themes covered vs total, top subject + share %, hottest year, top type + share %, accuracy `correct/attempted` — every figure in its own bordered box (value / label / detail, all ellipsized).
- **New "કોચિંગ-સ્ટાઇલ વિશ્લેષણ ચોકડી"** (`coaching_insights_card`) after the top-themes bars: 6–7 auto-generated Gujarati lines, each carrying its figures — subject weightage (top-3 share), year trend (peak + average), source concentration, type mix, most-repeated theme, syllabus coverage vs the 80% target, accuracy vs the 80% topper level (or an honest "no attempts yet").
- **Logic:** `PyqAnalysisLogic.coachingInsights(...)` — pure function over the existing distributions; scoped theme ids derived from `questionMicrothemeLinks` within `chartScopeQuestions`.
- **Tests:** +2 plain-JVM (18 total): empty selection → no lines; full input → 7 lines with the expected figures.

## 2026-12-23 — App-wide widget cleanup: duplicates removed, similar widgets gathered in hubs
- **User request (Gujarati):** remove extra app-wide widgets that do the same work, merge two-or-more widgets with the same function into one, and gather similar widgets/folders in one place; scope confirmed as "everything" with real remove+merge (settings must keep working).
- **Home duplicates removed (canonical home = greeting, merged hero, countdown, tasks, subject progress, recent activity):** the whole "કસ્ટમ શોર્ટકટ ટાઇલ્સ" section (8 default tiles all duplicating hub entries) with its add/rename/move dialogs and the 5 `on*Tile` params; the 3D mind-map card (MoreHub has it); the AI Study Studio row — Likho evaluator, verbatim PDF→PYQ, translator cards (all MoreHub modules); the "મેનેજર" button inside the countdown header (MoreHub catalog); the "લાઇબ્રેરી & અભ્યાસ ફોલ્ડર્સ" pastel tile block (My Folders/Study Planner/Analytics/Revisions → MoreHub + recent-activity card); and the two lavender feature cards (daily routine → MoreHub revisions; MCQ sheet → Practice tab). Mission-card chips row (વિષયવાર ક્વિઝ, ગત વર્ષના પેપર, કૅપ્સ્યૂલ, ફોકસ ટાઇમર) removed with its four params — all four live in MoreHub.
- **Hub dedup:** MoreHub group 2 no longer lists PYQ Import, Linked PYQs and OMR (each exists exactly once in the PYQ hub card grid); group retitled "2. Prelims, પેપર & ક્વિઝ". MoreHub remains the single grouped/searchable module master list.
- **Settings:** the now-dead "ઝડપી ઍક્સેસ ટાઇલ્સ" toggle removed; quote/countdown toggles untouched and still working (the stored preference is passed through unchanged — no data loss).
- **Library folders gathered:** the root folder list now groups folders by `categoryGroup` with a gold section header per group (અભ્યાસ સામગ્રી → નોંટ્સ & લખાણ → વિષયવાર → સામાન્ય → અન્ય), so NCERT/Standard Books/PYQ Papers/Current Affairs sit together, Notes together, etc. Search results and sub-folders stay flat; no folder or file was deleted or moved (zero content loss).
- **Kept on purpose:** dashboard data views (tasks, countdown+add-exam, subject progress, recent activity, greeting/streak) are views, not duplicate launchers; in-screen contextual buttons (syllabus → all microthemes) stay.

## 2026-12-24 — Mission card in 5 × 2 format; home shortcut tiles + mission chips restored
- **User request (Gujarati, screenshot of the merged mission card):** "make this in 5 × 2 size" and "bring back the shortcuts that were on the home page" (clarified: quick-access tiles + mission chips).
- **Card → 5 × 2 stat grid:** the scattered widgets (Today ring, સજ્જતા ring, minutes line, three mini-stats, પ્રતિસાદ row, daily-goal row) are replaced by `MissionStatGrid` — ten boxes, five per row over two rows, each box = bold value + label with ellipsis:
  - Row 1: આજે % • સજ્જતા % • પ્રયાસ • ચોકસાઈ % • કૅપ્સ્યૂલ
  - Row 2: આજે મિનિટ • સપ્તાહ મિનિટ • પ્રતિસાદ x/3 • લક્ષ્ય x/y • સ્ટ્રીક
  - The "નવો વિચાર" pill moved to the header's right; actions row keeps વિગતવાર એનાલિટિક્સ (always) + સમય ઉમેરો (quote-gated, as before). All figures come from the existing state — no new calculation paths.
- **Shortcuts restored (PR #41 partial revert per user choice):** the "કસ્ટમ શોર્ટકટ ટાઇલ્સ" section (8 default tiles + add/rename/move dialogs + the five `on*Tile` params + `visibleTiles`) and the mission card's four chips (વિષયવાર ક્વિઝ • ગત વર્ષના પેપર • કૅપ્સ્યૂલ • ફોકસ ટાઇમર) with their params, plus the settings toggle "ઝડપી ઍક્સેસ ટાઇલ્સ" that controls the section.
- **Still removed (not requested back):** mind-map card, AI-studio row, pastel folder/planner/analytics/revisions tiles, lavender feature cards, countdown's "મેનેજર" button. MoreHub dedup and library category grouping from PR #41 stay untouched.

## 2026-12-24 — Home: pastel tiles + lavender feature cards restored
- **User request (Gujarati):** "pastel tiles, lavender cards — add them back where they were."
- **Restored in their original slots** (between the tasks section and the subject-progress snapshot): the "4 Canonical Pastel Quick Access Tiles" block (My Folders → library, Study Planner → planner, Analytics → analytics, Revisions → revisions) and the "Full-Width Light Lavender Feature Cards" block (દૈનિક રૂટિન & આદતો → revisions, MCQ SHEET & પ્રેક્ટિસ સેન્ટર → pyq_hub, PYQ Import Center → pyq_import, Smart Flash Cards → flashcards).
- **Still removed (not requested):** mind-map card, AI-studio row, countdown "મેનેજર" button. The 5 × 2 mission grid, quick-access tiles section and mission chips from the previous release are untouched.

## 2026-12-24 — PYQ analysis: per-theme question TABLE (most → least) + full text everywhere
- **User request (Gujarati, analysis screenshot):** (1) a table showing, for the selected exams and years, the number of questions asked in each distinct microtheme, arranged most → least; (2) many texts render as "xyz....." — show the complete text.
- **New "માઇક્રો થીમવાર પ્રશ્નો — કોષ્ટક" card** (`analysis_theme_table`) after the top-themes bars: ranked rows (# / microtheme / count) built from `PyqAnalysisLogic.themeCounts(scopedQuestionIds, questionMicrothemeLinks, themeNameById)` — scoped to the exam+year+subject pills, sorted by count descending (name asc on ties), with column header, dividers and an honest empty state. Every microtheme asked under the selection appears with its exact figure.
- **Full text, no ellipsis:** removed all 13 `maxLines + TextOverflow.Ellipsis` truncations on this screen — list-header label, microtheme card name/stat lines, year-card title (the screenshot overlap bug's counterpart), bars/donut/trend card titles, bar value labels, and every stat-box value/label/sub now wrap to as many lines as they need; the weighted left side still guarantees no overlap. Unused `TextOverflow` import dropped. (Bar-count chips keep `maxLines = 1` — numeric, no ellipsis rendered.)
- **Tests:** 2 new pure-JVM tests on `PyqAnalysisLogic.themeCounts` (scoped counts sorted most→least; ties by name; unknown/out-of-scope themes skipped).

## 2026-12-24 — PYQ Exact Extract: accept bare-array AI JSON (whole-file import no longer aborts)
- **User request (Gujarati + screenshot + attached 40-page PDF):** Exact Extract of the BVB "ICT Officer Class-2 / Various Municipalities" answer-key PDF must land in Preview & Save exactly as printed ("જેવું છે તેવું જ બનવું જોઈએ"). The screenshot showed the import dying with `Value [{...}] of type org.json.JSONArray cannot be converted to org.json.JSONObject` in the "ચેતવણીઓ / નોંધ" panel and zero questions reaching preview.
- **Root cause:** the direct-API-key path (`invokeWithFallback` → `GeminiDirectFallbackClient.generateContentWithFallback`) sends `responseMimeType: application/json` but NO `responseSchema`, so the model sometimes returns the extraction as a bare top-level JSON array `[{...}]` instead of the schema'd `{"questions":[...]}` object. `parseVerbatimQuestionsJson` did `JSONObject(rawJson)` → AOSP throws exactly that message → the exception propagated to the file-level catch in `PyqAndPracticeViewModel` (`"<file>: <msg>"` warning) and aborted the ENTIRE file — all pages lost, nothing in Preview & Save.
- **Fix** (`VerbatimPdfPyqService.parseVerbatimQuestionsJson`): accept four response shapes — (a) bare JSON array, (b) object with `questions` array, (c) object whose `questions` is a single object, (d) a single question object at root. Header fields (`detectedYearHeader`/`detectedExamHeader`) are read only when a root object exists (bare array → year/exam fallbacks); `questions` absent or null → honest empty batch instead of an exception. Verbatim field mapping (statements, options A–E, never-fabricated `correctOption`, strict no-guess subject/topic) is unchanged.
- **Tests (2 new, Robolectric `VerbatimPdfAndTranslatorTest`):** bare-array fixture reproduces the real Gujarati Q4 from this exact PDF (6 statements, numeric options 7/14/0/42, blank answer key, statement-based type, year→2026/exam→fallback via header-less path); plus single-question-object root, bare `[]` (instructions pages), and `questions` as a single object — all parse without throwing.

## 2026-12-24 — Mains AI evaluation: mentor-style part-wise review (photo-grade ✓/✗ with exact facts)
- **User request (Gujarati + evaluated-answer photo from another AI):** the app's Mains AI evaluation must evaluate like the photo — part-wise (Introduction / Map / Geographical conditions …), acknowledging ✓ what the student got right, giving ✗ directives that carry the EXACT fact to add (Shola = montane wet temperate forests above 1500 m, frost-pocket effect + ridge winds, Nilgiris & Anamalai + north arrow), with accurate information and marks.
- **New `aspectReviews` AI output** (typed + vision + schema-less direct-API paths): 3–6 aspects mirroring the answer's own parts, each with `aspect` heading, `verdict` GOOD|PARTIAL|MISSING and 2–4 `points` `{kind: CORRECT|IMPROVE|MISSING|FACT_CHECK, text}`. System-prompt rules (eval + vision, rule 8) demand pinpointed facts/names/numbers in the target language and forbid vague advice like "add more content"; both `directJsonHint`/`directEvalJsonHint` and the Firebase response schemas (`evaluationResponseSchema`, `visionQuestionEvalSchema`) carry the new field.
- **Pipeline:** `MainsScoringMath.parseAspectReviews` (tolerant: unknown kind→IMPROVE, unknown verdict→PARTIAL, blank entries skipped) wired into `parseAndValidateEvaluationJson` and `parseVisionEvaluationJson`; persisted as `aspectReviewsJson` on `MainsEvaluationRecord` through `resultToRecord`, `MainsLocalEvaluationStore` DTO (old JSON files default "[]"), Firestore create payload and `updateEvaluationCompleted` (old cloud docs default "[]" via field default).
- **UI:** new `AspectReviewReportCard` (testTag `aspect_review_card`) in `EvaluationReportView` right after the Topper-Benchmark card — per-aspect heading + verdict pill (સારું ✓ / અધૂરું / ખૂટે ✗) + pinpointed points (✓ green, ✗ red, ⚑ amber for FACT_CHECK), script-aware fonts; card hidden when the record has no aspect reviews (legacy evaluations). Marks flow unchanged — rubric score, scaled marks and 4-part breakdown already render on the report.
- **Prompt version** bumped: `MAINS_EVAL_PROMPT_VERSION = v3.2-aspect-review-2026`.
- **Tests (2 new, `MainsScoringAndValidationTest`):** typed parse + `resultToRecord` → `decodeAspectReviews` round-trip (3 Gujarati aspects with exact-fact directives) + legacy JSON without `aspectReviews` keeps parsing to an empty list; vision single-question parse captures per-question aspect reviews.

## 2026-12-24 — PYQ display: statements & ask-line keep their line breaks everywhere (practice, detail, test)
- **User request (Gujarati + 2 screenshots):** while practicing/viewing, a question (statements + closing "ઉપર પૈકી …" line) renders as ONE paragraph, but the edit screen shows it properly line-broken. Make it structured everywhere and fix the defect.
- **Root cause (two flatteners):** `TtsReadableText` (PYQ detail + explanation + notebook) and `AnnotatableText` (practice, MCQ test, results) both rendered `GlobalTtsManager.sentencesOf(text)` rejoined with a single space — every stored newline was destroyed. The edit dialog shows the raw stored text (which HAS structure), so it looked correct there while every reading view was flat.
- **Fix — new `ui/components/TextSentenceLayout.kt`:** `structureDisplayText` (display-only and idempotent: statement markers `\d{1,2}. ` get their own line when a line carries 2+ markers or one right after a lead-in colon; ask-lines — ઉપર/નીચે પૈકી, ઉપરોક્ત પૈકી, Which of the following/these — start a new line; a lookbehind keeps years/decimals like 1985. / 42. / (1.5) from ever splitting) + `layoutSentences` (maps `sentencesOf` fragments back onto the structured text, returning the display string plus each sentence's exact `IntRange`; the display is byte-identical to `structureDisplayText` of the input so TTS playback stays index-aligned).
- **Components:** `TtsReadableText` builds its AnnotatedString from the layout (gaps = the original whitespace/newlines instead of `" "`), tap-to-sentence still works, and `readFrom` now receives `layout.display` so playback's sentence split matches the on-screen indices exactly. `AnnotatableText` uses `layout.display`/`layout.ranges` instead of `joinToString(" ")` — drag-highlight, tap-to-highlight and legacy sentence-index highlights all keep resolving. Stored data is never mutated (display only).
- **Tests (5, Robolectric `TextSentenceLayoutTest`):** the user's stored-structured question keeps every line break with `display == structureDisplayText(input)`, `sentencesOf(display) == layout.sentences` and every range slicing back to its sentence; a flat one-paragraph version gets statement + ask-line breaks with byte-identical content; idempotent on already-structured text; 1985. / 42. / (1.5) never split; blank and flat-English edge cases.

## 2026-12-24 — STI 2024: the three missing questions (Q127/Q128/Q129) recovered from the printed page
- **User request (Gujarati):** "2 પ્રશ્નો કોના ખૂટે છે તે મને કહો" — tell me whose questions are missing — then, on being shown the answer, "STI 2024 ના ખૂટતા પ્રશ્નો"; the user then sent a photo of the printed page carrying them. Wording was required to be exactly as printed, never invented.
- **The gap, proven from the source file:** `STI 2024.txt` contains exactly 197 `QUESTION: <n>.` blocks, no duplicates, and jumps straight from 126 to 130 — `MISSING = [127, 128, 129]`. The three were absent from the user's original text file, not lost in processing. Every other bundled paper was already complete at 200 (DY.SO. 2025, GPSC 2025, GPSC 2026, STI 2026), so the app total was 997 of a possible 1000.
- **Page identity proven before transcribing:** the photo's 4th and 5th questions match the file's Q130 and Q131 verbatim, so photo questions 1/2/3 are Q127/Q128/Q129, and all five sit on **page 29** of the source PDF (Q130 and Q131 are already filed there in the asset).
- **Recovered verbatim from the photo:** Q127 `માજુલી ટાપુ વિશે શું સાચું છે?` (A તે આંદામાન અને નિકોબારમાં સ્થિત હરણો ટાપુ છે. / B તે લક્ષદ્વીપમાં મધ્યમાં આવેલો ટાપુ છે. / C તે આસામમાં આવેલું છે અને વિશ્વનો સૌથી મોટો નથી ટાપુ છે. / D તે ચિલ્કા સરોવરમાં આવેલો છે અને વિશ્વનો સૌથી મોટો ટાપુ છે.); Q128 `…ગુજરાતમાં ISRO, PRL, ATIRA અને IIM-A ની સ્થાપના કરવામાં મહત્વની ભૂમિકા કોણે ભજવી હતી?` (A મહાત્મા ગાંધી / B વિક્રમ સારાભાઈ / C સરદાર પટેલ / D જીવરાજ મહેતા, ગુજરાતના પ્રથમ મુખ્યમંત્રી); Q129 `‘સ્મૃતિવન’ વિશે શું સાચું છે?` (A તે વિશ્વ સૌથી મોટી વિયાવાકી જંગલ ધરાવે છે. / B તે 2001ના ભૂકંપના ભોગ બનેલા લોકોની યાદમાં બનેલું વિશ્વ સૌથી મોટું સ્મારક છે. / C તે વિશ્વનું એકમાત્ર સ્મારક છે, જે કુદરતી આપત્તિ માટે બનાવવામાં આવ્યું છે. / D તે ભારતમાં સૌથી મોટો સોલાર પ્લાન્ટ ધરાવે છે.).
- **Answers, from the already-settled official final key (GPSC, 24-02-2025, Series M):** Q127 = C, Q128 = B, Q129 = `A&B` — the last stored as `answer:"A"` + `needsReview:true` + a note that B is officially accepted too, exactly the pattern already used for the paper's other dual-key question. The user's own circles on the photo agree with all three.
- **One word NOT invented.** The photo's left edge clips the very first word of Q128's stem, so the question is stored from the first fully legible word (`ગુજરાતમાં ISRO…`). The remaining text is grammatically complete and the answer is unambiguous; the question carries `needsReview:true` and an explanation saying so. Q128's leading word can be added later if the user supplies it.
- **Classification:** Q127 → Geography / ભારતીય ભૂગોળ: નદીઓ અને સરોવરો; Q128 → Science & Technology / વૈજ્ઞાનિકો અને તેમનું યોગદાન; Q129 → Current Affairs / કુદરતી આપત્તિઓ અને રાષ્ટ્રીય ઘટનાઓ. All three microthemes already existed in the bank, so the 14 subjects and the microtheme count are unchanged.
- **Asset:** `sti_2024_adv28.json` 197 → **200 questions**, inserted at index 126 (between Q126 and Q130) so the paper runs 1–200 in printed order. Answers now A 53 / B 41 / C 51 / D 49 / blank 6; `needsReview` 16 → 18; 200 unique dedupe keys and 200 unique content hashes, none colliding with `BundledSeedHashes.ALL`.
- **Delivery to existing installs:** `StiPyqBank.VERSION` 1 → **2**, so `ensureStiPyqBank()` runs once more; `insertPyqBank` re-files the 197 already-present rows in place by content hash (user edits preserved) and inserts only the three new ones.
- **Tests:** `StiPyqBankTest` updated 197 → 200 and 16 → 18 needsReview, plus new assertions pinning Q127/Q128/Q129 (answers, option text, subjects, the A&B note), their exact position `subList(126, 130)` and their shared page 29. Totals moved in the three sibling bank tests that add STI 2024 to other papers: STI 2026 test 597 → 600 and 397 → 400 STI rows, GPSC 2026 test 797 → 800, GPSC 2025 test 997 → **1000** — the five bundled banks now hold exactly 200 questions each.
