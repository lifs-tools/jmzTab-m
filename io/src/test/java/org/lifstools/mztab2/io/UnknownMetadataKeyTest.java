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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.*;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * A metadata key that mzTab-M does not define is a warning, Warn-1049, and
 * only its line is ignored; before, it was Error-1009 and ended the
 * validation (#92).
 */
class UnknownMetadataKeyTest {

    private static final String ANCHOR = "MTD\tsample[1]-description\t";

    @TempDir
    Path tempDir;

    @Test
    void unknownElementIsAWarningAndTheLineIsIgnored() throws IOException {
        MzTabFileParser plain = parse(base());
        MzTabFileParser parser = parse(insertAfter(base(), ANCHOR, "MTD\tlab_notebook\tpage 42"));
        MZTabError e = single(parser, FormatErrorType.MTDUnknownKey);
        assertEquals(MZTabErrorType.Level.Warn, e.getType().getLevel());
        assertEquals(lineOf(insertAfter(base(), ANCHOR, "MTD\tlab_notebook\tpage 42"), "MTD\tlab_notebook"),
            e.getLineNumber());
        assertTrue(e.getMessage().startsWith(
            "The metadata key \"lab_notebook\" is not defined by mzTab-M; the line was ignored."), e.getMessage());
        assertEquals(plain.getErrorList().size() + 1, parser.getErrorList().size(), parser.getErrorList().toString());
        assertNotNull(parser.getMZTabFile(), "a warning keeps the model");
        assertEquals(plain.getMZTabFile().getMetadata(), parser.getMZTabFile().getMetadata());
    }

    @Test
    void unknownPropertyOfAKnownElementIsAWarningWithTheMeantKey() throws IOException {
        MzTabFileParser parser = parse(insertAfter(base(), ANCHOR, "MTD\tsample[1]-descripton\ttypo"));
        MZTabError e = single(parser, FormatErrorType.MTDUnknownKey);
        assertTrue(e.getMessage().contains("\"sample[1]-descripton\""), e.getMessage());
        assertTrue(e.getMessage().endsWith("Did you mean \"description\"?"), e.getMessage());
        assertFalse(parser.getErrorList().hasErrors(), parser.getErrorList().toString());
    }

    @Test
    void misspelledElementNamesTheMeantElement() throws IOException {
        MZTabError e = single(parse(insertAfter(base(), ANCHOR, "MTD\tsampel[1]-description\ttypo")),
            FormatErrorType.MTDUnknownKey);
        assertTrue(e.getMessage().endsWith("Did you mean \"sample\"?"), e.getMessage());
    }

    @Test
    void unknownKeyWithCapitalsIsNotAlsoACaseError() throws IOException {
        MzTabFileParser parser = parse(insertAfter(base(), ANCHOR, "MTD\tLab_Notebook\tpage 42"));
        single(parser, FormatErrorType.MTDUnknownKey);
        assertTrue(errorsOf(parser, FormatErrorType.MTDDefineLabel).isEmpty(), parser.getErrorList().toString());
    }

    @Test
    void knownKeyInTheWrongCaseIsStillAnError() throws IOException {
        MzTabFileParser parser = parse(insertAfter(base(), ANCHOR, "MTD\tSample[1]-Custom[1]\t[, , pH, 7]"));
        assertEquals(1, errorsOf(parser, FormatErrorType.MTDDefineLabel).size(), parser.getErrorList().toString());
        assertTrue(errorsOf(parser, FormatErrorType.MTDUnknownKey).isEmpty(), parser.getErrorList().toString());
    }

    @Test
    void validationGoesOnAfterAnUnknownKey() throws IOException {
        // before #92 the parse ended at the unknown key, so the reference error was not found
        String file = setCell(insertAfter(base(), ANCHOR, "MTD\tlab_notebook\tpage 42"),
            "SML\t1\t", "SMF_ID_REFS", "1 | 9999");
        MzTabFileParser parser = parse(file);
        single(parser, FormatErrorType.MTDUnknownKey);
        single(parser, LogicalErrorType.UnknownRefId);
    }

    @Test
    void elementWithoutPropertyIsStillAnError() throws IOException {
        // not an unknown key, but a known element whose property is missing
        MzTabFileParser parser = parse(insertAfter(base(), ANCHOR, "MTD\tsmall_molecule\tx"));
        assertTrue(parser.getErrorList().hasErrors(), parser.getErrorList().toString());
        assertTrue(errorsOf(parser, FormatErrorType.MTDUnknownKey).isEmpty(), parser.getErrorList().toString());
    }

    private String base() throws IOException {
        return resource(LIPIDOMICS_EXAMPLE);
    }

    private MzTabFileParser parse(String content) throws IOException {
        return FixtureEdits.parse(tempDir, content);
    }
}
