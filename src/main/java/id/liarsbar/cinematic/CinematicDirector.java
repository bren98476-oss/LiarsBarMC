package id.liarsbar.cinematic;

import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.CardType;
import id.liarsbar.game.PlayerState;
import id.liarsbar.game.RoundManager;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;

public class CinematicDirector {

    public interface CinematicSequence {
        boolean tick();
        void cleanup();
        RoundManager getRoundManager();
    }

    private final LiarsBarPlugin plugin;
    private final CinematicEngine engine;
    private final List<CinematicSequence> activeSequences = new ArrayList<>();
    private final Map<UUID, Entity> activePovCameraPlayers = new ConcurrentHashMap<>();

    public CinematicDirector(LiarsBarPlugin plugin) {
        this.plugin = plugin;
        this.engine = new CinematicEngine(plugin);
    }

    public CinematicEngine getEngine() { return engine; }

    public void tickAll(long globalTick) {
        engine.tickAll();
        if (activeSequences.isEmpty()) return;
        List<CinematicSequence> snapshot = new ArrayList<>(activeSequences);
        for (CinematicSequence seq : snapshot) {
            if (!activeSequences.contains(seq)) continue;
            try {
                if (seq.tick()) activeSequences.remove(seq);
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Error sequence sinematik (" + seq.getClass().getSimpleName() + ")", ex);
                activeSequences.remove(seq);
                try { seq.cleanup(); } catch (Exception ignored) {}
            }
        }
    }

    public void markPlayerInPovCamera(UUID playerId, Entity cameraRig) { activePovCameraPlayers.put(playerId, cameraRig); }
    public void unmarkPlayerFromPovCamera(UUID playerId) { activePovCameraPlayers.remove(playerId); }

    public boolean isPlayerLockedInPovCamera(UUID playerId) {
        return activePovCameraPlayers.containsKey(playerId) || engine.isCameraLocked(playerId);
    }

    public Entity getPlayerCameraRig(UUID playerId) {
        Entity rig = activePovCameraPlayers.get(playerId);
        return rig != null ? rig : engine.getCameraRig(playerId);
    }

    public void releasePlayerFromPovIfActive(Player player) {
        if (player == null) return;
        engine.releaseCameraLock(player);
        if (activePovCameraPlayers.remove(player.getUniqueId()) != null) {
            if (player.getGameMode() == GameMode.SPECTATOR) player.setSpectatorTarget(null);
        }
    }

    /**
     * Fase 3.4 — Intro pemain berjalan dari Cafe/Arcade/Toko/Lobi melewati lorong masuk ke kursi meja.
     */
    public void playStartWalkIntro(RoundManager rm, Runnable onComplete) {
        StartWalkIntroCinematic.play(plugin, engine, rm, onComplete);
    }

