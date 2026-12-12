package me.mineage.nametag;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import me.mineage.nametag.api.NameTagPreview;
import me.mineage.nametag.config.NameTagConfiguration;
import me.mineage.nametag.engine.NameTagEngine;
import me.mineage.nametag.engine.NameTagPlayer;
import me.mineage.nametag.hook.MineageExpansion;
import me.mineage.nametag.hook.TabBridge;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlaceholderExpansionLifecycleTest {
    static Stream<Arguments> pluginStates() {
        return Stream.of(false, true).flatMap(enabled -> Stream.<Boolean>of(null, false, true)
                .map(retiredFlag -> Arguments.of(enabled, retiredFlag)));
    }

    @ParameterizedTest @MethodSource("pluginStates")
    void expansionFollowsPlaceholderApiAvailabilityAndIgnoresTheRetiredConfigFlag(boolean placeholderApiEnabled, Boolean retiredFlag) throws Exception {
        MineageNameTag plugin = mock(MineageNameTag.class);
        YamlConfiguration yaml = new YamlConfiguration();
        if (retiredFlag != null) yaml.set("placeholderapi.register-expansion", retiredFlag);
        setField(plugin, "configuration", new NameTagConfiguration(yaml));
        setField(plugin, "tab", mock(TabBridge.class));
        PluginManager plugins = mock(PluginManager.class);
        when(plugins.isPluginEnabled("PlaceholderAPI")).thenReturn(placeholderApiEnabled);
        ServicesManager services = mock(ServicesManager.class);
        BukkitScheduler scheduler = mock(BukkitScheduler.class);
        PacketEventsAPI<?> packets = mock(PacketEventsAPI.class, RETURNS_DEEP_STUBS);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<PacketEvents> packetEvents = mockStatic(PacketEvents.class);
             MockedConstruction<NameTagEngine> engines = mockConstruction(NameTagEngine.class);
             MockedConstruction<MineageExpansion> expansions = mockConstruction(MineageExpansion.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
            bukkit.when(Bukkit::getServicesManager).thenReturn(services);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(Collections.emptyList());
            packetEvents.when(PacketEvents::getAPI).thenReturn(packets);

            invoke(plugin, "start");
            assertEquals(1, engines.constructed().size());
            ArgumentCaptor<NameTagPreview> preview = ArgumentCaptor.forClass(NameTagPreview.class);
            verify(services).register(eq(NameTagPreview.class), preview.capture(), same(plugin), eq(ServicePriority.Normal));
            assertDoesNotThrow(() -> preview.getValue().setNameTagPreview(null, true));
            verify(plugins).isPluginEnabled("PlaceholderAPI");
            if (placeholderApiEnabled) {
                assertEquals(1, expansions.constructed().size(), "Registration is automatic even with an old false value");
                MineageExpansion expansion = expansions.constructed().get(0);
                assertSame(expansion, getField(plugin, "expansion"));
                verify(expansion).register();
                invoke(plugin, "stop");
                verify(expansion).unregister();
            } else {
                assertTrue(expansions.constructed().isEmpty(), "Missing or disabled PlaceholderAPI does not create an expansion");
                assertNull(getField(plugin, "expansion"));
                invoke(plugin, "stop");
            }
            assertNull(getField(plugin, "expansion"));
            verify(engines.constructed().get(0)).unload();
        }
    }

    @Test void expansionReportsHiddenStateAndRejectsTheRetiredPreviewPlaceholder() {
        MineageNameTag plugin = mock(MineageNameTag.class);
        NameTagEngine engine = mock(NameTagEngine.class);
        Player player = mock(Player.class);
        UUID id = UUID.randomUUID();
        NameTagPlayer state = mock(NameTagPlayer.class);
        when(plugin.engine()).thenReturn(engine);
        when(player.getUniqueId()).thenReturn(id);
        when(engine.getPlayer(id)).thenReturn(state);
        MineageExpansion expansion = new MineageExpansion(plugin);
        assertEquals("false", expansion.onPlaceholderRequest(player, "hidden"));
        state.hiddenView = true;
        assertEquals("true", expansion.onPlaceholderRequest(player, "hidden"));
        assertNull(expansion.onPlaceholderRequest(player, "preview"));
    }

    private static void invoke(MineageNameTag plugin, String name) throws Exception {
        Method method = MineageNameTag.class.getDeclaredMethod(name);
        method.setAccessible(true); method.invoke(plugin);
    }
    private static void setField(MineageNameTag plugin, String name, Object value) throws Exception {
        Field field = MineageNameTag.class.getDeclaredField(name);
        field.setAccessible(true); field.set(plugin, value);
    }
    private static Object getField(MineageNameTag plugin, String name) throws Exception {
        Field field = MineageNameTag.class.getDeclaredField(name);
        field.setAccessible(true); return field.get(plugin);
    }
}
