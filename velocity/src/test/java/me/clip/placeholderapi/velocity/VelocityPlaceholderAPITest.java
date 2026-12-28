package me.clip.placeholderapi.velocity;

import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.BlockNBTComponent;
import net.kyori.adventure.text.SelectorComponent;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslationArgument;
import net.kyori.adventure.text.TranslatableComponent;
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
        assertEquals("%test% %test no_separator% VALUE", api.setPlaceholders(null,
                "%test% %test no_separator% %test_value%"));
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
    void equalButDistinctExpansionCannotUnregisterRegisteredInstance() {
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        class EqualExpansion extends VelocityPlaceholderExpansion {
            @Override public String getIdentifier() { return "test"; }
            @Override public String onRequest(final Player player, final String parameters) { return "value"; }
            @Override public boolean equals(final Object other) { return other instanceof EqualExpansion; }
            @Override public int hashCode() { return 1; }
        }
        final VelocityPlaceholderExpansion registered = new EqualExpansion();
        final VelocityPlaceholderExpansion equalButDistinct = new EqualExpansion();
        assertTrue(api.register(registered));
        assertFalse(api.unregister(equalButDistinct));
        assertTrue(api.unregister(registered));
    }

    @Test
    void registrationRejectsIdentifiersTheSharedParserCannotAddress() {
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        assertFalse(api.register(expansion("two words", (player, params) -> "unreachable")));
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
        assertTrue(result.toString().contains("content='value'"), result.toString());
        assertFalse(result.toString().contains("test_value"));
    }

    @Test
    void nativeComponentsFollowSharedTokenRulesAndWalkNestedHoverEntityNames() {
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        api.register(expansion("test", (player, params) -> params));
        final Component entityName = Component.text("entity %test_name%")
                .hoverEvent(HoverEvent.showText(Component.text("nested %test_hover%")));
        final Component input = Component.text("%test% %test_value%")
                .hoverEvent(HoverEvent.showEntity(net.kyori.adventure.key.Key.key("minecraft:pig"),
                        java.util.UUID.fromString("1f278ef1-62a3-4ef9-b11a-29d5e06e5a4d"), entityName));

        final Component result = api.setPlaceholders(null, input);
        assertTrue(result.toString().contains("%test%"));
        assertTrue(result.toString().contains("content='value'"));
        assertTrue(result.toString().contains("content='name'"));
        assertTrue(result.toString().contains("content='hover'"));
        final Component whitespace = Component.text("%test no_separator%");
        assertSame(whitespace, api.setPlaceholders(null, whitespace));
    }

    @Test
    void nativeTraversalPreservesTranslationFallbackPrimitiveArgumentsAndSeparators() {
        final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();
        api.register(expansion("test", (player, params) -> params));
        final Component template = Component.translatable("test.translation")
                .arguments(TranslationArgument.numeric(42),
                        TranslationArgument.component(Component.text("%test_argument%")))
                .fallback("literal %test_fallback%")
                .append(Component.blockNBT("CustomName", BlockNBTComponent.Pos.fromString("0 0 0"))
                        .separator(Component.text("%test_nbt%")))
                .append(Component.selector("@a").separator(Component.text("%test_selector%")));

        final Component result = api.setPlaceholders(null, template);
        final TranslatableComponent translation = (TranslatableComponent) result;
        assertEquals(42, translation.arguments().get(0).value());
        assertEquals("argument", textContent(translation.arguments().get(1).asComponent()));
        assertEquals("literal %test_fallback%", translation.fallback());
        final BlockNBTComponent nbt = (BlockNBTComponent) result.children().get(0);
        final SelectorComponent selector = (SelectorComponent) result.children().get(1);
        assertEquals("nbt", textContent(nbt.separator()));
        assertEquals("selector", textContent(selector.separator()));

        final Component brackets = api.setBracketPlaceholders(null, Component.text("{test_bracket} {test}"));
        assertEquals("bracket {test}", textContent(brackets));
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

    private static String textContent(final Component component) {
        final StringBuilder result = new StringBuilder();
        if (component instanceof TextComponent) result.append(((TextComponent) component).content());
        for (final Component child : component.children()) result.append(textContent(child));
        return result.toString();
    }

    private static Player player() {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> "getUsername".equals(method.getName()) ? "PlayerOne" : null);
    }

    private interface Resolver { String resolve(Player player, String parameters); }
}
