package id.liarsbar.listener;

import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.GameManager;
import id.liarsbar.game.PlayerState;
import id.liarsbar.game.RoundManager;
import id.liarsbar.game.RoundManager.MatchPhase;
import id.liarsbar.input.GameAction;
import id.liarsbar.input.InputTrigger;
import id.liarsbar.input.KeybindGui;
import id.liarsbar.input.KeybindManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Listener input lengkap v2.1.0:
 * - Memetakan F (Swap), Q (Drop), Shift (Sneak), Spasi (Jump), Klik Kanan/Kiri, dan Hotbar 1-9
 *   sesuai KeybindManager per pemain.
 * - Membatalkan seluruh efek vanilla di arena & menerapkan debounce anti-spam.
 * - Menjaga privasi kartu setiap kali pemain berpindah slot hotbar (VisibilityService).
 * - Mengelola klik GUI /lb keys serta pemulihan snapshot/reconnect pada PlayerJoinEvent.
 */
public class PlayerInputListener implements Listener {

    private final LiarsBarPlugin plugin;
    private final GameManager gameManager;

    public PlayerInputListener(LiarsBarPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // 1. Cek apakah pemain sedang dalam masa tunggu reconnect (45 detik) di sebuah arena
        boolean reconnected = gameManager.tryReconnectPlayer(player);
        if (!reconnected) {
            // 2. Jika bukan reconnect aktif, cek snapshot crash di disk untuk dipulihkan
            plugin.getSnapshotStorage().restoreIfPendingOnJoin(player);
        }

        // 3. Muat profil keybind pemain
        plugin.getKeybindManager().getProfile(player.getUniqueId());

        if (plugin.getConfigManager().isAutoSendPackOnJoin()) {
            plugin.sendConfiguredResourcePack(player);
        }
    }

