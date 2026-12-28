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

package me.clip.placeholderapi.internal.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/** Platform-neutral command decisions over typed plugin and expansion data. */
public final class PapiCommandBehavior {
    private static final int PAGE_SIZE = 10;

    public enum Code { OK, PENDING, HELP, UNKNOWN_COMMAND, DENIED, INVALID_ARGUMENTS, PLAYER_REQUIRED,
        TARGET_NOT_FOUND, VERSION_NOT_FOUND, RELOAD_BLOCKED, NO_UPDATES, CLOUD_DISABLED,
        NO_PLACEHOLDERS, CLOUD_DATA_UNAVAILABLE, TRANSFER_UNAVAILABLE, INVALID_PAGE, PAGE_OUT_OF_RANGE,
        ASYNC_SUCCESS, ASYNC_FAILURE }
    public enum ParseMode { MESSAGE, BROADCAST, COMMAND, RELATIONAL }
    public enum ExecutionPolicy { CALLER_THREAD, SENDER_EXECUTOR, ASYNC_THEN_MAIN_THREAD }
    public interface Callback<T> { void complete(T value, Throwable failure); }
    public interface OutcomeCallback { void complete(Outcome outcome); }

    /** Platform-specific capabilities and policy inputs. */
    public static final class Capabilities {
        private final CommandCatalog.Profile profile;
        private final boolean completion;
        private final boolean transfer;
        private final boolean senderIsPlayer;
        private final boolean cloudEnabled;
        private final boolean cloudHasData;
        private final Predicate<String> hasPermission;
        private final Comparator<CloudExpansion> cloudOrder;

        public Capabilities(final CommandCatalog.Profile profile, final boolean completion, final boolean transfer,
                            final boolean senderIsPlayer, final boolean cloudEnabled, final boolean cloudHasData,
                            final Predicate<String> hasPermission, final Comparator<CloudExpansion> cloudOrder) {
            if (profile == null || hasPermission == null) throw new NullPointerException("profile and permission check required");
            this.profile = profile; this.completion = completion; this.transfer = transfer;
            this.senderIsPlayer = senderIsPlayer; this.cloudEnabled = cloudEnabled; this.cloudHasData = cloudHasData;
            this.hasPermission = hasPermission;
            this.cloudOrder = cloudOrder == null ? Comparator.comparing(CloudExpansion::getName, String.CASE_INSENSITIVE_ORDER)
                    : cloudOrder;
        }
        public CommandCatalog.Profile getProfile() { return profile; }
        public boolean isCompletionAvailable() { return completion; }
        public boolean isTransferAvailable() { return transfer; }
        public boolean isSenderPlayer() { return senderIsPlayer; }
        public boolean isCloudEnabled() { return cloudEnabled; }
        public boolean hasCloudData() { return cloudHasData; }
        public boolean allowed(final CommandCatalog catalog, final String label) {
            final CommandCatalog.Command definition = catalog.find(label);
            return definition != null && definition.isAllowed(profile, hasPermission);
        }
        public ExecutionPolicy parsePolicy() {
            return profile == CommandCatalog.Profile.HYTALE ? ExecutionPolicy.SENDER_EXECUTOR : ExecutionPolicy.CALLER_THREAD;
        }
        public ExecutionPolicy registerPolicy() { return ExecutionPolicy.ASYNC_THEN_MAIN_THREAD; }
        public boolean reloadSafetyCheck() { return profile == CommandCatalog.Profile.BUKKIT; }
        Comparator<CloudExpansion> cloudOrder() { return cloudOrder; }
    }

    /** Immutable local expansion record. */
    public static final class Expansion {
        private final String identifier, name, author, version, requiredPlugin;
        private final boolean registered;
        private final List<String> placeholders;
        public Expansion(final String identifier, final String name, final String author, final String version,
                         final String requiredPlugin, final boolean registered, final List<String> placeholders) {
            this.identifier = identifier; this.name = name; this.author = author; this.version = version;
            this.requiredPlugin = requiredPlugin; this.registered = registered;
            this.placeholders = immutable(placeholders);
        }
        public String getIdentifier() { return identifier; }
        public String getName() { return name; }
        public String getAuthor() { return author; }
        public String getVersion() { return version; }
        public String getRequiredPlugin() { return requiredPlugin; }
        public boolean isRegistered() { return registered; }
        public List<String> getPlaceholders() { return placeholders; }
    }

    /** Immutable version metadata exposed by the cloud data port. */
    public static final class CloudVersion {
        private final String version, releaseNotes, url;
        private final boolean verified;
        public CloudVersion(final String version, final String releaseNotes, final String url, final boolean verified) {
            this.version = version; this.releaseNotes = releaseNotes; this.url = url; this.verified = verified;
        }
        public String getVersion() { return version; }
        public String getReleaseNotes() { return releaseNotes; }
        public String getUrl() { return url; }
        public boolean isVerified() { return verified; }
    }

