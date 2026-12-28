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
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/** Shared PlaceholderAPI local and eCloud workflows. Platform adapters provide data and operations. */
public final class PapiCommandBehavior {

    public enum Code {
        OK, HELP, UNKNOWN_COMMAND, DENIED, INVALID_ARGUMENTS, PLAYER_REQUIRED, TARGET_NOT_FOUND, RELOAD_BLOCKED,
        CLOUD_DISABLED, CLOUD_DATA_UNAVAILABLE, TRANSFER_UNAVAILABLE, INVALID_PAGE, PAGE_OUT_OF_RANGE
    }
    public enum ParseMode { MESSAGE, BROADCAST, COMMAND, RELATIONAL }
    /** Scheduling requested from the adapter for an operation. */
    public enum ExecutionPolicy { CALLER_THREAD, SENDER_EXECUTOR, ASYNC_THEN_MAIN_THREAD }
    public enum CompletionSource { LOCAL_IDENTIFIERS, EXPANSION_FILES, PLAYERS, CLOUD_NAMES,
        CLOUD_VERSIONS, CLOUD_OPTIONS, CLOUD_AUTHORS, CLOUD_PAGES, UPDATE_TARGETS }

    /** Call-specific platform differences. */
    public static final class Capabilities {
        private final CommandCatalog.Profile permissionProfile;
        private final boolean completionAvailable;
        private final boolean cloudTransferAvailable;
        private final boolean senderIsPlayer;
        private final boolean cloudEnabled;
        private final boolean cloudHasData;
        private final Predicate<String> hasPermission;

        public Capabilities(final CommandCatalog.Profile permissionProfile, final boolean completionAvailable,
                            final boolean cloudTransferAvailable, final boolean senderIsPlayer,
                            final boolean cloudEnabled, final boolean cloudHasData,
                            final Predicate<String> hasPermission) {
            if (permissionProfile == null) throw new NullPointerException("permissionProfile");
            if (hasPermission == null) throw new NullPointerException("hasPermission");
            this.permissionProfile = permissionProfile;
            this.completionAvailable = completionAvailable;
            this.cloudTransferAvailable = cloudTransferAvailable;
            this.senderIsPlayer = senderIsPlayer;
            this.cloudEnabled = cloudEnabled;
            this.cloudHasData = cloudHasData;
            this.hasPermission = hasPermission;
        }
        public CommandCatalog.Profile getPermissionProfile() { return permissionProfile; }
        public boolean isCompletionAvailable() { return completionAvailable; }
        public boolean isCloudTransferAvailable() { return cloudTransferAvailable; }
        public boolean isSenderPlayer() { return senderIsPlayer; }
        public boolean isCloudEnabled() { return cloudEnabled; }
        public boolean hasCloudData() { return cloudHasData; }
        public boolean isAllowed(final CommandCatalog catalog, final String label) {
            final CommandCatalog.Command definition = catalog.find(label);
            return definition != null && definition.isAllowed(permissionProfile, hasPermission);
        }
        public ExecutionPolicy getParsePolicy() {
            return permissionProfile == CommandCatalog.Profile.HYTALE
                    ? ExecutionPolicy.SENDER_EXECUTOR : ExecutionPolicy.CALLER_THREAD;
        }
        public ExecutionPolicy getRegisterPolicy() { return ExecutionPolicy.ASYNC_THEN_MAIN_THREAD; }
        public boolean requiresReloadSafetyCheck() { return permissionProfile == CommandCatalog.Profile.BUKKIT; }
    }

    /** Operation/data port. Methods return display-ready data, while adapters own message formatting. */
    public interface Operations {
        String localHelp();
        String localInfo(String identifier);
        String localList();
        String localDump();
        String localParse(ParseMode mode, List<String> targets, String message, ExecutionPolicy policy);
        String localRegister(String fileName, ExecutionPolicy policy);
        String localUnregister(String identifier);
        /** The port performs the safety check when requested and returns false when reload was blocked. */
        boolean localReload(boolean safetyCheck);
        String localVersion();
        String cloudHelp();
        String cloudClear();
        String cloudStatus();
        String cloudRefresh();
        String cloudInfo(String name, String version);
        String cloudList(String target, Integer page, boolean fullListing);
        String cloudPlaceholders(String name);
        List<String> values(CompletionSource source, List<String> arguments);
    }

