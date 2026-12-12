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
package org.lifstools.mztab2.io.json;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import java.io.IOException;
import org.lifstools.mztab2.io.serialization.Serializers;

/**
 * Creates the mapper that writes the model as mzTab-M JSON.
 *
 * <p>
 * Numbers are written as in the TSV form (#384): mzTab-M numbers follow
 * xs:decimal, and "Scientific notation and infinity is explicitly not
 * supported" (mzTab-M 2.1 l.315-317). A double is written without exponent,
 * e.g. 0.000013346352 instead of 1.3346352E-5, and NaN and infinity are
 * written as the string "NaN"; the default mapper writes infinity as the
 * string "Infinity", which mzTab-M does not have.
 * </p>
 */
public final class MzTabJsonWriter {

    private MzTabJsonWriter() {
    }

    /**
     * The mapper for writing mzTab-M JSON, with indented output.
     *
     * @return a new mapper
     */
    public static ObjectMapper createMapper() {
        SimpleModule numbers = new SimpleModule("mzTab-M numbers");
        numbers.addSerializer(Double.class, new DoubleSerializer(Double.class));
        numbers.addSerializer(Double.TYPE, new DoubleSerializer(Double.TYPE));
        return new ObjectMapper()
            .registerModule(numbers)
            .enable(SerializationFeature.INDENT_OUTPUT);
    }

    /** Writes a double as {@link Serializers#writeNumber(JsonGenerator, Double)} does. */
    private static final class DoubleSerializer extends StdSerializer<Double> {

        private static final long serialVersionUID = 1L;

        @SuppressWarnings("unchecked")
        DoubleSerializer(Class<?> type) {
            super((Class<Double>) type);
        }

        @Override
        public void serialize(Double value, JsonGenerator gen, SerializerProvider provider)
            throws IOException {
            Serializers.writeNumber(gen, value);
        }
    }
}
