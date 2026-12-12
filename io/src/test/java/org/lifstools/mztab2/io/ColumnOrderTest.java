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
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The columns of a table follow the order of the specification, with opt_
 * columns at the end (#414). jmzTab-m reads the columns by their header, so
 * both are warnings, once per header line.
 */
public class ColumnOrderTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    private static String rowPrefix(String header) {
        return switch (header) {
            case "SMH" -> "SML";
            case "SFH" -> "SMF";
            default -> "SME";
        };
    }

    /**
     * Moves a column of a table, its header and its cell in every row, to
     * the position of another column, which then follows it.
     */
    private static String moveBefore(String file, String header, String column,
        String before) {
        List<String> lines = new ArrayList<>(file.lines().toList());
        List<String> headerCells = List.of(lines.get(lineOf(file, header + "\t") - 1)
            .split("\t", -1));
        int from = headerCells.indexOf(column);
        int to = headerCells.indexOf(before);
        assertTrue(from > 0 && to > 0, column + " and " + before + " in " + header);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.startsWith(header + "\t") || line.startsWith(rowPrefix(header) + "\t")) {
                List<String> cells = new ArrayList<>(List.of(line.split("\t", -1)));
                String cell = cells.remove(from);
                cells.add(from < to ? to - 1 : to, cell);
                lines.set(i, String.join("\t", cells));
            }
        }
        return String.join("\n", lines) + "\n";
    }

    /** Adds a column with the value in every row before another column. */
    private static String addBefore(String file, String header, String column,
        String before, String value) {
        List<String> lines = new ArrayList<>(file.lines().toList());
        List<String> headerCells = List.of(lines.get(lineOf(file, header + "\t") - 1)
            .split("\t", -1));
        int to = before == null ? headerCells.size() : headerCells.indexOf(before);
        assertTrue(to > 0, before + " in " + header);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.startsWith(header + "\t") || line.startsWith(rowPrefix(header) + "\t")) {
                List<String> cells = new ArrayList<>(List.of(line.split("\t", -1)));
                cells.add(to, line.startsWith(header) ? column : value);
                lines.set(i, String.join("\t", cells));
            }
        }
        return String.join("\n", lines) + "\n";
    }

    private static List<MZTabError> orderMessages(MzTabFileParser parser) {
        List<MZTabError> found = new ArrayList<>(errorsOf(parser, FormatErrorType.ColumnOrder));
        found.addAll(errorsOf(parser, FormatErrorType.OptionalColumnNotAtEnd));
        return found;
    }

    @Test
    void theFixtureIsInOrder() throws IOException {
        // its SMH interleaves abundance_assay[n], abundance_study_variable[n]
        // and abundance_variation_study_variable[n]: not reported
        MzTabFileParser parser = parse(tempDir, resource(GCXGC));

        assertEquals(List.of(), orderMessages(parser));
        assertNotNull(parser.getMZTabFile());
    }

    @Test
    void aCoreColumnOutOfOrderIsAWarning() throws IOException {
        String file = moveBefore(resource(GCXGC), "SMH", "chemical_name", "database_identifier");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError e = single(parser, FormatErrorType.ColumnOrder);
        assertEquals(MZTabErrorType.Level.Warn, e.getType().getLevel());
        assertEquals(lineOf(file, "SMH\t"), e.getLineNumber());
        assertEquals("database_identifier", e.getLocation().getColumn());
        assertTrue(e.getMessage().contains("\"database_identifier\" comes after \"chemical_name\""),
            e.getMessage());
        assertEquals(List.of(), errorsOf(parser, FormatErrorType.OptionalColumnNotAtEnd));
        // the columns are read by their header
        assertEquals("Octadecanoic acid", parser.getMZTabFile()
            .getSmallMoleculeSummary().get(0).getChemicalName().get(0));
    }

    @Test
    void severalColumnsOutOfOrderAreReportedOncePerHeader() throws IOException {
        String file = moveBefore(resource(GCXGC), "SEH", "rank", "SME_ID");
        file = moveBefore(file, "SEH", "spectra_ref", "evidence_input_id");
        file = moveBefore(file, "SFH", "charge", "SMF_ID");

        MzTabFileParser parser = parse(tempDir, file);

        List<MZTabError> found = errorsOf(parser, FormatErrorType.ColumnOrder);
        assertEquals(2, found.size(), parser.getErrorList().toString());
        assertEquals("SMF_ID", found.get(0).getLocation().getColumn());
        assertEquals("SME_ID", found.get(1).getLocation().getColumn());
    }

    @Test
    void idConfidenceMeasureComesBetweenMsLevelAndRank() throws IOException {
        String file = moveBefore(resource(GCXGC), "SEH", "rank", "id_confidence_measure[1]");

        MZTabError e = single(parse(tempDir, file), FormatErrorType.ColumnOrder);

        assertEquals("id_confidence_measure[1]", e.getLocation().getColumn());
    }

    @Test
    void aCoreColumnAfterTheAbundanceColumnsIsAWarning() throws IOException {
        String file = moveBefore(resource(GCXGC), "SFH", "abundance_assay[1]",
            "retention_time_in_seconds");

        MZTabError e = single(parse(tempDir, file), FormatErrorType.ColumnOrder);

        assertEquals("retention_time_in_seconds", e.getLocation().getColumn());
    }

    @Test
    void anOptColumnBeforeACoreColumnIsAWarning() throws IOException {
        String file = addBefore(resource(GCXGC), "SEH", "opt_global_mass_error",
            "spectra_ref", "0.5");
        file = addBefore(file, "SEH", "opt_global_note", "rank", "x");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError e = single(parser, FormatErrorType.OptionalColumnNotAtEnd);
        assertEquals(MZTabErrorType.Level.Warn, e.getType().getLevel());
        assertEquals("opt_global_mass_error", e.getLocation().getColumn());
        assertTrue(e.getMessage().contains("\"opt_global_mass_error\" comes before \"spectra_ref\""),
            e.getMessage());
        assertEquals(List.of(), errorsOf(parser, FormatErrorType.ColumnOrder));
        assertEquals(2, parser.getMZTabFile().getSmallMoleculeEvidence().get(0).getOpt().size());
    }

    @Test
    void optColumnsAtTheEndAreFine() throws IOException {
        String file = addBefore(resource(GCXGC), "SMH", "opt_global_note", null, "x");
        file = addBefore(file, "SEH", "opt_global_note", null, "y");

        assertEquals(List.of(), orderMessages(parse(tempDir, file)));
    }

    @Test
    void anOptColumnBeforeAnAbundanceColumnIsAWarning() throws IOException {
        String file = addBefore(resource(GCXGC), "SFH", "opt_global_note",
            "abundance_assay[1]", "x");

        MZTabError e = single(parse(tempDir, file), FormatErrorType.OptionalColumnNotAtEnd);

        assertEquals("opt_global_note", e.getLocation().getColumn());
    }
}
