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

package at.helpch.placeholderapi.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import com.hypixel.hytale.server.core.console.ConsoleSender;
import at.helpch.placeholderapi.commands.impl.local.CommandReload;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior;
import me.clip.placeholderapi.internal.command.CommandCatalog;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

final class PlaceholderCommandRouterTest {

    @Test
    void leavesRootOpenAndDeniesUnpermittedPlayerSubcommand() {
        AtomicReference<Message> sentMessage = new AtomicReference<>();
        CommandSender player = (CommandSender) Proxy.newProxyInstance(
                CommandSender.class.getClassLoader(), new Class<?>[]{CommandSender.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "hasPermission" -> false;
                    case "sendMessage" -> {
                        sentMessage.set((Message) arguments[0]);
                        yield null;
                    }
                    case "getUsername" -> "test-player";
                    case "getUuid" -> UUID.randomUUID();
                    case "toString" -> "test-player";
                    default -> throw new UnsupportedOperationException(method.getName());
                });

        PlaceholderCommandRouter router = new PlaceholderCommandRouter(null);
        assertTrue(router.hasPermission(player));
        assertTrue(router.hasPermission(ConsoleSender.INSTANCE));

        CommandReload reload = new CommandReload();
        assertTrue(PlaceholderCommandRouter.hasPermission(ConsoleSender.INSTANCE, reload));
        assertFalse(PlaceholderCommandRouter.hasPermission(player, reload));

        CommandContext context = new CommandContext(router, player, "papi reload");
        router.execute(context).join();

        assertNotNull(sentMessage.get());
        assertEquals("You do not have permission to do this!", sentMessage.get().getRawText());
    }

    @Test
    void tokenizesOnlyTheRootCommandAndAcceptsBothRootAliases() {
        AtomicReference<Message> sentMessage = new AtomicReference<>();
        CommandSender player = (CommandSender) Proxy.newProxyInstance(
                CommandSender.class.getClassLoader(), new Class<?>[]{CommandSender.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("sendMessage")) {
                        sentMessage.set((Message) arguments[0]);
                        return null;
                    }
                    if (method.getName().equals("hasPermission")) {
                        return false;
                    }
                    return null;
                });

        PlaceholderCommandRouter router = new PlaceholderCommandRouter(null);
        router.execute(new CommandContext(router, player, "papi   papifoo")).join();
        assertEquals("Unknown command papifoo", messageText(sentMessage.get()));

