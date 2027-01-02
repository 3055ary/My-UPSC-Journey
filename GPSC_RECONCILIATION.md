# GPSC Mains reconciliation audit

Status: documentation only. No parser, importer, seed, bundled question-data, or hash-repair change is approved by this note.

## Current app baselines

- `app/src/main/assets/pyq/microthemes/*.json`: **4,024** records across 21 books: **1,993** UPSC Prelims, **1,179** UPSC Mains, and **852** GPSC Mains.
- `app/src/main/assets/pyq/upsc_subjects_2008_2026.json`: **1,994** subject-bank records; this is a separate bank, not part of the 4,024 microtheme records.

## Source reconciliation

The uploaded split PDFs/booklet (including the reconciliation/index PDF `split_8728555968039211183.pdf`) provide different views that must not be conflated:

- Page 4's subject table reports **1,123** GPSC Mains PYQs and **4,296** records overall; its visible subject values sum to **1,123**.
- Page 6 reports the Aalap source as **899** book-index rows, **898** data rows, **45** duplicate copies not reprinted, and one History row that could not be located. The booklet's arithmetic `898 - 45 - 1 = 852` matches the current GPSC Mains asset count numerically, but is not proof of row-level completeness. In the same table, the visible FINAL37 subject values sum to **1,104**, while the printed total is **1,123**.
- Page 7 contains a separate **FINAL44** section (five themes, 25 PYQs), and page 8 separately labels **1,123** as the FINAL37 total while also containing a note that says **GPSC 853**. These source statements remain unreconciled.

The printed **1,123** total is not, by itself, evidence for adding **271** questions (`1,123 - 852`). Its conflicting revision arithmetic and totals are not combined.

## Continuation-aware diagnostic review

These are occurrence and text-matching diagnostics, not authoritative counts of unique questions, duplicates, missing questions, or app completeness.

- The earlier geometry extractor found **1,121** candidate occurrences and skipped two Essay cards. The continuation-aware rendered inventory now contains **1,123** occurrences and finds both cards; they correspond to existing `essay.json` zero-based rows **85** and **90**, not new questions. The diagnostic also recorded **46** adjacent same-tag normalized-score-100 layer merges and zero page-count/tag mismatches.
- Exact normalized matching covered **841/1,123** rendered cards, with **282** without an exact relation. It produced **6,147** view-level relations to **844** unique app rows (**840 GPSC Mains + four UPSC Mains**). Relations can occur at multiple views and across mixed source placements.
- The Essay inventory on uploaded PDF pages **36–43** (printed pages **637–644**) has **71** GPSC occurrences. **70** have exact normalized relations; the remaining `essay.json:86` occurrence has a same-year/paper English containment match. Targeted visual review of uploaded pages **40–43**, including the continuations on pages 41–42, did not identify an additional colored Essay card; the geometry-recovery occurrences on those pages have exact app relations. This is a limited visual/layout check, not a provenance verdict for every card.
- The earlier **22**-candidate review has been classified diagnostically: **10** candidates already had exact relations, and the other **12** exact-miss GPSC rows have same-year/paper English containment counterparts in the rendered source. This classification does not establish provenance, and none of these 22 is an approved addition.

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

### PDF border/style triage (occurrence diagnostic, not a unique-question count)

A vector-border/style inventory classifies occurrences by their drawn borders; it does **not** establish that a card is an overlay, a raw-source container, or an additional question. Selected-page PyMuPDF checks found no annotations/links, and the colored borders observed are vector drawings. Uploaded pages can mix Prelims and GPSC material, so color and page position are review aids only. The resulting occurrence cross-tab is:

| Border/layout class | Occurrences | Cards with exact normalized GPSC Mains relation | Cards with exact or GPSC Mains metadata-constrained containment relation |
|---|---:|---:|---:|
| Black/gray border | 832 | 820 | 832 |
| Geometry recovery | 21 | 21 | 21 |
| Orange border | 156 | 0 | 0 |
| Green border | 114 | 0 | 0 |
| **Total** | **1,123** | **841** | **853** |

