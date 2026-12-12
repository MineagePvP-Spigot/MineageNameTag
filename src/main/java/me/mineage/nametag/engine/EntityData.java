package me.mineage.nametag.engine;

/** Transport-neutral metadata requested by the original armor-stand code. */
public final class EntityData {
    public final byte flags;
    public final String name;
    public final boolean visible;
    public EntityData(byte flags, String name, boolean visible) { this.flags = flags; this.name = name; this.visible = visible; }
}
