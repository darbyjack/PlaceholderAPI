package at.helpch.placeholderapi.commands;

import at.helpch.placeholderapi.PlaceholderAPI;
import at.helpch.placeholderapi.PlaceholderAPIPlugin;
import at.helpch.placeholderapi.commands.impl.cloud.CommandECloudExpansionList;
import at.helpch.placeholderapi.commands.impl.local.CommandDump;
import at.helpch.placeholderapi.expansion.PlaceholderExpansion;
import at.helpch.placeholderapi.expansion.cloud.CloudExpansion;
import at.helpch.placeholderapi.expansion.manager.LocalExpansionManager;
import at.helpch.placeholderapi.util.Futures;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.NameMatching;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.common.util.java.ManifestUtil;
import java.awt.Color;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior;

/** Executes shared command decisions against Hytale services and renders their outcomes natively. */
public final class HytaleCommandAdapter {
    private final PlaceholderAPIPlugin plugin;
    private final CommandSender sender;
    private final PapiCommandBehavior.Operations suppliedOperations;
    private final PapiCommandBehavior.CloudTransfer suppliedTransfer;

    public HytaleCommandAdapter(final PlaceholderAPIPlugin plugin, final CommandSender sender) {
        this(plugin, sender, null, null);
    }

    HytaleCommandAdapter(final PlaceholderAPIPlugin plugin, final CommandSender sender,
                         final PapiCommandBehavior.Operations operations,
                         final PapiCommandBehavior.CloudTransfer transfer) {
        this.plugin = plugin;
        this.sender = sender;
        this.suppliedOperations = operations;
        this.suppliedTransfer = transfer;
    }

    public void executeRoot(final String command, final List<String> arguments) {
        if ("ecloud".equalsIgnoreCase(command)) {
            final String child = arguments.isEmpty() ? "" : arguments.getFirst();
            executeECloud(child, arguments.isEmpty() ? List.of() : arguments.subList(1, arguments.size()));
            return;
        }
        final Runnable execute = () -> render(PapiCommandBehavior.execute(command, command, arguments,
                capabilities(), operations(), transfer(), outcome -> render(outcome, false)), false);
        if (isParse(command) && capabilities().parsePolicy() == PapiCommandBehavior.ExecutionPolicy.SENDER_EXECUTOR) {
            final World world = senderWorld();
            if (world != null) world.execute(execute); else execute.run();
        } else execute.run();
    }

    public void executeRootFallbackVersion() {
        render(PapiCommandBehavior.execute("version", "version", List.of(),
                HytaleCommandBehavior.rootFallbackCapabilities(sender), operations(), transfer(),
                outcome -> render(outcome, false)), false);
    }

    public void executeECloud(final String child, final List<String> arguments) {
        final AsyncBatch callbacks = new AsyncBatch();
        final PapiCommandBehavior.Outcome result = PapiCommandBehavior.execute("ecloud", child, arguments,
                capabilities(), operations(), transfer(), callbacks::accept);
        render(result, true);
        if (result.getCode() == PapiCommandBehavior.Code.PENDING) {
            final int expected = "update".equals(result.getCommand()) && result.getData() instanceof List<?> updates
                    ? updates.size() : 1;
            callbacks.expect(expected, "update".equals(result.getCommand()));
        }
    }

    private PapiCommandBehavior.Operations operations() {
        return suppliedOperations == null ? new HytaleOperations() : suppliedOperations;
    }

    private PapiCommandBehavior.Capabilities capabilities() {
        return plugin == null ? HytaleCommandBehavior.capabilities(sender) : HytaleCommandBehavior.capabilities(sender, plugin);
    }

    private PapiCommandBehavior.CloudTransfer transfer() {
        if (suppliedTransfer != null) return suppliedTransfer;
        return plugin == null ? null : HytaleCloudTransfer.create(plugin);
    }

