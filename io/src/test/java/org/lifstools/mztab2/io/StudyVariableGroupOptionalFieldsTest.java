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
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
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
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.removeLine;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.StudyVariableGroup;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The description and the type of a study variable group are optional in
 * mzTab-M 2.1 (#386): a group without description is valid, and a type that
 * is not a STATO term is Warn-2103, not Error-2008.
 */
public class StudyVariableGroupOptionalFieldsTest {

    private static final String FIXTURE = "/metabolomics/study-variable-group.mztab";
    private static final String DESCRIPTION = "MTD\tstudy_variable_group[1]-description";
    private static final String TYPE = "MTD\tstudy_variable_group[1]-type";

    @TempDir
    Path tempDir;

    private static String fixture() throws IOException {
        return resource(FIXTURE).replace("MTD\tmzTab-version\t2.0.0-M",
            "MTD\tmzTab-version\t2.1.0-M");
    }

    private static String withType(String type) throws IOException {
        String file = removeLine(fixture(), TYPE);
        return FixtureEdits.insertAfter(file, DESCRIPTION, TYPE + "\t" + type);
    }

    private static List<MZTabError> errors(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream().
            filter(e -> e.getType().getLevel() == MZTabErrorType.Level.Error).
            toList();
    }

    @Test
    void theFixtureHasNoMessageAboutItsGroup() throws IOException {
        MzTabFileParser parser = parse(tempDir, fixture());
        assertEquals(List.of(), errors(parser), parser.getErrorList().toString());
        assertTrue(errorsOf(parser, LogicalErrorType.StudyVariableGroupTypeNotStato).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aGroupWithoutDescriptionIsValid() throws IOException {
        String file = removeLine(fixture(), DESCRIPTION);
        MzTabFileParser parser = parse(tempDir, file);
        assertEquals(List.of(), errors(parser), parser.getErrorList().toString());
        assertTrue(errorsOf(parser, LogicalErrorType.NotDefineInMetadata).isEmpty(),
            parser.getErrorList().toString());
        MzTab mzTab = parser.getMZTabFile();
        assertNotNull(mzTab, parser.getErrorList().toString());
        StudyVariableGroup group = mzTab.getMetadata().getStudyVariableGroup().get(0);
        assertNull(group.getDescription());

        // written back without a description line, and read again without errors
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8)) {
            new MzTabNonValidatingWriter().write(writer, mzTab);
        }
        String written = out.toString(StandardCharsets.UTF_8);
        assertTrue(written.contains("MTD\tstudy_variable_group[1]\t"), written);
        assertFalse(written.contains("study_variable_group[1]-description"), written);
        MzTabFileParser reread = parse(tempDir, written);
        assertEquals(List.of(), errors(reread), reread.getErrorList().toString());
    }

    @Test
    void aStatoTypeOtherThanTheExamplesIsNotReported() throws IOException {
        MzTabFileParser parser = parse(tempDir,
            withType("[STATO, STATO:0000228, ordinal variable, ]"));
        assertEquals(List.of(), errors(parser), parser.getErrorList().toString());
        assertTrue(errorsOf(parser, LogicalErrorType.StudyVariableGroupTypeNotStato).isEmpty(),
            parser.getErrorList().toString());
    }

    @Test
    void aTypeThatIsNotAStatoTermIsAWarning() throws IOException {
        for (String type : List.of("[OBI, OBI:0000750, study design independent variable, ]",
            "[, , categorical, ]")) {
            String file = withType(type);
            MzTabFileParser parser = parse(tempDir, file);
            assertEquals(List.of(), errors(parser), parser.getErrorList().toString());

            MZTabError warning = single(parser, LogicalErrorType.StudyVariableGroupTypeNotStato);
            assertEquals(2103, warning.getType().getCode());
            assertEquals(MZTabErrorType.Level.Warn, warning.getType().getLevel());
            assertTrue(warning.getMessage().startsWith(
                "\"study_variable_group[1]-type\" is [") && warning.getMessage().contains(
                "not a term of the STATO ontology"), warning.getMessage());
            assertEquals(lineOf(file, TYPE), warning.getLineNumber(), warning.toString());
            assertNotNull(parser.getMZTabFile(), parser.getErrorList().toString());
        }
    }
}
