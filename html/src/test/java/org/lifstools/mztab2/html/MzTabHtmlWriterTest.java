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
package org.lifstools.mztab2.html;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.ValidationMessage;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Tests for {@link MzTabHtmlWriter}.
 */
public class MzTabHtmlWriterTest {

    private static final String BASE = "/org/lifstools/mztab2/html/";
    private static final File EXAMPLES = new File(System.getProperty("basedir", "."), "../test-utils/src/main/resources/metabolomics");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static MzTab parse(File f) throws IOException {
        MzTabFileParser p = new MzTabFileParser(f);
        p.parse(new PrintStream(new ByteArrayOutputStream()), MZTabErrorType.Level.Info);
        return p.getMZTabFile();
    }

    private static MzTab lipidomics() throws IOException {
        return parse(new File(EXAMPLES, "lipidomics-example.mzTab"));
    }

    /** Files whose parse yields a model; a parse that throws fails the test. */
    static Stream<Arguments> exampleFiles() throws IOException {
        File[] files = EXAMPLES.listFiles((d, n) -> n.endsWith(".mztab") || n.endsWith(".mzTab"));
        Arrays.sort(files);
        List<Arguments> usable = new ArrayList<>();
        for (File f : files) {
            MzTab mz = parse(f);
            if (mz != null) {
                usable.add(Arguments.of(f.getName(), mz));
            }
        }
        return usable.stream();
    }

