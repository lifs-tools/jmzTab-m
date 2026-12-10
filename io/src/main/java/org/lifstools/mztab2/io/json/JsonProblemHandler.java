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

import com.fasterxml.jackson.annotation.JsonIdentityInfo;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonStreamContext;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.deser.DeserializationProblemHandler;
import com.fasterxml.jackson.databind.deser.ValueInstantiator;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.URL;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * Records what the JSON input has that the model can not take, as messages
 * with the JSON path, and lets reading go on. One handler per read.
 */
class JsonProblemHandler extends DeserializationProblemHandler {

    private static final Pattern PLAIN_KEY = Pattern.compile("[A-Za-z_][A-Za-z0-9_\\-]*");
    /** Keys at most this far apart (after normalizing) are suggested. */
    private static final int MAX_DISTANCE = 2;
    /** Longer values are shortened in messages. */
    private static final int MAX_VALUE_CHARS = 80;

    private final List<MZTabError> messages = new ArrayList<>();

    List<MZTabError> messages() {
        return messages;
    }

    @Override
    public boolean handleUnknownProperty(DeserializationContext ctxt, JsonParser p,
        JsonDeserializer<?> deserializer, Object beanOrClass, String propertyName) throws IOException {
        int line = p.currentTokenLocation().getLineNr();
        String suggestion = deserializer == null ? null
            : closest(propertyName, deserializer.getKnownPropertyNames());
        messages.add(new MZTabError(FormatErrorType.JsonUnknownProperty, -1, propertyName,
            String.valueOf(line), suggestion == null ? "" : " Did you mean \"" + suggestion + "\"?")
            .location(Locations.jsonPath(pathOfValue(p))));
        p.skipChildren();
        return true;
    }

    /*
     * Type mismatches (#285): a value of the wrong type is recorded as
     * Error-1048 at its path, skipped, and read as null, so that reading goes
     * on and every mismatch of the input is reported in one run. Object ids
     * are the exception: Jackson can not go on without them (see isObjectId).
     */

    /** A token that the deserializer can not take, e.g. a string where a list is expected. */
    @Override
    public Object handleUnexpectedToken(DeserializationContext ctxt, JavaType targetType, JsonToken t,
        JsonParser p, String failureMsg) throws IOException {
        return mismatch(ctxt, p, expected(targetType), found(t, p));
    }

    /** A value for an object that can not be made from it, e.g. a string where a Parameter is expected. */
    @Override
    public Object handleMissingInstantiator(DeserializationContext ctxt, Class<?> instClass,
        ValueInstantiator valueInsts, JsonParser p, String msg) throws IOException {
        return mismatch(ctxt, p, expected(ctxt.constructType(instClass)), found(p.currentToken(), p));
    }

    /** A string that is not a value of the type, e.g. "abc" for a number or an invalid URI. */
    @Override
    public Object handleWeirdStringValue(DeserializationContext ctxt, Class<?> targetType,
        String valueToConvert, String failureMsg) throws IOException {
        return mismatch(ctxt, ctxt.getParser(), expected(ctxt.constructType(targetType)),
            "the string " + quote(valueToConvert));
    }

    /** A number that is not a value of the type, e.g. a decimal for an integer. */
    @Override
    public Object handleWeirdNumberValue(DeserializationContext ctxt, Class<?> targetType,
        Number valueToConvert, String failureMsg) throws IOException {
        return mismatch(ctxt, ctxt.getParser(), expected(ctxt.constructType(targetType)),
            "the number " + valueToConvert);
    }

    /** A value that the type rejected, e.g. a string that is not one of the values of an enum. */
    @Override
    public Object handleInstantiationProblem(DeserializationContext ctxt, Class<?> instClass,
        Object argument, Throwable t) throws IOException {
        String found = argument instanceof String s ? "the string " + quote(s)
            : argument instanceof Number || argument instanceof Boolean ? "the value " + argument
            : found(ctxt.getParser().currentToken(), ctxt.getParser());
        return mismatch(ctxt, ctxt.getParser(), expected(ctxt.constructType(instClass)), found);
    }

