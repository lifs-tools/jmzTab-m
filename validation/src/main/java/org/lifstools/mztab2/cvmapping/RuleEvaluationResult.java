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

import org.lifstools.mztab2.model.Parameter;
import info.psidev.cvmapping.CvMappingRule;
import info.psidev.cvmapping.CvTerm;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Value;
import org.apache.commons.jxpath.Pointer;
import org.apache.commons.lang3.tuple.Pair;
import org.lifstools.mztab2.model.ValidationMessage;

/**
 * Captures results of applying a rule to a parameter selection.
 *
 * <p>A result is for the whole file, or for one element of the rule's
 * {@code scopePath} (e.g. {@code sample[2]} or one table row), see
 * {@link #forScope(Pointer, List)}; its scope is then that
 * element.</p>
 *
 * @author nilshoffmann
 */
@Value
@AllArgsConstructor
public class RuleEvaluationResult {

    private final CvMappingRule rule;
    private final List<Pair<Pointer, Parameter>> filteredSelection;
    /**
     * The parameters that a rule term allows, by the parameter's accession
     * (upper case); the value is the first rule term that allows it.
     */
    private final Map<String, Parameter> allowedParameters;
    /**
     * Every cv parameter of the filtered selection whose term could be looked
     * up, once per accession (upper case), whether a rule term allows it or
     * not.
     */
    private final Map<String, Pair<Pointer, Parameter>> foundParameters;
    /**
     * The messages of the rule handler itself, e.g. Error-3024 for a term
     * that cannot be looked up; such a term is in neither map.
     */
    private final List<ValidationMessage> messages;
    /**
     * For each parameter of the filtered selection, in the same order, the
     * rule terms that allow it (empty if none), or null if its term could not
     * be looked up. Null if the rule handler does not record them.
     */
    private final List<List<CvTerm>> matchedTerms;
    /**
     * The element of the rule's scope this result is for, e.g. the pointer to
     * {@code /metadata/sample[2]}; null for a result for the whole file.
     */
    private final Pointer scope;
    /**
     * The accessions (upper case) of found parameters that only the per-term
     * check of #457 finds not allowed: a rule term's own accession where the
     * term has {@code useTerm="false"}, or a term outside a rule whose terms
     * do not allow children. A term not allowed is reported for these at most
     * as a warning (3005/3009).
     */
    private final Set<String> cappedParameters;

    /**
     * A result without messages of the rule handler.
     *
     * @param rule the rule
     * @param filteredSelection the selection the rule was applied to
     * @param allowedParameters the allowed parameters, by accession
     * @param foundParameters the found parameters, by accession
     */
    public RuleEvaluationResult(CvMappingRule rule, List<Pair<Pointer, Parameter>> filteredSelection,
        Map<String, Parameter> allowedParameters, Map<String, Pair<Pointer, Parameter>> foundParameters) {
        this(rule, filteredSelection, allowedParameters, foundParameters, List.of());
    }

    /**
     * A result for the whole file, without the rule terms per parameter.
     *
     * @param rule the rule
     * @param filteredSelection the selection the rule was applied to
     * @param allowedParameters the allowed parameters, by accession
     * @param foundParameters the found parameters, by accession
     * @param messages the messages of the rule handler
     */
    public RuleEvaluationResult(CvMappingRule rule, List<Pair<Pointer, Parameter>> filteredSelection,
        Map<String, Parameter> allowedParameters, Map<String, Pair<Pointer, Parameter>> foundParameters,
        List<ValidationMessage> messages) {
        this(rule, filteredSelection, allowedParameters, foundParameters, messages, null, null, Set.of());
    }

    /**
     * The result for one element of the rule's scope: the parameters at the
     * given indices of the filtered selection, with their rule terms. The
     * maps are rebuilt from these parameters; the rule handler's messages are
     * not repeated.
     *
     * @param element the element of the scope
     * @param indices the indices in the filtered selection of the
     * parameters that belong to the element
     * @return the result for the element
     */
    public RuleEvaluationResult forScope(Pointer element, List<Integer> indices) {
        List<Pair<Pointer, Parameter>> selection = new ArrayList<>(indices.size());
        List<List<CvTerm>> terms = matchedTerms == null ? null : new ArrayList<>(indices.size());
        Map<String, Parameter> allowed = new LinkedHashMap<>();
        Map<String, Pair<Pointer, Parameter>> found = new LinkedHashMap<>();
        for (int i : indices) {
            Pair<Pointer, Parameter> pair = filteredSelection.get(i);
            selection.add(pair);
            String accession = pair.getValue().getCvAccession().toUpperCase();
            if (terms != null) {
                List<CvTerm> matched = matchedTerms.get(i);
                terms.add(matched);
                if (matched == null) {
                    continue;
                }
                if (!matched.isEmpty()) {
                    allowed.putIfAbsent(accession, CvMappingUtils.asParameter(matched.get(0)));
                }
                found.putIfAbsent(accession, pair);
            } else {
                if (allowedParameters.containsKey(accession)) {
                    allowed.putIfAbsent(accession, allowedParameters.get(accession));
                }
                if (foundParameters.containsKey(accession)) {
                    found.putIfAbsent(accession, pair);
                }
            }
        }
        return new RuleEvaluationResult(rule, selection, allowed, found,
            Collections.emptyList(), terms, element, cappedParameters);
    }
}
