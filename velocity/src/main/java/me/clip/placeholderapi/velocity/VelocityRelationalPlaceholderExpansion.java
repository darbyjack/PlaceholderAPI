package me.clip.placeholderapi.velocity;

import com.velocitypowered.api.proxy.Player;

/** Optional callback for placeholders that compare two connected proxy players. */
public interface VelocityRelationalPlaceholderExpansion {
    /** Returns a replacement, or null to leave the relational token unchanged. */
    String onRelationalRequest(Player first, Player second, String parameters);
}
