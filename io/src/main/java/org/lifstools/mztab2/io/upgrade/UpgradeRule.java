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
package org.lifstools.mztab2.io.upgrade;

import java.util.List;

/**
 * One step of the mzTab-M 2.0 to 2.1 upgrade. A rule edits the lines of the
 * document that must change and reports what it did as events.
 */
public interface UpgradeRule {

    /**
     * Applies the rule.
     *
     * @param doc the document to edit
     * @param facts what is known about the parsed input
     * @param events the list to add the events of this rule to
     * @return the facts as they stand after the rule
     */
    UpgradeFacts apply(UpgradeDocument doc, UpgradeFacts facts, List<UpgradeEvent> events);
}
