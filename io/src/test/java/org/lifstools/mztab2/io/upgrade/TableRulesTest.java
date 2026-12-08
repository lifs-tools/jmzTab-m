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
package org.lifstools.mztab2.io.upgrade;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.test.utils.ExtractClassPathFiles;
import org.junit.jupiter.api.extension.RegisterExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.lifstools.mztab2.test.utils.ClassPathFile.LIPIDOMICS_EXAMPLE;
import static org.lifstools.mztab2.test.utils.ClassPathFile.XCMS_EXAMPLE;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

class TableRulesTest {

    @RegisterExtension
    static final ExtractClassPathFiles EXTRACT_FILES = new ExtractClassPathFiles(XCMS_EXAMPLE, LIPIDOMICS_EXAMPLE);

    @TempDir
    Path dir;

    private static final String SMH = "SMH\tSML_ID\tchemical_name\treliability\topt_global_x";

    private UpgradeFacts facts() {
        return new UpgradeFacts(true, false, false, null, new TreeMap<>(), false, 0, new java.util.TreeSet<>());
    }

    private UpgradeDocument doc(String content) throws IOException {
        Path p = dir.resolve("in.mztab");
        Files.write(p, content.getBytes(StandardCharsets.UTF_8));
        return UpgradeDocument.read(p);
    }

    private String written(UpgradeDocument d) throws IOException {
        Path p = dir.resolve("out.mztab");
        d.write(p);
        return Files.readString(p, StandardCharsets.UTF_8);
    }

    @Test
    void trimsMtdHeaderAndRowCells() throws IOException {
        String content = "MTD\tmzTab-version\t2.0.0-M\t\t\n"
            + SMH + "\t\t\n"
            + "SML\t1\tname\t2\tnull\t\t\n";
        UpgradeDocument d = doc(content);
        List<UpgradeEvent> events = new ArrayList<>();
        new TrailingCellsRule().apply(d, facts(), events);
        assertEquals("MTD\tmzTab-version\t2.0.0-M\n"
            + SMH + "\n"
            + "SML\t1\tname\t2\tnull\n", written(d));
        assertEquals(2, events.size());
        UpgradeEvent mtd = events.get(0);
        assertSame(LogicalErrorType.UpgradeTrailingCells, mtd.type());
        assertArrayEquals(new String[]{"2", "1", "MTD"}, mtd.args());
        assertSame(d.lines().get(0), mtd.anchor());
        UpgradeEvent sml = events.get(1);
        assertArrayEquals(new String[]{"4", "2", "SML"}, sml.args());
        assertSame(d.lines().get(1), sml.anchor());
    }

    @Test
    void parserFindsNoTrailingCellsAfterTrim() throws Exception {
        File in = new File(EXTRACT_FILES.getBaseDir(), LIPIDOMICS_EXAMPLE.fileName());
        UpgradeDocument d = UpgradeDocument.read(in.toPath());
        java.util.Set<String> padded = new java.util.HashSet<>();
        for (Line l : d.lines()) {
            String prefix = l.prefix();
            if (List.of("MTD", "SMH", "SML", "SFH", "SMF", "SEH", "SME").contains(prefix)
                && padded.add(prefix)) {
                l.setText(l.text() + "\t \t\t");
            }
        }
        assertEquals(7, padded.size());
        Path padFile = dir.resolve("padded.mztab");
        d.write(padFile);
        assertTrue(parse(padFile).getErrorList().getErrorList().stream()
            .anyMatch(e -> e.getType() == FormatErrorType.TrailingEmptyCells));
        new TrailingCellsRule().apply(d, facts(), new ArrayList<>());
        Path out = dir.resolve("trimmed.mztab");
        d.write(out);
        MzTabFileParser parser = parse(out);
        assertTrue(parser.getErrorList().getErrorList().stream()
            .noneMatch(e -> e.getType() == FormatErrorType.TrailingEmptyCells),
            parser.getErrorList().toString());
        assertFalse(parser.getMZTabFile().getSmallMoleculeSummary().isEmpty());
        assertFalse(parser.getMZTabFile().getSmallMoleculeFeature().isEmpty());
        assertFalse(parser.getMZTabFile().getSmallMoleculeEvidence().isEmpty());
    }

    private static MzTabFileParser parse(Path p) throws Exception {
        MzTabFileParser parser = new MzTabFileParser(p.toFile());
        parser.parse(java.io.OutputStream.nullOutputStream(), MZTabErrorType.Level.Info, 500);
        return parser;
    }

