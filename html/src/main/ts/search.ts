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
import type { Param, ViewModel } from "./data/model";

export interface SearchHit {
  kind: "sml" | "smf" | "sme" | "metadata";
  id: number | string;
  label: string;
  field: string;
}

interface Entry {
  text: string;
  hit: SearchHit;
  /** Matches only when the whole query equals the text (row ids). */
  exactOnly: boolean;
}

interface MzEntry {
  mz: number;
  id: number;
}

export interface SearchIndex {
  entries: Entry[];
  /** Sorted ascending by m/z. */
  smfMz: MzEntry[];
  smeMz: MzEntry[];
}

const KIND_ORDER = { sml: 0, smf: 1, sme: 2, metadata: 3 } as const;
const DEFAULT_PPM = 10;
const NUM = "(\\d+(?:\\.\\d+)?|\\.\\d+)";
const MZ_QUERY = new RegExp(`^mz:\\s*${NUM}(?:\\s*(?:±|\\+-)\\s*${NUM}\\s*(ppm)?)?$`, "i");

/** Parses "mz:760.585±10ppm" style queries; the tolerance is returned in Da. */
export function parseMzQuery(q: string): { mz: number; tolDa: number } | null {
  const m = MZ_QUERY.exec(q.trim());
  if (!m) return null;
  const mz = Number(m[1]);
  if (!Number.isFinite(mz) || mz <= 0) return null;
  if (m[2] === undefined) return { mz, tolDa: (mz * DEFAULT_PPM) / 1e6 };
  const tol = Number(m[2]);
  if (!Number.isFinite(tol) || tol <= 0) return null;
  return { mz, tolDa: m[3] !== undefined ? (mz * tol) / 1e6 : tol };
}

/** Row values are strings, numbers or lists of them depending on the table. */
function texts(v: unknown): string[] {
  if (v === null || v === undefined) return [];
  if (Array.isArray(v)) return v.flatMap(texts);
  if (typeof v === "string") return v === "null" || v === "" ? [] : [v];
  if (typeof v === "number") return Number.isNaN(v) ? [] : [String(v)];
  return [];
}

const SML_FIELDS = ["database_identifier", "chemical_name", "chemical_formula", "smiles", "inchi", "adduct_ions"];
const SME_FIELDS = ["database_identifier", "chemical_name", "chemical_formula", "smiles", "inchi", "adduct_ion"];

function paramName(p: Param | null | undefined): string[] {
  return p && typeof p === "object" ? texts(p.name) : [];
}

export function buildSearchIndex(m: ViewModel): SearchIndex {
  const entries: Entry[] = [];
  const add = (kind: SearchHit["kind"], id: number | string, field: string, value: string, exactOnly = false): void => {
    entries.push({ text: value.toLowerCase(), hit: { kind, id, label: value, field }, exactOnly });
  };

  for (const [id, r] of m.sml) {
    add("sml", id, "sml_id", String(id), true);
    for (const f of SML_FIELDS) for (const t of texts(r[f])) add("sml", id, f, t);
  }
  for (const [id, r] of m.smf) {
    add("smf", id, "smf_id", String(id), true);
    for (const t of texts(r["adduct_ion"])) add("smf", id, "adduct_ion", t);
  }
  for (const [id, r] of m.sme) {
    add("sme", id, "sme_id", String(id), true);
    for (const f of SME_FIELDS) for (const t of texts(r[f])) add("sme", id, f, t);
  }

  const meta = m.meta;
  const mtd = (element: string, item: { id?: number }, pos: number, field: string, values: string[]): void => {
    for (const v of values) add("metadata", `${element}/${item.id ?? pos + 1}`, field, v);
  };
  const each = <T extends { id?: number }>(element: string, list: T[] | undefined, fn: (item: T) => Array<[string, string[]]>): void => {
    (list ?? []).forEach((item, pos) => {
      for (const [field, values] of fn(item)) mtd(element, item, pos, field, values);
    });
  };
  each("sample", meta.sample, (s) => [["name", texts(s.name)]]);
  each("assay", meta.assay, (a) => [["name", texts(a.name)]]);
  each("ms_run", meta.ms_run, (r) => [["name", texts(r.name)], ["location", texts(r.location)]]);
  each("study_variable", meta.study_variable, (s) => [["name", texts(s.name)], ["description", texts(s["description"])]]);
  each("study_variable_group", meta.study_variable_group, (g) => [["name", paramName(g["parameter"] as Param | null | undefined)], ["description", texts(g["description"])]]);
  each("instrument", meta.instrument, (i) => [
    ["name", paramName(i.name)],
    ["source", paramName(i.source)],
    ["analyzer", (i.analyzer ?? []).flatMap(paramName)],
    ["detector", paramName(i.detector)],
  ]);
  each("software", meta.software, (s) => [["parameter", paramName(s.parameter)]]);
  each("database", meta.database, (d) => [["param", paramName(d.param)], ["prefix", texts(d.prefix)]]);
  each("contact", meta.contact, (c) => [["name", texts(c.name)]]);
  each("cv", meta.cv, (c) => [["label", texts(c.label)]]);

  const mzList = <T extends Record<string, unknown>>(rows: Map<number, T>, key: string): MzEntry[] => {
    const out: MzEntry[] = [];
    for (const [id, r] of rows) {
      const mz = r[key];
      if (typeof mz === "number" && Number.isFinite(mz)) out.push({ mz, id });
    }
    return out.sort((a, b) => a.mz - b.mz);
  };
  return { entries, smfMz: mzList(m.smf, "exp_mass_to_charge"), smeMz: mzList(m.sme, "exp_mass_to_charge") };
}

