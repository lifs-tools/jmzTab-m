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

import java.io.IOException;
import java.util.List;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.ValidationMessage;

/**
 * A validation that the upgrade runs on the input and on the output, in addition
 * to the parser's own, for example the semantic validation of the validation module.
 */
@FunctionalInterface
public interface UpgradeCheck {

    /**
     * @param model the parsed file
     * @return all messages of the check, at every level
     * @throws IOException if the check cannot be run
     */
    List<ValidationMessage> check(MzTab model) throws IOException;
}
