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
 * How the upgrade runs.
 *
 * @param allowWarnings write the upgraded file even if warnings of the input remain in it
 * @param extraChecks the checks to run on the input and on the output, besides the parser's own
 */
public record UpgradeOptions(boolean allowWarnings, List<UpgradeCheck> extraChecks) {

    /**
     * @param allowWarnings write the upgraded file even if warnings of the input remain in it
     * @param extraChecks the checks to run on the input and on the output, besides the parser's own
     */
    public UpgradeOptions {
        extraChecks = List.copyOf(extraChecks);
    }

    /**
     * @return options that refuse remaining input warnings and run no extra checks
     */
    public static UpgradeOptions defaults() {
        return new UpgradeOptions(false, List.of());
    }
}