    @Test
    void trimsWhitespaceOnlyTrailingCells() throws IOException {
        UpgradeDocument d = doc(SMH + "\t \n" + "SML\t1\tn\t2\tnull\t \t\n");
        List<UpgradeEvent> events = new ArrayList<>();
        new TrailingCellsRule().apply(d, facts(), events);
        assertEquals(SMH + "\nSML\t1\tn\t2\tnull\n", written(d));
        assertEquals(1, events.size());
        assertArrayEquals(new String[]{"3", "2", "SML"}, events.get(0).args());
    }

    @Test
    void keepsEmptyLastColumnInsideHeaderWidth() throws IOException {
        String content = SMH + "\n"
            + "SML\t1\t\t2\t\n"
            + "SML\t2\t\t2\t\t\t\n";
        UpgradeDocument d = doc(content);
        List<UpgradeEvent> events = new ArrayList<>();
        new TrailingCellsRule().apply(d, facts(), events);
        assertEquals(SMH + "\nSML\t1\t\t2\t\nSML\t2\t\t2\t\n", written(d));
        assertEquals(1, events.size());
        assertArrayEquals(new String[]{"2", "1", "SML"}, events.get(0).args());
    }

    @Test
    void leavesLineWithDataBeyondWidthAlone() throws IOException {
        String content = SMH + "\nSML\t1\tn\t2\tnull\tx\t\n";
        UpgradeDocument d = doc(content);
        List<UpgradeEvent> events = new ArrayList<>();
        new TrailingCellsRule().apply(d, facts(), events);
        assertEquals(content, written(d));
        assertTrue(events.isEmpty());
    }

    @Test
    void leavesComLinesAlone() throws IOException {
        String content = "COM\tnote\t\t\t\nMTD\tmzTab-version\t2.0.0-M\n";
        UpgradeDocument d = doc(content);
        List<UpgradeEvent> events = new ArrayList<>();
        new TrailingCellsRule().apply(d, facts(), events);
        assertEquals(content, written(d));
        assertTrue(events.isEmpty());
    }

    @Test
    void removesPlaceholderSml() throws Exception {
        File xcms = new File(EXTRACT_FILES.getBaseDir(), XCMS_EXAMPLE.fileName());
        UpgradeDocument d = UpgradeDocument.read(xcms.toPath());
        List<UpgradeEvent> events = new ArrayList<>();
        UpgradeFacts after = new PlaceholderSmlRule().apply(d, facts(), events);
        assertTrue(d.lines().stream().noneMatch(l -> l.prefix().equals("SMH") || l.prefix().equals("SML")));
        assertTrue(d.lines().stream().anyMatch(l -> l.prefix().equals("SFH")));
        assertFalse(after.hasSmlRows());
        assertEquals(1, events.size());
        assertSame(LogicalErrorType.UpgradePlaceholderSml, events.get(0).type());
        assertArrayEquals(new String[]{"1"}, events.get(0).args());
        assertNull(events.get(0).anchor());
    }

    @Test
    void removesBlankLineAfterSml() throws IOException {
        UpgradeDocument d = doc("MTD\ta\tb\n\n" + SMH + "\nSML\t1\tnull\t4\tnull\n\nSFH\tx\n");
        new PlaceholderSmlRule().apply(d, facts(), new ArrayList<>());
        assertEquals("MTD\ta\tb\n\nSFH\tx\n", written(d));
    }

    @Test
    void keepsSmlWithData() throws IOException {
        String content = SMH + "\nSML\t1\tnull\t4\tnull\nSML\t2\tPC 34:1\t4\tnull\n";
        UpgradeDocument d = doc(content);
        List<UpgradeEvent> events = new ArrayList<>();
        UpgradeFacts after = new PlaceholderSmlRule().apply(d, facts(), events);
        assertEquals(content, written(d));
        assertTrue(after.hasSmlRows());
        assertTrue(events.isEmpty());
    }

    @Test
    void optColumnValueIsData() throws IOException {
        String content = SMH + "\nSML\t1\tnull\t4\t5\n";
        UpgradeDocument d = doc(content);
        List<UpgradeEvent> events = new ArrayList<>();
        new PlaceholderSmlRule().apply(d, facts(), events);
        assertEquals(content, written(d));
        assertTrue(events.isEmpty());
    }
}
