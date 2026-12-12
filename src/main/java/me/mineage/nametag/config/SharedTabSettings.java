package me.mineage.nametag.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Read-only TAB settings, local overrides, and migration of previously copied defaults. */
final class SharedTabSettings {
    private static final List<String> SCALARS = Arrays.asList(
        "scoreboard-teams.enabled", "scoreboard-teams.enable-collision", "scoreboard-teams.invisible-nametags",
        "scoreboard-teams.can-see-friendly-invisibles", "scoreboard-teams.disable-condition",
        "placeholders.date-format", "placeholders.time-format", "placeholders.time-offset", "placeholders.locale",
        "assign-groups-by-permissions", "primary-group-finding-list", "permission-refresh-interval", "debug");
    private static final List<String> DEFINITIONS = Arrays.asList("conditions", "placeholder-output-replacements", "placeholder-refresh-intervals", "animations");
    private static final String[][] MESSAGE_KEYS = {
        {"nametag-toggle-on", "nametag-preview-on", "nametags-shown"},
        {"nametag-toggle-off", "nametag-preview-of", "nametag-preview-off", "nametags-hidden"}};

    static final class Prepared {
        final YamlConfiguration local, runtimeLocal, effective;
        final boolean fromTab;
        Prepared(YamlConfiguration local, YamlConfiguration runtimeLocal, YamlConfiguration effective, boolean fromTab) {
            this.local = local;
            this.runtimeLocal = runtimeLocal;
            this.effective = effective;
            this.fromTab = fromTab;
        }
    }
    static Prepared prepare(YamlConfiguration input, File tabFolder, boolean currentLayout) throws IOException, InvalidConfigurationException {
        YamlConfiguration local = copy(input);
        boolean upgrade = !currentLayout && local.getInt("config-version", 0) < 1;
        YamlConfiguration historical = legacy();
        if (!currentLayout && input.getInt("config-version", 0) < ConfigurationFiles.CURRENT_LAYOUT)
            pruneStockMessages(local, historical);
        normalize(local);
        local.set("config-version", null);
        YamlConfiguration baseline = copy(historical); normalize(baseline);
        baseline.set("config-version", null);
        boolean useTab = tabFolder != null && local.getBoolean("tab-compatibility.enabled", true) && new File(tabFolder, "config.yml").isFile();
        YamlConfiguration shared = useTab ? readTab(tabFolder, local.getBoolean("tab-compatibility.use-tab-prefix-suffix", true)) : new YamlConfiguration();
        if (upgrade) {
            for (String path : SCALARS) if (equal(local.get(path), baseline.get(path))) local.set(path, null);
            removeEmpty(local, "placeholders");
            for (String path : DEFINITIONS) {
                ConfigurationSection entries = local.getConfigurationSection(path);
                if (entries == null) continue;
                for (String key : new ArrayList<>(entries.getKeys(false))) {
                    String full = path + "." + key;
                    if (equal(local.get(full), baseline.get(full))) local.set(full, null);
                }
                removeEmpty(local, path);
            }
            if (local.getBoolean("tab-compatibility.use-tab-prefix-suffix", true)) {
                pruneFormats(local.getConfigurationSection("groups"), baseline.getConfigurationSection("groups"));
                pruneFormats(local.getConfigurationSection("users"), baseline.getConfigurationSection("users"));
            }
            String condition = NameTagConfiguration.UNLIMITED + "disable-condition";
            if (equal(local.get(condition), baseline.get(condition))) local.set(condition, "");
        }
        String extraDisableCondition = NameTagConfiguration.UNLIMITED + "disable-condition";
        // The empty local rule duplicates no behavior; TAB's shared team condition still applies.
        // Retain nonempty custom rules from earlier installations.
        if ("".equals(local.get(extraDisableCondition))) local.set(extraDisableCondition, null);
        YamlConfiguration runtimeLocal = runtimeSettings(local);
        YamlConfiguration effective = copy(baseline);
        YamlConfiguration currentDefaults = runtimeSettings(readResource("/config.yml"));
        for (String[] keys : MESSAGE_KEYS) effective.set("messages." + keys[0], currentDefaults.get("messages." + keys[0]));
        effective.set(extraDisableCondition, null);
        if (runtimeLocal.contains(NameTagConfiguration.TEAMS + "unlimited-nametag-mode")) {
            // Renderer definitions are local; an empty static-lines map must stay empty.
            effective.set(NameTagConfiguration.TEAMS + "unlimited-nametag-mode", null);
        }
        if (useTab) {
            // TAB owns complete definition sets; deleted TAB examples must stay deleted.
            for (String path : DEFINITIONS) effective.set(path, null);
            if (local.getBoolean("tab-compatibility.use-tab-prefix-suffix", true)) {
                stripFormats(effective.getConfigurationSection("groups"));
                stripFormats(effective.getConfigurationSection("users"));
            }
        }
        effective = merge(effective, shared);
        effective = merge(effective, runtimeLocal);
        // An intentionally empty local groups/users/animations file permits inherited defaults,
        // but never resurrects a deleted custom local definition.
        return new Prepared(local, runtimeLocal, effective, useTab);
    }

