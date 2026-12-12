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
import info.psidev.cvmapping.CvMappingRule;
import info.psidev.cvmapping.CvReference;
import info.psidev.cvmapping.CvTerm;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import jakarta.xml.bind.JAXBContext;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lifstools.mztab2.model.Database;
import org.lifstools.mztab2.model.Instrument;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.Sample;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import org.lifstools.mztab2.model.Software;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.validation.handlers.SpecRequirements;

/**
 * How a CV mapping rule is evaluated: per element of its scopePath (#455),
 * with the presence check on cv parameters only (#454), isRepeatable (#456)
 * and every term the rule does not allow reported (#457). The cases follow
 * the reproductions of the issues on minimal-m-2.0.mztab, without network.
 *
 * @author nilshoffmann
 */
public class CvRuleEvaluationTest {

    private static final StubLookupService LOOKUP = new StubLookupService(Map.of(
        "NCBITaxon:1", Set.of("NCBITaxon:9606", "NCBITaxon:573824", "NCBITaxon:12130"),
        "PRIDE:0000033", Set.of("PRIDE:0000035"),
        "MS:1001013", Set.of("MS:1001084", "MS:1001142"),
        "MS:1001347", Set.of("MS:1001348"),
        "MS:1000458", Set.of("MS:1000073", "MS:1000598"),
        "MS:1000031", Set.of("MS:1000449", "MS:1000484"),
        "MS:1001080", Set.of("MS:1001081"),
        "MS:1000451", Set.of("MS:1000291", "MS:1000484"),
        "DOID:4", Set.of("DOID:684", "DOID:9452"),
        "CHEBI:23367", Set.of("CHEBI:85154", "CHEBI:85155")));

    private MzTab mzTab;

    @BeforeEach
    public void setUp() {
        mzTab = new MzTab().metadata(new org.lifstools.mztab2.model.Metadata().
            mzTabVersion("2.0.0-M").
            mzTabID("minimal").
            addMsRunItem(new MsRun().id(1).
                addScanPolarityItem(param("MS", "MS:1000130", "positive scan"))).
            addMsRunItem(new MsRun().id(2).
                addScanPolarityItem(param("MS", "MS:1000130", "positive scan"))).
            addInstrumentItem(new Instrument().id(1).
                name(param("MS", "MS:1000449", "LTQ Orbitrap")).
                source(param("MS", "MS:1000073", "ESI"))).
            addInstrumentItem(new Instrument().id(2).
                name(new Parameter().cvLabel("MS").cvAccession("MS:1000031").
                    name("Instrument model").value("name of the instrument not included in the CV")).
                source(param("MS", "MS:1000598", "ETD"))).
            addSampleItem(new Sample().id(1).
                addSpeciesItem(param("NCBITaxon", "NCBITaxon:9606", "Homo sapiens (Human)")).
                addSpeciesItem(param("NCBITaxon", "NCBITaxon:573824", "Human rhinovirus 1"))).
            addSampleItem(new Sample().id(2).
                addSpeciesItem(param("NCBITaxon", "NCBITaxon:9606", "Homo sapiens (Human)")).
                addSpeciesItem(param("NCBITaxon", "NCBITaxon:12130", "Human rhinovirus 2"))).
            addDatabaseItem(new Database().id(1).prefix("nr").version("2024-01").
                param(param("MS", "MS:1001084", "database nr"))));
        mzTab.addSmallMoleculeSummaryItem(new SmallMoleculeSummary().smlId(1).
            addDatabaseIdentifierItem("nr:1"));
    }

