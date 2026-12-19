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

import java.net.URI;
import org.lifstools.mztab2.io.validators.SpectraRefValidator;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.SpectraRef;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SortedMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.lifstools.mztab2.io.serialization.ParameterConverter;
import uk.ac.ebi.pride.jmztab2.model.IMZTabColumn;
import uk.ac.ebi.pride.jmztab2.model.MZBoolean;
import uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import static uk.ac.ebi.pride.jmztab2.model.MZTabConstants.*;
import java.util.stream.Collectors;
import uk.ac.ebi.pride.jmztab2.model.MZTabUtils;
import static uk.ac.ebi.pride.jmztab2.model.MZTabUtils.*;
import uk.ac.ebi.pride.jmztab2.model.SplitList;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.model.Section;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;

/**
 * This class allows the validation and loading of the data into mzTab domain
 * objects.
 *
 * NOTICE: {@link uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory} registers
 * each {@link uk.ac.ebi.pride.jmztab2.model.IMZTabColumn} at a stable order.
 * Columns may still appear in a different order in the physical mzTab file,
 * so we use the physical position (a positive integer, the 1-based header
 * position) to record where each column is located in the file, and
 * {@link uk.ac.ebi.pride.jmztab2.utils.parser.PositionMapping} maps physical
 * positions to the corresponding columns.
 *
 * @param <T> the type of domain object the parser creates.
 * @see SMLLineParser
 * @see SMFLineParser
 * @see SMELineParser
 * @author qingwei
 * @since 14/02/13
 *
 */
@Slf4j
public abstract class MZTabDataLineParser<T> extends MZTabLineParser {

    protected MZTabColumnFactory factory;
    protected PositionMapping positionMapping;

    protected SortedMap<Integer, IMZTabColumn> mapping;   // offset --> column
    protected Metadata metadata;

    // a negative charge is reported once per table (#415)
    private boolean negativeChargeReported = false;

    /**
     * <p>
     * Constructor for MZTabDataLineParser.</p>
     *
     * @param context a
     * {@link uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext} object.
     */
    // legacy constructor retained for API compatibility; every subclass uses
    // the five-argument constructor below, which initialises factory,
    // positionMapping, mapping and metadata, so this one cannot guarantee
    // them itself
    @SuppressWarnings("NullAway")
    protected MZTabDataLineParser(MZTabParserContext context) {
        super(context);
    }

    /**
     * Generate a mzTab data line parser.
     *
     * NOTICE: {@link uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory} registers
     * each {@link uk.ac.ebi.pride.jmztab2.model.IMZTabColumn} at a stable
     * order. Columns may still appear in a different order in the physical
     * mzTab file, so we use the physical position (a positive integer, the
     * 1-based header position) to record where each column is located in the
     * file, and {@link uk.ac.ebi.pride.jmztab2.utils.parser.PositionMapping}
     * maps physical positions to the corresponding columns.
     *
     * @param context the parser context, keeping dynamic state and lookup
     * associations.
     * @param factory SHOULD NOT be set to null
     * @param positionMapping SHOULD NOT be set to null
     * @param metadata SHOULD NOT be set to null
     * @param errorList a
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList} object.
     */
    protected MZTabDataLineParser(MZTabParserContext context,
            MZTabColumnFactory factory, PositionMapping positionMapping,
            Metadata metadata, MZTabErrorList errorList) {
        this(context);
        if (factory == null) {
            throw new NullPointerException(
                    "Column header factory should be created first.");
        }
        this.factory = factory;

        this.positionMapping = positionMapping;
        this.mapping = factory.getOffsetColumnsMap();

        if (metadata == null) {
            throw new NullPointerException("Metadata should be parsed first.");
        }
        this.metadata = metadata;
        this.errorList = errorList == null ? new MZTabErrorList() : errorList;
    }

    /**
     * {@inheritDoc}
     *
     * Validate and parse the data line, if there exist errors, add them into
     * {@link MZTabErrorList}.
     */
    @Override
    public void parse(int lineNumber, String line, MZTabErrorList errorList) throws MZTabException {
        super.parse(lineNumber, line, errorList);
        removeTrailingEmptyCells(factory.getHeaderColumnCount() + 1);
        boolean countMatches = checkCount();

        int offset = checkData();
        // a line is reported once (#250)
        if (countMatches && offset != items.length) {
            log.error(
                    "Number of expected items after parsing header is: {} but data line has: {} items!",
                    offset,
                    items.length);
            log.error("Current mapping is: {}", mapping);
            log.error("Items given: {} expected: {}", Arrays.toString(items),
                    Arrays.toString(line.split("\\t"))); // nosemgrep: mztab-tab-split-unsafe log message only
            this.errorList.add(new MZTabError(FormatErrorType.CountMatch,
                    lineNumber, "" + offset, "" + items.length));
        }
    }

    /**
     * Check header line items size equals data line items size. The number of
     * Data line items does not match with the number of Header line items.
     * Normally, the user has not used the Unicode Horizontal Tab character
     * (Unicode codepoint 0009) as the column delimiter, there is a file
     * encoding error, or the user has not provided the definition of optional
     * columns in the header line.
     */
    private boolean checkCount() {
        // the skipped header columns too: their cells are in the row (#286)
        int headerCount = factory.getHeaderColumnCount();
        int dataCount = items.length - 1;

        if (headerCount != dataCount) {
            log.error(
                    "Number of expected items after parsing header is: {} but data line has: {} items!",
                    headerCount,
                    dataCount);
            log.error("Current mapping is: {}", mapping);
            log.error("Items given: {} expected: {}", Arrays.toString(items),
                    Arrays.toString(line.split("\\t"))); // nosemgrep: mztab-tab-split-unsafe log message only
            this.errorList.add(new MZTabError(FormatErrorType.CountMatch,
                    lineNumber, "" + dataCount, "" + headerCount));
            return false;
        }
        return true;
    }

    /**
     * Retrieve the data line to a type mzTab domain object.
     *
     * @return a typed mzTab domain object.
     */
    public abstract T getRecord();

    /**
     * Check and translate the columns into mzTab elements.
     *
     * @return a int.
     */
    protected abstract int checkData();

