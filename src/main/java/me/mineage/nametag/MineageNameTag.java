package me.mineage.nametag;

import com.github.retrooper.packetevents.PacketEvents;
import me.mineage.nametag.api.UnlimitedNameTagManager;
import me.mineage.nametag.api.NameTagPreview;
import me.mineage.nametag.packet.EmbeddedPacketRuntime;
import me.mineage.nametag.packet.TeamController;
import me.mineage.nametag.config.*;
import me.mineage.nametag.engine.*;
import me.mineage.nametag.hook.*;
import me.mineage.nametag.text.Components;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import java.io.IOException;
import java.util.*;

/** Bukkit entry point for the independent unlimited nametag feature. */
public final class MineageNameTag extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final String ADMIN_PERMISSION = "mineage.admin";
    private static final String TOGGLE_PERMISSION = "mineagenametag.toggle";

    private NameTagConfiguration configuration;
    private Hooks hooks;
    private TabBridge tab;
    private NameTagEngine engine;
    private BukkitTask task;
    private MineageExpansion expansion;
    private int serverMinor;
    private EmbeddedPacketRuntime packetRuntime;
    private Throwable packetLoadFailure;
    public NameTagConfiguration configuration() { return configuration; }
    public Hooks hooks() { return hooks; }
    public TabBridge tab() { return tab; }
    public NameTagEngine engine() { return engine; }
    public int serverMinor() { return serverMinor; }

    @Override public void onLoad() {
        try {
            checkPlatform();
            packetRuntime = new EmbeddedPacketRuntime(this);
            packetRuntime.load();
        } catch (Exception | LinkageError ex) { packetLoadFailure = ex; }
    }
    private void checkPlatform() {
        if (Bukkit.getServer().getName().equalsIgnoreCase("Folia")) throw new IllegalStateException("This build uses the Bukkit scheduler. Use Spigot/Paper.");
        serverMinor = VersionSupport.requireSupported(Bukkit.getBukkitVersion());
    }
    @Override public void onEnable() {
        try {
            if (packetLoadFailure != null) throw new IllegalStateException("Bundled packet library failed to load: " + packetLoadFailure.getMessage(), packetLoadFailure);
            if (packetRuntime == null) throw new IllegalStateException("Packet runtime was not loaded");
            packetRuntime.initialize();
            configuration = readConfiguration(); hooks = new Hooks(this); tab = new TabBridge(this);
            Bukkit.getPluginManager().registerEvents(this, this);
            Objects.requireNonNull(getCommand("mineagenametag")).setExecutor(this);
            getCommand("mineagenametag").setTabCompleter(this);
            start();
            getLogger().info("MineageNameTag by DebuffPvP enabled. TAB integration: " + (tab.active() ? "active" : "standalone") + ".");
        } catch (Exception | LinkageError ex) {
            getLogger().severe("Cannot enable MineageNameTag: " + ex.getMessage());
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }
    private NameTagConfiguration readConfiguration() throws IOException, InvalidConfigurationException {
        org.bukkit.plugin.Plugin installedTab = Bukkit.getPluginManager().getPlugin("TAB");
        ConfigurationFiles configurationFiles = new ConfigurationFiles(getDataFolder(), installedTab != null && installedTab.isEnabled() ? installedTab.getDataFolder() : null);
        NameTagConfiguration result = configurationFiles.load();
        configurationFiles.warnings().forEach(getLogger()::warning);
        if (configurationFiles.lastBackup() != null) getLogger().info("Configuration files prepared. Previous files saved in " + configurationFiles.lastBackup());
        return result;
    }
    private void start() { start(null); }
    private void start(TeamController previousTeams) {
        tab.refresh(); engine = new NameTagEngine(this, configuration);
        if (previousTeams != null) engine.teams().copyExternalFrom(previousTeams);
        if (configuration.bool("debug", false)) getLogger().info("[debug] Server=" + Bukkit.getBukkitVersion() + "; supported=" + VersionSupport.SUPPORTED + "; dynamic-lines=" + configuration.dynamicLines + "; static-lines=" + configuration.staticLines.keySet() + "; TAB=" + tab.active());
        PacketEvents.getAPI().getEventManager().registerListener(engine.packets());
        for (Player player : Bukkit.getOnlinePlayers()) engine.join(player);
        Bukkit.getServicesManager().register(UnlimitedNameTagManager.class, engine, this, ServicePriority.Normal);
        // Preserve API v1 linkage for callers compiled before self-preview was removed.
        Bukkit.getServicesManager().register(NameTagPreview.class, (player, enabled) -> {}, this, ServicePriority.Normal);
        task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            try { engine.tick(); }
            catch (Exception ex) {
                getLogger().severe("Nametag update failed; disabling cleanly: " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
                ex.printStackTrace(); Bukkit.getPluginManager().disablePlugin(this);
            }
        }, 1L, 1L);
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            expansion = new MineageExpansion(this); expansion.register();
        }
    }
    private void stop() {
        if (task != null) { task.cancel(); task = null; }
        if (expansion != null) { expansion.unregister(); expansion = null; }
        Bukkit.getServicesManager().unregisterAll(this);
        if (engine != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(engine.packets());
            engine.unload(); engine = null;
        }
    }
    @Override public void onDisable() {
        try { stop(); }
        finally {
            if (packetRuntime != null) {
                try { packetRuntime.close(); }
                catch (Exception | LinkageError ex) { getLogger().warning("Packet runtime cleanup failed: " + ex.getMessage()); }
            }
        }
    }
    private void reloadPlugin(CommandSender sender) {
        NameTagConfiguration next;
        try {
            next = readConfiguration(); // Reject invalid config before removing current tags.
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException ex) {
            String message = "Config reload failed. " + ex.getMessage();
            sender.sendMessage("MineageNameTag: " + message);
            getLogger().warning(message);
            return;
        }
        TeamController previousTeams = engine == null ? null : engine.teams();
        stop(); configuration = next; start(previousTeams);
        sendConfigured(sender, configuration.text("messages.Reload", "MineageNameTag reloaded."));
    }
    @EventHandler(priority = EventPriority.MONITOR) public void join(PlayerJoinEvent event) { engine.join(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR) public void quit(PlayerQuitEvent event) { engine.quit(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR) public void world(PlayerChangedWorldEvent event) { engine.worldChange(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void sneak(PlayerToggleSneakEvent event) { engine.sneak(event.getPlayer(), event.isSneaking()); }
    @EventHandler(priority = EventPriority.MONITOR) public void respawn(PlayerRespawnEvent event) {
        Bukkit.getScheduler().runTask(this, () -> { if (engine != null) engine.worldChange(event.getPlayer()); });
    }
    @EventHandler(priority = EventPriority.MONITOR) public void pluginEnabled(PluginEnableEvent event) {
        if (event.getPlugin().getName().equals("TAB")) Bukkit.getScheduler().runTask(this, () -> { if (tab != null) tab.refresh(); });
    }
    private static void sendConfigured(CommandSender sender, String text) {
        if (!text.isEmpty()) sender.sendMessage(Components.legacy(text));
    }

    public void message(CommandSender player, String key) {
        sendConfigured(player, configuration.text("messages." + key, key));
    }
    private static boolean hasAccess(CommandSender sender, String permission) {
        return sender.isOp() || sender.hasPermission(permission);
    }
    private boolean deny(CommandSender sender) {
        sendConfigured(sender, configuration.text("messages.NoPermissions", "&cInsufficient Permission"));
        return true;
    }
    private boolean sendUsage(CommandSender sender, String usage) {
        String template = configuration.text("messages.IncorrectUsage", "%usage%");
        sendConfigured(sender, template.replace("%usage%", usage));
        return true;
    }
    private boolean sendUsage(CommandSender sender) {
        if (hasAccess(sender, ADMIN_PERMISSION)) {
            return sendUsage(sender, "/mineagenametag <toggle,reload>");
        }
        if (sender instanceof Player && hasAccess(sender, TOGGLE_PERMISSION)) {
            return sendUsage(sender, "/mnt toggle");
        }
        return deny(sender);
    }
    private static List<String> availableActions(CommandSender sender) {
        List<String> actions = new ArrayList<>();
        if (hasAccess(sender, ADMIN_PERMISSION)) actions.add("reload");
        if (sender instanceof Player && hasAccess(sender, TOGGLE_PERMISSION)) actions.add("toggle");
        return actions;
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) return sendUsage(sender);
        String action = args[0].toLowerCase(Locale.ROOT);
        try {
            if (action.equals("reload")) {
                if (!hasAccess(sender, ADMIN_PERMISSION)) return deny(sender);
                if (args.length != 1) return sendUsage(sender, "/" + label + " reload");
                reloadPlugin(sender);
            } else if (action.equals("toggle")) {
                if (!hasAccess(sender, TOGGLE_PERMISSION)) return deny(sender);
                if (args.length != 1) return sendUsage(sender, "/" + label + " toggle");
                if (!(sender instanceof Player)) { sender.sendMessage("Only players can use this command."); return true; }
                engine.toggleNameTagVisibilityView((Player) sender, true);
            } else return sendUsage(sender);
        } catch (Exception ex) { sender.sendMessage("MineageNameTag: " + ex.getMessage()); getLogger().warning("Command " + action + " failed: " + ex); }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return Collections.emptyList();
        List<String> options = availableActions(sender);
        String prefix = args[0].toLowerCase(Locale.ROOT);
        options.removeIf(action -> !action.startsWith(prefix));
        return options;
    }
}
