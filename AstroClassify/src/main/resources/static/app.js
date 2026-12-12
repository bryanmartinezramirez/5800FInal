const $ = (id) => document.getElementById(id);
let current,
  graph = [];
async function api(url, options) {
  const response = await fetch(url, options);
  const body = await response.text();
  let data;
  try { data = body ? JSON.parse(body) : null; } catch (_) { data = null; }
  if (!response.ok) throw new Error(data?.message || (response.status === 413 ? "File exceeds the server upload limit (100 MB)." : `Server returned HTTP ${response.status}. Check the file format and terminal log.`));
  if (data == null) throw new Error(`Server returned no readable JSON (HTTP ${response.status}). Check the terminal log.`);
  return data;
}
function notice(text, error = false) {
  $("notice").textContent = text;
  $("notice").className = error ? "error" : "";
}
function plot(points) {
  graph = points;
  const canvas = $("plot"),
    box = canvas.getBoundingClientRect(),
    dpr = window.devicePixelRatio || 1;
  canvas.width = box.width * dpr;
  canvas.height = box.height * dpr;
  const c = canvas.getContext("2d");
  c.scale(dpr, dpr);
  const left = 48,
    right = box.width - 12,
    top = 14,
    bottom = box.height - 40;
  if (!points.length) { $("plotRange").textContent = "—"; return; }
  const xs = points.map((p) => p.wave),
    ys = points
      .flatMap((p) => [p.observed, p.reference])
      .filter(Number.isFinite);
  const lo = Math.min(...xs),
    hi = Math.max(...xs),
    ymin = Math.min(0, ...ys),
    ymax = Math.max(1, ...ys) * 1.06;
  const xx = (x) => left + ((x - lo) / (hi - lo)) * (right - left),
    yy = (y) => bottom - ((y - ymin) / (ymax - ymin)) * (bottom - top);
  $("plotRange").textContent = lo.toFixed(3) + "–" + hi.toFixed(3) + " µm";
  c.font = "11px monospace";
  c.fillStyle = "#bbcec3";
  c.strokeStyle = "#395358";
  c.lineWidth = 1;
  for (let i = 0; i <= 4; i++) {
    const y = ymin + ((ymax - ymin) * i) / 4;
    c.beginPath();
    c.moveTo(left, yy(y));
    c.lineTo(right, yy(y));
    c.stroke();
    c.fillText(y.toFixed(1), 8, yy(y) + 3);
  }
  for (let i = 0; i <= 5; i++) {
    const x = lo + ((hi - lo) * i) / 5;
    c.fillText(x.toFixed(2), xx(x) - 13, bottom + 16);
  }
  c.fillText("Wavelength (µm)", (right + left) / 2 - 48, bottom + 34);
  c.fillText("Relative flux", left + 3, 12);
  for (const [key, color] of [
    ["reference", "#edbf75"],
    ["observed", "#a8e6c9"],
  ]) {
    c.beginPath();
    c.strokeStyle = color;
    c.lineWidth = key === "reference" ? 2.6 : 1.5;
    c.setLineDash(key === "reference" ? [6, 4] : []);
    let pen = false,
      previous;
    for (const p of points) {
      const y = p[key];
      if (y == null) {
        pen = false;
        continue;
      }
      if (pen && p.wave - previous < 0.07) c.lineTo(xx(p.wave), yy(y));
      else c.moveTo(xx(p.wave), yy(y));
      previous = p.wave;
      pen = true;
    }
    c.stroke();
  }
  c.fillStyle = "#f4a187";
  for (const p of points) if (p.contaminated) {
    c.beginPath(); c.arc(xx(p.wave), yy(p.observed), 3, 0, 2*Math.PI); c.fill();
  }
}
function showPreview(p, rejection) {
  current = null;
  $("csvCatalog").hidden = true;
  $("analysis").hidden = true;
  $("diagnostic").hidden = false;
  $("plotTitle").textContent = p.filename + (p.hdu == null ? "" : " · HDU " + p.hdu);
  $("caption").textContent = "Observed flux / max absolute flux (display only). Flagged bins remain visible; no reference fit.";
  $("refLegend").hidden = true; $("flagLegend").hidden = false;
  plot(p.plot);
  $("qualityTitle").textContent = rejection ? "Classification not performed" : "Spectrum quality preview";
  $("qualitySummary").textContent = p.cleanBins + " clean / " + p.bins + " valid bins · " + (p.bins-p.cleanBins) + " flagged · " + p.minUm.toFixed(3) + "–" + p.maxUm.toFixed(3) + " µm";
  $("qualityMetrics").replaceChildren();
  for (const [label,value] of [["SNR (1.30–1.45 µm)",p.snr],["Flagged (%)",p.flaggedPercent],["J ratio",p.ratios.j],["H ratio",p.ratios.h],["K ratio",p.ratios.k]]) {
    const card=document.createElement("div"), b=document.createElement("b"), t=document.createElement("span");
    card.className="metric"; b.textContent=!Number.isFinite(value) ? "Unavailable" : value.toFixed(3); t.textContent=label; card.append(b,t); $("qualityMetrics").append(card);
  }
  $("qualityWarnings").replaceChildren();
  for (const text of [...new Set([...(rejection ? [rejection] : []), ...p.warnings])]) {
    const li=document.createElement("li"); li.textContent=text; $("qualityWarnings").append(li);
  }
  $("qualityWindows").replaceChildren();
  for (const w of p.windows) {
    const tr=document.createElement("tr");
    for (const value of [w.low.toFixed(2)+"–"+w.high.toFixed(2), w.cleanBins, w.required ? (w.cleanBins>=2 ? "Pass" : "Missing") : "Optional"]) {
      const td=document.createElement("td"); td.textContent=value; tr.append(td);
    }
    $("qualityWindows").append(tr);
  }
}
function show(d) {
  current = d;
  $("csvCatalog").hidden = true;
  $("diagnostic").hidden = true; $("refLegend").hidden = false; $("flagLegend").hidden = true;
  const r = d.result;
  $("analysis").hidden = false;
  $("plotTitle").textContent =
    r.filename + (r.hdu == null ? "" : " · HDU " + r.hdu);
  $("caption").textContent =
    r.source + " · Normalized median flux at 1.30–1.45 µm";
  plot(r.plot);
  $("nearest").textContent =
    r.type +
    ([r.ratios.j, r.ratios.h, r.ratios.k].some(v => v == null)
      ? " · partial coverage, exploratory match only"
      : r.candidate
      ? " · within selection cutoff"
      : " · outside selection cutoff");
  $("provenance").textContent =
    r.source + " · " + r.algorithm + " · " + r.cleanBins + " retained bins";
  $("metrics").replaceChildren();
  for (const [label, value] of [
    ["Median SNR", r.snr],
    ["J ratio", r.ratios.j],
    ["H ratio", r.ratios.h],
    ["K ratio", r.ratios.k],
    ["Distance", r.distance],
  ]) {
    const card = document.createElement("div");
    card.className = "metric";
    const b = document.createElement("b"),
      s = document.createElement("span");
    b.textContent = value == null ? "Not covered" : value > 1e8 ? "No overlap" : value.toFixed(3);
    s.textContent = label;
    card.append(b, s);
    $("metrics").append(card);
  }
  $("review-state").textContent = "Review · " + d.status;
  $("steps").textContent = r.steps.join(" → ");
  $("actions").replaceChildren();
  for (const state of d.allowed.slice().sort()) {
    const btn = document.createElement("button");
    btn.textContent = {
      PENDING: "Reopen",
      ACCEPTED: "Accept",
      REJECTED: "Reject",
      FLAGGED: "Flag",
    }[state];
    btn.onclick = async () => {
      try {
        show(
          await api("/api/spectra/" + r.id + "/review", {
            method: "PATCH",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ status: state, version: d.version }),
          }),
        );
        await historyRows();
        notice("Review saved.");
      } catch (e) {
        notice(e.message, true);
      }
    };
    $("actions").append(btn);
  }
}
async function historyRows() {
  const list = await api("/api/spectra");
  $("empty").hidden = !!list.length;
  $("rows").replaceChildren();
  for (const row of list) {
    const tr = document.createElement("tr"),
      first = document.createElement("td"),
      link = document.createElement("button");
    link.textContent =
      row.filename + (row.hdu == null ? "" : " · HDU " + row.hdu);
    link.onclick = () =>
      api("/api/spectra/" + row.id)
        .then(show)
        .catch((e) => notice(e.message, true));
    first.append(link);
    tr.append(first);
    for (const s of [row.type, row.algorithm, row.status]) {
      const td = document.createElement("td");
      td.textContent = s;
      tr.append(td);
    }
    $("rows").append(tr);
  }
}
let inspection = 0,
  fitState = "idle",
  analyzing = false;
