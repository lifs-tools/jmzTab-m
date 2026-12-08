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
 * The Metadata view: seven collapsible cards (spec §5.4), the first open. Every element with an id (or, for plain parameter
 * lists, its 1-based position) is a node with id="mtd-<element>-<id>", the target of the route
 * #/mtd/<element>/<id>. Every reference is an in-report link to its element's route.
 */
import type { Param, ViewModel } from "../data/model";
import { cvParam } from "./cv";
import { el, extLink, link } from "./dom";

type Obj = Record<string, unknown>;
type Value = Node | string | null;
type Rows = Array<[string, Value]>;

export const NOT_REPORTED = "not reported";

const isObj = (v: unknown): v is Obj => typeof v === "object" && v !== null && !Array.isArray(v);
const list = (v: unknown): unknown[] => (Array.isArray(v) ? v : []);

/** A non-empty string, or a number as text; anything else is null. */
export function str(v: unknown): string | null {
  if (typeof v === "string") return v === "" ? null : v;
  return typeof v === "number" ? String(v) : null;
}

/** The route index of a metadata element: its id, else its 1-based position (as in search.ts). */
export function itemIndex(item: unknown, pos: number): number {
  return isObj(item) && typeof item.id === "number" ? item.id : pos + 1;
}

/** A link to a referenced element (a resolved object or a bare, unresolved id). */
export function refLink(element: string, ref: unknown, label?: string): HTMLAnchorElement | null {
  const id = typeof ref === "number" ? ref : isObj(ref) && typeof ref.id === "number" ? ref.id : null;
  if (id === null) return null;
  const name = isObj(ref) ? str(ref.name) : null;
  return link({ view: "metadata", element, index: id }, label ?? (name ? `${element}[${id}] (${name})` : `${element}[${id}]`));
}

/** Joins nodes with a separator; null when there are none. */
function join(nodes: Array<Node | null>, sep = ", "): Node | null {
  const parts = nodes.filter((n): n is Node => n !== null);
  if (parts.length === 0) return null;
  const span = el("span");
  parts.forEach((n, i) => span.append(...(i > 0 ? [sep, n] : [n])));
  return span;
}

const param = (v: unknown): Node | null => (isObj(v) ? cvParam(v as unknown as Param) : null);
const params = (v: unknown): Node | null => join(list(v).map(param), "; ");
const refs = (element: string, v: unknown): Node | null => join(list(v).map((r) => refLink(element, r)));
const uri = (v: unknown): Node | null => (str(v) === null ? null : extLink(String(v)));
const texts = (v: unknown): Node | null => {
  const items = list(v).map(str).filter((s): s is string => s !== null);
  return items.length ? el("ul", { class: "plain" }, ...items.map((s) => el("li", {}, s))) : null;
};

function publicationItem(v: unknown): Node | null {
  if (!isObj(v)) return null;
  const type = str(v.type) ?? "";
  const acc = str(v.accession);
  if (acc === null) return null;
  const label = type ? `${type}:${acc}` : acc;
  if (type.toLowerCase() === "pubmed" && /^\d+$/.test(acc)) return extLink(`https://pubmed.ncbi.nlm.nih.gov/${acc}/`, label);
  if (type.toLowerCase() === "doi" && /^10\.\S+$/.test(acc)) return extLink(`https://doi.org/${acc.split("/").map(encodeURIComponent).join("/")}`, label);
  return el("span", {}, label);
}

/** A definition list of the rows that have a value; null when none has. */
function fields(rows: Rows): HTMLElement | null {
  const dl = el("dl", { class: "fields" });
  for (const [label, value] of rows) if (value !== null) dl.append(el("dt", {}, label), el("dd", {}, value));
  return dl.childElementCount ? dl : null;
}

/** One subsection: a heading and one anchored node per element; null when the list is empty. */
function group(title: string, element: string, items: unknown, rows: (item: Obj) => Rows): HTMLElement | null {
  const nodes: HTMLElement[] = [];
  list(items).forEach((item, pos) => {
    const index = itemIndex(item, pos);
    const body = isObj(item) ? fields(rows(item)) : null;
    nodes.push(el("div", { class: "mtd-item", id: `mtd-${element}-${index}` }, el("h4", {}, `${element}[${index}]`), body));
  });
  return nodes.length ? el("div", { class: "mtd-group" }, el("h3", {}, title), ...nodes) : null;
}

/** A plain list of parameters (no ids): each one is anchored by its position. */
const paramGroup = (title: string, element: string, items: unknown) => group(title, element, items, (p) => [["Parameter", param(p)]]);