    /**
     * load best_search_engine_score[id], read id value.
     *
     * @param bestSearchEngineScoreLabel a {@link java.lang.String} object.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    protected Integer loadBestSearchEngineScoreId(
            String bestSearchEngineScoreLabel) {
        Pattern pattern = Pattern.compile(
                "search_engine_score\\[(\\d+)\\](\\w+)?");
        Matcher matcher = pattern.matcher(bestSearchEngineScoreLabel);

        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }

        return null;
    }

    /**
     * load search_engine_score[id]_ms_run[..], read id value.
     *
     * @param searchEngineLabel a {@link java.lang.String} object.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    protected Integer loadSearchEngineScoreId(String searchEngineLabel) {
        Pattern pattern = Pattern.compile("search_engine_score\\[(\\d+)\\]\\w*");
        Matcher matcher = pattern.matcher(searchEngineLabel);

        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }

        return null;
    }

    /**
     * In the table-based sections (protein, peptide, and small molecule) there
     * MUST NOT be any empty cells. Some field not allow "null" value, for
     * example unit_id, accession and so on. In "Complete" file, in general
     * "null" values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @param allowNull a boolean.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkData(IMZTabColumn column, @jakarta.annotation.Nullable String target,
            boolean allowNull) {
        if (target == null && allowNull) {
            return null;
        }
        if (target == null) {
            this.errorList.add(new MZTabError(LogicalErrorType.NULL, lineNumber,
                    column.getHeader()).column(column.getHeader()));
            return null;
        }

        target = target.trim();
        if (target.isEmpty()) {
            this.errorList.add(new MZTabError(LogicalErrorType.NULL, lineNumber,
                    column.getHeader()).column(column.getHeader()));
            return null;
        }
        if (MZTabConstants.NULL.equals(target) && !allowNull) {
            this.errorList.add(new MZTabError(LogicalErrorType.NULL, lineNumber,
                    column.getHeader()).column(column.getHeader()));
            return null;
        }

        return target;
    }

    /**
     * The null marker of a nullable cell is a missing value: returns Java
     * <code>null</code> for "null", so that the model never holds the string
     * "null" (#288). The writer writes <code>null</code> as "null" again.
     *
     * @param value the result of {@link #checkData(IMZTabColumn, String, boolean)}.
     * @return the value, or <code>null</code> for the null marker.
     */
    @jakarta.annotation.Nullable
    protected static String nullMarkerToNull(@jakarta.annotation.Nullable String value) {
        return MZTabConstants.NULL.equals(value) ? null : value;
    }

    /**
     * In the table-based sections (protein, peptide, and small molecule) there
     * MUST NOT be any empty cells. Some field not allow "null" value, for
     * example unit_id, accession and so on. In "Complete" file, in general
     * "null" values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @return the value, or <code>null</code> for the null marker.
     */
    @jakarta.annotation.Nullable
    protected String checkString(IMZTabColumn column, String target) {
        return nullMarkerToNull(checkData(column, target, true));
    }

    /**
     * In the table-based sections (protein, peptide, and small molecule) there
     * MUST NOT be any empty cells. Some field not allow "null" value, for
     * example unit_id, accession and so on. In "Complete" file, in general
     * "null" values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @param allowNull if true, null target values will pass the check, if
     * false, the check will raise an error in the error list.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkString(IMZTabColumn column, String target,
            boolean allowNull) {
        return nullMarkerToNull(checkData(column, target, allowNull));
    }

    /**
     * Check and translate target string into Integer. If parse is incorrect,
     * throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Integer}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    protected Integer checkInteger(IMZTabColumn column, @jakarta.annotation.Nullable String target) {
        return checkInteger(column, target, true);
    }

    /**
     * Check and translate target string into Integer. If parse is incorrect,
     * throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Integer}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @param allowNull if true, null target values will pass the check, if
     * false, the check will raise an error in the error list.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    protected Integer checkInteger(IMZTabColumn column, @jakarta.annotation.Nullable String target,
            boolean allowNull) {
        String result = checkData(column, target, allowNull);

        if (result == null || result.equalsIgnoreCase(NULL)) {
            return null;
        }

        Integer value = parseInteger(result);
        if (value == null) {
            this.errorList.add(new MZTabError(FormatErrorType.Integer,
                    lineNumber, column.getHeader(), target == null ? "" : target).column(column.getHeader()));
        }

        return value;
    }

    /**
     * The charge of SMF and SME rows is given "using positive integers both
     * for positive and negative polarity modes" (2.1 draft:
     * mzTab_m_2_1_schema.adoc l. 1769 and 2074; 2.0: mzTab_m_2_0_schema.adoc
     * l. 1449 and 1750). There is no MUST, and common exporters (LDA, MS-DIAL,
     * masster) and example files of the specification write negative charges
     * in negative mode; a warning would fail --strict and make the upgrader
     * refuse those files. So a negative charge is
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType#NegativeCharge},
     * an info, reported for the first such row of the table only (#415).
     * A charge of 0 is not reported. The value is returned unchanged.
     *
     * @param column the charge column
     * @param charge the charge, null if missing or not an integer
     * @return the charge
     */
    @jakarta.annotation.Nullable
    protected Integer checkChargeSign(IMZTabColumn column, @jakarta.annotation.Nullable Integer charge) {
        if (charge != null && charge < 0 && !negativeChargeReported) {
            negativeChargeReported = true;
            this.errorList.add(new MZTabError(LogicalErrorType.NegativeCharge,
                    lineNumber, "" + charge, requireSection().getPrefix())
                    .column(column.getHeader()));
        }
        return charge;
    }

    /**
     * Reports an integer below the smallest value its column allows as
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#IntegerBelowMinimum}
     * (#415). The value is returned unchanged.
     *
     * @param column the column of the value
     * @param value the value, null if missing or not an integer
     * @param minimum the smallest allowed value
     * @return the value
     */
    @jakarta.annotation.Nullable
    protected Integer checkMinimum(IMZTabColumn column, @jakarta.annotation.Nullable Integer value,
            int minimum) {
        if (value != null && value < minimum) {
            this.errorList.add(new MZTabError(FormatErrorType.IntegerBelowMinimum,
                    lineNumber, column.getHeader(), "" + value, "" + minimum)
                    .column(column.getHeader()));
        }
        return value;
    }

