package id.liarsbar.cinematic;

import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.CardType;
import id.liarsbar.game.RoundManager;
import net.kyori.adventure.text.minimessage.MiniMessage;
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

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Sinematik Call a Liar (Buka Kartu):
 * - Gelombang kejut merah & ketegangan suara gong/sub-bass.
 * - Kartu yang dituduh melayang naik ke ketinggian mata di tengah meja dan berputar perlahan 360 derajat
 *   agar seluruh 20-32 pemain di meja besar dapat melihat dengan jelas.
 * - Setiap 0.7 detik (14 tick), kartu melakukan Flip 180 derajat satu per satu:
 *   Jujur/Joker -> kilau hijau/emas + scale bounce.
 *   Bohong -> aura merah menyala + getaran cepat + teks melayang "BOHONG!".
 */
public class CardRevealCinematic implements CinematicDirector.CinematicSequence {

    private static class RevealCardSlot {
        final CardType cardType;
        final boolean isHonest;
        final Location hoverLocation;
        ItemDisplay display;
        TextDisplay statusLabel;
        boolean flipStarted = false;
        boolean textureSwapped = false;
        boolean revealed = false;

        RevealCardSlot(CardType cardType, boolean isHonest, Location hoverLocation) {
            this.cardType = cardType;
            this.isHonest = isHonest;
            this.hoverLocation = hoverLocation;
        }
    }

    private static final int RISE_TICKS = 16;
    private static final int FLIP_DURATION_TICKS = 10;
    private static final int HOLD_AFTER_ALL_TICKS = 28;

    private final LiarsBarPlugin plugin;
    private final RoundManager roundManager;
    private final Location tableCenter;
    private final List<CardType> cardsToReveal;
    private final CardType targetCard;
    private final int flipIntervalTicks;
    private final Runnable onComplete;
    private final MiniMessage mm = MiniMessage.miniMessage();

    private final List<RevealCardSlot> slots = new ArrayList<>();
    private final List<Entity> spawnedEntities = new ArrayList<>();
    private int tickAge = 0;
    private int totalDurationTicks = 60;
    private boolean initialized = false;

    public CardRevealCinematic(
            LiarsBarPlugin plugin,
            RoundManager roundManager,
            Location tableCenter,
            List<CardType> cardsToReveal,
            CardType targetCard,
            Runnable onComplete
    ) {
        this.plugin = plugin;
        this.roundManager = roundManager;
        this.tableCenter = tableCenter.clone();
        this.cardsToReveal = new ArrayList<>(cardsToReveal);
        this.targetCard = targetCard;
        this.flipIntervalTicks = plugin.getConfigManager().getRevealFlipIntervalTicks();
        this.onComplete = onComplete;
    }

    private void initialize() {
        initialized = true;
        World world = tableCenter.getWorld();
        if (world == null) return;

        Collection<Player> viewers = getViewers(world);
        plugin.getSoundFX().playCallLiarDramatic(viewers, tableCenter);

        boolean highScale = viewers.size() > plugin.getConfigManager().getHighPlayerOptimizationThreshold();
        plugin.getParticleFX().spawnCallLiarShockwaveRing(tableCenter, 1.4, highScale);

        int count = cardsToReveal.size();
        double spacing = 0.78;
        double startOffset = -((count - 1) * spacing) * 0.5;

        for (int i = 0; i < count; i++) {
            CardType type = cardsToReveal.get(i);
            boolean honest = type.matchesTarget(targetCard);
            Location spawnLoc = tableCenter.clone().add(startOffset + (i * spacing), 0.15, 0);
            Location hoverLoc = tableCenter.clone().add(startOffset + (i * spacing), 1.42, 0);

            ItemDisplay cardDisp = world.spawn(spawnLoc, ItemDisplay.class, d -> {
                d.setItemStack(CardType.createCardBackItem());
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(3);
                d.setInterpolationDuration(3);
                d.setViewRange(1.0f);
                d.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf(),
                        new Vector3f(0.85f, 0.85f, 0.85f),
                        new Quaternionf()
                ));
            });
            EntityCleanupUtil.markTemporary(plugin, cardDisp);
            spawnedEntities.add(cardDisp);

