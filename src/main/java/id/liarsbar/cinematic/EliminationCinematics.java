package id.liarsbar.cinematic;

import id.liarsbar.cinematic.CinematicEngine.Easing;
import id.liarsbar.cinematic.CinematicEngine.Timeline;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.CardType;
import id.liarsbar.game.PlayerState;
import id.liarsbar.game.RoundManager;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Fase 4.1 — 5 Variasi Sinematik Eliminasi berbasis CinematicEngine (dipilih acak berbobot dari config.yml):
 * 1. CLASSIC_BLAST     — Letusan klasik + layar merah + getar kamera.
 * 2. SLOW_MOTION_BURST — Simulasi slow-motion lewat interpolasi lambat + ledakan partikel bertahap (tanpa ubah tickrate!).
 * 3. CHAIR_KNOCKBACK   — Kursi terdorong mundur lalu jatuh terguling.
 * 4. BLACKOUT_LIGHTS   — Lampu & sorot padam gelap gulita lalu suara letusan menggema.
 * 5. SOUL_ASCENSION    — Jiwa bercahaya melayang naik ke balkon penonton.
 */
public final class EliminationCinematics {

    public enum Variation {
        CLASSIC_BLAST,
        SLOW_MOTION_BURST,
        CHAIR_KNOCKBACK,
        BLACKOUT_LIGHTS,
        SOUL_ASCENSION;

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

    private EliminationCinematics() {}

    public static Variation pickWeighted(Map<String, Integer> weights) {
        int total = 0;
        for (Variation v : Variation.values()) {
            total += Math.max(0, weights.getOrDefault(v.name(), 20));
        }
        if (total <= 0) return Variation.CLASSIC_BLAST;
        int roll = RNG.nextInt(total);
        int acc = 0;
        for (Variation v : Variation.values()) {
            acc += Math.max(0, weights.getOrDefault(v.name(), 20));
            if (roll < acc) return v;
        }
        return Variation.CLASSIC_BLAST;
    }

    public static void play(
            LiarsBarPlugin plugin,
            CinematicEngine engine,
            RoundManager rm,
            PlayerState victimState,
            Location fallbackLoc,
            Variation forcedVariation,
            Runnable onComplete
    ) {
        if (plugin.getConfigManager().isSkipAllCinematics()) {
            if (onComplete != null) onComplete.run();
            return;
        }
        Variation variation = forcedVariation != null
                ? forcedVariation
                : pickWeighted(plugin.getConfigManager().getEliminationWeights());

        Location focusLoc = (victimState != null && victimState.getSeatPosition() != null)
                ? victimState.getSeatPosition().playerHeadLocation().clone()
                : fallbackLoc.clone();
        float yaw = (victimState != null && victimState.getSeatPosition() != null)
                ? victimState.getSeatPosition().yawToCenter()
                : fallbackLoc.getYaw();

        World world = focusLoc.getWorld();
        if (world == null) {
            if (onComplete != null) onComplete.run();
            return;
        }
        Collection<Player> viewers = rm != null ? rm.getOnlineParticipants() : world.getPlayers();
        Player victim = victimState != null ? Bukkit.getPlayer(victimState.getPlayerId()) : null;

        switch (variation) {
            case CLASSIC_BLAST -> playClassicBlast(plugin, engine, rm, focusLoc, yaw, viewers, victim, onComplete);
            case SLOW_MOTION_BURST -> playSlowMotionBurst(plugin, engine, rm, focusLoc, viewers, onComplete);
            case CHAIR_KNOCKBACK -> playChairKnockback(plugin, engine, rm, focusLoc, yaw, viewers, onComplete);
            case BLACKOUT_LIGHTS -> playBlackoutLights(plugin, engine, rm, focusLoc, viewers, onComplete);
            case SOUL_ASCENSION -> playSoulAscension(plugin, engine, rm, focusLoc, viewers, onComplete);
        }
    }

