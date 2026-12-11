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
import { buildModel, type ReportData, type ViewModel } from "../../../main/ts/data/model";
import { renderSme } from "../../../main/ts/ui/detail-sme";
import { renderSmf } from "../../../main/ts/ui/detail-smf";
import { renderSml } from "../../../main/ts/ui/detail-sml";
import { PLOTS_DISABLED } from "../../../main/ts/ui/plot";
import { mountApp, resetDetailRenderers, setDetailRenderers } from "../../../main/ts/ui/shell";
import { loadFixture } from "../data/fixtures";

type Handler = (ev: unknown) => void;
type Win = { Plotly?: unknown };
const win = window as unknown as Win;
const XSS = "<img src=x onerror=alert(1)>";

let react: ReturnType<typeof vi.fn>;
let handlers: Map<HTMLElement, Handler[]>;

/** A Plotly stub: react() records the call and gives the element an `.on`, as Plotly does. */
function stubPlotly(): void {
  handlers = new Map();
  react = vi.fn((gd: HTMLElement & { on?: unknown }) => {
    gd.on ??= (event: string, cb: Handler) => {
      if (event === "plotly_click") handlers.set(gd, [...(handlers.get(gd) ?? []), cb]);
    };
    return Promise.resolve(gd);
  });
  win.Plotly = { react, purge: vi.fn() };
}

type Call = [HTMLElement, Plotly.Data[], Partial<Plotly.Layout>, unknown];
const calls = (): Call[] => react.mock.calls as unknown as Call[];
const callsOn = (sel: string): Call[] => calls().filter(([gd]) => gd.matches(sel));
const lastOn = (gd: Element): Call | undefined => {
  const on = calls().filter(([g]) => g === gd);
  return on[on.length - 1];
};
/** Plots are drawn once the panel is attached (a microtask); a macrotask flushes them. */
const flush = () => new Promise((r) => setTimeout(r, 0));
const xs = (data: Plotly.Data[]) =>
  data.flatMap((t) => ((t as Partial<Plotly.PlotData>).mode === "markers" ? ((t as Partial<Plotly.PlotData>).x as number[]) : []));

function attach(node: Node): HTMLElement {
  const root = document.createElement("div");
  root.appendChild(node);
  document.body.replaceChildren(root);
  return root;
}

async function show(node: Node): Promise<HTMLElement> {
  const root = attach(node);
  await flush();
  return root;
}

function change(sel: HTMLSelectElement, value: string): void {
  sel.value = value;
  sel.dispatchEvent(new Event("change", { bubbles: true }));
}

const hrefs = (root: ParentNode, prefix: string) =>
  Array.from(root.querySelectorAll("a"))
    .map((a) => a.getAttribute("href")!)
    .filter((h) => h.startsWith(prefix));

// ---- synthetic models ------------------------------------------------------------------------

interface SmfSpec {
  id: number;
  mz?: number | null;
  /** ms_level values of linked SMEs; [] = none. */
  levels?: string[];
  abundance: (number | null)[];
  adduct?: string;
}

interface Synth {
  assays?: number;
  assayName?: (k: number) => string;
  /** study variables: each lists assay ids. */
  svs?: number[][];
  smls?: Array<{ id: number; refs: number[]; abundance?: (number | null)[]; sv?: (number | null)[] }>;
  smfs?: SmfSpec[];
  smes?: Record<string, unknown>[];
  meta?: Record<string, unknown>;
}

