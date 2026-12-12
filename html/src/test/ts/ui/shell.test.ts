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
import type { MessageJson, ReportData } from "../../../main/ts/data/model";
import { resetBridge } from "../../../main/ts/embed";
import { link } from "../../../main/ts/ui/dom";
import { mountApp, resetDetailRenderers, setDetailRenderers } from "../../../main/ts/ui/shell";
import { loadFixture } from "../data/fixtures";

const XSS = "<img src=x onerror=alert(1)>";

function mount(data: ReportData, hash = "#/overview"): HTMLElement {
  // "" opens the page without any fragment
  history.replaceState(null, "", hash === "" ? location.pathname + location.search : hash);
  const root = document.createElement("div");
  root.id = "app";
  document.body.replaceChildren(root);
  mountApp(root, data);
  return root;
}

const tab = (view: string) => document.querySelector<HTMLElement>(`[role=tab][data-view="${view}"]`)!;
const go = (hash: string) => {
  history.replaceState(null, "", hash);
  window.dispatchEvent(new HashChangeEvent("hashchange"));
};
const trailKey = (d: ReportData) => `mztab-report-trail:${d.report_info.generated}:${d.report_info.source_file ?? ""}`;
const crumbs = () => Array.from(document.querySelectorAll(".breadcrumbs .crumb")).map((li) => li.textContent);

beforeEach(() => sessionStorage.clear());
afterEach(() => {
  vi.useRealTimers();
  resetDetailRenderers();
  vi.restoreAllMocks();
});

