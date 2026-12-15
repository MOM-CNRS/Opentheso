/**
 * OpenTheso — tableau paginé.
 */
"use strict";

function applyTableSort() {
  paintTableSortHeaders();
  if (tableRowsCache.length) {
    state.tblPage = 1;
    renderTablePage();
    return;
  }
  const col = state.tblSort;
  const dir = state.tblDir;
  const body = $("#panelTable tbody");
  if (!body) return;
  const rows = $$("#panelTable tbody tr[data-id]");
  rows.sort((a, b) => {
    const va = a.getAttribute("data-s-" + col) || "";
    const vb = b.getAttribute("data-s-" + col) || "";
    return va.localeCompare(vb, "fr", { numeric: true }) * dir;
  });
  rows.forEach(r => body.appendChild(r));
}

function paintTableSortHeaders() {
  const col = state.tblSort;
  const dir = state.tblDir;
  $$("#panelTable .flat-th").forEach(th => {
    const on = th.getAttribute("data-col") === col;
    th.classList.toggle("is-sorted", on);
    const s = th.querySelector(".flat-th-s");
    if (s) s.textContent = on ? (dir > 0 ? "▲" : "▼") : "↕";
  });
}

function applyTableCols() {
  TABLE_COL_ALL.forEach(col => {
    const on = state.tblCols.has(col);
    $$(".col-" + col).forEach(el => el.classList.toggle("is-col-off", !on));
    $$(`.tbl-colrow[data-col="${col}"]`).forEach((lab) => {
      lab.classList.toggle("on", on);
      lab.setAttribute("aria-pressed", on ? "true" : "false");
      const box = lab.querySelector(".tbl-colbox");
      if (box) box.textContent = on ? "✓" : "";
    });
  });
  /* Colonnes affichées sur le total (la colonne Concept, toujours là, n'est pas comptée). */
  const n = $("#tblColsN");
  if (n) n.textContent = TABLE_COL_ALL.filter(col => state.tblCols.has(col)).length + "/" + TABLE_COL_ALL.length;
}

/** Raccourcis du menu Colonnes : essentielles (choix par défaut), toutes, aucune. */
function setTableColsPreset(preset) {
  const cols = preset === "all" ? TABLE_COL_ALL : preset === "none" ? [] : TABLE_COL_DEFAULT;
  state.tblCols = new Set(cols);
  applyTableCols();
  if (typeof persistTableCols === "function") persistTableCols();
}

/* ---------- Menus de la barre d'outils (Filtres, Colonnes) ---------- */
function closeTableMenus(except) {
  $$("#tblToolbar .tbt-pop").forEach(pop => {
    if (pop === except || pop.hidden) return;
    pop.hidden = true;
    const btn = $(`#tblToolbar [data-menu="${pop.id}"]`);
    if (btn) btn.setAttribute("aria-expanded", "false");
  });
}

function toggleTableMenu(btn) {
  const pop = btn && document.getElementById(btn.getAttribute("data-menu"));
  if (!pop) return;
  const open = pop.hidden;
  closeTableMenus(pop);
  pop.hidden = !open;
  btn.setAttribute("aria-expanded", open ? "true" : "false");
}

function bindTableMenus() {
  const bar = $("#tblToolbar");
  if (!bar || bar._bound) return;
  bar._bound = true;
  document.addEventListener("mousedown", e => {
    if (!e.target.closest("#tblToolbar .tbt-menu")) closeTableMenus(null);
  });
  document.addEventListener("keydown", e => {
    if (e.key !== "Escape") return;
    const open = $("#tblToolbar .tbt-pop:not([hidden])");
    if (!open) return;
    closeTableMenus(null);
    const btn = $(`#tblToolbar [data-menu="${open.id}"]`);
    if (btn) btn.focus();
  });
}

const TABLE_STATUS = { valide: 1, candidat: 1, insere: 1, rejete: 1, deprecie: 1 };
const TABLE_PAGE_SIZES = [25, 50, 100, 200];
const TABLE_SORT_KEY = {
  concept: "label", status: "status", type: "type", notation: "notation", path: "path", altlabels: "altLabels",
  id: "id", collection: "collectionLabels", modified: "modified", translations: "translations", definition: "definition",
  alignments: "_align", created: "created", ark: "ark"
};
let tableRowsState = { key: "", loading: false };
var tableRowsCache = [];
let tableCollections = [];
let tableTruncated = false;

function tablePageSize() {
  const n = Number(state.tblPageSize);
  return TABLE_PAGE_SIZES.includes(n) ? n : 50;
}

function setTablePageSize(size) {
  const n = Number(size);
  const next = TABLE_PAGE_SIZES.includes(n) ? n : 50;
  const old = tablePageSize();
  if (next === old) return;
  const first = Math.max(0, (state.tblPage - 1) * old);
  state.tblPageSize = next;
  state.tblPage = Math.floor(first / next) + 1;
  try { localStorage.setItem("ot-table-page-size", String(next)); } catch (ex) {}
  const sel = $("#panelTablePageSize");
  if (sel && sel.value !== String(next)) sel.value = String(next);
  if (tableRowsCache.length) renderTablePage();
}


function tableCacheKey() {
  return thesaurusId() + "|" + thesaurusLang();
}

/* Le tableau ne suit pas les statuts cochés pour l'arborescence : le statut se filtre dans l'en-tête
   de sa colonne, et l'auteur d'un candidat dans le menu Filtres du tableau. */
function tableRowMatchesFilter(row) {
  const by = state.tblFilter && state.tblFilter.candBy;
  return !by || (row.candidateBy || "") === by;
}

/* ---------- Filtres du tableau ----------
 * Champ du haut (en vue Tableau) : filtre rapide sur libellé, synonymes et ID.
 * Ligne de filtres sous les en-têtes : un filtre par colonne, cumulés entre eux et avec le filtre rapide.
 * Syntaxe : « texte » contient · « ^texte » commence par · « =texte » égal à · « vide » cellule vide.
 * Menu Filtres de la barre d'outils : période (création ou modification) et auteur des candidats.
 * Casse, accents et espaces multiples ignorés. Filtres conservés (sessionStorage) par thésaurus. */
