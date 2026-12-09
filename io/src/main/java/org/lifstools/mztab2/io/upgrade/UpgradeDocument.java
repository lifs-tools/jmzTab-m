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

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * An mzTab-M file as a mutable list of {@link Line}s that is written back
 * byte-identically: the byte order mark, each line's own ending (LF or CRLF) and a
 * missing final newline are preserved.
 */
public final class UpgradeDocument {

    private static final char BOM = '\uFEFF';

    private final List<Line> lines;
    private final boolean bom;

    private UpgradeDocument(List<Line> lines, boolean bom) {
        this.lines = lines;
        this.bom = bom;
    }

    /**
     * Reads a file as UTF-8.
     *
     * @param path the file
     * @return the document
     * @throws IOException if the file cannot be read
     */
    public static UpgradeDocument read(Path path) throws IOException {
        String content;
        try {
            content = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(Files.readAllBytes(path))).toString();
        } catch (CharacterCodingException e) {
            throw new IOException(path + " is not valid UTF-8.", e);
        }
        boolean hasBom = !content.isEmpty() && content.charAt(0) == BOM;
        if (hasBom) {
            content = content.substring(1);
        }
        List<Line> result = new ArrayList<>();
        int start = 0;
        int n = content.length();
        while (start < n) {
            int nl = content.indexOf('\n', start);
            if (nl < 0) {
                result.add(new Line(content.substring(start), ""));
                break;
            }
            if (nl > start && content.charAt(nl - 1) == '\r') {
                result.add(new Line(content.substring(start, nl - 1), "\r\n"));
            } else {
                result.add(new Line(content.substring(start, nl), "\n"));
            }
            start = nl + 1;
        }
        return new UpgradeDocument(result, hasBom);
    }

    /**
     * Writes the document as UTF-8.
     *
     * @param path the target file
     * @throws IOException if the file cannot be written
     */
    public void write(Path path) throws IOException {
        StringBuilder sb = new StringBuilder();
        if (bom) {
            sb.append(BOM);
        }
        for (Line line : lines) {
            sb.append(line.text()).append(line.ending());
        }
        Files.write(path, sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * @return the live, mutable list of lines.
     */
    public List<Line> lines() {
        return lines;
    }

    /**
     * @return whether the file started with a byte order mark.
     */
    public boolean hasBom() {
        return bom;
    }

    /**
     * @param key the metadata key, the second cell of an MTD line
     * @return the first MTD line with that key
     */
    public Optional<Line> mtd(String key) {
        return lines.stream().filter(l -> isMtdWithKey(l, key)).findFirst();
    }

    /**
     * @param keyPattern a pattern that must match the whole metadata key
     * @return all MTD lines whose key matches
     */
    public List<Line> mtdMatching(Pattern keyPattern) {
        List<Line> result = new ArrayList<>();
        for (Line l : lines) {
            if ("MTD".equals(l.prefix())) {
                String[] cells = l.cells();
                if (cells.length > 1 && keyPattern.matcher(cells[1]).matches()) {
                    result.add(l);
                }
            }
        }
        return result;
    }

    private static boolean isMtdWithKey(Line l, String key) {
        if (!"MTD".equals(l.prefix())) {
            return false;
        }
        String[] cells = l.cells();
        return cells.length > 1 && cells[1].equals(key);
    }

    /**
     * Inserts a line after the anchor. The new line takes the anchor's ending; if the
     * anchor was a last line without one, the anchor gets the file's predominant ending
     * and the new line has none.
     *
     * @param anchor a line of this document
     * @param text the new line text
     * @return the new line
     */
    public Line insertAfter(Line anchor, String text) {
        int idx = indexOf(anchor);
        Line line;
        if (anchor.ending().isEmpty()) {
            anchor.setEnding(predominantEnding());
            line = new Line(text, "");
        } else {
            line = new Line(text, anchor.ending());
        }
        lines.add(idx + 1, line);
        return line;
    }

    /**
     * Inserts a line before the anchor, using the ending of the preceding line or, at the
     * start of the file, the anchor's ending or, if it has none, the file's predominant ending.
     *
     * @param anchor a line of this document
     * @param text the new line text
     * @return the new line
     */
    public Line insertBefore(Line anchor, String text) {
        Line line = new Line(text, "");
        insertBefore(anchor, line);
        return line;
    }

    /**
     * Moves a line before the anchor, keeping the line object, so that what refers to
     * it still finds it. The line is removed as by {@link #remove(Line)} and inserted as
     * by {@link #insertBefore(Line, String)}, with the ending that gives it.
     *
     * @param line the line to move, a line of this document
     * @param anchor a line of this document other than {@code line}
     */
    public void moveBefore(Line line, Line anchor) {
        remove(line);
        insertBefore(anchor, line);
    }

    private void insertBefore(Line anchor, Line line) {
        int idx = indexOf(anchor);
        String ending;
        if (idx > 0) {
            ending = lines.get(idx - 1).ending();
        } else {
            ending = anchor.ending().isEmpty() ? predominantEnding() : anchor.ending();
        }
        line.setEnding(ending);
        lines.add(idx, line);
    }

    /**
     * @param line the line to remove, by identity; if it was a last line without ending,
     * the new last line loses its ending too
     */
    public void remove(Line line) {
        int idx = indexOf(line);
        lines.remove(idx);
        if (line.ending().isEmpty() && idx > 0) {
            lines.get(idx - 1).setEnding("");
        }
    }

    /**
     * @param line a line of this document
     * @return its 1-based line number, found by identity
     */
    public int lineNumberOf(Line line) {
        return indexOf(line) + 1;
    }

    private int indexOf(Line line) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i) == line) {
                return i;
            }
        }
        throw new IllegalArgumentException("The line is not part of this document.");
    }

    private String predominantEnding() {
        int lf = 0;
        int crlf = 0;
        for (Line l : lines) {
            if ("\n".equals(l.ending())) {
                lf++;
            } else if ("\r\n".equals(l.ending())) {
                crlf++;
            }
        }
        return crlf > lf ? "\r\n" : "\n";
    }
}
