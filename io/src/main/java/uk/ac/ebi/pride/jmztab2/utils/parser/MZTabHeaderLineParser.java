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

import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import org.lifstools.mztab2.model.StudyVariable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import uk.ac.ebi.pride.jmztab2.model.MZBoolean;
import uk.ac.ebi.pride.jmztab2.model.MZTabColumn;
import uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import uk.ac.ebi.pride.jmztab2.model.Section;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;


/**
 * A couple of common method used to parse a header line into {@link uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory} structure.
 *
 * NOTICE: {@link uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory} registers a couple of {@link MZTabColumn} keyed by
 * {@link uk.ac.ebi.pride.jmztab2.model.ColumnPosition}. When parsing a header line, the column's physical (1-based)
 * position in the header is used directly as its order, so columns are registered in the same order they appear
 * in the file. {@link uk.ac.ebi.pride.jmztab2.utils.parser.PositionMapping} is then used to map those physical
 * positions to the registered columns when parsing subsequent data lines.
 *
 * @author qingwei
 * @see SMHLineParser
 * @see SMFLineParser
 * @see SMELineParser
 * @since 11/02/13
 * 
 */
public abstract class MZTabHeaderLineParser extends MZTabLineParser {

    protected MZTabColumnFactory factory;
    protected Metadata metadata;

    /**
     * Parse a header line into {@link uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory} structure.
     *
     * @param context the parser context, keeping dynamic state and lookup associations.
     * @param factory  SHOULD NOT set null
     * @param metadata SHOULD NOT set null
     */
    protected MZTabHeaderLineParser(MZTabParserContext context, MZTabColumnFactory factory, Metadata metadata) {
        super(context);
        if (factory == null) {
            throw new NullPointerException("Header line should be parsed first!");
        }
        this.factory = factory;

        if (metadata == null) {
            throw new NullPointerException("Metadata should be created first!");
        }
        this.metadata = metadata;
    }

    /**
     * {@inheritDoc}
     *
     * Parse a header line into {@link MZTabColumnFactory} structure. There are several steps in this method:
     * Step 1: {@link #parseColumns()} focus on validate and parse all columns. 
     * Step 2: {@link #refine()}
     */
    @Override
    public void parse(int lineNumber, String line, MZTabErrorList errorList) throws MZTabException {
        super.parse(lineNumber, line, errorList);
        removeTrailingEmptyCells(widthWithoutTrailingEmptyCells());

        checkDuplicateHeaders();
        int offset;
        try {
            offset = parseColumns();
        } catch (IllegalArgumentException e) {
            // MZTabError renders a null value as an empty string, so a null
            // message is replaced here with the same empty string
            throw new MZTabException(new MZTabError(LogicalErrorType.HeaderNotValid, lineNumber, requireSection().getName(), java.util.Objects.requireNonNullElse(e.getMessage(), ""), "" + items.length));
        }
        if (offset != items.length) {
            this.errorList.add(new MZTabError(LogicalErrorType.HeaderLine, lineNumber, requireSection().getName(), "" + offset, "" + items.length));
        }
        checkColumnOrder();

        refine();

    }

    /**
     * Column headers are case-insensitive and MUST be unique within a section.
     */
    private void checkDuplicateHeaders() throws MZTabException {
        Set<String> seen = new HashSet<>();
        for (int i = 1; i < items.length; i++) {
            String header = items[i].trim();
            if (!seen.add(header.toLowerCase(Locale.ROOT))) {
                throw new MZTabException(new MZTabError(LogicalErrorType.DuplicateColumnHeader, lineNumber, header, requireSection().getName()).column(header));
            }
        }
    }

    /**
     * "The order of columns MUST follow the order specified below" (mzTab-M
     * 2.0 field reference, l.993, l.1345 and l.1550; 2.1 field reference,
     * l.1326, l.1660 and l.1873), and opt_ columns "can be added to the end"
     * of a table (2.0, l.1317, l.1524 and l.1861; 2.1 specification, l.469).
     * Both versions list the same order. jmzTab-m
     * reads the columns by their header, so a column out of order
     * (Warn-1054) and an opt_ column before a column of the specification
     * (Warn-1055) are warnings, each reported once per header line (#414).
     */
    private void checkColumnOrder() {
        String latest = null;
        int latestPlace = -1;
        String firstOpt = null;
        boolean orderReported = false;
        boolean optReported = false;
        for (int i = 1; i < items.length; i++) {
            String header = items[i].trim();
            if (header.startsWith(MZTabConstants.OPT_PREFIX)) {
                if (firstOpt == null) {
                    firstOpt = header;
                }
                continue;
            }
            int place = columnPlace(header);
            if (place < 0) {
                continue;
            }
            if (firstOpt != null && !optReported) {
                errorList.add(new MZTabError(FormatErrorType.OptionalColumnNotAtEnd, lineNumber,
                    firstOpt, header, requireSection().getPrefix()).column(firstOpt));
                optReported = true;
            }
            if (place < latestPlace) {
                if (!orderReported) {
                    // latest is assigned together with latestPlace in the
                    // else branch below, so it is never null here
                    errorList.add(new MZTabError(FormatErrorType.ColumnOrder, lineNumber,
                        header, java.util.Objects.requireNonNull(latest,
                            "latest is assigned together with latestPlace"), requireSection().getPrefix()).column(header));
                    orderReported = true;
                }
            } else {
                latestPlace = place;
                latest = header;
            }
        }
    }

