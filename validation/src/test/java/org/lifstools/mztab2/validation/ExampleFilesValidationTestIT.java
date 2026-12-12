/*
 * Copyright 2018 LIFS Tools Consortium.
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

import org.lifstools.mztab2.cvmapping.CvParameterLookupService;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.model.ValidationMessage.MessageTypeEnum;
import org.lifstools.mztab2.test.utils.ClassPathFile;
import static org.lifstools.mztab2.test.utils.ClassPathFile.GCXGC_MS_EXAMPLE;
import static org.lifstools.mztab2.test.utils.ClassPathFile.LIPIDOMICS_EXAMPLE;
import static org.lifstools.mztab2.test.utils.ClassPathFile.MINIMAL_EXAMPLE;
import static org.lifstools.mztab2.test.utils.ClassPathFile.MOUSELIVER_NEGATIVE;
import static org.lifstools.mztab2.test.utils.ClassPathFile.MOUSELIVER_NEGATIVE_MZTAB_NULL_COLUNIT;
import static org.lifstools.mztab2.test.utils.ClassPathFile.MTBLS263;
import static org.lifstools.mztab2.test.utils.ClassPathFile.STANDARDMIX_NEGATIVE_EXPORTPOSITIONLEVEL;
import static org.lifstools.mztab2.test.utils.ClassPathFile.STANDARDMIX_NEGATIVE_EXPORTSPECIESLEVEL;
import static org.lifstools.mztab2.test.utils.ClassPathFile.STANDARDMIX_POSITIVE_EXPORTPOSITIONLEVEL;
import static org.lifstools.mztab2.test.utils.ClassPathFile.STANDARDMIX_POSITIVE_EXPORTSPECIESLEVEL;
import org.lifstools.mztab2.test.utils.ExtractClassPathFiles;
import static org.lifstools.mztab2.test.utils.ClassPathFile.XCMS_EXAMPLE;
import static org.lifstools.mztab2.test.utils.ClassPathFile.XCMS_MSIO_MTBLS1820_ONLY_SMF_TRIMMED_2_1;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import jakarta.xml.bind.JAXBException;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Tag;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorOverflowException;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;

/**
 * Integration test for semantic validation.
 *
 * @author nilshoffmann
 */
@Slf4j
@Tag("network")
public class ExampleFilesValidationTestIT {

    public static final CvParameterLookupService LOOKUP_SERVICE = new CvParameterLookupService();

    @RegisterExtension
    static final ExtractClassPathFiles EXTRACT_FILES = new ExtractClassPathFiles(
        MTBLS263,
        MOUSELIVER_NEGATIVE,
        MOUSELIVER_NEGATIVE_MZTAB_NULL_COLUNIT,
        STANDARDMIX_NEGATIVE_EXPORTPOSITIONLEVEL,
        STANDARDMIX_NEGATIVE_EXPORTSPECIESLEVEL,
        STANDARDMIX_POSITIVE_EXPORTPOSITIONLEVEL,
        STANDARDMIX_POSITIVE_EXPORTSPECIESLEVEL,
        GCXGC_MS_EXAMPLE,
        LIPIDOMICS_EXAMPLE,
        MINIMAL_EXAMPLE,
        XCMS_EXAMPLE,
        XCMS_MSIO_MTBLS1820_ONLY_SMF_TRIMMED_2_1
    );

