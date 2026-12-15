package me.mineage.nametag.engine;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.settings.PacketEventsSettings;
import me.mineage.nametag.MineageNameTag;
import me.mineage.nametag.config.NameTagConfiguration;
import me.mineage.nametag.hook.Hooks;
import me.mineage.nametag.hook.TabBridge;
import me.mineage.nametag.packet.EntityView;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NameTagDefaultStateTest {
    @ParameterizedTest @EnumSource(value = ServerVersion.class, names = {"V_1_8_8", "V_1_12_2"})
    void joinAndTickSpawnOnlyOtherPlayersNamesByDefault(ServerVersion version) throws Exception {
        try (Harness harness = new Harness(version)) {
            NameTagPlayer alice = harness.join("Alice"), bob = harness.join("Bob");
            assertDefaults(alice); assertDefaults(bob);
            assertTrue(alice.trackedOwners.contains(bob.getUniqueId())); assertTrue(bob.trackedOwners.contains(alice.getUniqueId()));
            harness.engine.tick();
            assertArrayEquals(new NameTagPlayer[]{bob}, alice.unlimitedNametagData.armorStandManager.getNearbyPlayers());
            assertArrayEquals(new NameTagPlayer[]{alice}, bob.unlimitedNametagData.armorStandManager.getNearbyPlayers());
            for (NameTagPlayer viewer : Arrays.asList(alice, bob)) {
                NameTagPlayer other = viewer == alice ? bob : alice;
                ArgumentCaptor<EntityData> metadata = ArgumentCaptor.forClass(EntityData.class);
                verify(viewer.getEntityView()).spawnEntity(anyInt(), any(UUID.class), any(), any(Location.class), metadata.capture());
                assertEquals(other.getPlayer().getName(), metadata.getValue().name);
                assertTrue(metadata.getValue().visible);
                assertEquals("%mineagenametag_preview%", harness.engine.resolver().resolve(viewer.getPlayer(), viewer.getPlayer(), "%mineagenametag_preview%"));
                assertEquals("%nametag-preview%", harness.engine.resolver().resolve(viewer.getPlayer(), viewer.getPlayer(), "%nametag-preview%"));
                assertEquals("false", harness.engine.resolver().resolve(viewer.getPlayer(), viewer.getPlayer(), "%mineagenametag_hidden%"));
            }
        }
    }

    @ParameterizedTest @EnumSource(value = ServerVersion.class, names = {"V_1_8_8", "V_1_12_2"})
    void viewingOtherPlayersRespectsTabViewerAndNormalVisibilityRules(ServerVersion version) throws Exception {
        try (Harness harness = new Harness(version)) {
            NameTagPlayer owner = harness.join("Alice"), viewer = harness.join("Bob"); harness.engine.tick();
            assertDefaults(owner); assertDefaults(viewer); assertFalse(harness.engine.isArmorStandsAlwaysVisible());
            ArmorStand stand = new ArmorStand(harness.engine, owner.unlimitedNametagData.armorStandManager, owner, "nametag", 0, false);
            assertTrue(stand.createDataWatcher("Alice", viewer).visible);
            when(harness.bridge.hidden(owner.getPlayer(), viewer.getPlayer())).thenReturn(true);
            assertFalse(stand.createDataWatcher("Alice", viewer).visible);
            when(harness.bridge.hidden(owner.getPlayer(), viewer.getPlayer())).thenReturn(false);
            assertTrue(stand.createDataWatcher("Alice", viewer).visible);
            viewer.hiddenView = true; assertFalse(stand.createDataWatcher("Alice", viewer).visible); viewer.hiddenView = false;
            when(harness.hooks.canSee(viewer.getPlayer(), owner.getPlayer())).thenReturn(false);
            assertFalse(stand.createDataWatcher("Alice", viewer).visible);
            when(harness.hooks.canSee(viewer.getPlayer(), owner.getPlayer())).thenReturn(true);
            when(owner.getPlayer().hasPotionEffect(PotionEffectType.INVISIBILITY)).thenReturn(true);
            assertFalse(stand.createDataWatcher("Alice", viewer).visible);
            when(owner.getPlayer().hasPotionEffect(PotionEffectType.INVISIBILITY)).thenReturn(false);
            when(harness.hooks.disguised(owner.getPlayer())).thenReturn(true); stand.refresh();
            assertFalse(stand.createDataWatcher("Alice", viewer).visible);
            when(harness.hooks.disguised(owner.getPlayer())).thenReturn(false);
            owner.unlimitedNametagData.onBoat = true; stand.refresh();
            assertFalse(stand.createDataWatcher("Alice", viewer).visible);
            owner.unlimitedNametagData.onBoat = false; stand.refresh();
            assertTrue(stand.createDataWatcher("Alice", viewer).visible);
            assertDefaults(owner); assertDefaults(viewer);
        }
    }

    @ParameterizedTest @EnumSource(value = ServerVersion.class, names = {"V_1_8_8", "V_1_12_2"})
    void toggleIsPerViewerAndRejoiningOrRecreatingTheRendererRestoresViewing(ServerVersion version) throws Exception {
        try (Harness harness = new Harness(version)) {
            NameTagPlayer state = harness.join("Alice"), other = harness.join("Bob");
            Player player = state.getPlayer(); harness.engine.tick();
            assertDefaults(state); assertDefaults(other);
            assertTrue(harness.plugin.onCommand(player, harness.command, "mnt", new String[]{"toggle"}));
            assertTrue(state.hiddenView); assertFalse(other.hiddenView);
            assertEquals("true", harness.engine.resolver().resolve(player, player, "%mineagenametag_hidden%"));
            assertTrue(harness.plugin.onCommand(player, harness.command, "mnt", new String[]{"toggle"}));
            assertDefaults(state); assertDefaults(other);
            ArgumentCaptor<String> chat = ArgumentCaptor.forClass(String.class); verify(player, times(2)).sendMessage(chat.capture());
            assertEquals(Arrays.asList("§cDisabled", "§aEnabled"), chat.getAllValues());

            harness.engine.toggleNameTagVisibilityView(player, false);
            assertTrue(state.hiddenView);
            harness.engine.quit(player); harness.engine.join(player);
            NameTagPlayer rejoined = harness.engine.getPlayer(player.getUniqueId()); assertNotSame(state, rejoined); assertDefaults(rejoined);
            harness.engine.toggleNameTagVisibilityView(player, false);
            NameTagEngine previous = harness.engine; previous.unload(); harness.replaceEngine(); harness.engine.join(player);
            harness.engine.join(other.getPlayer());
            NameTagPlayer reloaded = harness.engine.getPlayer(player.getUniqueId()); assertNotSame(rejoined, reloaded); assertDefaults(reloaded);
            NameTagPlayer reloadedOther = harness.engine.getPlayer(other.getUniqueId());
            harness.engine.tick();
            assertArrayEquals(new NameTagPlayer[]{reloadedOther}, reloaded.unlimitedNametagData.armorStandManager.getNearbyPlayers());
            assertArrayEquals(new NameTagPlayer[]{reloaded}, reloadedOther.unlimitedNametagData.armorStandManager.getNearbyPlayers());
        }
    }

    @ParameterizedTest @EnumSource(value=ServerVersion.class, names={"V_1_8_8","V_1_12_2"})
    void worldChangeRefreshesBothDirectionsAndIgnoresUntrackedViewers(ServerVersion version) throws Exception {
        try (Harness h = new Harness(version)) {
            NameTagPlayer traveler = h.join("Alice"), old = h.join("Bob"), next = h.join("Chris");
            World target = mock(World.class); when(target.getName()).thenReturn("arena");
            when(next.getPlayer().getWorld()).thenReturn(target);
            h.engine.worldChange(next.getPlayer());
            h.engine.tick();
            clearInvocations(next.getEntityView());
            when(traveler.getPlayer().getWorld()).thenReturn(target);
            h.engine.worldChange(traveler.getPlayer());
            assertFalse(old.trackedOwners.contains(traveler.getUniqueId()));
            assertTrue(next.trackedOwners.contains(traveler.getUniqueId()));
            assertTrue(traveler.trackedOwners.contains(next.getUniqueId()));
            h.engine.tick();
            assertTrue(traveler.unlimitedNametagData.armorStandManager.isNearby(next));
            assertFalse(traveler.unlimitedNametagData.armorStandManager.isNearby(old));
        }
    }
    @ParameterizedTest @EnumSource(value=ServerVersion.class, names={"V_1_8_8","V_1_12_2"})
    void idleTagsSendNoRedundantMetadataAndToggleUpdatesImmediately(ServerVersion version) throws Exception {
        try (Harness h = new Harness(version)) {
            h.join("Alice"); NameTagPlayer bob = h.join("Bob"); h.engine.tick();
            EntityView view=bob.getEntityView(); clearInvocations(view);
            for (int tick=0;tick<24;tick++) h.engine.tick();
            verify(view,never()).updateEntityMetadata(anyInt(),any());
            h.engine.toggleNameTagVisibilityView(bob.getPlayer(),false);
            verify(view).updateEntityMetadata(anyInt(),argThat(d -> !d.visible));
            h.engine.toggleNameTagVisibilityView(bob.getPlayer(),false);
            verify(view).updateEntityMetadata(anyInt(),argThat(d -> d.visible));
        }
    }
    @ParameterizedTest @EnumSource(value=ServerVersion.class, names={"V_1_8_8","V_1_12_2"})
    void emptyForOwnerButNotForViewerUsesViewerVisibilityAndOffsets(ServerVersion version) throws Exception {
        try (Harness h = new Harness(version)) {
            h.config.dynamicLines.add(0,"other");
            h.config.properties.add("other");
            h.config.yaml.set("groups._DEFAULT_.other","%rel_badge%");
            PluginManager pm = Bukkit.getPluginManager();
            when(pm.isPluginEnabled("PlaceholderAPI")).thenReturn(true);
            try (MockedStatic<me.clip.placeholderapi.PlaceholderAPI> papi = mockStatic(me.clip.placeholderapi.PlaceholderAPI.class)) {
                papi.when(() -> me.clip.placeholderapi.PlaceholderAPI.setRelationalPlaceholders(any(Player.class),any(Player.class),anyString()))
                    .thenAnswer(a -> ((Player)a.getArgument(0)).getName().equals("Bob") ? "Badge" : "");
                h.join("Alice"); NameTagPlayer bob = h.join("Bob"); h.engine.tick();
                ArgumentCaptor<EntityData> data=ArgumentCaptor.forClass(EntityData.class);
                ArgumentCaptor<Location> loc=ArgumentCaptor.forClass(Location.class);
                verify(bob.getEntityView(), times(2)).spawnEntity(anyInt(),any(),any(),loc.capture(),data.capture());
                assertEquals("Badge",data.getAllValues().get(0).name);
                assertTrue(data.getAllValues().get(0).visible);
                assertEquals(0.26,loc.getAllValues().get(1).getY()-loc.getAllValues().get(0).getY(),0.00001);
            }
        }
    }
    private static void assertDefaults(NameTagPlayer state) {
        assertFalse(state.hiddenView, "Viewing other nametags starts enabled");
    }

    private static final class Harness implements AutoCloseable {
        final PacketEventsAPI<?> api = mock(PacketEventsAPI.class, RETURNS_DEEP_STUBS);
        final MineageNameTag plugin = mock(MineageNameTag.class);
        final TabBridge bridge = mock(TabBridge.class);
        final Hooks hooks = mock(Hooks.class);
        final World world = mock(World.class);
        final Command command = mock(Command.class);
        final NameTagConfiguration config;
        final MockedStatic<Bukkit> bukkit;
        final MockedConstruction<EntityView> views;
        NameTagEngine engine;
        Harness(ServerVersion version) throws Exception {
            PacketEvents.setAPI(api); when(api.getSettings()).thenReturn(new PacketEventsSettings());
            when(api.getServerManager().getVersion()).thenReturn(version);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set(NameTagConfiguration.UNLIMITED + "dynamic-lines", Arrays.asList("nametag"));
            yaml.set("messages.nametag-toggle-on", "&aEnabled"); yaml.set("messages.nametag-toggle-off", "&cDisabled");
            config = new NameTagConfiguration(yaml); when(plugin.configuration()).thenReturn(config); setPluginField("configuration", config);
            when(plugin.tab()).thenReturn(bridge); when(bridge.active()).thenReturn(true); when(plugin.hooks()).thenReturn(hooks);
            when(hooks.group(any())).thenReturn("default"); when(hooks.canSee(any(), any())).thenReturn(true);
            when(world.getName()).thenReturn("world");
            doCallRealMethod().when(plugin).onCommand(any(CommandSender.class), any(Command.class), anyString(), any(String[].class));
            doCallRealMethod().when(plugin).message(any(CommandSender.class), anyString());
            bukkit = mockStatic(Bukkit.class); bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
            bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
            views = mockConstruction(EntityView.class); replaceEngine();
        }
        void replaceEngine() throws Exception {
            engine = new NameTagEngine(plugin, config); when(plugin.engine()).thenReturn(engine); setPluginField("engine", engine);
        }
        NameTagPlayer join(String name) {
            Player player = mock(Player.class); UUID id = UUID.randomUUID();
            when(player.getUniqueId()).thenReturn(id); when(player.getName()).thenReturn(name); when(player.getEntityId()).thenReturn(id.hashCode());
            when(player.getWorld()).thenReturn(world); when(player.getLocation()).thenReturn(new org.bukkit.Location(world, 0, 64, 0));
            when(player.getGameMode()).thenReturn(GameMode.SURVIVAL); when(player.hasPermission("mineagenametag.toggle")).thenReturn(true);
            when(api.getPlayerManager().getUser(player)).thenReturn(null); when(bridge.profileName(player)).thenReturn(name);
            engine.join(player); return engine.getPlayer(id);
        }
        private void setPluginField(String name, Object value) throws Exception {
            Field field = MineageNameTag.class.getDeclaredField(name); field.setAccessible(true); field.set(plugin, value);
        }
        @Override public void close() {
            views.close(); bukkit.close(); PacketEvents.setAPI(null);
        }
    }
}
