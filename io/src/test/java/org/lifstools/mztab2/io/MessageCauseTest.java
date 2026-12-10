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
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.*;
import org.lifstools.mztab2.model.ValidationMessage;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;

/**
 * A validation message carries the cause text of its code, so clients can say
 * why something is a problem without their own copy of the texts (#245).
 */
class MessageCauseTest {

    @TempDir
    Path tempDir;

    @Test
    void parsedMessageCarriesTheCauseOfItsCode() throws IOException {
        MzTabFileParser parser = FixtureEdits.parse(tempDir,
            removeLine(resource(LIPIDOMICS_EXAMPLE), "MTD\tquantification_method\t"));
        List<ValidationMessage> messages = MZTabErrorList.convertToValidationMessages(parser.getErrorList());
        ValidationMessage m = messages.stream()
            .filter(v -> v.getCode().contains("-" + LogicalErrorType.NotDefineInMetadata.getCode() + "]"))
            .findFirst().orElseThrow(() -> new AssertionError(messages.toString()));
        assertNotNull(m.getCause());
        assertFalse(m.getCause().isBlank());
        assertEquals(LogicalErrorType.NotDefineInMetadata.getCause(), m.getCause());
    }
}
