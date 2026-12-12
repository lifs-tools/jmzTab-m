/*
 * Copyright 2019 LIFS Tools Consortium.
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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorTypeMap;

class UpgradeDocumentTest {

    @TempDir
    Path dir;

    static Stream<String> variants() {
        return Stream.of(
            "MTD\ta\tb\nMTD\tc\td\n",
            "MTD\ta\tb\r\nMTD\tc\td\r\n",
            "MTD\ta\tb\r\nMTD\tc\td\nCOM\tx\r\n",
            "\uFEFFMTD\ta\tb\nMTD\tc\td\n",
            "MTD\ta\tb\nMTD\tc\td",
            "",
            "\n\nMTD\ta\tb\n");
    }

    private Path file(String name, String content) throws IOException {
        Path p = dir.resolve(name);
        Files.write(p, content.getBytes(StandardCharsets.UTF_8));
        return p;
    }

    @ParameterizedTest
    @MethodSource("variants")
    void roundTripIsByteIdentical(String content) throws IOException {
        Path in = file("in.mztab", content);
        Path out = dir.resolve("out.mztab");
        UpgradeDocument.read(in).write(out);
        assertEquals(-1, Files.mismatch(in, out));
    }

    @Test
    void bomIsDetectedAndNotPartOfText() throws IOException {
        UpgradeDocument d = UpgradeDocument.read(file("b.mztab", "\uFEFFMTD\ta\tb\n"));
        assertTrue(d.hasBom());
        assertEquals("MTD\ta\tb", d.lines().get(0).text());
        assertEquals("MTD", d.lines().get(0).prefix());
        assertArrayEquals(new String[]{"MTD", "a", "b"}, d.lines().get(0).cells());
    }

    @Test
    void insertAfterUsesThePrecedingEnding() throws IOException {
        UpgradeDocument d = UpgradeDocument.read(file("c.mztab", "MTD\ta\tb\r\nMTD\tc\td\r\n"));
        Line n = d.insertAfter(d.lines().get(0), "MTD\tx\ty");
        assertEquals("\r\n", n.ending());
        assertSame(n, d.lines().get(1));
    }

    @Test
    void insertAfterLastLineWithoutNewline() throws IOException {
        UpgradeDocument d = UpgradeDocument.read(file("d.mztab", "MTD\ta\tb\r\nMTD\tc\td"));
        Line last = d.lines().get(1);
        Line n = d.insertAfter(last, "MTD\tx\ty");
        assertEquals("\r\n", last.ending());
        assertEquals("", n.ending());
        Path out = dir.resolve("o.mztab");
        d.write(out);
        assertEquals("MTD\ta\tb\r\nMTD\tc\td\r\nMTD\tx\ty", Files.readString(out));

        UpgradeDocument one = UpgradeDocument.read(file("e.mztab", "MTD\ta\tb"));
        Line first = one.lines().get(0);
        one.insertAfter(first, "MTD\tx\ty");
        assertEquals("\n", first.ending());
    }

    @Test
    void insertBeforeAndRemove() throws IOException {
        UpgradeDocument d = UpgradeDocument.read(file("f.mztab", "MTD\ta\tb\nMTD\tc\td\n"));
        Line second = d.lines().get(1);
        Line n = d.insertBefore(second, "MTD\tx\ty");
        assertEquals("\n", n.ending());
        assertEquals(List.of("MTD\ta\tb", "MTD\tx\ty", "MTD\tc\td"),
            d.lines().stream().map(Line::text).toList());
        d.remove(n);
        assertEquals(2, d.lines().size());
    }

    @Test
    void insertBeforeUsesThePrecedingLineEnding() throws IOException {
        UpgradeDocument d = UpgradeDocument.read(file("m.mztab", "MTD\ta\tb\r\nMTD\tc\td\n"));
        Line n = d.insertBefore(d.lines().get(1), "MTD\tx\ty");
        assertEquals("\r\n", n.ending());
    }

    @Test
    void removeLastLineWithoutNewlineMovesTheMissingEnding() throws IOException {
        UpgradeDocument d = UpgradeDocument.read(file("r.mztab", "MTD\ta\tb\r\nSML\tx"));
        d.remove(d.lines().get(1));
        Path out = dir.resolve("r.out");
        d.write(out);
        assertEquals("MTD\ta\tb", Files.readString(out));
    }

    @Test
    void invalidUtf8IsRejected() throws IOException {
        Path p = dir.resolve("l1.mztab");
        Files.write(p, new byte[]{'M', 'T', 'D', '\t', (byte) 0xE9, '\n'});
        IOException e = assertThrows(IOException.class, () -> UpgradeDocument.read(p));
        assertTrue(e.getMessage().contains("not valid UTF-8"));
    }

    @Test
    void lineNumberOfFollowsInsertions() throws IOException {
        UpgradeDocument d = UpgradeDocument.read(file("g.mztab", "MTD\ta\tb\nMTD\tc\td\n"));
        Line second = d.lines().get(1);
        assertEquals(2, d.lineNumberOf(second));
        d.insertBefore(d.lines().get(0), "COM\tnew");
        assertEquals(3, d.lineNumberOf(second));
    }

    @Test
    void lineNumberOfIsByIdentity() throws IOException {
        UpgradeDocument d = UpgradeDocument.read(file("h.mztab", "MTD\ta\tb\nMTD\ta\tb\n"));
        assertEquals(2, d.lineNumberOf(d.lines().get(1)));
    }

    @Test
    void mtdFindsKeyNotValuePrefix() throws IOException {
        UpgradeDocument d = UpgradeDocument.read(file("i.mztab",
            "COM\tmzTab-version\t2.0.0-M\nMTD\tmzTab-version\t2.0.0-M\nMTD\tmzTab-ID\tx\n"));
        assertSame(d.lines().get(1), d.mtd("mzTab-version").orElseThrow());
        assertTrue(d.mtd("nope").isEmpty());
        assertEquals(1, d.mtdMatching(java.util.regex.Pattern.compile("mzTab-.*ID")).size());
    }

    @Test
    void messageCodesAreRegistered() {
        MZTabErrorType[] types = {LogicalErrorType.UpgradeVersion, LogicalErrorType.UpgradeVersionMoved,
            LogicalErrorType.UpgradeProfile, LogicalErrorType.UpgradeFactorsToGroup,
            LogicalErrorType.UpgradeFactorsRemoved, LogicalErrorType.UpgradeNullFactors,
            LogicalErrorType.UpgradeDefaultGroup, LogicalErrorType.UpgradeTrailingCells,
            LogicalErrorType.UpgradePlaceholderSml, LogicalErrorType.UpgradeInputWarning,
            LogicalErrorType.UpgradeNotNeeded, LogicalErrorType.UpgradeRefused};
        MZTabErrorTypeMap map = new MZTabErrorTypeMap();
        for (int i = 0; i < types.length; i++) {
            assertEquals(2075 + i, types[i].getCode());
            assertSame(types[i], map.getType(2075 + i));
            assertNotNull(types[i].getOriginal());
            assertNotNull(types[i].getFix());
        }
        UpgradeEvent e = new UpgradeEvent(types[0], null, "2.0.0-M", "2.1.0-M");
        assertEquals(2, e.args().length);
    }
}
