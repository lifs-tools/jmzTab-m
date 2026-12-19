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
package uk.ac.ebi.pride.jmztab2.model;

import org.lifstools.mztab2.model.IndexedElement;
import org.lifstools.mztab2.model.IndexedElementImpl;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.lifstools.mztab2.model.ExtendedParameter;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.Publication;
import org.lifstools.mztab2.model.PublicationItem;
import org.lifstools.mztab2.model.SpectraRef;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static uk.ac.ebi.pride.jmztab2.model.MZTabConstants.*;
import static uk.ac.ebi.pride.jmztab2.model.MZTabStringUtils.*;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 * Provide a couple of functions for translating, parsing and printing formatted strings
 * defined in the mzTab specification.
 *
 * @author qingwei
 * @author nilshoffmann
 * @since 30/01/13
 *
 */
public class MZTabUtils {
    
    private static final Logger LOGGER = LoggerFactory.getLogger(
        MZTabUtils.class);

    /**
     * The lexical form of
     * <a href="https://www.w3.org/TR/xmlschema-2/#decimal">xs:decimal</a>,
     * which mzTab-M numbers MUST follow (mzTab-M 2.1 l.315, 2.0 l.276): an
     * optional sign, ASCII digits and an optional dot as decimal separator,
     * e.g. -1.5, +2, 3. or .5. No exponent, no whitespace.
     */
    public static final Pattern XS_DECIMAL = Pattern.compile(
        "[+-]?(\\d+(\\.\\d*)?|\\.\\d+)");

    /**
     * The lexical form of
     * <a href="https://www.w3.org/TR/xmlschema-2/#integer">xs:integer</a>:
     * an optional sign and ASCII digits.
     */
    public static final Pattern XS_INTEGER = Pattern.compile("[+-]?\\d+");

    /**
     * A decimal number in scientific notation, e.g. 6.5E2 or 1e-5, the
     * finite lexical form of xs:double that xs:decimal does not have.
     */
    public static final Pattern SCIENTIFIC_NOTATION = Pattern.compile(
        "[+-]?(\\d+(\\.\\d*)?|\\.\\d+)[eE][+-]?\\d+");

    /**
     * Constant <code>NEGATIVE_INFINITY="-INF"</code>, the xs:double form of
     * negative infinity.
     */
    public static final String NEGATIVE_INFINITY = "-" + INFINITY;

    /**
     * The lexical form of a number of an mzTab-M decimal field (#384).
     *
     * mzTab-M 2.1 l.315-317 (2.0 l.276-278): numbers MUST follow xs:decimal;
     * "NaN" is allowed for incalculable numbers and "null" for no data;
     * "Scientific notation and infinity is explicitly not supported". Whether
     * readers must reject infinity and scientific notation is still open
     * (HUPO-PSI/mzTab-M#203 and #178), so both are read, with a warning.
     * Forms that only Java reads, e.g. 1.5d, 0x1p3 or Infinity, are invalid.
     */
    public enum NumberForm {
        /** xs:decimal, e.g. -1.5 */
        DECIMAL,
        /** "NaN", a number that could not be calculated */
        NAN,
        /** "INF" or "-INF", see HUPO-PSI/mzTab-M#203 */
        INFINITY,
        /** scientific notation, e.g. 6.5E2, see HUPO-PSI/mzTab-M#178 */
        SCIENTIFIC,
        /** anything else, e.g. 1.5d, 0x1p3, Infinity, 1,5 or " 1.5" */
        INVALID;

        /**
         * The form of a value, which is not trimmed.
         *
         * @param value the value, not the null marker.
         * @return the form, INVALID for null.
         */
        public static NumberForm of(String value) {
            if (value == null) {
                return INVALID;
            }
            if (XS_DECIMAL.matcher(value).matches()) {
                return DECIMAL;
            }
            if (CALCULATE_ERROR.equals(value)) {
                return NAN;
            }
            if (MZTabConstants.INFINITY.equals(value) || NEGATIVE_INFINITY.equals(value)) {
                return INFINITY;
            }
            if (SCIENTIFIC_NOTATION.matcher(value).matches()) {
                return SCIENTIFIC;
            }
            return INVALID;
        }
    }

