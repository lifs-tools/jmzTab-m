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

import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Contract sweep over every concrete class of the model package (#292
 * follow-up, gap A): the openapi-generated POJOs carry equals/hashCode/
 * toString and fluent setters that the generated TODO stub tests never
 * exercised - together they account for the bulk of the api module's
 * missed instructions. For each class this runs the equals/hashCode/
 * toString smoke contract, plus one dynamic test per declared property
 * for the setter-getter round trip, so that properties without an
 * accessor pair or sample value show up as individual skips instead of
 * aborting the remaining properties of the class.
 */
class ModelContractTest {

    @TestFactory
    Stream<DynamicTest> modelContracts() {
        return ModelTestSupport.modelClasses().flatMap(cls -> {
            Stream<DynamicTest> contract = Stream.of(
                DynamicTest.dynamicTest(cls.getSimpleName() + " equals/hashCode/toString", () -> {
                    Object instance = ModelTestSupport.newInstance(cls);
                    assumeTrue(instance != null,
                        () -> "no no-arg constructor on " + cls.getSimpleName());
                    ModelTestSupport.contractSmoke(instance);
                }));
            Stream<DynamicTest> properties = ModelTestSupport.propertiesOf(cls).stream().map(
                property -> DynamicTest.dynamicTest(
                    cls.getSimpleName() + "." + property + " round trip", () -> {
                        Object instance = ModelTestSupport.newInstance(cls);
                        assumeTrue(instance != null,
                            () -> "no no-arg constructor on " + cls.getSimpleName());
                        ModelTestSupport.propertyRoundTrip(instance, property);
                    }));
            return Stream.concat(contract, properties);
        });
    }
}
