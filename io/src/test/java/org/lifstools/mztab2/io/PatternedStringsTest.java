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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Patterned strings are checked as a whole (#250, round 1): a value that only
 * contains a valid value, e.g. an e-mail address followed by other text, is
 * reported with the code of its field.
 */
public class PatternedStringsTest {

    private static final String BASE_FILE = "/metabolomics/lipidomics-example.mzTab";
    private static final String VERSION_LINE = "MTD\tmzTab-version\t2.0.0-M";
    private static final String FIRST_SPECTRA_REF = "ms_run[1]:controllerType=0 controllerNumber=1 scan=731";
    private static final String PUBLICATION_LINE = "MTD\tpublication[1]\tpubmed:29039908 | doi:10.1021/acs.analchem.7b03576";

    @TempDir
    Path tempDir;

    private MZTabErrorList parse(UnaryOperator<String> change) throws IOException {
        String text;
        try (InputStream is = PatternedStringsTest.class.getResourceAsStream(BASE_FILE)) {
            text = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        String changed = change.apply(text);
        assertTrue(!changed.equals(text), "the change must apply to " + BASE_FILE);
        Path file = tempDir.resolve("variant.mzTab");
        Files.writeString(file, changed, StandardCharsets.UTF_8);
        return new MzTabFileParser(file.toFile()).
            parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1000);
    }

    private static List<MZTabError> ofType(MZTabErrorList errors, MZTabErrorType type) {
        return errors.getErrorList().stream().
            filter(e -> e.getType() == type).
            collect(Collectors.toList());
    }

    private static UnaryOperator<String> afterVersion(String lines) {
        return t -> t.replace(VERSION_LINE, VERSION_LINE + "\n" + lines);
    }

    private static UnaryOperator<String> contact(String key, String value) {
        return afterVersion("MTD\tcontact[1]-name\tJane Doe\n"
            + "MTD\tcontact[1]-affiliation\tExample Institute\n"
            + "MTD\tcontact[1]-" + key + "\t" + value);
    }

    private static UnaryOperator<String> firstSpectraRef(String value) {
        return t -> t.replaceFirst(Pattern.quote(FIRST_SPECTRA_REF), java.util.regex.Matcher.quoteReplacement(value));
    }

    /** Sets the cell of the named column in the first SME row. */
    private static UnaryOperator<String> firstSmeCell(String column, String value) {
        return t -> {
            String[] lines = t.split("\n", -1);
            int index = -1;
            for (int i = 0; i < lines.length; i++) {
                String[] cells = lines[i].split("\t", -1);
                if (cells[0].equals("SEH")) {
                    index = List.of(cells).indexOf(column);
                } else if (cells[0].equals("SME") && index >= 0) {
                    cells[index] = value;
                    lines[i] = String.join("\t", cells);
                    break;
                }
            }
            return String.join("\n", lines);
        };
    }

    private static UnaryOperator<String> publication(String value) {
        return t -> t.replace(PUBLICATION_LINE, "MTD\tpublication[1]\t" + value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"jane@example.org (office)", "jane@example.org, joe@example.org",
        "Contact: jane@example.org"})
    void anEmailWithOtherTextIsInvalid(String email) throws IOException {
        MZTabErrorList errors = parse(contact("email", email));
        assertEquals(1, ofType(errors, FormatErrorType.Email).size(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"jane@example.org", "jane+lab@example.org", "jane.doe@lifs-tools.science"})
    void anEmailAddressIsValid(String email) throws IOException {
        MZTabErrorList errors = parse(contact("email", email));
        assertTrue(ofType(errors, FormatErrorType.Email).isEmpty(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0000000218250097", "https://orcid.org/0000-0002-1825-0097",
        "0000-0002-1825-0097x", "0000-0002-1825-00977"})
    void anOrcidThatIsNotExactlyTheIdIsInvalid(String orcid) throws IOException {
        MZTabErrorList errors = parse(contact("orcid", orcid));
        assertEquals(1, ofType(errors, FormatErrorType.Orcid).size(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0000-0002-1825-0097", "0000-0002-9079-593X"})
    void anOrcidIsValid(String orcid) throws IOException {
        MZTabErrorList errors = parse(contact("orcid", orcid));
        assertTrue(ofType(errors, FormatErrorType.Orcid).isEmpty(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"opt_global_lipid category", "opt_global_lipid_catégory"})
    void anOptColumnNameWithOtherCharactersIsInvalid(String name) throws IOException {
        MZTabErrorList errors = parse(t -> t.replace("\topt_global_lipid_category\t", "\t" + name + "\t"));
        assertEquals(1, ofType(errors, FormatErrorType.OptionalCVParamColumn).size(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"M+H", "[M+H]", "M+H]1+", "[M+H]1+x"})
    void anSmeAdductIonIsCheckedLikeInSmlAndSmf(String adduct) throws IOException {
        // #289
        MZTabErrorList errors = parse(firstSmeCell("adduct_ion", adduct));
        List<MZTabError> mismatches = ofType(errors, FormatErrorType.RegexMismatch);
        assertEquals(1, mismatches.size(), errors.toString());
        assertTrue(mismatches.get(0).getMessage().contains("adduct_ion"), mismatches.get(0).getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"[M+Na]1+", "[M-H]1-", "[M+2Na]2+", "null"})
    void anSmeAdductIonIsValid(String adduct) throws IOException {
        MZTabErrorList errors = parse(firstSmeCell("adduct_ion", adduct));
        assertTrue(ofType(errors, FormatErrorType.RegexMismatch).isEmpty(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"foo " + FIRST_SPECTRA_REF, FIRST_SPECTRA_REF + "|garbage",
        "ms_run[1]:", "ms_run[1]scan=731"})
    void aSpectraRefItemThatIsNotAReferenceIsInvalid(String value) throws IOException {
        MZTabErrorList errors = parse(firstSpectraRef(value));
        assertEquals(1, ofType(errors, FormatErrorType.SpectraRef).size(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {FIRST_SPECTRA_REF + "junk",
        "ms_run[1]:xcontrollerType=0 controllerNumber=1 scan=731"})
    void aSpectraRefThatOnlyContainsTheIdFormatIsInvalid(String value) throws IOException {
        MZTabErrorList errors = parse(firstSpectraRef(value));
        assertEquals(1, ofType(errors, LogicalErrorType.SpectraIdFormatNotValid).size(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"doi:xxxx", "pubmed:abc", "doi:10.1021/acs analchem", "pubmed:029039908",
        "doi:10.12/abc"})
    void aPublicationAccessionThatIsNotADoiOrPubmedIdIsInvalid(String value) throws IOException {
        MZTabErrorList errors = parse(publication(value));
        assertEquals(1, ofType(errors, FormatErrorType.Publication).size(), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"pubmed:29039908|doi:10.1021/acs.analchem.7b03576",
        "doi:10.1002/(SICI)1097-0231(19990115)13:1<1::AID-RCM423>3.0.CO;2-#",
        "doi:10.1000.10/abc"})
    void aPublicationIsValid(String value) throws IOException {
        MZTabErrorList errors = parse(publication(value));
        assertTrue(ofType(errors, FormatErrorType.Publication).isEmpty(), errors.toString());
    }
}
