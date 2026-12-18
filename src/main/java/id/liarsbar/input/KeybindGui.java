package id.liarsbar.input;

import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.input.KeybindManager.PlayerKeyProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/**
 * GUI Inventory untuk perintah /lb keys — memungkinkan pemain memilih preset kontrol
 * atau memutar pemetaan tombol tiap aksi dengan deteksi konflik instan.
 */
public class KeybindGui implements InventoryHolder {

    private static final InputTrigger[] TURN_TRIGGERS = {
            InputTrigger.RIGHT_CLICK, InputTrigger.LEFT_CLICK, InputTrigger.SWAP_HAND,
            InputTrigger.DROP, InputTrigger.SNEAK, InputTrigger.JUMP,
            InputTrigger.HOTBAR_1_5, InputTrigger.HOTBAR_8, InputTrigger.HOTBAR_9
    };

    private static final InputTrigger[] TRIGGER_TRIGGERS = {
            InputTrigger.RIGHT_CLICK, InputTrigger.LEFT_CLICK, InputTrigger.SWAP_HAND,
            InputTrigger.DROP, InputTrigger.SNEAK, InputTrigger.JUMP
    };

    private final LiarsBarPlugin plugin;
    private final Player player;
    private final Inventory inventory;
    private final MiniMessage mm = MiniMessage.miniMessage();

    public KeybindGui(LiarsBarPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        Component title = plugin.getMessageManager().getRaw("keybinds.gui-title");
        this.inventory = Bukkit.createInventory(this, 27, title);
        render();
    }