    @Test
    public void userParamsOnAMustRuleAreAWarning() {
        // #454 case 1, per sample (#455): a user parameter does not satisfy
        // the rule, but the specification allows one, so a warning
        for (Sample sample : mzTab.getMetadata().getSample()) {
            sample.getSpecies().forEach(p -> p.cvLabel("").cvAccession(""));
        }
        CvMappingRule rule = speciesRule("species_must", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.OR, true);
        List<ValidationMessage> ms = messages(rule);
        assertEquals(2, ms.size(), () -> ms.toString());
        assertCode("[Warn-3007]", ms.get(0));
        assertEquals("sample[1]", ms.get(0).getLocation().getMetadataKey());
        assertEquals("/metadata/sample[1]/@species", ms.get(0).getLocation().getElementPath());
        assertTrue(ms.get(0).getSuggestion().contains("sample[1]-species"), ms.get(0).getSuggestion());
        assertEquals("sample[2]", ms.get(1).getLocation().getMetadataKey());

        // a cv term on sample[1]: only sample[2] lacks one
        mzTab.getMetadata().getSample().get(0).getSpecies().get(0).
            cvLabel("NCBITaxon").cvAccession("NCBITaxon:9606");
        List<ValidationMessage> one = messages(rule);
        assertEquals(1, one.size(), () -> one.toString());
        assertCode("[Warn-3007]", one.get(0));
        assertEquals("sample[2]", one.get(0).getLocation().getMetadataKey());
    }

    @Test
    public void userParamsForADatabaseAreAccepted() {
        // the specification's examples: [,, "de novo", ] and [,, "no database", null ]
        mzTab.getMetadata().addDatabaseItem(new Database().id(2).prefix("dn").version("Unknown").
            param(new Parameter().name("de novo")));
        mzTab.getMetadata().addDatabaseItem(new Database().id(3).prefix(null).version("Unknown").
            param(new Parameter().name("no database").value(null)));
        CvMappingRule rule = rule("database_must", "/metadata/database/@param",
            "/metadata/database", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.XOR,
            term("MS", "MS:1001013", "database name", false, true, false));
        List<ValidationMessage> ms = messages(rule);
        assertTrue(ms.isEmpty(), () -> ms.toString());
    }

    @Test
    public void userParamsAsIdConfidenceMeasureAreAnError() {
        // mzTab-M 2.0: id_confidence_measure "MUST be reported as a CV parameter"
        mzTab.getMetadata().addIdConfidenceMeasureItem(new Parameter().name("my score"));
        CvMappingRule rule = rule("id_confidence_measure_must", "/metadata/@idConfidenceMeasure",
            "/metadata", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.OR,
            term("MS", "MS:1002888", "small molecule confidence measure", false, true, false));
        mzTab.addSmallMoleculeEvidenceItem(new SmallMoleculeEvidence().smeId(1));
        List<ValidationMessage> ms = messages(rule);
        assertEquals(1, ms.size(), () -> ms.toString());
        assertCode("[Error-3006]", ms.get(0));
    }

    @Test
    public void searchTypesAreAllowedAsIdentificationMethod() {
        // the 2.0 mapping names "search type" by MS:1001060; search type is
        // MS:1001080 (HUPO-PSI/mzTab-M#192, #224)
        CvMappingRule rule = rule("identification_method_must", "/smallMoleculeEvidence/@identificationMethod",
            "/smallMoleculeEvidence", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.XOR,
            term("MS", "MS:1001058", "quality estimation by manual validation", true, false, false),
            term("MS", "MS:1001060", "search type", false, true, false));
        mzTab.addSmallMoleculeEvidenceItem(new SmallMoleculeEvidence().smeId(1).
            identificationMethod(param("MS", "MS:1001081", "pmf search")));
        List<ValidationMessage> ms = messages(rule);
        assertTrue(ms.isEmpty(), () -> ms.toString());
    }

