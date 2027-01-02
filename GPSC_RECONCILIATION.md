# GPSC Mains reconciliation audit

Status: documentation only. No parser, importer, seed, or bundled question-data change is approved by this note.

## Current app baselines

- `app/src/main/assets/pyq/microthemes/*.json`: **4,024** records across 21 books: **1,993** UPSC Prelims, **1,179** UPSC Mains, and **852** GPSC Mains.
- `app/src/main/assets/pyq/upsc_subjects_2008_2026.json`: **1,994** subject-bank records.

## Source reconciliation

The uploaded reconciliation PDF (`split_8728555968039211183.pdf`) provides two different views that must not be conflated:

- Page 4 reports **1,123** GPSC Mains PYQs in FINAL37 and **4,296** records overall.
- Page 6 reports the Aalap source as **899** book-index rows, **898** data rows, **45** duplicate copies not reprinted, and one History row that could not be located. Thus `898 - 45 - 1 = 852`, matching the current GPSC Mains asset count.

The FINAL37 total is therefore not, by itself, a list of **271** questions to add to the app.

## Visible-card review

- Geometry diagnostics found **1,121** candidate card occurrences. Two essay cards were skipped by that extractor; both are already present in `essay.json` at zero-based rows **85** and **90**. They are extraction misses, not new app questions.
- A diagnostic one-to-one assignment covered all **852** current GPSC Mains rows and left **271** unused rendered card occurrences. This is a review aid, not proof that all 271 are unique or missing.
- Visible duplicate placements must be resolved before counting additions. Examples include the mineral/water-resources question on `split_2748311607742075852.pdf` page 17 and the natural-farming question on that file's page 18 and `split_5570948516437451252.pdf` page 22.
- One review lead is the GPSC case-study card tagged `PI/38/2017-18` on `split_348952225677647290.pdf` page 34 (printed page 635), concerning Amit, Rampal, and a Sales Tax case. It is not currently present in the bundled GPSC Mains rows, but it remains subject to duplicate and provenance review.

## Next step

Review duplicate clusters and source-only cards individually before making any additive import. Existing hash-based text repairs and user data must remain untouched.
