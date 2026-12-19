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

import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.OptColumnMapping;
import org.lifstools.mztab2.model.SmallMoleculeSummary;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import uk.ac.ebi.pride.jmztab2.model.AbundanceColumn;
import uk.ac.ebi.pride.jmztab2.model.IMZTabColumn;
import uk.ac.ebi.pride.jmztab2.model.ISmallMoleculeColumn;
import uk.ac.ebi.pride.jmztab2.model.MZBoolean;
import uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import uk.ac.ebi.pride.jmztab2.model.OptionColumn;
import uk.ac.ebi.pride.jmztab2.model.SmallMoleculeColumn;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorOverflowException;

/**
 * <p>
 * SMLLineParser class.</p>
 *
 * @author qingwei
 * @author nilshoffmann
 * @since 10/02/13
 *
 */
public class SMLLineParser extends MZTabDataLineParser<SmallMoleculeSummary> {

    @jakarta.annotation.Nullable
    private SmallMoleculeSummary smallMoleculeSummary;

    /**
     * <p>
     * Constructor for SMLLineParser.</p>
     *
     * @param context a
     * {@link uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext} object.
     * @param factory a {@link uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory}
     * object.
     * @param positionMapping a
     * {@link uk.ac.ebi.pride.jmztab2.utils.parser.PositionMapping} object.
     * @param metadata a {@link org.lifstools.mztab2.model.Metadata} object.
     * @param errorList a
     * {@link uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList} object.
     */
    public SMLLineParser(MZTabParserContext context, MZTabColumnFactory factory,
        PositionMapping positionMapping,
        Metadata metadata, MZTabErrorList errorList) {
        super(context, factory, positionMapping, metadata, errorList);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected int checkData() {

        IMZTabColumn column;
        String columnName;
        String target;
        int physicalPosition;
        smallMoleculeSummary = new SmallMoleculeSummary();

        for (physicalPosition = 1; physicalPosition < items.length; physicalPosition++) {
            column = positionMapping.get(physicalPosition);

            if (column != null) {
                columnName = column.getName();
                target = items[physicalPosition];
                if (column instanceof ISmallMoleculeColumn) {
                    SmallMoleculeColumn.Stable stableColumn = SmallMoleculeColumn.Stable.
                        forName(columnName);
                    switch (stableColumn) {
                        case ADDUCT_IONS:
                            List<String> adductIons = checkStringList(
                                column, target, MZTabConstants.BAR);
                            checkRegexMatches(errorList, lineNumber,
                                SmallMoleculeSummary.JSON_PROPERTY_ADDUCT_IONS,
                                MZTabConstants.REGEX_ADDUCT, adductIons);
                            smallMoleculeSummary.adductIons(adductIons);
                            break;
                        case BEST_ID_CONFIDENCE_MEASURE:
                            smallMoleculeSummary.bestIdConfidenceMeasure(
                                checkParameter(column, target, true));
                            break;
                        case BEST_ID_CONFIDENCE_VALUE:
                            smallMoleculeSummary.bestIdConfidenceValue(
                                checkDouble(column, target));
                            break;
                        case CHEMICAL_FORMULA:
                            List<String> formulas = checkStringList(column, target,
                                MZTabConstants.BAR);
                            checkChemicalFormulas(column, formulas);
                            smallMoleculeSummary.chemicalFormula(formulas);
                            break;
                        case CHEMICAL_NAME:
                            smallMoleculeSummary.chemicalName(checkStringList(
                                column, target, MZTabConstants.BAR));
                            break;
                        case DATABASE_IDENTIFIER:
                            List<String> identifiers = checkStringList(column, target,
                                MZTabConstants.BAR);
                            // the identifier "must be preceded by the resource
                            // description (prefix)", in lower case (mzTab-M 2.1
                            // field reference of the SML database_identifier,
                            // l.1367): a warning (#418)
                            checkDatabaseIdentifierPrefixes(column, identifiers);
                            smallMoleculeSummary.databaseIdentifier(identifiers);
                            break;
                        case INCHI:
                            List<String> inchis = checkStringList(column,
                                target, MZTabConstants.BAR);
                            checkInchis(column, inchis);
                            smallMoleculeSummary.inchi(inchis);
                            break;
                        case RELIABILITY:
                            // Nullable in mzTab-M, but a value is expected (#400).
                            String reliability = checkString(column, target, true);
                            if (reliability == null && target != null
                                && MZTabConstants.NULL.equals(target.trim())) {
                                errorList.add(new MZTabError(
                                    LogicalErrorType.NullReliability, lineNumber,
                                    String.valueOf(smallMoleculeSummary.getSmlId())).
                                    column(column.getHeader()));
                            }
                            smallMoleculeSummary.reliability(reliability);
                            break;
                        case SMF_ID_REFS:
                            smallMoleculeSummary.smfIdRefs(checkIntegerList(
                                column, target, MZTabConstants.BAR));
                            break;
                        case SMILES:
                            List<String> smiles = checkSmiles(column, target);
                            checkSmilesSyntax(column, smiles);
                            smallMoleculeSummary.smiles(smiles);
                            break;
                        case SML_ID:
                            // a missing or invalid id is reported by
                            // checkInteger; the field keeps its null default
                            Integer smlId = checkInteger(column, target, false);
                            if (smlId != null) {
                                smallMoleculeSummary.smlId(smlId);
                            }
                            break;
                        case THEOR_NEUTRAL_MASS:
                            smallMoleculeSummary.theoreticalNeutralMass(
                                checkDoubleList(column, target));
                            break;
                        case URI:
                            smallMoleculeSummary.uri(
                                checkUriList(column, target,
                                    MZTabConstants.BAR));
                            break;

                    }

                } else if (column instanceof AbundanceColumn) {
                    // a "null" cell is a missing value at its position and is
                    // stored as a null element (#381); the model add*Item
                    // parameters are not annotated @Nullable, hence the
                    // pass-through
                    if (columnName.startsWith(
                        SmallMoleculeSummary.JSON_PROPERTY_ABUNDANCE_ASSAY)) {
                        smallMoleculeSummary.addAbundanceAssayItem(passNullable(
                            checkDouble(column, target)));
                    } else if (columnName.startsWith(
                        SmallMoleculeSummary.JSON_PROPERTY_ABUNDANCE_STUDY_VARIABLE)) {
                        smallMoleculeSummary.addAbundanceStudyVariableItem(
                            passNullable(checkDouble(column, target)));
                    } else if (columnName.startsWith(
                        SmallMoleculeSummary.JSON_PROPERTY_ABUNDANCE_VARIATION_STUDY_VARIABLE)) {
                        smallMoleculeSummary.
                            addAbundanceVariationStudyVariableItem(passNullable(
                                checkDouble(column, target)));
                    }
                } else if (column instanceof OptionColumn) {
                    if (columnName.startsWith(MZTabConstants.OPT_PREFIX)) {
                        Class dataType = column.getDataType();
                        OptColumnMapping optColMapping = new OptColumnMapping();
                        optColMapping.identifier(columnName.substring(
                            MZTabConstants.OPT_PREFIX.length()));
                        // a null or invalid cell is stored as null (#407)
                        optColMapping.value(checkOptColumnValue(column, target));
                        smallMoleculeSummary.addOptItem(optColMapping);
                    }
                }
            }
        }

        checkItemNumbers(errorList, lineNumber, smallMoleculeSummary.
            getDatabaseIdentifier(),
            SmallMoleculeSummary.JSON_PROPERTY_DATABASE_IDENTIFIER,
            smallMoleculeSummary.getChemicalFormula(),
            SmallMoleculeSummary.JSON_PROPERTY_CHEMICAL_FORMULA);
        checkItemNumbers(errorList, lineNumber, smallMoleculeSummary.
            getDatabaseIdentifier(),
            SmallMoleculeSummary.JSON_PROPERTY_DATABASE_IDENTIFIER,
            smallMoleculeSummary.getSmiles(),
            SmallMoleculeSummary.JSON_PROPERTY_SMILES);
        checkItemNumbers(errorList, lineNumber, smallMoleculeSummary.
            getDatabaseIdentifier(),
            SmallMoleculeSummary.JSON_PROPERTY_DATABASE_IDENTIFIER,
            smallMoleculeSummary.getInchi(),
            SmallMoleculeSummary.JSON_PROPERTY_INCHI);
        checkItemNumbers(errorList, lineNumber, smallMoleculeSummary.
            getDatabaseIdentifier(),
            SmallMoleculeSummary.JSON_PROPERTY_DATABASE_IDENTIFIER,
            smallMoleculeSummary.getChemicalName(),
            SmallMoleculeSummary.JSON_PROPERTY_CHEMICAL_NAME);
        checkItemNumbers(errorList, lineNumber, smallMoleculeSummary.
            getDatabaseIdentifier(),
            SmallMoleculeSummary.JSON_PROPERTY_DATABASE_IDENTIFIER,
            smallMoleculeSummary.getUri(),
            SmallMoleculeSummary.JSON_PROPERTY_URI);
        checkItemNumbers(errorList, lineNumber, smallMoleculeSummary.
            getDatabaseIdentifier(),
            SmallMoleculeSummary.JSON_PROPERTY_DATABASE_IDENTIFIER,
            smallMoleculeSummary.getTheoreticalNeutralMass(),
            SmallMoleculeSummary.JSON_PROPERTY_THEORETICAL_NEUTRAL_MASS);
        return physicalPosition;
    }

    protected void checkItemNumbers(MZTabErrorList errorList, int lineNumber,
        @jakarta.annotation.Nullable List<?> reference, String referencePropertyName,
        @jakarta.annotation.Nullable List<?> toCheck, String toCheckPropertyName) throws MZTabErrorOverflowException {
        // the model getters are @Nullable, but the lists are initialised empty
        // and the parser only ever sets non-null lists, so null cannot occur
        List<?> referenceList = java.util.Objects.requireNonNull(reference,
            "the model initialises the lists empty and only non-null lists are set");
        List<?> toCheckList = java.util.Objects.requireNonNull(toCheck,
            "the model initialises the lists empty and only non-null lists are set");
        //check that array types have same element number
        if (!toCheckList.isEmpty() && referenceList.size() != toCheckList.size()
            && !isSingleNullItem(referenceList, toCheckList)) {
            errorList.add(new MZTabError(LogicalErrorType.ItemNumberMismatch,
                lineNumber, toCheckPropertyName, "" + toCheckList.
                size(), referencePropertyName, "" + referenceList.
                size()).column(toCheckPropertyName));
        }
    }

    /**
     * A list cell that is only {@code null} is read as an empty list. Against
     * a list with exactly one item it stands for that one item, whose value is
     * unknown, e.g. an identification without a database identifier (#287).
     */
    private static boolean isSingleNullItem(List<?> reference, List<?> toCheck) {
        return reference.isEmpty() && toCheck.size() == 1;
    }

    /**
     * <p>
     * getRecord.</p>
     *
     * @return a {@link org.lifstools.mztab2.model.SmallMoleculeSummary} object.
     */
    @Override
    public SmallMoleculeSummary getRecord() {

        if (smallMoleculeSummary == null) {
            smallMoleculeSummary = new SmallMoleculeSummary();
        }
        return smallMoleculeSummary;
    }
}
