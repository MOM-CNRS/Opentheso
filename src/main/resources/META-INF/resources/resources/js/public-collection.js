/*
 * Fiche collection grand public : même présentation que la fiche concept publique (.cvp).
 * La fiche collection est dessinée côté navigateur (collections-arbre.js → renderCollectionDetail) ;
 * la vue à utiliser (public / pro) et les libellés viennent de #cvViewState (detail.xhtml).
 * Tout texte venant du serveur passe par escapeHtml.
 */

function cvViewState() {
  return document.getElementById("cvViewState");
}

/** La fiche publique remplace-t-elle la fiche pro (réglage du thésaurus, choix du visiteur) ? */
function collectionPublicMode() {
  const s = cvViewState();
  return !!(s && s.getAttribute("data-public") === "1");
}

function cvViewMsg(key, ...args) {
  const s = cvViewState();
  const pattern = (s && s.getAttribute("data-msg-" + key)) || "";
  return pattern.replace(/\{(\d+)(?:,[^}]*)?\}/g, (_, i) => (args[Number(i)] !== undefined ? String(args[Number(i)]) : ""));
}

/** « {0,choice,1#1 langue|1<{0} langues} » : forme simple de MessageFormat pour un nombre (accolades imbriquées). */
function cvViewChoice(key, n) {
  const s = cvViewState();
  const pattern = (s && s.getAttribute("data-msg-" + key)) || "";
  const open = pattern.indexOf("{0,choice,");
  if (open < 0) return cvViewMsg(key, n);
  let depth = 0;
  let close = -1;
  for (let i = open; i < pattern.length; i++) {
    if (pattern[i] === "{") depth++;
    else if (pattern[i] === "}" && --depth === 0) { close = i; break; }
  }
  if (close < 0) return cvViewMsg(key, n);
  let chosen = "";
  pattern.slice(open + "{0,choice,".length, close).split("|").forEach((part) => {
    const sep = part.match(/^(-?\d+)([#<])([\s\S]*)$/);
    if (!sep) return;
    const limit = Number(sep[1]);
    if ((sep[2] === "#" && n >= limit) || (sep[2] === "<" && n > limit)) chosen = sep[3];
  });
  return pattern.slice(0, open) + chosen.replace(/\{0\}/g, String(n)) + pattern.slice(close + 1);
}

/** Bouton « Voir comme le public » / « Vue simplifiée » dans l'en-tête de la fiche collection pro. */
function collectionProSwitchHtml() {
  const s = cvViewState();
  if (!s || s.getAttribute("data-switch") !== "1") return "";
  return '<button type="button" class="bo-btn ghost sm cv-public-switch" data-act="cv-view-public">'
    + '<svg viewBox="0 0 24 24" aria-hidden="true" focusable="false"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/></svg>'
    + "<span>" + escapeHtml(cvViewMsg("to-public")) + "</span></button>";
}

const CVP_PUBLIC_NOTES = [["scopeNote", "note-scope"], ["example", "note-example"], ["note", "note-note"]];

function collectionPublicHtml(data) {
  const s = cvViewState();
  const connected = !!(s && s.getAttribute("data-connected") === "1");
  const canSwitch = !!(s && s.getAttribute("data-switch") === "1");
  const lang = String(data.lang || "").trim();
  const sameLang = (code) => {
    const a = String(code || "").trim().toLowerCase().split(/[-_]/)[0];
    return !a || a === lang.toLowerCase().split(/[-_]/)[0];
  };
  const notes = (Array.isArray(data.notes) ? data.notes : []).filter((n) => n && n.value && sameLang(n.lang));
  const definitions = notes.filter((n) => n.typeCode === "definition");
  const translations = (Array.isArray(data.translations) ? data.translations : [])
    .filter((tr) => tr && tr.lang && tr.value && String(tr.value).trim() && !sameLang(tr.lang));
  const members = Array.isArray(data.members) ? data.members : [];
  const total = Number.isInteger(data.memberCount) ? data.memberCount : members.length;
  const dir = typeof collectionTextDirection === "function" ? collectionTextDirection(lang) : "ltr";

  let html = '<div class="cv cvp is-on is-collection" data-id="' + escapeHtml(data.groupId) + '">';
  if (connected) {
    html += '<div class="cvp-preview-bar" role="status">'
      + '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/></svg>'
      + "<span>" + escapeHtml(cvViewMsg("preview-bar")) + "</span>"
      + '<button type="button" class="cvp-preview-back cvp-linkbtn" data-act="cv-view-pro">' + escapeHtml(cvViewMsg("back-to-pro")) + "</button></div>";
  }

  html += '<article class="cvp-hero is-text-only"><div class="cvp-hero-main">';
  html += '<div class="cvp-tags"><span class="cvp-kind is-coll">'
    + '<svg class="cvp-facet-ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7h6l2 2h8v10H4z"/></svg>'
    + escapeHtml(cvViewMsg("kind")) + "</span>";
  const th = s ? s.getAttribute("data-thesaurus") : "";
  if (th) html += '<span class="cvp-tag">' + escapeHtml(th) + "</span>";
  html += "</div>";
  html += '<h1 class="cvp-title" lang="' + escapeHtml(lang) + '" dir="' + dir + '">' + escapeHtml(dashText(data.label)) + "</h1>";
  if (definitions.length) {
    definitions.forEach((d) => {
      html += '<p class="cvp-def" lang="' + escapeHtml(lang) + '" dir="' + dir + '">' + escapeHtml(d.value) + "</p>";
    });
  } else if (total > 0) {
    html += '<p class="cvp-def">' + escapeHtml(cvViewMsg("lead", total)) + "</p>";
  }
  html += '<dl class="cvp-facts">'
    + '<div class="cvp-fact"><dt>' + escapeHtml(cvViewMsg("terms")) + "</dt><dd>" + total + "</dd></div>"
    + '<div class="cvp-fact"><dt>' + escapeHtml(cvViewMsg("available")) + "</dt><dd>"
    + escapeHtml(cvViewChoice("langcount", translations.length + 1)) + "</dd></div></dl>";
  if (data.arkId) {
    html += '<div class="cvp-uri"><span class="cvp-uri-l">' + escapeHtml(cvViewMsg("permalink")) + "</span>"
      + '<span class="cvp-uri-v">' + escapeHtml(data.arkId) + "</span>"
      + '<button type="button" class="cvp-btn" data-act="copy" data-copy="' + escapeHtml(data.arkId) + '">'
      + '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="9" y="9" width="12" height="12" rx="2"/><path d="M5 15V5a2 2 0 0 1 2-2h10"/></svg></button></div>';
  }
  html += "</div></article>";

  // Termes de la collection
  html += '<section class="cvp-card" aria-labelledby="cvpCollMembersT"><h2 id="cvpCollMembersT" class="cvp-h2">'
    + escapeHtml(cvViewMsg("members")) + "</h2>";
  if (!members.length) {
    html += '<p class="cvp-lead">' + escapeHtml(cvViewMsg("empty")) + "</p>";
  } else {
    const shown = members.slice(0, collectionMembersVisible);
    html += '<ul class="cvp-members">';
    shown.forEach((m) => {
      const id = m.conceptId || "";
      html += '<li><a href="thesaurus/consultation.xhtml?id=' + encodeURIComponent(id) + '" data-act="open" data-id="'
        + escapeHtml(id) + '" data-type="concept">' + escapeHtml(m.label || id) + "</a></li>";
    });
    html += "</ul>";
    if (members.length > shown.length) {
      html += '<button type="button" class="cvp-more cvp-linkbtn" data-act="coll-mem-more">'
        + escapeHtml(cvViewMsg("more-terms", members.length - shown.length)) + "</button>";
    }
  }
  html += "</section>";

  // En savoir plus
  const groups = CVP_PUBLIC_NOTES
    .map(([type, key]) => ({ title: cvViewMsg(key), items: notes.filter((n) => n.typeCode === type) }))
    .filter((g) => g.items.length);
  if (groups.length) {
    html += '<section class="cvp-card"><h2 class="cvp-h2">' + escapeHtml(cvViewMsg("more")) + "</h2>";
    groups.forEach((g) => {
      html += '<div class="cvp-note"><h3 class="cvp-h3">' + escapeHtml(g.title) + "</h3>";
      g.items.forEach((n) => {
        html += '<p class="cvp-note-b" lang="' + escapeHtml(lang) + '">' + escapeHtml(n.value) + "</p>";
      });
      html += "</div>";
    });
    html += "</section>";
  }

  // Autres langues : même action que la fiche pro (change la langue des libellés)
  if (translations.length) {
    html += '<section class="cvp-block"><h2 class="cvp-h2">' + escapeHtml(cvViewMsg("other-langs")) + '</h2><div class="cvp-langs">';
    translations.forEach((tr) => {
      const code = String(tr.lang).trim();
      const meta = typeof collectionLangMeta === "function" ? collectionLangMeta(code) : {};
      const name = (meta && meta.name) || code;
      html += '<button type="button" class="cvp-lang" data-act="term-lang" data-lang="' + escapeHtml(code) + '"'
        + ' title="' + escapeHtml(cvViewMsg("read-in", name)) + '">'
        + '<span class="cvp-lang-n">' + escapeHtml(name) + "</span>"
        + '<span class="cvp-lang-v" lang="' + escapeHtml(code) + '">' + escapeHtml(tr.value) + "</span></button>";
    });
    html += "</div></section>";
  }

  html += '<footer class="cvp-foot"><span></span>';
  if (canSwitch && !connected) {
    html += '<button type="button" class="cvp-switch cvp-linkbtn" data-act="cv-view-pro">' + escapeHtml(cvViewMsg("to-pro")) + "</button>";
  }
  html += "</footer></div>";
  return html;
}

/** Bascule public / pro depuis une fiche collection : même action serveur que la fiche concept. */
document.addEventListener("click", (e) => {
  const t = e.target.closest("[data-act='cv-view-public'], [data-act='cv-view-pro']");
  if (!t) return;
  e.preventDefault();
  const id = t.getAttribute("data-act") === "cv-view-public" ? "cvShowPublicGo" : "cvShowProGo";
  const btn = document.getElementById("previewDetailForm:" + id);
  if (btn) btn.click();
});

/** Après la bascule, #cvViewState est à jour : la fiche collection affichée est redessinée. */
window.onCvViewSwitch = function (data) {
  if (!data || data.status !== "success") return;
  if (typeof state !== "undefined" && state.view === "collection"
      && typeof collectionFiche !== "undefined" && collectionFiche
      && typeof renderCollectionDetail === "function") {
    renderCollectionDetail(collectionFiche);
  }
};
