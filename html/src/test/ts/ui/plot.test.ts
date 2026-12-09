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
import { PLOTS_DISABLED, isDark, plot } from "../../../main/ts/ui/plot";

type Handler = (ev: unknown) => void;
type Win = { Plotly?: unknown; matchMedia?: unknown };
const win = window as unknown as Win;

let handlers: Array<[string, Handler]>;
let react: ReturnType<typeof vi.fn>;
let purge: ReturnType<typeof vi.fn>;

/** A Plotly stub whose react() adds an `.on` method to the plot element, as Plotly does. */
function stubPlotly(): void {
  handlers = [];
  react = vi.fn((gd: HTMLElement & { on?: unknown }) => {
    gd.on ??= (event: string, cb: Handler) => handlers.push([event, cb]);
    return Promise.resolve(gd);
  });
  purge = vi.fn();
  win.Plotly = { react, purge };
}

function attached(): HTMLElement {
  const c = document.createElement("div");
  document.body.replaceChildren(c);
  return c;
}

const click = (points: unknown[]) => {
  for (const [event, cb] of handlers) if (event === "plotly_click") cb({ points });
};

beforeEach(() => {
  delete win.Plotly;
  delete win.matchMedia;
});
afterEach(() => {
  delete win.Plotly;
  delete win.matchMedia;
  vi.restoreAllMocks();
});

describe("plot", () => {
  it("disabledWithoutPlotly", () => {
    const c = attached();
    plot(c, [{ type: "box", y: [1] }], {});
    expect(c.textContent).toBe(PLOTS_DISABLED);
    expect(PLOTS_DISABLED).toBe("Plots are disabled in this report");
  });

  it("reactWithThemedLayoutAndConfig", () => {
    stubPlotly();
    const c = attached();
    const data: Plotly.Data[] = [{ type: "box", y: [1, 2] }];
    plot(c, data, { showlegend: false, yaxis: { title: { text: "log10" } } });
    expect(react).toHaveBeenCalledTimes(1);
    const [gd, d, layout, config] = react.mock.calls[0];
    expect(gd).toBe(c);
    expect(d).toBe(data);
    expect(layout.hovermode).toBe("closest");
    expect(layout.showlegend).toBe(false);
    expect(layout.paper_bgcolor).toBe("rgba(0,0,0,0)");
    expect(layout.plot_bgcolor).toBe("rgba(0,0,0,0)");
    expect(layout.font.color).toBe("#1d2129");
    // caller axis settings are merged with the themed grid colour, not replacing it
    expect(layout.yaxis.title.text).toBe("log10");
    expect(layout.yaxis.gridcolor).toBe("#d5d9e0");
    expect(layout.xaxis.gridcolor).toBe("#d5d9e0");
    expect(config).toEqual({ responsive: true, displaylogo: false });
  });

  it("callerLayoutWins", () => {
    stubPlotly();
    plot(attached(), [], { hovermode: "x" });
    expect(react.mock.calls[0][2].hovermode).toBe("x");
  });

  it("darkTheme", () => {
    stubPlotly();
    win.matchMedia = vi.fn((q: string) => ({ matches: q === "(prefers-color-scheme: dark)" }));
    plot(attached(), [], {});
    const layout = react.mock.calls[0][2];
    expect(layout.font.color).toBe("#e6e8ec");
    expect(layout.yaxis.gridcolor).toBe("#353a45");
  });

  it("themesEveryAxis", () => {
    stubPlotly();
    plot(attached(), [], { xaxis2: { title: { text: "m/z" } }, yaxis3: { range: [0, 1] }, grid: { rows: 1, columns: 3 } } as Partial<Plotly.Layout>);
    const layout = react.mock.calls[0][2];
    for (const k of ["xaxis", "yaxis", "xaxis2", "yaxis3"]) {
      expect(layout[k].gridcolor, k).toBe("#d5d9e0");
      expect(layout[k].zerolinecolor, k).toBe("#d5d9e0");
    }
    expect(layout.xaxis2.title.text).toBe("m/z");
    expect(layout.yaxis3.range).toEqual([0, 1]);
    // keys that only look like axes are left alone
    expect(layout.grid).toEqual({ rows: 1, columns: 3 });
  });

  it("purgesDetachedPlots", () => {
    stubPlotly();
    const gone = attached();
    plot(gone, [], {});
    const kept = document.createElement("div");
    document.body.replaceChildren(kept);
    plot(kept, [], {});
    // gone was detached by replaceChildren: purged at the start of the next plot() call
    // (the module-level set may also hold detached containers of earlier tests)
    const calls = (gd: HTMLElement) => purge.mock.calls.filter((c) => c[0] === gd).length;
    expect(calls(gone)).toBe(1);
    const before = purge.mock.calls.length;
    const next = document.createElement("div");
    document.body.append(next);
    plot(next, [], {});
    // kept is still connected; gone is no longer tracked
    expect(purge.mock.calls.length).toBe(before);
    expect(calls(kept)).toBe(0);
    expect(calls(gone)).toBe(1);
  });

  it("detachedContainerPlotsAfterAttach", async () => {
    stubPlotly();
    const c = document.createElement("div");
    plot(c, [], {});
    expect(react).not.toHaveBeenCalled();
    document.body.replaceChildren(c);
    await Promise.resolve();
    expect(react).toHaveBeenCalledTimes(1);
  });

  it("clickCallsOnceWithFirstFiniteCustomdata", () => {
    stubPlotly();
    const onClick = vi.fn();
    plot(attached(), [], {}, onClick);
    click([{ customdata: "x" }, { customdata: NaN }, { customdata: 40 }, { customdata: 40 }, { customdata: 41 }]);
    expect(onClick).toHaveBeenCalledTimes(1);
    expect(onClick).toHaveBeenCalledWith(40);
    click([{ customdata: undefined }, { customdata: Infinity }]);
    expect(onClick).toHaveBeenCalledTimes(1);
  });

  it("noClickHandlerWithoutCallback", () => {
    stubPlotly();
    plot(attached(), [], {});
    expect(handlers.filter(([e]) => e === "plotly_click")).toHaveLength(0);
  });

  it("replotDoesNotDuplicateClickHandler", () => {
    stubPlotly();
    const c = attached();
    const first = vi.fn();
    const second = vi.fn();
    plot(c, [], {}, first);
    plot(c, [], {}, second);
    click([{ customdata: 7 }]);
    expect(first).not.toHaveBeenCalled();
    expect(second).toHaveBeenCalledTimes(1);
    expect(second).toHaveBeenCalledWith(7);
  });

  it("layoutHeightPinsContainerHeight", () => {
    stubPlotly();
    // the height Plotly sees when it draws: set before drawing, so autosize after a window resize measures it
    const seen: string[] = [];
    react.mockImplementation((gd: HTMLElement) => {
      seen.push(gd.style.height);
      return Promise.resolve(gd);
    });
    const c = attached();
    plot(c, [{ type: "bar", y: [1] }], { height: 260 });
    expect(c.style.height).toBe("260px");
    plot(c, [{ type: "bar", y: [1] }], { height: 200 });
    expect(c.style.height).toBe("200px");
    expect(seen).toEqual(["260px", "200px"]);
  });

  it("noLayoutHeightLeavesContainerHeight", () => {
    stubPlotly();
    const c = attached();
    plot(c, [{ type: "bar", y: [1] }], {});
    expect(c.style.height).toBe("");
    plot(c, [{ type: "bar", y: [1] }], { height: Number.NaN });
    expect(c.style.height).toBe("");
  });

  it("disabledPathSetsNoHeight", () => {
    const c = attached();
    plot(c, [{ type: "bar", y: [1] }], { height: 260 });
    expect(c.textContent).toBe(PLOTS_DISABLED);
    expect(c.style.height).toBe("");
  });
});

