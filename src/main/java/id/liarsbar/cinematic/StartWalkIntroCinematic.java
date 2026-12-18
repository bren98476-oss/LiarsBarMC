package id.liarsbar.cinematic;

import id.liarsbar.arena.ArenaData;
import id.liarsbar.cinematic.CinematicEngine.Easing;
import id.liarsbar.cinematic.CinematicEngine.Timeline;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.PlayerState;
import id.liarsbar.game.RoundManager;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Fase 3.4 — Intro Start Game:
 * - Memencar pemain ke berbagai zona kompleks (Cafe, Arcade, Toko, Lobi).
 * - Menganimasikan seluruh pemain berjalan melewati lorong masuk menuju ruang bermain
 *   dan duduk di kursi masing-masing (entity kursi tak terlihat sebagai penumpang).
 * - Untuk meja besar (>24 pemain), memakai shot kamera bersama dan stagger batch agar tetap 20 TPS.
 * - Dapat di-skip lewat config (cinematic.walk-intro-enabled / skip-all-cinematics).
 */
public final class StartWalkIntroCinematic {

    private StartWalkIntroCinematic() {}

    public static void play(LiarsBarPlugin plugin, CinematicEngine engine, RoundManager rm, Runnable onComplete) {
        ArenaData arena = rm.getArena();
        Location center = arena.getTableCenter();
        List<Location> spawns = arena.getComplexSpawnPoints();
        if (center == null || center.getWorld() == null || spawns.isEmpty()
                || !plugin.getConfigManager().isWalkIntroEnabled()) {
            if (onComplete != null) onComplete.run();
            return;
        }

        List<PlayerState> alive = rm.getAliveStates();
        if (alive.isEmpty()) {
            if (onComplete != null) onComplete.run();
            return;
        }

        Location corridorMid = arena.getCorridorEntryLocation();
        if (corridorMid == null) corridorMid = center.clone().add(0, 0, 8);
        final Location waypoint = corridorMid;

        boolean largeTable = alive.size() > 24;
        int walkDuration = largeTable ? 64 : 76;

        // Simpan titik start tiap pemain (dipencar ke Cafe, Arcade, Toko, Lobi)
        List<Location> startLocs = new ArrayList<>(alive.size());
        for (int i = 0; i < alive.size(); i++) {
            Location base = spawns.get(i % spawns.size()).clone();
            double jitterX = ((i % 3) - 1) * 0.7;
            double jitterZ = (((i / 3) % 3) - 1) * 0.7;
            base.add(jitterX, 0, jitterZ);
            startLocs.add(base);
        }

        Timeline tl = engine.createTimeline("walk_intro_" + arena.getName(), rm, walkDuration, true, onComplete);

        // Kamera bersama untuk meja besar / penonton saat intro jalan masuk
        Location camStart = waypoint.clone().add(0, 3.0, 3.0);
        camStart.setDirection(center.toVector().subtract(camStart.toVector()));
        Location camEnd = center.clone().add(0, 3.6, 5.0);
        camEnd.setDirection(center.toVector().subtract(camEnd.toVector()));

        tl.at(1, () -> {
            List<Player> online = rm.getOnlineParticipants();
            Title introTitle = Title.title(
                    plugin.getMessageManager().getRaw("game.intro-title"),
                    plugin.getMessageManager().getRaw("game.intro-subtitle", "count", String.valueOf(alive.size())),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2200), Duration.ofMillis(400))
            );
            plugin.getSoundFX().playBarIntroAmbience(online, center);
            for (int i = 0; i < alive.size(); i++) {
                Player p = Bukkit.getPlayer(alive.get(i).getPlayerId());
                if (p == null) continue;
                p.leaveVehicle();
                p.teleport(startLocs.get(i));
                p.showTitle(introTitle);
            }
        });

        tl.onTick(t -> {
            // Untuk meja >24 pemain, jalankan stagger 2 tick agar hemat paket teleport
            if (largeTable && (t % 2 != 0) && t < walkDuration - 2) return;

            for (int i = 0; i < alive.size(); i++) {
                PlayerState st = alive.get(i);
                Player p = Bukkit.getPlayer(st.getPlayerId());
                if (p == null || st.getSeatPosition() == null) continue;

                double progress = t / (double) (walkDuration - 6);
                if (progress < 0.45) {
                    double seg = progress / 0.45;
                    p.teleport(CinematicEngine.lerpLocation(startLocs.get(i), waypoint, seg, Easing.LINEAR));
                } else if (progress < 1.0) {
                    double seg = (progress - 0.45) / 0.55;
                    Location seatHead = st.getSeatPosition().playerHeadLocation();
                    p.teleport(CinematicEngine.lerpLocation(waypoint, seatHead, seg, Easing.EASE_OUT_QUAD));
                } else if (t == walkDuration - 5) {
                    p.teleport(st.getSeatPosition().playerHeadLocation());
                    if (st.getSeatEntity() != null && !st.getSeatEntity().isDead()) {
                        st.getSeatEntity().addPassenger(p);
                    }
                    p.playSound(p.getLocation(), Sound.BLOCK_WOOD_PLACE, 0.5f, 0.9f);
                }
            }
        });

        // Jaminan setiap pemain pasti duduk rapi di kursinya saat intro selesai / di-skip
        tl.onCleanup(() -> {
            for (PlayerState st : alive) {
                Player p = Bukkit.getPlayer(st.getPlayerId());
                if (p != null && p.isOnline() && st.getSeatPosition() != null) {
                    p.teleport(st.getSeatPosition().playerHeadLocation());
                    if (st.getSeatEntity() != null && !st.getSeatEntity().isDead()) {
                        st.getSeatEntity().addPassenger(p);
                    }
                }
            }
        });

        engine.start(tl);
    }
}