    @Test
    public void userParamsAreReportedAsAWarningUnderShouldAndNotUnderMay() {
        mzTab.getMetadata().getSample().get(1).getSpecies().
            forEach(p -> p.cvLabel("").cvAccession(""));
        List<ValidationMessage> should = messages(speciesRule("species_should",
            CvMappingRule.RequirementLevel.SHOULD, CvMappingRule.CvTermsCombinationLogic.OR, true));
        assertEquals(1, should.size(), () -> should.toString());
        assertCode("[Warn-3007]", should.get(0));
        List<ValidationMessage> may = messages(speciesRule("species_may",
            CvMappingRule.RequirementLevel.MAY, CvMappingRule.CvTermsCombinationLogic.OR, true));
        assertTrue(may.isEmpty(), () -> may.toString());
    }

    @Test
    public void aMissingSingleValuedPropertyIsReportedPerElement() {
        // #454 case 2: both instruments without source
        mzTab.getMetadata().getInstrument().forEach(i -> i.source(null));
        CvMappingRule rule = rule("instrument_source_should", "/metadata/instrument/@source",
            "/metadata/instrument", CvMappingRule.RequirementLevel.SHOULD,
            CvMappingRule.CvTermsCombinationLogic.AND, term("MS", "MS:1000458", "source", false, true, false));
        List<ValidationMessage> ms = messages(rule);
        assertEquals(2, ms.size(), () -> ms.toString());
        assertCode("[Warn-3010]", ms.get(0));
        assertEquals("instrument[1]", ms.get(0).getLocation().getMetadataKey());
        assertTrue(ms.get(0).getMessage().contains("/metadata/instrument[1]/@source"), ms.get(0).getMessage());
        assertTrue(ms.get(0).getSuggestion().contains("instrument[1]-source"), ms.get(0).getSuggestion());
        assertEquals("instrument[2]", ms.get(1).getLocation().getMetadataKey());

        // no instrument at all: one message for the rule, as before
        mzTab.getMetadata().getInstrument().clear();
        List<ValidationMessage> none = messages(rule);
        assertEquals(1, none.size(), () -> none.toString());
        assertCode("[Warn-3010]", none.get(0));
        assertEquals(null, none.get(0).getLocation().getMetadataKey());
    }

    @Test
    public void aMissingValueOfAnOptionalElementIsAnInfoUnderAMustRule() {
        // instrument[n]-source is optional in the specification: as for a MAY
        // rule, one Info for the file if no instrument has a source
        CvMappingRule rule = rule("instrument_source_must", "/metadata/instrument/@source",
            "/metadata/instrument", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.AND, term("MS", "MS:1000458", "source", false, true, false));
        mzTab.getMetadata().getInstrument().get(1).source(null);
        List<ValidationMessage> one = messages(rule);
        assertTrue(one.isEmpty(), () -> one.toString());
        mzTab.getMetadata().getInstrument().get(0).source(null);
        List<ValidationMessage> none = messages(rule);
        assertEquals(1, none.size(), () -> none.toString());
        assertCode("[Info-3010]", none.get(0));
        assertEquals(null, none.get(0).getLocation().getMetadataKey());
    }

    @Test
    public void aMissingValueOfAMandatoryElementIsAnErrorPerElement() {
        // software[n] is Mandatory True in the specification
        mzTab.getMetadata().addSoftwareItem(new Software().id(1).
            parameter(param("MS", "MS:1000532", "Xcalibur")));
        mzTab.getMetadata().addSoftwareItem(new Software().id(2));
        CvMappingRule rule = rule("software_must", "/metadata/software/@parameter",
            "/metadata/software", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.AND,
            term("MS", "MS:1000531", "software", false, true, false));
        List<ValidationMessage> ms = messages(rule).stream().
            filter(m -> m.getCode().contains("-3010]")).collect(Collectors.toList());
        assertEquals(1, ms.size(), () -> ms.toString());
        assertCode("[Error-3010]", ms.get(0));
        assertEquals("software[2]", ms.get(0).getLocation().getMetadataKey());
    }

