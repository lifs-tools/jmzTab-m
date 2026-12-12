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

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;
import org.lifstools.mztab2.html.ReportTemplate.Slot;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.ValidationMessage;

/**
 * Writes an mzTab-M model and its validation messages as a single
 * self-contained HTML report. The data is embedded as a JSON block and is
 * streamed directly to the output.
 */
public final class MzTabHtmlWriter {

    private static final String DEFAULT_TITLE = "mzTab-M report";
    // blob: images are page-created (no network); Plotly's "Download plot as PNG" rasterises through one
    private static final String CSP_BASE = "default-src 'none'; script-src 'unsafe-inline'%s; "
            + "style-src 'unsafe-inline'; img-src data: blob:; font-src data:; connect-src 'none'; base-uri 'none'; form-action 'none'";

    // the report does not show a message's cause: it is the same text for every message of a code, so it
    // is left out of the embedded data instead of being repeated in every message (#245)
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .addMixIn(ValidationMessage.class, WithoutCause.class);

    @JsonIgnoreProperties(ValidationMessage.JSON_PROPERTY_CAUSE)
    private abstract static class WithoutCause {
    }

    /** The version of the bundled Plotly.js, as written by the build from the installed npm package. */
    static String plotlyVersion() {
        return Resources.plotlyVersion();
    }

    /** The version of the bundled SmilesDrawer, as written by the build from the installed npm package. */
    static String smilesDrawerVersion() {
        return Resources.smilesDrawerVersion();
    }

    /**
     * Lazily loaded, validated resources. Plain memoizing accessors are used
     * instead of holder classes so that a missing resource surfaces as an
     * IllegalStateException naming it.
     */
    private static final class Resources {

        private static Properties props;
        private static String viewerJs;
        private static String viewerCss;
        private static String plotlyJs;
        private static String plotlySri;
        private static String plotlyVersion;
        private static String smilesDrawerVersion;

        static synchronized Properties props() {
            if (props == null) {
                Properties p = new Properties();
                try (InputStream in = MzTabHtmlWriter.class.getResourceAsStream("html-report.properties")) {
                    if (in == null) {
                        throw new IllegalStateException("Missing classpath resource html-report.properties");
                    }
                    p.load(in);
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException("Cannot read html-report.properties", e);
                }
                props = p;
            }
            return props;
        }

        static synchronized String plotlyVersion() {
            if (plotlyVersion == null) {
                plotlyVersion = ReportTemplate.readResource("plotly-version.txt").trim();
            }
            return plotlyVersion;
        }

        static synchronized String smilesDrawerVersion() {
            if (smilesDrawerVersion == null) {
                smilesDrawerVersion = ReportTemplate.readResource("smilesdrawer-version.txt").trim();
            }
            return smilesDrawerVersion;
        }

        static String jmztabmVersion() {
            return props().getProperty("version");
        }

        static synchronized String viewerJs() {
            if (viewerJs == null) {
                String js = ReportTemplate.readResource("viewer.js");
                requireNoBreakout(js, "</script", "viewer.js");
                viewerJs = js;
            }
            return viewerJs;
        }

        static synchronized String viewerCss() {
            if (viewerCss == null) {
                String css = ReportTemplate.readResource("viewer.css");
                requireNoBreakout(css, "</style", "viewer.css");
                viewerCss = css;
            }
            return viewerCss;
        }

        static synchronized String plotlyJs() {
            if (plotlyJs == null) {
                String js = ReportTemplate.readResource("plotly.min.js");
                requireNoBreakout(js, "</script", "plotly.min.js");
                plotlyJs = js;
            }
            return plotlyJs;
        }

        static synchronized String plotlySri() {
            if (plotlySri == null) {
                plotlySri = sri(plotlyJs());
            }
            return plotlySri;
        }
    }

    private final HtmlReportOptions options;

    /**
     * Creates a writer with {@link HtmlReportOptions#defaults()}.
     */
    public MzTabHtmlWriter() {
        this(HtmlReportOptions.defaults());
    }

    /**
     * @param options the report options
     */
    public MzTabHtmlWriter(HtmlReportOptions options) {
        this.options = Objects.requireNonNull(options, "options");
    }

