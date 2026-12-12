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
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.removeLine;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import org.lifstools.mztab2.io.json.MzTabJsonReader;
import org.lifstools.mztab2.io.json.MzTabJsonWriter;
import org.lifstools.mztab2.model.Database;
import org.lifstools.mztab2.model.MzTab;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * A declared database[n]-uri "null" of a database other than "no database",
 * e.g. "de novo", is not "not defined" (Error-2008); a missing uri line still
 * is (#483). mzTab-M 2.0 gives "null" only for "no database" (field
 * reference, l.846), so it is Warn-2104; mzTab-M 2.1 allows it.
 */
public class DatabaseUriNullTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    /** The fixture with a third database, "de novo", without a URI. */
    private static String withDeNovo() throws IOException {
        String file = resource(GCXGC);
        file = insertAfter(file, "MTD\tdatabase[2]-version", "MTD\tdatabase[3]-uri\tnull");
        file = insertAfter(file, "MTD\tdatabase[2]-version", "MTD\tdatabase[3]-version\tUnknown");
        file = insertAfter(file, "MTD\tdatabase[2]-version", "MTD\tdatabase[3]-prefix\tdn");
        return insertAfter(file, "MTD\tdatabase[2]-version", "MTD\tdatabase[3]\t[,, \"de novo\", ]");
    }

    private static List<MZTabError> uriNotDefined(MzTabFileParser parser, int id) {
        return errorsOf(parser, LogicalErrorType.NotDefineInMetadata).stream()
            .filter(e -> e.getMessage().contains("database[" + id + "]-uri")).toList();
    }

    @Test
    void aDeclaredNullUriOfDeNovoIsAWarning() throws IOException {
        MzTabFileParser parser = parse(tempDir, withDeNovo());

        assertTrue(uriNotDefined(parser, 3).isEmpty(), parser.getErrorList().toString());
        assertFalse(parser.getErrorList().hasErrors(), parser.getErrorList().toString());
        MZTabError warning = single(parser, LogicalErrorType.NullDatabaseUri);
        assertEquals(2104, warning.getType().getCode());
        assertEquals(MZTabErrorType.Level.Warn, warning.getType().getLevel());
        assertTrue(warning.getMessage().contains("database[3]-uri"), warning.getMessage());
        assertTrue(warning.getMessage().contains("de novo"), warning.getMessage());
        Database deNovo = parser.getMZTabFile().getMetadata().getDatabase().get(2);
        assertEquals("de novo", deNovo.getParam().getName());
        assertNull(deNovo.getUri());
    }

    @Test
    void theNullUriOfNoDatabaseIsNoWarning() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(GCXGC));

        assertTrue(errorsOf(parser, LogicalErrorType.NullDatabaseUri).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aMissingUriLineIsStillError2008() throws IOException {
        MzTabFileParser parser = parse(tempDir, removeLine(withDeNovo(), "MTD\tdatabase[3]-uri"));

        assertEquals(1, uriNotDefined(parser, 3).size(), parser.getErrorList().toString());
        assertEquals(MZTabErrorType.Level.Error,
            uriNotDefined(parser, 3).get(0).getType().getLevel());
        assertTrue(errorsOf(parser, LogicalErrorType.NullDatabaseUri).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aMissingUriLineOfANamedDatabaseIsStillError2008() throws IOException {
        MzTabFileParser parser = parse(tempDir,
            removeLine(resource(GCXGC), "MTD\tdatabase[1]-uri"));

        assertEquals(1, uriNotDefined(parser, 1).size(), parser.getErrorList().toString());
    }

    @Test
    void aDeclaredNullUriSurvivesTheTsvRoundTrip() throws IOException {
        MzTabFileParser parser = parse(tempDir, withDeNovo());
        MzTab mzTab = parser.getMZTabFile();
        assertNotNull(mzTab, parser.getErrorList().toString());
        Path written = tempDir.resolve("written.mztab");
        new MzTabNonValidatingWriter().write(written, mzTab);

        assertTrue(Files.readAllLines(written).contains("MTD\tdatabase[3]-uri\tnull"));
        MzTabFileParser reparsed = new MzTabFileParser(written.toFile());
        reparsed.parse(new java.io.ByteArrayOutputStream(), MZTabErrorType.Level.Info, 500);
        assertTrue(uriNotDefined(reparsed, 3).isEmpty(), reparsed.getErrorList().toString());
        assertEquals(1, errorsOf(reparsed, LogicalErrorType.NullDatabaseUri).size(),
            reparsed.getErrorList().toString());
        assertNull(reparsed.getMZTabFile().getMetadata().getDatabase().get(2).getUri());
    }

    /**
     * JSON cannot tell a missing uri from a declared null: both are written
     * as the line "null", which is declared: Warn-2104, not Error-2008.
     */
    @Test
    void aJsonNullOrMissingUriIsWrittenAsADeclaredNull() throws IOException {
        ObjectMapper mapper = MzTabJsonWriter.createMapper();
        MzTabFileParser tsv = parse(tempDir, withDeNovo());
        assertNotNull(tsv.getMZTabFile(), tsv.getErrorList().toString());
        ObjectNode json = mapper.valueToTree(tsv.getMZTabFile());
        ObjectNode deNovo = (ObjectNode) json.get("metadata").get("database").get(2);
        assertTrue(deNovo.get("uri").isNull(), deNovo.toString());
        // the uri of database[1] left out of the JSON altogether
        ((ObjectNode) json.get("metadata").get("database").get(0)).remove("uri");

        MzTabJsonReader.Result read = new MzTabJsonReader().read(new ByteArrayInputStream(
            mapper.writeValueAsString(json).getBytes(StandardCharsets.UTF_8)));
        assertNotNull(read.mzTab());
        Path written = tempDir.resolve("from-json.mztab");
        new MzTabNonValidatingWriter().write(written, read.mzTab());
        List<String> lines = Files.readAllLines(written);
        assertTrue(lines.contains("MTD\tdatabase[3]-uri\tnull"), String.join("\n", lines));
        assertTrue(lines.contains("MTD\tdatabase[1]-uri\tnull"), String.join("\n", lines));

        MzTabFileParser parser = new MzTabFileParser(written.toFile());
        parser.parse(new java.io.ByteArrayOutputStream(), MZTabErrorType.Level.Info, 500);
        assertTrue(uriNotDefined(parser, 3).isEmpty(), parser.getErrorList().toString());
        assertTrue(uriNotDefined(parser, 1).isEmpty(), parser.getErrorList().toString());
        assertEquals(2, errorsOf(parser, LogicalErrorType.NullDatabaseUri).size(),
            parser.getErrorList().toString());
    }
}
