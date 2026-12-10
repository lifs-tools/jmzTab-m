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
package org.lifstools.mztab2.io.validators;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.lifstools.mztab2.model.Database;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.Parameter;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * mzTab-M 2.0 makes quantification_method, id_confidence_measure[1-n] and
 * database[1-n] mandatory without a condition (#416); the 2.1 draft makes
 * them depend on the tables present.
 */
class MzTabProfileValidatorTest {

    private static final Set<String> UNCONDITIONAL = Set.of(
        Metadata.JSON_PROPERTY_QUANTIFICATION_METHOD,
        Metadata.JSON_PROPERTY_ID_CONFIDENCE_MEASURE,
        Metadata.JSON_PROPERTY_DATABASE);

    private static List<MZTabError> validate(Metadata metadata) {
        return new MzTabProfileValidator().validateProfile(metadata,
            Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap());
    }

    private static Set<String> missing(List<MZTabError> errors) {
        return errors.stream().
            filter(e -> e.getType() == LogicalErrorType.NotDefineInMetadata).
            map(e -> e.getValues().get(0)).
            collect(Collectors.toSet());
    }

    @Test
    void mandatoryWithoutAnyTableRows() {
        Set<String> missing = missing(validate(new Metadata()));
        assertTrue(missing.containsAll(UNCONDITIONAL), missing::toString);
    }

    @Test
    void presentFieldsAreNeitherMissingNorMismatched() {
        Metadata metadata = new Metadata().
            quantificationMethod(new Parameter().name("intensity")).
            addIdConfidenceMeasureItem(new Parameter().cvLabel("MS").
                cvAccession("MS:1002890").name("fragmentation score")).
            addDatabaseItem(new Database().id(1).
                param(new Parameter().name("no database")).prefix("null"));
        List<MZTabError> errors = validate(metadata);
        Set<String> missing = missing(errors);
        UNCONDITIONAL.forEach(f -> assertTrue(!missing.contains(f), f + ": " + errors));
        assertEquals(0, errors.stream().
            filter(e -> e.getType() == LogicalErrorType.ProfileFieldMismatch).
            filter(e -> UNCONDITIONAL.contains(e.getValues().get(0))).
            count(), errors::toString);
    }
}