/**
 * Open (true) or closed (false) cards, by title. The view is rebuilt on every route, so this keeps
 * each card as it was last shown while the reader follows references: opened or closed by the
 * reader, opened by a link to an element in it, or by find-in-page. Unknown cards: only the first is open.
 */
const cardOpen = new Map<string, boolean>();

/** Cards opened only for printing, to close again after it. */
let printOpened: HTMLDetailsElement[] = [];
let printHooks = false;

/** Forgets which cards were open or closed (for tests). */
export function resetMetadataCards(): void {
  cardOpen.clear();
}

/** Prints every card of the Metadata view in full, without changing what the reader sees after. */
function hookPrinting(): void {
  if (printHooks || typeof window.addEventListener !== "function") return;
  printHooks = true;
  window.addEventListener("beforeprint", () => {
    printOpened = Array.from(document.querySelectorAll<HTMLDetailsElement>(".metadata > details.card:not([open])"));
    for (const d of printOpened) d.open = true;
  });
  // closing them again also records them closed, as their toggles fire after this
  window.addEventListener("afterprint", () => {
    for (const d of printOpened) d.open = false;
    printOpened = [];
  });
}

/** A collapsible card: collapsed, only its title (the summary) shows. */
function card(title: string, ...parts: Array<Node | null>): HTMLDetailsElement {
  const content = parts.filter((p): p is Node => p !== null);
  const d = el("details", { class: "card" }, el("summary", {}, el("h2", {}, title)), ...(content.length ? content : [el("p", { class: "empty" }, NOT_REPORTED)]));
  d.open = cardOpen.get(title) ?? false;
  // toggle fires asynchronously, also for changes made here; a replaced view no longer counts
  d.addEventListener("toggle", () => {
    if (d.isConnected) cardOpen.set(title, d.open);
  });
  return d;
}

function colunits(meta: Obj): Node | null {
  const parts: HTMLElement[] = [];
  for (const section of ["small_molecule", "small_molecule_feature", "small_molecule_evidence"]) {
    const key = `colunit-${section}`;
    const rows: Rows = list(meta[key]).filter(isObj).map((c) => [str(c.column_name) ?? "?", param(c.param)]);
    const dl = fields(rows);
    if (dl) parts.push(el("div", { class: "mtd-item" }, el("h4", {}, key), dl));
  }
  return parts.length ? el("div", { class: "mtd-group" }, el("h3", {}, "Column units"), ...parts) : null;
}

/** Study variable id to the groups that list it, in group order. */
function groupsBySv(meta: Obj): Map<number, Obj[]> {
  const out = new Map<number, Obj[]>();
  for (const g of list(meta.study_variable_group).filter(isObj)) {
    for (const r of list(g.study_variable_refs)) {
      const id = typeof r === "number" ? r : isObj(r) && typeof r.id === "number" ? r.id : null;
      if (id === null) continue;
      const l = out.get(id) ?? [];
      if (!l.includes(g)) l.push(g);
      out.set(id, l);
    }
  }
  return out;
}

