package at.helpch.placeholderapi.commands;

import at.helpch.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior;

/** CurseForge has no download or update transfer implementation. */
final class HytaleCloudTransfer {
    private HytaleCloudTransfer() { }
    static PapiCommandBehavior.CloudTransfer create(final PlaceholderAPIPlugin plugin) { return null; }
}