function synthData(s: Synth): ReportData {
  const nA = s.assays ?? 2;
  const svs = s.svs ?? [];
  const sme: Record<string, unknown>[] = [...(s.smes ?? [])];
  let smeId = 1000;
  const smf = (s.smfs ?? []).map((f) => {
    const refs: number[] = [];
    for (const lv of f.levels ?? []) {
      refs.push(smeId);
      sme.push({ sme_id: smeId++, spectra_ref: [], ms_level: { id: null, cv_label: "MS", cv_accession: "MS:1000511", name: "ms level", value: lv } });
    }
    const row: Record<string, unknown> = { smf_id: f.id, sme_id_refs: refs, abundance_assay: f.abundance, adduct_ion: f.adduct ?? null, charge: 1 };
    if (f.mz !== undefined) row.exp_mass_to_charge = f.mz;
    return row;
  });
  return {
    report_info: { jmztabm_version: "test", generated: "2026-12-08T00:00:00Z", source_file: "synthetic", mztab_version: "2.1.0", plotly: "INLINE" },
    mztab: {
      metadata: {
        assay: Array.from({ length: nA }, (_, i) => ({ id: i + 1, name: s.assayName ? s.assayName(i) : `A${i + 1}`, ms_run_ref: [] })),
        study_variable: svs.map((assays, i) => ({ id: i + 1, name: `SV${i + 1}`, assay_refs: assays })),
        study_variable_group: [],
        ms_run: [{ id: 1, location: "file:///run1.mzML", usi_identifier: "mzspec:PXD000001:run1" }],
        sample: [],
        instrument: [],
        ...(s.meta ?? {}),
      },
      smallMoleculeSummary: (s.smls ?? []).map((r) => ({
        sml_id: r.id,
        smf_id_refs: r.refs,
        chemical_name: [`molecule ${r.id}`],
        abundance_assay: r.abundance ?? Array.from({ length: nA }, (_, k) => k + 1),
        abundance_study_variable: r.sv ?? svs.map((_, k) => k + 10),
        abundance_variation_study_variable: svs.map(() => 0.1),
      })),
      smallMoleculeFeature: smf,
      smallMoleculeEvidence: sme,
    },
    messages: [],
  } as unknown as ReportData;
}

const synth = (s: Synth): ViewModel => buildModel(synthData(s));

/** One SML (id 1) over three assays linking SMFs of MS levels 1, 2 and 3. */
const msn = (): Synth => ({
  assays: 3,
  smls: [{ id: 1, refs: [1, 2, 3, 4] }],
  smfs: [
    { id: 1, mz: 500, levels: ["1"], abundance: [10, 20, 30] },
    { id: 2, mz: 300, levels: ["2"], abundance: [5, 6, 7] },
    { id: 3, mz: 200, levels: ["2"], abundance: [1, 2, 3] },
    { id: 4, mz: 120, levels: ["3"], abundance: [4, 4, 4] },
  ],
});

beforeEach(() => {
  sessionStorage.clear();
  delete win.Plotly;
  stubPlotly();
  // jsdom has no canvas; SmilesDrawer falls back to estimated text sizes. This only silences jsdom's log noise.
  vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(null);
});
afterEach(() => {
  delete win.Plotly;
  resetDetailRenderers();
  vi.restoreAllMocks();
});

// ---- SML ---------------------------------------------------------------------------------------

