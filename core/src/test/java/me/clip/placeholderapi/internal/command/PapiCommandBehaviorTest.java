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

class PapiCommandBehaviorTest {
    private final FakeOperations operations = new FakeOperations();

    @Test
    void localCommandsRouteThroughTypedOperationsAndValidateArguments() {
        assertEquals("info:exp", execute("info", "info", "exp").getData());
        assertEquals("unregister:exp", execute("unregister", "unregister", "exp").getData());
        assertEquals("register:file.jar", execute("register", "register", "file.jar").getData());
        assertEquals(PapiCommandBehavior.Code.OK, execute("reload", "reload").getCode());
        assertEquals("version", execute("version", "version").getData());
        assertEquals("help", execute("help", "help").getData());
        assertEquals("list", execute("list", "list").getData());
        assertEquals("dump", execute("dump", "dump").getData());

        final PapiCommandBehavior.Outcome missing = execute("info", "info");
        assertEquals(PapiCommandBehavior.Code.INVALID_ARGUMENTS, missing.getCode());
        assertEquals("info <expansion>", missing.getDetail());
    }

    @Test
    void parseAliasesChooseModesAndPreserveWholeMessage() {
        assertEquals("MESSAGE:[me]:hello world", execute("parse", "parse", "me", "hello", "world").getData());
        assertEquals("BROADCAST:[--null]:hello world",
                execute("bcparse", "bcparse", "--null", "hello", "world").getData());
        assertEquals("COMMAND:[Alex]:/say hello", execute("cmdparse", "cmdparse", "Alex", "/say", "hello").getData());
        assertEquals("RELATIONAL:[Alex, Sam]:hello there",
                execute("parserel", "parserel", "Alex", "Sam", "hello", "there").getData());
        final PapiCommandBehavior.Outcome playerRequired = PapiCommandBehavior.execute("parse", "parse",
                Arrays.asList("me", "hi"), capabilities(false, true, true, true), operations);
        assertEquals(PapiCommandBehavior.Code.PLAYER_REQUIRED, playerRequired.getCode());
    }

    @Test
    void cloudGatesAndTransferCapabilityAreSharedDecisions() {
        assertEquals(PapiCommandBehavior.Code.CLOUD_DISABLED,
                PapiCommandBehavior.execute("ecloud", "status", Collections.<String>emptyList(),
                        capabilities(true, true, true, false), operations).getCode());
        assertEquals(PapiCommandBehavior.Code.CLOUD_DATA_UNAVAILABLE,
                PapiCommandBehavior.execute("ecloud", "status", Collections.<String>emptyList(),
                        capabilities(true, true, false, true), operations).getCode());
        assertEquals("refresh", PapiCommandBehavior.execute("ecloud", "refresh", Collections.<String>emptyList(),
                capabilities(true, true, false, true), operations).getData());
        assertEquals(PapiCommandBehavior.Code.TRANSFER_UNAVAILABLE,
                PapiCommandBehavior.execute("ecloud", "download", Collections.singletonList("Demo"),
                        capabilities(true, false, true, true), operations).getCode());
        assertEquals(PapiCommandBehavior.Code.TRANSFER_UNAVAILABLE, PapiCommandBehavior.execute("ecloud", "download",
                Collections.singletonList("Demo"), capabilities(true, true, true, true), operations).getCode());
        assertEquals("download:Demo:latest", PapiCommandBehavior.execute("ecloud", "download",
                Collections.singletonList("Demo"), capabilities(true, true, true, true), operations,
                new FakeTransfer()).getData());
    }

    @Test
    void cloudListOwnsPageParsingAndRangeValidation() {
        assertEquals("list:all:2:false", PapiCommandBehavior.execute("ecloud", "list",
                Arrays.asList("all", "2"), capabilities(true, true, true, true), operations).getData());
        assertEquals(PapiCommandBehavior.Code.INVALID_PAGE, PapiCommandBehavior.execute("ecloud", "list",
                Arrays.asList("all", "nope"), capabilities(true, true, true, true), operations).getCode());
        assertEquals(PapiCommandBehavior.Code.PAGE_OUT_OF_RANGE, PapiCommandBehavior.execute("ecloud", "list",
                Arrays.asList("all", "4"), capabilities(true, true, true, true), operations).getCode());
        assertTrue(PapiCommandBehavior.execute("ecloud", "list", Collections.<String>emptyList(),
                capabilities(true, true, true, true), operations).getDetail().contains("ecloud list"));
    }

    @Test
    void completionUsesSharedFilteringAndCanBeDisabledByPlatform() {
        assertEquals(Collections.singletonList("Alpha"), PapiCommandBehavior.complete("info", "info",
                Collections.singletonList("a"), capabilities(true, true, true, true), operations));
        assertTrue(PapiCommandBehavior.complete("parse", "parse", Collections.singletonList("a"),
                new PapiCommandBehavior.Capabilities(CommandCatalog.Profile.HYTALE, false,
                        true, true, true, true, permission -> true), operations).isEmpty());
        assertTrue(PapiCommandBehavior.complete("ecloud", "download", Collections.<String>emptyList(),
                capabilities(true, false, true, true), operations).isEmpty());
        assertFalse(PapiCommandBehavior.complete("ecloud", "", Collections.<String>emptyList(),
                capabilities(true, true, true, true), operations).isEmpty());
    }

