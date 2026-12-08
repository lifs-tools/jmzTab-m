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
import type { Param } from "../data/model";
import { el, extLink } from "./dom";

/** Accessions of the vocabularies mzTab-M files use; only these link to OLS. */
const KNOWN_ACCESSION = /^(MS|CHEBI|NCBITaxon|BTO|CL|DOID|UO|PRIDE|MSIO|STATO):\d+$/;
const OLS_SEARCH = "https://www.ebi.ac.uk/ols4/search?q=";

const str = (v: unknown): string => (typeof v === "string" ? v : "");

/** The accession, linked to an OLS search (new tab) when it is a known accession, else text. */
export function accession(acc: string): HTMLElement {
  return KNOWN_ACCESSION.test(acc) ? extLink(OLS_SEARCH + encodeURIComponent(acc), acc) : el("span", { class: "cv-accession" }, acc);
}

/** A CV or user parameter: its name, then its accession (see accession()), then its value. */
export function cvParam(p: Param): Node {
  const name = str(p?.name);
  const acc = str(p?.cv_accession);
  const value = str(p?.value);
  return el(
    "span",
    { class: "cv-param" },
    name !== "" ? el("span", { class: "cv-name" }, name) : null,
    acc !== "" ? el("span", { class: "cv-acc" }, name !== "" ? " (" : "(", accession(acc), ")") : null,
    value !== "" ? el("span", { class: "cv-value" }, name !== "" || acc !== "" ? `: ${value}` : value) : null,
  );
}
