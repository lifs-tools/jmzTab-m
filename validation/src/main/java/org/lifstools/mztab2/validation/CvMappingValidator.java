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
package org.lifstools.mztab2.validation;

import org.lifstools.mztab2.validation.Validator;
import org.lifstools.mztab2.cvmapping.CvMappingUtils;
import org.lifstools.mztab2.cvmapping.CvParameterLookupService;
import org.lifstools.mztab2.cvmapping.JxPathElement;
import org.lifstools.mztab2.cvmapping.RemoveUserParams;
import org.lifstools.mztab2.cvmapping.RuleEvaluationResult;
import org.lifstools.mztab2.io.serialization.ParameterConverter;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.validation.handlers.AndValidationHandler;
import org.lifstools.mztab2.validation.handlers.EmptyRuleHandler;
import org.lifstools.mztab2.validation.handlers.ExtraParametersValidationHandler;
import org.lifstools.mztab2.validation.handlers.OrValidationHandler;
import org.lifstools.mztab2.validation.handlers.RepeatedTermValidationHandler;
import org.lifstools.mztab2.validation.handlers.ResolvingCvRuleHandler;
import org.lifstools.mztab2.validation.handlers.RuleMessages;
import org.lifstools.mztab2.validation.handlers.SpecRequirements;
import org.lifstools.mztab2.validation.handlers.SharedParametersValidationHandler;
import org.lifstools.mztab2.validation.handlers.XorValidationHandler;
import info.psidev.cvmapping.CvMapping;
import info.psidev.cvmapping.CvMappingRule;
import java.io.File;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Unmarshaller;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.jxpath.JXPathContext;
import org.apache.commons.jxpath.Pointer;
import org.apache.commons.jxpath.ri.model.NodePointer;
import org.apache.commons.lang3.tuple.Pair;
import uk.ac.ebi.pride.jmztab2.utils.errors.CrossCheckErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * Validator implementation that uses a provided xml mapping file with rules for
 * required, recommended and optional CV parameters to assert that an mzTab
 * follows these rules.
 * 
 * First, all preValidators are run, then, the cv parameter validation is executed, before finally, 
 * the postValidators are run. Each validator can add validation messages to the output.
 *
 * @author nilshoffmann
 */
@Slf4j
@lombok.Builder()
public class CvMappingValidator implements Validator<MzTab> {

    private final CvMapping mapping;
    private final CvRuleHandler ruleHandler;
    private final boolean errorIfTermNotInRule;
    private final CvTermValidationHandler andHandler;
    private final CvTermValidationHandler orHandler;
    private final CvTermValidationHandler xorHandler;
    private final CvTermValidationHandler extraHandler;
    private final CvTermValidationHandler sharedHandler;
    /** Checks isRepeatable="false" per element (#456); null to skip it. */
    private final CvTermValidationHandler repeatHandler;
    private final EmptyRuleHandler emptyRuleHandler;
    private final RemoveUserParams cvTermSelectionHandler;
    private final List<Validator<MzTab>> preValidators = new LinkedList<>();
    private final List<Validator<MzTab>> postValidators = new LinkedList<>();

    /**
     * Create a new instance of CvMappingValidator. 
     * 
     * Uses a default instance of the {@link CvParameterLookupService}.
     * 
     * @param mappingFile the mapping file to use
     * @param errorIfTermNotInRule raise an error if a term is not defined within an otherwise matching rule for the element
     * @return a new CvMappingValidator instance
     * @throws JAXBException if errors occur during unmarshalling of the mapping xml file.
     */
    public static CvMappingValidator of(File mappingFile,
        boolean errorIfTermNotInRule) throws JAXBException {
        return of(mappingFile, new CvParameterLookupService(),
            errorIfTermNotInRule);
    }