    private void render(final PapiCommandBehavior.Outcome outcome, final boolean cloud) {
        switch (outcome.getCode()) {
            case UNKNOWN_COMMAND -> send(Message.raw("Unknown command ").color(Color.RED)
                    .insert(Message.raw(outcome.getCommand()).color(Color.LIGHT_GRAY)));
            case DENIED -> send(Message.raw("You do not have permission to do this!").color(Color.RED));
            case INVALID_ARGUMENTS -> renderInvalid(outcome, cloud);
            case PLAYER_REQUIRED -> send(Message.raw("You must be a player to use ").color(Color.RED)
                    .insert(Message.raw("me").color(Color.LIGHT_GRAY)).insert(Message.raw(" as a target!").color(Color.RED)));
            case TARGET_NOT_FOUND -> renderMissing(outcome, cloud);
            case VERSION_NOT_FOUND -> renderVersionMissing(outcome, cloud);
            case CLOUD_DISABLED -> send(Message.raw("The eCloud Manager is not enabled! To enable it, set 'cloud_enabled' to true and reload the plugin."));
            case CLOUD_DATA_UNAVAILABLE -> send(Message.raw("There is no available data from the eCloud. Please try running ").color(Color.RED)
                    .insert(Message.raw("/papi ecloud refresh").color(Color.WHITE))
                    .insert(Message.raw(" If this does not resolve the issue, the eCloud may be blocked by your firewall, server host or service provider.\n\nMore information: ").color(Color.RED))
                    .insert(Message.raw("https://placeholderapi.com/ecloud-blocked").color(Color.WHITE).bold(true).italic(true)
                            .link("https://placeholderapi.com/ecloud-blocked")));
            case TRANSFER_UNAVAILABLE -> renderTransferUnavailable(outcome.getCommand());
            case INVALID_PAGE -> send(Message.raw("Page number must be an integer.").color(Color.RED));
            case PAGE_OUT_OF_RANGE -> send(Message.raw("Page number must be in the range [" + outcome.getDetail() + "]").color(Color.RED));
            case NO_UPDATES -> send(Message.raw("No updates available for " + ("all".equalsIgnoreCase(outcome.getDetail())
                    ? "your active expansions." : "this expansion.")).color(Color.RED));
            case NO_PLACEHOLDERS -> send(Message.raw("The expansion specified does not have placeholders listed.").color(Color.RED));
            case HELP -> renderHelp((PapiCommandBehavior.Help) outcome.getData());
            case PENDING -> renderPending(outcome);
            case ASYNC_SUCCESS, ASYNC_FAILURE -> renderAsync(outcome);
            case OK -> renderSuccess(outcome, cloud);
            case RELOAD_BLOCKED -> send(Message.raw("Reload was blocked.").color(Color.RED));
        }
    }

    private void renderSuccess(final PapiCommandBehavior.Outcome outcome, final boolean cloud) {
        if (cloud) {
            switch (outcome.getCommand()) {
                case "status" -> renderCloudStatus((PapiCommandBehavior.CloudStatus) outcome.getData());
                case "list" -> renderCloudPage((PapiCommandBehavior.CloudPage) outcome.getData());
                case "placeholders" -> renderCloudPlaceholders(cast(outcome.getData()));
                case "info" -> renderCloudInfo((PapiCommandBehavior.CloudInfo) outcome.getData());
                case "clear" -> send(Message.raw("The eCloud cache has been cleared!").color(Color.GREEN));
                case "refresh" -> send(Message.raw("The eCloud manager has been refreshed!").color(Color.GREEN));
                default -> { }
            }
            return;
        }
        switch (outcome.getCommand()) {
            case "version" -> {
                final PapiCommandBehavior.PluginInfo info = (PapiCommandBehavior.PluginInfo) outcome.getData();
                final var authors = plugin.getManifest().getAuthors().stream().map(author -> author.getName()).collect(Collectors.joining(", "));
                send(Message.empty().insert(Message.raw("PlaceholderAPI ").color(Color.CYAN).bold(true))
                        .insert(Message.raw("(" + info.getPluginVersion() + ")").color(Color.LIGHT_GRAY))
                        .insert(Message.raw("\nAuthor: ").color(Color.LIGHT_GRAY)).insert(Message.raw(authors).color(Color.WHITE))
                        .insert(Message.raw("\nPAPI Commands: ").color(Color.LIGHT_GRAY))
                        .insert(Message.raw("/papi ").color(Color.CYAN)).insert(Message.raw("help").color(Color.WHITE))
                        .insert(Message.raw("\neCloud Commands: ").color(Color.LIGHT_GRAY))
                        .insert(Message.raw("/papi ").color(Color.CYAN)).insert(Message.raw("ecloud").color(Color.WHITE)));
            }
            case "list" -> renderLocalList(cast(outcome.getData()));
            case "info", "unregister" -> renderLocalInfo((PapiCommandBehavior.Expansion) outcome.getData(), "unregister".equals(outcome.getCommand()));
            case "reload" -> { }
            case "parse", "bcparse", "parserel", "cmdparse" -> { }
            default -> { }
        }
    }

