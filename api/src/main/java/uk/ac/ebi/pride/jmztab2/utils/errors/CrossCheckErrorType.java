package uk.ac.ebi.pride.jmztab2.utils.errors;

import java.util.Arrays;

/**
 * Provide crosscheck service, that is parse the consistent between current mztab file and
 * some other resource (eg, database, xml file and so on).
 *
 *
 * @author qingwei
 * @author nilshoffmann
 * @since 29/01/13
 * 
 */
public final class CrossCheckErrorType extends MZTabErrorType {
    
    private CrossCheckErrorType() {
        
    }
    
    /** Constant <code>Species</code> */
    public static final MZTabErrorType Species = createWarn(Category.CrossCheck, "Species");

    /** Constant <code>CvTermNotAllowed</code> */
    public static final MZTabErrorType CvTermNotAllowed = createWarn(Category.CrossCheck, "CvTermNotAllowed");
    
    /** Constant <code>CvTermRequired</code> */
    public static final MZTabErrorType CvTermRequired = createError(Category.CrossCheck, "CvTermRequired");
    
    /** Constant <code>CvTermRecommended</code> */
    public static final MZTabErrorType CvTermRecommended = createWarn(Category.CrossCheck, "CvTermRecommended");
    
    /** Constant <code>CvTermOptional</code> */
    public static final MZTabErrorType CvTermOptional = createInfo(Category.CrossCheck, "CvTermOptional");
    
    /** Constant <code>CvTermNotInRule</code> */
    public static final MZTabErrorType CvTermNotInRule = createWarn(Category.CrossCheck, "CvTermNotInRule");
    
    /** *  Constant <code>RulePointerObjectNullRequired</code> */
    public static final MZTabErrorType RulePointerObjectNullRequired = createError(Category.CrossCheck, "RulePointerObjectNull");
    
    /** *  Constant <code>RulePointerObjectNullRecommended</code> */
    public static final MZTabErrorType RulePointerObjectNullRecommended = createWarn(Category.CrossCheck, "RulePointerObjectNull");
    
    /** *  Constant <code>RulePointerObjectNullOptional</code> */
    public static final MZTabErrorType RulePointerObjectNullOptional = createInfo(Category.CrossCheck, "RulePointerObjectNull");

    /** Constant <code>CvTermXor</code> */
    public static final MZTabErrorType CvTermXor = createError(Category.CrossCheck, "CvTermXor");
    
    /** Constant <code>CvTermMalformed</code> */
    public static final MZTabErrorType CvTermMalformed = createError(Category.CrossCheck, "CvTermMalformed");

    /** Constant <code>CvUndefinedInMetadata</code> */
    public static final MZTabErrorType CvUndefinedInMetadata = createError(Category.CrossCheck, "CvUndefinedInMetadata");
    
    /** Constant <code>CvUnused</code> */
    public static final MZTabErrorType CvUnused = createWarn(Category.CrossCheck, "CvUnused");
    
    /** Constant <code>SemanticValidationException</code> */
    public static final MZTabErrorType SemanticValidationException = createError(Category.CrossCheck, "SemanticValidationException");

    /** Constant <code>CvAccessionMalformed</code> */
    public static final MZTabErrorType CvAccessionMalformed = createError(Category.CrossCheck, "CvAccessionMalformed");

    /** Constant <code>CvVersionUnavailable</code> */
    public static final MZTabErrorType CvVersionUnavailable = createError(Category.CrossCheck, "CvVersionUnavailable");

    /** Constant <code>CvVersionSubstituted</code> */
    public static final MZTabErrorType CvVersionSubstituted = createWarn(Category.CrossCheck, "CvVersionSubstituted");

    /** Constant <code>CvVersionOlderThanMapping</code> */
    public static final MZTabErrorType CvVersionOlderThanMapping = createWarn(Category.CrossCheck, "CvVersionOlderThanMapping");

    /** Constant <code>CvVersionsNotComparable</code> */
    public static final MZTabErrorType CvVersionsNotComparable = createWarn(Category.CrossCheck, "CvVersionsNotComparable");

    /** Constant <code>CvVersionNotRecognised</code> */
    public static final MZTabErrorType CvVersionNotRecognised = createWarn(Category.CrossCheck, "CvVersionNotRecognised");

    /** Constant <code>CvVersionNotDeclared</code> */
    public static final MZTabErrorType CvVersionNotDeclared = createInfo(Category.CrossCheck, "CvVersionNotDeclared");

    /** Constant <code>CvDeclaredTwice</code> */
    public static final MZTabErrorType CvDeclaredTwice = createWarn(Category.CrossCheck, "CvDeclaredTwice");

    /** Constant <code>CvTermNotFound</code> */
    public static final MZTabErrorType CvTermNotFound = createError(Category.CrossCheck, "CvTermNotFound");

    /** Constant <code>CvTermsFromLatestRelease</code> */
    public static final MZTabErrorType CvTermsFromLatestRelease = createWarn(Category.CrossCheck, "CvTermsFromLatestRelease");

    /**
     * Constant <code>CvTermNotRepeatable</code>: a term that a mapping rule
     * marks as not repeatable is reported more than once in one element of
     * the rule's scope (#456). A warning for a MUST or SHOULD rule, an info
     * for a MAY rule: the limit is the mapping's, not the specification's.
     */
    public static final MZTabErrorType CvTermNotRepeatable = createWarn(Category.CrossCheck, "CvTermNotRepeatable");

    /** Constant <code>Smiles</code>: a SMILES that is not well-formed (#250). */
    public static final MZTabErrorType Smiles = createWarn(Category.CrossCheck, "Smiles");

    private static final MZTabErrorType[] VALUES = {
        Species, CvTermNotAllowed, CvTermRequired, CvTermRecommended, CvTermOptional, CvTermNotInRule, RulePointerObjectNullRequired, RulePointerObjectNullRecommended, RulePointerObjectNullOptional,
        CvTermXor, CvTermMalformed, CvUndefinedInMetadata, CvUnused, SemanticValidationException, CvAccessionMalformed,
        CvVersionUnavailable, CvVersionSubstituted, CvVersionOlderThanMapping, CvVersionsNotComparable, CvVersionNotRecognised, CvVersionNotDeclared, CvDeclaredTwice,
        CvTermNotFound, CvTermsFromLatestRelease, Smiles, CvTermNotRepeatable
    };
    
    public static MZTabErrorType[] getValues() {
        return Arrays.copyOf(VALUES, VALUES.length);
    }

}
