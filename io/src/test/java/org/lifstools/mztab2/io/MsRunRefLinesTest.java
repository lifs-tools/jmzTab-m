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
package org.lifstools.mztab2.io;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.*;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.MzTab;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * An assay with several ms runs, e.g. fractions, has one
 * assay[n]-ms_run_ref line per run. The writer joined the runs with "|" in
 * one line, which the reader rejected with Error-1002 (#406). The writer now
 * writes one line per run; the joined form of files written before is read,
 * with Warn-1051.
 */
class MsRunRefLinesTest {

    private static final String RUN_REF = "MTD\tassay[1]-ms_run_ref\t";

    @TempDir
    Path tempDir;

    @Test
    void oneLinePerRunIsRead() throws IOException {
        MzTabFileParser parser = parse(twoRuns());
        assertFalse(parser.getErrorList().hasErrors(), parser.getErrorList().toString());
        assertEquals(List.of(1, 2), runIds(parser.getMZTabFile()));
    }

    @Test
    void writerWritesOneLinePerRun() throws IOException {
        String written = write(parse(twoRuns()).getMZTabFile());
        assertEquals(List.of(RUN_REF + "ms_run[1]", RUN_REF + "ms_run[2]"),
            written.lines().filter(l -> l.startsWith(RUN_REF)).toList(), written);
    }

    @Test
    void tsvRoundTrip() throws IOException {
        MzTab first = parse(twoRuns()).getMZTabFile();
        MzTabFileParser again = parse(write(first));
        assertFalse(again.getErrorList().hasErrors(), again.getErrorList().toString());
        assertTrue(errorsOf(again, FormatErrorType.JoinedReferenceList).isEmpty(), again.getErrorList().toString());
        assertEquals(List.of(1, 2), runIds(again.getMZTabFile()));
        assertEquals(first.getMetadata(), again.getMZTabFile().getMetadata());
    }

    @Test
    void jsonRoundTrip() throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        MzTab first = parse(twoRuns()).getMZTabFile();
        MzTab fromJson = mapper.readValue(mapper.writeValueAsString(first), MzTab.class);
        assertEquals(List.of(1, 2), runIds(fromJson));
        MzTabFileParser again = parse(write(fromJson));
        assertFalse(again.getErrorList().hasErrors(), again.getErrorList().toString());
        assertEquals(List.of(1, 2), runIds(again.getMZTabFile()));
    }

    @Test
    void joinedFormIsReadWithAWarning() throws IOException {
        MzTabFileParser lines = parse(twoRuns());
        String file = joined("ms_run[1]|ms_run[2]");
        MzTabFileParser parser = parse(file);
        MZTabError e = single(parser, FormatErrorType.JoinedReferenceList);
        assertEquals(MZTabErrorType.Level.Warn, e.getType().getLevel());
        assertEquals(1051, e.getType().getCode());
        assertEquals(lineOf(file, RUN_REF), e.getLineNumber());
        assertTrue(e.getMessage().contains("\"assay[1]-ms_run_ref\""), e.getMessage());
        assertTrue(e.getMessage().contains("\"ms_run[1]|ms_run[2]\""), e.getMessage());
        assertEquals(lines.getErrorList().size() + 1, parser.getErrorList().size(), parser.getErrorList().toString());
        assertEquals(lines.getMZTabFile().getMetadata(), parser.getMZTabFile().getMetadata());
    }

    @Test
    void joinedFormWithAnotherValueIsStillAnError() throws IOException {
        MzTabFileParser parser = parse(joined("ms_run[1]|run 2"));
        single(parser, FormatErrorType.IndexedElement);
        assertTrue(errorsOf(parser, FormatErrorType.JoinedReferenceList).isEmpty(), parser.getErrorList().toString());
    }

    @Test
    void undefinedRunInTheJoinedFormGivesTheSameErrorsAsInItsOwnLine() throws IOException {
        MzTabFileParser lines = parse(twoRuns().replace(RUN_REF + "ms_run[2]\n", RUN_REF + "ms_run[9]\n"));
        MzTabFileParser parser = parse(joined("ms_run[1]|ms_run[9]"));
        single(parser, FormatErrorType.JoinedReferenceList);
        assertTrue(lines.getErrorList().hasErrors(), lines.getErrorList().toString());
        assertEquals(typesOf(lines), typesOf(parser).stream()
            .filter(t -> t != FormatErrorType.JoinedReferenceList).toList());
    }

    /** The lipidomics example with a second run, ms_run[2], of assay[1]. */
    private String twoRuns() throws IOException {
        String file = resource(LIPIDOMICS_EXAMPLE);
        String anchor = "MTD\tms_run[1]-instrument_ref\t";
        file = insertAfter(file, anchor, "MTD\tms_run[2]-instrument_ref\tinstrument[1]");
        file = insertAfter(file, anchor, "MTD\tms_run[2]-scan_polarity[1]\t[MS, MS:1000130, positive scan, ]");
        file = insertAfter(file, anchor, "MTD\tms_run[2]-id_format\t[MS, MS:1000768, Thermo nativeID format, ]");
        file = insertAfter(file, anchor, "MTD\tms_run[2]-format\t[MS, MS:1000584, mzML file, ]");
        file = insertAfter(file, anchor, "MTD\tms_run[2]-location\tfile:///C:/data/QEx-1273-prm-sp2.mzML");
        return insertAfter(file, RUN_REF + "ms_run[1]", RUN_REF + "ms_run[2]");
    }

    /** {@link #twoRuns()} with both runs in one line. */
    private String joined(String value) throws IOException {
        String file = twoRuns();
        String lines = RUN_REF + "ms_run[1]\n" + RUN_REF + "ms_run[2]\n";
        assertTrue(file.contains(lines));
        return file.replace(lines, RUN_REF + value + "\n");
    }

    private static List<Integer> runIds(MzTab mzTab) {
        assertNotNull(mzTab);
        return mzTab.getMetadata().getAssay().get(0).getMsRunRef().stream().map(MsRun::getId).toList();
    }

    private static List<MZTabErrorType> typesOf(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream().map(MZTabError::getType).toList();
    }

    private static String write(MzTab mzTab) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8)) {
            new MzTabNonValidatingWriter().write(writer, mzTab);
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private MzTabFileParser parse(String content) throws IOException {
        return FixtureEdits.parse(tempDir, content);
    }
}
