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
 * Pure Plotly trace/shape builders: nothing here touches the DOM or calls Plotly.
 *
 * Text safety: Plotly interprets a subset of HTML-like tags (<br>, <b>, <a href>, ...) in every
 * text slot (trace names, category labels, hover text) and decodes &lt; &gt; &amp;. Every
 * string taken from the file is therefore entity-escaped with esc() before it goes into such a
 * slot, and hover text is passed as `hovertext` with `hoverinfo: "text"`, never as a
 * `hovertemplate`. Callers pass raw (unescaped) strings.
 */
import type { Assay, Num, Param, SmlRow, StudyVariable, StudyVariableGroup, ViewModel } from "../data/model";
import { colourFor, NO_SV_COLOUR } from "./palette";
import type { AvgStick, Stick } from "./pseudospectrum";

type Trace = Partial<Plotly.PlotData>;
/** offsetgroup is missing from @types/plotly.js. */
type BarTrace = Trace & { offsetgroup?: string };

const AVERAGE_COLOUR = "#0072B2";
const PRECURSOR_COLOUR = "#D55E00";
const BR = "<br>";

const isFiniteNum = (v: unknown): v is number => typeof v === "number" && Number.isFinite(v);

/** Escapes a file string for a Plotly text slot (Plotly decodes these entities again). */
export function esc(s: string): string {
  return s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
}

/** A value as written in the file: null, NaN, INF, -INF or the number. */
function fmt(v: unknown): string {
  if (v === null || v === undefined) return "null";
  if (typeof v !== "number") return esc(String(v));
  if (Number.isNaN(v)) return "NaN";
  if (v === Infinity) return "INF";
  if (v === -Infinity) return "-INF";
  return String(v);
}

/** A computed statistic, to 6 significant digits. */
function fmtStat(v: number): string {
  return Number.isFinite(v) ? String(Number(v.toPrecision(6))) : fmt(v);
}

const fmtMz = (mz: number) => mz.toFixed(4);

function at(values: unknown, k: number): Num {
  if (!Array.isArray(values)) return null;
  const v: unknown = values[k];
  return typeof v === "number" ? v : null;
}

function refId(ref: unknown): number | undefined {
  if (typeof ref === "number") return ref;
  if (typeof ref === "object" && ref !== null && typeof (ref as { id?: unknown }).id === "number") {
    return (ref as { id: number }).id;
  }
  return undefined;
}

/** Makes labels unique by appending the element reference to duplicates. */
function unique(labels: string[], refs: string[]): string[] {
  const count = new Map<string, number>();
  for (const l of labels) count.set(l, (count.get(l) ?? 0) + 1);
  return labels.map((l, i) => ((count.get(l) ?? 0) > 1 ? `${l} (${refs[i]})` : l));
}

function nonEmpty(v: unknown): v is string {
  return typeof v === "string" && v.trim() !== "";
}

/** Raw (unescaped) assay labels, index k = assay k: name, or assay[<id>]. */
function assayLabels(assays: Assay[]): string[] {
  return unique(
    assays.map((a) => (nonEmpty(a.name) ? a.name : `assay[${a.id}]`)),
    assays.map((a) => `assay[${a.id}]`),
  );
}

function svName(sv: StudyVariable): string {
  return nonEmpty(sv.name) ? sv.name : `study_variable[${sv.id}]`;
}

/**
 * Assay id to the index (in m.studyVariables) of the SV it belongs to. An assay in several
 * SVs goes to the SV with the lowest id (m.studyVariables is sorted by id).
 */
function svIndexByAssay(m: ViewModel): Map<number, number> {
  const out = new Map<number, number>();
  m.studyVariables.forEach((sv, i) => {
    for (const ref of Array.isArray(sv.assay_refs) ? sv.assay_refs : []) {
      const id = refId(ref);
      if (id !== undefined && !out.has(id)) out.set(id, i);
    }
  });
  return out;
}

/**
 * Points per stick body. Plotly hovers (and clicks) only on data points, not along a line
 * segment, within its hoverdistance (20 px by default) in the default "closest" mode. Spreading
 * 11 points from the base to the tip keeps the whole body of a stick up to about 400 px tall
 * within reach, so clicking anywhere on a stick opens its SMF.
 */