    private void renderHelp(final PapiCommandBehavior.Help help) {
        if (help.isCloudHelp()) {
            Message message = Message.raw("PlaceholderAPI ").color(Color.CYAN).bold(true)
                    .insert(Message.raw("- ").color(Color.GRAY)).insert(Message.raw("eCloud Help Menu ").color(Color.LIGHT_GRAY))
                    .insert(Message.raw("-\n").color(Color.GRAY));
            final List<String[]> entries = List.of(
                    new String[]{"status", "View status of the eCloud"},
                    new String[]{"list <all/{author}/installed> {page}", "List all/author specific available expansions"},
                    new String[]{"info <expansion name> {version}", "View information about a specific expansion available on the eCloud"},
                    new String[]{"placeholders <expansion name>", "View placeholders for an expansion"},
                    new String[]{"download <expansion name> {version}", "Download an expansion from the eCloud"},
                    new String[]{"update <expansion name/all>", "Update a specific/all installed expansions"},
                    new String[]{"refresh", "Fetch the most up to date list of expansions available."},
                    new String[]{"clear", "Clear the expansion cloud cache."});
            for (final String[] entry : entries) message = message.insert(Message.raw("\n/papi ").color(Color.CYAN)
                    .insert(Message.raw("ecloud " + entry[0]).color(Color.WHITE))
                    .insert(Message.raw("\n  " + entry[1]).color(Color.LIGHT_GRAY)));
            send(message);
            return;
        }
        Message message = Message.raw("PlaceholderAPI ").color(Color.CYAN).bold(true)
                .insert(Message.raw("- ").color(Color.GRAY).bold(false)).insert(Message.raw("Help Menu ").color(Color.WHITE).bold(false))
                .insert(Message.raw("- ").color(Color.GRAY).bold(false)).insert(Message.raw("(").color(Color.LIGHT_GRAY).bold(false))
                .insert(Message.raw(help.getPluginVersion()).color(Color.WHITE).bold(false))
                .insert(Message.raw(")\n").color(Color.LIGHT_GRAY).bold(false));
        final List<String[]> entries = List.of(
                new String[]{"bcparse", "<me|--null|player name> <message>", "Parse a message with placeholders and broadcast it"},
                new String[]{"cmdparse", "<me|player> <command with placeholders>", "Parse a message with relational placeholders"},
                new String[]{"dump", null, "Dump all relevant information needed to help debug issues into a paste link."},
                new String[]{"info", "<placeholder name>", "View information for a specific expansion"},
                new String[]{"list", null, "List active expansions"},
                new String[]{"parse", "<me|--null|player name> <message>", "Parse a message with placeholders"},
                new String[]{"parserel", "<player one> <player two> <message>", "Parse a message with relational placeholders"},
                new String[]{"register", "<file name>", "Register an expansion by the name of the file"},
                new String[]{"reload", null, "Reload the config of PAPI"},
                new String[]{"unregister", "<expansion name>", "Unregister an expansion by name"},
                new String[]{"version", null, "View plugin info/version"});
        for (final String[] entry : entries) {
            message = message.insert(Message.raw("\n/papi ").color(Color.CYAN).insert(Message.raw(entry[0]).color(Color.WHITE)));
            if (entry[1] != null) message = message.insert(Message.raw(" " + entry[1]).color(Color.CYAN));
            message = message.insert(Message.raw("\n  " + entry[2]).color(Color.LIGHT_GRAY).bold(false));
        }
        send(message);
    }

    private void renderMissing(final PapiCommandBehavior.Outcome outcome, final boolean cloud) {
        final String command = outcome.getCommand();
        final String target = String.valueOf(outcome.getDetail());
        if (cloud && "list".equals(command)) {
            send(Message.raw("No expansions available to list.").color(Color.RED));
            return;
        }
        if (cloud && "download".equals(command)) {
            send(Message.raw("Failed to find an expansion named: ").color(Color.GREEN).insert(Message.raw(target).color(Color.WHITE)));
            return;
        }
        if (cloud && "update".equals(command)) {
            send(Message.raw("No updates available for this expansion.").color(Color.RED));
            return;
        }
        if (!cloud && isParse(command)) {
            send(Message.raw("Failed to find player: ").color(Color.RED).insert(Message.raw(target).color(Color.WHITE)));
            return;
        }
        if (!cloud && "register".equals(command)) {
            send(Message.raw("The file ").color(Color.RED).insert(Message.raw(target).color(Color.WHITE))
                    .insert(Message.raw(" doesn't exist!").color(Color.RED)));
            return;
        }
        if (!cloud && ("info".equals(command) || "unregister".equals(command))) {
            send(Message.raw("There is no expansion loaded with the identifier: ").color(Color.RED).insert(Message.raw(target).color(Color.WHITE)));
        } else if (cloud && "placeholders".equals(command)) {
            send(Message.raw("There is no expansion with the name: ").color(Color.RED).insert(Message.raw(target).color(Color.WHITE)));
        } else if (cloud && "info".equals(command)) {
            send(Message.raw("There is no expansion with the name: ").color(Color.RED).insert(Message.raw(target).color(Color.WHITE)));
        } else send(Message.raw("No expansion found: " + target).color(Color.RED));
    }

    private void renderVersionMissing(final PapiCommandBehavior.Outcome outcome, final boolean cloud) {
        Message message = Message.raw("Could not find specified version: ").color(Color.RED)
                .insert(Message.raw(String.valueOf(outcome.getDetail())).color(Color.WHITE));
        if (cloud && outcome.getData() instanceof List<?> versions) {
            final List<String> names = versions.stream().map(value -> ((PapiCommandBehavior.CloudVersion) value).getVersion()).toList();
            message = message.insert(Message.raw("\nVersions: ").color(Color.GREEN).insert(Message.raw(names.toString()).color(Color.WHITE)));
        }
        send(message);
    }

