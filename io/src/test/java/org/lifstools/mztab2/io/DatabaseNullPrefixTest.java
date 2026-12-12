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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.setCell;
import org.lifstools.mztab2.io.json.MzTabJsonReader;
import org.lifstools.mztab2.io.json.MzTabJsonWriter;
import org.lifstools.mztab2.model.Database;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.Parameter;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The null marker of database[n]-prefix is null in the model and JSON null,
 * not the string "null" (#390); the TSV written is unchanged.
 */
public class DatabaseNullPrefixTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void theNullPrefixIsNullInTheModelAndInJson() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(GCXGC));
        assertFalse(parser.getErrorList().hasErrors(), parser.getErrorList().toString());
        assertTrue(errorsOf(parser, LogicalErrorType.NoDatabaseMustHaveNullPrefix).isEmpty(),
            parser.getErrorList().toString());

        Database noDatabase = parser.getMZTabFile().getMetadata().getDatabase().get(1);
        assertEquals("no database", noDatabase.getParam().getName());
        assertNull(noDatabase.getPrefix());
        assertNull(noDatabase.getUri());

        JsonNode json = MzTabJsonWriter.createMapper().valueToTree(parser.getMZTabFile());
        JsonNode database = json.get("metadata").get("database").get(1);
        assertTrue(database.get("prefix").isNull(), database.toString());
        assertTrue(database.get("uri").isNull(), database.toString());
        assertEquals("GMD", json.get("metadata").get("database").get(0).get("prefix").asText());
    }

    @Test
    void theTsvWrittenStillHasTheNullMarker() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(GCXGC));
        Path written = tempDir.resolve("written.mztab");
        new MzTabNonValidatingWriter().write(written, parser.getMZTabFile());

        List<String> lines = Files.readAllLines(written);
        assertTrue(lines.contains("MTD\tdatabase[2]-prefix\tnull"), String.join("\n", lines));
        assertTrue(lines.contains("MTD\tdatabase[2]-uri\tnull"), String.join("\n", lines));
        assertTrue(lines.contains("MTD\tdatabase[1]-prefix\tGMD"), String.join("\n", lines));
    }

    @Test
    void aNullPrefixAndUriOfAnotherDatabaseAreWrittenAsNull() throws IOException {
        MzTab mzTab = parse(tempDir, resource(GCXGC)).getMZTabFile();
        mzTab.getMetadata().getDatabase().get(0).setPrefix(null);
        mzTab.getMetadata().getDatabase().get(0).setUri(null);
        Path written = tempDir.resolve("written.mztab");
        new MzTabNonValidatingWriter().write(written, mzTab);

        // the lines are mandatory: written with the null marker, not left out
        List<String> lines = Files.readAllLines(written);
        assertTrue(lines.contains("MTD\tdatabase[1]-prefix\tnull"), String.join("\n", lines));
        assertTrue(lines.contains("MTD\tdatabase[1]-uri\tnull"), String.join("\n", lines));
        // without the line the prefix is null as well: by default, too
        assertNull(new Database().id(1).param(new Parameter().name("de novo")).getPrefix());
    }

    @Test
    void jsonWithTheStringNullIsStillAccepted() throws IOException {
        ObjectMapper mapper = MzTabJsonWriter.createMapper();
        ObjectNode json = mapper.valueToTree(parse(tempDir, resource(GCXGC)).getMZTabFile());
        ObjectNode database = (ObjectNode) json.get("metadata").get("database").get(1);
        database.put("prefix", "null");

        MzTabJsonReader.Result read = new MzTabJsonReader().read(new ByteArrayInputStream(
            mapper.writeValueAsString(json).getBytes(StandardCharsets.UTF_8)));
        assertNotNull(read.mzTab());
        assertEquals("null", read.mzTab().getMetadata().getDatabase().get(1).getPrefix());
        Path written = tempDir.resolve("from-json.mztab");
        new MzTabNonValidatingWriter().write(written, read.mzTab());
        assertTrue(Files.readAllLines(written).contains("MTD\tdatabase[2]-prefix\tnull"));

        MzTabFileParser parser = new MzTabFileParser(written.toFile());
        parser.parse(new java.io.ByteArrayOutputStream(), MZTabErrorType.Level.Info, 500);
        assertTrue(errorsOf(parser, LogicalErrorType.NoDatabaseMustHaveNullPrefix).isEmpty(),
            parser.getErrorList().toString());
        assertTrue(errorsOf(parser, LogicalErrorType.NotDefineInMetadata).isEmpty(),
            parser.getErrorList().toString());
        assertNull(parser.getMZTabFile().getMetadata().getDatabase().get(1).getPrefix());
    }

    @Test
    void anUnprefixedIdentifierIsStillAllowedByTheNoDatabaseEntry() throws IOException {
        String file = setCell(resource(GCXGC), "SME\t", "database_identifier", "Octadecanoic acid");
        file = setCell(file, "SML\t", "database_identifier", "Octadecanoic acid");

        MzTabFileParser parser = parse(tempDir, file);

        assertTrue(errorsOf(parser, LogicalErrorType.UndeclaredDatabasePrefix).isEmpty(),
            parser.getErrorList().toString());
        assertTrue(errorsOf(parser, LogicalErrorType.DatabaseIdentifierPrefix).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void theNoDatabaseEntryWithoutAPrefixLineIsStillError2008() throws IOException {
        String file = FixtureEdits.removeLine(resource(GCXGC), "MTD\tdatabase[2]-prefix");

        MzTabFileParser parser = parse(tempDir, file);

        assertEquals(1, errorsOf(parser, LogicalErrorType.NotDefineInMetadata).stream()
            .filter(e -> e.getMessage().contains("database[2]-prefix")).count(),
            parser.getErrorList().toString());
        assertTrue(errorsOf(parser, LogicalErrorType.NoDatabaseMustHaveNullPrefix).isEmpty(),
            parser.getErrorList().toString());
    }
}
