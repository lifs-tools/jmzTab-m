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
package org.lifstools.mztab2.model;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import java.io.IOException;

/**
 * Reads a JSON value that is either a string or a {@link Parameter} object,
 * as the value of an {@link ExtendedParameter} or the name of a
 * {@link StudyVariable} (mzTab-M 2.1). Scalars other than strings are read as
 * their text.
 */
public class StringOrParameterDeserializer extends StdDeserializer<Object> {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the deserializer.
   */
  public StringOrParameterDeserializer() {
    super(Object.class);
  }

  @Override
  public Object deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
    JsonToken token = p.currentToken();
    if (token == JsonToken.START_OBJECT || token == JsonToken.FIELD_NAME) {
      return ctxt.readValue(p, Parameter.class);
    }
    if (token != null && token.isScalarValue()) {
      return p.getValueAsString();
    }
    return ctxt.handleUnexpectedToken(Object.class, p);
  }
}
