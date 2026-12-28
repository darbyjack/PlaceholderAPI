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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/** Platform-neutral routing, syntax validation, permission and completion decisions. */
public final class CommandApplication<O> {

    public interface Handler<O> {
        O execute(List<String> arguments);
        List<String> complete(List<String> arguments);
    }

    private final CommandCatalog catalog;
    private final CommandCatalog.Profile profile;
    private final Map<String, Entry<O>> handlers;
    private final String fallback;

    private CommandApplication(final Builder<O> builder) {
        this.catalog = builder.catalog;
        this.profile = builder.profile;
        this.handlers = Collections.unmodifiableMap(new LinkedHashMap<>(builder.handlers));
        this.fallback = builder.fallback;
    }

    /** Dispatches a raw argument vector. An empty vector may use the configured fallback. */
    public CommandOutcome execute(final String[] arguments, final Predicate<String> hasPermission,
                                  final Output<O> output) {
        if (arguments == null || arguments.length == 0) {
            if (fallback == null) return CommandOutcome.unknown("");
            return executeNamed(fallback, Collections.<String>emptyList(), hasPermission, output);
        }
        return executeNamed(arguments[0], Arrays.asList(Arrays.copyOfRange(arguments, 1, arguments.length)),
                hasPermission, output);
    }

    private CommandOutcome executeNamed(final String label, final List<String> arguments,
                                        final Predicate<String> hasPermission, final Output<O> output) {
        final String normalized = normalize(label);
        final Entry<O> entry = handlers.get(normalized);
        if (entry == null) return CommandOutcome.unknown(normalized);
        final CommandCatalog.Command definition = catalog.find(normalized);
        if (definition != null && !definition.isAllowed(profile, hasPermission)) {
            return CommandOutcome.denied(normalized);
        }
        if (arguments.size() < entry.minimum || arguments.size() > entry.maximum) {
            return CommandOutcome.invalid(normalized, entry.usage);
        }
        output.accept(entry.handler.execute(Collections.unmodifiableList(new ArrayList<>(arguments))));
        return CommandOutcome.executed(normalized);
    }

    /** Returns no child suggestions when the routed command is unknown or permission denied. */
    public List<String> complete(final String[] arguments, final Predicate<String> hasPermission) {
        if (arguments == null || arguments.length <= 1) {
            final String prefix = arguments == null || arguments.length == 0 ? null : arguments[0];
            return catalog.suggestions(profile, prefix, hasPermission);
        }
        final String label = normalize(arguments[0]);
        final Entry<O> entry = handlers.get(label);
        final CommandCatalog.Command definition = catalog.find(label);
        if (entry == null || (definition != null && !definition.isAllowed(profile, hasPermission))) {
            return Collections.emptyList();
        }
        return immutable(entry.handler.complete(Collections.unmodifiableList(Arrays.asList(
                Arrays.copyOfRange(arguments, 1, arguments.length)))));
    }

    private static String normalize(final String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private static List<String> immutable(final List<String> values) {
        return values == null ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(values));
    }

    public interface Output<O> { void accept(O value); }

    public static <O> Builder<O> builder(final CommandCatalog catalog, final CommandCatalog.Profile profile) {
        return new Builder<>(catalog, profile);
    }

    public static final class Builder<O> {
        private final CommandCatalog catalog;
        private final CommandCatalog.Profile profile;
        private final Map<String, Entry<O>> handlers = new LinkedHashMap<>();
        private String fallback;

        private Builder(final CommandCatalog catalog, final CommandCatalog.Profile profile) {
            if (catalog == null || profile == null) throw new NullPointerException("catalog and profile are required");
            this.catalog = catalog;
            this.profile = profile;
        }

        public Builder<O> command(final String label, final int minimumArguments, final int maximumArguments,
                                  final String usage, final Handler<O> handler) {
            if (minimumArguments < 0 || maximumArguments < minimumArguments) {
                throw new IllegalArgumentException("Invalid argument bounds");
            }
            final CommandCatalog.Command definition = catalog.find(label);
            if (definition == null) throw new IllegalArgumentException("Command is not in catalog: " + label);
            final Entry<O> entry = new Entry<>(minimumArguments, maximumArguments, usage, handler);
            for (final String alias : definition.getLabels()) {
                if (handlers.put(normalize(alias), entry) != null) {
                    throw new IllegalArgumentException("Handler already registered for: " + alias);
                }
            }
            return this;
        }

        public Builder<O> fallback(final String label) {
            if (catalog.find(label) == null) throw new IllegalArgumentException("Unknown fallback: " + label);
            this.fallback = normalize(label);
            return this;
        }

        public CommandApplication<O> build() { return new CommandApplication<>(this); }
    }

    private static final class Entry<O> {
        private final int minimum;
        private final int maximum;
        private final String usage;
        private final Handler<O> handler;
        private Entry(final int minimum, final int maximum, final String usage, final Handler<O> handler) {
            if (handler == null) throw new NullPointerException("handler");
            this.minimum = minimum;
            this.maximum = maximum;
            this.usage = usage;
            this.handler = handler;
        }
    }
}
