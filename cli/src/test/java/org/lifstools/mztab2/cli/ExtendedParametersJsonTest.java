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
package org.lifstools.mztab2.cli;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.Options;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.io.MzTabNonValidatingWriter;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.StudyVariable;
import org.lifstools.mztab2.test.utils.ClassPathFile;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import static org.junit.jupiter.api.Assertions.*;

/**
 * JSON round trip of the mzTab-M 2.1 extended parameters, study_variable
 * ms_run_refs and parameter-valued study variable names (#301), with the
 * HUPO-PSI all-features example without its protocol lines (#253).
 */
public class ExtendedParametersJsonTest {

    @TempDir
    Path tempDir;

    private static String allFeaturesWithoutProtocols() throws IOException {
        String resource = ClassPathFile.ALL_FEATURES_2_1.resourcePath();
        try (InputStream is = ExtendedParametersJsonTest.class.getResourceAsStream(resource)) {
            assertNotNull(is, resource);
            return new String(is.readAllBytes(), StandardCharsets.UTF_8).lines().
                filter(line -> !line.startsWith("MTD\tprotocol[")).
                filter(line -> !line.matches("MTD\tassay\\[\\d+\\]-protocol_refs\t.*")).
                collect(Collectors.joining("\n", "", "\n"));
        }
    }

    private MzTab parseWithoutMessages(Path file) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        MZTabErrorList errors = parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1000);
        assertTrue(errors.isEmpty(), errors.toString());
        return parser.getMZTabFile();
    }

    private MzTab parseWithoutMessages(String text) throws IOException {
        Path file = tempDir.resolve("all-features.mztab");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return parseWithoutMessages(file);
    }

    private static String withParameterNames(String text) {
        return text.
            replace("MTD\tstudy_variable_group[1]-datatype\txsd:integer", "MTD\tstudy_variable_group[1]-datatype\tParameter").
            replace("MTD\tstudy_variable[1]\tday 0", "MTD\tstudy_variable[1]\t[UO, UO:0000033, day, 0]").
            replace("MTD\tstudy_variable[2]\tday 1", "MTD\tstudy_variable[2]\t[UO, UO:0000033, day, 1]");
    }

    /**
     * The study variable written in full: under metadata.study_variable, or,
     * while study variable groups are written first (#298), under
     * study_variable_group[n].study_variable_refs.
     */
    private static JsonNode studyVariable(JsonNode metadata, int id) {
        for (JsonNode sv : metadata.get("study_variable")) {
            if (sv.isObject() && sv.get("id").asInt() == id) {
                return sv;
            }
        }
        for (JsonNode group : metadata.get("study_variable_group")) {
            for (JsonNode sv : group.get("study_variable_refs")) {
                if (sv.isObject() && sv.get("id").asInt() == id) {
                    return sv;
                }
            }
        }
        throw new AssertionError("study variable " + id + " not written in full: " + metadata);
    }

    @Test
    public void referencesAreWrittenAsIdsAndNestedParametersAsObjects() throws IOException {
        MzTab mzTab = parseWithoutMessages(allFeaturesWithoutProtocols());
        JsonNode metadata = MZTabCommandLine.createJsonMapper().valueToTree(mzTab).get("metadata");
        JsonNode sv = studyVariable(metadata, 1);
        assertTrue(sv.get("ms_run_refs").get(0).isInt(), sv.toString());
        assertEquals(1, sv.get("ms_run_refs").get(0).asInt());
        JsonNode runParameter = metadata.get("ms_run").get(0).get("parameters").get(0);
        assertEquals("instrument model", runParameter.get("name").asText());
        assertTrue(runParameter.get("value").isObject(), runParameter.toString());
        assertEquals("MS:1001911", runParameter.get("value").get("cv_accession").asText());
        JsonNode assayParameter = metadata.get("assay").get(0).get("parameters").get(0);
        assertTrue(assayParameter.get("value").isTextual(), assayParameter.toString());
        assertEquals("5 uL", assayParameter.get("value").asText());
        assertTrue(sv.get("name").isTextual(), sv.toString());
    }

    @Test
    public void theMetadataRoundTripsThroughJson() throws IOException {
        MzTab mzTab = parseWithoutMessages(withParameterNames(allFeaturesWithoutProtocols()));
        String json = MZTabCommandLine.createJsonMapper().writeValueAsString(mzTab);
        JsonNode name = studyVariable(MZTabCommandLine.createJsonMapper().readTree(json).
            get("metadata"), 1).get("name");
        assertTrue(name.isObject(), name.toString());
        assertEquals("UO:0000033", name.get("cv_accession").asText());
        MzTab read = MZTabCommandLine.createJsonMapper().readValue(json, MzTab.class);
        Metadata expected = mzTab.getMetadata();
        Metadata actual = read.getMetadata();
        assertEquals(expected.getMsRun(), actual.getMsRun());
        assertEquals(expected.getAssay(), actual.getAssay());
        assertEquals(expected.getStudyVariable(), actual.getStudyVariable());
        StudyVariable sv = actual.getStudyVariable().get(0);
        // ids resolve to the ms runs of the metadata
        assertSame(actual.getMsRun().get(0), sv.getMsRunRefs().get(0));
        assertEquals("0", sv.getNameParameter().getValue());

        // and back to mzTab
        Path written = tempDir.resolve("from-json.mztab");
        new MzTabNonValidatingWriter().write(written, read);
        MzTab reread = parseWithoutMessages(written);
        assertEquals(expected.getMsRun(), reread.getMetadata().getMsRun());
        assertEquals(expected.getAssay(), reread.getMetadata().getAssay());
        assertEquals(expected.getStudyVariable(), reread.getMetadata().getStudyVariable());
    }

    @Test
    public void theCommandLineConvertsTheJsonToMzTab() throws Exception {
        MzTab mzTab = parseWithoutMessages(allFeaturesWithoutProtocols());
        File json = tempDir.resolve("all-features.json").toFile();
        MZTabCommandLine.createJsonMapper().writeValue(json, mzTab);
        Options options = new Options();
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        String checkSemanticOpt = MZTabCommandLine.addCheckSemanticOption(options);
        CommandLine line = new DefaultParser().parse(options,
            new String[]{"-" + checkOpt, json.getAbsolutePath()});
        boolean errorsOrWarnings = MZTabCommandLine.handleValidation(line, checkOpt, System.out,
            MZTabErrorType.Level.Info, checkSemanticOpt, false, true);
        File converted = new File(json.getParentFile(), json.getName() + ".mztab");
        assertTrue(converted.isFile(), "JSON was not converted to mzTab");
        String content = Files.readString(converted.toPath(), StandardCharsets.UTF_8);
        assertTrue(content.contains("MTD\tstudy_variable[1]-ms_run_refs\tms_run[1]"), content);
        assertTrue(content.contains("MTD\tms_run[1]-parameters\t[MS, MS:1000031, instrument model, [MS, MS:1001911, Q Exactive, ]]"), content);
        assertFalse(errorsOrWarnings, "validation of the converted file reported messages");
    }
}
