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
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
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
        String email = "bad{1}mail {0}";
        List<String> lines = new ArrayList<>();
        try (InputStream is = getClass().getResourceAsStream(BASE_FILE)) {
            assertNotNull(is, "Missing test resource " + BASE_FILE);
            for (String line : new String(is.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                lines.add(line.startsWith("MTD\tcontact[1]-email\t") ? "MTD\tcontact[1]-email\t" + email : line);
            }
        }
        Path file = tempDir.resolve("placeholder.mztab");
        Files.write(file, lines, StandardCharsets.UTF_8);

        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        MZTabErrorList errors = parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1000);
        List<MZTabError> found = errors.getErrorList().stream()
            .filter(e -> e.getType() == FormatErrorType.Email).toList();
        assertEquals(1, found.size(), () -> "Expected one message, got: " + found);
        assertTrue(found.get(0).getMessage().contains("contact[1]-email\" value \"" + email + "\" is not"), found.get(0).getMessage());
    }
}
