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
import type { Num } from "../data/model";
import { formatHash, type Route } from "../router";

/**
 * Creates an element. Attributes go through setAttribute and string children become text
 * nodes, so file content is never parsed as markup.
 */
export function el<K extends keyof HTMLElementTagNameMap>(
  tag: K,
  attrs?: Record<string, string>,
  ...children: (Node | string | null)[]
): HTMLElementTagNameMap[K] {
  const e = document.createElement(tag);
  if (attrs) for (const [k, v] of Object.entries(attrs)) e.setAttribute(k, v);
  for (const c of children) {
    if (c === null) continue;
    e.appendChild(typeof c === "string" ? document.createTextNode(c) : c);
  }
  return e;
}

/** Returns the trimmed URI when its scheme (as a browser would parse it) is http or https, else null. */
export function safeHref(uri: string | null | undefined): string | null {
  if (typeof uri !== "string") return null;
  const s = uri.trim();
  if (s === "") return null;
  let protocol: string;
  try {
    protocol = new URL(s).protocol;
  } catch {
    return null;
  }
  return protocol === "http:" || protocol === "https:" ? s : null;
}

/** An in-report link; the href always comes from formatHash. */
export function link(route: Route, label: string): HTMLAnchorElement {
  return el("a", { href: formatHash(route) }, label);
}

/** An external link that opens in a new tab, or plain text when the URI is not http(s). */
export function extLink(uri: string, label?: string): HTMLElement {
  const href = safeHref(uri);
  const text = label ?? uri;
  return href === null
    ? el("span", { class: "uri" }, text)
    : el("a", { href, target: "_blank", rel: "noopener noreferrer" }, text);
}

/** Formats a decoded number the way the file spells missing and special values. */
export function fmtNum(v: Num, digits?: number): string {
  if (v === null) return "null";
  if (Number.isNaN(v)) return "NaN";
  if (v === Infinity) return "INF";
  if (v === -Infinity) return "-INF";
  return digits === undefined ? String(v) : v.toFixed(digits);
}
