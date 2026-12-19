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
package uk.ac.ebi.pride.jmztab2.utils.parser;

import org.lifstools.mztab2.io.ClosestKey;
import org.lifstools.mztab2.io.validators.AssayValidator;
import org.lifstools.mztab2.io.validators.CvValidator;
import org.lifstools.mztab2.io.validators.DatabaseValidator;
import org.lifstools.mztab2.io.validators.ForwardReferenceValidator;
import org.lifstools.mztab2.io.validators.InstrumentValidator;
import org.lifstools.mztab2.io.validators.MsRunValidator;
import org.lifstools.mztab2.io.validators.MzTabIdValidator;
import org.lifstools.mztab2.io.validators.MzTabVersionMismatchValidator;
import org.lifstools.mztab2.io.validators.MzTabVersionValidator;
import org.lifstools.mztab2.io.validators.ProtocolValidator;
import org.lifstools.mztab2.io.validators.SampleValidator;
import org.lifstools.mztab2.io.validators.SoftwareValidator;
import org.lifstools.mztab2.io.validators.StudyVariableAssayRefsValidator;
import org.lifstools.mztab2.io.validators.StudyVariableFactorsValidator;
import org.lifstools.mztab2.io.validators.StudyVariableGroupValidator;
import org.lifstools.mztab2.io.validators.StudyVariableValidator;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.CV;
import org.lifstools.mztab2.model.Contact;
import org.lifstools.mztab2.model.Database;
import org.lifstools.mztab2.model.ExtendedParameter;
import org.lifstools.mztab2.model.IndexedElement;
import org.lifstools.mztab2.model.Instrument;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.MzTabProfile;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.Protocol;
import org.lifstools.mztab2.model.Publication;
import org.lifstools.mztab2.model.Sample;
import org.lifstools.mztab2.model.SampleProcessing;
import org.lifstools.mztab2.model.Software;
import org.lifstools.mztab2.model.StudyVariable;
import org.lifstools.mztab2.model.StudyVariableGroup;
import org.lifstools.mztab2.model.Uri;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import static uk.ac.ebi.pride.jmztab2.model.MZTabStringUtils.*;
import static uk.ac.ebi.pride.jmztab2.model.MZTabUtils.*;
import uk.ac.ebi.pride.jmztab2.model.MetadataElement;
import uk.ac.ebi.pride.jmztab2.model.MetadataProperty;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorOverflowException;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;
import org.lifstools.mztab2.io.validators.RefiningValidator;

/**
 * Parse a metadata line into a element. Metadata Element start with MTD, its
 * structure like: MTD
 * {@link uk.ac.ebi.pride.jmztab2.model.MetadataElement}([id])(-{@link uk.ac.ebi.pride.jmztab2.model.MetadataProperty})    {Element Value}
 *
 * @see MetadataElement
 * @see MetadataProperty
 * @author qingwei
 * @author nilshoffmann
 * @since 08/02/13
 *
 */
public class MTDLineParser extends MZTabLineParser {

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(
        MTDLineParser.class);

    private static final String Error_Header = Metadata.PrefixEnum.MTD.
        getValue() + "\t";

    private final Metadata metadata = new Metadata();

    /**
     * <p>
     * Constructor for MTDLineParser.</p>
     *
     * @param context a
     * {@link uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext} object.
     */
    public MTDLineParser(MZTabParserContext context) {
        super(context);
    }

    /**
     * {@inheritDoc}
     *
     * Most of e, we use {@link #parseNormalMetadata(String, String)} to parse
     * defineLabel into Metadata Element.
     */
    @Override
    public void parse(int lineNumber, String mtdLine, MZTabErrorList errorList) throws MZTabException {
        super.parse(lineNumber, mtdLine, errorList);
        removeTrailingEmptyCells(3);

        if (items.length != 3 || items[2].isEmpty()) {
            MZTabError error = new MZTabError(FormatErrorType.MTDLine,
                lineNumber, mtdLine);
            throw new MZTabException(error);
        }

        String defineLabel = items[1].trim().
            toLowerCase();
        String valueLabel = items[2].trim();
        if (LOGGER.isTraceEnabled()) {
            LOGGER.trace("Line {}: {}", lineNumber, items[1].trim());
        }
        // labels are case-sensitive in mzTab-M 2.1 (#250); the line is still
        // read, so that the rest of the file is validated as well
        MZTabError caseError = items[1].equals(caseSensitiveLabel(defineLabel))
            ? null : new MZTabError(FormatErrorType.MTDDefineLabel, lineNumber, items[1]);
        // each key is defined once: a repeated indexed key overwrote the
        // first value, or added a second one, without a message (#417). The
        // repeated line is reported and ignored.
        String key = repeatableKey(defineLabel);
        if (key != null && definedKeys.contains(key)) {
            errorList.add(new MZTabError(LogicalErrorType.DuplicationDefine,
                lineNumber, items[1].trim()));
            return;
        }
        try {
            parseNormalMetadata(defineLabel, valueLabel);
            if (key != null) {
                definedKeys.add(key);
            }
        } catch (UnknownKeyException e) {
            // an unknown key has no spelling to compare with (#92)
            caseError = null;
            errorList.add(e.getError());
        } finally {
            if (caseError != null) {
                errorList.add(caseError);
            }
        }
    }

    /**
     * A metadata key whose element, or whose property of a known element,
     * mzTab-M does not define. It is reported as a warning, the line is
     * ignored, and validation goes on (#92).
     */
    private static final class UnknownKeyException extends MZTabException {

        UnknownKeyException(MZTabError error) {
            super(error);
        }
    }

    private UnknownKeyException unknownKey(String meant, Collection<Object> known) {
        String suggestion = ClosestKey.closest(meant, known);
        return new UnknownKeyException(new MZTabError(FormatErrorType.MTDUnknownKey,
            lineNumber, items[1].trim(),
            suggestion == null ? "" : " Did you mean \"" + suggestion + "\"?"));
    }

    /**
     * The indexed keys read so far, in the form of {@link #repeatableKey}.
     */
    private final Set<String> definedKeys = new HashSet<>();

    /**
     * The key under which a repeated indexed key is detected: the lower-case
     * key with its indexes as numbers, so that sample[01]-species[1] repeats
     * sample[1]-species[1]. Null for a key that is not checked here: a key
     * without index, which its handler checks; assay[1-n]-ms_run_ref, which
     * the specification repeats for each MS run of the assay (mzTab-M 2.0
     * field reference, assay[1-n]-ms_run_ref example); and the parameter
     * lists protocol[1-n]-parameters, ms_run[1-n]-parameters and
     * assay[1-n]-parameters of mzTab-M 2.1, whose lines jmzTab-m adds up
     * (#253), so that a repeated line loses nothing.
     */
    @jakarta.annotation.Nullable
    static String repeatableKey(String lowerCaseLabel) {
        if (!lowerCaseLabel.contains("[")
            || lowerCaseLabel.endsWith("-" + Assay.JSON_PROPERTY_MS_RUN_REF)
            || lowerCaseLabel.endsWith("-" + Assay.JSON_PROPERTY_PARAMETERS)) {
            return null;
        }
        return lowerCaseLabel.replaceAll("\\[0*(\\d+)\\]", "[$1]");
    }

    /**
     * The label as the specification writes it, from its lower-case form: all
     * labels are lower case, except for the "mzTab" of mzTab-version,
     * mzTab-ID and mzTab-profile and the "ID" of mzTab-ID.
     */
    static String caseSensitiveLabel(String lowerCaseLabel) {
        if (lowerCaseLabel.equals("mztab-id")) {
            return "mzTab-ID";
        }
        if (lowerCaseLabel.startsWith("mztab")) {
            return "mzTab" + lowerCaseLabel.substring("mztab".length());
        }
        return lowerCaseLabel;
    }

    /**
     * Parse valueLabel based on email format. If exists parse error, add it
     * into {@link MZTabErrorList}.
     */
    @jakarta.annotation.Nullable
    private String checkEmail(String defineLabel, String valueLabel) {
        checkWhitespaceAroundValue(defineLabel);
        String email = parseEmail(valueLabel);

        if (email == null) {
            errorList.add(new MZTabError(FormatErrorType.Email, lineNumber,
                Error_Header + defineLabel, valueLabel));
        }

        return email;
    }
    
/**
     * Parse valueLabel based on ORCID iD format. If exists parse error, add it
     * into {@link MZTabErrorList}.
     */
    @jakarta.annotation.Nullable
    private String checkOrcid(String defineLabel, String valueLabel) {
        checkWhitespaceAroundValue(defineLabel);
        String orcid = parseOrcid(valueLabel);

        if (orcid == null) {
            errorList.add(new MZTabError(FormatErrorType.Orcid, lineNumber,
                Error_Header + defineLabel, valueLabel));
        }

        return orcid;
    }