/* Colonnes filtrées en texte : valeur comparée pour chaque ligne. */
const TABLE_TEXT_VALUE = {
  id: r => r.id,
  modified: r => (r.modified || "") + " " + (r.modifiedBy || ""),
  translations: r => r.missingLangs,
  definition: r => r.definition,
  alignments: r => (r.alignments ? String(r.alignments) : ""),
  path: r => r.path,
  notation: r => r.notation,
  created: r => r.created,
  ark: r => r.ark
};
const TABLE_FILTER_KEYS = ["q", "concept", "status", "type", "altlabels", "dateFrom", "dateTo", "collection", "candBy"]
  .concat(Object.keys(TABLE_TEXT_VALUE));
const TABLE_NO_COLLECTION = "__none__";
const TABLE_FILTER_FIELDS = "#panelTableFilters [data-tbl-filter], #tblMenuFilters [data-tbl-filter]";
const TABLE_EMPTY_WORDS = { vide: 1, empty: 1, leer: 1, vacio: 1, "فارغ": 1 };
const TABLE_ALT_SEP = " · ";
let tableFilterTimer = 0;
let tableFilterTheso = null;
let tableViaOf = new Map();
let tableSearchWasOn = false;
let tableSearchHandoff = false;

function emptyTableFilter() {
  const f = {};
  TABLE_FILTER_KEYS.forEach(k => { f[k] = ""; });
  /* Date visée par la période ; seule, elle ne filtre rien. */
  f.dateField = "created";
  return f;
}

/* Pendant la saisie au clavier, le champ date passe par des années incomplètes (0002, 0020…) : ignorées. */
function tableDay(value) {
  return /^[1-9]\d{3}-\d{2}-\d{2}$/.test(value || "") ? value : "";
}

/** Période choisie, bornes comprises et remises dans l'ordre ; null sans date. */
function tablePeriod(f) {
  let from = tableDay(f && f.dateFrom);
  let to = tableDay(f && f.dateTo);
  if (!from && !to) return null;
  if (from && to && from > to) [from, to] = [to, from];
  return { field: f.dateField === "modified" ? "modified" : "created", from: from, to: to };
}

function tableRowInPeriod(row, period) {
  if (!period) return true;
  const day = tableDay(row[period.field]);
  return !!day && (!period.from || day >= period.from) && (!period.to || day <= period.to);
}

function tableRowInCollection(row, id) {
  const ids = row.collections || [];
  if (!id) return true;
  return id === TABLE_NO_COLLECTION ? !ids.length : ids.includes(id);
}

function tnorm(s) {
  return norm(s).replace(/\s+/g, " ").trim();
}

function tableFilterStoreKey() {
  return "ot-table-filter|" + thesaurusId();
}

function loadTableFilter() {
  const f = emptyTableFilter();
  try {
    const raw = JSON.parse(sessionStorage.getItem(tableFilterStoreKey()) || "null");
    if (raw) TABLE_FILTER_KEYS.concat("dateField").forEach(k => { if (typeof raw[k] === "string") f[k] = raw[k]; });
  } catch (ex) {}
  return f;
}

function saveTableFilter() {
  try {
    if (tableFilterActive()) sessionStorage.setItem(tableFilterStoreKey(), JSON.stringify(state.tblFilter));
    else sessionStorage.removeItem(tableFilterStoreKey());
  } catch (ex) {}
}

function ensureTableFilterState() {
  const theso = thesaurusId();
  if (state.tblFilter && tableFilterTheso === theso) return;
  tableFilterTheso = theso;
  state.tblFilter = loadTableFilter();
  syncTableFilterInputs();
}

function tableFilterActive() {
  const f = state.tblFilter;
  return !!f && TABLE_FILTER_KEYS.some(k => (f[k] || "").trim());
}

/* Colonnes de codes (identifiants, dates, nombres) : « contient » par défaut. Les autres : début de mot. */
const TABLE_QUICK_COLS = { id: 1, altlabels: 1 };
const TABLE_CODE_COLS = { id: 1, ark: 1, notation: 1, modified: 1, created: 1, alignments: 1 };
const TABLE_WORD_SPLIT = /[^\p{L}\p{N}]+/u;
const tableTokenCache = new Map();

function tableTokens(value) {
  let toks = tableTokenCache.get(value);
  if (!toks) {
    toks = value ? value.split(TABLE_WORD_SPLIT).filter(Boolean) : [];
    tableTokenCache.set(value, toks);
  }
  return toks;
}

/**
 * Syntaxe d'un filtre (casse, accents et espaces ignorés) :
 * « mots » chaque mot doit commencer un mot de la cellule, dans n'importe quel ordre ;
 * « *texte » contient ; « ^texte » commence par ; « =texte » égal à ; « vide » cellule vide.
 */
function parseTableNeedle(raw, allowEmpty) {
  const t = (raw || "").trim();
  if (!t) return null;
  if (allowEmpty && TABLE_EMPTY_WORDS[tnorm(t)]) return { op: "empty", v: "" };
  if (t[0] === "=" || t[0] === "^" || t[0] === "*") {
    const v = tnorm(t.slice(1));
    if (!v) return null;
    return { op: t[0] === "=" ? "eq" : t[0] === "^" ? "pre" : "has", v: v };
  }
  const v = tnorm(t);
  const words = tableTokens(v);
  if (!words.length) return { op: "has", v: v };
  return { op: "word", v: v, words: words };
}

function needleHits(needle, value, code) {
  if (!needle) return true;
  if (needle.op === "empty") return !value;
  if (needle.op === "eq") return value === needle.v;
  if (needle.op === "pre") return value.startsWith(needle.v);
  if (needle.op === "has" || code) return value.includes(needle.v);
  const toks = tableTokens(value);
  return needle.words.every(w => toks.some(tok => tok.startsWith(w)));
}

function splitLabels(v) {
  return v ? String(v).split(TABLE_ALT_SEP).filter(Boolean) : [];
}

