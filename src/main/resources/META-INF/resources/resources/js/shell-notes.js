/** Fiche — notes, texte riche et alignements. */
var cvNoteState = { notes: [], tabs: [], lang: "", compare: false, typeOpen: false };

function cvNoteRoot() {
  if (cvNoteState.root && cvNoteState.root.isConnected) return cvNoteState.root;
  return document.getElementById("cvNoteEditor");
}

function cvNoteEl(name) {
  const root = cvNoteRoot();
  if (!root) return null;
  if (name === "editor") return root;
  const byData = root.querySelector("[data-cv='" + name + "']");
  if (byData) return byData;
  const ids = {
    tabs: "cvNoteTabs",
    btn: "cvNoteBtn",
    menu: "cvNoteMenu",
    cmp: "cvNoteCmp",
    body: "cvNoteBody",
    seed: "cvNoteSeed",
    types: "cvNoteTypeOpts",
    langs: "cvNoteLangOpts",
    payload: "cvNotePayload",
    pick: "cvNotePick"
  };
  const id = ids[name];
  return id ? root.querySelector("#" + id) : null;
}

function focusNoteEditor(node) {
  const editor = node && node.closest && node.closest("#cvNoteEditor, #collNoteEditor");
  if (!editor) return null;
  if (cvNoteState.bound !== editor) seedConceptNotesFromHidden(editor);
  else cvNoteState.root = editor;
  return editor;
}

function cvNoteTypes() {
  const box = cvNoteEl("types");
  return (box ? [...box.querySelectorAll("[data-code]")] : []).map((el) => ({
    code: el.getAttribute("data-code") || "",
    label: el.getAttribute("data-label") || el.getAttribute("data-code") || ""
  })).filter((item) => item.code);
}

function cvNoteLangs() {
  const box = cvNoteEl("langs");
  return (box ? [...box.querySelectorAll("[data-code]")] : []).map((el) => ({
    code: el.getAttribute("data-code") || "",
    name: el.getAttribute("data-name") || el.getAttribute("data-code") || "",
    flag: el.getAttribute("data-flag") || ""
  })).filter((item) => item.code);
}

function cvNoteWorkLang() {
  const editor = cvNoteEl("editor");
  const langs = cvNoteLangs();
  return (editor && editor.getAttribute("data-work-lang")) || (langs[0] && langs[0].code) || "fr";
}

function cvNoteMeta(code) {
  const langs = cvNoteLangs();
  return langs.find((item) => String(item.code).toLowerCase() === String(code || "").toLowerCase())
    || { code: code || "", name: code || "", flag: "" };
}

function cvNoteLangMark(meta, lang) {
  if (meta.flag && meta.flag !== "🏳️") {
    return '<span class="tr-flag">' + meta.flag + "</span>";
  }
  return '<span class="tr-code">' + escapeHtml(lang) + "</span>";
}

function cvNoteNorm(code) {
  return String(code || "").trim().toLowerCase();
}

function cvNoteFilled(note) {
  return !!(note && String(note.value || "").trim());
}

function cvNoteTabs() {
  const work = cvNoteNorm(cvNoteWorkLang());
  const seen = {};
  const tabs = [];
  function add(code) {
    const key = cvNoteNorm(code);
    if (!key || seen[key]) return;
    seen[key] = true;
    tabs.push(code);
  }
  add(work);
  cvNoteState.notes.forEach((note) => add(note.lang));
  (cvNoteState.tabs || []).forEach((code) => add(code));
  return tabs;
}

function cvNoteOfLang(lang) {
  const key = cvNoteNorm(lang);
  return cvNoteState.notes
    .map((note, index) => ({ note: note, index: index }))
    .filter((item) => cvNoteNorm(item.note.lang) === key);
}

function cvNoteUsedTypes(lang, exceptIndex) {
  const used = {};
  cvNoteOfLang(lang).forEach((item) => {
    if (item.index === exceptIndex) return;
    if (item.note.type) used[item.note.type] = true;
  });
  return used;
}

function firstFreeConceptNoteType(lang) {
  const used = cvNoteUsedTypes(lang, -1);
  const types = cvNoteTypes();
  return types.find((type) => !used[type.code]) || null;
}

function closeConceptNoteLang() {
  const btn = cvNoteEl("btn");
  if (!btn || !btn.classList.contains("is-open")) return false;
  btn.classList.remove("is-open");
  btn.setAttribute("aria-expanded", "false");
  return true;
}

function setConceptNoteLangOpen(open) {
  const btn = cvNoteEl("btn");
  if (!btn) return;
  btn.classList.toggle("is-open", !!open);
  btn.setAttribute("aria-expanded", open ? "true" : "false");
}

function closeConceptNoteTypeMenu() {
  if (!cvNoteState.typeOpen) return false;
  cvNoteState.typeOpen = false;
  const root = cvNoteRoot();
  const menu = root && root.querySelector("#cvNoteTypeMenu");
  if (menu) menu.remove();
  return true;
}

function syncConceptNoteHidden() {
  const el = cvNoteEl("payload") || jsField("cvNotePayload");
  if (!el) return;
  const lines = cvNoteState.notes.filter(cvNoteFilled).map((note) => {
    return [note.type || "", note.lang || "", encodeURIComponent(note.value || ""), encodeURIComponent(note.source || "")].join("\t");
  });
  el.value = lines.length ? lines.join("\n") : "\t\t\t";
}

function seedConceptNotesFromHidden(editor) {
  editor = editor && editor.nodeType === 1 ? editor : document.getElementById("cvNoteEditor");
  if (!editor) return;
  if (cvNoteState.bound === editor) return;
  const work = (editor.getAttribute("data-work-lang") || "").trim() || "fr";
  cvNoteState = { notes: [], tabs: [], lang: work, compare: false, typeOpen: false, bound: editor, root: editor };
  const seed = cvNoteEl("seed");
  (seed ? [...seed.querySelectorAll("[data-lang]")] : []).forEach((el) => {
    const type = (el.getAttribute("data-type") || "").trim();
    const lang = (el.getAttribute("data-lang") || "").trim();
    if (!type || !lang) return;
    cvNoteState.notes.push({
      type: type,
      lang: lang,
      value: el.getAttribute("data-value") || "",
      source: el.getAttribute("data-source") || ""
    });
  });
  const tabs = cvNoteTabs();
  if (!tabs.some((code) => cvNoteNorm(code) === cvNoteNorm(cvNoteState.lang)) && tabs[0]) {
    cvNoteState.lang = tabs[0];
  }
  syncConceptNoteHidden();
  paintConceptNotes();
}

function setConceptNoteLang(code) {
  if (!code) return;
  cvNoteState.lang = code;
  cvNoteState.typeOpen = false;
  closeConceptNoteLang();
  paintConceptNotes();
}

function addConceptNoteLang(code) {
  if (!code) return;
  if (!trLangAlready(cvNoteState.tabs.concat(cvNoteTabs()), code)) {
    cvNoteState.tabs.push(code);
  }
  cvNoteState.lang = code;
  cvNoteState.typeOpen = false;
  closeConceptNoteLang();
  syncConceptNoteHidden();
  paintConceptNotes();
}

function toggleConceptNoteCompare() {
  cvNoteState.compare = !cvNoteState.compare;
  cvNoteState.typeOpen = false;
  paintConceptNotes();
}

function addConceptNote() {
  const lang = cvNoteState.lang || cvNoteWorkLang();
  const free = cvNoteTypes().filter((type) => !cvNoteUsedTypes(lang, -1)[type.code]);
  if (!free.length) return;
  if (free.length === 1) {
    addConceptNoteType(free[0].code);
    return;
  }
  cvNoteState.typeOpen = !cvNoteState.typeOpen;
  paintConceptNotes();
}