    @Test
    void commandPermissionUsesProfileSpecificCatalogAlternatives() {
        final PapiCommandBehavior.Capabilities bukkit = new PapiCommandBehavior.Capabilities(
                CommandCatalog.Profile.BUKKIT, true, true, true, true, true,
                "placeholderapi.admin"::equals);
        assertEquals(PapiCommandBehavior.Code.DENIED, PapiCommandBehavior.execute("parse", "parse",
                Arrays.asList("Alex", "hi"), bukkit, operations).getCode());

        final PapiCommandBehavior.Capabilities hytale = new PapiCommandBehavior.Capabilities(
                CommandCatalog.Profile.HYTALE, false, true, true, true, true,
                "placeholderapi.admin"::equals);
        assertTrue(PapiCommandBehavior.execute("parse", "parse", Arrays.asList("Alex", "hi"),
                hytale, operations).succeeded());
    }

    @Test
    void adaptersReceiveExplicitExecutionPolicies() {
        final PapiCommandBehavior.Capabilities bukkit = capabilities(true, true, true, true);
        PapiCommandBehavior.execute("parse", "parse", Arrays.asList("Alex", "hi"), bukkit, operations);
        assertEquals(PapiCommandBehavior.ExecutionPolicy.CALLER_THREAD, bukkit.getParsePolicy());
        PapiCommandBehavior.execute("register", "register", Collections.singletonList("x.jar"), bukkit, operations);
        assertEquals(PapiCommandBehavior.ExecutionPolicy.ASYNC_THEN_MAIN_THREAD, bukkit.getRegisterPolicy());
        assertTrue(bukkit.requiresReloadSafetyCheck());

        final PapiCommandBehavior.Capabilities hytale = new PapiCommandBehavior.Capabilities(
                CommandCatalog.Profile.HYTALE, false, true, true, true, true, permission -> true);
        assertEquals(PapiCommandBehavior.ExecutionPolicy.SENDER_EXECUTOR, hytale.getParsePolicy());
        assertFalse(hytale.requiresReloadSafetyCheck());
    }

    @Test
    void bukkitReloadCanBeBlockedBySafetyPort() {
        operations.reloadAllowed = false;
        assertEquals(PapiCommandBehavior.Code.RELOAD_BLOCKED,
                execute("reload", "reload").getCode());
    }

    private PapiCommandBehavior.Outcome execute(final String command, final String alias, final String... args) {
        return PapiCommandBehavior.execute(command, alias, Arrays.asList(args), capabilities(true, true, true, true), operations);
    }

    private static PapiCommandBehavior.Capabilities capabilities(final boolean player, final boolean transfer,
                                                                 final boolean cloudData, final boolean cloudEnabled) {
        return new PapiCommandBehavior.Capabilities(CommandCatalog.Profile.BUKKIT, true, transfer,
                player, cloudEnabled, cloudData, permission -> true);
    }

    private static final class FakeOperations implements PapiCommandBehavior.Operations {
        final List<String> calls = new ArrayList<>();
        boolean reloadAllowed = true;
        private String call(final String value) { calls.add(value); return value; }
        @Override public String localHelp() { return call("help"); }
        @Override public String localInfo(final String id) { return call("info:" + id); }
        @Override public String localList() { return call("list"); }
        @Override public String localDump() { return call("dump"); }
        @Override public String localParse(final PapiCommandBehavior.ParseMode mode, final List<String> targets,
                                           final String message, final PapiCommandBehavior.ExecutionPolicy policy) {
            return call(mode + ":" + targets + ":" + message);
        }
        @Override public String localRegister(final String file, final PapiCommandBehavior.ExecutionPolicy policy) {
            return call("register:" + file);
        }
        @Override public String localUnregister(final String id) { return call("unregister:" + id); }
        @Override public boolean localReload(final boolean safetyCheck) {
            call("reload"); return !safetyCheck || reloadAllowed;
        }
        @Override public String localVersion() { return call("version"); }
        @Override public String cloudHelp() { return call("cloud-help"); }
        @Override public String cloudClear() { return call("clear"); }
        @Override public String cloudStatus() { return call("status"); }
        @Override public String cloudRefresh() { return call("refresh"); }
        @Override public String cloudInfo(final String name, final String version) {
            return call("cloud-info:" + name + ":" + version);
        }
        @Override public String cloudList(final String target, final Integer page, final boolean full) {
            return call("list:" + target + ":" + page + ":" + full);
        }
        @Override public String cloudPlaceholders(final String name) { return call("placeholders:" + name); }
        @Override public List<String> values(final PapiCommandBehavior.CompletionSource source,
                                             final List<String> arguments) {
            if (source == PapiCommandBehavior.CompletionSource.CLOUD_PAGES) return Arrays.asList("1", "2", "3");
            if (source == PapiCommandBehavior.CompletionSource.CLOUD_OPTIONS) return Arrays.asList("all", "installed");
            return Arrays.asList("Alpha", "beta");
        }
    }

    private static final class FakeTransfer implements PapiCommandBehavior.CloudTransfer {
        @Override public String download(final String name, final String version) {
            return "download:" + name + ":" + (version == null ? "latest" : version);
        }
        @Override public String update(final String target) { return "update:" + target; }
    }
}