    public void open() {
        player.openInventory(inventory);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void render() {
        inventory.clear();
        ItemStack filler = buildItem(Material.BLACK_STAINED_GLASS_PANE, "<dark_gray> ", List.of());
        for (int i = 0; i < 27; i++) inventory.setItem(i, filler);

        PlayerKeyProfile profile = plugin.getKeybindManager().getProfile(player.getUniqueId());
        boolean supportsKey = plugin.getProtocolSupport().supportsKeybindTag(player);

        // Baris 1: Pilihan Preset (Slot 1, 3, 5) + Reset (Slot 7)
        inventory.setItem(1, presetItem(KeybindPreset.PEMULA, Material.WRITABLE_BOOK, profile.getPreset() == KeybindPreset.PEMULA));
        inventory.setItem(3, presetItem(KeybindPreset.SATU_TANGAN, Material.GOLD_INGOT, profile.getPreset() == KeybindPreset.SATU_TANGAN));
        inventory.setItem(5, presetItem(KeybindPreset.KEYBOARD_PENUH, Material.COMPARATOR, profile.getPreset() == KeybindPreset.KEYBOARD_PENUH));
        inventory.setItem(7, buildItem(Material.BARRIER, "<red><bold>↺ Reset Bawaan</bold></red>", List.of(
                "<gray>Kembalikan seluruh kontrol ke preset <gold>Pemula</gold>."
        )));

        // Baris 2: Aksi Gameplay (Slot 11, 12, 13, 14, 15)
        inventory.setItem(11, actionItem(GameAction.PILIH_KARTU, Material.PAPER, profile, supportsKey));
        inventory.setItem(12, actionItem(GameAction.LEMPAR_KARTU, Material.LIME_DYE, profile, supportsKey));
        inventory.setItem(13, actionItem(GameAction.TUDUH_BOHONG, Material.RED_DYE, profile, supportsKey));
        inventory.setItem(14, actionItem(GameAction.TARIK_PELATUK, Material.IRON_NUGGET, profile, supportsKey));
        inventory.setItem(15, actionItem(GameAction.FRASA_CEPAT, Material.OAK_SIGN, profile, supportsKey));

        // Baris 3: Info jujur tentang keybind server
        inventory.setItem(22, buildItem(Material.BOOK, "<gold><bold>Info Kontrol</bold></gold>", List.of(
                "<gray>Klik aksi di atas untuk mengganti input bawaan.",
                "<gray>Petunjuk layar otomatis mengikuti tombol di menu Controls Minecraft-mu.",
                "<dark_gray>Preset aktif: <yellow>" + profile.getPreset().getDisplayName()
        )));
    }

    public void handleClick(int rawSlot) {
        if (rawSlot == 1) {
            plugin.getKeybindManager().applyPreset(player.getUniqueId(), KeybindPreset.PEMULA);
            plugin.getMessageManager().send(player, "keybinds.preset-applied", "preset", KeybindPreset.PEMULA.getDisplayName());
            playFeedback(true);
            render();
        } else if (rawSlot == 3) {
            plugin.getKeybindManager().applyPreset(player.getUniqueId(), KeybindPreset.SATU_TANGAN);
            plugin.getMessageManager().send(player, "keybinds.preset-applied", "preset", KeybindPreset.SATU_TANGAN.getDisplayName());
            playFeedback(true);
            render();
        } else if (rawSlot == 5) {
            plugin.getKeybindManager().applyPreset(player.getUniqueId(), KeybindPreset.KEYBOARD_PENUH);
            plugin.getMessageManager().send(player, "keybinds.preset-applied", "preset", KeybindPreset.KEYBOARD_PENUH.getDisplayName());
            playFeedback(true);
            render();
        } else if (rawSlot == 7) {
            plugin.getKeybindManager().resetProfile(player.getUniqueId());
            plugin.getMessageManager().send(player, "keybinds.reset-done");
            playFeedback(true);
            render();
        } else {
            GameAction clickedAction = switch (rawSlot) {
                case 11 -> GameAction.PILIH_KARTU;
                case 12 -> GameAction.LEMPAR_KARTU;
                case 13 -> GameAction.TUDUH_BOHONG;
                case 14 -> GameAction.TARIK_PELATUK;
                case 15 -> GameAction.FRASA_CEPAT;
                default -> null;
            };
            if (clickedAction != null) {
                cycleActionTrigger(clickedAction);
            }
        }
    }

    private void cycleActionTrigger(GameAction action) {
        PlayerKeyProfile profile = plugin.getKeybindManager().getProfile(player.getUniqueId());
        InputTrigger[] pool = (action == GameAction.TARIK_PELATUK || action == GameAction.FRASA_CEPAT)
                ? TRIGGER_TRIGGERS : TURN_TRIGGERS;
        InputTrigger current = profile.getTrigger(action);
        int idx = 0;
        for (int i = 0; i < pool.length; i++) {
            if (pool[i] == current) { idx = i; break; }
        }

        // Cari kandidat trigger berikutnya; jika bentrok, tampilkan peringatan & coba slot bebas berikutnya
        InputTrigger candidate = pool[(idx + 1) % pool.length];
        GameAction conflict = plugin.getKeybindManager().updateBinding(player.getUniqueId(), action, candidate);
        if (conflict != null) {
            plugin.getMessageManager().send(player, "keybinds.binding-conflict",
                    "trigger", candidate.getLabel(),
                    "other", conflict.getDisplayName());
            // Cari trigger bebas pertama berikutnya agar pemain tidak terjebak
            for (int step = 2; step <= pool.length; step++) {
                InputTrigger nextTry = pool[(idx + step) % pool.length];
                if (plugin.getKeybindManager().updateBinding(player.getUniqueId(), action, nextTry) == null) {
                    plugin.getMessageManager().send(player, "keybinds.binding-updated",
                            "action", action.getDisplayName(),
                            "trigger", nextTry.getLabel());
                    playFeedback(true);
                    render();
                    return;
                }
            }
            playFeedback(false);
        } else {
            plugin.getMessageManager().send(player, "keybinds.binding-updated",
                    "action", action.getDisplayName(),
                    "trigger", candidate.getLabel());
            playFeedback(true);
            render();
        }
    }

    private ItemStack presetItem(KeybindPreset preset, Material mat, boolean active) {
        Material safeMat = mat;
        String title = (active ? "<green><bold>✔ [AKTIF] " : "<gold><bold>") + "Preset: " + preset.getDisplayName();
        ItemStack item = buildItem(safeMat, title, List.of(
                "<gray>" + preset.getDescription(),
                active ? "<green>Sedang dipakai." : "<yellow>Klik untuk memilih preset ini."
        ));
        if (active) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setEnchantmentGlintOverride(true);
                item.setItemMeta(meta);
            }
        }
        return item;
    }

    private ItemStack actionItem(GameAction action, Material mat, PlayerKeyProfile profile, boolean supportsKey) {
        InputTrigger tr = profile.getTrigger(action);
        String keyStr = tr != null ? tr.formatPrompt(supportsKey) : "-";
        String label = tr != null ? tr.getLabel() : "-";
        return buildItem(mat, "<yellow><bold>" + action.getDisplayName() + "</bold></yellow>", List.of(
                "<gray>Konteks: <white>" + action.getContext().name(),
                "<gray>Tombol Saat Ini: <aqua>" + label + " <dark_gray>(" + keyStr + ")",
                "<green>Klik untuk ganti ke tombol berikutnya."
        ));
    }

    private ItemStack buildItem(Material mat, String titleMini, List<String> loreMini) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(mm.deserialize(titleMini).decoration(TextDecoration.ITALIC, false));
            meta.lore(loreMini.stream().map(s -> mm.deserialize(s).decoration(TextDecoration.ITALIC, false)).toList());
            item.setItemMeta(meta);
        }
        return item;
    }

    private void playFeedback(boolean ok) {
        player.playSound(player.getLocation(), ok ? Sound.UI_BUTTON_CLICK : Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, ok ? 1.3f : 0.7f);
    }
}
