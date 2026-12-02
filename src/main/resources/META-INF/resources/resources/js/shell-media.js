/** Fiche — images et coordonnées. */
const imgGallery = { index: 0, items: [], lightbox: false, conceptId: "" };

function imgGalleryCaption(item) {
  if (!item) return "";
  const clean = (part) => {
    const value = (part || "").trim();
    if (!value || value.toLowerCase() === "null" || /_(sparql|rest)$/i.test(value)) return "";
    return value;
  };
  return [item.name, item.copyright, item.creator]
      .flatMap((part) => clean(part).split(" · "))
      .map(clean)
      .filter(Boolean)
      .join(" · ");
}

function closeImgLightbox(opts) {
  const open = imgGallery.lightbox;
  imgGallery.lightbox = false;
  document.body.classList.remove("is-img-lightbox");
  const box = $("#cvImgLightbox");
  if (box) {
    box.hidden = true;
    box.setAttribute("aria-hidden", "true");
  }
  if (open && !(opts && opts.restoreFocus === false)) {
    const opener = $("#cvImgGalleryOpen");
    if (opener) opener.focus();
  }
  return open;
}

function showImgAt(index, alsoLightbox) {
  const items = imgGallery.items;
  if (!items.length) return;
  const n = items.length;
  imgGallery.index = ((index % n) + n) % n;
  const item = items[imgGallery.index];
  const main = $("#cvImgGalleryMain");
  if (main) {
    const number = imgGallery.index + 1;
    main.onload = () => setImgGalleryBroken(null);
    main.onerror = () => setImgGalleryBroken(item, number, n);
    setImgGalleryBroken(item.broken ? item : null, number, n);
    main.src = item.src || "";
    main.alt = item.name || "Image du concept";
  }
  const cap = $("#cvImgGalleryCap");
  if (cap) cap.textContent = imgGalleryCaption(item);
  const count = $("#cvImgGalleryCount");
  if (count) {
    count.hidden = n < 2;
    count.textContent = (imgGallery.index + 1) + " / " + n;
  }
  $$("#cvImgGalleryThumbs [data-act='img-gallery-thumb']").forEach((btn, i) => {
    btn.classList.toggle("is-on", i === imgGallery.index);
  });
  const root = $("#cvImgGallery");
  if (root) root.classList.toggle("is-single", n < 2);
  if (alsoLightbox || imgGallery.lightbox) {
    const light = $("#cvImgLightboxImg");
    if (light) {
      light.src = item.src || "";
      light.alt = item.name || "Image du concept";
    }
    const lightCap = $("#cvImgLightboxCap");
    if (lightCap) lightCap.textContent = imgGalleryCaption(item);
    const orig = $("#cvImgLightboxOrig");
    if (orig) orig.href = item.src || "#";
    const box = $("#cvImgLightbox");
    if (box) box.classList.toggle("is-single", n < 2);
  }
}

/** Image qui ne se charge pas : panneau « Image inaccessible » avec son numéro et son adresse. */
function setImgGalleryBroken(item, number, total) {
  const box = $("#cvImgGalleryBroken");
  const main = $("#cvImgGalleryMain");
  const broken = !!item;
  if (box) box.hidden = !broken;
  if (main) main.classList.toggle("is-broken", broken);
  if (!broken) return;
  item.broken = true;
  const title = $("#cvImgGalleryBrokenTitle");
  if (title) {
    title.textContent = "Image " + (total > 1 ? number + " / " + total + " " : "") + "inaccessible"
      + (item.name ? " — " + item.name : "");
  }
  const link = $("#cvImgGalleryBrokenUri");
  if (link) {
    link.textContent = item.src || "";
    link.href = item.src || "#";
  }
  const thumb = $$("#cvImgGalleryThumbs [data-act='img-gallery-thumb']")[number - 1];
  if (thumb) markThumbBroken(thumb);
}

function markThumbBroken(thumb) {
  thumb.classList.add("is-broken");
  const label = (thumb.getAttribute("data-name") || "Image") + " — inaccessible";
  thumb.title = label;
  thumb.setAttribute("aria-label", label);
}

function openImgLightbox() {
  if (!imgGallery.items.length) return;
  closeGpsLightbox({ restoreFocus: false });
  imgGallery.lightbox = true;
  document.body.classList.add("is-img-lightbox");
  const box = $("#cvImgLightbox");
  if (box) {
    box.hidden = false;
    box.setAttribute("aria-hidden", "false");
  }
  showImgAt(imgGallery.index, true);
  const closeBtn = box && box.querySelector("[data-act='img-lightbox-close']");
  if (closeBtn) closeBtn.focus();
}

function bindImgGallery() {
  const cv = document.querySelector("#viewLive .cv.is-on");
  const conceptId = cv ? (cv.getAttribute("data-id") || "") : "";
  if (conceptId !== imgGallery.conceptId) {
    closeImgLightbox({ restoreFocus: false });
    imgGallery.index = 0;
    imgGallery.conceptId = conceptId;
  }
  const root = $("#cvImgGallery");
  if (!root) {
    closeImgLightbox({ restoreFocus: false });
    imgGallery.items = [];
    imgGallery.index = 0;
    return;
  }
  const items = $$("#cvImgGalleryThumbs [data-act='img-gallery-thumb']").map((btn) => ({
    src: btn.getAttribute("data-src") || "",
    name: btn.getAttribute("data-name") || "",
    copyright: btn.getAttribute("data-copy") || "",
    creator: btn.getAttribute("data-creator") || ""
  }));
  const same = items.length === imgGallery.items.length
      && items.every((item, i) => item.src === imgGallery.items[i].src);
  imgGallery.items = items;
  if (!same) imgGallery.index = 0;
  // Vignettes : celles qui ne se chargent pas sont marquées (et l'image correspondante le saura)
  $$("#cvImgGalleryThumbs [data-act='img-gallery-thumb']").forEach((btn, i) => {
    const img = btn.querySelector("img");
    if (!img) return;
    const fail = () => {
      markThumbBroken(btn);
      if (imgGallery.items[i]) imgGallery.items[i].broken = true;
    };
    if (img.complete && img.naturalWidth === 0 && img.getAttribute("src")) fail();
    else img.addEventListener("error", fail, { once: true });
  });
  root.classList.toggle("is-single", items.length < 2);
  if (imgGallery.lightbox && items.length) {
    const box = $("#cvImgLightbox");
    if (box) {
      box.hidden = false;
      box.setAttribute("aria-hidden", "false");
    }
    document.body.classList.add("is-img-lightbox");
    showImgAt(imgGallery.index, true);
  } else {
    closeImgLightbox({ restoreFocus: false });
    showImgAt(imgGallery.index, false);
  }
}

