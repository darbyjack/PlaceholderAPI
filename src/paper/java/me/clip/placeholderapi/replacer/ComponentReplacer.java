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

package me.clip.placeholderapi.replacer;

import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;
import java.util.regex.Pattern;

public class ComponentReplacer {
    private static final Pattern TEXT_CONTENT = Pattern.compile("(?s)^.*$");

    @NotNull
    public static Component replace(@NotNull final Component component,
                                    @NotNull final Function<String, String> replacer,
                                    @Nullable final Function<String, Component> deserializer) {
        return component.replaceText(config -> config.match(TEXT_CONTENT)
                .replacement((match, builder) -> {
                    final String replaced = replacer.apply(match.group());
                    return deserializer == null ? builder.content(replaced) : deserializer.apply(replaced);
                }));
    }
}
