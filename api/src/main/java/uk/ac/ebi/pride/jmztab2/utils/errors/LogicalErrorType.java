package uk.ac.ebi.pride.jmztab2.utils.errors;

import java.util.Arrays;

/**
 * Reporting errors related to the logical relationships among the different
 * sections in a file. Reference:
 * http://code.google.com/p/mztab/wiki/jmzTab_message for details.
 *
 * @author qingwei
 * @since 29/01/13
 *
 */
public final class LogicalErrorType extends MZTabErrorType {

    private LogicalErrorType() {

    }

    /**
     * Constant <code>NULL</code>
     */
    public static final MZTabErrorType NULL = createError(Category.Logical, "NULL");
    /**
     * Constant <code>NotNULL</code>
     */
    public static final MZTabErrorType NotNULL = createWarn(Category.Logical, "NotNULL");

    /**
     * Constant <code>LineOrder</code>
     */
    public static final MZTabErrorType LineOrder = createError(Category.Logical, "LineOrder");
    /**
     * Constant <code>HeaderLine</code>
     */
    public static final MZTabErrorType HeaderLine = createError(Category.Logical, "HeaderLine");
    /**
     * Constant <code>NoHeaderLine</code>
     */
    public static final MZTabErrorType NoHeaderLine = createError(Category.Logical, "NoHeaderLine");

    // not defined in metadata.
    /**
     * Constant <code>MsRunNotDefined</code>
     */
    public static final MZTabErrorType MsRunNotDefined = createError(Category.Logical, "MsRunNotDefined");
    /**
     * Constant <code>AssayNotDefined</code>
     */
    public static final MZTabErrorType AssayNotDefined = createError(Category.Logical, "AssayNotDefined");
    /**
     * Constant <code>StudyVariableNotDefined</code>
     */
    public static final MZTabErrorType StudyVariableNotDefined = createError(Category.Logical, "StudyVariableNotDefined");
    /**
     * Constant <code>ProteinSearchEngineScoreNotDefined</code>
     */
    public static final MZTabErrorType ProteinSearchEngineScoreNotDefined = createWarn(Category.Logical, "ProteinSearchEngineScoreNotDefined");
    /**
     * Constant <code>PeptideSearchEngineScoreNotDefined</code>
     */
    public static final MZTabErrorType PeptideSearchEngineScoreNotDefined = createWarn(Category.Logical, "PeptideSearchEngineScoreNotDefined");
    /**
     * Constant <code>PSMSearchEngineScoreNotDefined</code>
     */
    public static final MZTabErrorType PSMSearchEngineScoreNotDefined = createWarn(Category.Logical, "PSMSearchEngineScoreNotDefined");
    /**
     * Constant <code>SmallMoleculeSearchEngineScoreNotDefined</code>
     */
    public static final MZTabErrorType SmallMoleculeSearchEngineScoreNotDefined = createWarn(Category.Logical, "SmallMoleculeSearchEngineScoreNotDefined");

    /**
     * Constant <code>MsRunHashMethodNotDefined</code>
     */
    public static final MZTabErrorType MsRunHashMethodNotDefined = createWarn(Category.Logical, "MsRunHashMethodNotDefined");

    /**
     * Constant <code>NotDefineInMetadata</code>
     */
    public static final MZTabErrorType NotDefineInMetadata = createError(Category.Logical, "NotDefineInMetadata");
    /**
     * Constant <code>NotDefineInHeader</code>
     */
    public static final MZTabErrorType NotDefineInHeader = createError(Category.Logical, "NotDefineInHeader");
    /**
     * Constant <code>DuplicationDefine</code>
     */
    public static final MZTabErrorType DuplicationDefine = createError(Category.Logical, "DuplicationDefine");
    /**
     * Constant <code>DuplicationAccession</code>
     */
    public static final MZTabErrorType DuplicationAccession = createError(Category.Logical, "DuplicationAccession");
    /**
     * Constant <code>AssayRefs</code>
     */
    public static final MZTabErrorType AssayRefs = createError(Category.Logical, "AssayRefs");

