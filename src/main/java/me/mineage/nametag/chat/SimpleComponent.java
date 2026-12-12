// Derived from TAB 4.1.9 by NEZNAMY (Apache-2.0).
// Modified for MineageNameTag by DebuffPvP: isolated namespace and standalone adapters.
package me.mineage.nametag.chat;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * Simple component with only text using legacy colors and nothing else.
 */
@Getter
@RequiredArgsConstructor
public class SimpleComponent extends TabComponent {

    @NotNull
    private final String text;

    @Override
    @NotNull
    public String toLegacyText() {
        return text;
    }

    @Override
    @NotNull
    public String toRawText() {
        return text;
    }

}
