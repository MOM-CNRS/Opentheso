/*
 * Vue grand public, visiteur : la barre de gauche (outils pro) est masquée et remplacée par le bandeau #pvTop
 * (retour aux résultats, langue de l'interface, connexion). La vue est lue dans #cvViewState (detail.xhtml),
 * remis à jour par chaque rendu ajax de la fiche.
 */
(function () {
  "use strict";

  const LAST_SEARCH = "ph.lastSearch";

  function syncPublicChrome() {
    const s = document.getElementById("cvViewState");
    const on = !!(s && s.getAttribute("data-public") === "1" && s.getAttribute("data-connected") !== "1");
    document.body.classList.toggle("is-public-view", on && !!document.getElementById("pvTop"));
    placeLoginPop();
    syncBandHeight();
  }

  /** Hauteur du bandeau (1 ou 2 lignes) : l'arbre en tiroir s'ouvre dessous, les boutons Arbre / Fiche restent visibles. */
  function syncBandHeight() {
    const top = document.getElementById("pvTop");
    const h = top && document.body.classList.contains("is-public-view") ? Math.round(top.getBoundingClientRect().bottom) : 0;
    document.documentElement.style.setProperty("--pv-top-h", Math.max(0, h) + "px");
  }

  /** Formulaire de connexion de la barre (masquée en vue publique), placé sous « Se connecter ». */
  function placeLoginPop() {
    const pop = document.getElementById("menu-login");
    const btn = document.querySelector("#pvTop .pv-login");
    if (!pop) return;
    if (!document.body.classList.contains("is-public-view") || !btn) {
      pop.style.top = pop.style.right = "";
      return;
    }
    const r = btn.getBoundingClientRect();
    pop.style.top = Math.round(r.bottom + 8) + "px";
    pop.style.right = Math.max(12, Math.round(window.innerWidth - r.right)) + "px";
  }

  function initLoginButton() {
    const btn = document.querySelector("#pvTop .pv-login");
    if (!btn) return;
    btn.addEventListener("click", (e) => {
      // Sans vue publique (ou sans formulaire), le lien mène à l'accueil pro avec le formulaire ouvert
      const pop = document.getElementById("menu-login");
      if (!document.body.classList.contains("is-public-view") || !pop || typeof openLoginMenu !== "function") return;
      e.preventDefault();
      // Sinon le clic, hors de la barre, refermerait aussitôt le formulaire
      e.stopPropagation();
      if (pop.classList.contains("is-open")) {
        if (typeof closeAccountMenu === "function") closeAccountMenu();
        btn.setAttribute("aria-expanded", "false");
        return;
      }
      openLoginMenu();
      placeLoginPop();
      btn.setAttribute("aria-expanded", "true");
      const user = document.getElementById("previewLoginUser");
      if (user) window.setTimeout(() => user.focus(), 30);
    });
    window.addEventListener("resize", () => { placeLoginPop(); syncBandHeight(); });
    const top = document.getElementById("pvTop");
    if (top && typeof ResizeObserver === "function") new ResizeObserver(syncBandHeight).observe(top);
  }

  function initBand() {
    const back = document.getElementById("pvBack");
    if (back) {
      let last = "";
      try { last = sessionStorage.getItem(LAST_SEARCH) || ""; } catch (e) { /* stockage indisponible */ }
      // Seulement une adresse de cette application (jamais une adresse externe)
      if (last && last.charAt(0) === "/" && last.charAt(1) !== "/") {
        back.href = last;
        back.hidden = false;
      }
    }
    const sel = document.getElementById("pvUiLang");
    if (sel) {
      sel.value = sel.getAttribute("data-current") || "fr";
      sel.addEventListener("change", () => {
        if (typeof clickPreviewJsf === "function" && document.getElementById("previewUiLangGo")) {
          clickPreviewJsf("previewUiLangGo", { previewUiLangCode: sel.value });
        }
      });
    }
  }

  document.addEventListener("DOMContentLoaded", () => {
    initBand();
    initLoginButton();
    syncPublicChrome();
    const api = window.faces && faces.ajax && typeof faces.ajax.addOnEvent === "function" ? faces.ajax
      : window.jsf && jsf.ajax && typeof jsf.ajax.addOnEvent === "function" ? jsf.ajax : null;
    if (api) {
      api.addOnEvent((data) => {
        if (data && data.status === "success") syncPublicChrome();
      });
    }
  });
})();
