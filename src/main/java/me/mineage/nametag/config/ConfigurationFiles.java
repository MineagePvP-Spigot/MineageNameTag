package me.mineage.nametag.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** One local config, with validated migration and retirement of earlier companion files. */
public final class ConfigurationFiles {
    static final int CURRENT_LAYOUT = 2;
    static final String MAIN_CONFIG = "MineageNameTag/config.yml";
    static final String LAYOUT_MARKER = ".single-config";
    private static final List<String> SECTIONS = Arrays.asList("groups", "users", "animations", "messages");
    private final Path folder;
    private final File tabFolder;
    private Path lastBackup;
    private boolean usingTabSettings;
    private List<String> warnings = Collections.emptyList();

    public ConfigurationFiles(File folder) { this(folder, null); }
    public ConfigurationFiles(File folder, File tabFolder) { this.folder = folder.toPath(); this.tabFolder = tabFolder; }
    public Path lastBackup() { return lastBackup; }
    public boolean usingTabSettings() { return usingTabSettings; }
    public List<String> warnings() { return warnings; }

    /** Reads and validates all inputs before replacing config.yml or retiring legacy files. */
    public NameTagConfiguration load() throws IOException, InvalidConfigurationException {
        lastBackup = null;
        warnings = Collections.emptyList();
        String mainText = textOrDefault("config.yml");
        YamlConfiguration main = parse(mainText, MAIN_CONFIG);
        boolean currentLayout = currentLayout(main);
        List<String> retired = new ArrayList<>();
        YamlConfiguration combined = parse(mainText, MAIN_CONFIG);
        for (String section : SECTIONS) {
            String filename = section + ".yml";
            ConfigurationSection embedded = main.getConfigurationSection(section);
            if (main.contains(section) && embedded == null) throw new InvalidConfigurationException(MAIN_CONFIG + ": " + section + " must be a YAML mapping");
            if (!Files.exists(folder.resolve(filename), LinkOption.NOFOLLOW_LINKS)) continue;
            YamlConfiguration old = parse(textOrDefault(filename), "MineageNameTag/" + filename);
            Map<String, Object> merged = currentLayout ? values(embedded) : values(old);
            // The former five-file layout gave standalone entries precedence. Once
            // migrated, explicit config.yml entries win if an old file is reintroduced.
            fillMissing(merged, currentLayout ? values(old) : values(embedded));
            combined.set(section, merged); retired.add(filename);
        }
        ConfigValidation.validateLocal(main, MAIN_CONFIG);
        combined = parse(combined.saveToString(), "combined nametag configuration");
        SharedTabSettings.Prepared settings = SharedTabSettings.prepare(combined, tabFolder, currentLayout);
        NameTagConfiguration result = new NameTagConfiguration(settings.effective, settings.runtimeLocal); // Validate before any writes.
        boolean changed = !values(settings.local).equals(values(main));
        if (changed || !retired.isEmpty() || !Files.exists(folder.resolve("config.yml")) || !Files.exists(folder.resolve(LAYOUT_MARKER)))
            lastBackup = commit(changed || !retired.isEmpty() ? withHeader(settings.local) : mainText, retired);
        usingTabSettings = settings.fromTab;
        warnings = Collections.unmodifiableList(ConfigValidation.warnings(main, result.properties, MAIN_CONFIG));
        return result;
    }

