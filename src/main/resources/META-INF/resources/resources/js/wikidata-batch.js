/**
 * OpenTheso — enrichissement Wikidata de la sélection (panneau « sélection » de l'arbre).
 *
 * Règle : priorité aux données locales. Les champs vides sont proposés cochés ;
 * une valeur locale différente est proposée « à garder ». Remplacer exige un choix explicite
 * et une confirmation. Rien n'est écrit avant « Appliquer ».
 */
"use strict";

const WDB = {
  jobId: "",
  rev: 0,
  status: null,
  entries: new Map(),
  decisions: new Map(),
  picks: new Map(),
  open: new Set(),
  filter: "all",
  timer: null,
  options: null,
  view: "setup",
  busy: false
};
const WDB_KINDS = ["alignment", "label", "alias", "definition", "image", "gps"];
const WDB_PREFS_KEY = "ot-wikidata-batch";

function wdbEsc(v) {
  return typeof escapeHtml === "function" ? escapeHtml(v == null ? "" : String(v))
    : String(v == null ? "" : v).replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c]));
}

function wdbUrl(path, params) {
  const ctx = document.body.getAttribute("data-ctx") || "";
  const q = Object.keys(params || {})
    .filter(k => params[k] != null && params[k] !== "")
    .map(k => encodeURIComponent(k) + "=" + encodeURIComponent(params[k]));
  return ctx + "/api/wikidata-enrich" + (path || "") + (q.length ? "?" + q.join("&") : "");
}

function wdbFetch(path, opts) {
  const o = opts || {};
  return fetch(wdbUrl(path, o.params), {
    method: o.method || "GET",
    credentials: "same-origin",
    headers: o.body ? { Accept: "application/json", "Content-Type": "application/json" } : { Accept: "application/json" },
    body: o.body ? JSON.stringify(o.body) : undefined
  }).then(res => {
    if (res.ok) return res.json();
    return res.json().catch(() => ({})).then(data => {
      const msg = data.message || data.error || data.detail || "";
      throw new Error(res.status === 403 ? otT("js.wd.forbidden") : (msg || otT("js.wd.failed")));
    });
  });
}

function wdbRoot() {
  return document.getElementById("bulkWd");
}

/* ---------- Ouverture ---------- */

function openWikidataBatch() {
  const root = wdbRoot();
  if (!root) return;
  WDB.filter = "all";
  root.innerHTML = wdbShell();
  wdbSetView("setup");
  const theso = typeof thesaurusId === "function" ? thesaurusId() : "";
  wdbFetch("", { params: { since: 0 } }).then(st => {
    if (wdbShouldResume(st, theso)) {
      wdbResetLocal(st.jobId);
      wdbIngest(st);
      if (st.phase === "apply") {
        wdbSetView("done");
        wdbPaintDone();
      } else {
        wdbSetView("run");
        wdbRenderAll();
      }
      if (st.status === "running") wdbPoll();
      return;
    }
    // Tâche terminée ou autre lot : on l'abandonne pour repartir des paramètres.
    const stale = st && st.jobId;
    wdbResetLocal("");
    (stale ? wdbFetch("/reset", { method: "POST" }).catch(() => {}) : Promise.resolve())
      .then(() => wdbLoadOptions(theso));
  }).catch(() => wdbLoadOptions(theso));
}

/**
 * Reprise de la tâche de la session : toujours si elle tourne (on ne la perd pas) ;
 * sinon seulement une analyse non appliquée portant sur la même sélection.
 */
function wdbShouldResume(st, theso) {
  if (!st || !st.jobId || st.thesaurusId !== theso) return false;
  if (st.status === "running") return true;
  if (st.phase === "apply") return false;
  const ids = (st.entries || []).map(e => e.id);
  const selected = wdbSelectedIds();
  if (!ids.length || ids.length !== selected.length) return false;
  const set = new Set(ids);
  return selected.every(id => set.has(id));
}

function closeWikidataBatch() {
  wdbStopPoll();
  hideConfirm("#wdbConfirm");
}

function wdbLoadOptions(theso) {
  wdbPaintSetup();
  wdbFetch("/options", { params: { thesaurusId: theso } }).then(opts => {
    WDB.options = opts;
    if (!opts.canWrite) {
      wdbSetupError(otT("js.wd.forbidden"));
      const start = document.getElementById("wdbStart");
      if (start) start.disabled = true;
    }
    wdbPaintLangs();
  }).catch(err => wdbSetupError(err.message));
}

function wdbShell() {
  const back = otT("js.wd.back");
  return ""
    + "<div class=\"bap-form-head\">"
    + "<button type=\"button\" class=\"bap-back\" data-wdb=\"back\" title=\"" + wdbEsc(back) + "\" aria-label=\"" + wdbEsc(back) + "\">"
    + "<svg viewBox=\"0 0 24 24\" aria-hidden=\"true\"><path d=\"M19 12H5\"/><path d=\"m12 19-7-7 7-7\"/></svg></button>"
    + "<span class=\"bap-form-ico\" aria-hidden=\"true\">" + wdbIcon() + "</span>"
    + "<div class=\"bap-form-titles\">"
    + "<h2 class=\"bap-form-title\">" + wdbEsc(otT("js.wd.title")) + "</h2>"
    + "<p class=\"bap-form-sub\" id=\"wdbSub\"></p>"
    + "</div></div>"
    + "<ol class=\"wdb-steps\" id=\"wdbSteps\">"
    + [1, 2, 3, 4].map(i => "<li data-step=\"" + i + "\">" + wdbEsc(otT("js.wd.step" + i)) + "</li>").join("")
    + "</ol>"
    + "<div id=\"wdbSetup\"></div>"
    + "<div id=\"wdbRun\" hidden=\"hidden\"></div>"
    + "<div id=\"wdbDone\" hidden=\"hidden\"></div>"
    + "<div class=\"block-overlay confirm-overlay\" id=\"wdbConfirm\" hidden=\"hidden\" data-wdb=\"confirm-dismiss\" role=\"presentation\">"
    + "<div class=\"confirm-modal\" role=\"dialog\" aria-modal=\"true\" aria-labelledby=\"wdbConfirmTitle\" data-wdb=\"modal\">"
    + "<div class=\"confirm-h\" id=\"wdbConfirmTitle\"></div>"
    + "<p class=\"confirm-p\" id=\"wdbConfirmText\"></p>"
    + "<div class=\"confirm-actions\">"
    + "<button type=\"button\" class=\"bo-btn ghost confirm-cancel\" data-wdb=\"confirm-dismiss\">" + wdbEsc(otT("js.wd.cancel")) + "</button>"
    + "<button type=\"button\" class=\"bo-btn primary\" id=\"wdbConfirmGo\" data-wdb=\"apply-go\">" + wdbEsc(otT("js.wd.write")) + "</button>"
    + "</div></div></div>";
}