describe("SML detail", () => {
  it("smlStructure", async () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    const root = await show(renderSml(m, 1));
    const section = root.querySelector("section.structure")!;
    expect(section).not.toBeNull();
    expect(section.querySelectorAll("figure.structure")).toHaveLength(1);
    expect(section.querySelectorAll("figure.structure svg")).toHaveLength(1);
  });

  it("smlStructureAfterIdentifiersBeforeFeatures", async () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    const root = await show(renderSml(m, 1));
    const panel = root.querySelector("section.detail-sml")!;
    const kids = Array.from(panel.children);
    const at = (sel: string) => kids.findIndex((k) => k.matches(sel));
    expect(at("dl.fields")).toBeGreaterThan(-1);
    expect(at("section.structure")).toBe(at("dl.fields") + 1);
    const heads = Array.from(panel.querySelectorAll("h3")).map((h) => h.textContent);
    expect(heads.indexOf("Structure")).toBeGreaterThan(-1);
    expect(heads.indexOf("Structure")).toBe(heads.indexOf("Features") - 1);
  });

  it("smlStructureHostileSmiles", async () => {
    const data = loadFixture("lipidomics-2.1.json");
    (data.mztab!.smallMoleculeSummary[0] as Record<string, unknown>)["smiles"] = ["<script>alert(1)</script>"];
    const root = await show(renderSml(buildModel(data), 1));
    expect(root.querySelector(".structure-error")).not.toBeNull();
    expect(root.querySelector("script")).toBeNull();
  });

  it("smlDetailLinksFeatures", async () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    const root = await show(renderSml(m, 1));
    const refs = m.sml.get(1)!.smf_id_refs;
    expect(refs.length).toBeGreaterThan(0);
    const links = root.querySelector(".feature-links")!;
    expect(hrefs(links, "#/smf/")).toEqual(refs.map((id) => `#/smf/${id}`));
  });

  it("smlPseudoSpectraCalls", async () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    await show(renderSml(m, 1));
    const avg = callsOn(".ps-average");
    expect(avg).toHaveLength(1);
    expect(callsOn(".ps-assay")).toHaveLength(m.assays.length);
    expect(avg[0][1].some((t) => (t as Partial<Plotly.PlotData>).error_y !== undefined)).toBe(true);
    // the assay bars and SV plot are drawn as well
    expect(callsOn(".assay-abundance")).toHaveLength(1);
    expect(callsOn(".sv-abundance")).toHaveLength(1);
  });

  it("smallMultiplesOnePlotPerAssayTitledByName", async () => {
    const m = synth({ ...msn(), assayName: (k) => (k === 1 ? XSS : `A${k + 1}`) });
    const root = await show(renderSml(m, 1));
    expect(callsOn(".ps-assay")).toHaveLength(3);
    const titles = Array.from(root.querySelectorAll(".ps-panel figcaption")).map((c) => c.textContent);
    expect(titles).toEqual(["A1", XSS, "A3"]);
    expect(document.querySelectorAll("img").length).toBe(0);
    // shared m/z axis
    const ranges = callsOn(".ps-assay").map(([, , layout]) => JSON.stringify(layout.xaxis?.range));
    expect(new Set(ranges).size).toBe(1);
    expect(JSON.stringify(callsOn(".ps-average")[0][2].xaxis?.range)).toBe(ranges[0]);
  });

  it("manyAssaysUseSelector", async () => {
    const n = 20;
    const m = synth({
      assays: n,
      smls: [{ id: 1, refs: [1, 2] }],
      smfs: [
        { id: 1, mz: 100, abundance: Array.from({ length: n }, (_, k) => k + 1) },
        { id: 2, mz: 200, abundance: Array.from({ length: n }, (_, k) => (k === 4 ? null : 1)) },
      ],
    });
    const root = await show(renderSml(m, 1));
    expect(root.querySelectorAll(".ps-assay")).toHaveLength(1);
    expect(callsOn(".ps-assay")).toHaveLength(1);
    const sel = root.querySelector<HTMLSelectElement>("select.ps-assay-select")!;
    expect(sel.options).toHaveLength(n);
    expect(root.querySelector(".ps-panel figcaption")!.textContent).toBe("A1");

    change(sel, "4");
    expect(callsOn(".ps-assay")).toHaveLength(2);
    expect(xs(lastOn(root.querySelector(".ps-assay")!)![1])).toEqual([100]);
    expect(root.querySelector(".ps-panel figcaption")!.textContent).toBe("A5");

    root.querySelector<HTMLButtonElement>("button.ps-next")!.click();
    expect(sel.value).toBe("5");
    expect(root.querySelector(".ps-panel figcaption")!.textContent).toBe("A6");
    root.querySelector<HTMLButtonElement>("button.ps-prev")!.click();
    root.querySelector<HTMLButtonElement>("button.ps-prev")!.click();
    expect(sel.value).toBe("3");
    // the average panel is not re-plotted by the assay selector
    expect(callsOn(".ps-average")).toHaveLength(1);
  });

  it("emptyAssayAnnotated", async () => {
    const m = synth({
      assays: 3,
      smls: [{ id: 1, refs: [1, 2] }],
      smfs: [
        { id: 1, mz: 100, abundance: [1, null, 3] },
        { id: 2, mz: 200, abundance: [2, null, "NaN" as unknown as number] },
      ],
    });
    const root = await show(renderSml(m, 1));
    const gds = Array.from(root.querySelectorAll(".ps-assay"));
    const notes = (gd: Element) => ((lastOn(gd)![2].annotations ?? []) as Array<Partial<Plotly.Annotations>>).map((a) => a.text);
    expect(notes(gds[1])).toEqual(["no abundance in this assay"]);
    const empty = lastOn(gds[1])![2];
    expect(empty.yaxis?.showticklabels).toBe(false);
    const ann = (empty.annotations as Array<Partial<Plotly.Annotations>>)[0];
    expect([ann.xref, ann.yref, ann.x, ann.y, ann.showarrow]).toEqual(["paper", "paper", 0.5, 0.5, false]);
    for (const k of [0, 2]) {
      expect(notes(gds[k])).toEqual([]);
      expect(lastOn(gds[k])![2].yaxis?.showticklabels).not.toBe(false);
    }
  });

  it("manyAssaysStartAtFirstNonEmpty", async () => {
    const n = 15;
    const m = synth({
      assays: n,
      smls: [
        { id: 1, refs: [1] },
        { id: 2, refs: [2] },
      ],
      smfs: [
        { id: 1, mz: 100, abundance: Array.from({ length: n }, (_, k) => (k < 3 ? null : 5)) },
        { id: 2, mz: 200, abundance: Array.from({ length: n }, () => null) },
      ],
    });
    let root = await show(renderSml(m, 1));
    let sel = root.querySelector<HTMLSelectElement>("select.ps-assay-select")!;
    expect(sel.value).toBe("3");
    expect(root.querySelector(".ps-panel figcaption")!.textContent).toBe("A4");
    expect(xs(lastOn(root.querySelector(".ps-assay")!)![1])).toEqual([100]);
    expect(root.querySelector<HTMLButtonElement>("button.ps-prev")!.disabled).toBe(false);
    root.querySelector<HTMLButtonElement>("button.ps-prev")!.click();
    expect(sel.value).toBe("2");
    change(sel, "0");
    expect(root.querySelector<HTMLButtonElement>("button.ps-prev")!.disabled).toBe(true);
    // no assay has a stick: falls back to the first assay
    root = await show(renderSml(m, 2));
    sel = root.querySelector<HTMLSelectElement>("select.ps-assay-select")!;
    expect(sel.value).toBe("0");
  });

  it("levelSelectorShownForMsn", async () => {
    const root = await show(renderSml(synth(msn()), 1));
    const sel = root.querySelector<HTMLSelectElement>("select.level-pair")!;
    expect(sel).not.toBeNull();
    expect(Array.from(sel.options).map((o) => o.textContent)).toEqual(["MS1 → MS2", "MS2 → MS3"]);
    const avg = root.querySelector(".ps-average")!;
    expect(xs(lastOn(avg)![1]).sort()).toEqual([200, 300]);
    const before = calls().length;

    change(sel, "1");
    expect(calls().length).toBeGreaterThan(before);
    expect(xs(lastOn(avg)![1])).toEqual([120]);
    const shapes = (lastOn(avg)![2].shapes ?? []) as Array<{ x0: number }>;
    expect(shapes.map((s) => s.x0).sort()).toEqual([200, 300]);
    for (const gd of root.querySelectorAll(".ps-assay")) expect(xs(lastOn(gd)![1])).toEqual([120]);
    // the MS1 feature is now listed as excluded, with its level
    expect(root.querySelector(".ps-excluded")!.textContent).toContain("other MS level (MS1)");
  });

  it("singlePairCaption", async () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    const root = await show(renderSml(m, 1));
    expect(root.querySelector("select.level-pair")).toBeNull();
    expect(root.querySelector(".level-caption")!.textContent).toBe("precursor: MS1, fragments: MS2");
    const shapes = (callsOn(".ps-average")[0][2].shapes ?? []) as Array<{ x0: number }>;
    expect(shapes.map((s) => s.x0)).toEqual([m.smf.get(1)!.exp_mass_to_charge]);
    const label = (call: Call) => ((call[2].shapes ?? []) as Array<Partial<Plotly.Shape>>)[0].label!.text;
    expect(label(callsOn(".ps-average")[0])).toBe("precursor m/z 650.6432");
    expect(label(callsOn(".ps-assay")[0])).toBe("prec. 650.6432");
  });

  it("togglesReplotOnlyAffectedPlots", async () => {
    const root = await show(renderSml(synth(msn()), 1));
    const avg = root.querySelector(".ps-average")!;
    const count = (gd: Element) => calls().filter(([g]) => g === gd).length;
    const assays = Array.from(root.querySelectorAll(".ps-assay"));
    const bars = root.querySelector(".assay-abundance")!;
    expect(lastOn(avg)![1].some((t) => (t as Partial<Plotly.PlotData>).name === "mean ± SD")).toBe(true);

    change(root.querySelector<HTMLSelectElement>("select.ps-stat")!, "median-range");
    expect(count(avg)).toBe(2);
    expect(lastOn(avg)![1].some((t) => (t as Partial<Plotly.PlotData>).name === "median, min–max")).toBe(true);
    for (const gd of assays) expect(count(gd)).toBe(1);

    change(root.querySelector<HTMLSelectElement>("select.ps-scale")!, "normalised");
    expect(count(avg)).toBe(3);
    for (const gd of assays) expect(count(gd)).toBe(2);
    const ys = (lastOn(assays[0])![1][1] as Partial<Plotly.PlotData>).y as number[];
    expect(Math.max(...ys)).toBe(100);
    expect(count(bars)).toBe(1);
  });

  it("excludedFeaturesListed", async () => {
    const m = synth({
      assays: 2,
      smls: [{ id: 1, refs: [1, 2, 3, 99, 4] }],
      smfs: [
        { id: 1, mz: 500, levels: ["1"], abundance: [1, 2] },
        { id: 2, mz: 300, levels: ["2"], abundance: [3, 4] },
        { id: 3, mz: null, levels: ["2"], abundance: [3, 4] },
        { id: 4, mz: 250, levels: ["2"], abundance: [null, null] },
      ],
    });
    const root = await show(renderSml(m, 1));
    const items = Array.from(root.querySelectorAll(".ps-excluded li")).map((li) => li.textContent);
    expect(items).toEqual(["SMF 3: no m/z", "SMF 99: row not in file", "SMF 4: no abundance in any assay"]);
    expect(hrefs(root.querySelector(".ps-excluded")!, "#/smf/")).toEqual(["#/smf/3", "#/smf/4"]);
  });

  it("smlWithoutFeatures", async () => {
    const m = synth({ assays: 2, svs: [[1], [2]], smls: [{ id: 1, refs: [] }] });
    // rendering and plotting must not throw
    const root = await show(renderSml(m, 1));
    expect(root.querySelector(".pseudo-spectra")!.textContent).toContain("No linked features");
    expect(callsOn(".assay-abundance")).toHaveLength(1);
    expect(callsOn(".sv-abundance")).toHaveLength(1);
    expect(callsOn(".ps-average")).toHaveLength(0);
  });

  it("svTableListsFunction", async () => {
    const data = synthData({ assays: 2, svs: [[1], [2]], smls: [{ id: 1, refs: [] }] });
    (data.mztab!.metadata.study_variable[0] as Record<string, unknown>).variation_function = { cv_label: "MS", cv_accession: "MS:1002885", name: "standard error", value: null };
    const root = await show(renderSml(buildModel(data), 1));
    const rows = Array.from(root.querySelectorAll("table.sv-table tbody tr")).map((tr) => Array.from(tr.children).map((c) => c.textContent));
    expect(rows).toEqual([
      ["SV1", "10", "0.1", "standard error"],
      ["SV2", "11", "0.1", "CV (default)"],
    ]);
    expect(hrefs(root.querySelector("table.sv-table")!, "#/mtd/")).toEqual(["#/mtd/study_variable/1", "#/mtd/study_variable/2"]);
  });

  it("abundanceWarningBanner", async () => {
    const m = synth({ assays: 3, smls: [{ id: 1, refs: [], abundance: [1] }] });
    expect(m.abundanceWarnings.has("sml:1")).toBe(true);
    const root = await show(renderSml(m, 1));
    const banner = root.querySelector('[role="status"].abundance-warning')!;
    expect(banner.textContent).toContain(m.abundanceWarnings.get("sml:1")!);
  });

  it("xssInSmlFields", async () => {
    const data = synthData({ assays: 1, smls: [{ id: 1, refs: [] }] });
    const row = data.mztab!.smallMoleculeSummary[0] as Record<string, unknown>;
    row.chemical_name = [XSS];
    row.uri = ["javascript:alert(1)"];
    row.opt = [{ identifier: XSS, param: null, value: XSS }];
    const root = await show(renderSml(buildModel(data), 1));
    expect(document.querySelectorAll("img").length).toBe(0);
    expect(root.textContent).toContain(XSS);
    expect(root.querySelector('a[href^="javascript"]')).toBeNull();
  });

  it("nullListItemsKeepTheirPosition", async () => {
    // #381: a "null" between bars is a missing value at its position
    const data = synthData({ assays: 1, smls: [{ id: 1, refs: [] }] });
    const row = data.mztab!.smallMoleculeSummary[0] as Record<string, unknown>;
    row.database_identifier = ["HMDB:HMDB0000001", "LM:LMFA01"];
    row.chemical_name = [null, "Palmitic acid"];
    row.uri = ["https://example.org/a", null];
    row.theoretical_neutral_mass = [256.24, null];
    const root = await show(renderSml(buildModel(data), 1));
    const field = (label: string) =>
      Array.from(root.querySelectorAll("dl.fields dt")).find((dt) => dt.textContent === label)!.nextElementSibling!.textContent;
    expect(field("Name")).toBe("null | Palmitic acid");
    expect(field("URI")).toBe("https://example.org/a | null");
    expect(field("Theo. neutral mass")).toBe("256.24 | null");
  });

  it("plotsDisabledWithoutPlotly", async () => {
    delete win.Plotly;
    const root = await show(renderSml(synth(msn()), 1));
    expect(root.querySelectorAll(".plots-disabled").length).toBeGreaterThan(0);
    expect(root.querySelector(".plots-disabled")!.textContent).toBe(PLOTS_DISABLED);
  });
});

