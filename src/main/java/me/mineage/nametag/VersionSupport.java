package me.mineage.nametag;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Explicit server/client version policy requested for MineageNameTag. */
public final class VersionSupport {
    public static final String SUPPORTED = "1.8.x and 1.12.x";
    private static final Pattern RELEASE = Pattern.compile("^1\\.(\\d+)(?:\\.\\d+)?(?:[-/ ].*)?$");
    private VersionSupport() {}

    public static int minor(String release) {
        if (release == null) return -1;
        Matcher match = RELEASE.matcher(release);
        if (!match.matches()) return -1;
        try { return Integer.parseInt(match.group(1)); }
        catch (NumberFormatException ignored) { return -1; }
    }

    public static boolean supportsMinor(int minor) {
        return minor == 8 || minor == 12;
    }

    public static int requireSupported(String release) {
        int minor = minor(release);
        if (!supportsMinor(minor)) throw new IllegalStateException("Unsupported Minecraft version " + release + ". MineageNameTag supports " + SUPPORTED + ".");
        return minor;
    }
}
