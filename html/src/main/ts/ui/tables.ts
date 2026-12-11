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
import type { Num, OptColumn, Param, SmeRow, SmfRow, SmlRow, ViewModel } from "../data/model";
import { el, extLink, fmtNum } from "./dom";
import { cellText, type Column } from "./table";

type Row = Record<string, unknown>;
type Cell = string | number | null;

/** Number of colour steps of the abundance heat strip (classes heat-0 … heat-6 in style.css). */
export const HEAT_STEPS = 7;

const isObj = (v: unknown): v is Row => typeof v === "object" && v !== null && !Array.isArray(v);

/** A CV parameter as text: its name, else its value, else its accession. */
export function paramText(p: Param | null | undefined): string | null {
  if (!isObj(p)) return null;
  return p.name || p.value || p.cv_accession || null;
}

/** A JSON cell value as a sortable cell: lists of one stay scalar, longer lists are joined with " | ". */
export function cellValue(v: unknown): Cell {
  if (v === null || v === undefined) return null;
  if (typeof v === "number" || typeof v === "string") return v;
  if (typeof v === "boolean") return String(v);
  if (Array.isArray(v)) {
    if (v.length === 0) return null;
    if (v.length === 1) return cellValue(v[0]);
    // a null item keeps its position as "null" (#381)
    return v.map((x) => (x === null ? "null" : cellText(cellValue(x)))).join(" | ");
  }
  if (isObj(v)) {
    if ("cv_accession" in v || "cv_label" in v) return paramText(v as unknown as Param);
    if (typeof v.id === "number") return `#${v.id}`;
  }
  return null;
}

const idOf = (v: unknown): number | null => (typeof v === "number" ? v : isObj(v) && typeof v.id === "number" ? v.id : null);

function nums(v: unknown): Num[] {
  return Array.isArray(v) ? (v as Num[]) : [];
}

function finiteMean(values: Num[]): Num {
  const f = values.filter((v): v is number => typeof v === "number" && Number.isFinite(v));
  return f.length === 0 ? null : f.reduce((a, b) => a + b, 0) / f.length;
}

/**
 * One span per value, coloured on a sequential ramp by log10 of the finite values > 0 within the
 * row. Missing, NaN and values ≤ 0 are neutral grey. `element` names the metadata element whose
 * 1-based id is index + 1 (assay or study_variable).
 */
export function heatStrip(values: Num[], element: string): HTMLElement {
  const logs = values.map((v) => (typeof v === "number" && Number.isFinite(v) && v > 0 ? Math.log10(v) : null));
  const finite = logs.filter((l): l is number => l !== null);
  const min = Math.min(...finite);
  const max = Math.max(...finite);
  const spans = values.map((v, k) => {
    const l = logs[k];
    let cls = "heat-na";
    if (l !== null) {
      const step = max > min ? Math.round(((l - min) / (max - min)) * (HEAT_STEPS - 1)) : Math.floor(HEAT_STEPS / 2);
      cls = `heat-${step}`;
    }
    return el("span", { class: cls, title: `${element}[${k + 1}]: ${fmtNum(v)}` });
  });
  return el("span", { class: "heat-strip", role: "img", "aria-label": `${values.length} ${element} values` }, ...spans);
}

function field<T extends Row>(key: string, label: string, extra: Partial<Column<T>> = {}): Column<T> {
  return { key, label, value: (r) => cellValue(r[key]), ...extra };
}

function numField<T extends Row>(key: string, label: string, defaultVisible = true): Column<T> {
  return { key, label, value: (r) => cellValue(r[key]), numeric: true, defaultVisible };
}

function uriField<T extends Row>(key: string, label: string): Column<T> {
  return field<T>(key, label, {
    defaultVisible: false,
    render: (r) => {
      const v = r[key];
      const all = Array.isArray(v) ? v : [v];
      if (!all.some((u) => typeof u === "string")) return document.createTextNode("null");
      const out = el("span");
      // a null item keeps its position as "null" (#381)
      all.forEach((u, i) => {
        if (i > 0) out.appendChild(document.createTextNode(" | "));
        out.appendChild(typeof u === "string" ? extLink(u) : document.createTextNode("null"));
      });
      return out;
    },
  });
}