    /**
     * Writes a number of a decimal field. The spec says that numbers follow
     * xs:decimal and that "Scientific notation and infinity is explicitly not
     * supported" (mzTab-M 2.1 l.315-317, 2.0 l.276-278), so a finite value is
     * written as a plain decimal, the shortest that reads back as the same
     * double, as Double.toString gives it but without exponent, e.g. 756.0,
     * 0.000013346352 for 1.3346352E-5, 0.00001 for 1.0E-5 and 10000000000
     * for 1.0E10. NaN is written as "NaN", and so is infinity: a value that
     * could not be calculated, e.g. a ratio with a zero denominator (#384).
     *
     * @see #parseDouble(String)
     * @param value a {@link java.lang.Double} object.
     * @return a {@link java.lang.String} object.
     */
    public static String printDouble(Double value) {
        if (value == null) {
            return NULL;
        } else if (value.isNaN() || value.isInfinite()) {
            return CALCULATE_ERROR;
        } else {
            return plain(value.toString());
        }
    }

    /**
     * A number from Double.toString or Float.toString without exponent; a
     * number without exponent is kept as it is.
     */
    private static String plain(String number) {
        if (number.indexOf('E') < 0) {
            return number;
        }
        // 1.0E-5 is 0.00001, not 0.000010
        return new BigDecimal(number).stripTrailingZeros().toPlainString();
    }

    /**
     * Writes a number in its mzTab form: Double and Float as by
     * {@link #printDouble(Double)}, BigDecimal without exponent, other
     * numbers as by toString.
     *
     * @param value the number, may be null.
     * @return the number, "null" for null.
     */
    public static String printNumber(Number value) {
        if (value == null) {
            return NULL;
        } else if (value instanceof Double) {
            return printDouble((Double) value);
        } else if (value instanceof Float) {
            Float f = (Float) value;
            if (f.isNaN() || f.isInfinite()) {
                return CALCULATE_ERROR;
            }
            // Float.toString keeps the float's own shortest form, e.g. 0.1
            return plain(f.toString());
        } else if (value instanceof BigDecimal) {
            return ((BigDecimal) value).toPlainString();
        } else {
            return value.toString();
        }
    }

    /**
     * Parse the target string, and check is obey the email format or not. If
     * not, return null.
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    public static String parseEmail(String target) {
        target = parseString(target);
        if (target == null) {
            return null;
        }
        
        String regexp = REGEX_EMAIL;
        Pattern pattern = Pattern.compile(regexp);
        Matcher matcher = pattern.matcher(target);
        
        return matcher.matches() ? target : null;
    }
    
    /**
     * Checks the syntax of a SMILES (#250): only the characters of SMILES,
     * brackets that are not nested and balanced parentheses outside of
     * brackets. It does not check the chemistry.
     *
     * @param smiles the SMILES.
     * @return true if the SMILES is well-formed.
     */
    public static boolean isWellFormedSmiles(String smiles) {
        if (smiles == null || smiles.isEmpty()
            || !smiles.matches(REGEX_SMILES_CHARACTERS)) {
            return false;
        }
        int parentheses = 0;
        boolean inBracket = false;
        for (char c : smiles.toCharArray()) {
            switch (c) {
                case '[':
                    if (inBracket) {
                        return false;
                    }
                    inBracket = true;
                    break;
                case ']':
                    if (!inBracket) {
                        return false;
                    }
                    inBracket = false;
                    break;
                case '(':
                    if (inBracket) {
                        return false;
                    }
                    parentheses++;
                    break;
                case ')':
                    if (inBracket || --parentheses < 0) {
                        return false;
                    }
                    break;
                default:
                    break;
            }
        }
        return parentheses == 0 && !inBracket;
    }

