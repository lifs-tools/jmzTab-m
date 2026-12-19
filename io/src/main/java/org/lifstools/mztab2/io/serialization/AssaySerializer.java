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
import static org.lifstools.mztab2.io.serialization.Serializers.addLineWithProperty;
import static org.lifstools.mztab2.io.serialization.Serializers.addSubElementExtendedParameters;
import static org.lifstools.mztab2.io.serialization.Serializers.addSubElementReferences;
import static org.lifstools.mztab2.io.serialization.Serializers.addSubElementStrings;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.Protocol;
import org.lifstools.mztab2.model.Sample;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import uk.ac.ebi.pride.jmztab2.model.Section;

/**
 * <p>AssaySerializer implementation for {@link org.lifstools.mztab2.model.Assay}.</p>
 * 
 * @author nilshoffmann
 * 
 */
@Slf4j
public class AssaySerializer extends StdSerializer<Assay> {

    /**
     * <p>Constructor for AssaySerializer.</p>
     */
    public AssaySerializer() {
        this(null);
    }

    /**
     * <p>Constructor for AssaySerializer.</p>
     *
     * @param t a {@link java.lang.Class} object.
     */
    public AssaySerializer(@jakarta.annotation.Nullable Class<Assay> t) {
        super(t);
    }
    
    @Override
    public void serializeWithType(Assay value, JsonGenerator gen,
        SerializerProvider serializers, TypeSerializer typeSer) throws IOException {
        WritableTypeId typeIdDef = typeSer.writeTypePrefix(gen,
            typeSer.typeId(value, JsonToken.START_OBJECT));
        typeSer.writeTypePrefix(gen, typeIdDef);
        serialize(value, gen, serializers);
        typeSer.writeTypeSuffix(gen, typeIdDef);
    }

    /** {@inheritDoc} */
    @Override
    public void serialize(Assay assay, JsonGenerator jg, SerializerProvider sp) throws IOException {
        if (assay != null) {
            Serializers.checkIndexedElement(assay);
            addLineWithProperty(jg, Section.Metadata.getPrefix(), null, assay,
                assay.
                    getName());
            
            addLineWithProperty(jg, Section.Metadata.getPrefix(), Assay.JSON_PROPERTY_EXTERNAL_URI,
                assay, assay.getExternalUri());

            addSubElementStrings(jg, Section.Metadata.getPrefix(), assay, Assay.JSON_PROPERTY_CUSTOM, assay.getCustom(), false);

            List<MsRun> msRunRef = assay.getMsRunRef();
            if (msRunRef != null) {
                // one line per run, e.g. per fraction (#406)
                for (String ref : msRunRef.
                        stream().
                        sorted(Comparator.comparing(MsRun::getId,
                            Comparator.nullsFirst(Comparator.
                                naturalOrder())
                        )).
                        map((mref) ->
                        {
                            return new StringBuilder().append(Metadata.JSON_PROPERTY_MS_RUN).
                                append("[").
                                append(mref.getId()).
                                append("]").
                                toString();
                        }).
                        toList()) {
                    addSubElementStrings(jg, Section.Metadata.getPrefix(), assay,
                        Assay.JSON_PROPERTY_MS_RUN_REF, Arrays.asList(ref), true);
                }
            }
            Sample sampleRef = assay.getSampleRef();
            if (sampleRef != null) {
                addSubElementStrings(jg, Section.Metadata.getPrefix(), assay,
                    Assay.JSON_PROPERTY_SAMPLE_REF, Arrays.asList(sampleRef).
                        stream().
                        sorted(Comparator.comparing(Sample::getId,
                            Comparator.nullsFirst(Comparator.
                                naturalOrder())
                        )).
                        map((sref) ->
                        {
                            return new StringBuilder().append(Metadata.JSON_PROPERTY_SAMPLE).
                                append("[").
                                append(sref.getId()).
                                append("]").
                                toString();
                        }).
                        collect(Collectors.toList()), true);
            }
            if (assay.getProtocolRefs() != null) {
                addSubElementReferences(jg, Section.Metadata.getPrefix(), assay,
                    Assay.JSON_PROPERTY_PROTOCOL_REFS, Metadata.JSON_PROPERTY_PROTOCOL,
                    assay.getProtocolRefs().stream().map(Protocol::getId).
                        collect(Collectors.toList()));
            }
            addSubElementExtendedParameters(jg, Section.Metadata.getPrefix(),
                assay, Assay.JSON_PROPERTY_PARAMETERS, assay.getParameters());

        } else {
            log.debug(Assay.class.getSimpleName()+" is null!");
        }
    }
}
