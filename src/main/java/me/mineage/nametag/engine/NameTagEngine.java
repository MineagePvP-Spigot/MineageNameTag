// Derived from TAB 4.1.9 NameTagX, BackendNameTagX and BukkitNameTagX (Apache-2.0).
// Modified for MineageNameTag by DebuffPvP: standalone Bukkit lifecycle and TAB bridge.
package me.mineage.nametag.engine;

import me.mineage.nametag.MineageNameTag;
import me.mineage.nametag.api.UnlimitedNameTagManager;
import me.mineage.nametag.config.NameTagConfiguration;
import me.mineage.nametag.packet.*;
import me.mineage.nametag.text.TextResolver;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import java.util.*;

public final class NameTagEngine implements UnlimitedNameTagManager {
    private final MineageNameTag plugin;
    private final NameTagConfiguration config;
    private final TextResolver resolver;
    private final Map<UUID, NameTagPlayer> players = new LinkedHashMap<>();
    private final Map<Integer, NameTagPlayer> entityIds = new HashMap<>();
    private final TeamController teams;
    private final PacketListener packets;
    private final VehicleRefresher vehicles;
    private long tick;
    private boolean legacyWarning;
    public NameTagEngine(MineageNameTag plugin, NameTagConfiguration config) {
        this.plugin = plugin; this.config = config; resolver = new TextResolver(plugin, config);
        teams = new TeamController(this); packets = new PacketListener(this); vehicles = new VehicleRefresher(this);
    }
    public MineageNameTag plugin() { return plugin; }
    public TextResolver resolver() { return resolver; }
    public TeamController teams() { return teams; }
    public PacketListener packets() { return packets; }
    public Collection<NameTagPlayer> players() { return players.values(); }
    public NameTagPlayer getPlayer(UUID id) { return players.get(id); }
    public long tickNumber() { return tick; }
    public boolean teamsEnabled() { return config.bool(NameTagConfiguration.TEAMS + "enabled", true); }
    public boolean collisionEnabled(NameTagPlayer owner) { return resolver.conditions().isMet(String.valueOf(config.yaml.get(NameTagConfiguration.TEAMS + "enable-collision", true)), owner.getPlayer(), owner.getPlayer()); }
    public boolean friendlyInvisibles() { return config.bool(NameTagConfiguration.TEAMS + "can-see-friendly-invisibles", false); }
    public boolean antiOverride() { return config.bool(NameTagConfiguration.TEAMS + "anti-override", true); }
    public boolean enabled() { return teamsEnabled() && config.bool(NameTagConfiguration.UNLIMITED + "enabled", true) && !plugin.tab().legacyUnlimitedActive(); }
    public List<String> getDynamicLines() { return config.dynamicLines; }
    public double getDynamicLineOffset() { return config.dynamicLineOffset; }
    public Map<String, Object> getStaticLines() { return config.staticLines; }
    public boolean isDisableOnBoats() { return config.bool(NameTagConfiguration.UNLIMITED + "disable-on-boats", true); }
    public boolean isArmorStandsAlwaysVisible() { return false; }

    public void join(Player player) {
        NameTagPlayer previous = players.get(player.getUniqueId());
        if (previous != null) {
            if (previous.getPlayer() == player) return;
            quit(previous.getPlayer());
        }
        NameTagPlayer state = new NameTagPlayer(this, player);
        players.put(player.getUniqueId(), state); entityIds.put(player.getEntityId(), state);
        publishPacketIds();
        properties(state);
        state.unlimitedNametagData.armorStandManager = new BackendArmorStandManager(this, state);
        trackNearby(state);
    }

