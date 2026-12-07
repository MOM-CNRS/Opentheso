/**
 * OpenTheso — tiroir sidebar (≤900px).
 */
"use strict";

const V2_BP_DRAWER = 900;
const SHELL_NARROW = "(max-width: " + V2_BP_DRAWER + "px)";

function isNarrowShell() {
  return !!(window.matchMedia && window.matchMedia(SHELL_NARROW).matches);
}

function setSidebarDrawer(open) {
  const want = !!open && isNarrowShell();
  document.body.classList.toggle("is-drawer", want);
  const side = document.getElementById("sidebar");
  if (side) {
    if (isNarrowShell()) {
      side.toggleAttribute("inert", !want);
      side.setAttribute("aria-hidden", want ? "false" : "true");
    } else {
      side.removeAttribute("inert");
      side.removeAttribute("aria-hidden");
    }
  }
  const btn = document.getElementById("sbOpenBtn");
  if (btn) {
    btn.classList.toggle("is-on", want);
    btn.setAttribute("aria-expanded", want ? "true" : "false");
    const label = btn.getAttribute(want ? "data-close" : "data-open");
    if (label) {
      btn.setAttribute("aria-label", label);
      btn.setAttribute("title", label);
    }
  }
  // Bascule de la barre (vue pro) et du bandeau grand public (#pvTop) : le bouton de la vue affichée est coloré
  [["sbFicheBtn", !want], ["pvPaneFiche", !want], ["pvPaneTree", want]].forEach(([id, on]) => {
    const b = document.getElementById(id);
    if (!b) return;
    b.classList.toggle("is-on", on);
    b.setAttribute("aria-pressed", on ? "true" : "false");
  });
  const scrim = document.getElementById("sbScrim");
  if (scrim) scrim.hidden = !want;
}

function closeSidebarDrawer() {
  setSidebarDrawer(false);
}
window.closeSidebarDrawer = closeSidebarDrawer;

function bindNarrowShell() {
  const mq = window.matchMedia && window.matchMedia(SHELL_NARROW);
  const sync = () => {
    document.body.classList.toggle("is-narrow", !!(mq && mq.matches));
    if (!mq || !mq.matches) closeSidebarDrawer();
    else setSidebarDrawer(document.body.classList.contains("is-drawer"));
  };
  sync();
  if (!mq) return;
  if (mq.addEventListener) mq.addEventListener("change", sync);
  else if (mq.addListener) mq.addListener(sync);
  const rail = window.matchMedia("(max-width: 900px)");
  const closeRail = () => {
    if (!rail.matches && typeof setThesaurusMenu === "function") setThesaurusMenu(false);
  };
  if (rail.addEventListener) rail.addEventListener("change", closeRail);
  else if (rail.addListener) rail.addListener(closeRail);
}
