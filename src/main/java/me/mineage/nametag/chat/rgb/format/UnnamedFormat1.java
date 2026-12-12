// Derived from TAB 4.1.9 by NEZNAMY (Apache-2.0).
// Modified for MineageNameTag by DebuffPvP: isolated namespace and standalone adapters.
package me.mineage.nametag.chat.rgb.format;

import me.mineage.nametag.chat.EnumChatFormat;
import org.jetbrains.annotations.NotNull;

/**
 * Formatter for {@code &#RRGGBB}.
 */
public class UnnamedFormat1 implements RGBFormatter {

    private final String identifier = EnumChatFormat.COLOR_STRING + "#";

    @Override
    public @NotNull String reformat(@NotNull String text) {
        return text.contains(identifier) ? text.replace(identifier, "#") : text;
    }
}