    /** Immutable eCloud expansion record. */
    public static final class CloudExpansion {
        private final String name, author, latestVersion, updatedAgo, description, currentVersion;
        private final long lastUpdate;
        private final boolean installed, updateAvailable;
        private final List<String> placeholders;
        private final List<CloudVersion> versions;
        public CloudExpansion(final String name, final String author, final String latestVersion,
                              final String updatedAgo, final boolean installed, final boolean updateAvailable,
                              final List<String> placeholders, final List<CloudVersion> versions) {
            this(name, author, latestVersion, updatedAgo, 0L, installed, updateAvailable, placeholders, versions);
        }
        public CloudExpansion(final String name, final String author, final String latestVersion,
                              final String updatedAgo, final long lastUpdate, final boolean installed,
                              final boolean updateAvailable, final List<String> placeholders,
                              final List<CloudVersion> versions) {
            this(name, author, latestVersion, updatedAgo, lastUpdate, null, null, installed,
                    updateAvailable, placeholders, versions);
        }
        public CloudExpansion(final String name, final String author, final String latestVersion,
                              final String updatedAgo, final long lastUpdate, final String description,
                              final String currentVersion, final boolean installed, final boolean updateAvailable,
                              final List<String> placeholders, final List<CloudVersion> versions) {
            this.name = name; this.author = author; this.latestVersion = latestVersion; this.updatedAgo = updatedAgo;
            this.description = description; this.currentVersion = currentVersion;
            this.lastUpdate = lastUpdate;
            this.installed = installed; this.updateAvailable = updateAvailable;
            this.placeholders = immutable(placeholders); this.versions = immutable(versions);
        }
        public String getName() { return name; }
        public String getAuthor() { return author; }
        public String getLatestVersion() { return latestVersion; }
        public String getUpdatedAgo() { return updatedAgo; }
        public long getLastUpdate() { return lastUpdate; }
        public String getDescription() { return description; }
        public String getCurrentVersion() { return currentVersion; }
        public boolean isInstalled() { return installed; }
        public boolean hasUpdate() { return updateAvailable; }
        public List<String> getPlaceholders() { return placeholders; }
        public List<CloudVersion> getVersions() { return versions; }
        public CloudVersion findVersion(final String requested) {
            if (requested == null) return null;
            for (final CloudVersion version : versions) if (requested.equalsIgnoreCase(version.version)) return version;
            return null;
        }
    }

    public static final class PluginInfo {
        private final String pluginVersion, platform, serverVersion, javaVersion;
        public PluginInfo(final String pluginVersion, final String platform, final String serverVersion,
                          final String javaVersion) {
            this.pluginVersion = pluginVersion; this.platform = platform;
            this.serverVersion = serverVersion; this.javaVersion = javaVersion;
        }
        public String getPluginVersion() { return pluginVersion; }
        public String getPlatform() { return platform; }
        public String getServerVersion() { return serverVersion; }
        public String getJavaVersion() { return javaVersion; }
    }

    public static final class CloudSnapshot {
        private final List<CloudExpansion> expansions;
        private final Set<String> authors;
        public CloudSnapshot(final List<CloudExpansion> expansions, final Set<String> authors) {
            this.expansions = immutable(expansions);
            this.authors = Collections.unmodifiableSet(new LinkedHashSet<>(authors));
        }
        public List<CloudExpansion> getExpansions() { return expansions; }
        public Set<String> getAuthors() { return authors; }
    }

    /** Neutral list result; platform adapters choose table, component, or plain-text rendering. */
    public static final class CloudPage {
        private final String target;
        private final int page, pageCount, firstIndex;
        private final boolean installedOnly, fullListing;
        private final List<CloudExpansion> expansions;
        private CloudPage(final String target, final int page, final int pageCount, final int firstIndex,
                          final boolean installedOnly, final boolean fullListing,
                          final List<CloudExpansion> expansions) {
            this.target = target; this.page = page; this.pageCount = pageCount; this.firstIndex = firstIndex;
            this.installedOnly = installedOnly; this.fullListing = fullListing; this.expansions = expansions;
        }
        public String getTarget() { return target; }
        public int getPage() { return page; }
        public int getPageCount() { return pageCount; }
        public int getFirstIndex() { return firstIndex; }
        public boolean isInstalledOnly() { return installedOnly; }
        public boolean isFullListing() { return fullListing; }
        public List<CloudExpansion> getExpansions() { return expansions; }
    }

    public static final class CloudStatus {
        private final int expansionCount, authorCount, updateCount;
        private CloudStatus(final int expansionCount, final int authorCount, final int updateCount) {
            this.expansionCount = expansionCount; this.authorCount = authorCount; this.updateCount = updateCount;
        }
        public int getExpansionCount() { return expansionCount; }
        public int getAuthorCount() { return authorCount; }
        public int getUpdateCount() { return updateCount; }
    }

