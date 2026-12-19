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
import java.util.SortedSet;
import java.util.regex.Pattern;

/**
 * Writes study variable group lines, shared by the rules that add groups.
 */
final class StudyVariableGroupLines {

    private static final Pattern STUDY_VARIABLE_KEY = Pattern.compile("study_variable\\[\\d+\\](-.*)?");

    private StudyVariableGroupLines() {
    }

    /**
     * @param doc the document
     * @return the first {@code MTD} line of a study variable, or {@code null} if there is none
     */
    @jakarta.annotation.Nullable
    static Line firstStudyVariableLine(UpgradeDocument doc) {
        List<Line> lines = doc.mtdMatching(STUDY_VARIABLE_KEY);
        return lines.isEmpty() ? null : lines.get(0);
    }

    /**
     * Inserts the four lines of a group before the position line; if there is none, after
     * the last {@code MTD} line, or after the last line of the file.
     *
     * @param doc the document
     * @param position the line to insert before, or {@code null}
     * @param k the group number
     * @param name the group name parameter, already rendered
     * @param description the group description
     * @param refs the study variable ids of the group
     * @return the line with the group name
     */
    static Line insertGroup(UpgradeDocument doc, @jakarta.annotation.Nullable Line position, int k, String name,
        String description, SortedSet<Integer> refs) {
        String prefix = "MTD\tstudy_variable_group[" + k + "]";
        StringBuilder refText = new StringBuilder();
        for (Integer ref : refs) {
            if (refText.length() > 0) {
                refText.append('|');
            }
            refText.append("study_variable[").append(ref).append(']');
        }
        String[] texts = {prefix + "\t" + name,
            prefix + "-description\t" + description,
            prefix + "-datatype\txsd:string",
            prefix + "-study_variable_refs\t" + refText};
        Line first = null;
        Line previous = null;
        Line anchor = position;
        if (anchor == null) {
            List<Line> mtd = doc.mtdMatching(Pattern.compile(".*"));
            if (!mtd.isEmpty()) {
                previous = mtd.get(mtd.size() - 1);
            } else if (!doc.lines().isEmpty()) {
                previous = doc.lines().get(doc.lines().size() - 1);
            }
        }
        for (String text : texts) {
            Line line;
            if (anchor != null) {
                line = doc.insertBefore(anchor, text);
            } else if (previous != null) {
                line = doc.insertAfter(previous, text);
                previous = line;
            } else {
                throw new IllegalStateException("The document has no lines.");
            }
            if (first == null) {
                first = line;
            }
        }
        return Objects.requireNonNull(first, "texts is never empty, so the loop sets first");
    }

    /**
     * @param refs study variable ids
     * @return the ids as {@code study_variable[a], study_variable[b]}
     */
    static String list(SortedSet<Integer> refs) {
        StringBuilder sb = new StringBuilder();
        for (Integer ref : refs) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append("study_variable[").append(ref).append(']');
        }
        return sb.toString();
    }
}