    /**
     * Check and translate target string into Double. If parse is incorrect,
     * throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Double}
     * error.
     *
     * Numbers follow xs:decimal and "NaN" is allowed for a value that could
     * not be calculated (mzTab-M 2.1 l.315-317, 2.0 l.276-278); "INF",
     * "-INF" and scientific notation are read with a warning (#384).
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @return a {@link java.lang.Double} object.
     */
    @jakarta.annotation.Nullable
    protected Double checkDouble(IMZTabColumn column, @jakarta.annotation.Nullable String target) {
        return checkDouble(column, target, true);
    }

    /**
     * Check and translate target string into Double. If parse is incorrect,
     * throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Double}
     * error.
     *
     * Numbers follow xs:decimal and "NaN" is allowed for a value that could
     * not be calculated (mzTab-M 2.1 l.315-317, 2.0 l.276-278); "INF",
     * "-INF" and scientific notation are read with a warning (#384).
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @param allowNull if true, null target values will pass the check, if
     * false, the check will raise an error in the error list.
     * @return a {@link java.lang.Double} object.
     */
    @jakarta.annotation.Nullable
    protected Double checkDouble(IMZTabColumn column, @jakarta.annotation.Nullable String target,
            boolean allowNull) {
        String result = checkData(column, target, allowNull);

        if (result == null || result.equalsIgnoreCase(NULL)) {
            return null;
        }

        Double value = parseDouble(result);
        if (value == null) {
            this.errorList.add(
                    new MZTabError(FormatErrorType.Double, lineNumber, column.
                            getHeader(), target == null ? "" : target).column(column.getHeader()));
            return null;
        }
        reportNumberForms(column, result);

        return value;
    }

    /**
     * Warns about numbers of a cell, a single number or a "|" list, that are
     * read although the spec says that "Scientific notation and infinity is
     * explicitly not supported" (mzTab-M 2.1 l.317, 2.0 l.278): "INF" and
     * "-INF" (Warn-1056, open in HUPO-PSI/mzTab-M#203) and scientific notation
     * (Warn-1057, open in HUPO-PSI/mzTab-M#178). Each is reported once per
     * table, at its first number, so that a file whose exporter writes every
     * number in scientific notation is still validated to its end (#384).
     *
     * @param column the column.
     * @param cell the cell, a valid number or list of numbers.
     */
    protected void reportNumberForms(IMZTabColumn column, String cell) {
        for (String item : parseStringList(BAR, cell)) {
            switch (MZTabUtils.NumberForm.of(item)) {
                case INFINITY:
                    if (firstNumberForm(FormatErrorType.InfinityValue)) {
                        this.errorList.add(new MZTabError(FormatErrorType.InfinityValue,
                            lineNumber, column.getHeader(), item).column(column.getHeader()));
                    }
                    break;
                case SCIENTIFIC:
                    if (firstNumberForm(FormatErrorType.ScientificNotation)) {
                        this.errorList.add(new MZTabError(FormatErrorType.ScientificNotation,
                            lineNumber, column.getHeader(), item,
                            MZTabUtils.printDouble(Double.valueOf(item))).column(column.getHeader()));
                    }
                    break;
                default:
                    break;
            }
        }
    }

    private boolean firstNumberForm(MZTabErrorType type) {
        if (context == null || section == null) {
            return true;
        }
        // number forms are checked in the cells of data lines only, so the
        // section is a data section and toDataSection does not return null
        Section dataSection = java.util.Objects.requireNonNull(
            Section.toDataSection(section),
            "number forms are only checked in data sections");
        return context.firstNumberForm(dataSection, type);
    }

    /**
     * Check and translate target string into parameter list which split by '|'
     * character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#ParamList}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @return a {@link java.util.List} object.
     */
    protected List<Parameter> checkParamList(IMZTabColumn column, String target) {
        String result = checkData(column, target, true);

        if (result == null || result.equalsIgnoreCase(NULL)) {
            return new ArrayList<>(BAR);
        }

        List<Parameter> paramList = parseParamList(result);
        if (paramList.isEmpty()) {
            this.errorList.add(new MZTabError(FormatErrorType.ParamList,
                    lineNumber, "Column " + column.getHeader(), target).column(column.getHeader()));
        }
        for (Parameter param : paramList) {
            checkParameterAccession(lineNumber, column.getHeader(), param).
                ifPresent(e -> this.errorList.add(e.column(column.getHeader())));
        }

        return paramList;
    }

    /**
     * <p>
     * checkParameter.</p>
     *
     * @param column a {@link uk.ac.ebi.pride.jmztab2.model.IMZTabColumn}
     * object.
     * @param target a {@link java.lang.String} object.
     * @param allowNull a boolean.
     * @return a {@link org.lifstools.mztab2.model.Parameter} object.
     */
    protected Parameter checkParameter(IMZTabColumn column, String target,
            boolean allowNull) {
        String result = checkData(column, target, true);
        if (result == null || (result.equalsIgnoreCase(NULL) && !allowNull)) {
            this.errorList.add(new MZTabError(FormatErrorType.Param, lineNumber,
                    "Column " + column.getHeader(), target).column(column.getHeader()));
        }
        Parameter param = MZTabUtils.parseParam(target);
        if (param != null) {
            checkParameterAccession(lineNumber, column.getHeader(), param).
                ifPresent(e -> this.errorList.add(e.column(column.getHeader())));
        } else if (param == null && result != null && !result.isEmpty() && !(result.
                equalsIgnoreCase(NULL))) {
            this.errorList.add(new MZTabError(FormatErrorType.Param, lineNumber,
                    "Column " + column.getHeader(), target).column(column.getHeader()));
        }
        return param;
    }

    /**
     * Check and translate target string into parameter list which split by
     * splitChar character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#StringList}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @param splitChar a char.
     * @return a {@link java.util.List} object.
     */
    protected List<String> checkStringList(IMZTabColumn column, String target,
            char splitChar) {
        String result = checkData(column, target, true);

        if (result == null || result.equalsIgnoreCase(NULL)) {
            return new ArrayList<>(splitChar);
        }

        List<String> stringList = parseStringList(splitChar, result);
        if (stringList.isEmpty()) {
            this.errorList.add(new MZTabError(FormatErrorType.StringList,
                    lineNumber, column.getHeader(), result, "" + splitChar).column(column.getHeader()));
        }

        // a "null" item is a missing value at its position (#288, #381)
        return stringList.stream().
            map(item -> MZTabUtils.isNullItem(item) ? null : item).
            collect(Collectors.toList());
    }
    