const gpsMap = {
  points: [],
  mode: "point",
  index: 0,
  lightbox: false,
  conceptId: "",
  gen: 0,
  edit: false,
  ignoreClick: false,
  mini: null,
  big: null,
  miniEl: null,
  bigEl: null,
  markersMini: [],
  markersBig: []
};

/*
 * Géométries GPS (fiche et éditeur). Chaque point porte sa partie (part) et la forme de sa partie (shape) :
 *   points  : points indépendants, jamais reliés ;
 *   line    : points reliés dans l'ordre ;
 *   polygon : contour fermé (le dernier point reprend le premier).
 * Sans forme (donnée historique), une partie est un polygone si son contour est fermé, sinon des points.
 */
function gpsNormShape(raw) {
  const v = String(raw == null ? "" : raw).trim().toLowerCase();
  if (v === "point" || v === "points" || v === "multipoint") return "points";
  if (v === "line" || v === "lines" || v === "linestring" || v === "multilinestring" || v === "polyline") return "line";
  if (v === "polygon" || v === "polygons" || v === "multipolygon") return "polygon";
  return "";
}

function gpsSameLatLng(a, b) {
  return !!a && !!b && Math.abs(a.lat - b.lat) < 1e-9 && Math.abs(a.lng - b.lng) < 1e-9;
}

function gpsRingClosed(pts) {
  return pts.length >= 4 && gpsSameLatLng(pts[0], pts[pts.length - 1]);
}

/** Regroupe des points {lat, lng, part, shape, index} en parties [{part, shape, pts, closed}], dans l'ordre. */
function gpsPartsOf(points) {
  const byPart = new Map();
  points.forEach((p) => {
    const key = Number.isFinite(Number(p.part)) ? Number(p.part) : 0;
    if (!byPart.has(key)) byPart.set(key, { part: key, shape: "", pts: [] });
    const part = byPart.get(key);
    part.pts.push(p);
    if (!part.shape) part.shape = gpsNormShape(p.shape);
  });
  return Array.from(byPart.values()).sort((a, b) => a.part - b.part).map((part) => {
    const closed = gpsRingClosed(part.pts);
    if (!part.shape) part.shape = closed ? "polygon" : "points";
    part.closed = part.shape === "polygon" && closed;
    return part;
  });
}

const GPS_SHAPE_LABEL = { points: "Points", line: "Ligne", polygon: "Polygone" };

function gpsPartSummary(part) {
  const n = part.closed ? part.pts.length - 1 : part.pts.length;
  if (part.shape === "polygon") return "Polygone · " + n + " sommet" + (n > 1 ? "s" : "");
  if (part.shape === "line") return "Ligne · " + n + " point" + (n > 1 ? "s" : "");
  return n === 1 ? "Point" : n + " points";
}

function gpsPartsSummary(parts) {
  const filled = parts.filter((p) => p.pts.length);
  if (!filled.length) return "";
  if (filled.length === 1) return gpsPartSummary(filled[0]);
  const count = { points: 0, line: 0, polygon: 0 };
  filled.forEach((p) => { count[p.shape] += 1; });
  const bits = [];
  if (count.points) bits.push(count.points + " groupe" + (count.points > 1 ? "s" : "") + " de points");
  if (count.line) bits.push(count.line + " ligne" + (count.line > 1 ? "s" : ""));
  if (count.polygon) bits.push(count.polygon + " polygone" + (count.polygon > 1 ? "s" : ""));
  return filled.length + " parties · " + bits.join(", ");
}

function gpsWktNum(n) {
  return String(Math.round(Number(n) * 1e7) / 1e7);
}

/** Parties prêtes à l'échange : polygone ouvert de 3 sommets ou plus refermé, formes impossibles rétrogradées. */
function gpsExportParts(parts) {
  return parts.filter((p) => p.pts.length).map((p) => {
    let pts = p.pts.slice();
    let shape = p.shape;
    if (shape === "polygon") {
      if (!gpsRingClosed(pts) && pts.length >= 3) pts = pts.concat([pts[0]]);
      if (pts.length < 4) shape = pts.length >= 2 ? "line" : "points";
    }
    if (shape === "line" && pts.length < 2) shape = "points";
    return { shape: shape, pts: pts };
  });
}

/** WKT GeoSPARQL (CRS84 : longitude puis latitude). */
function gpsPartsToWkt(parts) {
  const list = gpsExportParts(parts);
  if (!list.length) return "";
  const pair = (p) => gpsWktNum(p.lng) + " " + gpsWktNum(p.lat);
  const coords = (pts) => pts.map(pair).join(", ");
  const pointsWkt = (pts) => pts.length === 1 ? "POINT(" + pair(pts[0]) + ")"
    : "MULTIPOINT(" + pts.map((p) => "(" + pair(p) + ")").join(", ") + ")";
  const single = (part) => part.shape === "line" ? "LINESTRING(" + coords(part.pts) + ")"
    : part.shape === "polygon" ? "POLYGON((" + coords(part.pts) + "))"
    : pointsWkt(part.pts);
  const shape = list[0].shape;
  if (!list.every((p) => p.shape === shape)) {
    return "GEOMETRYCOLLECTION(" + list.map(single).join(", ") + ")";
  }
  if (list.length === 1) return single(list[0]);
  if (shape === "line") return "MULTILINESTRING(" + list.map((p) => "(" + coords(p.pts) + ")").join(", ") + ")";
  if (shape === "polygon") return "MULTIPOLYGON(" + list.map((p) => "((" + coords(p.pts) + "))").join(", ") + ")";
  return pointsWkt(list.flatMap((p) => p.pts));
}

