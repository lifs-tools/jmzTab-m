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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.LIPIDOMICS_EXAMPLE;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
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
 * A missing quantification unit and a header column that cannot be read are
 * reported, and the rows are validated after them (#286). A column that cannot
 * be read is skipped: the cells of the other columns keep their columns.
 */
public class HeaderErrorsContinueTest {

    private static final String SML_ROW = "SML\t1\t";
    private static final String SMF_ROW = "SMF\t1\t";
    private static final String SME_ROW = "SME\t1\t";

    @TempDir
    Path tempDir;

    @Test
    void theExampleHasNoErrors() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(LIPIDOMICS_EXAMPLE));
        assertTrue(errors(parser).isEmpty(), parser.getErrorList()::toString);
    }

    @Test
    void aMissingSmallMoleculeQuantificationUnitDoesNotHideRowErrors() throws IOException {
        String file = removeLine(resource(LIPIDOMICS_EXAMPLE),
            "MTD\tsmall_molecule-quantification_unit");
        file = setCell(file, SML_ROW, "theoretical_neutral_mass", "heavy");
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError unit = single(parser, LogicalErrorType.NoSmallMoleculeQuantificationUnit);
        assertEquals(lineOf(file, "SMH"), unit.getLineNumber());
        assertCellError(parser, file, SML_ROW, "theoretical_neutral_mass");
    }

    @Test
    void aMissingFeatureQuantificationUnitDoesNotHideRowErrors() throws IOException {
        String file = removeLine(resource(LIPIDOMICS_EXAMPLE),
            "MTD\tsmall_molecule_feature-quantification_unit");
        file = setCell(file, SMF_ROW, "charge", "two");
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError unit = single(parser, LogicalErrorType.NoSmallMoleculeFeatureQuantificationUnit);
        assertEquals(lineOf(file, "SFH"), unit.getLineNumber());
        assertCellError(parser, file, SMF_ROW, "charge");
    }

    @Test
    void anUnknownSummaryColumnIsSkipped() throws IOException {
        String file = insertColumn(resource(LIPIDOMICS_EXAMPLE), "SMH", "SML",
            "chemical_name", "lipid_class", "PC");
        file = setCell(file, SML_ROW, "theoretical_neutral_mass", "heavy");
        MzTabFileParser parser = parse(tempDir, file);
        assertUnknownColumn(parser, file, "SMH", "lipid_class");
        assertCellError(parser, file, SML_ROW, "theoretical_neutral_mass");
        assertEquals(2, errors(parser).size(), parser.getErrorList()::toString);
    }

    @Test
    void anUnknownFeatureColumnIsSkipped() throws IOException {
        String file = insertColumn(resource(LIPIDOMICS_EXAMPLE), "SFH", "SMF",
            "SMF_ID", "feature_class", "x");
        file = setCell(file, SMF_ROW, "charge", "two");
        MzTabFileParser parser = parse(tempDir, file);
        assertUnknownColumn(parser, file, "SFH", "feature_class");
        assertCellError(parser, file, SMF_ROW, "charge");
        assertEquals(2, errors(parser).size(), parser.getErrorList()::toString);
    }

    @Test
    void anUnknownEvidenceColumnIsSkipped() throws IOException {
        String file = insertColumn(resource(LIPIDOMICS_EXAMPLE), "SEH", "SME",
            "SME_ID", "evidence_class", "x");
        file = setCell(file, SME_ROW, "charge", "two");
        MzTabFileParser parser = parse(tempDir, file);
        assertUnknownColumn(parser, file, "SEH", "evidence_class");
        assertCellError(parser, file, SME_ROW, "charge");
        assertEquals(2, errors(parser).size(), parser.getErrorList()::toString);
    }

    @Test
    void everyUnknownColumnOfAHeaderIsReported() throws IOException {
        String file = insertColumn(resource(LIPIDOMICS_EXAMPLE), "SMH", "SML",
            "chemical_name", "lipid_class", "PC");
        file = insertColumn(file, "SMH", "SML", "uri", "lipid_species", "PC 34:1");
        MzTabFileParser parser = parse(tempDir, file);
        List<MZTabError> unknown = errorsOf(parser, LogicalErrorType.ColumnNotValid);
        assertEquals(List.of("lipid_class", "lipid_species"),
            unknown.stream().map(e -> e.getLocation().getColumn()).toList(),
            parser.getErrorList()::toString);
        assertTrue(errorsOf(parser, FormatErrorType.CountMatch).isEmpty(),
            parser.getErrorList()::toString);
    }

    @Test
    void anAbundanceColumnOfAnUndefinedAssayIsSkipped() throws IOException {
        String file = insertColumn(resource(LIPIDOMICS_EXAMPLE), "SFH", "SMF",
            "abundance_assay[1]", "abundance_assay[9]", "1.0");
        file = setCell(file, SMF_ROW, "charge", "two");
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError undefined = single(parser, LogicalErrorType.AssayNotDefined);
        assertEquals(lineOf(file, "SFH"), undefined.getLineNumber());
        assertEquals("abundance_assay[9]", undefined.getLocation().getColumn());
        assertCellError(parser, file, SMF_ROW, "charge");
        assertTrue(errorsOf(parser, FormatErrorType.CountMatch).isEmpty(),
            parser.getErrorList()::toString);
    }

    @Test
    void aRowWithACellMissingIsStillCountedAgainstTheWholeHeader() throws IOException {
        String file = insertColumn(resource(LIPIDOMICS_EXAMPLE), "SMH", "SML",
            "chemical_name", "lipid_class", "PC");
        // the row loses its last cell: one cell fewer than the header has
        List<String> lines = new ArrayList<>(file.lines().toList());
        int row = lineOf(file, "SML") - 1;
        String sml = lines.get(row);
        lines.set(row, sml.substring(0, sml.lastIndexOf('\t')));
        file = String.join("\n", lines) + "\n";
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError count = single(parser, FormatErrorType.CountMatch);
        assertEquals(lineOf(file, "SML"), count.getLineNumber());
    }

    @Test
    void aFileWithHeaderErrorsHasNoModel() throws IOException {
        String file = insertColumn(resource(LIPIDOMICS_EXAMPLE), "SMH", "SML",
            "chemical_name", "lipid_class", "PC");
        MzTabFileParser parser = parse(tempDir, file);
        assertNull(parser.getMZTabFile());
    }

    private static void assertUnknownColumn(MzTabFileParser parser, String file,
        String headerPrefix, String column) {
        MZTabError unknown = single(parser, LogicalErrorType.ColumnNotValid);
        assertEquals(lineOf(file, headerPrefix), unknown.getLineNumber());
        assertEquals(column, unknown.getLocation().getColumn());
        assertTrue(errorsOf(parser, FormatErrorType.CountMatch).isEmpty(),
            parser.getErrorList()::toString);
    }

    /** An error at the first row with the prefix, in the given column. */
    private static void assertCellError(MzTabFileParser parser, String file,
        String rowPrefix, String column) {
        int line = lineOf(file, rowPrefix);
        assertTrue(errors(parser).stream().anyMatch(e -> e.getLineNumber() == line
            && e.getLocation() != null && column.equals(e.getLocation().getColumn())),
            "no error in column " + column + " of line " + line + ": "
            + parser.getErrorList());
    }

    private static List<MZTabError> errors(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream()
            .filter(e -> e.getType().getLevel() == MZTabErrorType.Level.Error)
            .toList();
    }

    /**
     * Inserts a column after the given one: the header into the header line,
     * the value into every row of the table.
     */
    private static String insertColumn(String file, String headerPrefix,
        String rowPrefix, String after, String header, String value) {
        List<String> lines = new ArrayList<>();
        int index = -1;
        for (String line : file.lines().toList()) {
            List<String> cells = new ArrayList<>(List.of(line.split("\t", -1)));
            if (cells.get(0).equals(headerPrefix)) {
                index = cells.indexOf(after) + 1;
                assertTrue(index > 0, "no column " + after);
                cells.add(index, header);
            } else if (cells.get(0).equals(rowPrefix)) {
                cells.add(index, value);
            }
            lines.add(String.join("\t", cells));
        }
        return String.join("\n", lines) + "\n";
    }
}
