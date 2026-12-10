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
 * Layout of the per-assay abundance bar chart (#335). The legend sits above the plot area:
 * below it, it overlapped the x-axis labels, which Plotly rotates when there are many assays.
 * Long assay names are shortened in the middle in the tick labels, as names of one file often
 * differ only at the end; the hover text shows them in full. With many assays the labels stand
 * upright, and the plot grows by their length so that the bars keep their height.
 */

/** The most characters of an assay name shown as a tick label; a longer name gets a "…" in the middle. */
export const MAX_TICK_CHARS = 24;
/** The most tick labels; with more assays only every k-th one is labelled, as Plotly does itself. */
export const MAX_TICKS = 50;
/** The height of the plot with short or few tick labels. */
export const BASE_HEIGHT = 260;
/** From this many assays on, the labels are taken to be rotated upright. */
export const ROTATED_FROM = 20;
/** Room per character of an upright tick label (Plotly's default 12px font). */
const PX_PER_CHAR = 7;

/** The visible characters of an HTML-escaped label (as plots/traces.ts writes it): `&amp;` is one. */
function visible(escaped: string): string[] {
  return escaped.match(/&(?:amp|lt|gt);|[\s\S]/gu) ?? [];
}

/**
 * Shortens an HTML-escaped label to `max` visible characters by replacing its middle with "…".
 * An entity such as `&amp;` counts as one character and is never cut, nor is a character
 * outside the BMP.
 */
export function shortenLabel(escaped: string, max = MAX_TICK_CHARS): string {
  const chars = visible(escaped);
  if (chars.length <= max) return escaped;
  const tail = Math.floor((max - 1) / 2);
  return `${chars.slice(0, max - 1 - tail).join("")}…${chars.slice(chars.length - tail).join("")}`;
}

/**
 * The layout for bars over `categories`, the x values in axis order. Tick labels are set
 * explicitly only when a name is too long, so short names keep Plotly's own tick placement.
 */
export function assayAbundanceLayout(categories: string[], showLegend: boolean): Partial<Plotly.Layout> {
  const xaxis: Partial<Plotly.LayoutAxis> = { type: "category", automargin: true };
  if (categories.some((c) => shortenLabel(c) !== c)) {
    const step = Math.ceil(categories.length / MAX_TICKS);
    const shown = categories.filter((_, i) => i % step === 0);
    xaxis.tickmode = "array";
    xaxis.tickvals = shown;
    xaxis.ticktext = shown.map((c) => shortenLabel(c));
  }
  const longest = Math.max(0, ...categories.map((c) => Math.min(visible(c).length, MAX_TICK_CHARS)));
  const labelRoom = categories.length >= ROTATED_FROM ? longest * PX_PER_CHAR : 0;
  return {
    height: BASE_HEIGHT + labelRoom,
    margin: { t: 10, r: 10, b: 60, l: 60 },
    xaxis,
    yaxis: { title: { text: "abundance" } },
    showlegend: showLegend,
    // Plotly widens the top margin to fit the legend, however many rows it takes
    legend: { orientation: "h", x: 0, xanchor: "left", y: 1.02, yanchor: "bottom" },
  };
}
