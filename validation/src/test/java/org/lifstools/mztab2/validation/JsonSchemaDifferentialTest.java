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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.path.PathType;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.io.json.MzTabJsonWriter;
import org.lifstools.mztab2.model.MzTab;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Differential check 5 of #292: the JSON this project writes for its
 * example files must validate against the JSON Schema of the HUPO-PSI
 * mzTab-M specification. This checks conformance to the specification,
 * not only internal consistency, and is how the broken SMF adduct pattern
 * was found (HUPO-PSI/mzTab-M#168, #289).
 *
 * <p>The schema is vendored in {@code src/test/resources/schema} (see its
 * README) so that this test runs offline and deterministically. It covers
 * the example files that declare mzTab-version 2.1.0-M; the 2.0 files are
 * out of scope of the 2.1 schema.</p>
 *
 * <p>Findings are a first batch to triage (#292): a mismatch means either
 * the writer, the model annotations, or the specification's schema is
 * wrong, and which one is a specification question, not something this
 * test decides.</p>
 *
 * <p>Limitation: the HUPO-PSI schema uses custom keywords the validator
 * does not know ({@code allow_multiple}, {@code column_value_field},
 * {@code ignore}, {@code list_concatenation_str}, {@code multiple_columns},
 * {@code mztab_example}, {@code non_indexed_list_value},
 * {@code object_level_value}, {@code referenced_field_name},
 * {@code referenced_section}, {@code validation_policy}). It logs an
 * {@code UnknownKeywordFactory} warning for each at schema load and skips
 * whatever is expressed only through them, so this test cannot catch
 * violations of those keywords — it checks the standard JSON Schema
 * keywords only. A conformance check, not a complete one.</p>
 */
public class JsonSchemaDifferentialTest {

    private static final String SCHEMA_RESOURCE = "/schema/mzTab_2_1-M.json";

    /** The vendored HUPO-PSI schema, loaded once for all test cases. */
    private static final Schema SCHEMA = loadSchema();

    /**
     * The example files that declare mzTab-version 2.1.0-M, by resource
     * name in the test-utils jar under /metabolomics/.
     */
    static Stream<String> examples2_1() {
        return Stream.of(
            "all-features-2.1.mztab",
            "example_study_variable_group.mztab",
            "masster-mtbls39-trimmed-2.1.mztab",
            "msf-feature-alignment-2.1.mztab",
            "MTBLS263.mztab",
            "official-profile-m.mztab",
            "official-profile-mf.mztab",
            "official-profile-mfe.mztab",
            "official-profile-ms.mztab",
            "xcms-msio-0.0.11-MTBLS1820-onlySMF-trimmed-2.1.mztab");
    }

    @TempDir
    Path tempDir;

    private static Schema loadSchema() {
        try (InputStream in = JsonSchemaDifferentialTest.class.
            getResourceAsStream(SCHEMA_RESOURCE)) {
            assertNotNull(in, "missing " + SCHEMA_RESOURCE);
            SchemaRegistryConfig config = SchemaRegistryConfig.builder()
                .pathType(PathType.JSON_POINTER)
                .locale(Locale.ENGLISH)
                .build();
            return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaRegistryConfig(config)).getSchema(in);
        } catch (IOException e) {
            throw new IllegalStateException("cannot read " + SCHEMA_RESOURCE, e);
        }
    }

    private File extract(String resourceName) throws IOException {
        try (InputStream in = getClass().getResourceAsStream(
            "/metabolomics/" + resourceName)) {
            assertNotNull(in, "missing test resource " + resourceName);
            File file = tempDir.resolve(resourceName).toFile();
            Files.copy(in, file.toPath());
            return file;
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("examples2_1")
    public void writtenJsonValidatesAgainstHupoPsiSchema(String example) throws Exception {
        MzTabFileParser parser = new MzTabFileParser(extract(example));
        MZTabErrorList parseErrors = parser.parse(System.err,
            MZTabErrorType.Level.Error, 500);
        // A regression that makes the parser drop a table would leave a
        // smaller JSON that still validates, so the parse must be clean
        // before the schema check means anything.
        assertTrue(parseErrors.isEmpty(), () -> example + ": parse errors: "
            + parseErrors.convertToValidationMessages());
        MzTab mzTab = parser.getMZTabFile();
        assertNotNull(mzTab, () -> example + ": no model parsed");

        ObjectMapper mapper = MzTabJsonWriter.createMapper();
        JsonNode written = mapper.readTree(mapper.writeValueAsString(mzTab));

        List<String> problems = new ArrayList<>();
        SCHEMA.validate(written).forEach(error -> problems.add(
            error.getInstanceLocation() + ": " + error.getMessage()));
        assertTrue(problems.isEmpty(), () -> example + ": " + problems.size()
            + " schema violations, first: " + problems.subList(0,
                Math.min(5, problems.size())));
    }

    /**
     * The oracle has teeth: the vendored schema must actually reject an
     * invalid document, so that the empty findings above mean conformance
     * and not a no-op validator. The violation must be the type check on
     * mzTab-version itself, not some unrelated missing field.
     */
    @Test
    public void schemaRejectsAnInvalidDocument() throws Exception {
        ObjectMapper mapper = MzTabJsonWriter.createMapper();
        // mzTab-version is anyOf [string, null] in the schema
        JsonNode invalid = mapper.readTree("{\"metadata\": {\"mzTab-version\": 123}}");
        List<String> locations = new ArrayList<>();
        SCHEMA.validate(invalid).forEach(error -> locations.add(
            error.getInstanceLocation().toString()));
        assertFalse(locations.isEmpty(),
            "the schema must reject a numeric mzTab-version");
        assertTrue(locations.contains("/metadata/mzTab-version"),
            () -> "expected a violation at /metadata/mzTab-version, got: " + locations);
    }
}
