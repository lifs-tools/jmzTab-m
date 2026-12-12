/*
 * Copyright 2018 LIFS Tools Consortium.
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

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.PosixParser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MzTab;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 *
 * @author nilshoffmann
 */
public class MZTabCommandLineTest {

    // scan_polarity must be a list of parameters, not a string
    private static final String UNREADABLE_JSON = "{\"metadata\": {\"ms_run\": [{\"id\": 1, \"location\": \"file:///run1.mzML\", \"scan_polarity\": \"positive scan\"}]}}";

    @TempDir
    Path folder;

    private File unreadableJson() throws Exception {
        File json = folder.resolve("unreadable.json").toFile();
        Files.write(json.toPath(), UNREADABLE_JSON.getBytes(StandardCharsets.UTF_8));
        return json;
    }

    @Test
    public void aTypeMismatchInJsonIsError1048AndFails() throws Exception {
        // before #285, reading stopped at the first such value with an exception and no message
        File json = unreadableJson();
        Options options = new Options();
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        String checkSemanticOpt = MZTabCommandLine.addCheckSemanticOption(options);
        MZTabCommandLine.addDeserializeOption(options);
        CommandLine line = new PosixParser().parse(options, new String[]{"-c", json.getAbsolutePath(), "--fromJson"});
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        boolean errorsOrWarnings = MZTabCommandLine.handleValidation(line, checkOpt,
            new PrintStream(bytes, true, "UTF-8"), MZTabErrorType.Level.Info, checkSemanticOpt, false, true);

        assertTrue(errorsOrWarnings, "JSON with a type mismatch must be reported as a failure");
        String output = bytes.toString("UTF-8");
        assertTrue(output.startsWith("[Error-1048] $.metadata.ms_run[0].scan_polarity: Expected a list of Parameter objects,"
            + " found the string \"positive scan\""), output);
    }

    @Test
    public void jsonNullFailsWithoutAnException() throws Exception {
        // --toJson writes "null" for a file that it could not parse
        File json = folder.resolve("null.json").toFile();
        Files.writeString(json.toPath(), "null", StandardCharsets.UTF_8);
        Options options = new Options();
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        String checkSemanticOpt = MZTabCommandLine.addCheckSemanticOption(options);
        MZTabCommandLine.addDeserializeOption(options);
        CommandLine line = new PosixParser().parse(options, new String[]{"-c", json.getAbsolutePath(), "--fromJson"});
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        boolean errorsOrWarnings = MZTabCommandLine.handleValidation(line, checkOpt,
            new PrintStream(bytes, true, "UTF-8"), MZTabErrorType.Level.Info, checkSemanticOpt, false, true);

        assertTrue(errorsOrWarnings, "JSON without an mzTab-M object must be reported as a failure");
        assertFalse(new File(json.getParentFile(), json.getName() + ".mztab").exists(), "No mzTab file should be written");
    }

    /**
     * JSON written by jmztabm-cli 1.0.6 (--toJson) from
     * test-utils/src/main/resources/metabolomics/minimal-m-2.0.mztab.
     * References between metadata elements are written as integer ids, e.g.
     * "sample_ref": 1.
     */
    private static final String JSON_1_0_6 = "/json/minimal-m-2.0-jmztabm-1.0.6.json";

    private MzTab read106Json() throws IOException {
        try (InputStream is = getClass().getResourceAsStream(JSON_1_0_6)) {
            assertNotNull(is, "Missing test resource " + JSON_1_0_6);
            return MZTabCommandLine.createJsonMapper().readValue(is, MzTab.class);
        }
    }

    @Test
    public void readsIntegerReferencesWrittenBy106() throws IOException {
        MzTab mzTab = read106Json();
        Metadata metadata = mzTab.getMetadata();
        Assay assay = metadata.getAssay().get(0);
        // ids resolve to the objects defined in the metadata, not to copies
        assertSame(metadata.getSample().get(0), assay.getSampleRef());
        assertSame(metadata.getMsRun().get(0), assay.getMsRunRef().get(0));
        assertSame(assay, metadata.getStudyVariable().get(0).getAssayRefs().get(0));
    }

