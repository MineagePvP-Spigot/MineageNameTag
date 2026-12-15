package me.mineage.nametag;

import me.mineage.nametag.config.ConfigurationFiles;
import me.mineage.nametag.config.NameTagConfiguration;
import me.mineage.nametag.engine.NameTagEngine;
import me.mineage.nametag.engine.NameTagPlayer;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CommandPermissionsTest {
    private static final String ADMIN = "mineage.admin";
    private static final String LEGACY_ADMIN = "mineagenametag.admin";
    private static final String TOGGLE = "mineagenametag.toggle";
    private static final String ADMIN_COMMAND = "/mineagenametag <toggle,reload>";
    private static final String TOGGLE_COMMAND = "/mnt toggle";
    private static final String DENIED = "§cInsufficient Permission";
    private static final String USAGE_PREFIX = "§cUSAGE: ";
    private static final String ADMIN_USAGE = USAGE_PREFIX + ADMIN_COMMAND;
    private static final String TOGGLE_USAGE = USAGE_PREFIX + TOGGLE_COMMAND;

    @ParameterizedTest @ValueSource(strings = {"mnt", "mineagenametag"})
    void toggleRequiresItsOwnPermissionAndOperatorsBypassExplicitDenials(String alias) throws Exception {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            Fixture fixture = new Fixture();
            Player neither = player(false, false, false);
            Player onlyLegacyAdmin = player(true, false, false);
            Player onlySharedAdmin = sharedAdmin(player(false, false, false));
            Player onlyToggle = player(false, true, false);
            Player operator = player(false, false, true);
            for (Player rejected : Arrays.asList(neither, onlyLegacyAdmin, onlySharedAdmin)) {
                fixture.dispatch(rejected, alias, "toggle");
                verify(rejected).sendMessage(DENIED);
            }
            verifyNoInteractions(fixture.engine);
            for (Player allowed : Arrays.asList(onlyToggle, operator)) {
                fixture.dispatch(allowed, alias, "toggle");
                verify(fixture.engine).toggleNameTagVisibilityView(allowed, true);
            }
            verifyNoMoreInteractions(fixture.engine);
            bukkit.verifyNoInteractions();
        }
    }

    @ParameterizedTest @ValueSource(strings = {"mnt", "mineagenametag"})
    void reloadAcceptsOnlySharedAdminPermissionOrOperatorStatus(String alias) throws Exception {
        Player neither = player(false, false, false);
        Player onlyToggle = player(false, true, false);
        Player onlyLegacyAdmin = player(true, false, false);
        Player onlySharedAdmin = sharedAdmin(player(false, false, false));
        Player operator = player(false, false, true);
        ConsoleCommandSender legacyConsole = configure(mock(ConsoleCommandSender.class), true, false, false);
        ConsoleCommandSender sharedConsole = sharedAdmin(configure(mock(ConsoleCommandSender.class), false, false, false));
        Fixture fixture = new Fixture();
        String expectedError = "MineageNameTag/config.yml: scoreboard-teams.Unlimited-Name-Tag-Mode.Enabled must be a boolean";
        List<LogRecord> diagnostics = new ArrayList<>();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { diagnostics.add(record); }
            @Override public void flush() { }
            @Override public void close() { }
        });
        when(fixture.plugin.getDataFolder()).thenReturn(new File("fixture"));
        when(fixture.plugin.getLogger()).thenReturn(logger);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedConstruction<ConfigurationFiles> configFiles = mockConstruction(ConfigurationFiles.class,
                     (files, context) -> when(files.load()).thenThrow(new InvalidConfigurationException(expectedError)))) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
            for (CommandSender denied : Arrays.asList(neither, onlyToggle, onlyLegacyAdmin, legacyConsole)) {
                fixture.dispatch(denied, alias, "reload");
                verify(denied).sendMessage(DENIED);
            }
            assertTrue(configFiles.constructed().isEmpty());
            bukkit.verifyNoInteractions();

            for (CommandSender allowed : Arrays.asList(onlySharedAdmin, operator, sharedConsole)) {
                fixture.dispatch(allowed, alias, "reload");
                verify(allowed).sendMessage("MineageNameTag: Config reload failed. " + expectedError);
                verify(allowed, times(1)).sendMessage(anyString());
            }
            assertEquals(3, configFiles.constructed().size());
            for (ConfigurationFiles files : configFiles.constructed()) verify(files).load();
            assertEquals(3, diagnostics.stream().filter(record -> record.getMessage().contains(expectedError)
                    || (record.getThrown() != null && expectedError.equals(record.getThrown().getMessage()))).count());
            verifyNoInteractions(fixture.engine);
        }
    }

    @ParameterizedTest @ValueSource(strings = {"mnt", "mineagenametag"})
    void invalidArgumentsUseAliasSpecificUsageAndConsoleCannotToggle(String alias) throws Exception {
        Fixture fixture = new Fixture();
        Player sender = player(false, true, false);
        Player operator = player(false, false, true);
        ConsoleCommandSender console = configure(mock(ConsoleCommandSender.class), true, true, true);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            fixture.dispatch(sender, alias, "toggle", "DebuffPvP");
            verify(sender).sendMessage(USAGE_PREFIX + "/" + alias + " toggle");
            fixture.dispatch(operator, alias, "toggle", "DebuffPvP");
            verify(operator).sendMessage(USAGE_PREFIX + "/" + alias + " toggle");
            fixture.dispatch(operator, alias, "reload", "extra");
            verify(operator).sendMessage(USAGE_PREFIX + "/" + alias + " reload");
            fixture.dispatch(sender, alias, "reload", "extra");
            verify(sender).sendMessage(DENIED);
            fixture.dispatch(console, alias, "toggle");
            verify(console).sendMessage("Only players can use this command.");
            verifyNoInteractions(fixture.engine);
            bukkit.verifyNoInteractions();
        }
    }

    @ParameterizedTest @ValueSource(strings = {"mnt", "mineagenametag"})
    void bareUsageUsesTheExactRoleSpecificTextWhileCompletionFiltersPermissions(String alias) throws Exception {
        Fixture fixture = new Fixture();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            assertHelpAndCompletion(fixture, alias, player(false, false, false), DENIED);
            assertHelpAndCompletion(fixture, alias, player(true, false, false), DENIED);
            assertHelpAndCompletion(fixture, alias, sharedAdmin(player(false, false, false)), ADMIN_USAGE, "reload");
            assertHelpAndCompletion(fixture, alias, player(false, true, false), TOGGLE_USAGE, "toggle");
            assertHelpAndCompletion(fixture, alias, player(true, true, false), TOGGLE_USAGE, "toggle");
            assertHelpAndCompletion(fixture, alias, sharedAdmin(player(false, true, false)), ADMIN_USAGE, "reload", "toggle");
            assertHelpAndCompletion(fixture, alias, player(false, false, true), ADMIN_USAGE, "reload", "toggle");
            assertHelpAndCompletion(fixture, alias, configure(mock(ConsoleCommandSender.class), false, false, true), ADMIN_USAGE, "reload");
            assertHelpAndCompletion(fixture, alias, configure(mock(ConsoleCommandSender.class), true, false, false), DENIED);
            assertHelpAndCompletion(fixture, alias, sharedAdmin(configure(mock(ConsoleCommandSender.class), false, false, false)), ADMIN_USAGE, "reload");
            assertHelpAndCompletion(fixture, alias, configure(mock(ConsoleCommandSender.class), false, true, false), DENIED);
            verifyNoInteractions(fixture.engine);
            bukkit.verifyNoInteractions();
        }
    }

    @ParameterizedTest @ValueSource(strings = {"mnt", "mineagenametag"})
    void olderAndUnrecognizedActionsSendRoleSpecificUsageOrDenial(String alias) throws Exception {
        Fixture fixture = new Fixture();
        Player operator = player(false, false, true);
        Player viewer = player(false, true, false);
        Player denied = player(false, false, false);
        List<String> retired = Arrays.asList("import-tab", "status", "preview", "unknown");
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            for (String action : retired) {
                fixture.dispatch(operator, alias, action);
                fixture.dispatch(viewer, alias, action);
                fixture.dispatch(denied, alias, action);
            }
            verify(operator, times(retired.size())).sendMessage(ADMIN_USAGE);
            verify(viewer, times(retired.size())).sendMessage(TOGGLE_USAGE);
            verify(denied, times(retired.size())).sendMessage(DENIED);
            verifyNoInteractions(fixture.engine);
            bukkit.verifyNoInteractions();
        }
    }

    @Test void emptyDenialAndUsageSuppressChat() throws Exception {
        Fixture fixture = new Fixture("", "");
        Player admin = sharedAdmin(player(false, false, false));
        Player denied = player(false, false, false);
        fixture.dispatch(admin, "mnt", "reload", "extra");
        fixture.dispatch(denied, "mnt", "toggle");
        verify(admin, never()).sendMessage(anyString());
        verify(denied, never()).sendMessage(anyString());
    }

    @Test void customResponsesRenderColorsAndUseOnlyTheCommandForEveryUsageToken() throws Exception {
        Fixture fixture = new Fixture("&4Access blocked", "&7Try &b%usage%&7 or type &e%usage%");
        Player admin = sharedAdmin(player(false, false, false));
        Player denied = player(false, false, false);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            fixture.dispatch(admin, "mnt");
            fixture.dispatch(admin, "mineagenametag", "unknown");
            verify(admin, times(2)).sendMessage("§7Try §b" + ADMIN_COMMAND + "§7 or type §e" + ADMIN_COMMAND);
            fixture.dispatch(admin, "mineagenametag", "reload", "extra");
            verify(admin).sendMessage("§7Try §b/mineagenametag reload§7 or type §e/mineagenametag reload");

            fixture.dispatch(denied, "mnt");
            fixture.dispatch(denied, "mnt", "unknown");
            fixture.dispatch(denied, "mnt", "toggle");
            fixture.dispatch(denied, "mnt", "reload");
            verify(denied, times(4)).sendMessage("§4Access blocked");
            verifyNoInteractions(fixture.engine);
            bukkit.verifyNoInteractions();
        }
    }

    @Test void olderConfigsWithoutMessageKeysUsePermissionAndPlainCommandFallbacks() throws Exception {
        Fixture fixture = new Fixture(null, null);
        Player admin = sharedAdmin(player(false, false, false));
        Player viewer = player(false, true, false);
        Player denied = player(false, false, false);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            fixture.dispatch(admin, "mnt");
            fixture.dispatch(admin, "mnt", "reload", "extra");
            verify(admin).sendMessage(ADMIN_COMMAND);
            verify(admin).sendMessage("/mnt reload");
            fixture.dispatch(viewer, "mineagenametag", "unknown");
            fixture.dispatch(viewer, "mineagenametag", "toggle", "target");
            verify(viewer).sendMessage(TOGGLE_COMMAND);
            verify(viewer).sendMessage("/mineagenametag toggle");
            fixture.dispatch(denied, "mnt");
            fixture.dispatch(denied, "mnt", "toggle");
            verify(denied, times(2)).sendMessage(DENIED);
            verifyNoInteractions(fixture.engine);
            bukkit.verifyNoInteractions();
        }
    }

    @Test void viewerToggleSendsTheActualEnabledAndDisabledChatMessages() throws Exception {
        Fixture fixture = new Fixture();
        Player player = player(false, true, false);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("messages.nametag-toggle-on", "&8[&3NameTag&8] &aEnabled");
        yaml.set("messages.nametag-toggle-off", "&8[&3NameTag&8] &cDisabled");
        // Conflicting retired values do not override the canonical runtime messages.
        yaml.set("messages.nametags-shown", "Wrong old enabled");
        yaml.set("messages.nametags-hidden", "Wrong old disabled");
        setField(MineageNameTag.class, fixture.plugin, "configuration", new NameTagConfiguration(yaml));
        doCallRealMethod().when(fixture.plugin).message(any(CommandSender.class), anyString());
        NameTagPlayer state = mock(NameTagPlayer.class);
        Map<UUID, NameTagPlayer> players = new HashMap<>();
        players.put(id, state);
        setField(NameTagEngine.class, fixture.engine, "players", players);
        setField(NameTagEngine.class, fixture.engine, "plugin", fixture.plugin);
        doCallRealMethod().when(fixture.engine).toggleNameTagVisibilityView(player, true);

        List<String> expected = new ArrayList<>();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
            for (String label : Arrays.asList("mnt", "mineagenametag")) {
                for (boolean enabled : new boolean[]{true, false}) {
                    state.hiddenView = enabled;
                    fixture.dispatch(player, label, "toggle");
                    expected.add(enabled ? "§8[§3NameTag§8] §aEnabled" : "§8[§3NameTag§8] §cDisabled");
                    assertEquals(!enabled, state.hiddenView);
                }
            }
        }
        ArgumentCaptor<String> messages = ArgumentCaptor.forClass(String.class);
        verify(player, times(4)).sendMessage(messages.capture());
        assertEquals(expected, messages.getAllValues());
    }

    @Test void pluginDescriptorDeclaresToggleWithoutOwningTheSharedAdminNode() throws Exception {
        Server server = mock(Server.class);
        when(server.getLogger()).thenReturn(Logger.getAnonymousLogger());
        when(server.getPluginManager()).thenReturn(mock(PluginManager.class));
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getServer).thenReturn(server);
            PluginDescriptionFile descriptor = new PluginDescriptionFile(getClass().getResourceAsStream("/plugin.yml"));
            Map<String, Object> command = descriptor.getCommands().get("mineagenametag");
            assertFalse(command.containsKey("permission"));
            assertFalse(command.containsKey("permission-message"));
            assertEquals(Collections.singletonList("mnt"), command.get("aliases"));
            assertEquals("/mineagenametag <toggle,reload>", command.get("usage"));
            assertEquals(1, descriptor.getPermissions().size());
            Permission permission = descriptor.getPermissions().get(0);
            assertEquals(TOGGLE, permission.getName());
            assertEquals(PermissionDefault.OP, permission.getDefault());
            assertTrue(permission.getChildren().isEmpty());
        }
    }

    private static void assertHelpAndCompletion(Fixture fixture, String alias, CommandSender sender, String expected, String... actions) {
        fixture.dispatch(sender, alias);
        verify(sender).sendMessage(expected);
        assertEquals(Arrays.asList(actions), fixture.plugin.onTabComplete(sender, fixture.command, alias, new String[]{""}));
        assertEquals(Collections.emptyList(), fixture.plugin.onTabComplete(sender, fixture.command, alias, new String[]{"toggle", ""}));
    }

    private static Player player(boolean legacyAdmin, boolean toggle, boolean op) {
        return configure(mock(Player.class), legacyAdmin, toggle, op);
    }

    private static <T extends CommandSender> T configure(T sender, boolean legacyAdmin, boolean toggle, boolean op) {
        when(sender.hasPermission(LEGACY_ADMIN)).thenReturn(legacyAdmin);
        when(sender.hasPermission(TOGGLE)).thenReturn(toggle);
        when(sender.isOp()).thenReturn(op);
        return sender;
    }

    private static <T extends CommandSender> T sharedAdmin(T sender) {
        when(sender.hasPermission(ADMIN)).thenReturn(true);
        return sender;
    }

    private static void setField(Class<?> type, Object target, String name, Object value) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static final class Fixture {
        final MineageNameTag plugin = mock(MineageNameTag.class);
        final NameTagEngine engine = mock(NameTagEngine.class);
        final Command command = mock(Command.class);

        Fixture() throws Exception {
            this("&cInsufficient Permission", "&cUSAGE: %usage%");
        }

        Fixture(String denied, String usage) throws Exception {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("messages.NoPermissions", denied);
            yaml.set("messages.IncorrectUsage", usage);
            setField(MineageNameTag.class, plugin, "configuration", new NameTagConfiguration(yaml));
            setField(MineageNameTag.class, plugin, "engine", engine);
            doCallRealMethod().when(plugin).onCommand(any(CommandSender.class), any(Command.class), anyString(), any(String[].class));
            doCallRealMethod().when(plugin).onTabComplete(any(CommandSender.class), any(Command.class), anyString(), any(String[].class));
        }

        void dispatch(CommandSender sender, String alias, String... args) {
            assertTrue(plugin.onCommand(sender, command, alias, args));
        }
    }
}
