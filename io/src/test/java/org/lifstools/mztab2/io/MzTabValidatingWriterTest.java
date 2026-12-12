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

import org.lifstools.mztab2.model.ValidationMessage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStreamWriter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 *
 * @author nilshoffmann
 */
public class MzTabValidatingWriterTest {

    /**
     * Test of write method, of class MzTabValidatingWriter.
     */
    @Test
    public void testWrite_OutputStreamWriter_MzTab() throws Exception {
        MzTabValidatingWriter writer = new MzTabValidatingWriter();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Optional<List<ValidationMessage>> messages = writer.write(
            new OutputStreamWriter(baos), MzTabTestData.create2_0TestFile());
        assertValidationMessages(messages);
    }
    
    private void assertValidationMessages(Optional<List<ValidationMessage>> messages) {
        System.out.println("Validation messages: " + messages.get().
            toString());
        // create2_0TestFile is a metadata-only file (no SML/SMF/SME sections),
        // i.e. profile M. The conditional metadata fields quantification_method
        // and database are therefore NOT required and no longer reported. Only
        // the profile-independent metadata errors remain.
        // create2_0TestFile declares mzTab-M 2.0.0-M: one Warn-2072 (#297), left out below.
        Assertions.assertEquals(1, messages.get().stream().
            filter(m -> m.getCode().contains("2072")).count(), messages.get().toString());
        // The profile is checked also when the file has errors (#420): the
        // inferred profile M (Info-2052) and three fields that profile M does
        // not need (Info-2057).
        Assertions.assertEquals(1, messages.get().stream().
            filter(m -> m.getCode().contains("Info-2052")).count(), messages.get().toString());
        Assertions.assertEquals(3, messages.get().stream().
            filter(m -> m.getCode().contains("Info-2057")).count(), messages.get().toString());
        // its ms_run[2] has a format without id_format: one Warn-2100 (#421), left out below.
        Assertions.assertEquals(1, messages.get().stream().
            filter(m -> m.getCode().contains("2100")).count(), messages.get().toString());
        messages = Optional.of(messages.get().stream().
            filter(m -> !m.getCode().contains("2072") && !m.getCode().contains("2100")).
            filter(m -> m.getMessageType() == ValidationMessage.MessageTypeEnum.ERROR).
            collect(java.util.stream.Collectors.toList()));
        Assertions.assertEquals(4, messages.get().size(), messages.get().toString());
        Assertions.assertEquals(ValidationMessage.MessageTypeEnum.ERROR,
            messages.get().get(0).getMessageType());
        Assertions.assertTrue(messages.get().get(0).getMessage().contains("study_variable[1]"));
        Assertions.assertEquals(ValidationMessage.MessageTypeEnum.ERROR,
            messages.get().get(1).getMessageType());
        Assertions.assertTrue(messages.get().get(1).getMessage().contains("study_variable[2]"));
        Assertions.assertEquals(ValidationMessage.MessageTypeEnum.ERROR,
            messages.get().get(2).getMessageType());
        Assertions.assertTrue(messages.get().get(2).getMessage().contains("ms_run[1]-scan_polarity"));
        Assertions.assertEquals(ValidationMessage.MessageTypeEnum.ERROR,
            messages.get().get(3).getMessageType());
        Assertions.assertTrue(messages.get().get(3).getMessage().contains("ms_run[2]-scan_polarity"));
    }

    /**
     * Test of write method, of class MzTabValidatingWriter.
     */
    @Test
    public void testWrite_Path_MzTab() throws Exception {
        MzTabValidatingWriter writer = new MzTabValidatingWriter();
        File f = File.createTempFile(UUID.randomUUID().
            toString(), ".mztab");
        Optional<List<ValidationMessage>> messages = writer.write(f.toPath(),
            MzTabTestData.create2_0TestFile());
        assertValidationMessages(messages);
    }

}
