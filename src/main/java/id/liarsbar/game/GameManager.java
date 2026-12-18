package id.liarsbar.game;

import id.liarsbar.arena.ArenaData;
import id.liarsbar.arena.ArenaManager;
import id.liarsbar.core.LiarsBarPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public class GameManager {

    private final LiarsBarPlugin plugin;
    private final ArenaManager arenaManager;

    private final Map<String, RoundManager> roundManagers = new LinkedHashMap<>();
    private final Map<UUID, RoundManager> playerArenaIndex = new HashMap<>();

    private BukkitTask centralTickerTask;
    private long globalTickCounter = 0L;

    public GameManager(LiarsBarPlugin plugin, ArenaManager arenaManager) {
        this.plugin = plugin;
        this.arenaManager = arenaManager;
        syncArenas();
    }

    public void startCentralTicker() {
        stopCentralTicker();
        this.centralTickerTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            globalTickCounter++;
            plugin.getCinematicDirector().tickAll(globalTickCounter);
            for (RoundManager rm : new ArrayList<>(roundManagers.values())) {
                try {
                    rm.tick(globalTickCounter);
                } catch (Exception ex) {
                    plugin.getLogger().log(Level.WARNING, "Terjadi kesalahan pada tick arena " + rm.getArena().getName(), ex);
                }
            }
        }, 1L, 1L);
    }

    public void stopCentralTicker() {
        if (centralTickerTask != null) {
            centralTickerTask.cancel();
            centralTickerTask = null;
        }
    }

    public final void syncArenas() {
        for (ArenaData arena : arenaManager.getAllArenas()) {
            roundManagers.computeIfAbsent(arena.getName(), k -> new RoundManager(plugin, arena, this));
        }
    }

    public RoundManager getOrCreateRoundManager(ArenaData arena) {
        if (arena == null) return null;
        return roundManagers.computeIfAbsent(arena.getName(), k -> new RoundManager(plugin, arena, this));
    }

    public RoundManager getRoundManager(String arenaName) {
        ArenaData arena = arenaManager.getArena(arenaName);
        return arena == null ? null : getOrCreateRoundManager(arena);
    }

    public void removeRoundManager(String arenaName) {
        if (arenaName == null) return;
        RoundManager removed = roundManagers.remove(arenaName.toLowerCase());
        if (removed != null) removed.stopMatch(true);
    }

    public RoundManager getPlayerRoundManager(UUID playerId) {
        return playerArenaIndex.get(playerId);
    }

    public boolean isPlayerInAnyArena(UUID playerId) {
        return playerArenaIndex.containsKey(playerId);
    }

    public void registerPlayerArena(UUID playerId, RoundManager roundManager) {
        playerArenaIndex.put(playerId, roundManager);
    }

    public void unregisterPlayerArena(UUID playerId) {
        playerArenaIndex.remove(playerId);
    }

    public Collection<RoundManager> getAllRoundManagers() {
        return Collections.unmodifiableCollection(roundManagers.values());
    }

    public void shutdownAllGames() {
        stopCentralTicker();
        for (RoundManager rm : new ArrayList<>(roundManagers.values())) {
            rm.stopMatch(false);
        }
        playerArenaIndex.clear();
    }

    public boolean kickPlayerFromAnyArena(Player target, boolean isDisconnect, boolean kickedByAdmin) {
        RoundManager rm = playerArenaIndex.get(target.getUniqueId());
        if (rm == null) return false;
        rm.leavePlayer(target, isDisconnect, kickedByAdmin);
        return true;
    }

    public void handlePlayerDisconnect(Player target) {
        RoundManager rm = playerArenaIndex.get(target.getUniqueId());
        if (rm != null) {
            rm.handleDisconnectDuringMatch(target);
        }
    }

    public boolean tryReconnectPlayer(Player player) {
        RoundManager rm = playerArenaIndex.get(player.getUniqueId());
        return rm != null && rm.tryReconnect(player);
    }
}
