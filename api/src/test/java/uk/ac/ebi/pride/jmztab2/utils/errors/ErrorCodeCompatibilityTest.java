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
 * only jmzTab-m 1.0.x defines from being given to another type here.
 * <p>
 * When a type is added on one line only, add its code to this list on the
 * other line. A new code takes the next number that neither line uses.
 */
class ErrorCodeCompatibilityTest {

    /** The codes of the types that only jmzTab-m 1.0.x defines, with their keyword. */
    static final Map<Integer, String> ONLY_IN_1_0_X = Map.ofEntries(
        entry(2090, "MzTab21Content"),
        // an upper-case publication type: a warning by mzTab-M 2.0, Error-1014 here (#383)
        entry(2098, "PublicationTypeCase"),
        // database[n]-uri "null" of a database other than "no database": a
        // warning by mzTab-M 2.0, valid here by the 2.1 example (#483)
        entry(2104, "NullDatabaseUri")
    );

    @Test
    void noTypeUsesACodeThatMeansSomethingElseOnTheOtherLine() {
        Stream.of(FormatErrorType.getValues(), LogicalErrorType.getValues(), CrossCheckErrorType.getValues())
            .flatMap(Arrays::stream)
            .forEach(t -> assertFalse(ONLY_IN_1_0_X.containsKey(t.getCode()),
                "code " + t.getCode() + " is " + ONLY_IN_1_0_X.get(t.getCode()) + " in jmzTab-m 1.0.x"));
    }
}
