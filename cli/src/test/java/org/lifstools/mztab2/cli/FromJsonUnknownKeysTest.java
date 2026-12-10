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
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.Options;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * {@code --fromJson} reports the keys it ignored as Warn-1047 with their JSON
 * path, with the messages of the validation (#284).
 */
public class FromJsonUnknownKeysTest {

    private static final String JSON = "/json/minimal-m-2.0-jmztabm-1.0.6.json";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path tempDir;

    @Test
    void aFileWithKnownKeysHasNoWarn1047() throws Exception {
        ObjectNode json = example();
        for (JsonNode studyVariable : json.get("metadata").get("study_variable")) {
            ((ObjectNode) studyVariable).remove("factors");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        validateFromJson(write(json), out);
        assertFalse(out.toString(StandardCharsets.UTF_8).contains("Warn-1047"), out::toString);
    }

    /** mzTab-M 2.1 removed the factors of a study variable; in TSV they become groups. */
    @Test
    void theFactorsOfA20FileAreReportedAsIgnored() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        validateFromJson(write(example()), out);
        String printed = out.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("[Warn-1047] $.metadata.study_variable[0].factors: The key \"factors\""),
            printed);
    }

    @Test
    void unknownKeysAreWarningsWithTheirPath() throws Exception {
        ObjectNode json = example();
        json.set("small_molecule_feature", json.remove("smallMoleculeFeature"));
        ((ObjectNode) json.get("metadata")).put("colunit_small_molecule", "x");
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        assertTrue(validateFromJson(write(json), out));
        String printed = out.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("[Warn-1047] $.small_molecule_feature: The key \"small_molecule_feature\""),
            printed);
        assertTrue(printed.contains("Did you mean \"smallMoleculeFeature\"?"), printed);
        assertTrue(printed.contains("[Warn-1047] $.metadata.colunit_small_molecule: "), printed);
        assertTrue(printed.contains("Did you mean \"colunit-small_molecule\"?"), printed);
    }

    private ObjectNode example() throws Exception {
        try (InputStream in = getClass().getResourceAsStream(JSON)) {
            assertNotNull(in, JSON);
            return (ObjectNode) MAPPER.readTree(in);
        }
    }

    private File write(ObjectNode json) throws Exception {
        File file = tempDir.resolve("input.json").toFile();
        MAPPER.writeValue(file, json);
        return file;
    }

    private static boolean validateFromJson(File json, ByteArrayOutputStream out) throws Exception {
        Options options = new Options();
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        String checkSemanticOpt = MZTabCommandLine.addCheckSemanticOption(options);
        CommandLine line = new DefaultParser().parse(options,
            new String[]{"-" + checkOpt, json.getAbsolutePath()});
        return MZTabCommandLine.handleValidation(line, checkOpt,
            new PrintStream(out, true, StandardCharsets.UTF_8), MZTabErrorType.Level.Info,
            checkSemanticOpt, false, true);
    }
}
