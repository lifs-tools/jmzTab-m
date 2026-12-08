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
import { describe, expect, it, vi } from "vitest";
import type { Num } from "../../../main/ts/data/model";
import { el } from "../../../main/ts/ui/dom";
import { PagedTable, type Column } from "../../../main/ts/ui/table";

interface R {
  id: number;
  v: Num;
  s: string | null;
}

const cols: Column<R>[] = [
  { key: "id", label: "ID", value: (r) => r.id, numeric: true },
  { key: "v", label: "Value", value: (r) => r.v, numeric: true },
  { key: "s", label: "Text", value: (r) => r.s },
  { key: "hidden", label: "Hidden", value: (r) => `h${r.id}`, defaultVisible: false },
];

const bodyRows = (t: PagedTable<R>) => Array.from(t.element.querySelectorAll("tbody tr"));
const colTexts = (t: PagedTable<R>, i: number) => bodyRows(t).map((tr) => tr.children[i].textContent);

function many(n: number): R[] {
  return Array.from({ length: n }, (_, k) => ({ id: k + 1, v: k, s: k % 10 === 0 ? `xABCx${k}` : `row${k}` }));
}

interface L {
  id: number;
  lvl: string;
}

const LEVELS = ["error", "warn", "info"];
const levelCols: Column<L>[] = [
  { key: "id", label: "ID", value: (r) => r.id, numeric: true },
  { key: "lvl", label: "Level", value: (r) => r.lvl, choices: LEVELS },
];
/** 10 rows: error for ids 1-5, warn for 6-8, info for 9-10. */
const levelRows = (): L[] => Array.from({ length: 10 }, (_, k) => ({ id: k + 1, lvl: k < 5 ? "error" : k < 8 ? "warn" : "info" }));
const dropdown = (t: PagedTable<L>) => t.element.querySelector<HTMLDetailsElement>('details.choice-filter[data-filter="lvl"]')!;
const boxes = (t: PagedTable<L>) => Array.from(dropdown(t).querySelectorAll<HTMLInputElement>('input[type="checkbox"]'));
const ids = (t: PagedTable<L>) => Array.from(t.element.querySelectorAll("tbody tr[data-id]")).map((tr) => Number(tr.getAttribute("data-id")));
function click(box: HTMLInputElement): void {
  box.checked = !box.checked;
  box.dispatchEvent(new Event("change"));
}

