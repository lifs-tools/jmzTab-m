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
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.ExtendedParameter;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.Protocol;
import org.lifstools.mztab2.test.utils.ClassPathFile;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import static org.junit.jupiter.api.Assertions.*;

/**
 * mzTab-M 2.1 protocols: protocol[n]-name, -type, -description, -parameters
 * and assay[n]-protocol_refs (#253), read from the HUPO-PSI all-features
 * example.
 */
public class ProtocolTest {

    private static final String ALL_FEATURES = ClassPathFile.ALL_FEATURES_2_1.resourcePath();

    @TempDir
    Path tempDir;

    private MzTabFileParser parser;

    static String allFeatures() throws IOException {
        try (InputStream is = ProtocolTest.class.getResourceAsStream(ALL_FEATURES)) {
            assertNotNull(is, ALL_FEATURES);
            return new String(is.readAllBytes(), StandardCharsets.UTF_8).lines().
                collect(Collectors.joining("\n", "", "\n"));
        }
    }

    private static String replaceLine(String text, String start, String replacement) {
        String[] lines = text.split("\n", -1);
        boolean found = false;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith(start)) {
                lines[i] = replacement;
                found = true;
            }
        }
        assertTrue(found, "no line starts with " + start);
        return String.join("\n", lines);
    }

    private static String insertBefore(String text, String start, String line) {
        int index = text.indexOf("\n" + start);
        assertTrue(index >= 0, "no line starts with " + start);
        return text.substring(0, index + 1) + line + "\n" + text.substring(index + 1);
    }

    private static String withoutLine(String text, String start) {
        return replaceLine(text, start, "").replace("\n\n", "\n");
    }

    private static void assertHasLine(String text, String line) {
        assertTrue(text.lines().anyMatch(line::equals), "no line '" + line + "' in\n" + text);
    }

    private MZTabErrorList parse(String text) throws IOException {
        Path file = tempDir.resolve("protocol.mztab");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        parser = new MzTabFileParser(file.toFile());
        return parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1000);
    }

    private static List<MZTabError> ofType(MZTabErrorList errors, MZTabErrorType type) {
        return errors.getErrorList().stream().
            filter(e -> e.getType() == type).
            collect(Collectors.toList());
    }

    private MzTab parseWithoutMessages(String text) throws IOException {
        MZTabErrorList errors = parse(text);
        assertTrue(errors.isEmpty(), errors.toString());
        assertNotNull(parser.getMZTabFile());
        return parser.getMZTabFile();
    }

    @Test
    void theAllFeaturesExampleIsReadWithoutMessages() throws IOException {
        Metadata metadata = parseWithoutMessages(allFeatures()).getMetadata();
        assertEquals(1, metadata.getProtocol().size());
        Protocol protocol = metadata.getProtocol().get(0);
        assertEquals(1, protocol.getId());
        assertEquals("extraction", protocol.getName());
        assertEquals("MSIO:0000141", protocol.getType().getCvAccession());
        assertEquals("metabolite extraction", protocol.getType().getName());
        assertTrue(protocol.getDescription().startsWith("Cells were extracted with cold methanol"));
        List<ExtendedParameter> parameters = protocol.getParameters();
        assertEquals(2, parameters.size(), parameters.toString());
        assertEquals("extraction solvent", parameters.get(0).getName());
        assertEquals("CHEBI:17790", parameters.get(0).getValueParameter().getCvAccession());
        assertEquals("extraction temperature", parameters.get(1).getName());
        assertEquals("-20 C", parameters.get(1).getValue());
        // the protocol is defined after the assays that refer to it; the
        // references are the protocol object of the metadata
        for (Assay assay : metadata.getAssay()) {
            assertEquals(1, assay.getProtocolRefs().size(), assay.toString());
            assertSame(protocol, assay.getProtocolRefs().get(0));
        }
    }

    @Test
    void protocolsDefinedBeforeTheirAssaysAreReferenced() throws IOException {
        String text = allFeatures();
        String protocolLines = text.lines().
            filter(line -> line.startsWith("MTD\tprotocol[")).
            collect(Collectors.joining("\n"));
        text = text.lines().
            filter(line -> !line.startsWith("MTD\tprotocol[")).
            collect(Collectors.joining("\n", "", "\n"));
        text = insertBefore(text, "MTD\tassay[1]\t", protocolLines);
        Metadata metadata = parseWithoutMessages(text).getMetadata();
        assertSame(metadata.getProtocol().get(0), metadata.getAssay().get(1).getProtocolRefs().get(0));
    }

    @Test
    void severalProtocolRefsWithSpacesAroundTheBarsAreRead() throws IOException {
        for (String refs : List.of("protocol[1]|protocol[2]", "protocol[1]| protocol[2]", "protocol[1] | protocol[2]")) {
            String text = replaceLine(allFeatures(), "MTD\tassay[1]-protocol_refs\t",
                "MTD\tassay[1]-protocol_refs\t" + refs);
            text = insertBefore(text, "MTD\tcustom[1]\t", "MTD\tprotocol[2]-name\tmeasurement\n"
                + "MTD\tprotocol[2]-type\t[CHMO, CHMO:0000470, mass spectrometry, ]");
            Metadata metadata = parseWithoutMessages(text).getMetadata();
            List<Protocol> protocolRefs = metadata.getAssay().get(0).getProtocolRefs();
            assertEquals(2, protocolRefs.size(), refs);
            assertSame(metadata.getProtocol().get(0), protocolRefs.get(0), refs);
            assertSame(metadata.getProtocol().get(1), protocolRefs.get(1), refs);
            assertNull(metadata.getProtocol().get(1).getDescription());
            assertTrue(metadata.getProtocol().get(1).getParameters().isEmpty());
        }
    }

    @Test
    void protocolParametersMayBeGivenOnSeveralLines() throws IOException {
        String text = replaceLine(allFeatures(), "MTD\tprotocol[1]-parameters\t",
            "MTD\tprotocol[1]-parameters\t[, , extraction solvent, [CHEBI, CHEBI:17790, methanol, ]]\n"
            + "MTD\tprotocol[1]-parameters\t[, , extraction temperature, -20 C]");
        List<ExtendedParameter> parameters = parseWithoutMessages(text).getMetadata().
            getProtocol().get(0).getParameters();
        assertEquals(2, parameters.size(), parameters.toString());
    }

    @Test
    void aReferenceToAnUndefinedProtocolIsAnError() throws IOException {
        String text = replaceLine(allFeatures(), "MTD\tassay[2]-protocol_refs\t",
            "MTD\tassay[2]-protocol_refs\tprotocol[1]|protocol[3]");
        MZTabErrorList errors = parse(text);
        List<MZTabError> notDefined = ofType(errors, LogicalErrorType.NotDefineInMetadata);
        assertEquals(1, notDefined.size(), errors.toString());
        assertTrue(notDefined.get(0).getMessage().contains("assay[2]-protocol_refs\tprotocol[3]"),
            notDefined.get(0).getMessage());
        assertEquals("assay[2]-protocol_refs", notDefined.get(0).getLocation().getMetadataKey());
    }

    @Test
    void aProtocolWithoutNameOrTypeIsAnError() throws IOException {
        MZTabErrorList errors = parse(withoutLine(allFeatures(), "MTD\tprotocol[1]-name\t"));
        List<MZTabError> notDefined = ofType(errors, LogicalErrorType.NotDefineInMetadata);
        assertEquals(1, notDefined.size(), errors.toString());
        assertTrue(notDefined.get(0).getMessage().contains("protocol[1]-name"), notDefined.get(0).getMessage());

        errors = parse(withoutLine(allFeatures(), "MTD\tprotocol[1]-type\t"));
        notDefined = ofType(errors, LogicalErrorType.NotDefineInMetadata);
        assertEquals(1, notDefined.size(), errors.toString());
        assertTrue(notDefined.get(0).getMessage().contains("protocol[1]-type"), notDefined.get(0).getMessage());
        // the assays still refer to the protocol
        assertTrue(ofType(errors, LogicalErrorType.NotDefineInMetadata).stream().
            noneMatch(e -> e.getMessage().contains("protocol_refs")), errors.toString());
    }

    @Test
    void aTypeThatIsNotAParameterIsAnError() throws IOException {
        MZTabErrorList errors = parse(replaceLine(allFeatures(), "MTD\tprotocol[1]-type\t",
            "MTD\tprotocol[1]-type\tmetabolite extraction"));
        assertEquals(1, ofType(errors, FormatErrorType.Param).size(), errors.toString());
        // reported as not a parameter, and as missing
        assertEquals(1, ofType(errors, LogicalErrorType.NotDefineInMetadata).size(), errors.toString());
    }

    @Test
    void malformedProtocolParametersAreAnError() throws IOException {
        MZTabErrorList errors = parse(replaceLine(allFeatures(), "MTD\tprotocol[1]-parameters\t",
            "MTD\tprotocol[1]-parameters\t[, , extraction solvent, [CHEBI, CHEBI:17790, methanol, ]"));
        assertEquals(1, ofType(errors, FormatErrorType.ParamList).size(), errors.toString());
    }

    @Test
    void malformedAndDuplicateProtocolRefsAreErrors() throws IOException {
        MZTabErrorList errors = parse(replaceLine(allFeatures(), "MTD\tassay[1]-protocol_refs\t",
            "MTD\tassay[1]-protocol_refs\tprotocol[1], protocol[2]"));
        assertEquals(1, ofType(errors, FormatErrorType.IndexedElement).size(), errors.toString());

        errors = parse(replaceLine(allFeatures(), "MTD\tassay[1]-protocol_refs\t",
            "MTD\tassay[1]-protocol_refs\tprotocol[1]|protocol[1]"));
        assertEquals(1, ofType(errors, LogicalErrorType.DuplicationID).size(), errors.toString());
    }

    @Test
    void keysThatTheSchemaDoesNotDefineAreNotRead() throws IOException {
        // used by some 2.1 examples (HUPO-PSI/mzTab-M#155), but not by the schema
        MZTabErrorList errors = parse(insertBefore(allFeatures(), "MTD\tcustom[1]\t",
            "MTD\tprotocol[1]\textraction"));
        assertEquals(1, ofType(errors, FormatErrorType.MTDDefineLabel).size(), errors.toString());
        // an unknown property is a warning, and the line is ignored (#92)
        for (String line : List.of(
            "MTD\tprotocol[1]-parameter[1]\t[, , extraction temperature, -20 C]",
            "MTD\tassay[1]-protocol_ref\tprotocol[1]")) {
            errors = parse(insertBefore(allFeatures(), "MTD\tcustom[1]\t", line));
            assertEquals(1, ofType(errors, FormatErrorType.MTDUnknownKey).size(), line + ": " + errors);
            assertFalse(errors.hasErrors(), line + ": " + errors);
        }
    }

    private void assertRoundTrip(MzTabWriter<?> writer) throws IOException {
        MzTab read = parseWithoutMessages(allFeatures());
        Path written = tempDir.resolve("written.mztab");
        Optional<?> messages = writer.write(written, read);
        if (messages.isPresent()) {
            assertTrue(((List<?>) messages.get()).isEmpty(), messages.get().toString());
        }
        String text = Files.readString(written, StandardCharsets.UTF_8);
        assertHasLine(text, "MTD\tprotocol[1]-name\textraction");
        assertHasLine(text, "MTD\tprotocol[1]-type\t[MSIO, MSIO:0000141, metabolite extraction, ]");
        assertHasLine(text, "MTD\tprotocol[1]-parameters\t[, , extraction solvent, [CHEBI, CHEBI:17790, methanol, ]]|[, , extraction temperature, -20 C]");
        assertHasLine(text, "MTD\tassay[1]-protocol_refs\tprotocol[1]");
        assertHasLine(text, "MTD\tassay[2]-protocol_refs\tprotocol[1]");
        // protocols are written after the samples, as in the schema
        List<String> lines = text.lines().collect(Collectors.toList());
        int firstProtocol = lines.indexOf("MTD\tprotocol[1]-name\textraction");
        int firstAssay = lines.indexOf("MTD\tassay[1]\tassay 1");
        assertTrue(firstProtocol < firstAssay, text);
        MzTab reread = parseWithoutMessages(text);
        assertEquals(read.getMetadata(), reread.getMetadata());
        assertSame(reread.getMetadata().getProtocol().get(0),
            reread.getMetadata().getAssay().get(0).getProtocolRefs().get(0));
    }

    @Test
    void theAllFeaturesExampleRoundTripsThroughTheNonValidatingWriter() throws IOException {
        assertRoundTrip(new MzTabNonValidatingWriter());
    }

    @Test
    void theAllFeaturesExampleRoundTripsThroughTheValidatingWriter() throws IOException {
        assertRoundTrip(new MzTabValidatingWriter());
    }
}
