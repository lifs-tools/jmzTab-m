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

import static uk.ac.ebi.pride.jmztab2.model.MZTabConstants.TAB;
import uk.ac.ebi.pride.jmztab2.model.Section;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;

/**
 * Common tab split line parser. If there exists format or logical errors during the parse process,
 * system will add them into {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList}, or break validate and throw {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException}
 * directly.
 *
 * @see MZTabHeaderLineParser
 * @see MZTabDataLineParser
 * @see MTDLineParser
 * @author qingwei
 * @since 10/02/13
 * 
 */
public class MZTabLineParser {

    protected int lineNumber;
    /**
     * The section of the line being parsed, null when its prefix is not one
     * of mzTab-M: {@link #parse(int, String, MZTabErrorList)} reports the
     * prefix as {@link FormatErrorType#LinePrefix} and leaves the field null.
     */
    @jakarta.annotation.Nullable
    protected Section section;
    // assigned by parse(int, String, MZTabErrorList) before any use; the
    // non-null defaults keep the @NonNull contract between construction and
    // the first parse call
    protected String line = "";

    /**
     * based on TAB char to split raw line into String array.
     */
    protected String[] items = new String[0];

    /**
     * The cells of the line as written, with the whitespace around their
     * values; the same positions as {@link #items}.
     */
    protected String[] rawItems = new String[0];

    protected final MZTabParserContext context;
    protected MZTabErrorList errorList = new MZTabErrorList();
    
    /**
     * <p>Constructor for MZTabLineParser.</p>
     *
     * @param context a {@link uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext} object.
     */
    protected MZTabLineParser(MZTabParserContext context) {
        if (context == null) {
            throw new NullPointerException("Parser context should be created first!");
        }
        this.context = context;
    }

    /**
     * We assume that user before call this method, have parse the raw line
     * is not empty line and start with section prefix.
     *
     * @param lineNumber a int.
     * @param line a {@link java.lang.String} object.
     * @param errorList a {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList} object.
     * @throws uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException if any.
     */
    protected void parse(int lineNumber, String line, MZTabErrorList errorList) throws MZTabException {
        this.lineNumber = lineNumber;
        this.line = line;
        this.errorList = errorList == null ? new MZTabErrorList() : errorList;

        // one cell per tab, empty cells included: a run of tabs is not one
        // separator (#250)
        this.rawItems = line.split(String.valueOf(TAB), -1);
        this.items = new String[rawItems.length];
        for (int i = 0; i < rawItems.length; i++) {
            items[i] = rawItems[i].trim();
        }

        section = Section.findSection(items[0]);

        if (section == null) {
            MZTabError error = new MZTabError(FormatErrorType.LinePrefix, lineNumber, items[0]);
            this.errorList.add(error);
        }
    }

    /**
     * The section of the line being parsed. Null only when the line prefix is
     * not one of mzTab-M, which the file parser reports before dispatching
     * the line to a line parser; the subclass logic that runs after a
     * successful dispatch states the invariant with this method.
     *
     * @return the section, never null on the dispatched paths.
     */
    protected Section requireSection() {
        return java.util.Objects.requireNonNull(section,
            "the line prefix was validated before the line parser was dispatched");
    }

    /**
     * Passes a possibly null value through to a callee whose parameter is not
     * annotated {@code @Nullable} although it accepts null by design: the
     * {@link MZTabParserContext} add* methods store a null for a missing
     * value (e.g. an invalid URI reported by the caller, the "no database"
     * prefix), and the model add*Item methods store a null element for a
     * missing value at its position (#381). Those parameters are outside the
     * editable file set, so the pass-through carries the suppression (#292).
     *
     * @param value the value, may be null.
     * @return the value, unchanged.
     */
    @SuppressWarnings("NullAway")
    protected static <T> T passNullable(@jakarta.annotation.Nullable T value) {
        return value;
    }

    /**
     * Removes the empty cells after the first {@code width} cells, e.g. from
     * padding all lines of a file to the same width, and reports them once
     * per section (#250). Cells after the width that are not empty are kept,
     * so that the caller reports the line as too long.
     *
     * @param width the number of cells of the line, its prefix included.
     */
    protected void removeTrailingEmptyCells(int width) {
        if (items.length <= width) {
            return;
        }
        for (int i = width; i < items.length; i++) {
            if (!items[i].isEmpty()) {
                return;
            }
        }
        int removed = items.length - width;
        items = java.util.Arrays.copyOf(items, width);
        rawItems = java.util.Arrays.copyOf(rawItems, width);
        Section table = section == null || section.isMetadata() ? section
            : Section.toDataSection(section);
        if (table != null && context.firstTrailingEmptyCells(table)) {
            this.errorList.add(new MZTabError(FormatErrorType.TrailingEmptyCells,
                lineNumber, "" + removed, table.getName()));
        }
    }

    /**
     * Labels whose accessions have another prefix by convention: the
     * specification's examples write databases as [MIRIAM, MIR:00100079, HMDB, ].
     */
    private static final java.util.Map<String, String> ACCESSION_PREFIXES_OF_LABELS =
        java.util.Map.of("MIRIAM", "MIR");

    /**
     * Warns about the accession of a CV parameter (#250): without the prefix
     * of its CV (Warn-1035), or with a prefix other than its cv label
     * (Warn-1039). Some vocabularies import terms of others, so the latter
     * stays a warning.
     *
     * @param field the column or metadata label of the parameter.
     * @param param the parameter, may be null.
     * @return the error, if any, for the caller to add.
     */
    protected static java.util.Optional<MZTabError> checkParameterAccession(
        int lineNumber, String field,
        @jakarta.annotation.Nullable org.lifstools.mztab2.model.Parameter param) {
        if (param == null || param.getCvAccession() == null
            || param.getCvAccession().isEmpty()) {
            return java.util.Optional.empty();
        }
        String accession = param.getCvAccession();
        int colon = accession.indexOf(':');
        if (colon < 0) {
            return java.util.Optional.of(new MZTabError(
                FormatErrorType.ParamAccessionNotNamespaced, lineNumber, field,
                accession, new org.lifstools.mztab2.io.serialization.ParameterConverter().
                    convert(param)));
        }
        String prefix = accession.substring(0, colon);
        String label = param.getCvLabel();
        if (label != null && !label.isEmpty() && !label.equalsIgnoreCase(prefix)
            && !prefix.equals(ACCESSION_PREFIXES_OF_LABELS.get(label))) {
            return java.util.Optional.of(new MZTabError(
                FormatErrorType.ParamCvLabelMismatch, lineNumber, field,
                param.getName(), label, accession, prefix));
        }
        return java.util.Optional.empty();
    }

    /**
     * The number of cells up to the last one that is not empty.
     *
     * @return the number of cells without the empty cells at the end.
     */
    protected int widthWithoutTrailingEmptyCells() {
        int width = items.length;
        while (width > 1 && items[width - 1].isEmpty()) {
            width--;
        }
        return width;
    }
}