    /**
     * Create a new instance of CvMappingValidator. 
     * 
     * Uses the provided {@link CvParameterLookupService}.
     * 
     * @param mappingFile the mapping file to use
     * @param client the ontology lookup service client
     * @param errorIfTermNotInRule raise an error if a term is not defined within an otherwise matching rule for the element
     * @return a new CvMappingValidator instance
     * @throws JAXBException if errors occur during unmarshalling of the mapping xml file.
     */
    public static CvMappingValidator of(File mappingFile,
        CvParameterLookupService client, boolean errorIfTermNotInRule) throws JAXBException {

        JAXBContext jaxbContext = JAXBContext.newInstance(CvMapping.class);
        Unmarshaller u = jaxbContext.createUnmarshaller();
        CvMapping mapping = (CvMapping) u.unmarshal(mappingFile);
        return new CvMappingValidator.CvMappingValidatorBuilder().mapping(
            mapping).
            ruleHandler(new ResolvingCvRuleHandler(client)).
            errorIfTermNotInRule(errorIfTermNotInRule).
            andHandler(new AndValidationHandler()).
            orHandler(new OrValidationHandler()).
            xorHandler(new XorValidationHandler()).
            extraHandler(new ExtraParametersValidationHandler()).
            sharedHandler(new SharedParametersValidationHandler()).
            repeatHandler(new RepeatedTermValidationHandler()).
            cvTermSelectionHandler(new RemoveUserParams()).
            emptyRuleHandler(new EmptyRuleHandler()).
            build();
    }

    /**
     * Add the provided validator implementation to the list of validators that run <b>first</b>.
     * @param preValidator the validator
     * @return an instance of this object
     */
    public CvMappingValidator withPreValidator(Validator<MzTab> preValidator) {
        preValidators.add(preValidator);
        return this;
    }

    /**
     * Add the provided validator implementation to the list of validators that run <b>last</b>.
     * @param postValidator the validator
     * @return an instance of this object
     */
    public CvMappingValidator withPostValidator(Validator<MzTab> postValidator) {
        postValidators.add(postValidator);
        return this;
    }

    /**
     * Create a new instance of CvMappingValidator. 
     * 
     * Uses a default instance of the {@link CvParameterLookupService}.
     * 
     * @param mappingFile the mapping file URL to use
     * @param errorIfTermNotInRule raise an error if a term is not defined within an otherwise matching rule for the element
     * @return a new CvMappingValidator instance
     * @throws JAXBException if errors occur during unmarshalling of the mapping xml file.
     */
    public static CvMappingValidator of(URL mappingFile,
        boolean errorIfTermNotInRule) throws JAXBException {
        return of(mappingFile, new CvParameterLookupService(),
            errorIfTermNotInRule);
    }

    /**
     * Create a new instance of CvMappingValidator. 
     * 
     * Uses the provided {@link CvParameterLookupService}.
     * 
     * @param mappingFile the mapping file URL to use
     * @param client the ontology lookup service client
     * @param errorIfTermNotInRule raise an error if a term is not defined within an otherwise matching rule for the element
     * @return a new CvMappingValidator instance
     * @throws JAXBException if errors occur during unmarshalling of the mapping xml file.
     */
    public static CvMappingValidator of(URL mappingFile,
        CvParameterLookupService client, boolean errorIfTermNotInRule) throws JAXBException {
        JAXBContext jaxbContext = JAXBContext.newInstance(CvMapping.class);
        Unmarshaller u = jaxbContext.createUnmarshaller();
        CvMapping mapping = (CvMapping) u.unmarshal(mappingFile);
        return new CvMappingValidator.CvMappingValidatorBuilder().mapping(
            mapping).
            ruleHandler(new ResolvingCvRuleHandler(client)).
            errorIfTermNotInRule(errorIfTermNotInRule).
            andHandler(new AndValidationHandler()).
            orHandler(new OrValidationHandler()).
            xorHandler(new XorValidationHandler()).
            extraHandler(new ExtraParametersValidationHandler()).
            sharedHandler(new SharedParametersValidationHandler()).
            repeatHandler(new RepeatedTermValidationHandler()).
            cvTermSelectionHandler(new RemoveUserParams()).
            emptyRuleHandler(new EmptyRuleHandler()).
            build();
    }

    /**
     * Create a new instance of CvMappingValidator. 
     * 
     * Uses the provided {@link CvParameterLookupService}.
     * 
     * @param mapping the cv mapping to use
     * @param client the ontology lookup service client
     * @param errorIfTermNotInRule raise an error if a term is not defined within an otherwise matching rule for the element
     * @return a new CvMappingValidator instance
     */
    public static CvMappingValidator of(CvMapping mapping,
        CvParameterLookupService client,
        boolean errorIfTermNotInRule) {
        return new CvMappingValidator.CvMappingValidatorBuilder().mapping(
            mapping).
            ruleHandler(new ResolvingCvRuleHandler(client)).
            errorIfTermNotInRule(errorIfTermNotInRule).
            andHandler(new AndValidationHandler()).
            orHandler(new OrValidationHandler()).
            xorHandler(new XorValidationHandler()).
            extraHandler(new ExtraParametersValidationHandler()).
            sharedHandler(new SharedParametersValidationHandler()).
            repeatHandler(new RepeatedTermValidationHandler()).
            cvTermSelectionHandler(new RemoveUserParams()).
            emptyRuleHandler(new EmptyRuleHandler()).
            build();
    }

