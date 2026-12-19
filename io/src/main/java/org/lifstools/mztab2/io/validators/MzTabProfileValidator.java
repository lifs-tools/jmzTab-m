/*
 * Copyright 2024 LIFS Tools Consortium.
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
package org.lifstools.mztab2.io.validators;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MzTabProfile;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import org.lifstools.mztab2.model.SmallMoleculeFeature;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import org.lifstools.mztab2.model.ValidationLocation;
import org.lifstools.mztab2.model.ValidationLocation.SectionEnum;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * Validates the mzTab-M profile of a parsed file. The profile declares which of
 * the four tables (metadata, small molecule summary, small molecule feature,
 * small molecule evidence) are present. This validator:
 * <ul>
 * <li>reads the declared {@code mzTab-profile} or, if absent, infers it from the
 * sections present (emitting an info message);</li>
 * <li>checks that the tables present match the declared/inferred profile and
 * flags prohibited (M+E, M+S+E) and discouraged (M+S+F) combinations;</li>
 * <li>enforces the profile-gated cross-reference rules on SMF_ID_REFS,
 * SME_ID_REFS and SME_ID_REF_ambiguity_code;</li>
 * <li>checks the conditional metadata fields that are only required when their
 * related table is present, tolerating (with an info mismatch message) fields
 * that are present although the related table is absent.</li>
 * </ul>
 *
 * @author nilshoffmann
 */
public class MzTabProfileValidator {

    private static final String SML_LABEL = "small molecule summary (SML)";
    private static final String SMF_LABEL = "small molecule feature (SMF)";
    private static final String SME_LABEL = "small molecule evidence (SME)";
    private static final String IDENTIFICATION_LABEL = "small molecule evidence (SME)";
    // where the profile messages are: the declared profile, or, when none is
    // declared, the metadata section
    private static final ValidationLocation PROFILE_KEY = Locations.metadataKey(
        Metadata.JSON_PROPERTY_MZ_TAB_PROFILE);
    private static final ValidationLocation METADATA = Locations.section(SectionEnum.MTD);
    // table columns of the row messages
    private static final String SMF_ID_REFS = "SMF_ID_REFS";
    private static final String SME_ID_REFS = "SME_ID_REFS";
    private static final String SME_ID_REF_AMBIGUITY_CODE = "SME_ID_REF_ambiguity_code";
    private static final String SME_ID = "SME_ID";

    /**
     * Validate the profile of the given metadata against the sections actually
     * present in the file.
     *
     * @param metadata the parsed metadata
     * @param smallMoleculeSummaryMap the parsed SML rows (may be empty), keyed
     * by their line in the file: the keys are the lines of row messages
     * @param smallMoleculeFeatureMap the parsed SMF rows (may be empty), keyed
     * by their line in the file
     * @param smallMoleculeEvidenceMap the parsed SME rows (may be empty), keyed
     * by their line in the file
     * @return the list of profile validation errors, may be empty
     */
    public List<MZTabError> validateProfile(Metadata metadata,
        Map<Integer, SmallMoleculeSummary> smallMoleculeSummaryMap,
        Map<Integer, SmallMoleculeFeature> smallMoleculeFeatureMap,
        Map<Integer, SmallMoleculeEvidence> smallMoleculeEvidenceMap) {
        return validateProfile(metadata, smallMoleculeSummaryMap,
            smallMoleculeFeatureMap, smallMoleculeEvidenceMap, ReadFailures.NONE);
    }

