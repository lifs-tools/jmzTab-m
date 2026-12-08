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
import java.nio.file.StandardCopyOption;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.Options;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.io.MzTabNonValidatingWriter;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.test.utils.ClassPathFile;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import static org.junit.jupiter.api.Assertions.*;

/**
 * JSON round trip of the HUPO-PSI all-features example with its mzTab-M 2.1
 * protocols (#253).
 */
public class ProtocolJsonTest {

    @TempDir
    Path tempDir;

    private static MzTab parseWithoutMessages(File file) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(file);
        MZTabErrorList errors = parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1000);
        assertTrue(errors.isEmpty(), errors.toString());
        return parser.getMZTabFile();
    }

    private MzTab allFeatures() throws Exception {
        String resource = ClassPathFile.ALL_FEATURES_2_1.resourcePath();
        Path file = tempDir.resolve("all-features.mztab");
        try (InputStream is = ProtocolJsonTest.class.getResourceAsStream(resource)) {
            assertNotNull(is, resource);
            Files.copy(is, file, StandardCopyOption.REPLACE_EXISTING);
        }
        return parseWithoutMessages(file.toFile());
    }

    @Test
    public void protocolRefsAreWrittenAsIds() throws Exception {
        JsonNode metadata = MZTabCommandLine.createJsonMapper().valueToTree(allFeatures()).get("metadata");
        JsonNode protocol = metadata.get("protocol").get(0);
        assertEquals("extraction", protocol.get("name").asText());
        assertEquals("MSIO:0000141", protocol.get("type").get("cv_accession").asText());
        assertTrue(protocol.get("parameters").get(0).get("value").isObject(), protocol.toString());
        for (JsonNode assay : metadata.get("assay")) {
            JsonNode refs = assay.get("protocol_refs");
            assertEquals(1, refs.size(), assay.toString());
            assertTrue(refs.get(0).isInt(), assay.toString());
            assertEquals(1, refs.get(0).asInt());
        }
    }

    @Test
    public void theAllFeaturesExampleRoundTripsThroughJson() throws Exception {
        MzTab mzTab = allFeatures();
        String json = MZTabCommandLine.createJsonMapper().writeValueAsString(mzTab);
        MzTab read = MZTabCommandLine.createJsonMapper().readValue(json, MzTab.class);
        Metadata expected = mzTab.getMetadata();
        Metadata actual = read.getMetadata();
        assertEquals(expected.getProtocol(), actual.getProtocol());
        assertEquals(expected.getAssay(), actual.getAssay());
        assertSame(actual.getProtocol().get(0), actual.getAssay().get(1).getProtocolRefs().get(0));

        // and back to mzTab
        Path written = tempDir.resolve("from-json.mztab");
        new MzTabNonValidatingWriter().write(written, read);
        Metadata reread = parseWithoutMessages(written.toFile()).getMetadata();
        assertEquals(expected.getProtocol(), reread.getProtocol());
        assertEquals(expected.getAssay(), reread.getAssay());
    }

    @Test
    public void theCommandLineConvertsTheJsonToMzTab() throws Exception {
        File json = tempDir.resolve("all-features.json").toFile();
        MZTabCommandLine.createJsonMapper().writeValue(json, allFeatures());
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
        assertTrue(content.contains("MTD\tprotocol[1]-name\textraction"), content);
        assertTrue(content.contains("MTD\tassay[2]-protocol_refs\tprotocol[1]"), content);
        assertFalse(errorsOrWarnings, "validation of the converted file reported messages");
    }
}
