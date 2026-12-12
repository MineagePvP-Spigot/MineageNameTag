package me.mineage.nametag.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.settings.PacketEventsSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmbeddedPacketRuntimeTest {
    private PacketEventsAPI<?> api() {
        PacketEventsAPI<?> api = mock(PacketEventsAPI.class, RETURNS_DEEP_STUBS);
        when(api.getSettings()).thenReturn(new PacketEventsSettings());
        return api;
    }
    @AfterEach void reset() { PacketEvents.setAPI(null); }

    @Test void privateRuntimeLoadsBeforeInitAndTerminatesExactlyOnce() {
        PacketEventsAPI<?> api = api(); when(api.isInitialized()).thenReturn(true);
        EmbeddedPacketRuntime runtime = new EmbeddedPacketRuntime(() -> api);
        assertThrows(IllegalStateException.class, runtime::initialize);
        runtime.load(); runtime.load(); runtime.initialize(); runtime.initialize();
        assertSame(api, PacketEvents.getAPI());
        assertFalse(api.getSettings().shouldCheckForUpdates()); assertFalse(api.getSettings().isKickIfTerminated());
        assertFalse(api.getSettings().reEncodeByDefault());
        runtime.close(); runtime.close();
        InOrder order = inOrder(api); order.verify(api).load(); order.verify(api).init(); order.verify(api).terminate();
        verify(api.getEventManager()).unregisterAllListeners(); assertNull(PacketEvents.getAPI());
        assertThrows(IllegalStateException.class, runtime::load);
    }

    @Test void failedInitializationStillUninjectsTheLoadedRuntime() {
        PacketEventsAPI<?> api = api(); doThrow(new IllegalStateException("failed init")).when(api).init();
        EmbeddedPacketRuntime runtime = new EmbeddedPacketRuntime(() -> api); runtime.load();
        assertThrows(IllegalStateException.class, runtime::initialize); runtime.close();
        verify(api.getInjector()).uninject(); verify(api, never()).terminate();
        verify(api.getEventManager()).unregisterAllListeners(); assertNull(PacketEvents.getAPI());
    }

    @Test void failedLoadIsCleanedAndClosingDoesNotTerminateAnotherInstance() {
        PacketEventsAPI<?> owned = api(), other = api();
        doThrow(new IllegalStateException("failed load")).when(owned).load();
        EmbeddedPacketRuntime runtime = new EmbeddedPacketRuntime(() -> owned);
        assertThrows(IllegalStateException.class, runtime::load);
        PacketEvents.setAPI(other); runtime.close();
        assertSame(other, PacketEvents.getAPI()); verifyNoInteractions(other);
        verify(owned.getInjector()).uninject();
    }
}
