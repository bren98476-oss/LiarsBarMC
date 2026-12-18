package id.liarsbar.cinematic;

import id.liarsbar.cinematic.CinematicEngine.Easing;
import id.liarsbar.cinematic.CinematicEngine.Timeline;
import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.CardType;
import id.liarsbar.game.PlayerState;
import id.liarsbar.game.RoundManager;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Firework;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Fase 4.2 — 5 Variasi Sinematik Kemenangan berbasis CinematicEngine (dipilih acak berbobot dari config.yml):
 * 1. CONFETTI_FIREWORKS — Confetti partikel & kembang api non-damage.
 * 2. GOLDEN_RAIN        — Hujan emas (ItemDisplay gold ingot/nugget jatuh + partikel emas).
 * 3. FLOATING_CROWN     — Mahkota ItemDisplay (crown_gold) turun & berputar di atas kepala pemenang.
 * 4. ORBIT_GOLD_TEXT    — Orbit kamera CinematicEngine mengelilingi teks emas raksasa.
 * 5. LIAR_KING_THRONE   — Takhta emas "Liar King" terangkat naik dari permukaan meja.
 */
public final class WinnerCinematic {

    public enum Variation {
        CONFETTI_FIREWORKS,
        GOLDEN_RAIN,
        FLOATING_CROWN,
        ORBIT_GOLD_TEXT,
        LIAR_KING_THRONE;

        public static Variation fromString(String s) {
            if (s == null) return null;
            for (Variation v : values()) {
                if (v.name().equalsIgnoreCase(s.trim())) return v;
            }
            return null;
        }
    }

    private static final Random RNG = new Random();
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private WinnerCinematic() {}

    public static Variation pickWeighted(Map<String, Integer> weights) {
        int total = 0;
        for (Variation v : Variation.values()) {
            total += Math.max(0, weights.getOrDefault(v.name(), 20));
        }
        if (total <= 0) return Variation.CONFETTI_FIREWORKS;
        int roll = RNG.nextInt(total);
        int acc = 0;
        for (Variation v : Variation.values()) {
            acc += Math.max(0, weights.getOrDefault(v.name(), 20));
            if (roll < acc) return v;
        }
        return Variation.CONFETTI_FIREWORKS;
    }

    public static void play(
            LiarsBarPlugin plugin,
            CinematicEngine engine,
            RoundManager rm,
            PlayerState winnerState,
            Location centerLocation,
            Variation forcedVariation,
            Runnable onComplete
    ) {
        World world = centerLocation.getWorld();
        if (world == null || plugin.getConfigManager().isSkipAllCinematics()) {
            if (onComplete != null) onComplete.run();
            return;
        }

        Variation variation = forcedVariation != null
                ? forcedVariation
                : pickWeighted(plugin.getConfigManager().getWinnerWeights());

        int duration = plugin.getConfigManager().getWinnerCelebrationTicks();
        Collection<Player> viewers = rm != null ? rm.getOnlineParticipants() : world.getPlayers();
        String rawName = winnerState != null ? winnerState.getPlayerName() : "Juara Meja";
        String safeName = plugin.getMessageManager().escapePlayerInput(rawName);
        Player winnerPlayer = winnerState != null ? Bukkit.getPlayer(winnerState.getPlayerId()) : null;
        Location winnerFocus = winnerPlayer != null ? winnerPlayer.getLocation() : centerLocation;

        Timeline tl = engine.createTimeline("winner_" + variation.name().toLowerCase(), rm, duration, true, onComplete);

        tl.at(1, () -> {
            plugin.getSoundFX().playVictoryFanfare(viewers, centerLocation);
            Title winTitle = Title.title(
                    plugin.getMessageManager().getRaw("game.winner-title"),
                    plugin.getMessageManager().getRaw("game.winner-subtitle", "winner", safeName),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(3400), Duration.ofMillis(600))
            );
            for (Player p : viewers) p.showTitle(winTitle);
            if (winnerPlayer != null) winnerPlayer.setGlowing(true);
            if (rm != null) broadcastMatchRecap(plugin, rm, safeName);
        });

