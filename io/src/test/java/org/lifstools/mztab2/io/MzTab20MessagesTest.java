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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.removeLine;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * jmzTab-m 1.0.x validates mzTab-M 2.0, which has neither mzTab-profile nor
 * study_variable_group[1-n], and which requires the small molecule summary
 * section: 2.0 files get no messages about these mzTab-M 2.1 concepts
 * (#422).
 */
public class MzTab20MessagesTest {

    private static final String BASE = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @Test
    void aValidFileGetsNoInferredProfile() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(BASE));
        assertTrue(parser.getErrorList().isEmpty(), parser.getErrorList()::toString);
        assertNotNull(parser.getMZTabFile());
    }

    @Test
    void aFileWithoutSummarySectionGetsA20Message() throws IOException {
        String file = removeLine(removeLine(resource(BASE), "SMH\t"), "SML\t");
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError missing = single(parser, LogicalErrorType.NoSmallMoleculeSummarySection);
        assertEquals(2036, missing.getType().getCode());
        assertTrue(missing.getMessage().contains("mzTab-M 2.0.0-M, which requires a small "
            + "molecule summary (SML) section"), missing.getMessage());
        assertTrue(parser.getErrorList().getErrorList().stream().noneMatch(
            e -> e.getType() == LogicalErrorType.MzTab21Content
            || e.getType() == LogicalErrorType.ProfileInferred), parser.getErrorList()::toString);
        assertNull(parser.getMZTabFile());
    }

    @Test
    void aStudyVariableGroupIsReportedButNotChecked() throws IOException {
        // a group without description and study_variable_refs, which the
        // group checks of mzTab-M 2.1 would report as well
        String file = insertAfter(resource(BASE), "MTD\tstudy_variable[2]-variation_function",
            "MTD\tstudy_variable_group[1]\t[,,treatment,]");
        MzTabFileParser parser = parse(tempDir, file);
        List<MZTabError> errors = parser.getErrorList().getErrorList();
        assertEquals(1, errors.size(), parser.getErrorList()::toString);
        assertEquals(LogicalErrorType.MzTab21Content, errors.get(0).getType());
        assertEquals("study_variable_group[1]", errors.get(0).getLocation().getMetadataKey());
    }
}
