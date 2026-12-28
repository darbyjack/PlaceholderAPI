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

package at.helpch.placeholderapi.commands;


import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import at.helpch.placeholderapi.PlaceholderAPIPlugin;
import at.helpch.placeholderapi.commands.impl.cloud.CommandECloud;
import at.helpch.placeholderapi.commands.impl.local.*;
import me.clip.placeholderapi.internal.command.CommandCatalog;
import me.clip.placeholderapi.internal.command.PlaceholderCommandCatalogs;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.*;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

public final class PlaceholderCommandRouter extends AbstractCommand {

    @Unmodifiable
    private static final List<PlaceholderCommand> COMMANDS = List.of(new CommandHelp(),
            new CommandInfo(),
            new CommandList(),
            new CommandDump(),
            new CommandECloud(),
            new CommandParse(),
            new CommandReload(),
            new CommandVersion(),
            new CommandExpansionRegister(),
            new CommandExpansionUnregister());

    private static final CommandCatalog COMMAND_CATALOG = PlaceholderCommandCatalogs.root();


    @NotNull
    private final PlaceholderAPIPlugin plugin;
    @NotNull
    @Unmodifiable
    private final Map<String, PlaceholderCommand> commands;

    static boolean hasPermission(final CommandSender sender, final PlaceholderCommand command) {
        final CommandCatalog.Command definition = COMMAND_CATALOG.find(command.getLabel());
        return definition == null
                ? command.getPermissions().stream().anyMatch(sender::hasPermission)
                : definition.isAllowed(CommandCatalog.Profile.HYTALE, sender::hasPermission);
    }

    @Override
    public String getName() {
        return "papi";
    }

    public PlaceholderCommandRouter(@NotNull final PlaceholderAPIPlugin plugin) {
        super("papi", "papi");
        requireNoPermission();
        addAliases("placeholderapi");
        setAllowsExtraArguments(true);

        this.plugin = plugin;

        final Map<String, PlaceholderCommand> commands = new HashMap<>();

        for (final PlaceholderCommand command : COMMANDS) {
            command.getLabels().forEach(label -> commands.put(label, command));
        }

        this.commands = commands;
    }

    @Override
    protected @Nullable CompletableFuture<Void> execute(@NotNull final CommandContext context) {
        final String[] input = context.getInputString().trim().split("\\s+");
        final int commandIndex = input.length > 0
                && (input[0].equalsIgnoreCase(getName()) || input[0].equalsIgnoreCase("placeholderapi")) ? 1 : 0;
        final String[] args = Arrays.copyOfRange(input, commandIndex, input.length);
        final CommandSender sender = context.sender();

        if (args.length == 0 || args[0].isBlank()) {
            final PlaceholderCommand fallback = commands.get("version");
            if (fallback != null) {
                fallback.evaluate(plugin, sender, "", Collections.emptyList());
            }

            return CompletableFuture.completedFuture(null);
        }

        final String search = args[0].toLowerCase(Locale.ROOT);
        final PlaceholderCommand target = commands.get(search);

        if (target == null) {
            sender.sendMessage(Message.raw("Unknown command ").color(Color.RED).insert(Message.raw(search).color(Color.LIGHT_GRAY)));

            return CompletableFuture.completedFuture(null);
        }

        final CommandCatalog.Command definition = COMMAND_CATALOG.find(search);
        if (!(definition == null ? hasPermission(sender, target)
                : definition.isAllowed(CommandCatalog.Profile.HYTALE, sender::hasPermission))) {
            sender.sendMessage(Message.raw("You do not have permission to do this!").color(Color.RED));

            return CompletableFuture.completedFuture(null);
        }

        target
                .evaluate(plugin, sender, search, Arrays.asList(Arrays.copyOfRange(args, 1, args.length)));

        return CompletableFuture.completedFuture(null);
    }

}
