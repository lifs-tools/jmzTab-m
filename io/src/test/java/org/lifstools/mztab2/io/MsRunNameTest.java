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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import org.lifstools.mztab2.model.MzTab;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * {@code ms_run[1-n]-name}, which the writer writes for {@code MsRun.name},
 * is read back (#387). The field reference of the specification has no such
 * key yet (HUPO-PSI/mzTab-M#214); the schema defines {@code MsRun.name}.
 */
public class MsRunNameTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void msRunNameIsReadWithoutMessages() throws IOException {
        String original = resource(GCXGC);
        String file = insertAfter(original, "MTD\tms_run[1]-location",
            "MTD\tms_run[1]-name\tControl run");

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals(messages(parse(tempDir, original)), messages(parser));
        assertEquals("Control run",
            parser.getMZTabFile().getMetadata().getMsRun().get(0).getName());
    }

    @Test
    void msRunNameRoundTrips() throws IOException {
        MzTabFileParser first = parse(tempDir, resource(GCXGC));
        List<String> before = messages(first);
        MzTab mzTab = first.getMZTabFile();
        mzTab.getMetadata().getMsRun().get(0).setName("Control run");
        mzTab.getMetadata().getMsRun().get(1).setName("Treatment run");
        Path written = tempDir.resolve("written.mztab");
        new MzTabNonValidatingWriter().write(written, mzTab);
        String text = Files.readString(written);
        assertTrue(text.contains("MTD\tms_run[1]-name\tControl run"), text);
        MzTabFileParser second = parse(tempDir, text);

        assertEquals(before, messages(second));
        assertEquals("Control run",
            second.getMZTabFile().getMetadata().getMsRun().get(0).getName());
        assertEquals("Treatment run",
            second.getMZTabFile().getMetadata().getMsRun().get(1).getName());
    }

    private static List<String> messages(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream()
            .map(MZTabError::toString)
            .map(m -> m.replaceAll("line \\d+", "line N"))
            .sorted().toList();
    }
}
