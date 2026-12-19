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

import java.util.List;

/**
 * How the upgrade runs. By default, warnings of the input that remain in the output
 * refuse the upgrade, except the layout and number-form warnings that
 * {@link MzTabUpgrader} exempts (#472).
 *
 * @param allowWarnings write the upgraded file even if warnings of the input remain in it
 * @param extraChecks the checks to run on the input and on the output, besides the parser's own
 * @param strict exempt no warning: every warning of the input that remains refuses the
 * upgrade, the layout and number-form warnings included (#472); cannot be combined
 * with {@code allowWarnings}
 */
public record UpgradeOptions(boolean allowWarnings, List<UpgradeCheck> extraChecks, boolean strict) {

    /**
     * @param allowWarnings write the upgraded file even if warnings of the input remain in it
     * @param extraChecks the checks to run on the input and on the output, besides the parser's own
     * @param strict exempt no warning of the input; cannot be combined with {@code allowWarnings}
     * @throws IllegalArgumentException if both {@code allowWarnings} and {@code strict} are set
     */
    public UpgradeOptions {
        if (allowWarnings && strict) {
            throw new IllegalArgumentException("allowWarnings and strict cannot be combined");
        }
        extraChecks = List.copyOf(extraChecks);
    }

    /**
     * Options for a non-strict upgrade.
     *
     * @param allowWarnings write the upgraded file even if warnings of the input remain in it
     * @param extraChecks the checks to run on the input and on the output, besides the parser's own
     */
    public UpgradeOptions(boolean allowWarnings, List<UpgradeCheck> extraChecks) {
        this(allowWarnings, extraChecks, false);
    }

    /**
     * @return options that refuse remaining input warnings, except the exempted layout
     * and number-form warnings, and run no extra checks
     */
    public static UpgradeOptions defaults() {
        return new UpgradeOptions(false, List.of());
    }
}
