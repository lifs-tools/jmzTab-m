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
import { el, fmtNum } from "./dom";

export interface Column<T> {
  key: string;
  label: string;
  /** Used for sorting, filtering and (without `render`) for the cell text. */
  value: (r: T) => string | number | null;
  render?: (r: T) => Node;
  numeric?: boolean;
  /** Defaults to true. Hidden columns can be shown with the column chooser. */
  defaultVisible?: boolean;
  /**
   * The values the column can hold. With choices, the column is filtered by picking any number
   * of them from a dropdown (matched against the display text) instead of typing a substring.
   */
  choices?: string[];
}

export interface PagedTableOptions<T> {
  pageSize?: number;
  onSelect?: (r: T) => void;
  rowId: (r: T) => number;
}

export const PAGE_SIZES = [25, 100, 500];
export const DEFAULT_PAGE_SIZE = 100;

/** Display text of a cell value; missing and special numbers read as in the file. */
export function cellText(v: string | number | null): string {
  if (v === null) return "null";
  return typeof v === "number" ? fmtNum(v) : v;
}

const collator = new Intl.Collator(undefined, { numeric: true, sensitivity: "base" });

function isMissing(v: string | number | null): boolean {
  return v === null || v === "" || (typeof v === "number" && Number.isNaN(v));
}

/** Missing values (null, NaN, "") sort last in either direction. */
function compare(a: string | number | null, b: string | number | null, dir: number): number {
  const ma = isMissing(a);
  const mb = isMissing(b);
  if (ma || mb) return ma === mb ? 0 : ma ? 1 : -1;
  let c: number;
  if (typeof a === "number" && typeof b === "number") c = a < b ? -1 : a > b ? 1 : 0;
  else c = collator.compare(String(a), String(b));
  return c * dir;
}

let tableSeq = 0;
let dismissHooked = false;

/**
 * Closes an open choice dropdown when the pointer is pressed, or the keyboard focus lands, outside
 * it. (Not on focusout: pressing a label blurs the focused control first, with no related target,
 * which would close the list before the click picks the choice.) One pair of listeners serves all tables.
 */
function hookChoiceDismissal(): void {
  if (dismissHooked || typeof document.addEventListener !== "function") return;
  dismissHooked = true;
  const close = (e: Event) => {
    const target = e.target instanceof Node ? e.target : null;
    for (const d of document.querySelectorAll<HTMLDetailsElement>("details.choice-filter[open]")) {
      if (!(target && d.contains(target))) d.open = false;
    }
  };
  document.addEventListener("pointerdown", close, true);
  document.addEventListener("focusin", close, true);
}

/** Links and controls inside a cell keep their own click/Enter behaviour. */
function isInteractive(t: EventTarget | null): boolean {
  return t instanceof Element && t.closest("a, button, input, select, textarea, summary") !== null;
}

/**
 * A sortable, filterable table that keeps only the current page of rows in the DOM.
 * Page numbers in the API are 1-based.
 */
export class PagedTable<T> {
  readonly element: HTMLElement;
  private readonly rows: T[];
  private readonly cols: Column<T>[];
  private readonly opts: PagedTableOptions<T>;
  private readonly index = new Map<number, number>();
  private readonly textCache = new Map<string, string[]>();
  /** Lowercased, trimmed needles used for matching. */
  private readonly filters = new Map<string, string>();
  /** The filter text as typed, shown in the filter inputs. */
  private readonly filterText = new Map<string, string>();
  /** The picked choices of each choice column (lowercased); a column with none picked is not filtered. */
  private readonly picks = new Map<string, Set<string>>();
  private readonly visible: Set<string>;
  private readonly uid = ++tableSeq;
  private view: number[] = [];
  private page = 0;
  private pageSize: number;
  private sort: { key: string; dir: "asc" | "desc" } | null = null;
  private selected: number | null = null;
  private readonly thead = el("thead");
  private readonly tbody = el("tbody");
  private readonly status = el("span", { class: "pager-status", "aria-live": "polite" });
  private readonly prev = el("button", { type: "button", class: "pager-prev" }, "‹ Prev");
  private readonly next = el("button", { type: "button", class: "pager-next" }, "Next ›");