    /**
     * Warns about whitespace around an identifier, which the parser removes
     * (#250).
     */
    private void checkWhitespaceAroundValue(String defineLabel) {
        String raw = rawItems[2];
        String value = raw.trim();
        if (!value.isEmpty() && !raw.equals(value)) {
            errorList.add(new MZTabError(FormatErrorType.ValueWhitespace,
                lineNumber, Error_Header + defineLabel, raw, value));
        }
    }

    /**
     * Warns about the accession of a parameter (Warn-1035, Warn-1039).
     */
    private void checkAccession(String defineLabel, @jakarta.annotation.Nullable Parameter param) {
        checkParameterAccession(lineNumber, Error_Header + defineLabel, param).
            ifPresent(errorList::add);
    }

    /**
     * Parse {@link MetadataProperty} which depend on the
     * {@link MetadataElement}. If exists parse error, stop validate and throw
     * {@link MZTabException} directly.
     */
    @jakarta.annotation.Nullable
    private MetadataProperty checkProperty(MetadataElement element,
        String propertyName) throws MZTabException {
        if (isEmpty(propertyName)) {
            return null;
        }

        Optional<MetadataProperty> property = MetadataProperty.findProperty(element,
            propertyName);
        if (!property.isPresent()) {
            throw unknownKey(propertyName, Arrays.stream(MetadataProperty.values())
                .filter(p -> p.getElement() == element)
                .map(p -> (Object) p.getName()).toList());
        }

        return property.get();
    }

    /**
     * Parse valueLabel to {@link Parameter} If exists parse error, add it into
     * {@link MZTabErrorList}
     */
    private Parameter checkParameter(String defineLabel, String valueLabel) {
        Parameter param = parseParam(valueLabel);
        if (param == null) {
            errorList.add(new MZTabError(FormatErrorType.Param, lineNumber,
                Error_Header + defineLabel, valueLabel));
        }
        checkAccession(defineLabel, param);
        return param;
    }

    /**
     * Parse valueLabel to a list of '|' separated parameters. If exists parse
     * error, add it into {@link MZTabErrorList}
     */
    private List<Parameter> checkParameterList(String defineLabel,
        String valueLabel) {
        List<Parameter> paramList = parseParamList(valueLabel);

        if (paramList.isEmpty()) {
            errorList.add(new MZTabError(FormatErrorType.ParamList, lineNumber,
                Error_Header + defineLabel, valueLabel));
        }
        paramList.forEach(p -> checkAccession(defineLabel, p));

        return paramList;
    }

    /**
     * Parse valueLabel to a list of '|' separated extended parameters (mzTab-M
     * 2.1), whose values may be nested parameters. If exists parse error, add
     * it into {@link MZTabErrorList}
     */
    private List<ExtendedParameter> checkExtendedParameterList(String defineLabel,
        String valueLabel) {
        List<ExtendedParameter> paramList = parseExtendedParamList(valueLabel);

        if (paramList.isEmpty()) {
            errorList.add(new MZTabError(FormatErrorType.ParamList, lineNumber,
                Error_Header + defineLabel, valueLabel));
        }
        for (ExtendedParameter p : paramList) {
            checkAccession(defineLabel, p);
            checkAccession(defineLabel, p.getValueParameter());
        }

        return paramList;
    }

    /**
     * Parse valueLabel to a list of '|' separated parameters. If exists parse
     * error, add it into {@link MZTabErrorList}
     */
    @jakarta.annotation.Nullable
    private Publication checkPublication(Integer id, String defineLabel,
        String valueLabel) throws MZTabException {
        if (!context.getPublicationMap().
            containsKey(id)) {
            context.addPublication(metadata, new Publication().id(id));
        }
        // "There MUST NOT be whitespace around the | and : separators"
        // (mzTab-M 2.1 field reference, publication[n], l.268). The parser
        // removes it, so it is a warning (Warn-1041) while the general
        // whitespace rule is open upstream (HUPO-PSI/mzTab-M#175): around
        // "|" once per value (#383), around ":" per item (#250)
        if (hasWhitespaceAroundBar(valueLabel)) {
            errorList.add(new MZTabError(FormatErrorType.ValueWhitespace,
                lineNumber, Error_Header + defineLabel, valueLabel, "|"));
        }
        for (String item : valueLabel.split("\\|")) {
            String pub = item.trim();
            int colon = pub.indexOf(MZTabConstants.COLON);
            if (colon > 0 && (Character.isWhitespace(pub.charAt(colon - 1))
                || (colon + 1 < pub.length() && Character.isWhitespace(pub.charAt(colon + 1))))) {
                errorList.add(new MZTabError(FormatErrorType.ValueWhitespace,
                    lineNumber, Error_Header + defineLabel, valueLabel, pub));
            }
        }
        Publication publications = null;
        try {
            // the publication was added to the map above when the id was
            // missing, so the get does not return null
            publications = parsePublicationItems(java.util.Objects.requireNonNull(context.
                getPublicationMap().
                get(id), "checkPublication added the id to the publication map"), lineNumber, valueLabel);
            if (publications == null || publications.getPublicationItems() == null || publications.
                getPublicationItems().
                isEmpty()) {
                errorList.add(
                    new MZTabError(FormatErrorType.Publication, lineNumber,
                        Error_Header + defineLabel, valueLabel));
            }
        } catch (MZTabException ex) {
            errorList.add(ex.getError());
        }

        return publications;

    }

    /**
     * Parse valueLabel to a {@link java.net.URI} If exists parse error, add it
     * into {@link MZTabErrorList}
     */
    @jakarta.annotation.Nullable
    private java.net.URI checkURI(String defineLabel, String valueLabel,
        boolean mandatory) {
        if (null == parseString(valueLabel)) {
            if (mandatory) {
                // "null" value is supported when the ms_run[1-n]-location is unknown
                errorList.add(new MZTabError(LogicalErrorType.NotNULL,
                    lineNumber,
                    Error_Header + defineLabel, valueLabel));
            }
            return null;
        }

        java.net.URI uri = parseURI(valueLabel);
        if (uri == null) {
            errorList.add(new MZTabError(FormatErrorType.URI, lineNumber,
                Error_Header + defineLabel, valueLabel));
        } else {
            checkAbsolute(defineLabel, uri);
        }

        return uri;
    }

    /**
     * Warns about a URI without a scheme (#250).
     */
    private void checkAbsolute(String defineLabel, java.net.URI uri) {
        if (!uri.isAbsolute()) {
            errorList.add(new MZTabError(FormatErrorType.URINotAbsolute,
                lineNumber, Error_Header + defineLabel, uri.toString()));
        }
    }

    /**
     * Parse defineLabel to a index id number. If exists parse error, stop
     * validate and throw {@link MZTabException} directly.
     */
    private int checkIndex(String defineLabel, String id) throws MZTabException {
        try {
            Integer index = Integer.parseInt(id);
            if (index < 1) {
                throw new NumberFormatException();
            }

            return index;
        } catch (NumberFormatException e) {
            MZTabError error = new MZTabError(LogicalErrorType.IdNumber,
                lineNumber, Error_Header + defineLabel, id);
            throw new MZTabException(error);
        }
    }

    /**
     * Parse valueLabel to a {@link IndexedElement} If exists parse error, stop
     * validate and throw {@link MZTabException} directly.
     */
    private IndexedElement checkIndexedElement(String defineLabel,
        String valueLabel, MetadataElement element) throws MZTabException {
        IndexedElement indexedElement = parseIndexedElement(valueLabel, element);
        if (indexedElement == null) {
            String elements = bareIndexesAsElements(valueLabel, element);
            indexedElement = parseIndexedElement(elements, element);
            if (indexedElement != null) {
                reportBareIndexes(defineLabel, valueLabel, elements);
            }
        }
        if (indexedElement == null) {
            MZTabError error = new MZTabError(FormatErrorType.IndexedElement,
                lineNumber, Error_Header + defineLabel, valueLabel);
            throw new MZTabException(error);
        }

        return indexedElement;
    }

