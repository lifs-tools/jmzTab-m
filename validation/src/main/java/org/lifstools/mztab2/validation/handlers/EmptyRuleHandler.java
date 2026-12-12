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
import org.lifstools.mztab2.io.serialization.ParameterConverter;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.ValidationMessage;
import info.psidev.cvmapping.CvMappingRule;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.jxpath.Pointer;
import org.apache.commons.lang3.tuple.Pair;
import uk.ac.ebi.pride.jmztab2.utils.errors.CrossCheckErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Implements handling of rules that have no cv parameter match. Depending on
 * the requirement level, this may raise an Info, Warning or Error level
 * message.
 *
 * <p>The presence check runs on the values, without null values (a missing
 * single-valued property is selected as a null value) and without user
 * parameters (#454):</p>
 * <ul>
 * <li>no value at all: Error-3010 (MUST, for an element the specification
 * makes mandatory and not nullable), Warn-3010 (SHOULD) or Info-3010 (MAY,
 * and MUST for an element that is optional or nullable in the
 * specification), see {@link SpecRequirements#presenceLevel};</li>
 * <li>only user parameters: Warn-3007 for a MUST or SHOULD rule, as the
 * specification lets every parameter be a cv or a user parameter;
 * Error-3006 where the specification requires a cv parameter, nothing where
 * it asks for a user parameter, and nothing for a MAY rule, see
 * {@link SpecRequirements#userParameters}.</li>
 * </ul>
 * <p>A cv parameter whose term cannot be looked up (malformed) counts as a
 * value; it is reported on its own (Error-3016).</p>
 *
 * @author nilshoffmann
 */
@Slf4j
public class EmptyRuleHandler {

    /**
     * The presence check for the whole file.
     *
     * @param rule the rule
     * @param selection the selection of the rule's element path, with null
     * values and user parameters
     * @return the messages, empty if the selection has a cv parameter
     */
    public List<ValidationMessage> handleRule(CvMappingRule rule,
            List<Pair<Pointer, Parameter>> selection) {
        return handleElement(rule, null, selection);
    }

    /**
     * The presence check for one element of the rule's scope (#455).
     *
     * @param rule the rule
     * @param scope the element of the rule's scope, e.g. the pointer to
     * /metadata/sample[2]; null for the whole file
     * @param selection the element's selection of the rule's element path,
     * with null values and user parameters
     * @return the messages, empty if the selection has a cv parameter
     */
    public List<ValidationMessage> handleElement(CvMappingRule rule,
            Pointer scope, List<Pair<Pointer, Parameter>> selection) {
        MZTabError error = missing(rule, scope, selection);
        if (error == null) {
            return new ArrayList<>();
        }
        return Arrays.asList(RuleMessages.atScope(error, scope, rule));
    }

    /**
     * The error for an element without a cv parameter, as described for the
     * class, without location.
     *
     * @param rule the rule
     * @param scope the element of the rule's scope; null for the whole file
     * @param selection the element's selection of the rule's element path
     * @return the error, or null if the selection has a cv parameter or
     * (for a MAY rule) a user parameter
     */
    public MZTabError missing(CvMappingRule rule, Pointer scope,
            List<Pair<Pointer, Parameter>> selection) {
        boolean anyValue = false;
        for (Pair<Pointer, Parameter> pair : selection) {
            Parameter p = pair.getValue();
            if (p == null) {
                continue;
            }
            anyValue = true;
            if (p.getCvAccession() != null && !p.getCvAccession().isEmpty()) {
                return null;
            }
        }
        String path = RuleMessages.elementPath(rule, scope);
        if (!anyValue) {
            log.debug(
                    "Evaluating rule " + rule.getId() + " on " + path
                    + " did not yield any selected elements!");
            switch (SpecRequirements.presenceLevel(rule)) {
                case MAY:
                    return new MZTabError(
                            CrossCheckErrorType.RulePointerObjectNullOptional, -1,
                            path, rule.getId(), "optional",
                            CvMappingUtils.niceToString(rule));
                case SHOULD:
                    return new MZTabError(
                            CrossCheckErrorType.RulePointerObjectNullRecommended, -1,
                            path, rule.getId(), "recommended",
                            CvMappingUtils.niceToString(rule));
                case MUST:
                    //The object "{0}" accessed by {1} is {2}, but was null or empty. Allowed terms are defined in {3}
                    return new MZTabError(
                            CrossCheckErrorType.RulePointerObjectNullRequired, -1,
                            path, rule.getId(), "required",
                            CvMappingUtils.niceToString(rule));
                default:
                    throw unknownLevel(rule);
            }
        }
        // only user parameters
        log.debug("Rule " + rule.getId() + " on " + path
            + " selected only user parameters");
        switch (SpecRequirements.userParameters(rule)) {
            case ACCEPT:
                return null;
            case WARN:
                return new MZTabError(CrossCheckErrorType.CvTermRecommended, -1,
                        ruleTerms(rule), path, CvMappingUtils.niceToString(rule));
            case ERROR:
                return new MZTabError(CrossCheckErrorType.CvTermRequired, -1,
                        ruleTerms(rule), path, CvMappingUtils.niceToString(rule));
            default:
                throw new IllegalStateException("Unknown user parameter policy for rule " + rule.getId());
        }
    }

    /**
     * Whether the error is about a missing value (3010), not about user
     * parameters.
     *
     * @param error an error of {@link #missing}
     * @return true for a missing value
     */
    public static boolean isMissingValue(MZTabError error) {
        MZTabErrorType type = error.getType();
        return type == CrossCheckErrorType.RulePointerObjectNullOptional
            || type == CrossCheckErrorType.RulePointerObjectNullRecommended
            || type == CrossCheckErrorType.RulePointerObjectNullRequired;
    }

    private static String ruleTerms(CvMappingRule rule) {
        String separator = rule.getCvTermsCombinationLogic() == CvMappingRule.CvTermsCombinationLogic.AND
            ? " and " : " or ";
        return rule.getCvTerm().
            stream().
            map(term -> new ParameterConverter().convert(CvMappingUtils.asParameter(term))).
            collect(Collectors.joining(separator));
    }

    private static IllegalArgumentException unknownLevel(CvMappingRule rule) {
        return new IllegalArgumentException(
                "Unknown requirement level value: " + rule.
                        getRequirementLevel() + "! Supported are: " + Arrays.
                        toString(CvMappingRule.RequirementLevel.
                                values()));
    }

}
