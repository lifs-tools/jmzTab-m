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
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * A UTF-8 byte order mark at the start of a file is not part of its first line.
 */
public class ByteOrderMarkTest {

    private static final String BASE_FILE = "/metabolomics/lipidomics-example.mzTab";

    @TempDir
    Path tempDir;

    private static String base() throws IOException {
        try (InputStream is = ByteOrderMarkTest.class.getResourceAsStream(BASE_FILE)) {
            assertNotNull(is, "Missing test resource " + BASE_FILE);
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private MzTabFileParser parse(String name, String text) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, text, StandardCharsets.UTF_8);
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        parser.parse(OutputStream.nullOutputStream(), MZTabErrorType.Level.Info, 1000);
        return parser;
    }

    private static List<String> codes(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream().map(MZTabError::toString).toList();
    }

    /** The first line is a comment line or, without the comments before it, the version line. */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void aFileWithByteOrderMarkParsesLikeOneWithout(boolean mtdFirst) throws IOException {
        String text = base();
        if (mtdFirst) {
            text = text.substring(text.indexOf("MTD\t"));
        }
        assertTrue(text.startsWith(mtdFirst ? "MTD\tmzTab-version\t" : "COM\t"), text.substring(0, 20));

        MzTabFileParser without = parse("without.mzTab", text);
        MzTabFileParser with = parse("with.mzTab", "\uFEFF" + text);

        assertNotNull(with.getMZTabFile(), codes(with)::toString);
        assertTrue(codes(with).stream().noneMatch(c -> c.startsWith("[Error-1000]")), codes(with)::toString);
        assertEquals(codes(without), codes(with));
        assertEquals(without.getMZTabFile().getMetadata().getMzTabVersion(),
            with.getMZTabFile().getMetadata().getMzTabVersion());
    }
}