    private void renderInvalid(final PapiCommandBehavior.Outcome outcome, final boolean cloud) {
        final String command = outcome.getCommand();
        if (cloud) {
            if ("list".equals(command)) send(Message.raw("You must specify an option. [all, {author}, installed]").color(Color.RED));
            else if ("download".equals(command)) send(Message.raw("You must supply the name of an expansion.").color(Color.RED));
            else if ("update".equals(command)) send(Message.raw("You must define 'all' or the name of an expansion to update.").color(Color.RED));
            else send(Message.raw("You must specify the name of the expansion.").color(Color.RED));
            return;
        }
        if ("info".equals(command)) send(Message.raw("You must specify the name of the expansion.").color(Color.RED));
        else if ("unregister".equals(command)) send(Message.raw("You must specify the name of the expansion.").color(Color.RED));
        else if ("register".equals(command)) send(Message.raw("You must specify the name of an expansion file.").color(Color.RED));
        else if ("parserel".equals(command)) send(Message.raw("You must supply two targets, and a message: ").color(Color.RED)
                .insert(Message.raw("/papi parserel ").color(Color.CYAN))
                .insert(Message.raw("{target one} {target two} ").color(Color.LIGHT_GRAY))
                .insert(Message.raw("{message}").color(Color.GREEN)));
        else if (isParse(command)) send(Message.raw("You must provide a target and a message: ").color(Color.RED)
                .insert(Message.raw("/papi ").color(Color.CYAN)).insert(Message.raw(command).color(Color.CYAN))
                .insert(Message.raw(" {target}").color(Color.LIGHT_GRAY)).insert(Message.raw(" {message}").color(Color.GREEN)));
        else send(Message.raw("Invalid arguments.").color(Color.RED));
    }

    private void renderTransferUnavailable(final String command) {
        if ("download".equals(command) || "update".equals(command)) {
            send(Message.raw("""
                    Expansion downloads have been disabled to meet CurseForge's policy requirements.
                    This limitation is imposed by the platform, not PlaceholderAPI.

                    """).color(Color.RED)
                    .insert(Message.raw("Please download expansions manually from ").color(Color.RED)
                            .insert(Message.raw("ecloud.placeholderapi.com").link("https://ecloud.placeholderapi.com")
                                    .bold(true).italic(true).color(Color.WHITE)))
                    .insert(Message.raw(" or install the full version of PlaceholderAPI from ").color(Color.RED))
                    .insert(Message.raw("placeholderapi.com/downloads").link("https://placeholderapi.com/downloads")
                            .bold(true).italic(true).color(Color.WHITE)));
        }
    }

    private void renderPending(final PapiCommandBehavior.Outcome outcome) {
        if ("update".equals(outcome.getCommand()) && outcome.getData() instanceof List<?> expansions) {
            final String names = expansions.stream().map(item -> ((PapiCommandBehavior.CloudExpansion) item).getName())
                    .collect(Collectors.joining(", ", "[", "]"));
            send(Message.raw("Updating expansions: " + names).color(Color.GREEN));
        }
    }

    private void renderAsync(final PapiCommandBehavior.Outcome outcome) {
        if (outcome.getCode() == PapiCommandBehavior.Code.ASYNC_FAILURE) {
            if ("dump".equals(outcome.getCommand())) {
                if (plugin != null) plugin.getLogger().atWarning().log("failed to post dump details: " + outcome.getDetail());
                send(Message.raw("Failed to post dump details, check console.").color(Color.RED));
            }
            else if ("download".equals(outcome.getCommand()) && "This expansion can't be downloaded.".equals(outcome.getDetail()))
                send(Message.raw(outcome.getDetail()).color(Color.RED));
            else if ("download".equals(outcome.getCommand()) && String.valueOf(outcome.getDetail()).startsWith("The expansion: '"))
                send(Message.raw(String.valueOf(outcome.getDetail())).color(Color.RED));
            else if ("download".equals(outcome.getCommand())) send(Message.raw("Failed to download expansion: ").color(Color.RED)
                    .insert(Message.raw(String.valueOf(outcome.getDetail())).color(Color.WHITE)));
            else if ("update".equals(outcome.getCommand())) send(Message.raw("Failed to update expansions: ").color(Color.RED)
                    .insert(Message.raw(String.valueOf(outcome.getDetail())).color(Color.YELLOW)));
            else if ("register".equals(outcome.getCommand())) send(Message.raw("Failed to register expansion file: ")
                    .color(Color.RED).insert(Message.raw(String.valueOf(outcome.getDetail())).color(Color.WHITE)));
            else send(Message.raw("Command operation failed: " + outcome.getDetail()).color(Color.RED));
            return;
        }
        if (outcome.getData() instanceof PapiCommandBehavior.Expansion expansion) {
            send(Message.raw("Sucessfully registered expansion: ").color(Color.GREEN).insert(Message.raw(expansion.getName()).color(Color.WHITE)));
        } else if ("dump".equals(outcome.getCommand()) && outcome.getData() instanceof String key) {
            final String url = CommandDump.pasteUrl() + key;
            send(Message.raw("Successfully posted dump: ").color(Color.GREEN)
                    .insert(Message.raw(url).color(Color.WHITE).bold(true).italic(true).link(url)));
        } else if (outcome.getData() instanceof PapiCommandBehavior.TransferCompletion completion) {
            final String name = completion.getExpansion().getName();
            final String version = completion.getVersion().getVersion();
            final String file = completion.getTransfer() == null ? "" : completion.getTransfer().getFileName();
            if ("update".equals(outcome.getCommand())) {
                send(Message.raw("Successfully downloaded updates, registering new versions.\nRegistered expansion: "
                        + name + " " + version).color(Color.GREEN));
            } else send(Message.raw("Successfully downloaded expansion " + name + " [" + version + "] to file: " + file
                    + "\nMake sure to type /papi reload to enable your new expansion!").color(Color.GREEN));
        } else send(Message.raw("Command operation completed.").color(Color.GREEN));
    }

