package at.helpch.placeholderapi.commands;

import at.helpch.placeholderapi.PlaceholderAPIPlugin;
import at.helpch.placeholderapi.expansion.cloud.CloudExpansion;
import at.helpch.placeholderapi.util.Futures;
import java.util.Arrays;
import me.clip.placeholderapi.internal.command.PapiCommandBehavior;

/** Full-distribution transfer port for the shared eCloud command behavior. */
final class HytaleCloudTransfer {
    private HytaleCloudTransfer() { }

    static PapiCommandBehavior.CloudTransfer create(final PlaceholderAPIPlugin plugin) {
        return new PapiCommandBehavior.CloudTransfer() {
            @Override public void download(final PapiCommandBehavior.CloudExpansion expansion,
                                           final PapiCommandBehavior.CloudVersion version,
                                           final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) {
                final String blocked = System.getenv("PAPI_BLOCKED_EXPANSIONS");
                if (blocked != null && Arrays.stream(blocked.split(",")).anyMatch(name -> name.equalsIgnoreCase(expansion.getName()))) {
                    callback.complete(null, new IllegalStateException("This expansion can't be downloaded."));
                    return;
                }
                if (!version.isVerified()) {
                    callback.complete(null, new IllegalStateException("The expansion: '" + expansion.getName()
                            + "' is not verified and can only be downloaded manually from https://ecloud.placeholderapi.com"));
                    return;
                }
                final CloudExpansion nativeExpansion = plugin.cloudExpansionManager().findCloudExpansionByName(expansion.getName()).orElse(null);
                final CloudExpansion.Version nativeVersion = nativeExpansion == null ? null : nativeExpansion.getVersion(version.getVersion());
                if (nativeExpansion == null || nativeVersion == null) {
                    callback.complete(null, new IllegalStateException("Cloud version disappeared"));
                    return;
                }
                plugin.cloudExpansionManager().downloadExpansion(nativeExpansion, nativeVersion).whenComplete((file, failure) -> {
                    if (failure == null && file != null) plugin.cloudExpansionManager().load();
                    callback.complete(file == null ? null : new PapiCommandBehavior.TransferResult(file.getName()), failure);
                });
            }

            @Override public void update(final PapiCommandBehavior.CloudExpansion expansion,
                                         final PapiCommandBehavior.CloudVersion version,
                                         final PapiCommandBehavior.Callback<PapiCommandBehavior.TransferResult> callback) {
                final CloudExpansion nativeExpansion = plugin.cloudExpansionManager().findCloudExpansionByName(expansion.getName()).orElse(null);
                final CloudExpansion.Version nativeVersion = nativeExpansion == null ? null : nativeExpansion.getVersion(version.getVersion());
                if (nativeExpansion == null || nativeVersion == null) {
                    callback.complete(null, new IllegalStateException("Cloud version disappeared"));
                    return;
                }
                plugin.cloudExpansionManager().downloadExpansion(nativeExpansion, nativeVersion).whenComplete((file, failure) -> {
                    if (failure != null || file == null) { callback.complete(null, failure); return; }
                    Futures.onMainThread(plugin, plugin.localExpansionManager().findExpansionInFile(file), (type, registerFailure) -> {
                        if (registerFailure != null || type == null) {
                            callback.complete(null, registerFailure == null
                                    ? new IllegalStateException("No expansion class found in file: " + file) : registerFailure);
                            return;
                        }
                        if (plugin.localExpansionManager().register(type).isEmpty()) {
                            callback.complete(null, new IllegalStateException("Downloaded expansion could not be registered"));
                            return;
                        }
                        callback.complete(new PapiCommandBehavior.TransferResult(file.getName()), null);
                    });
                });
            }
        };
    }
}