    // Both join and dimension changes establish tracking in both directions.
    private void trackNearby(NameTagPlayer state) {
        for (NameTagPlayer other : players.values()) {
            if (other == state) continue;
            if (sameWorld(state, other) && distance(state, other) <= 48) {
                if (canSee(state, other)) state.trackedOwners.add(other.getUniqueId());
                if (canSee(other, state)) other.trackedOwners.add(state.getUniqueId());
            }
        }
    }
    public void quit(Player player) {
        NameTagPlayer state = players.get(player.getUniqueId()); if (state == null || state.getPlayer() != player) return;
        teams.removeOwner(state); state.unlimitedNametagData.armorStandManager.destroy();
        for (NameTagPlayer other : players.values()) {
            other.trackedOwners.remove(state.getUniqueId()); other.hiddenFor.remove(state.getUniqueId());
            if (other.unlimitedNametagData.armorStandManager != null) other.unlimitedNametagData.armorStandManager.unregisterPlayer(state);
        }
        players.remove(state.getUniqueId()); entityIds.remove(player.getEntityId()); teams.forgetViewer(state.getUniqueId());
        publishPacketIds();
        resolver.forget(state.getUniqueId()); vehicles.forget(state.getUniqueId());
    }
    public void worldChange(Player player) {
        NameTagPlayer state = players.get(player.getUniqueId()); if (state == null || state.getPlayer() != player) return;
        state.unlimitedNametagData.armorStandManager.destroy();
        state.trackedOwners.clear();
        for (NameTagPlayer owner : players.values()) {
            owner.trackedOwners.remove(state.getUniqueId());
            owner.unlimitedNametagData.armorStandManager.destroy(state);
        }
        trackNearby(state);
        resolver.forget(state.getUniqueId());
    }
    private void properties(NameTagPlayer state) {
        state.expectedProfileName = plugin.tab().profileName(state.getPlayer());
        if (System.currentTimeMillis() >= state.nextGroupRefresh) {
            state.group = plugin.hooks().group(state.getPlayer());
            state.nextGroupRefresh = System.currentTimeMillis() + config.permissionRefreshInterval;
        }
        for (String property : config.properties) {
            String raw = config.property(state.getPlayer(), state.group, property);
            if (property.equals("tagprefix") || property.equals("tagsuffix")) {
                String local = config.localProperty(state.getPlayer(), state.group, property);
                if (local != null) raw = local;
                else { String tab = plugin.tab().prefixSuffix(state.getPlayer(), property.equals("tagprefix")); if (tab != null) raw = tab; }
            }
            state.setProperty(this, property, raw);
        }
        rebuild(state);
    }
    private void rebuild(NameTagPlayer state) {
        state.setProperty(this, "nametag", state.getProperty("tagprefix").getCurrentRawValue()
            + state.getProperty("customtagname").getCurrentRawValue() + state.getProperty("tagsuffix").getCurrentRawValue());
    }
    public void tick() {
        tick++;
        if (tick % 20 == 1) plugin.tab().refresh();
        if (plugin.tab().legacyUnlimitedActive() && !legacyWarning) {
            legacyWarning = true; plugin.getLogger().warning("Disable TAB 4.x's unlimited-nametag-mode before enabling MineageNameTag rendering. TAB's existing tags remain active.");
        }
        for (NameTagPlayer state : players.values()) {
            properties(state);
            state.disabledNametags.set(resolver.conditions().isMet(config.text(NameTagConfiguration.TEAMS + "disable-condition", ""), state.getPlayer(), state.getPlayer()));
            state.disabledUnlimitedNametags.set(resolver.conditions().isMet(config.text(NameTagConfiguration.UNLIMITED + "disable-condition", ""), state.getPlayer(), state.getPlayer()));
        }
        packets.drain(); vehicles.refresh();
        publishPacketIds();
        for (NameTagPlayer owner : players.values()) {
            BackendArmorStandManager manager = owner.unlimitedNametagData.armorStandManager;
            if (isPlayerDisabled(owner) || owner.getPlayer().isDead()) { manager.destroy(); continue; }
            if (manager.isSneaking() != owner.getPlayer().isSneaking()) manager.sneak(owner.getPlayer().isSneaking());
            manager.refresh(tick % 10 == 0); // Includes viewer-specific visibility/invisibility/relational changes.
            for (NameTagPlayer viewer : players.values()) {
                boolean eligible = viewer != owner && viewer.supportsUnlimitedTags()
                    && viewer.trackedOwners.contains(owner.getUniqueId()) && sameWorld(viewer, owner)
                    && distance(viewer, owner) <= 48 && canSee(viewer, owner);
                if (eligible) {
                    if (!manager.isNearby(viewer)) manager.spawn(viewer);
                } else if (manager.isNearby(viewer)) manager.destroy(viewer);
            }
        }
        teams.refresh();
    }
    private void publishPacketIds() { Set<Integer> ids = new HashSet<>(entityIds.keySet()); ids.addAll(vehicles.vehicleIds()); packets.relevantEntities(ids); }
    public void packet(UUID viewerId, int id, int kind, Location diff) {
        NameTagPlayer viewer = players.get(viewerId); if (viewer == null || !viewer.supportsUnlimitedTags()) return;
        if (kind == 4) { worldChange(viewer.getPlayer()); return; }
        NameTagPlayer owner = entityIds.get(id);
        if (owner != null && owner != viewer) {
            BackendArmorStandManager manager = owner.unlimitedNametagData.armorStandManager;
            if (kind == 0) { viewer.trackedOwners.add(owner.getUniqueId()); }
            else if (kind == 1) { viewer.trackedOwners.remove(owner.getUniqueId()); manager.destroy(viewer); }
            else if (!isPlayerDisabled(owner) && manager.isNearby(viewer)) {
                if (kind == 2) manager.move(viewer, diff); else manager.teleport(viewer);
            }
        } else if (kind == 2 || kind == 3) {
            for (NameTagPlayer passenger : vehicles.passengers(id)) {
                if (isPlayerDisabled(passenger) || !passenger.unlimitedNametagData.armorStandManager.isNearby(viewer)) continue;
                if (kind == 2) passenger.unlimitedNametagData.armorStandManager.move(viewer, diff); else passenger.unlimitedNametagData.armorStandManager.teleport(viewer);
            }
        }
    }
    public void sneak(Player player, boolean sneak) {
        NameTagPlayer state = players.get(player.getUniqueId()); if (state != null && !isPlayerDisabled(state)) state.unlimitedNametagData.armorStandManager.sneak(sneak);
    }
    public void unload() {
        packets.stop();
        for (NameTagPlayer state : players.values()) state.unlimitedNametagData.armorStandManager.destroy();
        teams.unload(); players.clear(); entityIds.clear();
    }
    public boolean isPlayerDisabled(NameTagPlayer p) {
        return !enabled() || p.disabledNametags.get() || p.disabledUnlimitedNametags.get() || p.paused
            || p.unlimitedNametagData.disabledWithAPI || plugin.tab().paused(p.getPlayer());
    }
    public boolean hideVanilla(NameTagPlayer owner, NameTagPlayer viewer) {
        if (!viewer.supportsUnlimitedTags()) return false;
        if (!enabled() || owner.disabledNametags.get() || owner.paused || plugin.tab().paused(owner.getPlayer())) return false;
        if (hasHiddenNameTag(owner) || hasHiddenNameTag(owner, viewer) || hasHiddenNameTagVisibilityView(viewer) || owner.hasInvisibilityPotion()) return true;
        return !isPlayerDisabled(owner) && !isOnBoat(owner);
    }
    public String profileName(NameTagPlayer p) { return p.expectedProfileName; }
    public boolean hasHiddenNameTag(NameTagPlayer p) { return p.hidden || config.bool(NameTagConfiguration.TEAMS + "invisible-nametags", false); }
    public boolean hasHiddenNameTag(NameTagPlayer p, NameTagPlayer viewer) {
        return p.hiddenFor.contains(viewer.getUniqueId()) || plugin.tab().hidden(p.getPlayer(), viewer.getPlayer())
            || (plugin.tab().active() && config.bool("tab-compatibility.respect-tab-visibility", true)
                && teams.hiddenByExternalTeam(p, viewer));
    }
    public boolean hasHiddenNameTagVisibilityView(NameTagPlayer p) { return p.hiddenView; }
    public boolean canSee(NameTagPlayer viewer, NameTagPlayer owner) { return plugin.hooks().canSee(viewer.getPlayer(), owner.getPlayer()); }
    public boolean isOnBoat(NameTagPlayer p) { return p.unlimitedNametagData.onBoat; }
    public boolean isSneaking(NameTagPlayer p) { return p.unlimitedNametagData.armorStandManager == null ? p.getPlayer().isSneaking() : p.unlimitedNametagData.armorStandManager.isSneaking(); }
    public boolean isGliding(NameTagPlayer p) { return plugin.serverMinor() == 12 && p.getPlayer().isGliding(); }
    public boolean isSleeping(NameTagPlayer p) { return p.getPlayer().isSleeping(); }
    public boolean isFlying(NameTagPlayer p) { return p.getPlayer().isFlying(); }
    public Entity getVehicle(NameTagPlayer p) { return p.getPlayer().getVehicle(); }
    public String getEntityType(Object e) { return ((Entity) e).getType().name().toLowerCase(Locale.ROOT); }
    public double getX(NameTagPlayer p) { return p.getPlayer().getLocation().getX(); }
    public double getY(Object e) { return ((Entity) e).getLocation().getY(); }
    public double getZ(NameTagPlayer p) { return p.getPlayer().getLocation().getZ(); }
    public Object getArmorStandType() { return org.bukkit.entity.EntityType.ARMOR_STAND; }
    public EntityData createDataWatcher(NameTagPlayer viewer, byte flags, String name, boolean visible) { return new EntityData(flags, name, visible); }
    private boolean sameWorld(NameTagPlayer a, NameTagPlayer b) { return a.getPlayer().getWorld() == b.getPlayer().getWorld(); }
    private double distance(NameTagPlayer a, NameTagPlayer b) {
        org.bukkit.Location left = a.getPlayer().getLocation(), right = b.getPlayer().getLocation();
        return Math.hypot(left.getX() - right.getX(), left.getZ() - right.getZ());
    }

