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
import { buildModel, type ReportData, type ViewModel } from "../data/model";
import { bridgeVersion, listenForHost, postRoute, setHash } from "../embed";
import { formatHash, parseHash, type Route } from "../router";
import { buildSearchIndex, search, type SearchHit, type SearchIndex } from "../search";
import { el, link } from "./dom";
import { countLevels, renderMessages } from "./messages";
import { PagedTable, type Column } from "./table";
import { smeColumns, smfColumns, smlColumns } from "./tables";

export interface DetailRenderers {
  sml(m: ViewModel, id: number): Node;
  smf(m: ViewModel, id: number): Node;
  sme(m: ViewModel, id: number): Node;
  overview(m: ViewModel): Node;
  metadata(m: ViewModel, element?: string, index?: number): Node;
}

type View = Route["view"];
type Section = "sml" | "smf" | "sme";
type Row = Record<string, unknown>;
type Crumb = { view: Section; id: number };
/** Where a navigation came from; decides what happens to the breadcrumb trail. */
type Origin = "nav" | "detail" | "crumb" | "external";

const SECTIONS: readonly Section[] = ["sml", "smf", "sme"];
const PREFIX: Record<Section, string> = { sml: "SML", smf: "SMF", sme: "SME" };
const TABS: ReadonlyArray<[View, string]> = [
  ["overview", "Overview"],
  ["metadata", "Metadata"],
  ["sml", "Summary (SML)"],
  ["smf", "Features (SMF)"],
  ["sme", "Evidence (SME)"],
  ["messages", "Messages"],
];
const GROUPS: ReadonlyArray<[SearchHit["kind"], string]> = [
  ["sml", "Summary"],
  ["smf", "Features"],
  ["sme", "Evidence"],
  ["metadata", "Metadata"],
];
const TRAIL_KEY_PREFIX = "mztab-report-trail:";
const SEARCH_DEBOUNCE_MS = 150;
const NO_MODEL = "No model: the file has structural errors";

const placeholders: DetailRenderers = {
  sml: (_m, id) => el("div", { class: "placeholder" }, el("h2", {}, `SML ${id}`)),
  smf: (_m, id) => el("div", { class: "placeholder" }, el("h2", {}, `SMF ${id}`)),
  sme: (_m, id) => el("div", { class: "placeholder" }, el("h2", {}, `SME ${id}`)),
  overview: (m) => el("section", { class: "placeholder" }, el("h2", {}, "Overview"), el("p", {}, `${m.sml.size} SML · ${m.smf.size} SMF · ${m.sme.size} SME`)),
  metadata: (_m, element, index) =>
    el("section", { class: "placeholder" }, el("h2", {}, "Metadata"), element !== undefined ? el("p", {}, `${element}[${index}]`) : null),
};
let renderers: DetailRenderers = { ...placeholders };

/** Registers detail/overview/metadata renderers; unspecified ones keep their current renderer. */
export function setDetailRenderers(r: Partial<DetailRenderers>): void {
  renderers = { ...renderers, ...r };
}

/** Restores the placeholder renderers (for tests). */
export function resetDetailRenderers(): void {
  renderers = { ...placeholders };
}

const isSection = (v: string): v is Section => (SECTIONS as readonly string[]).includes(v);
const crumbLabel = (c: Crumb) => `${PREFIX[c.view]} ${c.id}`;
const groupDigits = (n: number) => String(n).replace(/\B(?=(\d{3})+(?!\d))/g, " ");
const plural = (n: number, word: string) => `${n} ${word}${n === 1 ? "" : "s"}`;

function safeRender(f: () => Node): Node {
  try {
    return f();
  } catch (e) {
    console.error(e);
    return el("p", { class: "render-error", role: "alert" }, `This panel could not be rendered: ${e instanceof Error ? e.message : String(e)}`);
  }
}

