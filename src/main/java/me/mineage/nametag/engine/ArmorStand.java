// Derived from TAB 4.1.9 by NEZNAMY (Apache-2.0).
// Modified for MineageNameTag by DebuffPvP: isolated namespace and standalone adapters.
package me.mineage.nametag.engine;

import lombok.Getter;
import java.util.IdentityHashMap;
import java.util.Map;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

public class ArmorStand {

    /** Entity id counter to pick unique entity ID for each armor stand */
    private static int idCounter = 2000000000;

    /** NameTag feature */
    protected final NameTagEngine manager;

    /** Armor stand manager which this armor stand belongs to */
    protected final BackendArmorStandManager asm;

    /** Owner of the armor stand */
    protected final NameTagPlayer owner;

    /** Offset in blocks, 0 for original height */
    @Getter protected double offset;

    /** If offset is static, or dynamic based on other armor stands */
    @Getter private final boolean staticOffset;

    /** Entity ID of this armor stand */
    @Getter protected final int entityId = idCounter++;

    /** Unique ID of this armor stand */
    protected final UUID uuid = UUID.randomUUID();

    /** Armor stand visibility to use in metadata */
    protected boolean visible;

    /** Visibility flag to compare against for previous value, including invisibility potion compensation */
    private boolean visibleWPotion;

    /** Refresh property dedicated to this armor stand */
    @Getter protected final Property property;

    // Relational placeholders can leave a line empty for just one viewer. Keep
    // layout and the last sent metadata tied to that viewer's tracking lifetime.
    private final Map<NameTagPlayer, Double> viewerOffsets = new IdentityHashMap<>();
    private final Map<NameTagPlayer, EntityData> sent = new IdentityHashMap<>();

    void forget(NameTagPlayer viewer) {
        viewerOffsets.remove(viewer);
        sent.remove(viewer);
    }

    void position(NameTagPlayer viewer, double target, boolean spawning) {
        if (staticOffset) return;
        Double before = viewerOffsets.get(viewer);
        if (before != null && before == target) return;
        viewerOffsets.put(viewer, target);
        if (!spawning) sendTeleportPacket(viewer);
    }

    boolean hasText(NameTagPlayer viewer) {
        EntityData previous = sent.get(viewer);
        return previous != null && !isNameVisiblyEmpty(previous.name);
    }

    /**
     * Constructs new instance with given parameters.
     *
     * @param   asm
     *          Armor stand manager which this armor stand belongs to
     * @param   owner
     *          Owner of the armor stand
     * @param   propertyName
     *          Name of refresh property to use
     * @param   yOffset
     *          Offset in blocks
     * @param   staticOffset
     *          {@code true} if offset is static, {@code false} if not
     */
    public ArmorStand(@NotNull NameTagEngine feature, @NotNull BackendArmorStandManager asm, @NotNull NameTagPlayer owner,
                      @NotNull String propertyName, double yOffset, boolean staticOffset) {
        manager = feature;
        this.asm = asm;
        this.owner = owner;
        this.staticOffset = staticOffset;
        offset = yOffset;
        property = owner.getProperty(propertyName);
        visible = calculateVisibility();
        visibleWPotion = visible && !owner.hasInvisibilityPotion();
    }

    public void setOffset(double offset) {
        if (this.offset == offset) return;
        this.offset = offset;
        for (NameTagPlayer all : asm.getNearbyPlayers()) {
            sendTeleportPacket(all);
        }
    }

    public void refresh() {
        visible = calculateVisibility();
        visibleWPotion = visible && !owner.hasInvisibilityPotion();
        updateMetadata();
    }

    public void updateVisibility(boolean force) {
        boolean visibility = calculateVisibility() && !owner.hasInvisibilityPotion(); //trigger packet send but don't save, so it can be reverted if viewer is spectator
        if (visibleWPotion != visibility || force) {
            refresh();
        }
    }

    public void teleport() {
        for (NameTagPlayer all : asm.getNearbyPlayers()) {
            sendTeleportPacket(all);
        }
    }

    public void teleport(NameTagPlayer viewer) {
        if (!asm.isNearby(viewer)) {
            return;
        } else {
            sendTeleportPacket(viewer);
        }
    }

    public void move(NameTagPlayer viewer, Location diff) {
        if (!asm.isNearby(viewer)) {
            return;
        } else {
            viewer.getEntityView().moveEntity(entityId, diff);
        }
    }

    public void spawn(NameTagPlayer viewer) {
        if (!viewer.supportsUnlimitedTags()) return;
        visible = calculateVisibility();
        EntityData initial = createDataWatcher(property.getFormat(viewer), viewer);
        viewer.getEntityView().spawnEntity(entityId, uuid, manager.getArmorStandType(),
                new Location(manager.getX(owner), getYLocation(viewer), manager.getZ(owner)), initial);
        sent.put(viewer, initial);
    }

