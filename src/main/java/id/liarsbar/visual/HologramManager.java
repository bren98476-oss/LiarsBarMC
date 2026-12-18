package id.liarsbar.visual;

import id.liarsbar.arena.ArenaData;
import id.liarsbar.arena.TableSeatLayout.SeatPosition;
import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.PlayerState;
import id.liarsbar.game.RoundManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class HologramManager {

    private final LiarsBarPlugin plugin;
    private final ArenaData arena;
    private final MiniMessage mm = MiniMessage.miniMessage();

    private TextDisplay centralHologram;
    private final Map<UUID, TextDisplay> seatHolograms = new HashMap<>();

    public HologramManager(LiarsBarPlugin plugin, ArenaData arena) {
        this.plugin = plugin;
        this.arena = arena;
    }

    public void spawnHolograms(Collection<PlayerState> states, boolean enableSeatHolograms) {
        cleanupAll();
        Location center = arena.getTableCenter();
        if (center == null || center.getWorld() == null) return;
        World world = center.getWorld();
        String arenaName = arena.getName();

        centralHologram = world.spawn(center.clone().add(0, 2.05, 0), TextDisplay.class, td -> {
            td.setBillboard(Display.Billboard.CENTER);
            td.setBrightness(new Display.Brightness(15, 15));
            td.setSeeThrough(true);
            td.setShadowed(true);
            td.setBackgroundColor(Color.fromARGB(170, 12, 10, 14));
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setViewRange(0.95f);
            td.setTransformation(new Transformation(
                    new Vector3f(), new Quaternionf(), new Vector3f(1.25f, 1.25f, 1.25f), new Quaternionf()
            ));
        });
        EntityCleanupUtil.markTemporary(plugin, centralHologram, arenaName);

        if (!enableSeatHolograms) return;

        float scale = states.size() > 20 ? 0.70f : 0.85f;
        float viewRange = states.size() > 20 ? 0.50f : 0.65f;
        for (PlayerState st : states) {
            SeatPosition seat = st.getSeatPosition();
            if (seat == null) continue;
            TextDisplay mini = world.spawn(seat.miniHologramLocation(), TextDisplay.class, td -> {
                td.setBillboard(Display.Billboard.CENTER);
                td.setBrightness(new Display.Brightness(15, 15));
                td.setShadowed(true);
                td.setBackgroundColor(Color.fromARGB(135, 15, 15, 18));
                td.setAlignment(TextDisplay.TextAlignment.CENTER);
                td.setViewRange(viewRange);
                td.setTransformation(new Transformation(
                        new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()
                ));
            });
            EntityCleanupUtil.markTemporary(plugin, mini, arenaName);
            seatHolograms.put(st.getPlayerId(), mini);
        }
    }

    public void updateAll(RoundManager rm) {
        if (centralHologram != null && !centralHologram.isDead()) {
            UUID turnId = rm.getCurrentTurnPlayer();
            PlayerState turnSt = turnId != null ? rm.getState(turnId) : null;
            String turnName = turnSt != null ? plugin.getMessageManager().escapePlayerInput(turnSt.getPlayerName()) : "-";
            int aliveCount = rm.getAliveStates().size();

            String centralText = "<gold><bold>♠ LIAR'S BAR: GRAND TABLE ♠</bold></gold>\n"
                    + "<gray>Ronde <white>#" + rm.getRoundNumber() + "</white> | Mode: <gold>" + arena.getGameModeType().getDisplayName() + "</gold></gray>\n"
                    + "<white>KARTU MEJA: </white>" + rm.getCurrentTarget().getMiniTag() + "\n"
                    + "<gray>Giliran: <yellow><bold>" + turnName + "</bold></yellow> <aqua>(" + rm.getTurnTimer().getRemainingSeconds() + "d)</aqua> | Hidup: <green>" + aliveCount + "/" + rm.getTotalInitialPlayers() + "</green>";

            centralHologram.text(mm.deserialize(centralText));
        }

        UUID activeTurn = rm.getCurrentTurnPlayer();
        for (PlayerState st : rm.getAllStates()) {
            TextDisplay mini = seatHolograms.get(st.getPlayerId());
            if (mini == null || mini.isDead()) continue;
            String safeName = plugin.getMessageManager().escapePlayerInput(st.getPlayerName());

            if (!st.isAlive()) {
                mini.text(mm.deserialize("<dark_red>💀 <st>" + safeName + "</st></dark_red>"));
                continue;
            }
            if (st.isDisconnected()) {
                long secLeft = Math.max(0L, (st.getDisconnectDeadlineMillis() - System.currentTimeMillis()) / 1000L);
                mini.text(mm.deserialize("<yellow>⚡ " + safeName + "\n<red>DC (" + secLeft + "d)"));
                continue;
            }

            boolean isTurn = st.getPlayerId().equals(activeTurn);
            String turnPrefix = isTurn ? "<green><bold>▶ </bold></green><yellow><bold>" : "<white>";
            String turnSuffix = isTurn ? "</bold></yellow>" : "</white>";

            Component status = mm.deserialize(
                    turnPrefix + safeName + turnSuffix + "\n"
                            + "<aqua>🂠 " + st.getHand().size() + "</aqua> <dark_gray>|</dark_gray> "
                            + "<gold>🔫 " + st.getShotsTaken() + "/" + st.getMaxChambers() + "</gold>"
            );
            mini.text(status);
        }
    }

    public void cleanupAll() {
        EntityCleanupUtil.safeRemove(centralHologram);
        centralHologram = null;
        EntityCleanupUtil.safeRemoveAll(seatHolograms.values());
        seatHolograms.clear();
    }
}