function addConceptNoteType(type) {
  const lang = cvNoteState.lang || cvNoteWorkLang();
  if (!type || cvNoteUsedTypes(lang, -1)[type]) {
    cvNoteState.typeOpen = false;
    paintConceptNotes();
    return;
  }
  cvNoteState.notes.push({ type: type, lang: lang, value: "", source: "" });
  cvNoteState.typeOpen = false;
  syncConceptNoteHidden();
  paintConceptNotes();
  requestAnimationFrame(() => {
    const root = cvNoteRoot();
    const input = root && root.querySelector('[data-cv-note="value"][data-index="' + (cvNoteState.notes.length - 1) + '"]');
    if (input) input.focus();
  });
}

function removeConceptNote(index) {
  cvNoteState.notes.splice(index, 1);
  cvNoteState.typeOpen = false;
  syncConceptNoteHidden();
  paintConceptNotes();
}

function setConceptNoteField(index, field, value) {
  const note = cvNoteState.notes[index];
  if (!note || !field) return;
  if (field === "type") {
    const used = cvNoteUsedTypes(note.lang, index);
    if (used[value]) return;
  }
  note[field] = value;
  syncConceptNoteHidden();
  if (field === "type") paintConceptNotes();
}

function cvNoteCompareLang() {
  const current = cvNoteNorm(cvNoteState.lang);
  const work = cvNoteNorm(cvNoteWorkLang());
  if (current !== work) return cvNoteWorkLang();
  const tabs = cvNoteTabs();
  return tabs.find((code) => cvNoteNorm(code) !== current) || "";
}

function paintNoteColHead(lang) {
  const meta = cvNoteMeta(lang);
  return '<div class="note-ed-colh">'
    + cvNoteLangMark(meta, lang)
    + '<span>' + escapeHtml(meta.name || lang) + "</span>"
    + '<span class="te-code">' + escapeHtml(lang) + "</span>"
    + "</div>";
}

function paintNoteGhost(typeCode) {
  const type = cvNoteTypes().find((item) => item.code === typeCode);
  const label = (type && type.label) || typeCode || "";
  return '<div class="note-ghost"><span class="note-ghost-t">' + escapeHtml(label) + "</span></div>";
}

function paintConceptNoteAdd(lang) {
  const editor = cvNoteEl("editor");
  const add = (editor && editor.getAttribute("data-add")) || "";
  const free = cvNoteTypes().filter((type) => !cvNoteUsedTypes(lang, -1)[type.code]);
  if (!free.length) return "";
  const menu = cvNoteState.typeOpen
    ? '<div class="note-menu" id="cvNoteTypeMenu">'
      + free.map((type) => '<button type="button" data-act="cv-note-add-type" data-type="'
        + escapeHtml(type.code) + '">' + escapeHtml(type.label) + "</button>").join("")
      + "</div>"
    : "";
  return '<div class="note-menu-w">'
    + '<button type="button" class="note-ed-add" data-act="cv-note-add">' + escapeHtml(add) + "</button>"
    + menu
    + "</div>";
}

var RICH_TAGS = { A: 1, B: 1, STRONG: 1, I: 1, EM: 1, U: 1, S: 1, STRIKE: 1, SUP: 1, SUB: 1, BR: 1, P: 1, SPAN: 1, DIV: 1, UL: 1, OL: 1, LI: 1, SMALL: 1 };
var RICH_STYLE = { color: 1, "background-color": 1, "font-weight": 1, "font-style": 1, "font-size": 1, "text-decoration": 1, "text-align": 1 };

function formatRichHtml(value) {
  let source = String(value == null ? "" : value);
  if (!source.trim()) return "";
  if (source.indexOf("<") < 0 && source.indexOf("&lt;") >= 0) {
    source = source.replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, "\"").replace(/&#39;/g, "'").replace(/&amp;/g, "&");
  }
  if (source.indexOf("<") < 0) source = source.replace(/\r\n/g, "\n").replace(/\n/g, "<br>");
  const doc = new DOMParser().parseFromString(source, "text/html");
  ["script", "style", "iframe", "object", "embed", "link", "meta"].forEach((tag) => {
    doc.querySelectorAll(tag).forEach((node) => node.remove());
  });
  sanitizeRichNode(doc.body);
  return doc.body.innerHTML;
}

function sanitizeRichNode(node) {
  let child = node.firstChild;
  while (child) {
    const next = child.nextSibling;
    if (child.nodeType !== 1) {
      if (child.nodeType !== 3) child.remove();
      child = next;
      continue;
    }
    if (!RICH_TAGS[child.tagName]) {
      const first = child.firstChild;
      while (child.firstChild) node.insertBefore(child.firstChild, child);
      child.remove();
      child = first || next;
      continue;
    }
    Array.from(child.attributes).forEach((attr) => {
      const name = attr.name.toLowerCase();
      if (child.tagName === "A" && (name === "href" || name === "title")) return;
      if (name === "style" && (child.tagName === "SPAN" || child.tagName === "P" || child.tagName === "DIV")) return;
      child.removeAttribute(attr.name);
    });
    if (child.tagName === "A") {
      const href = child.getAttribute("href") || "";
      if (!/^(https?:|mailto:)/i.test(href) || /\s/.test(href)) child.removeAttribute("href");
      else {
        child.setAttribute("rel", "noopener noreferrer");
        child.setAttribute("target", "_blank");
      }
    }
    if (child.hasAttribute("style")) {
      const safe = String(child.getAttribute("style") || "").split(";").map((part) => {
        const bits = part.split(":");
        if (bits.length < 2) return "";
        const prop = bits.shift().trim().toLowerCase();
        const cssValue = bits.join(":").trim();
        if (!RICH_STYLE[prop] || /url|expression|javascript|@|!|\\|<|>/i.test(cssValue)) return "";
        return prop + ": " + cssValue;
      }).filter(Boolean).join("; ");
      if (safe) child.setAttribute("style", safe);
      else child.removeAttribute("style");
    }
    sanitizeRichNode(child);
    child = next;
  }
}

function paintConceptNoteCard(item, editable) {
  const editor = cvNoteEl("editor");
  const remove = (editor && editor.getAttribute("data-remove")) || "";
  const textPh = (editor && editor.getAttribute("data-text-ph")) || "";
  const sourcePh = (editor && editor.getAttribute("data-source-ph")) || "";
  const note = item.note;
  const dir = trTextDir(note.lang);
  const used = cvNoteUsedTypes(note.lang, item.index);
  const typeOpts = cvNoteTypes()
    .filter((type) => type.code === note.type || !used[type.code])
    .map((type) => '<option value="' + escapeHtml(type.code) + '"' + (type.code === note.type ? " selected" : "") + ">"
      + escapeHtml(type.label) + "</option>").join("");
  const typeLabel = (cvNoteTypes().find((type) => type.code === note.type) || { label: note.type }).label;
  if (!editable) {
    const empty = !cvNoteFilled(note);
    return '<div class="note-ref' + (empty ? " is-empty" : "") + '">'
      + '<div class="note-c-h"><span class="note-c-type-lbl">' + escapeHtml(typeLabel) + "</span></div>"
      + (empty
        ? ""
        : '<div class="cv-def cv-html" lang="' + escapeHtml(note.lang) + '" dir="' + dir + '">' + formatRichHtml(note.value) + "</div>"
          + (note.source ? '<span class="note-src">' + escapeHtml(note.source) + "</span>" : ""))
      + "</div>";
  }
  return '<div class="note-c">'
    + '<div class="note-c-h">'
    + '<select class="note-c-type" data-cv-note="type" data-index="' + item.index + '" aria-label="Type">'
    + typeOpts + "</select>"
    + '<input type="text" class="note-c-src" data-cv-note="source" data-index="' + item.index
    + '" value="' + escapeHtml(note.source || "") + '" placeholder="' + escapeHtml(sourcePh) + '" autocomplete="off"/>'
    + '<button type="button" class="note-ed-x" data-act="cv-note-remove" data-index="' + item.index
    + '" title="' + escapeHtml(remove) + '" aria-label="' + escapeHtml(remove) + '">×</button>'
    + "</div>"
    + '<textarea class="disc-input" id="cvNoteVal-' + item.index + '" data-cv-note="value" data-index="' + item.index
    + '" rows="3" lang="' + escapeHtml(note.lang) + '" dir="' + dir + '" placeholder="' + escapeHtml(textPh) + '">'
    + escapeHtml(note.value || "") + "</textarea>"
    + "</div>";
}