    @Test
    public void absenceIsCheckedPerElement() {
        // #455 case 2: sample[2] without species
        mzTab.getMetadata().getSample().get(1).getSpecies().clear();
        List<ValidationMessage> ms = messages(speciesRule("species_should",
            CvMappingRule.RequirementLevel.SHOULD, CvMappingRule.CvTermsCombinationLogic.OR, true));
        assertEquals(1, ms.size(), () -> ms.toString());
        assertCode("[Warn-3010]", ms.get(0));
        assertEquals("sample[2]", ms.get(0).getLocation().getMetadataKey());
    }

    @Test
    public void xorIsEvaluatedPerElementAndCountsRuleTerms() {
        // #455 case 1: two databases named by two children of the same root
        mzTab.getMetadata().addDatabaseItem(new Database().id(2).prefix("ipi").version("3.87").
            param(param("MS", "MS:1001142", "database IPI_human")));
        CvMappingRule rule = rule("database_xor", "/metadata/database/@param",
            "/metadata/database", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.XOR,
            term("MS", "MS:1001013", "database name", false, true, false),
            term("MS", "MS:1001347", "database file formats", false, true, false));
        List<ValidationMessage> ms = messages(rule);
        assertTrue(ms.isEmpty(), () -> ms.toString());

        // a database of another rule term is no XOR violation either: one per element
        mzTab.getMetadata().getDatabase().get(1).param(param("MS", "MS:1001348", "FASTA format"));
        List<ValidationMessage> other = messages(rule);
        assertTrue(other.isEmpty(), () -> other.toString());

        // within one sample, terms of two rule terms are
        CvMappingRule species = rule("species_xor", "/metadata/sample/@species", "/metadata/sample",
            CvMappingRule.RequirementLevel.MUST, CvMappingRule.CvTermsCombinationLogic.XOR,
            term("NCBITaxon", "NCBITaxon:1", "root", false, true, true),
            term("PRIDE", "PRIDE:0000033", "NEWT", false, true, true));
        mzTab.getMetadata().getSample().get(1).getSpecies().get(1).
            cvLabel("PRIDE").cvAccession("PRIDE:0000035").name("some NEWT species");
        List<ValidationMessage> xor = messages(species);
        assertEquals(1, xor.size(), () -> xor.toString());
        assertCode("[Error-3011]", xor.get(0));
        assertEquals("sample[2]", xor.get(0).getLocation().getMetadataKey());
        assertTrue(xor.get(0).getMessage().contains("NCBITaxon:9606, PRIDE:0000035"), xor.get(0).getMessage());
    }

    @Test
    public void xorIsEvaluatedPerTableRow() {
        CvMappingRule rule = rule("identification_method_must", "/smallMoleculeEvidence/@identificationMethod",
            "/smallMoleculeEvidence", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.XOR,
            term("MS", "MS:1001058", "quality estimation by manual validation", true, false, false),
            term("MS", "MS:1001080", "search type", false, true, false));
        mzTab.addSmallMoleculeEvidenceItem(new SmallMoleculeEvidence().smeId(1).
            identificationMethod(param("MS", "MS:1001058", "quality estimation by manual validation")));
        mzTab.addSmallMoleculeEvidenceItem(new SmallMoleculeEvidence().smeId(2).
            identificationMethod(param("MS", "MS:1001081", "pmf search")));
        List<ValidationMessage> ms = messages(rule);
        assertTrue(ms.isEmpty(), () -> ms.toString());
    }

    @Test
    public void aTableRuleReportsAMissingValueOnlyIfNoRowHasOne() {
        CvMappingRule rule = rule("best_id_confidence_measure_must", "/smallMoleculeSummary/@bestIdConfidenceMeasure",
            "/smallMoleculeSummary", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.OR,
            term("MS", "MS:1001080", "search type", false, true, false));
        mzTab.getSmallMoleculeSummary().get(0).bestIdConfidenceMeasure(param("MS", "MS:1001081", "pmf search"));
        mzTab.addSmallMoleculeSummaryItem(new SmallMoleculeSummary().smlId(2));
        List<ValidationMessage> ms = messages(rule);
        assertTrue(ms.isEmpty(), () -> ms.toString());
        mzTab.getSmallMoleculeSummary().get(0).bestIdConfidenceMeasure(null);
        // nullable in the specification: an Info, as for a MAY rule
        List<ValidationMessage> none = messages(rule);
        assertEquals(1, none.size(), () -> none.toString());
        assertCode("[Info-3010]", none.get(0));
    }