    public static final class Help {
        private final String pluginVersion;
        private final boolean cloud;
        private final List<HelpEntry> entries;
        private Help(final String pluginVersion, final boolean cloud, final List<HelpEntry> entries) {
            this.pluginVersion = pluginVersion; this.cloud = cloud; this.entries = immutable(entries);
        }
        public String getPluginVersion() { return pluginVersion; }
        public boolean isCloudHelp() { return cloud; }
        public List<HelpEntry> getEntries() { return entries; }
    }

    public static final class HelpEntry {
        private final String syntax, description;
        private HelpEntry(final String syntax, final String description) { this.syntax = syntax; this.description = description; }
        public String getSyntax() { return syntax; }
        public String getDescription() { return description; }
    }

    public static final class ParseResult {
        private final ParseMode mode;
        private final List<PlayerRef> targets;
        private final String text;
        private ParseResult(final ParseMode mode, final List<PlayerRef> targets, final String text) {
            this.mode = mode; this.targets = Collections.unmodifiableList(new ArrayList<>(targets)); this.text = text;
        }
        public ParseMode getMode() { return mode; }
        public List<PlayerRef> getTargets() { return targets; }
        public String getText() { return text; }
    }

    public static final class Outcome {
        private final Code code;
        private final String command, detail;
        private final Object data;
        private Outcome(final Code code, final String command, final String detail, final Object data) {
            this.code = code; this.command = command; this.detail = detail; this.data = data;
        }
        public Code getCode() { return code; }
        public String getCommand() { return command; }
        public String getDetail() { return detail; }
        public Object getData() { return data; }
        public boolean succeeded() { return code == Code.OK || code == Code.HELP || code == Code.PENDING; }
    }

    /** Low-level service/data port. It contains no command routing or message formatting methods. */
    public interface Operations {
        PluginInfo pluginInfo();
        List<Expansion> localExpansions();
        List<String> expansionFiles();
        boolean unregister(String identifier);
        boolean reloadConfiguration(boolean safetyCheck);
        PlayerRef senderPlayer();
        PlayerRef resolvePlayer(String name);
        List<String> onlinePlayerNames();
        String parsePlaceholders(PlayerRef targetOrNull, String message, ExecutionPolicy policy);
        String parseRelational(PlayerRef first, PlayerRef second, String message, ExecutionPolicy policy);
        void sendParsed(ParseMode mode, String text);
        void postDump(String dump, Callback<String> callback);
        void registerFile(String fileName, ExecutionPolicy policy, Callback<Expansion> callback);
        void clearCloudCache();
        void refreshCloud();
        CloudSnapshot cloudSnapshot();
        void broadcast(String text);
        void dispatch(String command);
    }

    /** CF does not provide this port. Full variants use it for the actual async transfer calls. */
    public interface CloudTransfer {
        void download(CloudExpansion expansion, CloudVersion version, Callback<TransferResult> callback);
        void update(CloudExpansion expansion, CloudVersion version, Callback<TransferResult> callback);
    }

    public interface PlayerRef { String getName(); boolean isOnline(); }
    public static final class TransferResult {
        private final String fileName;
        public TransferResult(final String fileName) { this.fileName = fileName; }
        public String getFileName() { return fileName; }
    }

    private PapiCommandBehavior() { }

    public static Outcome execute(final String commandOrEcloud, final String alias, final List<String> arguments,
                                  final Capabilities capabilities, final Operations operations,
                                  final CloudTransfer transfer, final OutcomeCallback callback) {
        final String command = normalize(commandOrEcloud);
        final String usedAlias = normalize(alias == null ? command : alias);
        final List<String> args = arguments == null ? Collections.<String>emptyList() : arguments;
        if (capabilities == null || operations == null) throw new NullPointerException("capabilities and operations");
        if ("ecloud".equals(command)) {
            final Outcome validation = validateCloud(usedAlias, capabilities);
            if (validation != null) return validation;
            return executeCloud(usedAlias, args, capabilities, operations, transfer, callback);
        }
        if (!localCommand(command)) return result(Code.UNKNOWN_COMMAND, command, null, null);
        if (!capabilities.allowed(PlaceholderCommandCatalogs.root(), usedAlias)) return result(Code.DENIED, command, null, null);
        return executeLocal(command, usedAlias, args, capabilities, operations, callback);
    }

