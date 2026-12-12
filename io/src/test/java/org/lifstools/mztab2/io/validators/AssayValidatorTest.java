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

import org.lifstools.mztab2.io.validators.AssayValidator;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.Metadata;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 *
 * @author nilshoffmann
 */
public class AssayValidatorTest {

    /**
     * Test of validateRefine method for null Assay, of class AssayValidator.
     */
    @Test
    public void testValidateRefineNullAssay() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();
        AssayValidator instance = new AssayValidator();
        List<MZTabError> expResult = Arrays.asList(new MZTabError(
                LogicalErrorType.NotDefineInMetadata, -1,
                Metadata.JSON_PROPERTY_ASSAY + ""));
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(expResult.size(), result.size());
        assertEquals(expResult.get(0).toString(), result.get(0).toString());
    }
    
    /**
     * The assay name is mandatory (#250). A defined assay without a name line
     * is reported as a missing name, at the first line of the assay (#336).
     */
    @Test
    public void testValidateMissingName() {
        Metadata metadata = new Metadata().mzTabVersion("2.1.0-M");
        MZTabParserContext parserContext = new MZTabParserContext();
        metadata.addAssayItem(new Assay().id(1).addMsRunRefItem(new MsRun().id(1)));
        parserContext.addAssay(metadata, metadata.getAssay().get(0));
        parserContext.addAssayLine(1, 30);
        parserContext.addAssayLine(1, 31); // only the first line counts
        AssayValidator instance = new AssayValidator();
        List<MZTabError> expResult = Arrays.asList(new MZTabError(
                LogicalErrorType.AssayNameMissing, 30,
                Metadata.JSON_PROPERTY_ASSAY + "[1]", Metadata.JSON_PROPERTY_ASSAY + "[1]"));
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(expResult.size(), result.size(), result.toString());
        assertEquals(expResult.get(0).toString(), result.get(0).toString());
        assertEquals(30, result.get(0).getLineNumber());
        assertEquals("assay[1]", result.get(0).getLocation().getMetadataKey());
        assertEquals("assay", result.get(0).getLocation().getMetadataGroup());
    }

    /**
     * An mzTab-M 2.0 file without an assay name gets the same message as a
     * 2.1 file (#336).
     */
    @Test
    public void testValidateMissingName20() {
        Metadata metadata = new Metadata().mzTabVersion("2.0.0-M");
        MZTabParserContext parserContext = new MZTabParserContext();
        metadata.addAssayItem(new Assay().id(1).addMsRunRefItem(new MsRun().id(1)));
        parserContext.addAssay(metadata, metadata.getAssay().get(0));
        parserContext.addAssayLine(1, 30);
        AssayValidator instance = new AssayValidator();
        List<MZTabError> expResult = Arrays.asList(new MZTabError(
                LogicalErrorType.AssayNameMissing, 30,
                Metadata.JSON_PROPERTY_ASSAY + "[1]", Metadata.JSON_PROPERTY_ASSAY + "[1]"));
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(expResult.size(), result.size(), result.toString());
        assertEquals(expResult.get(0).toString(), result.get(0).toString());
        assertEquals(30, result.get(0).getLineNumber());
        assertEquals("assay[1]", result.get(0).getLocation().getMetadataKey());
    }

    /**
     * Named assays with an ms run give no message.
     */
    @Test
    public void testValidateAllNamed() {
        Metadata metadata = new Metadata().mzTabVersion("2.1.0-M");
        MZTabParserContext parserContext = new MZTabParserContext();
        parserContext.addAssay(metadata, new Assay().id(1).name("Assay 1").addMsRunRefItem(new MsRun().id(1)));
        parserContext.addAssay(metadata, new Assay().id(2).name("Assay 2").addMsRunRefItem(new MsRun().id(2)));
        List<MZTabError> result = new AssayValidator().validateRefine(metadata, parserContext);
        assertTrue(result.isEmpty(), result.toString());
    }

    /**
     * Test of validateRefine method for assay requiring a linked ms run, of
     * class AssayValidator.
     */
    @Test
    public void testValidateRefineAssayHasMsRun() {
        Metadata metadata = new Metadata();
        MZTabParserContext parserContext = new MZTabParserContext();
        metadata.addAssayItem(new Assay().id(1).name("Assay 1"));
        assertEquals(1, metadata.getAssay().size());
        parserContext.addAssay(metadata, metadata.getAssay().get(0));
        AssayValidator instance = new AssayValidator();
        List<MZTabError> expResult = Arrays.asList(
                new MZTabError(
                        LogicalErrorType.NotDefineInMetadata, -1,
                        Metadata.JSON_PROPERTY_ASSAY + "[" + 1 + "]-" + Assay.JSON_PROPERTY_MS_RUN_REF)
        );
        List<MZTabError> result = instance.validateRefine(metadata, parserContext);
        assertEquals(expResult.size(), result.size());
        assertEquals(expResult.get(0).toString(), result.get(0).toString());
    }


    private static final String FILE_21 = "/metabolomics/official-profile-m.mztab";
    private static final String FILE_20 = "/metabolomics/minimal-m-2.0.mztab";

    @TempDir
    Path tempDir;

    /**
     * 2.1 file, assay[1] with sample_ref and ms_run_ref but without its name
     * line: the missing name is reported at the first line of assay[1], and
     * assay[1] is not reported as undefined (#336).
     */
    @Test
    public void testParseMissingName21() throws IOException {
        List<String> lines = read(FILE_21, l -> l.startsWith("MTD\tassay[1]\t") ? null : l);
        int firstAssayLine = lines.indexOf("MTD\tassay[1]-sample_ref\tsample[1]") + 1;
        assertTrue(firstAssayLine > 0);

        List<MZTabError> errors = parse(lines);
        List<MZTabError> missing = ofType(errors, LogicalErrorType.AssayNameMissing);
        assertEquals(1, missing.size(), errors.toString());
        MZTabError e = missing.get(0);
        assertEquals(2088, e.getType().getCode());
        assertEquals(MZTabErrorType.Level.Error, e.getType().getLevel());
        assertEquals("The name of assay[1] is missing; add the line MTD<tab>assay[1]<tab><name>.", e.getMessage());
        assertEquals(firstAssayLine, e.getLineNumber());
        assertEquals("assay[1]", e.getLocation().getMetadataKey());
        assertEquals("assay", e.getLocation().getMetadataGroup());
        assertTrue(ofType(errors, LogicalErrorType.NotDefineInMetadata).stream()
            .noneMatch(err -> err.getMessage().contains("assay[1]")), errors.toString());
    }

    /**
     * 2.1 file with all assays named: no missing name.
     */
    @Test
    public void testParseAllNamed21() throws IOException {
        List<MZTabError> errors = parse(read(FILE_21, UnaryOperator.identity()));
        assertTrue(ofType(errors, LogicalErrorType.AssayNameMissing).isEmpty(), errors.toString());
        assertTrue(ofType(errors, LogicalErrorType.NotDefineInMetadata).isEmpty(), errors.toString());
    }

    /**
     * A reference to an assay that is never defined is still Error-2008.
     */
    @Test
    public void testParseUndefinedAssayReference() throws IOException {
        List<MZTabError> errors = parse(read(FILE_21, l -> l.equals("MTD\tstudy_variable[1]-assay_refs\tassay[1]")
            ? "MTD\tstudy_variable[1]-assay_refs\tassay[1]|assay[2]" : l));
        List<MZTabError> undefined = ofType(errors, LogicalErrorType.NotDefineInMetadata);
        assertEquals(1, undefined.size(), errors.toString());
        assertEquals(new MZTabError(LogicalErrorType.NotDefineInMetadata, -1,
            "study_variable[1]-assay_refs\tassay[2]").getMessage(), undefined.get(0).getMessage());
        assertTrue(ofType(errors, LogicalErrorType.AssayNameMissing).isEmpty(), errors.toString());
    }

    /**
     * 2.0 file without an assay name line: Error-2088 at the first line of
     * the assay, as for 2.1, and no Error-2008 for it; Warn-2072 as before
     * (#336).
     */
    @Test
    public void testParseMissingName20() throws IOException {
        List<String> lines = read(FILE_20, l -> l.startsWith("MTD\tassay[1]\t") ? null : l);
        int firstAssayLine = lines.indexOf("MTD\tassay[1]-sample_ref\tsample[1]") + 1;
        assertTrue(firstAssayLine > 0);

        List<MZTabError> errors = parse(lines);
        List<MZTabError> missing = ofType(errors, LogicalErrorType.AssayNameMissing);
        assertEquals(1, missing.size(), errors.toString());
        MZTabError e = missing.get(0);
        assertEquals("The name of assay[1] is missing; add the line MTD<tab>assay[1]<tab><name>.", e.getMessage());
        assertEquals(firstAssayLine, e.getLineNumber());
        assertEquals("assay[1]", e.getLocation().getMetadataKey());
        assertTrue(ofType(errors, LogicalErrorType.NotDefineInMetadata).stream()
            .noneMatch(err -> err.getMessage().contains("assay[1]")), errors.toString());
        assertEquals(1, ofType(errors, LogicalErrorType.MzTabVersionMismatch).size(), errors.toString());
    }

    /**
     * The lines of the resource, each mapped; lines mapped to null are left out.
     */
    private List<String> read(String resource, UnaryOperator<String> map) throws IOException {
        List<String> lines = new ArrayList<>();
        try (InputStream is = getClass().getResourceAsStream(resource)) {
            assertNotNull(is, "Missing test resource " + resource);
            for (String line : new String(is.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String mapped = map.apply(line);
                if (mapped != null) {
                    lines.add(mapped);
                }
            }
        }
        return lines;
    }

    private List<MZTabError> parse(List<String> lines) throws IOException {
        Path file = tempDir.resolve("assay.mztab");
        Files.write(file, lines, StandardCharsets.UTF_8);
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        return parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1000).getErrorList();
    }

    private static List<MZTabError> ofType(List<MZTabError> errors, MZTabErrorType type) {
        return errors.stream().filter(e -> e.getType() == type).toList();
    }

}
