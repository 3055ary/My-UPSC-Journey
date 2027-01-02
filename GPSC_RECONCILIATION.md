# GPSC Mains reconciliation audit

Status: documentation only. No parser, importer, seed, bundled question-data, or hash-repair change is approved by this note.

## Current app baselines

- `app/src/main/assets/pyq/microthemes/*.json`: **4,024** records across 21 books: **1,993** UPSC Prelims, **1,179** UPSC Mains, and **852** GPSC Mains.
- `app/src/main/assets/pyq/upsc_subjects_2008_2026.json`: **1,994** subject-bank records; this is a separate bank, not part of the 4,024 microtheme records.

## Source reconciliation

The uploaded reconciliation PDF (`split_8728555968039211183.pdf`) provides two different views that must not be conflated:

- Page 4 reports **1,123** GPSC Mains PYQs in FINAL37 and **4,296** records overall.
- Page 6 reports the Aalap source as **899** book-index rows, **898** data rows, **45** duplicate copies not reprinted, and one History row that could not be located. Thus `898 - 45 - 1 = 852`, matching the current GPSC Mains asset count.

The FINAL37 total is therefore not, by itself, a list of **271** questions to add to the app. The booklet also contains conflicting revision arithmetic (including page 8's **853** and page 7's separate FINAL44 list); those figures are not combined.

## Continuation-aware diagnostic review

These are occurrence and text-matching diagnostics, not authoritative counts of unique questions, duplicates, missing questions, or app completeness.

- The earlier geometry extractor found **1,121** candidate occurrences and skipped two Essay cards. The continuation-aware rendered inventory now contains **1,123** occurrences and finds both cards; they correspond to existing `essay.json` zero-based rows **85** and **90**, not new questions. The diagnostic also recorded **46** adjacent same-tag normalized-score-100 layer merges and zero page-count/tag mismatches.
- Exact normalized matching covered **841/1,123** rendered cards, with **282** without an exact relation. It produced **6,147** view-level relations to **844** unique app rows, including **840** GPSC Mains rows. Relations can occur at multiple views and across mixed source placements.
- The Essay inventory on uploaded PDF pages **36–43** (printed pages **637–644**) has **71** GPSC occurrences. **70** have exact normalized relations; the remaining `essay.json:86` occurrence has a same-year/paper English containment match. The previously unreviewed pages 38–40 and 43, and the continuations on pages 41–42, do not indicate an additional Essay question.
- The earlier **22**-candidate review is now resolved diagnostically: **10** candidates already had exact relations, and the other **12** exact-miss GPSC rows have same-year/paper English containment counterparts in the rendered source. None of these 22 is an approved addition.

### Twelve exact-miss rows and their source counterparts

App rows and diagnostic blocks are zero-based; uploaded PDF pages are one-based. The app's original `sourcePdf` and `page` metadata are shown separately from the uploaded split-PDF location and have not been changed.

