package me.clip.placeholderapi.velocity;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.util.ProxyVersion;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceholderVelocityCommandTest {
    @Test
    void commandEntryUsesSharedParseSemanticsForContextlessSource() {
        final List<Component> messages = new ArrayList<>();
        final CommandSource source = source(messages, true);
        final ProxyServer proxy = proxyServer();
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        api.register(new VelocityPlaceholderExpansion() {
            @Override public String getIdentifier() { return "test"; }
            @Override public String onRequest(final com.velocitypowered.api.proxy.Player player, final String parameters) {
                return player == null ? "contextless" : "player";
            }
        });

        new PlaceholderVelocityCommand(proxy, api).execute(invocation(source, "papi", "parse", "--null", "value=%test_ok%"));

        assertEquals(1, messages.size());
        assertTrue(messages.get(0).toString().contains("value=contextless"));
    }

    @Test
    void commandEntryKeepsPermissionAndEmptyArgumentHandling() {
        final List<Component> deniedMessages = new ArrayList<>();
        new PlaceholderVelocityCommand(proxyServer(), new VelocityPlaceholderAPI())
                .execute(invocation(source(deniedMessages, false), "placeholderapi", "version"));
        assertEquals(1, deniedMessages.size());
        assertTrue(deniedMessages.get(0).toString().contains("permission"));

        final List<Component> helpMessages = new ArrayList<>();
        new PlaceholderVelocityCommand(proxyServer(), new VelocityPlaceholderAPI())
                .execute(invocation(source(helpMessages, true), "papi"));
        assertEquals(1, helpMessages.size());
        assertTrue(helpMessages.get(0).toString().contains("/papi parse"));
    }

    @Test
    void commandEntryResolvesMeFromAPlayerSource() {
        final List<Component> messages = new ArrayList<>();
        final Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(),
                new Class<?>[]{Player.class}, (proxy, method, args) -> {
                    if ("hasPermission".equals(method.getName())) return true;
                    if ("getUsername".equals(method.getName())) return "PlayerOne";
                    if ("sendMessage".equals(method.getName()) && args != null && args.length == 1
                            && args[0] instanceof Component) messages.add((Component) args[0]);
                    return null;
                });
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        api.register(new VelocityPlaceholderExpansion() {
            @Override public String getIdentifier() { return "test"; }
            @Override public String onRequest(final Player context, final String parameters) {
                return context == player ? context.getUsername() : "wrong-context";
            }
        });

        new PlaceholderVelocityCommand(proxyServer(), api).execute(invocation(player, "papi", "parse", "me", "%test_name%"));

        assertEquals(1, messages.size());
        assertTrue(messages.get(0).toString().contains("PlayerOne"));
    }

    @Test
    void suggestionsUseSharedParseCompletionAndHideUnavailableCloudCommands() {
        final PlaceholderVelocityCommand command = new PlaceholderVelocityCommand(proxyServer(), new VelocityPlaceholderAPI());
        final CommandSource source = source(new ArrayList<>(), true);
        final List<String> root = command.suggest(invocation(source, "papi", ""));
        assertTrue(root.contains("parse"));
        assertTrue(!root.contains("ecloud"));

        final List<String> targets = command.suggest(invocation(source, "papi", "parse", ""));
        assertTrue(targets.contains("--null"));
    }

    private static SimpleCommand.Invocation invocation(final CommandSource source, final String alias,
                                                       final String... arguments) {
        return (SimpleCommand.Invocation) Proxy.newProxyInstance(SimpleCommand.Invocation.class.getClassLoader(),
                new Class<?>[]{SimpleCommand.Invocation.class}, (proxy, method, args) -> {
                    if ("source".equals(method.getName())) return source;
                    if ("alias".equals(method.getName())) return alias;
                    if ("arguments".equals(method.getName())) return arguments;
                    return null;
                });
    }

    private static CommandSource source(final List<Component> messages, final boolean permitted) {
        return (CommandSource) Proxy.newProxyInstance(CommandSource.class.getClassLoader(),
                new Class<?>[]{CommandSource.class}, (proxy, method, args) -> {
                    if ("hasPermission".equals(method.getName())) {
                        return permitted && ("placeholderapi.version".equals(args[0])
                                || "placeholderapi.help".equals(args[0]) || "placeholderapi.parse".equals(args[0]));
                    }
                    if ("sendMessage".equals(method.getName()) && args != null && args.length == 1
                            && args[0] instanceof Component) {
                        messages.add((Component) args[0]);
                    }
                    if ("toString".equals(method.getName())) return "test-source";
                    return null;
                });
    }

    private static SimpleCommand.Invocation invocation(final Player source, final String alias, final String... arguments) {
        return (SimpleCommand.Invocation) Proxy.newProxyInstance(SimpleCommand.Invocation.class.getClassLoader(),
                new Class<?>[]{SimpleCommand.Invocation.class}, (proxy, method, args) -> {
                    if ("source".equals(method.getName())) return source;
                    if ("alias".equals(method.getName())) return alias;
                    if ("arguments".equals(method.getName())) return arguments;
                    return null;
                });
    }

    private static ProxyServer proxyServer() {
        return (ProxyServer) Proxy.newProxyInstance(ProxyServer.class.getClassLoader(),
                new Class<?>[]{ProxyServer.class}, (proxy, method, args) -> {
                    if ("getPlayer".equals(method.getName())) return Optional.empty();
                    if ("getAllPlayers".equals(method.getName())) return Collections.emptyList();
                    if ("getVersion".equals(method.getName())) return new ProxyVersion("Velocity", "test", "4.4.1");
                    if ("toString".equals(method.getName())) return "test-proxy";
                    return null;
                });
    }
}
