/*
 * Aide contextuelle des fenêtres d'action (includes/help-toggle.xhtml + includes/help-panel.xhtml).
 * Le bouton « ? » ouvre ou ferme le panneau ; le choix est mémorisé par type d'aide dans le navigateur
 * (localStorage ot.help.<clé>), pour qu'un habitué ne le revoie plus et qu'un débutant le garde ouvert.
 */
(function () {
  "use strict";

  function storageKey(panel) {
    return "ot.help." + (panel.getAttribute("data-help-key") || panel.id);
  }

  function read(panel) {
    try { return localStorage.getItem(storageKey(panel)) === "1"; } catch (e) { return false; }
  }

  function write(panel, open) {
    try { localStorage.setItem(storageKey(panel), open ? "1" : "0"); } catch (e) { /* navigation privée */ }
  }

  function show(btn, panel, open) {
    panel.hidden = !open;
    btn.setAttribute("aria-expanded", open ? "true" : "false");
    btn.classList.toggle("is-on", open);
    var label = btn.getAttribute(open ? "data-label-hide" : "data-label-show");
    if (label) btn.setAttribute("title", label);
  }

  function sync(root) {
    (root || document).querySelectorAll("[data-help-toggle]").forEach(function (btn) {
      var panel = document.getElementById(btn.getAttribute("data-help-toggle"));
      if (panel) show(btn, panel, read(panel));
    });
  }

  document.addEventListener("click", function (e) {
    var btn = e.target.closest && e.target.closest("[data-help-toggle]");
    if (!btn) return;
    var panel = document.getElementById(btn.getAttribute("data-help-toggle"));
    if (!panel) return;
    e.preventDefault();
    var open = panel.hidden;
    show(btn, panel, open);
    write(panel, open);
    if (open) {
      // Panneau logé dans une carte repliée (page Préférences) : on déplie la carte pour le montrer.
      var card = panel.closest(".bo-card.is-closed");
      var tog = card && card.querySelector(".st-card-tog");
      if (tog) tog.click();
      // Panneau logé dans un bloc replié de la fiche concept : on déplie le bloc.
      var block = panel.closest(".cblock.is-collapsed");
      var fold = block && block.querySelector(".cblock-fold");
      if (fold) fold.click();
      panel.scrollIntoView({ block: "nearest" });
    }
  });

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", function () { sync(); });
  } else {
    sync();
  }
  var ajax = (window.faces && window.faces.ajax) || (window.jsf && window.jsf.ajax);
  if (ajax && ajax.addOnEvent) {
    ajax.addOnEvent(function (data) { if (data.status === "success") sync(); });
  }
})();