/** GeoJSON (RFC 7946 : longitude puis latitude). */
function gpsPartsToGeoJson(parts) {
  const list = gpsExportParts(parts);
  if (!list.length) return "";
  const xy = (p) => [Number(gpsWktNum(p.lng)), Number(gpsWktNum(p.lat))];
  const single = (part) => part.shape === "line" ? { type: "LineString", coordinates: part.pts.map(xy) }
    : part.shape === "polygon" ? { type: "Polygon", coordinates: [part.pts.map(xy)] }
    : part.pts.length === 1 ? { type: "Point", coordinates: xy(part.pts[0]) }
    : { type: "MultiPoint", coordinates: part.pts.map(xy) };
  const shape = list[0].shape;
  let geometry;
  if (!list.every((p) => p.shape === shape)) geometry = { type: "GeometryCollection", geometries: list.map(single) };
  else if (list.length === 1) geometry = single(list[0]);
  else if (shape === "line") geometry = { type: "MultiLineString", coordinates: list.map((p) => p.pts.map(xy)) };
  else if (shape === "polygon") geometry = { type: "MultiPolygon", coordinates: list.map((p) => [p.pts.map(xy)]) };
  else {
    const all = list.flatMap((p) => p.pts);
    geometry = all.length === 1 ? { type: "Point", coordinates: xy(all[0]) } : { type: "MultiPoint", coordinates: all.map(xy) };
  }
  return JSON.stringify(geometry);
}

/** Lit un GeoJSON ; renvoie des parties [{shape, pts:[{x, y}]}] (x = longitude). */
function gpsPartsFromGeoJson(obj, out) {
  const list = out || [];
  if (!obj) return list;
  if (Array.isArray(obj)) { obj.forEach((o) => gpsPartsFromGeoJson(o, list)); return list; }
  if (obj.type === "FeatureCollection") { (obj.features || []).forEach((f) => gpsPartsFromGeoJson(f, list)); return list; }
  if (obj.type === "Feature") return gpsPartsFromGeoJson(obj.geometry, list);
  if (obj.type === "GeometryCollection") { (obj.geometries || []).forEach((g) => gpsPartsFromGeoJson(g, list)); return list; }
  const c = obj.coordinates;
  const pt = (v) => ({ x: Number(v[0]), y: Number(v[1]) });
  switch (obj.type) {
    case "Point": list.push({ shape: "points", pts: [pt(c)] }); break;
    case "MultiPoint": list.push({ shape: "points", pts: c.map(pt) }); break;
    case "LineString": list.push({ shape: "line", pts: c.map(pt) }); break;
    case "MultiLineString": c.forEach((line) => list.push({ shape: "line", pts: line.map(pt) })); break;
    case "Polygon": list.push({ shape: "polygon", pts: (c[0] || []).map(pt) }); break;
    case "MultiPolygon": c.forEach((poly) => list.push({ shape: "polygon", pts: (poly[0] || []).map(pt) })); break;
    default: throw new Error("Type GeoJSON non pris en charge : " + obj.type);
  }
  return list;
}

/** Lit un WKT ; renvoie des parties [{shape, pts:[{x, y}]}]. Seul le contour extérieur des polygones est gardé. */
function gpsPartsFromWkt(text) {
  let i = 0;
  const s = String(text);
  const fail = () => { throw new Error("WKT illisible (position " + (i + 1) + ")."); };
  const skip = () => { while (i < s.length && /\s/.test(s[i])) i++; };
  const word = () => { skip(); const m = /^[A-Za-z]+/.exec(s.slice(i)); if (!m) fail(); i += m[0].length; return m[0].toUpperCase(); };
  const peekWord = () => { skip(); const m = /^[A-Za-z]+/.exec(s.slice(i)); return m ? m[0].toUpperCase() : ""; };
  const accept = (ch) => { skip(); if (s[i] === ch) { i++; return true; } return false; };
  const expect = (ch) => { if (!accept(ch)) fail(); };
  const num = () => { skip(); const m = /^[-+]?(\d+\.?\d*|\.\d+)([eE][-+]?\d+)?/.exec(s.slice(i)); if (!m) fail(); i += m[0].length; return Number(m[0]); };
  const coord = () => {
    const x = num(); const y = num();
    while (true) { skip(); if (/[-+.\d]/.test(s[i] || "")) num(); else break; }
    return { x: x, y: y };
  };
  const coordList = () => { const pts = []; expect("("); do { pts.push(coord()); } while (accept(",")); expect(")"); return pts; };
  const polygon = () => { expect("("); const outer = coordList(); while (accept(",")) coordList(); expect(")"); return outer; };
  const out = [];
  const geometry = () => {
    const type = word();
    const dim = peekWord();
    if (dim === "Z" || dim === "M" || dim === "ZM") word();
    if (peekWord() === "EMPTY") { word(); return; }
    if (type === "POINT") { expect("("); const p = coord(); expect(")"); out.push({ shape: "points", pts: [p] }); }
    else if (type === "MULTIPOINT") {
      const pts = [];
      expect("(");
      do {
        if (accept("(")) { do { pts.push(coord()); } while (accept(",")); expect(")"); } else pts.push(coord());
      } while (accept(","));
      expect(")");
      out.push({ shape: "points", pts: pts });
    }
    else if (type === "LINESTRING") out.push({ shape: "line", pts: coordList() });
    else if (type === "MULTILINESTRING") { expect("("); do { out.push({ shape: "line", pts: coordList() }); } while (accept(",")); expect(")"); }
    else if (type === "POLYGON") out.push({ shape: "polygon", pts: polygon() });
    else if (type === "MULTIPOLYGON") { expect("("); do { out.push({ shape: "polygon", pts: polygon() }); } while (accept(",")); expect(")"); }
    else if (type === "GEOMETRYCOLLECTION") { expect("("); do { geometry(); } while (accept(",")); expect(")"); }
    else throw new Error("Type WKT non pris en charge : " + type);
  };
  geometry();
  skip();
  if (i < s.length) fail();
  return out;
}

/**
 * Lit un WKT (GeoSPARQL) ou un GeoJSON. Renvoie des parties [{shape, pts:[{lat, lng}]}].
 * Un WKT préfixé <…/EPSG/0/4326> est lu latitude puis longitude ; sinon longitude puis latitude.
 */
