// Derived from TAB 4.1.9 unlimitedtags/VehicleRefresher (Apache-2.0).
// Modified for MineageNameTag: server-thread polling instead of placeholder tasks.
package me.mineage.nametag.engine;

import org.bukkit.entity.Entity;
import java.util.*;

public final class VehicleRefresher {
    private final NameTagEngine engine;
    private final Map<UUID, Integer> riding = new HashMap<>();
    private final Map<Integer, List<NameTagPlayer>> vehicles = new HashMap<>();
    public VehicleRefresher(NameTagEngine engine) { this.engine = engine; }
    public void refresh() {
        vehicles.clear();
        for (NameTagPlayer player : engine.players()) {
            Entity vehicle = player.getPlayer().getVehicle();
            Integer current = vehicle == null ? null : vehicle.getEntityId();
            Integer before = riding.get(player.getUniqueId());
            boolean boat = vehicle != null && engine.isDisableOnBoats() && vehicle.getType().name().contains("BOAT");
            boolean changed = !Objects.equals(before, current) || boat != player.unlimitedNametagData.onBoat;
            player.unlimitedNametagData.onBoat = boat;
            if (current == null) riding.remove(player.getUniqueId()); else {
                riding.put(player.getUniqueId(), current);
                vehicles.computeIfAbsent(current, ignored -> new ArrayList<>()).add(player);
            }
            if (changed) { player.unlimitedNametagData.armorStandManager.respawn(); player.unlimitedNametagData.armorStandManager.updateVisibility(true); }
            if (current != null) player.unlimitedNametagData.armorStandManager.teleport();
        }
    }
    public List<NameTagPlayer> passengers(int id) { return vehicles.getOrDefault(id, Collections.emptyList()); }
    public Set<Integer> vehicleIds() { return new HashSet<>(vehicles.keySet()); }
    public void forget(UUID player) { riding.remove(player); }
}
