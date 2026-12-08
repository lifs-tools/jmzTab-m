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

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * uri[n] and external_study_uri[n] are numbered separately, so both may have
 * the id 1.
 */
class UriJsonTest {

    @Test
    void uriAndExternalStudyUriWithTheSameIdRoundTrip() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        Metadata metadata = new Metadata().
            addUriItem(new Uri().id(1).value(URI.create("https://example.org/datasets/1"))).
            addExternalStudyUriItem(new Uri().id(1).value(URI.create("https://example.org/datasets/1/i_Investigation.txt")));
        String json = mapper.writeValueAsString(metadata);
        Metadata read = mapper.readValue(json, Metadata.class);
        assertEquals(metadata.getUri(), read.getUri());
        assertEquals(metadata.getExternalStudyUri(), read.getExternalStudyUri());
    }
}