    /**
     * Constant <code>ProteinCoverage</code>
     */
    public static final MZTabErrorType ProteinCoverage = createError(Category.Logical, "ProteinCoverage");
    /**
     * Constant <code>IdNumber</code>
     */
    public static final MZTabErrorType IdNumber = createError(Category.Logical, "IdNumber");
    /**
     * Constant <code>ModificationPosition</code>
     */
    public static final MZTabErrorType ModificationPosition = createError(Category.Logical, "ModificationPosition");
    /**
     * Constant <code>CHEMMODS</code>
     */
    public static final MZTabErrorType CHEMMODS = createWarn(Category.Logical, "CHEMMODS");
    /**
     * Constant <code>SubstituteIdentifier</code>
     */
    public static final MZTabErrorType SubstituteIdentifier = createError(Category.Logical, "SubstituteIdentifier");
    /**
     * Constant <code>SoftwareVersion</code>
     */
    public static final MZTabErrorType SoftwareVersion = createWarn(Category.Logical, "SoftwareVersion");

    /**
     * Constant <code>AbundanceColumnTogether</code>
     */
    public static final MZTabErrorType AbundanceColumnTogether = createError(Category.Logical, "AbundanceColumnTogether");
    /**
     * Constant <code>AbundanceColumnSameId</code>
     */
    public static final MZTabErrorType AbundanceColumnSameId = createError(Category.Logical, "AbundanceColumnSameId");

    /**
     * Constant <code>SpectraRef</code>: no longer reported, since a "null"
     * ms_run location is how mzTab-M marks an unknown location (#405). The
     * code 2021 stays reserved.
     */
    public static final MZTabErrorType SpectraRef = createWarn(Category.Logical, "SpectraRef");
    /**
     * Constant <code>AmbiguityMod</code>
     */
    public static final MZTabErrorType AmbiguityMod = createWarn(Category.Logical, "AmbiguityMod");
    /**
     * Constant <code>MsRunLocation</code>
     */
    public static final MZTabErrorType MsRunLocation = createWarn(Category.Logical, "MsRunLocation");

    /**
     * Constant <code>FixedMod</code>
     */
    public static final MZTabErrorType FixedMod = createError(Category.Logical, "FixedMod");
    /**
     * Constant <code>VariableMod</code>
     */
    public static final MZTabErrorType VariableMod = createError(Category.Logical, "VariableMod");

    /**
     * Constant <code>PeptideSection</code>
     */
    public static final MZTabErrorType PeptideSection = createWarn(Category.Logical, "PeptideSection");

    /**
     * Constant <code>QuantificationAbundance</code>
     */
    public static final MZTabErrorType QuantificationAbundance = createError(Category.Logical, "QuantificationAbundance");
    /**
     * Constant <code>DuplicationID</code>
     */
    public static final MZTabErrorType DuplicationID = createError(Category.Logical, "DuplicationID");

    /**
     * Constant <code>ColumnNotValid</code>
     */
    public static final MZTabErrorType ColumnNotValid = createError(Category.Logical, "ColumnNotValid");
    /**
     * Constant <code>HeaderNotValid</code>
     */
    public static final MZTabErrorType HeaderNotValid = createError(Category.Logical, "HeaderNotValid");

    /**
     * Constant <code>NoMetadataSection</code>
     */
    public static final MZTabErrorType NoMetadataSection = createError(Category.Logical, "NoMetadataSection");
    /**
     * Constant <code>NoSmallMoleculeEvidenceSection</code>
     */
    public static final MZTabErrorType NoSmallMoleculeEvidenceSection = createInfo(Category.Logical, "NoSmallMoleculeEvidenceSection");
    /**
     * Constant <code>NoSmallMoleculeFeatureSection</code>
     */
    public static final MZTabErrorType NoSmallMoleculeFeatureSection = createInfo(Category.Logical, "NoSmallMoleculeFeatureSection");
    /**
     * Constant <code>NoSmallMoleculeSummarySection</code>: a file that
     * declares mzTab-M 2.0 has no small molecule summary (SML) section, which
     * mzTab-M 2.0 requires. jmzTab-m 1.0.x reports it (#422); jmzTab-m 2.1
     * validates by the rules of mzTab-M 2.1, where the SML section depends on
     * the profile, and does not use it. An error, as on 1.0.x.
     */
    public static final MZTabErrorType NoSmallMoleculeSummarySection = createError(Category.Logical, "NoSmallMoleculeSummarySection");