    /**
     * Validate the profile of the given metadata against the sections actually
     * present in the file, skipping the checks of values that could not be
     * read, so that a file with errors gets no follow-up messages (#420).
     *
     * @param metadata the parsed metadata
     * @param smallMoleculeSummaryMap the parsed SML rows (may be empty), keyed
     * by their line in the file: the keys are the lines of row messages
     * @param smallMoleculeFeatureMap the parsed SMF rows (may be empty), keyed
     * by their line in the file
     * @param smallMoleculeEvidenceMap the parsed SME rows (may be empty), keyed
     * by their line in the file
     * @param failures the cells and metadata keys that could not be read
     * @return the list of profile validation errors, may be empty
     */
    public List<MZTabError> validateProfile(Metadata metadata,
        Map<Integer, SmallMoleculeSummary> smallMoleculeSummaryMap,
        Map<Integer, SmallMoleculeFeature> smallMoleculeFeatureMap,
        Map<Integer, SmallMoleculeEvidence> smallMoleculeEvidenceMap,
        ReadFailures failures) {

        List<MZTabError> errors = new LinkedList<>();
        if (failures == null) {
            failures = ReadFailures.NONE;
        }

        boolean hasSml = smallMoleculeSummaryMap != null && !smallMoleculeSummaryMap.isEmpty();
        boolean hasSmf = smallMoleculeFeatureMap != null && !smallMoleculeFeatureMap.isEmpty();
        boolean hasSme = smallMoleculeEvidenceMap != null && !smallMoleculeEvidenceMap.isEmpty();

        boolean identificationPerformed = hasSme || carriesIdentifiers(
            smallMoleculeSummaryMap == null ? null : smallMoleculeSummaryMap.values());

        MzTabProfile declared = metadata.getMzTabProfile();
        String effectiveLabel;

        if (declared != null) {
            effectiveLabel = declared.getValue();
            checkTablesAgainstDeclaredProfile(declared, hasSml, hasSmf, hasSme, errors);
        } else if (failures.metadataKey(Metadata.JSON_PROPERTY_MZ_TAB_PROFILE)) {
            // the declared profile could not be read: nothing to infer (#420)
            MzTabProfile inferred = inferProfile(hasSml, hasSmf, hasSme);
            effectiveLabel = inferred != null ? inferred.getValue()
                : hasSml ? "M+S+E" : "M+E";
        } else {
            effectiveLabel = inferAndReport(hasSml, hasSmf, hasSme, errors);
        }

        // Conditional metadata fields: required only when their related table is
        // present, tolerated (info mismatch) when present but their table is absent.
        checkConditionalFields(metadata, hasSml, hasSmf, hasSme,
            identificationPerformed, effectiveLabel, failures, errors);

        // Cross-reference rules gated on the sections actually present.
        checkCrossReferences(hasSml, hasSmf, hasSme,
            smallMoleculeSummaryMap, smallMoleculeFeatureMap, failures, errors);

        // M+F+E: "Every SME row MUST be referenced by at least one SMF row via
        // SME_ID_REFS." (mzTab-M 2.1 l.26; #382)
        MzTabProfile effective = declared != null ? declared
            : inferProfile(hasSml, hasSmf, hasSme);
        if (effective == MzTabProfile.M_F_E && hasSmf && hasSme) {
            checkEvidenceReferenced(smallMoleculeFeatureMap,
                smallMoleculeEvidenceMap, failures, errors);
        }

        return errors;
    }

