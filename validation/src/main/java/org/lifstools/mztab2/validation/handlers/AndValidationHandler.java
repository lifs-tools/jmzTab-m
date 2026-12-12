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

import info.psidev.cvmapping.CvMappingRule;
import info.psidev.cvmapping.CvTerm;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.lifstools.mztab2.cvmapping.CvMappingUtils;
import org.lifstools.mztab2.cvmapping.RuleEvaluationResult;
import org.lifstools.mztab2.io.serialization.ParameterConverter;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.validation.CvTermValidationHandler;
import uk.ac.ebi.pride.jmztab2.utils.errors.CrossCheckErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Implements 'AND' logic, meaning all alternative possible terms or term roots for
 * an object must occur.
 *
 * <p>Applied to one element of the rule's scope (#455): when the element
 * has a parameter that a rule term allows, each rule term that no parameter
 * of the element matches is reported, as Error-3006 (MUST), Warn-3007
 * (SHOULD) or Info-3008 (MAY). An element without any allowed parameter is
 * reported by {@link EmptyRuleHandler} (no cv parameter) or by
 * {@link ExtraParametersValidationHandler} (terms the rule does not allow)
 * instead.</p>
 *
 * @author nilshoffmann
 */
public class AndValidationHandler implements CvTermValidationHandler {

    @Override
    public List<ValidationMessage> handleParameters(RuleEvaluationResult result,
        boolean errorOnTermNotInRule) {
        final List<ValidationMessage> messages = new ArrayList<>();
        if (result.getMatchedTerms() == null) {
            return messages;
        }
        List<CvTerm> matched = result.getMatchedTerms().
            stream().
            filter(Objects::nonNull).
            flatMap(List::stream).
            toList();
        if (matched.isEmpty()) {
            return messages;
        }
        CvMappingRule rule = result.getRule();
        // all defined terms or children thereof need to appear
        for (CvTerm term : rule.getCvTerm()) {
            if (matched.contains(term)) {
                continue;
            }
            MZTabError error = new MZTabError(termMissing(rule), -1,
                new ParameterConverter().convert(CvMappingUtils.asParameter(term)),
                RuleMessages.elementPath(rule, result.getScope()),
                CvMappingUtils.niceToString(rule));
            messages.add(RuleMessages.atScope(error, result.getScope(), rule));
        }
        return messages;
    }

    /**
     * Error-3006 (MUST), Warn-3007 (SHOULD) or Info-3008 (MAY).
     *
     * @param rule the rule
     * @return the type for a rule term that is missing
     */
    static MZTabErrorType termMissing(CvMappingRule rule) {
        switch (rule.getRequirementLevel()) {
            case MAY:
                return CrossCheckErrorType.CvTermOptional;
            case SHOULD:
                return CrossCheckErrorType.CvTermRecommended;
            case MUST:
                return CrossCheckErrorType.CvTermRequired;
            default:
                throw new IllegalArgumentException(
                    "Unknown requirement level value: " + rule.
                        getRequirementLevel() + "! Supported are: " + java.util.Arrays.
                        toString(CvMappingRule.RequirementLevel.values()));
        }
    }
}
