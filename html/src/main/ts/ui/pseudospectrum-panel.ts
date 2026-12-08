/*
 * Copyright 2026 LIFS Tools Consortium.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/*
 * The pseudo-spectrum parts of the detail panels (spec §5.5): on the SML panel an average
 * spectrum above one spectrum per assay, with level-pair, scale and statistic controls; on the
 * SMF panel the parent SML's average spectrum with the feature highlighted. Assay names are set
 * as text in the DOM; Plotly only gets the raw strings, which the trace builders escape.
 */
import type { Assay, ViewModel } from "../data/model";
import { smfMsLevel } from "../data/mslevel";
import { colourFor, NO_SV_COLOUR } from "../plots/palette";
import { pseudoSpectra, type LevelPair, type PseudoSpectra } from "../plots/pseudospectrum";
import { averageTraces, precursorShapes, stickTraces } from "../plots/traces";
import { el, link } from "./dom";
import { hint, openRow, part } from "./detail-common";
import { plot } from "./plot";

type Scale = "absolute" | "normalised";
type Stat = "mean-sd" | "median-range";
type Trace = Partial<Plotly.PlotData>;

export const EMPTY_ASSAY = "no abundance in this assay";

/** The layout of an assay spectrum without sticks: a centred note and no ghost y range. */
function emptyLayout(base: Partial<Plotly.Layout>): Partial<Plotly.Layout> {
  return {
    ...base,
    yaxis: { ...base.yaxis, showticklabels: false, showgrid: false },
    annotations: [{ text: EMPTY_ASSAY, xref: "paper", yref: "paper", x: 0.5, y: 0.5, showarrow: false }],
  };
}

/** Up to this many assays get one small plot each; more get one plot and an assay selector. */
export const MAX_SMALL_MULTIPLES = 12;
const HIGHLIGHT_COLOUR = "#E69F00";
export const NO_FEATURES = "No linked features";

const levelName = (l: number | "unknown") => (l === "unknown" ? "unknown" : `MS${l}`);
const pairLabel = (p: LevelPair) => `${levelName(p.precursorLevel)} → ${levelName(p.fragmentLevel)}`;
const nonEmpty = (v: unknown): v is string => typeof v === "string" && v.trim() !== "";
const assayLabel = (a: Assay) => (nonEmpty(a.name) ? a.name : `assay[${a.id}]`);

/** Colour of an assay's spectrum: its study variable's (the lowest SV id that lists it). */
function assayColours(m: ViewModel): Map<number, string> {
  const out = new Map<number, string>();
  m.studyVariables.forEach((sv, i) => {
    for (const ref of sv.assay_refs) {
      const id = typeof ref === "number" ? ref : (ref as { id?: unknown } | null)?.id;
      if (typeof id === "number" && !out.has(id)) out.set(id, colourFor(i));
    }
  });
  return out;
}

/** One m/z range for every spectrum of a row, so the panels line up. */
function mzRange(ps: PseudoSpectra): [number, number] | undefined {
  const mzs = [...ps.average.map((a) => a.mz), ...ps.precursors.map((p) => p.mz)].filter(Number.isFinite);
  if (mzs.length === 0) return undefined;
  const lo = Math.min(...mzs);
  const hi = Math.max(...mzs);
  const pad = hi > lo ? (hi - lo) * 0.08 : Math.max(1, Math.abs(lo) * 0.01);
  return [lo - pad, hi + pad];
}

function layout(ps: PseudoSpectra, scale: Scale, height: number, small: boolean): Partial<Plotly.Layout> {
  const range = mzRange(ps);
  return {
    height,
    showlegend: false,
    margin: small ? { t: 18, r: 8, b: 32, l: 48 } : { t: 24, r: 10, b: 40, l: 60 },
    xaxis: { title: { text: "m/z" }, ...(range ? { range } : {}) },
    yaxis: { title: { text: scale === "normalised" ? "relative abundance (%)" : "abundance" }, rangemode: "tozero" },
    shapes: precursorShapes(ps.precursors, { compact: small }),
  };
}

function select(cls: string, label: string, options: Array<[string, string]>, selected?: string): HTMLSelectElement {
  const s = el("select", { class: cls, "aria-label": label }, ...options.map(([v, text]) => el("option", { value: v }, text)));
  if (selected !== undefined) s.value = selected;
  return s;
}

