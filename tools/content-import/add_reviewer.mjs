// NOOR — add a reviewer to the Review Portal.
//
// Generates a personal secret code for the reviewer and stores ONLY its public verification data
// (salt + Ed25519 public key) in reviews/reviewers.json. The code is printed once: give it to the
// reviewer privately. Nobody else (not even the repo) can recover it.
//
// How it is used: the portal turns code + salt into an Ed25519 signing key (PBKDF2-SHA256), checks
// it against the public key, and signs every decision file. build_content.mjs ignores any review
// file whose signature does not verify — so only holders of a code can approve content.
//
// Usage:
//   node tools/content-import/add_reviewer.mjs "Mufti Abdullah Khan"   add (or re-issue a code)
//   node tools/content-import/add_reviewer.mjs --remove "Name"          revoke (their files stop counting)
//   node tools/content-import/add_reviewer.mjs --list

import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import { fileURLToPath } from "node:url";
import { derivePublicKey, PBKDF2_ITERATIONS } from "./reviews_lib.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const file = path.resolve(here, "..", "..", "reviews", "reviewers.json");
const doc = fs.existsSync(file) ? JSON.parse(fs.readFileSync(file, "utf8")) : {};
doc.reviewers = (doc.reviewers || []).filter((r) => typeof r === "object");
doc._comment = "Public verification data only (salt + Ed25519 public key). Secret codes are never stored. Manage with tools/content-import/add_reviewer.mjs.";

const args = process.argv.slice(2);
const save = () => fs.writeFileSync(file, JSON.stringify({ _comment: doc._comment, reviewers: doc.reviewers }, null, 2) + "\n");

if (args[0] === "--list") {
  for (const r of doc.reviewers) console.log(`${r.name}  (added ${r.added})`);
  if (!doc.reviewers.length) console.log("No reviewers yet.");
  process.exit(0);
}
if (args[0] === "--remove") {
  const name = (args[1] || "").trim();
  const before = doc.reviewers.length;
  doc.reviewers = doc.reviewers.filter((r) => r.name.toLowerCase() !== name.toLowerCase());
  save();
  console.log(before === doc.reviewers.length ? `No reviewer named "${name}".` : `Removed "${name}". Their review files no longer count. Commit reviews/reviewers.json.`);
  process.exit(0);
}

const name = args.join(" ").trim();
if (!name) {
  console.error('Usage: node tools/content-import/add_reviewer.mjs "Full Name"');
  process.exit(1);
}

// 20 random characters from an unambiguous alphabet (~100 bits), shown in groups of 4.
const ALPHA = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const bytes = crypto.randomBytes(20);
const raw = [...bytes].map((b) => ALPHA[b % 32]).join("");
const code = "NOOR-" + raw.match(/.{4}/g).join("-");
const salt = crypto.randomBytes(16).toString("hex");
const publicKey = derivePublicKey(code, salt);

doc.reviewers = doc.reviewers.filter((r) => r.name.toLowerCase() !== name.toLowerCase());
doc.reviewers.push({ name, salt, publicKey, iterations: PBKDF2_ITERATIONS, added: new Date().toISOString().slice(0, 10) });
save();

console.log(`\nReviewer added: ${name}`);
console.log(`Secret code (give it privately; it is NOT stored anywhere):\n\n    ${code}\n`);
console.log("Next: commit and push reviews/reviewers.json — the portal accepts the code after the site republishes.");