export const STICK_POINTS = 11;

/**
 * Stick bodies as one line trace: per stick STICK_POINTS points at x = mz from 0 to the tip,
 * then a null gap. Every body point carries the stick's hover text and customdata = smfId; the
 * gap points carry null / "".
 */
function stickLines(
  xs: number[],
  ys: number[],
  ids: number[],
  hover: string[],
  colour: string,
  name: string,
): Trace {
  const x: (number | null)[] = [];
  const y: (number | null)[] = [];
  const customdata: (number | null)[] = [];
  const hovertext: string[] = [];
  const last = STICK_POINTS - 1;
  xs.forEach((mz, i) => {
    for (let j = 0; j <= last; j++) {
      x.push(mz);
      y.push(j === last ? ys[i] : (ys[i] * j) / last);
      customdata.push(ids[i]);
      hovertext.push(hover[i]);
    }
    x.push(null);
    y.push(null);
    customdata.push(null);
    hovertext.push("");
  });
  return {
    type: "scatter",
    mode: "lines",
    name,
    legendgroup: name,
    showlegend: false,
    x,
    y,
    customdata,
    line: { color: colour, width: 1.5 },
    hovertext,
    hoverinfo: "text",
  };
}

/** Normalises to the largest value = 100 when asked to (and when there is a positive maximum). */
function scaler(values: number[], normalise: boolean): (v: number) => number {
  const max = values.reduce((a, b) => (b > a ? b : a), 0);
  return normalise && max > 0 ? (v) => (v / max) * 100 : (v) => v;
}

/** Sticks of one pseudo-spectrum: a line trace for the sticks and a marker trace at their tips. */
export function stickTraces(
  sticks: Stick[],
  opts: { normalise: boolean; colour: string; name: string },
): Plotly.Data[] {
  const scale = scaler(
    sticks.map((s) => s.abundance),
    opts.normalise,
  );
  const name = esc(opts.name);
  const xs = sticks.map((s) => s.mz);
  const ys = sticks.map((s) => scale(s.abundance));
  const ids = sticks.map((s) => s.smfId);
  const hovertext = sticks.map((s, i) => {
    const lines = [name, `SMF ${s.smfId}`, `m/z ${fmtMz(s.mz)}`];
    if (s.adduct !== undefined) lines.push(`adduct ${esc(s.adduct)}`);
    if (s.charge !== undefined) lines.push(`charge ${s.charge}`);
    if (s.rt !== undefined) lines.push(`RT ${fmt(s.rt)} s`);
    lines.push(`abundance ${fmt(s.abundance)}`);
    if (opts.normalise) lines.push(`relative ${ys[i].toFixed(1)} %`);
    return lines.join(BR);
  });
  return [
    stickLines(xs, ys, ids, hovertext, opts.colour, name),
    {
      type: "scatter",
      mode: "markers",
      name,
      legendgroup: name,
      x: xs,
      y: ys,
      customdata: ids,
      marker: { color: opts.colour, size: 6 },
      hovertext,
      hoverinfo: "text",
    },
  ];
}

/**
 * The average spectrum: mean ± SD, or median with the min–max range, as error bars. Entries
 * with n = 0 have no height and are left out (the caller lists them from the data).
 */