    private final class AsyncBatch {
        private final List<PapiCommandBehavior.Outcome> completed = new ArrayList<>();
        private int expected = -1;
        private boolean update;
        void accept(final PapiCommandBehavior.Outcome outcome) {
            final List<PapiCommandBehavior.Outcome> ready;
            synchronized (this) {
                completed.add(outcome);
                ready = takeCompleted();
            }
            renderCompleted(ready);
        }
        void expect(final int expected, final boolean update) {
            final List<PapiCommandBehavior.Outcome> ready;
            synchronized (this) {
                this.expected = expected;
                this.update = update;
                ready = takeCompleted();
            }
            renderCompleted(ready);
        }
        private List<PapiCommandBehavior.Outcome> takeCompleted() {
            if (expected < 0 || completed.size() < expected) return null;
            final List<PapiCommandBehavior.Outcome> result = List.copyOf(completed);
            expected = -1;
            completed.clear();
            return result;
        }
        private void renderCompleted(final List<PapiCommandBehavior.Outcome> result) {
            if (result == null) return;
            if (result.stream().anyMatch(value -> value.getCode() == PapiCommandBehavior.Code.ASYNC_FAILURE)) {
                renderAsync(result.stream().filter(value -> value.getCode() == PapiCommandBehavior.Code.ASYNC_FAILURE).findFirst().orElseThrow());
            } else if (update) {
                renderUpdateCompletions(result);
            } else if (!result.isEmpty()) renderAsync(result.getFirst());
        }
    }

    private void renderUpdateCompletions(final List<PapiCommandBehavior.Outcome> outcomes) {
        Message message = Message.raw("Successfully downloaded updates, registering new versions.\nRegistered expansions:\n")
                .color(Color.LIGHT_GRAY);
        for (int index = 0; index < outcomes.size(); index++) {
            final PapiCommandBehavior.TransferCompletion completion =
                    (PapiCommandBehavior.TransferCompletion) outcomes.get(index).getData();
            message = message.insert(Message.raw("  ").color(Color.LIGHT_GRAY))
                    .insert(Message.raw(completion.getExpansion().getName()).color(Color.GREEN))
                    .insert(Message.raw(" " + completion.getVersion().getVersion()).color(Color.WHITE));
            if (index < outcomes.size() - 1) message = message.insert(Message.raw("\n"));
        }
        send(message);
    }

    private void renderLocalList(final List<PapiCommandBehavior.Expansion> expansions) {
        final List<String> identifiers = expansions.stream().map(PapiCommandBehavior.Expansion::getIdentifier).toList();
        if (identifiers.isEmpty()) { send(Message.raw("There are no placeholder hooks active!").color(Color.RED)); return; }
        Message message = Message.raw("A total of ").color(Color.LIGHT_GRAY)
                .insert(Message.raw(identifiers.size() + " ").color(Color.WHITE))
                .insert(Message.raw("placeholder hook(s) are active: ").color(Color.LIGHT_GRAY));
        for (int i = 0; i < identifiers.size(); i++) {
            if (i > 0) message = message.insert(Message.raw(i % 10 == 0 ? "\n" : ", ").color(Color.LIGHT_GRAY));
            message = message.insert(Message.raw(identifiers.get(i)).color(Color.GREEN));
        }
        send(message);
    }

