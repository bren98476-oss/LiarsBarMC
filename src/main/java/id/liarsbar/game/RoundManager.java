package id.liarsbar.game;

import id.liarsbar.arena.ArenaData;
import id.liarsbar.arena.TableSeatLayout;
import id.liarsbar.arena.TableSeatLayout.SeatPosition;
import id.liarsbar.cinematic.CinematicDirector;
import id.liarsbar.core.ConfigManager;
import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.core.MessageManager;
import id.liarsbar.core.PlayerStatsManager;
import id.liarsbar.game.BalanceCalculator.MatchBalanceProfile;
import id.liarsbar.game.PlayerState.SavedPlayerSnapshot;
import id.liarsbar.input.GameAction;
import id.liarsbar.listener.VoiceChatHook;
import id.liarsbar.visual.HologramManager;
import id.liarsbar.visual.HudManager;
import id.liarsbar.visual.ParticleFX;
import id.liarsbar.visual.SoundFX;
import id.liarsbar.visual.TableVisualManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Mesin pengelola pertandingan Liar's Bar v2.1.0 (2 hingga 40 pemain):
 * - Privasi kartu via VisibilityService & display meja pribadi.
 * - Reconnect grace period (45d default) + snapshot disk crash-safe.
 * - Dealer acak tiap ronde + BalanceCalculator (Sudden Death & skala chamber besar).
 * - Urutan ronde: bagi kartu -> giliran -> reveal -> revolver prepare -> trigger window -> eliminasi/lanjut.
 * - Ready-check lobi, round log sidebar, dan detak jantung tegang saat chamber hampir penuh.
 */
public class RoundManager {

    public enum MatchPhase {
        WAITING_LOBBY,
        LOBBY_COUNTDOWN,
        INTRO_CINEMATIC,
        DEALING_CARDS,
        ACTIVE_TURN,
        THROWING_CARDS,
        REVEALING_LIAR,
        ROULETTE_PREPARE,
        TRIGGER_WINDOW,
        ROULETTE_PUNISHMENT,
        WINNER_CELEBRATION
    }

    private final LiarsBarPlugin plugin;
    private final ArenaData arena;
    private final GameManager gameManager;
    private final Random random = new Random();

    private final Set<UUID> lobbyPlayers = new LinkedHashSet<>();
    private final Set<UUID> readyLobbyPlayers = new HashSet<>();
    private final Map<UUID, SavedPlayerSnapshot> lobbySnapshots = new HashMap<>();
    private final Map<UUID, SavedPlayerSnapshot> externalSpectators = new LinkedHashMap<>();

    private final Map<UUID, PlayerState> states = new LinkedHashMap<>();
    private final List<UUID> turnOrder = new ArrayList<>();
    private final TurnTimer turnTimer = new TurnTimer();
    private final Set<UUID> internalGameModeWhitelist = new HashSet<>();
    private final List<String> recentRoundLog = new ArrayList<>(6);

    private final TableVisualManager tableVisualManager;
    private final HologramManager hologramManager;
    private final HudManager hudManager;

    private MatchPhase phase = MatchPhase.WAITING_LOBBY;
    private MatchBalanceProfile activeBalanceProfile = null;
    private int lobbyCountdownTicks = 0;
    private int roundNumber = 0;
    private boolean suddenDeathAnnounced = false;
    private CardType currentTarget = CardType.KING;
    private long lastKnownGlobalTick = 0L;

    private UUID currentDealerId = null;
    private UUID currentTurnPlayer = null;
    private UUID lastPlayedPlayer = null;
    private final List<CardType> lastPlayedCards = new ArrayList<>();
    private final Map<UUID, Long> clickCooldowns = new HashMap<>();

    // State khusus fase TRIGGER_WINDOW (Fase 2.2)
    private UUID triggerShooterId = null;
    private ItemDisplay triggerHeldGun = null;
    private boolean triggerWillExplode = false;
    private int triggerTotalTicks = 160;
    private int triggerRemainingTicks = 0;
    private boolean triggerWaitExtraUsed = false;
    private boolean triggerConfirmArmed = false;

    public RoundManager(LiarsBarPlugin plugin, ArenaData arena, GameManager gameManager) {
        this.plugin = plugin;
        this.arena = arena;
        this.gameManager = gameManager;
        this.tableVisualManager = new TableVisualManager(plugin, arena);
        this.hologramManager = new HologramManager(plugin, arena);
        this.hudManager = new HudManager(plugin, arena);
    }

    public ArenaData getArena() { return arena; }
    public MatchPhase getPhase() { return phase; }
    public boolean isRunning() { return phase != MatchPhase.WAITING_LOBBY && phase != MatchPhase.LOBBY_COUNTDOWN; }
    public boolean isInputLocked() { return phase != MatchPhase.ACTIVE_TURN && phase != MatchPhase.TRIGGER_WINDOW; }
    public int getRoundNumber() { return roundNumber; }
    public CardType getCurrentTarget() { return currentTarget; }
    public UUID getCurrentTurnPlayer() { return currentTurnPlayer; }
    public UUID getLastPlayedPlayer() { return lastPlayedPlayer; }
    public List<CardType> getLastPlayedCards() { return Collections.unmodifiableList(lastPlayedCards); }
    public TurnTimer getTurnTimer() { return turnTimer; }
    public PlayerState getState(UUID uuid) { return states.get(uuid); }
    public Collection<PlayerState> getAllStates() { return Collections.unmodifiableCollection(states.values()); }
    public TableVisualManager getTableVisualManager() { return tableVisualManager; }
    public HologramManager getHologramManager() { return hologramManager; }
    public HudManager getHudManager() { return hudManager; }
    public List<String> getRecentRoundLog() { return Collections.unmodifiableList(recentRoundLog); }
    public boolean isInternalGameModeChangeAllowed(UUID uuid) { return internalGameModeWhitelist.contains(uuid); }

    public PlayerState getTriggerShooterState() {
        return triggerShooterId != null ? states.get(triggerShooterId) : null;
    }

    public int getTriggerSecondsRemaining() {
        return Math.max(0, (int) Math.ceil(triggerRemainingTicks / 20.0));
    }

    public float getTriggerProgressRatio() {
        if (triggerTotalTicks <= 0) return 0f;
        return Math.max(0f, Math.min(1f, triggerRemainingTicks / (float) triggerTotalTicks));
    }

    public boolean hasParticipant(UUID uuid) {
        return lobbyPlayers.contains(uuid) || states.containsKey(uuid) || externalSpectators.containsKey(uuid);
    }

    public boolean isSpectating(UUID uuid) {
        if (externalSpectators.containsKey(uuid)) return true;
        PlayerState st = states.get(uuid);
        return isRunning() && st != null && !st.isAlive();
    }

    public int getTotalInitialPlayers() { return states.size(); }

    public List<PlayerState> getAliveStates() {
        List<PlayerState> list = new ArrayList<>();
        for (UUID id : turnOrder) {
            PlayerState st = states.get(id);
            if (st != null && st.isAlive()) list.add(st);
        }
        return list;
    }

    public void setPlayerGameModeSafe(Player player, GameMode mode) {
        if (player == null) return;
        UUID id = player.getUniqueId();
        internalGameModeWhitelist.add(id);
        try {
            player.setGameMode(mode);
        } finally {
            internalGameModeWhitelist.remove(id);
        }
    }

