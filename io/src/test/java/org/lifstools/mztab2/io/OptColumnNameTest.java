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
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import org.lifstools.mztab2.model.SmallMoleculeFeature;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Column names MUST only contain 'A'-'Z', 'a'-'z', '0'-'9', '_', '-', '[',
 * ']' and ':'. A "." in an opt_ column name is Warn-1053, since exporters
 * use it; other characters stay Error-1007 (#419).
 */
public class OptColumnNameTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void dotInOptColumnNameIsAWarning() throws IOException {
        String file = withSmfColumn(resource(GCXGC), "opt_global_score.v2");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError warning = single(parser, FormatErrorType.OptColumnNameDot);
        assertEquals(MZTabErrorType.Level.Warn, warning.getType().getLevel());
        assertEquals(1053, warning.getType().getCode());
        assertEquals(lineOf(file, "SFH\t"), warning.getLineNumber());
        assertEquals("opt_global_score.v2", warning.getColumn());
        assertEquals("Optional column \"opt_global_score.v2\" contains \".\", which is not"
            + " allowed in column names.", warning.getMessage());
        assertEquals(0, errorsOf(parser, FormatErrorType.OptionalCVParamColumn).size());
        assertNotNull(parser.getMZTabFile(), "the column is read");
        SmallMoleculeFeature smf = parser.getMZTabFile().getSmallMoleculeFeature().get(0);
        assertEquals("global_score.v2", smf.getOpt().get(smf.getOpt().size() - 1).getIdentifier());
    }

    @Test
    void dotInCvParameterOptColumnNameIsAWarning() throws IOException {
        String file = withSmfColumn(resource(GCXGC), "opt_global_cv_MS:1000040_m.z");

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals("opt_global_cv_MS:1000040_m.z",
            single(parser, FormatErrorType.OptColumnNameDot).getColumn());
    }

    @Test
    void otherForbiddenCharacterIsStillAnError() throws IOException {
        String file = withSmfColumn(resource(GCXGC), "opt_global_score#2");

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals("opt_global_score#2",
            single(parser, FormatErrorType.OptionalCVParamColumn).getColumn());
        assertEquals(0, errorsOf(parser, FormatErrorType.OptColumnNameDot).size());
    }

    @Test
    void allowedCharactersAreNotReported() throws IOException {
        String file = withSmfColumn(resource(GCXGC), "opt_global_score-v2_[a]:b");

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals(0, errorsOf(parser, FormatErrorType.OptColumnNameDot).size());
        assertEquals(0, errorsOf(parser, FormatErrorType.OptionalCVParamColumn).size());
    }

    /** Appends an optional column to the SFH header and a value to every SMF row. */
    private static String withSmfColumn(String file, String name) {
        return file.lines().map(l -> l.startsWith("SFH\t") ? l + "\t" + name
            : l.startsWith("SMF\t") ? l + "\tx" : l)
            .collect(Collectors.joining("\n", "", "\n"));
    }
}
