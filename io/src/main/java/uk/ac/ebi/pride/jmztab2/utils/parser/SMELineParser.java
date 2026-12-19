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
import java.util.regex.Pattern;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.OptColumnMapping;
import org.lifstools.mztab2.model.SmallMoleculeEvidence;
import uk.ac.ebi.pride.jmztab2.model.IMZTabColumn;
import uk.ac.ebi.pride.jmztab2.model.ISmallMoleculeEvidenceColumn;
import uk.ac.ebi.pride.jmztab2.model.MZBoolean;
import uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import uk.ac.ebi.pride.jmztab2.model.OptionColumn;
import uk.ac.ebi.pride.jmztab2.model.ParameterOptionColumn;
import uk.ac.ebi.pride.jmztab2.model.SmallMoleculeEvidenceColumn;
import uk.ac.ebi.pride.jmztab2.model.SmallMoleculeEvidenceColumn.Stable;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;


/**
 * <p>SMELineParser class.</p>
 *
 * @author nilshoffmann
 * @since 11/09/17
 * 
 */
public class SMELineParser extends MZTabDataLineParser<SmallMoleculeEvidence> {

    /** The PSI-MS accession of "related spectrum USI" (#389). */
    static final String RELATED_SPECTRUM_USI = "MS:1003260";
    private static final Pattern SPECTRUM_USI = Pattern.compile(MZTabConstants.REGEX_SPECTRUM_USI);

    @jakarta.annotation.Nullable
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
                            // a negative charge is an info (#415); a missing
                            // or invalid charge is reported by checkInteger
                            // and the field keeps its null default
                            Integer charge = checkChargeSign(column,
                                checkInteger(column,
                                    checkData(column, target, false)));
                            if (charge != null) {
                                smallMoleculeEvidence.charge(charge);
                            }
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
                            // a "null" cell is a missing value; the field
                            // keeps its null default
                            if (identifier != null) {
                                smallMoleculeEvidence.databaseIdentifier(identifier);
                            }
                            break;
                        case DERIVATIZED_FORM:
                            smallMoleculeEvidence.derivatizedForm(checkParameter(column, target, true));
                            break;
                        case EVIDENCE_INPUT_ID:
                            // a missing value is reported by checkString; the
                            // field keeps its null default
                            String evidenceInputId = checkString(column, target, false);
                            if (evidenceInputId != null) {
                                smallMoleculeEvidence.evidenceInputId(evidenceInputId);
                            }
                            break;
                        case EXP_MASS_TO_CHARGE:
                            // a missing or invalid value is reported by
                            // checkDouble; the field keeps its null default
                            Double expMassToCharge = checkDouble(column, target, false);
                            if (expMassToCharge != null) {
                                smallMoleculeEvidence.expMassToCharge(expMassToCharge);
                            }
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
                            // a missing or invalid rank is reported by
                            // checkInteger; the model stores null, overwriting
                            // its default of 1, so the value is passed through
                            // (the rank parameter is not annotated @Nullable)
                            smallMoleculeEvidence.rank(passNullable(checkMinimum(column,
                                checkInteger(column, target, false), 1)));
                            break;
                        case SME_ID:
                            // a missing or invalid id is reported by
                            // checkInteger; the field keeps its null default
                            Integer smeId = checkInteger(column, target, false);
                            if (smeId != null) {
                                smallMoleculeEvidence.smeId(smeId);
                            }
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
                            // a missing or invalid value is reported by
                            // checkDouble; the field keeps its null default
                            Double theoreticalMassToCharge = checkDouble(column, target, false);
                            if (theoreticalMassToCharge != null) {
                                smallMoleculeEvidence.theoreticalMassToCharge(theoreticalMassToCharge);
                            }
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
                        String value = checkOptColumnValue(column, target);
                        checkRelatedSpectrumUsi(column, value);
                        optColMapping.value(value);
                        smallMoleculeEvidence.addOptItem(optColMapping);
                   }
                } else if (column.getName().equals(SmallMoleculeEvidence.JSON_PROPERTY_ID_CONFIDENCE_MEASURE)) {
                    // a "null" cell is a missing value at its position and is
                    // stored as a null element (#381); the model add*Item
                    // parameters are not annotated @Nullable, hence the
                    // pass-through
                    smallMoleculeEvidence.addIdConfidenceMeasureItem(passNullable(checkDouble(column, target)));
                }
            }
        }

        return physicalPosition;
    }

    /**
     * Reports a value of the optional column named after "related spectrum
     * USI" (MS:1003260) that is not a valid USI, as Error-2102: "The value
     * MUST be a valid USI, or "null" for rows without a library match"
     * (mzTab-M 2.1, mzTab_format_specification_2_1-M.adoc l.361). The column
     * is found by the accession, whatever the object it refers to (global,
     * assay, study variable or ms_run) and the case of the parameter name. It
     * is reported once per column: an exporter that writes the column wrongly
     * writes it wrongly in every row, which would fill the message limit
     * (#389).
     *
     * @param column the opt_ column.
     * @param value the checked cell value, null for "null".
     */
    private void checkRelatedSpectrumUsi(IMZTabColumn column, @jakarta.annotation.Nullable String value) {
        if (value == null || !(column instanceof ParameterOptionColumn)) {
            return;
        }
        ParameterOptionColumn parameterColumn = (ParameterOptionColumn) column;
        if (parameterColumn.getParameter() == null || !RELATED_SPECTRUM_USI.equals(
            parameterColumn.getParameter().getCvAccession())) {
            return;
        }
        if (!SPECTRUM_USI.matcher(value).matches()
            && context.firstInvalidRelatedSpectrumUsi(column.getHeader())) {
            errorList.add(new MZTabError(LogicalErrorType.RelatedSpectrumUsiInvalid,
                lineNumber, column.getHeader(), value).column(column.getHeader()));
        }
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