/** Excluded features and average entries without any abundance, with the reason (spec §5.5). */
function notDrawn(m: ViewModel, ps: PseudoSpectra): HTMLElement | null {
  const items: HTMLElement[] = [];
  const item = (id: number, linked: boolean, reason: string) =>
    el("li", {}, linked ? link({ view: "smf", id }, `SMF ${id}`) : `SMF ${id}`, `: ${reason}`);
  for (const x of ps.excluded) {
    if (x.reason === "missing-row") items.push(item(x.smfId, false, "row not in file"));
    else if (x.reason === "no-mz") items.push(item(x.smfId, true, "no m/z"));
    else items.push(item(x.smfId, true, `other MS level (${levelName(smfMsLevel(m, x.smfId))})`));
  }
  for (const a of ps.average) if (a.n === 0) items.push(item(a.smfId, true, "no abundance in any assay"));
  return items.length ? el("div", { class: "ps-notes" }, el("p", {}, "Not drawn:"), el("ul", { class: "ps-excluded" }, ...items)) : null;
}

/** The SML panel's pseudo-spectra: average on top, one spectrum per assay below. */
export function pseudoSpectraSection(m: ViewModel, smlId: number): HTMLElement {
  const sml = m.sml.get(smlId);
  const root = part("Pseudo-spectra", "pseudo-spectra");
  if (!sml || sml.smf_id_refs.length === 0) {
    root.append(hint(NO_FEATURES));
    return root;
  }
  const open = (id: number) => openRow(root, { view: "smf", id });
  const colours = assayColours(m);
  let ps = pseudoSpectra(m, smlId);
  let scale: Scale = "absolute";
  let stat: Stat = "mean-sd";
  const notes = el("div", { class: "ps-notes-host" });
  const drawNotes = () => {
    const n = notDrawn(m, ps);
    notes.replaceChildren(...(n ? [n] : []));
  };

  // ---- controls -------------------------------------------------------------------------
  const controls = el("div", { class: "ps-controls" });
  if (ps.pairs.length > 1) {
    const levels = select("level-pair", "MS level pair", ps.pairs.map((p, i) => [String(i), pairLabel(p)]), "0");
    levels.addEventListener("change", () => {
      ps = pseudoSpectra(m, smlId, ps.pairs[Number(levels.value)]);
      drawAverage();
      drawAssays();
      drawNotes();
    });
    controls.append(el("label", {}, "Levels ", levels));
  } else if (ps.selected !== null) {
    controls.append(el("p", { class: "level-caption" }, `precursor: ${levelName(ps.selected.precursorLevel)}, fragments: ${levelName(ps.selected.fragmentLevel)}`));
  }
  const scaleSel = select("ps-scale", "Heights", [["absolute", "absolute"], ["normalised", "normalised (base peak = 100)"]], scale);
  scaleSel.addEventListener("change", () => {
    scale = scaleSel.value === "normalised" ? "normalised" : "absolute";
    drawAverage();
    drawAssays();
  });
  const statSel = select("ps-stat", "Average", [["mean-sd", "mean ± SD"], ["median-range", "median, min–max"]], stat);
  statSel.addEventListener("change", () => {
    stat = statSel.value === "median-range" ? "median-range" : "mean-sd";
    drawAverage();
  });
  controls.append(el("label", {}, "Heights ", scaleSel), el("label", {}, "Average ", statSel));

  // ---- average --------------------------------------------------------------------------
  const average = el("div", { class: "plot ps-average" });
  function drawAverage(): void {
    plot(average, averageTraces(ps.average, stat, scale === "normalised"), layout(ps, scale, 280, false), open);
  }

  // ---- per assay ------------------------------------------------------------------------
  const assays = el("div", { class: "ps-assays" });
  const panel = (k: number) => {
    const caption = el("figcaption", {}, assayLabel(m.assays[k]));
    const gd = el("div", { class: "plot ps-assay" });
    return { fig: el("figure", { class: "ps-panel" }, caption, gd), caption, gd };
  };
  const drawAssay = (gd: HTMLElement, k: number) => {
    const a = m.assays[k];
    const traces = stickTraces(ps.perAssay[k].sticks, { normalise: scale === "normalised", colour: colours.get(a.id) ?? NO_SV_COLOUR, name: assayLabel(a) });
    const base = layout(ps, scale, 200, true);
    plot(gd, traces, ps.perAssay[k].sticks.length === 0 ? emptyLayout(base) : base, open);
  };
  let drawAssays: () => void;
  if (m.assays.length === 0) {
    assays.append(hint("No assays in the metadata."));
    drawAssays = () => {};
  } else if (m.assays.length <= MAX_SMALL_MULTIPLES) {
    const panels = m.assays.map((_, k) => panel(k));
    assays.classList.add("ps-grid");
    assays.append(...panels.map((p) => p.fig));
    drawAssays = () => panels.forEach((p, k) => drawAssay(p.gd, k));
  } else {
    // open on the first assay that has a stick (pseudoSpectra keeps only finite abundances)
    let k = Math.max(0, ps.perAssay.findIndex((a) => a.sticks.length > 0));
    const p = panel(k);
    const chooser = select("ps-assay-select", "Assay", m.assays.map((a, i) => [String(i), assayLabel(a)]), String(k));
    const prev = el("button", { type: "button", class: "ps-prev", "aria-label": "Previous assay" }, "‹ prev");
    const next = el("button", { type: "button", class: "ps-next", "aria-label": "Next assay" }, "next ›");
    const pick = (i: number) => {
      k = Math.min(Math.max(i, 0), m.assays.length - 1);
      chooser.value = String(k);
      prev.disabled = k === 0;
      next.disabled = k === m.assays.length - 1;
      p.caption.textContent = assayLabel(m.assays[k]);
      drawAssay(p.gd, k);
    };
    chooser.addEventListener("change", () => pick(Number(chooser.value)));
    prev.addEventListener("click", () => pick(k - 1));
    next.addEventListener("click", () => pick(k + 1));
    assays.classList.add("ps-single");
    assays.append(el("div", { class: "ps-pager" }, prev, chooser, next, el("span", { class: "hint" }, `${m.assays.length} assays`)), p.fig);
    drawAssays = () => pick(k);
  }

  root.append(controls, el("h4", {}, "Average over assays"), average, el("h4", {}, "Per assay"), assays, notes);
  drawAverage();
  drawAssays();
  drawNotes();
  return root;
}

