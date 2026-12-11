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
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.LIPIDOMICS_EXAMPLE;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.setCell;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * mzTab-M 2.0 and 2.1 allow "null" values between the bars of the SML
 * identification lists: a "null" item is a missing value at its position. It
 * is kept as {@code null}, so the list keeps its length, and it is not
 * reported (#381).
 */
public class NullListItemsTest {

    private static final String FIRST_ROW = "SML\t1\t";

    @TempDir
    Path tempDir;

    /** The first SML row with a second identification whose items are all "null" but the identifier. */
    private static String withSecondIdentification() throws IOException {
        String file = resource(LIPIDOMICS_EXAMPLE);
        file = setCell(file, FIRST_ROW, "database_identifier", "LM:LMSP02010012 | LM:LMSP02010013");
        file = setCell(file, FIRST_ROW, "chemical_formula", "C42H83NO3 | null");
        file = setCell(file, FIRST_ROW, "smiles", "null | null");
        file = setCell(file, FIRST_ROW, "inchi", "null | null");
        file = setCell(file, FIRST_ROW, "chemical_name", "Cer(d18:1/24:0) | null");
        file = setCell(file, FIRST_ROW, "uri", "https://www.lipidmaps.org/databases/lmsd/LMSP02010012 | null");
        file = setCell(file, FIRST_ROW, "theoretical_neutral_mass", "649.6373 | null");
        return file;
    }

    @Test
    void nullItemsAreNotReported() throws IOException {
        MzTabFileParser parser = parse(tempDir, withSecondIdentification());
        for (MZTabErrorType type : List.of(FormatErrorType.URI, FormatErrorType.DoubleList,
            FormatErrorType.StringList, LogicalErrorType.ItemNumberMismatch)) {
            assertTrue(errorsOf(parser, type).isEmpty(), parser.getErrorList()::toString);
        }
    }

    @Test
    void nullItemsAreKeptAsNullAtTheirPosition() throws IOException {
        MzTabFileParser parser = parse(tempDir, withSecondIdentification());
        assertNotNull(parser.getMZTabFile(), parser.getErrorList()::toString);
        SmallMoleculeSummary sml = parser.getMZTabFile().getSmallMoleculeSummary().get(0);
        assertEquals(Arrays.asList(649.6373, null), sml.getTheoreticalNeutralMass());
        assertEquals(Arrays.asList(
            URI.create("https://www.lipidmaps.org/databases/lmsd/LMSP02010012"), null), sml.getUri());
        assertEquals(Arrays.asList("Cer(d18:1/24:0)", null), sml.getChemicalName());
        assertEquals(Arrays.asList("C42H83NO3", null), sml.getChemicalFormula());
        assertEquals(Arrays.asList(null, null), sml.getSmiles());
        assertEquals(Arrays.asList(null, null), sml.getInchi());
    }

    @Test
    void nullItemsAreWrittenAsNull() throws IOException {
        MzTabFileParser parser = parse(tempDir, withSecondIdentification());
        Path written = tempDir.resolve("written.mztab");
        new MzTabNonValidatingWriter().write(written, parser.getMZTabFile());
        String row = Files.readAllLines(written).stream()
            .filter(l -> l.startsWith(FIRST_ROW)).findFirst().orElseThrow();
        assertTrue(row.contains("649.6373|null"), row);
        assertTrue(row.contains("Cer(d18:1/24:0)|null"), row);
        assertTrue(row.contains("LMSP02010012|null"), row);

        MzTabFileParser reparsed = parse(tempDir, Files.readString(written));
        assertEquals(parser.getMZTabFile().getSmallMoleculeSummary().get(0),
            reparsed.getMZTabFile().getSmallMoleculeSummary().get(0));
    }

    @Test
    void anItemThatIsNotANumberIsStillAnError() throws IOException {
        String file = setCell(withSecondIdentification(), FIRST_ROW, "theoretical_neutral_mass",
            "649.6373 | abc");
        MzTabFileParser parser = parse(tempDir, file);
        assertEquals(1, errorsOf(parser, FormatErrorType.DoubleList).size(),
            parser.getErrorList()::toString);
    }

    @Test
    void anItemThatIsNotAUriIsStillAnError() throws IOException {
        String file = setCell(withSecondIdentification(), FIRST_ROW, "uri",
            "https://www.lipidmaps.org/databases/lmsd/LMSP02010012 | http://a b");
        MzTabFileParser parser = parse(tempDir, file);
        assertEquals(1, errorsOf(parser, FormatErrorType.URI).size(),
            parser.getErrorList()::toString);
    }
}