    private static void playClassicBlast(
            LiarsBarPlugin plugin, CinematicEngine engine, RoundManager rm,
            Location focus, float yaw, Collection<Player> viewers, Player victim, Runnable onComplete
    ) {
        Timeline tl = engine.createTimeline("elim_classic_blast", rm, 32, false, onComplete);
        boolean useCam = rm != null && viewers.size() <= plugin.getConfigManager().getPovMaxPlayers() && !engine.isDegradedTps();
        Location baseCam = computeFrontCam(focus, yaw, 2.3, 0.3);
        if (useCam && victim != null) {
            tl.attachCameraRig(baseCam, List.of(victim));
        }

        tl.at(1, () -> {
            plugin.getSoundFX().playRevolverBang(viewers, focus);
            plugin.getParticleFX().spawnEliminationBurst(focus);
            Title redFlash = Title.title(
                    MM.deserialize("<dark_red><bold>✖ DOR!! ✖</bold></dark_red>"),
                    MM.deserialize("<red>Eliminasi Klasik"),
                    Title.Times.times(Duration.ofMillis(50), Duration.ofMillis(700), Duration.ofMillis(300))
            );
            if (victim != null) victim.showTitle(redFlash);
        });

        tl.onTick(t -> {
            if (useCam && t <= 16) {
                double amp = 0.20 * (1.0 - (t / 16.0));
                double dx = ((t & 1) == 0 ? amp : -amp);
                double dy = ((t % 3 == 0) ? amp * 0.7 : -amp * 0.7);
                tl.moveCameraRig(baseCam.clone().add(dx, dy, 0));
            }
        });

        engine.start(tl);
    }