/** Recolours the average traces of the highlighted feature. */
function highlight(traces: Plotly.Data[]): Plotly.Data[] {
  return traces.map((t) => {
    const tr = t as Trace;
    const out: Trace = { ...tr, name: "this feature", legendgroup: "this feature" };
    if (tr.line) out.line = { ...tr.line, color: HIGHLIGHT_COLOUR, width: 3 };
    if (tr.marker) out.marker = { ...tr.marker, color: HIGHLIGHT_COLOUR, size: 9 };
    if (tr.error_y) out.error_y = { ...tr.error_y, color: HIGHLIGHT_COLOUR } as Plotly.ErrorBar;
    return out as Plotly.Data;
  });
}

/**
 * The SMF panel's context: the average spectrum (mean ± SD) of a parent SML, with this feature's
 * stick highlighted, and a selector when several SMLs link the feature. Null without a parent.
 * The level pair is the one in which the feature is a fragment, when there is one.
 */
export function smfContextSection(m: ViewModel, smfId: number): HTMLElement | null {
  const parents = [...new Set(m.smlForSmf.get(smfId) ?? [])].filter((id) => m.sml.has(id));
  if (parents.length === 0) return null;
  const root = part("Pseudo-spectrum context", "pseudo-spectra ps-context-section");
  const open = (id: number) => openRow(root, { view: "smf", id });
  const note = el("p", { class: "ps-context-note hint" });
  const gd = el("div", { class: "plot ps-context" });
  const level = smfMsLevel(m, smfId);

  const draw = (smlId: number) => {
    const first = pseudoSpectra(m, smlId);
    const pair = first.pairs.find((p) => p.fragmentLevel === level);
    const ps = pair ? pseudoSpectra(m, smlId, pair) : first;
    const mine = ps.average.filter((a) => a.smfId === smfId && a.n > 0);
    const others = ps.average.filter((a) => a.smfId !== smfId);
    const shapes = precursorShapes(ps.precursors).map((s) =>
      ps.precursors.some((p) => p.smfId === smfId && p.mz === s.x0) ? { ...s, line: { ...s.line, color: HIGHLIGHT_COLOUR, width: 3 } } : s,
    );
    const excluded = ps.excluded.find((x) => x.smfId === smfId);
    let text = `Average spectrum (mean ± SD over assays) of SML ${smlId}; this feature is highlighted.`;
    if (ps.precursors.some((p) => p.smfId === smfId)) text = `This feature is the precursor (${levelName(ps.selected!.precursorLevel)}) in the spectrum of SML ${smlId}.`;
    else if (excluded) text = `This feature is not drawn in the spectrum of SML ${smlId} (${excluded.reason === "no-mz" ? "no m/z" : `other MS level (${levelName(level)})`}).`;
    else if (mine.length === 0) text = `This feature has no abundance in any assay; spectrum of SML ${smlId}.`;
    note.textContent = text;
    const base = layout(ps, "absolute", 280, false);
    plot(gd, [...averageTraces(others, "mean-sd", false), ...(mine.length ? highlight(averageTraces(mine, "mean-sd", false)) : [])], { ...base, shapes }, open);
  };

  if (parents.length > 1) {
    const chooser = select("parent-sml", "Summary row", parents.map((id) => [String(id), `SML ${id}`]), String(parents[0]));
    chooser.addEventListener("change", () => draw(Number(chooser.value)));
    root.append(el("label", { class: "ps-controls" }, "Spectrum of ", chooser));
  }
  root.append(note, gd);
  draw(parents[0]);
  return root;
}
