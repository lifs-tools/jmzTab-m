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
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Validates variants of a test fixture, each with one change, and helps to
 * pick the messages of one type.
 */
final class FixtureVariants {

    private final String resource;
    private final Path tempDir;
    private final UnaryOperator<String> base;

    FixtureVariants(String resource, Path tempDir) {
        this(resource, tempDir, UnaryOperator.identity());
    }

    /**
     * @param base a change applied to the fixture before any other, e.g. to
     * remove a message that the fixture itself gives
     */
    FixtureVariants(String resource, Path tempDir, UnaryOperator<String> base) {
        this.resource = resource;
        this.tempDir = tempDir;
        this.base = base;
    }

    String text() throws IOException {
        try (InputStream is = FixtureVariants.class.getResourceAsStream(resource)) {
            assertNotNull(is, resource);
            return base.apply(new String(is.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    /** Validates the fixture as it is. */
    MZTabErrorList parse() throws IOException {
        return parseText(text());
    }

    /** Validates the fixture after a change, which must change it. */
    MZTabErrorList parse(UnaryOperator<String> change) throws IOException {
        String text = text();
        String changed = change.apply(text);
        assertNotEquals(text, changed, "the change must apply to " + resource);
        return parseText(changed);
    }

    private MZTabErrorList parseText(String text) throws IOException {
        Path file = tempDir.resolve("variant.mzTab");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return new MzTabFileParser(file.toFile()).
            parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 10000);
    }

    static List<MZTabError> ofType(MZTabErrorList errors, MZTabErrorType type) {
        return errors.getErrorList().stream().
            filter(e -> e.getType() == type).
            collect(Collectors.toList());
    }

    /** Replaces the value of the metadata line with the label. */
    static UnaryOperator<String> mtdValue(String label, String value) {
        return t -> {
            String[] lines = t.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String[] cells = lines[i].split("\t", -1);
                if (cells.length > 2 && cells[0].equals("MTD") && cells[1].equals(label)) {
                    cells[2] = value;
                    lines[i] = String.join("\t", cells);
                    return String.join("\n", lines);
                }
            }
            throw new AssertionError("no metadata line " + label);
        };
    }

    /** Removes the metadata line with the label. */
    static UnaryOperator<String> withoutMtd(String label) {
        return t -> t.replaceFirst("(?m)^MTD\t" + java.util.regex.Pattern.quote(label)
            + "\t[^\n]*\n", "");
    }

    /** Inserts lines after the metadata line with the label. */
    static UnaryOperator<String> afterMtd(String label, String lines) {
        return t -> t.replaceFirst("(?m)^(MTD\t" + java.util.regex.Pattern.quote(label)
            + "\t[^\n]*\n)", "$1" + java.util.regex.Matcher.quoteReplacement(lines + "\n"));
    }

    /**
     * Sets the cell of the named column in the first row of a table, e.g.
     * header "SEH", row "SME".
     */
    static UnaryOperator<String> firstRowCell(String header, String row,
        String column, String value) {
        return t -> {
            String[] lines = t.split("\n", -1);
            int index = -1;
            for (int i = 0; i < lines.length; i++) {
                String[] cells = lines[i].split("\t", -1);
                if (cells[0].equals(header)) {
                    index = List.of(cells).indexOf(column);
                } else if (cells[0].equals(row) && index >= 0) {
                    cells[index] = value;
                    lines[i] = String.join("\t", cells);
                    return String.join("\n", lines);
                }
            }
            throw new AssertionError("no column " + column + " in " + header);
        };
    }
}
