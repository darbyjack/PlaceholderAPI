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

package me.clip.placeholderapi.replacer;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.TranslationArgument;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.DataComponentValue;
import net.kyori.adventure.text.event.HoverEvent;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class ComponentReplacer {
    private static final Pattern TEXT_CONTENT = Pattern.compile("(?s)^.*$");

    @NotNull
    public static Component replace(@NotNull final Component component,
                                    @NotNull final Function<String, String> replacer,
                                    @Nullable final Function<String, Component> deserializer) {
        return replace(component, replacer, TEXT_CONTENT, (match, builder) -> {
            final String replaced = replacer.apply(match.group());
            return deserializer == null ? builder.content(replaced) : deserializer.apply(replaced);
        });
    }

    @ApiStatus.Internal
    @NotNull
    public static Component replace(@NotNull final Component component,
                                    @NotNull final Function<String, String> eventReplacer,
                                    @NotNull final Pattern textPattern,
                                    @NotNull final BiFunction<MatchResult, TextComponent.Builder, ComponentLike> textReplacement) {
        final Map<String, String> protectedPayloads = new HashMap<>();
        final Component protectedComponent = mapPayloads(component, eventReplacer, protectedPayloads);
        final Component replaced = protectedComponent.replaceText(config -> config.match(textPattern)
                .replacement((match, builder) -> protectedPayloads.containsKey(match.group())
                        ? builder.content(match.group()) : textReplacement.apply(match, builder)));
        final Component withEntityNames = replaceEntityNames(replaced, textPattern, textReplacement, protectedPayloads);
        return mapPayloads(withEntityNames, value -> protectedPayloads.getOrDefault(value, value), null);
    }

    private static Component replaceEntityNames(final Component component, final Pattern pattern,
                                                final BiFunction<MatchResult, TextComponent.Builder, ComponentLike> replacement,
                                                final Map<String, String> protectedPayloads) {
        Component result = component;
        final HoverEvent<?> hover = component.hoverEvent();
        if (hover != null && hover.value() instanceof HoverEvent.ShowEntity) {
            final HoverEvent.ShowEntity entity = (HoverEvent.ShowEntity) hover.value();
            if (entity.name() != null) {
                final Component name = replaceNestedText(entity.name(), pattern, replacement, protectedPayloads);
                result = result.hoverEvent(HoverEvent.showEntity(entity.type(), entity.id(), name));
            }
        }
        if (!component.children().isEmpty()) {
            result = result.children(component.children().stream()
                    .map(child -> replaceEntityNames(child, pattern, replacement, protectedPayloads))
                    .collect(Collectors.toList()));
        }
        if (component instanceof TranslatableComponent) {
            final List<TranslationArgument> arguments = new java.util.ArrayList<>();
            for (TranslationArgument argument : ((TranslatableComponent) component).arguments()) {
                arguments.add(argument.value() instanceof Component
                        ? TranslationArgument.component(replaceEntityNames((Component) argument.value(), pattern,
                                replacement, protectedPayloads)) : argument);
            }
            result = ((TranslatableComponent) result).arguments(arguments);
        }
        return result;
    }

    private static Component replaceNestedText(final Component component, final Pattern pattern,
                                               final BiFunction<MatchResult, TextComponent.Builder, ComponentLike> replacement,
                                               final Map<String, String> protectedPayloads) {
        return component.replaceText(config -> config.match(pattern)
                .replacement((match, builder) -> protectedPayloads.containsKey(match.group())
                        ? builder.content(match.group()) : replacement.apply(match, builder)));
    }

    private static Component mapPayloads(final Component component, final Function<String, String> replacer,
                                         final Map<String, String> protectedPayloads) {
        Component result = component;
        final HoverEvent<?> hover = component.hoverEvent();
        if (hover != null) {
            final Object value = hover.value();
            if (value instanceof HoverEvent.ShowItem) {
                final HoverEvent.ShowItem original = (HoverEvent.ShowItem) value;
                HoverEvent.ShowItem updated = original;
                if (original.nbt() != null && !original.nbt().string().isEmpty()) {
                    updated = updated.nbt(BinaryTagHolder.binaryTagHolder(mapPayload(original.nbt().string(),
                            replacer, protectedPayloads)));
                }
                if (!original.dataComponents().isEmpty()) {
                    final Map<Key, DataComponentValue> values = new HashMap<>();
                    for (Map.Entry<Key, DataComponentValue> entry : original.dataComponents().entrySet()) {
                        final DataComponentValue data = entry.getValue();
                        values.put(entry.getKey(), data instanceof BinaryTagHolder
                                ? BinaryTagHolder.binaryTagHolder(mapPayload(((BinaryTagHolder) data).string(),
                                        replacer, protectedPayloads))
                                : data);
                    }
                    updated = updated.dataComponents(values);
                }
                result = result.hoverEvent(HoverEvent.showItem(updated));
            } else if (value instanceof Component) {
                result = result.hoverEvent(HoverEvent.showText(mapPayloads((Component) value, replacer, protectedPayloads)));
            } else if (value instanceof HoverEvent.ShowEntity) {
                final HoverEvent.ShowEntity entity = (HoverEvent.ShowEntity) value;
                result = result.hoverEvent(HoverEvent.showEntity(entity.type(), entity.id(), entity.name() == null
                        ? null : mapPayloads(entity.name(), replacer, protectedPayloads)));
            }
        }

        final ClickEvent click = component.clickEvent();
        if (click != null && click.payload() instanceof ClickEvent.Payload.Text) {
            final String action = click.action().toString();
            if ("open_url".equals(action) || "open_file".equals(action) || "run_command".equals(action)
                    || "suggest_command".equals(action) || "copy_to_clipboard".equals(action)) {
                final String payload = mapPayload(((ClickEvent.Payload.Text) click.payload()).value(), replacer,
                        protectedPayloads);
                final ClickEvent replacement;
                if ("open_url".equals(action)) {
                    replacement = ClickEvent.openUrl(payload);
                } else if ("open_file".equals(action)) {
                    replacement = ClickEvent.openFile(payload);
                } else if ("run_command".equals(action)) {
                    replacement = ClickEvent.runCommand(payload);
                } else if ("suggest_command".equals(action)) {
                    replacement = ClickEvent.suggestCommand(payload);
                } else {
                    replacement = ClickEvent.copyToClipboard(payload);
                }
                result = result.clickEvent(replacement);
            }
        }

        if (!component.children().isEmpty()) {
            result = result.children(component.children().stream()
                    .map(child -> mapPayloads(child, replacer, protectedPayloads))
                    .collect(Collectors.toList()));
        }
        if (component instanceof TranslatableComponent) {
            final TranslatableComponent translatable = (TranslatableComponent) component;
            final List<TranslationArgument> arguments = new java.util.ArrayList<>();
            for (TranslationArgument argument : translatable.arguments()) {
                arguments.add(argument.value() instanceof Component
                        ? TranslationArgument.component(mapPayloads((Component) argument.value(), replacer,
                                protectedPayloads))
                        : argument);
            }
            result = ((TranslatableComponent) result).arguments(arguments);
        }
        return result;
    }

    private static String mapPayload(final String value, final Function<String, String> replacer,
                                     final Map<String, String> protectedPayloads) {
        if (protectedPayloads == null) {
            return replacer.apply(value);
        }
        final String marker = "PAPI_EVENT_" + UUID.randomUUID();
        protectedPayloads.put(marker, replacer.apply(value));
        return marker;
    }
}
