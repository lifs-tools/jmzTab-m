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
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.ExtendedParameter;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.StudyVariable;
import org.lifstools.mztab2.test.utils.ClassPathFile;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import static org.junit.jupiter.api.Assertions.*;

/**
 * mzTab-M 2.1 extended parameters: assay[n]-parameters, ms_run[n]-parameters,
 * study_variable[n]-ms_run_refs and parameter-valued study variable names
 * (#301), read from the HUPO-PSI all-features example without its protocol
 * lines (#253).
 */
public class ExtendedParametersTest {

    private static final String ALL_FEATURES = ClassPathFile.ALL_FEATURES_2_1.resourcePath();

    @TempDir
    Path tempDir;

    private MzTabFileParser parser;

    /** The all-features example without the protocol[n] and assay[n]-protocol_refs lines. */
    static String allFeaturesWithoutProtocols() throws IOException {
        String text;
        try (InputStream is = ExtendedParametersTest.class.getResourceAsStream(ALL_FEATURES)) {
            assertNotNull(is, ALL_FEATURES);
            text = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        return text.lines().
            filter(line -> !line.startsWith("MTD\tprotocol[")).
            filter(line -> !line.matches("MTD\tassay\\[\\d+\\]-protocol_refs\t.*")).
            collect(Collectors.joining("\n", "", "\n"));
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

    private MZTabErrorList parse(String text) throws IOException {
        Path file = tempDir.resolve("extended-parameters.mztab");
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

    private static void assertInstrumentModel(List<ExtendedParameter> parameters) {
        assertNotNull(parameters);
        assertEquals(1, parameters.size(), parameters.toString());
        ExtendedParameter p = parameters.get(0);
        assertEquals("MS:1000031", p.getCvAccession());
        assertEquals("instrument model", p.getName());
        assertNull(p.getValue());
        assertEquals("MS:1001911", p.getValueParameter().getCvAccession());
        assertEquals("Q Exactive", p.getValueParameter().getName());
    }

    @Test
    void theAllFeaturesExampleWithoutProtocolsIsReadWithoutMessages() throws IOException {
        Metadata metadata = parseWithoutMessages(allFeaturesWithoutProtocols()).getMetadata();
        MsRun run1 = metadata.getMsRun().get(0);
        MsRun run2 = metadata.getMsRun().get(1);
        assertInstrumentModel(run1.getParameters());
        assertInstrumentModel(run2.getParameters());
        Assay assay1 = metadata.getAssay().get(0);
        assertEquals(1, assay1.getParameters().size());
        assertEquals("injection volume", assay1.getParameters().get(0).getName());
        assertEquals("5 uL", assay1.getParameters().get(0).getValue());
        assertNull(assay1.getParameters().get(0).getValueParameter());
        StudyVariable sv1 = metadata.getStudyVariable().get(0);
        StudyVariable sv2 = metadata.getStudyVariable().get(1);
        assertEquals(1, sv1.getMsRunRefs().size());
        // the references are the ms_run objects of the metadata
        assertSame(run1, sv1.getMsRunRefs().get(0));
        assertSame(run2, sv2.getMsRunRefs().get(0));
        assertNull(sv1.getNameParameter());
        assertEquals("day 0", sv1.getName());
    }

    @Test
    void theIndexedKeysOfTheSchemaExamplesAreRead() throws IOException {
        String text = allFeaturesWithoutProtocols();
        text = replaceLine(text, "MTD\tms_run[1]-parameters\t",
            "MTD\tms_run[1]-parameter[1]\t[MS, MS:1000031, instrument model, [MS, MS:1001911, Q Exactive, ]]\n"
            + "MTD\tms_run[1]-parameter[2]\t[, , column temperature, 40 C]");
        text = replaceLine(text, "MTD\tassay[1]-parameters\t",
            "MTD\tassay[1]-parameter[1]\t[, , injection volume, 5 uL]");
        text = replaceLine(text, "MTD\tstudy_variable[1]-ms_run_refs\t",
            "MTD\tstudy_variable[1]-ms_run_ref\tms_run[1]| ms_run[2]");
        Metadata metadata = parseWithoutMessages(text).getMetadata();
        List<ExtendedParameter> runParameters = metadata.getMsRun().get(0).getParameters();
        assertEquals(2, runParameters.size());
        assertInstrumentModel(runParameters.subList(0, 1));
        assertEquals("40 C", runParameters.get(1).getValue());
        assertEquals("5 uL", metadata.getAssay().get(0).getParameters().get(0).getValue());
        assertEquals(metadata.getMsRun(), metadata.getStudyVariable().get(0).getMsRunRefs());
    }

    @Test
    void severalBarSeparatedParametersWithSpacesAreRead() throws IOException {
        String text = replaceLine(allFeaturesWithoutProtocols(), "MTD\tassay[2]-parameters\t",
            "MTD\tassay[2]-parameters\t[, , injection volume, 5 uL] | [, , \"solvent, cold\", [CHEBI, CHEBI:17790, methanol, ]]");
        text = replaceLine(text, "MTD\tstudy_variable[2]-ms_run_refs\t",
            "MTD\tstudy_variable[2]-ms_run_refs\tms_run[2] | ms_run[1]");
        Metadata metadata = parseWithoutMessages(text).getMetadata();
        List<ExtendedParameter> parameters = metadata.getAssay().get(1).getParameters();
        assertEquals(2, parameters.size());
        assertEquals("solvent, cold", parameters.get(1).getName());
        assertEquals("methanol", parameters.get(1).getValueParameter().getName());
        List<MsRun> refs = metadata.getStudyVariable().get(1).getMsRunRefs();
        assertSame(metadata.getMsRun().get(1), refs.get(0));
        assertSame(metadata.getMsRun().get(0), refs.get(1));
    }

    @Test
    void msRunRefsMayComeBeforeTheMsRuns() throws IOException {
        String text = allFeaturesWithoutProtocols();
        String svRefs = "MTD\tstudy_variable[1]-ms_run_refs\tms_run[1]";
        text = text.replace(svRefs + "\n", "");
        text = text.replace("MTD\tms_run[1]-location", svRefs + "\nMTD\tms_run[1]-location");
        Metadata metadata = parseWithoutMessages(text).getMetadata();
        assertSame(metadata.getMsRun().get(0), metadata.getStudyVariable().get(0).getMsRunRefs().get(0));
    }

    @Test
    void anUndefinedMsRunRefIsReported() throws IOException {
        MZTabErrorList errors = parse(replaceLine(allFeaturesWithoutProtocols(),
            "MTD\tstudy_variable[1]-ms_run_refs\t", "MTD\tstudy_variable[1]-ms_run_refs\tms_run[1]|ms_run[3]"));
        List<MZTabError> undefined = ofType(errors, LogicalErrorType.NotDefineInMetadata);
        assertEquals(1, undefined.size(), errors.toString());
        assertTrue(undefined.get(0).getMessage().contains("study_variable[1]-ms_run_refs"), undefined.toString());
        assertTrue(undefined.get(0).getMessage().contains("ms_run[3]"), undefined.toString());
        assertEquals(1, errors.size(), errors.toString());
    }

    @Test
    void aMalformedMsRunRefIsReported() throws IOException {
        MZTabErrorList errors = parse(replaceLine(allFeaturesWithoutProtocols(),
            "MTD\tstudy_variable[1]-ms_run_refs\t", "MTD\tstudy_variable[1]-ms_run_refs\tassay[1]"));
        assertEquals(1, ofType(errors, FormatErrorType.IndexedElement).size(), errors.toString());
    }

    @Test
    void aDuplicateMsRunRefIsReported() throws IOException {
        MZTabErrorList errors = parse(replaceLine(allFeaturesWithoutProtocols(),
            "MTD\tstudy_variable[1]-ms_run_refs\t", "MTD\tstudy_variable[1]-ms_run_refs\tms_run[1]|ms_run[1]"));
        assertEquals(1, ofType(errors, LogicalErrorType.DuplicationID).size(), errors.toString());
    }

    @Test
    void malformedParametersAreReported() throws IOException {
        String text = replaceLine(allFeaturesWithoutProtocols(), "MTD\tms_run[1]-parameters\t",
            "MTD\tms_run[1]-parameters\t[MS, MS:1000031, instrument model, [MS, MS:1001911, Q Exactive]]");
        text = replaceLine(text, "MTD\tassay[1]-parameters\t",
            "MTD\tassay[1]-parameters\tinjection volume 5 uL");
        MZTabErrorList errors = parse(text);
        List<MZTabError> malformed = ofType(errors, FormatErrorType.ParamList);
        assertEquals(2, malformed.size(), errors.toString());
        assertEquals(2, errors.size(), errors.toString());
    }

    private static String withParameterDatatype(String sv1Name, String sv2Name) throws IOException {
        String text = replaceLine(allFeaturesWithoutProtocols(), "MTD\tstudy_variable_group[1]-datatype\t",
            "MTD\tstudy_variable_group[1]-datatype\tParameter");
        text = replaceLine(text, "MTD\tstudy_variable[1]\t", "MTD\tstudy_variable[1]\t" + sv1Name);
        return replaceLine(text, "MTD\tstudy_variable[2]\t", "MTD\tstudy_variable[2]\t" + sv2Name);
    }

    @Test
    void studyVariableNamesOfAParameterGroupAreParameters() throws IOException {
        Metadata metadata = parseWithoutMessages(withParameterDatatype(
            "[UO, UO:0000033, day, 0]", "[,,day 1,]")).getMetadata();
        Parameter name1 = metadata.getStudyVariable().get(0).getNameParameter();
        assertNotNull(name1);
        assertEquals("UO:0000033", name1.getCvAccession());
        assertEquals("0", name1.getValue());
        Parameter name2 = metadata.getStudyVariable().get(1).getNameParameter();
        assertEquals("day 1", name2.getName());
        assertEquals("[, , day 1, ]", metadata.getStudyVariable().get(1).getName());
    }

    @Test
    void aStudyVariableNameOfAParameterGroupThatIsNoParameterIsReported() throws IOException {
        MZTabErrorList errors = parse(withParameterDatatype("[UO, UO:0000033, day, 0]", "day 1"));
        List<MZTabError> notParameter = ofType(errors, LogicalErrorType.StudyVariableNameNotParameter);
        assertEquals(1, notParameter.size(), errors.toString());
        assertEquals(MZTabErrorType.Level.Error, notParameter.get(0).getType().getLevel());
        String message = notParameter.get(0).getMessage();
        assertTrue(message.contains("study_variable[2]"), message);
        assertTrue(message.contains("day 1"), message);
        assertTrue(message.contains("study_variable_group[1]"), message);
        assertEquals("study_variable[2]", notParameter.get(0).getLocation().getMetadataKey());
        assertEquals(1, errors.size(), errors.toString());
    }

    private static void assertHasLine(String text, String line) {
        assertTrue(text.lines().anyMatch(line::equals), "no line '" + line + "' in\n" + text);
    }

    private void assertRoundTrip(MzTabWriter<?> writer, UnaryOperator<String> variant) throws IOException {
        MzTab read = parseWithoutMessages(variant.apply(allFeaturesWithoutProtocols()));
        Path written = tempDir.resolve("written.mztab");
        Optional<?> messages = writer.write(written, read);
        if (messages.isPresent()) {
            assertTrue(((List<?>) messages.get()).isEmpty(), messages.get().toString());
        }
        String text = Files.readString(written, StandardCharsets.UTF_8);
        assertHasLine(text, "MTD\tms_run[1]-parameters\t[MS, MS:1000031, instrument model, [MS, MS:1001911, Q Exactive, ]]");
        assertHasLine(text, "MTD\tassay[1]-parameters\t[, , injection volume, 5 uL]");
        assertHasLine(text, "MTD\tstudy_variable[1]-ms_run_refs\tms_run[1]");
        assertFalse(text.contains("-parameter["), text);
        assertFalse(text.contains("study_variable[1]-ms_run_ref\t"), text);
        MzTab reread = parseWithoutMessages(text);
        Metadata expected = read.getMetadata();
        Metadata actual = reread.getMetadata();
        assertEquals(expected.getMsRun(), actual.getMsRun());
        assertEquals(expected.getAssay(), actual.getAssay());
        assertEquals(expected.getStudyVariable(), actual.getStudyVariable());
        assertEquals(expected.getStudyVariableGroup(), actual.getStudyVariableGroup());
    }

    @Test
    void theExtendedParametersRoundTripThroughTheNonValidatingWriter() throws IOException {
        assertRoundTrip(new MzTabNonValidatingWriter(), UnaryOperator.identity());
    }

    @Test
    void theExtendedParametersRoundTripThroughTheValidatingWriter() throws IOException {
        assertRoundTrip(new MzTabValidatingWriter(), UnaryOperator.identity());
    }

    @Test
    void indexedKeysAreWrittenAsBarSeparatedLists() throws IOException {
        assertRoundTrip(new MzTabNonValidatingWriter(), text -> {
            text = replaceLine(text, "MTD\tms_run[1]-parameters\t",
                "MTD\tms_run[1]-parameter[1]\t[MS, MS:1000031, instrument model, [MS, MS:1001911, Q Exactive, ]]");
            return replaceLine(text, "MTD\tstudy_variable[1]-ms_run_refs\t",
                "MTD\tstudy_variable[1]-ms_run_ref\tms_run[1]");
        });
    }

    @Test
    void parameterStudyVariableNamesRoundTrip() throws IOException {
        MzTab read = parseWithoutMessages(withParameterDatatype("[UO, UO:0000033, day, 0]", "[,,\"day, one\",]"));
        Path written = tempDir.resolve("written.mztab");
        new MzTabNonValidatingWriter().write(written, read);
        String text = Files.readString(written, StandardCharsets.UTF_8);
        assertHasLine(text, "MTD\tstudy_variable[1]\t[UO, UO:0000033, day, 0]");
        assertHasLine(text, "MTD\tstudy_variable[2]\t[, , \"day, one\", ]");
        MzTab reread = parseWithoutMessages(text);
        assertEquals(read.getMetadata().getStudyVariable(), reread.getMetadata().getStudyVariable());
        assertEquals("day, one", reread.getMetadata().getStudyVariable().get(1).getNameParameter().getName());
    }
}