    /**
     * Parse valueLabel to a {@link IndexedElement} list. If exists parse error,
     * stop validate and throw {@link MZTabException} directly.
     */
    private List<IndexedElement> checkIndexedElementList(String defineLabel,
        String valueLabel, MetadataElement element) throws MZTabException {
        List<IndexedElement> indexedElementList = parseRefList(valueLabel,
            element);
        if (indexedElementList.isEmpty()) {
            String elements = bareIndexesAsElements(valueLabel, element);
            indexedElementList = parseRefList(elements, element);
            if (!indexedElementList.isEmpty()) {
                reportBareIndexes(defineLabel, valueLabel, elements);
            }
        }
        if (indexedElementList == null || indexedElementList.isEmpty()) {
            MZTabError error = new MZTabError(FormatErrorType.IndexedElement,
                lineNumber, Error_Header + defineLabel, valueLabel);
            throw new MZTabException(error);
        }
        return indexedElementList;
    }

    /**
     * The field reference gives references to metadata elements the type
     * Integer or Integer List, while its examples use the element form. Reads
     * each bare number n of the "|" separated value as element[n] (#404).
     *
     * @return the value with element[n] for each bare n, or null if it has none
     */
    @jakarta.annotation.Nullable
    private static String bareIndexesAsElements(String valueLabel,
        MetadataElement element) {
        String value = parseString(valueLabel);
        if (value == null) {
            return null;
        }
        boolean bare = false;
        List<String> items = new ArrayList<>();
        for (String item : value.split(Pattern.quote(MZTabConstants.BAR_S), -1)) {
            item = item.trim();
            if (item.matches("\\d+")) {
                bare = true;
                item = element + "[" + item + "]";
            }
            items.add(item);
        }
        if (!bare) {
            return null;
        }
        return String.join(MZTabConstants.BAR_S, items);
    }

    private void reportBareIndexes(String defineLabel, String valueLabel,
        @jakarta.annotation.Nullable String elements) {
        // called only when the re-parse with the element form succeeded, so
        // elements is not null; MZTabError renders a null value as an empty
        // string, which is repeated here
        errorList.add(new MZTabError(FormatErrorType.BareIndexReference,
            lineNumber, defineLabel, valueLabel, elements == null ? "" : elements));
    }

    /**
     * The metadata line including three parts: MTD {defineLabel} {valueLabel}
     *
     * In normal, define label structure like:
     * {@link MetadataElement}([id])(-{@link MetadataSubElement}[pid])(-{@link MetadataProperty})
     *
     * @see MetadataElement : Mandatory
     * @see MetadataSubElement : Optional
     * @see MetadataProperty : Optional.
     *
     * If exists parse error, add it into {@link MZTabErrorList}
     */
    private void parseNormalMetadata(String defineLabel, String valueLabel) throws MZTabException {
        Pattern pattern = Pattern.compile(MZTabConstants.REGEX_NORMAL_METADATA);
        Matcher matcher = pattern.matcher(defineLabel);

        // the whole key: with find(), a key such as title.x or
        // sample[1]-custom[1]-x was read as its first part (#417)
        if (matcher.matches() && matcher.group(9) == null) {
            // Stage 1: create Unit.
            MetadataElement element = MetadataElement.findElement(matcher.group(
                1));
            if (element == null) {
                throw unknownKey(matcher.group(1), Arrays.stream(MetadataElement.values())
                    .map(e -> (Object) e.getName()).toList());
            }
            // an element without properties was read from a key such as
            // custom[1]-x as well (#417)
            if (matcher.group(4) != null && WITHOUT_PROPERTIES.contains(element)) {
                throw unknownKey(matcher.group(5), List.of());
            }
            // the inner index of e.g. sample[1]-species[1] is numbered 1..n
            // like the element (#417); a repeated one is reported by parse
            if (matcher.group(7) != null) {
                checkIndex(defineLabel, matcher.group(7));
            }

            switch (element) {
                case MZTAB:
                    handleMzTab(element, matcher, defineLabel, valueLabel);
                    break;
                case TITLE:
                    handleTitle(defineLabel, valueLabel);
                    break;
                case DESCRIPTION:
                    handleDescription(defineLabel, valueLabel);
                    break;
                case SAMPLE_PROCESSING:
                    handleSampleProcessing(defineLabel, matcher, valueLabel);
                    break;
                case INSTRUMENT:
                    handleInstrument(defineLabel, matcher, element, valueLabel);
                    break;
                case SOFTWARE:
                    handleSoftware(defineLabel, matcher, element, valueLabel);
                    break;
                case PUBLICATION:
                    handlePublication(defineLabel, matcher, valueLabel);
                    break;
                case CONTACT:
                    handleContact(defineLabel, matcher, element, valueLabel);
                    break;
                case URI:
                    handleUri(defineLabel, matcher, valueLabel, false);
                    break;
                case EXTERNAL_STUDY_URI:
                    handleExternalStudyUri(defineLabel, matcher, valueLabel);
                    break;
                case QUANTIFICATION_METHOD:
                    handleQuantificationMethod(defineLabel, valueLabel);
                    break;
                case SMALL_MOLECULE:
                    handleSmallMolecule(element, matcher, defineLabel,
                        valueLabel);
                    break;
                case SMALL_MOLECULE_FEATURE:
                    handleSmallMoleculeFeature(element, matcher, defineLabel,
                        valueLabel);
                    break;
                case MS_RUN:
                    handleMsRun(defineLabel, matcher, element, valueLabel);
                    break;
                case SAMPLE:
                    handleSample(defineLabel, matcher, element, valueLabel);
                    break;
                case PROTOCOL:
                    handleProtocol(defineLabel, matcher, element, valueLabel);
                    break;
                case ASSAY:
                    handleAssay(matcher, defineLabel, element, valueLabel);
                    break;
                case STUDY_VARIABLE:
                    handleStudyVariable(defineLabel, matcher, element,
                        valueLabel);
                    break;
                case STUDY_VARIABLE_GROUP:
                    handleStudyVariableGroup(defineLabel, matcher, element,
                        valueLabel);
                    break;
                case CUSTOM:
                    handleCustom(defineLabel, matcher, valueLabel);
                    break;
                case CV:
                    handleCv(defineLabel, matcher, element, valueLabel);
                    break;
                case DATABASE:
                    handleDatabase(defineLabel, matcher, element, valueLabel);
                    break;
                case DERIVATIZATION_AGENT:
                    handleDerivatizationAgent(defineLabel, matcher, valueLabel);
                    break;
                case COLUNIT:
                case COLUNIT_SMALL_MOLECULE:
                case COLUNIT_SMALL_MOLECULE_FEATURE:
                case COLUNIT_SMALL_MOLECULE_EVIDENCE:
                    handleColunit(defineLabel, valueLabel);
                    break;
                case ID_CONFIDENCE_MEASURE:
                    handleIdConfidenceMeasure(defineLabel, matcher, valueLabel);
                    break;
                //opt column definitions are handled later
            }

        } else {
            // not a key of the form element[n]-property[n] (#417)
            throw unknownKey(defineLabel, List.of());
        }
    }

    /**
     * The elements whose key has no property: their handlers do not read one.
     */
    private static final Set<MetadataElement> WITHOUT_PROPERTIES = EnumSet.of(
        MetadataElement.TITLE, MetadataElement.DESCRIPTION,
        MetadataElement.SAMPLE_PROCESSING, MetadataElement.PUBLICATION,
        MetadataElement.URI, MetadataElement.EXTERNAL_STUDY_URI,
        MetadataElement.QUANTIFICATION_METHOD, MetadataElement.CUSTOM,
        MetadataElement.DERIVATIZATION_AGENT,
        MetadataElement.ID_CONFIDENCE_MEASURE);

    protected void handleIdConfidenceMeasure(String defineLabel, Matcher matcher,
        String valueLabel) throws MZTabException {
        Integer id;
        id = checkIndex(defineLabel, matcher.group(3));
        context.addIdConfidenceMeasure(metadata, id, checkParameter(
            defineLabel, valueLabel));
    }

