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
    private static final String CSP_BASE = "default-src 'none'; script-src 'unsafe-inline'%s; "
            + "style-src 'unsafe-inline'; img-src data:; connect-src 'none'; base-uri 'none'; form-action 'none'";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Lazily loaded properties and resource hashes. */
    private static final class Resources {

        static final Properties PROPS = loadProps();
        static final String PLOTLY_VERSION = PROPS.getProperty("plotly.version");
        static final String JMZTABM_VERSION = PROPS.getProperty("version");
        static final String PLOTLY_JS = ReportTemplate.readResource("plotly.min.js");
        static final String VIEWER_JS = ReportTemplate.readResource("viewer.js");
        static final String VIEWER_CSS = ReportTemplate.readResource("viewer.css");
        static final String PLOTLY_SRI = sri(PLOTLY_JS);

        private static Properties loadProps() {
            Properties p = new Properties();
            try (InputStream in = MzTabHtmlWriter.class.getResourceAsStream("html-report.properties")) {
                if (in == null) {
                    throw new IllegalStateException("Missing html-report.properties");
                }
                p.load(in);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            return p;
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

        // Fail fast before writing anything.
        if (mode == PlotlyMode.INLINE) {
            requireNoBreakout(Resources.PLOTLY_JS, "</script", "plotly.min.js");
        }
        requireNoBreakout(Resources.VIEWER_JS, "</script", "viewer.js");
        requireNoBreakout(Resources.VIEWER_CSS, "</style", "viewer.css");

        t.writePiece(w, 0);
        w.write(escapeHtml(title(mzTab)));
        t.writePiece(w, 1);
        w.write("<meta http-equiv=\"Content-Security-Policy\" content=\"" + csp(mode) + "\">");
        t.writePiece(w, 2);
        w.write("<style>");
        w.write(Resources.VIEWER_CSS);
        w.write("</style>");
        t.writePiece(w, 3);
        w.write(notices());
        t.writePiece(w, 4);
        switch (mode) {
            case INLINE -> {
                w.write("<script>");
                w.write(Resources.PLOTLY_JS);
                w.write("</script>");
            }
            case CDN -> w.write("<script src=\"https://cdn.plot.ly/plotly-cartesian-" + Resources.PLOTLY_VERSION
                    + ".min.js\" integrity=\"" + Resources.PLOTLY_SRI + "\" crossorigin=\"anonymous\"></script>");
            case NONE -> {
            }
        }
        t.writePiece(w, 5);
        w.flush();
        writeData(w, mzTab, messages);
        t.writePiece(w, 6);
        w.write("<script>");
        w.write(Resources.VIEWER_JS);
        w.write("</script>");
        t.writePiece(w, 7);
        w.flush();
    }

    /**
     * Writes the report to a file, replacing existing content.
     *
     * @param mzTab the model, or null for a messages-only report
     * @param messages the validation messages
     * @param file the target file
     * @throws IOException on write failure
     */
    public void write(MzTab mzTab, List<ValidationMessage> messages, Path file) throws IOException {
        try (OutputStream out = Files.newOutputStream(file)) {
            write(mzTab, messages, out);
        }
    }

    private void writeData(Writer w, MzTab mzTab, List<ValidationMessage> messages) throws IOException {
        JsonGenerator g = MAPPER.getFactory().createGenerator(w);
        g.disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);
        g.setCharacterEscapes(new HtmlSafeCharacterEscapes());
        g.setCodec(MAPPER);
        g.writeStartObject();
        g.writeObjectFieldStart("report_info");
        g.writeStringField("jmztabm_version", Resources.JMZTABM_VERSION);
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
        g.close();
    }

    private String title(MzTab mzTab) {
        if (options.title() != null) {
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

    private static String notices() {
        return "<!-- Third-party notices: this report bundles Plotly.js (cartesian bundle) version "
                + Resources.PLOTLY_VERSION + ", MIT license, which includes d3 components "
                + "(BSD-3-Clause/ISC). See the /*! ... */ banner comment in the Plotly script for details. -->";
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
