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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.IntConsumer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.*;
import org.lifstools.mztab2.model.ValidationLocation.SectionEnum;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * An unexpected exception of the parser is reported as Error-2087
 * ParserFailure, never as a problem of the file and never as a crash.
 */
class ParserFailureTest {

    @TempDir
    Path tempDir;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    private MzTabFileParser parseFailingAt(String content, int stage, RuntimeException e)
        throws IOException {
        Path file = Files.writeString(tempDir.resolve("test.mztab"), content);
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        parser.stageHook(at -> {
            if (at == stage) {
                throw e;
            }
        });
        parser.parse(out, MZTabErrorType.Level.Info, 500);
        return parser;
    }

    private String printed() {
        return out.toString(StandardCharsets.UTF_8);
    }

    @Test
    void lineFailureIsParserFailure() throws IOException {
        // an error at line 3, then the failure at line 5
        String file = insertAfter(resource(LIPIDOMICS_EXAMPLE), "MTD\tmzTab-version\t",
            "MTD\tcontact[1]-email\tnot an address");
        MzTabFileParser parser = parseFailingAt(file, 5, new IllegalStateException("boom"));
        MZTabError failure = single(parser, LogicalErrorType.ParserFailure);
        assertEquals(5, failure.getLineNumber());
        assertEquals(2087, failure.getType().getCode());
        assertEquals(MZTabErrorType.Level.Error, failure.getType().getLevel());
        assertTrue(failure.getMessage().contains("IllegalStateException"), failure.getMessage());
        assertTrue(failure.getMessage().contains("boom"), failure.getMessage());
        assertTrue(failure.getMessage().contains("ParserFailureTest"), failure.getMessage());
        assertEquals(1, errorsOf(parser, FormatErrorType.Email).size(), "the error before it is kept");
        assertFalse(printed().contains("\tat "), "no stack trace: " + printed());
    }

    @Test
    void npeIsParserFailureNotEmptyCell() throws IOException {
        MzTabFileParser parser = parseFailingAt(resource(LIPIDOMICS_EXAMPLE), 4,
            new NullPointerException());
        MZTabError failure = single(parser, LogicalErrorType.ParserFailure);
        assertTrue(failure.getMessage().contains("NullPointerException: no message"),
            failure.getMessage());
        assertTrue(errorsOf(parser, LogicalErrorType.NULL).isEmpty());
    }

    @Test
    void afterLinesFailureIsParserFailure() throws IOException {
        MzTabFileParser parser = parseFailingAt(resource(LIPIDOMICS_EXAMPLE),
            MzTabFileParser.STAGE_AFTER_LINES, new IllegalArgumentException("late"));
        MZTabError failure = single(parser, LogicalErrorType.ParserFailure);
        assertEquals(-1, failure.getLineNumber());
        assertEquals(SectionEnum.MTD, failure.getLocation().getSection());
        assertTrue(printed().contains("[Error-2087] metadata section: "), printed());
    }

    @Test
    void refineFailureIsParserFailure() throws IOException {
        MzTabFileParser parser = parseFailingAt(resource(LIPIDOMICS_EXAMPLE),
            MzTabFileParser.STAGE_REFINE, new IllegalArgumentException("refine"));
        single(parser, LogicalErrorType.ParserFailure);
        assertTrue(parser.getMZTabFile() != null, "the model built before refine() is kept");
    }

    @Test
    void overflowIsNotAParserFailure() throws IOException {
        String file = insertAfter(insertAfter(resource(LIPIDOMICS_EXAMPLE),
            "MTD\tmzTab-version\t", "MTD\tcontact[1]-email\tnot an address"),
            "MTD\tmzTab-version\t", "MTD\tcontact[2]-email\talso not an address");
        Path path = Files.writeString(tempDir.resolve("overflow.mztab"), file);
        MzTabFileParser parser = new MzTabFileParser(path.toFile());
        parser.parse(out, MZTabErrorType.Level.Info, 1);
        assertTrue(errorsOf(parser, LogicalErrorType.ParserFailure).isEmpty(),
            parser.getErrorList().toString());
        assertTrue(printed().contains("Error Overflow"), printed());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
        "MTD\tcolunit-small_molecule_evidence\t", "SML\t"})
    void mzTab10SectionIsALinePrefixError(String after) throws IOException {
        // a protein table of mzTab 1.0 is not part of mzTab-M: before or after
        // the small molecule tables, a file error at its line
        String file = insertAfter(resource(LIPIDOMICS_EXAMPLE), after, "PRH\taccession\tdescription");
        Path path = Files.writeString(tempDir.resolve("prh.mztab"), file);
        MzTabFileParser parser = new MzTabFileParser(path.toFile());
        parser.parse(out, MZTabErrorType.Level.Info, 500);
        assertTrue(errorsOf(parser, LogicalErrorType.ParserFailure).isEmpty(), printed());
        assertTrue(errorsOf(parser, LogicalErrorType.LineOrder).isEmpty(), printed());
        MZTabError prefix = single(parser, FormatErrorType.LinePrefix);
        assertEquals(lineOf(file, "PRH\t"), prefix.getLineNumber());
    }
}
