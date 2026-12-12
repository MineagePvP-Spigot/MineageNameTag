package me.mineage.nametag.hook;

import me.mineage.nametag.MineageNameTag;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Uses public TAB 4/5/6 APIs without bundling TAB classes. */
public final class TabBridge {
    private final MineageNameTag plugin;
    private volatile Object api, manager;
    private String originalPrefix = "getOriginalPrefix", originalSuffix = "getOriginalSuffix";
    public TabBridge(MineageNameTag plugin) { this.plugin = plugin; }
    public void refresh() {
        api = null; manager = null;
        if (!plugin.configuration().bool("tab-compatibility.enabled", true)) return;
        Plugin tab = Bukkit.getPluginManager().getPlugin("TAB"); if (tab == null || !tab.isEnabled()) return;
        try {
            Class<?> type = Class.forName("me.neznamy.tab.api.TabAPI", true, tab.getClass().getClassLoader());
            connectApi(type.getMethod("getInstance").invoke(null));
        } catch (ReflectiveOperationException ex) { plugin.hooks().warn("TAB API", ex); }
    }
    void connectApi(Object instance) throws ReflectiveOperationException {
        api = instance; manager = Hooks.call(api, "getNameTagManager");
        originalPrefix = originalMethod("getOriginalRawPrefix", "getOriginalPrefix");
        originalSuffix = originalMethod("getOriginalRawSuffix", "getOriginalSuffix");
    }
    private String originalMethod(String current, String legacy) {
        if (manager != null) for (java.lang.reflect.Method method : manager.getClass().getMethods())
            if (method.getName().equals(current) && method.getParameterCount() == 1) return current;
        return legacy;
    }
    public boolean active() { return api != null && manager != null; }
    public boolean legacyUnlimitedActive() {
        if (manager == null) return false;
        for (Class<?> type = manager.getClass(); type != null; type = type.getSuperclass())
            for (Class<?> api : type.getInterfaces())
                if (api.getName().equals("me.neznamy.tab.api.nametag.UnlimitedNameTagManager")) return true;
        return false;
    }
    private Object player(Player player) throws ReflectiveOperationException { return Hooks.call(api, "getPlayer", player.getUniqueId()); }
    public String group(Player player) {
        if (api == null) return null;
        try { Object p = player(player); return p == null ? null : String.valueOf(Hooks.call(p, "getGroup")); }
        catch (ReflectiveOperationException ex) { plugin.hooks().warn("TAB group", ex); return null; }
    }
    public String profileName(Player player) {
        if (api == null) return player.getName();
        try { Object p = player(player); Object name = p == null ? null : Hooks.call(p, "getExpectedProfileName"); return name == null ? player.getName() : name.toString(); }
        catch (ReflectiveOperationException ex) { plugin.hooks().warn("TAB profile", ex); return player.getName(); }
    }
    public String prefixSuffix(Player player, boolean prefix) {
        if (!active() || !plugin.configuration().bool("tab-compatibility.use-tab-prefix-suffix", true)) return null;
        try {
            Object p = player(player); if (p == null || !Boolean.TRUE.equals(Hooks.call(p, "isLoaded"))) return null;
            Object text = Hooks.call(manager, prefix ? "getCustomPrefix" : "getCustomSuffix", p);
            if (text == null) text = Hooks.call(manager, prefix ? originalPrefix : originalSuffix, p);
            return text == null ? "" : text.toString();
        } catch (ReflectiveOperationException ex) { plugin.hooks().warn("TAB formatting", ex); return null; }
    }
    public boolean hidden(Player owner, Player viewer) {
        if (!active() || !plugin.configuration().bool("tab-compatibility.respect-tab-visibility", true)) return false;
        try {
            Object p = player(owner), v = player(viewer); if (p == null || v == null) return true;
            return Boolean.TRUE.equals(Hooks.call(manager, "hasHiddenNameTag", p))
                || Boolean.TRUE.equals(Hooks.call(manager, "hasHiddenNameTag", p, v))
                || Boolean.TRUE.equals(Hooks.call(manager, "hasHiddenNameTagVisibilityView", v));
        } catch (ReflectiveOperationException ex) { plugin.hooks().warn("TAB visibility", ex); return true; }
    }
    public boolean paused(Player owner) {
        if (!active() || !plugin.configuration().bool("tab-compatibility.respect-tab-visibility", true)) return false;
        try { Object p = player(owner); return p == null || Boolean.TRUE.equals(Hooks.call(manager, "hasTeamHandlingPaused", p)); }
        catch (ReflectiveOperationException ex) { plugin.hooks().warn("TAB pause", ex); return true; }
    }
    public void collision(Player owner, Boolean value) {
        if (!active()) return;
        try { Object p = player(owner); if (p != null) Hooks.call(manager, "setCollisionRule", p, value); }
        catch (ReflectiveOperationException ex) { plugin.hooks().warn("TAB collision", ex); }
    }
}
