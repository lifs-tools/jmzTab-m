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
package org.lifstools.mztab2.cli;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.Options;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The --upgrade option of the command line.
 */
public class UpgradeCommandLineTest {

    @TempDir
    Path tempDir;

    private record Run(boolean failed, String output) {
    }

    /** Runs the CLI as main does, with -o, so that messages and log lines all land in one file. */
    private Run run(String... args) throws Exception {
        Options options = new Options();
        String outOpt = MZTabCommandLine.addOutFileOption(options);
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        String levelOpt = MZTabCommandLine.addLevelOption(options);
        String serializeOpt = MZTabCommandLine.addSerializeOption(options);
        String deserializeOpt = MZTabCommandLine.addDeserializeOption(options);
        String checkSemanticOpt = MZTabCommandLine.addCheckSemanticOption(options);
        MZTabCommandLine.addHtmlOption(options);
        MZTabCommandLine.addHtmlPlotlyOption(options);
        MZTabCommandLine.addUpgradeOption(options);
        MZTabCommandLine.addUpgradeAllowWarningsOption(options);
        CvLookupOptions.addTo(options);
        Path out = tempDir.resolve("out-" + System.nanoTime() + ".txt");
        List<String> all = new ArrayList<>(List.of(args));
        all.addAll(List.of("-o", out.toString()));
        CommandLine line = new DefaultParser().parse(options, all.toArray(String[]::new));
        boolean failed = MZTabCommandLine.handleValidationOptions(line, outOpt, levelOpt, serializeOpt,
            deserializeOpt, checkOpt, checkSemanticOpt);
        return new Run(failed, Files.readString(out, StandardCharsets.UTF_8));
    }

    private String resource(String name) throws IOException {
        Path file = tempDir.resolve(name.substring(name.lastIndexOf('/') + 1));
        try (InputStream in = getClass().getResourceAsStream(name)) {
            assertNotNull(in, "Missing test resource " + name);
            Files.copy(in, file);
        }
        return file.toString();
    }

    @Test
    public void defaultUpgradeFileIsInTheCurrentDirectory() {
        assertEquals(new File("lipidomics-example-2.1.mzTab"),
            MZTabCommandLine.defaultUpgradeFile(new File("/some/folder/lipidomics-example.mzTab")));
        assertEquals(new File("name-2.1"), MZTabCommandLine.defaultUpgradeFile(new File("name")));
        assertEquals(new File("a.b-2.1.mztab"), MZTabCommandLine.defaultUpgradeFile(new File("a.b.mztab")));
    }

    /**
     * The lipidomics example without the warnings that mzTab-M 2.1 gives it,
     * which would make the upgrade refuse it: the whitespace around the "|"
     * of its publication (#383), chemical_name before database_identifier in
     * the SMH header and opt_global_mass_error in the middle of the SEH
     * header (#414).
     */
    private String lipidomicsExample() throws IOException {
        Path file = Path.of(resource("/metabolomics/lipidomics-example.mzTab"));
        String content = Files.readString(file, StandardCharsets.UTF_8);
        String from = "pubmed:29039908 | doi:";
        assertTrue(content.contains(from), "the fixture must contain " + from);
        content = content.replace(from, "pubmed:29039908|doi:");
        content = moveColumn(content, "SMH", "SML", "chemical_name", "uri");
        content = moveColumn(content, "SEH", "SME", "opt_global_mass_error", null);
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file.toString();
    }

    /**
     * Moves a column of a table, its header and its cell in every row, before
     * another column, or to the end for {@code null}.
     */
    private static String moveColumn(String content, String header, String row, String column, String before) {
        String[] lines = content.split("\n", -1);
        int from = -1;
        int to = -1;
        for (int i = 0; i < lines.length; i++) {
            List<String> cells = new ArrayList<>(List.of(lines[i].split("\t", -1)));
            if (cells.get(0).equals(header)) {
                from = cells.indexOf(column);
                to = before == null ? cells.size() : cells.indexOf(before);
                assertTrue(from > 0 && to > 0, column + " and " + before + " in " + header);
            } else if (!cells.get(0).equals(row)) {
                continue;
            }
            String cell = cells.remove(from);
            cells.add(from < to ? to - 1 : to, cell);
            lines[i] = String.join("\t", cells);
        }
        return String.join("\n", lines);
    }

