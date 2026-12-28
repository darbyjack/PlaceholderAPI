package me.clip.placeholderapi.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.proxy.ProxyServer;
import org.slf4j.Logger;

import java.util.Objects;

public final class PlaceholderAPIVelocityPlugin {
    private final ProxyServer proxy;
    private final Logger logger;
    private final VelocityPlaceholderAPI api = new VelocityPlaceholderAPI();

    @Inject
    public PlaceholderAPIVelocityPlugin(final ProxyServer proxy, final Logger logger) {
        this.proxy = Objects.requireNonNull(proxy, "proxy");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public VelocityPlaceholderAPI getApi() {
        return api;
    }

    @Subscribe
    public void onProxyInitialize(final ProxyInitializeEvent event) {
        proxy.getCommandManager().register(proxy.getCommandManager().metaBuilder("placeholderapi")
                .aliases("papi").plugin(this).build(), new PlaceholderVelocityCommand(proxy, api,
                        getClass().getPackage().getImplementationVersion()));
        logger.info("PlaceholderAPI Velocity adapter initialized");
    }
}
