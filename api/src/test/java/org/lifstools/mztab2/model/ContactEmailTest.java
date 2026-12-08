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

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The bean constraint of {@link Contact#getEmail()} (#263): top-level domains
 * of any length, e.g. {@code .science}, and one address without other text,
 * as proposed for the parser's Error-1017 check in #250.
 */
public class ContactEmailTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        // no EL implementation in this module: interpolate messages without it
        factory = Validation.byDefaultProvider().configure()
            .messageInterpolator(new ParameterMessageInterpolator())
            .buildValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "jane.doe@example.org",
        "someone@lifs-tools.science",
        "first.last@sub.domain.museum",
        "jane.o'brien@example.de",
        "a_b-c@example.co.uk",
        "jane+lab@example.org"
    })
    void validAddressesPass(String email) {
        assertEquals(0, validator.validateProperty(new Contact().email(email), "email").size(), email);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "nobody",
        "no-at.example.org",
        "two@@example.org",
        "no-tld@example",
        "space in@example.org",
        "jane@example.org (office)",
        "jane@example.org, joe@example.org"
    })
    void invalidAddressesFail(String email) {
        assertTrue(validator.validateProperty(new Contact().email(email), "email").size() > 0, email);
    }
}
