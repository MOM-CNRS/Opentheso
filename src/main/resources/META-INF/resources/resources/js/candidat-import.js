/*
 * Fenêtre « Importer des candidats » (page Candidats) : onglets SKOS / CSV, choix ou dépôt du fichier,
 * analyse en Ajax (nombre de candidats lus), puis import (envoi complet du formulaire).
 */
(function () {
  "use strict";

  function dlg() {
    return document.getElementById("candImportDlg");
  }

  function field(suffix) {
    const d = dlg();
    return d ? d.querySelector("[id$='" + suffix + "']") : null;
  }

  function mode() {
    const hidden = field("candImpMode");
    return hidden && hidden.value === "csv" ? "csv" : "skos";
  }

  function state() {
    const d = dlg();
    return d ? d.querySelector(".cimp-state") : null;
  }

  function paintTabs() {
    const d = dlg();
    if (!d) return;
    const current = mode();
    d.querySelectorAll("[data-cimp='tab']").forEach((btn) => {
      const on = btn.getAttribute("data-val") === current;
      btn.classList.toggle("is-on", on);
      btn.setAttribute("aria-selected", on ? "true" : "false");
      btn.tabIndex = on ? 0 : -1;
    });
    d.querySelectorAll(".cimp-pane").forEach((pane) => {
      pane.hidden = pane.getAttribute("data-pane") !== current;
    });
    const types = d.querySelector(".cimp-types");
    if (types) types.textContent = types.getAttribute("data-" + current) || "";
    const file = field("candImpFile");
    const wrap = d.querySelector(".cv-csv-drop-wrap");
    if (file && wrap) file.setAttribute("accept", wrap.getAttribute("data-accept-" + current) || "");
  }

  function paintDelim() {
    const d = dlg();
    const hidden = field("candImpDelim");
    if (!d || !hidden) return;
    const val = String(hidden.value || "0");
    d.querySelectorAll("[data-cimp='delim']").forEach((btn) => {
      btn.classList.toggle("is-on", btn.getAttribute("data-val") === val);
    });
  }

  function paintGo() {
    const d = dlg();
    const go = field("candImpGo");
    const st = state();
    if (!d || !go) return;
    const ready = !!st && st.getAttribute("data-ready") === "true";
    go.classList.toggle("is-off", !ready);
    go.setAttribute("aria-disabled", ready ? "false" : "true");
    d.classList.toggle("has-file", !!st && st.getAttribute("data-loaded") === "true");
  }

  function paintIds() {
    const d = dlg();
    const hidden = field("candImpIds");
    if (!d || !hidden) return;
    const val = hidden.value === "keep" ? "keep" : "generate";
    d.querySelectorAll("[data-cimp='ids']").forEach((btn) => {
      const on = btn.getAttribute("data-val") === val;
      btn.classList.toggle("is-on", on);
      btn.setAttribute("aria-checked", on ? "true" : "false");
    });
  }

  function setIds(value) {
    const hidden = field("candImpIds");
    if (!hidden || hidden.value === value) return;
    hidden.value = value;
    paintIds();
    if (hasFile()) {
      const again = field("candImpReanalyze");
      if (again) again.click();
    }
  }

  function paintAll() {
    paintTabs();
    paintDelim();
    paintIds();
    paintGo();
  }

  function isBusy() {
    const d = dlg();
    return !!d && d.classList.contains("is-busy");
  }

  function open() {
    const d = dlg();
    if (!d) return;
    paintAll();
    if (typeof showConfirm === "function") showConfirm("#candImportDlg");
    else d.hidden = false;
    const tab = d.querySelector("[data-cimp='tab'].is-on");
    if (tab) tab.focus();
  }

  function close() {
    const d = dlg();
    if (!d || d.hidden || isBusy()) return false;
    if (typeof hideConfirm === "function") hideConfirm("#candImportDlg");
    else d.hidden = true;
    const btn = document.getElementById("candImportBtn");
    if (btn) btn.focus();
    return true;
  }

  function hasFile() {
    const st = state();
    return !!st && st.getAttribute("data-loaded") === "true";
  }

  function setMode(value) {
    const hidden = field("candImpMode");
    if (!hidden || hidden.value === value) return;
    hidden.value = value;
    paintTabs();
    const file = field("candImpFile");
    if (file) file.value = "";
    if (hasFile()) {
      const clear = field("candImpClear");
      if (clear) clear.click();
    }
  }

  function setDelim(value) {
    const hidden = field("candImpDelim");
    if (!hidden) return;
    hidden.value = value;
    paintDelim();
    if (hasFile()) {
      const again = field("candImpReanalyze");
      if (again) again.click();
    }
  }

  window.onCandImportAjax = function (data) {
    const d = dlg();
    if (!d) return;
    if (data.status === "begin") {
      d.classList.add("is-reading");
      return;
    }
    if (data.status !== "success") return;
    d.classList.remove("is-reading");
    const st = state();
    const hidden = field("candImpDelim");
    if (st && hidden && st.getAttribute("data-delim") !== null) hidden.value = st.getAttribute("data-delim");
    paintAll();
  };

  document.addEventListener("click", (e) => {
    const t = e.target.closest("[data-cimp]");
    if (t) {
      const act = t.getAttribute("data-cimp");
      if (act === "open") {
        e.preventDefault();
        open();
      } else if (act === "dismiss") {
        if (e.target === t) close();
      } else if (act === "close") {
        e.preventDefault();
        close();
      } else if (act === "tab") {
        e.preventDefault();
        if (!isBusy()) setMode(t.getAttribute("data-val") === "csv" ? "csv" : "skos");
      } else if (act === "ids") {
        e.preventDefault();
        if (!isBusy()) setIds(t.getAttribute("data-val") === "keep" ? "keep" : "generate");
      } else if (act === "delim") {
        e.preventDefault();
        if (!isBusy()) setDelim(t.getAttribute("data-val") || "0");
      } else if (act === "browse") {
        e.preventDefault();
        const file = field("candImpFile");
        if (file && !isBusy()) {
          file.value = "";
          file.click();
        }
      }
      return;
    }
    const go = e.target.closest("[id$='candImpGo']");
    if (go && dlg() && dlg().contains(go)) {
      if (go.classList.contains("is-off") || isBusy()) {
        e.preventDefault();
        return;
      }
      dlg().classList.add("is-busy");
      const busy = go.getAttribute("data-busy");
      // Le libellé change après l'envoi : la valeur du bouton reste celle attendue par JSF.
      setTimeout(() => {
        if (busy) go.value = busy;
        go.classList.add("is-off");
      }, 0);
    }
  });

  document.addEventListener("keydown", (e) => {
    const d = dlg();
    if (!d || d.hidden) return;
    if (e.key === "Escape") {
      if (close()) {
        e.preventDefault();
        e.stopPropagation();
      }
      return;
    }
    const tab = e.target.closest && e.target.closest("[data-cimp='tab']");
    if (tab && (e.key === "ArrowLeft" || e.key === "ArrowRight")) {
      e.preventDefault();
      const next = mode() === "csv" ? "skos" : "csv";
      setMode(next);
      const btn = d.querySelector("[data-cimp='tab'][data-val='" + next + "']");
      if (btn) btn.focus();
    }
  }, true);

  ["dragover", "dragenter"].forEach((type) => {
    document.addEventListener(type, (e) => {
      const zone = e.target.closest && e.target.closest("#candImportDlg .cv-csv-drop");
      if (!zone || isBusy()) return;
      e.preventDefault();
      zone.classList.add("is-drag");
    });
  });
  document.addEventListener("dragleave", (e) => {
    const zone = e.target.closest && e.target.closest("#candImportDlg .cv-csv-drop");
    if (zone && !zone.contains(e.relatedTarget)) zone.classList.remove("is-drag");
  });
  document.addEventListener("drop", (e) => {
    const zone = e.target.closest && e.target.closest("#candImportDlg .cv-csv-drop");
    if (!zone) return;
    e.preventDefault();
    zone.classList.remove("is-drag");
    const file = field("candImpFile");
    const files = e.dataTransfer && e.dataTransfer.files;
    if (!file || !files || !files.length || isBusy()) return;
    file.files = files;
    file.dispatchEvent(new Event("change", { bubbles: true }));
  });

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", paintAll);
  else paintAll();
})();
