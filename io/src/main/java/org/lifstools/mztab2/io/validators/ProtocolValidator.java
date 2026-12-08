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
package org.lifstools.mztab2.io.validators;

import java.util.LinkedList;
import java.util.List;
import java.util.SortedMap;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.Protocol;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 * Validates the protocols of mzTab-M 2.1: every protocol[n] has a name and a
 * type, and every assay[n]-protocol_refs entry refers to a defined protocol.
 * Protocols are usually defined after the assays that refer to them, so the
 * references are resolved here, once the metadata section is complete.
 */
public class ProtocolValidator implements RefiningValidator<Metadata> {

    @Override
    public List<MZTabError> validateRefine(Metadata metadata, MZTabParserContext parserContext) {
        SortedMap<Integer, Protocol> protocolMap = parserContext.getProtocolMap();
        List<MZTabError> errorList = new LinkedList<>();
        protocolMap.forEach((id, protocol) -> {
            String element = Metadata.JSON_PROPERTY_PROTOCOL + "[" + id + "]";
            if (protocol.getName() == null || protocol.getName().isBlank()) {
                errorList.add(new MZTabError(
                        LogicalErrorType.NotDefineInMetadata, -1,
                        element + "-" + Protocol.JSON_PROPERTY_NAME).
                        location(Locations.metadataGroup(Metadata.JSON_PROPERTY_PROTOCOL)));
            }
            if (protocol.getType() == null) {
                errorList.add(new MZTabError(
                        LogicalErrorType.NotDefineInMetadata, -1,
                        element + "-" + Protocol.JSON_PROPERTY_TYPE).
                        location(Locations.metadataGroup(Metadata.JSON_PROPERTY_PROTOCOL)));
            }
        });
        for (Assay assay : parserContext.getAssayMap().values()) {
            if (assay == null || assay.getProtocolRefs() == null) {
                continue;
            }
            List<Protocol> refs = assay.getProtocolRefs();
            for (int i = 0; i < refs.size(); i++) {
                Integer refId = refs.get(i).getId();
                Protocol resolved = protocolMap.get(refId);
                if (resolved == null) {
                    String key = Metadata.JSON_PROPERTY_ASSAY + "[" + assay.getId() + "]-"
                            + Assay.JSON_PROPERTY_PROTOCOL_REFS;
                    errorList.add(new MZTabError(
                            LogicalErrorType.NotDefineInMetadata, -1,
                            key + "\t" + Metadata.JSON_PROPERTY_PROTOCOL + "[" + refId + "]").
                            location(Locations.metadataKey(key)));
                } else {
                    refs.set(i, resolved);
                }
            }
        }
        return errorList;
    }

}
