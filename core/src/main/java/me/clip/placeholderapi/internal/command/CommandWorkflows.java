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
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Small reusable command workflows shared by local and eCloud handlers. */
public final class CommandWorkflows {
    private CommandWorkflows() { }

    /** Returns the requested argument or an adapter-neutral validation outcome. */
    public static Argument required(final String command, final List<String> arguments,
                                    final int index, final String usage) {
        if (index < 0) throw new IllegalArgumentException("index must be non-negative");
        if (arguments == null || index >= arguments.size() || arguments.get(index) == null
                || arguments.get(index).trim().isEmpty()) {
            return new Argument(null, CommandOutcome.invalid(command, usage));
        }
        return new Argument(arguments.get(index), null);
    }

    /** Case-insensitive prefix filtering that preserves source order and spelling. */
    public static List<String> suggestions(final Iterable<String> values, final String prefix) {
        final String filter = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        final List<String> result = new ArrayList<>();
        for (final String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).startsWith(filter)) result.add(value);
        }
        return Collections.unmodifiableList(result);
    }

    /** Returns a zero-based page slice and safely handles out-of-range pages. */
    public static <T> List<T> page(final List<T> values, final int page, final int pageSize) {
        if (page < 0 || pageSize < 1) throw new IllegalArgumentException("page must be >= 0 and pageSize > 0");
        if (values == null || page > Integer.MAX_VALUE / pageSize) return Collections.emptyList();
        final int start = page * pageSize;
        if (start >= values.size()) return Collections.emptyList();
        return Collections.unmodifiableList(new ArrayList<>(values.subList(start, Math.min(values.size(), start + pageSize))));
    }

    public static final class Argument {
        private final String value;
        private final CommandOutcome failure;
        private Argument(final String value, final CommandOutcome failure) { this.value = value; this.failure = failure; }
        public boolean isPresent() { return failure == null; }
        public String getValue() { return value; }
        public CommandOutcome getFailure() { return failure; }
    }
}
