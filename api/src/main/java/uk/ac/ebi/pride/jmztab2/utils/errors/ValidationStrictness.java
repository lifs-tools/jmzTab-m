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

import java.util.Collection;
import java.util.Objects;
import org.lifstools.mztab2.model.ValidationMessage;

/**
 * Which validation messages fail a validation, applied in the same way to the
 * messages of the structural validation ({@link MZTabError}, collected in an
 * {@link MZTabErrorList}) and to those of the semantic validation
 * ({@link ValidationMessage}).
 * <p>
 * {@link #STRICT} is meant for repositories and other consumers that require
 * strict adherence to the format and to the semantic validation profile: a
 * file with a warning fails, as a file with an error does. Info messages never
 * fail a validation. The messages themselves are not changed: a warning stays
 * a warning, with its code, in every report.
 * </p>
 * <p>
 * Example:
 * </p>
 * <pre>{@code
 * MzTabFileParser parser = new MzTabFileParser(file);
 * // Info or Warn: a list created at level Error drops the warnings
 * MZTabErrorList structural = parser.parse(System.err, MZTabErrorType.Level.Info);
 * List<ValidationMessage> semantic = ...; // e.g. from CvMappingValidator, or empty
 * boolean accepted = ValidationStrictness.STRICT.passes(structural, semantic);
 * }</pre>
 * <p>
 * A validation that stopped at the maximum number of messages
 * ({@link MZTabErrorList#isTruncated()}) does not pass, whatever its
 * messages are: the rest of the file was not validated. The maximum counts
 * every message that the list's level lets in, also infos and warnings.
 * </p>
 * <p>
 * The command line interface uses {@link #STRICT} with {@code --strict}, and
 * also at its validation levels Info (the default) and Warn; with
 * {@code -l Error} (and without {@code --strict}) it uses {@link #STANDARD}.
 * </p>
 */
public enum ValidationStrictness {

    /** Only errors fail a validation; warnings and infos do not. */
    STANDARD(MZTabErrorType.Level.Error),

    /** Errors and warnings fail a validation; infos do not. */
    STRICT(MZTabErrorType.Level.Warn);

    private final MZTabErrorType.Level failureLevel;

    ValidationStrictness(MZTabErrorType.Level failureLevel) {
        this.failureLevel = failureLevel;
    }

    /**
     * The least severe level that fails a validation: Error for
     * {@link #STANDARD}, Warn for {@link #STRICT}.
     *
     * @return the failure level
     */
    public MZTabErrorType.Level failureLevel() {
        return failureLevel;
    }

    /**
     * The strictness that fails a validation on the messages that a
     * validation at the given level collects, as the command line interface
     * does without {@code --strict}: {@link #STANDARD} for Error, else
     * {@link #STRICT}.
     *
     * @param validationLevel the level of the validation, not null
     * @return the strictness
     */
    public static ValidationStrictness forValidationLevel(MZTabErrorType.Level validationLevel) {
        Objects.requireNonNull(validationLevel, "validationLevel");
        return validationLevel == MZTabErrorType.Level.Error ? STANDARD : STRICT;
    }

    /**
     * Whether a message of the given level fails a validation.
     *
     * @param level the level of a message; null counts as Info
     * @return true if the message fails the validation
     */
    public boolean fails(MZTabErrorType.Level level) {
        return level != null && level.isAtLeast(failureLevel);
    }

    /**
     * Whether a message of the structural validation fails a validation.
     *
     * @param error the message, not null
     * @return true if the message fails the validation
     */
    public boolean fails(MZTabError error) {
        return fails(error.getType().getLevel());
    }

    /**
     * Whether a message of the semantic validation fails a validation.
     *
     * @param message the message, not null
     * @return true if the message fails the validation
     */
    public boolean fails(ValidationMessage message) {
        return fails(levelOf(message.getMessageType()));
    }

    /**
     * The number of messages of the structural validation that fail a
     * validation.
     *
     * @param errors the messages; null counts as none
     * @return the number of failing messages
     */
    public long failures(MZTabErrorList errors) {
        if (errors == null) {
            return 0;
        }
        return errors.getErrorList().stream().filter(this::fails).count();
    }

    /**
     * The number of messages of the semantic validation that fail a
     * validation.
     *
     * @param messages the messages; null counts as none
     * @return the number of failing messages
     */
    public long failures(Collection<ValidationMessage> messages) {
        if (messages == null) {
            return 0;
        }
        return messages.stream().filter(Objects::nonNull).filter(this::fails).count();
    }

    /**
     * Whether a validation passes: no message of the structural and of the
     * semantic validation fails it, and the structural validation was not
     * stopped at its maximum number of messages
     * ({@link MZTabErrorList#isTruncated()}).
     *
     * @param structural the messages of the structural validation; null
     * counts as none
     * @param semantic the messages of the semantic validation; null counts as
     * none
     * @return true if the validation passes
     */
    public boolean passes(MZTabErrorList structural, Collection<ValidationMessage> semantic) {
        return (structural == null || !structural.isTruncated())
            && failures(structural) == 0 && failures(semantic) == 0;
    }

    /**
     * The level of a semantic message type; null counts as Info.
     *
     * @param type the message type
     * @return the level
     */
    public static MZTabErrorType.Level levelOf(ValidationMessage.MessageTypeEnum type) {
        if (type == null) {
            return MZTabErrorType.Level.Info;
        }
        return switch (type) {
            case ERROR -> MZTabErrorType.Level.Error;
            case WARN -> MZTabErrorType.Level.Warn;
            case INFO -> MZTabErrorType.Level.Info;
        };
    }
}