function tableRowNorm(row) {
  if (!row._n) {
    const all = splitLabels(row.altLabels).concat(splitLabels(row.hiddenLabels));
    row._alts = row._form ? [] : all;
    const n = { label: tnorm(row.label), alts: row._alts.map(tnorm), allAlts: all.map(tnorm) };
    Object.keys(TABLE_TEXT_VALUE).forEach(k => { n[k] = tnorm(TABLE_TEXT_VALUE[k](row)); });
    row._n = n;
  }
  return row._n;
}

function compiledTableFilter() {
  const f = state.tblFilter || emptyTableFilter();
  const c = {
    q: parseTableNeedle(f.q, false),
    concept: parseTableNeedle(f.concept, false),
    altlabels: parseTableNeedle(f.altlabels, true),
    status: f.status || "",
    type: f.type || "",
    period: tablePeriod(f),
    collection: f.collection || ""
  };
  Object.keys(TABLE_TEXT_VALUE).forEach(k => { c[k] = parseTableNeedle(f[k], true); });
  return c;
}

/** Synonyme qui satisfait le filtre, si le libellé préférentiel ne le satisfait pas. */
function altHit(needle, n, row) {
  /* Par libellé, chaque synonyme a déjà sa ligne : pas de correspondance indirecte. */
  if (tableRowsMode() === "label") return null;
  const i = n.alts.findIndex(a => needleHits(needle, a));
  return i < 0 ? null : row._alts[i];
}

function tableRowMatchesColumns(row, c) {
  if (!tableRowInPeriod(row, c.period) || !tableRowInCollection(row, c.collection)) return false;
  const n = tableRowNorm(row);
  let via = null;
  if (c.status && row.status !== c.status) return false;
  if (c.type && (row.type || "Concept") !== c.type) return false;
  for (const k in TABLE_TEXT_VALUE) {
    if (c[k] && !needleHits(c[k], n[k], !!TABLE_CODE_COLS[k])) return false;
  }
  if (c.altlabels) {
    const ok = c.altlabels.op === "empty" ? !n.allAlts.length : n.allAlts.some(a => needleHits(c.altlabels, a));
    if (!ok) return false;
  }
  if (c.concept && !needleHits(c.concept, n.label)) {
    via = altHit(c.concept, n, row);
    if (!via) return false;
  }
  /* Filtre rapide : libellé, synonymes et ID ; les autres colonnes ont leur propre filtre. */
  if (c.q && !needleHits(c.q, n.label) && !needleHits(c.q, n.id, true)) {
    const alt = altHit(c.q, n, row);
    if (!alt) return false;
    via = via || alt;
  }
  if (via) tableViaOf.set(row.id, via);
  return true;
}

/* ---------- Lignes : par concept ou par libellé ---------- */
let tableLabelRows = null;

function tableRowsMode() {
  return state.tblRowsMode === "label" ? "label" : "concept";
}

/** Une ligne par libellé : préférentiel, synonymes et cachés, chacun rattaché à son concept. */
function tableDisplayRows() {
  if (tableRowsMode() !== "label") return tableRowsCache;
  if (tableLabelRows) return tableLabelRows;
  const out = [];
  tableRowsCache.forEach(row => {
    out.push(row);
    const add = (label, form) => {
      out.push(Object.assign({}, row, { label: label, _form: form, _pref: row.label, _n: null }));
    };
    splitLabels(row.altLabels).forEach(l => add(l, "alt"));
    splitLabels(row.hiddenLabels).forEach(l => add(l, "hidden"));
  });
  tableLabelRows = out;
  return out;
}

function paintTableRowsMode() {
  const mode = tableRowsMode();
  $$('[data-act="tbl-rows-mode"]').forEach(b => {
    const on = b.getAttribute("data-mode") === mode;
    b.classList.toggle("on", on);
    b.setAttribute("aria-pressed", on ? "true" : "false");
  });
}

function setTableRowsMode(mode) {
  state.tblRowsMode = mode === "label" ? "label" : "concept";
  try { localStorage.setItem("ot-table-rows-mode", state.tblRowsMode); } catch (ex) {}
  paintTableRowsMode();
  state.tblPage = 1;
  if (tableRowsCache.length) renderTablePage();
}

(function initTableRowsMode() {
  try { state.tblRowsMode = localStorage.getItem("ot-table-rows-mode") === "label" ? "label" : "concept"; }
  catch (ex) { state.tblRowsMode = "concept"; }
})();

/** Texte échappé, avec les passages satisfaisant les filtres entourés de <mark>. */
function tableHl(text, needles, code) {
  const raw = text == null ? "" : String(text);
  const list = needles.filter(nd => nd && nd.v);
  if (!raw || !list.length || state.highlight === false) return escapeHtml(raw);
  let folded = "";
  const origAt = [];
  for (let i = 0; i < raw.length; i++) {
    const piece = norm(raw[i]);
    for (let k = 0; k < piece.length; k++) origAt.push(i);
    folded += piece;
  }
  const spans = [];
  list.forEach(nd => {
    if (nd.op === "eq" || nd.op === "pre") {
      if (folded.trim().startsWith(nd.v)) {
        const lead = folded.length - folded.trimStart().length;
        spans.push([lead, lead + nd.v.length]);
      }
      return;
    }
    if (nd.op === "word" && !code) {
      /* Seulement les débuts de mots, comme le filtre. */
      nd.words.forEach(w => {
        let at = folded.indexOf(w);
        while (at >= 0) {
          if (at === 0 || TABLE_WORD_SPLIT.test(folded[at - 1])) spans.push([at, at + w.length]);
          at = folded.indexOf(w, at + 1);
        }
      });
      return;
    }
    let at = folded.indexOf(nd.v);
    while (at >= 0) {
      spans.push([at, at + nd.v.length]);
      at = folded.indexOf(nd.v, at + nd.v.length);
    }
  });
  if (!spans.length) return escapeHtml(raw);
  const marks = spans
    .filter(sp => origAt[sp[0]] != null && origAt[sp[1] - 1] != null)
    .map(sp => [origAt[sp[0]], origAt[sp[1] - 1] + 1])
    .sort((a, b) => a[0] - b[0]);
  let out = "";
  let pos = 0;
  marks.forEach(([a, b]) => {
    if (b <= pos) return;
    a = Math.max(a, pos);
    out += escapeHtml(raw.slice(pos, a)) + '<mark class="hl">' + escapeHtml(raw.slice(a, b)) + "</mark>";
    pos = b;
  });
  return out + escapeHtml(raw.slice(pos));
}

