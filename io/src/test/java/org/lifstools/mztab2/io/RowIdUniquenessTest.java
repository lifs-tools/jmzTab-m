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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.setCell;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * SML_ID, SMF_ID and SME_ID are within file unique identifiers: a repeated
 * one is Error-2093 at the later row, naming the line of the first (#413).
 */
public class RowIdUniquenessTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void duplicateSmlRowIsReportedAtTheSecondRow() throws IOException {
        String file = resource(GCXGC);
        String row = file.lines().filter(l -> l.startsWith("SML\t1\t")).findFirst().orElseThrow();
        int first = lineOf(file, "SML\t1\t");
        file = insertAfter(file, "SML\t1\t", row);

        MzTabFileParser parser = parse(tempDir, file);

        assertDuplicate(parser, first + 1, "SML_ID", "1", first);
    }

    @Test
    void duplicateSmfIdIsReported() throws IOException {
        String file = resource(GCXGC);
        int first = lineOf(file, "SMF\t1\t");
        int second = lineOf(file, "SMF\t2\t");
        file = setCell(file, "SMF\t2\t", "SMF_ID", "1");

        MzTabFileParser parser = parse(tempDir, file);

        assertDuplicate(parser, second, "SMF_ID", "1", first);
    }

    @Test
    void duplicateSmeIdIsReported() throws IOException {
        String file = resource(GCXGC);
        int first = lineOf(file, "SME\t1\t");
        int second = lineOf(file, "SME\t2\t");
        file = setCell(file, "SME\t2\t", "SME_ID", "1");

        MzTabFileParser parser = parse(tempDir, file);

        assertDuplicate(parser, second, "SME_ID", "1", first);
    }

    @Test
    void sameIdInDifferentTablesIsAllowed() throws IOException {
        // SML 1, SMF 1 and SME 1 are in the base file: each table has its own IDs
        String file = resource(GCXGC);
        assertTrue(file.contains("\nSML\t1\t") && file.contains("\nSMF\t1\t")
            && file.contains("\nSME\t1\t"));

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals(0, errorsOf(parser, LogicalErrorType.DuplicateRowId).size());
    }

    private static void assertDuplicate(MzTabFileParser parser, int line,
        String column, String id, int firstLine) {
        MZTabError error = single(parser, LogicalErrorType.DuplicateRowId);
        assertEquals(MZTabErrorType.Level.Error, error.getType().getLevel());
        assertEquals(2093, error.getType().getCode());
        assertEquals(line, error.getLineNumber());
        assertEquals(column, error.getColumn());
        assertEquals(column + " \"" + id + "\" is already used by the row in line "
            + firstLine + ".", error.getMessage());
        assertNull(parser.getMZTabFile(), "an error prevents the model");
    }
}
