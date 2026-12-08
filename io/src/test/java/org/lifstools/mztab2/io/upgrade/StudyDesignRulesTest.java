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

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.test.utils.ExtractClassPathFiles;
import static org.junit.jupiter.api.Assertions.*;
import static org.lifstools.mztab2.test.utils.ClassPathFile.RIKEN_MOUSE_BRAIN_2_0;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

class StudyDesignRulesTest {

    @RegisterExtension
    static final ExtractClassPathFiles EXTRACT_FILES = new ExtractClassPathFiles(RIKEN_MOUSE_BRAIN_2_0);

    @TempDir
    Path dir;

    private static final String DEFAULT_DESCRIPTION
        = "MTD\tstudy_variable_group[%d]-description\tStudy variables without a design factor, added by the upgrade from mzTab-M 2.0\n";

    private UpgradeFacts facts(boolean groups, String... names) {
        TreeMap<Integer, String> map = new TreeMap<>();
        for (int i = 0; i < names.length; i++) {
            map.put(i + 1, names[i]);
        }
        return new UpgradeFacts(false, false, false, null, map, groups, groups ? 1 : 0, new TreeSet<>());
    }

    private UpgradeDocument doc(String content) throws IOException {
        Path p = dir.resolve("in.mztab");
        Files.write(p, content.getBytes(StandardCharsets.UTF_8));
        return UpgradeDocument.read(p);
    }

    private String written(UpgradeDocument d) throws IOException {
        Path p = dir.resolve("out.mztab");
        d.write(p);
        return Files.readString(p, StandardCharsets.UTF_8);
    }

    private UpgradeFacts both(UpgradeDocument d, UpgradeFacts f, List<UpgradeEvent> events) {
        return new DefaultGroupRule().apply(d, new FactorsRule().apply(d, f, events), events);
    }

    private static List<UpgradeEvent> ofType(List<UpgradeEvent> events, MZTabErrorType type) {
        return events.stream().filter(e -> e.type() == type).toList();
    }

    private static final String THREE = "MTD\tstudy_variable[1]\tIndian\n"
        + "MTD\tstudy_variable[1]-factors\t[, , ethnicity, Indian]\n"
        + "MTD\tstudy_variable[2]\tChinese\n"
        + "MTD\tstudy_variable[2]-factors\t[, , ethnicity, Chinese]\n"
        + "MTD\tstudy_variable[3]\tMalayan\n"
        + "MTD\tstudy_variable[3]-factors\t[, , ethnicity, Malay]\n";

    @Test
    void mapsRikenGenotype() throws Exception {
        UpgradeDocument d = UpgradeDocument.read(new File(EXTRACT_FILES.getBaseDir(), RIKEN_MOUSE_BRAIN_2_0.fileName()).toPath());
        List<UpgradeEvent> events = new ArrayList<>();
        UpgradeFacts after = both(d, facts(false, "B6-fads2/J", "C57BL/6J"), events);
        String out = written(d);
        assertTrue(out.contains("MTD\tstudy_variable_group[1]\t[EFO, EFO:0001461, genotype, ]\n"), out);
        assertTrue(out.contains("MTD\tstudy_variable_group[1]-description\tFactor genotype, from mzTab-M 2.0 study_variable[n]-factors\n"));
        assertTrue(out.contains("MTD\tstudy_variable_group[1]-datatype\txsd:string\n"));
        assertTrue(out.contains("MTD\tstudy_variable_group[1]-study_variable_refs\tstudy_variable[1]|study_variable[2]\n"));
        assertFalse(out.contains("study_variable_group[2]"));
        assertTrue(out.contains("COM\tmzTab-M 2.0 study_variable[1]-factors\t[EFO, EFO:0001461, genotype, B6-fads2/J]\n"));
        assertFalse(out.contains("MTD\tstudy_variable[1]-factors"));
        assertTrue(after.hasStudyVariableGroups());
        assertEquals(1, after.maxStudyVariableGroupId());
        assertEquals(new TreeSet<>(List.of(1, 2)), after.groupedStudyVariables());
        assertEquals(1, events.size());
        assertSame(LogicalErrorType.UpgradeFactorsToGroup, events.get(0).type());
        assertArrayEquals(new String[]{"genotype", "study_variable[1], study_variable[2]", "1"}, events.get(0).args());
        assertEquals("MTD\tstudy_variable_group[1]\t[EFO, EFO:0001461, genotype, ]", events.get(0).anchor().text());
    }

