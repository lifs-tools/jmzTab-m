/* 
 * Copyright 2018 LIFS Tools Consortium.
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

import com.fasterxml.jackson.databind.util.StdConverter;
import org.lifstools.mztab2.model.Parameter;
import uk.ac.ebi.pride.jmztab2.model.MZTabStringUtils;
import static uk.ac.ebi.pride.jmztab2.model.MZTabConstants.NULL;

/**
 * <p>
 * Parameter to String converter implementation for
 * {@link org.lifstools.mztab2.model.Parameter}.</p>
 *
 * In case, the name of the param contains commas, quotes MUST be added to
 * avoid problems with the parsing: [label, accession, "first part of the param
 * name , second part of the name", value].
 *
 * For example: [MOD, MOD:00648, "N,O-diacetylated L-serine",]
 *
 * The value of an {@link org.lifstools.mztab2.model.ExtendedParameter} may be
 * a nested parameter (mzTab-M 2.1), e.g. [MS, MS:1000031, instrument model,
 * [MS, MS:1001911, Q Exactive, ]].
 *
 * @author nilshoffmann
 * @see MZTabStringUtils#toParameterString(Parameter)
 */
public class ParameterConverter extends StdConverter<Parameter, String> {

    @Override
    public String convert(Parameter in) {
        if (in == null) {
            return NULL;
        }
        return MZTabStringUtils.toParameterString(in);
    }
}