    private Object mismatch(DeserializationContext ctxt, JsonParser p, String expected, String found)
        throws IOException {
        if (isObjectId(ctxt, p)) {
            // Jackson's own error, as without this handler
            return NOT_HANDLED;
        }
        int line = p.currentTokenLocation().getLineNr();
        messages.add(new MZTabError(FormatErrorType.JsonTypeMismatch, -1, expected, found,
            String.valueOf(line)).location(Locations.jsonPath(pathOfValue(p))));
        // a whole object or list of the wrong type is skipped; for a scalar this does nothing
        p.skipChildren();
        return null;
    }

    /**
     * Whether the value is an object id: the id of a metadata element that
     * is written by id ({@link JsonIdentityInfo}, e.g. an ms_run), or a
     * reference to one, e.g. an entry of {@code ms_run_ref}. Read as null,
     * Jackson ends with a NullPointerException, so such a mismatch is left
     * to Jackson, which stops reading with its own error.
     *
     * @param ctxt the context
     * @param p the parser, at the value
     * @return true for an object id
     */
    static boolean isObjectId(DeserializationContext ctxt, JsonParser p) {
        JsonStreamContext c = p.getParsingContext();
        JsonToken token = p.currentToken();
        if (token == JsonToken.START_OBJECT || token == JsonToken.START_ARRAY) {
            c = c.getParent();
        }
        if (c != null && c.inArray()) {
            c = c.getParent();
        }
        if (c == null || !c.inObject() || c.getCurrentValue() == null || c.getCurrentName() == null) {
            return false;
        }
        Class<?> owner = c.getCurrentValue().getClass();
        String name = c.getCurrentName();
        JsonIdentityInfo identity = owner.getAnnotation(JsonIdentityInfo.class);
        if (identity != null && name.equals(identity.property())) {
            return true;
        }
        BeanDescription bean = ctxt.getConfig().introspect(ctxt.constructType(owner));
        for (BeanPropertyDefinition property : bean.findProperties()) {
            if (name.equals(property.getName())) {
                JavaType type = property.getPrimaryType();
                if (type.isContainerType() && type.getContentType() != null) {
                    type = type.getContentType();
                }
                return type.getRawClass().isAnnotationPresent(JsonIdentityInfo.class);
            }
        }
        return false;
    }

    /**
     * What the model expects, e.g. "a list of Parameter objects", "an
     * integer" or "one of "positive", "negative"".
     *
     * @param type the type of the value
     * @return the description
     */
    static String expected(JavaType type) {
        if (type.isCollectionLikeType() || type.isArrayType()) {
            return "a list of " + plural(type.getContentType());
        }
        if (type.isMapLikeType()) {
            return "an object";
        }
        Class<?> c = type.getRawClass();
        if (c.isEnum()) {
            return "one of " + enumValues(c);
        }
        String kind = kind(c);
        return kind != null ? (kind.startsWith("i") ? "an " : "a ") + kind
            : "a " + c.getSimpleName() + " object";
    }

    private static String plural(JavaType content) {
        if (content == null) {
            return "values";
        }
        if (content.isCollectionLikeType() || content.isArrayType()) {
            return "lists";
        }
        if (content.isMapLikeType()) {
            return "objects";
        }
        Class<?> c = content.getRawClass();
        if (c.isEnum()) {
            return "values out of " + enumValues(c);
        }
        String kind = kind(c);
        return kind != null ? kind + "s" : c.getSimpleName() + " objects";
    }

