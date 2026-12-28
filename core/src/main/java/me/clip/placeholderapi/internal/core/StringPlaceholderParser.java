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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

public final class StringPlaceholderParser {

    private StringPlaceholderParser() {
    }

    public static String replace(final String text, final char head, final char tail,
                                 final BiFunction<String, String, String> resolver) {
        if (text.indexOf(head) == -1) return text;
        return parse(text, head, tail, resolver, null);
    }

    /** Splits input using the exact token rules used by {@link #replace(String, char, char, BiFunction)}. */
    public static <T> List<Segment<T>> segments(final String text, final char head, final char tail,
                                                final BiFunction<String, String, T> resolver) {
        if (text.indexOf(head) == -1) return Collections.singletonList(Segment.literal(text));
        final List<Segment<T>> result = new ArrayList<>();
        parse(text, head, tail, resolver, result);
        return result;
    }

    private static <T> String parse(final String text, final char head, final char tail,
                                    final BiFunction<String, String, T> resolver,
                                    final List<Segment<T>> segments) {
        final int length = text.length();
        final StringBuilder output = segments == null
                ? new StringBuilder(length + (length >> 3)) : null;
        int startPlaceholder = text.indexOf(head);
        if (startPlaceholder == -1) {
            if (output != null) output.append(text);
            else segments.add(Segment.literal(text));
            return output == null ? null : output.toString();
        }

        int cursor = 0;

        loop: do {
            if (startPlaceholder > cursor) {
                if (output != null) output.append(text, cursor, startPlaceholder);
                else segments.add(Segment.literal(text.substring(cursor, startPlaceholder)));
            }

            final int endPlaceholder = text.indexOf(tail, startPlaceholder + 1);
            if (endPlaceholder == -1) {
                if (output != null) output.append(text, startPlaceholder, length);
                else segments.add(Segment.literal(text.substring(startPlaceholder, length)));
                return output == null ? null : output.toString();
            }

            int underscoreIndex = -1;
            for (int i = startPlaceholder + 1; i < endPlaceholder; i++) {
                final char current = text.charAt(i);

                if (current == ' ' && underscoreIndex == -1) {
                    if (output != null) output.append(text, startPlaceholder, startPlaceholder + 1);
                    else segments.add(Segment.literal(text.substring(startPlaceholder, startPlaceholder + 1)));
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
                if (output != null) output.append(text, startPlaceholder, endPlaceholder + 1);
                else segments.add(Segment.literal(text.substring(startPlaceholder, endPlaceholder + 1)));
                cursor = endPlaceholder + 1;
                startPlaceholder = text.indexOf(head, cursor);
                continue;
            }

            final String identifier = text.substring(startPlaceholder + 1, underscoreIndex);
            final String parameters = underscoreIndex + 1 < endPlaceholder
                    ? text.substring(underscoreIndex + 1, endPlaceholder)
                    : "";
            final T replacement = resolver.apply(identifier.toLowerCase(Locale.ROOT), parameters);

            if (replacement == null) {
                if (output != null) output.append(text, startPlaceholder, endPlaceholder + 1);
                else segments.add(Segment.literal(text.substring(startPlaceholder, endPlaceholder + 1)));
            } else {
                if (output != null) output.append((String) replacement);
                else segments.add(Segment.value(replacement));
            }

            cursor = endPlaceholder + 1;
            startPlaceholder = text.indexOf(head, cursor);
        } while (startPlaceholder != -1);

        if (cursor < length) {
            if (output != null) output.append(text, cursor, length);
            else segments.add(Segment.literal(text.substring(cursor, length)));
        }
        return output == null ? null : output.toString();
    }

    public static final class Segment<T> {
        private final String literal;
        private final T value;

        private Segment(final String literal, final T value) {
            this.literal = literal;
            this.value = value;
        }

        private static <T> Segment<T> literal(final String literal) {
            return new Segment<>(literal, null);
        }

        private static <T> Segment<T> value(final T value) {
            return new Segment<>(null, value);
        }

        public boolean isLiteral() { return literal != null; }
        public String getLiteral() { return literal; }
        public T getValue() { return value; }
    }
}