        tl.onCleanup(() -> {
            if (winnerPlayer != null && winnerPlayer.isOnline()) winnerPlayer.setGlowing(false);
        });

        // Hologram juara utama (tampil di semua variasi)
        TextDisplay holo = tl.track(world.spawn(centerLocation.clone().add(0, 2.35, 0), TextDisplay.class, td -> {
            td.setBillboard(Display.Billboard.CENTER);
            td.setBrightness(new Display.Brightness(15, 15));
            td.setSeeThrough(true);
            td.setBackgroundColor(Color.fromARGB(185, 25, 18, 5));
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.text(MM.deserialize(
                    "<gradient:#ffd700:#ff8c00><bold>🏆 LIAR KING: " + safeName + " 🏆</bold></gradient>\n"
                            + "<gray>Penguasa Meja Terakhir!"
            ));
            td.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1.45f, 1.45f, 1.45f), new Quaternionf()));
        }));

        switch (variation) {
            case CONFETTI_FIREWORKS -> setupConfettiFireworks(plugin, engine, tl, world, centerLocation, winnerFocus, duration);
            case GOLDEN_RAIN -> setupGoldenRain(plugin, engine, tl, world, centerLocation, winnerFocus, duration);
            case FLOATING_CROWN -> setupFloatingCrown(plugin, tl, world, winnerFocus, centerLocation);
            case ORBIT_GOLD_TEXT -> setupOrbitGoldText(engine, tl, world, centerLocation, holo, viewers, duration);
            case LIAR_KING_THRONE -> setupLiarKingThrone(plugin, tl, world, centerLocation, holo, duration);
        }

        engine.start(tl);
    }

    private static void setupConfettiFireworks(LiarsBarPlugin plugin, CinematicEngine engine, Timeline tl, World world, Location center, Location focus, int duration) {
        int[] fwTicks = {5, 28, 55, 85, 110};
        for (int ft : fwTicks) {
            if (ft < duration) {
                tl.at(ft, () -> spawnSafeFirework(plugin, world, center.clone().add((RNG.nextDouble() - 0.5) * 3.5, 1.3, (RNG.nextDouble() - 0.5) * 3.5)));
            }
        }
        tl.onTick(t -> {
            if (!engine.isDegradedTps() && t % 6 == 0) {
                plugin.getParticleFX().spawnWinnerGoldenAura(focus);
                Color c = Color.fromRGB(RNG.nextInt(256), RNG.nextInt(256), RNG.nextInt(256));
                world.spawnParticle(Particle.DUST, center.clone().add((RNG.nextDouble() - 0.5) * 4, 2.4, (RNG.nextDouble() - 0.5) * 4),
                        8, 0.6, 0.5, 0.6, 0.0, new Particle.DustOptions(c, 1.3f));
            }
        });
    }

    private static void setupGoldenRain(LiarsBarPlugin plugin, CinematicEngine engine, Timeline tl, World world, Location center, Location focus, int duration) {
        List<ItemDisplay> ingots = new ArrayList<>();
        int count = engine.isDegradedTps() ? 6 : 12;
        for (int i = 0; i < count; i++) {
            Location start = center.clone().add((RNG.nextDouble() - 0.5) * 4.2, 3.2 + RNG.nextDouble() * 1.4, (RNG.nextDouble() - 0.5) * 4.2);
            ItemDisplay ingot = tl.track(world.spawn(start, ItemDisplay.class, d -> {
                d.setItemStack(new ItemStack((RNG.nextBoolean()) ? Material.GOLD_INGOT : Material.GOLD_NUGGET));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(2);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.5f, 0.5f, 0.5f), new Quaternionf()));
            }));
            ingots.add(ingot);
        }
        tl.onTick(t -> {
            for (int i = 0; i < ingots.size(); i++) {
                ItemDisplay d = ingots.get(i);
                if (d.isDead()) continue;
                Location loc = d.getLocation().add(0, -0.11, 0);
                if (loc.getY() < center.getY() + 0.15) loc.setY(center.getY() + 3.6);
                d.teleport(loc);
                tl.applyInterpolatedTransform(d, new Vector3f(), new Quaternionf().rotateY(t * 0.2f + i), new Vector3f(0.5f, 0.5f, 0.5f), 2);
            }
            if (!engine.isDegradedTps() && t % 8 == 0) {
                plugin.getParticleFX().spawnWinnerGoldenAura(focus);
            }
        });
    }

    private static void setupFloatingCrown(LiarsBarPlugin plugin, Timeline tl, World world, Location focus, Location center) {
        Location crownHigh = focus.clone().add(0, 3.6, 0);
        Location crownHead = focus.clone().add(0, 2.25, 0);
        ItemDisplay crown = tl.track(world.spawn(crownHigh, ItemDisplay.class, d -> {
            d.setItemStack(CardType.createCrownItem());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(255, 215, 0));
            d.setTeleportDuration(2);
            d.setInterpolationDuration(2);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.85f, 0.85f, 0.85f), new Quaternionf()));
        }));
        tl.at(30, () -> spawnSafeFirework(plugin, world, center.clone().add(0, 1.5, 0)));
        tl.onTick(t -> {
            double desc = Math.min(1.0, t / 30.0);
            Location cur = CinematicEngine.lerpLocation(crownHigh, crownHead, desc, Easing.EASE_OUT_BACK);
            if (desc >= 1.0) cur.add(0, Math.sin(t * 0.15) * 0.08, 0);
            crown.teleport(cur);
            tl.applyInterpolatedTransform(crown, new Vector3f(), new Quaternionf().rotateY(t * 0.14f), new Vector3f(0.85f, 0.85f, 0.85f), 2);
            if (t % 8 == 0) plugin.getParticleFX().spawnWinnerGoldenAura(focus);
        });
    }

    private static void setupOrbitGoldText(CinematicEngine engine, Timeline tl, World world, Location center, TextDisplay holo, Collection<Player> viewers, int duration) {
        double dist = 4.2;
        Location initCam = center.clone().add(dist, 2.4, 0);
        initCam.setDirection(center.clone().add(0, 1.6, 0).toVector().subtract(initCam.toVector()));
        if (viewers.size() <= 16 && !engine.isDegradedTps()) {
            tl.attachCameraRig(initCam, viewers);
        }
        tl.onTick(t -> {
            double theta = (t / (double) duration) * Math.PI * 2.0;
            Location nextCam = center.clone().add(Math.cos(theta) * dist, 2.2 + Math.sin(theta) * 0.4, Math.sin(theta) * dist);
            nextCam.setDirection(center.clone().add(0, 1.7, 0).toVector().subtract(nextCam.toVector()));
            tl.moveCameraRig(nextCam);
            float pulse = 1.45f + (float) (Math.sin(t * 0.2) * 0.18);
            tl.applyInterpolatedTransform(holo, new Vector3f(), new Quaternionf(), new Vector3f(pulse, pulse, pulse), 2);
        });
    }

    private static void setupLiarKingThrone(LiarsBarPlugin plugin, Timeline tl, World world, Location center, TextDisplay holo, int duration) {
        Location low = center.clone().add(0, -0.4, 0);
        Location high = center.clone().add(0, 0.85, 0);
        BlockDisplay base = tl.track(world.spawn(low, BlockDisplay.class, bd -> {
            bd.setBlock(Material.GOLD_BLOCK.createBlockData());
            bd.setBrightness(new Display.Brightness(15, 15));
            bd.setGlowing(true);
            bd.setGlowColorOverride(Color.fromRGB(255, 200, 30));
            bd.setTeleportDuration(2);
            bd.setTransformation(new Transformation(new Vector3f(-0.6f, 0f, -0.6f), new Quaternionf(), new Vector3f(1.2f, 0.5f, 1.2f), new Quaternionf()));
        }));
        BlockDisplay backrest = tl.track(world.spawn(low.clone().add(0, 0.5, -0.45), BlockDisplay.class, bd -> {
            bd.setBlock(Material.RED_WOOL.createBlockData());
            bd.setBrightness(new Display.Brightness(15, 15));
            bd.setTeleportDuration(2);
            bd.setTransformation(new Transformation(new Vector3f(-0.55f, 0f, -0.15f), new Quaternionf(), new Vector3f(1.1f, 1.4f, 0.3f), new Quaternionf()));
        }));
        tl.at(35, () -> spawnSafeFirework(plugin, world, center.clone().add(0, 2.2, 0)));
        tl.onTick(t -> {
            double p = Math.min(1.0, t / 36.0);
            Location cur = CinematicEngine.lerpLocation(low, high, p, Easing.EASE_OUT_BACK);
            base.teleport(cur);
            backrest.teleport(cur.clone().add(0, 0.5, -0.45));
            if (t % 10 == 0) plugin.getParticleFX().spawnWinnerGoldenAura(cur);
        });
    }

    private static void spawnSafeFirework(LiarsBarPlugin plugin, World world, Location loc) {
        Firework fw = world.spawn(loc, Firework.class, f -> {
            FireworkMeta meta = f.getFireworkMeta();
            meta.setPower(0);
            meta.addEffect(FireworkEffect.builder()
                    .with(FireworkEffect.Type.BALL_LARGE)
                    .withColor(Color.fromRGB(255, 200, 30), Color.fromRGB(200, 20, 35))
                    .withFade(Color.WHITE)
                    .trail(true).flicker(true).build());
            f.setFireworkMeta(meta);
        });
        EntityCleanupUtil.markSafeFirework(plugin, fw);
        EntityCleanupUtil.markTemporary(plugin, fw);
        fw.detonate();
    }

    private static void broadcastMatchRecap(LiarsBarPlugin plugin, RoundManager rm, String safeWinnerName) {
        Collection<PlayerState> all = rm.getAllStates();
        PlayerState topLiar = all.stream().max(Comparator.comparingInt(PlayerState::getMatchLiesSucceeded)).orElse(null);
        PlayerState topDetective = all.stream().max(Comparator.comparingInt(PlayerState::getMatchAccurateCalls)).orElse(null);
        PlayerState topSurvivor = all.stream().max(Comparator.comparingInt(PlayerState::getMatchRouletteSurvived)).orElse(null);

        String liarLine = topLiar != null && topLiar.getMatchLiesSucceeded() > 0
                ? plugin.getMessageManager().escapePlayerInput(topLiar.getPlayerName()) + " <dark_gray>(" + topLiar.getMatchLiesSucceeded() + "x lolos bohong)"
                : "-";
        String detLine = topDetective != null && topDetective.getMatchAccurateCalls() > 0
                ? plugin.getMessageManager().escapePlayerInput(topDetective.getPlayerName()) + " <dark_gray>(" + topDetective.getMatchAccurateCalls() + "x tuduhan tepat)"
                : "-";
        String survLine = topSurvivor != null && topSurvivor.getMatchRouletteSurvived() > 0
                ? plugin.getMessageManager().escapePlayerInput(topSurvivor.getPlayerName()) + " <dark_gray>(" + topSurvivor.getMatchRouletteSurvived() + "x selamat roulette)"
                : "-";

        String summary = "<dark_gray><st>                                                                </st>\n"
                + " <gradient:#ffd700:#ff8c00><bold>🏆 REKAP PERTANDINGAN LIAR'S BAR</bold></gradient>\n"
                + " <gray>• Pemenang Utama:</gray> <yellow><bold>" + safeWinnerName + "</bold></yellow> <dark_gray>(Total " + rm.getRoundNumber() + " Ronde)</dark_gray>\n"
                + " <gray>• Raja Gertak:</gray> <gold>" + liarLine + "</gold>\n"
                + " <gray>• Detektif Tajam:</gray> <aqua>" + detLine + "</aqua>\n"
                + " <gray>• Bernyawa Sembilan:</gray> <green>" + survLine + "</green>\n"
                + "<dark_gray><st>                                                                </st>";
        rm.broadcastComponent(MM.deserialize(summary));
    }
}
