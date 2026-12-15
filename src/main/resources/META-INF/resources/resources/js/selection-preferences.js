/** Sélection — préférences de colonnes et de statuts. */
/**
 * OpenTheso — sélection, barre d'actions, déplacement.
 */
"use strict";

function persistTableCols() {
  if (document.body.getAttribute("data-logged-in") !== "1") return;
  const selected = TABLE_COL_ALL.filter((s) => state.tblCols.has(s));
  const payload = { selected: selected };
  try {
    document.body.setAttribute("data-table-cols", JSON.stringify(payload));
  } catch (ex) {}
  const ctx = document.body.getAttribute("data-ctx") || "";
  clearTimeout(persistTableCols._t);
  persistTableCols._t = setTimeout(() => {
    fetch(ctx + "/api/account/table-cols", {
      method: "PUT",
      credentials: "same-origin",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify(payload)
    }).catch(() => {});
  }, 180);
}

function resetTableColPref() {
  if (document.body.getAttribute("data-logged-in") !== "1") return;
  state.tblCols = new Set(TABLE_COL_DEFAULT);
  applyTableCols();
  persistTableCols();
  const root = $("#accTableCols");
  const msg = root && root.getAttribute("data-msg-reset-done");
  if (msg && typeof toast === "function") toast(msg);
}

function persistTreeStatus() {
  if (document.body.getAttribute("data-logged-in") !== "1") return;
  const selected = TREE_STATUS_ALL.filter((s) => state.statusSet.has(s));
  const payload = { selected: selected };
  try {
    document.body.setAttribute("data-tree-status", JSON.stringify(payload));
  } catch (ex) {}
  const ctx = document.body.getAttribute("data-ctx") || "";
  clearTimeout(persistTreeStatus._t);
  persistTreeStatus._t = setTimeout(() => {
    fetch(ctx + "/api/account/tree-status", {
      method: "PUT",
      credentials: "same-origin",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify(payload)
    }).catch(() => {});
  }, 180);
}

function flushUserPreferences() {
  if (document.body.getAttribute("data-logged-in") !== "1") {
    return Promise.reject(new Error("auth"));
  }
  clearTimeout(persistTableCols._t);
  clearTimeout(persistTreeStatus._t);
  if (typeof persistCardLayout === "function") clearTimeout(persistCardLayout._t);
  const ctx = document.body.getAttribute("data-ctx") || "";
  const headers = { "Content-Type": "application/json", Accept: "application/json" };
  const calls = [
    ["data-tree-status", "/api/account/tree-status"],
    ["data-table-cols", "/api/account/table-cols"],
    ["data-card-layout", "/api/account/concept-blocks"]
  ];
  return Promise.all(calls.map(([attr, path]) => {
    const body = document.body.getAttribute(attr);
    if (!body) return Promise.resolve();
    return fetch(ctx + path, {
      method: "PUT",
      credentials: "same-origin",
      headers: headers,
      body: body
    }).then((res) => {
      if (!res.ok) throw new Error(String(res.status));
    });
  }));
}

function showPrefSaveToast(ok) {
  const root = $("#prefSaveToast");
  if (!ok) {
    const fail = (root && root.getAttribute("data-msg-error")) || "L'enregistrement a échoué. Réessayez.";
    if (typeof toast === "function") toast(fail);
    return;
  }
  if (!root) return;
  const txt = $("#prefSaveToastTxt");
  const message = root.getAttribute("data-msg-ok");
  if (txt && message) txt.textContent = message;
  root.hidden = false;
  clearTimeout(root._t);
  root._t = setTimeout(() => { root.hidden = true; }, 2200);
}

function resetTreeStatusPref() {
  if (document.body.getAttribute("data-logged-in") !== "1") return;
  state.statusSet = new Set(TREE_STATUS_DEFAULT);
  syncStatusUi();
  persistTreeStatus();
  const root = $("#accTreeStatus");
  const msg = root && root.getAttribute("data-msg-reset-done");
  if (msg && typeof toast === "function") toast(msg);
}

function syncStatusUi() {
  Object.keys(GROUPS).forEach(key => {
    const list = GROUPS[key];
    const nOn = list.filter(s => state.statusSet.has(s)).length;
    const gs = nOn === 0 ? "off" : (nOn === list.length ? "on" : "mixed");
    $$(`.stk-group[data-group="${key}"]`).forEach((group) => {
      const head = group.querySelector(".stk-ghead");
      const input = group.querySelector(".stk-ghead input");
      const box = group.querySelector(".stk-ghead .stk-box");
      if (head) head.classList.toggle("on", gs !== "off");
      group.classList.toggle("on", gs !== "off");
      if (input) {
        input.checked = gs === "on";
        input.indeterminate = gs === "mixed";
      }
      if (box) {
        box.classList.toggle("mixed", gs === "mixed");
        box.textContent = gs === "on" ? "✓" : gs === "mixed" ? "–" : "";
      }
      list.forEach(s => {
        const lab = group.querySelector(`.stk-item[data-status="${s}"]`);
        if (!lab) return;
        const on = state.statusSet.has(s);
        const item = lab.querySelector("input");
        if (item) item.checked = on;
        lab.classList.toggle("on", on);
        const ib = lab.querySelector(".stk-box");
        if (ib) ib.textContent = on ? "✓" : "";
      });
    });
  });
  $$("#voStatusOpts .tf-list > .stk-item[data-status]").forEach((lab) => {
    const on = state.statusSet.has(lab.getAttribute("data-status"));
    lab.classList.toggle("on", on);
    const ib = lab.querySelector(".stk-box");
    if (ib) ib.textContent = on ? "✓" : "";
  });
  syncCandFilterUi();
  applyStatusFilter();
}

