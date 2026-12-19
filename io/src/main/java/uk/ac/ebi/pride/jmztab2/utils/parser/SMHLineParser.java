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

import org.lifstools.mztab2.model.Assay;
import org.lifstools.mztab2.model.Metadata;
import org.lifstools.mztab2.model.StudyVariable;
import java.util.*;
import uk.ac.ebi.pride.jmztab2.model.ISmallMoleculeColumn;
import uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import uk.ac.ebi.pride.jmztab2.model.Section;
import uk.ac.ebi.pride.jmztab2.model.SmallMoleculeColumn;
import uk.ac.ebi.pride.jmztab2.model.SmallMoleculeColumn.Stable;
import uk.ac.ebi.pride.jmztab2.utils.errors.FormatErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;

/**
 * Parse and validate Small Molecule header line into a {@link uk.ac.ebi.pride.jmztab2.model.MZTabColumnFactory}.
 *
 * @author qingwei
 * @author ntoro
 * @author nilshoffmann
 * @since 10/02/13
 * 
 */
public class SMHLineParser extends MZTabHeaderLineParser {

    /**
     * <p>Constructor for SMHLineParser.</p>
     *
     * @param context a {@link uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext} object.
     * @param metadata a {@link org.lifstools.mztab2.model.Metadata} object.
     */
    public SMHLineParser(MZTabParserContext context, Metadata metadata) {
        super(context, MZTabColumnFactory.getInstance(Section.Small_Molecule_Header), metadata);
    }

    /** {@inheritDoc} */
    @Override
    protected int parseColumns() throws MZTabException {
        String header;
        int physicalPosition;
        ISmallMoleculeColumn column;

        //Iterates through the tokens in the small molecule header.
        //The 1-based physical position of each column is its order.
        for (physicalPosition = 1; physicalPosition < items.length; physicalPosition++) {
            column = null;
            header = items[physicalPosition];
            // a column that cannot be read is reported and skipped, the
            // rows are still validated (#286)
            try {
                if (header.startsWith(MZTabConstants.ABUNDANCE_PREFIX)) {
                    checkAbundanceColumns(physicalPosition, physicalPosition);
                } else if (header.startsWith(MZTabConstants.OPT_PREFIX)) {
                    checkOptColumnName(header, physicalPosition);
                } else {
                    try {
                        column = SmallMoleculeColumn.Stable.columnFor(header);
                    } catch(IllegalArgumentException iae) {
                        throw new MZTabException(new MZTabError(LogicalErrorType.ColumnNotValid,lineNumber,header,requireSection().getName()).column(header));
                    }
                }

                if (column != null) {
                    factory.addStableColumn(column, physicalPosition);
                }
            } catch (MZTabException e) {
                skipColumn(e);
            }
        }
        return physicalPosition;
    }

    /** {@inheritDoc} */
    @Override
    protected int columnPlace(String header) {
        if (header.startsWith(MZTabConstants.ABUNDANCE_PREFIX)) {
            return SmallMoleculeColumn.Stable.values().length;
        }
        try {
            return SmallMoleculeColumn.Stable.forName(header).ordinal();
        } catch (IllegalArgumentException e) {
            return -1;
        }
    }

    /**
     * {@inheritDoc}
     *
     * The following optional columns are mandatory:
     * 1. abundance_assay[1-n]
     * 2. abundance_study_variable[1-m]
     * 3. abundance_variation_study_variable[1-m]
     * 
     * NOTICE: this method will be called at end of parse() function.
     * @see MZTabHeaderLineParser#parse(int, String, MZTabErrorList)
     * @see MZTabHeaderLineParser#parse(int, String, MZTabErrorList)
     */
    @Override
    protected void refine() throws MZTabException {

        List<String> mandatoryColumnHeaders = new ArrayList<>();
        for (Stable columnHeader : SmallMoleculeColumn.Stable.values()) {
            mandatoryColumnHeaders.add(Stable.columnFor(columnHeader).getHeader());
        }
        checkMandatoryColumns(mandatoryColumnHeaders);

        // reported, the rows are still validated (#286)
        if (metadata.getSmallMoleculeQuantificationUnit() == null) {
            errorList.add(new MZTabError(LogicalErrorType.NoSmallMoleculeQuantificationUnit, lineNumber));
        }

        if (metadata.getSmallMoleculeIdentificationReliability() == null) {
            errorList.add(new MZTabError(LogicalErrorType.NoSmallMoleculeIdentificationReliability, lineNumber));
        }
        for (Assay assay : metadata.getAssay()) {
            String assayLabel = "_"+Metadata.JSON_PROPERTY_ASSAY+"[" + assay.getId() + "]";
            refineOptionalColumn(Section.Small_Molecule_Header, "abundance" + assayLabel);
        }
        for (StudyVariable studyVariable : metadata.getStudyVariable()) {
            String svLabel = "_"+Metadata.JSON_PROPERTY_STUDY_VARIABLE+"[" + studyVariable.getId() + "]";
            refineOptionalColumn(Section.Small_Molecule_Header, "abundance" + svLabel);
            refineOptionalColumn(Section.Small_Molecule_Header, "abundance_variation" + svLabel);
        }
    }
}
