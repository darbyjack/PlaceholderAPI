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

package me.clip.placeholderapi.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceholderCommandRouterTest {

    @Test
    void routesUnknownAndDeniedAliasThroughTheRootCommand() {
        final List<String> messages = new ArrayList<>();
        final CommandSender sender = sender(false, messages);
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null);
        final Command command = new TestCommand();

        assertTrue(router.onCommand(sender, command, "papi", new String[]{"Missing"}));
        assertEquals("§cUnknown command §7missing", messages.get(0));

        assertTrue(router.onCommand(sender, command, "papi", new String[]{"parserel"}));
        assertEquals("§cYou do not have permission to do this!", messages.get(1));
    }

    @Test
    void filtersRootCompletionsByPermissionAndCaseInsensitivePrefix() {
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null);
        final List<String> suggestions = router.onTabComplete(sender(true, new ArrayList<>()),
                new TestCommand(), "papi", new String[]{"PA"});

        assertEquals("parse", suggestions.get(0));
        assertTrue(suggestions.contains("parserel"));
        assertTrue(router.onTabComplete(sender(false, new ArrayList<>()),
                new TestCommand(), "papi", new String[]{"PA"}).isEmpty());
    }

    private static CommandSender sender(final boolean permission, final List<String> messages) {
        return (CommandSender) Proxy.newProxyInstance(CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("hasPermission")) {
                        return permission;
                    }
                    if (method.getName().equals("sendMessage")) {
                        messages.add((String) arguments[0]);
                        return null;
                    }
                    if (method.getName().equals("getName")) {
                        return "test";
                    }
                    if (method.getName().equals("toString")) {
                        return "test";
                    }
                    return null;
                });
    }

    private static final class TestCommand extends Command {
        private TestCommand() {
            super("placeholderapi");
        }

        @Override
        public boolean execute(final CommandSender sender, final String commandLabel, final String[] args) {
            return true;
        }
    }
}