    /** Read the local display keys without changing the administrator's file layout. */
    private static YamlConfiguration runtimeSettings(YamlConfiguration local) throws InvalidConfigurationException {
        YamlConfiguration settings = copy(local);
        String renderer = NameTagConfiguration.TEAMS + "Unlimited-Name-Tag-Mode";
        ConfigurationSection display = settings.getConfigurationSection(renderer);
        if (display != null) {
            String canonical = NameTagConfiguration.TEAMS + "unlimited-nametag-mode";
            Map<String, Object> options = ConfigurationFiles.values(settings.getConfigurationSection(canonical));
            Map<String, Object> displayOptions = ConfigurationFiles.values(display);
            ConfigurationSection displayGroups = display.getConfigurationSection("Groups");
            displayOptions.remove("Groups");
            moveOption(displayOptions, "Enabled", "enabled");
            moveOption(displayOptions, "Disable-On-Boats", "disable-on-boats");
            moveOption(displayOptions, "Line-Height", "line-height");
            overlay(options, displayOptions);
            settings.set(canonical, options);
            settings.set(renderer, null);
            if (displayGroups != null) {
                settings.set("groups", mergeDisplayGroups(settings.getConfigurationSection("groups"), displayGroups));
            }
        }
        for (String[] alias : new String[][] {
            {NameTagConfiguration.TEAMS + "Anti-Override", NameTagConfiguration.TEAMS + "anti-override"},
            {"messages.Nametag-Enable", "messages.nametag-toggle-on"},
            {"messages.Nametag-Disable", "messages.nametag-toggle-off"}
        }) {
            if (settings.contains(alias[0])) {
                settings.set(alias[1], settings.get(alias[0]));
                settings.set(alias[0], null);
            }
        }
        return copy(settings);
    }

    private static void moveOption(Map<String, Object> options, String from, String to) {
        if (options.containsKey(from)) options.put(to, options.remove(from));
    }

    private static Map<String, Object> mergeDisplayGroups(ConfigurationSection legacy, ConfigurationSection display) {
        Map<String, Object> groups = ConfigurationFiles.values(legacy);
        for (String name : display.getKeys(false)) {
            ConfigurationSection group = display.getConfigurationSection(name);
            if (group == null) continue;
            String identity = "Default".equalsIgnoreCase(name) ? "_DEFAULT_" : name;
            String existing = groups.keySet().stream().filter(identity::equalsIgnoreCase).findFirst().orElse(identity);
            Map<String, Object> properties = ConfigurationFiles.values(legacy == null ? null : legacy.getConfigurationSection(existing));
            properties.putAll(ConfigurationFiles.values(group));
            groups.put(existing, properties);
        }
        return groups;
    }

