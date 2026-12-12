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
package org.lifstools.mztab2.validation;

import info.psidev.cvmapping.CvMapping;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import org.lifstools.mztab2.model.SmallMoleculeFeature;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import org.lifstools.mztab2.model.StudyVariableGroup;
import org.lifstools.mztab2.model.ValidationMessage;
import static org.lifstools.mztab2.test.utils.ClassPathFile.MASSTER_MTBLS39_TRIMMED_2_1;
import org.lifstools.mztab2.test.utils.ExtractClassPathFiles;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Tests the rules of the default mapping file, mzTab-M-mapping.xml, without
 * network access.
 *
 * @author nilshoffmann
 */
public class MappingRulesTest {

    static final StubLookupService LOOKUP = new StubLookupService(Map.of(
        "MS:1001805", Set.of("MS:1001844", "MS:1002887"),
        "MS:1003303", Set.of("MS:1003306"),
        "MS:1002888", Set.of("MS:1002890"),
        "NCIT:C48207", Set.of("NCIT:C67432"),
        "NCIT:C48453", Set.of("NCIT:C48512"),
        "UO:0000051", Set.of("UO:0000065")));

    @RegisterExtension
    static final ExtractClassPathFiles EXTRACT_FILES = new ExtractClassPathFiles(
        MASSTER_MTBLS39_TRIMMED_2_1);

    private static final List<String> UNIT_RULES = List.of(
        "small_molecule_quantification_unit_must",
        "small_molecule_feature_quantification_unit_must");

    private static final List<String> CONFIDENCE_RULES = List.of(
        "id_confidence_measure_must", "best_id_confidence_measure_must");

    private MzTab mzTab;

    @BeforeEach
    public void setUp() {
        mzTab = fixture();
    }

    /**
     * The file these tests start from.
     *
     * @return a new copy
     */
    static MzTab fixture() {
        MzTab mzTab = MzTabValidatorTest.createTestFile();
        mzTab.getMetadata().
            smallMoleculeQuantificationUnit(param("UO", "UO:0000065", "nanomolar")).
            smallMoleculeFeatureQuantificationUnit(param("UO", "UO:0000065", "nanomolar")).
            addIdConfidenceMeasureItem(param("MS", "MS:1002890", "fragmentation score"));
        mzTab.addSmallMoleculeSummaryItem(new SmallMoleculeSummary().smlId(1).
            bestIdConfidenceMeasure(param("MS", "MS:1002890", "fragmentation score")));
        return mzTab;
    }

    @Test
    public void quantificationUnitsMayBeUoNcitOrQuantificationDatatypes() {
        for (Parameter unit : List.of(
            param("UO", "UO:0000065", "nanomolar"),
            param("NCIT", "NCIT:C67432", "Nanomole per Liter"),
            param("NCIT", "NCIT:C48512", "Mole"),
            param("MS", "MS:1001844", "MS1 feature area"),
            param("MS", "MS:1002887", "Progenesis QI normalised abundance"))) {
            mzTab.getMetadata().smallMoleculeQuantificationUnit(unit).
                smallMoleculeFeatureQuantificationUnit(unit);
            List<ValidationMessage> ms = messagesOf(UNIT_RULES);
            assertTrue(ms.isEmpty(), () -> unit + ": " + ms);
        }
    }

    @Test
    public void aQuantificationUnitOutsideTheRulesIsStillAnError() {
        Parameter unit = param("MS", "MS:1000040", "m/z");
        mzTab.getMetadata().smallMoleculeQuantificationUnit(unit).
            smallMoleculeFeatureQuantificationUnit(unit);
        List<ValidationMessage> ms = messagesOf(UNIT_RULES);
        assertFalse(ms.isEmpty());
        ms.forEach(m -> assertTrue(m.getCode().startsWith("[Error-"), m.getCode()));
    }

    @Test
    public void spectralSimilarityScoresAreConfidenceMeasures() {
        Parameter score = param("MS", "MS:1003306", "shared peak count");
        mzTab.getMetadata().addIdConfidenceMeasureItem(score);
        mzTab.getSmallMoleculeSummary().get(0).bestIdConfidenceMeasure(score);
        List<ValidationMessage> ms = messagesOf(CONFIDENCE_RULES);
        assertTrue(ms.isEmpty(), () -> ms.toString());
    }

    @Test
    public void rulesOnAnAbsentTableDoNotApply() {
        // a summary-only file: no evidence table
        List<ValidationMessage> ms = messagesOf(List.of("ms_level_must",
            "identification_method_must", "derivatized_form_may"));
        assertTrue(ms.isEmpty(), () -> ms.toString());
        mzTab.getSmallMoleculeSummary().clear();
        List<ValidationMessage> sms = messagesOf(CONFIDENCE_RULES);
        assertTrue(sms.isEmpty(), () -> sms.toString());
    }