    @Test
    void parserAcceptsRikenGroupsWithoutStudyVariableGroupErrors() throws Exception {
        UpgradeDocument d = UpgradeDocument.read(new File(EXTRACT_FILES.getBaseDir(), RIKEN_MOUSE_BRAIN_2_0.fileName()).toPath());
        both(d, facts(false, "B6-fads2/J", "C57BL/6J"), new ArrayList<>());
        Path p = dir.resolve("riken-out.mztab");
        d.write(p);
        MzTabFileParser parser = new MzTabFileParser(p.toFile());
        parser.parse(OutputStream.nullOutputStream(), MZTabErrorType.Level.Info, 500);
        List<String> problems = parser.getErrorList().getErrorList().stream()
            .filter(e -> e.getType().getLevel() != MZTabErrorType.Level.Info)
            .map(Object::toString)
            .filter(s -> s.contains("StudyVariableGroup") || s.contains("study_variable_group"))
            .toList();
        assertEquals(List.of(), problems);
        assertEquals(1, parser.getMZTabFile().getMetadata().getStudyVariableGroup().size());
    }

    @Test
    void valueDiffersFromNameMapsNothing() throws IOException {
        UpgradeDocument d = doc(THREE);
        List<UpgradeEvent> events = new ArrayList<>();
        UpgradeFacts after = both(d, facts(false, "Indian", "Chinese", "Malayan"), events);
        String reason = "study_variable[3] is named \"Malayan\" but its factor value is \"Malay\"";
        List<UpgradeEvent> removed = ofType(events, LogicalErrorType.UpgradeFactorsRemoved);
        assertEquals(3, removed.size());
        assertArrayEquals(new String[]{"study_variable[1]", reason, ""}, removed.get(0).args());
        assertEquals("COM\tmzTab-M 2.0 study_variable[1]-factors\t[, , ethnicity, Indian]", removed.get(0).anchor().text());
        assertEquals(0, ofType(events, LogicalErrorType.UpgradeFactorsToGroup).size());
        List<UpgradeEvent> def = ofType(events, LogicalErrorType.UpgradeDefaultGroup);
        assertEquals(1, def.size());
        assertArrayEquals(new String[]{"1", "study_variable[1], study_variable[2], study_variable[3]"}, def.get(0).args());
        String out = written(d);
        assertEquals("MTD\tstudy_variable_group[1]\t[, , undefined, ]\n"
            + String.format(DEFAULT_DESCRIPTION, 1)
            + "MTD\tstudy_variable_group[1]-datatype\txsd:string\n"
            + "MTD\tstudy_variable_group[1]-study_variable_refs\tstudy_variable[1]|study_variable[2]|study_variable[3]\n"
            + "MTD\tstudy_variable[1]\tIndian\n"
            + "COM\tmzTab-M 2.0 study_variable[1]-factors\t[, , ethnicity, Indian]\n"
            + "MTD\tstudy_variable[2]\tChinese\n"
            + "COM\tmzTab-M 2.0 study_variable[2]-factors\t[, , ethnicity, Chinese]\n"
            + "MTD\tstudy_variable[3]\tMalayan\n"
            + "COM\tmzTab-M 2.0 study_variable[3]-factors\t[, , ethnicity, Malay]\n", out);
        assertEquals(new TreeSet<>(List.of(1, 2, 3)), after.groupedStudyVariables());
        assertEquals(1, after.maxStudyVariableGroupId());
    }

    @Test
    void caseOnlyDifferenceMaps() throws IOException {
        UpgradeDocument d = doc("MTD\tstudy_variable[1]\tcontrol\n"
            + "MTD\tstudy_variable[1]-factors\t[, , treatment, Control]\n");
        List<UpgradeEvent> events = new ArrayList<>();
        both(d, facts(false, "control"), events);
        assertEquals(1, ofType(events, LogicalErrorType.UpgradeFactorsToGroup).size());
        assertEquals(0, ofType(events, LogicalErrorType.UpgradeDefaultGroup).size());
        assertTrue(written(d).contains("MTD\tstudy_variable_group[1]\t[, , treatment, ]\n"));
    }

