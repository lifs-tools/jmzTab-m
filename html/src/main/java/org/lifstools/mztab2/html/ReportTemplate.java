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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The report template, split at its literal <code>{{NAME}}</code> placeholders.
 */
final class ReportTemplate {

    static final String[] PLACEHOLDERS = {"{{TITLE}}", "{{CSP}}", "{{STYLE}}", "{{NOTICES}}", "{{PLOTLY}}",
        "{{DATA}}", "{{VIEWER}}"};

    private static final ReportTemplate INSTANCE = new ReportTemplate(
            readResource("report-template.html"));

    private final List<String> pieces = new ArrayList<>();

    ReportTemplate(String template) {
        int pos = 0;
        for (String placeholder : PLACEHOLDERS) {
            int idx = template.indexOf(placeholder, pos);
            if (idx < 0) {
                throw new IllegalStateException("Template is missing placeholder " + placeholder);
            }
            pieces.add(template.substring(pos, idx));
            pos = idx + placeholder.length();
        }
        pieces.add(template.substring(pos));
    }

    static ReportTemplate get() {
        return INSTANCE;
    }

    /**
     * @param index index into {@link #PLACEHOLDERS}; piece index is the text
     * before that placeholder, {@code PLACEHOLDERS.length} the trailing text
     */
    void writePiece(Writer out, int index) throws IOException {
        out.write(pieces.get(index));
    }

    static String readResource(String name) {
        try (InputStream in = ReportTemplate.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
