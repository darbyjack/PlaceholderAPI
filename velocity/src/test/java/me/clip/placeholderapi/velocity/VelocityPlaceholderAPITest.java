package me.clip.placeholderapi.velocity;

import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VelocityPlaceholderAPITest {
    @Test
    void stringAndBracketParsingUseTheSharedParserAndKeepNullUnresolved() {
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        api.register(expansion("test", (player, params) -> params.toUpperCase(java.util.Locale.ROOT)));

        assertEquals("ok VALUE %missing_x% {missing_x}", api.setPlaceholders(null, "ok %TEST_value% %missing_x% {missing_x}"));
        assertEquals("ok VALUE {missing_x}", api.setBracketPlaceholders(null, "ok {TEST_value} {missing_x}"));
        assertEquals("NO_SEPARATOR", api.setPlaceholders(null, "%test_no_separator%"));
    }

    @Test
    void registrationIsCaseInsensitiveAndCanBeUnregisteredByIdentity() {
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        final VelocityPlaceholderExpansion first = expansion("Test", (player, params) -> "first");
        final VelocityPlaceholderExpansion second = expansion("test", (player, params) -> "second");

        assertTrue(api.register(first));
        assertFalse(api.register(second));
        assertSame(first, api.getExpansion("TEST"));
        assertFalse(api.unregister(second));
        assertTrue(api.unregister(first));
        assertEquals("%test_value%", api.setPlaceholders(null, "%test_value%"));
    }

    @Test
    void nativeComponentResultsKeepStylesAndAreNotParsedAgain() {
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        final Component nativeValue = Component.text("%test_again%", NamedTextColor.RED);
        class ComponentExpansion extends VelocityPlaceholderExpansion implements VelocityComponentPlaceholderProvider {
            @Override public String getIdentifier() { return "test"; }
            @Override public String onRequest(final Player player, final String parameters) { return "string"; }
            @Override public Component onComponentRequest(final Player player, final String parameters) { return nativeValue; }
        }
        api.register(new ComponentExpansion());

        final Component result = api.setPlaceholders(null, Component.text("before %test_value% after", NamedTextColor.GOLD));
        final List<Component> nodes = flatten(result);
        assertTrue(nodes.stream().anyMatch(node -> node instanceof TextComponent && ((TextComponent) node).content().equals("%test_again%")));
        assertTrue(nodes.stream().anyMatch(node -> node.style().color() != null && node.style().color().equals(NamedTextColor.RED)));
        assertTrue(nodes.stream().anyMatch(node -> node.style().color() != null && node.style().color().equals(NamedTextColor.GOLD)));
    }

    @Test
    void componentsWithoutTokensAreReturnedUnchanged() {
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        final Component input = Component.translatable("chat.type.text", Component.text("literal"));
        assertEquals(input, api.setPlaceholders(null, input));
    }

    @Test
    void componentReplacementVisitsTranslatableArgumentsAndHoverText() {
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        api.register(expansion("test", (player, params) -> params));
        final Component input = Component.translatable("chat.type.text", Component.text("%test_argument%"))
                .hoverEvent(HoverEvent.showText(Component.text("hover %test_value%")));

        final Component result = api.setPlaceholders(null, input);

        assertTrue(result.toString().contains("argument"));
        assertTrue(result.toString().contains("hover "));
        assertTrue(result.toString().contains("content='value'"));
        assertFalse(result.toString().contains("test_value"));
    }

    @Test
    void relationalCallbacksRequireARegisteredRelationalExpansion() {
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        class RelationalExpansion extends VelocityPlaceholderExpansion implements VelocityRelationalPlaceholderExpansion {
            @Override public String getIdentifier() { return "relation"; }
            @Override public String onRequest(final Player player, final String parameters) { return null; }
            @Override public String onRelationalRequest(final Player first, final Player second, final String parameters) {
                return parameters + "-related";
            }
        }
        api.register(new RelationalExpansion());
        final Player first = player();
        final Player second = player();
        assertEquals("yes-related %rel_unknown_yes%", api.setRelationalPlaceholders(first, second,
                "%rel_relation_yes% %rel_unknown_yes%"));
    }

    private static VelocityPlaceholderExpansion expansion(final String identifier, final Resolver resolver) {
        return new VelocityPlaceholderExpansion() {
            @Override public String getIdentifier() { return identifier; }
            @Override public String onRequest(final Player player, final String parameters) {
                return resolver.resolve(player, parameters);
            }
        };
    }

    private static List<Component> flatten(final Component component) {
        final List<Component> nodes = new ArrayList<>();
        nodes.add(component);
        for (final Component child : component.children()) nodes.addAll(flatten(child));
        return nodes;
    }

    private static Player player() {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> "getUsername".equals(method.getName()) ? "PlayerOne" : null);
    }

    private interface Resolver { String resolve(Player player, String parameters); }
}
