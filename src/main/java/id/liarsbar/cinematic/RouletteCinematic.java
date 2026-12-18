package id.liarsbar.cinematic;

import id.liarsbar.arena.TableSeatLayout.SeatPosition;
import id.liarsbar.cinematic.CinematicEngine.Easing;
import id.liarsbar.cinematic.CinematicEngine.Timeline;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.CardType;
import id.liarsbar.game.PlayerState;
import id.liarsbar.game.RoundManager;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collection;

/**
 * Fase 2.1 & 2.2 — Sinematik Revolver per Kursi berbasis CinematicEngine:
 * 1) Fase Persiapan (playPrepareTimeline):
 *    - Revolver di meja kursi terangkat ke tangan pemain (revolver meja disembunyikan sementara).
 *    - Silinder terpisah (revolver_cylinder) terbuka ke samping.
 *    - 1 peluru (atau 2 peluru di mode Double-Barrel) meluncur masuk ke silinder (revolver_bullet).
 *    - Silinder DIPUTAR kencang ala revolver sheriff dengan interpolasi rotasi + bunyi klik cepat.
 *    - Silinder menutup kembali, lalu revolver diarahkan ke pelipis kepala pemain -> masuk TRIGGER_WINDOW.
 * 2) Fase Tarik Pelatuk (playTriggerOutcomeTimeline):
 *    - Dieksekusi saat pemain menekan aksi TARIK_PELATUK atau waktu jendela habis.
 *    - Hasil (kena/zonk) sudah ditentukan server via RNG PlayerState.pullTrigger (adil & anti-manipulasi).
 */
public final class RouletteCinematic {

    private RouletteCinematic() {}

