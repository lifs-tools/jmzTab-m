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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.removeLine;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import org.lifstools.mztab2.model.OptColumnMapping;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import org.lifstools.mztab2.model.SmallMoleculeFeature;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * Malformed or incomplete input is reported as such, and the validator does
 * not fail with Error-2089 afterwards (#388, #407, #408, #409).
 */
public class ValidatorCrashTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";
    private static final String DECOY = "opt_global_cv_MS:1002217_decoy_peptide";
    private static final String EMPAI = "opt_global_cv_MS:1001905_emPAI_value";

    @TempDir
    Path tempDir;

    @Test
    void nullInOptColumnsIsStoredAsNull() throws IOException {
        String file = resource(GCXGC);
        for (String[] section : new String[][]{{"SMH", "SML"}, {"SFH", "SMF"}, {"SEH", "SME"}}) {
            file = appendCell(file, section[0] + "\t", DECOY + "\t" + EMPAI);
            file = appendCell(file, section[1] + "\t", "null\tnull");
        }

        MzTabFileParser parser = parse(tempDir, file);

        assertNoParserFailure(parser);
        SmallMoleculeSummary sml = parser.getMZTabFile().getSmallMoleculeSummary().get(0);
        SmallMoleculeFeature smf = parser.getMZTabFile().getSmallMoleculeFeature().get(0);
        SmallMoleculeEvidence sme = parser.getMZTabFile().getSmallMoleculeEvidence().get(0);
        for (List<OptColumnMapping> opt : List.of(sml.getOpt(), smf.getOpt(), sme.getOpt())) {
            assertNull(added(opt, DECOY).getValue(), opt.toString());
            assertNull(added(opt, EMPAI).getValue(), opt.toString());
        }
    }

    @Test
    void optColumnValuesAreStoredVerbatim() throws IOException {
        String file = resource(GCXGC);
        file = appendCell(file, "SFH\t", DECOY + "\t" + EMPAI);
        file = appendCell(file, "SMF\t", "1\t2.5");

        MzTabFileParser parser = parse(tempDir, file);

        assertNoParserFailure(parser);
        List<OptColumnMapping> opt = parser.getMZTabFile().getSmallMoleculeFeature().get(0).getOpt();
        // #508: opt_ values are untyped text - "1" is no longer converted
        // to "true" by the removed mzTab 1.0 Boolean typing
        assertEquals("1", added(opt, DECOY).getValue());
        assertEquals("2.5", added(opt, EMPAI).getValue());
    }

    @Test
    void freeTextInOptColumnsIsAccepted() throws IOException {
        String file = resource(GCXGC);
        file = appendCell(file, "SFH\t", DECOY + "\t" + EMPAI);
        file = appendCell(file, "SMF\t", "n.a.\t1,5");

        MzTabFileParser parser = parse(tempDir, file);

        assertNoParserFailure(parser);
        // #508: free text the format allows is no longer rejected as
        // Error-1025/Error-1019 on opt_ columns (decimal comma included)
        assertTrue(errorsOf(parser, FormatErrorType.MZBoolean).isEmpty(), messages(parser));
        assertTrue(errorsOf(parser, FormatErrorType.Double).isEmpty(), messages(parser));
        List<OptColumnMapping> opt = parser.getMZTabFile().getSmallMoleculeFeature().get(0).getOpt();
        assertEquals("n.a.", added(opt, DECOY).getValue());
        assertEquals("1,5", added(opt, EMPAI).getValue());
    }

    @Test
    void optColumnValuesSurviveRoundTrip() throws IOException {
        String file = resource(GCXGC);
        file = appendCell(file, "SFH\t", EMPAI + "\t" + DECOY);
        file = appendCell(file, "SMF\t", "INF\t1");

        MzTabFileParser parser = parse(tempDir, file);
        assertNoParserFailure(parser);

        // #508/#505: values are stored verbatim, so writing and re-parsing
        // preserves them - previously the INF of the emPAI column became
        // "Infinity" and was re-rejected with Error-1019, the 1 of the decoy
        // column became "true" with Error-1025
        Path written = tempDir.resolve("roundtrip.mztab");
        new MzTabNonValidatingWriter().write(written, parser.getMZTabFile());
        MzTabFileParser second = parse(tempDir, Files.readString(written));

        assertNoParserFailure(second);
        assertTrue(errorsOf(second, FormatErrorType.Double).isEmpty(), messages(second));
        assertTrue(errorsOf(second, FormatErrorType.MZBoolean).isEmpty(), messages(second));
        List<OptColumnMapping> opt = second.getMZTabFile().getSmallMoleculeFeature().get(0).getOpt();
        assertEquals("INF", added(opt, EMPAI).getValue());
        assertEquals("1", added(opt, DECOY).getValue());
    }

    @Test
    void colunitWithoutEqualsIsOnlyReportedOnce() throws IOException {
        String file = insertAfter(resource(GCXGC), "MTD\tdatabase[2]-version",
            "MTD\tcolunit-small_molecule\ttheoretical_neutral_mass [UO, UO:0000221, dalton, ]");

        MzTabFileParser parser = parse(tempDir, file);

        assertNoParserFailure(parser);
        single(parser, FormatErrorType.InvalidColunitFormat);
    }

    @Test
    void colunitParameterValueMayContainEquals() throws IOException {
        String file = insertAfter(resource(GCXGC), "MTD\tdatabase[2]-version",
            "MTD\tcolunit-small_molecule\ttheoretical_neutral_mass=[UO, UO:0000221, dalton, a=b]");

        MzTabFileParser parser = parse(tempDir, file);

        assertNoParserFailure(parser);
        assertTrue(errorsOf(parser, FormatErrorType.InvalidColunitFormat).isEmpty(), messages(parser));
        assertEquals("a=b", parser.getMZTabFile().getMetadata().getColunitSmallMolecule()
            .get(0).getParam().getValue());
    }

    @Test
    void mzTab10ColunitLabelsAreReportedAsUndefined() throws IOException {
        // #509: the mzTab 1.0 colunit-protein/-peptide/-psm labels are not
        // part of mzTab-M and are reported as MTDDefineLabel like any other
        // unknown metadata label
        String file = resource(GCXGC);
        for (String label : List.of("colunit-protein", "colunit-peptide", "colunit-psm")) {
            file = insertAfter(file, "MTD\tdatabase[2]-version",
                "MTD\t" + label + "\tretention_time=[UO,UO:0000031, minute,]");
        }

        MzTabFileParser parser = parse(tempDir, file);

        assertNoParserFailure(parser);
        List<MZTabError> errors = errorsOf(parser, FormatErrorType.MTDDefineLabel);
        assertEquals(3, errors.size(), messages(parser));
        for (String label : List.of("colunit-protein", "colunit-peptide", "colunit-psm")) {
            assertTrue(errors.stream().anyMatch(e -> e.getMessage().contains("\"" + label + "\"")),
                label + " in " + messages(parser));
        }
    }

    @Test
    void mzTabMColunitLabelsAreAccepted() throws IOException {
        // #509: the three mzTab-M colunit-small_molecule* labels remain valid
        String file = resource(GCXGC);
        file = insertAfter(file, "MTD\tdatabase[2]-version",
            "MTD\tcolunit-small_molecule\ttheoretical_neutral_mass=[UO, UO:0000221, dalton, ]");
        file = insertAfter(file, "MTD\tdatabase[2]-version",
            "MTD\tcolunit-small_molecule_feature\texp_mass_to_charge=[MS, MS:1000040, m/z, ]");
        file = insertAfter(file, "MTD\tdatabase[2]-version",
            "MTD\tcolunit-small_molecule_evidence\texp_mass_to_charge=[MS, MS:1000040, m/z, ]");

        MzTabFileParser parser = parse(tempDir, file);

        assertNoParserFailure(parser);
        assertTrue(errorsOf(parser, FormatErrorType.MTDDefineLabel).isEmpty(), messages(parser));
        assertTrue(errorsOf(parser, FormatErrorType.ColUnit).isEmpty(), messages(parser));
        assertTrue(errorsOf(parser, FormatErrorType.InvalidColunitFormat).isEmpty(), messages(parser));
        assertEquals(1, parser.getMZTabFile().getMetadata().getColunitSmallMolecule().size());
        assertEquals(1, parser.getMZTabFile().getMetadata().getColunitSmallMoleculeFeature().size());
        assertEquals(1, parser.getMZTabFile().getMetadata().getColunitSmallMoleculeEvidence().size());
    }

    @Test
    void missingDatabaseLineIsReported() throws IOException {
        String file = removeLine(resource(GCXGC), "MTD\tdatabase[1]\t");

        MzTabFileParser parser = parse(tempDir, file);

        assertNoParserFailure(parser);
        MZTabError error = single(parser, LogicalErrorType.NotDefineInMetadata);
        assertTrue(error.getMessage().contains("\"database[1]\""), error.toString());
    }

    @Test
    void malformedDatabaseParameterIsOnlyReportedWhereItIsRead() throws IOException {
        String file = resource(GCXGC).replace(
            "MTD\tdatabase[1]\t[, ,Golm Metabolite Database, ]",
            "MTD\tdatabase[1]\t[,, Pub,chem, ]");

        MzTabFileParser parser = parse(tempDir, file);

        assertNoParserFailure(parser);
        single(parser, FormatErrorType.Param);
        assertTrue(errorsOf(parser, LogicalErrorType.NotDefineInMetadata).isEmpty(), messages(parser));
    }

    private static void assertNoParserFailure(MzTabFileParser parser) {
        assertTrue(errorsOf(parser, LogicalErrorType.ParserFailure).isEmpty(), messages(parser));
    }

    private static String messages(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream()
            .map(MZTabError::toString).collect(Collectors.joining("\n"));
    }

    /** The mapping of the added opt_ column. */
    private static OptColumnMapping added(List<OptColumnMapping> opt, String column) {
        String identifier = column.substring("opt_".length());
        return opt.stream().filter(o -> identifier.equals(o.getIdentifier()))
            .findFirst().orElseThrow(() -> new AssertionError(column + " in " + opt));
    }

    /** Appends the cells to every line that starts with the prefix. */
    private static String appendCell(String file, String prefix, String cells) {
        return file.lines().map(l -> l.startsWith(prefix) ? l + "\t" + cells : l)
            .collect(Collectors.joining("\n", "", "\n"));
    }
}
