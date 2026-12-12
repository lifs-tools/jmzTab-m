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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;

/**
 * An {@link MZTabException} made from a message only has no
 * {@link MZTabError}; the parser reports it as Error-1046 instead of failing
 * with a NullPointerException when it adds the error to its list.
 */
public class MessageOnlyExceptionTest {

    @SuppressWarnings("deprecation")
    @Test
    void messageOnlyExceptionIsReportedAsLineNotParsed() {
        MZTabError error = MzTabFileParser.reportableError(
            new MZTabException("assay does not support quantification modification!"), 11);
        assertEquals(FormatErrorType.LineNotParsed, error.getType());
        assertEquals(MZTabErrorType.Level.Error, error.getType().getLevel());
        assertEquals(1046, error.getType().getCode());
        assertEquals(11, error.getLineNumber());
        assertTrue(error.getMessage().contains(
            "assay does not support quantification modification!"),
            error.getMessage());
    }

    @Test
    void exceptionWithErrorKeepsItsError() {
        MZTabError original = new MZTabError(LogicalErrorType.NULL, 7, "x");
        assertSame(original, MzTabFileParser.reportableError(
            new MZTabException(original), 11));
    }
}