    private static void playSlowMotionBurst(
            LiarsBarPlugin plugin, CinematicEngine engine, RoundManager rm,
            Location focus, Collection<Player> viewers, Runnable onComplete
    ) {
        // Simulasi slow-motion murni lewat interpolasi lambat Display & gelombang partikel (BUKAN mengubah TPS server!)
        Timeline tl = engine.createTimeline("elim_slow_motion", rm, 48, false, onComplete);
        World world = focus.getWorld();
        ItemDisplay slowBullet = tl.track(world.spawn(focus.clone().add(0, 0.05, 0), ItemDisplay.class, d -> {
            d.setItemStack(CardType.createRevolverBulletItem());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(255, 80, 20));
            d.setInterpolationDuration(10);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.4f, 0.4f, 0.4f), new Quaternionf()));
        }));

        tl.at(1, () -> {
            for (Player p : viewers) {
                p.playSound(focus, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.45f); // Pitch rendah ala slow-mo
            }
        });

        tl.onTick(t -> {
            double progress = t / 48.0;
            float scale = (float) (0.4 + Easing.EASE_OUT_QUAD.apply(progress) * 1.4);
            tl.applyInterpolatedTransform(
                    slowBullet,
                    new Vector3f(0f, (float) (progress * 0.45), 0f),
                    new Quaternionf().rotateY((float) (progress * Math.PI * 1.5)),
                    new Vector3f(scale, scale, scale),
                    6
            );
            if (!engine.isDegradedTps() && t % 6 == 0) {
                plugin.getParticleFX().spawnCallLiarShockwaveRing(focus.clone().add(0, -0.3, 0), 0.4 + (progress * 1.8), true);
                world.spawnParticle(Particle.SMOKE, focus, 8, 0.35, 0.35, 0.35, 0.01);
            }
        });

        tl.at(44, () -> plugin.getParticleFX().spawnEliminationBurst(focus));
        engine.start(tl);
    }

    private static void playChairKnockback(
            LiarsBarPlugin plugin, CinematicEngine engine, RoundManager rm,
            Location focus, float yaw, Collection<Player> viewers, Runnable onComplete
    ) {
        Timeline tl = engine.createTimeline("elim_chair_knockback", rm, 36, false, onComplete);
        World world = focus.getWorld();
        Location tmp = focus.clone();
        tmp.setYaw(yaw);
        tmp.setPitch(0f);
        Vector backDir = tmp.getDirection().setY(0).normalize().multiply(-1);

        Location chairStart = focus.clone().add(0, -0.95, 0);
        Location chairEnd = chairStart.clone().add(backDir.clone().multiply(1.45)).add(0, -0.22, 0);

        BlockDisplay fallingChair = tl.track(world.spawn(chairStart, BlockDisplay.class, bd -> {
            bd.setBlock(Material.DARK_OAK_STAIRS.createBlockData());
            bd.setBrightness(new Display.Brightness(15, 15));
            bd.setTeleportDuration(2);
            bd.setInterpolationDuration(2);
            bd.setTransformation(new Transformation(
                    new Vector3f(-0.35f, 0f, -0.35f), new Quaternionf(), new Vector3f(0.7f, 0.7f, 0.7f), new Quaternionf()
            ));
        }));

        tl.at(1, () -> {
            plugin.getSoundFX().playRevolverBang(viewers, focus);
            plugin.getParticleFX().spawnEliminationBurst(focus);
        });
        tl.at(24, () -> {
            for (Player p : viewers) p.playSound(chairEnd, Sound.BLOCK_WOOD_BREAK, 1.1f, 0.7f);
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, chairEnd.clone().add(0, 0.2, 0), 8, 0.3, 0.1, 0.3, 0.01);
        });

        tl.onTick(t -> {
            double p = Math.min(1.0, t / 24.0);
            Location cur = CinematicEngine.lerpLocation(chairStart, chairEnd, p, Easing.EASE_OUT_QUAD);
            fallingChair.teleport(cur);
            float tilt = (float) (Easing.BOUNCE.apply(p) * (Math.PI / 2.0));
            tl.applyInterpolatedTransform(
                    fallingChair,
                    new Vector3f(-0.35f, 0f, -0.35f),
                    new Quaternionf().rotateX(tilt),
                    new Vector3f(0.7f, 0.7f, 0.7f),
                    2
            );
        });

        engine.start(tl);
    }

    private static void playBlackoutLights(
            LiarsBarPlugin plugin, CinematicEngine engine, RoundManager rm,
            Location focus, Collection<Player> viewers, Runnable onComplete
    ) {
        Timeline tl = engine.createTimeline("elim_blackout", rm, 42, false, onComplete);
        tl.at(1, () -> {
            for (Player p : viewers) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 44, 1, false, false, false));
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 26, 0, false, false, false));
                p.playSound(focus, Sound.BLOCK_BEACON_DEACTIVATE, 1.0f, 0.55f);
            }
        });
        tl.at(18, () -> {
            plugin.getSoundFX().playRevolverBang(viewers, focus);
            plugin.getParticleFX().spawnEliminationBurst(focus);
        });
        engine.start(tl);
    }

    private static void playSoulAscension(
            LiarsBarPlugin plugin, CinematicEngine engine, RoundManager rm,
            Location focus, Collection<Player> viewers, Runnable onComplete
    ) {
        Timeline tl = engine.createTimeline("elim_soul_ascension", rm, 44, false, onComplete);
        World world = focus.getWorld();
        Location start = focus.clone();
        Location balconyTop = focus.clone().add(0, 3.8, 0);

        tl.at(1, () -> {
            plugin.getSoundFX().playRevolverBang(viewers, focus);
            plugin.getParticleFX().spawnEliminationBurst(focus);
            for (Player p : viewers) p.playSound(focus, Sound.PARTICLE_SOUL_ESCAPE, 1.2f, 0.8f);
        });

        tl.onTick(t -> {
            if (engine.isDegradedTps() && t % 4 != 0) return;
            double p = t / 44.0;
            Location cur = CinematicEngine.lerpLocation(start, balconyTop, p, Easing.EASE_IN_OUT_CUBIC);
            double angle = t * 0.45;
            double rad = 0.45 * (1.0 - p * 0.4);
            world.spawnParticle(Particle.SOUL, cur.getX() + Math.cos(angle) * rad, cur.getY(), cur.getZ() + Math.sin(angle) * rad, 2, 0.05, 0.05, 0.05, 0.01);
            world.spawnParticle(Particle.END_ROD, cur, 1, 0.08, 0.08, 0.08, 0.01);
        });

        engine.start(tl);
    }

    private static Location computeFrontCam(Location head, float yaw, double dist, double yOff) {
        double rad = Math.toRadians(yaw + 90.0);
        Location cam = head.clone().add(Math.cos(rad) * dist, yOff, Math.sin(rad) * dist);
        cam.setDirection(head.toVector().subtract(cam.toVector()));
        return cam;
    }
}
