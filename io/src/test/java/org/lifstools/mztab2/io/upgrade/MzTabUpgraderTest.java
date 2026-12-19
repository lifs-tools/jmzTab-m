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
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.model.MzTabProfile;
import org.lifstools.mztab2.model.ValidationLocation;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.model.ValidationMessage.MessageTypeEnum;
import org.lifstools.mztab2.test.utils.ClassPathFile;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.lifstools.mztab2.test.utils.ClassPathFile.LIPIDOMICS_EXAMPLE;
import static org.lifstools.mztab2.test.utils.ClassPathFile.MTBLS263_2_0;
import static org.lifstools.mztab2.test.utils.ClassPathFile.STUDY_VARIABLE_GROUP;
import static org.lifstools.mztab2.test.utils.ClassPathFile.XCMS_EXAMPLE;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

class MzTabUpgraderTest {

    private static final String CROSSLINK_ERROR = "/metabolomics/lipidomics-example-crosslink-error.mzTab";

    @TempDir
    Path dir;

    private final MzTabUpgrader upgrader = new MzTabUpgrader();

    // ---- helpers ----

    private Path copy(ClassPathFile file) throws IOException {
        return copy(file.resourcePath());
    }

    private Path copy(String resource) throws IOException {
        Path target = dir.resolve(resource.substring(resource.lastIndexOf('/') + 1));
        try (InputStream in = getClass().getResourceAsStream(resource)) {
            assertNotNull(in, "Missing test resource " + resource);
            Files.copy(in, target);
        }
        return target;
    }

    private static Path replace(Path file, String from, String to) throws IOException {
        String content = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(content.contains(from), "the fixture must contain " + from);
        Files.writeString(file, content.replace(from, to), StandardCharsets.UTF_8);
        return file;
    }

