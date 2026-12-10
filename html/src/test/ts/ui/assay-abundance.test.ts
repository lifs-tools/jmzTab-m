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
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { buildModel, type ReportData } from "../../../main/ts/data/model";
import { assayAbundancePart } from "../../../main/ts/ui/detail-common";
import { loadFixture } from "../data/fixtures";

type Win = { Plotly?: unknown };
const win = window as unknown as Win;
type Call = [HTMLElement, Plotly.Data[], Partial<Plotly.Layout>, unknown];

let react: ReturnType<typeof vi.fn>;
const flush = () => new Promise((r) => setTimeout(r, 0));

beforeEach(() => {
  react = vi.fn((gd: HTMLElement) => Promise.resolve(gd));
  win.Plotly = { react, purge: vi.fn() };
});
afterEach(() => {
  delete win.Plotly;
  document.body.replaceChildren();
});

/** Draws the assay bars of a fixture's first SML row and returns the Plotly call. */
async function draw(fixture: string, rename?: (i: number) => string): Promise<Call> {
  const data = loadFixture(fixture) as ReportData;
  if (rename) data.mztab!.metadata.assay.forEach((a, i) => (a.name = rename(i)));
  const m = buildModel(data);
  const values = m.sml.values().next().value!.abundance_assay;
  document.body.appendChild(assayAbundancePart(m, values));
  await flush();
  const calls = react.mock.calls as unknown as Call[];
  expect(calls).toHaveLength(1);
  return calls[0];
}

describe("assayAbundancePart (#335)", () => {
  it("legendAboveThePlot", async () => {
    const [, traces, layout] = await draw("svgroup-2.1.json");
    expect(traces.length).toBeGreaterThan(1);
    expect(layout.showlegend).toBe(true);
    expect(layout.legend?.y).toBeGreaterThan(1);
    expect(layout.legend?.yanchor).toBe("bottom");
  });

  it("manyLongAssayNamesShortenedInTicksFullInHover", async () => {
    // 213 assays, as in a LipidCompass export
    const long = (i: number) => `a very long assay name from a LipidCompass export ${i}`;
    const [, traces, layout] = await draw("smf-only-2.1.json", long);
    const vals = layout.xaxis?.tickvals as string[];
    const text = layout.xaxis?.ticktext as string[];
    // tick values are every 5th of the bars' categories (213 / 50 ticks), in axis order
    const cats = [...new Set(traces.flatMap((t) => (t as Partial<Plotly.PlotData>).x as string[]))];
    expect(cats).toHaveLength(213);
    expect(vals).toEqual(cats.filter((_, i) => i % 5 === 0));
    expect(text.every((s) => s.length <= 24 && s.includes("…"))).toBe(true);
    // the number at the end of each name stays visible, so the ticks differ
    expect(new Set(text).size).toBe(text.length);
    const hover = traces.flatMap((t) => (t as Partial<Plotly.PlotData>).hovertext as string[]);
    expect(hover.some((h) => h.startsWith("a very long assay name from a LipidCompass export 0"))).toBe(true);
  });
});
