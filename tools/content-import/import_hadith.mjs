// NOOR — HadeethEnc import pipeline.
//
// Imports Hadith records VERBATIM from the HadeethEnc public API (https://hadeethenc.com).
// Nothing here generates, paraphrases or alters religious text. Arabic, English and Urdu
// are joined on the stable HadeethEnc record ID (never on row order).
//
// Selection is editorial: for each NOOR topic slot we walk the mapped HadeethEnc
// categories, keep records that have an explicit grade, prefer shorter narrations
// (suited to short reminders) and de-duplicate by ID. Every imported record is marked
// PENDING_REVIEW — a qualified reviewer must approve it before release builds show it.
//
// Usage:  node tools/content-import/import_hadith.mjs
// Output: tools/content-import/out/hadith_imported.json

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const OUT_DIR = path.join(here, "out");
const CACHE_DIR = path.join(here, ".cache");
fs.mkdirSync(OUT_DIR, { recursive: true });
fs.mkdirSync(CACHE_DIR, { recursive: true });

const API = "https://hadeethenc.com/api/v1";
const DELAY_MS = 350;

// NOOR topic slot -> [target count, HadeethEnc category ids (in priority order)]
const SLOTS = [
  ["Good character and humanity", 40, [282, 287, 636, 340]],
  ["Kindness, mercy and compassion", 35, [654, 341, 297, 280, 282]],
  ["Faith, worship and remembrance", 35, [278, 300, 302, 301, 299, 271, 314]],
  ["Justice, equality and rights", 30, [661, 340, 283, 318, 150]],
  ["Charity and helping others", 30, [511, 277, 281, 509]],
  ["Peace, forgiveness and patience", 30, [321, 653, 314, 316, 322, 307]],
  ["Knowledge, wisdom and personal growth", 25, [270, 629, 284, 322, 317]],
  ["Family and social relationships", 25, [273, 274, 611, 678, 571, 286, 295]],
];

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function getJson(url) {
  const key = url.replace(/[^a-z0-9]+/gi, "_").slice(-180);
  const cached = path.join(CACHE_DIR, key + ".json");
  if (fs.existsSync(cached)) return JSON.parse(fs.readFileSync(cached, "utf8"));
  for (let attempt = 0; attempt < 5; attempt++) {
    await sleep(DELAY_MS * (attempt + 1));
    try {
      const res = await fetch(url, { headers: { "User-Agent": "NOOR-content-import/0.1" } });
      if (res.status === 429) {
        const wait = Number(res.headers.get("retry-after") || 10) * 1000;
        await sleep(wait);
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
}

async function listCategory(catId) {
  const ids = [];
  let page = 1;
  for (;;) {
    const body = await getJson(`${API}/hadeeths/list/?language=en&category_id=${catId}&page=${page}&per_page=100`);
    for (const d of body.data || []) {
      if (d.translations?.includes("ur") && d.translations?.includes("en")) ids.push(d.id);
    }
    if (page >= Number(body.meta?.last_page || 1)) break;
    page++;
  }
  return ids;
}

const strip = (s) => (typeof s === "string" ? s.replace(/\r/g, "").trim() : s);

async function main() {
  const used = new Set();
  const records = [];
  let seq = 0;
  for (const [slotName, target, cats] of SLOTS) {
    const candidates = [];
    for (const c of cats) {
      for (const id of await listCategory(c)) {
        if (!used.has(id) && !candidates.includes(id)) candidates.push(id);
      }
    }
    // Fetch English detail for candidates, then rank by length (short reminders first).
    const details = [];
    for (const id of candidates) {
      if (details.length >= target * 3) break;
      const en = await getJson(`${API}/hadeeths/one/?language=en&id=${id}`);
      if (!en?.hadeeth || !en?.hadeeth_ar || !en?.grade || !en?.attribution) continue;
      details.push(en);
    }
    details.sort((a, b) => a.hadeeth.length - b.hadeeth.length);
    let taken = 0;
    for (const en of details) {
      if (taken >= target) break;
      if (en.hadeeth.length > 700) continue; // too long for a glanceable reminder
      const ur = await getJson(`${API}/hadeeths/one/?language=ur&id=${en.id}`);
      if (!ur?.hadeeth || String(ur.id) !== String(en.id)) continue;
      used.add(en.id);
      taken++;
      seq++;
      records.push({
        id: `HAD-${String(seq).padStart(4, "0")}`,
        hadeethenc_id: String(en.id),
        category_candidate: slotName,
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
        source_url: `https://hadeethenc.com/en/browse/hadith/${en.id}`,
        source_version: `HadeethEnc API v1, retrieved ${new Date().toISOString().slice(0, 10)}`,
        verification_status: "PENDING_REVIEW",
      });
    }
    console.log(`${slotName}: ${taken}/${target} (pool ${candidates.length})`);
  }
  const out = {
    dataset: "NOOR Hadith import from HadeethEnc",
    version: "0.2-imported",
    created: new Date().toISOString(),
    source: "HadeethEnc.com — Encyclopedia of Translated Prophetic Hadiths",
    terms:
      "Republished without modification. Source: HadeethEnc.com. Translation version information retained per record. No advertisements.",
    status: "Imported verbatim; PENDING_REVIEW — requires qualified scholarly review before release.",
    actual_count: records.length,
    records,
  };
  fs.writeFileSync(path.join(OUT_DIR, "hadith_imported.json"), JSON.stringify(out, null, 2));
  console.log(`Wrote ${records.length} records`);
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
