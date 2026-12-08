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
import type { MsLevel, ViewModel } from "./types";

/**
 * MS level of an SMF, taken from the ms_level parameter value of the SMEs it links to.
 * Ruling R14: linked SMEs whose ms_level is missing or not a plain integer string (e.g.
 * "MS2") are ignored. The level is the single value the remaining SMEs agree on; it is
 * "unknown" when none is left or the remaining ones disagree.
 */
export function smfMsLevel(m: ViewModel, smfId: number): MsLevel {
  const smf = m.smf.get(smfId);
  if (!smf) return "unknown";
  const levels = new Set<number>();
  for (const id of smf.sme_id_refs) {
    const raw = m.sme.get(id)?.ms_level?.value;
    if (typeof raw !== "string" || !/^\s*\d+\s*$/.test(raw)) continue;
    levels.add(parseInt(raw, 10));
  }
  if (levels.size !== 1) return "unknown";
  return levels.values().next().value as number;
}
