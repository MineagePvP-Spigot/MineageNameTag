package me.mineage.nametag.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.mineage.nametag.MineageNameTag;
import me.mineage.nametag.engine.NameTagPlayer;
import org.bukkit.entity.Player;

public final class MineageExpansion extends PlaceholderExpansion {
    private final MineageNameTag plugin;
    public MineageExpansion(MineageNameTag plugin) { this.plugin = plugin; }
    @Override public String getIdentifier() { return "mineagenametag"; }
    @Override public String getAuthor() { return "DebuffPvP"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }
    @Override public String onPlaceholderRequest(Player player, String params) {
        if (!"hidden".equalsIgnoreCase(params)) return null;
        if (player == null || plugin.engine() == null) return "false";
        NameTagPlayer state = plugin.engine().getPlayer(player.getUniqueId()); if (state == null) return "false";
        return Boolean.toString(state.hiddenView);
    }
}
