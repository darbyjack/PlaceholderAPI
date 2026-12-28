package me.clip.placeholderapi.velocity;

import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;

/** Optional native component callback for a Velocity placeholder expansion. */
public interface VelocityComponentPlaceholderProvider {
    /** Returns a native component, or null to leave the placeholder token unchanged. */
    Component onComponentRequest(Player player, String parameters);
}
