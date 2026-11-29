// NOOR Review Portal — static, no server. Decisions live in this browser until downloaded.
(() => {
  "use strict";
  const CFG = window.NOOR_PORTAL || {};
  const STORE = "noor-review-v1";
  const PAGE = 20;
  const CHECKLIST = [
    "Original Arabic matches the cited source",
    "Reference resolves in the cited edition",
    "Translations are faithful and attributed",
    "Hadith grade is accurately attributed (Qur'an: n/a)",
    "Nothing is truncated in a way that changes meaning",
    "Suitable as a short reminder on a lock screen",
  ];

  // ---------- state ----------
  const load = () => { try { return JSON.parse(localStorage.getItem(STORE)) || {}; } catch { return {}; } };
  const st = Object.assign({ reviewer: "", decisions: {}, proposals: [], sent: {}, display: {} }, load());

  // Same fonts as the app. quranSafe = has every Qur'anic annotation mark used in NOOR's ayahs
  // (checked glyph-by-glyph); others are applied to hadith only, ayahs stay in Amiri Quran.
  const AR_FONTS = [
    { name: "Amiri Quran", quranSafe: true, note: "Mushaf style" },
    { name: "Amiri", quranSafe: true },
    { name: "Scheherazade New", quranSafe: true },
    { name: "Noto Naskh Arabic", quranSafe: true, note: "clean Naskh" },
    { name: "Lateef", quranSafe: true },
    { name: "Reem Kufi", quranSafe: false, note: "Kufi" },
    { name: "Cairo", quranSafe: false, note: "modern" },
    { name: "Markazi Text", quranSafe: false },
    { name: "Aref Ruqaa", quranSafe: false, note: "Ruqʿah" },
  ];
  const UR_FONTS = [
    { name: "Noto Nastaliq Urdu", nastaliq: true },
    { name: "Gulzar", nastaliq: true },
    { name: "Noto Naskh Arabic" },
    { name: "Scheherazade New" },
    { name: "Lateef" },
    { name: "Amiri" },
  ];

  function applyDisplay() {
    const d = st.display;
    const ar = AR_FONTS.find((f) => f.name === d.ar) || AR_FONTS[0];
    const ur = UR_FONTS.find((f) => f.name === d.ur) || UR_FONTS[0];
    const root = document.documentElement.style;
    root.setProperty("--f-quran", `"${ar.quranSafe ? ar.name : "Amiri Quran"}"`);
    root.setProperty("--f-hadith", `"${ar.name === "Amiri Quran" ? "Amiri" : ar.name}"`);
    root.setProperty("--f-urdu", `"${ur.name}"`);
    root.setProperty("--ur-lh", ur.nastaliq ? "2.3" : "1.9");
    root.setProperty("--fs", String(d.scale || 1));
    $("dScale").textContent = Math.round((d.scale || 1) * 100) + "%";
    $("dSummary").textContent = `· ${ar.name} · ${ur.name} · ${Math.round((d.scale || 1) * 100)}%`;
    $("dNote").textContent = ar.quranSafe
      ? "Same fonts as the NOOR app, so you see what users will see."
      : `${ar.name} lacks some Qur'anic marks: it is used for hadith only; ayahs stay in Amiri Quran (as in the app).`;
  }

  // Visual font picker: every font shows a live sample, so nothing needs trial and error.
  const SAMPLE_AR = "إِنَّمَا الأَعْمَالُ";
  const SAMPLE_UR = "اللہ کے نام سے";

  function renderTiles(box, list, current, sample, onPick) {
    box.replaceChildren(...list.map((f, i) => {
      const on = f.name === current || (!current && i === 0);
      const tile = h("button", { type: "button", class: "tile" + (on ? " on" : ""), role: "radio", "aria-checked": on ? "true" : "false", title: f.name },
        h("span", { class: "sample", dir: "rtl", lang: box.id === "dAr" ? "ar" : "ur", style: `font-family:"${f.name}"` }, sample),
        h("span", { class: "fname" }, f.name),
        f.quranSafe === false ? h("span", { class: "ftag" }, "hadith only") : f.note ? h("span", { class: "ftag soft" }, f.note) : f.nastaliq ? h("span", { class: "ftag soft" }, "Nastaliq") : null,
      );
      tile.addEventListener("click", () => onPick(f.name));
      return tile;
    }));
  }

  function setupDisplay() {
    const draw = () => {
      renderTiles($("dAr"), AR_FONTS, st.display.ar, SAMPLE_AR, (n) => { st.display.ar = n; save(); applyDisplay(); draw(); });
      renderTiles($("dUr"), UR_FONTS, st.display.ur, SAMPLE_UR, (n) => { st.display.ur = n; save(); applyDisplay(); draw(); });
    };
    draw();
    const box = $("displayBox");
    if (st.display.collapsed) box.open = false;
    box.addEventListener("toggle", () => { st.display.collapsed = !box.open; save(); });
    const step = (k) => { st.display.scale = Math.round(Math.min(1.6, Math.max(0.8, (st.display.scale || 1) + k)) * 10) / 10; save(); applyDisplay(); };
    $("dSmaller").onclick = () => step(-0.1);
    $("dBigger").onclick = () => step(0.1);
    applyDisplay();
  }
  // Decisions are kept per reviewer, so two reviewers sharing a browser never mix their work.
  let my = { decisions: {}, proposals: [], sent: {} };
  const loadMine = (name) => { try { return Object.assign({ decisions: {}, proposals: [], sent: {} }, JSON.parse(localStorage.getItem(STORE + ":" + name)) || {}); } catch { return { decisions: {}, proposals: [], sent: {} }; } };
  const save = () => {
    localStorage.setItem(STORE, JSON.stringify({ display: st.display, reviewer: st.reviewer }));
    if (session) localStorage.setItem(STORE + ":" + session.name, JSON.stringify(my));
  };

  // ---------- sign-in (secret code → Ed25519 signing key; must match tools/content-import/reviews_lib.mjs) ----------
  let reviewers = [];
  let session = null; // { name, key: CryptoKey }
  const PKCS8_PREFIX = [0x30, 0x2e, 0x02, 0x01, 0x00, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x04, 0x22, 0x04, 0x20];
  const normalizeCode = (c) => String(c).toUpperCase().replace(/[^A-Z0-9]/g, "");
  const hexToBytes = (hex) => new Uint8Array(hex.match(/../g).map((x) => parseInt(x, 16)));
  const bytesToHex = (b) => [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
  const b64 = (buf) => btoa(String.fromCharCode(...new Uint8Array(buf)));

  async function keyFromSeed(seed) {
    const pkcs8 = new Uint8Array([...PKCS8_PREFIX, ...new Uint8Array(seed)]);
    const key = await crypto.subtle.importKey("pkcs8", pkcs8, { name: "Ed25519" }, true, ["sign"]);
    const jwk = await crypto.subtle.exportKey("jwk", key);
    return { key, x: jwk.x };
  }

  async function deriveSeed(code, r) {
    const base = await crypto.subtle.importKey("raw", new TextEncoder().encode(normalizeCode(code)), "PBKDF2", false, ["deriveBits"]);
    return crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt: hexToBytes(r.salt), iterations: r.iterations || 200000 }, base, 256);
  }

  async function startSession(name, seed) {
    const r = reviewers.find((x) => x.name === name);
    if (!r) return false;
    const { key, x } = await keyFromSeed(seed);
    if (x !== r.publicKey) return false;
    session = { name, key };
    st.reviewer = name;
    my = loadMine(name);
    sessionStorage.setItem(STORE + ":session", JSON.stringify({ name, seed: bytesToHex(seed) }));
    save();
    document.body.classList.remove("locked");
    renderWho();
    if (content.items.length) renderAll();
    return true;
  }
  let content = { items: [], categories: [] };
  let review = { decisions: {}, history: [], proposals: [] };
  let page = 0;

  // ---------- tiny DOM helper (always textContent: content is never parsed as HTML) ----------
  function h(tag, attrs, ...kids) {
    const el = document.createElement(tag);
    for (const [k, v] of Object.entries(attrs || {})) {
      if (v == null || v === false) continue;
      if (k === "class") el.className = v;
      else if (k.startsWith("on")) el.addEventListener(k.slice(2), v);
      else if (k === "text") el.textContent = v;
      else el.setAttribute(k, v === true ? "" : v);
    }
    for (const c of kids.flat()) if (c != null && c !== false) el.append(c instanceof Node ? c : document.createTextNode(String(c)));
    return el;
  }
  const $ = (id) => document.getElementById(id);
  const toast = (msg) => { const t = h("div", { class: "toast", text: msg }); document.body.append(t); setTimeout(() => t.remove(), 2200); };
  const catName = (id) => (content.categories.find((c) => c.id === id) || {}).name || id;
  const shortHash = (x) => (x ? x.slice(0, 10) : "—");

  // ---------- data ----------
  async function init() {
    $("guideChecklist").append(...CHECKLIST.map((c) => h("li", null, c)));
    setupDisplay();
    renderWho();
    if (!(window.crypto && crypto.subtle)) return lockedMessage("This page needs a secure (https) connection.");
    try {
      reviewers = (await fetch("content/reviewers.json", { cache: "no-cache" }).then((x) => x.json())).reviewers || [];
    } catch { reviewers = []; }
    if (!reviewers.length) return lockedMessage("No reviewers are set up yet. The maintainer adds them with tools/content-import/add_reviewer.mjs.");
    try {
      const saved = JSON.parse(sessionStorage.getItem(STORE + ":session") || "null");
      if (saved) await startSession(saved.name, hexToBytes(saved.seed).buffer);
    } catch { /* fall through to sign-in */ }
    if (!session) showSignIn();
    try {
      const [c, r] = await Promise.all([
        fetch("content/noor_content.json", { cache: "no-cache" }).then((x) => x.json()),
        fetch("content/review_state.json", { cache: "no-cache" }).then((x) => (x.ok ? x.json() : {})).catch(() => ({})),
      ]);
      content = c;
      review = Object.assign(review, r);
    } catch (e) {
      $("list").append(h("div", { class: "empty" }, "Could not load content/noor_content.json. Run tools/content-import/build_content.mjs, then serve this folder (GitHub Pages or a local web server)."));
      return;
    }
    const cats = [...content.categories].sort((a, b) => a.name.localeCompare(b.name));
    for (const sel of [$("fCat"), $("pCatQ"), $("pCatH")]) {
      for (const c of cats) sel.append(h("option", { value: sel.id === "fCat" ? c.id : c.name }, c.name));
    }
    ["q", "fType", "fStatus", "fCat", "fLen"].forEach((id) => $(id).addEventListener("input", () => { page = 0; renderList(); }));
    renderAll();
  }

  function myDecision(id) { return my.decisions[id]; }
  function unsentCount() {
    const d = Object.entries(my.decisions).filter(([id, v]) => my.sent[id] !== v.decided_at).length;
    const p = my.proposals.filter((x) => !x.sent).length;
    return { d, p };
  }

  // ---------- rendering ----------
  function renderAll() { renderStats(); renderList(); renderProposals(); renderDock(); }

  function renderWho() {
    $("whoName").textContent = session ? session.name : "Not signed in";
    $("changeName").textContent = session ? "Sign out" : "Sign in";
  }

  function renderStats() {
    const items = content.items;
    const by = (s) => items.filter((i) => i.status === s).length;
    const mine = Object.keys(my.decisions).length;
    const verified = by("VERIFIED");
    const el = $("stats");
    el.replaceChildren(
      h("div", { class: "stat" }, h("b", null, items.length), h("span", null, "Records")),
      h("div", { class: "stat ok" }, h("b", null, verified), h("span", null, "Approved")),
      h("div", { class: "stat warn" }, h("b", null, by("PENDING_REVIEW")), h("span", null, "Pending")),
      h("div", { class: "stat bad" }, h("b", null, by("REJECTED")), h("span", null, "Rejected")),
      h("div", { class: "stat gold" }, h("b", null, mine), h("span", null, "My decisions")),
      h("div", { class: "progress", title: `${verified} of ${items.length} approved` }, h("i", { style: `width:${items.length ? (verified * 100) / items.length : 0}%` })),
    );
  }

  function filtered() {
    const q = $("q").value.trim().toLowerCase();
    const type = $("fType").value, status = $("fStatus").value, cat = $("fCat").value, len = $("fLen").value;
    return content.items.filter((i) => {
      if (type && i.type !== type) return false;
      if (cat && i.category !== cat) return false;
      const n = (i.en || "").length;
      if (len === "short" && n > 280) return false;
      if (len === "long" && n <= 280) return false;
      const mine = myDecision(i.id);
      const pub = review.decisions?.[i.id];
      if (status === "todo") {
        if (mine) return false;
        if (i.status !== "PENDING_REVIEW") return false;
        if (pub && pub.reviewer === st.reviewer && pub.hash === i.hash) return false;
      } else if (status === "mine") {
        if (!mine || my.sent[i.id] === mine.decided_at) return false;
      } else if (status === "changes") {
        if (!(pub && pub.decision === "changes") && !(mine && mine.decision === "changes")) return false;
      } else if (status && i.status !== status) return false;
      if (q) {
        const hay = [i.id, i.ref, i.en, i.ur, i.ar, i.surahEn, i.titleEn, i.attributionEn, catName(i.category)].join(" ").toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }

  function renderList() {
    const list = filtered();
    const pages = Math.max(1, Math.ceil(list.length / PAGE));
    page = Math.min(page, pages - 1);
    const slice = list.slice(page * PAGE, page * PAGE + PAGE);
    $("list").replaceChildren(...(slice.length ? slice.map(card) : [h("div", { class: "empty" }, $("fStatus").value === "todo" ? "Nothing left to review with these filters. Jazakallahu khayran!" : "No records match.")]));
    // pager
    const pg = $("pager");
    pg.replaceChildren();
    if (pages > 1) {
      const btn = (p, label) => h("button", { class: "btn" + (p === page ? " on" : ""), onclick: () => { page = p; renderList(); window.scrollTo({ top: 0, behavior: "smooth" }); } }, label ?? p + 1);
      if (page > 0) pg.append(btn(page - 1, "‹"));
      const from = Math.max(0, page - 3), to = Math.min(pages, from + 7);
      for (let p = from; p < to; p++) pg.append(btn(p));
      if (page < pages - 1) pg.append(btn(page + 1, "›"));
      pg.append(h("span", { class: "muted", style: "align-self:center;margin-left:8px" }, `${list.length} records`));
    }
  }

  function sourceLinks(i) {
    if (i.type === "QURAN") {
      return [
        h("a", { href: `https://tanzil.net/#${i.surah}:${i.ayah}`, target: "_blank", rel: "noopener" }, "Tanzil (Arabic source)"), " · ",
        h("a", { href: `https://quran.com/${i.surah}/${i.ayah}`, target: "_blank", rel: "noopener" }, "Quran.com"),
      ];
    }
    return [h("a", { href: i.sourceUrl, target: "_blank", rel: "noopener" }, `HadeethEnc #${i.externalId}`)];
  }

  function card(i) {
    const mine = myDecision(i.id);
    const pub = review.decisions?.[i.id];
    const hist = (review.history || []).filter((x) => x.id === i.id);
    const n = (i.en || "").length;
    const ref = i.type === "QURAN" ? `${i.surahEn} ${i.ref}` : (i.titleEn || i.ref);

    const head = h("div", { class: "head" },
      h("span", { class: "badge " + i.type }, i.type === "QURAN" ? "Qur'an" : "Hadith"),
      h("span", { class: "ref" }, ref),
      i.type === "QURAN" ? h("span", { class: "refAr" }, i.surahAr) : null,
      h("span", { class: "spacer" }),
      h("span", { class: "badge" }, catName(i.category)),
      h("span", { class: "badge " + i.status }, i.status === "PENDING_REVIEW" ? "Pending" : i.status === "VERIFIED" ? "Approved" : i.status.toLowerCase()),
      mine ? h("span", { class: "badge mine" }, "You: " + mine.decision) : null,
    );

    const ar = i.type === "QURAN" && i.basmalaPrefix ? i.ar.slice(i.basmalaPrefix).trim() : i.ar.replace(/^﻿/, "");
    const texts = h("div", { class: "texts" },
      i.type === "QURAN" && i.basmalaPrefix ? h("div", { class: "meta", style: "text-align:right" }, "(Basmala shown as a header in the app)") : null,
      h("p", { class: "ar" + (i.type === "HADITH" ? " hadith" : ""), lang: "ar", dir: "rtl" }, ar),
      h("div", { class: "lbl" }, i.type === "QURAN" ? "English · Ahmed Raza Khan" : "English · HadeethEnc"),
      h("p", { class: "en" }, i.en),
      h("div", { class: "lbl" }, i.type === "QURAN" ? "Urdu · Kanzul Iman" : "Urdu · HadeethEnc"),
      h("p", { class: "ur", lang: "ur", dir: "rtl" }, i.ur),
      i.type === "HADITH" && (i.explanationEn || i.explanationUr) ? h("details", null, h("summary", null, "Explanation (HadeethEnc)"), h("p", { class: "en" }, i.explanationEn || ""), h("p", { class: "ur", dir: "rtl" }, i.explanationUr || "")) : null,
    );

    const checks = CHECKLIST.map((c, k) => {
      const box = h("input", { type: "checkbox", checked: mine?.checklist?.includes(k) || false });
      box.dataset.k = k;
      return h("label", null, box, c);
    });
    const note = h("textarea", { placeholder: "Note (required for 'Needs changes' and 'Reject')", "aria-label": "Note" });
    note.value = mine?.note || "";
    const checkWrap = h("div", { class: "checks" }, checks);
    const approve = h("button", { class: "btn ok" + (mine?.decision === "approve" ? " on" : "") }, "✓ Approve");
    const changes = h("button", { class: "btn warn" + (mine?.decision === "changes" ? " on" : "") }, "✎ Needs changes");
    const reject = h("button", { class: "btn bad" + (mine?.decision === "reject" ? " on" : "") }, "✕ Reject");
    const undo = mine ? h("button", { class: "btn", onclick: () => { delete my.decisions[i.id]; save(); renderAll(); } }, "Undo") : null;
    const ticked = () => [...checkWrap.querySelectorAll("input")].filter((b) => b.checked).map((b) => Number(b.dataset.k));
    const syncApprove = () => { approve.disabled = ticked().length !== CHECKLIST.length; approve.title = approve.disabled ? "Tick every checklist item to approve" : ""; };
    checkWrap.addEventListener("change", syncApprove);
    syncApprove();
    const decide = (decision) => {
      if (!session) return showSignIn();
      if (decision !== "approve" && !note.value.trim()) { note.focus(); return toast("Please add a short note"); }
      my.decisions[i.id] = { decision, hash: i.hash, note: note.value.trim(), checklist: ticked(), decided_at: new Date().toISOString() };
      save();
      toast(decision === "approve" ? "Approved" : decision === "reject" ? "Rejected" : "Changes requested");
      renderAll();
    };
    approve.onclick = () => decide("approve");
    changes.onclick = () => decide("changes");
    reject.onclick = () => decide("reject");

    const side = h("div", { class: "side" },
      h("div", { class: "meta" },
        h("div", null, h("b", null, "ID: "), i.id, "  ·  ", h("span", { class: "len " + (n <= 280 ? "short" : "long") }, `${n} chars ${n <= 280 ? "(fits lock screen)" : "(long)"}`)),
        h("div", null, h("b", null, "Source: "), ...sourceLinks(i)),
        i.type === "HADITH" ? h("div", null, h("b", null, "Grade: "), i.gradeEn || "—", i.gradeUr ? ` · ${i.gradeUr}` : "") : null,
        i.type === "HADITH" ? h("div", null, h("b", null, "Attribution: "), i.attributionEn || "—") : null,
        i.proposedBy ? h("div", null, h("b", null, "Proposed by: "), i.proposedBy) : null,
        h("div", { title: i.hash }, h("b", null, "Text hash: "), shortHash(i.hash)),
        i.reviewedBy ? h("div", null, h("b", null, "Published decision: "), `${i.status.toLowerCase()} by ${i.reviewedBy} (${i.reviewedAt})`) : null,
      ),
      pub && pub.note ? h("div", { class: "hist" }, `${pub.reviewer}: “${pub.note}”`) : null,
      hist.length > 1 ? h("details", null, h("summary", null, `History (${hist.length})`), ...hist.map((x) => h("div", { class: "hist" }, `${x.at.slice(0, 10)} · ${x.reviewer} · ${x.decision}${x.note ? ` — ${x.note}` : ""}`))) : null,
      checkWrap,
      note,
      h("div", { class: "actions" }, approve, changes, reject, undo),
    );
    return h("article", { class: "card item" }, head, h("div", { class: "body" }, texts, side));
  }

  // ---------- proposals ----------
  async function previewQuran() {
    const s = Number($("pSurah").value), a = Number($("pAyah").value);
    const box = $("pQuranPreview");
    box.replaceChildren(h("p", { class: "muted" }, "Loading…"));
    const existing = content.items.find((i) => i.type === "QURAN" && i.surah === s && i.ayah === a);
    try {
      const r = await fetch(`https://api.alquran.cloud/v1/ayah/${s}:${a}/editions/quran-uthmani,en.ahmedraza,ur.kanzuliman`).then((x) => x.json());
      if (r.code !== 200) throw new Error(r.data || "not found");
      const [ar, en, ur] = r.data;
      box.replaceChildren(
        existing ? h("p", { class: "badge VERIFIED" }, `Already in NOOR as ${existing.id}`) : null,
        h("div", { class: "lbl" }, `${ar.surah.englishName} ${s}:${a} · ${ar.surah.name}`),
        h("p", { class: "ar", dir: "rtl" }, ar.text),
        h("p", { class: "en" }, en.text),
        h("p", { class: "ur", dir: "rtl" }, ur.text),
        h("p", { class: "len " + (en.text.length <= 280 ? "short" : "long") }, `${en.text.length} chars`),
      );
    } catch (e) {
      box.replaceChildren(h("p", { class: "muted" }, `Preview unavailable (${e.message}). You can still propose it — the build uses the local verbatim editions.`));
    }
  }

  async function previewHadith() {
    const id = $("pHid").value.trim();
    const box = $("pHadithPreview");
    if (!/^\d+$/.test(id)) return toast("Enter the HadeethEnc number");
    box.replaceChildren(h("p", { class: "muted" }, "Loading…"));
    try {
      const r = await fetch(`https://hadeethenc.com/api/v1/hadeeths/one/?language=en&id=${id}`).then((x) => x.json());
      box.replaceChildren(h("div", { class: "lbl" }, r.title || ""), h("p", { class: "ar hadith", dir: "rtl" }, r.hadeeth_ar || ""), h("p", { class: "en" }, r.hadeeth || ""), h("p", { class: "meta" }, `Grade: ${r.grade || "— (no grade: cannot be imported)"} · ${r.attribution || ""}`));
    } catch {
      box.replaceChildren(h("p", { class: "muted" }, "Preview blocked by the browser. ", h("a", { href: `https://hadeethenc.com/en/browse/hadith/${id}`, target: "_blank", rel: "noopener" }, `Open #${id} on HadeethEnc`), " to check it."));
    }
  }

  function addProposal(p) {
    if (!session) return showSignIn();
    const dup = my.proposals.find((x) => x.kind === p.kind && (p.kind === "quran" ? x.surah === p.surah && x.ayah === p.ayah : x.hadeethenc_id === p.hadeethenc_id));
    if (dup) return toast("Already in your proposals");
    my.proposals.push({ ...p, proposed_at: new Date().toISOString() });
    save();
    toast("Added to your proposals");
    renderProposals(); renderDock();
  }

  function renderProposals() {
    $("propCount").textContent = my.proposals.length ? `(${my.proposals.length})` : "";
    $("propList").replaceChildren(...(my.proposals.length ? my.proposals.map((p, k) => h("div", { class: "prop" },
      h("span", { class: "badge " + (p.kind === "quran" ? "QURAN" : "HADITH") }, p.kind === "quran" ? "Ayah" : "Hadith"),
      h("span", null, p.kind === "quran" ? `${p.surah}:${p.ayah}` : `HadeethEnc #${p.hadeethenc_id}`),
      h("span", { class: "muted" }, p.category || ""),
      p.sent ? h("span", { class: "badge VERIFIED" }, "downloaded") : null,
      h("span", { class: "spacer" }),
      h("button", { class: "btn", onclick: () => { my.proposals.splice(k, 1); save(); renderProposals(); renderDock(); } }, "Remove"),
    )) : [h("p", { class: "muted" }, "None yet.")]));
    const others = review.proposals || [];
    $("propOthers").replaceChildren(...(others.length ? others.map((p) => h("div", null, `${p.kind === "quran" ? `Ayah ${p.surah}:${p.ayah}` : `Hadith #${p.hadeethenc_id}`} · ${p.reviewer} · ${p.at.slice(0, 10)}`)) : ["None."]));
  }

  // ---------- export ----------
  function renderDock() {
    const { d, p } = unsentCount();
    const dock = $("dock");
    dock.hidden = d + p === 0;
    $("dockText").textContent = `${d} decision${d === 1 ? "" : "s"}${p ? ` and ${p} proposal${p === 1 ? "" : "s"}` : ""} not yet sent`;
    const up = $("uploadLink");
    if (CFG.repo) { up.hidden = false; up.href = `https://github.com/${CFG.repo}/upload/${CFG.branch || "main"}/${CFG.reviewsPath || "reviews"}`; }
  }

  async function download() {
    if (!session) return showSignIn();
    const now = new Date();
    const payload = JSON.stringify({
      format: "noor-review/1",
      reviewer: session.name,
      exported_at: now.toISOString(),
      decisions: Object.entries(my.decisions).map(([id, v]) => ({ id, ...v })),
      proposals: my.proposals.map(({ sent, ...p }) => p),
    });
    const signature = b64(await crypto.subtle.sign({ name: "Ed25519" }, session.key, new TextEncoder().encode(payload)));
    const file = {
      _comment: "Signed NOOR review file. Do not edit: any change invalidates the signature and the file is ignored.",
      reviewer: session.name,
      exported_at: now.toISOString(),
      decisions: my.decisions ? Object.keys(my.decisions).length : 0,
      proposals: my.proposals.length,
      signed_payload: payload,
      signature,
    };
    const slug = session.name.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "") || "reviewer";
    const name = `noor-review_${slug}_${now.toISOString().slice(0, 16).replace(/[:T]/g, "-")}.json`;
    const url = URL.createObjectURL(new Blob([JSON.stringify(file, null, 2)], { type: "application/json" }));
    const a = h("a", { href: url, download: name });
    document.body.append(a); a.click(); a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 2000);
    for (const [id, v] of Object.entries(my.decisions)) my.sent[id] = v.decided_at;
    my.proposals.forEach((p) => (p.sent = true));
    save();
    toast("Saved " + name);
    renderAll();
  }

  // ---------- sign-in dialog ----------
  function lockedMessage(msg) {
    document.body.classList.add("locked");
    $("lockMsg").textContent = msg;
    $("lockMsg").hidden = false;
  }

  function showSignIn() {
    document.body.classList.add("locked");
    const sel = $("signName");
    sel.replaceChildren(h("option", { value: "" }, "Select your name…"), ...reviewers.map((r) => h("option", { value: r.name, selected: r.name === st.reviewer }, r.name)));
    $("signCode").value = "";
    $("signErr").textContent = "";
    if (!$("signDlg").open) $("signDlg").showModal();
  }

  $("signDlg").addEventListener("cancel", (e) => e.preventDefault()); // cannot be dismissed
  $("signForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const name = $("signName").value, code = $("signCode").value;
    const err = $("signErr");
    if (!name || normalizeCode(code).length < 8) { err.textContent = "Choose your name and enter your secret code."; return; }
    const btn = $("signBtn");
    btn.disabled = true; btn.textContent = "Checking…"; err.textContent = "";
    try {
      const r = reviewers.find((x) => x.name === name);
      const ok = await startSession(name, await deriveSeed(code, r));
      if (ok) { $("signDlg").close(); toast("Assalamu alaikum, " + name); }
      else err.textContent = "That code is not correct for this name.";
    } catch (ex) {
      err.textContent = "Your browser does not support the required signing (Ed25519). Please use an up-to-date Chrome, Edge, Firefox or Safari.";
    } finally {
      btn.disabled = false; btn.textContent = "Sign in";
    }
  });
  $("changeName").onclick = () => {
    if (session) {
      const { d, p } = unsentCount();
      if (d + p && !confirm("You have decisions that are not downloaded yet. They stay saved in this browser. Sign out?")) return;
      session = null;
      sessionStorage.removeItem(STORE + ":session");
      my = { decisions: {}, proposals: [], sent: {} };
      renderWho();
    }
    showSignIn();
  };

  // ---------- wiring ----------
  document.querySelectorAll(".tab").forEach((t) => t.addEventListener("click", () => {
    document.querySelectorAll(".tab").forEach((x) => x.classList.toggle("active", x === t));
    ["review", "propose", "guide"].forEach((k) => ($("tab-" + k).hidden = k !== t.dataset.tab));
  }));
  $("download").onclick = download;
  $("pPreview").onclick = previewQuran;
  $("pPreviewH").onclick = previewHadith;
  $("pAddQ").onclick = () => {
    const s = Number($("pSurah").value), a = Number($("pAyah").value);
    if (!(s >= 1 && s <= 114 && a >= 1)) return toast("Check surah and ayah numbers");
    addProposal({ kind: "quran", surah: s, ayah: a, category: $("pCatQ").value, note: $("pNoteQ").value.trim() });
  };
  $("pAddH").onclick = () => {
    const id = $("pHid").value.trim();
    if (!/^\d+$/.test(id)) return toast("Enter the HadeethEnc number");
    addProposal({ kind: "hadith", hadeethenc_id: id, category: $("pCatH").value, note: $("pNoteH").value.trim() });
  };
  window.addEventListener("beforeunload", (e) => { const { d, p } = unsentCount(); if (d + p) { e.preventDefault(); e.returnValue = ""; } });

  init();
})();
