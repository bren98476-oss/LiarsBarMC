package id.liarsbar.core;

import id.liarsbar.arena.TableSeatLayout.TableShape;
import id.liarsbar.game.GameModeType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ConfigManager {

    private final LiarsBarPlugin plugin;

    private String defaultArena;
    private int minPlayers;
    private int defaultMaxPlayers;
    private int hardMaxPlayers;
    private int defaultChambers;
    private GameModeType defaultMode;
    private int autoStartCountdownSeconds;
    private int autoStartMinPlayers;
    private boolean readyCheckEnabled;
    private int maxEntitiesPerArena;

    private boolean dynamicTurnScaling;
    private int secondsAbove20;
    private int seconds15To20;
    private int seconds8To14;
    private int secondsUnder8;
    private double turboMultiplier;
    private int maxConsecutiveAfk;

    private boolean doubleBarrelEnabled;
    private int doubleBarrelThreshold;
    private boolean extraChamberAdvanceAbove20;

    private int reconnectGracePeriodSeconds;
    private boolean autoThrowIfDisconnectedTurn;
    private boolean chatBubbleEnabled;
    private int chatBubbleDurationTicks;
    private int chatBubbleMaxLength;
    private long chatBubbleRateLimitMs;
    private float chatBubbleViewRange;

    private int triggerWindowSeconds;
    private String triggerTimeoutAction;
    private boolean holdToConfirmTrigger;

    private int targetMatchMinutes;
    private boolean suddenDeathEnabled;
    private int suddenDeathStartRound;
    private boolean autoScaleLargeTables;
    private int largeTableThreshold;

    private String defaultKeybindPreset;
    private long keybindDebounceMs;
    private long quickPhraseCooldownMs;
    private List<String> quickPhrases;

    private int speechTypewriterChars;
    private int speechTypewriterIntervalTicks;
    private int speechLineHoldTicks;
    private boolean muteAudienceDuringSpeech;
    private int demoPlayerCount;
    private int demoStepTimeoutSeconds;

    private boolean introCinematicEnabled;
    private boolean walkIntroEnabled;
    private boolean skipAllCinematics;
    private int dealBatchSize;
    private int revealFlipIntervalTicks;
    private boolean povCameraEnabled;
    private int povMaxPlayers;
    private boolean spawnCorpseMannequin;
    private int winnerCelebrationTicks;
    private Map<String, Integer> eliminationWeights = new LinkedHashMap<>();
    private Map<String, Integer> winnerWeights = new LinkedHashMap<>();

    private TableShape defaultTableShape;
    private boolean ambientParticlesEnabled;
    private int ambientIntervalTicks;
    private int highPlayerOptimizationThreshold;
    private boolean scoreboardEnabled;
    private boolean seatHologramsEnabled;
    private boolean privateTableCardsEnabled;
    private int venueBuildBlocksPerTick;

    private boolean autoSendPackOnJoin;
    private boolean autoSendPackOnArenaJoin;
    private String resourcePackUrl;
    private String resourcePackSha1;
    private boolean resourcePackRequired;
    private String resourcePackPromptRaw;

    private boolean voiceChatEnabled;
    private String voiceAliveMode;
    private String voiceAliveGroupPrefix;
    private boolean isolateSpectators;
    private String spectatorGroupName;
    private boolean muteEliminatedProximity;

    public ConfigManager(LiarsBarPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public final void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

        this.defaultArena = cfg.getString("general.default-arena", "grandtable");
        this.minPlayers = Math.max(2, cfg.getInt("general.min-players", 2));
        this.hardMaxPlayers = Math.max(4, Math.min(64, cfg.getInt("general.hard-max-players", 40)));
        this.defaultMaxPlayers = Math.max(minPlayers, Math.min(hardMaxPlayers, cfg.getInt("general.default-max-players", 32)));
        this.defaultChambers = Math.max(2, Math.min(6, cfg.getInt("general.default-chambers", 6)));
        this.defaultMode = GameModeType.fromString(cfg.getString("general.default-mode", "NORMAL"));
        this.autoStartCountdownSeconds = Math.max(0, cfg.getInt("general.auto-start-countdown-seconds", 20));
        this.autoStartMinPlayers = Math.max(minPlayers, cfg.getInt("general.auto-start-min-players", 4));
        this.readyCheckEnabled = cfg.getBoolean("general.ready-check-enabled", false);
        this.maxEntitiesPerArena = Math.max(60, cfg.getInt("general.max-entities-per-arena", 260));

        this.dynamicTurnScaling = cfg.getBoolean("turn-timer.dynamic-scaling", true);
        this.secondsAbove20 = Math.max(6, cfg.getInt("turn-timer.seconds-above-20-players", 12));
        this.seconds15To20 = Math.max(8, cfg.getInt("turn-timer.seconds-15-to-20-players", 15));
        this.seconds8To14 = Math.max(10, cfg.getInt("turn-timer.seconds-8-to-14-players", 20));
        this.secondsUnder8 = Math.max(10, cfg.getInt("turn-timer.seconds-under-8-players", 25));
        this.turboMultiplier = Math.max(0.4, Math.min(1.0, cfg.getDouble("turn-timer.turbo-multiplier", 0.75)));
        this.maxConsecutiveAfk = Math.max(1, cfg.getInt("turn-timer.max-consecutive-afk", 2));

        this.doubleBarrelEnabled = cfg.getBoolean("turbo-mode.double-barrel-enabled", true);
        this.doubleBarrelThreshold = Math.max(4, cfg.getInt("turbo-mode.double-barrel-player-threshold", 16));
        this.extraChamberAdvanceAbove20 = cfg.getBoolean("turbo-mode.extra-chamber-advance-above-20", false);

        this.reconnectGracePeriodSeconds = Math.max(5, cfg.getInt("reconnect.grace-period-seconds", 45));
        this.autoThrowIfDisconnectedTurn = cfg.getBoolean("reconnect.auto-throw-if-disconnected-turn", true);

        this.chatBubbleEnabled = cfg.getBoolean("chat-bubble.enabled", true);
        this.chatBubbleDurationTicks = Math.max(20, cfg.getInt("chat-bubble.duration-ticks", 80));
        this.chatBubbleMaxLength = Math.max(16, Math.min(160, cfg.getInt("chat-bubble.max-length", 80)));
        this.chatBubbleRateLimitMs = Math.max(300L, cfg.getLong("chat-bubble.rate-limit-ms", 1800L));
        this.chatBubbleViewRange = (float) Math.max(0.25, Math.min(2.0, cfg.getDouble("chat-bubble.view-range", 0.75)));

        this.triggerWindowSeconds = Math.max(3, Math.min(20, cfg.getInt("roulette.trigger-window-seconds", 8)));
        this.triggerTimeoutAction = cfg.getString("roulette.trigger-timeout-action", "AUTO_FIRE").trim().toUpperCase();
        this.holdToConfirmTrigger = cfg.getBoolean("roulette.hold-to-confirm-trigger", false);

        this.targetMatchMinutes = Math.max(5, cfg.getInt("balance.target-match-minutes", 25));
        this.suddenDeathEnabled = cfg.getBoolean("balance.sudden-death-enabled", true);
        this.suddenDeathStartRound = Math.max(4, cfg.getInt("balance.sudden-death-start-round", 12));
        this.autoScaleLargeTables = cfg.getBoolean("balance.auto-scale-large-tables", true);
        this.largeTableThreshold = Math.max(7, cfg.getInt("balance.large-table-threshold", 12));

        this.defaultKeybindPreset = cfg.getString("keybinds.default-preset", "PEMULA").trim().toUpperCase();
        this.keybindDebounceMs = Math.max(80L, Math.min(500L, cfg.getLong("keybinds.debounce-ms", 180L)));
        this.quickPhraseCooldownMs = Math.max(500L, cfg.getLong("keybinds.quick-phrase-cooldown-ms", 2500L));
        List<String> loaded = cfg.getStringList("keybinds.quick-phrases");
        this.quickPhrases = (loaded == null || loaded.isEmpty())
                ? List.of("Aku jujur!", "Kamu bohong...", "Hmm... mencurigakan.")
                : List.copyOf(loaded);

        this.speechTypewriterChars = Math.max(1, cfg.getInt("speech.typewriter-chars-per-step", 2));
        this.speechTypewriterIntervalTicks = Math.max(1, cfg.getInt("speech.typewriter-interval-ticks", 2));
        this.speechLineHoldTicks = Math.max(20, cfg.getInt("speech.line-hold-ticks", 50));
        this.muteAudienceDuringSpeech = cfg.getBoolean("speech.mute-audience-voice-during-speech", true);
        this.demoPlayerCount = Math.max(3, Math.min(4, cfg.getInt("speech.demo-player-count", 4)));
        this.demoStepTimeoutSeconds = Math.max(5, cfg.getInt("speech.demo-step-timeout-seconds", 12));

        this.introCinematicEnabled = cfg.getBoolean("cinematic.intro-enabled", true);
        this.walkIntroEnabled = cfg.getBoolean("cinematic.walk-intro-enabled", true);
        this.skipAllCinematics = cfg.getBoolean("cinematic.skip-all-cinematics", false);
        this.dealBatchSize = Math.max(2, cfg.getInt("cinematic.deal-batch-size", 6));
        this.revealFlipIntervalTicks = Math.max(6, cfg.getInt("cinematic.reveal-flip-interval-ticks", 14));
        this.povCameraEnabled = cfg.getBoolean("cinematic.pov-camera-enabled", true);
        this.povMaxPlayers = Math.max(2, cfg.getInt("cinematic.pov-max-players", 16));
        this.spawnCorpseMannequin = cfg.getBoolean("cinematic.spawn-corpse-mannequin", true);
        this.winnerCelebrationTicks = Math.max(60, cfg.getInt("cinematic.winner-celebration-ticks", 140));

        this.eliminationWeights = loadWeights(cfg.getConfigurationSection("cinematic.elimination-weights"), Map.of(
                "CLASSIC_BLAST", 25, "SLOW_MOTION_BURST", 20, "CHAIR_KNOCKBACK", 20,
                "BLACKOUT_LIGHTS", 20, "SOUL_ASCENSION", 15
        ));
        this.winnerWeights = loadWeights(cfg.getConfigurationSection("cinematic.winner-weights"), Map.of(
                "CONFETTI_FIREWORKS", 25, "GOLDEN_RAIN", 20, "FLOATING_CROWN", 20,
                "ORBIT_GOLD_TEXT", 20, "LIAR_KING_THRONE", 15
        ));

        this.defaultTableShape = TableShape.fromString(cfg.getString("visual.default-table-shape", "OVAL"));
        this.ambientParticlesEnabled = cfg.getBoolean("visual.ambient-particles-enabled", true);
        this.ambientIntervalTicks = Math.max(5, cfg.getInt("visual.ambient-interval-ticks", 15));
        this.highPlayerOptimizationThreshold = Math.max(8, cfg.getInt("visual.high-player-optimization-threshold", 20));
        this.scoreboardEnabled = cfg.getBoolean("visual.scoreboard-enabled", true);
        this.seatHologramsEnabled = cfg.getBoolean("visual.seat-holograms-enabled", true);
        this.privateTableCardsEnabled = cfg.getBoolean("visual.private-table-cards-enabled", true);
        this.venueBuildBlocksPerTick = Math.max(100, Math.min(2000, cfg.getInt("visual.venue-build-blocks-per-tick", 450)));

        this.autoSendPackOnJoin = cfg.getBoolean("resource-pack.auto-send-on-join", false);
        this.autoSendPackOnArenaJoin = cfg.getBoolean("resource-pack.auto-send-on-arena-join", true);
        this.resourcePackUrl = cfg.getString("resource-pack.url", "").trim();
        this.resourcePackSha1 = cfg.getString("resource-pack.sha1", "").trim();
        this.resourcePackRequired = cfg.getBoolean("resource-pack.required", false);
        this.resourcePackPromptRaw = cfg.getString("resource-pack.prompt-message",
                "<gold><bold>LIAR'S BAR: GRAND TABLE v2.1.0</bold></gold>\n<gray>Pasang Resource Pack resmi untuk model 3D & suara!");

        this.voiceChatEnabled = cfg.getBoolean("voice-chat.enabled", true);
        this.voiceAliveMode = cfg.getString("voice-chat.alive-mode", "PROXIMITY").trim().toUpperCase();
        this.voiceAliveGroupPrefix = cfg.getString("voice-chat.alive-group-prefix", "Liar's Bar Alive - ");
        this.isolateSpectators = cfg.getBoolean("voice-chat.isolate-spectators", true);
        this.spectatorGroupName = cfg.getString("voice-chat.spectator-group-name", "Liar's Bar Spectators");
        this.muteEliminatedProximity = cfg.getBoolean("voice-chat.mute-eliminated-proximity", true);
    }

    private Map<String, Integer> loadWeights(ConfigurationSection sec, Map<String, Integer> defaults) {
        Map<String, Integer> map = new LinkedHashMap<>();
        if (sec == null) { map.putAll(defaults); return map; }
        for (Map.Entry<String, Integer> e : defaults.entrySet()) {
            map.put(e.getKey(), Math.max(0, sec.getInt(e.getKey(), e.getValue())));
        }
        return map;
    }

    public int resolveTurnSeconds(int alivePlayers, GameModeType mode, int arenaCustomSeconds) {
        int base;
        if (arenaCustomSeconds > 0 && !dynamicTurnScaling) base = arenaCustomSeconds;
        else if (arenaCustomSeconds > 0 && alivePlayers <= 8) base = arenaCustomSeconds;
        else if (alivePlayers > 20) base = secondsAbove20;
        else if (alivePlayers >= 15) base = seconds15To20;
        else if (alivePlayers >= 8) base = seconds8To14;
        else base = arenaCustomSeconds > 0 ? arenaCustomSeconds : secondsUnder8;
        if (mode == GameModeType.TURBO) base = Math.max(6, (int) Math.round(base * turboMultiplier));
        return base;
    }

    public Component getResourcePackPromptComponent() {
        return MiniMessage.miniMessage().deserialize(resourcePackPromptRaw);
    }

    public String getDefaultArena() { return defaultArena; }
    public int getMinPlayers() { return minPlayers; }
    public int getDefaultMaxPlayers() { return defaultMaxPlayers; }
    public int getHardMaxPlayers() { return hardMaxPlayers; }
    public int getDefaultChambers() { return defaultChambers; }
    public GameModeType getDefaultMode() { return defaultMode; }
    public int getAutoStartCountdownSeconds() { return autoStartCountdownSeconds; }
    public int getAutoStartMinPlayers() { return autoStartMinPlayers; }
    public boolean isReadyCheckEnabled() { return readyCheckEnabled; }
    public int getMaxEntitiesPerArena() { return maxEntitiesPerArena; }
    public int getMaxConsecutiveAfk() { return maxConsecutiveAfk; }
    public boolean isDoubleBarrelEnabled() { return doubleBarrelEnabled; }
    public int getDoubleBarrelThreshold() { return doubleBarrelThreshold; }
    public boolean isExtraChamberAdvanceAbove20() { return extraChamberAdvanceAbove20; }
    public int getReconnectGracePeriodSeconds() { return reconnectGracePeriodSeconds; }
    public boolean isAutoThrowIfDisconnectedTurn() { return autoThrowIfDisconnectedTurn; }
    public boolean isChatBubbleEnabled() { return chatBubbleEnabled; }
    public int getChatBubbleDurationTicks() { return chatBubbleDurationTicks; }
    public int getChatBubbleMaxLength() { return chatBubbleMaxLength; }
    public long getChatBubbleRateLimitMs() { return chatBubbleRateLimitMs; }
    public float getChatBubbleViewRange() { return chatBubbleViewRange; }
    public int getTriggerWindowSeconds() { return triggerWindowSeconds; }
    public String getTriggerTimeoutAction() { return triggerTimeoutAction; }
    public boolean isHoldToConfirmTrigger() { return holdToConfirmTrigger; }
    public int getTargetMatchMinutes() { return targetMatchMinutes; }
    public boolean isSuddenDeathEnabled() { return suddenDeathEnabled; }
    public int getSuddenDeathStartRound() { return suddenDeathStartRound; }
    public boolean isAutoScaleLargeTables() { return autoScaleLargeTables; }
    public int getLargeTableThreshold() { return largeTableThreshold; }
    public String getDefaultKeybindPreset() { return defaultKeybindPreset; }
    public long getKeybindDebounceMs() { return keybindDebounceMs; }
    public long getQuickPhraseCooldownMs() { return quickPhraseCooldownMs; }
    public List<String> getQuickPhrases() { return quickPhrases; }
    public int getSpeechTypewriterChars() { return speechTypewriterChars; }
    public int getSpeechTypewriterIntervalTicks() { return speechTypewriterIntervalTicks; }
    public int getSpeechLineHoldTicks() { return speechLineHoldTicks; }
    public boolean isMuteAudienceDuringSpeech() { return muteAudienceDuringSpeech; }
    public int getDemoPlayerCount() { return demoPlayerCount; }
    public int getDemoStepTimeoutSeconds() { return demoStepTimeoutSeconds; }
    public boolean isIntroCinematicEnabled() { return introCinematicEnabled && !skipAllCinematics; }
    public boolean isWalkIntroEnabled() { return walkIntroEnabled && !skipAllCinematics; }
    public boolean isSkipAllCinematics() { return skipAllCinematics; }
    public int getDealBatchSize() { return dealBatchSize; }
    public int getRevealFlipIntervalTicks() { return revealFlipIntervalTicks; }
    public boolean isPovCameraEnabled() { return povCameraEnabled && !skipAllCinematics; }
    public int getPovMaxPlayers() { return povMaxPlayers; }
    public boolean isSpawnCorpseMannequin() { return spawnCorpseMannequin; }
    public int getWinnerCelebrationTicks() { return winnerCelebrationTicks; }
    public Map<String, Integer> getEliminationWeights() { return Collections.unmodifiableMap(eliminationWeights); }
    public Map<String, Integer> getWinnerWeights() { return Collections.unmodifiableMap(winnerWeights); }
    public TableShape getDefaultTableShape() { return defaultTableShape; }
    public boolean isAmbientParticlesEnabled() { return ambientParticlesEnabled; }
    public int getAmbientIntervalTicks() { return ambientIntervalTicks; }
    public int getHighPlayerOptimizationThreshold() { return highPlayerOptimizationThreshold; }
    public boolean isScoreboardEnabled() { return scoreboardEnabled; }
    public boolean isSeatHologramsEnabled() { return seatHologramsEnabled; }
    public boolean isPrivateTableCardsEnabled() { return privateTableCardsEnabled; }
    public int getVenueBuildBlocksPerTick() { return venueBuildBlocksPerTick; }
    public boolean isAutoSendPackOnJoin() { return autoSendPackOnJoin; }
    public boolean isAutoSendPackOnArenaJoin() { return autoSendPackOnArenaJoin; }
    public String getResourcePackUrl() { return resourcePackUrl; }
    public String getResourcePackSha1() { return resourcePackSha1; }
    public boolean isResourcePackRequired() { return resourcePackRequired; }
    public boolean isVoiceChatEnabled() { return voiceChatEnabled; }
    public String getVoiceAliveMode() { return voiceAliveMode; }
    public String getVoiceAliveGroupPrefix() { return voiceAliveGroupPrefix; }
    public boolean isIsolateSpectators() { return isolateSpectators; }
    public String getSpectatorGroupName() { return spectatorGroupName; }
    public boolean isMuteEliminatedProximity() { return muteEliminatedProximity; }
}
