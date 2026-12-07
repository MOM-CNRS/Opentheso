/*
 * Accueil grand public : recherche dans tous les thésaurus publics.
 * L'état (texte, filtres) est dans l'adresse (?q=…&scope=…) : retour arrière et partage d'un lien fonctionnent.
 * Tout texte venant du serveur est posé avec textContent (jamais innerHTML).
 */
(function () {
  "use strict";

  const main = document.getElementById("phMain");
  if (!main) return;

  const PAGE = 10;
  const MAX = 20;
  const cfg = main.dataset;
  const $ = (id) => document.getElementById(id);
  const hero = $("phHero");
  const thesauriSection = $("phThesauri");
  const results = $("phResults");
  const topForm = $("phTopForm");
  const topQ = $("phTopQ");
  const homeQ = $("phQ");

  const state = { q: "", scope: "all", lang: cfg.ui || "all", domain: "", without: new Set(), limit: PAGE };
  let lastResponse = null;
  let requestId = 0;

  function msg(key, ...args) {
    const pattern = cfg[key] || "";
    return pattern.replace(/\{(\d+)\}/g, (_, i) => (args[Number(i)] !== undefined ? String(args[Number(i)]) : ""));
  }

  function el(tag, cls, text) {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined && text !== null) node.textContent = text;
    return node;
  }

  /* ---------- adresse <-> état ---------- */

  function readUrl() {
    const p = new URLSearchParams(location.search);
    state.q = (p.get("q") || "").trim();
    state.scope = ["pref", "alt", "def"].includes(p.get("scope")) ? p.get("scope") : "all";
    state.lang = p.get("lang") || (cfg.ui || "all");
    state.domain = p.get("domain") || "";
    state.without = new Set((p.get("sans") || "").split(",").filter(Boolean));
    state.limit = PAGE;
  }

  function writeUrl(push) {
    const p = new URLSearchParams();
    if (state.q) p.set("q", state.q);
    if (state.scope !== "all") p.set("scope", state.scope);
    if (state.lang && state.lang !== (cfg.ui || "all")) p.set("lang", state.lang);
    if (state.domain) p.set("domain", state.domain);
    if (state.without.size) p.set("sans", Array.from(state.without).join(","));
    const url = location.pathname + (p.toString() ? "?" + p.toString() : "");
    // ?ui= ne sert qu'au rechargement : il n'est pas réécrit
    if (push) history.pushState(null, "", url);
    else history.replaceState(null, "", url);
    // Pour le lien « Retour aux résultats » des fiches (public-chrome.js)
    try {
      if (state.q) sessionStorage.setItem("ph.lastSearch", url);
      else sessionStorage.removeItem("ph.lastSearch");
    } catch (e) { /* stockage indisponible */ }
  }

  /* ---------- affichage : accueil ou résultats ---------- */

  function showHome() {
    hero.hidden = false;
    thesauriSection.hidden = false;
    results.hidden = true;
    topForm.hidden = true;
    homeQ.value = state.q;
    syncControls();
  }

  function showResults() {
    hero.hidden = true;
    thesauriSection.hidden = true;
    results.hidden = false;
    topForm.hidden = false;
    topQ.value = state.q;
    syncControls();
  }

  function syncControls() {
    document.querySelectorAll("[data-scope]").forEach((b) => {
      const on = b.getAttribute("data-scope") === state.scope;
      b.classList.toggle("is-on", on);
      b.setAttribute("aria-pressed", on ? "true" : "false");
    });
    document.querySelectorAll("select[data-filter='lang']").forEach((s) => {
      s.value = Array.from(s.options).some((o) => o.value === state.lang) ? state.lang : "all";
    });
    const dom = $("phDomRes");
    if (dom) dom.value = state.domain;
  }

  /* ---------- dernière réponse gardée pour le retour depuis une fiche ---------- */

  // La réponse affichée est gardée dans l'onglet (sessionStorage) : en revenant d'une fiche, la liste
  // réapparaît sans relancer la recherche. Toute autre action (nouvelle recherche, filtre, rechargement
  // de la page) interroge le serveur. Au-delà de RESUME_MAX_AGE, la recherche est relancée.
  const RESUME_KEY = "ph.lastResults";
  const RESUME_MAX_AGE = 10 * 60 * 1000;

  function resumeKey() {
    return JSON.stringify([state.q, state.scope, state.lang, state.domain,
      Array.from(state.without).sort(), cfg.ui || ""]);
  }

  function saveResults(data) {
    try {
      sessionStorage.setItem(RESUME_KEY, JSON.stringify({
        key: resumeKey(), limit: state.limit, at: Date.now(), scrollY: 0, data: data
      }));
    } catch (e) { /* stockage plein ou indisponible : rien n'est gardé */ }
  }

  function readSaved() {
    try {
      const saved = JSON.parse(sessionStorage.getItem(RESUME_KEY) || "null");
      if (!saved || saved.key !== resumeKey() || !saved.data) return null;
      if (!(Date.now() - saved.at < RESUME_MAX_AGE)) return null;
      return saved;
    } catch (e) {
      return null;
    }
  }

  function saveScroll() {
    try {
      const saved = JSON.parse(sessionStorage.getItem(RESUME_KEY) || "null");
      if (!saved || results.hidden) return;
      saved.scrollY = window.scrollY;
      sessionStorage.setItem(RESUME_KEY, JSON.stringify(saved));
    } catch (e) { /* rien */ }
  }

  /** Retour arrière ou lien « Retour aux résultats » : la liste gardée, si c'est la même recherche. */
  function resume() {
    if (state.q.length < 2) return false;
    const saved = readSaved();
    if (!saved) return false;
    showResults();
    ++requestId;
    state.limit = saved.limit || PAGE;
    lastResponse = saved.data;
    render(saved.data);
    results.removeAttribute("aria-busy");
    requestAnimationFrame(() => window.scrollTo(0, saved.scrollY || 0));
    return true;
  }

  /* ---------- recherche ---------- */

  function search() {
    if (state.q.length < 2) {
      showHome();
      return;
    }
    showResults();
    const id = ++requestId;
    const p = new URLSearchParams({ q: state.q, scope: state.scope, ui: cfg.ui || "", limit: String(state.limit) });
    if (state.lang && state.lang !== "all") p.set("lang", state.lang);
    if (state.domain) p.set("domain", state.domain);
    if (state.without.size && lastResponse) {
      const keep = lastResponse.thesauri.map((t) => t.id).filter((tid) => !state.without.has(tid));
      // Tous décochés : un identifiant qui n'existe pas, donc aucun résultat
      p.set("thesauri", keep.length ? keep.join(",") : "-");
    }
    $("phStatus").textContent = msg("msgLoading");
    results.setAttribute("aria-busy", "true");
    fetch(cfg.api + "?" + p.toString(), { headers: { Accept: "application/json" } })
      .then((r) => {
        if (!r.ok) throw new Error(String(r.status));
        return r.json();
      })
      .then((data) => {
        if (id !== requestId) return;
        const needsFilter = state.without.size > 0 && !p.has("thesauri") && (data.thesauri || []).length > 0;
        lastResponse = data;
        if (needsFilter) {
          // Adresse partagée avec « sans=… » : la liste des thésaurus est connue, on relance avec le filtre
          search();
          return;
        }
        render(data);
        saveResults(data);
      })
      .catch(() => {
        if (id !== requestId) return;
        $("phStatus").textContent = msg("msgError");
      })
      .finally(() => {
        if (id === requestId) results.removeAttribute("aria-busy");
      });
  }

  function render(data) {
    $("phStatus").textContent = "";
    const hits = data.hits || [];
    const thesauri = data.thesauri || [];
    const shownTh = new Set(hits.map((h) => h.thesaurusId)).size;
    const title = $("phResT");
    title.textContent = data.total === 1
      ? msg("msgSummaryOne", state.q, shownTh)
      : msg("msgSummary", data.total, state.q, shownTh);
    document.title = title.textContent + " — Opentheso";

    renderThesaurusFilter(thesauri);
    renderActive();

    const list = $("phHits");
    list.replaceChildren();
    hits.forEach((hit) => list.appendChild(hitItem(hit)));
    $("phNone").hidden = hits.length > 0;
    $("phMore").hidden = !(data.truncated && state.limit < MAX);
  }

  function ficheUrl(hit) {
    const p = new URLSearchParams({ idt: hit.thesaurusId, idc: hit.conceptId });
    // La fiche s'ouvre dans la langue cherchée (le thésaurus l'ignore s'il ne la possède pas)
    if (state.lang && state.lang !== "all") p.set("lang", state.lang);
    if (cfg.publicFiche === "1") {
      p.set("vue", "public");
      p.set("src", "accueil");
    }
    return cfg.base + "?" + p.toString();
  }

  function hitItem(hit) {
    const li = el("li");
    const a = el("a", "ph-hit");
    a.href = ficheUrl(hit);
    const body = el("div", "ph-hit-b");
    const head = el("div", "ph-hit-h");
    head.appendChild(el("span", "ph-hit-l", hit.label));
    head.appendChild(el("span", "ph-hit-th", hit.thesaurusName));
    if (hit.deprecated) head.appendChild(el("span", "ph-hit-dep", msg("msgDeprecated")));
    body.appendChild(head);
    if (hit.path) body.appendChild(el("span", "ph-hit-p", hit.path.split(" · ").join(" › ")));
    if (hit.definition) body.appendChild(el("span", "ph-hit-d", hit.definition));
    if (hit.match === "alt" && hit.via) body.appendChild(el("span", "ph-hit-via", msg("msgAlt", hit.via)));
    else if (hit.match === "def") body.appendChild(el("span", "ph-hit-via", msg("msgDef")));
    a.appendChild(body);
    if (hit.image) {
      const fig = el("span", "ph-hit-img");
      const img = el("img");
      img.src = hit.image;
      img.alt = "";
      img.loading = "lazy";
      img.addEventListener("error", () => fig.remove(), { once: true });
      fig.appendChild(img);
      a.appendChild(fig);
    }
    li.appendChild(a);
    return li;
  }

  function renderThesaurusFilter(thesauri) {
    const box = $("phThList");
    box.replaceChildren();
    $("phThFilter").hidden = thesauri.length < 2 && state.without.size === 0;
    thesauri.forEach((t) => {
      const label = el("label", "ph-check");
      const input = el("input");
      input.type = "checkbox";
      input.checked = !state.without.has(t.id);
      input.addEventListener("change", () => {
        if (input.checked) state.without.delete(t.id);
        else state.without.add(t.id);
        state.limit = PAGE;
        writeUrl(true);
        search();
      });
      label.appendChild(input);
      label.appendChild(el("span", "ph-check-n", t.name));
      label.appendChild(el("span", "ph-check-c", String(t.count)));
      box.appendChild(label);
    });
  }

  function renderActive() {
    const box = $("phActive");
    box.replaceChildren();
    const add = (text, clear) => {
      const b = el("button", "ph-pill");
      b.type = "button";
      b.appendChild(el("span", null, text));
      b.appendChild(el("span", "ph-pill-x", "×"));
      b.setAttribute("aria-label", text + " — " + msg("msgRemove"));
      b.addEventListener("click", () => { clear(); state.limit = PAGE; writeUrl(true); search(); });
      box.appendChild(b);
    };
    if (state.scope !== "all") {
      const btn = document.querySelector(".ph-row[data-scope='" + state.scope + "']");
      add(msg("msgIn", btn ? btn.textContent.trim() : state.scope), () => { state.scope = "all"; });
    }
    if (state.domain) add(msg("msgDomain", state.domain), () => { state.domain = ""; });
    if (state.lang && state.lang !== "all" && state.lang !== (cfg.ui || "all")) {
      const sel = $("phLangRes");
      const opt = sel ? Array.from(sel.options).find((o) => o.value === state.lang) : null;
      add(msg("msgLang", opt ? opt.textContent : state.lang), () => { state.lang = cfg.ui || "all"; });
    }
    const names = new Map(((lastResponse && lastResponse.thesauri) || []).map((t) => [t.id, t.name]));
    state.without.forEach((tid) => add(msg("msgWithout", names.get(tid) || tid), () => { state.without.delete(tid); }));
    box.hidden = !box.children.length;
  }

  /* ---------- liste des vocabulaires : filtre et affichage par tranches ---------- */

  const TH_PAGE = 24;
  const cards = Array.from(document.querySelectorAll("#phCards > li"));
  const thQ = $("phThQ");
  let thDomain = "";
  let thShown = TH_PAGE;

  function fold(value) {
    return (value || "").toLowerCase().normalize("NFD").replace(/\p{M}/gu, "").replace(/\s+/g, " ").trim();
  }

  const cardText = cards.map((li) => fold(li.textContent));

  /** Domaine choisi + mots tapés (nom, organisme, domaine, langues), puis les TH_PAGE premiers seulement. */
  function applyCards() {
    const words = fold(thQ ? thQ.value : "").split(" ").filter(Boolean);
    let matching = 0;
    cards.forEach((li, i) => {
      const doms = (li.getAttribute("data-domains") || "").split("|");
      const ok = (!thDomain || doms.includes(thDomain)) && words.every((w) => cardText[i].includes(w));
      if (ok) matching++;
      li.hidden = !ok || matching > thShown;
    });
    $("phThMore").hidden = matching <= thShown;
    $("phThNone").hidden = matching > 0 || cards.length === 0;
    const count = $("phThCount");
    if (count) count.textContent = msg("msgThShown", Math.min(matching, thShown), matching);
  }

  if (thQ) {
    thQ.addEventListener("input", () => { thShown = TH_PAGE; applyCards(); });
  }
  $("phThMore").addEventListener("click", () => { thShown += TH_PAGE; applyCards(); });
  applyCards();

  /* ---------- événements ---------- */

  function submit(input) {
    const q = input.value.trim();
    if (q.length < 2) {
      $("phStatus").textContent = msg("msgShort");
      input.focus();
      return;
    }
    state.q = q;
    state.limit = PAGE;
    state.without.clear();
    writeUrl(true);
    search();
    if (input === homeQ) $("phResT").focus();
  }

  $("phForm").addEventListener("submit", (e) => { e.preventDefault(); submit(homeQ); });
  topForm.addEventListener("submit", (e) => { e.preventDefault(); submit(topQ); });

  document.addEventListener("click", (e) => {
    const scopeBtn = e.target.closest("[data-scope]");
    if (scopeBtn) {
      state.scope = scopeBtn.getAttribute("data-scope");
      state.limit = PAGE;
      syncControls();
      if (!results.hidden) { writeUrl(true); search(); }
      return;
    }
    const domainBtn = e.target.closest("[data-domain]");
    if (domainBtn) {
      const dom = domainBtn.getAttribute("data-domain");
      document.querySelectorAll("[data-domain]").forEach((b) => {
        const on = b === domainBtn;
        b.classList.toggle("is-on", on);
        b.setAttribute("aria-pressed", on ? "true" : "false");
      });
      thDomain = dom || "";
      thShown = TH_PAGE;
      applyCards();
      return;
    }
    const act = e.target.closest("[data-act]");
    if (!act) return;
    const name = act.getAttribute("data-act");
    if (name === "reset") {
      state.scope = "all";
      state.domain = "";
      state.lang = cfg.ui || "all";
      state.without.clear();
      state.limit = PAGE;
      writeUrl(true);
      search();
    } else if (name === "home") {
      e.preventDefault();
      state.q = "";
      writeUrl(true);
      showHome();
      homeQ.focus();
    }
  });

  document.querySelectorAll("select[data-filter]").forEach((sel) => {
    sel.addEventListener("change", () => {
      if (sel.getAttribute("data-filter") === "lang") state.lang = sel.value;
      else state.domain = sel.value;
      state.limit = PAGE;
      syncControls();
      if (!results.hidden) { writeUrl(true); search(); }
    });
  });

  $("phFiltersBtn").addEventListener("click", () => {
    const panel = $("phFilters");
    const open = !panel.classList.contains("is-open");
    panel.classList.toggle("is-open", open);
    $("phFiltersBtn").setAttribute("aria-expanded", open ? "true" : "false");
    if (open) panel.scrollIntoView({ behavior: "smooth", block: "start" });
  });

  $("phMore").addEventListener("click", () => {
    state.limit = Math.min(MAX, state.limit + PAGE);
    search();
  });

  // Langue de l'interface : rechargement de la page avec ?ui=xx, la recherche en cours est gardée
  const uiSel = $("phUiLang");
  if (uiSel) {
    uiSel.value = cfg.ui || "fr";
    uiSel.addEventListener("change", () => {
      const p = new URLSearchParams(location.search);
      p.set("ui", uiSel.value);
      // La langue des libellés suit la nouvelle langue d'interface, sauf choix explicite
      if (state.lang === (cfg.ui || "all")) p.delete("lang");
      location.assign(location.pathname + "?" + p.toString());
    });
  }

  // Connexion : formulaire sous « Se connecter » (même formulaire que la barre de gauche)
  const loginBtn = $("phLoginBtn");
  const loginPop = $("menu-login");
  function setLogin(open, forgot) {
    if (!loginPop || !loginBtn) return;
    loginPop.classList.toggle("is-open", open);
    loginPop.classList.toggle("is-forgot", !!forgot);
    loginBtn.setAttribute("aria-expanded", open ? "true" : "false");
    if (open) {
      const field = $(forgot ? "previewForgotMail" : "previewLoginUser");
      if (field) window.setTimeout(() => field.focus(), 30);
    }
  }
  if (loginBtn && loginPop) {
    loginBtn.addEventListener("click", (e) => {
      e.preventDefault();
      setLogin(!loginPop.classList.contains("is-open"), false);
    });
    document.addEventListener("click", (e) => {
      const act = e.target.closest("[data-act='login-forgot'], [data-act='login-forgot-back']");
      if (act && loginPop.contains(act)) {
        e.preventDefault();
        setLogin(true, act.getAttribute("data-act") === "login-forgot");
        return;
      }
      if (loginPop.classList.contains("is-open") && !loginPop.contains(e.target) && !loginBtn.contains(e.target)) setLogin(false);
    });
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape" && loginPop.classList.contains("is-open")) { setLogin(false); loginBtn.focus(); }
    });
    if (loginPop.classList.contains("is-open")) setLogin(true, false);
  }
  // Entrée dans un champ : comme un clic sur le bouton (celui-ci est un lien JSF, pas un bouton d'envoi)
  document.addEventListener("keydown", (e) => {
    if (e.key !== "Enter" || e.repeat || e.isComposing) return;
    const form = e.target.closest && e.target.closest("#previewLoginForm, #previewForgotForm");
    if (!form) return;
    const go = form.querySelector(".login-go");
    if (!go || go.classList.contains("is-busy")) return;
    e.preventDefault();
    go.classList.add("is-busy");
    go.click();
  });

  // Rendu ajax du formulaire « mot de passe oublié » : il reste affiché
  window.onPreviewForgotAjax = function (data) {
    if (data && data.status === "success") setLogin(true, true);
  };

  window.addEventListener("popstate", () => { readUrl(); if (!resume()) search(); });
  // Position dans la liste, retrouvée au retour depuis la fiche
  window.addEventListener("pagehide", saveScroll);

  readUrl();
  if (state.q.length >= 2) {
    try { sessionStorage.setItem("ph.lastSearch", location.pathname + location.search); } catch (e) { /* stockage indisponible */ }
    // Rechargement de la page (F5) : toujours une recherche neuve
    const nav = (performance.getEntriesByType && performance.getEntriesByType("navigation")[0]) || {};
    if (nav.type === "reload" || !resume()) search();
  }
  else showHome();
})();
