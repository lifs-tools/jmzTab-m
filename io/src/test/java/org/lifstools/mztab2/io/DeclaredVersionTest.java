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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * jmzTab-m 2.1 validates by the rules of mzTab-M 2.1; a file that declares
 * mzTab-M 2.0 gets a warning (#297).
 */
public class DeclaredVersionTest {

    private static final String BASE_FILE = "/metabolomics/lipidomics-example.mzTab";

    @TempDir
    Path tempDir;

    private MzTabFileParser parser;

    private MZTabErrorList parse(String text) throws IOException {
        Path file = tempDir.resolve("version.mzTab");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        parser = new MzTabFileParser(file.toFile());
        return parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1000);
    }

    /** The base file with the given mzTab-version, and an optional line after it. */
    private static String withVersion(String version, String extraLine) throws IOException {
        String text;
        try (InputStream is = DeclaredVersionTest.class.getResourceAsStream(BASE_FILE)) {
            text = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        StringBuilder sb = new StringBuilder();
        for (String line : text.split("\r?\n")) {
            if (line.startsWith("MTD\tmzTab-version\t")) {
                sb.append("MTD\tmzTab-version\t").append(version).append('\n');
                if (extraLine != null) {
                    sb.append(extraLine).append('\n');
                }
                continue;
            }
            if (extraLine != null && extraLine.startsWith("MTD\tmzTab-profile\t")
                && line.startsWith("MTD\tmzTab-profile\t")) {
                continue;
            }
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

    private static List<MZTabError> mismatches(MZTabErrorList errors) {
        return errors.getErrorList().stream().
            filter(e -> e.getType() == LogicalErrorType.MzTabVersionMismatch).
            collect(Collectors.toList());
    }

    @Test
    void a20FileGetsOneWarningAndIsStillRead() throws IOException {
        MZTabErrorList errors = parse(withVersion("2.0.0-M", null));
        List<MZTabError> mismatch = mismatches(errors);
        assertEquals(1, mismatch.size(), errors.toString());
        assertEquals(MZTabErrorType.Level.Warn, mismatch.get(0).getType().getLevel());
        assertEquals(2072, mismatch.get(0).getType().getCode());
        assertEquals("mzTab-version", mismatch.get(0).getLocation().getMetadataKey());
        assertTrue(mismatch.get(0).getMessage().contains("2.0.0-M"), mismatch.get(0).getMessage());
        assertNotNull(parser.getMZTabFile(), errors.toString());
    }

    @Test
    void a21FileGetsNoWarning() throws IOException {
        MZTabErrorList errors = parse(withVersion("2.1.0-M", null));
        assertTrue(mismatches(errors).isEmpty(), errors.toString());
    }

    @Test
    void a20FileWith21ContentStillGetsOnlyOneWarning() throws IOException {
        MZTabErrorList errors = parse(withVersion("2.0.0-M", "MTD\tmzTab-profile\tM+S+F+E"));
        assertEquals(1, mismatches(errors).size(), errors.toString());
    }
}