    /** Effective standalone defaults; only config.yml is generated. */
    public static YamlConfiguration defaults() throws IOException, InvalidConfigurationException {
        YamlConfiguration main = parse(resource("config.yml"), "config.yml defaults");
        return SharedTabSettings.prepare(main, null, true).effective;
    }
    private boolean currentLayout(YamlConfiguration main) throws IOException {
        Path marker = folder.resolve(LAYOUT_MARKER);
        if (Files.exists(marker, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)) throw new IOException(LAYOUT_MARKER + " is not a regular migration marker");
            return true;
        }
        // Read the retired key once for compatibility with already-migrated older releases.
        return main.getInt("config-version", 0) >= CURRENT_LAYOUT;
    }
    private String textOrDefault(String filename) throws IOException {
        Path path = folder.resolve(filename);
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return resource(filename);
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException(filename + " is not a regular configuration file");
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }
    private static String resource(String filename) throws IOException {
        try (InputStream input = ConfigurationFiles.class.getResourceAsStream("/" + filename)) {
            if (input == null) throw new FileNotFoundException("Missing bundled configuration " + filename);
            ByteArrayOutputStream output = new ByteArrayOutputStream(); byte[] buffer = new byte[4096]; int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
    static YamlConfiguration parse(String text, String source) throws InvalidConfigurationException {
        YamlConfiguration result = new YamlConfiguration();
        try { result.loadFromString(text); }
        catch (InvalidConfigurationException ex) {
            throw new InvalidConfigurationException(source + describeYamlProblem(ex), ex);
        }
        return result;
    }
    private static String describeYamlProblem(InvalidConfigurationException failure) {
        for (Throwable cause = failure.getCause(); cause != null; cause = cause.getCause()) {
            if (!(cause instanceof MarkedYAMLException)) continue;
            MarkedYAMLException error = (MarkedYAMLException) cause;
            Mark mark = error.getProblemMark();
            if (mark == null) mark = error.getContextMark();
            String location = mark == null ? "" : " at line " + (mark.getLine() + 1) + ", column " + (mark.getColumn() + 1);
            String problem = error.getProblem();
            return location + ": " + (problem == null ? "invalid YAML" : problem);
        }
        String message = failure.getMessage();
        return ": " + (message == null ? "invalid YAML" : message);
    }
    static YamlConfiguration fromMap(Map<String, Object> values) throws InvalidConfigurationException {
        YamlConfiguration result = new YamlConfiguration();
        result.options().pathSeparator('\u0000');
        values.forEach(result::set);
        return parse(result.saveToString(), "nametag formats");
    }
    static Map<String, Object> values(ConfigurationSection section) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (section != null) section.getValues(false).forEach((key, value) -> result.put(key, plain(value)));
        return result;
    }
    static Object plain(Object value) {
        if (value instanceof ConfigurationSection) return values((ConfigurationSection) value);
        if (value instanceof Map) {
            Map<Object, Object> result = new LinkedHashMap<>();
            ((Map<?, ?>) value).forEach((key, child) -> result.put(key, plain(child))); return result;
        }
        if (value instanceof List) {
            List<Object> result = new ArrayList<>(); for (Object child : (List<?>) value) result.add(plain(child)); return result;
        }
        return value;
    }
    @SuppressWarnings("unchecked")
    private static boolean fillMissing(Map<String, Object> target, Map<String, Object> source) {
        boolean changed = false;
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            if (!target.containsKey(entry.getKey())) { target.put(entry.getKey(), entry.getValue()); changed = true; }
            else if (target.get(entry.getKey()) instanceof Map && entry.getValue() instanceof Map)
                changed |= fillMissing((Map<String, Object>) target.get(entry.getKey()), (Map<String, Object>) entry.getValue());
        }
        return changed;
    }
    private static String withHeader(YamlConfiguration yaml) throws IOException, InvalidConfigurationException {
        yaml.options().header(parse(resource("config.yml"), "config.yml defaults").options().header());
        return yaml.saveToString();
    }

    /** Stages all writes, snapshots existing files, then rolls back any incomplete replacement. */
    private Path commit(String mainText, List<String> retired) throws IOException {
        Files.createDirectories(folder);
        List<String> filenames = new ArrayList<>();
        for (String section : SECTIONS) filenames.add(section + ".yml"); filenames.add("config.yml"); filenames.add(LAYOUT_MARKER);
        Set<String> existing = new LinkedHashSet<>();
        for (String name : filenames) if (Files.exists(folder.resolve(name), LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(folder.resolve(name), LinkOption.NOFOLLOW_LINKS)) throw new IOException(name + " is not a regular configuration file");
            existing.add(name);
        }
        Path stage = Files.createTempDirectory(folder, ".config-stage-");
        Path backup = null;
        List<String> replaced = new ArrayList<>();
        try {
            Files.write(stage.resolve("config.yml"), mainText.getBytes(StandardCharsets.UTF_8));
            Files.write(stage.resolve(LAYOUT_MARKER), new byte[0]);
            if (!existing.isEmpty()) {
                Path backups = folder.resolve("backups"); Files.createDirectories(backups);
                backup = Files.createTempDirectory(backups, "before-single-config-" + System.currentTimeMillis() + "-");
                for (String name : existing) Files.copy(folder.resolve(name), backup.resolve(name));
            }
            move(stage.resolve("config.yml"), folder.resolve("config.yml")); replaced.add("config.yml");
            if (!existing.contains(LAYOUT_MARKER)) {
                move(stage.resolve(LAYOUT_MARKER), folder.resolve(LAYOUT_MARKER)); replaced.add(LAYOUT_MARKER);
            }
            for (String name : retired) { Files.delete(folder.resolve(name)); replaced.add(name); }
        } catch (IOException ex) {
            Collections.reverse(replaced);
            for (String name : replaced) {
                try {
                    if (existing.contains(name)) { Files.copy(backup.resolve(name), stage.resolve(name)); move(stage.resolve(name), folder.resolve(name)); }
                    else Files.deleteIfExists(folder.resolve(name));
                } catch (IOException rollback) { ex.addSuppressed(rollback); }
            }
            throw ex;
        } finally {
            // Leftover staging files do not affect active configuration; retain backups permanently.
            for (String name : filenames) try { Files.deleteIfExists(stage.resolve(name)); } catch (IOException ignored) {}
            try { Files.deleteIfExists(stage); } catch (IOException ignored) {}
        }
        return backup;
    }
    private static void move(Path source, Path target) throws IOException {
        try { Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException ex) { Files.move(source, target, StandardCopyOption.REPLACE_EXISTING); }
    }
}
