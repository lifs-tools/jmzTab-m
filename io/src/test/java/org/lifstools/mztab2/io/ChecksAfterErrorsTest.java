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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.removeLine;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.setCell;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The references between the tables and the profile are checked on the rows
 * that were read, also when the file has other errors; a value that could not
 * be read is not checked, so that an error causes no follow-up messages
 * (#420).
 */
public class ChecksAfterErrorsTest {

    private static final String BASE = "/metabolomics/gcxgc-ms-example.mztab";
    private static final String SML_ROW = "SML\t1\t";
    private static final String SMF_ROW = "SMF\t1\t";
    private static final String SME_ROW = "SME\t1\t";

    @TempDir
    Path tempDir;

    /** A cell error in an SML row, unrelated to the references. */
    private static String withUnrelatedError() throws IOException {
        return setCell(resource(BASE), SML_ROW, "theoretical_neutral_mass", "heavy");
    }

    private static List<MZTabError> errors(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream()
            .filter(e -> e.getType().getLevel() == MZTabErrorType.Level.Error)
            .toList();
    }

    /** The only error of the file is of the given type, at the given line. */
    private static void onlyError(MzTabFileParser parser, MZTabErrorType type, int line) {
        List<MZTabError> errors = errors(parser);
        assertEquals(1, errors.size(), parser.getErrorList()::toString);
        assertEquals(type, errors.get(0).getType(), parser.getErrorList()::toString);
        assertEquals(line, errors.get(0).getLineNumber());
    }

    @Test
    void aBrokenSmeReferenceIsReportedNextToAnotherError() throws IOException {
        String file = setCell(withUnrelatedError(), SMF_ROW, "SME_ID_REFS", "99");
        MzTabFileParser parser = parse(tempDir, file);
        single(parser, FormatErrorType.DoubleList);
        MZTabError ref = single(parser, LogicalErrorType.UnknownRefId);
        assertEquals(lineOf(file, SMF_ROW), ref.getLineNumber());
        assertEquals("SME_ID_REFS", ref.getColumn());
        assertTrue(ref.getMessage().contains("\"99\""), ref.getMessage());
        assertEquals(2, errors(parser).size(), parser.getErrorList()::toString);
        assertNull(parser.getMZTabFile());
    }

    @Test
    void aBrokenSmfReferenceIsReportedNextToAnotherError() throws IOException {
        String file = setCell(withUnrelatedError(), SML_ROW, "SMF_ID_REFS", "1|42");
        MzTabFileParser parser = parse(tempDir, file);
        single(parser, FormatErrorType.DoubleList);
        MZTabError ref = single(parser, LogicalErrorType.UnknownRefId);
        assertEquals(lineOf(file, SML_ROW), ref.getLineNumber());
        assertEquals("SMF_ID_REFS", ref.getColumn());
        assertTrue(ref.getMessage().contains("\"42\""), ref.getMessage());
    }

    @Test
    void theProfileRulesAreCheckedNextToAnotherError() throws IOException {
        String file = setCell(setCell(withUnrelatedError(), SMF_ROW, "SME_ID_REFS",
            "null"), SMF_ROW, "SME_ID_REF_ambiguity_code", "1");
        MzTabFileParser parser = parse(tempDir, file);
        single(parser, FormatErrorType.DoubleList);
        MZTabError code = single(parser, LogicalErrorType.ProfileAmbiguityCodeMustBeNull);
        assertEquals(lineOf(file, SMF_ROW), code.getLineNumber());
    }

    @Test
    void anUnreadableSmeIdRefsCellGivesNoFollowUps() throws IOException {
        String file = setCell(resource(BASE), SMF_ROW, "SME_ID_REFS", "one");
        MzTabFileParser parser = parse(tempDir, file);
        onlyError(parser, FormatErrorType.IntegerList, lineOf(file, SMF_ROW));
    }

    @Test
    void anUnreadableSmfIdRefsCellGivesNoFollowUps() throws IOException {
        // an empty SMF_ID_REFS would be Error-2059 in M+S+F+E
        String file = setCell(resource(BASE), SML_ROW, "SMF_ID_REFS", "a|b");
        MzTabFileParser parser = parse(tempDir, file);
        onlyError(parser, FormatErrorType.IntegerList, lineOf(file, SML_ROW));
    }

    @Test
    void anUnreadableSmeIdGivesNoUnknownReference() throws IOException {
        // SMF 1 references SME 1
        String file = setCell(resource(BASE), SME_ROW, "SME_ID", "x");
        MzTabFileParser parser = parse(tempDir, file);
        onlyError(parser, FormatErrorType.Integer, lineOf(file, "SME\tx\t"));
    }

    @Test
    void anUnreadableSmfIdGivesNoUnknownReference() throws IOException {
        // SML 1 references SMF 1
        String file = setCell(resource(BASE), SMF_ROW, "SMF_ID", "x");
        MzTabFileParser parser = parse(tempDir, file);
        onlyError(parser, FormatErrorType.Integer, lineOf(file, "SMF\tx\t"));
    }

    @Test
    void aRowWithTooFewCellsIsNotCheckedAndDoesNotCrash() throws IOException {
        String base = resource(BASE);
        String row = base.lines().filter(l -> l.startsWith("SMF\t2\t")).findFirst().orElseThrow();
        // the cells shift: SME_ID_REFS now holds "null", the ambiguity code an adduct
        String file = base.replace(row, row.replaceFirst("SMF\t2\t2\t", "SMF\t2\t"));
        MzTabFileParser parser = parse(tempDir, file);
        assertTrue(errorsOf(parser, LogicalErrorType.ParserFailure).isEmpty(),
            parser.getErrorList()::toString);
        assertTrue(errorsOf(parser, LogicalErrorType.UnknownRefId).isEmpty(),
            parser.getErrorList()::toString);
        single(parser, FormatErrorType.CountMatch);
        assertTrue(errors(parser).stream().allMatch(e -> e.getLineNumber() == lineOf(file, "SMF\t2\t")),
            parser.getErrorList()::toString);
    }

    @Test
    void anUnreadableQuantificationMethodIsNotReportedMissing() throws IOException {
        String base = resource(BASE);
        String line = base.lines().filter(l -> l.startsWith("MTD\tquantification_method\t"))
            .findFirst().orElseThrow();
        String file = base.replace(line, "MTD\tquantification_method\t[broken");
        MzTabFileParser parser = parse(tempDir, file);
        onlyError(parser, FormatErrorType.Param, lineOf(file, "MTD\tquantification_method\t"));
    }

    @Test
    void aMissingQuantificationUnitIsReportedOnce() throws IOException {
        String file = removeLine(resource(BASE), "MTD\tsmall_molecule-quantification_unit");
        MzTabFileParser parser = parse(tempDir, file);
        onlyError(parser, LogicalErrorType.NoSmallMoleculeQuantificationUnit, lineOf(file, "SMH"));
    }

    @Test
    void anUnreadableProfileIsNotInferred() throws IOException {
        String file = insertAfter(resource(BASE), "MTD\tmzTab-ID", "MTD\tmzTab-profile\tM+X");
        MzTabFileParser parser = parse(tempDir, file);
        onlyError(parser, FormatErrorType.MZTabProfile, lineOf(file, "MTD\tmzTab-profile"));
        assertTrue(errorsOf(parser, LogicalErrorType.ProfileInferred).isEmpty(),
            parser.getErrorList()::toString);
    }
}