    /**
     * Parse the target string, and check is obey the orcid format or not. If
     * not, return null.
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    public static String parseOrcid(String target) {
        target = parseString(target);
        if (target == null) {
            return null;
        }
        
        String regexp = REGEX_ORCID;
        Pattern pattern = Pattern.compile(regexp);
        Matcher matcher = pattern.matcher(target);

        return matcher.matches() ? target : null;
    }

    /**
     * Parse the target string, and check it follows the mzTab Version format.
     * If not, return null.
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    public static String parseMzTabVersion(String target) {
        target = parseString(target);
        if (target == null) {
            return null;
        }
        
        Pattern versionPattern = Pattern.compile(MZTabConstants.REGEX_MZTAB_M);
        Matcher m = versionPattern.matcher(target);
        if (m.matches()) {
            Integer major = Integer.parseInt(m.group("major"));
            Integer minor = Integer.parseInt(m.group("minor"));
            Integer micro = Integer.parseInt(m.group("micro"));
            if (major != 2) {
                return null;
            }
            if (!"M".equals(m.group("profile"))) {
                return null;
            }
            return target;
        }
        return null;
    }

    /**
     * Parameters are always reported as [CV label, accession, name, value]. Any
     * field that is not available MUST be left empty.
     *
     * If the name or value of param contains comma, quotes MUST be added to
     * avoid problems. Nested double quotes are not supported.
     *
     * Notice: name cell never set null.
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link de.isas.mztab2.model.Parameter} object, or null if the
     * target cannot be parsed (null/empty input, missing name, malformed
     * brackets). Callers written against this contract null-check the result;
     * the return type is deliberately not annotated @Nullable yet because that
     * would push NullAway warnings into legacy callers outside this batch
     * (#292 follow-up).
     */
    public static Parameter parseParam(String target) {
        target = parseString(target);
        if (target == null) {
            return null;
        }
        
        try {
            target = target.substring(target.indexOf("[") + 1, target.
                lastIndexOf("]"));
            String[] tokens = target.split(REGEX_PARAM_SPLIT, -1);
            
            if (tokens.length == 4) {
                String cvLabel = tokens[0].trim();
                if(cvLabel.contains("\"")) {
                    cvLabel = removeDoubleQuotes(cvLabel);
                }
                
                String accession = tokens[1].trim();
                if(accession.contains("\"")) {
                    accession = removeDoubleQuotes(accession);
                }
                
                String name = tokens[2].trim();
                if (name.contains("\"")) {  //We remove the escaping because it will be written back in the writer
                    name = removeDoubleQuotes(name);
                }
                
                if (name == null || isEmpty(name)) {
                    return null;
                }
                
                String value = tokens[3].trim();
                if (value.contains("\"")) {  //We remove the escaping because it will be written back in the writer
                    value = removeDoubleQuotes(value);
                }
                if (value == null || isEmpty(value)) {
                    value = null;
                }
                
                if ((cvLabel == null || isEmpty(cvLabel)) && (accession == null || isEmpty(accession))) {
                    return new Parameter().name(name).
                        value(value);
                } else {
                    return new Parameter().cvLabel(cvLabel).
                        cvAccession(accession).
                        name(name).
                        value(value);
                }
            }
        } catch (IndexOutOfBoundsException e) {
            return null;
        }
        
        return null;
        
    }

    /**
     * Multiple identifiers MUST be separated by splitChar.
     *
     * @param splitChar a char.
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.util.List} object.
     */
    public static List<String> parseStringList(char splitChar, String target) {
        List<String> list = new ArrayList<>(splitChar);
        
        target = parseString(target);
        if (target == null) {
            return list;
        }

        // regular express reserved keywords escape
        StringBuilder sb = new StringBuilder();
        switch (splitChar) {
            case '.':
            case '$':
            case '^':
            case '{':
            case '}':
            case '[':
            case ']':
            case '(':
            case ')':
            case '|':
            case '*':
            case '+':
            case '?':
            case '\\':
                sb.append("\\").
                    append(splitChar);
                break;
            default:
                sb.append(splitChar);
        }
        
        String[] items = target.split(sb.toString());
        Collections.addAll(list, items);
        
        return list.stream().
            map(value ->
                value.trim()).
            collect(Collectors.toList());
    }

    /**
     * parse the target into a {@link org.lifstools.mztab2.model.IndexedElement}
     * object.
     *
     * @param target a {@link java.lang.String} object.
     * @param element a {@link uk.ac.ebi.pride.jmztab2.model.MetadataElement}
     * object.
     * @return a {@link org.lifstools.mztab2.model.IndexedElement} object.
     */
    @jakarta.annotation.Nullable
    public static IndexedElement parseIndexedElement(@jakarta.annotation.Nullable String target,
        MetadataElement element) {
        if (target == null) {
            return null;
        }
        target = parseString(target);
        if (target == null) {
            return null;
        }
        
        // the whole value, so that "assay[1], assay[2]" is not read as assay[1]
        Pattern pattern = Pattern.compile(element + "\\[(\\d+)\\]");
        Matcher matcher = pattern.matcher(target);
        if (matcher.matches()) {
            Integer id = Integer.parseInt(matcher.group(1));
            IndexedElement p = new IndexedElementImpl(id, element);
            return p;
        } else {
            return null;
        }
    }

