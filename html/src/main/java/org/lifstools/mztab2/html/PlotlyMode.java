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

/**
 * How the Plotly.js library is made available to the report.
 */
public enum PlotlyMode {
    /** Embed the bundled Plotly.js in the report (fully offline). */
    INLINE,
    /** Reference Plotly.js from cdn.plot.ly with a subresource integrity hash. */
    CDN,
    /** Do not include Plotly.js; the report renders without plots. */
    NONE
}