function wdbIcon() {
  return "<svg viewBox=\"0 0 24 24\"><path d=\"M12 3v4M12 17v4M3 12h4M17 12h4\"/><circle cx=\"12\" cy=\"12\" r=\"4\"/></svg>";
}

function wdbSetView(view) {
  WDB.view = view;
  const setup = document.getElementById("wdbSetup");
  const run = document.getElementById("wdbRun");
  const done = document.getElementById("wdbDone");
  if (setup) setup.hidden = view !== "setup";
  if (run) run.hidden = view !== "run";
  if (done) done.hidden = view !== "done";
  wdbPaintSteps();
  wdbPaintSub();
}

function wdbPaintSub() {
  const el = document.getElementById("wdbSub");
  if (!el) return;
  const n = WDB.view === "setup" ? wdbSelectedIds().length : WDB.entries.size;
  el.innerHTML = otT(n > 1 ? "js.wd.sub.many" : "js.wd.sub.one", "<b>" + n + "</b>");
}

function wdbPaintSteps() {
  const st = WDB.status;
  let on = 1;
  const doneSteps = new Set();
  if (WDB.view === "run") {
    on = st && st.status === "running" && st.phase === "analyze" ? 2 : 3;
    doneSteps.add(1);
    if (on === 3) doneSteps.add(2);
  } else if (WDB.view === "done") {
    on = 4;
    [1, 2, 3].forEach(i => doneSteps.add(i));
  }
  document.querySelectorAll("#wdbSteps li").forEach(li => {
    const i = Number(li.getAttribute("data-step"));
    li.classList.toggle("is-on", i === on || (WDB.view === "run" && i === 3 && on === 2));
    li.classList.toggle("is-done", doneSteps.has(i) && i !== on);
  });
}

/* ---------- Étape 1 : paramètres ---------- */

function wdbPrefs() {
  try {
    const raw = JSON.parse(localStorage.getItem(WDB_PREFS_KEY) || "null");
    if (raw && Array.isArray(raw.kinds)) return raw;
  } catch (e) { /* préférences ignorées */ }
  return { kinds: ["alignment", "label", "definition", "image"], policy: "keep", langs: null };
}

function wdbSavePrefs(p) {
  try { localStorage.setItem(WDB_PREFS_KEY, JSON.stringify(p)); } catch (e) { /* stockage indisponible */ }
}

function wdbPaintSetup() {
  const box = document.getElementById("wdbSetup");
  if (!box) return;
  const p = wdbPrefs();
  const kinds = WDB_KINDS.map(k => {
    const on = p.kinds.includes(k);
    return "<label class=\"wdb-opt" + (on ? " is-on" : "") + "\">"
      + "<input type=\"checkbox\" name=\"wdbKind\" value=\"" + k + "\"" + (on ? " checked" : "") + "/>"
      + "<span><b>" + wdbEsc(otT("js.wd.k." + k)) + "</b><small>" + wdbEsc(otT("js.wd.kd." + k)) + "</small></span></label>";
  }).join("");
  const policies = ["keep", "append", "replace"].map(v => {
    const on = (p.policy || "keep") === v;
    return "<label class=\"wdb-opt wdb-pol-" + v + (on ? " is-on" : "") + "\">"
      + "<input type=\"radio\" name=\"wdbPolicy\" value=\"" + v + "\"" + (on ? " checked" : "") + "/>"
      + "<span><b>" + wdbEsc(otT("js.wd.p." + v)) + (v === "keep" ? " <em class=\"wdb-reco\">" + wdbEsc(otT("js.wd.recommended")) + "</em>" : "")
      + "</b><small>" + wdbEsc(otT("js.wd.pd." + v)) + "</small></span></label>";
  }).join("");
  box.innerHTML = ""
    + "<section class=\"bap-card wdb-sec\"><h3 class=\"wdb-h\">" + wdbEsc(otT("js.wd.what")) + "</h3>"
    + "<div class=\"wdb-grid\">" + kinds + "</div>"
    + "<div class=\"wdb-langs\"><span class=\"wdb-langs-l\">" + wdbEsc(otT("js.wd.langs")) + "</span><span id=\"wdbLangs\" class=\"wdb-langs-v\">…</span></div>"
    + "</section>"
    + "<section class=\"bap-card wdb-sec\"><h3 class=\"wdb-h\">" + wdbEsc(otT("js.wd.existing")) + "</h3>"
    + "<div class=\"wdb-col\">" + policies + "</div></section>"
    + "<p class=\"bap-field-err\" id=\"wdbErr\" hidden=\"hidden\" role=\"alert\"></p>"
    + "<div class=\"wdb-launch\">"
    + "<p class=\"wdb-launch-t\">" + wdbEsc(otT("js.wd.nothingWritten")) + "</p>"
    + "<button type=\"button\" class=\"bo-btn primary\" id=\"wdbStart\" data-wdb=\"start\">" + wdbEsc(otT("js.wd.start")) + "</button>"
    + "</div>";
  wdbPaintSub();
}

