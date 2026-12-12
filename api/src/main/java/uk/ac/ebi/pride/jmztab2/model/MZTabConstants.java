package uk.ac.ebi.pride.jmztab2.model;

/**
 * Define a couple of constants used in the jmzTab API.
 *
 * @author qingwei
 * @author nilshoffmann
 * @since 08/03/13
 * 
 */
public final class MZTabConstants {
    /** Constant <code>NEW_LINE="System.getProperty(line.separator)"</code> */
    public static final String NEW_LINE = "\r\n";//System.getProperty("line.separator");
    /** Constant <code>NULL="null"</code> */
    public static final String NULL = "null";
    /** Constant <code>INFINITY="INF"</code> */
    public static final String INFINITY = "INF";
    /** Constant <code>CALCULATE_ERROR="NaN"</code> */
    public static final String CALCULATE_ERROR = "NaN";

    /** Constant <code>TAB='\u0009'</code> */
    public static final char TAB = '\u0009';
    /** Constant <code>TABs=""+'\u0009'</code> */
    public static final String TAB_STRING = ""+TAB;
    /** Constant <code>MINUS='-'</code> */
    public static final char MINUS = '-';
    /** Constant <code>BAR='\u007c'</code> */
    public static final char BAR = '\u007c';
    /** Constant <code>BAR='\u007c'</code> */
    public static final String BAR_S = ""+BAR;
    /** Constant <code>COLON=':'</code> */
    public static final char COLON = ':';
    /** Constant <code>COMMA=','</code> */
    public static final char COMMA = ',';
    /** Constant <code>VERSION="2.0.0-M"</code> */
    public static final String VERSION_MZTAB_M = "2.0.0-M";
    /** Constant <code>OPT_PREFIX="opt_"</code> */
    public static final String OPT_PREFIX = "opt_";
    /** Constant <code>ABUNDANCE_PREFIX="abundance_"</code> */
    public static final String ABUNDANCE_PREFIX = "abundance_";
    /** Constant <code>GLOBAL="global"</code> */
    public static final String GLOBAL = "global";
    /** Constant <code>CV_PREFIX="cv_"</code> */
    public static final String CV_PREFIX = "cv_";
    
    /*
     Regular expressions that are not directly applicable to domain objects.
    */
    /** Constant <code>REGEX_INDEXED_VALUE="\\[(\\d+)\\]"</code> */
    public static final String REGEX_INDEXED_VALUE = "\\[(\\d+)\\]";
    /** Constant <code>REGEX_CV_PARAM_OPT_COLUMN_NAME="cv(_([A-Za-z0-9\\-\\[\\]:\\.]+))?(_([A-Za-z0-9_\\-\\[\\]:\\.]+)*)"</code> */
    public static final String REGEX_CV_PARAM_OPT_COLUMN_NAME = "cv(_([A-Za-z0-9\\-\\[\\]:\\.]+))?(_([A-Za-z0-9_\\-\\[\\]:\\.]+)*)";
    /** Constant <code>REGEX_OPT_COLUMN_NAME="opt_((assay|study_variable|ms_run)\\[(\\w+)\\]|global)_([A-Za-z0-9_\\-\\[\\]:\\.]+)"</code> */
    public static final String REGEX_OPT_COLUMN_NAME = "opt_((assay|study_variable|ms_run)\\[(\\w+)\\]|global)_([A-Za-z0-9_\\-\\[\\]:\\.]+)";
    /** Constant <code>REGEX_ABUNDANCE_COLUMN_NAME="abundance_(.+)"</code> */
    public static final String REGEX_ABUNDANCE_COLUMN_NAME = "abundance_(.+)";
    /** Constant <code>REGEX_ABUNDANCE_ASSAY_COLUMN_NAME="assay\\[(\\d+)\\]"</code> */
    public static final String REGEX_ABUNDANCE_ASSAY_COLUMN_NAME = "assay"+REGEX_INDEXED_VALUE;
    /** Constant <code>REGEX_STUDY_VARIABLE_COLUMN_NAME="study_variable\\[(\\d+)\\]"</code> */
    public static final String REGEX_STUDY_VARIABLE_COLUMN_NAME = "study_variable"+REGEX_INDEXED_VALUE;
    /** Constant <code>REGEX_NORMAL_METADATA="(\\w+)(\\[(\\w+)\\])?(-(\\w+)(\\[(\\w+)\\])?)?(-(\\w+))?"</code> */
    public static final String REGEX_NORMAL_METADATA = "(\\w+)(\\[(\\w+)\\])?(-(\\w+)(\\[(\\w+)\\])?)?(-(\\w+))?";
    /**
     * One e-mail address and nothing else: a local part, one '@' and a domain
     * with at least one dot, without whitespace (#250). The same pattern
     * constrains {@code Contact.email}.
     */
    public static final String REGEX_EMAIL = "[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+";
    /**
     * An ORCID iD as the specification writes it: four groups of four
     * characters separated by hyphens, the last character a digit or 'X'
     * (#250).
     */
    public static final String REGEX_ORCID = "([0-9]{4})-([0-9]{4})-([0-9]{4})-([0-9]{3}[0-9X])";
    /** Constant {@code REGEX_MZTAB_M="(?<major>[2]{1})\\.(?<minor>\\d{1})\\.(?<micro>\\d{1})-(?<profile>[M]{1})"} */
    public static final String REGEX_MZTAB_M = "(?<major>[2]{1})\\.(?<minor>\\d{1})\\.(?<micro>\\d{1})-(?<profile>[M]{1})";
    /** Constant <code>REGEX_PARAM_SPLIT=",(?=([^\"]*\"[^\"]*\")*[^\"]*$)"</code> */
    public static final String REGEX_PARAM_SPLIT = ",(?=([^\"]*\"[^\"]*\")*[^\"]*$)";
    /** Constant <code>REGEX_DEFAULT_RELIABILITY="[1234]{1}"</code> */
    public static final String REGEX_DEFAULT_RELIABILITY = "[1234]{1}";
    /** More complex for isotopes: \[\d*M([\w\d]+)*([+-][\w\d]+)*\]\d*[+-] **/
    /** Constant <code>REGEX_ADDUCT="^\[\d*M([+-][\w\d]+)*\]\d*[+-]$"</code> */
    public static final String REGEX_ADDUCT = "^\\[\\d*M([+-][\\w\\d]+)*\\]\\d*[+-]$";
    /**
     * A Universal Spectrum Identifier (HUPO-PSI USI 1.0.0, section 3):
     * mzspec:&lt;collection&gt;:&lt;msRun&gt;:&lt;indexType&gt;:&lt;indexNumber&gt;,
     * optionally followed by :&lt;interpretation&gt;. The prefix is lower case,
     * the msRun may contain colons, so the index type marks its end: scan,
     * index, nativeId or trace, and accession, which the mzTab-M 2.1 example
     * of a library spectrum uses (mzTab_format_specification_2_1-M.adoc
     * l.369, as GNPS does). An MS run identifier without the index type and
     * number does not match (#389).
     */
    public static final String REGEX_SPECTRUM_USI = "^mzspec:[^:\\s]+:.+:(scan|index|nativeId|trace|accession):[^:\\s]+(:.+)?$";
    
