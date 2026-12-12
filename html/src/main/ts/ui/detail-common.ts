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
 * Building blocks shared by the SML, SMF and SME detail panels. File content only ever becomes
 * text nodes or attributes (via el()). Every link to another row is a link() element inside the
 * panel, so the shell's detail-link handler extends the breadcrumb trail.
 */
import type { Num, OptColumn, Param, ViewModel } from "../data/model";
import { assayAbundanceLayout } from "../plots/assay-layout";
import { assayAbundanceTraces } from "../plots/traces";
import { formatHash, type Route } from "../router";
import { cvParam } from "./cv";
import { el, extLink, fmtNum, link } from "./dom";
import { plot } from "./plot";
import { paramText } from "./tables";

export type Value = Node | string | null;
export type Rows = Array<[string, Value]>;
type Obj = Record<string, unknown>;
type Section = "sml" | "smf" | "sme";

const PREFIX: Record<Section, string> = { sml: "SML", smf: "SMF", sme: "SME" };

export const isObj = (v: unknown): v is Obj => typeof v === "object" && v !== null && !Array.isArray(v);
const isParam = (v: Obj) => "cv_accession" in v || "cv_label" in v || "name" in v;

/** A cell value as shown in a panel: numbers as in the file, parameters as CV terms, lists joined. */
export function value(v: unknown): Value {
  if (v === null || v === undefined) return null;
  if (typeof v === "number") return fmtNum(v);
  if (typeof v === "string") return v === "" ? null : v;
  if (typeof v === "boolean") return String(v);
  if (Array.isArray(v)) {
    // a null item is a missing value at its position (#381): shown as "null", so positions stay aligned
    const parts = v.length > 1 ? v.map((x) => value(x) ?? "null") : v.map(value).filter((p): p is Node | string => p !== null);
    if (parts.length === 0) return null;
    if (parts.every((p) => typeof p === "string")) return parts.join(" | ");
    const span = el("span");
    parts.forEach((p, i) => span.append(...(i > 0 ? [" | ", p] : [p])));
    return span;
  }
  if (isObj(v) && isParam(v)) return cvParam(v as unknown as Param);
  return null;
}

/** URIs as links (http/https only; anything else stays text). */
export function uris(v: unknown): Value {
  const all = Array.isArray(v) ? v : [v];
  const list = all.filter((u): u is string => typeof u === "string" && u !== "");
  if (list.length === 0) return null;
  const span = el("span");
  // a null item keeps its position as "null" (#381)
  const items = all.length > 1 ? all.map((u) => (typeof u === "string" && u !== "" ? u : null)) : list;
  items.forEach((u, i) => span.append(...(i > 0 ? [" | "] : []), u === null ? "null" : extLink(u)));
  return span;
}

/** A definition list of the rows that have a value; null when none has. */
export function fields(rows: Rows, cls = "fields"): HTMLElement | null {
  const dl = el("dl", { class: cls });
  for (const [label, v] of rows) if (v !== null) dl.append(el("dt", {}, label), el("dd", {}, v));
  return dl.childElementCount ? dl : null;
}

/** One row per opt column: label opt_<identifier>, its value or else its parameter. */
export function optRows(row: Obj): Rows {
  return (Array.isArray(row.opt) ? (row.opt as OptColumn[]) : [])
    .filter((o) => isObj(o) && typeof o.identifier === "string")
    .map((o): [string, Value] => [`opt_${o.identifier}`, value(o.value) ?? paramText(o.param)]);
}

/** The panel heading: "SML 12" and, when there is one, the row's name. */
export function heading(view: Section, id: number, name: Value): HTMLElement {
  return el("h2", { class: "detail-title" }, `${PREFIX[view]} ${id}`, name === null ? null : el("span", { class: "detail-name" }, " ", name));
}

/** A titled part of a detail panel. */
export function part(title: string, cls: string, ...children: Array<Node | null>): HTMLElement {
  return el("section", { class: `detail-section ${cls}` }, el("h3", {}, title), ...children);
}

export function hint(text: string): HTMLElement {
  return el("p", { class: "hint" }, text);
}

/** The abundance warning of a row (key "sml:<id>" / "smf:<id>"), or null. */
export function warningBanner(m: ViewModel, key: string): HTMLElement | null {
  const w = m.abundanceWarnings.get(key);
  return w === undefined ? null : el("div", { class: "banner banner-warn abundance-warning", role: "status" }, `Abundance values: ${w}`);
}

/**
 * Links to rows, one list item each; ids without a row in the file are marked. `extra` adds
 * text after a link (e.g. the m/z of a feature).
 */
export function rowLinks(m: ViewModel, view: Section, ids: number[], cls: string, extra?: (id: number) => string | null): HTMLElement {
  const rows: Map<number, unknown> = view === "sml" ? m.sml : view === "smf" ? m.smf : m.sme;
  const items = [...new Set(ids)].map((id) => {
    const more = rows.has(id) ? (extra?.(id) ?? null) : " (not in file)";
    return el("li", {}, link({ view, id }, `${PREFIX[view]} ${id}`), more);
  });
  return el("ul", { class: `row-links ${cls}` }, ...items);
}

/** The assay abundance bar chart of an SML or SMF row, coloured by study variable. */
export function assayAbundancePart(m: ViewModel, values: Num[]): HTMLElement {
  const title = "Abundance per assay";
  if (m.assays.length === 0) return part(title, "abundance-assays", hint("No assays in the metadata."));
  const gd = el("div", { class: "plot assay-abundance" });
  const traces = assayAbundanceTraces(m, values);
  // the x values in axis order: a category axis lists them as the traces first name them
  const categories = [...new Set(traces.flatMap((t) => ((t as Partial<Plotly.PlotData>).x ?? []) as string[]))];
  plot(gd, traces, assayAbundanceLayout(categories, m.studyVariables.length > 1));
  return part(title, "abundance-assays", gd);
}

/**
 * Opens a row the way a link in the detail panel does: a link inside `from` is clicked, so the
 * shell's detail-link handler adds the row to the breadcrumb trail. Without a shell the link's
 * default action sets the hash.
 */
export function openRow(from: HTMLElement, route: Route): void {
  if (!from.isConnected) {
    location.hash = formatHash(route);
    return;
  }
  const a = link(route, "");
  a.hidden = true;
  from.appendChild(a);
  try {
    a.click();
  } finally {
    a.remove();
  }
}
