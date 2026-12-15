/** Tableau de bord d'instance — branchement des actions. */
(function () {
  const { scopedThesaurusId, closeDrawer, closeFs, closeThesaurusPicker, downloadCsv, fetchJson, fillThesauri, loadOverview, loadQuality, mountFsButtons, paintThesaurusList, renderSearch, root, setThesaurus, state, syncSearchTabs, thesaurusOpen, toggleFs, toggleThesaurusPicker } = window.IaDashParts;
function bind() {
  const el = root();
  if (!el || el.getAttribute("data-bound") === "1") return;
  el.setAttribute("data-bound", "1");
  const range = document.getElementById("iaDashRange");
  const fromIn = document.getElementById("iaDashFrom");
  const toIn = document.getElementById("iaDashTo");
  el.querySelectorAll(".ia-dash-chip[data-days]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const custom = btn.getAttribute("data-days") === "custom";
      el.querySelectorAll(".ia-dash-chip[data-days]").forEach((b) => b.classList.toggle("is-on", b === btn));
      if (range) range.hidden = !custom;
      state.custom = custom;
      if (custom) {
        if (fromIn && toIn && !fromIn.value && !toIn.value) {
          const today = new Date();
          const iso = (d) => d.getFullYear() + "-" + String(d.getMonth() + 1).padStart(2, "0") + "-" + String(d.getDate()).padStart(2, "0");
          toIn.value = iso(today);
          fromIn.value = iso(new Date(today.getFullYear(), today.getMonth(), 1));
        }
        applyRange();
        if (fromIn) fromIn.focus();
        return;
      }
      state.days = Number(btn.getAttribute("data-days")) || 30;
      loadOverview();
    });
  });
  /** Dates libres : rechargées dès que les deux dates sont valides et dans l'ordre. */
  function applyRange() {
    if (!fromIn || !toIn) return;
    const from = fromIn.value;
    const to = toIn.value;
    const ok = !!(from && to && from <= to);
    fromIn.setAttribute("aria-invalid", String(!!(from && to) && !ok));
    toIn.setAttribute("aria-invalid", String(!!(from && to) && !ok));
    if (!ok || (state.from === from && state.to === to && state.loadedCustom)) return;
    state.from = from;
    state.to = to;
    state.loadedCustom = true;
    loadOverview();
  }
  [fromIn, toIn].forEach((input) => {
    if (input) input.addEventListener("change", applyRange);
  });
  el.querySelectorAll(".ia-dash-chip[data-days]:not([data-days='custom'])").forEach((btn) => {
    btn.addEventListener("click", () => { state.loadedCustom = false; });
  });
  const thBtn = document.getElementById("iaDashThesaurusBtn");
  if (thBtn) thBtn.addEventListener("click", toggleThesaurusPicker);
  const thList = document.getElementById("iaDashThesaurusList");
  if (thList) {
    thList.addEventListener("click", (e) => {
      const opt = e.target && e.target.closest ? e.target.closest("[data-th]") : null;
      if (!opt) return;
      setThesaurus(opt.getAttribute("data-th") || "");
    });
  }
  const thQuery = document.getElementById("iaDashThesaurusQuery");
  if (thQuery) {
    thQuery.addEventListener("input", () => {
      state.thQuery = thQuery.value || "";
      paintThesaurusList();
    });
    thQuery.addEventListener("keydown", (e) => {
      if (e.key === "Enter") e.preventDefault();
      if (e.key === "Escape") {
        e.preventDefault();
        closeThesaurusPicker();
      }
    });
  }
  document.addEventListener("mousedown", (e) => {
    const wrap = document.getElementById("iaDashThesaurus");
    if (wrap && thesaurusOpen() && !wrap.contains(e.target)) closeThesaurusPicker();
  });
  el.addEventListener("click", (e) => {
    const tab = e.target && e.target.closest ? e.target.closest("#iaDashSearchTabs [data-search]") : null;
    if (!tab || !el.contains(tab)) return;
    e.preventDefault();
    state.searchTab = tab.getAttribute("data-search") || "failed";
    syncSearchTabs();
    renderSearch();
  });
  const traffic = document.getElementById("iaDashTraffic");
  if (traffic) {
    traffic.addEventListener("pointerover", (e) => {
      const col = e.target && e.target.closest ? e.target.closest(".ia-dash-col") : null;
      const tip = traffic.querySelector(".ia-dash-spark-tip");
      if (!col || !tip || !traffic.contains(col)) return;
      tip.textContent = col.getAttribute("data-tip") || "";
      tip.hidden = false;
    });
    traffic.addEventListener("pointermove", (e) => {
      const tip = traffic.querySelector(".ia-dash-spark-tip");
      if (!tip || tip.hidden) return;
      const r = traffic.getBoundingClientRect();
      const x = Math.min(r.width - 16, Math.max(16, e.clientX - r.left));
      tip.style.left = x + "px";
      tip.style.top = Math.max(12, e.clientY - r.top - 12) + "px";
    });
    traffic.addEventListener("pointerout", (e) => {
      const next = e.relatedTarget;
      if (next && traffic.contains(next) && next.closest && next.closest(".ia-dash-col")) return;
      const tip = traffic.querySelector(".ia-dash-spark-tip");
      if (tip) tip.hidden = true;
    });
  }
  document.querySelectorAll("[data-dash-close]").forEach((btn) => btn.addEventListener("click", closeDrawer));
  const csv = document.getElementById("iaDashDrawerCsv");
  if (csv) csv.addEventListener("click", downloadCsv);
  document.addEventListener("click", (e) => {
    const btn = e.target && e.target.closest ? e.target.closest("[data-dash-fs]") : null;
    if (!btn) return;
    const card = btn.closest(".ia-dash-card");
    if (card) toggleFs(card);
  });
  document.addEventListener("keydown", (e) => {
    if (e.key !== "Escape") return;
    if (thesaurusOpen()) {
      closeThesaurusPicker();
      return;
    }
    const drawer = document.getElementById("iaDashDrawer");
    if (drawer && !drawer.hidden) {
      closeDrawer();
      return;
    }
    closeFs();
  });
}

function boot() {
  if (!root()) return;
  bind();
  mountFsButtons();
  const scoped = scopedThesaurusId();
  if (scoped) {
    state.thesaurusId = scoped;
    loadOverview();
    loadQuality();
    return;
  }
  fetchJson("filters").then((f) => {
    fillThesauri(f && f.thesauri);
    loadOverview();
    loadQuality();
  }).catch(() => {
    fillThesauri([]);
    loadOverview();
  });
}

window.bootInstanceStats = boot;
if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", boot);
} else {
  boot();
}
})();
