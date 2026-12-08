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
package org.lifstools.mztab2.io.upgrade;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.lifstools.mztab2.model.ValidationMessage;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * The result of an upgrade.
 *
 * @param status the outcome
 * @param upgradeMessages what the upgrade did and lost, one {@code UpgradeInputWarning}
 * per input warning, one {@code UpgradeRefused} per reason for a refusal, or
 * {@code UpgradeNotNeeded}; line numbers are those of the output
 * @param inputWarnings the output's warnings that the input already had
 * @param blockingMessages the messages that refused the upgrade: the output's errors and
 * its new warnings, or, for an input that cannot be read, the input's errors
 * @param outputMessages all validation messages of the output, empty if it was not checked
 * @param output the written file, empty unless the status is {@link UpgradeStatus#UPGRADED}
 */
public record UpgradeResult(UpgradeStatus status, List<MZTabError> upgradeMessages,
    List<ValidationMessage> inputWarnings, List<ValidationMessage> blockingMessages,
    List<ValidationMessage> outputMessages, Optional<Path> output) {

    /**
     * Copies the lists.
     *
     * @param status the outcome
     * @param upgradeMessages what the upgrade did and lost
     * @param inputWarnings the output's warnings that the input already had
     * @param blockingMessages the messages that refused the upgrade
     * @param outputMessages all validation messages of the output
     * @param output the written file
     */
    public UpgradeResult {
        upgradeMessages = List.copyOf(upgradeMessages);
        inputWarnings = List.copyOf(inputWarnings);
        blockingMessages = List.copyOf(blockingMessages);
        outputMessages = List.copyOf(outputMessages);
    }
}
