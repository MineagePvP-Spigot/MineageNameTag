package me.mineage.nametag.packet;

import com.github.retrooper.packetevents.*;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.*;
import me.mineage.nametag.MineageNameTag;
import me.mineage.nametag.engine.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PacketTransportTest {
    private PacketEventsAPI<?> api;
    @BeforeEach void bootstrap() {
        api = mock(PacketEventsAPI.class, RETURNS_DEEP_STUBS); PacketEvents.setAPI(api);
        when(api.getSettings()).thenReturn(new com.github.retrooper.packetevents.settings.PacketEventsSettings());
        when(api.getServerManager().getVersion()).thenReturn(ServerVersion.V_1_12_2);
    }
    @AfterEach void cleanup() { PacketEvents.setAPI(null); }
    @ParameterizedTest @EnumSource(value = ServerVersion.class, names = {"V_1_8_8", "V_1_12_2"})
    void metadataUsesServerSchemaAndRetainsUnlimitedText(ServerVersion version) {
        when(api.getServerManager().getVersion()).thenReturn(version);
        EntityView view = new EntityView(mock(NameTagPlayer.class)); String text = "A long unlimited name beyond the sixteen-character scoreboard limit";
        List<com.github.retrooper.packetevents.protocol.entity.data.EntityData<?>> data = view.metadata(new me.mineage.nametag.engine.EntityData((byte) 32, text, true));
        assertEquals((byte) 32, data.get(0).getValue()); assertEquals(2, data.get(1).getIndex());
        assertEquals(EntityView.armorStandIndex(version), data.get(3).getIndex()); assertEquals((byte) 16, data.get(3).getValue());
        assertEquals(EntityDataTypes.STRING, data.get(1).getType());
        assertTrue(((String) data.get(1).getValue()).length() > 16);
        assertEquals(3, data.get(2).getIndex());
        boolean is12 = version == ServerVersion.V_1_12_2;
        assertEquals(is12 ? EntityDataTypes.BOOLEAN : EntityDataTypes.BYTE, data.get(2).getType());
        assertEquals(is12 ? Boolean.TRUE : Byte.valueOf((byte) 1), data.get(2).getValue());
    }
    @ParameterizedTest @EnumSource(value = ServerVersion.class, names = {"V_1_8_8", "V_1_12_2"})
    void legacyTeleportAndSpawnStayOnLegacyPackets(ServerVersion version) {
        when(api.getServerManager().getVersion()).thenReturn(version);
        NameTagPlayer viewer = mock(NameTagPlayer.class); Player player = mock(Player.class); User user = mock(User.class);
        when(viewer.getPlayer()).thenReturn(player); when(api.getPlayerManager().getUser(player)).thenReturn(user);
        EntityView view = new EntityView(viewer); view.teleportEntity(2000000000, new Location(1, 2, 3));
        view.spawnEntity(2000000000, UUID.randomUUID(), null, new Location(1, 2, 3), new me.mineage.nametag.engine.EntityData((byte) 32, "Name", true));
        org.mockito.ArgumentCaptor<PacketWrapper> packet = org.mockito.ArgumentCaptor.forClass(PacketWrapper.class); verify(user, times(3)).sendPacketSilently(packet.capture());
        assertInstanceOf(WrapperPlayServerEntityTeleport.class, packet.getAllValues().get(0)); assertInstanceOf(WrapperPlayServerSpawnLivingEntity.class, packet.getAllValues().get(1));
        assertEquals(2, ((WrapperPlayServerEntityTeleport) packet.getAllValues().get(0)).getPosition().getY());
        assertInstanceOf(WrapperPlayServerEntityMetadata.class, packet.getAllValues().get(2));
    }
    @ParameterizedTest @EnumSource(value = ServerVersion.class, names = {"V_1_20", "V_1_21_2"})
    void removedServerFamiliesCannotEmitArmorStandPackets(ServerVersion version) {
        when(api.getServerManager().getVersion()).thenReturn(version);
        NameTagPlayer viewer = mock(NameTagPlayer.class); Player player = mock(Player.class); User user = mock(User.class);
        when(viewer.getPlayer()).thenReturn(player); when(api.getPlayerManager().getUser(player)).thenReturn(user);
        EntityView view = new EntityView(viewer);
        me.mineage.nametag.engine.EntityData data = new me.mineage.nametag.engine.EntityData((byte) 32, "Name", true);
        assertThrows(IllegalStateException.class, () -> view.metadata(data));
        assertThrows(IllegalStateException.class, () -> view.spawnEntity(2000000000, UUID.randomUUID(), null, new Location(1, 2, 3), data));
        assertThrows(IllegalStateException.class, () -> view.updateEntityMetadata(2000000000, data));
        assertThrows(IllegalStateException.class, () -> view.teleportEntity(2000000000, new Location(1, 2, 3)));
        assertThrows(IllegalStateException.class, () -> view.moveEntity(2000000000, new Location(1, 0, 0)));
        assertThrows(IllegalStateException.class, () -> view.destroyEntities(2000000000));
        verifyNoInteractions(user);
    }
    @Test void tabTeamVisibilityChangesLeaveFormattingAndCollisionIntactAndRestoreOnUnload() {
        NameTagEngine engine = mock(NameTagEngine.class); MineageNameTag plugin = mock(MineageNameTag.class); when(engine.plugin()).thenReturn(plugin);
        when(plugin.tab()).thenReturn(mock(me.mineage.nametag.hook.TabBridge.class)); when(plugin.tab().active()).thenReturn(true);
        NameTagPlayer owner = mock(NameTagPlayer.class), viewer = mock(NameTagPlayer.class); Player ownerPlayer = mock(Player.class), viewerPlayer = mock(Player.class); User user = mock(User.class);
        UUID ownerId = UUID.randomUUID(), viewerId = UUID.randomUUID(); when(owner.getUniqueId()).thenReturn(ownerId); when(viewer.getUniqueId()).thenReturn(viewerId);
        when(owner.getName()).thenReturn("Alice"); when(viewer.getName()).thenReturn("Bob"); when(engine.profileName(owner)).thenReturn("Alice"); when(engine.profileName(viewer)).thenReturn("Bob");
        when(owner.getPlayer()).thenReturn(ownerPlayer); when(viewer.getPlayer()).thenReturn(viewerPlayer); when(api.getPlayerManager().getUser(viewerPlayer)).thenReturn(user);
        when(engine.players()).thenReturn(Arrays.asList(owner, viewer)); when(engine.hideVanilla(owner, viewer)).thenReturn(true);
        TeamController controller = new TeamController(engine);
        ScoreBoardTeamInfo original = new ScoreBoardTeamInfo(Component.text("TAB team"), Component.text("PREFIX"), Component.text("SUFFIX"), NameTagVisibility.ALWAYS, CollisionRule.NEVER, NamedTextColor.RED, OptionData.FRIENDLY_FIRE);
        WrapperPlayServerTeams create = new WrapperPlayServerTeams("sorted-tab-team", TeamMode.CREATE, original, "Alice");
        assertFalse(controller.observe(viewerId, create)); controller.refresh();
        org.mockito.ArgumentCaptor<WrapperPlayServerTeams> packets = org.mockito.ArgumentCaptor.forClass(WrapperPlayServerTeams.class); verify(user).sendPacketSilently(packets.capture());
        ScoreBoardTeamInfo hidden = packets.getValue().getTeamInfo().get(); assertEquals(NameTagVisibility.NEVER, hidden.getTagVisibility()); assertEquals(original.getPrefix(), hidden.getPrefix()); assertEquals(original.getSuffix(), hidden.getSuffix());
        assertEquals(CollisionRule.NEVER, hidden.getCollisionRule()); assertEquals(NamedTextColor.RED, hidden.getColor()); assertEquals(OptionData.FRIENDLY_FIRE, hidden.getOptionData()); assertEquals("sorted-tab-team", packets.getValue().getTeamName());
        assertEquals(NameTagVisibility.ALWAYS, original.getTagVisibility());
        clearInvocations(user); controller.unload(); verify(user).sendPacketSilently(packets.capture()); assertEquals(NameTagVisibility.ALWAYS, packets.getValue().getTeamInfo().get().getTagVisibility());
    }
}
