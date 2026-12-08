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
import { renderOverview } from "../../../main/ts/ui/overview";
import { mountApp, resetDetailRenderers, setDetailRenderers } from "../../../main/ts/ui/shell";
import { loadFixture } from "../data/fixtures";

type Win = { Plotly?: unknown };
const win = window as unknown as Win;

function render(data: ReportData): HTMLElement {
  const root = document.createElement("div");
  root.appendChild(renderOverview(buildModel(data)));
  document.body.replaceChildren(root);
  return root;
}

const matrix = (root: HTMLElement) => root.querySelector<HTMLTableElement>("table.design-matrix")!;
const ticks = (t: HTMLTableElement) => Array.from(t.querySelectorAll("tbody td")).filter((td) => td.textContent === "✓").length;

beforeEach(() => delete win.Plotly);
afterEach(() => {
  delete win.Plotly;
  resetDetailRenderers();
  vi.restoreAllMocks();
});

describe("renderOverview", () => {
  it("designMatrix2_1", () => {
    const data = loadFixture("svgroup-2.1.json");
    const root = render(data);
    const t = matrix(root);
    const groupHeaders = Array.from(t.querySelectorAll("thead th.sv-group")).map((th) => th.textContent);
    expect(groupHeaders).toEqual(["treatment"]);
    expect(t.querySelector("thead th.sv-group")!.getAttribute("colspan")).toBe("2");
    const svHeaders = Array.from(t.querySelectorAll("thead th.sv")).map((th) => th.textContent);
    expect(svHeaders).toEqual(["Untreated", "Treated"]);
    const m = buildModel(loadFixture("svgroup-2.1.json"));
    const expected = m.studyVariables.reduce((n, sv) => n + sv.assay_refs.length, 0);
    expect(expected).toBe(2);
    expect(ticks(t)).toBe(expected);
    // rows are assays, linked to their metadata entry
    expect(Array.from(t.querySelectorAll("tbody th a")).map((a) => a.getAttribute("href"))).toEqual(["#/mtd/assay/1", "#/mtd/assay/2"]);
  });

  it("ungroupedStudyVariablesUnderDash", () => {
    const data = loadFixture("svgroup-2.1.json");
    (data.mztab!.metadata.study_variable as unknown[]).push({ id: 3, name: "Pooled QC", assay_refs: [1, 2] });
    const t = matrix(render(data));
    const groupHeaders = Array.from(t.querySelectorAll("thead th.sv-group")).map((th) => th.textContent);
    expect(groupHeaders).toEqual(["treatment", "—"]);
    expect(Array.from(t.querySelectorAll("thead th.sv")).map((th) => th.textContent)).toEqual(["Untreated", "Treated", "Pooled QC"]);
    expect(ticks(t)).toBe(4);
  });

  it("designMatrixFactors2_0", () => {
    const t = matrix(render(loadFixture("factors-2.0.json")));
    expect(t.querySelector("thead th.sv-group")).toBeNull();
    const row = t.querySelector("tr.factors")!;
    expect(row).not.toBeNull();
    expect(row.querySelector("th")!.textContent).toBe("factors");
    const cells = Array.from(row.querySelectorAll("td")).map((td) => td.textContent);
    expect(cells[0]).toContain("rapamycin dose");
    expect(cells[0]).toContain("0.5mg");
    expect(cells[1]).toBe("");
    // both SVs list assays 1 and 2
    expect(ticks(t)).toBe(4);
  });

  it("noFactorsRowWithoutFactors", () => {
    expect(matrix(render(loadFixture("minimal-2.0.json"))).querySelector("tr.factors")).toBeNull();
  });

  it("plotsDisabledWithoutPlotly", () => {
    const root = render(loadFixture("lipidomics-2.1.json"));
    expect(root.textContent).toContain("Plots are disabled in this report");
  });

  it("plotsWithPlotly", async () => {
    const react = vi.fn(() => Promise.resolve());
    win.Plotly = { react };
    const root = render(loadFixture("lipidomics-2.1.json"));
    await Promise.resolve();
    expect(root.textContent).not.toContain("Plots are disabled");
    expect(react).toHaveBeenCalledTimes(1);
    const traces = (react.mock.calls[0] as unknown[])[1] as Plotly.Data[];
    expect(traces).toHaveLength(1);
    expect((traces[0] as Partial<Plotly.PlotData>).type).toBe("box");
  });

  it("noAbundancesToPlot", () => {
    win.Plotly = { react: vi.fn() };
    const root = render(loadFixture("minimal-2.0.json"));
    expect(root.textContent).toContain("No SML abundance values to plot");
  });

  it("summaryFields", () => {
    const root = render(loadFixture("lipidomics-2.1.json"));
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    const text = root.textContent!;
    expect(text).toContain(String(m.meta["mzTab-version"]));
    expect(text).toContain(String(m.meta["mzTab-ID"]));
    expect(text).toContain(String(m.meta["description"]));
    // no title in this file: the heading falls back to the source file name
    expect(m.meta["title"]).toBeNull();
    expect(root.querySelector("h2")!.textContent).toBe("lipidomics-example.mzTab");
    const dl = root.querySelector("dl.counts")!;
    const counts = Object.fromEntries(Array.from(dl.querySelectorAll("dt")).map((dt) => [dt.textContent, dt.nextElementSibling!.textContent]));
    expect(counts).toEqual({
      SML: String(m.sml.size),
      SMF: String(m.smf.size),
      SME: String(m.sme.size),
      Assays: String(m.assays.length),
      "Study variables": String(m.studyVariables.length),
      "MS runs": String(m.meta.ms_run.length),
    });
    // quantification method and unit are CV params with OLS links
    expect(text).toContain("picomolal");
    expect(root.querySelector('a[href="https://www.ebi.ac.uk/ols4/search?q=UO%3A0000072"]')).not.toBeNull();
  });

  it("modeAndTypeWhenPresent", () => {
    const data = loadFixture("minimal-2.0.json");
    data.mztab!.metadata["mzTab-mode"] = "Summary";
    data.mztab!.metadata["mzTab-type"] = "Quantification";
    const root = render(data);
    const text = root.textContent!;
    expect(root.querySelector("h2")!.textContent).toBe("My first test experiment");
    expect(text).toContain("Summary");
    expect(text).toContain("Quantification");
  });

  it("xssThroughOverview", () => {
    const XSS = "<img src=x onerror=alert(1)>";
    const data = loadFixture("svgroup-2.1.json");
    data.mztab!.metadata["title"] = XSS;
    data.mztab!.metadata["description"] = XSS;
    (data.mztab!.metadata.assay[0] as unknown as Record<string, unknown>)["name"] = XSS;
    const root = render(data);
    expect(document.querySelectorAll("img").length).toBe(0);
    expect(root.textContent).toContain(XSS);
  });

  it("rendersThroughShell", () => {
    setDetailRenderers({ overview: renderOverview });
    history.replaceState(null, "", "#/overview");
    const root = document.createElement("div");
    document.body.replaceChildren(root);
    mountApp(root, loadFixture("svgroup-2.1.json"));
    expect(root.querySelector("main table.design-matrix")).not.toBeNull();
  });
});
