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

export type Route =
  | { view: "overview" }
  | { view: "metadata"; element?: string; index?: number }
  | { view: "sml" | "smf" | "sme"; id?: number }
  | { view: "messages" };

const POSITIVE_INT = /^[1-9][0-9]*$/;
const ELEMENT = /^[a-z_]+$/;

function positiveInt(s: string | undefined): number | null {
  if (s === undefined || !POSITIVE_INT.test(s)) return null;
  const n = Number(s);
  return Number.isSafeInteger(n) ? n : null;
}

/** Parses a location hash; anything unknown or malformed yields the overview route. */
export function parseHash(hash: string): Route {
  const overview: Route = { view: "overview" };
  if (!hash.startsWith("#/")) return overview;
  const parts = hash.slice(2).split("/");
  const [head, a, b] = parts;
  switch (head) {
    case "overview":
      return overview;
    case "messages":
      return parts.length === 1 ? { view: "messages" } : overview;
    case "metadata":
      return parts.length === 1 ? { view: "metadata" } : overview;
    case "mtd": {
      const index = positiveInt(b);
      if (parts.length !== 3 || a === undefined || !ELEMENT.test(a) || index === null) return overview;
      return { view: "metadata", element: a, index };
    }
    case "sml":
    case "smf":
    case "sme": {
      if (parts.length === 1) return { view: head };
      const id = positiveInt(a);
      return parts.length === 2 && id !== null ? { view: head, id } : overview;
    }
    default:
      return overview;
  }
}

export function formatHash(r: Route): string {
  switch (r.view) {
    case "overview":
    case "messages":
      return "#/" + r.view;
    case "metadata":
      return r.element !== undefined && r.index !== undefined ? `#/mtd/${r.element}/${r.index}` : "#/metadata";
    default:
      return r.id !== undefined ? `#/${r.view}/${r.id}` : "#/" + r.view;
  }
}
