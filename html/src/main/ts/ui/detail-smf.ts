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

/* The SMF detail panel (spec §5.5): fields, abundances, back-links to SMLs, SME links, context. */
import type { ViewModel } from "../data/model";
import { smfMsLevel } from "../data/mslevel";
import { assayAbundancePart, fields, heading, hint, optRows, part, rowLinks, value, warningBanner } from "./detail-common";
import { el } from "./dom";
import { smfContextSection } from "./pseudospectrum-panel";

export function renderSmf(m: ViewModel, id: number): Node {
  const smf = m.smf.get(id);
  if (!smf) return hint(`SMF ${id} is not in this file.`);
  const level = smfMsLevel(m, id);
  const parents = m.smlForSmf.get(id) ?? [];
  const info = fields([
    ["Exp. m/z", value(smf["exp_mass_to_charge"])],
    ["Charge", value(smf["charge"])],
    ["Adduct", value(smf["adduct_ion"])],
    ["RT (s)", value(smf["retention_time_in_seconds"])],
    ["RT start (s)", value(smf["retention_time_in_seconds_start"])],
    ["RT end (s)", value(smf["retention_time_in_seconds_end"])],
    ["Isotopomer", value(smf["isotopomer"])],
    ["MS level", level === "unknown" ? "unknown (from linked evidence)" : `MS${level} (from linked evidence)`],
    ...optRows(smf),
  ]);
  const evidence = el(
    "div",
    {},
    fields([["Ambiguity code", value(smf["sme_id_ref_ambiguity_code"])]]),
    smf.sme_id_refs.length === 0 ? hint("No evidence linked.") : rowLinks(m, "sme", smf.sme_id_refs, "evidence-links"),
  );
  return el(
    "section",
    { class: "detail detail-smf" },
    heading("smf", id, null),
    warningBanner(m, `smf:${id}`),
    info,
    part("Summary rows", "parents", parents.length === 0 ? hint("No summary rows link to this feature.") : rowLinks(m, "sml", parents, "parent-links")),
    part("Evidence", "evidence", evidence),
    assayAbundancePart(m, smf.abundance_assay),
    smfContextSection(m, id),
  );
}
