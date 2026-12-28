package me.clip.placeholderapi.velocity;

import com.velocitypowered.api.proxy.Player;

/** A Velocity-specific placeholder provider registered directly by a Velocity plugin. */
public abstract class VelocityPlaceholderExpansion {
    /** Returns the identifier used before the underscore in a placeholder token. */
    public abstract String getIdentifier();

    public String getName() {
        return getIdentifier();
    }

    public String getAuthor() {
        return "Unknown";
    }

    public String getVersion() {
        return "Unknown";
    }

    /** Resolves parameters after the identifier. The player is null for contextless requests. */
    public abstract String onRequest(Player player, String parameters);
}
