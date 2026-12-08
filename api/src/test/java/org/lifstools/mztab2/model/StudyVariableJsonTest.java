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
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

/**
 * JSON form of study variables and study variable groups, as in the
 * HUPO-PSI mzTab-M 2.1 JSON Schema: the study variables are written in full
 * under {@code metadata.study_variable}, and a group refers to them by id
 * (#298).
 */
public class StudyVariableJsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private static MzTab mzTabWithStudyVariableGroup() {
        MzTab mzTab = MzTabTest.createTestMzTab();
        Metadata mtd = mzTab.getMetadata();
        mtd.addStudyVariableGroupItem(new StudyVariableGroup().id(1).
            parameter(new Parameter().name("treatment")).
            description("Treatment").
            addStudyVariableRefsItem(mtd.getStudyVariable().get(0)).
            addStudyVariableRefsItem(mtd.getStudyVariable().get(1)));
        return mzTab;
    }

    @Test
    void studyVariablesAreWrittenInFullUnderMetadata() throws Exception {
        JsonNode metadata = mapper.valueToTree(mzTabWithStudyVariableGroup()).
            get("metadata");
        JsonNode studyVariables = metadata.get("study_variable");
        assertEquals(2, studyVariables.size());
        for (JsonNode sv : studyVariables) {
            assertTrue(sv.isObject(), "expected a StudyVariable object, got " + sv);
        }
        assertEquals("Group A name", studyVariables.get(0).get("name").asText());
    }

    @Test
    void groupRefersToStudyVariablesById() throws Exception {
        JsonNode refs = mapper.valueToTree(mzTabWithStudyVariableGroup()).
            get("metadata").get("study_variable_group").get(0).
            get("study_variable_refs");
        assertEquals(2, refs.size());
        assertTrue(refs.get(0).isInt(), "expected an id, got " + refs.get(0));
        assertEquals(1, refs.get(0).asInt());
        assertEquals(2, refs.get(1).asInt());
    }

    @Test
    void jsonRoundTripKeepsGroupReferences() throws Exception {
        MzTab mzTab = mzTabWithStudyVariableGroup();
        MzTab read = mapper.readValue(mapper.writeValueAsString(mzTab),
            MzTab.class);
        assertEquals(mzTab, read);
        Metadata mtd = read.getMetadata();
        assertSame(mtd.getStudyVariable().get(0),
            mtd.getStudyVariableGroup().get(0).getStudyVariableRefs().get(0));
    }

    /**
     * Earlier versions wrote the study variables in full inside the group
     * and only their ids under {@code metadata.study_variable}.
     */
    @Test
    void jsonInTheEarlierOrderStillReads() throws Exception {
        MzTab mzTab = mzTabWithStudyVariableGroup();
        ObjectNode root = mapper.valueToTree(mzTab);
        ObjectNode metadata = (ObjectNode) root.get("metadata");
        ArrayNode fullStudyVariables = (ArrayNode) metadata.get("study_variable");
        ArrayNode ids = mapper.createArrayNode();
        fullStudyVariables.forEach(sv -> ids.add(sv.get("id").asInt()));
        ObjectNode group = (ObjectNode) metadata.get("study_variable_group").get(0);
        // earlier order: the group (with the full objects) before study_variable
        metadata.remove("study_variable");
        group.set("study_variable_refs", fullStudyVariables);
        metadata.set("study_variable", ids);

        MzTab read = mapper.treeToValue(root, MzTab.class);
        assertEquals(mzTab, read);
        Metadata mtd = read.getMetadata();
        assertSame(mtd.getStudyVariable().get(1),
            mtd.getStudyVariableGroup().get(0).getStudyVariableRefs().get(1));
    }
}