Thus all **270** occurrences with neither an exact nor a containment relation are in the orange/green border classes (**156 orange + 114 green**). For this GPSC-focused cross-tab, exact relations are restricted to GPSC Mains app rows; the separate exact diagnostic also found four UPSC Mains relations. Exact and containment relations are matcher outputs, not provenance verdicts. This is an occurrence/matcher result, **not** a count of 270 missing or unique questions: colored boxes can repeat an app-matched stem or contain a text variant. Targeted visual checks included Art page 3, Science pages 31–32, Geography pages 16–17 and 19–20, Polity pages 34–35, Essay pages 40–43, Ethics Case Studies page 34, International Relations page 21, and Off Topic uploaded page 1 (printed page 651). These checks were not a page-by-page provenance review of all 651 uploaded pages.

Two repeated/similar-stem review clusters are:

- **Blocks 37 and 46**, Geography uploaded page 17: black `GPSC · DySO (Legal) – 67/2024-25` and green `DySO(Legal)/67/2024-25` have related mineral/water wording. Block 37 has an exact diagnostic relation to `geoprelims.json:189`; block 46 has neither an exact nor a containment relation, and its extracted text is Gujarati-only. The tag formats also differ. This is a review cluster, not approval to merge rows or add a question.
- **Blocks 792 and 795**, Art uploaded page 3: black `GPSC · AO-2 – 27/2019-20` and green `AO/27/2019-20` have similar Harappan-habitats wording with small English/Gujarati and tag-format differences. Block 792 has an exact diagnostic relation to `art.json:140`; block 795 has neither an exact nor a containment relation. This is a text/tag review cluster, not a confirmed duplicate or new question.

Three similar-text review leads should not be auto-merged because their tags and/or wording differ; each needs row-level review:

- Orange **block 813** (`GPSC – 121/2016-17`, Gupta science/technology) versus black **block 809** (`GPSC – 47/2023-24`; exact diagnostic relation to `art.json:3`).
- Orange **block 579** (`GPSC – 47/2023-24`, life expectancy) versus black **block 572** (`GPSC · AO-1 – 21/2022-23`; exact diagnostic relation to `socialjustice.json:48`).
- Green **block 1111** (`PI/38/2017-18`, Gujarat Public Services Act) versus black **blocks 1105/1106** (exact diagnostic relations to `governance.json:217/218`).

The app itself also needs separate row-level duplicate review. The diagnostic found no exact normalized English or Gujarati duplicate group within the GPSC-only subset of the 852 GPSC Mains rows. Same-tag or near-text pairs remain review candidates, **not confirmed duplicates**: `socialjustice.json:89/90` (same DySO 20/2019-20 tag; source blocks 577/713), `environment.json:321/322` (same CO 11/2022-23 tag; source blocks 223/32; the objectives differ—Ramsar sites versus the Ramsar Convention), `ethics.json:257/258` (different tags, nearly identical English), and `sciencetech.json:296/298` (different tags, near-identical technical English; the app Gujarati for row 298 is truncated). Conversely, `art.json:135/139` share a tag but ask about the general Indus Civilization versus Dholavira specifically, so they should not be merged solely because they share a tag.

Four exact normalized English-stem groups involving both UPSC and GPSC Mains app rows were also found (`art.json:205/207`, `environment.json:3/350`, `geography.json:167`/`geoprelims.json:104`, and `postindependence.json:2/5`). These are app-side cross-exam text-reuse review candidates, not additional source occurrences or automatic duplicates.

The layer inventory independently identifies **26 colored occurrences with no black/gray or geometry-recovery card on the same uploaded page**. This is a page-layout diagnostic, not a missing-question count:

- Geography, `split_2748311607742075852.pdf`, uploaded page **20**: blocks **94–95**.
- Ethics Case Studies, `split_348952225677647290.pdf`, uploaded page **34** / printed page **635**: block **332** (Amit/Rampal).
- Off Topic, `split_3696968854487722719.pdf`, uploaded page **1** / printed page **651**: block **404**.
- Polity, `split_4057462654845157405.pdf`, uploaded page **35**: blocks **542–545**.
- International Relations, `split_5876999434698666217.pdf`, uploaded page **21**: blocks **767–784**.

## Duplicate and provenance review