    private void renderLocalInfo(final PapiCommandBehavior.Expansion expansion, final boolean unregistered) {
        if (expansion == null) return;
        if (unregistered) {
            send(Message.raw("Successfully unregistered expansion: ").color(Color.GREEN).insert(Message.raw(expansion.getName()).color(Color.WHITE)));
            return;
        }
        Message message = Message.empty().insert(Message.raw("Placeholder expansion info for:").color(Color.LIGHT_GRAY))
                .insert(Message.raw(expansion.getName() + "\n").color(Color.WHITE))
                .insert(Message.raw("Status: ").color(Color.LIGHT_GRAY))
                .insert(Message.raw(expansion.isRegistered() ? "Registered" : "Not Registered")
                        .color(expansion.isRegistered() ? Color.GREEN : Color.RED)).insert("\n");
        if (expansion.getAuthor() != null) message = message.insert(Message.raw("Author: ").color(Color.LIGHT_GRAY))
                .insert(Message.raw(expansion.getAuthor() + "\n").color(Color.WHITE));
        if (expansion.getVersion() != null) message = message.insert(Message.raw("Version: ").color(Color.LIGHT_GRAY))
                .insert(Message.raw(expansion.getVersion() + "\n").color(Color.WHITE));
        if (expansion.getRequiredPlugin() != null) message = message.insert(Message.raw("Requires plugin: ").color(Color.LIGHT_GRAY))
                .insert(Message.raw(expansion.getRequiredPlugin() + "\n").color(Color.WHITE));
        if (!expansion.getPlaceholders().isEmpty()) {
            message = message.insert(Message.raw("-- ").color(Color.GRAY)).insert(Message.raw("Placeholders ").color(Color.LIGHT_GRAY))
                    .insert(Message.raw("--\n").color(Color.GRAY));
            for (final String placeholder : expansion.getPlaceholders()) message = message.insert(Message.raw(placeholder + "\n").color(Color.WHITE));
        }
        send(message);
    }

    private void renderCloudStatus(final PapiCommandBehavior.CloudStatus status) {
        Message message = Message.raw("There are ").color(Color.CYAN)
                .insert(Message.raw(String.valueOf(status.getExpansionCount())).color(Color.GREEN))
                .insert(Message.raw(" expansions available on the eCloud.\n").color(Color.CYAN))
                .insert(Message.raw("A total of ").color(Color.LIGHT_GRAY))
                .insert(Message.raw(String.valueOf(status.getAuthorCount())).color(Color.WHITE))
                .insert(Message.raw(" authors have contributed Hytale expansions to the eCloud.\n").color(Color.LIGHT_GRAY));
        if (status.getUpdateCount() > 0) {
            final boolean multiple = status.getUpdateCount() > 1;
            message = message.insert(Message.raw("You have ").color(Color.YELLOW))
                    .insert(Message.raw(String.valueOf(status.getUpdateCount())).color(Color.WHITE))
                    .insert(Message.raw(multiple ? " expansions" : " expansion").color(Color.YELLOW))
                    .insert(Message.raw(" installed that ").color(Color.YELLOW))
                    .insert(Message.raw(multiple ? "have an" : "has an").color(Color.YELLOW))
                    .insert(Message.raw(" update available.").color(Color.YELLOW));
        }
        send(message);
    }

    private void renderCloudPlaceholders(final List<String> placeholders) {
        Message message = Message.raw(" ").color(Color.ORANGE)
                .insert(Message.raw(String.valueOf(placeholders.size())).color(Color.ORANGE))
                .insert(Message.raw(" placeholders: ").color(Color.LIGHT_GRAY));
        for (int index = 0; index < placeholders.size(); index++) {
            message = message.insert(Message.raw(index % 10 == 0 ? "\n" : ", ").color(Color.LIGHT_GRAY))
                    .insert(Message.raw(placeholders.get(index)).color(Color.GREEN));
        }
        send(message);
    }

    private void renderCloudInfo(final PapiCommandBehavior.CloudInfo info) {
        final var expansion = info.getExpansion();
        final var version = info.getVersion();
        Message message = Message.raw("Expansion: ").color(Color.CYAN)
                .insert(Message.raw(expansion.getName()).color(expansion.hasUpdate() ? Color.YELLOW : Color.GREEN))
                .insert(Message.raw("\nAuthor: ").color(Color.CYAN)).insert(Message.raw(expansion.getAuthor()).color(Color.WHITE))
                .insert(Message.raw("\n"));
        if (!info.isRequestedVersion()) {
            message = message.insert(Message.raw("Latest Version: ").color(Color.CYAN)).insert(Message.raw(version.getVersion()).color(Color.WHITE))
                    .insert(Message.raw("\nReleased: ").color(Color.CYAN)).insert(Message.raw(expansion.getUpdatedAgo() + " ago").color(Color.WHITE))
                    .insert(Message.raw("\nVerified: ").color(Color.CYAN)).insert(Message.raw(version.isVerified() ? "YES" : "NO")
                            .color(version.isVerified() ? Color.GREEN : Color.RED).bold(true))
                    .insert(Message.raw("\nRelease Notes: ").color(Color.CYAN)).insert(Message.raw(version.getReleaseNotes()).color(Color.WHITE))
                    .insert(Message.raw("\n"));
        } else {
            message = message.insert(Message.raw("Version: ").color(Color.CYAN)).insert(Message.raw(version.getVersion()).color(Color.WHITE))
                    .insert(Message.raw("\nVerified: ").color(Color.CYAN)).insert(Message.raw(version.isVerified() ? "YES" : "NO")
                            .color(version.isVerified() ? Color.GREEN : Color.RED).bold(true))
                    .insert(Message.raw("\nRelease Notes: ").color(Color.CYAN)).insert(Message.raw(version.getReleaseNotes()).color(Color.WHITE))
                    .insert(Message.raw("\nDownload URL: ").color(Color.CYAN)).insert(Message.raw(version.getUrl()).color(Color.WHITE))
                    .insert(Message.raw("\n"));
        }
        send(message);
    }

