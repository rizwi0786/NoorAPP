# NOOR — Content Sources, Attribution & Usage Conditions

**Package status:** Draft source plan, 27 November 2026  
**Product policy:** Free, ad-free, non-subscription app.  
**Important:** Free access does not automatically remove attribution, reproduction, or translation-specific conditions.

## 1. Quran Arabic text

**Preferred source:** Tanzil Project, Uthmani Quran text.  
Website: https://tanzil.net  
Text licence/terms: https://tanzil.net/docs/Text_License  
Download: https://tanzil.net/pub/download/

Tanzil states that verbatim copying/distribution is permitted, but changing the text is not. Applications must clearly identify Tanzil as the source, link to tanzil.net, and retain the required copyright notice in copies and substantial derivatives. The Quran text must not be edited, normalized in-place, or silently re-punctuated. Any search-normalized representation should be stored separately from the displayed source text.

Required notice (retain with the imported text and in app attribution):
> Tanzil Quran Text  
> Copyright (C) Tanzil Project  
> License: Creative Commons Attribution 3.0  
> This copy of the Quran text is carefully produced, highly verified and continuously monitored by a group of specialists in Tanzil Project.  
> Permission is granted to copy and distribute verbatim copies of this text, but changing it is not allowed. This Quran text can be used in any website or application, provided that its source (Tanzil Project) is clearly indicated, and a link is made to tanzil.net to enable users to keep track of changes.  
> Please check updates at https://tanzil.net/updates/

## 2. Quran Urdu translation — Kanzul Iman

**Required translator:** Imam Ahmad Raza Khan (A'la Hazrat).  
**Expected edition identifier where using the Tanzil translation corpus:** `ur.kanzuliman`.  
**Source discovery:** https://tanzil.net/trans/ and https://api.alquran.cloud/v1/edition

The current package does **not** contain copied translation text. Before bundling, verify the exact edition's terms and preserve its translator/publisher attribution. Do not assume that the Arabic-text licence automatically applies to a translation.

## 3. Quran English rendering

The likely matching English work is **The Treasure of Faith**, an English rendition/adaptation of Kanzul Iman, attributed to Imam Ahmad Raza Khan and rendered into English by Prof. Shah Faridul Haque. Kanzuliman Foundation identifies this as a published edition:
https://kanzuliman.org/products/al-quran-kanzul-iman-english-translation

A Tanzil/AlQuran.Cloud edition is commonly identified as `en.ahmedraza`; verify that the exact edition corresponds to the desired published translation and obtain/confirm redistribution terms before shipping. Do not silently substitute another English translation.

## 4. Hadith source — HadeethEnc

**Preferred source:** Encyclopedia of Translated Prophetic Hadiths (HadeethEnc).  
Website: https://hadeethenc.com  
Urdu home/download page: https://hadeethenc.com/ur/home  
Developers/API link is available from the site navigation.

HadeethEnc publishes Arabic, English and Urdu downloads (including Excel, CSV and SQLite formats). Its published terms for republishing translations require:
1. No modification, addition, or deletion of the content.
2. Clearly identify the publisher and source (HadeethEnc.com).
3. Mention the version number when republishing.
4. Keep translation version information inside the document.
5. Notify the source of any note on the translation.
6. Update translations according to the latest version issued by the source.
7. Do not include inappropriate advertisements when displaying the content.

NOOR is planned as ad-free. Import the Arabic, English and Urdu editions from the same matching Hadith record; join on the stable source ID, not row order. Preserve collection/reference and grading metadata. Do not merge translations from unrelated publishers.

## 5. Source selection and verification policy

- Prefer HadeethEnc records with an explicit source reference and grading.
- Keep the grading authority and exact grade string; do not convert a scholar's wording into a stronger claim.
- If a narration's grading differs between authorities, preserve the source's grading and flag it for scholarly review.
- Do not label a Hadith "Sahih" unless the source record supports that label.
- Do not create paraphrases and present them as verbatim Hadith.
- Keep Quran translation text as published; category labels are NOOR editorial metadata, not part of the translation.
- Store source edition, version, retrieval date, licence URL, and source record ID with every item.

## 6. Status of this delivery

The Quran workbook/JSON contains 750 **reference candidates** only. Arabic and Kanzul Iman translation fields are intentionally empty until exact source text can be imported and matched.
The Hadith workbook/JSON contains 250 **editorial import slots** only. No Hadith text, source number, or authenticity grade has been invented. The HadeethEnc bulk-download links were visible, but the automated retrieval in this preparation session was rate-limited; the source records still need to be imported.

This is a research/import scaffold, **not a publication-ready religious content corpus**. Do not ship the null-text records to users.
