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
package org.lifstools.mztab2.cvmapping;

import org.lifstools.mztab2.cvmapping.local.ResolvedVocabulary;
import org.lifstools.mztab2.cvmapping.local.VocabularyResolver;
import org.lifstools.mztab2.model.Parameter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.utilities.ols.web.service.client.OLSClient;
import uk.ac.ebi.pride.utilities.ols.web.service.config.OLSWsConfig;
import uk.ac.ebi.pride.utilities.ols.web.service.model.Identifier;

/**
 * Abstraction over OLSClient to autoconvert Terms to Parameters and to allow
 * easy matching of Parameters against parent terms and their children.
 *
 * @author nilshoffmann
 */
@Slf4j
public class CvParameterLookupService {

    /** Builds the OLS client on first use, for the OLS-only queries. */
    private final Supplier<OLSClient> clientFactory;
    private OLSClient client;
    private final AncestorSource source;
    private final Map<Parameter, List<Parameter>> childCache;
    private final Map<Parameter, List<Parameter>> parentCache;
    private final Map<String, Boolean> descendantsCache = new java.util.concurrent.ConcurrentHashMap<>();

    private static <K, V> Map<K, V> lruCache(final int maxSize) {
        return new LinkedHashMap<K, V>(maxSize * 4 / 3, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > maxSize;
            }
        };
    }

    /**
     * The host name and base path of the EBI OLS4 service. The OLS client
     * adds the protocol and the "/api/…" paths.
     */
    public static final String OLS_HOST = "www.ebi.ac.uk/ols4";

    /**
     * Returns the default configuration for the EBI OLS4 service.
     * @return the OLS4 configuration
     */
    public static OLSWsConfig defaultConfig() {
        return new OLSWsConfig(OLS_HOST);
    }

    /**
     * Create a new instance of the lookup service with default OLS configuration.
     */
    public CvParameterLookupService() {
        this(defaultConfig());
    }

    /**
     * Create a new instance of the lookup service with a custom OLSClient.
     * @param client the custom OLS client
     */
    public CvParameterLookupService(OLSClient client) {
        this(() -> client, new OlsAncestorSource(client));
        this.client = client;
    }

    /**
     * Create a new instance of the lookup service that gets ancestors from the given source.
     * Children, and parents up to a given depth, are still resolved through
     * OLS with the default configuration; that OLS client is built when
     * first needed. The semantic validation asks for all ancestors only, so
     * it reaches no OLS through this service.
     * @param source the source of ancestors
     */
    public CvParameterLookupService(AncestorSource source) {
        this(() -> new OLSClient(defaultConfig()), source);
    }

    private CvParameterLookupService(Supplier<OLSClient> clientFactory, AncestorSource source) {
        this.clientFactory = clientFactory;
        this.source = source;
        this.childCache = lruCache(4096);
        this.parentCache = lruCache(4096);
    }

    /**
     * Create a new instance of the lookup service with a custom OLSWsConfig configuration.
     * @param config the custom configuration
     */
    public CvParameterLookupService(OLSWsConfig config) {
        this(new OLSClient(config));
    }
    
    /**
     * The messages of the source about the vocabulary versions it used:
     * Warn-3018 to Warn-3023, Info-3022 and Warn-3025, for a {@link VocabularyResolver}.
     * A vocabulary that cannot be had is not among them: it is thrown as a
     * {@link org.lifstools.mztab2.cvmapping.local.VocabularyUnavailableException}.
     *
     * @return the messages so far, in the order they arose; empty for OLS
     */
    public List<MZTabError> sourceMessages() {
        return source instanceof VocabularyResolver resolver ? resolver.messages() : List.of();
    }

    /**
     * The vocabularies the source used, for a {@link VocabularyResolver}.
     *
     * @return the vocabularies so far, in the order they were resolved; empty
     * for OLS
     */
    public List<ResolvedVocabulary> resolvedVocabularies() {
        return source instanceof VocabularyResolver resolver ? resolver.resolved() : List.of();
    }

    /** The source of ancestors, for tests. */
    AncestorSource source() {
        return source;
    }

    /** True once an OLS client was given or built, for tests. */
    synchronized boolean hasOlsClient() {
        return client != null;
    }

    private synchronized OLSClient client() {
        if (client == null) {
            client = clientFactory.get();
        }
        return client;
    }

    /**
     * Clears all query result caches (parent and child).
     */
    public void clearCaches() {
        this.childCache.clear();
        this.parentCache.clear();
        this.descendantsCache.clear();
    }

    /**
     * Resolve all parents of parameter up to an arbitrary depth (actually height, since we go from bottom to top).
     * Use at your own risk, the OLS service may terminate your connection if the response is too large or takes too long.
     * @param parameter the parameter to start from
     * @return a list of all parent parameters for the given parameter
     * @throws org.springframework.web.client.HttpClientErrorException on http related errors
     */
    public List<Parameter> resolveParents(Parameter parameter) throws org.springframework.web.client.HttpClientErrorException {
        return resolveParents(parameter, -1);
    }

    /**
     * Resolve all parents of a parameter up to a given maximum depth (1 meaning the immediate parents, -1 meaning all).
     * @param parameter the parameter to start from
     * @param levels maximum levels to query
     * @return a list of all parent parameters for the given parameter
     * @throws org.springframework.web.client.HttpClientErrorException on http related errors
     */
    public List<Parameter> resolveParents(Parameter parameter, int levels) throws org.springframework.web.client.HttpClientErrorException {
        if (parameter.getCvAccession() == null || parameter.getCvLabel() == null) {
            throw new IllegalArgumentException(
                "Parameter must provide cvAccession and cvLabel!");
        }
        if(parentCache.containsKey(parameter)) {
            log.debug("Cache hit for parameter "+parameter+" in parent cache!");
            return parentCache.get(parameter);
        }
        List<Parameter> parents;
        if (levels == -1) {
            parents = source.ancestors(parameter);
        } else {
            Identifier ident = new Identifier(parameter.getCvAccession(),
                Identifier.IdentifierType.OBO);
            parents = client().getTermParents(ident, parameter.getCvLabel(), levels).
                stream().
                map(CvMappingUtils::asParameter).
                collect(Collectors.toList());
        }
        parentCache.put(parameter, parents);
        return parents;
    }

    /**
     * Resolve all children of a parameter up to a given maximum depth (1 meaning immediate children, -1 meaning all).
     * @param parameter the parameter to start from
     * @param levels maximum levels to query
     * @return a list of all child parameters for the given parameter
     * @throws org.springframework.web.client.HttpClientErrorException on http related errors
     */
    public List<Parameter> resolveChildren(Parameter parameter, int levels) throws org.springframework.web.client.HttpClientErrorException {
        if (parameter.getCvAccession() == null || parameter.getCvLabel() == null) {
            throw new IllegalArgumentException(
                "Parameter must provide cvAccession and cvLabel!");
        }
        if(childCache.containsKey(parameter)) {
            log.debug("Cache hit for parameter "+parameter+" in child cache!");
            return childCache.get(parameter);
        }
        Identifier ident = new Identifier(parameter.getCvAccession(),
            Identifier.IdentifierType.OBO);
        List<Parameter> children = client().getTermChildren(ident, parameter.getCvLabel(), levels).
            stream().
            map(CvMappingUtils::asParameter).
            collect(Collectors.toList());
        childCache.put(parameter, children);
        return children;
    }

    /**
     * Resolve all children of a parameter up to an arbitrary depth.
     * Use at your own risk, the OLS service may terminate your connection if the response is too large or takes too long.
     * @param parameter the parameter to start from
     * @return a list of all child parameters for the given parameter
     * @throws org.springframework.web.client.HttpClientErrorException on http related errors
     */
    public List<Parameter> resolveChildren(Parameter parameter) throws org.springframework.web.client.HttpClientErrorException {
        return resolveChildren(parameter, -1);
    }

    /**
     * Whether a term has descendants in its vocabulary, e.g. false for
     * {@code MS:1000511} (ms level). A mapping rule term with
     * {@code useTerm="false"} that has none is allowed itself, as it would
     * otherwise allow nothing (#457).
     *
     * @param term the term, with cvLabel and cvAccession
     * @return whether the term has descendants; true if the source cannot
     * tell
     */
    public boolean hasDescendants(Parameter term) {
        String key = term.getCvLabel() + "|" + term.getCvAccession();
        Boolean cached = descendantsCache.get(key);
        if (cached != null) {
            return cached;
        }
        boolean has;
        try {
            has = source.hasDescendants(term).orElse(true);
        } catch (RuntimeException e) {
            log.debug("Cannot tell whether {} has descendants: {}", term.getCvAccession(), e.getMessage());
            has = true;
        }
        descendantsCache.put(key, has);
        return has;
    }

    /**
     * Compares two parameters for their parent to child relationship. The result can be one of: IDENTICAL, if parent and potential child are the same node,
     * CHILD_OF, if potentialChild is a child of parent (at least 1 level away), or NOT_RELATED, if there is no path from child to parent.
     * @param parent the parent term to start from
     * @param potentialChild the potential child term to check against parent
     * @return the comparison result
     * @throws org.springframework.web.client.HttpClientErrorException on http related errors
     */
    public ParameterComparisonResult isChildOfOrSame(Parameter parent,
        Parameter potentialChild) throws org.springframework.web.client.HttpClientErrorException {
        if (parent.getCvAccession().
            toUpperCase().
            equals(potentialChild.getCvAccession().
                toUpperCase())) {
            return ParameterComparisonResult.IDENTICAL;
        }
        List<Parameter> parentsOf = resolveParents(potentialChild);
        boolean result = parentsOf.stream().
            anyMatch((potentialParent) ->
            {
                return CvMappingUtils.isEqualTo(potentialParent, parent);
            });
        if (result) {
            return ParameterComparisonResult.CHILD_OF;
        }
        return ParameterComparisonResult.NOT_RELATED;
    }

}
