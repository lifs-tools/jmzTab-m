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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.Options;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * --strict (#395): any warning fails the run, as an error does, whatever -l
 * is; the messages keep their codes and levels.
 */
class StrictOptionTest {

    @TempDir
    Path tempDir;

    /** What a run printed with -o, and whether it failed (a non-zero exit). */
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
        MZTabCommandLine.addUpgradeOption(options);
        MZTabCommandLine.addUpgradeAllowWarningsOption(options);
        MZTabCommandLine.addStrictOption(options);
        CvLookupOptions.addTo(options);
        Path out = tempDir.resolve("out-" + System.nanoTime() + ".txt");
        List<String> all = new ArrayList<>(List.of(args));
        all.addAll(List.of("-o", out.toString()));
        CommandLine line = new DefaultParser().parse(options, all.toArray(String[]::new));
        boolean failed = MZTabCommandLine.handleValidationOptions(line, outOpt, levelOpt, serializeOpt,
            deserializeOpt, checkOpt, checkSemanticOpt);
        String output = Files.exists(out) ? Files.readString(out, StandardCharsets.UTF_8) : "";
        return new Run(failed, output);
    }

    /** An mzTab-M 2.0 file: one structural warning, Warn-2072 (validated as 2.1), and no error. */
    private String withWarning() throws IOException {
        return resource("/metabolomics/gcxgc-ms-example.mztab");
    }

    /**
     * An mzTab-M 2.1 file with infos only. official-profile-ms.mztab has
     * Warn-1054 for its column order since #414.
     */
    private String valid() throws IOException {
        return resource("/metabolomics/official-profile-m.mztab");
    }

    @Test
    void levelErrorAloneLetsAWarningPass() throws Exception {
        Run run = run("-c", withWarning(), "-l", "Error");
        assertFalse(run.failed(), run.output());
        assertFalse(run.output().contains("[Warn-2072]"), run.output());
    }

    @Test
    void strictFailsOnAWarningEvenAtLevelError() throws Exception {
        Run run = run("-c", withWarning(), "-l", "Error", "--strict");
        assertTrue(run.failed(), run.output());
        // reported with its code and level, which --strict does not change
        assertTrue(run.output().contains("[Warn-2072]"), run.output());
        assertTrue(run.output().contains("validating at level 'Warn' instead of 'Error'"), run.output());
        assertTrue(run.output().contains("Strict validation failed: 0 errors and 1 warning;"), run.output());
    }

    @Test
    void strictFailsOnAWarningAtTheDefaultLevel() throws Exception {
        Run run = run("-c", withWarning(), "--strict");
        assertTrue(run.failed(), run.output());
        assertTrue(run.output().contains("Strict validation failed"), run.output());
    }

    @Test
    void withoutStrictTheDefaultLevelStillFailsOnAWarning() throws Exception {
        // the exit code without --strict is unchanged
        Run run = run("-c", withWarning());
        assertTrue(run.failed(), run.output());
        assertFalse(run.output().contains("Strict validation"), run.output());
    }

    @Test
    void strictPassesAFileWithoutWarnings() throws Exception {
        Run run = run("-c", valid(), "--strict");
        assertFalse(run.failed(), run.output());
        assertTrue(run.output().contains("Strict validation passed: 0 errors and 0 warnings."), run.output());
    }

    @Test
    void strictFailsOnASemanticWarning() throws Exception {
        String mapping = Files.writeString(tempDir.resolve("should-mapping.xml"), SHOULD_MAPPING).toString();
        List<String> semantic = List.of("-s", mapping, "--cvOffline", "--cvCache", tempDir.resolve("cv-cache").toString());

        List<String> lenient = new ArrayList<>(List.of("-c", valid(), "-l", "Error"));
        lenient.addAll(semantic);
        Run standard = run(lenient.toArray(String[]::new));
        assertFalse(standard.failed(), standard.output());

        List<String> strict = new ArrayList<>(lenient);
        strict.add("--strict");
        Run run = run(strict.toArray(String[]::new));
        assertTrue(run.failed(), run.output());
        assertTrue(run.output().contains("[Warn-"), run.output());
        assertTrue(run.output().contains("Strict validation failed: 0 errors and 1 warning;"), run.output());
    }

    @Test
    void strictCannotAllowTheWarningsOfAnUpgrade() throws Exception {
        Run run = run("-c", withWarning(), "--upgrade", tempDir.resolve("up.mztab").toString(),
            "--upgradeAllowWarnings", "--strict");
        assertTrue(run.failed(), run.output());
        assertTrue(run.output().contains("--strict cannot be used together with --upgradeAllowWarnings"), run.output());
    }

    /**
     * --strict reaches the upgrade (#472): the layout and number-form warnings of
     * the lipidomics example, which a plain --upgrade accepts, refuse a strict one.
     */
    @Test
    void strictUpgradeExemptsNoWarning() throws Exception {
        String in = resource("/metabolomics/lipidomics-example.mzTab");
        Path plainOut = tempDir.resolve("plain-2.1.mzTab");
        Run plain = run("-c", in, "--upgrade", plainOut.toString());
        assertFalse(plain.failed(), plain.output());
        assertTrue(Files.exists(plainOut), plain.output());

        Path strictOut = tempDir.resolve("strict-2.1.mzTab");
        Run strict = run("-c", in, "--upgrade", strictOut.toString(), "--strict");
        assertTrue(strict.failed(), strict.output());
        assertFalse(Files.exists(strictOut), strict.output());
        assertTrue(strict.output().contains("a strict upgrade accepts none"), strict.output());
        assertTrue(strict.output().contains("[Warn-1041]"), strict.output());
    }

    // one SHOULD rule that is evaluated offline: a sample should declare a disease
    private static final String SHOULD_MAPPING = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        + "<CvMapping modelName=\"test\" modelURI=\"https://example.org/model\" modelVersion=\"2.0.0\">\n"
        + "  <CvReferenceList><CvReference cvName=\"DOID\" cvIdentifier=\"DOID\"/></CvReferenceList>\n"
        + "  <CvMappingRuleList>\n"
        + "    <CvMappingRule id=\"sample_disease_should\" cvElementPath=\"/metadata/sample/@disease\" requirementLevel=\"SHOULD\""
        + " scopePath=\"/metadata/sample\" cvTermsCombinationLogic=\"OR\">\n"
        + "      <CvTerm termAccession=\"DOID:4\" useTerm=\"false\" termName=\"disease\" isRepeatable=\"true\" allowChildren=\"true\" cvIdentifierRef=\"DOID\"/>\n"
        + "    </CvMappingRule>\n"
        + "  </CvMappingRuleList>\n"
        + "</CvMapping>\n";

    private String resource(String name) throws IOException {
        Path file = tempDir.resolve(name.substring(name.lastIndexOf('/') + 1));
        try (InputStream in = getClass().getResourceAsStream(name)) {
            assertNotNull(in, "Missing test resource " + name);
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
        }
        return file.toString();
    }
}
