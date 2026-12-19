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

import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.MzTabProfile;
import org.lifstools.mztab2.model.StudyVariable;

/**
 * What the upgrade rules need to know about the parsed input, kept up to date
 * by the rules that change it.
 *
 * @param hasSmlRows whether the file has small molecule summary rows
 * @param hasSmfRows whether the file has small molecule feature rows
 * @param hasSmeRows whether the file has small molecule evidence rows
 * @param declaredProfile the declared mzTab-profile, may be {@code null}
 * @param studyVariableNames the study variable names by study variable id
 * @param hasStudyVariableGroups whether the file defines study variable groups
 * @param maxStudyVariableGroupId the highest study variable group id, 0 if there is none
 * @param groupedStudyVariables the ids of the study variables that belong to a study variable group
 */
public record UpgradeFacts(boolean hasSmlRows, boolean hasSmfRows, boolean hasSmeRows,
    @jakarta.annotation.Nullable MzTabProfile declaredProfile, SortedMap<Integer, String> studyVariableNames,
    boolean hasStudyVariableGroups, int maxStudyVariableGroupId,
    SortedSet<Integer> groupedStudyVariables) {

    /**
     * @param parsed the parsed input
     * @return the facts of the parsed input
     */
    public static UpgradeFacts of(MzTab parsed) {
        SortedMap<Integer, String> names = new TreeMap<>();
        MzTabProfile profile = null;
        boolean groups = false;
        int maxGroup = 0;
        SortedSet<Integer> grouped = new TreeSet<>();
        if (parsed.getMetadata() != null) {
            profile = parsed.getMetadata().getMzTabProfile();
            for (StudyVariable sv : parsed.getMetadata().getStudyVariable()) {
                if (sv.getId() != null) {
                    names.put(sv.getId(), sv.getName());
                }
            }
            for (var g : parsed.getMetadata().getStudyVariableGroup()) {
                groups = true;
                if (g.getId() != null) {
                    maxGroup = Math.max(maxGroup, g.getId());
                }
                var refs = g.getStudyVariableRefs();
                if (refs != null) {
                    for (StudyVariable ref : refs) {
                        if (ref.getId() != null) {
                            grouped.add(ref.getId());
                        }
                    }
                }
            }
        }
        var sml = parsed.getSmallMoleculeSummary();
        var smf = parsed.getSmallMoleculeFeature();
        var sme = parsed.getSmallMoleculeEvidence();
        return new UpgradeFacts(sml != null && !sml.isEmpty(),
            smf != null && !smf.isEmpty(),
            sme != null && !sme.isEmpty(),
            profile, names, groups, maxGroup, grouped);
    }

    /**
     * @return these facts without small molecule summary rows
     */
    public UpgradeFacts withoutSml() {
        return new UpgradeFacts(false, hasSmfRows, hasSmeRows, declaredProfile,
            studyVariableNames, hasStudyVariableGroups, maxStudyVariableGroupId, groupedStudyVariables);
    }
}
