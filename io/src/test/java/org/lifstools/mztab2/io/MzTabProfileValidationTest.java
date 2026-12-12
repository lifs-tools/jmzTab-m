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
import org.lifstools.mztab2.test.utils.ClassPathFile;
import static org.lifstools.mztab2.test.utils.ClassPathFile.PROFILE_FORBIDDEN_TABLE;
import static org.lifstools.mztab2.test.utils.ClassPathFile.PROFILE_LEGACY_MFE;
import static org.lifstools.mztab2.test.utils.ClassPathFile.PROFILE_M;
import static org.lifstools.mztab2.test.utils.ClassPathFile.PROFILE_MF;
import static org.lifstools.mztab2.test.utils.ClassPathFile.PROFILE_MFE;
import static org.lifstools.mztab2.test.utils.ClassPathFile.PROFILE_MS;
import static org.lifstools.mztab2.test.utils.ClassPathFile.PROFILE_MISSING_TABLE;
import org.lifstools.mztab2.test.utils.ExtractClassPathFiles;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * mzTab-M 2.1 profiles in files that declare mzTab-M 2.0 are errors in
 * jmzTab-m 1.0.x (Error-2090, #297); jmzTab-m 2.1 validates the profiles.
 *
 * @author nilshoffmann
 */
public class MzTabProfileValidationTest {

    @RegisterExtension
    static final ExtractClassPathFiles EXTRACT_FILES = new ExtractClassPathFiles(
            PROFILE_M,
            PROFILE_MS,
            PROFILE_MF,
            PROFILE_MFE,
            PROFILE_LEGACY_MFE,
            PROFILE_FORBIDDEN_TABLE,
            PROFILE_MISSING_TABLE
    );

    private MzTabFileParser parse(ClassPathFile resource, MZTabErrorType.Level level) throws IOException {
        File testFile = new File(EXTRACT_FILES.getBaseDir(), resource.fileName());
        Assertions.assertTrue(testFile.exists() && testFile.isFile());
        MzTabFileParser parser = new MzTabFileParser(testFile);
        parser.parse(System.err, level, 500);
        return parser;
    }

    private boolean containsType(MZTabErrorList errorList, MZTabErrorType type) {
        for (int i = 0; i < errorList.size(); i++) {
            if (errorList.getError(i).getType() == type) {
                return true;
            }
        }
        return false;
    }

    private long count21Content(MZTabErrorList errorList) {
        long n = 0;
        for (int i = 0; i < errorList.size(); i++) {
            if (errorList.getError(i).getType() == LogicalErrorType.MzTab21Content) {
                n++;
            }
        }
        return n;
    }

    /*
     * jmzTab-m 1.0.x validates mzTab-M 2.0 strictly (#297). These fixtures
     * declare 2.0.0-M but use mzTab-M 2.1 profiles: an mzTab-profile line, a
     * profile without the small molecule summary section, or both. The
     * mzTab-profile line is an Error-2090; the missing small molecule summary
     * section, which mzTab-M 2.0 requires, is an Error-2036 (#422). The file is
     * not read into a model.
     */

    @Test
    public void testProfileMOnlyIsRejected() throws Exception {
        // mzTab-profile and no SML section
        MzTabFileParser parser = parse(PROFILE_M, MZTabErrorType.Level.Warn);
        Assertions.assertEquals(1, count21Content(parser.getErrorList()),
                parser.getErrorList().toString());
        Assertions.assertTrue(containsType(parser.getErrorList(),
                LogicalErrorType.NoSmallMoleculeSummarySection), parser.getErrorList().toString());
        Assertions.assertNull(parser.getMZTabFile());
    }

    @Test
    public void testProfileMSIsRejected() throws Exception {
        // mzTab-profile; the SML section is present
        MzTabFileParser parser = parse(PROFILE_MS, MZTabErrorType.Level.Warn);
        Assertions.assertEquals(1, count21Content(parser.getErrorList()),
                parser.getErrorList().toString());
        Assertions.assertNull(parser.getMZTabFile());
    }

    @Test
    public void testProfileMFIsRejected() throws Exception {
        MzTabFileParser parser = parse(PROFILE_MF, MZTabErrorType.Level.Warn);
        Assertions.assertEquals(1, count21Content(parser.getErrorList()),
                parser.getErrorList().toString());
        Assertions.assertTrue(containsType(parser.getErrorList(),
                LogicalErrorType.NoSmallMoleculeSummarySection), parser.getErrorList().toString());
        Assertions.assertNull(parser.getMZTabFile());
    }

    @Test
    public void testProfileMFEIsRejected() throws Exception {
        MzTabFileParser parser = parse(PROFILE_MFE, MZTabErrorType.Level.Warn);
        Assertions.assertEquals(1, count21Content(parser.getErrorList()),
                parser.getErrorList().toString());
        Assertions.assertTrue(containsType(parser.getErrorList(),
                LogicalErrorType.NoSmallMoleculeSummarySection), parser.getErrorList().toString());
        Assertions.assertNull(parser.getMZTabFile());
    }

    @Test
    public void testLegacyFileWithoutSmlIsRejected() throws Exception {
        // no mzTab-profile line, but no SML section either: Error-2036 with
        // the wording of mzTab-M 2.0, no Error-2090 (#422)
        MzTabFileParser parser = parse(PROFILE_LEGACY_MFE, MZTabErrorType.Level.Info);
        MZTabErrorList errorList = parser.getErrorList();
        Assertions.assertEquals(0, count21Content(errorList), errorList.toString());
        Assertions.assertTrue(containsType(errorList,
                LogicalErrorType.NoSmallMoleculeSummarySection), errorList.toString());
        Assertions.assertFalse(containsType(errorList, LogicalErrorType.ProfileInferred),
                errorList.toString());
        Assertions.assertNull(parser.getMZTabFile());
    }

    @Test
    public void testForbiddenTableFileIsRejected() throws Exception {
        // Declares M+F but contains a small molecule summary section: the
        // profile line alone is an error in mzTab-M 2.0.
        MzTabFileParser parser = parse(PROFILE_FORBIDDEN_TABLE, MZTabErrorType.Level.Error);
        Assertions.assertEquals(1, count21Content(parser.getErrorList()),
                parser.getErrorList().toString());
    }

    @Test
    public void testMissingTableFileIsRejected() throws Exception {
        // Declares M+S+F+E but is missing the small molecule evidence section.
        MzTabFileParser parser = parse(PROFILE_MISSING_TABLE, MZTabErrorType.Level.Error);
        Assertions.assertEquals(1, count21Content(parser.getErrorList()),
                parser.getErrorList().toString());
    }
}
