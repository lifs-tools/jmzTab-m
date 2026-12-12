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
import org.apache.commons.jxpath.Pointer;
import org.lifstools.mztab2.cvmapping.CvMappingUtils;
import org.lifstools.mztab2.model.ValidationLocation;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.validation.ModelLocations;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * Turns errors raised by a CV mapping rule into validation messages with
 * location, rule id and the element and allowed terms of the suggested fix.
 *
 * @author nilshoffmann
 */
public final class RuleMessages {

    private RuleMessages() {
    }

    /**
     * For errors without a selected element: points at the metadata group or
     * table column that the rule addresses.
     */
    public static ValidationMessage atRulePath(MZTabError error, CvMappingRule rule) {
        return error.location(ModelLocations.ofRulePath(rule.
            getCvElementPath())).
            ruleId(rule.getId()).
            fixContext(ModelLocations.describeRulePath(rule.getCvElementPath()),
                CvMappingUtils.allowedTermsText(rule)).
            toValidationMessage();
    }

    /**
     * For errors about a selected element: points at that element.
     */
    public static ValidationMessage atPointer(MZTabError error, Pointer pointer,
        CvMappingRule rule) {
        ValidationLocation location = ModelLocations.ofPointer(pointer);
        return error.location(location).
            ruleId(rule.getId()).
            fixContext(ModelLocations.describe(location),
                CvMappingUtils.allowedTermsText(rule)).
            toValidationMessage();
    }

    /**
     * For errors about one element of the rule's scope, e.g. sample[2] or a
     * table row: points at that element, with the rule's property as element
     * path and column, e.g. sample[2] with /metadata/sample[2]/@species; the
     * fix names the element's key, e.g. sample[2]-species. Without an element
     * (null), as {@link #atRulePath(MZTabError, CvMappingRule)}.
     *
     * @param error the error
     * @param scope the element of the rule's scope, may be null
     * @param rule the rule
     * @return the message
     */
    public static ValidationMessage atScope(MZTabError error, Pointer scope,
        CvMappingRule rule) {
        if (scope == null) {
            return atRulePath(error, rule);
        }
        ValidationLocation location = ModelLocations.ofPointer(scope);
        ValidationLocation ofRule = ModelLocations.ofRulePath(rule.
            getCvElementPath());
        if (location.getSection() != null && location.getSection() == ofRule.
            getSection() && ofRule.getColumn() != null) {
            location.column(ofRule.getColumn());
        }
        location.elementPath(elementPath(rule, scope));
        return error.location(location).
            ruleId(rule.getId()).
            fixContext(describe(location, rule),
                CvMappingUtils.allowedTermsText(rule)).
            toValidationMessage();
    }

    /**
     * The rule's element path within one element of its scope, e.g.
     * /metadata/sample[2]/@species for the rule path /metadata/sample/@species
     * and the element /metadata/sample[2].
     *
     * @param rule the rule
     * @param scope the element of the rule's scope, may be null
     * @return the path; the rule's element path without an element, or if the
     * scope path does not lead to it
     */
    public static String elementPath(CvMappingRule rule, Pointer scope) {
        String path = rule.getCvElementPath();
        String scopePath = rule.getScopePath();
        if (scope == null || scopePath == null || !path.startsWith(scopePath + "/")) {
            return path;
        }
        return scope.asPath() + path.substring(scopePath.length());
    }

    /**
     * The key of the rule's property within the element, e.g. sample[2]-species
     * from sample[2] and the key pattern sample[n]-species; else the
     * description of the location.
     */
    private static String describe(ValidationLocation location,
        CvMappingRule rule) {
        String key = location.getMetadataKey();
        String pattern = ModelLocations.describeRulePath(rule.getCvElementPath());
        String scopePattern = rule.getScopePath() == null ? null
            : ModelLocations.describeRulePath(rule.getScopePath());
        if (key != null && pattern != null && scopePattern != null
            && pattern.startsWith(scopePattern)) {
            return key + pattern.substring(scopePattern.length());
        }
        return ModelLocations.describe(location);
    }

    /**
     * For errors about elements beyond those reported with a location: no
     * location, the fix names the number of further elements.
     */
    public static ValidationMessage onFurtherElements(MZTabError error, int count,
        CvMappingRule rule) {
        return error.ruleId(rule.getId()).
            fixContext(count + " further elements",
                CvMappingUtils.allowedTermsText(rule)).
            toValidationMessage();
    }
}