    /** Optional transfer capability. CF adapters omit this port entirely. */
    public interface CloudTransfer {
        String download(String name, String version);
        String update(String target);
    }

    public static final class Outcome {
        private final Code code;
        private final String command;
        private final String detail;
        private final String data;
        private Outcome(final Code code, final String command, final String detail, final String data) {
            this.code = code; this.command = command; this.detail = detail; this.data = data;
        }
        public Code getCode() { return code; }
        public String getCommand() { return command; }
        public String getDetail() { return detail; }
        public String getData() { return data; }
        public boolean succeeded() { return code == Code.OK || code == Code.HELP; }
    }

    private PapiCommandBehavior() { }

    /** Executes a root command or an eCloud child workflow using shared syntax and decision rules. */
    public static Outcome execute(final String commandOrEcloud, final String alias,
                                  final List<String> arguments, final Capabilities capabilities,
                                  final Operations operations) {
        return execute(commandOrEcloud, alias, arguments, capabilities, operations, null);
    }

    /** Transfer operations are a separate optional port so CF source sets can omit the downloader. */
    public static Outcome execute(final String commandOrEcloud, final String alias,
                                  final List<String> arguments, final Capabilities capabilities,
                                  final Operations operations, final CloudTransfer transfer) {
        final String command = normalize(commandOrEcloud);
        final String usedAlias = normalize(alias == null ? command : alias);
        final List<String> args = arguments == null ? Collections.<String>emptyList() : arguments;
        if (operations == null || capabilities == null) throw new NullPointerException("capabilities and operations");
        if ("ecloud".equals(command)) {
            if (!usedAlias.isEmpty() && PlaceholderCommandCatalogs.ecloud().find(usedAlias) == null)
                return outcome(Code.UNKNOWN_COMMAND, "ecloud " + usedAlias, null, null);
            if (!capabilities.isAllowed(PlaceholderCommandCatalogs.root(), "ecloud"))
                return outcome(Code.DENIED, command, null, null);
            if (!usedAlias.isEmpty() && !capabilities.isAllowed(PlaceholderCommandCatalogs.ecloud(), usedAlias))
                return outcome(Code.DENIED, "ecloud " + usedAlias, null, null);
            return ecloud(usedAlias, args, capabilities, operations, transfer);
        }
        if (!isLocalCommand(command)) return outcome(Code.UNKNOWN_COMMAND, command, null, null);
        if (!capabilities.isAllowed(PlaceholderCommandCatalogs.root(), usedAlias))
            return outcome(Code.DENIED, command, null, null);
        final String first;
        switch (command) {
            case "help": return success(command, operations.localHelp());
            case "info":
                first = required(command, args, 0, "info <expansion>");
                return first == null ? invalid(command, "info <expansion>") : result(command, operations.localInfo(first));
            case "list": return success(command, operations.localList());
            case "dump": return success(command, operations.localDump());
            case "parse": case "bcparse": case "cmdparse": case "parserel":
                return parse(command, usedAlias, args, capabilities, operations);
            case "register":
                first = required(command, args, 0, "register <file>");
                return first == null ? invalid(command, "register <file>")
                        : result(command, operations.localRegister(first, capabilities.getRegisterPolicy()));
            case "unregister":
                first = required(command, args, 0, "unregister <expansion>");
                return first == null ? invalid(command, "unregister <expansion>") : result(command, operations.localUnregister(first));
            case "reload": return operations.localReload(capabilities.requiresReloadSafetyCheck())
                    ? success(command, null) : outcome(Code.RELOAD_BLOCKED, command, null, null);
            case "version": return success(command, operations.localVersion());
            default: return outcome(Code.UNKNOWN_COMMAND, command, null, null);
        }
    }

    private static Outcome parse(final String command, final String alias, final List<String> args,
                                 final Capabilities capabilities, final Operations operations) {
        final boolean relational = "parserel".equals(alias);
        final int minimum = relational ? 3 : 2;
        final String usage = relational ? "parserel <player> <player> <message>"
                : alias + " <me|--null|player> <message>";
        if (args.size() < minimum) return invalid(command, usage);
        final List<String> targets = relational ? Arrays.asList(args.get(0), args.get(1))
                : Collections.singletonList(args.get(0));
        for (final String target : targets) {
            if ("me".equalsIgnoreCase(target) && !capabilities.isSenderPlayer()) {
                return outcome(Code.PLAYER_REQUIRED, command, target, null);
            }
        }
        final ParseMode mode = relational ? ParseMode.RELATIONAL : "bcparse".equals(alias)
                ? ParseMode.BROADCAST : "cmdparse".equals(alias) ? ParseMode.COMMAND : ParseMode.MESSAGE;
        return result(command, operations.localParse(mode, targets,
                join(args, relational ? 2 : 1), capabilities.getParsePolicy()));
    }

