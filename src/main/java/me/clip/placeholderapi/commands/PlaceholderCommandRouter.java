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

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import me.clip.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.commands.impl.cloud.CommandECloud;
import me.clip.placeholderapi.commands.impl.local.CommandDump;
import me.clip.placeholderapi.commands.impl.local.CommandExpansionRegister;
import me.clip.placeholderapi.commands.impl.local.CommandExpansionUnregister;
import me.clip.placeholderapi.commands.impl.local.CommandHelp;
import me.clip.placeholderapi.commands.impl.local.CommandInfo;
import me.clip.placeholderapi.commands.impl.local.CommandList;
import me.clip.placeholderapi.commands.impl.local.CommandParse;
import me.clip.placeholderapi.commands.impl.local.CommandReload;
import me.clip.placeholderapi.commands.impl.local.CommandVersion;
import me.clip.placeholderapi.internal.command.CommandCatalog;
import me.clip.placeholderapi.internal.command.PlaceholderCommandCatalogs;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior;
import me.clip.placeholderapi.util.Msg;
import me.clip.placeholderapi.util.Format;
import com.google.common.base.Strings;
import java.text.SimpleDateFormat;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;

import static net.kyori.adventure.text.Component.newline;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.format.NamedTextColor.*;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior.CloudInfo;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior.CloudPage;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior.CloudStatus;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior.Expansion;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior.PluginInfo;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior.TransferCompletion;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Unmodifiable;