     /**
     * Check and translate target string into uri list which split by
     * splitChar character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#StringList}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @param splitChar a char.
     * @return a {@link java.util.List} object.
     */
    protected List<URI> checkUriList(IMZTabColumn column, String target,
            char splitChar) {
        String result = checkData(column, target, true);

        if (result == null || result.equalsIgnoreCase(NULL)) {
            return new ArrayList<>(splitChar);
        }

        List<String> stringList = parseStringList(splitChar, result);
        if (stringList.isEmpty()) {
            this.errorList.add(new MZTabError(FormatErrorType.StringList,
                    lineNumber, column.getHeader(), result, "" + splitChar).column(column.getHeader()));
        }

        // as for the uri of SME: an item that is not a URI is reported, it
        // must not end the validation (#251)
        List<URI> uris = new ArrayList<>();
        for (String item : stringList) {
            if (MZTabUtils.isNullItem(item)) {
                // a missing value at this position (#381)
                uris.add(null);
                continue;
            }
            URI uri = parseURI(item);
            if (uri == null) {
                this.errorList.add(new MZTabError(FormatErrorType.URI, lineNumber,
                        "Column " + column.getHeader(), item).column(column.getHeader()));
            } else {
                checkAbsolute(column, uri);
                uris.add(uri);
            }
        }
        return uris;
    }   

    /**
     * Check and translate target string into integer list which split by
     * splitChar character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#StringList}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @param splitChar a char.
     * @return a {@link java.util.List} object.
     */
    protected List<Integer> checkIntegerList(IMZTabColumn column, String target,
            char splitChar) {
        return checkIntegerList(column, target, splitChar, true);
    }

    /**
     * Check and translate target string into integer list which split by
     * splitChar character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#StringList}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @param splitChar a char.
     * @param allowNull if true, null will be treated as a valid element of the
     * list. Otherwise, an error will be added to the error list.
     * @return a {@link java.util.List} object.
     */
    protected List<Integer> checkIntegerList(IMZTabColumn column, String target,
            char splitChar, boolean allowNull) {
        String result = checkData(column, target, allowNull);

        if (result == null || result.equalsIgnoreCase(NULL)) {
            return new ArrayList<>(splitChar);
        }

        List<Integer> stringList = parseIntegerList(result);
        if (stringList.isEmpty()) {
            this.errorList.add(new MZTabError(FormatErrorType.IntegerList,
                    lineNumber, column.getHeader(), result, "" + splitChar).column(column.getHeader()));
        }

        return stringList;
    }

    /**
     * Check and translate target string into parameter list which split by
     * splitChar character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#StringList}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @return a {@link java.util.List} object.
     */
    protected List<Double> checkDoubleList(IMZTabColumn column, String target) {
        String result = checkData(column, target, true);

        if (result == null || result.equalsIgnoreCase(NULL)) {
            return new ArrayList<>(MZTabConstants.BAR);
        }

        List<Double> doubleList = parseDoubleList(target);
        if (doubleList.isEmpty()) {
            this.errorList.add(new MZTabError(FormatErrorType.DoubleList,
                    lineNumber, column.getHeader(), result, "" + MZTabConstants.BAR).column(column.getHeader()));
        } else {
            reportNumberForms(column, result);
        }

        return doubleList;
    }

    /**
     * Checks the value of an {@code opt_} column by the column's data type and
     * returns it as text: a Double or MZBoolean column is checked as such,
     * every other column as a String. A {@code null} cell, and a value that is
     * no Double or MZBoolean (reported by the check), give {@code null}
     * (#407).
     *
     * @param column the opt_ column.
     * @param target the cell value.
     * @return the value as text, or null.
     */
    @jakarta.annotation.Nullable
    protected String checkOptColumnValue(IMZTabColumn column, String target) {
        Class<?> dataType = column.getDataType();
        if (Double.class.equals(dataType)) {
            Double value = checkDouble(column, target);
            return value == null ? null : Double.toString(value);
        } else if (MZBoolean.class.equals(dataType)) {
            MZBoolean value = checkMZBoolean(column, target);
            return value == null ? null : Boolean.toString(value.toBoolean());
        }
        return checkString(column, target);
    }

    /**
     * Check and translate target to
     * {@link uk.ac.ebi.pride.jmztab2.model.MZBoolean}. Only "0" and "1" allow
     * used in express Boolean (0/1). If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#MZBoolean}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param target SHOULD NOT be empty.
     * @return a {@link uk.ac.ebi.pride.jmztab2.model.MZBoolean} object.
     */
    @jakarta.annotation.Nullable
    protected MZBoolean checkMZBoolean(IMZTabColumn column, String target) {
        String result = checkData(column, target, true);

        if (result == null || result.equalsIgnoreCase(NULL)) {
            return null;
        }

        MZBoolean value = MZBoolean.findBoolean(result);
        if (value == null) {
            this.errorList.add(new MZTabError(FormatErrorType.MZBoolean,
                    lineNumber, column.getHeader(), result).column(column.getHeader()));
        }

        return value;
    }

    /**
     * Check target string. Normally, description can set "null". But in
     * "Complete" file, in general "null" values SHOULD not be given.
     *
     * @see #checkData(IMZTabColumn, String, boolean)
     * @param column SHOULD NOT be set to null
     * @param description SHOULD NOT be empty.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkDescription(IMZTabColumn column, String description) {
        return nullMarkerToNull(checkData(column, description, true));
    }

    /**
     * Check and translate taxid string into Integer. If exists error during
     * parse, raise
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Integer}
     * error. Normally, taxid may be set to "null"; in general "null" values
     * SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param taxid SHOULD NOT be empty.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    protected Integer checkTaxid(IMZTabColumn column, String taxid) {
        return checkInteger(column, taxid);
    }

    /**
     * Check target string. Normally, species can set "null". But in "Complete"
     * file, in general "null" values SHOULD not be given.
     *
     * @see #checkData(IMZTabColumn, String, boolean)
     * @param column SHOULD NOT be set to null
     * @param species SHOULD NOT be empty.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkSpecies(IMZTabColumn column, String species) {
        return nullMarkerToNull(checkData(column, species, true));
    }

    /**
     * Check target string. Normally, database can set "null". But in "Complete"
     * file, in general "null" values SHOULD not be given.
     *
     * @see #checkData(IMZTabColumn, String, boolean)
     * @param column SHOULD NOT be set to null
     * @param database SHOULD NOT be empty.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkDatabase(IMZTabColumn column, String database) {
        return nullMarkerToNull(checkData(column, database, true));
    }

    /**
     * Check target string. Normally, databaseVersion can set "null". But in
     * "Complete" file, in general "null" values SHOULD not be given.
     *
     * @see #checkData(IMZTabColumn, String, boolean)
     * @param column SHOULD NOT be set to null
     * @param databaseVersion SHOULD NOT be empty.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkDatabaseVersion(IMZTabColumn column,
            String databaseVersion) {
        return nullMarkerToNull(checkData(column, databaseVersion, true));
    }

    /**
     * Check and translate searchEngine string into parameter list which split
     * by '|' character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#ParamList}
     * error. Normally, searchEngine may be set to "null"; in general "null"
     * values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param searchEngine SHOULD NOT be empty.
     * @return a {@link java.util.List} object.
     */
    protected List<Parameter> checkSearchEngine(IMZTabColumn column,
            String searchEngine) {
        return checkParamList(column, searchEngine);
    }