    /** A scalar type in words ("string", "integer", ...), or null for an object. */
    private static String kind(Class<?> c) {
        if (c == String.class || c == Character.class || c == char.class) {
            return "string";
        }
        if (c == Integer.class || c == Long.class || c == Short.class || c == Byte.class
            || c == BigInteger.class || c == int.class || c == long.class || c == short.class
            || c == byte.class) {
            return "integer";
        }
        if (Number.class.isAssignableFrom(c) || c == double.class || c == float.class) {
            return "number";
        }
        if (c == Boolean.class || c == boolean.class) {
            return "boolean (true or false)";
        }
        if (c == URI.class || c == URL.class) {
            return "URI";
        }
        if (Temporal.class.isAssignableFrom(c) || Date.class.isAssignableFrom(c)) {
            return "date";
        }
        return null;
    }

    /** The JSON values of an enum of the model, whose toString() is its JSON value. */
    private static String enumValues(Class<?> c) {
        return Arrays.stream(c.getEnumConstants()).map(v -> quote(String.valueOf(v)))
            .collect(Collectors.joining(", "));
    }

    /** What the input has, e.g. "the string "abc"", "an object" or "a list". */
    private static String found(JsonToken t, JsonParser p) throws IOException {
        if (t == null) {
            return "nothing";
        }
        return switch (t) {
            case VALUE_STRING -> "the string " + quote(p.getText());
            case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT -> "the number " + p.getText();
            case VALUE_TRUE, VALUE_FALSE, VALUE_NULL -> "the value " + p.getText();
            case START_OBJECT, FIELD_NAME, END_OBJECT -> "an object";
            case START_ARRAY, END_ARRAY -> "a list";
            default -> "the value " + p.getText();
        };
    }

    /** A value in double quotes, shortened to {@value #MAX_VALUE_CHARS} characters. */
    private static String quote(String value) {
        String v = value.length() > MAX_VALUE_CHARS
            ? value.substring(0, MAX_VALUE_CHARS - 1) + "…" : value;
        return "\"" + v.replace("\"", "\\\"") + "\"";
    }

    /**
     * The JSON path of the value the parser is at, e.g.
     * {@code $.metadata.ms_run[0].scan_polarity}. At the start of an object
     * or array the parser is already in its context; the path is that of
     * the key in the enclosing one.
     *
     * @param p the parser
     * @return the path
     */
    static String pathOfValue(JsonParser p) {
        JsonStreamContext context = p.getParsingContext();
        JsonToken token = p.currentToken();
        if (token == JsonToken.START_OBJECT || token == JsonToken.START_ARRAY) {
            context = context.getParent();
        }
        return path(context);
    }

    private static String path(JsonStreamContext context) {
        List<String> parts = new ArrayList<>();
        for (JsonStreamContext c = context; c != null && !c.inRoot(); c = c.getParent()) {
            if (c.inArray()) {
                parts.add("[" + Math.max(c.getCurrentIndex(), 0) + "]");
            } else if (c.getCurrentName() != null) {
                String name = c.getCurrentName();
                parts.add(PLAIN_KEY.matcher(name).matches() ? "." + name
                    : "['" + name.replace("'", "\\'") + "']");
            }
        }
        StringBuilder sb = new StringBuilder(Locations.JSON_ROOT);
        for (int i = parts.size() - 1; i >= 0; i--) {
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    /**
     * The known key that the unknown one most likely means: the same apart
     * from case, '_', '-' and '.', or at most {@value #MAX_DISTANCE} edits
     * from it after that.
     *
     * @param key the unknown key
     * @param known the keys of the object
     * @return the known key, or null if none is close
     */
    static String closest(String key, Collection<Object> known) {
        if (known == null) {
            return null;
        }
        String normalized = normalize(key);
        String best = null;
        int bestDistance = MAX_DISTANCE + 1;
        for (Object candidate : known) {
            String name = String.valueOf(candidate);
            int distance = distance(normalized, normalize(name));
            if (distance < bestDistance && distance < normalized.length() / 2 + 1) {
                best = name;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static String normalize(String key) {
        return key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Levenshtein distance. */
    private static int distance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                    previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }
}
