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
package uk.ac.ebi.pride.jmztab2.model;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lifstools.mztab2.model.ExtendedParameter;
import org.lifstools.mztab2.model.Parameter;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Parsing of mzTab-M 2.1 extended parameters, whose value is a string or a
 * nested parameter (#301).
 */
public class ExtendedParameterParsingTest {

    @Test
    public void aPlainStringValueIsKeptAsString() {
        ExtendedParameter p = MZTabUtils.parseExtendedParam("[, , injection volume, 5 uL]");
        assertNotNull(p);
        assertEquals("injection volume", p.getName());
        assertEquals("5 uL", p.getValue());
        assertNull(p.getValueParameter());
    }

    @Test
    public void anEmptyValueIsNull() {
        ExtendedParameter p = MZTabUtils.parseExtendedParam("[MS, MS:1000031, instrument model, ]");
        assertNotNull(p);
        assertEquals("MS", p.getCvLabel());
        assertEquals("MS:1000031", p.getCvAccession());
        assertNull(p.getValue());
        assertNull(p.getValueParameter());
    }

    @Test
    public void aNestedParameterValueIsParsed() {
        ExtendedParameter p = MZTabUtils.parseExtendedParam(
            "[MS, MS:1000031, instrument model, [MS, MS:1001911, Q Exactive, ]]");
        assertNotNull(p);
        assertEquals("MS:1000031", p.getCvAccession());
        assertEquals("instrument model", p.getName());
        assertNull(p.getValue());
        Parameter nested = p.getValueParameter();
        assertNotNull(nested);
        assertEquals("MS", nested.getCvLabel());
        assertEquals("MS:1001911", nested.getCvAccession());
        assertEquals("Q Exactive", nested.getName());
        assertNull(nested.getValue());
    }

    @Test
    public void aNestedParameterWithoutSpacesIsParsed() {
        // as in the schema's Protocol example
        ExtendedParameter p = MZTabUtils.parseExtendedParam(
            "[MS, MS:1000008, ionization type, [MS,MS:1000073, electrospray ionization, ]]");
        assertNotNull(p);
        assertEquals("MS:1000073", p.getValueParameter().getCvAccession());
        assertEquals("electrospray ionization", p.getValueParameter().getName());
    }

    @Test
    public void aNestedUserParameterWithValueIsParsed() {
        ExtendedParameter p = MZTabUtils.parseExtendedParam("[, , column, [, , length, 150 mm]]");
        assertNotNull(p);
        assertEquals("length", p.getValueParameter().getName());
        assertEquals("150 mm", p.getValueParameter().getValue());
    }

    @Test
    public void quotedNamesMayContainCommas() {
        ExtendedParameter p = MZTabUtils.parseExtendedParam(
            "[, , \"solvent, cold\", [CHEBI, CHEBI:17790, \"methanol, 80 %\", ]]");
        assertNotNull(p);
        assertEquals("solvent, cold", p.getName());
        assertEquals("methanol, 80 %", p.getValueParameter().getName());
    }

    @Test
    public void quotedNamesMayContainBracketsAndBars() {
        ExtendedParameter p = MZTabUtils.parseExtendedParam(
            "[, , \"adduct ] of | ion\", [, , \"[M+H\", \"a, b\"]]");
        assertNotNull(p);
        assertEquals("adduct ] of | ion", p.getName());
        assertEquals("[M+H", p.getValueParameter().getName());
        assertEquals("a, b", p.getValueParameter().getValue());
    }

    @Test
    public void balancedBracketsInAnUnquotedNestedNameAreRead() {
        ExtendedParameter p = MZTabUtils.parseExtendedParam(
            "[, , precursor adduct, [, , [M+H]+, ]]");
        assertNotNull(p);
        assertEquals("[M+H]+", p.getValueParameter().getName());
    }

    @Test
    public void aQuotedBracketedValueIsAString() {
        ExtendedParameter p = MZTabUtils.parseExtendedParam("[, , range, \"[1,2]\"]");
        assertNotNull(p);
        assertEquals("[1,2]", p.getValue());
        assertNull(p.getValueParameter());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "null",
        "no parameter",
        "[, , , value]",
        "[, , name]",
        "[, , name, value, extra]",
        "[, , a, b, c]",
        "[, , name, [1,2]]",
        "[, , name, [, , , ]]",
        "[, , name, [, , inner, [, , too deep, ]]]",
        "[, , name, [, , inner, ]",
        "[, , name, [, , inner, ]]]",
        "[, , \"unterminated, value]",
        "x [, , name, value]",
        "[, , name, value] x",
        "[, , name, [, , inner, ] x]"
    })
    public void invalidValuesAreNotParameters(String value) {
        assertNull(MZTabUtils.parseExtendedParam(value), value);
    }

    @Test
    public void aBarSeparatedListIsParsed() {
        List<ExtendedParameter> list = MZTabUtils.parseExtendedParamList(
            "[, , extraction solvent, [CHEBI, CHEBI:17790, methanol, ]]|[, , extraction temperature, -20 C]");
        assertEquals(2, list.size());
        assertEquals("CHEBI:17790", list.get(0).getValueParameter().getCvAccession());
        assertEquals("-20 C", list.get(1).getValue());
    }

    @Test
    public void spacesAroundBarsAreAccepted() {
        List<ExtendedParameter> list = MZTabUtils.parseExtendedParamList(
            "[, , a, 1] | [, , b, [MS, MS:1, c, ]] |[, , d, 2]");
        assertEquals(3, list.size());
        assertEquals("d", list.get(2).getName());
    }

    @Test
    public void aBarInsideAQuotedNameDoesNotSplitTheList() {
        List<ExtendedParameter> list = MZTabUtils.parseExtendedParamList("[, , \"a|b\", c]");
        assertEquals(1, list.size());
        assertEquals("a|b", list.get(0).getName());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[, , a, 1]|", "[, , a, 1]||[, , b, 2]", "[, , a, 1]|nope"})
    public void anInvalidListIsEmpty(String value) {
        assertTrue(MZTabUtils.parseExtendedParamList(value).isEmpty(), value);
    }
}