function gpsParseGeometry(raw) {
  const text = String(raw || "").trim();
  if (!text) throw new Error("Rien à importer.");
  let parts;
  let latFirst = false;
  if (text.charAt(0) === "{" || text.charAt(0) === "[") {
    let obj;
    try { obj = JSON.parse(text); } catch (e) { throw new Error("GeoJSON illisible."); }
    parts = gpsPartsFromGeoJson(obj);
  } else {
    const crs = text.match(/^<([^>]*)>\s*/);
    latFirst = !!(crs && /EPSG\/0\/4326$/i.test(crs[1]));
    parts = gpsPartsFromWkt(crs ? text.slice(crs[0].length) : text);
  }
  parts = parts.filter((p) => p.pts.length).map((p) => ({
    shape: p.shape,
    pts: p.pts.map((v) => latFirst ? { lat: v.x, lng: v.y } : { lat: v.y, lng: v.x })
  }));
  if (!parts.length) throw new Error("Aucune coordonnée trouvée.");
  const all = parts.flatMap((p) => p.pts);
  const bad = all.find((p) => !Number.isFinite(p.lat) || !Number.isFinite(p.lng) || Math.abs(p.lat) > 90 || Math.abs(p.lng) > 180);
  if (bad) {
    const swapped = Math.abs(bad.lng) <= 90 && Math.abs(bad.lat) <= 180;
    throw new Error(swapped
      ? "Latitude hors limites : les valeurs semblent être dans l'ordre latitude longitude. En WKT et en GeoJSON, la longitude vient en premier."
      : "Coordonnée hors limites (latitude −90 à 90, longitude −180 à 180).");
  }
  return parts;
}

/* ---- Carte de la fiche (lecture) ---- */

function gpsVisibleCount() {
  return gpsMap.points.length;
}

function gpsBadgeText() {
  if (gpsMap.edit && !gpsMap.points.length) return "Cliquez pour poser un point";
  return gpsPartsSummary(gpsMap.parts || []) || "Point";
}

function gpsOsmUrl(pt) {
  if (!pt) return "#";
  const lat = encodeURIComponent(pt.lat);
  const lng = encodeURIComponent(pt.lng);
  return "https://www.openstreetmap.org/?mlat=" + lat + "&mlon=" + lng + "#map=16/" + lat + "/" + lng;
}

function gpsAccent() {
  return getComputedStyle(document.documentElement).getPropertyValue("--accent").trim() || "#1f7a5c";
}

function gpsDrawLatLngs() {
  return gpsMap.points.map((p) => [p.lat, p.lng]);
}

function formatGpsNum(n) {
  const text = String(Math.round(Number(n) * 1e6) / 1e6);
  return text.indexOf(".") >= 0 ? text : text + ".0";
}

function writeGpsEditCoord(index, lat, lng) {
  const latIn = document.querySelector("[data-gps-axis='lat'][data-index='" + index + "']");
  const lngIn = document.querySelector("[data-gps-axis='lng'][data-index='" + index + "']");
  const latText = formatGpsNum(lat);
  const lngText = formatGpsNum(lng);
  if (latIn) latIn.value = latText;
  if (lngIn) lngIn.value = lngText;
  const btn = document.querySelector("#cvGpsPts [data-act='gps-map-goto'][data-index='" + index + "']");
  if (btn) {
    btn.setAttribute("data-lat", latText);
    btn.setAttribute("data-lng", lngText);
  }
}

function bindGpsEditHandlers(map) {
  const canvas = map.getContainer();
  if (canvas) canvas.style.cursor = "crosshair";
  map.on("dragstart", () => { gpsMap.ignoreClick = true; });
  map.on("dragend", () => {
    window.setTimeout(() => { gpsMap.ignoreClick = false; }, 220);
  });
  map.on("click", (e) => {
    if (gpsMap.ignoreClick) return;
    const latEl = document.querySelector("[id$='gpsClickLat']");
    const lngEl = document.querySelector("[id$='gpsClickLng']");
    const go = document.querySelector("[id$='gpsClickAdd']");
    if (!latEl || !lngEl || !go) return;
    latEl.value = formatGpsNum(e.latlng.lat);
    lngEl.value = formatGpsNum(e.latlng.lng);
    go.click();
  });
}

function ensureLeaflet() {
  if (window.L) return Promise.resolve();
  if (ensureLeaflet._p) return ensureLeaflet._p;
  const cssHref = document.body.getAttribute("data-leaflet-css") || "";
  const jsHref = document.body.getAttribute("data-leaflet-js") || "";
  ensureLeaflet._p = new Promise((resolve, reject) => {
    if (!jsHref) {
      reject(new Error("leaflet"));
      return;
    }
    if (cssHref && !document.querySelector("link[data-leaflet]")) {
      const css = document.createElement("link");
      css.rel = "stylesheet";
      css.href = cssHref;
      css.dataset.leaflet = "1";
      document.head.appendChild(css);
    }
    const script = document.createElement("script");
    script.src = jsHref;
    script.onload = () => resolve();
    script.onerror = () => reject(new Error("leaflet"));
    document.head.appendChild(script);
  });
  return ensureLeaflet._p;
}

function destroyGpsMap(slot) {
  try {
    if (gpsMap[slot]) gpsMap[slot].remove();
  } catch (err) { /* ajax already replaced the map container */ }
  gpsMap[slot] = null;
  if (slot === "mini") {
    gpsMap.miniEl = null;
    gpsMap.markersMini = [];
  } else {
    gpsMap.bigEl = null;
    gpsMap.markersBig = [];
  }
}

function destroyGpsMaps() {
  destroyGpsMap("mini");
  destroyGpsMap("big");
}

function closeGpsLightbox(opts) {
  const open = gpsMap.lightbox;
  gpsMap.lightbox = false;
  document.body.classList.remove("is-gps-lightbox");
  const box = $("#cvGpsLightbox");
  if (box) {
    box.hidden = true;
    box.setAttribute("aria-hidden", "true");
  }
  destroyGpsMap("big");
  if (open && !(opts && opts.restoreFocus === false)) {
    const fab = $("[data-act='gps-map-expand']");
    if (fab) fab.focus();
  }
  return open;
}

