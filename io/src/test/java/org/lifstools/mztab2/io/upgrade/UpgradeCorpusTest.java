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

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.model.ValidationMessage.MessageTypeEnum;
import static org.junit.jupiter.api.Assertions.*;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Upgrades the 2.0 example files of the test resources and the real-world files
 * under {@code upgrade/}, validates the outputs and checks that the upgrade
 * touched nothing it should not have.
 */
class UpgradeCorpusTest {

    private static final String M = "/metabolomics/";

    @TempDir
    Path dir;

    private final MzTabUpgrader upgrader = new MzTabUpgrader();

    /**
     * A corpus case.
     *
     * @param name the resource, relative to {@code /metabolomics/}
     * @param allowWarnings the option
     * @param status the expected status
     * @param factorsRemoved the expected number of UpgradeFactorsRemoved messages, or -1 for no check
     * @param factorsToGroup the expected number of UpgradeFactorsToGroup messages, or -1 for no check
     */
    record Case(String name, boolean allowWarnings, UpgradeStatus status, int factorsRemoved, int factorsToGroup) {

        @Override
        public String toString() {
            return name + (allowWarnings ? " (allowWarnings)" : "") + " -> " + status;
        }
    }

    private static Case upgraded(String name) {
        return new Case(name, false, UpgradeStatus.UPGRADED, -1, -1);
    }

    private static Case refused(String name) {
        return new Case(name, false, UpgradeStatus.REFUSED, -1, -1);
    }