function wdbPaintLangs() {
  const el = document.getElementById("wdbLangs");
  if (!el || !WDB.options) return;
  const p = wdbPrefs();
  const langs = WDB.options.languages || [];
  if (!langs.length) {
    el.textContent = "—";
    return;
  }
  el.innerHTML = langs.map(l => {
    const on = !p.langs || p.langs.includes(l.code);
    return "<label class=\"wdb-lang" + (on ? " is-on" : "") + "\" title=\"" + wdbEsc(l.label) + "\">"
      + "<input type=\"checkbox\" name=\"wdbLang\" value=\"" + wdbEsc(l.code) + "\"" + (on ? " checked" : "") + "/>"
      + wdbEsc(l.code) + "</label>";
  }).join("");
}

function wdbSetupError(msg) {
  const el = document.getElementById("wdbErr");
  if (!el) return;
  el.textContent = msg || "";
  el.hidden = !msg;
}

function wdbSelectedIds() {
  if (typeof selectedCollectionMembers === "function") return selectedCollectionMembers();
  return typeof state !== "undefined" && state.selected ? [...state.selected] : [];
}

function wdbStart() {
  const kinds = [...document.querySelectorAll("input[name='wdbKind']:checked")].map(i => i.value);
  const langs = [...document.querySelectorAll("input[name='wdbLang']:checked")].map(i => i.value);
  const policyEl = document.querySelector("input[name='wdbPolicy']:checked");
  const policy = policyEl ? policyEl.value : "keep";
  const ids = wdbSelectedIds();
  if (!kinds.length) return wdbSetupError(otT("js.wd.noKind"));
  if (kinds.some(k => k === "label" || k === "alias" || k === "definition") && !langs.length && (WDB.options && (WDB.options.languages || []).length)) {
    return wdbSetupError(otT("js.wd.noLang"));
  }
  if (!ids.length) return wdbSetupError(otT("js.wd.noConcept"));
  wdbSavePrefs({ kinds, policy, langs });
  wdbSetupError("");
  const btn = document.getElementById("wdbStart");
  if (btn) btn.disabled = true;
  wdbFetch("", {
    method: "POST",
    body: { thesaurusId: thesaurusId(), conceptIds: ids, kinds, languages: langs, policy }
  }).then(st => {
    wdbResetLocal(st.jobId);
    wdbIngest(st);
    wdbSetView("run");
    wdbRenderAll();
    wdbPoll();
  }).catch(err => {
    if (btn) btn.disabled = false;
    wdbSetupError(err.message);
  });
}

/* ---------- Suivi ---------- */

function wdbResetLocal(jobId) {
  WDB.jobId = jobId || "";
  WDB.rev = 0;
  WDB.entries = new Map();
  WDB.decisions = new Map();
  WDB.picks = new Map();
  WDB.open = new Set();
  WDB.status = null;
}

function wdbStopPoll() {
  if (WDB.timer) window.clearTimeout(WDB.timer);
  WDB.timer = null;
}

function wdbPoll() {
  wdbStopPoll();
  WDB.timer = window.setTimeout(() => {
    if (!wdbRoot() || wdbRoot().hidden) return wdbStopPoll();
    wdbFetch("", { params: { since: WDB.rev, t: Date.now() } }).then(st => {
      const changed = wdbIngest(st);
      wdbRenderUpdate(changed);
      if (st.status === "running") wdbPoll();
      else wdbAfterRun(st);
    }).catch(() => wdbPoll());
  }, 650);
}

/** Intègre un statut ; renvoie les identifiants des concepts modifiés. */
function wdbIngest(st) {
  if (!st) return [];
  if (st.jobId && st.jobId !== WDB.jobId) wdbResetLocal(st.jobId);
  WDB.status = st;
  WDB.rev = Math.max(WDB.rev, Number(st.rev) || 0);
  const changed = [];
  (st.entries || []).forEach(e => {
    const prev = WDB.entries.get(e.id);
    WDB.entries.set(e.id, e);
    changed.push(e.id);
    const d = WDB.decisions.get(e.id);
    if (e.state === "ready" && (!d || d.entityId !== e.entityId || !prev || prev.state !== "ready")) {
      WDB.decisions.set(e.id, wdbDefaultDecision(e));
    }
    if (e.state === "confirm" && !WDB.picks.has(e.id) && e.candidates && e.candidates.length) {
      WDB.picks.set(e.id, e.candidates[0].id);
    }
    if (!prev && WDB.entries.size <= 25) WDB.open.add(e.id);
    if (prev && prev.state !== e.state && (e.state === "ready" || e.state === "confirm") && WDB.entries.size <= 25) {
      WDB.open.add(e.id);
    }
  });
  return changed;
}

/** Choix par défaut : ajouts cochés, valeurs locales gardées (sauf politique choisie au départ). */
function wdbDefaultDecision(e) {
  const items = {};
  (e.items || []).forEach(it => {
    if (!it.diff) {
      if (it.selected) items[it.key] = "add";
      return;
    }
    const a = String(it.action || "KEEP").toUpperCase();
    if (a === "REPLACE") items[it.key] = "replace";
    else if (a === "SYNONYM") items[it.key] = "synonym";
    else if (a === "APPEND") items[it.key] = "append";
  });
  return { entityId: e.entityId, alignment: !!e.addAlignment, items };
}

function wdbAfterRun(st) {
  if (st.phase === "apply" && st.status !== "running") {
    wdbSetView("done");
    wdbPaintDone();
    if (typeof toast === "function" && st.applied) toast(otT("js.wd.toastDone", st.applied.concepts));
    return;
  }
  wdbPaintSteps();
  wdbPaintProgress();
  wdbPaintFoot();
}

/* ---------- Étapes 2-3 : analyse et revue ---------- */

function wdbRenderAll() {
  const box = document.getElementById("wdbRun");
  if (!box) return;
  box.innerHTML = ""
    + "<section class=\"bap-card wdb-prog\" aria-live=\"polite\" id=\"wdbProg\"></section>"
    + "<div class=\"wdb-filters\" id=\"wdbFilters\" role=\"toolbar\"></div>"
    + "<div class=\"wdb-bulkbar\" id=\"wdbBulkbar\"></div>"
    + "<div class=\"wdb-cols\" aria-hidden=\"true\"><span></span>"
    + "<span><i class=\"wdb-dot is-local\"></i>" + wdbEsc(otT("js.wd.local")) + "</span>"
    + "<span><i class=\"wdb-dot is-remote\"></i>Wikidata</span>"
    + "<span>" + wdbEsc(otT("js.wd.decision")) + "</span></div>"
    + "<div class=\"wdb-list\" id=\"wdbList\"></div>"
    + "<div class=\"wdb-foot\" id=\"wdbFoot\"></div>";
  wdbPaintProgress();
  wdbPaintFilters();
  wdbPaintList();
  wdbPaintFoot();
  wdbPaintSub();
}

