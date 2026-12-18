package id.liarsbar.visual;

import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.CardType;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;

public class VisibilityService {

    private static final ItemStack AIR_ITEM = new ItemStack(Material.AIR);
    private final LiarsBarPlugin plugin;

    public VisibilityService(LiarsBarPlugin plugin) {
        this.plugin = plugin;
    }

    public void setVisibleOnlyTo(Entity entity, Collection<Player> allowedViewers) {
        if (entity == null || entity.isDead()) return;
        entity.setVisibleByDefault(false);
        if (allowedViewers == null) return;
        for (Player viewer : allowedViewers) {
            if (viewer != null && viewer.isOnline()) {
                viewer.showEntity(plugin, entity);
            }
        }
    }

    public void setVisibleOnlyToOwner(Entity entity, Player owner) {
        if (entity == null || entity.isDead()) return;
        entity.setVisibleByDefault(false);
        if (owner != null && owner.isOnline()) {
            owner.showEntity(plugin, entity);
        }
    }

    public void showToViewer(Entity entity, Player viewer) {
        if (entity != null && !entity.isDead() && viewer != null && viewer.isOnline()) {
            viewer.showEntity(plugin, entity);
        }
    }

    public void hideFromViewer(Entity entity, Player viewer) {
        if (entity != null && !entity.isDead() && viewer != null && viewer.isOnline()) {
            viewer.hideEntity(plugin, entity);
        }
    }

    /**
     * Privasi kartu di tangan secara server-side:
     * Pemain lain hanya melihat card_back (saat slot 0-4 kartu dipegang) atau tangan kosong (AIR).
     */
    public void maskPlayerHeldCardForOthers(Player holder, boolean holdingCard, Collection<Player> observers) {
        if (holder == null || !holder.isOnline()) return;
        ItemStack maskedMain = holdingCard ? CardType.createCardBackItem() : AIR_ITEM;
        Collection<? extends Player> targets = observers != null ? observers : Bukkit.getOnlinePlayers();
        for (Player other : targets) {
            if (other == null || !other.isOnline() || other.getUniqueId().equals(holder.getUniqueId())) continue;
            if (!other.getWorld().equals(holder.getWorld())) continue;
            other.sendEquipmentChange(holder, EquipmentSlot.HAND, maskedMain);
            other.sendEquipmentChange(holder, EquipmentSlot.OFF_HAND, AIR_ITEM);
        }
    }

    public void restorePlayerEquipmentForOthers(Player holder, Collection<Player> observers) {
        if (holder == null || !holder.isOnline()) return;
        ItemStack realMain = holder.getInventory().getItemInMainHand();
        ItemStack realOff = holder.getInventory().getItemInOffHand();
        Collection<? extends Player> targets = observers != null ? observers : Bukkit.getOnlinePlayers();
        for (Player other : targets) {
            if (other == null || !other.isOnline() || other.getUniqueId().equals(holder.getUniqueId())) continue;
            if (!other.getWorld().equals(holder.getWorld())) continue;
            other.sendEquipmentChange(holder, EquipmentSlot.HAND, realMain);
            other.sendEquipmentChange(holder, EquipmentSlot.OFF_HAND, realOff);
        }
    }
}