// ---- SMF ---------------------------------------------------------------------------------------

describe("SMF detail", () => {
  it("smfBackLinks", async () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    for (const f of [1, 2]) {
      const root = await show(renderSmf(m, f));
      const parents = m.smlForSmf.get(f)!;
      expect(parents.length).toBeGreaterThan(0);
      expect(hrefs(root.querySelector(".parent-links")!, "#/sml/")).toEqual(parents.map((s) => `#/sml/${s}`));
      expect(hrefs(root.querySelector(".evidence-links")!, "#/sme/")).toEqual(m.smf.get(f)!.sme_id_refs.map((e) => `#/sme/${e}`));
    }
  });

  it("smfContextHighlightsFeature", async () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    const root = await show(renderSmf(m, 3));
    expect(callsOn(".assay-abundance")).toHaveLength(1);
    const ctx = callsOn(".ps-context");
    expect(ctx).toHaveLength(1);
    const highlighted = ctx[0][1].filter((t) => (t as Partial<Plotly.PlotData>).name === "this feature");
    expect(highlighted.length).toBeGreaterThan(0);
    expect(xs(highlighted)).toEqual([m.smf.get(3)!.exp_mass_to_charge]);
    // other sticks are not highlighted
    expect(xs(ctx[0][1].filter((t) => (t as Partial<Plotly.PlotData>).name !== "this feature")).sort()).toEqual([252.2677, 282.2788]);
    expect(root.querySelector("select.parent-sml")).toBeNull();
  });

  it("smfParentSelector", async () => {
    const m = synth({
      assays: 2,
      smls: [
        { id: 1, refs: [1, 2] },
        { id: 2, refs: [2, 3] },
      ],
      smfs: [
        { id: 1, mz: 100, abundance: [1, 2] },
        { id: 2, mz: 200, abundance: [3, 4] },
        { id: 3, mz: 300, abundance: [5, 6] },
      ],
    });
    const root = await show(renderSmf(m, 2));
    const sel = root.querySelector<HTMLSelectElement>("select.parent-sml")!;
    expect(Array.from(sel.options).map((o) => o.value)).toEqual(["1", "2"]);
    const gd = root.querySelector(".ps-context")!;
    expect(xs(lastOn(gd)![1]).sort()).toEqual([100, 200]);
    change(sel, "2");
    expect(xs(lastOn(gd)![1]).sort()).toEqual([200, 300]);
  });

  it("smfOnlyFileHasNoContext", async () => {
    const m = buildModel(loadFixture("smf-only-2.1.json"));
    const id = [...m.smf.keys()][0];
    const root = await show(renderSmf(m, id));
    expect(root.querySelector(".pseudo-spectra")).toBeNull();
    expect(root.querySelector(".parent-links a")).toBeNull();
    expect(callsOn(".assay-abundance")).toHaveLength(1);
  });

  it("smfWarningBanner", async () => {
    const m = synth({ assays: 3, smfs: [{ id: 1, mz: 100, abundance: [1] }] });
    const root = await show(renderSmf(m, 1));
    expect(root.querySelector('[role="status"].abundance-warning')!.textContent).toContain(m.abundanceWarnings.get("smf:1")!);
  });
});

