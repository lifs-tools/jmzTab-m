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

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonStreamContext;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.deser.DeserializationProblemHandler;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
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