            RevealCardSlot slot = new RevealCardSlot(type, honest, hoverLoc);
            slot.display = cardDisp;
            slots.add(slot);
        }

        this.totalDurationTicks = RISE_TICKS + (count * flipIntervalTicks) + FLIP_DURATION_TICKS + HOLD_AFTER_ALL_TICKS;
    }

    @Override
    public boolean tick() {
        if (!initialized) {
            initialize();
        }
        tickAge++;
        World world = tableCenter.getWorld();
        if (world == null) {
            cleanup();
            return true;
        }
        Collection<Player> viewers = getViewers(world);

        // Gelombang cincin kedua saat kartu naik
        if (tickAge == 6) {
            boolean highScale = viewers.size() > plugin.getConfigManager().getHighPlayerOptimizationThreshold();
            plugin.getParticleFX().spawnCallLiarShockwaveRing(tableCenter, 2.5, highScale);
        }

        // Fase 1: Kartu melayang naik ke tengah meja pada ketinggian mata
        if (tickAge <= RISE_TICKS) {
            double progress = tickAge / (double) RISE_TICKS;
            double eased = 1.0 - Math.pow(1.0 - progress, 3);
            for (RevealCardSlot slot : slots) {
                if (slot.display == null || slot.display.isDead()) continue;
                Location target = slot.hoverLocation.clone();
                target.setY(tableCenter.getY() + 0.15 + (1.27 * eased));
                slot.display.teleport(target);
            }
        }

        // Rotasi orbit perlahan agar 20-32 pemain di sekeliling meja bundar/oval bisa melihat muka kartu
        float slowPanoramaYaw = (float) (tickAge * 0.055);

        // Fase 2: Flip 180 derajat satu per satu setiap 0.7 detik (flipIntervalTicks)
        for (int i = 0; i < slots.size(); i++) {
            RevealCardSlot slot = slots.get(i);
            if (slot.display == null || slot.display.isDead()) continue;

            int flipStartTick = RISE_TICKS + (i * flipIntervalTicks);
            int localFlipTick = tickAge - flipStartTick;

            if (localFlipTick == 0 && !slot.flipStarted) {
                slot.flipStarted = true;
                plugin.getSoundFX().playCardFlipStart(viewers, slot.hoverLocation);
            }

            if (localFlipTick >= 0 && localFlipTick <= FLIP_DURATION_TICKS) {
                float flipRatio = localFlipTick / (float) FLIP_DURATION_TICKS;
                float flipAngle = (float) (flipRatio * Math.PI);

                // Tepat saat kartu tegak lurus 90 derajat, ganti punggung kartu menjadi muka kartu asli
                if (flipRatio >= 0.5f && !slot.textureSwapped) {
                    slot.textureSwapped = true;
                    slot.display.setItemStack(slot.cardType.createDisplayItem());
                }

                float bounceScale = slot.textureSwapped ? 1.18f : 0.88f;
                slot.display.setInterpolationDelay(0);
                slot.display.setInterpolationDuration(2);
                slot.display.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf().rotateY(slowPanoramaYaw + flipAngle),
                        new Vector3f(bounceScale, bounceScale, bounceScale),
                        new Quaternionf()
                ));

                if (localFlipTick == FLIP_DURATION_TICKS && !slot.revealed) {
                    slot.revealed = true;
                    triggerCardOutcomeFX(world, viewers, slot);
                }
            } else if (slot.revealed) {
                // Setelah terbuka: kartu jujur berputar tenang, kartu bohong bergetar cepat
                float jitterX = 0f;
                float jitterY = 0f;
                if (!slot.isHonest && localFlipTick < FLIP_DURATION_TICKS + 18) {
                    jitterX = ((tickAge & 1) == 0 ? 0.045f : -0.045f);
                    jitterY = ((tickAge % 3 == 0) ? 0.03f : -0.02f);
                }
                slot.display.setInterpolationDelay(0);
                slot.display.setInterpolationDuration(2);
                slot.display.setTransformation(new Transformation(
                        new Vector3f(jitterX, jitterY, 0f),
                        new Quaternionf().rotateY(slowPanoramaYaw + (float) Math.PI),
                        new Vector3f(0.98f, 0.98f, 0.98f),
                        new Quaternionf()
                ));
            } else if (tickAge > RISE_TICKS) {
                // Kartu yang masih menunggu giliran flip tetap menghadap panorama perlahan
                slot.display.setInterpolationDelay(0);
                slot.display.setInterpolationDuration(2);
                slot.display.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf().rotateY(slowPanoramaYaw),
                        new Vector3f(0.85f, 0.85f, 0.85f),
                        new Quaternionf()
                ));
            }
        }

        if (tickAge >= totalDurationTicks) {
            cleanup();
            if (onComplete != null) {
                onComplete.run();
            }
            return true;
        }
        return false;
    }

    private void triggerCardOutcomeFX(World world, Collection<Player> viewers, RevealCardSlot slot) {
        slot.display.setGlowing(true);
        if (slot.isHonest) {
            Color glow = slot.cardType == CardType.JOKER
                    ? Color.fromRGB(0, 235, 255)
                    : Color.fromRGB(80, 255, 110);
            slot.display.setGlowColorOverride(glow);
            plugin.getSoundFX().playCardRevealHonest(viewers, slot.hoverLocation);
            plugin.getParticleFX().spawnCardRevealHonest(slot.hoverLocation);

            slot.statusLabel = world.spawn(slot.hoverLocation.clone().add(0, 0.58, 0), TextDisplay.class, td -> {
                td.setBillboard(Display.Billboard.CENTER);
                td.setBrightness(new Display.Brightness(15, 15));
                td.setSeeThrough(true);
                td.setBackgroundColor(Color.fromARGB(160, 10, 45, 15));
                td.text(mm.deserialize("<green><bold>✔ " + slot.cardType.getDisplayName() + "</bold></green>"));
            });
        } else {
            slot.display.setGlowColorOverride(Color.fromRGB(255, 25, 25));
            plugin.getSoundFX().playCardRevealLie(viewers, slot.hoverLocation);
            plugin.getParticleFX().spawnCardRevealLie(slot.hoverLocation);

            slot.statusLabel = world.spawn(slot.hoverLocation.clone().add(0, 0.58, 0), TextDisplay.class, td -> {
                td.setBillboard(Display.Billboard.CENTER);
                td.setBrightness(new Display.Brightness(15, 15));
                td.setSeeThrough(true);
                td.setBackgroundColor(Color.fromARGB(185, 75, 0, 0));
                td.text(mm.deserialize("<red><bold>✘ BOHONG! (" + slot.cardType.getDisplayName() + ")</bold></red>"));
            });
        }
        if (slot.statusLabel != null) {
            EntityCleanupUtil.markTemporary(plugin, slot.statusLabel);
            spawnedEntities.add(slot.statusLabel);
        }
    }

    private Collection<Player> getViewers(World world) {
        return roundManager != null ? roundManager.getOnlineParticipants() : world.getPlayers();
    }

    @Override
    public void cleanup() {
        for (Entity entity : spawnedEntities) {
            if (entity != null && !entity.isDead()) {
                entity.remove();
            }
        }
        spawnedEntities.clear();
        slots.clear();
    }

    @Override
    public RoundManager getRoundManager() {
        return roundManager;
    }
}
