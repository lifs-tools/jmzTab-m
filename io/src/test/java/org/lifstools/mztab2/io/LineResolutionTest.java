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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.OptionalInt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.lifstools.mztab2.io.FixtureEdits.*;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.model.ValidationLocation.SectionEnum;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;

/**
 * The parser finds the line of a message made without one from its
 * location, and prints messages without a line by their location.
 */
class LineResolutionTest {

    @TempDir
    Path tempDir;

    private String base() throws IOException {
        // mzTab-version 2.0.0-M at line 2, no mzTab-profile
        return resource(LIPIDOMICS_EXAMPLE);
    }

    private static final String COLUNIT = "MTD\tcolunit-small_molecule\t";

    /** A colunit for a column the SML header does not have: Error-1029 at the key. */
    private String withUnknownColunit() throws IOException {
        return insertAfter(base(), "MTD\tcolunit-small_molecule_evidence\t",
            COLUNIT + "no_such_column=[UO, UO:0000010, second, ]");
    }

    @Test
    void keyLocationGetsKeyLine() throws IOException {
        String file = withUnknownColunit();
        MZTabError e = single(parse(tempDir, file), FormatErrorType.ColUnit);
        assertEquals(lineOf(file, COLUNIT), e.getLineNumber());
    }

    @Test
    void missingPropertyOfPresentElementGetsElementLine() throws IOException {
        String file = removeLine(base(), "MTD\tassay[1]-ms_run_ref\t");
        MZTabError e = errorsOf(parse(tempDir, file), LogicalErrorType.NotDefineInMetadata)
            .stream().filter(x -> x.getValues().get(0).equals("assay[1]-ms_run_ref"))
            .findFirst().orElseThrow();
        assertEquals(lineOf(file, "MTD\tassay[1]"), e.getLineNumber());
    }

    /** Summary and feature sections without evidence: Warn-2056 for the metadata section. */
    private String withoutEvidence() throws IOException {
        return removeLine(removeLine(base(), "SEH\t"), "SME\t");
    }

    @Test
    void sectionOnlyHasNoLine() throws IOException {
        // the inferred profile is not reported for mzTab-M 2.0 files (#422)
        MZTabError e = single(parse(tempDir, withoutEvidence()),
            LogicalErrorType.ProfileMSFDiscouraged);
        assertEquals(-1, e.getLineNumber());
    }

    @Test
    void lineOfKeyTableCellAndHeader() throws IOException {
        String file = base();
        MzTabFileParser parser = parse(tempDir, file);
        assertEquals(OptionalInt.of(lineOf(file, "MTD\tquantification_method\t")),
            parser.lineOf(Locations.metadataKey("quantification_method")));
        // the second SMF row; there is no 20th
        int firstRow = lineOf(file, "SMF\t");
        assertEquals(OptionalInt.of(firstRow + 1),
            parser.lineOf(Locations.tableCell(SectionEnum.SMF, 1, "exp_mass_to_charge")));
        assertEquals(OptionalInt.empty(),
            parser.lineOf(Locations.tableCell(SectionEnum.SMF, 19, "exp_mass_to_charge")));
        assertEquals(OptionalInt.of(lineOf(file, "SMH\t")),
            parser.lineOf(Locations.section(SectionEnum.SMH)));
        assertEquals(OptionalInt.empty(), parser.lineOf(Locations.section(SectionEnum.MTD)));
        assertEquals(OptionalInt.empty(), parser.lineOf(Locations.metadataKey("no_such_key")));
        assertEquals(OptionalInt.empty(), parser.lineOf(null));
    }

    @Test
    void jsonLineNumberResolved() throws IOException {
        String file = withUnknownColunit();
        MzTabFileParser parser = parse(tempDir, file);
        ValidationMessage message = MZTabErrorList.convertToValidationMessages(
            parser.getErrorList()).stream()
            .filter(m -> m.getCode().startsWith("[Error-1029]")).findFirst().orElseThrow();
        assertEquals((long) lineOf(file, COLUNIT), message.getLineNumber());
    }

    @Test
    void msDialLikeFileHasNoLineMinusOne() throws IOException {
        String file = insertAfter(withoutEvidence(), "MTD\tassay[1]-ms_run_ref\t",
            "MTD\tassay[1]-custom[1]\t[MS, MS:4000088, batch label, 1]");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        parse(tempDir, file, out);
        String printed = out.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("[Warn-2056] metadata section: "), printed);
        assertFalse(printed.contains("line -1"), printed);
    }

    @Test
    void hashWithoutMethodIsAWarningAtItsLine() throws IOException {
        // Warn-2033 comes from refine(), after the line loop; a SHOULD rule,
        // so it keeps the model (#402)
        String file = insertAfter(base(), "MTD\tms_run[1]-location\t",
            "MTD\tms_run[1]-hash\tdeadbeef");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MzTabFileParser parser = parse(tempDir, file, out);
        MZTabError e = single(parser, LogicalErrorType.MsRunHashMethodNotDefined);
        assertEquals(uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType.Level.Warn,
            e.getType().getLevel());
        assertEquals(lineOf(file, "MTD\tms_run[1]-hash\t"), e.getLineNumber());
        assertTrue(parser.getMZTabFile() != null, "a warning must not drop the model");
        assertFalse(out.toString(StandardCharsets.UTF_8).contains("line -1"),
            out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void fatalErrorIsPrintedWhenTheListIsFull() throws IOException {
        // the fatal LineOrder error (a metadata line after the tables)
        // arrives after a message of the line loop (Warn-1049)
        String file = insertAfter(insertAfter(base(), "MTD\tms_run[1]-location\t",
            "MTD\tlab_notebook\tpage 7"), "SME\t4\t", "MTD\tcustom[99]\t[,,late,]");
        Path path = java.nio.file.Files.writeString(tempDir.resolve("full.mztab"), file);
        // the messages before it fill the list exactly
        int before = parse(tempDir, file).getErrorList().size() - 1;
        assertTrue(before > 0);
        for (int max = before; max <= before + 1; max++) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MzTabFileParser parser = new MzTabFileParser(path.toFile());
            parser.parse(out, uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType.Level.Info, max);
            String printed = out.toString(StandardCharsets.UTF_8);
            assertTrue(printed.contains("[Error-" + LogicalErrorType.LineOrder.getCode() + "] line "
                + lineOf(file, "MTD\tcustom[99]\t")),
                "max " + max + ": " + printed);
        }
    }

    @Test
    void missingReferenceGetsTheLineOfItsKey() throws IOException {
        // the key is in the file: its line, not the element's first line
        String file = insertAfter(removeLine(base(), "MTD\tstudy_variable[1]-assay_refs\t"),
            "MTD\tstudy_variable[1]\t", "MTD\tstudy_variable[1]-assay_refs\tassay[1]|assay[7]");
        MZTabError e = errorsOf(parse(tempDir, file), LogicalErrorType.NotDefineInMetadata)
            .stream().filter(x -> x.getValues().get(0).startsWith("study_variable[1]-assay_refs"))
            .findFirst().orElseThrow();
        assertEquals(lineOf(file, "MTD\tstudy_variable[1]-assay_refs\t"), e.getLineNumber());
    }
}
