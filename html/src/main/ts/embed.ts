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

/** Marks the messages this report sends to a framing page. */
export const ROUTE_MESSAGE_SOURCE = "mztab-m-report";
/** Marks the messages a framing page sends to this report. */
export const HOST_MESSAGE_SOURCE = "mztab-m-host";

/**
 * Version 1: the report navigates by setting its hash, so every view change adds an entry to the
 * browser history, and the host follows the route with replaceState. Version 2 (#333): the host
 * opts in, owns the history and drives the frame; the report's own navigations add no entries.
 */
export type BridgeVersion = 1 | 2;

export interface RouteMessage {
  source: typeof ROUTE_MESSAGE_SOURCE;
  version: BridgeVersion;
  type: "route";
  hash: string;
}

/** The host's opt-in to version 2. */
export interface BridgeMessage {
  source: typeof HOST_MESSAGE_SOURCE;
  version: 2;
  type: "bridge";
}

let version: BridgeVersion = 1;

/** The bridge version in use: 1 until the framing page opts in to 2. */
export function bridgeVersion(): BridgeVersion {
  return version;
}

/** Back to version 1, for a remount and for tests. */
export function resetBridge(): void {
  version = 1;
}

/** Whether a message is the host's opt-in to version 2. */
export function isBridgeMessage(data: unknown): data is BridgeMessage {
  if (typeof data !== "object" || data === null) return false;
  const d = data as Record<string, unknown>;
  return d.source === HOST_MESSAGE_SOURCE && d.version === 2 && d.type === "bridge";
}

/**
 * Listens for the framing page's opt-in to version 2. Only a message from the parent window
 * counts; the report then calls `onEnable` once, so it can post its route as version 2, which tells
 * the host that the report supports it. Outside a frame nothing is listened for.
 */
export function listenForHost(onEnable: () => void, win: Window = window, signal?: AbortSignal): void {
  if (win.parent === win) return;
  win.addEventListener(
    "message",
    (e: MessageEvent) => {
      if (e.source !== win.parent || !isBridgeMessage(e.data) || version === 2) return;
      version = 2;
      onEnable();
    },
    { signal },
  );
}

/**
 * Shows a route by changing the fragment. In version 1 this adds a history entry, as a link
 * would; in version 2 it replaces the current entry, because the host keeps the history.
 */
export function setHash(hash: string, loc: Location = location): void {
  if (version === 2) {
    try {
      loc.replace(hash);
      return;
    } catch {
      // fall back to an ordinary fragment navigation
    }
  }
  loc.hash = hash;
}

/**
 * Tells a framing page which route the report shows. Silent unless the report runs in a frame; the
 * target origin is "*" because a sandboxed frame has an opaque origin and the message carries only the route.
 */
export function postRoute(hash: string, win: Window = window): void {
  if (win.parent === win) return;
  const message: RouteMessage = { source: ROUTE_MESSAGE_SOURCE, version, type: "route", hash };
  try {
    win.parent.postMessage(message, "*");
  } catch {
    // a detached or hostile parent must never break the report
  }
}
