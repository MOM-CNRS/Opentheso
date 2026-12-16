/**
 * OpenTheso — noyau partagé (DOM, état, thésaurus).
 */
"use strict";

function $(s, r) {
  return (r || document).querySelector(s);
}

function $$(s, r) {
  return Array.from((r || document).querySelectorAll(s));
}

function norm(s) {
  return (s || "").toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "");
}

var SCREEN = document.body.getAttribute("data-page") || "consultation";
var IS_CONSULT = SCREEN === "consultation";
var PAGE = 12;
var SIDE = {
  arbo: "panelTree", tableau: "panelTable", hyper: "panelTree",
  collection: "panelCollection", recherche: "panelResults"
};
var VIEW_LABEL = {
  arbo: otT("js.view.arbo"), tableau: otT("js.view.tableau"), hyper: otT("js.view.hyper"),
  collection: otT("js.view.collection"), recherche: otT("js.view.recherche")
};
var GROUPS = {
  actif: ["valide", "insere"],
  candidat: ["candidat"],
  inactif: ["rejete", "deprecie"]
};
var TREE_STATUS_ALL = ["valide", "insere", "candidat", "rejete", "deprecie"];
var TREE_STATUS_DEFAULT = ["valide", "insere", "deprecie"];
var TREE_STATUS_GUEST_DEFAULT = ["valide", "insere", "deprecie"];
var TABLE_COL_ALL = ["status", "id", "collection", "modified", "translations", "altlabels", "definition", "alignments", "path", "notation", "type", "created", "ark"];
var TABLE_COL_DEFAULT = ["status", "id", "modified", "translations"];

function isTreeLoggedIn() {
  return document.body.getAttribute("data-logged-in") === "1";
}

function canTreeSelect() {
  return document.body.getAttribute("data-tree-select") === "1";
}

function readTreeStatusPref() {
  try {
    const raw = JSON.parse(document.body.getAttribute("data-tree-status") || "");
    const list = raw && Array.isArray(raw.selected) ? raw.selected
      : (Array.isArray(raw) ? raw : null);
    if (!list) {
      return isTreeLoggedIn() ? TREE_STATUS_DEFAULT.slice() : TREE_STATUS_GUEST_DEFAULT.slice();
    }
    const filtered = list.filter((s) => TREE_STATUS_ALL.indexOf(s) >= 0);
    if (!isTreeLoggedIn()) {
      return filtered.filter((s) => s !== "candidat");
    }
    // Connecté : la préférence est appliquée telle quelle (réglages Concepts, Candidats, Tout).
    return filtered;
  } catch (e) {
    return isTreeLoggedIn() ? TREE_STATUS_DEFAULT.slice() : TREE_STATUS_GUEST_DEFAULT.slice();
  }
}

function readTableColPref() {
  try {
    const raw = JSON.parse(document.body.getAttribute("data-table-cols") || "");
    const list = raw && Array.isArray(raw.selected) ? raw.selected
      : (Array.isArray(raw) ? raw : null);
    if (!list) return TABLE_COL_DEFAULT.slice();
    return list.filter((s) => TABLE_COL_ALL.indexOf(s) >= 0);
  } catch (e) {
    return TABLE_COL_DEFAULT.slice();
  }
}

function treeSortMode() {
  const el = $("#previewTreeSortState") || $("#voSortRow");
  return (el && el.getAttribute("data-tree-sort") === "nota") ? "nota" : "alpha";
}

