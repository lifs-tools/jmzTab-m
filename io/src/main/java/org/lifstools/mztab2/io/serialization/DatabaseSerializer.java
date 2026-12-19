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
import org.lifstools.mztab2.model.Database;
import org.lifstools.mztab2.model.Parameter;
import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import uk.ac.ebi.pride.jmztab2.model.Section;

/**
 * <p>DatabaseSerializer implementation for {@link org.lifstools.mztab2.model.Database}.</p>
 *
 * @author nilshoffmann
 *
 */
@Slf4j
public class DatabaseSerializer extends StdSerializer<Database> {

    /**
     * <p>
     * Constructor for DatabaseSerializer.</p>
     */
    public DatabaseSerializer() {
        this(null);
    }

    /**
     * <p>
     * Constructor for DatabaseSerializer.</p>
     *
     * @param t a {@link java.lang.Class} object.
     */
    public DatabaseSerializer(@jakarta.annotation.Nullable Class<Database> t) {
        super(t);
    }

    @Override
    public void serializeWithType(Database value, JsonGenerator gen,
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
    public void serialize(Database database, JsonGenerator jg,
        SerializerProvider sp) throws IOException {
        if (database != null) {
            Serializers.checkIndexedElement(database);
            Serializers.addLineWithPropertyParameters(jg, Section.Metadata.
                getPrefix(),
                null, database, Arrays.asList(database.getParam()));
            Optional<Parameter> dbParam = Optional.ofNullable(database.getParam());
            if (dbParam.isPresent() && dbParam.get().
                getName().
                equals("no database")) {
                addLineWithNullProperty(jg, Section.Metadata.getPrefix(),
                    Database.JSON_PROPERTY_PREFIX, database);
                addLineWithProperty(jg, Section.Metadata.getPrefix(),
                    Database.JSON_PROPERTY_URI, database,
                    "null");
            } else {
                if (database.getPrefix() == null) {
                    // the prefix is mandatory: null is written as "null" (#390)
                    addLineWithNullProperty(jg, Section.Metadata.getPrefix(),
                        Database.JSON_PROPERTY_PREFIX, database);
                } else {
                    addLineWithProperty(jg, Section.Metadata.getPrefix(),
                        Database.JSON_PROPERTY_PREFIX, database,
                        database.getPrefix());
                }
                if (database.getUri() == null) {
                    // the uri is mandatory: null is written as "null", e.g.
                    // for "de novo" (#390)
                    addLineWithNullProperty(jg, Section.Metadata.getPrefix(),
                        Database.JSON_PROPERTY_URI, database);
                } else {
                    addLineWithProperty(jg, Section.Metadata.getPrefix(),
                        Database.JSON_PROPERTY_URI, database,
                        database.getUri());
                }
            }
            addLineWithProperty(jg, Section.Metadata.getPrefix(),
                Database.JSON_PROPERTY_VERSION, database,
                Optional.ofNullable(database.getVersion()).orElse("Unknown"));

        } else {
           log.debug(Database.class.getSimpleName() + " is null!");
        }
    }

}