    @Test
    public void writesReferencesAsIntegerIds() throws IOException {
        JsonNode metadata = MZTabCommandLine.createJsonMapper().
            valueToTree(read106Json()).get("metadata");
        JsonNode assay = metadata.get("assay").get(0);
        assertTrue(assay.get("sample_ref").isInt(), "sample_ref should be written as id: " + assay);
        assertEquals(1, assay.get("sample_ref").asInt());
        assertEquals(1, assay.get("ms_run_ref").get(0).asInt());
        assertEquals(1, metadata.get("study_variable").get(0).get("assay_refs").get(0).asInt());
    }

    @Test
    public void fromJsonConvertsIntegerReferencesWrittenBy106() throws Exception {
        File json = resource(JSON_1_0_6);
        Options options = new Options();
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        String checkSemanticOpt = MZTabCommandLine.addCheckSemanticOption(options);
        MZTabCommandLine.addDeserializeOption(options);
        CommandLine line = new PosixParser().parse(options, new String[]{"-c", json.getAbsolutePath(), "--fromJson"});
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        MZTabCommandLine.handleValidation(line, checkOpt,
            new PrintStream(bytes, true, "UTF-8"), MZTabErrorType.Level.Info, checkSemanticOpt, false, true);

        File converted = new File(json.getParentFile(), json.getName() + ".mztab");
        assertTrue(converted.isFile(), "JSON was not converted to mzTab");
        String content = Files.readString(converted.toPath(), StandardCharsets.UTF_8);
        assertTrue(content.contains("assay[1]-sample_ref\tsample[1]"), content);
        assertTrue(content.contains("assay[1]-ms_run_ref\tms_run[1]"), content);
    }

    // one MUST rule that is evaluated offline: no sample declares a disease
    // one MUST rule that fails offline: an AND rule with two exact terms, of
    // which the file's ms_run[1] has only positive scan (Error-3006)
    private static final String ERROR_MAPPING = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        + "<CvMapping modelName=\"test\" modelURI=\"https://example.org/model\" modelVersion=\"2.0.0\">\n"
        + "  <CvReferenceList><CvReference cvName=\"PSI-MS\" cvIdentifier=\"MS\"/></CvReferenceList>\n"
        + "  <CvMappingRuleList>\n"
        + "    <CvMappingRule id=\"msrun_both_polarities_must\" cvElementPath=\"/metadata/msRun/@scanPolarity\" requirementLevel=\"MUST\""
        + " scopePath=\"/metadata/msRun\" cvTermsCombinationLogic=\"AND\">\n"
        + "      <CvTerm termAccession=\"MS:1000129\" useTerm=\"true\" termName=\"negative scan\" isRepeatable=\"true\" allowChildren=\"false\" cvIdentifierRef=\"MS\"/>\n"
        + "      <CvTerm termAccession=\"MS:1000130\" useTerm=\"true\" termName=\"positive scan\" isRepeatable=\"true\" allowChildren=\"false\" cvIdentifierRef=\"MS\"/>\n"
        + "    </CvMappingRule>\n"
        + "  </CvMappingRuleList>\n"
        + "</CvMapping>\n";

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

    private File resource(String name) throws Exception {
        File file = folder.resolve(name.substring(name.lastIndexOf('/') + 1)).toFile();
        try (InputStream in = getClass().getResourceAsStream(name)) {
            Files.copy(in, file.toPath());
        }
        return file;
    }

    /** Runs a validation with -c and -s, returns whether it failed and what it printed. */
    private boolean validateSemantics(File file, String mapping, ByteArrayOutputStream bytes) throws Exception {
        Options options = new Options();
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        String checkSemanticOpt = MZTabCommandLine.addCheckSemanticOption(options);
        CommandLine line = new PosixParser().parse(options, new String[]{"-c", file.getAbsolutePath(), "-s", mapping});
        return MZTabCommandLine.handleValidation(line, checkOpt,
            new PrintStream(bytes, true, "UTF-8"), MZTabErrorType.Level.Info, checkSemanticOpt, false, false);
    }