  constructor(rows: T[], cols: Column<T>[], opts: PagedTableOptions<T>) {
    this.rows = rows;
    this.cols = cols;
    this.opts = opts;
    this.pageSize = opts.pageSize ?? DEFAULT_PAGE_SIZE;
    rows.forEach((r, i) => this.index.set(opts.rowId(r), i));
    this.visible = new Set(cols.filter((c) => c.defaultVisible !== false).map((c) => c.key));

    this.element = el(
      "div",
      { class: "paged-table" },
      el("div", { class: "table-toolbar" }, this.pageSizeSelect(), this.columnChooser()),
      el("div", { class: "table-scroll" }, el("table", { class: "data" }, this.thead, this.tbody)),
      el("div", { class: "pager" }, this.prev, this.status, this.next),
    );
    this.prev.addEventListener("click", () => this.goToPage(this.page));
    this.next.addEventListener("click", () => this.goToPage(this.page + 2));
    this.tbody.addEventListener("click", (e) => this.selectFromEvent(e));
    this.tbody.addEventListener("keydown", (e) => {
      if ((e.key === "Enter" || e.key === " ") && !isInteractive(e.target)) {
        e.preventDefault();
        this.selectFromEvent(e);
      }
    });
    this.recompute();
    this.renderHead();
    this.renderBody();
  }

  get pageCount(): number {
    return Math.max(1, Math.ceil(this.view.length / this.pageSize));
  }

  get selectedId(): number | null {
    return this.selected;
  }

  /** Case-insensitive substring filter on the column's display text; "" removes it. */
  setFilter(colKey: string, text: string): void {
    const needle = text.trim().toLowerCase();
    if (needle === "") {
      this.filters.delete(colKey);
      this.filterText.delete(colKey);
    } else {
      this.filters.set(colKey, needle);
      this.filterText.set(colKey, text);
    }
    for (const input of this.thead.querySelectorAll<HTMLInputElement>("input[data-filter]")) {
      if (input.getAttribute("data-filter") === colKey && input.value !== text) input.value = text;
    }
    this.page = 0;
    this.recompute();
    this.renderBody();
  }

  /** Keeps the rows whose display text is one of `values` (a choice column); none removes the filter. */
  setChoiceFilter(colKey: string, values: Iterable<string>): void {
    if (!this.cols.find((c) => c.key === colKey)?.choices) return;
    const picked = new Set(Array.from(values, (v) => v.toLowerCase()));
    if (picked.size === 0) this.picks.delete(colKey);
    else this.picks.set(colKey, picked);
    this.syncChoices();
    this.page = 0;
    this.recompute();
    this.renderBody();
  }

  sortBy(colKey: string, dir: "asc" | "desc"): void {
    if (!this.cols.some((c) => c.key === colKey)) return;
    this.sort = { key: colKey, dir };
    this.recompute();
    this.renderHead();
    this.renderBody();
  }

  goToPage(n: number): void {
    this.page = Math.min(Math.max(Math.trunc(n) - 1, 0), this.pageCount - 1);
    this.renderBody();
  }

  /** Shows the page holding row `id` (clearing filters that hide it) and marks it selected. */
  reveal(id: number): void {
    const i = this.index.get(id);
    if (i === undefined) return;
    let pos = this.view.indexOf(i);
    if (pos < 0) {
      this.filters.clear();
      this.filterText.clear();
      this.picks.clear();
      for (const input of this.thead.querySelectorAll<HTMLInputElement>("input[data-filter]")) input.value = "";
      this.syncChoices();
      this.recompute();
      pos = this.view.indexOf(i);
    }
    this.selected = id;
    const page = Math.floor(pos / this.pageSize);
    if (page === this.page && this.tbody.querySelector(`tr[data-id="${id}"]`)) this.markSelected();
    else {
      this.page = page;
      this.renderBody();
    }
    this.tbody.querySelector<HTMLElement>("tr.selected")?.scrollIntoView?.({ block: "nearest" });
  }

  clearSelection(): void {
    this.selected = null;
    this.markSelected();
  }

  /** Updates the selection marks on the rendered rows (no re-render, so focus stays put). */
  private markSelected(): void {
    for (const tr of this.tbody.querySelectorAll("tr[data-id]")) {
      const sel = Number(tr.getAttribute("data-id")) === this.selected;
      tr.classList.toggle("selected", sel);
      if (sel) tr.setAttribute("aria-current", "true");
      else tr.removeAttribute("aria-current");
    }
  }

  private texts(col: Column<T>): string[] {
    let t = this.textCache.get(col.key);
    if (!t) {
      t = this.rows.map((r) => cellText(col.value(r)).toLowerCase());
      this.textCache.set(col.key, t);
    }
    return t;
  }