    @Test
    public void cleanUpgradeSucceeds() throws Exception {
        String in = lipidomicsExample();
        Path target = tempDir.resolve("upgraded.mzTab");

        Run run = run("-c", in, "--upgrade", target.toString());

        assertFalse(run.failed, run.output);
        assertTrue(Files.isRegularFile(target), run.output);
        assertTrue(run.output.contains("[Info-2075]"), run.output);
        assertTrue(run.output.contains("Wrote mzTab-M 2.1 file to " + target.toAbsolutePath()), run.output);
    }

    @Test
    public void refusalFails() throws Exception {
        String in = resource("/metabolomics/lipidomics-example-crosslink-error.mzTab");
        Path target = tempDir.resolve("upgraded.mzTab");

        Run run = run("-c", in, "--upgrade", target.toString());

        assertTrue(run.failed, run.output);
        assertFalse(Files.exists(target), run.output);
        assertTrue(run.output.contains("[Error-2086]"), run.output);
        // the errors that keep the parser from reading the file are printed
        assertTrue(run.output.lines().anyMatch(l -> l.startsWith("[Error-2050]")), run.output);
    }

    @Test
    public void missingOutputFolderFails() throws Exception {
        String in = resource("/metabolomics/lipidomics-example.mzTab");
        Path missing = tempDir.resolve("missing");

        Run run = run("-c", in, "--upgrade", missing.resolve("upgraded.mzTab").toString());

        assertTrue(run.failed, run.output);
        assertTrue(run.output.contains("[Error-2086]") && run.output.contains(missing.toAbsolutePath().toString()),
            run.output);
        assertFalse(run.output.contains(".upgrade-"), run.output);
        assertFalse(Files.exists(missing), run.output);
    }

    @Test
    public void levelErrorStillRefusesInputWarnings() throws Exception {
        String in = resource("/metabolomics/upgrade/mtbls263-2.0.mztab");
        Path target = tempDir.resolve("upgraded.mztab");

        Run run = run("-c", in, "--upgrade", target.toString(), "-l", "Error");

        assertTrue(run.failed, run.output);
        assertFalse(Files.exists(target), run.output);
        assertTrue(run.output.contains("[Error-2086]") && run.output.contains("--upgradeAllowWarnings"), run.output);
        // -l Error hides the warnings themselves
        assertFalse(run.output.contains("[Warn-2084]"), run.output);
    }

    @Test
    public void allowWarningsWritesTheFile() throws Exception {
        String in = resource("/metabolomics/upgrade/mtbls263-2.0.mztab");
        Path target = tempDir.resolve("upgraded.mztab");

        Run run = run("-c", in, "--upgrade", target.toString(), "--upgradeAllowWarnings");

        assertFalse(run.failed, run.output);
        assertTrue(Files.isRegularFile(target), run.output);
        assertTrue(run.output.contains("[Warn-2084]"), run.output);
        // each input warning is printed once, quoted by its Warn-2084
        assertTrue(run.output.lines().noneMatch(l -> l.startsWith("[Warn-1039]")), run.output);
    }

    // one MUST rule that is evaluated offline: every sample declares a disease
    private static final String MAPPING = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        + "<CvMapping modelName=\"test\" modelURI=\"https://example.org/model\" modelVersion=\"2.0.0\">\n"
        + "  <CvReferenceList><CvReference cvName=\"DOID\" cvIdentifier=\"DOID\"/></CvReferenceList>\n"
        + "  <CvMappingRuleList>\n"
        + "    <CvMappingRule id=\"sample_disease_must\" cvElementPath=\"/metadata/sample/@disease\" requirementLevel=\"MUST\""
        + " scopePath=\"/metadata/sample\" cvTermsCombinationLogic=\"OR\">\n"
        + "      <CvTerm termAccession=\"DOID:4\" useTerm=\"false\" termName=\"disease\" isRepeatable=\"true\" allowChildren=\"true\" cvIdentifierRef=\"DOID\"/>\n"
        + "    </CvMappingRule>\n"
        + "  </CvMappingRuleList>\n"
        + "</CvMapping>\n";