function wdbRenderUpdate(changed) {
  wdbPaintProgress();
  wdbPaintFilters();
  wdbPaintSteps();
  const list = document.getElementById("wdbList");
  if (!list) return;
  changed.forEach(id => {
    const e = WDB.entries.get(id);
    const el = list.querySelector("[data-cid=\"" + CSS.escape(id) + "\"]");
    const visible = e && wdbMatchesFilter(e);
    if (el && visible) {
      if (el.contains(document.activeElement) && document.activeElement.tagName === "INPUT"
        && document.activeElement.type === "text") return;
      el.outerHTML = wdbCard(e);
    } else if (el && !visible) {
      el.remove();
    } else if (!el && visible) {
      list.insertAdjacentHTML("beforeend", wdbCard(e));
    }
  });
  wdbPaintBulkbar();
  wdbPaintFoot();
}

function wdbPaintProgress() {
  const box = document.getElementById("wdbProg");
  const st = WDB.status;
  if (!box || !st) return;
  const c = st.counts || {};
  const n = WDB.entries.size || 1;
  const running = st.status === "running";
  const pct = st.total ? Math.round(100 * (st.processed || 0) / st.total) : (running ? 0 : 100);
  const phaseKey = "js.wd.phase." + (st.phase || "analyze");
  const seg = (count, cls) => count ? "<span class=\"wdb-seg " + cls + "\" style=\"width:" + (100 * count / n).toFixed(2) + "%\"></span>" : "";
  const leg = (count, cls, key) => "<span class=\"wdb-leg\"><i class=\"wdb-sw " + cls + "\"></i><b>" + (count || 0) + "</b> " + wdbEsc(otT(key)) + "</span>";
  let head;
  if (running) {
    head = "<b class=\"wdb-pct\">" + pct + " %</b><span class=\"wdb-prog-t\">"
      + wdbEsc(otT(phaseKey, st.processed || 0, st.total || 0)) + "</span>";
  } else if (st.status === "failed") {
    head = "<b class=\"wdb-pct is-err\">!</b><span class=\"wdb-prog-t\">" + wdbEsc(st.error || otT("js.wd.failed")) + "</span>";
  } else {
    head = "<b class=\"wdb-pct\">" + (st.status === "cancelled" ? wdbEsc(otT("js.wd.stopped")) : "100 %") + "</b>"
      + "<span class=\"wdb-prog-t\">" + wdbEsc(otT("js.wd.analysed", WDB.entries.size - (c.queued || 0), WDB.entries.size)) + "</span>";
  }
  box.innerHTML = "<div class=\"wdb-prog-h\">" + head + "<span class=\"wdb-sp\"></span>"
    + (running ? "<button type=\"button\" class=\"bo-btn ghost wdb-stop\" data-wdb=\"cancel\">" + wdbEsc(otT("js.wd.stop")) + "</button>"
      : "<button type=\"button\" class=\"bo-btn ghost\" data-wdb=\"restart\">" + wdbEsc(otT("js.wd.newRun")) + "</button>")
    + "</div>"
    + "<div class=\"wdb-bar\" role=\"progressbar\" aria-valuemin=\"0\" aria-valuemax=\"100\" aria-valuenow=\"" + pct + "\">"
    + seg((c.ready || 0) + (c.done || 0), "s-ready") + seg(c.confirm, "s-confirm") + seg(c.nothing, "s-nothing")
    + seg((c.nomatch || 0) + (c.unaligned || 0), "s-nomatch") + seg(c.error, "s-error")
    + (running ? "<span class=\"wdb-seg s-live\"></span>" : "")
    + "</div>"
    + "<div class=\"wdb-legend\">"
    + leg((c.ready || 0) + (c.done || 0), "s-ready", "js.wd.c.ready")
    + leg(c.confirm, "s-confirm", "js.wd.c.confirm")
    + leg(c.nothing, "s-nothing", "js.wd.c.nothing")
    + leg((c.nomatch || 0) + (c.unaligned || 0), "s-nomatch", "js.wd.c.nomatch")
    + (c.error ? leg(c.error, "s-error", "js.wd.c.error") : "")
    + (c.queued ? leg(c.queued, "s-queued", "js.wd.c.queued") : "")
    + (running && st.current ? "<span class=\"wdb-current\">" + wdbEsc(otT("js.wd.current")) + " <b>" + wdbEsc(st.current) + "</b></span>" : "")
    + "</div>";
}

const WDB_FILTERS = ["all", "confirm", "diff", "ready", "nothing", "nomatch", "done"];

function wdbMatchesFilter(e) {
  switch (WDB.filter) {
    case "confirm": return e.state === "confirm";
    case "diff": return e.state === "ready" && (e.items || []).some(i => i.diff);
    case "ready": return e.state === "ready";
    case "nothing": return e.state === "nothing";
    case "nomatch": return e.state === "nomatch" || e.state === "unaligned" || e.state === "error";
    case "done": return e.state === "done";
    default: return true;
  }
}

function wdbPaintFilters() {
  const box = document.getElementById("wdbFilters");
  if (!box) return;
  const all = [...WDB.entries.values()];
  box.innerHTML = WDB_FILTERS.map(f => {
    const prev = WDB.filter;
    WDB.filter = f;
    const n = all.filter(wdbMatchesFilter).length;
    WDB.filter = prev;
    if (!n && f !== "all" && f !== WDB.filter) return "";
    return "<button type=\"button\" class=\"wdb-chip" + (f === WDB.filter ? " is-on" : "") + (f === "diff" ? " is-diff" : "")
      + "\" data-wdb=\"filter\" data-f=\"" + f + "\" aria-pressed=\"" + (f === WDB.filter) + "\">"
      + wdbEsc(otT("js.wd.f." + f)) + " · " + n + "</button>";
  }).join("");
  wdbPaintBulkbar();
}

