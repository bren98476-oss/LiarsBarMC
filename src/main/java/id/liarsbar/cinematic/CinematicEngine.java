package id.liarsbar.cinematic;

import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.RoundManager;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;

public class CinematicEngine {

    public enum Easing {
        LINEAR,
        EASE_IN_QUAD,
        EASE_OUT_QUAD,
        EASE_IN_OUT_CUBIC,
        EASE_OUT_BACK,
        BOUNCE;

        public double apply(double rawT) {
            double t = Math.max(0.0, Math.min(1.0, rawT));
            return switch (this) {
                case LINEAR -> t;
                case EASE_IN_QUAD -> t * t;
                case EASE_OUT_QUAD -> 1.0 - (1.0 - t) * (1.0 - t);
                case EASE_IN_OUT_CUBIC -> t < 0.5
                        ? 4.0 * t * t * t
                        : 1.0 - Math.pow(-2.0 * t + 2.0, 3.0) / 2.0;
                case EASE_OUT_BACK -> {
                    double c1 = 1.70158;
                    double c3 = c1 + 1.0;
                    yield 1.0 + c3 * Math.pow(t - 1.0, 3.0) + c1 * Math.pow(t - 1.0, 2.0);
                }
                case BOUNCE -> {
                    double n1 = 7.5625;
                    double d1 = 2.75;
                    if (t < 1.0 / d1) yield n1 * t * t;
                    else if (t < 2.0 / d1) { double u = t - 1.5 / d1; yield n1 * u * u + 0.75; }
                    else if (t < 2.5 / d1) { double u = t - 2.25 / d1; yield n1 * u * u + 0.9375; }
                    else { double u = t - 2.625 / d1; yield n1 * u * u + 0.984375; }
                }
            };
        }
    }

    public record CameraSavedState(GameMode gameMode, Location location, Entity vehicle) {}

    public class Timeline {
        private final String name;
        private final RoundManager roundManager;
        private final String arenaName;
        private final int durationTicks;
        private final boolean skippable;
        private final Runnable onComplete;

        private final Map<Integer, List<Runnable>> keyframes = new HashMap<>();
        private final List<Consumer<Integer>> tickListeners = new ArrayList<>();
        private final List<Entity> ownedEntities = new ArrayList<>();
        private final Map<UUID, CameraSavedState> lockedCameras = new HashMap<>();
        private final List<Runnable> cleanupHooks = new ArrayList<>();

        private ItemDisplay cameraRig;
        private int currentTick = 0;
        private boolean finished = false;
        private boolean cleaned = false;

        public Timeline(String name, RoundManager roundManager, int durationTicks, boolean skippable, Runnable onComplete) {
            this.name = name;
            this.roundManager = roundManager;
            this.arenaName = roundManager != null ? roundManager.getArena().getName() : "testfx";
            this.durationTicks = Math.max(1, durationTicks);
            this.skippable = skippable;
            this.onComplete = onComplete;
        }

        public Timeline at(int tick, Runnable action) {
            keyframes.computeIfAbsent(Math.max(0, tick), k -> new ArrayList<>()).add(action);
            return this;
        }

        public Timeline onTick(Consumer<Integer> tickHandler) {
            tickListeners.add(tickHandler);
            return this;
        }

        public Timeline onCleanup(Runnable hook) {
            cleanupHooks.add(hook);
            return this;
        }

        public <T extends Entity> T track(T entity) {
            if (entity != null) {
                EntityCleanupUtil.markTemporary(plugin, entity, arenaName);
                ownedEntities.add(entity);
            }
            return entity;
        }

        public ItemDisplay attachCameraRig(Location initialLocation, Collection<Player> viewers) {
            if (isDegradedTps() || initialLocation == null || initialLocation.getWorld() == null) return null;
            World world = initialLocation.getWorld();
            this.cameraRig = track(world.spawn(initialLocation, ItemDisplay.class, d -> {
                d.setTeleportDuration(2);
                d.setInvisible(true);
            }));
            for (Player viewer : viewers) {
                if (viewer == null || !viewer.isOnline()) continue;
                lockedCameras.put(viewer.getUniqueId(), new CameraSavedState(
                        viewer.getGameMode(),
                        viewer.getLocation().clone(),
                        viewer.getVehicle()
                ));
                viewer.leaveVehicle();
                viewer.setGameMode(GameMode.SPECTATOR);
                viewer.teleport(initialLocation);
                viewer.setSpectatorTarget(cameraRig);
                globalCameraLocks.put(viewer.getUniqueId(), cameraRig);
            }
            return cameraRig;
        }

        public void moveCameraRig(Location newLocation) {
            if (cameraRig == null || cameraRig.isDead() || newLocation == null) return;
            cameraRig.teleport(newLocation);
            for (UUID uid : lockedCameras.keySet()) {
                Player p = Bukkit.getPlayer(uid);
                if (p != null && p.isOnline() && p.getGameMode() == GameMode.SPECTATOR && p.getSpectatorTarget() != cameraRig) {
                    p.setSpectatorTarget(cameraRig);
                }
            }
        }

        public void applyInterpolatedTransform(Display display, Vector3f translation, Quaternionf leftRot, Vector3f scale, int interpTicks) {
            if (display == null || display.isDead()) return;
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(Math.max(1, interpTicks));
            display.setTransformation(new Transformation(translation, leftRot, scale, new Quaternionf()));
        }

