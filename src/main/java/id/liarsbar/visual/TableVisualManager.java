package id.liarsbar.visual;

import id.liarsbar.arena.ArenaData;
import id.liarsbar.arena.TableSeatLayout.SeatPosition;
import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.CardType;
import id.liarsbar.game.PlayerState;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Pengelola visual 3D meja v2.1.0:
 * - Revolver per kursi di atas meja (dapat disembunyikan saat diangkat ke tangan pemain).
 * - Display kartu pribadi (hanya terlihat pemilik via VisibilityService) & kartu tertutup bagi lawan.
 * - Bubble chat TextDisplay di atas kepala pemain hidup (ter-escape, durasi singkat, khusus penonton arena).
 * - Kertas Tally 3D, Gelas Bar, Lampu Gantung, Spotlight, dan Corpse Marker (Mannequin 1.21.9+ / ArmorStand fallback 1.20.1).
 */
public class TableVisualManager {

    private record ChatBubbleEntry(TextDisplay display, long expireTick) {}

    private final LiarsBarPlugin plugin;
    private final ArenaData arena;
    private final Random random = new Random();
    private final MiniMessage mm = MiniMessage.miniMessage();

    private final Map<UUID, ItemDisplay> tallyDisplays = new HashMap<>();
    private final Map<UUID, ItemDisplay> seatRevolvers = new HashMap<>();
    private final Map<UUID, List<ItemDisplay>> privateHandDisplays = new HashMap<>();
    private final Map<UUID, ItemDisplay> closedHandFanDisplays = new HashMap<>();
    private final Map<UUID, ChatBubbleEntry> activeChatBubbles = new HashMap<>();
    private final List<Entity> staticTableProps = new ArrayList<>();
    private final List<ItemDisplay> centerCardPile = new ArrayList<>();
    private final List<Entity> corpseEntities = new ArrayList<>();

    private BlockDisplay turnSpotlightFixture;
    private BlockDisplay turnSpotlightBeam;
    private Interaction centerPileInteraction;

    public TableVisualManager(LiarsBarPlugin plugin, ArenaData arena) {
        this.plugin = plugin;
        this.arena = arena;
    }