    /**
     * The best search engine score (for this type of score) for the given
     * peptide across all replicates reported. The type of score MUST be defined
     * in the metadata section. If the peptide was not identified by the
     * specified search engine, “null” MUST be reported.
     *
     * @param column SHOULD NOT be set to null
     * @param bestSearchEngineScore SHOULD NOT be empty.
     * @return a {@link java.lang.Double} object.
     */
    @jakarta.annotation.Nullable
    protected Double checkBestSearchEngineScore(IMZTabColumn column,
            String bestSearchEngineScore) {
        return checkDouble(column, bestSearchEngineScore);
    }

    /**
     * The search engine score for the given peptide in the defined ms run. The
     * type of score MUST be defined in the metadata section. If the peptide was
     * not identified by the specified search engine “null” must be reported.
     *
     * @param column SHOULD NOT be set to null
     * @param searchEngineScore SHOULD NOT be empty.
     * @return a {@link java.lang.Double} object.
     */
    @jakarta.annotation.Nullable
    protected Double checkSearchEngineScore(IMZTabColumn column,
            String searchEngineScore) {
        return checkDouble(column, searchEngineScore);
    }

    /**
     * Check and translate numPSMs string into Integer. If exists error during
     * parse, raise
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Integer}
     * error. Normally, numPSMs may be set to "null"; in general "null" values
     * SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param numPSMs SHOULD NOT be empty.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    protected Integer checkNumPSMs(IMZTabColumn column, String numPSMs) {
        return checkInteger(column, numPSMs);
    }

    /**
     * Check and translate numPeptidesDistinct string into Integer. If exists
     * error during parse, raise
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Integer}
     * error. Normally, numPeptidesDistinct can set "null", but in "Complete"
     * file, in general "null" values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param numPeptidesDistinct SHOULD NOT be empty.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    protected Integer checkNumPeptidesDistinct(IMZTabColumn column,
            String numPeptidesDistinct) {
        return checkInteger(column, numPeptidesDistinct);
    }

    /**
     * Check and translate numPeptidesUnique string into Integer. If exists
     * error during parse, raise
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Integer}
     * error. Normally, numPeptidesUnique can set "null", but in "Complete"
     * file, in general "null" values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param numPeptidesUnique SHOULD NOT be empty.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    protected Integer checkNumPeptidesUnique(IMZTabColumn column,
            String numPeptidesUnique) {
        return checkInteger(column, numPeptidesUnique);
    }

    /**
     * Check and translate target string into parameter list which split by ','
     * character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#StringList}
     * error. Normally, ambiguityMembers may be set to "null"; in general "null"
     * values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param ambiguityMembers SHOULD NOT be empty.
     * @return a {@link java.util.List} object.
     */
    protected List<String> checkAmbiguityMembers(IMZTabColumn column,
            String ambiguityMembers) {
        return checkStringList(column, ambiguityMembers, COMMA);
    }

    /**
     * Checks the provided URI string.
     *
     * @param column SHOULD NOT be set to null
     * @param uri a {@link java.lang.String} object, conforming to URI format.
     * @return the uri.
     */
    @jakarta.annotation.Nullable
    protected URI checkURI(IMZTabColumn column, String uri) {
        String result_uri = checkData(column, uri, true);

        if (result_uri == null || result_uri.equalsIgnoreCase(NULL)) {
            return null;
        }

        java.net.URI result = parseURI(result_uri);
        if (result == null) {
            this.errorList.add(new MZTabError(FormatErrorType.URI, lineNumber,
                    "Column " + column.getHeader(), result_uri).column(column.getHeader()));
            return null;
        } else {
            checkAbsolute(column, result);
            return result;
        }
    }

    /**
     * Check and translate spectraRef string into
     * {@link org.lifstools.mztab2.model.SpectraRef} list. If parse incorrect, or
     * ms_run not defined in metadata raise
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#SpectraRef}
     * error. Normally, spectraRef may be set to "null"; in general "null"
     * values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param spectraRef SHOULD NOT be empty.
     * @param context a
     * {@link uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext} object.
     * @param allowNull if true, allow null for value. Otherwise, an error will
     * be added to the error list.
     * @return a {@link java.util.List} object.
     */
    /**
     * Warns about a URI without a scheme (#250).
     */
    private void checkAbsolute(IMZTabColumn column, URI uri) {
        if (!uri.isAbsolute()) {
            this.errorList.add(new MZTabError(FormatErrorType.URINotAbsolute,
                lineNumber, "Column " + column.getHeader(), uri.toString()).
                column(column.getHeader()));
        }
    }

    /**
     * Warns about each chemical formula that is not a neutral formula in Hill
     * notation, i.e. elements with counts (#250).
     *
     * @param column the column.
     * @param formulas the formulas, may contain null.
     */
    protected void checkChemicalFormulas(IMZTabColumn column, List<String> formulas) {
        checkChemicalStructures(column, formulas, MZTabConstants.REGEX_CHEMICAL_FORMULA,
            "chemical formula in Hill notation");
    }

    /**
     * Warns about each InChI that is not a standard InChI (#250).
     *
     * @param column the column.
     * @param inchis the InChIs, may contain null.
     */
    protected void checkInchis(IMZTabColumn column, List<String> inchis) {
        checkChemicalStructures(column, inchis, MZTabConstants.REGEX_STANDARD_INCHI,
            "standard InChI");
    }