    @Override
    public List<ValidationMessage> validate(MzTab mzTab) {
        final List<ValidationMessage> messages = new LinkedList<>();
        log.debug("Applying {} pre validation steps.", preValidators.size());
        preValidators.stream().
            forEach((validator) ->
            {
                messages.addAll(guarded(validator, mzTab));
            });
        // Always run once here; the factories no longer also register it as a
        // pre validator, which reported every undefined cv twice.
        messages.addAll(guarded(new CvDefinitionValidationHandler(), mzTab));
        JXPathContext context = JXPathContext.newContext(mzTab);
        log.debug("Applying {} cv rule mapping steps.", mapping.
            getCvMappingRuleList().
            getCvMappingRule().
            size());
        for (CvMappingRule rule : mapping.getCvMappingRuleList().
            getCvMappingRule()) {
            long ruleStart = System.nanoTime();
            List<ValidationMessage> ruleMessages = handleRule(context, rule,
                errorIfTermNotInRule);
            messages.addAll(ruleMessages);
            log.debug("Rule {}: {} messages, {} ms", rule.getId(), ruleMessages.
                size(), (System.nanoTime() - ruleStart) / 1_000_000);
        }
        log.debug("Applying {} post validation steps.", postValidators.size());
        postValidators.stream().
            forEach((validator) ->
            {
                messages.addAll(guarded(validator, mzTab));
            });
        return messages;
    }

    /**
     * Runs a pre or post validator; an exception in it is reported as an
     * error instead of ending the whole semantic validation.
     */
    private static List<ValidationMessage> guarded(Validator<MzTab> validator,
        MzTab mzTab) {
        try {
            return validator.validate(mzTab);
        } catch (RuntimeException re) {
            log.warn("Validator {} failed: {}", validator.getClass().
                getSimpleName(), re.toString());
            log.debug("Validator failure", re);
            return List.of(new MZTabError(
                CrossCheckErrorType.SemanticValidationException, -1,
                validator.getClass().
                    getSimpleName() + ": " + re.getMessage()).
                toValidationMessage());
        }
    }

    /**
     * Applies one rule. An exception while applying it is reported as an
     * error of that rule, after the messages it produced so far, so that the
     * other rules still run.
     */
    private List<ValidationMessage> handleRule(JXPathContext context,
        CvMappingRule rule, boolean errorOnTermNotInRule) {
        final List<ValidationMessage> messages = new ArrayList<>();
        try {
            applyRule(context, rule, errorOnTermNotInRule, messages);
        } catch (RuntimeException re) {
            log.warn("Rule {} could not be applied: {}", rule.getId(), re.
                toString());
            log.debug("Rule failure", re);
            messages.add(RuleMessages.atRulePath(new MZTabError(
                CrossCheckErrorType.SemanticValidationException, -1, re.
                    getMessage()), rule));
        }
        return messages.isEmpty() ? Collections.emptyList() : messages;
    }

    /**
     * Metadata fields that the profile requires only together with a table,
     * as in MzTabProfileValidator.
     */
    private static final Map<String, String> TABLE_OF_FIELD = Map.of(
        "/metadata/@idConfidenceMeasure", "smallMoleculeEvidence",
        "/metadata/@smallMoleculeQuantificationUnit", "smallMoleculeSummary",
        "/metadata/@smallMoleculeFeatureQuantificationUnit", "smallMoleculeFeature");

    /**
     * Returns true if the element path addresses a table (small molecule
     * summary, feature or evidence), or a metadata field required only with
     * that table, and the table has no rows. Such a rule doesn't apply to a
     * file without that table, e.g. a summary-only file has no evidence table
     * and needs no id_confidence_measure.
     */
    static boolean isTableAbsent(MzTab mzTab, String elementPath) {
        String table = TABLE_OF_FIELD.getOrDefault(elementPath,
            elementPath.replaceFirst("^/([^/\\[@]+).*$", "$1"));
        List<?> rows;
        switch (table) {
            case "smallMoleculeSummary":
                rows = mzTab.getSmallMoleculeSummary();
                break;
            case "smallMoleculeFeature":
                rows = mzTab.getSmallMoleculeFeature();
                break;
            case "smallMoleculeEvidence":
                rows = mzTab.getSmallMoleculeEvidence();
                break;
            default:
                return false;
        }
        return rows == null || rows.isEmpty();
    }

