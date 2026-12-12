package me.mineage.nametag.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import me.mineage.nametag.engine.*;
import me.mineage.nametag.text.Components;
import me.mineage.nametag.VersionSupport;
import java.util.*;

/** Armor-stand transport for the supported 1.8 and 1.12 server schemas. */
public final class EntityView {
    private final NameTagPlayer viewer;
    public EntityView(NameTagPlayer viewer) { this.viewer = viewer; }
    private ServerVersion version() { return PacketEvents.getAPI().getServerManager().getVersion(); }
    private void send(PacketWrapper<?> packet) {
        armorStandIndex(version()); // Reject unsupported servers even if the startup gate is bypassed.
        User user = PacketEvents.getAPI().getPlayerManager().getUser(viewer.getPlayer());
        if (user != null) user.sendPacketSilently(packet); // Never recursively process our fake entities.
    }
    public void spawnEntity(int id, UUID uuid, Object type, Location location, EntityData data) {
        Vector3d pos = vector(location);
        send(new WrapperPlayServerSpawnLivingEntity(id, uuid, EntityTypes.ARMOR_STAND, pos, 0, 0, 0, Vector3d.zero(), metadata(data)));
        updateEntityMetadata(id, data);
    }
    public List<com.github.retrooper.packetevents.protocol.entity.data.EntityData<?>> metadata(EntityData data) {
        int index = armorStandIndex(version());
        List<com.github.retrooper.packetevents.protocol.entity.data.EntityData<?>> list = new ArrayList<>();
        list.add(new com.github.retrooper.packetevents.protocol.entity.data.EntityData<>(0, EntityDataTypes.BYTE, data.flags));
        list.add(new com.github.retrooper.packetevents.protocol.entity.data.EntityData<>(2, EntityDataTypes.STRING, Components.legacy(data.name)));
        if (index == 11)
            list.add(new com.github.retrooper.packetevents.protocol.entity.data.EntityData<>(3, EntityDataTypes.BOOLEAN, data.visible));
        else list.add(new com.github.retrooper.packetevents.protocol.entity.data.EntityData<>(3, EntityDataTypes.BYTE, (byte) (data.visible ? 1 : 0)));
        list.add(new com.github.retrooper.packetevents.protocol.entity.data.EntityData<>(index, EntityDataTypes.BYTE, (byte) 16));
        return list;
    }
    public static int armorStandIndex(ServerVersion server) {
        int minor = VersionSupport.requireSupported(server.name().substring(2).replace('_', '.'));
        return minor == 8 ? 10 : 11;
    }
    public void updateEntityMetadata(int id, EntityData data) { send(new WrapperPlayServerEntityMetadata(id, metadata(data))); }
    public void teleportEntity(int id, Location location) {
        send(new WrapperPlayServerEntityTeleport(id, vector(location), 0, 0, false));
    }
    public void moveEntity(int id, Location diff) { send(new WrapperPlayServerEntityRelativeMove(id, diff.getX(), diff.getY(), diff.getZ(), false)); }
    public void destroyEntities(int... ids) { send(new WrapperPlayServerDestroyEntities(ids)); }
    private Vector3d vector(Location location) { return new Vector3d(location.getX(), location.getY(), location.getZ()); }
}
