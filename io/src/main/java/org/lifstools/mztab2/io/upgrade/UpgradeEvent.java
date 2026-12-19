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

import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Something the upgrade did or noticed.
 *
 * @param type the message type
 * @param anchor the line the event relates to, may be {@code null}
 * @param args the message arguments. For {@code UpgradeFactorsRemoved} and
 * {@code UpgradeNullFactors} the last argument is the output line number of the
 * anchor line; the rules cannot know it, since later rules insert lines, so they
 * leave it empty and the upgrader fills it in when it resolves the events.
 */
public record UpgradeEvent(MZTabErrorType type, @jakarta.annotation.Nullable Line anchor, String... args) {
}