    private static MzTabFileParser parse(Path file) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        parser.parse(OutputStream.nullOutputStream(), MZTabErrorType.Level.Info, Integer.MAX_VALUE);
        return parser;
    }

    private static List<ValidationMessage> messages(Path file) throws IOException {
        return MZTabErrorList.convertToValidationMessages(parse(file).getErrorList());
    }

    private static List<ValidationMessage> errorsAndWarnings(Path file) throws IOException {
        return messages(file).stream()
            .filter(m -> m.getMessageType() != MessageTypeEnum.INFO).toList();
    }

    /**
     * The messages other than the {@link MzTabUpgrader#LAYOUT_WARNINGS} and the
     * {@link MzTabUpgrader#NUMBER_FORM_WARNINGS}, which the upgrade keeps (#383, #384, #414).
     */
    static List<ValidationMessage> withoutLayoutWarnings(List<ValidationMessage> messages) {
        return messages.stream()
            .filter(m -> !MzTabUpgrader.LAYOUT_WARNINGS.contains(MessageKey.of(m).code()))
            .filter(m -> !MzTabUpgrader.NUMBER_FORM_WARNINGS.contains(MessageKey.of(m).code())).toList();
    }

    private static Set<MessageKey> warningKeys(List<ValidationMessage> messages) {
        return messages.stream().filter(m -> m.getMessageType() == MessageTypeEnum.WARN)
            .map(MessageKey::of).collect(Collectors.toSet());
    }

    private static List<MZTabError> ofType(UpgradeResult result, MZTabErrorType type) {
        return result.upgradeMessages().stream().filter(e -> e.getType() == type).toList();
    }

    private static String describe(UpgradeResult result) {
        return result.status() + "\n" + result.upgradeMessages() + "\nblocking: " + result.blockingMessages();
    }

    private void assertNoTempFiles(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            List<Path> temp = files.filter(p -> p.getFileName().toString().startsWith(".upgrade-")).toList();
            assertEquals(List.of(), temp);
        }
    }

    // ---- upgrades ----

    @Test
    void upgradesLipidomicsExampleCleanly() throws IOException {
        Path in = copy(LIPIDOMICS_EXAMPLE);
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        assertEquals(Optional.of(out), result.output());
        // only the layout and number-form warnings of the input, which the upgrade keeps (#383, #384, #414)
        assertEquals(List.of(), withoutLayoutWarnings(errorsAndWarnings(out)));
        MzTabFileParser parsed = parse(out);
        assertEquals("2.1.0-M", parsed.getMZTabFile().getMetadata().getMzTabVersion());
        assertEquals(MzTabProfile.M_S_F_E, parsed.getMZTabFile().getMetadata().getMzTabProfile());
        assertEquals(List.of(), withoutLayoutWarnings(result.inputWarnings()));
        assertEquals(List.of(), result.blockingMessages());
        assertEquals(List.of(), ofType(result, LogicalErrorType.UpgradeRefused));
        assertNoTempFiles(dir);
    }

    /**
     * Whitespace that the parser removes (Warn-1041) and columns out of the
     * specification's order (Warn-1054, Warn-1055) are kept by the upgrade: they are
     * listed as warnings of the input, but do not stop it (#383, #414).
     */
    @Test
    void layoutWarningsOfTheInputDoNotStopTheUpgrade() throws IOException {
        Path in = copy(LIPIDOMICS_EXAMPLE);
        Path out = dir.resolve("out.mzTab");
        // " | " in the publication, chemical_name before database_identifier,
        // opt_global_mass_error before spectra_ref, numbers in scientific notation
        Set<String> expected = Set.of("Warn-1041", "Warn-1054", "Warn-1055", "Warn-1057");
        assertEquals(expected, errorsAndWarnings(in).stream()
            .map(m -> MessageKey.of(m).code()).filter(c -> !c.equals("Warn-2072"))
            .collect(Collectors.toSet()));

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        assertEquals(expected, result.inputWarnings().stream()
            .map(m -> MessageKey.of(m).code()).collect(Collectors.toSet()));
        // and 2 Warn-1057 for the scientific notation of the SML and SMF tables (#384)
        assertEquals(5, result.inputWarnings().size());
        assertEquals(5, ofType(result, LogicalErrorType.UpgradeInputWarning).size());
        assertEquals(warningKeys(result.inputWarnings()), warningKeys(messages(out)));
        assertEquals(List.of(), ofType(result, LogicalErrorType.UpgradeRefused));
    }

    private static final String VERSION_LINE = "MTD\tmzTab-version\t2.0.0-M";
    private static final String SMF_1_ABUNDANCE
        = "SMF\t1\t1\tnull\t[M+H]1+\tnull\t650.6432\t1\t821.2341\t756.0000\t954.0000\t4.448784E-05\t";
    private static final String SMF_1_INF
        = "SMF\t1\t1\tnull\t[M+H]1+\tnull\t650.6432\t1\t821.2341\t756.0000\t954.0000\tINF\t";

    private static List<String> codes(List<ValidationMessage> messages) {
        return messages.stream().map(m -> MessageKey.of(m).code()).toList();
    }

    /**
     * The exempted codes, exactly: the corpus test reuses these constants, so a code
     * added by mistake would pass everything else (#472).
     */
    @Test
    void exemptedWarningsAreExactlyTheLayoutAndNumberForms() {
        assertEquals(Set.of("Warn-1041", "Warn-1054", "Warn-1055"), MzTabUpgrader.LAYOUT_WARNINGS);
        assertEquals(Set.of("Warn-1056", "Warn-1057"), MzTabUpgrader.NUMBER_FORM_WARNINGS);
    }

    /**
     * INF in the input (Warn-1056) does not stop a non-strict upgrade, and the value
     * stays in the output as it was (#384, #472).
     */
    @Test
    void infinityOfTheInputDoesNotStopTheUpgrade() throws IOException {
        Path in = replace(copy(LIPIDOMICS_EXAMPLE), SMF_1_ABUNDANCE, SMF_1_INF);
        Path out = dir.resolve("out.mzTab");
        assertTrue(codes(errorsAndWarnings(in)).contains("Warn-1056"), "the fixture must give Warn-1056");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        assertTrue(codes(result.inputWarnings()).contains("Warn-1056"), describe(result));
        assertTrue(codes(errorsAndWarnings(out)).contains("Warn-1056"));
        assertTrue(Files.readString(out, StandardCharsets.UTF_8).contains(SMF_1_INF), "INF is kept as it was");
        assertEquals(List.of(), withoutLayoutWarnings(errorsAndWarnings(out)));
    }

    /**
     * Whitespace after the ":" of a publication and around an e-mail address or an
     * ORCID iD (Warn-1041) does not stop a non-strict upgrade (#472). Before #472,
     * these cases needed {@link UpgradeOptions#allowWarnings()}.
     */
    @Test
    void whitespaceAfterAColonAndAroundIdentifiersDoesNotStopTheUpgrade() throws IOException {
        Path in = replace(copy(LIPIDOMICS_EXAMPLE), "pubmed:29039908 | doi:", "pubmed: 29039908 | doi:");
        replace(in, VERSION_LINE + "\n", VERSION_LINE + "\n"
            + "MTD\tcontact[1]-name\tAlice Example\n"
            + "MTD\tcontact[1]-email\t alice@example.org\n"
            + "MTD\tcontact[1]-orcid\t 0000-0002-1825-0097\n");
        Path out = dir.resolve("out.mzTab");
        // " | " (already in the fixture), ": ", the e-mail address and the ORCID iD
        List<ValidationMessage> before = errorsAndWarnings(in);
        long whitespace = codes(before).stream().filter("Warn-1041"::equals).count();
        assertEquals(4, whitespace, () -> "Warn-1041 in the fixture: " + before);

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        assertEquals(whitespace, codes(result.inputWarnings()).stream().filter("Warn-1041"::equals).count());
        assertEquals(List.of(), withoutLayoutWarnings(errorsAndWarnings(out)));
    }

    /**
     * A strict upgrade exempts no warning: the layout and number-form warnings of the
     * lipidomics example refuse it, and the reason does not point to
     * --upgradeAllowWarnings, which cannot be combined with --strict (#472).
     */
    @Test
    void strictUpgradeRefusesTheExemptedWarnings() throws IOException {
        Path in = copy(LIPIDOMICS_EXAMPLE);
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, new UpgradeOptions(false, List.of(), true));

        assertEquals(UpgradeStatus.REFUSED, result.status(), describe(result));
        assertFalse(Files.exists(out));
        assertEquals(Optional.empty(), result.output());
        assertEquals(List.of(), result.blockingMessages());
        // the lipidomics example has no INF, so no Warn-1056; infinityOfTheInputDoesNotStopTheUpgrade covers it
        assertEquals(Set.of("Warn-1041", "Warn-1054", "Warn-1055", "Warn-1057"),
            Set.copyOf(codes(result.inputWarnings())));
        List<MZTabError> reasons = ofType(result, LogicalErrorType.UpgradeRefused);
        assertEquals(1, reasons.size(), describe(result));
        assertTrue(reasons.get(0).getMessage().contains(MzTabUpgrader.STRICT_WARNINGS_REMAIN),
            reasons.get(0).getMessage());
        assertFalse(reasons.get(0).getMessage().contains("--upgradeAllowWarnings"), reasons.get(0).getMessage());
        assertNoTempFiles(dir);
    }

    /** A strict upgrade still writes a file whose output has no warning (#472). */
    @Test
    void strictUpgradeWritesAFileWithoutWarnings() throws IOException {
        Path in = copy(XCMS_EXAMPLE);
        Path out = dir.resolve("out.mztab");

        UpgradeResult result = upgrader.upgrade(in, out, new UpgradeOptions(false, List.of(), true));

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        assertEquals(List.of(), result.inputWarnings());
        assertEquals(List.of(), errorsAndWarnings(out));
    }

    @Test
    void strictAndAllowWarningsCannotBeCombined() {
        assertThrows(IllegalArgumentException.class, () -> new UpgradeOptions(true, List.of(), true));
        assertFalse(UpgradeOptions.defaults().strict());
        assertFalse(new UpgradeOptions(true, List.of()).strict());
    }

    @Test
    void upgradesFileWithByteOrderMarkAndCrlf() throws IOException {
        Path in = copy(LIPIDOMICS_EXAMPLE);
        String content = Files.readString(in, StandardCharsets.UTF_8);
        Files.writeString(in, "\uFEFF" + content.replace("\n", "\r\n"), StandardCharsets.UTF_8);
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        byte[] written = Files.readAllBytes(out);
        assertArrayEquals(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, java.util.Arrays.copyOf(written, 3));
        String text = new String(written, StandardCharsets.UTF_8);
        assertFalse(text.replace("\r\n", "").contains("\n"), "every line keeps its CRLF ending");
        assertEquals(List.of(), withoutLayoutWarnings(errorsAndWarnings(out)));
        assertEquals("2.1.0-M", parse(out).getMZTabFile().getMetadata().getMzTabVersion());
    }

    @Test
    void xcmsBecomesMF() throws IOException {
        Path in = copy(XCMS_EXAMPLE);
        // the placeholder SML rows break #199's SML to SMF rule: an Error in the input
        assertTrue(errorsAndWarnings(in).stream().anyMatch(m -> m.getMessageType() == MessageTypeEnum.ERROR));
        Path out = dir.resolve("out.mztab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        assertEquals(List.of(), errorsAndWarnings(out));
        assertEquals(MzTabProfile.M_F, parse(out).getMZTabFile().getMetadata().getMzTabProfile());
        assertEquals(1, ofType(result, LogicalErrorType.UpgradePlaceholderSml).size(), describe(result));
    }

    @Test
    void alreadyCurrentIsNotNeeded() throws IOException {
        Path in = replace(copy(STUDY_VARIABLE_GROUP), "MTD\tmzTab-version\t2.0.0-M", "MTD\tmzTab-version\t2.1.0-M");
        Path out = dir.resolve("out.mztab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.NOT_NEEDED, result.status(), describe(result));
        assertEquals(Optional.empty(), result.output());
        assertFalse(Files.exists(out));
        List<MZTabError> notNeeded = ofType(result, LogicalErrorType.UpgradeNotNeeded);
        assertEquals(1, notNeeded.size(), describe(result));
        assertTrue(notNeeded.get(0).getMessage().contains("2.1.0-M"), notNeeded.get(0).getMessage());
        assertNoTempFiles(dir);
    }

    @Test
    void unsupportedVersionRefused() throws IOException {
        Path in = replace(copy(LIPIDOMICS_EXAMPLE), "MTD\tmzTab-version\t2.0.0-M", "MTD\tmzTab-version\t1.0.0-M");
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.REFUSED, result.status(), describe(result));
        assertFalse(Files.exists(out));
        List<MZTabError> refused = ofType(result, LogicalErrorType.UpgradeRefused);
        assertEquals(1, refused.size(), describe(result));
        assertTrue(refused.get(0).getMessage().contains("1.0.0-M"), refused.get(0).getMessage());
    }

    @Test
    void outputEqualsInputRefused() throws IOException {
        Path in = copy(LIPIDOMICS_EXAMPLE);
        byte[] before = Files.readAllBytes(in);

        for (Path out : List.of(in, dir.resolve(".").resolve(in.getFileName()))) {
            UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

            assertEquals(UpgradeStatus.REFUSED, result.status(), out + ": " + describe(result));
            assertEquals(1, ofType(result, LogicalErrorType.UpgradeRefused).size(), describe(result));
            assertEquals(Optional.empty(), result.output());
        }
        assertArrayEquals(before, Files.readAllBytes(in), "the input must not change");
        assertNoTempFiles(dir);
    }

    @Test
    void invalidUtf8Refused() throws IOException {
        Path in = copy(LIPIDOMICS_EXAMPLE);
        Files.write(in, new byte[]{'C', 'O', 'M', '\t', (byte) 0xC3, '\n'}, java.nio.file.StandardOpenOption.APPEND);
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.REFUSED, result.status(), describe(result));
        assertTrue(ofType(result, LogicalErrorType.UpgradeRefused).get(0).getMessage().contains("UTF-8"),
            describe(result));
        assertFalse(Files.exists(out));
    }

    @Test
    void unreadableModelRefused() throws IOException {
        // a data line without its header line: no model
        Path in = copy(LIPIDOMICS_EXAMPLE);
        Files.writeString(in, "SML\t1\n", java.nio.file.StandardOpenOption.APPEND);
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.REFUSED, result.status(), describe(result));
        assertTrue(ofType(result, LogicalErrorType.UpgradeRefused).get(0).getMessage()
            .contains("the file cannot be read"), describe(result));
        assertFalse(result.blockingMessages().isEmpty(), "the reason the model is missing is reported");
        assertFalse(Files.exists(out));
        assertNoTempFiles(dir);
    }

    @Test
    void inputWarningRefusedByDefault() throws IOException {
        Path in = copy(MTBLS263_2_0);
        Path out = dir.resolve("out.mztab");

        UpgradeResult refused = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.REFUSED, refused.status(), describe(refused));
        assertFalse(Files.exists(out));
        assertEquals(Optional.empty(), refused.output());
        assertFalse(refused.inputWarnings().isEmpty());
        assertEquals(List.of(), refused.blockingMessages());
        assertEquals(refused.inputWarnings().size(), ofType(refused, LogicalErrorType.UpgradeInputWarning).size());
        List<MZTabError> reasons = ofType(refused, LogicalErrorType.UpgradeRefused);
        assertEquals(1, reasons.size(), describe(refused));
        assertTrue(reasons.get(0).getMessage().contains("--upgradeAllowWarnings"), reasons.get(0).getMessage());

        UpgradeResult allowed = upgrader.upgrade(in, out, new UpgradeOptions(true, List.of()));

        assertEquals(UpgradeStatus.UPGRADED, allowed.status(), describe(allowed));
        assertEquals(Optional.of(out), allowed.output());
        // the input's own warnings, without the ones the upgrade removes by design
        Set<MessageKey> expected = warningKeys(messages(in).stream()
            .filter(m -> !m.getCode().startsWith("[Warn-1045]") && !m.getCode().startsWith("[Warn-2072]"))
            .toList());
        assertEquals(expected, warningKeys(messages(out)));
        assertEquals(expected, warningKeys(allowed.inputWarnings()));
        assertTrue(errorsAndWarnings(out).stream().noneMatch(m -> m.getMessageType() == MessageTypeEnum.ERROR));
    }

    @Test
    void inputErrorPersistsRefused() throws IOException {
        Path in = copy(CROSSLINK_ERROR);
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.REFUSED, result.status(), describe(result));
        assertFalse(Files.exists(out));
        assertFalse(result.blockingMessages().isEmpty());
        assertTrue(ofType(result, LogicalErrorType.UpgradeRefused).stream()
            .anyMatch(e -> e.getMessage().contains("already in the input")), describe(result));
    }

    @Test
    void tempFileRemovedOnRefusal() throws IOException {
        Path outDir = Files.createDirectory(dir.resolve("out"));
        Path warnings = copy(MTBLS263_2_0);
        Path errors = copy(CROSSLINK_ERROR);

        assertEquals(UpgradeStatus.REFUSED,
            upgrader.upgrade(warnings, outDir.resolve("a.mztab"), UpgradeOptions.defaults()).status());
        assertEquals(UpgradeStatus.REFUSED,
            upgrader.upgrade(errors, outDir.resolve("b.mztab"), UpgradeOptions.defaults()).status());

        try (Stream<Path> files = Files.list(outDir)) {
            assertEquals(List.of(), files.toList());
        }
    }

    @Test
    void missingOutputFolderRefused() throws IOException {
        Path in = copy(LIPIDOMICS_EXAMPLE);
        Path missing = dir.resolve("missing");
        Path out = missing.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.REFUSED, result.status(), describe(result));
        List<MZTabError> refused = ofType(result, LogicalErrorType.UpgradeRefused);
        assertEquals(1, refused.size(), describe(result));
        assertTrue(refused.get(0).getMessage().contains(missing.toAbsolutePath().toString()),
            refused.get(0).getMessage());
        // refused before the input is validated
        assertEquals(List.of(), result.blockingMessages());
        assertEquals(List.of(), result.outputMessages());
        assertFalse(Files.exists(missing));
    }

    private static boolean posix() {
        return FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
    }

    @Test
    void newOutputHasTheUmaskPermissions() throws IOException {
        assumeTrue(posix(), "POSIX file permissions only");
        Path in = copy(LIPIDOMICS_EXAMPLE);
        // a file created as --toJson creates its output, with the permissions the umask gives
        Path probe = dir.resolve("probe");
        Files.newOutputStream(probe).close();
        String expected = PosixFilePermissions.toString(Files.getPosixFilePermissions(probe));
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        assertEquals(expected, PosixFilePermissions.toString(Files.getPosixFilePermissions(out)));
    }

    /**
     * An existing output keeps its permissions, narrower or wider than the umask's. The
     * temp file that replaces it is created for its owner alone, so while it holds the
     * content no other user can have opened it; it is widened only just before the move.
     */
    @ParameterizedTest
    @ValueSource(strings = {"rw-------", "rw-r--r--", "rw-rw----"})
    void replacedOutputKeepsItsPermissions(String permissions) throws IOException {
        assumeTrue(posix(), "POSIX file permissions only");
        Path in = copy(LIPIDOMICS_EXAMPLE);
        Path outDir = Files.createDirectory(dir.resolve("out"));
        Path out = Files.writeString(outDir.resolve("out.mzTab"), "old");
        Files.setPosixFilePermissions(out, PosixFilePermissions.fromString(permissions));
        List<String> whileValidated = new java.util.ArrayList<>();
        UpgradeCheck temp = model -> {
            try (Stream<Path> files = Files.list(outDir)) {
                for (Path p : files.filter(f -> f.getFileName().toString().startsWith(".upgrade-")).toList()) {
                    whileValidated.add(PosixFilePermissions.toString(Files.getPosixFilePermissions(p)));
                }
            }
            return List.of();
        };

        UpgradeResult result = upgrader.upgrade(in, out, new UpgradeOptions(false, List.of(temp)));

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        assertNotEquals("old", Files.readString(out, StandardCharsets.UTF_8));
        assertEquals(permissions, PosixFilePermissions.toString(Files.getPosixFilePermissions(out)));
        // the check runs on the input, then on the written temp file
        assertEquals(List.of("rw-------"), whileValidated);
    }

    @Test
    void replacedReadOnlyOutputStaysReadOnly() throws IOException {
        assumeTrue(posix(), "POSIX file permissions only");
        Path in = copy(LIPIDOMICS_EXAMPLE);
        Path out = Files.writeString(dir.resolve("out.mzTab"), "old");
        Files.setPosixFilePermissions(out, PosixFilePermissions.fromString("r--r-----"));

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        assertNotEquals("old", Files.readString(out, StandardCharsets.UTF_8));
        assertEquals("r--r-----", PosixFilePermissions.toString(Files.getPosixFilePermissions(out)));
    }

    @Test
    void trailingCellsOfAMovedVersionLineCiteItsLine() throws IOException {
        // the version line is padded and not the first metadata line: R5 trims it, then R1 moves it
        Path in = replace(copy(LIPIDOMICS_EXAMPLE),
            "MTD\tmzTab-version\t2.0.0-M\nMTD\tmzTab-ID\tISAS-2018-1234\n",
            "MTD\tmzTab-ID\tISAS-2018-1234\nMTD\tmzTab-version\t2.0.0-M\t\t\n");
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        List<String> written = Files.readAllLines(out, StandardCharsets.UTF_8);
        int version = written.indexOf("MTD\tmzTab-version\t2.1.0-M") + 1;
        // behind the comment line of the fixture
        assertEquals(2, version);
        List<MZTabError> trailing = ofType(result, LogicalErrorType.UpgradeTrailingCells);
        assertEquals(1, trailing.size(), describe(result));
        assertEquals(version, trailing.get(0).getLineNumber(), describe(result));
        assertEquals(version, ofType(result, LogicalErrorType.UpgradeVersion).get(0).getLineNumber());
        assertEquals(version, ofType(result, LogicalErrorType.UpgradeVersionMoved).get(0).getLineNumber());
    }

    @Test
    void anUpgradedFileWithAMovedVersionLineHasItFirst() throws IOException {
        // mzTab-M 2.1 requires the version line first (#327); a 2.0 input is not held to it
        Path in = replace(copy(LIPIDOMICS_EXAMPLE),
            "MTD\tmzTab-version\t2.0.0-M\nMTD\tmzTab-ID\tISAS-2018-1234\n",
            "MTD\tmzTab-ID\tISAS-2018-1234\nMTD\tmzTab-version\t2.0.0-M\n");
        List<MZTabError> input = parse(in).getErrorList().getErrorList();
        assertTrue(input.stream().noneMatch(e -> e.getType() == LogicalErrorType.MzTabVersionNotFirst), input.toString());
        assertEquals(1, input.stream().filter(e -> e.getType() == LogicalErrorType.MzTabVersionMismatch).count(),
            input.toString());
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        assertEquals(1, ofType(result, LogicalErrorType.UpgradeVersionMoved).size(), describe(result));
        List<MZTabError> output = parse(out).getErrorList().getErrorList();
        assertTrue(output.stream().noneMatch(e -> e.getType() == LogicalErrorType.MzTabVersionNotFirst),
            output.toString());
    }

    @Test
    void messagesCiteOutputLines() throws IOException {
        Path in = replace(copy(LIPIDOMICS_EXAMPLE), "MTD\tstudy_variable[1]-assay_refs\tassay[1]\n",
            "MTD\tstudy_variable[1]-assay_refs\tassay[1]\nMTD\tstudy_variable[1]-factors\t[, , treatment, none]\n");
        Path out = dir.resolve("out.mzTab");

        UpgradeResult result = upgrader.upgrade(in, out, UpgradeOptions.defaults());

        assertEquals(UpgradeStatus.UPGRADED, result.status(), describe(result));
        List<MZTabError> removed = ofType(result, LogicalErrorType.UpgradeFactorsRemoved);
        assertEquals(1, removed.size(), describe(result));
        int line = removed.get(0).getLineNumber();
        assertTrue(removed.get(0).getMessage().contains("comment on line " + line + ";"), removed.get(0).getMessage());
        List<String> written = Files.readAllLines(out, StandardCharsets.UTF_8);
        assertEquals("COM\tmzTab-M 2.0 study_variable[1]-factors\t[, , treatment, none]", written.get(line - 1));
        // the default group was inserted above the comment, so the line moved
        assertTrue(written.indexOf("MTD\tstudy_variable[1]-assay_refs\tassay[1]") < line - 1);
    }

    // ---- classification of the output messages ----

    private static ValidationMessage message(MessageTypeEnum type, int code, long line, String text) {
        String level = switch (type) {
            case ERROR -> "Error";
            case WARN -> "Warn";
            case INFO -> "Info";
        };
        return new ValidationMessage().messageType(type).category(ValidationMessage.CategoryEnum.FORMAT)
            .code("[" + level + "-" + code + "] line " + line + ": " + text + "\n")
            .message(text).lineNumber(line)
            .location(new ValidationLocation().metadataKey("k"));
    }

    @Test
    void messageKeyIgnoresLineNumbers() {
        MessageKey a = MessageKey.of(message(MessageTypeEnum.WARN, 1043, 12, "bad value on line 12"));
        MessageKey b = MessageKey.of(message(MessageTypeEnum.WARN, 1043, 15, "bad value on line 15"));
        MessageKey c = MessageKey.of(message(MessageTypeEnum.WARN, 1044, 15, "bad value on line 15"));

        assertEquals(a, b);
        assertNotEquals(b, c);
        assertEquals("bad value on line #", a.message());
    }

    @Test
    void classifiesOutputMessagesAgainstTheInput() {
        ValidationMessage kept = message(MessageTypeEnum.WARN, 1043, 10, "kept");
        ValidationMessage oldError = message(MessageTypeEnum.ERROR, 2000, 11, "old error");
        ValidationMessage removedByDesign = message(MessageTypeEnum.WARN, 2072, -1, "version");
        List<ValidationMessage> input = List.of(kept, oldError, removedByDesign);
        ValidationMessage keptOut = message(MessageTypeEnum.WARN, 1043, 14, "kept");
        ValidationMessage oldErrorOut = message(MessageTypeEnum.ERROR, 2000, 15, "old error");
        ValidationMessage newWarning = message(MessageTypeEnum.WARN, 1050, 3, "new");
        ValidationMessage newError = message(MessageTypeEnum.ERROR, 2001, 3, "new error");
        ValidationMessage info = message(MessageTypeEnum.INFO, 2073, 2, "info");

        MzTabUpgrader.Classification c = MzTabUpgrader.classify(input,
            List.of(keptOut, oldErrorOut, newWarning, newError, info));

        assertEquals(List.of(keptOut), c.inputWarnings());
        assertEquals(List.of(oldErrorOut, newWarning, newError), c.blocking());
        assertEquals(3, c.reasons().size(), c.reasons().toString());
        assertTrue(c.reasons().get(0).contains("already in the input"), c.reasons().get(0));
        assertTrue(c.reasons().get(1).contains("new warning"), c.reasons().get(1));
        assertFalse(c.reasons().get(2).contains("already in the input"), c.reasons().get(2));
    }

    @Test
    void newUnavailableVocabularySuggestsCvForce() {
        ValidationMessage unavailable = message(MessageTypeEnum.ERROR, 3017, -1, "EFO is not available");

        MzTabUpgrader.Classification c = MzTabUpgrader.classify(List.of(), List.of(unavailable));

        assertEquals(List.of(unavailable), c.blocking());
        assertTrue(c.reasons().get(0).contains("--cvForce"), c.reasons().get(0));
    }
}
