package me.mineage.nametag.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import java.util.*;

/** The standalone equivalent of TAB's nametag property configuration. */
public final class NameTagConfiguration {
    public static final String TEAMS = "scoreboard-teams.";
    public static final String UNLIMITED = TEAMS + "unlimited-nametag-mode.";
    public static final String REFRESH = "placeholder-refresh-intervals";
    public final YamlConfiguration yaml;
    private final YamlConfiguration local;
    public final List<String> dynamicLines;
    public final Map<String, Object> staticLines;
    public final double dynamicLineOffset;
    public final int permissionRefreshInterval;
    public final Set<String> properties;

    public NameTagConfiguration(YamlConfiguration yaml) {
        this(yaml, null);
    }
    public NameTagConfiguration(YamlConfiguration yaml, YamlConfiguration local) {
        this.yaml = yaml;
        this.local = local;
        ConfigValidation.validateRenderer(yaml.getConfigurationSection(TEAMS + "unlimited-nametag-mode"), ConfigurationFiles.MAIN_CONFIG);
        ConfigValidation.validateShared(yaml, ConfigurationFiles.MAIN_CONFIG);
        for (String path : Arrays.asList(TEAMS + "enable-collision", TEAMS + "disable-condition", UNLIMITED + "disable-condition")) {
            me.mineage.nametag.text.Conditions.validate(this, path);
        }
        dynamicLines = new ArrayList<>(yaml.getStringList(UNLIMITED + "dynamic-lines"));
        staticLines = sectionValues(yaml.getConfigurationSection(UNLIMITED + "static-lines"));
        dynamicLineOffset = Double.parseDouble(yaml.getString(UNLIMITED + "line-height", "0.0"));
        permissionRefreshInterval = Integer.parseInt(yaml.getString("permission-refresh-interval", "1000"));
        properties = new LinkedHashSet<>(Arrays.asList("tagprefix", "customtagname", "tagsuffix"));
        properties.addAll(dynamicLines); properties.addAll(staticLines.keySet());
        properties.remove("nametag");
        Collections.reverse(dynamicLines); // TAB 4.1.9 builds stands bottom to top.
    }

    public boolean bool(String path, boolean fallback) { return yaml.getBoolean(path, fallback); }
    public String text(String path, String fallback) { return yaml.getString(path, fallback); }
    public static Map<String, Object> sectionValues(ConfigurationSection section) {
        return section == null ? new LinkedHashMap<>() : new LinkedHashMap<>(section.getValues(false));
    }
    public String property(Player player, String group, String property) {
        String value = property(yaml, player, group, property);
        return value == null ? (property.equals("customtagname") ? "%player%" : "") : value;
    }
    /** Explicit local formatting wins over TAB's API formatting, including intentional blanks. */
    public String localProperty(Player player, String group, String property) {
        return local == null ? null : property(local, player, group, property);
    }
    private String property(YamlConfiguration source, Player player, String group, String property) {
        // Original TAB precedence: username, UUID, primary group, then _DEFAULT_.
        String value = find(source.getConfigurationSection("users"), player.getName(), player.getWorld().getName(), property);
        if (value == null) value = find(source.getConfigurationSection("users"), player.getUniqueId().toString(), player.getWorld().getName(), property);
        if (value == null) value = find(source.getConfigurationSection("groups"), group, player.getWorld().getName(), property);
        if (value == null) value = find(source.getConfigurationSection("groups"), "_DEFAULT_", player.getWorld().getName(), property);
        return value;
    }
    private String find(ConfigurationSection root, String identity, String world, String property) {
        if (root == null) return null;
        ConfigurationSection worlds = root.getConfigurationSection("per-world");
        if (worlds != null) {
            for (String names : worlds.getKeys(false)) {
                if (Arrays.asList(names.split(";")).contains(world)) {
                    String found = leaf(worlds.getConfigurationSection(names), identity, property);
                    if (found != null) return found;
                }
            }
        }
        return leaf(root, identity, property);
    }
    private String leaf(ConfigurationSection root, String identity, String property) {
        if (root == null) return null;
        for (String key : root.getKeys(false)) {
            if (!key.equalsIgnoreCase(identity)) continue;
            ConfigurationSection entry = root.getConfigurationSection(key);
            Object value = entry == null ? null : entry.getValues(false).get(property);
            if (value instanceof List) {
                StringJoiner result = new StringJoiner("\n");
                for (Object part : (List<?>) value) result.add(String.valueOf(part));
                return result.toString();
            }
            if (value != null) return value.toString();
        }
        return null;
    }
}
