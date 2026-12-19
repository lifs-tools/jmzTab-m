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
package org.lifstools.mztab2.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Logic tests for {@link MzTabAccess.Properties} (#292 follow-up, gap B):
 * the of() lookup, its exception paths and the name accessors were among
 * the missed instructions in the api module coverage report.
 */
class MzTabAccessPropertiesTest {

    @Test
    void ofReturnsMatchingPropertyCaseInsensitively() {
        assertEquals(MzTabAccess.Properties.metadata, MzTabAccess.Properties.of("metadata"));
        assertEquals(MzTabAccess.Properties.metadata, MzTabAccess.Properties.of("Metadata"));
        assertEquals(MzTabAccess.Properties.smallMoleculeSummary,
            MzTabAccess.Properties.of("smallMoleculeSummary"));
        assertEquals(MzTabAccess.Properties.smallMoleculeFeature,
            MzTabAccess.Properties.of("SMALLMOLECULEFEATURE"));
        assertEquals(MzTabAccess.Properties.smallMoleculeEvidence,
            MzTabAccess.Properties.of("smallMoleculeEvidence"));
        assertEquals(MzTabAccess.Properties.comment, MzTabAccess.Properties.of("comment"));
    }

    @Test
    void ofRejectsNull() {
        assertThrows(NullPointerException.class, () -> MzTabAccess.Properties.of(null));
    }

    @Test
    void ofRejectsUnknownValue() {
        assertThrows(IllegalArgumentException.class, () -> MzTabAccess.Properties.of("nope"));
    }

    @Test
    void nameAccessors() {
        assertEquals("metadata", MzTabAccess.Properties.metadata.getPropertyName());
        assertEquals("metadata", MzTabAccess.Properties.metadata.toString());
        assertEquals("METADATA", MzTabAccess.Properties.metadata.toUpper());
        assertEquals("SMALLMOLECULESUMMARY",
            MzTabAccess.Properties.smallMoleculeSummary.toUpper());
    }

    @Test
    void valuesCoversAllSections() {
        assertEquals(5, MzTabAccess.Properties.values().length);
    }
}