    /**
     * Detak terpusat 20 TPS dipanggil oleh GameManager.
     */
    public void tick(long globalTick) {
        this.lastKnownGlobalTick = globalTick;
        ConfigManager cfg = plugin.getConfigManager();

        if (phase == MatchPhase.LOBBY_COUNTDOWN) {
            lobbyPlayers.removeIf(id -> Bukkit.getPlayer(id) == null);
            readyLobbyPlayers.retainAll(lobbyPlayers);
            if (lobbyPlayers.size() < cfg.getMinPlayers()
                    || (cfg.isReadyCheckEnabled() && readyLobbyPlayers.size() < lobbyPlayers.size())) {
                phase = MatchPhase.WAITING_LOBBY;
                broadcastPath("lobby.countdown-cancelled", "min", String.valueOf(cfg.getMinPlayers()));
                return;
            }
            if (lobbyCountdownTicks > 0) {
                if (lobbyCountdownTicks % 20 == 0) {
                    int sec = lobbyCountdownTicks / 20;
                    if (sec <= 5 || sec == 10 || sec == 20) {
                        broadcastPath("lobby.countdown-tick", "arena", arena.getName(), "seconds", String.valueOf(sec));
                        for (UUID id : new ArrayList<>(lobbyPlayers)) {
                            Player p = Bukkit.getPlayer(id);
                            if (p != null) plugin.getSoundFX().playTimerTick(p, sec <= 3);
                        }
                    }
                }
                lobbyCountdownTicks--;
                if (lobbyCountdownTicks <= 0) startMatch(null);
            }
            return;
        }

        if (!isRunning()) return;

        // 1. Kelola masa tunggu reconnect (Fase 1.4)
        if (globalTick % 10 == 0) {
            checkDisconnectTimeouts();
        }

        // 2. Kelola bubble chat kedaluwarsa (Fase 1.2)
        tableVisualManager.tickChatBubbles(globalTick);

        // 3. Detak fase TRIGGER_WINDOW (Fase 2.2)
        if (phase == MatchPhase.TRIGGER_WINDOW) {
            tickTriggerWindow(globalTick);
        }

        // 4. Detak Turn Timer saat pemain aktif berpikir
        if (phase == MatchPhase.ACTIVE_TURN) {
            if (turnTimer.isWarningSecondBoundary()) {
                int secLeft = turnTimer.getRemainingSeconds();
                Player current = currentTurnPlayer != null ? Bukkit.getPlayer(currentTurnPlayer) : null;
                if (current != null) plugin.getSoundFX().playTimerTick(current, secLeft <= 3);
            }
            if (turnTimer.tick()) {
                handleTurnTimeout();
            }
        }

        // 5. Detak jantung makin cepat saat chamber hampir penuh (Fase 2.6 BONUS)
        if (phase == MatchPhase.ACTIVE_TURN || phase == MatchPhase.TRIGGER_WINDOW) {
            tickHighTensionHeartbeat(globalTick);
        }

        // 6. Pembaruan HUD & Hologram hemat TPS
        if (globalTick % 10 == 0) {
            hudManager.updateAll(this);
            if (cfg.isSeatHologramsEnabled() && globalTick % 20 == 0) {
                hologramManager.updateAll(this);
            }
        }

        // 7. Partikel atmosfer ruang bar (degradasi otomatis bila TPS < 18)
        if (cfg.isAmbientParticlesEnabled()
                && !plugin.getCinematicDirector().getEngine().isDegradedTps()
                && globalTick % cfg.getAmbientIntervalTicks() == 0) {
            Location center = arena.getTableCenter();
            if (center != null) {
                boolean highScale = states.size() > cfg.getHighPlayerOptimizationThreshold();
                plugin.getParticleFX().spawnBarAmbience(center,
                        TableSeatLayout.resolveEffectiveRadius(arena.getCustomTableRadius(), states.size()), highScale);
            }
        }
    }

    private void tickHighTensionHeartbeat(long globalTick) {
        if (plugin.getCinematicDirector().getEngine().isDegradedTps()) return;
        UUID focusId = (phase == MatchPhase.TRIGGER_WINDOW) ? triggerShooterId : currentTurnPlayer;
        if (focusId == null) return;
        PlayerState st = states.get(focusId);
        if (st == null || !st.isAlive()) return;
        int remainingSlots = st.getMaxChambers() - st.getShotsTaken();
        if (remainingSlots <= 2) {
            int interval = remainingSlots <= 1 ? 10 : 18;
            if (globalTick % interval == 0) {
                Player p = Bukkit.getPlayer(focusId);
                if (p != null) {
                    plugin.getSoundFX().playHeartbeat(List.of(p), p.getLocation(), remainingSlots <= 1 ? 1.35f : 1.05f);
                }
            }
        }
    }

    private void tickTriggerWindow(long globalTick) {
        if (triggerRemainingTicks > 0) {
            if (triggerRemainingTicks % 20 == 0) {
                Player shooter = triggerShooterId != null ? Bukkit.getPlayer(triggerShooterId) : null;
                if (shooter != null) {
                    plugin.getSoundFX().playTimerTick(shooter, getTriggerSecondsRemaining() <= 3);
                }
            }
            triggerRemainingTicks--;
            return;
        }

        // Waktu jendela tarik pelatuk habis!
        PlayerState shooterState = triggerShooterId != null ? states.get(triggerShooterId) : null;
        String shooterName = shooterState != null ? plugin.getMessageManager().escapePlayerInput(shooterState.getPlayerName()) : "Pemain";

        if ("WAIT_EXTRA".equalsIgnoreCase(plugin.getConfigManager().getTriggerTimeoutAction()) && !triggerWaitExtraUsed) {
            triggerWaitExtraUsed = true;
            triggerRemainingTicks = 80; // Tambahan 4 detik sekali
            triggerTotalTicks = 80;
            broadcastPath("game.trigger-wait-extra", "player", shooterName);
            return;
        }

        broadcastPath("game.trigger-timeout-fire", "player", shooterName);
        executeTriggerShot();
    }

    public void showPlayerChatBubble(Player speaker, String sanitizedPlain) {
        if (!isRunning()) return;
        PlayerState st = states.get(speaker.getUniqueId());
        if (st == null || !st.isAlive()) return;
        tableVisualManager.showChatBubble(speaker, sanitizedPlain, getOnlineParticipants(), lastKnownGlobalTick);
    }

    /**
     * Ready-check lobi (/lb ready) — Fase 2.6 BONUS.
     */
    public void toggleReady(Player player) {
        MessageManager msg = plugin.getMessageManager();
        if (isRunning() || !lobbyPlayers.contains(player.getUniqueId())) {
            msg.send(player, "lobby.ready-only-lobby");
            return;
        }
        UUID uid = player.getUniqueId();
        boolean nowReady;
        if (readyLobbyPlayers.contains(uid)) {
            readyLobbyPlayers.remove(uid);
            nowReady = false;
        } else {
            readyLobbyPlayers.add(uid);
            nowReady = true;
        }
        broadcastPath(nowReady ? "lobby.ready-set" : "lobby.ready-unset",
                "player", msg.escapePlayerInput(player.getName()),
                "ready", String.valueOf(readyLobbyPlayers.size()),
                "total", String.valueOf(lobbyPlayers.size()));
        maybeTriggerLobbyCountdown();
    }

    private void maybeTriggerLobbyCountdown() {
        ConfigManager cfg = plugin.getConfigManager();
        if (phase != MatchPhase.WAITING_LOBBY || cfg.getAutoStartCountdownSeconds() <= 0) return;
        if (lobbyPlayers.size() < cfg.getAutoStartMinPlayers()) return;
        if (cfg.isReadyCheckEnabled() && readyLobbyPlayers.size() < lobbyPlayers.size()) return;
        phase = MatchPhase.LOBBY_COUNTDOWN;
        lobbyCountdownTicks = cfg.getAutoStartCountdownSeconds() * 20;
    }

