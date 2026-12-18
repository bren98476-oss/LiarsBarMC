package id.liarsbar.arena;

import id.liarsbar.arena.TableSeatLayout.TableShape;
import id.liarsbar.game.GameModeType;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Representasi data & konfigurasi Arena Liar's Bar v2.1.0:
 * Mendukung lokasi meja utama, lobi, panggung pidato (podium), meja demo simulasi,
 * lorong masuk, zona kompleks (Cafe/Arcade/Toko), deretan kursi aula, dan preset venue.
 */
public class ArenaData {

    private final String name;
    private Location tableCenter;
    private Location lobbyLocation;
    private Location podiumLocation;
    private Location demoTableLocation;
    private Location corridorEntryLocation;
    private final List<Location> complexSpawnPoints = new ArrayList<>();
    private final List<Location> auditoriumSeatLocations = new ArrayList<>();

    private String venuePreset = "standard";
    private double customTableRadius;
    private TableShape tableShape;
    private int maxPlayers;
    private int maxChambers;
    private int customTurnSeconds;
    private GameModeType gameModeType;
    private BoundingBox boundaryBox;
    private String boundaryWorldName;

    public ArenaData(
            String name,
            int defaultMaxPlayers,
            int defaultChambers,
            GameModeType defaultMode,
            TableShape defaultShape
    ) {
        this.name = name.toLowerCase();
        this.maxPlayers = defaultMaxPlayers;
        this.maxChambers = defaultChambers;
        this.gameModeType = defaultMode;
        this.tableShape = defaultShape;
        this.customTableRadius = 0.0;
        this.customTurnSeconds = 0;
    }

    public String getName() { return name; }

    public Location getTableCenter() {
        return tableCenter == null ? null : tableCenter.clone();
    }

    public void setTableCenter(Location tableCenter) {
        this.tableCenter = tableCenter == null ? null : tableCenter.clone();
        if (this.tableCenter != null && this.boundaryBox == null) {
            recomputeDefaultBoundary();
        }
    }

    public Location getLobbyLocation() {
        if (lobbyLocation != null) return lobbyLocation.clone();
        if (tableCenter != null) {
            double r = Math.max(5.0, customTableRadius > 0 ? customTableRadius + 4.0 : 8.0);
            return tableCenter.clone().add(0, 0.5, r);
        }
        return null;
    }

    public Location getRawLobbyLocation() {
        return lobbyLocation == null ? null : lobbyLocation.clone();
    }

    public void setLobbyLocation(Location lobbyLocation) {
        this.lobbyLocation = lobbyLocation == null ? null : lobbyLocation.clone();
    }

    public Location getPodiumLocation() {
        if (podiumLocation != null) return podiumLocation.clone();
        if (tableCenter != null) {
            Location fallback = tableCenter.clone().add(0, 1.0, -(Math.max(5.0, customTableRadius + 3.0)));
            fallback.setYaw(0.0f);
            return fallback;
        }
        return null;
    }

    public Location getRawPodiumLocation() {
        return podiumLocation == null ? null : podiumLocation.clone();
    }

    public void setPodiumLocation(Location podiumLocation) {
        this.podiumLocation = podiumLocation == null ? null : podiumLocation.clone();
    }

    public Location getDemoTableLocation() {
        if (demoTableLocation != null) return demoTableLocation.clone();
        return getTableCenter();
    }

    public Location getRawDemoTableLocation() {
        return demoTableLocation == null ? null : demoTableLocation.clone();
    }

    public void setDemoTableLocation(Location demoTableLocation) {
        this.demoTableLocation = demoTableLocation == null ? null : demoTableLocation.clone();
    }

    public Location getCorridorEntryLocation() {
        if (corridorEntryLocation != null) return corridorEntryLocation.clone();
        return getLobbyLocation();
    }

    public Location getRawCorridorEntryLocation() {
        return corridorEntryLocation == null ? null : corridorEntryLocation.clone();
    }

    public void setCorridorEntryLocation(Location corridorEntryLocation) {
        this.corridorEntryLocation = corridorEntryLocation == null ? null : corridorEntryLocation.clone();
    }

    public List<Location> getComplexSpawnPoints() {
        List<Location> copy = new ArrayList<>(complexSpawnPoints.size());
        for (Location loc : complexSpawnPoints) copy.add(loc.clone());
        return Collections.unmodifiableList(copy);
    }

