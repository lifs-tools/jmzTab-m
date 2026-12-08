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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lifstools.mztab2.model.MzTab;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The TSV null marker "null" is read as a missing value, not as the string
 * "null" (#288), in every column of the summary, feature and evidence tables,
 * including optional columns. The files declare mzTab-M 2.0: 1.0.x rejects
 * other versions (#297).
 */
public class NullMarkerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path tempDir;

    @ParameterizedTest
    @ValueSource(strings = {
        "/metabolomics/MTBLS263.mztab",
        "/metabolomics/lipidomics-example.mzTab",
        "/metabolomics/gcxgc-ms-example.mztab",
        "/metabolomics/StandardMix_negative_exportSpeciesLevel.mzTab"
    })
    void nullCellsAreReadAsMissingValues(String resource) throws IOException {
        Path original = copy(resource);
        MzTab mzTab = parse(original);
        List<String> nullStrings = nullStringsInTables(mzTab);
        assertTrue(nullStrings.isEmpty(),
            () -> nullStrings.size() + " values are the string \"null\", e.g. "
            + nullStrings.subList(0, Math.min(5, nullStrings.size())));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/metabolomics/MTBLS263.mztab",
        "/metabolomics/lipidomics-example.mzTab",
        "/metabolomics/StandardMix_negative_exportSpeciesLevel.mzTab"
    })
    void missingValuesAreWrittenAsNullAndReadBackTheSame(String resource) throws IOException {
        MzTab first = parse(copy(resource));
        Path written = tempDir.resolve("written.mztab");
        new MzTabNonValidatingWriter().write(written, first);
        for (String line : Files.readAllLines(written)) {
            if (line.startsWith("SML\t") || line.startsWith("SMF\t") || line.startsWith("SME\t")) {
                assertFalse(List.of(line.split("\t", -1)).contains(""), line);
            }
        }
        MzTab second = parse(written);
        assertEquals(tables(first), tables(second));
    }

    private Path copy(String resource) throws IOException {
        Path original = tempDir.resolve("original.mztab");
        Files.deleteIfExists(original);
        try (InputStream is = getClass().getResourceAsStream(resource)) {
            assertNotNull(is, resource);
            Files.copy(is, original);
        }
        return original;
    }

    private static MzTab parse(Path file) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        MZTabErrorList errors = parser.parse(new ByteArrayOutputStream(),
            MZTabErrorType.Level.Error, 100);
        assertFalse(errors.hasErrors(), errors::toString);
        assertNotNull(parser.getMZTabFile());
        return parser.getMZTabFile();
    }

    private static JsonNode tables(MzTab mzTab) {
        return MAPPER.valueToTree(Map.of(
            "sml", mzTab.getSmallMoleculeSummary(),
            "smf", mzTab.getSmallMoleculeFeature(),
            "sme", mzTab.getSmallMoleculeEvidence()));
    }

    private static List<String> nullStringsInTables(MzTab mzTab) {
        List<String> found = new ArrayList<>();
        collect(tables(mzTab), "$", found);
        return found;
    }

    private static void collect(JsonNode node, String path, List<String> found) {
        if (node.isTextual() && "null".equals(node.asText())) {
            found.add(path);
        } else if (node.isObject()) {
            for (Iterator<Map.Entry<String, JsonNode>> it = node.fields(); it.hasNext();) {
                Map.Entry<String, JsonNode> e = it.next();
                collect(e.getValue(), path + "." + e.getKey(), found);
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                collect(node.get(i), path + "[" + i + "]", found);
            }
        }
    }
}
