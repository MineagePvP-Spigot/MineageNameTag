// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 DebuffPvP
package me.mineage.nametag.api;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Entry point for the extracted feature; no dependency on TAB's removed API. */
public final class MineageNameTagAPI {
    private MineageNameTagAPI() {}
    /** Version of the public integration contract, independent of implementation releases. */
    public static int getApiVersion() { return 1; }
    public static UnlimitedNameTagManager getNameTagManager() {
        UnlimitedNameTagManager manager = Bukkit.getServicesManager().load(UnlimitedNameTagManager.class);
        if (manager == null) throw new IllegalStateException("MineageNameTag is not enabled");
        return manager;
    }
    /** @deprecated Self-preview was removed. This method has no effect with the built-in service. */
    @Deprecated
    public static void setNameTagPreview(Player player, boolean enabled) {
        NameTagPreview preview = Bukkit.getServicesManager().load(NameTagPreview.class);
        if (preview == null) throw new IllegalStateException("MineageNameTag is not enabled");
        preview.setNameTagPreview(player, enabled);
    }
}