    private static Outcome ecloud(final String alias, final List<String> args,
                                  final Capabilities capabilities, final Operations operations,
                                  final CloudTransfer transfer) {
        if (alias.isEmpty()) return outcome(Code.HELP, "ecloud", null, operations.cloudHelp());
        if (!Arrays.asList("clear", "status", "refresh", "info", "list", "placeholders", "download", "update")
                .contains(alias)) return outcome(Code.UNKNOWN_COMMAND, "ecloud " + alias, null, null);
        if (!capabilities.isCloudEnabled()) return outcome(Code.CLOUD_DISABLED, alias, null, null);
        if (!"refresh".equals(alias) && !capabilities.hasCloudData()) {
            return outcome(Code.CLOUD_DATA_UNAVAILABLE, alias, null, null);
        }
        final String first;
        switch (alias) {
            case "clear": return success(alias, operations.cloudClear());
            case "status": return success(alias, operations.cloudStatus());
            case "refresh": return success(alias, operations.cloudRefresh());
            case "info":
                first = required(alias, args, 0, "ecloud info <expansion> [version]");
                return first == null ? invalid(alias, "ecloud info <expansion> [version]")
                        : result(alias, operations.cloudInfo(first, optional(args, 1)));
            case "list": {
                first = required(alias, args, 0, "ecloud list <all|installed|author> [page]");
                if (first == null) return invalid(alias, "ecloud list <all|installed|author> [page]");
                final boolean fullListing = !capabilities.isSenderPlayer() && args.size() < 2;
                Integer page = null;
                if (args.size() > 1) {
                    try { page = Integer.valueOf(args.get(1)); }
                    catch (final NumberFormatException ignored) { return outcome(Code.INVALID_PAGE, alias, args.get(1), null); }
                    if (page < 1) return outcome(Code.INVALID_PAGE, alias, args.get(1), null);
                    final int pageCount = operations.values(CompletionSource.CLOUD_PAGES,
                            Collections.singletonList(first)).size();
                    if (pageCount > 0 && page > pageCount) return outcome(Code.PAGE_OUT_OF_RANGE, alias,
                            "1.." + pageCount, null);
                }
                return result(alias, operations.cloudList(first, page, fullListing));
            }
            case "placeholders":
                first = required(alias, args, 0, "ecloud placeholders <expansion>");
                return first == null ? invalid(alias, "ecloud placeholders <expansion>")
                        : result(alias, operations.cloudPlaceholders(first));
            case "download":
                if (!capabilities.isCloudTransferAvailable() || transfer == null)
                    return outcome(Code.TRANSFER_UNAVAILABLE, alias, null, null);
                first = required(alias, args, 0, "ecloud download <expansion> [version]");
                return first == null ? invalid(alias, "ecloud download <expansion> [version]")
                        : result(alias, transfer.download(first, optional(args, 1)));
            case "update":
                if (!capabilities.isCloudTransferAvailable() || transfer == null)
                    return outcome(Code.TRANSFER_UNAVAILABLE, alias, null, null);
                first = required(alias, args, 0, "ecloud update <expansion|all>");
                return first == null ? invalid(alias, "ecloud update <expansion|all>")
                        : result(alias, transfer.update(first));
            default: return outcome(Code.UNKNOWN_COMMAND, "ecloud " + alias, null, null);
        }
    }

