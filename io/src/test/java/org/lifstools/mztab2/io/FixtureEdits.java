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
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Line-level edits of a test file, for tests that need a variant of one of
 * the example files, and parsing of the result.
 */
final class FixtureEdits {

    static final String LIPIDOMICS_EXAMPLE = "/metabolomics/lipidomics-example.mzTab";

    private FixtureEdits() {
    }

    static String resource(String name) throws IOException {
        try (InputStream in = FixtureEdits.class.getResourceAsStream(name)) {
            assertNotNull(in, name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static String removeLine(String file, String prefix) {
        String removed = file.lines().filter(l -> !l.startsWith(prefix))
            .collect(Collectors.joining("\n", "", "\n"));
        assertFalse(removed.equals(file), "no line starts with " + prefix);
        return removed;
    }

    static String insertAfter(String file, String prefix, String line) {
        List<String> lines = new ArrayList<>(file.lines().toList());
        lines.add(lineOf(file, prefix), line);
        return String.join("\n", lines) + "\n";
    }

    /** Sets a cell of the first row that starts with the prefix. */
    static String setCell(String file, String rowPrefix, String column, String value) {
        List<String> lines = new ArrayList<>(file.lines().toList());
        String headerPrefix = switch (rowPrefix.substring(0, 3)) {
            case "SML" -> "SMH\t";
            case "SMF" -> "SFH\t";
            default -> "SEH\t";
        };
        String header = lines.stream().filter(l -> l.startsWith(headerPrefix))
            .findFirst().orElseThrow();
        int index = List.of(header.split("\t", -1)).indexOf(column);
        int row = lineOf(file, rowPrefix) - 1;
        String[] cells = lines.get(row).split("\t", -1);
        cells[index] = value;
        lines.set(row, String.join("\t", cells));
        return String.join("\n", lines) + "\n";
    }

    /** The line, counted from 1, of the first line that starts with the prefix. */
    static int lineOf(String file, String prefix) {
        List<String> lines = file.lines().toList();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith(prefix)) {
                return i + 1;
            }
        }
        throw new AssertionError("no line starts with " + prefix);
    }

    static MzTabFileParser parse(Path dir, String content, ByteArrayOutputStream out)
        throws IOException {
        Path file = Files.writeString(dir.resolve("test.mztab"), content);
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        parser.parse(out, MZTabErrorType.Level.Info, 500);
        return parser;
    }

    static MzTabFileParser parse(Path dir, String content) throws IOException {
        return parse(dir, content, new ByteArrayOutputStream());
    }

    static List<MZTabError> errorsOf(MzTabFileParser parser, MZTabErrorType type) {
        return parser.getErrorList().getErrorList().stream()
            .filter(e -> e.getType() == type).toList();
    }

    static MZTabError single(MzTabFileParser parser, MZTabErrorType type) {
        List<MZTabError> found = errorsOf(parser, type);
        assertEquals(1, found.size(), type.getCode() + " in " + parser.getErrorList());
        return found.get(0);
    }
}
