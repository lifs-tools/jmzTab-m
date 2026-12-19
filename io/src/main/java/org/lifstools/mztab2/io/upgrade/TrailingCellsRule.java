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

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;

/**
 * R5: removes the empty cells at the end of lines that the parser would
 * report as trailing empty cells. Metadata lines keep three cells, header
 * lines end at their last non-empty cell, and table rows have the width of
 * the header of their section. A line with a non-empty cell beyond that
 * width is left alone, and so are comment lines.
 */
public final class TrailingCellsRule implements UpgradeRule {

    private static final Map<String, String> HEADER_OF_ROW = Map.of(
        "SML", "SMH", "SMF", "SFH", "SME", "SEH");

    private static final Map<String, String> SECTION_OF_HEADER = Map.of(
        "SMH", "SML", "SFH", "SMF", "SEH", "SME");

    private static final class Tally {

        int cells;
        int lines;
        final Line first;

        Tally(Line first) {
            this.first = first;
        }
    }

    @Override
    public UpgradeFacts apply(UpgradeDocument doc, UpgradeFacts facts, List<UpgradeEvent> events) {
        Map<String, Integer> headerWidths = new HashMap<>();
        Map<String, Tally> tallies = new LinkedHashMap<>();
        for (Line line : doc.lines()) {
            String prefix = line.prefix().trim();
            String section;
            int width;
            String[] cells = line.cells();
            if (prefix.equals("MTD")) {
                section = "MTD";
                width = 3;
            } else if (prefix.equals("SMH") || prefix.equals("SFH") || prefix.equals("SEH")) {
                width = cells.length;
                while (width > 1 && cells[width - 1].trim().isEmpty()) {
                    width--;
                }
                headerWidths.put(prefix, width);
                section = Objects.requireNonNull(SECTION_OF_HEADER.get(prefix),
                    "SMH, SFH and SEH are keys of SECTION_OF_HEADER");
            } else if (HEADER_OF_ROW.containsKey(prefix)) {
                Integer headerWidth = headerWidths.get(HEADER_OF_ROW.get(prefix));
                if (headerWidth == null) {
                    continue;
                }
                section = prefix;
                width = headerWidth;
            } else {
                continue;
            }
            trim(line, cells, width, section, tallies);
        }
        for (Map.Entry<String, Tally> e : tallies.entrySet()) {
            Tally t = e.getValue();
            events.add(new UpgradeEvent(
                LogicalErrorType.UpgradeTrailingCells,
                t.first, "" + t.cells, "" + t.lines, e.getKey()));
        }
        return facts;
    }

    private static void trim(Line line, String[] cells, int width, String section,
        Map<String, Tally> tallies) {
        if (cells.length <= width) {
            return;
        }
        for (int i = width; i < cells.length; i++) {
            if (!cells[i].trim().isEmpty()) {
                return;
            }
        }
        line.setText(String.join("\t", Arrays.copyOf(cells, width)));
        Tally t = tallies.computeIfAbsent(section, k -> new Tally(line));
        t.cells += cells.length - width;
        t.lines++;
    }
}
