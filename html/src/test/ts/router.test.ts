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
import { formatHash, parseHash } from "../../main/ts/router";

describe("router", () => {
  it("parsesValidRoutes", () => {
    expect(parseHash("#/sml/12")).toEqual({ view: "sml", id: 12 });
    expect(parseHash("#/smf")).toEqual({ view: "smf" });
    expect(parseHash("#/mtd/assay/3")).toEqual({ view: "metadata", element: "assay", index: 3 });
    expect(parseHash("#/metadata")).toEqual({ view: "metadata" });
    expect(parseHash("#/messages")).toEqual({ view: "messages" });
  });

  it("rejectsMalformedRoutes", () => {
    for (const h of ["#/sml/12abc", "#/sml/-1", "#/sml/1e3", "#/sml/%3Cscript%3E", "#/sml/0", "#/sml/012", "#/sml/1/2",
      "#/mtd/assay", "#/mtd/Assay/1", "#/mtd/assay/0", "#/nope", "", "sml/1", "#/messages/1"]) {
      expect(parseHash(h), h).toEqual({ view: "overview" });
    }
  });

  it("roundTripsValidHashes", () => {
    for (const h of ["#/overview", "#/metadata", "#/mtd/ms_run/1", "#/sml", "#/sml/12", "#/smf/3", "#/sme/9", "#/messages"]) {
      expect(formatHash(parseHash(h))).toBe(h);
    }
  });
});
