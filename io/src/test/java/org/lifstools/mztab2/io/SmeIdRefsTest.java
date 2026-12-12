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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
 * The SMF to SME references (#382): the SME_ID_REF_ambiguity_code is 1, 2 or
 * 3 when SME_ID_REFS has several values and null otherwise (mzTab-M 2.1
 * l.1700); the references are checked also without an SML section; and in
 * the profile M+F+E every SME row is referenced by an SMF row (l.26).
 */
public class SmeIdRefsTest {

    private static final String BASE = "/metabolomics/gcxgc-ms-example.mztab";
    private static final String SMF_ROW = "SMF\t1\t";
    private static final String SMF_ROW_2 = "SMF\t2\t";
    private static final String CODE = "SME_ID_REF_ambiguity_code";

    @TempDir
    Path tempDir;

    private static List<MZTabError> errors(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream()
            .filter(e -> e.getType().getLevel() == MZTabErrorType.Level.Error)
            .toList();
    }

    /** SMF 1 references both SME rows, with the given ambiguity code. */
    private static String twoRefs(String code) throws IOException {
        return setCell(setCell(resource(BASE), SMF_ROW, "SME_ID_REFS", "1|2"),
            SMF_ROW, CODE, code);
    }

    /** The example without its SML section: the profile M+F+E. */
    private static String withoutSummary(String file) {
        return removeLine(removeLine(file, "SMH\t"), "SML\t");
    }

    @Test
    void severalReferencesWithACodeFrom1To3AreValid() throws IOException {
        for (String code : List.of("1", "2", "3")) {
            MzTabFileParser parser = parse(tempDir, twoRefs(code));
            assertTrue(errors(parser).isEmpty(), parser.getErrorList()::toString);
        }
    }

    @Test
    void severalReferencesWithoutCodeAreAnError() throws IOException {
        String file = twoRefs("null");
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError e = single(parser, LogicalErrorType.AmbiguityCodeRequired);
        assertEquals(2095, e.getType().getCode());
        assertEquals(MZTabErrorType.Level.Error, e.getType().getLevel());
        assertEquals(lineOf(file, SMF_ROW), e.getLineNumber());
        assertEquals(CODE, e.getColumn());
        assertEquals("SMF row \"1\" has 2 SME_ID_REFS values, but its SME_ID_REF_ambiguity_code"
            + " is \"null\". With several values, the code MUST be 1, 2 or 3.", e.getMessage());
        assertEquals(1, errors(parser).size(), parser.getErrorList()::toString);
    }

    @Test
    void severalReferencesWithAnUnknownCodeAreAnError() throws IOException {
        MZTabError e = single(parse(tempDir, twoRefs("4")), LogicalErrorType.AmbiguityCodeRequired);
        assertTrue(e.getMessage().contains("is \"4\""), e.getMessage());
    }

    @Test
    void oneReferenceWithACodeIsAnError() throws IOException {
        String file = setCell(resource(BASE), SMF_ROW, CODE, "1");
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError e = single(parser, LogicalErrorType.AmbiguityCodeSingleRef);
        assertEquals(2096, e.getType().getCode());
        assertEquals(lineOf(file, SMF_ROW), e.getLineNumber());
        assertEquals(CODE, e.getColumn());
        assertEquals(1, errors(parser).size(), parser.getErrorList()::toString);
    }

    @Test
    void noReferenceWithACodeIsStillError2061() throws IOException {
        String file = setCell(setCell(resource(BASE), SMF_ROW, "SME_ID_REFS", "null"),
            SMF_ROW, CODE, "1");
        MzTabFileParser parser = parse(tempDir, file);
        single(parser, LogicalErrorType.ProfileAmbiguityCodeMustBeNull);
        assertTrue(parser.getErrorList().getErrorList().stream().noneMatch(
            e -> e.getType() == LogicalErrorType.AmbiguityCodeSingleRef),
            parser.getErrorList()::toString);
    }

    @Test
    void anUnreadableCodeIsReportedOnce() throws IOException {
        String file = twoRefs("one");
        MzTabFileParser parser = parse(tempDir, file);
        single(parser, FormatErrorType.Integer);
        assertEquals(1, errors(parser).size(), parser.getErrorList()::toString);
    }

    @Test
    void anUnknownSmeReferenceIsAnErrorWithoutSummarySection() throws IOException {
        String file = withoutSummary(setCell(resource(BASE), SMF_ROW, "SME_ID_REFS", "99"));
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError e = single(parser, LogicalErrorType.UnknownRefId);
        assertEquals(lineOf(file, SMF_ROW), e.getLineNumber());
        assertEquals("SME_ID_REFS", e.getColumn());
        assertTrue(e.getMessage().contains("\"99\""), e.getMessage());
    }

    @Test
    void anUnreferencedSmeRowIsAnErrorInProfileMFE() throws IOException {
        // SMF 2 referenced SME 2
        String file = withoutSummary(setCell(resource(BASE), SMF_ROW_2, "SME_ID_REFS", "null"));
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError e = single(parser, LogicalErrorType.SmeNotReferenced);
        assertEquals(2097, e.getType().getCode());
        assertEquals(MZTabErrorType.Level.Error, e.getType().getLevel());
        assertEquals(lineOf(file, "SME\t2\t"), e.getLineNumber());
        assertEquals("SME_ID", e.getColumn());
        assertTrue(e.getMessage().startsWith("SME row \"2\" is not referenced by any SMF row."),
            e.getMessage());
        assertEquals(1, errors(parser).size(), parser.getErrorList()::toString);
    }

    @Test
    void theExampleWithoutSummarySectionHasNoErrors() throws IOException {
        MzTabFileParser parser = parse(tempDir, withoutSummary(resource(BASE)));
        assertTrue(errors(parser).isEmpty(), parser.getErrorList()::toString);
    }

    @Test
    void anUnreferencedSmeRowIsValidWithSummarySection() throws IOException {
        // the rule is one of the profile M+F+E
        String file = setCell(resource(BASE), SMF_ROW_2, "SME_ID_REFS", "null");
        MzTabFileParser parser = parse(tempDir, file);
        assertTrue(errors(parser).isEmpty(), parser.getErrorList()::toString);
    }

    @Test
    void anUnreadableReferenceTurnsOffTheUnreferencedCheck() throws IOException {
        String file = withoutSummary(setCell(resource(BASE), SMF_ROW_2, "SME_ID_REFS", "two"));
        MzTabFileParser parser = parse(tempDir, file);
        single(parser, FormatErrorType.IntegerList);
        assertEquals(1, errors(parser).size(), parser.getErrorList()::toString);
    }
}