    /**
     * The place of a column in the column order of the specification, for
     * {@link #checkColumnOrder()}: a column with a higher place comes later.
     * The abundance columns of a table share one place after the columns of
     * the specification: the specification does not order
     * abundance_assay[1-n], abundance_study_variable[1-n] and
     * abundance_variation_study_variable[1-n] among each other, and files,
     * among them the examples of the specification, interleave them.
     *
     * @param header the column header as written in the file.
     * @return the place, or -1 for a column that the table does not define,
     * which is reported as such; -1 for every column by default, which
     * leaves the order unchecked.
     */
    protected int columnPlace(String header) {
        return -1;
    }

    /**
     * This methods delegates to the subclasses the parsing of the columns. All of the columns are defined in 
     * {@link uk.ac.ebi.pride.jmztab2.model.SmallMoleculeColumn}, {@link uk.ac.ebi.pride.jmztab2.model.SmallMoleculeFeatureColumn}, or {@link uk.ac.ebi.pride.jmztab2.model.SmallMoleculeEvidenceColumn}.
     *
     * @return the next physical index of column available after the parsing.
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException if any structural or logical errors are encountered that prohibit further processing.
     */
    protected abstract int parseColumns() throws MZTabException;


    /**
     * Some validate operation need to be done after the whole {@link uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory} created.
     * Thus, user can add them, and called at the end of the
     * {@link #parse(int, String, MZTabErrorList)} method.
     *
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException if any structural or logical errors are encountered that prohibit further processing.
     */
    protected abstract void refine() throws MZTabException;


    /**
     * Checks that the mandatory columns are present. Every missing column is
     * reported as {@link FormatErrorType#StableColumn} at its column, not only
     * the first (#244); then the validation ends, as for a single missing
     * column: the last missing column is thrown, the others are added to the
     * error list before.
     *
     * @param columnHeaders the headers of the mandatory columns, in order.
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException if a
     * mandatory column is missing.
     */
    protected void checkMandatoryColumns(List<String> columnHeaders) throws MZTabException {
        List<MZTabError> missing = new ArrayList<>();
        for (String columnHeader : columnHeaders) {
            if (factory.findColumnByHeader(columnHeader) == null) {
                missing.add(new MZTabError(FormatErrorType.StableColumn, lineNumber, columnHeader).column(columnHeader));
            }
        }
        if (!missing.isEmpty()) {
            for (MZTabError error : missing.subList(0, missing.size() - 1)) {
                errorList.add(error);
            }
            throw new MZTabException(missing.get(missing.size() - 1));
        }
    }

    /**
     * Reports a header column that cannot be read and skips it: the column is
     * not registered, its cells in the rows are not read, and the rows are
     * still validated against the other columns (#286).
     *
     * @param e the exception that the column's check threw
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException again, if
     * it carries no error to report.
     */
    protected void skipColumn(MZTabException e) throws MZTabException {
        if (e.getError() == null) {
            throw e;
        }
        errorList.add(e.getError());
        factory.skipColumn();
    }

    /**
     * Refine optional columns and check, whether they were properly defined.
     * These re-validate operation will called in {@link #refine()} method.
     *
     * A missing column is added to the error list instead of being thrown, so
     * that all missing columns of a header line are reported, not only the first.
     *
     * @param section a {@link Section} object defining the part of the document.
     * @param columnHeader a {@link java.lang.String} object.
     */
    protected void refineOptionalColumn(Section section, String columnHeader) {
        if (factory.findColumnByHeader(columnHeader) == null) {
            errorList.add(new MZTabError(LogicalErrorType.NotDefineInHeader, lineNumber, columnHeader, section.getName()).column(columnHeader));
        }
    }