    @EventHandler
    public void onResourcePackStatus(PlayerResourcePackStatusEvent event) {
        PlayerResourcePackStatusEvent.Status status = event.getStatus();
        if (status == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
            plugin.getSoundFX().markResourcePackLoaded(event.getPlayer().getUniqueId(), true);
        } else if (status == PlayerResourcePackStatusEvent.Status.DECLINED
                || status == PlayerResourcePackStatusEvent.Status.FAILED_DOWNLOAD
                || status == PlayerResourcePackStatusEvent.Status.FAILED_RELOAD
                || status == PlayerResourcePackStatusEvent.Status.DISCARDED) {
            plugin.getSoundFX().markResourcePackLoaded(event.getPlayer().getUniqueId(), false);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onKeybindGuiClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        if (event.getView().getTopInventory().getHolder() instanceof KeybindGui gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() != null && event.getClickedInventory().equals(event.getView().getTopInventory())) {
                gui.handleClick(event.getRawSlot());
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null || !rm.isRunning()) return;

        event.setCancelled(true);

        Action act = event.getAction();
        InputTrigger trigger;
        if (act == Action.RIGHT_CLICK_AIR || act == Action.RIGHT_CLICK_BLOCK) {
            trigger = InputTrigger.RIGHT_CLICK;
        } else if (act == Action.LEFT_CLICK_AIR || act == Action.LEFT_CLICK_BLOCK) {
            trigger = InputTrigger.LEFT_CLICK;
        } else {
            return;
        }

        int slot = player.getInventory().getHeldItemSlot();
        // Klik kanan pada tombol hotbar 7 (Lempar) dan 8 (Tuduh) selalu bekerja di giliran aktif
        if (trigger == InputTrigger.RIGHT_CLICK && rm.getPhase() == MatchPhase.ACTIVE_TURN) {
            if (slot == 7) {
                if (plugin.getKeybindManager().checkDebounce(player.getUniqueId())) {
                    rm.handleThrowSelectedCards(player, false);
                }
                return;
            }
            if (slot == 8) {
                if (plugin.getKeybindManager().checkDebounce(player.getUniqueId())) {
                    rm.handleCallLiar(player);
                }
                return;
            }
        }

        dispatchTrigger(player, rm, trigger, slot);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractTableHitbox(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null || !rm.isRunning()) return;

        event.setCancelled(true);

        if (event.getRightClicked() instanceof Interaction clicked) {
            Interaction centerHitbox = rm.getTableVisualManager().getCenterPileInteraction();
            if (centerHitbox != null && centerHitbox.getUniqueId().equals(clicked.getUniqueId())) {
                if (plugin.getKeybindManager().checkDebounce(player.getUniqueId())) {
                    rm.handleThrowSelectedCards(player, false);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSwapHand(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null) return;
        // Wajib dibatalkan agar tombol F tidak menukar kartu ke offhand (anti-bocoran)
        event.setCancelled(true);
        if (rm.isRunning()) {
            dispatchTrigger(player, rm, InputTrigger.SWAP_HAND, player.getInventory().getHeldItemSlot());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDropKey(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null) return;
        event.setCancelled(true);
        if (rm.isRunning()) {
            dispatchTrigger(player, rm, InputTrigger.DROP, player.getInventory().getHeldItemSlot());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSneakKey(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        Player player = event.getPlayer();
        if (plugin.getCinematicDirector().isPlayerLockedInPovCamera(player.getUniqueId())) {
            return; // Ditangani oleh SeatProtectionListener
        }
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null || !rm.isRunning()) return;
        event.setCancelled(true);
        dispatchTrigger(player, rm, InputTrigger.SNEAK, player.getInventory().getHeldItemSlot());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJumpKey(PlayerJumpEvent event) {
        Player player = event.getPlayer();
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null || !rm.isRunning()) return;
        event.setCancelled(true);
        dispatchTrigger(player, rm, InputTrigger.JUMP, player.getInventory().getHeldItemSlot());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onHotbarSlotChange(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null || !rm.isRunning()) return;

        PlayerState state = rm.getState(player.getUniqueId());
        if (state == null || !state.isAlive()) return;

        int newSlot = event.getNewSlot();

        // Terapkan privasi kartu untuk observer 1 tick setelah perpindahan slot
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            boolean holdingCard = newSlot >= 0 && newSlot < state.getHand().size();
            plugin.getVisibilityService().maskPlayerHeldCardForOthers(player, holdingCard, rm.getOnlineParticipants());
        });

        // Routing shortcut hotbar 1-5 / 8 / 9 sesuai preset keybind pemain
        if (newSlot >= 0 && newSlot <= 4 && plugin.getKeybindManager().matches(player.getUniqueId(), GameAction.PILIH_KARTU, InputTrigger.HOTBAR_1_5)) {
            if (rm.getPhase() == MatchPhase.ACTIVE_TURN && player.getUniqueId().equals(rm.getCurrentTurnPlayer())) {
                // Toggle kartu hanya saat pemain mengaktifkan mode keyboard penuh atau menekan angka saat giliran aktif
                if (plugin.getKeybindManager().getProfile(player.getUniqueId()).getTrigger(GameAction.PILIH_KARTU) == InputTrigger.HOTBAR_1_5) {
                    if (plugin.getKeybindManager().checkDebounce(player.getUniqueId())) {
                        rm.handleCardSelectToggle(player, newSlot);
                    }
                }
            }
        } else if (newSlot == 7 && plugin.getKeybindManager().matches(player.getUniqueId(), GameAction.LEMPAR_KARTU, InputTrigger.HOTBAR_8)) {
            if (rm.getPhase() == MatchPhase.ACTIVE_TURN && player.getUniqueId().equals(rm.getCurrentTurnPlayer()) && !state.getSelectedIndices().isEmpty()) {
                // Jangan langsung auto-lempar saat scroll tidak sengaja; klik kanan di slot 8 tetap aman,
                // namun jika preset Keyboard Penuh memang mengikat HOTBAR_8 ke LEMPAR_KARTU tanpa klik:
                if (plugin.getKeybindManager().getProfile(player.getUniqueId()).getPreset().name().equals("KEYBOARD_PENUH")) {
                    if (plugin.getKeybindManager().checkDebounce(player.getUniqueId())) {
                        rm.handleThrowSelectedCards(player, false);
                    }
                }
            }
        } else if (newSlot == 8 && plugin.getKeybindManager().matches(player.getUniqueId(), GameAction.TUDUH_BOHONG, InputTrigger.HOTBAR_9)) {
            if (plugin.getKeybindManager().getProfile(player.getUniqueId()).getPreset().name().equals("KEYBOARD_PENUH")) {
                if (rm.getPhase() == MatchPhase.ACTIVE_TURN && plugin.getKeybindManager().checkDebounce(player.getUniqueId())) {
                    rm.handleCallLiar(player);
                }
            }
        }
    }

    private void dispatchTrigger(Player player, RoundManager rm, InputTrigger trigger, int heldSlot) {
        PlayerState state = rm.getState(player.getUniqueId());
        if (state == null || !state.isAlive()) return;

        KeybindManager km = plugin.getKeybindManager();
        if (!km.checkDebounce(player.getUniqueId())) return;

        MatchPhase phase = rm.getPhase();

        // 1. Konteks TEMBAK (TRIGGER_WINDOW)
        if (phase == MatchPhase.TRIGGER_WINDOW) {
            if (km.matches(player.getUniqueId(), GameAction.TARIK_PELATUK, trigger)) {
                rm.handleTriggerPullInput(player);
                return;
            }
        }

        // 2. Konteks GILIRAN (ACTIVE_TURN)
        if (phase == MatchPhase.ACTIVE_TURN) {
            if (km.matches(player.getUniqueId(), GameAction.TUDUH_BOHONG, trigger)) {
                rm.handleCallLiar(player);
                return;
            }
            if (km.matches(player.getUniqueId(), GameAction.LEMPAR_KARTU, trigger)) {
                rm.handleThrowSelectedCards(player, false);
                return;
            }
            if (km.matches(player.getUniqueId(), GameAction.PILIH_KARTU, trigger) && heldSlot >= 0 && heldSlot <= 4) {
                rm.handleCardSelectToggle(player, heldSlot);
                return;
            }
        }

        // 3. Konteks GLOBAL: FRASA_CEPAT (Bubble chat cepat dengan cooldown)
        if (km.matches(player.getUniqueId(), GameAction.FRASA_CEPAT, trigger)) {
            String phrase = km.nextQuickPhraseIfReady(player.getUniqueId());
            if (phrase != null) {
                rm.showPlayerChatBubble(player, phrase);
            }
        }
    }
}
