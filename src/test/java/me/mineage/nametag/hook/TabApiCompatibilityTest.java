package me.mineage.nametag.hook;

import me.mineage.nametag.MineageNameTag;
import me.mineage.nametag.config.NameTagConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import javax.tools.ToolProvider;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Compiles complete, unchanged API sources from all four supplied archives. */
class TabApiCompatibilityTest {
    @TempDir Path temporary;

    @ParameterizedTest @ValueSource(strings = {"4.1.9", "5.0.0", "6.2.0", "api-6.1.2"})
    @SuppressWarnings({"unchecked", "rawtypes"})
    void publicBridgeWorksWithActualArchivedApiDefinitions(String version) throws Exception {
        Path root = temporary.resolve(version); Files.createDirectories(root);
        List<String> compilation = new ArrayList<>(Arrays.asList("--release", "8", "-Xlint:-options", "-processor",
                "lombok.launch.AnnotationProcessorHider$AnnotationProcessor", "-classpath",
                System.getProperty("java.class.path"), "-d", root.toString()));
        try (InputStream input = getClass().getResourceAsStream("/tab-api/" + version + "/sources.zip")) {
            assertNotNull(input, "Missing archived API " + version);
            try (ZipInputStream archive = new ZipInputStream(input)) {
                ZipEntry entry;
                while ((entry = archive.getNextEntry()) != null) {
                    Path source = root.resolve(entry.getName()).normalize();
                    assertTrue(source.startsWith(root)); Files.createDirectories(source.getParent());
                    Files.copy(archive, source); compilation.add(source.toString());
                }
            }
        }
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null,
                compilation.toArray(new String[0])), "Original TAB " + version + " API must compile");
        try (URLClassLoader loader = new URLClassLoader(new URL[]{root.toUri().toURL()}, getClass().getClassLoader())) {
            Class<?> playerType = loader.loadClass("me.neznamy.tab.api.TabPlayer");
            Class<?> managerType = loader.loadClass("me.neznamy.tab.api.nametag.NameTagManager");
            Class<?> apiType = loader.loadClass("me.neznamy.tab.api.TabAPI");
            boolean modern = version.equals("6.2.0") || version.equals("api-6.1.2");
            boolean[] loaded = {true}, globalHidden = {false}, viewerHidden = {false}, hiddenView = {false}, paused = {false};
            Object owner = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[]{playerType}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getGroup": return "VIP";
                    case "isLoaded": return loaded[0];
                    case "getExpectedProfileName": return "Nick";
                    default: return null;
                }
            });
            Object viewer = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[]{playerType},
                    (proxy, method, args) -> method.getName().equals("isLoaded") ? true : null);
            List<String> operations = new ArrayList<>();
            String[] customPrefix = {"&6API "}, customSuffix = {null};
            Object manager = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[]{managerType}, (proxy, method, args) -> {
                operations.add(method.getName());
                switch (method.getName()) {
                    case "getCustomPrefix": return customPrefix[0];
                    case "getCustomSuffix": return customSuffix[0];
                    case "getOriginalRawPrefix": case "getOriginalPrefix": return "&a%player% ";
                    case "getOriginalRawSuffix": case "getOriginalSuffix": return " &7Suffix";
                    case "getOriginalReplacedPrefix": case "getOriginalReplacedSuffix": return "replaced value is not raw";
                    case "hasHiddenNameTag": return args.length == 1 ? globalHidden[0] : viewerHidden[0];
                    case "hasHiddenNameTagVisibilityView": return hiddenView[0];
                    case "hasTeamHandlingPaused": return paused[0];
                    default: return null;
                }
            });
            Player bukkitOwner = mock(Player.class), bukkitViewer = mock(Player.class);
            UUID ownerId = UUID.randomUUID(), viewerId = UUID.randomUUID();
            when(bukkitOwner.getUniqueId()).thenReturn(ownerId); when(bukkitViewer.getUniqueId()).thenReturn(viewerId);
            when(bukkitOwner.getName()).thenReturn("Alice");
            Object api = mock((Class) apiType);
            when(apiType.getMethod("getNameTagManager").invoke(api)).thenReturn(manager);
            when(apiType.getMethod("getPlayer", UUID.class).invoke(api, ownerId)).thenReturn(owner);
            when(apiType.getMethod("getPlayer", UUID.class).invoke(api, viewerId)).thenReturn(viewer);
            Field instance = apiType.getDeclaredField("instance"); instance.setAccessible(true); instance.set(null, api);
            Plugin installed = (Plugin) java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[]{Plugin.class},
                    (proxy, method, args) -> method.getName().equals("isEnabled") ? true : null);
            PluginManager plugins = mock(PluginManager.class); when(plugins.getPlugin("TAB")).thenReturn(installed);
            MineageNameTag plugin = mock(MineageNameTag.class);
            NameTagConfiguration config = new NameTagConfiguration(new YamlConfiguration());
            assertFalse(config.yaml.contains("tab-compatibility"), "The supplied APIs must work without a local compatibility section");
            when(plugin.configuration()).thenReturn(config); when(plugin.hooks()).thenReturn(mock(Hooks.class));
            TabBridge bridge = new TabBridge(plugin);
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
                bridge.refresh(); // Exercises the real TabAPI.getInstance() in TAB's classloader.
                assertTrue(bridge.active()); assertFalse(bridge.legacyUnlimitedActive());
                assertEquals("VIP", bridge.group(bukkitOwner)); assertEquals("Nick", bridge.profileName(bukkitOwner));
                assertEquals("&6API ", bridge.prefixSuffix(bukkitOwner, true));
                assertEquals(" &7Suffix", bridge.prefixSuffix(bukkitOwner, false));
                assertTrue(operations.contains(modern ? "getOriginalRawSuffix" : "getOriginalSuffix"));
                customPrefix[0] = null; operations.clear();
                assertEquals("&a%player% ", bridge.prefixSuffix(bukkitOwner, true));
                assertTrue(operations.contains(modern ? "getOriginalRawPrefix" : "getOriginalPrefix"));
                if (modern) {
                    assertFalse(operations.contains("getOriginalPrefix"));
                    assertFalse(operations.contains("getOriginalReplacedPrefix"));
                }
                customPrefix[0] = ""; assertEquals("", bridge.prefixSuffix(bukkitOwner, true));
                config.yaml.set("tab-compatibility.use-tab-prefix-suffix", false);
                assertNull(bridge.prefixSuffix(bukkitOwner, true)); assertNull(bridge.prefixSuffix(bukkitOwner, false));
                config.yaml.set("tab-compatibility.use-tab-prefix-suffix", null);
                assertEquals("", bridge.prefixSuffix(bukkitOwner, true)); assertEquals(" &7Suffix", bridge.prefixSuffix(bukkitOwner, false));
                loaded[0] = false; assertNull(bridge.prefixSuffix(bukkitOwner, true)); loaded[0] = true;
                assertFalse(bridge.hidden(bukkitOwner, bukkitViewer));
                globalHidden[0] = true; assertTrue(bridge.hidden(bukkitOwner, bukkitViewer)); globalHidden[0] = false;
                viewerHidden[0] = true; assertTrue(bridge.hidden(bukkitOwner, bukkitViewer)); viewerHidden[0] = false;
                hiddenView[0] = true; assertTrue(bridge.hidden(bukkitOwner, bukkitViewer)); hiddenView[0] = false;
                assertFalse(bridge.paused(bukkitOwner)); paused[0] = true; assertTrue(bridge.paused(bukkitOwner));
                globalHidden[0] = true; config.yaml.set("tab-compatibility.respect-tab-visibility", false);
                assertFalse(bridge.hidden(bukkitOwner, bukkitViewer)); assertFalse(bridge.paused(bukkitOwner));
                config.yaml.set("tab-compatibility.respect-tab-visibility", null);
                assertTrue(bridge.hidden(bukkitOwner, bukkitViewer)); assertTrue(bridge.paused(bukkitOwner)); globalHidden[0] = false;
                bridge.collision(bukkitOwner, false); bridge.collision(bukkitOwner, null);
                assertEquals(2, Collections.frequency(operations, "setCollisionRule"));
                assertFalse(operations.contains("hideNameTag")); assertFalse(operations.contains("pauseTeamHandling"));
                config.yaml.set("tab-compatibility.enabled", false); bridge.refresh(); assertFalse(bridge.active());
                config.yaml.set("tab-compatibility.enabled", null); bridge.refresh(); assertTrue(bridge.active());
                when(apiType.getMethod("getNameTagManager").invoke(api)).thenReturn(null);
                bridge.refresh(); assertFalse(bridge.active()); assertEquals("VIP", bridge.group(bukkitOwner));
                instance.set(null, null); bridge.refresh(); assertFalse(bridge.active());
                verify(plugin.hooks(), atLeastOnce()).warn(eq("TAB API"), any(ReflectiveOperationException.class));
            } finally { instance.set(null, null); }
        }
    }
}