/** The heat strip column plus one hidden numeric column per value (the "expanded" view). */
function abundanceColumns<T extends Row>(key: string, label: string, element: string, n: number, stripVisible: boolean): Column<T>[] {
  const cols: Column<T>[] = [
    {
      key,
      label,
      value: (r) => finiteMean(nums(r[key])),
      render: (r) => heatStrip(nums(r[key]), element),
      defaultVisible: stripVisible,
    },
  ];
  for (let k = 0; k < n; k++) {
    cols.push({
      key: `${key}[${k + 1}]`,
      label: `${key}[${k + 1}]`,
      value: (r) => nums(r[key])[k] ?? null,
      numeric: true,
      defaultVisible: false,
    });
  }
  return cols;
}

/** One hidden column `opt:<identifier>` per opt identifier, in order of first appearance. */
export function optColumns<T extends Row>(rows: Iterable<T>): Column<T>[] {
  const ids: string[] = [];
  const seen = new Set<string>();
  for (const r of rows) {
    for (const o of Array.isArray(r.opt) ? (r.opt as OptColumn[]) : []) {
      if (isObj(o) && typeof o.identifier === "string" && !seen.has(o.identifier)) {
        seen.add(o.identifier);
        ids.push(o.identifier);
      }
    }
  }
  return ids.map((id) => ({
    key: `opt:${id}`,
    label: `opt_${id}`,
    defaultVisible: false,
    value: (r: T) => {
      const o = (Array.isArray(r.opt) ? (r.opt as OptColumn[]) : []).find((x) => isObj(x) && x.identifier === id);
      if (!o) return null;
      return o.value ?? paramText(o.param);
    },
  }));
}

export function smlColumns(m: ViewModel): Column<SmlRow>[] {
  return [
    numField<SmlRow>("sml_id", "ID"),
    field<SmlRow>("chemical_name", "Name"),
    field<SmlRow>("chemical_formula", "Formula"),
    field<SmlRow>("database_identifier", "Database ID"),
    field<SmlRow>("reliability", "Reliability"),
    numField<SmlRow>("best_id_confidence_value", "Best confidence"),
    field<SmlRow>("adduct_ions", "Adduct ions"),
    ...abundanceColumns<SmlRow>("abundance_assay", "Abundance (assays)", "assay", m.assays.length, true),
    field<SmlRow>("best_id_confidence_measure", "Best confidence measure", { defaultVisible: false }),
    field<SmlRow>("smf_id_refs", "SMF refs", { defaultVisible: false }),
    field<SmlRow>("smiles", "SMILES", { defaultVisible: false }),
    field<SmlRow>("inchi", "InChI", { defaultVisible: false }),
    uriField<SmlRow>("uri", "URI"),
    numField<SmlRow>("theoretical_neutral_mass", "Theo. neutral mass", false),
    ...abundanceColumns<SmlRow>("abundance_study_variable", "Abundance (study variables)", "study_variable", m.studyVariables.length, false),
    ...abundanceColumns<SmlRow>("abundance_variation_study_variable", "Variation (study variables)", "study_variable", m.studyVariables.length, false),
    ...optColumns(m.sml.values()),
  ];
}

