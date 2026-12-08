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

/** Okabe–Ito palette; its black is replaced by grey so it stays visible on dark backgrounds. */
export const CATEGORICAL: readonly string[] = Object.freeze([
  "#E69F00",
  "#56B4E9",
  "#009E73",
  "#F0E442",
  "#0072B2",
  "#D55E00",
  "#CC79A7",
  "#999999",
]);

/** Colour for assays that belong to no study variable. */
export const NO_SV_COLOUR = "#999999";

/** Categorical colour for index `index`, cycling through {@link CATEGORICAL}. */
export function colourFor(index: number): string {
  const n = CATEGORICAL.length;
  const i = Number.isFinite(index) ? Math.trunc(index) : 0;
  return CATEGORICAL[((i % n) + n) % n];
}