export function averageTraces(avg: AvgStick[], mode: "mean-sd" | "median-range", normalise: boolean): Plotly.Data[] {
  const pts = avg.filter((a) => a.n > 0);
  const centre = (a: AvgStick) => (mode === "mean-sd" ? a.mean : a.median);
  const centres = pts.map(centre);
  const max = centres.reduce((a, b) => (b > a ? b : a), 0);
  const f = normalise && max > 0 ? 100 / max : 1;
  // the largest centre is exactly 100; the spreads are scaled by the same factor
  const ys = centres.map((c) => (normalise && max > 0 ? (c / max) * 100 : c));
  const xs = pts.map((a) => a.mz);
  const ids = pts.map((a) => a.smfId);
  const name = mode === "mean-sd" ? "mean ± SD" : "median, min–max";
  const error_y: Plotly.ErrorBar =
    mode === "mean-sd"
      ? { type: "data", array: pts.map((a) => a.sd * f), visible: true, color: AVERAGE_COLOUR }
      : {
          type: "data",
          symmetric: false,
          array: pts.map((a) => (a.max - a.median) * f),
          arrayminus: pts.map((a) => (a.median - a.min) * f),
          visible: true,
          color: AVERAGE_COLOUR,
        };
  const hovertext = pts.map((a, i) => {
    const lines = [
      `SMF ${a.smfId}`,
      `m/z ${fmtMz(a.mz)}`,
      `mean ${fmtStat(a.mean)}`,
      `median ${fmtStat(a.median)}`,
      `n = ${a.n}`,
      `SD ${fmtStat(a.sd)}`,
      `CV ${Number.isFinite(a.cv) ? (a.cv * 100).toFixed(1) + " %" : fmt(a.cv)}`,
      `range ${fmtStat(a.min)} – ${fmtStat(a.max)}`,
    ];
    if (normalise) lines.push(`relative ${ys[i].toFixed(1)} %`);
    return lines.join(BR);
  });
  return [
    stickLines(xs, ys, ids, hovertext, AVERAGE_COLOUR, name),
    {
      type: "scatter",
      mode: "markers",
      name,
      legendgroup: name,
      x: xs,
      y: ys,
      customdata: ids,
      marker: { color: AVERAGE_COLOUR, size: 6 },
      error_y,
      hovertext,
      hoverinfo: "text",
    },
  ];
}

/**
 * One dashed vertical line per precursor, labelled "precursor m/z …" (compact: "prec. …", for
 * small panels). The label is horizontal at the top end of the line and extends to its left, so
 * it stays inside the plot area (callers keep the line off the right edge with x padding).
 */
export function precursorShapes(precursors: { mz: number }[], opts: { compact?: boolean } = {}): Partial<Plotly.Shape>[] {
  return precursors
    .filter((p) => isFiniteNum(p.mz))
    .map((p) => ({
      type: "line",
      xref: "x",
      yref: "paper",
      x0: p.mz,
      x1: p.mz,
      y0: 0,
      y1: 1,
      line: { color: PRECURSOR_COLOUR, width: 1, dash: "dash" },
      label: {
        text: opts.compact ? `prec. ${fmtMz(p.mz)}` : `precursor m/z ${fmtMz(p.mz)}`,
        textposition: "end",
        textangle: 0,
        xanchor: "right",
        yanchor: "top",
        font: { size: 10, color: PRECURSOR_COLOUR },
      },
    }));
}

/**
 * Bar chart of per-assay abundances (`values[k]` = assay k): one bar trace per study variable
 * (an assay in several SVs counts for the lowest SV id), plus "no study variable" when needed.
 * Traces share one offsetgroup, so each assay gets one full-width bar in the default group mode.
 */
export function assayAbundanceTraces(m: ViewModel, values: Num[]): Plotly.Data[] {
  const labels = assayLabels(m.assays);
  const owner = svIndexByAssay(m);
  const buckets: number[][] = m.studyVariables.map(() => []);
  const orphans: number[] = [];
  m.assays.forEach((a, k) => {
    const i = owner.get(a.id);
    if (i === undefined) orphans.push(k);
    else buckets[i].push(k);
  });
  const bar = (name: string, ks: number[], colour: string, svLabel: string): BarTrace => ({
    type: "bar",
    name,
    offsetgroup: "assays",
    x: ks.map((k) => esc(labels[k])),
    y: ks.map((k) => {
      const v = at(values, k);
      return isFiniteNum(v) ? v : null;
    }),
    marker: { color: colour },
    hovertext: ks.map((k) => [esc(labels[k]), svLabel, `abundance ${fmt(at(values, k))}`].join(BR)),
    hoverinfo: "text",
  });
  const traces: Plotly.Data[] = m.studyVariables.map((sv, i) =>
    bar(esc(svName(sv)), buckets[i], colourFor(i), esc(svName(sv))),
  );
  if (orphans.length > 0) traces.push(bar("no study variable", orphans, NO_SV_COLOUR, "no study variable"));
  return traces;
}

/**
 * Study-variable abundances of an SML row: one marker trace of `abundance_study_variable`
 * (hover: the reported variation, labelled with the SV's variation function or "CV (default)"),
 * plus one strip per SV of the assay values behind it. No error bars. Categories are ordered by
 * SV group id (SVs in no group last), then SV id.
 */