function wdbPaintBulkbar() {
  const box = document.getElementById("wdbBulkbar");
  if (!box) return;
  const pending = [...WDB.entries.values()].filter(e => e.state === "confirm" && WDB.picks.get(e.id));
  const ready = [...WDB.entries.values()].filter(e => e.state === "ready");
  const running = WDB.status && WDB.status.status === "running";
  let html = "";
  if (pending.length) {
    html += "<button type=\"button\" class=\"bo-btn ghost\" data-wdb=\"confirm-all\"" + (running ? " disabled" : "") + ">"
      + wdbEsc(otT("js.wd.confirmAll", pending.length)) + "</button>";
  }
  if (ready.length) {
    html += "<button type=\"button\" class=\"bo-btn ghost\" data-wdb=\"all-add\">" + wdbEsc(otT("js.wd.allAdd")) + "</button>"
      + "<button type=\"button\" class=\"bo-btn ghost\" data-wdb=\"all-none\">" + wdbEsc(otT("js.wd.allNone")) + "</button>";
  }
  if (WDB.entries.size > 1) {
    html += "<span class=\"wdb-sp\"></span><button type=\"button\" class=\"wdb-link\" data-wdb=\"expand\">"
      + wdbEsc(otT(WDB.open.size ? "js.wd.collapse" : "js.wd.expand")) + "</button>";
  }
  box.innerHTML = html;
  box.hidden = !html;
}

function wdbPaintList() {
  const list = document.getElementById("wdbList");
  if (!list) return;
  const items = [...WDB.entries.values()].filter(wdbMatchesFilter);
  list.innerHTML = items.length ? items.map(wdbCard).join("")
    : "<p class=\"wdb-empty\">" + wdbEsc(otT("js.wd.empty")) + "</p>";
}

function wdbBadge(state) {
  return "<span class=\"wdb-badge s-" + state + "\">" + wdbEsc(otT("js.wd.s." + state)) + "</span>";
}

function wdbEntityLink(e) {
  if (!e.entityId) return "";
  const label = e.entityLabel ? e.entityLabel + " · " + e.entityId : e.entityId;
  return "<a class=\"wdb-ent\" href=\"https://www.wikidata.org/wiki/" + wdbEsc(e.entityId) + "\" target=\"_blank\" rel=\"noopener\">"
    + wdbEsc(label) + " ↗</a>";
}

function wdbCardMeta(e) {
  if (e.state === "ready") {
    const d = WDB.decisions.get(e.id) || { items: {} };
    const adds = Object.values(d.items).filter(a => a === "add").length + (d.alignment ? 1 : 0);
    const diffs = (e.items || []).filter(i => i.diff).length;
    let s = otT("js.wd.meta.adds", adds);
    if (diffs) s += " · " + otT(diffs > 1 ? "js.wd.meta.diffs" : "js.wd.meta.diff", diffs);
    return s;
  }
  if (e.state === "confirm") return otT("js.wd.meta.candidates", (e.candidates || []).length);
  return e.message || "";
}

function wdbCard(e) {
  const open = WDB.open.has(e.id) && (e.state === "ready" || e.state === "confirm" || e.state === "nomatch");
  const openable = e.state === "ready" || e.state === "confirm" || e.state === "nomatch";
  let body = "";
  if (open) {
    if (e.state === "ready") body = wdbReadyBody(e);
    else if (e.state === "confirm") body = wdbConfirmBody(e);
    else body = wdbManualBody(e);
  }
  return "<article class=\"wdb-card s-" + e.state + (open ? " is-open" : "") + "\" data-cid=\"" + wdbEsc(e.id) + "\">"
    + "<header class=\"wdb-ch\">"
    + wdbBadge(e.state)
    + (openable ? "<button type=\"button\" class=\"wdb-name\" data-wdb=\"toggle\" aria-expanded=\"" + open + "\">"
      : "<span class=\"wdb-name\">")
    + wdbEsc(e.label || e.id)
    + (openable ? "<svg viewBox=\"0 0 24 24\" aria-hidden=\"true\"><path d=\"m6 9 6 6 6-6\"/></svg></button>" : "</span>")
    + "<span class=\"wdb-ent-c\">" + (e.entityId ? wdbEntityLink(e) : "") + "</span>"
    + "<span class=\"wdb-meta\">" + wdbEsc(wdbCardMeta(e)) + "</span>"
    + "</header>" + body + "</article>";
}

function wdbKindLabel(it) {
  const k = otT("js.wd.k." + it.kind);
  return it.lang ? k + " · " + it.lang : k;
}

