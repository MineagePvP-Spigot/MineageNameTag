package me.mineage.nametag.config;

import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ConfigurationFilesTest {
    private static final List<String> FILES = Arrays.asList("config.yml", "groups.yml", "users.yml", "animations.yml", "messages.yml");
    private static final List<String> RETIRED_MESSAGES = Arrays.asList("nametag-preview-on", "nametag-preview-of", "nametag-preview-off", "nametags-shown", "nametags-hidden");
    @TempDir Path folder;
    private void write(String name, String text) throws IOException { Files.write(folder.resolve(name), text.getBytes(StandardCharsets.UTF_8)); }
    private YamlConfiguration yaml(String name) throws Exception { return ConfigurationFiles.parse(new String(Files.readAllBytes(folder.resolve(name)), StandardCharsets.UTF_8), name); }
    private String resource(String name) throws IOException {
        try (InputStream input = getClass().getResourceAsStream("/" + name)) {
            assertNotNull(input); ByteArrayOutputStream output = new ByteArrayOutputStream(); byte[] buffer = new byte[4096]; int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count); return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
    private String legacy() throws IOException { return resource("mineagenametag-1.0.3-config.yml"); }
    private void oldFiveFiles() throws IOException { for (String name : FILES) write(name, resource("mineagenametag-1.0.5-files/" + name)); }
    private Player alice() {
        Player player = mock(Player.class); World world = mock(World.class);
        when(player.getName()).thenReturn("Alice"); when(player.getUniqueId()).thenReturn(UUID.fromString("8a969bc8-6cbe-490d-86a0-0b9266a6c311"));
        when(player.getWorld()).thenReturn(world); when(world.getName()).thenReturn("nether"); return player;
    }
    private Map<String, byte[]> snapshot() throws IOException {
        Map<String, byte[]> result = new LinkedHashMap<>(); for (String name : FILES) if (Files.exists(folder.resolve(name))) result.put(name, Files.readAllBytes(folder.resolve(name)));
        if (Files.isRegularFile(folder.resolve(ConfigurationFiles.LAYOUT_MARKER))) result.put(ConfigurationFiles.LAYOUT_MARKER, Files.readAllBytes(folder.resolve(ConfigurationFiles.LAYOUT_MARKER)));
        return result;
    }
    private void unchanged(Map<String, byte[]> expected, Path directory) throws IOException {
        for (Map.Entry<String, byte[]> entry : expected.entrySet()) assertArrayEquals(entry.getValue(), Files.readAllBytes(directory.resolve(entry.getKey())), entry.getKey());
    }
    private void onlyConfig() throws IOException {
        assertTrue(Files.isRegularFile(folder.resolve("config.yml")));
        assertTrue(Files.isRegularFile(folder.resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertEquals(0, Files.size(folder.resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertFalse(YamlConfiguration.loadConfiguration(folder.resolve("config.yml").toFile()).contains("config-version"));
        for (String name : FILES) if (!name.equals("config.yml")) assertFalse(Files.exists(folder.resolve(name)), name);
    }

    @Test void freshInstallGeneratesOnlyConfigAndRetainsStandaloneFallbackBehavior() throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); NameTagConfiguration loaded = files.load(); onlyConfig();
        assertNull(files.lastBackup()); assertFalse(Files.exists(folder.resolve("backups")));
        String generated = new String(Files.readAllBytes(folder.resolve("config.yml")), StandardCharsets.UTF_8);
        assertEquals(resource("config.yml"), generated);
        assertTrue(Arrays.asList(generated.split("\\R")).contains("    Line-Height: 0.0"));
        for (String name : FILES) if (!name.equals("config.yml")) assertNull(getClass().getResourceAsStream("/" + name), name);
        assertFalse(yaml("config.yml").contains("groups")); assertFalse(yaml("config.yml").contains("animations"));
        assertFalse(yaml("config.yml").contains("tab-compatibility"));
        assertFalse(loaded.yaml.contains("config-version"));
        assertFalse(yaml("config.yml").contains(NameTagConfiguration.UNLIMITED + "always-visible"));
        assertFalse(loaded.yaml.contains(NameTagConfiguration.UNLIMITED + "always-visible"));
        for (String key : Arrays.asList("enabled", "use-tab-prefix-suffix", "respect-tab-visibility"))
            assertTrue(loaded.bool("tab-compatibility." + key, false), "Effective compatibility default: " + key);
        assertFalse(yaml("config.yml").contains(NameTagConfiguration.UNLIMITED + "disable-condition"));
        assertFalse(loaded.yaml.contains(NameTagConfiguration.UNLIMITED + "disable-condition"));
        assertEquals("", loaded.text(NameTagConfiguration.UNLIMITED + "disable-condition", ""));
        assertEquals(new HashSet<>(Arrays.asList("NoPermissions", "IncorrectUsage", "Nametag-Enable", "Nametag-Disable", "Reload")),
            yaml("config.yml").getConfigurationSection("messages").getKeys(false));
        assertFalse(yaml("config.yml").contains("placeholderapi"));
        assertFalse(loaded.yaml.contains("placeholderapi"));
        assertFalse(loaded.yaml.contains("placeholders.register-tab-expansion"));
        assertEquals("%luckperms-prefix%", loaded.property(alice(), "default", "tagprefix"));
        assertEquals("%health%&c❤", loaded.property(alice(), "default", "belowname"));
        assertEquals(0.0, loaded.dynamicLineOffset);
        assertTrue(loaded.staticLines.isEmpty());
        YamlConfiguration previous = ConfigurationFiles.parse(legacy(), "legacy"); SharedTabSettings.normalize(previous); previous.set("config-version", null);
        previous.set(NameTagConfiguration.UNLIMITED + "disable-condition", null);
        previous.set(NameTagConfiguration.UNLIMITED + "static-lines", null);
        previous.set(NameTagConfiguration.UNLIMITED + "line-height", 0.0);
        previous.set("groups._DEFAULT_.belowname", "%health%&c❤");
        previous.set("messages.nametag-toggle-on", "&8[&3NameTag&8] &aEnabled");
        previous.set("messages.nametag-toggle-off", "&8[&3NameTag&8] &cDisabled");
        previous.set("messages.Reload", "&8[&3Mineage&6NameTag&8] &fConfig Reloaded");
        previous.set("messages.NoPermissions", "&cInsufficient Permission");
        previous.set("messages.IncorrectUsage", "&cUSAGE: %usage%");
        assertEquals(ConfigurationFiles.values(previous), ConfigurationFiles.values(loaded.yaml), "Standalone defaults retain shared behavior and use the new renderer settings");
        for (String message : RETIRED_MESSAGES) assertFalse(loaded.yaml.contains("messages." + message));
        Map<String, byte[]> before = snapshot(); files.load(); assertNull(files.lastBackup()); unchanged(before, folder); onlyConfig();
    }

    @Test void preservesActual103EmbeddedCustomFormatsMessagesAndAnimationsWithoutCompanionFiles() throws Exception {
        YamlConfiguration old = ConfigurationFiles.parse(legacy(), "legacy");
        old.set("groups.VIP.abovename", Arrays.asList("First line", "Second line")); old.set("groups.per-world.world;nether.VIP.belowname", "Scoped group");
        old.set("users." + alice().getUniqueId() + ".myCustomLine", "UUID line"); old.set("users.per-world.nether.Alice.abovename", "Scoped username");
        old.set("messages.nametags-shown", "Custom message"); old.set("animations.ServerName.texts", Arrays.asList("%condition:nick%", "Second frame"));
        for (String key : Arrays.asList("enabled", "use-tab-prefix-suffix", "respect-tab-visibility")) old.set("tab-compatibility." + key, false);
        String original = old.saveToString(); write("config.yml", original); ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); NameTagConfiguration loaded = files.load();
        assertNotNull(files.lastBackup()); assertEquals(original, new String(Files.readAllBytes(files.lastBackup().resolve("config.yml")), StandardCharsets.UTF_8)); onlyConfig();
        assertEquals(Arrays.asList("First line", "Second line"), yaml("config.yml").getStringList("groups.VIP.abovename"));
        assertEquals("Scoped username", loaded.property(alice(), "VIP", "abovename")); assertEquals("Scoped group", loaded.property(alice(), "VIP", "belowname"));
        assertEquals("UUID line", loaded.property(alice(), "VIP", "myCustomLine")); assertEquals("Custom message", loaded.text("messages.nametag-toggle-on", ""));
        assertEquals(Arrays.asList("%condition:nick%", "Second frame"), yaml("config.yml").getStringList("animations.ServerName.texts"));
        assertFalse(loaded.yaml.contains("placeholderapi.register-expansion"));
        assertFalse(yaml("config.yml").contains("placeholders.register-tab-expansion"));
        assertFalse(yaml("config.yml").contains("placeholderapi"), "The retired expansion setting is removed during legacy migration");
        for (String key : Arrays.asList("enabled", "use-tab-prefix-suffix", "respect-tab-visibility")) {
            assertFalse(loaded.bool("tab-compatibility." + key, true), "Historical override is respected: " + key);
            assertFalse(yaml("config.yml").getBoolean("tab-compatibility." + key, true));
        }
        Map<String, byte[]> migrated = snapshot(); files.load(); assertNull(files.lastBackup()); unchanged(migrated, folder); onlyConfig();
    }

    @Test void migratesTheActual105FiveFileSetAndRetiresOriginalsOnlyAfterSavingTheirBackup() throws Exception {
        oldFiveFiles(); Map<String, byte[]> before = snapshot(); ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); NameTagConfiguration loaded = files.load();
        assertNotNull(files.lastBackup()); unchanged(before, files.lastBackup()); onlyConfig();
        assertEquals("%player%", yaml("config.yml").getString("groups._DEFAULT_.customtagname")); assertFalse(yaml("config.yml").contains("config-version"));
        assertFalse(yaml("config.yml").contains("messages.nametags-shown")); assertFalse(yaml("config.yml").contains("messages.nametags-hidden"));
        assertFalse(loaded.yaml.contains("placeholderapi.register-expansion"));
        assertFalse(yaml("config.yml").contains("placeholderapi"), "The retired current expansion setting and empty parent are removed");
        Map<String, byte[]> migrated = snapshot(); files.load(); assertNull(files.lastBackup()); unchanged(migrated, folder); onlyConfig();
    }

    @Test void oldStandaloneValuesIncludingBlanksWinAndEmbeddedMissingValuesSurvive() throws Exception {
        YamlConfiguration old = ConfigurationFiles.parse(legacy(), "legacy"); old.set("groups.VIP.tagprefix", "Old prefix"); old.set("groups.VIP.belowname", "Old lower line");
        old.set("users.Alice.abovename", "Old user line"); old.set("users.Alice.belowname", "Old user lower line"); write("config.yml", old.saveToString());
        write("groups.yml", "VIP: {tagprefix: '', abovename: 'New group line'}\n"); write("users.yml", "Alice: {abovename: 'New user line'}\n");
        write("animations.yml", "ServerName: {change-interval: 900, texts: ['New frame']}\n"); write("messages.yml", "nametags-shown: 'New shown message'\n");
        Map<String, byte[]> before = snapshot(); ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); NameTagConfiguration loaded = files.load(); unchanged(before, files.lastBackup()); onlyConfig();
        assertEquals("", yaml("config.yml").getString("groups.VIP.tagprefix")); assertEquals("Old lower line", yaml("config.yml").getString("groups.VIP.belowname"));
        assertEquals("New user line", loaded.property(alice(), "VIP", "abovename")); assertEquals("Old user lower line", loaded.property(alice(), "VIP", "belowname"));
        assertEquals(900, yaml("config.yml").getInt("animations.ServerName.change-interval")); assertEquals(Collections.singletonList("New frame"), yaml("config.yml").getStringList("animations.ServerName.texts"));
        assertEquals("New shown message", loaded.text("messages.nametag-toggle-on", ""));
    }

    @Test void modernMainConfigWinsIfAnOldFileIsReintroducedAndMissingValuesStillMigrate() throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); files.load(); YamlConfiguration main = yaml("config.yml");
        main.set("groups.VIP.abovename", "Main line"); write("config.yml", main.saveToString()); write("groups.yml", "VIP: {abovename: 'Old file line', belowname: 'Missing line'}\n");
        Map<String, byte[]> before = snapshot(); NameTagConfiguration loaded = files.load(); unchanged(before, files.lastBackup()); onlyConfig();
        assertEquals("Main line", loaded.property(alice(), "VIP", "abovename")); assertEquals("Missing line", loaded.property(alice(), "VIP", "belowname"));
    }

    @Test void reloadUsesMainFileEditsAndDoesNotResurrectDeletedCustomValues() throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); files.load(); YamlConfiguration main = yaml("config.yml");
        main.set("groups.VIP.abovename", "VIP line"); main.set("users.Alice.belowname", "Player line"); main.set("animations.badge.texts", Arrays.asList("One", "Two"));
        main.set("messages.Nametag-Enable", "New shared message"); write("config.yml", main.saveToString()); NameTagConfiguration changed = files.load();
        assertEquals("VIP line", changed.property(alice(), "VIP", "abovename")); assertEquals("Player line", changed.property(alice(), "VIP", "belowname"));
        assertEquals(Arrays.asList("One", "Two"), changed.yaml.getStringList("animations.badge.texts")); assertEquals("New shared message", changed.text("messages.nametag-toggle-on", ""));
        assertFalse(changed.yaml.contains("placeholderapi.register-expansion"));
        main.set("groups", Collections.emptyMap()); main.set("users", Collections.emptyMap()); main.set("animations.badge", null); write("config.yml", main.saveToString());
        Map<String, byte[]> before = snapshot(); NameTagConfiguration removed = files.load(); assertEquals("", removed.property(alice(), "VIP", "abovename")); assertEquals("%health%&c❤", removed.property(alice(), "VIP", "belowname"));
        assertFalse(removed.yaml.contains("animations.badge")); assertEquals("%player%", removed.property(alice(), "VIP", "customtagname"));
        unchanged(before, folder); assertNull(files.lastBackup()); onlyConfig();
    }

    static Stream<Arguments> legacyMessages() {
        return Stream.of(Arguments.of("nametag-preview-on", "nametag-toggle-on"), Arguments.of("nametag-preview-of", "nametag-toggle-off"),
                Arguments.of("nametag-preview-off", "nametag-toggle-off"), Arguments.of("nametags-shown", "nametag-toggle-on"),
                Arguments.of("nametags-hidden", "nametag-toggle-off"));
    }

    @ParameterizedTest @MethodSource("legacyMessages")
    void renamesEveryLegacyMessageWithAnExactBackupAndIdempotentReload(String oldKey, String canonical) throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); files.load();
        YamlConfiguration main = yaml("config.yml"); main.set("messages", null); main.set("messages." + oldKey, "Custom " + oldKey);
        write("config.yml", main.saveToString()); Map<String, byte[]> original = snapshot(); NameTagConfiguration loaded = files.load();
        assertNotNull(files.lastBackup()); unchanged(original, files.lastBackup());
        assertEquals("Custom " + oldKey, loaded.text("messages." + canonical, ""));
        assertEquals("Custom " + oldKey, yaml("config.yml").getString("messages." + canonical));
        for (String retired : RETIRED_MESSAGES) {
            assertFalse(yaml("config.yml").contains("messages." + retired));
            assertFalse(loaded.yaml.contains("messages." + retired));
        }
        Map<String, byte[]> migrated = snapshot(); files.load(); assertNull(files.lastBackup()); unchanged(migrated, folder); onlyConfig();
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void explicitCanonicalMessagesWinIncludingBlanksAndConflictingAliasesAreBackedUpAndRetired(boolean blank) throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); files.load(); YamlConfiguration main = yaml("config.yml");
        String on = blank ? "" : "Canonical on", off = blank ? "" : "Canonical off";
        main.set("messages", null);
        main.set("messages.nametag-toggle-on", on); main.set("messages.nametag-toggle-off", off);
        for (String retired : RETIRED_MESSAGES) main.set("messages." + retired, "Conflicting " + retired);
        main.set("messages.unrelated", "Keep this message"); write("config.yml", main.saveToString());
        Map<String, byte[]> original = snapshot(); NameTagConfiguration loaded = files.load();
        assertNotNull(files.lastBackup()); unchanged(original, files.lastBackup());
        assertEquals(on, loaded.text("messages.nametag-toggle-on", "fallback")); assertEquals(off, loaded.text("messages.nametag-toggle-off", "fallback"));
        assertEquals("Keep this message", loaded.text("messages.unrelated", ""));
        for (String retired : RETIRED_MESSAGES) assertFalse(yaml("config.yml").contains("messages." + retired));
        Map<String, byte[]> migrated = snapshot(); files.load(); assertNull(files.lastBackup()); unchanged(migrated, folder);
        main = yaml("config.yml"); main.set("messages.nametag-toggle-on", "Reloaded on"); main.set("messages.nametag-toggle-off", "Reloaded off");
        write("config.yml", main.saveToString()); loaded = files.load();
        assertEquals("Reloaded on", loaded.text("messages.nametag-toggle-on", "")); assertEquals("Reloaded off", loaded.text("messages.nametag-toggle-off", ""));
        assertNull(files.lastBackup()); onlyConfig();
    }

    @Test void oldCustomPreviewMessagesWinOverRecognizableStockToggleAliases() throws Exception {
        YamlConfiguration old = ConfigurationFiles.parse(legacy(), "legacy");
        old.set("messages.nametag-preview-on", "Custom preview enabled"); old.set("messages.nametag-preview-off", "Custom preview disabled");
        old.set("messages.nametags-shown", "Conflicting custom view enabled"); old.set("messages.nametags-hidden", "Conflicting custom view disabled");
        write("config.yml", old.saveToString()); Map<String, byte[]> original = snapshot();
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); NameTagConfiguration loaded = files.load();
        assertNotNull(files.lastBackup()); unchanged(original, files.lastBackup());
        assertEquals("Custom preview enabled", loaded.text("messages.nametag-toggle-on", ""));
        assertEquals("Custom preview disabled", loaded.text("messages.nametag-toggle-off", ""));
        for (String retired : RETIRED_MESSAGES) assertFalse(yaml("config.yml").contains("messages." + retired));
        Map<String, byte[]> migrated = snapshot(); files.load(); assertNull(files.lastBackup()); unchanged(migrated, folder); onlyConfig();
    }

    static Stream<Arguments> retiredExpansionFlags() {
        return Stream.of(Arguments.of("placeholderapi.register-expansion", false), Arguments.of("placeholderapi.register-expansion", true),
                Arguments.of("placeholders.register-tab-expansion", false), Arguments.of("placeholders.register-tab-expansion", true));
    }

    @ParameterizedTest @MethodSource("retiredExpansionFlags")
    void retiresEitherExpansionFlagRegardlessOfItsValueWithBackupAndPreservesUnrelatedKeys(String flag, boolean value) throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); files.load();
        YamlConfiguration main = yaml("config.yml"); main.set(flag, value); write("config.yml", main.saveToString());
        Map<String, byte[]> original = snapshot(); NameTagConfiguration loaded = files.load();
        assertNotNull(files.lastBackup()); unchanged(original, files.lastBackup());
        String parent = flag.substring(0, flag.indexOf('.'));
        assertFalse(yaml("config.yml").contains(parent), "Empty parent is removed with the retired flag");
        assertFalse(loaded.yaml.contains("placeholderapi.register-expansion"));
        assertFalse(loaded.yaml.contains("placeholders.register-tab-expansion"));
        Map<String, byte[]> migrated = snapshot(); files.load(); assertNull(files.lastBackup()); unchanged(migrated, folder);

        main = yaml("config.yml"); main.set(flag, value); main.set(parent + ".unrelated", "keep this setting");
        write("config.yml", main.saveToString()); original = snapshot(); loaded = files.load();
        assertNotNull(files.lastBackup()); unchanged(original, files.lastBackup());
        assertFalse(yaml("config.yml").contains(flag)); assertFalse(loaded.yaml.contains(flag));
        assertEquals("keep this setting", yaml("config.yml").getString(parent + ".unrelated"));
        assertEquals("keep this setting", loaded.text(parent + ".unrelated", ""));
        migrated = snapshot(); files.load(); assertNull(files.lastBackup()); unchanged(migrated, folder); onlyConfig();
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void retiresAlwaysVisibleWithExactBackupWithoutChangingOtherRendererSettings(boolean oldValue) throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); files.load();
        YamlConfiguration main = yaml("config.yml");
        String path = NameTagConfiguration.UNLIMITED + "always-visible";
        main.set(path, oldValue);
        String renderer = "scoreboard-teams.Unlimited-Name-Tag-Mode.";
        main.set(renderer + "Disable-On-Boats", false);
        main.set(renderer + "dynamic-lines", Arrays.asList("badge", "nametag"));
        main.set("groups.VIP.badge", "Custom line");
        write("config.yml", "# Former always-visible option\n" + main.saveToString());
        Map<String, byte[]> original = snapshot(); NameTagConfiguration loaded = files.load();
        assertNotNull(files.lastBackup()); unchanged(original, files.lastBackup());
        assertFalse(yaml("config.yml").contains(path)); assertFalse(loaded.yaml.contains(path));
        assertFalse(new String(Files.readAllBytes(folder.resolve("config.yml")), StandardCharsets.UTF_8).contains("always-visible"));
        assertFalse(loaded.bool(NameTagConfiguration.UNLIMITED + "disable-on-boats", true));
        assertEquals(Arrays.asList("badge", "nametag"), yaml("config.yml").getStringList(renderer + "dynamic-lines"));
        assertEquals("Custom line", loaded.property(alice(), "VIP", "badge"));
        Map<String, byte[]> migrated = snapshot(); files.load(); assertNull(files.lastBackup()); unchanged(migrated, folder); onlyConfig();
    }

    @Test void invalidLegacyHeightCannotPartiallyMigrateOrDeleteAnyOriginalFile() throws Exception {
        oldFiveFiles(); YamlConfiguration main = yaml("config.yml"); main.set(NameTagConfiguration.UNLIMITED + "static-lines.myCustomLine", "NaN"); write("config.yml", main.saveToString());
        Map<String, byte[]> before = snapshot(); ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); assertThrows(IllegalArgumentException.class, files::load);
        unchanged(before, folder); assertFalse(Files.exists(folder.resolve("backups")));
    }

    @Test void removesAnExistingBlankExtraConditionWithAnExactBackupAndOnlyOnce() throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); files.load();
        YamlConfiguration main = yaml("config.yml"); main.set(NameTagConfiguration.UNLIMITED + "disable-condition", "");
        write("config.yml", main.saveToString()); Map<String, byte[]> before = snapshot();
        NameTagConfiguration loaded = files.load();
        assertNotNull(files.lastBackup()); unchanged(before, files.lastBackup());
        assertFalse(yaml("config.yml").contains(NameTagConfiguration.UNLIMITED + "disable-condition"));
        assertFalse(loaded.yaml.contains(NameTagConfiguration.UNLIMITED + "disable-condition"));
        assertEquals("", loaded.text(NameTagConfiguration.UNLIMITED + "disable-condition", ""));
        Map<String, byte[]> cleaned = snapshot(); files.load();
        assertNull(files.lastBackup()); unchanged(cleaned, folder); onlyConfig();
    }

    @Test void missingWholeRendererSectionDoesNotResurrectTheHistoricalExtraCondition() throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); files.load();
        YamlConfiguration main = yaml("config.yml"); main.set(NameTagConfiguration.TEAMS + "unlimited-nametag-mode", null);
        write("config.yml", main.saveToString()); Map<String, byte[]> before = snapshot();
        NameTagConfiguration loaded = files.load();
        assertFalse(yaml("config.yml").contains(NameTagConfiguration.TEAMS + "unlimited-nametag-mode"));
        assertFalse(loaded.yaml.contains(NameTagConfiguration.UNLIMITED + "disable-condition"));
        assertEquals("", loaded.text(NameTagConfiguration.UNLIMITED + "disable-condition", ""));
        assertFalse(loaded.dynamicLines.isEmpty(), "The remaining renderer fallback still works");
        assertTrue(loaded.bool(NameTagConfiguration.UNLIMITED + "enabled", false));
        assertNull(files.lastBackup()); unchanged(before, folder); files.load();
        assertNull(files.lastBackup()); unchanged(before, folder); onlyConfig();
    }

    @ParameterizedTest @ValueSource(strings = {"config.yml", "groups.yml", "users.yml", "animations.yml", "messages.yml"})
    void malformedLegacyYamlNamesTheFileAndLeavesTheWholeOriginalSetUntouched(String filename) throws Exception {
        oldFiveFiles(); write(filename, "broken: [\n"); Map<String, byte[]> before = snapshot(); ConfigurationFiles files = new ConfigurationFiles(folder.toFile());
        InvalidConfigurationException failure = assertThrows(InvalidConfigurationException.class, files::load); assertTrue(failure.getMessage().contains(filename));
        unchanged(before, folder); assertFalse(Files.exists(folder.resolve("backups"))); assertNull(files.lastBackup());
    }

    @ParameterizedTest @ValueSource(strings = {"groups", "users", "animations", "messages"})
    void invalidEmbeddedSectionIsRejectedWithoutChanges(String section) throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); files.load(); YamlConfiguration main = yaml("config.yml"); main.set(section, "invalid"); write("config.yml", main.saveToString());
        Map<String, byte[]> before = snapshot(); InvalidConfigurationException failure = assertThrows(InvalidConfigurationException.class, files::load);
        assertTrue(failure.getMessage().contains(section)); unchanged(before, folder); assertFalse(Files.exists(folder.resolve("backups"))); onlyConfig();
    }

    @Test void aLegacyPathThatIsNotAFileCannotTriggerMigration() throws Exception {
        write("config.yml", resource("mineagenametag-1.0.5-files/config.yml")); Files.createDirectory(folder.resolve("groups.yml"));
        byte[] before = Files.readAllBytes(folder.resolve("config.yml")); IOException failure = assertThrows(IOException.class, () -> new ConfigurationFiles(folder.toFile()).load());
        assertTrue(failure.getMessage().contains("groups.yml")); assertArrayEquals(before, Files.readAllBytes(folder.resolve("config.yml"))); assertTrue(Files.isDirectory(folder.resolve("groups.yml"))); assertFalse(Files.exists(folder.resolve("backups")));
    }

    @Test void invalidInternalMarkerIsRejectedBeforeChangingTheConfigOrCreatingBackups() throws Exception {
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile()); files.load();
        Path marker = folder.resolve(ConfigurationFiles.LAYOUT_MARKER); Files.delete(marker); Files.createDirectory(marker);
        byte[] original = Files.readAllBytes(folder.resolve("config.yml"));
        IOException failure = assertThrows(IOException.class, files::load);
        assertTrue(failure.getMessage().contains(ConfigurationFiles.LAYOUT_MARKER));
        assertArrayEquals(original, Files.readAllBytes(folder.resolve("config.yml")));
        assertTrue(Files.isDirectory(marker)); assertFalse(Files.exists(folder.resolve("backups"))); assertNull(files.lastBackup());
    }
}
