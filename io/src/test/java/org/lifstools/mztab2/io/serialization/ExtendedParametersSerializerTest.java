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
package org.lifstools.mztab2.io.serialization;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.lifstools.mztab2.io.AbstractSerializerTest;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.ExtendedParameter;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.StudyVariable;
import uk.ac.ebi.pride.jmztab2.model.MZTabUtils;
import static org.junit.jupiter.api.Assertions.*;

/**
 * TSV form of assay[n]-parameters, ms_run[n]-parameters and
 * study_variable[n]-ms_run_refs (mzTab-M 2.1, #301).
 */
public class ExtendedParametersSerializerTest extends AbstractSerializerTest {

    private static final ExtendedParameter INSTRUMENT_MODEL = new ExtendedParameter().
        cvLabel("MS").cvAccession("MS:1000031").name("instrument model").
        valueParameter(new Parameter().cvLabel("MS").cvAccession("MS:1001911").
            name("Q Exactive").value(null));

    private static void assertHasLine(String text, String line) {
        assertTrue(text.lines().anyMatch(line::equals), "no line '" + line + "' in\n" + text);
    }

    @Test
    public void aNestedParameterIsWrittenInPlaceOfTheValue() {
        assertEquals("[MS, MS:1000031, instrument model, [MS, MS:1001911, Q Exactive, ]]",
            new ParameterConverter().convert(INSTRUMENT_MODEL));
        assertEquals("[, , injection volume, 5 uL]", new ParameterConverter().convert(
            new ExtendedParameter().name("injection volume").value("5 uL")));
    }

    @Test
    public void fieldsOfExtendedParametersWithCommasBracketsOrBarsAreQuoted() {
        ExtendedParameter p = new ExtendedParameter().name("solvent, cold").
            valueParameter(new Parameter().name("a [b] | c").value("1, 2"));
        String written = new ParameterConverter().convert(p);
        assertEquals("[, , \"solvent, cold\", [, , \"a [b] | c\", \"1, 2\"]]", written);
        assertEquals(p, MZTabUtils.parseExtendedParam(written));
        ExtendedParameter range = new ExtendedParameter().name("range").value("[1]");
        written = new ParameterConverter().convert(range);
        assertEquals("[, , range, \"[1]\"]", written);
        assertEquals(range, MZTabUtils.parseExtendedParam(written));
    }

    @Test
    public void plainParametersAreWrittenAsBefore() {
        // only commas are quoted in parameters that are not extended
        assertEquals("[, , a [b], c]", new ParameterConverter().convert(
            new Parameter().name("a [b]").value("c")));
    }

    @Test
    public void msRunAndAssayParametersAreWrittenOnOneLine() throws Exception {
        MsRun msRun = new MsRun().id(1).location(java.net.URI.create("file:///data/run1.mzML")).
            addParametersItem(INSTRUMENT_MODEL).
            addParametersItem(new ExtendedParameter().name("column").value("C18"));
        Assay assay = new Assay().id(1).name("assay 1").addMsRunRefItem(msRun).
            addParametersItem(new ExtendedParameter().name("injection volume").value("5 uL"));
        Metadata metadata = new Metadata().addMsRunItem(msRun).addAssayItem(assay);
        String text = serializeSingle(metaDataWriter(), metadata);
        assertHasLine(text, "MTD\tms_run[1]-parameters\t"
            + "[MS, MS:1000031, instrument model, [MS, MS:1001911, Q Exactive, ]]|[, , column, C18]");
        assertHasLine(text, "MTD\tassay[1]-parameters\t[, , injection volume, 5 uL]");
    }

    @Test
    public void noParametersLineIsWrittenWithoutParameters() throws Exception {
        MsRun msRun = new MsRun().id(1).location(java.net.URI.create("file:///data/run1.mzML"));
        Assay assay = new Assay().id(1).name("assay 1").addMsRunRefItem(msRun).parameters(null);
        String text = serializeSingle(metaDataWriter(), new Metadata().addMsRunItem(msRun).addAssayItem(assay));
        assertFalse(text.contains("parameters"), text);
    }

    @Test
    public void msRunRefsAreWrittenSortedOnOneLine() throws Exception {
        MsRun run1 = new MsRun().id(1);
        MsRun run2 = new MsRun().id(2);
        StudyVariable sv = new StudyVariable().id(1).name("day 0").
            msRunRefs(List.of(run2, run1));
        String text = serializeSingle(metaDataWriter(), new Metadata().addStudyVariableItem(sv));
        assertHasLine(text, "MTD\tstudy_variable[1]-ms_run_refs\tms_run[1]|ms_run[2]");
        StudyVariable noRefs = new StudyVariable().id(2).name("day 1");
        text = serializeSingle(metaDataWriter(), new Metadata().addStudyVariableItem(noRefs));
        assertFalse(text.contains("ms_run_refs"), text);
    }

    @Test
    public void aParameterStudyVariableNameIsWrittenAsParameter() throws Exception {
        StudyVariable sv = new StudyVariable().id(1).
            nameParameter(new Parameter().cvLabel("NCIT").cvAccession("NCIT:C20197").name("Male").value(null));
        String text = serializeSingle(metaDataWriter(), new Metadata().addStudyVariableItem(sv));
        assertHasLine(text, "MTD\tstudy_variable[1]\t[NCIT, NCIT:C20197, Male, ]");
    }
}