function paintConceptNoteColumn(lang, editable) {
  const items = cvNoteOfLang(lang);
  let html = items.map((item) => paintConceptNoteCard(item, editable)).join("");
  if (editable) html += paintConceptNoteAdd(lang);
  return html;
}

function paintConceptNoteCompare(leftLang, rightLang) {
  const typeOrder = cvNoteTypes().map((type) => type.code);
  const leftItems = cvNoteOfLang(leftLang);
  const rightItems = cvNoteOfLang(rightLang);
  const seen = {};
  const types = [];
  function addType(code) {
    if (!code || seen[code]) return;
    seen[code] = true;
    types.push(code);
  }
  typeOrder.forEach(addType);
  leftItems.forEach((item) => addType(item.note.type));
  rightItems.forEach((item) => addType(item.note.type));
  const shown = types.filter((code) =>
    leftItems.some((item) => item.note.type === code)
    || rightItems.some((item) => item.note.type === code)
  );
  let html = '<div class="note-cmp-h">'
    + paintNoteColHead(leftLang)
    + paintNoteColHead(rightLang)
    + "</div>";
  if (!shown.length) {
    const editor = cvNoteEl("editor");
    const empty = (editor && editor.getAttribute("data-empty")) || "";
    html += '<div class="note-cmp-r">'
      + '<div class="note-ghost"><span class="note-ghost-t">' + escapeHtml(empty) + "</span></div>"
      + '<div class="note-ghost"><span class="note-ghost-t">' + escapeHtml(empty) + "</span></div>"
      + "</div>";
  } else {
    html += shown.map((type) => {
      const left = leftItems.find((item) => item.note.type === type);
      const right = rightItems.find((item) => item.note.type === type);
      return '<div class="note-cmp-r">'
        + (left ? paintConceptNoteCard(left, true) : paintNoteGhost(type))
        + (right ? paintConceptNoteCard(right, false) : paintNoteGhost(type))
        + "</div>";
    }).join("");
  }
  html += paintConceptNoteAdd(leftLang);
  return html;
}

function paintConceptNotes() {
  const tabsEl = cvNoteEl("tabs");
  const body = cvNoteEl("body");
  const editor = cvNoteEl("editor");
  if (!tabsEl || !body || !editor) return;
  const tabs = cvNoteTabs();
  if (!cvNoteState.lang && tabs[0]) cvNoteState.lang = tabs[0];
  tabsEl.innerHTML = tabs.map((code) => {
    const meta = cvNoteMeta(code);
    const count = cvNoteOfLang(code).filter((item) => cvNoteFilled(item.note)).length;
    const on = cvNoteNorm(code) === cvNoteNorm(cvNoteState.lang);
    return '<button type="button" class="note-ed-tab' + (on ? " on" : "") + '" data-act="cv-note-tab" data-lang="'
      + escapeHtml(code) + '" role="tab" aria-selected="' + (on ? "true" : "false") + '">'
      + cvNoteLangMark(meta, code)
      + '<span>' + escapeHtml(meta.name || code) + "</span>"
      + (count ? '<span class="note-ed-n">' + count + "</span>" : '<span class="note-ed-void" aria-hidden="true"></span>')
      + "</button>";
  }).join("");
  const cmpBtn = cvNoteEl("cmp");
  if (cmpBtn) {
    cmpBtn.classList.toggle("on", !!cvNoteState.compare);
    cmpBtn.hidden = tabs.length < 2;
  }
  const cmpLang = cvNoteState.compare ? cvNoteCompareLang() : "";
  if (cvNoteState.compare && cmpLang) {
    body.className = "note-cmp";
    body.innerHTML = paintConceptNoteCompare(cvNoteState.lang, cmpLang);
  } else {
    body.className = "note-ed-mono";
    body.innerHTML = paintConceptNoteColumn(cvNoteState.lang, true);
  }
  markUsedTrLangOpts("#cvNoteMenu", tabs, editor.getAttribute("data-used") || "");
  const pick = cvNoteEl("pick");
  const menu = cvNoteEl("menu");
  if (pick) pick.hidden = !menu || menu.querySelectorAll(".tree-lang-opt").length === 0;
}

var cvResState = { links: [], images: [], gps: [], bound: null, painted: false };

function cvResEditor() {
  return document.querySelector("#viewLive #cvResEditor")
      || document.getElementById("cvResEditor")
      || jsField("cvResEditor");
}

function cvResNode(id) {
  const editor = cvResEditor();
  if (editor) {
    const local = editor.querySelector("#" + id);
    if (local) return local;
  }
  return document.getElementById(id) || jsField(id);
}

function cvResAttr(name, fallback) {
  const root = cvResEditor();
  return (root && root.getAttribute(name)) || fallback || "";
}

function encodeCvResPart(value) {
  return encodeURIComponent(String(value == null ? "" : value));
}

function syncConceptResHidden() {
  const linksEl = jsField("cvResLinksPayload");
  const imgsEl = jsField("cvResImagesPayload");
  const gpsEl = jsField("cvResGpsPayload");
  if (linksEl) {
    const lines = cvResState.links.map((item) =>
      [encodeCvResPart(item.oldUri), encodeCvResPart(item.uri), encodeCvResPart(item.label)].join("\t"));
    linksEl.value = lines.length ? lines.join("\n") : "__none__";
  }
  if (imgsEl) {
    const lines = cvResState.images.map((item) =>
      [encodeCvResPart(item.id || 0), encodeCvResPart(item.uri), encodeCvResPart(item.name),
        encodeCvResPart(item.creator), encodeCvResPart(item.copyright)].join("\t"));
    imgsEl.value = lines.length ? lines.join("\n") : "__none__";
  }
  if (gpsEl) {
    // Une géométrie simple que la règle historique retrouve seule (points non fermés, polygone fermé)
    // est enregistrée sans forme ; sinon chaque point porte sa partie et sa forme.
    const parts = cvResGpsParts();
    const legacy = parts.length === 1
      && ((parts[0] === "points" && !cvResGpsClosedPart(0)) || (parts[0] === "polygon" && cvResGpsClosedPart(0)));
    const wire = { points: "point", line: "line", polygon: "polygon" };
    const lines = cvResState.gps.map((item) =>
      [encodeCvResPart(item.lat), encodeCvResPart(item.lng),
        encodeCvResPart(legacy ? 0 : item.part), encodeCvResPart(legacy ? "" : wire[parts[item.part]] || "point")].join("\t"));
    gpsEl.value = lines.length ? lines.join("\n") : "__none__";
  }
}

function seedConceptResFromHidden() {
  const editor = cvResEditor();
  if (!editor) {
    try { destroyConceptResGpsMap(); } catch (err) { /* ignore */ }
    try { closeConceptResImgLightbox(); } catch (err) { /* ignore */ }
    cvResState = { links: [], images: [], gps: [], bound: null, painted: false };
    return;
  }
  if (cvResState.bound === editor && cvResState.painted) return;
  cvResState = { links: [], images: [], gps: [], bound: editor, painted: false };
  $$("#cvResLinkSeed span", editor).forEach((el) => {
    cvResState.links.push({
      oldUri: el.getAttribute("data-old") || "",
      uri: el.getAttribute("data-uri") || "",
      label: el.getAttribute("data-label") || ""
    });
  });
  $$("#cvResImgSeed span", editor).forEach((el) => {
    cvResState.images.push({
      id: el.getAttribute("data-id") || "0",
      uri: el.getAttribute("data-uri") || "",
      name: el.getAttribute("data-name") || "",
      creator: el.getAttribute("data-creator") || "",
      copyright: el.getAttribute("data-copy") || ""
    });
  });
  seedConceptResGps($$("#cvResGpsSeed span", editor).map((el) => ({
    lat: el.getAttribute("data-lat") || "",
    lng: el.getAttribute("data-lng") || "",
    part: parseInt(el.getAttribute("data-part") || "0", 10) || 0,
    shape: el.getAttribute("data-shape") || ""
  })));
  paintConceptRes();
  cvResState.painted = !!(cvResNode("cvResLinks") || cvResNode("cvResImgs") || cvResNode("cvResGpsPts"));
  syncConceptResHidden();
}

