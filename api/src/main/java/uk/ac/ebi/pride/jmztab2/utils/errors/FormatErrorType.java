package uk.ac.ebi.pride.jmztab2.utils.errors;

import java.util.Arrays;
import static uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType.Category.Format;

/**
 * Diagnose different types of format-related (reporting format problems).
 * Reference: http://code.google.com/p/mztab/wiki/jmzTab_message for details.
 *
 * @author qingwei
 * @since 29/01/13
 *
 */
public final class FormatErrorType extends MZTabErrorType {

    private FormatErrorType() {

    }

    /**
     * Constant <code>LinePrefix</code>
     */
    public static final MZTabErrorType LinePrefix = createError(Format, "LinePrefix");
    /**
     * Constant <code>CountMatch</code>
     */
    public static final MZTabErrorType CountMatch = createError(Format, "CountMatch");

    /**
     * Constant <code>IndexedElement</code>
     */
    public static final MZTabErrorType IndexedElement = createError(Format,
            "IndexedElement");
    /**
     * Constant <code>AbundanceColumn</code>
     */
    public static final MZTabErrorType AbundanceColumn = createError(Format,
            "AbundanceColumn");
    /**
     * Constant <code>MsRunOptionalColumn</code>
     */
    public static final MZTabErrorType MsRunOptionalColumn = createError(Format,
            "MsRunOptionalColumn");
    /**
     * Constant <code>OptionalCVParamColumn</code>
     */
    public static final MZTabErrorType OptionalCVParamColumn = createError(Format,
            "OptionalCVParamColumn");
    /**
     * Constant <code>StableColumn</code>
     */
    public static final MZTabErrorType StableColumn = createError(Format,
            "StableColumn");

    /**
     * Constant <code>MTDLine</code>
     */
    public static final MZTabErrorType MTDLine = createError(Format, "MTDLine");
    /**
     * Constant <code>MTDDefineLabel</code>
     */
    public static final MZTabErrorType MTDDefineLabel = createError(Format,
            "MTDDefineLabel");
    /**
     * Constant <code>MZTabMode</code>
     */
    public static final MZTabErrorType MZTabMode = createError(Format, "MZTabMode");
    /**
     * Constant <code>MZTabType</code>
     */
    public static final MZTabErrorType MZTabType = createError(Format, "MZTabType");
    /**
     * Constant <code>MZTabType</code>
     */
    public static final MZTabErrorType MZTabId = createError(Format, "MZTabId");
    /**
     * Constant <code>MZTabVersion</code>
     */
    public static final MZTabErrorType MZTabVersion = createError(Format,
            "MZTabVersion");
    /**
     * Constant <code>MZTabProfile</code>
     */
    public static final MZTabErrorType MZTabProfile = createError(Format,
            "MZTabProfile");
    /**
     * Constant <code>Param</code>
     */
    public static final MZTabErrorType Param = createError(Format, "Param");
    /**
     * Constant <code>ParamList</code>
     */
    public static final MZTabErrorType ParamList = createError(Format, "ParamList");
    /**
     * Constant <code>Publication</code>
     */
    public static final MZTabErrorType Publication = createError(Format, "Publication");
    /**
     * Constant <code>URI</code>
     */
    public static final MZTabErrorType URI = createError(Format, "URI");
    /**
     * Constant <code>URL</code>
     */
    public static final MZTabErrorType URL = createError(Format, "URL");
    /**
     * Constant <code>Email</code>
     */
    public static final MZTabErrorType Email = createError(Format, "Email");
    /**
     * Constant <code>Orcid</code>
     */
    public static final MZTabErrorType Orcid = createError(Format, "Orcid");

    /**
     * Constant <code>Integer</code>
     */
    public static final MZTabErrorType Integer = createError(Format, "Integer");
    /**
     * Constant <code>Double</code>
     */
    public static final MZTabErrorType Double = createError(Format, "Double");
    /**
     * Constant <code>Reliability</code>
     */
    public static final MZTabErrorType Reliability = createError(Format, "Reliability");
    /**
     * Constant <code>StringList</code>
     */
    public static final MZTabErrorType StringList = createError(Format, "StringList");
    /**
     * Constant <code>DoubleList</code>
     */
    public static final MZTabErrorType DoubleList = createError(Format, "DoubleList");
    /**
     * Constant <code>ModificationList</code>
     */
    public static final MZTabErrorType ModificationList = createError(Format,
            "ModificationList");
    /**
     * Constant <code>GOTermList</code>
     */
    public static final MZTabErrorType GOTermList = createError(Format, "GOTermList");
    /**
     * Constant <code>MZBoolean</code>
     */
    public static final MZTabErrorType MZBoolean = createError(Format, "MZBoolean");
    /**
     * Constant <code>SpectraRef</code>
     */
    public static final MZTabErrorType SpectraRef = createError(Format, "SpectraRef");
    /**
     * Constant <code>CHEMMODSAccession</code>
     */
    public static final MZTabErrorType CHEMMODSAccession = createError(Format,
            "CHEMMODSAccession");
    /**
     * Constant <code>SearchEngineScore</code>
     */
    public static final MZTabErrorType SearchEngineScore = createWarn(Format,
            "SearchEngineScore");
    /**
     * Constant <code>Sequence</code>
     */
    public static final MZTabErrorType Sequence = createWarn(Format,
            "SearchEngineScore");

