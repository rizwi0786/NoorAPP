// NOOR — HadeethEnc import pipeline.
//
// Imports the hadith named in hadith_curated.json VERBATIM from the HadeethEnc public API
// (https://hadeethenc.com). Nothing here generates, paraphrases or alters religious text.
//
//   * hadith_curated.json is the editorial selection: HadeethEnc record ids, each with a NOOR
//     topic. The title kept beside an id is only a label for the human editor; the app never
//     shows it — title, text, attribution and grade all come from the API at import time.
//   * Arabic, English and Urdu are joined on the stable HadeethEnc record id (never on row order).
//   * The grade and the attribution are copied exactly as HadeethEnc publishes them. A record is
//     skipped, and reported, if it is not published in Arabic + English + Urdu, has no grade or
//     attribution, or its grade is not an authentic (sahih) or good (hasan) one.
//   * Every imported record is PENDING_REVIEW: a qualified reviewer must approve it in the
//     Review Portal before a release build shows it.
//
// Usage:  node tools/content-import/import_hadith.mjs      (then build_content.mjs)
// Output: tools/content-import/out/hadith_imported.json

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { TOPICS } from "./quran_curated.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const OUT_DIR = path.join(here, "out");
const CACHE_DIR = path.join(here, ".cache");
fs.mkdirSync(OUT_DIR, { recursive: true });
fs.mkdirSync(CACHE_DIR, { recursive: true });

const API = "https://hadeethenc.com/api/v1";
const DELAY_MS = 350;
const TOPIC_NAMES = new Set(Object.keys(TOPICS));

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function getJson(url) {
  const key = url.replace(/[^a-z0-9]+/gi, "_").slice(-180);
  const cached = path.join(CACHE_DIR, key + ".json");
  if (fs.existsSync(cached)) return JSON.parse(fs.readFileSync(cached, "utf8"));
  for (let attempt = 0; attempt < 5; attempt++) {
    await sleep(DELAY_MS * (attempt + 1));
    try {
      const res = await fetch(url, { headers: { "User-Agent": "NOOR-content-import/0.1" } });
      if (res.status === 404) return null;
      if (res.status === 429) {
        await sleep(Number(res.headers.get("retry-after") || 10) * 1000);
        continue;
      }
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const body = await res.json();
      fs.writeFileSync(cached, JSON.stringify(body));
      return body;
    } catch (e) {
      if (attempt === 4) throw new Error(`${url}: ${e.message}`);
    }
  }
  return null;
}

const strip = (s) => (typeof s === "string" ? s.replace(/\r/g, "").trim() : s);

// The grade is never interpreted beyond this gate: it only decides whether a record may be listed.
const ACCEPTED = /authentic|sah[iī]h|hasan|good|sound/i;
const REFUSED = /weak|da[‘'’`]?[iī]f|fabricat|mawd|munkar|no basis|not authentic|unauthentic|inauthentic/i;
const gradeAccepted = (g) => typeof g === "string" && ACCEPTED.test(g) && !REFUSED.test(g);

async function main() {
  const curated = JSON.parse(fs.readFileSync(path.join(here, "hadith_curated.json"), "utf8"));
  const legacy = JSON.parse(fs.readFileSync(path.join(here, "legacy_ids.json"), "utf8")).hadith;
  const today = new Date().toISOString().slice(0, 10);
  const seen = new Set();
  const records = [];
  const skipped = [];

  for (const c of curated.records) {
    const hid = String(c.hadeethenc_id);
    if (seen.has(hid)) { skipped.push(`#${hid}: listed twice`); continue; }
    seen.add(hid);
    if (!TOPIC_NAMES.has(c.category)) { skipped.push(`#${hid}: unknown topic "${c.category}"`); continue; }
    const en = await getJson(`${API}/hadeeths/one/?language=en&id=${hid}`);
    if (!en?.hadeeth || !en?.hadeeth_ar || String(en.id) !== hid) { skipped.push(`#${hid}: not published in Arabic + English`); continue; }
    if (!en.attribution) { skipped.push(`#${hid}: no attribution published`); continue; }
    if (!gradeAccepted(en.grade)) { skipped.push(`#${hid}: grade "${en.grade ?? ""}" is not an accepted one`); continue; }
    const ur = await getJson(`${API}/hadeeths/one/?language=ur&id=${hid}`);
    if (!ur?.hadeeth || String(ur.id) !== hid) { skipped.push(`#${hid}: not published in Urdu`); continue; }
    records.push({
      id: legacy[hid] || `HAD-X${hid}`,
      hadeethenc_id: hid,
      category_candidate: c.category,
      title_en: strip(en.title),
      title_ur: strip(ur.title),
      arabic_text: strip(en.hadeeth_ar),
      english_translation: strip(en.hadeeth),
      urdu_translation: strip(ur.hadeeth),
      attribution_en: strip(en.attribution),
      attribution_ur: strip(ur.attribution),
      authenticity_grade: strip(en.grade),
      authenticity_grade_ur: strip(ur.grade),
      explanation_en: strip(en.explanation),
      explanation_ur: strip(ur.explanation),
      grading_authority: "As published by HadeethEnc.com (grade string preserved verbatim)",
      source_url: `https://hadeethenc.com/en/browse/hadith/${hid}`,
      source_version: `HadeethEnc API v1, retrieved ${today}`,
      verification_status: "PENDING_REVIEW",
    });
  }

  const out = {
    dataset: "NOOR Hadith import from HadeethEnc",
    version: "0.3-curated",
    created: new Date().toISOString(),
    source: "HadeethEnc.com — Encyclopedia of Translated Prophetic Hadiths",
    terms:
      "Republished without modification. Source: HadeethEnc.com. Translation version information retained per record. No advertisements.",
    status: "Imported verbatim; PENDING_REVIEW — requires qualified scholarly review before release.",
    actual_count: records.length,
    records,
  };
  fs.writeFileSync(path.join(OUT_DIR, "hadith_imported.json"), JSON.stringify(out, null, 2));
  const perTopic = {};
  for (const r of records) perTopic[r.category_candidate] = (perTopic[r.category_candidate] || 0) + 1;
  for (const t of TOPIC_NAMES) console.log(`${String(perTopic[t] || 0).padStart(4)}  ${t}`);
  console.log(`Wrote ${records.length} records; kept ${records.filter((r) => !r.id.startsWith("HAD-X")).length} earlier ids`);
  if (skipped.length) console.log(`Skipped ${skipped.length}:\n  ${skipped.join("\n  ")}`);
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
