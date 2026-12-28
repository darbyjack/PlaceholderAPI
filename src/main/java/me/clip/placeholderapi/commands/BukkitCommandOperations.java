package me.clip.placeholderapi.commands;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;
import java.util.logging.Level;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.common.io.CharStreams;
import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.clip.placeholderapi.expansion.cloud.CloudExpansion;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior;
import me.clip.placeholderapi.util.ExpansionSafetyCheck;
import me.clip.placeholderapi.util.Futures;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Bukkit services exposed to the platform neutral command behavior. */
public final class BukkitCommandOperations implements PapiCommandBehavior.Operations {
    private static final String PASTE_URL = "https://paste.helpch.at/";
    private static final Gson GSON = new Gson();
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG)
            .withLocale(Locale.US).withZone(ZoneId.of("UTC"));
    private final PlaceholderAPIPlugin plugin;
    private final CommandSender sender;
    private final Map<String, PlaceholderExpansion> localByIdentifier = new HashMap<>();
    private final Map<String, CloudExpansion> cloudByName = new HashMap<>();

    public BukkitCommandOperations(final PlaceholderAPIPlugin plugin, final CommandSender sender) {
        this.plugin = plugin;
        this.sender = sender;
    }

    @Override public PapiCommandBehavior.PluginInfo pluginInfo() {
        return new PapiCommandBehavior.PluginInfo(plugin.getDescription().getVersion(), "Bukkit",
                Bukkit.getVersion(), System.getProperty("java.version"));
    }

    @Override public List<PapiCommandBehavior.Expansion> localExpansions() {
        final List<PapiCommandBehavior.Expansion> values = new ArrayList<>();
        localByIdentifier.clear();
        for (final PlaceholderExpansion expansion : plugin.getLocalExpansionManager().getExpansions()) {
            localByIdentifier.put(expansion.getIdentifier().toLowerCase(Locale.ROOT), expansion);
            values.add(local(expansion));
        }
        return values;
    }

    @Override public List<String> expansionFiles() {
        final File[] files = plugin.getLocalExpansionManager().getExpansionsFolder()
                .listFiles((directory, name) -> name.endsWith(".jar"));
        if (files == null) return Collections.emptyList();
        final List<String> names = new ArrayList<>();
        for (final File file : files) names.add(file.getName());
        return names;
    }

    @Override public boolean unregister(final String identifier) {
        final PlaceholderExpansion expansion = localByIdentifier.get(identifier.toLowerCase(Locale.ROOT));
        return expansion != null && plugin.getLocalExpansionManager().unregister(expansion);
    }

    @Override public boolean reloadConfiguration(final boolean safetyCheck) {
        if (safetyCheck && new ExpansionSafetyCheck(plugin).runChecks()) return false;
        plugin.reloadConf(sender);
        return true;
    }

    @Override public PapiCommandBehavior.PlayerRef senderPlayer() {
        return sender instanceof Player ? ref((Player) sender) : null;
    }

    @Override public PapiCommandBehavior.PlayerRef resolvePlayer(final String name) {
        Player player = Bukkit.getPlayerExact(name);
        if (player != null) return ref(player);
        final OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
        return offline.hasPlayedBefore() ? ref(offline) : null;
    }

    @Override public List<String> onlinePlayerNames() {
        final List<String> names = new ArrayList<>();
        for (final Player player : Bukkit.getOnlinePlayers()) names.add(player.getName());
        return names;
    }

    @Override public String parsePlaceholders(final PapiCommandBehavior.PlayerRef target, final String message,
                                               final PapiCommandBehavior.ExecutionPolicy policy) {
        final OfflinePlayer player = target == null ? null : ((BukkitPlayerRef) target).player;
        return PlaceholderAPI.setPlaceholders(player, message);
    }

    @Override public String parseRelational(final PapiCommandBehavior.PlayerRef first,
                                             final PapiCommandBehavior.PlayerRef second, final String message,
                                             final PapiCommandBehavior.ExecutionPolicy policy) {
        return PlaceholderAPI.setRelationalPlaceholders(Bukkit.getPlayerExact(first.getName()),
                Bukkit.getPlayerExact(second.getName()), message);
    }

    @Override public void sendParsed(final PapiCommandBehavior.ParseMode mode, final String text) {
        sender.sendMessage(text);
    }

    @Override public void postDump(final String dump, final PapiCommandBehavior.Callback<String> callback) {
        final String nativeDump = makeNativeDump();
        CompletableFuture.supplyAsync(() -> {
            try {
                final HttpURLConnection connection = (HttpURLConnection) new URL(PASTE_URL + "documents").openConnection();
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
                connection.setDoOutput(true);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(nativeDump.getBytes(StandardCharsets.UTF_8));
                }
                try (InputStream input = connection.getInputStream()) {
                    return GSON.fromJson(CharStreams.toString(new InputStreamReader(input, StandardCharsets.UTF_8)),
                            JsonObject.class).get("key").getAsString();
                }
            } catch (final Exception exception) {
                throw new CompletionException(exception);
            }
        }).whenComplete((key, failure) -> callback.complete(key, unwrap(failure)));
    }

    private String makeNativeDump() {
        final StringBuilder builder = new StringBuilder();
        builder.append("Generated: ").append(DATE_FORMAT.format(Instant.now())).append("\n\n")
                .append("PlaceholderAPI: ").append(plugin.getDescription().getVersion()).append("\n\n")
                .append("Expansions Registered:\n");
        final List<PlaceholderExpansion> expansions = plugin.getLocalExpansionManager().getExpansions().stream()
                .sorted(Comparator.comparing(PlaceholderExpansion::getIdentifier)
                        .thenComparing(PlaceholderExpansion::getAuthor)).collect(Collectors.toList());
        int size = expansions.stream().map(expansion -> expansion.getIdentifier().length()).max(Integer::compareTo).orElse(0);
        for (final PlaceholderExpansion expansion : expansions) {
            builder.append("  ").append(String.format("%-" + size + "s", expansion.getIdentifier()))
                    .append(" [Author: ").append(expansion.getAuthor()).append(", Version: ")
                    .append(expansion.getVersion()).append("]\n");
        }
        builder.append("\nExpansions Directory:\n");
        final String[] jars = plugin.getLocalExpansionManager().getExpansionsFolder()
                .list((directory, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (jars == null) builder.append("  ¨[Warning]: Could not load jar files from expansions folder.");
        else for (final String jar : jars) builder.append("  ").append(jar).append('\n');
        builder.append("\nServer Info: ").append(plugin.getServer().getBukkitVersion()).append('/')
                .append(plugin.getServer().getVersion()).append('\n')
                .append("Java Version: ").append(System.getProperty("java.version")).append("\n\n")
                .append("Plugin Info:\n");
        final List<Plugin> plugins = Arrays.stream(plugin.getServer().getPluginManager().getPlugins())
                .sorted(Comparator.comparing(Plugin::getName)).collect(Collectors.toList());
        size = plugins.stream().map(other -> other.getName().length()).max(Integer::compareTo).orElse(0);
        for (final Plugin other : plugins) {
            builder.append("  ").append(String.format("%-" + size + "s", other.getName()))
                    .append(" [Authors: [").append(String.join(", ", other.getDescription().getAuthors()))
                    .append("], Version: ").append(other.getDescription().getVersion()).append("]\n");
        }
        return builder.toString();
    }

    @Override public void registerFile(final String fileName, final PapiCommandBehavior.ExecutionPolicy policy,
                                       final PapiCommandBehavior.Callback<PapiCommandBehavior.Expansion> callback) {
        final File folder = plugin.getLocalExpansionManager().getExpansionsFolder();
        final File file = new File(folder, fileName);
        if (!file.exists() || !folder.equals(file.getParentFile())) {
            callback.complete(null, new IllegalArgumentException("Expansion file does not exist"));
            return;
        }
        Futures.onMainThread(plugin, plugin.getLocalExpansionManager().findExpansionInFile(file), (clazz, failure) -> {
            if (failure != null) {
                plugin.getLogger().log(Level.WARNING, "failed to find expansion in file: " + file, failure);
                callback.complete(null, failure);
                return;
            }
            if (clazz == null) { callback.complete(null, new IllegalStateException("no-expansion-class")); return; }
            final PlaceholderExpansion expansion = plugin.getLocalExpansionManager().register(clazz).orElse(null);
            callback.complete(expansion == null ? null : local(expansion), expansion == null
                    ? new IllegalStateException("register-expansion-failed") : null);
        });
    }

    @Override public void clearCloudCache() { plugin.getCloudExpansionManager().clean(); }
    @Override public void refreshCloud() { plugin.getCloudExpansionManager().load(); }

    @Override public PapiCommandBehavior.CloudSnapshot cloudSnapshot() {
        final List<PapiCommandBehavior.CloudExpansion> values = new ArrayList<>();
        final List<PlaceholderExpansion> local = new ArrayList<>(plugin.getLocalExpansionManager().getExpansions());
        cloudByName.clear();
        for (final CloudExpansion expansion : plugin.getCloudExpansionManager().getCloudExpansions().values()) {
            cloudByName.put(expansion.getName().toLowerCase(Locale.ROOT).replace(' ', '_'), expansion);
            final List<PapiCommandBehavior.CloudVersion> versions = new ArrayList<>();
            for (final CloudExpansion.Version version : expansion.getVersions()) {
                versions.add(new PapiCommandBehavior.CloudVersion(version.getVersion(), version.getReleaseNotes(),
                        version.getUrl(), version.isVerified()));
            }
            String currentVersion = "Unknown";
            for (final PlaceholderExpansion candidate : local) {
                if (candidate.getName().equalsIgnoreCase(expansion.getName())) {
                    currentVersion = candidate.getVersion();
                    break;
                }
            }
            values.add(new PapiCommandBehavior.CloudExpansion(expansion.getName(), expansion.getAuthor(),
                    expansion.getLatestVersion(), expansion.getTimeSinceLastUpdate(), expansion.getLastUpdate(),
                    expansion.getDescription(), currentVersion, expansion.hasExpansion(),
                    expansion.shouldUpdate(), expansion.getPlaceholders(), versions));
        }
        return new PapiCommandBehavior.CloudSnapshot(values, plugin.getCloudExpansionManager().getCloudExpansionAuthors());
    }

    @Override public void broadcast(final String text) { Bukkit.broadcastMessage(text); }
    @Override public void dispatch(final String command) { Bukkit.dispatchCommand(sender, command); }

    public PapiCommandBehavior.CloudTransfer cloudTransfer() {
        return new PapiCommandBehavior.CloudTransfer() {
            @Override public void download(final PapiCommandBehavior.CloudExpansion expansion,
                                           final PapiCommandBehavior.CloudVersion version,
                                           final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) {
                transfer(expansion, version, callback, false);
            }
            @Override public void update(final PapiCommandBehavior.CloudExpansion expansion,
                                         final PapiCommandBehavior.CloudVersion version,
                                         final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) {
                transfer(expansion, version, callback, true);
            }
        };
    }

    private void transfer(final PapiCommandBehavior.CloudExpansion expansion,
                          final PapiCommandBehavior.CloudVersion version,
                          final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback,
                          final boolean update) {
        final CloudExpansion nativeExpansion = cloudByName.get(expansion.getName().toLowerCase(Locale.ROOT).replace(' ', '_'));
        if (nativeExpansion == null) { callback.complete(null, new IllegalArgumentException("Expansion not found")); return; }
        final CloudExpansion.Version nativeVersion = nativeExpansion.getVersion(version.getVersion());
        if (nativeVersion == null) { callback.complete(null, new IllegalArgumentException("Version not found")); return; }
        plugin.getCloudExpansionManager().downloadExpansion(nativeExpansion, nativeVersion).whenComplete((file, failure) -> {
            if (failure != null) {
                if (update) plugin.getScheduler().runTask(() -> callback.complete(null, failure));
                else callback.complete(null, failure);
                return;
            }
            if (!update) {
                plugin.getCloudExpansionManager().load();
                callback.complete(new PapiCommandBehavior.TransferResult(file.getName()), null);
                return;
            }
            Futures.onMainThread(plugin, plugin.getLocalExpansionManager().findExpansionInFile(file), (clazz, discoverFailure) -> {
                if (discoverFailure != null) { callback.complete(null, discoverFailure); return; }
                if (clazz == null) { callback.complete(new PapiCommandBehavior.TransferResult(""), null); return; }
                final PlaceholderExpansion registered = plugin.getLocalExpansionManager().register(clazz).orElse(null);
                callback.complete(new PapiCommandBehavior.TransferResult(registered == null ? "" : file.getName()), null);
            });
        });
    }

    private static PapiCommandBehavior.Expansion local(final PlaceholderExpansion expansion) {
        return new PapiCommandBehavior.Expansion(expansion.getIdentifier(), expansion.getName(), expansion.getAuthor(),
                expansion.getVersion(), expansion.getRequiredPlugin(), expansion.isRegistered(), expansion.getPlaceholders());
    }

    private static BukkitPlayerRef ref(final OfflinePlayer player) { return new BukkitPlayerRef(player); }
    private static Throwable unwrap(final Throwable failure) {
        return failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
    }
    private static final class BukkitPlayerRef implements PapiCommandBehavior.PlayerRef {
        private final OfflinePlayer player;
        private BukkitPlayerRef(final OfflinePlayer player) { this.player = player; }
        @Override public String getName() { return player.getName(); }
        @Override public boolean isOnline() { return player.isOnline(); }
    }
}
