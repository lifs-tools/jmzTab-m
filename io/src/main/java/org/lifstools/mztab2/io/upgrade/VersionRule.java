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
import java.util.Objects;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;

/**
 * R1: sets the mzTab-version to {@code 2.1.0-M} and moves the version line
 * before the first metadata line if it is not already there. Comment lines
 * before the first metadata line stay before it. Without a version line the
 * rule does nothing.
 */
public final class VersionRule implements UpgradeRule {

    static final String TARGET_VERSION = "2.1.0-M";

    @Override
    public UpgradeFacts apply(UpgradeDocument doc, UpgradeFacts facts, List<UpgradeEvent> events) {
        Line version = doc.mtd("mzTab-version").orElse(null);
        if (version == null) {
            return facts;
        }
        String[] cells = version.cells();
        String old = cells.length > 2 ? cells[2] : "";
        String text = "MTD\tmzTab-version\t" + TARGET_VERSION;
        Line firstMtd = null;
        for (Line l : doc.lines()) {
            if ("MTD".equals(l.prefix())) {
                firstMtd = l;
                break;
            }
        }
        boolean move = firstMtd != null && firstMtd != version;
        version.setText(text);
        if (move) {
            // the same line object, so that events of earlier rules anchored on it keep their line
            doc.moveBefore(version, Objects.requireNonNull(firstMtd, "move holds only when firstMtd != null"));
        }
        events.add(new UpgradeEvent(LogicalErrorType.UpgradeVersion, version, old, TARGET_VERSION));
        if (move) {
            events.add(new UpgradeEvent(LogicalErrorType.UpgradeVersionMoved, version));
        }
        return facts;
    }
}