  private recompute(): void {
    let idx = this.rows.map((_, i) => i);
    for (const [key, needle] of this.filters) {
      const col = this.cols.find((c) => c.key === key);
      if (!col) continue;
      const t = this.texts(col);
      idx = idx.filter((i) => t[i].includes(needle));
    }
    for (const [key, picked] of this.picks) {
      const col = this.cols.find((c) => c.key === key);
      if (!col) continue;
      const t = this.texts(col);
      idx = idx.filter((i) => picked.has(t[i]));
    }
    const col = this.sort && this.cols.find((c) => c.key === this.sort!.key);
    if (col) {
      const values = this.rows.map((r) => col.value(r));
      const dir = this.sort!.dir === "asc" ? 1 : -1;
      idx.sort((a, b) => compare(values[a], values[b], dir));
    }
    this.view = idx;
  }

  private visibleCols(): Column<T>[] {
    return this.cols.filter((c) => this.visible.has(c.key));
  }

  private renderHead(): void {
    // The header is rebuilt; keep keyboard focus on the sort button that had it.
    const focused = document.activeElement;
    const focusKey = focused && this.thead.contains(focused) ? focused.getAttribute("data-col") : null;
    const cols = this.visibleCols();
    const heads = cols.map((c) => {
      const btn = el("button", { type: "button", class: "sort", "data-col": c.key }, c.label);
      btn.addEventListener("click", () => {
        const asc = this.sort?.key === c.key && this.sort.dir === "asc";
        this.sortBy(c.key, asc ? "desc" : "asc");
      });
      const th = el("th", c.numeric ? { scope: "col", class: "num" } : { scope: "col" }, btn);
      if (this.sort?.key === c.key) th.setAttribute("aria-sort", this.sort.dir === "asc" ? "ascending" : "descending");
      return th;
    });
    const filters = cols.map((c) => {
      if (c.choices) return el("td", {}, this.choiceFilter(c, c.choices));
      const input = el("input", { type: "text", class: "filter", "data-filter": c.key, "aria-label": `Filter ${c.label}`, placeholder: "filter" });
      input.value = this.filterText.get(c.key) ?? "";
      input.addEventListener("input", () => this.setFilter(c.key, input.value));
      return el("td", {}, input);
    });
    this.thead.replaceChildren(el("tr", {}, ...heads), el("tr", { class: "filters" }, ...filters));
    if (focusKey !== null) {
      for (const b of this.thead.querySelectorAll<HTMLElement>("button.sort")) if (b.getAttribute("data-col") === focusKey) b.focus();
    }
  }

  private renderBody(): void {
    // The rows are rebuilt; if a row had keyboard focus, move it to the selected row (or the same row).
    const focused = document.activeElement;
    const focusedRow = focused && this.tbody.contains(focused) ? focused.closest("tr[data-id]")?.getAttribute("data-id") ?? null : null;
    const hadFocus = focused !== null && this.tbody.contains(focused);
    const cols = this.visibleCols();
    if (this.page > this.pageCount - 1) this.page = this.pageCount - 1;
    const start = this.page * this.pageSize;
    const trs = this.view.slice(start, start + this.pageSize).map((i) => {
      const r = this.rows[i];
      const id = this.opts.rowId(r);
      const tr = el("tr", this.opts.onSelect ? { "data-id": String(id), tabindex: "0", class: "selectable" } : { "data-id": String(id) });
      if (id === this.selected) {
        tr.classList.add("selected");
        tr.setAttribute("aria-current", "true");
      }
      for (const c of cols) {
        tr.appendChild(el("td", c.numeric ? { class: "num" } : {}, c.render ? c.render(r) : cellText(c.value(r))));
      }
      return tr;
    });
    if (trs.length === 0) {
      trs.push(el("tr", { class: "empty" }, el("td", { colspan: String(Math.max(cols.length, 1)) }, "No rows")));
    }
    this.tbody.replaceChildren(...trs);
    if (hadFocus) {
      const target =
        this.tbody.querySelector<HTMLElement>("tr.selected[tabindex]") ??
        (focusedRow !== null ? this.tbody.querySelector<HTMLElement>(`tr[data-id="${focusedRow}"][tabindex]`) : null) ??
        this.tbody.querySelector<HTMLElement>("tr[tabindex]");
      target?.focus();
    }
    this.status.textContent = `Page ${this.page + 1} of ${this.pageCount} (${this.view.length} rows)`;
    this.prev.disabled = this.page === 0;
    this.next.disabled = this.page >= this.pageCount - 1;
  }

