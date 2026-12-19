package uk.ac.ebi.pride.jmztab2.utils.errors;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every format, logical and cross-check message type must carry a suggested
 * fix that is plain ASCII and only uses placeholders its original provides.
 */
class FixTextCoverageTest {

    static Stream<MZTabErrorType> allTypes() {
        return Stream.of(FormatErrorType.getValues(), LogicalErrorType.getValues(),
            CrossCheckErrorType.getValues()).flatMap(Arrays::stream);
    }

    @Test
    void allTypesAreCovered() {
        // + 7 format, 3 logical and 1 cross check types of #250, + 1 logical ProfileMSFDeclared, + 12 upgrade messages (2075-2086)
        // + 1 logical MzTabVersionNotFirst (2087)
        // + 1 logical AssayNameMissing (2088, #336)
        // + 1 format LineNotParsed (1046) + 1 logical ParserFailure (2089)
        // + 1 format JsonUnknownProperty (1047, #284)
        // + 1 format JsonTypeMismatch (1048, #285)
        // + 1 format MTDUnknownKey (1049, #92)
        // + 1 logical NoDatabaseVersion (2091, #403)
        // + 1 format BareIndexReference (1050, #404)
        // + 1 logical NullReliability (2092, #400)
        // + 1 format JoinedReferenceList (1051, #406)
        // + 1 logical DuplicateRowId (2093, #413)
        // + 1 format IntegerBelowMinimum (1052, #415)
        // + 1 logical NegativeCharge (2094, #415)
        // + 1 format OptColumnNameDot (1053, #419)
        // - 23 mzTab 1.0 error types that no code path emits any more (#510)
        assertEquals(164, allTypes().count());
        // + 2 format InfinityValue (1056) and ScientificNotation (1057, #384)
        assertEquals(164, allTypes().count());
        // + 1 format MTDDefineLabelCase (1058, #417)
        // + 1 logical UndeclaredDatabasePrefix (2099, #418)
        // + 1 format ColunitQuantificationColumnWarn (1059), 2 logical MsRunFormatPairing (2100) and ColunitQuantificationColumn (2101) (#421)
        assertEquals(164, allTypes().count());
        assertEquals(164, allTypes().count());
        // + 1 format JoinedReferenceList (1051, #406)
        // + 3 logical AmbiguityCodeRequired, AmbiguityCodeSingleRef, SmeNotReferenced (2095-2097, #382)
        assertEquals(164, allTypes().count());
        // + 2 format ColumnOrder, OptionalColumnNotAtEnd (1054, 1055, #414)
        // + 1 logical RelatedSpectrumUsiInvalid (2102, #389)
        // + 1 logical StudyVariableGroupTypeNotStato (2103, #386)
        // + 1 cross check CvTermNotRepeatable (3026, #456)
        assertEquals(164, allTypes().count());
    }

    @ParameterizedTest
    @MethodSource("allTypes")
    void everyTypeHasACause(MZTabErrorType t) {
        // exported as ValidationMessage.cause (#245)
        String cause = t.getCause();
        assertNotNull(cause, "no _cause_ for code " + t.getCode());
        assertFalse(cause.isBlank(), "blank _cause_ for code " + t.getCode());
    }

    @ParameterizedTest
    @MethodSource("allTypes")
    void everyTypeHasAnAsciiFixThatOnlyUsesKnownPlaceholders(MZTabErrorType t) {
        String fix = t.getFix();
        assertNotNull(fix, "no _fix_ for code " + t.getCode());
        assertFalse(fix.isBlank());
        assertTrue(StandardCharsets.US_ASCII.newEncoder().canEncode(fix),
            "non-ASCII fix for " + t.getCode());
        long params = Pattern.compile("\\{\\w\\}").matcher(t.getOriginal()).results().count();
        Pattern.compile("\\{([^}]*)\\}").matcher(fix).results().map(r -> r.group(1)).forEach(p -> assertTrue(
            p.equals("element") || p.equals("allowed") || (p.matches("\\d") && Integer.parseInt(p) < params),
            "placeholder {" + p + "} not available for code " + t.getCode()));
    }
}