function addConceptResLink() {
  cvResState.links.push({ oldUri: "", uri: "", label: "" });
  paintConceptRes();
  cvResState.painted = true;
  syncConceptResHidden();
  requestAnimationFrame(() => {
    const input = $("#cvResUri-" + (cvResState.links.length - 1));
    if (input) input.focus();
  });
}

function addConceptResImage() {
  cvResState.images.push({ id: 0, uri: "", name: "", creator: "", copyright: "" });
  paintConceptRes();
  cvResState.painted = true;
  syncConceptResHidden();
  requestAnimationFrame(() => {
    const input = $("#cvResImgUri-" + (cvResState.images.length - 1));
    if (input) input.focus();
  });
}

function addConceptResGps() {
  const at = cvResGpsInsertIndex(cvResGpsActive());
  cvResState.gps.splice(at, 0, { lat: "", lng: "", part: cvResGpsActive() });
  paintConceptRes();
  cvResState.painted = true;
  syncConceptResHidden();
  requestAnimationFrame(() => {
    const input = $("#cvResGpsLat-" + at);
    if (input) input.focus();
  });
}

function removeConceptResLink(index) {
  cvResState.links.splice(index, 1);
  paintConceptRes();
  syncConceptResHidden();
}

function removeConceptResImage(index) {
  cvResState.images.splice(index, 1);
  paintConceptRes();
  syncConceptResHidden();
}

function removeConceptResGps(index) {
  cvResState.gps.splice(index, 1);
  paintConceptRes();
  syncConceptResHidden();
}

function setConceptResLink(index, field, value) {
  const item = cvResState.links[index];
  if (!item) return;
  if (field === "label") item.label = value;
  else item.uri = value;
  syncConceptResHidden();
}

function setConceptResImage(index, field, value) {
  const item = cvResState.images[index];
  if (!item) return;
  item[field] = value;
  if (field === "uri") {
    const preview = $("#cvResImgPreview-" + index);
    const img = preview && preview.querySelector("img");
    const ok = looksLikeUrl(value);
    if (preview) preview.hidden = !ok;
    cvResImgLoaded(index, null);
    if (img && ok) img.src = String(value || "").trim();
  }
  const cap = $("#cvResImgCap-" + index);
  if (cap) cap.textContent = draftImgCaption(cvResState.images[index]);
  syncConceptResHidden();
}

function setConceptResGps(index, field, value) {
  const item = cvResState.gps[index];
  if (item) item[field] = value;
  const input = $((field === "lat" ? "#cvResGpsLat-" : "#cvResGpsLng-") + index);
  if (input) markGpsCoordInput(input, field, value);
  const btn = $("#cvResGpsGoto-" + index);
  if (btn && (field === "lat" || field === "lng")) {
    btn.setAttribute("data-" + field, String(value || "").trim());
  }
  syncConceptResHidden();
  scheduleConceptResGpsRefresh();
}

function paintConceptRes() {
  const links = cvResNode("cvResLinks");
  const images = cvResNode("cvResImgs");
  const gps = cvResNode("cvResGpsPts");
  if (!links && !images && !gps) return;
  const linkPh = escapeHtml(cvResAttr("data-link-ph", "https://…"));
  const linkLabel = escapeHtml(cvResAttr("data-link-label", "libellé optionnel"));
  const linkRemove = escapeHtml(cvResAttr("data-link-remove", ""));
  const imgPh = escapeHtml(cvResAttr("data-img-ph", "https://…"));
  const imgName = escapeHtml(cvResAttr("data-img-name", "nom"));
  const imgCreator = escapeHtml(cvResAttr("data-img-creator", "auteur"));
  const imgCopy = escapeHtml(cvResAttr("data-img-copy", "copyright"));
  const imgRemove = escapeHtml(cvResAttr("data-img-remove", ""));
  const gpsLat = escapeHtml(cvResAttr("data-gps-lat", "latitude"));
  const gpsLng = escapeHtml(cvResAttr("data-gps-lng", "longitude"));
  const gpsRemove = escapeHtml(cvResAttr("data-gps-remove", ""));
  const imgOpen = escapeHtml(cvResAttr("data-img-open", "Agrandir l'image"));
  if (links) {
    links.innerHTML = cvResState.links.map((item, index) => {
      return '<div class="media-edit-card media-edit-link">'
        + '<div class="media-edit-val">'
        + '<input type="text" class="st-input media-edit-uri" id="cvResUri-' + index + '" data-cv-res="link" data-field="uri" data-index="' + index
        + '" value="' + escapeHtml(item.uri || "") + '" placeholder="' + linkPh + '" autocomplete="off"/>'
        + '<button type="button" class="note-edit-remove" data-act="cv-res-remove" data-index="' + index
        + '" title="' + linkRemove + '" aria-label="' + linkRemove + '">×</button>'
        + "</div>"
        + '<input type="text" class="st-input" data-cv-res="link" data-field="label" data-index="' + index
        + '" value="' + escapeHtml(item.label || "") + '" placeholder="' + linkLabel + '" autocomplete="off"/>'
        + "</div>";
    }).join("");
  }
  if (images) {
    images.innerHTML = cvResState.images.map((item, index) => {
      const src = String(item.uri || "").trim();
      const show = looksLikeUrl(src);
      const cap = escapeHtml(draftImgCaption(item));
      return '<div class="media-edit-card media-edit-img is-preview" id="cvResImgCard-' + index + '">'
        + '<div class="media-edit-img-head"><span class="media-edit-img-n">Image ' + (index + 1) + " / " + cvResState.images.length + "</span>"
        + '<span class="media-edit-img-state" id="cvResImgState-' + index + '" role="status"></span></div>'
        + '<button type="button" class="draft-img-preview" id="cvResImgPreview-' + index + '" data-act="cv-res-img-open" data-index="' + index
        + '" title="' + imgOpen + '" aria-label="' + imgOpen + '"' + (show ? "" : " hidden=\"hidden\"") + ">"
        + '<img src="' + escapeHtml(show ? src : "") + '" alt="" onload="cvResImgLoaded(' + index + ', true)" onerror="cvResImgLoaded(' + index + ', false)"/>'
        + "</button>"
        + '<div class="draft-img-cap" id="cvResImgCap-' + index + '">' + cap + "</div>"
        + '<div class="media-edit-img-fields">'
        + '<div class="media-edit-val">'
        + '<input type="text" class="st-input media-edit-uri" id="cvResImgUri-' + index + '" data-cv-res="image" data-field="uri" data-index="' + index
        + '" value="' + escapeHtml(item.uri || "") + '" placeholder="' + imgPh + '" autocomplete="off"/>'
        + '<button type="button" class="note-edit-remove" data-act="cv-res-img-remove" data-index="' + index
        + '" title="' + imgRemove + '" aria-label="' + imgRemove + '">×</button>'
        + "</div>"
        + '<div class="media-edit-img-meta">'
        + '<input type="text" class="st-input" data-cv-res="image" data-field="name" data-index="' + index
        + '" value="' + escapeHtml(item.name || "") + '" placeholder="' + imgName + '" autocomplete="off"/>'
        + '<input type="text" class="st-input" data-cv-res="image" data-field="creator" data-index="' + index
        + '" value="' + escapeHtml(item.creator || "") + '" placeholder="' + imgCreator + '" autocomplete="off"/>'
        + '<input type="text" class="st-input" data-cv-res="image" data-field="copyright" data-index="' + index
        + '" value="' + escapeHtml(item.copyright || "") + '" placeholder="' + imgCopy + '" autocomplete="off"/>'
        + "</div></div></div>";
    }).join("");
  }
  if (gps) {
    const parts = cvResGpsParts();
    const active = cvResGpsActive();
    const multi = parts.length > 1;
    let html = "";
    parts.forEach((shape, part) => {
      const rows = cvResGpsRowsOf(part);
      const closed = cvResGpsClosedPart(part);
      if (multi) {
        const n = closed ? rows.length - 1 : rows.length;
        html += '<li class="gps-part-head is-edit' + (part === active ? " is-on" : "") + '">'
          + '<button type="button" class="gps-part-pick" data-act="cv-res-gps-part" data-part="' + part + '"'
          + ' aria-pressed="' + (part === active ? "true" : "false") + '" title="Ajouter les points à cette partie">'
          + escapeHtml(GPS_SHAPE_LABEL[shape] + " " + (part + 1)) + '<span class="gps-part-n">'
          + n + (shape === "polygon" ? " sommet" : " point") + (n > 1 ? "s" : "") + "</span></button>"
          + '<button type="button" class="note-edit-remove" data-act="cv-res-gps-part-del" data-part="' + part
          + '" title="Supprimer cette partie et ses points" aria-label="Supprimer la partie ' + (part + 1) + '">×</button></li>';
      }
      rows.forEach((index, k) => {
        const item = cvResState.gps[index];
        const closing = closed && k === rows.length - 1;
        html += '<li class="gps-edit-row' + (closing ? " is-closing" : "") + '">'
          + '<button type="button" class="gps-pt" id="cvResGpsGoto-' + index + '" data-act="cv-res-gps-goto" data-index="' + index
          + '" data-lat="' + escapeHtml(item.lat || "") + '" data-lng="' + escapeHtml(item.lng || "") + '"'
          + (closing ? ' title="Point de fermeture : il reprend le sommet 1"' : "") + '>'
          + '<span class="gps-pt-n" aria-hidden="true">' + (closing ? "↺" : (k + 1)) + "</span></button>"
          + '<input type="text" inputmode="decimal" class="st-input is-mono gps-edit-coord' + gpsCoordClass("lat", item.lat) + '" id="cvResGpsLat-' + index + '" data-cv-res="gps" data-field="lat" data-index="' + index
          + '" value="' + escapeHtml(item.lat || "") + '" placeholder="' + gpsLat + '" title="Latitude φ en degrés décimaux, de −90 (S) à 90 (N)" aria-label="Latitude du point ' + (k + 1) + '" autocomplete="off"/>'
          + '<input type="text" inputmode="decimal" class="st-input is-mono gps-edit-coord' + gpsCoordClass("lng", item.lng) + '" id="cvResGpsLng-' + index + '" data-cv-res="gps" data-field="lng" data-index="' + index
          + '" value="' + escapeHtml(item.lng || "") + '" placeholder="' + gpsLng + '" title="Longitude λ en degrés décimaux, de −180 (O) à 180 (E)" aria-label="Longitude du point ' + (k + 1) + '" autocomplete="off"/>'
          + '<button type="button" class="note-edit-remove" data-act="cv-res-gps-remove" data-index="' + index
          + '" title="' + gpsRemove + '" aria-label="' + gpsRemove + '">×</button>'
          + "</li>";
      });
    });
    gps.innerHTML = html;
  }
  scheduleConceptResGpsRefresh();
}