function lowerBound(a: MzEntry[], x: number): number {
  let lo = 0;
  let hi = a.length;
  while (lo < hi) {
    const mid = (lo + hi) >>> 1;
    if (a[mid].mz < x) lo = mid + 1;
    else hi = mid;
  }
  return lo;
}

function mzHits(kind: "smf" | "sme", sorted: MzEntry[], q: { mz: number; tolDa: number }): SearchHit[] {
  const found: MzEntry[] = [];
  for (let i = lowerBound(sorted, q.mz - q.tolDa); i < sorted.length && sorted[i].mz <= q.mz + q.tolDa; i++) found.push(sorted[i]);
  found.sort((a, b) => Math.abs(a.mz - q.mz) - Math.abs(b.mz - q.mz) || a.id - b.id);
  return found.map((e) => ({ kind, id: e.id, label: e.mz.toString(), field: "exp_mass_to_charge" }));
}

/** `limit` applies per kind (sml, smf, sme, metadata), not to the combined list. */
export function search(ix: SearchIndex, query: string, limit = 50): SearchHit[] {
  const q = query.trim();
  if (q === "") return [];
  if (/^mz:/i.test(q)) {
    const mz = parseMzQuery(q);
    return mz === null ? [] : [...mzHits("smf", ix.smfMz, mz).slice(0, limit), ...mzHits("sme", ix.smeMz, mz).slice(0, limit)];
  }
  const needle = q.toLowerCase();
  const seen = new Set<string>();
  const exact: SearchHit[] = [];
  const partial: SearchHit[] = [];
  for (const e of ix.entries) {
    const isExact = e.text === needle;
    if (!isExact && (e.exactOnly || !e.text.includes(needle))) continue;
    const key = `${e.hit.kind}:${e.hit.id}`;
    // An exact entry may follow a partial entry of the same row, so keep both lists keyed separately.
    const tag = (isExact ? "x" : "p") + key;
    if (seen.has(tag)) continue;
    seen.add(tag);
    (isExact ? exact : partial).push(e.hit);
  }
  const exactKeys = new Set(exact.map((h) => `${h.kind}:${h.id}`));
  const rank = (a: SearchHit, b: SearchHit): number => KIND_ORDER[a.kind] - KIND_ORDER[b.kind];
  exact.sort(rank);
  const rest = partial.filter((h) => !exactKeys.has(`${h.kind}:${h.id}`)).sort(rank);
  const perKind = { sml: 0, smf: 0, sme: 0, metadata: 0 };
  return [...exact, ...rest].filter((h) => ++perKind[h.kind] <= limit);
}