    public void playIntroCinematic(RoundManager rm, CardType firstTarget, Runnable onComplete) {
        if (plugin.getConfigManager().isSkipAllCinematics()) {
            if (onComplete != null) onComplete.run();
            return;
        }
        Location center = rm.getArena().getTableCenter();
        if (center == null || center.getWorld() == null) {
            if (onComplete != null) onComplete.run();
            return;
        }
        World world = center.getWorld();

        CinematicEngine.Timeline tl = engine.createTimeline("intro", rm, 52, true, onComplete);
        final ItemDisplay[] giantHolder = new ItemDisplay[1];

        tl.at(1, () -> {
            List<Player> viewers = rm.getOnlineParticipants();
            plugin.getSoundFX().playBarIntroAmbience(viewers, center);
            Title welcome = Title.title(
                    plugin.getMessageManager().getRaw("game.intro-title"),
                    plugin.getMessageManager().getRaw("game.intro-subtitle", "count", String.valueOf(rm.getTotalInitialPlayers())),
                    Title.Times.times(Duration.ofMillis(350), Duration.ofMillis(1700), Duration.ofMillis(350))
            );
            for (Player p : viewers) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 32, 0, false, false, false));
                p.showTitle(welcome);
            }
        });

        tl.at(12, () -> {
            ItemDisplay card = tl.track(world.spawn(center.clone().add(0, 1.55, 0), ItemDisplay.class, d -> {
                d.setItemStack(firstTarget.createDisplayItem());
                d.setBrightness(new Display.Brightness(15, 15));
                d.setGlowing(true);
                d.setGlowColorOverride(Color.fromRGB(255, 200, 60));
                d.setInterpolationDuration(3);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.2f, 0.2f, 0.2f), new Quaternionf()));
            }));
            giantHolder[0] = card;
            plugin.getSoundFX().playCardRevealHonest(rm.getOnlineParticipants(), center.clone().add(0, 1.55, 0));
        });

        tl.onTick(t -> {
            ItemDisplay card = giantHolder[0];
            if (card != null && !card.isDead() && t > 12) {
                float grow = Math.min(1.85f, 0.2f + ((t - 12) * 0.12f));
                float rotY = (t - 12) * 0.18f;
                tl.applyInterpolatedTransform(
                        card,
                        new Vector3f(0f, (float) (Math.sin(t * 0.15) * 0.08), 0f),
                        new Quaternionf().rotateY(rotY),
                        new Vector3f(grow, grow, grow),
                        2
                );
            }
        });

        engine.start(tl);
    }

    public void playDealCardsAnimation(RoundManager rm, PlayerState dealerState, List<PlayerState> aliveStates, Runnable onComplete) {
        Location center = rm.getArena().getTableCenter();
        if (center == null || center.getWorld() == null || aliveStates.isEmpty() || plugin.getConfigManager().isSkipAllCinematics()) {
            if (onComplete != null) onComplete.run();
            return;
        }
        Location dealerOrigin = (dealerState != null && dealerState.getSeatPosition() != null)
                ? dealerState.getSeatPosition().privateCardBaseLocation().clone().add(0, 0.18, 0)
                : center.clone().add(0, 0.35, 0);

        int batchSize = plugin.getConfigManager().getDealBatchSize();
        String arenaName = rm.getArena().getName();

        activeSequences.add(new CinematicSequence() {
            private record DealingCard(ItemDisplay entity, Location target, int spawnTick) {}
            private final List<DealingCard> cards = new ArrayList<>();
            private int nextSeatIndex = 0;
            private int tick = 0;
            private static final int SLIDE_TICKS = 10;

            @Override
            public boolean tick() {
                tick++;
                World world = center.getWorld();
                if (world == null) { cleanup(); return true; }

                if (nextSeatIndex < aliveStates.size() && (tick == 1 || tick % 2 == 1)) {
                    int launched = 0;
                    List<Player> viewers = rm.getOnlineParticipants();
                    while (nextSeatIndex < aliveStates.size() && launched < batchSize) {
                        PlayerState st = aliveStates.get(nextSeatIndex++);
                        if (st.getSeatPosition() == null) continue;

                        Location dest = st.getSeatPosition().privateCardBaseLocation().clone().add(0, 0.05, 0);
                        ItemDisplay disp = world.spawn(dealerOrigin, ItemDisplay.class, d -> {
                            d.setItemStack(CardType.createCardBackItem());
                            d.setBrightness(new Display.Brightness(15, 15));
                            d.setTeleportDuration(SLIDE_TICKS);
                            d.setInterpolationDuration(SLIDE_TICKS);
                            d.setViewRange(0.75f);
                            d.setTransformation(new Transformation(
                                    new Vector3f(), new Quaternionf().rotateX((float) (-Math.PI / 2.0)),
                                    new Vector3f(0.42f, 0.42f, 0.42f), new Quaternionf()
                            ));
                        });
                        EntityCleanupUtil.markTemporary(plugin, disp, arenaName);
                        cards.add(new DealingCard(disp, dest, tick));
                        launched++;
                    }
                    plugin.getSoundFX().playCardDeal(viewers, dealerOrigin, (nextSeatIndex % 5) * 0.08f);
                }

                boolean anyFlying = false;
                Iterator<DealingCard> it = cards.iterator();
                while (it.hasNext()) {
                    DealingCard dc = it.next();
                    int age = tick - dc.spawnTick();
                    if (age == 1 && dc.entity() != null && !dc.entity().isDead()) {
                        dc.entity().teleport(dc.target());
                    }
                    if (age >= SLIDE_TICKS + 1) {
                        EntityCleanupUtil.safeRemove(dc.entity());
                        it.remove();
                    } else {
                        anyFlying = true;
                    }
                }

                if (nextSeatIndex >= aliveStates.size() && !anyFlying) {
                    cleanup();
                    if (onComplete != null) onComplete.run();
                    return true;
                }
                return false;
            }

            @Override
            public void cleanup() {
                for (DealingCard dc : cards) EntityCleanupUtil.safeRemove(dc.entity());
                cards.clear();
            }

            @Override
            public RoundManager getRoundManager() { return rm; }
        });
    }

    public void playCardThrow(RoundManager rm, Location handLoc, int cardCount, Runnable onComplete) {
        Location center = rm.getArena().getTableCenter();
        if (center == null || plugin.getConfigManager().isSkipAllCinematics()) {
            if (onComplete != null) onComplete.run();
            return;
        }
        activeSequences.add(new CardThrowAnimator(plugin, rm, handLoc, center, cardCount, onComplete));
    }

    public void playCardRevealCinematic(RoundManager rm, List<CardType> cards, CardType target, Runnable onComplete) {
        Location center = rm.getArena().getTableCenter();
        if (center == null || plugin.getConfigManager().isSkipAllCinematics()) {
            if (onComplete != null) onComplete.run();
            return;
        }
        activeSequences.add(new CardRevealCinematic(plugin, rm, center, cards, target, onComplete));
    }

    public void playRoulettePrepare(RoundManager rm, PlayerState targetState, int bulletsToLoad, Consumer<ItemDisplay> onReadyToTrigger) {
        if (plugin.getConfigManager().isSkipAllCinematics()) {
            if (onReadyToTrigger != null) onReadyToTrigger.accept(null);
            return;
        }
        RouletteCinematic.playPrepareTimeline(plugin, engine, rm, targetState, rm.getArena().getTableCenter(), bulletsToLoad, onReadyToTrigger);
    }

    public void playRouletteFireOutcome(RoundManager rm, PlayerState targetState, ItemDisplay heldGun, boolean willExplode, Runnable onComplete) {
        if (plugin.getConfigManager().isSkipAllCinematics()) {
            EntityCleanupUtil.safeRemove(heldGun);
            if (onComplete != null) onComplete.run();
            return;
        }
        if (willExplode) {
            EntityCleanupUtil.safeRemove(heldGun);
            EliminationCinematics.play(plugin, engine, rm, targetState, rm.getArena().getTableCenter(), null, onComplete);
        } else {
            RouletteCinematic.playFireOutcomeTimeline(plugin, engine, rm, targetState, rm.getArena().getTableCenter(), heldGun, false, onComplete);
        }
    }

    public void playWinnerCinematic(RoundManager rm, PlayerState winnerState, Runnable onComplete) {
        Location center = rm.getArena().getTableCenter();
        if (center == null || plugin.getConfigManager().isSkipAllCinematics()) {
            if (onComplete != null) onComplete.run();
            return;
        }
        WinnerCinematic.play(plugin, engine, rm, winnerState, center, null, onComplete);
    }

    /**
     * Mendukung preview seluruh sinematik v2.0.0 & 10 variasi Fase 4 lewat /lb testfx <nama>.
     */
    public boolean runStandaloneTestFX(Player admin, String fxType) {
        Vector flatDir = admin.getLocation().getDirection().setY(0);
        if (flatDir.lengthSquared() < 1.0E-4) flatDir = new Vector(0, 0, 1);
        else flatDir.normalize();

        Location previewCenter = admin.getLocation().add(flatDir.multiply(2.6));
        previewCenter.setY(admin.getLocation().getY() + 0.2);

        String key = fxType.toLowerCase();
        if ("reveal".equals(key)) {
            activeSequences.add(new CardRevealCinematic(
                    plugin, null, previewCenter, List.of(CardType.KING, CardType.JOKER, CardType.QUEEN), CardType.KING, null
            ));
            return true;
        }
        if ("roulette".equals(key)) {
            Location headLoc = previewCenter.clone().add(0, 1.35, 0);
            headLoc.setYaw(admin.getLocation().getYaw() + 180f);
            RouletteCinematic.playPrepareTimeline(plugin, engine, null, null, headLoc, 1, gun ->
                    RouletteCinematic.playFireOutcomeTimeline(plugin, engine, null, null, headLoc, gun, true, null));
            return true;
        }
        if ("win".equals(key)) {
            WinnerCinematic.play(plugin, engine, null, null, previewCenter, null, null);
            return true;
        }

        EliminationCinematics.Variation elimVar = EliminationCinematics.Variation.fromString(fxType);
        if (elimVar != null) {
            Location headLoc = previewCenter.clone().add(0, 1.35, 0);
            headLoc.setYaw(admin.getLocation().getYaw() + 180f);
            EliminationCinematics.play(plugin, engine, null, null, headLoc, elimVar, null);
            return true;
        }

        WinnerCinematic.Variation winVar = WinnerCinematic.Variation.fromString(fxType);
        if (winVar != null) {
            WinnerCinematic.play(plugin, engine, null, null, previewCenter, winVar, null);
            return true;
        }
        return false;
    }

    public void cancelArenaCinematics(RoundManager rm) {
        engine.cancelArenaTimelines(rm);
        if (activeSequences.isEmpty()) return;
        List<CinematicSequence> toCancel = new ArrayList<>();
        for (CinematicSequence seq : new ArrayList<>(activeSequences)) {
            if (seq.getRoundManager() == rm) toCancel.add(seq);
        }
        activeSequences.removeAll(toCancel);
        for (CinematicSequence seq : toCancel) {
            try { seq.cleanup(); } catch (Exception ignored) {}
        }
    }

    public void shutdownAll() {
        engine.shutdownAll();
        List<CinematicSequence> copy = new ArrayList<>(activeSequences);
        activeSequences.clear();
        for (CinematicSequence seq : copy) {
            try { seq.cleanup(); } catch (Exception ignored) {}
        }
        activePovCameraPlayers.clear();
    }
}
