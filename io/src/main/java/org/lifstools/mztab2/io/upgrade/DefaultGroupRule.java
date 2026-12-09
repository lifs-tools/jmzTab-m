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

import java.util.SortedSet;
import java.util.TreeSet;
import java.util.List;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;

/**
 * Adds a default study variable group for the study variables that no group contains, since
 * mzTab-M 2.1 requires every study variable to belong to a group once there is one, and
 * requires at least one group.
 */
public final class DefaultGroupRule implements UpgradeRule {

    @Override
    public UpgradeFacts apply(UpgradeDocument doc, UpgradeFacts facts, List<UpgradeEvent> events) {
        SortedSet<Integer> ungrouped = new TreeSet<>(facts.studyVariableNames().keySet());
        ungrouped.removeAll(facts.groupedStudyVariables());
        if (ungrouped.isEmpty()) {
            return facts;
        }
        int k = facts.maxStudyVariableGroupId() + 1;
        Line name = StudyVariableGroupLines.insertGroup(doc,
            StudyVariableGroupLines.firstStudyVariableLine(doc), k, "[, , undefined, ]",
            "Study variables without a design factor, added by the upgrade from mzTab-M 2.0",
            ungrouped);
        events.add(new UpgradeEvent(LogicalErrorType.UpgradeDefaultGroup, name, "" + k,
            StudyVariableGroupLines.list(ungrouped)));
        SortedSet<Integer> grouped = new TreeSet<>(facts.groupedStudyVariables());
        grouped.addAll(ungrouped);
        return new UpgradeFacts(facts.hasSmlRows(), facts.hasSmfRows(), facts.hasSmeRows(),
            facts.declaredProfile(), facts.studyVariableNames(), true, k, grouped);
    }
}
