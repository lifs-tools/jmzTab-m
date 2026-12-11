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
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * {@code software[1-n]} is mandatory: a software that has only
 * {@code -setting} lines and no {@code software[n]} parameter line is
 * Error-2008 (#412).
 */
public class SoftwareParameterTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";
    private static final String SETTING_1 = "MTD\tsoftware[2]-setting[1]\tmode=fast";
    private static final String SETTING_2 = "MTD\tsoftware[2]-setting[2]\tdepth=3";

    @TempDir
    Path tempDir;

    @Test
    void softwareWithOnlySettingsIsReported() throws IOException {
        String file = insertAfter(resource(GCXGC), "MTD\tsoftware[1]-setting[2]", SETTING_1);
        file = insertAfter(file, SETTING_1, SETTING_2);

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.NotDefineInMetadata);
        assertEquals(lineOf(file, SETTING_1), error.getLineNumber());
        assertTrue(error.getMessage().contains("\"software[2]\""), error::getMessage);
    }

    @Test
    void softwareWithItsParameterLineIsNotReported() throws IOException {
        String file = insertAfter(resource(GCXGC), "MTD\tsoftware[1]-setting[2]", SETTING_1);
        file = insertAfter(file, SETTING_1,
            "MTD\tsoftware[2]\t[MS, MS:1002879, Progenesis QI, 3.0]");

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals(0, errorsOf(parser, LogicalErrorType.NotDefineInMetadata).size(),
            () -> parser.getErrorList().toString());
    }
}