var state = {
  view: "arbo",
  home: true,
  conceptId: null,
  draft: false,
  conceptDraft: false,
  facetDraft: false,
  collectionDraft: false,
  committed: "",
  selected: new Set(),
  subtreeSize: new Map(),
  subtreeSizePending: new Map(),
  selectedAllThesaurus: false,
  statusMemberList: [],
  statusMemberKey: "",
  statusMemberReq: 0,
  statusSet: new Set(readTreeStatusPref()),
  candBy: "",
  candFrom: "",
  candTo: "",
  sort: treeSortMode(),
  acIdx: -1,
  resultLimit: PAGE,
  tblSort: "concept",
  tblDir: 1,
  tblPage: 1,
  tblPageSize: 50,
  tblCols: new Set(readTableColPref()),
  colId: null,
  colSort: treeSortMode(),
  showPath: true,
  highlight: true,
  density: "regular",
  searchMode: "FULL_TEXT",
  searchNote: false,
  searchStartWithQuery: "",
  searchHits: [],
  searchTotal: 0,
  searchTitle: "",
  searchKind: "",
  moveTarget: null,
  xferTarget: null,
  xferParent: null,
  graphFront: true,
  graphSearch: false,
  graphKind: "",
  pendingOpenId: "",
  pendingOpenAt: 0
};

function toast(msg, opts) {
  const el = $("#appToast");
  if (!el) return;
  const text = el.querySelector(".app-toast-txt") || el;
  const soft = !!(opts && opts.soft);
  const error = !!(opts && opts.error);
  const href = opts && opts.href ? String(opts.href) : "";
  el.classList.toggle("is-soft", soft);
  el.classList.toggle("is-error", error);
  el.classList.toggle("has-link", !!href);
  const ico = el.querySelector(".app-toast-ico path");
  if (ico) {
    ico.setAttribute("d", error ? "M18 6 6 18M6 6l12 12" : "M20 6 9 17l-5-5");
  }
  text.textContent = msg;
  let link = el.querySelector(".app-toast-link");
  if (!link) {
    link = document.createElement("a");
    link.className = "app-toast-link";
    el.appendChild(link);
  }
  if (href) {
    link.hidden = false;
    link.href = href;
    link.textContent = (opts && opts.hrefLabel) || otT("js.telecharger");
  } else {
    link.hidden = true;
    link.removeAttribute("href");
  }
  el.hidden = false;
  clearTimeout(toast._t);
  toast._t = setTimeout(() => {
    el.hidden = true;
    el.classList.remove("is-soft", "is-error", "has-link");
    if (link) link.hidden = true;
  }, href ? 12000 : soft ? 2200 : error ? 3600 : 2600);
}
window.toast = toast;

function prefersReducedMotion() {
  return !!(window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches);
}

function replayAnim(el, cls) {
  if (!el || !cls || prefersReducedMotion()) return;
  el.classList.remove(cls);
  void el.offsetWidth;
  el.classList.add(cls);
}

function showPanel(sel, id) {
  $$(sel).forEach((el) => {
    const on = el.id === id;
    const was = el.classList.contains("is-on");
    el.classList.toggle("is-on", on);
    if (!on || was) return;
    if (el.id !== "viewHyper" && !el.classList.contains("hyper")) {
      replayAnim(el, "is-nav-in");
    }
    if (sel.indexOf("view-panel") >= 0) {
      const view = document.getElementById("previewView");
      if (!view) return;
      if (prefersReducedMotion() || typeof view.scrollTo !== "function") view.scrollTop = 0;
      else view.scrollTo({ top: 0, behavior: "smooth" });
    }
  });
}

function treePanel() {
  return document.getElementById("previewTree")
      || document.getElementById("previewTreeForm:previewTree");
}

function treeMeta() {
  return document.getElementById("previewTreeMeta") || treePanel();
}

function pickerExportMeta() {
  const el = document.getElementById("tpExportMeta");
  if (!el || el.getAttribute("data-active") !== "1") return null;
  return el;
}

function thesaurusTitle() {
  const picker = pickerExportMeta();
  if (picker) return picker.getAttribute("data-thesaurus-title") || "";
  const el = treeMeta();
  return (el && el.getAttribute("data-thesaurus-title")) || "";
}

function thesaurusId() {
  const picker = pickerExportMeta();
  if (picker) return picker.getAttribute("data-thesaurus-id") || "";
  const el = treeMeta();
  return (el && el.getAttribute("data-thesaurus-id")) || "";
}

