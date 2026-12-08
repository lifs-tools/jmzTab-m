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
import type { MsLevel, SmfRow, ViewModel } from "../data/model";
import { smfMsLevel } from "../data/mslevel";

/** One SMF row in one assay's pseudo-spectrum. */
export interface Stick {
  smfId: number;
  mz: number;
  abundance: number;
  adduct?: string;
  charge?: number;
  rt?: number;
}

/** One SMF row in the average spectrum; statistics over the finite assay abundances (n of them). */
export interface AvgStick {
  smfId: number;
  mz: number;
  mean: number;
  sd: number;
  median: number;
  min: number;
  max: number;
  n: number;
  cv: number;
}

export interface LevelPair {
  precursorLevel: number;
  fragmentLevel: number;
}

export interface PseudoSpectra {
  /** Distinct levels of the linked SMFs that have an m/z, ascending numbers then "unknown". */
  levels: MsLevel[];
  /** [] in case a; otherwise pairs of adjacent levels present. */
  pairs: LevelPair[];
  selected: LevelPair | null;
  /** SMFs at selected.precursorLevel; [] in case a. */
  precursors: { smfId: number; mz: number }[];
  /** Always one entry per assay in m.assays (index k = abundance index); sticks may be empty. */
  perAssay: { assayIndex: number; assayId: number; sticks: Stick[] }[];
  /** One entry per stick SMF, including those with n = 0. */
  average: AvgStick[];
  /**
   * Linked SMFs that are not drawn as sticks or precursors, in link order: "missing-row" when
   * smf_id_refs names an SMF id that has no row, "no-mz" when the row has no finite m/z,
   * "other-level" when its MS level is outside the selected pair.
   */
  excluded: { smfId: number; reason: "no-mz" | "other-level" | "missing-row" }[];
}

const isFiniteNum = (v: unknown): v is number => typeof v === "number" && Number.isFinite(v);

/** Abundance k of a row; tolerates a missing column. */
function abundance(values: unknown, k: number): unknown {
  return Array.isArray(values) ? values[k] : undefined;
}

function samePair(a: LevelPair, b: LevelPair): boolean {
  return a.precursorLevel === b.precursorLevel && a.fragmentLevel === b.fragmentLevel;
}

function toStick(row: SmfRow, mz: number, abundance: number): Stick {
  const s: Stick = { smfId: row.smf_id, mz, abundance };
  const adduct = row.adduct_ion;
  if (typeof adduct === "string" && adduct !== "") s.adduct = adduct;
  if (isFiniteNum(row.charge)) s.charge = row.charge;
  if (isFiniteNum(row.retention_time_in_seconds)) s.rt = row.retention_time_in_seconds;
  return s;
}

function stats(smfId: number, mz: number, values: number[]): AvgStick {
  const n = values.length;
  if (n === 0) return { smfId, mz, mean: NaN, sd: NaN, median: NaN, min: NaN, max: NaN, n, cv: NaN };
  const mean = values.reduce((a, b) => a + b, 0) / n;
  const sd = n > 1 ? Math.sqrt(values.reduce((a, v) => a + (v - mean) * (v - mean), 0) / (n - 1)) : 0;
  const sorted = [...values].sort((a, b) => a - b);
  const mid = Math.floor(n / 2);
  const median = n % 2 === 1 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
  return { smfId, mz, mean, sd, median, min: sorted[0], max: sorted[n - 1], n, cv: mean === 0 ? NaN : sd / mean };
}

/**
 * Pseudo-spectra of an SML row from the SMF rows it links to (spec §5.5). Case a (fewer than
 * two numeric MS levels, or an unknown level among the SMFs with an m/z): every SMF with an
 * m/z is a stick. Case b: the selected pair of adjacent levels gives the precursor markers
 * (lower level) and the sticks (higher level); SMFs of other levels are excluded.
 * `pair` picks the pair; one not in `pairs` falls back to the lowest pair.
 */
export function pseudoSpectra(m: ViewModel, smlId: number, pair?: LevelPair): PseudoSpectra {
  const result: PseudoSpectra = {
    levels: [],
    pairs: [],
    selected: null,
    precursors: [],
    perAssay: m.assays.map((assay, k) => ({ assayIndex: k, assayId: assay.id, sticks: [] })),
    average: [],
    excluded: [],
  };
  const sml = m.sml.get(smlId);
  if (!sml) return result;

  // Link order, each id once. Dangling ids (no SMF row) are reported, not dropped (R18).
  const refs = [...new Set(Array.isArray(sml.smf_id_refs) ? sml.smf_id_refs : [])];
  const linked = refs.map((id) => m.smf.get(id)).filter((row): row is SmfRow => row !== undefined);

  const level = new Map<number, MsLevel>();
  for (const row of linked) {
    if (isFiniteNum(row.exp_mass_to_charge)) level.set(row.smf_id, smfMsLevel(m, row.smf_id));
  }
  const numeric = [...new Set([...level.values()].filter((l): l is number => typeof l === "number"))].sort(
    (a, b) => a - b,
  );
  const hasUnknown = [...level.values()].includes("unknown");
  result.levels = hasUnknown ? [...numeric, "unknown"] : numeric;

  const caseA = numeric.length < 2 || hasUnknown;
  if (!caseA) {
    for (let i = 1; i < numeric.length; i++) {
      result.pairs.push({ precursorLevel: numeric[i - 1], fragmentLevel: numeric[i] });
    }
    const chosen = pair ? result.pairs.find((p) => samePair(p, pair)) : undefined;
    result.selected = { ...(chosen ?? result.pairs[0]) };
  }

  const stickRows: SmfRow[] = [];
  for (const id of refs) {
    const row = m.smf.get(id);
    const lv = level.get(id);
    if (!row) {
      result.excluded.push({ smfId: id, reason: "missing-row" });
    } else if (lv === undefined) {
      result.excluded.push({ smfId: row.smf_id, reason: "no-mz" });
    } else if (result.selected === null || lv === result.selected.fragmentLevel) {
      stickRows.push(row);
    } else if (lv === result.selected.precursorLevel) {
      result.precursors.push({ smfId: row.smf_id, mz: row.exp_mass_to_charge as number });
    } else {
      result.excluded.push({ smfId: row.smf_id, reason: "other-level" });
    }
  }

  result.perAssay = m.assays.map((assay, k) => ({
    assayIndex: k,
    assayId: assay.id,
    sticks: stickRows
      .filter((row) => isFiniteNum(abundance(row.abundance_assay, k)))
      .map((row) => toStick(row, row.exp_mass_to_charge as number, abundance(row.abundance_assay, k) as number)),
  }));
  result.average = stickRows.map((row) =>
    stats(
      row.smf_id,
      row.exp_mass_to_charge as number,
      m.assays.map((_, k) => abundance(row.abundance_assay, k)).filter(isFiniteNum),
    ),
  );
  return result;
}
