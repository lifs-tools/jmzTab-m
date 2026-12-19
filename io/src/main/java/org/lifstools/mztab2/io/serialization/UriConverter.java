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
import org.lifstools.mztab2.model.Uri;
import java.util.Optional;
import static uk.ac.ebi.pride.jmztab2.model.MZTabConstants.NULL;

/**
 * Converter from Uri to String.
 *
 * @author nilshoffmann
 */
public class UriConverter extends StdConverter<Uri, String> {

    /**
     * {@inheritDoc}
     */
    @Override
    public String convert(Uri uri) {
        // getValue() is @Nullable in the model; a Uri without value was always
        // an NPE here - keep that behavior, but make it explicit for NullAway
        return Optional.ofNullable(uri).
            map(u -> java.util.Objects.requireNonNull(u.getValue(),
                "Uri value must not be null").toASCIIString()).orElse(NULL);
    }

}