    protected void handleColunit(String defineLabel, String valueLabel) throws MZTabErrorOverflowException {
        // In this stage, just store them into colUnitMap<defineLabel, valueLabel>.
        // after the section columns is created we will add the col unit.
        // #509: only the three mzTab-M small molecule colunit labels are
        // valid; the mzTab 1.0 colunit-protein/-peptide/-psm labels are
        // reported as MTDDefineLabel like any other unknown label
        if (!defineLabel.equals(Metadata.JSON_PROPERTY_COLUNIT_SMALL_MOLECULE)
            && !defineLabel.equals(
                Metadata.JSON_PROPERTY_COLUNIT_SMALL_MOLECULE_EVIDENCE)
            && !defineLabel.equals(
                Metadata.JSON_PROPERTY_COLUNIT_SMALL_MOLECULE_FEATURE)) {
            errorList.add(new MZTabError(
                FormatErrorType.MTDDefineLabel, lineNumber,
                defineLabel));
        } else {
            // only the first "=" separates the column name from the
            // parameter, whose value may contain one
            String[] colunitDef = valueLabel.split("=", 2);
            if (colunitDef.length != 2) {
                errorList.add(new MZTabError(
                    FormatErrorType.InvalidColunitFormat, lineNumber, valueLabel));
                // no parameter to read (#409)
                return;
            }
            Parameter p = checkParameter(defineLabel, colunitDef[1]);
            String columnName = colunitDef[0];
            if (columnName == null) {
                errorList.add(new MZTabError(
                    FormatErrorType.InvalidColunitFormat, lineNumber, valueLabel));
            } else {
                if (defineLabel.equals(
                    Metadata.JSON_PROPERTY_COLUNIT_SMALL_MOLECULE)) {
                    context.addSmallMoleculeColUnit(metadata, columnName, p);
                } else if (defineLabel.equals(
                    Metadata.JSON_PROPERTY_COLUNIT_SMALL_MOLECULE_FEATURE)) {
                    context.addSmallMoleculeFeatureColUnit(metadata, columnName,
                        p);
                } else if (defineLabel.equals(
                    Metadata.JSON_PROPERTY_COLUNIT_SMALL_MOLECULE_EVIDENCE)) {
                    context.
                        addSmallMoleculeEvidenceColUnit(metadata, columnName, p);
                } else {
                    errorList.add(new MZTabError(
                        FormatErrorType.MTDDefineLabel, lineNumber,
                        defineLabel));
                }
            }
        }
    }

    protected void handleDatabase(String defineLabel, Matcher matcher,
        MetadataElement element, String valueLabel) throws MZTabException {
        Integer id;
        MetadataProperty property;
        id = checkIndex(defineLabel, matcher.group(3));
        property = checkProperty(element, matcher.group(5));
        addDatabase(context, metadata, property, id, defineLabel, valueLabel);
    }

    protected void handleCv(String defineLabel, Matcher matcher,
        MetadataElement element, String valueLabel) throws MZTabException {
        Integer id;
        MetadataProperty property;
        id = checkIndex(defineLabel, matcher.group(3));
        property = checkProperty(element, matcher.group(5));
        addCv(context, metadata, property, id, defineLabel, valueLabel);
    }

    protected void handleStudyVariable(String defineLabel, Matcher matcher,
        MetadataElement element, String valueLabel) throws MZTabException, MZTabErrorOverflowException {
        Integer id;
        MetadataProperty property;
        id = checkIndex(defineLabel, matcher.group(3));
        property = checkProperty(element, matcher.group(5));
        addStudyVariable(context, metadata, property, defineLabel, valueLabel,
            id);
    }

    protected void handleStudyVariableGroup(String defineLabel, Matcher matcher,
        MetadataElement element, String valueLabel) throws MZTabException {
        Integer id = checkIndex(defineLabel, matcher.group(3));
        MetadataProperty property = checkProperty(element, matcher.group(5));
        addStudyVariableGroup(context, metadata, property, defineLabel, valueLabel, id);
    }

    protected void handleAssay(Matcher matcher, String defineLabel,
        MetadataElement element, String valueLabel) throws MZTabException {
        Integer id;
        MetadataProperty property;
        // indexed properties, assay[1-n]-custom[1-n] and
        // assay[1-n]-parameter[1-n], are added in the order of their lines
        id = checkIndex(defineLabel, matcher.group(3));
        property = checkProperty(element, matcher.group(5));
        // the line a missing assay name is reported at (#336)
        context.addAssayLine(id, lineNumber);
        addAssay(context, metadata, property, defineLabel, valueLabel, id);
    }

    protected void handleSample(String defineLabel, Matcher matcher,
        MetadataElement element, String valueLabel) throws MZTabException {
        Integer id;
        MetadataProperty property;
        id = checkIndex(defineLabel, matcher.group(3));
        property = checkProperty(element, matcher.group(5));
        addSample(context, metadata, property, id, defineLabel, valueLabel);
    }

    protected void handleProtocol(String defineLabel, Matcher matcher,
        MetadataElement element, String valueLabel) throws MZTabException {
        Integer id = checkIndex(defineLabel, matcher.group(3));
        MetadataProperty property = checkProperty(element, matcher.group(5));
        addProtocol(context, metadata, property, id, defineLabel, valueLabel);
    }

    protected void handleCustom(String defineLabel, Matcher matcher,
        String valueLabel) throws MZTabException {
        Integer id;
        id = checkIndex(defineLabel, matcher.group(3));
        context.addCustomItem(metadata, id, checkParameter(
            defineLabel, valueLabel));
    }

    protected void handleDerivatizationAgent(String defineLabel, Matcher matcher,
        String valueLabel) throws MZTabException {
        Integer id;
        id = checkIndex(defineLabel, matcher.group(3));
        context.addDerivatizationAgentItem(metadata, id, checkParameter(
            defineLabel, valueLabel));
    }

    protected void handleMsRun(String defineLabel, Matcher matcher,
        MetadataElement element, String valueLabel) throws MZTabException {
        Integer id;
        MetadataProperty property;
        id = checkIndex(defineLabel, matcher.group(3));
        property = checkProperty(element, matcher.group(5));
        addMsRun(context, metadata, property, id, defineLabel, valueLabel);
    }

    protected void handleSmallMoleculeFeature(MetadataElement element,
        Matcher matcher, String defineLabel, String valueLabel) throws MZTabException {
        MetadataProperty property;
        property = checkProperty(element, matcher.group(5));
        if (property == null) {
            MZTabError error = new MZTabError(
                FormatErrorType.MTDDefineLabel,
                lineNumber, defineLabel + "-" + valueLabel);
            throw new MZTabException(error);
        }
        if (property == MetadataProperty.SMALL_MOLECULE_FEATURE_QUANTIFICATION_UNIT) {
            if (metadata.
                getSmallMoleculeFeatureQuantificationUnit() != null) {
                throw new MZTabException(new MZTabError(
                    LogicalErrorType.DuplicationDefine,
                    lineNumber, defineLabel));
            }
            metadata.setSmallMoleculeFeatureQuantificationUnit(
                checkParameter(defineLabel, valueLabel));
        }
    }

    protected void handleSmallMolecule(MetadataElement element, Matcher matcher,
        String defineLabel, String valueLabel) throws MZTabException {
        MetadataProperty property;
        property = checkProperty(element, matcher.group(5));
        if (property == null) {
            MZTabError error = new MZTabError(
                FormatErrorType.MTDDefineLabel,
                lineNumber, defineLabel + "-" + valueLabel);
            throw new MZTabException(error);
        }
        if (property == MetadataProperty.SMALL_MOLECULE_QUANTIFICATION_UNIT) {
            if (metadata.getSmallMoleculeQuantificationUnit() != null) {
                throw new MZTabException(new MZTabError(
                    LogicalErrorType.DuplicationDefine,
                    lineNumber, defineLabel));
            }
            metadata.setSmallMoleculeQuantificationUnit(
                checkParameter(defineLabel, valueLabel));
        } else if (property == MetadataProperty.SMALL_MOLECULE_IDENTIFICATION_RELIABILITY) {
            if (metadata.
                getSmallMoleculeIdentificationReliability() != null) {
                throw new MZTabException(new MZTabError(
                    LogicalErrorType.DuplicationDefine,
                    lineNumber, defineLabel));
            }
            metadata.setSmallMoleculeIdentificationReliability(
                checkParameter(defineLabel, valueLabel));
        }
    }

    protected void handleQuantificationMethod(String defineLabel,
        String valueLabel) throws MZTabException {
        if (metadata.getQuantificationMethod() != null) {
            throw new MZTabException(new MZTabError(
                LogicalErrorType.DuplicationDefine, lineNumber,
                defineLabel));
        }
        metadata.
            setQuantificationMethod(checkParameter(defineLabel, valueLabel));
    }

    protected void handleExternalStudyUri(String defineLabel, Matcher matcher,
        String valueLabel) throws MZTabException {
        Integer id;
        id = checkIndex(defineLabel, matcher.group(3));
        URI uri = checkURI(defineLabel, valueLabel, false);
        metadata.addExternalStudyUriItem(new Uri().id(id).
            value(uri));
    }