    /** Constant <code>REGEX_SPECTRA_REF_THERMO_NATIVE = "controllerType=[\\d]+ controllerNumber=[1-9]\\d* scan=[1-9]\\d*"</code> */
    public static final String REGEX_SPECTRA_REF_THERMO_NATIVE = "controllerType=[\\d]+ controllerNumber=[1-9]\\d* scan=[1-9]\\d*";
    /** Constant <code>REGEX_SPECTRA_REF_WATERS_NATIVE = "function=[1-9]\\d* process=[\\d]+ scan=[\\d]+"</code> */
    public static final String REGEX_SPECTRA_REF_WATERS_NATIVE = "function=[1-9]\\d* process=[\\d]+ scan=[\\d]+";
    /** Constant <code>REGEX_SPECTRA_REF_WIFF_NATIVE = "sample=[\\d]+ period=[\\d]+ cycle=[\\d]+ experiment=[\\d]+"</code> */
    public static final String REGEX_SPECTRA_REF_WIFF_NATIVE = "sample=[\\d]+ period=[\\d]+ cycle=[\\d]+ experiment=[\\d]+";
//    /** Constant <code>REGEX_SPECTRA_REF_SCIEX_TOF_TOF_NATIVE = "jobRun=[\\d]+ spotLabel=[\\d]+ spectrum=[\\d]+"</code> */
//    public static final String REGEX_SPECTRA_REF_SCIEX_TOF_TOF_NATIVE = "jobRun=[\\d]+ spotLabel=[\\w]+ spectrum=[\\d]+";
    /** Constant <code>REGEX_SPECTRA_REF_INDEX = "index=[\\d]+"</code> */
    public static final String REGEX_SPECTRA_REF_INDEX = "index=[\\d]+";
    /** A file name as an xsd:IDREF (an NCName): {@code file=name.ext} (#250). */
    public static final String REGEX_SPECTRA_REF_FILE = "file=[A-Za-z_][\\w.\\-]*";
    /** Constant <code>REGEX_SPECTRA_REF_SPECTRUM = "spectrum=[\\d]+"</code> */
    public static final String REGEX_SPECTRA_REF_SPECTRUM = "spectrum=[\\d]+";
    /** An mzML unique identifier is an xsd:string: any non-empty value (#250). */
    public static final String REGEX_SPECTRA_REF_MZML_UNIQUE = ".+";
    /** Constant <code>REGEX_SPECTRA_REF_SCAN = "scan=[\\d]+"</code> */
    public static final String REGEX_SPECTRA_REF_SCAN = "scan=[\\d]+";
    /** The accession of a DOI, without the "doi:" prefix (#250). */
    public static final String REGEX_DOI = "10\\.\\d{4,9}(\\.\\d+)*/\\S+";
    /**
     * A neutral chemical formula in Hill notation: elements or isotopes in
     * brackets, e.g. [2H] or [13C], each with an optional count (#250). The
     * order of the elements is not checked.
     */
    public static final String REGEX_CHEMICAL_FORMULA = "(([A-Z][a-z]?|\\[\\d+[A-Z][a-z]?\\])\\d*)+";
    /** A standard InChI (#250). */
    public static final String REGEX_STANDARD_INCHI = "InChI=1S/\\S+";
    /** The characters a SMILES may consist of (#250). */
    public static final String REGEX_SMILES_CHARACTERS = "[A-Za-z0-9@+\\-\\[\\]()=#$:/\\\\%.*~]+";
    /** A PubMed id, without the "pubmed:" prefix (#250). */
    public static final String REGEX_PUBMED_ID = "[1-9]\\d{0,8}";
}
