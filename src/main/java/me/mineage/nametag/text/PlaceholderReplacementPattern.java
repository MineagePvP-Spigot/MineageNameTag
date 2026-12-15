// Derived from TAB 4.1.9 by NEZNAMY (Apache-2.0).
// Modified for MineageNameTag by DebuffPvP: isolated namespace and standalone adapters.
package me.mineage.nametag.text;

import java.util.*;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import lombok.Getter;
import me.mineage.nametag.chat.EnumChatFormat;
import org.jetbrains.annotations.NotNull;

/**
 * Placeholder replacement pattern class for placeholder output replacements
 * feature.
 */
public class PlaceholderReplacementPattern {

    /** Instance for empty map to only have a single instance */
    private static final PlaceholderReplacementPattern EMPTY = new PlaceholderReplacementPattern("", Collections.emptyMap());

    /**
     * Full replacement map with values colored and keys being duplicated,
     * once with and once without colors
     */
    private final Map<String, String> replacements = new HashMap<>();

    private static final Pattern TOKEN = Pattern.compile("%[^%]+%");
    private static final String NUMBER = "([+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?)";
    private static final Pattern RANGE = Pattern.compile(NUMBER + "\\s*[-~]\\s*" + NUMBER);

    // Exact matches win. When inclusive ranges share a boundary, the first configured range wins.
    private final List<Interval> numberIntervals = new ArrayList<>();

    private static final class Interval {
        final double min;
        final double max;
        final String output;

        Interval(Matcher match, String output) {
            this.min = Double.parseDouble(match.group(1));
            this.max = Double.parseDouble(match.group(2));
            this.output = output;
        }
    }

    /** Set of all used placeholders in replacement values */
    @Getter private final Set<String> nestedPlaceholders = new HashSet<>();

    /** Flag tracking if this replacement map is empty */
    private final boolean empty;

    /**
     * Constructs new instance from given replacement map from config
     *
     * @param   identifier
     *          placeholder identifier which this pattern belongs to
     * @param   map
     *          replacement map from config
     */
    private PlaceholderReplacementPattern(@NotNull String identifier, @NotNull Map<Object, Object> map) {
        empty = map.isEmpty();
        for (Entry<Object, Object> entry : map.entrySet()) {
            String key = String.valueOf(entry.getKey());
            String value = EnumChatFormat.color(String.valueOf(entry.getValue()).replace(identifier, "%value%"));
            replacements.put(EnumChatFormat.color(key), value);
            replacements.put(key, value);
            Matcher matcher = TOKEN.matcher(value);
            while (matcher.find()) nestedPlaceholders.add(matcher.group());
            nestedPlaceholders.remove("%value%"); //not a real placeholder
            //snakeyaml converts yes & no to booleans, making them not work when used without "
            if ("true".equals(key)) {
                replacements.put("yes", value);
                replacements.put("Yes", value);
            } else if ("false".equals(key)) {
                replacements.put("no", value);
                replacements.put("No", value);
            } else {
                Matcher interval = RANGE.matcher(key.trim());
                if (interval.matches()) numberIntervals.add(new Interval(interval, value));
            }
        }
    }

    /**
     * Finds replacement using provided output as well as applying
     * %value% placeholder for original output inside replacements.
     *
     * @param   output
     *          placeholder's output
     * @return  replacement or {@code output} if no pattern is matching
     */
    @NotNull
    public String findReplacement(@NotNull String output) {
        if (empty) return output;
        String replacement = findReplacement0(output);
        if (replacement.contains("%value%")) {
            replacement = replacement.replace("%value%", output);
        }
        return replacement;
    }

    /**
     * Internal method that returns value based on provided
     * placeholder output and configured replacements.
     *
     * @param   output
     *          placeholder's output
     * @return  replacement or {@code output} if no pattern is matching
     */
    @NotNull
    private String findReplacement0(@NotNull String output) {
        //exact output
        if (replacements.containsKey(output)) {
            return replacements.get(output);
        }
        
        //number interval
        if (!numberIntervals.isEmpty()) {  //not parsing number if no intervals are configured
            try {
                //supporting placeholders with fancy output using "," every 3 digits
                String cleanValue = output.contains(",") ? output.replace(",", "") : output;
                double value = Double.parseDouble(cleanValue);
                for (Interval range : numberIntervals) {
                    if (range.min <= value && value <= range.max) return range.output;
                }
            } catch (NumberFormatException e) {
                //placeholder output is not a number
            }
        }

        //else
        if (replacements.containsKey("else")) return replacements.get("else");
        
        //nothing was found
        return output;
    }

    /**
     * Returns new instance from given parameters.
     *
     * @param   identifier
     *          Placeholder identifier which this pattern belongs to
     * @param   map
     *          Replacement map from config
     * @return  New instance from given parameters
     */
    public static PlaceholderReplacementPattern create(@NotNull String identifier, @NotNull Map<Object, Object> map) {
        if (map.isEmpty()) return EMPTY;
        return new PlaceholderReplacementPattern(identifier, map);
    }
}