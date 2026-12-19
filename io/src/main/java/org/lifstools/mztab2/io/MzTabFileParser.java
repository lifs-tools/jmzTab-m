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
package org.lifstools.mztab2.io;

import org.lifstools.mztab2.model.ColumnParameterMapping;
import org.lifstools.mztab2.model.Comment;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.MzTabAccess;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import org.lifstools.mztab2.model.SmallMoleculeFeature;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import org.lifstools.mztab2.model.ValidationLocation;
import org.lifstools.mztab2.model.ValidationLocation.SectionEnum;
import org.lifstools.mztab2.io.validators.MzTabProfileValidator;
import org.lifstools.mztab2.io.validators.ReadFailures;
import java.io.*;
import java.net.URI;
import java.net.URL;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.zip.GZIPInputStream;
import uk.ac.ebi.pride.jmztab2.model.IMZTabColumn;
import uk.ac.ebi.pride.jmztab2.model.AbundanceColumn;
import uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory;
import static uk.ac.ebi.pride.jmztab2.model.MZTabConstants.NEW_LINE;
import static uk.ac.ebi.pride.jmztab2.model.MZTabConstants.REGEX_DEFAULT_RELIABILITY;
import static uk.ac.ebi.pride.jmztab2.model.MZTabConstants.TAB;
import uk.ac.ebi.pride.jmztab2.model.MZTabStringUtils;
import uk.ac.ebi.pride.jmztab2.model.Section;
import static uk.ac.ebi.pride.jmztab2.utils.MZTabProperties.*;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorOverflowException;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;
import uk.ac.ebi.pride.jmztab2.utils.parser.COMLineParser;
import uk.ac.ebi.pride.jmztab2.utils.parser.MTDLineParser;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;
import uk.ac.ebi.pride.jmztab2.utils.parser.PositionMapping;
import uk.ac.ebi.pride.jmztab2.utils.parser.SEHLineParser;
import uk.ac.ebi.pride.jmztab2.utils.parser.SFHLineParser;
import uk.ac.ebi.pride.jmztab2.utils.parser.SMELineParser;
import uk.ac.ebi.pride.jmztab2.utils.parser.SMFLineParser;
import uk.ac.ebi.pride.jmztab2.utils.parser.SMHLineParser;
import uk.ac.ebi.pride.jmztab2.utils.parser.SMLLineParser;

/**
 *
 * MZTabFileParser provides reading functionality of the mzTab file. During the
 * parsing process, minimal integrity checks are preformed.
 *
 * @author qingwei
 * @author nilshoffmann
 * 
 * @since 21/02/13
 *
 */
public class MzTabFileParser {

    private @jakarta.annotation.Nullable MzTab mzTabFile;
    private URI tabFile;

    // initialized eagerly so the field is never null; parse() reassigns it
    // with the requested level and maxErrorCount
    private MZTabErrorList errorList = new MZTabErrorList();
    private @jakarta.annotation.Nullable IntConsumer stageHook;
    private int linesRead;
    private List<MZTabError> inputMessages = List.of();

    /**
     * MS run identifier (MRI) as defined by the HUPO-PSI USI specification:
     * mzspec:&lt;collection&gt;:&lt;msRun&gt;, where msRun may contain a path and
     * a format suffix.
     */
    private static final Pattern MS_RUN_IDENTIFIER = Pattern.compile("^mzspec:[^:]+:.+$");
    private static final String BYTE_ORDER_MARK = "\uFEFF";
    private static final Logger LOGGER = LoggerFactory.getLogger(MzTabFileParser.class);
    /** Stage of {@link #stageHook}: after the lines, before the model is built. */
    static final int STAGE_AFTER_LINES = -1;
    /** Stage of {@link #stageHook}: before {@code refine()}. */
    static final int STAGE_REFINE = -2;
    /**
     * Messages about a missing property of an element: when the property's
     * key is not in the file, they are reported at the element's first line.
     */
    private static final Set<MZTabErrorType> ELEMENT_FALLBACK = Set.of(
        LogicalErrorType.NotDefineInMetadata);
    private static final Pattern INDEXED_ELEMENT = Pattern.compile("\\w+\\[\\d+\\]");
    private MZTabParserContext context = new MZTabParserContext();
    // where each parsed line belongs, for the locations of its errors
    private LineIndex lineIndex = new LineIndex();

    /**
     * Create a new {@code MZTabFileParser} for the given file.
     *
     * @param tabFile the MZTab file. The file SHOULD not be null and MUST exist
     * @throws java.lang.IllegalArgumentException if the provided argument in
     * invalid.
     */
    public MzTabFileParser(File tabFile) throws IllegalArgumentException {
        this(tabFile.toURI());
    }

    /**
     * Create a new {@code MZTabFileParser} for the given file URI.
     *
     * @param tabFileUri the MZTab file URI. The file SHOULD not be null and
     * MUST exist {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList}
     * return by
     * {@link org.lifstools.mztab2.io.MzTabFileParser#getErrorList()}
     * @throws java.lang.IllegalArgumentException if the provided argument in
     * invalid.
     */
    public MzTabFileParser(URI tabFileUri) throws IllegalArgumentException {
        if (tabFileUri == null) {
            throw new IllegalArgumentException(
                "MZTab file uri must not be null!");
        }
        if (("file".equals(tabFileUri.getScheme()) && !new File(tabFileUri).
            exists())) {
            throw new IllegalArgumentException("MZTab File URI " + tabFileUri.
                toASCIIString() + " does not exist!");
        }

        this.tabFile = tabFileUri;
    }

    /**
     * Messages about the input that the file was converted from, e.g. the
     * keys of mzTab-M JSON that were ignored
     * ({@link org.lifstools.mztab2.io.json.MzTabJsonReader}). Each parse
     * reports them first, with the same level filter and maximum as its own
     * messages, so they are printed, counted and returned with them.
     *
     * @param messages the messages, not null
     * @return this parser
     */
    public MzTabFileParser inputMessages(List<MZTabError> messages) {
        this.inputMessages = List.copyOf(messages);
        return this;
    }

