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
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * The SMF table has abundance_assay[1-n] only; study variable abundances are
 * SML columns. An SFH abundance_study_variable or
 * abundance_variation_study_variable column is Error-2034, not accepted and
 * dropped silently (#411).
 */
public class SfhStudyVariableColumnsTest {

    private static final String FIXTURE = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    /** The fixture with two study variable columns at the end of the SFH header and of each SMF row. */
    private static String withStudyVariableColumns() throws IOException {
        return resource(FIXTURE).lines().map(l -> {
            if (l.startsWith("SFH\t")) {
                return l + "\tabundance_study_variable[1]\tabundance_variation_study_variable[1]";
            } else if (l.startsWith("SMF\t")) {
                return l + "\t100\t0.1";
            }
            return l;
        }).collect(Collectors.joining("\n", "", "\n"));
    }

    @Test
    void theFixtureHasNoInvalidColumn() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(FIXTURE));
        assertTrue(errorsOf(parser, LogicalErrorType.ColumnNotValid).isEmpty(),
            parser.getErrorList()::toString);
    }

    @Test
    void studyVariableColumnsInTheSfhAreErrors() throws IOException {
        String file = withStudyVariableColumns();
        MzTabFileParser parser = parse(tempDir, file);
        List<MZTabError> errors = errorsOf(parser, LogicalErrorType.ColumnNotValid);
        assertEquals(2, errors.size(), parser.getErrorList()::toString);
        assertEquals(List.of("abundance_study_variable[1]", "abundance_variation_study_variable[1]"),
            errors.stream().map(MZTabError::getColumn).toList());
        int sfh = lineOf(file, "SFH\t");
        assertTrue(errors.stream().allMatch(e -> e.getLineNumber() == sfh), errors::toString);
        assertTrue(errors.get(0).getMessage().contains("abundance_study_variable[1]"),
            errors.get(0)::getMessage);
    }

    @Test
    void theRowsAreStillValidated() throws IOException {
        String file = withStudyVariableColumns();
        MzTabFileParser parser = parse(tempDir, file);
        int smf = lineOf(file, "SMF\t");
        assertTrue(parser.getErrorList().getErrorList().stream()
            .noneMatch(e -> e.getLineNumber() >= smf && e.getLineNumber() <= smf + 1),
            parser.getErrorList()::toString);
    }
}
