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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.lifstools.mztab2.io.FixtureVariants.afterMtd;
import static org.lifstools.mztab2.io.FixtureVariants.firstRowCell;
import static org.lifstools.mztab2.io.FixtureVariants.mtdValue;
import static org.lifstools.mztab2.io.FixtureVariants.ofType;
import uk.ac.ebi.pride.jmztab2.utils.errors.CrossCheckErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The warnings of #250, round 2: values that are probably wrong, but that the
 * specification does not forbid outright.
 */
public class ValueWarningsTest {

    private static final String PUBLICATION = "pubmed:29039908|doi:10.1021/acs.analchem.7b03576";

    private static final String SPECTRA_REF = "ms_run[1]:controllerType=0 controllerNumber=1 scan=731";

    @TempDir
    Path tempDir;

    private FixtureVariants fixture;

    @BeforeEach
    void setUp() {
        // the fixture writes "pubmed:29039908 | doi:10.1021/...", whitespace
        // around "|" that mzTab-M 2.1 forbids (Warn-1041, #383)
        fixture = new FixtureVariants("/metabolomics/lipidomics-example.mzTab", tempDir,
            mtdValue("publication[1]", PUBLICATION));
    }

    private static void assertOne(MZTabErrorList errors, MZTabErrorType type) {
        List<MZTabError> found = ofType(errors, type);
        assertEquals(1, found.size(), errors.toString());
    }

    private static void assertNone(MZTabErrorList errors, MZTabErrorType type) {
        assertTrue(ofType(errors, type).isEmpty(), errors.toString());
    }

    @Test
    void theFixtureHasNoneOfTheNewWarnings() throws IOException {
        MZTabErrorList errors = fixture.parse();
        for (MZTabErrorType type : List.of(FormatErrorType.ParamCvLabelMismatch,
            FormatErrorType.ParamAccessionNotNamespaced, FormatErrorType.URINotAbsolute,
            FormatErrorType.ValueWhitespace, FormatErrorType.ChemicalStructureSyntax,
            FormatErrorType.DatabasePrefix, LogicalErrorType.DatabaseIdentifierPrefix,
            CrossCheckErrorType.Smiles)) {
            assertNone(errors, type);
        }
    }

    // 1039 ParamCvLabelMismatch

    @Test
    void anMtdParameterWhoseLabelIsNotItsAccessionsPrefix() throws IOException {
        assertOne(fixture.parse(mtdValue("quantification_method",
            "[UO, MS:1001838, SRM quantitation analysis, ]")), FormatErrorType.ParamCvLabelMismatch);
    }

    @Test
    void aDataParameterWhoseLabelIsNotItsAccessionsPrefix() throws IOException {
        assertOne(fixture.parse(firstRowCell("SEH", "SME", "ms_level",
            "[UO, MS:1000511, ms level, 1]")), FormatErrorType.ParamCvLabelMismatch);
    }

    @Test
    void aUserParameterHasNoLabelToCompare() throws IOException {
        assertNone(fixture.parse(mtdValue("quantification_method",
            "[, , my method, ]")), FormatErrorType.ParamCvLabelMismatch);
    }

    // 1035 ParamAccessionNotNamespaced, now also in the metadata

    @ParameterizedTest
    @ValueSource(strings = {"[MS, 1001838, SRM quantitation analysis, ]",
        "[MS, MS_1001838, SRM quantitation analysis, ]"})
    void anMtdParameterWithoutTheCvPrefix(String value) throws IOException {
        MZTabErrorList errors = fixture.parse(mtdValue("quantification_method", value));
        assertOne(errors, FormatErrorType.ParamAccessionNotNamespaced);
        assertNone(errors, FormatErrorType.ParamCvLabelMismatch);
    }

    // 1040 URINotAbsolute

    @Test
    void aRelativeMsRunLocation() throws IOException {
        assertOne(fixture.parse(mtdValue("ms_run[1]-location", "run1.mzML")),
            FormatErrorType.URINotAbsolute);
    }

    @Test
    void aRelativeCvUri() throws IOException {
        assertOne(fixture.parse(mtdValue("cv[1]-uri", "xxxx")), FormatErrorType.URINotAbsolute);
    }

    @Test
    void aRelativeDatabaseUri() throws IOException {
        assertOne(fixture.parse(mtdValue("database[2]-uri", "www.lipidmaps.org")),
            FormatErrorType.URINotAbsolute);
    }

    @Test
    void aRelativeExternalStudyUri() throws IOException {
        assertOne(fixture.parse(mtdValue("external_study_uri[1]", "prm.sky.zip")),
            FormatErrorType.URINotAbsolute);
    }

    @Test
    void aRelativeSmlUri() throws IOException {
        assertOne(fixture.parse(firstRowCell("SMH", "SML", "uri",
            "xxxx")), FormatErrorType.URINotAbsolute);
    }

    @Test
    void aRelativeSmeUri() throws IOException {
        assertOne(fixture.parse(firstRowCell("SEH", "SME", "uri",
            "LMSDRecord.php?LM_ID=LMSP02010012")), FormatErrorType.URINotAbsolute);
    }

