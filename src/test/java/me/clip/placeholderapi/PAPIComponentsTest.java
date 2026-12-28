package me.clip.placeholderapi;

import me.clip.placeholderapi.expansion.ComponentPlaceholderProvider;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.clip.placeholderapi.expansion.Relational;
import me.clip.placeholderapi.replacer.ComponentReplacer;
import me.clip.placeholderapi.replacer.ExactReplacer;
import me.clip.placeholderapi.replacer.RelationalExactReplacer;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.BlockNBTComponent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.SelectorComponent;
import net.kyori.adventure.text.TranslationArgument;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import org.bukkit.OfflinePlayer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PAPIComponentsTest {
    private static final Pattern PERCENT = Pattern.compile("[%]([^%]+)[%]");
    private static final Pattern BRACKET = Pattern.compile("[{]([^{}]+)[}]");

    @Test
    void nativeProviderReplacesOnlyMatchedTextAndPreservesAdventureData() {
        final List<String> receivedParams = new ArrayList<>();
        final Component output = Component.text("<icon>").color(NamedTextColor.AQUA)
                .clickEvent(ClickEvent.runCommand("/native"))
                .hoverEvent(HoverEvent.showEntity(Key.key("minecraft", "pig"),
                        UUID.fromString("00000000-0000-0000-0000-000000000002"),
                        Component.text("%native_nested%")))
                .append(Component.text("%native_child%").color(NamedTextColor.BLUE));
        final NativeExpansion expansion = new NativeExpansion() {
            @Override
            public Component onComponentRequest(final OfflinePlayer player, final String params) {
                receivedParams.add(params);
                return output;
            }
        };

        final Component nbt = Component.blockNBT("CustomName", BlockNBTComponent.Pos.fromString("0 0 0"));
        final Component selector = Component.selector("@a")
                .separator(Component.text("%native_separator%"));
        final Component template = Component.text("Before %native_icon_name% after")
                .color(NamedTextColor.GOLD)
                .font(Key.key("test", "font"))
                .insertion("inserted")
                .clickEvent(ClickEvent.runCommand("/keep %native_icon_name%"))
                .hoverEvent(HoverEvent.showText(Component.text("hover text")))
                .append(Component.translatable("test.key")
                        .arguments(TranslationArgument.numeric(7),
                                TranslationArgument.component(Component.text("%native_icon_label%")))
                        .fallback("test fallback"))
                .append(nbt)
                .append(selector);

        final Component result = replace(template, PERCENT, new ExactReplacer('%', '%'), expansion);

        assertEquals(Arrays.asList("icon_name", "icon_label", "separator"), receivedParams);
        assertEquals(NamedTextColor.GOLD, result.color());
        assertEquals(Key.key("test", "font"), result.font());
        assertEquals("inserted", result.insertion());
        assertEquals(ClickEvent.runCommand("/keep %native_icon_name%"), result.clickEvent());
        assertEquals(template.hoverEvent(), result.hoverEvent());
        assertEquals("Before <icon>%native_child% after", textContent(result));
        assertEquals(output.children(), findText(result, "<icon>").children());
        assertEquals(output.hoverEvent(), findText(result, "<icon>").hoverEvent());
        assertEquals(NamedTextColor.AQUA, findText(result, "<icon>").color());

        final Component translated = result.children().stream()
                .filter(child -> child instanceof net.kyori.adventure.text.TranslatableComponent)
                .findFirst().orElseThrow(AssertionError::new);
        assertTrue(translated instanceof net.kyori.adventure.text.TranslatableComponent);
        assertEquals("test fallback", ((net.kyori.adventure.text.TranslatableComponent) translated).fallback());
        final net.kyori.adventure.text.TranslatableComponent translatable =
                (net.kyori.adventure.text.TranslatableComponent) translated;
        assertEquals(7, translatable.arguments().get(0).asTranslationArgument().value());
        assertEquals("<icon>", ((net.kyori.adventure.text.TextComponent)
                translatable.arguments().get(1).asComponent()).content());
        assertTrue(result.children().contains(nbt));
        final SelectorComponent resultSelector = (SelectorComponent) result.children().stream()
                .filter(child -> child instanceof SelectorComponent)
                .findFirst().orElseThrow(AssertionError::new);
        assertEquals("<icon>%native_child%", textContent(resultSelector.separator()));
        assertEquals(output.clickEvent(), findText(result, "<icon>").clickEvent());
    }

    @Test
    void nullNativeResultLeavesTokenAndLegacyStringExpansionStillWorks() {
        final NativeExpansion unresolved = new NativeExpansion() {
            @Override
            public Component onComponentRequest(final OfflinePlayer player, final String params) {
                return null;
            }
        };
        final Component result = replace(Component.text("%native_missing%"), PERCENT,
                new ExactReplacer('%', '%'), unresolved);
        assertEquals("%native_missing%", ((net.kyori.adventure.text.TextComponent) result).content());

        final LegacyExpansion legacyOnly = new LegacyExpansion() {
            @Override
            public String onRequest(final OfflinePlayer player, final String params) {
                return "legacy:" + params;
            }
        };
        final Component legacyResult = replace(Component.text("%legacy_old_api%"), PERCENT,
                new ExactReplacer('%', '%'), legacyOnly);
        assertEquals("legacy:old_api", ((net.kyori.adventure.text.TextComponent) legacyResult).content());
    }

    @Test
    void nativeAndLegacyProvidersCanShareOneTemplate() {
        final NativeExpansion nativeExpansion = new NativeExpansion();
        final LegacyExpansion legacyExpansion = new LegacyExpansion() {
            @Override
            public String getIdentifier() {
                return "legacy";
            }

            @Override
            public String onRequest(final OfflinePlayer player, final String params) {
                return "legacy:" + params;
            }
        };

        final Component result = PAPIComponents.replaceComponents(null,
                Component.text("%native_icon% / %legacy_name%"), PERCENT,
                new ExactReplacer('%', '%'), null,
                identifier -> "native".equalsIgnoreCase(identifier) ? nativeExpansion
                        : "legacy".equalsIgnoreCase(identifier) ? legacyExpansion : null);

        assertEquals("component / legacy:name", textContent(result));
    }

    @Test
    void explicitDeserializerComponentsAreInsertedWithoutFlattening() {
        final LegacyExpansion expansion = new LegacyExpansion() {
            @Override
            public String onRequest(final OfflinePlayer player, final String params) {
                return params;
            }
        };
        final Component result = PAPIComponents.replaceComponents(null,
                Component.text("prefix %legacy_value% suffix"), PERCENT,
                new ExactReplacer('%', '%'), value -> Component.text(value)
                        .clickEvent(ClickEvent.runCommand("/decoded")),
                identifier -> expansion.getIdentifier().equalsIgnoreCase(identifier) ? expansion : null);

        assertEquals("prefix value suffix", textContent(result));
        assertEquals(ClickEvent.runCommand("/decoded"), findText(result, "value").clickEvent());
    }

    @Test
    void bracketSyntaxPassesTheSameParamsAndDoesNotReparseNativeOutput() {
        final NativeExpansion expansion = new NativeExpansion() {
            @Override
            public Component onComponentRequest(final OfflinePlayer player, final String params) {
                return Component.text("%native_nested% " + params);
            }
        };

        final Component result = replace(Component.text("{native_two_words}"), BRACKET,
                new ExactReplacer('{', '}'), expansion);

        assertEquals("%native_nested% two_words", ((net.kyori.adventure.text.TextComponent) result).content());
    }

    @Test
    void providerCanReenterComponentResolution() {
        final int[] calls = {0};
        final NativeExpansion expansion = new NativeExpansion() {
            @Override
            public Component onComponentRequest(final OfflinePlayer player, final String params) {
                calls[0]++;
                if ("outer".equals(params)) {
                    return replace(Component.text("%native_inner%"), PERCENT,
                            new ExactReplacer('%', '%'), this);
                }
                return Component.text("inner");
            }
        };

        final Component result = replace(Component.text("%native_outer%"), PERCENT,
                new ExactReplacer('%', '%'), expansion);

        assertEquals("inner", ((net.kyori.adventure.text.TextComponent) result).content());
        assertEquals(2, calls[0]);
    }

    @Test
    void legacyComponentReplacerRetainsNonTextData() {
        final Component nbt = Component.blockNBT("CustomName", BlockNBTComponent.Pos.fromString("0 0 0"));
        final Component template = Component.text("value %test_key%")
                .clickEvent(ClickEvent.runCommand("/keep %test_key%"))
                .hoverEvent(HoverEvent.showText(Component.text("hover %test_key%")))
                .append(nbt);

        final Component result = ComponentReplacer.replace(template,
                text -> text.replace("%test_key%", "changed"), null);

        assertEquals("value changed", textContent(result));
        assertEquals(ClickEvent.runCommand("/keep changed"), result.clickEvent());
        assertTrue(result.children().contains(nbt));
    }

    @Test
    void legacyStringResolverStillReplacesSupportedClickAndItemPayloads() {
        final java.util.function.Function<String, String> resolver = value -> value.replace("%key%", "resolved");
        final List<ClickEvent> clicks = java.util.Arrays.asList(
                ClickEvent.openUrl("https://example.test/%key%"),
                ClickEvent.openFile("/tmp/%key%"),
                ClickEvent.runCommand("/say %key%"),
                ClickEvent.suggestCommand("/msg %key%"),
                ClickEvent.copyToClipboard("%key%"),
                ClickEvent.changePage(4));
        final List<ClickEvent> expected = java.util.Arrays.asList(
                ClickEvent.openUrl("https://example.test/resolved"),
                ClickEvent.openFile("/tmp/resolved"),
                ClickEvent.runCommand("/say resolved"),
                ClickEvent.suggestCommand("/msg resolved"),
                ClickEvent.copyToClipboard("resolved"),
                ClickEvent.changePage(4));
        final Map<Key, net.kyori.adventure.text.event.DataComponentValue> data = new HashMap<>();
        data.put(Key.key("minecraft", "custom_data"), BinaryTagHolder.binaryTagHolder("{name:'%key%'}"));
        data.put(Key.key("minecraft", "removed_marker"),
                net.kyori.adventure.text.event.DataComponentValue.removed());

        Component template = Component.text("literal")
                .hoverEvent(HoverEvent.showItem(HoverEvent.ShowItem.showItem(
                        Key.key("minecraft", "stone"), 3,
                        BinaryTagHolder.binaryTagHolder("{display:{Name:'%key%'}}"))));
        template = template.append(Component.text("data")
                .hoverEvent(HoverEvent.showItem(HoverEvent.ShowItem.showItem(
                        Key.key("minecraft", "stone"), 3).dataComponents(data))));
        for (ClickEvent click : clicks) {
            template = template.append(Component.text("click").clickEvent(click));
        }
        final Component result = ComponentReplacer.replace(template, resolver, null);

        final HoverEvent.ShowItem item = (HoverEvent.ShowItem) result.hoverEvent().value();
        assertEquals("{display:{Name:'resolved'}}", item.nbt().string());
        final HoverEvent.ShowItem dataItem = (HoverEvent.ShowItem) result.children().get(0).hoverEvent().value();
        assertEquals("{name:'resolved'}", ((BinaryTagHolder)
                dataItem.dataComponents().get(Key.key("minecraft", "custom_data"))).string());
        assertEquals(data.get(Key.key("minecraft", "removed_marker")),
                dataItem.dataComponents().get(Key.key("minecraft", "removed_marker")));
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(expected.get(i), result.children().get(i + 1).clickEvent());
        }
    }

    @Test
    void legacyReplacementPreservesHoverEntityTranslationArgumentsAndUnknownKinds() {
        final Component entityName = Component.text("Entity %key%").color(NamedTextColor.GOLD);
        final Component template = Component.text("%key%")
                .hoverEvent(HoverEvent.showEntity(Key.key("minecraft", "pig"),
                        UUID.fromString("00000000-0000-0000-0000-000000000001"), entityName))
                .append(Component.translatable("test.translation")
                        .arguments(TranslationArgument.numeric(42),
                                TranslationArgument.component(Component.text("%key%")))
                        .fallback("literal %key%"))
                .append(Component.blockNBT("CustomName", BlockNBTComponent.Pos.fromString("0 0 0"))
                        .separator(Component.text("%key%")))
                .append(Component.selector("@a").separator(Component.text("%key%")));

        final Component result = ComponentReplacer.replace(template,
                value -> value.replace("%key%", "resolved"), null);

        final HoverEvent.ShowEntity entity = (HoverEvent.ShowEntity) result.hoverEvent().value();
        assertEquals("Entity resolved", textContent(entity.name()));
        final net.kyori.adventure.text.TranslatableComponent translation =
                (net.kyori.adventure.text.TranslatableComponent) result.children().get(0);
        assertEquals(42, translation.arguments().get(0).value());
        assertEquals("resolved", textContent(translation.arguments().get(1).asComponent()));
        assertEquals("literal %key%", translation.fallback());
        assertTrue(result.children().get(1) instanceof BlockNBTComponent);
        assertEquals("resolved", textContent(((BlockNBTComponent) result.children().get(1)).separator()));
        final SelectorComponent selector = (SelectorComponent) result.children().get(2);
        assertEquals("resolved", textContent(selector.separator()));
    }

    @Test
    void legacyRecursionHandlesNestedShowTextAndEntityNamesOnceInInputOrder() {
        final List<String> calls = new ArrayList<>();
        final Component innerEntity = Component.text("Entity %key%").hoverEvent(
                HoverEvent.showText(Component.text("nested %key%")));
        final Component template = Component.text("outer %key%")
                .hoverEvent(HoverEvent.showText(Component.text("show %key%")
                        .hoverEvent(HoverEvent.showEntity(Key.key("minecraft", "pig"),
                                UUID.fromString("00000000-0000-0000-0000-000000000003"), innerEntity))))
                .append(Component.text("child %key%"));

        final Component result = ComponentReplacer.replace(template, value -> {
            calls.add(value);
            return value.replace("%key%", "done");
        }, null);

        final Component hover = (Component) result.hoverEvent().value();
        final HoverEvent.ShowEntity shown = (HoverEvent.ShowEntity) hover.hoverEvent().value();
        assertEquals("show done", textContent(hover));
        assertEquals("Entity done", textContent(shown.name()));
        final Component nestedHover = (Component) shown.name().hoverEvent().value();
        assertEquals("nested done", textContent(nestedHover));
        assertEquals(Arrays.asList("outer %key%", "show %key%", "Entity %key%", "nested %key%",
                "child %key%"), calls);
    }

    @Test
    void relationalReplacementKeepsItsStringCallbackAndUnresolvedBehavior() {
        final RelationalExactReplacer replacer = new RelationalExactReplacer();
        final RelationalExpansion expansion = new RelationalExpansion() {
            @Override
            public String onPlaceholderRequest(final org.bukkit.entity.Player one,
                                               final org.bukkit.entity.Player two, final String params) {
                return "relation:" + params;
            }
        };
        final Component result = Component.text("%rel_relation_name% / %rel_missing_name%")
                .replaceText(config -> config.match(PlaceholderAPI.RELATIONAL_PLACEHOLDER_PATTERN)
                        .replacement((match, builder) -> builder.content(replacer.apply(match.group(2), null,
                                null, identifier -> "relation".equals(identifier) ? expansion : null))));

        assertEquals("relation:name / %rel_missing_name%", textContent(result));
    }

    @Test
    void nativeProviderOutputIsNotFlattenedIntoLegacyClickOrItemPayloads() {
        final NativeExpansion nativeExpansion = new NativeExpansion() {
            @Override
            public Component onComponentRequest(final OfflinePlayer player, final String params) {
                return Component.text("native-%legacy_value%");
            }
        };
        final LegacyExpansion legacyExpansion = new LegacyExpansion() {
            @Override
            public String onRequest(final OfflinePlayer player, final String params) {
                return "legacy";
            }
        };
        final Component input = Component.text("%native_value%")
                .clickEvent(ClickEvent.runCommand("/say %legacy_value%"))
                .hoverEvent(HoverEvent.showItem(Key.key("minecraft", "stone"), 1,
                        BinaryTagHolder.binaryTagHolder("{name:'%legacy_value%'}")));

        final Component output = PAPIComponents.replaceComponents(null, input, PERCENT,
                new ExactReplacer('%', '%'), null,
                identifier -> "native".equalsIgnoreCase(identifier) ? nativeExpansion
                        : "legacy".equalsIgnoreCase(identifier) ? legacyExpansion : null);

        assertEquals("native-%legacy_value%", textContent(output));
        assertEquals(ClickEvent.runCommand("/say legacy"), output.clickEvent());
        assertEquals("{name:'legacy'}", ((HoverEvent.ShowItem) output.hoverEvent().value()).nbt().string());
    }

    @Test
    void replacedProviderStyleDoesNotLeakIntoOriginalSiblings() {
        final NativeExpansion styled = new NativeExpansion() {
            @Override
            public Component onComponentRequest(final OfflinePlayer player, final String params) {
                return Component.text("provided").color(NamedTextColor.RED)
                        .clickEvent(ClickEvent.runCommand("/provider"));
            }
        };
        final Component fullTemplate = Component.text("%native_value%").color(NamedTextColor.GOLD)
                .clickEvent(ClickEvent.runCommand("/template"))
                .append(Component.text(" original sibling"));
        final Component fullResult = replace(fullTemplate, PERCENT, new ExactReplacer('%', '%'), styled);
        final Component sibling = findText(fullResult, " original sibling");
        final Style effectiveSiblingStyle = sibling.style().merge(fullResult.style(),
                Style.Merge.Strategy.IF_ABSENT_ON_TARGET);

        assertEquals(NamedTextColor.GOLD, effectiveSiblingStyle.color());
        assertEquals(ClickEvent.runCommand("/template"), effectiveSiblingStyle.clickEvent());
        assertEquals(NamedTextColor.RED, findText(fullResult, "provided").color());
        assertEquals(ClickEvent.runCommand("/provider"), findText(fullResult, "provided").clickEvent());

        final Component partialTemplate = Component.text("before %native_value% after").color(NamedTextColor.GOLD)
                .clickEvent(ClickEvent.runCommand("/template"))
                .append(Component.text(" original sibling"));
        final Component partialResult = replace(partialTemplate, PERCENT, new ExactReplacer('%', '%'), styled);
        final Component partialSibling = findText(partialResult, " original sibling");
        final Style effectivePartialSiblingStyle = partialSibling.style().merge(partialResult.style(),
                Style.Merge.Strategy.IF_ABSENT_ON_TARGET);

        assertEquals("before provided after original sibling", textContent(partialResult));
        assertEquals(NamedTextColor.GOLD, effectivePartialSiblingStyle.color());
        assertEquals(ClickEvent.runCommand("/template"), effectivePartialSiblingStyle.clickEvent());
        assertEquals(NamedTextColor.RED, findText(partialResult, "provided").color());

        final NativeExpansion unstyled = new NativeExpansion() {
            @Override
            public Component onComponentRequest(final OfflinePlayer player, final String params) {
                return Component.text("plain");
            }
        };
        final Component unstyledResult = replace(fullTemplate, PERCENT, new ExactReplacer('%', '%'), unstyled);
        assertEquals("plain", ((net.kyori.adventure.text.TextComponent) unstyledResult).content());
    }

    @Test
    void noMatchKeepsTheOriginalComponentAndCanBeCalledConcurrently() throws Exception {
        final Component unchanged = Component.text("literal").color(NamedTextColor.GREEN);
        assertSame(unchanged, replace(unchanged, PERCENT, new ExactReplacer('%', '%'), new NativeExpansion()));

        final ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            final List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 32; i++) {
                results.add(executor.submit(() -> {
                    final Component value = replace(Component.text("%native_value%"), PERCENT,
                            new ExactReplacer('%', '%'), new NativeExpansion());
                    return "component".equals(((net.kyori.adventure.text.TextComponent) value).content());
                }));
            }
            for (Future<Boolean> result : results) {
                assertTrue(result.get());
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private static Component replace(final Component input, final Pattern pattern,
                                     final ExactReplacer replacer, final PlaceholderExpansion expansion) {
        return PAPIComponents.replaceComponents(null, input, pattern, replacer, null,
                identifier -> expansion.getIdentifier().equalsIgnoreCase(identifier) ? expansion : null);
    }

    private static String textContent(final Component component) {
        final StringBuilder content = new StringBuilder();
        if (component instanceof net.kyori.adventure.text.TextComponent) {
            content.append(((net.kyori.adventure.text.TextComponent) component).content());
        }
        component.children().forEach(child -> content.append(textContent(child)));
        return content.toString();
    }

    private static Component findText(final Component component, final String content) {
        if (component instanceof net.kyori.adventure.text.TextComponent
                && content.equals(((net.kyori.adventure.text.TextComponent) component).content())) {
            return component;
        }
        for (Component child : component.children()) {
            final Component found = findText(child, content);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static class NativeExpansion extends PlaceholderExpansion implements ComponentPlaceholderProvider {
        @Override
        public String getIdentifier() {
            return "native";
        }

        @Override
        public String getAuthor() {
            return "test";
        }

        @Override
        public String getVersion() {
            return "1";
        }

        @Override
        public Component onComponentRequest(final OfflinePlayer player, final String params) {
            return Component.text("component");
        }
    }

    private static class LegacyExpansion extends PlaceholderExpansion {
        @Override
        public String getIdentifier() {
            return "legacy";
        }

        @Override
        public String getAuthor() {
            return "test";
        }

        @Override
        public String getVersion() {
            return "1";
        }
    }

    private static class RelationalExpansion extends PlaceholderExpansion implements Relational {
        @Override
        public String getIdentifier() {
            return "relation";
        }

        @Override
        public String getAuthor() {
            return "test";
        }

        @Override
        public String getVersion() {
            return "1";
        }

        @Override
        public String onPlaceholderRequest(final org.bukkit.entity.Player one,
                                           final org.bukkit.entity.Player two, final String params) {
            return null;
        }
    }
}