// ---- SME ---------------------------------------------------------------------------------------

describe("SME detail", () => {
  const sme = (extra: Record<string, unknown> = {}) =>
    synth({
      assays: 1,
      smfs: [{ id: 7, mz: 500.001, abundance: [1] }],
      smes: [
        {
          sme_id: 5,
          chemical_name: "thing",
          exp_mass_to_charge: 500.001,
          theoretical_mass_to_charge: 500.0,
          spectra_ref: [{ ms_run: 1, reference: "scan=42" }],
          ms_level: { cv_label: "MS", cv_accession: "MS:1000511", name: "ms level", value: "2" },
          rank: 1,
          id_confidence_measure: [0.9, 0.5],
          ...extra,
        },
      ],
      meta: { id_confidence_measure: [{ id: 1, cv_label: "MS", cv_accession: "MS:1002890", name: "fragmentation score", value: null }] },
    });

  it("smeDeltaPpm", async () => {
    const m = sme();
    m.smf.get(7)!.sme_id_refs.push(5);
    m.smfForSme.set(5, [7]);
    const root = await show(renderSme(m, 5));
    expect(root.querySelector(".delta-ppm")!.textContent).toBe("2.00");
    const refs = root.querySelector(".spectra-refs")!;
    expect(hrefs(refs, "#/mtd/")).toEqual(["#/mtd/ms_run/1"]);
    expect(refs.textContent).toContain("scan=42");
    expect(refs.textContent).toContain("mzspec:PXD000001:run1");
    expect(hrefs(root.querySelector(".feature-back-links")!, "#/smf/")).toEqual(["#/smf/7"]);
  });

  it("smeNoStructureWithoutSmilesOrInchi", async () => {
    const root = await show(renderSme(sme({ smiles: "null", inchi: "null" }), 5));
    expect(root.querySelector("section.structure")).toBeNull();
  });

  it("smeStructure", async () => {
    const root = await show(renderSme(sme({ smiles: "CCO" }), 5));
    expect(root.querySelectorAll("figure.structure")).toHaveLength(1);
    const panel = root.querySelector("section.detail-sme")!;
    const kids = Array.from(panel.children);
    expect(kids.findIndex((k) => k.matches("section.structure"))).toBe(kids.findIndex((k) => k.matches("dl.fields")) + 1);
  });

  it("smeConfidenceLabels", async () => {
    const root = await show(renderSme(sme(), 5));
    const labels = Array.from(root.querySelectorAll("dt")).map((d) => d.textContent);
    expect(labels).toContain("fragmentation score");
    expect(labels).toContain("confidence[2]");
    expect(root.textContent).toContain("No features link to this evidence.");
  });

  it("smeXss", async () => {
    const root = await show(renderSme(sme({ chemical_name: XSS, uri: "javascript:alert(1)", spectra_ref: [{ ms_run: 1, reference: XSS }] }), 5));
    expect(document.querySelectorAll("img").length).toBe(0);
    expect(root.querySelector('a[href^="javascript"]')).toBeNull();
    expect(root.textContent).toContain(XSS);
  });
});

