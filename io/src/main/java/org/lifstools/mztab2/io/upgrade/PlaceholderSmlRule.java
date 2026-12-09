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

import java.util.ArrayList;
import java.util.List;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;

/**
 * R6: removes a small molecule summary (SML) section that holds only
 * placeholder rows. A placeholder row has, per the SMH header, only
 * {@code null} or empty cells besides {@code SML_ID} and {@code reliability};
 * {@code opt_} columns count as data. The header, the rows and the blank
 * line after the last row are removed.
 */
public final class PlaceholderSmlRule implements UpgradeRule {

    @Override
    public UpgradeFacts apply(UpgradeDocument doc, UpgradeFacts facts, List<UpgradeEvent> events) {
        Line header = null;
        List<Line> rows = new ArrayList<>();
        for (Line line : doc.lines()) {
            if (header == null && line.prefix().equals("SMH")) {
                header = line;
            } else if (line.prefix().equals("SML")) {
                rows.add(line);
            }
        }
        if (header == null || rows.isEmpty()) {
            return facts;
        }
        String[] names = header.cells();
        for (Line row : rows) {
            if (!isPlaceholder(names, row.cells())) {
                return facts;
            }
        }
        List<Line> lines = doc.lines();
        int afterLast = lines.indexOf(rows.get(rows.size() - 1)) + 1;
        Line blank = afterLast < lines.size() && lines.get(afterLast).text().isEmpty()
            ? lines.get(afterLast) : null;
        if (blank != null) {
            doc.remove(blank);
        }
        for (Line row : rows) {
            doc.remove(row);
        }
        doc.remove(header);
        events.add(new UpgradeEvent(LogicalErrorType.UpgradePlaceholderSml, null, "" + rows.size()));
        return facts.withoutSml();
    }

    private static boolean isPlaceholder(String[] names, String[] cells) {
        for (int i = 1; i < names.length; i++) {
            String name = names[i];
            if (name.equals("SML_ID") || name.equals("reliability")) {
                continue;
            }
            String value = i < cells.length ? cells[i] : "";
            if (!value.isEmpty() && !value.equals("null")) {
                return false;
            }
        }
        return true;
    }
}
