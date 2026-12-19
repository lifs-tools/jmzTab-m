/*
 * Copyright 2019 LIFS Tools Consortium.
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

import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.Metadata;
import java.util.LinkedList;
import java.util.List;
import java.util.SortedMap;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 * Validates that the assay section is present in metadata, and that every
 * assay has a name and an ms_run_ref. A missing name is
 * {@link LogicalErrorType#AssayNameMissing}, reported at the first line of the
 * assay.
 *
 * @author nilshoffmann
 */
public class AssayValidator implements RefiningValidator<Metadata> {

    @Override
    public List<MZTabError> validateRefine(Metadata metadata, MZTabParserContext parserContext) {
        SortedMap<Integer, Assay> assayMap = parserContext.getAssayMap();
        List<MZTabError> errorList = new LinkedList<>();
        if (assayMap.isEmpty()) {
            errorList.add(new MZTabError(
                    LogicalErrorType.NotDefineInMetadata, -1,
                    Metadata.JSON_PROPERTY_ASSAY + "").location(Locations.metadataGroup(Metadata.JSON_PROPERTY_ASSAY)));
        }

        for (Integer id : assayMap.keySet()) {
            // the name is mandatory; reported from 2.1.0 on, which is the
            // next major release of jmzTab-m (#250)
            String name = assayMap.get(id).getName();
            if (name == null || name.isBlank()) {
                // the assay is defined by its other lines; report the
                // missing name at the first of them (#336)
                String element = Metadata.JSON_PROPERTY_ASSAY + "[" + id + "]";
                errorList.add(new MZTabError(
                        LogicalErrorType.AssayNameMissing,
                        parserContext.getAssayFirstLine(id),
                        element, element).location(Locations.metadataKey(element)));
            }
            if (assayMap.get(id).
                    getMsRunRef() == null || assayMap.get(id).
                            getMsRunRef().isEmpty()) {
                errorList.add(new MZTabError(
                        LogicalErrorType.NotDefineInMetadata, -1,
                        Metadata.JSON_PROPERTY_ASSAY + "[" + id + "]-" + Assay.JSON_PROPERTY_MS_RUN_REF).location(Locations.metadataGroup(Metadata.JSON_PROPERTY_ASSAY)));
            }
        }
        return errorList;
    }

}
