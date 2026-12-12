package me.mineage.nametag.engine;

import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VehicleRefresherTest {
    private final NameTagEngine engine = mock(NameTagEngine.class);
    private final VehicleRefresher refresher = new VehicleRefresher(engine);

    @Test void nonRidingPlayersNeedNoForcedTeleports() throws Exception {
        Fixture first = new Fixture(), second = new Fixture();
        when(engine.players()).thenReturn(Arrays.asList(first.owner, second.owner));

        refresher.refresh();

        verifyNoInteractions(first.manager, second.manager);
        assertTrue(refresher.vehicleIds().isEmpty());
    }

    @Test void ridersBroadcastAndKeepTheVehicleIndexCurrent() throws Exception {
        Fixture first = new Fixture(), second = new Fixture();
        Entity sharedVehicle = vehicle(42, EntityType.MINECART);
        when(first.player.getVehicle()).thenReturn(sharedVehicle);
        when(second.player.getVehicle()).thenReturn(sharedVehicle);
        when(engine.players()).thenReturn(Arrays.asList(first.owner, second.owner));

        refresher.refresh();

        assertEquals(Collections.singleton(42), refresher.vehicleIds());
        assertEquals(Arrays.asList(first.owner, second.owner), refresher.passengers(42));
        for (Fixture fixture : Arrays.asList(first, second)) {
            verify(fixture.manager).respawn();
            verify(fixture.manager).updateVisibility(true);
            verify(fixture.manager).teleport();
            verifyNoMoreInteractions(fixture.manager);
        }

        clearInvocations(first.manager, second.manager);
        refresher.refresh();

        assertEquals(Arrays.asList(first.owner, second.owner), refresher.passengers(42), "Polling must not duplicate passengers");
        verify(first.manager).teleport();
        verify(second.manager).teleport();
        verifyNoMoreInteractions(first.manager, second.manager);

        clearInvocations(first.manager, second.manager);
        Entity nextVehicle = vehicle(73, EntityType.MINECART);
        when(first.player.getVehicle()).thenReturn(null);
        when(second.player.getVehicle()).thenReturn(nextVehicle);
        refresher.refresh();

        assertEquals(Collections.singleton(73), refresher.vehicleIds());
        assertTrue(refresher.passengers(42).isEmpty(), "The previous vehicle must lose its passengers");
        assertEquals(Collections.singletonList(second.owner), refresher.passengers(73));
        verify(first.manager).respawn();
        verify(first.manager).updateVisibility(true);
        verifyNoMoreInteractions(first.manager);
        verify(second.manager).respawn();
        verify(second.manager).updateVisibility(true);
        verify(second.manager).teleport();
        verifyNoMoreInteractions(second.manager);
    }

    @Test void boatVisibilitySettingChangesStillRefreshAnUnchangedVehicle() throws Exception {
        Fixture fixture = new Fixture();
        Entity boat = vehicle(42, EntityType.BOAT);
        when(engine.players()).thenReturn(Collections.singletonList(fixture.owner));
        when(fixture.player.getVehicle()).thenReturn(boat);
        when(engine.isDisableOnBoats()).thenReturn(true);

        refresher.refresh();

        assertTrue(fixture.owner.unlimitedNametagData.onBoat);
        verify(fixture.manager).respawn();
        verify(fixture.manager).updateVisibility(true);
        verify(fixture.manager).teleport();
        verifyNoMoreInteractions(fixture.manager);

        clearInvocations(fixture.manager);
        when(engine.isDisableOnBoats()).thenReturn(false);
        refresher.refresh();

        assertFalse(fixture.owner.unlimitedNametagData.onBoat);
        assertEquals(Collections.singletonList(fixture.owner), refresher.passengers(42));
        verify(fixture.manager).respawn();
        verify(fixture.manager).updateVisibility(true);
        verify(fixture.manager).teleport();
        verifyNoMoreInteractions(fixture.manager);
    }

    private static Entity vehicle(int id, EntityType type) {
        Entity vehicle = mock(Entity.class);
        when(vehicle.getEntityId()).thenReturn(id);
        when(vehicle.getType()).thenReturn(type);
        return vehicle;
    }

    private static final class Fixture {
        final Player player = mock(Player.class);
        final NameTagPlayer owner = mock(NameTagPlayer.class);
        final BackendArmorStandManager manager = mock(BackendArmorStandManager.class);

        Fixture() throws Exception {
            Field data = NameTagPlayer.class.getDeclaredField("unlimitedNametagData");
            data.setAccessible(true);
            data.set(owner, new NameTagPlayer.PlayerData());
            owner.unlimitedNametagData.armorStandManager = manager;
            when(owner.getPlayer()).thenReturn(player);
            when(owner.getUniqueId()).thenReturn(UUID.randomUUID());
        }
    }
}
