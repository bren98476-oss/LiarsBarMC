package id.liarsbar.listener;

import id.liarsbar.core.ConfigManager;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.GameManager;
import id.liarsbar.game.PlayerState;
import id.liarsbar.game.RoundManager;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fase 1.2 — Keamanan Chat & Whitelist Perintah di Arena:
 * - Pemain HIDUP saat game berlangsung: chat global dibatalkan, pesan disanitasi (escapeTags),
 *   rate-limit & batas panjang diterapkan, lalu tampil sebagai Bubble TextDisplay di atas kepala
 *   yang hanya terlihat oleh peserta/penonton arena.
 * - Pemain GUGUR & PENONTON: dilarang chat sama sekali (batal tanpa bubble, beri pesan singkat).
 * - Whitelist perintah non-admin: hanya /lb (atau /liarsbar) dengan subcommand
 *   leave, rules, stats, keys, ready. Semua perintah lain (termasuk msg/tell/w/say/me/r/reply/
 *   teammsg/tm/m/whisper/pm/mail, versi namespace minecraft:msg, dan alias plugin lain) diblokir.
 */
public class ArenaChatAndCommandListener implements Listener {

    private static final Set<String> ALLOWED_BASE_COMMANDS = Set.of(
            "lb", "liarsbar", "liarsbarmc:lb", "liarsbarmc:liarsbar"
    );

    private static final Set<String> ALLOWED_SUBCOMMANDS = Set.of(
            "leave", "rules", "stats", "keys", "ready"
    );

    private final LiarsBarPlugin plugin;
    private final GameManager gameManager;
    private final Map<UUID, Long> chatRateLimits = new ConcurrentHashMap<>();

    public ArenaChatAndCommandListener(LiarsBarPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAsyncChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null || !rm.isRunning()) {
            return;
        }

        // Selama pertandingan, pesan pemain di arena TIDAK PERNAH masuk chat umum
        event.setCancelled(true);

        PlayerState state = rm.getState(player.getUniqueId());
        boolean isAliveParticipant = state != null && state.isAlive();

        if (!isAliveParticipant) {
            Bukkit.getScheduler().runTask(plugin, () ->
                    plugin.getMessageManager().send(player, "security.dead-cannot-chat"));
            return;
        }

        ConfigManager cfg = plugin.getConfigManager();
        if (!cfg.isChatBubbleEnabled()) {
            return;
        }

        long now = System.currentTimeMillis();
        Long last = chatRateLimits.get(player.getUniqueId());
        if (last != null && (now - last) < cfg.getChatBubbleRateLimitMs()) {
            Bukkit.getScheduler().runTask(plugin, () ->
                    plugin.getMessageManager().send(player, "security.chat-rate-limited"));
            return;
        }
        chatRateLimits.put(player.getUniqueId(), now);

        String plain = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        if (plain.isEmpty()) {
            return;
        }
        int maxLen = cfg.getChatBubbleMaxLength();
        if (plain.length() > maxLen) {
            plain = plain.substring(0, maxLen) + "...";
        }
        final String sanitizedPlain = plain;

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            RoundManager activeRm = gameManager.getPlayerRoundManager(player.getUniqueId());
            if (activeRm != null && activeRm.isRunning()) {
                activeRm.showPlayerChatBubble(player, sanitizedPlain);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("liarsbar.admin")) {
            return;
        }
        RoundManager rm = gameManager.getPlayerRoundManager(player.getUniqueId());
        if (rm == null) {
            return;
        }

        if (!isAllowedNonAdminCommand(event.getMessage())) {
            event.setCancelled(true);
            plugin.getMessageManager().send(player, "security.command-blocked");
        }
    }

    /**
     * Validasi WHITELIST ketat untuk non-admin di arena.
     * Menolak semua perintah di luar daftar izin (termasuk namespace seperti /minecraft:msg).
     */
    public static boolean isAllowedNonAdminCommand(String rawCommand) {
        if (rawCommand == null) return false;
        String trimmed = rawCommand.trim();
        if (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.isEmpty()) return false;

        String[] parts = trimmed.split("\\s+");
        String base = parts[0].toLowerCase(Locale.ROOT);
        if (!ALLOWED_BASE_COMMANDS.contains(base)) {
            return false;
        }
        if (parts.length < 2) {
            return false;
        }
        String sub = parts[1].toLowerCase(Locale.ROOT);
        return ALLOWED_SUBCOMMANDS.contains(sub);
    }
}
