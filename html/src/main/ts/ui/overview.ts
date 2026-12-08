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
import type { Param, StudyVariable, ViewModel } from "../data/model";
import { assayDistributionTraces } from "../plots/traces";
import { cvParam } from "./cv";
import { el } from "./dom";
import { NOT_REPORTED, refLink, str } from "./metadata";
import { plot } from "./plot";
import { paramText } from "./tables";

type Obj = Record<string, unknown>;
const isObj = (v: unknown): v is Obj => typeof v === "object" && v !== null && !Array.isArray(v);
const refId = (r: unknown): number | null => (typeof r === "number" ? r : isObj(r) && typeof r.id === "number" ? r.id : null);

const DISTRIBUTION_LAYOUT: Partial<Plotly.Layout> = {
  showlegend: false,
  height: 380,
  margin: { t: 10, r: 10, b: 80, l: 60 },
  // assay names as categories: numeric or date-like names would otherwise give a linear or date axis
  xaxis: { type: "category", automargin: true },
  yaxis: { title: { text: "log10 SML abundance" } },
};

function definitions(rows: Array<[string, Node | string | null]>, cls: string): HTMLElement {
  const dl = el("dl", { class: cls });
  for (const [label, value] of rows) if (value !== null) dl.append(el("dt", {}, label), el("dd", {}, value));
  return dl;
}

const param = (v: unknown): Node | null => (isObj(v) ? cvParam(v as unknown as Param) : null);

interface Column {
  sv: StudyVariable;
  assays: Set<number>;
}
interface Header {
  label: Node | string;
  span: number;
}

/**
 * Columns in display order, and the group header row on files with study variable groups. An SV
 * in several groups gets one column under each of them.
 */
function columns(m: ViewModel): { cols: Column[]; groups: Header[] | null } {
  const col = (sv: StudyVariable): Column => ({ sv, assays: new Set(sv.assay_refs.map(refId).filter((id): id is number => id !== null)) });
  const groups = m.meta.study_variable_group.filter(isObj);
  if (groups.length === 0) return { cols: m.studyVariables.map(col), groups: null };
  const byId = new Map(m.studyVariables.map((sv) => [sv.id, sv]));
  const cols: Column[] = [];
  const headers: Header[] = [];
  const grouped = new Set<number>();
  for (const g of groups) {
    const members = (Array.isArray(g.study_variable_refs) ? g.study_variable_refs : [])
      .map((r) => byId.get(refId(r) ?? NaN))
      .filter((sv): sv is StudyVariable => sv !== undefined);
    if (members.length === 0) continue;
    const label = paramText(g.parameter as Param | null) ?? `study_variable_group[${g.id}]`;
    headers.push({ label: refLink("study_variable_group", g, label) ?? label, span: members.length });
    for (const sv of members) {
      grouped.add(sv.id);
      cols.push(col(sv));
    }
  }
  const rest = m.studyVariables.filter((sv) => !grouped.has(sv.id));
  if (rest.length) {
    headers.push({ label: "—", span: rest.length });
    cols.push(...rest.map(col));
  }
  return { cols, groups: headers };
}

/** Assays as rows, study variables as columns (under their groups on 2.1), ✓ for membership. */
function designMatrix(m: ViewModel): HTMLElement {
  if (m.assays.length === 0 && m.studyVariables.length === 0) return el("p", { class: "empty" }, NOT_REPORTED);
  const { cols, groups } = columns(m);
  const head = el("thead");
  if (groups) {
    head.append(el("tr", {}, el("th"), ...groups.map((g) => el("th", { class: "sv-group", scope: "colgroup", colspan: String(g.span) }, g.label))));
  }
  const svLabel = (sv: StudyVariable) => str(sv.name) ?? `study_variable[${sv.id}]`;
  head.append(el("tr", {}, el("th", { scope: "col" }, "Assay"), ...cols.map((c) => el("th", { class: "sv", scope: "col" }, refLink("study_variable", c.sv, svLabel(c.sv))))));
  const body = el("tbody");
  if (cols.some((c) => c.sv.factors.length > 0)) {
    body.append(el("tr", { class: "factors" }, el("th", { scope: "row" }, "factors"), ...cols.map((c) => el("td", {}, ...joinFactors(c.sv.factors)))));
  }
  for (const a of m.assays) {
    const label = str(a.name) ?? `assay[${a.id}]`;
    body.append(el("tr", {}, el("th", { scope: "row" }, refLink("assay", a, label)), ...cols.map((c) => el("td", { class: "member" }, c.assays.has(a.id) ? "✓" : ""))));
  }
  return el("div", { class: "table-scroll" }, el("table", { class: "data design-matrix" }, head, body));
}

function joinFactors(factors: Param[]): Array<Node | string> {
  return factors.filter(isObj).flatMap((f, i) => (i > 0 ? ["; ", cvParam(f)] : [cvParam(f)]));
}

function distribution(m: ViewModel): HTMLElement {
  const container = el("div", { class: "plot" });
  const traces = assayDistributionTraces(m);
  const hasValues = traces.some((t) => ((t as Partial<Plotly.PlotData>).y?.length ?? 0) > 0);
  if (!hasValues) container.append(el("p", { class: "hint" }, "No SML abundance values to plot."));
  else plot(container, traces, DISTRIBUTION_LAYOUT);
  return container;
}

/** The Overview view: study summary, counts, quantification, design matrix and abundance distribution. */
export function renderOverview(m: ViewModel): Node {
  const meta = m.meta as Obj;
  const title = str(meta.title) ?? m.info.source_file ?? "mzTab-M report";
  const summary = definitions(
    [
      ["mzTab-M version", str(meta["mzTab-version"]) ?? m.info.mztab_version],
      ["ID", str(meta["mzTab-ID"])],
      ["Profile", param(meta["mzTab-profile"])],
      ["Quantification method", param(meta.quantification_method)],
      ["SML quantification unit", param(meta["small_molecule-quantification_unit"])],
      ["SMF quantification unit", param(meta["small_molecule_feature-quantification_unit"])],
      ["SME quantification unit", param(meta["small_molecule_evidence-quantification_unit"])],
    ],
    "fields summary",
  );
  const counts = definitions(
    [
      ["SML", String(m.sml.size)],
      ["SMF", String(m.smf.size)],
      ["SME", String(m.sme.size)],
      ["Assays", String(m.assays.length)],
      ["Study variables", String(m.studyVariables.length)],
      ["MS runs", String(m.meta.ms_run.length)],
    ],
    "counts",
  );
  const description = str(meta.description);
  return el(
    "div",
    { class: "overview" },
    el("h2", {}, title),
    description ? el("p", { class: "description" }, description) : null,
    el("div", { class: "overview-facts" }, summary, counts),
    el("section", { class: "card" }, el("h3", {}, "Design"), designMatrix(m)),
    el("section", { class: "card" }, el("h3", {}, "Abundance distribution per assay"), distribution(m)),
  );
}