function tableMsg(attr, fallback) {
  const bar = $("#panelTableFbar");
  return (bar && bar.getAttribute(attr)) || fallback;
}

function syncTableFilterInputs() {
  const f = state.tblFilter || emptyTableFilter();
  $$(TABLE_FILTER_FIELDS).forEach(el => {
    const k = el.getAttribute("data-tbl-filter");
    if (el.value !== (f[k] || "")) el.value = f[k] || "";
  });
  const input = $("#searchInput");
  if (input && state.view === "tableau" && input.value !== (f.q || "")) {
    input.value = f.q || "";
    const clear = $("#searchClear");
    if (clear) clear.hidden = !input.value;
  }
}

function fillTableFilterSelects() {
  const f = state.tblFilter || emptyTableFilter();
  const status = $('#panelTableFilters select[data-tbl-filter="status"]');
  const type = $('#panelTableFilters select[data-tbl-filter="type"]');
  const fill = (sel, pairs, current) => {
    if (!sel) return;
    const first = sel.options[0] ? sel.options[0].outerHTML : '<option value=""></option>';
    sel.innerHTML = first + pairs.map(([v, l]) => '<option value="' + escapeHtml(v) + '">'
      + escapeHtml(l) + "</option>").join("");
    sel.value = pairs.some(([v]) => v === current) ? current : "";
  };
  const statuses = new Map();
  const types = new Set();
  tableRowsCache.forEach(r => {
    if (r.status && !statuses.has(r.status)) statuses.set(r.status, r.statusLabel || r.status);
    types.add(r.type || "Concept");
  });
  fill(status, Array.from(statuses.entries()).sort((a, b) => a[1].localeCompare(b[1], "fr")), f.status);
  fill(type, Array.from(types).sort((a, b) => a.localeCompare(b, "fr")).map(t => [t, t]), f.type);
  const collections = tableCollections.map(col => [col.id, col.label]);
  if (tableRowsCache.some(r => !(r.collections || []).length)) {
    collections.unshift([TABLE_NO_COLLECTION, otT("js.table.noCollection")]);
  }
  /* Collection retenue puis supprimée ou vidée : le filtre ne doit pas rester actif sans être visible. */
  if (f.collection && !collections.some(([v]) => v === f.collection)) f.collection = "";
  $$('select[data-tbl-filter="collection"]').forEach(sel => fill(sel, collections, f.collection));
  /* Auteurs des candidats : la rubrique n'apparaît que s'il y en a. */
  const authors = Array.from(new Set(tableRowsCache.map(r => r.candidateBy || "").filter(Boolean)))
    .sort((a, b) => a.localeCompare(b, "fr"));
  if (f.candBy && !authors.includes(f.candBy)) f.candBy = "";
  fill($("#tfCandBy"), authors.map(a => [a, a]), f.candBy);
  const cand = $("#tblCandBy");
  if (cand) cand.hidden = !authors.length;
}

function tableCollectionLabel(id) {
  if (id === TABLE_NO_COLLECTION) return otT("js.table.noCollection");
  const col = tableCollections.find(x => x.id === id);
  return col ? col.label : id;
}

function tableDayText(day) {
  const [y, m, d] = day.split("-").map(Number);
  try {
    return new Date(y, m - 1, d).toLocaleDateString(document.documentElement.lang || "fr",
      { day: "2-digit", month: "2-digit", year: "numeric" });
  } catch (ex) {
    return day;
  }
}

/** Libellé d'une colonne, tel qu'il s'affiche dans l'en-tête du tableau. */
function tableColLabel(key) {
  const th = $(`#panelTable .flat-th[data-col="${key}"] .flat-th-l`);
  return th ? th.textContent.trim() : key;
}

/** Texte affiché par une liste de l'en-tête (statut, type) pour la valeur retenue. */
function tableSelectText(key, value) {
  const sel = $(`#panelTableFilters select[data-tbl-filter="${key}"]`);
  const opt = sel && Array.from(sel.options).find(o => o.value === value);
  return opt ? opt.textContent.trim() : value;
}

/** Tous les filtres actifs (menu et en-têtes de colonnes), toujours lisibles au-dessus du tableau. */
function tableFilterChips(f) {
  const chips = [];
  const col = (key, value) => chips.push({ key: key, text: tableColLabel(key) + " : " + value });
  if ((f.concept || "").trim()) col("concept", f.concept.trim());
  if (f.status) col("status", tableSelectText("status", f.status));
  const p = tablePeriod(f);
  if (p) {
    const key = "js.table.period." + p.field;
    const text = p.from && p.to ? otT(key + "FromTo", tableDayText(p.from), tableDayText(p.to))
      : p.from ? otT(key + "From", tableDayText(p.from)) : otT(key + "To", tableDayText(p.to));
    chips.push({ key: "period", text: text });
  }
  if (f.collection) {
    chips.push({
      key: "collection",
      text: f.collection === TABLE_NO_COLLECTION ? otT("js.table.noCollection")
        : otT("js.table.inCollection", tableCollectionLabel(f.collection))
    });
  }
  if (f.candBy) chips.push({ key: "candBy", text: otT("js.table.candBy", f.candBy) });
  if (f.type) col("type", tableSelectText("type", f.type));
  if ((f.altlabels || "").trim()) col("altlabels", f.altlabels.trim());
  Object.keys(TABLE_TEXT_VALUE).forEach(k => { if ((f[k] || "").trim()) col(k, f[k].trim()); });
  return chips;
}

function clearTableChip(key) {
  ensureTableFilterState();
  const f = state.tblFilter;
  if (key === "period") {
    f.dateFrom = "";
    f.dateTo = "";
  } else if (TABLE_FILTER_KEYS.indexOf(key) >= 0 && key !== "q") {
    f[key] = "";
  }
  /* Une date incomplète n'est pas dans l'état : vider aussi les champs. */
  syncTableFilterInputs();
  applyTableFilter(true);
}