function syncCandFilterUi() {
  /* Vue Tableau : la période, commune à tous les statuts, remplace « Proposés entre ». */
  const inTable = state.view === "tableau";
  const dates = $("#cfDates");
  if (dates) dates.hidden = inTable;
  const active = !!(state.candBy || (!inTable && (state.candFrom || state.candTo)));
  const clear = $("#cfClear");
  if (clear) clear.hidden = !active;
  paintTreeFilters();
}

/* ── Barre de filtres de l'arborescence (comptes connectés) ── */
var TREE_STATUS_PRESETS = {
  concepts: ["valide", "insere", "deprecie"],
  candidats: ["candidat", "rejete"],
  all: TREE_STATUS_ALL
};

function treeStatusCount(s) {
  const el = document.querySelector('#voStatusOpts .stk-item[data-status="' + s + '"] .stk-n');
  const n = el ? parseInt(el.textContent.replace(/\D/g, ""), 10) : 0;
  return Number.isFinite(n) ? n : 0;
}

function sameStatusSet(list) {
  return list.length === state.statusSet.size && list.every(s => state.statusSet.has(s));
}

function formatCandDate(iso) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso || "");
  return m ? m[3] + "/" + m[2] + "/" + m[1] : (iso || "…");
}

function candDatesLabel() {
  if (!state.candFrom && !state.candTo) return "";
  return formatCandDate(state.candFrom) + " – " + formatCandDate(state.candTo);
}

/** Raccourci (Concepts, Candidats, Tout) qui correspond aux statuts cochés, sinon null. */
function currentTreePreset() {
  const keys = Object.keys(TREE_STATUS_PRESETS);
  for (let i = 0; i < keys.length; i++) {
    if (sameStatusSet(TREE_STATUS_PRESETS[keys[i]])) return keys[i];
  }
  return null;
}

function paintTreeFilters() {
  const box = $("#voStatusOpts");
  if (!box) return;
  const preset = currentTreePreset();
  let presetLabel = "";
  $$("#voStatusOpts .tf-pre-b").forEach(b => {
    const on = b.getAttribute("data-preset") === preset;
    b.classList.toggle("is-on", on);
    if (on) presetLabel = b.textContent.trim();
  });
  const candOn = state.statusSet.has("candidat");
  const candFiltered = candOn && !!(state.candBy || state.candFrom || state.candTo);
  // Le bouton dit seulement quel réglage est actif : Concepts, Candidats, Tout ou Personnalisé.
  const cur = $("#tfCur");
  if (cur) cur.textContent = presetLabel || cur.getAttribute("data-msg-custom") || "";
  const btn = $("#tfStatusBtn");
  if (btn) {
    btn.classList.toggle("is-active", candFiltered);
    // Bouton en icône : une pastille signale un filtre autre que celui par défaut, l'info-bulle le nomme.
    btn.classList.toggle("is-custom", candFiltered || !sameStatusSet(TREE_STATUS_DEFAULT));
    const base = btn.getAttribute("data-title") || "";
    const label = cur ? cur.textContent : "";
    btn.title = label ? base + " : " + label : base;
    btn.setAttribute("aria-label", btn.title);
  }
  const cand = $("#tfCand");
  if (cand) cand.hidden = !candOn;
  const sum = $("#tfCandSum");
  if (sum) {
    const by = candByDisplayLabel(state.candBy);
    const dates = candDatesLabel() || box.getAttribute("data-msg-all-dates") || "";
    sum.textContent = by + " · " + dates;
  }
  const today = new Date();
  $$("#voStatusOpts .tf-day").forEach(b => {
    const n = parseInt(b.getAttribute("data-days"), 10);
    b.classList.toggle("is-on", !state.candTo && state.candFrom === isoDaysAgo(n, today));
  });
  const count = $("#tfCount");
  if (count) {
    const shown = TREE_STATUS_ALL.filter(s => state.statusSet.has(s)).reduce((n, s) => n + treeStatusCount(s), 0);
    const total = TREE_STATUS_ALL.reduce((n, s) => n + treeStatusCount(s), 0);
    count.textContent = candFiltered ? "" : (box.getAttribute("data-msg-shown") || "{0} / {1}")
      .replace("{0}", shown.toLocaleString()).replace("{1}", total.toLocaleString());
  }
  const reset = box.querySelector(".tf-reset");
  if (reset) reset.hidden = !candFiltered && sameStatusSet(TREE_STATUS_DEFAULT);
}