    /**
     * Constant <code>ColUnit</code>
     */
    public static final MZTabErrorType ColUnit = createError(Format, "ColUnit");

    /**
     * Constant <code>IntegerList</code>
     */
    public static final MZTabErrorType IntegerList = createError(Format, "IntegerList");

    /**
     * Constant <code>RegexMismatch</code>
     */
    public static final MZTabErrorType RegexMismatch = createError(Format, "RegexMismatch");

    /**
     * Constant <code>ParamAccessionNotNamespaced</code>
     */
    public static final MZTabErrorType ParamAccessionNotNamespaced = createWarn(Format, "ParamAccessionNotNamespaced");

    /**
     * Constant <code>InvalidColunitFormat</code>
     */
    public static final MZTabErrorType InvalidColunitFormat = createError(Format, "InvalidColunitFormat");

    /**
     * Constant <code>ParamCvLabelMismatch</code>: the cv label of a parameter
     * is not the prefix of its accession (#250).
     */
    public static final MZTabErrorType ParamCvLabelMismatch = createWarn(Format, "ParamCvLabelMismatch");

    /**
     * Constant <code>URINotAbsolute</code>: a URI without a scheme (#250).
     */
    public static final MZTabErrorType URINotAbsolute = createWarn(Format, "URINotAbsolute");

    /**
     * Constant <code>ValueWhitespace</code>: whitespace inside an identifier
     * was removed while parsing (#250).
     */
    public static final MZTabErrorType ValueWhitespace = createWarn(Format, "ValueWhitespace");

    /**
     * Constant <code>MZTabVersionUnsupported</code>: the file declares a
     * version of mzTab-M newer than the one this validator implements (#250).
     */
    public static final MZTabErrorType MZTabVersionUnsupported = createWarn(Format, "MZTabVersionUnsupported");

    /**
     * Constant <code>ChemicalStructureSyntax</code>: a chemical formula or
     * InChI that is not well-formed (#250).
     */
    public static final MZTabErrorType ChemicalStructureSyntax = createWarn(Format, "ChemicalStructureSyntax");

    /**
     * Constant <code>DatabasePrefix</code>: a database prefix with ":" or
     * whitespace (#250).
     */
    public static final MZTabErrorType DatabasePrefix = createWarn(Format, "DatabasePrefix");

    /**
     * Constant <code>TrailingEmptyCells</code>: tabs after the last column of
     * a line (#250).
     */
    public static final MZTabErrorType TrailingEmptyCells = createWarn(Format, "TrailingEmptyCells");

    /**
     * Constant <code>LineNotParsed</code>: the parser stopped at a line with
     * a message that has no error type of its own.
     */
    public static final MZTabErrorType LineNotParsed = createError(Format, "LineNotParsed");

    /**
     * Constant <code>JsonUnknownProperty</code>: a key of mzTab-M JSON input
     * that is not part of the model and was ignored, with its value (#284).
     */
    public static final MZTabErrorType JsonUnknownProperty = createWarn(Format, "JsonUnknownProperty");

    /**
     * Constant <code>JsonTypeMismatch</code>: a value of mzTab-M JSON input
     * whose type the model does not take, e.g. a string where a list of
     * parameters is expected; it was read as null (#285).
     */
    public static final MZTabErrorType JsonTypeMismatch = createError(Format, "JsonTypeMismatch");

    /**
     * Constant <code>MTDUnknownKey</code>: a metadata key whose element, or
     * whose property of a known element, mzTab-M does not define; the line
     * was ignored and validation goes on (#92).
     */
    public static final MZTabErrorType MTDUnknownKey = createWarn(Format, "MTDUnknownKey");

    /**
     * Constant <code>BareIndexReference</code>: a reference to a metadata
     * element written as a bare number n, which the field reference allows
     * (Type Integer), was read as element[n], the form of the examples (#404).
     */
    public static final MZTabErrorType BareIndexReference = createWarn(Format, "BareIndexReference");

    /**
     * Constant <code>JoinedReferenceList</code>: several references joined
     * with "|" in a metadata line that takes one reference per line, e.g.
     * assay[1]-ms_run_ref ms_run[1]|ms_run[2], as jmzTab-m wrote them before
     * 1.0.9; each reference was read (#406).
     */
    public static final MZTabErrorType JoinedReferenceList = createWarn(Format, "JoinedReferenceList");

