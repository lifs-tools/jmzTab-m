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
import { afterEach, describe, expect, it, vi } from "vitest";
import { bridgeVersion, isBridgeMessage, listenForHost, postRoute, resetBridge, setHash } from "../../main/ts/embed";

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

describe("route bridge version 2", () => {
  const OPT_IN = { source: "mztab-m-host", version: 2, type: "bridge" };
  afterEach(() => resetBridge());

  /** A framed window: its parent is `parent`, and its message listeners can be fed by `deliver`. */
  function framed() {
    const parent = { postMessage: vi.fn() };
    const listeners: ((e: MessageEvent) => void)[] = [];
    const win = {
      parent,
      addEventListener: (_type: string, l: (e: MessageEvent) => void) => listeners.push(l),
    } as unknown as Window;
    const deliver = (data: unknown, source: unknown = parent) =>
      listeners.forEach((l) => l({ data, source } as unknown as MessageEvent));
    return { win, parent, deliver };
  }

  it("recognisesOnlyTheOptIn", () => {
    expect(isBridgeMessage(OPT_IN)).toBe(true);
    expect(isBridgeMessage({ ...OPT_IN, version: 1 })).toBe(false);
    expect(isBridgeMessage({ ...OPT_IN, source: "mztab-m-report" })).toBe(false);
    expect(isBridgeMessage({ ...OPT_IN, type: "route" })).toBe(false);
    expect(isBridgeMessage("mztab-m-host")).toBe(false);
    expect(isBridgeMessage(null)).toBe(false);
  });

  it("switchesToVersion2OnTheParentsOptInOnce", () => {
    const { win, deliver } = framed();
    const onEnable = vi.fn();
    listenForHost(onEnable, win);
    expect(bridgeVersion()).toBe(1);
    deliver(OPT_IN);
    deliver(OPT_IN);
    expect(bridgeVersion()).toBe(2);
    expect(onEnable).toHaveBeenCalledTimes(1);
  });

  it("ignoresAnOptInFromAnotherWindow", () => {
    const { win, deliver } = framed();
    const onEnable = vi.fn();
    listenForHost(onEnable, win);
    deliver(OPT_IN, {});
    expect(bridgeVersion()).toBe(1);
    expect(onEnable).not.toHaveBeenCalled();
  });

  it("listensForNothingUnframed", () => {
    const w = { addEventListener: vi.fn() } as unknown as { parent: unknown; addEventListener: ReturnType<typeof vi.fn> };
    w.parent = w;
    listenForHost(vi.fn(), w as unknown as Window);
    expect(w.addEventListener).not.toHaveBeenCalled();
  });

  it("postsVersion2AfterTheOptIn", () => {
    const { win, parent, deliver } = framed();
    listenForHost(() => postRoute("#/sml/1", win), win);
    deliver(OPT_IN);
    expect(parent.postMessage).toHaveBeenCalledWith(
      { source: "mztab-m-report", version: 2, type: "route", hash: "#/sml/1" },
      "*",
    );
  });

  it("setHashAssignsInVersion1AndReplacesInVersion2", () => {
    const loc = { hash: "", replace: vi.fn() };
    setHash("#/sme", loc as unknown as Location);
    expect(loc.hash).toBe("#/sme");
    expect(loc.replace).not.toHaveBeenCalled();

    const { win, deliver } = framed();
    listenForHost(() => undefined, win);
    deliver(OPT_IN);
    setHash("#/smf/2", loc as unknown as Location);
    expect(loc.replace).toHaveBeenCalledWith("#/smf/2");
    expect(loc.hash).toBe("#/sme");
  });

  it("setHashFallsBackWhenReplaceThrows", () => {
    const { win, deliver } = framed();
    listenForHost(() => undefined, win);
    deliver(OPT_IN);
    const loc = {
      hash: "",
      replace: vi.fn(() => {
        throw new Error("refused");
      }),
    };
    setHash("#/sme", loc as unknown as Location);
    expect(loc.hash).toBe("#/sme");
  });
});