    @Test
    public void semanticValidationAlsoRunsAfterStructuralWarnings() throws Exception {
        // an M+S+F file: Warn-2056 from the structural validation
        File file = resource("/metabolomics/xcms-test-export.mztab");
        Path mapping = Files.writeString(folder.resolve("mapping.xml"), MAPPING);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        assertTrue(validateSemantics(file, mapping.toString(), bytes));
        String output = bytes.toString("UTF-8");
        assertTrue(output.contains("[Warn-2056]"), output);
        assertTrue(output.contains("sample_disease_must"), "semantic validation must run: " + output);
    }

    @Test
    public void semanticMessagesAreOneLine() throws Exception {
        File file = resource("/metabolomics/xcms-test-export.mztab");
        Path mapping = Files.writeString(folder.resolve("mapping.xml"), MAPPING);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        validateSemantics(file, mapping.toString(), bytes);
        String output = bytes.toString("UTF-8");
        assertFalse(output.contains("class ValidationMessage {"), output);
        assertTrue(output.lines().anyMatch(l -> l.matches(
            "^\\[(Error|Warn|Info)-\\d+\\] .+: .+ \\(rule sample_disease_must\\)$")), output);
    }

    @Test
    public void missingMappingFileFailsWithoutAnException() throws Exception {
        File file = resource("/metabolomics/lipidomics-example.mzTab");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        assertTrue(validateSemantics(file, folder.resolve("no-such-mapping.xml").toString(), bytes));
    }

    @Test
    public void invalidMappingFileFailsWithoutAnException() throws Exception {
        File file = resource("/metabolomics/lipidomics-example.mzTab");
        Path mapping = Files.writeString(folder.resolve("mapping.xml"), "not a mapping");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        assertTrue(validateSemantics(file, mapping.toString(), bytes));
    }

    @Test
    public void semanticValidationIsSkippedForAFileWithoutModel() throws Exception {
        // a data line without its header line: no model
        File file = resource("/metabolomics/lipidomics-example.mzTab");
        Files.writeString(file.toPath(), "SML\t1\n", java.nio.file.StandardOpenOption.APPEND);
        Path mapping = Files.writeString(folder.resolve("mapping.xml"), MAPPING);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        assertTrue(validateSemantics(file, mapping.toString(), bytes));
        assertFalse(bytes.toString("UTF-8").contains("sample_disease_must"));
    }

    @Test
    public void validationOptionsReportIOErrorsAndKeepStdoutOpen() throws Exception {
        File json = unreadableJson();
        Options options = new Options();
        String outOpt = MZTabCommandLine.addOutFileOption(options);
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        String levelOpt = MZTabCommandLine.addLevelOption(options);
        String serializeOpt = MZTabCommandLine.addSerializeOption(options);
        String deserializeOpt = MZTabCommandLine.addDeserializeOption(options);
        String checkSemanticOpt = MZTabCommandLine.addCheckSemanticOption(options);
        CommandLine line = new PosixParser().parse(options, new String[]{"-c", json.getAbsolutePath(), "--fromJson"});
        PrintStream stdout = System.out;
        PrintStream stderr = System.err;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream capture = new PrintStream(bytes, true, "UTF-8");
        System.setOut(capture);
        try {
            boolean errorsOrWarnings = MZTabCommandLine.handleValidationOptions(line, outOpt, levelOpt,
                serializeOpt, deserializeOpt, checkOpt, checkSemanticOpt);
            assertTrue(errorsOrWarnings, "Unreadable JSON must be reported as a failure");
            capture.print("still open");
            assertFalse(capture.checkError(), "System.out must not be closed by the validator");
        } finally {
            System.setOut(stdout);
            System.setErr(stderr);
        }
    }

