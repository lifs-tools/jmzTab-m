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

import java.util.ArrayList;
import java.util.List;
import org.lifstools.mztab2.cvmapping.RuleEvaluationResult;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.validation.CvTermValidationHandler;

/**
 * Implements 'OR' logic, meaning alternative possible terms or term roots for
 * an object may be present.
 *
 * <p>Any of the rule terms (or, where allowed, their children) satisfies the
 * rule. Applied to one element of the rule's scope (#455), there is nothing
 * left to report here: an element without a cv parameter is reported by
 * {@link EmptyRuleHandler}, and an element whose cv parameters no rule term
 * allows is reported, per parameter, by
 * {@link ExtraParametersValidationHandler}.</p>
 *
 * @author nilshoffmann
 */
public class OrValidationHandler implements CvTermValidationHandler {

    @Override
    public List<ValidationMessage> handleParameters(RuleEvaluationResult result,
        boolean errorOnTermNotInRule) {
        return new ArrayList<>();
    }
}
