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
package org.lifstools.mztab2.validation.handlers;

import info.psidev.cvmapping.CvMappingRule;
import info.psidev.cvmapping.CvTerm;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.lifstools.mztab2.cvmapping.CvMappingUtils;
import org.lifstools.mztab2.cvmapping.RuleEvaluationResult;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.validation.CvTermValidationHandler;
import uk.ac.ebi.pride.jmztab2.utils.errors.CrossCheckErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Checks {@code CvTerm/@isRepeatable="false"} (#456), applied to one element
 * of the rule's scope, e.g. one {@code instrument[n]}: a rule term that is
 * not repeatable may allow at most one parameter of the element. A parameter
 * counts toward every rule term that allows it, a child for a term with
 * {@code allowChildren}. A term allowing more than one is a
 * CvTermNotRepeatable (3026), once per element and term, at the element.
 *
 * <p>The specification sets no limit per term: only the mapping does. So the
 * message is at most a warning, Warn-3026 for a MUST or SHOULD rule and
 * Info-3026 for a MAY rule. Fields that the specification defines as lists,
 * e.g. sample[1-n]-species[1-n], are not checked, whatever the mapping says
 * ({@link SpecRequirements#isListField}).</p>
 *
 * @author nilshoffmann
 */
public class RepeatedTermValidationHandler implements CvTermValidationHandler {

    @Override
    public List<ValidationMessage> handleParameters(RuleEvaluationResult result,
        boolean errorOnTermNotInRule) {
        final List<ValidationMessage> messages = new ArrayList<>();
        CvMappingRule rule = result.getRule();
        if (result.getMatchedTerms() == null || SpecRequirements.isListField(rule)) {
            return messages;
        }
        // by rule term, in the rule's order: the accessions it allows
        Map<CvTerm, List<String>> byTerm = new LinkedHashMap<>();
        for (int i = 0; i < result.getMatchedTerms().size(); i++) {
            List<CvTerm> terms = result.getMatchedTerms().get(i);
            if (terms == null) {
                continue;
            }
            String accession = result.getFilteredSelection().get(i).getValue().
                getCvAccession();
            for (CvTerm term : terms) {
                if (!term.isIsRepeatable()) {
                    byTerm.computeIfAbsent(term, t -> new ArrayList<>()).add(accession);
                }
            }
        }
        MZTabErrorType type = rule.getRequirementLevel() == CvMappingRule.RequirementLevel.MAY
            ? MZTabErrorType.forLevel(MZTabErrorType.Category.CrossCheck,
                MZTabErrorType.Level.Info, "CvTermNotRepeatable")
            : CrossCheckErrorType.CvTermNotRepeatable;
        for (Map.Entry<CvTerm, List<String>> entry : byTerm.entrySet()) {
            if (entry.getValue().size() < 2) {
                continue;
            }
            CvTerm term = entry.getKey();
            //The cv term "{0}" or its children may be reported only once for "{1}", but {2} parameters were reported: "{3}". Allowed terms are defined in {4}.
            MZTabError error = new MZTabError(type, -1,
                term.getTermAccession() + " (" + term.getTermName() + ")",
                RuleMessages.elementPath(rule, result.getScope()),
                String.valueOf(entry.getValue().size()),
                String.join(", ", entry.getValue()),
                CvMappingUtils.niceToString(rule));
            messages.add(RuleMessages.atScope(error, result.getScope(), rule));
        }
        return messages;
    }
}
