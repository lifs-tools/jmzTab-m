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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.model.ValidationLocation;
import org.lifstools.mztab2.model.ValidationLocation.SectionEnum;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Messages made after the line loop, which have no line of their own, carry
 * a location: the metadata key or section they are about, or the row of the
 * table they are about.
 */
class FileLevelLocationsTest {

    private static final String BASE_FILE = "/metabolomics/lipidomics-example.mzTab";

    @TempDir
    Path tempDir;

    @Test
    void profileInferredHasMetadataSection() throws IOException {
        // the example declares no mzTab-profile
        MZTabError e = single(parse(base()), LogicalErrorType.ProfileInferred);
        ValidationLocation location = e.getLocation();
        assertNotNull(location);
        assertEquals(SectionEnum.MTD, location.getSection());
        assertNull(location.getMetadataKey());
    }

    @Test
    void profileMismatchHasProfileKey() throws IOException {
        // M+S forbids the SMF and SME tables of the example
        List<MZTabError> forbidden = parse(insertAfter(base(), "MTD\tmzTab-version\t",
            "MTD\tmzTab-profile\tM+S")).getErrorList().getErrorList().stream()
            .filter(e -> e.getType() == LogicalErrorType.ProfileTableForbidden).toList();
        assertEquals(2, forbidden.size(), "SMF and SME");
        for (MZTabError e : forbidden) {
            assertEquals("mzTab-profile", e.getLocation().getMetadataKey());
        }
    }

    @Test
    void missingConditionalFieldHasItsKey() throws IOException {
        MZTabError e = single(parse(removeLine(base(), "MTD\tquantification_method\t")),
            LogicalErrorType.NotDefineInMetadata);
        assertEquals("quantification_method", e.getLocation().getMetadataKey());
    }

    @Test
    void unknownSmfRefIsAtItsRow() throws IOException {
        String file = setCell(base(), "SML\t1\t", "SMF_ID_REFS", "1 | 9999");
        MZTabError e = single(parse(file), LogicalErrorType.UnknownRefId);
        assertEquals(lineOf(file, "SML\t1\t"), e.getLineNumber());
        assertEquals(SectionEnum.SML, e.getLocation().getSection());
        assertEquals(0, e.getLocation().getRowIndex());
        assertEquals("SMF_ID_REFS", e.getLocation().getColumn());
    }

    @Test
    void unmappedColunitHasItsKey() throws IOException {
        MZTabError e = single(parse(insertAfter(base(), "MTD\tmzTab-version\t",
            "MTD\tcolunit-small_molecule\tno_such_column=[UO, UO:0000031, minute, ]")),
            FormatErrorType.ColUnit);
        assertEquals("colunit-small_molecule", e.getLocation().getMetadataKey());
    }

    @Test
    void hashWithoutMethodHasHashKey() throws IOException {
        MZTabError e = single(parse(insertAfter(base(), "MTD\tms_run[1]-location\t",
            "MTD\tms_run[1]-hash\tdeadbeef")),
            LogicalErrorType.MsRunHashMethodNotDefined);
        assertEquals("ms_run[1]-hash", e.getLocation().getMetadataKey());
    }

    @Test
    void reliabilityMismatchIsAtItsRow() throws IOException {
        // without small_molecule-identification_reliability, reliability must be 1-4
        String file = removeLine(base(), "MTD\tsmall_molecule-identification_reliability\t");
        file = setCell(file, "SML\t1\t", "reliability", "9");
        MZTabError e = single(parse(file), FormatErrorType.RegexMismatch);
        assertEquals(lineOf(file, "SML\t1\t"), e.getLineNumber());
        assertEquals("reliability", e.getLocation().getColumn());
    }

    private String base() throws IOException {
        try (InputStream in = FileLevelLocationsTest.class.getResourceAsStream(BASE_FILE)) {
            assertNotNull(in, BASE_FILE);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String removeLine(String file, String prefix) {
        String removed = file.lines().filter(l -> !l.startsWith(prefix))
            .collect(Collectors.joining("\n", "", "\n"));
        assertFalse(removed.equals(file), "no line starts with " + prefix);
        return removed;
    }

    private static String insertAfter(String file, String prefix, String line) {
        List<String> lines = new java.util.ArrayList<>(file.lines().toList());
        lines.add(lineOf(file, prefix), line);
        return String.join("\n", lines) + "\n";
    }

    /** Sets the cell of the column of the first row starting with the prefix. */
    private static String setCell(String file, String rowPrefix, String column, String value) {
        List<String> lines = new java.util.ArrayList<>(file.lines().toList());
        int row = lineOf(file, rowPrefix) - 1;
        String section = rowPrefix.substring(0, 3);
        String header = lines.stream().filter(l -> l.startsWith(
            switch (section) { case "SML" -> "SMH\t"; case "SMF" -> "SFH\t"; default -> "SEH\t"; }))
            .findFirst().orElseThrow();
        int index = List.of(header.split("\t", -1)).indexOf(column);
        String[] cells = lines.get(row).split("\t", -1);
        cells[index] = value;
        lines.set(row, String.join("\t", cells));
        return String.join("\n", lines) + "\n";
    }

    private static int lineOf(String file, String prefix) {
        List<String> lines = file.lines().toList();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith(prefix)) {
                return i + 1;
            }
        }
        throw new AssertionError("no line starts with " + prefix);
    }

    private MzTabFileParser parse(String content) throws IOException {
        Path file = Files.writeString(tempDir.resolve("test.mztab"), content);
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 500);
        return parser;
    }

    private static MZTabError single(MzTabFileParser parser, MZTabErrorType type) {
        List<MZTabError> found = parser.getErrorList().getErrorList().stream()
            .filter(e -> e.getType() == type).toList();
        assertEquals(1, found.size(), type.getCode() + " in " + parser.getErrorList());
        return found.get(0);
    }
}
