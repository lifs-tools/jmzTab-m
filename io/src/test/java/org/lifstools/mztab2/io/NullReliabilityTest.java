/*
 * Copyright 2026 Leibniz-Institut für Analytische Wissenschaften – ISAS – e.V..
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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.removeLine;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.setCell;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * An SML {@code reliability} of "null" is read as a missing value with
 * Warn-2092, not rejected with Error-2000 (#400): the field is nullable, but a
 * value is expected.
 */
public class NullReliabilityTest {

    private static final String FIXTURE = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void theFixtureHasNoNullReliability() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(FIXTURE));
        assertTrue(errorsOf(parser, LogicalErrorType.NullReliability).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aNullReliabilityIsAWarningAndTheModelIsBuilt() throws IOException {
        String file = setCell(resource(FIXTURE), "SML\t1\t", "reliability", "null");
        MzTabFileParser parser = parse(tempDir, file);

        MZTabError warning = single(parser, LogicalErrorType.NullReliability);
        assertEquals(2092, warning.getType().getCode());
        assertEquals(lineOf(file, "SML\t1\t"), warning.getLineNumber());
        assertTrue(warning.getMessage().contains("SML 1"), warning.getMessage());
        assertTrue(errorsOf(parser, LogicalErrorType.NULL).isEmpty(),
            parser.getErrorList().toString());

        assertNotNull(parser.getMZTabFile(), parser.getErrorList().toString());
        SmallMoleculeSummary sml = parser.getMZTabFile().getSmallMoleculeSummary().get(0);
        assertNull(sml.getReliability());
    }

    @Test
    void anEmptyReliabilityIsStillAnError() throws IOException {
        String file = setCell(resource(FIXTURE), "SML\t1\t", "reliability", "");
        MzTabFileParser parser = parse(tempDir, file);
        assertEquals(1, errorsOf(parser, LogicalErrorType.NULL).size(),
            parser.getErrorList().toString());
        assertTrue(errorsOf(parser, LogicalErrorType.NullReliability).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void theDefaultSchemeCheckSkipsANullReliability() throws IOException {
        // Without small_molecule-identification_reliability, every reliability is
        // checked against the default 1-4 scheme; a null value must not crash it.
        String withoutScheme = removeLine(resource(FIXTURE),
            "MTD\tsmall_molecule-identification_reliability");

        // The check runs in this setting: a value outside the scheme is reported.
        String outside = setCell(withoutScheme, "SML\t1\t", "reliability", "5");
        MzTabFileParser checked = parse(tempDir, outside);
        assertTrue(errorsOf(checked, FormatErrorType.RegexMismatch).stream()
            .anyMatch(e -> e.getLineNumber() == lineOf(outside, "SML\t1\t")),
            checked.getErrorList().toString());

        String file = setCell(withoutScheme, "SML\t1\t", "reliability", "null");
        MzTabFileParser parser = parse(tempDir, file);
        single(parser, LogicalErrorType.NullReliability);
        assertTrue(errorsOf(parser, LogicalErrorType.ParserFailure).isEmpty(),
            parser.getErrorList().toString());
        assertTrue(errorsOf(parser, FormatErrorType.RegexMismatch).isEmpty(),
            parser.getErrorList().toString());
        assertNotNull(parser.getMZTabFile(), parser.getErrorList().toString());
    }
}
