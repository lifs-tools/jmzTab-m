package org.lifstools.mztab2.io;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * A value from the file that contains text like {1} is reported verbatim; before,
 * building the message threw ArrayIndexOutOfBoundsException.
 */
public class ErrorMessagePlaceholderTest {

    private static final String BASE_FILE = "/metabolomics/minimal-m-2.0.mztab";

    @TempDir
    Path tempDir;

    @Test
    public void valueWithPlaceholderTextIsReportedVerbatim() throws IOException {
        String usi = "bad{1}id {0}";
        List<String> lines = new ArrayList<>();
        try (InputStream is = getClass().getResourceAsStream(BASE_FILE)) {
            assertNotNull(is, "Missing test resource " + BASE_FILE);
            for (String line : new String(is.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                lines.add(line);
                if (line.startsWith("MTD\tms_run[1]-location\t")) {
                    lines.add("MTD\tms_run[1]-usi_identifier\t" + usi);
                }
            }
        }
        Path file = tempDir.resolve("placeholder.mztab");
        Files.write(file, lines, StandardCharsets.UTF_8);

        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        MZTabErrorList errors = parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1000);
        List<MZTabError> found = errors.getErrorList().stream()
            .filter(e -> e.getType() == LogicalErrorType.MsRunUsiIdentifierInvalid).toList();
        assertEquals(1, found.size(), () -> "Expected one warning, got: " + found);
        assertTrue(found.get(0).getMessage().contains("ms_run[1]-usi_identifier \"" + usi + "\" is not"), found.get(0).getMessage());
    }
}
