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
package org.lifstools.mztab2.cli;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.model.ValidationLocation.SectionEnum;
import org.lifstools.mztab2.model.ValidationMessage;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Semantic messages are printed on one line, like the structural ones, with
 * the line of their location in the file.
 */
class SemanticMessageFormatTest {

    @TempDir
    Path tempDir;

    private static ValidationMessage message(String code, String text) {
        return new ValidationMessage().code(code).message(text).lineNumber(-1L)
            .messageType(ValidationMessage.MessageTypeEnum.WARN);
    }

    @Test
    void describeWithLine() {
        ValidationMessage m = message("[Warn-3005] line -1: not allowed", "not allowed")
            .lineNumber(12L).ruleId("sample_disease_must");
        assertEquals("[Warn-3005] line 12: not allowed (rule sample_disease_must)",
            MZTabCommandLine.describe(m));
    }

    @Test
    void describeWithoutLineUsesLocation() {
        ValidationMessage m = message("[Warn-3005] line -1: not allowed", "not allowed")
            .location(Locations.metadataKey("sample[1]-disease[1]"));
        assertEquals("[Warn-3005] sample[1]-disease[1]: not allowed",
            MZTabCommandLine.describe(m));
    }

    @Test
    void describeWithoutLocationIsFile() {
        assertEquals("[Warn-3005] file: not allowed",
            MZTabCommandLine.describe(message("[Warn-3005] line -1: not allowed", "not allowed")));
    }

    @Test
    void describeWithSuggestion() {
        ValidationMessage m = message("[Warn-3005] line -1: not allowed", "not allowed")
            .suggestion("Use a DOID term.");
        assertEquals("[Warn-3005] file: not allowed\n  Use a DOID term.",
            MZTabCommandLine.describe(m));
    }

    @Test
    void describeWithoutCode() {
        assertEquals("[WARN] file: not allowed",
            MZTabCommandLine.describe(message(null, "not allowed")));
    }

    @Test
    void semanticTableCellGetsItsRowLine() throws IOException {
        Path file = tempDir.resolve("example.mztab");
        try (InputStream in = getClass().getResourceAsStream("/metabolomics/lipidomics-example.mzTab")) {
            Files.copy(in, file);
        }
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 500);
        List<String> lines = Files.readAllLines(file);
        int secondSmf = 0;
        for (int i = 0, rows = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith("SMF\t") && ++rows == 2) {
                secondSmf = i + 1;
            }
        }
        ValidationMessage m = message("[Warn-3005] line -1: x", "x")
            .location(Locations.tableCell(SectionEnum.SMF, 1, "charge"));
        MZTabCommandLine.resolveLines(List.of(m), parser);
        assertEquals(Long.valueOf(secondSmf), m.getLineNumber());
    }
}
