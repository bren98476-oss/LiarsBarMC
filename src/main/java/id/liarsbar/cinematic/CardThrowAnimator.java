package id.liarsbar.cinematic;

import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.CardType;
import id.liarsbar.game.RoundManager;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;

/**
 * Animator lemparan 1-3 kartu tertutup mengikuti kurva parabola Bezier (Quadratic Bezier Arc)
 * dari tangan pemain menuju tumpukan tengah meja, lalu mendarat dengan rotasi acak realistis.
 */
public class CardThrowAnimator implements CinematicDirector.CinematicSequence {

    private static class FlyingCard {
        final ItemDisplay display;
        final Location start;
        final Location control;
        final Location end;
        final int startDelayTicks;
        final float finalYawRad;
        boolean landed = false;

        FlyingCard(ItemDisplay display, Location start, Location control, Location end, int startDelayTicks, float finalYawRad) {
            this.display = display;
            this.start = start;
            this.control = control;
            this.end = end;
            this.startDelayTicks = startDelayTicks;
            this.finalYawRad = finalYawRad;
        }
    }

    private static final int FLIGHT_DURATION_TICKS = 14;

    private final LiarsBarPlugin plugin;
    private final RoundManager roundManager;
    private final Location startHandLoc;
    private final Location tableCenter;
    private final int cardCount;
    private final Runnable onComplete;
    private final Random random = new Random();

    private final List<FlyingCard> flyingCards = new ArrayList<>(3);
    private int tickAge = 0;
    private boolean initialized = false;

    public CardThrowAnimator(
            LiarsBarPlugin plugin,
            RoundManager roundManager,
            Location startHandLoc,
            Location tableCenter,
            int cardCount,
            Runnable onComplete
    ) {
        this.plugin = plugin;
        this.roundManager = roundManager;
        this.startHandLoc = startHandLoc.clone();
        this.tableCenter = tableCenter.clone();
        this.cardCount = Math.max(1, Math.min(3, cardCount));
        this.onComplete = onComplete;
    }

    private void initialize() {
        initialized = true;
        World world = tableCenter.getWorld();
        if (world == null) return;

        Collection<Player> viewers = roundManager != null ? roundManager.getOnlineParticipants() : world.getPlayers();
        plugin.getSoundFX().playCardThrow(viewers, startHandLoc);

        for (int i = 0; i < cardCount; i++) {
            double spreadX = (random.nextDouble() - 0.5) * 0.42;
            double spreadZ = (random.nextDouble() - 0.5) * 0.42;
            Location dest = tableCenter.clone().add(spreadX, 0.03, spreadZ);

            // Titik puncak kurva Bezier di tengah lintasan
            Location midControl = new Location(
                    world,
                    (startHandLoc.getX() + dest.getX()) * 0.5,
                    Math.max(startHandLoc.getY(), dest.getY()) + 0.75 + (i * 0.08),
                    (startHandLoc.getZ() + dest.getZ()) * 0.5
            );

            float randomFinalYaw = (float) ((random.nextFloat() - 0.5f) * Math.PI * 1.6);

            ItemDisplay cardEntity = world.spawn(startHandLoc, ItemDisplay.class, d -> {
                d.setItemStack(CardType.createCardBackItem());
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(2);
                d.setInterpolationDuration(2);
                d.setViewRange(0.8f);
                d.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf().rotateX((float) (-Math.PI / 3.0)),
                        new Vector3f(0.44f, 0.44f, 0.44f),
                        new Quaternionf()
                ));
            });
            EntityCleanupUtil.markTemporary(plugin, cardEntity);

            flyingCards.add(new FlyingCard(cardEntity, startHandLoc.clone(), midControl, dest, i * 2, randomFinalYaw));
        }
    }

    @Override
    public boolean tick() {
        if (!initialized) {
            initialize();
        }
        tickAge++;

        boolean allDone = true;
        for (FlyingCard fc : flyingCards) {
            int localTick = tickAge - fc.startDelayTicks;
            if (localTick < 0) {
                allDone = false;
                continue;
            }
            if (fc.landed) {
                continue;
            }

            double t = Math.min(1.0, localTick / (double) FLIGHT_DURATION_TICKS);
            if (fc.display != null && !fc.display.isDead()) {
                Location pos = evaluateQuadraticBezier(fc.start, fc.control, fc.end, t);
                fc.display.teleport(pos);

                // Putaran kartu melayang lalu merata horisontal saat mendekati meja
                float spinY = (float) (t * Math.PI * 2.0 + fc.finalYawRad);
                float tiltX = (float) ((-Math.PI / 3.0) * (1.0 - t) + (-Math.PI / 2.0) * t);
                fc.display.setInterpolationDelay(0);
                fc.display.setInterpolationDuration(2);
                fc.display.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf().rotateY(spinY).rotateX(tiltX),
                        new Vector3f(0.44f, 0.44f, 0.44f),
                        new Quaternionf()
                ));
            }

            if (t >= 1.0) {
                fc.landed = true;
                if (fc.display != null && !fc.display.isDead()) {
                    fc.display.remove();
                }
                plugin.getParticleFX().spawnCardLand(fc.end);
                if (roundManager != null) {
                    roundManager.getTableVisualManager().addLandedCardToCenterPile(fc.end, fc.finalYawRad);
                }
            } else {
                allDone = false;
            }
        }

        if (allDone) {
            cleanup();
            if (onComplete != null) {
                onComplete.run();
            }
            return true;
        }
        return false;
    }

    private Location evaluateQuadraticBezier(Location p0, Location p1, Location p2, double t) {
        double u = 1.0 - t;
        double tt = t * t;
        double uu = u * u;
        double ut2 = 2.0 * u * t;

        double x = uu * p0.getX() + ut2 * p1.getX() + tt * p2.getX();
        double y = uu * p0.getY() + ut2 * p1.getY() + tt * p2.getY();
        double z = uu * p0.getZ() + ut2 * p1.getZ() + tt * p2.getZ();
        return new Location(p0.getWorld(), x, y, z);
    }

    @Override
    public void cleanup() {
        for (FlyingCard fc : flyingCards) {
            if (fc.display != null && !fc.display.isDead()) {
                fc.display.remove();
            }
        }
        flyingCards.clear();
    }

    @Override
    public RoundManager getRoundManager() {
        return roundManager;
    }
}
