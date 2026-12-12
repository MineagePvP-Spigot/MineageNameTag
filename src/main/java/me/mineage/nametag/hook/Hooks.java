package me.mineage.nametag.hook;

import me.mineage.nametag.MineageNameTag;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import java.lang.reflect.*;
import java.util.*;

/** Optional integrations are resolved through their public methods only. */
public final class Hooks {
    private final MineageNameTag plugin;
    private final Set<String> warnings = new HashSet<>();
    public Hooks(MineageNameTag plugin) { this.plugin = plugin; }
    public static Object call(Object object, String name, Object... args) throws ReflectiveOperationException {
        if (object == null) return null;
        for (Method method : object.getClass().getMethods()) {
            if (!method.getName().equals(name) || method.getParameterTypes().length != args.length) continue;
            try { return method.invoke(object, args); }
            catch (IllegalArgumentException ignored) { /* Different overload. */ }
            catch (IllegalAccessException ex) {
                Method api = interfaceMethod(object.getClass(), name, method.getParameterTypes());
                if (api != null) return api.invoke(object, args);
                throw ex;
            }
        }
        throw new NoSuchMethodException(object.getClass().getName() + "." + name);
    }
    private static Method interfaceMethod(Class<?> type, String name, Class<?>[] args) {
        if (type == null) return null;
        for (Class<?> api : type.getInterfaces()) {
            try { if (Modifier.isPublic(api.getModifiers())) return api.getMethod(name, args); }
            catch (NoSuchMethodException ignored) {}
            Method inherited = interfaceMethod(api, name, args); if (inherited != null) return inherited;
        }
        return interfaceMethod(type.getSuperclass(), name, args);
    }
    private Object luckPermsUser(Player player) throws ReflectiveOperationException {
        Plugin lp = Bukkit.getPluginManager().getPlugin("LuckPerms");
        if (lp == null || !lp.isEnabled()) return null;
        Class<?> provider = Class.forName("net.luckperms.api.LuckPermsProvider", true, lp.getClass().getClassLoader());
        Object api = provider.getMethod("get").invoke(null);
        return call(call(api, "getUserManager"), "getUser", player.getUniqueId());
    }
    public String group(Player player) {
        String tab = plugin.tab().group(player); if (tab != null) return tab;
        if (plugin.configuration().bool("assign-groups-by-permissions", false)) {
            for (String name : plugin.configuration().yaml.getStringList("primary-group-finding-list")) {
                if (player.hasPermission("mineagenametag.group." + name) || player.hasPermission("tab.group." + name)) return name;
            }
            return "default";
        }
        try { Object user = luckPermsUser(player); if (user != null) return String.valueOf(call(user, "getPrimaryGroup")); }
        catch (ReflectiveOperationException ex) { warn("LuckPerms group", ex); }
        String vault = vault(player, "getPrimaryGroup");
        return vault == null ? "default" : vault;
    }
    public String luckPermsMeta(Player player, boolean prefix) {
        try {
            Object user = luckPermsUser(player); if (user == null) return "";
            Object data = call(call(user, "getCachedData"), "getMetaData");
            Object value = call(data, prefix ? "getPrefix" : "getSuffix");
            return value == null ? "" : value.toString();
        } catch (ReflectiveOperationException ex) { warn("LuckPerms meta", ex); return ""; }
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    public String vault(Player player, String operation) {
        Plugin vault = Bukkit.getPluginManager().getPlugin("Vault"); if (vault == null || !vault.isEnabled()) return null;
        try {
            String type = operation.equals("getPrimaryGroup") ? "permission.Permission" : "chat.Chat";
            Class<?> service = Class.forName("net.milkbowl.vault." + type, true, vault.getClass().getClassLoader());
            RegisteredServiceProvider<?> registration = Bukkit.getServicesManager().getRegistration((Class) service);
            if (registration == null) return null;
            Object value = service.getMethod(operation, Player.class).invoke(registration.getProvider(), player);
            return value == null ? "" : value.toString();
        } catch (ReflectiveOperationException ex) { warn("Vault " + operation, ex); return null; }
    }
    public boolean disguised(Player player) {
        Plugin disguise = Bukkit.getPluginManager().getPlugin("LibsDisguises"); if (disguise == null || !disguise.isEnabled()) return false;
        try {
            Class<?> api = Class.forName("me.libraryaddict.disguise.DisguiseAPI", true, disguise.getClass().getClassLoader());
            return (boolean) api.getMethod("isDisguised", org.bukkit.entity.Entity.class).invoke(null, player);
        } catch (ReflectiveOperationException ex) { warn("LibsDisguises", ex); return true; }
    }
    public boolean canSee(Player viewer, Player target) {
        if (!viewer.canSee(target)) return false;
        for (String name : Arrays.asList("PremiumVanish", "SuperVanish")) {
            Plugin vanish = Bukkit.getPluginManager().getPlugin(name); if (vanish == null || !vanish.isEnabled()) continue;
            try {
                Class<?> api = Class.forName("de.myzelyam.api.vanish.VanishAPI", true, vanish.getClass().getClassLoader());
                return (boolean) api.getMethod("canSee", Player.class, Player.class).invoke(null, viewer, target);
            } catch (ReflectiveOperationException ex) { warn(name, ex); }
        }
        boolean vanished = target.getMetadata("vanished").stream().anyMatch(value -> value.asBoolean());
        return !vanished || viewer == target || viewer.hasPermission("mineagenametag.seevanished") || viewer.hasPermission("tab.seevanished");
    }
    public boolean bedrock(Player player) {
        Plugin floodgate = Bukkit.getPluginManager().getPlugin("floodgate"); if (floodgate == null || !floodgate.isEnabled()) return false;
        try {
            Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi", true, floodgate.getClass().getClassLoader());
            return (boolean) call(api.getMethod("getInstance").invoke(null), "isFloodgatePlayer", player.getUniqueId());
        } catch (ReflectiveOperationException ex) { warn("floodgate", ex); return false; }
    }
    public void warn(String hook, Exception ex) {
        if (warnings.add(hook)) plugin.getLogger().warning(hook + " integration unavailable: " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
    }
}
