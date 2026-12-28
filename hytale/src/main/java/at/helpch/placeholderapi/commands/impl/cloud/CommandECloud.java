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
 */

package at.helpch.placeholderapi.commands.impl.cloud;

import at.helpch.placeholderapi.PlaceholderAPIPlugin;
import at.helpch.placeholderapi.commands.HytaleCommandAdapter;
import at.helpch.placeholderapi.commands.PlaceholderCommand;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Unmodifiable;

/** Compatibility command wrapper. Shared behavior is executed by the Hytale adapter. */
public final class CommandECloud extends PlaceholderCommand {
    @Unmodifiable
    private static final List<PlaceholderCommand> COMMANDS = List.of(
            new CommandECloudClear(), new CommandECloudStatus(), new CommandECloudUpdate(),
            new CommandECloudRefresh(), new CommandECloudDownload(), new CommandECloudExpansionInfo(),
            new CommandECloudExpansionList(), new CommandECloudExpansionPlaceholders());

    static {
        COMMANDS.forEach(command -> command.setPermissions("placeholderapi.ecloud." + command.getLabel()));
    }

    public CommandECloud() {
        super("ecloud");
        setPermissions("placeholderapi.ecloud.*", "placeholderapi.ecloud");
        COMMANDS.stream().map(PlaceholderCommand::getPermissions).flatMap(Set::stream).forEach(this::setPermissions);
    }

    @Override
    public void evaluate(@NotNull final PlaceholderAPIPlugin plugin, @NotNull final CommandSender sender,
                         @NotNull final String alias, @NotNull @Unmodifiable final List<String> params) {
        final String child = params.isEmpty() ? "" : params.getFirst().toLowerCase(Locale.ROOT);
        new HytaleCommandAdapter(plugin, sender).executeECloud(child,
                params.isEmpty() ? List.of() : params.subList(1, params.size()));
    }
}