    protected void handleUri(String defineLabel, Matcher matcher,
        String valueLabel, boolean mandatory) throws MZTabException {
        Integer id;
        id = checkIndex(defineLabel, matcher.group(3));
        URI uri = checkURI(defineLabel, valueLabel, mandatory);
        metadata.addUriItem(new Uri().id(id).
            value(uri));
    }

    protected void handleContact(String defineLabel, Matcher matcher,
        MetadataElement element, String valueLabel) throws MZTabException {
        Integer id;
        MetadataProperty property;
        id = checkIndex(defineLabel, matcher.group(3));
        property = checkProperty(element, matcher.group(5));
        addContact(context, metadata, property, id, valueLabel, defineLabel);
    }

    protected void handlePublication(String defineLabel, Matcher matcher,
        String valueLabel) throws MZTabException {
        Integer id;
        id = checkIndex(defineLabel, matcher.group(3));
        checkPublication(id, defineLabel, valueLabel);
    }

    protected void handleSoftware(String defineLabel, Matcher matcher,
        MetadataElement element, String valueLabel) throws MZTabErrorOverflowException, MZTabException {
        Integer id;
        MetadataProperty property;
        id = checkIndex(defineLabel, matcher.group(3));
        property = checkProperty(element, matcher.group(5));
        addSoftware(context, metadata, property, defineLabel, valueLabel, id);
    }

    protected void handleInstrument(String defineLabel, Matcher matcher,
        MetadataElement element, String valueLabel) throws MZTabException {
        Integer id;
        MetadataProperty property;
        Parameter param;
        id = checkIndex(defineLabel, matcher.group(3));
        property = checkProperty(element, matcher.group(5));
        param = checkParameter(defineLabel, valueLabel);
        addInstrument(context, metadata, property, id, param);
    }

    protected void handleSampleProcessing(String defineLabel, Matcher matcher,
        String valueLabel) throws MZTabException {
        Integer id;
        id = checkIndex(defineLabel, matcher.group(3));
        addSampleProcessing(context, metadata, id, checkParameterList(
            defineLabel, valueLabel));
    }

    protected void handleDescription(String defineLabel, String valueLabel) throws MZTabException {
        if (metadata.getDescription() != null) {
            throw new MZTabException(new MZTabError(
                LogicalErrorType.DuplicationDefine, lineNumber,
                defineLabel));
        }
        metadata.setDescription(valueLabel);
    }

    protected void handleTitle(String defineLabel, String valueLabel) throws MZTabException {
        if (metadata.getTitle() != null) {
            throw new MZTabException(new MZTabError(
                LogicalErrorType.DuplicationDefine, lineNumber,
                defineLabel));
        }
        metadata.setTitle(valueLabel);
    }

    protected void handleMzTab(MetadataElement element, Matcher matcher,
        String defineLabel, String valueLabel) throws MZTabException {
        MetadataProperty property;
        property = checkProperty(element, matcher.group(5));
        if (property == null) {
            MZTabError error = new MZTabError(
                FormatErrorType.MTDDefineLabel,
                lineNumber, defineLabel + "-" + valueLabel);
            throw new MZTabException(error);
        }
        switch (property) {
            case MZTAB_VERSION:
                if (metadata.getMzTabVersion() != null) {
                    throw new MZTabException(new MZTabError(
                        LogicalErrorType.DuplicationDefine,
                        lineNumber, defineLabel));
                }
                if (parseMzTabVersion(valueLabel) == null) {
                    throw new MZTabException(new MZTabError(
                        FormatErrorType.MZTabVersion, lineNumber,
                        defineLabel, valueLabel));
                }

                metadata.mzTabVersion(valueLabel);
                break;
            case MZTAB_ID:
                if (metadata.getMzTabID() != null) {
                    throw new MZTabException(new MZTabError(
                        LogicalErrorType.DuplicationDefine,
                        lineNumber, defineLabel));
                }
                if (parseString(valueLabel) == null) {
                    throw new MZTabException(new MZTabError(
                        FormatErrorType.MZTabId, lineNumber,
                        defineLabel, valueLabel));
                }
                metadata.mzTabID(parseString(valueLabel));
                break;
            case MZTAB_PROFILE:
                if (metadata.getMzTabProfile() != null) {
                    throw new MZTabException(new MZTabError(
                        LogicalErrorType.DuplicationDefine,
                        lineNumber, defineLabel));
                }
                MzTabProfile profile = MzTabProfile.findProfile(valueLabel);
                if (profile == null) {
                    // Unknown/unsupported profile value: report but do not abort,
                    // the profile will be inferred from the sections present.
                    errorList.add(new MZTabError(
                        FormatErrorType.MZTabProfile, lineNumber,
                        defineLabel, valueLabel));
                } else {
                    metadata.mzTabProfile(profile);
                }
                break;
            default:
                MZTabError error = new MZTabError(
                    FormatErrorType.MTDDefineLabel,
                    lineNumber, defineLabel + "-" + valueLabel);
                throw new MZTabException(error);
        }
    }
    
    private <T> void validate(T t, RefiningValidator<T> validator, MZTabParserContext context, MZTabErrorList errorList) {
        validator.validateRefine(t, context).forEach((error) -> {
            errorList.add(error);
        });
    }

    /**
     * Refine the metadata, and check whether missing some important
     * information. fixed_mode, variable_mode must provide in the Complete file.
     * Detail information see specification 5.5
     *
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException if any.
     */
    public void refineNormalMetadata() throws MZTabException {
        // references read above their element; reported in refineReferences
        context.resolveForwardReferences(metadata);
        validate(metadata, new MzTabVersionValidator(), context, errorList);
        validate(metadata, new MzTabVersionMismatchValidator(), context, errorList);
        validate(metadata, new MzTabIdValidator(), context, errorList);
        validate(metadata, new SoftwareValidator(), context, errorList);
        validate(metadata, new AssayValidator(), context, errorList);
        validate(metadata, new ProtocolValidator(), context, errorList);
        validate(metadata, new StudyVariableValidator(), context, errorList);
        validate(metadata, new StudyVariableFactorsValidator(), context, errorList);
        validate(metadata, new StudyVariableGroupValidator(), context, errorList);
        validate(metadata, new MsRunValidator(), context, errorList);
        validate(metadata, new CvValidator(), context, errorList);
        // Per-entry database consistency checks. Whether a database section is
        // required at all is decided by the profile validator based on the
        // sections present (see MzTabProfileValidator). The conditional
        // requirement checks for quantification_method,
        // small_molecule-quantification_unit,
        // small_molecule_feature-quantification_unit and id_confidence_measure
        // are likewise handled there.
        validate(metadata, new DatabaseValidator(), context, errorList);
    }

    /**
     * Checks the references between metadata elements: every study variable
     * lists its assays, and every instrument and sample is referenced. A
     * missing reference does not prevent reading the file, so these checks
     * run after the model has been built.
     *
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorOverflowException
     * if the maximum number of messages is exceeded.
     */
    public void refineReferences() {
        validate(metadata, new ForwardReferenceValidator(), context, errorList);
        validate(metadata, new StudyVariableAssayRefsValidator(), context, errorList);
        validate(metadata, new InstrumentValidator(), context, errorList);
        validate(metadata, new SampleValidator(), context, errorList);
    }

    /**
     * <p>
     * Getter for the field <code>metadata</code>.</p>
     *
     * @return a {@link org.lifstools.mztab2.model.Metadata} object.
     */
    public Metadata getMetadata() {
        return metadata;
    }

    private void addSampleProcessing(MZTabParserContext context,
        Metadata metadata, Integer id,
        List<Parameter> checkParameterList) throws MZTabException {
        SampleProcessing sp = context.addSampleProcessing(metadata, id,
            checkParameterList);
        if (sp == null) {
            throw new MZTabException(new MZTabError(LogicalErrorType.NULL,
                lineNumber,
                Metadata.JSON_PROPERTY_SAMPLE_PROCESSING + "[" + id + "]"));
        }
    }

    /**
     * <p>
     * handleParam.</p>
     *
     * @param defineLabel a {@link java.lang.String} object.
     * @param valueLabel a {@link java.lang.String} object.
     * @param errorType a
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType} object.
     * @param lineNumber a int.
     * @param consumer a {@link java.util.function.Consumer} object.
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorOverflowException
     * if any.
     */
    public void handleParam(String defineLabel, String valueLabel,
        MZTabErrorType errorType, int lineNumber,
        Consumer<Parameter> consumer) throws MZTabErrorOverflowException {
        Parameter param;
        param = checkParameter(defineLabel, valueLabel);
        if (param != null && (param.getValue() == null || param.getValue().
            trim().
            length() == 0)) {
            errorList.add(new MZTabError(errorType, lineNumber, valueLabel));
        } else {
            consumer.accept(param);
        }
    }