        public boolean tick() {
            if (finished) return true;
            currentTick++;
            try {
                List<Runnable> actions = keyframes.get(currentTick);
                if (actions != null) {
                    for (Runnable r : actions) r.run();
                }
                for (Consumer<Integer> handler : tickListeners) {
                    handler.accept(currentTick);
                }
                if (currentTick >= durationTicks) {
                    finish(true);
                    return true;
                }
                return false;
            } catch (Throwable ex) {
                plugin.getLogger().log(Level.WARNING, "Error pada timeline sinematik '" + name + "'", ex);
                finish(false);
                return true;
            }
        }

        public void skip() { if (!finished) finish(true); }
        public void cancel() { if (!finished) finish(false); }

        private void finish(boolean invokeOnComplete) {
            if (finished) return;
            finished = true;
            try {
                cleanup();
            } finally {
                if (invokeOnComplete && onComplete != null) {
                    try {
                        onComplete.run();
                    } catch (Throwable ex) {
                        plugin.getLogger().log(Level.WARNING, "Error callback onComplete timeline '" + name + "'", ex);
                    }
                }
            }
        }

        public void cleanup() {
            if (cleaned) return;
            cleaned = true;
            try {
                for (Map.Entry<UUID, CameraSavedState> entry : lockedCameras.entrySet()) {
                    UUID uid = entry.getKey();
                    CameraSavedState saved = entry.getValue();
                    globalCameraLocks.remove(uid);
                    Player p = Bukkit.getPlayer(uid);
                    if (p == null || !p.isOnline()) continue;
                    if (p.getGameMode() == GameMode.SPECTATOR) p.setSpectatorTarget(null);
                    p.setGameMode(saved.gameMode());
                    if (saved.location() != null && saved.location().getWorld() != null) p.teleport(saved.location());
                    if (saved.vehicle() != null && !saved.vehicle().isDead()) saved.vehicle().addPassenger(p);
                }
                lockedCameras.clear();
                for (Runnable hook : cleanupHooks) {
                    try { hook.run(); } catch (Exception ignored) {}
                }
                cleanupHooks.clear();
            } finally {
                EntityCleanupUtil.safeRemoveAll(ownedEntities);
                ownedEntities.clear();
                cameraRig = null;
            }
        }

        public RoundManager getRoundManager() { return roundManager; }
        public String getName() { return name; }
        public int getCurrentTick() { return currentTick; }
        public int getDurationTicks() { return durationTicks; }
        public boolean isSkippable() { return skippable; }
        public boolean isFinished() { return finished; }
    }

    private final LiarsBarPlugin plugin;
    private final List<Timeline> activeTimelines = new ArrayList<>();
    private final Map<UUID, Entity> globalCameraLocks = new ConcurrentHashMap<>();

    public CinematicEngine(LiarsBarPlugin plugin) {
        this.plugin = plugin;
    }

    public Timeline createTimeline(String name, RoundManager rm, int durationTicks, boolean skippable, Runnable onComplete) {
        return new Timeline(name, rm, durationTicks, skippable, onComplete);
    }

    public void start(Timeline timeline) {
        if (timeline != null) activeTimelines.add(timeline);
    }

    public boolean isDegradedTps() {
        try {
            double[] tps = Bukkit.getTPS();
            return tps != null && tps.length > 0 && tps[0] < 18.0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public void tickAll() {
        if (activeTimelines.isEmpty()) return;
        List<Timeline> snapshot = new ArrayList<>(activeTimelines);
        for (Timeline tl : snapshot) {
            if (!activeTimelines.contains(tl)) continue;
            if (tl.tick()) activeTimelines.remove(tl);
        }
    }

    public boolean isCameraLocked(UUID playerId) { return globalCameraLocks.containsKey(playerId); }
    public Entity getCameraRig(UUID playerId) { return globalCameraLocks.get(playerId); }

    public void releaseCameraLock(Player player) {
        if (player == null) return;
        if (globalCameraLocks.remove(player.getUniqueId()) != null) {
            if (player.getGameMode() == GameMode.SPECTATOR) player.setSpectatorTarget(null);
        }
    }

    public void cancelArenaTimelines(RoundManager rm) {
        List<Timeline> toCancel = new ArrayList<>();
        for (Timeline tl : new ArrayList<>(activeTimelines)) {
            if (tl.getRoundManager() == rm) toCancel.add(tl);
        }
        activeTimelines.removeAll(toCancel);
        for (Timeline tl : toCancel) tl.cancel();
    }

    public void shutdownAll() {
        List<Timeline> copy = new ArrayList<>(activeTimelines);
        activeTimelines.clear();
        for (Timeline tl : copy) tl.cancel();
        globalCameraLocks.clear();
    }

    public static Location lerpLocation(Location a, Location b, double rawT, Easing easing) {
        double t = easing.apply(rawT);
        double x = a.getX() + (b.getX() - a.getX()) * t;
        double y = a.getY() + (b.getY() - a.getY()) * t;
        double z = a.getZ() + (b.getZ() - a.getZ()) * t;
        float yaw = a.getYaw() + ((((b.getYaw() - a.getYaw() + 540.0f) % 360.0f) - 180.0f) * (float) t);
        float pitch = a.getPitch() + (b.getPitch() - a.getPitch()) * (float) t;
        return new Location(a.getWorld(), x, y, z, yaw, pitch);
    }
}
