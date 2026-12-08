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

/** A decoded number: NaN and +/-Infinity are real numbers, absent values are null. */
export type Num = number | null;

/** Decodes a JSON number that Jackson may have written as "NaN" / "Infinity" / "-Infinity". */
export function decodeNum(v: unknown): Num {
  if (v === null || v === undefined) return null;
  if (typeof v === "number") return v;
  if (typeof v === "string") {
    switch (v) {
      case "NaN":
        return NaN;
      case "Infinity":
      case "+Infinity":
        return Infinity;
      case "-Infinity":
        return -Infinity;
      default: {
        if (v.trim() === "") return null;
        const n = Number(v);
        return Number.isNaN(n) ? null : n;
      }
    }
  }
  return null;
}

export function decodeNumArray(v: unknown): Num[] {
  return Array.isArray(v) ? v.map(decodeNum) : [];
}
