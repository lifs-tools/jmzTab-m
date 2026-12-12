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
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.removeLine;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The format and id format of an MS run come together, and colunit is not for
 * quantification columns (#421).
 */
public class ShouldRulesTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";
    private static final String UNIT = "[UO, UO:0000031, minute, ]";

    @TempDir
    Path tempDir;

    @Test
    void theFixtureHasNoMessageOfThese() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(GCXGC));

        assertTrue(errorsOf(parser, LogicalErrorType.MsRunFormatPairing).isEmpty(),
            parser.getErrorList().toString());
        assertTrue(errorsOf(parser, LogicalErrorType.ColunitQuantificationColumn).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aFormatWithoutIdFormatIsWarn2100() throws IOException {
        String file = removeLine(resource(GCXGC), "MTD\tms_run[2]-id_format");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError warning = single(parser, LogicalErrorType.MsRunFormatPairing);
        assertEquals(2100, warning.getType().getCode());
        assertEquals(MZTabErrorType.Level.Warn, warning.getType().getLevel());
        assertTrue(warning.getMessage().contains("\"ms_run[2]-format\" is defined, but \"ms_run[2]-id_format\" is not"),
            warning.getMessage());
    }

    @Test
    void anIdFormatWithoutFormatIsWarn2100() throws IOException {
        String file = removeLine(resource(GCXGC), "MTD\tms_run[1]-format");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError warning = single(parser, LogicalErrorType.MsRunFormatPairing);
        assertTrue(warning.getMessage().contains("\"ms_run[1]-id_format\" is defined, but \"ms_run[1]-format\" is not"),
            warning.getMessage());
    }

    @Test
    void neitherFormatNorIdFormatIsFine() throws IOException {
        String file = removeLine(removeLine(resource(GCXGC), "MTD\tms_run[1]-format"),
            "MTD\tms_run[1]-id_format");

        MzTabFileParser parser = parse(tempDir, file);

        assertTrue(errorsOf(parser, LogicalErrorType.MsRunFormatPairing).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aColunitForAnSmfAbundanceColumnIsError2101() throws IOException {
        String file = insertAfter(resource(GCXGC), "MTD\tquantification_method",
            "MTD\tcolunit-small_molecule_feature\tabundance_assay[1]=" + UNIT);

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.ColunitQuantificationColumn);
        assertEquals(2101, error.getType().getCode());
        assertEquals(MZTabErrorType.Level.Error, error.getType().getLevel());
        assertTrue(error.getMessage().contains("abundance_assay[1]"), error.getMessage());
    }

    @Test
    void aColunitForAnSmlAbundanceColumnIsError2101() throws IOException {
        // mzTab-M 2.0 says MUST NOT for colunit-small_molecule as well
        String file = insertAfter(resource(GCXGC), "MTD\tquantification_method",
            "MTD\tcolunit-small_molecule\tabundance_study_variable[1]=" + UNIT);

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.ColunitQuantificationColumn);
        assertTrue(error.getMessage().contains("abundance_study_variable[1]"), error.getMessage());
        assertTrue(error.getMessage().contains("small_molecule-quantification_unit"), error.getMessage());
        assertTrue(errorsOf(parser, FormatErrorType.ColunitQuantificationColumnWarn).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aColunitForAnotherColumnIsFine() throws IOException {
        String file = insertAfter(resource(GCXGC), "MTD\tquantification_method",
            "MTD\tcolunit-small_molecule_feature\tretention_time_in_seconds=" + UNIT);

        MzTabFileParser parser = parse(tempDir, file);

        assertTrue(errorsOf(parser, LogicalErrorType.ColunitQuantificationColumn).isEmpty(),
            parser.getErrorList().toString());
        assertTrue(errorsOf(parser, FormatErrorType.ColunitQuantificationColumnWarn).isEmpty(),
            parser.getErrorList().toString());
    }
}