    // Public API: same unlimited feature operations, using Bukkit Player objects.
    private NameTagPlayer state(Player player) {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("MineageNameTag API must be called on the Bukkit server thread");
        NameTagPlayer p = players.get(Objects.requireNonNull(player, "player").getUniqueId());
        if (p == null) throw new IllegalStateException("Player has not loaded in MineageNameTag");
        return p;
    }
    private void refresh(NameTagPlayer p) { rebuild(p); p.unlimitedNametagData.armorStandManager.refresh(true); }
    @Override public void disableArmorStands(Player player) { NameTagPlayer p = state(player); p.unlimitedNametagData.disabledWithAPI = true; p.unlimitedNametagData.armorStandManager.destroy(); }
    @Override public void enableArmorStands(Player player) { state(player).unlimitedNametagData.disabledWithAPI = false; }
    @Override public boolean hasDisabledArmorStands(Player player) { return state(player).unlimitedNametagData.disabledWithAPI; }
    @Override public void setName(Player player, String name) { NameTagPlayer p = state(player); p.getProperty("customtagname").setTemporaryValue(name); refresh(p); }
    @Override public void setLine(Player player, String line, String value) {
        if (!getDefinedLines().contains(line)) throw new IllegalArgumentException("Undefined line: " + line);
        NameTagPlayer p = state(player); p.getProperty(line).setTemporaryValue(value); refresh(p);
    }
    @Override public String getCustomName(Player p) { return state(p).getProperty("customtagname").getTemporaryValue(); }
    @Override public String getCustomLineValue(Player p, String line) { return lineProperty(p, line).getTemporaryValue(); }
    @Override public String getOriginalName(Player p) { return state(p).getProperty("customtagname").getOriginalRawValue(); }
    @Override public String getOriginalLineValue(Player p, String line) { return lineProperty(p, line).getOriginalRawValue(); }
    private Property lineProperty(Player p, String line) {
        if (!getDefinedLines().contains(line)) throw new IllegalArgumentException("Undefined line: " + line);
        return state(p).getProperty(line);
    }
    @Override public List<String> getDefinedLines() { List<String> lines = new ArrayList<>(config.dynamicLines); lines.addAll(config.staticLines.keySet()); return Collections.unmodifiableList(lines); }
    @Override public void hideNameTag(Player p) { state(p).hidden = true; refresh(state(p)); }
    @Override public void showNameTag(Player p) { state(p).hidden = false; refresh(state(p)); }
    @Override public void hideNameTag(Player p, Player viewer) { state(p).hiddenFor.add(viewer.getUniqueId()); refresh(state(p)); }
    @Override public void showNameTag(Player p, Player viewer) { state(p).hiddenFor.remove(viewer.getUniqueId()); refresh(state(p)); }
    @Override public boolean hasHiddenNameTag(Player p) { return state(p).hidden; }
    @Override public boolean hasHiddenNameTag(Player p, Player viewer) { return state(p).hiddenFor.contains(viewer.getUniqueId()); }
    @Override public void pauseTeamHandling(Player p) { state(p).paused = true; state(p).unlimitedNametagData.armorStandManager.destroy(); }
    @Override public void resumeTeamHandling(Player p) { state(p).paused = false; }
    @Override public boolean hasTeamHandlingPaused(Player p) { return state(p).paused; }
    @Override public void setCollisionRule(Player p, Boolean collision) { state(p).forcedCollision = collision; plugin.tab().collision(p, collision); }
    @Override public Boolean getCollisionRule(Player p) { return state(p).forcedCollision; }
    @Override public void setPrefix(Player p, String text) { state(p).getProperty("tagprefix").setTemporaryValue(text); refresh(state(p)); }
    @Override public void setSuffix(Player p, String text) { state(p).getProperty("tagsuffix").setTemporaryValue(text); refresh(state(p)); }
    @Override public String getCustomPrefix(Player p) { return state(p).getProperty("tagprefix").getTemporaryValue(); }
    @Override public String getCustomSuffix(Player p) { return state(p).getProperty("tagsuffix").getTemporaryValue(); }
    @Override public String getOriginalPrefix(Player p) { return state(p).getProperty("tagprefix").getOriginalRawValue(); }
    @Override public String getOriginalSuffix(Player p) { return state(p).getProperty("tagsuffix").getOriginalRawValue(); }
    @Override public void toggleNameTagVisibilityView(Player p, boolean message) {
        NameTagPlayer state = state(p); state.hiddenView = !state.hiddenView;
        for (NameTagPlayer owner : players.values()) {
            if (owner != state) owner.unlimitedNametagData.armorStandManager.updateMetadata(state);
        }
        if (message) plugin.message(p, state.hiddenView ? "nametag-toggle-off" : "nametag-toggle-on");
    }
    @Override public boolean hasHiddenNameTagVisibilityView(Player p) { return state(p).hiddenView; }
}
