/*
 * Copyright 2019 LIFS Tools Consortium.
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
package uk.ac.ebi.pride.jmztab2.utils.errors;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 *
 * @author nilshoffmann
 */
public class MZTabErrorTypeMapTest {

    /**
     * Test of getType method, of class MZTabErrorTypeMap.
     */
    @Test
    public void testGetType() {
        MZTabErrorTypeMap instance = new MZTabErrorTypeMap();
        
        for(MZTabErrorType formatErrorType: FormatErrorType.getValues()) {
            assertEquals(formatErrorType, instance.getType(formatErrorType.getCode()));
        }
        for(MZTabErrorType logicalErrorType:LogicalErrorType.getValues()) {
            assertEquals(logicalErrorType, instance.getType(logicalErrorType.getCode()));
        }
        for(MZTabErrorType crossCheckErrorType:CrossCheckErrorType.getValues()) {
            assertEquals(crossCheckErrorType, instance.getType(crossCheckErrorType.getCode()));
        }
    }

    /**
     * Test of getTypeMap method, of class MZTabErrorTypeMap.
     */
    @Test
    public void testGetTypeMap() {
        MZTabErrorTypeMap instance = new MZTabErrorTypeMap();
        Map<Integer, MZTabErrorType> result = instance.getTypeMap();
        // 100 base error types + 1 format (MZTabProfile) + 10 logical profile types + 1 logical DuplicateColumnHeader
        // + 1 logical MsRunUsiIdentifierInvalid + 1 cross check (CvAccessionMalformed) + 7 cross check CV version types (3017-3023)
        // + 2 cross check CV term lookup types (3024, 3025) + 3 logical reference checks
        // + 1 logical StudyVariableFactorsRemoved + 1 logical ReferenceBeforeDefinition
        // + 1 logical MzTabVersionMismatch + 1 logical StudyVariableNameNotParameter
        // + 7 format (1039-1045) + 3 logical (2069-2071) + 1 cross check Smiles (#250)
        // + 1 logical ProfileMSFDeclared (2073) + 12 logical upgrade messages (2075-2086)
        // + 1 logical MzTabVersionNotFirst (2087).
        // + 1 logical AssayNameMissing (2088, #336)
        // + 1 format LineNotParsed (1046) + 1 logical ParserFailure (2089).
        // + 1 format JsonUnknownProperty (1047, #284).
        // + 1 format JsonTypeMismatch (1048, #285).
        // + 1 format MTDUnknownKey (1049, #92).
        // + 1 logical NoDatabaseVersion (2091, #403)
        // + 1 format BareIndexReference (1050, #404)
        // + 1 logical NullReliability (2092, #400)
        // + 1 format JoinedReferenceList (1051, #406)
        // + 1 logical DuplicateRowId (2093, #413)
        // + 1 format IntegerBelowMinimum (1052, #415)
        // + 1 logical NegativeCharge (2094, #415)
        // + 1 format OptColumnNameDot (1053, #419)
        // - 22 codes of mzTab 1.0 protein/peptide error types that no code path
        // emits any more (#510); the catalogue keeps its numbering gaps
        assertEquals(162, result.size());
        // + 2 format InfinityValue (1056) and ScientificNotation (1057, #384)
        assertEquals(162, result.size());
        // + 1 format MTDDefineLabelCase (1058, #417)
        // + 1 logical UndeclaredDatabasePrefix (2099, #418)
        // + 1 format ColunitQuantificationColumnWarn (1059), 2 logical MsRunFormatPairing (2100) and ColunitQuantificationColumn (2101) (#421)
        assertEquals(162, result.size());
        assertEquals(162, result.size());
        // + 1 format JoinedReferenceList (1051, #406)
        // + 3 logical AmbiguityCodeRequired, AmbiguityCodeSingleRef, SmeNotReferenced (2095-2097, #382)
        assertEquals(162, result.size());
        // + 2 format ColumnOrder, OptionalColumnNotAtEnd (1054, 1055, #414)
        // + 1 logical RelatedSpectrumUsiInvalid (2102, #389)
        // + 1 logical StudyVariableGroupTypeNotStato (2103, #386)
        // + 1 cross check CvTermNotRepeatable (3026, #456)
        assertEquals(162, result.size());
    }
    
}
