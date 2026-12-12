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
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.removeLine;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.setCell;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The checks of the databases and of the prefixes of database identifiers
 * (#418).
 */
public class DatabaseChecksTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void anUndeclaredPrefixInTheSmeSectionIsError2099() throws IOException {
        String file = setCell(resource(GCXGC), "SME\t", "database_identifier", "HMDB:HMDB0000122");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.UndeclaredDatabasePrefix);
        assertEquals(2099, error.getType().getCode());
        assertEquals(MZTabErrorType.Level.Error, error.getType().getLevel());
        assertTrue(error.getMessage().contains("\"HMDB\""), error.getMessage());
        assertTrue(errorsOf(parser, LogicalErrorType.DatabaseIdentifierPrefix).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void anUndeclaredPrefixInTheSmlSectionStaysWarn2069() throws IOException {
        String file = setCell(resource(GCXGC), "SML\t", "database_identifier", "HMDB:HMDB0000122");

        MzTabFileParser parser = parse(tempDir, file);

        single(parser, LogicalErrorType.DatabaseIdentifierPrefix);
        assertTrue(errorsOf(parser, LogicalErrorType.UndeclaredDatabasePrefix).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aDeclaredPrefixInTheSmeSectionIsFine() throws IOException {
        String file = setCell(resource(GCXGC), "SME\t", "database_identifier", "GMD:null");

        MzTabFileParser parser = parse(tempDir, file);

        assertTrue(errorsOf(parser, LogicalErrorType.UndeclaredDatabasePrefix).isEmpty(),
            parser.getErrorList().toString());
        assertTrue(errorsOf(parser, LogicalErrorType.DatabaseIdentifierPrefix).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aDatabaseWithoutPrefixIsError2008() throws IOException {
        String file = removeLine(resource(GCXGC), "MTD\tdatabase[1]-prefix");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.NotDefineInMetadata);
        assertTrue(error.getMessage().contains("database[1]-prefix"), error.getMessage());
    }

    @Test
    void theNoDatabaseEntryWithAUriIsReportedAsSuch() throws IOException {
        String file = resource(GCXGC).replace("MTD\tdatabase[2]-uri\tnull",
            "MTD\tdatabase[2]-uri\thttp://example.org/db");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.NoDatabaseMustHaveNullPrefix);
        assertTrue(error.getMessage().contains("\"database[2]-uri\""), error.getMessage());
        assertTrue(error.getMessage().contains("http://example.org/db"), error.getMessage());
        assertTrue(errorsOf(parser, LogicalErrorType.NotDefineInMetadata).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void theNoDatabaseEntryWithAPrefixNamesThePrefix() throws IOException {
        String file = resource(GCXGC).replace("MTD\tdatabase[2]-prefix\tnull",
            "MTD\tdatabase[2]-prefix\tnodb");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.NoDatabaseMustHaveNullPrefix);
        assertTrue(error.getMessage().contains("\"database[2]-prefix\""), error.getMessage());
        assertTrue(error.getMessage().contains("\"nodb\""), error.getMessage());
    }
}
