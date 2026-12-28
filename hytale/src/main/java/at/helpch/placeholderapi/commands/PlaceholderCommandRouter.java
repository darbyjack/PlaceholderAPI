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


import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import at.helpch.placeholderapi.PlaceholderAPIPlugin;
import com.hypixel.hytale.server.core.command.system.*;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class PlaceholderCommandRouter extends AbstractCommand {

    @NotNull
    private final Function<CommandSender, HytaleCommandAdapter> adapters;
    static boolean hasPermission(final CommandSender sender, final PlaceholderCommand command) {
        return HytaleCommandBehavior.allowsRoot(sender, command.getLabel());
    }

    @Override
    public String getName() {
        return "papi";
    }

    protected boolean canGeneratePermission() {
        return false;
    }

    public PlaceholderCommandRouter(@NotNull final PlaceholderAPIPlugin plugin) {
        this(plugin, sender -> new HytaleCommandAdapter(plugin, sender));
    }

    PlaceholderCommandRouter(final PlaceholderAPIPlugin plugin,
                             final Function<CommandSender, HytaleCommandAdapter> adapters) {
        super("papi", "papi");
        requireNoPermission();
        addAliases("placeholderapi");
        setAllowsExtraArguments(true);

        this.adapters = adapters;

    }

    @Override
    protected @Nullable CompletableFuture<Void> execute(@NotNull final CommandContext context) {
        final String[] input = context.getInputString().trim().split("\\s+");
        final int commandIndex = input.length > 0
                && (input[0].equalsIgnoreCase(getName()) || input[0].equalsIgnoreCase("placeholderapi")) ? 1 : 0;
        final String[] args = Arrays.copyOfRange(input, commandIndex, input.length);
        final CommandSender sender = context.sender();

        if (args.length == 0 || args[0].isBlank()) {
            adapters.apply(sender).executeRootFallbackVersion();
            return CompletableFuture.completedFuture(null);
        }

        final String search = args[0].toLowerCase(Locale.ROOT);
        adapters.apply(sender).executeRoot(search, Arrays.asList(Arrays.copyOfRange(args, 1, args.length)));

        return CompletableFuture.completedFuture(null);
    }

}
