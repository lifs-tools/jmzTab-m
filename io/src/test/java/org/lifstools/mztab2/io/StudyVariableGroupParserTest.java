/*
 * Copyright 2024 LIFS Tools Consortium.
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

import java.io.File;
import java.io.IOException;
import java.util.List;
import static org.lifstools.mztab2.test.utils.ClassPathFile.STUDY_VARIABLE_GROUP;
import static org.lifstools.mztab2.test.utils.ClassPathFile.STUDY_VARIABLE_GROUP_OFFICIAL_EXAMPLE;
import org.lifstools.mztab2.test.utils.ExtractClassPathFiles;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import java.util.stream.Collectors;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * study_variable_group[1-n] came with mzTab-M 2.1; jmzTab-m 1.0.x validates
 * mzTab-M 2.0 and rejects it (#297).
 *
 * @author nilshoffmann
 */
public class StudyVariableGroupParserTest {

    @RegisterExtension
    static final ExtractClassPathFiles EXTRACT_FILES = new ExtractClassPathFiles(
            STUDY_VARIABLE_GROUP,
            STUDY_VARIABLE_GROUP_OFFICIAL_EXAMPLE);

    private MzTabFileParser parse(String fileName, MZTabErrorType.Level level) throws IOException {
        File testFile = new File(EXTRACT_FILES.getBaseDir(), fileName);
        Assertions.assertTrue(testFile.exists() && testFile.isFile());
        MzTabFileParser parser = new MzTabFileParser(testFile);
        parser.parse(System.err, level, 500);
        return parser;
    }

    /**
     * study-variable-group.mztab declares 2.0.0-M and defines one
     * study_variable_group, which mzTab-M 2.1 introduced: Error-2090 (#297).
     */
    @Test
    public void testStudyVariableGroupIn20FileIsRejected() throws Exception {
        MzTabFileParser parser = parse(STUDY_VARIABLE_GROUP.fileName(),
            MZTabErrorType.Level.Warn);
        List<MZTabError> content = parser.getErrorList().getErrorList().stream().
            filter(e -> e.getType() == LogicalErrorType.MzTab21Content).
            collect(Collectors.toList());
        Assertions.assertEquals(1, content.size(), parser.getErrorList().toString());
        Assertions.assertEquals("study_variable_group[1]",
            content.get(0).getLocation().getMetadataKey());
        Assertions.assertNull(parser.getMZTabFile());
    }

    /**
     * The official example declares 2.1.0-M, which jmzTab-m 1.0.x does not
     * validate (#297): Error-2072 at the version line, and nothing else.
     */
    @Test
    public void testOfficialExampleIsRejected() throws Exception {
        MzTabFileParser parser = parse(STUDY_VARIABLE_GROUP_OFFICIAL_EXAMPLE.fileName(),
            MZTabErrorType.Level.Warn);
        Assertions.assertEquals(1, parser.getErrorList().size(),
            parser.getErrorList().toString());
        Assertions.assertEquals(LogicalErrorType.MzTabVersionMismatch,
            parser.getErrorList().getError(0).getType());
        Assertions.assertNull(parser.getMZTabFile());
    }
}
