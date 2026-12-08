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
import type { MessageJson } from "../data/model";
import { el } from "./dom";
import { PagedTable, type Column } from "./table";

export interface MessageRow {
  n: number;
  msg: MessageJson;
}

const str = (v: unknown): string => (typeof v === "string" ? v : v === null || v === undefined ? "" : String(v));
/** Strings and numbers as text; anything else (objects from a malformed file) as "". */
const scalar = (v: unknown): string => (typeof v === "string" ? v : typeof v === "number" ? String(v) : "");

/**
 * A message location (ValidationLocation) as text: the section, then the metadata key (or
 * group), the 1-based data row, the column and the element path, e.g. "SME data row 3, column
 * spectra_ref" or "MTD sample[1]-disease[1]". "" when absent.
 */
export function locationText(location: unknown): string {
  if (typeof location !== "object" || location === null || Array.isArray(location)) return "";
  const l = location as Record<string, unknown>;
  const parts: string[] = [];
  const key = scalar(l["metadata_key"]) || scalar(l["metadata_group"]);
  if (key !== "") parts.push(key);
  // row_index is 0-based in the model list of its table
  if (typeof l["row_index"] === "number") parts.push(`data row ${l["row_index"] + 1}`);
  const column = scalar(l["column"]);
  if (column !== "") parts.push(`column ${column}`);
  const path = scalar(l["element_path"]);
  if (path !== "") parts.push(path);
  const section = scalar(l["section"]).toUpperCase();
  const rest = parts.join(", ");
  return section !== "" && rest !== "" ? `${section} ${rest}` : section || rest;
}

/** The message text, with the suggestion (when there is one) as a secondary line. */
function messageCell(msg: MessageJson): Node {
  const text = document.createTextNode(str(msg.message));
  const suggestion = scalar(msg.suggestion);
  if (suggestion === "") return text;
  const f = document.createDocumentFragment();
  f.append(text, el("div", { class: "message-suggestion" }, `Suggestion: ${suggestion}`));
  return f;
}

/** The message level as written by the validator: "error", "warn" or "info" ("" when absent). */
export function messageLevel(msg: MessageJson): string {
  return str(msg.message_type);
}

export function countLevels(messages: MessageJson[]): { error: number; warn: number; info: number } {
  const c = { error: 0, warn: 0, info: 0 };
  for (const m of messages) {
    const l = messageLevel(m);
    if (l === "error" || l === "warn" || l === "info") c[l]++;
  }
  return c;
}

export const MESSAGE_COLUMNS: Column<MessageRow>[] = [
  {
    key: "level",
    label: "Level",
    value: (r) => messageLevel(r.msg),
    choices: ["error", "warn", "info"],
    render: (r) => el("span", { class: `level level-${messageLevel(r.msg) || "none"}` }, messageLevel(r.msg)),
  },
  { key: "code", label: "Code", value: (r) => str(r.msg.code) },
  { key: "category", label: "Category", value: (r) => str(r.msg.category) },
  {
    key: "message",
    label: "Message",
    // the suggestion is part of the sort and filter text, after the message
    value: (r) => [str(r.msg.message), scalar(r.msg.suggestion)].filter((t) => t !== "").join(" "),
    render: (r) => messageCell(r.msg),
  },
  { key: "rule", label: "Rule", value: (r) => scalar(r.msg.rule_id) },
  { key: "location", label: "Location", value: (r) => locationText(r.msg.location) },
  {
    key: "line",
    label: "Line",
    numeric: true,
    value: (r) => (typeof r.msg.line_number === "number" ? r.msg.line_number : null),
    render: (r) => document.createTextNode(typeof r.msg.line_number === "number" ? String(r.msg.line_number) : ""),
  },
];

/**
 * The Messages tab: one table row per validation message, with its suggestion, rule id and
 * location (spec §5.6; no source line, no row links).
 */
export function renderMessages(messages: MessageJson[]): HTMLElement {
  const c = countLevels(messages);
  const summary = el(
    "p",
    { class: "messages-summary" },
    messages.length === 0
      ? "No validation messages."
      : `${messages.length} message(s): ${c.error} error(s), ${c.warn} warning(s), ${c.info} info.`,
  );
  const rows = messages.map((msg, i) => ({ n: i + 1, msg }));
  const table = new PagedTable(rows, MESSAGE_COLUMNS, { rowId: (r) => r.n });
  return el("section", { class: "messages" }, el("h2", {}, "Validation messages"), summary, table.element);
}
