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
import java.util.Set;
import java.util.stream.Collectors;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * A value of mzTab-M JSON whose type the model does not take is reported as
 * Error-1048 with its JSON path, read as null, and reading goes on, so that
 * all of them are reported in one run (#285).
 */
public class JsonTypeMismatchTest {

    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private static final String POLARITY = "[MS, MS:1000130, positive scan, ]";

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

    private ObjectNode metadata() {
        return (ObjectNode) example.get("metadata");
    }

    private ObjectNode msRun() {
        return (ObjectNode) metadata().get("ms_run").get(0);
    }

    private ObjectNode feature() {
        return (ObjectNode) example.get("smallMoleculeFeature").get(0);
    }

    private MzTabJsonReader.Result read() throws IOException {
        byte[] json = MAPPER.writeValueAsBytes(example);
        return new MzTabJsonReader().read(new ByteArrayInputStream(json));
    }

    private static List<MZTabError> mismatches(MzTabJsonReader.Result result) {
        return result.messages().stream()
            .filter(m -> m.getType() == FormatErrorType.JsonTypeMismatch)
            .collect(Collectors.toList());
    }

    private static MZTabError only(MzTabJsonReader.Result result) {
        List<MZTabError> m = mismatches(result);
        assertEquals(1, m.size(), result.messages()::toString);
        return m.get(0);
    }

    private static String path(MZTabError e) {
        return e.getLocation().getElementPath();
    }

    @Test
    void aStringWhereAListOfParametersIsExpected() throws IOException {
        // the MetaboScape case of the issue
        msRun().put("scan_polarity", POLARITY);
        MzTabJsonReader.Result result = read();

        MZTabError e = only(result);
        assertEquals(MZTabErrorType.Level.Error, e.getType().getLevel());
        assertEquals(1048, e.getType().getCode());
        assertEquals("$.metadata.ms_run[0].scan_polarity", path(e));
        String message = e.getMessage();
        assertTrue(message.startsWith("Expected a list of Parameter objects, found the string \"" + POLARITY + "\" (line "),
            message);
        assertTrue(message.endsWith("of the JSON input); the value was ignored."), message);
        // the rest is read
        assertNotNull(result.mzTab());
        assertNull(result.mzTab().getMetadata().getMsRun().get(0).getScanPolarity());
        assertNotNull(result.mzTab().getMetadata().getMsRun().get(0).getLocation());
    }

    @Test
    void aStringInAListOfParameters() throws IOException {
        msRun().putArray("scan_polarity").add(POLARITY);
        MZTabError e = only(read());
        assertEquals("$.metadata.ms_run[0].scan_polarity[0]", path(e));
        assertTrue(e.getMessage().startsWith("Expected a Parameter object, found the string"), e.getMessage());
    }

    @Test
    void aStringWhereANumberIsExpected() throws IOException {
        feature().put("exp_mass_to_charge", "about 700");
        MZTabError e = only(read());
        assertEquals("$.smallMoleculeFeature[0].exp_mass_to_charge", path(e));
        assertTrue(e.getMessage().startsWith("Expected a number, found the string \"about 700\""), e.getMessage());
    }

    @Test
    void aValueThatIsNotOneOfTheEnum() throws IOException {
        feature().put("prefix", "SFX");
        MZTabError e = only(read());
        assertEquals("$.smallMoleculeFeature[0].prefix", path(e));
        assertTrue(e.getMessage().startsWith("Expected one of \"SMF\", found the string \"SFX\""), e.getMessage());
    }

    @Test
    void anObjectWhereAStringIsExpectedIsSkippedWhole() throws IOException {
        String description = metadata().get("description").asText();
        // "title" comes before "description" in the written metadata
        metadata().putObject("title").put("text", "a title").putArray("parts").add(1).add(2);
        MzTabJsonReader.Result result = read();
        MZTabError e = only(result);
        assertEquals("$.metadata.title", path(e));
        assertTrue(e.getMessage().startsWith("Expected a string, found an object"), e.getMessage());
        // the keys inside the object are not taken for keys of the metadata
        assertTrue(result.messages().stream().noneMatch(m -> m.getType() == FormatErrorType.JsonUnknownProperty),
            result.messages()::toString);
        assertEquals(description, result.mzTab().getMetadata().getDescription());
    }

    @Test
    void everyMismatchIsReportedInOneRun() throws IOException {
        msRun().put("scan_polarity", POLARITY);
        feature().put("exp_mass_to_charge", "about 700");
        feature().put("prefix", "SFX");
        List<String> paths = mismatches(read()).stream().map(JsonTypeMismatchTest::path).toList();
        assertEquals(3, paths.size(), paths::toString);
        assertEquals(Set.of("$.metadata.ms_run[0].scan_polarity",
            "$.smallMoleculeFeature[0].prefix", "$.smallMoleculeFeature[0].exp_mass_to_charge"),
            Set.copyOf(paths));
    }

    @Test
    void aReferenceOfTheWrongTypeStopsReadingWithJacksonsErrorNotANullPointerException() {
        // references are ids; Jackson can not go on without them
        ((ObjectNode) metadata().get("assay").get(0)).putArray("ms_run_ref").add("ms_run[1]");
        IOException ex = assertThrows(IOException.class, this::read);
        assertFalse(ex.getCause() instanceof NullPointerException, ex::toString);
        assertTrue(ex.getMessage().contains("ms_run_ref"), ex.getMessage());
    }

    @Test
    void anIdOfTheWrongTypeStopsReadingWithJacksonsErrorNotANullPointerException() {
        msRun().put("id", "one");
        IOException ex = assertThrows(IOException.class, this::read);
        assertFalse(ex.getCause() instanceof NullPointerException, ex::toString);
    }

    @Test
    void aLongValueIsShortened() throws IOException {
        feature().put("exp_mass_to_charge", "x".repeat(500));
        String message = only(read()).getMessage();
        assertTrue(message.contains("\"" + "x".repeat(79) + "…\""), message);
        assertFalse(message.contains("x".repeat(80)), message);
    }

    @Test
    void theModelWithMismatchesIsWrittenAndTheMessagesAreReportedFirst() throws IOException {
        msRun().putArray("scan_polarity").add(POLARITY);
        feature().put("exp_mass_to_charge", "about 700");
        MzTabJsonReader.Result result = read();
        MzTab mzTab = result.mzTab();
        Path tsv = tempDir.resolve("from-json.mztab");
        new MzTabNonValidatingWriter().write(tsv, mzTab);

        MzTabFileParser parser = new MzTabFileParser(tsv.toFile()).inputMessages(result.messages());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MZTabErrorList errors = parser.parse(out, MZTabErrorType.Level.Info);
        List<MZTabError> all = errors.getErrorList();
        assertTrue(all.size() >= 2, all::toString);
        assertEquals(FormatErrorType.JsonTypeMismatch, all.get(0).getType(), all::toString);
        assertEquals(FormatErrorType.JsonTypeMismatch, all.get(1).getType(), all::toString);
        assertTrue(errors.hasErrors());
        // as the CLI prints them
        String printed = out.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("[Error-1048] $.metadata.ms_run[0].scan_polarity[0]: Expected a Parameter object"),
            printed);
        assertFalse(printed.contains(": null"), printed);
        assertTrue(new String(Files.readAllBytes(tsv), StandardCharsets.UTF_8).contains("MTD\tms_run[1]-location"));
    }
}