function updateButtons() {
  $("analyze").disabled =
    analyzing || !$("file").files[0] || fitState === "catalog" ||
    fitState === "loading" ||
    fitState === "invalid" ||
    (fitState === "ready" && !$("hdu").value);
  $("demo").disabled = analyzing || fitState === "loading";
  $("file").disabled = analyzing;
  $("method").disabled = analyzing;
  $("family").disabled = analyzing;
  $("hdu").disabled = analyzing || fitState === "loading";
  $("preview").disabled = $("analyze").disabled;
}
function clearView(title = "Spectrum preview") {
  current = null;
  $("analysis").hidden = true; $("diagnostic").hidden = true; $("csvCatalog").hidden = true;
  $("plotTitle").textContent = title;
  $("caption").textContent = "No spectrum plotted for this selection yet.";
  $("refLegend").hidden = true; $("flagLegend").hidden = true;
  plot([]);
}
// RFC-style CSV quoting, including escaped quotes and multiline values. Bound the preview to 25 data rows.
function csvSample(text, limit = 26, complete = true) {
  const rows = []; let row = [], field = "", quoted = false;
  for (let i=0; i<text.length && rows.length<limit; i++) {
    const c=text[i];
    if (c === '"') {
      if (quoted && text[i+1] === '"') { field+='"'; i++; }
      else quoted=!quoted;
    } else if (!quoted && c === ',') { row.push(field); field=""; }
    else if (!quoted && (c === '\n' || c === '\r')) {
      if (c === '\r' && text[i+1] === '\n') i++;
      row.push(field); if(row.some(v=>v.trim())) rows.push(row); row=[]; field="";
    } else field+=c;
  }
  if (complete && rows.length<limit && !quoted && (field || row.length)) {row.push(field);rows.push(row);}
  return rows;
}
function showCatalog(file, rows) {
  clearView(file.name);
  $("csvCatalog").hidden=false; $("csvTitle").textContent=file.name;
  $("csvSummary").textContent=`Showing ${Math.max(0,rows.length-1)} sample data rows (up to 25). This file is not in the single-spectrum CSV format.`;
  for (const [id, records, tag] of [["csvHead",rows.slice(0,1),"th"],["csvRows",rows.slice(1),"td"]]) {
    $(id).replaceChildren();
    for(const record of records){const tr=document.createElement("tr");for(const value of record){const cell=document.createElement(tag);cell.textContent=value;tr.append(cell);}$(id).append(tr);}
  }
  $("caption").textContent="Results catalog preview below. No wavelength/flux plot can be reconstructed from summary rows alone.";
  notice("Catalog preview ready. Upload an original FITS or wavelength/flux CSV to classify.");
}
async function inspectFile() {
  const version = ++inspection,
    file = $("file").files[0];
  fitState = "idle";
  $("hdu").replaceChildren();
  $("fitsPanel").hidden = true;
  notice(""); clearView(file ? file.name : "Spectrum preview");
  if (!file) {updateButtons(); return;}
  if (/\.csv$/i.test(file.name)) {
    fitState="loading"; updateButtons();
    try {
      const sample=await file.slice(0,1024*1024).text();
      if(version!==inspection)return;
      const rows=csvSample(sample.replace(/^\uFEFF/,""), 26, file.size <= 1024*1024);
      const header=(rows[0]||[]).map(s=>s.trim().toLowerCase());
      if (!(header.includes("wave_um") || header.includes("wave_angstrom")) || !header.includes("flux") || !header.includes("error")) {
        fitState="catalog"; showCatalog(file,rows); updateButtons(); return;
      }
      fitState="idle";updateButtons(); await analyze(false,true);
    } catch(e) {if(version===inspection){fitState="invalid";notice(e.message,true);updateButtons();}}
    return;
  }
  if (file.size>100*1024*1024){fitState="invalid";notice("Spectrum exceeds 100 MB.",true);updateButtons();return;}
  fitState = "loading";
  $("fitsPanel").hidden = false;
  $("hdu").disabled = true;
  $("fitsHint").textContent = "Reading spectral extensions…";
  updateButtons();
  try {
    const form = new FormData();
    form.append("file", file);
    const options = await api("/api/fits/hdus", { method: "POST", body: form });
    if (version !== inspection) return;
    if (options.length > 1) $("hdu").add(new Option("Choose a spectrum…", ""));
    for (const h of options) {
      const range =
        h.minUm != null && h.maxUm != null
          ? " · " + h.minUm.toFixed(3) + "–" + h.maxUm.toFixed(3) + " µm"
          : "";
      $("hdu").add(
        new Option(
          "HDU " +
            h.index +
            " · " +
            h.name +
            (h.version ? " v" + h.version : "") +
            range +
            " · " +
            h.rows +
            " rows",
          String(h.index),
        ),
      );
    }
    $("fitsHint").textContent =
      options.length === 1
        ? "One compatible spectrum selected."
        : "Choose the observation or spectral order to analyze.";
    $("hdu").disabled = false;
    fitState = "ready";
  } catch (e) {
    if (version !== inspection) return;
    fitState = "invalid";
    $("fitsHint").textContent = e.message;
  } finally {
    if (version === inspection) {updateButtons(); if(fitState === "ready" && $("hdu").value) await analyze(false,true); }
  }
}
$("file").addEventListener("change", inspectFile);
$("method").addEventListener("change", () => {if(!$("preview").disabled) analyze(false,true);});
$("hdu").addEventListener("change", () => {clearView();updateButtons();if($("hdu").value) analyze(false,true);});
async function analyze(demo, previewOnly = false) {
  if (analyzing || (!demo && $("analyze").disabled)) return;
  analyzing = true;
  clearView(demo ? "Synthetic T4 example" : $("file").files[0]?.name);
  notice("Reading spectrum…");
  updateButtons();
  let form;
  try {
    let file = $("file").files[0];
    if (demo) {
      const res = await fetch("/samples/demo-T4.csv");
      file = new File([await res.blob()], "demo-T4.csv");
      $("family").value = "DEMO";
    }
    if (!file)
      throw new Error("Select a spectrum or run the synthetic example.");
    form = new FormData();
    form.append("file", file);
    form.append("method", $("method").value);
    form.append("family", $("family").value);
    if (!demo && $("hdu").value !== "") form.append("hdu", $("hdu").value);
    if (previewOnly) {
      showPreview(await api("/api/spectra/preview", {method:"POST",body:form}));
      notice("Preview ready. No classification or catalog entry created.");
      return;
    }
    notice("Analyzing spectrum…");
    show(await api("/api/spectra", { method: "POST", body: form }));
    await historyRows();
    notice("Analysis saved.");
  } catch (e) {
    $("analysis").hidden = true; $("diagnostic").hidden = true;
    if (form && !previewOnly) {
      try {
        showPreview(await api("/api/spectra/preview", {method:"POST",body:form}), e.message);
        notice("Classification blocked — spectrum and quality diagnostics shown below.", true);
      } catch (previewError) { notice(e.message + " Preview also failed: " + previewError.message, true); }
    } else notice(e.message, true);
  } finally {
    analyzing = false;
    updateButtons();
  }
}
$("upload").onsubmit = (e) => {
  e.preventDefault();
  analyze(false);
};
$("demo").onclick = () => analyze(true);
$("preview").onclick = () => analyze(false, true);
updateButtons();
window.addEventListener("resize", () => {
  if (graph.length) plot(graph);
});
(async () => {
  try {
    for (const f of await api("/api/families"))
      if (f !== "DEMO") $("family").add(new Option(f, f));
    if ($("file").files[0]) return;
    clearView();
    await historyRows();
  } catch (e) {
    notice(e.message, true);
  }
})();
