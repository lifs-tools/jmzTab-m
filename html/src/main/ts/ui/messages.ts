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

interface MessageRow {
  n: number;
  msg: MessageJson;
}

const str = (v: unknown): string => (typeof v === "string" ? v : v === null || v === undefined ? "" : String(v));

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

const COLUMNS: Column<MessageRow>[] = [
  {
    key: "level",
    label: "Level",
    value: (r) => messageLevel(r.msg),
    render: (r) => el("span", { class: `level level-${messageLevel(r.msg) || "none"}` }, messageLevel(r.msg)),
  },
  { key: "code", label: "Code", value: (r) => str(r.msg.code) },
  { key: "category", label: "Category", value: (r) => str(r.msg.category) },
  { key: "message", label: "Message", value: (r) => str(r.msg.message) },
  {
    key: "line",
    label: "Line",
    numeric: true,
    value: (r) => (typeof r.msg.line_number === "number" ? r.msg.line_number : null),
    render: (r) => document.createTextNode(typeof r.msg.line_number === "number" ? String(r.msg.line_number) : ""),
  },
];

/** The Messages tab: one table row per validation message (spec §5.6; no source line, no row links). */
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
  const table = new PagedTable(rows, COLUMNS, { rowId: (r) => r.n });
  return el("section", { class: "messages" }, el("h2", {}, "Validation messages"), summary, table.element);
}