describe("mountApp", () => {
  it("xssThroughTable", () => {
    const data = loadFixture("lipidomics-2.1.json");
    data.mztab!.smallMoleculeSummary[0]["chemical_name"] = [XSS];
    mount(data, "#/sml/1");
    expect(document.querySelectorAll("img").length).toBe(0);
    const cells = Array.from(document.querySelectorAll("tbody td")).map((td) => td.textContent);
    expect(cells).toContain(XSS);
  });

  it("xssThroughMessagesAndTitle", () => {
    const data = loadFixture("lipidomics-2.1.json");
    data.messages = [{ code: XSS, category: XSS, message_type: "error", message: XSS, line_number: 3 }];
    (data.mztab!.metadata as Record<string, unknown>)["title"] = XSS;
    mount(data, "#/messages");
    expect(document.querySelectorAll("img").length).toBe(0);
    expect(document.querySelector("header")!.textContent).toContain(XSS);
  });

  it("messagesOnly", () => {
    const messages: MessageJson[] = [
      { code: "1001", category: "format", message_type: "error", message: "bad line", line_number: 7 },
      { code: "2002", category: "logical", message_type: "warn", message: "odd value", line_number: null },
      { code: "3003", category: "format", message_type: "info", message: "fyi" },
    ];
    const data: ReportData = {
      report_info: { jmztabm_version: "2.1.0", generated: "2026-12-08T08:00:00Z", source_file: null, mztab_version: null, plotly: "INLINE" },
      mztab: null,
      messages,
    };
    mount(data, "#/overview");
    for (const v of ["overview", "metadata", "sml", "smf", "sme"]) expect(tab(v).getAttribute("aria-disabled")).toBe("true");
    expect(tab("messages").getAttribute("aria-disabled")).toBe("false");
    expect(tab("messages").getAttribute("aria-selected")).toBe("true");
    expect(document.querySelector(".banner-error")!.textContent).toBe("No model: the file has structural errors");
    const rows = Array.from(document.querySelectorAll("main tbody tr"));
    expect(rows).toHaveLength(3);
    expect(Array.from(rows[0].children).map((c) => c.textContent)).toEqual(["error", "1001", "format", "bad line", "", "", "7"]);
    expect(Array.from(rows[1].children).map((c) => c.textContent)).toEqual(["warn", "2002", "logical", "odd value", "", "", ""]);
    expect(document.querySelector("header")!.textContent).toContain("1 error");
    expect(document.querySelector<HTMLInputElement>("header input[type=search]")!.disabled).toBe(true);
    // a disabled section cannot be routed to
    go("#/sml/1");
    expect(tab("messages").getAttribute("aria-selected")).toBe("true");
  });

  it("smfOnlyTabs", () => {
    const data = loadFixture("smf-only-2.1.json");
    data.mztab!.smallMoleculeSummary = [];
    mount(data);
    expect(tab("sml").getAttribute("aria-disabled")).toBe("true");
    expect(tab("sml").textContent).toContain("—");
    expect(tab("smf").getAttribute("aria-disabled")).toBe("false");
    expect(tab("sme").getAttribute("aria-disabled")).toBe("true");
    expect(tab("overview").getAttribute("aria-disabled")).toBe("false");
    expect(document.querySelector(".banner-error")).toBeNull();
  });

  it("headerShowsVersionAndCounts", () => {
    mount(loadFixture("lipidomics-2.1.json"));
    const header = document.querySelector("header")!.textContent!;
    expect(header).toContain("mzTab-M 2.0.0-M");
    expect(header).toContain("1 SML");
    expect(header).toContain("4 SMF");
    expect(header).toContain("4 SME");
    expect(document.querySelector('[role=tablist]')).not.toBeNull();
  });

  it("routingSelectsRow", () => {
    mount(loadFixture("lipidomics-2.1.json"));
    expect(tab("overview").getAttribute("aria-selected")).toBe("true");
    go("#/smf/1");
    expect(tab("smf").getAttribute("aria-selected")).toBe("true");
    expect(tab("overview").getAttribute("aria-selected")).toBe("false");
    expect(document.querySelector('tr[data-id="1"]')!.classList.contains("selected")).toBe(true);
    expect(document.querySelector(".detail-body")!.textContent).toContain("SMF 1");
  });

  it("tabClickNavigates", () => {
    mount(loadFixture("lipidomics-2.1.json"));
    tab("sme").click();
    expect(location.hash).toBe("#/sme");
    expect(tab("sme").getAttribute("aria-selected")).toBe("true");
    expect(document.querySelectorAll("main tbody tr")).toHaveLength(4);
  });

  it("disabledTabClickDoesNothing", () => {
    const data = loadFixture("smf-only-2.1.json");
    data.mztab!.smallMoleculeSummary = [];
    mount(data);
    tab("sml").click();
    expect(tab("overview").getAttribute("aria-selected")).toBe("true");
  });

  it("rowClickSelectsAndShowsDetail", () => {
    mount(loadFixture("lipidomics-2.1.json"), "#/smf");
    document.querySelector<HTMLElement>('tr[data-id="3"]')!.click();
    expect(location.hash).toBe("#/smf/3");
    expect(document.querySelector('tr[data-id="3"]')!.classList.contains("selected")).toBe(true);
    expect(document.querySelector(".detail-body")!.textContent).toContain("SMF 3");
    expect(crumbs()).toEqual(["SMF 3"]);
  });

  it("optColumnsSelectable", () => {
    mount(loadFixture("lipidomics-2.1.json"), "#/sml");
    const head = () => document.querySelector("main thead")!.textContent!;
    expect(head()).not.toContain("opt_global_lipid_category");
    expect(document.querySelector("main tbody")!.textContent).not.toContain("Sphingolipids");
    const box = document.querySelector<HTMLInputElement>('.column-chooser input[data-col="opt:global_lipid_category"]')!;
    expect(box).not.toBeNull();
    expect(box.checked).toBe(false);
    box.click();
    expect(head()).toContain("opt_global_lipid_category");
    expect(document.querySelector("main tbody")!.textContent).toContain("Sphingolipids");
  });

  it("defaultColumns", () => {
    mount(loadFixture("lipidomics-2.1.json"), "#/sme");
    const head = Array.from(document.querySelectorAll("main thead tr:first-child th")).map((th) => th.textContent);
    expect(head).toEqual(["ID", "Name", "Exp. m/z", "Theo. m/z", "Δppm", "Adduct", "Rank", "ms_run"]);
    const row = Array.from(document.querySelector('main tr[data-id="1"]')!.children).map((td) => td.textContent);
    // (650.6432 - 650.6446) / 650.6446 * 1e6 = -2.15
    expect(row).toEqual(["1", "LacCer d18:1/12:0", "650.6432", "650.6446", "-2.15", "[M+H]1+", "1", "ms_run[1]"]);
  });

  it("abundanceHeatStrip", () => {
    const data = loadFixture("svgroup-2.1.json");
    mount(data, "#/sml");
    const spans = Array.from(document.querySelectorAll<HTMLElement>("main tbody .heat-strip span"));
    const nAssays = (data.mztab!.metadata.assay as unknown[]).length;
    expect(spans.length).toBe(nAssays);
    expect(spans[0].getAttribute("title")).toMatch(/^assay\[1\]: /);
  });

  it("heatStripMarksMissingValuesNeutral", () => {
    const data = loadFixture("lipidomics-2.1.json");
    const assays = (data.mztab!.metadata.assay as unknown[]).length;
    data.mztab!.smallMoleculeFeature[0].abundance_assay = Array.from({ length: assays }, () => "NaN" as unknown as number);
    mount(data, "#/smf");
    const span = document.querySelector<HTMLElement>('main tr[data-id="1"] .heat-strip span')!;
    expect(span.classList.contains("heat-na")).toBe(true);
    expect(span.getAttribute("title")).toBe("assay[1]: NaN");
  });

  it("breadcrumbsPushOnDetailLinkAndResetOnTab", () => {
    setDetailRenderers({
      sml: (_m, id) => link({ view: "smf", id: 2 }, `to SMF 2 from ${id}`),
      smf: (_m, id) => link({ view: "sme", id: 2 }, `to SME 2 from ${id}`),
    });
    mount(loadFixture("lipidomics-2.1.json"), "#/sml/1");
    expect(crumbs()).toEqual(["SML 1"]);
    document.querySelector<HTMLElement>(".detail-body a")!.click();
    expect(location.hash).toBe("#/smf/2");
    expect(crumbs()).toEqual(["SML 1", "SMF 2"]);
    document.querySelector<HTMLElement>(".detail-body a")!.click();
    expect(crumbs()).toEqual(["SML 1", "SMF 2", "SME 2"]);
    expect(document.querySelector(".breadcrumbs")!.textContent).toBe("SML 1 › SMF 2 › SME 2");
    expect(JSON.parse(sessionStorage.getItem(trailKey(loadFixture("lipidomics-2.1.json")))!)).toHaveLength(3);
    // a breadcrumb moves back along the trail
    document.querySelectorAll<HTMLElement>(".breadcrumbs a")[0].click();
    expect(location.hash).toBe("#/sml/1");
    expect(crumbs()).toEqual(["SML 1"]);
    // a direct hash change to a row not on the trail resets it
    go("#/sme/3");
    expect(crumbs()).toEqual(["SME 3"]);
    tab("smf").click();
    expect(crumbs()).toEqual([]);
  });

  it("trailSurvivesReload", () => {
    setDetailRenderers({ sml: () => link({ view: "smf", id: 2 }, "to SMF 2") });
    mount(loadFixture("lipidomics-2.1.json"), "#/sml/1");
    document.querySelector<HTMLElement>(".detail-body a")!.click();
    mount(loadFixture("lipidomics-2.1.json"), "#/smf/2");
    expect(crumbs()).toEqual(["SML 1", "SMF 2"]);
  });

  it("rendererErrorIsShownNotThrown", () => {
    const err = vi.spyOn(console, "error").mockImplementation(() => {});
    setDetailRenderers({
      smf: () => {
        throw new Error("boom");
      },
    });
    mount(loadFixture("lipidomics-2.1.json"), "#/smf/1");
    expect(document.querySelector(".detail-body")!.textContent).toContain("boom");
    expect(err).toHaveBeenCalled();
  });

  it("searchGroupsHitsAndNavigates", () => {
    vi.useFakeTimers();
    mount(loadFixture("lipidomics-2.1.json"));
    const input = document.querySelector<HTMLInputElement>("header input[type=search]")!;
    input.value = "lacCer";
    input.dispatchEvent(new Event("input"));
    expect(document.querySelectorAll("[role=option]")).toHaveLength(0);
    vi.advanceTimersByTime(200);
    const groups = Array.from(document.querySelectorAll(".search-results [role=group]")).map((g) => g.getAttribute("aria-label"));
    expect(groups).toEqual(["Evidence"]);
    const options = document.querySelectorAll<HTMLElement>("[role=option]");
    expect(options.length).toBeGreaterThan(0);
    expect(input.getAttribute("aria-expanded")).toBe("true");
    input.dispatchEvent(new KeyboardEvent("keydown", { key: "ArrowDown" }));
    expect(input.getAttribute("aria-activedescendant")).toBe(options[0].id);
    input.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter" }));
    expect(location.hash).toMatch(/^#\/sme\/\d+$/);
    expect(tab("sme").getAttribute("aria-selected")).toBe("true");
    expect(crumbs()).toHaveLength(1);
    expect(input.getAttribute("aria-expanded")).toBe("false");
  });

  it("searchGroupOrderAndMetadataHit", () => {
    vi.useFakeTimers();
    mount(loadFixture("lipidomics-2.1.json"));
    const input = document.querySelector<HTMLInputElement>("header input[type=search]")!;
    input.value = "1";
    input.dispatchEvent(new Event("input"));
    vi.advanceTimersByTime(200);
    const groups = Array.from(document.querySelectorAll(".search-results [role=group]")).map((g) => g.getAttribute("aria-label"));
    const order = ["Summary", "Features", "Evidence", "Metadata"];
    expect(groups).toEqual(order.filter((g) => groups.includes(g)));
    expect(groups).toContain("Summary");
    expect(groups).toContain("Metadata");
    const meta = document.querySelector<HTMLElement>('.search-results [role=group][aria-label="Metadata"] [role=option]')!;
    meta.click();
    expect(location.hash).toMatch(/^#\/mtd\/[a-z_]+\/\d+$/);
    expect(tab("metadata").getAttribute("aria-selected")).toBe("true");
  });
  it("firstOpenWithoutHashRendersOverview", () => {
    mount(loadFixture("lipidomics-2.1.json"), "");
    expect(location.hash).toBe("#/overview");
    expect(document.querySelector("main")!.childElementCount).toBeGreaterThan(0);
    expect(tab("overview").getAttribute("aria-selected")).toBe("true");
    expect(tab("overview").getAttribute("tabindex")).toBe("0");
  });

  it("refusedHistoryUpdateDoesNotBreakMount", () => {
    history.replaceState(null, "", location.pathname + location.search);
    vi.spyOn(history, "replaceState").mockImplementation(() => {
      throw new DOMException("refused", "SecurityError");
    });
    const root = document.createElement("div");
    document.body.replaceChildren(root);
    expect(() => mountApp(root, loadFixture("lipidomics-2.1.json"))).not.toThrow();
    expect(tab("overview").getAttribute("aria-selected")).toBe("true");
    expect(document.querySelector("main")!.childElementCount).toBeGreaterThan(0);
  });

  it("firstOpenWithoutHashMessagesOnly", () => {
    const data: ReportData = {
      report_info: { jmztabm_version: "2.1.0", generated: "2026-12-08T08:00:00Z", source_file: "broken.mztab", mztab_version: null, plotly: "INLINE" },
      mztab: null,
      messages: [{ code: "1001", category: "format", message_type: "error", message: "bad line", line_number: 7 }],
    };
    mount(data, "");
    expect(location.hash).toBe("#/messages");
    expect(tab("messages").getAttribute("aria-selected")).toBe("true");
    expect(tab("messages").getAttribute("tabindex")).toBe("0");
    expect(document.querySelectorAll("main tbody tr")).toHaveLength(1);
  });

  it("rowEnterKeepsKeyboardFocus", () => {
    mount(loadFixture("lipidomics-2.1.json"), "#/smf");
    const tr = document.querySelector<HTMLElement>('main tr[data-id="3"]')!;
    tr.focus();
    tr.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true, cancelable: true }));
    expect(location.hash).toBe("#/smf/3");
    expect(document.activeElement).toBe(tr);
    expect(tr.classList.contains("selected")).toBe(true);
  });

  it("unknownRowIdAddsNoCrumb", () => {
    const data = loadFixture("lipidomics-2.1.json");
    mount(data, "#/sml/1");
    expect(crumbs()).toEqual(["SML 1"]);
    go("#/sml/999");
    expect(document.querySelector(".detail-body")!.textContent).toContain("SML 999 is not in this file");
    expect(crumbs()).toEqual(["SML 1"]);
    expect(document.querySelector('.breadcrumbs [aria-current="page"]')).toBeNull();
    expect(sessionStorage.getItem(trailKey(data))).not.toContain("999");
  });

  it("trailIsScopedPerReport", () => {
    setDetailRenderers({ sml: () => link({ view: "smf", id: 2 }, "to SMF 2") });
    const a = loadFixture("lipidomics-2.1.json");
    mount(a, "#/sml/1");
    document.querySelector<HTMLElement>(".detail-body a")!.click();
    expect(crumbs()).toEqual(["SML 1", "SMF 2"]);
    const b = loadFixture("lipidomics-2.1.json");
    b.report_info.source_file = "other.mztab";
    mount(b, "#/smf/2");
    expect(crumbs()).toEqual(["SMF 2"]);
    expect(JSON.parse(sessionStorage.getItem(trailKey(a))!)).toHaveLength(2);
  });

  it("remountClearsAPendingSearch", () => {
    vi.useFakeTimers();
    mount(loadFixture("lipidomics-2.1.json"));
    const input = document.querySelector<HTMLInputElement>("header input[type=search]")!;
    input.value = "cer";
    input.dispatchEvent(new Event("input"));
    expect(vi.getTimerCount()).toBe(1);
    mount(loadFixture("lipidomics-2.1.json"));
    expect(vi.getTimerCount()).toBe(0);
  });
});