  private selectFromEvent(e: Event): void {
    if (isInteractive(e.target)) return;
    const target = e.target as Element | null;
    const tr = target?.closest("tr[data-id]");
    if (!tr) return;
    const i = this.index.get(Number(tr.getAttribute("data-id")));
    if (i !== undefined) this.opts.onSelect?.(this.rows[i]);
  }

  private pageSizeSelect(): HTMLElement {
    const id = `page-size-${this.uid}`;
    const sel = el("select", { class: "page-size", id });
    for (const n of PAGE_SIZES) sel.appendChild(el("option", { value: String(n) }, String(n)));
    sel.value = String(this.pageSize);
    sel.addEventListener("change", () => {
      const n = Number(sel.value);
      if (!PAGE_SIZES.includes(n)) return;
      const first = this.page * this.pageSize;
      this.pageSize = n;
      this.page = Math.floor(first / n);
      this.renderBody();
    });
    return el("span", { class: "page-size-box" }, el("label", { for: id }, "Rows per page "), sel);
  }

  /**
   * A dropdown of checkboxes, one per choice with its row count; any number can be picked.
   * Escape, or a press or the focus outside it, closes it.
   */
  private choiceFilter(c: Column<T>, choices: string[]): HTMLElement {
    const counts = new Map<string, number>();
    for (const t of this.texts(c)) counts.set(t, (counts.get(t) ?? 0) + 1);
    const picked = this.picks.get(c.key);
    const list = el("div", { class: "choice-list", role: "group", "aria-label": `${c.label} filter` });
    for (const choice of choices) {
      const box = el("input", { type: "checkbox", value: choice });
      box.checked = picked?.has(choice.toLowerCase()) ?? false;
      box.addEventListener("change", () => {
        const values = Array.from(list.querySelectorAll<HTMLInputElement>("input:checked"), (b) => b.value);
        this.setChoiceFilter(c.key, values);
      });
      list.appendChild(el("label", {}, box, ` ${choice} (${counts.get(choice.toLowerCase()) ?? 0})`));
    }
    const summary = el("summary", {});
    const d = el("details", { class: "choice-filter", "data-filter": c.key, "data-label": c.label }, summary, list);
    this.labelChoices(d);
    d.addEventListener("keydown", (e) => {
      if (e.key !== "Escape" || !d.open) return;
      e.preventDefault();
      d.open = false;
      summary.focus();
    });
    hookChoiceDismissal();
    return d;
  }

  /** Shows a choice dropdown's picks ("all" when none) in its summary. */
  private labelChoices(d: HTMLElement): void {
    const picked = Array.from(d.querySelectorAll<HTMLInputElement>("input:checked"), (b) => b.value);
    const text = picked.length ? picked.join(", ") : "all";
    const summary = d.querySelector("summary")!;
    summary.textContent = text;
    summary.setAttribute("aria-label", `Filter ${d.getAttribute("data-label") ?? ""}: ${text}`);
  }

  /** Brings the rendered choice dropdowns in line with the picks. */
  private syncChoices(): void {
    for (const d of this.thead.querySelectorAll<HTMLElement>("details.choice-filter")) {
      const picked = this.picks.get(d.getAttribute("data-filter") ?? "");
      for (const b of d.querySelectorAll<HTMLInputElement>('input[type="checkbox"]')) b.checked = picked?.has(b.value.toLowerCase()) ?? false;
      this.labelChoices(d);
    }
  }

  private columnChooser(): HTMLElement {
    const list = el("div", { class: "column-list" });
    for (const c of this.cols) {
      const box = el("input", { type: "checkbox", "data-col": c.key });
      box.checked = this.visible.has(c.key);
      box.addEventListener("change", () => {
        if (box.checked) this.visible.add(c.key);
        else {
          this.visible.delete(c.key);
          const filtered = this.filters.delete(c.key);
          if (this.picks.delete(c.key) || filtered) this.recompute();
        }
        this.renderHead();
        this.renderBody();
      });
      list.appendChild(el("label", {}, box, " " + c.label));
    }
    return el("details", { class: "column-chooser" }, el("summary", {}, "Columns"), list);
  }
}
