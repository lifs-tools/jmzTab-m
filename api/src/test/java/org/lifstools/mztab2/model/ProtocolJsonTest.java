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
import java.net.URI;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * JSON form of the mzTab-M 2.1 protocols and the protocol references of
 * assays (#253).
 */
class ProtocolJsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private static Protocol extraction() {
        return new Protocol().id(1).name("extraction").
            type(new Parameter().cvLabel("MSIO").cvAccession("MSIO:0000141").
                name("metabolite extraction").value(null)).
            description("Cells were extracted with cold methanol.").
            addParametersItem(new ExtendedParameter().name("extraction solvent").
                valueParameter(new Parameter().cvLabel("CHEBI").
                    cvAccession("CHEBI:17790").name("methanol").value(null))).
            addParametersItem(new ExtendedParameter().name("extraction temperature").
                value("-20 C"));
    }

    @Test
    void aProtocolRoundTrips() throws Exception {
        Protocol protocol = extraction();
        JsonNode node = mapper.valueToTree(protocol);
        assertEquals("extraction", node.get("name").asText());
        assertEquals("MSIO:0000141", node.get("type").get("cv_accession").asText());
        assertTrue(node.get("parameters").get(0).get("value").isObject(), node.toString());
        assertTrue(node.get("parameters").get(1).get("value").isTextual(), node.toString());
        assertEquals(protocol, mapper.treeToValue(node, Protocol.class));
    }

    @Test
    void protocolsAreWrittenBeforeAssaysAndReferencedByTheirIds() throws Exception {
        Protocol extraction = extraction();
        Protocol measurement = new Protocol().id(2).name("measurement").
            type(new Parameter().cvLabel("CHMO").cvAccession("CHMO:0000470").
                name("mass spectrometry").value(null));
        MsRun run = new MsRun().id(1).location(URI.create("file:///data/run1.mzML"));
        Assay assay1 = new Assay().id(1).name("assay 1").addMsRunRefItem(run).
            addProtocolRefsItem(extraction).addProtocolRefsItem(measurement);
        Assay assay2 = new Assay().id(2).name("assay 2").addMsRunRefItem(run).
            addProtocolRefsItem(extraction);
        Metadata metadata = new Metadata().addMsRunItem(run).
            addAssayItem(assay1).addAssayItem(assay2).
            addProtocolItem(extraction).addProtocolItem(measurement);
        JsonNode node = mapper.valueToTree(metadata);
        assertTrue(node.get("protocol").get(0).isObject(), node.toString());
        JsonNode refs = node.get("assay").get(0).get("protocol_refs");
        assertEquals(2, refs.size(), node.toString());
        assertTrue(refs.get(0).isInt(), node.toString());
        assertEquals(1, refs.get(0).asInt());
        assertEquals(2, refs.get(1).asInt());
        Metadata read = mapper.treeToValue(node, Metadata.class);
        assertEquals(metadata.getProtocol(), read.getProtocol());
        assertEquals(metadata.getAssay(), read.getAssay());
        assertSame(read.getProtocol().get(0), read.getAssay().get(0).getProtocolRefs().get(0));
        assertSame(read.getProtocol().get(1), read.getAssay().get(0).getProtocolRefs().get(1));
        assertSame(read.getProtocol().get(0), read.getAssay().get(1).getProtocolRefs().get(0));
    }
}
