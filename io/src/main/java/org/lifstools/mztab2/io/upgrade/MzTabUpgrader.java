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
import java.io.OutputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.ValidationMessage;
import org.lifstools.mztab2.model.ValidationMessage.MessageTypeEnum;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Upgrades an mzTab-M 2.0 file to mzTab-M 2.1 by editing only the lines that must
 * change. The upgraded file is written only if its validation has no Error and no
 * Warn that the input did not already have; warnings of the input that remain need
 * {@link UpgradeOptions#allowWarnings()}, except the {@link #NUMBER_FORM_WARNINGS} and the
 * {@link #LAYOUT_WARNINGS}, which the upgrade keeps (#383, #384, #414, #472). With
 * {@link UpgradeOptions#strict()}, no warning is exempt. The input file is never changed.
 *
 * <p>The exemption is decided per code, not per line: the rules do edit lines that
 * carry these warnings (e.g. {@link TrailingCellsRule} removes empty trailing cells),
 * but no rule changes the cells these warnings are about, that is whitespace inside
 * a value, the order of the columns or the form of a number. Revisit the exemption
 * if a rule starts to change any of these.</p>
 */
public final class MzTabUpgrader {

    private static final Pattern VERSION_2_0 = Pattern.compile("2\\.0\\.\\d+-M");
    private static final Pattern VERSION_2_1 = Pattern.compile("2\\.1\\.\\d+-M");
    private static final String CV_VERSION_UNAVAILABLE = "Error-3017";
    private static final RandomGenerator RANDOM = new SecureRandom();
    private static final Set<PosixFilePermission> OWNER_ONLY = PosixFilePermissions.fromString("rw-------");
    /**
     * Warn-1056 (INF) and Warn-1057 (scientific notation): numbers that mzTab-M 2.0
     * and 2.1 alike do not support, but that are read while HUPO-PSI/mzTab-M#203 and
     * #178 are open (#384). The upgrade keeps them as they are, so they are listed as
     * warnings of the input but do not stop it.
     */
    static final Set<String> NUMBER_FORM_WARNINGS = Set.of(
        "Warn-" + FormatErrorType.InfinityValue.getCode(),
        "Warn-" + FormatErrorType.ScientificNotation.getCode());

    /**
     * Warn-1041 (whitespace that the parser removes, e.g. around the "|" of a
     * publication or spectra_ref, after a ":", or around an e-mail address or ORCID
     * iD), Warn-1054 (a column out of the specification's order) and Warn-1055 (an
     * opt_ column before a column of the specification): the layout of the input,
     * which the parser reads correctly in every case, since it reads the columns by
     * their header (#383, #414). No rule changes the whitespace inside a value or the
     * order of the columns, so these are listed as warnings of the input but do not
     * stop it. Before, Warn-1041 for
     * whitespace after a ":" or around an e-mail address or ORCID iD made the
     * upgrade refuse the file without {@link UpgradeOptions#allowWarnings()}.
     * Kept apart from the number forms of #384 (Warn-1056, Warn-1057), which are
     * exempted for the same reason.
     */
    static final Set<String> LAYOUT_WARNINGS = Set.of(
        "Warn-" + FormatErrorType.ValueWhitespace.getCode(),
        "Warn-" + FormatErrorType.ColumnOrder.getCode(),
        "Warn-" + FormatErrorType.OptionalColumnNotAtEnd.getCode());
    static final String WARNINGS_REMAIN
        = "warnings already in the input remain; --upgradeAllowWarnings writes the file anyway";
    static final String STRICT_WARNINGS_REMAIN
        = "warnings already in the input remain, and a strict upgrade accepts none, not even the layout "
        + "and number-form warnings; fix them in the input";

    /**
     * @param warning a warning of the input that remains in the output
     * @return whether it does not refuse a non-strict upgrade
     */
    private static boolean isExempt(ValidationMessage warning) {
        String code = MessageKey.of(warning).code();
        return NUMBER_FORM_WARNINGS.contains(code) || LAYOUT_WARNINGS.contains(code);
    }

    /** The rules in the order they are applied: R5, R6, R1, R2, R3, R4. */
    private static List<UpgradeRule> rules() {
        return List.of(new TrailingCellsRule(), new PlaceholderSmlRule(), new VersionRule(),
            new ProfileRule(), new FactorsRule(), new DefaultGroupRule());
    }

    /**
     * Upgrades a file.
     *
     * @param input the mzTab-M 2.0 file
     * @param output where to write the mzTab-M 2.1 file; an existing file is replaced
     * @param options how to upgrade
     * @return the result; a file that cannot be upgraded gives {@link UpgradeStatus#REFUSED}
     * @throws IOException if a file cannot be read or written, other than an input that
     * is not UTF-8, which is refused
     */
    public UpgradeResult upgrade(Path input, Path output, UpgradeOptions options) throws IOException {
        // 1. never overwrite the input
        if (isSameFile(input, output)) {
            return refused(List.of(), List.of("the output file " + output + " is the input file"));
        }
        Path folder = output.toAbsolutePath().getParent();
        if (folder == null || !Files.isDirectory(folder)) {
            return refused(List.of(), List.of("the output folder " + folder + " does not exist"));
        }
        // 2. the version
        UpgradeDocument doc;
        try {
            doc = UpgradeDocument.read(input);
        } catch (IOException e) {
            if (!(e.getCause() instanceof CharacterCodingException)) {
                throw e;
            }
            return refused(List.of(), List.of("the file cannot be read: " + e.getMessage()));
        }
        Optional<Line> versionLine = doc.mtd("mzTab-version");
        String version = versionLine.map(l -> l.cells().length > 2 ? l.cells()[2].strip() : "").orElse(null);
        if (version != null && VERSION_2_1.matcher(version).matches()) {
            MZTabError notNeeded = new MZTabError(LogicalErrorType.UpgradeNotNeeded,
                doc.lineNumberOf(versionLine.get()), version);
            return new UpgradeResult(UpgradeStatus.NOT_NEEDED, List.of(notNeeded), List.of(), List.of(),
                List.of(), Optional.empty());
        }
        if (version == null || !VERSION_2_0.matcher(version).matches()) {
            String declared = version == null ? "the file has no mzTab-version line"
                : "the file declares mzTab-version " + version;
            return refused(List.of(), List.of(declared + ", but only mzTab-M 2.0 files (2.0.<n>-M) can be upgraded"));
        }
        // 3. the input
        Checked in = check(input, options);
        MzTab model = in.model();
        if (model == null) {
            List<ValidationMessage> errors = in.messages().stream()
                .filter(m -> m.getMessageType() == MessageTypeEnum.ERROR).toList();
            // the parser builds no model for a file with errors in its lines
            String reason = errors.isEmpty() ? "the file cannot be read"
                : "the file cannot be read because of the error(s) already in the input";
            return new UpgradeResult(UpgradeStatus.REFUSED, List.of(refusal(reason)),
                List.of(), errors, List.of(), Optional.empty());
        }
        // 4. the rules
        List<UpgradeEvent> events = new ArrayList<>();
        UpgradeFacts facts = UpgradeFacts.of(model);
        for (UpgradeRule rule : rules()) {
            facts = rule.apply(doc, facts, events);
        }
        List<MZTabError> messages = new ArrayList<>(resolve(doc, events));
        Set<PosixFilePermission> kept = permissionsOf(output);
        Path temp = createTemp(folder, kept);
        boolean upgraded = false;
        try {
            doc.write(temp);
            // 5. the output
            Checked out = check(temp, options);
            // 6. compare it with the input
            Classification c = classify(in.messages(), out.messages());
            List<String> reasons = new ArrayList<>(c.reasons());
            // strict: any warning of the input refuses; otherwise only those not exempt
            boolean warningsRemain = options.strict()
                ? !c.inputWarnings().isEmpty()
                : c.inputWarnings().stream().anyMatch(w -> !isExempt(w));
            if (reasons.isEmpty() && warningsRemain && !options.allowWarnings()) {
                reasons.add(options.strict() ? STRICT_WARNINGS_REMAIN : WARNINGS_REMAIN);
            }
            for (ValidationMessage warning : c.inputWarnings()) {
                messages.add(new MZTabError(LogicalErrorType.UpgradeInputWarning, lineNumber(warning),
                    describe(warning)));
            }
            reasons.forEach(r -> messages.add(refusal(r)));
            // 7. write or refuse
            if (!reasons.isEmpty()) {
                return new UpgradeResult(UpgradeStatus.REFUSED, messages, c.inputWarnings(), c.blocking(),
                    out.messages(), Optional.empty());
            }
            move(temp, output, kept);
            upgraded = true;
            return new UpgradeResult(UpgradeStatus.UPGRADED, messages, c.inputWarnings(), List.of(),
                out.messages(), Optional.of(output));
        } finally {
            if (!upgraded) {
                Files.deleteIfExists(temp);
            }
        }
    }

    private static boolean isSameFile(Path input, Path output) throws IOException {
        if (input.toAbsolutePath().normalize().equals(output.toAbsolutePath().normalize())) {
            return true;
        }
        return Files.exists(output) && Files.isSameFile(input, output);
    }

    /**
     * @return the POSIX permissions of an existing output, which the replacing file
     * keeps; {@code null} for a new output or a file system without POSIX permissions
     */
    @jakarta.annotation.Nullable
    private static Set<PosixFilePermission> permissionsOf(Path output) throws IOException {
        if (!Files.exists(output)) {
            return null;
        }
        try {
            return Files.getPosixFilePermissions(output);
        } catch (UnsupportedOperationException e) {
            return null;
        }
    }

    /**
     * Creates an empty hidden file in the output folder. Unlike
     * {@link Files#createTempFile}, which gives the owner alone access, a new output
     * gets the permissions the umask gives, as any other file the command line writes.
     * When an existing output is replaced, the file is created atomically for its owner
     * alone, so that no other user can open it and read the content written later
     * through that handle; it gets the output's permissions just before the move.
     *
     * @param kept the permissions of the existing output, or {@code null}
     */
    private static Path createTemp(Path folder, @jakarta.annotation.Nullable Set<PosixFilePermission> kept)
        throws IOException {
        while (true) {
            Path temp = folder.resolve(".upgrade-" + Long.toUnsignedString(RANDOM.nextLong()) + ".mztab");
            try {
                if (kept == null) {
                    Files.createFile(temp);
                } else {
                    Files.createFile(temp, PosixFilePermissions.asFileAttribute(OWNER_ONLY));
                }
                return temp;
            } catch (FileAlreadyExistsException e) {
                // try another name
            }
        }
    }

    /** Replaces the output by the temp file, which first gets the permissions kept, if any. */
    private static void move(Path temp, Path output, @jakarta.annotation.Nullable Set<PosixFilePermission> kept)
        throws IOException {
        if (kept != null) {
            Files.setPosixFilePermissions(temp, kept);
        }
        try {
            Files.move(temp, output, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, output, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static UpgradeResult refused(List<MZTabError> messages, List<String> reasons) {
        List<MZTabError> all = new ArrayList<>(messages);
        reasons.forEach(r -> all.add(refusal(r)));
        return new UpgradeResult(UpgradeStatus.REFUSED, all, List.of(), List.of(), List.of(), Optional.empty());
    }

    private static MZTabError refusal(String reason) {
        return new MZTabError(LogicalErrorType.UpgradeRefused, -1, reason);
    }

    /** A parsed file and all of its validation messages. */
    private record Checked(@jakarta.annotation.Nullable MzTab model, List<ValidationMessage> messages) {
    }

    /**
     * Validates a file at Info level with no limit on the message count, then runs the
     * extra checks if the file could be read.
     */
    private static Checked check(Path file, UpgradeOptions options) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        MZTabErrorList errors = parser.parse(OutputStream.nullOutputStream(), MZTabErrorType.Level.Info,
            Integer.MAX_VALUE);
        List<ValidationMessage> messages = new ArrayList<>(errors.convertToValidationMessages());
        MzTab model = parser.getMZTabFile();
        if (model != null) {
            for (UpgradeCheck extra : options.extraChecks()) {
                messages.addAll(extra.check(model));
            }
        }
        return new Checked(model, messages);
    }

    /**
     * Turns the events into messages with the line numbers of the output. An event
     * without anchor, or whose anchor a later rule removed, gets line -1.
     */
    private static List<MZTabError> resolve(UpgradeDocument doc, List<UpgradeEvent> events) {
        List<MZTabError> result = new ArrayList<>(events.size());
        for (UpgradeEvent event : events) {
            int line = lineNumber(doc, event.anchor());
            String[] args = event.args().clone();
            if ((event.type() == LogicalErrorType.UpgradeFactorsRemoved
                || event.type() == LogicalErrorType.UpgradeNullFactors) && args.length > 0) {
                args[args.length - 1] = String.valueOf(line);
            }
            result.add(new MZTabError(event.type(), line, args));
        }
        return result;
    }

    private static int lineNumber(UpgradeDocument doc, @jakarta.annotation.Nullable Line anchor) {
        if (anchor == null || doc.lines().stream().noneMatch(l -> l == anchor)) {
            return -1;
        }
        return doc.lineNumberOf(anchor);
    }

    private static int lineNumber(ValidationMessage message) {
        Long line = message.getLineNumber();
        return line == null ? -1 : line.intValue();
    }

    /** E.g. {@code [Warn-1043] line 12: Column ...}, with the output's line number. */
    private static String describe(ValidationMessage message) {
        if (message.getCode() != null) {
            return message.getCode().strip();
        }
        return message.getMessageType() + ": " + message.getMessage();
    }

    /**
     * The output's errors and warnings, compared with the input's.
     *
     * @param blocking the messages that refuse the upgrade: every error, and every
     * warning the input did not have
     * @param reasons one refusal reason per blocking message, in the same order
     * @param inputWarnings the warnings the input already had
     */
    record Classification(List<ValidationMessage> blocking, List<String> reasons,
        List<ValidationMessage> inputWarnings) {
    }

    /**
     * Classifies the output's messages by {@link MessageKey}. Info messages are not
     * classified, and input messages that the upgrade removes are not looked at.
     *
     * @param input all messages of the input
     * @param output all messages of the output
     * @return the classification
     */
    static Classification classify(List<ValidationMessage> input, List<ValidationMessage> output) {
        Set<MessageKey> inInput = new HashSet<>();
        input.forEach(m -> inInput.add(MessageKey.of(m)));
        List<ValidationMessage> blocking = new ArrayList<>();
        List<String> reasons = new ArrayList<>();
        List<ValidationMessage> inputWarnings = new ArrayList<>();
        for (ValidationMessage m : output) {
            MessageKey key = MessageKey.of(m);
            boolean known = inInput.contains(key);
            if (m.getMessageType() == MessageTypeEnum.ERROR) {
                blocking.add(m);
                if (known) {
                    reasons.add("the error was already in the input: " + describe(m));
                } else if (CV_VERSION_UNAVAILABLE.equals(key.code())) {
                    reasons.add("the upgrade made the file use a vocabulary whose release is not available: "
                        + describe(m) + "; use --cvForce to validate against the closest available release");
                } else {
                    reasons.add("the output has an error that the input did not have: " + describe(m));
                }
            } else if (m.getMessageType() == MessageTypeEnum.WARN) {
                if (known) {
                    inputWarnings.add(m);
                } else {
                    blocking.add(m);
                    reasons.add("new warning in the output, a bug in the upgrade: " + describe(m));
                }
            }
        }
        return new Classification(blocking, reasons, inputWarnings);
    }
}
