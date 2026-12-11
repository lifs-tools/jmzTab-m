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
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.lifstools.mztab2.io.FixtureEdits.*;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The mzTab-M 2.1 field reference gives references to metadata elements the
 * type Integer or Integer List, while its examples use the element form, e.g.
 * instrument[1]. A bare number n is read as element[n] with Warn-1050; before,
 * it was Error-1002 and ended the validation (#404).
 */
class BareIndexReferenceTest {

    @TempDir
    Path tempDir;

    @ParameterizedTest
    @CsvSource({
        "ms_run[1]-instrument_ref, instrument[1], 1",
        "assay[1]-sample_ref, sample[1], 1",
        "assay[1]-ms_run_ref, ms_run[1], 1",
        "study_variable[1]-assay_refs, assay[1], 1"
    })
    void bareNumberIsReadAsTheElementWithAWarning(String key, String element, String bare) throws IOException {
        MzTabFileParser plain = parse(base());
        String file = replaceValue(base(), key, element, bare);
        MzTabFileParser parser = parse(file);
        MZTabError e = single(parser, FormatErrorType.BareIndexReference);
        assertEquals(MZTabErrorType.Level.Warn, e.getType().getLevel());
        assertEquals(1050, e.getType().getCode());
        assertEquals(lineOf(file, "MTD\t" + key + "\t"), e.getLineNumber());
        assertTrue(e.getMessage().contains("\"" + key + "\""), e.getMessage());
        assertTrue(e.getMessage().contains("\"" + bare + "\""), e.getMessage());
        assertTrue(e.getMessage().contains("\"" + element + "\""), e.getMessage());
        assertEquals(plain.getErrorList().size() + 1, parser.getErrorList().size(), parser.getErrorList().toString());
        assertNotNull(parser.getMZTabFile(), "a warning keeps the model");
        assertEquals(plain.getMZTabFile().getMetadata(), parser.getMZTabFile().getMetadata());
    }

    @Test
    void writerKeepsTheElementForm() throws IOException {
        MzTabFileParser parser = parse(replaceValue(base(), "ms_run[1]-instrument_ref", "instrument[1]", "1"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8)) {
            new MzTabNonValidatingWriter().write(writer, parser.getMZTabFile());
        }
        String written = out.toString(StandardCharsets.UTF_8);
        assertTrue(written.contains("MTD\tms_run[1]-instrument_ref\tinstrument[1]"), written);
    }

    @Test
    void undefinedBareNumberGivesTheSameErrorsAsTheElementForm() throws IOException {
        MzTabFileParser element = parse(replaceValue(base(), "ms_run[1]-instrument_ref", "instrument[1]", "instrument[9]"));
        MzTabFileParser bare = parse(replaceValue(base(), "ms_run[1]-instrument_ref", "instrument[1]", "9"));
        single(bare, FormatErrorType.BareIndexReference);
        assertTrue(element.getErrorList().hasErrors(), element.getErrorList().toString());
        assertEquals(typesOf(element), typesOf(bare).stream()
            .filter(t -> t != FormatErrorType.BareIndexReference).toList());
    }

    @Test
    void mixedListIsReadWithOneWarning() throws IOException {
        // assay[1] referenced twice: the duplicate error shows that both entries were read
        String file = replaceValue(base(), "study_variable[1]-assay_refs", "assay[1]", "assay[1]|1");
        MzTabFileParser parser = parse(file);
        MZTabError e = single(parser, FormatErrorType.BareIndexReference);
        assertTrue(e.getMessage().contains("\"assay[1]|assay[1]\""), e.getMessage());
    }

    @Test
    void otherValuesAreStillAnError() throws IOException {
        MzTabFileParser parser = parse(replaceValue(base(), "ms_run[1]-instrument_ref", "instrument[1]", "first"));
        single(parser, FormatErrorType.IndexedElement);
        assertTrue(errorsOf(parser, FormatErrorType.BareIndexReference).isEmpty(), parser.getErrorList().toString());
    }

    private static List<MZTabErrorType> typesOf(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream().map(MZTabError::getType).toList();
    }

    private static String replaceValue(String file, String key, String value, String replacement) {
        String line = "MTD\t" + key + "\t" + value + "\n";
        assertTrue(file.contains(line), line);
        String replaced = file.replace(line, "MTD\t" + key + "\t" + replacement + "\n");
        assertFalse(replaced.equals(file));
        return replaced;
    }

    private String base() throws IOException {
        return resource(LIPIDOMICS_EXAMPLE);
    }

    private MzTabFileParser parse(String content) throws IOException {
        return FixtureEdits.parse(tempDir, content);
    }
}
