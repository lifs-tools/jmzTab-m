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
import type { ReportData, SmlRow, ViewModel } from "../../../main/ts/data/types";
import { CATEGORICAL, colourFor } from "../../../main/ts/plots/palette";
import type { AvgStick, Stick } from "../../../main/ts/plots/pseudospectrum";
import {
  assayAbundanceTraces,
  assayDistributionTraces,
  averageTraces,
  precursorShapes,
  stickTraces,
  svAbundanceTraces,
} from "../../../main/ts/plots/traces";
import { loadFixture } from "../data/fixtures";

type Trace = Partial<Plotly.PlotData> & {
  error_y?: { type: string; array?: number[]; arrayminus?: number[]; symmetric?: boolean };
  hovertemplate?: unknown;
};
const t = (d: Plotly.Data) => d as Trace;

interface Design {
  assays: { id: number; name?: string }[];
  svs?: { id: number; name: string; assays: number[]; variation?: string }[];
  groups?: { id: number; name: string; svs: number[] }[];
  smls?: Partial<Record<keyof SmlRow, unknown>>[];
}

function design(d: Design): ViewModel {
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
        assay: d.assays.map((a) => ({ id: a.id, name: a.name ?? null, ms_run_ref: [] })),
        study_variable: (d.svs ?? []).map((s) => ({
          id: s.id,
          name: s.name,
          assay_refs: s.assays,
          factors: [],
          variation_function: s.variation
            ? { id: null, cv_label: "MS", cv_accession: "MS:1002885", name: s.variation, value: null }
            : null,
        })),
        study_variable_group: (d.groups ?? []).map((g) => ({
          id: g.id,
          parameter: { id: null, cv_label: "", cv_accession: "", name: g.name, value: null },
          study_variable_refs: g.svs,
        })),
        ms_run: [],
        sample: [],
        instrument: [],
      },
      smallMoleculeSummary: (d.smls ?? []).map((s, i) => ({
        sml_id: i + 1,
        smf_id_refs: [],
        abundance_assay: [],
        abundance_study_variable: [],
        abundance_variation_study_variable: [],
        ...s,
      })),
      smallMoleculeFeature: [],
      smallMoleculeEvidence: [],
    },
    messages: [],
  } as unknown as ReportData;
  return buildModel(data);
}

const sticks: Stick[] = [
  { smfId: 11, mz: 100, abundance: 5 },
  { smfId: 12, mz: 200, abundance: 20, adduct: "[M+H]1+", charge: 1, rt: 60 },
  { smfId: 13, mz: 300, abundance: 10 },
];

const avg: AvgStick[] = [
  { smfId: 1, mz: 100, mean: 10, sd: 2, median: 9, min: 7, max: 14, n: 3, cv: 0.2 },
  { smfId: 2, mz: 200, mean: 40, sd: 4, median: 42, min: 30, max: 50, n: 3, cv: 0.1 },
  { smfId: 3, mz: 300, mean: NaN, sd: NaN, median: NaN, min: NaN, max: NaN, n: 0, cv: NaN },
];

function noHoverTemplate(traces: Plotly.Data[]): void {
  for (const tr of traces) expect(t(tr).hovertemplate).toBeUndefined();
}

describe("palette", () => {
  it("okabeItoWithoutBlack", () => {
    expect(CATEGORICAL).toHaveLength(8);
    expect(CATEGORICAL[0]).toBe("#E69F00");
    expect(CATEGORICAL).not.toContain("#000000");
    expect(CATEGORICAL[7]).toBe("#999999");
    expect(colourFor(8)).toBe(colourFor(0));
    expect(colourFor(3)).toBe("#F0E442");
  });
});

