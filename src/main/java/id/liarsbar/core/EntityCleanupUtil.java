package id.liarsbar.core;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Mannequin;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class EntityCleanupUtil {

    private static final String TEMP_ENTITY_KEY = "liarsbar_temp_entity";
    private static final String SAFE_FIREWORK_KEY = "liarsbar_safe_firework";
    private static final String ARENA_OWNER_KEY = "liarsbar_arena_owner";

    private static final Set<UUID> REGISTERED_ENTITIES = ConcurrentHashMap.newKeySet();

    private EntityCleanupUtil() {}

    public static NamespacedKey getTempKey(JavaPlugin plugin) {
        return new NamespacedKey(plugin, TEMP_ENTITY_KEY);
    }

    public static NamespacedKey getSafeFireworkKey(JavaPlugin plugin) {
        return new NamespacedKey(plugin, SAFE_FIREWORK_KEY);
    }

    public static NamespacedKey getArenaOwnerKey(JavaPlugin plugin) {
        return new NamespacedKey(plugin, ARENA_OWNER_KEY);
    }

    public static void markTemporary(JavaPlugin plugin, Entity entity) {
        markTemporary(plugin, entity, null);
    }

    public static void markTemporary(JavaPlugin plugin, Entity entity, String arenaName) {
        if (entity == null) return;
        entity.setPersistent(false);
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        pdc.set(getTempKey(plugin), PersistentDataType.BYTE, (byte) 1);
        if (arenaName != null && !arenaName.isBlank()) {
            pdc.set(getArenaOwnerKey(plugin), PersistentDataType.STRING, arenaName.toLowerCase());
        }
        REGISTERED_ENTITIES.add(entity.getUniqueId());
    }

    public static void safeRemove(Entity entity) {
        if (entity == null) return;
        REGISTERED_ENTITIES.remove(entity.getUniqueId());
        if (!entity.isDead()) {
            entity.remove();
        }
    }

    public static void safeRemoveAll(Collection<? extends Entity> entities) {
        if (entities == null) return;
        for (Entity e : entities) {
            safeRemove(e);
        }
    }

    public static boolean isTemporary(JavaPlugin plugin, Entity entity) {
        if (entity == null) return false;
        return entity.getPersistentDataContainer().has(getTempKey(plugin), PersistentDataType.BYTE);
    }

    public static void markSafeFirework(JavaPlugin plugin, Firework firework) {
        if (firework == null) return;
        firework.setPersistent(false);
        firework.getPersistentDataContainer().set(getSafeFireworkKey(plugin), PersistentDataType.BYTE, (byte) 1);
        REGISTERED_ENTITIES.add(firework.getUniqueId());
    }

    public static boolean isSafeFirework(JavaPlugin plugin, Entity entity) {
        if (entity == null) return false;
        return entity.getPersistentDataContainer().has(getSafeFireworkKey(plugin), PersistentDataType.BYTE);
    }

    public static int countArenaTempEntities(JavaPlugin plugin, World world, String arenaName) {
        if (world == null || arenaName == null) return 0;
        int count = 0;
        NamespacedKey ownerKey = getArenaOwnerKey(plugin);
        String target = arenaName.toLowerCase();
        for (Entity entity : world.getEntities()) {
            if (isCandidateType(entity)) {
                String owner = entity.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
                if (target.equals(owner)) count++;
            }
        }
        return count;
    }

    public static int purgeArenaEntities(JavaPlugin plugin, String arenaName) {
        if (arenaName == null || arenaName.isBlank()) return 0;
        int removed = 0;
        NamespacedKey ownerKey = getArenaOwnerKey(plugin);
        String target = arenaName.toLowerCase();
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (isCandidateType(entity)) {
                    String owner = entity.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
                    if (target.equals(owner)) {
                        REGISTERED_ENTITIES.remove(entity.getUniqueId());
                        entity.remove();
                        removed++;
                    }
                }
            }
        }
        return removed;
    }

    public static int purgeAllOrphanEntities(JavaPlugin plugin) {
        int removed = 0;
        NamespacedKey key = getTempKey(plugin);
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (isCandidateType(entity)
                        && entity.getPersistentDataContainer().has(key, PersistentDataType.BYTE)) {
                    REGISTERED_ENTITIES.remove(entity.getUniqueId());
                    entity.remove();
                    removed++;
                }
            }
        }
        REGISTERED_ENTITIES.clear();
        return removed;
    }

    private static boolean isCandidateType(Entity entity) {
        return entity instanceof Display
                || entity instanceof Mannequin
                || entity instanceof ArmorStand
                || entity instanceof Interaction
                || entity instanceof Firework;
    }
}
