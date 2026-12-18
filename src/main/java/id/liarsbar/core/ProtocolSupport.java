package id.liarsbar.core;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.EulerAngle;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.UUID;

public class ProtocolSupport {

    public static final int PROTOCOL_1_20_1 = 763;
    public static final int PROTOCOL_1_21_4 = 769;
    public static final int PROTOCOL_1_21_9 = 773;
    public static final int PROTOCOL_1_21_11 = 774;

    private final LiarsBarPlugin plugin;
    private boolean viaVersionPresent = false;
    private Object viaApiInstance = null;
    private Method getPlayerVersionMethod = null;

    public ProtocolSupport(LiarsBarPlugin plugin) {
        this.plugin = plugin;
        detectViaVersion();
    }

    private void detectViaVersion() {
        Plugin via = Bukkit.getPluginManager().getPlugin("ViaVersion");
        if (via == null || !via.isEnabled()) {
            this.viaVersionPresent = false;
            return;
        }
        try {
            ClassLoader cl = via.getClass().getClassLoader();
            Class<?> viaClass = Class.forName("com.viaversion.viaversion.api.Via", true, cl);
            Method getApi = viaClass.getMethod("getAPI");
            Object api = getApi.invoke(null);
            if (api != null) {
                Method getVer = api.getClass().getMethod("getPlayerVersion", UUID.class);
                this.viaApiInstance = api;
                this.getPlayerVersionMethod = getVer;
                this.viaVersionPresent = true;
                plugin.getLogger().info("ViaVersion terdeteksi! Fallback protokol klien lama (1.20.1+) aktif.");
            }
        } catch (Exception ex) {
            this.viaVersionPresent = false;
            plugin.getLogger().warning("ViaVersion terdeteksi tetapi gagal memuat API refleksi: " + ex.getMessage());
        }
    }

    public boolean isViaVersionPresent() { return viaVersionPresent; }

    public int getClientProtocol(Player player) {
        if (player == null || !viaVersionPresent || viaApiInstance == null || getPlayerVersionMethod == null) {
            return PROTOCOL_1_21_11;
        }
        try {
            Object res = getPlayerVersionMethod.invoke(viaApiInstance, player.getUniqueId());
            if (res instanceof Integer ver && ver > 0) return ver;
        } catch (Exception ignored) {}
        return PROTOCOL_1_21_11;
    }

    public boolean supportsMannequin(Player player) {
        return getClientProtocol(player) >= PROTOCOL_1_21_9;
    }

    public boolean allViewersSupportMannequin(Collection<Player> viewers) {
        if (!viaVersionPresent || viewers == null || viewers.isEmpty()) return true;
        for (Player p : viewers) {
            if (!supportsMannequin(p)) return false;
        }
        return true;
    }

    public boolean supportsKeybindTag(Player player) {
        return getClientProtocol(player) >= PROTOCOL_1_20_1;
    }

    public Entity spawnActorOrCorpse(
            World world,
            Location location,
            Player sourcePlayer,
            String displayName,
            Component customTitle,
            Component description,
            boolean collapsedPose,
            boolean forceLegacyFallback,
            ItemStack[] armorOverride,
            String arenaName
    ) {
        if (world == null || location == null) return null;

        if (!forceLegacyFallback) {
            try {
                Mannequin mannequin = world.spawn(location, Mannequin.class, m -> {
                    m.setImmovable(true);
                    m.setGravity(false);
                    m.setInvulnerable(true);
                    m.setSilent(true);
                    if (customTitle != null) {
                        m.customName(customTitle);
                        m.setCustomNameVisible(true);
                    } else {
                        m.customName(Component.text(displayName));
                        m.setCustomNameVisible(false);
                    }
                    if (description != null) m.setDescription(description);
                    if (sourcePlayer != null) {
                        m.setProfile(ResolvableProfile.resolvableProfile(sourcePlayer.getPlayerProfile()));
                        var skinParts = sourcePlayer.getClientOption(ClientOption.SKIN_PARTS);
                        if (skinParts != null) m.setSkinParts(skinParts);
                    }
                    EntityEquipment eq = m.getEquipment();
                    if (eq != null) {
                        ItemStack[] armor = armorOverride != null
                                ? armorOverride
                                : (sourcePlayer != null ? sourcePlayer.getInventory().getArmorContents() : null);
                        if (armor != null) eq.setArmorContents(armor);
                    }
                    if (collapsedPose) {
                        if (Mannequin.validPoses().contains(Pose.SWIMMING)) m.setPose(Pose.SWIMMING, true);
                        else if (Mannequin.validPoses().contains(Pose.SNEAKING)) m.setPose(Pose.SNEAKING, true);
                    } else if (Mannequin.validPoses().contains(Pose.SNEAKING)) {
                        m.setPose(Pose.SNEAKING, true);
                    }
                });
                EntityCleanupUtil.markTemporary(plugin, mannequin, arenaName);
                return mannequin;
            } catch (Throwable ignored) {}
        }

        ArmorStand fallback = world.spawn(location.clone().add(0, -0.25, 0), ArmorStand.class, stand -> {
            stand.setGravity(false);
            stand.setInvulnerable(true);
            stand.setSilent(true);
            stand.setArms(true);
            stand.setBasePlate(false);
            if (customTitle != null) {
                stand.customName(customTitle);
                stand.setCustomNameVisible(true);
            }
            if (collapsedPose) {
                stand.setHeadPose(new EulerAngle(Math.toRadians(65), 0, Math.toRadians(20)));
                stand.setBodyPose(new EulerAngle(Math.toRadians(55), 0, 0));
                stand.setLeftArmPose(new EulerAngle(Math.toRadians(-30), 0, Math.toRadians(-35)));
                stand.setRightArmPose(new EulerAngle(Math.toRadians(-25), 0, Math.toRadians(35)));
            } else {
                stand.setLeftLegPose(new EulerAngle(Math.toRadians(-80), Math.toRadians(-10), 0));
                stand.setRightLegPose(new EulerAngle(Math.toRadians(-80), Math.toRadians(10), 0));
            }
            EntityEquipment eq = stand.getEquipment();
            if (eq != null) {
                ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
                if (sourcePlayer != null && skull.getItemMeta() instanceof SkullMeta sm) {
                    sm.setOwningPlayer(sourcePlayer);
                    skull.setItemMeta(sm);
                }
                eq.setHelmet(skull);
                eq.setChestplate(new ItemStack(Material.LEATHER_CHESTPLATE));
                eq.setLeggings(new ItemStack(Material.LEATHER_LEGGINGS));
                eq.setBoots(new ItemStack(Material.LEATHER_BOOTS));
            }
        });
        EntityCleanupUtil.markTemporary(plugin, fallback, arenaName);
        return fallback;
    }
}
