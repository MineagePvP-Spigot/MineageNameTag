package me.mineage.nametag.config;

import me.mineage.nametag.MineageNameTag;
import me.mineage.nametag.engine.NameTagEngine;
import me.mineage.nametag.engine.NameTagPlayer;
import me.mineage.nametag.engine.Property;
import me.mineage.nametag.hook.Hooks;
import me.mineage.nametag.hook.TabBridge;
import me.mineage.nametag.text.TextResolver;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SharedTabSettingsTest {
    private static final List<String> FILES = Arrays.asList("config.yml", "groups.yml", "users.yml", "animations.yml", "messages.yml");
    @TempDir Path root;
    private Path mineage() { return root.resolve("MineageNameTag"); }
    private Path tab() throws IOException {
        Path folder = root.resolve("TAB"); Files.createDirectories(folder);
        for (String name : FILES) try (InputStream input = getClass().getResourceAsStream("/tab-config-6.2.0/" + name)) {
            assertNotNull(input); Files.copy(input, folder.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        }
        return folder;
    }
    private YamlConfiguration read(Path folder, String name) throws Exception {
        if (!Files.exists(folder.resolve(name)) && folder.equals(mineage()) && !name.equals("config.yml")) {
            YamlConfiguration main = read(folder, "config.yml");
            return ConfigurationFiles.fromMap(ConfigurationFiles.values(main.getConfigurationSection(name.replace(".yml", ""))));
        }
        return ConfigurationFiles.parse(new String(Files.readAllBytes(folder.resolve(name)), StandardCharsets.UTF_8), name);
    }
    private void write(Path folder, String name, String text) throws Exception {
        Files.createDirectories(folder);
        if (folder.equals(mineage()) && !name.equals("config.yml") && Files.exists(folder.resolve("config.yml")) &&
                (Files.isRegularFile(folder.resolve(ConfigurationFiles.LAYOUT_MARKER)) || read(folder, "config.yml").getInt("config-version", 0) >= ConfigurationFiles.CURRENT_LAYOUT)) {
            YamlConfiguration main = read(folder, "config.yml");
            main.set(name.replace(".yml", ""), ConfigurationFiles.values(ConfigurationFiles.parse(text, name)));
            Files.write(folder.resolve("config.yml"), main.saveToString().getBytes(StandardCharsets.UTF_8));
        } else Files.write(folder.resolve(name), text.getBytes(StandardCharsets.UTF_8));
    }
    private Map<String, byte[]> snapshot(Path folder) throws IOException {
        Map<String, byte[]> result = new LinkedHashMap<>(); for (String name : FILES) if (Files.exists(folder.resolve(name))) result.put(name, Files.readAllBytes(folder.resolve(name)));
        if (Files.isRegularFile(folder.resolve(ConfigurationFiles.LAYOUT_MARKER))) result.put(ConfigurationFiles.LAYOUT_MARKER, Files.readAllBytes(folder.resolve(ConfigurationFiles.LAYOUT_MARKER)));
        return result;
    }
    private void unchanged(Map<String, byte[]> original, Path folder) throws IOException {
        for (String name : original.keySet()) assertArrayEquals(original.get(name), Files.readAllBytes(folder.resolve(name)), name);
    }
    private YamlConfiguration legacy() throws Exception {
        try (InputStream input = getClass().getResourceAsStream("/mineagenametag-1.0.3-config.yml")) {
            YamlConfiguration yaml = new YamlConfiguration(); yaml.load(new InputStreamReader(input, StandardCharsets.UTF_8)); return yaml;
        }
    }
    private Player alice() {
        Player player = mock(Player.class); World world = mock(World.class);
        when(player.getName()).thenReturn("Alice"); when(player.getUniqueId()).thenReturn(UUID.fromString("8a969bc8-6cbe-490d-86a0-0b9266a6c311"));
        when(player.getWorld()).thenReturn(world); when(world.getName()).thenReturn("world1"); return player;
    }

    @Test void actualTab620DefaultsAreInheritedWithoutCopyingThemIntoGeneratedFiles() throws Exception {
        Path tab = tab(); Map<String, byte[]> original = snapshot(tab);
        ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); NameTagConfiguration result = files.load();
        assertTrue(files.usingTabSettings()); assertNull(files.lastBackup());
        YamlConfiguration local = read(mineage(), "config.yml"), upstream = read(tab, "config.yml");
        assertFalse(local.contains("tab-compatibility"));
        for (String key : Arrays.asList("enabled", "use-tab-prefix-suffix", "respect-tab-visibility"))
            assertTrue(result.bool("tab-compatibility." + key, false), "Effective compatibility default: " + key);
        assertFalse(local.contains(NameTagConfiguration.UNLIMITED + "disable-condition"));
        assertFalse(result.yaml.contains(NameTagConfiguration.UNLIMITED + "disable-condition"));
        assertEquals("", result.text(NameTagConfiguration.UNLIMITED + "disable-condition", ""));
        assertFalse(upstream.getBoolean("placeholders.register-tab-expansion", true));
        assertFalse(local.contains("placeholderapi"));
        assertFalse(result.yaml.contains("placeholderapi.register-expansion"));
        assertFalse(result.yaml.contains("placeholders.register-tab-expansion"));
        for (String key : Arrays.asList("enabled", "enable-collision", "invisible-nametags", "can-see-friendly-invisibles", "disable-condition")) {
            String path = "scoreboard-teams." + key; assertFalse(local.contains(path), path); assertEquals(upstream.get(path), result.yaml.get(path), path);
        }
        for (String key : Arrays.asList("placeholders", "conditions", "placeholder-output-replacements", "placeholder-refresh-intervals", "assign-groups-by-permissions", "primary-group-finding-list", "permission-refresh-interval", "debug")) assertFalse(local.contains(key), key);
        assertEquals(ConfigurationFiles.values(upstream.getConfigurationSection("placeholder-refresh-intervals")), ConfigurationFiles.values(result.yaml.getConfigurationSection(NameTagConfiguration.REFRESH)));
        assertFalse(local.contains("placeholderapi-refresh-intervals")); assertFalse(local.contains("config-version"));
        assertFalse(result.yaml.contains("config-version")); assertTrue(Files.isRegularFile(mineage().resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertEquals(0, Files.size(mineage().resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertTrue(read(mineage(), "animations.yml").getKeys(false).isEmpty()); assertTrue(result.yaml.contains("animations.ServerName.texts"));
        assertFalse(read(mineage(), "groups.yml").contains("_DEFAULT_.tagprefix")); assertFalse(read(mineage(), "groups.yml").contains("Player"));
        assertEquals("&2&lPlayer &3", result.property(alice(), "Player", "tagprefix"));
        assertEquals("&2&lOwner &a", result.property(alice(), "Owner", "tagprefix"));
        assertFalse(result.yaml.contains("groups._DEFAULT_.tabprefix")); assertFalse(result.yaml.contains("groups._DEFAULT_.customtabname"));
        assertEquals(5, read(mineage(), "messages.yml").getKeys(false).size());
        assertEquals("&cInsufficient Permission", result.text("messages.NoPermissions", ""));
        assertEquals("&cUSAGE: %usage%", result.text("messages.IncorrectUsage", ""));
        assertEquals("&8[&3NameTag&8] &aEnabled", result.text("messages.nametag-toggle-on", ""));
        assertEquals("&8[&3NameTag&8] &cDisabled", result.text("messages.nametag-toggle-off", ""));
        for (String oldKey : Arrays.asList("nametag-preview-on", "nametag-preview-of", "nametag-preview-off", "nametags-shown", "nametags-hidden"))
            assertFalse(result.yaml.contains("messages." + oldKey));
        for (String name : FILES) if (!name.equals("config.yml")) assertFalse(Files.exists(mineage().resolve(name)), name); unchanged(original, tab);
    }

    @Test void changedTabScalarsConditionsReplacementsAnimationsAndLocaleDriveNametagText() throws Exception {
        Path tab = tab(); YamlConfiguration yaml = read(tab, "config.yml");
        yaml.set("scoreboard-teams.enabled", false); yaml.set("scoreboard-teams.enable-collision", "permission:collision");
        yaml.set("scoreboard-teams.invisible-nametags", true); yaml.set("scoreboard-teams.can-see-friendly-invisibles", true);
        yaml.set("scoreboard-teams.disable-condition", "%world%=arena");
        yaml.set("placeholders.date-format", "'TAB date'"); yaml.set("placeholders.time-format", "'TAB time'");
        yaml.set("placeholders.time-offset", 3); yaml.set("placeholders.locale", "fr-FR"); yaml.set("placeholders.register-tab-expansion", true);
        yaml.set("assign-groups-by-permissions", true); yaml.set("primary-group-finding-list", Arrays.asList("Helper", "default"));
        yaml.set("permission-refresh-interval", 2000); yaml.set("debug", true);
        yaml.set("conditions.nick.conditions", Collections.singletonList("%player%=Alice")); yaml.set("conditions.nick.true", "TAB true"); yaml.set("conditions.nick.false", "TAB false");
        yaml.set("placeholder-output-replacements.%player%.Alice", "TAB name");
        yaml.set("placeholder-refresh-intervals.%badge%", -1); write(tab, "config.yml", yaml.saveToString());
        write(tab, "animations.yml", "badge: {change-interval: 100, texts: ['TAB badge']}\n");
        Map<String, byte[]> original = snapshot(tab);
        NameTagConfiguration result = new ConfigurationFiles(mineage().toFile(), tab.toFile()).load();
        for (String path : Arrays.asList("scoreboard-teams.enabled", "scoreboard-teams.enable-collision", "scoreboard-teams.invisible-nametags", "scoreboard-teams.can-see-friendly-invisibles", "scoreboard-teams.disable-condition", "placeholders.time-offset", "placeholders.locale", "assign-groups-by-permissions", "primary-group-finding-list", "permission-refresh-interval", "debug")) assertEquals(yaml.get(path), result.yaml.get(path), path);
        assertFalse(result.yaml.contains("placeholderapi.register-expansion")); assertFalse(result.yaml.contains("placeholders.register-tab-expansion"));
        assertFalse(result.yaml.contains("conditions.nick.yes")); assertFalse(result.yaml.contains("animations.ServerName"));
        TextResolver resolver = new TextResolver(mock(MineageNameTag.class), result); Player player = alice();
        // Replacement changes the comparison's player token as well as rendered text.
        assertEquals("TAB false", resolver.resolve(player, player, "%condition:nick%"));
        assertEquals("TAB name TAB badge TAB date TAB time", resolver.resolve(player, player, "%player% %animation:badge% %date% %time%"));
        unchanged(original, tab);
    }

    @Test void upgradesOldFiveFileDefaultsKeepsCustomOverridesAndBacksUpTheEntireSet() throws Exception {
        Path tab = tab(); YamlConfiguration old = legacy();
        old.set("placeholders.date-format", "yyyy 'Mineage'"); old.set("permission-refresh-interval", 2000);
        old.set("groups.VIP.tagprefix", "&d[Mineage] "); old.set("groups.VIP.abovename", "Custom line");
        old.set("users.Alice.tagsuffix", ""); old.set("animations.custom", Collections.singletonMap("texts", Collections.singletonList("Custom frame")));
        for (String section : Arrays.asList("groups", "users", "animations", "messages")) {
            write(mineage(), section + ".yml", ConfigurationFiles.fromMap(ConfigurationFiles.values(old.getConfigurationSection(section))).saveToString()); old.set(section, null);
        }
        write(mineage(), "config.yml", old.saveToString()); Map<String, byte[]> before = snapshot(mineage()), tabBefore = snapshot(tab);
        ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); NameTagConfiguration loaded = files.load();
        assertNotNull(files.lastBackup()); unchanged(before, files.lastBackup());
        YamlConfiguration local = read(mineage(), "config.yml");
        assertEquals("yyyy 'Mineage'", local.getString("placeholders.date-format")); assertEquals(2000, local.getInt("permission-refresh-interval"));
        assertFalse(local.contains("scoreboard-teams.enabled")); assertFalse(local.contains("conditions")); assertFalse(local.contains(NameTagConfiguration.REFRESH));
        assertFalse(local.contains("placeholder-output-replacements")); assertFalse(local.contains("primary-group-finding-list"));
        assertFalse(local.contains(NameTagConfiguration.UNLIMITED + "disable-condition"));
        assertEquals("", loaded.text(NameTagConfiguration.UNLIMITED + "disable-condition", ""));
        assertFalse(read(mineage(), "animations.yml").contains("ServerName")); assertTrue(read(mineage(), "animations.yml").contains("custom"));
        assertEquals("&d[Mineage] ", loaded.localProperty(alice(), "VIP", "tagprefix")); assertEquals("", loaded.localProperty(alice(), "VIP", "tagsuffix"));
        assertEquals("Custom line", loaded.property(alice(), "VIP", "abovename"));
        assertNull(loaded.localProperty(alice(), "Player", "tagprefix"));
        Map<String, byte[]> migrated = snapshot(mineage()); files.load(); assertNull(files.lastBackup()); unchanged(migrated, mineage()); unchanged(tabBefore, tab);
    }

    @Test void deliberatePostMigrationOverridesSurviveEvenWhenTheyMatchFormerDefaults() throws Exception {
        Path tab = tab(); ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); files.load();
        YamlConfiguration local = read(mineage(), "config.yml"); local.set("scoreboard-teams.enable-collision", true); local.set("placeholders.date-format", "dd.MM.yyyy");
        local.set(NameTagConfiguration.UNLIMITED + "disable-condition", "%world%=custom-nametag-world");
        write(mineage(), "config.yml", local.saveToString()); write(mineage(), "groups.yml", "_DEFAULT_: {tagprefix: '%luckperms-prefix%', tagsuffix: ''}\n");
        YamlConfiguration shared = read(tab, "config.yml"); shared.set("scoreboard-teams.enable-collision", false); shared.set("placeholders.date-format", "MM/dd/yyyy");
        shared.set("placeholders.register-tab-expansion", true); shared.set(NameTagConfiguration.TEAMS + "disable-condition", "%world%=tab-disabled-world");
        write(tab, "config.yml", shared.saveToString());
        Map<String, byte[]> before = snapshot(mineage()); NameTagConfiguration loaded = files.load();
        assertTrue(loaded.bool("scoreboard-teams.enable-collision", false)); assertEquals("dd.MM.yyyy", loaded.text("placeholders.date-format", ""));
        assertEquals("%luckperms-prefix%", loaded.localProperty(alice(), "default", "tagprefix")); assertEquals("", loaded.localProperty(alice(), "default", "tagsuffix"));
        assertFalse(loaded.yaml.contains("placeholderapi.register-expansion"));
        assertFalse(read(mineage(), "config.yml").contains("placeholderapi"));
        assertTrue(read(tab, "config.yml").getBoolean("placeholders.register-tab-expansion"), "TAB's own expansion setting remains unchanged");
        assertEquals("%world%=custom-nametag-world", loaded.text(NameTagConfiguration.UNLIMITED + "disable-condition", ""));
        assertEquals("%world%=custom-nametag-world", read(mineage(), "config.yml").getString(NameTagConfiguration.UNLIMITED + "disable-condition"));
        assertEquals("%world%=tab-disabled-world", loaded.text(NameTagConfiguration.TEAMS + "disable-condition", ""));
        assertFalse(read(mineage(), "config.yml").contains(NameTagConfiguration.TEAMS + "disable-condition"), "TAB's separate condition is inherited without copying");
        unchanged(before, mineage()); assertNull(files.lastBackup());
    }

    @Test void retiredVersionTwoKeepsIntentionalStockEqualOverridesWhenConvertedToTheInternalMarker() throws Exception {
        Path tab = tab(); YamlConfiguration stock = legacy(), local = new YamlConfiguration();
        local.set("config-version", 2);
        local.set("scoreboard-teams.enable-collision", stock.get("scoreboard-teams.enable-collision"));
        local.set("placeholders.date-format", stock.get("placeholders.date-format"));
        local.set("groups._DEFAULT_.tagprefix", stock.get("groups._DEFAULT_.tagprefix"));
        local.set("messages.nametags-shown", stock.get("messages.nametags-shown"));
        write(mineage(), "config.yml", local.saveToString());
        YamlConfiguration shared = read(tab, "config.yml"); shared.set("scoreboard-teams.enable-collision", false);
        shared.set("placeholders.date-format", "MM/dd/yyyy"); write(tab, "config.yml", shared.saveToString());
        write(tab, "groups.yml", "_DEFAULT_: {tagprefix: 'TAB prefix'}\n");
        write(tab, "messages.yml", "nametag: {view-shown: 'TAB shown'}\n");
        Map<String, byte[]> original = snapshot(mineage()), tabOriginal = snapshot(tab);
        ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); NameTagConfiguration loaded = files.load();
        assertTrue(loaded.bool("scoreboard-teams.enable-collision", false));
        assertEquals(stock.getString("placeholders.date-format"), loaded.text("placeholders.date-format", ""));
        assertEquals(stock.getString("groups._DEFAULT_.tagprefix"), loaded.localProperty(alice(), "default", "tagprefix"));
        assertEquals(stock.getString("messages.nametags-shown"), loaded.text("messages.nametag-toggle-on", ""));
        assertFalse(read(mineage(), "config.yml").contains("config-version")); assertFalse(loaded.yaml.contains("config-version"));
        assertTrue(Files.isRegularFile(mineage().resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertEquals(0, Files.size(mineage().resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertNotNull(files.lastBackup()); unchanged(original, files.lastBackup());
        assertFalse(Files.exists(files.lastBackup().resolve(ConfigurationFiles.LAYOUT_MARKER)), "An older installation did not have a marker to back up");
        Map<String, byte[]> migrated = snapshot(mineage()); files.load(); assertNull(files.lastBackup()); unchanged(migrated, mineage()); unchanged(tabOriginal, tab);
    }

    @ParameterizedTest @ValueSource(strings = {"false", "0", "1", "99"})
    void internalMarkerWinsOverRetiredVersionEditsAndKeepsMainFilePrecedence(String retiredValue) throws Exception {
        Path tab = tab(); ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); files.load();
        YamlConfiguration stock = legacy(), local = read(mineage(), "config.yml");
        local.set("config-version", retiredValue.equals("false") ? Boolean.FALSE : Integer.valueOf(retiredValue));
        local.set("scoreboard-teams.enable-collision", stock.get("scoreboard-teams.enable-collision"));
        local.set("placeholders.date-format", stock.get("placeholders.date-format"));
        local.set("groups._DEFAULT_.tagprefix", stock.get("groups._DEFAULT_.tagprefix"));
        local.set("groups.VIP.abovename", "Main line"); write(mineage(), "config.yml", local.saveToString());
        Files.write(mineage().resolve("groups.yml"), "VIP: {abovename: 'Old companion line', belowname: 'Missing main value'}\n".getBytes(StandardCharsets.UTF_8));
        YamlConfiguration shared = read(tab, "config.yml"); shared.set("scoreboard-teams.enable-collision", false);
        shared.set("placeholders.date-format", "MM/dd/yyyy"); write(tab, "config.yml", shared.saveToString());
        Map<String, byte[]> original = snapshot(mineage()), tabOriginal = snapshot(tab);
        NameTagConfiguration loaded = files.load();
        assertTrue(loaded.bool("scoreboard-teams.enable-collision", false));
        assertEquals(stock.getString("placeholders.date-format"), loaded.text("placeholders.date-format", ""));
        assertEquals(stock.getString("groups._DEFAULT_.tagprefix"), loaded.localProperty(alice(), "default", "tagprefix"));
        assertEquals("Main line", loaded.property(alice(), "VIP", "abovename"));
        assertEquals("Missing main value", loaded.property(alice(), "VIP", "belowname"));
        assertFalse(Files.exists(mineage().resolve("groups.yml")));
        assertFalse(read(mineage(), "config.yml").contains("config-version")); assertFalse(loaded.yaml.contains("config-version"));
        assertNotNull(files.lastBackup()); unchanged(original, files.lastBackup());
        Map<String, byte[]> migrated = snapshot(mineage()); files.load(); assertNull(files.lastBackup()); unchanged(migrated, mineage()); unchanged(tabOriginal, tab);
    }

    @Test void localNamedDefinitionsReplaceCompleteTabEntriesAndPreserveOtherTabDefinitions() throws Exception {
        Path tab = tab(); ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); files.load();
        YamlConfiguration local = read(mineage(), "config.yml");
        local.set("conditions.nick.conditions", Collections.singletonList("%player%=Alice")); local.set("conditions.nick.yes", "Local true");
        local.set("placeholder-output-replacements.%player%.Alice", "Local Alice"); write(mineage(), "config.yml", local.saveToString());
        write(mineage(), "animations.yml", "ServerName: {texts: ['Local frame']}\n");
        NameTagConfiguration loaded = files.load(); assertFalse(loaded.yaml.contains("conditions.nick.false")); assertFalse(loaded.yaml.contains("conditions.nick.yes"));
        assertFalse(loaded.yaml.contains("animations.ServerName.change-interval")); assertTrue(loaded.yaml.contains("animations.MyAnimation1"));
        assertEquals("Local true", loaded.text("conditions.nick.true", ""));
        assertEquals("Local Alice Local frame", new TextResolver(mock(MineageNameTag.class), loaded).resolve(alice(), alice(), "%player% %animation:ServerName%"));
    }

    @Test void sharedFileEditsAndDefinitionDeletionAreAppliedOnNextMineageReload() throws Exception {
        Path tab = tab(); ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); NameTagConfiguration first = files.load();
        assertTrue(first.yaml.contains("animations.ServerName"));
        YamlConfiguration shared = read(tab, "config.yml"); shared.set("conditions", Collections.emptyMap()); shared.set("scoreboard-teams.enable-collision", false); write(tab, "config.yml", shared.saveToString());
        write(tab, "animations.yml", "{}\n"); Map<String, byte[]> local = snapshot(mineage());
        NameTagConfiguration changed = files.load(); assertFalse(changed.yaml.contains("animations.ServerName")); assertFalse(changed.yaml.contains("conditions.nick"));
        assertFalse(changed.bool("scoreboard-teams.enable-collision", true)); unchanged(local, mineage()); assertNull(files.lastBackup());
    }

    @Test void absentOrDisabledTabUsesInternalFallbackWithoutCopyingSharedDefaults() throws Exception {
        ConfigurationFiles standalone = new ConfigurationFiles(mineage().toFile()); NameTagConfiguration first = standalone.load();
        assertFalse(standalone.usingTabSettings()); assertTrue(first.yaml.contains("animations.ServerName")); assertEquals("%luckperms-prefix%", first.property(alice(), "default", "tagprefix"));
        assertFalse(read(mineage(), "config.yml").contains("tab-compatibility"));
        assertFalse(read(mineage(), "config.yml").contains("placeholders")); assertTrue(read(mineage(), "animations.yml").getKeys(false).isEmpty());
        Path tab = tab(); write(tab, "config.yml", "broken: [\n");
        YamlConfiguration local = read(mineage(), "config.yml");
        for (String key : Arrays.asList("enabled", "use-tab-prefix-suffix", "respect-tab-visibility")) local.set("tab-compatibility." + key, false);
        write(mineage(), "config.yml", local.saveToString());
        ConfigurationFiles disabled = new ConfigurationFiles(mineage().toFile(), tab.toFile()); NameTagConfiguration overridden = disabled.load();
        assertTrue(overridden.yaml.contains("animations.ServerName")); assertFalse(disabled.usingTabSettings());
        for (String key : Arrays.asList("enabled", "use-tab-prefix-suffix", "respect-tab-visibility")) {
            assertFalse(overridden.bool("tab-compatibility." + key, true));
            assertFalse(read(mineage(), "config.yml").getBoolean("tab-compatibility." + key, true));
        }
    }

    @ParameterizedTest @ValueSource(strings = {"config.yml", "groups.yml", "users.yml", "animations.yml", "messages.yml"})
    void malformedSharedTabYamlIsRejectedBeforeGeneratingOrChangingLocalFiles(String filename) throws Exception {
        Path tab = tab(); write(tab, filename, "broken: [\n"); Map<String, byte[]> before = snapshot(tab);
        InvalidConfigurationException failure = assertThrows(InvalidConfigurationException.class, () -> new ConfigurationFiles(mineage().toFile(), tab.toFile()).load());
        assertTrue(failure.getMessage().contains("TAB/" + filename)); assertFalse(Files.exists(mineage())); unchanged(before, tab);
    }

    @Test void legacyRefreshAliasIsAcceptedAndTheTab6KeyWinsWithExpansionFlagsKeptSeparate() throws Exception {
        Path tab = tab(); YamlConfiguration yaml = read(tab, "config.yml");
        yaml.set("placeholderapi-refresh-intervals.default-refresh-interval", 1000); yaml.set("placeholderapi-refresh-intervals.%old%", 750);
        yaml.set("placeholder-refresh-intervals.default-refresh-interval", 200); yaml.set("placeholders.register-tab-expansion", true); write(tab, "config.yml", yaml.saveToString());
        YamlConfiguration old = legacy(); old.set("placeholders.register-tab-expansion", true); write(mineage(), "config.yml", old.saveToString());
        NameTagConfiguration loaded = new ConfigurationFiles(mineage().toFile(), tab.toFile()).load();
        assertEquals(200, loaded.yaml.getInt(NameTagConfiguration.REFRESH + ".default-refresh-interval")); assertEquals(750, loaded.yaml.getInt(NameTagConfiguration.REFRESH + ".%old%"));
        assertFalse(loaded.yaml.contains("placeholderapi-refresh-intervals")); assertFalse(loaded.yaml.contains("placeholders.register-tab-expansion"));
        assertFalse(loaded.yaml.contains("placeholderapi.register-expansion")); assertFalse(read(mineage(), "config.yml").contains("placeholderapi"));
        assertFalse(read(mineage(), "config.yml").contains("placeholders.register-tab-expansion"));
        assertTrue(read(tab, "config.yml").getBoolean("placeholders.register-tab-expansion"), "Retiring the local legacy key does not change TAB's own key");
    }

    @Test void oldTabRefreshAndConditionKeysContinueWorkingWithoutModernAliases() throws Exception {
        Path tab = tab(); write(tab, "config.yml", "placeholderapi-refresh-intervals: {default-refresh-interval: 250, '%badge%': -1}\nconditions:\n  old:\n    conditions: ['%player%=Alice']\n    'yes': Old true\n    'no': Old false\n");
        NameTagConfiguration loaded = new ConfigurationFiles(mineage().toFile(), tab.toFile()).load();
        assertEquals(250, loaded.yaml.getInt(NameTagConfiguration.REFRESH + ".default-refresh-interval"));
        assertEquals("Old true", new TextResolver(mock(MineageNameTag.class), loaded).resolve(alice(), alice(), "%condition:old%"));
    }

    @Test void inheritedTabRefreshControlsTheExternalPlaceholderCache() throws Exception {
        Path tab = tab(); YamlConfiguration shared = read(tab, "config.yml"); shared.set("placeholder-refresh-intervals.%badge%", -1); write(tab, "config.yml", shared.saveToString());
        NameTagConfiguration loaded = new ConfigurationFiles(mineage().toFile(), tab.toFile()).load();
        PluginManager plugins = mock(PluginManager.class); when(plugins.isPluginEnabled("PlaceholderAPI")).thenReturn(true); Player owner = alice();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class); MockedStatic<PlaceholderAPI> papi = mockStatic(PlaceholderAPI.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(plugins); papi.when(() -> PlaceholderAPI.setPlaceholders(owner, "%badge%")).thenReturn("First", "Second");
            TextResolver resolver = new TextResolver(mock(MineageNameTag.class), loaded);
            assertEquals("First", resolver.resolve(owner, owner, "%badge%")); assertEquals("First", resolver.resolve(owner, owner, "%badge%"));
            resolver.forget(owner.getUniqueId()); assertEquals("Second", resolver.resolve(owner, owner, "%badge%"));
            papi.verify(() -> PlaceholderAPI.setPlaceholders(owner, "%badge%"), times(2));
        }
    }

    @Test void runtimeTabInheritanceKeepsRenderingDefinitionsInTheirOwnFiles() throws Exception {
        Path tab = tab();
        YamlConfiguration shared = read(tab, "config.yml");
        shared.set(NameTagConfiguration.UNLIMITED + "enabled", false);
        shared.set(NameTagConfiguration.UNLIMITED + "dynamic-lines", Arrays.asList("badge", "nametag"));
        write(tab, "config.yml", shared.saveToString());
        YamlConfiguration groups = read(tab, "groups.yml");
        groups.set("_DEFAULT_.badge", "%animation:ServerName%");
        groups.set("_DEFAULT_.customtagname", "Custom TAB name");
        write(tab, "groups.yml", groups.saveToString());

        Map<String, byte[]> original = snapshot(tab);
        ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile());
        NameTagConfiguration loaded = files.load();
        assertTrue(files.usingTabSettings());
        assertTrue(loaded.yaml.getBoolean(NameTagConfiguration.UNLIMITED + "enabled"));
        assertTrue(loaded.dynamicLines.contains("nametag"));
        assertFalse(loaded.dynamicLines.contains("badge"));
        assertNotEquals("Custom TAB name", loaded.property(alice(), "default", "customtagname"));
        assertTrue(loaded.yaml.contains("animations.ServerName"));
        YamlConfiguration main = read(mineage(), "config.yml");
        for (String path : Arrays.asList("conditions", NameTagConfiguration.REFRESH, "placeholder-output-replacements", "placeholders", "scoreboard-teams.enabled"))
            assertFalse(main.contains(path), path);
        assertFalse(read(mineage(), "groups.yml").contains("_DEFAULT_.tagprefix"));
        assertTrue(read(mineage(), "animations.yml").getKeys(false).isEmpty());

        Map<String, byte[]> local = snapshot(mineage());
        files.load();
        unchanged(local, mineage());
        unchanged(original, tab);
    }

    @Test void tabGroupTakesPrecedenceAndPermissionGroupsRemainAvailableWithoutTab() throws Exception {
        MineageNameTag plugin = mock(MineageNameTag.class); TabBridge bridge = mock(TabBridge.class); Player player = alice();
        YamlConfiguration yaml = new YamlConfiguration(); yaml.set("assign-groups-by-permissions", true); yaml.set("primary-group-finding-list", Collections.singletonList("Helper"));
        when(plugin.configuration()).thenReturn(new NameTagConfiguration(yaml)); when(plugin.tab()).thenReturn(bridge); when(player.hasPermission("tab.group.Helper")).thenReturn(true);
        Hooks hooks = new Hooks(plugin); when(bridge.group(player)).thenReturn("TAB group"); assertEquals("TAB group", hooks.group(player));
        when(bridge.group(player)).thenReturn(null); assertEquals("Helper", hooks.group(player));
    }

    @Test void rendererUsesLocalPrefixAndBlankSuffixBeforeTabApiAndReturnsToApiWhenRemoved() throws Exception {
        YamlConfiguration local = new YamlConfiguration(); local.set("groups._DEFAULT_.tagprefix", "Local prefix "); local.set("groups._DEFAULT_.tagsuffix", "");
        NameTagConfiguration config = new NameTagConfiguration(ConfigurationFiles.defaults(), local);
        MineageNameTag plugin = mock(MineageNameTag.class); Hooks hooks = mock(Hooks.class); TabBridge bridge = mock(TabBridge.class); Player player = alice();
        when(plugin.hooks()).thenReturn(hooks); when(plugin.tab()).thenReturn(bridge); when(hooks.group(player)).thenReturn("VIP");
        when(bridge.prefixSuffix(player, true)).thenReturn("TAB API prefix "); when(bridge.prefixSuffix(player, false)).thenReturn(" TAB API suffix");
        NameTagEngine engine = new NameTagEngine(plugin, config); NameTagPlayer state = mock(NameTagPlayer.class);
        when(state.getPlayer()).thenReturn(player); Map<String, String> rendered = new HashMap<>();
        doAnswer(call -> { rendered.put(call.getArgument(1), call.getArgument(2)); return null; }).when(state).setProperty(any(), anyString(), anyString());
        when(state.getProperty(anyString())).thenAnswer(call -> { Property value = mock(Property.class); when(value.getCurrentRawValue()).thenReturn(rendered.get(call.getArgument(0))); return value; });
        java.lang.reflect.Method refresh = NameTagEngine.class.getDeclaredMethod("properties", NameTagPlayer.class); refresh.setAccessible(true); refresh.invoke(engine, state);
        assertEquals("Local prefix %player%", rendered.get("nametag")); verify(bridge, never()).prefixSuffix(player, true); verify(bridge, never()).prefixSuffix(player, false);
        local.set("groups._DEFAULT_.tagprefix", null); local.set("groups._DEFAULT_.tagsuffix", null); refresh.invoke(engine, state);
        assertEquals("TAB API prefix %player% TAB API suffix", rendered.get("nametag")); verify(bridge).prefixSuffix(player, true); verify(bridge).prefixSuffix(player, false);
    }

    @Test void sharedFallbackCannotRecreateDeletedLocalRendererLines() throws Exception {
        Path tab = tab(); ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); files.load();
        String renderer = "scoreboard-teams.Unlimited-Name-Tag-Mode.";
        YamlConfiguration local = read(mineage(), "config.yml"); local.set(renderer + "static-lines", Collections.emptyMap());
        local.set(renderer + "dynamic-lines", Collections.singletonList("nametag")); write(mineage(), "config.yml", local.saveToString());
        NameTagConfiguration loaded = files.load(); assertTrue(loaded.staticLines.isEmpty()); assertEquals(Collections.singletonList("nametag"), loaded.dynamicLines);
        assertTrue(new ConfigurationFiles(mineage().toFile()).load().staticLines.isEmpty());
    }

    @Test void preexistingCustomValuesRemainOverridesEvenWhenTheyCurrentlyEqualTabValues() throws Exception {
        Path tab = tab(); YamlConfiguration shared = read(tab, "config.yml"); shared.set("placeholders.date-format", "yyyy/MM/dd"); write(tab, "config.yml", shared.saveToString());
        write(tab, "animations.yml", "custom: {change-interval: 100, texts: ['Custom frame']}\n");
        YamlConfiguration old = legacy(); old.set("placeholders.date-format", "yyyy/MM/dd");
        old.set("animations.custom.change-interval", 100); old.set("animations.custom.texts", Collections.singletonList("Custom frame")); write(mineage(), "config.yml", old.saveToString());
        ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); files.load();
        assertEquals("yyyy/MM/dd", read(mineage(), "config.yml").getString("placeholders.date-format")); assertTrue(read(mineage(), "animations.yml").contains("custom"));
        shared.set("placeholders.date-format", "dd-MM-yyyy"); write(tab, "config.yml", shared.saveToString()); write(tab, "animations.yml", "{}\n");
        NameTagConfiguration loaded = files.load(); assertEquals("yyyy/MM/dd", loaded.text("placeholders.date-format", "")); assertEquals(Collections.singletonList("Custom frame"), loaded.yaml.getStringList("animations.custom.texts"));
    }

    @Test void sharedLocalMessagesControlBothStatesAndTabViewMessagesFillOnlyMissingValues() throws Exception {
        Path tab = tab(); YamlConfiguration messages = read(tab, "messages.yml"); messages.set("nametag.view-shown", "Shared shown"); messages.set("nametag.view-hidden", "Shared hidden");
        write(tab, "messages.yml", messages.saveToString()); ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); NameTagConfiguration first = files.load();
        assertEquals("&8[&3NameTag&8] &aEnabled", first.text("messages.nametag-toggle-on", ""));
        assertEquals("&8[&3NameTag&8] &cDisabled", first.text("messages.nametag-toggle-off", ""));
        YamlConfiguration local = read(mineage(), "config.yml"); assertFalse(local.contains("messages.nametags-shown")); assertFalse(local.contains("messages.nametags-hidden"));
        local.set("messages.Nametag-Enable", "Local enabled"); local.set("messages.Nametag-Disable", null); write(mineage(), "config.yml", local.saveToString());
        messages.set("nametag.view-shown", "Changed shown"); messages.set("nametag.view-hidden", "Changed hidden"); write(tab, "messages.yml", messages.saveToString());
        Map<String, byte[]> original = snapshot(tab); NameTagConfiguration loaded = files.load();
        assertEquals("Local enabled", loaded.text("messages.nametag-toggle-on", "")); assertEquals("Changed hidden", loaded.text("messages.nametag-toggle-off", ""));
        local = read(mineage(), "config.yml"); local.set("messages.Nametag-Enable", null); write(mineage(), "config.yml", local.saveToString());
        loaded = files.load(); assertEquals("Changed shown", loaded.text("messages.nametag-toggle-on", ""));
        assertEquals("Changed hidden", loaded.text("messages.nametag-toggle-off", "")); unchanged(original, tab);
    }

    @Test void oldTabMessageKeysAreAcceptedAndCustomViewOverridesSurviveFileMigration() throws Exception {
        Path tab = tab(); write(tab, "messages.yml", "nametags-shown: 'Legacy shown'\nnametags-hidden: 'Legacy hidden'\n");
        YamlConfiguration old = legacy(); old.set("messages.nametags-hidden", "Mineage hidden"); write(mineage(), "config.yml", old.saveToString());
        ConfigurationFiles files = new ConfigurationFiles(mineage().toFile(), tab.toFile()); NameTagConfiguration loaded = files.load();
        assertEquals("Legacy shown", loaded.text("messages.nametag-toggle-on", "")); assertEquals("Mineage hidden", loaded.text("messages.nametag-toggle-off", ""));
        assertFalse(read(mineage(), "config.yml").contains("messages.nametag-toggle-on")); assertEquals("Mineage hidden", read(mineage(), "config.yml").getString("messages.nametag-toggle-off"));
        for (String oldKey : Arrays.asList("nametag-preview-on", "nametag-preview-of", "nametag-preview-off", "nametags-shown", "nametags-hidden"))
            assertFalse(read(mineage(), "config.yml").contains("messages." + oldKey));
    }
}
