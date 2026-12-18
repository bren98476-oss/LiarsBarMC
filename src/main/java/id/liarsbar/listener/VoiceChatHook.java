package id.liarsbar.listener;

import id.liarsbar.core.ConfigManager;
import id.liarsbar.core.LiarsBarPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Integrasi Soft-Depend Simple Voice Chat (Fase 1.5):
 * - Pemain hidup di satu arena: mode PROXIMITY atau GROUP (configurable).
 * - Pemain gugur & penonton dipindahkan ke grup terisolasi agar tidak membocorkan informasi.
 * - Mendukung mode pidato (hanya owner yang terdengar di grup pidato bila diaktifkan).
 * - Seluruh grup lama dikembalikan saat game selesai atau pemain keluar.
 * - Aman tanpa error bila plugin voicechat tidak terpasang atau pemain tidak memakai mod.
 */
public class VoiceChatHook {

    private final LiarsBarPlugin plugin;
    private boolean hooked = false;
    private Object voicechatServerApi;
    private Object spectatorGroup;
    private final Map<String, Object> aliveArenaGroups = new ConcurrentHashMap<>();
    private final Map<UUID, Object> previousGroups = new ConcurrentHashMap<>();

    public VoiceChatHook(LiarsBarPlugin plugin) {
        this.plugin = plugin;
    }

    public void initialize() {
        if (!plugin.getConfigManager().isVoiceChatEnabled()) return;
        Plugin vcPlugin = Bukkit.getPluginManager().getPlugin("voicechat");
        if (vcPlugin == null || !vcPlugin.isEnabled()) return;

        try {
            ClassLoader vcLoader = vcPlugin.getClass().getClassLoader();
            Class<?> serviceClass = Class.forName("de.maxhenkel.voicechat.api.BukkitVoicechatService", true, vcLoader);
            Class<?> vcPluginInterface = Class.forName("de.maxhenkel.voicechat.api.VoicechatPlugin", true, vcLoader);

            Object service = Bukkit.getServicesManager().load(serviceClass);
            if (service == null) return;

            InvocationHandler handler = (proxy, method, args) -> {
                String name = method.getName();
                if ("getPluginId".equals(name)) return "liarsbar";
                if ("initialize".equals(name) && args != null && args.length == 1) {
                    onVoicechatApiReady(args[0], vcLoader);
                    return null;
                }
                return null;
            };

            Object proxyPlugin = Proxy.newProxyInstance(vcLoader, new Class<?>[]{vcPluginInterface}, handler);
            serviceClass.getMethod("registerPlugin", vcPluginInterface).invoke(service, proxyPlugin);
            this.hooked = true;
            plugin.getLogger().info("Integrasi Simple Voice Chat v2.1.0 berhasil diaktifkan!");
        } catch (Exception ex) {
            this.hooked = false;
            plugin.getLogger().log(Level.WARNING, "Simple Voice Chat terdeteksi tetapi gagal mengaitkan API: " + ex.getMessage());
        }
    }

