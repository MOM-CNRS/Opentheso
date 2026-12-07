/**
 * OpenTheso — journal des modifications (concept_change_log), partagé par :
 *  - le bloc Historique de la fiche concept (.chg[data-concept]) : replié, chargé à la première ouverture ;
 *  - la page Journal du thésaurus (.chg[data-scope="thesaurus"]) : ouverte d'emblée, avec une colonne Concept.
 * Filtré, trié et paginé ({@link PAGE} lignes) dans le navigateur. Le serveur renvoie au plus data-cap lignes :
 * les dates (et, pour le thésaurus, l'élément et l'action) lui sont envoyées pour remonter plus loin.
 */
"use strict";

(function () {
  const PAGE = 50;
  const ELEMENTS = { label: otT("js.libelle"), synonym: otT("js.el.synonym"), note: otT("js.el.note"), relation: otT("js.el.relation"),
    collection: otT("js.el.collection"), facet: otT("js.el.facet"), alignment: otT("js.el.alignment"), image: otT("js.el.image"),
    gps: "GPS", status: otT("js.statut"), notation: otT("js.el.notation"), identifier: otT("js.el.identifier"), dcterm: otT("js.metadonnee"),
    resource: otT("js.el.resource"), replacedBy: otT("js.remplacePar"), concept: otT("js.el.concept") };
  const STATUSES = { D: otT("js.status.active"), DEP: otT("js.obsolete"), CA: otT("js.status.candidate"), RJ: otT("js.refuse"), "": otT("js.status.active") };
  // Éléments dont la valeur est un identifiant : on montre le libellé résolu par le serveur
  const LINKED = { collection: 1, facet: 1, replacedBy: 1 };
  const ACTIONS = { ADD: otT("js.action.add"), UPDATE: otT("js.action.update"), DELETE: otT("js.action.delete") };
  const NOTE_TYPES = { definition: otT("js.definition"), scopeNote: otT("js.note.scope"), note: otT("js.el.note"),
    historyNote: otT("js.note.history"), editorialNote: otT("js.noteEditoriale"), changeNote: otT("js.note.change"),
    example: otT("js.note.example") };
  const ROLES = { BT: otT("js.role.bt"), BTG: otT("js.tgGenerique"), BTP: otT("js.role.btp"), BTI: otT("js.role.bti"),
    NT: otT("js.role.nt"), NTG: otT("js.tsGenerique"), NTP: otT("js.role.ntp"), NTI: otT("js.role.nti"),
    RT: otT("js.role.rt"), RHP: otT("js.pourPartie"), RPO: otT("js.role.rpo") };

  const esc = (v) => String(v == null ? "" : v)
    .replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
  const norm = (v) => String(v || "").normalize("NFD").replace(/[̀-ͯ]/g, "").toLowerCase();
  const isThesaurus = (box) => box.getAttribute("data-scope") === "thesaurus";
  const cap = (box) => parseInt(box.getAttribute("data-cap"), 10) || 500;
  // Filtres envoyés au serveur ; les autres sont appliqués dans le navigateur
  const serverFilters = (box) => (isThesaurus(box) ? ["from", "to", "element", "action"] : ["from", "to"]);
  // Suppression d'un concept : le concept complet en SKOS est gardé dans detail
  const hasSkos = (e) => e.element === "concept" && e.action === "DELETE" && /^\s*</.test(e.detail || "");

  function changeText(e) {
    if (e.element === "relation") {
      const role = ROLES[e.detail] || e.detail || "";
      return (role ? role + " · " : "") + (e.targetLabel || e.itemKey || e.newValue || e.oldValue);
    }
    if (LINKED[e.element]) return e.targetLabel || e.itemKey || e.newValue || e.oldValue;
    if (e.element === "status") return (STATUSES[e.oldValue] || e.oldValue) + " → " + (STATUSES[e.newValue] || e.newValue);
    if (e.action === "UPDATE" && e.oldValue && e.oldValue !== e.newValue) return e.oldValue + " → " + e.newValue;
    // Les suppressions reprises de l'ancien historique ont leur valeur dans newValue
    return e.action === "DELETE" ? (e.oldValue || e.newValue) : e.newValue;
  }

  function elementText(e) {
    if (e.element === "note") return NOTE_TYPES[e.detail] || ELEMENTS.note;
    if (e.element === "synonym" && e.detail === "hidden") return otT("js.formeCachee");
    return ELEMENTS[e.element] || e.element;
  }

  function conceptText(e) {
    return e.conceptLabel || e.conceptId || "";
  }

  function skosHtml(e) {
    return '<details class="chg-skos"><summary>' + otT("js.history.fullSkos") + '</summary><pre>' + esc(e.detail) + "</pre></details>";
  }

  function changeHtml(e) {
    if (e.element === "relation" || e.element === "status") return esc(changeText(e));
    if (e.element === "concept" && e.action === "DELETE") {
      return '<del class="chg-old">' + esc(e.oldValue || e.conceptId) + "</del>" + (hasSkos(e) ? skosHtml(e) : "");
    }
    if (LINKED[e.element]) {
      const label = esc(changeText(e));
      return e.action === "DELETE" ? '<del class="chg-old">' + label + "</del>" : label;
    }
    if (e.action === "UPDATE" && e.oldValue && e.oldValue !== e.newValue) {
      return '<del class="chg-old">' + esc(e.oldValue) + '</del> <span class="chg-arrow">→</span> ' + esc(e.newValue);
    }
    if (e.action === "DELETE") return '<del class="chg-old">' + esc(e.oldValue || e.newValue) + "</del>";
    return esc(e.newValue);
  }

  function conceptHtml(box, e) {
    const label = esc(conceptText(e));
    if (e.conceptDeleted) {
      return '<span class="chg-gone" title="' + esc(e.conceptId) + '">' + label + '</span> <span class="chg-tag">' + otT("js.supprime") + '</span>';
    }
    const ctx = document.body.getAttribute("data-ctx") || "";
    const href = ctx + "/?idc=" + encodeURIComponent(e.conceptId) + "&idt=" + encodeURIComponent(box.getAttribute("data-thesaurus"));
    return '<a class="chg-concept" href="' + esc(href) + '" title="' + esc(e.conceptId) + '">' + label + "</a>";
  }

  function options(values, labels) {
    return '<option value="">' + otT("js.all") + '</option>' + values.map(v =>
      '<option value="' + esc(v) + '">' + esc((labels && labels[v]) || v) + "</option>").join("");
  }

  function filtered(box, st) {
    const f = st.filters;
    const q = norm(f.q);
    const wide = isThesaurus(box);
    let rows = st.entries.filter(e => {
      const day = e.changedAt.slice(0, 10);
      if (f.from && day < f.from) return false;
      if (f.to && day > f.to) return false;
      if (f.element && e.element !== f.element) return false;
      if (f.lang && e.lang !== f.lang) return false;
      if (f.action && e.action !== f.action) return false;
      if (f.user && e.user !== f.user) return false;
      if (f.gone === "1" && !e.conceptDeleted) return false;
      if (f.concept && !norm(conceptText(e) + " " + e.conceptId).includes(norm(f.concept))) return false;
      return !q || norm(changeText(e) + (wide ? " " + conceptText(e) : "")).includes(q);
    });
    const key = { date: e => e.changedAt, id: e => e.conceptId, concept: conceptText, element: elementText, lang: e => e.lang,
      action: e => ACTIONS[e.action] || e.action, change: changeText, user: e => e.user }[st.sort.col];
    return rows.slice().sort((a, b) => {
      const r = String(key(a) || "").localeCompare(String(key(b) || ""), "fr", { sensitivity: "base", numeric: true });
      return st.sort.dir === "asc" ? r : -r;
    });
  }

  function render(box) {
    const st = box._hist;
    if (!st) return;
    const all = filtered(box, st);
    const pages = Math.max(1, Math.ceil(all.length / PAGE));
    st.page = Math.min(Math.max(1, st.page || 1), pages);
    const start = (st.page - 1) * PAGE;
    const rows = all.slice(start, start + PAGE);
    const wide = isThesaurus(box);
    box.querySelectorAll("th[data-col]").forEach(th => {
      const on = th.getAttribute("data-col") === st.sort.col;
      th.classList.toggle("is-sorted", on);
      th.setAttribute("aria-sort", on ? (st.sort.dir === "asc" ? "ascending" : "descending") : "none");
      const mark = th.querySelector(".chg-sort");
      if (mark) mark.textContent = on ? (st.sort.dir === "asc" ? "▲" : "▼") : "↕";
    });
    const body = box.querySelector("tbody");
    body.innerHTML = rows.map(e =>
      '<tr class="is-' + esc(e.action.toLowerCase()) + '">'
      + '<td class="chg-date" title="' + esc(e.changedAt.replace("T", " ")) + '">' + esc(e.changedAt.slice(0, 10)) + "</td>"
      + (wide ? '<td class="chg-id">' + esc(e.conceptId || "—") + "</td>"
        + '<td class="chg-con">' + conceptHtml(box, e) + "</td>" : "")
      + "<td>" + esc(elementText(e)) + "</td>"
      + '<td class="chg-lang">' + esc(e.lang || "—") + "</td>"
      + '<td><span class="chg-act is-' + esc(e.action.toLowerCase()) + '">' + esc(ACTIONS[e.action] || e.action) + "</span></td>"
      + '<td class="chg-val">' + changeHtml(e) + "</td>"
      + '<td class="chg-user">' + esc(e.user || "—") + "</td></tr>").join("");
    const empty = box.querySelector(".chg-empty");
    if (empty) empty.hidden = all.length > 0;
    const max = cap(box);
    const count = box.querySelector(".chg-count");
    if (count) {
      const total = st.entries.length >= max ? max + "+" : String(st.entries.length);
      count.textContent = all.length === st.entries.length ? "· " + total : "· " + all.length + " / " + total;
    }
    const pager = box.querySelector(".chg-pager");
    if (pager) {
      pager.hidden = all.length <= PAGE;
      const info = pager.querySelector(".chg-page-info");
      if (info) info.textContent = otT("js.pageRange", start + 1, start + rows.length, all.length);
      const prev = pager.querySelector('[data-page="prev"]');
      const next = pager.querySelector('[data-page="next"]');
      if (prev) prev.disabled = st.page <= 1;
      if (next) next.disabled = st.page >= pages;
    }
    const exp = box.querySelector(".chg-export");
    if (exp) exp.disabled = all.length === 0;
    const purge = box.querySelector(".chg-purge");
    if (purge) {
      purge.disabled = all.length === 0;
      purge.textContent = all.length ? otT(all.length > 1 ? "js.history.purgeNMany" : "js.history.purgeN", all.length) : otT("js.history.purge");
    }
    const note = box.querySelector(".chg-note");
    if (note) {
      const narrowed = serverFilters(box).some(n => st.filters[n]);
      note.textContent = st.entries.length >= max
        ? otT("js.history.limit" + (narrowed ? "Narrowed" : "") + (wide ? "Wide" : ""), max)
        : (all.length > PAGE ? otT("js.history.perPage", PAGE) : "");
      note.hidden = !note.textContent;
    }
  }

  // Export CSV des lignes filtrées et triées (toutes les pages), lisible par Excel (BOM, « ; »)
  function csvCell(v) {
    let t = String(v == null ? "" : v);
    if (/^[=+\-@\t\r]/.test(t)) t = "'" + t; // pas de formule interprétée par le tableur
    return /[;"\r\n]/.test(t) ? '"' + t.replace(/"/g, '""') + '"' : t;
  }

  function exportCsv(box) {
    const st = box._hist;
    if (!st) return;
    const wide = isThesaurus(box);
    const head = ["Date"].concat(wide ? [otT("js.identifiantConcept"), otT("js.el.concept"), otT("js.conceptSupprime")] : [],
      [otT("js.element"), otT("js.langue"), otT("js.col.action"), otT("js.col.change"), otT("js.col.oldValue"), otT("js.col.newValue"),
        otT("js.identifiantLie"), otT("js.detail"), otT("js.col.user"), otT("js.col.origin")]);
    const lines = [head].concat(filtered(box, st).map(e => [e.changedAt.replace("T", " ")]
      .concat(wide ? [e.conceptId, conceptText(e), e.conceptDeleted ? otT("js.yes") : otT("js.non")] : [],
        [elementText(e), e.lang, ACTIONS[e.action] || e.action, changeText(e), e.oldValue, e.newValue,
          e.itemKey, e.detail, e.user, e.origin])));
    const csv = "﻿" + lines.map(l => l.map(csvCell).join(";")).join("\r\n") + "\r\n";
    const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
    const a = document.createElement("a");
    a.href = url;
    a.download = "journal-" + box.getAttribute("data-thesaurus") + (wide ? "" : "-" + box.getAttribute("data-concept"))
      + "-" + new Date().toISOString().slice(0, 10) + ".csv";
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }


  // Purge (page du thésaurus) : supprime exactement les lignes filtrées, toutes pages confondues
  function describeFilters(box, st) {
    const f = st.filters;
    const out = [];
    if (f.from || f.to) out.push(f.from ? (f.to ? otT("js.history.periodFromTo", f.from, f.to) : otT("js.history.periodFrom", f.from)) : otT("js.history.periodTo", f.to));
    if (f.element) out.push(otT("js.element2") + (ELEMENTS[f.element] || f.element));
    if (f.action) out.push(otT("js.filter.action") + (ACTIONS[f.action] || f.action));
    if (f.lang) out.push(otT("js.langue2") + f.lang);
    if (f.user) out.push(otT("js.filter.user") + f.user);
    if (f.concept) out.push(otT("js.filter.concept") + f.concept);
    if (f.gone === "1") out.push(otT("js.conceptsSupprimesUniquement"));
    if (f.q) out.push("Texte : " + f.q);
    return out;
  }

  function openPurge(box) {
    const st = box._hist;
    const dlg = box.querySelector(".chg-dialog");
    if (!st || !dlg) return;
    const rows = filtered(box, st);
    if (!rows.length) return;
    const concepts = new Set(rows.map(e => e.conceptId)).size;
    const days = rows.map(e => e.changedAt.slice(0, 10)).sort();
    dlg._ids = rows.map(e => e.id);
    dlg.querySelector(".chg-purge-sum").textContent = otT("js.history.purgeSummary", rows.length, concepts, days[0], days[days.length - 1]);
    const crit = describeFilters(box, st);
    if (st.entries.length >= cap(box)) crit.push(otT("js.seulesLignesChargeesSontConcerneesRelancez"));
    dlg.querySelector(".chg-purge-list").innerHTML = (crit.length ? crit : [otT("js.aucunFiltreToutesLignesChargees")])
      .map(c => "<li>" + esc(c) + "</li>").join("");
    const err = dlg.querySelector(".chg-purge-err");
    err.hidden = true;
    dlg.querySelector('[data-purge="confirm"]').disabled = false;
    if (typeof dlg.showModal === "function") dlg.showModal(); else dlg.setAttribute("open", "");
  }

  function closePurge(dlg) {
    if (typeof dlg.close === "function") dlg.close(); else dlg.removeAttribute("open");
  }

  function confirmPurge(box, dlg) {
    const btn = dlg.querySelector('[data-purge="confirm"]');
    const err = dlg.querySelector(".chg-purge-err");
    btn.disabled = true;
    const ctx = document.body.getAttribute("data-ctx") || "";
    fetch(ctx + "/api/concepts/history/thesaurus/purge", {
      method: "POST", credentials: "same-origin",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify({ thesaurusId: box.getAttribute("data-thesaurus"), ids: dlg._ids || [] })
    })
      .then(r => (r.ok ? r.json() : Promise.reject(r.status)))
      .then(res => {
        closePurge(dlg);
        const note = box.querySelector(".chg-note");
        box._histKey = null;
        load(box);
        if (window.toast) window.toast((res.deleted || 0) + otT("js.ligneSSupprimeeSJournal"));
        else if (note) { note.hidden = false; note.textContent = (res.deleted || 0) + otT("js.ligneSSupprimeeSJournal2"); }
      })
      .catch(status => {
        btn.disabled = false;
        err.hidden = false;
        err.textContent = status === 403 ? otT("js.purgeRefuseeReserveeAuxAdministrateursThesaurus")
          : otT("js.purgeEchoue") + (typeof status === "number" ? " (" + status + ")" : "") + ".";
      });
  }

  const scopeKey = (box) => box.getAttribute("data-thesaurus") + "|" + (box.getAttribute("data-concept") || "*");

  function fill(box, entries) {
    const uniq = (fn) => Array.from(new Set(entries.map(fn).filter(Boolean))).sort((a, b) => a.localeCompare(b, "fr"));
    const set = (name, html) => { const s = box.querySelector('select[data-f="' + name + '"]'); if (s) s.innerHTML = html; };
    // Filtrés par le serveur, l'élément et l'action du thésaurus gardent toutes leurs valeurs possibles
    const all = isThesaurus(box);
    set("element", options(all ? Object.keys(ELEMENTS).sort((a, b) => ELEMENTS[a].localeCompare(ELEMENTS[b], "fr"))
      : uniq(e => e.element), ELEMENTS));
    set("lang", options(uniq(e => e.lang)));
    set("action", options(all ? Object.keys(ACTIONS) : uniq(e => e.action), ACTIONS));
    set("user", options(uniq(e => e.user)));
    // Un rechargement par filtre serveur garde les filtres et le tri en cours ; un autre concept repart de zéro
    const prev = box._hist && box._hist.scope === scopeKey(box) ? box._hist : null;
    box._hist = { entries, scope: scopeKey(box), page: 1,
      sort: prev ? prev.sort : { col: "date", dir: "desc" },
      filters: prev ? prev.filters
        : { from: "", to: "", element: "", lang: "", action: "", user: "", q: "", concept: "", gone: "" } };
    box.querySelectorAll("[data-f]").forEach(el => {
      const name = el.getAttribute("data-f");
      if (el.type === "checkbox") { el.checked = box._hist.filters[name] === "1"; return; }
      el.value = box._hist.filters[name] || "";
      box._hist.filters[name] = el.value; // une valeur absente des nouvelles listes est abandonnée
    });
    render(box);
  }

  function load(box) {
    const same = box._hist && box._hist.scope === scopeKey(box);
    const sent = {};
    serverFilters(box).forEach(n => { sent[n] = same ? box._hist.filters[n] || "" : ""; });
    const key = scopeKey(box) + "|" + JSON.stringify(sent);
    if (box._histKey === key) return;
    box._histKey = key;
    const ctx = document.body.getAttribute("data-ctx") || "";
    const params = new URLSearchParams({ thesaurusId: box.getAttribute("data-thesaurus"),
      lang: box.getAttribute("data-lang") || "fr" });
    if (!isThesaurus(box)) params.set("conceptId", box.getAttribute("data-concept"));
    Object.keys(sent).forEach(n => { if (sent[n]) params.set(n, sent[n]); });
    const url = ctx + "/api/concepts/history" + (isThesaurus(box) ? "/thesaurus" : "") + "?" + params.toString();
    box.classList.add("is-loading");
    fetch(url, { credentials: "same-origin", headers: { Accept: "application/json" } })
      .then(r => (r.ok ? r.json() : []))
      .then(entries => { if (box._histKey === key) fill(box, Array.isArray(entries) ? entries : []); })
      .catch(() => fill(box, []))
      .finally(() => box.classList.remove("is-loading"));
  }

  const ready = (box) => !!box.getAttribute("data-thesaurus") && (isThesaurus(box) || !!box.getAttribute("data-concept"));

  // Le bloc de la fiche est replié par défaut : le journal n'est demandé qu'à la première ouverture.
  // Sans bouton de pliage (page du thésaurus), il est toujours ouvert.
  function isOpen(box) {
    const t = box.querySelector(".chg-toggle");
    return !t || t.getAttribute("aria-expanded") === "true";
  }

  function setOpen(box, open) {
    const t = box.querySelector(".chg-toggle");
    const body = box.querySelector(".chg-body");
    if (t) t.setAttribute("aria-expanded", open ? "true" : "false");
    if (body) body.hidden = !open;
    if (open && ready(box)) load(box);
  }

  function scan() {
    document.querySelectorAll(".chg").forEach(box => {
      if (ready(box) && isOpen(box)) load(box);
    });
  }

  function onFilter(ev) {
    const el = ev.target.closest && ev.target.closest(".chg [data-f]");
    if (!el) return;
    const box = el.closest(".chg");
    if (!box._hist) return;
    const name = el.getAttribute("data-f");
    const value = el.type === "checkbox" ? (el.checked ? "1" : "") : el.value;
    if (box._hist.filters[name] === value) return;
    box._hist.filters[name] = value;
    box._hist.page = 1;
    render(box);
    // Filtres serveur : ils donnent accès aux modifications au-delà des plus récentes
    if (serverFilters(box).indexOf(name) >= 0) {
      clearTimeout(box._histTimer);
      box._histTimer = setTimeout(() => load(box), 350);
    }
  }

  document.addEventListener("input", onFilter);
  document.addEventListener("change", onFilter);
  document.addEventListener("click", (ev) => {
    const toggle = ev.target.closest && ev.target.closest(".chg .chg-toggle");
    if (toggle) {
      const box = toggle.closest(".chg");
      setOpen(box, !isOpen(box));
      return;
    }
    const pageBtn = ev.target.closest && ev.target.closest(".chg [data-page]");
    if (pageBtn) {
      const box = pageBtn.closest(".chg");
      if (!box._hist) return;
      box._hist.page += pageBtn.getAttribute("data-page") === "next" ? 1 : -1;
      render(box);
      const top = box.querySelector(".chg-toggle") || box;
      if (top.getBoundingClientRect().top < 0) top.scrollIntoView({ block: "start" });
      return;
    }
    if (ev.target.closest && ev.target.closest(".chg .chg-export")) {
      exportCsv(ev.target.closest(".chg"));
      return;
    }
    if (ev.target.closest && ev.target.closest(".chg .chg-purge")) {
      openPurge(ev.target.closest(".chg"));
      return;
    }
    const purgeAct = ev.target.closest && ev.target.closest(".chg [data-purge]");
    if (purgeAct) {
      const box = purgeAct.closest(".chg");
      const dlg = purgeAct.closest(".chg-dialog");
      const what = purgeAct.getAttribute("data-purge");
      if (what === "cancel") closePurge(dlg);
      else if (what === "export") exportCsv(box);
      else if (what === "confirm") confirmPurge(box, dlg);
      return;
    }
    const th = ev.target.closest && ev.target.closest(".chg th[data-col]");
    if (!th) return;
    const box = th.closest(".chg");
    if (!box._hist) return;
    const col = th.getAttribute("data-col");
    const s = box._hist.sort;
    s.dir = s.col === col && s.dir === "desc" ? "asc" : "desc";
    s.col = col;
    box._hist.page = 1;
    render(box);
  });

  // La fiche est remplacée à chaque ajax : on recharge l'historique du nouveau concept
  const ajax = (window.faces && faces.ajax) || (window.jsf && jsf.ajax);
  if (ajax && typeof ajax.addOnEvent === "function") {
    ajax.addOnEvent((data) => { if (data.status === "success") requestAnimationFrame(scan); });
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", scan);
  else scan();
})();