    /**
     * Constant <code>NoSmallMoleculeQuantificationUnit</code>
     */
    public static final MZTabErrorType NoSmallMoleculeQuantificationUnit = createError(Category.Logical, "NoSmallMoleculeQuantificationUnit");
    /**
     * Constant <code>NoSmallMoleculeFeatureQuantificationUnit</code>
     */
    public static final MZTabErrorType NoSmallMoleculeFeatureQuantificationUnit = createError(Category.Logical, "NoSmallMoleculeFeatureQuantificationUnit");
    /**
     * Constant <code>NoSmallMoleculeIdentificationReliability</code>
     */
    public static final MZTabErrorType NoSmallMoleculeIdentificationReliability = createInfo(Category.Logical, "NoSmallMoleculeIdentificationReliability");

    /**
     * Constant <code>ExternalStudyIdFormatNotDefined</code>
     */
    public static final MZTabErrorType ExternalStudyIdFormatNotDefined = createError(Category.Logical, "ExternalStudyIdFormatNotDefined");
    /**
     * Constant <code>ExternalStudyFormatNotDefined</code>
     */
    public static final MZTabErrorType ExternalStudyFormatNotDefined = createError(Category.Logical, "ExternalStudyFormatNotDefined");

    /**
     * Constant <code>NoDatabaseMustHaveNullPrefix</code>: the prefix or,
     * since #418, the uri of the "no database" entry is not "null". The
     * message names the key as its third argument.
     */
    public static final MZTabErrorType NoDatabaseMustHaveNullPrefix = createError(Category.Logical, "NoDatabaseMustHaveNullPrefix");

    /**
     * Constant <code>ItemNumberMismatch</code>
     */
    public static final MZTabErrorType ItemNumberMismatch = createError(Category.Logical, "ItemNumberMismatch");

    /**
     * Constant <code>UnknownRefId</code>
     */
    public static final MZTabErrorType UnknownRefId = createError(Category.Logical, "UnknownRefId");
    
    /**
     * Constant <code>SingleStudyVariableName</code>
     */
    public static final MZTabErrorType SingleStudyVariableName = createError(Category.Logical, "SingleStudyVariableName");
    
    /**
     * Constant <code>UndefinedStudyVariableNameOnceOnly</code>
     */
    public static final MZTabErrorType UndefinedStudyVariableNameOnceOnly = createError(Category.Logical, "UndefinedStudyVariableNameOnceOnly");
    
    /**
     * Constant <code>SpectraIdFormatNotValid</code>
     */
    public static final MZTabErrorType SpectraIdFormatNotValid = createError(Category.Logical, "SpectraIdFormatNotValid");
    
    /**
     * Constant <code>SpectraIdFormatNotSupported</code>
     */
    public static final MZTabErrorType SpectraIdFormatNotSupported = createWarn(Category.Logical, "SpectraIdFormatNotSupported");

