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
package org.lifstools.mztab2.validation;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.test.utils.ClassPathFile;
import org.lifstools.mztab2.test.utils.ExtractClassPathFiles;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The bean constraints of the model follow mzTab-M 2.1 (#300): the tables and
 * the profile-dependent metadata are optional in the model, and the parser
 * and validator check them by profile. So the bean validator does not report
 * them for a file of any profile.
 * <p>
 * The bean validator reports other constraints that these files do not meet,
 * e.g. a parameter without a value (#306); those are not checked here.
 */
public class ProfileBeanValidationTest {

    /**
     * The property paths of the elements that mzTab-M 2.1 makes optional or
     * profile-dependent; bean violations are reported as "path: message".
     */
    private static final List<String> PROFILE_DEPENDENT = List.of(
        "smallMoleculeSummary", "smallMoleculeFeature", "smallMoleculeEvidence",
        "metadata.fileDescription", "metadata.quantificationMethod",
        "metadata.smallMoleculeQuantificationUnit",
        "metadata.smallMoleculeFeatureQuantificationUnit",
        "metadata.database", "metadata.idConfidenceMeasure");

    private static List<String> profileDependentViolations(MzTab mzTab) {
        return new MzTabBeanValidator().validate(mzTab).stream().
            map(ValidationMessage::getMessage).
            filter(m -> PROFILE_DEPENDENT.stream().anyMatch(p -> m.startsWith(p + ":"))).
            collect(Collectors.toList());
    }

    @RegisterExtension
    static final ExtractClassPathFiles EXTRACT_FILES = new ExtractClassPathFiles(
        ClassPathFile.PROFILE_M,
        ClassPathFile.PROFILE_MS,
        ClassPathFile.PROFILE_MF,
        ClassPathFile.PROFILE_MFE,
        ClassPathFile.OFFICIAL_PROFILE_M,
        ClassPathFile.OFFICIAL_PROFILE_MS,
        ClassPathFile.OFFICIAL_PROFILE_MF,
        ClassPathFile.OFFICIAL_PROFILE_MFE
    );

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = ClassPathFile.class, names = {
        "PROFILE_M", "PROFILE_MS", "PROFILE_MF", "PROFILE_MFE",
        "OFFICIAL_PROFILE_M", "OFFICIAL_PROFILE_MS", "OFFICIAL_PROFILE_MF",
        "OFFICIAL_PROFILE_MFE"})
    void profileDependentElementsAreNotReportedForAFileOfEachProfile(ClassPathFile resource) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(
            new File(EXTRACT_FILES.getBaseDir(), resource.fileName()));
        parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Error, 100);
        MzTab mzTab = parser.getMZTabFile();
        assertNotNull(mzTab, parser.getErrorList()::toString);
        assertEquals(List.of(), profileDependentViolations(mzTab));
    }

    /**
     * A parameter without a value, an assay without a name and a database
     * with the uri null are valid (#306), so the bean validator reports
     * nothing for the profile examples.
     */
    @ParameterizedTest(name = "{0}")
    @EnumSource(value = ClassPathFile.class, names = {
        "PROFILE_M", "PROFILE_MS", "PROFILE_MF", "PROFILE_MFE",
        "OFFICIAL_PROFILE_M", "OFFICIAL_PROFILE_MS", "OFFICIAL_PROFILE_MF",
        "OFFICIAL_PROFILE_MFE"})
    void theBeanValidatorReportsNothingForAFileOfEachProfile(ClassPathFile resource) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(
            new File(EXTRACT_FILES.getBaseDir(), resource.fileName()));
        parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Error, 100);
        MzTab mzTab = parser.getMZTabFile();
        assertNotNull(mzTab, parser.getErrorList()::toString);
        assertEquals(List.of(), new MzTabBeanValidator().validate(mzTab).stream().
            map(ValidationMessage::getMessage).collect(Collectors.toList()));
    }

    @Test
    void profileDependentElementsMayBeMissing() {
        MzTab mzTab = new MzTab().metadata(new Metadata().
            mzTabVersion("2.1.0-M").mzTabID("ID").
            quantificationMethod(null).
            smallMoleculeQuantificationUnit(null).
            smallMoleculeFeatureQuantificationUnit(null).
            database(null).idConfidenceMeasure(null)).
            smallMoleculeSummary(null).
            smallMoleculeFeature(null).
            smallMoleculeEvidence(null);
        assertEquals(List.of(), profileDependentViolations(mzTab));
    }
}
