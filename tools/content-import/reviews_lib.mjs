// NOOR — review decisions from the Review Portal.
//
// Reviewers export one JSON file per session from the portal ("Download my decisions") and the
// maintainer commits it to WP_app/reviews/. Files are never edited or deleted: together they are
// the audit trail. This module replays all of them in time order (latest decision per record wins)
// together with the legacy hand-maintained review_approvals.json.
//
// Decision file format (noor-review/1):
// {
//   "format": "noor-review/1",
//   "reviewer": "Full Name",
//   "exported_at": "2026-12-01T10:00:00.000Z",
//   "decisions": [{ "id": "QUR-0001", "decision": "approve"|"reject"|"changes",
//                   "hash": "<content hash the reviewer saw>", "note": "...", "checklist": [...],
//                   "decided_at": "<ISO time>" }],
//   "proposals": [{ "kind": "quran", "surah": 2, "ayah": 255, "category": "...", "note": "...", "proposed_at": "..." },
//                 { "kind": "hadith", "hadeethenc_id": "1234", "category": "...", "note": "...", "proposed_at": "..." }]
// }
//
// Approvals are bound to the content hash: if the text changes later, the approval no longer applies
// and the record returns to PENDING_REVIEW until it is reviewed again.
//
// Authentication: every file must carry "signed_payload" (the exact JSON that was signed) and an
// Ed25519 "signature" made with the reviewer's secret code (see add_reviewer.mjs). Only the
// payload is trusted; files that are unsigned, tampered with, or from a reviewer not listed in
// reviews/reviewers.json are ignored.

import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";

export const PBKDF2_ITERATIONS = 200000;
const PKCS8_ED25519_PREFIX = Buffer.from("302e020100300506032b657004220420", "hex");

/** Codes are compared case-insensitively, ignoring spaces and dashes. */
export const normalizeCode = (code) => String(code).toUpperCase().replace(/[^A-Z0-9]/g, "");

/** code + salt → Ed25519 key (PBKDF2-SHA256). Must match review-portal/app.js. */
export function deriveKeys(code, saltHex, iterations = PBKDF2_ITERATIONS) {
  const seed = crypto.pbkdf2Sync(normalizeCode(code), Buffer.from(saltHex, "hex"), iterations, 32, "sha256");
  const privateKey = crypto.createPrivateKey({ key: Buffer.concat([PKCS8_ED25519_PREFIX, seed]), format: "der", type: "pkcs8" });
  return { privateKey, publicKey: crypto.createPublicKey(privateKey) };
}

export const derivePublicKey = (code, saltHex, iterations) => deriveKeys(code, saltHex, iterations).publicKey.export({ format: "jwk" }).x;

export function verifySignature(publicKeyX, payload, signatureB64) {
  try {
    const key = crypto.createPublicKey({ key: { kty: "OKP", crv: "Ed25519", x: publicKeyX }, format: "jwk" });
    return crypto.verify(null, Buffer.from(payload, "utf8"), key, Buffer.from(signatureB64, "base64"));
  } catch {
    return false;
  }
}

export function loadReviewers(root) {
  const p = path.join(root, "reviews", "reviewers.json");
  if (!fs.existsSync(p)) return [];
  return (JSON.parse(fs.readFileSync(p, "utf8")).reviewers || []).filter((r) => r && typeof r === "object" && r.publicKey && r.salt);
}

export function loadReviews(root) {
  const dir = path.join(root, "reviews");
  const warnings = [];
  const reviewers = new Map(loadReviewers(root).map((r) => [r.name.trim().toLowerCase(), r]));

  const events = [];
  const proposals = [];
  const files = fs.existsSync(dir) ? fs.readdirSync(dir).filter((f) => f.endsWith(".json") && f !== "reviewers.json").sort() : [];
  for (const f of files) {
    let doc;
    try {
      const outer = JSON.parse(fs.readFileSync(path.join(dir, f), "utf8"));
      if (typeof outer.signed_payload !== "string" || typeof outer.signature !== "string") {
        warnings.push(`reviews/${f}: not signed — skipped (export it again from the portal)`);
        continue;
      }
      doc = JSON.parse(outer.signed_payload);
      const who = reviewers.get(String(doc.reviewer || "").trim().toLowerCase());
      if (!who) {
        warnings.push(`reviews/${f}: reviewer "${doc.reviewer}" is not in reviews/reviewers.json — skipped`);
        continue;
      }
      if (!verifySignature(who.publicKey, outer.signed_payload, outer.signature)) {
        warnings.push(`reviews/${f}: signature does not verify for "${doc.reviewer}" — skipped`);
        continue;
      }
    } catch (e) {
      warnings.push(`reviews/${f}: unreadable (${e.message}) — skipped`);
      continue;
    }
    if (doc.format !== "noor-review/1" || !doc.reviewer) {
      warnings.push(`reviews/${f}: not a NOOR review file — skipped`);
      continue;
    }
    const reviewer = String(doc.reviewer).trim();
    for (const d of doc.decisions || []) {
      if (!d.id || !["approve", "reject", "changes"].includes(d.decision)) continue;
      events.push({ ...d, reviewer, file: f, at: Date.parse(d.decided_at || doc.exported_at) || 0 });
    }
    for (const p of doc.proposals || []) {
      if (p.kind === "quran" && Number.isInteger(p.surah) && Number.isInteger(p.ayah)) {
        proposals.push({ ...p, reviewer, file: f, at: Date.parse(p.proposed_at || doc.exported_at) || 0 });
      } else if (p.kind === "hadith" && /^\d+$/.test(String(p.hadeethenc_id || ""))) {
        proposals.push({ ...p, hadeethenc_id: String(p.hadeethenc_id), reviewer, file: f, at: Date.parse(p.proposed_at || doc.exported_at) || 0 });
      }
    }
  }

  // Latest decision per record wins.
  events.sort((a, b) => a.at - b.at);
  const latest = new Map();
  for (const e of events) latest.set(e.id, e);

  const lastActivity = Math.max(0, ...events.map((e) => e.at), ...proposals.map((p) => p.at));
  return { latest, events, proposals, warnings, lastActivity, files };
}

export const quranAdditionId = (s, a) => `QUR-${String(s).padStart(3, "0")}-${String(a).padStart(3, "0")}`;
export const hadithAdditionId = (hid) => `HAD-X${hid}`;
