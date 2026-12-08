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
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import org.lifstools.mztab2.model.SpectraRef;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Values that the specification allows, but the validator rejected (#263): a
 * {@code spectra_ref} that names only the ms_run, and the location
 * {@code null} of an ms_run whose location is unknown.
 */
public class SpecAllowedValuesTest {

    private static final String BASE_FILE = "/metabolomics/lipidomics-example.mzTab";
    private static final String FIRST_SPECTRA_REF = "ms_run[1]:controllerType=0 controllerNumber=1 scan=731";
    private static final String LOCATION_LINE = "MTD\tms_run[1]-location\tfile:///C:/data/QEx-1273-prm-sp1.mzML";

    @TempDir
    Path tempDir;

    private MzTabFileParser parser;

    private static String base() throws IOException {
        try (InputStream is = SpecAllowedValuesTest.class.getResourceAsStream(BASE_FILE)) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private MZTabErrorList parse(UnaryOperator<String> change) throws IOException {
        String text = base();
        String changed = change.apply(text);
        assertTrue(!changed.equals(text), "the change must apply to " + BASE_FILE);
        Path file = tempDir.resolve("variant.mzTab");
        Files.writeString(file, changed, StandardCharsets.UTF_8);
        parser = new MzTabFileParser(file.toFile());
        return parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1000);
    }

    private static List<MZTabError> ofType(MZTabErrorList errors, MZTabErrorType type) {
        return errors.getErrorList().stream().
            filter(e -> e.getType() == type).
            collect(Collectors.toList());
    }

    private static String write(MzTab mzTab) throws IOException {
        StringWriter writer = new StringWriter();
        new MzTabNonValidatingWriter().writeMzTab(mzTab, writer);
        return writer.toString();
    }

    @Test
    void aSpectraRefWithTheMsRunOnlyIsValid() throws IOException {
        MZTabErrorList errors = parse(t -> t.replaceFirst(
            java.util.regex.Pattern.quote(FIRST_SPECTRA_REF), "ms_run[1]"));
        assertTrue(ofType(errors, FormatErrorType.SpectraRef).isEmpty(), errors.toString());
        assertTrue(ofType(errors, LogicalErrorType.SpectraIdFormatNotValid).isEmpty(), errors.toString());
        assertTrue(!errors.hasErrors(), errors.toString());
        SmallMoleculeEvidence sme = parser.getMZTabFile().getSmallMoleculeEvidence().get(0);
        assertEquals(1, sme.getSpectraRef().size());
        SpectraRef ref = sme.getSpectraRef().get(0);
        assertEquals(1, ref.getMsRun().getId());
        assertNull(ref.getReference());
    }

    @Test
    void aSpectraRefWithTheMsRunOnlyIsWrittenAsIs() throws IOException {
        parse(t -> t.replaceFirst(java.util.regex.Pattern.quote(FIRST_SPECTRA_REF),
            "ms_run[1]|" + FIRST_SPECTRA_REF));
        String written = write(parser.getMZTabFile());
        assertTrue(written.contains("\tms_run[1]|" + FIRST_SPECTRA_REF + "\t"), written);
    }

    @Test
    void anMsRunFollowedByOtherCharactersIsStillInvalid() throws IOException {
        MZTabErrorList errors = parse(t -> t.replaceFirst(
            java.util.regex.Pattern.quote(FIRST_SPECTRA_REF), "ms_run[1]scan=731"));
        assertEquals(1, ofType(errors, FormatErrorType.SpectraRef).size(), errors.toString());
    }

    @Test
    void anUnknownLocationIsNull() throws IOException {
        MZTabErrorList errors = parse(t -> t.replace(LOCATION_LINE, "MTD\tms_run[1]-location\tnull"));
        List<MZTabError> notDefined = ofType(errors, LogicalErrorType.NotDefineInMetadata).stream().
            filter(e -> e.getMessage().contains("ms_run[1]-location")).
            collect(Collectors.toList());
        assertTrue(notDefined.isEmpty(), errors.toString());
        List<MZTabError> notNull = ofType(errors, LogicalErrorType.NotNULL).stream().
            filter(e -> e.getMessage().contains("ms_run[1]-location")).
            collect(Collectors.toList());
        assertTrue(notNull.isEmpty(), errors.toString());
        assertTrue(!errors.hasErrors(), errors.toString());
        MzTab mzTab = parser.getMZTabFile();
        assertNotNull(mzTab);
        assertNull(mzTab.getMetadata().getMsRun().get(0).getLocation());
        String written = write(mzTab);
        assertTrue(java.util.regex.Pattern.compile("(?m)^MTD\tms_run\\[1\\]-location\tnull\r?$").
            matcher(written).find(), written);
    }

    @Test
    void aMissingLocationIsStillAnError() throws IOException {
        MZTabErrorList errors = parse(t -> t.replaceFirst("(?m)^MTD\tms_run\\[1\\]-location\t[^\n]*\n", ""));
        List<MZTabError> notDefined = ofType(errors, LogicalErrorType.NotDefineInMetadata).stream().
            filter(e -> e.getMessage().contains("ms_run[1]-location")).
            collect(Collectors.toList());
        assertEquals(1, notDefined.size(), errors.toString());
    }
}