function paintTableFilterBar() {
  const bar = $("#panelTableFbar");
  if (!bar) return;
  const f = state.tblFilter || emptyTableFilter();
  const q = (f.q || "").trim();
  bar.hidden = !tableFilterActive();
  const lbl = $("#panelTableFbarL");
  if (lbl) lbl.textContent = q ? tableMsg("data-msg-filtered", "Filtré par « {0} »").replace("{0}", q) : "";
  const go = bar.querySelector('[data-act="tbl-search-all"]');
  if (go) go.hidden = !q;
  const chips = $("#panelTableChips");
  if (chips) {
    const remove = escapeHtml(otT("js.table.removeFilter"));
    chips.innerHTML = tableFilterChips(f).map(chip => '<span class="flat-chip"><span class="flat-chip-l">'
      + escapeHtml(chip.text) + '</span><button type="button" class="flat-chip-x" data-act="tbl-chip-clear" data-key="'
      + chip.key + '" title="' + remove + '" aria-label="' + remove + " : " + escapeHtml(chip.text) + '">×</button></span>').join("");
  }
  $$(TABLE_FILTER_FIELDS).forEach(el => {
    el.classList.toggle("is-set", el.getAttribute("data-tbl-filter") !== "dateField" && !!(el.value || "").trim());
  });
  paintTableMenuState(f);
}

/** Pastille du bouton Filtres (filtres du menu seulement) et date visée par la période. */
function paintTableMenuState(f) {
  const n = (tablePeriod(f) ? 1 : 0) + (f.candBy ? 1 : 0);
  const badge = $("#tblFiltersN");
  if (badge) {
    badge.textContent = String(n);
    badge.hidden = !n;
  }
  const btn = $("#tblFiltersBtn");
  if (btn) btn.classList.toggle("is-set", n > 0);
  const field = f.dateField === "modified" ? "modified" : "created";
  $$('#tblMenuFilters [data-act="tbl-date-field"]').forEach(b => {
    const on = b.getAttribute("data-field") === field;
    b.classList.toggle("on", on);
    b.setAttribute("aria-pressed", on ? "true" : "false");
  });
}

/** Vide les filtres du menu (période, auteur), sans toucher aux filtres des colonnes. */
function clearTableMenuFilters() {
  ensureTableFilterState();
  const f = state.tblFilter;
  f.dateFrom = "";
  f.dateTo = "";
  f.candBy = "";
  syncTableFilterInputs();
  applyTableFilter(true);
}

function applyTableFilter(now) {
  clearTimeout(tableFilterTimer);
  const run = () => {
    saveTableFilter();
    state.tblPage = 1;
    if (tableRowsCache.length) renderTablePage();
    else paintTableFilterBar();
    const wrap = $("#panelTable .flat-wrap");
    if (wrap) wrap.scrollTop = 0;
  };
  if (now) run();
  else tableFilterTimer = setTimeout(run, 140);
}

function setTableFilter(key, value, now) {
  ensureTableFilterState();
  if (key !== "dateField" && TABLE_FILTER_KEYS.indexOf(key) < 0) return;
  const next = key === "dateFrom" || key === "dateTo" ? tableDay(value) : (value || "");
  if (state.tblFilter[key] === next) return;
  state.tblFilter[key] = next;
  if (key === "dateField") paintTableMenuState(state.tblFilter);
  applyTableFilter(now);
}

function clearTableFilter() {
  const dateField = state.tblFilter && state.tblFilter.dateField;
  state.tblFilter = emptyTableFilter();
  if (dateField) state.tblFilter.dateField = dateField;
  syncTableFilterInputs();
  const input = $("#searchInput");
  if (input && state.view === "tableau") {
    input.value = "";
    const clear = $("#searchClear");
    if (clear) clear.hidden = true;
  }
  applyTableFilter(true);
}

/** En vue Tableau, le champ de recherche du haut filtre le tableau au lieu de lancer une recherche. */
function tableSearchMode() {
  return IS_CONSULT && state.view === "tableau" && !!$("#panelTable") && !state.draft;
}

function syncTableSearchMode() {
  const input = $("#searchInput");
  if (!input) return;
  const on = tableSearchMode();
  if (on === tableSearchWasOn) return;
  tableSearchWasOn = on;
  const field = $("#searchField");
  if (field) field.classList.toggle("is-table-filter", on);
  const clear = $("#searchClear");
  const go = $("#searchGo");
  if (go) {
    if (go._label == null) go._label = go.textContent;
    go.textContent = on ? tableMsg("data-msg-go", "Filtrer") : go._label;
  }
  if (on) {
    ensureTableFilterState();
    if (typeof closeSearchUi === "function") closeSearchUi();
    input.placeholder = tableMsg("data-msg-input", "Filtrer le tableau…");
    input.value = state.tblFilter.q || "";
  } else {
    const box = $("#searchBox");
    input.placeholder = (box && box.getAttribute("data-placeholder")) || "Rechercher…";
    if (!tableSearchHandoff) input.value = "";
  }
  tableSearchHandoff = false;
  if (clear) clear.hidden = !input.value;
}

/** Lance la vraie recherche (vue Recherche) avec le texte du filtre rapide. */
function searchAllFromTable() {
  const q = ((state.tblFilter && state.tblFilter.q) || "").trim();
  const input = $("#searchInput");
  if (!q || !input || typeof runSearch !== "function") return;
  input.value = q;
  tableSearchHandoff = true;
  runSearch();
}

function bindTableFilters() {
  bindTableFilterFields($("#panelTableFilters"));
  bindTableFilterFields($("#tblMenuFilters"));
  bindTableMenus();
}

function bindTableFilterFields(row) {
  if (!row || row._bound) return;
  row._bound = true;
  row.addEventListener("input", e => {
    const el = e.target.closest("[data-tbl-filter]");
    if (!el || el.tagName === "SELECT") return;
    setTableFilter(el.getAttribute("data-tbl-filter"), el.value, false);
  });
  row.addEventListener("change", e => {
    const el = e.target.closest("select[data-tbl-filter]");
    if (el) setTableFilter(el.getAttribute("data-tbl-filter"), el.value, true);
  });
  row.addEventListener("keydown", e => {
    e.stopPropagation();
    const el = e.target.closest("input[data-tbl-filter]");
    if (el && e.key === "Escape" && el.value) {
      el.value = "";
      setTableFilter(el.getAttribute("data-tbl-filter"), "", true);
    } else if (el && e.key === "Enter") {
      e.preventDefault();
      applyTableFilter(true);
    }
  });
  if (row.id === "panelTableFilters") row.addEventListener("click", e => e.stopPropagation());
}

