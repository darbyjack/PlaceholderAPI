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

package at.helpch.placeholderapi.commands;

import at.helpch.placeholderapi.PlaceholderAPIPlugin;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import me.clip.placeholderapi.internal.command.CommandCatalog;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior;
import me.clip.placeholderapi.internal.command.PlaceholderCommandCatalogs;
import java.util.Comparator;

/** Hytale inputs for the shared, platform-neutral command behavior. */
public final class HytaleCommandBehavior {
    private HytaleCommandBehavior() { }

    public static PapiCommandBehavior.Capabilities capabilities(final CommandSender sender) {
        return capabilities(sender, true, true);
    }

    public static PapiCommandBehavior.Capabilities rootFallbackCapabilities(final CommandSender sender) {
        return new PapiCommandBehavior.Capabilities(CommandCatalog.Profile.HYTALE, false,
                at.helpch.placeholderapi.commands.impl.cloud.CommandECloudDownload.transfersAvailable(),
                sender instanceof Player || sender instanceof PlayerRef, true, true, permission -> true, null);
    }

    public static PapiCommandBehavior.Capabilities capabilities(final CommandSender sender,
                                                                 final PlaceholderAPIPlugin plugin) {
        final Comparator<PapiCommandBehavior.CloudExpansion> ordering = (left, right) -> {
            final var nativeLeft = plugin.cloudExpansionManager().findCloudExpansionByName(left.getName()).orElse(null);
            final var nativeRight = plugin.cloudExpansionManager().findCloudExpansionByName(right.getName()).orElse(null);
            if (nativeLeft == null || nativeRight == null) return left.getName().compareToIgnoreCase(right.getName());
            return plugin.configManager().config().cloudSorting().compare(nativeLeft, nativeRight);
        };
        return new PapiCommandBehavior.Capabilities(CommandCatalog.Profile.HYTALE, false,
                at.helpch.placeholderapi.commands.impl.cloud.CommandECloudDownload.transfersAvailable(),
                sender instanceof Player || sender instanceof PlayerRef,
                plugin.configManager().config().cloudEnabled(), !plugin.cloudExpansionManager().getCloudExpansions().isEmpty(),
                sender::hasPermission, ordering);
    }

    private static PapiCommandBehavior.Capabilities capabilities(final CommandSender sender,
                                                                  final boolean cloudEnabled,
                                                                  final boolean cloudHasData) {
        return new PapiCommandBehavior.Capabilities(CommandCatalog.Profile.HYTALE, false,
                at.helpch.placeholderapi.commands.impl.cloud.CommandECloudDownload.transfersAvailable(),
                sender instanceof Player || sender instanceof PlayerRef, cloudEnabled, cloudHasData,
                sender::hasPermission, null);
    }

    public static boolean allowsRoot(final CommandSender sender, final String label) {
        return capabilities(sender).allowed(PlaceholderCommandCatalogs.root(), label);
    }

    public static boolean allowsECloud(final CommandSender sender, final String label) {
        final PapiCommandBehavior.Capabilities capabilities = capabilities(sender);
        return capabilities.allowed(PlaceholderCommandCatalogs.root(), "ecloud")
                && (label == null || capabilities.allowed(PlaceholderCommandCatalogs.ecloud(), label));
    }

    public static PapiCommandBehavior.Outcome validateECloud(final PlaceholderAPIPlugin plugin,
                                                              final CommandSender sender,
                                                              final String child) {
        return PapiCommandBehavior.validateCloud(child,
                plugin == null ? capabilities(sender) : capabilities(sender, plugin));
    }
}