    /**
     * Additional columns can be added to the end of the protein table. These column headers MUST start with the prefix "opt_".
     * Column names MUST only contain the following characters: 'A'-'Z', 'a'-'z', '0'-'9', '_', '-', '[', ']', and ':'.
     *
     * the format: opt_{IndexedElement[id]}_{value}. Spaces within the parameter's name MUST be replaced by '_'.
     *
     * @param nameLabel a {@link java.lang.String} object.
     * @param order the column's 1-based physical header position.
     * @return a boolean.
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException if any structural or logical errors are encountered that prohibit further processing.
     */
    protected boolean checkOptColumnName(String nameLabel, int order) throws MZTabException {
        nameLabel = nameLabel.trim();

        String regexp = MZTabConstants.REGEX_OPT_COLUMN_NAME;
        Pattern pattern = Pattern.compile(regexp);
        Matcher matcher = pattern.matcher(nameLabel);

        Integer id;
        String object_id;
        String value;
        MZTabError error;
        // the whole name, not only a prefix of it (#250)
        if (matcher.matches()) {
            // the pattern accepts ".", which is not among the characters that
            // column names MUST only contain (2.1 draft:
            // mzTab_format_specification_2_1-M.adoc l. 471; 2.0:
            // mzTab_m_2_0_schema.adoc l. 1317). Exporters use it, so it is a
            // warning for now (#419, HUPO-PSI/mzTab-M#216).
            if (nameLabel.indexOf('.') >= 0) {
                errorList.add(new MZTabError(FormatErrorType.OptColumnNameDot,
                    lineNumber, nameLabel).column(nameLabel));
            }
            object_id = matcher.group(1);
            value = matcher.group(4);

            Parameter param = null;
            if (value.startsWith(MZTabConstants.CV_PREFIX)) {
                param = checkCVParamOptColumnName(nameLabel, value);
            }

            Class dataType = getDataType(param);

            if (object_id.contains(MZTabConstants.GLOBAL)) {
                if (param == null) {
                    factory.addOptionalColumn(value, dataType, order);
                } else {
                    factory.addOptionalColumn(param, dataType, order);
                }
            } else {
                id = parseIndex(nameLabel, matcher.group(3));

                if (object_id.contains(Metadata.JSON_PROPERTY_ASSAY)) {
                    Assay element = context.getAssayMap().get(id);
                    // not found assay_id in metadata.
                    if (element == null) {
                        error = new MZTabError(LogicalErrorType.AssayNotDefined, lineNumber, nameLabel).column(nameLabel);
                        throw new MZTabException(error);
                    } else if (param == null) {
                        factory.addOptionalColumn(element, value, dataType, order);
                    } else {
                        factory.addOptionalColumn(element, param, dataType, order);
                    }
                } else if (object_id.contains(Metadata.JSON_PROPERTY_STUDY_VARIABLE)) {
                    StudyVariable element = context.getStudyVariableMap().get(id);
                    // not found study_variable_id in metadata.
                    if (element == null) {
                        error = new MZTabError(LogicalErrorType.StudyVariableNotDefined, lineNumber, nameLabel).column(nameLabel);
                        throw new MZTabException(error);
                    } else if (param == null) {
                        factory.addOptionalColumn(element, value, dataType, order);
                    } else {
                        factory.addOptionalColumn(element, param, dataType, order);
                    }
                } else if (object_id.contains(Metadata.JSON_PROPERTY_MS_RUN)) {
                    // not found ms_run_id in metadata.
                    MsRun element = context.getMsRunMap().get(id);
                    if (element == null) {
                        error = new MZTabError(LogicalErrorType.MsRunNotDefined, lineNumber, nameLabel).column(nameLabel);
                        throw new MZTabException(error);
                    } else if (param == null) {
                        factory.addOptionalColumn(element, value, dataType, order);
                    } else {
                        factory.addOptionalColumn(element, param, dataType, order);
                    }
                }
            }

            return true;
        } else {
            throw new MZTabException(new MZTabError(FormatErrorType.OptionalCVParamColumn, lineNumber, nameLabel).column(nameLabel));
        }
    }

