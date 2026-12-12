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
package org.lifstools.mztab2.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.lifstools.mztab2.test.utils.ClassPathFile.OFFICIAL_PROFILE_MFE;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.cvmapping.CvParameterLookupService;
import org.lifstools.mztab2.cvmapping.local.Downloader;
import org.lifstools.mztab2.cvmapping.local.LookupPolicy;
import org.lifstools.mztab2.cvmapping.local.LookupPolicy.Source;
import org.lifstools.mztab2.cvmapping.local.OlsCurrentReleaseSource;
import org.lifstools.mztab2.cvmapping.local.PreferredResources;
import org.lifstools.mztab2.cvmapping.local.VocabularyCache;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.model.CV;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.SampleProcessing;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.test.utils.ExtractClassPathFiles;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import uk.ac.ebi.pride.utilities.ols.web.service.client.OLSClient;

/**
 * Which terms the rules of the bundled mzTab-M 2.1 mapping accept, looked up
 * in the vocabulary releases themselves, as the CLI does by default
 * (lifs-tools/jmzTab-m#377, HUPO-PSI/mzTab-M#242). Downloads OBI, CHMO, MSIO
 * and PSI-MS releases, so it is a network test.
 */
@Tag("network")
public class MappingRuleTermsTest {

    @RegisterExtension
    static final ExtractClassPathFiles FILES = new ExtractClassPathFiles(OFFICIAL_PROFILE_MFE);

    private static final URL MAPPING = CvMappingValidator.class.getResource("/mappings/mzTab-M-mapping.xml");

    /** One cache for all tests of the class, so each release is downloaded once. */
    @TempDir
    static Path cache;

    @Test
    public void sampleProcessingAcceptsMaterialProcessingExtractionAndSeparationTerms() throws Exception {
        MzTab mzTab = fixture();
        mzTab.getMetadata()
            .addCvItem(cv("OBI", "Ontology for Biomedical Investigations", "2026-11-03",
                "http://purl.obolibrary.org/obo/obi.owl"))
            .addCvItem(cv("CHMO", "Chemical Methods Ontology", "2026-10-26",
                "http://purl.obolibrary.org/obo/chmo.owl"));
        List<Parameter> terms = List.of(
            // CHMO: under CHMO:0001577 extraction and CHMO:0000999 separation method
            param("CHMO", "CHMO:0001600", "liquid-liquid extraction"),
            param("CHMO", "CHMO:0001583", "solid-phase extraction"),
            param("CHMO", "CHMO:0001009", "high-performance liquid chromatography"),
            // OBI: under COB:0000110 material processing
            param("OBI", "OBI:0302884", "extraction"),
            // MSIO: under the transitional root OBI:0000094
            param("MSIO", "MSIO:0000148", "high performance liquid chromatography"),
            param("MSIO", "MSIO:0000146", "centrifugation"),
            // not material processing: under COB:0000035 (process), not COB:0000110
            param("OBI", "OBI:0001952", "flash freezing"),
            param("OBI", "OBI:0302893", "storage"));
        mzTab.getMetadata().setSampleProcessing(null);
        for (int i = 0; i < terms.size(); i++) {
            mzTab.getMetadata().addSampleProcessingItem(
                new SampleProcessing().id(i + 1).addSampleProcessingItem(terms.get(i)));
        }

        List<ValidationMessage> messages = validate(mzTab);

        assertEquals(Set.of("OBI:0001952", "OBI:0302893"),
            rejected(messages, "sample_processing_may", terms), messages::toString);
    }

    @Test
    public void identificationMethodAcceptsSearchTypes() throws Exception {
        List<Parameter> terms = List.of(
            // children of MS:1001080 search type
            param("MS", "MS:1001083", "ms-ms search"),
            param("MS", "MS:1001031", "spectral library search"),
            param("MS", "MS:1001081", "pmf search"),
            // MS:1001060 quality estimation method details: the accession the
            // bundled mapping had for "search type" before #471
            param("MS", "MS:1001060", "quality estimation method details"));
        Set<String> rejected = new TreeSet<>();
        // one term per file: the rule is XOR, and its scope (one SME row) is
        // not evaluated yet (#455), so different terms in different rows would
        // count as several terms
        for (Parameter term : terms) {
            MzTab mzTab = fixture();
            mzTab.getSmallMoleculeEvidence().forEach(sme -> sme.identificationMethod(term));
            List<ValidationMessage> messages = validate(mzTab);
            rejected.addAll(rejected(messages, "identification_method_must", List.of(term)));
        }

        assertEquals(Set.of("MS:1001060"), rejected);
    }

    @Test
    public void msLevelAcceptsTheMsLevelTermItself() throws Exception {
        // the fixture's SME rows have [MS, MS:1000511, ms level, 2], as the
        // specification's SME example
        MzTab mzTab = fixture();
        List<Parameter> terms = mzTab.getSmallMoleculeEvidence().stream()
            .map(SmallMoleculeEvidence::getMsLevel).toList();

        List<ValidationMessage> messages = validate(mzTab);

        assertEquals(Set.of(), rejected(messages, "ms_level_must", terms), messages::toString);
    }

    private static MzTab fixture() throws IOException {
        File file = new File(FILES.getBaseDir(), OFFICIAL_PROFILE_MFE.fileName());
        MzTabFileParser parser = new MzTabFileParser(file);
        parser.parse(OutputStream.nullOutputStream(), MZTabErrorType.Level.Info, 500);
        MzTab mzTab = parser.getMZTabFile();
        assertNotNull(mzTab, () -> parser.getErrorList().toString());
        return mzTab;
    }

    private static List<ValidationMessage> validate(MzTab mzTab) throws Exception {
        VocabularyCache vocabularies = new VocabularyCache(cache, Downloader.http(Duration.ofMinutes(5)), false,
            null);
        LookupPolicy policy = new LookupPolicy(Source.LOCAL, true, vocabularies, PreferredResources.defaults(),
            new OlsCurrentReleaseSource(new OLSClient(CvParameterLookupService.defaultConfig())));
        return CvMappingValidator.of(CvMappingValidator.readMapping(MAPPING), mzTab, policy, true)
            .validate(mzTab);
    }

    /** The accessions of the given terms that the rule does not allow (Info-3005 or Error-3005). */
    private static Set<String> rejected(List<ValidationMessage> messages, String ruleId, List<Parameter> terms) {
        List<ValidationMessage> notAllowed = messages.stream()
            .filter(m -> ruleId.equals(m.getRuleId()) && m.getCode().contains("-3005]")).toList();
        return terms.stream().map(Parameter::getCvAccession)
            .filter(accession -> notAllowed.stream().anyMatch(m -> m.getMessage().contains(" " + accession + ",")))
            .collect(Collectors.toCollection(TreeSet::new));
    }

    private static CV cv(String label, String fullName, String version, String uri) {
        return new CV().label(label).fullName(fullName).version(version).uri(URI.create(uri));
    }

    private static Parameter param(String cvLabel, String accession, String name) {
        return new Parameter().cvLabel(cvLabel).cvAccession(accession).name(name);
    }
}
