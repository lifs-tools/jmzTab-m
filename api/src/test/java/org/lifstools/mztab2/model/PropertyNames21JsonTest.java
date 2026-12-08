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

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

/**
 * The JSON property names that the HUPO-PSI mzTab-M 2.1 JSON Schema uses for
 * publication items, sample processing steps and the name of a study variable
 * group (#299). The names that earlier versions wrote are still read.
 */
public class PropertyNames21JsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private static Publication publication() {
        return new Publication().id(1).addPublicationItemsItem(
            new PublicationItem().type(PublicationItem.TypeEnum.PUBMED).
                accession("21063943"));
    }

    private static SampleProcessing sampleProcessing() {
        return new SampleProcessing().id(1).addSampleProcessingItem(
            new Parameter().cvLabel("MSIO").cvAccession("MSIO:0000148").
                name("high performance liquid chromatography"));
    }

    private static StudyVariableGroup studyVariableGroup() {
        return new StudyVariableGroup().id(1).
            parameter(new Parameter().name("treatment")).
            description("Treatment");
    }

    @Test
    void publicationItemsAreWrittenAsPublicationItems() {
        JsonNode json = mapper.valueToTree(publication());
        assertTrue(json.has("publication_items"), json::toString);
        assertFalse(json.has("publicationItems"), json::toString);
    }

    @Test
    void sampleProcessingIsWrittenAsSampleProcessing() {
        JsonNode json = mapper.valueToTree(sampleProcessing());
        assertTrue(json.has("sample_processing"), json::toString);
        assertFalse(json.has("sampleProcessing"), json::toString);
    }

    @Test
    void studyVariableGroupParameterIsWrittenAsName() {
        JsonNode json = mapper.valueToTree(studyVariableGroup());
        assertEquals("treatment", json.path("name").path("name").asText(), json::toString);
        assertFalse(json.has("parameter"), json::toString);
    }

    @Test
    void theNewNamesAreRead() throws Exception {
        assertEquals(publication(), mapper.readValue(
            mapper.writeValueAsString(publication()), Publication.class));
        assertEquals(sampleProcessing(), mapper.readValue(
            mapper.writeValueAsString(sampleProcessing()), SampleProcessing.class));
        assertEquals(studyVariableGroup(), mapper.readValue(
            mapper.writeValueAsString(studyVariableGroup()), StudyVariableGroup.class));
    }

    @Test
    void theEarlierNamesAreStillRead() throws Exception {
        assertEquals(publication(), mapper.readValue(
            "{\"id\":1,\"publicationItems\":[{\"type\":\"pubmed\",\"accession\":\"21063943\"}]}",
            Publication.class));
        assertEquals(sampleProcessing(), mapper.readValue(
            "{\"id\":1,\"sampleProcessing\":[{\"cv_label\":\"MSIO\",\"cv_accession\":\"MSIO:0000148\","
            + "\"name\":\"high performance liquid chromatography\"}]}",
            SampleProcessing.class));
        assertEquals(studyVariableGroup(), mapper.readValue(
            "{\"id\":1,\"parameter\":{\"name\":\"treatment\"},\"description\":\"Treatment\"}",
            StudyVariableGroup.class));
    }

    @Test
    void studyVariableGroupHasNameAccessors() {
        Parameter treatment = new Parameter().name("treatment");
        StudyVariableGroup group = new StudyVariableGroup().name(treatment);
        assertSame(treatment, group.getName());
        assertSame(treatment, group.getParameter());
    }
}
