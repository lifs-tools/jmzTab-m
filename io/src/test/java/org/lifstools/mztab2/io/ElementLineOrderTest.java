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
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.Database;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.Sample;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * An element line, e.g. {@code assay[1]}, that comes after the property lines
 * of its element is merged into the element the property lines built, instead
 * of replacing it (#410).
 */
public class ElementLineOrderTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void assayLineAfterItsPropertiesKeepsThem() throws IOException {
        String file = resource(GCXGC);
        file = insertAfter(file, "MTD\tassay[1]-ms_run_ref",
            "MTD\tassay[1]-custom[1]\t[,,assay note,first]");
        file = insertAfter(file, "MTD\tassay[1]-custom[1]",
            "MTD\tassay[1]-external_uri\thttps://example.org/assay1");
        String original = file;
        file = moveBelow(file, "MTD\tassay[1]\t", "MTD\tassay[1]-external_uri");

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals(codes(parse(tempDir, original)), codes(parser));
        Metadata metadata = parser.getMZTabFile().getMetadata();
        assertEquals(2, metadata.getAssay().size(), "no duplicate assay[1]");
        Assay assay = metadata.getAssay().get(0);
        assertEquals("Assay 1", assay.getName());
        assertNotNull(assay.getSampleRef());
        assertEquals(1, assay.getSampleRef().getId());
        assertEquals(1, assay.getMsRunRef().size());
        assertEquals(1, assay.getCustom().size());
        assertEquals("assay note", assay.getCustom().get(0).getName());
        assertEquals(URI.create("https://example.org/assay1"), assay.getExternalUri());
    }

    @Test
    void databaseLineAfterItsPropertiesKeepsThem() throws IOException {
        String file = resource(GCXGC);
        String original = file;
        file = moveBelow(file, "MTD\tdatabase[1]\t", "MTD\tdatabase[1]-uri");

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals(codes(parse(tempDir, original)), codes(parser));
        Metadata metadata = parser.getMZTabFile().getMetadata();
        assertEquals(2, metadata.getDatabase().size(), "no duplicate database[1]");
        Database database = metadata.getDatabase().get(0);
        assertEquals("Golm Metabolite Database", database.getParam().getName());
        assertEquals("GMD", database.getPrefix());
        assertEquals("2.3", database.getVersion());
        assertEquals(URI.create("http://gmd.mpimp-golm.mpg.de/"), database.getUri());
    }

    @Test
    void sampleLineAfterItsPropertiesKeepsThem() throws IOException {
        String file = resource(GCXGC);
        String original = insertAfter(file, "MTD\tsoftware[1]-setting[2]",
            "MTD\tsample[1]\tControl");
        file = insertAfter(file, "MTD\tsample[2]-species[1]",
            "MTD\tsample[1]\tControl");

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals(codes(parse(tempDir, original)), codes(parser));
        Metadata metadata = parser.getMZTabFile().getMetadata();
        assertEquals(2, metadata.getSample().size(), "no duplicate sample[1]");
        Sample sample = metadata.getSample().get(0);
        assertEquals("Control", sample.getName());
        assertEquals(1, sample.getSpecies().size());
        assertEquals(1, sample.getCellType().size());
        assertEquals("Unstimulated human blood platelets", sample.getDescription());
    }

    /** Moves the line that starts with the prefix below the anchor line. */
    private static String moveBelow(String file, String prefix, String anchor) {
        List<String> lines = new ArrayList<>(file.lines().toList());
        int from = FixtureEdits.lineOf(file, prefix) - 1;
        String line = lines.remove(from);
        String without = String.join("\n", lines) + "\n";
        return insertAfter(without, anchor, line);
    }

    private static List<String> codes(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream()
            .map(MZTabError::toString).map(ElementLineOrderTest::withoutLine).sorted().toList();
    }

    /** The message without its line number, which the move changes. */
    private static String withoutLine(String message) {
        return message.replaceAll("line \\d+", "line N");
    }
}
