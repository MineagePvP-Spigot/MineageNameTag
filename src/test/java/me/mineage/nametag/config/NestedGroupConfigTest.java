package me.mineage.nametag.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import me.mineage.nametag.MineageNameTag;
import me.mineage.nametag.text.TextResolver;
import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NestedGroupConfigTest {
    @TempDir Path root;

    @Test void arbitraryRanksMatchByPrimaryGroupAndFallBackPerProperty() throws Exception {
        ConfigurationFiles files = install("scoreboard-teams:\n"
                + "  Anti-Override: false\n"
                + "  Unlimited-Name-Tag-Mode:\n"
                + "    Enabled: false\n"
                + "    Disable-On-Boats: false\n"
                + "    dynamic-lines: [abovename, nametag, belowname]\n"
                + "    Groups:\n"
                + "      Default: {belowname: 'default health', abovename: default badge}\n"
                + "      Overseer: {belowname: 'overseer health'}\n"
                + "      NewlyCreatedRank: {belowname: 'new rank'}\n"
                + "      Moderator: {belowname: ''}\n");
        NameTagConfiguration config = files.load();
        Player player = player("Avery", "world");
        assertFalse(config.bool(NameTagConfiguration.TEAMS + "anti-override", true));
        assertFalse(config.bool(NameTagConfiguration.UNLIMITED + "enabled", true));
        assertFalse(config.bool(NameTagConfiguration.UNLIMITED + "disable-on-boats", true));
        assertEquals(Arrays.asList("belowname", "nametag", "abovename"), config.dynamicLines);
        assertEquals("default health", config.property(player, "unknown", "belowname"));
        assertEquals("default health", config.property(player, "dEfAuLt", "belowname"));
        assertEquals("overseer health", config.property(player, "OvErSeEr", "belowname"));
        assertEquals("new rank", config.property(player, "newlycreatedrank", "belowname"));
        assertEquals("", config.property(player, "moderator", "belowname"));
        assertEquals("default badge", config.property(player, "overseer", "abovename"));
        assertEquals("overseer health", config.localProperty(player, "overseer", "belowname"));
        assertEquals("", config.localProperty(player, "moderator", "belowname"));
        assertEquals("new rank", files.load().property(player, "newlycreatedrank", "belowname"));
    }

    @Test void mixedLayoutsMergePerRankAndPropertyWithoutLosingLegacyTargeting() throws Exception {
        ConfigurationFiles files = install("scoreboard-teams:\n"
                + "  Unlimited-Name-Tag-Mode:\n"
                + "    dynamic-lines: [abovename, nametag, belowname]\n"
                + "    Groups:\n"
                + "      Default: {belowname: nested default}\n"
                + "      Moderator: {belowname: nested moderator}\n"
                + "      Villager: {belowname: ''}\n"
                + "groups:\n"
                + "  _DEFAULT_: {belowname: legacy default, abovename: legacy badge}\n"
                + "  MODERATOR: {belowname: legacy moderator, abovename: moderator badge}\n"
                + "  Knight: {belowname: legacy knight}\n"
                + "  Villager: {belowname: legacy villager}\n"
                + "  per-world:\n"
                + "    nether:\n"
                + "      Knight: {belowname: legacy scoped knight}\n"
                + "users:\n"
                + "  Taylor: {belowname: explicit username}\n");
        NameTagConfiguration config = files.load();
        Player player = player("Avery", "world");
        assertEquals("nested moderator", config.property(player, "moderator", "belowname"));
        assertEquals("moderator badge", config.property(player, "moderator", "abovename"));
        assertEquals("legacy knight", config.property(player, "knight", "belowname"));
        assertEquals("legacy scoped knight", config.property(player("Avery", "nether"), "knight", "belowname"));
        assertEquals("", config.property(player, "Villager", "belowname"));
        assertEquals("nested default", config.property(player, "unconfigured", "belowname"));
        assertEquals("legacy badge", config.property(player, "unconfigured", "abovename"));
        assertEquals("explicit username", config.property(player("Taylor", "world"), "moderator", "belowname"));
    }

    @Test void legacyOnlyFormatsAndTabPrefixFallbackStillWork() throws Exception {
        Path local = dataFolder();
        write(local.resolve("config.yml"), "groups:\n"
                + "  _DEFAULT_: {belowname: previous default}\n"
                + "  VIP: {belowname: previous legacy rank}\n");
        Path tab = Files.createDirectory(root.resolve("TAB"));
        write(tab.resolve("config.yml"), "scoreboard-teams: {enabled: true}\n");
        write(tab.resolve("groups.yml"), "VIP: {tagprefix: 'TAB rank '}\n");
        ConfigurationFiles files = new ConfigurationFiles(local.toFile(), tab.toFile());
        NameTagConfiguration config = files.load();
        Player player = player("Avery", "world");
        assertTrue(files.usingTabSettings());
        assertEquals("previous default", config.property(player, "other", "belowname"));
        assertEquals("previous legacy rank", config.property(player, "vIp", "belowname"));
        assertEquals("TAB rank ", config.property(player, "vip", "tagprefix"));
        assertEquals("VIP: {tagprefix: 'TAB rank '}\n", read(tab.resolve("groups.yml")));
    }

    @Test void bundledLayoutResolvesHealthAndSurvivesReloadAfterAnInvalidEdit() throws Exception {
        Path folder = dataFolder();
        Path configPath = folder.resolve("config.yml");
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile());
        files.load();
        String repaired = read(configPath);
        String supplied = repaired.replace("    Line-Height: 0.0", "      Line-Height: 0.0");
        assertFalse(supplied.equals(repaired));
        write(configPath, supplied);
        assertThrows(InvalidConfigurationException.class, files::load);
        assertEquals(supplied, read(configPath));
        write(configPath, repaired);
        NameTagConfiguration loaded = files.load();
        assertEquals(repaired, read(configPath));
        Player player = player("Avery", "world");
        assertEquals("%health%&c\u2764", loaded.property(player, "default", "belowname"));
        assertEquals("%health%&c\u2764", loaded.property(player, "king", "belowname"));
        when(player.getHealth()).thenReturn(17.0D, 13.5D);
        TextResolver resolver = new TextResolver(mock(MineageNameTag.class), loaded);
        String line = loaded.property(player, "king", "belowname");
        assertEquals("17&c\u2764", resolver.resolve(player, player, line));
        assertEquals("14&c\u2764", resolver.resolve(player, player, line));
        assertEquals(Arrays.asList("another", "belowname", "nametag", "abovename"), loaded.dynamicLines);
        assertEquals(0.0, loaded.dynamicLineOffset);
        assertEquals("&8[&3NameTag&8] &aEnabled", loaded.text("messages.nametag-toggle-on", ""));
        assertEquals("&8[&3NameTag&8] &cDisabled", loaded.text("messages.nametag-toggle-off", ""));
        assertEquals("&8[&3Mineage&6NameTag&8] &fConfig Reloaded", loaded.text("messages.Reload", ""));
        String edited = repaired.replace("    Line-Height: 0.0", "    Line-Height: 0.66")
                .replace("        belowname: \"%health%&c\u2764\"",
                        "        belowname: \"%health%&c\u2764\"\n      King:\n        belowname: '&6King'");
        write(configPath, edited);
        NameTagConfiguration reloaded = files.load();
        assertEquals(0.66, reloaded.dynamicLineOffset);
        assertEquals("&6King", reloaded.property(player, "king", "belowname"));
        assertEquals(edited, read(configPath));
    }

    private ConfigurationFiles install(String text) throws Exception {
        Path folder = dataFolder();
        write(folder.resolve("config.yml"), text);
        return new ConfigurationFiles(folder.toFile());
    }

    private Path dataFolder() throws Exception {
        return Files.createDirectory(root.resolve("MineageNameTag"));
    }

    private static Player player(String name, String worldName) {
        Player player = mock(Player.class);
        World world = mock(World.class);
        when(player.getName()).thenReturn(name);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(world);
        when(world.getName()).thenReturn(worldName);
        return player;
    }

    private static String read(Path path) throws Exception {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    private static void write(Path path, String text) throws Exception {
        Files.write(path, text.getBytes(StandardCharsets.UTF_8));
    }
}
