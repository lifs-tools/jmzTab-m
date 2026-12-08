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
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { boot } from "../../main/ts/boot";
import { loadFixture } from "./data/fixtures";

const XSS = "<img src=x onerror=alert(1)>";

/** A page as the report template lays it out: #app, then the JSON data block. */
function page(data: string | null): HTMLElement {
  const app = document.createElement("div");
  app.id = "app";
  const nodes: Node[] = [app];
  if (data !== null) {
    const script = document.createElement("script");
    script.type = "application/json";
    script.id = "mztab-data";
    script.textContent = data;
    nodes.push(script);
  }
  document.body.replaceChildren(...nodes);
  return app;
}

beforeEach(() => {
  history.replaceState(null, "", location.pathname);
  vi.spyOn(console, "error").mockImplementation(() => undefined);
});
afterEach(() => vi.restoreAllMocks());

describe("boot", () => {
  it("mountsTheReport", () => {
    const app = page(JSON.stringify(loadFixture("lipidomics-2.1.json")));
    boot(document);
    expect(app.querySelector("header")).not.toBeNull();
    expect(app.querySelector(".load-error")).toBeNull();
  });

  it("invalidJsonShowsTextOnlyError", () => {
    const app = page(XSS);
    boot(document);
    const error = app.querySelector(".load-error")!;
    expect(error.textContent).toMatch(/^This report could not be displayed: /);
    expect(error.getAttribute("role")).toBe("alert");
    expect(app.querySelectorAll("img").length).toBe(0);
    expect(app.children).toHaveLength(1);
  });

  it("modelFailureShowsError", () => {
    // valid JSON that is no report: building the model throws
    const app = page("null");
    boot(document);
    expect(app.querySelector(".load-error")!.textContent).toMatch(/^This report could not be displayed: .+/);
    expect(app.querySelector("header")).toBeNull();
  });

  it("thrownMessageIsText", () => {
    const app = page(JSON.stringify({ report_info: null, mztab: null, messages: [] }));
    boot(document, () => {
      throw new Error(XSS);
    });
    expect(app.querySelector(".load-error")!.textContent).toBe(`This report could not be displayed: ${XSS}`);
    expect(app.querySelectorAll("img").length).toBe(0);
  });

  it("missingDataBlockShowsError", () => {
    const app = page(null);
    boot(document);
    expect(app.querySelector(".load-error")!.textContent).toContain("could not be displayed");
  });

  it("noAppElementIsANoOp", () => {
    document.body.replaceChildren();
    expect(() => boot(document)).not.toThrow();
  });
});
