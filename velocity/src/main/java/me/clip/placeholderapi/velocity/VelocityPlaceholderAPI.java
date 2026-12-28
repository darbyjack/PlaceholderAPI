package me.clip.placeholderapi.velocity;

import com.velocitypowered.api.proxy.Player;
import me.clip.placeholderapi.internal.core.StringPlaceholderParser;
import me.clip.placeholderapi.replacer.ComponentReplacer;
import net.kyori.adventure.text.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Thread-safe registry and parser exposed to Velocity plugins. Bukkit expansion binaries are not compatible with this API. */
public final class VelocityPlaceholderAPI {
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
        final AtomicBoolean removed = new AtomicBoolean();
        expansions.computeIfPresent(normalize(expansion.getIdentifier()), (identifier, current) -> {
            if (current == expansion) {
                removed.set(true);
                return null;
            }
            return current;
        });
        return removed.get();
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
        return StringPlaceholderParser.replace(text, '%', '%', (identifier, parameters) -> {
            if (!"rel".equals(identifier)) return null;
            final int separator = parameters.indexOf('_');
            String replacement = null;
            if (separator > 0) {
                final VelocityPlaceholderExpansion expansion = getExpansion(parameters.substring(0, separator));
                if (expansion instanceof VelocityRelationalPlaceholderExpansion) {
                    replacement = ((VelocityRelationalPlaceholderExpansion) expansion)
                            .onRelationalRequest(first, second, parameters.substring(separator + 1));
                }
            }
            return replacement;
        });
    }

    /**
     * Resolves percent tokens in text nodes, component-valued translation arguments, separators, hover text,
     * and supported click/item payloads. Click and item payload strings use the legacy String callback.
     */
    public Component setPlaceholders(final Player player, final Component component) {
        Objects.requireNonNull(component, "component");
        return replace(component, player, '%', '%');
    }

    /**
     * Resolves bracket tokens in text nodes, component-valued translation arguments, separators, hover text,
     * and supported click/item payloads. Click and item payload strings use the legacy String callback.
     */
    public Component setBracketPlaceholders(final Player player, final Component component) {
        Objects.requireNonNull(component, "component");
        return replace(component, player, '{', '}');
    }

    private Component replace(final Component component, final Player player, final char head, final char tail) {
        return ComponentReplacer.replaceNative(component,
                payload -> StringPlaceholderParser.replace(payload, head, tail,
                        (identifier, parameters) -> resolveString(player, identifier, parameters)),
                head, tail, (identifier, parameters) -> {
            final VelocityPlaceholderExpansion expansion = getExpansion(identifier);
            if (expansion == null) return null;
            if (expansion instanceof VelocityComponentPlaceholderProvider) {
                return ((VelocityComponentPlaceholderProvider) expansion).onComponentRequest(player, parameters);
            }
            final String value = expansion.onRequest(player, parameters);
            return value == null ? null : Component.text(value);
        });
    }

    private String resolveString(final Player player, final String identifier, final String parameters) {
        final VelocityPlaceholderExpansion expansion = expansions.get(identifier);
        return expansion == null ? null : expansion.onRequest(player, parameters);
    }

    private static boolean valid(final String identifier) {
        return !identifier.isEmpty() && identifier.indexOf('_') < 0 && identifier.chars().noneMatch(Character::isWhitespace)
                && identifier.indexOf('%') < 0
                && identifier.indexOf('{') < 0 && identifier.indexOf('}') < 0;
    }

    private static String normalize(final String identifier) {
        return Objects.requireNonNull(identifier, "identifier").toLowerCase(Locale.ROOT);
    }
}
