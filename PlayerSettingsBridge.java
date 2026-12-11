package dev.bridge.psb;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class PlayerSettingsBridge extends JavaPlugin {

    private final Set<UUID> hiddenMode = new HashSet<>();
    private final Map<UUID, Boolean> scoreboardState = new HashMap<>();
    private BridgeListener listener;
    private PacketFilter packetFilter;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!Settings.init()) {
            getLogger().severe("PlayerSettings not found or its API changed. Disabling.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        listener = new BridgeListener(this);
        getServer().getPluginManager().registerEvents(listener, this);

        if (getServer().getPluginManager().isPluginEnabled("ProtocolLib")) {
            packetFilter = new PacketFilter(this);
            packetFilter.register();
        } else {
            getLogger().warning("ProtocolLib missing: message and particle filtering is off.");
        }
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 40L, 20L);
        getLogger().info("PlayerSettingsBridge enabled.");
    }

    @Override
    public void onDisable() {
        if (packetFilter != null) packetFilter.unregister();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (hiddenMode.contains(p.getUniqueId())) {
                for (Player o : Bukkit.getOnlinePlayers()) p.showPlayer(this, o);
            }
        }
        hiddenMode.clear();
    }

    void forget(UUID id) {
        hiddenMode.remove(id);
        scoreboardState.remove(id);
    }

    private void tick() {
        boolean vis = getConfig().getBoolean("features.player-visibility", true);
        boolean sb = getConfig().getBoolean("features.scoreboard", true);
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            if (vis) {
                boolean wantHide = !Settings.isOn(p, "player_visibility");
                boolean has = hiddenMode.contains(id);
                if (wantHide && !has) {
                    for (Player o : Bukkit.getOnlinePlayers()) if (o != p) p.hidePlayer(this, o);
                    hiddenMode.add(id);
                } else if (!wantHide && has) {
                    for (Player o : Bukkit.getOnlinePlayers()) if (o != p) p.showPlayer(this, o);
                    hiddenMode.remove(id);
                } else if (wantHide) {
                    // players who joined after the toggle was switched off
                    for (Player o : Bukkit.getOnlinePlayers()) if (o != p && p.canSee(o)) p.hidePlayer(this, o);
                }
            }
            if (sb) {
                boolean on = Settings.isOn(p, "scoreboard");
                Boolean last = scoreboardState.get(id);
                if (last == null) {
                    if (!on) run("scoreboard.off-command", p);
                } else if (last != on) {
                    run(on ? "scoreboard.on-command" : "scoreboard.off-command", p);
                }
                scoreboardState.put(id, on);
            }
        }
    }

    private void run(String path, Player p) {
        String cmd = getConfig().getString(path, "");
        if (cmd == null || cmd.isBlank()) return;
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!s.hasPermission("playersettingsbridge.admin")) {
            s.sendMessage("No permission.");
            return true;
        }
        if (a.length > 0 && a[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            Settings.init();
            listener.loadRules();
            if (packetFilter != null) packetFilter.loadRules();
            s.sendMessage("PlayerSettingsBridge reloaded.");
            return true;
        }
        s.sendMessage("Usage: /psbridge reload");
        return true;
    }
}