export function svAbundanceTraces(m: ViewModel, sml: SmlRow): Plotly.Data[] {
  const groups = (Array.isArray(m.meta.study_variable_group) ? m.meta.study_variable_group : [])
    .filter((g): g is StudyVariableGroup => typeof g === "object" && g !== null && typeof g.id === "number")
    .sort((a, b) => a.id - b.id);
  const groupOf = new Map<number, StudyVariableGroup>();
  for (const g of groups) {
    for (const ref of Array.isArray(g.study_variable_refs) ? g.study_variable_refs : []) {
      const id = refId(ref);
      if (id !== undefined && !groupOf.has(id)) groupOf.set(id, g);
    }
  }
  const entries = m.studyVariables
    .map((sv, index) => ({ sv, index, group: groupOf.get(sv.id) }))
    .sort((a, b) => (a.group?.id ?? Infinity) - (b.group?.id ?? Infinity) || a.sv.id - b.sv.id);
  const raw = entries.map(({ sv, group }) => {
    if (!group) return svName(sv);
    const p = group["parameter"] as Param | null | undefined;
    const gName = nonEmpty(p?.name) ? p.name : `study_variable_group[${group.id}]`;
    return `${gName} · ${svName(sv)}`;
  });
  const labels = unique(
    raw,
    entries.map(({ sv }) => `study_variable[${sv.id}]`),
  ).map(esc);

  const assayIndex = new Map<number, number>(m.assays.map((a, k) => [a.id, k]));
  const aLabels = assayLabels(m.assays);

  const svTrace: Trace = {
    type: "scatter",
    mode: "markers",
    name: "study variable abundance",
    x: labels,
    y: entries.map(({ index }) => {
      const v = at(sml.abundance_study_variable, index);
      return isFiniteNum(v) ? v : null;
    }),
    marker: {
      color: entries.map(({ index }) => colourFor(index)),
      size: 12,
      symbol: "diamond",
      line: { color: "#333333", width: 1 },
    },
    hovertext: entries.map(({ sv, index }, i) => {
      const vf = sv["variation_function"] as Param | null | undefined;
      const vfLabel = nonEmpty(vf?.name) ? esc(vf.name) : "CV (default)";
      return [
        labels[i],
        `abundance ${fmt(at(sml.abundance_study_variable, index))}`,
        `${vfLabel}: ${fmt(at(sml.abundance_variation_study_variable, index))}`,
      ].join(BR);
    }),
    hoverinfo: "text",
  };

  const strips: Trace[] = entries.map(({ sv, index }, i) => {
    const ks = (Array.isArray(sv.assay_refs) ? sv.assay_refs : [])
      .map((ref) => assayIndex.get(refId(ref) ?? NaN))
      .filter((k): k is number => k !== undefined && isFiniteNum(at(sml.abundance_assay, k)));
    return {
      type: "scatter",
      mode: "markers",
      name: `${labels[i]}: assays`,
      showlegend: false,
      x: ks.map(() => labels[i]),
      y: ks.map((k) => at(sml.abundance_assay, k) as number),
      marker: { color: colourFor(index), size: 6, opacity: 0.75 },
      hovertext: ks.map((k) => [esc(aLabels[k]), labels[i], `abundance ${fmt(at(sml.abundance_assay, k))}`].join(BR)),
      hoverinfo: "text",
    };
  });
  return [svTrace, ...strips];
}

/**
 * Overview QC plot: one box per assay of log10 of the finite, positive SML abundances. Assays
 * without such values keep an (empty) trace so the axis lists every assay.
 */
export function assayDistributionTraces(m: ViewModel): Plotly.Data[] {
  const labels = assayLabels(m.assays);
  const owner = svIndexByAssay(m);
  const rows = [...m.sml.values()];
  return m.assays.map((a, k) => {
    const y: number[] = [];
    for (const row of rows) {
      const v = at(row.abundance_assay, k);
      if (isFiniteNum(v) && v > 0) y.push(Math.log10(v));
    }
    const i = owner.get(a.id);
    const trace: Trace = {
      type: "box",
      name: esc(labels[k]),
      y,
      marker: { color: i === undefined ? NO_SV_COLOUR : colourFor(i) },
      boxpoints: "outliers",
    };
    return trace;
  });
}
