package id.liarsbar.arena;

import id.liarsbar.arena.TableSeatLayout.TableShape;
import id.liarsbar.core.ConfigManager;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.GameModeType;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.BoundingBox;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

public class ArenaManager {

    private final LiarsBarPlugin plugin;
    private final ConfigManager configManager;
    private final VenueBuilder venueBuilder;
    private final File arenasFile;
    private final Map<String, ArenaData> arenas = new LinkedHashMap<>();

    public ArenaManager(LiarsBarPlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.venueBuilder = new VenueBuilder(plugin);
        this.arenasFile = new File(plugin.getDataFolder(), "arenas.yml");
        loadArenas();
    }

    @SuppressWarnings("unchecked")
    public final void loadArenas() {
        arenas.clear();
        if (arenasFile.exists()) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(arenasFile);
            ConfigurationSection root = yaml.getConfigurationSection("arenas");
            if (root != null) {
                for (String key : root.getKeys(false)) {
                    ConfigurationSection sec = root.getConfigurationSection(key);
                    if (sec == null) continue;

                    ArenaData arena = new ArenaData(
                            key,
                            sec.getInt("max-players", configManager.getDefaultMaxPlayers()),
                            sec.getInt("chambers", configManager.getDefaultChambers()),
                            GameModeType.fromString(sec.getString("mode", configManager.getDefaultMode().name())),
                            TableShape.fromString(sec.getString("shape", configManager.getDefaultTableShape().name()))
                    );
                    arena.setVenuePreset(sec.getString("venue-preset", "standard"));
                    arena.setCustomTableRadius(sec.getDouble("custom-radius", 0.0));
                    arena.setCustomTurnSeconds(sec.getInt("custom-turn-seconds", 0));

                    Location tableLoc = sec.getLocation("table-center");
                    if (tableLoc != null) arena.setTableCenter(tableLoc);
                    Location lobbyLoc = sec.getLocation("lobby-location");
                    if (lobbyLoc != null) arena.setLobbyLocation(lobbyLoc);
                    Location podiumLoc = sec.getLocation("podium-location");
                    if (podiumLoc != null) arena.setPodiumLocation(podiumLoc);
                    Location demoLoc = sec.getLocation("demo-table-location");
                    if (demoLoc != null) arena.setDemoTableLocation(demoLoc);
                    Location corrLoc = sec.getLocation("corridor-entry-location");
                    if (corrLoc != null) arena.setCorridorEntryLocation(corrLoc);

                    List<?> rawSpawns = sec.getList("complex-spawns");
                    if (rawSpawns != null) {
                        List<Location> locs = new ArrayList<>();
                        for (Object o : rawSpawns) if (o instanceof Location l) locs.add(l);
                        arena.setComplexSpawnPoints(locs);
                    }
                    List<?> rawSeats = sec.getList("auditorium-seats");
                    if (rawSeats != null) {
                        List<Location> locs = new ArrayList<>();
                        for (Object o : rawSeats) if (o instanceof Location l) locs.add(l);
                        arena.setAuditoriumSeatLocations(locs);
                    }

                    if (sec.contains("boundary.minX")) {
                        String bWorld = sec.getString("boundary.world");
                        BoundingBox box = new BoundingBox(
                                sec.getDouble("boundary.minX"), sec.getDouble("boundary.minY"), sec.getDouble("boundary.minZ"),
                                sec.getDouble("boundary.maxX"), sec.getDouble("boundary.maxY"), sec.getDouble("boundary.maxZ")
                        );
                        arena.setBoundaryBox(bWorld, box);
                    }
                    arenas.put(arena.getName(), arena);
                }
            }
        }

        if (arenas.isEmpty() && plugin.getConfig().contains("table")) {
            Location legacyLoc = plugin.getConfig().getLocation("table");
            if (legacyLoc != null) {
                ArenaData migrated = createArena(configManager.getDefaultArena());
                migrated.setTableCenter(legacyLoc);
                saveArenas();
            }
        }
    }

    public synchronized void saveArenas() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (ArenaData arena : arenas.values()) {
            String base = "arenas." + arena.getName() + ".";
            yaml.set(base + "venue-preset", arena.getVenuePreset());
            yaml.set(base + "max-players", arena.getMaxPlayers());
            yaml.set(base + "chambers", arena.getMaxChambers());
            yaml.set(base + "mode", arena.getGameModeType().name());
            yaml.set(base + "shape", arena.getTableShape().name());
            yaml.set(base + "custom-radius", arena.getCustomTableRadius());
            yaml.set(base + "custom-turn-seconds", arena.getCustomTurnSeconds());
            yaml.set(base + "table-center", arena.getTableCenter());
            yaml.set(base + "lobby-location", arena.getRawLobbyLocation());
            yaml.set(base + "podium-location", arena.getRawPodiumLocation());
            yaml.set(base + "demo-table-location", arena.getRawDemoTableLocation());
            yaml.set(base + "corridor-entry-location", arena.getRawCorridorEntryLocation());
            yaml.set(base + "complex-spawns", new ArrayList<>(arena.getComplexSpawnPoints()));
            yaml.set(base + "auditorium-seats", new ArrayList<>(arena.getAuditoriumSeatLocations()));

            BoundingBox box = arena.getBoundaryBox();
            if (box != null) {
                yaml.set(base + "boundary.world", arena.getBoundaryWorldName());
                yaml.set(base + "boundary.minX", box.getMinX());
                yaml.set(base + "boundary.minY", box.getMinY());
                yaml.set(base + "boundary.minZ", box.getMinZ());
                yaml.set(base + "boundary.maxX", box.getMaxX());
                yaml.set(base + "boundary.maxY", box.getMaxY());
                yaml.set(base + "boundary.maxZ", box.getMaxZ());
            }
        }
        try {
            yaml.save(arenasFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Gagal menyimpan arenas.yml", e);
        }
    }

    public ArenaData createArena(String name) {
        String key = name.toLowerCase();
        ArenaData arena = new ArenaData(
                key,
                configManager.getDefaultMaxPlayers(),
                configManager.getDefaultChambers(),
                configManager.getDefaultMode(),
                configManager.getDefaultTableShape()
        );
        arenas.put(key, arena);
        saveArenas();
        return arena;
    }

    public boolean deleteArena(String name) {
        String key = name.toLowerCase();
        if (arenas.remove(key) != null) {
            saveArenas();
            return true;
        }
        return false;
    }

    public ArenaData getArena(String name) {
        if (name == null || name.isBlank()) return getDefaultArena();
        return arenas.get(name.toLowerCase());
    }

    public ArenaData getDefaultArena() {
        ArenaData def = arenas.get(configManager.getDefaultArena().toLowerCase());
        if (def != null) return def;
        return arenas.isEmpty() ? null : arenas.values().iterator().next();
    }

    public boolean exists(String name) { return name != null && arenas.containsKey(name.toLowerCase()); }
    public Set<String> getArenaNames() { return Collections.unmodifiableSet(arenas.keySet()); }
    public Collection<ArenaData> getAllArenas() { return Collections.unmodifiableCollection(arenas.values()); }
    public VenueBuilder getVenueBuilder() { return venueBuilder; }
}
