// NOOR — build the bundled, normalized content asset for the Android app.
//
// Quran: joins the curated reference list (quran_curated.mjs: surah:ayah references grouped by
//        topic, no text) to the source texts on (surah, ayah). Text is copied VERBATIM:
//          * Arabic  — quran_arabic.json   (edition "quran-uthmani", Tanzil Uthmani text)
//          * Urdu    — urdu_quran.json     (edition "ur.kanzuliman", Kanzul Iman)
//          * English — english_quran.json  (edition "en.ahmedraza", Ahmed Raza Khan)
// Hadith: merges tools/content-import/out/hadith_imported.json (HadeethEnc, verbatim; the list of
//        HadeethEnc ids is hadith_curated.json, fetched by import_hadith.mjs).
// Ids:   a record that was in the first NOOR list keeps its id (legacy_ids.json), so favourites,
//        history and review decisions stay attached; new ayahs are QUR-SSS-AAA, new hadith HAD-X<id>.
//
// Review: every record is PENDING_REVIEW unless approved — either in review_approvals.json (legacy,
//         hand-maintained) or by a decision file from the Review Portal in WP_app/reviews/
//         (see reviews_lib.mjs). Portal approvals are bound to the content hash.
// Additions: ayahs proposed in the portal are added from the local verbatim editions; proposed
//         hadith are added from out/hadith_additions.json (run import_additions.mjs first).
// Outputs: the app asset, plus the Review Portal site data and the app's remote content feed
//         (review-portal/content/noor_content.json + version.json + review_state.json).
//
// Usage:  node tools/content-import/build_content.mjs
// Output: noor-android/app/src/main/assets/content/noor_content.json

import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import { fileURLToPath } from "node:url";
import { loadReviews, loadReviewers, quranAdditionId, hadithAdditionId } from "./reviews_lib.mjs";
import { curatedRefs, TOPICS } from "./quran_curated.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, "..", "..");
const read = (p) => JSON.parse(fs.readFileSync(path.join(root, p), "utf8"));

const legacyIds = JSON.parse(fs.readFileSync(path.join(here, "legacy_ids.json"), "utf8"));
const TOPIC_NAMES = Object.keys(TOPICS);
const DEFAULT_TOPIC = "Faith and knowing Allah";
const ar = read("quran_arabic.json").data;
const en = read("english_quran.json").data;
const ur = read("urdu_quran.json").data;

const approvalsPath = path.join(here, "review_approvals.json");
const approvals = fs.existsSync(approvalsPath)
  ? JSON.parse(fs.readFileSync(approvalsPath, "utf8")).approved || []
  : [];
const approvedById = new Map(approvals.map((a) => [a.id, a]));
const reviews = loadReviews(root);
for (const w of reviews.warnings) console.warn(w);

const expectEdition = (d, id) => {
  if (d.edition.identifier !== id) throw new Error(`Expected edition ${id}, got ${d.edition.identifier}`);
};
expectEdition(ar, "quran-uthmani");
expectEdition(en, "en.ahmedraza");
expectEdition(ur, "ur.kanzuliman");

const index = (d) => {
  const m = new Map();
  for (const s of d.surahs) for (const a of s.ayahs) m.set(`${s.number}:${a.numberInSurah}`, { s, a });
  return m;
};
const arIdx = index(ar);
const enIdx = index(en);
const urIdx = index(ur);

const slug = (s) =>
  s.toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "");
const sha256 = (...parts) => crypto.createHash("sha256").update(parts.join("\u0000"), "utf8").digest("hex");

const pending = { status: "PENDING_REVIEW", reviewedBy: null, reviewedAt: null };
const reviewFields = (id, hash) => {
  const d = reviews.latest.get(id);
  if (d) {
    if (d.hash && d.hash !== hash) {
      problems.push(`${id}: ${d.decision} by ${d.reviewer} was for an earlier text (hash changed) — back to pending review`);
      return pending;
    }
    const by = { reviewedBy: d.reviewer, reviewedAt: new Date(d.at).toISOString().slice(0, 10) };
    if (d.decision === "approve") return { status: "VERIFIED", ...by };
    if (d.decision === "reject") return { status: "REJECTED", ...by };
    return pending; // "changes" requested: stays pending, note visible in the portal
  }
  const a = approvedById.get(id);
  return a ? { status: "VERIFIED", reviewedBy: a.reviewed_by, reviewedAt: a.reviewed_at } : pending;
};

const items = [];
const problems = [];

