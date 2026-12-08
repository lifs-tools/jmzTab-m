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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.lifstools.mztab2.model.MzTabProfile;
import static org.junit.jupiter.api.Assertions.*;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;

class MetadataRulesTest {

    @TempDir
    Path dir;

    private UpgradeFacts facts(boolean s, boolean f, boolean e, MzTabProfile declared) {
        return new UpgradeFacts(s, f, e, declared, new TreeMap<>(), false, 0, new java.util.TreeSet<>());
    }

    private UpgradeDocument doc(String content) throws IOException {
        Path p = dir.resolve("in.mztab");
        Files.write(p, content.getBytes(StandardCharsets.UTF_8));
        return UpgradeDocument.read(p);
    }

    private String written(UpgradeDocument d) throws IOException {
        Path p = dir.resolve("out.mztab");
        d.write(p);
        return Files.readString(p, StandardCharsets.UTF_8);
    }

    @Test
    void bumpsVersion() throws IOException {
        UpgradeDocument d = doc("MTD\tmzTab-version\t2.0.0-M\nMTD\tmzTab-ID\tx\n");
        List<UpgradeEvent> events = new ArrayList<>();
        new VersionRule().apply(d, facts(false, false, false, null), events);
        assertEquals("MTD\tmzTab-version\t2.1.0-M\nMTD\tmzTab-ID\tx\n", written(d));
        assertEquals(1, events.size());
        assertSame(LogicalErrorType.UpgradeVersion, events.get(0).type());
        assertArrayEquals(new String[]{"2.0.0-M", "2.1.0-M"}, events.get(0).args());
        assertSame(d.lines().get(0), events.get(0).anchor());
    }

    @Test
    void movesVersionToFirstMtdLineBehindComments() throws IOException {
        UpgradeDocument d = doc("COM\tc\r\nMTD\tmzTab-ID\tx\r\nMTD\tmzTab-version\t2.0.0-M");
        List<UpgradeEvent> events = new ArrayList<>();
        new VersionRule().apply(d, facts(false, false, false, null), events);
        assertEquals("COM\tc\r\nMTD\tmzTab-version\t2.1.0-M\r\nMTD\tmzTab-ID\tx", written(d));
        assertEquals(2, events.size());
        assertSame(LogicalErrorType.UpgradeVersion, events.get(0).type());
        assertSame(LogicalErrorType.UpgradeVersionMoved, events.get(1).type());
        assertSame(d.lines().get(1), events.get(1).anchor());
    }

    @ParameterizedTest
    @CsvSource({
        "false,false,false,M,''",
        "true,false,false,M+S,''",
        "false,true,false,M+F,''",
        "false,true,true,M+F+E,''",
        "true,true,false,M+S+F,' The profile M+S+F is permitted but discouraged.'",
        "true,true,true,M+S+F+E,''"})
    void addsInferredProfilePerCombination(boolean s, boolean f, boolean e, String profile, String note)
        throws IOException {
        UpgradeDocument d = doc("MTD\tmzTab-version\t2.1.0-M\nMTD\tmzTab-ID\tx\n");
        List<UpgradeEvent> events = new ArrayList<>();
        UpgradeFacts in = facts(s, f, e, null);
        assertSame(in, new ProfileRule().apply(d, in, events));
        assertEquals("MTD\tmzTab-version\t2.1.0-M\nMTD\tmzTab-profile\t" + profile + "\nMTD\tmzTab-ID\tx\n",
            written(d));
        assertEquals(1, events.size());
        assertSame(LogicalErrorType.UpgradeProfile, events.get(0).type());
        assertArrayEquals(new String[]{profile, note}, events.get(0).args());
        assertSame(d.lines().get(1), events.get(0).anchor());
    }

    @Test
    void keepsDeclaredProfile() throws IOException {
        String in = "MTD\tmzTab-version\t2.1.0-M\nMTD\tmzTab-profile\tM+S\n";
        UpgradeDocument d = doc(in);
        List<UpgradeEvent> events = new ArrayList<>();
        new ProfileRule().apply(d, facts(true, false, false, MzTabProfile.M_S), events);
        assertEquals(in, written(d));
        assertTrue(events.isEmpty());
    }

    @Test
    void addsNothingForProhibitedCombination() throws IOException {
        String in = "MTD\tmzTab-version\t2.1.0-M\n";
        UpgradeDocument d = doc(in);
        List<UpgradeEvent> events = new ArrayList<>();
        new ProfileRule().apply(d, facts(false, false, true, null), events);
        assertEquals(in, written(d));
        assertTrue(events.isEmpty());
    }
}
