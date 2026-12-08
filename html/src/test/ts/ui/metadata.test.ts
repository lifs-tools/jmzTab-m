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
import { afterEach, describe, expect, it, vi } from "vitest";
import { buildModel, type ReportData } from "../../../main/ts/data/model";
import { cvParam } from "../../../main/ts/ui/cv";
import { renderMetadata, resetMetadataCards } from "../../../main/ts/ui/metadata";
import { mountApp, resetDetailRenderers, setDetailRenderers } from "../../../main/ts/ui/shell";
import { loadFixture } from "../data/fixtures";

const CARD_TITLES = ["Study", "Samples & design", "MS runs & instruments", "Processing", "Quantification", "Identification", "CVs, colunits & custom"];
const XSS = "<img src=x onerror=alert(1)>";

function render(data: ReportData, element?: string, index?: number): HTMLElement {
  const root = document.createElement("div");
  root.appendChild(renderMetadata(buildModel(data), element, index));
  document.body.replaceChildren(root);
  return root;
}

const cards = (root: HTMLElement) => Array.from(root.querySelectorAll<HTMLElement>(".metadata > .card"));
const card = (root: HTMLElement, title: string) => cards(root).find((c) => c.querySelector("h2")!.textContent === title)!;

/** minimal-2.0 without any optional metadata list (Review Focus 4, ruling R13). */
function minimalWithoutOptionalLists(): ReportData {
  const data = loadFixture("minimal-2.0.json");
  const meta = data.mztab!.metadata as Record<string, unknown>;
  for (const k of [
    "contact",
    "publication",
    "instrument",
    "uri",
    "external_study_uri",
    "sample_processing",
    "database",
    "software",
    "derivatization_agent",
    "study_variable_group",
    "custom",
    "id_confidence_measure",
    "colunit-small_molecule",
    "colunit-small_molecule_feature",
    "colunit-small_molecule_evidence",
  ]) {
    delete meta[k];
  }
  return data;
}

afterEach(() => {
  // a replaced view's queued toggles are ignored, so none can leak into the next test
  document.body.replaceChildren();
  resetMetadataCards();
  resetDetailRenderers();
  vi.restoreAllMocks();
});

