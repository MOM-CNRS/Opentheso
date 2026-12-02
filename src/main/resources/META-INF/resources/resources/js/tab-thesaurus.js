/**
 * OpenTheso — chaque onglet garde son thésaurus.
 * Le serveur épingle le thésaurus dans l'état de la vue JSF de l'onglet (ThesaurusContext) ; une nouvelle page,
 * elle, part du dernier thésaurus choisi dans la session, peut-être dans un autre onglet. On ajoute donc
 * idt=<thésaurus de cet onglet> aux navigations internes qui n'en portent pas (liens et go()).
 */
"use strict";

(function () {
  const tabThesaurus = () => document.body && document.body.getAttribute("data-thesaurus");

  // Pages de l'application (pas l'API, les ressources, la connexion ni les liens externes)
  function withTabThesaurus(url) {
    const idt = tabThesaurus();
    if (!idt || url == null) return url;
    let target;
    try {
      // Les pages ont un <base href="/contexte/"> : un lien relatif se résout par rapport à elle, pas à l'URL de la page
      target = new URL(String(url), document.baseURI);
    } catch (e) {
      return url;
    }
    if (target.origin !== location.origin) return url;
    const ctx = document.body.getAttribute("data-ctx") || "";
    const path = target.pathname.slice(ctx.length) || "/";
    const page = path === "/" || /\.xhtml$/.test(path) || /^\/(toolbox|setting|admin|candidat|graph)\//.test(path);
    if (!page || /^\/(api|openapi|resources|jakarta\.faces\.resource|javax\.faces\.resource|login|logout|oauth2)\b/.test(path)) return url;
    if (target.searchParams.has("idt")) return url;
    target.searchParams.set("idt", idt);
    return target.pathname + target.search + target.hash;
  }
  window.withTabThesaurus = withTabThesaurus;

  // Liens : réécrits juste avant de suivre (clic, clic du milieu, Ctrl/Cmd-clic)
  function rewrite(ev) {
    const a = ev.target.closest && ev.target.closest("a[href]");
    if (!a || a.hasAttribute("download") || a.getAttribute("href").charAt(0) === "#") return;
    const next = withTabThesaurus(a.getAttribute("href"));
    if (next !== a.getAttribute("href")) a.setAttribute("href", next);
  }
  document.addEventListener("click", rewrite, true);
  document.addEventListener("auxclick", rewrite, true);

  // go(url) des scripts de l'application
  function wrapGo() {
    if (typeof window.go !== "function" || window.go._tabThesaurus) return;
    const original = window.go;
    const wrapped = function (url) {
      return original.call(this, withTabThesaurus(url));
    };
    wrapped._tabThesaurus = true;
    window.go = wrapped;
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", wrapGo);
  else wrapGo();
})();