    /**
     * An kind of {@link CVParamOptionColumn} which use CV parameter accessions in following the format:
     * opt_{OBJECT_ID}_cv_{accession}_{parameter name}. Spaces within the parameter' s name MUST be replaced by '_'.
     */
    @jakarta.annotation.Nullable
    private Parameter checkCVParamOptColumnName(String nameLabel, String valueLabel) throws MZTabException {
        nameLabel = nameLabel.trim();
        valueLabel = valueLabel.trim();

        String regexp = MZTabConstants.REGEX_CV_PARAM_OPT_COLUMN_NAME;
        Pattern pattern = Pattern.compile(regexp);
        Matcher matcher = pattern.matcher(valueLabel);

        Parameter param;
        if (!matcher.find() || matcher.end() != valueLabel.length()) {
            throw new MZTabException(new MZTabError(FormatErrorType.OptionalCVParamColumn, lineNumber, nameLabel).column(nameLabel));
        } else {
            String accession = matcher.group(2);
            String name = matcher.group(4);
            // e.g. opt_global_cv_MS:1002217: the accession is read as the
            // name, there is no accession (#251)
            if (accession == null || name == null || name.trim().length() == 0) {
                throw new MZTabException(new MZTabError(FormatErrorType.OptionalCVParamColumn, lineNumber, nameLabel).column(nameLabel));
            }

            param = matcher.group(4) == null ? null : new Parameter().cvAccession(accession).name(name);
        }

        return param;
    }

    /**
     * Some {@link CVParamOptionColumn}, their data type have defined. Currently, we provide two {@link Parameter}
     * which defined in the mzTab specification. One is "emPAI value" (MS:1001905), data type is Double;
     * another is "decoy peptide" (MS:1002217), the data type is Boolean (0/1). Besides them, "opt_" start optional
     * column data type is String.
     *
     * @see #checkOptColumnName(String, int)
     */
    private Class getDataType(@jakarta.annotation.Nullable Parameter param) {
        Class dataType;

        if (param == null) {
            dataType = String.class;
        } else {
            // checkCVParamOptColumnName, the only caller that passes a
            // parameter, rejects a missing accession (#251), so the accession
            // is never null here
            String accession = java.util.Objects.requireNonNull(param.getCvAccession(),
                "checkCVParamOptColumnName rejects a missing accession");
            if (accession.equals("MS:1001905")) {
                dataType = Double.class;
            } else if (accession.equals("MS:1002217")) {
                dataType = MZBoolean.class;
            } else if (accession.equals("PRIDE:0000303")) {
                dataType = MZBoolean.class;
            } else {
                dataType = String.class;
            }
        }

        return dataType;
    }

    /**
     * <p>checkAbundanceColumns.</p>
     *
     * @param offset a int.
     * @param order the column's 1-based physical header position.
     * @return a int.
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException if any structural or logical errors are encountered that prohibit further processing.
     */
    protected int checkAbundanceColumns(int offset, int order) throws MZTabException {
        String headerString = items[offset];
        if (headerString.contains(SmallMoleculeSummary.JSON_PROPERTY_ABUNDANCE_ASSAY)) {
            checkAbundanceAssayColumn(headerString, order);
            return offset;
        } else if (headerString.contains(SmallMoleculeSummary.JSON_PROPERTY_ABUNDANCE_STUDY_VARIABLE) || headerString.contains(SmallMoleculeSummary.JSON_PROPERTY_ABUNDANCE_VARIATION_STUDY_VARIABLE)) {
            checkAbundanceStudyVariableColumns(headerString, order);
            return offset;
        } else {
            MZTabError error = new MZTabError(FormatErrorType.AbundanceColumn, lineNumber, headerString).column(headerString);
            throw new MZTabException(error);
        }
    }

    /**
     * Check (protein|peptide|smallmolecule)_abundance is correct, and return object value label.
     * For example, protein_abundance_std_error_study_variable[id], return study_variable[id].
     */
    private String checkAbundanceSection(String abundanceHeader) throws MZTabException {
        // the column as written in the file; the message keeps the lower-cased header
        String column = abundanceHeader;
        abundanceHeader = abundanceHeader.trim().toLowerCase();

        Pattern pattern = Pattern.compile(MZTabConstants.REGEX_ABUNDANCE_COLUMN_NAME);
        Matcher matcher = pattern.matcher(abundanceHeader);

        if (matcher.find()) {
//            String sectionName = matcher.group(1);
//            if (sectionName != null &&
//                    !(sectionName.equals(Section.Protein.getName()) && section != Section.Protein_Header) &&
//                    !(sectionName.equals(Section.Peptide.getName()) && section != Section.Peptide_Header) &&
//                    !(sectionName.equals(Section.Small_Molecule.getName()) && section != Section.Small_Molecule_Header)) {
                return matcher.group(1);
//            }

//            MZTabError error = new MZTabError(FormatErrorType.AbundanceColumn, lineNumber, abundanceHeader);
//            throw new MZTabException(error);
        } else {
            MZTabError error = new MZTabError(FormatErrorType.AbundanceColumn, lineNumber, abundanceHeader).column(column);
            throw new MZTabException(error);
        }
    }

