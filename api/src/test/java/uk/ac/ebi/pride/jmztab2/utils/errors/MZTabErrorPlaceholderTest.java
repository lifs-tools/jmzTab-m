package uk.ac.ebi.pride.jmztab2.utils.errors;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Values are substituted in one pass over the template: text in a value that
 * looks like a placeholder is kept verbatim and never substituted again.
 */
public class MZTabErrorPlaceholderTest {

    // l_original_NotNULL: Column "{0}" field value does not allow a "null" value.
    private static final MZTabErrorType ONE = LogicalErrorType.NotNULL;
    // l_original_LineOrder: Current line belongs to "{0}" section, "{1}" line can not be displayed here.
    private static final MZTabErrorType TWO = LogicalErrorType.LineOrder;

    @Test
    void valueWithPlaceholderTextIsKeptForSinglePlaceholderTemplate() {
        MZTabError error = assertDoesNotThrow(() -> new MZTabError(ONE, 1, "a{1}b"));
        assertEquals("Column \"a{1}b\" field value does not allow a \"null\" value.", error.getMessage());
    }

    @Test
    void secondPlaceholderGetsSecondValueWhenFirstValueHasPlaceholderText() {
        MZTabError error = new MZTabError(TWO, 1, "x{a}y", "SML");
        assertEquals("Current line belongs to \"x{a}y\" section, \"SML\" line can not be displayed here.", error.getMessage());
    }

    @Test
    void secondValueWithPlaceholderTextIsKept() {
        MZTabError error = new MZTabError(TWO, 1, "MTD", "{_}{0}");
        assertEquals("Current line belongs to \"MTD\" section, \"{_}{0}\" line can not be displayed here.", error.getMessage());
    }

    @Test
    void dollarAndBackslashAreKeptVerbatim() {
        MZTabError error = new MZTabError(TWO, 1, "$1\\n", "\\$0 ${x}");
        assertEquals("Current line belongs to \"$1\\n\" section, \"\\$0 ${x}\" line can not be displayed here.", error.getMessage());
    }

    @Test
    void nullValueBecomesEmpty() {
        assertEquals("Column \"\" field value does not allow a \"null\" value.", new MZTabError(ONE, 1, (String) null).getMessage());
    }

    @Test
    void tooFewValuesStillThrows() {
        ArrayIndexOutOfBoundsException e = assertThrows(ArrayIndexOutOfBoundsException.class, () -> new MZTabError(TWO, 1, "only one"));
        assertTrue(e.getMessage().startsWith("Tried to replace placeholder 2 but only 1 values are available for MZTabError"), e.getMessage());
    }

    @Test
    void extraValuesAreIgnored() {
        assertEquals("Column \"a\" field value does not allow a \"null\" value.", new MZTabError(ONE, 1, "a", "b").getMessage());
    }

    @Test
    public void everyTemplateHasDistinctPlaceholders() {
        // fill gives the k-th placeholder the k-th value, so a template that
        // repeats a placeholder needs more values than it has
        MZTabError error = new MZTabError(LogicalErrorType.MsRunHashMethodNotDefined, -1, "1");
        assertTrue(error.getMessage().contains("ms_run[1]"), error.getMessage());
    }
}
