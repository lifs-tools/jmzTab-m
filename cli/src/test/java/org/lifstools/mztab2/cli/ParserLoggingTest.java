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
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.Options;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.slf4j.LoggerFactory;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * At DEBUG, the parser and the semantic validation say what they do, stage by
 * stage; at TRACE also per metadata key and message; at INFO nothing.
 */
class ParserLoggingTest {

    private static final String[] LOGGERS = {"org.lifstools", "uk.ac.ebi.pride.jmztab2"};

    @TempDir
    Path tempDir;

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Level[] levels = new Level[LOGGERS.length];

    @BeforeEach
    void attach() {
        LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
        appender.setContext(ctx);
        appender.start();
        for (int i = 0; i < LOGGERS.length; i++) {
            Logger logger = ctx.getLogger(LOGGERS[i]);
            levels[i] = logger.getLevel();
            logger.addAppender(appender);
        }
    }

    @AfterEach
    void detach() {
        LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
        for (int i = 0; i < LOGGERS.length; i++) {
            Logger logger = ctx.getLogger(LOGGERS[i]);
            logger.detachAppender(appender);
            logger.setLevel(levels[i]);
        }
    }

    private void level(Level level) {
        LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
        for (String name : LOGGERS) {
            ctx.getLogger(name).setLevel(level);
        }
    }

    private File example() throws Exception {
        Path file = tempDir.resolve("example.mztab");
        try (InputStream in = getClass().getResourceAsStream("/metabolomics/lipidomics-example.mzTab")) {
            Files.copy(in, file);
        }
        return file.toFile();
    }

    private void parse() throws Exception {
        new MzTabFileParser(example()).parse(new ByteArrayOutputStream(),
            MZTabErrorType.Level.Info, 500);
    }

    private List<String> messages(Level level, String loggerSuffix) {
        return appender.list.stream()
            .filter(e -> e.getLevel() == level && e.getLoggerName().endsWith(loggerSuffix))
            .map(ILoggingEvent::getFormattedMessage).toList();
    }

    @Test
    void parseAtDebugLogsSectionsAndSummary() throws Exception {
        level(Level.DEBUG);
        parse();
        List<String> debug = messages(Level.DEBUG, ".MzTabFileParser");
        assertTrue(debug.stream().anyMatch(m -> m.startsWith("Section MTD starts at line ")), debug.toString());
        assertTrue(debug.stream().anyMatch(m -> m.startsWith("Section SML starts at line ")), debug.toString());
        assertTrue(debug.stream().anyMatch(m -> m.startsWith("Header SMH at line ")), debug.toString());
        assertTrue(debug.stream().anyMatch(m -> m.startsWith("refineReferences: ")), debug.toString());
        assertTrue(debug.stream().anyMatch(m -> m.startsWith("Parsed ")), debug.toString());
        assertTrue(debug.stream().anyMatch(m -> m.startsWith("Section SMF ends at line ") && m.endsWith(", 4 rows")), debug.toString());
    }

    @Test
    void parseAtInfoLogsNothing() throws Exception {
        level(Level.INFO);
        parse();
        assertTrue(appender.list.stream().noneMatch(e -> e.getLevel().toInt() <= Level.INFO.toInt()),
            appender.list.toString());
    }

    @Test
    void traceLogsMetadataKeysAndMessages() throws Exception {
        level(Level.TRACE);
        // a hash without hash_method: Warn-2033; the example has no other
        // message, as the inferred profile is not reported for mzTab-M 2.0 (#422)
        Path file = example().toPath();
        Files.writeString(file, Files.readString(file).replaceFirst(
            "(MTD\tms_run\\[1\\]-location\t[^\n]*\n)", "$1MTD\tms_run[1]-hash\tabc\n"));
        new MzTabFileParser(file.toFile()).parse(new ByteArrayOutputStream(),
            MZTabErrorType.Level.Info, 500);
        assertTrue(messages(Level.TRACE, ".MTDLineParser").stream()
            .anyMatch(m -> m.contains("mzTab-version")), appender.list.toString());
        assertTrue(messages(Level.TRACE, ".MZTabErrorList").stream()
            .anyMatch(m -> m.contains("[Warn-2033]")), appender.list.toString());
    }

    @Test
    void semanticValidationAtDebugLogsRules() throws Exception {
        level(Level.DEBUG);
        Path mapping = Files.writeString(tempDir.resolve("mapping.xml"), MAPPING);
        Options options = new Options();
        String checkOpt = MZTabCommandLine.addCheckOption(options);
        String checkSemanticOpt = MZTabCommandLine.addCheckSemanticOption(options);
        CommandLine line = new DefaultParser().parse(options,
            new String[]{"-" + checkOpt, example().getAbsolutePath(), "-" + checkSemanticOpt,
                mapping.toString()});
        MZTabCommandLine.handleValidation(line, checkOpt,
            new PrintStream(new ByteArrayOutputStream(), true, "UTF-8"), MZTabErrorType.Level.Info,
            checkSemanticOpt, false, false);
        List<String> debug = messages(Level.DEBUG, ".CvMappingValidator");
        assertTrue(debug.stream().anyMatch(m -> m.startsWith("Rule sample_disease_must: ")),
            debug.toString());
        assertFalse(debug.isEmpty());
    }

    @Test
    void summaryAfterFatalErrorCountsTheLines() throws Exception {
        level(Level.DEBUG);
        // a metadata line after the tables stops the line loop (LineOrder)
        File file = example();
        Files.writeString(file.toPath(), Files.readString(file.toPath()) + "MTD\tdescription\tlate\n");
        new MzTabFileParser(file).parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 500);
        List<String> debug = messages(Level.DEBUG, ".MzTabFileParser");
        assertTrue(debug.stream().anyMatch(m -> m.startsWith("Parsed ") && !m.startsWith("Parsed 0 ")),
            debug.toString());
    }

    @Test
    void overflowLogsNoUnresolvedLines() throws Exception {
        level(Level.INFO);
        new MzTabFileParser(example()).parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 1);
        assertTrue(appender.list.stream().noneMatch(e -> e.getFormattedMessage().contains("line -1")),
            appender.list.toString());
    }

    private static final String MAPPING = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        + "<CvMapping modelName=\"test\" modelURI=\"https://example.org/model\" modelVersion=\"2.0.0\">\n"
        + "  <CvReferenceList><CvReference cvName=\"DOID\" cvIdentifier=\"DOID\"/></CvReferenceList>\n"
        + "  <CvMappingRuleList>\n"
        + "    <CvMappingRule id=\"sample_disease_must\" cvElementPath=\"/metadata/sample/@disease\" requirementLevel=\"MUST\""
        + " scopePath=\"/metadata/sample\" cvTermsCombinationLogic=\"OR\">\n"
        + "      <CvTerm termAccession=\"DOID:4\" useTerm=\"false\" termName=\"disease\" isRepeatable=\"true\" allowChildren=\"true\" cvIdentifierRef=\"DOID\"/>\n"
        + "    </CvMappingRule>\n"
        + "  </CvMappingRuleList>\n"
        + "</CvMapping>\n";
}
