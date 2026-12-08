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
import { decodeNum } from "../../../main/ts/data/decode";
import { buildModel } from "../../../main/ts/data/model";
import type { SmeRow } from "../../../main/ts/data/types";
import { fixtureExists, LARGE_FIXTURE, loadFixture, loadFixturePath } from "./fixtures";

describe("decodeNum", () => {
  it("decodesNaN", () => {
    expect(decodeNum("NaN")).toBeNaN();
    expect(decodeNum("Infinity")).toBe(Infinity);
    expect(decodeNum("-Infinity")).toBe(-Infinity);
    expect(decodeNum(null)).toBeNull();
    expect(decodeNum(undefined)).toBeNull();
    expect(decodeNum(3)).toBe(3);
    expect(decodeNum("4.5")).toBe(4.5);
  });
});

describe("buildModel", () => {
  it("resolvesStudyVariablesNestedInGroups", () => {
    const m = buildModel(loadFixture("svgroup-2.1.json"));
    expect(m.meta.study_variable.length).toBeGreaterThan(0);
    for (const sv of m.meta.study_variable) {
      expect(typeof sv).toBe("object");
      expect(typeof sv.name).toBe("string");
    }
    const grouped = m.meta.study_variable_group[0].study_variable_refs[0];
    expect(grouped).toBe(m.meta.study_variable.find((s) => s.id === grouped.id));
    // assay_refs of the nested object are resolved as well
    expect(typeof m.meta.study_variable[0].assay_refs[0]).toBe("object");
  });

  it("resolvesBareMsRunInSpectraRef", () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    const sme = m.sme.get(1) as SmeRow;
    const run = sme.spectra_ref[0].ms_run;
    expect(typeof run).toBe("object");
    expect(typeof (run as { location: string }).location).toBe("string");
    expect(run).toBe(m.meta.ms_run[0]);
  });

  it("resolvesAssayAndRunReferences", () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    const assay = m.assays[0];
    expect(typeof assay.sample_ref).toBe("object");
    expect(typeof assay.ms_run_ref[0]).toBe("object");
    expect(typeof m.meta.ms_run[0].instrument_ref).toBe("object");
  });

  it("rowIdListsAreNotIdentityRefs", () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    const refs = m.sml.get(1)!.smf_id_refs;
    expect(refs.length).toBeGreaterThan(0);
    expect(refs.every((r) => typeof r === "number")).toBe(true);
  });

  it("reverseIndices", () => {
    const m = buildModel(loadFixture("lipidomics-2.1.json"));
    let links = 0;
    for (const [sid, s] of m.sml) {
      for (const f of s.smf_id_refs) {
        expect(m.smlForSmf.get(f)).toContain(sid);
        links++;
      }
    }
    for (const [fid, f] of m.smf) {
      for (const e of f.sme_id_refs) {
        expect(m.smfForSme.get(e)).toContain(fid);
        links++;
      }
    }
    expect(links).toBeGreaterThan(0);
  });

  it("decodesNaNInRows", () => {
    const data = loadFixture("lipidomics-2.1.json");
    const sml = data.mztab!.smallMoleculeSummary[0] as Record<string, unknown>;
    sml.abundance_assay = ["NaN"];
    sml.abundance_study_variable = ["Infinity"];
    sml.abundance_variation_study_variable = ["-Infinity"];
    const m = buildModel(data);
    const row = m.sml.get(1)!;
    expect(row.abundance_assay[0]).toBeNaN();
    expect(row.abundance_study_variable[0]).toBe(Infinity);
    expect(row.abundance_variation_study_variable[0]).toBe(-Infinity);
    for (const r of [...m.sml.values(), ...m.smf.values()]) {
      for (const [k, v] of Object.entries(r)) {
        if (k.startsWith("abundance_") && Array.isArray(v)) {
          expect(v.some((x) => typeof x === "string")).toBe(false);
        }
      }
    }
  });

  it("decodesOtherNumericColumns", () => {
    const data = loadFixture("lipidomics-2.1.json");
    const smf = data.mztab!.smallMoleculeFeature[0] as Record<string, unknown>;
    smf.exp_mass_to_charge = "NaN";
    smf.retention_time_in_seconds = "Infinity";
    smf.retention_time_in_seconds_start = "-Infinity";
    const sml = data.mztab!.smallMoleculeSummary[0] as Record<string, unknown>;
    sml.theoretical_neutral_mass = ["NaN", 1.5];
    const sme = data.mztab!.smallMoleculeEvidence[0] as Record<string, unknown>;
    sme.id_confidence_measure = ["Infinity", 0.5];
    sme.exp_mass_to_charge = "-Infinity";
    const m = buildModel(data);
    const f = m.smf.get(smf.smf_id as number)!;
    expect(f.exp_mass_to_charge).toBeNaN();
    expect(f.retention_time_in_seconds).toBe(Infinity);
    expect(f.retention_time_in_seconds_start).toBe(-Infinity);
    const s = m.sml.get(sml.sml_id as number)!;
    expect(s.theoretical_neutral_mass).toEqual([NaN, 1.5]);
    const e = m.sme.get(sme.sme_id as number)!;
    expect(e.id_confidence_measure).toEqual([Infinity, 0.5]);
    expect(e.exp_mass_to_charge).toBe(-Infinity);
  });

  it("nullReferenceListsBecomeEmpty", () => {
    const data = loadFixture("svgroup-2.1.json");
    const meta = data.mztab!.metadata as unknown as Record<string, Array<Record<string, unknown>>>;
    const group = meta.study_variable_group[0];
    const nested = group.study_variable_refs as unknown as Array<Record<string, unknown>>;
    nested[0].assay_refs = null;
    delete nested[1].assay_refs;
    meta.assay[0].ms_run_ref = null;
    delete meta.assay[1].ms_run_ref;
    const second = { ...group, id: 2, study_variable_refs: null };
    meta.study_variable_group.push(second);
    meta.study_variable_group.push({ ...group, id: 3, study_variable_refs: undefined });
    const sml = data.mztab!.smallMoleculeSummary[0] as unknown as Record<string, unknown>;
    sml.smf_id_refs = null;
    const smf = data.mztab!.smallMoleculeFeature[0] as unknown as Record<string, unknown>;
    smf.sme_id_refs = null;
    const m = buildModel(data);
    expect(m.studyVariables.map((sv) => sv.assay_refs)).toEqual([[], []]);
    expect(m.assays.map((a) => a.ms_run_ref)).toEqual([[], []]);
    expect(m.meta.study_variable_group.map((g) => g.study_variable_refs.length)).toEqual([2, 0, 0]);
    expect(m.sml.get(sml.sml_id as number)!.smf_id_refs).toEqual([]);
    expect(m.smf.get(smf.smf_id as number)!.sme_id_refs).toEqual([]);
  });

  it("factors2_0", () => {
    const m = buildModel(loadFixture("factors-2.0.json"));
    expect(m.studyVariables[0].factors.length).toBeGreaterThan(0);
    expect(m.meta.study_variable_group).toEqual([]);
  });

  it("minimal2_0HasNoOptionalSections", () => {
    const m = buildModel(loadFixture("minimal-2.0.json"));
    expect(m.hasModel).toBe(true);
    expect(m.meta.study_variable_group).toEqual([]);
    expect(m.meta.software).toEqual(expect.any(Array));
    expect(m.studyVariables.length).toBeGreaterThan(0);
    // rows are absent altogether: all row maps are empty, not undefined
    expect(m.sml.size + m.smf.size + m.sme.size).toBe(0);
  });

  it("smfOnlyFile", () => {
    const m = buildModel(loadFixture("smf-only-2.1.json"));
    expect(m.smf.size).toBeGreaterThan(0);
    expect(m.smlForSmf.size).toBe(0);
    expect(m.sme.size).toBe(0);
    // the source file carries one placeholder SML row that links to no feature
    expect([...m.sml.values()].every((s) => s.smf_id_refs.length === 0)).toBe(true);
  });

  it("smfOnlyFileWithoutSummarySection", () => {
    const data = loadFixture("smf-only-2.1.json");
    data.mztab!.smallMoleculeSummary = [];
    const m = buildModel(data);
    expect(m.sml.size).toBe(0);
    expect(m.smf.size).toBeGreaterThan(0);
    expect(m.smlForSmf.size).toBe(0);
  });

  it("nullModel", () => {
    const data = loadFixture("minimal-2.0.json");
    const m = buildModel({ report_info: data.report_info, mztab: null, messages: [] });
    expect(m.hasModel).toBe(false);
    expect(m.sml.size + m.smf.size + m.sme.size).toBe(0);
    expect(m.smlForSmf.size + m.smfForSme.size).toBe(0);
    expect(m.assays).toEqual([]);
    expect(m.studyVariables).toEqual([]);
    expect(m.abundanceWarnings.size).toBe(0);
  });

  it("abundanceLengthMismatch", () => {
    const data = loadFixture("svgroup-2.1.json");
    const sml = data.mztab!.smallMoleculeSummary[0] as Record<string, unknown>;
    const full = sml.abundance_assay as unknown[];
    expect(full.length).toBeGreaterThan(1);
    sml.abundance_assay = full.slice(0, full.length - 1);
    const m = buildModel(data);
    const id = sml.sml_id as number;
    const w = m.abundanceWarnings.get(`sml:${id}`);
    expect(w).toContain("expected");
    expect(w).toContain("assays");
    expect(m.abundanceWarnings.size).toBe(1);
  });

  it("abundanceMismatchOnSmf", () => {
    const data = loadFixture("lipidomics-2.1.json");
    const smf = data.mztab!.smallMoleculeFeature[0] as Record<string, unknown>;
    smf.abundance_assay = [1, 2, 3];
    const m = buildModel(data);
    expect(m.abundanceWarnings.get(`smf:${smf.smf_id}`)).toContain("expected");
  });

  it("unresolvableReferenceStaysNumberAndWarns", () => {
    const data = loadFixture("minimal-2.0.json");
    (data.mztab!.metadata.assay[0] as { sample_ref: unknown }).sample_ref = 99;
    const warn = vi.spyOn(console, "warn").mockImplementation(() => {});
    const m = buildModel(data);
    expect(m.assays[0].sample_ref as unknown).toBe(99);
    expect(warn).toHaveBeenCalled();
    warn.mockRestore();
  });

  const large = fixtureExists(LARGE_FIXTURE);
  it.skipIf(!large)("largeFileIndexTime", () => {
    const data = loadFixturePath(LARGE_FIXTURE);
    const t0 = performance.now();
    const m = buildModel(data);
    const ms = performance.now() - t0;
    expect(m.sml.size).toBeGreaterThan(0);
    expect(ms).toBeLessThan(2000);
  });
});
