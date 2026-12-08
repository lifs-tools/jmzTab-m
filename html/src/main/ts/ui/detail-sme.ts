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

/* The SME detail panel (spec §5.5): identification, masses and Δppm, spectra refs, confidence. */
import type { SmeRow, ViewModel } from "../data/model";
import { fields, heading, hint, isObj, optRows, part, rowLinks, uris, value, type Rows } from "./detail-common";
import { el, fmtNum } from "./dom";
import { refLink } from "./metadata";
import { deltaPpm } from "./tables";
import { structurePart } from "./structure";

/** ms_run link, the scan reference as text, and the run's USI (2.1) when it has one. */
function spectraRefs(sme: SmeRow): HTMLElement | null {
  const items = sme.spectra_ref.filter(isObj).map((sr) => {
    const run = sr.ms_run as unknown;
    const usi = isObj(run) && typeof run.usi_identifier === "string" && run.usi_identifier !== "" ? run.usi_identifier : null;
    const reference = typeof sr.reference === "string" && sr.reference !== "" ? sr.reference : null;
    return el(
      "li",
      {},
      refLink("ms_run", run) ?? "ms_run ?",
      reference === null ? null : el("span", {}, " ", el("code", { class: "spectra-reference" }, reference)),
      usi === null ? null : el("span", { class: "usi" }, " USI: ", el("code", {}, usi)),
    );
  });
  return items.length ? el("ul", { class: "plain spectra-refs" }, ...items) : null;
}

/** id_confidence_measure[n], labelled with the metadata's measure name ("confidence[n]" without one). */
function confidence(m: ViewModel, sme: SmeRow): Rows {
  const measures = Array.isArray(m.meta["id_confidence_measure"]) ? (m.meta["id_confidence_measure"] as unknown[]) : [];
  const values = Array.isArray(sme["id_confidence_measure"]) ? (sme["id_confidence_measure"] as unknown[]) : [];
  return values.map((v, k): [string, ReturnType<typeof value>] => {
    const p = measures[k];
    const name = isObj(p) && typeof p.name === "string" && p.name !== "" ? p.name : `confidence[${k + 1}]`;
    return [name, value(v) ?? "null"];
  });
}

export function renderSme(m: ViewModel, id: number): Node {
  const sme = m.sme.get(id);
  if (!sme) return hint(`SME ${id} is not in this file.`);
  const ppm = deltaPpm(sme);
  const identification = fields([
    ["Name", value(sme["chemical_name"])],
    ["Formula", value(sme["chemical_formula"])],
    ["SMILES", value(sme["smiles"])],
    ["InChI", value(sme["inchi"])],
    ["Database ID", value(sme["database_identifier"])],
    ["URI", uris(sme["uri"])],
    ["Adduct", value(sme["adduct_ion"])],
    ["Derivatized form", value(sme["derivatized_form"])],
    ["Evidence input ID", value(sme["evidence_input_id"])],
  ]);
  const masses = fields([
    ["Exp. m/z", value(sme["exp_mass_to_charge"])],
    ["Theo. m/z", value(sme["theoretical_mass_to_charge"])],
    ["Δppm", ppm === null ? null : el("span", {}, el("span", { class: "delta-ppm" }, fmtNum(ppm, 2)), " ppm")],
    ["Charge", value(sme["charge"])],
    ["Spectra", spectraRefs(sme)],
    ["Identification method", value(sme["identification_method"])],
    ["MS level", value(sme["ms_level"])],
    ["Rank", value(sme["rank"])],
    ...confidence(m, sme),
    ...optRows(sme),
  ]);
  const features = m.smfForSme.get(id) ?? [];
  return el(
    "section",
    { class: "detail detail-sme" },
    heading("sme", id, value(sme["chemical_name"])),
    identification,
    structurePart(sme["smiles"], sme["inchi"]),
    masses,
    part("Features", "features", features.length === 0 ? hint("No features link to this evidence.") : rowLinks(m, "smf", features, "feature-back-links")),
  );
}