    private void checkAbundanceAssayColumn(String abundanceHeader, int order) throws MZTabException {
        String valueLabel = checkAbundanceSection(abundanceHeader);

        Pattern pattern = Pattern.compile(MZTabConstants.REGEX_ABUNDANCE_ASSAY_COLUMN_NAME);
        Matcher matcher = pattern.matcher(valueLabel);
        if (!matcher.find()) {
            MZTabError error = new MZTabError(FormatErrorType.AbundanceColumn, lineNumber, abundanceHeader).column(abundanceHeader);
            throw new MZTabException(error);
        }

        int id = parseIndex(abundanceHeader, matcher.group(1));
        Assay assay = context.getAssayMap().get(id);
        if (assay == null) {
            MZTabError error = new MZTabError(LogicalErrorType.AssayNotDefined, lineNumber, abundanceHeader).column(abundanceHeader);
            throw new MZTabException(error);
        }

        factory.addAbundanceOptionalColumn(assay, order);
    }


    private void checkAbundanceStudyVariableColumns(String header,
                                                    int order) throws MZTabException {
        // the column as written in the file; messages keep the lower-cased header
        String column = header;
        header = header.trim().toLowerCase();

        if (!header.contains(SmallMoleculeSummary.JSON_PROPERTY_ABUNDANCE_STUDY_VARIABLE
            ) && !header.contains(SmallMoleculeSummary.JSON_PROPERTY_ABUNDANCE_VARIATION_STUDY_VARIABLE)) {
            MZTabError error = new MZTabError(FormatErrorType.AbundanceColumn, lineNumber, header).column(column);
            throw new MZTabException(error);
        } else {
            StudyVariable abundanceStudyVariable = checkAbundanceStudyVariableColumn(header, column);

            //adds one column: abundance_study_variable[n] or abundance_variation_study_variable[n], depending on the header
            factory.addAbundanceOptionalColumn(abundanceStudyVariable, checkAbundanceSection(column), order);

        }
    }

    /**
     * Check XXXX_abundance_study_variable[id], XXXX_abundance_stdev_study_variable[id], XXXX_abundance_std_error_study_variable[id]
     * column header. If parse error, stop validate and raise {@link MZTabException}.
     * The lower-cased abundanceHeader goes into messages, column (as written in the file) into their location.
     */
    private StudyVariable checkAbundanceStudyVariableColumn(String abundanceHeader, String column) throws MZTabException {
        String valueLabel = checkAbundanceSection(column);

        Pattern pattern = Pattern.compile(MZTabConstants.REGEX_STUDY_VARIABLE_COLUMN_NAME);
        Matcher matcher = pattern.matcher(valueLabel);
        if (!matcher.find()) {
            MZTabError error = new MZTabError(FormatErrorType.AbundanceColumn, lineNumber, abundanceHeader).column(column);
            throw new MZTabException(error);
        }

        int id = parseIndex(abundanceHeader, matcher.group(1), column);
        StudyVariable studyVariable = context.getStudyVariableMap().get(id);
        if (studyVariable == null) {
            MZTabError error = new MZTabError(LogicalErrorType.StudyVariableNotDefined, lineNumber, abundanceHeader).column(column);
            throw new MZTabException(error);
        }

        return studyVariable;
    }

    /**
     * Parse header to a index id number.
     * If exists parse error, stop validate and throw {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException} directly.
     *
     * @param header a {@link java.lang.String} object.
     * @param id a {@link java.lang.String} object.
     * @return a int.
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException if any structural or logical errors are encountered that prohibit further processing.
     */
    protected int parseIndex(String header, String id) throws MZTabException {
        return parseIndex(header, id, header);
    }

    /**
     * Like {@link #parseIndex(String, String)}, with the column as written in
     * the file for the error's location when header was normalised.
     */
    private int parseIndex(String header, String id, String column) throws MZTabException {
        try {
            Integer index = Integer.parseInt(id);
            if (index < 1) {
                throw new NumberFormatException();
            }

            return index;
        } catch (NumberFormatException e) {
            MZTabError error = new MZTabError(LogicalErrorType.IdNumber, lineNumber, header, id).column(column);
            throw new MZTabException(error);
        }
    }

    /**
     * <p>Getter for the field <code>factory</code>.</p>
     *
     * @return a {@link uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory} object.
     */
    public MZTabColumnFactory getFactory() {
        return factory;
    }
}
