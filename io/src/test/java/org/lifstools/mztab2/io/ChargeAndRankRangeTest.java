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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.setCell;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The charge of SMF and SME rows is a positive integer in both polarity
 * modes, the SME rank an increasing integer from 1 (#415). A rank below 1 is
 * Error-1052. A negative charge is Info-2094, once per table, since exporters
 * and example files of the specification write negative charges in negative
 * mode. A charge of 0 is not reported.
 */
public class ChargeAndRankRangeTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void negativeSmfChargeIsAnInfoOncePerTable() throws IOException {
        String file = resource(GCXGC);
        file = setCell(file, "SMF\t1\t", "charge", "-1");
        file = setCell(file, "SMF\t2\t", "charge", "-1");

        MzTabFileParser parser = parse(tempDir, file);

        assertNegativeCharge(parser, lineOf(file, "SMF\t1\t"), "-1", "SMF");
        assertNotNull(parser.getMZTabFile(), "an info does not prevent the model");
        assertEquals(-1, parser.getMZTabFile().getSmallMoleculeFeature().get(1).getCharge());
    }

    @Test
    void negativeSmeChargeIsAnInfo() throws IOException {
        String file = resource(GCXGC);
        file = setCell(file, "SME\t2\t", "charge", "-2");

        assertNegativeCharge(parse(tempDir, file), lineOf(file, "SME\t2\t"), "-2", "SME");
    }

    @Test
    void eachTableIsReportedOnce() throws IOException {
        String file = resource(GCXGC);
        file = setCell(file, "SMF\t2\t", "charge", "-1");
        file = setCell(file, "SME\t1\t", "charge", "-1");
        file = setCell(file, "SME\t2\t", "charge", "-1");

        List<MZTabError> found = errorsOf(parse(tempDir, file), LogicalErrorType.NegativeCharge);

        assertEquals(List.of(lineOf(file, "SMF\t2\t"), lineOf(file, "SME\t1\t")),
            found.stream().map(MZTabError::getLineNumber).toList());
    }

    @Test
    void smeRankBelowOneIsReported() throws IOException {
        String file = resource(GCXGC);
        file = setCell(file, "SME\t2\t", "rank", "0");

        assertBelowMinimum(parse(tempDir, file), lineOf(file, "SME\t2\t"),
            "rank", "0", "1");
    }

    @Test
    void zeroChargeAndNullSmfChargeAreNotReported() throws IOException {
        String file = resource(GCXGC);
        file = setCell(file, "SMF\t1\t", "charge", "0");
        file = setCell(file, "SMF\t2\t", "charge", "null");
        file = setCell(file, "SME\t1\t", "charge", "0");

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals(0, errorsOf(parser, LogicalErrorType.NegativeCharge).size());
        assertNotNull(parser.getMZTabFile(), parser.getErrorList().toString());
    }

    @Test
    void positiveChargeAndRankOneAreNotReported() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(GCXGC));

        assertEquals(0, errorsOf(parser, FormatErrorType.IntegerBelowMinimum).size());
        assertEquals(0, errorsOf(parser, LogicalErrorType.NegativeCharge).size());
    }

    private static void assertNegativeCharge(MzTabFileParser parser, int line,
        String value, String table) {
        MZTabError error = single(parser, LogicalErrorType.NegativeCharge);
        assertEquals(MZTabErrorType.Level.Info, error.getType().getLevel());
        assertEquals(2094, error.getType().getCode());
        assertEquals(line, error.getLineNumber());
        assertEquals("charge", error.getColumn());
        assertEquals("The charge \"" + value + "\" is negative. Later rows of the "
            + table + " table with a negative charge are not reported.", error.getMessage());
    }

    private static void assertBelowMinimum(MzTabFileParser parser, int line,
        String column, String value, String minimum) {
        MZTabError error = single(parser, FormatErrorType.IntegerBelowMinimum);
        assertEquals(MZTabErrorType.Level.Error, error.getType().getLevel());
        assertEquals(1052, error.getType().getCode());
        assertEquals(line, error.getLineNumber());
        assertEquals(column, error.getColumn());
        assertEquals("Column \"" + column + "\" value \"" + value + "\" is less than "
            + minimum + ", the smallest value the column allows.", error.getMessage());
    }
}