    /**
     * Constant <code>ProfileInferred</code>
     */
    public static final MZTabErrorType ProfileInferred = createInfo(Category.Logical, "ProfileInferred");
    /**
     * Constant <code>ProfileTableMissing</code>
     */
    public static final MZTabErrorType ProfileTableMissing = createError(Category.Logical, "ProfileTableMissing");
    /**
     * Constant <code>ProfileTableForbidden</code>
     */
    public static final MZTabErrorType ProfileTableForbidden = createError(Category.Logical, "ProfileTableForbidden");
    /**
     * Constant <code>ProfileUnsupportedCombination</code>
     */
    public static final MZTabErrorType ProfileUnsupportedCombination = createError(Category.Logical, "ProfileUnsupportedCombination");
    /**
     * Constant <code>ProfileMSFDiscouraged</code>
     */
    public static final MZTabErrorType ProfileMSFDiscouraged = createWarn(Category.Logical, "ProfileMSFDiscouraged");
    /**
     * Constant <code>ProfileMSFDeclared</code>
     */
    public static final MZTabErrorType ProfileMSFDeclared = createInfo(Category.Logical, "ProfileMSFDeclared");
    /**
     * Constant <code>ProfileFieldMismatch</code>
     */
    public static final MZTabErrorType ProfileFieldMismatch = createInfo(Category.Logical, "ProfileFieldMismatch");
    /**
     * Constant <code>ProfileSmfIdRefsForbidden</code>
     */
    public static final MZTabErrorType ProfileSmfIdRefsForbidden = createError(Category.Logical, "ProfileSmfIdRefsForbidden");
    /**
     * Constant <code>ProfileSmfIdRefsRequired</code>
     */
    public static final MZTabErrorType ProfileSmfIdRefsRequired = createError(Category.Logical, "ProfileSmfIdRefsRequired");
    /**
     * Constant <code>ProfileSmeIdRefsForbidden</code>
     */
    public static final MZTabErrorType ProfileSmeIdRefsForbidden = createError(Category.Logical, "ProfileSmeIdRefsForbidden");
    /**
     * Constant <code>ProfileAmbiguityCodeMustBeNull</code>
     */
    public static final MZTabErrorType ProfileAmbiguityCodeMustBeNull = createError(Category.Logical, "ProfileAmbiguityCodeMustBeNull");
    /**
     * Constant <code>UndefinedStudyVariableAssayRefs</code>
     */
    public static final MZTabErrorType UndefinedStudyVariableAssayRefs = createError(Category.Logical, "UndefinedStudyVariableAssayRefs");
    /**
     * Constant <code>InstrumentNotReferenced</code>
     */
    public static final MZTabErrorType InstrumentNotReferenced = createWarn(Category.Logical, "InstrumentNotReferenced");
    /**
     * Constant <code>SampleNotReferenced</code>
     */
    public static final MZTabErrorType SampleNotReferenced = createWarn(Category.Logical, "SampleNotReferenced");

    /**
     * Constant <code>DuplicateColumnHeader</code>
     */
    public static final MZTabErrorType DuplicateColumnHeader = createError(Category.Logical, "DuplicateColumnHeader");

    /**
     * Constant <code>MsRunUsiIdentifierInvalid</code>
     */
    public static final MZTabErrorType MsRunUsiIdentifierInvalid = createWarn(Category.Logical, "MsRunUsiIdentifierInvalid");

    /**
     * Constant <code>StudyVariableFactorsRemoved</code>
     */
    public static final MZTabErrorType StudyVariableFactorsRemoved = createWarn(Category.Logical, "StudyVariableFactorsRemoved");
    /**
     * Constant <code>ReferenceBeforeDefinition</code>
     */
    public static final MZTabErrorType ReferenceBeforeDefinition = createError(Category.Logical, "ReferenceBeforeDefinition");
    /**
     * Constant <code>MzTabVersionMismatch</code>: the file declares a version
     * of mzTab-M other than the one this validator implements.
     */
    public static final MZTabErrorType MzTabVersionMismatch = createWarn(Category.Logical, "MzTabVersionMismatch");
    /**
     * Constant <code>StudyVariableNameNotParameter</code>: the name of a
     * study variable whose group has the datatype Parameter is not a
     * parameter (mzTab-M 2.1).
     */
    public static final MZTabErrorType StudyVariableNameNotParameter = createError(Category.Logical, "StudyVariableNameNotParameter");

