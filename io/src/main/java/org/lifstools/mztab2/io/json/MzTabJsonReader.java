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
package org.lifstools.mztab2.io.json;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.lifstools.mztab2.model.MzTab;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;

/**
 * Reads mzTab-M JSON into the model and reports what it could not read as
 * validation messages with their JSON path, e.g. a key that is not part of
 * mzTab-M (Warn-1047, #284), instead of dropping it silently.
 *
 * <p>
 * The messages are meant to be reported with those of the parser: pass them
 * to {@link org.lifstools.mztab2.io.MzTabFileParser#inputMessages(List)}
 * before parsing the TSV that the model is written to.
 * </p>
 */
public final class MzTabJsonReader {

    private final ObjectMapper mapper;

    /**
     * A reader with the mapper of {@link #createMapper()}.
     */
    public MzTabJsonReader() {
        this(createMapper());
    }

    /**
     * A reader that uses the given mapper; its configuration is kept, the
     * problem handler is added for each read.
     *
     * @param mapper the mapper
     */
    public MzTabJsonReader(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * The mapper for mzTab-M JSON: unknown keys do not stop reading, they
     * are reported by {@link #read(File)}.
     *
     * @return a new mapper
     */
    public static ObjectMapper createMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false); // nosemgrep: mztab-jackson-unknown-properties-silent unknown keys are reported via JsonProblemHandler in read()
        mapper.configure(DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES, false);
        return mapper;
    }

    /**
     * Reads a JSON file.
     *
     * @param file the file
     * @return the model, null for a file with the JSON value null, and the
     * messages
     * @throws IOException if the file can not be read or is not mzTab-M JSON
     */
    public Result read(File file) throws IOException {
        JsonProblemHandler handler = new JsonProblemHandler();
        MzTab mzTab = reader(handler).readValue(file);
        return new Result(mzTab, handler.messages());
    }

    /**
     * Reads JSON from a stream; the stream is not closed.
     *
     * @param in the stream
     * @return the model, null for the JSON value null, and the messages
     * @throws IOException if the stream can not be read or is not mzTab-M
     * JSON
     */
    public Result read(InputStream in) throws IOException {
        JsonProblemHandler handler = new JsonProblemHandler();
        MzTab mzTab = reader(handler).readValue(in);
        return new Result(mzTab, handler.messages());
    }

    private ObjectReader reader(JsonProblemHandler handler) {
        return mapper.readerFor(MzTab.class).withHandler(handler);
    }

    /**
     * The model read and the messages about the input, in the order of the
     * input.
     *
     * @param mzTab the model, may be null
     * @param messages the messages, never null
     */
    public record Result(MzTab mzTab, List<MZTabError> messages) {

        public Result {
            messages = List.copyOf(messages);
        }
    }
}
