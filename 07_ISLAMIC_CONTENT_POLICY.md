# 07 — Islamic Content Governance and Policy

## 1. Purpose

Religious content integrity is a release-blocking requirement. NOOR must not invent, paraphrase as scripture, or misattribute Quranic verses or Hadith.

## 2. Quran content requirements

Every Quran record must include:
- Stable source identifier.
- Surah number and canonical name.
- Ayah number.
- Original Arabic text.
- Uthmani/simple script metadata if applicable.
- Translation text as a separate record.
- Translator/edition and language.
- License and attribution.
- Source version and content hash.
- Review status and reviewer.

Preserve Quran Arabic text exactly. Do not silently normalize, truncate, rewrite or regenerate it. If display requires font shaping or rendering, transform only presentation, not stored source text.

## 3. Hadith content requirements

Every Hadith record must include:
- Collection and edition.
- Stable reference/number, with numbering scheme.
- Arabic original where available.
- Translation and translator/edition.
- Grade (if available).
- Grading scholar/authority and source.
- Any known variant or edition caveat.
- License and attribution.
- Source version and content hash.
- Review status and reviewer.

“Authentic” must not be inferred by the app or an LLM. A grade must be explicitly sourced. Different editions or scholars can grade/number narrations differently; retain the attribution.

## 4. Publication workflow

States:
1. `IMPORTED`
2. `NEEDS_METADATA`
3. `PENDING_REVIEW`
4. `VERIFIED`
5. `REJECTED`
6. `WITHDRAWN`

Only `VERIFIED` and active entries are eligible for display.

Review checklist:
- Original text matches source.
- Reference resolves in cited edition.
- Translation is attributed and licensed.
- Hadith grade is accurately attributed.
- No truncation changes meaning.
- Arabic rendering checked by a competent reviewer.
- Urdu/English translation reviewed.
- Content license permits app display, caching and distribution.

## 5. AI restrictions

AI may:
- Suggest categories for human review.
- Detect missing references.
- Flag duplicate records.
- Check formatting and metadata completeness.
- Draft UI copy unrelated to scripture.

AI may not:
- Generate Quranic text.
- Generate Hadith and label it authentic.
- Guess Hadith grades.
- Invent source numbers.
- Translate scripture for production without qualified review.
- Change source text to fit a design.

## 6. Licensing

For every source and translation, record:
- License name.
- License URL.
- Required attribution.
- Commercial-use permission.
- Redistribution/offline-bundling permission.
- Modification restrictions.
- Date checked and reviewer.

Do not assume that publicly accessible content is free to redistribute. Obtain legal review before Play Store release.

## 7. Display policy

- Always show source reference near the quote.
- Provide a detail view with full source and translation attribution.
- Do not use sacred text as decorative texture or crop it in a way that changes meaning.
- Avoid displaying a verse/Hadith with a misleading background or context.
- Provide “Report content issue”.
- If a source record is withdrawn, remove it from rotation on next sync while preserving audit history.
