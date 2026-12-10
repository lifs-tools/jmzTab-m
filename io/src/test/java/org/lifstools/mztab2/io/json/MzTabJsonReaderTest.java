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
package org.lifstools.mztab2.io.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.io.MzTabNonValidatingWriter;
import org.lifstools.mztab2.model.MzTab;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Keys of mzTab-M JSON that are not part of the model are reported as
 * Warn-1047 with their JSON path, and reading goes on (#284).
 */
public class MzTabJsonReaderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    @TempDir
    Path tempDir;

    private ObjectNode example;

    @BeforeEach
    void readExample() throws IOException {
        Path tsv = tempDir.resolve("example.mztab");
        try (InputStream in = getClass().getResourceAsStream("/metabolomics/lipidomics-example.mzTab")) {
            assertNotNull(in);
            Files.copy(in, tsv);
        }
        MzTabFileParser parser = new MzTabFileParser(tsv.toFile());
        parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Error);
        example = MAPPER.valueToTree(parser.getMZTabFile());
    }

    @Test
    void aFileWithKnownKeysOnlyHasNoMessages() throws IOException {
        MzTabJsonReader.Result result = read(example);
        assertNotNull(result.mzTab());
        assertTrue(result.messages().isEmpty(), result.messages()::toString);
    }

    @Test
    void aMisspelledTableIsReportedWithItsPathAndTheKnownKey() throws IOException {
        rename(example, "smallMoleculeSummary", "small_molecule_summary");
        String json = MAPPER.writeValueAsString(example);
        MzTabJsonReader.Result result = read(json);

        MZTabError message = single(result);
        assertEquals(FormatErrorType.JsonUnknownProperty, message.getType());
        assertEquals(1047, message.getType().getCode());
        assertEquals(MZTabErrorType.Level.Warn, message.getType().getLevel());
        assertEquals("$.small_molecule_summary", message.getLocation().getElementPath());
        assertEquals("The key \"small_molecule_summary\" (line " + lineOf(json, "\"small_molecule_summary\"")
            + " of the JSON input) is not part of the mzTab-M model and was ignored, with its value."
            + " Did you mean \"smallMoleculeSummary\"?", message.getMessage());
        assertTrue(result.mzTab().getSmallMoleculeSummary() == null
            || result.mzTab().getSmallMoleculeSummary().isEmpty());
        // the other tables are still read
        assertFalse(result.mzTab().getSmallMoleculeFeature().isEmpty());
    }

    @Test
    void metadataKeysWithUnderscoresSuggestTheKeysOfTheFile() throws IOException {
        ObjectNode metadata = (ObjectNode) example.get("metadata");
        rename(metadata, "small_molecule-quantification_unit", "small_molecule_quantification_unit");
        rename(metadata, "mzTab-version", "mz_tab_version");
        MzTabJsonReader.Result result = read(example);

        assertEquals(2, result.messages().size(), result.messages()::toString);
        assertEquals(List.of("$.metadata.mz_tab_version", "$.metadata.small_molecule_quantification_unit"),
            result.messages().stream().map(m -> m.getLocation().getElementPath()).sorted().toList());
        assertTrue(result.messages().stream().anyMatch(m -> m.getMessage().endsWith(
            "Did you mean \"small_molecule-quantification_unit\"?")), result.messages()::toString);
        assertTrue(result.messages().stream().anyMatch(m -> m.getMessage().endsWith(
            "Did you mean \"mzTab-version\"?")), result.messages()::toString);
    }

    @Test
    void keysInListsHaveTheirIndexInThePath() throws IOException {
        ObjectNode msRun = (ObjectNode) example.get("metadata").get("ms_run").get(0);
        rename(msRun, "scan_polarity", "scan_polarty");
        ObjectNode row = (ObjectNode) example.get("smallMoleculeFeature").get(1);
        row.put("my_own_annotation", "x");
        MzTabJsonReader.Result result = read(example);

        assertEquals(List.of("$.metadata.ms_run[0].scan_polarty", "$.smallMoleculeFeature[1].my_own_annotation"),
            result.messages().stream().map(m -> m.getLocation().getElementPath()).toList());
        assertTrue(result.messages().get(0).getMessage().endsWith("Did you mean \"scan_polarity\"?"));
        assertTrue(result.messages().get(1).getMessage().endsWith("with its value."),
            result.messages().get(1)::getMessage);
    }

    @Test
    void theKeysInsideAnUnknownObjectAreNotReportedAgain() throws IOException {
        ObjectNode extension = example.putObject("vendor_extension");
        extension.putObject("nested").put("unknown", 1);
        extension.putArray("list").addObject().put("other", 2);
        MzTabJsonReader.Result result = read(example);
        assertEquals("$.vendor_extension", single(result).getLocation().getElementPath());
        assertNotNull(result.mzTab().getMetadata());
    }

    @Test
    void keysThatAreNotPlainNamesAreQuotedInThePath() throws IOException {
        ((ObjectNode) example.get("metadata")).put("odd key's", "x");
        assertEquals("$.metadata['odd key\\'s']", single(read(example)).getLocation().getElementPath());
    }

    @Test
    void theJsonValueNullGivesNoModel() throws IOException {
        MzTabJsonReader.Result result = read("null");
        assertNull(result.mzTab());
        assertTrue(result.messages().isEmpty());
    }

    @Test
    void theParserReportsTheMessagesFirstWithItsOwn() throws IOException {
        rename(example, "smallMoleculeSummary", "small_molecule_summary");
        MzTabJsonReader.Result result = read(example);
        Path tsv = tempDir.resolve("from-json.mztab");
        new MzTabNonValidatingWriter().write(tsv, result.mzTab());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MzTabFileParser parser = new MzTabFileParser(tsv.toFile()).inputMessages(result.messages());
        MZTabErrorList errors = parser.parse(out, MZTabErrorType.Level.Info);
        assertEquals(FormatErrorType.JsonUnknownProperty, errors.getErrorList().get(0).getType());
        String printed = out.toString(StandardCharsets.UTF_8);
        assertTrue(printed.startsWith("[Warn-1047] $.small_molecule_summary: The key \"small_molecule_summary\""),
            printed);

        ByteArrayOutputStream errorsOnly = new ByteArrayOutputStream();
        MZTabErrorList filtered = new MzTabFileParser(tsv.toFile()).inputMessages(result.messages())
            .parse(errorsOnly, MZTabErrorType.Level.Error);
        assertTrue(filtered.getErrorList().stream()
            .noneMatch(e -> e.getType() == FormatErrorType.JsonUnknownProperty));
    }

    private static MzTabJsonReader.Result read(JsonNode json) throws IOException {
        return read(MAPPER.writeValueAsString(json));
    }

    private static MzTabJsonReader.Result read(String json) throws IOException {
        return new MzTabJsonReader().read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    private static MZTabError single(MzTabJsonReader.Result result) {
        assertEquals(1, result.messages().size(), result.messages()::toString);
        return result.messages().get(0);
    }

    private static void rename(ObjectNode node, String from, String to) {
        JsonNode value = node.remove(from);
        assertNotNull(value, from);
        node.set(to, value);
    }

    private static int lineOf(String text, String needle) {
        List<String> lines = text.lines().toList();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(needle)) {
                return i + 1;
            }
        }
        throw new AssertionError(needle);
    }
}
