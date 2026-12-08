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
package org.lifstools.mztab2.cvmapping;

import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

/**
 * The 404 of an {@link AncestorSource} that knows which release it looked
 * the term up in. Its body reads "{@code <accession> is not a term of
 * <vocabulary>}".
 */
public class TermNotFoundException extends HttpClientErrorException {

    private static final long serialVersionUID = 1L;

    private final String accession;
    private final String vocabulary;

    /**
     * @param accession the term's accession, as asked
     * @param vocabulary the vocabulary and release looked in, e.g. "MS 4.1.2
     * (used instead of the declared 4.0.9)"
     */
    public TermNotFoundException(String accession, String vocabulary) {
        super(HttpStatus.NOT_FOUND, "Not Found", new HttpHeaders(),
            (accession + " is not a term of " + vocabulary).getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        this.accession = accession;
        this.vocabulary = vocabulary;
    }

    /**
     * @return the term's accession, as asked
     */
    public String accession() {
        return accession;
    }

    /**
     * @return the vocabulary and release the term was looked up in
     */
    public String vocabulary() {
        return vocabulary;
    }
}