    @Test
    public void theRootOfASingleRootRuleWithoutUseTermIsAWarning() {
        // #457 case 1: instrument[2]-name is MS:1000031 itself; found only by
        // the per-term check, so at most a warning
        CvMappingRule rule = rule("instrument_name_must", "/metadata/instrument/@name",
            "/metadata/instrument", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.AND,
            term("MS", "MS:1000031", "instrument model", false, true, false));
        List<ValidationMessage> ms = messages(rule);
        assertEquals(1, ms.size(), () -> ms.toString());
        assertCode("[Warn-3005]", ms.get(0));
        assertEquals("instrument[2]-name", ms.get(0).getLocation().getMetadataKey());

        // a term the rule's root does not cover is still an error, as before
        mzTab.getMetadata().getInstrument().get(1).name(param("MS", "MS:1000073", "ESI"));
        List<ValidationMessage> other = messages(rule);
        assertEquals(1, other.size(), () -> other.toString());
        assertCode("[Error-3005]", other.get(0));
    }

    @Test
    public void aRootWithoutDescendantsIsAllowedItself() {
        // ms level has no children: [MS, MS:1000511, ms level, 2] as in the
        // specification's example
        CvMappingRule rule = rule("ms_level_must", "/smallMoleculeEvidence/@msLevel",
            "/smallMoleculeEvidence", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.AND,
            term("MS", "MS:1000511", "ms level", false, true, false));
        mzTab.addSmallMoleculeEvidenceItem(new SmallMoleculeEvidence().smeId(1).
            msLevel(param("MS", "MS:1000511", "ms level").value("2")));
        List<ValidationMessage> ms = messages(rule);
        assertTrue(ms.isEmpty(), () -> ms.toString());
    }

    @Test
    public void aTermOutsideARuleWithOnlyExactTermsIsAWarning() {
        // #457 case 2: scan polarity
        mzTab.getMetadata().getMsRun().get(0).getScanPolarity().
            set(0, param("MS", "MS:1000128", "profile spectrum"));
        CvMappingRule rule = rule("polarity_must", "/metadata/msRun/@scanPolarity",
            "/metadata/msRun", CvMappingRule.RequirementLevel.MUST,
            CvMappingRule.CvTermsCombinationLogic.OR,
            term("MS", "MS:1000129", "negative scan", true, false, false),
            term("MS", "MS:1000130", "positive scan", true, false, false));
        List<ValidationMessage> ms = messages(rule);
        assertEquals(1, ms.size(), () -> ms.toString());
        assertCode("[Warn-3005]", ms.get(0));
        assertEquals("ms_run[1]-scan_polarity[1]", ms.get(0).getLocation().getMetadataKey());
    }

    @Test
    public void anAndRuleReportsTheTermsAnElementLacks() {
        CvMappingRule rule = rule("polarity_both", "/metadata/msRun/@scanPolarity",
            "/metadata/msRun", CvMappingRule.RequirementLevel.SHOULD,
            CvMappingRule.CvTermsCombinationLogic.AND,
            term("MS", "MS:1000129", "negative scan", true, false, false),
            term("MS", "MS:1000130", "positive scan", true, false, false));
        mzTab.getMetadata().getMsRun().get(1).addScanPolarityItem(param("MS", "MS:1000129", "negative scan"));
        List<ValidationMessage> ms = messages(rule);
        assertEquals(1, ms.size(), () -> ms.toString());
        assertCode("[Warn-3007]", ms.get(0));
        assertEquals("ms_run[1]", ms.get(0).getLocation().getMetadataKey());
        assertTrue(ms.get(0).getMessage().contains("MS:1000129"), ms.get(0).getMessage());
    }

