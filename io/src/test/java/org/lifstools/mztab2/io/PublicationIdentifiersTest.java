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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.lifstools.mztab2.io.FixtureEdits.errorsOf;
import static org.lifstools.mztab2.io.FixtureEdits.insertAfter;
import static org.lifstools.mztab2.io.FixtureEdits.parse;
import static org.lifstools.mztab2.io.FixtureEdits.resource;
import static org.lifstools.mztab2.io.FixtureEdits.single;
import org.lifstools.mztab2.model.PublicationItem;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * The publication types of mzTab-M 2.0, "pubmed:" and "doi:": another case is
 * read with a warning (#383).
 */
public class PublicationIdentifiersTest {

    private static final String GCXGC = "/metabolomics/gcxgc-ms-example.mztab";

    @TempDir
    Path tempDir;

    private MzTabFileParser withPublication(String value) throws IOException {
        return parse(tempDir, insertAfter(resource(GCXGC), "MTD\tmzTab-ID",
            "MTD\tpublication[1]\t" + value));
    }

    private static List<MZTabError> warningsAndErrors(MzTabFileParser parser) {
        return parser.getErrorList().getErrorList().stream()
            .filter(e -> e.getType().getLevel() != MZTabErrorType.Level.Info)
            .toList();
    }

    @Test
    void lowerCaseTypesAreValid() throws IOException {
        MzTabFileParser parser = withPublication(
            "pubmed:21063943|doi:10.1007/978-1-60761-987-1_6");

        assertEquals(List.of(), warningsAndErrors(parser));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUBMED:21063943", "DOI:10.1007/978-1-60761-987-1_6",
        "pubmed:21063943|Doi:10.1007/978-1-60761-987-1_6",
        "PubMed:21063943|DOI:10.1007/978-1-60761-987-1_6"})
    void anotherCaseIsReadWithAWarning(String value) throws IOException {
        MzTabFileParser parser = withPublication(value);

        MZTabError e = single(parser, LogicalErrorType.PublicationTypeCase);
        assertEquals(MZTabErrorType.Level.Warn, e.getType().getLevel());
        assertEquals(List.of(e), warningsAndErrors(parser));
        List<PublicationItem> items = parser.getMZTabFile().getMetadata()
            .getPublication().get(0).getPublicationItems();
        assertEquals(value.split("\\|").length, items.size());
    }

    @Test
    void theWarningNamesTheTypeAsWrittenAndRead() throws IOException {
        MZTabError e = single(withPublication("DOI:10.1007/978-1-60761-987-1_6"),
            LogicalErrorType.PublicationTypeCase);

        assertEquals("[Warn-2098] line 4: \"MTD\tpublication[1]\" value "
            + "\"DOI:10.1007/978-1-60761-987-1_6\" writes the publication type \"DOI\" "
            + "not in lower case; it was read as \"doi\".", e.toString().trim());
    }

    @Test
    void aUriItemIsNotAPublicationOfMzTabM20() throws IOException {
        // mzTab-M 2.0 has only pubmed: and doi:; uri: is new in 2.1
        MzTabFileParser parser = withPublication("uri:https://example.org/paper/1");

        single(parser, FormatErrorType.Publication);
        assertEquals(List.of(), errorsOf(parser, LogicalErrorType.PublicationTypeCase));
    }
}