    private static String render(HtmlReportOptions o, MzTab mz, List<ValidationMessage> msgs) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new MzTabHtmlWriter(o).write(mz, msgs, out);
        return out.toString(StandardCharsets.UTF_8);
    }

    private static String render(MzTab mz) throws IOException {
        return render(HtmlReportOptions.defaults(), mz, List.of());
    }

    private static String extractData(String html) {
        String start = "id=\"mztab-data\">";
        int s = html.indexOf(start) + start.length();
        return html.substring(s, html.indexOf("</script>", s));
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = MzTabHtmlWriterTest.class.getResourceAsStream(BASE + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String cspOf(String html) {
        int s = html.indexOf("Content-Security-Policy\" content=\"");
        assertTrue(s > 0);
        s = html.indexOf("content=\"", s) + 9;
        return html.substring(s, html.indexOf('"', s));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("exampleFiles")
    public void writesEveryExampleFile(String name, MzTab mz) throws IOException {
        String html = render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE), mz, List.of());
        assertTrue(html.startsWith("<!DOCTYPE html>"));
        assertEquals(1, html.split("id=\"mztab-data\"", -1).length - 1);
        JsonNode data = MAPPER.readTree(extractData(html));
        assertTrue(data.has("mztab"));
    }

    @Test
    public void embeddedJsonRoundTrips() throws IOException {
        MzTab mz = lipidomics();
        JsonNode data = MAPPER.readTree(extractData(render(mz)));
        assertEquals(mz, MAPPER.treeToValue(data.get("mztab"), MzTab.class));
    }

    @Test
    public void escapesScriptBreakouts() throws IOException {
        MzTab mz = lipidomics();
        String evil = "</script><img src=x onerror=alert(1)>$1\u2028\u2029&";
        mz.getSmallMoleculeSummary().get(0).setChemicalName(List.of(evil));
        String html = render(mz);
        assertFalse(html.contains("</script><img"));
        String data = extractData(html);
        assertTrue(data.contains("\\u003c/script\\u003e"));
        assertTrue(data.contains("\\u2028"));
        assertTrue(data.contains("\\u2029"));
        assertTrue(data.contains("\\u0026"));
        assertFalse(data.contains("\u2028"));
        assertFalse(data.contains("\u2029"));
        assertFalse(data.contains("&"));
        MzTab back = MAPPER.treeToValue(MAPPER.readTree(data).get("mztab"), MzTab.class);
        assertEquals(List.of(evil), back.getSmallMoleculeSummary().get(0).getChemicalName());
    }

    @Test
    public void htmlEscapesTitle() throws IOException {
        String html = render(HtmlReportOptions.defaults().withTitle("a<b>\"c"), null, List.of());
        assertTrue(html.contains("<title>a&lt;b&gt;&quot;c</title>"));
    }

    @Test
    public void sourceFileRoundTripsInJsonOnly() throws IOException {
        String name = "x</script>\"&.mzTab";
        String html = render(HtmlReportOptions.defaults().withSourceFileName(name), null, List.of());
        JsonNode info = MAPPER.readTree(extractData(html)).get("report_info");
        assertEquals(name, info.get("source_file").asText());
        assertFalse(html.contains("x</script>"));
    }

    @Test
    public void titleFallsBackToMetadata() throws IOException {
        MzTab mz = lipidomics();
        mz.getMetadata().setTitle("T & <1>");
        assertTrue(render(mz).contains("<title>T &amp; &lt;1&gt;</title>"));
        mz.getMetadata().setTitle(null);
        assertTrue(render(mz).contains("<title>" + mz.getMetadata().getMzTabID() + "</title>"));
        assertTrue(render(null).contains("<title>mzTab-M report</title>"));
    }

    @Test
    public void plotlyModes() throws IOException {
        String ver = resource("plotly-version.txt").trim();
        assertTrue(ver != null && !ver.contains("${"));
        byte[] plotlyBytes;
        try (InputStream in = getClass().getResourceAsStream(BASE + "plotly.min.js")) {
            plotlyBytes = in.readAllBytes();
        }
        String sri = "sha384-" + Base64.getEncoder().encodeToString(sha384(plotlyBytes));
        String banner = resource("plotly.min.js").substring(0, 40);

        String inline = render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.INLINE), null, List.of());
        assertTrue(inline.contains(banner));
        // the Plotly bundle itself mentions cdn.plot.ly in a default setting, so check the tag and CSP
        assertFalse(inline.contains("<script src="));
        assertFalse(cspOf(inline).contains("cdn.plot.ly"));

        String cdn = render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.CDN), null, List.of());
        assertTrue(cdn.contains("<script src=\"https://cdn.plot.ly/plotly-cartesian-" + ver
                + ".min.js\" integrity=\"" + sri + "\" crossorigin=\"anonymous\"></script>"), "CDN tag");
        assertTrue(cspOf(cdn).contains("script-src 'unsafe-inline' https://cdn.plot.ly;"));
        assertFalse(cdn.contains(banner));

        String none = render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE), null, List.of());
        assertFalse(none.contains(banner));
        assertFalse(cspOf(none).contains("cdn.plot.ly"));
        assertFalse(none.contains("<script src="));
    }

    @Test
    public void cspIsStrict() throws IOException {
        String csp = cspOf(render(null));
        assertEquals("default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; "
                + "img-src data: blob:; font-src data:; connect-src 'none'; base-uri 'none'; form-action 'none'", csp);
    }

    private static final String CSP_TEMPLATE = "default-src 'none'; script-src 'unsafe-inline'%s; "
            + "style-src 'unsafe-inline'; img-src data: blob:; font-src data:; connect-src 'none'; "
            + "base-uri 'none'; form-action 'none'";

    @Test
    public void cspAllowsDataFonts() throws IOException {
        assertEquals(String.format(CSP_TEMPLATE, ""),
                cspOf(render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE), null, List.of())));
        assertEquals(String.format(CSP_TEMPLATE, " https://cdn.plot.ly"),
                cspOf(render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.CDN), null, List.of())));
    }

    @Test
    public void extraCssFollowsViewerCss() throws IOException {
        String html = render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE)
                .withExtraCss(":root{--accent:#16628F}"), null, List.of());
        String extra = "<style>:root{--accent:#16628F}</style>";
        assertTrue(html.contains(extra));
        assertTrue(html.indexOf(extra) > html.indexOf("</style>"));
        // the extra block begins immediately after the viewer's own
        assertTrue(html.contains("</style>" + extra));
        assertEquals(html.indexOf("</style>") + "</style>".length(), html.indexOf(extra));
    }

    @Test
    public void extraCssWithClosingTagIsRefused() {
        for (String css : List.of("a{}</style><script>x</script>", "a{}</STYLE >")) {
            // refused by the options themselves, before any writer or target file exists
            assertThrows(IllegalArgumentException.class,
                    () -> HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE).withExtraCss(css));
        }
    }

    @Test
    public void optionsToStringShowsTheExtraCssLengthNotItsContent() {
        String css = "x".repeat(1234) + "SECRET";
        String s = HtmlReportOptions.defaults().withExtraCss(css).toString();
        assertTrue(s.contains("extraCss=<1240 chars>"), s);
        assertFalse(s.contains("SECRET"));
        assertTrue(HtmlReportOptions.defaults().toString().contains("extraCss=null"));
    }

    @Test
    public void noExtraCssWritesOneStyleElement() throws IOException {
        String html = render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE), null, List.of());
        assertEquals(1, html.split("<style>", -1).length - 1);
    }

    @Test
    public void everyWithMethodKeepsExtraCss() {
        HtmlReportOptions base = HtmlReportOptions.defaults().withExtraCss("x{}");
        assertEquals("x{}", base.withPlotly(PlotlyMode.CDN).extraCss());
        assertEquals("x{}", base.withTitle("t").extraCss());
        assertEquals("x{}", base.withSourceFileName("f").extraCss());
        assertEquals("x{}", base.withClock(Clock.systemUTC()).extraCss());
    }

    @Test
    public void erroneousExampleFileGivesReportWithErrors() throws IOException {
        // spec 5.8 with a real file: the viewer's error banner is driven by the "error" messages. On this
        // branch a structural Error withholds the model, so this file gives a messages-only report; a
        // model with errors comes from semantic validation (see the CLI's toHtmlFullReportWithErrors).
        MzTabFileParser p = new MzTabFileParser(new File(EXAMPLES, "lipidomics-example-crosslink-error.mzTab"));
        MZTabErrorList errors = p.parse(new PrintStream(new ByteArrayOutputStream()), MZTabErrorType.Level.Info);
        List<ValidationMessage> msgs = MZTabErrorList.convertToValidationMessages(errors);
        JsonNode data = MAPPER.readTree(extractData(
                render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE), p.getMZTabFile(), msgs)));
        assertTrue(data.has("mztab"));
        assertEquals(p.getMZTabFile() == null, data.get("mztab").isNull());
        assertTrue(countErrors(data) > 0, data.get("messages").toString());
    }

    @Test
    public void modelWithErrorMessagesGivesFullReport() throws IOException {
        MzTab mz = lipidomics();
        ValidationMessage error = new ValidationMessage().code("sample_disease_must").message("no disease")
                .messageType(ValidationMessage.MessageTypeEnum.ERROR);
        JsonNode data = MAPPER.readTree(extractData(
                render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE), mz, List.of(error))));
        assertEquals(mz, MAPPER.treeToValue(data.get("mztab"), MzTab.class));
        assertEquals(1, countErrors(data));
    }

    @Test
    public void messageCauseIsLeftOutOfTheEmbeddedData() throws IOException {
        ValidationMessage msg = new ValidationMessage().code("123").message("boom").cause("why it is a problem")
                .suggestion("how to fix it");
        JsonNode m = MAPPER.readTree(extractData(render(HtmlReportOptions.defaults(), null, List.of(msg))))
                .get("messages").get(0);
        assertFalse(m.has("cause"), m.toString());
        assertEquals("how to fix it", m.path("suggestion").asText());
    }

    private static int countErrors(JsonNode data) {
        int n = 0;
        for (JsonNode m : data.get("messages")) {
            if ("error".equals(m.path("message_type").asText())) {
                n++;
            }
        }
        return n;
    }

    @Test
    public void nullModelWritesMessagesOnlyReport() throws IOException {
        ValidationMessage msg = new ValidationMessage().code("123").message("boom");
        JsonNode data = MAPPER.readTree(extractData(render(HtmlReportOptions.defaults(), null, List.of(msg))));
        assertTrue(data.get("mztab").isNull());
        assertTrue(data.get("report_info").get("mztab_version").isNull());
        assertEquals(1, data.get("messages").size());
        assertEquals("boom", data.get("messages").get(0).get("message").asText());
    }

    @Test
    public void generationTimeIsInjectable() throws IOException {
        Clock clock = Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC);
        HtmlReportOptions o = HtmlReportOptions.defaults().withClock(clock).withPlotly(PlotlyMode.NONE);
        MzTab mz = lipidomics();
        String a = render(o, mz, List.of());
        assertEquals(a, render(o, mz, List.of()));
        JsonNode info = MAPPER.readTree(extractData(a)).get("report_info");
        assertEquals("2026-12-08T10:00:00Z", info.get("generated").asText());
        assertEquals("NONE", info.get("plotly").asText());
        assertEquals(mz.getMetadata().getMzTabVersion(), info.get("mztab_version").asText());
        assertEquals(5, info.size());
        String v = info.get("jmztabm_version").asText(null);
        assertTrue(v != null && !v.isEmpty() && !v.contains("${"), "version=" + v);
    }

    @Test
    public void compactAndSizeBounded() throws IOException {
        File f = new File(EXAMPLES, "MouseLiver_negative.mzTab");
        MzTab mz = parse(f);
        String html = render(mz);
        String data = extractData(html);
        assertFalse(data.contains("\"\n  \""));
        assertFalse(data.contains("\n"));
        long dataBytes = data.getBytes(StandardCharsets.UTF_8).length;
        assertTrue(dataBytes <= 3.25 * f.length(), "data=" + dataBytes + " tsv=" + f.length());
        int runs = mz.getMetadata().getMsRun().size();
        assertEquals(runs, count(data, "\"location\":"));
    }

    @Test
    public void breakoutGuardRejectsClosingTags() {
        assertThrows(IllegalStateException.class,
                () -> MzTabHtmlWriter.requireNoBreakout("a</SCRIPT>b", "</script", "x.js"));
        assertThrows(IllegalStateException.class,
                () -> MzTabHtmlWriter.requireNoBreakout("a</Style >", "</style", "x.css"));
        assertDoesNotThrow(() -> MzTabHtmlWriter.requireNoBreakout("a<b", "</script", "x.js"));
    }

    @Test
    public void hostileMessageIsEscaped() throws IOException {
        String evil = "</script><b>&\u2029";
        ValidationMessage msg = new ValidationMessage().code("1").message(evil);
        String html = render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE), null, List.of(msg));
        assertFalse(html.contains("</script><b>"));
        String data = extractData(html);
        assertFalse(data.contains("&"));
        assertEquals(evil, MAPPER.readTree(data).get("messages").get(0).get("message").asText());
    }

    @Test
    public void streamStaysOpen() throws IOException {
        final boolean[] closed = {false};
        ByteArrayOutputStream out = new ByteArrayOutputStream() {
            @Override
            public void close() throws IOException {
                closed[0] = true;
                super.close();
            }
        };
        new MzTabHtmlWriter(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE)).write(null, List.of(), out);
        assertFalse(closed[0]);
        out.write('x');
        assertTrue(out.toString(StandardCharsets.UTF_8).endsWith("x"));
    }

    @Test
    public void blankTitleFallsBack() throws IOException {
        assertTrue(render(HtmlReportOptions.defaults().withTitle(" "), null, List.of())
                .contains("<title>mzTab-M report</title>"));
        assertTrue(render(HtmlReportOptions.defaults().withTitle(""), null, List.of())
                .contains("<title>mzTab-M report</title>"));
    }

    @Test
    public void noticesMatchMode() throws IOException {
        assertTrue(render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.INLINE), null, List.of())
                .contains("this report bundles Plotly.js"));
        assertTrue(render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.CDN), null, List.of())
                .contains("this report loads Plotly.js"));
        String none = render(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE), null, List.of());
        assertFalse(none.contains("Plotly.js (cartesian bundle)"));
        // SmilesDrawer and chroma-js are bundled in every mode
        for (PlotlyMode mode : PlotlyMode.values()) {
            String html = render(HtmlReportOptions.defaults().withPlotly(mode), null, List.of());
            int start = html.indexOf("<!-- Third-party notices:");
            assertTrue(start >= 0, "no notice for " + mode);
            String notice = html.substring(start, html.indexOf("-->", start) + 3);
            assertTrue(notice.contains("SmilesDrawer " + MzTabHtmlWriter.smilesDrawerVersion() + " (MIT license)"), mode.toString());
            assertTrue(notice.contains("chroma-js (BSD-3-Clause; its ColorBrewer colors are Apache-2.0)"), mode.toString());
            assertEquals(1, notice.split("-->", -1).length - 1, "only one --> in " + mode);
        }
    }

    @Test
    public void templateRejectsDuplicatePlaceholders() {
        String ok = "{{TITLE}}{{CSP}}{{STYLE}}{{NOTICES}}{{PLOTLY}}{{DATA}}{{VIEWER}}";
        assertDoesNotThrow(() -> new ReportTemplate(ok));
        assertThrows(IllegalStateException.class, () -> new ReportTemplate(ok + "{{DATA}}"));
        assertThrows(IllegalStateException.class, () -> new ReportTemplate("{{TITLE}}"));
    }

    @Test
    public void writesToFile() throws IOException {
        File tmp = Files.createTempFile("report", ".html").toFile();
        try {
            new MzTabHtmlWriter(HtmlReportOptions.defaults().withPlotly(PlotlyMode.NONE))
                    .write(null, List.of(), tmp.toPath());
            assertTrue(Files.readString(tmp.toPath()).startsWith("<!DOCTYPE html>"));
        } finally {
            tmp.delete();
        }
    }

    private static int count(String s, String sub) {
        int n = 0;
        for (int i = s.indexOf(sub); i >= 0; i = s.indexOf(sub, i + 1)) {
            n++;
        }
        return n;
    }

    private static byte[] sha384(byte[] b) {
        try {
            return MessageDigest.getInstance("SHA-384").digest(b);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @TempDir
    Path writeDir;

    @Test
    void writeCreatesMissingParentDirectories() throws IOException {
        Path file = writeDir.resolve("a").resolve("b").resolve("r.html");
        new MzTabHtmlWriter().write(null, new ArrayList<>(), file);
        assertTrue(Files.isRegularFile(file));
    }

    @Test
    void writeFailsWhenParentIsARegularFile() throws IOException {
        Path parent = Files.writeString(writeDir.resolve("plain"), "x");
        assertThrows(IOException.class,
                () -> new MzTabHtmlWriter().write(null, new ArrayList<>(), parent.resolve("r.html")));
    }
}
