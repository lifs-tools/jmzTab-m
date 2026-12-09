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
import java.util.function.UnaryOperator;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.lifstools.mztab2.io.FixtureVariants.mtdValue;
import static org.lifstools.mztab2.io.FixtureVariants.ofType;
import static org.lifstools.mztab2.io.FixtureVariants.withoutMtd;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * mzTab-M 2.1, "First metadata line" (HUPO-PSI/mzTab-M#190, checklist
 * G-FILE-10): only comment and empty lines may come before the mzTab-version
 * line (#327).
 */
public class VersionLineFirstTest {

    /** Line of mzTab-version in the fixture, after its 10 comment lines and an empty line. */
    private static final int VERSION_LINE = 12;

    @TempDir
    Path tempDir;

    private FixtureVariants svgFixture() {
        return new FixtureVariants("/metabolomics/example_study_variable_group.mztab", tempDir);
    }

    /** Moves the mzTab-version line below the metadata line after it. */
    private static UnaryOperator<String> versionBelowNextMtd() {
        return t -> t.replaceFirst("(?m)^(MTD\tmzTab-version\t[^\n]*\n)(MTD\t[^\n]*\n)", "$2$1");
    }

    private static UnaryOperator<String> then(UnaryOperator<String> first, UnaryOperator<String> second) {
        return t -> second.apply(first.apply(t));
    }

    /**
     * A valid SEH line with the mandatory columns only, taken from
     * all-features-2.1.mztab. Unlike SMH and SFH, whose header checks need
     * their quantification_unit from the metadata and so stop the parser at a
     * header line above all metadata, it needs no metadata.
     */
    private static final String SEH_LINE = String.join("\t", "SEH", "SME_ID",
        "evidence_input_id", "database_identifier", "chemical_formula", "smiles",
        "inchi", "chemical_name", "uri", "derivatized_form", "adduct_ion",
        "exp_mass_to_charge", "charge", "theoretical_mass_to_charge",
        "spectra_ref", "identification_method", "ms_level", "rank");

    private static List<MZTabError> notFirst(MZTabErrorList errors) {
        return ofType(errors, LogicalErrorType.MzTabVersionNotFirst);
    }

    @Test
    void theVersionAsSecondMetadataLineIsAnError() throws IOException {
        MZTabErrorList errors = svgFixture().parse(versionBelowNextMtd());
        List<MZTabError> notFirst = notFirst(errors);
        assertEquals(1, notFirst.size(), errors.toString());
        MZTabError error = notFirst.get(0);
        assertEquals(2087, error.getType().getCode());
        assertEquals(MZTabErrorType.Level.Error, error.getType().getLevel());
        assertEquals(VERSION_LINE + 1, error.getLineNumber(), errors.toString());
        assertEquals("mzTab-version", error.getLocation().getMetadataKey());
        assertTrue(error.getMessage().contains("first metadata line"), error.getMessage());
        assertTrue(error.getType().getCause().contains("First metadata line")
            && error.getType().getCause().contains("G-FILE-10"), error.getType().getCause());
        assertTrue(error.getType().getFix().contains("--upgrade"), error.getType().getFix());
    }

    @Test
    void aTableLineBeforeTheVersionIsAnError() throws IOException {
        // a valid header line, so that its check passes and the parser
        // reaches the version line
        MZTabErrorList errors = svgFixture().parse(t -> t.replaceFirst(
            "(?m)^(MTD\tmzTab-version\t)", SEH_LINE + "\n$1"));
        List<MZTabError> notFirst = notFirst(errors);
        assertEquals(1, notFirst.size(), errors.toString());
        assertEquals(VERSION_LINE + 1, notFirst.get(0).getLineNumber(), errors.toString());
        // the line order is still reported, and ends the validation
        assertEquals(1, ofType(errors, LogicalErrorType.LineOrder).size(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.1.0-M", "2.1.1-M"})
    void every21VersionIsChecked(String version) throws IOException {
        MZTabErrorList errors = svgFixture().parse(
            then(mtdValue("mzTab-version", version), versionBelowNextMtd()));
        assertEquals(1, notFirst(errors).size(), errors.toString());
    }

    @Test
    void commentAndEmptyLinesAndAByteOrderMarkMayPrecedeTheVersion() throws IOException {
        MZTabErrorList errors = svgFixture().parse(t -> "\uFEFF\nCOM\tleading comment\n\n   \n" + t);
        assertTrue(notFirst(errors).isEmpty(), errors.toString());
    }

    @Test
    void aByteOrderMarkDirectlyBeforeTheVersionLineIsSkipped() throws IOException {
        MZTabErrorList errors = svgFixture().parse(t -> "\uFEFF" + t.replaceFirst("^(COM[^\n]*\n|\n)+", ""));
        assertTrue(notFirst(errors).isEmpty(), errors.toString());
    }

    @Test
    void theVersionFirstIsFine() throws IOException {
        MZTabErrorList errors = svgFixture().parse();
        assertTrue(notFirst(errors).isEmpty(), errors.toString());
    }

    @Test
    void aMissingVersionLineGetsNoNewMessage() throws IOException {
        MZTabErrorList errors = svgFixture().parse(withoutMtd("mzTab-version"));
        assertTrue(notFirst(errors).isEmpty(), errors.toString());
    }

    @Test
    void a20FileKeepsOnlyItsVersionWarning() throws IOException {
        MZTabErrorList errors = svgFixture().parse(
            then(mtdValue("mzTab-version", "2.0.0-M"), versionBelowNextMtd()));
        assertTrue(notFirst(errors).isEmpty(), errors.toString());
        assertEquals(1, ofType(errors, LogicalErrorType.MzTabVersionMismatch).size(), errors.toString());
    }

    @Test
    void aNewerVersionIsNotChecked() throws IOException {
        // validated by the 2.1 rules with Warn-1042; the rule is reported for 2.1 only
        MZTabErrorList errors = svgFixture().parse(
            then(mtdValue("mzTab-version", "2.2.0-M"), versionBelowNextMtd()));
        assertTrue(notFirst(errors).isEmpty(), errors.toString());
    }

    @Test
    void onlyTheFirstVersionLineIsChecked() throws IOException {
        // a second version line is DuplicationDefine, not also a misplaced version
        MZTabErrorList errors = svgFixture().parse(t -> t.replaceFirst(
            "(?m)^(MTD\tmzTab-ID\t[^\n]*\n)", "$1MTD\tmzTab-version\t2.1.0-M\n"));
        assertTrue(notFirst(errors).isEmpty(), errors.toString());
        assertEquals(1, ofType(errors, LogicalErrorType.DuplicationDefine).size(), errors.toString());
    }
}