    /** Shared eCloud routing and availability checks for adapters with native command renderers. */
    public static Outcome validateCloud(final String child, final Capabilities capabilities) {
        if (capabilities == null) throw new NullPointerException("capabilities");
        final String normalizedChild = normalize(child);
        if (!capabilities.allowed(PlaceholderCommandCatalogs.root(), "ecloud"))
            return result(Code.DENIED, "ecloud", null, null);
        if (!normalizedChild.isEmpty() && PlaceholderCommandCatalogs.ecloud().find(normalizedChild) == null)
            return result(Code.UNKNOWN_COMMAND, "ecloud " + normalizedChild, null, null);
        if (!normalizedChild.isEmpty() && !capabilities.allowed(PlaceholderCommandCatalogs.ecloud(), normalizedChild))
            return result(Code.DENIED, "ecloud " + normalizedChild, null, null);
        if (normalizedChild.isEmpty()) return result(Code.HELP, "ecloud", null, cloudHelp());
        if (!capabilities.isCloudEnabled()) return result(Code.CLOUD_DISABLED, normalizedChild, null, null);
        if (!"refresh".equals(normalizedChild) && !capabilities.hasCloudData())
            return result(Code.CLOUD_DATA_UNAVAILABLE, normalizedChild, null, null);
        return null;
    }

    private static Outcome executeLocal(final String command, final String alias, final List<String> args,
                                        final Capabilities cap, final Operations ops, final OutcomeCallback callback) {
        if ("help".equals(command)) return result(Code.HELP, command, null, rootHelp(ops.pluginInfo()));
        if ("version".equals(command)) return result(Code.OK, command, null, ops.pluginInfo());
        if ("list".equals(command)) {
            final List<Expansion> values = new ArrayList<>(ops.localExpansions());
            values.sort(Comparator.comparing(Expansion::getIdentifier, String.CASE_INSENSITIVE_ORDER));
            return result(Code.OK, command, null, immutable(values));
        }
        if ("dump".equals(command)) {
            ops.postDump(makeDump(ops.pluginInfo(), ops.localExpansions(), ops.expansionFiles()), callbackFor(callback, "dump"));
            return result(Code.PENDING, command, null, null);
        }
        if ("info".equals(command)) {
            final String name = required(args, 0);
            if (name == null) return invalid(command, "info <expansion>");
            final Expansion expansion = findLocal(ops.localExpansions(), name);
            return expansion == null ? result(Code.TARGET_NOT_FOUND, command, name, null)
                    : result(Code.OK, command, null, expansion);
        }
        if ("unregister".equals(command)) {
            final String name = required(args, 0);
            if (name == null) return invalid(command, "unregister <expansion>");
            final Expansion expansion = findLocalByNameOrIdentifier(ops.localExpansions(), name);
            if (expansion == null) return result(Code.TARGET_NOT_FOUND, command, name, null);
            return ops.unregister(expansion.getIdentifier()) ? result(Code.OK, command, null, expansion)
                    : result(Code.TARGET_NOT_FOUND, command, name, null);
        }
        if ("register".equals(command)) {
            final String file = required(args, 0);
            if (file == null) return invalid(command, "register <file>");
            if (!ops.expansionFiles().contains(file)) return result(Code.TARGET_NOT_FOUND, command, file, null);
            ops.registerFile(file, cap.registerPolicy(), callbackFor(callback, command));
            return result(Code.PENDING, command, null, file);
        }
        if ("reload".equals(command)) return ops.reloadConfiguration(cap.reloadSafetyCheck())
                ? result(Code.OK, command, null, null) : result(Code.RELOAD_BLOCKED, command, null, null);
        return parse(command, alias, args, cap, ops);
    }

    private static Outcome parse(final String command, final String alias, final List<String> args,
                                 final Capabilities cap, final Operations ops) {
        final boolean relational = "parserel".equals(alias);
        final int targets = relational ? 2 : 1;
        if (args.size() < targets + 1) return invalid(command, relational
                ? "parserel <player> <player> <message>" : alias + " <me|--null|player> <message>");
        final List<PlayerRef> resolved = new ArrayList<>();
        for (int i = 0; i < targets; i++) {
            final String name = args.get(i);
            if (!relational && "--null".equalsIgnoreCase(name)) {
                resolved.add(null);
                continue;
            }
            final PlayerRef player;
            if ("me".equalsIgnoreCase(name)) {
                if (!cap.isSenderPlayer()) return result(Code.PLAYER_REQUIRED, command, name, null);
                player = ops.senderPlayer();
                if (player == null) return result(Code.PLAYER_REQUIRED, command, name, null);
            } else player = ops.resolvePlayer(name);
            if (player == null || (relational && !player.isOnline())) return result(Code.TARGET_NOT_FOUND, command, name, null);
            resolved.add(player);
        }
        final String message = join(args, targets);
        final String rendered;
        if (relational) rendered = ops.parseRelational(resolved.get(0), resolved.get(1), message, cap.parsePolicy());
        else rendered = ops.parsePlaceholders("--null".equalsIgnoreCase(args.get(0)) ? null : resolved.get(0),
                message, cap.parsePolicy());
        final ParseMode mode = relational ? ParseMode.RELATIONAL : "bcparse".equals(alias) ? ParseMode.BROADCAST
                : "cmdparse".equals(alias) ? ParseMode.COMMAND : ParseMode.MESSAGE;
        if (mode == ParseMode.BROADCAST) ops.broadcast(rendered);
        else if (mode == ParseMode.COMMAND) ops.dispatch(rendered);
        else ops.sendParsed(mode, rendered);
        return result(Code.OK, command, null, new ParseResult(mode, resolved, rendered));
    }

