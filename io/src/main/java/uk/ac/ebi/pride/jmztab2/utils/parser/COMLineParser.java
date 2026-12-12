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

import static uk.ac.ebi.pride.jmztab2.model.MZTabConstants.TAB;
import org.lifstools.mztab2.model.Comment;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabException;

/**
 * Comment line parser.
 * Comment lines can be placed anywhere in an mzTab file. These lines must start with the three-letter
 * code COM and are ignored by most parsers. Empty lines can also occur anywhere in an mzTab file and are ignored.
 *
 * @see MZTabLineParser
 * @author qingwei
 * @since 10/02/13
 * 
 */
public class COMLineParser extends MZTabLineParser {

    /**
     * <p>Constructor for COMLineParser.</p>
     *
     * @param context a {@link uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext} object.
     */
    public COMLineParser(MZTabParserContext context) {
        super(context);
    }

    /** {@inheritDoc} */
    @Override
    public void parse(int lineNumber, String line, MZTabErrorList errorList) throws MZTabException {
        super.parse(lineNumber, line, errorList);
    }

    /**
     * The comment of the line: all of the text after the first tab, with its
     * tabs, e.g. {@code mzTab-M 2.0 study_variable[1]-factors<TAB>[...]} from
     * {@code --upgrade}; without the whitespace around it, such as the empty
     * cells that pad a line to the width of a table (#238).
     *
     * @return a {@link org.lifstools.mztab2.model.Comment} object.
     */
    public Comment getComment() {
        int tab = line.indexOf(TAB);
        String msg = tab < 0 ? "" : line.substring(tab + 1).strip();
        return new Comment().msg(msg).lineNumber(lineNumber);
    }
}
