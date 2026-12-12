/*
 * Copyright 2019 LIFS Tools Consortium.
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
package org.lifstools.mztab2.io.validators;

import java.net.URI;
import org.lifstools.mztab2.io.validators.DatabaseValidator;
import org.lifstools.mztab2.model.Database;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.Parameter;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 *
 * @author nilshoffmann
 */
public class DatabaseValidatorTest {

    /**
     * Test of validateRefine method for null database, of class DatabaseValidator.
     * Whether a database section is required at all is now decided by the
     * profile validator based on the sections present, so the DatabaseValidator
     * no longer flags an absent database on its own.
     */
    @Test
    public void testValidateRefineNullDatabase() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();
        DatabaseValidator instance = new DatabaseValidator();
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertTrue(result.isEmpty());
    }

    /**
     * Test of validateRefine method for explicit no database, of class DatabaseValidator.
     */
    @Test
    public void testValidateRefineNoDatabase() {
        Metadata metadata = new Metadata();
        metadata.addDatabaseItem(new Database().id(1).uri(URI.create("file:///my/illegal/db/uri")).param(new Parameter().name("no database")).prefix("my illegal prefix"));
        MZTabParserContext parserContext = new MZTabParserContext();
        DatabaseValidator instance = new DatabaseValidator();
        // the uri of "no database" must be "null": reported as such, no
        // longer as a missing uri (Error-2008) (#418)
        List<MZTabError> expResult = Arrays.asList(new MZTabError(
                LogicalErrorType.NoDatabaseMustHaveNullPrefix,
                -1,
                1 + "", "my illegal prefix", "database[1]-prefix"), new MZTabError(
                LogicalErrorType.NoDatabaseMustHaveNullPrefix, -1,
                1 + "", "file:///my/illegal/db/uri", "database[1]-uri"),
                new MZTabError(LogicalErrorType.NoDatabaseVersion, -1, 1 + ""));
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(expResult.size(), result.size());
        assertEquals(expResult.get(0).toString(), result.get(0).toString());
        assertEquals(expResult.get(1).toString(), result.get(1).toString());
        assertEquals(expResult.get(2).toString(), result.get(2).toString());
    }

    /**
     * A "no database" entry without a version is a warning only (#403); a
     * real database without a version stays an error.
     */
    @Test
    public void noDatabaseWithoutVersionIsAWarning() {
        Metadata metadata = new Metadata();
        // with its prefix line: without one, the prefix is "null" as well,
        // and Error-2008 (#418)
        MZTabParserContext parserContext = new MZTabParserContext();
        parserContext.addDatabase(metadata, new Database().id(1).param(new Parameter().name("no database")));
        parserContext.addDatabasePrefix(metadata, 1, "null");
        List<MZTabError> result = new DatabaseValidator().validateRefine(metadata, parserContext);
        assertEquals(1, result.size(), result::toString);
        assertEquals(LogicalErrorType.NoDatabaseVersion, result.get(0).getType());
        assertEquals(uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType.Level.Warn,
                result.get(0).getType().getLevel());
        assertEquals(2091, result.get(0).getType().getCode());
    }

    /**
     * Test of validateRefine method for a custom database, of class DatabaseValidator.
     */
    @Test
    public void testValidateRefineCustomDatabase() {
        Metadata metadata = new Metadata();
        metadata.addDatabaseItem(new Database().id(1).param(new Parameter().name("custom")).prefix("CUSTOM"));
        MZTabParserContext parserContext = new MZTabParserContext();
        DatabaseValidator instance = new DatabaseValidator();
        List<MZTabError> expResult = Arrays.asList(
                new MZTabError(
                        LogicalErrorType.NotDefineInMetadata, -1,
                        Metadata.JSON_PROPERTY_DATABASE + "[" + 1 + "]-" + Database.JSON_PROPERTY_URI),
                new MZTabError(
                        LogicalErrorType.NotDefineInMetadata, -1,
                        Metadata.JSON_PROPERTY_DATABASE + "[" + 1 + "]-" + Database.JSON_PROPERTY_VERSION));
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(expResult.size(), result.size());
        assertEquals(expResult.get(0).toString(), result.get(0).toString());
        assertEquals(expResult.get(1).toString(), result.get(1).toString());
    }

}
