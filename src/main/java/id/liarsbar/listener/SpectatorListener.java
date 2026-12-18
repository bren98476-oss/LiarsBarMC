package id.liarsbar.listener;

import id.liarsbar.arena.ArenaData;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.GameManager;
import id.liarsbar.game.RoundManager;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent;
import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Pengawas Zona Penonton (Spectator Balcony / Free-Roam Containment):
 * Menjaga agar pemain gugur maupun penonton bebas terbang menonton di dalam batas ruangan bar
 * tanpa bisa menembus dinding keluar map atau teleportasi ke pemain di luar arena.
 */
public class SpectatorListener implements Listener {

    private final LiarsBarPlugin plugin;
    private final GameManager gameManager;

    public SpectatorListener(LiarsBarPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpectatorBoundaryMove(PlayerMoveEvent event) {
        if (!event.hasChangedBlock()) {
            return;
        }
        Player player = event.getPlayer();
        if (plugin.getCinematicDirector().isPlayerLockedInPovCamera(player.getUniqueId())) {
            return;
        }

        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null || !rm.isSpectating(player.getUniqueId())) {
            return;
        }

        ArenaData arena = rm.getArena();
        Location to = event.getTo();
        if (!arena.isInsideBoundary(to)) {
            Location safeSpec = arena.getSpectatorSpawnLocation();
            if (safeSpec != null) {
                event.setTo(safeSpec);
            } else {
                event.setCancelled(true);
            }
            plugin.getMessageManager().send(player, "lobby.spectate-boundary");
        }
    }

    /**
     * Mencegah penonton keluar dari kamera POV maupun menggunakan kompas spectator ke luar ruangan bar.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpectatorTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.SPECTATE) {
            return;
        }

        // Jika terkunci di kamera POV, hanya izinkan fokus ke kamera rig
        Entity rig = plugin.getCinematicDirector().getPlayerCameraRig(player.getUniqueId());
        if (rig != null && !rig.isDead()) {
            event.setCancelled(true);
            player.setSpectatorTarget(rig);
            return;
        }

        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm != null && rm.isSpectating(player.getUniqueId())) {
            if (!rm.getArena().isInsideBoundary(event.getTo())) {
                event.setCancelled(true);
                plugin.getMessageManager().send(player, "lobby.spectate-boundary");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerStartSpectating(PlayerStartSpectatingEntityEvent event) {
        Player player = event.getPlayer();
        Entity rig = plugin.getCinematicDirector().getPlayerCameraRig(player.getUniqueId());
        if (rig != null && !rig.isDead() && !rig.equals(event.getNewSpectatorTarget())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerStopSpectating(PlayerStopSpectatingEntityEvent event) {
        Player player = event.getPlayer();
        Entity rig = plugin.getCinematicDirector().getPlayerCameraRig(player.getUniqueId());
        if (rig != null && !rig.isDead()) {
            event.setCancelled(true);
        }
    }
}
