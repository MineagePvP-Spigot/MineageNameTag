package me.mineage.nametag.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.*;
import me.mineage.nametag.MineageNameTag;
import me.mineage.nametag.config.NameTagConfiguration;
import me.mineage.nametag.engine.*;
import me.mineage.nametag.hook.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TabTeamVisibilityTest {
    private NameTagEngine engine;
    private NameTagConfiguration config;
    private TabBridge bridge;
    private NameTagPlayer owner, viewer;
    private PacketEventsAPI<?> api;
    private World world;

    @BeforeEach void setup() {
        api = mock(PacketEventsAPI.class, RETURNS_DEEP_STUBS); PacketEvents.setAPI(api);
        when(api.getSettings()).thenReturn(new com.github.retrooper.packetevents.settings.PacketEventsSettings());
        when(api.getServerManager().getVersion()).thenReturn(ServerVersion.V_1_12_2);
        MineageNameTag plugin = mock(MineageNameTag.class); bridge = mock(TabBridge.class);
        config = new NameTagConfiguration(new YamlConfiguration());
        when(plugin.configuration()).thenReturn(config); when(plugin.tab()).thenReturn(bridge); when(bridge.active()).thenReturn(true);
        Hooks hooks = mock(Hooks.class); when(plugin.hooks()).thenReturn(hooks);
        when(hooks.group(any())).thenReturn("default"); when(hooks.canSee(any(), any())).thenReturn(true);
        engine = new NameTagEngine(plugin, config); when(plugin.engine()).thenReturn(engine);
        world = mock(World.class); when(world.getName()).thenReturn("world");
        owner = join("Alice"); viewer = join("Bob");
    }
    @AfterEach void cleanup() { PacketEvents.setAPI(null); }

    private NameTagPlayer join(String name) {
        Player player = mock(Player.class); UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id); when(player.getName()).thenReturn(name);
        when(player.getEntityId()).thenReturn(id.hashCode()); when(player.getWorld()).thenReturn(world);
        when(player.getLocation()).thenReturn(new org.bukkit.Location(world, 0, 64, 0));
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(api.getPlayerManager().getUser(player)).thenReturn(null);
        when(bridge.profileName(player)).thenReturn(name);
        engine.join(player); return engine.getPlayer(id);
    }
    private ScoreBoardTeamInfo info(NameTagVisibility visibility) {
        return new ScoreBoardTeamInfo(Component.text("TAB"), Component.text("PREFIX"), Component.text("SUFFIX"),
                visibility, CollisionRule.NEVER, NamedTextColor.RED, OptionData.FRIENDLY_FIRE);
    }
    private void create(NameTagPlayer viewer, String team, NameTagVisibility visibility, String member) {
        engine.teams().observe(viewer.getUniqueId(), new WrapperPlayServerTeams(team, TeamMode.CREATE, info(visibility), member));
    }

    @Test void removedOwnerReleasesAllPerViewerFormattingState() throws Exception {
        when(bridge.active()).thenReturn(false);
        engine.teams().refresh();
        java.lang.reflect.Field field=TeamController.class.getDeclaredField("ownedValues");
        field.setAccessible(true);
        Map<?,?> values=(Map<?,?>)((Map<?,?>)field.get(engine.teams())).get(viewer.getUniqueId());
        assertTrue(values.containsKey(owner.getUniqueId()));
        engine.quit(owner.getPlayer());
        assertFalse(values.containsKey(owner.getUniqueId()));
    }
    @Test void supersededTeamDoesNotBlockStandaloneFormattingAfterItsReplacementIsRemoved() throws Exception {
        when(bridge.active()).thenReturn(false);
        create(viewer,"one",NameTagVisibility.NEVER,"Alice");
        create(viewer,"two",NameTagVisibility.NEVER,"Alice");
        engine.teams().observe(viewer.getUniqueId(), new WrapperPlayServerTeams("two", TeamMode.REMOVE, (ScoreBoardTeamInfo)null));
        engine.teams().refresh();
        java.lang.reflect.Field field=TeamController.class.getDeclaredField("owned");
        field.setAccessible(true);
        Map<?,?> values=(Map<?,?>)((Map<?,?>)field.get(engine.teams())).get(viewer.getUniqueId());
        assertTrue(values.containsKey(owner.getUniqueId()));
    }
    @Test void originalTabHiddenPacketHidesNamesWithoutAnApiHideFlag() {
        assertFalse(bridge.hidden(owner.getPlayer(), viewer.getPlayer()));
        // TAB 6.2.0 command/condition/opaque reasons use NEVER even when its API_HIDE query is false.
        create(viewer, "tab-sorted", NameTagVisibility.NEVER, "Alice");
        assertTrue(engine.hasHiddenNameTag(owner, viewer));
        Property name = new Property(owner, engine.resolver(), "Name");
        owner.setProperty(engine, "nametag", "Name");
        BackendArmorStandManager manager = mock(BackendArmorStandManager.class);
        when(manager.getNearbyPlayers()).thenReturn(new NameTagPlayer[0]);
        ArmorStand stand = new ArmorStand(engine, manager, owner, "nametag", 0, false);
        assertTrue(stand.shouldBeInvisibleFor(viewer, name.get()));
    }

    @Test void ownVanillaSuppressionDoesNotHideTheArmorStandName() {
        create(viewer, "tab-sorted", NameTagVisibility.ALWAYS, "Alice");
        engine.teams().refresh(); assertFalse(engine.hasHiddenNameTag(owner, viewer));
        WrapperPlayServerTeams update = new WrapperPlayServerTeams("tab-sorted", TeamMode.UPDATE, info(NameTagVisibility.ALWAYS), Collections.emptyList());
        assertTrue(engine.teams().observe(viewer.getUniqueId(), update));
        assertEquals(NameTagVisibility.NEVER, update.getTeamInfo().get().getTagVisibility());
        assertFalse(engine.hasHiddenNameTag(owner, viewer), "Mineage's replacement NEVER must not replace TAB's original state");
    }

    @Test void viewerSpecificProfileMembershipTracksShowAddRemoveAndTeamRemoval() {
        NameTagPlayer otherViewer = join("Charlie"); owner.expectedProfileName = "Nick";
        create(viewer, "tab-sorted", NameTagVisibility.NEVER, "Nick");
        assertTrue(engine.hasHiddenNameTag(owner, viewer)); assertFalse(engine.hasHiddenNameTag(owner, otherViewer));
        engine.teams().observe(viewer.getUniqueId(), new WrapperPlayServerTeams("tab-sorted", TeamMode.UPDATE, info(NameTagVisibility.ALWAYS), Collections.emptyList()));
        assertFalse(engine.hasHiddenNameTag(owner, viewer));
        engine.teams().observe(viewer.getUniqueId(), new WrapperPlayServerTeams("tab-sorted", TeamMode.UPDATE, info(NameTagVisibility.NEVER), Collections.emptyList()));
        assertTrue(engine.hasHiddenNameTag(owner, viewer));
        engine.teams().observe(viewer.getUniqueId(), new WrapperPlayServerTeams("tab-sorted", TeamMode.REMOVE_ENTITIES, (ScoreBoardTeamInfo) null, "Nick"));
        assertFalse(engine.hasHiddenNameTag(owner, viewer));
        engine.teams().observe(viewer.getUniqueId(), new WrapperPlayServerTeams("tab-sorted", TeamMode.ADD_ENTITIES, (ScoreBoardTeamInfo) null, "Nick"));
        assertTrue(engine.hasHiddenNameTag(owner, viewer));
        engine.teams().observe(viewer.getUniqueId(), new WrapperPlayServerTeams("tab-sorted", TeamMode.REMOVE, (ScoreBoardTeamInfo) null));
        assertFalse(engine.hasHiddenNameTag(owner, viewer));
    }

    @Test void newTeamMembershipWinsOverStaleHiddenTeam() {
        create(viewer, "old-hidden-team", NameTagVisibility.NEVER, "Alice");
        assertTrue(engine.hasHiddenNameTag(owner, viewer));
        create(viewer, "new-visible-team", NameTagVisibility.ALWAYS, "Alice");
        assertFalse(engine.hasHiddenNameTag(owner, viewer));
        engine.teams().observe(viewer.getUniqueId(), new WrapperPlayServerTeams("old-hidden-team", TeamMode.UPDATE, info(NameTagVisibility.NEVER), Collections.emptyList()));
        assertFalse(engine.hasHiddenNameTag(owner, viewer));
    }

    @Test void visibilitySettingAndInactiveTabDisableThePacketVisibilityBridge() {
        create(viewer, "tab-sorted", NameTagVisibility.NEVER, "Alice"); assertTrue(engine.hasHiddenNameTag(owner, viewer));
        config.yaml.set("tab-compatibility.respect-tab-visibility", false); assertFalse(engine.hasHiddenNameTag(owner, viewer));
        config.yaml.set("tab-compatibility.respect-tab-visibility", true); when(bridge.active()).thenReturn(false);
        assertFalse(engine.hasHiddenNameTag(owner, viewer));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void retiredAlwaysVisibleFlagCannotBypassNormalVisibilityOrTabHides(boolean oldValue) {
        config.yaml.set(NameTagConfiguration.UNLIMITED + "always-visible", oldValue);
        assertFalse(engine.isArmorStandsAlwaysVisible());
        owner.setProperty(engine, "nametag", "Name");
        BackendArmorStandManager manager = mock(BackendArmorStandManager.class);
        when(manager.getNearbyPlayers()).thenReturn(new NameTagPlayer[0]);
        ArmorStand stand = new ArmorStand(engine, manager, owner, "nametag", 0, false);
        assertTrue(stand.calculateVisibility());
        owner.hidden = true; assertFalse(stand.calculateVisibility()); owner.hidden = false;
        owner.unlimitedNametagData.onBoat = true; assertFalse(stand.calculateVisibility()); owner.unlimitedNametagData.onBoat = false;
        when(owner.getPlayer().getGameMode()).thenReturn(GameMode.SPECTATOR);
        assertFalse(stand.calculateVisibility());
        when(owner.getPlayer().getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(engine.plugin().hooks().disguised(owner.getPlayer())).thenReturn(true);
        assertFalse(stand.calculateVisibility());
        when(engine.plugin().hooks().disguised(owner.getPlayer())).thenReturn(false);
        assertTrue(stand.calculateVisibility());
        create(viewer, "tab-sorted", NameTagVisibility.NEVER, "Alice");
        assertTrue(stand.shouldBeInvisibleFor(viewer, "Name"));
        engine.teams().observe(viewer.getUniqueId(), new WrapperPlayServerTeams("tab-sorted", TeamMode.UPDATE, info(NameTagVisibility.ALWAYS), Collections.emptyList()));
        assertFalse(stand.shouldBeInvisibleFor(viewer, "Name"));
    }

    @Test void originalVisibilityAndMembershipSurviveRendererReload() {
        create(viewer, "tab-sorted", NameTagVisibility.NEVER, "Alice");
        TeamController previous = engine.teams(); previous.unload();
        NameTagEngine replacement = new NameTagEngine(engine.plugin(), config);
        replacement.teams().copyExternalFrom(previous);
        assertTrue(replacement.hasHiddenNameTag(owner, viewer));
        replacement.teams().observe(viewer.getUniqueId(), new WrapperPlayServerTeams("tab-sorted", TeamMode.UPDATE, info(NameTagVisibility.ALWAYS), Collections.emptyList()));
        assertFalse(replacement.hasHiddenNameTag(owner, viewer));
        assertTrue(engine.hasHiddenNameTag(owner, viewer), "The replacement must not mutate the old controller's snapshots");
    }
}
