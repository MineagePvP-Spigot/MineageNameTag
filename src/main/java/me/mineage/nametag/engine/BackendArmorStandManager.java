// Derived from TAB 4.1.9 by NEZNAMY (Apache-2.0).
// Modified for MineageNameTag by DebuffPvP: isolated namespace and standalone adapters.
package me.mineage.nametag.engine;

import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public class BackendArmorStandManager {

    /** Space in blocks between armor stand lines */
    private static final double SPACE_BETWEEN_LINES = 0.26;

    private final NameTagEngine nameTagX;

    private final NameTagPlayer owner;

    @Getter private boolean sneaking;

    /** Armor stands in an array for speed while iterating */
    private final ArmorStand[] armorStandArray;
    private final int[] entityIds;

    /** Players in entity tracking range of owner */
    private final Set<NameTagPlayer> nearbyPlayerList = new LinkedHashSet<>();

    /** Nearby players in an array for speed while iterating */
    @Getter private NameTagPlayer[] nearbyPlayers = new NameTagPlayer[0];

    /**
     * Constructs new instance with given parameters and loads armor stands.
     *
     * @param   nameTagX
     *          Main feature
     * @param   owner
     *          Owner of this armor stand manager
     */
    public BackendArmorStandManager(@NotNull NameTagEngine nameTagX, @NotNull NameTagPlayer owner) {
        this.nameTagX = (NameTagEngine) nameTagX;
        this.owner = owner;
        sneaking = this.nameTagX.isSneaking(owner);
        owner.setProperty(nameTagX, NameTagConstants.Property.NAMETAG, owner.getProperty(NameTagConstants.Property.TAGPREFIX).getCurrentRawValue()
                + owner.getProperty(NameTagConstants.Property.CUSTOMTAGNAME).getCurrentRawValue()
                + owner.getProperty(NameTagConstants.Property.TAGSUFFIX).getCurrentRawValue());
        double height = nameTagX.getDynamicLineOffset();
        List<ArmorStand> armorStands = new ArrayList<>();
        for (String line : nameTagX.getDynamicLines()) {
            armorStands.add(new ArmorStand((NameTagEngine) nameTagX, this, owner, line, height, false));
            height += SPACE_BETWEEN_LINES;
        }
        for (Map.Entry<String, Object> line : nameTagX.getStaticLines().entrySet()) {
            armorStands.add(new ArmorStand((NameTagEngine) nameTagX, this, owner, line.getKey(), Double.parseDouble(line.getValue().toString()), true));
        }
        armorStandArray = armorStands.toArray(new ArmorStand[0]);
        entityIds = new int[armorStandArray.length];
        for (int i = 0; i < armorStandArray.length; i++) entityIds[i] = armorStandArray[i].getEntityId();
        fixArmorStandHeights();
    }

    /**
     * Teleports armor stands to player's current location for specified viewer
     *
     * @param   viewer
     *          player to teleport armor stands for
     */
    public void teleport(@NotNull NameTagPlayer viewer) {
        for (ArmorStand a : armorStandArray) a.teleport(viewer);
    }

    /**
     * Moves armor stands to match player move packet.
     *
     * @param   viewer
     *          player to move armor stands for
     * @param   diff
     *          Move diff
     */
    public void move(@NotNull NameTagPlayer viewer, @NotNull Location diff) {
        for (ArmorStand a : armorStandArray) a.move(viewer, diff);
    }

    /**
     * Teleports armor stands to player's current location for all nearby players
     */
    public void teleport() {
        for (ArmorStand a : armorStandArray) a.teleport();
    }

    /**
     * Returns {@code true} if requested player is nearby, {@code false} if not
     *
     * @param   viewer
     *          Player to check for
     * @return  {@code true} if player nearby, {@code false} if not
     */
    public boolean isNearby(@NotNull NameTagPlayer viewer) {
        return nearbyPlayerList.contains(viewer);
    }

    /**
     * Sets sneak value of armor stands to specified value
     *
     * @param   sneaking
     *          new sneaking status
     */
    public void sneak(boolean sneaking) {
        this.sneaking = sneaking;
        if (nameTagX.isFlying(owner)) {
            // Do not teleport if flying to keep in sync with vanilla position bug
            updateMetadata();
            return;
        }
        for (NameTagPlayer viewer : nearbyPlayers) {
            // Respawning skips the teleport animation on the retained versions.
            respawn(viewer);
        }
    }

    /**
     * Performs respawn operation on all armor stands to skip teleport animation
     */
    public void respawn() {
        for (NameTagPlayer viewer : nearbyPlayers) {
            respawn(viewer);
        }
    }

    public void respawn(@NotNull NameTagPlayer viewer) {
        // 1.8.0 will not see entity that respawned in the same tick
        // creating new delayed task every time someone sneaks can be abused and cause OOM
        // RIP 1.8.0
        if (!isNearby(viewer)) return;
        if (entityIds.length > 0) viewer.getEntityView().destroyEntities(entityIds);
        layout(viewer, true);
    }

    /**
     * Spawns all armor stands for specified viewer and adds them into nearby players
     *
     * @param   viewer
     *          player to spawn armor stands for
     */
    public void spawn(@NotNull NameTagPlayer viewer) {
        if (!viewer.supportsUnlimitedTags()) return;
        if (!nearbyPlayerList.add(viewer)) return;
        nearbyPlayers = nearbyPlayerList.toArray(new NameTagPlayer[0]);
        layout(viewer, true);
    }

    /**
     * Fixes heights of all armor stands due to dynamic lines
     */
    public void fixArmorStandHeights() {
        if (nearbyPlayers.length != 0) {
            for (NameTagPlayer viewer : nearbyPlayers) layout(viewer, false);
            return;
        }
        double currentY = nameTagX.getDynamicLineOffset();
        for (ArmorStand as : armorStandArray) {
            if (as.isStaticOffset()) continue;
            if (!as.isNameVisiblyEmpty(as.getProperty().get())) {
                as.setOffset(currentY);
                currentY += SPACE_BETWEEN_LINES;
            }
        }
    }

    /**
     * Removes specified player from list of nearby players
     *
     * @param   viewer
     *          player to remove
     */
    public void unregisterPlayer(@NotNull NameTagPlayer viewer) {
        if (!nearbyPlayerList.remove(viewer)) return;
        for (ArmorStand stand : armorStandArray) stand.forget(viewer);
        nearbyPlayers = nearbyPlayerList.toArray(new NameTagPlayer[0]);
    }

    private void layout(NameTagPlayer viewer, boolean spawning) {
        double height = nameTagX.getDynamicLineOffset();
        for (ArmorStand stand : armorStandArray) {
            stand.position(viewer, height, spawning);
            if (spawning) stand.spawn(viewer);
            if (!stand.isStaticOffset() && stand.hasText(viewer)) height += SPACE_BETWEEN_LINES;
        }
    }

    public void updateVisibility(boolean force) {
        for (ArmorStand a : armorStandArray) a.updateVisibility(force);
    }

    /**
     * Sends destroy packet of all armor stands to specified player and removes them from nearby players list
     *
     * @param   viewer
     *          player to destroy armor stands for
     */
    public void destroy(@NotNull NameTagPlayer viewer) {
        if (!isNearby(viewer)) return;
        if (entityIds.length > 0) viewer.getEntityView().destroyEntities(entityIds);
        unregisterPlayer(viewer);
    }

    public void destroy() {
        if (nearbyPlayers.length == 0) return;
        for (NameTagPlayer viewer : nearbyPlayers) {
            if (entityIds.length > 0) viewer.getEntityView().destroyEntities(entityIds);
            for (ArmorStand stand : armorStandArray) stand.forget(viewer);
        }
        nearbyPlayerList.clear();
        nearbyPlayers = new NameTagPlayer[0];
    }

    public void refresh(boolean force) {
        boolean fix = false;
        for (ArmorStand as : armorStandArray) {
            if (as.getProperty().update() || force || as.getProperty().isRelational()) {
                as.refresh();
                fix = true;
            }
        }
        if (fix) fixArmorStandHeights();
    }

    public void updateMetadata() {
        for (NameTagPlayer viewer : nearbyPlayers) {
            updateMetadata(viewer);
        }
    }

    public void updateMetadata(@NotNull NameTagPlayer viewer) {
        if (!isNearby(viewer)) return;
        for (ArmorStand stand : armorStandArray) stand.updateMetadata(viewer);
        layout(viewer, false);
    }
}
