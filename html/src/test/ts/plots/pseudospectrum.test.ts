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
import { describe, expect, it } from "vitest";
import { buildModel } from "../../../main/ts/data/model";
import type { ReportData, ViewModel } from "../../../main/ts/data/types";
import { pseudoSpectra } from "../../../main/ts/plots/pseudospectrum";
import { loadFixture } from "../data/fixtures";

interface SmfSpec {
  id: number;
  /** undefined: column absent; null / "NaN": present but unusable. */
  mz?: number | string | null;
  /** ms_level values of the linked SMEs; [] = no SMEs (level unknown). */
  levels: string[];
  abundance: (number | string | null)[];
  adduct?: string;
  charge?: number;
  rt?: number;
}

/** One SML (id 1) linking the given SMFs, with `assays` assays and no study variables. */
function synth(smfs: SmfSpec[], assays = 2, smfRefs?: number[]): ViewModel {
  let smeId = 1;
  const sme: Record<string, unknown>[] = [];
  const smf = smfs.map((s) => {
    const refs: number[] = [];
    for (const lv of s.levels) {
      refs.push(smeId);
      sme.push({
        sme_id: smeId++,
        spectra_ref: [],
        ms_level: { id: null, cv_label: "MS", cv_accession: "MS:1000511", name: "ms level", value: lv },
      });
    }
    const row: Record<string, unknown> = {
      smf_id: s.id,
      sme_id_refs: refs,
      abundance_assay: s.abundance,
      adduct_ion: s.adduct ?? null,
      charge: s.charge ?? null,
      retention_time_in_seconds: s.rt ?? null,
    };
    if (s.mz !== undefined) row.exp_mass_to_charge = s.mz;
    return row;
  });
  const data = {
    report_info: {
      jmztabm_version: "test",
      generated: "2026-12-08T00:00:00Z",
      source_file: null,
      mztab_version: "2.1.0",
      plotly: "INLINE",
    },
    mztab: {
      metadata: {
        assay: Array.from({ length: assays }, (_, i) => ({ id: i + 1, name: `A${i + 1}`, ms_run_ref: [] })),
        study_variable: [],
        study_variable_group: [],
        ms_run: [],
        sample: [],
        instrument: [],
      },
      smallMoleculeSummary: [
        {
          sml_id: 1,
          smf_id_refs: smfRefs ?? smfs.map((s) => s.id),
          abundance_assay: [],
          abundance_study_variable: [],
          abundance_variation_study_variable: [],
        },
      ],
      smallMoleculeFeature: smf,
      smallMoleculeEvidence: sme,
    },
    messages: [],
  } as unknown as ReportData;
  return buildModel(data);
}

const stickIds = (p: ReturnType<typeof pseudoSpectra>, k: number) => p.perAssay[k].sticks.map((s) => s.smfId);

