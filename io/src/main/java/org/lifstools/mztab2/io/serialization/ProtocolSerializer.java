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
package org.lifstools.mztab2.io.serialization;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.type.WritableTypeId;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.jsontype.TypeSerializer;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.lifstools.mztab2.model.Protocol;
import uk.ac.ebi.pride.jmztab2.model.Section;
import static org.lifstools.mztab2.io.serialization.Serializers.addLineWithProperty;
import static org.lifstools.mztab2.io.serialization.Serializers.addSubElementExtendedParameters;

/**
 * Writes a {@link Protocol} (mzTab-M 2.1) as protocol[n]-name, -type,
 * -description and -parameters lines.
 */
@Slf4j
public class ProtocolSerializer extends StdSerializer<Protocol> {

    /**
     * Creates the serializer.
     */
    public ProtocolSerializer() {
        this(null);
    }

    /**
     * Creates the serializer.
     *
     * @param t a {@link java.lang.Class} object.
     */
    public ProtocolSerializer(@jakarta.annotation.Nullable Class<Protocol> t) {
        super(t);
    }

    @Override
    public void serializeWithType(Protocol value, JsonGenerator gen,
        SerializerProvider serializers, TypeSerializer typeSer) throws IOException {
        WritableTypeId typeIdDef = typeSer.writeTypePrefix(gen,
            typeSer.typeId(value, JsonToken.START_OBJECT));
        typeSer.writeTypePrefix(gen, typeIdDef);
        serialize(value, gen, serializers);
        typeSer.writeTypeSuffix(gen, typeIdDef);
    }

    @Override
    public void serialize(Protocol protocol, JsonGenerator jg,
        SerializerProvider sp) throws IOException {
        if (protocol != null) {
            Serializers.checkIndexedElement(protocol);
            String prefix = Section.Metadata.getPrefix();
            addLineWithProperty(jg, prefix, Protocol.JSON_PROPERTY_NAME,
                protocol, protocol.getName());
            addLineWithProperty(jg, prefix, Protocol.JSON_PROPERTY_TYPE,
                protocol, protocol.getType());
            addLineWithProperty(jg, prefix, Protocol.JSON_PROPERTY_DESCRIPTION,
                protocol, protocol.getDescription());
            addSubElementExtendedParameters(jg, prefix, protocol,
                Protocol.JSON_PROPERTY_PARAMETERS, protocol.getParameters());
        } else {
            log.debug(Protocol.class.getSimpleName() + " is null!");
        }
    }
}