        router.execute(new CommandContext(router, player, "placeholderapi missing")).join();
        assertEquals("Unknown command missing", messageText(sentMessage.get()));
    }

    @Test
    void routesEcloudThroughSharedPermissionAndHelpPolicies() {
        AtomicReference<Message> sentMessage = new AtomicReference<>();
        CommandSender player = (CommandSender) Proxy.newProxyInstance(
                CommandSender.class.getClassLoader(), new Class<?>[]{CommandSender.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "sendMessage" -> { sentMessage.set((Message) arguments[0]); yield null; }
                    case "hasPermission" -> false;
                    case "getUsername" -> "test-player";
                    case "toString" -> "test-player";
                    default -> null;
                });

        PlaceholderCommandRouter router = new PlaceholderCommandRouter(null);
        router.execute(new CommandContext(router, player, "papi ecloud status")).join();
        assertEquals("You do not have permission to do this!", messageText(sentMessage.get()));

        router.execute(new CommandContext(router, player, "papi ecloud missing")).join();
        assertEquals("You do not have permission to do this!", messageText(sentMessage.get()));

        router.execute(new CommandContext(router, sender(Set.of("placeholderapi.ecloud"), sentMessage),
                "papi ecloud status")).join();
        assertEquals("You do not have permission to do this!", messageText(sentMessage.get()));

        CommandSender allowed = sender(Set.of("placeholderapi.ecloud.*"), sentMessage);
        router.execute(new CommandContext(router, allowed, "papi ecloud missing")).join();
        assertEquals("Unknown command ecloud missing", messageText(sentMessage.get()));

        router.execute(new CommandContext(router, allowed, "papi ecloud")).join();
        assertTrue(messageText(sentMessage.get()).contains("eCloud Help Menu"));
        assertEquals(PapiCommandBehavior.ExecutionPolicy.SENDER_EXECUTOR,
                HytaleCommandBehavior.capabilities(player).parsePolicy());
        assertTrue(HytaleCommandBehavior.capabilities(player).isTransferAvailable());
        assertFalse(HytaleCommandBehavior.capabilities(player).isCompletionAvailable());
    }

    @Test
    void sharedCompletionUsesParserelAliasWhileNativeCompletionRemainsDisabled() {
        PapiCommandBehavior.Operations operations = (PapiCommandBehavior.Operations) Proxy.newProxyInstance(
                PapiCommandBehavior.Operations.class.getClassLoader(),
                new Class<?>[]{PapiCommandBehavior.Operations.class},
                (proxy, method, arguments) -> method.getName().equals("onlinePlayerNames")
                        ? List.of("PlayerOne", "PlayerTwo") : null);
        PapiCommandBehavior.Capabilities sharedCompletion = new PapiCommandBehavior.Capabilities(
                CommandCatalog.Profile.HYTALE, true, false, false, true, true, permission -> true, null);

        assertEquals(List.of("PlayerTwo"), PapiCommandBehavior.complete("parse", "parserel",
                List.of("PlayerOne", "PlayerT"), sharedCompletion, operations));
        assertFalse(HytaleCommandBehavior.capabilities(ConsoleSender.INSTANCE).isCompletionAvailable());
    }

    @Test
    void sharedAdapterOwnsRootAndEcloudLookupAndRunsEachOperationOnce() {
        AtomicReference<Message> sentMessage = new AtomicReference<>();
        AtomicInteger localReads = new AtomicInteger();
        AtomicInteger cloudReads = new AtomicInteger();
        PapiCommandBehavior.Expansion local = new PapiCommandBehavior.Expansion(
                "alpha", "Alpha", "Author", "1.2", null, true, List.of("alpha_value"));
        PapiCommandBehavior.CloudExpansion cloud = new PapiCommandBehavior.CloudExpansion(
                "Alpha", "Author", "1.2", "1 day", true, true, List.of("alpha_value"),
                List.of(new PapiCommandBehavior.CloudVersion("1.2", "notes", "https://example.test", true)));
        PapiCommandBehavior.Operations operations = (PapiCommandBehavior.Operations) Proxy.newProxyInstance(
                PapiCommandBehavior.Operations.class.getClassLoader(),
                new Class<?>[]{PapiCommandBehavior.Operations.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "localExpansions" -> { localReads.incrementAndGet(); yield List.of(local); }
                    case "cloudSnapshot" -> {
                        cloudReads.incrementAndGet();
                        yield new PapiCommandBehavior.CloudSnapshot(List.of(cloud), Set.of("Author"));
                    }
                    default -> null;
                });

        CommandSender infoSender = sender(Set.of("placeholderapi.info"), sentMessage);
        PlaceholderCommandRouter root = new PlaceholderCommandRouter(null,
                currentSender -> new HytaleCommandAdapter(null, currentSender, operations, null));
        CommandSender deniedRootSender = sender(Set.of(), sentMessage);
        root.execute(new CommandContext(root, deniedRootSender, "papi info alpha")).join();
        assertEquals("You do not have permission to do this!", messageText(sentMessage.get()));
        assertEquals(0, localReads.get());
        root.execute(new CommandContext(root, infoSender, "papi info alpha")).join();
        assertEquals(1, localReads.get());
        assertTrue(messageText(sentMessage.get()).contains("Alpha"));

        CommandSender ecloudSender = sender(Set.of("placeholderapi.ecloud.*"), sentMessage);
        PlaceholderCommandRouter ecloud = new PlaceholderCommandRouter(null,
                currentSender -> new HytaleCommandAdapter(null, currentSender, operations, null));
        ecloud.execute(new CommandContext(ecloud, deniedRootSender, "papi ecloud missing")).join();
        assertEquals("You do not have permission to do this!", messageText(sentMessage.get()));
        assertEquals(0, cloudReads.get());
        ecloud.execute(new CommandContext(ecloud, ecloudSender, "papi ecloud status")).join();
        assertEquals(1, cloudReads.get());
        assertTrue(messageText(sentMessage.get()).contains("1 expansions available"));

        ecloud.execute(new CommandContext(ecloud, ecloudSender, "papi ecloud list all")).join();
        assertEquals(2, cloudReads.get());
        assertTrue(messageText(sentMessage.get()).contains("Alpha"));
    }

    private static CommandSender sender(final Set<String> permissions, final AtomicReference<Message> sentMessage) {
        return (CommandSender) Proxy.newProxyInstance(CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "hasPermission" -> permissions.contains(arguments[0]);
                    case "sendMessage" -> { sentMessage.set((Message) arguments[0]); yield null; }
                    case "getUsername" -> "test-player";
                    case "getUuid" -> UUID.randomUUID();
                    case "toString" -> "test-player";
                    default -> null;
                });
    }

    private static String messageText(final Message message) {
        String text = message.getRawText();
        for (final Message child : message.getChildren()) {
            text += messageText(child);
        }
        return text;
    }
}