    @Test
    public void aRepeatedTermInOneElementIsReported() {
        // #456: a rule scoped to the whole metadata section makes both
        // instruments' sources one element; ESI and ETD are both children of
        // the not repeatable "source", so it is repeated
        List<ValidationMessage> should = withCode(messages(sourceRule("source_should",
            "/metadata", CvMappingRule.RequirementLevel.SHOULD, false)), "3026");
        assertEquals(1, should.size(), () -> should.toString());
        assertCode("[Warn-3026]", should.get(0));
        assertTrue(should.get(0).getMessage().contains("MS:1000458"), should.get(0).getMessage());
        assertTrue(should.get(0).getMessage().contains("MS:1000073, MS:1000598"), should.get(0).getMessage());

        // the limit is only the mapping's: a warning under MUST, an info under MAY
        List<ValidationMessage> must = withCode(messages(sourceRule("source_must",
            "/metadata", CvMappingRule.RequirementLevel.MUST, false)), "3026");
        assertEquals(1, must.size(), () -> must.toString());
        assertCode("[Warn-3026]", must.get(0));
        List<ValidationMessage> may = withCode(messages(sourceRule("source_may",
            "/metadata", CvMappingRule.RequirementLevel.MAY, false)), "3026");
        assertEquals(1, may.size(), () -> may.toString());
        assertCode("[Info-3026]", may.get(0));

        // a repeatable term is not reported
        List<ValidationMessage> repeatable = withCode(messages(sourceRule("source_repeatable",
            "/metadata", CvMappingRule.RequirementLevel.SHOULD, true)), "3026");
        assertTrue(repeatable.isEmpty(), () -> repeatable.toString());
    }

    @Test
    public void theSameTermInTwoElementsIsNotReported() {
        // #456: both instruments have ESI as source, one each
        mzTab.getMetadata().getInstrument().get(1).source(param("MS", "MS:1000073", "ESI"));
        List<ValidationMessage> ms = withCode(messages(sourceRule("source_should",
            "/metadata/instrument", CvMappingRule.RequirementLevel.SHOULD, false)), "3026");
        assertTrue(ms.isEmpty(), () -> ms.toString());

        // scoped to the whole metadata section, the two instruments are one
        // element, and the two sources a repeat
        List<ValidationMessage> one = withCode(messages(sourceRule("source_should",
            "/metadata", CvMappingRule.RequirementLevel.SHOULD, false)), "3026");
        assertEquals(1, one.size(), () -> one.toString());
        assertTrue(one.get(0).getMessage().contains("MS:1000073, MS:1000073"), one.get(0).getMessage());
    }