describe("renderMetadata", () => {
  it("cardOrderAndTitles", () => {
    const root = render(loadFixture("lipidomics-2.1.json"));
    expect(cards(root).map((c) => c.querySelector("h2")!.textContent)).toEqual(CARD_TITLES);
  });

  it("cardsCollapseToTheirTitleWithTheFirstOpen", () => {
    const root = render(loadFixture("lipidomics-2.1.json"));
    const all = cards(root);
    expect(all.map((c) => c.tagName)).toEqual(CARD_TITLES.map(() => "DETAILS"));
    // the title is the summary, so a collapsed card shows only its title
    expect(all.map((c) => c.querySelector(":scope > summary > h2")?.textContent)).toEqual(CARD_TITLES);
    expect(all.map((c) => (c as HTMLDetailsElement).open)).toEqual(CARD_TITLES.map((_, k) => k === 0));
  });

  it("anchorOpensItsCard", () => {
    const root = render(loadFixture("lipidomics-2.1.json"), "ms_run", 1);
    const target = root.querySelector<HTMLElement>("#mtd-ms_run-1")!;
    expect(target.closest<HTMLDetailsElement>("details.card")!.open).toBe(true);
    expect((card(root, "Study") as HTMLDetailsElement).open).toBe(true);
    expect((card(root, "Processing") as HTMLDetailsElement).open).toBe(false);
  });

  it("cardOpenStateKeptAcrossRenders", () => {
    let root = render(loadFixture("lipidomics-2.1.json"));
    const study = card(root, "Study") as HTMLDetailsElement;
    const quant = card(root, "Quantification") as HTMLDetailsElement;
    study.open = false;
    study.dispatchEvent(new Event("toggle"));
    quant.open = true;
    quant.dispatchEvent(new Event("toggle"));
    root = render(loadFixture("lipidomics-2.1.json"), "assay", 1);
    expect((card(root, "Study") as HTMLDetailsElement).open).toBe(false);
    expect((card(root, "Quantification") as HTMLDetailsElement).open).toBe(true);
    // the routed element's card opens even though it was never opened by hand
    expect((card(root, "Samples & design") as HTMLDetailsElement).open).toBe(true);
    resetMetadataCards();
    root = render(loadFixture("lipidomics-2.1.json"));
    expect(cards(root).map((c) => (c as HTMLDetailsElement).open)).toEqual(CARD_TITLES.map((_, k) => k === 0));
  });

  it("toggleOfAReplacedViewIsIgnored", async () => {
    const old = card(render(loadFixture("lipidomics-2.1.json")), "Processing") as HTMLDetailsElement;
    render(loadFixture("lipidomics-2.1.json"));
    old.open = true;
    old.dispatchEvent(new Event("toggle"));
    await new Promise((r) => setTimeout(r));
    expect((card(render(loadFixture("lipidomics-2.1.json")), "Processing") as HTMLDetailsElement).open).toBe(false);
  });

  it("printShowsEveryCardThenRestores", async () => {
    let root = render(loadFixture("lipidomics-2.1.json"));
    window.dispatchEvent(new Event("beforeprint"));
    expect(cards(root).every((c) => (c as HTMLDetailsElement).open)).toBe(true);
    // the page keeps running during a print preview, so the opening toggles fire before afterprint
    await new Promise((r) => setTimeout(r, 10));
    window.dispatchEvent(new Event("afterprint"));
    expect(cards(root).map((c) => (c as HTMLDetailsElement).open)).toEqual(CARD_TITLES.map((_, k) => k === 0));
    // the real toggle events of both changes fire later and must not be remembered as the reader's
    await new Promise((r) => setTimeout(r, 10));
    root = render(loadFixture("lipidomics-2.1.json"));
    expect(cards(root).map((c) => (c as HTMLDetailsElement).open)).toEqual(CARD_TITLES.map((_, k) => k === 0));
  });

  it("minimalMetadataRenders", () => {
    // the removed instruments leave ms_run instrument_ref unresolved, which the model logs
    const warn = vi.spyOn(console, "warn").mockImplementation(() => undefined);
    let root!: HTMLElement;
    expect(() => (root = render(minimalWithoutOptionalLists()))).not.toThrow();
    expect(warn).toHaveBeenCalled();
    expect(cards(root).map((c) => c.querySelector("h2")!.textContent)).toEqual(CARD_TITLES);
    for (const title of ["Processing", "Identification"]) {
      const c = card(root, title);
      expect(c.querySelector("p.empty")!.textContent).toBe("not reported");
      expect(c.querySelectorAll(".mtd-item").length).toBe(0);
    }
    // non-empty cards do not say "not reported"
    expect(card(root, "Samples & design").querySelector("p.empty")).toBeNull();
    // the unresolved instrument reference is still a link to its route
    expect(root.querySelector('#mtd-ms_run-1 a[href="#/mtd/instrument/1"]')).not.toBeNull();
  });

  it("refsAreLinks", () => {
    const root = render(loadFixture("lipidomics-2.1.json"));
    const assay = root.querySelector("#mtd-assay-1")!;
    expect(assay.querySelector('a[href="#/mtd/ms_run/1"]')).not.toBeNull();
    expect(assay.querySelector('a[href="#/mtd/sample/1"]')).not.toBeNull();
    expect(root.querySelector('#mtd-study_variable-1 a[href="#/mtd/assay/1"]')).not.toBeNull();
    expect(root.querySelector('#mtd-ms_run-1 a[href="#/mtd/instrument/1"]')).not.toBeNull();
  });

  it("svGroupRefsAreLinks", () => {
    const root = render(loadFixture("svgroup-2.1.json"));
    const group = root.querySelector("#mtd-study_variable_group-1")!;
    expect(group.textContent).toContain("treatment");
    expect(Array.from(group.querySelectorAll("a")).map((a) => a.getAttribute("href")).filter((h) => h!.startsWith("#/"))).toEqual([
      "#/mtd/study_variable/1",
      "#/mtd/study_variable/2",
    ]);
    // the study variables nested in the group are listed as elements in their own right
    expect(root.querySelector("#mtd-study_variable-2")!.textContent).toContain("Treated");
  });

  it("studyVariableListsItsGroups", () => {
    const data = loadFixture("svgroup-2.1.json");
    const groups = data.mztab!.metadata.study_variable_group as unknown as Array<Record<string, unknown>>;
    groups.push({ id: 2, parameter: { id: null, cv_label: "", cv_accession: "", name: "batch", value: null }, study_variable_refs: [1] });
    const root = render(data);
    const groupLinks = (sv: number) =>
      Array.from(root.querySelectorAll(`#mtd-study_variable-${sv} a`))
        .map((a) => a.getAttribute("href"))
        .filter((h) => h!.startsWith("#/mtd/study_variable_group/"));
    expect(groupLinks(1)).toEqual(["#/mtd/study_variable_group/1", "#/mtd/study_variable_group/2"]);
    expect(groupLinks(2)).toEqual(["#/mtd/study_variable_group/1"]);
    expect(root.querySelector("#mtd-study_variable-1")!.textContent).toContain("batch");
  });

  it("cvLinkOnlyForKnownPrefixes", () => {
    const ms = cvParam({ cv_label: "MS", cv_accession: "MS:1000073", name: "ESI", value: null }) as HTMLElement;
    const a = ms.querySelector("a")!;
    expect(a.getAttribute("href")).toBe("https://www.ebi.ac.uk/ols4/search?q=MS%3A1000073");
    expect(a.getAttribute("target")).toBe("_blank");
    expect(a.getAttribute("rel")).toBe("noopener noreferrer");
    expect(a.textContent).toBe("MS:1000073");
    expect(ms.textContent!.indexOf("ESI")).toBeLessThan(ms.textContent!.indexOf("MS:1000073"));

    const foo = cvParam({ cv_label: "FOO", cv_accession: "FOO:1", name: "foo", value: null }) as HTMLElement;
    expect(foo.querySelector("a")).toBeNull();
    expect(foo.textContent).toContain("FOO:1");

    for (const acc of ["CHEBI:85064", "NCBITaxon:9606", "BTO:0000759", "CL:0000182", "DOID:684", "UO:0000031", "PRIDE:0000330", "MSIO:0000148", "STATO:0000252"]) {
      expect((cvParam({ cv_label: "", cv_accession: acc, name: "x", value: null }) as HTMLElement).querySelector("a"), acc).not.toBeNull();
    }
    for (const acc of ["MS:1000073x", "ms:1000073", "MS:", " MS:1", "MS:1 ", "javascript:1"]) {
      expect((cvParam({ cv_label: "", cv_accession: acc, name: "x", value: null }) as HTMLElement).querySelector("a"), acc).toBeNull();
    }
  });

  it("cvParamValueAndUserParam", () => {
    const sw = cvParam({ cv_label: "MS", cv_accession: "MS:1001207", name: "Mascot", value: "2.3" }) as HTMLElement;
    expect(sw.textContent).toContain("Mascot");
    expect(sw.textContent).toContain("2.3");
    const user = cvParam({ cv_label: "", cv_accession: "", name: "MS operator", value: "Florian" }) as HTMLElement;
    expect(user.textContent).toContain("MS operator");
    expect(user.textContent).toContain("Florian");
    expect(user.querySelector("a")).toBeNull();
  });

  it("fileLocationNotLinked", () => {
    const data = loadFixture("lipidomics-2.1.json");
    const location = String(data.mztab!.metadata.ms_run[0].location);
    expect(location.startsWith("file:///")).toBe(true);
    const run = render(data).querySelector("#mtd-ms_run-1")!;
    expect(run.textContent).toContain(location);
    expect(Array.from(run.querySelectorAll("a")).some((a) => a.textContent === location)).toBe(false);
  });

  it("onlyHttpUrisLinked", () => {
    const data = loadFixture("minimal-2.0.json");
    const meta = data.mztab!.metadata as Record<string, unknown>;
    meta["external_study_uri"] = [
      { id: 1, value: "javascript:alert(1)" },
      { id: 2, value: "https://example.org/study" },
    ];
    const root = render(data);
    expect(root.querySelector('#mtd-uri-1 a[href="http://www.ebi.ac.uk/pride/uri/to/experiment"]')).not.toBeNull();
    expect(root.querySelector("#mtd-external_study_uri-1 a")).toBeNull();
    expect(root.querySelector("#mtd-external_study_uri-1")!.textContent).toContain("javascript:alert(1)");
    const a = root.querySelector<HTMLAnchorElement>('#mtd-external_study_uri-2 a[href="https://example.org/study"]')!;
    expect(a.getAttribute("rel")).toBe("noopener noreferrer");
    // ftp:// ms_run locations stay text
    expect(root.querySelector("#mtd-ms_run-1 a[href^='ftp:']")).toBeNull();
  });

  it("anchorByIdHighlightsAndScrolls", async () => {
    const scroll = vi.fn();
    (Element.prototype as unknown as { scrollIntoView: unknown }).scrollIntoView = scroll;
    try {
      const data = loadFixture("minimal-2.0.json");
      // file order differs from id order: the route index is the id, not the position
      data.mztab!.metadata.sample.reverse();
      const root = render(data, "sample", 1);
      const node = root.querySelector<HTMLElement>("#mtd-sample-1")!;
      expect(node.textContent).toContain("Hepatocellular carcinoma samples.");
      expect(node.classList.contains("highlight")).toBe(true);
      expect(node.getAttribute("aria-current")).toBe("true");
      expect(root.querySelectorAll(".highlight").length).toBe(1);
      expect(root.querySelector("#mtd-sample-2")!.hasAttribute("aria-current")).toBe(false);
      await Promise.resolve();
      expect(scroll).toHaveBeenCalledTimes(1);
      expect(scroll.mock.contexts[0]).toBe(node);
    } finally {
      delete (Element.prototype as unknown as { scrollIntoView?: unknown }).scrollIntoView;
    }
  });

  it("anchorWithoutScrollIntoView", async () => {
    const root = render(loadFixture("lipidomics-2.1.json"), "assay", 1);
    await Promise.resolve();
    expect(root.querySelector("#mtd-assay-1")!.classList.contains("highlight")).toBe(true);
  });

  it("elementsWithoutIdUsePosition", () => {
    const root = render(loadFixture("svgroup-2.1.json"), "derivatization_agent", 2);
    const node = root.querySelector("#mtd-derivatization_agent-2")!;
    expect(node.textContent).toContain("N-methyl-N-(trimethylsilyl)trifluoroacetamide");
    expect(node.classList.contains("highlight")).toBe(true);
  });

  it("unknownAnchorSaysNotInFile", () => {
    const root = render(loadFixture("lipidomics-2.1.json"), "assay", 99);
    expect(root.querySelector(".highlight")).toBeNull();
    expect(root.textContent).toContain("assay[99] is not in this file.");
  });

  it("xssThroughMetadata", () => {
    const data = loadFixture("minimal-2.0.json");
    const meta = data.mztab!.metadata as Record<string, unknown>;
    meta["title"] = XSS;
    (meta["contact"] as Array<Record<string, unknown>>)[0]["name"] = XSS;
    (meta["software"] as Array<Record<string, unknown>>)[0]["setting"] = [XSS];
    (meta["cv"] as Array<Record<string, unknown>>)[0]["uri"] = XSS;
    const root = render(data);
    expect(document.querySelectorAll("img").length).toBe(0);
    expect(root.textContent).toContain(XSS);
  });

  it("rendersThroughShellRoute", () => {
    setDetailRenderers({ metadata: renderMetadata });
    history.replaceState(null, "", "#/mtd/ms_run/1");
    const root = document.createElement("div");
    document.body.replaceChildren(root);
    mountApp(root, loadFixture("lipidomics-2.1.json"));
    expect(root.querySelector("main #mtd-ms_run-1.highlight")).not.toBeNull();
  });
});
