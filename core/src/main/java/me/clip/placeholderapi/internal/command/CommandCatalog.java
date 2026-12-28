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

package me.clip.placeholderapi.internal.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Immutable command name and permission table shared by platform command adapters.
 */
public final class CommandCatalog {

    public enum Profile {
        BUKKIT,
        HYTALE,
        VELOCITY
    }

    private final Map<String, Command> commands;
    private final List<Command> entries;

    private CommandCatalog(final List<Command> entries) {
        this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
        final Map<String, Command> commands = new LinkedHashMap<>();
        for (final Command command : entries) {
            for (final String label : command.getLabels()) {
                final String key = normalize(label);
                if (commands.put(key, command) != null) {
                    throw new IllegalArgumentException("Duplicate command label: " + label);
                }
            }
        }
        this.commands = Collections.unmodifiableMap(commands);
    }

    public static Builder builder() {
        return new Builder();
    }

    public Command find(final String label) {
        return commands.get(normalize(label));
    }

    public List<String> suggestions(final Profile profile, final String prefix,
                                    final Predicate<String> hasPermission) {
        final String filter = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        final List<String> matches = new ArrayList<>();
        for (final Command command : entries) {
            if (!command.isAllowed(profile, hasPermission)) {
                continue;
            }
            final List<String> labels = command.getLabels();
            // Preserve Bukkit's existing result multiplicity: its label map has one value entry per label.
            for (int sourceEntry = 0; sourceEntry < labels.size(); sourceEntry++) {
                for (final String label : labels) {
                    if (label.toLowerCase(Locale.ROOT).startsWith(filter)) {
                        matches.add(label);
                    }
                }
            }
        }
        return Collections.unmodifiableList(matches);
    }

    private static String normalize(final String label) {
        return label.toLowerCase(Locale.ROOT);
    }

    public static final class Command {
        private final String label;
        private final List<String> aliases;
        private final Map<Profile, List<String>> permissions;

        private Command(final String label, final List<String> aliases,
                        final Map<Profile, List<String>> permissions) {
            this.label = label;
            this.aliases = Collections.unmodifiableList(new ArrayList<>(aliases));
            final Map<Profile, List<String>> permissionCopy = new LinkedHashMap<>();
            for (final Profile profile : Profile.values()) {
                permissionCopy.put(profile, Collections.unmodifiableList(
                        new ArrayList<>(permissions.getOrDefault(profile, Collections.emptyList()))));
            }
            this.permissions = Collections.unmodifiableMap(permissionCopy);
        }

        public String getLabel() {
            return label;
        }

        public List<String> getAliases() {
            return aliases;
        }

        public List<String> getPermissions(final Profile profile) {
            return permissions.get(profile);
        }

        public List<String> getLabels() {
            final List<String> labels = new ArrayList<>(aliases.size() + 1);
            labels.add(label);
            labels.addAll(aliases);
            return Collections.unmodifiableList(labels);
        }

        public boolean isAllowed(final Profile profile, final Predicate<String> hasPermission) {
            final List<String> required = getPermissions(profile);
            if (required.isEmpty()) {
                return true;
            }
            for (final String permission : required) {
                if (hasPermission.test(permission)) {
                    return true;
                }
            }
            return false;
        }
    }

    public static final class Builder {
        private final List<Command> commands = new ArrayList<>();

        public Builder add(final String label, final List<String> aliases,
                           final List<String> bukkitPermissions, final List<String> hytalePermissions) {
            return add(label, aliases, bukkitPermissions, hytalePermissions, bukkitPermissions);
        }

        public Builder add(final String label, final List<String> aliases,
                           final List<String> bukkitPermissions, final List<String> hytalePermissions,
                           final List<String> velocityPermissions) {
            if (label == null || label.trim().isEmpty()) {
                throw new IllegalArgumentException("Command label cannot be empty");
            }
            final Map<Profile, List<String>> permissions = new LinkedHashMap<>();
            permissions.put(Profile.BUKKIT, bukkitPermissions);
            permissions.put(Profile.HYTALE, hytalePermissions);
            permissions.put(Profile.VELOCITY, velocityPermissions);
            commands.add(new Command(label, aliases, permissions));
            return this;
        }

        public Builder add(final String label, final List<String> aliases, final List<String> permissions) {
            return add(label, aliases, permissions, permissions);
        }

        public CommandCatalog build() {
            return new CommandCatalog(commands);
        }
    }
}
