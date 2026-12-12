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

import java.io.IOException;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Metadata keys are matched as a whole, their inner indexes are checked, and
 * a repeated key is reported (#417).
 */
public class MetadataKeyTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void theFixtureHasNoRepeatedOrUnknownKey() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(GCXGC));

        assertTrue(errorsOf(parser, LogicalErrorType.DuplicationDefine).isEmpty(),
            parser.getErrorList().toString());
        assertTrue(errorsOf(parser, FormatErrorType.MTDUnknownKey).isEmpty(),
            parser.getErrorList().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "MTD\tms_run[1]-location\tfile://c:/data/other.mzML",
        "MTD\tid_confidence_measure[1]\t[MS, MS:1002890, fragmentation score, ]",
        "MTD\tsample[1]-species[1]\t[NCBITaxon, NCBITaxon:10090, Mus musculus, ]",
        "MTD\tsample[01]-species[1]\t[NCBITaxon, NCBITaxon:10090, Mus musculus, ]",
        "MTD\tsoftware[1]-setting[2]\tdbMatchTreshold=800",
        "MTD\tderivatization_agent[2]\t[, , other agent, ]"
    })
    void aRepeatedIndexedKeyIsError2010(String repeated) throws IOException {
        String file = insertAfter(resource(GCXGC), "MTD\tquantification_method", repeated);

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.DuplicationDefine);
        assertEquals(2010, error.getType().getCode());
        // the inserted line, below the first one
        assertEquals(lineOf(file, "MTD\tquantification_method") + 1, error.getLineNumber());
        assertTrue(error.getMessage().contains(repeated.split("\t")[1]), error.getMessage());
    }

    @Test
    void aRepeatedMsRunRefIsOneReferencePerLine() throws IOException {
        // the specification repeats assay[1-n]-ms_run_ref for each MS run
        String file = insertAfter(resource(GCXGC), "MTD\tassay[2]\t",
            "MTD\tassay[1]-ms_run_ref\tms_run[2]");

        MzTabFileParser parser = parse(tempDir, file);

        assertTrue(errorsOf(parser, LogicalErrorType.DuplicationDefine).isEmpty(),
            parser.getErrorList().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "x"})
    void anInnerIndexIsAPositiveNumber(String index) throws IOException {
        String file = insertAfter(resource(GCXGC), "MTD\tquantification_method",
            "MTD\tsample[1]-species[" + index + "]\t[NCBITaxon, NCBITaxon:10090, Mus musculus, ]");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.IdNumber);
        assertTrue(error.getMessage().contains("sample[1]-species[" + index + "]"),
            error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "MTD\ttitle.x\tA title",
        "MTD\tcustom[2]-x\t[, , other, value]",
        "MTD\tsample[1]-custom[1]-x\t[, , other, value]",
        "MTD\tms_run[1]-location x\tfile://c:/data/other.mzML"
    })
    void aKeyThatOnlyStartsWithAKeyIsUnknown(String line) throws IOException {
        String file = insertAfter(resource(GCXGC), "MTD\tquantification_method", line);

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, FormatErrorType.MTDUnknownKey);
        assertEquals(lineOf(file, line), error.getLineNumber());
        assertTrue(errorsOf(parser, LogicalErrorType.DuplicationDefine).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aKeyInAnotherCaseIsReadAndReported() throws IOException {
        String file = resource(GCXGC).replace("MTD\tcustom[1]\t", "MTD\tCUSTOM[1]\t");

        MzTabFileParser parser = parse(tempDir, file);

        // mzTab-M 2.0 has no rule on the case of keys: a warning
        MZTabError warning = single(parser, FormatErrorType.MTDDefineLabelCase);
        assertEquals(1058, warning.getType().getCode());
        assertEquals(MZTabErrorType.Level.Warn, warning.getType().getLevel());
        assertEquals(lineOf(file, "MTD\tCUSTOM[1]"), warning.getLineNumber());
        assertTrue(warning.getMessage().contains("\"custom[1]\""), warning.getMessage());
        assertTrue(errorsOf(parser, FormatErrorType.MTDDefineLabel).isEmpty(),
            parser.getErrorList().toString());
        assertTrue(errorsOf(parser, FormatErrorType.MTDUnknownKey).isEmpty(),
            parser.getErrorList().toString());
    }
}