    public void joinLobby(Player player) {
        MessageManager msg = plugin.getMessageManager();
        ConfigManager cfg = plugin.getConfigManager();
        UUID uuid = player.getUniqueId();

        if (isRunning()) {
            msg.send(player, "lobby.already-running", "arena", arena.getName());
            return;
        }
        if (lobbyPlayers.contains(uuid)) {
            msg.send(player, "lobby.already-joined", "arena", arena.getName());
            return;
        }
        int effectiveMax = Math.min(arena.getMaxPlayers(), cfg.getHardMaxPlayers());
        if (lobbyPlayers.size() >= effectiveMax) {
            msg.send(player, "lobby.arena-full",
                    "arena", arena.getName(),
                    "count", String.valueOf(lobbyPlayers.size()),
                    "max", String.valueOf(effectiveMax));
            return;
        }

        gameManager.registerPlayerArena(uuid, this);
        SavedPlayerSnapshot snap = new SavedPlayerSnapshot(player);
        lobbySnapshots.put(uuid, snap);
        plugin.getSnapshotStorage().saveSnapshot(uuid, snap);
        lobbyPlayers.add(uuid);

        Location lobbyLoc = arena.getLobbyLocation();
        if (lobbyLoc != null && lobbyLoc.getWorld() != null) player.teleport(lobbyLoc);
        if (cfg.isAutoSendPackOnArenaJoin()) plugin.sendConfiguredResourcePack(player);

        broadcastPath("lobby.joined",
                "player", msg.escapePlayerInput(player.getName()),
                "arena", arena.getName(),
                "count", String.valueOf(lobbyPlayers.size()),
                "max", String.valueOf(effectiveMax));

        maybeTriggerLobbyCountdown();
    }

    public void joinSpectator(Player player) {
        MessageManager msg = plugin.getMessageManager();
        UUID uuid = player.getUniqueId();

        if (!arena.isReady()) {
            msg.send(player, "admin.table-not-set", "arena", arena.getName());
            return;
        }
        if (hasParticipant(uuid)) {
            msg.send(player, "lobby.already-joined", "arena", arena.getName());
            return;
        }

        gameManager.registerPlayerArena(uuid, this);
        SavedPlayerSnapshot snap = new SavedPlayerSnapshot(player);
        externalSpectators.put(uuid, snap);
        plugin.getSnapshotStorage().saveSnapshot(uuid, snap);

        player.getInventory().clear();
        setPlayerGameModeSafe(player, GameMode.SPECTATOR);
        Location specLoc = arena.getSpectatorSpawnLocation();
        if (specLoc != null) player.teleport(specLoc);

        if (plugin.getConfigManager().isAutoSendPackOnArenaJoin()) plugin.sendConfiguredResourcePack(player);
        plugin.getVoiceChatHook().movePlayerToSpectatorChannel(player);
        hudManager.attachViewer(player, this);
        msg.send(player, "lobby.spectate-joined", "arena", arena.getName());
    }

    /**
     * Fase 1.4 — Penanganan Disconnect/Kick/Timeout saat pertandingan berlangsung (Grace Period Reconnect).
     */
    public void handleDisconnectDuringMatch(Player player) {
        UUID uuid = player.getUniqueId();

        // Jika bukan dalam pertandingan aktif (lobi/penonton eksternal), keluarkan langsung
        if (!isRunning() || externalSpectators.containsKey(uuid)) {
            leavePlayer(player, true, false);
            return;
        }

        PlayerState state = states.get(uuid);
        if (state == null || !state.isAlive()) {
            leavePlayer(player, true, false);
            return;
        }

        int graceSec = plugin.getConfigManager().getReconnectGracePeriodSeconds();
        long deadline = System.currentTimeMillis() + (graceSec * 1000L);
        state.setDisconnected(true, deadline);

        plugin.getCinematicDirector().releasePlayerFromPovIfActive(player);
        hudManager.detachViewer(player);
        plugin.getVoiceChatHook().restorePlayerChannel(player);
        plugin.getSnapshotStorage().saveSnapshot(uuid, state.getSnapshot());

        broadcastPath("security.disconnect-grace-start",
                "player", plugin.getMessageManager().escapePlayerInput(state.getPlayerName()),
                "seconds", String.valueOf(graceSec));

        // Jika sedang gilirannya, tangani agar meja tidak macet
        if (phase == MatchPhase.ACTIVE_TURN && uuid.equals(currentTurnPlayer)) {
            if (plugin.getConfigManager().isAutoThrowIfDisconnectedTurn() && !state.getHand().isEmpty()) {
                autoThrowForOfflineState(state);
            } else {
                advanceTurnOrForceReveal(uuid);
            }
        } else if (phase == MatchPhase.TRIGGER_WINDOW && uuid.equals(triggerShooterId)) {
            // Jika sedang memegang revolver di TRIGGER_WINDOW, langsung tembakkan
            executeTriggerShot();
        }
    }

    /**
     * Fase 1.4 — Memulihkan pemain yang kembali menyambung dalam masa tunggu reconnect.
     */
    public boolean tryReconnect(Player player) {
        UUID uuid = player.getUniqueId();
        PlayerState state = states.get(uuid);
        if (!isRunning() || state == null || !state.isAlive() || !state.isDisconnected()) {
            return false;
        }

        state.setDisconnected(false, 0L);
        player.getInventory().clear();
        setPlayerGameModeSafe(player, GameMode.ADVENTURE);
        player.setFoodLevel(20);
        player.setSaturation(20.0f);

        if (state.getSeatPosition() != null) {
            player.teleport(state.getSeatPosition().playerHeadLocation());
        }
        if (state.getSeatEntity() != null && !state.getSeatEntity().isDead()) {
            state.getSeatEntity().addPassenger(player);
        }

        hudManager.attachViewer(player, this);
        plugin.getVoiceChatHook().assignAlivePlayerChannel(player, arena.getName());
        refreshPlayerHotbar(player, state);
        tableVisualManager.updatePlayerTableCards(state, getOnlineParticipants());
        hologramManager.updateAll(this);

        broadcastPath("security.reconnect-restored",
                "player", plugin.getMessageManager().escapePlayerInput(player.getName()));
        return true;
    }

    private void checkDisconnectTimeouts() {
        long now = System.currentTimeMillis();
        for (PlayerState st : new ArrayList<>(states.values())) {
            if (st.isAlive() && st.isDisconnected() && now >= st.getDisconnectDeadlineMillis()) {
                broadcastPath("security.reconnect-expired",
                        "player", plugin.getMessageManager().escapePlayerInput(st.getPlayerName()));
                st.setDisconnected(false, 0L);
                st.getHand().clear();
                st.getSelectedIndices().clear();
                tableVisualManager.clearPlayerTableCards(st.getPlayerId());
                eliminatePlayerAtTable(st, null, false);
                gameManager.unregisterPlayerArena(st.getPlayerId());
                if (!checkWinCondition() && phase == MatchPhase.ACTIVE_TURN && st.getPlayerId().equals(currentTurnPlayer)) {
                    advanceTurnOrForceReveal(st.getPlayerId());
                }
            }
        }
    }