    private void onVoicechatApiReady(Object apiInstance, ClassLoader vcLoader) {
        try {
            if (apiInstance.getClass().getSimpleName().contains("Server")
                    || hasMethod(apiInstance.getClass(), "groupBuilder")) {
                this.voicechatServerApi = apiInstance;
                this.spectatorGroup = createGroup(vcLoader, plugin.getConfigManager().getSpectatorGroupName(), "ISOLATED");
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Gagal menginisialisasi grup suara penonton: " + ex.getMessage());
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Object createGroup(ClassLoader vcLoader, String groupName, String groupTypeName) throws Exception {
        if (voicechatServerApi == null) return null;
        Object builder = voicechatServerApi.getClass().getMethod("groupBuilder").invoke(voicechatServerApi);
        builder.getClass().getMethod("setName", String.class).invoke(builder, groupName);
        builder.getClass().getMethod("setPersistent", boolean.class).invoke(builder, true);
        Class<?> groupTypeClass = Class.forName("de.maxhenkel.voicechat.api.Group$Type", true, vcLoader);
        Object typeEnum = Enum.valueOf((Class<Enum>) groupTypeClass, groupTypeName);
        builder.getClass().getMethod("setType", groupTypeClass).invoke(builder, typeEnum);
        return builder.getClass().getMethod("build").invoke(builder);
    }

    /**
     * Memasukkan pemain hidup ke channel meja (jika voice-chat.alive-mode = GROUP), atau proximity normal.
     */
    public void assignAlivePlayerChannel(Player player, String arenaName) {
        ConfigManager cfg = plugin.getConfigManager();
        if (!hooked || player == null || !cfg.isVoiceChatEnabled() || voicechatServerApi == null) return;
        if (!"GROUP".equalsIgnoreCase(cfg.getVoiceAliveMode())) {
            // PROXIMITY mode: pastikan tidak terjebak di grup spectator
            return;
        }
        try {
            Plugin vcPlugin = Bukkit.getPluginManager().getPlugin("voicechat");
            if (vcPlugin == null) return;
            Object arenaGroup = aliveArenaGroups.computeIfAbsent(arenaName.toLowerCase(), k -> {
                try {
                    return createGroup(vcPlugin.getClass().getClassLoader(), cfg.getVoiceAliveGroupPrefix() + k, "OPEN");
                } catch (Exception e) {
                    return null;
                }
            });
            if (arenaGroup != null) {
                moveToGroup(player, arenaGroup);
            }
        } catch (Exception ignored) {}
    }

    public void movePlayerToSpectatorChannel(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        if (!hooked || player == null || !cfg.isVoiceChatEnabled() || !cfg.isIsolateSpectators() || voicechatServerApi == null) return;
        try {
            if (spectatorGroup == null) {
                Plugin vcPlugin = Bukkit.getPluginManager().getPlugin("voicechat");
                if (vcPlugin != null) {
                    spectatorGroup = createGroup(vcPlugin.getClass().getClassLoader(), cfg.getSpectatorGroupName(), "ISOLATED");
                }
            }
            if (spectatorGroup != null) {
                moveToGroup(player, spectatorGroup);
            }
        } catch (Exception ignored) {}
    }

    public void enterSpeechMode(Player speaker, Collection<Player> audience) {
        if (!hooked || voicechatServerApi == null || !plugin.getConfigManager().isVoiceChatEnabled()) return;
        for (Player p : audience) {
            if (p != null && (speaker == null || !p.getUniqueId().equals(speaker.getUniqueId()))) {
                movePlayerToSpectatorChannel(p);
            }
        }
    }

    public void exitSpeechMode(Collection<Player> audience) {
        if (!hooked || voicechatServerApi == null) return;
        for (Player p : audience) {
            restorePlayerChannel(p);
        }
    }

    private void moveToGroup(Player player, Object targetGroup) throws Exception {
        Object connection = voicechatServerApi.getClass().getMethod("getConnectionOf", UUID.class)
                .invoke(voicechatServerApi, player.getUniqueId());
        if (connection == null) return;
        Object currentGroup = connection.getClass().getMethod("getGroup").invoke(connection);
        if (currentGroup != null && !currentGroup.equals(targetGroup)) {
            previousGroups.putIfAbsent(player.getUniqueId(), currentGroup);
        }
        invokeSetGroup(connection, targetGroup);
    }

    public void restorePlayerChannel(Player player) {
        if (!hooked || player == null || voicechatServerApi == null) return;
        Object prevGroup = previousGroups.remove(player.getUniqueId());
        try {
            Object connection = voicechatServerApi.getClass().getMethod("getConnectionOf", UUID.class)
                    .invoke(voicechatServerApi, player.getUniqueId());
            if (connection == null) return;
            invokeSetGroup(connection, prevGroup);
        } catch (Exception ignored) {}
    }

    private void invokeSetGroup(Object connection, Object group) throws Exception {
        for (Method m : connection.getClass().getMethods()) {
            if ("setGroup".equals(m.getName()) && m.getParameterCount() == 1) {
                m.invoke(connection, group);
                break;
            }
        }
    }

    private boolean hasMethod(Class<?> clazz, String methodName) {
        for (Method m : clazz.getMethods()) {
            if (m.getName().equals(methodName)) return true;
        }
        return false;
    }

    public boolean isHooked() { return hooked; }
}