describe("PagedTable choice filter", () => {
  it("offersEveryChoiceWithItsCount", () => {
    const t = new PagedTable(levelRows(), levelCols, { rowId: (r) => r.id });
    // a choice column has a dropdown instead of a text filter
    expect(t.element.querySelector('input.filter[data-filter="lvl"]')).toBeNull();
    expect(t.element.querySelector('input.filter[data-filter="id"]')).not.toBeNull();
    expect(dropdown(t).open).toBe(false);
    expect(dropdown(t).querySelector("summary")!.textContent).toBe("all");
    expect(dropdown(t).querySelector("summary")!.getAttribute("aria-label")).toBe("Filter Level: all");
    expect(boxes(t).map((b) => b.value)).toEqual(LEVELS);
    expect(boxes(t).every((b) => !b.checked)).toBe(true);
    expect(Array.from(dropdown(t).querySelectorAll("label")).map((l) => l.textContent!.trim())).toEqual(["error (5)", "warn (3)", "info (2)"]);
  });

  it("selectsSeveralChoices", () => {
    const t = new PagedTable(levelRows(), levelCols, { rowId: (r) => r.id });
    click(boxes(t)[1]);
    expect(ids(t)).toEqual([6, 7, 8]);
    click(boxes(t)[2]);
    expect(ids(t)).toEqual([6, 7, 8, 9, 10]);
    expect(dropdown(t).querySelector("summary")!.textContent).toBe("warn, info");
    click(boxes(t)[1]);
    click(boxes(t)[2]);
    // nothing selected is no filter
    expect(ids(t)).toHaveLength(10);
    expect(dropdown(t).querySelector("summary")!.textContent).toBe("all");
  });

  it("combinesWithTextFiltersAndSurvivesSorting", () => {
    const t = new PagedTable(levelRows(), levelCols, { rowId: (r) => r.id });
    t.setChoiceFilter("lvl", ["error", "info"]);
    expect(boxes(t).map((b) => b.checked)).toEqual([true, false, true]);
    t.setFilter("id", "1");
    expect(ids(t)).toEqual([1, 10]);
    t.sortBy("id", "desc");
    expect(ids(t)).toEqual([10, 1]);
    expect(boxes(t).map((b) => b.checked)).toEqual([true, false, true]);
    expect(dropdown(t).querySelector("summary")!.textContent).toBe("error, info");
  });

  it("revealClearsAChoiceFilterThatHidesTheRow", () => {
    const t = new PagedTable(levelRows(), levelCols, { rowId: (r) => r.id });
    t.setChoiceFilter("lvl", ["info"]);
    t.reveal(2);
    expect(ids(t)).toHaveLength(10);
    expect(boxes(t).every((b) => !b.checked)).toBe(true);
    expect(dropdown(t).querySelector("summary")!.textContent).toBe("all");
  });

  it("hidingTheColumnDropsItsChoiceFilter", () => {
    const t = new PagedTable(levelRows(), levelCols, { rowId: (r) => r.id });
    t.setChoiceFilter("lvl", ["warn"]);
    const chooser = t.element.querySelector<HTMLInputElement>('.column-chooser input[data-col="lvl"]')!;
    chooser.checked = false;
    chooser.dispatchEvent(new Event("change"));
    expect(ids(t)).toHaveLength(10);
    chooser.checked = true;
    chooser.dispatchEvent(new Event("change"));
    expect(boxes(t).every((b) => !b.checked)).toBe(true);
  });

  it("escapeAndLeavingCloseTheDropdown", () => {
    const t = new PagedTable(levelRows(), levelCols, { rowId: (r) => r.id });
    const outside = el("button", { type: "button" }, "elsewhere");
    document.body.replaceChildren(t.element, outside);
    const d = dropdown(t);
    d.open = true;
    boxes(t)[0].dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true }));
    expect(d.open).toBe(false);
    expect(document.activeElement).toBe(d.querySelector("summary"));
    // pressing inside, on a label, keeps it open
    d.open = true;
    d.querySelector("label")!.dispatchEvent(new Event("pointerdown", { bubbles: true }));
    expect(d.open).toBe(true);
    // pressing outside closes it
    outside.dispatchEvent(new Event("pointerdown", { bubbles: true }));
    expect(d.open).toBe(false);
    // so does moving the keyboard focus out of it
    d.open = true;
    boxes(t)[1].focus();
    expect(d.open).toBe(true);
    outside.focus();
    expect(d.open).toBe(false);
    document.body.replaceChildren();
  });

  it("clickingALabelPicksItsChoice", () => {
    // a mouse press on a label blurs the summary (no related target); that must not close the list
    const t = new PagedTable(levelRows(), levelCols, { rowId: (r) => r.id });
    document.body.replaceChildren(t.element);
    const d = dropdown(t);
    const summary = d.querySelector<HTMLElement>("summary")!;
    summary.focus();
    d.open = true;
    const label = d.querySelectorAll("label")[1];
    label.dispatchEvent(new Event("pointerdown", { bubbles: true }));
    summary.blur();
    label.click();
    expect(d.open).toBe(true);
    expect(boxes(t)[1].checked).toBe(true);
    expect(ids(t)).toEqual([6, 7, 8]);
    document.body.replaceChildren();
  });

  it("choiceFilterOnlyForChoiceColumns", () => {
    const t = new PagedTable(levelRows(), levelCols, { rowId: (r) => r.id });
    t.setChoiceFilter("id", ["1"]);
    expect(ids(t)).toHaveLength(10);
  });
});