function wdbReadyBody(e) {
  const d = WDB.decisions.get(e.id) || { items: {}, alignment: false };
  let rows = "";
  if (e.addAlignment) {
    rows += "<span class=\"wdb-k\">" + wdbEsc(otT("js.wd.k.alignment")) + "</span>"
      + "<span class=\"wdb-v is-empty\">" + wdbEsc(otT("js.wd.noLocalAlign")) + "</span>"
      + "<span class=\"wdb-v\">exactMatch → " + wdbEsc(e.entityId) + "</span>"
      + "<label class=\"wdb-add\"><input type=\"checkbox\" data-wdb=\"align\"" + (d.alignment ? " checked" : "") + "/>"
      + wdbEsc(otT("js.wd.add")) + "</label>";
  }
  (e.items || []).forEach(it => {
    const action = d.items[it.key] || (it.diff ? "keep" : "");
    rows += "<span class=\"wdb-k\">" + wdbEsc(wdbKindLabel(it)) + "</span>";
    rows += it.local
      ? "<span class=\"wdb-v is-local\">" + wdbEsc(it.local) + "</span>"
      : "<span class=\"wdb-v is-empty\">" + wdbEsc(otT("js.wd.empty.value")) + "</span>";
    rows += "<span class=\"wdb-v" + (it.diff ? " is-diff" : "") + "\">" + wdbRemote(it) + "</span>";
    if (!it.diff) {
      rows += "<label class=\"wdb-add\"><input type=\"checkbox\" data-wdb=\"item\" data-key=\"" + wdbEsc(it.key) + "\""
        + (action === "add" ? " checked" : "") + "/>" + wdbEsc(otT("js.wd.add")) + "</label>";
    } else {
      const opts = ["keep"];
      if (it.kind === "label") opts.push("synonym");
      if (it.kind === "definition") opts.push("append");
      opts.push("replace");
      rows += "<div class=\"wdb-seg3\" role=\"radiogroup\" aria-label=\"" + wdbEsc(wdbKindLabel(it)) + "\">"
        + opts.map(o => "<button type=\"button\" role=\"radio\" class=\"wdb-o o-" + o + (action === o ? " is-on" : "")
          + "\" aria-checked=\"" + (action === o) + "\" data-wdb=\"diff\" data-key=\"" + wdbEsc(it.key) + "\" data-o=\"" + o + "\">"
          + wdbEsc(otT("js.wd.o." + o)) + "</button>").join("")
        + "</div>";
    }
  });
  const foot = e.identical ? "<footer class=\"wdb-cf\">" + wdbEsc(otT("js.wd.identical", e.identical)) + "</footer>" : "";
  return "<div class=\"wdb-rows\">" + rows + "</div>" + foot;
}

function wdbRemote(it) {
  if (it.kind === "image") {
    const meta = [it.creator, it.license].filter(Boolean).join(" — ");
    return "<span class=\"wdb-img\">"
      + (it.thumb ? "<img src=\"" + wdbEsc(it.thumb) + "\" alt=\"\" loading=\"lazy\" referrerpolicy=\"no-referrer\"/>" : "")
      + "<span><a href=\"" + wdbEsc(it.pageUrl || it.remote) + "\" target=\"_blank\" rel=\"noopener\">" + wdbEsc(it.fileName || it.remote) + "</a>"
      + (meta ? "<small>" + wdbEsc(meta) + "</small>" : "<small class=\"is-warn\">" + wdbEsc(otT("js.wd.noLicense")) + "</small>")
      + "</span></span>";
  }
  return wdbEsc(it.remote);
}

function wdbConfirmBody(e) {
  const pick = WDB.picks.get(e.id) || "";
  const name = "wdbPick-" + e.id;
  const cands = (e.candidates || []).map(c => "<label class=\"wdb-cand" + (pick === c.id ? " is-on" : "") + "\">"
    + "<input type=\"radio\" name=\"" + wdbEsc(name) + "\" value=\"" + wdbEsc(c.id) + "\" data-wdb=\"pick\"" + (pick === c.id ? " checked" : "") + "/>"
    + "<span><b>" + wdbEsc(c.label) + "</b> · <a href=\"https://www.wikidata.org/wiki/" + wdbEsc(c.id) + "\" target=\"_blank\" rel=\"noopener\">" + wdbEsc(c.id) + "</a>"
    + (c.description ? "<small>" + wdbEsc(c.description) + "</small>" : "") + "</span></label>").join("")
    + "<label class=\"wdb-cand" + (pick === "" ? " is-on" : "") + "\"><input type=\"radio\" name=\"" + wdbEsc(name) + "\" value=\"\" data-wdb=\"pick\""
    + (pick === "" ? " checked" : "") + "/><span>" + wdbEsc(otT("js.wd.noneOfThese")) + "</span></label>";
  return "<div class=\"wdb-confirm\">"
    + "<div class=\"wdb-v is-local\"><b>" + wdbEsc(e.label) + "</b><small>" + wdbEsc(otT("js.wd.pickHelp")) + "</small></div>"
    + "<div class=\"wdb-cands\">" + cands + "</div>"
    + "<div class=\"wdb-confirm-act\">"
    + "<button type=\"button\" class=\"bo-btn primary\" data-wdb=\"confirm-one\">" + wdbEsc(otT(pick ? "js.wd.confirm" : "js.wd.skip")) + "</button>"
    + wdbQidField() + "</div></div>";
}

function wdbManualBody(e) {
  return "<div class=\"wdb-confirm\"><div class=\"wdb-v is-empty\">" + wdbEsc(e.message || otT("js.wd.noMatch")) + "</div>"
    + "<div></div><div class=\"wdb-confirm-act\">" + wdbQidField() + "</div></div>";
}

function wdbQidField() {
  return "<label class=\"wdb-qid\"><span>" + wdbEsc(otT("js.wd.qid")) + "</span>"
    + "<span class=\"wdb-qid-r\"><input type=\"text\" inputmode=\"text\" autocomplete=\"off\" placeholder=\"Q…\" data-wdb=\"qid\"/>"
    + "<button type=\"button\" class=\"bo-btn ghost\" data-wdb=\"qid-go\">OK</button></span></label>";
}

/* ---------- Bilan des choix ---------- */

function wdbTally() {
  let adds = 0;
  let replaces = 0;
  let kept = 0;
  let concepts = 0;
  WDB.entries.forEach(e => {
    if (e.state !== "ready") return;
    const d = WDB.decisions.get(e.id);
    if (!d) return;
    let n = d.alignment ? 1 : 0;
    (e.items || []).forEach(it => {
      const a = d.items[it.key];
      if (!it.diff) {
        if (a === "add") n++;
        return;
      }
      if (a === "replace") { replaces++; n++; }
      else if (a === "synonym" || a === "append") n++;
      else kept++;
    });
    adds += n;
    if (n) concepts++;
  });
  return { total: adds, replaces, kept, concepts };
}

