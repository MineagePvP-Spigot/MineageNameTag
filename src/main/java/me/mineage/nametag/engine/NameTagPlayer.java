package me.mineage.nametag.engine;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import me.mineage.nametag.packet.EntityView;
import me.mineage.nametag.VersionSupport;

public final class NameTagPlayer {
    private final Player player;
    private final NameTagEngine engine;
    private final Map<String, Property> properties = new LinkedHashMap<>();
    private final EntityView view;
    private final Version version;
    public final AtomicBoolean disabledNametags = new AtomicBoolean(), disabledUnlimitedNametags = new AtomicBoolean();
    public final PlayerData unlimitedNametagData = new PlayerData();
    public final Set<UUID> hiddenFor = new HashSet<>();
    public final Set<UUID> trackedOwners = new HashSet<>();
    public boolean hidden, paused;
    public boolean hiddenView = false;
    public Boolean forcedCollision;
    public String group = "default";
    public String expectedProfileName;
    public long nextGroupRefresh;
    public NameTagPlayer(NameTagEngine engine, Player player) {
        this.engine = engine; this.player = player; this.view = new EntityView(this); expectedProfileName = player.getName();
        User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
        ClientVersion client = user == null ? PacketEvents.getAPI().getServerManager().getVersion().toClientVersion() : user.getClientVersion();
        version = new Version(client);
    }
    public Player getPlayer() { return player; }
    public UUID getUniqueId() { return player.getUniqueId(); }
    public String getName() { return player.getName(); }
    public Version getVersion() { return version; }
    public boolean supportsUnlimitedTags() { return VersionSupport.supportsMinor(version.minor); }
    public EntityView getEntityView() { return view; }
    public int getGamemode() { return player.getGameMode().getValue(); }
    public boolean hasInvisibilityPotion() { return player.hasPotionEffect(PotionEffectType.INVISIBILITY); }
    public boolean areUnlimitedNameTagsDisabled() { return disabledUnlimitedNametags.get(); }
    public boolean isDisguised() { return engine.plugin().hooks().disguised(player); }
    public Property getProperty(String name) { return properties.get(name); }
    public void setProperty(NameTagEngine ignored, String name, String text) {
        Property existing = properties.get(name);
        if (existing == null) properties.put(name, new Property(this, engine.resolver(), text)); else existing.setOriginal(text);
    }
    public static final class PlayerData {
        public BackendArmorStandManager armorStandManager;
        public boolean disabledWithAPI, onBoat;
    }
    public static final class Version {
        public final int protocol, minor;
        public final String name;
        Version(ClientVersion client) {
            protocol = client.getProtocolVersion(); name = client.getReleaseName();
            minor = VersionSupport.minor(name);
        }
        public int getMinorVersion() { return minor; }
    }
}
