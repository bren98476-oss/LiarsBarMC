package id.liarsbar.game;

import id.liarsbar.arena.TableSeatLayout.SeatPosition;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class PlayerState {

    public static class SavedPlayerSnapshot {
        private final ItemStack[] contents;
        private final ItemStack[] armor;
        private final ItemStack offHand;
        private final Location originalLocation;
        private final GameMode originalGameMode;
        private final int expLevel;
        private final float expProgress;
        private final double health;
        private final int foodLevel;
        private final float saturation;
        private final Collection<PotionEffect> potionEffects;
        private final boolean allowFlight;
        private final boolean flying;
        private final Scoreboard scoreboard;

        public SavedPlayerSnapshot(Player player) {
            this(
                    cloneItems(player.getInventory().getStorageContents()),
                    cloneItems(player.getInventory().getArmorContents()),
                    player.getInventory().getItemInOffHand().getType().isAir() ? null : player.getInventory().getItemInOffHand().clone(),
                    player.getLocation().clone(),
                    player.getGameMode(),
                    player.getLevel(),
                    player.getExp(),
                    player.getHealth(),
                    player.getFoodLevel(),
                    player.getSaturation(),
                    new ArrayList<>(player.getActivePotionEffects()),
                    player.getAllowFlight(),
                    player.isFlying(),
                    player.getScoreboard()
            );
        }

        public SavedPlayerSnapshot(
                ItemStack[] contents, ItemStack[] armor, ItemStack offHand, Location originalLocation,
                GameMode originalGameMode, int expLevel, float expProgress, double health, int foodLevel,
                float saturation, Collection<PotionEffect> potionEffects, boolean allowFlight, boolean flying, Scoreboard scoreboard
        ) {
            this.contents = cloneItems(contents);
            this.armor = cloneItems(armor);
            this.offHand = offHand == null ? null : offHand.clone();
            this.originalLocation = originalLocation == null ? null : originalLocation.clone();
            this.originalGameMode = originalGameMode == null ? GameMode.SURVIVAL : originalGameMode;
            this.expLevel = expLevel;
            this.expProgress = expProgress;
            this.health = health;
            this.foodLevel = foodLevel;
            this.saturation = saturation;
            this.potionEffects = potionEffects == null ? new ArrayList<>() : new ArrayList<>(potionEffects);
            this.allowFlight = allowFlight;
            this.flying = flying;
            this.scoreboard = scoreboard;
        }

        public void restore(Player player, Location fallbackLobby) {
            if (player == null) return;
            player.leaveVehicle();
            if (player.getGameMode() == GameMode.SPECTATOR) player.setSpectatorTarget(null);
            player.setGlowing(false);
            for (PotionEffect active : new ArrayList<>(player.getActivePotionEffects())) {
                player.removePotionEffect(active.getType());
            }
            player.getInventory().clear();
            player.getInventory().setStorageContents(cloneItems(contents));
            player.getInventory().setArmorContents(cloneItems(armor));
            player.getInventory().setItemInOffHand(offHand == null ? null : offHand.clone());
            player.setGameMode(originalGameMode);
            player.setLevel(expLevel);
            player.setExp(expProgress);
            AttributeInstance maxHealthAttr = player.getAttribute(Attribute.MAX_HEALTH);
            double maxHp = maxHealthAttr != null ? maxHealthAttr.getValue() : 20.0;
            player.setHealth(Math.max(1.0, Math.min(maxHp, health)));
            player.setFoodLevel(foodLevel);
            player.setSaturation(saturation);
            for (PotionEffect effect : potionEffects) player.addPotionEffect(effect);
            player.setAllowFlight(allowFlight || originalGameMode == GameMode.CREATIVE || originalGameMode == GameMode.SPECTATOR);
            if (player.getAllowFlight()) player.setFlying(flying);
            if (scoreboard != null) {
                player.setScoreboard(scoreboard);
            } else if (Bukkit.getScoreboardManager() != null) {
                player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
            Location dest = originalLocation != null && originalLocation.getWorld() != null ? originalLocation : fallbackLobby;
            if (dest != null && dest.getWorld() != null) player.teleport(dest);
        }

        public List<ItemStack> getContentsList() { return Arrays.asList(cloneItems(contents)); }
        public List<ItemStack> getArmorList() { return Arrays.asList(cloneItems(armor)); }
        public ItemStack[] getArmorCopy() { return cloneItems(armor); }
        public ItemStack getOffHand() { return offHand == null ? null : offHand.clone(); }
        public Location getOriginalLocation() { return originalLocation == null ? null : originalLocation.clone(); }
        public GameMode getOriginalGameMode() { return originalGameMode; }
        public int getExpLevel() { return expLevel; }
        public float getExpProgress() { return expProgress; }
        public double getHealth() { return health; }
        public int getFoodLevel() { return foodLevel; }
        public float getSaturation() { return saturation; }
        public Collection<PotionEffect> getPotionEffects() { return new ArrayList<>(potionEffects); }
        public boolean isAllowFlight() { return allowFlight; }
        public boolean isFlying() { return flying; }

        private static ItemStack[] cloneItems(ItemStack[] source) {
            if (source == null) return new ItemStack[0];
            ItemStack[] copy = new ItemStack[source.length];
            for (int i = 0; i < source.length; i++) {
                copy[i] = source[i] == null ? null : source[i].clone();
            }
            return copy;
        }
    }

    private final UUID playerId;
    private final String playerName;
    private final SavedPlayerSnapshot snapshot;

    private final List<CardType> hand = new ArrayList<>(5);
    private final Set<Integer> selectedIndices = new HashSet<>(3);

    private final int maxChambers;
    private final Set<Integer> bulletSlots = new HashSet<>(3);
    private boolean doubleBarrel;
    private int shotsTaken = 0;

    private boolean alive = true;
    private boolean disconnected = false;
    private long disconnectDeadlineMillis = 0L;
    private int consecutiveAfkTurns = 0;
    private SeatPosition seatPosition;
    private ArmorStand seatEntity;

    private int matchLiesSucceeded = 0;
    private int matchAccurateCalls = 0;
    private int matchRouletteSurvived = 0;
    private int matchCardsThrown = 0;
    private boolean lastThrowWasBluff = false;

    public PlayerState(Player player, int maxChambers, int startingBullets, Random random, SavedPlayerSnapshot existingSnapshot) {
        this.playerId = player.getUniqueId();
        this.playerName = player.getName();
        this.snapshot = existingSnapshot != null ? existingSnapshot : new SavedPlayerSnapshot(player);
        this.maxChambers = Math.max(2, Math.min(6, maxChambers));
        int bulletsToPlace = Math.max(1, Math.min(this.maxChambers - 1, startingBullets));
        this.doubleBarrel = bulletsToPlace >= 2;
        while (this.bulletSlots.size() < bulletsToPlace) {
            this.bulletSlots.add(random.nextInt(this.maxChambers) + 1);
        }
    }

    public UUID getPlayerId() { return playerId; }
    public String getPlayerName() { return playerName; }
    public SavedPlayerSnapshot getSnapshot() { return snapshot; }
    public List<CardType> getHand() { return hand; }
    public Set<Integer> getSelectedIndices() { return selectedIndices; }

    public boolean toggleSelect(int index) {
        if (index < 0 || index >= hand.size()) return false;
        if (selectedIndices.contains(index)) {
            selectedIndices.remove(index);
            return true;
        }
        if (selectedIndices.size() < 3) {
            selectedIndices.add(index);
            return true;
        }
        return false;
    }

    public int getMaxChambers() { return maxChambers; }
    public int getShotsTaken() { return shotsTaken; }
    public int getBulletCount() { return bulletSlots.size(); }
    public boolean isDoubleBarrel() { return doubleBarrel || bulletSlots.size() >= 2; }

    public boolean addSuddenDeathBullet(Random random) {
        List<Integer> empty = new ArrayList<>();
        for (int s = shotsTaken + 1; s <= maxChambers; s++) {
            if (!bulletSlots.contains(s)) empty.add(s);
        }
        if (empty.isEmpty()) return false;
        bulletSlots.add(empty.get(random.nextInt(empty.size())));
        this.doubleBarrel = bulletSlots.size() >= 2;
        return true;
    }

    public boolean pullTrigger(int chambersToAdvance) {
        int steps = Math.max(1, chambersToAdvance);
        for (int i = 0; i < steps; i++) {
            shotsTaken++;
            if (bulletSlots.contains(shotsTaken) || shotsTaken >= maxChambers) return true;
        }
        return false;
    }

    public boolean isAlive() { return alive; }
    public void setAlive(boolean alive) { this.alive = alive; }
    public boolean isDisconnected() { return disconnected; }
    public void setDisconnected(boolean disconnected, long deadlineMillis) {
        this.disconnected = disconnected;
        this.disconnectDeadlineMillis = deadlineMillis;
    }
    public long getDisconnectDeadlineMillis() { return disconnectDeadlineMillis; }
    public int getConsecutiveAfkTurns() { return consecutiveAfkTurns; }
    public void incrementAfkTurns() { this.consecutiveAfkTurns++; }
    public void resetAfkTurns() { this.consecutiveAfkTurns = 0; }
    public SeatPosition getSeatPosition() { return seatPosition; }
    public void setSeatPosition(SeatPosition seatPosition) { this.seatPosition = seatPosition; }
    public ArmorStand getSeatEntity() { return seatEntity; }
    public void setSeatEntity(ArmorStand seatEntity) { this.seatEntity = seatEntity; }
    public int getMatchLiesSucceeded() { return matchLiesSucceeded; }
    public void addMatchLieSucceeded() { this.matchLiesSucceeded++; }
    public int getMatchAccurateCalls() { return matchAccurateCalls; }
    public void addMatchAccurateCall() { this.matchAccurateCalls++; }
    public int getMatchRouletteSurvived() { return matchRouletteSurvived; }
    public void addMatchRouletteSurvived() { this.matchRouletteSurvived++; }
    public int getMatchCardsThrown() { return matchCardsThrown; }
    public void addMatchCardsThrown(int count) { this.matchCardsThrown += count; }
    public boolean isLastThrowWasBluff() { return lastThrowWasBluff; }
    public void setLastThrowWasBluff(boolean lastThrowWasBluff) { this.lastThrowWasBluff = lastThrowWasBluff; }
}
