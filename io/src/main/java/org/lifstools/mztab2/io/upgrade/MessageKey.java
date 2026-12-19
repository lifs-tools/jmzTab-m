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
package org.lifstools.mztab2.io.upgrade;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.lifstools.mztab2.model.ValidationLocation;
import org.lifstools.mztab2.model.ValidationMessage;

/**
 * What makes a validation message of the output "the same" as one of the input:
 * its code, its location and its text, without line numbers, which the upgrade
 * shifts when it inserts or removes lines.
 *
 * @param code the level and number, e.g. {@code Warn-1043}, may be {@code null}
 * @param location the location in the file, may be {@code null}
 * @param message the message text, with each {@code line <n>} replaced by {@code line #}, may be {@code null}
 */
public record MessageKey(@jakarta.annotation.Nullable String code,
    @jakarta.annotation.Nullable ValidationLocation location,
    @jakarta.annotation.Nullable String message) {

    private static final Pattern LINE = Pattern.compile("\\bline -?\\d+");
    // ValidationMessage.code holds MZTabError.toString(): "[Warn-1043] line 12: ..."
    private static final Pattern CODE = Pattern.compile("^\\[([A-Za-z]+-\\d+)\\]");

    /**
     * @param message a validation message
     * @return its key
     */
    public static MessageKey of(ValidationMessage message) {
        return new MessageKey(code(message.getCode()), message.getLocation(), withoutLines(message.getMessage()));
    }

    @jakarta.annotation.Nullable
    private static String code(@jakarta.annotation.Nullable String code) {
        if (code == null) {
            return null;
        }
        Matcher m = CODE.matcher(code);
        return m.find() ? m.group(1) : withoutLines(code.strip());
    }

    @jakarta.annotation.Nullable
    private static String withoutLines(@jakarta.annotation.Nullable String text) {
        return text == null ? null : LINE.matcher(text).replaceAll("line #");
    }
}
