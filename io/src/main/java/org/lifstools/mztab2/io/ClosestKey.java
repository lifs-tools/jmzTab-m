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
package org.lifstools.mztab2.io;

import java.util.Collection;
import java.util.Locale;

/**
 * Finds the known key that an unknown key most likely means, for the "Did you
 * mean" hints of unknown JSON keys (Warn-1047, #284) and unknown metadata keys
 * (Warn-1049, #92).
 */
public final class ClosestKey {

    private static final int MAX_DISTANCE = 2;

    private ClosestKey() {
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
    @jakarta.annotation.Nullable
    public static String closest(String key, Collection<Object> known) {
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