function updateGpsMeta() {
  const n = gpsVisibleCount();
  const pt = gpsMap.points[Math.min(gpsMap.index, Math.max(n - 1, 0))];
  const badge = $("#cvGpsBadge");
  if (badge) badge.textContent = gpsBadgeText();
  const cap = $("#cvGpsLightboxCap");
  if (cap) {
    cap.textContent = pt
        ? gpsBadgeText() + " · " + pt.lat + "  " + pt.lng
        : gpsBadgeText();
  }
  const href = gpsOsmUrl(pt);
  const osm = $("#cvGpsOsm");
  if (osm) osm.href = href;
  const osmBig = $("#cvGpsLightboxOsm");
  if (osmBig) osmBig.href = href;
  const visibleOf = gpsMap.visibleOf || {};
  const onIndex = pt ? pt.index : -1;
  $$("#cvGpsPts .gps-pt").forEach((btn, i) => {
    const row = btn.closest("li");
    const ordinal = visibleOf[i];
    if (row) row.hidden = !gpsMap.edit && ordinal === undefined;
    const num = btn.querySelector(".gps-pt-n");
    if (num && ordinal !== undefined) num.textContent = String(gpsMap.points[ordinal].n);
    btn.classList.toggle("is-on", i === onIndex);
  });
  paintGpsPartHeads();
  paintGpsGeoText();
}

/* Coordonnées de la fiche en texte d'échange : WKT GeoSPARQL par défaut, GeoJSON à la demande. */
const GPS_GEO_FORMAT_KEY = "ot.gpsGeoFormat";

function gpsGeoFormat() {
  const sel = $("#cvGpsFormat");
  if (sel && sel.value) return sel.value;
  return "wkt";
}

function gpsGeoText() {
  const parts = (gpsMap.parts || []).map((part) => ({ shape: part.shape, pts: part.pts }));
  return gpsGeoFormat() === "geojson" ? gpsPartsToGeoJson(parts) : gpsPartsToWkt(parts);
}

function paintGpsGeoText() {
  const box = $("#cvGpsGeoText");
  if (!box) return;
  const sel = $("#cvGpsFormat");
  if (sel && !sel.dataset.bound) {
    sel.dataset.bound = "1";
    let saved = "";
    try { saved = localStorage.getItem(GPS_GEO_FORMAT_KEY) || ""; } catch (err) { /* stockage indisponible */ }
    if (saved === "geojson" || saved === "wkt") sel.value = saved;
    sel.addEventListener("change", () => {
      try { localStorage.setItem(GPS_GEO_FORMAT_KEY, sel.value); } catch (err) { /* stockage indisponible */ }
      paintGpsGeoText();
    });
  }
  box.textContent = gpsGeoText();
}

function copyGpsGeoText(btn) {
  const text = gpsGeoText();
  if (!text) return;
  const done = () => {
    if (typeof toast === "function") toast("Coordonnées copiées");
    if (btn) {
      const label = btn.textContent;
      btn.textContent = "Copié";
      setTimeout(() => { btn.textContent = label; }, 1400);
    }
  };
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(text).then(done, () => selectGpsGeoText());
  } else {
    selectGpsGeoText();
  }
}

/** Sans presse-papiers : on sélectionne le texte pour une copie à la main. */
function selectGpsGeoText() {
  const box = $("#cvGpsGeoText");
  if (!box || !window.getSelection) return;
  const range = document.createRange();
  range.selectNodeContents(box);
  const sel = window.getSelection();
  sel.removeAllRanges();
  sel.addRange(range);
}

/** En-têtes « Ligne 1 », « Polygone 2 »… dans la liste quand la géométrie a plusieurs parties. */
function paintGpsPartHeads() {
  const list = $("#cvGpsPts");
  if (!list) return;
  $$(".gps-part-head", list).forEach((el) => el.remove());
  const parts = (gpsMap.parts || []).filter((p) => p.pts.length);
  if (parts.length < 2) return;
  parts.forEach((part, k) => {
    const first = list.querySelector("[data-act='gps-map-goto'][data-index='" + part.pts[0].index + "']");
    const row = first && first.closest("li");
    if (!row) return;
    const head = document.createElement("li");
    head.className = "gps-part-head";
    head.textContent = GPS_SHAPE_LABEL[part.shape] + " " + (k + 1) + " · " + gpsPartSummary(part).replace(/^[^·]*· /, "");
    row.parentNode.insertBefore(head, row);
  });
}

/** Clic dans la liste : l'index est celui de la ligne (points de fermeture compris). */
function selectGpsPointByRow(rowIndex) {
  const ordinal = (gpsMap.visibleOf || {})[rowIndex];
  selectGpsPoint(ordinal === undefined ? 0 : ordinal);
}

function paintGpsPins(markers) {
  (markers || []).forEach((marker, i) => {
    const el = marker.getElement();
    if (el) el.classList.toggle("is-on", i === gpsMap.index);
  });
}

function selectGpsPoint(index) {
  const n = gpsVisibleCount();
  if (!n) return;
  gpsMap.index = ((index % n) + n) % n;
  updateGpsMeta();
  paintGpsPins(gpsMap.markersMini);
  paintGpsPins(gpsMap.markersBig);
  const pt = gpsMap.points[gpsMap.index];
  if (!pt) return;
  const ll = [pt.lat, pt.lng];
  if (gpsMap.mini) gpsMap.mini.panTo(ll);
  if (gpsMap.big) gpsMap.big.panTo(ll);
}