/* Résultat filtré et trié, réutilisé tant que lignes, filtres, statuts et tri sont inchangés :
   un clic sur une ligne le redemandait plusieurs fois (≈ 110 ms chacune sur 13 000 concepts). */
const TABLE_COLLATOR = new Intl.Collator("fr", { numeric: true });
let tableRowsVersion = 0;
let tableFilteredCache = { key: null, rows: null, via: null };

function tableFilteredKey() {
  return JSON.stringify([
    tableRowsVersion, tableRowsMode(), state.tblSort, state.tblDir, state.tblFilter
  ]);
}

function filteredSortedTableRows() {
  ensureTableFilterState();
  const cacheKey = tableFilteredKey();
  if (tableFilteredCache.key === cacheKey) {
    tableViaOf = tableFilteredCache.via;
    return tableFilteredCache.rows;
  }
  const rows = computeFilteredSortedTableRows();
  tableFilteredCache = { key: cacheKey, rows: rows, via: tableViaOf };
  return rows;
}

function computeFilteredSortedTableRows() {
  const key = TABLE_SORT_KEY[state.tblSort] || "label";
  const dir = state.tblDir;
  const c = compiledTableFilter();
  tableViaOf = new Map();
  const val = (r) => {
    if (key === "_align") return r.alignments || 0;
    return r && r[key] != null ? String(r[key]) : "";
  };
  return tableDisplayRows().filter(row => tableRowMatchesFilter(row) && tableRowMatchesColumns(row, c)).sort((a, b) => {
    const va = val(a);
    const vb = val(b);
    if (typeof va === "number") return (va - vb) * dir;
    /* Les cellules vides vont en fin de liste, quel que soit le sens. */
    if (!va !== !vb) return va ? -1 : 1;
    return TABLE_COLLATOR.compare(va, vb) * dir;
  });
}

function tablePagerTokens(page, pages) {
  if (pages <= 1) return [];
  if (pages <= 7) {
    const all = [];
    for (let i = 1; i <= pages; i++) all.push(i);
    return all;
  }
  const tokens = [1];
  const from = Math.max(2, page - 1);
  const to = Math.min(pages - 1, page + 1);
  if (from > 2) tokens.push("…");
  for (let n = from; n <= to; n++) tokens.push(n);
  if (to < pages - 1) tokens.push("…");
  tokens.push(pages);
  return tokens;
}

function hideTablePager() {
  const pager = $("#panelTablePager");
  if (pager) {
    pager.hidden = true;
    pager.innerHTML = "";
  }
}

function paintTablePager(filteredTotal) {
  const pager = $("#panelTablePager");
  if (!pager) return;
  const pages = Math.max(1, Math.ceil(filteredTotal / tablePageSize()));
  if (!filteredTotal || pages <= 1) {
    hideTablePager();
    return;
  }
  const page = state.tblPage;
  let html = '<button type="button" class="st-pager-btn' + (page <= 1 ? " is-off" : "")
    + '" data-act="tbl-page-prev" title="' + otT("js.pagePrecedente") + '">‹</button>';
  tablePagerTokens(page, pages).forEach(tok => {
    if (tok === "…") {
      html += '<span class="st-pager-gap">…</span>';
      return;
    }
    html += '<button type="button" class="st-pager-n' + (tok === page ? " is-on" : "")
      + '" data-act="tbl-page" data-page="' + tok + '">' + tok + "</button>";
  });
  html += '<button type="button" class="st-pager-btn' + (page >= pages ? " is-off" : "")
    + '" data-act="tbl-page-next" title="' + otT("js.nextPage") + '">›</button>';
  pager.innerHTML = html;
  pager.hidden = false;
}

function updateTableCount(filteredTotal, allTotal) {
  const el = $("#panelTable .flat-count");
  if (!el) return;
  if (filteredTotal == null) {
    filteredTotal = $$("#panelTable tbody tr[data-id]").length;
    allTotal = filteredTotal;
  }
  if (!allTotal) {
    el.textContent = "";
    return;
  }
  const size = tablePageSize();
  const start = filteredTotal ? (state.tblPage - 1) * size + 1 : 0;
  const end = Math.min(state.tblPage * size, filteredTotal);
  let text = filteredTotal
    ? start.toLocaleString("fr-FR") + "–" + end.toLocaleString("fr-FR") + " sur " + filteredTotal.toLocaleString("fr-FR")
    : "0 ligne";
  if (filteredTotal !== allTotal) {
    text += " / " + allTotal.toLocaleString("fr-FR");
  }
  if (tableTruncated) text += otT("js.apercu2");
  el.textContent = text;
}

function tableColCount() {
  return Math.max(1, $$("#panelTable thead tr:first-child th").length);
}