function cvResVisibleImages() {
  return cvResState.images
    .map((item, index) => ({ item: item, index: index }))
    .filter((row) => looksLikeUrl(row.item.uri));
}

var cvResImgView = { index: 0 };

function closeConceptResImgLightbox() {
  const box = $("#cvResImgLightbox");
  if (!box || box.hidden) return false;
  box.hidden = true;
  box.setAttribute("aria-hidden", "true");
  document.body.classList.remove("is-img-lightbox");
  return true;
}

function showConceptResImgAt(index) {
  const items = cvResVisibleImages();
  if (!items.length) return;
  const n = items.length;
  cvResImgView.index = ((index % n) + n) % n;
  const row = items[cvResImgView.index];
  const src = String(row.item.uri || "").trim();
  const img = $("#cvResImgLightboxImg");
  if (img) {
    img.src = src;
    img.alt = row.item.name || "";
  }
  const cap = $("#cvResImgLightboxCap");
  if (cap) cap.textContent = draftImgCaption(row.item);
  const orig = $("#cvResImgLightboxOrig");
  if (orig) orig.href = src || "#";
  const box = $("#cvResImgLightbox");
  if (box) box.classList.toggle("is-single", n < 2);
}

function openConceptResImgLightbox(cardIndex) {
  const items = cvResVisibleImages();
  if (!items.length) return;
  const pos = items.findIndex((row) => row.index === Number(cardIndex));
  cvResImgView.index = pos >= 0 ? pos : 0;
  const box = $("#cvResImgLightbox");
  if (!box) return;
  document.body.classList.add("is-img-lightbox");
  box.hidden = false;
  box.setAttribute("aria-hidden", "false");
  showConceptResImgAt(cvResImgView.index);
}

var cvResGpsView = { map: null, layer: null, el: null, ignoreClick: false };

function cvResGpsPoints() {
  return cvResState.gps.map((item, index) => ({
    index: index,
    part: item.part || 0,
    lat: parseFloat(String(item.lat || "").replace(",", ".")),
    lng: parseFloat(String(item.lng || "").replace(",", "."))
  })).filter((pt) => Number.isFinite(pt.lat) && Number.isFinite(pt.lng));
}

/* ---- Parties de la géométrie en cours d'édition ----
 * cvResState.gps      : points {lat, lng, part}, rangés partie par partie ;
 * cvResState.gpsParts : forme de chaque partie (points, line, polygon) ;
 * cvResState.gpsActive: partie qui reçoit les nouveaux points. */

function cvResGpsParts() {
  if (!cvResState.gpsParts || !cvResState.gpsParts.length) cvResState.gpsParts = ["points"];
  return cvResState.gpsParts;
}

function cvResGpsActive() {
  const n = cvResGpsParts().length;
  const a = Number(cvResState.gpsActive) || 0;
  cvResState.gpsActive = Math.min(Math.max(a, 0), n - 1);
  return cvResState.gpsActive;
}

function cvResGpsRowsOf(part) {
  const rows = [];
  cvResState.gps.forEach((item, index) => { if ((item.part || 0) === part) rows.push(index); });
  return rows;
}

/** Polygone fermé : au moins 3 sommets distincts et le dernier point reprend le premier. */
function cvResGpsClosedPart(part) {
  if (cvResGpsParts()[part] !== "polygon") return false;
  const rows = cvResGpsRowsOf(part);
  return rows.length >= 4 && cvResGpsSamePoint(cvResState.gps[rows[0]], cvResState.gps[rows[rows.length - 1]]);
}

/** Où insérer un nouveau point de la partie : à sa fin, avant le point de fermeture d'un polygone fermé. */
function cvResGpsInsertIndex(part) {
  const rows = cvResGpsRowsOf(part);
  if (!rows.length) {
    const after = cvResState.gps.findIndex((item) => (item.part || 0) > part);
    return after < 0 ? cvResState.gps.length : after;
  }
  const last = rows[rows.length - 1];
  return cvResGpsClosedPart(part) ? last : last + 1;
}

/** Points lus dans la page : parties renumérotées 0, 1, 2…, forme déduite pour une donnée historique. */
function seedConceptResGps(rows) {
  const parts = gpsPartsOf(rows.map((r, i) => ({
    index: i, part: r.part, shape: r.shape,
    lat: gpsNum(r.lat), lng: gpsNum(r.lng), latText: r.lat, lngText: r.lng
  })));
  cvResState.gps = [];
  cvResState.gpsParts = [];
  parts.forEach((part, k) => {
    cvResState.gpsParts.push(part.shape);
    part.pts.forEach((p) => cvResState.gps.push({ lat: p.latText, lng: p.lngText, part: k }));
  });
  if (!cvResState.gpsParts.length) cvResState.gpsParts = ["points"];
  cvResState.gpsActive = 0;
}

