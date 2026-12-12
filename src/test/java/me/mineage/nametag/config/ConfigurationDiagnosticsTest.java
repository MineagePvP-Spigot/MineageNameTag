package me.mineage.nametag.config;

import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConfigurationDiagnosticsTest {
    private static final String DISPLAY = "scoreboard-teams.Unlimited-Name-Tag-Mode.";
    private static final String LOCAL_FILE = "MineageNameTag/config.yml";
    private static final String TAB_FILE = "TAB/config.yml";

    @TempDir Path temporary;

    @Test void malformedYamlReportsTheActualFileAndParserLocationBeforeAnyWrite() throws Exception {
        Path folder = Files.createDirectory(temporary.resolve("MineageNameTag"));
        Path config = folder.resolve("config.yml");
        Path groups = folder.resolve("groups.yml");
        byte[] broken = write(config, "scoreboard-teams:\r\n"
                + "  Unlimited-Name-Tag-Mode:\r\n"
                + "    dynamic-lines: [nametag, belowname\r\n"
                + "    Line-Height: 0.0\r\n");
        byte[] legacy = write(groups, "_DEFAULT_: {belowname: 'Legacy'}\n");
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile());
        InvalidConfigurationException failure = assertThrows(InvalidConfigurationException.class, files::load);
        String message = failure.getMessage();
        assertTrue(message.contains(LOCAL_FILE), message);
        assertTrue(message.toLowerCase(Locale.ROOT).matches("(?s).*line\\s*:?\\s*\\d+.*column\\s*:?\\s*\\d+.*"), message);
        assertArrayEquals(broken, Files.readAllBytes(config));
        assertArrayEquals(legacy, Files.readAllBytes(groups));
        assertFalse(Files.exists(folder.resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertNull(files.lastBackup());
    }

    static Stream<Arguments> malformedRendererValues() {
        return Stream.of(
                Arguments.of("    Line-Height: 'upwards'\n", "Line-Height"),
                Arguments.of("    dynamic-lines: nametag\n", "dynamic-lines"),
                Arguments.of("    Groups:\n      Overseer: 'rank must be a map'\n", "Groups.Overseer"),
                Arguments.of("    Enabled: 'true'\n", "Enabled"),
                Arguments.of("    Disable-On-Boats: maybe\n", "Disable-On-Boats"));
    }

    @ParameterizedTest @MethodSource("malformedRendererValues")
    void invalidRendererFieldsNameTheirFileAndPropertyAndLeaveTheConfigIntact(String values, String key) throws Exception {
        Path folder = Files.createDirectory(temporary.resolve("MineageNameTag"));
        Path config = folder.resolve("config.yml");
        byte[] original = write(config, "scoreboard-teams:\n  Unlimited-Name-Tag-Mode:\n" + values);
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile());
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, files::load);
        String message = failure.getMessage();
        assertTrue(message.contains(LOCAL_FILE), message);
        assertTrue(message.contains(DISPLAY + key), message);
        assertArrayEquals(original, Files.readAllBytes(config));
        assertFalse(Files.exists(folder.resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertNull(files.lastBackup());
    }

    @Test void undefinedGroupPropertyWarnsAndDeclaredCustomLinesStillLoad() throws Exception {
        Path folder = Files.createDirectory(temporary.resolve("MineageNameTag"));
        Files.createFile(folder.resolve(ConfigurationFiles.LAYOUT_MARKER));
        Path config = folder.resolve("config.yml");
        byte[] original = write(config, "# Retain this comment and formatting.\r\n"
                + "scoreboard-teams:\r\n"
                + "  Unlimited-Name-Tag-Mode:\r\n"
                + "    dynamic-lines: [abovename, nametag, belowname, custom-banner]\r\n"
                + "    static-lines: {static-department: 0.4}\r\n"
                + "    Groups:\r\n"
                + "      Default:\r\n"
                + "        belowname: ''\r\n"
                + "        custom-banner: ['First line', 42]\r\n"
                + "        static-department: '&aDepartments'\r\n"
                + "        abovenmae: 'Typo should warn'\r\n");
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile());
        NameTagConfiguration loaded = files.load();
        Player player = player();
        assertEquals(Arrays.asList("custom-banner", "belowname", "nametag", "abovename"), loaded.dynamicLines);
        assertEquals("", loaded.property(player, "anything", "belowname"));
        assertEquals("First line\n42", loaded.property(player, "anything", "custom-banner"));
        assertEquals("&aDepartments", loaded.property(player, "anything", "static-department"));
        assertEquals(1, files.warnings().size(), files.warnings().toString());
        String warning = files.warnings().get(0);
        assertTrue(warning.contains(LOCAL_FILE), warning);
        assertTrue(warning.contains(DISPLAY + "Groups.Default.abovenmae"), warning);
        assertArrayEquals(original, Files.readAllBytes(config));
        assertNull(files.lastBackup());
    }

    @Test void badSharedRefreshIntervalIdentifiesItsTabFileAndKeepsBothInputsIntact() throws Exception {
        Path folder = Files.createDirectory(temporary.resolve("MineageNameTag"));
        Path config = folder.resolve("config.yml");
        byte[] local = write(config, "scoreboard-teams:\n  Unlimited-Name-Tag-Mode:\n    dynamic-lines: [nametag]\n");
        Path tab = Files.createDirectory(temporary.resolve("TAB"));
        Path tabConfig = tab.resolve("config.yml");
        byte[] upstream = write(tabConfig, "placeholder-refresh-intervals:\n  default-refresh-interval: 37\n");
        ConfigurationFiles files = new ConfigurationFiles(folder.toFile(), tab.toFile());
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, files::load);
        assertTrue(failure.getMessage().contains(TAB_FILE), failure.getMessage());
        assertTrue(failure.getMessage().contains("placeholder-refresh-intervals.default-refresh-interval"), failure.getMessage());
        assertArrayEquals(local, Files.readAllBytes(config));
        assertArrayEquals(upstream, Files.readAllBytes(tabConfig));
        assertFalse(Files.exists(folder.resolve(ConfigurationFiles.LAYOUT_MARKER)));
        assertNull(files.lastBackup());
    }

    private static Player player() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        Player player = mock(Player.class);
        when(player.getName()).thenReturn("Avery");
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(world);
        return player;
    }

    private static byte[] write(Path path, String contents) throws Exception {
        byte[] bytes = contents.getBytes(StandardCharsets.UTF_8);
        Files.write(path, bytes);
        return bytes;
    }
}