function tableRowHtml(row) {
  const rawId = row && row.id ? String(row.id) : "";
  const id = escapeHtml(rawId);
  const status = TABLE_STATUS[row.status] ? row.status : "valide";
  const statusLabel = escapeHtml(row.statusLabel || "Normal");
  const c = compiledTableFilter();
  const conceptNeedles = [c.q, c.concept];
  const dash = '<span class="flat-nil">—</span>';
  const cell = (col, html, cls) => '<td class="col-' + col + (cls ? " " + cls : "") + '">' + (html || dash) + "</td>";
  const hl = (col, text, extra) => tableHl(text || "",
    [TABLE_QUICK_COLS[col] ? c.q : null, c[col]].concat(extra || []), !!TABLE_CODE_COLS[col]);
  let sub = "";
  if (row._form) {
    const msg = row._form === "hidden" ? tableMsg("data-msg-hidden-of", "caché · synonyme de")
      : tableMsg("data-msg-alt-of", "synonyme de");
    sub = '<span class="flat-via">' + escapeHtml(msg) + " <b>" + escapeHtml(row._pref || "") + "</b></span>";
  } else {
    const via = tableViaOf.get(rawId);
    if (via) {
      sub = '<span class="flat-via">→ ' + escapeHtml(tableMsg("data-msg-via", "synonyme")) + " : "
        + tableHl(via, conceptNeedles) + "</span>";
    }
  }
  const modified = row.modified
    ? hl("modified", row.modified) + (row.modifiedBy ? ' <span class="flat-sub">' + hl("modified", row.modifiedBy) + "</span>" : "")
    : "";
  const translations = row.translations
    ? escapeHtml(row.translations) + ' <span class="flat-sub' + (row.missingLangs ? " is-missing" : "") + '">'
      + (row.missingLangs
        ? escapeHtml(tableMsg("data-msg-missing", "manque : {0}")).replace("{0}", hl("translations", row.missingLangs))
        : escapeHtml(tableMsg("data-msg-complete", "complet")))
      + "</span>"
    : "";
  const alts = [];
  if (row.altLabels) alts.push(hl("altlabels", row.altLabels, [c.concept]));
  if (row.hiddenLabels) {
    alts.push('<span class="flat-sub">' + escapeHtml(tableMsg("data-msg-hidden", "caché")) + " : "
      + hl("altlabels", row.hiddenLabels, [c.concept]) + "</span>");
  }
  const candBy = escapeHtml(row.candidateBy || "");
  const candOn = escapeHtml(row.candidateOn || "");
  const cls = (status === "candidat" ? "is-candidate" : "")
    + (row._form ? " is-altrow" : "")
    + (state.conceptId && state.conceptId === rawId ? " is-active" : "");
  const check = (typeof canTreeSelect === "function" && !canTreeSelect())
    ? ""
    : '<td class="flat-check-c" data-act="sel-id" data-id="' + id + '"><span class="tn-check"></span></td>';
  return '<tr data-act="open" data-id="' + id + '" data-status="' + status
    + '" data-cand-by="' + candBy + '" data-cand-on="' + candOn
    + '" data-type="concept" class="' + cls.trim() + '">'
    + check
    + '<td class="flat-name"><span class="flat-text">' + tableHl(row.label || rawId, conceptNeedles) + "</span>" + sub + "</td>"
    + '<td class="col-status"><span class="st-pill st-' + status + '"><span class="st-dot st-'
    + status + '"></span>' + statusLabel + "</span></td>"
    + cell("id", hl("id", rawId), "flat-mono")
    + cell("collection", (row.collections || []).map(x => '<span class="flat-coll">' + escapeHtml(tableCollectionLabel(x))
      + "</span>").join(" "))
    + cell("modified", modified, "flat-date")
    + cell("translations", translations)
    + cell("altlabels", alts.join(" "))
    + cell("definition", hl("definition", row.definition), "flat-def")
    + cell("alignments", row.alignments ? hl("alignments", String(row.alignments)) : "", "flat-num")
    + cell("path", hl("path", row.path))
    + cell("notation", hl("notation", row.notation), "flat-mono")
    + cell("type", escapeHtml(row.type || "Concept"))
    + cell("created", hl("created", row.created), "flat-date")
    + cell("ark", hl("ark", row.ark), "flat-mono")
    + "</tr>";
}

function renderTablePage() {
  const body = $("#panelTable tbody");
  if (!body || !tableRowsCache.length) return;
  const filtered = filteredSortedTableRows();
  const size = tablePageSize();
  const pages = Math.max(1, Math.ceil(filtered.length / size));
  if (state.tblPage > pages) state.tblPage = pages;
  if (state.tblPage < 1) state.tblPage = 1;
  const start = (state.tblPage - 1) * size;
  const pageRows = filtered.slice(start, start + size);
  if (!filtered.length) {
    const cols = String(tableColCount());
    body.innerHTML = '<tr class="flat-empty-row" data-empty="1"><td colspan="' + cols + '">'
      + otT("js.noConceptMatchesFilters") + "</td></tr>";
  } else {
    body.innerHTML = pageRows.map(tableRowHtml).join("");
    state.selected.forEach(selId => paintSelectedId(selId, true));
  }
  paintTableSortHeaders();
  applyTableCols();
  updateTableCount(filtered.length, tableDisplayRows().length);
  paintTablePager(filtered.length);
  paintTableFilterBar();
}

/* ---------- Export de la vue ----------
 * Toutes les lignes filtrées (pas seulement la page), dans l'ordre du tri, avec les colonnes affichées.
 * Distinct des exports SKOS / CSV du thésaurus, qui seuls peuvent être réimportés. */
const TABLE_EXPORT_VALUE = {
  concept: r => {
    const label = r.label || r.id || "";
    if (!r._form) return label;
    const of = r._form === "hidden" ? tableMsg("data-msg-hidden-of", "caché · synonyme de") : tableMsg("data-msg-alt-of", "synonyme de");
    return label + " (" + of + " " + (r._pref || "") + ")";
  },
  status: r => r.statusLabel || "Normal",
  id: r => r.id,
  collection: r => r.collectionLabels,
  modified: r => (r.modified ? r.modified + (r.modifiedBy ? " " + r.modifiedBy : "") : ""),
  translations: r => {
    if (!r.translations) return "";
    const detail = r.missingLangs ? tableMsg("data-msg-missing", "manque : {0}").replace("{0}", r.missingLangs)
      : tableMsg("data-msg-complete", "complet");
    return r.translations + " (" + detail + ")";
  },
  altlabels: r => [r.altLabels, r.hiddenLabels ? tableMsg("data-msg-hidden", "caché") + " : " + r.hiddenLabels : ""]
    .filter(Boolean).join(TABLE_ALT_SEP),
  definition: r => r.definition,
  alignments: r => r.alignments || "",
  path: r => r.path,
  notation: r => r.notation,
  type: r => r.type || "Concept",
  created: r => r.created,
  ark: r => r.ark
};

