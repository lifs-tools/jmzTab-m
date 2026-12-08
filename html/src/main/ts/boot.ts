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
import type { ReportData } from "./data/model";
import { el } from "./ui/dom";
import { mountApp, unmountApp } from "./ui/shell";

/**
 * Reads the embedded data block and mounts the report into #app. On any failure (data not
 * parseable, model not buildable, first render throwing) #app shows a short text-only error
 * instead of a blank page.
 *
 * @param mount the mount function, replaceable for tests
 */
export function boot(doc: Document, mount: (root: HTMLElement, data: ReportData) => void = mountApp): void {
  const root = doc.getElementById("app");
  if (root === null) return;
  try {
    const text = doc.getElementById("mztab-data")?.textContent;
    if (text === null || text === undefined) throw new Error("the embedded data block is missing");
    mount(root, JSON.parse(text) as ReportData);
  } catch (e) {
    unmountApp();
    const reason = e instanceof Error ? e.message : String(e);
    root.replaceChildren(el("div", { class: "banner banner-error load-error", role: "alert" }, `This report could not be displayed: ${reason}`));
    console.error(e);
  }
}