    /**
     * Constant <code>DatabaseIdentifierPrefix</code>: a database_identifier
     * whose prefix no database[1-n]-prefix declares (#250).
     */
    public static final MZTabErrorType DatabaseIdentifierPrefix = createWarn(Category.Logical, "DatabaseIdentifierPrefix");
    /**
     * Constant <code>StudyVariableValueDatatype</code>: the name of a study
     * variable does not match the datatype of its group (mzTab-M 2.1, #250).
     */
    public static final MZTabErrorType StudyVariableValueDatatype = createError(Category.Logical, "StudyVariableValueDatatype");
    /**
     * Constant <code>StudyVariableGroupDatatype</code>: the datatype of a
     * study variable group is not supported (mzTab-M 2.1, #250).
     */
    public static final MZTabErrorType StudyVariableGroupDatatype = createError(Category.Logical, "StudyVariableGroupDatatype");
    /**
     * Constant <code>MzTabVersionNotFirst</code>: in a file that declares
     * mzTab-M 2.1, a line other than a comment comes before the mzTab-version
     * line (mzTab-M 2.1 "First metadata line", checklist G-FILE-10, #327).
     */
    public static final MZTabErrorType MzTabVersionNotFirst = createError(Category.Logical, "MzTabVersionNotFirst");

    /**
     * Constant <code>UpgradeVersion</code>
     */
    public static final MZTabErrorType UpgradeVersion = createInfo(Category.Logical, "UpgradeVersion");
    /**
     * Constant <code>UpgradeVersionMoved</code>
     */
    public static final MZTabErrorType UpgradeVersionMoved = createInfo(Category.Logical, "UpgradeVersionMoved");
    /**
     * Constant <code>UpgradeProfile</code>
     */
    public static final MZTabErrorType UpgradeProfile = createInfo(Category.Logical, "UpgradeProfile");
    /**
     * Constant <code>UpgradeFactorsToGroup</code>
     */
    public static final MZTabErrorType UpgradeFactorsToGroup = createInfo(Category.Logical, "UpgradeFactorsToGroup");
    /**
     * Constant <code>UpgradeFactorsRemoved</code>
     */
    public static final MZTabErrorType UpgradeFactorsRemoved = createWarn(Category.Logical, "UpgradeFactorsRemoved");
    /**
     * Constant <code>UpgradeNullFactors</code>
     */
    public static final MZTabErrorType UpgradeNullFactors = createInfo(Category.Logical, "UpgradeNullFactors");
    /**
     * Constant <code>UpgradeDefaultGroup</code>
     */
    public static final MZTabErrorType UpgradeDefaultGroup = createInfo(Category.Logical, "UpgradeDefaultGroup");
    /**
     * Constant <code>UpgradeTrailingCells</code>
     */
    public static final MZTabErrorType UpgradeTrailingCells = createInfo(Category.Logical, "UpgradeTrailingCells");
    /**
     * Constant <code>UpgradePlaceholderSml</code>
     */
    public static final MZTabErrorType UpgradePlaceholderSml = createInfo(Category.Logical, "UpgradePlaceholderSml");
    /**
     * Constant <code>UpgradeInputWarning</code>
     */
    public static final MZTabErrorType UpgradeInputWarning = createWarn(Category.Logical, "UpgradeInputWarning");
    /**
     * Constant <code>UpgradeNotNeeded</code>
     */
    public static final MZTabErrorType UpgradeNotNeeded = createInfo(Category.Logical, "UpgradeNotNeeded");
    /**
     * Constant <code>UpgradeRefused</code>
     */
    public static final MZTabErrorType UpgradeRefused = createError(Category.Logical, "UpgradeRefused");
    /**
     * Constant <code>AssayNameMissing</code>: an assay is defined by its
     * other lines, but the line with its name, <code>assay[1-n]</code>, is
     * missing (#336).
     */
    public static final MZTabErrorType AssayNameMissing = createError(Category.Logical, "AssayNameMissing");

    /**
     * Constant <code>ParserFailure</code>: an unexpected exception of the
     * parser, a problem of jmzTab-m rather than of the file.
     */
    public static final MZTabErrorType ParserFailure = createError(Category.Logical, "ParserFailure");

    /**
     * Constant <code>NoDatabaseVersion</code>: the "no database" entry has no
     * <code>database[1-n]-version</code>; a warning, since the version is
     * described as mandatory where identification has been performed (#403).
     */
    public static final MZTabErrorType NoDatabaseVersion = createWarn(Category.Logical, "NoDatabaseVersion");

