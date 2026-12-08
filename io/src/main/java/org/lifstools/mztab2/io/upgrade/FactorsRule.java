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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.lifstools.mztab2.model.ExtendedParameter;
import uk.ac.ebi.pride.jmztab2.model.MZTabUtils;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;

/**
 * Replaces the {@code study_variable[n]-factors} lines, which mzTab-M 2.1 retired, by comment
 * lines, and, if they all can be expressed that way, adds a study variable group for each factor.
 * The factors map for the whole file or not at all.
 */
public final class FactorsRule implements UpgradeRule {

    private static final Pattern FACTORS_KEY = Pattern.compile("study_variable\\[(\\d+)\\]-factors");

    private static final class Factors {

        final int studyVariable;
        final Line line;
        final String value;
        final boolean isNull;
        final List<ExtendedParameter> params;

        Factors(int studyVariable, Line line, String value, boolean isNull, List<ExtendedParameter> params) {
            this.studyVariable = studyVariable;
            this.line = line;
            this.value = value;
            this.isNull = isNull;
            this.params = params;
        }
    }

    private static final class Group {

        final ExtendedParameter factor;
        final SortedSet<Integer> studyVariables = new TreeSet<>();

        Group(ExtendedParameter factor) {
            this.factor = factor;
        }
    }

    @Override
    public UpgradeFacts apply(UpgradeDocument doc, UpgradeFacts facts, List<UpgradeEvent> events) {
        Map<Integer, Factors> byStudyVariable = new TreeMap<>();
        List<Factors> all = new ArrayList<>();
        for (Line line : doc.mtdMatching(FACTORS_KEY)) {
            Matcher m = FACTORS_KEY.matcher(line.cells()[1]);
            m.matches();
            int n = Integer.parseInt(m.group(1));
            String value = valueOf(line.text());
            boolean isNull = value.equals("null");
            List<ExtendedParameter> params = isNull ? List.of() : parse(value);
            Factors f = new Factors(n, line, value, isNull, params);
            all.add(f);
            byStudyVariable.merge(n, f, (a, b) -> a);
        }
        if (all.isEmpty()) {
            return facts;
        }
        all.sort((a, b) -> Integer.compare(a.studyVariable, b.studyVariable));
        String problem = problem(facts, all);
        Map<String, Group> groups = new LinkedHashMap<>();
        if (problem == null) {
            for (Factors f : all) {
                for (ExtendedParameter p : f.params) {
                    groups.computeIfAbsent(key(p), x -> new Group(p)).studyVariables.add(f.studyVariable);
                }
            }
        }
        // comments first, so that the group lines are placed before the first remaining study variable line
        List<Line> comments = new ArrayList<>();
        for (Factors f : all) {
            f.line.setText("COM\tmzTab-M 2.0 study_variable[" + f.studyVariable + "]-factors\t" + f.value);
            comments.add(f.line);
        }
        for (Factors f : all) {
            String sv = "study_variable[" + f.studyVariable + "]";
            if (f.isNull) {
                events.add(new UpgradeEvent(LogicalErrorType.UpgradeNullFactors, f.line, sv, ""));
            } else if (problem != null) {
                events.add(new UpgradeEvent(LogicalErrorType.UpgradeFactorsRemoved, f.line, sv, problem, ""));
            }
        }
        if (groups.isEmpty()) {
            return facts;
        }
        Line position = StudyVariableGroupLines.firstStudyVariableLine(doc);
        int k = facts.maxStudyVariableGroupId();
        SortedSet<Integer> grouped = new TreeSet<>(facts.groupedStudyVariables());
        for (Group g : groups.values()) {
            k++;
            Line name = StudyVariableGroupLines.insertGroup(doc, position, k, render(g.factor),
                "Factor " + g.factor.getName() + ", from mzTab-M 2.0 study_variable[n]-factors",
                g.studyVariables);
            events.add(new UpgradeEvent(LogicalErrorType.UpgradeFactorsToGroup, name,
                g.factor.getName(), StudyVariableGroupLines.list(g.studyVariables), "" + k));
            grouped.addAll(g.studyVariables);
        }
        return new UpgradeFacts(facts.hasSmlRows(), facts.hasSmfRows(), facts.hasSmeRows(),
            facts.declaredProfile(), facts.studyVariableNames(), true, k, grouped);
    }

    /**
     * @return why the factors do not map, or {@code null} if they do
     */
    private static String problem(UpgradeFacts facts, List<Factors> all) {
        if (facts.hasStudyVariableGroups()) {
            return "the input already has study variable groups";
        }
        Map<Integer, Integer> count = new TreeMap<>();
        for (Factors f : all) {
            if (!f.isNull && f.params.isEmpty()) {
                return "the value is not a parameter list";
            }
            count.merge(f.studyVariable, f.params.size(), Integer::sum);
        }
        for (Map.Entry<Integer, Integer> e : count.entrySet()) {
            if (e.getValue() > 1) {
                return "study_variable[" + e.getKey() + "] has " + e.getValue() + " factors";
            }
        }
        for (Factors f : all) {
            for (ExtendedParameter p : f.params) {
                String name = facts.studyVariableNames().get(f.studyVariable);
                String value = p.getValue() == null ? "" : p.getValue();
                if (name == null || !name.strip().equalsIgnoreCase(value.strip())) {
                    return "study_variable[" + f.studyVariable + "] is named \""
                        + (name == null ? "" : name) + "\" but its factor value is \"" + value + "\"";
                }
            }
        }
        return null;
    }

    private static String valueOf(String text) {
        int first = text.indexOf('\t');
        int second = first < 0 ? -1 : text.indexOf('\t', first + 1);
        return second < 0 ? "" : text.substring(second + 1);
    }

    private static List<ExtendedParameter> parse(String value) {
        // the extended parser, since only it keeps quoted commas and bars together
        List<ExtendedParameter> params = MZTabUtils.parseExtendedParamList(value);
        for (ExtendedParameter p : params) {
            if (p.getValueParameter() != null) {
                return List.of();
            }
        }
        return params;
    }

    private static String key(ExtendedParameter p) {
        String label = p.getCvLabel() == null ? "" : p.getCvLabel();
        return label.isEmpty() ? "\u0000" + p.getName()
            : label + "\u0000" + (p.getCvAccession() == null ? "" : p.getCvAccession());
    }

    private static String render(ExtendedParameter p) {
        return "[" + field(p.getCvLabel()) + ", " + field(p.getCvAccession()) + ", "
            + field(p.getName()) + ", ]";
    }

    private static String field(String s) {
        if (s == null) {
            return "";
        }
        return s.matches(".*[,\\[\\]|].*") ? "\"" + s + "\"" : s;
    }
}
