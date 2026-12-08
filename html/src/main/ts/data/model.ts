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
import { decodeNum, decodeNumArray } from "./decode";
import type {
  Assay,
  MetadataJson,
  ReportData,
  ResolvedMetadata,
  SmeRow,
  SmfRow,
  SmlRow,
  StudyVariable,
  ViewModel,
} from "./types";

export { decodeNum } from "./decode";
export type { Num } from "./decode";
export type * from "./types";

interface RefField {
  field: string;
  type: string;
  many: boolean;
}

/**
 * Identity references, by the type of the object that owns the field. Derived from the
 * `$ref` properties of mzTab_m_openapi.yml (Metadata, MsRun, Assay, StudyVariable,
 * StudyVariableGroup, SpectraRef) that point at a class serialised with
 * @JsonIdentityInfo. Contact, Publication, Software, CV, Database, SampleProcessing and
 * Uri carry @JsonIdentityInfo too, but each occurs once (nothing points at them), so they
 * need no resolution. "Metadata" lists the collections, whose elements may also be bare
 * ids when the full object already occurred earlier (e.g. inside a study variable group).
 * smf_id_refs / sme_id_refs are plain row ids and deliberately absent.
 */
export const REF_FIELDS: Record<string, RefField[]> = {
  Metadata: [
    { field: "sample", type: "Sample", many: true },
    { field: "ms_run", type: "MsRun", many: true },
    { field: "instrument", type: "Instrument", many: true },
    { field: "assay", type: "Assay", many: true },
    { field: "study_variable", type: "StudyVariable", many: true },
    { field: "study_variable_group", type: "StudyVariableGroup", many: true },
  ],
  MsRun: [{ field: "instrument_ref", type: "Instrument", many: false }],
  Assay: [
    { field: "sample_ref", type: "Sample", many: false },
    { field: "ms_run_ref", type: "MsRun", many: true },
  ],
  StudyVariable: [{ field: "assay_refs", type: "Assay", many: true }],
  StudyVariableGroup: [{ field: "study_variable_refs", type: "StudyVariable", many: true }],
  SpectraRef: [{ field: "ms_run", type: "MsRun", many: false }],
};

type Registry = Map<string, Record<string, unknown>>;
type Obj = Record<string, unknown>;

const isObj = (v: unknown): v is Obj => typeof v === "object" && v !== null && !Array.isArray(v);
const keyOf = (type: string, id: unknown) => `${type}:${id}`;

/** Pass 1: collect every full object (anywhere in the tree) that has a numeric id. */
function collect(node: unknown, type: string, reg: Registry, seen: Set<object>): void {
  if (!isObj(node) || seen.has(node)) return;
  seen.add(node);
  if (typeof node.id === "number" && type !== "Metadata" && !reg.has(keyOf(type, node.id))) {
    reg.set(keyOf(type, node.id), node);
  }
  for (const rf of REF_FIELDS[type] ?? []) {
    const v = node[rf.field];
    for (const item of rf.many ? (Array.isArray(v) ? v : []) : [v]) collect(item, rf.type, reg, seen);
  }
}

/** Pass 2: replace bare ids by the registered objects (in place). */
function resolve(node: unknown, type: string, reg: Registry, seen: Set<object>): void {
  if (!isObj(node) || seen.has(node)) return;
  seen.add(node);
  for (const rf of REF_FIELDS[type] ?? []) {
    const v = node[rf.field];
    if (rf.many) {
      if (!Array.isArray(v)) continue;
      for (let i = 0; i < v.length; i++) {
        v[i] = lookup(v[i], rf, reg, type);
        resolve(v[i], rf.type, reg, seen);
      }
    } else if (v !== undefined && v !== null) {
      node[rf.field] = lookup(v, rf, reg, type);
      resolve(node[rf.field], rf.type, reg, seen);
    }
  }
}

function lookup(v: unknown, rf: RefField, reg: Registry, owner: string): unknown {
  if (typeof v === "number") {
    const hit = reg.get(keyOf(rf.type, v));
    if (hit) return hit;
    console.warn(`jmzTab-m report: unresolved ${rf.type} reference ${v} in ${owner}.${rf.field}`);
    return v;
  }
  if (isObj(v) && typeof v.id === "number") return reg.get(keyOf(rf.type, v.id)) ?? v;
  return v;
}

const emptyMeta = (): ResolvedMetadata => ({
  assay: [],
  study_variable: [],
  study_variable_group: [],
  ms_run: [],
  sample: [],
  instrument: [],
  contact: [],
  publication: [],
  software: [],
  cv: [],
  database: [],
  uri: [],
  external_study_uri: [],
  sample_processing: [],
  derivatization_agent: [],
});

const SCALAR_NUM = [
  "exp_mass_to_charge",
  "theoretical_mass_to_charge",
  "retention_time_in_seconds",
  "retention_time_in_seconds_start",
  "retention_time_in_seconds_end",
  "best_id_confidence_value",
];
const ARRAY_NUM = ["theoretical_neutral_mass", "id_confidence_measure"];

/** Decodes NaN/Infinity strings in every numeric column that can carry them. */
function decodeRow(row: Obj): void {
  for (const [k, v] of Object.entries(row)) {
    if (k.startsWith("abundance_") || ARRAY_NUM.includes(k)) row[k] = decodeNumArray(v);
    else if (SCALAR_NUM.includes(k) && typeof v === "string") row[k] = decodeNum(v);
  }
}