function mountGpsLayer(map, markerSlot) {
  const latlngs = gpsDrawLatLngs();
  if (!latlngs.length || !window.L) return;
  const accent = gpsAccent();
  (gpsMap.parts || []).forEach((part) => {
    const ll = part.pts.map((p) => [p.lat, p.lng]);
    if (part.shape === "polygon" && ll.length >= 3) {
      L.polygon(part.closed ? ll.slice(0, -1) : ll,
        { color: accent, weight: 2.5, fillColor: accent, fillOpacity: 0.18 }).addTo(map);
    } else if (part.shape === "line" && ll.length >= 2) {
      L.polyline(ll, { color: accent, weight: 3 }).addTo(map);
    }
  });
  const markers = latlngs.map((ll, i) => {
    const marker = L.marker(ll, {
      draggable: !!gpsMap.edit,
      icon: L.divIcon({
        className: "gps-pin" + (i === gpsMap.index ? " is-on" : ""),
        html: '<span class="gps-pin-n">' + (gpsMap.points[i] ? gpsMap.points[i].n : i + 1) + "</span>",
        iconSize: [22, 22],
        iconAnchor: [11, 11]
      })
    }).addTo(map);
    marker.on("click", () => selectGpsPoint(i));
    if (gpsMap.edit) {
      marker.on("dragstart", () => { gpsMap.ignoreClick = true; });
      marker.on("dragend", (ev) => {
        const next = ev.target.getLatLng();
        writeGpsEditCoord(i, next.lat, next.lng);
        gpsMap.points[i] = Object.assign({}, gpsMap.points[i], { lat: next.lat, lng: next.lng });
        mountGpsMini();
        window.setTimeout(() => { gpsMap.ignoreClick = false; }, 220);
      });
    }
    return marker;
  });
  gpsMap[markerSlot] = markers;
  if (latlngs.length === 1) map.setView(latlngs[0], 14);
  else map.fitBounds(L.latLngBounds(latlngs).pad(0.14));
}

function mountGpsMini() {
  const canvas = $("#cvGpsCanvas");
  if (!canvas || !window.L) return;
  if (!gpsMap.points.length && !gpsMap.edit) return;
  destroyGpsMap("mini");
  gpsMap.miniEl = canvas;
  gpsMap.mini = L.map(canvas, {
    scrollWheelZoom: false,
    doubleClickZoom: !gpsMap.edit,
    attributionControl: true
  });
  L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
    maxZoom: 19,
    attribution: "© OpenStreetMap"
  }).addTo(gpsMap.mini);
  if (gpsMap.points.length) mountGpsLayer(gpsMap.mini, "markersMini");
  else gpsMap.mini.setView([46.7, 2.5], 5);
  if (gpsMap.edit) bindGpsEditHandlers(gpsMap.mini);
  const refreshMini = () => gpsMap.mini && gpsMap.mini.invalidateSize();
  requestAnimationFrame(refreshMini);
  setTimeout(refreshMini, 260);
}

function mountGpsBig() {
  const canvas = $("#cvGpsLightboxCanvas");
  if (!canvas || !window.L || !gpsMap.points.length) return;
  destroyGpsMap("big");
  gpsMap.bigEl = canvas;
  gpsMap.big = L.map(canvas, { scrollWheelZoom: true, attributionControl: true });
  L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
    maxZoom: 19,
    attribution: "© OpenStreetMap"
  }).addTo(gpsMap.big);
  mountGpsLayer(gpsMap.big, "markersBig");
  const refreshBig = () => gpsMap.big && gpsMap.big.invalidateSize();
  requestAnimationFrame(refreshBig);
  setTimeout(refreshBig, 80);
}

function openGpsLightbox() {
  if (!gpsMap.points.length) return;
  if (typeof closeImgLightbox === "function") closeImgLightbox({ restoreFocus: false });
  gpsMap.lightbox = true;
  document.body.classList.add("is-gps-lightbox");
  const box = $("#cvGpsLightbox");
  if (box) {
    box.hidden = false;
    box.setAttribute("aria-hidden", "false");
  }
  updateGpsMeta();
  ensureLeaflet().then(() => {
    if (!gpsMap.lightbox) return;
    mountGpsBig();
    const closeBtn = box && box.querySelector("[data-act='gps-lightbox-close']");
    if (closeBtn) closeBtn.focus();
  }).catch(() => {});
}

function bindGpsMap() {
  const cv = document.querySelector("#viewLive .cv.is-on");
  const conceptId = cv ? (cv.getAttribute("data-id") || "") : "";
  if (conceptId !== gpsMap.conceptId) {
    closeGpsLightbox({ restoreFocus: false });
    gpsMap.index = 0;
    gpsMap.conceptId = conceptId;
  }
  const root = $("#cvGpsMap");
  const gen = ++gpsMap.gen;
  if (!root) {
    closeGpsLightbox({ restoreFocus: false });
    destroyGpsMaps();
    gpsMap.points = [];
    gpsMap.index = 0;
    gpsMap.edit = false;
    return;
  }
  gpsMap.edit = root.getAttribute("data-edit") === "1";
  const all = $$("#cvGpsPts [data-act='gps-map-goto']").map((btn, i) => ({
    index: i,
    lat: parseFloat(btn.getAttribute("data-lat") || ""),
    lng: parseFloat(btn.getAttribute("data-lng") || ""),
    part: parseInt(btn.getAttribute("data-part") || "0", 10) || 0,
    shape: btn.getAttribute("data-shape") || ""
  })).filter((p) => Number.isFinite(p.lat) && Number.isFinite(p.lng));
  gpsMap.parts = gpsPartsOf(all);
  // Points affichés : sans le point qui referme chaque polygone ; numérotés dans leur partie.
  const points = [];
  const visibleOf = {};
  gpsMap.parts.forEach((part) => {
    const shown = part.closed ? part.pts.slice(0, -1) : part.pts;
    shown.forEach((p, k) => {
      visibleOf[p.index] = points.length;
      points.push(Object.assign({}, p, { n: k + 1 }));
    });
  });
  gpsMap.points = points;
  gpsMap.visibleOf = visibleOf;
  const n = gpsVisibleCount();
  if (gpsMap.index >= n) gpsMap.index = 0;
  updateGpsMeta();
  if (gpsMap.miniEl && gpsMap.miniEl !== $("#cvGpsCanvas")) destroyGpsMap("mini");
  if (gpsMap.bigEl && gpsMap.bigEl !== $("#cvGpsLightboxCanvas")) destroyGpsMap("big");
  if (!points.length && !gpsMap.edit) {
    destroyGpsMaps();
    return;
  }
  ensureLeaflet().then(() => {
    if (gen !== gpsMap.gen) return;
    mountGpsMini();
    if (gpsMap.lightbox) {
      const box = $("#cvGpsLightbox");
      if (box) {
        box.hidden = false;
        box.setAttribute("aria-hidden", "false");
      }
      document.body.classList.add("is-gps-lightbox");
      mountGpsBig();
    }
  }).catch(() => {
    if (gen !== gpsMap.gen) return;
    const canvas = $("#cvGpsCanvas");
    if (canvas) {
      canvas.classList.add("is-off");
      canvas.textContent = "Carte indisponible";
    }
  });
}

