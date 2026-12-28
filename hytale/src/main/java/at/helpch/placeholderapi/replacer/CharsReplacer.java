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

package at.helpch.placeholderapi.replacer;

import java.util.function.Function;
import me.clip.placeholderapi.internal.core.StringPlaceholderParser;

import at.helpch.placeholderapi.expansion.PlaceholderExpansion;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class CharsReplacer implements Replacer {

    @NotNull
    private final Closure closure;

    public CharsReplacer(@NotNull final Closure closure) {
        this.closure = closure;
    }

    /**
     * Translates placeholders within the provided text using a high-performance
     * character-scanning approach.
     * * <p>The method identifies placeholders delimited by the defined {@link Closure}
     * (e.g., %identifier_params% or {identifier_params}). If a placeholder is
     * successfully identified, the provided lookup function is used to fetch the
     * corresponding {@link PlaceholderExpansion}.</p>
     *
     * @param text   The raw text containing potential placeholders to be replaced.
     * @param player The {@link PlayerRef} to contextually parse the placeholders against.
     * May be {@code null} if no player context is available.
     * @param lookup A function that maps a lowercase identifier string to a registered
     * {@link PlaceholderExpansion}.
     * @return A string with all valid placeholders replaced by their respective values.
     * Returns the original text if no placeholders are found.
     */
    @NotNull
    @Override
    public String apply(@NotNull final String text, @Nullable final PlayerRef player,
                        @NotNull final Function<String, @Nullable PlaceholderExpansion> lookup) {
        if (text.indexOf(closure.head) == -1) {
            return text;
        }

        return StringPlaceholderParser.replace(text, closure.head, closure.tail, (identifier, parameters) -> {
            final PlaceholderExpansion expansion = lookup.apply(identifier);
            return expansion == null ? null : expansion.onPlaceholderRequest(player, parameters);
        });
    }

}