function arr<T>(v: unknown): T[] {
  return Array.isArray(v) ? (v as T[]) : [];
}

function byId<T extends { id: number }>(items: T[]): T[] {
  return items.filter((x) => typeof x === "object" && x !== null).sort((a, b) => a.id - b.id);
}

function checkLength(
  warnings: string[],
  column: string,
  values: unknown,
  expected: number,
  noun: string,
): void {
  if (!Array.isArray(values)) return;
  if (values.length !== expected) {
    warnings.push(`${column} has ${values.length} value(s), expected ${expected} (number of ${noun})`);
  }
}

function allMissing(values: unknown): boolean {
  return (
    Array.isArray(values) &&
    values.length > 0 &&
    values.every((v) => v === null || (typeof v === "number" && Number.isNaN(v)))
  );
}

export function buildModel(data: ReportData): ViewModel {
  const mz = data.mztab;
  const model: ViewModel = {
    info: data.report_info,
    messages: data.messages ?? [],
    hasModel: mz !== null && mz !== undefined,
    meta: emptyMeta(),
    sml: new Map(),
    smf: new Map(),
    sme: new Map(),
    smlForSmf: new Map(),
    smfForSme: new Map(),
    assays: [],
    studyVariables: [],
    abundanceWarnings: new Map(),
  };
  if (!mz) return model;

  const metadata = (mz.metadata ?? {}) as MetadataJson;
  const smes = arr<SmeRow>(mz.smallMoleculeEvidence);

  const reg: Registry = new Map();
  const seen1 = new Set<object>();
  collect(metadata, "Metadata", reg, seen1);
  for (const sme of smes) for (const sr of arr<Obj>(sme.spectra_ref)) collect(sr, "SpectraRef", reg, seen1);

  const seen2 = new Set<object>();
  resolve(metadata, "Metadata", reg, seen2);
  for (const sme of smes) for (const sr of arr<Obj>(sme.spectra_ref)) resolve(sr, "SpectraRef", reg, seen2);

  model.meta = { ...emptyMeta(), ...(metadata as unknown as ResolvedMetadata) };
  for (const k of ["assay", "study_variable", "study_variable_group", "ms_run", "sample", "instrument", "contact", "publication", "software", "cv", "database", "uri", "external_study_uri", "sample_processing", "derivatization_agent"]) {
    model.meta[k] = arr(model.meta[k]);
  }
  model.assays = byId(model.meta.assay as Assay[]);
  model.studyVariables = byId(model.meta.study_variable as StudyVariable[]);
  // Reference lists are @Nullable in the Java model: null or absent becomes [] (ruling R24).
  const normaliseSv = (sv: unknown) => {
    if (!isObj(sv)) return;
    sv.assay_refs = arr(sv.assay_refs);
    sv.factors = arr(sv.factors);
  };
  for (const a of model.meta.assay) if (isObj(a)) a.ms_run_ref = arr(a.ms_run_ref);
  for (const sv of model.meta.study_variable) normaliseSv(sv);
  for (const g of model.meta.study_variable_group) {
    if (!isObj(g)) continue;
    g.study_variable_refs = arr(g.study_variable_refs);
    for (const sv of g.study_variable_refs) normaliseSv(sv);
  }

  for (const row of arr<SmlRow>(mz.smallMoleculeSummary)) {
    decodeRow(row);
    row.smf_id_refs = arr(row.smf_id_refs);
    model.sml.set(row.sml_id, row);
    for (const f of row.smf_id_refs) push(model.smlForSmf, f, row.sml_id);
  }
  for (const row of arr<SmfRow>(mz.smallMoleculeFeature)) {
    decodeRow(row);
    row.sme_id_refs = arr(row.sme_id_refs);
    model.smf.set(row.smf_id, row);
    for (const e of row.sme_id_refs) push(model.smfForSme, e, row.smf_id);
  }
  for (const row of smes) {
    decodeRow(row);
    row.spectra_ref = arr(row.spectra_ref);
    model.sme.set(row.sme_id, row);
  }

  const nA = model.assays.length;
  const nS = model.studyVariables.length;
  for (const [id, row] of model.sml) {
    const w: string[] = [];
    checkLength(w, "abundance_assay", row.abundance_assay, nA, "assays");
    for (const col of ["abundance_study_variable", "abundance_variation_study_variable"]) {
      checkLength(w, col, row[col], nS, "study variables");
    }
    if (w.length === 0 && allMissing(row.abundance_assay) && allMissing(row.abundance_study_variable)) {
      w.push("all abundance values are missing");
    }
    if (w.length) model.abundanceWarnings.set(`sml:${id}`, w.join("; "));
  }
  for (const [id, row] of model.smf) {
    const w: string[] = [];
    checkLength(w, "abundance_assay", row.abundance_assay, nA, "assays");
    if (w.length === 0 && allMissing(row.abundance_assay)) w.push("all abundance values are missing");
    if (w.length) model.abundanceWarnings.set(`smf:${id}`, w.join("; "));
  }
  return model;
}

function push(m: Map<number, number[]>, key: number, value: number): void {
  const l = m.get(key);
  if (l) l.push(value);
  else m.set(key, [value]);
}
