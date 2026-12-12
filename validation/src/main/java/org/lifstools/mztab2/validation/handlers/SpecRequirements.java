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
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the text of mzTab-M 2.1 says about the elements of the mapping rules,
 * where a rule's requirement level alone would report more than the
 * specification asks for (#454, #456, #457). A rule's requirement level says how
 * strongly a cv term is wanted; whether an element must be present, and
 * whether a user parameter is enough, is the specification's.
 *
 * <p>Line numbers refer to the mzTab-M 2.1 format specification
 * (mzTab_format_specification_2_1-M.adoc) and schema documentation
 * (mzTab_m_2_1_schema.adoc) of HUPO-PSI/mzTab-M.</p>
 *
 * @author nilshoffmann
 */
public final class SpecRequirements {

    /**
     * How an element with only user parameters is reported under a MUST or
     * SHOULD rule.
     */
    public enum UserParameters {
        /** Error-3006: the specification requires a cv parameter. */
        ERROR,
        /**
         * Warn-3007, the default: "all parameters can either report CV
         * parameters or user parameters" (format specification, l.541).
         */
        WARN,
        /** Nothing: the specification asks for user parameters here. */
        ACCEPT
    }

    /**
     * By cvElementPath, the specification field, so that a renamed rule
     * keeps its handling; a field that is not listed gets
     * {@link UserParameters#WARN}.
     */
    private static final Map<String, UserParameters> USER_PARAMETERS = Map.of(
        // database[n]: the examples report databases without a cv term as
        // [,, "de novo", ] and [,, "no database", null ] (schema, l.1131-1136)
        "/metadata/database/@param", UserParameters.ACCEPT);

    /**
     * The elements, by cvElementPath, that the specification makes Mandatory
     * True and not nullable: a MUST rule reports a missing value of these as
     * an error. Elements that are Mandatory False, nullable, or conditional on
     * the file's profile are left to a MAY rule's Info, or to the profile
     * check: ms_run[n]-scan_polarity[n] (Mandatory False, schema l.590),
     * quantification_method, database[n], the quantification units and
     * id_confidence_measure[n] (conditional, schema l.381, l.1125, l.1206,
     * l.1220, l.1254), best_id_confidence_measure (Mandatory False, nullable,
     * schema l.1559-1560), identification_method and ms_level (Mandatory
     * False, schema l.2130, l.2146).
     */
    private static final Set<String> MANDATORY = Set.of(
        // software[n]: Mandatory True (schema, l.230)
        "/metadata/software/@parameter");

    /**
     * Rule terms whose accession in the bundled mapping does not name the
     * term the rule means: by cvElementPath and term accession, the term whose
     * children are allowed as well. None on this line.
     */
    private static final Map<String, String> ERRATA = Map.of();

    /**
     * The fields, by cvElementPath, that the specification defines as lists
     * of parameters, e.g. {@code sample[n]-species[n]}, where "[n] indicates
     * a repeatable field" (schema, l.7): a rule term marked
     * {@code isRepeatable="false"} is not checked on these (#456), as such a
     * list may hold several terms of the same kind, e.g. two species of one
     * sample, or two derivatization agents. Only the mapping limits a term to
     * one value, and the bundled mapping marks the terms of some of these
     * fields as not repeatable: derivatization_agent[n] and
     * ms_run[n]-scan_polarity[n].
     */
    private static final Set<String> LIST_FIELDS = Set.of(
        // sample_processing[n]: Parameter List (schema, l.147)
        "/metadata/sampleProcessing/@sampleProcessing",
        // instrument[n]-analyzer[n]: Parameter List (schema, l.196)
        "/metadata/instrument/@analyzer",
        // sample[n]-species[n]: Parameter List (schema, l.417)
        "/metadata/sample/@species",
        // sample[n]-tissue[n]: Parameter List (schema, l.431)
        "/metadata/sample/@tissue",
        // sample[n]-cell_type[n]: Parameter List (schema, l.445)
        "/metadata/sample/@cellType",
        // sample[n]-disease[n]: Parameter List (schema, l.459)
        "/metadata/sample/@disease",
        // sample[n]-custom[n]: Parameter List (schema, l.487)
        "/metadata/sample/@custom",
        // ms_run[n]-fragmentation_method[n]: Parameter List (schema, l.570)
        "/metadata/msRun/@fragmentationMethod",
        // ms_run[n]-scan_polarity[n]: Parameter List (schema, l.584)
        "/metadata/msRun/@scanPolarity",
        // ms_run[n]-parameters: Parameter List (schema, l.643)
        "/metadata/msRun/@parameters",
        // assay[n]-custom[n]: Parameter List (schema, l.675)
        "/metadata/assay/@custom",
        // assay[n]-parameters: Parameter List (schema, l.745)
        "/metadata/assay/@parameters",
        // protocol[n]-parameters: Parameter List (schema, l.1027)
        "/metadata/protocol/@parameters",
        // custom[n]: Parameter List (schema, l.1041)
        "/metadata/@custom",
        // derivatization_agent[n]: Parameter List (schema, l.1186)
        "/metadata/@derivatizationAgent",
        // id_confidence_measure[n]: Parameter List (schema, l.1242)
        "/metadata/@idConfidenceMeasure");

    private SpecRequirements() {
    }

    /**
     * Whether the rule's field is a list of parameters by the specification,
     * so that {@code isRepeatable="false"} is not checked on it (#456).
     *
     * @param rule the rule
     * @return true for a field in {@link #LIST_FIELDS}
     */
    public static boolean isListField(CvMappingRule rule) {
        return LIST_FIELDS.contains(rule.getCvElementPath());
    }

    /**
     * How an element with only user parameters is reported.
     *
     * @param rule the rule
     * @return {@link UserParameters#ACCEPT} for a MAY rule, else the
     * specification's requirement for the rule's element
     */
    public static UserParameters userParameters(CvMappingRule rule) {
        if (rule.getRequirementLevel() == CvMappingRule.RequirementLevel.MAY) {
            return UserParameters.ACCEPT;
        }
        return USER_PARAMETERS.getOrDefault(rule.getCvElementPath(), UserParameters.WARN);
    }

    /**
     * The level at which a missing value is reported: the rule's, except that
     * a MUST rule on an element that the specification does not make
     * mandatory and not nullable is treated as a MAY rule.
     *
     * @param rule the rule
     * @return the level of a missing value
     */
    public static CvMappingRule.RequirementLevel presenceLevel(CvMappingRule rule) {
        if (rule.getRequirementLevel() == CvMappingRule.RequirementLevel.MUST
            && !MANDATORY.contains(rule.getCvElementPath())) {
            return CvMappingRule.RequirementLevel.MAY;
        }
        return rule.getRequirementLevel();
    }

    /**
     * The accessions whose children a rule term allows in addition to its
     * own, for a term the bundled mapping names by a wrong accession.
     *
     * @param rule the rule
     * @param term the rule's term
     * @return the further parent accessions, usually none
     */
    public static List<String> alsoChildrenOf(CvMappingRule rule, CvTerm term) {
        String parent = ERRATA.get(rule.getCvElementPath() + "|" + term.getTermAccession());
        return parent == null ? List.of() : List.of(parent);
    }
}
