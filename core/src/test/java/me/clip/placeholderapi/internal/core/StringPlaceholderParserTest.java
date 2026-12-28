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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

final class StringPlaceholderParserTest {

    @Test
    void replacesDelimitedPlaceholdersAndPreservesParameters() {
        assertEquals("name_North_West", StringPlaceholderParser.replace(
                "%PLAYER_name_North_West%", '%', '%',
                (identifier, parameters) -> identifier.equals("player") ? parameters : null));
    }

    @Test
    void leavesTokenWithoutUnderscoreAndUnclosedTokenLiteral() {
        assertEquals("%server% %player_name", StringPlaceholderParser.replace(
                "%server% %player_name", '%', '%', (identifier, parameters) -> "resolved"));
    }

    @Test
    void restoresUnknownAndNullResultsExactly() {
        assertEquals("%missing_value%/{empty_value}", StringPlaceholderParser.replace(
                "%missing_value%/{empty_value}", '%', '%', (identifier, parameters) -> null));
    }

    @Test
    void replacesBracketSyntaxAndAllowsEmptyParameters() {
        assertEquals("name=ok", StringPlaceholderParser.replace(
                "{name_}=ok", '{', '}', (identifier, parameters) -> identifier + parameters));
    }

    @Test
    void lowercasesOnlyTheIdentifierAndDoesNotReparseReplacementText() {
        assertEquals("%nested_key%|KEEP_THIS", StringPlaceholderParser.replace(
                "%NESTED_key%|%x_KEEP_THIS%", '%', '%',
                (identifier, parameters) -> identifier.equals("nested") ? "%nested_key%" : parameters));
    }

    @Test
    void usesRootLocaleForIdentifierNormalization() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("ok", StringPlaceholderParser.replace(
                    "%ID_value%", '%', '%',
                    (identifier, parameters) -> identifier.equals("id") ? "ok" : null));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void preservesUnicodeAndSurrogatePairsAroundReplacements() {
        assertEquals("雪😀ok🧪", StringPlaceholderParser.replace(
                "雪😀%id_value%🧪", '%', '%', (identifier, parameters) -> "ok"));
    }

    @Test
    void skipsInvalidSpaceTokenAndFindsLaterPlaceholder() {
        assertEquals("%bad name_value% ok", StringPlaceholderParser.replace(
                "%bad name_value% %id_value%", '%', '%',
                (identifier, parameters) -> identifier.equals("id") ? "ok" : null));
    }

    @Test
    void callbackCanReenterParser() {
        assertEquals("inner", StringPlaceholderParser.replace(
                "%outer_value%", '%', '%', (identifier, parameters) ->
                        StringPlaceholderParser.replace("%inner_value%", '%', '%',
                                (nestedIdentifier, nestedParameters) -> "inner")));
    }

    @Test
    void concurrentCallsDoNotShareParserState() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = executor.submit(() -> StringPlaceholderParser.replace(
                    "A%id_one%", '%', '%', (identifier, parameters) -> parameters));
            Future<String> second = executor.submit(() -> StringPlaceholderParser.replace(
                    "B{id_two}", '{', '}', (identifier, parameters) -> parameters));

            assertEquals("Aone", first.get());
            assertEquals("Btwo", second.get());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void returnsOriginalInstanceWhenThereIsNoOpeningDelimiter() {
        String text = new String("plain text");

        assertSame(text, StringPlaceholderParser.replace(
                text, '%', '%', (identifier, parameters) -> "unused"));
    }

    @Test
    void nullTextRetainsExistingNullPointerBehavior() {
        assertThrows(NullPointerException.class, () -> StringPlaceholderParser.replace(
                null, '%', '%', (identifier, parameters) -> "unused"));
    }

    @Test
    void rangeScannerMatchesTheReleasedParserOnDelimiterAndMalformedInputs() {
        final List<String> inputs = Arrays.asList(
                "literal", "%", "%%", "%%%id_value%%", "%id_%", "%_value%", "%id%",
                "%bad name_value% %id_value%", "%outer_%inner_value%", "{id_value}", "{{id_value}}",
                "{bad name_value} {id_}",
                "Welcome %player_name%, server=%server_name%, again=%player_name%");
        for (final char[] delimiters : Arrays.asList(new char[]{'%', '%'}, new char[]{'{', '}'})) {
            for (final String input : inputs) {
                final BiFunction<String, String, String> resolver = (identifier, parameters) -> {
                    if (identifier.isEmpty()) return "empty:" + parameters;
                    return parameters.isEmpty() ? null : identifier.equals("id") ? parameters : null;
                };
                assertEquals(legacyReplace(input, delimiters[0], delimiters[1], resolver),
                        StringPlaceholderParser.replace(input, delimiters[0], delimiters[1], resolver), input);
            }
        }
    }

    private static String legacyReplace(final String text, final char head, final char tail,
                                        final BiFunction<String, String, String> resolver) {
        int startPlaceholder = text.indexOf(head);
        if (startPlaceholder == -1) return text;
        final int length = text.length();
        final StringBuilder builder = new StringBuilder(length + (length >> 3));
        int cursor = 0;
        loop: do {
            if (startPlaceholder > cursor) builder.append(text, cursor, startPlaceholder);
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
                    if (startPlaceholder == -1) break loop;
                    continue loop;
                }
                if (current == '_' && underscoreIndex == -1) underscoreIndex = i;
            }
            if (underscoreIndex == -1) {
                builder.append(text, startPlaceholder, endPlaceholder + 1);
                cursor = endPlaceholder + 1;
                startPlaceholder = text.indexOf(head, cursor);
                continue;
            }
            final String identifier = text.substring(startPlaceholder + 1, underscoreIndex);
            final String parameters = underscoreIndex + 1 < endPlaceholder
                    ? text.substring(underscoreIndex + 1, endPlaceholder) : "";
            final String replacement = resolver.apply(identifier.toLowerCase(Locale.ROOT), parameters);
            if (replacement == null) builder.append(head).append(identifier).append('_').append(parameters).append(tail);
            else builder.append(replacement);
            cursor = endPlaceholder + 1;
            startPlaceholder = text.indexOf(head, cursor);
        } while (startPlaceholder != -1);
        if (cursor < length) builder.append(text, cursor, length);
        return builder.toString();
    }
}