describe("pseudoSpectra", () => {
  it("caseA_allSameLevel", () => {
    const m = synth([
      { id: 1, mz: 100, levels: ["2"], abundance: [1, 2] },
      { id: 2, mz: 200, levels: ["2"], abundance: [3, 4] },
      { id: 3, mz: 300, levels: ["2"], abundance: [5, 6] },
    ]);
    const p = pseudoSpectra(m, 1);
    expect(p.levels).toEqual([2]);
    expect(p.pairs).toEqual([]);
    expect(p.selected).toBeNull();
    expect(p.precursors).toEqual([]);
    expect(p.excluded).toEqual([]);
    expect(p.perAssay.map((a) => [a.assayIndex, a.assayId])).toEqual([
      [0, 1],
      [1, 2],
    ]);
    expect(stickIds(p, 0)).toEqual([1, 2, 3]);
    expect(stickIds(p, 1)).toEqual([1, 2, 3]);
    expect(p.perAssay[1].sticks.map((s) => s.abundance)).toEqual([2, 4, 6]);
    expect(p.average.map((a) => a.smfId)).toEqual([1, 2, 3]);
  });

  it("caseA_unknownLevel", () => {
    const m = synth([
      { id: 1, mz: 100, levels: [], abundance: [1, 2] },
      { id: 2, mz: 200, levels: [], abundance: [3, 4] },
    ]);
    const p = pseudoSpectra(m, 1);
    expect(p.levels).toEqual(["unknown"]);
    expect(p.pairs).toEqual([]);
    expect(p.selected).toBeNull();
    expect(p.precursors).toEqual([]);
    expect(stickIds(p, 0)).toEqual([1, 2]);
  });

  it("caseA_unknownMixedWithNumericLevels", () => {
    const m = synth([
      { id: 1, mz: 500, levels: ["1"], abundance: [1, 1] },
      { id: 2, mz: 200, levels: ["2"], abundance: [3, 4] },
      { id: 3, mz: 150, levels: ["1", "2"], abundance: [3, 4] },
    ]);
    const p = pseudoSpectra(m, 1);
    expect(p.levels).toEqual([1, 2, "unknown"]);
    expect(p.pairs).toEqual([]);
    expect(p.selected).toBeNull();
    expect(p.precursors).toEqual([]);
    expect(stickIds(p, 0)).toEqual([1, 2, 3]);
    expect(p.excluded).toEqual([]);
  });

  it("caseB_ms1ms2", () => {
    const m = synth([
      { id: 1, mz: 500, levels: ["1"], abundance: [10, 10] },
      { id: 2, mz: 200, levels: ["2"], abundance: [3, 4] },
      { id: 3, mz: 300, levels: ["2"], abundance: [5, 6] },
    ]);
    const p = pseudoSpectra(m, 1);
    expect(p.levels).toEqual([1, 2]);
    expect(p.pairs).toEqual([{ precursorLevel: 1, fragmentLevel: 2 }]);
    expect(p.selected).toEqual({ precursorLevel: 1, fragmentLevel: 2 });
    expect(p.precursors).toEqual([{ smfId: 1, mz: 500 }]);
    expect(stickIds(p, 0)).toEqual([2, 3]);
    expect(stickIds(p, 1)).toEqual([2, 3]);
    expect(p.average.map((a) => a.smfId)).toEqual([2, 3]);
    expect(p.excluded).toEqual([]);
  });

  it("caseB_ms1ms2ms3_drilldown", () => {
    const m = synth([
      { id: 1, mz: 500, levels: ["1"], abundance: [10, 10] },
      { id: 2, mz: 300, levels: ["2"], abundance: [5, 6] },
      { id: 3, mz: 250, levels: ["2"], abundance: [5, 6] },
      { id: 4, mz: 120, levels: ["3"], abundance: [1, 2] },
    ]);
    const def = pseudoSpectra(m, 1);
    expect(def.pairs).toEqual([
      { precursorLevel: 1, fragmentLevel: 2 },
      { precursorLevel: 2, fragmentLevel: 3 },
    ]);
    expect(def.selected).toEqual({ precursorLevel: 1, fragmentLevel: 2 });
    expect(def.precursors.map((x) => x.smfId)).toEqual([1]);
    expect(stickIds(def, 0)).toEqual([2, 3]);
    expect(def.excluded).toEqual([{ smfId: 4, reason: "other-level" }]);

    const p = pseudoSpectra(m, 1, { precursorLevel: 2, fragmentLevel: 3 });
    expect(p.selected).toEqual({ precursorLevel: 2, fragmentLevel: 3 });
    expect(p.precursors).toEqual([
      { smfId: 2, mz: 300 },
      { smfId: 3, mz: 250 },
    ]);
    expect(stickIds(p, 0)).toEqual([4]);
    expect(stickIds(p, 1)).toEqual([4]);
    expect(p.average.map((a) => a.smfId)).toEqual([4]);
    expect(p.excluded).toEqual([{ smfId: 1, reason: "other-level" }]);
  });

  it("pairsAreBetweenAdjacentPresentLevels", () => {
    const m = synth([
      { id: 1, mz: 500, levels: ["1"], abundance: [10, 10] },
      { id: 2, mz: 120, levels: ["3"], abundance: [1, 2] },
    ]);
    const p = pseudoSpectra(m, 1);
    expect(p.levels).toEqual([1, 3]);
    expect(p.pairs).toEqual([{ precursorLevel: 1, fragmentLevel: 3 }]);
    expect(p.precursors).toEqual([{ smfId: 1, mz: 500 }]);
    expect(stickIds(p, 0)).toEqual([2]);
  });

  it("unknownPairFallsBackToDefault", () => {
    const m = synth([
      { id: 1, mz: 500, levels: ["1"], abundance: [10, 10] },
      { id: 2, mz: 200, levels: ["2"], abundance: [3, 4] },
    ]);
    const p = pseudoSpectra(m, 1, { precursorLevel: 2, fragmentLevel: 3 });
    expect(p.selected).toEqual({ precursorLevel: 1, fragmentLevel: 2 });
    expect(stickIds(p, 0)).toEqual([2]);
  });

  it("twoPrecursorsAtLevel", () => {
    const m = synth([
      { id: 1, mz: 500, levels: ["1"], abundance: [10, 10] },
      { id: 2, mz: 522, levels: ["1"], abundance: [10, 10] },
      { id: 3, mz: 200, levels: ["2"], abundance: [3, 4] },
    ]);
    const p = pseudoSpectra(m, 1);
    expect(p.precursors).toEqual([
      { smfId: 1, mz: 500 },
      { smfId: 2, mz: 522 },
    ]);
    expect(stickIds(p, 0)).toEqual([3]);
  });

  it("averageStats", () => {
    const m = synth([{ id: 1, mz: 100, levels: ["2"], abundance: [10, 20, null, "NaN"] }], 4);
    const p = pseudoSpectra(m, 1);
    const a = p.average[0];
    expect(a.smfId).toBe(1);
    expect(a.mz).toBe(100);
    expect(a.n).toBe(2);
    expect(a.mean).toBe(15);
    expect(a.sd).toBeCloseTo(7.0711, 4);
    expect(a.min).toBe(10);
    expect(a.max).toBe(20);
    expect(a.median).toBe(15);
    expect(a.cv).toBeCloseTo(7.0711 / 15, 4);
    expect(p.perAssay.map((x) => x.sticks.length)).toEqual([1, 1, 0, 0]);
    expect(p.perAssay[0].sticks[0].abundance).toBe(10);
    expect(p.perAssay[1].sticks[0].abundance).toBe(20);
  });

  it("averageStatsSingleValueAndZeroMean", () => {
    const m = synth(
      [
        { id: 1, mz: 100, levels: ["2"], abundance: [7, null, null] },
        { id: 2, mz: 200, levels: ["2"], abundance: [0, 0, 0] },
        { id: 3, mz: 300, levels: ["2"], abundance: [1, 3, 8] },
      ],
      3,
    );
    const [one, zero, odd] = pseudoSpectra(m, 1).average;
    expect(one.n).toBe(1);
    expect(one.sd).toBe(0);
    expect(one.mean).toBe(7);
    expect(one.cv).toBe(0);
    expect(zero.n).toBe(3);
    expect(zero.cv).toBeNaN();
    expect(odd.median).toBe(3);
    expect(odd.mean).toBe(4);
  });

  it("infiniteAbundanceIsNotAStick", () => {
    const m = synth([{ id: 1, mz: 100, levels: ["2"], abundance: ["Infinity", 5] }]);
    const p = pseudoSpectra(m, 1);
    expect(p.perAssay[0].sticks).toEqual([]);
    expect(p.average[0].n).toBe(1);
  });

  it("stickCarriesAdductChargeRt", () => {
    const m = synth([{ id: 7, mz: 650.6432, levels: ["2"], abundance: [3], adduct: "[M+H]1+", charge: 1, rt: 821.2 }], 1);
    expect(pseudoSpectra(m, 1).perAssay[0].sticks[0]).toEqual({
      smfId: 7,
      mz: 650.6432,
      abundance: 3,
      adduct: "[M+H]1+",
      charge: 1,
      rt: 821.2,
    });
    const bare = synth([{ id: 8, mz: 100, levels: ["2"], abundance: [3] }], 1);
    expect(pseudoSpectra(bare, 1).perAssay[0].sticks[0]).toEqual({ smfId: 8, mz: 100, abundance: 3 });
  });

  it("noLinkedFeatures", () => {
    const m = synth([{ id: 1, mz: 100, levels: ["2"], abundance: [1, 2] }], 2, []);
    const p = pseudoSpectra(m, 1);
    expect(p.levels).toEqual([]);
    expect(p.pairs).toEqual([]);
    expect(p.selected).toBeNull();
    expect(p.precursors).toEqual([]);
    // uniform shape: one entry per assay, without sticks
    expect(p.perAssay).toEqual([
      { assayIndex: 0, assayId: 1, sticks: [] },
      { assayIndex: 1, assayId: 2, sticks: [] },
    ]);
    expect(p.average).toEqual([]);
    expect(p.excluded).toEqual([]);
  });

  it("unknownSmlOrDanglingReferences", () => {
    const m = synth([{ id: 1, mz: 100, levels: ["2"], abundance: [1, 2] }], 2, [99, 1, 1, 99]);
    const p = pseudoSpectra(m, 1);
    expect(p.average.map((a) => a.smfId)).toEqual([1]);
    expect(stickIds(p, 0)).toEqual([1]);
    expect(p.excluded).toEqual([{ smfId: 99, reason: "missing-row" }]);
    const none = pseudoSpectra(m, 42);
    expect(none.perAssay.map((a) => a.sticks)).toEqual([[], []]);
    expect(none.average).toEqual([]);
    expect(none.excluded).toEqual([]);
  });

  it("missingRowReportedInLinkOrder", () => {
    const m = synth(
      [
        { id: 1, mz: 500, levels: ["1"], abundance: [1, 2] },
        { id: 2, levels: ["2"], abundance: [1, 2] },
        { id: 3, mz: 200, levels: ["2"], abundance: [1, 2] },
      ],
      2,
      [1, 77, 2, 3, 78],
    );
    const p = pseudoSpectra(m, 1);
    expect(p.excluded).toEqual([
      { smfId: 77, reason: "missing-row" },
      { smfId: 2, reason: "no-mz" },
      { smfId: 78, reason: "missing-row" },
    ]);
    expect(p.precursors).toEqual([{ smfId: 1, mz: 500 }]);
    expect(stickIds(p, 0)).toEqual([3]);
  });

  it("onlyDanglingReferences", () => {
    const m = synth([], 2, [5, 6]);
    const p = pseudoSpectra(m, 1);
    expect(p.excluded).toEqual([
      { smfId: 5, reason: "missing-row" },
      { smfId: 6, reason: "missing-row" },
    ]);
    expect(p.levels).toEqual([]);
    expect(p.perAssay.map((a) => a.sticks)).toEqual([[], []]);
    expect(p.average).toEqual([]);
  });

  it("missingMz", () => {
    const m = synth([
      { id: 1, levels: ["2"], abundance: [1, 2] },
      { id: 2, mz: "NaN", levels: ["2"], abundance: [1, 2] },
      { id: 3, mz: null, levels: ["2"], abundance: [1, 2] },
      { id: 4, mz: 300, levels: ["2"], abundance: [1, 2] },
    ]);
    const p = pseudoSpectra(m, 1);
    expect(p.excluded).toEqual([
      { smfId: 1, reason: "no-mz" },
      { smfId: 2, reason: "no-mz" },
      { smfId: 3, reason: "no-mz" },
    ]);
    expect(stickIds(p, 0)).toEqual([4]);
    expect(p.average.map((a) => a.smfId)).toEqual([4]);
  });

  it("missingMzDoesNotDecideTheLevels", () => {
    // The MS1 SMF has no m/z, so only MS2 remains: case a.
    const m = synth([
      { id: 1, levels: ["1"], abundance: [1, 2] },
      { id: 2, mz: 200, levels: ["2"], abundance: [1, 2] },
      { id: 3, mz: 300, levels: ["2"], abundance: [1, 2] },
    ]);
    const p = pseudoSpectra(m, 1);
    expect(p.levels).toEqual([2]);
    expect(p.pairs).toEqual([]);
    expect(p.excluded).toEqual([{ smfId: 1, reason: "no-mz" }]);
    expect(stickIds(p, 0)).toEqual([2, 3]);
  });

  it("allNullAbundances", () => {
    const m = synth(
      [
        { id: 1, mz: 500, levels: ["1"], abundance: [null, null, null] },
        { id: 2, mz: 200, levels: ["2"], abundance: [null, "NaN", null] },
        { id: 3, mz: 300, levels: ["2"], abundance: [] },
      ],
      3,
    );
    const p = pseudoSpectra(m, 1);
    expect(p.perAssay).toHaveLength(3);
    for (const a of p.perAssay) expect(a.sticks).toEqual([]);
    expect(p.average.map((a) => a.smfId)).toEqual([2, 3]);
    for (const a of p.average) {
      expect(a.n).toBe(0);
      expect(a.mean).toBeNaN();
      expect(a.sd).toBeNaN();
      expect(a.median).toBeNaN();
      expect(a.cv).toBeNaN();
    }
  });

  it("lipidomicsFixture", () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    const p = pseudoSpectra(m, 1);
    expect(p.levels).toEqual([1, 2]);
    expect(p.selected).toEqual({ precursorLevel: 1, fragmentLevel: 2 });
    expect(p.precursors).toEqual([{ smfId: 1, mz: 650.6432 }]);
    expect(p.perAssay).toHaveLength(1);
    expect(stickIds(p, 0)).toEqual([2, 3, 4]);
    expect(p.perAssay[0].sticks[0].abundance).toBe(0.000006673176);
    expect(p.average.every((a) => a.n === 1 && a.sd === 0)).toBe(true);
    expect(p.excluded).toEqual([]);
  });
});
