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
import java.util.function.Predicate;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * jmzTab-m 1.0.x validates mzTab-M 2.0 strictly (#297): a file that declares
 * another version is an error and is not validated further, and a file that
 * declares 2.0 must not use content that mzTab-M 2.1 introduced.
 */
public class DeclaredVersionTest {

    private static final String BASE_FILE = "/metabolomics/lipidomics-example.mzTab";
    private static final String VERSION_LINE = "MTD\tmzTab-version\t";

    @TempDir
    Path tempDir;

    private MzTabFileParser parser;

    private MZTabErrorList parse(String text) throws IOException {
        Path file = tempDir.resolve("version.mzTab");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        parser = new MzTabFileParser(file.toFile());
        return parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1000);
    }

    /**
     * The base file (mzTab-M 2.0) with the given version, without the lines
     * that match {@code drop}, and with {@code extra} after the version line.
     */
    private static String variant(String version, Predicate<String> drop, String extra) throws IOException {
        String text;
        try (InputStream is = DeclaredVersionTest.class.getResourceAsStream(BASE_FILE)) {
            text = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        StringBuilder sb = new StringBuilder();
        for (String line : text.split("\r?\n")) {
            if (drop.test(line)) {
                continue;
            }
            if (line.startsWith(VERSION_LINE)) {
                sb.append(VERSION_LINE).append(version).append('\n');
                if (extra != null) {
                    sb.append(extra).append('\n');
                }
                continue;
            }
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

    private static List<MZTabError> ofType(MZTabErrorList errors, MZTabErrorType type) {
        return errors.getErrorList().stream().
            filter(e -> e.getType() == type).
            collect(Collectors.toList());
    }

    @Test
    void a20FileGetsNoVersionMessages() throws IOException {
        MZTabErrorList errors = parse(variant("2.0.0-M", line -> false, null));
        assertTrue(ofType(errors, LogicalErrorType.MzTabVersionMismatch).isEmpty(), errors.toString());
        assertTrue(ofType(errors, LogicalErrorType.MzTab21Content).isEmpty(), errors.toString());
        assertNotNull(parser.getMZTabFile(), errors.toString());
    }

    @Test
    void a21FileIsAnErrorAndNotValidatedFurther() throws IOException {
        MZTabErrorList errors = parse(variant("2.1.0-M", line -> false, null));
        List<MZTabError> mismatch = ofType(errors, LogicalErrorType.MzTabVersionMismatch);
        assertEquals(1, mismatch.size(), errors.toString());
        assertEquals(MZTabErrorType.Level.Error, mismatch.get(0).getType().getLevel());
        assertEquals(2072, mismatch.get(0).getType().getCode());
        assertEquals(2, mismatch.get(0).getLineNumber());
        assertTrue(mismatch.get(0).getMessage().contains("2.1.0-M"), mismatch.get(0).getMessage());
        assertEquals(1, errors.size(), errors.toString());
        assertNull(parser.getMZTabFile());
    }

    @Test
    void aLaterVersionIsAnErrorToo() throws IOException {
        MZTabErrorList errors = parse(variant("2.2.0-M", line -> false, null));
        assertEquals(1, ofType(errors, LogicalErrorType.MzTabVersionMismatch).size(), errors.toString());
    }

    @Test
    void aProfileIn20FileIsAnError() throws IOException {
        MZTabErrorList errors = parse(variant("2.0.0-M", line -> false, "MTD\tmzTab-profile\tM+S+F+E"));
        List<MZTabError> content = ofType(errors, LogicalErrorType.MzTab21Content);
        assertEquals(1, content.size(), errors.toString());
        assertEquals(MZTabErrorType.Level.Error, content.get(0).getType().getLevel());
        assertEquals(2090, content.get(0).getType().getCode());
        assertTrue(content.get(0).getMessage().contains("mzTab-profile"), content.get(0).getMessage());
    }

    @Test
    void aStudyVariableGroupIn20FileIsAnError() throws IOException {
        MZTabErrorList errors = parse(variant("2.0.0-M", line -> false,
            "MTD\tstudy_variable_group[1]\t[, , treatment, ]"));
        List<MZTabError> content = ofType(errors, LogicalErrorType.MzTab21Content);
        assertEquals(1, content.size(), errors.toString());
        assertTrue(content.get(0).getMessage().contains("study_variable_group[1]"), content.get(0).getMessage());
    }

    @Test
    void a20FileWithoutSmlIsAnError() throws IOException {
        MZTabErrorList errors = parse(variant("2.0.0-M",
            line -> line.startsWith("SMH") || line.startsWith("SML"), null));
        // mzTab-M 2.0 requires the SML section: Error-2036, not Error-2090 (#422)
        assertTrue(ofType(errors, LogicalErrorType.MzTab21Content).isEmpty(), errors.toString());
        List<MZTabError> missing = ofType(errors, LogicalErrorType.NoSmallMoleculeSummarySection);
        assertEquals(1, missing.size(), errors.toString());
        assertTrue(missing.get(0).getMessage().contains("small molecule summary"), missing.get(0).getMessage());
    }
}
