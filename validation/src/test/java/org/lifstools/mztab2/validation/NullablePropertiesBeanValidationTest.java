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
package org.lifstools.mztab2.validation;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import org.junit.jupiter.api.Test;
import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.Database;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.MsRun;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.Parameter;
import org.lifstools.mztab2.model.ValidationMessage;

/**
 * A parameter without a value, an assay without a name and a database with
 * the uri null are valid mzTab-M (#306), so the bean validator does not
 * report them.
 */
public class NullablePropertiesBeanValidationTest {

    /** Bean violations are reported as "path: message". */
    private static final Pattern NULLABLE = Pattern.compile(
        "metadata\\.(msRun\\[0\\]\\.format\\.value|assay\\[0\\]\\.name|database\\[0\\]\\.uri):.*");

    private static MzTab mzTab() {
        MsRun msRun = new MsRun().id(1).
            format(new Parameter().cvLabel("MS").cvAccession("MS:1000584").
                name("mzML file").value(null));
        Assay assay = new Assay().id(1).name(null).addMsRunRefItem(msRun);
        Database database = new Database().id(1).
            param(new Parameter().name("no database").value(null)).
            prefix("null").version("Unknown").uri(null);
        return new MzTab().metadata(new Metadata().
            mzTabVersion("2.0.0-M").mzTabID("ID").
            addMsRunItem(msRun).addAssayItem(assay).addDatabaseItem(database));
    }

    @Test
    void nullValueNameAndUriAreNotReported() {
        List<String> messages = new MzTabBeanValidator().validate(mzTab()).stream().
            map(ValidationMessage::getMessage).collect(Collectors.toList());
        assertFalse(messages.isEmpty(), "the minimal file should still have other violations");
        assertEquals(List.of(), messages.stream().
            filter(m -> NULLABLE.matcher(m).matches()).collect(Collectors.toList()));
    }
}