    private void renderCloudPage(final PapiCommandBehavior.CloudPage page) {
        final List<CloudExpansion> nativeExpansions = page.getExpansions().stream()
                .map(this::nativeCloud).toList();
        CommandECloudExpansionList.renderSharedPage(sender, page, nativeExpansions);
    }

    private void send(final Message message) { sender.sendMessage(message); }

    private static boolean isParse(final String command) {
        return "parse".equalsIgnoreCase(command) || "bcparse".equalsIgnoreCase(command)
                || "parserel".equalsIgnoreCase(command) || "cmdparse".equalsIgnoreCase(command);
    }

    private World senderWorld() {
        if (sender instanceof Player player) return player.getWorld();
        if (sender instanceof PlayerRef playerRef) {
            final var worldId = playerRef.getWorldUuid();
            return worldId == null ? Universe.get().getDefaultWorld() : Universe.get().getWorld(worldId);
        }
        return Universe.get().getDefaultWorld();
    }

    private CloudExpansion findNativeCloud(final String name) {
        return plugin == null ? null : plugin.cloudExpansionManager().findCloudExpansionByName(name).orElse(null);
    }

    private CloudExpansion nativeCloud(final PapiCommandBehavior.CloudExpansion value) {
        final CloudExpansion existing = findNativeCloud(value.getName());
        if (existing != null) return existing;
        final CloudExpansion expansion = new CloudExpansion();
        expansion.setName(value.getName());
        expansion.setAuthor(value.getAuthor());
        expansion.setLatestVersion(value.getLatestVersion());
        expansion.setHasExpansion(value.isInstalled());
        expansion.setShouldUpdate(value.hasUpdate());
        expansion.setPlaceholders(value.getPlaceholders());
        expansion.setVersions(value.getVersions().stream().map(version -> {
            final CloudExpansion.Version nativeVersion = new CloudExpansion.Version();
            nativeVersion.setVersion(version.getVersion());
            nativeVersion.setReleaseNotes(version.getReleaseNotes());
            nativeVersion.setUrl(version.getUrl());
            nativeVersion.setVerified(version.isVerified());
            return nativeVersion;
        }).toList());
        return expansion;
    }

    @SuppressWarnings("unchecked") private static <T> List<T> cast(final Object value) { return (List<T>) value; }