    @Test
    public void aListFieldWithARepeatIsNotReported() {
        // #456: sample[1] has two species and two diseases, instrument[1] two
        // analyzers, the file two derivatization agents; the specification
        // defines these fields as lists, so a mapping that marks their terms
        // as not repeatable does not limit them
        mzTab.getMetadata().getSample().get(0).
            addDiseaseItem(param("DOID", "DOID:684", "hepatocellular carcinoma")).
            addDiseaseItem(param("DOID", "DOID:9452", "fatty liver disease"));
        mzTab.getMetadata().getInstrument().get(0).
            addAnalyzerItem(param("MS", "MS:1000291", "linear ion trap")).
            addAnalyzerItem(param("MS", "MS:1000484", "orbitrap"));
        mzTab.getMetadata().
            addDerivatizationAgentItem(param("CHEBI", "CHEBI:85154", "agent 1")).
            addDerivatizationAgentItem(param("CHEBI", "CHEBI:85155", "agent 2"));
        for (CvMappingRule rule : List.of(
            speciesRule("species_may", CvMappingRule.RequirementLevel.MAY,
                CvMappingRule.CvTermsCombinationLogic.OR, false),
            rule("disease_may", "/metadata/sample/@disease", "/metadata/sample",
                CvMappingRule.RequirementLevel.MAY, CvMappingRule.CvTermsCombinationLogic.OR,
                term("DOID", "DOID:4", "disease", false, true, false)),
            rule("analyzer_should", "/metadata/instrument/@analyzer", "/metadata/instrument",
                CvMappingRule.RequirementLevel.SHOULD, CvMappingRule.CvTermsCombinationLogic.AND,
                term("MS", "MS:1000451", "mass analyzer", false, true, false)),
            rule("analyzer_file", "/metadata/instrument/@analyzer", "/metadata",
                CvMappingRule.RequirementLevel.SHOULD, CvMappingRule.CvTermsCombinationLogic.AND,
                term("MS", "MS:1000451", "mass analyzer", false, true, false)),
            rule("derivatization_agent_may", "/metadata/@derivatizationAgent", "/metadata",
                CvMappingRule.RequirementLevel.MAY, CvMappingRule.CvTermsCombinationLogic.AND,
                term("CHEBI", "CHEBI:23367", "molecular entity", false, true, false)))) {
            List<ValidationMessage> ms = withCode(messages(rule), "3026");
            assertTrue(ms.isEmpty(), () -> rule.getId() + ": " + ms);
        }
        // a field that is not a list is checked, see aRepeatedTermInOneElementIsReported
        List<ValidationMessage> source = withCode(messages(sourceRule("source_should",
            "/metadata", CvMappingRule.RequirementLevel.SHOULD, false)), "3026");
        assertEquals(1, source.size(), () -> source.toString());
    }

    @Test
    public void theListFieldsOfTheBundledMappingAreNotLimited() throws Exception {
        // #456: the 2.0 mapping marks the terms of these list fields as not
        // repeatable, but the specification's examples repeat them: two
        // species and two diseases of sample[1] (l.761-762, l.806-807)
        mzTab.getMetadata().getSample().get(0).
            addDiseaseItem(param("DOID", "DOID:684", "hepatocellular carcinoma")).
            addDiseaseItem(param("DOID", "DOID:9452", "fatty liver disease"));
        mzTab.getMetadata().getInstrument().get(0).
            addAnalyzerItem(param("MS", "MS:1000291", "linear ion trap")).
            addAnalyzerItem(param("MS", "MS:1000484", "orbitrap"));
        mzTab.getMetadata().
            addDerivatizationAgentItem(param("CHEBI", "CHEBI:85154", "agent 1")).
            addDerivatizationAgentItem(param("CHEBI", "CHEBI:85155", "agent 2"));
        CvMapping bundled = bundledMapping();
        Set<String> ids = Set.of("sample_species_may", "sample_disease_may",
            "instrument_analyzer_may", "derivatization_agent_may");
        List<CvMappingRule> rules = bundled.getCvMappingRuleList().getCvMappingRule().stream().
            filter(r -> ids.contains(r.getId())).collect(Collectors.toList());
        assertEquals(ids.size(), rules.size(), () -> rules.toString());
        for (CvMappingRule rule : rules) {
            assertTrue(rule.getCvTerm().stream().noneMatch(CvTerm::isIsRepeatable), rule::getId);
            List<ValidationMessage> ms = withCode(messages(rule), "3026");
            assertTrue(ms.isEmpty(), () -> rule.getId() + ": " + ms);
        }
    }

    @Test
    public void theListFieldsOfTheBundledMappingAreTheModelsLists() throws Exception {
        // #456: a rule's field is exempt from isRepeatable="false" exactly
        // when it holds a list of parameters per element
        CvMapping bundled = bundledMapping();
        for (CvMappingRule rule : bundled.getCvMappingRuleList().getCvMappingRule()) {
            assertEquals(isListProperty(rule.getCvElementPath()), SpecRequirements.isListField(rule),
                () -> rule.getId() + " on " + rule.getCvElementPath());
        }
    }

