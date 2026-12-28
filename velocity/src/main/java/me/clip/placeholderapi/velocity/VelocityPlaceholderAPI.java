package me.clip.placeholderapi.velocity;

import com.velocitypowered.api.proxy.Player;
import me.clip.placeholderapi.internal.core.StringPlaceholderParser;
import net.kyori.adventure.text.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Thread-safe registry and parser exposed to Velocity plugins. Bukkit expansion binaries are not compatible with this API. */
public final class VelocityPlaceholderAPI {
    private static final Pattern PERCENT = Pattern.compile("%([^%]+)%");
    private static final Pattern BRACKET = Pattern.compile("\\{([^{}]+)}");
    private static final Pattern RELATIONAL = Pattern.compile("%rel_([^%]+)%");
    private final ConcurrentMap<String, VelocityPlaceholderExpansion> expansions = new ConcurrentHashMap<>();

    /** Registers an expansion unless its case-insensitive identifier is already in use. */
    public boolean register(final VelocityPlaceholderExpansion expansion) {
        Objects.requireNonNull(expansion, "expansion");
        final String identifier = normalize(expansion.getIdentifier());
        if (!valid(identifier)) return false;
        return expansions.putIfAbsent(identifier, expansion) == null;
    }

    /** Removes this exact registered expansion instance. */
    public boolean unregister(final VelocityPlaceholderExpansion expansion) {
        Objects.requireNonNull(expansion, "expansion");
        return expansions.remove(normalize(expansion.getIdentifier()), expansion);
    }

    /** Returns a registered expansion by case-insensitive identifier, or null when absent. */
    public VelocityPlaceholderExpansion getExpansion(final String identifier) {
        return expansions.get(normalize(identifier));
    }

    /** Returns an immutable snapshot of registered expansions. */
    public List<VelocityPlaceholderExpansion> getExpansions() {
        return Collections.unmodifiableList(new ArrayList<>(expansions.values()));
    }

    /** Resolves percent placeholders. A null player is valid for contextless requests. */
    public String setPlaceholders(final Player player, final String text) {
        return StringPlaceholderParser.replace(Objects.requireNonNull(text, "text"), '%', '%',
                (identifier, parameters) -> resolveString(player, identifier, parameters));
    }

    /** Resolves bracket placeholders. A null player is valid for contextless requests. */
    public String setBracketPlaceholders(final Player player, final String text) {
        return StringPlaceholderParser.replace(Objects.requireNonNull(text, "text"), '{', '}',
                (identifier, parameters) -> resolveString(player, identifier, parameters));
    }

    /** Resolves relational placeholders between two connected proxy players. */
    public String setRelationalPlaceholders(final Player first, final Player second, final String text) {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(second, "second");
        Objects.requireNonNull(text, "text");
        final Matcher matcher = RELATIONAL.matcher(text);
        final StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            final String token = matcher.group(1);
            final int separator = token.indexOf('_');
            String replacement = null;
            if (separator > 0) {
                final VelocityPlaceholderExpansion expansion = getExpansion(token.substring(0, separator));
                if (expansion instanceof VelocityRelationalPlaceholderExpansion) {
                    replacement = ((VelocityRelationalPlaceholderExpansion) expansion)
                            .onRelationalRequest(first, second, token.substring(separator + 1));
                }
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement == null
                    ? matcher.group() : replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /**
     * Replaces textual percent tokens with native provider components when available. Text nodes and
     * component-valued translation arguments and hover text are visited; click payloads remain untouched.
     */
    public Component setPlaceholders(final Player player, final Component component) {
        Objects.requireNonNull(component, "component");
        return replace(component, player, PERCENT);
    }

    /**
     * Replaces textual bracket tokens with native provider components when available. Text nodes and
     * component-valued translation arguments and hover text are visited; click payloads remain untouched.
     */
    public Component setBracketPlaceholders(final Player player, final Component component) {
        Objects.requireNonNull(component, "component");
        return replace(component, player, BRACKET);
    }

    private Component replace(final Component component, final Player player, final Pattern pattern) {
        return component.replaceText(builder -> builder.match(pattern).replacement((match, text) -> {
            final String token = match.group();
            final String content = match.group(1);
            final int separator = content.indexOf('_');
            final String identifier = separator < 0 ? content : content.substring(0, separator);
            if (identifier.isEmpty()) return Component.text(token);
            final VelocityPlaceholderExpansion expansion = getExpansion(identifier);
            if (expansion == null) return Component.text(token);
            final String parameters = separator < 0 ? "" : content.substring(separator + 1);
            if (expansion instanceof VelocityComponentPlaceholderProvider) {
                final Component nativeResult = ((VelocityComponentPlaceholderProvider) expansion)
                        .onComponentRequest(player, parameters);
                return nativeResult == null ? Component.text(token) : nativeResult;
            }
            final String value = expansion.onRequest(player, parameters);
            return value == null ? Component.text(token) : Component.text(value);
        }));
    }

    private String resolveString(final Player player, final String identifier, final String parameters) {
        final VelocityPlaceholderExpansion expansion = expansions.get(identifier);
        return expansion == null ? null : expansion.onRequest(player, parameters);
    }

    private static boolean valid(final String identifier) {
        return !identifier.isEmpty() && identifier.indexOf('_') < 0 && identifier.indexOf('%') < 0
                && identifier.indexOf('{') < 0 && identifier.indexOf('}') < 0;
    }

    private static String normalize(final String identifier) {
        return Objects.requireNonNull(identifier, "identifier").toLowerCase(Locale.ROOT);
    }
}