    // 1041 ValueWhitespace

    @Test
    void whitespaceInsideAPublicationItem() throws IOException {
        MZTabErrorList errors = fixture.parse(mtdValue("publication[1]",
            "pubmed:29039908|doi: 10.1021/acs.analchem.7b03576"));
        assertOne(errors, FormatErrorType.ValueWhitespace);
        assertNone(errors, FormatErrorType.Publication);
    }

    @Test
    void whitespaceInsideASpectraRef() throws IOException {
        MZTabErrorList errors = fixture.parse(t -> t.replaceFirst(
            java.util.regex.Pattern.quote(SPECTRA_REF),
            "ms_run[1]: controllerType=0 controllerNumber=1 scan=731"));
        assertOne(errors, FormatErrorType.ValueWhitespace);
        assertNone(errors, LogicalErrorType.SpectraIdFormatNotValid);
    }

    @ParameterizedTest
    @ValueSource(strings = {"email\t jane@example.org", "email\tjane@example.org ",
        "orcid\t 0000-0002-1825-0097"})
    void whitespaceAroundAContactIdentifier(String keyAndValue) throws IOException {
        MZTabErrorList errors = fixture.parse(afterMtd("mzTab-ID",
            "MTD\tcontact[1]-name\tJane Doe\n"
            + "MTD\tcontact[1]-affiliation\tExample Institute\n"
            + "MTD\tcontact[1]-" + keyAndValue));
        assertOne(errors, FormatErrorType.ValueWhitespace);
        assertNone(errors, FormatErrorType.Email);
        assertNone(errors, FormatErrorType.Orcid);
    }

    @Test
    void spacesAroundTheBarOfAPublication() throws IOException {
        // "There MUST NOT be whitespace around the | and : separators"
        // (mzTab-M 2.1); jmzTab-m up to 2.0 accepted it silently (#383)
        MZTabErrorList errors = fixture.parse(mtdValue("publication[1]",
            "pubmed:29039908 | doi:10.1021/acs.analchem.7b03576"));
        assertOne(errors, FormatErrorType.ValueWhitespace);
        assertNone(errors, FormatErrorType.Publication);
    }

    // 1043 ChemicalStructureSyntax

    @ParameterizedTest
    @ValueSource(strings = {"not a formula!", "c42h83no3", "C42H83NO3+"})
    void aChemicalFormulaThatIsNotOne(String formula) throws IOException {
        assertOne(fixture.parse(firstRowCell("SMH", "SML", "chemical_formula", formula)),
            FormatErrorType.ChemicalStructureSyntax);
    }

    @ParameterizedTest
    @ValueSource(strings = {"C6H12O6", "C2H6O", "NaCl", "C16H29[2H]3O2", "[13C]6H12O6", "\"C6H12O6\"", "null"})
    void aChemicalFormulaIsValid(String formula) throws IOException {
        assertNone(fixture.parse(firstRowCell("SEH", "SME", "chemical_formula", formula)),
            FormatErrorType.ChemicalStructureSyntax);
    }

    @ParameterizedTest
    @ValueSource(strings = {"InChI=1S/CH4/h1H4", "\"InChI=1S/C2H6O/c1-2-3/h3H,2H2,1H3\""})
    void aStandardInchiIsValid(String inchi) throws IOException {
        // InChIs contain commas, so some writers quote them
        assertNone(fixture.parse(firstRowCell("SEH", "SME", "inchi", inchi)),
            FormatErrorType.ChemicalStructureSyntax);
    }

    @ParameterizedTest
    @ValueSource(strings = {"BQJCRHHNABKAKU-KBQPJGBKSA-N", "InChI=1/CH4/h1H4", "C42H83NO3"})
    void anInchiThatIsNotAStandardInchi(String inchi) throws IOException {
        assertOne(fixture.parse(firstRowCell("SEH", "SME", "inchi", inchi)),
            FormatErrorType.ChemicalStructureSyntax);
    }

    // 3002 Smiles

    @ParameterizedTest
    @ValueSource(strings = {"this is ( not smiles", "CC(=O", "C[C@@H(O)C", "CC)C("})
    void aSmilesThatIsNotWellFormed(String smiles) throws IOException {
        assertOne(fixture.parse(firstRowCell("SMH", "SML", "smiles", smiles)),
            CrossCheckErrorType.Smiles);
    }

    @ParameterizedTest
    @ValueSource(strings = {"C1=CC=CC=C1", "[Na+].[Cl-]", "OC[C@H]1OC(O)[C@H](O)[C@@H](O)[C@@H]1O",
        "C/C=C\\C", "c1ccccc1%10", "null"})
    void aSmilesIsValid(String smiles) throws IOException {
        assertNone(fixture.parse(firstRowCell("SEH", "SME", "smiles", smiles)),
            CrossCheckErrorType.Smiles);
    }

    // 1044 DatabasePrefix

    @ParameterizedTest
    @ValueSource(strings = {"LM:", "Lipid Maps"})
    void aDatabasePrefixWithAColonOrWhitespace(String prefix) throws IOException {
        assertOne(fixture.parse(mtdValue("database[2]-prefix", prefix)),
            FormatErrorType.DatabasePrefix);
    }

