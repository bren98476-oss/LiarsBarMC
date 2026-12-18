package id.liarsbar.listener;

import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.GameManager;
import id.liarsbar.game.PlayerState;
import id.liarsbar.game.RoundManager;
import id.liarsbar.input.KeybindGui;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerAttemptPickupItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;

/**
 * Fase 1.4 — Proteksi penuh pemain di arena:
 * anti-dismount, anti-keluar kamera POV, anti-damage, anti-hunger, anti-drop/pickup/inventory,
 * anti-break/place, anti-teleport keluar, anti-gamemode change, anti-elytra/enderpearl,
 * anti-interaksi entitas meja, serta penanganan disconnect/kick ke grace period reconnect.
 */
public class SeatProtectionListener implements Listener {

    private final LiarsBarPlugin plugin;
    private final GameManager gameManager;

    public SeatProtectionListener(LiarsBarPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSeatDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (plugin.getCinematicDirector().isPlayerLockedInPovCamera(player.getUniqueId())) return;
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null || !rm.isRunning()) return;
        PlayerState state = rm.getState(player.getUniqueId());
        if (state != null && state.isAlive() && !state.isDisconnected()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSneakDuringPov(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        Entity rig = plugin.getCinematicDirector().getPlayerCameraRig(player.getUniqueId());
        if (rig != null && !rig.isDead()) {
            event.setCancelled(true);
            player.setSpectatorTarget(rig);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleportAttempt(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("liarsbar.admin") && event.getCause() == PlayerTeleportEvent.TeleportCause.COMMAND) {
            return;
        }
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null || !rm.isRunning()) return;

        // Izinkan teleport internal plugin; blokir ender pearl, chorus fruit, portal, command non-admin
        PlayerTeleportEvent.TeleportCause cause = event.getCause();
        if (cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                || cause == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT
                || cause == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL
                || cause == PlayerTeleportEvent.TeleportCause.END_PORTAL
                || cause == PlayerTeleportEvent.TeleportCause.COMMAND) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("liarsbar.admin")) return;
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null || !rm.isRunning()) return;

        // Izinkan perubahan gamemode oleh plugin sendiri (saat masuk/keluar POV atau eliminasi)
        if (rm.isInternalGameModeChangeAllowed(player.getUniqueId())
                || plugin.getCinematicDirector().isPlayerLockedInPovCamera(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onElytraGlide(EntityToggleGlideEvent event) {
        if (event.getEntity() instanceof Player player && gameManager.isPlayerInAnyArena(player.getUniqueId())) {
            if (event.isGliding()) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof EnderPearl pearl && pearl.getShooter() instanceof Player player) {
            if (gameManager.isPlayerInAnyArena(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractTempEntity(PlayerInteractAtEntityEvent event) {
        if (EntityCleanupUtil.isTemporary(plugin, event.getRightClicked())
                || gameManager.isPlayerInAnyArena(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamageByFirework(EntityDamageByEntityEvent event) {
        if (EntityCleanupUtil.isSafeFirework(plugin, event.getDamager())
                || EntityCleanupUtil.isTemporary(plugin, event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (EntityCleanupUtil.isTemporary(plugin, event.getEntity())) {
            event.setCancelled(true);
            return;
        }
        if (event.getEntity() instanceof Player player && gameManager.isPlayerInAnyArena(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFoodChange(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && gameManager.isPlayerInAnyArena(player.getUniqueId())) {
            event.setCancelled(true);
            player.setFoodLevel(20);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDropItem(PlayerDropItemEvent event) {
        if (gameManager.isPlayerInAnyArena(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickupItem(PlayerAttemptPickupItemEvent event) {
        if (gameManager.isPlayerInAnyArena(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && gameManager.isPlayerInAnyArena(player.getUniqueId())) {
            if (event.getView().getTopInventory().getHolder() instanceof KeybindGui) {
                return; // Ditangani oleh PlayerInputListener
            }
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && gameManager.isPlayerInAnyArena(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (gameManager.isPlayerInAnyArena(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (gameManager.isPlayerInAnyArena(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerKick(PlayerKickEvent event) {
        handleDisconnect(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        handleDisconnect(event.getPlayer());
    }

    private void handleDisconnect(Player player) {
        plugin.getSoundFX().markResourcePackLoaded(player.getUniqueId(), false);
        plugin.getCinematicDirector().releasePlayerFromPovIfActive(player);
        gameManager.handlePlayerDisconnect(player);
    }
}
