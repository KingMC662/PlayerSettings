package dev.bridge.psb;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.BroadcastMessageEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class BridgeListener implements Listener {

    private record CmdRule(String setting, String sub, int targetArg) {}

    private final PlayerSettingsBridge plugin;
    private final Map<String, List<CmdRule>> cmdRules = new HashMap<>();

    BridgeListener(PlayerSettingsBridge plugin) {
        this.plugin = plugin;
        loadRules();
    }

    void loadRules() {
        cmdRules.clear();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("command-rules");
        if (sec == null) return;
        for (String setting : sec.getKeys(false)) {
            ConfigurationSection r = sec.getConfigurationSection(setting);
            if (r == null) continue;
            String sub = r.getString("subcommand", "");
            int arg = r.getInt("target-arg", 0);
            for (String c : r.getStringList("commands")) {
                cmdRules.computeIfAbsent(c.toLowerCase(Locale.ROOT), k -> new ArrayList<>())
                        .add(new CmdRule(setting, (sub == null || sub.isEmpty()) ? null : sub, arg));
            }
        }
    }

    /** Public chat: players with the toggle OFF stop receiving public chat. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!plugin.getConfig().getBoolean("features.public-chat", true)) return;
        Player sender = e.getPlayer();
        e.viewers().removeIf(a -> a instanceof Player p && !p.equals(sender) && !Settings.isOn(p, "public_chat"));
    }

    /** Server broadcasts in chat. */
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBroadcast(BroadcastMessageEvent e) {
        if (!plugin.getConfig().getBoolean("features.chat-server-message", true)) return;
        e.getRecipients().removeIf(r -> r instanceof Player p && !Settings.isOn(p, "chat_server_message"));
    }

    /** /msg, /tpa, /tpahere, /pay, team invites, duels: refuse when the target turned it off. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        String msg = e.getMessage();
        if (msg.length() < 2) return;
        String[] parts = msg.substring(1).trim().split("\\s+");
        String label = parts[0].toLowerCase(Locale.ROOT);
        int colon = label.lastIndexOf(':');
        if (colon >= 0) label = label.substring(colon + 1);
        List<CmdRule> rules = cmdRules.get(label);
        if (rules == null) return;

        Player sender = e.getPlayer();
        if (sender.hasPermission("playersettingsbridge.bypass")) return;

        for (CmdRule r : rules) {
            int idx = 1;
            if (r.sub() != null) {
                if (parts.length < 2 || !parts[1].equalsIgnoreCase(r.sub())) continue;
                idx = 2;
            }
            idx += r.targetArg();
            if (parts.length <= idx) continue;
            Player target = Bukkit.getPlayerExact(parts[idx]);
            if (target == null || target.equals(sender)) continue;
            if (!Settings.isOn(target, r.setting())) {
                e.setCancelled(true);
                String text = plugin.getConfig().getString("messages.blocked",
                        "<red><player> has <setting> turned off.");
                sender.sendMessage(MiniMessage.miniMessage().deserialize(
                        text.replace("<player>", target.getName())
                            .replace("<setting>", r.setting().replace('_', ' '))));
                return;
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.forget(e.getPlayer().getUniqueId());
    }
}