describe("route bridge", () => {
  const msg = (hash: string) => ({ source: "mztab-m-report", version: 1, type: "route", hash });
  const frame = () => {
    const post = vi.fn();
    Object.defineProperty(window, "parent", { value: { postMessage: post }, configurable: true });
    return post;
  };
  afterEach(() => {
    Object.defineProperty(window, "parent", { value: window, configurable: true });
    resetBridge();
  });
  /** The host's opt-in to version 2, sent by the (mocked) parent window. */
  const optIn = (source: unknown = window.parent) => {
    const e = new Event("message");
    Object.defineProperty(e, "data", { value: { source: "mztab-m-host", version: 2, type: "bridge" } });
    Object.defineProperty(e, "source", { value: source });
    window.dispatchEvent(e);
  };
  const v2 = (hash: string) => ({ ...msg(hash), version: 2 });

  it("postsTheInitialRoute", () => {
    const post = frame();
    mount(loadFixture("lipidomics-2.1.json"), "#/smf/1");
    expect(post).toHaveBeenCalledTimes(1);
    expect(post).toHaveBeenLastCalledWith(msg("#/smf/1"), "*");
  });

  it("postsOnceAfterAnInAppNavigation", () => {
    const post = frame();
    mount(loadFixture("lipidomics-2.1.json"), "#/overview");
    post.mockClear();
    tab("sme").click();
    // jsdom does not always fire the hashchange a real navigation causes
    window.dispatchEvent(new HashChangeEvent("hashchange"));
    expect(post).toHaveBeenCalledTimes(1);
    expect(post.mock.calls[0][0]).toEqual(msg("#/sme"));
  });

  it("postsAfterAHashChange", () => {
    const post = frame();
    mount(loadFixture("lipidomics-2.1.json"), "#/smf/1");
    go("#/sme/1");
    expect(post).toHaveBeenLastCalledWith(msg("#/sme/1"), "*");
  });

  it("postsTheNormalisedHash", () => {
    const post = frame();
    // smf-only-2.1.json has no SME rows, so #/sme/1 is rewritten to the overview
    mount(loadFixture("smf-only-2.1.json"), "#/sme/1");
    expect(location.hash).toBe("#/overview");
    expect(post).toHaveBeenLastCalledWith(msg("#/overview"), "*");
  });

  it("version2PostsTheCurrentRouteOnTheOptIn", () => {
    const post = frame();
    mount(loadFixture("lipidomics-2.1.json"), "#/smf/1");
    post.mockClear();
    optIn();
    expect(post).toHaveBeenCalledTimes(1);
    expect(post).toHaveBeenLastCalledWith(v2("#/smf/1"), "*");
  });

  it("version2NavigatesWithoutAddingHistoryEntries", () => {
    const post = frame();
    mount(loadFixture("lipidomics-2.1.json"), "#/overview");
    optIn();
    const entries = history.length;
    tab("sme").click();
    window.dispatchEvent(new HashChangeEvent("hashchange"));
    expect(location.hash).toBe("#/sme");
    document.querySelector<HTMLElement>("tbody tr")!.click();
    expect(location.hash).toMatch(/^#\/sme\/\d+$/);
    expect(history.length).toBe(entries);
    expect(post).toHaveBeenLastCalledWith(v2(location.hash), "*");
  });

  it("version1StillAddsHistoryEntries", () => {
    frame();
    mount(loadFixture("lipidomics-2.1.json"), "#/overview");
    const entries = history.length;
    tab("sme").click();
    expect(location.hash).toBe("#/sme");
    expect(history.length).toBe(entries + 1);
  });

  it("version2RoutesOtherInReportLinksThroughTheReport", () => {
    frame();
    mount(loadFixture("lipidomics-2.1.json"), "#/overview");
    optIn();
    const a = link({ view: "metadata" }, "metadata");
    document.querySelector("header")!.appendChild(a);
    const click = new MouseEvent("click", { bubbles: true, cancelable: true, button: 0 });
    a.dispatchEvent(click);
    expect(click.defaultPrevented).toBe(true);
    expect(location.hash).toBe("#/metadata");
  });

  it("ignoresAnOptInFromAnotherWindow", () => {
    const post = frame();
    mount(loadFixture("lipidomics-2.1.json"), "#/overview");
    post.mockClear();
    optIn({});
    tab("sme").click();
    window.dispatchEvent(new HashChangeEvent("hashchange"));
    expect(post).toHaveBeenLastCalledWith(msg("#/sme"), "*");
  });

  it("postsNothingUnframed", () => {
    const spy = vi.spyOn(window, "postMessage");
    mount(loadFixture("lipidomics-2.1.json"), "#/smf/1");
    go("#/sme/1");
    expect(spy).not.toHaveBeenCalled();
  });
});
