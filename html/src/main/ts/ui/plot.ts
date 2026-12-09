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
  purge?(gd: HTMLElement): void;
}
type ClickEvent = { points?: Array<{ customdata?: unknown }> };
type PlotElement = HTMLElement & { on?: (event: string, cb: (ev: ClickEvent) => void) => void };

const TRANSPARENT = "rgba(0,0,0,0)";
/** Fallbacks, matching --fg and --border in style.css; a host theme's own --fg/--border win (see cssVar). */
const THEME = {
  light: { font: "#1d2129", grid: "#d5d9e0" },
  dark: { font: "#e6e8ec", grid: "#353a45" },
};

/** The current click callback per plot element; the Plotly listener is attached once. */
const clickTargets = new WeakMap<HTMLElement, (id: number) => void>();
const listening = new WeakSet<HTMLElement>();
/** Elements Plotly has drawn into; purged once a view change has detached them. */
const plotted = new Set<HTMLElement>();
const AXIS_KEY = /^[xy]axis\d*$/;

function plotly(): PlotlyApi | undefined {
  const p = (window as unknown as { Plotly?: PlotlyApi }).Plotly;
  return p && typeof p.react === "function" ? p : undefined;
}

/** The root's computed property (custom or standard), trimmed; undefined when unset or unreadable. */
function cssVar(name: string): string | undefined {
  try {
    const v = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
    return v === "" ? undefined : v;
  } catch {
    return undefined;
  }
}

/**
 * True for a dark page. A root `color-scheme` of exactly light/dark (optionally with "only") decides, so a
 * host stylesheet forcing a scheme is followed; anything else defers to the OS preference.
 */
export function isDark(): boolean {
  try {
    // "only" may be serialised before or after the scheme, so compare the remaining words
    const cs = cssVar("color-scheme")?.toLowerCase().split(/\s+/).filter((w) => w !== "only");
    if (cs?.length === 1 && cs[0] === "light") return false;
    if (cs?.length === 1 && cs[0] === "dark") return true;
  } catch {
    /* fall through to the media query */
  }
  return typeof window.matchMedia === "function" && window.matchMedia("(prefers-color-scheme: dark)").matches;
}

/** The theme under the caller's layout; every xaxis, xaxis2, …, yaxis, … (small multiples) gets the grid colours. */
function themed(layout: Partial<Plotly.Layout>): Partial<Plotly.Layout> {
  const base = isDark() ? THEME.dark : THEME.light;
  const t = { font: cssVar("--fg") ?? base.font, grid: cssVar("--border") ?? base.grid };
  const out: Record<string, unknown> = {
    hovermode: "closest",
    paper_bgcolor: TRANSPARENT,
    plot_bgcolor: TRANSPARENT,
    ...layout,
    font: { color: t.font, ...layout.font },
  };
  for (const k of new Set(["xaxis", "yaxis", ...Object.keys(layout)])) {
    if (!AXIS_KEY.test(k)) continue;
    const a = (layout as Record<string, unknown>)[k];
    out[k] = { gridcolor: t.grid, zerolinecolor: t.grid, linecolor: t.grid, ...(typeof a === "object" && a !== null ? a : {}) };
  }
  return out as Partial<Plotly.Layout>;
}

/** Frees Plotly's state (listeners, resize handlers) of plots whose view has been replaced. */
function purgeDetached(api: PlotlyApi): void {
  for (const gd of plotted) {
    if (gd.isConnected) continue;
    plotted.delete(gd);
    clickTargets.delete(gd);
    listening.delete(gd);
    api.purge?.(gd);
  }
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
  purgeDetached(api);
  // With responsive: true, a window resize (e.g. the page scrollbar appearing while plots are
  // drawn) makes Plotly autosize from the container's computed height; pin it to the layout's.
  if (typeof layout.height === "number" && Number.isFinite(layout.height)) container.style.height = `${layout.height}px`;
  if (onClickSmf) clickTargets.set(container, onClickSmf);
  else clickTargets.delete(container);
  const draw = () => {
    const result = api.react(container, data, themed(layout), { responsive: true, displaylogo: false });
    plotted.add(container);
    const gd = container as PlotElement;
    if (!onClickSmf) return;
    if (typeof gd.on === "function") listen(gd);
    else if (result && typeof (result as Promise<unknown>).then === "function") void (result as Promise<unknown>).then(() => listen(gd));
  };
  if (container.isConnected) draw();
  else queueMicrotask(draw);
}