    public void spawnInitialTableProps(Collection<PlayerState> playerStates) {
        cleanupAll();
        Location center = arena.getTableCenter();
        if (center == null || center.getWorld() == null) return;
        World world = center.getWorld();
        String arenaName = arena.getName();

        // 1. Lampu gantung tengah
        ItemDisplay lampDisplay = world.spawn(center.clone().add(0, 3.1, 0), ItemDisplay.class, display -> {
            display.setItemStack(CardType.createTableLampProp());
            display.setBrightness(new Display.Brightness(15, 15));
            display.setViewRange(0.8f);
            display.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f), new Quaternionf(), new Vector3f(1.25f, 1.25f, 1.25f), new Quaternionf()
            ));
        });
        EntityCleanupUtil.markTemporary(plugin, lampDisplay, arenaName);
        staticTableProps.add(lampDisplay);

        // 2. Interaction hitbox tengah meja
        centerPileInteraction = world.spawn(center, Interaction.class, inter -> {
            inter.setInteractionWidth(0.95f);
            inter.setInteractionHeight(0.35f);
            inter.setResponsive(true);
        });
        EntityCleanupUtil.markTemporary(plugin, centerPileInteraction, arenaName);
        staticTableProps.add(centerPileInteraction);

        boolean highScale = playerStates.size() > plugin.getConfigManager().getHighPlayerOptimizationThreshold();
        float propViewRange = highScale ? 0.45f : 0.65f;

        // 3. Per kursi: Tally, Gelas (jika <=24 pemain untuk hemat entity), dan Revolver di atas meja
        for (PlayerState state : playerStates) {
            SeatPosition seat = state.getSeatPosition();
            if (seat == null) continue;

            ItemDisplay tally = world.spawn(seat.tallyDisplayLocation(), ItemDisplay.class, display -> {
                display.setItemStack(CardType.createTallySurfaceItem(0));
                display.setBrightness(new Display.Brightness(15, 15));
                display.setViewRange(propViewRange);
                display.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf().rotateX((float) (-Math.PI / 2.0)),
                        new Vector3f(0.42f, 0.42f, 0.42f),
                        new Quaternionf()
                ));
            });
            EntityCleanupUtil.markTemporary(plugin, tally, arenaName);
            tallyDisplays.put(state.getPlayerId(), tally);

            // Revolver 3D di atas meja per kursi (Fase 2.1)
            ItemDisplay revolver = world.spawn(seat.revolverRestLocation(), ItemDisplay.class, display -> {
                display.setItemStack(CardType.createRevolverItem(false));
                display.setBrightness(new Display.Brightness(15, 15));
                display.setViewRange(propViewRange);
                display.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf().rotateZ((float) (Math.PI / 2.0)),
                        new Vector3f(0.48f, 0.48f, 0.48f),
                        new Quaternionf()
                ));
            });
            EntityCleanupUtil.markTemporary(plugin, revolver, arenaName);
            seatRevolvers.put(state.getPlayerId(), revolver);

            if (!highScale) {
                ItemDisplay glass = world.spawn(seat.glassPropLocation(), ItemDisplay.class, display -> {
                    display.setItemStack(CardType.createTableGlassProp());
                    display.setBrightness(new Display.Brightness(14, 14));
                    display.setViewRange(propViewRange);
                    display.setTransformation(new Transformation(
                            new Vector3f(0f, 0f, 0f),
                            new Quaternionf().rotateY((float) (random.nextFloat() * Math.PI * 2.0)),
                            new Vector3f(0.36f, 0.36f, 0.36f),
                            new Quaternionf()
                    ));
                });
                EntityCleanupUtil.markTemporary(plugin, glass, arenaName);
                staticTableProps.add(glass);
            }
        }

        // 4. Spotlight giliran aktif
        turnSpotlightFixture = world.spawn(center.clone().add(0, 3.15, 0), BlockDisplay.class, bd -> {
            bd.setBlock(Material.OCHRE_FROGLIGHT.createBlockData());
            bd.setBrightness(new Display.Brightness(15, 15));
            bd.setTeleportDuration(6);
            bd.setInterpolationDuration(6);
            bd.setGlowColorOverride(Color.fromRGB(255, 200, 60));
            bd.setGlowing(true);
            bd.setViewRange(0.9f);
            bd.setTransformation(new Transformation(
                    new Vector3f(-0.18f, 0f, -0.18f), new Quaternionf(), new Vector3f(0.36f, 0.16f, 0.36f), new Quaternionf()
            ));
        });
        EntityCleanupUtil.markTemporary(plugin, turnSpotlightFixture, arenaName);

        turnSpotlightBeam = world.spawn(center.clone().add(0, 1.85, 0), BlockDisplay.class, bd -> {
            bd.setBlock(Material.YELLOW_STAINED_GLASS.createBlockData());
            bd.setBrightness(new Display.Brightness(15, 15));
            bd.setTeleportDuration(6);
            bd.setInterpolationDuration(6);
            bd.setViewRange(0.9f);
            bd.setTransformation(new Transformation(
                    new Vector3f(-0.08f, 0f, -0.08f), new Quaternionf(), new Vector3f(0.16f, 1.25f, 0.16f), new Quaternionf()
            ));
        });
        EntityCleanupUtil.markTemporary(plugin, turnSpotlightBeam, arenaName);
    }

    /**
     * Menyembunyikan atau memunculkan kembali revolver statis di meja kursi saat sinematik penembakan berjalan.
     */
    public void setSeatRevolverVisible(UUID playerId, boolean visible) {
        ItemDisplay rev = seatRevolvers.get(playerId);
        if (rev == null || rev.isDead()) return;
        rev.setItemStack(visible ? CardType.createRevolverItem(false) : new ItemStack(Material.AIR));
    }

    public Location getSeatRevolverLocation(UUID playerId) {
        ItemDisplay rev = seatRevolvers.get(playerId);
        return (rev != null && !rev.isDead()) ? rev.getLocation() : null;
    }

    /**
     * Fase 1.1 & 2.3 — Memperbarui tampilan kartu di tepi meja:
     * - Kartu tertutup (card_back) terlihat oleh semua lawan.
     * - Display wajah kartu pribadi hanya dikirim ke pemiliknya lewat VisibilityService (jika config aktif & batas entitas aman).
     */
    public void updatePlayerTableCards(PlayerState state, Collection<Player> arenaViewers) {
        UUID pid = state.getPlayerId();
        clearPlayerTableCards(pid);
        if (!state.isAlive() || state.getHand().isEmpty() || state.getSeatPosition() == null) return;

        SeatPosition seat = state.getSeatPosition();
        Location base = seat.privateCardBaseLocation();
        World world = base.getWorld();
        if (world == null) return;
        String arenaName = arena.getName();

        // 1. Kartu tertutup bagi pemain lain (1 ItemDisplay card_back di depan kursi)
        ItemDisplay closedFan = world.spawn(base.clone().add(0, -0.14, 0), ItemDisplay.class, d -> {
            d.setItemStack(CardType.createCardBackItem());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(0.55f);
            d.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new Quaternionf().rotateX((float) (-Math.PI / 2.0)),
                    new Vector3f(0.38f, 0.38f, 0.38f),
                    new Quaternionf()
            ));
        });
        EntityCleanupUtil.markTemporary(plugin, closedFan, arenaName);
        closedHandFanDisplays.put(pid, closedFan);

        // 2. Display kartu pribadi khusus pemilik (hanya untuk meja <= 16 atau masih di bawah batas entitas arena)
        Player owner = Bukkit.getPlayer(pid);
        if (owner == null || !owner.isOnline() || !plugin.getConfigManager().isPrivateTableCardsEnabled()) return;
        if (EntityCleanupUtil.countArenaTempEntities(plugin, world, arenaName) >= plugin.getConfigManager().getMaxEntitiesPerArena()) {
            return;
        }

        // Sembunyikan kipas tertutup dari pemilik agar ia melihat kipas kartu pribadinya dengan jelas
        plugin.getVisibilityService().hideFromViewer(closedFan, owner);

        List<CardType> hand = state.getHand();
        int count = hand.size();
        List<ItemDisplay> ownCards = new ArrayList<>(count);
        double rad = Math.toRadians(seat.yawToCenter());
        double rightX = Math.cos(rad);
        double rightZ = Math.sin(rad);

        for (int i = 0; i < count; i++) {
            double offset = (i - (count - 1) * 0.5) * 0.14;
            boolean selected = state.getSelectedIndices().contains(i);
            Location cardLoc = base.clone().add(rightX * offset, selected ? 0.06 : 0.0, rightZ * offset);
            CardType card = hand.get(i);

            ItemDisplay priv = world.spawn(cardLoc, ItemDisplay.class, d -> {
                d.setItemStack(card.createDisplayItem());
                d.setBrightness(new Display.Brightness(15, 15));
                d.setViewRange(0.35f);
                d.setGlowing(selected);
                if (selected) d.setGlowColorOverride(Color.fromRGB(90, 255, 120));
                d.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf(),
                        new Vector3f(0.26f, 0.26f, 0.26f),
                        new Quaternionf()
                ));
            });
            EntityCleanupUtil.markTemporary(plugin, priv, arenaName);
            plugin.getVisibilityService().setVisibleOnlyToOwner(priv, owner);
            ownCards.add(priv);
        }
        privateHandDisplays.put(pid, ownCards);
    }

    public void clearPlayerTableCards(UUID playerId) {
        List<ItemDisplay> own = privateHandDisplays.remove(playerId);
        if (own != null) EntityCleanupUtil.safeRemoveAll(own);
        ItemDisplay closed = closedHandFanDisplays.remove(playerId);
        if (closed != null) EntityCleanupUtil.safeRemove(closed);
    }

    /**
     * Fase 1.2 — Memunculkan Bubble Chat TextDisplay ter-escape di atas kepala pemain hidup
     * (hanya terlihat oleh peserta/penonton arena).
     */
    public void showChatBubble(Player speaker, String plainSanitizedText, Collection<Player> arenaViewers, long currentGlobalTick) {
        if (speaker == null || !speaker.isOnline()) return;
        UUID pid = speaker.getUniqueId();
        ChatBubbleEntry old = activeChatBubbles.remove(pid);
        if (old != null) EntityCleanupUtil.safeRemove(old.display());

        Location loc = speaker.getLocation().add(0, 2.25, 0);
        World world = loc.getWorld();
        if (world == null) return;

        String escapedName = plugin.getMessageManager().escapePlayerInput(speaker.getName());
        String escapedMsg = plugin.getMessageManager().escapePlayerInput(plainSanitizedText);
        Component bubbleText = plugin.getMessageManager().getRaw("security.chat-bubble-format",
                "player", escapedName,
                "message", escapedMsg);

        float viewRange = plugin.getConfigManager().getChatBubbleViewRange();
        TextDisplay bubble = world.spawn(loc, TextDisplay.class, td -> {
            td.setBillboard(Display.Billboard.CENTER);
            td.setBrightness(new Display.Brightness(15, 15));
            td.setShadowed(true);
            td.setLineWidth(180);
            td.setBackgroundColor(Color.fromARGB(175, 18, 12, 16));
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setViewRange(viewRange);
            td.text(bubbleText);
            td.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f), new Quaternionf(), new Vector3f(0.85f, 0.85f, 0.85f), new Quaternionf()
            ));
        });
        EntityCleanupUtil.markTemporary(plugin, bubble, arena.getName());
        plugin.getVisibilityService().setVisibleOnlyTo(bubble, arenaViewers);

        long expireTick = currentGlobalTick + plugin.getConfigManager().getChatBubbleDurationTicks();
        activeChatBubbles.put(pid, new ChatBubbleEntry(bubble, expireTick));
    }

    public void tickChatBubbles(long currentGlobalTick) {
        if (activeChatBubbles.isEmpty()) return;
        Iterator<Map.Entry<UUID, ChatBubbleEntry>> it = activeChatBubbles.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ChatBubbleEntry> e = it.next();
            if (currentGlobalTick >= e.getValue().expireTick() || e.getValue().display().isDead()) {
                EntityCleanupUtil.safeRemove(e.getValue().display());
                it.remove();
            }
        }
    }

    public void moveSpotlightTo(Location spotlightTarget) {
        if (spotlightTarget == null) return;
        if (turnSpotlightFixture != null && !turnSpotlightFixture.isDead()) {
            turnSpotlightFixture.teleport(spotlightTarget);
        }
        if (turnSpotlightBeam != null && !turnSpotlightBeam.isDead()) {
            turnSpotlightBeam.teleport(spotlightTarget.clone().add(0, -1.25, 0));
        }
    }

    public void updatePlayerTally(UUID playerId, int shotsTaken) {
        ItemDisplay tally = tallyDisplays.get(playerId);
        if (tally == null || tally.isDead()) return;
        tally.setItemStack(CardType.createTallySurfaceItem(shotsTaken));
        tally.setInterpolationDelay(0);
        tally.setInterpolationDuration(5);
        tally.setTransformation(new Transformation(
                new Vector3f(0f, 0.04f, 0f),
                new Quaternionf().rotateX((float) (-Math.PI / 2.0)),
                new Vector3f(0.50f, 0.50f, 0.50f),
                new Quaternionf()
        ));
    }

    public void addLandedCardToCenterPile(Location landLoc, float randomYawRad) {
        if (landLoc == null || landLoc.getWorld() == null) return;
        double stackOffsetY = Math.min(0.35, centerCardPile.size() * 0.008);
        Location stackedLoc = landLoc.clone().add(0, 0.02 + stackOffsetY, 0);

        ItemDisplay cardOnTable = landLoc.getWorld().spawn(stackedLoc, ItemDisplay.class, display -> {
            display.setItemStack(CardType.createCardBackItem());
            display.setBrightness(new Display.Brightness(15, 15));
            display.setViewRange(0.75f);
            display.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new Quaternionf().rotateY(randomYawRad).rotateX((float) (-Math.PI / 2.0)),
                    new Vector3f(0.44f, 0.44f, 0.44f),
                    new Quaternionf()
            ));
        });
        EntityCleanupUtil.markTemporary(plugin, cardOnTable, arena.getName());
        centerCardPile.add(cardOnTable);
    }

    public void clearCenterCardPile() {
        EntityCleanupUtil.safeRemoveAll(centerCardPile);
        centerCardPile.clear();
    }

    /**
     * Memunculkan jasad pemain gugur (Mannequin 1.21.9+ atau fallback ArmorStand+PlayerHead untuk klien 1.20.1 via ViaVersion).
     * Memperbaiki bug v2.0.0 di mana armor snapshot terbalik menjadi null.
     */
    public void spawnEliminatedCorpseMarker(Player eliminatedPlayer, PlayerState state, Collection<Player> viewers) {
        SeatPosition seat = state.getSeatPosition();
        if (seat == null || seat.playerHeadLocation().getWorld() == null) return;
        World world = seat.playerHeadLocation().getWorld();
        Location corpseLoc = seat.seatMountLocation().clone().add(0, 0.55, 0);
        corpseLoc.setYaw(seat.yawToCenter());
        corpseLoc.setPitch(48.0f);

        String safeName = plugin.getMessageManager().escapePlayerInput(state.getPlayerName());
        Component title = mm.deserialize("<dark_red>💀 <st>" + safeName + "</st></dark_red>");
        Component desc = mm.deserialize("<gray>Gugur di Meja Liar's Bar");
        ItemStack[] armor = state.getSnapshot() != null ? state.getSnapshot().getArmorCopy() : null;
        boolean forceLegacy = !plugin.getProtocolSupport().allViewersSupportMannequin(viewers);

        Entity corpse = plugin.getProtocolSupport().spawnActorOrCorpse(
                world, corpseLoc, eliminatedPlayer, state.getPlayerName(),
                title, desc, true, forceLegacy, armor, arena.getName()
        );
        if (corpse != null) {
            corpseEntities.add(corpse);
        }
    }

    public Interaction getCenterPileInteraction() { return centerPileInteraction; }

    public void cleanupAll() {
        clearCenterCardPile();
        EntityCleanupUtil.safeRemoveAll(tallyDisplays.values());
        tallyDisplays.clear();

        EntityCleanupUtil.safeRemoveAll(seatRevolvers.values());
        seatRevolvers.clear();

        for (List<ItemDisplay> list : privateHandDisplays.values()) {
            EntityCleanupUtil.safeRemoveAll(list);
        }
        privateHandDisplays.clear();

        EntityCleanupUtil.safeRemoveAll(closedHandFanDisplays.values());
        closedHandFanDisplays.clear();

        for (ChatBubbleEntry entry : activeChatBubbles.values()) {
            EntityCleanupUtil.safeRemove(entry.display());
        }
        activeChatBubbles.clear();

        EntityCleanupUtil.safeRemoveAll(staticTableProps);
        staticTableProps.clear();

        EntityCleanupUtil.safeRemoveAll(corpseEntities);
        corpseEntities.clear();

        EntityCleanupUtil.safeRemove(turnSpotlightFixture);
        turnSpotlightFixture = null;
        EntityCleanupUtil.safeRemove(turnSpotlightBeam);
        turnSpotlightBeam = null;
        centerPileInteraction = null;
    }
}