    @Test
    public void rulesOnAPresentTableStillApply() {
        mzTab.addSmallMoleculeEvidenceItem(new SmallMoleculeEvidence().smeId(1).
            msLevel(param("MS", "MS:1000040", "m/z")));
        List<ValidationMessage> ms = messagesOf(List.of("ms_level_must"));
        assertEquals(1, ms.size(), () -> ms.toString());
        assertTrue(ms.get(0).getCode().startsWith("[Error-3005]"), ms.get(0).getCode());
    }

    @Test
    public void fieldsTheProfileRequiresOnlyWithATableAreNotMissingWithoutIt() {
        // as MzTabProfileValidator: id_confidence_measure with SME, the quantification
        // units with SML and SMF; this file has a summary table only
        mzTab.getMetadata().setIdConfidenceMeasure(new java.util.ArrayList<>());
        mzTab.getMetadata().setSmallMoleculeFeatureQuantificationUnit(null);
        List<ValidationMessage> ms = messagesOf(List.of("id_confidence_measure_must",
            "small_molecule_feature_quantification_unit_must"));
        assertTrue(ms.isEmpty(), () -> ms.toString());

        mzTab.addSmallMoleculeEvidenceItem(new SmallMoleculeEvidence().smeId(1).
            msLevel(param("MS", "MS:1000511", "ms level")));
        // conditional on the profile in mzTab-M 2.1: an Info here, the
        // profile check reports it as missing (#454)
        List<ValidationMessage> sme = messagesOf(List.of("id_confidence_measure_must"));
        assertEquals(1, sme.size(), () -> sme.toString());
        assertTrue(sme.get(0).getCode().startsWith("[Info-3010]"), sme.get(0).getCode());
    }

    @Test
    public void databaseIsRequiredOnlyWhenIdentificationWasPerformed() {
        // no evidence table and no summary row with a database identifier
        assertTrue(mzTab.getMetadata().getDatabase().isEmpty());
        List<ValidationMessage> ms = messagesOf(List.of("database_must"));
        assertTrue(ms.isEmpty(), () -> ms.toString());

        mzTab.getSmallMoleculeSummary().get(0).addDatabaseIdentifierItem("HMDB:HMDB0000001");
        assertMissing("database_must");

        mzTab = fixture();
        mzTab.addSmallMoleculeEvidenceItem(new SmallMoleculeEvidence().smeId(1).
            msLevel(param("MS", "MS:1000511", "ms level")));
        assertMissing("database_must");
    }

    @Test
    public void aSummaryWithoutIdentificationsNeedsNoBestIdConfidenceMeasure() {
        assertFalse(CvMappingValidator.isRequired(mzTab, "/smallMoleculeSummary/@bestIdConfidenceMeasure"));
        mzTab.getSmallMoleculeSummary().get(0).addDatabaseIdentifierItem("HMDB:HMDB0000001");
        assertTrue(CvMappingValidator.isRequired(mzTab, "/smallMoleculeSummary/@bestIdConfidenceMeasure"));
    }

    @Test
    public void aMetadataOnlyFileNeedsNoQuantificationMethod() {
        assertTrue(CvMappingValidator.isRequired(mzTab, "/metadata/@quantificationMethod"));
        mzTab.getSmallMoleculeSummary().clear();
        assertFalse(CvMappingValidator.isRequired(mzTab, "/metadata/@quantificationMethod"));
        mzTab.addSmallMoleculeFeatureItem(new SmallMoleculeFeature().smfId(1));
        assertTrue(CvMappingValidator.isRequired(mzTab, "/metadata/@quantificationMethod"));
    }

    @Test
    public void aFeatureAlignmentWithoutIdentificationsNeedsNoDatabaseOrConfidenceMeasure()
        throws Exception {
        // M+S+F, no SME section, no database identifiers: as the specification's
        // profile table, database[1-n] and id_confidence_measure are optional
        // its ms_runs have a format without id_format: Warn-2100 (#421)
        MzTab masster = SemanticTestResources.parseResource(EXTRACT_FILES.getBaseDir(),
            MASSTER_MTBLS39_TRIMMED_2_1.fileName(), MZTabErrorType.Level.Error, 0);
        assertTrue(masster.getMetadata().getDatabase() == null
            || masster.getMetadata().getDatabase().isEmpty());
        List<ValidationMessage> ms = CvMappingValidator.of(mapping(), LOOKUP, true).
            validate(masster).stream().
            filter(m -> m.getCode().startsWith("[Error-3010]")).
            collect(Collectors.toList());
        assertTrue(ms.isEmpty(), () -> ms.toString());
    }