- **Natural farming:** rendered blocks **51** (`split_2748311607742075852.pdf` page 18) and **746** (`split_5570948516437451252.pdf` page 22) both have exact diagnostic relations to `agriculture.json:35`. The English wording varies slightly, but the app already has one corresponding row; this is a repeated-source-placement/text review cluster, not two approved additions.
- **Mineral/water resources:** the two placements on `split_2748311607742075852.pdf` page 17 (diagnostic blocks **37** and **46**) have related Gujarati wording. Block **37** has an exact diagnostic relation to `geoprelims.json:189`; block **46** is a green-bordered occurrence with no exact/containment relation and Gujarati-only extracted text. Do not count them as two questions or merge them without row-level review.
- **Same-tag does not mean same question:** `split_4600828800142360928.pdf` page 7 blocks **592/593** are POCSO versus National Women Commission; `split_5241553080382471653.pdf` page 46 blocks **691/692** are money supply versus MUDRA Bank. They are distinct stems and must not be merged automatically.
- **International Relations supplement:** `split_5876999434698666217.pdf` uploaded page 21 contains **18** colored-border occurrences with mixed tag formats (**14 orange + 4 green**), not 18 uniformly GPSC-prefixed rows. It explicitly says `International Relations — બુુકમાં GPSC block નથી` (“GPSC block is not in the book”). The current exact/containment diagnostic found no app relation for these 18 occurrences. They remain unmatched diagnostic occurrences with unresolved provenance, not automatic additions. Seven of the eight current GPSC Mains `intlrelations.json` rows have exact diagnostic relations elsewhere in the uploaded inventory; row **201** has the containment match listed above. Generic split names do not establish the original named-PDF provenance.
- **Off Topic supplement:** the one-page `split_3696968854487722719.pdf` (uploaded page **1**, printed page **651**) contains green-bordered block **404** with the RFO/135/2024-25 women’s-cricket/World Cup question. Its inner label says `OFF TOPIC / UPSC Mains Microthemes`, while the section header says GPSC Mains Microthemes. The app has **0** GPSC Mains rows in `offtopic.json`, and the diagnostic found no exact/containment app relation. Provenance is unresolved; this is not an approved addition.
- **Amit/Rampal Sales Tax case:** green-bordered Ethics Case Studies block **332** on `split_348952225677647290.pdf` uploaded page **34** (printed page **635**) has no exact/containment diagnostic app relation, and the diagnostic name search of the microtheme assets found no Amit/Rampal row. It remains an unresolved provenance lead, not a confirmed addition or duplicate.

## Approval-only proposal

Requested decision: **approve manual provenance and duplicate review only; approve no data change yet.**

1. Use the 270 occurrences with neither an exact nor a containment relation as a review queue, not as a list of additions. Review them in row-level batches against the available uploaded PDFs and, where available, the original named PDFs/revision; generic split names do not establish original provenance. Start with the two repeated/similar-stem clusters and the 26 occurrences without a black/gray or geometry-recovery counterpart on the same uploaded page. Include the 18 mixed-tag International Relations occurrences, Off Topic block 404, and Amit/Rampal block 332 explicitly. Do not infer that all 270 are unique or missing.
2. If the user later approves a correction, handle the specifically identified text anomalies (`modernhistory.json:193`, `sciencetech.json:298`, and `intlrelations.json:201`) and the app-side near-duplicate clusters separately from any additive import. Every row-level change needs its own explicit approval and validation. Preserve the existing app `sourcePdf`/`page` fields and keep uploaded split-PDF evidence in separate audit metadata.
3. Keep the parser, importer, seed, bundled JSON assets, and hash-repair logic unchanged until a separate explicit approval lists exact rows, source evidence, expected counts, and validation. Existing user data and hash-based repairs must remain untouched.

## Validation

Documentation-only review. `git diff --check` passed. Consistency scripts verified the app baselines, occurrence/layer counts, matcher scopes, Essay inventory, and 26-item layout list against the current assets and cached diagnostic inventories; the visible page 6 values were separately checked against the PDF coordinates. Android tests were not run because Java/JDK is unavailable in this environment. No parser, importer, seed, bundled-data, or hash-repair change was made.