    private void addInstrument(MZTabParserContext context, Metadata metadata,
        @jakarta.annotation.Nullable MetadataProperty property,
        Integer id,
        Parameter param) throws MZTabException {
        Instrument instrument = null;

        if (property == null) {
            MZTabError error = new MZTabError(
                FormatErrorType.MTDDefineLabel,
                lineNumber,
                Metadata.JSON_PROPERTY_INSTRUMENT + "[" + id + "]" + "-" + property);
            throw new MZTabException(error);
        }

        switch (property) {
            case INSTRUMENT_NAME:
                instrument = context.addInstrumentName(metadata, id, param);
                break;
            case INSTRUMENT_SOURCE:
                instrument = context.addInstrumentSource(metadata, id, param);
                break;
            case INSTRUMENT_ANALYZER:
                instrument = context.addInstrumentAnalyzer(metadata, id, param);
                break;
            case INSTRUMENT_DETECTOR:
                instrument = context.addInstrumentDetector(metadata, id, param);
                break;
            default:
                MZTabError error = new MZTabError(
                    FormatErrorType.MTDDefineLabel,
                    lineNumber,
                    Metadata.JSON_PROPERTY_INSTRUMENT + "[" + id + "]" + "-" + property);
                throw new MZTabException(error);
        }
        if (instrument == null) {
            if (param == null) {
                // the value is not a parameter, e.g. a name with unquoted
                // commas: reported by checkParameter (Error-1012). The
                // instrument is still defined, so that references to it
                // resolve, and the other lines are still checked.
                context.addInstrument(metadata, new Instrument().id(id));
                return;
            }
            throw new MZTabException(new MZTabError(LogicalErrorType.NULL,
                lineNumber, Metadata.JSON_PROPERTY_INSTRUMENT + "[" + id + "]"));
        }
    }

    private void addSoftware(MZTabParserContext context, Metadata metadata,
        @jakarta.annotation.Nullable MetadataProperty property,
        String defineLabel,
        String valueLabel, Integer id) throws MZTabErrorOverflowException, MZTabException {
        Parameter param = null;
        Software software = null;
        if (property == null) {
            param = checkParameter(defineLabel, valueLabel);
            if (param != null && (param.getValue() == null || param.getValue().
                trim().
                length() == 0)) {
                // this is a warn.
                errorList.add(new MZTabError(LogicalErrorType.SoftwareVersion,
                    lineNumber, valueLabel));
            }
            software = context.addSoftwareParameter(metadata, id, param);
        } else {
            switch (property) {
                case SOFTWARE_SETTING:
                    software = context.addSoftwareSetting(metadata, id,
                        valueLabel);
                    break;
                default:
                    MZTabError error = new MZTabError(
                        FormatErrorType.MTDDefineLabel,
                        lineNumber, defineLabel + "-" + valueLabel);
                    throw new MZTabException(error);
            }
        }
        if (software == null) {
            if (property == null && param == null) {
                // the value is not a parameter: reported by checkParameter
                // (Error-1012). The software is still defined, and the
                // other lines are still checked.
                context.addSoftware(metadata, new Software().id(id));
                return;
            }
            throw new MZTabException(new MZTabError(LogicalErrorType.NULL,
                lineNumber, Metadata.JSON_PROPERTY_SOFTWARE + "[" + id + "]"));
        }
    }

    private void addContact(MZTabParserContext context, Metadata metadata,
        @jakarta.annotation.Nullable MetadataProperty property,
        Integer id,
        String valueLabel, String defineLabel) throws MZTabException {
        Contact contact = null;
        if (property == null) {
            MZTabError error = new MZTabError(
                FormatErrorType.MTDDefineLabel,
                lineNumber, defineLabel + "-" + valueLabel);
            throw new MZTabException(error);
        }
        switch (property) {
            case CONTACT_NAME:
                contact = context.addContactName(metadata, id, valueLabel);
                break;
            case CONTACT_AFFILIATION:
                contact = context.
                    addContactAffiliation(metadata, id, valueLabel);
                break;
            case CONTACT_EMAIL:
                checkEmail(defineLabel, valueLabel);
                contact = context.addContactEmail(metadata, id, valueLabel);
                break;
            case CONTACT_ORCID:
                checkOrcid(defineLabel, valueLabel);
                contact = context.addContactOrcid(metadata, id, valueLabel);
                break;    
            default:
                MZTabError error = new MZTabError(
                    FormatErrorType.MTDDefineLabel,
                    lineNumber, defineLabel + "-" + valueLabel);
                throw new MZTabException(error);
        }
        if (contact == null) {
            throw new MZTabException(new MZTabError(LogicalErrorType.NULL,
                lineNumber, Metadata.JSON_PROPERTY_CONTACT + "[" + id + "]"));
        }
    }

    private void addProtocol(MZTabParserContext context, Metadata metadata,
        @jakarta.annotation.Nullable MetadataProperty property, Integer id, String defineLabel,
        String valueLabel) throws MZTabException {
        if (property == null) {
            // protocol[1-n] has no value of its own: its name is
            // protocol[1-n]-name
            throw new MZTabException(new MZTabError(
                FormatErrorType.MTDDefineLabel, lineNumber, defineLabel));
        }
        switch (property) {
            case PROTOCOL_NAME:
                context.addProtocolName(metadata, id, valueLabel);
                break;
            case PROTOCOL_TYPE:
                // a type that is not a parameter is reported as Error-1012;
                // the protocol is still defined, so that references to it
                // resolve
                context.addProtocolType(metadata, id,
                    checkParameter(defineLabel, valueLabel));
                break;
            case PROTOCOL_DESCRIPTION:
                context.addProtocolDescription(metadata, id, valueLabel);
                break;
            case PROTOCOL_PARAMETERS:
                context.addProtocolParameters(metadata, id,
                    checkExtendedParameterList(defineLabel, valueLabel));
                break;
            default:
                throw new MZTabException(new MZTabError(
                    FormatErrorType.MTDDefineLabel, lineNumber, defineLabel));
        }
    }

