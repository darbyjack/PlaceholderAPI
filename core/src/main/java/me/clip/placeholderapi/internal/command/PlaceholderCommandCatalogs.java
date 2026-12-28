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

package me.clip.placeholderapi.internal.command;

import java.util.Arrays;
import java.util.Collections;

/** Shared subcommand names and native permission rules. */
public final class PlaceholderCommandCatalogs {

    private static final CommandCatalog ROOT = CommandCatalog.builder()
            .add("help", Collections.emptyList(), permission("help"), adminOr("help"))
            .add("info", Collections.emptyList(), permission("info"), adminOr("info"))
            .add("list", Collections.emptyList(), permission("list"), adminOr("list"))
            .add("dump", Collections.emptyList(), permission("dump"), adminOr("dump"))
            .add("ecloud", Collections.emptyList(), permission("ecloud"),
                    Arrays.asList("placeholderapi.*", "placeholderapi.ecloud.*", "placeholderapi.ecloud"))
            .add("parse", Arrays.asList("bcparse", "parserel", "cmdparse"), permission("parse"), adminOr("parse"))
            .add("reload", Collections.emptyList(), permission("reload"), adminOr("reload"))
            .add("version", Collections.emptyList(), permission("version"), adminOr("version"))
            .add("register", Collections.emptyList(), permission("register"), adminOr("register"))
            .add("unregister", Collections.emptyList(), permission("unregister"), adminOr("unregister"))
            .build();

    private static final CommandCatalog ECLOUD = CommandCatalog.builder()
            .add("clear", Collections.emptyList(), ecloudChildPermission("clear"), ecloudPermission("clear"))
            .add("download", Collections.emptyList(), ecloudChildPermission("download"), ecloudPermission("download"))
            .add("info", Collections.emptyList(), ecloudChildPermission("info"), ecloudPermission("info"))
            .add("list", Collections.emptyList(), ecloudChildPermission("list"), ecloudPermission("list"))
            .add("placeholders", Collections.emptyList(), ecloudChildPermission("placeholders"), ecloudPermission("placeholders"))
            .add("refresh", Collections.emptyList(), ecloudChildPermission("refresh"), ecloudPermission("refresh"))
            .add("status", Collections.emptyList(), ecloudChildPermission("status"), ecloudPermission("status"))
            .add("update", Collections.emptyList(), ecloudChildPermission("update"), ecloudPermission("update"))
            .build();

    private PlaceholderCommandCatalogs() {
    }

    public static CommandCatalog root() {
        return ROOT;
    }

    public static CommandCatalog ecloud() {
        return ECLOUD;
    }

    private static java.util.List<String> permission(final String command) {
        return Collections.singletonList("placeholderapi." + command);
    }

    private static java.util.List<String> adminOr(final String command) {
        return Arrays.asList("placeholderapi.*", "placeholderapi.admin", "placeholderapi." + command);
    }

    private static java.util.List<String> ecloudPermission(final String command) {
        return Arrays.asList("placeholderapi.*", "placeholderapi.ecloud.*", "placeholderapi.ecloud." + command);
    }

    private static java.util.List<String> ecloudChildPermission(final String command) {
        return Collections.singletonList("placeholderapi.ecloud." + command);
    }
}