function isoDaysAgo(n, from) {
  const d = new Date(from || new Date());
  d.setDate(d.getDate() - n);
  const p = (v) => String(v).padStart(2, "0");
  return d.getFullYear() + "-" + p(d.getMonth() + 1) + "-" + p(d.getDate());
}

function setCandDates(from, to) {
  state.candFrom = from || "";
  state.candTo = to || "";
  const f = $("#cfFrom"), t = $("#cfTo");
  if (f) f.value = state.candFrom;
  if (t) t.value = state.candTo;
  syncCandFilterUi();
  applyStatusFilter();
}

function setTreeStatuses(list) {
  state.statusSet = new Set(list);
  syncStatusUi();
  persistTreeStatus();
}

function resetTreeFilters() {
  setCandBySelection("");
  if (typeof resetCandBySearch === "function") resetCandBySearch();
  state.candFrom = "";
  state.candTo = "";
  const f = $("#cfFrom"), t = $("#cfTo");
  if (f) f.value = "";
  if (t) t.value = "";
  setTreeStatuses(TREE_STATUS_DEFAULT);
}

function setTreeFilterPop(open) {
  const pop = $("#tfPop"), btn = $("#tfStatusBtn");
  if (!pop || !btn) return;
  pop.hidden = !open;
  btn.classList.toggle("is-open", open);
  btn.setAttribute("aria-expanded", open ? "true" : "false");
  if (open) paintTreeFilters();
}

function toggleTreeCandBody(open) {
  const body = $("#tfCandBody"), sum = document.querySelector('[data-act="tf-cand-toggle"]');
  if (!body || !sum) return;
  const next = open == null ? body.hidden : open;
  body.hidden = !next;
  sum.setAttribute("aria-expanded", next ? "true" : "false");
}

function currentUsername() {
  return document.body.getAttribute("data-username") || "";
}

function cfMsg(attr, fallback) {
  const combo = $("#cfCombo");
  return (combo && combo.getAttribute(attr)) || fallback;
}

function candByDisplayLabel(by) {
  if (!by) return cfMsg("data-everyone", "Tout le monde");
  if (by === currentUsername()) {
    return cfMsg("data-me", "Moi ({0})").replace("{0}", by);
  }
  return by;
}

function setCandBySelection(by) {
  state.candBy = by || "";
  const lab = $("#cfByLabel");
  if (lab) lab.textContent = candByDisplayLabel(state.candBy);
  $$("#cfByList .cf-opt").forEach((o) => {
    o.classList.toggle("on", (o.getAttribute("data-by") || "") === state.candBy);
  });
  syncCandFilterUi();
}

function candByOptHtml(by, label, hint, on) {
  return '<button type="button" class="cf-opt' + (on ? " on" : "") + '" data-act="cf-by" data-by="'
    + escapeHtml(by) + '" data-label="' + escapeHtml(label) + '">'
    + escapeHtml(label)
    + (hint ? "<small>" + escapeHtml(hint) + "</small>" : "")
    + "</button>";
}

function renderCandByOptions(users, opts) {
  const list = $("#cfByList");
  if (!list) return;
  const pending = !!(opts && opts.pending);
  const everyone = cfMsg("data-everyone", "Tout le monde");
  const everyoneHint = cfMsg("data-everyone-hint", "tous les candidats");
  const meTpl = cfMsg("data-me", "Moi ({0})");
  const meHint = cfMsg("data-me-hint", "mes candidats");
  const empty = cfMsg("data-empty", "Aucun utilisateur");
  const me = currentUsername();
  const selected = state.candBy || "";
  let html = candByOptHtml("", everyone, everyoneHint, selected === "");
  if (me) {
    html += candByOptHtml(me, meTpl.replace("{0}", me), me + " · " + meHint, selected === me);
  }
  const rows = (users || []).filter((u) => u && u.username && u.username !== me);
  if (selected && selected !== me && !rows.some((u) => u.username === selected)) {
    rows.unshift({ username: selected });
  }
  if (!pending && !rows.length) {
    html += '<div class="cf-empty">' + escapeHtml(empty) + "</div>";
  } else {
    rows.forEach((u) => {
      html += candByOptHtml(u.username, u.username, "", selected === u.username);
    });
  }
  list.innerHTML = html;
}

function loadCandByUsers(q) {
  const list = $("#cfByList");
  if (!list) return Promise.resolve();
  const ctx = document.body.getAttribute("data-ctx") || "";
  const query = q ? String(q).trim() : "";
  const url = ctx + "/api/users" + (query ? "?q=" + encodeURIComponent(query) : "");
  return fetch(url, { credentials: "same-origin", headers: { Accept: "application/json" } })
    .then((r) => (r.ok ? r.json() : []))
    .then((users) => {
      renderCandByOptions(Array.isArray(users) ? users : []);
    })
    .catch(() => {
      renderCandByOptions([]);
    });
}

function resetCandBySearch() {
  const input = $("#cfByQuery");
  if (input) input.value = "";
  loadCandByUsers("");
}

