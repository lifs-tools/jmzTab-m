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
package org.lifstools.mztab2.io;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.lifstools.mztab2.io.FixtureVariants.mtdValue;
import static org.lifstools.mztab2.io.FixtureVariants.ofType;
import static org.lifstools.mztab2.io.FixtureVariants.withoutMtd;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;

/**
 * The mzTab-M 2.1 rules of #250, round 3, on master only.
 */
public class MzTab21RulesTest {

    @TempDir
    Path tempDir;

    private FixtureVariants svgFixture() {
        return new FixtureVariants("/metabolomics/example_study_variable_group.mztab", tempDir);
    }

    private FixtureVariants lipidomics() {
        return new FixtureVariants("/metabolomics/lipidomics-example.mzTab", tempDir);
    }

    // 1042 MZTabVersionUnsupported

    @ParameterizedTest
    @ValueSource(strings = {"2.2.0-M", "2.9.9-M"})
    void aNewerVersionIsValidatedWithAWarning(String version) throws IOException {
        MZTabErrorList errors = svgFixture().parse(mtdValue("mzTab-version", version));
        List<MZTabError> unsupported = ofType(errors, FormatErrorType.MZTabVersionUnsupported);
        assertEquals(1, unsupported.size(), errors.toString());
        assertTrue(unsupported.get(0).getMessage().contains(version), unsupported.get(0).getMessage());
        assertTrue(ofType(errors, LogicalErrorType.MzTabVersionMismatch).isEmpty(), errors.toString());
    }

    @Test
    void a21VersionIsSupported() throws IOException {
        MZTabErrorList errors = svgFixture().parse();
        assertTrue(ofType(errors, FormatErrorType.MZTabVersionUnsupported).isEmpty(), errors.toString());
        errors = svgFixture().parse(mtdValue("mzTab-version", "2.1.1-M"));
        assertTrue(ofType(errors, FormatErrorType.MZTabVersionUnsupported).isEmpty(), errors.toString());
    }

    // case-sensitive metadata labels

    @ParameterizedTest
    @ValueSource(strings = {"MTD\tmzTab-ID\t", "MTD\tdescription\t", "MTD\tms_run[1]-location\t"})
    void aLabelWithOtherCaseIsNotDefined(String linePrefix) throws IOException {
        String[] parts = linePrefix.split("\t");
        String label = parts[1];
        String changed = label.equals(label.toUpperCase()) ? label.toLowerCase() : label.toUpperCase();
        MZTabErrorList errors = lipidomics().parse(t -> t.replaceFirst(
            "(?m)^MTD\t" + java.util.regex.Pattern.quote(label) + "\t",
            java.util.regex.Matcher.quoteReplacement("MTD\t" + changed + "\t")));
        List<MZTabError> notDefined = ofType(errors, FormatErrorType.MTDDefineLabel);
        assertEquals(1, notDefined.size(), errors.toString());
        assertTrue(notDefined.get(0).getMessage().contains(changed), notDefined.get(0).getMessage());
    }

    @Test
    void theFileIsStillReadAfterALabelWithOtherCase() throws IOException {
        // the value is read, so that the rest of the file is validated as well
        MZTabErrorList errors = lipidomics().parse(t -> t.replaceFirst(
            "(?m)^MTD\tmzTab-ID\t", "MTD\tmzTab-id\t"));
        assertEquals(1, ofType(errors, FormatErrorType.MTDDefineLabel).size(), errors.toString());
        assertTrue(ofType(errors, LogicalErrorType.NotDefineInMetadata).isEmpty(), errors.toString());
        assertTrue(ofType(errors, LogicalErrorType.MzTabVersionMismatch).size() == 1, errors.toString());
    }

    @Test
    void theFixturesLabelsAreAccepted() throws IOException {
        MZTabErrorList errors = lipidomics().parse();
        assertTrue(ofType(errors, FormatErrorType.MTDDefineLabel).isEmpty(), errors.toString());
    }

    // a missing assay name

    @Test
    void aMissingAssayNameIsAnError() throws IOException {
        MZTabErrorList errors = svgFixture().parse(withoutMtd("assay[2]"));
        // reported as a missing name, not as an undefined assay (#336)
        List<MZTabError> missing = ofType(errors, LogicalErrorType.AssayNameMissing).stream().
            filter(e -> e.getMessage().contains("assay[2]")).
            collect(Collectors.toList());
        assertEquals(1, missing.size(), errors.toString());
        assertTrue(ofType(errors, LogicalErrorType.NotDefineInMetadata).stream().
            noneMatch(e -> e.getMessage().contains("assay[2]")), errors.toString());
    }

    // 2070 StudyVariableValueDatatype

    @ParameterizedTest
    @ValueSource(strings = {"one", "1.5", "1 day"})
    void aStudyVariableNameThatIsNotAnInteger(String name) throws IOException {
        MZTabErrorList errors = svgFixture().parse(mtdValue("study_variable[4]", name));
        List<MZTabError> mismatches = ofType(errors, LogicalErrorType.StudyVariableValueDatatype);
        assertEquals(1, mismatches.size(), errors.toString());
        assertTrue(mismatches.get(0).getMessage().contains("study_variable_group[2]"),
            mismatches.get(0).getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"xsd:decimal\t1.5", "xsd:boolean\ttrue", "xsd:date\t2025-03-14",
        "xsd:dateTime\t2025-03-14T10:15:00Z", "xsd:time\t10:15:00", "xsd:anyURI\thttps://example.org/a",
        "xsd:string\tanything at all"})
    void aStudyVariableNameOfItsGroupsDatatype(String datatypeAndName) throws IOException {
        String[] parts = datatypeAndName.split("\t");
        MZTabErrorList errors = svgFixture().parse(mtdValue("study_variable_group[2]-datatype", parts[0]).
            andThen(mtdValue("study_variable[3]", parts[1]))::apply);
        assertTrue(mismatchesOf(errors, "study_variable[3]").isEmpty(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"xsd:date\t14.03.2025", "xsd:date\t2025-02-30", "xsd:boolean\tyes",
        "xsd:time\t25:00:00", "xsd:decimal\t1,5"})
    void aStudyVariableNameNotOfItsGroupsDatatype(String datatypeAndName) throws IOException {
        String[] parts = datatypeAndName.split("\t");
        MZTabErrorList errors = svgFixture().parse(mtdValue("study_variable_group[2]-datatype", parts[0]).
            andThen(mtdValue("study_variable[3]", parts[1]))::apply);
        assertEquals(1, mismatchesOf(errors, "study_variable[3]").size(), errors.toString());
    }

    /** The other study variables of the group keep their names, 1 and 2. */
    private static List<MZTabError> mismatchesOf(MZTabErrorList errors, String studyVariable) {
        return ofType(errors, LogicalErrorType.StudyVariableValueDatatype).stream().
            filter(e -> e.getMessage().contains("\"" + studyVariable + "\"")).
            collect(Collectors.toList());
    }

    // 2071 StudyVariableGroupDatatype

    @Test
    void anUnknownDatatype() throws IOException {
        MZTabErrorList errors = svgFixture().parse(mtdValue("study_variable_group[2]-datatype", "xsd:int"));
        assertEquals(1, ofType(errors, LogicalErrorType.StudyVariableGroupDatatype).size(), errors.toString());
        assertTrue(ofType(errors, LogicalErrorType.NotDefineInMetadata).stream().
            noneMatch(e -> e.getMessage().contains("datatype")), errors.toString());
        assertTrue(ofType(errors, LogicalErrorType.StudyVariableValueDatatype).isEmpty(), errors.toString());
    }
}