    /**
     * Constant <code>NullReliability</code>: the <code>reliability</code> of an
     * SML row is "null". The field is nullable, but the specification asks for
     * a value, so this is a warning (#400).
     */
    public static final MZTabErrorType NullReliability = createWarn(Category.Logical, "NullReliability");

    /**
     * Constant <code>DuplicateRowId</code>: two rows of the same table have
     * the same <code>SML_ID</code>, <code>SMF_ID</code> or <code>SME_ID</code>,
     * which the specification defines as a within file unique identifier;
     * reported at the second row (#413).
     */
    public static final MZTabErrorType DuplicateRowId = createError(Category.Logical, "DuplicateRowId");

    /**
     * Constant <code>NegativeCharge</code>: the <code>charge</code> of an SMF
     * or SME row is negative, while the specification gives it as a positive
     * integer in both polarity modes. An info, reported once per table: the
     * text has no MUST, and common exporters and the example files of the
     * specification write negative charges for negative mode (#415).
     */
    public static final MZTabErrorType NegativeCharge = createInfo(Category.Logical, "NegativeCharge");

    /**
     * Constant <code>UndeclaredDatabasePrefix</code>: the
     * <code>database_identifier</code> of an SME row has a prefix that no
     * <code>database[1-n]-prefix</code> declares. The SME field reference
     * requires the prefix of database[1-n]-prefix and says that an
     * identification MUST be reported as the database prefix followed by
     * null, so this is an error (#418). In the SML section it is
     * Warn-2069 DatabaseIdentifierPrefix.
     */
    public static final MZTabErrorType UndeclaredDatabasePrefix = createError(Category.Logical, "UndeclaredDatabasePrefix");

    /**
     * Constant <code>MsRunFormatPairing</code>: an ms_run has
     * <code>ms_run[1-n]-format</code> without
     * <code>ms_run[1-n]-id_format</code>, or the reverse. The other SHOULD
     * also be present, so this is a warning (#421).
     */
    public static final MZTabErrorType MsRunFormatPairing = createWarn(Category.Logical, "MsRunFormatPairing");

    /**
     * Constant <code>ColunitQuantificationColumn</code>: a colunit line names
     * a quantification (abundance) column, for which the specification says
     * that colunit MUST NOT be used (#421). Where the specification has no
     * MUST NOT, it is Warn-1059 ColunitQuantificationColumnWarn.
     */
    public static final MZTabErrorType ColunitQuantificationColumn = createError(Category.Logical, "ColunitQuantificationColumn");

    /**
     * Constant <code>AmbiguityCodeRequired</code>: an SMF row has several
     * SME_ID_REFS values, but its SME_ID_REF_ambiguity_code is not 1, 2 or 3
     * (#382).
     */
    public static final MZTabErrorType AmbiguityCodeRequired = createError(Category.Logical, "AmbiguityCodeRequired");

    /**
     * Constant <code>AmbiguityCodeSingleRef</code>: an SMF row has one
     * SME_ID_REFS value and an SME_ID_REF_ambiguity_code, which MUST be null
     * (#382); {@link #ProfileAmbiguityCodeMustBeNull} reports a code without
     * SME_ID_REFS.
     */
    public static final MZTabErrorType AmbiguityCodeSingleRef = createError(Category.Logical, "AmbiguityCodeSingleRef");

    /**
     * Constant <code>SmeNotReferenced</code>: in the profile M+F+E, an SME row
     * is referenced by no SMF row (mzTab-M 2.1, #382).
     */
    public static final MZTabErrorType SmeNotReferenced = createError(Category.Logical, "SmeNotReferenced");

    /**
     * Constant <code>RelatedSpectrumUsiInvalid</code>: a value of the SME
     * optional column for "related spectrum USI" (MS:1003260) is not a valid
     * Universal Spectrum Identifier. The value MUST be a valid USI or "null"
     * (mzTab-M 2.1, mzTab_format_specification_2_1-M.adoc l.361), so this is
     * an error; reported once per column (#389).
     */
    public static final MZTabErrorType RelatedSpectrumUsiInvalid = createError(Category.Logical, "RelatedSpectrumUsiInvalid");

