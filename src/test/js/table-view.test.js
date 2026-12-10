/**
 * Vue Tableau : filtres (période, collection) et export de la vue.
 * Lancé par TableViewScriptTest, ou à la main : node src/test/js/table-view.test.js
 */
"use strict";

const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

const SCRIPT = path.join(__dirname, "../../main/resources/META-INF/resources/resources/js/table.js");
const COLS = ["concept", "status", "id", "collection", "modified", "translations", "altlabels", "definition",
  "alignments", "path", "notation", "type", "created", "ark"];

/** Charge table.js avec un DOM réduit à l'en-tête du tableau. */
function load() {
  const headers = COLS.map(col => ({
    getAttribute: () => col,
    querySelector: () => ({ textContent: "Col " + col })
  }));
  const ctx = {
    console, setTimeout, clearTimeout, Intl, URLSearchParams,
    IS_CONSULT: true,
    TABLE_COL_ALL: COLS.slice(1),
    $: () => null,
    $$: sel => (sel === "#panelTable .flat-th" ? headers : []),
    otT: (key, ...args) => [key].concat(args).join("|"),
    norm: s => (s || "").toLowerCase().normalize("NFD").replace(/[̀-ͯ]/g, ""),
    escapeHtml: s => String(s == null ? "" : s),
    thesaurusId: () => "TH1",
    thesaurusLang: () => "fr",
    document: { documentElement: { lang: "fr" } },
    sessionStorage: { getItem: () => null, setItem() {}, removeItem() {} },
    localStorage: { getItem: () => null, setItem() {} },
    state: {
      view: "tableau", tblSort: "concept", tblDir: 1, tblPage: 1, tblPageSize: 25, selected: new Set(),
      tblCols: new Set(["status", "id"]), candBy: "", candFrom: "", candTo: "",
      statusSet: new Set(["valide", "candidat", "insere", "rejete", "deprecie"])
    }
  };
  vm.createContext(ctx);
  vm.runInContext(fs.readFileSync(SCRIPT, "utf8"), ctx, { filename: "table.js" });
  return ctx;
}

const STATUSES = ["valide", "candidat", "insere", "rejete", "deprecie"];
const COLLECTIONS = [{ id: "G1", label: "Lieux" }, { id: "G2", label: "Techniques" }];

function withRows(rows, filter) {
  const ctx = load();
  ctx.renderTableRows(rows, COLLECTIONS);
  Object.entries(filter || {}).forEach(([k, v]) => ctx.setTableFilter(k, v, true));
  ctx.ids = () => Array.from(ctx.filteredSortedTableRows(), r => r.id);
  return ctx;
}

