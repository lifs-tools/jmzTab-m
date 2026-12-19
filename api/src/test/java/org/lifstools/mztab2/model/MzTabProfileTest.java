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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Logic tests for {@link MzTabProfile} (#292 follow-up, gap B): the
 * fromValue/findProfile lookups and the value accessors were among the
 * missed instructions in the api module coverage report.
 */
class MzTabProfileTest {

    @Test
    void fromValueReturnsMatchingProfile() {
        for (MzTabProfile profile : MzTabProfile.values()) {
            assertEquals(profile, MzTabProfile.fromValue(profile.getValue()));
        }
    }

    @Test
    void fromValueRejectsUnknownValue() {
        assertThrows(IllegalArgumentException.class, () -> MzTabProfile.fromValue("X"));
    }

    @Test
    void fromValueDoesNotTrim() {
        // fromValue compares the raw value, unlike findProfile
        assertThrows(IllegalArgumentException.class, () -> MzTabProfile.fromValue(" M "));
    }

    @Test
    void findProfileReturnsNullForNull() {
        assertNull(MzTabProfile.findProfile(null));
    }

    @Test
    void findProfileTrimsAndMatches() {
        assertEquals(MzTabProfile.M, MzTabProfile.findProfile(" M "));
        assertEquals(MzTabProfile.M_S_F_E, MzTabProfile.findProfile("M+S+F+E"));
    }

    @Test
    void findProfileReturnsNullForUnknownValue() {
        assertNull(MzTabProfile.findProfile("X"));
    }

    @Test
    void valueAccessors() {
        assertEquals("M", MzTabProfile.M.getValue());
        assertEquals("M+S+F+E", MzTabProfile.M_S_F_E.getValue());
        assertEquals(MzTabProfile.M_F.toString(), MzTabProfile.M_F.getValue());
    }
}