    /**
     * Parse the target into a {@link org.lifstools.mztab2.model.IndexedElement} list.
     * target is a '|' separated list of entries. The list is empty if an entry
     * is not an element of the given type, or is empty, as in "assay[1]|".
     *
     * @param target a {@link java.lang.String} object.
     * @param element a {@link uk.ac.ebi.pride.jmztab2.model.MetadataElement}
     * object.
     * @return a {@link java.util.List} object.
     */
    public static List<IndexedElement> parseRefList(@jakarta.annotation.Nullable String target,
        MetadataElement element) {
        List<IndexedElement> indexedElementList = new ArrayList<>();
        if (target == null) {
            return indexedElementList;
        }
        target = parseString(target);
        if (target == null) {
            return indexedElementList;
        }
        // limit -1 keeps a trailing empty entry
        List<String> list = Arrays.asList(target.split(Pattern.quote(
            MZTabConstants.BAR_S), -1));

        IndexedElement indexedElement;
        for (String item : list) {
            indexedElement = parseIndexedElement(item, element);
            if (indexedElement == null) {
                indexedElementList.clear();
                return indexedElementList;
            }
            indexedElementList.add(indexedElement);
        }
        return indexedElementList;
    }

    /**
     * A list of '|' separated parameters
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.util.List} object.
     */
    public static List<Parameter> parseParamList(String target) {
        List<String> list = parseStringList(BAR, target);
        
        Parameter param;
        SplitList<Parameter> paramList = new SplitList<>(BAR);
        for (String item : list) {
            param = parseParam(item);
            if (param == null) {
                paramList.clear();
                return paramList;
            } else {
                paramList.add(param);
            }
        }
        
        return paramList;
    }

    /**
     * Parses an extended parameter (mzTab-M 2.1), [CV label, accession, name,
     * value], whose value is a string or a nested parameter, e.g.
     * <code>[MS, MS:1000031, instrument model, [MS, MS:1001911, Q Exactive, ]]</code>.
     *
     * Fields that contain commas, brackets or bars are put in double quotes.
     * An unquoted value in brackets is a nested parameter, which may not have
     * a nested parameter itself. Commas and bars inside the brackets of the
     * nested parameter, and inside double quotes, do not separate fields.
     *
     * @param target the value.
     * @return the extended parameter, or null if the value is not an extended
     * parameter.
     */
    @jakarta.annotation.Nullable
    public static ExtendedParameter parseExtendedParam(String target) {
        target = parseString(target);
        if (target == null) {
            return null;
        }
        String[] fields = parameterFields(target);
        if (fields == null) {
            return null;
        }
        String valueField = fields[3].trim();
        Parameter nested = null;
        String value = null;
        if (valueField.startsWith("[")) {
            String[] nestedFields = parameterFields(valueField);
            if (nestedFields == null || nestedFields[3].trim().startsWith("[")) {
                return null;
            }
            nested = toParameter(new Parameter(), nestedFields);
            if (nested == null) {
                return null;
            }
        } else {
            value = removeDoubleQuotes(valueField);
        }
        ExtendedParameter param = new ExtendedParameter();
        String[] outer = new String[]{fields[0], fields[1], fields[2], ""};
        if (toParameter(param, outer) == null) {
            return null;
        }
        if (nested != null) {
            param.setValueParameter(nested);
        } else {
            param.setValue(value);
        }
        return param;
    }

    /**
     * Parses a '|' separated list of extended parameters (mzTab-M 2.1), see
     * {@link #parseExtendedParam(String)}. Spaces around the bars are
     * accepted.
     *
     * @param target the value.
     * @return the extended parameters, or an empty list if an entry is not an
     * extended parameter.
     */
    public static List<ExtendedParameter> parseExtendedParamList(String target) {
        List<ExtendedParameter> paramList = new SplitList<>(BAR);
        target = parseString(target);
        if (target == null) {
            return paramList;
        }
        List<String> items = splitTopLevel(target, BAR);
        if (items == null) {
            return paramList;
        }
        for (String item : items) {
            ExtendedParameter param = parseExtendedParam(item);
            if (param == null) {
                paramList.clear();
                return paramList;
            }
            paramList.add(param);
        }
        return paramList;
    }

