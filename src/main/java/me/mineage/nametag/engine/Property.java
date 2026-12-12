package me.mineage.nametag.engine;

import me.mineage.nametag.text.TextResolver;

/** Preserves original/configured values separately from temporary API values. */
public final class Property {
    private final NameTagPlayer owner;
    private final TextResolver resolver;
    private String original, temporary, current = "";
    public Property(NameTagPlayer owner, TextResolver resolver, String original) { this.owner = owner; this.resolver = resolver; this.original = original; update(); }
    public boolean update() {
        String value = getFormat(owner); boolean changed = !value.equals(current); current = value; return changed;
    }
    public String getFormat(NameTagPlayer viewer) { return resolver.resolve(owner.getPlayer(), viewer.getPlayer(), getCurrentRawValue()); }
    public String get() { return current; }
    public String getCurrentRawValue() { return temporary == null ? original : temporary; }
    public String getOriginalRawValue() { return original; }
    public String getTemporaryValue() { return temporary; }
    public void setOriginal(String value) { original = value == null ? "" : value; }
    public void setTemporaryValue(String value) { temporary = value; }
    public boolean isRelational() { return getCurrentRawValue().contains("%rel_") || getCurrentRawValue().contains("%condition:"); }
}