    // 2069 DatabaseIdentifierPrefix

    @Test
    void anSmeDatabaseIdentifierWithoutPrefix() throws IOException {
        MZTabErrorList errors = fixture.parse(firstRowCell("SEH", "SME",
            "database_identifier", "LMSP0501AB02"));
        assertOne(errors, LogicalErrorType.DatabaseIdentifierPrefix);
        String message = ofType(errors, LogicalErrorType.DatabaseIdentifierPrefix).get(0).getMessage();
        assertTrue(message.contains("PUBCHEM-CPD, LM, LCTR"), message);
    }

    @Test
    void anSmeDatabaseIdentifierWithAnUndeclaredPrefix() throws IOException {
        // an error in the SME section since #418 (Error-2099)
        MZTabErrorList errors = fixture.parse(firstRowCell("SEH", "SME",
            "database_identifier", "HMDB:HMDB0000123"));
        assertNone(errors, LogicalErrorType.DatabaseIdentifierPrefix);
        assertOne(errors, LogicalErrorType.UndeclaredDatabasePrefix);
        String message = ofType(errors, LogicalErrorType.UndeclaredDatabasePrefix).get(0).getMessage();
        assertTrue(message.contains("PUBCHEM-CPD, LM, LCTR"), message);
    }

    @Test
    void anSmlDatabaseIdentifierWithAnUndeclaredPrefix() throws IOException {
        assertOne(fixture.parse(firstRowCell("SMH", "SML", "database_identifier",
            "HMDB:HMDB0000123")), LogicalErrorType.DatabaseIdentifierPrefix);
    }

    @Test
    void anUndeclaredPrefixIsReportedOncePerColumn() throws IOException {
        // every SME row uses the prefix, which is a single problem of the
        // metadata; one message per row would fill the message limit
        MZTabErrorList errors = fixture.parse(t -> {
            String[] lines = t.split("\n", -1);
            int index = -1;
            int rows = 0;
            for (int i = 0; i < lines.length; i++) {
                String[] cells = lines[i].split("\t", -1);
                if (cells[0].equals("SEH")) {
                    index = List.of(cells).indexOf("database_identifier");
                } else if (cells[0].equals("SME")) {
                    cells[index] = "HMDB:HMDB000012" + rows++;
                    lines[i] = String.join("\t", cells);
                }
            }
            assertTrue(rows > 2, "rows: " + rows);
            return String.join("\n", lines);
        });
        // Error-2099 in the SME section since #418
        assertOne(errors, LogicalErrorType.UndeclaredDatabasePrefix);
    }

    @Test
    void namesWithColonsAreReportedOnceAsUnprefixed() throws IOException {
        // lipid names such as "TG 16:0_18:1" contain a colon, but the text
        // before it, with a space, is no prefix: all are one problem
        String[] names = {"TG 16:0_18:1_18:2", "TG 8:0_22:0_22:3", "PC 34:1", "TG-d5 16:0-17:1-16:0"};
        MZTabErrorList errors = fixture.parse(t -> {
            String[] lines = t.split("\n", -1);
            int index = -1;
            int rows = 0;
            for (int i = 0; i < lines.length; i++) {
                String[] cells = lines[i].split("\t", -1);
                if (cells[0].equals("SEH")) {
                    index = List.of(cells).indexOf("database_identifier");
                } else if (cells[0].equals("SME")) {
                    cells[index] = names[rows++ % names.length];
                    lines[i] = String.join("\t", cells);
                }
            }
            assertTrue(rows > 2, "rows: " + rows);
            return String.join("\n", lines);
        });
        assertOne(errors, LogicalErrorType.DatabaseIdentifierPrefix);
    }

    @Test
    void aNameWithAColonIsFineWithANoDatabaseEntry() throws IOException {
        MZTabErrorList errors = fixture.parse(t -> afterMtd("database[3]-uri",
            "MTD\tdatabase[4]\t[, , no database, null ]\n"
            + "MTD\tdatabase[4]-prefix\tnull\n"
            + "MTD\tdatabase[4]-version\tUnknown\n"
            + "MTD\tdatabase[4]-uri\tnull").
            andThen(firstRowCell("SEH", "SME", "database_identifier", "TG 16:0_18:1_18:2")).
            apply(t));
        assertNone(errors, LogicalErrorType.DatabaseIdentifierPrefix);
    }

    @Test
    void anUnprefixedIdentifierIsFineWithANoDatabaseEntry() throws IOException {
        MZTabErrorList errors = fixture.parse(t -> afterMtd("database[3]-uri",
            "MTD\tdatabase[4]\t[, , no database, null ]\n"
            + "MTD\tdatabase[4]-prefix\tnull\n"
            + "MTD\tdatabase[4]-version\tUnknown\n"
            + "MTD\tdatabase[4]-uri\tnull").
            andThen(firstRowCell("SEH", "SME", "database_identifier", "LMSP0501AB02")).
            apply(t));
        assertNone(errors, LogicalErrorType.DatabaseIdentifierPrefix);
    }
}