    /**
     * Constant <code>StudyVariableGroupTypeNotStato</code>: a
     * <code>study_variable_group[1-n]-type</code> is not a STATO term. The
     * type is optional (mzTab-M 2.1 field reference, Mandatory False), and the
     * CV mapping lists the STATO terms for it with MAY, so this is a warning,
     * not an error (#386).
     */
    public static final MZTabErrorType StudyVariableGroupTypeNotStato = createWarn(Category.Logical, "StudyVariableGroupTypeNotStato");

    private static final MZTabErrorType[] VALUES = {
        NULL, NotNULL, LineOrder, HeaderLine, NoHeaderLine,
        MsRunNotDefined, AssayNotDefined, StudyVariableNotDefined, ProteinSearchEngineScoreNotDefined, PeptideSearchEngineScoreNotDefined, PSMSearchEngineScoreNotDefined, SmallMoleculeSearchEngineScoreNotDefined,
        MsRunHashMethodNotDefined, NotDefineInMetadata, NotDefineInHeader, DuplicationDefine, DuplicationAccession, AssayRefs, ProteinCoverage, IdNumber, ModificationPosition, CHEMMODS, SubstituteIdentifier,
        SoftwareVersion, AbundanceColumnTogether, AbundanceColumnSameId, SpectraRef, AmbiguityMod, MsRunLocation, FixedMod, VariableMod, PeptideSection, QuantificationAbundance, DuplicationID, ColumnNotValid,
        HeaderNotValid, NoMetadataSection, NoSmallMoleculeEvidenceSection, NoSmallMoleculeFeatureSection, NoSmallMoleculeSummarySection, NoSmallMoleculeQuantificationUnit, NoSmallMoleculeFeatureQuantificationUnit,
        NoSmallMoleculeIdentificationReliability, ExternalStudyIdFormatNotDefined, ExternalStudyFormatNotDefined, NoDatabaseMustHaveNullPrefix, ItemNumberMismatch, UnknownRefId, SingleStudyVariableName, UndefinedStudyVariableNameOnceOnly,
        SpectraIdFormatNotValid, SpectraIdFormatNotSupported,
        ProfileInferred, ProfileTableMissing, ProfileTableForbidden, ProfileUnsupportedCombination, ProfileMSFDiscouraged, ProfileMSFDeclared, ProfileFieldMismatch,
        ProfileSmfIdRefsForbidden, ProfileSmfIdRefsRequired, ProfileSmeIdRefsForbidden, ProfileAmbiguityCodeMustBeNull, DuplicateColumnHeader,
        MsRunUsiIdentifierInvalid, UndefinedStudyVariableAssayRefs, InstrumentNotReferenced, SampleNotReferenced,
        StudyVariableFactorsRemoved,
        ReferenceBeforeDefinition, MzTabVersionMismatch,
        StudyVariableNameNotParameter,
        DatabaseIdentifierPrefix, StudyVariableValueDatatype, StudyVariableGroupDatatype,
        MzTabVersionNotFirst,
        UpgradeVersion, UpgradeVersionMoved, UpgradeProfile, UpgradeFactorsToGroup, UpgradeFactorsRemoved, UpgradeNullFactors, UpgradeDefaultGroup, UpgradeTrailingCells, UpgradePlaceholderSml, UpgradeInputWarning, UpgradeNotNeeded, UpgradeRefused,
        AssayNameMissing,
        ParserFailure,
        NoDatabaseVersion,
        NullReliability,
        DuplicateRowId,
        NegativeCharge,
        UndeclaredDatabasePrefix, MsRunFormatPairing, ColunitQuantificationColumn,
        AmbiguityCodeRequired, AmbiguityCodeSingleRef, SmeNotReferenced,
        RelatedSpectrumUsiInvalid,
        StudyVariableGroupTypeNotStato
    };
    
    public static MZTabErrorType[] getValues() {
        return Arrays.copyOf(VALUES, VALUES.length);
    }

}
