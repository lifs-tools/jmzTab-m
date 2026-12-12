/*
 * Copyright 2019 LIFS Tools Consortium.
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

import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.StudyVariable;
import org.lifstools.mztab2.model.StudyVariableGroup;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 *
 * @author nilshoffmann
 */
public class StudyVariableGroupValidatorTest {

    private static final Parameter PATO_SEX = new Parameter().
        cvLabel("PATO").cvAccession("PATO:0000383").name("sex");
    private static final Parameter STATO_CATEGORICAL = new Parameter().
        cvLabel("STATO").cvAccession("STATO:0000252").name("categorical variable");

    private static StudyVariable studyVariable(int id) {
        return new StudyVariable().id(id).name("sv" + id).description("study variable " + id);
    }

    /** No groups declared → validator is a no-op, no errors expected. */
    @Test
    public void testEmptyGroupMapProducesNoErrors() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();
        StudyVariableGroupValidator instance = new StudyVariableGroupValidator();

        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertTrue(result.isEmpty());
    }

    /** Valid group with all mandatory fields referencing a defined study variable → no errors. */
    @Test
    public void testValidGroupReferencingStudyVariable() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();

        StudyVariable sv1 = studyVariable(1);
        parserContext.addStudyVariable(metadata, sv1);
        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(PATO_SEX).
            description("Sex of the individual").
            addStudyVariableRefsItem(sv1);
        parserContext.addStudyVariableGroup(metadata, group);

        StudyVariableGroupValidator instance = new StudyVariableGroupValidator();
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertTrue(result.isEmpty(), result.toString());
    }

    /** Valid group with all optional fields populated → no errors. */
    @Test
    public void testValidGroupWithAllFields() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();

        StudyVariable sv1 = studyVariable(1);
        parserContext.addStudyVariable(metadata, sv1);
        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(PATO_SEX).
            description("Sex of the individual").
            type(STATO_CATEGORICAL).
            datatype("xsd:string").
            unit(new Parameter().cvLabel("UO").cvAccession("UO:0000189").name("count unit")).
            addStudyVariableRefsItem(sv1);
        parserContext.addStudyVariableGroup(metadata, group);

        StudyVariableGroupValidator instance = new StudyVariableGroupValidator();
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertTrue(result.isEmpty(), result.toString());
    }

    /** Group with null parameter → error for missing mandatory field. */
    @Test
    public void testMissingParameterProducesError() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();

        StudyVariable sv1 = studyVariable(1);
        parserContext.addStudyVariable(metadata, sv1);
        StudyVariableGroup group = new StudyVariableGroup().id(1).
            description("Sex of the individual").
            addStudyVariableRefsItem(sv1);
        parserContext.addStudyVariableGroup(metadata, group);

        StudyVariableGroupValidator instance = new StudyVariableGroupValidator();
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(1, result.size(), result.toString());
        assertEquals(new MZTabError(LogicalErrorType.NotDefineInMetadata, -1,
            Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[1]"
            + "\t<" + StudyVariableGroup.JSON_PROPERTY_NAME + ">").toString(),
            result.get(0).toString());
    }

    /**
     * A group without description is valid: the description is optional in
     * mzTab-M 2.1 (#386). It was Error-2008 before.
     */
    @Test
    public void testMissingDescriptionIsValid() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();

        StudyVariable sv1 = studyVariable(1);
        parserContext.addStudyVariable(metadata, sv1);
        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(PATO_SEX).
            addStudyVariableRefsItem(sv1);
        parserContext.addStudyVariableGroup(metadata, group);

        StudyVariableGroupValidator instance = new StudyVariableGroupValidator();
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertTrue(result.isEmpty(), result.toString());
    }

    /**
     * A group type that is not a STATO term is Warn-2103 (#386): the type is
     * optional and the CV mapping rule is MAY. It was Error-2008 before.
     */
    @Test
    public void testTypeWithNonStatoCvLabelProducesWarning() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();

        StudyVariable sv1 = studyVariable(1);
        parserContext.addStudyVariable(metadata, sv1);
        Parameter invalidType = new Parameter().cvLabel("MS").
            cvAccession("MS:1000001").name("some ms term");
        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(PATO_SEX).
            description("Sex of the individual").
            type(invalidType).
            addStudyVariableRefsItem(sv1);
        parserContext.addStudyVariableGroup(metadata, group);

        StudyVariableGroupValidator instance = new StudyVariableGroupValidator();
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(1, result.size(), result.toString());
        MZTabError warning = result.get(0);
        assertEquals(LogicalErrorType.StudyVariableGroupTypeNotStato, warning.getType());
        assertEquals(2103, warning.getType().getCode());
        assertEquals(new MZTabError(LogicalErrorType.StudyVariableGroupTypeNotStato, -1,
            Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[1]-"
            + StudyVariableGroup.JSON_PROPERTY_TYPE,
            "[MS, MS:1000001, some ms term, ]").toString(),
            warning.toString());
    }

    /** A user parameter as group type is not a STATO term either (#386). */
    @Test
    public void testUserParameterTypeProducesWarning() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();

        StudyVariable sv1 = studyVariable(1);
        parserContext.addStudyVariable(metadata, sv1);
        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(PATO_SEX).
            type(new Parameter().name("categorical")).
            addStudyVariableRefsItem(sv1);
        parserContext.addStudyVariableGroup(metadata, group);

        List<MZTabError> result = new StudyVariableGroupValidator().
            validateRefine(metadata, parserContext);
        assertEquals(1, result.size(), result.toString());
        assertEquals(LogicalErrorType.StudyVariableGroupTypeNotStato, result.get(0).getType());
    }

    /** Group with an unsupported xsd datatype value → error. */
    @Test
    public void testInvalidDatatypeProducesError() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();

        StudyVariable sv1 = studyVariable(1);
        parserContext.addStudyVariable(metadata, sv1);
        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(PATO_SEX).
            description("Sex of the individual").
            datatype("xsd:unsupported").
            addStudyVariableRefsItem(sv1);
        parserContext.addStudyVariableGroup(metadata, group);

        StudyVariableGroupValidator instance = new StudyVariableGroupValidator();
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(1, result.size(), result.toString());
        // its own code since #250, the generic Error-2008 before
        assertEquals(new MZTabError(LogicalErrorType.StudyVariableGroupDatatype, -1,
            Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[1]-"
            + StudyVariableGroup.JSON_PROPERTY_DATATYPE, "xsd:unsupported",
            "xsd:string, xsd:integer, xsd:decimal, xsd:boolean, xsd:date, xsd:time, xsd:dateTime, xsd:anyURI, Parameter").toString(),
            result.get(0).toString());
    }

    /** Group without any study_variable_refs → error. */
    @Test
    public void testGroupWithoutStudyVariableRefsProducesError() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();

        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(PATO_SEX).
            description("Sex of the individual");
        parserContext.addStudyVariableGroup(metadata, group);

        StudyVariableGroupValidator instance = new StudyVariableGroupValidator();
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(1, result.size(), result.toString());
        assertEquals(new MZTabError(LogicalErrorType.NotDefineInMetadata, -1,
            Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[1]-"
            + StudyVariableGroup.JSON_PROPERTY_STUDY_VARIABLE_REFS).toString(),
            result.get(0).toString());
    }

    /** A study_variable_refs entry pointing to an undefined study variable → error. */
    @Test
    public void testUnknownStudyVariableRefProducesError() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();

        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(PATO_SEX).
            description("Sex of the individual").
            addStudyVariableRefsItem(new StudyVariable().id(99));
        parserContext.addStudyVariableGroup(metadata, group);

        StudyVariableGroupValidator instance = new StudyVariableGroupValidator();
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertTrue(result.stream().anyMatch(e -> e.getMessage().contains("study_variable[99]")),
            result.toString());
    }

    /** A study variable not referenced by any group → error once groups are defined. */
    @Test
    public void testUnreferencedStudyVariableProducesError() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();

        StudyVariable sv1 = studyVariable(1);
        StudyVariable sv2 = studyVariable(2);
        parserContext.addStudyVariable(metadata, sv1);
        parserContext.addStudyVariable(metadata, sv2);
        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(PATO_SEX).
            description("Sex of the individual").
            addStudyVariableRefsItem(sv1);
        parserContext.addStudyVariableGroup(metadata, group);

        StudyVariableGroupValidator instance = new StudyVariableGroupValidator();
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(1, result.size(), result.toString());
        assertEquals(LogicalErrorType.StudyVariableNotDefined, result.get(0).getType());
        assertTrue(result.get(0).getMessage().contains("study_variable[2]"), result.toString());
    }

    /** All valid xsd datatypes are accepted without error. */
    @Test
    public void testAllValidXsdDatatypesAreAccepted() {
        // each with a study variable name of the datatype (#250)
        String[][] validTypes = {
            {"xsd:string", "female"}, {"xsd:integer", "42"}, {"xsd:decimal", "4.2"},
            {"xsd:boolean", "true"}, {"xsd:date", "2025-03-14"}, {"xsd:time", "10:15:00"},
            {"xsd:dateTime", "2025-03-14T10:15:00"}, {"xsd:anyURI", "https://example.org/sv/1"}
        };
        for (String[] typeAndName : validTypes) {
            String datatype = typeAndName[0];
            Metadata metadata = new Metadata();
            MZTabParserContext parserContext = new MZTabParserContext();

            StudyVariable sv1 = studyVariable(1).name(typeAndName[1]);
            parserContext.addStudyVariable(metadata, sv1);
            StudyVariableGroup group = new StudyVariableGroup().id(1).
                parameter(PATO_SEX).
                description("Sex of the individual").
                datatype(datatype).
                addStudyVariableRefsItem(sv1);
            parserContext.addStudyVariableGroup(metadata, group);

            StudyVariableGroupValidator instance = new StudyVariableGroupValidator();
            List<MZTabError> result = instance.validateRefine(metadata, parserContext);
            assertTrue(result.isEmpty(), "Expected no errors for datatype: " + datatype + " " + result);
        }
    }

    /** The null marker is an unknown value of any datatype (#341). */
    @Test
    public void testNullMarkerIsAcceptedForEveryDatatype() {
        String[] datatypes = {"xsd:string", "xsd:integer", "xsd:decimal", "xsd:boolean",
            "xsd:date", "xsd:time", "xsd:dateTime", "xsd:anyURI", StudyVariableGroupValidator.PARAMETER_DATATYPE};
        for (String datatype : datatypes) {
            Metadata metadata = new Metadata();
            MZTabParserContext parserContext = new MZTabParserContext();

            StudyVariable known = studyVariable(1).name(
                StudyVariableGroupValidator.PARAMETER_DATATYPE.equals(datatype) ? "[NCBITaxon, NCBITaxon:9606, Homo sapiens, ]" : "53");
            StudyVariable unknown = studyVariable(2).name("null");
            parserContext.addStudyVariable(metadata, known);
            parserContext.addStudyVariable(metadata, unknown);
            StudyVariableGroup group = new StudyVariableGroup().id(1).
                parameter(PATO_SEX).
                description("Age of the individual").
                datatype(datatype).
                addStudyVariableRefsItem(known).
                addStudyVariableRefsItem(unknown);
            parserContext.addStudyVariableGroup(metadata, group);

            List<MZTabError> result = new StudyVariableGroupValidator().validateRefine(metadata, parserContext);
            List<MZTabError> aboutUnknown = result.stream().
                filter(e -> e.getMessage().contains("study_variable[2]")).toList();
            assertTrue(aboutUnknown.isEmpty(), "Expected no errors for null with datatype " + datatype + ": " + aboutUnknown);
        }
    }

    /** A value that is not of the datatype is still an error. */
    @Test
    public void testNonIntegerNameOfAnIntegerGroupIsAnError() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();
        StudyVariable sv1 = studyVariable(1).name("NA");
        parserContext.addStudyVariable(metadata, sv1);
        StudyVariableGroup group = new StudyVariableGroup().id(1).
            parameter(PATO_SEX).
            description("Age of the individual").
            datatype("xsd:integer").
            addStudyVariableRefsItem(sv1);
        parserContext.addStudyVariableGroup(metadata, group);

        List<MZTabError> result = new StudyVariableGroupValidator().validateRefine(metadata, parserContext);
        assertEquals(1, result.size(), result.toString());
        assertEquals(LogicalErrorType.StudyVariableValueDatatype.getCode(), result.get(0).getType().getCode());
    }
}