function setConceptResGpsActive(part) {
  cvResState.gpsActive = Number(part) || 0;
  paintConceptRes();
}

function addConceptResGpsPart() {
  const parts = cvResGpsParts();
  const active = cvResGpsActive();
  // Une partie vide en cours suffit : on la garde active
  if (!cvResGpsRowsOf(active).length) return;
  parts.push(parts[active]);
  cvResState.gpsActive = parts.length - 1;
  paintConceptRes();
  syncConceptResHidden();
}

function removeConceptResGpsPart(part) {
  const p = Number(part);
  const parts = cvResGpsParts();
  if (!Number.isFinite(p) || p < 0 || p >= parts.length) return;
  cvResState.gps = cvResState.gps.filter((item) => (item.part || 0) !== p)
    .map((item) => (item.part || 0) > p ? Object.assign({}, item, { part: item.part - 1 }) : item);
  parts.splice(p, 1);
  if (!parts.length) parts.push("points");
  if (cvResState.gpsActive >= p && cvResState.gpsActive > 0) cvResState.gpsActive -= 1;
  paintConceptRes();
  syncConceptResHidden();
}

function destroyConceptResGpsMap() {
  try {
    if (cvResGpsView.layer && cvResGpsView.map) {
      cvResGpsView.map.removeLayer(cvResGpsView.layer);
    }
  } catch (err) { /* ignore */ }
  try {
    if (cvResGpsView.map) cvResGpsView.map.remove();
  } catch (err) { /* ajax already replaced the map container */ }
  cvResGpsView.map = null;
  cvResGpsView.layer = null;
  cvResGpsView.el = null;
}

function ensureConceptResGpsMap() {
  const canvas = cvResNode("cvResGpsCanvas") || $("#cvResGpsCanvas");
  if (!canvas || !window.L) return null;
  if (cvResGpsView.map && cvResGpsView.el === canvas) return cvResGpsView.map;
  destroyConceptResGpsMap();
  cvResGpsView.el = canvas;
  cvResGpsView.fit = true;
  cvResGpsView.map = L.map(canvas, {
    scrollWheelZoom: true,
    doubleClickZoom: false,
    attributionControl: true
  });
  L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
    maxZoom: 19,
    attribution: "© OpenStreetMap"
  }).addTo(cvResGpsView.map);
  cvResGpsView.map.setView([46.7, 2.5], 5);
  cvResGpsView.map.on("dragstart", () => { cvResGpsView.ignoreClick = true; });
  cvResGpsView.map.on("dragend", () => {
    window.setTimeout(() => { cvResGpsView.ignoreClick = false; }, 220);
  });
  cvResGpsView.map.on("click", (e) => {
    if (cvResGpsView.ignoreClick) return;
    const lat = formatGpsNum(e.latlng.lat);
    const lng = formatGpsNum(e.latlng.lng);
    const part = cvResGpsActive();
    const rows = cvResGpsRowsOf(part);
    const last = rows.length ? cvResState.gps[rows[rows.length - 1]] : null;
    if (last && !String(last.lat || "").trim() && !String(last.lng || "").trim()) {
      last.lat = lat;
      last.lng = lng;
    } else {
      cvResState.gps.splice(cvResGpsInsertIndex(part), 0, { lat: lat, lng: lng, part: part });
    }
    paintConceptRes();
    syncConceptResHidden();
  });
  return cvResGpsView.map;
}

function refreshConceptResGpsMap() {
  const badge = cvResNode("cvResGpsBadge") || $("#cvResGpsBadge");
  const points = cvResGpsPoints();
  if (badge) {
    badge.textContent = points.length
      ? (points.length + " point" + (points.length > 1 ? "s" : ""))
      : cvResAttr("data-gps-empty", "Cliquez pour poser un point");
  }
  const canvas = cvResNode("cvResGpsCanvas") || $("#cvResGpsCanvas");
  if (!canvas) return;
  ensureLeaflet().then(() => {
    const map = ensureConceptResGpsMap();
    if (!map) return;
    if (cvResGpsView.layer) {
      map.removeLayer(cvResGpsView.layer);
      cvResGpsView.layer = null;
    }
    const layer = L.layerGroup().addTo(map);
    cvResGpsView.layer = layer;
    const accent = gpsAccent();
    const shapes = cvResGpsParts();
    const active = cvResGpsActive();
    const latlngs = points.map((pt) => [pt.lat, pt.lng]);
    const closingRows = new Set();
    const ordinal = {};
    shapes.forEach((shape, part) => {
      const rows = cvResGpsRowsOf(part);
      rows.forEach((index, k) => { ordinal[index] = k; });
      const closed = cvResGpsClosedPart(part);
      if (closed) closingRows.add(rows[rows.length - 1]);
      const ll = points.filter((pt) => pt.part === part).map((pt) => [pt.lat, pt.lng]);
      const dim = part === active ? 1 : 0.5;
      // Points : jamais reliés. Ligne : tracé continu. Polygone : pointillés jusqu'à la fermeture.
      if (closed) {
        L.polygon(ll.slice(0, -1), { color: accent, weight: 2.5, opacity: dim, fillColor: accent, fillOpacity: 0.18 * dim }).addTo(layer);
      } else if (shape === "polygon" && ll.length >= 2) {
        L.polyline(ll, { color: accent, weight: 2.5, opacity: dim, dashArray: "6 6" }).addTo(layer);
      } else if (shape === "line" && ll.length >= 2) {
        L.polyline(ll, { color: accent, weight: 3, opacity: dim }).addTo(layer);
      }
    });
    points.forEach((pt) => {
      if (closingRows.has(pt.index)) return;
      const k = ordinal[pt.index] || 0;
      const mine = pt.part === active;
      const marker = L.marker([pt.lat, pt.lng], {
        draggable: true,
        icon: L.divIcon({
          className: "gps-pin" + (mine ? "" : " is-dim"),
          html: '<span class="gps-pin-n">' + (k + 1) + "</span>",
          iconSize: [22, 22],
          iconAnchor: [11, 11]
        })
      }).addTo(layer);
      marker.on("click", () => {
        // Point d'une autre partie : elle devient la partie active
        if (!mine) {
          setConceptResGpsActive(pt.part);
          return;
        }
        // Polygone en cours : un clic sur le premier sommet ferme le contour
        if (k === 0 && shapes[pt.part] === "polygon" && !cvResGpsClosedPart(pt.part)
            && cvResGpsRowsOf(pt.part).length >= 3) {
          closeConceptResGpsPolygon();
          return;
        }
        gotoConceptResGps(pt.index);
      });
      marker.on("dragstart", () => { cvResGpsView.ignoreClick = true; });
      marker.on("dragend", (ev) => {
        const next = ev.target.getLatLng();
        const row = cvResState.gps[pt.index];
        if (row) {
          row.lat = formatGpsNum(next.lat);
          row.lng = formatGpsNum(next.lng);
        }
        const partRows = cvResGpsRowsOf(pt.part);
        const closingIndex = partRows[partRows.length - 1];
        if (k === 0 && closingRows.has(closingIndex)) {
          cvResState.gps[closingIndex].lat = formatGpsNum(next.lat);
          cvResState.gps[closingIndex].lng = formatGpsNum(next.lng);
          paintConceptRes();
        }
        const latIn = $("#cvResGpsLat-" + pt.index);
        const lngIn = $("#cvResGpsLng-" + pt.index);
        if (latIn) latIn.value = formatGpsNum(next.lat);
        if (lngIn) lngIn.value = formatGpsNum(next.lng);
        window.setTimeout(() => { cvResGpsView.ignoreClick = false; }, 220);
        syncConceptResHidden();
        scheduleConceptResGpsRefresh();
      });
    });
    if (cvResGpsView.fit) {
      cvResGpsView.fit = false;
      if (!points.length) map.setView([46.7, 2.5], 5);
      else if (points.length === 1) map.setView([points[0].lat, points[0].lng], 14);
      else map.fitBounds(L.latLngBounds(latlngs).pad(0.14));
    }
    syncConceptResGpsTools(points);
    requestAnimationFrame(() => map.invalidateSize());
    setTimeout(() => map.invalidateSize(), 260);
  }).catch(() => {
    if (canvas) {
      canvas.classList.add("is-off");
      canvas.textContent = "Carte indisponible";
    }
  });
}