| App row | App `sourcePdf` / `page` metadata | Uploaded PDF / page / diagnostic block | Review result |
|---|---|---|---|
| `ecodev.json:117` | `Economic-Development_p315-389.pdf` / 17 | `split_5241553080382471653.pdf` / 46 / 689 | Same WPI/CPI English stem; same year and paper tag. |
| `essay.json:86` | `Essay_p620-628.pdf` / 7 | `split_348952225677647290.pdf` / 41 / 371 | Same VOCAL for LOCAL English stem; surrounding theme text and quote style differ. |
| `governance.json:29` | `Governance_p229-260.pdf` / 7 | `split_4057462654845157405.pdf` / 32 / 482 | Same Finance Commission English stem; same year and paper tag. |
| `intlrelations.json:201` | `International-Relations_p276-314.pdf` / 36 | `split_5241553080382471653.pdf` / 44 / 648 | Same index/report English stem; source adds `(Any Two)`. App Gujarati also needs manual review. |
| `modernhistory.json:5` | `Modern-History_p59-94.pdf` / 3 | `split_7628158441867781717.pdf` / 45 / 969 | Same Revolt of 1857 English stem; same year and paper tag. |
| `modernhistory.json:8` | `Modern-History_p59-94.pdf` / 3 | `split_7628158441867781717.pdf` / 45 / 972 | Same Revolt of 1857 English stem; same year and paper tag. |
| `modernhistory.json:38` | `Modern-History_p59-94.pdf` / 7 | `split_7628158441867781717.pdf` / 45 / 978 | Same freedom-movement English stem; same year and paper tag. |
| `modernhistory.json:193` | `Modern-History_p59-94.pdf` / 31 | `split_7628158441867781717.pdf` / 44 / 962 | Source stem matches the app stem except for an app-only trailing `1.`; flag as a text anomaly, not a missing question. |
| `modernhistory.json:217` | `Modern-History_p59-94.pdf` / 35 | `split_7628158441867781717.pdf` / 45 / 974 | Same princely-states education English stem; same year and paper tag. |
| `polity.json:7` | `Polity_p166-228.pdf` / 3 | `split_4057462654845157405.pdf` / 30 / 445 | Same 42nd Amendment English stem; same year and paper tag. |
| `sciencetech.json:197` | `Science-Tech.pdf` / 33 | `split_2811896400725611000.pdf` / 30 / 131 | Same Pinaka/DRDO English stem; same year and paper tag. |
| `sciencetech.json:298` | `Science-Tech.pdf` / 49 | `split_2811896400725611000.pdf` / 30 / 119 | Same GSLV/PSLV English stem; app Gujarati is truncated at `Vehicle)...`, while the source has the fuller translation. Flag for review. |

These matches explain why the exact matcher missed rows; they do not authorize editing the app text or changing provenance metadata.

## Duplicate and provenance review

- **Natural farming:** rendered blocks **51** (`split_2748311607742075852.pdf` page 18) and **746** (`split_5570948516437451252.pdf` page 22) both relate to `agriculture.json:35`. The English wording varies slightly, but the app already has one corresponding row; this is a duplicate-placement review cluster, not two additions.
- **Mineral/water resources:** the two placements on `split_2748311607742075852.pdf` page 17 (diagnostic blocks **37** and **46**) repeat the same core Gujarati stem. Block **37** has an exact relation to `geoprelims.json:189`; block **46** is the corresponding Type3 duplicate text layer. Do not count them as two questions.
- **Same-tag does not mean same question:** `split_4600828800142360928.pdf` page 7 blocks **592/593** are POCSO versus National Women Commission; `split_5241553080382471653.pdf` page 46 blocks **691/692** are money supply versus MUDRA Bank. They are distinct stems and must not be merged automatically.
- **International Relations supplement:** `split_5876999434698666217.pdf` page 21 contains **18** GPSC-tagged occurrences and explicitly says `International Relations — બુુકમાં GPSC block નથી` (“GPSC block is not in the book”). The current exact diagnostic found no app relation for these 18 occurrences. They remain source-only/provenance-review candidates, not automatic additions. Seven of the eight current GPSC Mains `intlrelations.json` rows have exact relations in other uploaded split PDFs; row **201** has the containment match listed above. Generic split names do not establish the original named-PDF provenance.
- The one-page Off Topic GPSC supplement at printed page **651** remains an open lead because the app has **0** GPSC Mains rows in `offtopic.json`.
- The Amit/Rampal Sales Tax case on `split_348952225677647290.pdf` page 34 (printed page **635**) remains a manual duplicate/provenance lead, not a confirmed addition.

## Approval-only proposal

Requested decision: **approve manual provenance and duplicate review only; approve no data change yet.**

1. Review the 18 International Relations supplement occurrences and the remaining source-only clusters against the original named PDFs and their revision before deciding whether any are genuinely absent from the app.
2. If the user later approves a correction, handle the specifically identified text anomalies (`modernhistory.json:193`, `sciencetech.json:298`, and `intlrelations.json:201`) separately from any additive import. Preserve the existing app `sourcePdf`/`page` fields and keep uploaded split-PDF evidence in separate audit metadata.
3. Keep the parser, importer, seed, bundled JSON assets, and hash-repair logic unchanged until a separate explicit approval lists exact rows, source evidence, expected counts, and validation. Existing user data and hash-based repairs must remain untouched.

## Validation

Documentation-only review; no Android tests were run because Java/JDK is unavailable in this environment. No parser, importer, seed, bundled-data, or hash-repair change was made.
