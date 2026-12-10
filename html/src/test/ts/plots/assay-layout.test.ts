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
import { BASE_HEIGHT, MAX_TICKS, MAX_TICK_CHARS, ROTATED_FROM, assayAbundanceLayout, shortenLabel } from "../../../main/ts/plots/assay-layout";

const names = (n: number, len: number) => Array.from({ length: n }, (_, i) => `${i}`.padStart(len, "x"));

describe("assayAbundanceLayout", () => {
  it("legendAboveThePlotNotOverTheTickLabels", () => {
    const l = assayAbundanceLayout(names(40, 10), true);
    expect(l.showlegend).toBe(true);
    expect(l.legend).toMatchObject({ orientation: "h", y: 1.02, yanchor: "bottom", x: 0, xanchor: "left" });
    expect(l.xaxis?.automargin).toBe(true);
  });

  it("noLegendForOneStudyVariable", () => {
    expect(assayAbundanceLayout(["a"], false).showlegend).toBe(false);
  });

  it("shortNamesKeepPlotlysTicks", () => {
    const x = assayAbundanceLayout(names(5, MAX_TICK_CHARS), true).xaxis!;
    expect(x.type).toBe("category");
    expect(x.tickmode).toBeUndefined();
    expect(x.tickvals).toBeUndefined();
    expect(x.ticktext).toBeUndefined();
  });

  it("longNamesShortenedInTicksOnly", () => {
    const cats = ["short", "a".repeat(40)];
    const x = assayAbundanceLayout(cats, true).xaxis!;
    expect(x.tickmode).toBe("array");
    expect(x.tickvals).toEqual(cats);
    expect(x.ticktext).toEqual(["short", `${"a".repeat(12)}…${"a".repeat(11)}`]);
  });

  it("manyLongNamesLabelEveryKth", () => {
    const cats = names(3 * MAX_TICKS + 1, 30);
    const x = assayAbundanceLayout(cats, true).xaxis!;
    const vals = x.tickvals as string[];
    expect(vals.length).toBeLessThanOrEqual(MAX_TICKS);
    expect(vals[0]).toBe(cats[0]);
    expect(vals[1]).toBe(cats[4]);
    expect((x.ticktext as string[]).length).toBe(vals.length);
  });

  it("fewAssaysKeepTheBaseHeight", () => {
    expect(assayAbundanceLayout(names(ROTATED_FROM - 1, 40), true).height).toBe(BASE_HEIGHT);
  });

  it("uprightLabelsAddTheirLengthToTheHeight", () => {
    expect(assayAbundanceLayout(names(ROTATED_FROM, 10), true).height).toBe(BASE_HEIGHT + 10 * 7);
    // shortened labels need only the room of MAX_TICK_CHARS
    expect(assayAbundanceLayout(names(200, 60), true).height).toBe(BASE_HEIGHT + MAX_TICK_CHARS * 7);
  });
});

describe("shortenLabel", () => {
  it("keepsALabelThatFits", () => {
    expect(shortenLabel("abc", 3)).toBe("abc");
  });

  it("replacesTheMiddleSoTheDistinctEndStays", () => {
    expect(shortenLabel("abcdef", 4)).toBe("ab…f");
    expect(shortenLabel("LipidCompass_sample_export_assay_17")).toBe("LipidCompass…rt_assay_17");
  });

  it("neverCutsAnEntity", () => {
    // "a&amp;b" is the escaped "a&b": three visible characters
    expect(shortenLabel("a&amp;b", 3)).toBe("a&amp;b");
    expect(shortenLabel("a&amp;bcd&lt;", 4)).toBe("a&amp;…&lt;");
  });

  it("neverSplitsASurrogatePair", () => {
    expect(shortenLabel("😀😀😀😀", 3)).toBe("😀…😀");
  });
});
