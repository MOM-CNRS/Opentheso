/**
 * OpenTheso — écrans étroits (≤900px) : glisser au doigt entre l'arbre (tiroir) et la fiche.
 * Glisser vers l'arbre l'ouvre, glisser dans l'autre sens revient à la fiche.
 * Le geste est ignoré au bord de l'écran (retour arrière du navigateur), dans les champs,
 * les fenêtres, le graphe et les zones qui défilent horizontalement.
 */
"use strict";

(function () {
  const MIN_DX = 60;
  const RATIO = 1.4;
  const EDGE = 24;
  const MAX_MS = 900;
  const BLOCK = "input,textarea,select,[contenteditable=''],[contenteditable='true'],"
    + "[role='dialog'],.block-overlay,.confirm-overlay,.menu-pop,canvas,[data-no-swipe]";
  let start = null;

  function available() {
    if (typeof isNarrowShell !== "function" || !isNarrowShell()) return false;
    const btn = document.getElementById("sbOpenBtn");
    return !!(btn && btn.offsetParent !== null && document.getElementById("sidebar"));
  }

  function scrollsSideways(el) {
    for (let e = el; e && e !== document.body; e = e.parentElement) {
      if (e.scrollWidth > e.clientWidth + 4) {
        const ox = getComputedStyle(e).overflowX;
        if (ox === "auto" || ox === "scroll") return true;
      }
    }
    return false;
  }

  function blocked(target) {
    if (!target || !target.closest) return true;
    if (target.closest(BLOCK)) return true;
    if (target.closest("#viewHyper")) return true;
    return scrollsSideways(target);
  }

  /** +1 si l'arbre arrive par la gauche (cas normal), -1 s'il arrive par la droite (RTL). */
  function towardTree() {
    const side = document.getElementById("sidebar");
    if (!side) return 1;
    const r = side.getBoundingClientRect();
    return (r.left + r.right) / 2 <= window.innerWidth / 2 ? 1 : -1;
  }

  function onStart(e) {
    start = null;
    if (e.touches.length !== 1 || !available()) return;
    const t = e.touches[0];
    const target = e.target;
    const open = document.body.classList.contains("is-drawer");
    if (open) {
      if (!target.closest || !target.closest("#sidebar, #sbScrim")) return;
    } else {
      if (!target.closest || !target.closest("main.content") || target.closest("#sidebar")) return;
      if (t.clientX < EDGE || t.clientX > window.innerWidth - EDGE) return;
    }
    if (blocked(target)) return;
    start = { x: t.clientX, y: t.clientY, at: Date.now(), open: open };
  }

  function onEnd(e) {
    const s = start;
    start = null;
    if (!s || !e.changedTouches.length || !available()) return;
    const t = e.changedTouches[0];
    const dx = t.clientX - s.x;
    const dy = t.clientY - s.y;
    if (Date.now() - s.at > MAX_MS) return;
    if (Math.abs(dx) < MIN_DX || Math.abs(dx) < RATIO * Math.abs(dy)) return;
    const dir = Math.sign(dx) * towardTree();
    if (!s.open && dir > 0) {
      if (typeof setThesaurusMenu === "function") setThesaurusMenu(false);
      setSidebarDrawer(true);
    } else if (s.open && dir < 0) {
      closeSidebarDrawer();
    }
  }

  document.addEventListener("touchstart", onStart, { passive: true });
  document.addEventListener("touchend", onEnd, { passive: true });
  document.addEventListener("touchcancel", () => { start = null; }, { passive: true });
})();
