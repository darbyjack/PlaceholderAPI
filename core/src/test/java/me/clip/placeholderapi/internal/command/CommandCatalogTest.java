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

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandCatalogTest {

    @Test
    void catalogsEveryExistingRootAndEcloudLabel() {
        for (final String label : Arrays.asList("help", "info", "list", "dump", "ecloud", "parse",
                "bcparse", "parserel", "cmdparse", "reload", "version", "register", "unregister")) {
            assertTrue(PlaceholderCommandCatalogs.root().find(label) != null, label);
        }
        for (final String label : Arrays.asList("clear", "download", "info", "list", "placeholders",
                "refresh", "status", "update")) {
            assertTrue(PlaceholderCommandCatalogs.ecloud().find(label) != null, "ecloud " + label);
        }
    }

    @Test
    void sharesAliasesAndProfilesPermissionRules() {
        final CommandCatalog root = PlaceholderCommandCatalogs.root();

        assertEquals("parse", root.find("PARSEREL").getLabel());
        assertEquals(Collections.singletonList("placeholderapi.parse"),
                root.find("parse").getPermissions(CommandCatalog.Profile.BUKKIT));
        assertEquals(Collections.singletonList("placeholderapi.parse"),
                root.find("parse").getPermissions(CommandCatalog.Profile.VELOCITY));
        assertEquals(Arrays.asList("placeholderapi.*", "placeholderapi.admin", "placeholderapi.parse"),
                root.find("parse").getPermissions(CommandCatalog.Profile.HYTALE));
        assertTrue(root.find("parse").isAllowed(CommandCatalog.Profile.HYTALE,
                "placeholderapi.admin"::equals));
    }

    @Test
    void filtersRootSuggestionsByPermissionAndPrefix() {
        assertEquals(Arrays.asList("parse", "parserel", "parse", "parserel", "parse", "parserel", "parse", "parserel"), PlaceholderCommandCatalogs.root()
                .suggestions(CommandCatalog.Profile.BUKKIT, "pa", "placeholderapi.parse"::equals));
    }

    @Test
    void keepsEcloudPermissionAlternativesSeparateFromBukkitPermissions() {
        final CommandCatalog.Command bukkit = PlaceholderCommandCatalogs.ecloud().find("download");
        assertEquals(Collections.singletonList("placeholderapi.ecloud.download"),
                bukkit.getPermissions(CommandCatalog.Profile.BUKKIT));
        assertEquals(Arrays.asList("placeholderapi.*", "placeholderapi.ecloud.*", "placeholderapi.ecloud.download"),
                bukkit.getPermissions(CommandCatalog.Profile.HYTALE));
        assertNull(PlaceholderCommandCatalogs.root().find("download"));
    }
}