describe("stickTraces", () => {
  it("normalisedMaxIs100", () => {
    const tr = stickTraces(sticks, { normalise: true, colour: "#E69F00", name: "A1" }).map(t);
    const markers = tr.find((x) => x.mode === "markers")!;
    expect(Math.max(...(markers.y as number[]))).toBe(100);
    expect(markers.y).toEqual([25, 100, 50]);
    const lines = tr.find((x) => x.mode === "lines")!;
    expect(lines.x).toEqual([100, 100, null, 200, 200, null, 300, 300, null]);
    expect(lines.y).toEqual([0, 25, null, 0, 100, null, 0, 50, null]);
  });

  it("absoluteHeightsAndClickRouting", () => {
    const tr = stickTraces(sticks, { normalise: false, colour: "#56B4E9", name: "A2" }).map(t);
    const markers = tr.find((x) => x.mode === "markers")!;
    expect(markers.type).toBe("scatter");
    expect(markers.y).toEqual([5, 20, 10]);
    expect(markers.x).toEqual([100, 200, 300]);
    expect(markers.customdata).toEqual([11, 12, 13]);
    expect(markers.hoverinfo).toBe("text");
    expect((markers.marker as { color: string }).color).toBe("#56B4E9");
    const hover = markers.hovertext as string[];
    expect(hover[1]).toContain("SMF 12");
    expect(hover[1]).toContain("[M+H]1+");
    expect(hover[1]).toContain("charge 1");
    expect(hover[1]).toContain("RT 60");
    expect(hover[1]).toContain("abundance 20");
    const lines = tr.find((x) => x.mode === "lines")!;
    expect(lines.customdata).toEqual([11, 11, 11, 12, 12, 12, 13, 13, 13]);
    noHoverTemplate(tr);
  });

  it("escapesFileStringsInHover", () => {
    const tr = stickTraces([{ smfId: 1, mz: 1, abundance: 1, adduct: "<a href=x>[M]</a>" }], {
      normalise: false,
      colour: "#000",
      name: "<b>A</b>",
    }).map(t);
    const hover = (tr.find((x) => x.mode === "markers")!.hovertext as string[])[0];
    expect(hover).not.toContain("<a");
    expect(hover).not.toContain("<b>");
    expect(hover).toContain("&lt;a href=x&gt;[M]&lt;/a&gt;");
  });

  it("emptySpectrum", () => {
    const tr = stickTraces([], { normalise: true, colour: "#000", name: "A" }).map(t);
    for (const x of tr) expect(x.x).toEqual([]);
  });
});

describe("averageTraces", () => {
  it("meanSdErrorBars", () => {
    const tr = averageTraces(avg, "mean-sd", false).map(t);
    const markers = tr.find((x) => x.mode === "markers")!;
    expect(markers.x).toEqual([100, 200]);
    expect(markers.y).toEqual([10, 40]);
    expect(markers.error_y!.type).toBe("data");
    expect(markers.error_y!.array).toEqual([2, 4]);
    expect(markers.customdata).toEqual([1, 2]);
    const hover = (markers.hovertext as string[])[0];
    expect(hover).toContain("SMF 1");
    expect(hover).toContain("n = 3");
    expect(hover).toContain("SD 2");
    expect(hover).toContain("CV 20.0 %");
    expect(hover).toContain("7 – 14");
    noHoverTemplate(tr);
  });

  it("medianRange", () => {
    const tr = averageTraces(avg, "median-range", false).map(t);
    const markers = tr.find((x) => x.mode === "markers")!;
    expect(markers.y).toEqual([9, 42]);
    expect(markers.error_y!.symmetric).toBe(false);
    expect(markers.error_y!.array).toEqual([5, 8]);
    expect(markers.error_y!.arrayminus).toEqual([2, 12]);
  });

  it("normalisedScalesSdByTheSameFactor", () => {
    const tr = averageTraces(avg, "mean-sd", true).map(t);
    const markers = tr.find((x) => x.mode === "markers")!;
    expect(markers.y).toEqual([25, 100]);
    expect(markers.error_y!.array).toEqual([5, 10]);
    const range = averageTraces(avg, "median-range", true).map(t).find((x) => x.mode === "markers")!;
    const f = 100 / 42;
    expect((range.y as number[])[0]).toBeCloseTo(9 * f, 10);
    expect((range.y as number[])[1]).toBe(100);
    expect((range.error_y!.array as number[])[1]).toBeCloseTo(8 * f, 10);
    expect((range.error_y!.arrayminus as number[])[0]).toBeCloseTo(2 * f, 10);
  });

  it("allEmpty", () => {
    const tr = averageTraces([avg[2]], "mean-sd", true).map(t);
    for (const x of tr) expect(x.x).toEqual([]);
  });
});

