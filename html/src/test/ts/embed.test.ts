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
import { postRoute } from "../../main/ts/embed";

describe("postRoute", () => {
  it("postsTheRouteToAFramingParent", () => {
    const postMessage = vi.fn();
    postRoute("#/smf/12", { parent: { postMessage } } as unknown as Window);
    expect(postMessage).toHaveBeenCalledTimes(1);
    expect(postMessage).toHaveBeenCalledWith(
      { source: "mztab-m-report", version: 1, type: "route", hash: "#/smf/12" },
      "*",
    );
  });

  it("isSilentWhenNotFramed", () => {
    const w = { postMessage: vi.fn() } as unknown as { parent: unknown; postMessage: ReturnType<typeof vi.fn> };
    w.parent = w;
    postRoute("#/smf/12", w as unknown as Window);
    expect(w.postMessage).not.toHaveBeenCalled();
  });

  it("swallowsAThrowingParent", () => {
    const postMessage = vi.fn(() => {
      throw new Error("detached");
    });
    expect(() => postRoute("#/overview", { parent: { postMessage } } as unknown as Window)).not.toThrow();
    expect(postMessage).toHaveBeenCalled();
  });
});
