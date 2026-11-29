// NOOR — fetch hadith proposed in the Review Portal, VERBATIM from the HadeethEnc API.
//
// Reads proposals from WP_app/reviews/*.json (see reviews_lib.mjs), fetches the Arabic/English
// and Urdu records by their HadeethEnc id and writes out/hadith_additions.json. Nothing is
// generated or altered. Records are added to the content as PENDING_REVIEW by build_content.mjs.
//
// Usage:  node tools/content-import/import_additions.mjs   (then build_content.mjs)

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { loadReviews } from "./reviews_lib.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, "..", "..");
const OUT = path.join(here, "out", "hadith_additions.json");
const API = "https://hadeethenc.com/api/v1";
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const strip = (s) => (s == null ? s : String(s).replace(/^﻿/, "").trim());

async function getJson(url) {
  for (let attempt = 0; attempt < 4; attempt++) {
    await sleep(400 * (attempt + 1));
    try {
      const res = await fetch(url, { headers: { "User-Agent": "NOOR-content-import/0.2" } });
      if (res.status === 404) return null;
      if (res.status === 429) { await sleep(Number(res.headers.get("retry-after") || 10) * 1000); continue; }
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return await res.json();
    } catch (e) {
      if (attempt === 3) throw new Error(`${url}: ${e.message}`);
    }
  }
  return null;
}

const existing = fs.existsSync(OUT) ? JSON.parse(fs.readFileSync(OUT, "utf8")).records : [];
const have = new Map(existing.map((r) => [String(r.hadeethenc_id), r]));
const { proposals, warnings } = loadReviews(root);
warnings.forEach((w) => console.warn(w));

let added = 0;
for (const p of proposals.filter((p) => p.kind === "hadith")) {
  if (have.has(p.hadeethenc_id)) continue;
  const en = await getJson(`${API}/hadeeths/one/?language=en&id=${p.hadeethenc_id}`);
  const ur = await getJson(`${API}/hadeeths/one/?language=ur&id=${p.hadeethenc_id}`);
  if (!en?.hadeeth || !en?.hadeeth_ar || !ur?.hadeeth || String(ur.id) !== String(en.id)) {
    console.warn(`#${p.hadeethenc_id}: not available in Arabic + English + Urdu on HadeethEnc — skipped`);
    continue;
  }
  if (!en.grade) {
    console.warn(`#${p.hadeethenc_id}: HadeethEnc publishes no grade — skipped (grade is required)`);
    continue;
  }
  have.set(p.hadeethenc_id, {
    hadeethenc_id: String(en.id),
    category_candidate: p.category,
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
  });
  added++;
  console.log(`#${p.hadeethenc_id}: fetched`);
}

fs.mkdirSync(path.dirname(OUT), { recursive: true });
fs.writeFileSync(OUT, JSON.stringify({ source: "HadeethEnc.com (verbatim)", records: [...have.values()] }, null, 2));
console.log(`Hadith additions: ${added} new, ${have.size} total`);