    /**
     * Returns true if the file must have a value at the given path for the
     * presence check of a rule (#454): its table has rows (see
     * {@link #isTableAbsent}), and the summary's best_id_confidence_measure,
     * which mzTab-M 2.0 lets be null, only in a file with identifications,
     * i.e. with evidence rows or a summary row with a database identifier.
     *
     * @param mzTab the file
     * @param elementPath the rule's cvElementPath
     * @return true if the file must have the element
     */
    static boolean isRequired(MzTab mzTab, String elementPath) {
        if (isTableAbsent(mzTab, elementPath)) {
            return false;
        }
        if ("/smallMoleculeSummary/@bestIdConfidenceMeasure".equals(elementPath)) {
            return identificationPerformed(mzTab);
        }
        return true;
    }

    private static boolean identificationPerformed(MzTab mzTab) {
        if (mzTab.getSmallMoleculeEvidence() != null
            && !mzTab.getSmallMoleculeEvidence().isEmpty()) {
            return true;
        }
        if (mzTab.getSmallMoleculeSummary() == null) {
            return false;
        }
        for (SmallMoleculeSummary sml : mzTab.getSmallMoleculeSummary()) {
            List<String> ids = sml.getDatabaseIdentifier();
            if (ids != null) {
                for (String id : ids) {
                    if (id != null && !id.trim().isEmpty()
                        && !"null".equalsIgnoreCase(id.trim())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * The tables whose rows are the elements of a rule scoped to the table.
     */
    private static final Set<String> TABLES = Set.of("smallMoleculeSummary",
        "smallMoleculeFeature", "smallMoleculeEvidence");

    /**
     * The maximum number of elements of a rule's scope whose missing value is
     * reported with an exact location; further elements are reported in one
     * message without location.
     */
    static final int MAX_LOCATED_MISSING = 100;

    /**
     * Applies a rule per element of its {@code scopePath} (#455), e.g. per
     * {@code sample[n]}, per {@code database[n]} or per table row:
     * <ul>
     * <li>the presence check ({@link EmptyRuleHandler}), on the values without
     * null values and user parameters (#454): for a MUST or SHOULD rule per
     * element of a metadata scope, else (a MAY rule, a table scope, a scope
     * with no element, or a scope that is not a list) once for the whole file,
     * as before. How a missing value and user parameters are reported follows
     * the specification's text ({@link SpecRequirements}): a missing value
     * that the specification does not make mandatory is reported once for the
     * whole file, as for a MAY rule. A table column's values may be null, so
     * a table rule reports a missing value only if no row has one;</li>
     * <li>the combination logic (AND, XOR) and {@code isRepeatable="false"}
     * (#456), per element;</li>
     * <li>terms the rule does not allow (#457), for the whole file, each at
     * its parameter.</li>
     * </ul>
     * A rule whose {@code cvElementPath} does not start with its
     * {@code scopePath} is applied to the whole file as one element.
     */
    private void applyRule(JXPathContext context, CvMappingRule rule,
        boolean errorOnTermNotInRule, List<ValidationMessage> messages) {
        String path = rule.getCvElementPath();
        List<Pair<Pointer, Parameter>> selection = JxPathElement.
            toList(context, path, Parameter.class);
        log.debug("Rule {}: {} objects at {}", rule.getId(), selection.size(), path);
        if (log.isTraceEnabled()) {
            for (Pair<Pointer, Parameter> pair : selection) {
                log.trace("Rule {}: checking {} at {}", rule.getId(), pair.
                    getValue() == null ? null : pair.getValue().
                    getCvAccession(), pair.getKey().asPath());
            }
        }
        boolean required = isRequired((MzTab) context.getContextBean(), path);
        if (!required) {
            log.debug("Rule {}: this file need not have {}", rule.getId(), path);
        }

        // a cv parameter whose term cannot be looked up is reported here;
        // RemoveUserParams leaves it out of the rule's evaluation
        for (Pair<Pointer, Parameter> pair : selection) {
            Parameter p = pair.getValue();
            if (RemoveUserParams.isMalformed(p)) {
                messages.add(RuleMessages.atPointer(new MZTabError(
                    CrossCheckErrorType.CvAccessionMalformed, -1,
                    new ParameterConverter().convert(p), p.getCvLabel(), p.
                    getCvAccession()), pair.getKey(), rule));
            }
        }

        List<Pointer> scopes = scopeElements(context, rule);
        if (required) {
            messages.addAll(presence(rule, scopes, selection));
        }

        final List<Pair<Pointer, Parameter>> filteredSelection = cvTermSelectionHandler.
            handleSelection(selection);
        // and logic means that ALL of the defined terms or their children MUST appear
        // we only compare valid CVParameters here, user Params (no cv accession), are not compared!
        // if combination logic is AND, child expansion needs to be disabled to avoid nonsensical combinations
        RuleEvaluationResult result = ruleHandler.handleRule(rule,
            filteredSelection);

        CvTermValidationHandler logicHandler;
        switch (rule.getCvTermsCombinationLogic()) {
            case AND:
                logicHandler = andHandler;
                break;
            case OR: // any of the terms or their children need to appear
                logicHandler = orHandler;
                break;
            case XOR:
                logicHandler = xorHandler;
                break;
            default:
                throw new IllegalArgumentException(
                    "Unknown combination logic value: " + rule.
                        getCvTermsCombinationLogic() + " on rule " + CvMappingUtils.
                        niceToString(rule) + "! Supported are: " + Arrays.
                    toString(CvMappingRule.CvTermsCombinationLogic.
                        values()));
        }
        for (Element element : elements(rule, result.getFilteredSelection(), scopes)) {
            if (element.indices().isEmpty()) {
                continue;
            }
            RuleEvaluationResult elementResult = scopes == null ? result
                : result.forScope(element.scope(), element.indices());
            messages.addAll(logicHandler.handleParameters(elementResult,
                errorOnTermNotInRule));
            if (repeatHandler != null) {
                messages.addAll(repeatHandler.handleParameters(elementResult,
                    errorOnTermNotInRule));
            }
        }
        //        messages.addAll(sharedHandler.handleParameters(result, errorOnTermNotInRule));
        messages.addAll(extraHandler.handleParameters(result,
            errorOnTermNotInRule));
    }

    /**
     * The presence check, see {@link #applyRule}.
     */
    private List<ValidationMessage> presence(CvMappingRule rule,
        List<Pointer> scopes, List<Pair<Pointer, Parameter>> selection) {
        if (scopes == null || scopes.isEmpty()
            || rule.getRequirementLevel() == CvMappingRule.RequirementLevel.MAY
            || isTableScope(rule)) {
            return emptyRuleHandler.handleRule(rule, selection);
        }
        // a missing value the specification does not make mandatory is
        // reported once for the file, as for a MAY rule; user parameters are
        // still reported per element
        boolean missingOnceForFile = SpecRequirements.presenceLevel(rule)
            == CvMappingRule.RequirementLevel.MAY;
        List<ValidationMessage> messages = new ArrayList<>();
        int located = 0;
        int further = 0;
        MZTabError firstFurther = null;
        for (Element element : elements(rule, selection, scopes)) {
            if (element.scope() == null) {
                continue;
            }
            List<Pair<Pointer, Parameter>> values = new ArrayList<>();
            element.indices().forEach(i -> values.add(selection.get(i)));
            MZTabError error = emptyRuleHandler.missing(rule, element.scope(),
                values);
            if (error == null
                || missingOnceForFile && EmptyRuleHandler.isMissingValue(error)) {
                continue;
            }
            if (++located <= MAX_LOCATED_MISSING) {
                messages.add(RuleMessages.atScope(error, element.scope(), rule));
            } else {
                further++;
                if (firstFurther == null) {
                    firstFurther = error;
                }
            }
        }
        if (firstFurther != null) {
            messages.add(RuleMessages.onFurtherElements(firstFurther, further,
                rule));
        }
        if (missingOnceForFile) {
            MZTabError error = emptyRuleHandler.missing(rule, null, selection);
            if (error != null && EmptyRuleHandler.isMissingValue(error)) {
                messages.add(RuleMessages.atScope(error, null, rule));
            }
        }
        return messages;
    }

    /**
     * The elements of the rule's scope, e.g. the pointers to
     * /metadata/sample[1] and /metadata/sample[2] for the scope
     * /metadata/sample. The rows of a table are not listed: a table rule's
     * presence check is for the whole table, and its rows are found from the
     * selection, see {@link #elements}, as iterating them all again costs time
     * in large tables.
     *
     * @return the elements, empty if the file has none or the scope is a
     * table; null if the rule is applied to the whole file as one element:
     * its element path does not start with its scope path, or the scope is a
     * single object, e.g. /metadata
     */
    static List<Pointer> scopeElements(JXPathContext context,
        CvMappingRule rule) {
        String scopePath = rule.getScopePath();
        if (scopePath == null || !rule.getCvElementPath().
            startsWith(scopePath + "/")) {
            return null;
        }
        List<Pointer> scopes = new ArrayList<>();
        if (isTableScope(rule)) {
            return scopes;
        }
        Iterator<?> pointers = context.iteratePointers(scopePath);
        while (pointers.hasNext()) {
            Pointer pointer = (Pointer) pointers.next();
            Object value = pointer.getValue();
            if (value == null) {
                continue;
            }
            if (value instanceof Collection || !pointer.asPath().endsWith("]")) {
                // not a list of elements
                return null;
            }
            scopes.add(pointer);
        }
        return scopes;
    }

    private static boolean isTableScope(CvMappingRule rule) {
        return TABLES.contains(firstStep(rule.getScopePath()));
    }

    /**
     * The parameters of one element of a rule's scope, by their indices in
     * the selection; scope is null for the parameters outside every element,
     * or for the whole file.
     */
    private record Element(Pointer scope, List<Integer> indices) {

    }

    /**
     * Groups the selection by the elements of the scope: first the given
     * elements, in their order, each also without parameters; then the
     * elements found from the parameters' paths (table rows), in the order of
     * the selection; last the parameters outside every element, as an element
     * without scope. Without elements (null), all parameters are one element
     * without scope.
     */
    private static List<Element> elements(CvMappingRule rule,
        List<Pair<Pointer, Parameter>> selection, List<Pointer> scopes) {
        if (scopes == null) {
            List<Integer> all = new ArrayList<>();
            for (int i = 0; i < selection.size(); i++) {
                all.add(i);
            }
            return List.of(new Element(null, all));
        }
        // by the element's path, e.g. /metadata/sample[2]
        Map<String, Element> byPath = new LinkedHashMap<>();
        for (Pointer scope : scopes) {
            byPath.put(scope.asPath(), new Element(scope, new ArrayList<>()));
        }
        int steps = steps(rule.getScopePath());
        Element outside = new Element(null, new ArrayList<>());
        for (int i = 0; i < selection.size(); i++) {
            Pointer pointer = selection.get(i).getKey();
            String scopePath = prefix(pointer.asPath(), steps);
            Element element = byPath.get(scopePath);
            if (element == null) {
                Pointer scope = ancestor(pointer, scopePath, steps);
                if (scope != null) {
                    element = new Element(scope, new ArrayList<>());
                    byPath.put(scopePath, element);
                }
            }
            (element == null ? outside : element).indices().add(i);
        }
        List<Element> elements = new ArrayList<>(byPath.values());
        if (!outside.indices().isEmpty()) {
            elements.add(outside);
        }
        return elements;
    }

    /**
     * The pointer's ancestor with the given path, e.g. the row
     * /smallMoleculeSummary[3] of /smallMoleculeSummary[3]/bestIdConfidenceMeasure.
     *
     * @return the ancestor, or null if the pointer has none with that path
     */
    private static Pointer ancestor(Pointer pointer, String path, int steps) {
        NodePointer node = pointer instanceof NodePointer np ? np : null;
        while (node != null) {
            String nodePath = node.asPath();
            if (steps(nodePath) <= steps) {
                return path.equals(nodePath) ? node : null;
            }
            node = node.getImmediateParentPointer();
        }
        return null;
    }

    /** The number of steps of a path, e.g. 2 for /metadata/sample[2]. */
    private static int steps(String path) {
        int steps = 0;
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) == '/') {
                steps++;
            }
        }
        return steps;
    }

    /** The first steps of a path, e.g. /metadata/sample[2] of /metadata/sample[2]/species[1]. */
    private static String prefix(String path, int steps) {
        int seen = 0;
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) == '/' && ++seen > steps) {
                return path.substring(0, i);
            }
        }
        return path;
    }

    private static String firstStep(String path) {
        return path == null ? "" : path.replaceFirst("^/([^/\\[@]+).*$", "$1");
    }

}