describe("precursorShapes", () => {
  it("oneDashedLinePerPrecursor", () => {
    const shapes = precursorShapes([{ mz: 500 }, { mz: 522.25 }]);
    expect(shapes).toHaveLength(2);
    for (const s of shapes) {
      expect(s.type).toBe("line");
      expect(s.line!.dash).toBe("dash");
      expect(s.x0).toBe(s.x1);
      expect(s.yref).toBe("paper");
    }
    expect(shapes[0].x0).toBe(500);
    expect(shapes[1].label!.text).toBe("precursor m/z 522.2500");
    expect(precursorShapes([])).toEqual([]);
  });
});

describe("assayAbundanceTraces", () => {
  const m = design({
    assays: [{ id: 1, name: "A1" }, { id: 2, name: "A2" }, { id: 3, name: "A3" }, { id: 4 }],
    svs: [
      { id: 1, name: "SV1", assays: [1, 2] },
      { id: 2, name: "SV2", assays: [2, 3] },
    ],
  });

  it("oneTracePerStudyVariable", () => {
    const tr = assayAbundanceTraces(m, [1, 2, null, NaN]).map(t);
    expect(tr.map((x) => x.name)).toEqual(["SV1", "SV2", "no study variable"]);
    expect(tr.every((x) => x.type === "bar")).toBe(true);
    // assay 2 is in SV1 and SV2: attributed to the SV with the lowest id
    expect(tr[0].x).toEqual(["A1", "A2"]);
    expect(tr[0].y).toEqual([1, 2]);
    expect(tr[1].x).toEqual(["A3"]);
    expect(tr[1].y).toEqual([null]);
    expect(tr[2].x).toEqual(["assay[4]"]);
    expect(tr[2].y).toEqual([null]);
    expect((tr[0].marker as { color: string }).color).toBe(colourFor(0));
    expect((tr[1].marker as { color: string }).color).toBe(colourFor(1));
    expect((tr[2].marker as { color: string }).color).toBe("#999999");
    expect((tr[2].hovertext as string[])[0]).toContain("NaN");
    noHoverTemplate(tr);
  });

  it("noStudyVariableTraceOnlyWhenNeeded", () => {
    const all = design({ assays: [{ id: 1 }], svs: [{ id: 1, name: "S", assays: [1] }] });
    expect(assayAbundanceTraces(all, [3]).map((x) => t(x).name)).toEqual(["S"]);
  });

  it("shortValueListDoesNotThrow", () => {
    const tr = assayAbundanceTraces(m, []).map(t);
    expect(tr[0].y).toEqual([null, null]);
  });
});