// The topics, in the order the app and the portal show them. A record naming any other topic
// (an older portal proposal, a typing mistake) is filed under DEFAULT_TOPIC and reported.
const categories = new Map(TOPIC_NAMES.map((name) => [slug(name), { id: slug(name), name }]));
const addCategory = (name, what) => {
  const id = slug(name || "");
  if (categories.has(id)) return id;
  problems.push(`${what}: unknown topic "${name}" — filed under "${DEFAULT_TOPIC}"`);
  return slug(DEFAULT_TOPIC);
};

// AlQuran.Cloud prepends the Basmala to ayah 1 of surahs other than 1 and 9. We keep the text
// verbatim and record the prefix length so the app can present the Basmala as a separate header.
const BASMALA = arIdx.get("1:1").a.text.replace(/^﻿/, "");
const basmalaPrefixLength = (surah, ayah, text) => {
  if (ayah !== 1 || surah === 1 || surah === 9) return 0;
  const off = text.startsWith("﻿") ? 1 : 0;
  return text.slice(off).startsWith(BASMALA) ? off + BASMALA.length : 0;
};

const quranKeys = new Set();
const addQuran = (r) => {
  const key = `${r.surah_number}:${r.ayah_number}`;
  const A = arIdx.get(key), E = enIdx.get(key), U = urIdx.get(key);
  if (!A || !E || !U) {
    problems.push(`${r.id} ${key}: missing source ayah`);
    return;
  }
  quranKeys.add(key);
  const hash = sha256(A.a.text, E.a.text, U.a.text);
  items.push({
    id: r.id,
    type: "QURAN",
    category: addCategory(r.category_candidate, r.id),
    ref: key,
    surah: r.surah_number,
    ayah: r.ayah_number,
    surahAr: A.s.name,
    surahEn: A.s.englishName,
    surahEnMeaning: A.s.englishNameTranslation,
    ar: A.a.text,            // verbatim — display layer strips only a leading BOM if present
    basmalaPrefix: basmalaPrefixLength(r.surah_number, r.ayah_number, A.a.text),
    en: E.a.text,
    ur: U.a.text,
    sourceAr: "tanzil-uthmani",
    sourceEn: "en-ahmedraza",
    sourceUr: "ur-kanzuliman",
    hash,
    ...(r.proposed_by ? { proposedBy: r.proposed_by } : {}),
    ...reviewFields(r.id, hash),
  });
};
for (const c of curatedRefs()) {
  addQuran({ id: legacyIds.quran[c.ref] || quranAdditionId(c.surah, c.ayah), surah_number: c.surah, ayah_number: c.ayah, category_candidate: c.topic });
}

// Ayahs proposed in the Review Portal (verbatim from the same local editions).
for (const p of reviews.proposals.filter((p) => p.kind === "quran")) {
  const key = `${p.surah}:${p.ayah}`;
  if (quranKeys.has(key)) continue; // already in the set
  addQuran({ id: legacyIds.quran[key] || quranAdditionId(p.surah, p.ayah), surah_number: p.surah, ayah_number: p.ayah, category_candidate: p.category || DEFAULT_TOPIC, proposed_by: p.reviewer });
}

