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

import me.clip.placeholderapi.internal.core.StringPlaceholderParser;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.NBTComponent;
import net.kyori.adventure.text.SelectorComponent;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.TranslationArgument;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.DataComponentValue;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.Style;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

public class ComponentReplacer {
    private static final Pattern TEXT_CONTENT = Pattern.compile("(?s)^.*$");

    @ApiStatus.Internal
    @NotNull
    public static Component replaceNative(@NotNull final Component component,
                                          @NotNull final Function<String, String> eventReplacer,
                                          final char head, final char tail,
                                          @NotNull final BiFunction<String, String, Component> textResolver) {
        return replaceOriginal(component, eventReplacer, null, null, text -> {
            if (text.indexOf(head) == -1) return null;
            final List<StringPlaceholderParser.Segment<Component>> segments =
                    StringPlaceholderParser.segments(text, head, tail, textResolver);
            boolean resolved = false;
            for (StringPlaceholderParser.Segment<Component> segment : segments) {
                if (!segment.isLiteral()) { resolved = true; break; }
            }
            if (!resolved) return null;
            Component result = Component.empty();
            for (StringPlaceholderParser.Segment<Component> segment : segments) {
                final ComponentLike piece = segment.isLiteral() ? Component.text(segment.getLiteral()) : segment.getValue();
                result = result.append(piece);
            }
            return result;
        });
    }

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
        return replaceOriginal(component, eventReplacer, textPattern, textReplacement, null);
    }

    private static Component replaceOriginal(final Component original,
                                             final Function<String, String> eventReplacer,
                                             final Pattern textPattern,
                                             final BiFunction<MatchResult, TextComponent.Builder, ComponentLike> textReplacement,
                                             final Function<String, Component> nativeTextReplacement) {
        Component result = original;
        boolean textReplaced = false;

        if (original instanceof TextComponent) {
            final TextComponent text = (TextComponent) original;
            if (nativeTextReplacement != null) {
                final Component nativeResult = nativeTextReplacement.apply(text.content());
                if (nativeResult != null) {
                    result = nativeResult;
                    textReplaced = true;
                }
            } else if (textPattern.matcher(text.content()).find()) {
                result = Component.text(text.content()).replaceText(config -> config.match(textPattern)
                        .replacement(textReplacement));
                textReplaced = true;
            }
        } else if (original instanceof TranslatableComponent) {
            final TranslatableComponent translatable = (TranslatableComponent) original;
            final List<TranslationArgument> arguments = new ArrayList<>();
            for (TranslationArgument argument : translatable.arguments()) {
                arguments.add(argument.value() instanceof Component
                        ? TranslationArgument.component(replaceOriginal((Component) argument.value(), eventReplacer,
                                textPattern, textReplacement, nativeTextReplacement)) : argument);
            }
            if (!arguments.equals(translatable.arguments())) {
                result = translatable.arguments(arguments);
            }
        } else if (original instanceof SelectorComponent) {
            final SelectorComponent selector = (SelectorComponent) original;
            if (selector.separator() != null) {
                final Component separator = replaceOriginal(selector.separator(), eventReplacer, textPattern,
                        textReplacement, nativeTextReplacement);
                if (!separator.equals(selector.separator())) {
                    result = selector.separator(separator);
                }
            }
        } else if (original instanceof NBTComponent) {
            final NBTComponent nbt = (NBTComponent) original;
            if (nbt.separator() != null) {
                final Component separator = replaceOriginal(nbt.separator(), eventReplacer, textPattern,
                        textReplacement, nativeTextReplacement);
                if (!separator.equals(nbt.separator())) {
                    result = nbt.separator(separator);
                }
            }
        }

        final Style originalStyle = original.style();
        final Style processedStyle = replaceStyle(originalStyle, eventReplacer, textPattern, textReplacement,
                nativeTextReplacement);
        List<Component> children = null;
        if (!original.children().isEmpty()) {
            children = new ArrayList<>();
            for (Component child : original.children()) {
                children.add(replaceOriginal(child, eventReplacer, textPattern, textReplacement,
                        nativeTextReplacement));
            }
        }

        if (textReplaced) {
            final Style inheritedResultStyle = result.style().merge(processedStyle,
                    Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
            if (children != null && !inheritedResultStyle.equals(processedStyle)) {
                final List<Component> siblings = new ArrayList<>();
                siblings.add(result);
                siblings.addAll(children);
                return Component.empty().style(processedStyle).children(siblings);
            }
            result = result.style(inheritedResultStyle);
            if (children != null) {
                final List<Component> combined = new ArrayList<>(result.children());
                combined.addAll(children);
                result = result.children(combined);
            }
        } else {
            if (!processedStyle.equals(originalStyle)) {
                result = result.style(processedStyle);
            }
            if (children != null && !children.equals(original.children())) {
                result = result.children(children);
            }
        }
        return result;
    }

    private static Style replaceStyle(final Style style, final Function<String, String> eventReplacer,
                                      final Pattern textPattern,
                                      final BiFunction<MatchResult, TextComponent.Builder, ComponentLike> textReplacement,
                                      final Function<String, Component> nativeTextReplacement) {
        Style result = style;
        final ClickEvent click = style.clickEvent();
        if (click != null && click.payload() instanceof ClickEvent.Payload.Text) {
            final String value = ((ClickEvent.Payload.Text) click.payload()).value();
            final String replaced = textPattern == null ? eventReplacer.apply(value)
                    : replacePayload(value, eventReplacer, textPattern);
            if (!value.equals(replaced)) {
                if (click.action() == ClickEvent.Action.OPEN_URL) {
                    result = result.clickEvent(ClickEvent.openUrl(replaced));
                } else if (click.action() == ClickEvent.Action.OPEN_FILE) {
                    result = result.clickEvent(ClickEvent.openFile(replaced));
                } else if (click.action() == ClickEvent.Action.RUN_COMMAND) {
                    result = result.clickEvent(ClickEvent.runCommand(replaced));
                } else if (click.action() == ClickEvent.Action.SUGGEST_COMMAND) {
                    result = result.clickEvent(ClickEvent.suggestCommand(replaced));
                } else if (click.action() == ClickEvent.Action.COPY_TO_CLIPBOARD) {
                    result = result.clickEvent(ClickEvent.copyToClipboard(replaced));
                }
            }
        }

        final HoverEvent<?> hover = style.hoverEvent();
        if (hover != null) {
            final Object value = hover.value();
            if (value instanceof Component) {
                result = result.hoverEvent(HoverEvent.showText(replaceOriginal((Component) value, eventReplacer,
                        textPattern, textReplacement, nativeTextReplacement)));
            } else if (value instanceof HoverEvent.ShowEntity) {
                final HoverEvent.ShowEntity entity = (HoverEvent.ShowEntity) value;
                final Component name = entity.name() == null ? null : replaceOriginal(entity.name(), eventReplacer,
                        textPattern, textReplacement, nativeTextReplacement);
                if (!java.util.Objects.equals(name, entity.name())) {
                    result = result.hoverEvent(HoverEvent.showEntity(entity.type(), entity.id(), name));
                }
            } else if (value instanceof HoverEvent.ShowItem) {
                final HoverEvent.ShowItem item = replaceItem((HoverEvent.ShowItem) value, eventReplacer, textPattern);
                if (!item.equals(value)) {
                    result = result.hoverEvent(HoverEvent.showItem(item));
                }
            }
        }
        return result;
    }

    private static HoverEvent.ShowItem replaceItem(final HoverEvent.ShowItem item,
                                                   final Function<String, String> eventReplacer,
                                                   final Pattern textPattern) {
        HoverEvent.ShowItem result = item;
        if (item.nbt() != null && !item.nbt().string().isEmpty()) {
            final String original = item.nbt().string();
            final String replaced = textPattern == null ? eventReplacer.apply(original)
                    : replacePayload(original, eventReplacer, textPattern);
            if (!original.equals(replaced)) {
                result = result.nbt(BinaryTagHolder.binaryTagHolder(replaced));
            }
        }
        if (!item.dataComponents().isEmpty()) {
            Map<Key, DataComponentValue> replacedValues = null;
            for (Map.Entry<Key, DataComponentValue> entry : item.dataComponents().entrySet()) {
                if (!(entry.getValue() instanceof BinaryTagHolder)) {
                    continue;
                }
                final BinaryTagHolder holder = (BinaryTagHolder) entry.getValue();
                final String replaced = textPattern == null ? eventReplacer.apply(holder.string())
                        : replacePayload(holder.string(), eventReplacer, textPattern);
                if (!holder.string().equals(replaced)) {
                    if (replacedValues == null) {
                        replacedValues = new HashMap<>(item.dataComponents());
                    }
                    replacedValues.put(entry.getKey(), BinaryTagHolder.binaryTagHolder(replaced));
                }
            }
            if (replacedValues != null) {
                result = result.dataComponents(replacedValues);
            }
        }
        return result;
    }

    private static String replacePayload(final String value, final Function<String, String> replacer,
                                         final Pattern textPattern) {
        final java.util.regex.Matcher matcher = textPattern.matcher(value);
        final StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(result, java.util.regex.Matcher.quoteReplacement(replacer.apply(matcher.group())));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
