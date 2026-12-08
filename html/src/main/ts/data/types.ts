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
import type { Num } from "./decode";

export interface ReportInfo {
  jmztabm_version: string;
  generated: string;
  /** null when the report was not generated from a named file. */
  source_file: string | null;
  /** null when there is no model or no metadata. */
  mztab_version: string | null;
  plotly: string;
}

/** A validation message as serialised by Jackson (snake_case keys). */
export interface MessageJson {
  code: string;
  category: string;
  message_type?: string;
  message: string;
  line_number?: number | null;
  suggestion?: string | null;
  rule_id?: string | null;
  location?: unknown;
  [key: string]: unknown;
}

export interface Param {
  id?: number | null;
  cv_label: string | null;
  cv_accession: string | null;
  name: string | null;
  value: string | null;
}

export interface OptColumn {
  identifier: string;
  param: Param | null;
  value: string | null;
}

/**
 * Reference slots are typed as the resolved object, which is what buildModel produces.
 * A bare id that cannot be resolved stays a number at runtime (and is logged).
 */
export type Ref<T> = T;

export interface Instrument { id: number; name?: Param | null; source?: Param | null; analyzer?: Param[]; detector?: Param | null; [k: string]: unknown }
export interface Sample { id: number; name?: string | null; [k: string]: unknown }
export interface MsRun {
  id: number;
  name?: string | null;
  location: string;
  instrument_ref?: Ref<Instrument> | null;
  [k: string]: unknown;
}
export interface Assay {
  id: number;
  name?: string | null;
  sample_ref?: Ref<Sample> | null;
  ms_run_ref: Ref<MsRun>[];
  [k: string]: unknown;
}
export interface StudyVariable {
  id: number;
  name?: string | null;
  assay_refs: Ref<Assay>[];
  factors: Param[];
  [k: string]: unknown;
}
export interface StudyVariableGroup {
  id: number;
  study_variable_refs: Ref<StudyVariable>[];
  [k: string]: unknown;
}

export interface Contact { id: number; name?: string | null; affiliation?: string | null; email?: string | null; orcid?: string | null }
export interface PublicationItem { type?: string | null; accession?: string | null }
export interface Publication { id: number; publicationItems?: PublicationItem[] }
export interface Software { id: number; parameter?: Param | null; setting?: string[] }
export interface Cv { id: number; label?: string | null; full_name?: string | null; version?: string | null; uri?: string | null }
export interface Database { id: number; param?: Param | null; prefix?: string | null; version?: string | null; uri?: string | null }
export interface UriItem { id: number; value?: string | null }
export interface SampleProcessing { id: number; sampleProcessing?: Param[] }

/** Metadata as read by buildModel (identity references are resolved in place). */
export interface MetadataJson {
  [k: string]: unknown;
  assay: Assay[];
  study_variable: Ref<StudyVariable>[];
  study_variable_group: StudyVariableGroup[];
  ms_run: MsRun[];
  sample: Sample[];
  instrument: Instrument[];
}

/** Metadata with every identity reference replaced by the referenced object. */
export interface ResolvedMetadata {
  [k: string]: unknown;
  assay: Assay[];
  study_variable: StudyVariable[];
  study_variable_group: StudyVariableGroup[];
  ms_run: MsRun[];
  sample: Sample[];
  instrument: Instrument[];
  contact: Contact[];
  publication: Publication[];
  software: Software[];
  cv: Cv[];
  database: Database[];
  uri: UriItem[];
  external_study_uri: UriItem[];
  sample_processing: SampleProcessing[];
  derivatization_agent: Param[];
}

export interface SpectraRef {
  ms_run: Ref<MsRun>;
  reference: string;
}

export interface SmlRow {
  sml_id: number;
  smf_id_refs: number[];
  abundance_assay: Num[];
  abundance_study_variable: Num[];
  abundance_variation_study_variable: Num[];
  [k: string]: unknown;
}
export interface SmfRow {
  smf_id: number;
  sme_id_refs: number[];
  abundance_assay: Num[];
  [k: string]: unknown;
}
export interface SmeRow {
  sme_id: number;
  spectra_ref: SpectraRef[];
  ms_level?: Param | null;
  [k: string]: unknown;
}

/** Standard mzTab-M JSON as written by a plain Jackson ObjectMapper (top-level keys are camelCase). */
export interface MzTabJson {
  metadata: MetadataJson;
  smallMoleculeSummary: SmlRow[];
  smallMoleculeFeature: SmfRow[];
  smallMoleculeEvidence: SmeRow[];
  comment?: unknown[];
  [k: string]: unknown;
}

export interface ReportData {
  report_info: ReportInfo;
  mztab: MzTabJson | null;
  messages: MessageJson[];
}

export interface ViewModel {
  info: ReportInfo;
  messages: MessageJson[];
  hasModel: boolean;
  meta: ResolvedMetadata;
  /** Insertion order is file order. */
  sml: Map<number, SmlRow>;
  smf: Map<number, SmfRow>;
  sme: Map<number, SmeRow>;
  /** SMF id to the SML rows that list it. */
  smlForSmf: Map<number, number[]>;
  /** SME id to the SMF rows that list it. */
  smfForSme: Map<number, number[]>;
  /** Sorted by id; index k corresponds to abundance index k. */
  assays: Assay[];
  studyVariables: StudyVariable[];
  /** Key "sml:12" / "smf:40" to a human readable message. */
  abundanceWarnings: Map<string, string>;
}

export type MsLevel = number | "unknown";