function applyDndFlash() {
  const host = document.getElementById("previewDetailState");
  if (!host) return;
  [
    ["data-flash-dnd", "data-flash-dnd-token", "_dndToken"],
    ["data-flash-copy", "data-flash-copy-token", "_copyToken"],
    ["data-flash-move", "data-flash-move-token", "_moveToken"],
    ["data-flash-ark", "data-flash-ark-token", "_arkToken"],
    ["data-flash-csv", "data-flash-csv-token", "_csvToken"],
    ["data-flash-skos", "data-flash-skos-token", "_skosToken"],
    ["data-flash-loop", "data-flash-loop-token", "_loopToken"],
    ["data-flash-del", "data-flash-del-token", "_delToken"],
    ["data-flash-facet", "data-flash-facet-token", "_facetToken"],
    ["data-flash-type", "data-flash-type-token", "_typeToken"],
    ["data-flash-ctype", "data-flash-ctype-token", "_ctypeToken"],
    ["data-flash-nt", "data-flash-nt-token", "_ntToken"]
  ].forEach(([msgAttr, tokenAttr, key]) => {
    const msg = host.getAttribute(msgAttr);
    const token = host.getAttribute(tokenAttr);
    if (!msg || !token || token === applyConceptLabelUi[key]) return;
    applyConceptLabelUi[key] = token;
    if (typeof toast === "function") toast(msg, { soft: true });
  });
}

