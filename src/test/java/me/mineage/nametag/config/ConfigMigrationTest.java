package me.mineage.nametag.config;

import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ConfigMigrationTest {
    @TempDir Path folder;
    private YamlConfiguration defaults() throws Exception {
        return ConfigurationFiles.defaults();
    }
    @Test void completeUnlimitedConfigAndNoUnrelatedFeatures() throws Exception {
        YamlConfiguration config = defaults(); new NameTagConfiguration(config);
        for (String key : Arrays.asList("enabled", "disable-on-boats", "dynamic-lines", "line-height")) assertTrue(config.contains(NameTagConfiguration.UNLIMITED + key), key);
        assertFalse(config.contains(NameTagConfiguration.UNLIMITED + "always-visible"));
        assertFalse(config.contains(NameTagConfiguration.UNLIMITED + "disable-condition"));
        assertEquals("", new NameTagConfiguration(config).text(NameTagConfiguration.UNLIMITED + "disable-condition", ""));
        for (String key : Arrays.asList("enable-collision", "invisible-nametags", "anti-override", "can-see-friendly-invisibles", "disable-condition")) assertTrue(config.contains(NameTagConfiguration.TEAMS + key));
        for (String key : Arrays.asList("bossbar", "header-footer", "scoreboard", "tablist-name-formatting", "sorting-types", "playerlist-objective", "belowname-objective", "mysql")) assertFalse(config.contains(key), key);
    }
    @Test void preservesUsernameUuidAndScopedGroupPrecedence() throws Exception {
        YamlConfiguration config = defaults();
        Player player = mock(Player.class); World world = mock(World.class); UUID id = UUID.randomUUID();
        when(player.getName()).thenReturn("Alice"); when(player.getUniqueId()).thenReturn(id); when(player.getWorld()).thenReturn(world); when(world.getName()).thenReturn("nether");
        config.set("groups.per-world.world;nether.VIP.badge", "world group"); config.set("groups.VIP.badge", "group");
        NameTagConfiguration settings = new NameTagConfiguration(config); assertEquals("world group", settings.property(player, "VIP", "badge"));
        config.set("users." + id + ".badge", "UUID"); assertEquals("UUID", settings.property(player, "VIP", "badge"));
        config.set("users.alice.badge", "username"); assertEquals("username", settings.property(player, "VIP", "badge"));
    }
    @Test void rejectsInvalidStaticHeightBeforeMigratingLocalFilesAndBacksUpValidMigration() throws Exception {
        Path config = folder.resolve("config.yml"), groups = folder.resolve("groups.yml");
        YamlConfiguration yaml = new YamlConfiguration();
        String height = NameTagConfiguration.UNLIMITED + "static-lines.health";
        yaml.set(height, "NaN");
        yaml.save(config.toFile());
        byte[] invalid = Files.readAllBytes(config);
        byte[] legacy = "_DEFAULT_: {belowname: 'Custom line'}\n".getBytes(StandardCharsets.UTF_8);
        Files.write(groups, legacy);

        ConfigurationFiles files = new ConfigurationFiles(folder.toFile());
        assertThrows(IllegalArgumentException.class, files::load);
        assertArrayEquals(invalid, Files.readAllBytes(config));
        assertArrayEquals(legacy, Files.readAllBytes(groups));
        assertFalse(Files.exists(folder.resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertNull(files.lastBackup());

        yaml.set(height, 0.7);
        yaml.save(config.toFile());
        byte[] valid = Files.readAllBytes(config);
        NameTagConfiguration loaded = files.load();
        Path backup = files.lastBackup();
        assertNotNull(backup);
        assertArrayEquals(valid, Files.readAllBytes(backup.resolve("config.yml")));
        assertArrayEquals(legacy, Files.readAllBytes(backup.resolve("groups.yml")));
        assertEquals(0.7, loaded.yaml.getDouble(height));
        assertEquals("Custom line", YamlConfiguration.loadConfiguration(config.toFile()).getString("groups._DEFAULT_.belowname"));
        assertFalse(Files.exists(groups));
        assertTrue(Files.isRegularFile(folder.resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertEquals("Custom line", files.load().yaml.getString("groups._DEFAULT_.belowname"));
    }
}
