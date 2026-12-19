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
import static org.lifstools.mztab2.io.serialization.Serializers.addSubElementParameters;
import static org.lifstools.mztab2.io.serialization.Serializers.addSubElementReferences;
import static org.lifstools.mztab2.io.serialization.Serializers.addSubElementStrings;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.StudyVariable;
import java.io.IOException;
import java.util.Collections;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import uk.ac.ebi.pride.jmztab2.model.Section;

/**
* <p>StudyVariableSerializer implementation for {@link org.lifstools.mztab2.model.StudyVariable}.</p>
 *
 * @author nilshoffmann
 *
 */
@Slf4j
public class StudyVariableSerializer extends StdSerializer<StudyVariable> {

    /**
     * <p>
     * Constructor for StudyVariableSerializer.</p>
     */
    public StudyVariableSerializer() {
        this(null);
    }

    /**
     * <p>
     * Constructor for StudyVariableSerializer.</p>
     *
     * @param t a {@link java.lang.Class} object.
     */
    public StudyVariableSerializer(@jakarta.annotation.Nullable Class<StudyVariable> t) {
        super(t);
    }

    @Override
    public void serializeWithType(StudyVariable value, JsonGenerator gen,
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
    public void serialize(StudyVariable studyVariable, JsonGenerator jg,
        SerializerProvider sp) throws IOException {
        if (studyVariable != null) {
            Serializers.checkIndexedElement(studyVariable);
            addLineWithProperty(jg, Section.Metadata.getPrefix(), null,
                studyVariable,
                studyVariable.getName());
            addLineWithProperty(jg, Section.Metadata.getPrefix(),
                StudyVariable.JSON_PROPERTY_DESCRIPTION,
                studyVariable, studyVariable.getDescription());
            addLineWithProperty(jg, Section.Metadata.getPrefix(),
                StudyVariable.JSON_PROPERTY_AVERAGE_FUNCTION,
                studyVariable, studyVariable.
                    getAverageFunction());
            addLineWithProperty(jg, Section.Metadata.getPrefix(),
                StudyVariable.JSON_PROPERTY_VARIATION_FUNCTION,
                studyVariable, studyVariable.
                    getVariationFunction());
            addSubElementStrings(jg, Section.Metadata.getPrefix(), studyVariable,
                StudyVariable.JSON_PROPERTY_ASSAY_REFS, Optional.
                ofNullable(studyVariable.getAssayRefs()).
                orElse(Collections.emptyList()).
                stream().
                sorted(Comparator.comparing(Assay::getId,
                    Comparator.nullsFirst(Comparator.
                        naturalOrder())
                )).
                map((assayRef) ->
                {
                    return new StringBuilder().append(Metadata.JSON_PROPERTY_ASSAY).
                        append("[").
                        append(assayRef.getId()).
                        append("]").
                        toString();
                }).
                collect(Collectors.toList()), true);
            addSubElementReferences(jg, Section.Metadata.getPrefix(),
                studyVariable, StudyVariable.JSON_PROPERTY_MS_RUN_REFS,
                Metadata.JSON_PROPERTY_MS_RUN, Optional.
                ofNullable(studyVariable.getMsRunRefs()).
                orElse(Collections.emptyList()).
                stream().
                map(MsRun::getId).
                collect(Collectors.toList()));
        } else {
            log.debug(StudyVariable.class.getSimpleName() + " is null!");
        }
    }
}
