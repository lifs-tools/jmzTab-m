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
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.OutputStreamAppender;
import java.io.FileDescriptor;
import java.io.FileOutputStream;

/**
 * Writes debug and trace events to the process's standard error, also while
 * the command line redirects {@code System.err} into the validation output.
 * Events at INFO and above are left to the console appender.
 */
public class RealStderrAppender extends OutputStreamAppender<ILoggingEvent> {

    @Override
    public void start() {
        if (getOutputStream() == null) {
            // not closed with the appender: it is the process's stderr
            setOutputStream(new FileOutputStream(FileDescriptor.err) {
                @Override
                public void close() {
                    // keep stderr open
                }
            });
        }
        super.start();
    }

    @Override
    protected void append(ILoggingEvent event) {
        if (event.getLevel().isGreaterOrEqual(Level.INFO)) {
            return;
        }
        super.append(event);
    }
}
