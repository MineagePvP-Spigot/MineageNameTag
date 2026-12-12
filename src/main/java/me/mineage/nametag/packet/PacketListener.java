// Derived from TAB 4.1.9 unlimitedtags/PacketListener (Apache-2.0).
// Modified for MineageNameTag: PacketEvents wrappers and server-thread event queue.
package me.mineage.nametag.packet;

import com.github.retrooper.packetevents.event.*;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import me.mineage.nametag.engine.*;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/** Parses network events off-thread and applies them on the Bukkit server thread. */
public final class PacketListener extends PacketListenerAbstract {
    private final NameTagEngine engine;
    private final Queue<Update> queue = new ConcurrentLinkedQueue<>();
    private final AtomicInteger pending = new AtomicInteger();
    private volatile boolean active = true;
    private volatile Set<Integer> relevant = Collections.emptySet();
    public void relevantEntities(Set<Integer> ids) { relevant = Collections.unmodifiableSet(new HashSet<>(ids)); }
    public PacketListener(NameTagEngine engine) { super(PacketListenerPriority.HIGHEST); this.engine = engine; }
    @Override public void onPacketSend(PacketSendEvent event) {
        if (!active || event.isCancelled() || event.getUser() == null || event.getUser().getUUID() == null) return;
        UUID viewer = event.getUser().getUUID();
        if (event.getPacketType() == PacketType.Play.Server.TEAMS) {
            WrapperPlayServerTeams team = new WrapperPlayServerTeams(event);
            if (engine.teams().observe(viewer, team)) event.markForReEncode(true);
            return;
        }
        Update update = null;
        if (event.getPacketType() == PacketType.Play.Server.SPAWN_PLAYER) {
            WrapperPlayServerSpawnPlayer packet = new WrapperPlayServerSpawnPlayer(event); update = new Update(viewer, packet.getEntityId(), 0, null);
        } else if (event.getPacketType() == PacketType.Play.Server.SPAWN_ENTITY) {
            WrapperPlayServerSpawnEntity packet = new WrapperPlayServerSpawnEntity(event); update = new Update(viewer, packet.getEntityId(), 0, null);
        } else if (event.getPacketType() == PacketType.Play.Server.DESTROY_ENTITIES) {
            for (int id : new WrapperPlayServerDestroyEntities(event).getEntityIds()) enqueue(event, new Update(viewer, id, 1, null));
        } else if (event.getPacketType() == PacketType.Play.Server.ENTITY_RELATIVE_MOVE) {
            WrapperPlayServerEntityRelativeMove packet = new WrapperPlayServerEntityRelativeMove(event);
            update = new Update(viewer, packet.getEntityId(), 2, new Location(packet.getDeltaX(), packet.getDeltaY(), packet.getDeltaZ()));
        } else if (event.getPacketType() == PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION) {
            WrapperPlayServerEntityRelativeMoveAndRotation packet = new WrapperPlayServerEntityRelativeMoveAndRotation(event);
            update = new Update(viewer, packet.getEntityId(), 2, new Location(packet.getDeltaX(), packet.getDeltaY(), packet.getDeltaZ()));
        } else if (event.getPacketType() == PacketType.Play.Server.ENTITY_TELEPORT) {
            update = new Update(viewer, new WrapperPlayServerEntityTeleport(event).getEntityId(), 3, null);
        } else if (event.getPacketType() == PacketType.Play.Server.RESPAWN) {
            update = new Update(viewer, -1, 4, null);
        }
        if (update != null) enqueue(event, update);
    }
    private void enqueue(PacketSendEvent event, Update update) {
        if (update.kind != 4 && !relevant.contains(update.id)) return;
        event.getTasksAfterSend().add(() -> {
            if (!active) return;
            if (pending.incrementAndGet() > 65536) { pending.decrementAndGet(); return; }
            queue.add(update);
        });
    }
    public void drain() {
        Update update;
        while ((update = queue.poll()) != null) { pending.decrementAndGet(); engine.packet(update.viewer, update.id, update.kind, update.diff); }
    }
    public void stop() { active = false; queue.clear(); pending.set(0); }
    private static final class Update {
        final UUID viewer; final int id, kind; final Location diff;
        Update(UUID viewer, int id, int kind, Location diff) { this.viewer = viewer; this.id = id; this.kind = kind; this.diff = diff; }
    }
}
