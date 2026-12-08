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
import { PLOTS_DISABLED, plot } from "../../../main/ts/ui/plot";

type Handler = (ev: unknown) => void;
type Win = { Plotly?: unknown; matchMedia?: unknown };
const win = window as unknown as Win;

let handlers: Array<[string, Handler]>;
let react: ReturnType<typeof vi.fn>;

/** A Plotly stub whose react() adds an `.on` method to the plot element, as Plotly does. */
function stubPlotly(): void {
  handlers = [];
  react = vi.fn((gd: HTMLElement & { on?: unknown }) => {
    gd.on ??= (event: string, cb: Handler) => handlers.push([event, cb]);
    return Promise.resolve(gd);
  });
  win.Plotly = { react };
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
});
