package me.clip.placeholderapi.velocity;

import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.command.CommandSource;
import me.clip.placeholderapi.internal.command.CommandCatalog;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior;
import net.kyori.adventure.text.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class PlaceholderVelocityCommand implements SimpleCommand {
    private final ProxyServer proxy;
    private final VelocityPlaceholderAPI api;
    private final String pluginVersion;

    PlaceholderVelocityCommand(final ProxyServer proxy, final VelocityPlaceholderAPI api) {
        this(proxy, api, "unknown");
    }

    PlaceholderVelocityCommand(final ProxyServer proxy, final VelocityPlaceholderAPI api, final String pluginVersion) {
        this.proxy = proxy;
        this.api = api;
        this.pluginVersion = pluginVersion;
    }

    @Override
    public void execute(final Invocation invocation) {
        final CommandSource source = invocation.source();
        final List<String> args = new ArrayList<>();
        Collections.addAll(args, invocation.arguments());
        final String command = args.isEmpty() ? "help" : args.remove(0).toLowerCase(java.util.Locale.ROOT);
        final VelocityOperations operations = new VelocityOperations(proxy, api, source, pluginVersion);
        final PapiCommandBehavior.Capabilities capabilities = capabilities(source);
        final PapiCommandBehavior.Outcome outcome = PapiCommandBehavior.execute(command, command, args,
                capabilities, operations, null, null);
        render(source, command, outcome);
    }

    @Override
    public List<String> suggest(final Invocation invocation) {
        final List<String> arguments = new ArrayList<>();
        Collections.addAll(arguments, invocation.arguments());
        final VelocityOperations operations = new VelocityOperations(proxy, api, invocation.source(), pluginVersion);
        final PapiCommandBehavior.Capabilities capabilities = capabilities(invocation.source());
        final List<String> values;
        if (arguments.size() <= 1) {
            values = PapiCommandBehavior.complete("root", "root", arguments, capabilities, operations).stream()
                    .filter(label -> List.of("help", "info", "list", "parse", "bcparse", "cmdparse",
                            "parserel", "unregister", "version").contains(label))
                    .distinct().toList();
        } else {
            final String command = arguments.get(0).toLowerCase(java.util.Locale.ROOT);
            values = PapiCommandBehavior.complete(command, command, arguments.subList(1, arguments.size()),
                    capabilities, operations);
        }
        return values;
    }

    @Override
    public boolean hasPermission(final Invocation invocation) {
        return true;
    }

    private static PapiCommandBehavior.Capabilities capabilities(final CommandSource source) {
        return new PapiCommandBehavior.Capabilities(CommandCatalog.Profile.VELOCITY, true, false,
                source instanceof Player, false, false, source::hasPermission, null);
    }

    private static void render(final CommandSource source, final String command,
                               final PapiCommandBehavior.Outcome outcome) {
        switch (outcome.getCode()) {
            case DENIED -> source.sendMessage(Component.text("You do not have permission to do this!"));
            case UNKNOWN_COMMAND -> source.sendMessage(Component.text("Unknown command " + outcome.getCommand()));
            case INVALID_ARGUMENTS -> source.sendMessage(Component.text("Usage: /papi " + outcome.getDetail()));
            case PLAYER_REQUIRED -> source.sendMessage(Component.text("You must be a player to use me as a target!"));
            case TARGET_NOT_FOUND -> source.sendMessage(Component.text("No matching expansion or player: " + outcome.getDetail()));
            case CLOUD_DISABLED -> source.sendMessage(Component.text("The eCloud Manager is not available on Velocity."));
            case CLOUD_DATA_UNAVAILABLE, TRANSFER_UNAVAILABLE -> source.sendMessage(Component.text("eCloud operations are unavailable on Velocity."));
            case HELP -> source.sendMessage(Component.text("PlaceholderAPI commands: /papi parse, /papi bcparse, /papi cmdparse, /papi parserel, /papi list, /papi info, /papi unregister, /papi version"));
            case OK -> renderSuccess(source, command, outcome);
            case PENDING -> source.sendMessage(Component.text("This operation is unavailable on Velocity."));
            case ASYNC_FAILURE -> source.sendMessage(Component.text("This operation is unavailable on Velocity."));
            case ASYNC_SUCCESS -> source.sendMessage(Component.text("Operation completed."));
            default -> source.sendMessage(Component.text(outcome.getCode().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ')));
        }
    }

    private static void renderSuccess(final CommandSource source, final String command,
                                      final PapiCommandBehavior.Outcome outcome) {
        if ("version".equals(command)) {
            final PapiCommandBehavior.PluginInfo info = (PapiCommandBehavior.PluginInfo) outcome.getData();
            source.sendMessage(Component.text("PlaceholderAPI " + info.getPluginVersion() + " (Velocity)"));
        } else if ("list".equals(command)) {
            @SuppressWarnings("unchecked") final List<PapiCommandBehavior.Expansion> expansions =
                    (List<PapiCommandBehavior.Expansion>) outcome.getData();
            final String names = expansions.stream().map(PapiCommandBehavior.Expansion::getIdentifier)
                    .sorted(String.CASE_INSENSITIVE_ORDER).collect(java.util.stream.Collectors.joining(", "));
            source.sendMessage(Component.text(expansions.size() + " expansion(s): " + names));
        } else if ("info".equals(command)) {
            final PapiCommandBehavior.Expansion expansion = (PapiCommandBehavior.Expansion) outcome.getData();
            source.sendMessage(Component.text(expansion.getName() + " by " + expansion.getAuthor()
                    + " (" + expansion.getVersion() + ")"));
        } else if ("unregister".equals(command)) {
            final PapiCommandBehavior.Expansion expansion = (PapiCommandBehavior.Expansion) outcome.getData();
            source.sendMessage(Component.text("Unregistered expansion " + expansion.getName()));
        }
    }

    private static final class VelocityOperations implements PapiCommandBehavior.Operations {
        private final ProxyServer proxy;
        private final VelocityPlaceholderAPI api;
        private final CommandSource source;
        private final String pluginVersion;

        private VelocityOperations(final ProxyServer proxy, final VelocityPlaceholderAPI api,
                                   final CommandSource source, final String pluginVersion) {
            this.proxy = proxy;
            this.api = api;
            this.source = source;
            this.pluginVersion = pluginVersion;
        }

        @Override public PapiCommandBehavior.PluginInfo pluginInfo() {
            return new PapiCommandBehavior.PluginInfo(pluginVersion, "Velocity", proxy.getVersion().getVersion(),
                    System.getProperty("java.version"));
        }
        @Override public List<PapiCommandBehavior.Expansion> localExpansions() {
            final List<PapiCommandBehavior.Expansion> result = new ArrayList<>();
            for (final VelocityPlaceholderExpansion expansion : api.getExpansions()) {
                result.add(new PapiCommandBehavior.Expansion(expansion.getIdentifier(), expansion.getName(),
                        expansion.getAuthor(), expansion.getVersion(), null, true, Collections.emptyList()));
            }
            return result;
        }
        @Override public List<String> expansionFiles() { return Collections.emptyList(); }
        @Override public boolean unregister(final String identifier) {
            final VelocityPlaceholderExpansion expansion = api.getExpansion(identifier);
            return expansion != null && api.unregister(expansion);
        }
        @Override public boolean reloadConfiguration(final boolean safetyCheck) { return false; }
        @Override public PapiCommandBehavior.PlayerRef senderPlayer() {
            return source instanceof Player ? new VelocityPlayer((Player) source) : null;
        }
        @Override public PapiCommandBehavior.PlayerRef resolvePlayer(final String name) {
            return proxy.getPlayer(name).map(VelocityPlayer::new).orElse(null);
        }
        @Override public List<String> onlinePlayerNames() {
            final List<String> names = new ArrayList<>();
            for (final Player player : proxy.getAllPlayers()) names.add(player.getUsername());
            return names;
        }
        @Override public String parsePlaceholders(final PapiCommandBehavior.PlayerRef target, final String message,
                                                   final PapiCommandBehavior.ExecutionPolicy policy) {
            return api.setPlaceholders(target == null ? null : ((VelocityPlayer) target).player, message);
        }
        @Override public String parseRelational(final PapiCommandBehavior.PlayerRef first,
                                                 final PapiCommandBehavior.PlayerRef second, final String message,
                                                 final PapiCommandBehavior.ExecutionPolicy policy) {
            return api.setRelationalPlaceholders(((VelocityPlayer) first).player, ((VelocityPlayer) second).player, message);
        }
        @Override public void sendParsed(final PapiCommandBehavior.ParseMode mode, final String text) {
            source.sendMessage(Component.text(text));
        }
        @Override public void postDump(final String dump, final PapiCommandBehavior.Callback<String> callback) {
            callback.complete(null, new UnsupportedOperationException("dump upload is unavailable on Velocity"));
        }
        @Override public void registerFile(final String fileName, final PapiCommandBehavior.ExecutionPolicy policy,
                                           final PapiCommandBehavior.Callback<PapiCommandBehavior.Expansion> callback) {
            callback.complete(null, new UnsupportedOperationException("jar expansion loading is unavailable on Velocity"));
        }
        @Override public void clearCloudCache() { }
        @Override public void refreshCloud() { }
        @Override public PapiCommandBehavior.CloudSnapshot cloudSnapshot() {
            return new PapiCommandBehavior.CloudSnapshot(Collections.emptyList(), Collections.emptySet());
        }
        @Override public void broadcast(final String text) {
            proxy.getConsoleCommandSource().sendMessage(Component.text(text));
            for (final Player player : proxy.getAllPlayers()) player.sendMessage(Component.text(text));
        }
        @Override public void dispatch(final String command) { proxy.getCommandManager().executeAsync(source, command); }
    }

    private static final class VelocityPlayer implements PapiCommandBehavior.PlayerRef {
        private final Player player;
        private VelocityPlayer(final Player player) { this.player = player; }
        @Override public String getName() { return player.getUsername(); }
        @Override public boolean isOnline() { return player.isActive(); }
    }
}
