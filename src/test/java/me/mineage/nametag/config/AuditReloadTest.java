package me.mineage.nametag.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class AuditReloadTest {
    @TempDir Path root;
    private Path write(String text) throws IOException {
        return Files.write(root.resolve("config.yml"), text.getBytes(StandardCharsets.UTF_8));
    }
    @ParameterizedTest @ValueSource(strings={
        "scoreboard-teams: {disable-condition: typo}",
        "scoreboard-teams: {enable-collision: oops}",
        "scoreboard-teams: {Unlimited-Name-Tag-Mode: {disable-condition: missing}}",
        "placeholders: {time-format: 'HH:q'}",
        "placeholders: {date-format: 'yyyy/Q'}",
        "scoreboard-teams: {enabled: 'perhaps'}",
        "scoreboard-teams: {Unlimited-Name-Tag-Mode: {Groups: {VIP: {belowname: hi}, vip: {belowname: bye}}}}"
    })
    void invalidRendererInputFailsBeforeCommit(String input) throws Exception {
        Path path=write(input);
        IllegalArgumentException e=assertThrows(IllegalArgumentException.class, () -> new ConfigurationFiles(root.toFile()).load());
        assertTrue(e.getMessage().contains("config.yml"), e.getMessage());
        assertFalse(Files.exists(root.resolve(".single-config")));
        assertArrayEquals(input.getBytes(StandardCharsets.UTF_8),Files.readAllBytes(path));
    }
    @ParameterizedTest @ValueSource(strings={
            "messages: {Reload: first}\nmessages.Reload: second",
            "messages.Reload: first\nmessages: {Reload: second}",
            "messages: {Reload: null}", "messages: null", "# accidental empty file", ""
    })
    void rejectsAmbiguousOrMissingInputsBeforeMigration(String input) throws Exception {
        Path path = write(input);
        assertThrows(InvalidConfigurationException.class, () -> new ConfigurationFiles(root.toFile()).load());
        assertFalse(Files.exists(root.resolve(".single-config")));
        assertArrayEquals(input.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(path));
    }

    @Test void duplicateNestedKeysReportFileAndLine() throws Exception {
        write("messages:\n  Reload: 'one'\n  Reload: 'two'\n");
        InvalidConfigurationException e=assertThrows(InvalidConfigurationException.class, () -> new ConfigurationFiles(root.toFile()).load());
        assertTrue(e.getMessage().contains("Reload") && e.getMessage().contains("line 3"), e.getMessage());
        assertFalse(Files.exists(root.resolve(".single-config")));
    }
    @Test void decimalKeysStayOrderedAndDistinctFromIntegers() throws Exception {
        write("placeholder-output-replacements:\n  '%health%':\n    '1': one\n    '1.75': exact\n"
                + "    '1.5-2.5': range\n    '2.5~5.0': high\n");
        ConfigurationFiles files = new ConfigurationFiles(root.toFile());
        for (int i = 0; i < 2; i++) {
            org.bukkit.configuration.ConfigurationSection entries = files.load().yaml
                    .getConfigurationSection("placeholder-output-replacements.%health%");
            assertEquals(java.util.Arrays.asList("1", "1.75", "1.5-2.5", "2.5~5.0"),
                    new java.util.ArrayList<>(entries.getValues(false).keySet()));
        }
    }

    @ParameterizedTest @ValueSource(strings={"Reload: false", "nametags-shown: [a, b]", "nametags-hidden: 42"})
    void invalidOldMessagesDoNotRetireCompanions(String input) throws Exception {
        Path main=write("{}");
        Path old=Files.write(root.resolve("messages.yml"), input.getBytes(StandardCharsets.UTF_8));
        assertThrows(IllegalArgumentException.class, () -> new ConfigurationFiles(root.toFile()).load());
        assertArrayEquals(input.getBytes(StandardCharsets.UTF_8),Files.readAllBytes(old));
        assertArrayEquals("{}".getBytes(StandardCharsets.UTF_8),Files.readAllBytes(main));
        assertFalse(Files.exists(root.resolve(".single-config")));
    }

    @Test void invalidUtf8RemainsUntouched() throws Exception {
        byte[] damaged={'#',(byte)0xc3,0x28,'\n'};
        Path path=Files.write(root.resolve("config.yml"),damaged);
        assertThrows(IOException.class, () -> new ConfigurationFiles(root.toFile()).load());
        assertArrayEquals(damaged,Files.readAllBytes(path));
        assertFalse(Files.exists(root.resolve(".single-config")));
    }
    @Test void namedConditionsPermissionAndRangeAccepted() throws Exception {
        write("conditions:\n  lobby:\n    conditions: ['%world%=lobby', 'permission:guest']\nscoreboard-teams: {disable-condition: lobby, enable-collision: 'permission:collision'}\n");
        new ConfigurationFiles(root.toFile()).load();
    }
}
