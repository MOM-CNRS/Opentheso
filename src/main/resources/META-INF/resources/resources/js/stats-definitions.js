/**
 * OpenTheso — statistiques : progression de la traduction des définitions.
 * Colonnes flottantes : chaque mois démarre là où le précédent s'est arrêté.
 */
"use strict";

(function () {
  /** Au-delà de ce nombre de mois, une colonne représente une année. */
  const MAX_MONTH_COLUMNS = 60;
  const HEIGHT = 340;
  const MARGIN = { top: 24, right: 12, bottom: 74, left: 52 };
  const MIN_COLUMN = 26;

  let root;
  let languages = [];
  let requestId = 0;
  let current = null;

  const field = (name) => root.querySelector("[data-df='" + name + "']");
  const part = (name) => root.querySelector("[data-df-" + name + "]");
  const uiLang = () => document.documentElement.lang || "fr";
  const languageName = (code) => {
    const found = languages.find((l) => l.code === code);
    return capitalizeLabel(found ? found.label : code);
  };

  function fillLanguages(select, selected, excluded, placeholder) {
    select.innerHTML = (placeholder ? '<option value="">' + escapeHtml(placeholder) + "</option>" : "")
      + languages.filter((l) => l.code !== excluded).map((l) => (
        '<option value="' + escapeHtml(l.code) + '"' + (l.code === selected ? " selected" : "") + ">"
        + escapeHtml(languageName(l.code)) + "</option>"
      )).join("");
  }

  function syncTargets() {
    const source = field("source").value;
    const target = field("target").value;
    fillLanguages(field("target"), target === source ? "" : target, source, otT("js.stats.def.chooseOption"));
  }

  function isoDay(date) {
    const pad = (n) => String(n).padStart(2, "0");
    return date.getFullYear() + "-" + pad(date.getMonth() + 1) + "-" + pad(date.getDate());
  }

  function showMessage(text) {
    const message = part("msg");
    message.textContent = text;
    message.hidden = !text;
    part("result").hidden = !!text;
    if (window.syncViewRail) window.syncViewRail();
  }

  function refresh() {
    const id = ++requestId;
    current = null;
    const from = field("from");
    const to = field("to");
    if (!field("target").value) return showMessage(otT("js.stats.def.choose"));
    if (from.value && to.value && from.value > to.value) return showMessage(otT("js.stats.def.badDates"));
    const params = new URLSearchParams({ source: field("source").value, target: field("target").value });
    if (from.value) params.set("from", from.value);
    if (to.value) params.set("to", to.value);
    fetchStat("definitions?" + params)
      .then((body) => { if (id === requestId) render(body); })
      .catch(() => { if (id === requestId) showMessage(otT("js.stats.def.error")); });
    return undefined;
  }

  /** Colonnes du graphique : mois, ou années si la période est longue. */
  function toSteps(months) {
    const byYear = months.length > MAX_MONTH_COLUMNS;
    const steps = [];
    months.forEach((month) => {
      const key = byYear ? month.key.slice(0, 4) : month.key;
      const last = steps[steps.length - 1];
      if (last && last.key === key) last.added += month.added;
      else steps.push({ key: key, added: month.added });
    });
    const monthName = (key, style) => {
      const parts = key.split("-").map(Number);
      return new Intl.DateTimeFormat(uiLang(), { month: style, year: "numeric" })
        .format(new Date(parts[0], parts[1] - 1, 1));
    };
    let total = 0;
    steps.forEach((step) => {
      step.start = total;
      total += step.added;
      step.end = total;
      step.label = byYear ? step.key : monthName(step.key, "short");
      step.name = byYear ? step.key : capitalizeLabel(monthName(step.key, "long"));
    });
    return steps;
  }

  function render(body) {
    const steps = toSteps(body.months || []);
    const translated = body.before + body.added;
    const percent = body.sourceTotal ? Math.floor(translated * 1000 / body.sourceTotal) / 10 : 0;
    const kpi = (value, label) => '<div class="df-kpi"><b>' + value + "</b><span>" + escapeHtml(label) + "</span></div>";
    showMessage("");
    part("kpis").innerHTML = kpi("+" + formatInt(body.added), otT("js.stats.def.kpi.added"))
      + kpi(formatInt(body.before), otT("js.stats.def.kpi.before"))
      + kpi(formatInt(translated) + " <i>" + percent.toLocaleString("fr-FR") + "\u202f%</i>",
        otT("js.stats.def.kpi.translated", languageName(body.target)))
      + kpi(formatInt(Math.max(0, body.sourceTotal - translated)),
        otT("js.stats.def.kpi.left", formatInt(body.sourceTotal), languageName(body.source)));
    part("rows").innerHTML = steps.map((s) => (
      '<tr><th scope="row">' + escapeHtml(s.name) + "</th><td>" + formatInt(s.added) + "</td><td>"
      + formatInt(s.end) + "</td></tr>"
    )).join("");
    current = { steps: steps, target: body.target };
    draw();
    if (window.syncViewRail) window.syncViewRail();
  }

  /** Graduations rondes (1, 2 ou 5 × 10ⁿ), toujours entières. */
  function ticks(max) {
    const raw = Math.max(1, max) / 6;
    const power = Math.pow(10, Math.floor(Math.log10(raw)));
    const step = Math.max(1, [1, 2, 5, 10].map((n) => n * power).find((n) => n >= raw));
    const values = [];
    for (let v = 0; v < max + step; v += step) values.push(v);
    return values.length > 1 ? values : [0, step];
  }

  function draw() {
    if (!current) return;
    const plot = part("plot");
    const steps = current.steps;
    const available = plot.parentElement.clientWidth;
    if (!available) return;
    const width = Math.max(available, MARGIN.left + MARGIN.right + steps.length * MIN_COLUMN);
    const column = (width - MARGIN.left - MARGIN.right) / steps.length;
    const scale = ticks(steps[steps.length - 1].end);
    const top = scale[scale.length - 1];
    const bottom = HEIGHT - MARGIN.bottom;
    const y = (v) => bottom - (bottom - MARGIN.top) * v / top;
    const bar = Math.min(30, column * 0.64);
    const rotate = column < 74;

    const grid = scale.map((v) => (
      '<line class="df-grid" x1="' + MARGIN.left + '" x2="' + (width - MARGIN.right) + '" y1="' + y(v) + '" y2="' + y(v) + '"/>'
      + '<text class="df-axis" text-anchor="end" x="' + (MARGIN.left - 8) + '" y="' + (y(v) + 4) + '">' + formatInt(v) + "</text>"
    )).join("");
    const marks = steps.map((s, i) => {
      const center = MARGIN.left + column * (i + 0.5);
      const h = s.added ? Math.max(2, y(s.start) - y(s.end)) : 0;
      const label = rotate
        ? 'text-anchor="end" transform="translate(' + (center + 4) + " " + (bottom + 10) + ') rotate(-90)"'
        : 'text-anchor="middle" x="' + center + '" y="' + (bottom + 20) + '"';
      return (i + 1 < steps.length
        ? '<line class="df-link" x1="' + (s.added ? center + bar / 2 : center - bar / 2) + '" x2="'
          + (center + column - bar / 2) + '" y1="' + y(s.end) + '" y2="' + y(s.end) + '"/>' : "")
        + (s.added ? '<rect class="df-bar" x="' + (center - bar / 2) + '" width="' + bar + '" y="' + y(s.end) + '" height="' + h + '"/>'
          + '<text class="df-value" text-anchor="middle" x="' + center + '" y="' + (y(s.end) - 6) + '">' + formatInt(s.added) + "</text>" : "")
        + '<text class="df-axis" ' + label + ">" + escapeHtml(s.label) + "</text>"
        + '<rect class="df-hit" data-i="' + i + '" x="' + (center - column / 2) + '" width="' + column
        + '" y="' + MARGIN.top + '" height="' + (bottom - MARGIN.top) + '"/>';
    }).join("");
    plot.innerHTML = '<svg width="' + width + '" height="' + HEIGHT + '" role="img" aria-label="'
      + escapeHtml(otT("js.stats.def.aria", languageName(current.target), steps[0].name, steps[steps.length - 1].name,
        formatInt(steps[steps.length - 1].end))) + '">' + grid + marks + '</svg><div class="df-tip" hidden></div>';

    const tip = plot.querySelector(".df-tip");
    plot.querySelectorAll(".df-hit").forEach((hit) => {
      hit.addEventListener("pointerenter", () => {
        const i = Number(hit.dataset.i);
        const s = steps[i];
        tip.innerHTML = "<b>" + escapeHtml(s.name) + "</b><br/>"
          + escapeHtml(otT("js.stats.def.tip", formatInt(s.added), formatInt(s.end)));
        tip.hidden = false;
        const half = tip.offsetWidth / 2;
        tip.style.left = Math.min(width - half - 4, Math.max(half + 4, MARGIN.left + column * (i + 0.5))) + "px";
        tip.style.top = Math.max(0, y(s.end) - 24 - tip.offsetHeight) + "px";
      });
    });
    plot.parentElement.scrollLeft = width;
    plot.onpointerleave = () => { tip.hidden = true; };
  }

  /** Appelé par stats.js quand les langues du thésaurus sont connues. */
  window.initDefinitionStats = function (thesaurusLanguages) {
    root = document.getElementById("statDefs");
    if (!root || root.dataset.ready) return;
    root.dataset.ready = "1";
    languages = (thesaurusLanguages || []).filter((l) => l && l.code);
    const source = root.dataset.source || "";
    if (source && !languages.some((l) => l.code === source)) {
      languages = [{ code: source, label: source }].concat(languages);
    }
    fillLanguages(field("source"), source, "", "");
    syncTargets();
    const today = new Date();
    field("to").value = isoDay(today);
    field("from").value = isoDay(new Date(today.getFullYear(), today.getMonth() - 23, 1));
    ["from", "to"].forEach((name) => { field(name).max = isoDay(today); });
    field("source").addEventListener("change", () => { syncTargets(); refresh(); });
    ["target", "from", "to"].forEach((name) => field(name).addEventListener("change", refresh));
    let timer;
    window.addEventListener("resize", () => {
      clearTimeout(timer);
      timer = setTimeout(draw, 150);
    });
  };
}());