function thesaurusConceptCount() {
  const picker = pickerExportMeta();
  if (picker) {
    const n = Number(picker.getAttribute("data-concept-count"));
    return Number.isFinite(n) && n > 0 ? n : 0;
  }
  const el = treeMeta();
  const n = Number(el && el.getAttribute("data-concept-count"));
  return Number.isFinite(n) && n > 0 ? n : 0;
}

function thesaurusLang() {
  const sel = document.getElementById("termLang");
  if (sel && sel.value) return sel.value;
  const el = treeMeta();
  return (el && el.getAttribute("data-lang")) || "fr";
}

function csrfToken() {
  const el = document.getElementById("previewExportCsrf")
    || document.querySelector("input[name='csrfToken']");
  return (el && el.value) || "";
}

function clickPreviewJsf(buttonId, fields) {
  if (fields) {
    Object.keys(fields).forEach((id) => {
      const el = document.getElementById(id);
      if (el) el.value = fields[id];
    });
  }
  const btn = document.getElementById(buttonId);
  if (!btn) return;
  window.setTimeout(() => btn.click(), 0);
}

function liftLabelConfirm(dlg, open) {
  if (!dlg || dlg.id !== "labelSaveConfirm" || typeof dlg.showPopover !== "function") return;
  if (open) {
    if (!dlg.hasAttribute("popover")) dlg.setAttribute("popover", "manual");
    if (!dlg.matches(":popover-open")) dlg.showPopover();
    return;
  }
  if (dlg.matches(":popover-open")) dlg.hidePopover();
}

function hideConfirm(id) {
  const dlg = $(id);
  if (!dlg || dlg.hidden) return false;
  liftLabelConfirm(dlg, false);
  dlg.hidden = true;
  return true;
}

function showConfirm(id) {
  const dlg = $(id);
  if (!dlg) return;
  dlg.hidden = false;
  liftLabelConfirm(dlg, true);
  const cancel = dlg.querySelector(".confirm-cancel");
  if (cancel) cancel.focus();
}

function escapeHtml(value) {
  return String(value == null ? "" : value)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

/* Texte brut en HTML sûr : les adresses http(s) du texte deviennent des liens (ponctuation finale exclue). */
function linkifyText(value) {
  const text = String(value == null ? "" : value);
  let html = "";
  let last = 0;
  const pattern = /https?:\/\/[^\s<>"']+/gi;
  let match;
  while ((match = pattern.exec(text)) !== null) {
    let address = match[0];
    for (;;) {
      const c = address.charAt(address.length - 1);
      const opens = address.split("(").length - 1;
      const closes = address.split(")").length - 1;
      if (address && (".,;:!?»]}".indexOf(c) >= 0 || (c === ")" && opens < closes))) {
        address = address.slice(0, -1);
      } else {
        break;
      }
    }
    html += escapeHtml(text.slice(last, match.index))
      + '<a href="' + escapeHtml(address) + '" target="_blank" rel="noopener noreferrer">' + escapeHtml(address) + "</a>";
    last = match.index + address.length;
    pattern.lastIndex = last;
  }
  return html + escapeHtml(text.slice(last));
}

/* Source d'une note : « Source : … » sous le texte, ses adresses web en liens. */
function noteSourceHtml(source) {
  const text = String(source == null ? "" : source).trim();
  if (!text) return "";
  const body = linkifyText(text);
  return '<span class="note-src"><span class="note-src-l">' + escapeHtml(otT("js.noteSourceLabel")) + "</span> "
    + body + "</span>";
}

window.OT = {
  $, $$, norm, SCREEN, IS_CONSULT, PAGE, SIDE, VIEW_LABEL, GROUPS, TREE_STATUS_DEFAULT, state,
  toast, showPanel, treePanel, treeMeta, thesaurusId, thesaurusLang,
  thesaurusTitle, thesaurusConceptCount, csrfToken, clickPreviewJsf,
  hideConfirm, showConfirm, escapeHtml
};