function tableCsvCell(value) {
  let t = String(value == null ? "" : value);
  if (/^[=+\-@\t\r]/.test(t)) t = "'" + t; // pas de formule interprétée par le tableur
  return /[;"\r\n]/.test(t) ? '"' + t.replace(/"/g, '""') + '"' : t;
}

/** Colonnes affichées, dans l'ordre de l'en-tête : {@code [{ col, label }]}. */
function tableVisibleCols() {
  return $$("#panelTable .flat-th").map(th => {
    const label = th.querySelector(".flat-th-l");
    return { col: th.getAttribute("data-col"), label: label ? label.textContent.trim() : "" };
  }).filter(c => c.col === "concept" || state.tblCols.has(c.col));
}

/** CSV lisible par un tableur : BOM UTF-8, « ; », fins de ligne Windows. */
function tableCsv(cols, rows) {
  const lines = [cols.map(c => tableCsvCell(c.label)).join(";")];
  rows.forEach(r => lines.push(cols.map(c => tableCsvCell(TABLE_EXPORT_VALUE[c.col](r))).join(";")));
  return "\uFEFF" + lines.join("\r\n") + "\r\n";
}

function exportTableView() {
  const rows = tableRowsCache.length ? filteredSortedTableRows() : [];
  if (!rows.length) {
    toast(otT("js.table.exportEmpty"), { error: true });
    return;
  }
  const url = URL.createObjectURL(new Blob([tableCsv(tableVisibleCols(), rows)], { type: "text/csv;charset=utf-8" }));
  const a = document.createElement("a");
  a.href = url;
  a.download = "tableau-" + thesaurusId() + "-" + new Date().toISOString().slice(0, 10) + ".csv";
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  const count = rows.length.toLocaleString(document.documentElement.lang || "fr");
  toast(otT(tableTruncated ? "js.table.exportTruncated" : "js.table.exportDone", count), { error: tableTruncated });
}

function goToTablePage(page) {
  const filtered = tableRowsCache.length ? filteredSortedTableRows() : [];
  const pages = Math.max(1, Math.ceil(filtered.length / tablePageSize()));
  const next = Math.min(pages, Math.max(1, Number(page) || 1));
  if (next === state.tblPage && $$("#panelTable tbody tr[data-id]").length) {
    paintTablePager(filtered.length);
    return;
  }
  state.tblPage = next;
  renderTablePage();
  const wrap = $("#panelTable .flat-wrap");
  if (wrap) wrap.scrollTop = 0;
}

function revealTableConcept(id) {
  if (!id || !tableRowsCache.length) return;
  const rows = filteredSortedTableRows();
  const idx = rows.findIndex(row => row.id === id);
  if (idx < 0) return;
  const page = Math.floor(idx / tablePageSize()) + 1;
  if (page !== state.tblPage) {
    state.tblPage = page;
    renderTablePage();
  }
}

function setTableLoading(on) {
  const panel = $("#panelTable");
  const load = $("#panelTableLoading");
  if (panel) {
    panel.classList.toggle("is-loading", !!on);
    if (on) panel.setAttribute("aria-busy", "true");
    else panel.removeAttribute("aria-busy");
  }
  if (load) load.hidden = !on;
}

function setTableMessage(msg) {
  setTableLoading(false);
  tableRowsCache = [];
  tableRowsVersion++;
  tableLabelRows = null;
  hideTablePager();
  const body = $("#panelTable tbody");
  if (!body) return;
  body.innerHTML = '<tr class="flat-empty-row" data-empty="1"><td colspan="' + tableColCount() + '">'
    + escapeHtml(msg) + "</td></tr>";
  updateTableCount(0, 0);
}

function renderTableRows(rows, collections) {
  setTableLoading(false);
  tableRowsCache = Array.isArray(rows) ? rows.slice() : [];
  tableCollections = Array.isArray(collections) ? collections : [];
  const labelOf = new Map(tableCollections.map(c => [c.id, c.label]));
  tableRowsCache.forEach(r => {
    r.collectionLabels = (r.collections || []).map(id => labelOf.get(id) || id).join(TABLE_ALT_SEP);
  });
  tableRowsVersion++;
  tableLabelRows = null;
  state.tblPage = 1;
  paintTableRowsMode();
  ensureTableFilterState();
  bindTableFilters();
  fillTableFilterSelects();
  syncTableFilterInputs();
  if (!tableRowsCache.length) {
    setTableMessage(otT("js.aucunConceptAfficherDansCetteLangue"));
    return;
  }
  renderTablePage();
  if (state.conceptId) highlightConcept(state.conceptId);
}

function invalidateTableRows() {
  tableRowsState = { key: "", loading: false };
  tableRowsCache = [];
  tableRowsVersion++;
  tableLabelRows = null;
  tableTruncated = false;
  state.tblPage = 1;
}

function tableCacheMatches() {
  return tableRowsState.key === tableCacheKey();
}
function ensureTableRows() {
  if (!$("#panelTable tbody")) return;
  const key = tableCacheKey();
  if (tableRowsState.key === key) return;
  loadTableRows();
}

function loadTableRows() {
  const theso = thesaurusId();
  const lang = thesaurusLang();
  const key = theso + "|" + lang;
  if (!theso) {
    tableRowsState = { key: key, loading: false };
    setTableMessage(otT("js.aucunThesaurusSelectionne"));
    return;
  }
  tableRowsState = { key: key, loading: true };
  setTableLoading(true);
  const ctx = document.body.getAttribute("data-ctx") || "";
  const params = new URLSearchParams({ thesaurusId: theso, lang: lang });
  fetch(ctx + "/api/table-rows?" + params.toString(), {
    headers: { Accept: "application/json" }
  }).then(res => {
    if (!res.ok) throw new Error("http");
    return res.json();
  }).then(data => {
    if (tableCacheKey() !== key) return;
    tableRowsState.loading = false;
    tableRowsState.key = key;
    tableTruncated = !!(data && data.truncated);
    const rows = data && Array.isArray(data.rows) ? data.rows : [];
    renderTableRows(rows, data && data.collections);
  }).catch(() => {
    if (tableCacheKey() !== key) return;
    tableRowsState = { key: "", loading: false };
    tableTruncated = false;
    setTableMessage(otT("js.impossibleChargerTableau"));
  });
}
