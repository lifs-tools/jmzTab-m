/*
 * Copyright 2018 LIFS Tools Consortium.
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

import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MzTab;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Assertions;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorOverflowException;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;

/**
 * Utility class to use for parsing of resources that exist in a temporary
 * folder.
 *
 * @see MzTabRawParserTest
 * @see MzTabWriterTest
 * 
 * @author nilshoffmann
 */
public class TestResources {

    public static final String MZTAB_VERSION_HEADER = Metadata.PrefixEnum.MTD + MZTabConstants.TAB_STRING + Metadata.JSON_PROPERTY_MZ_TAB_VERSION + MZTabConstants.TAB_STRING + MZTabConstants.VERSION_MZTAB_M + MZTabConstants.NEW_LINE;

    public static MzTab parseResource(File tf, String resource,
        MZTabErrorType.Level level, Integer expectedErrors) throws URISyntaxException, IOException, MZTabException, MZTabErrorOverflowException {
        return parseResource(tf, resource, level, expectedErrors, false);
    }
    
    public static MzTab parseResource(File tf, String resource,
        MZTabErrorType.Level level, Integer expectedErrors, boolean mzTabMustBeNull) throws URISyntaxException, IOException, MZTabException, MZTabErrorOverflowException {
        File testFile = new File(tf, resource);
        Assertions.assertTrue(testFile.exists() && testFile.isFile());
        MzTabFileParser parser = new MzTabFileParser(testFile);
        parser.parse(System.err, level, 500);
        if (withoutVersionMismatch(parser.getErrorList()).
            size() != expectedErrors) {
            Assertions.fail(parser.getErrorList().
                toString());
        }
        if (parser.getMZTabFile() == null && !mzTabMustBeNull) {
            Assertions.fail(parser.getErrorList().
                toString());
        }
        return parser.getMZTabFile();
    }

    /**
     * The messages without Warn-2072, which a file that declares mzTab-M 2.0
     * gets (#297). Most fixtures declare 2.0.0-M; tests about other checks
     * leave the warning out, and DeclaredVersionTest checks it. Fails if the
     * warning is reported more than once.
     *
     * @param errors the messages of a parse
     * @return the messages other than Warn-2072
     */
    public static List<MZTabError> withoutVersionMismatch(MZTabErrorList errors) {
        List<MZTabError> all = errors.getErrorList();
        long mismatches = all.stream().
            filter(e -> e.getType() == LogicalErrorType.MzTabVersionMismatch).
            count();
        Assertions.assertTrue(mismatches <= 1, errors.toString());
        return all.stream().
            filter(e -> e.getType() != LogicalErrorType.MzTabVersionMismatch).
            collect(Collectors.toList());
    }

}
