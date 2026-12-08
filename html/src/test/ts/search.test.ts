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
import { buildModel } from "../../main/ts/data/model";
import { buildSearchIndex, parseMzQuery, search } from "../../main/ts/search";
import { loadFixture } from "./data/fixtures";

describe("parseMzQuery", () => {
  it("parsesPpmAndDaForms", () => {
    const a = parseMzQuery("mz:760.585±10ppm");
    expect(a?.mz).toBe(760.585);
    expect(a?.tolDa).toBeCloseTo(0.00760585, 10);
    expect(parseMzQuery("mz:760.585+-0.01")).toEqual({ mz: 760.585, tolDa: 0.01 });
    expect(parseMzQuery("MZ: 760.585 +- 5 PPM")?.tolDa).toBeCloseTo(0.003802925, 10);
    expect(parseMzQuery("mz:100")?.tolDa).toBeCloseTo(0.001, 10);
  });

  it("rejectsOthers", () => {
    for (const q of ["mz:abc", "mz:", "mz:100±0", "mz:100±-1ppm", "mz:100±", "760.5", "mz:100±5 Da", "mz:0", "mz:0±5ppm"]) {
      expect(parseMzQuery(q), q).toBeNull();
    }
  });
});

describe("search", () => {
  const m = buildModel(loadFixture("lipidomics-2.1.json"));
  const ix = buildSearchIndex(m);

  it("findsSmlByChemicalNameFirst", () => {
    const row = [...m.sml.values()][0];
    const name = String([row.chemical_name].flat()[0]);
    const hits = search(ix, name.slice(2, 9).toUpperCase());
    expect(hits[0]).toMatchObject({ kind: "sml", id: row.sml_id, field: "chemical_name" });
  });

  it("emptyQueryYieldsNothing", () => {
    expect(search(ix, "   ")).toEqual([]);
  });

  it("mzQueryReturnsOnlyFeaturesWithinTolerance", () => {
    const target = m.smf.get(1)!.exp_mass_to_charge as number;
    const hits = search(ix, `mz:${target}±0.01`, 10000);
    const expected = [...m.smf.values()].filter((r) => Math.abs((r.exp_mass_to_charge as number) - target) <= 0.01).map((r) => r.smf_id);
    const got = hits.filter((h) => h.kind === "smf").map((h) => h.id);
    expect([...got].sort()).toEqual([...expected].sort());
    expect(got).toContain(1);
    expect(hits.every((h) => h.kind === "smf" || h.kind === "sme")).toBe(true);
    const smf = hits.filter((h) => h.kind === "smf");
    const d = (id: number | string) => Math.abs((m.smf.get(id as number)!.exp_mass_to_charge as number) - target);
    for (let i = 1; i < smf.length; i++) expect(d(smf[i].id)).toBeGreaterThanOrEqual(d(smf[i - 1].id));
  });

  it("groupsKindsInOrderAndRoutesMetadata", () => {
    const hits = search(ix, "a", 100000);
    const order = { sml: 0, smf: 1, sme: 2, metadata: 3 };
    for (let i = 1; i < hits.length; i++) expect(order[hits[i].kind]).toBeGreaterThanOrEqual(order[hits[i - 1].kind]);
    expect(hits.some((h) => h.kind === "metadata")).toBe(true);
    for (const h of hits.filter((x) => x.kind === "metadata")) expect(String(h.id)).toMatch(/^[a-z_]+\/[1-9][0-9]*$/);
  });

  it("exactIdMatchesComeFirst", () => {
    const hits = search(ix, "1", 100000);
    expect(hits[0]).toMatchObject({ kind: "sml", id: 1, field: "sml_id" });
    const firstOther = hits.findIndex((h) => h.field.endsWith("_id") === false);
    expect(firstOther).toBeGreaterThan(hits.findIndex((h) => h.kind === "sme" && h.id === 1));
    expect(hits.slice(0, firstOther).map((h) => h.kind)).toEqual(["sml", "smf", "sme"]);
  });

  it("findsMetadataByName", () => {
    const sw = String(m.meta.software[0].parameter?.name);
    const hits = search(ix, sw.toLowerCase());
    expect(hits).toContainEqual(expect.objectContaining({ kind: "metadata", id: `software/${m.meta.software[0].id}` }));
  });

  it("indexesStudyVariableGroupLabel", () => {
    const g = buildModel(loadFixture("svgroup-2.1.json"));
    const hits = search(buildSearchIndex(g), "treatment");
    expect(hits).toContainEqual(expect.objectContaining({ kind: "metadata", id: "study_variable_group/1", field: "name" }));
  });

  it("unparsableMzQueryYieldsNothing", () => {
    expect(search(ix, "mz:abc")).toEqual([]);
  });

  it("mzQueryReturnsSmeHitsToo", () => {
    const target = [...m.sme.values()].find((r) => Number.isFinite(r.exp_mass_to_charge as number))!.exp_mass_to_charge as number;
    const kinds = new Set(search(ix, `mz:${target}±0.01`).map((h) => h.kind));
    expect(kinds.has("sme")).toBe(true);
  });

  it("limitAppliesPerKind", () => {
    const syn = buildModel(loadFixture("lipidomics-2.1.json"));
    syn.smf.clear();
    syn.sme.clear();
    for (let i = 1; i <= 60; i++) syn.smf.set(i, { smf_id: i, sme_id_refs: [], abundance_assay: [], adduct_ion: "[M+H]1+", exp_mass_to_charge: 500 + i * 1e-6 });
    syn.sme.set(1, { sme_id: 1, spectra_ref: [], adduct_ion: "[M+H]1+", exp_mass_to_charge: 500 });
    const sx = buildSearchIndex(syn);
    for (const q of ["[m+h]1+", "mz:500±0.01"]) {
      const hits = search(sx, q);
      expect(hits.filter((h) => h.kind === "smf")).toHaveLength(50);
      expect(hits.filter((h) => h.kind === "sme")).toHaveLength(1);
    }
  });
});
