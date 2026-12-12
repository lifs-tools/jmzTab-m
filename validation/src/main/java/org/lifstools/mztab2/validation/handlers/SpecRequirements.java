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
 * What the text of mzTab-M 2.0 says about the elements of the mapping rules,
 * where a rule's requirement level alone would report more than the
 * specification asks for (#454, #457). A rule's requirement level says how
 * strongly a cv term is wanted; whether an element must be present, and
 * whether a user parameter is enough, is the specification's.
 *
 * <p>Line numbers refer to the mzTab-M 2.0 specification document of
 * HUPO-PSI/mzTab-M (specification_document-releases/2_0-Metabolomics-Release),
 * whose mapping file is part of the specification (l.406).</p>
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
         * parameters or user parameters" (l.393).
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
        // id_confidence_measure[1-n]: "MUST be reported as a CV parameter" (l.1346)
        "/metadata/@idConfidenceMeasure", UserParameters.ERROR,
        // database[1-n]: "a userParam SHOULD be inserted" for a database
        // without a cv term, e.g. [,, "de novo", ] (l.1216)
        "/metadata/database/@param", UserParameters.ACCEPT);

    /**
     * The elements, by cvElementPath, that the specification makes Mandatory
     * True and not nullable: a MUST rule reports a missing value of these as
     * an error. Elements that are not mandatory or that are nullable are left
     * to a MAY rule's Info: the summary's
     * best_id_confidence_measure is nullable (l.1670). A metadata element
     * required only with a table is checked only if the table has rows.
     */
    private static final Set<String> MANDATORY = Set.of(
        // software[1-n]: Mandatory True (l.597)
        "/metadata/software/@parameter",
        // quantification_method: Mandatory True (l.720)
        "/metadata/@quantificationMethod",
        // ms_run[1-n]-scan_polarity[1-n]: Mandatory True (l.932)
        "/metadata/msRun/@scanPolarity",
        // database[1-n]: Mandatory True (l.1221)
        "/metadata/database/@param",
        // small_molecule-quantification_unit: Mandatory True (l.1303)
        "/metadata/@smallMoleculeQuantificationUnit",
        // small_molecule_feature-quantification_unit: Mandatory True if the
        // SMF section is reported (l.1317)
        "/metadata/@smallMoleculeFeatureQuantificationUnit",
        // id_confidence_measure[1-n]: Mandatory True (l.1348)
        "/metadata/@idConfidenceMeasure",
        // SME identification_method and ms_level: all SME columns are
        // mandatory (l.1978) and not nullable (l.2227, l.2242)
        "/smallMoleculeEvidence/@identificationMethod",
        "/smallMoleculeEvidence/@msLevel");

    /**
     * Rule terms whose accession in the bundled mapping does not name the
     * term the rule means: by cvElementPath and term accession, the term whose
     * children are allowed as well.
     */
    private static final Map<String, String> ERRATA = Map.of(
        // the 2.0 mapping names "search type" but gives MS:1001060 (quality
        // estimation method details); search type is MS:1001080, as in the
        // 2.1 mapping (HUPO-PSI/mzTab-M#192, #224)
        "/smallMoleculeEvidence/@identificationMethod|MS:1001060", "MS:1001080");

    private SpecRequirements() {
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
