/*
 * Copyright 2019 LIFS Tools Consortium.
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
package org.lifstools.mztab2.io.validators;

import org.lifstools.mztab2.io.serialization.ParameterConverter;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.StudyVariable;
import org.lifstools.mztab2.model.StudyVariableGroup;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import uk.ac.ebi.pride.jmztab2.model.MZTabUtils;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 * Validates that each study_variable_group entry has the required fields, that
 * optional fields conform to spec constraints (a type that is not a STATO term
 * is a warning), and that its study_variable_refs
 * reference defined study variables. Once study variable groups are defined,
 * every study variable MUST belong to exactly one group.
 *
 * @author nilshoffmann
 */
public class StudyVariableGroupValidator implements RefiningValidator<Metadata> {

    private static final String STATO_CV_LABEL = "STATO";
    /**
     * The datatype of groups whose study variable names are parameters
     * (mzTab-M 2.1).
     */
    public static final String PARAMETER_DATATYPE = "Parameter";
    private static final List<String> VALID_XSD_DATATYPES = Arrays.asList(
        "xsd:string", "xsd:integer", "xsd:decimal", "xsd:boolean",
        "xsd:date", "xsd:time", "xsd:dateTime", "xsd:anyURI",
        PARAMETER_DATATYPE
    );

    @Override
    public List<MZTabError> validateRefine(Metadata metadata,
        MZTabParserContext parserContext) {
        SortedMap<Integer, StudyVariableGroup> svgMap = parserContext.
            getStudyVariableGroupMap();
        SortedMap<Integer, StudyVariable> svMap = parserContext.
            getStudyVariableMap();
        List<MZTabError> errorList = new LinkedList<>();

        if (svgMap.isEmpty()) {
            return errorList;
        }

        // how often each study variable is referenced across all groups
        Map<Integer, Integer> referenceCount = new HashMap<>();

        for (Integer id : svgMap.keySet()) {
            StudyVariableGroup svg = svgMap.get(id);
            if (svg == null) {
                errorList.add(new MZTabError(
                    LogicalErrorType.NotDefineInMetadata, -1,
                    Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[" + id + "]").location(Locations.metadataGroup(Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP)));
                continue;
            }

            if (svg.getParameter() == null) {
                errorList.add(new MZTabError(
                    LogicalErrorType.NotDefineInMetadata, -1,
                    Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[" + id + "]"
                    + "\t<" + StudyVariableGroup.JSON_PROPERTY_NAME + ">").location(Locations.metadataGroup(Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP)));
            }

            // the description is optional: Mandatory False in the mzTab-M 2.1
            // field reference (study_variable_group[n]-description), not
            // required in the 2.1 JSON schema (#386)

            // the type is optional (Mandatory False); the CV mapping lists
            // STATO terms for it with MAY (study_variable_group_type_may), so
            // another parameter is a warning (#386). The semantic validation
            // reports nothing for such a type, as the rule's terms do not
            // allow children, so this is the only message about it.
            if (svg.getType() != null
                && !STATO_CV_LABEL.equals(svg.getType().getCvLabel())) {
                String key = Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[" + id + "]-"
                    + StudyVariableGroup.JSON_PROPERTY_TYPE;
                errorList.add(new MZTabError(
                    LogicalErrorType.StudyVariableGroupTypeNotStato, -1, key,
                    new ParameterConverter().convert(svg.getType())).
                    location(Locations.metadataKey(key)));
            }

            // datatype MUST be one of the xsd: values if provided
            String datatype = svg.getDatatype();
            boolean knownDatatype = datatype == null || datatype.isEmpty()
                || VALID_XSD_DATATYPES.contains(datatype);
            if (!knownDatatype && datatype != null) {
                // datatype != null is implied by !knownDatatype (false only
                // for a present, unknown value); stated explicitly so the
                // non-null value can be passed to the error message
                String key = Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[" + id + "]-"
                    + StudyVariableGroup.JSON_PROPERTY_DATATYPE;
                errorList.add(new MZTabError(
                    LogicalErrorType.StudyVariableGroupDatatype, -1, key,
                    datatype, String.join(", ", VALID_XSD_DATATYPES)).
                    location(Locations.metadataKey(key)));
            }

            // every group MUST reference at least one study variable
            List<StudyVariable> refs = svg.getStudyVariableRefs();
            if (refs == null || refs.isEmpty()) {
                errorList.add(new MZTabError(
                    LogicalErrorType.NotDefineInMetadata, -1,
                    Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[" + id + "]-"
                    + StudyVariableGroup.JSON_PROPERTY_STUDY_VARIABLE_REFS).location(Locations.metadataGroup(Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP)));
                continue;
            }

            // every referenced study variable MUST be defined; replace the id-only
            // reference with the resolved study variable.
            for (int i = 0; i < refs.size(); i++) {
                Integer refId = refs.get(i).getId();
                StudyVariable referenced = svMap.get(refId);
                if (referenced == null) {
                    errorList.add(new MZTabError(
                        LogicalErrorType.NotDefineInMetadata, -1,
                        Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[" + id + "]-"
                        + StudyVariableGroup.JSON_PROPERTY_STUDY_VARIABLE_REFS
                        + "\t" + Metadata.JSON_PROPERTY_STUDY_VARIABLE + "[" + refId + "]").location(Locations.metadataGroup(Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP)));
                } else {
                    refs.set(i, referenced);
                    referenceCount.merge(refId, 1, Integer::sum);
                    if (PARAMETER_DATATYPE.equals(svg.getDatatype())) {
                        checkParameterName(id, referenced, errorList);
                    } else if (knownDatatype && svg.getDatatype() != null) {
                        checkNameDatatype(id, svg.getDatatype(), referenced, errorList);
                    }
                }
            }
        }

        // once groups are defined, every study variable MUST belong to exactly
        // one group.
        for (Integer svId : svMap.keySet()) {
            int count = referenceCount.getOrDefault(svId, 0);
            if (count == 0) {
                errorList.add(new MZTabError(
                    LogicalErrorType.StudyVariableNotDefined, -1,
                    Metadata.JSON_PROPERTY_STUDY_VARIABLE + "[" + svId + "]"
                    + " is not referenced by any study_variable_group[n]-study_variable_refs").location(Locations.metadataGroup(Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP)));
            } else if (count > 1) {
                errorList.add(new MZTabError(
                    LogicalErrorType.DuplicationID, -1,
                    Metadata.JSON_PROPERTY_STUDY_VARIABLE + "[" + svId + "]"
                    + " is referenced by more than one study_variable_group").location(Locations.metadataGroup(Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP)));
            }
        }

        return errorList;
    }

    /**
     * The name of a study variable is a value of its group's datatype
     * (mzTab-M 2.1, #250). The null marker is not checked: it is a value
     * that is unknown, e.g. the age of a pooled QC sample (#341).
     */
    private static void checkNameDatatype(Integer groupId, String datatype,
        StudyVariable sv, List<MZTabError> errorList) {
        String name = sv.getName();
        if (isMissing(name) || isOfDatatype(name, datatype)) {
            return;
        }
        String key = Metadata.JSON_PROPERTY_STUDY_VARIABLE + "[" + sv.getId() + "]";
        errorList.add(new MZTabError(
            LogicalErrorType.StudyVariableValueDatatype, -1, key, name, datatype,
            Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[" + groupId + "]").
            location(Locations.metadataKey(key)));
    }

    /**
     * Whether a study variable name is absent or the null marker.
     *
     * @param name the name.
     * @return true if there is no value to check.
     */
    private static boolean isMissing(String name) {
        return name == null || MZTabConstants.NULL.equalsIgnoreCase(name.strip());
    }

    /**
     * Whether a value is a lexical value of an XML Schema datatype the
     * specification lists for study variable groups.
     *
     * @param value the value.
     * @param datatype the datatype, e.g. xsd:date.
     * @return true if the value is of the datatype.
     */
    static boolean isOfDatatype(String value, String datatype) {
        try {
            switch (datatype) {
                case "xsd:integer":
                    return MZTabUtils.XS_INTEGER.matcher(value).matches();
                case "xsd:decimal":
                    // the same form as numbers of the tables, but strictly:
                    // a declared xsd:decimal has no exponent and no INF (#384)
                    return MZTabUtils.XS_DECIMAL.matcher(value).matches();
                case "xsd:boolean":
                    return value.matches("true|false|1|0");
                case "xsd:date":
                    // YYYY-MM-DD with an optional time zone
                    java.util.regex.Matcher date = java.util.regex.Pattern.compile(
                        "(\\d{4}-\\d{2}-\\d{2})(Z|[+-]\\d{2}:\\d{2})?").matcher(value);
                    if (!date.matches()) {
                        return false;
                    }
                    java.time.LocalDate.parse(date.group(1));
                    return true;
                case "xsd:time":
                    return isTime(value);
                case "xsd:dateTime":
                    int t = value.indexOf('T');
                    return t > 0 && isOfDatatype(value.substring(0, t), "xsd:date")
                        && isTime(value.substring(t + 1));
                case "xsd:anyURI":
                    new java.net.URI(value);
                    return true;
                default:
                    return true;
            }
        } catch (java.time.DateTimeException | java.net.URISyntaxException e) {
            return false;
        }
    }

    private static boolean isTime(String value) {
        java.util.regex.Matcher time = java.util.regex.Pattern.compile(
            "(\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?)(Z|[+-]\\d{2}:\\d{2})?").matcher(value);
        if (!time.matches()) {
            return false;
        }
        try {
            java.time.LocalTime.parse(time.group(1));
            return true;
        } catch (java.time.DateTimeException e) {
            return false;
        }
    }

    /**
     * The name of a study variable of a group with the datatype Parameter is a
     * parameter (mzTab-M 2.1), which is kept as the name parameter of the
     * study variable.
     */
    private static void checkParameterName(Integer groupId, StudyVariable sv,
        List<MZTabError> errorList) {
        if (isMissing(sv.getName())) {
            // a missing name is reported by StudyVariableValidator; the null
            // marker is an unknown value (#341)
            return;
        }
        if (sv.getNameParameter() != null) {
            return;
        }
        Parameter name = MZTabUtils.parseParam(sv.getName());
        if (name == null) {
            String key = Metadata.JSON_PROPERTY_STUDY_VARIABLE + "[" + sv.getId() + "]";
            errorList.add(new MZTabError(
                LogicalErrorType.StudyVariableNameNotParameter, -1, key,
                sv.getName(),
                Metadata.JSON_PROPERTY_STUDY_VARIABLE_GROUP + "[" + groupId + "]").
                location(Locations.metadataKey(key)));
        } else {
            sv.setNameParameter(name);
        }
    }
}
