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

import java.time.Clock;
import java.util.Locale;
import java.util.Objects;

/**
 * Options for {@link MzTabHtmlWriter}.
 *
 * @param plotly the Plotly delivery mode
 * @param title the report title, or null to derive it from the mzTab metadata
 * @param sourceFileName the name of the source file, or null
 * @param clock the clock used for the generation timestamp
 * @param extraCss a stylesheet written after the viewer's own, or null
 */
public record HtmlReportOptions(PlotlyMode plotly, String title, String sourceFileName, Clock clock,
        String extraCss) {

    /**
     * Validates the required components and refuses extra CSS that contains {@code </style}.
     */
    public HtmlReportOptions {
        Objects.requireNonNull(plotly, "plotly");
        Objects.requireNonNull(clock, "clock");
        if (extraCss != null && extraCss.toLowerCase(Locale.ROOT).contains("</style")) {
            throw new IllegalArgumentException("extraCss contains </style and cannot be inlined safely");
        }
    }

    /**
     * @return a description that shows the length of the extra CSS instead of its (possibly very large) content
     */
    @Override
    public String toString() {
        return "HtmlReportOptions[plotly=" + plotly + ", title=" + title + ", sourceFileName=" + sourceFileName
                + ", clock=" + clock + ", extraCss=" + (extraCss == null ? "null" : "<" + extraCss.length() + " chars>")
                + "]";
    }

    /**
     * @return the default options: INLINE, no title, no source file, system UTC clock, no extra CSS
     */
    public static HtmlReportOptions defaults() {
        return new HtmlReportOptions(PlotlyMode.INLINE, null, null, Clock.systemUTC(), null);
    }

    /**
     * @param m the Plotly mode
     * @return a copy with the given Plotly mode
     */
    public HtmlReportOptions withPlotly(PlotlyMode m) {
        return new HtmlReportOptions(m, title, sourceFileName, clock, extraCss);
    }

    /**
     * @param t the title
     * @return a copy with the given title
     */
    public HtmlReportOptions withTitle(String t) {
        return new HtmlReportOptions(plotly, t, sourceFileName, clock, extraCss);
    }

    /**
     * @param s the source file name
     * @return a copy with the given source file name
     */
    public HtmlReportOptions withSourceFileName(String s) {
        return new HtmlReportOptions(plotly, title, s, clock, extraCss);
    }

    /**
     * @param c the clock
     * @return a copy with the given clock
     */
    public HtmlReportOptions withClock(Clock c) {
        return new HtmlReportOptions(plotly, title, sourceFileName, c, extraCss);
    }

    /**
     * @param css a stylesheet written in a second {@code <style>} element after the viewer's own, so it can
     * override the viewer's CSS variables; it may embed fonts as {@code data:} URLs. Must not contain
     * {@code </style}.
     * @throws IllegalArgumentException if the CSS contains {@code </style}
     * @return a copy with the given extra CSS
     */
    public HtmlReportOptions withExtraCss(String css) {
        return new HtmlReportOptions(plotly, title, sourceFileName, clock, css);
    }
}