    /**
     * Keluar permanen (/lb leave atau /lb kick) — menangani semua edge case (penuduh/tertuduh/penembak/tersisa <2).
     */
    public void leavePlayer(Player player, boolean isDisconnect, boolean kickedByAdmin) {
        UUID uuid = player.getUniqueId();
        MessageManager msg = plugin.getMessageManager();

        SavedPlayerSnapshot extSnap = externalSpectators.remove(uuid);
        if (extSnap != null) {
            hudManager.detachViewer(player);
            plugin.getVoiceChatHook().restorePlayerChannel(player);
            restoreSnapshotAndClearDisk(uuid, player, extSnap);
            gameManager.unregisterPlayerArena(uuid);
            if (!isDisconnect && !kickedByAdmin) {
                msg.send(player, "lobby.left",
                        "player", msg.escapePlayerInput(player.getName()),
                        "arena", arena.getName(),
                        "count", String.valueOf(getAliveStates().size()),
                        "max", String.valueOf(arena.getMaxPlayers()));
            }
            return;
        }

        if (!isRunning()) {
            readyLobbyPlayers.remove(uuid);
            if (lobbyPlayers.remove(uuid)) {
                SavedPlayerSnapshot snap = lobbySnapshots.remove(uuid);
                if (snap != null) restoreSnapshotAndClearDisk(uuid, player, snap);
                gameManager.unregisterPlayerArena(uuid);
                broadcastPath("lobby.left",
                        "player", msg.escapePlayerInput(player.getName()),
                        "arena", arena.getName(),
                        "count", String.valueOf(lobbyPlayers.size()),
                        "max", String.valueOf(arena.getMaxPlayers()));
            }
            return;
        }

        PlayerState state = states.get(uuid);
        if (state == null) {
            gameManager.unregisterPlayerArena(uuid);
            return;
        }

        boolean wasAlive = state.isAlive();
        boolean wasTheirTurn = uuid.equals(currentTurnPlayer);
        boolean wasTriggerShooter = uuid.equals(triggerShooterId);

        plugin.getCinematicDirector().releasePlayerFromPovIfActive(player);
        hudManager.detachViewer(player);
        plugin.getVoiceChatHook().restorePlayerChannel(player);
        plugin.getVisibilityService().restorePlayerEquipmentForOthers(player, getOnlineParticipants());

        state.setAlive(false);
        state.setDisconnected(false, 0L);
        state.getHand().clear();
        state.getSelectedIndices().clear();
        tableVisualManager.clearPlayerTableCards(uuid);
        tableVisualManager.setSeatRevolverVisible(uuid, false);

        if (wasAlive && plugin.getConfigManager().isSpawnCorpseMannequin()) {
            tableVisualManager.spawnEliminatedCorpseMarker(player, state, getOnlineParticipants());
        }
        EntityCleanupUtil.safeRemove(state.getSeatEntity());

        restoreSnapshotAndClearDisk(uuid, player, state.getSnapshot());
        states.remove(uuid);
        turnOrder.remove(uuid);
        lobbyPlayers.remove(uuid);
        lobbySnapshots.remove(uuid);
        gameManager.unregisterPlayerArena(uuid);

        if (wasAlive) {
            String safeName = msg.escapePlayerInput(player.getName());
            if (kickedByAdmin) {
                broadcastPath("lobby.kicked-broadcast", "player", safeName, "arena", arena.getName());
            } else {
                broadcastPath("game.quit-eliminated", "player", safeName);
            }

            if (checkWinCondition()) return;

            if (wasTriggerShooter && (phase == MatchPhase.ROULETTE_PREPARE || phase == MatchPhase.TRIGGER_WINDOW)) {
                cleanupTriggerWindowState();
                beginNewRound(findNextAlivePlayer(uuid, false), null);
            } else if (wasTheirTurn && phase == MatchPhase.ACTIVE_TURN) {
                advanceTurnOrForceReveal(uuid);
            }
        }
    }

    private void restoreSnapshotAndClearDisk(UUID uuid, Player player, SavedPlayerSnapshot snap) {
        internalGameModeWhitelist.add(uuid);
        try {
            snap.restore(player, arena.getLobbyLocation());
        } finally {
            internalGameModeWhitelist.remove(uuid);
        }
        plugin.getSnapshotStorage().deleteSnapshot(uuid);
    }

    public boolean startMatch(Player starter) {
        MessageManager msg = plugin.getMessageManager();
        ConfigManager cfg = plugin.getConfigManager();

        if (isRunning()) {
            if (starter != null) msg.send(starter, "lobby.already-running", "arena", arena.getName());
            return false;
        }
        if (!arena.isReady()) {
            if (starter != null) msg.send(starter, "admin.table-not-set", "arena", arena.getName());
            return false;
        }

        lobbyPlayers.removeIf(id -> Bukkit.getPlayer(id) == null);
        if (lobbyPlayers.size() < cfg.getMinPlayers()) {
            if (starter != null) msg.send(starter, "admin.not-enough-players", "min", String.valueOf(cfg.getMinPlayers()));
            return false;
        }

        states.clear();
        turnOrder.clear();
        recentRoundLog.clear();
        turnOrder.addAll(lobbyPlayers);
        Collections.shuffle(turnOrder, random);
        roundNumber = 0;
        suddenDeathAnnounced = false;
        lastPlayedPlayer = null;
        lastPlayedCards.clear();

        Location tableCenter = arena.getTableCenter();
        int totalPlayers = turnOrder.size();

        // Hitung balance profil untuk 2-40 pemain (Fase 2.5)
        this.activeBalanceProfile = BalanceCalculator.computeProfile(
                totalPlayers,
                arena.getGameModeType(),
                arena.getMaxChambers(),
                cfg.isAutoScaleLargeTables(),
                cfg.isSuddenDeathEnabled(),
                cfg.getSuddenDeathStartRound()
        );

        int effectiveChambers = activeBalanceProfile.chambers();
        int startingBullets = activeBalanceProfile.startingBullets();

        List<SeatPosition> seatLayout = TableSeatLayout.computeSeats(
                tableCenter, totalPlayers, arena.getCustomTableRadius(), arena.getTableShape()
        );

        for (int i = 0; i < totalPlayers; i++) {
            UUID uuid = turnOrder.get(i);
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) continue;

            SavedPlayerSnapshot existingSnap = lobbySnapshots.remove(uuid);
            PlayerState state = new PlayerState(p, effectiveChambers, startingBullets, random, existingSnap);
            plugin.getSnapshotStorage().saveSnapshot(uuid, state.getSnapshot());

            SeatPosition seatPos = seatLayout.get(i);
            state.setSeatPosition(seatPos);

            ArmorStand seatStand = (ArmorStand) tableCenter.getWorld().spawnEntity(
                    seatPos.seatMountLocation(), EntityType.ARMOR_STAND
            );
            seatStand.setInvisible(true);
            seatStand.setMarker(true);
            seatStand.setGravity(false);
            seatStand.setInvulnerable(true);
            seatStand.setSilent(true);
            seatStand.setBasePlate(false);
            EntityCleanupUtil.markTemporary(plugin, seatStand, arena.getName());
            state.setSeatEntity(seatStand);

            p.getInventory().clear();
            setPlayerGameModeSafe(p, GameMode.ADVENTURE);
            p.setFoodLevel(20);
            p.setSaturation(20.0f);
            p.teleport(seatPos.playerHeadLocation());
            seatStand.addPassenger(p);

            states.put(uuid, state);
            plugin.getStatsManager().addGamePlayed(uuid, p.getName());
            plugin.getVoiceChatHook().assignAlivePlayerChannel(p, arena.getName());
            hudManager.attachViewer(p, this);
        }

        lobbyPlayers.clear();
        readyLobbyPlayers.clear();

        tableVisualManager.spawnInitialTableProps(states.values());
        hologramManager.spawnHolograms(states.values(), cfg.isSeatHologramsEnabled());

        broadcastRawPath("game.started-banner",
                "arena", arena.getName(),
                "count", String.valueOf(states.size()),
                "mode", arena.getGameModeType().getDisplayName(),
                "chambers", String.valueOf(effectiveChambers));

        Runnable afterWalk = () -> {
            if (states.isEmpty()) return;
            if (cfg.isIntroCinematicEnabled()) {
                phase = MatchPhase.INTRO_CINEMATIC;
                CardType previewTarget = DeckManager.pickRandomTarget(random);
                this.currentTarget = previewTarget;
                plugin.getCinematicDirector().playIntroCinematic(this, previewTarget, () -> beginNewRound(turnOrder.get(0), previewTarget));
            } else {
                beginNewRound(turnOrder.get(0), null);
            }
        };

