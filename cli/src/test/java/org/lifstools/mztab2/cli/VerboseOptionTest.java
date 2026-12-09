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
package org.lifstools.mztab2.cli;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.encoder.PatternLayoutEncoder;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggingEvent;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.HelpFormatter;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.PosixParser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.slf4j.LoggerFactory;

/**
 * --verbose shows what the parser and the validators do, on the terminal's
 * stderr, never in the validation output.
 */
class VerboseOptionTest {

    private static final String[] NAMES = {Logger.ROOT_LOGGER_NAME, "org.lifstools", "uk.ac.ebi.pride.jmztab2"};

    @TempDir
    Path tempDir;

    private final Level[] levels = new Level[NAMES.length];

    private static LoggerContext ctx() {
        return (LoggerContext) LoggerFactory.getILoggerFactory();
    }

    @BeforeEach
    void save() {
        for (int i = 0; i < NAMES.length; i++) {
            levels[i] = ctx().getLogger(NAMES[i]).getLevel();
        }
    }

    @AfterEach
    void restore() {
        for (int i = 0; i < NAMES.length; i++) {
            ctx().getLogger(NAMES[i]).setLevel(levels[i]);
        }
    }

    private static ILoggingEvent event(Level level, String message) {
        Logger logger = ctx().getLogger(MzTabFileParser.class);
        return new LoggingEvent(Logger.class.getName(), logger, level, message, null, null);
    }

    @Test
    void appenderDropsInfoAndAbove() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PatternLayoutEncoder encoder = new PatternLayoutEncoder();
        encoder.setContext(ctx());
        encoder.setPattern("%-5level %logger{0}: %msg%n");
        encoder.start();
        RealStderrAppender appender = new RealStderrAppender();
        appender.setContext(ctx());
        appender.setEncoder(encoder);
        appender.setOutputStream(bytes);
        appender.start();
        appender.doAppend(event(Level.DEBUG, "Section MTD starts at line 1"));
        appender.doAppend(event(Level.INFO, "a validation message"));
        appender.doAppend(event(Level.ERROR, "another"));
        appender.stop();
        assertEquals("DEBUG MzTabFileParser: Section MTD starts at line 1" + System.lineSeparator(),
            bytes.toString(StandardCharsets.UTF_8));
    }

    @Test
    void verboseSetsParserLoggersOnly() {
        Level root = ctx().getLogger(Logger.ROOT_LOGGER_NAME).getLevel();
        MZTabCommandLine.handleVerboseOption();
        assertEquals(Level.DEBUG, ctx().getLogger("org.lifstools").getLevel());
        assertEquals(Level.DEBUG, ctx().getLogger("uk.ac.ebi.pride.jmztab2").getLevel());
        assertEquals(root, ctx().getLogger(Logger.ROOT_LOGGER_NAME).getLevel());
    }

    @Test
    void logLevelTraceIsAccepted() {
        MZTabCommandLine.handleLogLevelOption("trace");
        assertEquals(Level.TRACE, ctx().getLogger("org.lifstools").getLevel());
        assertEquals(Level.TRACE, ctx().getLogger("uk.ac.ebi.pride.jmztab2").getLevel());
    }

    @Test
    void debugEventsDoNotReachStdout() throws Exception {
        Path file = tempDir.resolve("example.mztab");
        try (InputStream in = getClass().getResourceAsStream("/metabolomics/lipidomics-example.mzTab")) {
            Files.copy(in, file);
        }
        Path outFile = tempDir.resolve("out.txt");
        Options options = new Options();
        String outOpt = MZTabCommandLine.addOutFileOption(options);
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        String levelOpt = MZTabCommandLine.addLevelOption(options);
        String serializeOpt = MZTabCommandLine.addSerializeOption(options);
        String deserializeOpt = MZTabCommandLine.addDeserializeOption(options);
        String checkSemanticOpt = MZTabCommandLine.addCheckSemanticOption(options);
        String verboseOpt = MZTabCommandLine.addVerboseOption(options);
        CommandLine line = new PosixParser().parse(options, new String[]{
            "-" + checkOpt, file.toString(), "--" + verboseOpt, "-" + outOpt, outFile.toString()});
        assertTrue(line.hasOption(verboseOpt));
        MZTabCommandLine.handleVerboseOption();

        PrintStream stdout = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            MZTabCommandLine.handleValidationOptions(line, outOpt, levelOpt, serializeOpt,
                deserializeOpt, checkOpt, checkSemanticOpt);
        } finally {
            System.setOut(stdout);
        }
        String out = captured.toString(StandardCharsets.UTF_8);
        String written = Files.readString(outFile);
        assertFalse(out.contains("Section MTD starts at line"), out);
        assertFalse(written.contains("Section MTD starts at line"), written);
        assertTrue(written.contains("[Info-") || written.contains("[Warn-") || written.contains("No structural"), written);
    }

    @Test
    void helpListsVerbose() {
        Options options = new Options();
        MZTabCommandLine.addVerboseOption(options);
        MZTabCommandLine.addLogLevelOption(options);
        StringWriter text = new StringWriter();
        new HelpFormatter().printHelp(new PrintWriter(text), 120, "jmztabm-cli", null, options, 1, 3, null);
        assertTrue(text.toString().contains("--verbose"), text.toString());
        assertTrue(text.toString().contains("Trace"), text.toString());
    }
}
