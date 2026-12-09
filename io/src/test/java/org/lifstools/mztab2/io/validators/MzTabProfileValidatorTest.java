/*
 * Copyright 2024 LIFS Tools Consortium.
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
package org.lifstools.mztab2.io.validators;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.model.MzTabProfile;
import org.lifstools.mztab2.test.utils.ClassPathFile;
import org.lifstools.mztab2.test.utils.ExtractClassPathFiles;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;

/**
 * Tests for {@link MzTabProfileValidator}, in particular the declared profile
 * M+S+F (HUPO-PSI/mzTab-M#199).
 *
 * @author nilshoffmann
 */
public class MzTabProfileValidatorTest {

    @RegisterExtension
    static final ExtractClassPathFiles EXTRACT_FILES = new ExtractClassPathFiles(
        ClassPathFile.MSF_FEATURE_ALIGNMENT,
        ClassPathFile.XCMS_EXAMPLE
    );

    private MZTabErrorList parse(File file) throws IOException {
        MzTabFileParser parser = new MzTabFileParser(file);
        parser.parse(System.err, MZTabErrorType.Level.Info, 500);
        return parser.getErrorList();
    }

    private MZTabErrorList parse(ClassPathFile resource) throws IOException {
        return parse(new File(EXTRACT_FILES.getBaseDir(), resource.fileName()));
    }

    private File modifiedCopy(ClassPathFile resource, String name, String from, String to, String append)
        throws IOException {
        File source = new File(EXTRACT_FILES.getBaseDir(), resource.fileName());
        String content = new String(Files.readAllBytes(source.toPath()), StandardCharsets.UTF_8);
        if (from != null) {
            Assertions.assertTrue(content.contains(from), from);
            content = content.replace(from, to);
        }
        if (append != null) {
            content = content + append;
        }
        File target = new File(EXTRACT_FILES.getBaseDir(), name);
        Files.write(target.toPath(), content.getBytes(StandardCharsets.UTF_8));
        return target;
    }

    private long count(MZTabErrorList errors, MZTabErrorType type) {
        long n = 0;
        for (int i = 0; i < errors.size(); i++) {
            if (errors.getError(i).getType() == type) {
                n++;
            }
        }
        return n;
    }

    @Test
    public void inferProfileCoversAllCombinations() {
        Assertions.assertEquals(MzTabProfile.M, MzTabProfileValidator.inferProfile(false, false, false));
        Assertions.assertEquals(MzTabProfile.M_S, MzTabProfileValidator.inferProfile(true, false, false));
        Assertions.assertEquals(MzTabProfile.M_F, MzTabProfileValidator.inferProfile(false, true, false));
        Assertions.assertEquals(MzTabProfile.M_F_E, MzTabProfileValidator.inferProfile(false, true, true));
        Assertions.assertEquals(MzTabProfile.M_S_F, MzTabProfileValidator.inferProfile(true, true, false));
        Assertions.assertEquals(MzTabProfile.M_S_F_E, MzTabProfileValidator.inferProfile(true, true, true));
        Assertions.assertNull(MzTabProfileValidator.inferProfile(false, false, true));
        Assertions.assertNull(MzTabProfileValidator.inferProfile(true, false, true));
    }

    @Test
    public void declaredMsfWithSmlAndSmfIsInfoOnly() throws Exception {
        MZTabErrorList errors = parse(ClassPathFile.MSF_FEATURE_ALIGNMENT);
        for (int i = 0; i < errors.size(); i++) {
            MZTabError e = errors.getError(i);
            Assertions.assertEquals(MZTabErrorType.Level.Info, e.getType().getLevel(),
                "Unexpected message: " + e);
        }
        Assertions.assertEquals(1, count(errors, LogicalErrorType.ProfileMSFDeclared), errors.toString());
        Assertions.assertEquals(0, count(errors, LogicalErrorType.ProfileMSFDiscouraged), errors.toString());
    }

    @Test
    public void declaredMsfWithSmeRowsIsForbidden() throws Exception {
        File file = modifiedCopy(ClassPathFile.MSF_FEATURE_ALIGNMENT, "msf-with-sme.mztab",
            "MTD\tdatabase[1]-uri\tnull\n",
            "MTD\tdatabase[1]-uri\tnull\nMTD\tid_confidence_measure[1]\t[MS, MS:1002890, fragmentation score, ]\n",
            "\nSEH\tSME_ID\tevidence_input_id\tdatabase_identifier\tchemical_formula\tsmiles\tinchi\tchemical_name\turi\tderivatized_form\tadduct_ion\texp_mass_to_charge\tcharge\ttheoretical_mass_to_charge\tspectra_ref\tidentification_method\tms_level\tid_confidence_measure[1]\trank\n"
            + "SME\t1\tms_run[1]:scan=8\tnull\tnull\tnull\tnull\tnull\tnull\tnull\t[M+H]1+\t116.0703\t1\t116.0703\tms_run[1]:controllerType=0 controllerNumber=1 scan=8\t[,, database search,]\t[MS, MS:1000511, ms level, 1]\t957\t1\n");
        MZTabErrorList errors = parse(file);
        Assertions.assertTrue(count(errors, LogicalErrorType.ProfileTableForbidden) > 0, errors.toString());
    }

    @Test
    public void undeclaredSmlAndSmfStillWarns() throws Exception {
        MZTabErrorList errors = parse(ClassPathFile.XCMS_EXAMPLE);
        Assertions.assertEquals(1, count(errors, LogicalErrorType.ProfileMSFDiscouraged), errors.toString());
        Assertions.assertEquals(0, count(errors, LogicalErrorType.ProfileMSFDeclared), errors.toString());
        boolean sml1 = false;
        for (int i = 0; i < errors.size(); i++) {
            MZTabError e = errors.getError(i);
            if (e.getType() == LogicalErrorType.ProfileSmfIdRefsRequired && e.toString().contains("\"1\"")) {
                sml1 = true;
            }
        }
        Assertions.assertTrue(sml1, errors.toString());
    }

    @Test
    public void msfSmlRowWithoutSmfRefIsError() throws Exception {
        File file = modifiedCopy(ClassPathFile.MSF_FEATURE_ALIGNMENT, "msf-sml-no-ref.mztab",
            "SML\t1\t1\tnull", "SML\t1\tnull\tnull", null);
        MZTabErrorList errors = parse(file);
        Assertions.assertEquals(1, count(errors, LogicalErrorType.ProfileSmfIdRefsRequired), errors.toString());
    }
}
