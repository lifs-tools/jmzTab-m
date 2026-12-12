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
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.StudyVariableGroup;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 * jmzTab-m 1.0.x validates mzTab-M 2.0 strictly (#297): a file that declares
 * mzTab-M 2.0 must not use the metadata that mzTab-M 2.1 introduced,
 * mzTab-profile and study_variable_group[1-n] (Error-2090). A file without
 * the small molecule summary section, which mzTab-M 2.0 requires, is reported
 * by the file parser (Error-2036, #422). The check
 * runs once all metadata lines have been read, so the order of the
 * mzTab-version line does not matter.
 */
public class MzTab21ContentValidator implements RefiningValidator<Metadata> {

    /**
     * The prefix of the mzTab-M versions that jmzTab-m 1.0.x validates.
     */
    public static final String VERSION_PREFIX = "2.0.";

    /**
     * Whether the metadata declares mzTab-M 2.0.
     *
     * @param metadata the metadata
     * @return true if mzTab-version is 2.0.x
     */
    public static boolean declares20(Metadata metadata) {
        return metadata != null && metadata.getMzTabVersion() != null
            && metadata.getMzTabVersion().startsWith(VERSION_PREFIX);
    }

    @Override
    public List<MZTabError> validateRefine(Metadata metadata, MZTabParserContext parserContext) {
        List<MZTabError> errorList = new LinkedList<>();
        if (!declares20(metadata)) {
            return errorList;
        }
        String version = metadata.getMzTabVersion();
        if (metadata.getMzTabProfile() != null) {
            errorList.add(new MZTabError(LogicalErrorType.MzTab21Content, -1,
                version, Metadata.JSON_PROPERTY_MZ_TAB_PROFILE).
                location(Locations.metadataKey(Metadata.JSON_PROPERTY_MZ_TAB_PROFILE)));
        }
        if (metadata.getStudyVariableGroup() != null) {
            for (StudyVariableGroup group : metadata.getStudyVariableGroup()) {
                String element = Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[" + group.getId() + "]";
                errorList.add(new MZTabError(LogicalErrorType.MzTab21Content, -1,
                    version, element).
                    location(Locations.metadataKey(element)));
            }
        }
        return errorList;
    }

}