        if (cfg.isWalkIntroEnabled() && !arena.getComplexSpawnPoints().isEmpty()) {
            phase = MatchPhase.INTRO_CINEMATIC;
            plugin.getCinematicDirector().playStartWalkIntro(this, afterWalk);
        } else {
            afterWalk.run();
        }
        return true;
    }

    public void stopMatch(boolean forcedByAdmin) {
        turnTimer.stop();
        cleanupTriggerWindowState();
        plugin.getCinematicDirector().cancelArenaCinematics(this);

        tableVisualManager.cleanupAll();
        hologramManager.cleanupAll();
        hudManager.cleanupAll();

        List<Player> allBeforeStop = getOnlineParticipants();
        Location fallbackLobby = arena.getLobbyLocation();

        for (PlayerState state : new ArrayList<>(states.values())) {
            Player p = Bukkit.getPlayer(state.getPlayerId());
            if (p != null) {
                plugin.getVoiceChatHook().restorePlayerChannel(p);
                plugin.getVisibilityService().restorePlayerEquipmentForOthers(p, allBeforeStop);
                restoreSnapshotAndClearDisk(state.getPlayerId(), p, state.getSnapshot());
                if (forcedByAdmin) {
                    plugin.getMessageManager().send(p, "admin.force-stopped", "arena", arena.getName());
                }
            }
            EntityCleanupUtil.safeRemove(state.getSeatEntity());
            gameManager.unregisterPlayerArena(state.getPlayerId());
        }

        for (Map.Entry<UUID, SavedPlayerSnapshot> ext : new ArrayList<>(externalSpectators.entrySet())) {
            Player p = Bukkit.getPlayer(ext.getKey());
            if (p != null) {
                plugin.getVoiceChatHook().restorePlayerChannel(p);
                restoreSnapshotAndClearDisk(ext.getKey(), p, ext.getValue());
            }
            gameManager.unregisterPlayerArena(ext.getKey());
        }

        for (UUID lobbyId : new ArrayList<>(lobbyPlayers)) {
            Player p = Bukkit.getPlayer(lobbyId);
            SavedPlayerSnapshot snap = lobbySnapshots.remove(lobbyId);
            if (p != null && snap != null) restoreSnapshotAndClearDisk(lobbyId, p, snap);
            gameManager.unregisterPlayerArena(lobbyId);
        }

        EntityCleanupUtil.purgeArenaEntities(plugin, arena.getName());

        states.clear();
        turnOrder.clear();
        externalSpectators.clear();
        lobbyPlayers.clear();
        readyLobbyPlayers.clear();
        lobbySnapshots.clear();
        lastPlayedCards.clear();
        recentRoundLog.clear();
        lastPlayedPlayer = null;
        currentTurnPlayer = null;
        currentDealerId = null;
        roundNumber = 0;
        suddenDeathAnnounced = false;
        phase = MatchPhase.WAITING_LOBBY;

        plugin.getStatsManager().save();
    }

    /**
     * Fase 2.3 & 2.4 — Memulai ronde baru: pilih dealer acak, bagi kartu tertutup, aktifkan giliran.
     */
    public void beginNewRound(UUID preferredStarter, CardType preselectedTarget) {
        if (states.isEmpty() || checkWinCondition()) return;

        roundNumber++;
        lastPlayedPlayer = null;
        lastPlayedCards.clear();
        tableVisualManager.clearCenterCardPile();

        if (activeBalanceProfile != null && activeBalanceProfile.suddenDeathEnabled()
                && roundNumber >= activeBalanceProfile.suddenDeathStartRound() && !suddenDeathAnnounced) {
            suddenDeathAnnounced = true;
            broadcastPath("game.sudden-death-alert");
        }

        currentTarget = preselectedTarget != null ? preselectedTarget : DeckManager.pickRandomTarget(random);
        List<PlayerState> aliveList = getAliveStates();
        List<CardType> deck = DeckManager.createRoundDeck(aliveList.size(), random);

        // Pilih 1 pemain hidup ACAK sebagai Dealer ronde ini (Fase 2.3)
        PlayerState dealerState = aliveList.get(random.nextInt(aliveList.size()));
        this.currentDealerId = dealerState.getPlayerId();
        String safeDealerName = plugin.getMessageManager().escapePlayerInput(dealerState.getPlayerName());

        int cursor = 0;
        for (PlayerState st : aliveList) {
            st.getHand().clear();
            st.getSelectedIndices().clear();
            st.setLastThrowWasBluff(false);
            for (int c = 0; c < 5; c++) st.getHand().add(deck.get(cursor++));
            plugin.getStatsManager().addRoundPlayed(st.getPlayerId(), st.getPlayerName());
        }

        UUID starterId = preferredStarter;
        if (starterId == null || !states.containsKey(starterId) || !states.get(starterId).isAlive()) {
            starterId = aliveList.get(0).getPlayerId();
        }
        currentTurnPlayer = starterId;

        broadcastPath("game.round-chat",
                "round", String.valueOf(roundNumber),
                "target", currentTarget.getMiniTag(),
                "dealer", safeDealerName,
                "alive", String.valueOf(aliveList.size()),
                "total", String.valueOf(states.size()));

        Title roundTitle = Title.title(
                plugin.getMessageManager().getRaw("game.round-title", "target", currentTarget.getDisplayName()),
                plugin.getMessageManager().getRaw("game.round-subtitle",
                        "round", String.valueOf(roundNumber),
                        "dealer", safeDealerName,
                        "target", currentTarget.getMiniTag()),
                Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(1700), Duration.ofMillis(350))
        );
        for (Player viewer : getOnlineParticipants()) viewer.showTitle(roundTitle);

        phase = MatchPhase.DEALING_CARDS;
        hologramManager.updateAll(this);
        hudManager.updateAll(this);

        plugin.getCinematicDirector().playDealCardsAnimation(this, dealerState, aliveList, () -> {
            if (states.isEmpty()) return;
            refreshAllHotbars();
            List<Player> viewers = getOnlineParticipants();
            for (PlayerState st : getAliveStates()) {
                tableVisualManager.updatePlayerTableCards(st, viewers);
            }
            activateTurn(currentTurnPlayer);
        });
    }

    private void activateTurn(UUID turnPlayerId) {
        this.currentTurnPlayer = turnPlayerId;
        this.phase = MatchPhase.ACTIVE_TURN;

        PlayerState activeState = states.get(turnPlayerId);
        if (activeState == null || !activeState.isAlive()) {
            advanceTurnOrForceReveal(turnPlayerId);
            return;
        }

        // Jika giliran jatuh pada pemain yang sedang disconnect (dalam grace period), auto-throw atau skip
        if (activeState.isDisconnected()) {
            if (plugin.getConfigManager().isAutoThrowIfDisconnectedTurn() && !activeState.getHand().isEmpty()) {
                autoThrowForOfflineState(activeState);
            } else {
                advanceTurnOrForceReveal(turnPlayerId);
            }
            return;
        }

        int aliveCount = getAliveStates().size();
        int turnSeconds = plugin.getConfigManager().resolveTurnSeconds(
                aliveCount, arena.getGameModeType(), arena.getCustomTurnSeconds()
        );
        turnTimer.start(turnSeconds);

        if (activeState.getSeatPosition() != null) {
            tableVisualManager.moveSpotlightTo(activeState.getSeatPosition().spotlightLocation());
        }

        refreshAllHotbars();
        hologramManager.updateAll(this);
        hudManager.updateAll(this);

        Player activePlayer = Bukkit.getPlayer(turnPlayerId);
        String activeName = plugin.getMessageManager().escapePlayerInput(activeState.getPlayerName());
        broadcastPath("game.turn-announce", "player", activeName, "seconds", String.valueOf(turnSeconds));
        if (activePlayer != null) plugin.getSoundFX().playTurnAlert(activePlayer);
    }

    public void handleCardSelectToggle(Player player, int slot) {
        if (phase != MatchPhase.ACTIVE_TURN) return;
        PlayerState state = states.get(player.getUniqueId());
        if (state == null || !state.isAlive()) return;
        if (state.toggleSelect(slot)) {
            plugin.getSoundFX().playCardSelect(player, state.getSelectedIndices().contains(slot));
            refreshPlayerHotbar(player, state);
            tableVisualManager.updatePlayerTableCards(state, getOnlineParticipants());
            hudManager.updatePlayerActionBar(player, this);
        }
    }

    private void autoThrowForOfflineState(PlayerState state) {
        if (state.getHand().isEmpty()) {
            advanceTurnOrForceReveal(state.getPlayerId());
            return;
        }
        state.getSelectedIndices().clear();
        state.getSelectedIndices().add(random.nextInt(state.getHand().size()));
        performThrowCommit(state, null);
    }

    public void handleThrowSelectedCards(Player player, boolean autoFromAfk) {
        if (phase != MatchPhase.ACTIVE_TURN) return;
        UUID uuid = player.getUniqueId();
        if (!uuid.equals(currentTurnPlayer)) {
            PlayerState cur = currentTurnPlayer != null ? states.get(currentTurnPlayer) : null;
            plugin.getMessageManager().send(player, "game.not-your-turn",
                    "player", cur != null ? plugin.getMessageManager().escapePlayerInput(cur.getPlayerName()) : "-");
            return;
        }
        PlayerState state = states.get(uuid);
        if (state == null || !state.isAlive() || state.getHand().isEmpty()) return;

        if (autoFromAfk) {
            state.getSelectedIndices().clear();
            state.getSelectedIndices().add(random.nextInt(state.getHand().size()));
        } else {
            if (state.getSelectedIndices().isEmpty()) {
                plugin.getMessageManager().send(player, "game.select-cards-first");
                return;
            }
            state.resetAfkTurns();
        }
        performThrowCommit(state, player);
    }

    private void performThrowCommit(PlayerState state, Player onlinePlayer) {
        UUID uuid = state.getPlayerId();
        if (lastPlayedPlayer != null && !lastPlayedPlayer.equals(uuid)) {
            PlayerState prevThrower = states.get(lastPlayedPlayer);
            if (prevThrower != null && prevThrower.isLastThrowWasBluff()) {
                prevThrower.addMatchLieSucceeded();
                prevThrower.setLastThrowWasBluff(false);
                plugin.getStatsManager().addLieSucceeded(prevThrower.getPlayerId(), prevThrower.getPlayerName());
            }
        }

        turnTimer.stop();
        phase = MatchPhase.THROWING_CARDS;

        List<Integer> descIndices = new ArrayList<>(state.getSelectedIndices());
        descIndices.sort(Collections.reverseOrder());

        lastPlayedCards.clear();
        boolean containsLie = false;
        for (int idx : descIndices) {
            if (idx >= 0 && idx < state.getHand().size()) {
                CardType removed = state.getHand().remove(idx);
                lastPlayedCards.add(removed);
                if (!removed.matchesTarget(currentTarget)) containsLie = true;
            }
        }
        Collections.reverse(lastPlayedCards);
        state.getSelectedIndices().clear();
        state.setLastThrowWasBluff(containsLie);
        state.addMatchCardsThrown(lastPlayedCards.size());
        lastPlayedPlayer = uuid;

        if (onlinePlayer != null) refreshPlayerHotbar(onlinePlayer, state);
        tableVisualManager.updatePlayerTableCards(state, getOnlineParticipants());

        broadcastPath("game.cards-thrown",
                "player", plugin.getMessageManager().escapePlayerInput(state.getPlayerName()),
                "count", String.valueOf(lastPlayedCards.size()),
                "target", currentTarget.getDisplayName(),
                "remaining", String.valueOf(state.getHand().size()));

        Location startHand = state.getSeatPosition() != null
                ? state.getSeatPosition().playerHeadLocation().clone().add(0, -0.25, 0)
                : (onlinePlayer != null ? onlinePlayer.getEyeLocation().add(0, -0.3, 0) : arena.getTableCenter());

        plugin.getCinematicDirector().playCardThrow(this, startHand, lastPlayedCards.size(), () -> {
            if (states.isEmpty()) return;
            advanceTurnOrForceReveal(uuid);
        });
    }

    private void advanceTurnOrForceReveal(UUID afterPlayerId) {
        List<PlayerState> aliveWithCards = new ArrayList<>();
        for (PlayerState st : getAliveStates()) {
            if (!st.getHand().isEmpty()) aliveWithCards.add(st);
        }

        if (lastPlayedPlayer != null && !lastPlayedCards.isEmpty()
                && (aliveWithCards.isEmpty() || (aliveWithCards.size() == 1 && aliveWithCards.get(0).getPlayerId().equals(lastPlayedPlayer)))) {
            UUID forcedAccuserId = findNextAlivePlayer(lastPlayedPlayer, false);
            PlayerState accuserSt = states.get(forcedAccuserId);
            PlayerState accusedSt = states.get(lastPlayedPlayer);
            String accuserName = accuserSt != null ? accuserSt.getPlayerName() : "Lawan";
            String accusedName = accusedSt != null ? accusedSt.getPlayerName() : "Pelempar";

            broadcastPath("game.forced-reveal",
                    "accuser", plugin.getMessageManager().escapePlayerInput(accuserName),
                    "accused", plugin.getMessageManager().escapePlayerInput(accusedName));
            executeCallLiar(forcedAccuserId, accuserName);
            return;
        }

        UUID nextTurn = findNextAlivePlayer(afterPlayerId, true);
        activateTurn(nextTurn);
    }

    public void handleCallLiar(Player accuser) {
        if (phase != MatchPhase.ACTIVE_TURN) return;
        UUID accuserId = accuser.getUniqueId();
        if (!accuserId.equals(currentTurnPlayer)) {
            plugin.getMessageManager().send(accuser, "game.call-not-allowed");
            return;
        }
        if (lastPlayedPlayer == null || lastPlayedCards.isEmpty() || lastPlayedPlayer.equals(accuserId)) {
            plugin.getMessageManager().send(accuser, "game.no-cards-on-table");
            return;
        }
        PlayerState accuserState = states.get(accuserId);
        if (accuserState != null) accuserState.resetAfkTurns();
        executeCallLiar(accuserId, accuser.getName());
    }

    private void executeCallLiar(UUID accuserId, String accuserName) {
        turnTimer.stop();
        phase = MatchPhase.REVEALING_LIAR;
        refreshAllHotbars();

        UUID accusedId = lastPlayedPlayer;
        PlayerState accusedState = states.get(accusedId);
        PlayerState accuserState = states.get(accuserId);
        String accusedName = accusedState != null ? accusedState.getPlayerName() : "Pelempar";
        String safeAccuser = plugin.getMessageManager().escapePlayerInput(accuserName);
        String safeAccused = plugin.getMessageManager().escapePlayerInput(accusedName);

        broadcastPath("game.call-liar-broadcast", "accuser", safeAccuser, "accused", safeAccused);

        Title liarTitle = Title.title(
                plugin.getMessageManager().getRaw("game.call-liar-title"),
                plugin.getMessageManager().getRaw("game.call-liar-subtitle", "accuser", safeAccuser, "accused", safeAccused),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1500), Duration.ofMillis(300))
        );
        for (Player viewer : getOnlineParticipants()) viewer.showTitle(liarTitle);

        boolean allHonest = true;
        List<CardType> cardsSnapshot = new ArrayList<>(lastPlayedCards);
        StringBuilder cardsJoined = new StringBuilder();
        for (int i = 0; i < cardsSnapshot.size(); i++) {
            CardType card = cardsSnapshot.get(i);
            if (!card.matchesTarget(currentTarget)) allHonest = false;
            if (i > 0) cardsJoined.append(", ");
            cardsJoined.append(card.getDisplayName());
        }

        if (allHonest) {
            if (accusedState != null) accusedState.setLastThrowWasBluff(false);
            appendRoundLog("<yellow>" + safeAccuser + "</yellow> ✘ <green>" + safeAccused + "</green> (Jujur)");
        } else {
            if (accuserState != null) {
                accuserState.addMatchAccurateCall();
                plugin.getStatsManager().addAccurateCall(accuserId, accuserName);
            }
            if (accusedState != null) accusedState.setLastThrowWasBluff(false);
            appendRoundLog("<yellow>" + safeAccuser + "</yellow> ✔ <red>" + safeAccused + "</red> (Bohong)");
        }

        final boolean honestResult = allHonest;
        final String cardsText = cardsJoined.toString();
        final UUID punishedPlayerId = honestResult ? accuserId : accusedId;

        tableVisualManager.clearCenterCardPile();

        plugin.getCinematicDirector().playCardRevealCinematic(this, cardsSnapshot, currentTarget, () -> {
            if (states.isEmpty()) return;
            if (honestResult) {
                broadcastPath("game.reveal-honest", "cards", cardsText, "accuser", safeAccuser);
            } else {
                broadcastPath("game.reveal-lied", "cards", cardsText, "accused", safeAccused);
            }
            beginRoulettePrepareAndTriggerWindow(punishedPlayerId);
        });
    }

    /**
     * Fase 2.1 & 2.2:
     * 1) Tentukan hasil RNG secara server-side (plus Sudden Death bila aktif).
     * 2) Mainkan animasi angkat revolver -> buka silinder -> masuk peluru -> putar silinder sheriff -> arahkan ke kepala.
     * 3) Masuk ke TRIGGER_WINDOW (bossbar hitung mundur + pemain bisa chat kata terakhir + tekan TARIK_PELATUK).
     */
    private void beginRoulettePrepareAndTriggerWindow(UUID punishedId) {
        PlayerState targetState = states.get(punishedId);
        if (targetState == null || !targetState.isAlive()) {
            beginNewRound(findNextAlivePlayer(punishedId, false), null);
            return;
        }

        // Sudden Death: setelah ronde N, tiap kekalahan menambahkan peluru ke silinder
        if (activeBalanceProfile != null && activeBalanceProfile.suddenDeathEnabled()
                && roundNumber >= activeBalanceProfile.suddenDeathStartRound()) {
            targetState.addSuddenDeathBullet(random);
        }

        phase = MatchPhase.ROULETTE_PREPARE;
        int extraSteps = (arena.getGameModeType() == GameModeType.TURBO
                && plugin.getConfigManager().isExtraChamberAdvanceAbove20()
                && getAliveStates().size() > 20) ? 2 : 1;

        int upcomingShot = Math.min(targetState.getMaxChambers(), targetState.getShotsTaken() + extraSteps);
        broadcastPath("game.roulette-prepare",
                "player", plugin.getMessageManager().escapePlayerInput(targetState.getPlayerName()),
                "shot", String.valueOf(upcomingShot),
                "chambers", String.valueOf(targetState.getMaxChambers()));

        // Hasil tembakan ditentukan di server (adil & anti-manipulasi kecepatan tombol)
        boolean willFire = targetState.pullTrigger(extraSteps);
        this.triggerShooterId = punishedId;
        this.triggerWillExplode = willFire;
        this.triggerWaitExtraUsed = false;
        this.triggerConfirmArmed = false;

        int bulletsVisual = targetState.isDoubleBarrel() ? 2 : 1;

        plugin.getCinematicDirector().playRoulettePrepare(this, targetState, bulletsVisual, heldGun -> {
            if (states.isEmpty() || !targetState.isAlive()) {
                EntityCleanupUtil.safeRemove(heldGun);
                return;
            }
            this.triggerHeldGun = heldGun;
            enterTriggerWindow(targetState);
        });
    }

    private void enterTriggerWindow(PlayerState targetState) {
        this.phase = MatchPhase.TRIGGER_WINDOW;
        int sec = plugin.getConfigManager().getTriggerWindowSeconds();
        this.triggerTotalTicks = sec * 20;
        this.triggerRemainingTicks = this.triggerTotalTicks;
        this.triggerConfirmArmed = false;

        // Jika pemain sedang disconnected, langsung tembak otomatis
        Player shooter = Bukkit.getPlayer(targetState.getPlayerId());
        if (shooter == null || !shooter.isOnline() || targetState.isDisconnected()) {
            executeTriggerShot();
            return;
        }

        String keyPrompt = plugin.getKeybindManager().formatPrompt(shooter, GameAction.TARIK_PELATUK);
        plugin.getMessageManager().send(shooter, "game.trigger-window-prompt",
                "key_trigger", keyPrompt,
                "seconds", String.valueOf(sec));
        hudManager.updateAll(this);
    }

    /**
     * Dipanggil saat pemain menekan input aksi TARIK_PELATUK selama TRIGGER_WINDOW.
     */
    public void handleTriggerPullInput(Player player) {
        if (phase != MatchPhase.TRIGGER_WINDOW || triggerShooterId == null) return;
        if (!player.getUniqueId().equals(triggerShooterId)) return;

        // Opsi keamanan input: tahan/tekan dua kali untuk konfirmasi agar tidak tertekan tidak sengaja (Fase 2.7g)
        if (plugin.getConfigManager().isHoldToConfirmTrigger() && !triggerConfirmArmed) {
            triggerConfirmArmed = true;
            plugin.getMessageManager().send(player, "keybinds.confirm-trigger-hold",
                    "key_hint", plugin.getKeybindManager().formatPrompt(player, GameAction.TARIK_PELATUK));
            plugin.getSoundFX().playTimerTick(player, true);
            return;
        }
        executeTriggerShot();
    }

    private void executeTriggerShot() {
        if (phase != MatchPhase.TRIGGER_WINDOW && phase != MatchPhase.ROULETTE_PREPARE) return;
        UUID shooterId = this.triggerShooterId;
        ItemDisplay gun = this.triggerHeldGun;
        boolean explode = this.triggerWillExplode;

        this.triggerShooterId = null;
        this.triggerHeldGun = null;
        this.triggerRemainingTicks = 0;
        this.triggerConfirmArmed = false;

        PlayerState targetState = shooterId != null ? states.get(shooterId) : null;
        if (targetState == null || !targetState.isAlive()) {
            EntityCleanupUtil.safeRemove(gun);
            beginNewRound(findNextAlivePlayer(shooterId, false), null);
            return;
        }

        this.phase = MatchPhase.ROULETTE_PUNISHMENT;
        plugin.getCinematicDirector().playRouletteFireOutcome(this, targetState, gun, explode, () -> {
            if (states.isEmpty()) return;
            onRouletteResolved(targetState, explode);
        });
    }

    private void cleanupTriggerWindowState() {
        EntityCleanupUtil.safeRemove(triggerHeldGun);
        triggerHeldGun = null;
        triggerShooterId = null;
        triggerRemainingTicks = 0;
        triggerConfirmArmed = false;
    }

    private void onRouletteResolved(PlayerState targetState, boolean eliminated) {
        UUID uuid = targetState.getPlayerId();
        Player targetPlayer = Bukkit.getPlayer(uuid);

        if (!eliminated) {
            targetState.addMatchRouletteSurvived();
            plugin.getStatsManager().addRouletteSurvived(uuid, targetState.getPlayerName());
            tableVisualManager.updatePlayerTally(uuid, targetState.getShotsTaken());

            broadcastPath("game.roulette-survived",
                    "player", plugin.getMessageManager().escapePlayerInput(targetState.getPlayerName()),
                    "shot", String.valueOf(targetState.getShotsTaken()),
                    "chambers", String.valueOf(targetState.getMaxChambers()));

            beginNewRound(uuid, null);
        } else {
            eliminatePlayerAtTable(targetState, targetPlayer, false);
            if (!checkWinCondition()) {
                beginNewRound(findNextAlivePlayer(uuid, false), null);
            }
        }
    }

    private void eliminatePlayerAtTable(PlayerState state, Player player, boolean dueToAfk) {
        state.setAlive(false);
        state.getHand().clear();
        state.getSelectedIndices().clear();
        tableVisualManager.clearPlayerTableCards(state.getPlayerId());
        tableVisualManager.setSeatRevolverVisible(state.getPlayerId(), false);
        plugin.getStatsManager().addElimination(state.getPlayerId(), state.getPlayerName());

        if (plugin.getConfigManager().isSpawnCorpseMannequin() && state.getSeatPosition() != null) {
            tableVisualManager.spawnEliminatedCorpseMarker(player, state, getOnlineParticipants());
        }
        EntityCleanupUtil.safeRemove(state.getSeatEntity());

        if (player != null) {
            player.leaveVehicle();
            player.getInventory().clear();
            player.setGlowing(false);
            setPlayerGameModeSafe(player, GameMode.SPECTATOR);

            Location floatView = state.getSeatPosition() != null
                    ? state.getSeatPosition().playerHeadLocation().clone().add(0, 1.6, 0)
                    : arena.getSpectatorSpawnLocation();
            if (floatView != null) player.teleport(floatView);

            player.showTitle(Title.title(
                    plugin.getMessageManager().getRaw("game.eliminated-title"),
                    plugin.getMessageManager().getRaw("game.eliminated-subtitle"),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(2600), Duration.ofMillis(500))
            ));
            plugin.getVoiceChatHook().movePlayerToSpectatorChannel(player);
        }

        String safeName = plugin.getMessageManager().escapePlayerInput(state.getPlayerName());
        if (dueToAfk) {
            broadcastPath("game.afk-eliminated", "player", safeName);
        } else {
            broadcastPath("game.roulette-eliminated",
                    "player", safeName,
                    "alive", String.valueOf(getAliveStates().size()));
        }

        hologramManager.updateAll(this);
        hudManager.updateAll(this);
    }

    private void handleTurnTimeout() {
        if (currentTurnPlayer == null) return;
        PlayerState state = states.get(currentTurnPlayer);
        Player player = Bukkit.getPlayer(currentTurnPlayer);
        if (state == null || !state.isAlive()) {
            advanceTurnOrForceReveal(currentTurnPlayer);
            return;
        }

        state.incrementAfkTurns();
        if (state.getConsecutiveAfkTurns() >= plugin.getConfigManager().getMaxConsecutiveAfk()) {
            if (player != null) {
                plugin.getParticleFX().spawnEliminationBurst(player.getLocation().add(0, 1.0, 0));
                plugin.getSoundFX().playRevolverBang(getOnlineParticipants(), player.getLocation());
            }
            eliminatePlayerAtTable(state, player, true);
            if (!checkWinCondition()) advanceTurnOrForceReveal(state.getPlayerId());
            return;
        }

        if (!state.getHand().isEmpty()) {
            broadcastPath("game.afk-auto-throw",
                    "player", plugin.getMessageManager().escapePlayerInput(state.getPlayerName()));
            if (player != null) handleThrowSelectedCards(player, true);
            else autoThrowForOfflineState(state);
        } else {
            advanceTurnOrForceReveal(state.getPlayerId());
        }
    }

    private boolean checkWinCondition() {
        if (!isRunning() || phase == MatchPhase.WINNER_CELEBRATION) return false;
        List<PlayerState> alive = getAliveStates();
        if (alive.size() > 1) return false;

        turnTimer.stop();
        cleanupTriggerWindowState();
        phase = MatchPhase.WINNER_CELEBRATION;

        PlayerState winnerState = alive.isEmpty() ? null : alive.get(0);
        if (winnerState != null) {
            plugin.getStatsManager().addWin(winnerState.getPlayerId(), winnerState.getPlayerName());
            plugin.getStatsManager().save();
        }
        plugin.getCinematicDirector().playWinnerCinematic(this, winnerState, () -> stopMatch(false));
        return true;
    }

    private UUID findNextAlivePlayer(UUID fromPlayer, boolean mustHaveCards) {
        if (turnOrder.isEmpty()) return fromPlayer;
        int startIdx = turnOrder.indexOf(fromPlayer);
        if (startIdx < 0) startIdx = 0;
        int total = turnOrder.size();
        for (int offset = 1; offset <= total; offset++) {
            UUID candidate = turnOrder.get((startIdx + offset) % total);
            PlayerState st = states.get(candidate);
            if (st != null && st.isAlive() && (!mustHaveCards || !st.getHand().isEmpty())) {
                return candidate;
            }
        }
        return fromPlayer;
    }

    public void refreshAllHotbars() {
        for (PlayerState st : states.values()) {
            if (!st.isAlive()) continue;
            Player p = Bukkit.getPlayer(st.getPlayerId());
            if (p != null) refreshPlayerHotbar(p, st);
        }
    }

    public void refreshPlayerHotbar(Player player, PlayerState state) {
        player.getInventory().clear();
        if (!state.isAlive()) return;

        String selectKey = plugin.getKeybindManager().formatPrompt(player, GameAction.PILIH_KARTU);
        String throwKey = plugin.getKeybindManager().formatPrompt(player, GameAction.LEMPAR_KARTU);
        String callKey = plugin.getKeybindManager().formatPrompt(player, GameAction.TUDUH_BOHONG);

        List<CardType> hand = state.getHand();
        for (int i = 0; i < hand.size() && i < 5; i++) {
            boolean selected = state.getSelectedIndices().contains(i);
            player.getInventory().setItem(i, hand.get(i).createHandItem(selected, selectKey));
        }

        player.getInventory().setItem(6, CardType.createStatusTallyHotbarItem(
                state.getShotsTaken(), state.getMaxChambers(), currentTarget, state.isDoubleBarrel()
        ));

        if (phase == MatchPhase.ACTIVE_TURN && player.getUniqueId().equals(currentTurnPlayer)) {
            player.getInventory().setItem(7, CardType.createPlayButton(state.getSelectedIndices().size(), currentTarget, throwKey));
            if (lastPlayedPlayer != null && !lastPlayedPlayer.equals(player.getUniqueId()) && !lastPlayedCards.isEmpty()) {
                PlayerState accused = states.get(lastPlayedPlayer);
                String accusedName = accused != null ? accused.getPlayerName() : "Lawan";
                player.getInventory().setItem(8, CardType.createCallLiarButton(accusedName, lastPlayedCards.size(), callKey));
            }
        }

        // Fase 1.1: Masking tampilan kartu di tangan untuk seluruh observer lain secara server-side!
        int heldSlot = player.getInventory().getHeldItemSlot();
        boolean holdingCard = heldSlot >= 0 && heldSlot < hand.size();
        plugin.getVisibilityService().maskPlayerHeldCardForOthers(player, holdingCard, getOnlineParticipants());
    }

    private void appendRoundLog(String entry) {
        recentRoundLog.add(entry);
        while (recentRoundLog.size() > 5) recentRoundLog.remove(0);
    }

    public List<Player> getOnlineParticipants() {
        List<Player> list = new ArrayList<>();
        for (UUID id : lobbyPlayers) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) list.add(p);
        }
        for (UUID id : states.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) list.add(p);
        }
        for (UUID id : externalSpectators.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) list.add(p);
        }
        return list;
    }

    public void broadcastComponent(Component component) {
        for (Player p : getOnlineParticipants()) p.sendMessage(component);
    }

    public void broadcastPath(String path, String... placeholders) {
        broadcastComponent(plugin.getMessageManager().getWithPrefix(path, placeholders));
    }

    public void broadcastRawPath(String path, String... placeholders) {
        broadcastComponent(plugin.getMessageManager().getRaw(path, placeholders));
    }

    public SoundFX getSoundFX() { return plugin.getSoundFX(); }
    public ParticleFX getParticleFX() { return plugin.getParticleFX(); }
    public CinematicDirector getCinematicDirector() { return plugin.getCinematicDirector(); }
    public PlayerStatsManager getStatsManager() { return plugin.getStatsManager(); }
    public VoiceChatHook getVoiceChatHook() { return plugin.getVoiceChatHook(); }
}
