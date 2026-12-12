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
package org.lifstools.mztab2.io.validators;

import org.lifstools.mztab2.model.CV;
import org.lifstools.mztab2.model.Database;
import org.lifstools.mztab2.model.Metadata;
import java.util.LinkedList;
import java.util.List;
import uk.ac.ebi.pride.jmztab2.model.MZTabConstants;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import uk.ac.ebi.pride.jmztab2.utils.errors.LogicalErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.parser.MZTabParserContext;

/**
 * Validates that the database section is present and correctly populated in
 * metadata.
 *
 * @author nilshoffmann
 */
public class DatabaseValidator implements RefiningValidator<Metadata> {

    @Override
    public List<MZTabError> validateRefine(Metadata metadata, MZTabParserContext parserContext) {
        List<MZTabError> errorList = new LinkedList<>();
        // Whether a database section is required at all depends on the profile
        // (see MzTabProfileValidator). Here we only validate the consistency of
        // any database entries that are present.
        if (metadata.getDatabase() != null && !metadata.getDatabase().isEmpty()) {
            for (Database db : metadata.getDatabase()) {
                if (db.getParam() == null) {
                    // database[1-n] is mandatory (#408). A database[n] line
                    // whose value is no parameter is reported where it is
                    // read (#388). Without the parameter the other checks
                    // cannot tell whether it is "no database": skip them.
                    if (db.getId() != null
                            && !parserContext.isDatabaseParameterDeclared(db.getId())) {
                        String element = Metadata.JSON_PROPERTY_DATABASE + "[" + db.getId() + "]";
                        errorList.add(new MZTabError(
                                LogicalErrorType.NotDefineInMetadata, -1, element).
                                location(Locations.metadataKey(element)));
                    }
                    continue;
                }
                String database = Metadata.JSON_PROPERTY_DATABASE + "[" + db.getId() + "]";
                // the prefix of the model is null without a prefix line
                if (isNullPrefix(db) && !parserContext.isDatabasePrefixDeclared(db.getId())) {
                    // database[1-n]-prefix: Mandatory True (mzTab-M 2.0 field
                    // reference, l.813) (#418)
                    String prefix = database + "-" + Database.JSON_PROPERTY_PREFIX;
                    errorList.add(new MZTabError(
                            LogicalErrorType.NotDefineInMetadata, -1, prefix).
                            location(Locations.metadataKey(prefix)));
                }
                if (db.getParam().
                        getName().
                        equals("no database")) {
                    // "For the 'no database' case 'null' must be used" for the
                    // prefix and the uri (mzTab-M 2.0 field reference, l.811
                    // and l.846)
                    if (!isNullPrefix(db)) {
                        errorList.add(new MZTabError(
                                LogicalErrorType.NoDatabaseMustHaveNullPrefix,
                                -1,
                                db.getId() + "", db.getPrefix(),
                                database + "-" + Database.JSON_PROPERTY_PREFIX).location(Locations.metadataGroup(Metadata.JSON_PROPERTY_DATABASE)));
                    }
                    // the uri "null" is read as no URI: a URI was compared
                    // with the String "null", and its message said that the
                    // uri was not defined (#418)
                    if (db.getUri() != null) {
                        errorList.add(new MZTabError(
                                LogicalErrorType.NoDatabaseMustHaveNullPrefix,
                                -1,
                                db.getId() + "", db.getUri().toString(),
                                database + "-" + Database.JSON_PROPERTY_URI).location(Locations.metadataGroup(Metadata.JSON_PROPERTY_DATABASE)));
                    }
                } else {
                    // database[1-n]-uri: Mandatory True (mzTab-M 2.0 field
                    // reference, l.848). The uri of the model is null both
                    // without the line and for its value "null" (#483).
                    if (db.getUri() == null
                            && !parserContext.isDatabaseUriDeclared(db.getId())) {
                        errorList.add(new MZTabError(
                                LogicalErrorType.NotDefineInMetadata, -1,
                                Metadata.JSON_PROPERTY_DATABASE + "[" + db.getId() + "]-" + Database.JSON_PROPERTY_URI).location(Locations.metadataGroup(Metadata.JSON_PROPERTY_DATABASE)));
                    } else if (db.getUri() == null) {
                        // mzTab-M 2.0 gives "null" only for the "no database"
                        // case (l.846), and the type is URI (l.847); but it
                        // asks for a userParam such as "de novo" where no
                        // known database was used (l.790), which has no URI,
                        // and mzTab-M 2.1 shows "null" for it (2.1 field
                        // reference, l.1131-1135): a warning (#483)
                        String uri = database + "-" + Database.JSON_PROPERTY_URI;
                        errorList.add(new MZTabError(
                                LogicalErrorType.NullDatabaseUri, -1,
                                database, db.getParam().getName(), uri).
                                location(Locations.metadataKey(uri)));
                    }
                }
                if (db.getVersion() == null) {
                    // for "no database" only a warning (#403)
                    errorList.add("no database".equals(db.getParam().getName())
                            ? new MZTabError(LogicalErrorType.NoDatabaseVersion, -1,
                                    db.getId() + "").location(Locations.metadataGroup(Metadata.JSON_PROPERTY_DATABASE))
                            : new MZTabError(
                            LogicalErrorType.NotDefineInMetadata, -1,
                            Metadata.JSON_PROPERTY_DATABASE + "[" + db.getId() + "]-" + Database.JSON_PROPERTY_VERSION).location(Locations.metadataGroup(Metadata.JSON_PROPERTY_DATABASE)));
                }
            }
        }
        return errorList;
    }

    /**
     * Whether the database has the prefix of the "no database" case. The
     * parser reads the null marker as null (#390); the string "null" is
     * accepted as well, e.g. from JSON written before.
     */
    private static boolean isNullPrefix(Database db) {
        return db.getPrefix() == null || MZTabConstants.NULL.equals(db.getPrefix());
    }

}
