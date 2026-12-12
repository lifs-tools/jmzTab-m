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

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.lineOf;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import org.lifstools.mztab2.model.OptColumnMapping;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The value of the SME optional column named after "related spectrum USI"
 * (MS:1003260) MUST be a valid USI, or "null" for rows without a library
 * match (mzTab-M 2.1, mzTab_format_specification_2_1-M.adoc l.361). Other
 * values are Error-2102, once per column (#389).
 */
public class RelatedSpectrumUsiTest {

    private static final String FIXTURE = "/metabolomics/gcxgc-ms-example.mztab";
    private static final String COLUMN = "opt_global_cv_MS:1003260_related_spectrum_USI";

    @TempDir
    Path tempDir;

    /**
     * Appends an optional column to the table of the header prefix, e.g.
     * "SEH", with the values of its rows in order.
     */
    private static String addColumn(String file, String headerPrefix, String header,
        String... values) {
        String rowPrefix = switch (headerPrefix) {
            case "SFH" -> "SMF\t";
            case "SMH" -> "SML\t";
            default -> "SME\t";
        };
        List<String> lines = new ArrayList<>();
        int row = 0;
        for (String line : file.lines().toList()) {
            if (line.startsWith(headerPrefix + "\t")) {
                line = line + "\t" + header;
            } else if (line.startsWith(rowPrefix)) {
                line = line + "\t" + values[row++];
            }
            lines.add(line);
        }
        assertEquals(values.length, row, "values for every row");
        return String.join("\n", lines) + "\n";
    }

    private static String withUsis(String header, String first, String second)
        throws IOException {
        return addColumn(resource(FIXTURE), "SEH", header, first, second);
    }

    private static List<MZTabError> usiErrors(MzTabFileParser parser) {
        return errorsOf(parser, LogicalErrorType.RelatedSpectrumUsiInvalid);
    }

    @Test
    void theFixtureHasNoRelatedSpectrumUsiError() throws IOException {
        MzTabFileParser parser = parse(tempDir, resource(FIXTURE));
        assertTrue(usiErrors(parser).isEmpty(), parser.getErrorList().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        // the example of the specification (l.369), a GNPS library spectrum
        "mzspec:GNPS:GNPS-LIBRARY:accession:CCMSLIB00012558659",
        // examples of the USI specification 1.0.0
        "mzspec:PXD000561:Adult_Frontalcortex_bRP_Elite_85_f09:scan:17555",
        "mzspec:PXD000561:Adult_Frontalcortex_bRP_Elite_85_f09:scan:17555:VLHPLEGAVVIIFK/2",
        "mzspec:PXD000966:CPTAC_CompRef_00_iTRAQ_12_5Feb12_Cougar_11-10-11.mzML:scan:11850:[UNIMOD:214]YYWGGLYSWDMSK[UNIMOD:214]/3",
        "mzspec:PXD007592:good_responder_1_2.mgf:index:22627:TLM+15.994915TQIDGVNLAANSLVESGHPR/3",
        "mzspec:PXD001464:CL_1hRP_rep3:nativeId:1,1,2740,10",
        "mzspec:USI000000:fraction24:scan:24922",
        // a colon in the msRun name is not escaped
        "mzspec:MSV000000001:folder:run:scan:12",
        "mzspec:PXD000001:run:trace:7"
    })
    void aValidUsiIsAccepted(String usi) throws IOException {
        String file = withUsis(COLUMN, usi, "null");
        MzTabFileParser parser = parse(tempDir, file);
        assertTrue(usiErrors(parser).isEmpty(), parser.getErrorList().toString());

        assertNotNull(parser.getMZTabFile(), parser.getErrorList().toString());
        List<SmallMoleculeEvidence> sme = parser.getMZTabFile().getSmallMoleculeEvidence();
        assertEquals(usi, opt(sme.get(0)).getValue());
        assertNull(opt(sme.get(1)).getValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not-a-usi",
        // the accession alone, without the USI
        "CCMSLIB00012558659",
        // an MS run identifier, not a spectrum
        "mzspec:PXD000561:Adult_Frontalcortex_bRP_Elite_85_f09",
        // an index type that the USI specification does not define
        "mzspec:PXD000561:run:spectrum:17555",
        // no index number
        "mzspec:PXD000561:run:scan:",
        // the mzspec prefix MUST be lower case
        "MZSPEC:PXD000561:run:scan:17555",
        "https://massive.ucsd.edu/ProteoSAFe/usi.jsp?usi=mzspec:PXD000561:run:scan:17555"
    })
    void anInvalidValueIsAnErrorAtItsRowAndColumn(String value) throws IOException {
        String file = withUsis(COLUMN, "null", value);
        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.RelatedSpectrumUsiInvalid);
        assertEquals(2102, error.getType().getCode());
        assertEquals(MZTabErrorType.Level.Error, error.getType().getLevel());
        assertEquals(lineOf(file, "SME\t2\t"), error.getLineNumber());
        assertEquals(COLUMN, error.getLocation().getColumn());
        assertTrue(error.getMessage().contains(value), error.getMessage());
        assertTrue(error.getMessage().contains(COLUMN), error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        // the parameter name in other case
        "opt_global_cv_MS:1003260_related_spectrum_usi",
        "opt_global_cv_MS:1003260_Related_Spectrum_USI",
        // columns that refer to an ms_run, an assay or a study variable
        "opt_ms_run[1]_cv_MS:1003260_related_spectrum_USI",
        "opt_assay[1]_cv_MS:1003260_related_spectrum_USI",
        "opt_study_variable[1]_cv_MS:1003260_related_spectrum_USI"
    })
    void theColumnIsFoundByItsAccession(String header) throws IOException {
        String file = withUsis(header, "not-a-usi", "null");
        MzTabFileParser parser = parse(tempDir, file);

        MZTabError error = single(parser, LogicalErrorType.RelatedSpectrumUsiInvalid);
        assertEquals(lineOf(file, "SME\t1\t"), error.getLineNumber());
        assertEquals(header, error.getLocation().getColumn());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        // without the accession, the column has no defined meaning
        "opt_global_related_spectrum_USI",
        // another accession
        "opt_global_cv_MS:1003261_related_spectrum_USI"
    })
    void otherColumnsAreNotChecked(String header) throws IOException {
        MzTabFileParser parser = parse(tempDir, withUsis(header, "not-a-usi", "null"));
        assertTrue(usiErrors(parser).isEmpty(), parser.getErrorList().toString());
    }

    @Test
    void theColumnIsOnlyCheckedInTheSmeTable() throws IOException {
        // the specification defines the column for the SME table
        String file = addColumn(resource(FIXTURE), "SFH", COLUMN, "not-a-usi", "null");
        MzTabFileParser parser = parse(tempDir, file);
        assertTrue(usiErrors(parser).isEmpty(), parser.getErrorList().toString());
    }

    @Test
    void anInvalidValueIsReportedOncePerColumn() throws IOException {
        // an exporter that writes the column wrongly does so in every row
        String file = withUsis(COLUMN, "not-a-usi", "CCMSLIB00012558659");
        MzTabFileParser parser = parse(tempDir, file);
        MZTabError error = single(parser, LogicalErrorType.RelatedSpectrumUsiInvalid);
        assertEquals(lineOf(file, "SME\t1\t"), error.getLineNumber());

        String assayColumn = "opt_assay[1]_cv_MS:1003260_related_spectrum_USI";
        String twoColumns = addColumn(file, "SEH", assayColumn, "null", "not-a-usi");
        MzTabFileParser both = parse(tempDir, twoColumns);
        List<MZTabError> errors = usiErrors(both);
        assertEquals(2, errors.size(), both.getErrorList().toString());
        assertEquals(COLUMN, errors.get(0).getLocation().getColumn());
        assertEquals(lineOf(twoColumns, "SME\t1\t"), errors.get(0).getLineNumber());
        assertEquals(assayColumn, errors.get(1).getLocation().getColumn());
        assertEquals(lineOf(twoColumns, "SME\t2\t"), errors.get(1).getLineNumber());
    }

    private static OptColumnMapping opt(SmallMoleculeEvidence sme) {
        List<OptColumnMapping> opt = sme.getOpt();
        assertEquals(1, opt.size(), String.valueOf(opt));
        return opt.get(0);
    }
}
