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

import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.ValidationException;

/**
 * Logic tests for {@link IndexedElement} and {@link IndexedElementImpl}
 * (#292 follow-up, gap B): the dynamic-proxy factory methods (unsafeOf,
 * of, hasGetIdMethod - together the largest single missed block in the
 * model package) and the implementation's id-based equality were among
 * the missed instructions in the api module coverage report.
 */
class IndexedElementTest {

    /** Element whose getId does not return an Integer. */
    public static class StringIdElement {
        public String getId() {
            return "x";
        }
    }

    @Test
    void unsafeOfReturnsNullWithoutGetIdMethod() {
        assertNull(IndexedElement.unsafeOf(new Object()));
        assertNull(IndexedElement.unsafeOf(new StringIdElement()));
    }

    @Test
    void unsafeOfNullThrowsNpe() {
        // hasGetIdMethod dereferences the element; documents existing behavior
        assertThrows(NullPointerException.class, () -> IndexedElement.unsafeOf(null));
    }

    @Test
    void proxyDelegatesGetIdAndGetPayload() {
        MsRun msRun = new MsRun().id(7);
        IndexedElement proxy = IndexedElement.unsafeOf(msRun);
        assertEquals(Integer.valueOf(7), proxy.getId());
        assertSame(msRun, proxy.getPayload());
    }

    @Test
    void proxyDelegatesHashCodeAndToString() {
        MsRun msRun = new MsRun().id(7);
        IndexedElement proxy = IndexedElement.unsafeOf(msRun);
        assertEquals(msRun.hashCode(), proxy.hashCode());
        assertEquals(msRun.toString(), proxy.toString());
    }

    @Test
    void proxyRejectsUnsupportedMethods() {
        MsRun msRun = new MsRun().id(7);
        IndexedElement proxy = IndexedElement.unsafeOf(msRun);
        assertThrows(ValidationException.class, () -> proxy.equals(msRun));
    }

    @Test
    void ofWrapsInOptional() {
        MsRun msRun = new MsRun().id(7);
        Optional<IndexedElement> present = IndexedElement.of(msRun);
        assertTrue(present.isPresent());
        assertEquals(Integer.valueOf(7), present.get().getId());
        assertFalse(IndexedElement.of(new Object()).isPresent());
    }

    @Test
    void hasGetIdMethodChecksType() {
        assertTrue(IndexedElement.hasGetIdMethod(new MsRun().id(1)));
        assertTrue(IndexedElement.hasGetIdMethod(new IndexedElementImpl(1, new Object())));
        assertFalse(IndexedElement.hasGetIdMethod(new Object()));
        assertFalse(IndexedElement.hasGetIdMethod(new StringIdElement()));
    }

    @Test
    void implExposesIdAndPayload() {
        Object payload = new Object();
        IndexedElementImpl element = new IndexedElementImpl(3, payload);
        assertEquals(Integer.valueOf(3), element.getId());
        assertSame(payload, element.getPayload());
    }

    @Test
    void implEqualityComparesIdOnly() {
        IndexedElementImpl a = new IndexedElementImpl(1, new Object());
        IndexedElementImpl b = new IndexedElementImpl(1, new Object());
        IndexedElementImpl c = new IndexedElementImpl(2, new Object());
        assertEquals(a, b); // same id, different payload
        assertEquals(a.hashCode(), b.hashCode());
        assertFalse(a.equals(c));
        assertFalse(a.equals(null));
        assertFalse(a.equals("not an indexed element"));
        assertTrue(a.equals(a));
    }

    @Test
    void implToStringNamesClassAndId() {
        String text = new IndexedElementImpl(5, new Object()).toString();
        assertTrue(text.contains("class IndexedElement"));
        assertTrue(text.contains("5"));
    }
}
