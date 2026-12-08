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
const LABEL = "2D structure drawn from SMILES";
const NOTE = "Structure could not be drawn from this SMILES.";
/** Layout is quadratic in the atom count; a 2000-atom chain freezes the tab for about a second. */
const MAX_SMILES = 1000;
const TOO_LONG = `Structure not drawn: the SMILES is longer than ${MAX_SMILES} characters.`;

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

/**
 * Fit mode never upscales (max-width is the natural viewBox width) and is at most FIT_H px tall. The
 * "Actual size" toggle is shown only when fit mode really scales the drawing down: when it is
 * wider than the figure (tracked with a ResizeObserver) or taller than FIT_H. Without a
 * ResizeObserver, a drawing wider than FIT_W (about the detail panel's width) counts as scaled.
 */
const FIT_W = 480;
const FIT_H = 320;

interface Bounds {
  minX: number;
  minY: number;
  width: number;
  height: number;
}

/**
 * The drawing's own (padded) bounds, or null when they are not usable. This reads SmilesDrawer's
 * internal svgWrapper min/max fields; the viewBox-ratio test guards it on version bumps.
 */
function boundsOf(drawer: unknown): Bounds | null {
  const w = (drawer as { svgWrapper?: Record<string, unknown> }).svgWrapper;
  const { minX, maxX, minY, maxY } = (w ?? {}) as Record<string, number>;
  const width = maxX - minX;
  const height = maxY - minY;
  return [minX, minY, width, height].every(Number.isFinite) && width > 0 && height > 0 ? { minX, minY, width, height } : null;
}

interface Drawing {
  svg: SVGSVGElement;
  /** Natural size in px (the viewBox size), or null when the bounds were unusable. */
  size: { w: number; h: number } | null;
}

/**
 * Draws the tree into a new svg. The library makes the viewBox square for an element target, which
 * wastes width on a wide molecule, so the viewBox is set to the drawing's own bounds (the library's
 * is kept when those are unusable). Bond widths are fixed on screen by CSS (vector-effect).
 */
function draw(tree: unknown, caption: string | null): Drawing {
  const svg = document.createElementNS(SVG_NS, "svg");
  const drawer = new SmilesDrawer.SvgDrawer({});
  drawer.draw(tree as never, svg, isDark() ? "dark" : "light");
  // the library injects a <style> whose .element/.sub rules would apply to the whole document; style.css scopes them
  svg.querySelectorAll("style").forEach((s) => s.remove());
  svg.setAttribute("role", "img");
  svg.setAttribute("aria-label", caption === null ? LABEL : `${LABEL}, ${caption}`);
  const b = boundsOf(drawer);
  if (b === null) return { svg, size: null };
  svg.setAttribute("viewBox", `${b.minX} ${b.minY} ${b.width} ${b.height}`);
  svg.setAttribute("preserveAspectRatio", "xMinYMin meet");
  return { svg, size: { w: b.width, h: b.height } };
}

function sizeSvg(svg: SVGSVGElement, size: Drawing["size"], actual: boolean): void {
  const st = svg.style;
  if (actual && size !== null) {
    st.width = `${size.w}px`;
    st.height = `${size.h}px`;
    st.maxWidth = "none";
    st.maxHeight = "none";
  } else {
    st.width = "100%";
    st.height = "";
    st.maxWidth = size === null ? "" : `${Math.ceil(size.w)}px`;
    st.maxHeight = `${FIT_H}px`;
  }
}

/** The note for a SMILES that is not drawn; with several SMILES it keeps its "k of n" position label. */
function failure(text: string, caption: string | null): HTMLElement {
  return caption === null
    ? el("p", { class: "hint structure-error" }, text)
    : el("p", { class: "hint structure-error" }, el("span", { class: "structure-label" }, `${caption}: `), el("span", {}, text));
}

/* WeakRef is ES2021; the build target and tsconfig lib are ES2020. Browsers that run the viewer have it; without it figures just do not follow a live scheme switch. */
declare class WeakRef<T extends object> {
  constructor(target: T);
  deref(): T | undefined;
}

/** Redraws one figure's svg, keeping its size mode; never throws, keeps the old svg on failure. */
const redrawers = new WeakMap<HTMLElement, () => void>();
const figures = new Set<WeakRef<HTMLElement>>();
let listening = false;

function onSchemeChange(): void {
  for (const ref of figures) {
    const f = ref.deref();
    if (f === undefined) figures.delete(ref);
    else if (f.isConnected) redrawers.get(f)?.();
  }
}

/** One module-level listener, registered with the first figure; a missing matchMedia is fine. */
function listenForScheme(): void {
  if (listening || typeof window.matchMedia !== "function") return;
  try {
    const mql = window.matchMedia("(prefers-color-scheme: dark)");
    if (typeof mql?.addEventListener !== "function") return;
    mql.addEventListener("change", onSchemeChange);
    listening = true;
  } catch {
    /* no live switching */
  }
}

/** A figure holding the drawing of one SMILES, or a note when it cannot be drawn. */
export function structureFigure(smiles: string, caption: string | null): HTMLElement {
  if (smiles.length > MAX_SMILES) return failure(TOO_LONG, caption);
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
    if (tree === null) return failure(NOTE, caption);
    let drawing = draw(tree, caption);
    let actual = false;
    sizeSvg(drawing.svg, drawing.size, actual);
    const scroll = el("div", { class: "structure-scroll" }, drawing.svg);
    const fig = el("figure", { class: "structure" });
    const { size } = drawing;
    if (size !== null) {
      // above the scroller, so that "Fit" stays reachable when an actual-size drawing is tall
      const btn = el("button", { type: "button", class: "structure-size", "aria-pressed": "false" }, "Actual size");
      const update = (): void => {
        const cur = drawing.size;
        if (actual || cur === null) {
          btn.hidden = false;
        } else if (scroll.clientWidth > 0) {
          btn.hidden = !(cur.w > scroll.clientWidth + 1 || cur.h > FIT_H);
        }
      };
      btn.hidden = !(size.w > FIT_W || size.h > FIT_H);
      btn.addEventListener("click", () => {
        actual = !actual;
        btn.setAttribute("aria-pressed", String(actual));
        if (actual) scroll.setAttribute("tabindex", "0");
        else scroll.removeAttribute("tabindex");
        sizeSvg(drawing.svg, drawing.size, actual);
        update();
      });
      fig.appendChild(btn);
      try {
        if (typeof ResizeObserver === "function") new ResizeObserver(update).observe(scroll);
      } catch {
        /* keep the static rule */
      }
    }
    fig.appendChild(scroll);
    if (caption !== null) fig.appendChild(el("figcaption", {}, caption));
    redrawers.set(fig, () => {
      try {
        const next = draw(tree, caption);
        sizeSvg(next.svg, next.size, actual);
        scroll.replaceChild(next.svg, drawing.svg);
        drawing = next;
      } catch {
        /* keep the old drawing */
      }
    });
    if (typeof WeakRef === "function") figures.add(new WeakRef(fig));
    listenForScheme();
    return fig;
  } catch {
    return failure(NOTE, caption);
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
