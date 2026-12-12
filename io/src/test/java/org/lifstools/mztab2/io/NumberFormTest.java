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
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.lifstools.mztab2.io.FixtureEdits.*;
import org.lifstools.mztab2.io.json.MzTabJsonWriter;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.SmallMoleculeFeature;
import uk.ac.ebi.pride.jmztab2.model.MZTabUtils;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * mzTab-M numbers follow xs:decimal, "NaN" is allowed, and "Scientific
 * notation and infinity is explicitly not supported" (mzTab-M 2.1 l.315-317,
 * 2.0 l.276-278). Forms that only Java reads are an error; "INF", "-INF" and
 * scientific notation, whose handling is open upstream (HUPO-PSI/mzTab-M#203,
 * #178), are read with Warn-1056 and Warn-1057; writers never write an
 * exponent or infinity (#384).
 */
class NumberFormTest {

    private static final String BASE = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    @ParameterizedTest
    @ValueSource(strings = {"285.484d", "285.484f", "0x1p3", "Infinity", "-Infinity", "inf", "+INF",
        "nan", "285,484", "2.85484E", "1_000", "٣"})
    void javaOnlyFormsAreNotDecimals(String value) throws IOException {
        MzTabFileParser parser = parse(setCell(base(), "SMF\t1\t", "exp_mass_to_charge", value));
        MZTabError e = single(parser, FormatErrorType.Double);
        assertEquals(MZTabErrorType.Level.Error, e.getType().getLevel());
        assertTrue(e.getMessage().contains("\"" + value + "\""), e.getMessage());
        assertTrue(errorsOf(parser, FormatErrorType.InfinityValue).isEmpty(), parser.getErrorList().toString());
        assertTrue(errorsOf(parser, FormatErrorType.ScientificNotation).isEmpty(), parser.getErrorList().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.0", "1e0", "INF", "NaN", "0x1", "٣", "1d"})
    void integersAreXsInteger(String value) throws IOException {
        MzTabFileParser parser = parse(setCell(base(), "SMF\t1\t", "charge", value));
        single(parser, FormatErrorType.Integer);
    }

    @ParameterizedTest
    @ValueSource(strings = {"+285.484", "285.", ".5", "-0.5", "285", "NaN"})
    void xsDecimalAndNaNAreRead(String value) throws IOException {
        MzTabFileParser plain = parse(base());
        MzTabFileParser parser = parse(setCell(base(), "SMF\t1\t", "exp_mass_to_charge", value));
        assertEquals(plain.getErrorList().size(), parser.getErrorList().size(), parser.getErrorList().toString());
        assertEquals(MZTabUtils.parseDouble(value), feature(parser, 0).getExpMassToCharge());
    }

    @Test
    void infinityIsReadWithOneWarningPerTable() throws IOException {
        MzTabFileParser plain = parse(base());
        String file = setCell(base(), "SMF\t1\t", "abundance_assay[1]", "INF");
        file = setCell(file, "SMF\t2\t", "abundance_assay[2]", "-INF");
        MzTabFileParser parser = parse(file);
        MZTabError e = single(parser, FormatErrorType.InfinityValue);
        assertEquals(MZTabErrorType.Level.Warn, e.getType().getLevel());
        assertEquals(1056, e.getType().getCode());
        assertEquals(lineOf(file, "SMF\t1\t"), e.getLineNumber());
        assertTrue(e.getMessage().contains("\"abundance_assay[1]\""), e.getMessage());
        assertTrue(e.getMessage().contains("\"INF\""), e.getMessage());
        assertEquals(plain.getErrorList().size() + 1, parser.getErrorList().size(), parser.getErrorList().toString());
        assertEquals(Double.POSITIVE_INFINITY, feature(parser, 0).getAbundanceAssay().get(0));
        assertEquals(Double.NEGATIVE_INFINITY, feature(parser, 1).getAbundanceAssay().get(1));
    }

    @Test
    void scientificNotationIsReadWithOneWarningPerTable() throws IOException {
        MzTabFileParser plain = parse(base());
        String file = setCell(base(), "SMF\t1\t", "exp_mass_to_charge", "2.85484E2");
        file = setCell(file, "SMF\t2\t", "abundance_assay[1]", "5.899e2");
        file = setCell(file, "SML\t1\t", "abundance_assay[1]", "8.0516E+2");
        MzTabFileParser parser = parse(file);
        List<MZTabError> found = errorsOf(parser, FormatErrorType.ScientificNotation);
        assertEquals(2, found.size(), "one per table: " + parser.getErrorList());
        int smfLine = lineOf(file, "SMF\t1\t");
        MZTabError smf = found.stream().filter(e -> e.getLineNumber() == smfLine)
            .findFirst().orElseThrow();
        assertEquals(MZTabErrorType.Level.Warn, smf.getType().getLevel());
        assertEquals(1057, smf.getType().getCode());
        assertTrue(smf.getMessage().contains("\"exp_mass_to_charge\""), smf.getMessage());
        assertTrue(smf.getMessage().contains("\"2.85484E2\""), smf.getMessage());
        assertTrue(smf.getMessage().contains("285.484"), smf.getMessage());
        assertEquals(plain.getErrorList().size() + 2, parser.getErrorList().size(), parser.getErrorList().toString());
        assertEquals(285.484, feature(parser, 0).getExpMassToCharge());
        assertEquals(589.9, feature(parser, 1).getAbundanceAssay().get(0));
    }

    @Test
    void scientificNotationInAListIsReadWithAWarning() throws IOException {
        MzTabFileParser parser = parse(setCell(base(), "SML\t1\t", "theoretical_neutral_mass", "284.478|2.84478E2"));
        MZTabError e = single(parser, FormatErrorType.ScientificNotation);
        assertTrue(e.getMessage().contains("\"2.84478E2\""), e.getMessage());
        assertTrue(errorsOf(parser, FormatErrorType.DoubleList).isEmpty(), parser.getErrorList().toString());
    }

    @Test
    void javaOnlyFormInAListIsAnError() throws IOException {
        MzTabFileParser parser = parse(setCell(base(), "SML\t1\t", "theoretical_neutral_mass", "284.478|284.478d"));
        single(parser, FormatErrorType.DoubleList);
    }

    @Test
    void writerWritesPlainDecimalsAndNoInfinity() throws IOException {
        MzTabFileParser parser = parse(base());
        SmallMoleculeFeature f = feature(parser, 0);
        f.setExpMassToCharge(1.3346352E-5);
        f.setRetentionTimeInSeconds(756.0);
        f.setRetentionTimeInSecondsStart(1.0E10);
        f.setAbundanceAssay(Arrays.asList(Double.POSITIVE_INFINITY, Double.NaN));
        parser.getMZTabFile().getSmallMoleculeSummary().get(0)
            .setTheoreticalNeutralMass(Arrays.asList(2.5E-7));
        String written = write(parser.getMZTabFile());
        String smf = written.lines().filter(l -> l.startsWith("SMF\t1\t")).findFirst().orElseThrow();
        String sml = written.lines().filter(l -> l.startsWith("SML\t1\t")).findFirst().orElseThrow();
        assertTrue(smf.contains("\t0.000013346352\t"), smf);
        assertTrue(smf.contains("\t756.0\t"), smf);
        assertTrue(smf.contains("\t10000000000\t"), smf);
        assertTrue(smf.contains("\tNaN\tNaN\t"), smf);
        assertTrue(sml.contains("\t0.00000025\t"), sml);
        assertFalse(written.contains("INF") || written.contains("Infinity"), written);
        written.lines().filter(l -> l.startsWith("SML\t") || l.startsWith("SMF\t"))
            .flatMap(l -> Arrays.stream(l.split("[\t|]")))
            .forEach(cell -> assertFalse(MZTabUtils.SCIENTIFIC_NOTATION.matcher(cell).matches(), cell));
        // and is read back without messages about number forms
        MzTabFileParser reread = parse(written);
        assertTrue(errorsOf(reread, FormatErrorType.ScientificNotation).isEmpty(), reread.getErrorList().toString());
        assertTrue(errorsOf(reread, FormatErrorType.Double).isEmpty(), reread.getErrorList().toString());
        assertEquals(1.3346352E-5, feature(reread, 0).getExpMassToCharge());
        assertEquals(1.0E10, feature(reread, 0).getRetentionTimeInSecondsStart());
    }

    @Test
    void readInfinityAndScientificNotationAreWrittenAsNaNAndPlainDecimals() throws IOException {
        String file = setCell(base(), "SMF\t1\t", "abundance_assay[1]", "INF");
        file = setCell(file, "SMF\t1\t", "exp_mass_to_charge", "2.85484E2");
        String written = write(parse(file).getMZTabFile());
        String smf = written.lines().filter(l -> l.startsWith("SMF\t1\t")).findFirst().orElseThrow();
        assertTrue(smf.contains("\t285.484\t"), smf);
        assertTrue(smf.contains("\tNaN\t"), smf);
        assertFalse(smf.contains("INF"), smf);
    }

    @Test
    void jsonWriterWritesPlainDecimalsAndNoInfinity() throws IOException {
        MzTabFileParser parser = parse(base());
        SmallMoleculeFeature f = feature(parser, 0);
        f.setExpMassToCharge(1.3346352E-5);
        f.setAbundanceAssay(Arrays.asList(Double.POSITIVE_INFINITY, Double.NaN, 1.0E10));
        String json = MzTabJsonWriter.createMapper().writeValueAsString(parser.getMZTabFile());
        assertTrue(json.contains("0.000013346352"), json);
        assertTrue(json.contains("10000000000"), json);
        assertFalse(json.contains("Infinity") || json.contains("INF"), json);
        assertFalse(json.contains("E-5") || json.contains("E10"), json);
        MzTab read = MzTabJsonWriter.createMapper().readValue(json, MzTab.class);
        SmallMoleculeFeature back = read.getSmallMoleculeFeature().get(0);
        assertEquals(1.3346352E-5, back.getExpMassToCharge());
        assertTrue(back.getAbundanceAssay().get(0).isNaN());
        assertEquals(1.0E10, back.getAbundanceAssay().get(2));
    }

    @Test
    void utilsReadAndWriteTheNumberForms() {
        assertEquals("0.000013346352", MZTabUtils.printDouble(1.3346352E-5));
        assertEquals("756.0", MZTabUtils.printDouble(756.0));
        assertEquals("NaN", MZTabUtils.printDouble(Double.POSITIVE_INFINITY));
        assertEquals("NaN", MZTabUtils.printDouble(Double.NEGATIVE_INFINITY));
        assertEquals("null", MZTabUtils.printDouble(null));
        assertEquals("0.1", MZTabUtils.printNumber(0.1f));
        assertEquals(Double.POSITIVE_INFINITY, MZTabUtils.parseDouble("INF"));
        assertEquals(Double.NEGATIVE_INFINITY, MZTabUtils.parseDouble("-INF"));
        assertEquals(650.6432, MZTabUtils.parseDouble("6.506432E2"));
        assertNull(MZTabUtils.parseDouble(" 1.5"));
        assertNull(MZTabUtils.parseDouble("1.5d"));
        assertNull(MZTabUtils.parseDouble("Infinity"));
        assertNull(MZTabUtils.parseDouble("null"));
        assertEquals(5, MZTabUtils.parseInteger("+5"));
        assertNull(MZTabUtils.parseInteger("٥"));
    }

    private static SmallMoleculeFeature feature(MzTabFileParser parser, int index) {
        assertNotNull(parser.getMZTabFile(), parser.getErrorList().toString());
        return parser.getMZTabFile().getSmallMoleculeFeature().get(index);
    }

    private static String write(MzTab mzTab) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8)) {
            new MzTabNonValidatingWriter().write(writer, mzTab);
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private static String base() throws IOException {
        return resource(BASE);
    }

    private MzTabFileParser parse(String content) throws IOException {
        return FixtureEdits.parse(tempDir, content);
    }
}
