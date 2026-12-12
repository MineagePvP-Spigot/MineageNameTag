package me.mineage.nametag;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import me.mineage.nametag.engine.NameTagEngine;
import me.mineage.nametag.engine.NameTagPlayer;
import me.mineage.nametag.packet.EntityView;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VersionSupportTest {
    @Test void onlyRequestedFamiliesAreAcceptedIncludingBukkitReleaseSuffixes() {
        for (String version : new String[]{"1.8", "1.8.8-R0.1-SNAPSHOT", "1.8.9", "1.12", "1.12.1", "1.12.2-R0.1-SNAPSHOT"})
            assertTrue(VersionSupport.supportsMinor(VersionSupport.requireSupported(version)), version);
        for (int minor : new int[]{9, 10, 11, 13, 14, 15, 16, 17, 18, 19, 20, 21})
            assertThrows(IllegalStateException.class, () -> VersionSupport.requireSupported("1." + minor + ".0-R0.1-SNAPSHOT"));
        for (String unknown : new String[]{null, "unknown", "1.7.10", "1.20.6", "1.21.2-R0.1-SNAPSHOT", "1.22", "26.1", "1.8x", ""})
            assertThrows(IllegalStateException.class, () -> VersionSupport.requireSupported(unknown));
    }

    @Test void packetEventsClientAndServerCatalogsFollowTheSamePolicy() {
        for (ClientVersion client : ClientVersion.values()) {
            int minor = VersionSupport.minor(client.getReleaseName());
            boolean allowed = minor == 8 || minor == 12;
            assertEquals(allowed, VersionSupport.supportsMinor(minor), client.name());
        }
        assertEquals(10, EntityView.armorStandIndex(ServerVersion.V_1_8_8));
        assertEquals(11, EntityView.armorStandIndex(ServerVersion.V_1_12_2));
        for (ServerVersion server : ServerVersion.values()) {
            int minor = VersionSupport.minor(server.name().substring(2).replace('_', '.'));
            if (minor == 8 || minor == 12) assertEquals(minor == 8 ? 10 : 11, EntityView.armorStandIndex(server), server.name());
            else assertThrows(IllegalStateException.class, () -> EntityView.armorStandIndex(server), server.name());
        }
    }

    @Test void excludedViewersKeepTheirExistingVanillaOrTabVisibility() {
        NameTagPlayer viewer = mock(NameTagPlayer.class);
        when(viewer.supportsUnlimitedTags()).thenReturn(false);
        // The gate precedes TAB, config and owner checks, so no visibility is altered.
        NameTagEngine engine = mock(NameTagEngine.class, CALLS_REAL_METHODS);
        assertFalse(engine.hideVanilla(mock(NameTagPlayer.class), viewer));
    }
}
