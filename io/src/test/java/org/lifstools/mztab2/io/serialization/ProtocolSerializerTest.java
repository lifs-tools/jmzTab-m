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
package org.lifstools.mztab2.io.serialization;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.lifstools.mztab2.io.AbstractSerializerTest;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.ExtendedParameter;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.Protocol;
import static org.junit.jupiter.api.Assertions.*;

/**
 * TSV form of protocol[n] and assay[n]-protocol_refs (mzTab-M 2.1, #253).
 */
public class ProtocolSerializerTest extends AbstractSerializerTest {

    private static final Parameter MASS_SPECTROMETRY = new Parameter().cvLabel("CHMO").
        cvAccession("CHMO:0000470").name("mass spectrometry").value(null);

    private static void assertHasLine(String text, String line) {
        assertTrue(text.lines().anyMatch(line::equals), "no line '" + line + "' in\n" + text);
    }

    @Test
    public void aProtocolIsWrittenWithAllItsProperties() throws Exception {
        Protocol protocol = new Protocol().id(1).name("Mass Spectrometry").
            type(MASS_SPECTROMETRY).
            description("Eluting compounds were detected").
            addParametersItem(new ExtendedParameter().cvLabel("MS").
                cvAccession("MS:1000008").name("ionization type").
                valueParameter(new Parameter().cvLabel("MS").cvAccession("MS:1000073").
                    name("electrospray ionization").value(null))).
            addParametersItem(new ExtendedParameter().name("spray voltage").value("3.5 kV"));
        String text = serializeSingle(metaDataWriter(), new Metadata().addProtocolItem(protocol));
        assertHasLine(text, "MTD\tprotocol[1]-name\tMass Spectrometry");
        assertHasLine(text, "MTD\tprotocol[1]-type\t[CHMO, CHMO:0000470, mass spectrometry, ]");
        assertHasLine(text, "MTD\tprotocol[1]-description\tEluting compounds were detected");
        assertHasLine(text, "MTD\tprotocol[1]-parameters\t"
            + "[MS, MS:1000008, ionization type, [MS, MS:1000073, electrospray ionization, ]]"
            + "|[, , spray voltage, 3.5 kV]");
    }

    @Test
    public void optionalPropertiesWithoutValuesAreNotWritten() throws Exception {
        Protocol protocol = new Protocol().id(2).name("measurement").type(MASS_SPECTROMETRY);
        String text = serializeSingle(metaDataWriter(), new Metadata().addProtocolItem(protocol));
        assertHasLine(text, "MTD\tprotocol[2]-name\tmeasurement");
        assertFalse(text.contains("protocol[2]-description"), text);
        assertFalse(text.contains("protocol[2]-parameters"), text);
    }

    @Test
    public void protocolRefsAreWrittenSortedOnOneLine() throws Exception {
        Protocol p1 = new Protocol().id(1).name("extraction").type(MASS_SPECTROMETRY);
        Protocol p2 = new Protocol().id(2).name("measurement").type(MASS_SPECTROMETRY);
        MsRun run = new MsRun().id(1).location(URI.create("file:///data/run1.mzML"));
        Assay assay = new Assay().id(1).name("assay 1").addMsRunRefItem(run).
            addProtocolRefsItem(p2).addProtocolRefsItem(p1);
        Assay noRefs = new Assay().id(2).name("assay 2").addMsRunRefItem(run);
        String text = serializeSingle(metaDataWriter(), new Metadata().addMsRunItem(run).
            addProtocolItem(p1).addProtocolItem(p2).addAssayItem(assay).addAssayItem(noRefs));
        assertHasLine(text, "MTD\tassay[1]-protocol_refs\tprotocol[1]|protocol[2]");
        assertFalse(text.contains("assay[2]-protocol_refs"), text);
    }
}