describe("host theme", () => {
  const root = document.documentElement;
  const media = (dark: boolean) => {
    win.matchMedia = () => ({ matches: dark });
  };
  afterEach(() => {
    root.style.removeProperty("color-scheme");
    root.style.removeProperty("--fg");
    root.style.removeProperty("--border");
  });

  it("isDarkHonoursColorSchemeLightOverMedia", () => {
    media(true);
    root.style.setProperty("color-scheme", "light");
    expect(isDark()).toBe(false);
    root.style.setProperty("color-scheme", "only light");
    expect(isDark()).toBe(false);
  });

  it("isDarkHonoursColorSchemeDarkOverMedia", () => {
    media(false);
    root.style.setProperty("color-scheme", "dark");
    expect(isDark()).toBe(true);
    root.style.setProperty("color-scheme", "only dark");
    expect(isDark()).toBe(true);
  });

  it("isDarkFallsBackToMediaForLightDark", () => {
    root.style.setProperty("color-scheme", "light dark");
    media(true);
    expect(isDark()).toBe(true);
    media(false);
    expect(isDark()).toBe(false);
  });

  it("layoutUsesOverriddenFgAndBorder", () => {
    stubPlotly();
    root.style.setProperty("--fg", " #112233 ");
    root.style.setProperty("--border", "#445566");
    plot(attached(), [], { yaxis: {} });
    const layout = react.mock.calls[0][2];
    expect(layout.font.color).toBe("#112233");
    expect(layout.xaxis.gridcolor).toBe("#445566");
    expect(layout.yaxis.zerolinecolor).toBe("#445566");
    expect(layout.yaxis.linecolor).toBe("#445566");
  });

  it("layoutFallsBackToConstantsForTheScheme", () => {
    stubPlotly();
    media(true);
    plot(attached(), [], {});
    expect(react.mock.calls[0][2].font.color).toBe("#e6e8ec");
    expect(react.mock.calls[0][2].xaxis.gridcolor).toBe("#353a45");
  });
});
