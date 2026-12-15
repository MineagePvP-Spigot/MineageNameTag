package me.mineage.nametag.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.*;
import me.mineage.nametag.engine.*;
import me.mineage.nametag.text.Components;
import com.github.retrooper.packetevents.protocol.util.LegacyComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Retains original TAB team packets and changes their visibility field only. */
public final class TeamController {
    private final NameTagEngine engine;
    private final Map<UUID, Map<String, Snapshot>> external = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, String>> externalMemberships = new ConcurrentHashMap<>();
    private final Map<UUID, Map<UUID, String>> owned = new HashMap<>();
    private final Map<UUID, Map<UUID, String>> ownedValues = new HashMap<>();
    private final Map<UUID, Map<String, NameTagVisibility>> applied = new HashMap<>();
    private volatile Map<UUID, Map<String, Boolean>> policies = Collections.emptyMap();
    public TeamController(NameTagEngine engine) { this.engine = engine; }

    /** Called on PacketEvents' network thread; uses immutable policy, no Bukkit calls. */
    public boolean observe(UUID viewer, WrapperPlayServerTeams packet) {
        if (packet.getTeamName().startsWith("MNT_")) return false;
        Map<String, Snapshot> teams = external.computeIfAbsent(viewer, ignored -> new ConcurrentHashMap<>());
        Map<String, String> memberships = externalMemberships.computeIfAbsent(viewer, ignored -> new ConcurrentHashMap<>());
        Snapshot before = teams.get(packet.getTeamName());
        if (packet.getTeamMode() == TeamMode.REMOVE) {
            teams.remove(packet.getTeamName());
            if (before != null) for (String member : before.players) memberships.remove(member, packet.getTeamName());
            return false;
        }
        Set<String> players = new LinkedHashSet<>(before == null ? Collections.emptySet() : before.players);
        if (packet.getTeamMode() == TeamMode.CREATE) players.clear();
        if (packet.getTeamMode() == TeamMode.CREATE || packet.getTeamMode() == TeamMode.ADD_ENTITIES) players.addAll(packet.getPlayers());
        if (packet.getTeamMode() == TeamMode.REMOVE_ENTITIES) players.removeAll(packet.getPlayers());
        ScoreBoardTeamInfo info = packet.getTeamInfo().map(TeamController::copy).orElse(before == null ? null : before.info);
        Snapshot snapshot = new Snapshot(info, players); teams.put(packet.getTeamName(), snapshot);
        if (packet.getTeamMode() == TeamMode.CREATE && before != null)
            for (String member : before.players) memberships.remove(member, packet.getTeamName());
        if (packet.getTeamMode() == TeamMode.CREATE || packet.getTeamMode() == TeamMode.ADD_ENTITIES)
            for (String member : packet.getPlayers()) memberships.put(member, packet.getTeamName());
        if (packet.getTeamMode() == TeamMode.REMOVE_ENTITIES)
            for (String member : packet.getPlayers()) memberships.remove(member, packet.getTeamName());
        if (packet.getTeamInfo().isPresent() && mustHide(viewer, snapshot) && (engine.antiOverride() || engine.plugin().tab().active())) {
            ScoreBoardTeamInfo replacement = copy(info); replacement.setTagVisibility(NameTagVisibility.NEVER); packet.setTeamInfo(replacement); return true;
        }
        return false;
    }
    /** Original visibility before Mineage hides the vanilla name; TAB 6 has non-API hide reasons. */
    public boolean hiddenByExternalTeam(NameTagPlayer owner, NameTagPlayer viewer) {
        Map<String, String> memberships = externalMemberships.get(viewer.getUniqueId());
        if (memberships == null) return false;
        String profile = engine.profileName(owner);
        String team = profile == null ? null : memberships.get(profile);
        if (team == null) team = memberships.get(owner.getName());
        if (team == null) return false;
        Snapshot snapshot = external.getOrDefault(viewer.getUniqueId(), Collections.emptyMap()).get(team);
        return snapshot != null && snapshot.info != null && snapshot.info.getTagVisibility() == NameTagVisibility.NEVER;
    }
    /** Carries original TAB teams across a config reload before the new listener is registered. */
    public void copyExternalFrom(TeamController previous) {
        previous.external.forEach((viewer, teams) -> external.put(viewer, new ConcurrentHashMap<>(teams)));
        previous.externalMemberships.forEach((viewer, teams) -> externalMemberships.put(viewer, new ConcurrentHashMap<>(teams)));
    }
    private boolean mustHide(UUID viewer, Snapshot team) {
        Map<String, Boolean> policy = policies.getOrDefault(viewer, Collections.emptyMap());
        // TAB teams are per player. Leave shared teams alone if they also contain unrelated entities.
        if (team.players.isEmpty()) return false;
        for (String member : team.players) if (!Boolean.TRUE.equals(policy.get(member))) return false;
        return true;
    }
    public void refresh() {
        Map<UUID, Map<String, Boolean>> next = new HashMap<>();
        for (NameTagPlayer viewer : engine.players()) {
            Map<String, Boolean> values = new HashMap<>();
            for (NameTagPlayer owner : engine.players()) {
                boolean hidden = engine.hideVanilla(owner, viewer);
                values.put(owner.getName(), hidden); values.put(engine.profileName(owner), hidden);
            }
            next.put(viewer.getUniqueId(), Collections.unmodifiableMap(values));
        }
        policies = Collections.unmodifiableMap(next);
        for (NameTagPlayer viewer : engine.players()) {
            Map<String, Snapshot> teams = external.getOrDefault(viewer.getUniqueId(), Collections.emptyMap());
            Map<String, NameTagVisibility> last = applied.computeIfAbsent(viewer.getUniqueId(), ignored -> new HashMap<>());
            last.keySet().retainAll(teams.keySet());
            for (Map.Entry<String, Snapshot> entry : teams.entrySet()) {
                Snapshot snapshot = entry.getValue(); if (snapshot.info == null) continue;
                NameTagVisibility desired = mustHide(viewer.getUniqueId(), snapshot) && (engine.antiOverride() || engine.plugin().tab().active()) ? NameTagVisibility.NEVER : snapshot.info.getTagVisibility();
                if (last.get(entry.getKey()) != desired) {
                    ScoreBoardTeamInfo info = copy(snapshot.info); info.setTagVisibility(desired);
                    send(viewer, new WrapperPlayServerTeams(entry.getKey(), TeamMode.UPDATE, info, Collections.emptyList()));
                    last.put(entry.getKey(), desired);
                }
            }
            standalone(viewer);
        }
    }
    private void standalone(NameTagPlayer viewer) {
        Map<UUID, String> names = owned.computeIfAbsent(viewer.getUniqueId(), ignored -> new HashMap<>());
        Map<UUID, String> values = ownedValues.computeIfAbsent(viewer.getUniqueId(), ignored -> new HashMap<>());
        if (engine.plugin().tab().active() || !viewer.supportsUnlimitedTags()) {
            for (String name : names.values()) send(viewer, new WrapperPlayServerTeams(name, TeamMode.REMOVE, (ScoreBoardTeamInfo) null));
            names.clear(); values.clear(); return;
        }
        for (NameTagPlayer owner : engine.players()) {
            String existing = names.get(owner.getUniqueId());
            Map<String, String> members = externalMemberships.get(viewer.getUniqueId());
            boolean hasExternal = members != null && (members.containsKey(owner.getName())
                    || (engine.profileName(owner) != null && members.containsKey(engine.profileName(owner))));
            boolean needed = !engine.plugin().tab().active() && !hasExternal && engine.teamsEnabled() && !owner.paused && !owner.disabledNametags.get();
            if (!needed) {
                if (existing != null) { send(viewer, new WrapperPlayServerTeams(existing, TeamMode.REMOVE, (ScoreBoardTeamInfo) null)); names.remove(owner.getUniqueId()); values.remove(owner.getUniqueId()); }
                continue;
            }
            String name = existing == null ? "MNT_" + Integer.toString(owner.getPlayer().getEntityId(), 36) : existing;
            boolean hide = engine.hideVanilla(owner, viewer);
            boolean collision = owner.forcedCollision == null ? engine.collisionEnabled(owner) : owner.forcedCollision;
            String rawPrefix = owner.getProperty("tagprefix").getFormat(viewer), rawSuffix = owner.getProperty("tagsuffix").getFormat(viewer);
            String signature = engine.profileName(owner) + "\u0000" + rawPrefix + "\u0000" + rawSuffix + "\u0000" + hide + collision + engine.friendlyInvisibles();
            if (existing != null && signature.equals(values.get(owner.getUniqueId()))) continue;
            // Scoreboard fields on legacy servers retain their native limit; fake nametags do not.
            ScoreBoardTeamInfo info = new ScoreBoardTeamInfo(new LegacyComponent(name),
                legacyField(rawPrefix), legacyField(rawSuffix),
                hide ? NameTagVisibility.NEVER : NameTagVisibility.ALWAYS, collision ? CollisionRule.ALWAYS : CollisionRule.NEVER,
                NamedTextColor.WHITE, engine.friendlyInvisibles() ? OptionData.ALL : OptionData.FRIENDLY_FIRE);
            send(viewer, new WrapperPlayServerTeams(name, existing == null ? TeamMode.CREATE : TeamMode.UPDATE, info, Collections.singletonList(engine.profileName(owner))));
            names.put(owner.getUniqueId(), name);
            values.put(owner.getUniqueId(), signature);
        }
    }
    // A final color code controls the name that follows. A component round trip
    // drops that code because it has no following text within the prefix itself.
    private static LegacyComponent legacyField(String value) {
        return new LegacyComponent(truncateLegacy(value));
    }