function paintCutNode() {
  const host = document.getElementById("previewDetailState");
  const cutId = ((host && host.getAttribute("data-cut-id")) || "").trim();
  document.querySelectorAll("#panelTree .tn.is-cut").forEach((el) => el.classList.remove("is-cut"));
  if (!cutId) return;
  const escaped = window.CSS && CSS.escape ? CSS.escape(cutId) : cutId.replace(/\\/g, "\\\\").replace(/"/g, '\\"');
  document.querySelectorAll('#panelTree .tn[data-id="' + escaped + '"]').forEach((el) => el.classList.add("is-cut"));
}

function syncSourceLangBadge(textEl, fromSource, code) {
  const line = textEl.closest(".tn-line") || textEl.parentElement;
  if (!line) return;
  let badge = null;
  for (const child of line.children) {
    if (child.classList && child.classList.contains("tn-lang")) {
      badge = child;
      break;
    }
  }
  if (!fromSource || !code) {
    if (badge) badge.remove();
    return;
  }
  if (!badge) {
    badge = document.createElement("span");
    badge.className = "tn-lang";
    textEl.insertAdjacentElement("afterend", badge);
  }
  badge.textContent = code;
}

function applyConceptLabelUi(source) {
  applyDndFlash();
  paintCutNode();
  const cv = document.querySelector("#viewLive .cv.is-on");
  if (!cv) {
    closeImgLightbox({ restoreFocus: false });
    closeGpsLightbox({ restoreFocus: false });
    return;
  }
  const flashes = [
    { msg: cv.getAttribute("data-flash"), token: cv.getAttribute("data-flash-token"), kind: "label" },
    { msg: cv.getAttribute("data-flash-coll"), token: cv.getAttribute("data-flash-coll-token"), kind: "coll" },
    { msg: cv.getAttribute("data-flash-rel"), token: cv.getAttribute("data-flash-rel-token"), kind: "rel" },
    { msg: cv.getAttribute("data-flash-tr"), token: cv.getAttribute("data-flash-tr-token"), kind: "tr" },
    { msg: cv.getAttribute("data-flash-note"), token: cv.getAttribute("data-flash-note-token"), kind: "note" },
    { msg: cv.getAttribute("data-flash-res"), token: cv.getAttribute("data-flash-res-token"), kind: "res" },
    { msg: cv.getAttribute("data-flash-align"), token: cv.getAttribute("data-flash-align-token"), kind: "align" },
    { msg: cv.getAttribute("data-flash-align-edit"), token: cv.getAttribute("data-flash-align-edit-token"), kind: "alignEdit" },
    { msg: cv.getAttribute("data-flash-cand"), token: cv.getAttribute("data-flash-cand-token"), kind: "cand" }
  ];
  flashes.forEach((item) => {
    if (!item.msg || !item.token) return;
    const seenKey = "_" + item.kind + "Token";
    if (item.token === applyConceptLabelUi[seenKey]) return;
    applyConceptLabelUi[seenKey] = item.token;
    if (typeof toast === "function") toast(item.msg, { soft: true });
    if (item.kind === "coll" && typeof invalidateCollectionTree === "function") {
      invalidateCollectionTree();
      if (typeof ensureCollectionTree === "function") ensureCollectionTree();
    }
    if (item.kind === "rel" && cv.getAttribute("data-rel-tree") === "1"
        && typeof revealTreeConcept === "function") {
      revealTreeConcept(cv.getAttribute("data-id"));
    }
  });
  const id = cv.getAttribute("data-id");
  const pref = cv.getAttribute("data-pref");
  if (id && pref && pref !== "(" + id + ")") {
    const escaped = window.CSS && CSS.escape ? CSS.escape(id) : id.replace(/\\/g, "\\\\").replace(/"/g, '\\"');
    const fromSource = cv.getAttribute("data-pref-source") === "1";
    const lang = (cv.getAttribute("data-pref-lang") || "").trim();
    document.querySelectorAll('.tn-label[data-id="' + escaped + '"] .tn-text').forEach((el) => {
      el.textContent = pref;
      el.classList.toggle("is-source", fromSource);
      syncSourceLangBadge(el, fromSource, lang);
    });
  }
  try { bindImgGallery(); } catch (err) { /* gallery DOM already swapped by ajax */ }
  try { bindGpsMap(); } catch (err) { /* leaflet container already swapped by ajax */ }
  const editing = document.querySelector("#viewLive .cblock.is-editing");
  if (!editing) {
    closeLabelFacetPicker();
    closeCvCollPicker();
    closeAllRelPickers();
    closeCrelPicker();
    playLabelBlockEnter(false);
    return;
  }
  const card = editing.getAttribute("data-card-id");
  if (card === "contexte") {
    closeCvCollPicker();
    closeAllRelPickers();
    closeCrelPicker();
    bindLabelFacetPicker();
    bindTermTags();
  } else if (card === "collections") {
    // Bloc Appartenance : facettes et collections s'éditent séparément (ou ensemble) ;
    // on branche chaque sélecteur affiché, sinon les facettes déjà rattachées n'apparaissent pas
    closeAllRelPickers();
    closeCrelPicker();
    if ($("#labelFacetPick")) bindLabelFacetPicker(); else closeLabelFacetPicker();
    if ($("#cvCollPick")) bindCvCollPicker(); else closeCvCollPicker();
  } else if (card === "relations") {
    closeLabelFacetPicker();
    closeCvCollPicker();
    closeCrelPicker();
    bindRelPickers();
    requestAnimationFrame(bindRelPickers);
  } else if (card === "traductions") {
    closeLabelFacetPicker();
    closeCvCollPicker();
    closeAllRelPickers();
    closeCrelPicker();
    seedConceptTrFromHidden();
  } else if (card === "f-tr") {
    closeLabelFacetPicker();
    closeCvCollPicker();
    closeAllRelPickers();
    closeCrelPicker();
    seedFacetCardTrFromHidden();
  } else if (card === "f-mem") {
    closeLabelFacetPicker();
    closeCvCollPicker();
    closeAllRelPickers();
    closeCrelPicker();
    seedFacetCardMemFromHidden();
  } else if (card === "f-notes") {
    closeLabelFacetPicker();
    closeCvCollPicker();
    closeAllRelPickers();
    closeCrelPicker();
    seedFacetCardNotesFromHidden();
  } else if (card === "notes") {
    closeLabelFacetPicker();
    closeCvCollPicker();
    closeAllRelPickers();
    closeCrelPicker();
    seedConceptNotesFromHidden();
  } else if (card === "ressources") {
    closeLabelFacetPicker();
    closeCvCollPicker();
    closeAllRelPickers();
    closeCrelPicker();
    try { closeImgLightbox({ restoreFocus: false }); } catch (err) { /* ignore */ }
    try { closeGpsLightbox({ restoreFocus: false }); } catch (err) { /* ignore */ }
    seedConceptResFromHidden();
    requestAnimationFrame(seedConceptResFromHidden);
  } else if (card === "alignement") {
    closeLabelFacetPicker();
    closeCvCollPicker();
    closeAllRelPickers();
    closeCrelPicker();
  }
  if (card !== "ressources") {
    try { if (typeof destroyConceptResGpsMap === "function") destroyConceptResGpsMap(); } catch (err) { /* ignore */ }
    try { if (typeof closeConceptResImgLightbox === "function") closeConceptResImgLightbox(); } catch (err) { /* ignore */ }
  }
  playLabelBlockEnter(true);
  const sourceId = source && source.id ? String(source.id) : "";
  if (/gpsClickAdd|alignAutoStart|alignCompareStart|alignAutoAdd|alignDeleteSave|alignReplaceSave/.test(sourceId)) return;
  if (/trRemove|noteRemove|resRemove|imgRemove|gpsRemove/.test(sourceId)) return;
  if (editing.contains(document.activeElement)) return;
  const input = editing.querySelector("#cvRelQ")
      || editing.querySelector("#cvTrList .st-input")
      || editing.querySelector("#cvNoteBody textarea")
      || editing.querySelector("#cvResLinks .st-input")
      || editing.querySelector(".crow.is-editing .st-input")
      || editing.querySelector(".cblock-edit-row .st-input")
      || editing.querySelector(".search-input");
  if (input) input.focus({ preventScroll: true });
}

function playLabelBlockEnter(nowEditing) {
  const editingEl = document.querySelector("#viewLive .cblock.is-editing");
  const id = editingEl
      ? editingEl.getAttribute("data-card-id")
      : playLabelBlockEnter._id;
  const block = editingEl
      || (id ? document.querySelector("#viewLive .cblock[data-card-id='" + id + "']") : null);
  if (id) playLabelBlockEnter._id = id;
  if (!block) return;
  const was = playLabelBlockEnter._editing;
  playLabelBlockEnter._editing = nowEditing;
  if (typeof was !== "boolean" || was === nowEditing) return;
  const body = block.querySelector(".cblock-body");
  if (body) body.classList.add("is-enter");
  block.classList.remove("is-swap", "is-leaving");
}

function interceptLabelEditSwap(e) {
  const start = e.target.closest("[id$='labelEditStart'], [id$='labelPrefEditStart'], [id$='labelAltsEditStart'], [id$='labelHiddenEditStart'], [id$='trPrefEditStart'], [id$='trAltsEditStart'], [id$='collEditStart'], [id$='facetBelongEditStart'], [id$='relEditStart'], [id$='relEditBt'], [id$='relEditNt'], [id$='relEditRt'], [id$='crelEditStart'], [id$='trEditStart'], [id$='noteEditStart'], [id$='resEditStart'], [id$='resEditLinks'], [id$='resEditImages'], [id$='resEditGps'], [id$='alignEditStart']");
  const cancel = e.target.closest("[id$='labelEditCancel'], [id$='trFieldCancel'], [id$='collEditCancel'], [id$='relEditCancel'], [id$='crelEditCancel'], [id$='trEditCancel'], [id$='noteEditCancel'], [id$='resEditCancel'], [id$='alignAutoClose'], [id$='alignAutoCancelFoot']");
  const trigger = start || cancel;
  if (!trigger) return;
  const block = trigger.closest(".cblock")
    || document.querySelector("#viewLive .cblock[data-card-id='contexte']");
  if (!block || block.classList.contains("is-swap")) return;
  e.preventDefault();
  e.stopImmediatePropagation();
  if (block.classList.contains("is-leaving")) return;
  const leaving = block.querySelector(".cblock-body");
  block.classList.add("is-leaving");
  if (leaving) leaving.classList.add("is-leave");
  const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  let done = false;
  const go = () => {
    if (done) return;
    done = true;
    block.classList.remove("is-leaving");
    block.classList.add("is-swap");
    trigger.click();
  };
  if (reduce || !leaving) {
    go();
    return;
  }
  leaving.addEventListener("animationend", go, { once: true });
  setTimeout(go, 260);
}

