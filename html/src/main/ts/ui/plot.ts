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

/*
 * The only place that calls Plotly. Data must come from the builders in plots/traces.ts, which
 * escape every file string; layouts passed here hold constant strings only.
 */
import { el } from "./dom";

export const PLOTS_DISABLED = "Plots are disabled in this report";

interface PlotlyApi {
  react(gd: HTMLElement, data: Plotly.Data[], layout: Partial<Plotly.Layout>, config: Partial<Plotly.Config>): unknown;
}
type ClickEvent = { points?: Array<{ customdata?: unknown }> };
type PlotElement = HTMLElement & { on?: (event: string, cb: (ev: ClickEvent) => void) => void };

const TRANSPARENT = "rgba(0,0,0,0)";
/** Matches --fg and --border in style.css. */
const THEME = {
  light: { font: "#1d2129", grid: "#d5d9e0" },
  dark: { font: "#e6e8ec", grid: "#353a45" },
};

/** The current click callback per plot element; the Plotly listener is attached once. */
const clickTargets = new WeakMap<HTMLElement, (id: number) => void>();
const listening = new WeakSet<HTMLElement>();

function plotly(): PlotlyApi | undefined {
  const p = (window as unknown as { Plotly?: PlotlyApi }).Plotly;
  return p && typeof p.react === "function" ? p : undefined;
}

function isDark(): boolean {
  return typeof window.matchMedia === "function" && window.matchMedia("(prefers-color-scheme: dark)").matches;
}

function themed(layout: Partial<Plotly.Layout>): Partial<Plotly.Layout> {
  const t = isDark() ? THEME.dark : THEME.light;
  const axis = (a: Partial<Plotly.LayoutAxis> | undefined) => ({ gridcolor: t.grid, zerolinecolor: t.grid, linecolor: t.grid, ...a });
  return {
    hovermode: "closest",
    paper_bgcolor: TRANSPARENT,
    plot_bgcolor: TRANSPARENT,
    ...layout,
    font: { color: t.font, ...layout.font },
    xaxis: axis(layout.xaxis),
    yaxis: axis(layout.yaxis),
  };
}

function firstSmfId(ev: ClickEvent): number | undefined {
  for (const p of ev?.points ?? []) {
    if (typeof p?.customdata === "number" && Number.isFinite(p.customdata)) return p.customdata;
  }
  return undefined;
}

function listen(gd: PlotElement): void {
  if (listening.has(gd) || typeof gd.on !== "function") return;
  listening.add(gd);
  gd.on("plotly_click", (ev) => {
    const cb = clickTargets.get(gd);
    const id = firstSmfId(ev);
    // several traces carry the same SMF id at one point: report the click once
    if (cb && id !== undefined) cb(id);
  });
}

/**
 * Draws (or redraws) a plot into the container. Without Plotly (mode NONE, or the CDN copy did
 * not load) the container shows a short notice instead. A container that is not in the document
 * yet is plotted once the current task has attached it, so Plotly can measure its size.
 * onClickSmf receives the SMF id carried as `customdata` by the clicked point.
 */
export function plot(container: HTMLElement, data: Plotly.Data[], layout: Partial<Plotly.Layout>, onClickSmf?: (id: number) => void): void {
  const api = plotly();
  if (!api) {
    container.replaceChildren(el("p", { class: "plots-disabled" }, PLOTS_DISABLED));
    return;
  }
  if (onClickSmf) clickTargets.set(container, onClickSmf);
  else clickTargets.delete(container);
  const draw = () => {
    const result = api.react(container, data, themed(layout), { responsive: true, displaylogo: false });
    const gd = container as PlotElement;
    if (!onClickSmf) return;
    if (typeof gd.on === "function") listen(gd);
    else if (result && typeof (result as Promise<unknown>).then === "function") void (result as Promise<unknown>).then(() => listen(gd));
  };
  if (container.isConnected) draw();
  else queueMicrotask(draw);
}