    /**
     * Memainkan animasi angkat revolver -> buka silinder -> masuk peluru -> putar silinder sheriff -> arahkan ke kepala.
     * Menyerahkan entitas ItemDisplay revolver yang tetap berada di pelipis selama TRIGGER_WINDOW lewat callback.
     */
    public static void playPrepareTimeline(
            LiarsBarPlugin plugin,
            CinematicEngine engine,
            RoundManager rm,
            PlayerState targetState,
            Location fallbackHeadLoc,
            int bulletsToLoad,
            java.util.function.Consumer<ItemDisplay> onReadyToTrigger
    ) {
        final Location headLoc;
        final float yawToCenter;
        final Location restLoc;
        if (targetState != null && targetState.getSeatPosition() != null) {
            SeatPosition seat = targetState.getSeatPosition();
            headLoc = seat.playerHeadLocation().clone();
            yawToCenter = seat.yawToCenter();
            Location seatRev = rm != null ? rm.getTableVisualManager().getSeatRevolverLocation(targetState.getPlayerId()) : null;
            restLoc = seatRev != null ? seatRev : seat.revolverRestLocation().clone();
        } else {
            headLoc = fallbackHeadLoc.clone();
            yawToCenter = fallbackHeadLoc.getYaw();
            restLoc = fallbackHeadLoc.clone().add(0, -0.5, 0.5);
        }

        World world = headLoc.getWorld();
        if (world == null) {
            if (onReadyToTrigger != null) onReadyToTrigger.accept(null);
            return;
        }

        Vector forward = getForward(headLoc, yawToCenter);
        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();
        Collection<Player> viewers = rm != null ? rm.getOnlineParticipants() : world.getPlayers();
        Player victim = targetState != null ? Bukkit.getPlayer(targetState.getPlayerId()) : null;

        // Lokasi kunci animasi
        Location handInspectLoc = headLoc.clone().add(forward.clone().multiply(0.58)).add(0, -0.22, 0);
        handInspectLoc.setDirection(forward.clone().multiply(-1));

        Location templeAimLoc = headLoc.clone()
                .add(forward.clone().multiply(0.40))
                .add(right.clone().multiply(0.24))
                .add(0, -0.04, 0);
        templeAimLoc.setDirection(headLoc.toVector().subtract(templeAimLoc.toVector()));

        // Sembunyikan revolver statis di meja selama diangkat
        if (rm != null && targetState != null) {
            rm.getTableVisualManager().setSeatRevolverVisible(targetState.getPlayerId(), false);
        }
        if (victim != null) {
            victim.setGlowing(true);
        }
        if (!engine.isDegradedTps()) {
            for (Player p : viewers) {
                if (victim == null || !p.getUniqueId().equals(victim.getUniqueId())) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 65, 0, false, false, false));
                }
            }
        }

        // Spawn body revolver (dibiarkan hidup setelah prepare selesai untuk dipegang selama TRIGGER_WINDOW)
        ItemDisplay gunBody = world.spawn(restLoc, ItemDisplay.class, d -> {
            d.setItemStack(CardType.createRevolverBodyItem());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(2);
            d.setInterpolationDuration(2);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(255, 175, 55));
            d.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f), new Quaternionf(), new Vector3f(0.65f, 0.65f, 0.65f), new Quaternionf()
            ));
        });
        id.liarsbar.core.EntityCleanupUtil.markTemporary(plugin, gunBody, rm != null ? rm.getArena().getName() : "testfx");

        // Timeline 54 tick (2.7 detik)
        Timeline tl = engine.createTimeline("roulette_prepare", rm, 54, false, () -> {
            if (!gunBody.isDead()) {
                gunBody.setItemStack(CardType.createRevolverItem(false));
                gunBody.teleport(templeAimLoc);
                gunBody.setGlowColorOverride(Color.fromRGB(255, 45, 45));
            }
            if (onReadyToTrigger != null) {
                onReadyToTrigger.accept(gunBody);
            }
        });

        ItemDisplay cylinderDisp = tl.track(world.spawn(restLoc, ItemDisplay.class, d -> {
            d.setItemStack(CardType.createRevolverCylinderItem());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(2);
            d.setInterpolationDuration(2);
            d.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f), new Quaternionf(), new Vector3f(0.65f, 0.65f, 0.65f), new Quaternionf()
            ));
        }));

        ItemDisplay bullet1 = tl.track(world.spawn(handInspectLoc.clone().add(right.clone().multiply(0.32)).add(0, -0.18, 0), ItemDisplay.class, d -> {
            d.setItemStack(new org.bukkit.inventory.ItemStack(org.bukkit.Material.AIR));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(2);
            d.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f), new Quaternionf(), new Vector3f(0.45f, 0.45f, 0.45f), new Quaternionf()
            ));
        }));

        final boolean loadTwo = bulletsToLoad >= 2;
        ItemDisplay bullet2 = loadTwo ? tl.track(world.spawn(handInspectLoc.clone().add(right.clone().multiply(0.38)).add(0, -0.22, 0), ItemDisplay.class, d -> {
            d.setItemStack(new org.bukkit.inventory.ItemStack(org.bukkit.Material.AIR));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(2);
            d.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f), new Quaternionf(), new Vector3f(0.45f, 0.45f, 0.45f), new Quaternionf()
            ));
        })) : null;

        // Keyframe suara buka silinder & masuk peluru
        tl.at(13, () -> {
            plugin.getSoundFX().playRevolverSpinTick(viewers, handInspectLoc, 0.75f);
            bullet1.setItemStack(CardType.createRevolverBulletItem());
            if (bullet2 != null) bullet2.setItemStack(CardType.createRevolverBulletItem());
        });
        tl.at(24, () -> {
            bullet1.setItemStack(new org.bukkit.inventory.ItemStack(org.bukkit.Material.AIR));
            if (bullet2 != null) bullet2.setItemStack(new org.bukkit.inventory.ItemStack(org.bukkit.Material.AIR));
            plugin.getSoundFX().playRevolverSpinTick(viewers, handInspectLoc, 1.45f);
        });
        tl.at(42, () -> plugin.getSoundFX().playRevolverSpinTick(viewers, handInspectLoc, 0.9f));

        tl.onTick(t -> {
            if (t % 5 == 0 && !engine.isDegradedTps()) {
                plugin.getParticleFX().spawnPunishmentSpotlightBeam(headLoc, t > 35);
            }

            // 1..12: Revolver terangkat dari meja ke posisi inspeksi tangan
            if (t <= 12) {
                double p = t / 12.0;
                Location cur = CinematicEngine.lerpLocation(restLoc, handInspectLoc, p, Easing.EASE_OUT_QUAD);
                if (!gunBody.isDead()) gunBody.teleport(cur);
                if (!cylinderDisp.isDead()) cylinderDisp.teleport(cur);
            }
            // 13..24: Silinder terbuka ke samping + peluru meluncur masuk
            else if (t <= 24) {
                double p = (t - 12) / 12.0;
                double swingOut = Math.min(1.0, p * 2.0) * 0.14;
                Location openCylLoc = handInspectLoc.clone().add(right.clone().multiply(swingOut));
                if (!cylinderDisp.isDead()) {
                    cylinderDisp.teleport(openCylLoc);
                }
                Location b1Start = handInspectLoc.clone().add(right.clone().multiply(0.32)).add(0, -0.20, 0);
                bullet1.teleport(CinematicEngine.lerpLocation(b1Start, openCylLoc, p, Easing.EASE_IN_QUAD));
                if (bullet2 != null) {
                    Location b2Start = handInspectLoc.clone().add(right.clone().multiply(0.40)).add(0, -0.26, 0);
                    bullet2.teleport(CinematicEngine.lerpLocation(b2Start, openCylLoc, Math.max(0.0, (p - 0.15) / 0.85), Easing.EASE_IN_QUAD));
                }
            }
            // 25..40: Silinder DIPUTAR kencang ala sheriff!
            else if (t <= 40) {
                double p = (t - 24) / 16.0;
                double swingOut = 0.14 * (1.0 - Math.max(0.0, (p - 0.75) / 0.25));
                Location cylLoc = handInspectLoc.clone().add(right.clone().multiply(swingOut));
                if (!cylinderDisp.isDead()) {
                    cylinderDisp.teleport(cylLoc);
                    float spinAngle = (float) (Easing.EASE_OUT_QUAD.apply(p) * Math.PI * 10.0);
                    tl.applyInterpolatedTransform(
                            cylinderDisp,
                            new Vector3f(0f, 0f, 0f),
                            new Quaternionf().rotateZ(spinAngle),
                            new Vector3f(0.65f, 0.65f, 0.65f),
                            2
                    );
                }
                if (t % 2 == 0) {
                    plugin.getSoundFX().playRevolverSpinTick(viewers, handInspectLoc, 1.0f + (float) (p * 0.55));
                }
            }
            // 41..54: Silinder terkunci, revolver diarahkan ke pelipis kepala
            else {
                double p = (t - 40) / 14.0;
                Location aimed = CinematicEngine.lerpLocation(handInspectLoc, templeAimLoc, p, Easing.EASE_IN_OUT_CUBIC);
                if (!gunBody.isDead()) gunBody.teleport(aimed);
                if (!cylinderDisp.isDead()) cylinderDisp.teleport(aimed);
            }
        });

        engine.start(tl);
    }

    /**
     * Memainkan momen letusan tembakan (DOR!) atau klik selamat (*KLIK...*) setelah pemain menarik pelatuk.
     */
    public static void playFireOutcomeTimeline(
            LiarsBarPlugin plugin,
            CinematicEngine engine,
            RoundManager rm,
            PlayerState targetState,
            Location fallbackHeadLoc,
            ItemDisplay heldGunDisplay,
            boolean willExplode,
            Runnable onComplete
    ) {
        final Location headLoc;
        final float yawToCenter;
        if (targetState != null && targetState.getSeatPosition() != null) {
            headLoc = targetState.getSeatPosition().playerHeadLocation().clone();
            yawToCenter = targetState.getSeatPosition().yawToCenter();
        } else {
            headLoc = fallbackHeadLoc.clone();
            yawToCenter = fallbackHeadLoc.getYaw();
        }

        World world = headLoc.getWorld();
        if (world == null) {
            if (onComplete != null) onComplete.run();
            return;
        }
        Collection<Player> viewers = rm != null ? rm.getOnlineParticipants() : world.getPlayers();
        Player victim = targetState != null ? Bukkit.getPlayer(targetState.getPlayerId()) : null;

        Timeline tl = engine.createTimeline("roulette_fire", rm, 26, false, onComplete);
        if (heldGunDisplay != null) {
            tl.track(heldGunDisplay);
        }

        tl.onCleanup(() -> {
            if (victim != null) victim.setGlowing(false);
            // Kembalikan revolver ke meja kursi apabila pemain selamat
            if (!willExplode && rm != null && targetState != null && targetState.isAlive()) {
                rm.getTableVisualManager().setSeatRevolverVisible(targetState.getPlayerId(), true);
            }
        });

        tl.at(1, () -> {
            Location muzzle = (heldGunDisplay != null && !heldGunDisplay.isDead())
                    ? heldGunDisplay.getLocation()
                    : headLoc.clone().add(getForward(headLoc, yawToCenter).multiply(0.35));

            if (!willExplode) {
                plugin.getSoundFX().playRevolverClickSurvived(viewers, muzzle);
                plugin.getParticleFX().spawnRouletteSurvived(muzzle);
                if (heldGunDisplay != null && !heldGunDisplay.isDead()) {
                    heldGunDisplay.setGlowColorOverride(Color.fromRGB(80, 255, 120));
                    tl.applyInterpolatedTransform(
                            heldGunDisplay,
                            new Vector3f(0f, 0.08f, 0f),
                            new Quaternionf().rotateX(-0.45f),
                            new Vector3f(0.68f, 0.68f, 0.68f),
                            4
                    );
                }
            } else {
                plugin.getSoundFX().playRevolverBang(viewers, headLoc);
                plugin.getParticleFX().spawnEliminationBurst(headLoc);
                if (heldGunDisplay != null && !heldGunDisplay.isDead()) {
                    heldGunDisplay.setItemStack(CardType.createRevolverItem(true));
                    tl.applyInterpolatedTransform(
                            heldGunDisplay,
                            new Vector3f(0f, 0.16f, 0f),
                            new Quaternionf().rotateX(-0.95f),
                            new Vector3f(0.84f, 0.84f, 0.84f),
                            3
                    );
                }
            }
        });

        tl.at(12, () -> {
            if (willExplode && heldGunDisplay != null && !heldGunDisplay.isDead()) {
                heldGunDisplay.remove();
            }
        });

        engine.start(tl);
    }

    private static Vector getForward(Location headLoc, float yaw) {
        Location tmp = headLoc.clone();
        tmp.setYaw(yaw);
        tmp.setPitch(0f);
        Vector dir = tmp.getDirection().setY(0);
        return dir.lengthSquared() < 1.0E-4 ? new Vector(0, 0, 1) : dir.normalize();
    }
}
