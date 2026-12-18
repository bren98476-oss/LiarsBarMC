package id.liarsbar.input;

import id.liarsbar.core.LiarsBarPlugin;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Pengelola pemetaan tombol kustom per pemain (keybinds.yml), deteksi konflik per konteks,
 * debounce input (150-250ms), format prompt <key:...>, serta rotasi frasa cepat.
 */
public class KeybindManager {

    public static class PlayerKeyProfile {
        private KeybindPreset preset;
        private final Map<GameAction, InputTrigger> bindings = new EnumMap<>(GameAction.class);

        public PlayerKeyProfile(KeybindPreset preset) {
            this.preset = preset == null ? KeybindPreset.PEMULA : preset;
            this.bindings.putAll(this.preset.createDefaultMap());
        }

        public KeybindPreset getPreset() { return preset; }
        public void setPreset(KeybindPreset preset) { this.preset = preset; }
        public InputTrigger getTrigger(GameAction action) { return bindings.get(action); }
        public Map<GameAction, InputTrigger> getBindings() { return bindings; }

        /**
         * Memeriksa apakah memasang trigger ke targetAction berkonflik dengan aksi lain pada konteks sama.
         * @return GameAction yang bentrok, atau null jika aman.
         */
        public GameAction findConflict(GameAction targetAction, InputTrigger trigger) {
            if (targetAction == null || trigger == null) return null;
            for (Map.Entry<GameAction, InputTrigger> e : bindings.entrySet()) {
                GameAction existing = e.getKey();
                if (existing == targetAction) continue;
                if (e.getValue() == trigger && targetAction.conflictsInContextWith(existing)) {
                    return existing;
                }
            }
            return null;
        }

        public GameAction setBinding(GameAction action, InputTrigger trigger) {
            GameAction conflict = findConflict(action, trigger);
            if (conflict != null) return conflict;
            bindings.put(action, trigger);
            this.preset = KeybindPreset.CUSTOM;
            return null;
        }
    }

    private final LiarsBarPlugin plugin;
    private final File keybindsFile;
    private final Map<UUID, PlayerKeyProfile> profiles = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastActionMillis = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastPhraseMillis = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> phraseCursor = new ConcurrentHashMap<>();

    public KeybindManager(LiarsBarPlugin plugin) {
        this.plugin = plugin;
        this.keybindsFile = new File(plugin.getDataFolder(), "keybinds.yml");
        loadAll();
    }

