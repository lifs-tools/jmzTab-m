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
package org.lifstools.mztab2.io.validators;

/**
 * The parts of a file that could not be read: cells of table rows and
 * metadata keys with an error. The checks that run on the rows that were read
 * (references between the tables, the profile) skip a value that could not be
 * read, so that one error does not cause follow-up messages (#420).
 */
public interface ReadFailures {

    /**
     * No failures: every value was read.
     */
    ReadFailures NONE = new ReadFailures() {
        @Override
        public boolean cell(int line, String column) {
            return false;
        }

        @Override
        public boolean metadataKey(String key) {
            return false;
        }
    };

    /**
     * Whether a cell of a table row could not be read: there is an error for
     * the cell, for the whole row, or for the column in the header.
     *
     * @param line the line of the row, counted from 1
     * @param column the column header, e.g. SME_ID_REFS
     * @return true if the value of the cell is not reliable
     */
    boolean cell(int line, String column);

    /**
     * Whether a metadata key could not be read or was reported missing: there
     * is an error for the key, or, for an element list such as database[1-n],
     * for one of its keys.
     *
     * @param key the key, e.g. quantification_method or database
     * @return true if the value of the key is not reliable
     */
    boolean metadataKey(String key);
}