const hadithPath = path.join(here, "out", "hadith_imported.json");
let hadithCount = 0;
const addHadith = (r) => {
    if (!r.arabic_text || !r.english_translation || !r.urdu_translation || !r.authenticity_grade) {
      problems.push(`${r.id}: incomplete hadith record skipped`);
      return;
    }
    hadithCount++;
    const hash = sha256(r.arabic_text, r.english_translation, r.urdu_translation);
    items.push({
      id: r.id,
      type: "HADITH",
      category: addCategory(r.category_candidate, r.id),
      ref: `HadeethEnc #${r.hadeethenc_id}`,
      externalId: r.hadeethenc_id,
      titleEn: r.title_en,
      titleUr: r.title_ur,
      ar: r.arabic_text,
      en: r.english_translation,
      ur: r.urdu_translation,
      attributionEn: r.attribution_en,
      attributionUr: r.attribution_ur,
      gradeEn: r.authenticity_grade,
      gradeUr: r.authenticity_grade_ur,
      gradingAuthority: r.grading_authority,
      explanationEn: r.explanation_en,
      explanationUr: r.explanation_ur,
      sourceUrl: r.source_url,
      sourceVersion: r.source_version,
      sourceAr: "hadeethenc",
      sourceEn: "hadeethenc",
      sourceUr: "hadeethenc",
      hash,
      ...(r.proposed_by ? { proposedBy: r.proposed_by } : {}),
      ...reviewFields(r.id, hash),
    });
};
if (fs.existsSync(hadithPath)) {
  const h = JSON.parse(fs.readFileSync(hadithPath, "utf8"));
  const known = new Set(h.records.map((r) => String(r.hadeethenc_id)));
  for (const r of h.records) addHadith(r);
  // Hadith proposed in the Review Portal, fetched verbatim by import_additions.mjs.
  const addPath = path.join(here, "out", "hadith_additions.json");
  const fetched = fs.existsSync(addPath) ? JSON.parse(fs.readFileSync(addPath, "utf8")).records : [];
  const byHid = new Map(fetched.map((r) => [String(r.hadeethenc_id), r]));
  for (const p of reviews.proposals.filter((p) => p.kind === "hadith")) {
    if (known.has(p.hadeethenc_id)) continue;
    known.add(p.hadeethenc_id);
    const r = byHid.get(p.hadeethenc_id);
    if (!r) { problems.push(`Proposed hadith #${p.hadeethenc_id}: not fetched yet — run import_additions.mjs`); continue; }
    addHadith({ ...r, id: legacyIds.hadith[p.hadeethenc_id] || hadithAdditionId(p.hadeethenc_id), category_candidate: p.category || r.category_candidate || DEFAULT_TOPIC, proposed_by: p.reviewer });
  }
} else {
  console.warn("No hadith import found — run import_hadith.mjs first. Building Quran-only asset.");
}

// Integrity checks
const ids = new Set();
for (const it of items) {
  if (ids.has(it.id)) problems.push(`duplicate id ${it.id}`);
  ids.add(it.id);
}
const extIds = new Set();
for (const it of items.filter((i) => i.type === "HADITH")) {
  if (extIds.has(it.externalId)) problems.push(`duplicate HadeethEnc id ${it.externalId}`);
  extIds.add(it.externalId);
}

const sources = [
  {
    id: "tanzil-uthmani",
    name: "Tanzil Quran Text (Uthmani)",
    language: "ar",
    licenseName: "Creative Commons Attribution 3.0 (verbatim copies only)",
    licenseUrl: "https://tanzil.net/docs/Text_License",
    url: "https://tanzil.net",
    notice:
      "Tanzil Quran Text\nCopyright (C) Tanzil Project\nLicense: Creative Commons Attribution 3.0\n\nThis copy of the Quran text is carefully produced, highly verified and continuously monitored by a group of specialists in Tanzil Project.\n\nPermission is granted to copy and distribute verbatim copies of this text, but changing it is not allowed. This Quran text can be used in any website or application, provided that its source (Tanzil Project) is clearly indicated, and a link is made to tanzil.net to enable users to keep track of changes.\n\nPlease check updates at https://tanzil.net/updates/",
    edition: "quran-uthmani (via AlQuran.Cloud distribution)",
  },
  {
    id: "ur-kanzuliman",
    name: "Kanzul Iman — Imam Ahmad Raza Khan",
    language: "ur",
    licenseName: "Redistribution terms pending confirmation",
    licenseUrl: "https://tanzil.net/trans/",
    url: "https://tanzil.net/trans/",
    notice: "Urdu translation: Kanzul Iman by Imam Ahmad Raza Khan (A'la Hazrat). Edition identifier ur.kanzuliman.",
    edition: "ur.kanzuliman",
  },
  {
    id: "en-ahmedraza",
    name: "English rendering of Kanzul Iman — Ahmed Raza Khan",
    language: "en",
    licenseName: "Redistribution terms pending confirmation",
    licenseUrl: "https://tanzil.net/trans/",
    url: "https://kanzuliman.org/products/al-quran-kanzul-iman-english-translation",
    notice: "English translation edition en.ahmedraza (Ahmed Raza Khan). Edition correspondence to 'The Treasure of Faith' pending verification.",
    edition: "en.ahmedraza",
  },
  {
    id: "hadeethenc",
    name: "HadeethEnc.com — Encyclopedia of Translated Prophetic Hadiths",
    language: "ar,en,ur",
    licenseName: "HadeethEnc republishing terms (no modification; cite source & version; no inappropriate ads)",
    licenseUrl: "https://hadeethenc.com",
    url: "https://hadeethenc.com",
    notice:
      "Hadith texts, translations, attributions and grades are republished without modification from HadeethEnc.com. Grades are shown exactly as published by the source.",
    edition: "HadeethEnc API v1",
  },
];