    public final void loadAll() {
        profiles.clear();
        if (!keybindsFile.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(keybindsFile);
        ConfigurationSection playersSec = yaml.getConfigurationSection("players");
        if (playersSec == null) return;

        for (String key : playersSec.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                ConfigurationSection pSec = playersSec.getConfigurationSection(key);
                if (pSec == null) continue;
                KeybindPreset preset = KeybindPreset.fromString(pSec.getString("preset", "PEMULA"));
                PlayerKeyProfile profile = new PlayerKeyProfile(preset);
                ConfigurationSection bindSec = pSec.getConfigurationSection("bindings");
                if (bindSec != null) {
                    for (GameAction action : GameAction.values()) {
                        InputTrigger tr = InputTrigger.fromString(bindSec.getString(action.name()));
                        if (tr != null) profile.getBindings().put(action, tr);
                    }
                }
                profiles.put(uuid, profile);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    public synchronized void saveAll() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerKeyProfile> e : profiles.entrySet()) {
            String base = "players." + e.getKey() + ".";
            yaml.set(base + "preset", e.getValue().getPreset().name());
            for (Map.Entry<GameAction, InputTrigger> b : e.getValue().getBindings().entrySet()) {
                yaml.set(base + "bindings." + b.getKey().name(), b.getValue().name());
            }
        }
        try {
            yaml.save(keybindsFile);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Gagal menyimpan keybinds.yml", ex);
        }
    }

    public PlayerKeyProfile getProfile(UUID uuid) {
        return profiles.computeIfAbsent(uuid, k ->
                new PlayerKeyProfile(KeybindPreset.fromString(plugin.getConfigManager().getDefaultKeybindPreset())));
    }

    public void applyPreset(UUID uuid, KeybindPreset preset) {
        PlayerKeyProfile profile = new PlayerKeyProfile(preset);
        profiles.put(uuid, profile);
        saveAll();
    }

    public void resetProfile(UUID uuid) {
        applyPreset(uuid, KeybindPreset.fromString(plugin.getConfigManager().getDefaultKeybindPreset()));
    }

    public GameAction updateBinding(UUID uuid, GameAction action, InputTrigger trigger) {
        PlayerKeyProfile profile = getProfile(uuid);
        GameAction conflict = profile.setBinding(action, trigger);
        if (conflict == null) saveAll();
        return conflict;
    }

    public boolean matches(UUID uuid, GameAction action, InputTrigger trigger) {
        PlayerKeyProfile profile = getProfile(uuid);
        InputTrigger bound = profile.getTrigger(action);
        if (bound == trigger) return true;
        // Preset PEMULA mendukung dual shortcut nyaman sesuai spesifikasi:
        // PILIH_KARTU = klik kanan / angka 1-5; LEMPAR = slot 8 / Shift; TUDUH = F / slot 9; TEMBAK = klik kanan / F
        if (profile.getPreset() == KeybindPreset.PEMULA) {
            return switch (action) {
                case PILIH_KARTU -> trigger == InputTrigger.RIGHT_CLICK || trigger == InputTrigger.HOTBAR_1_5;
                case LEMPAR_KARTU -> trigger == InputTrigger.HOTBAR_8 || trigger == InputTrigger.SNEAK;
                case TUDUH_BOHONG -> trigger == InputTrigger.SWAP_HAND || trigger == InputTrigger.HOTBAR_9;
                case TARIK_PELATUK -> trigger == InputTrigger.RIGHT_CLICK || trigger == InputTrigger.SWAP_HAND;
                case FRASA_CEPAT -> trigger == InputTrigger.DROP;
            };
        }
        return false;
    }

    public boolean checkDebounce(UUID uuid) {
        long now = System.currentTimeMillis();
        long debounce = plugin.getConfigManager().getKeybindDebounceMs();
        Long last = lastActionMillis.get(uuid);
        if (last != null && (now - last) < debounce) {
            return false;
        }
        lastActionMillis.put(uuid, now);
        return true;
    }

    public String nextQuickPhraseIfReady(UUID uuid) {
        long now = System.currentTimeMillis();
        long cd = plugin.getConfigManager().getQuickPhraseCooldownMs();
        Long last = lastPhraseMillis.get(uuid);
        if (last != null && (now - last) < cd) return null;

        List<String> phrases = plugin.getConfigManager().getQuickPhrases();
        if (phrases.isEmpty()) return null;

        int idx = phraseCursor.getOrDefault(uuid, 0) % phrases.size();
        phraseCursor.put(uuid, (idx + 1) % phrases.size());
        lastPhraseMillis.put(uuid, now);
        return phrases.get(idx);
    }

    public String formatPrompt(Player player, GameAction action) {
        boolean supportsKey = plugin.getProtocolSupport().supportsKeybindTag(player);
        PlayerKeyProfile profile = getProfile(player.getUniqueId());
        InputTrigger trigger = profile.getTrigger(action);
        if (trigger == null) return "?";
        if (profile.getPreset() == KeybindPreset.PEMULA) {
            return switch (action) {
                case PILIH_KARTU -> InputTrigger.RIGHT_CLICK.formatPrompt(supportsKey) + "/" + InputTrigger.HOTBAR_1_5.formatPrompt(supportsKey);
                case LEMPAR_KARTU -> InputTrigger.HOTBAR_8.formatPrompt(supportsKey) + "/" + InputTrigger.SNEAK.formatPrompt(supportsKey);
                case TUDUH_BOHONG -> InputTrigger.SWAP_HAND.formatPrompt(supportsKey) + "/" + InputTrigger.HOTBAR_9.formatPrompt(supportsKey);
                case TARIK_PELATUK -> InputTrigger.RIGHT_CLICK.formatPrompt(supportsKey) + "/" + InputTrigger.SWAP_HAND.formatPrompt(supportsKey);
                case FRASA_CEPAT -> InputTrigger.DROP.formatPrompt(supportsKey);
            };
        }
        return trigger.formatPrompt(supportsKey);
    }
}