    // ---- --toHtml and --htmlPlotly ----

    private JsonNode htmlData(Path report) throws IOException {
        String html = Files.readString(report, StandardCharsets.UTF_8);
        String start = "id=\"mztab-data\">";
        int from = html.indexOf(start);
        assertTrue(from >= 0, "no data block");
        from += start.length();
        return MZTabCommandLine.createJsonMapper().readTree(html.substring(from, html.indexOf("</script>", from)));
    }

    @Test
    public void toHtmlWritesReportForValidFile() throws Exception {
        File file = resource("/metabolomics/lipidomics-example.mzTab");
        Path report = folder.resolve("r.html");
        run("-c", file.getAbsolutePath(), "--toHtml", report.toString());

        assertTrue(Files.isRegularFile(report));
        assertTrue(Files.readString(report, StandardCharsets.UTF_8).contains("id=\"mztab-data\""));
        JsonNode data = htmlData(report);
        assertFalse(data.get("mztab").isNull());
        assertEquals("lipidomics-example.mzTab", data.get("report_info").get("source_file").asText());
    }

    @Test
    public void toHtmlWritesMessagesOnlyForStructurallyBrokenFile() throws Exception {
        File file = folder.resolve("broken.mztab").toFile();
        Files.writeString(file.toPath(), "MTD\tmzTab-version\t2.0.0-M\nMTD\tbroken line\n", StandardCharsets.UTF_8);
        Path report = folder.resolve("broken.html");
        Run run = run("-c", file.getAbsolutePath(), "--toHtml", report.toString());

        assertTrue(Files.isRegularFile(report), run.output());
        JsonNode data = htmlData(report);
        assertTrue(data.get("mztab").isNull(), data.get("mztab").toString());
        assertTrue(data.get("messages").size() > 0);
    }

    @Test
    public void toHtmlIncludesSemanticMessages() throws Exception {
        // MAPPING is evaluated offline: no sample declares a disease
        File file = resource("/metabolomics/xcms-test-export.mztab");
        Path mapping = Files.writeString(folder.resolve("mapping.xml"), MAPPING);
        Path report = folder.resolve("sem.html");
        run("-c", file.getAbsolutePath(), "-s", mapping.toString(), "--toHtml", report.toString());

        JsonNode messages = htmlData(report).get("messages");
        int lastStructural = -1;
        int firstSemantic = -1;
        for (int i = 0; i < messages.size(); i++) {
            JsonNode m = messages.get(i);
            if (m.path("code").asText().contains("2056")) {
                lastStructural = i;
            }
            if (firstSemantic < 0 && "sample_disease_must".equals(m.path("rule_id").asText())) {
                firstSemantic = i;
            }
        }
        assertTrue(firstSemantic >= 0, messages.toString());
        assertTrue(lastStructural >= 0, messages.toString());
        assertTrue(lastStructural < firstSemantic, "structural messages come first: " + messages);
    }

    @Test
    public void toHtmlFullReportWithErrors() throws Exception {
        // spec 5.8: a model and errors (here from a failed MUST rule) give a full report; the viewer's error
        // banner is driven by the "error" messages
        File file = resource("/metabolomics/lipidomics-example.mzTab");
        Path mapping = Files.writeString(folder.resolve("mapping.xml"), ERROR_MAPPING);
        Path report = folder.resolve("errors.html");
        Run run = run("-c", file.getAbsolutePath(), "-s", mapping.toString(), "--toHtml", report.toString());

        assertTrue(run.failed(), run.output());
        JsonNode data = htmlData(report);
        assertTrue(data.get("mztab").isObject(), run.output());
        boolean error = false;
        for (JsonNode m : data.get("messages")) {
            error |= "error".equals(m.path("message_type").asText());
        }
        assertTrue(error, data.get("messages").toString());
    }