    private void addMsRun(MZTabParserContext context, Metadata metadata,
        @jakarta.annotation.Nullable MetadataProperty property,
        Integer id,
        String defineLabel, String valueLabel) throws MZTabException {
        MsRun msRun = null;
        // set for the properties whose value is a parameter
        boolean paramProperty = false;
        Parameter param = null;
        if (property == null) {
            msRun = context.addMsRun(metadata, new MsRun().id(id).
                name(valueLabel));
        } else {
            switch (property) {
                case MS_RUN_NAME:
                    // MsRun.name of the schema, written by MsRunSerializer;
                    // the field reference has no ms_run[1-n]-name yet
                    // (#387, HUPO-PSI/mzTab-M#214)
                    msRun = context.addMsRunName(metadata, id, valueLabel);
                    break;
                case MS_RUN_LOCATION:
                    // "null" MUST be used when the location is unknown
                    // addMsRunLocation accepts a null location by design (an
                    // invalid URI is reported by checkURI), but its parameter
                    // is not annotated @Nullable, hence the pass-through
                    msRun = context.addMsRunLocation(metadata, id, passNullable(checkURI(
                        defineLabel, valueLabel, false)));
                    break;
                case MS_RUN_INSTRUMENT_REF:
                    IndexedElement instrumentRef = checkIndexedElement(
                        defineLabel, valueLabel, MetadataElement.INSTRUMENT);
                    Instrument instrument = context.getInstrumentMap().
                        get(instrumentRef.getId());
                    if (instrument == null) {
                        context.addForwardReference(new ForwardReference(
                            lineNumber, defineLabel, valueLabel,
                            MetadataElement.MS_RUN, id,
                            MetadataElement.INSTRUMENT, instrumentRef.getId()));
                        return;
                    }
                    msRun = context.addMsRunInstrumentRef(metadata, id,
                        instrument);
                    break;
                case MS_RUN_FORMAT:
                    paramProperty = true;
                    param = checkParameter(defineLabel, valueLabel);
                    msRun = context.addMsRunFormat(metadata, id, param);
                    break;
                case MS_RUN_ID_FORMAT:
                    paramProperty = true;
                    param = checkParameter(defineLabel, valueLabel);
                    msRun = context.addMsRunIdFormat(metadata, id, param);
                    break;
                case MS_RUN_FRAGMENTATION_METHOD:
                    paramProperty = true;
                    param = checkParameter(defineLabel, valueLabel);
                    msRun = context.addMsRunFragmentationMethod(metadata, id, param);
                    break;
                case MS_RUN_SCAN_POLARITY:
                    paramProperty = true;
                    param = checkParameter(defineLabel, valueLabel);
                    msRun = context.addMsRunScanPolarity(metadata, id, param);
                    break;
                case MS_RUN_HASH:
                    msRun = context.addMsRunHash(metadata, id, valueLabel);
                    break;
                case MS_RUN_HASH_METHOD:
                    paramProperty = true;
                    param = checkParameter(defineLabel, valueLabel);
                    msRun = context.addMsRunHashMethod(metadata, id, param);
                    break;
                case MS_RUN_USI_IDENTIFIER:
                    msRun = context.addMsRunUsiIdentifier(metadata, id, valueLabel);
                    break;
                case MS_RUN_PARAMETERS:
                    // ms_run[1-n]-parameters, or ms_run[1-n]-parameter[1-n]
                    List<ExtendedParameter> parameters = checkExtendedParameterList(
                        defineLabel, valueLabel);
                    msRun = context.addMsRunParameters(metadata, id, parameters);
                    if (msRun == null && parameters.isEmpty()) {
                        // reported by checkExtendedParameterList (Error-1013);
                        // the ms_run is still defined, so that references to
                        // it resolve.
                        context.addMsRun(metadata, new MsRun().id(id));
                        return;
                    }
                    break;
                default:
                    MZTabError error = new MZTabError(
                        FormatErrorType.MTDDefineLabel,
                        lineNumber, defineLabel + "-" + valueLabel);
                    throw new MZTabException(error);
            }
        }
        if (msRun == null) {
            if (paramProperty && param == null) {
                // the value is not a parameter: reported by checkParameter
                // (Error-1012). The ms_run is still defined, so that
                // references to it resolve, and the other lines are still
                // checked.
                context.addMsRun(metadata, new MsRun().id(id));
                return;
            }
            throw new MZTabException(new MZTabError(LogicalErrorType.NULL,
                lineNumber, Metadata.JSON_PROPERTY_MS_RUN + "[" + id + "]"));
        }
    }

    private void addDatabase(MZTabParserContext context, Metadata metadata,
        @jakarta.annotation.Nullable MetadataProperty property,
        Integer id,
        String defineLabel, String valueLabel) throws MZTabException {
        Database database = null;
        if (property == null) {
            database = context.addDatabase(metadata, new Database().id(id).
                param(checkParameter(defineLabel, valueLabel)));
        } else {
            switch (property) {
                case DATABASE_PREFIX:
                    // written before the ":" of each identifier (#250)
                    if (!MZTabConstants.NULL.equals(valueLabel) && !valueLabel.matches("[^:\\s]+")) {
                        errorList.add(new MZTabError(FormatErrorType.DatabasePrefix,
                            lineNumber, Error_Header + defineLabel, valueLabel));
                    }
                    // the null marker of the "no database" case is null in
                    // the model, as in the tables (#288), and JSON null
                    // (mzTab-M 2.1 format specification l.319) (#390)
                    database = context.addDatabasePrefix(metadata, id,
                        passNullable(MZTabConstants.NULL.equals(valueLabel) ? null : valueLabel));
                    break;
                case DATABASE_VERSION:
                    database = context.addDatabaseVersion(metadata, id,
                        valueLabel);
                    break;
                case DATABASE_URI:
                    database = context.addDatabaseUri(metadata, id, passNullable(checkURI(
                        defineLabel,
                        valueLabel, false)));
                    break;
                default:
                    MZTabError error = new MZTabError(
                        FormatErrorType.MTDDefineLabel,
                        lineNumber, defineLabel + "-" + valueLabel);
                    throw new MZTabException(error);
            }
        }
        if (database == null) {
            throw new MZTabException(new MZTabError(LogicalErrorType.NULL,
                lineNumber, Metadata.JSON_PROPERTY_DATABASE + "[" + id + "]"));
        }
    }

    private void addSample(MZTabParserContext context, Metadata metadata,
        @jakarta.annotation.Nullable MetadataProperty property,
        Integer id,
        String defineLabel, String valueLabel) throws MZTabException {
        if (property == null) {
            context.addSample(metadata, new Sample().id(id).
                name(valueLabel));
        } else {
            switch (property) {
                case SAMPLE_SPECIES:
                    context.addSampleSpecies(metadata, id, checkParameter(
                        defineLabel, valueLabel));
                    break;
                case SAMPLE_TISSUE:
                    context.addSampleTissue(metadata, id, checkParameter(
                        defineLabel, valueLabel));
                    break;
                case SAMPLE_CELL_TYPE:
                    context.addSampleCellType(metadata, id, checkParameter(
                        defineLabel, valueLabel));
                    break;
                case SAMPLE_DISEASE:
                    context.addSampleDisease(metadata, id, checkParameter(
                        defineLabel, valueLabel));
                    break;
                case SAMPLE_DESCRIPTION:
                    context.addSampleDescription(metadata, id, valueLabel);
                    break;
                case SAMPLE_CUSTOM:
                    context.addSampleCustom(metadata, id, checkParameter(
                        defineLabel, valueLabel));
                    break;
                default:
                    MZTabError error = new MZTabError(
                        FormatErrorType.MTDDefineLabel,
                        lineNumber, defineLabel + "-" + valueLabel);
                    throw new MZTabException(error);
            }
        }
    }

    private void addAssay(MZTabParserContext context, Metadata metadata,
        @jakarta.annotation.Nullable MetadataProperty property,
        String defineLabel,
        String valueLabel, Integer id) throws MZTabException {
        IndexedElement indexedElement;
        if (property == null) {
            context.addAssay(metadata, new Assay().id(id).
                name(valueLabel));
        } else {
            switch (property) {
                case ASSAY_CUSTOM:
                    context.addAssayCustom(metadata, id, checkParameter(
                        defineLabel, valueLabel));
                    break;
                case ASSAY_EXTERNAL_URI:
                    context.addAssayExternalUri(metadata, id, passNullable(checkURI(
                        defineLabel,
                        valueLabel, false)));
                    break;
                case ASSAY_SAMPLE_REF:
                    indexedElement = checkIndexedElement(defineLabel, valueLabel,
                        MetadataElement.SAMPLE);
                    Sample sample = context.getSampleMap().
                        get(indexedElement.getId());
                    if (sample == null) {
                        context.addForwardReference(new ForwardReference(
                            lineNumber, defineLabel, valueLabel,
                            MetadataElement.ASSAY, id,
                            MetadataElement.SAMPLE, indexedElement.getId()));
                    } else {
                        context.addAssaySample(metadata, id, sample);
                    }
                    break;
                case ASSAY_MS_RUN_REF:
                    // one run per line; jmzTab-m up to 1.0.8 joined them with "|" (#406)
                    List<IndexedElement> runRefs;
                    if (valueLabel.contains(MZTabConstants.BAR_S)) {
                        runRefs = checkIndexedElementList(defineLabel,
                            valueLabel, MetadataElement.MS_RUN);
                        errorList.add(new MZTabError(
                            FormatErrorType.JoinedReferenceList, lineNumber,
                            defineLabel, valueLabel));
                    } else {
                        runRefs = List.of(checkIndexedElement(defineLabel,
                            valueLabel, MetadataElement.MS_RUN));
                    }
                    for (IndexedElement runRef : runRefs) {
                        MsRun msRun = context.getMsRunMap().get(runRef.getId());
                        if (msRun == null) {
                            context.addForwardReference(new ForwardReference(
                                lineNumber, defineLabel, valueLabel,
                                MetadataElement.ASSAY, id,
                                MetadataElement.MS_RUN, runRef.getId()));
                        } else {
                            context.addAssayMsRun(metadata, id, msRun);
                        }
                    }
                    break;
                case ASSAY_PROTOCOL_REFS:
                    List<IndexedElement> protocolRefs = checkIndexedElementList(
                        defineLabel, valueLabel, MetadataElement.PROTOCOL);
                    protocolRefs.stream().
                        filter(i ->
                            Collections.frequency(protocolRefs, i) > 1).
                        collect(Collectors.toSet()).
                        forEach((protocolRef) ->
                        {
                            errorList.add(new MZTabError(
                                LogicalErrorType.DuplicationID, lineNumber,
                                valueLabel));
                        });
                    // protocols are usually defined after the assays: they
                    // are recorded by id and resolved/validated once the
                    // whole section is parsed (see ProtocolValidator).
                    for (IndexedElement e : protocolRefs) {
                        Protocol protocol = context.getProtocolMap().get(e.getId());
                        context.addAssayProtocolRef(metadata, id,
                            protocol != null ? protocol : new Protocol().id(e.getId()));
                    }
                    break;
                case ASSAY_PARAMETERS:
                    // assay[1-n]-parameters, or assay[1-n]-parameter[1-n]
                    context.addAssayParameters(metadata, id,
                        checkExtendedParameterList(defineLabel, valueLabel));
                    break;
                default:
                    MZTabError error = new MZTabError(
                        FormatErrorType.MTDDefineLabel,
                        lineNumber, defineLabel + "-" + valueLabel);
                    throw new MZTabException(error);
            }
        }
    }

