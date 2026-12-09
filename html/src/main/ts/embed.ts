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

export interface RouteMessage {
  source: typeof ROUTE_MESSAGE_SOURCE;
  version: 1;
  type: "route";
  hash: string;
}

/**
 * Tells a framing page which route the report shows. Silent unless the report runs in a frame; the
 * target origin is "*" because a sandboxed frame has an opaque origin and the message carries only the route.
 */
export function postRoute(hash: string, win: Window = window): void {
  if (win.parent === win) return;
  const message: RouteMessage = { source: ROUTE_MESSAGE_SOURCE, version: 1, type: "route", hash };
  try {
    win.parent.postMessage(message, "*");
  } catch {
    // a detached or hostile parent must never break the report
  }
}
