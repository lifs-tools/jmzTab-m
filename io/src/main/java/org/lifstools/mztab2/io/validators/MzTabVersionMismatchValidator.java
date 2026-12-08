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

import java.util.Collections;
import java.util.List;
import org.lifstools.mztab2.model.Metadata;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 * jmzTab-m 2.1 validates by the rules of mzTab-M 2.1. A file that declares
 * mzTab-M 2.0 is still validated, with a warning (#297); jmzTab-m 1.0.x
 * validates mzTab-M 2.0. The check runs once all metadata lines have been
 * read, so the order of the mzTab-version line does not matter.
 */
public class MzTabVersionMismatchValidator implements RefiningValidator<Metadata> {

    /**
     * The mzTab-M version whose rules this validator implements.
     */
    public static final String IMPLEMENTED_VERSION = "2.1";

    @Override
    public List<MZTabError> validateRefine(Metadata metadata, MZTabParserContext parserContext) {
        String version = metadata.getMzTabVersion();
        if (version == null) {
            return Collections.emptyList();
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
            uk.ac.ebi.pride.jmztab2.model.MZTabConstants.REGEX_MZTAB_M).matcher(version);
        if (m.matches() && Integer.parseInt(m.group("minor")) > 1) {
            // a newer version than this validator implements (#250)
            return Collections.singletonList(new MZTabError(
                uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType.MZTabVersionUnsupported, -1,
                Metadata.JSON_PROPERTY_MZ_TAB_VERSION, version, IMPLEMENTED_VERSION).
                location(Locations.metadataKey(Metadata.JSON_PROPERTY_MZ_TAB_VERSION)));
        }
        if (!version.startsWith("2.0.")) {
            return Collections.emptyList();
        }
        return Collections.singletonList(new MZTabError(
            LogicalErrorType.MzTabVersionMismatch, -1,
            version, IMPLEMENTED_VERSION).
            location(Locations.metadataKey(Metadata.JSON_PROPERTY_MZ_TAB_VERSION)));
    }

}
