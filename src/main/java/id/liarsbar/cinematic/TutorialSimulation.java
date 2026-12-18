package id.liarsbar.cinematic;

import id.liarsbar.arena.ArenaData;
import id.liarsbar.arena.TableSeatLayout;
import id.liarsbar.arena.TableSeatLayout.SeatPosition;
import id.liarsbar.cinematic.CinematicEngine.Easing;
import id.liarsbar.cinematic.CinematicEngine.Timeline;
import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.CardType;
import id.liarsbar.input.GameAction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Fase 3.3 — Simulasi Cara Bermain Terpandu setelah Pidato:
 * - Memilih 3-4 pemain acak sebagai peserta di meja demo (jika kurang, melengkapi kursi dengan dummy via ProtocolSupport).
 * - Menjalankan 1 ronde terpandu aman: bagi kartu -> pilih kartu -> lempar -> tuduh bohong -> reveal -> roulette peluru kosong.
 * - Semua petunjuk tombol memakai keybind masing-masing pemain (<key:...>), highlight glow/panah display, auto-lanjut,
 *   serta kamera penonton berpindah via CinematicEngine.
 */
public class TutorialSimulation {

    private final LiarsBarPlugin plugin;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private Timeline activeTimeline;

    public TutorialSimulation(LiarsBarPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isRunning() {
        return activeTimeline != null && !activeTimeline.isFinished();
    }

    public void stop() {
        if (activeTimeline != null) {
            activeTimeline.cancel();
            activeTimeline = null;
        }
    }

    public void startDemo(ArenaData arena, List<Player> audience, Runnable onComplete) {
        stop();
        Location demoCenter = arena.getDemoTableLocation();
        if (demoCenter == null || demoCenter.getWorld() == null) {
            if (onComplete != null) onComplete.run();
            return;
        }

        World world = demoCenter.getWorld();
        int demoSeatsCount = plugin.getConfigManager().getDemoPlayerCount();
        List<SeatPosition> seats = TableSeatLayout.computeSeats(demoCenter, demoSeatsCount, 1.8, TableSeatLayout.TableShape.CIRCLE);

        List<Player> pool = new ArrayList<>();
        for (Player p : audience) {
            if (p != null && p.isOnline()) pool.add(p);
        }
        Collections.shuffle(pool);

        List<Player> demoPlayers = new ArrayList<>();
        List<Player> watchers = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            if (i < demoSeatsCount) demoPlayers.add(pool.get(i));
            else watchers.add(pool.get(i));
        }

        CinematicEngine engine = plugin.getCinematicDirector().getEngine();
        int stepTicks = Math.max(60, Math.min(140, plugin.getConfigManager().getDemoStepTimeoutSeconds() * 10));
        int totalTicks = stepTicks * 5 + 40;

        Timeline tl = engine.createTimeline("tutorial_demo_" + arena.getName(), null, totalTicks, true, () -> {
            activeTimeline = null;
            if (onComplete != null) onComplete.run();
        });
        this.activeTimeline = tl;

        // Tempatkan peserta demo / dummy mannequin di kursi demo
        List<Location> originalLocs = new ArrayList<>();
        for (Player dp : demoPlayers) originalLocs.add(dp.getLocation().clone());

        boolean forceLegacy = !plugin.getProtocolSupport().allViewersSupportMannequin(audience);
        for (int i = 0; i < demoSeatsCount; i++) {
            SeatPosition seat = seats.get(i);
            if (i < demoPlayers.size()) {
                Player dp = demoPlayers.get(i);
                dp.teleport(seat.playerHeadLocation());
                dp.setGlowing(true);
            } else {
                Entity dummy = plugin.getProtocolSupport().spawnActorOrCorpse(
                        world, seat.seatMountLocation().clone().add(0, 0.55, 0), null,
                        "Peserta Demo #" + (i + 1),
                        mm.deserialize("<aqua>🤖 Peserta Demo #" + (i + 1)),
                        mm.deserialize("<gray>Dummy Simulasi"),
                        false, forceLegacy, null, arena.getName()
                );
                if (dummy != null) tl.track(dummy);
            }
        }

        // Panah Highlight Melayang
        TextDisplay arrow = tl.track(world.spawn(demoCenter.clone().add(0, 1.6, 0), TextDisplay.class, td -> {
            td.setBillboard(Display.Billboard.CENTER);
            td.setBrightness(new Display.Brightness(15, 15));
            td.setBackgroundColor(Color.fromARGB(180, 20, 12, 12));
            td.text(mm.deserialize("<gold><bold>⬇ SIMULASI CARA MAIN ⬇</bold></gold>"));
        }));

        ItemDisplay demoCard = tl.track(world.spawn(demoCenter.clone().add(0, 0.25, 0), ItemDisplay.class, d -> {
            d.setItemStack(CardType.createCardBackItem());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(3);
            d.setInterpolationDuration(3);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.75f, 0.75f, 0.75f), new Quaternionf()));
        }));

        // Kamera penonton berpindah sudut pandang via CinematicEngine
        Location camA = demoCenter.clone().add(3.8, 2.6, 3.8);
        camA.setDirection(demoCenter.toVector().subtract(camA.toVector()));
        Location camB = demoCenter.clone().add(-3.8, 2.4, 3.4);
        camB.setDirection(demoCenter.toVector().subtract(camB.toVector()));
        if (!watchers.isEmpty()) {
            tl.attachCameraRig(camA, watchers);
        }

        tl.onCleanup(() -> {
            for (int i = 0; i < demoPlayers.size(); i++) {
                Player dp = demoPlayers.get(i);
                if (dp.isOnline()) {
                    dp.setGlowing(false);
                    dp.teleport(originalLocs.get(i));
                }
            }
        });

        // LANGKAH 1: Pembagian Kartu
        tl.at(1, () -> {
            broadcastStepPrompt(audience, "<gold><bold>SIMULASI 1/5: BAGI KARTU</bold></gold>",
                    p -> "<gray>Dealer membagikan 5 kartu tertutup. Kartu Target: <gold><bold>KING</bold></gold>!");
            plugin.getSoundFX().playCardDeal(audience, demoCenter, 0f);
        });

        // LANGKAH 2: Pilih Kartu (memakai keybind masing-masing pemain)
        tl.at(stepTicks, () -> {
            arrow.teleport(seats.get(0).miniHologramLocation().clone().add(0, 0.3, 0));
            arrow.text(mm.deserialize("<green><bold>⬇ PILIH 1-3 KARTU ⬇</bold></green>"));
            broadcastStepPrompt(audience, "<green><bold>SIMULASI 2/5: PILIH KARTU</bold></green>",
                    p -> "<gray>Tekan <aqua>" + plugin.getKeybindManager().formatPrompt(p, GameAction.PILIH_KARTU)
                            + "</aqua> untuk memilih 1-3 kartu di tanganmu!");
        });

        // LANGKAH 3: Lempar Kartu
        tl.at(stepTicks * 2, () -> {
            arrow.teleport(demoCenter.clone().add(0, 1.4, 0));
            arrow.text(mm.deserialize("<yellow><bold>⬇ LEMPAR KE MEJA ⬇</bold></yellow>"));
            broadcastStepPrompt(audience, "<yellow><bold>SIMULASI 3/5: LEMPAR KARTU</bold></yellow>",
                    p -> "<gray>Tekan <green>" + plugin.getKeybindManager().formatPrompt(p, GameAction.LEMPAR_KARTU)
                            + "</green> untuk melempar kartu tertutup (boleh jujur atau bohong)!");
            plugin.getSoundFX().playCardThrow(audience, demoCenter);
        });

        // LANGKAH 4: Tuduh Bohong & Reveal
        tl.at(stepTicks * 3, () -> {
            arrow.teleport(demoCenter.clone().add(0, 1.85, 0));
            arrow.text(mm.deserialize("<red><bold>❗ TUDUH BOHONG & REVEAL ❗</bold></red>"));
            demoCard.teleport(demoCenter.clone().add(0, 1.25, 0));
            demoCard.setItemStack(CardType.QUEEN.createDisplayItem());
            demoCard.setGlowing(true);
            demoCard.setGlowColorOverride(Color.fromRGB(255, 40, 40));
            plugin.getSoundFX().playCallLiarDramatic(audience, demoCenter);
            broadcastStepPrompt(audience, "<red><bold>SIMULASI 4/5: TUDUH BOHONG!</bold></red>",
                    p -> "<gray>Tekan <red>" + plugin.getKeybindManager().formatPrompt(p, GameAction.TUDUH_BOHONG)
                            + "</red> untuk membuka kartu lawan! Ternyata QUEEN (BOHONG)!");
        });

        // LANGKAH 5: Russian Roulette Aman (Peluru Kosong)
        tl.at(stepTicks * 4, () -> {
            demoCard.setItemStack(CardType.createRevolverItem(false));
            demoCard.setGlowColorOverride(Color.fromRGB(255, 190, 50));
            arrow.text(mm.deserialize("<gold><bold>🔫 TARIK PELATUK (AMAN/DEMO)</bold></gold>"));
            broadcastStepPrompt(audience, "<gold><bold>SIMULASI 5/5: RUSSIAN ROULETTE</bold></gold>",
                    p -> "<gray>Yang salah tekan <red>" + plugin.getKeybindManager().formatPrompt(p, GameAction.TARIK_PELATUK)
                            + "</red>! (Di simulasi peluru kosong — tidak ada yang gugur)");
            plugin.getSoundFX().playRevolverSpinTick(audience, demoCenter, 1.1f);
        });

        tl.at(stepTicks * 4 + 35, () -> {
            plugin.getSoundFX().playRevolverClickSurvived(audience, demoCenter);
            plugin.getParticleFX().spawnRouletteSurvived(demoCenter.clone().add(0, 1.2, 0));
            arrow.text(mm.deserialize("<green><bold>💨 *KLIK!* SIMULASI SELESAI — SIAP BERMAIN!</bold></green>"));
        });

        tl.onTick(t -> {
            if (!watchers.isEmpty()) {
                double progress = t / (double) totalTicks;
                tl.moveCameraRig(CinematicEngine.lerpLocation(camA, camB, progress, Easing.EASE_IN_OUT_CUBIC));
            }
            if (!demoCard.isDead()) {
                tl.applyInterpolatedTransform(
                        demoCard,
                        new Vector3f(0f, (float) (Math.sin(t * 0.12) * 0.06), 0f),
                        new Quaternionf().rotateY(t * 0.08f),
                        new Vector3f(0.85f, 0.85f, 0.85f),
                        2
                );
            }
        });

        engine.start(tl);
    }

    private void broadcastStepPrompt(List<Player> audience, String titleMini, java.util.function.Function<Player, String> subtitleFn) {
        for (Player p : audience) {
            if (p == null || !p.isOnline()) continue;
            Component title = mm.deserialize(titleMini);
            Component sub = mm.deserialize(subtitleFn.apply(p));
            p.showTitle(Title.title(title, sub, Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2600), Duration.ofMillis(300))));
            p.sendActionBar(sub);
        }
    }
}
