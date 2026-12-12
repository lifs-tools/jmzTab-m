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
package org.lifstools.mztab2.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The bundled CV mapping is the mzTab-M 2.1 mapping of HUPO-PSI/mzTab-M,
 * {@code schema/mzTab_2_1-M_mapping.xml} on its main branch, unchanged
 * (lifs-tools/jmzTab-m#392, HUPO-PSI/mzTab-M#217). A network test, so it runs
 * in the weekly scheduled CI run and flags drift in either repository.
 *
 * To update: change the rules in HUPO-PSI/mzTab-M first, then copy the file
 * to {@code validation/src/main/resources/mappings/mzTab-M-mapping.xml}.
 */
@Tag("network")
public class BundledMappingSyncTest {

    static final URI UPSTREAM = URI.create(
        "https://raw.githubusercontent.com/HUPO-PSI/mzTab-M/main/schema/mzTab_2_1-M_mapping.xml");

    @Test
    public void theBundledMappingIsTheMzTabM21Mapping() throws IOException, InterruptedException {
        String bundled;
        try (InputStream in = BundledMappingSyncTest.class.getResourceAsStream("/mappings/mzTab-M-mapping.xml")) {
            assertNotNull(in, "the bundled mapping");
            bundled = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(UPSTREAM)
            .timeout(Duration.ofMinutes(1)).GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(200, response.statusCode(), () -> "GET " + UPSTREAM);

        assertEquals(normalized(response.body()), normalized(bundled),
            "validation/src/main/resources/mappings/mzTab-M-mapping.xml differs from " + UPSTREAM
            + ": change the rules in HUPO-PSI/mzTab-M first, then copy that file here.");
    }

    /** Line endings may differ with the checkout. */
    private static String normalized(String xml) {
        return xml.replace("\r\n", "\n");
    }
}
