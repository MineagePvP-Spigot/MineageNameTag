package me.mineage.nametag.api;

import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicesManager;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicApiContractTest {
    @Test void allReleasedV1MethodDescriptorsArePreservedAndNoPacketTypesLeak() throws Exception {
        Set<String> current = new TreeSet<>();
        for (Class<?> type : new Class<?>[]{NameTagManager.class, UnlimitedNameTagManager.class, MineageNameTagAPI.class, NameTagPreview.class}) {
            for (Method method : type.getDeclaredMethods()) if (Modifier.isPublic(method.getModifiers())) {
                StringBuilder signature = new StringBuilder(type.getName()).append('#').append(method.getName()).append('(');
                for (Class<?> parameter : method.getParameterTypes()) {
                    assertAllowedType(parameter); signature.append(parameter.getName()).append(';');
                }
                assertAllowedType(method.getReturnType());
                current.add(signature.append("):").append(method.getReturnType().getName()).append(':')
                    .append(Modifier.isStatic(method.getModifiers()) ? "static" : "instance").toString());
            }
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(getClass().getResourceAsStream("/mineagenametag-api-v1.signatures"), StandardCharsets.UTF_8))) {
            String original;
            while ((original = reader.readLine()) != null) assertTrue(current.contains(original), "Released API method changed: " + original);
        }
        assertEquals(1, MineageNameTagAPI.getApiVersion());
    }
    private void assertAllowedType(Class<?> type) {
        assertTrue(type.isPrimitive() || type.getName().startsWith("java.") || type.getName().startsWith("org.bukkit.") || type.getName().startsWith("me.mineage.nametag.api."), type.getName());
    }

    @Test void entryPointUsesBukkitServicesForManagerAndPreviewWithoutAnEngineCast() {
        ServicesManager services = mock(ServicesManager.class); Player player = mock(Player.class);
        UnlimitedNameTagManager manager = mock(UnlimitedNameTagManager.class); NameTagPreview preview = mock(NameTagPreview.class);
        when(services.load(UnlimitedNameTagManager.class)).thenReturn(manager); when(services.load(NameTagPreview.class)).thenReturn(preview);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getServicesManager).thenReturn(services);
            assertSame(manager, MineageNameTagAPI.getNameTagManager()); MineageNameTagAPI.setNameTagPreview(player, true);
            verify(preview).setNameTagPreview(player, true);
        }
    }
}