    private static String truncateLegacy(String value) {
        String legacy = Components.legacy(value);
        if (legacy.length() > 16) {
            int end = Character.isHighSurrogate(legacy.charAt(15)) ? 15 : 16;
            legacy = legacy.substring(0, end);
        }
        return legacy.endsWith("\u00a7") ? legacy.substring(0, legacy.length() - 1) : legacy;
    }
    public static ScoreBoardTeamInfo copy(ScoreBoardTeamInfo source) {
        return new ScoreBoardTeamInfo(source.getLegacyDisplayName(), source.getLegacyPrefix(), source.getLegacySuffix(),
            source.getTagVisibility(), source.getCollisionRule(), source.getColor(), source.getOptionData());
    }
    public void removeOwner(NameTagPlayer owner) {
        for (NameTagPlayer viewer : engine.players()) {
            Map<UUID, String> names = owned.get(viewer.getUniqueId()); if (names == null) continue;
            Map<UUID, String> signatures = ownedValues.get(viewer.getUniqueId());
            if (signatures != null) signatures.remove(owner.getUniqueId());
            String name = names.remove(owner.getUniqueId());
            if (name != null) send(viewer, new WrapperPlayServerTeams(name, TeamMode.REMOVE, (ScoreBoardTeamInfo) null));
        }
    }
    public void forgetViewer(UUID viewer) { external.remove(viewer); externalMemberships.remove(viewer); owned.remove(viewer); ownedValues.remove(viewer); applied.remove(viewer); }
    public void unload() {
        policies = Collections.emptyMap();
        for (NameTagPlayer viewer : engine.players()) {
            for (Map.Entry<String, Snapshot> entry : external.getOrDefault(viewer.getUniqueId(), Collections.emptyMap()).entrySet())
                if (entry.getValue().info != null) send(viewer, new WrapperPlayServerTeams(entry.getKey(), TeamMode.UPDATE, copy(entry.getValue().info), Collections.emptyList()));
            for (String name : owned.getOrDefault(viewer.getUniqueId(), Collections.emptyMap()).values())
                send(viewer, new WrapperPlayServerTeams(name, TeamMode.REMOVE, (ScoreBoardTeamInfo) null));
        }
        owned.clear(); ownedValues.clear(); applied.clear();
    }
    private void send(NameTagPlayer viewer, WrapperPlayServerTeams packet) {
        User user = PacketEvents.getAPI().getPlayerManager().getUser(viewer.getPlayer()); if (user != null) user.sendPacketSilently(packet);
    }
    private static final class Snapshot {
        final ScoreBoardTeamInfo info; final Set<String> players;
        Snapshot(ScoreBoardTeamInfo info, Set<String> players) { this.info = info; this.players = Collections.unmodifiableSet(players); }
    }
}