function cards(m: ViewModel): HTMLDetailsElement[] {
  const meta = m.meta as Obj;
  const svGroups = groupsBySv(meta);
  const groupLink = (g: Obj) => {
    const name = isObj(g.parameter) ? str(g.parameter.name) : null;
    return refLink("study_variable_group", g, name ? `study_variable_group[${String(g.id)}] (${name})` : undefined);
  };
  return [
    card(
      "Study",
      fields([
        ["Title", str(meta.title)],
        ["Description", str(meta.description)],
      ]),
      group("Contacts", "contact", meta.contact, (c) => [
        ["Name", str(c.name)],
        ["Affiliation", str(c.affiliation)],
        ["E-mail", str(c.email)],
        ["ORCID", uri(c.orcid)],
      ]),
      group("Publications", "publication", meta.publication, (p) => [["Items", join(list(p.publicationItems).map(publicationItem), " | ")]]),
      group("URIs", "uri", meta.uri, (u) => [["URI", uri(u.value)]]),
      group("External study URIs", "external_study_uri", meta.external_study_uri, (u) => [["URI", uri(u.value)]]),
    ),
    card(
      "Samples & design",
      group("Samples", "sample", meta.sample, (s) => [
        ["Name", str(s.name)],
        ["Description", str(s.description)],
        ["Species", params(s.species)],
        ["Tissue", params(s.tissue)],
        ["Cell type", params(s.cell_type)],
        ["Disease", params(s.disease)],
        ["Custom", params(s.custom)],
      ]),
      group("Assays", "assay", meta.assay, (a) => [
        ["Name", str(a.name)],
        ["Sample", refLink("sample", a.sample_ref)],
        ["MS runs", refs("ms_run", a.ms_run_ref)],
        ["External URI", uri(a.external_uri)],
        ["Custom", params(a.custom)],
      ]),
      group("Study variables", "study_variable", meta.study_variable, (s) => [
        ["Name", str(s.name)],
        ["Description", str(s.description)],
        ["Assays", refs("assay", s.assay_refs)],
        ["Average function", param(s.average_function)],
        ["Variation function", param(s.variation_function)],
        ["Factors", params(s.factors)],
        ["Groups", typeof s.id === "number" ? join((svGroups.get(s.id) ?? []).map(groupLink)) : null],
      ]),
      group("Study variable groups", "study_variable_group", meta.study_variable_group, (g) => [
        ["Parameter", param(g.parameter)],
        ["Description", str(g.description)],
        ["Type", param(g.type)],
        ["Datatype", str(g.datatype)],
        ["Unit", param(g.unit)],
        ["Study variables", refs("study_variable", g.study_variable_refs)],
      ]),
    ),
    card(
      "MS runs & instruments",
      group("MS runs", "ms_run", meta.ms_run, (r) => [
        ["Name", str(r.name)],
        ["Location", uri(r.location)],
        ["Instrument", refLink("instrument", r.instrument_ref)],
        ["Format", param(r.format)],
        ["ID format", param(r.id_format)],
        ["Fragmentation method", params(r.fragmentation_method)],
        ["Scan polarity", params(r.scan_polarity)],
        ["Hash", str(r.hash)],
        ["Hash method", param(r.hash_method)],
        ["USI", str(r.usi_identifier)],
      ]),
      group("Instruments", "instrument", meta.instrument, (i) => [
        ["Name", param(i.name)],
        ["Source", param(i.source)],
        ["Analyzer", params(i.analyzer)],
        ["Detector", param(i.detector)],
      ]),
    ),
    card(
      "Processing",
      group("Sample processing", "sample_processing", meta.sample_processing, (s) => [["Steps", params(s.sampleProcessing)]]),
      group("Software", "software", meta.software, (s) => [
        ["Software", param(s.parameter)],
        ["Settings", texts(s.setting)],
      ]),
      paramGroup("Derivatization agents", "derivatization_agent", meta.derivatization_agent),
    ),
    card(
      "Quantification",
      fields([
        ["Quantification method", param(meta.quantification_method)],
        ["SML quantification unit", param(meta["small_molecule-quantification_unit"])],
        ["SMF quantification unit", param(meta["small_molecule_feature-quantification_unit"])],
        ["SME quantification unit", param(meta["small_molecule_evidence-quantification_unit"])],
      ]),
    ),
    card(
      "Identification",
      group("Databases", "database", meta.database, (d) => [
        ["Database", param(d.param)],
        ["Prefix", str(d.prefix)],
        ["Version", str(d.version)],
        ["URI", uri(d.uri)],
      ]),
      paramGroup("ID confidence measures", "id_confidence_measure", meta.id_confidence_measure),
      fields([["Identification reliability", param(meta["small_molecule-identification_reliability"])]]),
    ),
    card(
      "CVs, colunits & custom",
      group("Controlled vocabularies", "cv", meta.cv, (c) => [
        ["Label", str(c.label)],
        ["Full name", str(c.full_name)],
        ["Version", str(c.version)],
        ["URI", uri(c.uri)],
      ]),
      colunits(meta),
      paramGroup("Custom parameters", "custom", meta.custom),
    ),
  ];
}

/** The Metadata view; with element and index, that element is highlighted and scrolled to. */
export function renderMetadata(m: ViewModel, element?: string, index?: number): Node {
  hookPrinting();
  const all = cards(m);
  const firstTitle = all[0]?.querySelector(":scope > summary > h2")?.textContent ?? "";
  if (all.length && !cardOpen.has(firstTitle)) all[0].open = true;
  const root = el("div", { class: "metadata" }, ...all);
  if (element === undefined || index === undefined) return root;
  const anchor = `mtd-${element}-${index}`;
  const target = Array.from(root.querySelectorAll<HTMLElement>(".mtd-item")).find((n) => n.getAttribute("id") === anchor);
  if (!target) {
    root.prepend(el("p", { class: "hint" }, `${element}[${index}] is not in this file.`));
    return root;
  }
  const holder = target.closest("details");
  if (holder) holder.open = true;
  target.classList.add("highlight");
  target.setAttribute("aria-current", "true");
  // the caller attaches the view after this returns; scroll once it is in the document
  queueMicrotask(() => {
    if (typeof target.scrollIntoView === "function") target.scrollIntoView({ block: "center" });
  });
  return root;
}
