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

import info.psidev.cvmapping.CvTerm;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.commons.jxpath.Pointer;
import org.apache.commons.lang3.tuple.Pair;
import org.lifstools.mztab2.cvmapping.CvMappingUtils;
import static org.lifstools.mztab2.cvmapping.CvMappingUtils.toErrorLevel;
import org.lifstools.mztab2.cvmapping.RuleEvaluationResult;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.validation.CvTermValidationHandler;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Implements 'XOR' logic, meaning mutually exclusive alternative possible terms or term roots for
 * an object are allowed.
 *
 * <p>Applied to one element of the rule's scope (#455), e.g. one
 * {@code database[n]}: the allowed parameters of the element must all be
 * allowed by one and the same rule term. Two parameters that only different
 * rule terms allow are a CvTermXor (3011, at the rule's requirement level),
 * at the element. Two different children of the same rule term are not: XOR
 * counts rule terms, not accessions; whether a term may be repeated is
 * {@code isRepeatable}'s concern ({@link RepeatedTermValidationHandler}).
 * Parameters that no rule term allows are reported by
 * {@link ExtraParametersValidationHandler}, an element without any by
 * {@link EmptyRuleHandler}.</p>
 *
 * @author nilshoffmann
 */
public class XorValidationHandler implements CvTermValidationHandler {

    @Override
    public List<ValidationMessage> handleParameters(RuleEvaluationResult result,
        boolean errorOnTermNotInRule) {
        // xor logic means, if one of the defined terms or its children is set, none of the others is allowed
        final List<ValidationMessage> messages = new ArrayList<>();
        if (result.getMatchedTerms() == null) {
            return messages;
        }
        Set<CvTerm> common = null;
        Set<String> accessions = new LinkedHashSet<>();
        for (int i = 0; i < result.getMatchedTerms().size(); i++) {
            List<CvTerm> terms = result.getMatchedTerms().get(i);
            if (terms == null || terms.isEmpty()) {
                continue;
            }
            Pair<Pointer, Parameter> pair = result.getFilteredSelection().get(i);
            accessions.add(pair.getValue().getCvAccession());
            if (common == null) {
                common = new LinkedHashSet<>(terms);
            } else {
                common.retainAll(terms);
            }
        }
        if (common == null || !common.isEmpty()) {
            return messages;
        }
        //Only one of the provided cv terms for "{1}" {0} be reported. You defined terms "{2}". Allowed terms are defined in rule "{3}".
        MZTabErrorType xorErrorType = MZTabErrorType.forLevel(
            MZTabErrorType.Category.CrossCheck,
            toErrorLevel(result.getRule().
                getRequirementLevel()), "CvTermXor");
        MZTabError error = new MZTabError(xorErrorType, -1,
            result.getRule().
                getRequirementLevel().
                value(), RuleMessages.elementPath(result.getRule(), result.getScope()),
            String.join(", ", accessions),
            CvMappingUtils.niceToString(result.getRule()));
        messages.add(RuleMessages.atScope(error, result.getScope(), result.getRule()));
        return messages;
    }
}
