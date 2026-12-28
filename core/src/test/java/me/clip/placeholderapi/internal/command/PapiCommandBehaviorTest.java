/* This file is part of PlaceholderAPI, licensed under GPL-3.0-or-later. */
package me.clip.placeholderapi.internal.command;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PapiCommandBehaviorTest {
    private final FakeOperations ops = new FakeOperations();

    @Test
    void routesAndValidatesLocalCommandsWithCoreLookups() {
        assertEquals("beta", data(exec("info", "info", "BETA"), PapiCommandBehavior.Expansion.class).getIdentifier());
        assertEquals(PapiCommandBehavior.Code.TARGET_NOT_FOUND, exec("info", "info", "missing").getCode());
        @SuppressWarnings("unchecked") final List<PapiCommandBehavior.Expansion> list =
                (List<PapiCommandBehavior.Expansion>) exec("list", "list").getData();
        assertEquals(Arrays.asList("alpha", "beta"), Arrays.asList(list.get(0).getIdentifier(), list.get(1).getIdentifier()));
        assertEquals(PapiCommandBehavior.Code.INVALID_ARGUMENTS, exec("register", "register").getCode());
        assertEquals(PapiCommandBehavior.Code.OK, exec("reload", "reload").getCode());
        ops.reloadAllowed = false;
        assertEquals(PapiCommandBehavior.Code.RELOAD_BLOCKED, exec("reload", "reload").getCode());
        assertTrue(exec("help", "help").getData() instanceof PapiCommandBehavior.Help);
    }

    @Test
    void parseAliasesResolveTargetsAndSelectSharedMode() {
        assertEquals(PapiCommandBehavior.ParseMode.BROADCAST,
                data(exec("bcparse", "bcparse", "--null", "hello", "world"), PapiCommandBehavior.ParseResult.class).getMode());
        assertEquals(PapiCommandBehavior.ParseMode.RELATIONAL,
                data(exec("parserel", "parserel", "PlayerOne", "PlayerTwo", "hello"), PapiCommandBehavior.ParseResult.class).getMode());
        assertEquals(PapiCommandBehavior.Code.PLAYER_REQUIRED,
                PapiCommandBehavior.execute("parse", "parse", Arrays.asList("me", "hi"),
                        capabilities(false, true, true, true), ops, null, null).getCode());
    }

    @Test
    void cmdparseKeepsNullTargetAndParserelAcceptsMeLikeTheLegacyHandlers() {
        final PapiCommandBehavior.Outcome command = PapiCommandBehavior.execute("cmdparse", "cmdparse",
                Arrays.asList("--null", "say hello"), capabilities(true, true, true, true), ops, null, null);
        assertEquals(PapiCommandBehavior.Code.OK, command.getCode());
        assertEquals("parsed:say hello", ops.dispatched);
        assertTrue(ops.lastParsedTarget == null);

        final PapiCommandBehavior.Outcome relational = PapiCommandBehavior.execute("parse", "parserel",
                Arrays.asList("me", "me", "hello"), capabilities(true, true, true, true), ops, null, null);
        assertEquals(PapiCommandBehavior.Code.OK, relational.getCode());
        assertEquals("Self", ops.relationalFirst.getName());
        assertEquals("Self", ops.relationalSecond.getName());

        assertEquals(PapiCommandBehavior.Code.PLAYER_REQUIRED, PapiCommandBehavior.execute("parse", "parserel",
                Arrays.asList("me", "PlayerTwo", "hello"), capabilities(false, true, true, true), ops, null, null).getCode());
    }

    @Test
    void cloudInfoStatusAndListAreDerivedFromTypedSnapshot() {
        final PapiCommandBehavior.CloudStatus status = data(
                PapiCommandBehavior.execute("ecloud", "status", Collections.<String>emptyList(),
                        capabilities(true, true, true, true), ops, transfer(), null), PapiCommandBehavior.CloudStatus.class);
        assertEquals(3, status.getExpansionCount());
        assertEquals(1, status.getUpdateCount());
        final PapiCommandBehavior.CloudInfo info = data(
                PapiCommandBehavior.execute("ecloud", "info", Collections.singletonList("demo"),
                        capabilities(true, true, true, true), ops, null, null), PapiCommandBehavior.CloudInfo.class);
        assertEquals("2.0", info.getVersion().getVersion());
        final PapiCommandBehavior.CloudPage page = data(
                PapiCommandBehavior.execute("ecloud", "list", Arrays.asList("all", "1"),
                        capabilities(true, true, true, true), ops, null, null), PapiCommandBehavior.CloudPage.class);
        assertEquals(3, page.getExpansions().size());
        assertEquals(1, page.getFirstIndex());
        assertEquals(PapiCommandBehavior.Code.INVALID_PAGE, PapiCommandBehavior.execute("ecloud", "list",
                Arrays.asList("all", "NaN"), capabilities(true, true, true, true), ops, null, null).getCode());
    }

    @Test
    void updateSelectionIsCoreOwnedAndCfHasNoTransferPort() {
        final PapiCommandBehavior.Outcome denied = PapiCommandBehavior.execute("ecloud", "update",
                Collections.singletonList("all"), capabilities(true, false, true, true), ops, null, null);
        assertEquals(PapiCommandBehavior.Code.TRANSFER_UNAVAILABLE, denied.getCode());
        final PapiCommandBehavior.Outcome pending = PapiCommandBehavior.execute("ecloud", "update",
                Collections.singletonList("all"), capabilities(true, true, true, true), ops, transfer(), null);
        assertEquals(PapiCommandBehavior.Code.PENDING, pending.getCode());
        @SuppressWarnings("unchecked") final List<PapiCommandBehavior.CloudExpansion> selected =
                (List<PapiCommandBehavior.CloudExpansion>) pending.getData();
        assertEquals(Collections.singletonList("Demo"), names(selected));
        assertEquals(PapiCommandBehavior.Code.NO_UPDATES, PapiCommandBehavior.execute("ecloud", "update",
                Collections.singletonList("other"), capabilities(true, true, true, true), ops, transfer(), null).getCode());

        final List<PapiCommandBehavior.Outcome> completed = new ArrayList<>();
        final PapiCommandBehavior.CloudTransfer missingFile = new PapiCommandBehavior.CloudTransfer() {
            @Override public void download(final PapiCommandBehavior.CloudExpansion expansion,
                                           final PapiCommandBehavior.CloudVersion version,
                                           final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) {
                callback.complete(null, null);
            }
            @Override public void update(final PapiCommandBehavior.CloudExpansion expansion,
                                         final PapiCommandBehavior.CloudVersion version,
                                         final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) {
                callback.complete(null, null);
            }
        };
        assertEquals(PapiCommandBehavior.Code.PENDING, PapiCommandBehavior.execute("ecloud", "download",
                Collections.singletonList("Demo"), capabilities(true, true, true, true), ops, missingFile, completed::add).getCode());
        assertEquals(PapiCommandBehavior.Code.ASYNC_FAILURE, completed.get(0).getCode());
        assertEquals("Transfer completed without a file", completed.get(0).getDetail());
    }

    @Test
    void asyncDumpAndRegisterReturnNeutralCallbackOutcomes() {
        final List<PapiCommandBehavior.Outcome> completed = new ArrayList<>();
        assertEquals(PapiCommandBehavior.Code.PENDING, PapiCommandBehavior.execute("dump", "dump",
                Collections.<String>emptyList(), capabilities(true, true, true, true), ops, null, completed::add).getCode());
        assertEquals(PapiCommandBehavior.Code.ASYNC_SUCCESS, completed.get(0).getCode());
        assertTrue(ops.postedDump == null);
        completed.clear();
        assertEquals(PapiCommandBehavior.Code.PENDING, PapiCommandBehavior.execute("register", "register",
                Collections.singletonList("beta.jar"), capabilities(true, true, true, true), ops, null, completed::add).getCode());
        assertEquals(PapiCommandBehavior.Code.ASYNC_SUCCESS, completed.get(0).getCode());
    }

    @Test
    void completionHandlesPermissionProfilesAndMessagePlaceholders() {
        assertEquals(Arrays.asList("%beta_bar%", "%beta_baz%"), PapiCommandBehavior.complete("parse", "parse",
                Arrays.asList("PlayerOne", "%beta_b"), capabilities(true, true, true, true), ops));
        assertEquals(Collections.singletonList("PlayerOne"), PapiCommandBehavior.complete("parse", "parserel",
                Collections.singletonList("PlayerO"), capabilities(true, true, true, true), ops));
        assertEquals(Collections.singletonList("PlayerTwo"), PapiCommandBehavior.complete("parse", "parserel",
                Arrays.asList("PlayerOne", "PlayerT"), capabilities(true, true, true, true), ops));
        assertTrue(PapiCommandBehavior.complete("parse", "parserel", Arrays.asList("PlayerOne", "PlayerTwo", "message"),
                capabilities(true, true, true, true), ops).isEmpty());
        assertTrue(PapiCommandBehavior.complete("parse", "parse", Arrays.asList("PlayerOne", "%beta_bar%"),
                capabilities(true, true, true, true), ops).isEmpty());
        assertTrue(PapiCommandBehavior.complete("parse", "parse", Collections.singletonList("A"),
                capabilities(true, true, true, true, false), ops).isEmpty());
        final PapiCommandBehavior.Capabilities hytale = new PapiCommandBehavior.Capabilities(
                CommandCatalog.Profile.HYTALE, false, false, true, true, true, permission -> true, null);
        assertTrue(PapiCommandBehavior.complete("register", "register", Collections.<String>emptyList(), hytale, ops).isEmpty());
        final PapiCommandBehavior.Capabilities denied = new PapiCommandBehavior.Capabilities(
                CommandCatalog.Profile.BUKKIT, true, false, true, true, true, "placeholderapi.admin"::equals, null);
        assertEquals(PapiCommandBehavior.Code.DENIED, PapiCommandBehavior.execute("ecloud", "unknown",
                Collections.<String>emptyList(), denied, ops, null, null).getCode());
    }

    private PapiCommandBehavior.Outcome exec(final String command, final String alias, final String... args) {
        return PapiCommandBehavior.execute(command, alias, Arrays.asList(args), capabilities(true, true, true, true), ops, transfer(), null);
    }
    private static PapiCommandBehavior.Capabilities capabilities(final boolean player, final boolean transfer,
                                                                  final boolean data, final boolean enabled) {
        return capabilities(player, transfer, data, enabled, true);
    }
    private static PapiCommandBehavior.Capabilities capabilities(final boolean player, final boolean transfer,
                                                                  final boolean data, final boolean enabled,
                                                                  final boolean completion) {
        return new PapiCommandBehavior.Capabilities(CommandCatalog.Profile.BUKKIT, completion, transfer,
                player, enabled, data, permission -> true, Comparator.comparing(PapiCommandBehavior.CloudExpansion::getName));
    }
    private static PapiCommandBehavior.CloudTransfer transfer() {
        return new PapiCommandBehavior.CloudTransfer() {
            @Override public void download(final PapiCommandBehavior.CloudExpansion expansion,
                                           final PapiCommandBehavior.CloudVersion version,
                                           final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) {
                callback.complete(new PapiCommandBehavior.TransferResult("demo.jar"), null);
            }
            @Override public void update(final PapiCommandBehavior.CloudExpansion expansion,
                                         final PapiCommandBehavior.CloudVersion version,
                                         final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) {
                callback.complete(new PapiCommandBehavior.TransferResult("demo.jar"), null);
            }
        };
    }
    private static <T> T data(final PapiCommandBehavior.Outcome outcome, final Class<T> type) { return type.cast(outcome.getData()); }
    private static List<String> names(final List<PapiCommandBehavior.CloudExpansion> expansions) {
        final List<String> values = new ArrayList<>(); for (final PapiCommandBehavior.CloudExpansion expansion : expansions) values.add(expansion.getName()); return values;
    }

    private static final class FakePlayer implements PapiCommandBehavior.PlayerRef {
        private final String name;
        private FakePlayer(final String name) { this.name = name; }
        @Override public String getName() { return name; }
        @Override public boolean isOnline() { return true; }
    }

    private static final class FakeOperations implements PapiCommandBehavior.Operations {
        private boolean reloadAllowed = true;
        private PapiCommandBehavior.PlayerRef lastParsedTarget;
        private PapiCommandBehavior.PlayerRef relationalFirst;
        private PapiCommandBehavior.PlayerRef relationalSecond;
        private String dispatched;
        private String postedDump;
        private final List<PapiCommandBehavior.Expansion> local = Arrays.asList(
                new PapiCommandBehavior.Expansion("beta", "Beta", "B", "1", null, true, Collections.singletonList("%beta_bar%")),
                new PapiCommandBehavior.Expansion("alpha", "Alpha", "A", "1", null, true, Collections.singletonList("bar")));
        private final PapiCommandBehavior.CloudSnapshot cloud = cloud();
        @Override public PapiCommandBehavior.PluginInfo pluginInfo() { return new PapiCommandBehavior.PluginInfo("3", "Mock", "1", "8"); }
        @Override public List<PapiCommandBehavior.Expansion> localExpansions() { return local; }
        @Override public List<String> expansionFiles() { return Arrays.asList("alpha.jar", "beta.jar"); }
        @Override public boolean unregister(final String identifier) { return true; }
        @Override public boolean reloadConfiguration(final boolean safetyCheck) { return !safetyCheck || reloadAllowed; }
        @Override public PapiCommandBehavior.PlayerRef senderPlayer() { return new FakePlayer("Self"); }
        @Override public PapiCommandBehavior.PlayerRef resolvePlayer(final String name) { return new FakePlayer(name); }
        @Override public List<String> onlinePlayerNames() { return Arrays.asList("PlayerOne", "PlayerTwo"); }
        @Override public String parsePlaceholders(final PapiCommandBehavior.PlayerRef player, final String message,
                                                  final PapiCommandBehavior.ExecutionPolicy policy) {
            lastParsedTarget = player;
            return "parsed:" + message;
        }
        @Override public String parseRelational(final PapiCommandBehavior.PlayerRef first, final PapiCommandBehavior.PlayerRef second,
                                                final String message, final PapiCommandBehavior.ExecutionPolicy policy) {
            relationalFirst = first;
            relationalSecond = second;
            return "rel:" + message;
        }
        @Override public void sendParsed(final PapiCommandBehavior.ParseMode mode, final String text) { }
        @Override public void postDump(final String dump, final PapiCommandBehavior.Callback<String> callback) {
            postedDump = dump;
            callback.complete("paste-key", null);
        }
        @Override public void registerFile(final String file, final PapiCommandBehavior.ExecutionPolicy policy,
                                           final PapiCommandBehavior.Callback<PapiCommandBehavior.Expansion> callback) {
            callback.complete(local.get(0), null);
        }
        @Override public void clearCloudCache() { }
        @Override public void refreshCloud() { }
        @Override public PapiCommandBehavior.CloudSnapshot cloudSnapshot() { return cloud; }
        @Override public void broadcast(final String text) { }
        @Override public void dispatch(final String command) { dispatched = command; }
    }

    private static PapiCommandBehavior.CloudSnapshot cloud() {
        final PapiCommandBehavior.CloudVersion one = new PapiCommandBehavior.CloudVersion("1.0", "old", "url1", true);
        final PapiCommandBehavior.CloudVersion two = new PapiCommandBehavior.CloudVersion("2.0", "latest", "url2", true);
        final PapiCommandBehavior.CloudExpansion demo = new PapiCommandBehavior.CloudExpansion("Demo", "Author",
                "2.0", "now", true, true, Collections.singletonList("bar"), Arrays.asList(one, two));
        final PapiCommandBehavior.CloudExpansion other = new PapiCommandBehavior.CloudExpansion("Other", "Author",
                "1.0", "yesterday", false, false, Collections.singletonList("baz"), Collections.singletonList(one));
        final PapiCommandBehavior.CloudExpansion beta = new PapiCommandBehavior.CloudExpansion("Beta", "B",
                "1.0", "today", false, false, Collections.singletonList("%beta_baz%"), Collections.singletonList(one));
        return new PapiCommandBehavior.CloudSnapshot(Arrays.asList(demo, other, beta), new HashSet<>(Arrays.asList("Author", "B")));
    }
}
