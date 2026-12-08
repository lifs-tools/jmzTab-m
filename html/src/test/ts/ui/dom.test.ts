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
import { el, extLink, fmtNum, link, safeHref } from "../../../main/ts/ui/dom";

describe("dom", () => {
  it("elNeverParsesMarkup", () => {
    const payload = "<img src=x onerror=alert(1)>";
    const td = el("td", {}, payload);
    expect(td.querySelector("img")).toBeNull();
    expect(td.textContent).toBe(payload);
  });

  it("elSetsAttributesAndSkipsNull", () => {
    const a = el("div", { class: "x", "data-id": "3" }, "a", null, el("span", {}, "b"));
    expect(a.getAttribute("class")).toBe("x");
    expect(a.getAttribute("data-id")).toBe("3");
    expect(a.textContent).toBe("ab");
    expect(a.childNodes.length).toBe(2);
  });

  it("safeHref", () => {
    expect(safeHref("https://x.org/a")).toBe("https://x.org/a");
    expect(safeHref("http://x")).toBe("http://x");
    expect(safeHref("  HTTPS://x.org  ")).toBe("HTTPS://x.org");
    expect(safeHref("javascript:alert(1)")).toBeNull();
    expect(safeHref(" JAVASCRIPT:alert(1)")).toBeNull();
    expect(safeHref("java\tscript:alert(1)")).toBeNull();
    expect(safeHref("file:///C:/a.mzML")).toBeNull();
    expect(safeHref("data:text/html,x")).toBeNull();
    expect(safeHref("relative/path")).toBeNull();
    expect(safeHref("")).toBeNull();
    expect(safeHref(null)).toBeNull();
    expect(safeHref(undefined)).toBeNull();
  });

  it("extLinkOnlyLinksHttp", () => {
    const a = extLink("https://x.org/a", "X");
    expect(a.tagName).toBe("A");
    expect(a.getAttribute("href")).toBe("https://x.org/a");
    expect(a.getAttribute("target")).toBe("_blank");
    expect(a.getAttribute("rel")).toBe("noopener noreferrer");
    expect(a.textContent).toBe("X");
    const s = extLink("javascript:alert(1)");
    expect(s.tagName).toBe("SPAN");
    expect(s.hasAttribute("href")).toBe(false);
    expect(s.textContent).toBe("javascript:alert(1)");
  });

  it("linkUsesFormatHash", () => {
    const a = link({ view: "smf", id: 40 }, "SMF 40");
    expect(a.getAttribute("href")).toBe("#/smf/40");
    expect(a.textContent).toBe("SMF 40");
    expect(link({ view: "metadata", element: "assay", index: 3 }, "a").getAttribute("href")).toBe("#/mtd/assay/3");
  });

  it("fmtNum", () => {
    expect(fmtNum(null)).toBe("null");
    expect(fmtNum(NaN)).toBe("NaN");
    expect(fmtNum(Infinity)).toBe("INF");
    expect(fmtNum(-Infinity)).toBe("-INF");
    expect(fmtNum(650.6432)).toBe("650.6432");
    expect(fmtNum(-2.1517, 2)).toBe("-2.15");
    expect(fmtNum(NaN, 2)).toBe("NaN");
  });
});
