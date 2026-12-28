/*
 * This file is part of PlaceholderAPI
 *
 * PlaceholderAPI
 * Copyright (c) 2015 - 2026 PlaceholderAPI Team
 */

package me.clip.placeholderapi.internal.command;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandApplicationTest {
    private static final CommandCatalog CATALOG = PlaceholderCommandCatalogs.root();

    @Test
    void routesAliasesAndAppliesPermissionBeforeHandler() {
        final List<String> calls = new ArrayList<>();
        final CommandApplication<String> application = CommandApplication
                .<String>builder(CATALOG, CommandCatalog.Profile.BUKKIT)
                .command("parse", 1, 4, "parse <text>", handler(calls, "parse"))
                .build();
        final List<String> output = new ArrayList<>();

        assertEquals(CommandOutcome.Status.DENIED,
                application.execute(new String[] {"cmdparse", "hi"}, p -> false, output::add).getStatus());
        assertTrue(calls.isEmpty());
        assertEquals(CommandOutcome.Status.EXECUTED,
                application.execute(new String[] {"CMDPARSE", "hi"}, "placeholderapi.parse"::equals,
                        output::add).getStatus());
        assertEquals(Collections.singletonList("parse:hi"), calls);
        assertEquals(Collections.singletonList("parse:hi"), output);
    }

    @Test
    void unknownAndInvalidSyntaxDoNotCallOperations() {
        final List<String> calls = new ArrayList<>();
        final CommandApplication<String> application = CommandApplication
                .<String>builder(CATALOG, CommandCatalog.Profile.BUKKIT)
                .command("register", 1, 1, "register <file>", handler(calls, "register"))
                .build();

        assertEquals(CommandOutcome.Status.UNKNOWN_COMMAND,
                application.execute(new String[] {"absent"}, p -> true, ignored -> { }).getStatus());
        final CommandOutcome invalid = application.execute(new String[] {"register"}, p -> true, ignored -> { });
        assertEquals(CommandOutcome.Status.INVALID_ARGUMENTS, invalid.getStatus());
        assertEquals("register <file>", invalid.getDetail());
        assertTrue(calls.isEmpty());
    }

    @Test
    void completionSharesCatalogPermissionAndUsesHandlerForRemainder() {
        final CommandApplication<String> application = CommandApplication
                .<String>builder(CATALOG, CommandCatalog.Profile.BUKKIT)
                .command("parse", 1, 4, "parse <text>", new CommandApplication.Handler<String>() {
                    @Override public String execute(final List<String> args) { return "ok"; }
                    @Override public List<String> complete(final List<String> args) {
                        return CommandWorkflows.suggestions(Arrays.asList("Alpha", "beta"),
                                args.isEmpty() ? null : args.get(args.size() - 1));
                    }
                }).build();

        assertEquals(Arrays.asList("parse", "parserel"), application.complete(
                new String[] {"pa"}, "placeholderapi.parse"::equals));
        assertTrue(application.complete(new String[] {"parse", "a"}, p -> false).isEmpty());
        assertEquals(Collections.singletonList("Alpha"), application.complete(
                new String[] {"parse", "a"}, "placeholderapi.parse"::equals));
        assertFalse(application.complete(new String[] {"parse", "a"}, "placeholderapi.parse"::equals).isEmpty());
    }

    @Test
    void reusableValidationSuggestionsAndPaginationCoverBoundaries() {
        assertTrue(CommandWorkflows.required("info", Collections.singletonList(" Expansion "), 0, "info <name>")
                .isPresent());
        assertTrue(CommandWorkflows.required("info", Collections.<String>emptyList(), 0, "info <name>")
                .getFailure().getStatus() == CommandOutcome.Status.INVALID_ARGUMENTS);
        assertEquals(Arrays.asList("Alpha", "ALpine"), CommandWorkflows.suggestions(
                Arrays.asList("Alpha", "beta", "ALpine"), "al"));
        assertEquals(Arrays.asList("c", "d"), CommandWorkflows.page(Arrays.asList("a", "b", "c", "d", "e"), 1, 2));
        assertTrue(CommandWorkflows.page(Arrays.asList("a", "b"), 3, 2).isEmpty());
    }

    @Test
    void ecloudRoutingUsesItsSeparatePermissionProfile() {
        final List<String> calls = new ArrayList<>();
        final CommandApplication<String> application = CommandApplication
                .<String>builder(PlaceholderCommandCatalogs.ecloud(), CommandCatalog.Profile.BUKKIT)
                .command("download", 1, 1, "ecloud download <name>", handler(calls, "download"))
                .build();
        final List<String> output = new ArrayList<>();

        assertEquals(CommandOutcome.Status.DENIED, application.execute(new String[] {"download", "Demo"},
                "placeholderapi.ecloud.*"::equals, output::add).getStatus());
        assertEquals(CommandOutcome.Status.EXECUTED, application.execute(new String[] {"download", "Demo"},
                "placeholderapi.ecloud.download"::equals, output::add).getStatus());
        assertEquals(Collections.singletonList("download:Demo"), output);
    }

    private static CommandApplication.Handler<String> handler(final List<String> calls, final String label) {
        return new CommandApplication.Handler<String>() {
            @Override public String execute(final List<String> arguments) {
                final String value = label + ":" + String.join(" ", arguments);
                calls.add(value);
                return value;
            }
            @Override public List<String> complete(final List<String> arguments) { return Collections.emptyList(); }
        };
    }
}