    /**
     * The four fields of a parameter in brackets, or null if the value is not
     * one bracketed parameter of four fields.
     */
    @jakarta.annotation.Nullable
    private static String[] parameterFields(String target) {
        String trimmed = target.trim();
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
            return null;
        }
        // the brackets must enclose the whole value, as in [a, b, c, d]
        List<String> outer = splitTopLevel(trimmed, BAR);
        if (outer == null || outer.size() != 1) {
            return null;
        }
        List<String> tokens = splitTopLevel(trimmed.substring(1, trimmed.length() - 1), COMMA);
        if (tokens == null || tokens.size() != 4) {
            return null;
        }
        return tokens.toArray(new String[0]);
    }

    /**
     * Sets CV label, accession, name and value of the parameter from the four
     * fields; null if the name is empty.
     */
    @jakarta.annotation.Nullable
    private static <T extends Parameter> T toParameter(T param, String[] fields) {
        String name = removeDoubleQuotes(fields[2]);
        if (name == null || isEmpty(name)) {
            return null;
        }
        String cvLabel = removeDoubleQuotes(fields[0]);
        String accession = removeDoubleQuotes(fields[1]);
        param.setCvLabel(cvLabel == null ? "" : cvLabel);
        param.setCvAccession(accession == null ? "" : accession);
        param.setName(name);
        param.setValue(removeDoubleQuotes(fields[3]));
        return param;
    }

    /**
     * Splits the value at the separator, outside of double quotes and
     * brackets; null if quotes or brackets are not balanced, or if the
     * brackets do not enclose whole entries, as in "[a] b".
     */
    @jakarta.annotation.Nullable
    private static List<String> splitTopLevel(String target, char separator) {
        List<String> parts = new ArrayList<>();
        boolean quoted = false;
        int depth = 0;
        boolean closed = false;
        StringBuilder current = new StringBuilder();
        for (char c : target.toCharArray()) {
            if (c == '"') {
                quoted = !quoted;
            } else if (!quoted && c == '[') {
                depth++;
            } else if (!quoted && c == ']') {
                depth--;
                if (depth < 0) {
                    return null;
                }
                if (depth == 0 && separator == BAR) {
                    closed = true;
                    current.append(c);
                    continue;
                }
            } else if (!quoted && depth == 0 && c == separator) {
                parts.add(current.toString());
                current.setLength(0);
                closed = false;
                continue;
            }
            if (closed && !Character.isWhitespace(c)) {
                // text after the closing bracket of an entry
                return null;
            }
            current.append(c);
        }
        if (quoted || depth != 0) {
            return null;
        }
        parts.add(current.toString());
        return parts;
    }

    /**
     * A '|' delimited list of GO accessions
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.util.List} object.
     */
    public static List<String> parseGOTermList(String target) {
        List<String> list = parseStringList(COMMA, target);
        
        List<String> goList = new SplitList<>(COMMA);
        for (String item : list) {
            item = parseString(item);
            if (item.startsWith("GO:")) {
                goList.add(item);
            } else {
                goList.clear();
                break;
            }
        }
        
        return goList;
    }

    /**
     * <p>
     * parseInteger.</p>
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.Integer} object.
     */
    @jakarta.annotation.Nullable
    public static Integer parseInteger(String target) {
        if (parseString(target) == null) {
            return null;
        }
        
        // xs:integer only, without whitespace: Integer.parseInt also reads
        // non-ASCII digits (#384)
        if (!XS_INTEGER.matcher(target).matches()) {
            return null;
        }
        
        Integer integer;
        
        try {
            integer = Integer.parseInt(target);
        } catch (NumberFormatException e) {
            integer = null;
        }
        
        return integer;
    }

    /**
     * Reads a number of a decimal field (#384): an xs:decimal, "NaN", and,
     * while HUPO-PSI/mzTab-M#203 and #178 are open, "INF", "-INF" and
     * scientific notation, see {@link NumberForm}. The line parser warns
     * about the latter two. Other forms that Java reads, e.g. 1.5d, 0x1p3,
     * Infinity or a value with whitespace, are not numbers of mzTab-M.
     *
     * @param target a {@link java.lang.String} object.
     * @return the number, null for null, "null" or an invalid number.
     */
    @jakarta.annotation.Nullable
    public static Double parseDouble(String target) {
        if (parseString(target) == null) {
            return null;
        }
        
        switch (NumberForm.of(target)) {
            case DECIMAL:
            case SCIENTIFIC:
                return Double.valueOf(target);
            case NAN:
                return Double.NaN;
            case INFINITY:
                return NEGATIVE_INFINITY.equals(target)
                    ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
            default:
                return null;
        }
    }

    /**
     * <p>
     * parseLong.</p>
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.Long} object.
     */
    @jakarta.annotation.Nullable
    public static Long parseLong(String target) {
        if (parseString(target) == null) {
            return null;
        }
        
        if (!XS_INTEGER.matcher(target).matches()) {
            return null;
        }
        try {
            return Long.parseLong(target);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * <p>
     * parseDoubleList.</p>
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.util.List} object.
     */
    public static List<Double> parseDoubleList(String target) {
        List<String> list = parseStringList(BAR, target);
        
        Double value;
        List<Double> valueList = new ArrayList<>(BAR);
        for (String item : list) {
            if (isNullItem(item)) {
                // a missing value at this position (#381)
                valueList.add(null);
                continue;
            }
            value = parseDouble(item);
            if (value == null) {
                valueList.clear();
                break;
            } else {
                valueList.add(value);
            }
        }
        
        return valueList;
    }

    /**
     * Whether an item of a bar-separated list is the null marker "null", a
     * missing value at its position: mzTab-M allows "null" values between
     * bars (#381).
     *
     * @param item an item of a list, as {@link #parseStringList} gives it.
     * @return true if the item is "null".
     */
    public static boolean isNullItem(String item) {
        return item != null && NULL.equalsIgnoreCase(item.trim());
    }

    /**
     * <p>
     * parseIntegerList.</p>
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.util.List} object.
     */
    public static List<Integer> parseIntegerList(String target) {
        List<String> list = parseStringList(BAR, target);
        
        Integer value;
        List<Integer> valueList = new ArrayList<>(BAR);
        for (String item : list) {
            value = parseInteger(item);
            if (value == null) {
                valueList.clear();
                break;
            } else {
                valueList.add(value);
            }
        }
        
        return valueList;
    }

    /**
     * <p>
     * parseURI.</p>
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.net.URI} object.
     */
    @jakarta.annotation.Nullable
    public static URI parseURI(String target) {
        target = parseString(target);
        if (target == null) {
            return null;
        }
        
        URI uri;
        
        try {
            uri = new URI(target);
        } catch (URISyntaxException e) {
            uri = null;
        }
        
        return uri;
    }

    /**
     * A publication on this unit. Each identifier has the form
     * {@code <type>:<accession>}; the type MUST be one of "pubmed", "doi" or
     * "uri", in lower case, and a "uri" accession MUST be an absolute URI
     * (mzTab-M 2.1 field reference, publication[n], l.262-268). Multiple
     * identifiers MUST be separated by "|".
     *
     * @param publication a {@link de.isas.mztab2.model.Publication} object.
     * @param lineNumber the line number while parsing.
     * @param target a {@link java.lang.String} object.
     * @return a {@link de.isas.mztab2.model.Publication} object.
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException in case of
     * parsing or formatting issues of the publication string.
     */
    public static Publication parsePublicationItems(Publication publication,
        int lineNumber, String target) throws MZTabException {
        List<String> list = parseStringList(BAR, target);
        
        PublicationItem.TypeEnum type;
        String accession;
        PublicationItem item;
        for (String pub : list) {
            pub = parseString(pub);
            if (pub == null) {
                // an empty item: reported as an invalid publication
                publication.getPublicationItems().
                    clear();
                return publication;
            }
            // split at the first ':' only, a DOI may contain ':' itself;
            // the accession is kept as written (#249)
            int colon = pub.indexOf(COLON);
            String[] items = colon < 0 ? new String[]{pub} : new String[]{
                pub.substring(0, colon), pub.substring(colon + 1)};
            if (items.length == 2 && !items[1].trim().isEmpty()) {
                try {
                    // "<type> MUST be one of pubmed, doi or uri, in lower
                    // case" (mzTab-M 2.1 field reference, l.262): PUBMED:
                    // or DOI: is an invalid publication (#383)
                    type = PublicationItem.TypeEnum.fromValue(items[0]);
                    if (type == null) {
                        throw new MZTabException(new MZTabError(
                            FormatErrorType.Publication, lineNumber, target, pub));
                    }
                
                    accession = items[1].trim();
                    // the accession is a PubMed id, a DOI or an absolute
                    // URI, nothing else (#250, #383): this also rejects "/"
                    // instead of "|" before the next item, a DOI URL and a
                    // doubled "doi:"
                    if (!isPublicationAccession(type, accession)) {
                        throw new MZTabException(new MZTabError(
                            FormatErrorType.Publication, lineNumber, target, pub));
                    }
                    item = new PublicationItem().type(type).
                        accession(accession);
                    publication.addPublicationItemsItem(item);
                } catch (IllegalArgumentException e) {
                    throw new MZTabException(new MZTabError(
                        FormatErrorType.Publication, lineNumber, target, pub));
                }
            } else {
                throw new MZTabException(new MZTabError(
                    FormatErrorType.Publication, lineNumber, target, pub));
            }
            
        }
        
        return publication;
    }

    private static final Pattern WHITESPACE_AROUND_BAR = Pattern.compile(
        "\\s\\||\\|\\s");

    /**
     * Whether the value has whitespace before or after a "|" separator, e.g.
     * "pubmed:1 | doi:10.1/x". mzTab-M 2.1 forbids it in publications and
     * spectra_ref (field reference, l.268 and l.2112); the list parsers
     * remove it.
     *
     * @param value the value as written in the file.
     * @return true if a "|" has whitespace next to it.
     */
    public static boolean hasWhitespaceAroundBar(String value) {
        return value != null && WHITESPACE_AROUND_BAR.matcher(value).find();
    }

    /**
     * Whether the accession fits the publication type: a PubMed id (digits
     * only), a DOI name (10.…) or an absolute URI (mzTab-M 2.1 field
     * reference, publication[n], l.264-266).
     */
    private static boolean isPublicationAccession(PublicationItem.TypeEnum type,
        String accession) {
        switch (type) {
            case PUBMED:
                return accession.matches(REGEX_PUBMED_ID);
            case DOI:
                return accession.matches(REGEX_DOI);
            case URI:
                try {
                    return new URI(accession).isAbsolute();
                } catch (URISyntaxException e) {
                    return false;
                }
            default:
                return false;
        }
    }

    /**
     * Parse a {@link de.isas.mztab2.model.SpectraRef} list. A reference that
     * names only the ms_run ({@code ms_run[1]}) has the reference
     * {@code null}.
     *
     * @param context a
     * {@link uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext} object.
     * @param metadata a {@link de.isas.mztab2.model.Metadata} object.
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.util.List} object.
     */
    public static List<SpectraRef> parseSpectraRefList(
        MZTabParserContext context, Metadata metadata, String target) {
        List<String> list = parseStringList(BAR, target);
        List<SpectraRef> refList = new ArrayList<>();
        
        // ms_run[n]:{SPECTRA_REF}, or ms_run[n] alone when no spectrum was
        // used; any other item makes the whole value invalid (#250)
        Pattern pattern = Pattern.compile("ms_run\\[(\\d+)\\](?::(.+))?");
        Matcher matcher;
        Integer ms_file_id;
        String reference;
        SpectraRef ref;
        for (String item : list) {
            matcher = pattern.matcher(item.trim());
            if (!matcher.matches()) {
                refList.clear();
                break;
            } else {
                ms_file_id = Integer.parseInt(matcher.group(1));
                // whitespace around the reference is reported by the parser
                // and removed here (#250)
                reference = matcher.group(2) == null ? null : matcher.group(2).trim();
                if (reference != null && reference.isEmpty()) {
                    refList.clear();
                    break;
                }
                
                MsRun msRun = context.getMsRunMap().
                    get(ms_file_id);
                if (msRun == null) {
                    ref = null;
                } else {
                    ref = new SpectraRef().msRun(msRun).
                        reference(reference);
                }
                
                if (ref == null) {
                    refList.clear();
                    break;
                } else {
                    refList.add(ref);
                }
            }
        }
        
        return refList;
    }

    /**
     * Solve the conflict about minus char between modification position and
     * CHEMMOD charge. For example: 13-CHEMMOD:-159
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String translateMinusToUnicode(String target) {
        Pattern pattern = Pattern.compile("(CHEMMOD:.*)(-)(.*)");
        Matcher matcher = pattern.matcher(target);
        StringBuilder sb = new StringBuilder();
        if (matcher.find()) {
            sb.append(matcher.group(1));
            sb.append("&minus;");
            sb.append(matcher.group(3));
            
        } else {
            sb.append(target);
        }
        return sb.toString();
    }

    /**
     * <p>
     * translateMinusInCVtoUnicode.</p>
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String translateMinusInCVtoUnicode(String target) {
        Pattern pattern = Pattern.compile("\\[([^\\[\\]]+)\\]");
        Matcher matcher = pattern.matcher(target);
        
        StringBuilder sb = new StringBuilder();
        
        int start = 0;
        int end;
        while (matcher.find()) {
            end = matcher.start(1);
            sb.append(target.substring(start, end));
            sb.append(matcher.group(1).
                replaceAll("-", "&minus;"));
            start = matcher.end(1);
        }
        sb.append(target.substring(start, target.length()));
        
        return sb.toString();
    }

    /**
     * <p>
     * translateUnicodeCVTermMinus.</p>
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String translateUnicodeCVTermMinus(String target) {
        return target.replaceAll("&minus;", "-");
    }

    /**
     * Solve the conflict about minus char between modification position and
     * CHEMMOD charge. For example: 13-CHEMMOD:-159
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String translateUnicodeToMinus(String target) {
        Pattern pattern = Pattern.compile("(.*CHEMMOD:.*)(&minus;)(.*)");
        Matcher matcher = pattern.matcher(target);
        if (matcher.find()) {
            StringBuilder sb = new StringBuilder();
            
            sb.append(matcher.group(1));
            sb.append("-");
            sb.append(matcher.group(3));
            
            return sb.toString();
        } else {
            return target;
        }
    }

    /**
     * locate param label [label, accession, name, value], translate ',' to '\t'
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String translateCommaToTab(String target) {
        Pattern pattern = Pattern.compile("\\[([^\\[\\]]+)\\]");
        Matcher matcher = pattern.matcher(target);
        
        StringBuilder sb = new StringBuilder();
        
        int start = 0;
        int end;
        while (matcher.find()) {
            end = matcher.start(1);
            sb.append(target.substring(start, end));
            sb.append(matcher.group(1).
                replaceAll(",", "\t"));
            start = matcher.end(1);
        }
        sb.append(target.substring(start, target.length()));
        
        return sb.toString();
    }

    /**
     * solve the conflict about comma char which used in split modification and
     * split cv param components.
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String translateTabToComma(String target) {
        Pattern pattern = Pattern.compile("\\[([^\\[\\]]+)\\]");
        Matcher matcher = pattern.matcher(target);
        
        StringBuilder sb = new StringBuilder();
        
        int start = 0;
        int end;
        while (matcher.find()) {
            end = matcher.start(1);
            sb.append(target.substring(start, end));
            sb.append(matcher.group(1).
                replaceAll("\t", ","));
            start = matcher.end(1);
        }
        sb.append(target.substring(start, target.length()));
        
        return sb.toString();
    }

    //Solve the problem for Neutral losses in CvTerm format
    /**
     * <p>
     * translateMinusToTab.</p>
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String translateMinusToTab(String target) {
        Pattern pattern = Pattern.compile("\\[([^\\[\\]]+)\\]");
        Matcher matcher = pattern.matcher(target);
        
        StringBuilder sb = new StringBuilder();
        
        int start = 0;
        int end;
        while (matcher.find()) {
            end = matcher.start(1);
            sb.append(target.substring(start, end));
            sb.append(matcher.group(1).
                replaceAll("-", "\t"));
            start = matcher.end(1);
        }
        sb.append(target.substring(start, target.length()));
        
        return sb.toString();
        
    }
    
    private static String replaceLast(String string, String toReplace,
        String replacement) {
        int pos = string.lastIndexOf(toReplace);
        if (pos > -1) {
            return string.substring(0, pos)
                + replacement
                + string.substring(pos + toReplace.length(), string.length());
        }
        return string;
    }

    /**
     * <p>
     * translateLastToTab.</p>
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String translateLastToTab(String target) {
        Pattern pattern = Pattern.compile("\\[([^\\[\\]]+)\\]");
        Matcher matcher = pattern.matcher(target);
        
        StringBuilder sb = new StringBuilder();
        
        int start = 0;
        int end;
        while (matcher.find()) {
            end = matcher.start(1);
            sb.append(target.substring(start, end));
            sb.append(replaceLast(matcher.group(1), "-", "\t"));
            start = matcher.end(1);
        }
        sb.append(target.substring(start, target.length()));
        
        return sb.toString();
        
    }

    /**
     * solve the conflict about comma char which used in split modification and
     * split cv param components.
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String translateTabToMinus(String target) {
        Pattern pattern = Pattern.compile("\\[([^\\[\\]]+)\\]");
        Matcher matcher = pattern.matcher(target);
        
        StringBuilder sb = new StringBuilder();
        
        int start = 0;
        int end;
        while (matcher.find()) {
            end = matcher.start(1);
            sb.append(target.substring(start, end));
            sb.append(matcher.group(1).
                replaceAll("\t", "-"));
            start = matcher.end(1);
        }
        sb.append(target.substring(start, target.length()));
        
        return sb.toString();
    }

    /**
     * If there exists reserved characters in value, like comma, the string need
     * to be escape. However the escaping char is not store because it will be
     * write back in the writer. Nested double quotes are not supported.
     *
     * @param value a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    @jakarta.annotation.Nullable
    public static String removeDoubleQuotes(String value) {
        
        if (value != null) {
            int length;
            int count;
            
            value = value.trim();
            length = value.length();
            
            value = value.replaceAll("\"", "");
            count = length - value.length();
            
            if (isEmpty(value)) {
                value = null;
            }
            
            if (count > 2) {
                LOGGER.warn(
                    "Nested double quotes in value, " + count + " occurrences have been replaced.");
            }
        }
        
        return value;
    }
    
}
