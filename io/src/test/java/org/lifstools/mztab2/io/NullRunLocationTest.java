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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * "If the actual location of the MS run is unknown, a "null" MUST be used as a
 * place holder value": an SME spectra_ref to such a run is not reported (#405).
 */
public class NullRunLocationTest {

    private static final String FIXTURE = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void aSpectraRefToARunWithANullLocationIsNotReported() throws IOException {
        String file = resource(FIXTURE).replace(
            "MTD\tms_run[1]-location\tfile://c:/data/control.mzML",
            "MTD\tms_run[1]-location\tnull");
        assertTrue(file.contains("ms_run[1]-location\tnull"));
        MzTabFileParser parser = parse(tempDir, file);
        assertTrue(errorsOf(parser, LogicalErrorType.SpectraRef).isEmpty(),
            parser.getErrorList()::toString);
        assertTrue(parser.getErrorList().getErrorList().stream()
            .noneMatch(e -> e.getType().getLevel() != MZTabErrorType.Level.Info),
            parser.getErrorList()::toString);
        assertNotNull(parser.getMZTabFile(), parser.getErrorList()::toString);
    }
}
