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
package org.lifstools.mztab2.io;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.setCell;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import org.lifstools.mztab2.model.PublicationItem;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The publication identifiers of mzTab-M 2.1: the types pubmed, doi and uri
 * in lower case, and no whitespace around the "|" and ":" separators, also in
 * spectra_ref (#383).
 */
public class PublicationIdentifiersTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    private MzTabFileParser withPublication(String value) throws IOException {
        return parse(tempDir, insertAfter(resource(GCXGC), "MTD\tmzTab-ID",
            "MTD\tpublication[1]\t" + value));
    }

    /** The warnings and errors, without Warn-2072 for the 2.0 fixture. */
    private static List<MZTabError> warningsAndErrors(MzTabFileParser parser) {
        return TestResources.withoutVersionMismatch(parser.getErrorList()).stream()
            .filter(e -> e.getType().getLevel() != MZTabErrorType.Level.Info)
            .toList();
    }

    @Test
    void uriItemWithAnAbsoluteUriIsValid() throws IOException {
        MzTabFileParser parser = withPublication(
            "pubmed:21063943|uri:https://example.org/paper/1");

        assertEquals(List.of(), warningsAndErrors(parser));
        List<PublicationItem> items = parser.getMZTabFile().getMetadata()
            .getPublication().get(0).getPublicationItems();
        assertEquals(2, items.size());
        assertEquals(PublicationItem.TypeEnum.URI, items.get(1).getType());
        assertEquals("https://example.org/paper/1", items.get(1).getAccession());
    }

    @ParameterizedTest
    @ValueSource(strings = {"uri:paper/1", "uri:example.org/paper 1"})
    void uriItemWithoutAnAbsoluteUriIsAnInvalidPublication(String value)
        throws IOException {
        MZTabError e = single(withPublication(value), FormatErrorType.Publication);
        assertEquals("publication[1]", e.getLocation().getMetadataKey());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUBMED:21063943", "DOI:10.1007/978-1-60761-987-1_6",
        "pubmed:21063943|Doi:10.1007/978-1-60761-987-1_6", "URI:https://example.org/paper/1"})
    void upperCaseTypeIsAnInvalidPublication(String value) throws IOException {
        MZTabError e = single(withPublication(value), FormatErrorType.Publication);
        assertEquals("publication[1]", e.getLocation().getMetadataKey());
        assertEquals(MZTabErrorType.Level.Error, e.getType().getLevel());
    }

    @ParameterizedTest
    @ValueSource(strings = {"pubmed:21063943 | doi:10.1007/978-1-60761-987-1_6",
        "pubmed:21063943 |doi:10.1007/978-1-60761-987-1_6",
        "pubmed:21063943| doi:10.1007/978-1-60761-987-1_6"})
    void whitespaceAroundTheBarIsAWarning(String value) throws IOException {
        MzTabFileParser parser = withPublication(value);

        MZTabError e = single(parser, FormatErrorType.ValueWhitespace);
        assertEquals("publication[1]", e.getLocation().getMetadataKey());
        assertTrue(e.getMessage().contains("around \"|\""), e.getMessage());
        assertEquals(List.of(e), warningsAndErrors(parser));
        assertEquals(2, parser.getMZTabFile().getMetadata().getPublication()
            .get(0).getPublicationItems().size());
    }

    @Test
    void whitespaceAfterTheColonStaysAWarning() throws IOException {
        MzTabFileParser parser = withPublication("pubmed: 21063943");

        single(parser, FormatErrorType.ValueWhitespace);
        assertEquals(List.of(), errorsOf(parser, FormatErrorType.Publication));
    }

    @Test
    void whitespaceAroundTheBarOfASpectraRefIsAWarning() throws IOException {
        String file = setCell(resource(GCXGC), "SME\t1\t", "spectra_ref",
            "ms_run[1]:scan=8 | ms_run[1]:scan=9");

        MzTabFileParser parser = parse(tempDir, file);

        MZTabError e = single(parser, FormatErrorType.ValueWhitespace);
        assertEquals("spectra_ref", e.getLocation().getColumn());
        assertTrue(e.getMessage().contains("around \"|\""), e.getMessage());
        assertEquals(List.of(e), warningsAndErrors(parser));
    }
}
