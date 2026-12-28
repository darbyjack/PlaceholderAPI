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

import java.util.Locale;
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
}