    private final class HytaleOperations implements PapiCommandBehavior.Operations {
        @Override public PapiCommandBehavior.PluginInfo pluginInfo() {
            return new PapiCommandBehavior.PluginInfo(plugin.getManifest().getVersion().toString(), "Hytale",
                    ManifestUtil.getImplementationVersion(), System.getProperty("java.version"));
        }
        @Override public List<PapiCommandBehavior.Expansion> localExpansions() {
            return PlaceholderAPI.getRegisteredIdentifiers().stream().map(identifier -> {
                final PlaceholderExpansion expansion = plugin.localExpansionManager().findExpansionByIdentifier(identifier).orElse(null);
                return new PapiCommandBehavior.Expansion(identifier, expansion == null ? identifier : expansion.getName(),
                        expansion == null ? null : expansion.getAuthor(), expansion == null ? null : expansion.getVersion(),
                        expansion == null ? null : expansion.getRequiredPlugin(), expansion != null && expansion.isRegistered(),
                        expansion == null ? List.of() : expansion.getPlaceholders());
            }).toList();
        }
        @Override public List<String> expansionFiles() {
            final File folder = plugin.localExpansionManager().getExpansionsFolder();
            final String[] files = folder.list((dir, name) -> new File(dir, name).isFile());
            return files == null ? List.of() : Arrays.asList(files);
        }
        @Override public boolean unregister(final String identifier) {
            return plugin.localExpansionManager().findExpansionByIdentifier(identifier)
                    .map(plugin.localExpansionManager()::unregister).orElse(false);
        }
        @Override public boolean reloadConfiguration(final boolean safetyCheck) { plugin.reloadPlugin(sender); return true; }
        @Override public PapiCommandBehavior.PlayerRef senderPlayer() { return nativePlayer(sender); }
        @Override public PapiCommandBehavior.PlayerRef resolvePlayer(final String name) { return nativePlayer(Universe.get().getPlayerByUsername(name, NameMatching.EXACT)); }
        @Override public List<String> onlinePlayerNames() { return Universe.get().getPlayers().stream().map(PlayerRef::getUsername).toList(); }
        @Override public String parsePlaceholders(final PapiCommandBehavior.PlayerRef player, final String text, final PapiCommandBehavior.ExecutionPolicy policy) {
            return PlaceholderAPI.setPlaceholders(nativeRef(player), text);
        }
        @Override public String parseRelational(final PapiCommandBehavior.PlayerRef first, final PapiCommandBehavior.PlayerRef second,
                                                final String text, final PapiCommandBehavior.ExecutionPolicy policy) {
            return PlaceholderAPI.setRelationalPlaceholders(nativeRef(first), nativeRef(second), text);
        }
        @Override public void sendParsed(final PapiCommandBehavior.ParseMode mode, final String text) {
            if (mode == PapiCommandBehavior.ParseMode.BROADCAST) Universe.get().sendMessage(Message.raw(text));
            else if (mode == PapiCommandBehavior.ParseMode.COMMAND) send(Message.raw("To be implemented"));
            else send(Message.raw(text));
        }
        @Override public void postDump(final String dump, final PapiCommandBehavior.Callback<String> callback) {
            CommandDump.postNativeDump(plugin, callback);
        }
        @Override public void registerFile(final String fileName, final PapiCommandBehavior.ExecutionPolicy policy,
                                           final PapiCommandBehavior.Callback<PapiCommandBehavior.Expansion> callback) {
            final File file = new File(plugin.localExpansionManager().getExpansionsFolder(), fileName);
            Futures.onMainThread(plugin, plugin.localExpansionManager().findExpansionInFile(file), (type, failure) -> {
                if (failure != null || type == null) {
                    callback.complete(null, failure == null
                            ? new IllegalStateException("No expansion class found in file: " + file) : failure);
                    return;
                }
                final var result = plugin.localExpansionManager().register(type);
                if (result.isEmpty()) { callback.complete(null, new IllegalStateException("Expansion could not be registered")); return; }
                final PlaceholderExpansion expansion = result.get();
                callback.complete(new PapiCommandBehavior.Expansion(expansion.getIdentifier(), expansion.getName(),
                        expansion.getAuthor(), expansion.getVersion(), expansion.getRequiredPlugin(), expansion.isRegistered(),
                        expansion.getPlaceholders()), null);
            });
        }
        @Override public void clearCloudCache() { plugin.cloudExpansionManager().clean(); }
        @Override public void refreshCloud() { plugin.cloudExpansionManager().load(); }
        @Override public PapiCommandBehavior.CloudSnapshot cloudSnapshot() {
            final var manager = plugin.cloudExpansionManager();
            final List<PapiCommandBehavior.CloudExpansion> values = manager.getCloudExpansions().values().stream().map(expansion -> {
                final List<PapiCommandBehavior.CloudVersion> versions = expansion.getVersions() == null ? List.of()
                        : expansion.getVersions().stream().map(version -> new PapiCommandBehavior.CloudVersion(version.getVersion(),
                        version.getReleaseNotes(), version.getUrl(), version.isVerified())).toList();
                return new PapiCommandBehavior.CloudExpansion(expansion.getName(), expansion.getAuthor(), expansion.getLatestVersion(),
                        expansion.getTimeSinceLastUpdate(), expansion.hasExpansion(), expansion.shouldUpdate(),
                        expansion.getPlaceholders() == null ? List.of() : expansion.getPlaceholders(), versions);
            }).toList();
            return new PapiCommandBehavior.CloudSnapshot(values, manager.getCloudExpansionAuthors());
        }
        @Override public void broadcast(final String text) { Universe.get().sendMessage(Message.raw(text)); }
        @Override public void dispatch(final String command) { send(Message.raw("To be implemented")); }
    }

    private static PapiCommandBehavior.PlayerRef nativePlayer(final Object ref) {
        if (ref instanceof PlayerRef player) return new HytalePlayer(player);
        if (ref instanceof Player player) {
            final var entityRef = player.getReference();
            if (entityRef == null || !entityRef.isValid()) return null;
            final PlayerRef playerRef = entityRef.getStore().getComponent(entityRef, PlayerRef.getComponentType());
            return playerRef == null ? null : new HytalePlayer(playerRef);
        }
        return null;
    }
    private static PlayerRef nativeRef(final PapiCommandBehavior.PlayerRef player) {
        return player instanceof HytalePlayer hytale ? hytale.player : null;
    }
    private record HytalePlayer(PlayerRef player) implements PapiCommandBehavior.PlayerRef {
        @Override public String getName() { return player.getUsername(); }
        @Override public boolean isOnline() { return true; }
    }

}