// ---- navigation --------------------------------------------------------------------------------

describe("detail navigation", () => {
  const register = () => setDetailRenderers({ sml: renderSml, smf: renderSmf, sme: renderSme });
  const crumbs = () => Array.from(document.querySelectorAll(".breadcrumbs .crumb")).map((c) => c.textContent);
  const go = (hash: string) => {
    history.replaceState(null, "", hash);
    window.dispatchEvent(new HashChangeEvent("hashchange"));
  };
  function mount(data: ReportData): void {
    history.replaceState(null, "", "#/overview");
    const root = document.createElement("div");
    document.body.replaceChildren(root);
    mountApp(root, data);
  }

  it("breadcrumbTrail", () => {
    register();
    const data = loadFixture("lipidomics-2.1.json");
    mount(data);
    go("#/sml/1");
    expect(crumbs()).toEqual(["SML 1"]);
    document.querySelector<HTMLElement>('.detail-body .feature-links a[href="#/smf/2"]')!.click();
    expect(location.hash).toBe("#/smf/2");
    document.querySelector<HTMLElement>('.detail-body .evidence-links a[href="#/sme/2"]')!.click();
    expect(location.hash).toBe("#/sme/2");
    expect(crumbs()).toEqual(["SML 1", "SMF 2", "SME 2"]);
    expect(document.querySelector(".breadcrumbs")!.textContent).toBe("SML 1 › SMF 2 › SME 2");
  });

  it("stickClickOpensSmfOnTrail", async () => {
    register();
    mount(loadFixture("lipidomics-2.1.json"));
    go("#/sml/1");
    await flush();
    const gd = document.querySelector<HTMLElement>(".ps-average")!;
    const cbs = handlers.get(gd) ?? [];
    expect(cbs.length).toBeGreaterThan(0);
    for (const cb of cbs) cb({ points: [{ customdata: 3 }, { customdata: 3 }] });
    expect(location.hash).toBe("#/smf/3");
    expect(crumbs()).toEqual(["SML 1", "SMF 3"]);
  });
});
