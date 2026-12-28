/*
 * This file is part of PlaceholderAPI
 *
 * PlaceholderAPI
 * Copyright (c) 2015 - 2026 PlaceholderAPI Team
 *
 * PlaceholderAPI free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * PlaceholderAPI is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package me.clip.placeholderapi.internal.core;

import java.util.Locale;
import java.util.function.BiFunction;

public final class StringPlaceholderParser {

    private StringPlaceholderParser() {
    }

    public static String replace(final String text, final char head, final char tail,
                                 final BiFunction<String, String, String> resolver) {
        int startPlaceholder = text.indexOf(head);
        if (startPlaceholder == -1) {
            return text;
        }

        final int length = text.length();
        final StringBuilder builder = new StringBuilder(length + (length >> 3));
        int cursor = 0;

        loop: do {
            if (startPlaceholder > cursor) {
                builder.append(text, cursor, startPlaceholder);
            }

            final int endPlaceholder = text.indexOf(tail, startPlaceholder + 1);
            if (endPlaceholder == -1) {
                builder.append(text, startPlaceholder, length);
                return builder.toString();
            }

            int underscoreIndex = -1;
            for (int i = startPlaceholder + 1; i < endPlaceholder; i++) {
                final char current = text.charAt(i);

                if (current == ' ' && underscoreIndex == -1) {
                    builder.append(head);
                    cursor = startPlaceholder + 1;
                    startPlaceholder = text.indexOf(head, cursor);
                    if (startPlaceholder == -1) {
                        break loop;
                    }
                    continue loop;
                }

                if (current == '_' && underscoreIndex == -1) {
                    underscoreIndex = i;
                }
            }

            if (underscoreIndex == -1) {
                builder.append(text, startPlaceholder, endPlaceholder + 1);
                cursor = endPlaceholder + 1;
                startPlaceholder = text.indexOf(head, cursor);
                continue;
            }

            final String identifier = text.substring(startPlaceholder + 1, underscoreIndex);
            final String parameters = underscoreIndex + 1 < endPlaceholder
                    ? text.substring(underscoreIndex + 1, endPlaceholder)
                    : "";
            final String replacement = resolver.apply(identifier.toLowerCase(Locale.ROOT), parameters);

            if (replacement == null) {
                builder.append(head).append(identifier).append('_').append(parameters).append(tail);
            } else {
                builder.append(replacement);
            }

            cursor = endPlaceholder + 1;
            startPlaceholder = text.indexOf(head, cursor);
        } while (startPlaceholder != -1);

        if (cursor < length) {
            builder.append(text, cursor, length);
        }

        return builder.toString();
    }
}