    private static CvMapping bundledMapping() throws Exception {
        JAXBContext context = JAXBContext.newInstance(CvMapping.class);
        return (CvMapping) context.createUnmarshaller().unmarshal(
            CvMappingValidator.class.getResource("/mappings/mzTab-M-mapping.xml"));
    }

    /**
     * Whether the model property at the path, e.g. /metadata/sample/@species,
     * is a list, following the element type of the lists on the way.
     */
    private static boolean isListProperty(String path) throws NoSuchFieldException {
        Class<?> type = MzTab.class;
        boolean list = false;
        for (String step : path.substring(1).split("/")) {
            Field field = type.getDeclaredField(step.startsWith("@") ? step.substring(1) : step);
            list = List.class.isAssignableFrom(field.getType());
            type = list ? (Class<?>) ((ParameterizedType) field.getGenericType()).
                getActualTypeArguments()[0] : field.getType();
        }
        return list;
    }

    private List<ValidationMessage> messages(CvMappingRule rule) {
        CvMapping mapping = new CvMapping();
        mapping.setCvMappingRuleList(new CvMapping.CvMappingRuleList());
        mapping.getCvMappingRuleList().getCvMappingRule().add(rule);
        return CvMappingValidator.of(mapping, LOOKUP, true).
            validate(mzTab).stream().
            filter(m -> rule.getId().equals(m.getRuleId())).
            collect(Collectors.toList());
    }

    private static void assertCode(String code, ValidationMessage m) {
        assertTrue(m.getCode().startsWith(code), () -> code + " expected: " + m);
    }

    private static List<ValidationMessage> withCode(List<ValidationMessage> messages, String code) {
        return messages.stream().filter(m -> m.getCode().contains("-" + code + "]")).
            collect(Collectors.toList());
    }

    private static CvMappingRule sourceRule(String id, String scope,
        CvMappingRule.RequirementLevel level, boolean repeatable) {
        return rule(id, "/metadata/instrument/@source", scope, level,
            CvMappingRule.CvTermsCombinationLogic.OR,
            term("MS", "MS:1000458", "source", false, true, repeatable));
    }

    private static CvMappingRule speciesRule(String id, CvMappingRule.RequirementLevel level,
        CvMappingRule.CvTermsCombinationLogic logic, boolean repeatable) {
        return rule(id, "/metadata/sample/@species", "/metadata/sample", level, logic,
            term("NCBITaxon", "NCBITaxon:1", "root", false, true, repeatable));
    }

    private static CvMappingRule rule(String id, String path, String scope,
        CvMappingRule.RequirementLevel level, CvMappingRule.CvTermsCombinationLogic logic,
        CvTerm... terms) {
        CvMappingRule rule = new CvMappingRule();
        rule.setId(id);
        rule.setCvElementPath(path);
        rule.setScopePath(scope);
        rule.setRequirementLevel(level);
        rule.setCvTermsCombinationLogic(logic);
        rule.getCvTerm().addAll(List.of(terms));
        return rule;
    }

    private static CvTerm term(String cv, String accession, String name,
        boolean useTerm, boolean allowChildren, boolean repeatable) {
        CvReference ref = new CvReference();
        ref.setCvIdentifier(cv);
        ref.setCvName(cv);
        CvTerm term = new CvTerm();
        term.setCvIdentifierRef(ref);
        term.setTermAccession(accession);
        term.setTermName(name);
        term.setUseTerm(useTerm);
        term.setAllowChildren(allowChildren);
        term.setIsRepeatable(repeatable);
        return term;
    }

    private static Parameter param(String cvLabel, String accession, String name) {
        return new Parameter().cvLabel(cvLabel).cvAccession(accession).name(name);
    }
}
