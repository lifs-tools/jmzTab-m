/*
 * Copyright 2018 LIFS Tools Consortium.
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
package org.lifstools.mztab2.test.utils;

/**
 * Test files enum to configure test files.
 *
 * @author nilshoffmann
 */
public enum ClassPathFile {

    MTDFILE("/testset/", "mtdFile.txt"),
    MTBLS263("/metabolomics/", "MTBLS263.mztab"),
    MOUSELIVER_NEGATIVE("/metabolomics/", "MouseLiver_negative.mzTab"),
    MOUSELIVER_NEGATIVE_MZTAB_NULL_COLUNIT("/metabolomics/",
        "MouseLiver_negative_mztab_null-colunit.txt"),
    STANDARDMIX_NEGATIVE_EXPORTPOSITIONLEVEL("/metabolomics/",
        "StandardMix_negative_exportPositionLevel.mzTab"),
    STANDARDMIX_NEGATIVE_EXPORTSPECIESLEVEL("/metabolomics/",
        "StandardMix_negative_exportSpeciesLevel.mzTab"),
    STANDARDMIX_POSITIVE_EXPORTPOSITIONLEVEL("/metabolomics/",
        "StandardMix_positive_exportPositionLevel.mzTab"),
    STANDARDMIX_POSITIVE_EXPORTSPECIESLEVEL("/metabolomics/",
        "StandardMix_positive_exportSpeciesLevel.mzTab"),
    GCXGC_MS_EXAMPLE("/metabolomics/", "gcxgc-ms-example.mztab"),
    LIPIDOMICS_EXAMPLE("/metabolomics/", "lipidomics-example.mzTab"),
    LIPIDOMICS_EXAMPLE_WRONG_MSSCAN_REF("/metabolomics/", "lipidomics-example-wrong-msscan-ref.mzTab"),
    MINIMAL_EXAMPLE("/metabolomics/", "minimal-m-2.0.mztab"),
    XCMS_EXAMPLE("/metabolomics/", "xcms-test-export.mztab"),
    XCMS_NO_SML_EXAMPLE("/metabolomics/", "xcms-test-export-nosml.mztab"),
    STUDY_VARIABLE_GROUP("/metabolomics/", "study-variable-group.mztab"),
    STUDY_VARIABLE_GROUP_OFFICIAL_EXAMPLE("/metabolomics/", "example_study_variable_group.mztab"),
    PROFILE_M("/metabolomics/", "profile-m-2.1.mztab"),
    PROFILE_MS("/metabolomics/", "profile-ms-2.1.mztab"),
    PROFILE_MF("/metabolomics/", "profile-mf-2.1.mztab"),
    PROFILE_MFE("/metabolomics/", "profile-mfe-2.1.mztab"),
    PROFILE_LEGACY_MFE("/metabolomics/", "profile-legacy-mfe-2.1.mztab"),
    PROFILE_FORBIDDEN_TABLE("/metabolomics/", "profile-forbidden-table-2.1.mztab"),
    PROFILE_MISSING_TABLE("/metabolomics/", "profile-missing-table-2.1.mztab"),
    OFFICIAL_PROFILE_M("/metabolomics/", "official-profile-m.mztab"),
    OFFICIAL_PROFILE_MS("/metabolomics/", "official-profile-ms.mztab"),
    OFFICIAL_PROFILE_MF("/metabolomics/", "official-profile-mf.mztab"),
    OFFICIAL_PROFILE_MFE("/metabolomics/", "official-profile-mfe.mztab"),
    /**
     * Trimmed copy (all MTD/SMH/SML/SFH lines, first 25 SMF rows) of
     * HUPO-PSI/mzTab-M examples/2.1/pending-validator/xcms+MsIO_0.0.11_MTBLS4381_onlySMF.mztab,
     * reproducing lifs-tools/jmzTab-m#187 (213 assay columns followed by two
     * opt_global columns in SFH).
     */
    XCMS_MSIO_MTBLS4381_ONLY_SMF_TRIMMED("/metabolomics/", "xcms-msio-0.0.11-MTBLS4381-onlySMF-trimmed.mztab"),
    /**
     * Copy of HUPO-PSI/mzTab-M
     * examples/2.1/pending-validator/manual_null_null_all-features_v2.1.mztab
     * (HUPO-PSI/mzTab-M@5641c5e), which uses every mzTab-M 2.1 metadata
     * field: protocols, extended parameters, study_variable ms_run_refs
     * (lifs-tools/jmzTab-m#301, #253).
     */
    ALL_FEATURES_2_1("/metabolomics/", "all-features-2.1.mztab"),
    /**
     * Adapted from HUPO-PSI/mzTab-M
     * examples/2.1/pending-validator/manual_null_null_MSF-feature-alignment_v2.1.mztab
     * (HUPO-PSI/mzTab-M#199), which declares the profile M+S+F, with two changes:
     * the SML reliability {@code null} is 4, and the study variable names
     * "day 0" and "day 1" are "0" and "1".
     */
    MSF_FEATURE_ALIGNMENT("/metabolomics/", "msf-feature-alignment-2.1.mztab"),
    /**
     * Copy of HUPO-PSI/mzTab-M
     * examples/2.0/rikenlipidomics2mztabm_1.0_2_Mouse_Brain_1.mztab, an
     * mzTab-M 2.0 file whose study variables have a genotype factor.
     */
    RIKEN_MOUSE_BRAIN_2_0("/metabolomics/upgrade/", "riken-mouse-brain-2.0.mztab"),
    /**
     * Copy of HUPO-PSI/mzTab-M examples/2.0/manual_null_MTBLS263.mztab, an
     * mzTab-M 2.0 file with warnings of its own (Warn-1039, Warn-1043) that
     * the upgrade does not change.
     */
    MTBLS263_2_0("/metabolomics/upgrade/", "mtbls263-2.0.mztab"),
    /**
     * Copy of HUPO-PSI/mzTab-M examples/2.0/msdial_4_gcms_tms_height_mzTab.mztab.
     */
    MSDIAL_4_GCMS_2_0("/metabolomics/upgrade/", "msdial-4-gcms-2.0.mztab"),
    /**
     * The metadata section and the first 20 SML rows of HUPO-PSI/mzTab-M
     * examples/2.0/lipidcompass-script_226ea96_MTD_SML_LCS-00001-01.mztab. Its
     * study variable factors do not map to study variable groups.
     */
    LIPIDCOMPASS_TRIMMED_2_0("/metabolomics/upgrade/", "lipidcompass-trimmed-2.0.mztab"),
    /**
     * The metadata section, the first 20 SML rows and the SMF rows they
     * reference of HUPO-PSI/mzTab-M
     * examples/2.1/masster_0.16.11_MTBLS39_v2.1.mztab: an M+S+F file without
     * identifications, so without database[1-n] and id_confidence_measure.
     */
    MASSTER_MTBLS39_TRIMMED_2_1("/metabolomics/", "masster-mtbls39-trimmed-2.1.mztab"),
    /**
     * The metadata section, the SFH header and the first 25 SMF rows of
     * HUPO-PSI/mzTab-M
     * examples/2.1/xcms+MsIO_0.0.11_MTBLS1820_onlySMF_v2.1.mztab
     * (HUPO-PSI/mzTab-M@3da3bcf): the current xcms export, an M+F file
     * (mzTab-M 2.1.0-M) with features only. The older 2.0 export of xcms is
     * {@link #XCMS_EXAMPLE}.
     */
    XCMS_MSIO_MTBLS1820_ONLY_SMF_TRIMMED_2_1("/metabolomics/", "xcms-msio-0.0.11-MTBLS1820-onlySMF-trimmed-2.1.mztab");

    private final String resourcePathPrefix;
    private final String fileName;

    ClassPathFile(String resourcePathPrefix, String fileName) {
        this.resourcePathPrefix = resourcePathPrefix;
        this.fileName = fileName;
    }

    public String fileName() {
        return fileName;
    }

    public String resourcePath() {
        return resourcePathPrefix + fileName();
    }

}
