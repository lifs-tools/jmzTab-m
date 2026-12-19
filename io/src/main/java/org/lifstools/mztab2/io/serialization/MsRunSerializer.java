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

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.type.WritableTypeId;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.jsontype.TypeSerializer;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import static org.lifstools.mztab2.io.serialization.Serializers.addLineWithNullProperty;
import static org.lifstools.mztab2.io.serialization.Serializers.addLineWithProperty;
import static org.lifstools.mztab2.io.serialization.Serializers.addSubElementParameter;
import static org.lifstools.mztab2.io.serialization.Serializers.addSubElementExtendedParameters;
import static org.lifstools.mztab2.io.serialization.Serializers.addSubElementParameters;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import uk.ac.ebi.pride.jmztab2.model.Section;

/**
 * <p>MsRunSerializer implementation for {@link org.lifstools.mztab2.model.MsRun}.</p>
 *
 * @author nilshoffmann
 *
 */
@Slf4j
public class MsRunSerializer extends StdSerializer<MsRun> {

    /**
     * <p>
     * Constructor for MsRunSerializer.</p>
     */
    public MsRunSerializer() {
        this(null);
    }

    /**
     * <p>
     * Constructor for MsRunSerializer.</p>
     *
     * @param t a {@link java.lang.Class} object.
     */
    public MsRunSerializer(@jakarta.annotation.Nullable Class<MsRun> t) {
        super(t);
    }

    @Override
    public void serializeWithType(MsRun value, JsonGenerator gen,
        SerializerProvider serializers, TypeSerializer typeSer) throws IOException {
        WritableTypeId typeIdDef = typeSer.writeTypePrefix(gen,
            typeSer.typeId(value, JsonToken.START_OBJECT));
        typeSer.writeTypePrefix(gen, typeIdDef);
        serialize(value, gen, serializers);
        typeSer.writeTypeSuffix(gen, typeIdDef);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void serialize(MsRun msRun, JsonGenerator jg,
        SerializerProvider sp) throws IOException {
        if (msRun != null) {
            Serializers.checkIndexedElement(msRun);
            addLineWithProperty(jg, Section.Metadata.getPrefix(),
                MsRun.JSON_PROPERTY_NAME, msRun,
                msRun.getName());
            if (msRun.getLocation() == null) {
                // the location is mandatory; "null" MUST be used when it is unknown
                addLineWithNullProperty(jg, Section.Metadata.getPrefix(),
                    MsRun.JSON_PROPERTY_LOCATION, msRun);
            } else {
                addLineWithProperty(jg, Section.Metadata.getPrefix(),
                    MsRun.JSON_PROPERTY_LOCATION,
                    msRun, msRun.getLocation());
            }
            if (msRun.getInstrumentRef() != null) {
                addLineWithProperty(jg, Section.Metadata.getPrefix(),
                    MsRun.JSON_PROPERTY_INSTRUMENT_REF, msRun,
                    new StringBuilder().append(Metadata.JSON_PROPERTY_INSTRUMENT + "[" + msRun.getInstrumentRef().
                            getId() + "]").
                        toString());
            }
            addLineWithProperty(jg, Section.Metadata.getPrefix(),
                MsRun.JSON_PROPERTY_HASH,
                msRun, msRun.getHash());
            addSubElementParameter(jg, Section.Metadata.getPrefix(), msRun,
                MsRun.JSON_PROPERTY_HASH_METHOD,
                msRun.getHashMethod());
            addLineWithProperty(jg, Section.Metadata.getPrefix(),
                MsRun.JSON_PROPERTY_USI_IDENTIFIER,
                msRun, msRun.getUsiIdentifier());
            addSubElementParameter(jg, Section.Metadata.getPrefix(), msRun,
                MsRun.JSON_PROPERTY_FORMAT, msRun.getFormat());
            addSubElementParameters(jg, Section.Metadata.getPrefix(), msRun,
                MsRun.JSON_PROPERTY_FRAGMENTATION_METHOD,
                msRun.getFragmentationMethod(), false);
            addSubElementParameters(jg, Section.Metadata.getPrefix(), msRun,
                MsRun.JSON_PROPERTY_SCAN_POLARITY,
                msRun.getScanPolarity(), false);
            addSubElementParameter(jg, Section.Metadata.getPrefix(), msRun,
                MsRun.JSON_PROPERTY_ID_FORMAT,
                msRun.getIdFormat());
            addSubElementExtendedParameters(jg, Section.Metadata.getPrefix(),
                msRun, MsRun.JSON_PROPERTY_PARAMETERS, msRun.getParameters());
        } else {
            log.debug(MsRun.class.getSimpleName() + " is null!");
        }
    }
}