function wdbPaintFoot() {
  const box = document.getElementById("wdbFoot");
  if (!box) return;
  const t = wdbTally();
  const st = WDB.status || {};
  const running = st.status === "running";
  const confirm = (st.counts && st.counts.confirm) || 0;
  const parts = [
    "<b class=\"is-add\">" + wdbEsc(otT("js.wd.sum.writes", t.total)) + "</b>",
    "<b class=\"" + (t.replaces ? "is-rep" : "") + "\">" + wdbEsc(otT("js.wd.sum.replaces", t.replaces)) + "</b>",
    "<b class=\"is-keep\">" + wdbEsc(otT("js.wd.sum.kept", t.kept)) + "</b>"
  ];
  if (confirm) parts.push(wdbEsc(otT("js.wd.sum.confirm", confirm)));
  box.innerHTML = "<span class=\"wdb-sum\">" + parts.join(" · ") + "</span>"
    + "<button type=\"button\" class=\"bo-btn primary\" data-wdb=\"apply\"" + (running || !t.total ? " disabled" : "") + ">"
    + wdbEsc(running ? otT("js.wd.waitAnalysis") : otT("js.wd.apply", t.total)) + "</button>";
}

function wdbAskApply() {
  const t = wdbTally();
  if (!t.total) return;
  const title = document.getElementById("wdbConfirmTitle");
  const text = document.getElementById("wdbConfirmText");
  if (title) title.textContent = otT("js.wd.applyTitle", t.total);
  if (text) {
    text.textContent = otT("js.wd.applyText", t.total, t.concepts)
      + (t.replaces ? " " + otT("js.wd.applyReplace", t.replaces) : "");
  }
  const go = document.getElementById("wdbConfirmGo");
  if (go) go.classList.toggle("danger", t.replaces > 0);
  showConfirm("#wdbConfirm");
}

function wdbApply() {
  hideConfirm("#wdbConfirm");
  const decisions = {};
  WDB.entries.forEach(e => {
    if (e.state !== "ready") return;
    const d = WDB.decisions.get(e.id);
    if (!d) return;
    const items = {};
    Object.keys(d.items).forEach(k => {
      if (d.items[k] && d.items[k] !== "keep") items[k] = d.items[k];
    });
    if (d.alignment || Object.keys(items).length) decisions[e.id] = { alignment: !!d.alignment, items };
  });
  if (!Object.keys(decisions).length) return;
  wdbFetch("/apply", { method: "POST", body: { decisions }, params: { since: WDB.rev } }).then(st => {
    wdbIngest(st);
    wdbSetView("done");
    wdbPaintDone();
    wdbPoll();
  }).catch(err => typeof toast === "function" && toast(err.message));
}

/* ---------- Étape 4 : écriture et bilan ---------- */

function wdbPaintDone() {
  const box = document.getElementById("wdbDone");
  const st = WDB.status;
  if (!box || !st) return;
  const running = st.status === "running";
  const pct = st.total ? Math.round(100 * (st.processed || 0) / st.total) : 100;
  if (running) {
    box.innerHTML = "<section class=\"bap-card wdb-prog\" aria-live=\"polite\"><div class=\"wdb-prog-h\"><b class=\"wdb-pct\">" + pct + " %</b>"
      + "<span class=\"wdb-prog-t\">" + wdbEsc(otT("js.wd.phase.apply", st.processed || 0, st.total || 0)) + "</span></div>"
      + "<div class=\"wdb-bar\"><span class=\"wdb-seg s-ready\" style=\"width:" + pct + "%\"></span><span class=\"wdb-seg s-live\"></span></div>"
      + (st.current ? "<div class=\"wdb-legend\"><span class=\"wdb-current\">" + wdbEsc(otT("js.wd.current")) + " <b>" + wdbEsc(st.current) + "</b></span></div>" : "")
      + "</section>";
    return;
  }
  const a = st.applied || { concepts: 0, alignments: 0, labels: 0, synonyms: 0, definitions: 0, images: 0, gps: 0 };
  const rows = [["alignments", a.alignments], ["labels", a.labels], ["synonyms", a.synonyms],
    ["definitions", a.definitions], ["images", a.images], ["gps", a.gps]];
  const max = Math.max(1, ...rows.map(r => r[1] || 0));
  const total = rows.reduce((s, r) => s + (r[1] || 0), 0);
  const c = st.counts || {};
  const left = (c.ready || 0) + (c.confirm || 0) + (c.nomatch || 0) + (c.unaligned || 0) + (c.error || 0);
  const warns = (st.warnings || []).slice(0, 30).map(w => "<li>" + wdbEsc(w) + "</li>").join("");
  box.innerHTML = ""
    + "<section class=\"bap-card wdb-done\">"
    + "<h3 class=\"wdb-done-t\">" + wdbEsc(otT(a.concepts > 1 ? "js.wd.done.many" : "js.wd.done.one", a.concepts)) + "</h3>"
    + "<p class=\"wdb-done-p\">" + wdbEsc(otT("js.wd.done.sub", total))
    + (st.status === "failed" ? " " + wdbEsc(st.error || "") : "") + "</p>"
    + "<div class=\"wdb-bars\">" + rows.filter(r => r[1]).map(r => "<span>" + wdbEsc(otT("js.wd.t." + r[0])) + "</span>"
      + "<span class=\"wdb-hbar\"><i style=\"width:" + (100 * r[1] / max).toFixed(1) + "%\"></i></span><b>" + r[1] + "</b>").join("") + "</div>"
    + "</section>"
    + (warns ? "<section class=\"bap-card wdb-warn\"><h3 class=\"wdb-h\">" + wdbEsc(otT("js.wd.warnings")) + "</h3><ul>" + warns + "</ul></section>" : "")
    + "<div class=\"wdb-done-act\">"
    + (left ? "<button type=\"button\" class=\"bo-btn ghost\" data-wdb=\"review\">" + wdbEsc(otT("js.wd.reviewLeft", left)) + "</button>" : "")
    + "<button type=\"button\" class=\"bo-btn ghost\" data-wdb=\"restart\">" + wdbEsc(otT("js.wd.newRun")) + "</button>"
    + "<button type=\"button\" class=\"bo-btn primary\" data-wdb=\"back\">" + wdbEsc(otT("js.wd.backActions")) + "</button>"
    + "</div>";
  wdbPaintSteps();
}

/* ---------- Événements ---------- */

