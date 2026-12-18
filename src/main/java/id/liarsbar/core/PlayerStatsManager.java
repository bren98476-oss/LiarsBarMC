package id.liarsbar.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Penyimpanan statistik permanen pemain (stats.yml) untuk command /lb stats dan rekap juara.
 */
public class PlayerStatsManager {

    public static class StatEntry {
        private String lastKnownName;
        private int wins;
        private int gamesPlayed;
        private int roundsPlayed;
        private int liesSucceeded;
        private int accurateCalls;
        private int rouletteSurvived;
        private int eliminations;

        public StatEntry(String lastKnownName) {
            this.lastKnownName = lastKnownName == null ? "Player" : lastKnownName;
        }

        public String getLastKnownName() {
            return lastKnownName;
        }

        public void setLastKnownName(String lastKnownName) {
            if (lastKnownName != null && !lastKnownName.isBlank()) {
                this.lastKnownName = lastKnownName;
            }
        }

        public int getWins() {
            return wins;
        }

        public int getGamesPlayed() {
            return gamesPlayed;
        }

        public int getRoundsPlayed() {
            return roundsPlayed;
        }

        public int getLiesSucceeded() {
            return liesSucceeded;
        }

        public int getAccurateCalls() {
            return accurateCalls;
        }

        public int getRouletteSurvived() {
            return rouletteSurvived;
        }

        public int getEliminations() {
            return eliminations;
        }
    }

    private final LiarsBarPlugin plugin;
    private final File statsFile;
    private final Map<UUID, StatEntry> cache = new ConcurrentHashMap<>();

    public PlayerStatsManager(LiarsBarPlugin plugin) {
        this.plugin = plugin;
        this.statsFile = new File(plugin.getDataFolder(), "stats.yml");
        load();
    }

    public final void load() {
        cache.clear();
        if (!statsFile.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(statsFile);
        ConfigurationSection section = yaml.getConfigurationSection("players");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                ConfigurationSection pSec = section.getConfigurationSection(key);
                if (pSec == null) continue;
                StatEntry entry = new StatEntry(pSec.getString("name", "Player"));
                entry.wins = pSec.getInt("wins", 0);
                entry.gamesPlayed = pSec.getInt("games-played", 0);
                entry.roundsPlayed = pSec.getInt("rounds-played", 0);
                entry.liesSucceeded = pSec.getInt("lies-succeeded", 0);
                entry.accurateCalls = pSec.getInt("accurate-calls", 0);
                entry.rouletteSurvived = pSec.getInt("roulette-survived", 0);
                entry.eliminations = pSec.getInt("eliminations", 0);
                cache.put(uuid, entry);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public synchronized void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, StatEntry> e : cache.entrySet()) {
            String base = "players." + e.getKey() + ".";
            StatEntry st = e.getValue();
            yaml.set(base + "name", st.lastKnownName);
            yaml.set(base + "wins", st.wins);
            yaml.set(base + "games-played", st.gamesPlayed);
            yaml.set(base + "rounds-played", st.roundsPlayed);
            yaml.set(base + "lies-succeeded", st.liesSucceeded);
            yaml.set(base + "accurate-calls", st.accurateCalls);
            yaml.set(base + "roulette-survived", st.rouletteSurvived);
            yaml.set(base + "eliminations", st.eliminations);
        }
        try {
            yaml.save(statsFile);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Gagal menyimpan stats.yml", ex);
        }
    }

    public StatEntry getOrCreate(UUID uuid, String playerName) {
        StatEntry entry = cache.computeIfAbsent(uuid, k -> new StatEntry(playerName));
        if (playerName != null && !playerName.isBlank()) {
            entry.setLastKnownName(playerName);
        }
        return entry;
    }

    /**
     * Mencari statistik berdasarkan nama pemain (offline maupun online).
     */
    public StatEntry findByName(String name) {
        if (name == null) return null;
        for (StatEntry entry : cache.values()) {
            if (entry.getLastKnownName().equalsIgnoreCase(name)) {
                return entry;
            }
        }
        return null;
    }

    public void addGamePlayed(UUID uuid, String name) {
        getOrCreate(uuid, name).gamesPlayed++;
    }

    public void addRoundPlayed(UUID uuid, String name) {
        getOrCreate(uuid, name).roundsPlayed++;
    }

    public void addLieSucceeded(UUID uuid, String name) {
        getOrCreate(uuid, name).liesSucceeded++;
    }

    public void addAccurateCall(UUID uuid, String name) {
        getOrCreate(uuid, name).accurateCalls++;
    }

    public void addRouletteSurvived(UUID uuid, String name) {
        getOrCreate(uuid, name).rouletteSurvived++;
    }

    public void addElimination(UUID uuid, String name) {
        getOrCreate(uuid, name).eliminations++;
    }

    public void addWin(UUID uuid, String name) {
        getOrCreate(uuid, name).wins++;
    }
}