    private static YamlConfiguration readTab(File folder, boolean prefixes) throws IOException, InvalidConfigurationException {
        YamlConfiguration tab = read(new File(folder, "config.yml"));
        ConfigValidation.validateShared(tab, "TAB/config.yml");
        normalizeIntervals(tab); normalizeConditions(tab);
        YamlConfiguration selected = new YamlConfiguration();
        for (String path : SCALARS) if (tab.contains(path)) selected.set(path, ConfigurationFiles.plain(tab.get(path)));
        for (String path : DEFINITIONS) if (!path.equals("animations") && tab.contains(path)) selected.set(path, ConfigurationFiles.plain(tab.get(path)));
        File animations = new File(folder, "animations.yml");
        if (animations.isFile()) selected.set("animations", ConfigurationFiles.values(read(animations)));
        if (prefixes) for (String name : Arrays.asList("groups", "users")) {
            File file = new File(folder, name + ".yml");
            if (file.isFile()) selected.set(name, formats(read(file)));
        }
        File messages = new File(folder, "messages.yml");
        if (messages.isFile()) {
            YamlConfiguration data = read(messages);
            String[][] keys = {{"nametag-toggle-on", "nametag.view-shown", "nametag-toggle-on", "nametags-shown", "nametag-preview-on"},
                {"nametag-toggle-off", "nametag.view-hidden", "nametag-toggle-off", "nametags-hidden", "nametag-preview-of", "nametag-preview-off"}};
            for (String[] mapping : keys) for (int i = 1; i < mapping.length; i++) if (data.contains(mapping[i])) {
                selected.set("messages." + mapping[0], ConfigurationFiles.plain(data.get(mapping[i]))); break;
            }
        }
        return copy(selected);
    }
    private static Map<String, Object> formats(ConfigurationSection root) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (String key : root.getKeys(false)) {
            ConfigurationSection entry = root.getConfigurationSection(key); if (entry == null) continue;
            Map<String, Object> data = new LinkedHashMap<>();
            if (key.equals("per-world") || key.equals("per-server")) {
                for (String scope : entry.getKeys(false)) {
                    ConfigurationSection scoped = entry.getConfigurationSection(scope); if (scoped == null) continue;
                    Map<String, Object> nested = formats(scoped); if (!nested.isEmpty()) data.put(scope, nested);
                }
            } else for (String property : Arrays.asList("tagprefix", "tagsuffix"))
                if (entry.contains(property)) data.put(property, ConfigurationFiles.plain(entry.get(property)));
            if (!data.isEmpty()) result.put(key, data);
        }
        return result;
    }
    private static void pruneFormats(ConfigurationSection local, ConfigurationSection stock) {
        if (local == null) return;
        for (String key : new ArrayList<>(local.getKeys(false))) {
            ConfigurationSection entry = local.getConfigurationSection(key); if (entry == null) continue;
            ConfigurationSection original = stock == null ? null : stock.getConfigurationSection(key);
            if (key.equals("per-world") || key.equals("per-server")) {
                for (String scope : new ArrayList<>(entry.getKeys(false))) {
                    ConfigurationSection nested = entry.getConfigurationSection(scope);
                    pruneFormats(nested, original == null ? null : original.getConfigurationSection(scope));
                    if (nested != null && nested.getKeys(false).isEmpty()) entry.set(scope, null);
                }
            } else for (String property : Arrays.asList("tagprefix", "tagsuffix")) {
                Object value = entry.get(property);
                if (equal(value, original == null ? null : original.get(property))) entry.set(property, null);
            }
            if (entry.getKeys(false).isEmpty()) local.set(key, null);
        }
    }
    private static void stripFormats(ConfigurationSection root) {
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            ConfigurationSection entry = root.getConfigurationSection(key); if (entry == null) continue;
            if (key.equals("per-world") || key.equals("per-server")) {
                for (String scope : entry.getKeys(false)) stripFormats(entry.getConfigurationSection(scope));
            } else { entry.set("tagprefix", null); entry.set("tagsuffix", null); }
        }
    }
    static void normalize(YamlConfiguration yaml) throws InvalidConfigurationException {
        normalizeIntervals(yaml);
        normalizeConditions(yaml);
        // Normal visibility checks are mandatory; retire the former local bypass.
        String alwaysVisible = NameTagConfiguration.UNLIMITED + "always-visible";
        if (yaml.contains(alwaysVisible)) yaml.set(alwaysVisible, null);
        // MineageNameTag always registers its expansion when PlaceholderAPI is enabled.
        // These retired local flags must not survive a configuration upgrade.
        yaml.set("placeholderapi.register-expansion", null);
        yaml.set("placeholders.register-tab-expansion", null);
        removeEmpty(yaml, "placeholderapi");
        removeEmpty(yaml, "placeholders");
        for (String[] keys : MESSAGE_KEYS) {
            String canonical = "messages." + keys[0];
            for (int i = 1; i < keys.length; i++) {
                String oldKey = "messages." + keys[i];
                if (!yaml.contains(oldKey)) continue;
                if (!yaml.contains(canonical)) yaml.set(canonical, yaml.get(oldKey));
                yaml.set(oldKey, null);
            }
        }
    }
    private static void pruneStockMessages(YamlConfiguration yaml, YamlConfiguration stock) {
        for (String[] keys : MESSAGE_KEYS) {
            String canonical = "messages." + keys[0];
            boolean hasLegacy = false;
            for (int i = 1; i < keys.length; i++) {
                String path = "messages." + keys[i];
                hasLegacy |= yaml.contains(path);
            }
            // Pre-layout-2 configs used these same toggle names as copied view-message aliases.
            // Identify their stock copies before choosing the new shared message, so custom
            // preview/view text is not masked by an old alias or a preferred stock preview.
            if (hasLegacy && equal(yaml.get(canonical), stock.get(canonical))) yaml.set(canonical, null);
            if (!yaml.contains(canonical)) {
                for (int i = 1; i < keys.length; i++) {
                    String path = "messages." + keys[i];
                    if (equal(yaml.get(path), stock.get(path))) yaml.set(path, null);
                }
            }
            String view = "messages." + keys[keys.length - 1];
            if (equal(yaml.get(view), stock.get(view))) yaml.set(view, null);
        }
    }
    private static void normalizeConditions(YamlConfiguration yaml) {
        ConfigurationSection conditions = yaml.getConfigurationSection("conditions");
        if (conditions == null) return;
        for (String name : conditions.getKeys(false)) {
            ConfigurationSection entry = conditions.getConfigurationSection(name); if (entry == null) continue;
            for (String[] alias : new String[][]{{"yes", "true"}, {"no", "false"}}) if (entry.contains(alias[0])) {
                if (!entry.contains(alias[1])) entry.set(alias[1], entry.get(alias[0]));
                entry.set(alias[0], null);
            }
        }
    }
    private static void normalizeIntervals(YamlConfiguration yaml) throws InvalidConfigurationException {
        ConfigurationSection old = yaml.getConfigurationSection("placeholderapi-refresh-intervals");
        if (old == null) return;
        Map<String, Object> merged = ConfigurationFiles.values(old);
        ConfigurationSection current = yaml.getConfigurationSection("placeholder-refresh-intervals");
        if (current != null) merged.putAll(ConfigurationFiles.values(current));
        yaml.set("placeholder-refresh-intervals", merged); yaml.set("placeholderapi-refresh-intervals", null);
        YamlConfiguration normalized = copy(yaml);
        yaml.set("placeholder-refresh-intervals", normalized.getConfigurationSection("placeholder-refresh-intervals"));
    }
    private static void removeEmpty(YamlConfiguration yaml, String path) {
        ConfigurationSection section = yaml.getConfigurationSection(path);
        if (section != null && section.getKeys(false).isEmpty()) yaml.set(path, null);
    }
    private static boolean equal(Object first, Object second) { return first != null && Objects.equals(ConfigurationFiles.plain(first), ConfigurationFiles.plain(second)); }
    private static YamlConfiguration legacy() throws IOException, InvalidConfigurationException {
        return readResource("/defaults/legacy-1.0.4.yml");
    }
    private static YamlConfiguration readResource(String path) throws IOException, InvalidConfigurationException {
        try (InputStream input = SharedTabSettings.class.getResourceAsStream(path)) {
            if (input == null) throw new FileNotFoundException("Missing bundled configuration " + path);
            YamlConfiguration yaml = new YamlConfiguration(); yaml.load(new InputStreamReader(input, StandardCharsets.UTF_8)); return yaml;
        }
    }
    private static YamlConfiguration read(File file) throws IOException, InvalidConfigurationException {
        return ConfigurationFiles.parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8), "TAB/" + file.getName());
    }
    private static YamlConfiguration copy(YamlConfiguration yaml) throws InvalidConfigurationException { return ConfigurationFiles.parse(yaml.saveToString(), "nametag settings"); }
    private static YamlConfiguration merge(YamlConfiguration base, YamlConfiguration override) throws InvalidConfigurationException {
        Map<String, Object> values = ConfigurationFiles.values(base); overlay(values, ConfigurationFiles.values(override));
        // Named definitions override as a unit, preventing old branch/replacement keys leaking in.
        for (String path : DEFINITIONS) {
            ConfigurationSection section = override.getConfigurationSection(path);
            if (section == null) continue;
            Map<String, Object> entries = ConfigurationFiles.values(base.getConfigurationSection(path));
            entries.putAll(ConfigurationFiles.values(section)); values.put(path, entries);
        }
        return ConfigurationFiles.fromMap(values);
    }
    @SuppressWarnings("unchecked")
    private static void overlay(Map<String, Object> target, Map<String, Object> source) {
        source.forEach((key, value) -> {
            if (value instanceof Map && target.get(key) instanceof Map) overlay((Map<String, Object>) target.get(key), (Map<String, Object>) value);
            else target.put(key, value);
        });
    }
}
