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

import org.lifstools.mztab2.model.Metadata;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.lifstools.mztab2.model.Software;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 * Validates that the software section is present in metadata and contains at
 * least one item, and that each software has its software[n] parameter line.
 *
 * @author nilshoffmann
 */
public class SoftwareValidator implements RefiningValidator<Metadata> {

    @Override
    public List<MZTabError> validateRefine(Metadata metadata, MZTabParserContext parserContext) {
        if (metadata.getSoftware() == null || metadata.getSoftware().isEmpty()) {
            return Arrays.asList(new MZTabError(
                    LogicalErrorType.NotDefineInMetadata, -1,
                    Metadata.JSON_PROPERTY_SOFTWARE,
                    metadata.getMzTabVersion()).location(Locations.metadataGroup(Metadata.JSON_PROPERTY_SOFTWARE)));
        }
        List<MZTabError> errors = new ArrayList<>();
        for (Software software : metadata.getSoftware()) {
            // software[1-n] is mandatory (#412): a software with only
            // -setting lines has no parameter. A software[n] line whose
            // value is no parameter is reported where it is read.
            if (software != null && software.getParameter() == null
                    && software.getId() != null
                    && !parserContext.isSoftwareParameterDeclared(software.getId())) {
                String element = Metadata.JSON_PROPERTY_SOFTWARE + "[" + software.getId() + "]";
                // no line of its own: reported at the first line of the software
                errors.add(new MZTabError(
                        LogicalErrorType.NotDefineInMetadata, -1, element).
                        location(Locations.metadataKey(element)));
            }
        }
        return errors;
    }

}
