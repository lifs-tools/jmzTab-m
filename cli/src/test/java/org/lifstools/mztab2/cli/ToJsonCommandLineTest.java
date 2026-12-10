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
package org.lifstools.mztab2.cli;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.model.MzTab;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

import static org.junit.jupiter.api.Assertions.*;

/**
 * --toJson writes the model only after a validation without errors (#285).
 */
public class ToJsonCommandLineTest {

    /** A file without errors, on master and 1.0.x. */
    private static final String VALID = "/metabolomics/lipidomics-example.mzTab";

    @TempDir
    Path tempDir;

    private static final class Parsed {

        final MzTab model;
        final MZTabErrorList errors;

        Parsed(MzTabFileParser parser, MZTabErrorList errors) {
            this.model = parser.getMZTabFile();
            this.errors = errors;
        }
    }

    private Parsed parse(String content) throws IOException {
        Path file = Files.writeString(tempDir.resolve("in.mztab"), content, StandardCharsets.UTF_8);
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        MZTabErrorList errors = parser.parse(new PrintStream(new ByteArrayOutputStream(), true, "UTF-8"),
            MZTabErrorType.Level.Info);
        return new Parsed(parser, errors);
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = ToJsonCommandLineTest.class.getResourceAsStream(name)) {
            assertNotNull(in, "Missing test resource " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    public void writesJsonAfterWarnings() throws IOException {
        Parsed p = parse(resource(VALID));
        assertFalse(p.errors.hasErrors(), p.errors.toString());
        p.errors.add(new MZTabError(FormatErrorType.ParamCvLabelMismatch, 1,
            "instrument", "Q Exactive", "MS", "PSI-MS:1001911", "PSI-MS"));
        File json = tempDir.resolve("out.json").toFile();

        assertFalse(MZTabCommandLine.writeJson(json, p.model, p.errors));
        MzTab read = MZTabCommandLine.createJsonMapper().readValue(json, MzTab.class);
        assertNotNull(read);
        assertFalse(read.getSmallMoleculeSummary().isEmpty());
    }

    @Test
    public void writesNoJsonAfterAnError() throws IOException {
        // an unknown SML column: the summary table cannot be read
        String broken = resource(VALID).replaceFirst("\tchemical_formula\t", "\tchemical_formulae\t");
        Parsed p = parse(broken);
        assertTrue(p.errors.hasErrors(), "the file should give an error");
        File json = tempDir.resolve("out.json").toFile();

        assertTrue(MZTabCommandLine.writeJson(json, p.model, p.errors));
        assertFalse(json.exists(), "no JSON may be written after an error");
    }

    @Test
    public void writesNoJsonWithoutAModel() throws IOException {
        File json = tempDir.resolve("out.json").toFile();
        assertTrue(MZTabCommandLine.writeJson(json, null, new MZTabErrorList()));
        assertFalse(json.exists());
    }

    @Test
    public void reportsAFailedWriteAsFailure() throws IOException {
        Parsed p = parse(resource(VALID));
        // a directory cannot be written as a file
        File json = Files.createDirectory(tempDir.resolve("out.json")).toFile();
        assertTrue(MZTabCommandLine.writeJson(json, p.model, p.errors));
    }
}
