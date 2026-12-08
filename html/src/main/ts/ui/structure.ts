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
    const svg = document.createElementNS(SVG_NS, "svg");
    new SmilesDrawer.SvgDrawer({ width: 320, height: 240 }).draw(tree as never, svg, isDark() ? "dark" : "light");
    // responsive: the viewBox scales, CSS caps the size
    svg.removeAttribute("width");
    svg.removeAttribute("height");
    if (!svg.hasAttribute("viewBox")) svg.setAttribute("viewBox", "0 0 320 240");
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
