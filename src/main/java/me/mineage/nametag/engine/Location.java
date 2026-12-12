package me.mineage.nametag.engine;

/** Immutable packet position/delta. */
public final class Location {
    private final double x, y, z;
    public Location(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
}
