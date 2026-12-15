package me.mineage.nametag.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ConfigValidation {
    private static final String RENDERER = "Unlimited-Name-Tag-Mode";
    private static final String LEGACY_RENDERER = "unlimited-nametag-mode";
    private static final List<String> NAME_COMPONENTS = Arrays.asList("tagprefix", "customtagname", "tagsuffix");
    private static final Set<String> RENDERER_KEYS = new HashSet<>(Arrays.asList(
            "Enabled", "enabled", "Disable-On-Boats", "disable-on-boats", "Line-Height", "line-height",
            "dynamic-lines", "static-lines", "Groups", "disable-condition", "always-visible"));

    private ConfigValidation() {}

    static void validateLocal(YamlConfiguration config, String source) {
        ConfigurationSection teams = optionalMapping(config, "scoreboard-teams", source);
        if (teams != null) {
            optionalBoolean(teams, "Anti-Override", source);
            optionalBoolean(teams, "anti-override", source);
            ConfigurationSection legacy = optionalMapping(teams, LEGACY_RENDERER, source);
            ConfigurationSection modern = optionalMapping(teams, RENDERER, source);
            validateRenderer(legacy, source);
            validateRenderer(modern, source);
            validateDisplayGroups(legacy, modern, source);
        }
        validateMessages(config, source);
        validateShared(config, source);
    }

    static void validateMessages(YamlConfiguration config, String source) {
        ConfigurationSection messages = optionalMapping(config, "messages", source);
        if (messages != null) {
            for (String key : Arrays.asList("Nametag-Enable", "Nametag-Disable", "nametag-toggle-on",
                    "nametag-toggle-off", "Reload", "NoPermissions", "IncorrectUsage")) {
                Object value = messages.get(key);
                if (value != null && !(value instanceof String)) {
                    throw invalid(source, path(messages, key), "must be text");
                }
            }
        }
    }

    static void validateRenderer(ConfigurationSection renderer, String source) {
        if (renderer == null) return;
        for (String key : Arrays.asList("Enabled", "enabled", "Disable-On-Boats", "disable-on-boats")) {
            optionalBoolean(renderer, key, source);
        }
        for (String key : Arrays.asList("Line-Height", "line-height")) {
            Object value = renderer.get(key);
            if (value != null) requireFinite(value, source, path(renderer, key));
        }

        Set<String> dynamic = new HashSet<>();
        Object lines = renderer.get("dynamic-lines");
        String dynamicPath = path(renderer, "dynamic-lines");
        if (lines != null) {
            if (!(lines instanceof List)) throw invalid(source, dynamicPath, "must be a YAML list of line names");
            List<?> entries = (List<?>) lines;
            for (int i = 0; i < entries.size(); i++) {
                Object line = entries.get(i);
                String entry = dynamicPath + "[" + i + "]";
                if (!(line instanceof String) || ((String) line).trim().isEmpty()) {
                    throw invalid(source, entry, "must be a nonblank line name");
                }
                if (!dynamic.add((String) line)) throw invalid(source, entry, "repeats the line '" + line + "'");
            }
        }

        ConfigurationSection fixed = optionalMapping(renderer, "static-lines", source);
        if (fixed != null) {
            for (Map.Entry<String, Object> entry : fixed.getValues(false).entrySet()) {
                String line = entry.getKey();
                String entryPath = path(fixed, line);
                if (line.trim().isEmpty()) throw invalid(source, entryPath, "must have a nonblank line name");
                if (dynamic.contains(line)) throw invalid(source, entryPath, "is also defined in " + dynamicPath);
                requireFinite(entry.getValue(), source, entryPath);
            }
        }
    }

    static void validateShared(YamlConfiguration config, String source) {
        for (String key : Arrays.asList("scoreboard-teams.enabled", "scoreboard-teams.can-see-friendly-invisibles",
                "scoreboard-teams.invisible-nametags", "assign-groups-by-permissions")) {
            optionalBoolean(config, key, source);
        }
        for (String key : Arrays.asList("placeholders.date-format", "placeholders.time-format")) {
            Object pattern = config.get(key);
            if (pattern == null) continue;
            if (!(pattern instanceof String)) throw invalid(source, key, "must be a date or time pattern");
            try {
                new java.text.SimpleDateFormat((String) pattern);
            } catch (IllegalArgumentException ex) {
                throw invalid(source, key, "has an invalid format (" + ex.getMessage() + ")");
            }
        }
        Object permissionInterval = config.get("permission-refresh-interval");
        if (permissionInterval != null
                && requireInteger(permissionInterval, source, "permission-refresh-interval") < 50) {
            throw invalid(source, "permission-refresh-interval", "must be at least 50 milliseconds");
        }
        for (String key : Arrays.asList("placeholder-refresh-intervals", "placeholderapi-refresh-intervals")) {
            ConfigurationSection intervals = optionalMapping(config, key, source);
            if (intervals == null) continue;
            for (Map.Entry<String, Object> entry : intervals.getValues(false).entrySet()) {
                String entryPath = path(intervals, entry.getKey());
                int millis = requireInteger(entry.getValue(), source, entryPath);
                if (millis != -1 && (millis < 50 || millis % 50 != 0)) {
                    throw invalid(source, entryPath, "must be -1 or a positive multiple of 50 milliseconds");
                }
            }
        }
    }

    static List<String> warnings(YamlConfiguration local, Set<String> renderedProperties, String source) {
        List<String> warnings = new ArrayList<>();
        ConfigurationSection renderer = local.getConfigurationSection("scoreboard-teams." + RENDERER);
        if (renderer == null) return warnings;
        for (String key : renderer.getKeys(false)) {
            if (!RENDERER_KEYS.contains(key)) {
                warnings.add(source + ": " + path(renderer, key) + " is not a recognized renderer setting");
            }
        }
        ConfigurationSection groups = renderer.getConfigurationSection("Groups");
        if (groups == null) return warnings;
        for (String rank : groups.getKeys(false)) {
            ConfigurationSection group = groups.getConfigurationSection(rank);
            if (group == null) continue;
            for (String key : group.getKeys(false)) {
                String entry = source + ": " + path(group, key);
                if ("nametag".equalsIgnoreCase(key)) {
                    warnings.add(entry + " uses a generated line. Set tagprefix, customtagname or tagsuffix instead");
                } else if (!renderedProperties.contains(key) && !NAME_COMPONENTS.contains(key)) {
                    warnings.add(entry + " is not configured in dynamic-lines or static-lines");
                }
            }
        }
        return warnings;
    }

    private static void validateDisplayGroups(ConfigurationSection legacy, ConfigurationSection modern, String source) {
        if (modern == null) return;
        ConfigurationSection groups = optionalMapping(modern, "Groups", source);
        if (groups == null) return;
        Set<String> rendered = new HashSet<>(NAME_COMPONENTS);
        ConfigurationSection dynamic = modern.contains("dynamic-lines") ? modern : legacy;
        if (dynamic != null) rendered.addAll(dynamic.getStringList("dynamic-lines"));
        addStaticNames(rendered, legacy);
        addStaticNames(rendered, modern);
        rendered.remove("nametag");
        Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String, Object> rank : groups.getValues(false).entrySet()) {
            String name = rank.getKey();
            if (!names.add("Default".equalsIgnoreCase(name) ? "_DEFAULT_" : name)) {
                throw invalid(source, path(groups, name), "duplicates a case-insensitive group name");
            }
            if (!(rank.getValue() instanceof ConfigurationSection)) {
                throw invalid(source, path(groups, rank.getKey()), "must be a YAML mapping of line names to text");
            }
            ConfigurationSection group = (ConfigurationSection) rank.getValue();
            for (Map.Entry<String, Object> entry : group.getValues(false).entrySet()) {
                if (rendered.contains(entry.getKey()) && !isLineText(entry.getValue())) {
                    throw invalid(source, path(group, entry.getKey()), "must be text or a list of scalar values");
                }
            }
        }
    }

    private static void addStaticNames(Set<String> rendered, ConfigurationSection renderer) {
        if (renderer == null) return;
        ConfigurationSection fixed = renderer.getConfigurationSection("static-lines");
        if (fixed != null) rendered.addAll(fixed.getKeys(false));
    }

    private static boolean isLineText(Object value) {
        if (value instanceof List) {
            for (Object part : (List<?>) value) {
                if (!isScalar(part)) return false;
            }
            return true;
        }
        return isScalar(value);
    }

    private static boolean isScalar(Object value) {
        return value instanceof String || value instanceof Number || value instanceof Boolean;
    }

    private static void optionalBoolean(ConfigurationSection section, String key, String source) {
        Object value = section.get(key);
        if (value != null && !(value instanceof Boolean)) {
            throw invalid(source, path(section, key), "must be true or false");
        }
    }

    private static ConfigurationSection optionalMapping(ConfigurationSection section, String key, String source) {
        Object value = section.get(key);
        if (value == null) return null;
        if (!(value instanceof ConfigurationSection)) throw invalid(source, path(section, key), "must be a YAML mapping");
        return (ConfigurationSection) value;
    }

    private static void requireFinite(Object value, String source, String key) {
        if (value instanceof Number || value instanceof String) {
            try {
                if (Double.isFinite(Double.parseDouble(value.toString().trim()))) return;
            } catch (NumberFormatException ignored) {
                // Report the setting path using the same error as for other invalid values.
            }
        }
        throw invalid(source, key, "must be a finite number");
    }

    private static int requireInteger(Object value, String source, String key) {
        if (value instanceof Number || value instanceof String) {
            try {
                return Integer.parseInt(value.toString());
            } catch (NumberFormatException ignored) {
                // Use a configuration diagnostic rather than a raw number parsing error.
            }
        }
        throw invalid(source, key, "must be an integer");
    }

    private static String path(ConfigurationSection section, String key) {
        String parent = section.getCurrentPath();
        return parent.isEmpty() ? key : parent + "." + key;
    }

    private static IllegalArgumentException invalid(String source, String key, String message) {
        return new IllegalArgumentException(source + ": " + key + " " + message);
    }
}
