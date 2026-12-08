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
 * 2D structure depiction from SMILES with SmilesDrawer (MIT). File strings reach the library only
 * as the SMILES argument; the SVG is built by the library with createElementNS/createTextNode and
 * never through innerHTML. Nothing here throws to the caller.
 */
import SmilesDrawer from "smiles-drawer";
import { el } from "./dom";
import { hint, part } from "./detail-common";
import { isDark } from "./plot";

const SVG_NS = "http://www.w3.org/2000/svg";
const NOTE = "Structure could not be drawn from this SMILES.";

/** The present (non-null, non-"null", non-empty) strings of a string or an array, trimmed, in order. */
export function smilesList(v: unknown): string[] {
  const list = Array.isArray(v) ? v : [v];
  const out: string[] = [];
  for (const s of list) {
    if (typeof s !== "string") continue;
    const t = s.trim();
    if (t !== "" && t !== "null") out.push(t);
  }
  return out;
}

const BOX_W = 320;
const BOX_H = 240;
/** On-screen bond width aimed for, in CSS px, however far the drawing is scaled down. */
const BOND_PX = 1.3;

interface Bounds {
  minX: number;
  minY: number;
  width: number;
  height: number;
}

/** The drawing's own (padded) bounds, or null when they are not usable. */
function boundsOf(drawer: unknown): Bounds | null {
  const w = (drawer as { svgWrapper?: Record<string, unknown> }).svgWrapper;
  const { minX, maxX, minY, maxY } = (w ?? {}) as Record<string, number>;
  const width = maxX - minX;
  const height = maxY - minY;
  return [minX, minY, width, height].every(Number.isFinite) && width > 0 && height > 0 ? { minX, minY, width, height } : null;
}

/**
 * Draws the tree into a new svg. The library makes the viewBox square for an element target, which
 * wastes the box width on a wide molecule, so the viewBox is set to the drawing's own bounds (the
 * library's is kept when those are unusable). A long chain is scaled far down to fit the box, which
 * leaves its 1-unit bonds hairline thin, so a second pass thickens them to about BOND_PX on screen.
 */
function draw(tree: unknown): SVGSVGElement {
  const theme = isDark() ? "dark" : "light";
  const run = (bondThickness: number) => {
    const svg = document.createElementNS(SVG_NS, "svg");
    const drawer = new SmilesDrawer.SvgDrawer({ bondThickness });
    drawer.draw(tree as never, svg, theme);
    return { svg, b: boundsOf(drawer) };
  };
  let r = run(1);
  if (r.b !== null) {
    const scale = Math.min(BOX_W / r.b.width, BOX_H / r.b.height, 1);
    const thickness = Math.min(8, Math.max(1, BOND_PX / scale));
    if (thickness > 1) r = run(thickness);
    if (r.b !== null) r.svg.setAttribute("viewBox", `${r.b.minX} ${r.b.minY} ${r.b.width} ${r.b.height}`);
  }
  return r.svg;
}

const failure = () => el("p", { class: "hint structure-error" }, NOTE);

/** A figure holding the drawing of one SMILES, or a note when it cannot be drawn. */
export function structureFigure(smiles: string, caption: string | null): HTMLElement {
  try {
    let tree: unknown = null;
    SmilesDrawer.parse(
      smiles,
      (t: unknown) => {
        tree = t;
      },
      () => {
        tree = null;
      },
    );
    if (tree === null) return failure();
    const svg = draw(tree);
    return el("figure", { class: "structure" }, svg, caption === null ? null : el("figcaption", {}, caption));
  } catch {
    return failure();
  }
}

/** The Structure part of a detail panel, or null when the row has neither SMILES nor InChI. */
export function structurePart(smiles: unknown, inchi: unknown): HTMLElement | null {
  const list = smilesList(smiles);
  if (list.length === 0) {
    return smilesList(inchi).length === 0
      ? null
      : part("Structure", "structure", hint("No SMILES to draw; the InChI is shown above as text."));
  }
  return part(
    "Structure",
    "structure",
    ...list.map((s, i) => structureFigure(s, list.length > 1 ? `${i + 1} of ${list.length}` : null)),
  );
}
