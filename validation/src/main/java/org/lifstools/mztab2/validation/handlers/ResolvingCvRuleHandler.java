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
package org.lifstools.mztab2.validation.handlers;

import org.lifstools.mztab2.cvmapping.CvMappingUtils;
import org.lifstools.mztab2.cvmapping.CvParameterLookupService;
import org.lifstools.mztab2.cvmapping.ParameterComparisonResult;
import org.lifstools.mztab2.cvmapping.RuleEvaluationResult;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.validation.CvRuleHandler;
import info.psidev.cvmapping.CvMappingRule;
import info.psidev.cvmapping.CvTerm;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.jxpath.Pointer;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Implements resolution of cv parameters using the provided lookup service.
 *
 * <p>Every parameter of the filtered selection is recorded as found, once per
 * accession, and each rule term decides whether it also allows it, so that a
 * term no rule term allows is reported, also the root of a rule term with
 * {@code useTerm="false"} and any term in a rule with only exact terms
 * (#457); these two are reported at most as a warning, as the check before
 * did not see them (the result's capped parameters). A
 * {@code useTerm="false"} term without descendants is allowed itself. The
 * rule terms that allow each parameter are kept in the result, for the
 * per-element checks (AND, XOR).</p>
 * @author nilshoffmann
 */
@Slf4j
public class ResolvingCvRuleHandler implements CvRuleHandler {

    private final CvParameterLookupService client;

    public ResolvingCvRuleHandler(CvParameterLookupService client) {
        this.client = client;
    }

    @Override
    public RuleEvaluationResult handleRule(CvMappingRule rule,
        List<Pair<Pointer, Parameter>> filteredSelection) {

        final Map<String, Parameter> allowedParameters = new LinkedHashMap<>();
        final Map<String, Pair<Pointer, Parameter>> foundParameters = new LinkedHashMap<>();

        log.debug("Evaluating rule " + rule.getId() + " on " + rule.
            getCvElementPath());
        if (rule.getCvTermsCombinationLogic() == CvMappingRule.CvTermsCombinationLogic.AND) {
            if (rule.getCvTerm().
                size() > 1) {
                for (CvTerm term : rule.getCvTerm()) {
                    if (term.isAllowChildren()) {
                        throw new IllegalArgumentException(
                            CvMappingUtils.niceToString(rule) + " uses 'AND' combination logic with multiple CvTerms and allowChildren=true! Please change to OR or XOR logic!");
                    }
                }
            }
        }
        // each parameter is recorded as found once, whatever the rule terms
        // are, and every rule term decides whether it also allows it (#457)
        final List<List<CvTerm>> matchedTerms = new ArrayList<>(filteredSelection.size());
        // by cv label and accession: a term is looked up once per rule
        final Map<String, Match> byTerm = new HashMap<>();
        // accessions that only the per-term check finds not allowed (#457)
        final Set<String> capped = new HashSet<>();
        for (Pair<Pointer, Parameter> pair : filteredSelection) {
            String accession = pair.getValue().
                getCvAccession().
                toUpperCase();
            Match match = byTerm.computeIfAbsent(pair.getValue().
                getCvLabel().toUpperCase() + "|" + accession,
                key -> matchedTerms(rule, pair));
            List<CvTerm> matched = match.terms();
            if (!match.checked()) {
                capped.add(accession);
            }
            matchedTerms.add(matched);
            foundParameters.putIfAbsent(accession, pair);
            if (!matched.isEmpty()) {
                allowedParameters.putIfAbsent(accession, CvMappingUtils.
                    asParameter(matched.get(0)));
            }
        }
        return new RuleEvaluationResult(rule, filteredSelection,
            allowedParameters, foundParameters, matchedTerms, null, capped);
    }

    /**
     * The rule terms that allow the parameter: a term with
     * {@code allowChildren} allows its children, and itself only with
     * {@code useTerm} or if it has no descendants (else it would allow
     * nothing, e.g. {@code MS:1000511}, ms level); a term without
     * {@code allowChildren} allows exactly itself. A term that
     * {@link SpecRequirements#alsoChildrenOf} corrects allows those children
     * as well.
     *
     * @return the terms, empty if none allows it
     */
    private Match matchedTerms(CvMappingRule rule,
        Pair<Pointer, Parameter> pair) {
        List<CvTerm> matched = new ArrayList<>();
        // whether a check before #457 would have found the parameter: a term
        // with allowChildren that is not the parameter's own term, or an
        // exact term that is
        boolean checked = false;
        for (CvTerm cvTerm : rule.getCvTerm()) {
            if (cvTerm.isAllowChildren()) {
                log.debug("Resolving children of " + cvTerm.
                    getTermAccession() + " against " + pair.getValue().
                        getCvAccession());
                try {
                    ParameterComparisonResult result = client.
                        isChildOfOrSame(CvMappingUtils.asParameter(cvTerm),
                            pair.getValue());
                    switch (result) {
                        case CHILD_OF:
                            log.debug(pair.getValue().
                                getCvAccession() + " is a child of " + cvTerm.
                                    getTermAccession());
                            matched.add(cvTerm);
                            checked = true;
                            break;
                        case IDENTICAL:
                            // the term itself is allowed with useTerm, or if
                            // it has no descendants to allow
                            if (cvTerm.isUseTerm()) {
                                log.debug(pair.getValue().
                                    getCvAccession() + " is identical to " + cvTerm.
                                        getTermAccession());
                                matched.add(cvTerm);
                                checked = true;
                            } else if (!client.hasDescendants(
                                CvMappingUtils.asParameter(cvTerm))) {
                                log.debug(cvTerm.getTermAccession()
                                    + " has no descendants, so it is allowed itself");
                                matched.add(cvTerm);
                            }
                            break;
                        case NOT_RELATED:
                            log.debug(pair.getValue().
                                getCvAccession() + " is not related to " + cvTerm.
                                    getTermAccession());
                            checked = true;
                            for (String parent : SpecRequirements.alsoChildrenOf(
                                rule, cvTerm)) {
                                Parameter corrected = CvMappingUtils.
                                    asParameter(cvTerm).cvAccession(parent).
                                    name(null);
                                if (client.isChildOfOrSame(corrected,
                                    pair.getValue())
                                    == ParameterComparisonResult.CHILD_OF) {
                                    log.debug(pair.getValue().getCvAccession()
                                        + " is a child of " + parent
                                        + ", which corrects " + cvTerm.getTermAccession());
                                    matched.add(cvTerm);
                                    break;
                                }
                            }
                            break;
                    }
                } catch (org.springframework.web.client.HttpClientErrorException ex) {
                    throw new IllegalArgumentException(
                        "Could not retrieve parents for cv with label '" + pair.
                            getValue().
                            getCvLabel() + "' and term accession '" + pair.
                            getValue().
                            getCvAccession() + "' at path " + pair.
                            getKey().
                            asPath() + "! Please check, whether the cv label and term accession in your file contain a typo or use lowercase/uppercase! Check https://www.ebi.ac.uk/ols/search?q=" + pair.
                            getValue().
                            getCvAccession() + " for details on the term!",
                        ex);
                }
            } else if (cvTerm.isUseTermName()) {
                throw new IllegalArgumentException(
                    "isUseTermName on cvTerm " + cvTerm + " is not supported for rule " + CvMappingUtils.
                        niceToString(rule) + " at path " + pair.
                    getKey().
                    asPath() + "!");
            } else if (cvTerm.getTermAccession().
                equalsIgnoreCase(pair.getValue().
                    getCvAccession())) {
                matched.add(cvTerm);
                checked = true;
            }
        }
        return new Match(matched, checked);
    }

    /**
     * The rule terms that allow a parameter, and whether a check before #457
     * would have found it at all; if not, a term not allowed is reported at
     * most as a warning.
     */
    private record Match(List<CvTerm> terms, boolean checked) {
    }

}