    private void addStudyVariable(MZTabParserContext context, Metadata metadata,
        @jakarta.annotation.Nullable MetadataProperty property,
        String defineLabel,
        String valueLabel, Integer id) throws MZTabErrorOverflowException, MZTabException {
        List<IndexedElement> indexedElementList;
        if (property == null) {
            StudyVariable existing = context.getStudyVariableMap().get(id);
            if (existing != null) {
                // properties read before the name line must not be lost
                existing.setName(valueLabel);
            } else {
                context.addStudyVariable(metadata, new StudyVariable().id(id).
                    name(valueLabel));
            }
        } else {
            switch (property) {
                case STUDY_VARIABLE_ASSAY_REFS:
                    indexedElementList = checkIndexedElementList(defineLabel,
                        valueLabel, MetadataElement.ASSAY);
                    // detect duplicates
                    indexedElementList.stream().
                        filter(i ->
                            Collections.frequency(indexedElementList, i) > 1).
                        collect(Collectors.toSet()).
                        forEach((indexedElement) ->
                        {
                            errorList.add(new MZTabError(
                                LogicalErrorType.DuplicationID, lineNumber,
                                valueLabel));
                        });
                    // Resolve assays that are already defined; assays defined
                    // later in the metadata section are recorded by id and
                    // resolved/validated once the whole section is parsed (see
                    // StudyVariableValidator).
                    for (IndexedElement e : indexedElementList) {
                        Assay assay = context.getAssayMap().get(e.getId());
                        context.addStudyVariableAssayRef(metadata, id,
                            assay != null ? assay : new Assay().id(e.getId()));
                    }
                    break;
                case STUDY_VARIABLE_MS_RUN_REFS:
                    // study_variable[1-n]-ms_run_refs, or -ms_run_ref
                    List<IndexedElement> msRunRefs = checkIndexedElementList(
                        defineLabel, valueLabel, MetadataElement.MS_RUN);
                    msRunRefs.stream().
                        filter(i ->
                            Collections.frequency(msRunRefs, i) > 1).
                        collect(Collectors.toSet()).
                        forEach((indexedElement) ->
                        {
                            errorList.add(new MZTabError(
                                LogicalErrorType.DuplicationID, lineNumber,
                                valueLabel));
                        });
                    // MS runs defined later in the metadata section are
                    // recorded by id and resolved/validated once the whole
                    // section is parsed (see StudyVariableValidator).
                    for (IndexedElement e : msRunRefs) {
                        MsRun msRun = context.getMsRunMap().get(e.getId());
                        context.addStudyVariableMsRunRef(metadata, id,
                            msRun != null ? msRun : new MsRun().id(e.getId()));
                    }
                    break;
                case STUDY_VARIABLE_AVERAGE_FUNCTION:
                    context.addStudyVariableAverageFunction(metadata, id,
                        checkParameter(defineLabel, valueLabel));
                    break;
                case STUDY_VARIABLE_VARIATION_FUNCTION:
                    context.addStudyVariableVariationFunction(metadata, id,
                        checkParameter(defineLabel, valueLabel));
                    break;
                case STUDY_VARIABLE_DESCRIPTION:
                    context.
                        addStudyVariableDescription(metadata, id, valueLabel);
                    break;
                case STUDY_VARIABLE_FACTORS:
                    // mzTab-M 2.0; replaced by study_variable_group in 2.1. The
                    // value is validated but not kept (jmzTab-m 1.0.x keeps it);
                    // refineNormalMetadata reports it for 2.1 files.
                    if (!checkParameterList(defineLabel, valueLabel).isEmpty()) {
                        context.getStudyVariablesWithFactors().add(id);
                    }
                    break;
                default:
                    MZTabError error = new MZTabError(
                        FormatErrorType.MTDDefineLabel,
                        lineNumber, defineLabel + "-" + valueLabel);
                    throw new MZTabException(error);
            }
        }
    }

    private void addStudyVariableGroup(MZTabParserContext context,
        Metadata metadata, @jakarta.annotation.Nullable MetadataProperty property, String defineLabel,
        String valueLabel, Integer id) throws MZTabException {
        if (property == null) {
            context.addStudyVariableGroup(metadata,
                new StudyVariableGroup().id(id).parameter(
                    checkParameter(defineLabel, valueLabel)));
        } else {
            switch (property) {
                case STUDY_VARIABLE_GROUP_DESCRIPTION:
                    context.addStudyVariableGroupDescription(metadata, id, valueLabel);
                    break;
                case STUDY_VARIABLE_GROUP_TYPE:
                    context.addStudyVariableGroupType(metadata, id,
                        checkParameter(defineLabel, valueLabel));
                    break;
                case STUDY_VARIABLE_GROUP_DATATYPE:
                    context.addStudyVariableGroupDatatype(metadata, id, valueLabel);
                    break;
                case STUDY_VARIABLE_GROUP_UNIT:
                    context.addStudyVariableGroupUnit(metadata, id,
                        checkParameter(defineLabel, valueLabel));
                    break;
                case STUDY_VARIABLE_GROUP_STUDY_VARIABLE_REFS:
                    List<IndexedElement> svRefs = checkIndexedElementList(
                        defineLabel, valueLabel, MetadataElement.STUDY_VARIABLE);
                    // detect duplicates
                    svRefs.stream().
                        filter(i ->
                            Collections.frequency(svRefs, i) > 1).
                        collect(Collectors.toSet()).
                        forEach((indexedElement) ->
                        {
                            errorList.add(new MZTabError(
                                LogicalErrorType.DuplicationID, lineNumber,
                                valueLabel));
                        });
                    // The referenced study variables may be defined later in the
                    // metadata section, so we only record the referenced ids here
                    // and resolve/validate them once the whole section is parsed
                    // (see StudyVariableGroupValidator).
                    for (IndexedElement e : svRefs) {
                        context.addStudyVariableGroupStudyVariableRef(metadata, id,
                            new StudyVariable().id(e.getId()));
                    }
                    break;
                default:
                    MZTabError error = new MZTabError(
                        FormatErrorType.MTDDefineLabel,
                        lineNumber, defineLabel + "-" + valueLabel);
                    throw new MZTabException(error);
            }
        }
    }

    private void addCv(MZTabParserContext context, Metadata metadata,
        @jakarta.annotation.Nullable MetadataProperty property, Integer id, String defineLabel,
        String valueLabel) throws MZTabException {
        if (property == null) {
            context.addCV(metadata, new CV().id(id));
        } else {
            switch (property) {
                case CV_LABEL:
                    context.addCVLabel(metadata, id, valueLabel);
                    break;
                case CV_FULL_NAME:
                    context.addCVFullName(metadata, id, valueLabel);
                    break;
                case CV_VERSION:
                    context.addCVVersion(metadata, id, valueLabel);
                    break;
                case CV_URI:
                    // a value that is not a URI is reported, it must not end
                    // the validation (#251)
                    URI uri = null;
                    try {
                        uri = new URI(valueLabel);
                        checkAbsolute(defineLabel, uri);
                    } catch (URISyntaxException e) {
                        errorList.add(new MZTabError(FormatErrorType.URI,
                            lineNumber, Error_Header + defineLabel, valueLabel));
                    }
                    // addCVURI accepts a null uri by design (the invalid URI
                    // was reported above), but its parameter is not annotated
                    // @Nullable, hence the pass-through
                    context.addCVURI(metadata, id, passNullable(uri));
                    break;
                default:
                    MZTabError error = new MZTabError(
                        FormatErrorType.MTDDefineLabel,
                        lineNumber, property + "[" + id + "]" + "-" + valueLabel);
                    throw new MZTabException(error);
            }
        }
    }
}