    private void checkChemicalStructures(IMZTabColumn column, List<String> values,
        String regex, String what) {
        if (values == null) {
            return;
        }
        Pattern p = Pattern.compile(regex);
        for (int i = 0; i < values.size(); i++) {
            String value = values.get(i);
            if (value != null && !NULL.equals(value) && !p.matcher(unquote(value)).matches()) {
                this.errorList.add(new MZTabError(FormatErrorType.ChemicalStructureSyntax,
                    lineNumber, column.getHeader(), value, "" + (i + 1), what).
                    column(column.getHeader()));
            }
        }
    }

    /**
     * The value without one pair of surrounding double quotes: InChIs contain
     * commas, so some writers quote structures.
     */
    private static String unquote(String value) {
        return value.length() > 1 && value.startsWith("\"") && value.endsWith("\"")
            ? value.substring(1, value.length() - 1) : value;
    }

    /**
     * Warns about each SMILES that is not well-formed: other characters than
     * those of SMILES, or unbalanced brackets or parentheses (#250). This is
     * a check of the syntax only.
     *
     * @param column the column.
     * @param smiles the SMILES, may contain null.
     */
    protected void checkSmilesSyntax(IMZTabColumn column, List<String> smiles) {
        if (smiles == null) {
            return;
        }
        for (String value : smiles) {
            if (value != null && !NULL.equals(value) && !MZTabUtils.isWellFormedSmiles(unquote(value))) {
                this.errorList.add(new MZTabError(
                    uk.ac.ebi.pride.jmztab2.utils.errors.CrossCheckErrorType.Smiles,
                    lineNumber, column.getHeader(), value).column(column.getHeader()));
            }
        }
    }

    /**
     * Warns about database identifiers that do not start with a prefix
     * declared by a database[1-n]-prefix and ":" (#250), once per column and
     * prefix. An identifier
     * without a prefix is fine when a database has the prefix null ("no
     * database").
     *
     * @param column the column.
     * @param identifiers the identifiers, may contain null.
     */
    protected void checkDatabaseIdentifierPrefixes(IMZTabColumn column,
        List<String> identifiers) {
        checkDatabaseIdentifierPrefixes(column, identifiers, false);
    }

    /**
     * Reports database identifiers that do not start with a prefix declared
     * by a database[1-n]-prefix and ":", once per column and prefix: as
     * Warn-2069, or, if {@code undeclaredPrefixIsError}, an identifier whose
     * prefix no database declares as Error-2099 (#418). An identifier without
     * a prefix is fine when a database has the prefix null ("no database"),
     * otherwise it is Warn-2069.
     *
     * @param column the column.
     * @param identifiers the identifiers, may contain null.
     * @param undeclaredPrefixIsError whether a prefix that no database
     * declares is an error.
     */
    protected void checkDatabaseIdentifierPrefixes(IMZTabColumn column,
        List<String> identifiers, boolean undeclaredPrefixIsError) {
        if (identifiers == null || identifiers.isEmpty() || metadata == null
            || metadata.getDatabase() == null || metadata.getDatabase().isEmpty()) {
            return;
        }
        List<String> declared = new ArrayList<>();
        boolean unprefixedAllowed = false;
        for (org.lifstools.mztab2.model.Database database : metadata.getDatabase()) {
            String prefix = database.getPrefix();
            if (prefix == null || NULL.equals(prefix)) {
                unprefixedAllowed = true;
            } else {
                declared.add(prefix);
            }
        }
        for (String identifier : identifiers) {
            if (identifier == null || NULL.equals(identifier)) {
                continue;
            }
            // text before the first colon is a prefix only if it could be
            // one: names such as "TG 16:0_18:1" are unprefixed
            int colon = identifier.indexOf(':');
            String prefix = colon < 0 ? "" : identifier.substring(0, colon);
            if (!prefix.matches("[^:\\s]+")) {
                prefix = "";
            }
            boolean valid = prefix.isEmpty() ? unprefixedAllowed : declared.contains(prefix);
            // once per column and prefix: it is a problem of the metadata,
            // and a message per row would fill the message limit
            if (!valid && context.firstUndeclaredPrefix(column.getHeader(), prefix)) {
                this.errorList.add((undeclaredPrefixIsError && !prefix.isEmpty()
                    ? new MZTabError(LogicalErrorType.UndeclaredDatabasePrefix,
                        lineNumber, column.getHeader(), identifier, prefix,
                        String.join(", ", declared))
                    : new MZTabError(LogicalErrorType.DatabaseIdentifierPrefix,
                        lineNumber, column.getHeader(), identifier,
                        String.join(", ", declared))).
                    column(column.getHeader()));
            }
        }
    }

    /**
     * Adds a {@link FormatErrorType#RegexMismatch} for each element that is
     * not {@code null} and does not match the regular expression as a whole.
     *
     * @param errorList the error list to add to.
     * @param lineNumber the line number.
     * @param elementPropertyName the name of the checked property.
     * @param regularExpression the regular expression.
     * @param elements the elements to check.
     */
    protected void checkRegexMatches(MZTabErrorList errorList, int lineNumber,
        String elementPropertyName,
        String regularExpression, List<String> elements) {
        Pattern p = Pattern.compile(regularExpression);
        for (int i = 0; i < elements.size(); i++) {
            String element = elements.get(i);
            if (element != null && !NULL.equals(element)
                && !p.matcher(element).matches()) {
                errorList.add(new MZTabError(FormatErrorType.RegexMismatch,
                    lineNumber, elementPropertyName, element,
                    "" + (i + 1), regularExpression).column(elementPropertyName));
            }
        }
    }

