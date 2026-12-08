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
import { buildModel } from "../../../main/ts/data/model";
import { smfMsLevel } from "../../../main/ts/data/mslevel";
import { loadFixture } from "./fixtures";

/** Model with one SMF (id 1) linked to SMEs whose ms_level values are given (undefined = no ms_level). */
function modelWithLevels(levels: (string | undefined)[]) {
  const data = loadFixture("lipidomics-2.1.json");
  const mz = data.mztab!;
  const template = mz.smallMoleculeEvidence[0] as Record<string, unknown>;
  mz.smallMoleculeEvidence = levels.map((lv, i) => ({
    ...template,
    sme_id: i + 1,
    ms_level:
      lv === undefined
        ? null
        : { id: null, cv_label: "MS", cv_accession: "MS:1000511", name: "ms level", value: lv },
  })) as typeof mz.smallMoleculeEvidence;
  const smf = mz.smallMoleculeFeature[0] as Record<string, unknown>;
  smf.smf_id = 1;
  smf.sme_id_refs = levels.map((_, i) => i + 1);
  mz.smallMoleculeFeature = [smf] as typeof mz.smallMoleculeFeature;
  return buildModel(data);
}

describe("smfMsLevel", () => {
  it("agreedLevel", () => {
    expect(smfMsLevel(modelWithLevels(["2", "2"]), 1)).toBe(2);
  });
  it("disagreeing", () => {
    expect(smfMsLevel(modelWithLevels(["1", "2"]), 1)).toBe("unknown");
  });
  it("noSme", () => {
    expect(smfMsLevel(modelWithLevels([]), 1)).toBe("unknown");
    expect(smfMsLevel(modelWithLevels(["2"]), 12345)).toBe("unknown");
  });
  it("levelFromCvValue", () => {
    expect(smfMsLevel(modelWithLevels(["2"]), 1)).toBe(2);
    expect(smfMsLevel(modelWithLevels([" 3 "]), 1)).toBe(3);
  });
  it("ignoresSmesWithoutLevel", () => {
    expect(smfMsLevel(modelWithLevels(["2", undefined]), 1)).toBe(2);
    expect(smfMsLevel(modelWithLevels(["2", "MS2"]), 1)).toBe(2);
    expect(smfMsLevel(modelWithLevels(["1", undefined, "2"]), 1)).toBe("unknown");
  });
  it("msPrefixedValueIsUnparseable", () => {
    expect(smfMsLevel(modelWithLevels(["MS2"]), 1)).toBe("unknown");
  });
  it("unparseableOrMissingLevelIsUnknown", () => {
    expect(smfMsLevel(modelWithLevels(["x"]), 1)).toBe("unknown");
    expect(smfMsLevel(modelWithLevels([undefined]), 1)).toBe("unknown");
  });
});
