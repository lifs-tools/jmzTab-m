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
package org.lifstools.mztab2.io.upgrade;

/**
 * One line of an mzTab-M file. Identity matters: a line is located in its
 * {@link UpgradeDocument} by reference, so this class deliberately does not
 * override {@code equals} or {@code hashCode}.
 */
public final class Line {

    private String text;
    private String ending;

    Line(String text, String ending) {
        this.text = text;
        this.ending = ending;
    }

    /**
     * @return the line text without its line ending.
     */
    public String text() {
        return text;
    }

    /**
     * @param text the new line text, without a line ending.
     */
    public void setText(String text) {
        this.text = text;
    }

    /**
     * @return the line ending, {@code "\n"}, {@code "\r\n"} or {@code ""} for a last line without one.
     */
    public String ending() {
        return ending;
    }

    void setEnding(String ending) {
        this.ending = ending;
    }

    /**
     * @return the text before the first tab, for example {@code MTD}, {@code SML} or {@code COM}.
     */
    public String prefix() {
        int tab = text.indexOf('\t');
        return tab < 0 ? text : text.substring(0, tab);
    }

    /**
     * @return the tab-separated cells, including trailing empty ones.
     */
    public String[] cells() {
        return text.split("\t", -1);
    }

    @Override
    public String toString() {
        return text;
    }
}
