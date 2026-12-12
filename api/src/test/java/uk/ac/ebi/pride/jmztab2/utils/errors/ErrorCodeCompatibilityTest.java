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
package uk.ac.ebi.pride.jmztab2.utils.errors;

import java.util.Arrays;
import java.util.Map;
import static java.util.Map.entry;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.assertFalse;
import org.junit.jupiter.api.Test;

/**
 * An error code means the same in jmzTab-m 1.0.x and 2.1, so that tools and
 * scripts that read messages from both lines can rely on it. The codes of
 * types that both lines define are the same; this test keeps the codes that
 * only jmzTab-m 2.1 (master) defines from being given to another type here.
 * <p>
 * When a type is added on one line only, add its code to this list on the
 * other line. A new code takes the next number that neither line uses.
 */
class ErrorCodeCompatibilityTest {

    /** The codes of the types that only jmzTab-m 2.1 (master) defines, with their keyword. */
    static final Map<Integer, String> ONLY_IN_2_1 = Map.ofEntries(
        entry(1042, "MZTabVersionUnsupported"),
        entry(2063, "MsRunUsiIdentifierInvalid"),
        entry(2070, "StudyVariableValueDatatype"),
        entry(2071, "StudyVariableGroupDatatype"),
        entry(2073, "ProfileMSFDeclared"),
        entry(2074, "StudyVariableNameNotParameter"),
        entry(2075, "UpgradeVersion"),
        entry(2076, "UpgradeVersionMoved"),
        entry(2077, "UpgradeProfile"),
        entry(2078, "UpgradeFactorsToGroup"),
        entry(2079, "UpgradeFactorsRemoved"),
        entry(2080, "UpgradeNullFactors"),
        entry(2081, "UpgradeDefaultGroup"),
        entry(2082, "UpgradeTrailingCells"),
        entry(2083, "UpgradePlaceholderSml"),
        entry(2084, "UpgradeInputWarning"),
        entry(2085, "UpgradeNotNeeded"),
        entry(2086, "UpgradeRefused"),
        entry(2087, "MzTabVersionNotFirst"),
        entry(2102, "RelatedSpectrumUsiInvalid"),
        entry(2103, "StudyVariableGroupTypeNotStato"),
        entry(3017, "CvVersionUnavailable"),
        entry(3018, "CvVersionSubstituted"),
        entry(3019, "CvVersionOlderThanMapping"),
        entry(3020, "CvVersionsNotComparable"),
        entry(3021, "CvVersionNotRecognised"),
        entry(3022, "CvVersionNotDeclared"),
        entry(3023, "CvDeclaredTwice"),
        entry(3024, "CvTermNotFound"),
        entry(3025, "CvTermsFromLatestRelease")
    );

    @Test
    void noTypeUsesACodeThatMeansSomethingElseOnTheOtherLine() {
        Stream.of(FormatErrorType.getValues(), LogicalErrorType.getValues(), CrossCheckErrorType.getValues())
            .flatMap(Arrays::stream)
            .forEach(t -> assertFalse(ONLY_IN_2_1.containsKey(t.getCode()),
                "code " + t.getCode() + " is " + ONLY_IN_2_1.get(t.getCode()) + " in jmzTab-m 2.1 (master)"));
    }
}