    @Test
    void twoFactorsOnOneSvMapsNothing() throws IOException {
        UpgradeDocument d = doc("MTD\tstudy_variable[1]\tcontrol\n"
            + "MTD\tstudy_variable[1]-factors\t[, , treatment, control]|[, , dose, control]\n");
        List<UpgradeEvent> events = new ArrayList<>();
        both(d, facts(false, "control"), events);
        List<UpgradeEvent> removed = ofType(events, LogicalErrorType.UpgradeFactorsRemoved);
        assertEquals(1, removed.size());
        assertEquals("study_variable[1] has 2 factors", removed.get(0).args()[1]);
        assertEquals(1, ofType(events, LogicalErrorType.UpgradeDefaultGroup).size());
    }

    @Test
    void existingGroupsMapNothing() throws IOException {
        UpgradeDocument d = doc("MTD\tstudy_variable_group[1]\t[, , g, ]\n"
            + "MTD\tstudy_variable_group[1]-study_variable_refs\tstudy_variable[1]\n"
            + "MTD\tstudy_variable[1]\tcontrol\n"
            + "MTD\tstudy_variable[1]-factors\t[, , treatment, control]\n"
            + "MTD\tstudy_variable[2]\tother\n");
        UpgradeFacts f = new UpgradeFacts(false, false, false, null,
            new TreeMap<>(java.util.Map.of(1, "control", 2, "other")), true, 1, new TreeSet<>(List.of(1)));
        List<UpgradeEvent> events = new ArrayList<>();
        UpgradeFacts after = both(d, f, events);
        List<UpgradeEvent> removed = ofType(events, LogicalErrorType.UpgradeFactorsRemoved);
        assertEquals(1, removed.size());
        assertEquals("the input already has study variable groups", removed.get(0).args()[1]);
        List<UpgradeEvent> def = ofType(events, LogicalErrorType.UpgradeDefaultGroup);
        assertEquals(1, def.size());
        assertArrayEquals(new String[]{"2", "study_variable[2]"}, def.get(0).args());
        assertEquals(2, after.maxStudyVariableGroupId());
        assertEquals(new TreeSet<>(List.of(1, 2)), after.groupedStudyVariables());
    }

    @Test
    void nullFactorsBecomeCommentWithInfo() throws IOException {
        UpgradeDocument d = doc("MTD\tstudy_variable[1]\tcontrol\n"
            + "MTD\tstudy_variable[1]-factors\tnull\n");
        List<UpgradeEvent> events = new ArrayList<>();
        both(d, facts(false, "control"), events);
        List<UpgradeEvent> nulls = ofType(events, LogicalErrorType.UpgradeNullFactors);
        assertEquals(1, nulls.size());
        assertArrayEquals(new String[]{"study_variable[1]", ""}, nulls.get(0).args());
        assertEquals("COM\tmzTab-M 2.0 study_variable[1]-factors\tnull", nulls.get(0).anchor().text());
        assertEquals(0, ofType(events, LogicalErrorType.UpgradeFactorsRemoved).size());
        assertEquals(1, ofType(events, LogicalErrorType.UpgradeDefaultGroup).size());
    }

    @Test
    void notAParameterListMapsNothing() throws IOException {
        UpgradeDocument d = doc("MTD\tstudy_variable[1]\tcontrol\n"
            + "MTD\tstudy_variable[1]-factors\tcontrol\n");
        List<UpgradeEvent> events = new ArrayList<>();
        both(d, facts(false, "control"), events);
        assertEquals("the value is not a parameter list",
            ofType(events, LogicalErrorType.UpgradeFactorsRemoved).get(0).args()[1]);
    }

    @Test
    void quotedCommaAndBarInValue() throws IOException {
        UpgradeDocument d = doc("MTD\tstudy_variable[1]\ta, b|c\n"
            + "MTD\tstudy_variable[1]-factors\t[, , treatment, \"a, b|c\"]\n");
        List<UpgradeEvent> events = new ArrayList<>();
        both(d, facts(false, "a, b|c"), events);
        assertEquals(1, ofType(events, LogicalErrorType.UpgradeFactorsToGroup).size());
        assertEquals(0, ofType(events, LogicalErrorType.UpgradeFactorsRemoved).size());
    }