    /**
     * Create a new {@code MZTabParserContext} and {@code MZTabErrorList} for
     * the given file URI. Parsing output and errors are written to the provided
     * {@link java.io.OutputStream}.
     *
     * @param out the output stream for parsing messages
     * @param level the minimum error level to report errors for
     * @param maxErrorCount the maximum number of errors to report in the
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList} return by
     * {@link org.lifstools.mztab2.io.MzTabFileParser#getErrorList()}
     * @return the error list
     * @throws java.io.IOException if any io related errors occur.
     */
    public MZTabErrorList parse(OutputStream out, MZTabErrorType.Level level,
        int maxErrorCount) throws IOException {
        long start = System.nanoTime();
        MZTabException stopped = null;
        MZTabError stoppedBy = null;
        LOGGER.debug("Parsing {} ({} bytes)", tabFile, sizeOf(tabFile));
        try {
            context = new MZTabParserContext();
            errorList = new MZTabErrorList(level, maxErrorCount);
            lineIndex = new LineIndex();
            try {
                errorList.addAll(inputMessages);
                // check() reports a failure in its line loop at that line
                check();
                stage(STAGE_REFINE);
                timed("refine", () -> refine());
            } catch (MZTabErrorOverflowException e) {
                throw e;
            } catch (RuntimeException e) {
                throw failure(e, -1, Locations.section(SectionEnum.MTD));
            }
        } catch (MZTabException e) {
            // the error is printed with the error list below, after its line
            // is resolved; the stack trace is logged then, once (--verbose)
            stopped = e;
            stoppedBy = reportableError(e, -1);
            errorList.addFatal(stoppedBy);
        } catch (MZTabErrorOverflowException e) {
            printStackTrace(e, out);
            if(e.getMessage() != null) {
                out.write(e.getMessage().getBytes());
            } else {
                out.write(("Error Overflow exception did not contain a message!" + NEW_LINE).getBytes());
            }
        } finally {
            resolveLinesFromLocations();
            attachLineLocations();
        }
        if (stopped != null && stoppedBy != null && LOGGER.isDebugEnabled()) {
            // a failure of the parser: the trace of the exception it wraps
            Throwable trace = stoppedBy.getType() == LogicalErrorType.ParserFailure
                && stopped.getCause() != null ? stopped.getCause() : stopped;
            LOGGER.debug("Parsing stopped: {}", stoppedBy.describe().strip(), trace);
        }
        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Parsed {} lines in {} ms: {} SML, {} SMF, {} SME rows; {} messages, {} of them errors",
                linesRead, millisSince(start), lineIndex.rowCount(SectionEnum.SML),
                lineIndex.rowCount(SectionEnum.SMF), lineIndex.rowCount(SectionEnum.SME),
                errorList.size(), errorList.getErrorList().stream().filter(e -> e.getType().
                    getLevel() == MZTabErrorType.Level.Error).count());
        }

        errorList.print(out);
        if (mzTabFile != null && errorList.isEmpty()) {
            out.write(
                ("No structural or logical errors in " + tabFile + " file!" + NEW_LINE).
                    getBytes());
        }
        return errorList;
    }

    /**
     * The error to report for an exception that stopped the parser: its own
     * error or, for an exception made from a message only, the message as
     * {@link FormatErrorType#LineNotParsed} at the given line. The error list
     * does not take a null error.
     *
     * @param e the exception that stopped the parser
     * @param lineNumber the line the parser stopped at, or -1 if not known
     * @return the error to report, never null
     */
    static MZTabError reportableError(MZTabException e, int lineNumber) {
        if (e.getError() != null) {
            return e.getError();
        }
        return new MZTabError(FormatErrorType.LineNotParsed, lineNumber,
            String.valueOf(e.getMessage()));
    }

    /**
     * Error-2089 for an unexpected exception of the parser: the exception's
     * class, its message and the first stack frame in jmzTab-m.
     *
     * @param e the exception
     * @param lineNumber the line the parser was at, or -1
     * @return the error
     */
    static MZTabError parserFailure(RuntimeException e, int lineNumber) {
        String frame = "unknown";
        for (StackTraceElement element : e.getStackTrace()) {
            String className = element.getClassName();
            if (className.startsWith("org.lifstools.")
                || className.startsWith("uk.ac.ebi.pride.jmztab2.")) {
                frame = className.substring(className.lastIndexOf('.') + 1)
                    + "." + element.getMethodName() + ":" + element.getLineNumber();
                break;
            }
        }
        String message = e.getMessage() == null || e.getMessage().isBlank()
            ? "no message" : e.getMessage();
        return new MZTabError(LogicalErrorType.ParserFailure, lineNumber,
            e.getClass().getSimpleName(), message, frame);
    }

    private MZTabException failure(RuntimeException e, int lineNumber,
        @jakarta.annotation.Nullable ValidationLocation location) {
        return new MZTabException(parserFailure(e, lineNumber).location(location), e);
    }

    /** A step after the lines, which may stop the parser. */
    @FunctionalInterface
    private interface Step {

        void run() throws MZTabException;
    }

    private void timed(String name, Step step) throws MZTabException {
        long start = System.nanoTime();
        int before = errorList.size();
        step.run();
        LOGGER.debug("{}: {} messages, {} ms", name, errorList.size() - before,
            millisSince(start));
    }

    private static long millisSince(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }

    private static long sizeOf(URI uri) {
        return uri != null && "file".equals(uri.getScheme()) ? new File(uri).length() : -1;
    }

    private void logSectionEnd(@jakarta.annotation.Nullable Section section, int first, int last) {
        if (section != null && LOGGER.isDebugEnabled()) {
            SectionEnum key = SectionEnum.valueOf(section.getPrefix());
            LOGGER.debug("Section {} ends at line {}: lines {}-{}, {} rows", section.getPrefix(),
                last, first, last, lineIndex.rowCount(key));
        }
    }

    private void logHeader(Section section, int lineNumber, MZTabColumnFactory factory) {
        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Header {} at line {}: {} columns, {} optional", section.getPrefix(),
                lineNumber, factory.getColumnMapping().size(),
                factory.getOptionalColumnMapping().size());
        }
    }

    /** For tests: called with each line, then the stages after the lines. */
    void stageHook(IntConsumer hook) {
        this.stageHook = hook;
    }

    private void stage(int stage) {
        if (stageHook != null) {
            stageHook.accept(stage);
        }
    }

    private static void printStackTrace(Exception e, OutputStream out) {
        PrintStream ps = new PrintStream(out);
        e.printStackTrace(ps);
        ps.flush();
    }

    /**
     * Create a new {@code MZTabParserContext} and {@code MZTabErrorList} for
     * the given file URI. Parsing output and errors are written to the provided
     * {@link java.io.OutputStream}. Reports up to
     * {@link uk.ac.ebi.pride.jmztab2.utils.MZTabProperties#MAX_ERROR_COUNT}
     * errors.
     *
     * @param out the output stream for parsing messages
     * @param level the minimum error level to report errors for
     * @return the error list
     * @throws java.io.IOException if any io related errors occur.
     */
    public MZTabErrorList parse(OutputStream out, MZTabErrorType.Level level) throws IOException {
        return parse(out, level, MAX_ERROR_COUNT);
    }

    /**
     * Create a new {@code MZTabParserContext} and {@code MZTabErrorList} for
     * the given file URI. Parsing output and errors are written to the provided
     * {@link java.io.OutputStream}. Reports up to
     * {@link uk.ac.ebi.pride.jmztab2.utils.MZTabProperties#MAX_ERROR_COUNT}
     * errors on level
     * {@link uk.ac.ebi.pride.jmztab2.utils.MZTabProperties#LEVEL}.
     *
     * @param out the output stream for parsing messages
     * @return the error list
     * @throws java.io.IOException if any io related errors occur.
     */
    public MZTabErrorList parse(OutputStream out) throws IOException {
        return parse(out, LEVEL, MAX_ERROR_COUNT);
    }

    /**
     * <p>
     * Getter for the field <code>errorList</code>.</p>
     *
     * @return a {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList}
     * object.
     */
    public MZTabErrorList getErrorList() {
        return errorList;
    }

    /**
     * mzTab-M 2.1 versions, 2.1.x-M, for which the mzTab-version line must be
     * the first metadata line (#327).
     */
    private static final Pattern VERSION_2_1 = Pattern.compile("2\\.1\\.\\d+-M");

    private static boolean isMzTabVersionLine(String line) {
        String[] items = line.split("\\s*" + TAB + "\\s*"); // nosemgrep: mztab-tab-split-unsafe classification only, never cell values
        return items.length > 1 && "mzTab-version".equals(items[1].trim());
    }

    private static boolean declares21(String line) {
        String[] items = line.split("\\s*" + TAB + "\\s*"); // nosemgrep: mztab-tab-split-unsafe classification only, never cell values
        return items.length > 2 && VERSION_2_1.matcher(items[2].trim()).matches();
    }

    /**
     * The section of a line, or null if its prefix is not one of mzTab-M:
     * the protein, peptide and PSM sections of mzTab 1.0 are reported like
     * any other unknown prefix.
     */
    private @jakarta.annotation.Nullable Section getSection(String line) {
        String[] items = line.split("\\s*" + TAB + "\\s*"); // nosemgrep: mztab-tab-split-unsafe classification only, never cell values
        Section section = Section.findSection(items[0].trim());
        if (section == null) {
            return null;
        }
        return switch (section) {
            case Protein_Header, Protein, Peptide_Header, Peptide, PSM_Header, PSM -> null;
            default -> section;
        };
    }

    /**
     * Records the location of a line: the section, plus the metadata key for
     * MTD lines and the 0-based row index within its table for SML, SMF and
     * SME lines. Lines outside the mzTab-M sections get section FILE.
     *
     * @param section the line's section, may be null
     */
    private void recordLine(int lineNumber, @jakarta.annotation.Nullable Section section, String line) {
        SectionEnum sectionEnum = section == null ? null : Locations.sectionOf(
            section.getPrefix());
        if (sectionEnum == null) {
            lineIndex.record(lineNumber, SectionEnum.FILE);
            return;
        }
        switch (sectionEnum) {
            case MTD:
                String[] items = line.split("\\s*" + TAB + "\\s*"); // nosemgrep: mztab-tab-split-unsafe classification only, never cell values
                if (items.length > 1 && !items[1].trim().isEmpty()) {
                    lineIndex.recordMetadataKey(lineNumber, items[1].trim());
                } else {
                    lineIndex.record(lineNumber, SectionEnum.MTD);
                }
                break;
            case SML:
            case SMF:
            case SME:
                lineIndex.recordRow(lineNumber, sectionEnum);
                break;
            default:
                lineIndex.record(lineNumber, sectionEnum);
        }
    }

    /**
     * The line of a location in the file parsed last: the first line of a
     * metadata key, the line of a table row, or the line of a header. A
     * location of a whole metadata section or group has no line.
     *
     * @param location a location, may be null
     * @return the line, counted from 1, or empty if the location has no line
     * or nothing was parsed
     */
    public OptionalInt lineOf(ValidationLocation location) {
        if (location == null || lineIndex == null) {
            return OptionalInt.empty();
        }
        if (location.getMetadataKey() != null) {
            return lineIndex.lineOfKey(location.getMetadataKey());
        }
        SectionEnum section = location.getSection();
        if (section == null) {
            return OptionalInt.empty();
        }
        switch (section) {
            case SML:
            case SMF:
            case SME:
                return location.getRowIndex() == null ? OptionalInt.empty()
                    : lineIndex.lineOfRow(section, location.getRowIndex());
            case SMH:
            case SFH:
            case SEH:
                return lineIndex.lineOfSection(section);
            default:
                return OptionalInt.empty();
        }
    }

    /**
     * Gives messages made without a line (by the validators that run on the
     * model) the line of their location. A message about a missing property
     * of an element that is in the file (e.g. assay[1]-ms_run_ref) gets the
     * element's first line; other messages without such a line keep -1 and
     * are printed with their location.
     */
    private void resolveLinesFromLocations() {
        if (errorList == null || lineIndex == null) {
            return;
        }
        for (MZTabError error : errorList.getErrorList()) {
            if (error.getLineNumber() > 0 || error.getLocation() == null) {
                continue;
            }
            OptionalInt line = lineOf(error.getLocation());
            if (line.isEmpty() && ELEMENT_FALLBACK.contains(error.getType())
                && !error.getValues().isEmpty()) {
                // the value is the key, maybe followed by a tab and the reference
                String value = error.getValues().get(0);
                int tab = value.indexOf('\t');
                line = lineIndex.lineOfKey(tab < 0 ? value : value.substring(0, tab));
                Matcher element = INDEXED_ELEMENT.matcher(value);
                if (line.isEmpty() && element.lookingAt()) {
                    line = lineIndex.lineOfElement(element.group());
                }
            }
            line.ifPresent(error::lineNumber);
        }
    }

    /**
     * Gives each error that names a parsed line and has no location yet a new
     * location for that line, with the error's column where the line is a
     * table header or data row.
     */
    private void attachLineLocations() {
        if (errorList == null || lineIndex == null) {
            return;
        }
        for (MZTabError error : errorList.getErrorList()) {
            if (error.getLocation() != null || error.getLineNumber() <= 0) {
                continue;
            }
            ValidationLocation location = lineIndex.locationOf(error.
                getLineNumber(), error.getColumn());
            if (location != null) {
                error.location(location);
            }
        }
    }

    /**
     * Compact per-line record of where each parsed line belongs: its section
     * and, for table rows, the row index, in arrays indexed by line number; the
     * key only for MTD lines. Locations are built on demand, only for lines
     * that have errors, so large tables do not cost an object per line.
     */
    private static final class LineIndex {

        private static final SectionEnum[] SECTIONS = SectionEnum.values();
        private static final int INITIAL_CAPACITY = 1024;

        // SectionEnum ordinal + 1 per line; 0 = line not recorded
        private byte[] sections = new byte[INITIAL_CAPACITY];
        // 0-based row index per SML/SMF/SME line
        private int[] rowIndices = new int[INITIAL_CAPACITY];
        private final Map<Integer, String> metadataKeys = new HashMap<>();
        // first line of each metadata key
        private final Map<String, Integer> keyLines = new HashMap<>();
        private final int[] rowCounts = new int[SECTIONS.length];
        // first line per section; 0 = section not in the file
        private final int[] sectionLines = new int[SECTIONS.length];

        void record(int lineNumber, SectionEnum section) {
            ensureCapacity(lineNumber);
            sections[lineNumber] = (byte) (section.ordinal() + 1);
            if (sectionLines[section.ordinal()] == 0) {
                sectionLines[section.ordinal()] = lineNumber;
            }
        }

        void recordRow(int lineNumber, SectionEnum section) {
            record(lineNumber, section);
            rowIndices[lineNumber] = rowCounts[section.ordinal()]++;
        }

        void recordMetadataKey(int lineNumber, String key) {
            record(lineNumber, SectionEnum.MTD);
            metadataKeys.put(lineNumber, key);
            keyLines.putIfAbsent(key, lineNumber);
        }

        OptionalInt lineOfKey(String key) {
            Integer line = keyLines.get(key);
            return line == null ? OptionalInt.empty() : OptionalInt.of(line);
        }

        /** The first line of an indexed element, e.g. assay[1]. */
        OptionalInt lineOfElement(String element) {
            String prefix = element + "-";
            return keyLines.entrySet().stream()
                .filter(e -> e.getKey().equals(element) || e.getKey().startsWith(prefix))
                .mapToInt(Map.Entry::getValue).min();
        }

        /** The metadata key of a line, or null if it is no metadata line. */
        @jakarta.annotation.Nullable String metadataKeyAt(int lineNumber) {
            return metadataKeys.get(lineNumber);
        }

        /** The line of the header of the table of a row, if the line is a row. */
        OptionalInt headerLineOf(int lineNumber) {
            if (lineNumber >= sections.length || sections[lineNumber] == 0) {
                return OptionalInt.empty();
            }
            switch (SECTIONS[sections[lineNumber] - 1]) {
                case SML:
                    return lineOfSection(SectionEnum.SMH);
                case SMF:
                    return lineOfSection(SectionEnum.SFH);
                case SME:
                    return lineOfSection(SectionEnum.SEH);
                default:
                    return OptionalInt.empty();
            }
        }

        int rowCount(SectionEnum section) {
            return rowCounts[section.ordinal()];
        }

        OptionalInt lineOfSection(SectionEnum section) {
            int line = sectionLines[section.ordinal()];
            return line == 0 ? OptionalInt.empty() : OptionalInt.of(line);
        }

        /** The line of a table row, from its 0-based index. */
        OptionalInt lineOfRow(SectionEnum section, int rowIndex) {
            int first = sectionLines[section.ordinal()];
            if (first == 0 || rowIndex < 0 || rowIndex >= rowCounts[section.ordinal()]) {
                return OptionalInt.empty();
            }
            byte code = (byte) (section.ordinal() + 1);
            for (int line = first; line < sections.length; line++) {
                if (sections[line] == code && rowIndices[line] == rowIndex) {
                    return OptionalInt.of(line);
                }
            }
            return OptionalInt.empty();
        }

        /**
         * @return a new location for the line, or null if the line was not
         * recorded
         */
        @jakarta.annotation.Nullable ValidationLocation locationOf(int lineNumber,
            @jakarta.annotation.Nullable String column) {
            if (lineNumber >= sections.length || sections[lineNumber] == 0) {
                return null;
            }
            SectionEnum section = SECTIONS[sections[lineNumber] - 1];
            switch (section) {
                case SMH:
                case SFH:
                case SEH:
                    return column == null ? Locations.section(section) : Locations.
                        headerColumn(section, column);
                case SML:
                case SMF:
                case SME:
                    return Locations.tableCell(section, rowIndices[lineNumber],
                        column);
                case MTD:
                    String key = metadataKeys.get(lineNumber);
                    return key == null ? Locations.section(section) : Locations.
                        metadataKey(key);
                default:
                    return Locations.section(section);
            }
        }

        private void ensureCapacity(int lineNumber) {
            if (lineNumber >= sections.length) {
                int capacity = Math.max(sections.length * 2, lineNumber + 1);
                sections = Arrays.copyOf(sections, capacity);
                rowIndices = Arrays.copyOf(rowIndices, capacity);
            }
        }
    }

    private BufferedReader readFile(URI tabFile) throws IOException {
        BufferedReader reader;

        InputStream is;
        File file = new File(tabFile);
        if (file.isFile()) {
            is = new FileInputStream(file);
        } else {
            URL tabFileUrl = tabFile.toURL();
            is = tabFileUrl.openStream();
        }
        if (tabFile.getPath().
            endsWith(".gz")) {
            reader = new BufferedReader(new InputStreamReader(
                new GZIPInputStream(is), ENCODE));
        } else {
            reader = new BufferedReader(new InputStreamReader(
                is, ENCODE));
        }

        return reader;
    }

    private String subString(String source) {
        int length = 20;

        if (length >= source.length()) {
            return source;
        } else {
            return source.substring(0, length - 1) + "...";
        }
    }

    /**
     * refine all MZTabFile consistency correct.
     */
    private void refine() throws MZTabException, MZTabErrorOverflowException {
        if (mzTabFile == null) {
            return;
        }

        Metadata metadata = mzTabFile.getMetadata();

        // If ms_run[1-n]-hash is present, ms_run[1-n]-hash_method SHOULD also
        // be present: a warning, which keeps the model (#402)
        for (MsRun msRun : metadata.getMsRun()) {
            if (msRun.getHash() != null && msRun.getHashMethod() == null) {
                errorList.add(new MZTabError(
                    LogicalErrorType.MsRunHashMethodNotDefined, -1, msRun.
                        getId().
                        toString()).location(Locations.metadataKey(
                            "ms_run[" + msRun.getId() + "]-hash")));
            }
            //ms_run[1-n]-usi_identifier SHOULD be an MS run identifier: mzspec:<collection>:<msRun>
            if (msRun.getUsiIdentifier() != null && !MS_RUN_IDENTIFIER.matcher(
                msRun.getUsiIdentifier()).matches()) {
                errorList.add(new MZTabError(
                    LogicalErrorType.MsRunUsiIdentifierInvalid, -1, msRun.
                        getId().
                        toString(), msRun.getUsiIdentifier()).location(
                        Locations.metadataKey("ms_run[" + msRun.getId()
                            + "]-usi_identifier")));
            }
        }
    }

    /**
     * Query {@link MZTabErrorList} to check exist errors or not.
     *
     * @throws java.io.IOException
     * @throws uk.ac.ebi.pride.jmztab.utils.errors.MZTabException during parsing
     * of metadata,
     * protein/peptide/small_molecule/small_molecule_feature/small_molecule_evidence
     * header lines, if there exist any errors.
     * @throws uk.ac.ebi.pride.jmztab.utils.errors.MZTabErrorOverflowException
     * when too many errors are detected, as defined by the MzTabAccess.Properties
     * file mztab.max_error_count parameter.
     */
    private void check() throws IOException, MZTabException, MZTabErrorOverflowException {
        COMLineParser comParser = new COMLineParser(context);
        MTDLineParser mtdParser = new MTDLineParser(context);
        SMHLineParser smhParser = null;
        SMLLineParser smlParser = null;
        SFHLineParser sfhParser = null;
        SMFLineParser smfParser = null;
        SEHLineParser sehParser = null;
        SMELineParser smeParser = null;

        SortedMap<Integer, Comment> commentMap = new TreeMap<>();
        SortedMap<Integer, SmallMoleculeSummary> smallMoleculeSummaryMap = new TreeMap<>();
        SortedMap<Integer, SmallMoleculeFeature> smallMoleculeFeatureMap = new TreeMap<>();
        SortedMap<Integer, SmallMoleculeEvidence> smallMoleculeEvidenceMap = new TreeMap<>();
        // the line of the first row with each SML_ID, SMF_ID and SME_ID (#413)
        Map<Integer, Integer> smlIdLines = new HashMap<>();
        Map<Integer, Integer> smfIdLines = new HashMap<>();
        Map<Integer, Integer> smeIdLines = new HashMap<>();

        PositionMapping smlPositionMapping = null;
        PositionMapping smfPositionMapping = null;
        PositionMapping smePositionMapping = null;

        String line;
        int highWaterMark = 1;
        Section lastSection = null;
        int lastSectionStart = 0;
        int lastSectionLine = 0;
        int lineNumber = 0;
        // mzTab-M 2.1: only comment and empty lines may precede the
        // mzTab-version line (#327)
        boolean versionLineSeen = false;
        boolean otherLineSeen = false;
        Section section;
        try (BufferedReader reader = readFile(tabFile)) {
            while ((line = reader.readLine()) != null) {
                try {
                    lineNumber++;
                    linesRead = lineNumber;
                    // a UTF-8 byte order mark is not part of the first line
                    if (lineNumber == 1 && line.startsWith(BYTE_ORDER_MARK)) {
                        line = line.substring(BYTE_ORDER_MARK.length());
                    }

                    if (MZTabStringUtils.isEmpty(line)) {
                        continue;
                    }
                    stage(lineNumber);

                    if (line.startsWith(Section.Comment.getPrefix())) {
                        lineIndex.record(lineNumber, SectionEnum.COM);
                        comParser.parse(lineNumber, line, errorList);
                        commentMap.put(lineNumber, comParser.getComment());
                        continue;
                    }

                    section = getSection(line);
                    // record before any check or line parser can report on this line
                    recordLine(lineNumber, section, line);
                    if (section == null) {
                        MZTabError sectionNullError = new MZTabError(
                            FormatErrorType.LinePrefix, lineNumber,
                            subString(line));
                        throw new MZTabException(sectionNullError);
                    }
                    // before the line order check, which stops at a version
                    // line that follows a table line
                    if (!versionLineSeen && section == Section.Metadata
                        && isMzTabVersionLine(line)) {
                        versionLineSeen = true;
                        if (otherLineSeen && declares21(line)) {
                            errorList.add(new MZTabError(
                                LogicalErrorType.MzTabVersionNotFirst,
                                lineNumber));
                        }
                    }
                    otherLineSeen = true;
                    if (section.getLevel() < highWaterMark) {
                        Section currentSection = Objects.requireNonNull(
                            Section.findSection(highWaterMark),
                            "highWaterMark is a known section level");
                        MZTabError sectionLineOrderError = new MZTabError(
                            LogicalErrorType.LineOrder, lineNumber,
                            currentSection.getName(), section.getName());
                        throw new MZTabException(sectionLineOrderError);
                    }

                    if (section != lastSection) {
                        logSectionEnd(lastSection, lastSectionStart, lastSectionLine);
                        LOGGER.debug("Section {} starts at line {}", section.getPrefix(), lineNumber);
                        lastSection = section;
                        lastSectionStart = lineNumber;
                    }
                    lastSectionLine = lineNumber;
                    highWaterMark = section.getLevel();

                    switch (highWaterMark) {
                        case 1:
                            // metadata section.
                            mtdParser.parse(lineNumber, line, errorList);
                            break;
                        case 8:
                            if (smhParser != null) {
                                MZTabError error = new MZTabError(
                                    LogicalErrorType.HeaderLine,
                                    lineNumber, subString(line));
                                // header line only display once!
                                throw new MZTabException(error);
                            }

                            // small molecule header section
                            smhParser = new SMHLineParser(context, mtdParser.
                                getMetadata());
                            smhParser.parse(lineNumber, line, errorList);
                            logHeader(Section.Small_Molecule_Header, lineNumber, smhParser.getFactory());
                            smlPositionMapping = new PositionMapping(smhParser.
                                getFactory(), line);

                            // tell system to continue check small molecule data line.
                            highWaterMark = 9;
                            break;
                        case 9:
                            if (smhParser == null) {
                                // header line should be check first.
                                throw new MZTabException(new MZTabError(
                                    LogicalErrorType.NoHeaderLine,
                                    lineNumber, subString(line)));
                            }

                            if (smlParser == null) {
                                smlParser = new SMLLineParser(context,
                                    smhParser.
                                        getFactory(),
                                    Objects.requireNonNull(smlPositionMapping,
                                        "SML position mapping is created with the header parser (case 8)"),
                                    mtdParser.getMetadata(),
                                    errorList);
                            }
                            smlParser.parse(lineNumber, line, errorList);
                            smallMoleculeSummaryMap.put(lineNumber, smlParser.
                                getRecord());
                            checkUniqueRowId(smlIdLines, smlParser.getRecord().
                                getSmlId(), lineNumber, "SML_ID");

                            break;
                        case 10:
                            if (sfhParser != null) {
                                // header line only display once!
                                throw new MZTabException(new MZTabError(
                                    LogicalErrorType.HeaderLine,
                                    lineNumber, subString(line)));
                            }

                            // small molecule header section
                            sfhParser = new SFHLineParser(context, mtdParser.
                                getMetadata());
                            sfhParser.parse(lineNumber, line, errorList);
                            logHeader(Section.Small_Molecule_Feature_Header, lineNumber, sfhParser.getFactory());
                            smfPositionMapping = new PositionMapping(sfhParser.
                                getFactory(), line);

                            // tell system to continue check small molecule data line.
                            highWaterMark = 11;
                            break;
                        case 11:
                            if (sfhParser == null) {
                                // header line should be check first.
                                throw new MZTabException(new MZTabError(
                                    LogicalErrorType.NoHeaderLine,
                                    lineNumber, subString(line)));
                            }

                            if (smfParser == null) {
                                smfParser = new SMFLineParser(context,
                                    sfhParser.
                                        getFactory(),
                                    Objects.requireNonNull(smfPositionMapping,
                                        "SMF position mapping is created with the header parser (case 10)"),
                                    mtdParser.getMetadata(),
                                    errorList);
                            }
                            smfParser.parse(lineNumber, line, errorList);
                            smallMoleculeFeatureMap.put(lineNumber, smfParser.
                                getRecord());
                            checkUniqueRowId(smfIdLines, smfParser.getRecord().
                                getSmfId(), lineNumber, "SMF_ID");

                            break;
                        case 12:
                            if (sehParser != null) {
                                // header line only display once!
                                throw new MZTabException(new MZTabError(
                                    LogicalErrorType.HeaderLine,
                                    lineNumber, subString(line)));
                            }

                            // small molecule header section
                            sehParser = new SEHLineParser(context, mtdParser.
                                getMetadata());
                            sehParser.parse(lineNumber, line, errorList);
                            logHeader(Section.Small_Molecule_Evidence_Header, lineNumber, sehParser.getFactory());
                            smePositionMapping = new PositionMapping(sehParser.
                                getFactory(), line);

                            // tell system to continue check small molecule data line.
                            highWaterMark = 13;
                            break;
                        case 13:
                            if (sehParser == null) {
                                // header line should be check first.
                                throw new MZTabException(new MZTabError(
                                    LogicalErrorType.NoHeaderLine,
                                    lineNumber, subString(line)));
                            }

                            if (smeParser == null) {
                                smeParser = new SMELineParser(context,
                                    sehParser.
                                        getFactory(),
                                    Objects.requireNonNull(smePositionMapping,
                                        "SME position mapping is created with the header parser (case 12)"),
                                    mtdParser.getMetadata(),
                                    errorList);
                            }
                            smeParser.parse(lineNumber, line, errorList);
                            smallMoleculeEvidenceMap.put(lineNumber, smeParser.
                                getRecord());
                            checkUniqueRowId(smeIdLines, smeParser.getRecord().
                                getSmeId(), lineNumber, "SME_ID");

                            break;
                        default:
                            throw new IllegalArgumentException(
                                "Unknown section level " + highWaterMark);
                    }
                } catch (MZTabErrorOverflowException e) {
                    throw e;
                } catch (RuntimeException e) {
                    throw failure(e, lineNumber, lineIndex.locationOf(
                        lineNumber, null));
                } catch (MZTabException e) {
                    if (e.getError() == null) {
                        // made from a message only: report it at this line
                        throw new MZTabException(reportableError(e,
                            lineNumber), e);
                    }
                    throw e;
                }
            }

        }

        linesRead = lineNumber;
        logSectionEnd(lastSection, lastSectionStart, lastSectionLine);
        stage(STAGE_AFTER_LINES);
        timed("refineNormalMetadata", () -> mtdParser.refineNormalMetadata());

        // Warnings and infos do not prevent the model; with isEmpty() a file
        // got a model at level Error but none at level Info. Errors of the
        // checks below do not prevent it either.
        boolean readable = !errorList.hasErrors();
        Metadata metadata = mtdParser.getMetadata();
        // The checks below run on whatever rows were read, also after errors
        // (#420). A value that could not be read is skipped, so that an error
        // does not cause follow-up messages.
        ReadFailures failures = readFailures();
        if (smlParser != null) {
            checkReliability(metadata, smallMoleculeSummaryMap, failures);
            // invariant: the header parser is created before its data parser
            // (check(), case 8 before case 9), so it is non-null here
            checkColunitMapping(Objects.requireNonNull(smhParser,
                "SMH header parser exists when the SML data parser does").
                getFactory(), Optional.ofNullable(
                metadata.getColunitSmallMolecule()),
                Metadata.JSON_PROPERTY_COLUNIT_SMALL_MOLECULE,
                MzTabAccess.Properties.smallMoleculeSummary);
        }
        if (smfParser != null) {
            checkColunitMapping(Objects.requireNonNull(sfhParser,
                "SFH header parser exists when the SMF data parser does").
                getFactory(), Optional.ofNullable(
                metadata.getColunitSmallMoleculeFeature()),
                Metadata.JSON_PROPERTY_COLUNIT_SMALL_MOLECULE_FEATURE,
                MzTabAccess.Properties.smallMoleculeFeature);
        }
        if (smeParser != null) {
            checkColunitMapping(Objects.requireNonNull(sehParser,
                "SEH header parser exists when the SME data parser does").
                getFactory(), Optional.ofNullable(
                metadata.getColunitSmallMoleculeEvidence()),
                Metadata.JSON_PROPERTY_COLUNIT_SMALL_MOLECULE_EVIDENCE,
                MzTabAccess.Properties.smallMoleculeEvidence);
        }
        //check ID refs, starting at SML level
        if (smlParser != null && smfParser != null) {
            checkIdRefs(smallMoleculeSummaryMap, SmallMoleculeSummary::getSmfIdRefs,
                SmallMoleculeSummary::getSmlId, SMF_ID_REFS,
                SmallMoleculeSummary.JSON_PROPERTY_SMF_ID_REFS,
                MzTabAccess.Properties.smallMoleculeSummary,
                smallMoleculeFeatureMap, SmallMoleculeFeature::getSmfId, SMF_ID,
                MzTabAccess.Properties.smallMoleculeFeature, failures);
        }
        // also without an SML section, e.g. in the profile M+F+E (#382)
        if (smfParser != null && smeParser != null) {
            checkIdRefs(smallMoleculeFeatureMap, SmallMoleculeFeature::getSmeIdRefs,
                SmallMoleculeFeature::getSmfId, SME_ID_REFS,
                SmallMoleculeFeature.JSON_PROPERTY_SME_ID_REFS,
                MzTabAccess.Properties.smallMoleculeFeature,
                smallMoleculeEvidenceMap, SmallMoleculeEvidence::getSmeId, SME_ID,
                MzTabAccess.Properties.smallMoleculeEvidence, failures);
        }
        // Determine/verify the mzTab-profile and enforce the profile-driven
        // table presence, cross-reference and conditional-field rules.
        long profileStart = System.nanoTime();
        List<MZTabError> profileErrors = new MzTabProfileValidator().
            validateProfile(metadata,
                smallMoleculeSummaryMap, smallMoleculeFeatureMap,
                smallMoleculeEvidenceMap, failures);
        for (MZTabError profileError : profileErrors) {
            errorList.add(profileError);
        }
        LOGGER.debug("profile validation: {} messages, {} ms",
            profileErrors.size(), millisSince(profileStart));

        if (readable) {
            mzTabFile = new MzTab();
            mzTabFile.metadata(metadata);
            for (Integer id : commentMap.keySet()) {
                mzTabFile.addCommentItem(commentMap.get(id));
            }
            if (smlParser != null) {
                for (Integer id : smallMoleculeSummaryMap.keySet()) {
                    mzTabFile.addSmallMoleculeSummaryItem(
                        smallMoleculeSummaryMap.get(id));
                }
            }
            if (smfParser != null) {
                for (Integer id : smallMoleculeFeatureMap.keySet()) {
                    mzTabFile.addSmallMoleculeFeatureItem(
                        smallMoleculeFeatureMap.get(id));
                }
            }
            if (smeParser != null) {
                for (Integer id : smallMoleculeEvidenceMap.keySet()) {
                    mzTabFile.addSmallMoleculeEvidenceItem(
                        smallMoleculeEvidenceMap.get(id));
                }
            }
        }
        // after the model: a missing reference between metadata elements is
        // an error, but does not prevent reading the file
        timed("refineReferences", () -> mtdParser.refineReferences());

    }

    private static final String SMF_ID_REFS = "SMF_ID_REFS";
    private static final String SME_ID_REFS = "SME_ID_REFS";
    private static final String SMF_ID = "SMF_ID";
    private static final String SME_ID = "SME_ID";
    private static final String WHOLE_LINE = "";

    /**
     * Checks the reliability of the SML rows against the default 1-4 scheme
     * when the file declares no small_molecule-identification_reliability.
     */
    private void checkReliability(Metadata metadata,
        SortedMap<Integer, SmallMoleculeSummary> smallMoleculeSummaryMap,
        ReadFailures failures) throws MZTabErrorOverflowException {
        if (metadata.getSmallMoleculeIdentificationReliability() != null
            || failures.metadataKey(
                Metadata.JSON_PROPERTY_SMALL_MOLECULE_IDENTIFICATION_RELIABILITY)) {
            return;
        }
        Pattern p = Pattern.compile(REGEX_DEFAULT_RELIABILITY);
        // the keys are the lines of the rows
        for (Map.Entry<Integer, SmallMoleculeSummary> row : smallMoleculeSummaryMap.
            entrySet()) {
            SmallMoleculeSummary smi = row.getValue();
            String reliability = smi == null ? null : smi.getReliability();
            if (reliability == null || failures.cell(row.getKey(),
                SmallMoleculeSummary.JSON_PROPERTY_RELIABILITY)) {
                // "null" was reported as Warn-2092 (#400).
                continue;
            }
            Matcher matcher = p.matcher(reliability);
            if (!matcher.matches()) {
                errorList.add(new MZTabError(
                    FormatErrorType.RegexMismatch, row.getKey(),
                    SmallMoleculeSummary.JSON_PROPERTY_RELIABILITY, reliability,
                    MzTabAccess.Properties.smallMoleculeSummary.
                        getPropertyName(), "" + smi.getSmlId(),
                    REGEX_DEFAULT_RELIABILITY).column(
                        SmallMoleculeSummary.JSON_PROPERTY_RELIABILITY));
            }
        }
    }

    /**
     * Reports each reference of a row to a row of the next table that is not
     * defined. A reference in a cell that could not be read is not checked;
     * if the ID of a row of the next table could not be read, no reference to
     * that table is checked, as it may be the referenced row (#420).
     */
    private <R, T> void checkIdRefs(SortedMap<Integer, R> rows,
        Function<R, List<Integer>> refsOf, Function<R, Integer> idOf,
        String refsColumn, String refsProperty,
        MzTabAccess.Properties section, SortedMap<Integer, T> targets,
        Function<T, Integer> targetIdOf, String targetIdColumn,
        MzTabAccess.Properties targetSection, ReadFailures failures)
        throws MZTabErrorOverflowException {
        Set<Integer> definedIds = new HashSet<>();
        for (Map.Entry<Integer, T> target : targets.entrySet()) {
            Integer id = target.getValue() == null ? null : targetIdOf.apply(
                target.getValue());
            if (id == null || failures.cell(target.getKey(), targetIdColumn)) {
                return;
            }
            definedIds.add(id);
        }
        for (Map.Entry<Integer, R> row : rows.entrySet()) {
            R record = row.getValue();
            if (record == null || refsOf.apply(record) == null
                || failures.cell(row.getKey(), refsColumn)) {
                continue;
            }
            Set<Integer> unknownIds = new TreeSet<>();
            for (Integer ref : refsOf.apply(record)) {
                if (ref != null && !definedIds.contains(ref)) {
                    unknownIds.add(ref);
                }
            }
            for (Integer unknownId : unknownIds) {
                //Reference id "{0}" for column "{1}" from element "{2}" in section "{3}" to section "{4}" must have a matching element defined.
                errorList.add(new MZTabError(
                    LogicalErrorType.UnknownRefId, row.getKey(), "" + unknownId,
                    refsProperty, "" + idOf.apply(record),
                    section.getPropertyName(),
                    targetSection.getPropertyName()).column(refsColumn));
            }
        }
    }

    /**
     * The cells and metadata keys of the file that have an error so far, or
     * that were reported missing.
     */
    private ReadFailures readFailures() {
        Map<Integer, Set<String>> cells = new HashMap<>();
        Set<String> keys = new HashSet<>();
        for (MZTabError error : errorList.getErrorList()) {
            if (error.getType().getLevel() != MZTabErrorType.Level.Error) {
                continue;
            }
            // reported at the table header, but about a metadata key
            if (error.getType() == LogicalErrorType.NoSmallMoleculeQuantificationUnit) {
                keys.add(Metadata.JSON_PROPERTY_SMALL_MOLECULE_QUANTIFICATION_UNIT);
            } else if (error.getType()
                == LogicalErrorType.NoSmallMoleculeFeatureQuantificationUnit) {
                keys.add(
                    Metadata.JSON_PROPERTY_SMALL_MOLECULE_FEATURE_QUANTIFICATION_UNIT);
            }
            int line = error.getLineNumber();
            if (line > 0) {
                cells.computeIfAbsent(line, l -> new HashSet<>()).add(
                    error.getColumn() == null ? WHOLE_LINE : error.getColumn());
                String key = lineIndex.metadataKeyAt(line);
                if (key != null) {
                    keys.add(key);
                }
            } else if (error.getLocation() != null
                && error.getLocation().getMetadataKey() != null) {
                keys.add(error.getLocation().getMetadataKey());
            }
        }
        if (cells.isEmpty() && keys.isEmpty()) {
            return ReadFailures.NONE;
        }
        return new ReadFailures() {
            @Override
            public boolean cell(int line, String column) {
                Set<String> row = cells.get(line);
                if (row != null && (row.contains(WHOLE_LINE) || row.contains(column))) {
                    return true;
                }
                // a column of the header that could not be read
                OptionalInt header = lineIndex.headerLineOf(line);
                if (header.isEmpty()) {
                    return false;
                }
                Set<String> headerColumns = cells.get(header.getAsInt());
                return headerColumns != null && headerColumns.contains(column);
            }

            @Override
            public boolean metadataKey(String key) {
                for (String failed : keys) {
                    if (failed.equals(key) || failed.startsWith(key + "[")
                        || failed.startsWith(key + "-")) {
                        return true;
                    }
                }
                return false;
            }
        };
    }

    /**
     * SML_ID, SMF_ID and SME_ID are each "a within file unique identifier"
     * of the row (mzTab-M 2.1 draft, mzTab_m_2_1_schema.adoc l. 1333, 1667,
     * 1880; 2.0: mzTab_m_2_0_schema.adoc l. 1002, 1354, 1559). A repeated
     * identifier is reported at the later row, with the line of the first
     * one (#413).
     *
     * @param idLines the line of the first row with each identifier of the table
     * @param id the identifier of the row, null if it could not be read
     * @param lineNumber the line of the row
     * @param column the identifier column
     */
    private void checkUniqueRowId(Map<Integer, Integer> idLines, Integer id,
        int lineNumber, String column) {
        if (id == null) {
            return;
        }
        Integer firstLine = idLines.putIfAbsent(id, lineNumber);
        if (firstLine != null) {
            errorList.add(new MZTabError(LogicalErrorType.DuplicateRowId,
                lineNumber, column, "" + id, "" + firstLine).column(column));
        }
    }

    protected void checkColunitMapping(MZTabColumnFactory columnFactory,
        Optional<Collection<ColumnParameterMapping>> columnParameterMapping,
        String colUnitProperty, MzTabAccess.Properties mzTabSection) {
        columnParameterMapping.orElse(Collections.emptyList()).
            forEach((colUnit) ->
            {
                String columnName = colUnit.getColumnName();
                IMZTabColumn column = columnFactory.findColumnByHeader(
                    columnName);
                if (column == null) {
                    errorList.add(new MZTabError(
                        FormatErrorType.ColUnit, -1,
                        colUnitProperty, columnName,
                        mzTabSection.
                            getPropertyName()).location(Locations.metadataKey(
                                colUnitProperty)));
                } else if (column instanceof AbundanceColumn) {
                    errorList.add(colunitForQuantificationColumn(colUnitProperty,
                        columnName).location(Locations.metadataKey(
                            colUnitProperty)));
                }
            });
    }

    /**
     * A colunit line for a quantification (abundance) column (#421). For
     * colunit-small_molecule_feature it "MUST NOT be used to define a unit
     * for quantification columns" (mzTab-M 2.1 field reference, l.1291):
     * Error-2101. For colunit-small_molecule, mzTab-M 2.1 only notes "Not for
     * quantification columns" (l.1275): Warn-1059.
     */
    private static MZTabError colunitForQuantificationColumn(
        String colUnitProperty, String columnName) {
        if (Metadata.JSON_PROPERTY_COLUNIT_SMALL_MOLECULE.equals(colUnitProperty)) {
            return new MZTabError(FormatErrorType.ColunitQuantificationColumnWarn,
                -1, colUnitProperty, columnName);
        }
        return new MZTabError(LogicalErrorType.ColunitQuantificationColumn, -1,
            colUnitProperty, columnName,
            Metadata.JSON_PROPERTY_SMALL_MOLECULE_FEATURE_QUANTIFICATION_UNIT);
    }

    /**
     * <p>
     * getMZTabFile.</p>
     *
     * @return a {@link org.lifstools.mztab2.model.MzTab} object, or null if
     * parsing has not run or did not produce a model
     */
    public @jakarta.annotation.Nullable MzTab getMZTabFile() {
        return mzTabFile;
    }
}
