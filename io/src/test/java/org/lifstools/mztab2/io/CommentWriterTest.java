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
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.model.Comment;
import org.lifstools.mztab2.model.MzTab;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The writer writes the comments of a file at its top, before the metadata,
 * in the order of their line numbers (#238). Their text is kept, their place
 * in the file is not.
 */
public class CommentWriterTest {

    /** Has comments before the metadata and before the tables. */
    private static final String RESOURCE = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void theCommentsOfAFileAreWrittenAtTheTop() throws IOException {
        Path original = copy(RESOURCE);
        MzTab mzTab = parse(original);
        List<String> comments = commentLines(Files.readString(original));
        assertTrue(comments.size() > 1, "the example has several comments");

        String written = write(mzTab, new MzTabWriterDefaults());
        List<String> lines = written.lines().toList();
        assertEquals(comments, lines.subList(0, comments.size()), written);
        assertTrue(lines.get(comments.size()).startsWith("MTD\t"), written);
        assertEquals(comments.size(), commentLines(written).size(), written);
    }

    @Test
    void aSecondRoundTripGivesTheSameComments() throws IOException {
        MzTab first = parse(copy(RESOURCE));
        Path written = tempDir.resolve("first.mztab");
        new MzTabNonValidatingWriter().write(written, first);
        MzTab second = parse(written);
        assertEquals(first.getComment().stream().map(Comment::getMsg).toList(),
            second.getComment().stream().map(Comment::getMsg).toList());

        Path again = tempDir.resolve("second.mztab");
        new MzTabNonValidatingWriter().write(again, second);
        assertEquals(Files.readString(written), Files.readString(again));
        assertEquals(second.getComment(), parse(again).getComment());
    }

    @Test
    void commentsWithALineNumberComeFirstInItsOrderThenTheOthersInListOrder()
        throws IOException {
        MzTab mzTab = parse(copy(RESOURCE));
        mzTab.setComment(new ArrayList<>(List.of(
            new Comment().msg("no line, first"),
            new Comment().msg("line 20").lineNumber(20),
            new Comment().msg("no line, second"),
            new Comment().msg("line 3").lineNumber(3))));
        String written = write(mzTab, new MzTabWriterDefaults());
        assertEquals(List.of("COM\tline 3", "COM\tline 20", "COM\tno line, first",
            "COM\tno line, second"), commentLines(written));
        assertEquals("COM\tline 3", written.lines().findFirst().orElseThrow(), written);
    }

    @Test
    void aCommentKeepsItsTabsAndALineBreakBecomesASpace() throws IOException {
        Path original = copy(RESOURCE);
        String file = Files.readString(original).replaceFirst("(?m)^COM\t[^\r\n]*",
            "COM\tmzTab-M 2.0 study_variable[1]-factors\t[,,phenotype, Diabetes]");
        Files.writeString(original, file);
        MzTab mzTab = parse(original);
        assertEquals("mzTab-M 2.0 study_variable[1]-factors\t[,,phenotype, Diabetes]",
            mzTab.getComment().get(0).getMsg());

        mzTab.getComment().add(new Comment().msg("two\nlines\r\nand more"));
        String written = write(mzTab, new MzTabWriterDefaults());
        assertEquals("COM\tmzTab-M 2.0 study_variable[1]-factors\t[,,phenotype, Diabetes]",
            written.lines().findFirst().orElseThrow(), written);
        assertTrue(commentLines(written).contains("COM\ttwo lines and more"), written);
    }

    @Test
    void anEmptyOrNullCommentIsWrittenAsAnEmptyCommentLine() throws IOException {
        MzTab mzTab = parse(copy(RESOURCE));
        mzTab.setComment(new ArrayList<>(List.of(new Comment().msg(""),
            new Comment().msg(null))));
        String written = write(mzTab, new MzTabWriterDefaults());
        List<String> lines = written.lines().toList();
        assertEquals(List.of("COM", "COM"), lines.subList(0, 2), written);
        assertTrue(lines.get(2).startsWith("MTD\t"), written);
    }

    @Test
    void aFileWithoutCommentsStartsWithTheMetadata() throws IOException {
        MzTab mzTab = parse(copy(RESOURCE));
        mzTab.setComment(null);
        assertTrue(write(mzTab, new MzTabWriterDefaults()).startsWith("MTD\t"));
        mzTab.setComment(new ArrayList<>());
        assertTrue(write(mzTab, new MzTabWriterDefaults()).startsWith("MTD\t"));
    }

    @Test
    void commentsCanBeLeftOut() throws IOException {
        MzTab mzTab = parse(copy(RESOURCE));
        MzTabWriterDefaults defaults = new MzTabWriterDefaults().writeComments(false);
        assertFalse(defaults.isWriteComments());
        String written = write(mzTab, defaults);
        assertTrue(commentLines(written).isEmpty(), written);
        assertTrue(written.startsWith("MTD\t"), written);
    }

    @Test
    void theWrittenFileIsValid() throws IOException {
        Path written = tempDir.resolve("written.mztab");
        new MzTabNonValidatingWriter().write(written, parse(copy(RESOURCE)));
        parse(written);
    }

    @Test
    void theValidatingWriterWritesTheCommentsToo() throws IOException {
        MzTab mzTab = parse(copy(RESOURCE));
        Path written = tempDir.resolve("validated.mztab");
        // the validator writes and reads the file; at Error, the 2.0 file's
        // warnings do not stop the writing
        new MzTabValidatingWriter(new MzTabValidatingWriter.WriteAndParseValidator(
            new ByteArrayOutputStream(), MZTabErrorType.Level.Error, 100), true)
            .write(written, mzTab);
        assertEquals(mzTab.getComment().size(),
            commentLines(Files.readString(written)).size());
    }

    private Path copy(String resource) throws IOException {
        Path file = tempDir.resolve("original.mztab");
        try (InputStream is = getClass().getResourceAsStream(resource)) {
            assertNotNull(is, resource);
            Files.deleteIfExists(file);
            Files.copy(is, file);
        }
        return file;
    }

    private static MzTab parse(Path file) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        MZTabErrorList errors = parser.parse(new ByteArrayOutputStream(),
            MZTabErrorType.Level.Error, 100);
        assertFalse(errors.hasErrors(), errors::toString);
        return parser.getMZTabFile();
    }

    private static String write(MzTab mzTab, MzTabWriterDefaults defaults)
        throws IOException {
        StringWriter writer = new StringWriter();
        new MzTabNonValidatingWriter(defaults).writeMzTab(mzTab, writer);
        return writer.toString();
    }

    /** The comment lines, without the cells after the text that pad the line. */
    private static List<String> commentLines(String file) {
        return file.lines().filter(l -> l.startsWith("COM"))
            .map(l -> l.replaceAll("[\\t ]+$", "")).toList();
    }
}