function scheduleConceptResGpsRefresh() {
  clearTimeout(scheduleConceptResGpsRefresh._t);
  scheduleConceptResGpsRefresh._t = setTimeout(refreshConceptResGpsMap, 40);
}

function gotoConceptResGps(index) {
  const item = cvResState.gps[index];
  if (!item || !cvResGpsView.map) return;
  const lat = parseFloat(String(item.lat || "").replace(",", "."));
  const lng = parseFloat(String(item.lng || "").replace(",", "."));
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return;
  cvResGpsView.map.panTo([lat, lng]);
}

/*
 * Coordonnées GPS (édition) — WGS 84 en degrés décimaux.
 * Les points sont saisis latitude puis longitude ; les formats d'échange suivent leur norme :
 * WKT GeoSPARQL (CRS84 par défaut) et GeoJSON (RFC 7946) écrivent longitude puis latitude.
 * Un WKT préfixé <…/EPSG/0/4326> est lu latitude puis longitude, comme le veut cette référence.
 */
function gpsNum(value) {
  return parseFloat(String(value == null ? "" : value).trim().replace(",", "."));
}

function gpsCoordOk(field, value) {
  const text = String(value == null ? "" : value).trim();
  if (!text) return true;
  const n = gpsNum(text);
  if (!/^[-+]?\d+([.,]\d+)?$/.test(text) || !Number.isFinite(n)) return false;
  return field === "lat" ? Math.abs(n) <= 90 : Math.abs(n) <= 180;
}

function gpsCoordClass(field, value) {
  return gpsCoordOk(field, value) ? "" : " is-invalid";
}

function markGpsCoordInput(input, field, value) {
  const ok = gpsCoordOk(field, value);
  input.classList.toggle("is-invalid", !ok);
  input.setAttribute("aria-invalid", ok ? "false" : "true");
}

function cvResGpsSamePoint(a, b) {
  return !!a && !!b && Math.abs(gpsNum(a.lat) - gpsNum(b.lat)) < 1e-9 && Math.abs(gpsNum(a.lng) - gpsNum(b.lng)) < 1e-9;
}

function cvResGpsShape() {
  return cvResGpsParts()[cvResGpsActive()];
}

/** Forme de la partie active ; quitter un polygone fermé retire son point de fermeture. */
function setConceptResGpsShape(shape) {
  const next = gpsNormShape(shape) || "points";
  const part = cvResGpsActive();
  if (next !== "polygon" && cvResGpsClosedPart(part)) {
    const rows = cvResGpsRowsOf(part);
    cvResState.gps.splice(rows[rows.length - 1], 1);
  }
  cvResGpsParts()[part] = next;
  paintConceptRes();
  syncConceptResHidden();
}

function closeConceptResGpsPolygon() {
  const part = cvResGpsActive();
  const rows = cvResGpsRowsOf(part);
  if (cvResGpsParts()[part] !== "polygon" || rows.length < 3 || cvResGpsClosedPart(part)) return;
  const first = cvResState.gps[rows[0]];
  cvResState.gps.splice(rows[rows.length - 1] + 1, 0, { lat: first.lat, lng: first.lng, part: part });
  paintConceptRes();
  syncConceptResHidden();
}

/** Parties valides de l'édition, au format des fonctions d'échange (gpsPartsToWkt…). */
function cvResGpsGeometry() {
  const pts = cvResGpsPoints();
  return cvResGpsParts().map((shape, part) => ({
    shape: shape,
    pts: pts.filter((p) => p.part === part)
  })).filter((p) => p.pts.length);
}

/** Texte d'échange des points valides, dans le format choisi. */
function formatConceptResGps(format) {
  const parts = cvResGpsGeometry();
  return format === "geojson" ? gpsPartsToGeoJson(parts) : gpsPartsToWkt(parts);
}

function setConceptResGpsMsg(text, ok) {
  const el = $("#cvResGpsMsg");
  if (!el) return;
  el.textContent = text || "";
  el.hidden = !text;
  el.classList.toggle("is-ok", !!ok);
}

function copyConceptResGps() {
  const fmt = ($("#cvResGpsFormat") || {}).value || "wkt";
  const text = formatConceptResGps(fmt);
  if (!text) {
    setConceptResGpsMsg("Aucun point valide à copier.", false);
    return;
  }
  const done = () => setConceptResGpsMsg("Copié : " + text, true);
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(text).then(done, () => setConceptResGpsMsg(text, true));
  } else {
    setConceptResGpsMsg(text, true);
  }
}

function toggleConceptResGpsDrop(open) {
  const box = $("#cvResGpsDrop");
  if (!box) return;
  box.hidden = !open;
  setConceptResGpsMsg("", false);
  if (open) {
    const area = $("#cvResGpsDropText");
    const fmt = ($("#cvResGpsFormat") || {}).value || "wkt";
    if (area) {
      area.placeholder = fmt === "geojson"
        ? '{"type":"Polygon","coordinates":[[[2.29,48.85],[2.30,48.86],[2.31,48.85],[2.29,48.85]]]}'
        : "POLYGON((2.29 48.85, 2.30 48.86, 2.31 48.85, 2.29 48.85))";
      area.focus();
    }
  }
}

function importConceptResGps() {
  const area = $("#cvResGpsDropText");
  let parts;
  try {
    parts = gpsParseGeometry(area && area.value);
  } catch (err) {
    setConceptResGpsMsg(err.message, false);
    return;
  }
  cvResState.gps = [];
  cvResState.gpsParts = [];
  parts.forEach((part, k) => {
    cvResState.gpsParts.push(part.shape);
    part.pts.forEach((p) => cvResState.gps.push({ lat: formatGpsNum(p.lat), lng: formatGpsNum(p.lng), part: k }));
  });
  cvResState.gpsActive = 0;
  const points = cvResState.gps;
  cvResGpsView.fit = true;
  if (area) area.value = "";
  const box = $("#cvResGpsDrop");
  if (box) box.hidden = true;
  paintConceptRes();
  syncConceptResHidden();
  setConceptResGpsMsg(points.length + " point" + (points.length > 1 ? "s importés" : " importé")
    + (parts.length > 1 ? " en " + parts.length + " parties" : "") + " · pensez à enregistrer", true);
}

/** Boutons Points / Ligne / Polygone, fermeture et texte d'aide selon la partie active. */
function syncConceptResGpsTools(points) {
  const shape = cvResGpsShape();
  const part = cvResGpsActive();
  const closed = cvResGpsClosedPart(part);
  const count = cvResGpsRowsOf(part).length;
  document.querySelectorAll("#cvResGpsMap [data-act='cv-res-gps-shape']").forEach((btn) => {
    const on = gpsNormShape(btn.getAttribute("data-shape")) === shape;
    btn.classList.toggle("is-on", on);
    btn.setAttribute("aria-pressed", on ? "true" : "false");
  });
  const close = $("#cvResGpsClose");
  if (close) close.hidden = !(shape === "polygon" && !closed && count >= 3);
  const newPart = $("#cvResGpsPartNew");
  if (newPart) newPart.disabled = count === 0;
  const hint = $("#cvResGpsShapeHint");
  if (hint) {
    hint.textContent = shape === "line"
      ? (count < 2 ? "Cliquez sur la carte pour tracer la ligne" : "Ligne · cliquez pour la prolonger")
      : shape === "polygon"
        ? (closed ? "Polygone fermé · cliquez sur la carte pour ajouter un sommet"
          : (count < 3 ? "Cliquez sur la carte pour poser les sommets (3 au moins)"
            : "Cliquez sur le sommet 1 ou sur « Fermer le polygone » pour terminer"))
        : "Points séparés · cliquez sur la carte pour en ajouter";
  }
  const badge = cvResNode("cvResGpsBadge") || $("#cvResGpsBadge");
  if (badge) {
    const summary = gpsPartsSummary(gpsPartsOf(points.map((p) => ({
      lat: p.lat, lng: p.lng, part: p.part, shape: cvResGpsParts()[p.part] || "points"
    }))));
    badge.textContent = summary || cvResAttr("data-gps-empty", "Cliquez pour poser un point");
  }
}