    private static Outcome executeCloud(final String child, final List<String> args, final Capabilities cap,
                                        final Operations ops, final CloudTransfer transfer,
                                        final OutcomeCallback callback) {
        if (child.isEmpty()) return result(Code.HELP, "ecloud", null, cloudHelp());
        if ("clear".equals(child)) { ops.clearCloudCache(); return result(Code.OK, child, null, null); }
        if ("refresh".equals(child)) { ops.refreshCloud(); return result(Code.OK, child, null, null); }
        final CloudSnapshot snapshot = ops.cloudSnapshot();
        if ("status".equals(child)) {
            int updates = 0;
            for (final CloudExpansion expansion : snapshot.getExpansions()) if (expansion.isInstalled() && expansion.hasUpdate()) updates++;
            return result(Code.OK, child, null, new CloudStatus(snapshot.getExpansions().size(), snapshot.getAuthors().size(), updates));
        }
        if ("info".equals(child)) {
            final String name = required(args, 0);
            if (name == null) return invalid(child, "ecloud info <expansion> [version]");
            final CloudExpansion expansion = findCloud(snapshot.getExpansions(), name);
            if (expansion == null) return result(Code.TARGET_NOT_FOUND, child, name, null);
            final String requested = optional(args, 1);
            final CloudVersion version = requested == null ? expansion.findVersion(expansion.getLatestVersion())
                    : expansion.findVersion(requested);
            if (version == null) return result(Code.VERSION_NOT_FOUND, child, requested == null
                    ? expansion.getLatestVersion() : requested, expansion.getVersions());
            return result(Code.OK, child, null, new CloudInfo(expansion, version, requested != null));
        }
        if ("placeholders".equals(child)) {
            final String name = required(args, 0);
            if (name == null) return invalid(child, "ecloud placeholders <expansion>");
            final CloudExpansion expansion = findCloud(snapshot.getExpansions(), name);
            if (expansion == null) return result(Code.TARGET_NOT_FOUND, child, name, null);
            final List<String> values = new ArrayList<>(expansion.getPlaceholders());
            Collections.sort(values);
            return values.isEmpty() ? result(Code.NO_PLACEHOLDERS, child, name, null)
                    : result(Code.OK, child, null, immutable(values));
        }
        if ("list".equals(child)) return cloudList(args, cap, snapshot);
        if ("download".equals(child)) return download(args, cap, snapshot, transfer, callback);
        if ("update".equals(child)) return update(args, cap, snapshot, transfer, callback);
        return result(Code.UNKNOWN_COMMAND, "ecloud " + child, null, null);
    }

