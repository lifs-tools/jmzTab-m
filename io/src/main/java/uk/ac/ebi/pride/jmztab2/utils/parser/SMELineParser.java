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
package uk.ac.ebi.pride.jmztab2.utils.parser;

import java.util.Collections;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.OptColumnMapping;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import uk.ac.ebi.pride.jmztab2.model.IMZTabColumn;
import uk.ac.ebi.pride.jmztab2.model.ISmallMoleculeEvidenceColumn;
import uk.ac.ebi.pride.jmztab2.model.MZBoolean;
import uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import uk.ac.ebi.pride.jmztab2.model.OptionColumn;
import uk.ac.ebi.pride.jmztab2.model.SmallMoleculeEvidenceColumn;
import uk.ac.ebi.pride.jmztab2.model.SmallMoleculeEvidenceColumn.Stable;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;


/**
 * <p>SMELineParser class.</p>
 *
 * @author nilshoffmann
 * @since 11/09/17
 * 
 */
public class SMELineParser extends MZTabDataLineParser<SmallMoleculeEvidence> {

    private SmallMoleculeEvidence smallMoleculeEvidence;

    /**
     * <p>Constructor for SMELineParser.</p>
     *
     * @param context a {@link uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext} object.
     * @param factory a {@link uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory} object.
     * @param positionMapping a {@link uk.ac.ebi.pride.jmztab2.utils.parser.PositionMapping} object.
     * @param metadata a {@link org.lifstools.mztab2.model.Metadata} object.
     * @param errorList a {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList} object.
     */
    public SMELineParser(MZTabParserContext context, MZTabColumnFactory factory, PositionMapping positionMapping,
                         Metadata metadata, MZTabErrorList errorList) {
        super(context, factory, positionMapping, metadata, errorList);
    }

    /** {@inheritDoc} */
    @Override
    protected int checkData() {

        IMZTabColumn column;
        String columnName;
        String target;
        int physicalPosition;
        smallMoleculeEvidence = new SmallMoleculeEvidence();

        for (physicalPosition = 1; physicalPosition < items.length; physicalPosition++) {
            column = positionMapping.get(physicalPosition);

            if (column != null) {
                columnName = column.getName();
                target = items[physicalPosition];
                if (column instanceof ISmallMoleculeEvidenceColumn) {
                    Stable stableColumn = SmallMoleculeEvidenceColumn.Stable.forName(columnName);
                    switch(stableColumn) {
                        case ADDUCT_ION:
                            String adductIon = checkString(column, target);
                            // as in SML and SMF (#289)
                            checkRegexMatches(errorList, lineNumber,
                                SmallMoleculeEvidence.JSON_PROPERTY_ADDUCT_ION,
                                MZTabConstants.REGEX_ADDUCT,
                                Collections.singletonList(adductIon));
                            smallMoleculeEvidence.adductIon(adductIon);
                            break;
                        case CHARGE:
                            // a negative charge is an info (#415)
                            smallMoleculeEvidence.charge(checkChargeSign(column,
                                checkInteger(column,
                                    checkData(column, target, false))));
                            break;
                        case CHEMICAL_FORMULA:
                            String formula = checkString(column, target);
                            checkChemicalFormulas(column, Collections.singletonList(formula));
                            smallMoleculeEvidence.chemicalFormula(formula);
                            break;
                        case CHEMICAL_NAME:
                            smallMoleculeEvidence.chemicalName(checkString(column, target));
                            break;
                        case DATABASE_IDENTIFIER:
                            String identifier = checkString(column, target, true);
                            // "using the same prefix specified in
                            // database[n]-prefix"; an identification MUST be
                            // reported as the database prefix followed by
                            // null (mzTab-M 2.1 field reference of the SME
                            // database_identifier, l.1914 and l.1919): an
                            // undeclared prefix is an error (#418)
                            checkDatabaseIdentifierPrefixes(column, Collections.singletonList(identifier), true);
                            smallMoleculeEvidence.databaseIdentifier(identifier);
                            break;
                        case DERIVATIZED_FORM:
                            smallMoleculeEvidence.derivatizedForm(checkParameter(column, target, true));
                            break;
                        case EVIDENCE_INPUT_ID:
                            smallMoleculeEvidence.evidenceInputId(checkString(column, target, false));
                            break;
                        case EXP_MASS_TO_CHARGE:
                            smallMoleculeEvidence.expMassToCharge(checkDouble(column, target, false));
                            break;
                        case IDENTIFICATION_METHOD:
                            smallMoleculeEvidence.identificationMethod(checkParameter(column, target, false));
                            break;
                        case INCHI:
                            String inchi = checkString(column, target);
                            checkInchis(column, Collections.singletonList(inchi));
                            smallMoleculeEvidence.inchi(inchi);
                            break;
                        case MS_LEVEL:
                            smallMoleculeEvidence.msLevel(checkParameter(column, target, false));
                            break;
                        case RANK:
                            // "increasing integers from 1": 2.1 draft
                            // mzTab_m_2_1_schema.adoc l. 2176, 2.0
                            // mzTab_m_2_0_schema.adoc l. 1846 (#415)
                            smallMoleculeEvidence.rank(checkMinimum(column,
                                checkInteger(column, target, false), 1));
                            break;
                        case SME_ID:
                            smallMoleculeEvidence.smeId(checkInteger(column, target, false));
                            break;
                        case SMILES:
                            String smiles = checkString(column, target);
                            checkSmilesSyntax(column, Collections.singletonList(smiles));
                            smallMoleculeEvidence.smiles(smiles);
                            break;
                        case SPECTRA_REF:
                            smallMoleculeEvidence.spectraRef(checkSpectraRef(context, column, target, false));
                            break;
                        case THEORETICAL_MASS_TO_CHARGE:
                            smallMoleculeEvidence.theoreticalMassToCharge(checkDouble(column, target, false));
                            break;
                        case URI:
                            smallMoleculeEvidence.uri(checkURI(column, target));
                            break;
                    }

                } else if (column instanceof OptionColumn) {
                   if (columnName.startsWith(MZTabConstants.OPT_PREFIX)) {
                        Class dataType = column.getDataType();
                        OptColumnMapping optColMapping = new OptColumnMapping();
                        optColMapping.identifier(columnName.substring(MZTabConstants.OPT_PREFIX.length()));
                        // a null or invalid cell is stored as null (#407)
                        optColMapping.value(checkOptColumnValue(column, target));
                        smallMoleculeEvidence.addOptItem(optColMapping);
                   }
                } else if (column.getName().equals(SmallMoleculeEvidence.JSON_PROPERTY_ID_CONFIDENCE_MEASURE)) {
                    smallMoleculeEvidence.addIdConfidenceMeasureItem(checkDouble(column, target));
                }
            }
        }

        return physicalPosition;
    }

    /** {@inheritDoc} */
    @Override
    public SmallMoleculeEvidence getRecord() {

        if(smallMoleculeEvidence == null){
            smallMoleculeEvidence = new SmallMoleculeEvidence();
        }
        return smallMoleculeEvidence;
    }
}