    /**
     * Constant <code>IntegerBelowMinimum</code>: an integer below the smallest
     * value its column allows, e.g. an SME <code>rank</code> below 1 (#415).
     */
    public static final MZTabErrorType IntegerBelowMinimum = createError(Format, "IntegerBelowMinimum");

    /**
     * Constant <code>OptColumnNameDot</code>: an <code>opt_</code> column name
     * contains ".", which is not one of the characters that column names MUST
     * be made of. A warning, since exporters use it; it may become an error
     * in a later release (#419, HUPO-PSI/mzTab-M#216).
     */
    public static final MZTabErrorType OptColumnNameDot = createWarn(Format, "OptColumnNameDot");

    /**
     * Constant <code>InfinityValue</code>: a number written as "INF" or
     * "-INF". The specification says that infinity is not supported, but
     * whether a reader must reject it is still open (HUPO-PSI/mzTab-M#203),
     * so it is read as infinity with a warning (#384).
     */
    public static final MZTabErrorType InfinityValue = createWarn(Format, "InfinityValue");

    /**
     * Constant <code>ScientificNotation</code>: a number written in
     * scientific notation, e.g. 6.5E2. The specification says that it is not
     * supported, but whether a reader must reject it is still open
     * (HUPO-PSI/mzTab-M#178), so it is read with a warning (#384).
     */
    public static final MZTabErrorType ScientificNotation = createWarn(Format, "ScientificNotation");

    /**
     * Constant <code>MTDDefineLabelCase</code>: a metadata key whose case
     * differs from the key of the specification, e.g. MS_RUN[1]-Location. The
     * line is read. mzTab-M 2.0 has no rule on the case of keys, so jmzTab-m
     * 1.0.x warns (#417); mzTab-M 2.1 makes field names case-sensitive, so
     * jmzTab-m 2.1 reports such a key as Error-1009 MTDDefineLabel (#250).
     */
    public static final MZTabErrorType MTDDefineLabelCase = createWarn(Format, "MTDDefineLabelCase");

    /**
     * Constant <code>ColunitQuantificationColumnWarn</code>: a
     * colunit-small_molecule line names a quantification (abundance) column.
     * The mzTab-M 2.1 field reference of colunit-small_molecule only notes
     * "Not for quantification columns", without MUST NOT, so jmzTab-m 2.1
     * warns (#421); where the specification says MUST NOT, it is
     * Error-2101 ColunitQuantificationColumn.
     */
    public static final MZTabErrorType ColunitQuantificationColumnWarn = createWarn(Format, "ColunitQuantificationColumnWarn");

    /**
     * Constant <code>ColumnOrder</code>: a column of a table comes after a
     * column that the specification puts after it. The order of columns
     * MUST follow the specification, but jmzTab-m reads the columns by their
     * header, so this is a warning, once per header line (#414).
     */
    public static final MZTabErrorType ColumnOrder = createWarn(Format, "ColumnOrder");

    /**
     * Constant <code>OptionalColumnNotAtEnd</code>: an opt_ column comes
     * before a column that the specification defines; optional columns are
     * added to the end of a table. A warning, once per header line (#414).
     */
    public static final MZTabErrorType OptionalColumnNotAtEnd = createWarn(Format, "OptionalColumnNotAtEnd");

    private static final MZTabErrorType[] VALUES = {
        LinePrefix, CountMatch, IndexedElement, AbundanceColumn, MsRunOptionalColumn, OptionalCVParamColumn, StableColumn, MTDLine, MTDDefineLabel, MZTabMode,
        MZTabType, MZTabId, MZTabVersion, MZTabProfile, Param, ParamList, Publication, URI, URL, Email, Orcid, Integer, Double, Reliability, StringList, DoubleList, ModificationList, GOTermList,
        MZBoolean, SpectraRef, CHEMMODSAccession, SearchEngineScore, Sequence, ColUnit, IntegerList, RegexMismatch, ParamAccessionNotNamespaced, InvalidColunitFormat,
        ParamCvLabelMismatch, URINotAbsolute, ValueWhitespace, MZTabVersionUnsupported, ChemicalStructureSyntax, DatabasePrefix,
        TrailingEmptyCells, LineNotParsed, JsonUnknownProperty, JsonTypeMismatch, MTDUnknownKey, BareIndexReference, JoinedReferenceList,
        IntegerBelowMinimum, OptColumnNameDot, InfinityValue, ScientificNotation,
        MTDDefineLabelCase, ColunitQuantificationColumnWarn,
        ColumnOrder, OptionalColumnNotAtEnd
    };

    public static MZTabErrorType[] getValues() {
        return Arrays.copyOf(VALUES, VALUES.length);
    }
}