    @Test
    public void semanticErrorsOfTheInputRefuse() throws Exception {
        String in = resource("/metabolomics/lipidomics-example.mzTab");
        Path mapping = Files.writeString(tempDir.resolve("mapping.xml"), MAPPING);
        Path target = tempDir.resolve("upgraded.mzTab");

        Run run = run("-c", in, "--upgrade", target.toString(), "-s", mapping.toString(),
            "--cvOffline", "--cvCache", tempDir.resolve("cv-cache").toString());

        assertTrue(run.failed, run.output);
        assertFalse(Files.exists(target), run.output);
        assertTrue(run.output.contains("[Error-2086]") && run.output.contains("already in the input"), run.output);
    }

    // a mapping without rules: the semantic validation runs, and needs no vocabulary
    private static final String MAPPING_WITHOUT_RULES = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        + "<CvMapping modelName=\"test\" modelURI=\"https://example.org/model\" modelVersion=\"2.0.0\">\n"
        + "  <CvReferenceList><CvReference cvName=\"PSI-MS\" cvIdentifier=\"MS\"/></CvReferenceList>\n"
        + "  <CvMappingRuleList/>\n"
        + "</CvMapping>\n";

    @Test
    public void semanticUpgradeSucceedsOffline() throws Exception {
        String in = lipidomicsExample();
        Path mapping = Files.writeString(tempDir.resolve("mapping.xml"), MAPPING_WITHOUT_RULES);
        Path cache = tempDir.resolve("cv-cache");
        Path target = tempDir.resolve("upgraded.mzTab");

        Run run = run("-c", in, "--upgrade", target.toString(), "-s", mapping.toString(),
            "--cvOffline", "--cvCache", cache.toString());

        assertFalse(run.failed, run.output);
        assertTrue(Files.isRegularFile(target), run.output);
        assertTrue(run.output.contains("[Info-2075]"), run.output);
        assertFalse(run.output.contains("[Error-2086]"), run.output);
        assertTrue(run.output.contains("Wrote mzTab-M 2.1 file to " + target.toAbsolutePath()), run.output);
    }

    @Test
    public void allowWarningsWithoutUpgradeFails() throws Exception {
        String in = resource("/metabolomics/lipidomics-example.mzTab");

        Run run = run("-c", in, "--upgradeAllowWarnings");

        assertTrue(run.failed, run.output);
        assertTrue(run.output.contains("--upgradeAllowWarnings") && run.output.contains("--upgrade"), run.output);
    }

    @Test
    public void missingMappingFileRefuses() throws Exception {
        String in = resource("/metabolomics/lipidomics-example.mzTab");
        Path target = tempDir.resolve("upgraded.mzTab");

        Run run = run("-c", in, "--upgrade", target.toString(), "-s", tempDir.resolve("none.xml").toString());

        assertTrue(run.failed, run.output);
        assertFalse(Files.exists(target), run.output);
        assertTrue(run.output.contains("does not exist or is not readable"), run.output);
    }

    @Test
    public void upgradeWithToJsonIsRejected() throws Exception {
        String in = resource("/metabolomics/lipidomics-example.mzTab");
        Path target = tempDir.resolve("upgraded.mzTab");

        Run run = run("-c", in, "--upgrade", target.toString(), "--toJson");

        assertTrue(run.failed, run.output);
        assertFalse(Files.exists(target), run.output);
        assertTrue(run.output.contains("--upgrade") && run.output.contains("--toJson"), run.output);
    }
}
