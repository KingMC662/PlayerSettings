package dev.bridge.psb;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Reads PlayerSettings toggles through reflection, so no compile-time dependency on its jar. */
final class Settings {
    private static Plugin ps;
    private static Class<?> settingCls;
    private static Method getDataManager;
    private static Method fromKey;
    private static Method isEnabled;
    private static final Map<String, Object> CACHE = new ConcurrentHashMap<>();

    private Settings() {}

    static boolean init() {
        try {
            ps = Bukkit.getPluginManager().getPlugin("PlayerSettings");
            if (ps == null) return false;
            ClassLoader cl = ps.getClass().getClassLoader();
            settingCls = cl.loadClass("dev.playersettings.model.Setting");
            Class<?> dmCls = cl.loadClass("dev.playersettings.data.DataManager");
            getDataManager = ps.getClass().getMethod("getDataManager");
            fromKey = settingCls.getMethod("fromKey", String.class);
            isEnabled = dmCls.getMethod("isEnabled", java.util.UUID.class, settingCls);
            CACHE.clear();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** True when the toggle is ON for the player. Unknown or failing lookups count as ON (fail-open). */
    static boolean isOn(Player p, String key) {
        try {
            Object s = CACHE.get(key);
            if (s == null) {
                s = fromKey.invoke(null, key);
                if (s == null) return true;
                CACHE.put(key, s);
            }
            Object dm = getDataManager.invoke(ps);
            if (dm == null) return true;
            return (boolean) isEnabled.invoke(dm, p.getUniqueId(), s);
        } catch (Throwable t) {
            return true;
        }
    }
}