    protected List<SpectraRef> checkSpectraRef(MZTabParserContext context,
            IMZTabColumn column, String spectraRef, boolean allowNull) {
        String result_spectraRef = checkData(column, spectraRef, allowNull);

        if (result_spectraRef == null || result_spectraRef.
                equalsIgnoreCase(NULL)) {
            return new SplitList<>(BAR);
        }

        // "There MUST NOT be whitespace around the | and : separators"
        // (mzTab-M 2.1 field reference, spectra_ref, l.2112); it is removed
        // while parsing, so it is a warning (Warn-1041) while the general
        // whitespace rule is open upstream (HUPO-PSI/mzTab-M#175): around
        // "|" once per cell (#383), after "ms_run[n]:" per item (#250)
        if (hasWhitespaceAroundBar(result_spectraRef)) {
            this.errorList.add(new MZTabError(FormatErrorType.ValueWhitespace,
                lineNumber, column.getHeader(), result_spectraRef, "|").
                column(column.getHeader()));
        }
        for (String item : parseStringList(BAR, result_spectraRef)) {
            int colon = item.indexOf(':');
            if (item.startsWith("ms_run[") && colon > 0 && colon + 1 < item.length()
                && Character.isWhitespace(item.charAt(colon + 1))) {
                this.errorList.add(new MZTabError(FormatErrorType.ValueWhitespace,
                    lineNumber, column.getHeader(), result_spectraRef,
                    item.substring(colon + 1).trim()).column(column.getHeader()));
            }
        }
        List<SpectraRef> refList = parseSpectraRefList(context, metadata,
                result_spectraRef);
        SpectraRefValidator validator = new SpectraRefValidator();
        this.errorList.addAll(
            validator.validateLine(
                lineNumber, 
                context, 
                column, 
                result_spectraRef, 
                refList
            )
        );
        return refList;
    }

    /**
     * Check target string. Normally, pre can set "null". "null" values should
     * only be given, if no value is available and where the specification
     * allows for "null" explicitly."
     *
     * @see #checkData(IMZTabColumn, String, boolean)
     * @param column SHOULD NOT be set to null
     * @param pre SHOULD NOT be empty.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkPre(IMZTabColumn column, String pre) {
        return nullMarkerToNull(checkData(column, pre, true));
    }

    /**
     * Check target string. Normally, post can set "null". But in "Complete"
     * file, in general "null" values SHOULD not be given.
     *
     * @see #checkData(IMZTabColumn, String, boolean)
     * @param column SHOULD NOT be set to null
     * @param post SHOULD NOT be empty.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkPost(IMZTabColumn column, String post) {
        return nullMarkerToNull(checkData(column, post, true));
    }

    /**
     * Check target string. Normally, start can set "null". But in "Complete"
     * file, in general "null" values SHOULD not be given.
     *
     * @see #checkData(IMZTabColumn, String, boolean)
     * @param column SHOULD NOT be set to null
     * @param start SHOULD NOT be empty.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkStart(IMZTabColumn column, String start) {
        return nullMarkerToNull(checkData(column, start, true));
    }

    /**
     * Check target string. Normally, end can set "null". But in "Complete"
     * file, in general "null" values SHOULD not be given.
     *
     * @see #checkData(IMZTabColumn, String, boolean)
     * @param column SHOULD NOT be set to null
     * @param end SHOULD NOT be empty.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkEnd(IMZTabColumn column, String end) {
        return nullMarkerToNull(checkData(column, end, true));
    }

    /**
     * Check and translate target string into string list which split by ','
     * character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#StringList}
     * error. Besides, each item in list should be start with "GO:", otherwise
     * system raise
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#GOTermList}
     * error. Normally, go_terms may be set to "null"; in general "null" values
     * SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param go_terms SHOULD NOT be empty.
     * @return a {@link java.util.List} object.
     */
    protected List<String> checkGOTerms(IMZTabColumn column, String go_terms) {
        String result_go_terms = checkData(column, go_terms, true);

        if (result_go_terms == null || result_go_terms.equalsIgnoreCase(NULL)) {
            return new ArrayList<>(COMMA);
        }

        List<String> stringList = parseGOTermList(result_go_terms);
        if (stringList.isEmpty()) {
            this.errorList.add(new MZTabError(FormatErrorType.GOTermList,
                    lineNumber, column.getHeader(), result_go_terms).column(column.getHeader()));
        }

        return stringList;
    }

    /**
     * Check and translate protein_coverage string into Double. If parse is
     * incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Double}
     * error. protein_coverage range should be in the [0, 1), otherwise raise
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType#ProteinCoverage}
     * error.
     *
     * Numbers follow xs:decimal and "NaN" is allowed for a value that could
     * not be calculated (mzTab-M 2.1 l.315-317, 2.0 l.276-278); "INF",
     * "-INF" and scientific notation are read with a warning (#384).
     *
     * @param column SHOULD NOT be set to null
     * @param protein_coverage SHOULD NOT be empty.
     * @return a {@link java.lang.Double} object.
     */
    @jakarta.annotation.Nullable
    protected Double checkProteinCoverage(IMZTabColumn column,
            String protein_coverage) {
        Double result = checkDouble(column, protein_coverage);

        if (result == null) {
            return null;
        }

        if (result < 0 || result > 1) {
            this.errorList.add(new MZTabError(LogicalErrorType.ProteinCoverage,
                    lineNumber, column.getHeader(), printDouble(result)).column(column.getHeader()));
            return null;
        }

        return result;
    }

    /**
     * Check and translate peptide sequence. 'O' and 'U' are encoded by codons
     * that are usually interpreted as stop codons, which can not displayed in
     * the sequence. So, if find it, system raise
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Sequence}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param sequence SHOULD NOT be empty.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkSequence(IMZTabColumn column, String sequence) {
        String result = checkData(column, sequence, true);

        if (result == null) {
            return null;
        }

        result = result.toUpperCase();

        Pattern pattern = Pattern.compile("[OU]");
        Matcher matcher = pattern.matcher(result);
        if (matcher.find()) {
            this.errorList.add(new MZTabError(FormatErrorType.Sequence,
                    lineNumber, column.getHeader(), sequence).column(column.getHeader()));
        }

        return result;
    }

    /**
     * Check and translate psm_id string into Integer. If exists error during
     * parse, raise
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Integer}
     * error. Normally, psm_id may be set to "null"; in general "null" values
     * SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param psm_id SHOULD NOT be empty.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    protected Integer checkPSMID(IMZTabColumn column, String psm_id) {
        return checkInteger(column, psm_id);
    }

    /**
     * Check and translate unique to
     * {@link uk.ac.ebi.pride.jmztab2.model.MZBoolean}. Only "0" and "1" allow
     * used in express Boolean (0/1). If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#MZBoolean}
     * error.
     *
     * @param column SHOULD NOT be set to null
     * @param unique SHOULD NOT be empty.
     * @return a {@link uk.ac.ebi.pride.jmztab2.model.MZBoolean} object.
     */
    @jakarta.annotation.Nullable
    protected MZBoolean checkUnique(IMZTabColumn column, String unique) {
        return checkMZBoolean(column, unique);
    }