    @Test
    public void toHtmlIsWrittenWhenSemanticValidationThrows() throws Exception {
        File file = resource("/metabolomics/xcms-test-export.mztab");
        // a JAXB root element of the mapping schema other than CvMapping: reading it throws a ClassCastException
        Path mapping = Files.writeString(folder.resolve("mapping.xml"),
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<CvReference cvName=\"MS\" cvIdentifier=\"MS\"/>\n");
        Path report = folder.resolve("thrown.html");
        Run run = run("-c", file.getAbsolutePath(), "-s", mapping.toString(), "--toHtml", report.toString());

        assertTrue(run.failed(), run.output());
        assertTrue(run.output().contains("Semantic validation failed"), run.output());
        assertTrue(Files.isRegularFile(report), run.output());
        JsonNode data = htmlData(report);
        assertTrue(data.get("mztab").isObject());
        boolean structural = false;
        for (JsonNode m : data.get("messages")) {
            structural |= m.path("code").asText().contains("2056");
        }
        assertTrue(structural, data.get("messages").toString());
    }

    @Test
    public void bareToHtmlDoesNotSwallowTheNextOption() throws Exception {
        Options options = new Options();
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        MZTabCommandLine.addHtmlOption(options);
        MZTabCommandLine.addHtmlPlotlyOption(options);
        CommandLine line = new DefaultParser().parse(options,
            new String[]{"-" + checkOpt, "in.mztab", "--toHtml", "--htmlPlotly", "none"});

        assertTrue(line.hasOption("toHtml"));
        assertNull(line.getOptionValue("toHtml"));
        assertEquals("none", line.getOptionValue("htmlPlotly"));
    }

    @Test
    public void reportSizeIsHumanReadable() {
        assertEquals("999 B", MZTabCommandLine.humanReadableSize(999));
        assertEquals("1.0 kB", MZTabCommandLine.humanReadableSize(1000));
        assertEquals("1.0 MB", MZTabCommandLine.humanReadableSize(999_960));
        assertEquals("1.4 MB", MZTabCommandLine.humanReadableSize(1_400_000));
        assertEquals("2048.0 GB", MZTabCommandLine.humanReadableSize(2_048_000_000_000L));
    }

    @Test
    public void toHtmlLogsReportPathAndSize() throws Exception {
        File file = resource("/metabolomics/lipidomics-example.mzTab");
        Path report = folder.resolve("sized.html");
        Run run = run("-c", file.getAbsolutePath(), "--toHtml", report.toString(), "--htmlPlotly", "none");

        assertTrue(Files.isRegularFile(report), run.output());
        java.util.regex.Matcher m = java.util.regex.Pattern
            .compile("Wrote HTML report \\(([0-9.]+) (B|kB|MB|GB)\\) to (.+)").matcher(run.output());
        assertTrue(m.find(), run.output());
        assertEquals(report.toAbsolutePath().toString(), m.group(3).trim());
    }

    @Test
    public void toHtmlCreatesMissingTargetDirectories() throws Exception {
        File file = resource("/metabolomics/lipidomics-example.mzTab");
        Path report = folder.resolve("new").resolve("dir").resolve("r.html");
        Run without = run("-c", file.getAbsolutePath());
        Run with = run("-c", file.getAbsolutePath(), "--toHtml", report.toString());

        assertTrue(Files.isRegularFile(report), with.output());
        assertEquals(without.failed(), with.failed());
    }

    @Test
    public void toHtmlFailsWhenTheTargetCannotBeWritten() throws Exception {
        File file = resource("/metabolomics/lipidomics-example.mzTab");
        Path plain = Files.writeString(folder.resolve("plain"), "x");
        Run run = run("-c", file.getAbsolutePath(), "--toHtml", plain.resolve("r.html").toString());

        assertTrue(run.failed());
        assertTrue(run.output().contains("while writing the HTML report"), run.output());
    }

    @Test
    public void toHtmlDefaultLocationIsWorkingDirectory() {
        assertEquals(new File("lipidomics-example.mzTab.html"),
            MZTabCommandLine.defaultHtmlFile(new File("/some/where/lipidomics-example.mzTab")));
    }

