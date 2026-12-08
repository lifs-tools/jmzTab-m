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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/**
 * Checks that the viewer build output and the report template are on the
 * classpath.
 */
public class ResourcesTest {

    private static final String BASE = "/org/lifstools/mztab2/html/";

    private static final List<String> PLACEHOLDERS = Arrays.asList(
            "{{TITLE}}", "{{CSP}}", "{{STYLE}}", "{{NOTICES}}", "{{PLOTLY}}", "{{DATA}}", "{{VIEWER}}");

    private String read(String name) throws IOException {
        try (InputStream in = getClass().getResourceAsStream(BASE + name)) {
            assertNotNull(in, "missing classpath resource " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    public void testViewerResourcesOnClasspath() throws IOException {
        for (String name : Arrays.asList("viewer.js", "viewer.css", "plotly.min.js",
                "PLOTLY-LICENSE.txt", "smilesdrawer-version.txt", "SMILESDRAWER-LICENSE.txt", "CHROMA-LICENSE.txt", "report-template.html", "html-report.properties")) {
            assertNotNull(getClass().getResource(BASE + name), "missing classpath resource " + name);
        }
    }

    @Test
    public void testTemplatePlaceholdersOnceInOrder() throws IOException {
        String template = read("report-template.html");
        int last = -1;
        for (String placeholder : PLACEHOLDERS) {
            int first = template.indexOf(placeholder);
            assertTrue(first >= 0, placeholder + " missing");
            assertEquals(first, template.lastIndexOf(placeholder), placeholder + " occurs more than once");
            assertTrue(first > last, placeholder + " out of order");
            last = first;
        }
        assertTrue(template.indexOf("<div id=\"app\"></div>") < template.indexOf("{{DATA}}"));
    }

    @Test
    public void testTemplateExplainsThatJavaScriptIsNeeded() throws IOException {
        String template = read("report-template.html");
        int noscript = template.indexOf("<noscript>");
        assertTrue(noscript > template.indexOf("<body>"), "no <noscript> in the body");
        assertTrue(template.indexOf("</noscript>") > noscript);
        assertTrue(template.substring(noscript, template.indexOf("</noscript>")).contains("JavaScript"));
    }

    @Test
    public void testPropertiesFiltered() throws IOException {
        Properties props = new Properties();
        try (InputStream in = getClass().getResourceAsStream(BASE + "html-report.properties")) {
            assertNotNull(in);
            props.load(in);
        }
        String version = props.getProperty("version");
        assertNotNull(version);
        assertFalse(version.isEmpty());
        assertFalse(version.startsWith("${"), "version was not filtered: " + version);
        assertNull(props.getProperty("plotly.version"), "the Plotly version comes from plotly-version.txt");
    }

    @Test
    public void testPlotlyVersionMatchesBundledFile() throws IOException {
        String version = read("plotly-version.txt").trim();
        String plotly = read("plotly.min.js");
        assertTrue(plotly.contains("plotly.js (cartesian - minified) v" + version + "\n"),
                "plotly-version.txt does not match the bundled plotly.min.js header");
    }

    @Test
    public void testSmilesDrawerVersionAndBanner() throws IOException {
        String version = read("smilesdrawer-version.txt").trim();
        assertFalse(version.isEmpty());
        assertEquals(version, MzTabHtmlWriter.smilesDrawerVersion());
        String viewer = read("viewer.js");
        assertTrue(viewer.startsWith("/*! SmilesDrawer " + version), "viewer.js must start with the SmilesDrawer licence banner");
        assertTrue(viewer.contains("Gregor Aisch"), "viewer.js must carry the chroma-js copyright line");
    }

    @Test
    public void testPlotlyVersionIsInstalledPackageVersion() throws IOException {
        Path pkg = Path.of(System.getProperty("basedir", "."), "node_modules/plotly.js-cartesian-dist-min/package.json");
        String json = Files.readString(pkg);
        Matcher m = Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        assertTrue(m.find());
        assertEquals(m.group(1), read("plotly-version.txt").trim());
        assertEquals(m.group(1), MzTabHtmlWriter.plotlyVersion());
    }
}
