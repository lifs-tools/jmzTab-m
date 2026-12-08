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
import SmilesDrawer from "smiles-drawer";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { smilesList, structureFigure, structurePart } from "../../../main/ts/ui/structure";

const NOTE = "Structure could not be drawn from this SMILES.";

// jsdom has no canvas; SmilesDrawer then estimates text sizes. Stubbing getContext only silences
// jsdom's "not implemented" log noise and makes that fallback explicit.
beforeEach(() => {
  vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(null);
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe("smilesList", () => {
  it("keeps trimmed, present strings in order", () => {
    expect(smilesList(["CCO", null, "null", "", " c1ccccc1 "])).toEqual(["CCO", "c1ccccc1"]);
  });
  it("handles scalars", () => {
    expect(smilesList("CCO")).toEqual(["CCO"]);
    expect(smilesList("null")).toEqual([]);
    expect(smilesList(null)).toEqual([]);
    expect(smilesList(42)).toEqual([]);
  });
});

describe("structureFigure", () => {
  it("draws one svg without caption", () => {
    const f = structureFigure("CCO", null);
    expect(f.tagName).toBe("FIGURE");
    expect(f.classList.contains("structure")).toBe(true);
    expect(f.querySelectorAll("svg").length).toBe(1);
    expect(f.querySelector("figcaption")).toBeNull();
  });
  it("adds a caption", () => {
    expect(structureFigure("c1ccccc1", "1 of 2").querySelector("figcaption")?.textContent).toBe("1 of 2");
  });
  it.each(["C((C", "<script>alert(1)</script>", "<img src=x onerror=alert(1)>"])("notes failure for %s", (s) => {
    let n!: HTMLElement;
    expect(() => (n = structureFigure(s, null))).not.toThrow();
    expect(n.tagName).toBe("P");
    expect(n.classList.contains("structure-error")).toBe(true);
    expect(n.textContent).toBe(NOTE);
    expect(n.querySelector("script,img")).toBeNull();
  });
  it("notes failure when draw throws", () => {
    const proto = Object.getPrototypeOf(new SmilesDrawer.SvgDrawer({}));
    vi.spyOn(proto, "draw").mockImplementation(() => {
      throw new Error("boom");
    });
    const n = structureFigure("CCO", null);
    expect(n.classList.contains("structure-error")).toBe(true);
    expect(n.textContent).toBe(NOTE);
  });
  it("gives each figure its own molecule and unique ids", () => {
    const a = structureFigure("CCCCCCCCCCCCCCCCCCCCCCCC(=O)O", null);
    const b = structureFigure("c1ccccc1", null);
    const ids = [...a.querySelectorAll("[id]"), ...b.querySelectorAll("[id]")].map((e) => e.id);
    expect(new Set(ids).size).toBe(ids.length);
    expect(a.innerHTML).not.toBe(b.innerHTML);
  });
  it("thickens bonds so a shrunken long chain keeps visible lines", () => {
    // user-unit width x (320 px / viewBox width) is the on-screen line width in CSS px
    const px = (smiles: string) => {
      const svg = structureFigure(smiles, null).querySelector("svg")!;
      const vbw = Number(svg.getAttribute("viewBox")!.split(/\s+/)[2]);
      const sw = Number(svg.querySelector("line[stroke-width]")!.getAttribute("stroke-width"));
      return (sw * Math.min(320, vbw)) / vbw;
    };
    expect(px("CCCCCCCCCCCCCCCCCCCCCCCC(=O)N[C@@H](CO)[C@H](O)/C=C/CCCCCCCCCCCCC")).toBeGreaterThanOrEqual(1);
  });
  it("tightens the viewBox to the drawing, not a square", () => {
    const vb = (smiles: string) => {
      const svg = structureFigure(smiles, null).querySelector("svg")!;
      expect(svg.hasAttribute("width")).toBe(false);
      expect(svg.hasAttribute("height")).toBe(false);
      const [, , w, h] = svg.getAttribute("viewBox")!.split(/\s+/).map(Number);
      expect(w).toBeGreaterThan(0);
      expect(h).toBeGreaterThan(0);
      return w / h;
    };
    // a linear chain is much wider than tall; the library would have made the box square
    expect(vb("CCCCCCCCCCCCCCCC")).toBeGreaterThan(2);
    expect(vb("c1ccccc1")).toBeLessThan(1.5);
  });
});

describe("structurePart", () => {
  it("captions several figures", () => {
    const p = structurePart(["CCO", "c1ccccc1"], null)!;
    expect(p.querySelector("h3")?.textContent).toBe("Structure");
    expect(p.classList.contains("structure")).toBe(true);
    const caps = [...p.querySelectorAll("figure.structure")].map((f) => f.querySelector("figcaption")?.textContent);
    expect(caps).toEqual(["1 of 2", "2 of 2"]);
  });
  it("counts only present SMILES", () => {
    const p = structurePart(["CCO", null, "null", "c1ccccc1"], null)!;
    expect(p.querySelectorAll("figure.structure").length).toBe(2);
    expect([...p.querySelectorAll("figcaption")].map((c) => c.textContent)).toEqual(["1 of 2", "2 of 2"]);
  });
  it("hints when only an InChI is present", () => {
    const p = structurePart("null", "InChI=1S/CH4/h1H4")!;
    expect(p.querySelector("p.hint")?.textContent).toBe("No SMILES to draw; the InChI is shown above as text.");
    expect(p.querySelector("figure")).toBeNull();
  });
  it("is null with neither", () => {
    expect(structurePart(null, "null")).toBeNull();
  });
});

describe("theme", () => {
  const themeFor = (dark: boolean) => {
    vi.stubGlobal("matchMedia", () => ({ matches: dark }));
    const proto = Object.getPrototypeOf(new SmilesDrawer.SvgDrawer({}));
    const spy = vi.spyOn(proto, "draw");
    structureFigure("CCO", null);
    return spy.mock.calls[0][2];
  };
  it("uses dark when preferred", () => expect(themeFor(true)).toBe("dark"));
  it("uses light otherwise", () => expect(themeFor(false)).toBe("light"));
});
