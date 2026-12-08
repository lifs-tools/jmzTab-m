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
import { describe, expect, it } from "vitest";
import type { MessageJson } from "../../../main/ts/data/model";
import { locationText, MESSAGE_COLUMNS, renderMessages } from "../../../main/ts/ui/messages";
import { PagedTable } from "../../../main/ts/ui/table";

const XSS = "<img src=x onerror=alert(1)>";

const MESSAGES: MessageJson[] = [
  {
    code: "sample_disease_must",
    category: "cross_check",
    message_type: "error",
    message: "No disease for sample[1]",
    line_number: null,
    suggestion: "Add MTD sample[1]-disease[1]",
    rule_id: "sample_disease_must",
    location: { section: "mtd", metadata_key: "sample[1]-disease[1]", metadata_group: "sample" },
  },
  {
    code: "[Error-2050]",
    category: "format",
    message_type: "error",
    message: "bad spectra_ref",
    line_number: 81,
    location: { section: "sme", row_index: 2, column: "spectra_ref" },
  },
  { code: "3003", category: "format", message_type: "info", message: "fyi" },
];

const rows = (root: HTMLElement) => Array.from(root.querySelectorAll("tbody tr"));
const cells = (tr: Element) => Array.from(tr.children).map((c) => c.textContent);

describe("locationText", () => {
  it("metadataKey", () => {
    expect(locationText({ section: "mtd", metadata_key: "sample[1]-disease[1]", metadata_group: "sample" })).toBe("MTD sample[1]-disease[1]");
  });
  it("metadataGroupOnly", () => {
    expect(locationText({ section: "mtd", metadata_group: "database" })).toBe("MTD database");
  });
  it("tableCellIsOneBasedDataRow", () => {
    expect(locationText({ section: "sme", row_index: 2, column: "spectra_ref" })).toBe("SME data row 3, column spectra_ref");
  });
  it("elementPath", () => {
    expect(locationText({ element_path: "/metadata/sample/@disease" })).toBe("/metadata/sample/@disease");
  });
  it("absentOrMalformed", () => {
    for (const v of [undefined, null, "mtd", 3, [], {}, { section: {}, column: {}, row_index: "2" }]) expect(locationText(v)).toBe("");
  });
});

describe("renderMessages", () => {
  it("showsSuggestionRuleAndLocation", () => {
    const root = renderMessages(MESSAGES);
    const r = rows(root);
    expect(r).toHaveLength(3);
    const first = r[0];
    const msgCell = first.children[3];
    expect(msgCell.querySelector(".message-suggestion")!.textContent).toBe("Suggestion: Add MTD sample[1]-disease[1]");
    expect(msgCell.textContent).toContain("No disease for sample[1]");
    expect(cells(first).slice(4)).toEqual(["sample_disease_must", "MTD sample[1]-disease[1]", ""]);
    expect(cells(r[1])).toEqual(["error", "[Error-2050]", "format", "bad spectra_ref", "", "SME data row 3, column spectra_ref", "81"]);
    expect(r[1].querySelector(".message-suggestion")).toBeNull();
    expect(cells(r[2])).toEqual(["info", "3003", "format", "fyi", "", "", ""]);
  });

  it("xssInSuggestionRuleAndLocation", () => {
    const root = renderMessages([
      { code: "1", category: "c", message_type: "warn", message: XSS, suggestion: XSS, rule_id: XSS, location: { section: XSS, column: XSS, element_path: XSS } },
    ]);
    document.body.replaceChildren(root);
    expect(document.querySelectorAll("img").length).toBe(0);
    const c = cells(rows(root)[0]);
    expect(root.querySelector(".message-suggestion")!.textContent).toBe(`Suggestion: ${XSS}`);
    expect(c[4]).toBe(XSS);
    expect(c[5]).toContain(XSS);
  });

  it("sortsAndFiltersOnTheNewColumns", () => {
    const t = new PagedTable(
      MESSAGES.map((msg, i) => ({ n: i + 1, msg })),
      MESSAGE_COLUMNS,
      { rowId: (r) => r.n },
    );
    const col = (key: string) => MESSAGE_COLUMNS.findIndex((c) => c.key === key);
    const texts = (key: string) => rows(t.element).map((tr) => tr.children[col(key)].textContent);
    t.sortBy("location", "asc");
    expect(texts("location")).toEqual(["MTD sample[1]-disease[1]", "SME data row 3, column spectra_ref", ""]);
    t.setFilter("rule", "disease");
    expect(texts("rule")).toEqual(["sample_disease_must"]);
    t.setFilter("rule", "");
    // the message filter also finds the suggestion
    t.setFilter("message", "add mtd");
    expect(texts("code")).toEqual(["sample_disease_must"]);
  });

  it("levelIsPickedFromAllLevels", () => {
    const root = renderMessages(MESSAGES);
    const d = root.querySelector<HTMLDetailsElement>('details.choice-filter[data-filter="level"]')!;
    const boxes = Array.from(d.querySelectorAll<HTMLInputElement>('input[type="checkbox"]'));
    // every level is offered, also one no message has
    expect(Array.from(d.querySelectorAll("label")).map((l) => l.textContent!.trim())).toEqual(["error (2)", "warn (0)", "info (1)"]);
    boxes[0].checked = true;
    boxes[0].dispatchEvent(new Event("change"));
    expect(rows(root).map((tr) => cells(tr)[1])).toEqual(["sample_disease_must", "[Error-2050]"]);
    boxes[2].checked = true;
    boxes[2].dispatchEvent(new Event("change"));
    expect(rows(root)).toHaveLength(3);
  });

  it("keepsColumnOrder", () => {
    expect(MESSAGE_COLUMNS.map((c) => c.key)).toEqual(["level", "code", "category", "message", "rule", "location", "line"]);
  });
});
