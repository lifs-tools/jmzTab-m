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
package org.lifstools.mztab2.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * JSON form of the mzTab-M 2.1 extended parameters, the parameters of assays
 * and MS runs, the MS run references of study variables and parameter-valued
 * study variable names (#301).
 */
class ExtendedParameterJsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private static final Parameter Q_EXACTIVE = new Parameter().cvLabel("MS").
        cvAccession("MS:1001911").name("Q Exactive").value(null);

    private static ExtendedParameter instrumentModel() {
        return new ExtendedParameter().cvLabel("MS").cvAccession("MS:1000031").
            name("instrument model").valueParameter(Q_EXACTIVE);
    }

    @Test
    void anExtendedParameterIsAParameter() {
        Parameter p = instrumentModel();
        assertEquals("instrument model", p.getName());
        assertNull(p.getValue());
    }

    @Test
    void settingOneKindOfValueClearsTheOther() {
        ExtendedParameter p = instrumentModel();
        p.setValue("5 uL");
        assertNull(p.getValueParameter());
        p.setValueParameter(Q_EXACTIVE);
        assertNull(p.getValue());
        assertEquals(Q_EXACTIVE, p.getValueParameter());
    }

    @Test
    void equalityIncludesTheNestedParameter() {
        assertEquals(instrumentModel(), instrumentModel());
        assertEquals(instrumentModel().hashCode(), instrumentModel().hashCode());
        assertNotEquals(instrumentModel(), instrumentModel().valueParameter(
            new Parameter().cvLabel("MS").cvAccession("MS:1000449").name("LTQ Orbitrap")));
        Parameter plain = new Parameter().cvLabel("MS").cvAccession("MS:1000031").
            name("instrument model").value(null);
        assertNotEquals(plain, instrumentModel());
        assertNotEquals(instrumentModel(), plain);
    }

    @Test
    void aStringValueIsWrittenAsString() throws Exception {
        ExtendedParameter p = new ExtendedParameter().name("injection volume").value("5 uL");
        JsonNode node = mapper.valueToTree(p);
        assertTrue(node.get("value").isTextual(), node.toString());
        assertEquals("5 uL", node.get("value").asText());
        assertEquals(p, mapper.treeToValue(node, ExtendedParameter.class));
    }

    @Test
    void aNestedParameterValueIsWrittenAsObject() throws Exception {
        ExtendedParameter p = instrumentModel();
        JsonNode node = mapper.valueToTree(p);
        assertEquals("instrument model", node.get("name").asText());
        JsonNode value = node.get("value");
        assertTrue(value.isObject(), node.toString());
        assertEquals("MS:1001911", value.get("cv_accession").asText());
        assertEquals("Q Exactive", value.get("name").asText());
        ExtendedParameter read = mapper.treeToValue(node, ExtendedParameter.class);
        assertEquals(p, read);
        assertNull(read.getValue());
    }

    @Test
    void aNullValueIsRead() throws Exception {
        ExtendedParameter read = mapper.readValue(
            "{\"cv_label\":\"MS\",\"cv_accession\":\"MS:1000031\",\"name\":\"instrument model\",\"value\":null}",
            ExtendedParameter.class);
        assertNull(read.getValue());
        assertNull(read.getValueParameter());
    }

    /**
     * The value of an extended parameter is optional (#385): it is written as
     * null and read back.
     */
    @Test
    void aMissingValueIsWrittenAsNull() throws Exception {
        ExtendedParameter p = new ExtendedParameter().cvLabel("MS").
            cvAccession("MS:1000031").name("instrument model").value(null);
        JsonNode node = mapper.valueToTree(p);
        assertTrue(node.has("value"), node.toString());
        assertTrue(node.get("value").isNull(), node.toString());
        ExtendedParameter read = mapper.treeToValue(node, ExtendedParameter.class);
        assertEquals(p, read);
        assertNull(read.getValue());
        assertNull(read.getValueParameter());
        // a JSON object without a value is read, too
        ExtendedParameter withoutValue = mapper.readValue(
            "{\"cv_label\":\"MS\",\"cv_accession\":\"MS:1000031\",\"name\":\"instrument model\"}",
            ExtendedParameter.class);
        assertEquals("instrument model", withoutValue.getName());
        assertNull(withoutValue.getValueParameter());
    }

    @Test
    void assayAndMsRunParametersRoundTrip() throws Exception {
        MsRun msRun = new MsRun().id(1).addParametersItem(instrumentModel());
        Assay assay = new Assay().id(1).name("assay 1").addMsRunRefItem(msRun).
            addParametersItem(new ExtendedParameter().name("injection volume").value("5 uL"));
        Metadata metadata = new Metadata().addMsRunItem(msRun).addAssayItem(assay);
        JsonNode node = mapper.valueToTree(metadata);
        assertTrue(node.get("ms_run").get(0).get("parameters").get(0).get("value").isObject(), node.toString());
        assertEquals("5 uL", node.get("assay").get(0).get("parameters").get(0).get("value").asText());
        Metadata read = mapper.treeToValue(node, Metadata.class);
        assertEquals(msRun.getParameters(), read.getMsRun().get(0).getParameters());
        assertEquals(assay.getParameters(), read.getAssay().get(0).getParameters());
    }

    @Test
    void msRunRefsOfAStudyVariableAreWrittenAsIds() throws Exception {
        MsRun run1 = new MsRun().id(1);
        MsRun run2 = new MsRun().id(2);
        Assay assay = new Assay().id(1).name("assay 1").addMsRunRefItem(run1);
        StudyVariable sv = new StudyVariable().id(1).name("day 0").addAssayRefsItem(assay).
            addMsRunRefsItem(run1).addMsRunRefsItem(run2);
        Metadata metadata = new Metadata().addMsRunItem(run1).addMsRunItem(run2).
            addAssayItem(assay).addStudyVariableItem(sv);
        JsonNode node = mapper.valueToTree(metadata);
        JsonNode refs = node.get("study_variable").get(0).get("ms_run_refs");
        assertEquals(2, refs.size(), node.toString());
        assertTrue(refs.get(0).isInt(), node.toString());
        assertEquals(1, refs.get(0).asInt());
        assertEquals(2, refs.get(1).asInt());
        Metadata read = mapper.treeToValue(node, Metadata.class);
        StudyVariable readSv = read.getStudyVariable().get(0);
        assertSame(read.getMsRun().get(0), readSv.getMsRunRefs().get(0));
        assertSame(read.getMsRun().get(1), readSv.getMsRunRefs().get(1));
    }

    @Test
    void aStringStudyVariableNameIsWrittenAsString() throws Exception {
        StudyVariable sv = new StudyVariable().id(1).name("control");
        JsonNode node = mapper.valueToTree(sv);
        assertTrue(node.get("name").isTextual(), node.toString());
        StudyVariable read = mapper.treeToValue(node, StudyVariable.class);
        assertEquals("control", read.getName());
        assertNull(read.getNameParameter());
    }

    @Test
    void aParameterStudyVariableNameIsWrittenAsObject() throws Exception {
        Parameter male = new Parameter().cvLabel("NO").cvAccession("NO:12345").name("Male").value(null);
        StudyVariable sv = new StudyVariable().id(1).nameParameter(male);
        // the String form is the parameter as written in mzTab
        assertEquals("[NO, NO:12345, Male, ]", sv.getName());
        JsonNode node = mapper.valueToTree(sv);
        assertTrue(node.get("name").isObject(), node.toString());
        assertEquals("Male", node.get("name").get("name").asText());
        StudyVariable read = mapper.treeToValue(node, StudyVariable.class);
        assertEquals(male, read.getNameParameter());
        assertEquals("[NO, NO:12345, Male, ]", read.getName());
        assertEquals(sv, read);
    }

    @Test
    void settingAStringNameClearsTheParameterName() {
        StudyVariable sv = new StudyVariable().id(1).nameParameter(new Parameter().name("Male").value(null));
        assertEquals("[, , Male, ]", sv.getName());
        sv.setName("female");
        assertNull(sv.getNameParameter());
        assertEquals("female", sv.getName());
    }
}
