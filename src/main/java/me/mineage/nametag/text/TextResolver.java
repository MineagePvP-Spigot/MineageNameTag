package me.mineage.nametag.text;

import me.mineage.nametag.MineageNameTag;
import me.mineage.nametag.config.NameTagConfiguration;
import me.mineage.nametag.engine.NameTagPlayer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

/** TAB placeholder, animation and condition syntax with optional PlaceholderAPI. */
public final class TextResolver {
    private static final Pattern TOKEN = Pattern.compile("%[^%]+%");
    private final MineageNameTag plugin;
    private final NameTagConfiguration config;
    private final Map<String, Cached> cache = new HashMap<>();
    private final Map<String, Cached> permissions = new HashMap<>();
    private final Map<String, PlaceholderReplacementPattern> replacements = new HashMap<>();
    private final Conditions conditions;
    private final Map<String, Integer> refreshIntervals = new HashMap<>();
    private int resolving;
    public TextResolver(MineageNameTag plugin, NameTagConfiguration config) {
        this.plugin = plugin; this.config = config; this.conditions = new Conditions(config, this);
        NameTagConfiguration.sectionValues(config.yaml.getConfigurationSection(NameTagConfiguration.REFRESH))
                .forEach((key, value) -> refreshIntervals.put(key, Integer.parseInt(value.toString())));
        ConfigurationSection section = config.yaml.getConfigurationSection("placeholder-output-replacements");
        if (section != null) section.getValues(false).forEach((token, value) -> {
            if (value instanceof ConfigurationSection) {
                Map<Object, Object> values = new LinkedHashMap<>();
                // Older saves may already have expanded a decimal key into nested sections.
                ((ConfigurationSection) value).getValues(true).forEach((output, text) -> {
                    if (!(text instanceof ConfigurationSection)) values.put(output, text);
                });
                replacements.put(token, PlaceholderReplacementPattern.create(token, values));
            }
        });
    }
    public Conditions conditions() { return conditions; }
    public void forget(UUID player) { cache.keySet().removeIf(key -> key.contains(player.toString())); permissions.keySet().removeIf(key -> key.contains(player.toString())); }
    public boolean permission(Player player, String node) {
        String key = player.getUniqueId() + ":" + node; long now = System.currentTimeMillis(); Cached existing = permissions.get(key);
        int interval = config.permissionRefreshInterval;
        if (existing != null && now - existing.at < interval) return Boolean.parseBoolean(existing.value);
        boolean value = player.hasPermission(node); permissions.put(key, new Cached(Boolean.toString(value), now)); return value;
    }
    public String resolve(Player owner, Player viewer, String raw) {
        if (raw == null || raw.isEmpty()) return "";
        if (++resolving > 16) { resolving--; return raw; }
        try {
            String value = raw;
            for (int pass = 0; pass < 8; pass++) {
                Matcher matcher = TOKEN.matcher(value); StringBuffer buffer = new StringBuffer(); boolean changed = false;
                while (matcher.find()) {
                    String token = matcher.group();
                    String replacement = replacement(owner, viewer, token);
                    if (!replacement.equals(token)) changed = true;
                    matcher.appendReplacement(buffer, Matcher.quoteReplacement(replacement));
                }
                matcher.appendTail(buffer); value = buffer.toString(); if (!changed) break;
            }
            return value;
        } finally { resolving--; }
    }
    private String replacement(Player owner, Player viewer, String token) {
        String id = token.substring(1, token.length() - 1);
        String value;
        if (id.startsWith("animation:")) {
            ConfigurationSection animation = config.yaml.getConfigurationSection("animations." + id.substring(10));
            if (animation == null) return token;
            List<String> frames = animation.getStringList("texts"); if (frames.isEmpty()) return "";
            int interval = Math.max(50, animation.getInt("change-interval", 100));
            value = frames.get((int) ((System.currentTimeMillis() / interval) % frames.size()));
        } else if (id.startsWith("condition:")) {
            value = conditions.text(id.substring(10), owner, viewer);
        } else {
            NameTagPlayer state = plugin.engine() == null ? null : plugin.engine().getPlayer(owner.getUniqueId());
            switch (id) {
                case "player": value = owner.getName(); break;
                case "displayname": value = owner.getDisplayName(); break;
                case "world": value = owner.getWorld().getName(); break;
                case "server": value = "N/A"; break;
                case "group": value = state == null ? plugin.hooks().group(owner) : state.group; break;
                case "health": value = Integer.toString((int) Math.ceil(owner.getHealth())); break;
                case "ping": value = Integer.toString(ping(owner)); break;
                case "online": value = Integer.toString(Bukkit.getOnlinePlayers().size()); break;
                case "worldonline": value = Long.toString(owner.getWorld().getPlayers().stream().filter(p -> plugin.hooks().canSee(owner, p)).count()); break;
                case "gamemode": value = Integer.toString(owner.getGameMode().getValue()); break;
                case "bedrock": value = Boolean.toString(plugin.hooks().bedrock(owner)); break;
                case "player-version-id": value = Integer.toString(state == null ? 0 : state.getVersion().protocol); break;
                case "player-version": value = state == null ? "unknown" : state.getVersion().name; break;
                case "date": case "time":
                    value = new SimpleDateFormat(config.text("placeholders." + id + "-format", id.equals("date") ? "dd.MM.yyyy" : "HH:mm:ss"),
                        Locale.forLanguageTag(config.text("placeholders.locale", Locale.getDefault().toLanguageTag()).replace('_', '-')))
                        .format(new Date(System.currentTimeMillis() + config.yaml.getLong("placeholders.time-offset", 0) * 3600000L)); break;
                case "mineagenametag_hidden": value = Boolean.toString(state != null && state.hiddenView); break;
                default: value = external(owner, viewer, token, id);
            }
        }
        if (value == null) return "";
        PlaceholderReplacementPattern replacement = replacements.get(token);
        if (replacement != null) value = replacement.findReplacement(value);
        return value == null ? "" : value;
    }
    private String external(Player owner, Player viewer, String token, String id) {
        boolean relational = id.startsWith("rel_");
        String key = owner.getUniqueId() + ":" + (relational ? viewer.getUniqueId() : "") + ":" + token;
        long now = System.currentTimeMillis(); Cached previous = cache.get(key);
        int interval = refreshIntervals.getOrDefault(token, refreshIntervals.getOrDefault("default-refresh-interval", 500));
        if (previous != null && (interval == -1 || now - previous.at < interval)) return previous.value;
        String value;
        if (id.equals("luckperms-prefix") || id.equals("luckperms-suffix")) value = plugin.hooks().luckPermsMeta(owner, id.endsWith("prefix"));
        else if (id.equals("vault-prefix") || id.equals("vault-suffix")) {
            String result = plugin.hooks().vault(owner, id.endsWith("prefix") ? "getPlayerPrefix" : "getPlayerSuffix"); value = result == null ? "" : result;
        } else if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                // Match TAB 4.1.9: relational placeholders receive viewer first, tag owner second.
                value = relational ? me.clip.placeholderapi.PlaceholderAPI.setRelationalPlaceholders(viewer, owner, token)
                    : me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(owner, token);
            } catch (Throwable ex) { plugin.getLogger().warning("Placeholder " + token + " failed: " + ex.getClass().getSimpleName()); value = token; }
        } else value = token;
        cache.put(key, new Cached(value, now)); return value;
    }
    private int ping(Player player) {
        try { return ((Number) player.getClass().getMethod("getPing").invoke(player)).intValue(); }
        catch (ReflectiveOperationException ignored) {
            try { Object handle = player.getClass().getMethod("getHandle").invoke(player); return handle.getClass().getField("ping").getInt(handle); }
            catch (ReflectiveOperationException ex) { return 0; }
        }
    }
    private static final class Cached { final String value; final long at; Cached(String value, long at) { this.value = value; this.at = at; } }
}