    private static Outcome cloudList(final List<String> args, final Capabilities cap, final CloudSnapshot snapshot) {
        final String target = required(args, 0);
        if (target == null) return invalid("list", "ecloud list <all|installed|author> [page]");
        final boolean installedOnly = "installed".equalsIgnoreCase(target);
        final List<CloudExpansion> values = new ArrayList<>();
        for (final CloudExpansion expansion : snapshot.getExpansions()) {
            if (installedOnly && !expansion.isInstalled()) continue;
            if (!installedOnly && !"all".equalsIgnoreCase(target) && !equalsIgnoreCase(expansion.getAuthor(), target)) continue;
            values.add(expansion);
        }
        values.sort(cap.cloudOrder());
        if (values.isEmpty()) return result(Code.TARGET_NOT_FOUND, "list", target, null);
        final boolean full = !cap.isSenderPlayer() && args.size() < 2;
        int page = 1;
        if (args.size() > 1) {
            try { page = Integer.parseInt(args.get(1)); }
            catch (final NumberFormatException ignored) { return result(Code.INVALID_PAGE, "list", args.get(1), null); }
            final int count = (values.size() + PAGE_SIZE - 1) / PAGE_SIZE;
            if (page < 1) return result(Code.INVALID_PAGE, "list", args.get(1), null);
            if (page > count) return result(Code.PAGE_OUT_OF_RANGE, "list", "1.." + count, null);
        }
        final int count = (values.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        final List<CloudExpansion> selected = full ? values : CommandWorkflows.page(values, page - 1, PAGE_SIZE);
        return result(Code.OK, "list", null, new CloudPage(target, page, count, full ? 1 : (page - 1) * PAGE_SIZE + 1,
                installedOnly, full, immutable(selected)));
    }

    private static Outcome download(final List<String> args, final Capabilities cap, final CloudSnapshot snapshot,
                                    final CloudTransfer transfer, final OutcomeCallback callback) {
        if (!cap.isTransferAvailable() || transfer == null) return result(Code.TRANSFER_UNAVAILABLE, "download", null, null);
        final String name = required(args, 0);
        if (name == null) return invalid("download", "ecloud download <expansion> [version]");
        final CloudExpansion expansion = findCloud(snapshot.getExpansions(), name);
        if (expansion == null) return result(Code.TARGET_NOT_FOUND, "download", name, null);
        final String requested = optional(args, 1);
        final CloudVersion version = requested == null ? expansion.findVersion(expansion.getLatestVersion())
                : expansion.findVersion(requested);
        if (version == null) return result(Code.VERSION_NOT_FOUND, "download", requested, expansion.getVersions());
        transfer.download(expansion, version, transferCallback(callback, "download", expansion, version));
        return result(Code.PENDING, "download", null, new CloudInfo(expansion, version, requested != null));
    }

    private static Outcome update(final List<String> args, final Capabilities cap, final CloudSnapshot snapshot,
                                  final CloudTransfer transfer, final OutcomeCallback callback) {
        if (!cap.isTransferAvailable() || transfer == null) return result(Code.TRANSFER_UNAVAILABLE, "update", null, null);
        final String target = required(args, 0);
        if (target == null) return invalid("update", "ecloud update <expansion|all>");
        final List<CloudExpansion> selected = new ArrayList<>();
        if ("all".equalsIgnoreCase(target)) {
            for (final CloudExpansion expansion : snapshot.getExpansions()) if (expansion.isInstalled() && expansion.hasUpdate()) selected.add(expansion);
        } else {
            final CloudExpansion expansion = findCloud(snapshot.getExpansions(), target);
            if (expansion == null) return result(Code.TARGET_NOT_FOUND, "update", target, null);
            if (expansion.isInstalled() && expansion.hasUpdate()) selected.add(expansion);
        }
        if (selected.isEmpty()) return result(Code.NO_UPDATES, "update", target, null);
        for (final CloudExpansion expansion : selected) {
            final CloudVersion version = expansion.findVersion(expansion.getLatestVersion());
            if (version == null) return result(Code.VERSION_NOT_FOUND, "update", expansion.getLatestVersion(), expansion.getVersions());
        }
        for (final CloudExpansion expansion : selected) {
            final CloudVersion version = expansion.findVersion(expansion.getLatestVersion());
            transfer.update(expansion, version, transferCallback(callback, "update", expansion, version));
        }
        return result(Code.PENDING, "update", null, immutable(selected));
    }

    /** Completion uses the same lookup data and decisions as execution. */
    public static List<String> complete(final String commandOrEcloud, final String alias, final List<String> arguments,
                                        final Capabilities cap, final Operations ops) {
        if (!cap.isCompletionAvailable()) return Collections.emptyList();
        final String command = normalize(commandOrEcloud), child = normalize(alias == null ? command : alias);
        final List<String> args = arguments == null ? Collections.<String>emptyList() : arguments;
        if (command.isEmpty() || "root".equals(command)) {
            return PlaceholderCommandCatalogs.root().suggestions(cap.getProfile(), last(args), cap.hasPermission);
        }
        if ("ecloud".equals(command)) {
            if (!cap.allowed(PlaceholderCommandCatalogs.root(), "ecloud")) return Collections.emptyList();
            if (child.isEmpty()) return PlaceholderCommandCatalogs.ecloud().suggestions(cap.getProfile(), last(args), cap.hasPermission);
            if (!cap.allowed(PlaceholderCommandCatalogs.ecloud(), child)) return Collections.emptyList();
            final CloudSnapshot snapshot = ops.cloudSnapshot();
            if ("info".equals(child) || "download".equals(child) || "placeholders".equals(child)) {
                if ("download".equals(child) && !cap.isTransferAvailable()) return Collections.emptyList();
                if (args.size() > 1) {
                    if (!"info".equals(child) && !"download".equals(child)) return Collections.emptyList();
                    final CloudExpansion expansion = findCloud(snapshot.getExpansions(), args.get(0));
                    return expansion == null ? Collections.<String>emptyList() : filter(versionNames(expansion), last(args));
                }
                return filter(cloudNames(snapshot.getExpansions()), last(args));
            }
            if ("list".equals(child)) {
                if (args.size() <= 1) {
                    final List<String> options = new ArrayList<>(Arrays.asList("all", "installed"));
                    options.addAll(snapshot.getAuthors());
                    return filter(options, last(args));
                }
                final List<CloudExpansion> values = selectCloud(snapshot, args.get(0));
                return filter(pageNumbers(values.size()), last(args));
            }
            if ("update".equals(child)) {
                if (!cap.isTransferAvailable() || args.size() > 1) return Collections.emptyList();
                final List<String> targets = new ArrayList<>();
                for (final CloudExpansion expansion : snapshot.getExpansions())
                    if (expansion.isInstalled() && expansion.hasUpdate()) targets.add(expansion.getName());
                if (!targets.isEmpty()) targets.add("all");
                return filter(targets, last(args));
            }
            return Collections.emptyList();
        }
        if ("info".equals(command) || "unregister".equals(command)) {
            if (!cap.allowed(PlaceholderCommandCatalogs.root(), child) || args.size() > 1) return Collections.emptyList();
            final List<String> identifiers = new ArrayList<>();
            for (final Expansion expansion : ops.localExpansions()) identifiers.add(expansion.getIdentifier());
            return filter(identifiers, last(args));
        }
        if ("register".equals(command)) {
            if (!cap.allowed(PlaceholderCommandCatalogs.root(), child) || args.size() > 1) return Collections.emptyList();
            return filter(ops.expansionFiles(), last(args));
        }
        if (isParse(command)) return parseCompletion(command, child, args, cap, ops);
        return Collections.emptyList();
    }

    private static List<String> parseCompletion(final String command, final String alias, final List<String> args,
                                                final Capabilities cap, final Operations ops) {
        if (!cap.allowed(PlaceholderCommandCatalogs.root(), command)) return Collections.emptyList();
        final boolean relational = "parserel".equals(alias);
        final int targets = relational ? 2 : 1;
        if (relational && args.size() <= targets || !relational && args.size() <= 1) {
            final List<String> names = new ArrayList<>(ops.onlinePlayerNames());
            if (!relational && cap.isSenderPlayer()) names.add("me");
            if (!relational) names.add("--null");
            return filter(names, last(args));
        }
        if (relational) return Collections.emptyList();
        final String token = last(args);
        if (token == null || !token.startsWith("%") || token.endsWith("%")) return Collections.emptyList();
        final int separator = token.indexOf('_');
        if (separator < 0) return Collections.emptyList();
        final String identifier = token.substring(1, separator);
        final Expansion expansion = findLocal(ops.localExpansions(), identifier);
        if (expansion == null) return Collections.emptyList();
        final Set<String> placeholders = new LinkedHashSet<>(expansion.getPlaceholders());
        final CloudExpansion cloud = findCloud(ops.cloudSnapshot().getExpansions(), expansion.getName());
        if (cloud != null) placeholders.addAll(cloud.getPlaceholders());
        return filter(new ArrayList<>(placeholders), token);
    }

    private static <T> Callback<T> callbackFor(final OutcomeCallback callback, final String command) {
        return (value, failure) -> {
            if (callback == null) return;
            callback.complete(failure == null && value != null ? result(Code.ASYNC_SUCCESS, command, null, value)
                    : result(Code.ASYNC_FAILURE, command, failure == null ? null : failure.getMessage(), null));
        };
    }
    private static Callback<TransferResult> transferCallback(final OutcomeCallback callback, final String command,
                                                              final CloudExpansion expansion, final CloudVersion version) {
        return (value, failure) -> {
            if (callback == null) return;
            if (failure == null && value != null) {
                callback.complete(result(Code.ASYNC_SUCCESS, command, null,
                        new TransferCompletion(expansion, version, value)));
            } else {
                callback.complete(result(Code.ASYNC_FAILURE, command,
                        failure == null ? "Transfer completed without a file" : failure.getMessage(), expansion));
            }
        };
    }

    public static final class CloudInfo {
        private final CloudExpansion expansion;
        private final CloudVersion version;
        private final boolean requestedVersion;
        private CloudInfo(final CloudExpansion expansion, final CloudVersion version, final boolean requestedVersion) {
            this.expansion = expansion; this.version = version; this.requestedVersion = requestedVersion;
        }
        public CloudExpansion getExpansion() { return expansion; }
        public CloudVersion getVersion() { return version; }
        public boolean isRequestedVersion() { return requestedVersion; }
    }
    public static final class TransferCompletion {
        private final CloudExpansion expansion; private final CloudVersion version; private final TransferResult transfer;
        private TransferCompletion(final CloudExpansion expansion, final CloudVersion version, final TransferResult transfer) {
            this.expansion = expansion; this.version = version; this.transfer = transfer;
        }
        public CloudExpansion getExpansion() { return expansion; }
        public CloudVersion getVersion() { return version; }
        public TransferResult getTransfer() { return transfer; }
    }

    private static Help rootHelp(final PluginInfo info) {
        return new Help(info.pluginVersion, false, Arrays.asList(
                new HelpEntry("help", "Show command help"), new HelpEntry("info <expansion>", "Show expansion details"),
                new HelpEntry("list", "List active expansions"), new HelpEntry("dump", "Create a diagnostic dump"),
                new HelpEntry("parse <target> <message>", "Parse placeholders"), new HelpEntry("register <file>", "Register an expansion"),
                new HelpEntry("unregister <expansion>", "Unregister an expansion"), new HelpEntry("reload", "Reload configuration"),
                new HelpEntry("version", "Show plugin version"), new HelpEntry("ecloud", "Manage cloud expansions")));
    }
    private static Help cloudHelp() {
        return new Help(null, true, Arrays.asList(new HelpEntry("status", "Show eCloud status"),
                new HelpEntry("list <all|author|installed> [page]", "List cloud expansions"),
                new HelpEntry("info <expansion> [version]", "Show cloud expansion details"),
                new HelpEntry("placeholders <expansion>", "List cloud placeholders"),
                new HelpEntry("download <expansion> [version]", "Download an expansion"),
                new HelpEntry("update <expansion|all>", "Update installed expansions"),
                new HelpEntry("refresh", "Refresh cloud metadata"), new HelpEntry("clear", "Clear cloud cache")));
    }
    private static String makeDump(final PluginInfo plugin, final List<Expansion> expansions, final List<String> files) {
        final StringBuilder out = new StringBuilder("PlaceholderAPI: ").append(plugin.pluginVersion).append('\n')
                .append("Platform: ").append(plugin.platform).append('\n').append("Server: ").append(plugin.serverVersion)
                .append('\n').append("Java: ").append(plugin.javaVersion).append('\n').append("Expansions:\n");
        for (final Expansion expansion : expansions) out.append("  ").append(expansion.identifier).append(" [")
                .append(expansion.author).append(", ").append(expansion.version).append("]\n");
        out.append("Expansion files:\n");
        for (final String file : files) out.append("  ").append(file).append('\n');
        return out.toString();
    }
    private static List<CloudExpansion> selectCloud(final CloudSnapshot snapshot, final String target) {
        final List<CloudExpansion> values = new ArrayList<>();
        for (final CloudExpansion expansion : snapshot.expansions)
            if ("all".equalsIgnoreCase(target) || ("installed".equalsIgnoreCase(target) && expansion.installed)
                    || equalsIgnoreCase(expansion.author, target)) values.add(expansion);
        return values;
    }
    private static List<String> pageNumbers(final int size) {
        final List<String> pages = new ArrayList<>();
        for (int i = 1; i <= (size + PAGE_SIZE - 1) / PAGE_SIZE; i++) pages.add(String.valueOf(i));
        return pages;
    }
    private static List<String> cloudNames(final List<CloudExpansion> expansions) {
        final List<String> names = new ArrayList<>(); for (final CloudExpansion value : expansions) names.add(value.name.replace(' ', '_'));
        return names;
    }
    private static List<String> versionNames(final CloudExpansion expansion) {
        final List<String> names = new ArrayList<>(); for (final CloudVersion version : expansion.versions) names.add(version.version);
        return names;
    }
    private static Expansion findLocal(final List<Expansion> values, final String identifier) {
        for (final Expansion expansion : values) if (expansion.identifier.equalsIgnoreCase(identifier)) return expansion;
        return null;
    }
    private static Expansion findLocalByNameOrIdentifier(final List<Expansion> values, final String name) {
        for (final Expansion expansion : values) {
            if (expansion.identifier.equalsIgnoreCase(name) || expansion.name.equalsIgnoreCase(name)) return expansion;
        }
        return null;
    }
    private static CloudExpansion findCloud(final List<CloudExpansion> values, final String name) {
        for (final CloudExpansion expansion : values) if (expansion.name.equalsIgnoreCase(name.replace('_', ' '))) return expansion;
        return null;
    }
    private static boolean isParse(final String command) {
        return "parse".equals(command) || "bcparse".equals(command) || "cmdparse".equals(command) || "parserel".equals(command);
    }
    private static String required(final List<String> values, final int index) {
        return index >= values.size() || values.get(index) == null || values.get(index).trim().isEmpty() ? null : values.get(index);
    }
    private static String optional(final List<String> values, final int index) { return index < values.size() ? values.get(index) : null; }
    private static String last(final List<String> values) { return values.isEmpty() ? null : values.get(values.size() - 1); }
    private static String join(final List<String> values, final int start) {
        final StringBuilder out = new StringBuilder();
        for (int i = start; i < values.size(); i++) { if (i > start) out.append(' '); out.append(values.get(i)); }
        return out.toString();
    }
    private static String normalize(final String value) { return value == null ? "" : value.toLowerCase(Locale.ROOT); }
    private static boolean equalsIgnoreCase(final String left, final String right) {
        return left != null && right != null && left.equalsIgnoreCase(right);
    }
    private static List<String> filter(final List<String> values, final String prefix) {
        return CommandWorkflows.suggestions(values, prefix);
    }
    private static boolean localCommand(final String value) {
        return Arrays.asList("help", "info", "list", "dump", "parse", "bcparse", "cmdparse", "parserel",
                "register", "unregister", "reload", "version").contains(value);
    }
    private static Outcome invalid(final String command, final String usage) { return result(Code.INVALID_ARGUMENTS, command, usage, null); }
    private static Outcome result(final Code code, final String command, final String detail, final Object data) {
        return new Outcome(code, command, detail, data);
    }
    private static <T> List<T> immutable(final List<T> values) {
        return values == null ? Collections.<T>emptyList() : Collections.unmodifiableList(new ArrayList<>(values));
    }
}