    static Stream<Arguments> data() {
        return Stream.of(
            // The semantic Info counts include the three optional study variable
            // group rules (study_variable_group_may, _type_may, _unit_may).
            // The structural/logical counts include Warn-2072 for every mzTab-M
            // 2.0 file (all but MTBLS263, which is 2.1): it is validated by the
            // rules of mzTab-M 2.1.
            // no evidence table: its three rules (ms_level, identification_method,
            // derivatized_form) and id_confidence_measure don't apply. The xcms
            // export has Warn-2072, Warn-2056 (M+S+F), Info-2057 and Error-2059
            // (SML rows without SMF_ID_REFS although an SMF section is present).
            // + 5 Info-3010 for MAY rules on single-valued properties that are
            // null, e.g. ms_run[1]-format (#454)
            Arguments.of(XCMS_EXAMPLE, MZTabErrorType.Level.Info, 4, 19),
            // + 2 Warn-1057 (#384) for the files whose SML and SMF numbers are in
            // scientific notation, e.g. 4.448784E-05; the lipidomics example also
            // has Warn-1041 (whitespace around "|" in publication[1]), Warn-1054
            // and Warn-1055 (columns out of the specification's order, #414)
            // + Info-3010 for derivatized_form and ms_run[n]-hash_method, which no
            // row or element has (#454)
            Arguments.of(LIPIDOMICS_EXAMPLE, MZTabErrorType.Level.Info, 7, 11),
            // + 17 Warn-1041: whitespace around "|" in spectra_ref values
            // + 4 Info-3010 for MAY rules on null properties (#454)
            Arguments.of(MTBLS263, MZTabErrorType.Level.Info, 18, 18),
            // + Info-2094 for the negative charges of the SMF and of the SME table (#415),
            // + 2 Warn-1057 for numbers in scientific notation (#384)
            // + Info-3010 for derivatized_form, which no SME row has (#454)
            Arguments.of(STANDARDMIX_NEGATIVE_EXPORTPOSITIONLEVEL, MZTabErrorType.Level.Info, 6, 9),
            Arguments.of(STANDARDMIX_NEGATIVE_EXPORTSPECIESLEVEL, MZTabErrorType.Level.Info, 6, 9),
            Arguments.of(STANDARDMIX_POSITIVE_EXPORTPOSITIONLEVEL, MZTabErrorType.Level.Info, 4, 9),
            Arguments.of(STANDARDMIX_POSITIVE_EXPORTSPECIESLEVEL, MZTabErrorType.Level.Info, 4, 9),
            // + Info-3010 for ms_run[n]-hash_method (#454)
            Arguments.of(GCXGC_MS_EXAMPLE, MZTabErrorType.Level.Info, 2, 8),
            // Warn-3007 for identification_method and quantification_method,
            // which are user parameters only (#454)
            Arguments.of(GCXGC_MS_EXAMPLE, MZTabErrorType.Level.Warn, 1, 2),
            // Warn-3007 for best_id_confidence_measure and identification_method,
            // which are user parameters only, e.g. [,, exact mass, ] (#454)
            Arguments.of(LIPIDOMICS_EXAMPLE, MZTabErrorType.Level.Warn, 6, 2),
            Arguments.of(LIPIDOMICS_EXAMPLE, MZTabErrorType.Level.Error, 0, 0),
            // The current xcms export (mzTab-M 2.1, profile M+F): 2 Info-2057, as
            // small_molecule-quantification_unit and database[1] are given
            // without the SML and SME sections that need them. The semantic
            // messages are Info-3010 of the optional rules whose fields the file
            // leaves out (sample, instrument, derivatization agent, sample
            // processing, fragmentation method, study variable group); none of
            // its terms is rejected. + 5 Info-3010 for MAY rules on null
            // properties, e.g. ms_run[1]-format (#454)
            Arguments.of(XCMS_MSIO_MTBLS1820_ONLY_SMF_TRIMMED_2_1, MZTabErrorType.Level.Info, 2, 19),
            Arguments.of(XCMS_MSIO_MTBLS1820_ONLY_SMF_TRIMMED_2_1, MZTabErrorType.Level.Warn, 0, 19),
            Arguments.of(XCMS_MSIO_MTBLS1820_ONLY_SMF_TRIMMED_2_1, MZTabErrorType.Level.Error, 0, 19)
        );
    }

    @ParameterizedTest(name = "{index}: semantic validation of ''{0}'' on level ''{1}'' expecting ''{2}'' structural/logical errors and ''{3}'' cross check/semantic errors.")
    @MethodSource("data")
    public void testExamples(ClassPathFile resource, MZTabErrorType.Level validationLevel,
            int expectedStructuralLogicalErrors, int expectedCrossCheckSemanticErrors)
            throws MZTabException, JAXBException {
        testSemanticValidation(EXTRACT_FILES.getBaseDir(), resource,
            validationLevel, expectedStructuralLogicalErrors,
            expectedCrossCheckSemanticErrors);
    }

    List<ValidationMessage> testSemanticValidation(File baseDir,
        ClassPathFile resource,
        MZTabErrorType.Level level,
        Integer expectedErrors, Integer expectedSemanticErrors) throws MZTabException, JAXBException {
        try {
            MzTab mzTab = SemanticTestResources.parseResource(baseDir, resource.fileName(),
                level, expectedErrors);
            assertNotNull(mzTab);
            assertNotNull(mzTab.getMetadata());
            CvMappingValidator validator = CvMappingValidator.of(
                ExampleFilesValidationTestIT.class.getResource(
                    "/mappings/mzTab-M-mapping.xml"), LOOKUP_SERVICE,
                true);
            List<ValidationMessage> messages = validator.validate(mzTab);
            Map<MessageTypeEnum, List<ValidationMessage>> categorizedMessages =
                    messages.stream().collect(Collectors.groupingBy(ValidationMessage::getMessageType));
            log.debug("CategorizedMessages: {}", categorizedMessages);
            MessageTypeEnum mt = MessageTypeEnum.fromValue(level.toString().toLowerCase());
            if (Optional.ofNullable(categorizedMessages.get(mt)).orElse(Collections.emptyList()).size() != expectedSemanticErrors) {
                assertEquals((long) expectedSemanticErrors, (long) messages.size(),
                    String.format("Expected %d semantic errors for level %s, found %d! ValidationMessages: %s",
                        expectedSemanticErrors, level, messages.size(), messages));
            }
            return messages;
        } catch (URISyntaxException ex) {
            log.error("Failed with exception:", ex);
            fail(ex.getMessage());
        } catch (IOException | IndexOutOfBoundsException ex) {
            log.error("Failed with exception:", ex);
            fail(ex.getMessage());
        } catch (MZTabException | MZTabErrorOverflowException | JAXBException e) {
            log.error("Failed with exception:", e);
            throw e;
        }
        return Collections.emptyList();
    }
}
