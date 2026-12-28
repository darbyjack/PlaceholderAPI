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

package me.clip.placeholderapi.expansion;

import net.kyori.adventure.text.Component;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Optional Paper API for expansions that can return native Adventure components.
 * Implement this alongside {@link PlaceholderExpansion}.
 */
public interface ComponentPlaceholderProvider {
    /**
     * Resolves a placeholder to a native component.
     *
     * @param player player used to resolve the placeholder
     * @param params placeholder parameters after the expansion identifier
     * @return the component result, or {@code null} to leave the placeholder unchanged
     */
    @Nullable Component onComponentRequest(@Nullable OfflinePlayer player, @NotNull String params);
}