const tests = {
  "la période s'applique à tous les statuts, bornes comprises"() {
    const rows = STATUSES.flatMap(st => [
      { id: st + "-avant", label: "a", status: st, created: "2023-12-31" },
      { id: st + "-debut", label: "b", status: st, created: "2024-01-01" },
      { id: st + "-fin", label: "c", status: st, created: "2024-12-31" },
      { id: st + "-apres", label: "d", status: st, created: "2025-01-01" },
      { id: st + "-sans", label: "e", status: st }
    ]);
    const ctx = withRows(rows, { dateFrom: "2024-01-01", dateTo: "2024-12-31" });
    assert.deepEqual(ctx.ids().sort(), STATUSES.flatMap(st => [st + "-debut", st + "-fin"]).sort());
  },

  "la période vise la date de création ou de modification"() {
    const rows = [
      { id: "A", label: "A", status: "valide", created: "2010-01-01", modified: "2024-05-05" },
      { id: "B", label: "B", status: "valide", created: "2024-05-05", modified: "2025-01-01" }
    ];
    const ctx = withRows(rows, { dateFrom: "2024-01-01", dateTo: "2024-12-31" });
    assert.deepEqual(ctx.ids(), ["B"]);
    ctx.setTableFilter("dateField", "modified", true);
    assert.deepEqual(ctx.ids(), ["A"]);
  },

  "une seule borne suffit, des bornes inversées sont remises dans l'ordre"() {
    const rows = ["2020", "2022", "2024"].map(y => ({ id: y, label: y, status: "valide", created: y + "-06-01" }));
    assert.deepEqual(withRows(rows, { dateFrom: "2022-01-01" }).ids(), ["2022", "2024"]);
    assert.deepEqual(withRows(rows, { dateTo: "2022-12-31" }).ids(), ["2020", "2022"]);
    assert.deepEqual(withRows(rows, { dateFrom: "2023-01-01", dateTo: "2021-01-01" }).ids(), ["2022"]);
  },

  "une année en cours de frappe ne filtre pas"() {
    const ctx = withRows([{ id: "A", label: "A", status: "valide", created: "2024-01-01" }], { dateTo: "0002-01-01" });
    assert.deepEqual(ctx.ids(), ["A"]);
    assert.equal(ctx.tableFilterActive(), false);
  },

  "« Proposés entre », réservé à l'arborescence, ne filtre pas le tableau"() {
    const ctx = withRows([{ id: "A", label: "A", status: "candidat", candidateOn: "2020-01-01" }]);
    ctx.state.candFrom = "2024-01-01";
    assert.deepEqual(ctx.ids(), ["A"]);
  },

  "le filtre par collection trouve un concept dans chacune de ses collections, sans doubler la ligne"() {
    const rows = [
      { id: "A", label: "A", status: "valide", collections: ["G1", "G2"] },
      { id: "B", label: "B", status: "candidat", collections: ["G2"] },
      { id: "C", label: "C", status: "valide" }
    ];
    const ctx = withRows(rows);
    assert.deepEqual(ctx.ids(), ["A", "B", "C"]);
    assert.equal(rows[0].collectionLabels, "Lieux · Techniques");
    ctx.setTableFilter("collection", "G1", true);
    assert.deepEqual(ctx.ids(), ["A"]);
    ctx.setTableFilter("collection", "G2", true);
    assert.deepEqual(ctx.ids(), ["A", "B"]);
    ctx.setTableFilter("collection", "__none__", true);
    assert.deepEqual(ctx.ids(), ["C"]);
  },

  "les filtres actifs restent lisibles et se retirent un par un"() {
    const ctx = withRows([{ id: "A", label: "A", status: "valide", created: "2024-01-01", collections: ["G1"] }],
      { dateFrom: "2024-01-01", dateTo: "2024-12-31", collection: "G1" });
    const texts = () => Array.from(ctx.tableFilterChips(ctx.state.tblFilter), c => c.text);
    assert.deepEqual(texts(), ["js.table.period.createdFromTo|01/01/2024|31/12/2024", "js.table.inCollection|Lieux"]);
    ctx.clearTableChip("period");
    assert.deepEqual(texts(), ["js.table.inCollection|Lieux"]);
    ctx.clearTableChip("collection");
    assert.equal(ctx.tableFilterActive(), false);
  },

  "l'export reprend colonnes affichées et ordre du tableau"() {
    const ctx = withRows([{ id: "A", label: "Âne; \"gris\"", status: "valide", statusLabel: "Normal", collections: ["G1", "G2"],
      definition: "=1+1" }]);
    /* Ordre de sélection volontairement différent de l'ordre affiché. */
    ctx.state.tblCols = new Set(["definition", "collection", "id"]);
    assert.equal(ctx.tableCsv(ctx.tableVisibleCols(), ctx.filteredSortedTableRows()),
      "﻿Col concept;Col id;Col collection;Col definition\r\n"
      + "\"Âne; \"\"gris\"\"\";A;Lieux · Techniques;'=1+1\r\n");
  },

  "l'export porte sur toutes les lignes filtrées, dans l'ordre du tri, au-delà de la page"() {
    const rows = [];
    for (let i = 0; i < 300; i++) {
      rows.push({ id: String(i), label: "L" + i, status: "valide", created: i % 2 ? "2024-01-01" : "2020-01-01" });
    }
    const ctx = withRows(rows, { dateFrom: "2024-01-01" });
    ctx.state.tblCols = new Set();
    ctx.state.tblDir = -1;
    const lines = ctx.tableCsv(ctx.tableVisibleCols(), ctx.filteredSortedTableRows()).trim().split("\r\n").slice(1);
    assert.equal(lines.length, 150);
    assert.deepEqual([lines[0], lines[149]], ["L299", "L1"]);
  },

  "chaque colonne du tableau est exportable"() {
    const ctx = withRows([{ id: "A", label: "A", status: "valide" }]);
    ctx.state.tblCols = new Set(COLS);
    const [head, line] = ctx.tableCsv(ctx.tableVisibleCols(), ctx.filteredSortedTableRows()).trim().split("\r\n");
    assert.equal(head.split(";").length, COLS.length);
    assert.equal(line.split(";").length, COLS.length);
  }
};

let failed = 0;
Object.entries(tests).forEach(([name, run]) => {
  try {
    run();
    console.log("ok   " + name);
  } catch (err) {
    failed++;
    console.log("FAIL " + name + "\n" + err.stack);
  }
});
process.exit(failed ? 1 : 0);
