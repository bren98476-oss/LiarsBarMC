package id.liarsbar.core;

import id.liarsbar.game.PlayerState.SavedPlayerSnapshot;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

public class PlayerSnapshotStorage {

    private final LiarsBarPlugin plugin;
    private final File snapshotsDir;

    public PlayerSnapshotStorage(LiarsBarPlugin plugin) {
        this.plugin = plugin;
        this.snapshotsDir = new File(plugin.getDataFolder(), "snapshots");
        if (!snapshotsDir.exists()) {
            snapshotsDir.mkdirs();
        }
    }

    public boolean hasPendingSnapshot(UUID playerId) {
        return getSnapshotFile(playerId).exists();
    }

    public synchronized void saveSnapshot(UUID playerId, SavedPlayerSnapshot snapshot) {
        if (playerId == null || snapshot == null) return;
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("contents", snapshot.getContentsList());
        yaml.set("armor", snapshot.getArmorList());
        yaml.set("offhand", snapshot.getOffHand());
        yaml.set("location", snapshot.getOriginalLocation());
        yaml.set("gamemode", snapshot.getOriginalGameMode().name());
        yaml.set("exp-level", snapshot.getExpLevel());
        yaml.set("exp-progress", snapshot.getExpProgress());
        yaml.set("health", snapshot.getHealth());
        yaml.set("food", snapshot.getFoodLevel());
        yaml.set("saturation", snapshot.getSaturation());
        yaml.set("potions", new ArrayList<>(snapshot.getPotionEffects()));
        yaml.set("allow-flight", snapshot.isAllowFlight());
        yaml.set("flying", snapshot.isFlying());
        try {
            yaml.save(getSnapshotFile(playerId));
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Gagal menyimpan snapshot disk untuk " + playerId, ex);
        }
    }

    @SuppressWarnings("unchecked")
    public synchronized SavedPlayerSnapshot loadSnapshot(UUID playerId) {
        File file = getSnapshotFile(playerId);
        if (!file.exists()) return null;
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            List<ItemStack> contentsList = (List<ItemStack>) yaml.getList("contents", new ArrayList<>());
            List<ItemStack> armorList = (List<ItemStack>) yaml.getList("armor", new ArrayList<>());
            ItemStack offhand = yaml.getItemStack("offhand");
            Location loc = yaml.getLocation("location");
            GameMode gm;
            try {
                gm = GameMode.valueOf(yaml.getString("gamemode", "SURVIVAL"));
            } catch (IllegalArgumentException ex) {
                gm = GameMode.SURVIVAL;
            }
            int level = yaml.getInt("exp-level", 0);
            float exp = (float) yaml.getDouble("exp-progress", 0.0);
            double health = yaml.getDouble("health", 20.0);
            int food = yaml.getInt("food", 20);
            float sat = (float) yaml.getDouble("saturation", 5.0);
            List<PotionEffect> potions = new ArrayList<>();
            List<?> rawPotions = yaml.getList("potions");
            if (rawPotions != null) {
                for (Object obj : rawPotions) {
                    if (obj instanceof PotionEffect pe) potions.add(pe);
                }
            }
            boolean allowFlight = yaml.getBoolean("allow-flight", false);
            boolean flying = yaml.getBoolean("flying", false);
            return new SavedPlayerSnapshot(
                    contentsList.toArray(new ItemStack[0]),
                    armorList.toArray(new ItemStack[0]),
                    offhand,
                    loc,
                    gm,
                    level,
                    exp,
                    health,
                    food,
                    sat,
                    potions,
                    allowFlight,
                    flying,
                    null
            );
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Gagal membaca snapshot disk untuk " + playerId, ex);
            return null;
        }
    }

    public synchronized void deleteSnapshot(UUID playerId) {
        File file = getSnapshotFile(playerId);
        if (file.exists()) file.delete();
    }

    public boolean restoreIfPendingOnJoin(Player player) {
        if (player == null || !hasPendingSnapshot(player.getUniqueId())) return false;
        SavedPlayerSnapshot snap = loadSnapshot(player.getUniqueId());
        if (snap != null) {
            snap.restore(player, player.getWorld().getSpawnLocation());
            deleteSnapshot(player.getUniqueId());
            plugin.getMessageManager().send(player, "security.snapshot-recovered");
            plugin.getLogger().info("Memulihkan snapshot pra-game pasca-crash untuk pemain " + player.getName());
            return true;
        }
        deleteSnapshot(player.getUniqueId());
        return false;
    }

    private File getSnapshotFile(UUID playerId) {
        return new File(snapshotsDir, playerId.toString() + ".yml");
    }
}
