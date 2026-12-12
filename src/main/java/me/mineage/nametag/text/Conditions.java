// Derived from TAB 4.1.9 Condition and its numeric/string helpers (Apache-2.0).
// Modified for MineageNameTag: standalone config and player/relational resolver.
package me.mineage.nametag.text;

import me.mineage.nametag.config.NameTagConfiguration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import java.util.*;

public final class Conditions {
    private static final String[] OPERATORS = {">=", ">", "<=", "<-", "<", "|-", "-|", "!=", "="};
    private final NameTagConfiguration config;
    private final TextResolver resolver;
    public Conditions(NameTagConfiguration config, TextResolver resolver) { this.config = config; this.resolver = resolver; }
    public boolean isMet(String condition, Player owner, Player viewer) { return isMet(condition, owner, viewer, 0); }
    private boolean isMet(String condition, Player owner, Player viewer, int depth) {
        if (condition == null || condition.isEmpty() || condition.equals("false")) return false;
        if (condition.equals("true")) return true;
        if (depth > 16) return false;
        ConfigurationSection named = config.yaml.getConfigurationSection("conditions." + condition);
        if (named != null) {
            boolean and = !named.getString("type", "AND").equalsIgnoreCase("OR");
            for (String sub : named.getStringList("conditions")) {
                boolean met = isMet(sub, owner, viewer, depth + 1);
                if (and && !met) return false;
                if (!and && met) return true;
            }
            return and;
        }
        if (condition.contains(";")) {
            for (String sub : condition.split(";", -1)) if (!isMet(sub, owner, viewer, depth + 1)) return false;
            return true;
        }
        String[] or = condition.split("(?<!-)\\|(?!-)", -1);
        if (or.length > 1) {
            for (String sub : or) if (isMet(sub, owner, viewer, depth + 1)) return true;
            return false;
        }
        if (condition.startsWith("permission:")) return resolver.permission(owner, condition.substring(11));
        for (String op : OPERATORS) {
            int index = condition.indexOf(op); if (index < 0) continue;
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
