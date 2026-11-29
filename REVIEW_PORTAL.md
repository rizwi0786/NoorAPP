# NOOR Review Portal — setup and workflow

Scholars approve every ayah and hadith before it can appear in public (release) builds.
The portal is a static website in `review-portal/`, hosted free on GitHub Pages.

```
Scholar opens the portal → reviews → Approve / Needs changes / Reject → "Download my decisions"
  → file goes into reviews/ in the GitHub repo → "Publish content" Action rebuilds + republishes
  → NOOR app downloads the new approved content (daily, hash-checked) → shown to users
```

## Live setup

- Repository: https://github.com/rizwi0786/NoorAPP (root = this `WP_app` folder, branch `main`)
- Portal: https://rizwi0786.github.io/NoorAPP/ (Settings → Pages → Source: **GitHub Actions**)
- App feed: `noor.contentFeedUrl=https://rizwi0786.github.io/NoorAPP/content` in `noor-android/gradle.properties`.
  The app checks it once a day; Settings → About → Content updates → **Check now** forces it.

## Reviewer access (secret codes)

Only invited reviewers can use the portal. Each has a personal secret code:

```
node tools/content-import/add_reviewer.mjs "Mufti Abdullah Khan"     # prints the code ONCE
node tools/content-import/add_reviewer.mjs --remove "Mufti Abdullah Khan"
node tools/content-import/add_reviewer.mjs --list
```

Commit and push `reviews/reviewers.json` afterwards. Give the code to the reviewer privately
(it is not stored anywhere; to replace a lost code, run the add command again for the same name).

How it is enforced: the code turns into a personal Ed25519 signing key in the reviewer's browser.
The repo only holds the matching public key. Every downloaded review file is signed, and the build
ignores files that are unsigned, edited after signing, or from a reviewer not in `reviewers.json`.
Note: the content itself (the verses and hadith) is public on the site, as it is in the app.

## Reviewing

- Reviewers sign in with their name and secret code; the name is recorded with every decision.
- **Approve** is only possible after ticking the whole checklist (07_ISLAMIC_CONTENT_POLICY §4).
- **Needs changes** and **Reject** require a note.
- Decisions are kept in the reviewer's browser until they press **Download my decisions**.
  They send you that `.json` file, or upload it themselves via **Upload to GitHub** (needs repo access).
- **Propose new**: reviewers can propose any ayah (surah:ayah) or a HadeethEnc hadith (by its number).
  Proposals enter the list as *pending* and need an approval like everything else.

## Rules the build enforces

- Only correctly signed files from listed reviewers count.
- Files in `reviews/` are the audit trail: never edit or delete them. The latest decision per record wins.
- An approval is tied to the exact text (SHA-256). If a source text changes, the record goes back to pending.
- Ayah text always comes from the bundled verbatim editions; hadith text is fetched verbatim from HadeethEnc.
- Release builds display **VERIFIED** records only; debug builds also show pending ones, badged.

## Before publishing an app release

Run locally so the APK bundles the latest approvals (the app also updates itself from the feed):

```
node tools/content-import/import_additions.mjs
node tools/content-import/build_content.mjs
```

Then commit the regenerated `noor-android/app/src/main/assets/content/noor_content.json`.

## Local preview of the portal

Any static server works, e.g. `npx serve review-portal` → open the printed address.
(Opening `index.html` directly from disk will not load the content.)