window.onLabelSave = function (data) {
  const btns = document.querySelectorAll(
      "[id$='labelEditSave'], [id$='trFieldSave'], #labelSaveConfirm .abt-save, [id$='alignEditSave'], [id$='collEditSave'], #relSaveConfirm .abt-save, #crelSaveConfirm .abt-save, #trEditSave, #fcTrEditSave, #fcLabelEditSave, #fcMemEditSave, #fcNoteEditSave, #noteEditSave, #resEditSave, #relEditSave, #resLinkSaveConfirm .abt-save, #resImgSaveConfirm .abt-save, #resGpsSaveConfirm .abt-save, .cblock-edit-warn .abt-save"
  );
  if (data.status === "begin") {
    if (typeof hideConfirm === "function") {
      hideConfirm("#labelSaveConfirm");
      hideConfirm("#relSaveConfirm");
      hideConfirm("#crelSaveConfirm");
      hideConfirm("#trSaveConfirm");
      hideConfirm("#noteSaveConfirm");
      hideConfirm("#resLinkSaveConfirm");
      hideConfirm("#resImgSaveConfirm");
      hideConfirm("#resGpsSaveConfirm");
    }
    btns.forEach((btn) => btn.classList.add("is-busy"));
  }
  if (data.status === "success" || data.status === "complete") {
    btns.forEach((btn) => btn.classList.remove("is-busy", "is-click"));
  }
}

window.onAlignDelete = function (data) {
  const btns = document.querySelectorAll("#alignDeleteConfirm .abt-save");
  if (data.status === "begin") {
    if (typeof hideConfirm === "function") hideConfirm("#alignDeleteConfirm");
    btns.forEach((btn) => btn.classList.add("is-busy"));
  }
  if (data.status === "success" || data.status === "complete") {
    btns.forEach((btn) => btn.classList.remove("is-busy", "is-click"));
  }
}

window.onAlignReplace = function (data) {
  const btns = document.querySelectorAll("#alignReplaceConfirm .abt-save");
  if (data.status === "begin") {
    if (typeof hideConfirm === "function") hideConfirm("#alignReplaceConfirm");
    btns.forEach((btn) => btn.classList.add("is-busy"));
  }
  if (data.status === "success" || data.status === "complete") {
    btns.forEach((btn) => btn.classList.remove("is-busy", "is-click"));
  }
}

document.addEventListener("toggle", (event) => {
  const menu = event.target && event.target.classList && event.target.classList.contains("align-type-menu")
    ? event.target
    : null;
  if (!menu || !menu.open) return;
  document.querySelectorAll(".align-type-menu[open]").forEach((el) => {
    if (el !== menu) el.removeAttribute("open");
  });
}, true);

document.addEventListener("click", (event) => {
  if (event.target.closest && event.target.closest(".align-type-menu")) return;
  document.querySelectorAll(".align-type-menu[open]").forEach((el) => el.removeAttribute("open"));
});

// Recherche d'alignement : Entrée dans le champ du terme relance la recherche (pas la soumission du formulaire)
document.addEventListener("keydown", (event) => {
  const input = event.target;
  if (event.key !== "Enter" || !input || !input.matches || !input.matches("input.align-q-in")) return;
  event.preventDefault();
  const go = input.closest(".align-q") && input.closest(".align-q").querySelector("[id$='alignSearchGo']");
  if (go) go.click();
}, true);

window.onAlignAutoSearch = function (data) {
  const panel = document.querySelector("#viewLive .align-auto");
  const actions = document.querySelector("#viewLive .align-auto-actions");
  if (data.status === "begin") {
    if (panel) panel.classList.add("is-searching");
    if (actions) actions.classList.add("is-searching");
    const trigger = data.source;
    const card = trigger && trigger.closest ? trigger.closest(".align-src-card") : null;
    if (panel && card) {
      panel.querySelectorAll(".align-src-card").forEach((el) => el.classList.remove("sel", "is-loading"));
      card.classList.add("sel", "is-loading");
      const name = card.querySelector(".asc-name");
      const dest = panel.querySelector(".align-res-load-src");
      if (name && dest) dest.textContent = name.textContent.trim();
    }
  }
  if (data.status === "success" || data.status === "complete") {
    if (panel) panel.classList.remove("is-searching");
    if (actions) actions.classList.remove("is-searching");
  }
}



// Alignements : à l'ouverture par « Ajouter » ou par le crayon, la carte mise en avant reçoit le focus
;(function () {
  function focusAlignCard() {
    const card = document.querySelector(".align-edit-card.is-focus:not([data-focused])");
    if (!card) return;
    card.setAttribute("data-focused", "1");
    const uri = card.querySelector("input[id$='alignUri']");
    const source = card.querySelector("input[id$='alignSource']");
    const target = uri || source;
    card.scrollIntoView({ block: "nearest", behavior: "smooth" });
    if (target) {
      target.focus({ preventScroll: true });
      if (!card.classList.contains("is-new") && typeof target.select === "function") target.select();
    }
  }
  // La fiche peut être re-rendue plusieurs fois (ajax, rafraîchissements) : on surveille l'apparition de la carte
  let pending = false;
  const schedule = () => {
    if (pending) return;
    pending = true;
    requestAnimationFrame(() => { pending = false; focusAlignCard(); });
  };
  const start = () => {
    new MutationObserver(() => {
      if (document.querySelector(".align-edit-card.is-focus:not([data-focused])")) schedule();
    }).observe(document.body, { childList: true, subtree: true });
  };
  if (document.body) start(); else document.addEventListener("DOMContentLoaded", start);
})();


/**
 * Carte d'image en édition : signale l'image qui ne s'affiche pas (adresse fausse, site injoignable…)
 * au lieu de masquer son aperçu. loaded : true = affichée, false = inaccessible, null = en attente.
 */
window.cvResImgLoaded = function (index, loaded) {
  const card = document.getElementById("cvResImgCard-" + index);
  const state = document.getElementById("cvResImgState-" + index);
  if (!card) return;
  card.classList.toggle("is-broken", loaded === false);
  card.classList.toggle("is-ok", loaded === true);
  if (state) {
    state.textContent = loaded === false ? "Image inaccessible — vérifiez l'adresse" : "";
  }
};

// Crayon « Image » : l'édition s'ouvre sur l'image affichée dans la galerie
;(function () {
  let wanted = null;
  // Sur window, en capture : avant le script d'animation des crayons, qui arrête le clic au niveau du document
  window.addEventListener("click", (ev) => {
    if (ev.target.closest && ev.target.closest("[id$='resEditImages']")) {
      wanted = (typeof imgGallery !== "undefined" && imgGallery) ? imgGallery.index : 0;
    }
  }, true);
  const focusWanted = () => {
    if (wanted == null) return;
    const card = document.getElementById("cvResImgCard-" + wanted);
    if (!card) return;
    const index = wanted;
    wanted = null;
    card.classList.add("is-current");
    card.scrollIntoView({ block: "nearest", behavior: "smooth" });
    const input = document.getElementById("cvResImgUri-" + index);
    if (input) input.focus({ preventScroll: true });
  };
  const start = () => new MutationObserver(focusWanted).observe(document.body, { childList: true, subtree: true });
  if (document.body) start(); else document.addEventListener("DOMContentLoaded", start);
})();