    /** Shared completion policy. Hytale can disable the surface while retaining the same handler workflows. */
    public static List<String> complete(final String commandOrEcloud, final String alias,
                                        final List<String> arguments, final Capabilities capabilities,
                                        final Operations operations) {
        if (!capabilities.isCompletionAvailable()) return Collections.emptyList();
        final String command = normalize(commandOrEcloud);
        final String child = normalize(alias == null ? command : alias);
        final List<String> args = arguments == null ? Collections.<String>emptyList() : arguments;
        final CompletionSource source;
        final int index;
        if ("ecloud".equals(command)) {
            if (!capabilities.isAllowed(PlaceholderCommandCatalogs.root(), "ecloud")) return Collections.emptyList();
            if (child.isEmpty()) return PlaceholderCommandCatalogs.ecloud().suggestions(
                    capabilities.getPermissionProfile(), last(args), capabilities.hasPermission);
            if (!capabilities.isAllowed(PlaceholderCommandCatalogs.ecloud(), child)) return Collections.emptyList();
            if ("info".equals(child) || "download".equals(child)) {
                if ("download".equals(child) && !capabilities.isCloudTransferAvailable()) return Collections.emptyList();
                if (args.size() <= 1) return filter(operations.values(CompletionSource.CLOUD_NAMES, args), last(args));
                source = CompletionSource.CLOUD_VERSIONS; index = 1;
            } else if ("placeholders".equals(child)) {
                source = CompletionSource.CLOUD_NAMES; index = 0;
            } else if ("list".equals(child)) {
                if (args.size() <= 1) {
                    final List<String> choices = new ArrayList<>(operations.values(CompletionSource.CLOUD_OPTIONS, args));
                    choices.addAll(operations.values(CompletionSource.CLOUD_AUTHORS, args));
                    return filter(choices, last(args));
                }
                source = CompletionSource.CLOUD_PAGES; index = 1;
            } else if ("update".equals(child)) {
                if (!capabilities.isCloudTransferAvailable()) return Collections.emptyList();
                source = CompletionSource.UPDATE_TARGETS; index = 0;
            } else return Collections.emptyList();
        } else if ("info".equals(command) || "unregister".equals(command)) {
            if (!capabilities.isAllowed(PlaceholderCommandCatalogs.root(), child)) return Collections.emptyList();
            source = CompletionSource.LOCAL_IDENTIFIERS; index = 0;
        } else if ("register".equals(command)) {
            if (!capabilities.isAllowed(PlaceholderCommandCatalogs.root(), child)) return Collections.emptyList();
            source = CompletionSource.EXPANSION_FILES; index = 0;
        } else if ("parse".equals(command) || "bcparse".equals(command) || "cmdparse".equals(command)
                || "parserel".equals(command)) {
            if (!capabilities.isAllowed(PlaceholderCommandCatalogs.root(), child)) return Collections.emptyList();
            final int targetIndex = "parserel".equals(command) && !args.isEmpty() ? 1 : 0;
            if (args.size() > targetIndex + 1) return Collections.emptyList();
            source = CompletionSource.PLAYERS; index = targetIndex;
        } else return Collections.emptyList();
        if (args.size() > index + 1) return Collections.emptyList();
        final List<String> values = operations.values(source, args);
        return filter(values, args.size() > index ? args.get(index) : null);
    }

    private static String required(final String command, final List<String> args, final int index, final String usage) {
        return CommandWorkflows.required(command, args, index, usage).getValue();
    }
    private static String optional(final List<String> args, final int index) {
        return args.size() > index ? args.get(index) : null;
    }
    private static String join(final List<String> args, final int start) {
        final StringBuilder result = new StringBuilder();
        for (int i = start; i < args.size(); i++) {
            if (i > start) result.append(' ');
            result.append(args.get(i));
        }
        return result.toString();
    }
    private static String last(final List<String> args) { return args.isEmpty() ? null : args.get(args.size() - 1); }
    private static List<String> filter(final List<String> values, final String prefix) {
        return CommandWorkflows.suggestions(values == null ? Collections.<String>emptyList() : values, prefix);
    }
    private static String normalize(final String value) { return value == null ? "" : value.toLowerCase(Locale.ROOT); }
    private static boolean isLocalCommand(final String command) {
        return Arrays.asList("help", "info", "list", "dump", "parse", "bcparse", "cmdparse", "parserel",
                "register", "unregister", "reload", "version").contains(command);
    }
    private static Outcome success(final String command, final String data) { return outcome(Code.OK, command, null, data); }
    private static Outcome result(final String command, final String data) {
        return data == null ? outcome(Code.TARGET_NOT_FOUND, command, null, null) : success(command, data);
    }
    private static Outcome invalid(final String command, final String usage) { return outcome(Code.INVALID_ARGUMENTS, command, usage, null); }
    private static Outcome outcome(final Code code, final String command, final String detail, final String data) {
        return new Outcome(code, command, detail, data);
    }
}