function wdbCardOf(el) {
  const card = el.closest(".wdb-card");
  return card ? card.getAttribute("data-cid") : null;
}

function wdbRefreshCard(id) {
  const list = document.getElementById("wdbList");
  const e = WDB.entries.get(id);
  const el = list && list.querySelector("[data-cid=\"" + CSS.escape(id) + "\"]");
  if (el && e) el.outerHTML = wdbCard(e);
  wdbPaintFoot();
}

function wdbConfirmEntity(id, entityId) {
  wdbFetch("/confirm", { method: "POST", body: { conceptId: id, entityId: entityId || "" }, params: { since: WDB.rev } })
    .then(st => {
      WDB.open.add(id);
      const changed = wdbIngest(st);
      wdbRenderUpdate(changed);
      if (st.status === "running") wdbPoll();
    })
    .catch(err => typeof toast === "function" && toast(err.message));
}

function wdbSetAll(mode) {
  WDB.entries.forEach(e => {
    if (e.state !== "ready" || !wdbMatchesFilter(e)) return;
    const d = WDB.decisions.get(e.id);
    if (!d) return;
    if (mode === "none") {
      d.alignment = false;
      d.items = {};
    } else {
      d.alignment = !!e.addAlignment;
      (e.items || []).forEach(it => {
        if (!it.diff) d.items[it.key] = "add";
      });
    }
  });
  wdbPaintList();
  wdbPaintFoot();
}

document.addEventListener("click", (ev) => {
  const t = ev.target.closest("[data-wdb]");
  if (!t || !wdbRoot() || !wdbRoot().contains(t)) return;
  const act = t.getAttribute("data-wdb");
  if (act === "modal") return;
  if (act === "back") {
    closeWikidataBatch();
    if (typeof bulkMode === "function") bulkMode("acts");
  } else if (act === "start") {
    wdbStart();
  } else if (act === "cancel") {
    wdbFetch("/cancel", { method: "POST", params: { since: WDB.rev } }).catch(() => {});
  } else if (act === "restart") {
    wdbStopPoll();
    wdbFetch("/reset", { method: "POST" }).catch(() => {}).then(() => {
      wdbResetLocal("");
      openWikidataBatch();
    });
  } else if (act === "review") {
    WDB.filter = "all";
    wdbSetView("run");
    wdbRenderAll();
  } else if (act === "filter") {
    WDB.filter = t.getAttribute("data-f") || "all";
    wdbPaintFilters();
    wdbPaintList();
  } else if (act === "expand") {
    if (WDB.open.size) WDB.open.clear();
    else WDB.entries.forEach(e => WDB.open.add(e.id));
    wdbPaintList();
    wdbPaintBulkbar();
  } else if (act === "toggle") {
    const id = wdbCardOf(t);
    if (!id) return;
    if (WDB.open.has(id)) WDB.open.delete(id); else WDB.open.add(id);
    wdbRefreshCard(id);
  } else if (act === "diff") {
    const id = wdbCardOf(t);
    const d = id && WDB.decisions.get(id);
    if (!d) return;
    const o = t.getAttribute("data-o");
    const key = t.getAttribute("data-key");
    if (o === "keep") delete d.items[key]; else d.items[key] = o;
    wdbRefreshCard(id);
  } else if (act === "confirm-one") {
    const id = wdbCardOf(t);
    if (id) wdbConfirmEntity(id, WDB.picks.get(id) || "");
  } else if (act === "qid-go") {
    const id = wdbCardOf(t);
    const input = t.parentElement && t.parentElement.querySelector("input[data-wdb='qid']");
    const q = input ? input.value.trim() : "";
    if (id && q) wdbConfirmEntity(id, q);
  } else if (act === "confirm-all") {
    const choices = {};
    WDB.entries.forEach(e => {
      if (e.state === "confirm" && WDB.picks.get(e.id)) choices[e.id] = WDB.picks.get(e.id);
    });
    wdbFetch("/confirm-all", { method: "POST", body: { choices }, params: { since: WDB.rev } }).then(st => {
      wdbRenderUpdate(wdbIngest(st));
      wdbPoll();
    }).catch(err => typeof toast === "function" && toast(err.message));
  } else if (act === "all-add") {
    wdbSetAll("add");
  } else if (act === "all-none") {
    wdbSetAll("none");
  } else if (act === "apply") {
    wdbAskApply();
  } else if (act === "apply-go") {
    wdbApply();
  } else if (act === "confirm-dismiss") {
    if (ev.target === t) hideConfirm("#wdbConfirm");
  }
});

document.addEventListener("change", (ev) => {
  const t = ev.target;
  if (!t || !t.getAttribute || !wdbRoot() || !wdbRoot().contains(t)) return;
  const act = t.getAttribute("data-wdb");
  if (t.name === "wdbKind" || t.name === "wdbLang" || t.name === "wdbPolicy") {
    document.querySelectorAll("input[name='" + t.name + "']").forEach(i => {
      const lab = i.closest("label");
      if (lab) lab.classList.toggle("is-on", i.checked);
    });
    wdbSetupError("");
    return;
  }
  const id = wdbCardOf(t);
  if (!id) return;
  if (act === "pick") {
    WDB.picks.set(id, t.value || "");
    wdbRefreshCard(id);
    wdbPaintBulkbar();
  } else if (act === "align" || act === "item") {
    const d = WDB.decisions.get(id);
    if (!d) return;
    if (act === "align") d.alignment = t.checked;
    else if (t.checked) d.items[t.getAttribute("data-key")] = "add";
    else delete d.items[t.getAttribute("data-key")];
    const card = t.closest(".wdb-card");
    const meta = card && card.querySelector(".wdb-meta");
    if (meta) meta.textContent = wdbCardMeta(WDB.entries.get(id));
    wdbPaintFoot();
  }
});

document.addEventListener("keydown", (ev) => {
  const t = ev.target;
  if (ev.key !== "Enter" || !t || t.getAttribute("data-wdb") !== "qid") return;
  ev.preventDefault();
  const id = wdbCardOf(t);
  if (id && t.value.trim()) wdbConfirmEntity(id, t.value.trim());
});