    public void setComplexSpawnPoints(List<Location> points) {
        this.complexSpawnPoints.clear();
        if (points != null) {
            for (Location loc : points) {
                if (loc != null) this.complexSpawnPoints.add(loc.clone());
            }
        }
    }

    public List<Location> getAuditoriumSeatLocations() {
        List<Location> copy = new ArrayList<>(auditoriumSeatLocations.size());
        for (Location loc : auditoriumSeatLocations) copy.add(loc.clone());
        return Collections.unmodifiableList(copy);
    }

    public void setAuditoriumSeatLocations(List<Location> seats) {
        this.auditoriumSeatLocations.clear();
        if (seats != null) {
            for (Location loc : seats) {
                if (loc != null) this.auditoriumSeatLocations.add(loc.clone());
            }
        }
    }

    public String getVenuePreset() { return venuePreset; }
    public void setVenuePreset(String venuePreset) {
        this.venuePreset = (venuePreset == null || venuePreset.isBlank()) ? "standard" : venuePreset.toLowerCase();
    }

    public double getCustomTableRadius() { return customTableRadius; }
    public void setCustomTableRadius(double customTableRadius) { this.customTableRadius = Math.max(0.0, customTableRadius); }

    public TableShape getTableShape() { return tableShape; }
    public void setTableShape(TableShape tableShape) { this.tableShape = tableShape == null ? TableShape.OVAL : tableShape; }

    public int getMaxPlayers() { return maxPlayers; }
    public void setMaxPlayers(int maxPlayers) { this.maxPlayers = Math.max(2, maxPlayers); }

    public int getMaxChambers() { return maxChambers; }
    public void setMaxChambers(int maxChambers) { this.maxChambers = Math.max(2, Math.min(6, maxChambers)); }

    public int getCustomTurnSeconds() { return customTurnSeconds; }
    public void setCustomTurnSeconds(int customTurnSeconds) { this.customTurnSeconds = Math.max(0, customTurnSeconds); }

    public GameModeType getGameModeType() { return gameModeType; }
    public void setGameModeType(GameModeType gameModeType) { this.gameModeType = gameModeType == null ? GameModeType.NORMAL : gameModeType; }

    public BoundingBox getBoundaryBox() {
        if (boundaryBox == null && tableCenter != null) recomputeDefaultBoundary();
        return boundaryBox == null ? null : boundaryBox.clone();
    }

    public void setBoundaryBox(String worldName, BoundingBox boundaryBox) {
        this.boundaryWorldName = worldName;
        this.boundaryBox = boundaryBox == null ? null : boundaryBox.clone();
    }

    public String getBoundaryWorldName() {
        if (boundaryWorldName != null) return boundaryWorldName;
        return tableCenter != null && tableCenter.getWorld() != null ? tableCenter.getWorld().getName() : null;
    }

    public void recomputeDefaultBoundary() {
        if (tableCenter == null || tableCenter.getWorld() == null) return;
        double reach = Math.max(22.0, (customTableRadius > 0 ? customTableRadius : 10.5) + 16.0);
        this.boundaryWorldName = tableCenter.getWorld().getName();
        this.boundaryBox = BoundingBox.of(
                tableCenter.clone().add(-reach, -4.0, -reach),
                tableCenter.clone().add(reach, 14.0, reach)
        );
    }

    public boolean isInsideBoundary(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        String bWorld = getBoundaryWorldName();
        if (bWorld != null && !bWorld.equals(loc.getWorld().getName())) return false;
        BoundingBox box = getBoundaryBox();
        return box == null || box.contains(loc.getX(), loc.getY(), loc.getZ());
    }

    public Location getSpectatorSpawnLocation() {
        if (tableCenter == null) return null;
        Location spec = tableCenter.clone().add(0, 4.2, Math.max(4.5, customTableRadius + 2.5));
        spec.setDirection(tableCenter.toVector().subtract(spec.toVector()));
        return spec;
    }

    public World getWorld() {
        if (tableCenter != null && tableCenter.getWorld() != null) return tableCenter.getWorld();
        if (boundaryWorldName != null) return Bukkit.getWorld(boundaryWorldName);
        return null;
    }

    public boolean isReady() {
        return tableCenter != null && tableCenter.getWorld() != null;
    }
}
