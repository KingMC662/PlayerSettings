package dev.bridge.psb;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedParticle;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Drops chat / action bar messages and particles per player, based on PlayerSettings toggles. */
final class PacketFilter {

    private record Rule(String setting, boolean chat, boolean actionbar, Pattern pattern) {}

    private final PlayerSettingsBridge plugin;
    private final List<Rule> rules = new ArrayList<>();
    private final Map<String, Set<String>> particleRules = new HashMap<>();
    private boolean hotbarBlockAll;
    private boolean particleBroken;
    private PacketAdapter chatAdapter;
    private PacketAdapter particleAdapter;

    PacketFilter(PlayerSettingsBridge plugin) {
        this.plugin = plugin;
    }

    void loadRules() {
        rules.clear();
        particleRules.clear();
        hotbarBlockAll = plugin.getConfig().getBoolean("features.hotbar-block-all", true);

        for (Map<?, ?> m : plugin.getConfig().getMapList("message-rules")) {
            String setting = String.valueOf(m.get("setting"));
            String where = String.valueOf(m.get("where")).toLowerCase();
            String regex = String.valueOf(m.get("regex"));
            try {
                rules.add(new Rule(setting,
                        where.equals("chat") || where.equals("both"),
                        where.equals("actionbar") || where.equals("both"),
                        Pattern.compile(regex)));
            } catch (PatternSyntaxException ex) {
                plugin.getLogger().warning("Bad regex for " + setting + ": " + ex.getMessage());
            }
        }
        ConfigurationSection ps = plugin.getConfig().getConfigurationSection("particle-rules");
        if (ps != null) {
            for (String key : ps.getKeys(false)) {
                particleRules.put(key, new HashSet<>(ps.getStringList(key)));
            }
        }
    }

    void register() {
        loadRules();
        ProtocolManager pm = ProtocolLibrary.getProtocolManager();

        chatAdapter = new PacketAdapter(plugin, ListenerPriority.HIGH, PacketType.Play.Server.SYSTEM_CHAT) {
            @Override
            public void onPacketSending(PacketEvent e) {
                handleChat(e);
            }
        };
        pm.addPacketListener(chatAdapter);

        particleAdapter = new PacketAdapter(plugin, ListenerPriority.HIGH, PacketType.Play.Server.WORLD_PARTICLES) {
            @Override
            public void onPacketSending(PacketEvent e) {
                handleParticle(e);
            }
        };
        pm.addPacketListener(particleAdapter);
    }

    void unregister() {
        ProtocolManager pm = ProtocolLibrary.getProtocolManager();
        if (chatAdapter != null) pm.removePacketListener(chatAdapter);
        if (particleAdapter != null) pm.removePacketListener(particleAdapter);
    }

    private void handleChat(PacketEvent e) {
        Player p = e.getPlayer();
        if (p == null) return;
        try {
            PacketContainer pkt = e.getPacket();
            Boolean ov = pkt.getBooleans().readSafely(0);
            boolean overlay = ov != null && ov;
            String text = plain(pkt);
            if (text == null) return;

            for (Rule r : rules) {
                if (overlay ? !r.actionbar() : !r.chat()) continue;
                if (r.pattern().matcher(text).find() && !Settings.isOn(p, r.setting())) {
                    e.setCancelled(true);
                    return;
                }
            }
            if (overlay && hotbarBlockAll && !Settings.isOn(p, "hotbar_server_message")) {
                e.setCancelled(true);
            }
        } catch (Throwable ignored) {
            // never break the player's connection because of a filter
        }
    }

    private void handleParticle(PacketEvent e) {
        if (particleBroken || particleRules.isEmpty()) return;
        Player p = e.getPlayer();
        if (p == null) return;
        try {
            WrappedParticle<?> wp = e.getPacket().getNewParticles().readSafely(0);
            if (wp == null) return;
            String name = wp.getParticle().name();
            for (Map.Entry<String, Set<String>> en : particleRules.entrySet()) {
                if (en.getValue().contains(name) && !Settings.isOn(p, en.getKey())) {
                    e.setCancelled(true);
                    return;
                }
            }
        } catch (Throwable t) {
            particleBroken = true;
            plugin.getLogger().warning("Particle filtering not supported on this server: " + t);
        }
    }

    private String plain(PacketContainer pkt) {
        String json = null;
        try {
            WrappedChatComponent c = pkt.getChatComponents().readSafely(0);
            if (c != null) json = c.getJson();
        } catch (Throwable ignored) { }
        if (json == null) {
            try { json = pkt.getStrings().readSafely(0); } catch (Throwable ignored) { }
        }
        if (json == null) return null;
        try {
            StringBuilder sb = new StringBuilder();
            flatten(JsonParser.parseString(json), sb);
            return sb.toString().replaceAll("§.", "");
        } catch (Exception ex) {
            return json;
        }
    }

    private void flatten(JsonElement el, StringBuilder sb) {
        if (el == null || el.isJsonNull()) return;
        if (el.isJsonPrimitive()) { sb.append(el.getAsString()); return; }
        if (el.isJsonArray()) { for (JsonElement x : el.getAsJsonArray()) flatten(x, sb); return; }
        JsonObject o = el.getAsJsonObject();
        if (o.has("text")) flatten(o.get("text"), sb);
        if (o.has("with")) flatten(o.get("with"), sb);
        if (o.has("extra")) flatten(o.get("extra"), sb);
    }
}
