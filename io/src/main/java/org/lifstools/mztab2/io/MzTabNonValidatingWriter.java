/* 
 * Copyright 2018 LIFS Tools Consortium.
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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.dataformat.csv.CsvMapper;
import com.fasterxml.jackson.dataformat.csv.CsvSchema;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.MzTabProfile;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Objects;
import java.util.regex.Pattern;
import org.lifstools.mztab2.model.Comment;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import uk.ac.ebi.pride.jmztab2.model.Section;
import org.lifstools.mztab2.io.serialization.Serializers;
import java.util.List;
import java.util.Collections;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;

/**
 * <p>
 * MzTabNonValidatingWriter allows to write MzTab objects without additional
 * validation checks. Use this if you are sure that your object structure
 * conforms to the mzTab constraints. Otherwise, use the
 * MzTabValidatingWriter.</p>
 *
 * <p>
 * To create a non-validating instance, call:</p>
 * {@code MzTabWriter plainWriter = new MzTabNonValidatingWriter();}
 * <p>
 * To create a <b>validating</b> writer using the default checks also applied by
 * the parser, call:</p>
 * {@code MzTabWriter validatingWriter = new MzTabValidatingWriter.Default();}
 *
 * @author nilshoffmann
 * @see MzTabValidatingWriter
 */
@Slf4j
public class MzTabNonValidatingWriter implements MzTabWriter<Void> {

    private static final Pattern LINE_BREAK = Pattern.compile("\\R+");

    private final MzTabWriterDefaults writerDefaults;

    public MzTabNonValidatingWriter() {
        this.writerDefaults = new MzTabWriterDefaults();
    }

    public MzTabNonValidatingWriter(MzTabWriterDefaults writerDefaults) {
        this.writerDefaults = writerDefaults;
    }

    /**
     * <p>
     * Write the mzTab object to the provided output stream writer.</p>
     *
     * This method does not close the output stream but will issue a
     * <code>flush</code> on the provided output stream writer!
     *
     * @param writer a {@link java.io.OutputStreamWriter} object.
     * @param mzTab a {@link org.lifstools.mztab2.model.MzTab} object.
     * @throws java.io.IOException if any.
     */
    @Override
    public Optional<Void> write(OutputStreamWriter writer, MzTab mzTab) throws IOException {
        if (!writer.getEncoding().
            equals("UTF8")) {
            throw new IllegalArgumentException(
                "OutputStreamWriter encoding must be UTF8 but is " + writer.
                    getEncoding());
        }
        writeMzTab(mzTab, writer);
        return Optional.empty();
    }