    /**
     * Check and translate charge string into Integer. If exists error during
     * parse, raise
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Integer}
     * error. Normally, charge may be set to "null"; in general "null" values
     * SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param charge SHOULD NOT be empty.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    protected Integer checkCharge(IMZTabColumn column, String charge) {
        return checkInteger(column, charge);
    }

    /**
     * Check and translate mass_to_charge string into Double. If parse is
     * incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Double}
     * error.
     *
     * Numbers follow xs:decimal and "NaN" is allowed for a value that could
     * not be calculated (mzTab-M 2.1 l.315-317, 2.0 l.276-278); "INF",
     * "-INF" and scientific notation are read with a warning (#384).
     *
     * @param column SHOULD NOT be set to null
     * @param mass_to_charge SHOULD NOT be empty.
     * @return a {@link java.lang.Double} object.
     */
    @jakarta.annotation.Nullable
    protected Double checkMassToCharge(IMZTabColumn column,
            String mass_to_charge) {
        return checkDouble(column, mass_to_charge);
    }

    /**
     * Check and translate exp_mass_to_charge string into Double. If parse is
     * incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Double}
     * error.
     *
     * Numbers follow xs:decimal and "NaN" is allowed for a value that could
     * not be calculated (mzTab-M 2.1 l.315-317, 2.0 l.276-278); "INF",
     * "-INF" and scientific notation are read with a warning (#384).
     *
     * @param column SHOULD NOT be set to null
     * @param exp_mass_to_charge SHOULD NOT be empty.
     * @return a {@link java.lang.Double} object.
     */
    @jakarta.annotation.Nullable
    protected Double checkExpMassToCharge(IMZTabColumn column,
            String exp_mass_to_charge) {
        return checkDouble(column, exp_mass_to_charge);
    }

    /**
     * Check and translate calc_mass_to_charge string into Double. If parse is
     * incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#Double}
     * error.
     *
     * Numbers follow xs:decimal and "NaN" is allowed for a value that could
     * not be calculated (mzTab-M 2.1 l.315-317, 2.0 l.276-278); "INF",
     * "-INF" and scientific notation are read with a warning (#384).
     *
     * @param column SHOULD NOT be set to null
     * @param calc_mass_to_charge SHOULD NOT be empty.
     * @return a {@link java.lang.Double} object.
     */
    @jakarta.annotation.Nullable
    protected Double checkCalcMassToCharge(IMZTabColumn column,
            String calc_mass_to_charge) {
        return checkDouble(column, calc_mass_to_charge);
    }

    /**
     * Check and translate identifier string into string list which split by '|'
     * character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#StringList}
     * error. Normally, identifier may be set to "null"; in general "null"
     * values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param identifier SHOULD NOT be empty.
     * @return a {@link java.util.List} object.
     */
    protected List<String> checkIdentifier(IMZTabColumn column,
            String identifier) {
        return checkStringList(column, identifier, BAR);
    }

    /**
     * Check chemical_formula string. Normally, chemical_formula can set "null".
     * But in "Complete" file, in general "null" values SHOULD not be given.
     *
     * @see #checkData(IMZTabColumn, String, boolean)
     * @param column SHOULD NOT be set to null
     * @param chemical_formula SHOULD NOT be empty.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    protected String checkChemicalFormula(IMZTabColumn column,
            String chemical_formula) {
        return nullMarkerToNull(checkData(column, chemical_formula, true));
    }

    /**
     * Check and translate smiles string into parameter list which split by '|'
     * character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#StringList}
     * error. Normally, smiles may be set to "null"; in general "null" values
     * SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param smiles SHOULD NOT be empty.
     * @return a {@link java.util.List} object.
     */
    protected List<String> checkSmiles(IMZTabColumn column, String smiles) {
        return checkStringList(column, smiles, BAR);
    }

    /**
     * Check and translate inchi_key string into parameter list which split by
     * '|' character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#StringList}
     * error. Normally, inchi_key may be set to "null"; in general "null" values
     * SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param inchi_key SHOULD NOT be empty.
     * @return a {@link java.util.List} object.
     */
    protected List<String> checkInchiKey(IMZTabColumn column, String inchi_key) {
        return checkStringList(column, inchi_key, BAR);
    }

    /**
     * Check and translate retention_time string into Double list which split by
     * '|' character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#DoubleList}
     * error. Normally, retention_time may be set to "null"; in general "null"
     * values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param retention_time SHOULD NOT be empty.
     * @return a {@link java.util.List} object.
     */
    protected List<Double> checkRetentionTime(IMZTabColumn column,
            String retention_time) {
        String result = checkData(column, retention_time, true);

        if (result == null || result.equalsIgnoreCase(NULL)) {
            return new SplitList<>(BAR);
        }

        List<Double> valueList = parseDoubleList(result);
        if (valueList.isEmpty()) {
            this.errorList.add(new MZTabError(FormatErrorType.DoubleList,
                    lineNumber, column.getHeader(), result, "" + BAR).column(column.getHeader()));
        } else {
            reportNumberForms(column, result);
        }

        return valueList;
    }

    /**
     * Check and translate retention_time_window string into Double list which
     * split by '|' character.. If parse is incorrect, throws
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType#DoubleList}
     * error. Normally, retention_time_window can set "null", but in "Complete"
     * file, in general "null" values SHOULD not be given.
     *
     * @param column SHOULD NOT be set to null
     * @param retention_time_window SHOULD NOT be empty.
     * @return a {@link java.util.List} object.
     */
    protected List<Double> checkRetentionTimeWindow(IMZTabColumn column,
            String retention_time_window) {
        String result = checkData(column, retention_time_window, true);

        if (result == null || result.equalsIgnoreCase(NULL)) {
            return new SplitList<>(BAR);
        }

        List<Double> valueList = parseDoubleList(result);
        if (valueList.isEmpty()) {
            this.errorList.add(new MZTabError(FormatErrorType.DoubleList,
                    lineNumber, column.getHeader(), result, "" + BAR).column(column.getHeader()));
        } else {
            reportNumberForms(column, result);
        }

        return valueList;
    }
}