    static Stream<Arguments> cases() {
        return Stream.of(
            // Warn-1041: whitespace around the "|" of its publication (#383);
            // Warn-1054 and Warn-1055: chemical_name before database_identifier,
            // opt_global_mass_error before spectra_ref (#414)
            refused("lipidomics-example.mzTab"),
            new Case("lipidomics-example.mzTab", true, UpgradeStatus.UPGRADED, -1, -1),
            upgraded("MouseLiver_negative.mzTab"),
            upgraded("StandardMix_negative_exportPositionLevel.mzTab"),
            upgraded("StandardMix_negative_exportSpeciesLevel.mzTab"),
            upgraded("StandardMix_positive_exportPositionLevel.mzTab"),
            upgraded("StandardMix_positive_exportSpeciesLevel.mzTab"),
            upgraded("gcxgc-ms-example.mztab"),
            upgraded("minimal-m-2.0.mztab"),
            upgraded("xcms-test-export.mztab"),
            upgraded("xcms-msio-0.0.11-MTBLS4381-onlySMF-trimmed.mztab"),
            // the factors equal the study variable names: one genotype group
            new Case("upgrade/riken-mouse-brain-2.0.mztab", false, UpgradeStatus.UPGRADED, 0, 1),
            // Warn-1041: whitespace around the "|" of its spectra_ref (#383)
            refused("upgrade/msdial-4-gcms-2.0.mztab"),
            new Case("upgrade/msdial-4-gcms-2.0.mztab", true, UpgradeStatus.UPGRADED, -1, -1),
            // study_variable[3] is "Malayan" with the factor value "Malay": the factors do not map;
            // Warn-1054: chemical_name before database_identifier in the SMH header (#414)
            refused("upgrade/lipidcompass-trimmed-2.0.mztab"),
            new Case("upgrade/lipidcompass-trimmed-2.0.mztab", true, UpgradeStatus.UPGRADED, 3, 0),
            // Warn-1039 and Warn-1043 in the input
            refused("upgrade/mtbls263-2.0.mztab"),
            new Case("upgrade/mtbls263-2.0.mztab", true, UpgradeStatus.UPGRADED, -1, -1),
            refused("lipidomics-example-crosslink-error.mzTab"),
            refused("lipidomics-example-wrong-msscan-ref.mzTab"),
            // The profile-*-2.1 files declare mzTab-version 2.0.0-M. Observed with the upgrader:
            // the valid ones (profile M, M+S, M+F, M+F+E and the legacy M+F+E without
            // mzTab-profile) are UPGRADED, keeping their declared profile.
            upgraded("profile-m-2.1.mztab"),
            upgraded("profile-ms-2.1.mztab"),
            upgraded("profile-mf-2.1.mztab"),
            upgraded("profile-mfe-2.1.mztab"),
            upgraded("profile-legacy-mfe-2.1.mztab"),
            // these two violate their declared profile on purpose (an SML section that M+F forbids,
            // a missing SME section that M+S+F+E requires): the errors persist, so REFUSED
            refused("profile-forbidden-table-2.1.mztab"),
            refused("profile-missing-table-2.1.mztab")
        ).map(Arguments::of);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void upgradesCorpusFile(Case c) throws IOException {
        Path in = copy(M + c.name());
        Path out = dir.resolve("out.mztab");

        UpgradeResult result = upgrader.upgrade(in, out, new UpgradeOptions(c.allowWarnings(), List.of()));

        assertEquals(c.status(), result.status(), describe(result));
        if (c.status() != UpgradeStatus.UPGRADED) {
            assertFalse(Files.exists(out));
            return;
        }
        List<ValidationMessage> outMessages = messages(out);
        List<ValidationMessage> outProblems = outMessages.stream()
            .filter(m -> m.getMessageType() != MessageTypeEnum.INFO).toList();
        if (c.allowWarnings()) {
            // exactly the input's warnings: no error, no new warning
            assertTrue(outProblems.stream().noneMatch(m -> m.getMessageType() == MessageTypeEnum.ERROR),
                outProblems.toString());
            assertEquals(MzTabUpgrader.classify(messages(in), outMessages).inputWarnings().size(),
                outProblems.size(), outProblems.toString());
            assertEquals(outProblems.size(), result.inputWarnings().size());
        } else {
            assertEquals(List.of(), outProblems);
        }
        if (c.factorsRemoved() >= 0) {
            assertEquals(c.factorsRemoved(), count(result, LogicalErrorType.UpgradeFactorsRemoved), describe(result));
        }
        if (c.factorsToGroup() >= 0) {
            assertEquals(c.factorsToGroup(), count(result, LogicalErrorType.UpgradeFactorsToGroup), describe(result));
        }
        assertFidelity(result, lines(in), lines(out));
    }

    // ---- fidelity ----

    /**
     * Compares the line sequences of input and output: the lines of the input that the
     * upgrade did not touch occur in the output unchanged and in order (the longest common
     * subsequence), and every other line is one the upgrade is expected to remove or add.
     */
    private static void assertFidelity(UpgradeResult result, List<String> in, List<String> out) {
        List<String> removed = new ArrayList<>();
        List<String> added = new ArrayList<>();
        diff(in, out, removed, added);
        boolean placeholderSml = count(result, LogicalErrorType.UpgradePlaceholderSml) > 0;

        boolean trailingCells = count(result, LogicalErrorType.UpgradeTrailingCells) > 0;
        checkRemovedAndAdded(removed, added, placeholderSml, trailingCells);
    }

    /**
     * Every removed line is a line the upgrade is expected to remove, or is paired one-to-one
     * with an added line that equals it without its trailing empty cells (same line ending,
     * only when trailing cells were reported); every added line is an expected one or such a
     * partner.
     */
    static void checkRemovedAndAdded(List<String> removed, List<String> added,
        boolean placeholderSml, boolean trailingCells) {
        Set<Integer> paired = new HashSet<>();
        for (String r : removed) {
            boolean expected = r.startsWith("MTD\tmzTab-version\t")
                || r.matches("(?s)MTD\tstudy_variable\\[\\d+\\]-factors\t.*")
                || (placeholderSml && (r.startsWith("SMH\t") || r.startsWith("SML\t") || r.isBlank()));
            if (!expected && trailingCells) {
                for (int i = 0; i < added.size() && !expected; i++) {
                    if (!paired.contains(i) && isTrimmedCounterpart(r, added.get(i))) {
                        paired.add(i);
                        expected = true;
                    }
                }
            }
            assertTrue(expected, "unexpectedly removed or changed input line: " + r.strip());
        }
        for (int i = 0; i < added.size(); i++) {
            String a = added.get(i);
            boolean expected = a.equals("MTD\tmzTab-version\t2.1.0-M" + eol(a))
                || a.startsWith("MTD\tmzTab-profile\t")
                || a.startsWith("MTD\tstudy_variable_group[")
                || a.startsWith("COM\tmzTab-M 2.0 study_variable[")
                || paired.contains(i);
            assertTrue(expected, "unexpected line in the output: " + a.strip());
        }
    }

    /**
     * Whether the output line is the input line with trailing empty cells removed: the same
     * line ending, and the rest of the input line is only tabs and blanks, starting with a tab.
     */
    static boolean isTrimmedCounterpart(String removed, String added) {
        if (!eol(removed).equals(eol(added))) {
            return false;
        }
        String r = removed.substring(0, removed.length() - eol(removed).length());
        String a = added.substring(0, added.length() - eol(added).length());
        if (!r.startsWith(a)) {
            return false;
        }
        String rest = r.substring(a.length());
        return rest.startsWith("\t") && rest.matches("[\\t ]+");
    }

    private static String eol(String line) {
        return line.endsWith("\r\n") ? "\r\n" : line.endsWith("\n") ? "\n" : "";
    }

    /**
     * A line diff: prefix and suffix are cut off, the rest is compared with a longest common
     * subsequence table.
     */
    static void diff(List<String> in, List<String> out, List<String> removed, List<String> added) {
        int start = 0;
        while (start < in.size() && start < out.size() && in.get(start).equals(out.get(start))) {
            start++;
        }
        int endIn = in.size();
        int endOut = out.size();
        while (endIn > start && endOut > start && in.get(endIn - 1).equals(out.get(endOut - 1))) {
            endIn--;
            endOut--;
        }
        List<String> a = in.subList(start, endIn);
        List<String> b = out.subList(start, endOut);
        int[][] lcs = new int[a.size() + 1][b.size() + 1];
        for (int i = a.size() - 1; i >= 0; i--) {
            for (int j = b.size() - 1; j >= 0; j--) {
                lcs[i][j] = a.get(i).equals(b.get(j)) ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        int i = 0;
        int j = 0;
        while (i < a.size() && j < b.size()) {
            if (a.get(i).equals(b.get(j))) {
                i++;
                j++;
            } else if (lcs[i + 1][j] >= lcs[i][j + 1]) {
                removed.add(a.get(i++));
            } else {
                added.add(b.get(j++));
            }
        }
        while (i < a.size()) {
            removed.add(a.get(i++));
        }
        while (j < b.size()) {
            added.add(b.get(j++));
        }
    }

    @Test
    void diffReportsRemovedAndAddedLines() {
        List<String> removed = new ArrayList<>();
        List<String> added = new ArrayList<>();

        diff(List.of("a\n", "b\n", "c\n", "d\n"), List.of("x\n", "a\n", "c\n", "d\n", "y\n"), removed, added);

        assertEquals(List.of("b\n"), removed);
        assertEquals(List.of("x\n", "y\n"), added);
    }

    @Test
    void fidelityRejectsAMovedLine() {
        List<String> removed = new ArrayList<>();
        List<String> added = new ArrayList<>();
        diff(List.of("A\tx\n", "B\ty\n", "C\n"), List.of("B\ty\n", "A\tx\n", "C\n"), removed, added);

        assertFalse(removed.isEmpty());
        assertThrows(AssertionError.class, () -> checkRemovedAndAdded(removed, added, false, true));
    }

    @Test
    void fidelityRejectsAChangedLineEnding() {
        List<String> removed = new ArrayList<>();
        List<String> added = new ArrayList<>();
        diff(List.of("A\tx\r\n", "B\n"), List.of("A\tx\n", "B\n"), removed, added);

        assertThrows(AssertionError.class, () -> checkRemovedAndAdded(removed, added, false, true));
    }

    @Test
    void fidelityAcceptsRemovedTrailingCells() {
        List<String> removed = new ArrayList<>();
        List<String> added = new ArrayList<>();
        diff(List.of("A\tx\t\t \r\n", "B\n"), List.of("A\tx\r\n", "B\n"), removed, added);

        checkRemovedAndAdded(removed, added, false, true);
        assertThrows(AssertionError.class, () -> checkRemovedAndAdded(removed, added, false, false));
    }

    // ---- helpers ----

    /** Lines with their endings, so that the comparison is byte-exact. */
    private static List<String> lines(Path file) throws IOException {
        String content = Files.readString(file, StandardCharsets.UTF_8);
        List<String> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < content.length(); i++) {
            if (content.charAt(i) == '\n') {
                lines.add(content.substring(start, i + 1));
                start = i + 1;
            }
        }
        if (start < content.length()) {
            lines.add(content.substring(start));
        }
        return lines;
    }

    private Path copy(String resource) throws IOException {
        Path target = dir.resolve("in-" + resource.substring(resource.lastIndexOf('/') + 1));
        try (InputStream in = getClass().getResourceAsStream(resource)) {
            assertNotNull(in, "Missing test resource " + resource);
            Files.copy(in, target);
        }
        return target;
    }

    private static List<ValidationMessage> messages(Path file) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        parser.parse(OutputStream.nullOutputStream(), MZTabErrorType.Level.Info, Integer.MAX_VALUE);
        return MZTabErrorList.convertToValidationMessages(parser.getErrorList());
    }

    private static long count(UpgradeResult result, MZTabErrorType type) {
        return result.upgradeMessages().stream().filter((MZTabError e) -> e.getType() == type).count();
    }

    private static String describe(UpgradeResult result) {
        return result.status() + "\n" + result.upgradeMessages() + "\nblocking: " + result.blockingMessages();
    }
}