describe("svAbundanceTraces", () => {
  it("variationFunctionInHover", () => {
    const m = design({
      assays: [{ id: 1, name: "A1" }, { id: 2, name: "A2" }, { id: 3, name: "A3" }],
      svs: [
        { id: 1, name: "SV1", assays: [1, 2], variation: "standard error" },
        { id: 2, name: "SV2", assays: [3] },
      ],
      smls: [
        {
          abundance_assay: [1, 3, 5],
          abundance_study_variable: [2, 5],
          abundance_variation_study_variable: [0.25, 0.1],
        },
      ],
    });
    const tr = svAbundanceTraces(m, m.sml.get(1)!).map(t);
    const sv = tr[0];
    expect(sv.mode).toBe("markers");
    expect(sv.x).toEqual(["SV1", "SV2"]);
    expect(sv.y).toEqual([2, 5]);
    const hover = sv.hovertext as string[];
    expect(hover[0]).toContain("standard error: 0.25");
    expect(hover[1]).toContain("CV (default): 0.1");
    // one strip per SV with the assay values behind it
    const strips = tr.slice(1);
    expect(strips).toHaveLength(2);
    expect(strips[0].x).toEqual(["SV1", "SV1"]);
    expect(strips[0].y).toEqual([1, 3]);
    expect(strips[1].y).toEqual([5]);
    expect(strips.every((s) => s.type === "scatter" && s.mode === "markers")).toBe(true);
    expect((strips[1].marker as { color: string }).color).toBe(colourFor(1));
    for (const x of tr) expect(x.error_y).toBeUndefined();
    noHoverTemplate(tr);
  });

  it("orderedBySvGroupThenId", () => {
    const m = design({
      assays: [{ id: 1 }, { id: 2 }, { id: 3 }],
      svs: [
        { id: 1, name: "low", assays: [1] },
        { id: 2, name: "none", assays: [2] },
        { id: 3, name: "ctrl", assays: [3] },
      ],
      groups: [
        { id: 2, name: "dose", svs: [1] },
        { id: 1, name: "treatment", svs: [3] },
      ],
      smls: [{ abundance_assay: [1, 2, 3], abundance_study_variable: [10, 20, 30], abundance_variation_study_variable: [] }],
    });
    const tr = svAbundanceTraces(m, m.sml.get(1)!).map(t);
    expect(tr[0].x).toEqual(["treatment · ctrl", "dose · low", "none"]);
    expect(tr[0].y).toEqual([30, 10, 20]);
    expect(tr.slice(1).map((s) => s.y)).toEqual([[3], [1], [2]]);
    // colour follows the SV index in m.studyVariables
    expect((tr[0].marker as { color: string[] }).color).toEqual([colourFor(2), colourFor(0), colourFor(1)]);
  });

  it("svGroupFixture", () => {
    const m = buildModel(loadFixture("svgroup-2.1.json"));
    const tr = svAbundanceTraces(m, m.sml.get(1)!).map(t);
    expect(tr[0].x).toEqual(["treatment · Untreated", "treatment · Treated"]);
    expect((tr[0].hovertext as string[])[0]).toContain("standard error");
  });

  it("missingValuesDoNotThrow", () => {
    const m = design({
      assays: [{ id: 1 }],
      svs: [{ id: 1, name: "S", assays: [1] }],
      smls: [{ abundance_assay: [null], abundance_study_variable: [], abundance_variation_study_variable: ["NaN"] }],
    });
    const tr = svAbundanceTraces(m, m.sml.get(1)!).map(t);
    expect(tr[0].y).toEqual([null]);
    expect((tr[0].hovertext as string[])[0]).toContain("CV (default): NaN");
    expect(tr[1].y).toEqual([]);
  });
});

describe("assayDistributionTraces", () => {
  it("log10BoxPerAssay", () => {
    const m = design({
      assays: [{ id: 1, name: "A1" }, { id: 2, name: "A2" }, { id: 3 }],
      svs: [{ id: 1, name: "S", assays: [2] }],
      smls: [
        { abundance_assay: [100, 0, null] },
        { abundance_assay: [1000, -5, "NaN"] },
        { abundance_assay: ["Infinity"] },
      ],
    });
    const tr = assayDistributionTraces(m).map(t);
    expect(tr.map((x) => x.type)).toEqual(["box", "box", "box"]);
    expect(tr.map((x) => x.name)).toEqual(["A1", "A2", "assay[3]"]);
    expect(tr[0].y).toEqual([2, 3]);
    expect(tr[1].y).toEqual([]);
    expect(tr[2].y).toEqual([]);
    expect((tr[1].marker as { color: string }).color).toBe(colourFor(0));
    expect((tr[0].marker as { color: string }).color).toBe("#999999");
    noHoverTemplate(tr);
  });

  it("noAssays", () => {
    expect(assayDistributionTraces(design({ assays: [] }))).toEqual([]);
  });
});