    /**
     * Returns general visibility rule for everyone with limited info
     *
     * @return  {@code true} if armor stand should be visible, {@code false} if not
     */
    public boolean calculateVisibility() {
        if (manager.isArmorStandsAlwaysVisible()) return true;
        if (owner.isDisguised() || manager.isOnBoat(owner)) return false;
        return owner.getGamemode() != 3 && !manager.hasHiddenNameTag(owner) &&
                !owner.areUnlimitedNameTagsDisabled();
    }

    /**
     * Returns {@code true} if display name is in fact empty,
     * for example only containing color codes, {@code false} if not.
     *
     * @param   displayName
     *          string to check
     * @return  {@code true} if it's empty, {@code false} if not
     */
    protected boolean isNameVisiblyEmpty(@NotNull String displayName) {
        return me.mineage.nametag.text.Components.visiblyEmpty(displayName);
    }

    /**
     * Gets Y to add based on player's pose, armor stand offset and viewer
     *
     * @param   sleeping
     *          Whether player is sleeping or not
     * @param   sneaking
     *          Whether player is sneaking or not
     * @param   viewer
     *          Viewer of the armor stand
     * @return  Y to add to player's location
     */
    public double getYAdd(boolean sleeping, boolean sneaking, @NotNull NameTagPlayer viewer) {
        Double viewerOffset = viewerOffsets.get(viewer);
        double y = viewerOffset == null ? offset : viewerOffset;
        if (!sleeping) {
            if (sneaking) {
                if (viewer.getVersion().getMinorVersion() == 12) {
                    y += 1.52;
                } else {
                    y += 1.7;
                }
            } else {
                y += viewer.getVersion().getMinorVersion() == 12 ? 1.8 : 1.84; // Normal
            }
        } else {
            y += viewer.getVersion().getMinorVersion() == 12 ? 0.2 : 0.26; // Sleeping
        }
        return y;
    }

    /**
     * Updates armor stand's metadata for everyone
     */
    public void updateMetadata() {
        for (NameTagPlayer viewer : asm.getNearbyPlayers()) updateMetadata(viewer);
    }

    void updateMetadata(NameTagPlayer viewer) {
        EntityData data = createDataWatcher(property.getFormat(viewer), viewer);
        EntityData old = sent.get(viewer);
        if (old != null && old.flags == data.flags && old.visible == data.visible && old.name.equals(data.name)) return;
        viewer.getEntityView().updateEntityMetadata(entityId, data);
        sent.put(viewer, data);
    }

    public boolean shouldBeInvisibleFor(@NotNull NameTagPlayer viewer, @NotNull String displayName) {
        return isNameVisiblyEmpty(displayName) || !manager.canSee(viewer, owner) ||
                manager.hasHiddenNameTag(owner, viewer) || manager.hasHiddenNameTagVisibilityView(viewer) ||
                (owner.hasInvisibilityPotion() && viewer.getGamemode() != 3);
    }

    public void sendTeleportPacket(@NotNull NameTagPlayer viewer) {
        viewer.getEntityView().teleportEntity(entityId, new Location(manager.getX(owner), getYLocation(viewer), manager.getZ(owner)));
    }

    /**
     * Creates data watcher with specified display name for viewer
     *
     * @param   displayName
     *          armor stand name
     * @param   viewer
     *          player to apply checks against
     * @return  DataWatcher for viewer
     */
    public EntityData createDataWatcher(@NotNull String displayName, @NotNull NameTagPlayer viewer) {
        byte flags = (byte) (manager.isSneaking(owner) ? 34 : 32);
        boolean nameVisible = !shouldBeInvisibleFor(viewer, displayName) && visible;
        return manager.createDataWatcher(viewer, flags, displayName, nameVisible);
    }

    /**
     * Returns Y location where armor stand should be at time of calling.
     * This takes into account everything that affects height, including
     * viewer's game version.
     *
     * @param   viewer
     *          Player looking at the armor stand
     * @return  Location where armor stand should be for specified viewer
     */
    public double getYLocation(@NotNull NameTagPlayer viewer) {
        double y = manager.getY(owner.getPlayer());
        // Preserve the height offsets for vehicles available on the supported servers.
        Object vehicle = manager.getVehicle(owner);
        if (vehicle != null) {
            String type = manager.getEntityType(vehicle);
            double vehicleY = manager.getY(vehicle);
            if (type.contains("horse")) { //covering all 3 horse types
                y = vehicleY + 0.85;
            }
            if (type.equals("donkey")) { //1.11+
                y = vehicleY + 0.525;
            }
            if (type.equals("pig")) {
                y = vehicleY + 0.325;
            }
        } else {
            // Elytra gliding is available on the supported 1.12 server family.
            if (manager.isGliding(owner)) {
                y = manager.getY(owner.getPlayer())-1.22;
            }
        }
        y += getYAdd(manager.isSleeping(owner), manager.isSneaking(owner), viewer);
        return y;
    }
}
