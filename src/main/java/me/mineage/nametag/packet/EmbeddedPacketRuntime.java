package me.mineage.nametag.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import org.bukkit.plugin.Plugin;
import java.util.Objects;
import java.util.function.Supplier;

/** Owns the private, relocated PacketEvents instance for this plugin. */
public final class EmbeddedPacketRuntime implements AutoCloseable {
    private final Supplier<PacketEventsAPI<?>> factory;
    private PacketEventsAPI<?> api;
    private boolean loaded, initialized, closed;

    public EmbeddedPacketRuntime(Plugin plugin) { this(() -> SpigotPacketEventsBuilder.buildNoCache(plugin)); }
    EmbeddedPacketRuntime(Supplier<PacketEventsAPI<?>> factory) { this.factory = factory; }

    public void load() {
        if (closed) throw new IllegalStateException("Packet runtime is closed");
        if (loaded) return;
        api = Objects.requireNonNull(factory.get(), "packet API");
        api.getSettings().checkForUpdates(false).kickIfTerminated(false).reEncodeByDefault(false).downsampleColors(true);
        PacketEvents.setAPI(api);
        api.load();
        loaded = true;
    }

    public void initialize() {
        if (!loaded || closed) throw new IllegalStateException("Packet runtime must be loaded before initialization");
        if (initialized) return;
        api.init();
        if (!api.isInitialized()) throw new IllegalStateException("Bundled PacketEvents did not initialize successfully");
        initialized = true;
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        if (api == null) return;
        try {
            if (api.isInitialized()) api.terminate();
            else api.getInjector().uninject(); // load() may have injected before init() failed.
        } finally {
            api.getEventManager().unregisterAllListeners();
            if (PacketEvents.getAPI() == api) PacketEvents.setAPI(null);
            api = null;
        }
    }
}
