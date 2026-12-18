package id.liarsbar.visual;

import id.liarsbar.arena.ArenaData;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.core.MessageManager;
import id.liarsbar.game.CardType;
import id.liarsbar.game.PlayerState;
import id.liarsbar.game.RoundManager;
import id.liarsbar.game.RoundManager.MatchPhase;
import id.liarsbar.input.GameAction;
import id.liarsbar.input.KeybindManager;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class HudManager {

    private static final String GLYPH_BULLET_EMPTY = "\uE005";
    private static final String GLYPH_BULLET_LIVE = "\uE006";
    private static final String GLYPH_TIMER = "\uE007";

    private final LiarsBarPlugin plugin;
    private final ArenaData arena;
    private final MiniMessage mm = MiniMessage.miniMessage();

    private final Map<UUID, BossBar> playerBossBars = new HashMap<>();
    private final Map<UUID, Scoreboard> playerScoreboards = new HashMap<>();

    public HudManager(LiarsBarPlugin plugin, ArenaData arena) {
        this.plugin = plugin;
        this.arena = arena;
    }

    public void attachViewer(Player player, RoundManager rm) {
        if (player == null) return;
        UUID uuid = player.getUniqueId();

        BossBar bar = playerBossBars.computeIfAbsent(uuid, k ->
                BossBar.bossBar(Component.text("Liar's Bar"), 1.0f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS)
        );
        player.showBossBar(bar);

        if (plugin.getConfigManager().isScoreboardEnabled()) {
            ScoreboardManager sbm = Bukkit.getScoreboardManager();
            if (sbm != null) {
                Scoreboard sb = sbm.getNewScoreboard();
                Objective obj = sb.registerNewObjective(
                        "liarsbar",
                        Criteria.DUMMY,
                        mm.deserialize("<gradient:#f5af19:#f12711><bold>♠ LIAR'S BAR ♠</bold></gradient>")
                );
                obj.setDisplaySlot(DisplaySlot.SIDEBAR);
                obj.numberFormat(NumberFormat.blank());
                playerScoreboards.put(uuid, sb);
                player.setScoreboard(sb);
            }
        }
        updateViewer(player, rm);
    }

    public void detachViewer(Player player) {
        if (player == null) return;
        UUID uuid = player.getUniqueId();
        BossBar bar = playerBossBars.remove(uuid);
        if (bar != null) player.hideBossBar(bar);
        playerScoreboards.remove(uuid);
    }

    public void updateAll(RoundManager rm) {
        for (Player viewer : rm.getOnlineParticipants()) {
            updateViewer(viewer, rm);
        }
    }

    public void updateViewer(Player viewer, RoundManager rm) {
        UUID uuid = viewer.getUniqueId();
        boolean hasPack = plugin.getSoundFX().hasResourcePack(viewer);
        MessageManager msg = plugin.getMessageManager();
        KeybindManager km = plugin.getKeybindManager();

        BossBar bar = playerBossBars.get(uuid);
        if (bar != null) {
            if (rm.getPhase() == MatchPhase.TRIGGER_WINDOW) {
                PlayerState shooter = rm.getTriggerShooterState();
                String shooterName = shooter != null ? msg.escapePlayerInput(shooter.getPlayerName()) : "-";
                String keyPrompt = km.formatPrompt(viewer, GameAction.TARIK_PELATUK);
                bar.name(msg.getRaw("game.trigger-window-bossbar",
                        "player", shooterName,
                        "key_trigger", keyPrompt,
                        "seconds", String.valueOf(rm.getTriggerSecondsRemaining())));
                bar.progress(rm.getTriggerProgressRatio());
                bar.color(BossBar.Color.RED);
            } else {
                CardType target = rm.getCurrentTarget();
                UUID turnId = rm.getCurrentTurnPlayer();
                PlayerState turnSt = turnId != null ? rm.getState(turnId) : null;
                String turnName = turnSt != null ? msg.escapePlayerInput(turnSt.getPlayerName()) : "-";
                int timeLeft = rm.getTurnTimer().getRemainingSeconds();
                int aliveCount = rm.getAliveStates().size();

                String glyphTarget = target.getGlyph(hasPack);
                String glyphTimer = hasPack ? GLYPH_TIMER : "⏱";

                bar.name(msg.getRaw("hud.bossbar-format",
                        "glyph_target", glyphTarget,
                        "round", String.valueOf(rm.getRoundNumber()),
                        "target", target.getMiniTag(),
                        "turn", turnName,
                        "glyph_timer", glyphTimer,
                        "time", String.valueOf(timeLeft),
                        "alive", String.valueOf(aliveCount),
                        "total", String.valueOf(rm.getTotalInitialPlayers())));
                bar.progress(rm.getPhase() == MatchPhase.ACTIVE_TURN ? rm.getTurnTimer().getProgressRatio() : 1.0f);
                bar.color(resolveBarColor(target, rm.getPhase()));
            }
        }

        updatePlayerActionBar(viewer, rm);

        if (plugin.getConfigManager().isScoreboardEnabled()) {
            updateSidebar(viewer, rm, hasPack);
        }
    }

    public void updatePlayerActionBar(Player viewer, RoundManager rm) {
        MessageManager msg = plugin.getMessageManager();
        KeybindManager km = plugin.getKeybindManager();
        MatchPhase phase = rm.getPhase();

        if (phase == MatchPhase.TRIGGER_WINDOW) {
            PlayerState shooter = rm.getTriggerShooterState();
            if (shooter != null && shooter.getPlayerId().equals(viewer.getUniqueId())) {
                viewer.sendActionBar(msg.getRaw("game.trigger-window-prompt",
                        "key_trigger", km.formatPrompt(viewer, GameAction.TARIK_PELATUK),
                        "seconds", String.valueOf(rm.getTriggerSecondsRemaining())));
            } else {
                String name = shooter != null ? msg.escapePlayerInput(shooter.getPlayerName()) : "-";
                viewer.sendActionBar(msg.getRaw("hud.actionbar-cinematic",
                        "status", name + " sedang menarik pelatuk (" + rm.getTriggerSecondsRemaining() + "d)..."));
            }
            return;
        }

        if (phase != MatchPhase.ACTIVE_TURN) {
            String statusText = switch (phase) {
                case INTRO_CINEMATIC -> "Selamat Datang di Liar's Bar: Grand Table";
                case DEALING_CARDS -> "Dealer Membagikan Kartu Ronde #" + rm.getRoundNumber() + "...";
                case THROWING_CARDS -> "Kartu Meluncur ke Tengah Meja...";
                case REVEALING_LIAR -> "Membuka Kartu yang Dituduh Bohong!";
                case ROULETTE_PREPARE -> "Mengisi Peluru & Memutar Silinder Revolver...";
                case ROULETTE_PUNISHMENT -> "Pelatuk Ditarik!";
                case WINNER_CELEBRATION -> "Selebrasi Pemenang Utama!";
                default -> "Menunggu Permainan...";
            };
            viewer.sendActionBar(msg.getRaw("hud.actionbar-cinematic", "status", statusText));
            return;
        }

        PlayerState selfState = rm.getState(viewer.getUniqueId());
        UUID turnId = rm.getCurrentTurnPlayer();
        PlayerState turnState = turnId != null ? rm.getState(turnId) : null;
        String turnName = turnState != null ? msg.escapePlayerInput(turnState.getPlayerName()) : "-";

        if (selfState != null && selfState.isAlive() && viewer.getUniqueId().equals(turnId)) {
            boolean canCallLiar = rm.getLastPlayedPlayer() != null
                    && !rm.getLastPlayedPlayer().equals(viewer.getUniqueId())
                    && !rm.getLastPlayedCards().isEmpty();
            String callHint = canCallLiar
                    ? msg.formatRawString("hud.actionbar-call-hint", "key_call", km.formatPrompt(viewer, GameAction.TUDUH_BOHONG))
                    : "";

            viewer.sendActionBar(msg.getRaw("hud.actionbar-your-turn",
                    "selected", String.valueOf(selfState.getSelectedIndices().size()),
                    "key_select", km.formatPrompt(viewer, GameAction.PILIH_KARTU),
                    "key_throw", km.formatPrompt(viewer, GameAction.LEMPAR_KARTU),
                    "call_hint", callHint));
        } else {
            int shots = selfState != null ? selfState.getShotsTaken() : 0;
            int maxCh = selfState != null ? selfState.getMaxChambers() : arena.getMaxChambers();
            viewer.sendActionBar(msg.getRaw("hud.actionbar-waiting",
                    "turn", turnName,
                    "time", String.valueOf(rm.getTurnTimer().getRemainingSeconds()),
                    "shots", String.valueOf(shots),
                    "chambers", String.valueOf(maxCh),
                    "key_phrase", km.formatPrompt(viewer, GameAction.FRASA_CEPAT)));
        }
    }

    private void updateSidebar(Player viewer, RoundManager rm, boolean hasPack) {
        Scoreboard sb = playerScoreboards.get(viewer.getUniqueId());
        if (sb == null) return;
        Objective obj = sb.getObjective("liarsbar");
        if (obj == null) return;

        PlayerState self = rm.getState(viewer.getUniqueId());
        List<PlayerState> aliveList = rm.getAliveStates();
        UUID activeTurn = rm.getCurrentTurnPlayer();

        List<Component> lines = new ArrayList<>(15);
        lines.add(mm.deserialize("<dark_gray><st>                      </st>"));
        lines.add(mm.deserialize("<gray>Meja: <yellow>" + arena.getName() + "</yellow> <dark_gray>(" + arena.getGameModeType().name() + ")"));
        lines.add(mm.deserialize("<gray>Ronde: <white>#" + rm.getRoundNumber() + "</white> | Target: " + rm.getCurrentTarget().getMiniTag()));
        lines.add(mm.deserialize("<gray>Hidup: <green><bold>" + aliveList.size() + "</bold></green><dark_gray>/" + rm.getTotalInitialPlayers()));

        if (self != null) {
            String chamberBar = buildChamberIcons(self.getShotsTaken(), self.getMaxChambers(), hasPack);
            String statusSelf = self.isAlive() ? "<aqua>" + self.getHand().size() + " Kartu</aqua>" : "<red>GUGUR</red>";
            lines.add(mm.deserialize("<gray>Statusmu: " + statusSelf + " | " + chamberBar));
        } else {
            lines.add(mm.deserialize("<aqua>Mode Penonton Bebas"));
        }

        // Round Log ringkas (Fase 2.6 BONUS)
        List<String> log = rm.getRecentRoundLog();
        if (!log.isEmpty()) {
            lines.add(mm.deserialize("<gold><bold>Log Ronde:</bold></gold>"));
            int startLog = Math.max(0, log.size() - 2);
            for (int i = startLog; i < log.size(); i++) {
                lines.add(mm.deserialize("<gray>• " + log.get(i)));
            }
        }

        lines.add(mm.deserialize("<gold><bold>Giliran Meja:</bold></gold>"));
        int maxShown = 4;
        int startIndex = 0;
        for (int i = 0; i < aliveList.size(); i++) {
            if (aliveList.get(i).getPlayerId().equals(activeTurn)) { startIndex = i; break; }
        }
        int shown = Math.min(maxShown, aliveList.size());
        for (int offset = 0; offset < shown; offset++) {
            PlayerState st = aliveList.get((startIndex + offset) % aliveList.size());
            boolean isTurn = st.getPlayerId().equals(activeTurn);
            String prefix = isTurn ? "<green>▶ </green><yellow>" : "<gray>• </gray><white>";
            String closeTag = isTurn ? "</yellow>" : "</white>";
            String safeName = plugin.getMessageManager().escapePlayerInput(truncateName(st.getPlayerName(), 10));
            lines.add(mm.deserialize(
                    prefix + safeName + closeTag
                            + " <aqua>[" + st.getHand().size() + "]</aqua> <gold>" + st.getShotsTaken() + "/" + st.getMaxChambers() + "</gold>"
            ));
        }
        if (aliveList.size() > maxShown) {
            lines.add(mm.deserialize("<dark_gray>  +" + (aliveList.size() - maxShown) + " pemain hidup lainnya"));
        }
        lines.add(mm.deserialize("<dark_gray><st>                      </st>"));

        for (int idx = 0; idx < 15; idx++) {
            String entryKey = "lb_line_" + idx;
            if (idx < lines.size()) {
                Score score = obj.getScore(entryKey);
                score.setScore(lines.size() - idx);
                score.customName(lines.get(idx));
                score.numberFormat(NumberFormat.blank());
            } else {
                sb.resetScores(entryKey);
            }
        }
    }

    private String buildChamberIcons(int shots, int max, boolean hasPack) {
        StringBuilder sb = new StringBuilder();
        String spentIcon = hasPack ? "<dark_gray>" + GLYPH_BULLET_EMPTY + "</dark_gray>" : "<dark_gray>○</dark_gray>";
        String liveIcon = hasPack ? "<gold>" + GLYPH_BULLET_LIVE + "</gold>" : "<gold>●</gold>";
        for (int i = 0; i < max; i++) sb.append(i < shots ? spentIcon : liveIcon);
        return sb.toString();
    }

    private BossBar.Color resolveBarColor(CardType target, MatchPhase phase) {
        if (phase == MatchPhase.REVEALING_LIAR || phase == MatchPhase.ROULETTE_PREPARE
                || phase == MatchPhase.TRIGGER_WINDOW || phase == MatchPhase.ROULETTE_PUNISHMENT) {
            return BossBar.Color.RED;
        }
        if (phase == MatchPhase.WINNER_CELEBRATION) return BossBar.Color.GREEN;
        return switch (target) {
            case KING -> BossBar.Color.YELLOW;
            case QUEEN -> BossBar.Color.PURPLE;
            case ACE -> BossBar.Color.RED;
            case JOKER -> BossBar.Color.BLUE;
        };
    }

    private String truncateName(String name, int maxLen) {
        if (name == null) return "Player";
        return name.length() <= maxLen ? name : name.substring(0, maxLen);
    }

    public void cleanupAll() {
        for (Map.Entry<UUID, BossBar> entry : playerBossBars.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null) p.hideBossBar(entry.getValue());
        }
        playerBossBars.clear();
        playerScoreboards.clear();
    }
}
