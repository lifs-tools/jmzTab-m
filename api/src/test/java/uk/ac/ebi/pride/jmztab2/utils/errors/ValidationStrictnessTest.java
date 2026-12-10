/*
 * Copyright 2026 LIFS Tools Consortium.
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
package uk.ac.ebi.pride.jmztab2.utils.errors;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.model.ValidationMessage.MessageTypeEnum;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType.Level;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Strict validation (#395): which messages fail a validation, for the
 * structural and the semantic messages alike.
 */
class ValidationStrictnessTest {

    private static final MZTabError INFO = new MZTabError(LogicalErrorType.NoSmallMoleculeFeatureSection, 1);
    private static final MZTabError WARN = new MZTabError(LogicalErrorType.NotNULL, 2, "column", "value");
    private static final MZTabError ERROR = new MZTabError(LogicalErrorType.ParserFailure, 3, "IllegalStateException", "cause", "MTD");

    @Test
    void levelsAreOrderedFromInfoToError() {
        assertTrue(Level.Error.isAtLeast(Level.Warn));
        assertTrue(Level.Warn.isAtLeast(Level.Warn));
        assertFalse(Level.Info.isAtLeast(Level.Warn));
        assertTrue(Level.Info.isAtLeast(Level.Info));
        assertFalse(Level.Warn.isAtLeast(Level.Error));
    }

    @Test
    void standardFailsOnErrorsOnlyAndStrictAlsoOnWarnings() {
        assertEquals(Level.Error, ValidationStrictness.STANDARD.failureLevel());
        assertEquals(Level.Warn, ValidationStrictness.STRICT.failureLevel());

        assertFalse(ValidationStrictness.STANDARD.fails(INFO));
        assertFalse(ValidationStrictness.STANDARD.fails(WARN));
        assertTrue(ValidationStrictness.STANDARD.fails(ERROR));

        assertFalse(ValidationStrictness.STRICT.fails(INFO));
        assertTrue(ValidationStrictness.STRICT.fails(WARN));
        assertTrue(ValidationStrictness.STRICT.fails(ERROR));

        assertFalse(ValidationStrictness.STRICT.fails((Level) null), "no level counts as Info");
    }

    @Test
    void semanticMessagesFollowTheSameRule() {
        ValidationMessage info = new ValidationMessage().messageType(MessageTypeEnum.INFO);
        ValidationMessage warn = new ValidationMessage().messageType(MessageTypeEnum.WARN);
        ValidationMessage error = new ValidationMessage().messageType(MessageTypeEnum.ERROR);
        ValidationMessage untyped = new ValidationMessage().messageType(null);
        List<ValidationMessage> messages = Arrays.asList(info, warn, error, untyped, null);

        assertEquals(1, ValidationStrictness.STANDARD.failures(messages));
        assertEquals(2, ValidationStrictness.STRICT.failures(messages));
        assertFalse(ValidationStrictness.STRICT.fails(untyped));
        assertEquals(Level.Warn, ValidationStrictness.levelOf(MessageTypeEnum.WARN));
        assertEquals(Level.Info, ValidationStrictness.levelOf(null));
    }

    @Test
    void aValidationWithWarningsPassesOnlyStandard() throws Exception {
        MZTabErrorList structural = new MZTabErrorList(Level.Info);
        structural.add(INFO);
        structural.add(WARN);
        List<ValidationMessage> semantic = List.of(new ValidationMessage().messageType(MessageTypeEnum.INFO));

        assertFalse(structural.hasErrors());
        assertTrue(structural.hasErrorsOrWarnings());
        assertTrue(ValidationStrictness.STANDARD.passes(structural, semantic));
        assertFalse(ValidationStrictness.STRICT.passes(structural, semantic));
        assertEquals(1, ValidationStrictness.STRICT.failures(structural));
    }

    @Test
    void semanticWarningsAlsoFailAStrictValidation() {
        List<ValidationMessage> semantic = List.of(new ValidationMessage().messageType(MessageTypeEnum.WARN));
        assertTrue(ValidationStrictness.STANDARD.passes(new MZTabErrorList(Level.Info), semantic));
        assertFalse(ValidationStrictness.STRICT.passes(new MZTabErrorList(Level.Info), semantic));
    }

    @Test
    void infosNeverFailAndNothingPasses() throws Exception {
        MZTabErrorList structural = new MZTabErrorList(Level.Info);
        structural.add(INFO);
        assertFalse(structural.hasErrorsOrWarnings());
        assertTrue(ValidationStrictness.STRICT.passes(structural, List.of()));
        assertTrue(ValidationStrictness.STRICT.passes(null, null));
    }

    @Test
    void aListAtLevelErrorHoldsNoWarnings() throws Exception {
        // why a strict validation must collect at Info or Warn
        MZTabErrorList structural = new MZTabErrorList(Level.Error);
        assertFalse(structural.add(WARN));
        assertTrue(ValidationStrictness.STRICT.passes(structural, List.of()));
    }

    @Test
    void aTruncatedValidationNeverPasses() throws Exception {
        // the maximum counts every message the level lets in, infos too
        MZTabErrorList structural = new MZTabErrorList(Level.Info, 1);
        structural.add(INFO);
        assertFalse(structural.isTruncated());
        assertThrows(MZTabErrorOverflowException.class, () -> structural.add(INFO));
        assertTrue(structural.isTruncated());
        assertEquals(0, ValidationStrictness.STRICT.failures(structural));
        assertFalse(ValidationStrictness.STRICT.passes(structural, List.of()));
        assertFalse(ValidationStrictness.STANDARD.passes(structural, List.of()));

        structural.clear();
        assertFalse(structural.isTruncated());
    }

    @Test
    void theLevelOfAValidationGivesItsStrictness() {
        assertEquals(ValidationStrictness.STRICT, ValidationStrictness.forValidationLevel(Level.Info));
        assertEquals(ValidationStrictness.STRICT, ValidationStrictness.forValidationLevel(Level.Warn));
        assertEquals(ValidationStrictness.STANDARD, ValidationStrictness.forValidationLevel(Level.Error));
    }
}
