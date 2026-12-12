package me.mineage.nametag.text;

import me.mineage.nametag.chat.*;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/** Converts the preserved TAB color/gradient parser to PacketEvents components. */
public final class Components {
    private Components() {}
    public static Component parse(String raw) { return convert(TabComponent.fromColoredText(raw)); }
    private static Component convert(TabComponent source) {
        if (source instanceof SimpleComponent) return Component.text(source.toRawText());
        StructuredComponent structured = (StructuredComponent) source;
        ChatModifier style = structured.getModifier();
        Component result = Component.text(structured.getText());
        if (style.getColor() != null) result = result.color(TextColor.color(style.getColor().getRed(), style.getColor().getGreen(), style.getColor().getBlue()));
        result = result.decoration(TextDecoration.BOLD, style.isBold()).decoration(TextDecoration.ITALIC, style.isItalic())
            .decoration(TextDecoration.OBFUSCATED, style.isObfuscated()).decoration(TextDecoration.STRIKETHROUGH, style.isStrikethrough())
            .decoration(TextDecoration.UNDERLINED, style.isUnderlined());
        if (style.getFont() != null) result = result.font(Key.key(style.getFont()));
        for (TabComponent extra : structured.getExtra()) result = result.append(convert(extra));
        return result;
    }
    public static String legacy(String raw) { return TabComponent.fromColoredText(raw).toLegacyText(); }
    public static boolean visiblyEmpty(String raw) { return TabComponent.fromColoredText(raw).toRawText().trim().isEmpty(); }
}
