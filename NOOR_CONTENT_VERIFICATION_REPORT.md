# NOOR — Content Verification Report

> **Superseded.** This is the report of the first draft (27 Nov 2026), before any text was imported. The list has since been re-curated and imported verbatim; the current counts and checks are in `tools/content-import/out/BUILD_REPORT.md`, and the selection rules are at the top of `tools/content-import/quran_curated.mjs`.

**Prepared:** 2026-11-27  
**Dataset version:** 0.1-draft  
**Publication status:** NOT READY FOR RELEASE

## Executive summary

| Dataset | Requested | Rows created | Text verified | Publication-ready |
|---|---:|---:|---:|---|
| Quran | 750 ayahs | 750 reference candidates | 0 | No |
| Hadith | 250 narrations | 250 import slots | 0 | No |

## Quran checks

- Unique record IDs: True
- Unique Surah:Ayah references: True
- All Surah numbers are within 1–114: True
- All ayah numbers fit the known Surah verse-count table used in this build: True
- Arabic text imported: 0 / 750
- Urdu Kanzul Iman text imported: 0 / 750
- English Kanzul Iman/Treasure of Faith text imported: 0 / 750
- Verse-by-verse thematic scholarly review: pending

The candidate topics are discovery tags only. The first-pass list is broad and includes whole passages from selected Surahs; an Islamic scholar/editor should confirm that each individual verse is appropriate for a short lock-screen reminder and that context is not lost.

## Hadith checks

- Unique placeholder IDs: True
- Arabic text imported: 0 / 250
- English translation imported: 0 / 250
- Urdu translation imported: 0 / 250
- Collection/book/number verified: 0 / 250
- Authenticity grade verified: 0 / 250
- Duplicate narration check: pending source import
- Matching Arabic/English/Urdu record IDs: pending source import

The Hadith records are empty import slots, not actual narrations. This avoids fabricated religious wording, references, or grading.

## Duplicate and reference checks

- Quran reference uniqueness: passed for the generated candidate index.
- Quran reference bounds: passed against the embedded Surah verse-count table.
- Hadith duplicate check: not possible until source IDs and narrations are imported.
- Translation alignment check: not possible until exact editions are imported.

## Required next steps before publication

1. Obtain and freeze the exact Kanzul Iman Urdu edition and matching English edition; record publisher, translator, edition/version and redistribution permission.
2. Import the Tanzil Arabic source verbatim and retain its required copyright notice and link.
3. Import HadeethEnc Arabic, English and Urdu datasets; match by stable Hadith ID.
4. Select 250 Hadith records by the NOOR topic distribution, preferring explicit grading and source references.
5. Run exact-string, duplicate-ID, duplicate-reference, translation alignment and source-version checks.
6. Have a qualified reviewer check context, categorisation, and suitability for short reminders.
7. Mark each record `verified` only after the above checks; retain review name/date and source version.
8. Keep incomplete or disputed items out of the production rotation.

## Status values recommended for the production schema

- `source_imported`
- `text_verified`
- `translation_verified`
- `reference_verified`
- `grading_verified`
- `scholarly_reviewed`
- `approved_for_display`
- `rejected_or_disputed`

Never infer `approved_for_display` merely because an item exists in a source dataset.
