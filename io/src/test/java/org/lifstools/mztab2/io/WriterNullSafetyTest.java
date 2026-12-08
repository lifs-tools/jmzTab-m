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
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import org.lifstools.mztab2.model.SmallMoleculeFeature;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The writer copes with null tables and null lists in the model (#282), and
 * writes every row with exactly as many cells as its table header (#283).
 */
public class WriterNullSafetyTest {

    private static final String RESOURCE = "/metabolomics/MTBLS263.mztab";

    @TempDir
    Path tempDir;

    @Test
    void nullFeatureAndEvidenceTablesAreWrittenLikeEmptyTables() throws IOException {
        MzTab mzTab = parse(RESOURCE);
        mzTab.setSmallMoleculeFeature(null);
        mzTab.setSmallMoleculeEvidence(null);
        String written = write(mzTab);
        // mzTab-M 2.0 declares no profile, so the headers of empty tables are written
        assertTrue(written.contains("\nSFH\t"), written);
        assertTrue(written.contains("\nSEH\t"), written);
        assertFalse(written.contains("\nSMF\t"), written);
        assertFalse(written.contains("\nSME\t"), written);
    }

    @Test
    void nullSummaryTableIsWrittenLikeAnEmptyTable() throws IOException {
        MzTab mzTab = parse(RESOURCE);
        mzTab.setSmallMoleculeSummary(null);
        String written = write(mzTab);
        assertTrue(written.contains("\nSMH\t"), written);
        assertFalse(written.contains("\nSML\t"), written);
    }

    @Test
    void nullAssayStudyVariableAndIdConfidenceMeasureListsDoNotBreakTheHeaders() throws IOException {
        MzTab mzTab = parse(RESOURCE);
        mzTab.getMetadata().setAssay(null);
        mzTab.getMetadata().setStudyVariable(null);
        mzTab.getMetadata().setIdConfidenceMeasure(null);
        mzTab.getSmallMoleculeSummary().forEach(sml -> {
            sml.setAbundanceAssay(null);
            sml.setAbundanceStudyVariable(null);
            sml.setAbundanceVariationStudyVariable(null);
        });
        mzTab.getSmallMoleculeFeature().forEach(smf -> smf.setAbundanceAssay(null));
        mzTab.getSmallMoleculeEvidence().forEach(sme -> sme.setIdConfidenceMeasure(null));
        String written = write(mzTab);
        assertFalse(written.contains("abundance_assay["), written);
        assertFalse(written.contains("abundance_study_variable["), written);
        assertFalse(written.contains("id_confidence_measure["), written);
    }

    @Test
    void nullSummaryUriIsWrittenAsNull() throws IOException {
        MzTab mzTab = parse(RESOURCE);
        SmallMoleculeSummary sml = mzTab.getSmallMoleculeSummary().get(0);
        sml.setUri(null);
        Path file = writeFile(mzTab);
        List<String> header = cells(file, "SMH").get(0);
        List<String> row = cells(file, "SML").get(0);
        assertEquals("null", row.get(header.indexOf("uri")));
        assertNoErrors(file);
    }

    @Test
    void spectraRefWithoutMsRunIsRejectedWithAMessageInsteadOfANullPointerException() throws IOException {
        MzTab mzTab = parse(RESOURCE);
        SmallMoleculeEvidence sme = mzTab.getSmallMoleculeEvidence().get(0);
        sme.getSpectraRef().get(0).setMsRun(null);
        IOException ex = assertThrows(IOException.class, () -> write(mzTab));
        assertTrue(String.valueOf(ex.getMessage()).contains("spectra_ref"), ex::getMessage);
        assertFalse(ex.getCause() instanceof NullPointerException, ex::toString);
    }

    @Test
    void rowsWithShortOrMissingListsAndOptColumnsHaveAsManyCellsAsTheHeader() throws IOException {
        MzTab mzTab = parse(RESOURCE);
        List<SmallMoleculeSummary> smls = mzTab.getSmallMoleculeSummary();
        // one study variable value instead of two
        smls.get(0).setAbundanceStudyVariable(new ArrayList<>(Arrays.asList(
            smls.get(0).getAbundanceStudyVariable().get(0))));
        // the opt column of the other rows is missing in this one
        smls.get(1).setOpt(null);
        smls.get(2).setAbundanceAssay(null);
        SmallMoleculeFeature smf = mzTab.getSmallMoleculeFeature().get(0);
        smf.setAbundanceAssay(null);
        smf.setOpt(null);
        SmallMoleculeEvidence sme = mzTab.getSmallMoleculeEvidence().get(0);
        sme.setIdConfidenceMeasure(null);
        sme.setOpt(null);

        Path file = writeFile(mzTab);
        assertRowsMatchHeader(file, "SMH", "SML");
        assertRowsMatchHeader(file, "SFH", "SMF");
        assertRowsMatchHeader(file, "SEH", "SME");

        List<String> header = cells(file, "SMH").get(0);
        List<String> row = cells(file, "SML").get(0);
        assertEquals("null", row.get(header.indexOf("abundance_study_variable[2]")));
        assertNoErrors(file);
    }

    @Test
    void listsLongerThanTheHeaderAreRejectedInsteadOfDropped() throws IOException {
        MzTab mzTab = parse(RESOURCE);
        SmallMoleculeSummary sml = mzTab.getSmallMoleculeSummary().get(0);
        List<Double> tooMany = new ArrayList<>(sml.getAbundanceStudyVariable());
        tooMany.add(42.0);
        sml.setAbundanceStudyVariable(tooMany);
        IOException ex = assertThrows(IOException.class, () -> write(mzTab));
        assertTrue(String.valueOf(ex.getMessage()).contains("abundance_study_variable"),
            ex::getMessage);
    }

    private MzTab parse(String resource) throws IOException {
        Path original = tempDir.resolve("original.mztab");
        try (InputStream is = getClass().getResourceAsStream(resource)) {
            assertNotNull(is, resource);
            Files.copy(is, original);
        }
        MzTabFileParser parser = new MzTabFileParser(original.toFile());
        MZTabErrorList errors = parser.parse(new ByteArrayOutputStream(),
            MZTabErrorType.Level.Error, 100);
        assertFalse(errors.hasErrors(), errors::toString);
        return parser.getMZTabFile();
    }

    private static String write(MzTab mzTab) throws IOException {
        StringWriter writer = new StringWriter();
        new MzTabNonValidatingWriter().writeMzTab(mzTab, writer);
        return writer.toString();
    }

    private Path writeFile(MzTab mzTab) throws IOException {
        Path file = tempDir.resolve("written.mztab");
        Files.deleteIfExists(file);
        new MzTabNonValidatingWriter().write(file, mzTab);
        return file;
    }

    private static List<List<String>> cells(Path file, String prefix) throws IOException {
        return Files.readAllLines(file).stream().
            filter(line -> line.startsWith(prefix + "\t")).
            map(line -> Arrays.asList(line.split("\t", -1))).
            collect(Collectors.toList());
    }

    private static void assertRowsMatchHeader(Path file, String headerPrefix,
        String rowPrefix) throws IOException {
        List<String> header = cells(file, headerPrefix).get(0);
        for (List<String> row : cells(file, rowPrefix)) {
            assertEquals(header.size(), row.size(),
                () -> rowPrefix + " row " + row.get(1) + " has " + row.size()
                + " cells, header has " + header.size() + ": " + row);
            assertFalse(row.contains(""),
                () -> rowPrefix + " row " + row.get(1) + " has an empty cell: " + row);
        }
    }

    private static void assertNoErrors(Path file) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        MZTabErrorList errors = parser.parse(new ByteArrayOutputStream(),
            MZTabErrorType.Level.Error, 100);
        assertFalse(errors.hasErrors(), errors::toString);
    }
}
