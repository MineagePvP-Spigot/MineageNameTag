// Derived from TAB 4.1.9 Condition and its numeric/string helpers (Apache-2.0).
// Modified for MineageNameTag: standalone config and player/relational resolver.
package me.mineage.nametag.text;

import me.mineage.nametag.config.NameTagConfiguration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.regex.Pattern;

public final class Conditions {
    private static final String[] OPERATORS = {">=", ">", "<=", "<-", "<", "|-", "-|", "!=", "="};
    private static final Pattern OR = Pattern.compile("(?<!-)\\|(?!-)");
    private final NameTagConfiguration config;
    private final TextResolver resolver;
    public Conditions(NameTagConfiguration config, TextResolver resolver) { this.config = config; this.resolver = resolver; }
    /** Validate both sides of each branch without needing an online player. */
    public static void validate(NameTagConfiguration config, String path) {
        String expression = config.text(path, "");
        try {
            new Conditions(config, null).isMet(expression, null, null, 0);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("config.yml: " + path + " " + ex.getMessage(), ex);
        }
    }
    public boolean isMet(String condition, Player owner, Player viewer) { return isMet(condition, owner, viewer, 0); }
    private boolean isMet(String condition, Player owner, Player viewer, int depth) {
        if (condition == null || condition.isEmpty() || condition.equals("false")) return false;
        if (condition.equals("true")) return true;
        boolean validating = resolver == null;
        if (depth > 16) {
            if (validating) throw new IllegalArgumentException("contains cyclic or deeply nested conditions");
            return false;
        }
        ConfigurationSection named = config.yaml.getConfigurationSection("conditions." + condition);
        if (named != null) {
            boolean and = !named.getString("type", "AND").equalsIgnoreCase("OR");
            for (String sub : named.getStringList("conditions")) {
                boolean met = isMet(sub, owner, viewer, depth + 1);
                if (!validating && and && !met) return false;
                if (!validating && !and && met) return true;
            }
            return and;
        }
        if (condition.contains(";")) {
            for (String sub : condition.split(";", -1)) if (!isMet(sub, owner, viewer, depth + 1) && !validating) return false;
            return true;
        }
        String[] or = OR.split(condition, -1);
        if (or.length > 1) {
            for (String sub : or) if (isMet(sub, owner, viewer, depth + 1) && !validating) return true;
            return false;
        }
        if (condition.startsWith("permission:")) return validating || resolver.permission(owner, condition.substring(11));
        for (String op : OPERATORS) {
            int index = condition.indexOf(op); if (index < 0) continue;
            if (validating) return true;
            String left = resolver.resolve(owner, viewer, condition.substring(0, index));
            String right = resolver.resolve(owner, viewer, condition.substring(index + op.length()));
            switch (op) {
                case "=": return left.equals(right);
                case "!=": return !left.equals(right);
                case "<-": return left.contains(right);
                case "|-": return left.startsWith(right);
                case "-|": return left.endsWith(right);
                default:
                    try {
                        double l = Double.parseDouble(left), r = Double.parseDouble(right);
                        switch (op) { case ">=": return l >= r; case ">": return l > r; case "<=": return l <= r; default: return l < r; }
                    } catch (NumberFormatException ex) { return false; }
            }
        }
        throw new IllegalArgumentException("Unknown TAB condition expression: " + condition);
    }
    public String text(String name, Player owner, Player viewer) {
        ConfigurationSection condition = config.yaml.getConfigurationSection("conditions." + name);
        if (condition == null) return "%condition:" + name + "%";
        boolean met = isMet(name, owner, viewer);
        // Bukkit's YAML 1.1 parser converts unquoted yes/no keys to true/false.
        return condition.getString(met ? "yes" : "no", condition.getString(Boolean.toString(met), ""));
    }
}