describe("PagedTable", () => {
  it("pagedTable", () => {
    const t = new PagedTable(many(250), cols, { pageSize: 100, rowId: (r) => r.id });
    expect(t.pageCount).toBe(3);
    expect(bodyRows(t)).toHaveLength(100);
    expect(t.element.textContent).toContain("Page 1 of 3");
    t.goToPage(3);
    expect(bodyRows(t)).toHaveLength(50);
    expect(colTexts(t, 0)[0]).toBe("201");
    t.goToPage(99);
    expect(t.element.textContent).toContain("Page 3 of 3");
  });

  it("onlyTheVisiblePageIsInTheDom", () => {
    const t = new PagedTable(many(2000), cols, { rowId: (r) => r.id });
    expect(bodyRows(t)).toHaveLength(100);
  });

  it("headersAreColumnHeadersAndHiddenColumnsAreNotShown", () => {
    const t = new PagedTable(many(3), cols, { rowId: (r) => r.id });
    const ths = Array.from(t.element.querySelectorAll("thead tr:first-child th"));
    expect(ths.map((th) => th.getAttribute("scope"))).toEqual(["col", "col", "col"]);
    expect(t.element.querySelector("thead")!.textContent).not.toContain("Hidden");
  });

  it("sortNumericPutsNaNAndNullLast", () => {
    const rows: R[] = [
      { id: 1, v: 3, s: "c" },
      { id: 2, v: null, s: "a" },
      { id: 3, v: 1, s: "B" },
      { id: 4, v: NaN, s: null },
      { id: 5, v: 2, s: "b" },
    ];
    const t = new PagedTable(rows, cols, { rowId: (r) => r.id });
    t.sortBy("v", "asc");
    expect(colTexts(t, 1).slice(0, 3)).toEqual(["1", "2", "3"]);
    expect(colTexts(t, 1).slice(3).sort()).toEqual(["NaN", "null"]);
    t.sortBy("v", "desc");
    expect(colTexts(t, 1).slice(0, 3)).toEqual(["3", "2", "1"]);
    expect(colTexts(t, 1).slice(3).sort()).toEqual(["NaN", "null"]);
    t.sortBy("s", "asc");
    expect(colTexts(t, 2)[4]).toBe("null");
    expect(t.element.querySelector('th[aria-sort="ascending"]')).not.toBeNull();
  });

  it("sortsNumericallyNotLexically", () => {
    const rows: R[] = [10, 9, 100].map((v, i) => ({ id: i + 1, v, s: null }));
    const t = new PagedTable(rows, cols, { rowId: (r) => r.id });
    t.sortBy("v", "asc");
    expect(colTexts(t, 1)).toEqual(["9", "10", "100"]);
  });

  it("filterIsCaseInsensitiveSubstring", () => {
    const t = new PagedTable(many(250), cols, { rowId: (r) => r.id });
    t.setFilter("s", "abc");
    expect(bodyRows(t)).toHaveLength(25);
    expect(colTexts(t, 2).every((s) => s!.includes("xABCx"))).toBe(true);
    expect(t.pageCount).toBe(1);
    t.setFilter("s", "");
    expect(t.pageCount).toBe(3);
  });

  it("filterInputFilters", () => {
    const t = new PagedTable(many(250), cols, { rowId: (r) => r.id });
    const input = t.element.querySelector<HTMLInputElement>('input[data-filter="s"]')!;
    input.value = "ABC";
    input.dispatchEvent(new Event("input"));
    expect(bodyRows(t)).toHaveLength(25);
  });

  it("revealJumpsToPageAndSelects", () => {
    const t = new PagedTable(many(250), cols, { rowId: (r) => r.id });
    t.reveal(230);
    expect(t.element.textContent).toContain("Page 3 of 3");
    const tr = t.element.querySelector('tr[data-id="230"]')!;
    expect(tr.classList.contains("selected")).toBe(true);
    expect(t.element.querySelectorAll("tr.selected")).toHaveLength(1);
  });

  it("revealClearsAFilterThatHidesTheRow", () => {
    const t = new PagedTable(many(250), cols, { rowId: (r) => r.id });
    t.setFilter("s", "abc");
    t.reveal(2);
    expect(t.element.querySelector('tr[data-id="2"]')!.classList.contains("selected")).toBe(true);
  });

  it("rowClickAndEnterSelect", () => {
    const onSelect = vi.fn();
    const t = new PagedTable(many(5), cols, { rowId: (r) => r.id, onSelect });
    const tr = t.element.querySelector<HTMLElement>('tr[data-id="3"]')!;
    tr.click();
    expect(onSelect).toHaveBeenLastCalledWith(expect.objectContaining({ id: 3 }));
    t.element.querySelector<HTMLElement>('tr[data-id="4"]')!.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true }));
    expect(onSelect).toHaveBeenLastCalledWith(expect.objectContaining({ id: 4 }));
  });

  it("pageSizeCanBeChanged", () => {
    const t = new PagedTable(many(250), cols, { rowId: (r) => r.id });
    const sel = t.element.querySelector<HTMLSelectElement>("select.page-size")!;
    expect(Array.from(sel.options).map((o) => o.value)).toEqual(["25", "100", "500"]);
    sel.value = "25";
    sel.dispatchEvent(new Event("change"));
    expect(t.pageCount).toBe(10);
    expect(bodyRows(t)).toHaveLength(25);
  });

  it("columnChooserShowsHiddenColumns", () => {
    const t = new PagedTable(many(3), cols, { rowId: (r) => r.id });
    // checkbox activation (and so "change") only happens on connected elements
    document.body.replaceChildren(t.element);
    const boxes = Array.from(t.element.querySelectorAll<HTMLInputElement>(".column-chooser input[type=checkbox]"));
    expect(boxes.map((b) => b.getAttribute("data-col"))).toEqual(["id", "v", "s", "hidden"]);
    const hidden = boxes[3];
    expect(hidden.checked).toBe(false);
    hidden.click();
    expect(t.element.querySelector("thead")!.textContent).toContain("Hidden");
    expect(t.element.querySelector("tbody")!.textContent).toContain("h1");
  });

  it("renderIsUsedForCells", () => {
    const withRender: Column<R>[] = [{ key: "id", label: "ID", value: (r) => r.id, render: (r) => document.createTextNode(`#${r.id}`) }];
    const t = new PagedTable(many(1), withRender, { rowId: (r) => r.id });
    expect(colTexts(t as unknown as PagedTable<R>, 0)).toEqual(["#1"]);
  });
  it("enterOnALinkInACellIsNotSwallowed", () => {
    const onSelect = vi.fn();
    const withLink: Column<R>[] = [{ key: "id", label: "ID", value: (r) => r.id, render: () => el("a", { href: "https://x.org" }, "x") }];
    const t = new PagedTable(many(2), withLink, { rowId: (r) => r.id, onSelect });
    document.body.replaceChildren(t.element);
    const ev = new KeyboardEvent("keydown", { key: "Enter", bubbles: true, cancelable: true });
    t.element.querySelector("tbody a")!.dispatchEvent(ev);
    expect(ev.defaultPrevented).toBe(false);
    expect(onSelect).not.toHaveBeenCalled();
    const onRow = new KeyboardEvent("keydown", { key: "Enter", bubbles: true, cancelable: true });
    t.element.querySelector('tr[data-id="1"]')!.dispatchEvent(onRow);
    expect(onRow.defaultPrevented).toBe(true);
    expect(onSelect).toHaveBeenCalledTimes(1);
  });

  it("selectingARowKeepsKeyboardFocus", () => {
    let t: PagedTable<R> | null = null;
    t = new PagedTable(many(250), cols, { rowId: (r) => r.id, onSelect: (r) => t!.reveal(r.id) });
    document.body.replaceChildren(t.element);
    const tr3 = t.element.querySelector<HTMLElement>('tr[data-id="3"]')!;
    tr3.focus();
    tr3.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true, cancelable: true }));
    expect(document.activeElement).toBe(tr3);
    expect(tr3.classList.contains("selected")).toBe(true);
    // a reveal that changes the page moves focus to the selected row
    t.reveal(230);
    expect((document.activeElement as HTMLElement).getAttribute("data-id")).toBe("230");
  });

  it("revealWithoutFocusInTheTableDoesNotStealFocus", () => {
    const t = new PagedTable(many(250), cols, { rowId: (r) => r.id, onSelect: () => {} });
    const outside = el("input");
    document.body.replaceChildren(outside, t.element);
    outside.focus();
    t.reveal(230);
    expect(document.activeElement).toBe(outside);
  });

  it("sortingKeepsFocusOnTheSortButton", () => {
    const t = new PagedTable(many(5), cols, { rowId: (r) => r.id });
    document.body.replaceChildren(t.element);
    const btn = t.element.querySelector<HTMLElement>('button.sort[data-col="v"]')!;
    btn.focus();
    btn.click();
    const now = document.activeElement as HTMLElement;
    expect(now.getAttribute("data-col")).toBe("v");
    expect(now.closest("th")!.getAttribute("aria-sort")).toBe("ascending");
  });

  it("filterInputKeepsTheTextAsTyped", () => {
    const t = new PagedTable(many(250), cols, { rowId: (r) => r.id });
    document.body.replaceChildren(t.element);
    t.setFilter("s", " AbC ");
    expect(bodyRows(t)).toHaveLength(25);
    // rebuild the header (column chooser), the input must show the raw text
    t.element.querySelector<HTMLInputElement>('.column-chooser input[data-col="hidden"]')!.click();
    expect(t.element.querySelector<HTMLInputElement>('input[data-filter="s"]')!.value).toBe(" AbC ");
  });
});