public final class PlaceholderCommandRouter implements CommandExecutor, TabCompleter {
    @Unmodifiable
    private static final List<PlaceholderCommand> COMMANDS = ImmutableList.of(new CommandHelp(),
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
    private final PapiCommandBehavior.Operations testOperations;
    @NotNull
    @Unmodifiable
    private final Map<String, PlaceholderCommand> commands;


    public PlaceholderCommandRouter(@NotNull final PlaceholderAPIPlugin plugin) {
        this(plugin, null);
    }

    PlaceholderCommandRouter(@NotNull final PlaceholderAPIPlugin plugin,
                             final PapiCommandBehavior.Operations operations) {
        this.plugin = plugin;
        this.testOperations = operations;

        final ImmutableMap.Builder<String, PlaceholderCommand> commands = ImmutableMap.builder();

        for (final PlaceholderCommand command : COMMANDS) {
            command.getLabels().forEach(label -> commands.put(label, command));
        }

        this.commands = commands.build();
    }


    @Override
    public boolean onCommand(@NotNull final CommandSender sender, @NotNull final Command command,
                             @NotNull final String alias, @NotNull final String[] args) {
        if (args.length == 0) {
            final PapiCommandBehavior.Capabilities unguarded = new PapiCommandBehavior.Capabilities(
                    CommandCatalog.Profile.BUKKIT, true, true, sender instanceof Player,
                    capabilities(sender).isCloudEnabled(), capabilities(sender).hasCloudData(), ignored -> true, null);
            final PapiCommandBehavior.Outcome outcome = PapiCommandBehavior.execute("version", "version",
                    Collections.<String>emptyList(), unguarded, operations(sender), null, null);
            render(sender, "version", Collections.<String>emptyList(), outcome);
            return true;
        }
        final String root = args.length == 0 ? "version" : args[0].toLowerCase(Locale.ROOT);
        final List<String> arguments = args.length == 0 ? Collections.<String>emptyList()
                : Arrays.asList(Arrays.copyOfRange(args, 1, args.length));
        final PapiCommandBehavior.Outcome outcome = "ecloud".equals(root)
                ? executeCloud(arguments, sender) : execute(root, root, arguments, sender);
        render(sender, root, arguments, outcome);
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull final CommandSender sender, @NotNull final Command command,
                                      @NotNull final String alias, @NotNull final String[] args) {
        final List<String> suggestions = new ArrayList<>();

        if (args.length > 1) {
            final PlaceholderCommand target = this.commands.get(args[0].toLowerCase(Locale.ROOT));

            if (target != null) {
                if ("ecloud".equalsIgnoreCase(args[0])) {
                    final boolean completingChild = args.length == 2;
                    suggestions.addAll(PapiCommandBehavior.complete("ecloud", completingChild ? "" : args[1],
                            Arrays.asList(Arrays.copyOfRange(args, completingChild ? 1 : 2, args.length)),
                            capabilities(sender), operations(sender)));
                    return suggestions;
                }
                suggestions.addAll(PapiCommandBehavior.complete(args[0], args[0],
                        Arrays.asList(Arrays.copyOfRange(args, 1, args.length)), capabilities(sender), operations(sender)));
            }

            return suggestions;
        }

        suggestions.addAll(COMMAND_CATALOG.suggestions(CommandCatalog.Profile.BUKKIT,
                args.length == 0 ? null : args[0], sender::hasPermission));

        return suggestions;
    }

    private PapiCommandBehavior.Outcome execute(final String command, final String alias,
                                                final List<String> arguments, final CommandSender sender) {
        final PapiCommandBehavior.Operations operations = operations(sender);
        return PapiCommandBehavior.execute(command, alias, arguments, capabilities(sender), operations, null,
                outcome -> render(sender, command, arguments, outcome));
    }

    private PapiCommandBehavior.Outcome executeCloud(final List<String> arguments, final CommandSender sender) {
        final String child = arguments.isEmpty() ? "" : arguments.get(0);
        final PapiCommandBehavior.Operations operations = operations(sender);
        final boolean update = "update".equalsIgnoreCase(child);
        final List<PapiCommandBehavior.Outcome> completedUpdates = new ArrayList<>();
        final Object updateLock = new Object();
        final int[] expectedUpdates = {-1};
        final PapiCommandBehavior.OutcomeCallback callback = outcome -> {
            if (!update) { render(sender, "ecloud " + child, arguments, outcome); return; }
            boolean complete;
            synchronized (updateLock) {
                completedUpdates.add(outcome);
                complete = expectedUpdates[0] >= 0 && completedUpdates.size() == expectedUpdates[0];
            }
            if (complete) renderUpdateResults(sender, completedUpdates);
        };
        final PapiCommandBehavior.Outcome result = PapiCommandBehavior.execute("ecloud", child,
                arguments.isEmpty() ? Collections.<String>emptyList() : arguments.subList(1, arguments.size()),
                capabilities(sender), operations, cloudTransfer(operations), callback);
        if (update && result.getCode() == PapiCommandBehavior.Code.PENDING) {
            @SuppressWarnings("unchecked") final List<PapiCommandBehavior.CloudExpansion> selected =
                    (List<PapiCommandBehavior.CloudExpansion>) result.getData();
            boolean complete;
            synchronized (updateLock) {
                expectedUpdates[0] = selected.size();
                complete = completedUpdates.size() == expectedUpdates[0];
            }
            final List<String> names = new ArrayList<>();
            for (final PapiCommandBehavior.CloudExpansion expansion : selected) names.add(expansion.getName());
            Msg.msg(sender, "&aUpdating expansions: " + names.stream()
                    .collect(java.util.stream.Collectors.joining("&7, &6", "&8[&6", "&8]&r")));
            if (complete) renderUpdateResults(sender, completedUpdates);
        } else if (!update) {
            render(sender, "ecloud " + child, arguments, result);
        }
        return result;
    }

    private PapiCommandBehavior.Operations operations(final CommandSender sender) {
        return testOperations == null ? new BukkitCommandOperations(plugin, sender) : testOperations;
    }

    private PapiCommandBehavior.CloudTransfer cloudTransfer(final PapiCommandBehavior.Operations operations) {
        return operations instanceof BukkitCommandOperations ? ((BukkitCommandOperations) operations).cloudTransfer()
                : operations instanceof PapiCommandBehavior.CloudTransfer ? (PapiCommandBehavior.CloudTransfer) operations
                : new PapiCommandBehavior.CloudTransfer() {
                    @Override public void download(final PapiCommandBehavior.CloudExpansion expansion,
                                                   final PapiCommandBehavior.CloudVersion version,
                                                   final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) { }
                    @Override public void update(final PapiCommandBehavior.CloudExpansion expansion,
                                                 final PapiCommandBehavior.CloudVersion version,
                                                 final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) { }
                };
    }

    private void render(final CommandSender sender, final String command, final List<String> arguments,
                        final PapiCommandBehavior.Outcome outcome) {
        switch (outcome.getCode()) {
            case DENIED: Msg.msg(sender, "&cYou do not have permission to do this!"); return;
            case UNKNOWN_COMMAND: Msg.msg(sender, "&cUnknown command &7" + outcome.getCommand()); return;
            case CLOUD_DISABLED:
                Msg.msg(sender, "&cThe eCloud Manager is not enabled! To enable it, set 'cloud_enabled' to true and reload the plugin."); return;
            case CLOUD_DATA_UNAVAILABLE:
                Msg.msg(sender, "&cThere is no available data from the eCloud. Please try running &f/papi ecloud refresh&c. If this does not resolve the issue, the eCloud may be blocked by your firewall, server host, or service provider.\n&r\n&cMore information: &fhttps://placeholderapi.com/ecloud-blocked"); return;
            case HELP:
                if (command.startsWith("ecloud")) renderEcloudHelp(sender);
                else renderRootHelp(sender, outcome);
                return;
            case OK: renderSuccess(sender, command, arguments, outcome); return;
            case PENDING: return;
            case PLAYER_REQUIRED: Msg.msg(sender, "&cYou must be a player to use &7me&c as a target!"); return;
            case TARGET_NOT_FOUND: renderMissing(sender, command, outcome); return;
            case VERSION_NOT_FOUND: renderMissingVersion(sender, command, outcome); return;
            case INVALID_ARGUMENTS: renderInvalid(sender, command, outcome); return;
            case NO_PLACEHOLDERS: Msg.msg(sender, "&cThe expansion specified does not have placeholders listed."); return;
            case INVALID_PAGE: Msg.msg(sender, "&cPage number must be an integer."); return;
            case PAGE_OUT_OF_RANGE: Msg.msg(sender, "&cPage number must be in the range &8[&a" + outcome.getDetail().replace("..", "&7..&a") + "&8]"); return;
            case NO_UPDATES:
                Msg.msg(sender, "&cNo updates available for " + ("all".equalsIgnoreCase(outcome.getDetail())
                        ? "your active expansions." : "this expansion.")); return;
            case RELOAD_BLOCKED: return;
            case TRANSFER_UNAVAILABLE: return;
            case ASYNC_SUCCESS: renderAsyncSuccess(sender, command, outcome); return;
            case ASYNC_FAILURE: renderAsyncFailure(sender, command, arguments, outcome); return;
            default: return;
        }
    }

    private void renderRootHelp(final CommandSender sender, final PapiCommandBehavior.Outcome outcome) {
        // The legacy help command is presentation only; the engine has already selected this outcome.
        new CommandHelp().evaluate(plugin, sender, "help", Collections.<String>emptyList());
    }

    private void renderEcloudHelp(final CommandSender sender) {
        Msg.msg(sender,
                "&b&lPlaceholderAPI &8- &7eCloud Help Menu &8- ", " ",
                "&b/papi &fecloud status", "  &7&oView status of the eCloud",
                "&b/papi &fecloud list <all/{author}/installed> {page}", "  &7&oList all/author specific available expansions",
                "&b/papi &fecloud info <expansion name> {version}", "  &7&oView information about a specific expansion available on the eCloud",
                "&b/papi &fecloud placeholders <expansion name>", "  &7&oView placeholders for an expansion",
                "&b/papi &fecloud download <expansion name> {version}", "  &7&oDownload an expansion from the eCloud",
                "&b/papi &fecloud update <expansion name/all>", "  &7&oUpdate a specific/all installed expansions",
                "&b/papi &fecloud refresh", "  &7&oFetch the most up to date list of expansions available.",
                "&b/papi &fecloud clear", "  &7&oClear the expansion cloud cache.");
    }

    @SuppressWarnings("unchecked")
    private void renderSuccess(final CommandSender sender, final String command, final List<String> arguments,
                               final PapiCommandBehavior.Outcome outcome) {
        final Object data = outcome.getData();
        if ("help".equals(command)) { renderRootHelp(sender, outcome); return; }
        if ("version".equals(command)) {
            final PluginInfo info = (PluginInfo) data;
            Msg.msg(sender, "&b&lPlaceholderAPI &7(&f" + info.getPluginVersion() + "&7)",
                    "&7Author: &f" + (plugin == null ? "[]" : plugin.getDescription().getAuthors()), "&7PAPI Commands: &b/papi &fhelp",
                    "&7eCloud Commands&8: &b/papi &fecloud"); return;
        }
        if ("reload".equals(command)) return;
        if ("unregister".equals(command)) {
            final Expansion expansion = (Expansion) data;
            Msg.msg(sender, "&aSuccessfully unregistered expansion: &f" + expansion.getName()); return;
        }
        if ("info".equals(command)) { renderLocalInfo(sender, (Expansion) data); return; }
        if ("list".equals(command)) {
            final List<Expansion> values = (List<Expansion>) data;
            if (values.isEmpty()) { Msg.msg(sender, "&cThere are no placeholder hooks active!"); return; }
            final List<String> identifiers = new ArrayList<>();
            for (final Expansion expansion : values) identifiers.add(expansion.getIdentifier());
            Collections.sort(identifiers);
            final List<List<String>> rows = new ArrayList<>();
            for (int i = 0; i < identifiers.size(); i += 10) rows.add(identifiers.subList(i, Math.min(i + 10, identifiers.size())));
            final List<String> lines = new ArrayList<>();
            for (final List<String> row : rows) lines.add(String.join("&7, &a", row));
            Msg.msg(sender, "&7A total of &f" + identifiers.size() + "&7 placeholder hook(s) are active: &a",
                    String.join("\n", lines)); return;
        }
        if (command.startsWith("ecloud")) { renderCloudSuccess(sender, arguments, outcome); return; }
        // Parse behavior already sent/broadcast/dispatched from the operations port.
    }

    private void renderCloudSuccess(final CommandSender sender, final List<String> arguments,
                                    final PapiCommandBehavior.Outcome outcome) {
        final String child = arguments.isEmpty() ? "" : arguments.get(0).toLowerCase(Locale.ROOT);
        final Object data = outcome.getData();
        if ("clear".equals(child)) { Msg.msg(sender, "&aThe eCloud cache has been cleared!"); return; }
        if ("refresh".equals(child)) { Msg.msg(sender, "&aThe eCloud manager has been refreshed!"); return; }
        if ("status".equals(child)) {
            final CloudStatus status = (CloudStatus) data;
            final StringBuilder text = new StringBuilder("&bThere are &a").append(status.getExpansionCount())
                    .append("&b expansions available on the eCloud.\n&7A total of &f").append(status.getAuthorCount())
                    .append("&7 authors have contributed to the eCloud.");
            if (status.getUpdateCount() > 0) text.append("\n&eYou have &f").append(status.getUpdateCount())
                    .append(status.getUpdateCount() > 1 ? "&e expansions" : "&e expansion")
                    .append(status.getUpdateCount() > 1 ? "&e have an update available." : "&e has an update available.");
            Msg.msg(sender, text.toString()); return;
        }
        if ("info".equals(child)) { renderCloudInfo(sender, (CloudInfo) data, arguments); return; }
        if ("placeholders".equals(child)) {
            final List<String> values = (List<String>) data;
            final List<String> sorted = new ArrayList<>(values); Collections.sort(sorted);
            final List<String> rows = new ArrayList<>();
            for (int i = 0; i < sorted.size(); i += 10)
                rows.add(String.join(", ", sorted.subList(i, Math.min(i + 10, sorted.size()))));
            Msg.msg(sender, "&6" + sorted.size() + "&7 placeholders: &a", String.join("\n", rows)); return;
        }
        if ("list".equals(child)) { renderCloudPage(sender, (CloudPage) data); return; }
        if ("download".equals(child) || "update".equals(child)) return;
    }

    private void renderLocalInfo(final CommandSender sender, final Expansion expansion) {
        final StringBuilder builder = new StringBuilder("&7Placeholder expansion info for: &r")
                .append(expansion.getName()).append('\n').append("&7Status: &r")
                .append(expansion.isRegistered() ? "&aRegistered" : "7cNotRegistered").append('\n');
        if (expansion.getAuthor() != null) builder.append("&7Author: &r").append(expansion.getAuthor()).append('\n');
        if (expansion.getVersion() != null) builder.append("&7Version: &r").append(expansion.getVersion()).append('\n');
        if (expansion.getRequiredPlugin() != null) builder.append("&7Requires plugin: &r").append(expansion.getRequiredPlugin()).append('\n');
        if (!expansion.getPlaceholders().isEmpty()) {
            builder.append("&8&m-- &7Placeholders &8&m--&r\n");
            for (final String placeholder : expansion.getPlaceholders()) builder.append(placeholder).append('\n');
        }
        Msg.msg(sender, builder.toString());
    }

    private void renderCloudInfo(final CommandSender sender, final CloudInfo info, final List<String> args) {
        final PapiCommandBehavior.CloudExpansion expansion = info.getExpansion();
        final PapiCommandBehavior.CloudVersion version = info.getVersion();
        final StringBuilder text = new StringBuilder("&bExpansion: &f").append(expansion.hasUpdate() ? "&e" : "&a")
                .append(expansion.getName()).append('\n').append("&bAuthor: &f").append(expansion.getAuthor()).append('\n');
        if (args.size() < 3) {
            text.append("&bLatest Version: &f").append(version.getVersion()).append('\n')
                    .append("&bReleased: &f").append(expansion.getUpdatedAgo()).append(" ago\n")
                    .append("&bVerified: ").append(version.isVerified() ? "&a&l✔" : "&c&l❌").append('\n')
                    .append("&bRelease Notes: &f").append(version.getReleaseNotes()).append('\n');
        } else {
            text.append("&bVersion: &f").append(version.getVersion()).append('\n')
                    .append("&bVerified: ").append(version.isVerified() ? "&a&l✔" : "&c&l❌").append('\n')
                    .append("&bRelease Notes: &f").append(version.getReleaseNotes()).append('\n')
                    .append("&bDownload URL: &f").append(version.getUrl()).append('\n');
        }
        Msg.msg(sender, text.toString());
    }

    private void renderCloudPage(final CommandSender sender, final CloudPage page) {
        if (!(sender instanceof org.bukkit.entity.Player)) {
            final List<List<String>> rows = new ArrayList<>();
            final boolean installed = page.isInstalledOnly();
            rows.add(Arrays.asList("&f", "&9Name", "&9Author", "&9Verified",
                    installed ? "&9Version" : "&9Latest Version"));
            int number = page.getFirstIndex();
            for (final PapiCommandBehavior.CloudExpansion expansion : page.getExpansions()) {
                final PapiCommandBehavior.CloudVersion version = expansion.findVersion(expansion.getLatestVersion());
                final List<String> row = new ArrayList<>();
                row.add("&8" + number++ + ".");
                row.add((expansion.hasUpdate() ? "&6" : expansion.isInstalled() ? "&a" : "&7") + expansion.getName());
                row.add("&f" + expansion.getAuthor());
                row.add(version != null && version.isVerified() ? "&aY" : "&cN");
                row.add("&f" + (installed ? expansion.getCurrentVersion() : expansion.getLatestVersion()));
                rows.add(row);
            }
            final List<String> table = Format.tablify(Format.Align.LEFT, rows).orElse(Collections.<String>emptyList());
            final StringBuilder rendered = new StringBuilder();
            if (page.isFullListing()) rendered.append("&b").append("all".equalsIgnoreCase(page.getTarget()) ? "All Expansions" : "installed".equalsIgnoreCase(page.getTarget()) ? "Installed Expansions" : "Expansions by &f" + page.getTarget()).append('\n');
            else rendered.append("&b").append("all".equalsIgnoreCase(page.getTarget()) ? "All Expansions" : "installed".equalsIgnoreCase(page.getTarget()) ? "Installed Expansions" : "Expansions by &f" + page.getTarget()).append(" &bPage&7: &a").append(page.getPage()).append("&r\n");
            if (!table.isEmpty()) {
                table.add(1, "&8" + Strings.repeat("-", Math.max(0, table.get(0).length() - (rows.get(0).size() * 2))));
                rendered.append(String.join("\n", table));
            }
            Msg.msg(sender, rendered.toString());
            return;
        }
        final StringBuilder text = new StringBuilder("&b");
        if ("all".equalsIgnoreCase(page.getTarget())) text.append("All Expansions");
        else if ("installed".equalsIgnoreCase(page.getTarget())) text.append("Installed Expansions");
        else text.append("Expansions by &f").append(page.getTarget());
        if (!page.isFullListing()) text.append(" &bPage&7: &a").append(page.getPage()).append("&r");
        text.append('\n');
        Msg.msg(sender, text.toString());
        ((Player) sender).sendMessage(renderCloudAdventure(page));
    }

    private Component renderCloudAdventure(final CloudPage page) {
        final SimpleDateFormat dateFormat = PlaceholderAPIPlugin.getDateFormat();
        final TextComponent.Builder message = text();
        final List<PapiCommandBehavior.CloudExpansion> expansions = page.getExpansions();
        for (int index = 0; index < expansions.size(); index++) {
            final PapiCommandBehavior.CloudExpansion expansion = expansions.get(index);
            final PapiCommandBehavior.CloudVersion version = expansion.findVersion(expansion.getLatestVersion());
            final TextComponent.Builder line = text();
            line.append(text((index + (page.getPage() - 1) * 10 + 1) + ". ", DARK_GRAY));
            final NamedTextColor color = expansion.hasUpdate() ? GOLD : expansion.isInstalled() ? GREEN : GRAY;
            line.append(text(expansion.getName(), color));
            line.clickEvent(ClickEvent.suggestCommand("/papi ecloud download " + expansion.getName()));
            final TextComponent.Builder hover = text("Click to download this expansion!", AQUA)
                    .append(newline()).append(newline())
                    .append(text("Author: ", AQUA)).append(text(expansion.getAuthor(), WHITE))
                    .append(newline()).append(text("Version: ", AQUA))
                    .append(text(version == null ? "" : version.getVersion(), WHITE))
                    .append(newline()).append(text("Verified: ", AQUA))
                    .append(text(version != null && version.isVerified() ? "✔" : "❌",
                            version != null && version.isVerified() ? GREEN : RED, TextDecoration.BOLD))
                    .append(newline()).append(text("Released: ", AQUA))
                    .append(text(dateFormat.format(expansion.getLastUpdate()), WHITE)).toBuilder();
            Optional.ofNullable(expansion.getDescription()).filter(description -> !description.isEmpty())
                    .ifPresent(description -> hover.append(newline()).append(newline())
                            .append(text(description.replace("\r", "").trim(), WHITE)));
            line.hoverEvent(HoverEvent.showText(hover.build()));
            if (index != expansions.size() - 1) line.append(newline());
            message.append(line.build());
        }
        if (page.getPageCount() > 1) {
            message.append(newline());
            final TextComponent.Builder left = text("◀", page.getPage() > 1 ? GRAY : DARK_GRAY).toBuilder();
            if (page.getPage() > 1) left.clickEvent(ClickEvent.runCommand(
                    "/papi ecloud list " + page.getTarget() + " " + (page.getPage() - 1)));
            final TextComponent.Builder right = text("▶", page.getPage() < page.getPageCount() ? GRAY : DARK_GRAY).toBuilder();
            if (page.getPage() < page.getPageCount()) right.clickEvent(ClickEvent.runCommand(
                    "/papi ecloud list " + page.getTarget() + " " + (page.getPage() + 1)));
            message.append(left, text(" " + page.getPage() + " ", GREEN), right);
        }
        return message.build();
    }

    private void renderMissing(final CommandSender sender, final String command,
                               final PapiCommandBehavior.Outcome outcome) {
        final String detail = outcome.getDetail();
        if (command.startsWith("ecloud")) {
            final String child = outcome.getCommand();
            if ("list".equals(child)) Msg.msg(sender, "&cNo expansions available to list.");
            else if ("download".equals(child)) Msg.msg(sender, "&cFailed to find an expansion named: &f" + detail);
            else if ("update".equals(child)) Msg.msg(sender, "&cNo updates available for this expansion.");
            else Msg.msg(sender, "&cThere is no expansion with the name: &f" + detail);
            return;
        }
        if ("info".equals(command) || "unregister".equals(command))
            Msg.msg(sender, "&cThere is no expansion loaded with the identifier: &f" + detail);
        else if ("register".equals(command)) Msg.msg(sender, "&cThe file &f" + detail + "&c doesn't exist!");
        else if ("parse".equals(command) || "bcparse".equals(command) || "cmdparse".equals(command))
            Msg.msg(sender, "&cFailed to find player: &7" + detail);
        else if ("parserel".equals(command)) Msg.msg(sender, "&cFailed to find player: &f" + detail);
    }

    private void renderMissingVersion(final CommandSender sender, final String command,
                                      final PapiCommandBehavior.Outcome outcome) {
        final String detail = outcome.getDetail();
        final List<String> versions = new ArrayList<>();
        for (final Object item : (List<?>) outcome.getData()) versions.add(((PapiCommandBehavior.CloudVersion) item).getVersion());
        Msg.msg(sender, "&cCould not find specified version: &f" + detail,
                (command.endsWith(" info") ? "&aVersions: &f" : "&7Available versions: &f") + versions);
    }

    private void renderInvalid(final CommandSender sender, final String command,
                               final PapiCommandBehavior.Outcome outcome) {
        final String usage = outcome.getDetail();
        if (command.startsWith("ecloud")) {
            final String child = usage.startsWith("ecloud ") ? usage.substring(7).split(" ", 2)[0] : "";
            if ("list".equals(child)) Msg.msg(sender, "&cYou must specify an option. [all, {author}, installed]");
            else if ("download".equals(child)) Msg.msg(sender, "&cYou must supply the name of an expansion.");
            else if ("update".equals(child)) Msg.msg(sender, "&cYou must define 'all' or the name of an expansion to update.");
            else Msg.msg(sender, "&cYou must specify the name of the expansion.");
        } else if ("info".equals(command) || "unregister".equals(command)) {
            Msg.msg(sender, "&cYou must specify the name of the expansion.");
        } else if ("register".equals(command)) Msg.msg(sender, "&cYou must specify the name of an expansion file.");
        else if ("parserel".equals(command)) Msg.msg(sender,
                "&cYou must supply two targets, and a message: &b/papi parserel &7{target one} {target two} &a{message}");
        else if (command.startsWith("parse")) Msg.msg(sender, "&cYou must provide a target and message: &b/papi " + command + " &7{target} &a{message}");
    }

    private void renderAsyncSuccess(final CommandSender sender, final String command,
                                    final PapiCommandBehavior.Outcome outcome) {
        if ("dump".equals(command)) Msg.msg(sender, "&aSuccessfully posted dump: https://paste.helpch.at/" + outcome.getData());
        else if ("register".equals(command) && outcome.getData() instanceof Expansion)
            Msg.msg(sender, "&aSuccessfully registered expansion: &f" + ((Expansion) outcome.getData()).getName());
        else if (command.endsWith(" download") && outcome.getData() instanceof TransferCompletion) {
            final TransferCompletion completion = (TransferCompletion) outcome.getData();
            Msg.msg(sender, "&aSuccessfully downloaded expansion &f" + completion.getExpansion().getName()
                    + " [" + completion.getVersion().getVersion() + "] &ato file: &f"
                    + completion.getTransfer().getFileName(), "&aMake sure to type &f/papi reload &ato enable your new expansion!");
        }
    }

    private void renderUpdateResults(final CommandSender sender, final List<PapiCommandBehavior.Outcome> outcomes) {
        for (final PapiCommandBehavior.Outcome outcome : outcomes) {
            if (outcome.getCode() == PapiCommandBehavior.Code.ASYNC_FAILURE) {
                Msg.msg(sender, "&cFailed to update expansions: &e" + outcome.getDetail());
                return;
            }
        }
        Msg.msg(sender, "&aSuccessfully downloaded updates, registering new versions.");
        final List<String> registered = new ArrayList<>();
        for (final PapiCommandBehavior.Outcome outcome : outcomes) {
            final TransferCompletion completion = (TransferCompletion) outcome.getData();
            if (completion.getTransfer() != null && !completion.getTransfer().getFileName().isEmpty())
                registered.add("  &a" + completion.getExpansion().getName() + " &f" + completion.getVersion().getVersion());
        }
        Msg.msg(sender, "&7Registered expansions:", String.join("\n", registered));
    }

    private void renderAsyncFailure(final CommandSender sender, final String command, final List<String> arguments,
                                    final PapiCommandBehavior.Outcome outcome) {
        if ("dump".equals(command)) {
            plugin.getLogger().warning("failed to post dump details: " + outcome.getDetail());
            Msg.msg(sender, "&cFailed to post dump details, check console.");
        } else if (command.endsWith("download")) {
            Msg.msg(sender, "&cFailed to download expansion: &f" + outcome.getDetail());
        } else if (command.endsWith("update")) {
            Msg.msg(sender, "&cFailed to update expansions: &e" + outcome.getDetail());
        } else if ("register".equals(command)) {
            final String file = arguments.isEmpty() ? "" : arguments.get(0);
            if ("no-expansion-class".equals(outcome.getDetail()))
                Msg.msg(sender, "&cNo expansion class found in file: &f" + new java.io.File(plugin.getLocalExpansionManager().getExpansionsFolder(), file));
            else if ("register-expansion-failed".equals(outcome.getDetail()))
                Msg.msg(sender, "&cFailed to register expansion from &f" + file);
            else Msg.msg(sender, "&cFailed to find expansion in file: &f"
                    + new java.io.File(plugin.getLocalExpansionManager().getExpansionsFolder(), file));
        }
    }

    private PapiCommandBehavior.Capabilities capabilities(final CommandSender sender) {
        final boolean enabled = testOperations != null || plugin != null && plugin.getPlaceholderAPIConfig().isCloudEnabled();
        final boolean data = testOperations != null || plugin != null && !plugin.getCloudExpansionManager().isEmpty();
        final java.util.Comparator<PapiCommandBehavior.CloudExpansion> cloudOrder;
        if (plugin == null || testOperations != null) {
            cloudOrder = null;
        } else {
            final me.clip.placeholderapi.configuration.ExpansionSort sort = plugin.getPlaceholderAPIConfig()
                    .getExpansionSort().orElse(me.clip.placeholderapi.configuration.ExpansionSort.LATEST);
            if (sort == me.clip.placeholderapi.configuration.ExpansionSort.NAME) {
                cloudOrder = java.util.Comparator.comparing(PapiCommandBehavior.CloudExpansion::getName);
            } else if (sort == me.clip.placeholderapi.configuration.ExpansionSort.AUTHOR) {
                cloudOrder = java.util.Comparator.comparing(PapiCommandBehavior.CloudExpansion::getAuthor);
            } else {
                cloudOrder = java.util.Comparator.comparingLong(PapiCommandBehavior.CloudExpansion::getLastUpdate).reversed();
            }
        }
        return new PapiCommandBehavior.Capabilities(CommandCatalog.Profile.BUKKIT, true, true,
                sender instanceof org.bukkit.entity.Player, enabled, data, sender::hasPermission, cloudOrder);
    }

}