    /**
     * <p>
     * Write the mzTab object to the provided path.</p>
     *
     *
     * @param path a {@link java.nio.file.Path} object.
     * @param mzTab a {@link org.lifstools.mztab2.model.MzTab} object.
     * @return the validation messages.
     * @throws java.io.IOException if any.
     */
    @Override
    public Optional<Void> write(Path path, MzTab mzTab) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
            StandardOpenOption.WRITE)) {
            writeMzTab(mzTab, writer);
        }
        return Optional.empty();
    }

    void writeMzTab(MzTab mzTab, final Writer writer) throws IOException {
        if (writerDefaults.isWriteComments()) {
            writeComments(mzTab.getComment(), writer);
        }
        writeMetadataWithJackson(mzTab, writer);
        MzTabProfile profile = mzTab.getMetadata() == null ? null : mzTab.
            getMetadata().getMzTabProfile();
        if (isWritten(mzTab.getSmallMoleculeSummary(), profile, "S")) {
            writer.write("\n");
            writeSmallMoleculeSummaryWithJackson(mzTab, writer);
        }
        if (isWritten(mzTab.getSmallMoleculeFeature(), profile, "F")) {
            writer.write("\n");
            writeSmallMoleculeFeaturesWithJackson(mzTab, writer);
        }
        if (isWritten(mzTab.getSmallMoleculeEvidence(), profile, "E")) {
            writer.write("\n");
            writeSmallMoleculeEvidenceWithJackson(mzTab, writer);
        }
        writer.flush();
    }

    /**
     * Writes the comments at the top of the file, before the metadata (#238):
     * the model does not record where a comment was, and a comment may be
     * placed anywhere. Comments with a line number come first, in the order
     * of their line numbers, then the others, in list order. The line numbers
     * are where the comments were read from; the written file has its own.
     * A line break in a comment is written as a space, so that a comment
     * stays one line.
     */
    static void writeComments(@jakarta.annotation.Nullable List<Comment> comments, Writer writer) throws IOException {
        if (comments == null) {
            return;
        }
        List<Comment> ordered = comments.stream().filter(Objects::nonNull)
            .sorted(Comparator.comparing(Comment::getLineNumber,
                Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();
        for (Comment comment : ordered) {
            String msg = comment.getMsg() == null ? "" : LINE_BREAK.matcher(
                comment.getMsg().strip()).replaceAll(" ");
            writer.write(Section.Comment.getPrefix());
            if (!msg.isEmpty()) {
                writer.write(MZTabConstants.TAB);
                writer.write(msg);
            }
            writer.write(MZTabConstants.NEW_LINE);
        }
    }

    /**
     * A table without rows is written (as its header) only if the file
     * declares no profile, as in mzTab-M 2.0, or its profile has the table.
     * Otherwise e.g. a profile "M" file would be written with three tables.
     */
    static boolean isWritten(@jakarta.annotation.Nullable List<?> rows, @jakarta.annotation.Nullable MzTabProfile profile, String table) {
        return (rows != null && !rows.isEmpty()) || profile == null || Arrays.
            asList(profile.getValue().split("\\+")).contains(table);
    }

    void writeMetadataWithJackson(MzTab mztabfile, Writer writer) throws IOException {
        CsvMapper mapper = writerDefaults.metadataMapper();
        CsvSchema schema = writerDefaults.metaDataSchema(mapper);
        
        try {
            mapper.writer(schema).
                writeValue(writer, mztabfile.getMetadata());
        } catch (JsonProcessingException ex) {
            throw new IOException(ex);
        }
    }

    void writeSmallMoleculeSummaryWithJackson(MzTab mztabfile, Writer writer) throws IOException {
        CsvMapper mapper = writerDefaults.smallMoleculeSummaryMapper();
        try {
            CsvSchema schema = writerDefaults.smallMoleculeSummarySchema(mapper,
                mztabfile);
            mapper.writer(schema).
                withAttribute(Serializers.CSV_SCHEMA_ATTRIBUTE, schema).
                writeValue(writer, Optional.ofNullable(mztabfile.getSmallMoleculeSummary()).
                    orElse(Collections.emptyList()));
        } catch (JsonProcessingException | MZTabException ex) {
            throw new IOException(ex);
        }
    }

    void writeSmallMoleculeFeaturesWithJackson(MzTab mztabfile, Writer writer) throws IOException {
        CsvMapper mapper = writerDefaults.smallMoleculeFeatureMapper();
        try {
            CsvSchema schema = writerDefaults.smallMoleculeFeatureSchema(mapper,
                mztabfile);
            mapper.writer(schema).
                withAttribute(Serializers.CSV_SCHEMA_ATTRIBUTE, schema).
                writeValue(writer, Optional.ofNullable(mztabfile.getSmallMoleculeFeature()).
                    orElse(Collections.emptyList()));
        } catch (JsonProcessingException | MZTabException ex) {
            throw new IOException(ex);
        }
    }

    void writeSmallMoleculeEvidenceWithJackson(MzTab mztabfile, Writer writer) throws IOException {
        CsvMapper mapper = writerDefaults.smallMoleculeEvidenceMapper();
        try {
            CsvSchema schema = writerDefaults.
                smallMoleculeEvidenceSchema(mapper,
                    mztabfile);
            mapper.writer(schema).
                withAttribute(Serializers.CSV_SCHEMA_ATTRIBUTE, schema).
                writeValue(writer, Optional.ofNullable(mztabfile.getSmallMoleculeEvidence()).
                    orElse(Collections.emptyList()));
        } catch (JsonProcessingException | MZTabException ex) {
            throw new IOException(ex);
        }
    }

}
