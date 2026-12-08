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

/* The SML detail panel (spec §5.5): identifiers, linked features, abundance plots, pseudo-spectra. */
import type { Num, Param, SmlRow, ViewModel } from "../data/model";
import { svAbundanceTraces } from "../plots/traces";
import { assayAbundancePart, fields, heading, hint, optRows, part, rowLinks, uris, value, warningBanner } from "./detail-common";
import { el, fmtNum } from "./dom";
import { refLink } from "./metadata";
import { plot } from "./plot";
import { pseudoSpectraSection } from "./pseudospectrum-panel";
import { paramText } from "./tables";
import { structurePart } from "./structure";

/** More study variables than this fold their table into a <details>. */
const OPEN_SV_TABLE = 12;

const SV_LAYOUT: Partial<Plotly.Layout> = {
  height: 260,
  showlegend: false,
  margin: { t: 10, r: 10, b: 60, l: 60 },
  xaxis: { type: "category", automargin: true },
  yaxis: { title: { text: "abundance" } },
};

const at = (values: unknown, k: number): Num => {
  const v: unknown = Array.isArray(values) ? values[k] : null;
  return typeof v === "number" ? v : null;
};

/** Per SV: name, reported abundance, reported variation and its function ("CV (default)" if none). */
function svTable(m: ViewModel, sml: SmlRow): HTMLElement {
  const rows = m.studyVariables.map((sv, k) => {
    const name = typeof sv.name === "string" && sv.name !== "" ? sv.name : `study_variable[${sv.id}]`;
    const fn = paramText(sv["variation_function"] as Param | null | undefined) ?? "CV (default)";
    return el(
      "tr",
      {},
      el("th", { scope: "row" }, refLink("study_variable", sv, name) ?? name),
      el("td", { class: "num" }, fmtNum(at(sml.abundance_study_variable, k))),
      el("td", { class: "num" }, fmtNum(at(sml.abundance_variation_study_variable, k))),
      el("td", {}, fn),
    );
  });
  const head = el("thead", {}, el("tr", {}, ...["Study variable", "Abundance", "Variation", "Variation function"].map((h) => el("th", { scope: "col" }, h))));
  const table = el("div", { class: "table-scroll" }, el("table", { class: "data sv-table" }, head, el("tbody", {}, ...rows)));
  return rows.length > OPEN_SV_TABLE ? el("details", {}, el("summary", {}, `Table (${rows.length} study variables)`), table) : table;
}

function svPart(m: ViewModel, sml: SmlRow): HTMLElement {
  if (m.studyVariables.length === 0) return part("Study variables", "abundance-svs", hint("No study variables in the metadata."));
  const gd = el("div", { class: "plot sv-abundance" });
  plot(gd, svAbundanceTraces(m, sml), SV_LAYOUT);
  return part("Study variables", "abundance-svs", gd, svTable(m, sml));
}

export function renderSml(m: ViewModel, id: number): Node {
  const sml = m.sml.get(id);
  if (!sml) return hint(`SML ${id} is not in this file.`);
  const conf = value(sml["best_id_confidence_measure"]);
  const confValue = value(sml["best_id_confidence_value"]);
  const identifiers = fields([
    ["Name", value(sml["chemical_name"])],
    ["Formula", value(sml["chemical_formula"])],
    ["Database ID", value(sml["database_identifier"])],
    ["SMILES", value(sml["smiles"])],
    ["InChI", value(sml["inchi"])],
    ["URI", uris(sml["uri"])],
    ["Theo. neutral mass", value(sml["theoretical_neutral_mass"])],
    ["Adduct ions", value(sml["adduct_ions"])],
    ["Reliability", value(sml["reliability"])],
    ["Best confidence", conf === null && confValue === null ? null : el("span", {}, conf, conf !== null && confValue !== null ? ": " : null, confValue)],
    ...optRows(sml),
  ]);
  const features =
    sml.smf_id_refs.length === 0
      ? hint("This row links to no features.")
      : rowLinks(m, "smf", sml.smf_id_refs, "feature-links", (f) => {
          const mz = m.smf.get(f)?.exp_mass_to_charge;
          return typeof mz === "number" ? ` m/z ${fmtNum(mz)}` : null;
        });
  return el(
    "section",
    { class: "detail detail-sml" },
    heading("sml", id, value(sml["chemical_name"])),
    warningBanner(m, `sml:${id}`),
    identifiers,
    structurePart(sml["smiles"], sml["inchi"]),
    part("Features", "features", features),
    assayAbundancePart(m, sml.abundance_assay),
    svPart(m, sml),
    pseudoSpectraSection(m, id),
  );
}
