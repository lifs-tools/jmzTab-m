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
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.lifstools.mztab2.io.FixtureEdits.LIPIDOMICS_EXAMPLE;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.setCell;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * A list cell that is only {@code null} stands for one item of unknown value
 * when the other lists of the row have exactly one item, so the list-length
 * rule (Error-2046) accepts it (#287).
 */
public class SingleNullListItemTest {

    private static final String FIRST_ROW = "SML\t1\t";

    @TempDir
    Path tempDir;

    @Test
    void theExampleHasNoListLengthErrors() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(LIPIDOMICS_EXAMPLE));
        assertTrue(errorsOf(parser, LogicalErrorType.ItemNumberMismatch).isEmpty(),
            parser.getErrorList()::toString);
    }

    @Test
    void aNullDatabaseIdentifierStandsForTheOneIdentification() throws IOException {
        String file = setCell(resource(LIPIDOMICS_EXAMPLE), FIRST_ROW, "database_identifier", "null");
        MzTabFileParser parser = parse(tempDir, file);
        assertTrue(errorsOf(parser, LogicalErrorType.ItemNumberMismatch).isEmpty(),
            parser.getErrorList()::toString);
    }

    @ParameterizedTest
    @ValueSource(strings = {"chemical_formula", "smiles", "inchi", "chemical_name", "uri",
        "theoretical_neutral_mass"})
    void aNullListBesideOneDatabaseIdentifierIsAccepted(String column) throws IOException {
        String file = setCell(resource(LIPIDOMICS_EXAMPLE), FIRST_ROW, column, "null");
        MzTabFileParser parser = parse(tempDir, file);
        assertTrue(errorsOf(parser, LogicalErrorType.ItemNumberMismatch).isEmpty(),
            parser.getErrorList()::toString);
    }

    @Test
    void aNullDatabaseIdentifierBesideTwoNamesIsStillAnError() throws IOException {
        String file = setCell(resource(LIPIDOMICS_EXAMPLE), FIRST_ROW, "database_identifier", "null");
        file = setCell(file, FIRST_ROW, "chemical_name", "Cer(d18:1/24:0) | Cer(d18:0/24:1)");
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError error = single(parser, LogicalErrorType.ItemNumberMismatch);
        assertTrue(error.getMessage().contains("\"chemical_name\" with \"2\" items"), error::getMessage);
    }

    @Test
    void twoDatabaseIdentifiersBesideOneNameAreStillAnError() throws IOException {
        String file = setCell(resource(LIPIDOMICS_EXAMPLE), FIRST_ROW, "database_identifier",
            "LM:LMSP02010012 | LM:LMSP02010013");
        MzTabFileParser parser = parse(tempDir, file);
        assertTrue(errorsOf(parser, LogicalErrorType.ItemNumberMismatch).stream()
            .anyMatch(e -> e.getMessage().contains("\"chemical_name\" with \"1\" items")),
            parser.getErrorList()::toString);
    }

    /**
     * The model as JSON would give it: {@code [null]} and {@code []} are
     * both written as {@code null} and validate.
     */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aWrittenNullOrEmptyDatabaseIdentifierListValidates(boolean singleNull) throws IOException {
        MzTab mzTab = parse(tempDir, resource(LIPIDOMICS_EXAMPLE)).getMZTabFile();
        mzTab.getSmallMoleculeSummary().get(0).databaseIdentifier(
            singleNull ? Arrays.asList((String) null) : new ArrayList<>());
        MzTabFileParser parser = writeAndParse(mzTab);
        assertTrue(errorsOf(parser, LogicalErrorType.ItemNumberMismatch).isEmpty(),
            parser.getErrorList()::toString);
    }

    /**
     * JSON → TSV → JSON: {@code [null]} comes back as {@code []}, as TSV has
     * one way to write both; the other lists keep their item.
     */
    @Test
    void aJsonRoundTripThroughTsvValidates() throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        MzTab parsed = parse(tempDir, resource(LIPIDOMICS_EXAMPLE)).getMZTabFile();
        parsed.getSmallMoleculeSummary().get(0).databaseIdentifier(Arrays.asList((String) null));
        MzTab fromJson = mapper.readValue(mapper.writeValueAsString(parsed), MzTab.class);
        assertEquals(Arrays.asList((String) null),
            fromJson.getSmallMoleculeSummary().get(0).getDatabaseIdentifier());

        MzTabFileParser parser = writeAndParse(fromJson);
        assertTrue(errorsOf(parser, LogicalErrorType.ItemNumberMismatch).isEmpty(),
            parser.getErrorList()::toString);
        MzTab back = mapper.readValue(mapper.writeValueAsString(parser.getMZTabFile()), MzTab.class);
        SmallMoleculeSummary first = back.getSmallMoleculeSummary().get(0);
        assertEquals(List.of(), first.getDatabaseIdentifier());
        assertEquals(List.of("Cer(d18:1/24:0)"), first.getChemicalName());
        assertEquals(List.of("C42H83NO3"), first.getChemicalFormula());
    }

    private MzTabFileParser writeAndParse(MzTab mzTab) throws IOException {
        Path written = tempDir.resolve("written.mztab");
        new MzTabNonValidatingWriter().write(written, mzTab);
        String content = Files.readString(written);
        assertNotNull(content);
        return parse(tempDir, content);
    }
}