    /**
     * Writes the report as UTF-8. The stream is flushed but not closed.
     *
     * @param mzTab the model, or null for a messages-only report
     * @param messages the validation messages
     * @param out the target stream
     * @throws IOException on write failure
     */
    public void write(MzTab mzTab, List<ValidationMessage> messages, OutputStream out) throws IOException {
        Writer w = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), 1 << 16);
        ReportTemplate t = ReportTemplate.get();
        PlotlyMode mode = options.plotly();

        // Resolve (and validate) all resources before writing anything.
        String viewerCss = Resources.viewerCss();
        String viewerJs = Resources.viewerJs();
        String extraCss = options.extraCss();
        if (extraCss != null) {
            requireNoBreakout(extraCss, "</style", "extra CSS");
        }
        String plotlyJs = mode == PlotlyMode.INLINE ? Resources.plotlyJs() : null;
        String plotlySri = mode == PlotlyMode.CDN ? Resources.plotlySri() : null;
        String plotlyVersion = mode == PlotlyMode.NONE ? null : Resources.plotlyVersion();
        String smilesDrawerVersion = Resources.smilesDrawerVersion();
        String jmztabmVersion = Resources.jmztabmVersion();

        t.writeBefore(w, Slot.TITLE);
        w.write(escapeHtml(title(mzTab)));
        t.writeBefore(w, Slot.CSP);
        w.write("<meta http-equiv=\"Content-Security-Policy\" content=\"" + csp(mode) + "\">");
        t.writeBefore(w, Slot.STYLE);
        w.write("<style>");
        w.write(viewerCss);
        w.write("</style>");
        if (extraCss != null) {
            w.write("<style>");
            w.write(extraCss);
            w.write("</style>");
        }
        t.writeBefore(w, Slot.NOTICES);
        w.write(notices(mode, plotlyVersion, smilesDrawerVersion));
        t.writeBefore(w, Slot.PLOTLY);
        switch (mode) {
            case INLINE -> {
                w.write("<script>");
                w.write(plotlyJs);
                w.write("</script>");
            }
            case CDN -> w.write("<script src=\"https://cdn.plot.ly/plotly-cartesian-" + plotlyVersion
                    + ".min.js\" integrity=\"" + plotlySri + "\" crossorigin=\"anonymous\"></script>");
            case NONE -> {
            }
        }
        t.writeBefore(w, Slot.DATA);
        writeData(w, jmztabmVersion, mzTab, messages);
        t.writeBefore(w, Slot.VIEWER);
        w.write("<script>");
        w.write(viewerJs);
        w.write("</script>");
        t.writeTail(w);
        w.flush();
    }

    /**
     * Writes the report to a file, replacing existing content. Missing
     * parent directories are created.
     *
     * @param mzTab the model, or null for a messages-only report
     * @param messages the validation messages
     * @param file the target file
     * @throws IOException on write failure, or if a parent directory cannot
     * be created
     */
    public void write(MzTab mzTab, List<ValidationMessage> messages, Path file) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (OutputStream out = Files.newOutputStream(file)) {
            write(mzTab, messages, out);
        }
    }

    private void writeData(Writer w, String jmztabmVersion, MzTab mzTab, List<ValidationMessage> messages) throws IOException {
        // the mapper's factory already has MAPPER as codec; AUTO_CLOSE_TARGET is off so w stays open
        try (JsonGenerator g = MAPPER.getFactory().createGenerator(w)) {
            g.disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);
            g.setCharacterEscapes(new HtmlSafeCharacterEscapes());
            g.writeStartObject();
            g.writeObjectFieldStart("report_info");
            g.writeStringField("jmztabm_version", jmztabmVersion);
            g.writeStringField("generated", options.clock().instant().truncatedTo(ChronoUnit.SECONDS).toString());
            if (options.sourceFileName() == null) {
                g.writeNullField("source_file");
            } else {
                g.writeStringField("source_file", options.sourceFileName());
            }
            String version = mzTab != null && mzTab.getMetadata() != null ? mzTab.getMetadata().getMzTabVersion() : null;
            if (version == null) {
                g.writeNullField("mztab_version");
            } else {
                g.writeStringField("mztab_version", version);
            }
            g.writeStringField("plotly", options.plotly().name());
            g.writeEndObject();
            if (mzTab == null) {
                g.writeNullField("mztab");
            } else {
                g.writeObjectField("mztab", mzTab);
            }
            g.writeArrayFieldStart("messages");
            if (messages != null) {
                for (ValidationMessage m : messages) {
                    g.writeObject(m);
                }
            }
            g.writeEndArray();
            g.writeEndObject();
        }
    }

    private String title(MzTab mzTab) {
        if (options.title() != null && !options.title().isBlank()) {
            return options.title();
        }
        Metadata md = mzTab == null ? null : mzTab.getMetadata();
        if (md != null) {
            if (md.getTitle() != null && !md.getTitle().isBlank()) {
                return md.getTitle();
            }
            if (md.getMzTabID() != null && !md.getMzTabID().isBlank()) {
                return md.getMzTabID();
            }
        }
        return DEFAULT_TITLE;
    }

    private static String csp(PlotlyMode mode) {
        return String.format(CSP_BASE, mode == PlotlyMode.CDN ? " https://cdn.plot.ly" : "");
    }

    private static String notices(PlotlyMode mode, String plotlyVersion, String smilesDrawerVersion) {
        String plotly = switch (mode) {
            case INLINE -> " this report bundles Plotly.js (cartesian bundle) version " + plotlyVersion
                    + " (MIT license) and its d3 components (BSD-3-Clause/ISC). The license banner is at the start"
                    + " of the inlined Plotly script.";
            case CDN -> " this report loads Plotly.js (cartesian bundle) version " + plotlyVersion
                    + " (MIT license) from cdn.plot.ly.";
            case NONE -> "";
        };
        String bundled = " The viewer script bundles SmilesDrawer " + smilesDrawerVersion + " (MIT license) and chroma-js"
                + " (BSD-3-Clause; its ColorBrewer colors are Apache-2.0); their license"
                + " texts are in the banner at the start of that script.";
        // a comment must not contain "--" followed by ">"; the version strings come from the build
        return "<!-- Third-party notices:" + plotly.replace("-->", "-- >") + bundled.replace("-->", "-- >") + " -->";
    }

    static String escapeHtml(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * Fails if inlined content contains a closing tag that would break out of
     * its element.
     *
     * @param content the content to inline
     * @param closingTag the closing tag prefix, for example {@code </script}
     * @param name the resource name for the message
     */
    static void requireNoBreakout(String content, String closingTag, String name) {
        if (content.toLowerCase(Locale.ROOT).contains(closingTag)) {
            throw new IllegalStateException("Resource " + name + " contains " + closingTag
                    + " and cannot be inlined safely");
        }
    }

    private static String sri(String content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-384").digest(content.getBytes(StandardCharsets.UTF_8));
            return "sha384-" + Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