    /**
     * Returns true if any summary row carries an identifier, i.e. a non-null
     * {@code database_identifier}. Together with an SME section, this is what
     * the specification calls "identification has been performed", which makes
     * {@code database[1-n]} mandatory.
     *
     * @param smallMoleculeSummaries the SML rows, may be null or empty
     * @return true if at least one row has a database identifier
     */
    public static boolean carriesIdentifiers(
        @jakarta.annotation.Nullable Collection<SmallMoleculeSummary> smallMoleculeSummaries) {
        if (smallMoleculeSummaries == null) {
            return false;
        }
        for (SmallMoleculeSummary sml : smallMoleculeSummaries) {
            List<String> ids = sml.getDatabaseIdentifier();
            if (ids != null) {
                for (String id : ids) {
                    if (id != null && !id.trim().isEmpty() && !"null".equalsIgnoreCase(id.trim())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Infer the profile from the sections present.
     *
     * @param hasSml true if an SML section is present
     * @param hasSmf true if an SMF section is present
     * @param hasSme true if an SME section is present
     * @return the profile for the six legal combinations, or null for the
     * prohibited combinations M+E and M+S+E
     */
    @jakarta.annotation.Nullable
    public static MzTabProfile inferProfile(boolean hasSml, boolean hasSmf, boolean hasSme) {
        int code = (hasSml ? 4 : 0) | (hasSmf ? 2 : 0) | (hasSme ? 1 : 0);
        switch (code) {
            case 0:
                return MzTabProfile.M;
            case 4:
                return MzTabProfile.M_S;
            case 2:
                return MzTabProfile.M_F;
            case 3:
                return MzTabProfile.M_F_E;
            case 7:
                return MzTabProfile.M_S_F_E;
            case 6:
                return MzTabProfile.M_S_F;
            default: // 1 (M+E) and 5 (M+S+E)
                return null;
        }
    }

    /**
     * Infer the profile from the sections present, report prohibited and
     * discouraged combinations and emit an inferred-profile info message.
     *
     * @return the effective profile label for use in downstream messages
     */
    private String inferAndReport(boolean hasSml, boolean hasSmf, boolean hasSme,
        List<MZTabError> errors) {
        MzTabProfile profile = inferProfile(hasSml, hasSmf, hasSme);
        if (profile == null) {
            String label = hasSml ? "M+S+E" : "M+E";
            errors.add(new MZTabError(LogicalErrorType.ProfileUnsupportedCombination, -1, label).
                location(METADATA));
            return label;
        }
        if (profile == MzTabProfile.M_S_F) {
            // tolerated but discouraged
            errors.add(new MZTabError(LogicalErrorType.ProfileMSFDiscouraged, -1).
                location(METADATA));
        } else {
            errors.add(new MZTabError(LogicalErrorType.ProfileInferred, -1, profile.getValue()).
                location(METADATA));
        }
        return profile.getValue();
    }

    private void checkTablesAgainstDeclaredProfile(MzTabProfile declared,
        boolean hasSml, boolean hasSmf, boolean hasSme, List<MZTabError> errors) {
        boolean expectSml;
        boolean expectSmf;
        boolean expectSme;
        switch (declared) {
            case M:
                expectSml = false; expectSmf = false; expectSme = false;
                break;
            case M_S:
                expectSml = true; expectSmf = false; expectSme = false;
                break;
            case M_F:
                expectSml = false; expectSmf = true; expectSme = false;
                break;
            case M_S_F:
                expectSml = true; expectSmf = true; expectSme = false;
                errors.add(new MZTabError(LogicalErrorType.ProfileMSFDeclared, -1).
                    location(PROFILE_KEY));
                break;
            case M_F_E:
                expectSml = false; expectSmf = true; expectSme = true;
                break;
            case M_S_F_E:
            default:
                expectSml = true; expectSmf = true; expectSme = true;
                break;
        }
        checkTable(declared, expectSml, hasSml, SML_LABEL, errors);
        checkTable(declared, expectSmf, hasSmf, SMF_LABEL, errors);
        checkTable(declared, expectSme, hasSme, SME_LABEL, errors);
    }

    private void checkTable(MzTabProfile declared, boolean expected, boolean present,
        String label, List<MZTabError> errors) {
        if (expected && !present) {
            errors.add(new MZTabError(LogicalErrorType.ProfileTableMissing, -1,
                declared.getValue(), label).location(PROFILE_KEY));
        } else if (!expected && present) {
            errors.add(new MZTabError(LogicalErrorType.ProfileTableForbidden, -1,
                declared.getValue(), label).location(PROFILE_KEY));
        }
    }

    private void checkConditionalFields(Metadata metadata, boolean hasSml,
        boolean hasSmf, boolean hasSme, boolean identificationPerformed,
        String effectiveLabel, ReadFailures failures, List<MZTabError> errors) {

        // quantification_method: required when SML or SMF present.
        conditionalField(metadata.getQuantificationMethod() != null,
            hasSml || hasSmf, Metadata.JSON_PROPERTY_QUANTIFICATION_METHOD,
            SML_LABEL + "/" + SMF_LABEL, effectiveLabel, failures, errors);

        // small_molecule-quantification_unit: required when SML present.
        conditionalField(metadata.getSmallMoleculeQuantificationUnit() != null,
            hasSml, Metadata.JSON_PROPERTY_SMALL_MOLECULE_QUANTIFICATION_UNIT,
            SML_LABEL, effectiveLabel, failures, errors);

        // small_molecule_feature-quantification_unit: required when SMF present.
        conditionalField(metadata.getSmallMoleculeFeatureQuantificationUnit() != null,
            hasSmf, Metadata.JSON_PROPERTY_SMALL_MOLECULE_FEATURE_QUANTIFICATION_UNIT,
            SMF_LABEL, effectiveLabel, failures, errors);

        // id_confidence_measure[1-n]: required when SME present.
        conditionalField(metadata.getIdConfidenceMeasure() != null
            && !metadata.getIdConfidenceMeasure().isEmpty(),
            hasSme, Metadata.JSON_PROPERTY_ID_CONFIDENCE_MEASURE,
            SME_LABEL, effectiveLabel, failures, errors);

        // database[1-n]: required when identification was performed.
        conditionalField(metadata.getDatabase() != null
            && !metadata.getDatabase().isEmpty(),
            identificationPerformed, Metadata.JSON_PROPERTY_DATABASE,
            IDENTIFICATION_LABEL, effectiveLabel, failures, errors);
    }

    private void conditionalField(boolean present, boolean required,
        String fieldName, String sectionLabel, String effectiveLabel,
        ReadFailures failures, List<MZTabError> errors) {
        // id_confidence_measure[1-n] and database[1-n] are lists of elements
        ValidationLocation location = Metadata.JSON_PROPERTY_ID_CONFIDENCE_MEASURE.
            equals(fieldName) || Metadata.JSON_PROPERTY_DATABASE.equals(fieldName)
                ? Locations.metadataGroup(fieldName) : Locations.metadataKey(fieldName);
        if (required && !present && !failures.metadataKey(fieldName)) {
            // a value that could not be read was reported (#420)
            errors.add(new MZTabError(LogicalErrorType.NotDefineInMetadata, -1, fieldName).
                location(location));
        } else if (!required && present) {
            errors.add(new MZTabError(LogicalErrorType.ProfileFieldMismatch, -1,
                fieldName, effectiveLabel, sectionLabel).location(location));
        }
    }

    private void checkCrossReferences(boolean hasSml, boolean hasSmf, boolean hasSme,
        Map<Integer, SmallMoleculeSummary> smlMap,
        Map<Integer, SmallMoleculeFeature> smfMap, ReadFailures failures,
        List<MZTabError> errors) {

        if (hasSml) {
            for (Map.Entry<Integer, SmallMoleculeSummary> row : smlMap.entrySet()) {
                SmallMoleculeSummary sml = row.getValue();
                if (sml == null || failures.cell(row.getKey(), SMF_ID_REFS)) {
                    continue;
                }
                boolean hasRefs = sml.getSmfIdRefs() != null && !sml.getSmfIdRefs().isEmpty();
                if (!hasSmf && hasRefs) {
                    // M+S: no feature section, so SMF_ID_REFS MUST be null.
                    errors.add(new MZTabError(LogicalErrorType.ProfileSmfIdRefsForbidden,
                        row.getKey(), String.valueOf(sml.getSmlId())).column(SMF_ID_REFS));
                } else if (hasSmf && !hasRefs) {
                    // M+S+F and M+S+F+E: each summary MUST reference at least one feature.
                    errors.add(new MZTabError(LogicalErrorType.ProfileSmfIdRefsRequired,
                        row.getKey(), String.valueOf(sml.getSmlId())).column(SMF_ID_REFS));
                }
            }
        }

        if (hasSmf) {
            for (Map.Entry<Integer, SmallMoleculeFeature> row : smfMap.entrySet()) {
                SmallMoleculeFeature smf = row.getValue();
                if (smf == null || failures.cell(row.getKey(), SME_ID_REFS)) {
                    continue;
                }
                boolean hasRefs = smf.getSmeIdRefs() != null && !smf.getSmeIdRefs().isEmpty();
                if (!hasSme && hasRefs) {
                    // M+F and M+S+F: no evidence section, so SME_ID_REFS MUST be null.
                    errors.add(new MZTabError(LogicalErrorType.ProfileSmeIdRefsForbidden,
                        row.getKey(), String.valueOf(smf.getSmfId())).column(SME_ID_REFS));
                }
                // A feature without SME_ID_REFS is an unidentified feature and is
                // legitimate even when an evidence section is present, so there is
                // no per-feature "must reference evidence" check here.

                if (!failures.cell(row.getKey(), SME_ID_REF_AMBIGUITY_CODE)) {
                    checkAmbiguityCode(row.getKey(), smf, hasSme, errors);
                }
            }
        }
    }

    /**
     * Reports each SME row that no SMF row references. Nothing is reported
     * if an SME_ID_REFS cell could not be read, as it may hold the reference;
     * an SME row whose SME_ID could not be read is skipped (#420).
     */
    private void checkEvidenceReferenced(Map<Integer, SmallMoleculeFeature> smfMap,
        Map<Integer, SmallMoleculeEvidence> smeMap, ReadFailures failures,
        List<MZTabError> errors) {
        Set<Integer> referenced = new HashSet<>();
        for (Map.Entry<Integer, SmallMoleculeFeature> row : smfMap.entrySet()) {
            SmallMoleculeFeature smf = row.getValue();
            if (smf == null || failures.cell(row.getKey(), SME_ID_REFS)) {
                return;
            }
            if (smf.getSmeIdRefs() != null) {
                referenced.addAll(smf.getSmeIdRefs());
            }
        }
        for (Map.Entry<Integer, SmallMoleculeEvidence> row : smeMap.entrySet()) {
            SmallMoleculeEvidence sme = row.getValue();
            if (sme == null || sme.getSmeId() == null
                || failures.cell(row.getKey(), SME_ID)) {
                continue;
            }
            if (!referenced.contains(sme.getSmeId())) {
                errors.add(new MZTabError(LogicalErrorType.SmeNotReferenced,
                    row.getKey(), String.valueOf(sme.getSmeId())).column(SME_ID));
            }
        }
    }

    /**
     * SME_ID_REF_ambiguity_code: "If multiple values are given under
     * SME_ID_REFS, one of the following codes MUST be provided. 1=...; 2=...;
     * 3=... If there are no or one value under SME_ID_REFs, this MUST be
     * reported as null." (mzTab-M 2.0 l.1385, 2.1 l.1700; #382). The values
     * of SME_ID_REFS of a file without SME section are themselves an error
     * (Error-2060), so their number is not checked then.
     */
    private void checkAmbiguityCode(int line, SmallMoleculeFeature smf,
        boolean hasSme, List<MZTabError> errors) {
        Integer code = smf.getSmeIdRefAmbiguityCode();
        int refs = smf.getSmeIdRefs() == null ? 0 : smf.getSmeIdRefs().size();
        String smfId = String.valueOf(smf.getSmfId());
        if (refs == 0 && code != null) {
            errors.add(new MZTabError(LogicalErrorType.ProfileAmbiguityCodeMustBeNull,
                line, smfId).column(SME_ID_REF_AMBIGUITY_CODE));
        } else if (refs == 1 && code != null && hasSme) {
            errors.add(new MZTabError(LogicalErrorType.AmbiguityCodeSingleRef,
                line, smfId, String.valueOf(code)).column(SME_ID_REF_AMBIGUITY_CODE));
        } else if (refs > 1 && hasSme && (code == null || code < 1 || code > 3)) {
            errors.add(new MZTabError(LogicalErrorType.AmbiguityCodeRequired,
                line, smfId, String.valueOf(refs), String.valueOf(code)).
                column(SME_ID_REF_AMBIGUITY_CODE));
        }
    }
}