// contentVersion: monotonic AND reproducible (the GitHub Action and a local build give the same
// number). Installed apps import a bundled asset or a remote feed only when it is newer.
//   = max(previous asset version, time of the latest review activity), +1 if text changed otherwise.
const outDir = path.join(root, "noor-android", "app", "src", "main", "assets", "content");
const assetPath = path.join(outDir, "noor_content.json");
const prev = fs.existsSync(assetPath) ? JSON.parse(fs.readFileSync(assetPath, "utf8")) : null;
const digestOf = (list) => sha256(...list.map((i) => [i.id, i.hash, i.status, i.category, i.reviewedBy || ""].join("|")));
const digest = digestOf(items);
let contentVersion = prev?.contentVersion || Math.floor(Date.now() / 1000);
if (!prev || digestOf(prev.items) !== digest) {
  contentVersion = Math.max(contentVersion + 1, Math.floor(reviews.lastActivity / 1000));
}

const out = {
  schema: 1,
  contentVersion,
  digest,
  generatedAt: prev && prev.contentVersion === contentVersion ? prev.generatedAt : new Date().toISOString(),
  sources,
  categories: [...categories.values()],
  items,
};

fs.mkdirSync(outDir, { recursive: true });
const payload = JSON.stringify(out);
fs.writeFileSync(assetPath, payload);

// Review Portal + remote feed for the app (served by GitHub Pages from review-portal/).
const siteDir = path.join(root, "review-portal", "content");
fs.mkdirSync(siteDir, { recursive: true });
fs.writeFileSync(path.join(siteDir, "noor_content.json"), payload);
fs.writeFileSync(path.join(siteDir, "version.json"), JSON.stringify({
  schema: 1,
  contentVersion,
  sha256: crypto.createHash("sha256").update(payload, "utf8").digest("hex"),
  bytes: Buffer.byteLength(payload, "utf8"),
  verified: items.filter((i) => i.status === "VERIFIED").length,
}, null, 2));
const decisions = {};
for (const [id, d] of reviews.latest) decisions[id] = { decision: d.decision, reviewer: d.reviewer, at: new Date(d.at).toISOString(), note: d.note || "", hash: d.hash || null };
// Public verification data for the portal's sign-in (never the codes themselves).
fs.writeFileSync(path.join(siteDir, "reviewers.json"), JSON.stringify({
  reviewers: loadReviewers(root).map(({ name, salt, publicKey, iterations }) => ({ name, salt, publicKey, iterations })),
}));
fs.writeFileSync(path.join(siteDir, "review_state.json"), JSON.stringify({
  generatedAt: out.generatedAt,
  decisions,
  history: reviews.events.map((e) => ({ id: e.id, decision: e.decision, reviewer: e.reviewer, at: new Date(e.at).toISOString(), note: e.note || "" })),
  proposals: reviews.proposals.map((p) => ({ kind: p.kind, surah: p.surah, ayah: p.ayah, hadeethenc_id: p.hadeethenc_id, category: p.category, note: p.note || "", reviewer: p.reviewer, at: new Date(p.at).toISOString() })),
  problems,
}));

const quranCount = items.filter((i) => i.type === "QURAN").length;
const verified = items.filter((i) => i.status === "VERIFIED").length;
const report = [
  `# Content build report`,
  ``,
  `Generated: ${out.generatedAt}`,
  ``,
  `| Dataset | Records | Verified by reviewer |`,
  `|---|---:|---:|`,
  `| Quran | ${quranCount} | ${items.filter((i) => i.type === "QURAN" && i.status === "VERIFIED").length} |`,
  `| Hadith | ${hadithCount} | ${items.filter((i) => i.type === "HADITH" && i.status === "VERIFIED").length} |`,
  ``,
  `Total verified: ${verified}. Rejected: ${items.filter((i) => i.status === "REJECTED").length}. Content version: ${contentVersion}. Release builds only display VERIFIED records.`,
  ``,
  `## Topics`,
  ``,
  `| Topic | Quran | Hadith |`,
  `|---|---:|---:|`,
  ...[...categories.values()].map((c) => `| ${c.name} | ${items.filter((i) => i.type === "QURAN" && i.category === c.id).length} | ${items.filter((i) => i.type === "HADITH" && i.category === c.id).length} |`),
  ``,
  `## Problems`,
  problems.length ? problems.map((p) => `- ${p}`).join("\n") : "None",
].join("\n");
fs.writeFileSync(path.join(here, "out", "BUILD_REPORT.md"), report);
console.log(report);
