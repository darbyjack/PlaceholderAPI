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

package me.clip.placeholderapi.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceholderCommandRouterTest {

    @Test
    void routesUnknownAndDeniedAliasThroughTheRootCommand() {
        final List<String> messages = new ArrayList<>();
        final CommandSender sender = sender(false, messages);
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null);
        final Command command = new TestCommand();

        assertTrue(router.onCommand(sender, command, "papi", new String[]{"Missing"}));
        assertEquals("§cUnknown command §7missing", messages.get(0));

        assertTrue(router.onCommand(sender, command, "papi", new String[]{"parserel"}));
        assertEquals("§cYou do not have permission to do this!", messages.get(1));
    }

    @Test
    void helpDispatchStillUsesTheNativeBukkitPresentation() {
        final List<String> messages = new ArrayList<>();
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null, new FakeOperations());
        assertTrue(router.onCommand(sender(Collections.singleton("placeholderapi.help"), messages),
                new TestCommand(), "papi", new String[]{"help"}));
        assertTrue(messages.get(0).startsWith("§b§lPlaceholderAPI §8- §7Help Menu §8- §7(§funknown§7)"));
    }

    @Test
    void emptyRootInvocationKeepsTheUnrestrictedVersionFallback() {
        final List<String> messages = new ArrayList<>();
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null, new FakeOperations());
        assertTrue(router.onCommand(sender(Collections.<String>emptySet(), messages),
                new TestCommand(), "papi", new String[0]));
        assertTrue(messages.get(0).startsWith("§b§lPlaceholderAPI §7(§ftest§7)"));
    }

    @Test
    void filtersRootCompletionsByPermissionAndCaseInsensitivePrefix() {
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null);
        final List<String> suggestions = router.onTabComplete(sender(true, new ArrayList<>()),
                new TestCommand(), "papi", new String[]{"PA"});

        assertEquals("parse", suggestions.get(0));
        assertTrue(suggestions.contains("parserel"));
        assertTrue(router.onTabComplete(sender(false, new ArrayList<>()),
                new TestCommand(), "papi", new String[]{"PA"}).isEmpty());
    }

    @Test
    void dispatchUsesSharedPermissionBeforeUnknownEcloudChild() {
        final List<String> messages = new ArrayList<>();
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null, new FakeOperations());
        router.onCommand(sender(Collections.singleton("placeholderapi.ecloud.info"), messages),
                new TestCommand(), "papi", new String[]{"ecloud", "mystery"});
        assertEquals("§cYou do not have permission to do this!", messages.get(0));

        messages.clear();
        router.onCommand(sender(Collections.singleton("placeholderapi.ecloud"), messages),
                new TestCommand(), "papi", new String[]{"ecloud", "mystery"});
        assertEquals("§cUnknown command §7ecloud mystery", messages.get(0));
    }

    @Test
    void rendersImmediateEcloudOutcomesExactlyOnce() {
        final List<String> messages = new ArrayList<>();
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null, new FakeOperations());
        final Command command = new TestCommand();
        final CommandSender allowed = sender(Collections.singleton("placeholderapi.ecloud"), messages);

        router.onCommand(allowed, command, "papi", new String[]{"ecloud"});
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).contains("eCloud Help Menu"));

        messages.clear();
        router.onCommand(allowed, command, "papi", new String[]{"ecloud", "status"});
        assertEquals(1, messages.size());

        messages.clear();
        router.onCommand(allowed, command, "papi", new String[]{"ecloud", "list", "all"});
        assertEquals(1, messages.size());

        messages.clear();
        router.onCommand(allowed, command, "papi", new String[]{"ecloud", "info", "Demo_Cloud"});
        assertEquals(1, messages.size());

        messages.clear();
        router.onCommand(allowed, command, "papi", new String[]{"ecloud", "info"});
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).contains("specify the name"));

        messages.clear();
        router.onCommand(allowed, command, "papi", new String[]{"ecloud", "mystery"});
        assertEquals(1, messages.size());
        assertEquals("§cUnknown command §7ecloud mystery", messages.get(0));
    }

    @Test
    void rendersSynchronousAndDeferredDownloadCallbacksExactlyOnce() {
        final List<String> messages = new ArrayList<>();
        final FakeOperations operations = new FakeOperations();
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null, operations);
        final CommandSender allowed = sender(Collections.singleton("placeholderapi.ecloud"), messages);

        router.onCommand(allowed, new TestCommand(), "papi", new String[]{"ecloud", "download", "Demo_Cloud"});
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).contains("Successfully downloaded expansion"));

        messages.clear();
        operations.deferDownload = true;
        router.onCommand(allowed, new TestCommand(), "papi", new String[]{"ecloud", "download", "Demo_Cloud"});
        assertTrue(messages.isEmpty());
        operations.completeDownload(new PapiCommandBehavior.TransferResult("demo.jar"), null);
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).contains("Successfully downloaded expansion"));

        messages.clear();
        router.onCommand(allowed, new TestCommand(), "papi", new String[]{"ecloud", "download", "Demo_Cloud"});
        operations.completeDownload(null, new IllegalStateException("offline"));
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).contains("Failed to download expansion"));
    }

    @Test
    void batchesSynchronousAndDeferredUpdateCallbacksOnceAndRendersImmediateErrors() {
        final List<String> messages = new ArrayList<>();
        final FakeOperations operations = new FakeOperations();
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null, operations);
        final Command command = new TestCommand();
        final CommandSender allowed = sender(Collections.singleton("placeholderapi.ecloud"), messages);

        router.onCommand(allowed, command, "papi", new String[]{"ecloud", "update", "all"});
        assertEquals(3, messages.size());
        assertTrue(messages.get(0).startsWith("§aUpdating expansions:"));
        assertTrue(messages.get(1).contains("Successfully downloaded updates"));

        messages.clear();
        operations.deferUpdate = true;
        router.onCommand(allowed, command, "papi", new String[]{"ecloud", "update", "all"});
        assertEquals(1, messages.size());
        operations.completeUpdate(new PapiCommandBehavior.TransferResult("demo.jar"), null);
        assertEquals(3, messages.size());
        assertTrue(messages.get(1).contains("Successfully downloaded updates"));

        messages.clear();
        operations.deferUpdate = false;
        router.onCommand(allowed, command, "papi", new String[]{"ecloud", "update"});
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).contains("define 'all'"));

        messages.clear();
        operations.deferUpdate = true;
        router.onCommand(allowed, command, "papi", new String[]{"ecloud", "update", "all"});
        assertEquals(1, messages.size());
        operations.completeUpdate(null, new IllegalStateException("offline"));
        assertEquals(2, messages.size());
        assertTrue(messages.get(1).contains("Failed to update expansions"));
    }

    @Test
    void updateStartMessagePrecedesAConcurrentLastCallback() throws InterruptedException {
        final List<String> messages = Collections.synchronizedList(new ArrayList<>());
        final FakeOperations operations = new FakeOperations();
        operations.deferUpdate = true;
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null, operations);
        final CountDownLatch startMessageEntered = new CountDownLatch(1);
        final CountDownLatch allowStartMessageReturn = new CountDownLatch(1);
        final AtomicReference<Throwable> commandFailure = new AtomicReference<>();
        final CommandSender sender = (CommandSender) Proxy.newProxyInstance(CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("hasPermission")) return true;
                    if (method.getName().equals("sendMessage")) {
                        final String message = (String) arguments[0];
                        if (message.startsWith("§aUpdating expansions:")) {
                            startMessageEntered.countDown();
                            if (!allowStartMessageReturn.await(5, TimeUnit.SECONDS))
                                throw new AssertionError("start message was not released");
                        }
                        messages.add(message);
                        return null;
                    }
                    return null;
                });
        final Thread commandThread = new Thread(() -> {
            try {
                router.onCommand(sender, new TestCommand(), "papi", new String[]{"ecloud", "update", "all"});
            } catch (final Throwable failure) {
                commandFailure.set(failure);
            }
        });

        commandThread.start();
        assertTrue(startMessageEntered.await(5, TimeUnit.SECONDS));
        operations.completeUpdate(new PapiCommandBehavior.TransferResult("demo.jar"), null);
        assertTrue(messages.isEmpty());
        allowStartMessageReturn.countDown();
        commandThread.join(5000);

        assertTrue(!commandThread.isAlive());
        assertTrue(commandFailure.get() == null);
        assertEquals(3, messages.size());
        assertTrue(messages.get(0).startsWith("§aUpdating expansions:"));
        assertTrue(messages.get(1).contains("Successfully downloaded updates"));
    }

    @Test
    void routesParseAndEcloudCompletionThroughSharedBehavior() {
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null, new FakeOperations());
        final Command command = new TestCommand();
        final CommandSender allowed = sender(new HashSet<>(Arrays.asList("placeholderapi.parse", "placeholderapi.ecloud")), new ArrayList<>());

        assertEquals(Arrays.asList("%demo_one%", "%demo_two%"), router.onTabComplete(allowed, command, "papi",
                new String[]{"parse", "PlayerOne", "%demo_"}));
        assertEquals(Collections.singletonList("PlayerTwo"), router.onTabComplete(allowed, command, "papi",
                new String[]{"parserel", "PlayerOne", "PlayerT"}));
        assertEquals(Collections.singletonList("info"), router.onTabComplete(allowed, command, "papi",
                new String[]{"ecloud", "in"}));
        assertEquals(Collections.singletonList("Demo_Cloud"), router.onTabComplete(allowed, command, "papi",
                new String[]{"ecloud", "info", "D"}));
    }

    @Test
    void executesRootParseAndEcloudEffectsOnceThroughOperationsPort() {
        final FakeOperations operations = new FakeOperations();
        final PlaceholderCommandRouter router = new PlaceholderCommandRouter(null, operations);
        final Command command = new TestCommand();
        final List<String> messages = new ArrayList<>();

        router.onCommand(sender(Collections.singleton("placeholderapi.list"), messages), command, "papi",
                new String[]{"list"});
        assertEquals(1, operations.localExpansionReads);

        router.onCommand(sender(Collections.singleton("placeholderapi.parse"), messages), command, "papi",
                new String[]{"parse", "PlayerOne", "hello"});
        assertEquals(1, operations.parseCalls);
        assertEquals(1, operations.parsedSends);

        router.onCommand(sender(Collections.singleton("placeholderapi.ecloud"), messages), command, "papi",
                new String[]{"ecloud", "clear"});
        assertEquals(1, operations.cloudClears);

        router.onCommand(sender(Collections.singleton("placeholderapi.ecloud"), messages), command, "papi",
                new String[]{"ecloud", "update", "all"});
        assertEquals(1, operations.cloudUpdates);
        assertTrue(messages.get(messages.size() - 1).contains("Registered expansions:"));
    }

    private static CommandSender sender(final boolean permission, final List<String> messages) {
        return sender(permission ? Collections.singleton("placeholderapi.*") : Collections.<String>emptySet(), messages);
    }

    private static CommandSender sender(final java.util.Set<String> permissions, final List<String> messages) {
        return (CommandSender) Proxy.newProxyInstance(CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("hasPermission")) {
                        final String requested = String.valueOf(arguments[0]);
                        return permissions.contains(requested) || permissions.contains("placeholderapi.*")
                                || permissions.contains("placeholderapi.ecloud") && requested.startsWith("placeholderapi.ecloud.");
                    }
                    if (method.getName().equals("sendMessage")) {
                        messages.add((String) arguments[0]);
                        return null;
                    }
                    if (method.getName().equals("getName")) {
                        return "test";
                    }
                    if (method.getName().equals("toString")) {
                        return "test";
                    }
                    return null;
                });
    }

    private static final class FakeOperations implements PapiCommandBehavior.Operations, PapiCommandBehavior.CloudTransfer {
        private int localExpansionReads;
        private int parseCalls;
        private int parsedSends;
        private int cloudClears;
        private int cloudUpdates;
        private boolean deferDownload;
        private boolean deferUpdate;
        private PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> pendingDownload;
        private PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> pendingUpdate;
        @Override public PapiCommandBehavior.PluginInfo pluginInfo() { return new PapiCommandBehavior.PluginInfo("test", "Bukkit", "server", "8"); }
        @Override public List<PapiCommandBehavior.Expansion> localExpansions() { localExpansionReads++; return Collections.singletonList(new PapiCommandBehavior.Expansion("demo", "Demo", "Author", "1", null, true, Arrays.asList("%demo_one%", "%demo_two%"))); }
        @Override public List<String> expansionFiles() { return Collections.emptyList(); }
        @Override public boolean unregister(final String id) { return false; }
        @Override public boolean reloadConfiguration(final boolean safetyCheck) { return false; }
        @Override public PapiCommandBehavior.PlayerRef senderPlayer() { return null; }
        @Override public PapiCommandBehavior.PlayerRef resolvePlayer(final String name) { return new PapiCommandBehavior.PlayerRef() { public String getName() { return name; } public boolean isOnline() { return true; } }; }
        @Override public List<String> onlinePlayerNames() { return Arrays.asList("PlayerOne", "PlayerTwo"); }
        @Override public String parsePlaceholders(final PapiCommandBehavior.PlayerRef player, final String message, final PapiCommandBehavior.ExecutionPolicy policy) { parseCalls++; return message; }
        @Override public String parseRelational(final PapiCommandBehavior.PlayerRef first, final PapiCommandBehavior.PlayerRef second, final String message, final PapiCommandBehavior.ExecutionPolicy policy) { return message; }
        @Override public void sendParsed(final PapiCommandBehavior.ParseMode mode, final String text) { parsedSends++; }
        @Override public void postDump(final String dump, final PapiCommandBehavior.Callback<String> callback) { }
        @Override public void registerFile(final String fileName, final PapiCommandBehavior.ExecutionPolicy policy, final PapiCommandBehavior.Callback<PapiCommandBehavior.Expansion> callback) { }
        @Override public void clearCloudCache() { cloudClears++; }
        @Override public void refreshCloud() { }
        @Override public PapiCommandBehavior.CloudSnapshot cloudSnapshot() {
            final PapiCommandBehavior.CloudVersion version = new PapiCommandBehavior.CloudVersion("1", "notes", "url", true);
            final PapiCommandBehavior.CloudExpansion expansion = new PapiCommandBehavior.CloudExpansion("Demo Cloud", "Author", "1", "today", 1L, "desc", "1", true, true, Collections.<String>emptyList(), Collections.singletonList(version));
            return new PapiCommandBehavior.CloudSnapshot(Collections.singletonList(expansion), Collections.singleton("Author"));
        }
        @Override public void broadcast(final String text) { }
        @Override public void dispatch(final String command) { }
        @Override public void download(final PapiCommandBehavior.CloudExpansion expansion, final PapiCommandBehavior.CloudVersion version, final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) {
            if (deferDownload) pendingDownload = callback;
            else callback.complete(new PapiCommandBehavior.TransferResult("demo.jar"), null);
        }
        @Override public void update(final PapiCommandBehavior.CloudExpansion expansion, final PapiCommandBehavior.CloudVersion version, final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) {
            cloudUpdates++;
            if (deferUpdate) pendingUpdate = callback;
            else callback.complete(new PapiCommandBehavior.TransferResult("demo.jar"), null);
        }
        private void completeDownload(final PapiCommandBehavior.TransferResult result, final Throwable failure) {
            pendingDownload.complete(result, failure);
            pendingDownload = null;
        }
        private void completeUpdate(final PapiCommandBehavior.TransferResult result, final Throwable failure) {
            pendingUpdate.complete(result, failure);
            pendingUpdate = null;
        }
    }

    private static final class TestCommand extends Command {
        private TestCommand() {
            super("placeholderapi");
        }

        @Override
        public boolean execute(final CommandSender sender, final String commandLabel, final String[] args) {
            return true;
        }
    }
}
