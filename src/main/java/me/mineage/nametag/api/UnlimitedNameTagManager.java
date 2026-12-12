// SPDX-License-Identifier: Apache-2.0
// Derived from TAB 4.1.9 by NEZNAMY (Apache-2.0).
// Modified for MineageNameTag by DebuffPvP: isolated namespace and standalone adapters.
package me.mineage.nametag.api;

import java.util.List;

import lombok.NonNull;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Interface for manipulating player name tags.
 * <p>
 * Instance can be obtained using {@link MineageNameTagAPI#getNameTagManager()}.
 * Call API methods from the Bukkit server thread.
 */
@SuppressWarnings("unused") // API class
public interface UnlimitedNameTagManager extends NameTagManager {

    /**
     * Disables armor stands of specified player and displays vanilla name tags instead.
     *
     * @param   player
     *          Player to disable armor stands of
     * @see     #enableArmorStands(Player)
     * @see     #hasDisabledArmorStands(Player)
     */
    void disableArmorStands(@NonNull Player player);

    /**
     * Enabled back armor stands of player, who was disabled previously using
     * {@link #disableArmorStands(Player)}.
     *
     * @param   player
     *          Player to enable back
     * @see     #disableArmorStands(Player)
     * @see     #hasDisabledArmorStands(Player)
     */
    void enableArmorStands(@NonNull Player player);

    /**
     * Returns {@code true} if player has armor stands disabled using
     * {@link #disableArmorStands(Player)}, {@code false} otherwise.
     *
     * @param   player
     *          Player to check
     * @return  {@code true} if disabled, {@code false} if not.
     * @see     #disableArmorStands(Player)
     * @see     #enableArmorStands(Player)
     */
    boolean hasDisabledArmorStands(@NonNull Player player);

    /**
     * Changes name to specified value. Set to {@code null} to
     * reset back to original value.
     *
     * @param   player
     *          Player to change name of
     * @param   customName
     *          New name, or {@code null} to reset to original value
     */
    void setName(@NonNull Player player, @Nullable String customName);

    /**
     * Changes line to specified value. Set to {@code null} to reset back to original value.
     *
     * @param   player
     *          Player to change line of
     * @param   line
     *          Name of defined line
     * @param   value
     *          Value to use, or {@code null} to reset back to original value
     * @see     #getDefinedLines()
     */
    void setLine(@NonNull Player player, @NonNull String line, @Nullable String value);

    /**
     * Returns custom name value set using {@link #setName(Player, String)}.
     *
     * @param   player
     *          Player to check
     * @return  Custom name set previously or {@code null} if not set
     * @see     #setName(Player, String)
     */
    @Nullable String getCustomName(@NonNull Player player);

    /**
     * Returns custom line value set using {@link #setLine(Player, String, String)}.
     *
     * @param   player
     *          Player to check
     * @param   line
     *          Defined line
     * @return  Custom name set previously or {@code null} if not set
     * @see     #setName(Player, String)
     * @see     #getDefinedLines()
     */
    @Nullable String getCustomLineValue(@NonNull Player player, @NonNull String line);

    /**
     * Returns original name value configured in files.
     *
     * @param   player
     *          Player to check
     * @return  Original configured name
     * @see     #setName(Player, String)
     */
    @NotNull String getOriginalName(@NonNull Player player);

    /**
     * Returns original line value configured in files.
     *
     * @param   player
     *          Player to check
     * @param   line
     *          Line name
     * @return  Original configured line
     * @see     #setLine(Player, String, String)
     */
    @NotNull String getOriginalLineValue(@NonNull Player player, @NonNull String line);

    /**
     * Returns list of all defined lines in config, both static and dynamic lines.
     *
     * @return  List of all defined lines in config
     */
    @NotNull List<String> getDefinedLines();
}
