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
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.lifstools.mztab2.io.FixtureVariants.firstRowCell;
import static org.lifstools.mztab2.io.FixtureVariants.ofType;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;

/**
 * Empty cells and tabs after the last column (#250, round 4). Lines were
 * split at runs of tabs, so an empty cell disappeared and the line was only
 * reported as too short, twice; tabs after the last column passed silently.
 */
public class EmptyCellsTest {

    @TempDir
    Path tempDir;

    private FixtureVariants fixture;

    @BeforeEach
    void setUp() {
        fixture = new FixtureVariants("/metabolomics/lipidomics-example.mzTab", tempDir);
    }

    private static Map<Integer, Long> codes(MZTabErrorList errors) {
        return errors.getErrorList().stream().
            filter(e -> e.getType() != FormatErrorType.TrailingEmptyCells).
            collect(Collectors.groupingBy(e -> e.getType().getCode(), Collectors.counting()));
    }

    /** Appends tabs to each line that starts with one of the prefixes. */
    private static Function<String, String> pad(String tabs, String... prefixes) {
        return t -> {
            String[] lines = t.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                for (String prefix : prefixes) {
                    if (lines[i].startsWith(prefix + "\t")) {
                        lines[i] = lines[i].replaceFirst("\r?$", tabs);
                    }
                }
            }
            return String.join("\n", lines);
        };
    }

    @Test
    void tabsAfterTheMetadataValuesAreReportedOnce() throws IOException {
        MZTabErrorList base = fixture.parse();
        MZTabErrorList errors = fixture.parse(pad("\t\t", "MTD")::apply);
        assertEquals(1, ofType(errors, FormatErrorType.TrailingEmptyCells).size(), errors.toString());
        assertEquals(codes(base), codes(errors), errors.toString());
    }

    @Test
    void tabsAfterTheLastColumnOfATableAreReportedOncePerTable() throws IOException {
        MZTabErrorList base = fixture.parse();
        MZTabErrorList errors = fixture.parse(pad("\t\t\t", "SMH", "SML", "SFH", "SMF")::apply);
        List<MZTabError> trailing = ofType(errors, FormatErrorType.TrailingEmptyCells);
        assertEquals(2, trailing.size(), errors.toString());
        assertEquals(codes(base), codes(errors), errors.toString());
    }

    @Test
    void tabsAfterTheRowsOnlyAreReportedToo() throws IOException {
        MZTabErrorList errors = fixture.parse(pad("\t", "SMF")::apply);
        assertEquals(1, ofType(errors, FormatErrorType.TrailingEmptyCells).size(), errors.toString());
        assertTrue(ofType(errors, FormatErrorType.CountMatch).isEmpty(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void anEmptyCellIsReportedForItsColumn(String value) throws IOException {
        MZTabErrorList errors = fixture.parse(firstRowCell("SMH", "SML", "chemical_name", value));
        List<MZTabError> empty = ofType(errors, LogicalErrorType.NULL);
        assertEquals(1, empty.size(), errors.toString());
        assertTrue(empty.get(0).getMessage().contains("chemical_name"), empty.get(0).getMessage());
        assertTrue(ofType(errors, FormatErrorType.CountMatch).isEmpty(), errors.toString());
    }

    @Test
    void aRowWithACellTooFewIsReportedOnce() throws IOException {
        MZTabErrorList errors = fixture.parse(t -> t.replaceFirst("(?m)^(SML\t[^\n]*?)\t[^\t\n]*$", "$1"));
        assertEquals(1, ofType(errors, FormatErrorType.CountMatch).size(), errors.toString());
    }

    @Test
    void anEmptyHeaderCellIsAnError() throws IOException {
        MZTabErrorList errors = fixture.parse(t -> t.replaceFirst("(?m)^(SMH\t[^\n]*)\tchemical_name\t",
            "$1\t\t"));
        assertTrue(errors.getErrorList().stream().anyMatch(e -> e.getType().getLevel()
            == uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType.Level.Error), errors.toString());
    }
}