    @Test
    void userParameterFactorsAreTheSameByName() throws IOException {
        UpgradeDocument d = doc("MTD\tstudy_variable[1]\ta\n"
            + "MTD\tstudy_variable[1]-factors\t[, , \"dose, mg\", a]\n"
            + "MTD\tstudy_variable[2]\tb\n"
            + "MTD\tstudy_variable[2]-factors\t[, , \"dose, mg\", b]\n");
        List<UpgradeEvent> events = new ArrayList<>();
        both(d, facts(false, "a", "b"), events);
        String out = written(d);
        assertTrue(out.contains("MTD\tstudy_variable_group[1]\t[, , \"dose, mg\", ]\n"), out);
        assertFalse(out.contains("study_variable_group[2]"));
    }

    @Test
    void differentFactorsGetOwnGroupsInOrderOfFirstAppearance() throws IOException {
        UpgradeDocument d = doc("MTD\tstudy_variable[1]\ta\n"
            + "MTD\tstudy_variable[1]-factors\t[, , t, a]\n"
            + "MTD\tstudy_variable[2]\tb\n"
            + "MTD\tstudy_variable[2]-factors\t[EFO, EFO:1, g, b]\n"
            + "MTD\tstudy_variable[3]\tc\n");
        List<UpgradeEvent> events = new ArrayList<>();
        both(d, facts(false, "a", "b", "c"), events);
        String out = written(d);
        assertTrue(out.indexOf("study_variable_group[1]\t[, , t, ]") >= 0);
        assertTrue(out.contains("MTD\tstudy_variable_group[2]\t[EFO, EFO:1, g, ]\n"));
        assertTrue(out.contains("MTD\tstudy_variable_group[2]-study_variable_refs\tstudy_variable[2]\n"));
        assertTrue(out.contains("MTD\tstudy_variable_group[3]\t[, , undefined, ]\n"));
        assertTrue(out.contains("MTD\tstudy_variable_group[3]-study_variable_refs\tstudy_variable[3]\n"));
    }

    @Test
    void groupsGoBeforeFirstStudyVariableLineWhenOutOfOrder() throws IOException {
        UpgradeDocument d = doc("MTD\tmzTab-ID\tx\n"
            + "MTD\tstudy_variable[2]-factors\t[, , t, b]\n"
            + "MTD\tstudy_variable[2]\tb\n"
            + "MTD\tstudy_variable[1]\ta\n"
            + "MTD\tstudy_variable[1]-factors\t[, , t, a]\n"
            + "MTD\tcv[1]\tx\n");
        List<UpgradeEvent> events = new ArrayList<>();
        both(d, facts(false, "a", "b"), events);
        String[] lines = written(d).split("\n");
        assertEquals("MTD\tmzTab-ID\tx", lines[0]);
        assertEquals("COM\tmzTab-M 2.0 study_variable[2]-factors\t[, , t, b]", lines[1]);
        assertEquals("MTD\tstudy_variable_group[1]\t[, , t, ]", lines[2]);
        assertEquals("MTD\tstudy_variable_group[1]-study_variable_refs\tstudy_variable[1]|study_variable[2]", lines[5]);
        assertEquals("MTD\tstudy_variable[2]\tb", lines[6]);
    }

    @Test
    void noStudyVariablesNoGroup() throws IOException {
        String content = "MTD\tmzTab-ID\tx\n";
        UpgradeDocument d = doc(content);
        List<UpgradeEvent> events = new ArrayList<>();
        UpgradeFacts f = facts(false);
        assertSame(f, both(d, f, events));
        assertEquals(content, written(d));
        assertTrue(events.isEmpty());
    }

    @Test
    void commentLineKeepsValueVerbatim() throws IOException {
        UpgradeDocument d = doc("MTD\tstudy_variable[1]\tx\n"
            + "MTD\tstudy_variable[1]-factors\t[ , ,  t ,  x ] \r\n");
        both(d, facts(false, "x"), new ArrayList<>());
        assertTrue(written(d).contains("COM\tmzTab-M 2.0 study_variable[1]-factors\t[ , ,  t ,  x ] \r\n"));
    }
}
