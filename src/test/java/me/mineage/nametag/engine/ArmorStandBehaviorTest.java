package me.mineage.nametag.engine;

import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import me.mineage.nametag.packet.EntityView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ArmorStandBehaviorTest {
    private final NameTagEngine engine = mock(NameTagEngine.class);
    private final BackendArmorStandManager manager = mock(BackendArmorStandManager.class);
    private final NameTagPlayer owner = mock(NameTagPlayer.class);
    private final Property property = mock(Property.class);
    ArmorStandBehaviorTest() {
        when(owner.getProperty("nametag")).thenReturn(property); when(property.get()).thenReturn("Name");
        when(manager.getNearbyPlayers()).thenReturn(new NameTagPlayer[0]);
    }
    @Test void originalPoseOffsetsForBothSupportedClientFamilies() {
        ArmorStand stand = new ArmorStand(engine, manager, owner, "nametag", 0.26, false);
        NameTagPlayer legacy = mock(NameTagPlayer.class), legacy12 = mock(NameTagPlayer.class);
        when(legacy.getVersion()).thenReturn(new NameTagPlayer.Version(ClientVersion.V_1_8));
        when(legacy12.getVersion()).thenReturn(new NameTagPlayer.Version(ClientVersion.V_1_12_2));
        assertEquals(2.10, stand.getYAdd(false, false, legacy), 0.0001); assertEquals(2.06, stand.getYAdd(false, false, legacy12), 0.0001);
        assertEquals(1.96, stand.getYAdd(false, true, legacy), 0.0001); assertEquals(1.78, stand.getYAdd(false, true, legacy12), 0.0001);
        assertEquals(0.52, stand.getYAdd(true, false, legacy), 0.0001); assertEquals(0.46, stand.getYAdd(true, false, legacy12), 0.0001);
    }
    @Test void colorOnlyLinesCollapseAndHiddenRelationalNamesStayInvisible() {
        ArmorStand stand = new ArmorStand(engine, manager, owner, "nametag", 0, false);
        assertTrue(stand.isNameVisiblyEmpty("&a&l")); assertTrue(stand.isNameVisiblyEmpty("<#FFFFFF>&l")); assertFalse(stand.isNameVisiblyEmpty("&aName"));
        NameTagPlayer viewer = mock(NameTagPlayer.class); when(engine.canSee(viewer, owner)).thenReturn(true);
        assertFalse(stand.shouldBeInvisibleFor(viewer, "Name"));
        when(engine.hasHiddenNameTag(owner, viewer)).thenReturn(true); assertTrue(stand.shouldBeInvisibleFor(viewer, "Name"));
    }
    @Test void invisibilityIsCompensatedForSpectatorViewers() {
        ArmorStand stand = new ArmorStand(engine, manager, owner, "nametag", 0, false);
        NameTagPlayer viewer = mock(NameTagPlayer.class); when(engine.canSee(viewer, owner)).thenReturn(true); when(owner.hasInvisibilityPotion()).thenReturn(true);
        when(viewer.getGamemode()).thenReturn(0); assertTrue(stand.shouldBeInvisibleFor(viewer, "Name"));
        when(viewer.getGamemode()).thenReturn(3); assertFalse(stand.shouldBeInvisibleFor(viewer, "Name"));
    }
    @Test void movementCannotRespawnAnUntrackedNametag() {
        ArmorStand stand = new ArmorStand(engine, manager, owner, "nametag", 0, false);
        NameTagPlayer viewer = mock(NameTagPlayer.class); EntityView view = mock(EntityView.class); when(viewer.getEntityView()).thenReturn(view);
        when(manager.isNearby(viewer)).thenReturn(false); stand.move(viewer, new Location(1, 0, 0)); stand.teleport(viewer);
        verifyNoInteractions(view); verify(manager, never()).spawn(viewer);
    }
    @ParameterizedTest @EnumSource(value = ClientVersion.class, names = {"V_1_16_4", "V_1_20", "V_1_21_2"})
    void removedClientVersionsReceiveNoArmorStandSpawn(ClientVersion client) {
        ArmorStand stand = new ArmorStand(engine, manager, owner, "nametag", 0, false);
        NameTagPlayer viewer = mock(NameTagPlayer.class);
        NameTagPlayer.Version excluded = new NameTagPlayer.Version(client);
        when(viewer.getVersion()).thenReturn(excluded);
        // Use the actual version policy for this client.
        when(viewer.supportsUnlimitedTags()).thenReturn(me.mineage.nametag.VersionSupport.supportsMinor(excluded.minor));
        EntityView view = mock(EntityView.class); when(viewer.getEntityView()).thenReturn(view);
        stand.spawn(viewer); verifyNoInteractions(view);
    }
}
