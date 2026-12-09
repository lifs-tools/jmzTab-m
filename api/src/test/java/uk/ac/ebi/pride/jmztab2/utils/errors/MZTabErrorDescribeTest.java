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
package uk.ac.ebi.pride.jmztab2.utils.errors;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

/**
 * Messages without a line are printed with their location instead of
 * "line -1"; toString(), which fills the JSON code, is unchanged.
 */
class MZTabErrorDescribeTest {

    private static MZTabError versionMismatch(int line) {
        return new MZTabError(LogicalErrorType.MzTabVersionMismatch, line,
            "2.0.0-M", "2.1.0-M");
    }

    @Test
    void describeWithLine() {
        MZTabError error = versionMismatch(3);
        assertEquals(error.toString(), error.describe());
    }

    @Test
    void describeWithoutLineUsesLocation() {
        MZTabError error = versionMismatch(-1).location(
            Locations.metadataKey("mzTab-version"));
        assertTrue(error.describe().startsWith("[Error-2072] mzTab-version: "),
            error.describe());
    }

    @Test
    void describeWithoutLocationIsFile() {
        assertTrue(versionMismatch(-1).describe().startsWith(
            "[Error-2072] file: "), versionMismatch(-1).describe());
    }

    @Test
    void toStringUnchanged() {
        MZTabError error = versionMismatch(-1).location(
            Locations.metadataKey("mzTab-version"));
        assertTrue(error.toString().startsWith("[Error-2072] line -1: "),
            error.toString());
    }

    @Test
    void lineNumberSetter() {
        MZTabError error = versionMismatch(-1).lineNumber(7);
        assertEquals(7, error.getLineNumber());
        assertEquals(7L, error.toValidationMessage().getLineNumber());
    }

    @Test
    void valuesAreReadOnly() {
        List<String> values = versionMismatch(-1).getValues();
        assertEquals(List.of("2.0.0-M", "2.1.0-M"), values);
        assertThrows(UnsupportedOperationException.class, () -> values.add("x"));
    }

    @Test
    void printUsesDescribe() throws IOException {
        MZTabErrorList list = new MZTabErrorList(MZTabErrorType.Level.Info);
        list.add(versionMismatch(-1).location(
            Locations.metadataKey("mzTab-version")));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        list.print(out);
        String printed = out.toString(StandardCharsets.UTF_8);
        assertFalse(printed.contains("line -1"), printed);
        assertTrue(printed.contains("mzTab-version: "), printed);
    }
}
