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
import org.lifstools.mztab2.io.validators.MzTabProfileValidator;
import org.lifstools.mztab2.model.MzTabProfile;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;

/**
 * R2: adds the mzTab-profile line, inferred from the sections present, right
 * after the mzTab-version line. Nothing is added if a profile is declared or
 * if the sections present match no permitted profile.
 */
public final class ProfileRule implements UpgradeRule {

    @Override
    public UpgradeFacts apply(UpgradeDocument doc, UpgradeFacts facts, List<UpgradeEvent> events) {
        if (facts.declaredProfile() != null) {
            return facts;
        }
        MzTabProfile profile = MzTabProfileValidator.inferProfile(
            facts.hasSmlRows(), facts.hasSmfRows(), facts.hasSmeRows());
        Line version = doc.mtd("mzTab-version").orElse(null);
        if (profile == null || version == null) {
            return facts;
        }
        Line added = doc.insertAfter(version, "MTD\tmzTab-profile\t" + profile.getValue());
        String note = profile == MzTabProfile.M_S_F ? " The profile M+S+F is permitted but discouraged." : "";
        events.add(new UpgradeEvent(LogicalErrorType.UpgradeProfile, added, profile.getValue(), note));
        return facts;
    }
}
