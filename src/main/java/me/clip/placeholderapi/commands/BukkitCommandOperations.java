package me.clip.placeholderapi.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.io.File;
import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Bukkit services exposed to the platform neutral command behavior. */
public final class BukkitCommandOperations implements PapiCommandBehavior.Operations {
    private final PlaceholderAPIPlugin plugin;
    private final CommandSender sender;
    public BukkitCommandOperations(final PlaceholderAPIPlugin plugin, final CommandSender sender) {
        this.plugin = plugin; this.sender = sender;
    }
    @Override public PapiCommandBehavior.PluginInfo pluginInfo() { return new PapiCommandBehavior.PluginInfo(plugin.getDescription().getVersion(), "Bukkit", Bukkit.getVersion(), System.getProperty("java.version")); }
    @Override public List<PapiCommandBehavior.Expansion> localExpansions() {
        final List<PapiCommandBehavior.Expansion> values = new ArrayList<>();
        for (final PlaceholderExpansion e : plugin.getLocalExpansionManager().getExpansions()) values.add(new PapiCommandBehavior.Expansion(e.getIdentifier(), e.getName(), e.getAuthor(), e.getVersion(), e.getRequiredPlugin(), e.isRegistered(), e.getPlaceholders()));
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
    @Override public boolean unregister(final String id) { return plugin.getLocalExpansionManager().getExpansions().stream().anyMatch(e -> e.getIdentifier().equalsIgnoreCase(id)); }
    @Override public boolean reloadConfiguration(final boolean safetyCheck) { return false; }
    @Override public PapiCommandBehavior.PlayerRef senderPlayer() { return sender instanceof Player ? ref((Player) sender) : null; }
    @Override public PapiCommandBehavior.PlayerRef resolvePlayer(final String name) { final Player p = Bukkit.getPlayerExact(name); return p == null ? null : ref(p); }
    @Override public List<String> onlinePlayerNames() { final List<String> names = new ArrayList<>(); for (final Player p : Bukkit.getOnlinePlayers()) names.add(p.getName()); return names; }
    @Override public String parsePlaceholders(final PapiCommandBehavior.PlayerRef player, final String message, final PapiCommandBehavior.ExecutionPolicy policy) { return PlaceholderAPI.setPlaceholders(player == null ? null : Bukkit.getPlayerExact(player.getName()), message); }
    @Override public String parseRelational(final PapiCommandBehavior.PlayerRef first, final PapiCommandBehavior.PlayerRef second, final String message, final PapiCommandBehavior.ExecutionPolicy policy) { return PlaceholderAPI.setRelationalPlaceholders(Bukkit.getPlayerExact(first.getName()), Bukkit.getPlayerExact(second.getName()), message); }
    @Override public void sendParsed(final PapiCommandBehavior.ParseMode mode, final String text) { sender.sendMessage(text); }
    @Override public void postDump(final String dump, final PapiCommandBehavior.Callback<String> callback) { callback.complete(null, new UnsupportedOperationException()); }
    @Override public void registerFile(final String file, final PapiCommandBehavior.ExecutionPolicy policy, final PapiCommandBehavior.Callback<PapiCommandBehavior.Expansion> callback) { callback.complete(null, new UnsupportedOperationException()); }
    @Override public void clearCloudCache() { }
    @Override public void refreshCloud() { }
    @Override public PapiCommandBehavior.CloudSnapshot cloudSnapshot() {
        final List<PapiCommandBehavior.CloudExpansion> values = new ArrayList<>();
        for (final me.clip.placeholderapi.expansion.cloud.CloudExpansion e : plugin.getCloudExpansionManager().getCloudExpansions().values()) {
            final List<PapiCommandBehavior.CloudVersion> versions = new ArrayList<>();
            for (final me.clip.placeholderapi.expansion.cloud.CloudExpansion.Version v : e.getVersions()) versions.add(new PapiCommandBehavior.CloudVersion(v.getVersion(), v.getReleaseNotes(), v.getUrl(), v.isVerified()));
            values.add(new PapiCommandBehavior.CloudExpansion(e.getName(), e.getAuthor(), e.getLatestVersion(), e.getTimeSinceLastUpdate(), e.hasExpansion(), e.shouldUpdate(), e.getPlaceholders(), versions));
        }
        return new PapiCommandBehavior.CloudSnapshot(values, plugin.getCloudExpansionManager().getCloudExpansionAuthors());
    }
    @Override public void broadcast(final String text) { Bukkit.broadcastMessage(text); }
    @Override public void dispatch(final String command) { Bukkit.dispatchCommand(sender, command); }
    private static PapiCommandBehavior.PlayerRef ref(final Player player) { return new PapiCommandBehavior.PlayerRef() { public String getName() { return player.getName(); } public boolean isOnline() { return player.isOnline(); } }; }
}