export function smfColumns(m: ViewModel): Column<SmfRow>[] {
  return [
    numField<SmfRow>("smf_id", "ID"),
    numField<SmfRow>("exp_mass_to_charge", "Exp. m/z"),
    numField<SmfRow>("charge", "Charge"),
    field<SmfRow>("adduct_ion", "Adduct"),
    numField<SmfRow>("retention_time_in_seconds", "RT (s)"),
    ...abundanceColumns<SmfRow>("abundance_assay", "Abundance (assays)", "assay", m.assays.length, true),
    numField<SmfRow>("retention_time_in_seconds_start", "RT start (s)", false),
    numField<SmfRow>("retention_time_in_seconds_end", "RT end (s)", false),
    field<SmfRow>("isotopomer", "Isotopomer", { defaultVisible: false }),
    field<SmfRow>("sme_id_refs", "SME refs", { defaultVisible: false }),
    field<SmfRow>("sme_id_ref_ambiguity_code", "SME ambiguity code", { defaultVisible: false }),
    ...optColumns(m.smf.values()),
  ];
}

/** (exp − theo) / theo × 1e6, rounded to 2 decimals; null when either is missing. */
export function deltaPpm(r: Row): Num {
  const exp = r.exp_mass_to_charge;
  const theo = r.theoretical_mass_to_charge;
  if (typeof exp !== "number" || typeof theo !== "number" || theo === 0) return null;
  return Math.round(((exp - theo) / theo) * 1e6 * 100) / 100;
}

function msRuns(r: SmeRow): string | null {
  const ids = [...new Set(r.spectra_ref.map((s) => idOf(isObj(s) ? s.ms_run : null)).filter((x): x is number => x !== null))];
  return ids.length === 0 ? null : ids.map((id) => `ms_run[${id}]`).join(", ");
}

function confidenceColumns(m: ViewModel): Column<SmeRow>[] {
  const measures = Array.isArray(m.meta["id_confidence_measure"]) ? (m.meta["id_confidence_measure"] as Param[]) : [];
  let n = measures.length;
  for (const r of m.sme.values()) n = Math.max(n, nums(r["id_confidence_measure"]).length);
  return Array.from({ length: n }, (_, k) => ({
    key: `id_confidence_measure[${k + 1}]`,
    label: paramText(measures[k]) ?? `id_confidence_measure[${k + 1}]`,
    value: (r: SmeRow) => nums(r["id_confidence_measure"])[k] ?? null,
    numeric: true,
    defaultVisible: false,
  }));
}

export function smeColumns(m: ViewModel): Column<SmeRow>[] {
  return [
    numField<SmeRow>("sme_id", "ID"),
    field<SmeRow>("chemical_name", "Name"),
    numField<SmeRow>("exp_mass_to_charge", "Exp. m/z"),
    numField<SmeRow>("theoretical_mass_to_charge", "Theo. m/z"),
    { key: "delta_ppm", label: "Δppm", value: deltaPpm, render: (r) => document.createTextNode(fmtNum(deltaPpm(r), 2)), numeric: true },
    field<SmeRow>("adduct_ion", "Adduct"),
    numField<SmeRow>("rank", "Rank"),
    { key: "ms_run", label: "ms_run", value: msRuns },
    field<SmeRow>("evidence_input_id", "Evidence input ID", { defaultVisible: false }),
    field<SmeRow>("database_identifier", "Database ID", { defaultVisible: false }),
    field<SmeRow>("chemical_formula", "Formula", { defaultVisible: false }),
    field<SmeRow>("smiles", "SMILES", { defaultVisible: false }),
    field<SmeRow>("inchi", "InChI", { defaultVisible: false }),
    uriField<SmeRow>("uri", "URI"),
    field<SmeRow>("derivatized_form", "Derivatized form", { defaultVisible: false }),
    numField<SmeRow>("charge", "Charge", false),
    { key: "ms_level", label: "MS level", value: (r) => (isObj(r.ms_level) ? r.ms_level.value ?? paramText(r.ms_level) : null), defaultVisible: false },
    field<SmeRow>("identification_method", "Identification method", { defaultVisible: false }),
    { key: "spectra_ref", label: "Spectra ref", value: (r) => r.spectra_ref.map((s) => (isObj(s) ? String(s.reference ?? "") : "")).join(" | ") || null, defaultVisible: false },
    ...confidenceColumns(m),
    ...optColumns(m.sme.values()),
  ];
}