    @Test
    public void htmlPlotlyNoneOmitsPlotly() throws Exception {
        File file = resource("/metabolomics/lipidomics-example.mzTab");
        Path none = folder.resolve("none.html");
        Path inline = folder.resolve("inline.html");
        run("-c", file.getAbsolutePath(), "--toHtml", none.toString(), "--htmlPlotly", "NONE");
        run("-c", file.getAbsolutePath(), "--toHtml", inline.toString());

        String banner = "Third-party notices: this report bundles Plotly.js";
        assertFalse(Files.readString(none, StandardCharsets.UTF_8).contains(banner));
        assertTrue(Files.readString(inline, StandardCharsets.UTF_8).contains(banner));
    }

    @Test
    public void invalidHtmlPlotlyValueFails() throws Exception {
        File file = resource("/metabolomics/lipidomics-example.mzTab");
        Path report = folder.resolve("foo.html");
        Run run = run("-c", file.getAbsolutePath(), "--toHtml", report.toString(), "--htmlPlotly", "foo");

        assertTrue(run.failed());
        assertFalse(Files.exists(report));
        assertFalse(run.output().contains("Beginning validation"), run.output());
    }

    @Test
    public void nativeImageResourceConfigCoversHtmlResources() throws Exception {
        JsonNode config;
        try (InputStream in = getClass().getResourceAsStream(
            "/META-INF/native-image/org.lifs-tools/jmztabm-cli/resource-config.json")) {
            assertNotNull(in);
            config = MZTabCommandLine.createJsonMapper().readTree(in);
        }
        for (String resource : List.of("viewer.js", "plotly.min.js", "report-template.html", "html-report.properties")) {
            String path = "org/lifstools/mztab2/html/" + resource;
            boolean covered = false;
            for (JsonNode include : config.get("resources").get("includes")) {
                covered |= java.util.regex.Pattern.matches(include.get("pattern").asText(), path);
            }
            assertTrue(covered, path);
        }
    }

    @Test
    public void nativeImageReflectConfigCoversValidationMessageEnums() throws Exception {
        JsonNode config;
        try (InputStream in = getClass().getResourceAsStream(
            "/META-INF/native-image/org.lifs-tools/jmztabm-cli/reflect-config.json")) {
            assertNotNull(in);
            config = MZTabCommandLine.createJsonMapper().readTree(in);
        }
        // Jackson finds the @JsonValue methods of these through reflection; without it the native
        // image writes NAME() ("LOGICAL", "INFO") instead of the value ("logical", "info")
        for (String name : List.of("org.lifstools.mztab2.model.ValidationMessage$CategoryEnum",
            "org.lifstools.mztab2.model.ValidationMessage$MessageTypeEnum",
            "org.lifstools.mztab2.model.ValidationLocation",
            "org.lifstools.mztab2.model.ValidationLocation$SectionEnum")) {
            boolean covered = false;
            for (JsonNode entry : config) {
                covered |= name.equals(entry.path("name").asText()) && entry.path("allDeclaredMethods").asBoolean();
            }
            assertTrue(covered, name);
        }
    }

    /** What a run printed with -o, and whether it failed (a non-zero exit). */
    private record Run(boolean failed, String output) {

        List<String> lines() {
            return output.lines().toList();
        }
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
        Path out = folder.resolve("out-" + System.nanoTime() + ".txt");
        List<String> all = new java.util.ArrayList<>(List.of(args));
        all.addAll(List.of("-o", out.toString()));
        CommandLine line = new DefaultParser().parse(options, all.toArray(String[]::new));
        boolean failed = MZTabCommandLine.handleValidationOptions(line, outOpt, levelOpt, serializeOpt,
            deserializeOpt, checkOpt, checkSemanticOpt);
        return new Run(failed, Files.readString(out, StandardCharsets.UTF_8));
    }
}
