package me.mineage.nametag.text;

import me.mineage.nametag.MineageNameTag;
import me.mineage.nametag.config.NameTagConfiguration;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TextCompatibilityTest {
    @Test void exactRangeElseAndOriginalValueReplacementMatchTheLegacyFeature() {
        Map<Object, Object> mapping = new LinkedHashMap<>(); mapping.put("0", "Zero"); mapping.put("1-2000", "Range: %value%"); mapping.put("else", "Other: %health%");
        PlaceholderReplacementPattern pattern = PlaceholderReplacementPattern.create("%health%", mapping);
        assertEquals("Zero", pattern.findReplacement("0")); assertEquals("Range: 1,000", pattern.findReplacement("1,000")); assertEquals("Other: missing", pattern.findReplacement("missing"));
        Map<Object, Object> yamlBoolean = new LinkedHashMap<>(); yamlBoolean.put(true, "Hidden"); assertEquals("Hidden", PlaceholderReplacementPattern.create("%vanish%", yamlBoolean).findReplacement("yes"));
    }
    @Test void conditionalComparisonsAndPermissionRefreshWorkWithNestedAnimations() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration(); yaml.loadFromString("conditions:\n  rank:\n    conditions: ['permission:vip', '%world%=world']\n    yes: '%animation:badge%'\n    no: ''\nanimations:\n  badge:\n    change-interval: 100\n    texts: ['VIP']\npermission-refresh-interval: 1000\n");
        MineageNameTag plugin = mock(MineageNameTag.class); Player owner = mock(Player.class); World world = mock(World.class);
        when(owner.getUniqueId()).thenReturn(UUID.randomUUID()); when(owner.getName()).thenReturn("Alice"); when(owner.getWorld()).thenReturn(world); when(world.getName()).thenReturn("world"); when(owner.hasPermission("vip")).thenReturn(true);
        TextResolver resolver = new TextResolver(plugin, new NameTagConfiguration(yaml));
        assertEquals("VIP", resolver.resolve(owner, owner, "%condition:rank%")); assertTrue(resolver.conditions().isMet("12>=10;Alice|-Al", owner, owner));
        assertTrue(resolver.conditions().isMet("no=yes|Alice-|ice", owner, owner));
        when(owner.hasPermission("vip")).thenReturn(false); assertEquals("VIP", resolver.resolve(owner, owner, "%condition:rank%"));
        resolver.forget(owner.getUniqueId()); assertEquals("", resolver.resolve(owner, owner, "%condition:rank%"));
    }
    @Test void relationalPlaceholderUsesViewerThenOwnerAndCachesEachViewerSeparately() {
        MineageNameTag plugin = mock(MineageNameTag.class);
        Player owner = mock(Player.class), viewer = mock(Player.class), otherViewer = mock(Player.class);
        when(owner.getUniqueId()).thenReturn(UUID.randomUUID()); when(owner.getName()).thenReturn("Alice");
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID()); when(otherViewer.getUniqueId()).thenReturn(UUID.randomUUID());
        PluginManager plugins = mock(PluginManager.class); when(plugins.isPluginEnabled("PlaceholderAPI")).thenReturn(true);
        String token = "%rel_relationship%";
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class); MockedStatic<PlaceholderAPI> papi = mockStatic(PlaceholderAPI.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
            papi.when(() -> PlaceholderAPI.setRelationalPlaceholders(viewer, owner, token)).thenReturn("Bob sees Alice");
            papi.when(() -> PlaceholderAPI.setRelationalPlaceholders(otherViewer, owner, token)).thenReturn("Carol sees Alice");
            TextResolver resolver = new TextResolver(plugin, new NameTagConfiguration(new YamlConfiguration()));
            assertEquals("Alice: Bob sees Alice", resolver.resolve(owner, viewer, "%player%: " + token));
            assertEquals("Bob sees Alice", resolver.resolve(owner, viewer, token));
            assertEquals("Carol sees Alice", resolver.resolve(owner, otherViewer, token));
            papi.verify(() -> PlaceholderAPI.setRelationalPlaceholders(viewer, owner, token), times(1));
            papi.verify(() -> PlaceholderAPI.setRelationalPlaceholders(otherViewer, owner, token), times(1));
        }
    }
}