    @Test
    public void whetherAnElementIsRequiredIsDecidedByTheElementPath() {
        // the fixture has a summary table only, without identifications
        assertFalse(CvMappingValidator.isRequired(mzTab, "/smallMoleculeEvidence/@msLevel"));
        assertFalse(CvMappingValidator.isRequired(mzTab, "/smallMoleculeFeature/@charge"));
        assertFalse(CvMappingValidator.isRequired(mzTab, "/smallMoleculeSummary/@bestIdConfidenceMeasure"));
        assertTrue(CvMappingValidator.isRequired(mzTab, "/metadata/sample/@species"));
        assertTrue(CvMappingValidator.isRequired(mzTab, "/metadata/software/@parameter"));
        assertFalse(CvMappingValidator.isRequired(mzTab, "/metadata/@idConfidenceMeasure"));
        assertFalse(CvMappingValidator.isRequired(mzTab, "/metadata/@smallMoleculeFeatureQuantificationUnit"));
        assertTrue(CvMappingValidator.isRequired(mzTab, "/metadata/@smallMoleculeQuantificationUnit"));
        assertTrue(CvMappingValidator.isRequired(mzTab, "/metadata/@quantificationMethod"));
        assertFalse(CvMappingValidator.isRequired(mzTab, "/metadata/database/@param"));
    }

    /**
     * The rule study_variable_group_type_may is MAY, so whatever it reports
     * about the type of a study variable group is an Info; it cannot
     * contradict the structural Warn-2103 for a type that is not a STATO term
     * (#386). Without any group, the type is missing (Info-3010). The terms of
     * the rule do not allow children; a term outside the rule is its
     * Info-3005 (#457), a group without type its Info-3010 for the file, as
     * for any MAY rule whose value is null (#454). A user parameter gives no
     * message of this rule: the structural Warn-2103 is the only message
     * about such a type.
     */
    @Test
    public void aStudyVariableGroupTypeIsReportedAtMostAsInfo() {
        List<String> rule = List.of("study_variable_group_type_may");
        List<ValidationMessage> noGroup = messagesOf(rule);
        assertEquals(1, noGroup.size(), () -> noGroup.toString());
        assertTrue(noGroup.get(0).getCode().startsWith("[Info-3010]"), noGroup.get(0).getCode());

        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(new Parameter().name("treatment"));
        mzTab.getMetadata().addStudyVariableGroupItem(group);
        for (Parameter type : java.util.Arrays.asList(null,
            param("STATO", "STATO:0000252", "categorical variable"),
            param("STATO", "STATO:0000228", "ordinal variable"),
            param("OBI", "OBI:0000750", "study design independent variable"),
            new Parameter().name("categorical"))) {
            group.type(type);
            List<ValidationMessage> ms = messagesOf(rule);
            ms.forEach(m -> assertEquals(ValidationMessage.MessageTypeEnum.INFO,
                m.getMessageType(), () -> type + ": " + m));
            boolean reported = type == null
                || "OBI:0000750".equals(type.getCvAccession());
            assertEquals(reported ? 1 : 0, ms.size(), () -> type + ": " + ms);
        }
    }

    /**
     * The field is conditional on the profile in mzTab-M 2.1: the profile
     * check reports it as missing, the rule only with an Info (#454).
     */
    private void assertMissing(String ruleId) {
        List<ValidationMessage> ms = messagesOf(List.of(ruleId));
        assertEquals(1, ms.size(), () -> ms.toString());
        assertTrue(ms.get(0).getCode().startsWith("[Info-3010]"), ms.get(0).getCode());
    }

    private List<ValidationMessage> messagesOf(List<String> ruleIds) {
        return CvMappingValidator.of(mapping(), LOOKUP, true).
            validate(mzTab).stream().
            filter(m -> m.getRuleId() != null && ruleIds.contains(m.getRuleId())).
            collect(Collectors.toList());
    }

    static CvMapping mapping() {
        try {
            return (CvMapping) JAXBContext.newInstance(CvMapping.class).
                createUnmarshaller().
                unmarshal(MappingRulesTest.class.getResource(
                    "/mappings/mzTab-M-mapping.xml"));
        } catch (JAXBException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static Parameter param(String cvLabel, String accession, String name) {
        return new Parameter().cvLabel(cvLabel).cvAccession(accession).name(name);
    }
}
