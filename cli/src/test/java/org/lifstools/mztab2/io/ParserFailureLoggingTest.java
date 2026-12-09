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

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * With --verbose, a failure of the parser is logged once, with its stack
 * trace and its resolved message. In the cli module for logback; in the io
 * package for the parser's test hook.
 */
class ParserFailureLoggingTest {

    @TempDir
    Path tempDir;

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Level level;

    private static Logger logger() {
        return ((LoggerContext) LoggerFactory.getILoggerFactory()).getLogger(MzTabFileParser.class);
    }

    @BeforeEach
    void attach() {
        appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        appender.start();
        level = logger().getLevel();
        logger().setLevel(Level.DEBUG);
        logger().addAppender(appender);
    }

    @AfterEach
    void detach() {
        logger().detachAppender(appender);
        logger().setLevel(level);
    }

    @ParameterizedTest
    @ValueSource(ints = {5, MzTabFileParser.STAGE_AFTER_LINES, MzTabFileParser.STAGE_REFINE})
    void failureIsLoggedOnceWithItsTrace(int stage) throws Exception {
        Path file = tempDir.resolve("example.mztab");
        try (InputStream in = getClass().getResourceAsStream("/metabolomics/lipidomics-example.mzTab")) {
            Files.copy(in, file);
        }
        MzTabFileParser parser = new MzTabFileParser(file.toFile());
        parser.stageHook(at -> {
            if (at == stage) {
                throw new IllegalStateException("boom");
            }
        });
        parser.parse(new ByteArrayOutputStream(), MZTabErrorType.Level.Info, 500);

        List<ILoggingEvent> traces = appender.list.stream()
            .filter(e -> e.getThrowableProxy() != null).toList();
        assertEquals(1, traces.size(), appender.list.toString());
        ILoggingEvent trace = traces.get(0);
        assertEquals("java.lang.IllegalStateException", trace.getThrowableProxy().getClassName());
        assertTrue(trace.getFormattedMessage().contains("[Error-2087]"), trace.getFormattedMessage());
        assertFalse(trace.getFormattedMessage().contains("line -1"), trace.getFormattedMessage());
    }
}
