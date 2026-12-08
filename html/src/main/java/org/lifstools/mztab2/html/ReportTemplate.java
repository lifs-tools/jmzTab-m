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
import java.util.EnumMap;
import java.util.Map;

/**
 * The report template, split at its literal <code>{{NAME}}</code> placeholders.
 */
final class ReportTemplate {

    /** The template placeholders, in document order. */
    enum Slot {
        TITLE, CSP, STYLE, NOTICES, PLOTLY, DATA, VIEWER;

        String placeholder() {
            return "{{" + name() + "}}";
        }
    }

    private static final String RESOURCE = "report-template.html";

    private static volatile ReportTemplate instance;

    /** Text preceding each slot, starting after the previous slot. */
    private final Map<Slot, String> before = new EnumMap<>(Slot.class);
    private final String tail;

    ReportTemplate(String template) {
        int pos = 0;
        for (Slot slot : Slot.values()) {
            String ph = slot.placeholder();
            int idx = template.indexOf(ph, pos);
            if (idx < 0) {
                throw new IllegalStateException("Template " + RESOURCE + " is missing placeholder " + ph
                        + " (or it is out of order)");
            }
            if (template.indexOf(ph, idx + ph.length()) >= 0 || template.indexOf(ph) != idx) {
                throw new IllegalStateException("Template " + RESOURCE + " contains placeholder " + ph
                        + " more than once");
            }
            before.put(slot, template.substring(pos, idx));
            pos = idx + ph.length();
        }
        tail = template.substring(pos);
    }

    static ReportTemplate get() {
        ReportTemplate t = instance;
        if (t == null) {
            t = new ReportTemplate(readResource(RESOURCE));
            instance = t;
        }
        return t;
    }

    /** Writes the template text between the previous slot and the given slot. */
    void writeBefore(Writer out, Slot slot) throws IOException {
        out.write(before.get(slot));
    }

    /** Writes the template text after the last slot. */
    void writeTail(Writer out) throws IOException {
        out.write(tail);
    }

    static String readResource(String name) {
        try (InputStream in = ReportTemplate.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read classpath resource " + name, e);
        }
    }
}