function hitRoute(hit: SearchHit): Route {
  if (hit.kind !== "metadata") return { view: hit.kind, id: Number(hit.id) };
  // metadata hit ids are "<element>/<index>"; the router validates both parts
  const r = parseHash(`#/mtd/${String(hit.id)}`);
  return r.view === "metadata" ? r : { view: "metadata" };
}

/** Only one app per page: a new mount drops the listeners of the previous one. */
let active: AbortController | null = null;

/** Drops the listeners of the mounted app, e.g. after its mount failed. */
export function unmountApp(): void {
  active?.abort();
  active = null;
}

export function mountApp(root: HTMLElement, data: ReportData): void {
  active?.abort();
  active = new AbortController();
  const signal = active.signal;
  const m = buildModel(data);
  const ix: SearchIndex | null = m.hasModel ? buildSearchIndex(m) : null;
  const rows: Record<Section, Map<number, unknown>> = { sml: m.sml, smf: m.smf, sme: m.sme };

  const enabled = (v: View): boolean => v === "messages" || (m.hasModel && (isSection(v) ? rows[v].size > 0 : true));
  const normalise = (r: Route): Route => (enabled(r.view) ? r : m.hasModel ? { view: "overview" } : { view: "messages" });

  // ---- breadcrumb trail ----------------------------------------------------------------
  // The trail holds row routes (#/sml|smf|sme/<id>) only and lives in sessionStorage, so a reload
  // keeps it. Rules, by where the navigation came from:
  //  - nav (tab, search hit, table row): reset to just the target ([] if it is not a row route);
  //  - detail (a route link clicked inside the detail panel): if the target is already on the
  //    trail, cut the trail after it, else push it;
  //  - crumb (a breadcrumb clicked): cut the trail after it;
  //  - external (back/forward, typed hash, page load, any other link): if the target is on the
  //    trail cut after it (so Back walks back along the trail), else reset to just the target.
  //    Forward after Back therefore resets the trail to the target, which is no longer on it.
  // Routes that are not rows (overview, metadata, messages) leave the trail alone, except nav.
  // A row id that is not in the file is never added (and nothing is persisted for it).
  // The storage key is scoped to this report, so two reports in one tab keep separate trails.
  const trailKey = `${TRAIL_KEY_PREFIX}${m.info.generated}:${m.info.source_file ?? ""}`;
  let trail: Crumb[] = loadTrail();
  function loadTrail(): Crumb[] {
    try {
      const t: unknown = JSON.parse(sessionStorage.getItem(trailKey) ?? "[]");
      if (!Array.isArray(t)) return [];
      return t.filter((c): c is Crumb => typeof c === "object" && c !== null && isSection(c.view) && rows[c.view as Section].has(c.id));
    } catch {
      return [];
    }
  }
  function updateTrail(r: Route, origin: Origin): void {
    const target: Crumb | null = isSection(r.view) && "id" in r && r.id !== undefined ? { view: r.view, id: r.id } : null;
    if (target !== null && !rows[target.view].has(target.id)) return;
    if (target === null) {
      if (origin === "nav") trail = [];
    } else {
      const at = trail.findIndex((c) => c.view === target.view && c.id === target.id);
      if (origin === "nav") trail = [target];
      else if (at >= 0) trail = trail.slice(0, at + 1);
      else trail = origin === "detail" ? [...trail, target] : [target];
    }
    try {
      sessionStorage.setItem(trailKey, JSON.stringify(trail));
    } catch {
      // storage unavailable (e.g. disabled for file://): the trail lives for this page only
    }
  }

  // ---- header ---------------------------------------------------------------------------
  const title = typeof m.meta["title"] === "string" && m.meta["title"] !== "" ? (m.meta["title"] as string) : (m.info.source_file ?? "mzTab-M report");
  const levels = countLevels(m.messages);
  const headerMain = el(
    "div",
    { class: "header-main" },
    el("h1", { class: "title" }, title),
    m.info.mztab_version ? el("span", { class: "version" }, `mzTab-M ${m.info.mztab_version}`) : null,
    m.hasModel ? el("span", { class: "counts" }, SECTIONS.map((s) => `${groupDigits(rows[s].size)} ${PREFIX[s]}`).join(" · ")) : null,
    levels.error > 0 ? el("a", { class: "badge badge-error", href: formatHash({ view: "messages" }) }, `⚠ ${plural(levels.error, "error")}`) : null,
    levels.warn > 0 ? el("a", { class: "badge badge-warn", href: formatHash({ view: "messages" }) }, plural(levels.warn, "warning")) : null,
  );
  const header = el("header", { class: "app-header" }, headerMain, searchBox());

  let banner: HTMLElement | null = null;
  if (!m.hasModel) banner = el("div", { class: "banner banner-error", role: "alert" }, NO_MODEL);
  else if (levels.error > 0) {
    banner = el("div", { class: "banner banner-error", role: "alert" }, `The file has ${plural(levels.error, "validation error")}. See `, link({ view: "messages" }, "Messages"), ".");
  }

  // ---- tabs -----------------------------------------------------------------------------
  const tabs = new Map<View, HTMLButtonElement>();
  const tablist = el("nav", { class: "tabs", role: "tablist", "aria-label": "Sections" });
  for (const [view, label] of TABS) {
    const on = enabled(view);
    const count = isSection(view) ? (on ? groupDigits(rows[view].size) : "—") : view === "messages" ? String(m.messages.length) : on ? null : "—";
    const b = el("button", { type: "button", role: "tab", id: `tab-${view}`, "data-view": view, "aria-controls": "view-panel", "aria-selected": "false", "aria-disabled": String(!on), tabindex: "-1" }, label, count === null ? null : el("span", { class: "tab-count" }, count));
    b.addEventListener("click", () => {
      if (enabled(view)) navigate({ view } as Route, "nav");
    });
    tabs.set(view, b);
    tablist.appendChild(b);
  }
  tablist.addEventListener("keydown", (e) => {
    const order = TABS.map(([v]) => v).filter(enabled);
    const cur = order.indexOf((e.target as HTMLElement).getAttribute("data-view") as View);
    const next = e.key === "ArrowRight" ? cur + 1 : e.key === "ArrowLeft" ? cur - 1 : e.key === "Home" ? 0 : e.key === "End" ? order.length - 1 : null;
    if (next === null || cur < 0) return;
    e.preventDefault();
    tabs.get(order[(next + order.length) % order.length])!.focus();
  });

  const main = el("main", { id: "view-panel", role: "tabpanel" });
  root.replaceChildren(...(banner ? [header, banner, tablist, main] : [header, tablist, main]));

  // ---- views ----------------------------------------------------------------------------
  interface SectionView {
    element: HTMLElement;
    table: PagedTable<Row>;
    crumbs: HTMLElement;
    detail: HTMLElement;
  }
  const sectionViews = new Map<Section, SectionView>();
  let messagesView: HTMLElement | null = null;

  function sectionView(s: Section): SectionView {
    let v = sectionViews.get(s);
    if (v) return v;
    const rowId = (r: Row) => r[`${s}_id`] as number;
    const onSelect = (r: Row) => navigate({ view: s, id: rowId(r) }, "nav");
    // SmlRow/SmfRow/SmeRow are all Rows; the columns only read the row they were made for.
    const cols = (s === "sml" ? smlColumns(m) : s === "smf" ? smfColumns(m) : smeColumns(m)) as unknown as Column<Row>[];
    const table = new PagedTable([...rows[s].values()] as Row[], cols, { onSelect, rowId });
    const crumbs = el("nav", { class: "breadcrumbs", "aria-label": "Trace path" });
    const detail = el("div", { class: "detail-body" });
    crumbs.addEventListener("click", (e) => followLink(e, "crumb"));
    detail.addEventListener("click", (e) => followLink(e, "detail"));
    const element = el("div", { class: "split" }, el("div", { class: "table-pane" }, table.element), el("aside", { class: "detail-pane", "aria-label": "Details" }, crumbs, detail));
    v = { element, table, crumbs, detail };
    sectionViews.set(s, v);
    return v;
  }

  /** In-report links inside the detail panel or breadcrumbs go through navigate (plain clicks only). */
  function followLink(e: MouseEvent, origin: Origin): void {
    const a = (e.target as Element | null)?.closest("a");
    const href = a?.getAttribute("href");
    if (!href || !href.startsWith("#/") || e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
    e.preventDefault();
    navigate(parseHash(href), origin);
  }

  function renderCrumbs(target: HTMLElement, current: Route): void {
    const parts: (Node | string)[] = [];
    const last = trail[trail.length - 1];
    const lastIsCurrent = last !== undefined && current.view === last.view && "id" in current && current.id === last.id;
    trail.forEach((c, i) => {
      if (i > 0) parts.push(el("span", { class: "sep", "aria-hidden": "true" }, " › "));
      parts.push(i === trail.length - 1 && lastIsCurrent ? el("span", { class: "crumb", "aria-current": "page" }, crumbLabel(c)) : el("a", { class: "crumb", href: formatHash(c) }, crumbLabel(c)));
    });
    target.replaceChildren(...parts);
  }

  function show(r: Route): void {
    for (const [v, b] of tabs) {
      const sel = v === r.view;
      b.setAttribute("aria-selected", String(sel));
      b.setAttribute("tabindex", sel ? "0" : "-1");
    }
    main.setAttribute("aria-labelledby", `tab-${r.view}`);
    if (r.view === "messages") {
      messagesView ??= renderMessages(m.messages);
      main.replaceChildren(messagesView);
    } else if (r.view === "overview") {
      main.replaceChildren(safeRender(() => renderers.overview(m)));
    } else if (r.view === "metadata") {
      main.replaceChildren(safeRender(() => renderers.metadata(m, r.element, r.index)));
    } else {
      const v = sectionView(r.view);
      // Re-attaching the same view would drop keyboard focus from its table.
      if (main.childNodes.length !== 1 || main.firstChild !== v.element) main.replaceChildren(v.element);
      const s = r.view;
      if (r.id !== undefined && rows[s].has(r.id)) {
        const id = r.id;
        v.table.reveal(id);
        v.detail.replaceChildren(safeRender(() => renderers[s](m, id)));
      } else {
        v.table.clearSelection();
        v.detail.replaceChildren(el("p", { class: "hint" }, r.id === undefined ? "Select a row to see its details." : `${PREFIX[s]} ${r.id} is not in this file.`));
      }
      renderCrumbs(v.crumbs, r);
    }
  }

  // ---- routing --------------------------------------------------------------------------
  let lastHash = "";
  function apply(r: Route, origin: Origin): string {
    const route = normalise(r);
    updateTrail(route, origin);
    show(route);
    lastHash = formatHash(route);
    postRoute(lastHash);
    return lastHash;
  }
  function navigate(r: Route, origin: Origin): void {
    const hash = apply(r, origin);
    if (location.hash !== hash) setHash(hash);
  }
  function applyLocation(): void {
    const hash = apply(parseHash(location.hash), "external");
    if (location.hash === hash) return;
    try {
      history.replaceState(history.state, "", hash);
    } catch {
      // some engines refuse history updates for file: URLs; the view is rendered, only the URL lags
    }
  }
  function onHashChange(): void {
    if (location.hash !== lastHash) applyLocation();
  }
  window.addEventListener("hashchange", onHashChange, { signal });
  // Route bridge version 2 (#333): once the host opts in, other in-report links (e.g. the message
  // badges) go through navigate too, so that no view change adds a history entry of its own.
  root.addEventListener(
    "click",
    (e) => {
      if (!e.defaultPrevented && bridgeVersion() === 2) followLink(e, "nav");
    },
    { signal },
  );
  listenForHost(() => postRoute(lastHash), window, signal);
  // Always render once at mount, also when the URL has no fragment (lastHash and location.hash both "").
  applyLocation();

  // ---- search ---------------------------------------------------------------------------
  function searchBox(): HTMLElement {
    const input = el("input", { type: "search", class: "search-input", placeholder: "Search… (name, formula, id, mz:760.585±10ppm)", "aria-label": "Search", role: "combobox", "aria-expanded": "false", "aria-controls": "search-results", "aria-autocomplete": "list", autocomplete: "off", spellcheck: "false" });
    const list = el("div", { id: "search-results", class: "search-results", role: "listbox", "aria-label": "Search results" });
    list.hidden = true;
    input.disabled = ix === null;
    let hits: SearchHit[] = [];
    let options: HTMLElement[] = [];
    let current = -1;
    let timer: ReturnType<typeof setTimeout> | undefined;
    signal.addEventListener("abort", () => clearTimeout(timer));

    const close = () => {
      clearTimeout(timer);
      list.hidden = true;
      list.replaceChildren();
      options = [];
      current = -1;
      input.setAttribute("aria-expanded", "false");
      input.removeAttribute("aria-activedescendant");
    };
    const run = () => {
      clearTimeout(timer);
      timer = undefined;
      const q = input.value;
      if (ix === null || q.trim() === "") return close();
      hits = search(ix, q);
      options = [];
      current = -1;
      input.removeAttribute("aria-activedescendant");
      const groups: HTMLElement[] = [];
      for (const [kind, heading] of GROUPS) {
        const group = el("div", { role: "group", "aria-label": heading }, el("div", { class: "group-label", "aria-hidden": "true" }, heading));
        hits.forEach((h, i) => {
          if (h.kind !== kind) return;
          const name = kind === "metadata" ? String(h.id).replace("/", "[") + "]" : `${PREFIX[kind as Section]} ${h.id}`;
          const opt = el("div", { role: "option", id: `search-opt-${i}`, "data-hit": String(i), "aria-selected": "false", class: "search-option" }, el("span", { class: "hit-id" }, name), " ", el("span", { class: "hit-label" }, h.label), " ", el("span", { class: "hit-field" }, h.field));
          options.push(opt);
          group.appendChild(opt);
        });
        if (group.childElementCount > 1) groups.push(group);
      }
      list.replaceChildren(...(groups.length ? groups : [el("div", { class: "no-hits" }, "No matches")]));
      list.hidden = false;
      input.setAttribute("aria-expanded", "true");
    };
    const choose = (opt: HTMLElement | undefined) => {
      const hit = opt ? hits[Number(opt.getAttribute("data-hit"))] : undefined;
      close();
      if (hit) navigate(hitRoute(hit), "nav");
    };
    const move = (delta: number) => {
      if (options.length === 0) return;
      options[current]?.setAttribute("aria-selected", "false");
      current = (current + delta + options.length) % options.length;
      const opt = options[current];
      opt.setAttribute("aria-selected", "true");
      input.setAttribute("aria-activedescendant", opt.id);
      opt.scrollIntoView?.({ block: "nearest" });
    };

    input.addEventListener("input", () => {
      clearTimeout(timer);
      timer = setTimeout(run, SEARCH_DEBOUNCE_MS);
    });
    input.addEventListener("keydown", (e) => {
      if (timer !== undefined && (e.key === "Enter" || e.key === "ArrowDown" || e.key === "ArrowUp")) run();
      if (e.key === "ArrowDown" || e.key === "ArrowUp") {
        e.preventDefault();
        move(e.key === "ArrowDown" ? 1 : -1);
      } else if (e.key === "Enter") {
        e.preventDefault();
        choose(options[Math.max(current, 0)]);
      } else if (e.key === "Escape") close();
    });
    input.addEventListener("blur", close);
    // Keep focus in the input while a result is clicked, so blur does not close the list first.
    list.addEventListener("mousedown", (e) => e.preventDefault());
    list.addEventListener("click", (e) => choose(((e.target as Element).closest("[role=option]") as HTMLElement | null) ?? undefined));
    return el("div", { class: "search" }, input, list);
  }
}
