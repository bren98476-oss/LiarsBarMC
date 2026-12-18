package id.liarsbar.game;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.util.List;

public enum CardType {
    KING("KING", "<gradient:#ffd700:#ff9900><bold>KING</bold></gradient>", NamedTextColor.GOLD, "card_king", 1001, "\uE001", "♔"),
    QUEEN("QUEEN", "<gradient:#e066ff:#9b30ff><bold>QUEEN</bold></gradient>", NamedTextColor.LIGHT_PURPLE, "card_queen", 1002, "\uE002", "♕"),
    ACE("AS", "<gradient:#ff4b2b:#b31217><bold>AS</bold></gradient>", NamedTextColor.RED, "card_ace", 1003, "\uE003", "♠"),
    JOKER("JOKER", "<gradient:#00f2fe:#4facfe><bold>JOKER</bold></gradient>", NamedTextColor.AQUA, "card_joker", 1004, "\uE004", "✦");

    public static final String NAMESPACE = "liarsbar";
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final String displayName;
    private final String miniTag;
    private final NamedTextColor color;
    private final String modelPath;
    private final int modelId;
    private final String customGlyph;
    private final String fallbackGlyph;

    CardType(String displayName, String miniTag, NamedTextColor color, String modelPath, int modelId, String customGlyph, String fallbackGlyph) {
        this.displayName = displayName;
        this.miniTag = miniTag;
        this.color = color;
        this.modelPath = modelPath;
        this.modelId = modelId;
        this.customGlyph = customGlyph;
        this.fallbackGlyph = fallbackGlyph;
    }

    public String getDisplayName() { return displayName; }
    public String getMiniTag() { return miniTag; }
    public NamedTextColor getColor() { return color; }
    public int getModelId() { return modelId; }
    public NamespacedKey getItemModelKey() { return new NamespacedKey(NAMESPACE, modelPath); }
    public String getGlyph(boolean hasResourcePack) { return hasResourcePack ? customGlyph : fallbackGlyph; }
    public boolean matchesTarget(CardType target) { return this == target || this == JOKER; }

    public ItemStack createHandItem(boolean selected) {
        return createHandItem(selected, "<key:key.use>");
    }

    public ItemStack createHandItem(boolean selected, String selectKeyPrompt) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String prefix = selected ? "<green><bold>▲ [DIPILIH] </bold></green>" : "<gray>▪ </gray>";
            meta.displayName(MM.deserialize(prefix + "<white>Kartu </white>" + miniTag).decoration(TextDecoration.ITALIC, false));
            String statusLine = selected
                    ? "<green>✔ Kartu siap dilempar (Tekan " + selectKeyPrompt + " untuk batal)"
                    : "<yellow>Tekan " + selectKeyPrompt + " untuk memilih kartu ini (Maks 3)";
            String roleLine = (this == JOKER)
                    ? "<aqua>✦ Wildcard: Selalu dianggap JUJUR untuk target apa pun!"
                    : "<dark_gray>Gunakan untuk bermain jujur atau menggertak lawan.";
            meta.lore(List.of(
                    MM.deserialize(statusLine).decoration(TextDecoration.ITALIC, false),
                    MM.deserialize(roleLine).decoration(TextDecoration.ITALIC, false)
            ));
            meta.setEnchantmentGlintOverride(selected);
            applyCustomModel(meta, modelPath, modelId);
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createDisplayItem() {
        return buildModelItem(Material.PAPER, modelPath, modelId, Component.text(displayName, color));
    }

    public static ItemStack createCardBackItem() {
        return buildModelItem(Material.PAPER, "card_back", 1005, Component.text("Kartu Tertutup"));
    }

    public static ItemStack createPlayButton(int selectedCount, CardType target, String throwKeyPrompt) {
        ItemStack item = new ItemStack(Material.LIME_DYE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String label = selectedCount > 0
                    ? "<green><bold>▶ LEMPAR " + selectedCount + " KARTU</bold></green> <gray>(Klaim: " + target.getDisplayName() + ")"
                    : "<gray>▶ LEMPAR KARTU <dark_gray>(Pilih 1-3 kartu dulu)";
            meta.displayName(MM.deserialize(label).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    MM.deserialize("<gray>Kontrol: <green>" + throwKeyPrompt + "</green> untuk melempar kartu terpilih.").decoration(TextDecoration.ITALIC, false),
                    MM.deserialize("<dark_gray>Kamu boleh jujur maupun menyelipkan kartu bohong!").decoration(TextDecoration.ITALIC, false)
            ));
            meta.setEnchantmentGlintOverride(selectedCount > 0);
            applyCustomModel(meta, "btn_play", 1020);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static ItemStack createCallLiarButton(String accusedName, int cardCount, String callKeyPrompt) {
        ItemStack item = new ItemStack(Material.RED_DYE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String safeAccused = MM.escapeTags(accusedName == null ? "Lawan" : accusedName);
            meta.displayName(MM.deserialize("<red><bold>❗ TUDUH BOHONG!</bold></red> <gray>[" + callKeyPrompt + "]").decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    MM.deserialize("<gray>Buka paksa <yellow>" + cardCount + " kartu</yellow> terakhir milik <gold>" + safeAccused + "</gold>!").decoration(TextDecoration.ITALIC, false),
                    MM.deserialize("<red>Jika ia jujur, KAMU yang menarik pelatuk revolver!").decoration(TextDecoration.ITALIC, false)
            ));
            meta.setEnchantmentGlintOverride(true);
            applyCustomModel(meta, "btn_liar", 1021);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static ItemStack createStatusTallyHotbarItem(int shotsTaken, int maxChambers, CardType target, boolean doubleBarrel) {
        int clampedTally = Math.max(0, Math.min(6, shotsTaken));
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(MM.deserialize("<gold><bold>🔫 Revolver Tally: " + shotsTaken + " / " + maxChambers + "</bold></gold>").decoration(TextDecoration.ITALIC, false));
            String barrelInfo = doubleBarrel
                    ? "<red>⚠ Mode Double-Barrel / Sudden Death (2+ Peluru Aktif!)"
                    : "<gray>Sistem Sekuensial: Peluang makin menegangkan tiap klik!";
            meta.lore(List.of(
                    MM.deserialize("<gray>Target Ronde Ini: " + target.getMiniTag()).decoration(TextDecoration.ITALIC, false),
                    MM.deserialize(barrelInfo).decoration(TextDecoration.ITALIC, false)
            ));
            applyCustomModel(meta, "tally_" + clampedTally, 1010 + clampedTally);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static ItemStack createTallySurfaceItem(int shotsTaken) {
        int clamped = Math.max(0, Math.min(6, shotsTaken));
        return buildModelItem(Material.PAPER, "tally_" + clamped, 1010 + clamped, Component.text("Tally " + clamped));
    }

    public static ItemStack createRevolverItem(boolean firing) {
        return buildModelItem(Material.IRON_NUGGET, firing ? "revolver_fire" : "revolver_idle", firing ? 1007 : 1006, Component.text("Revolver"));
    }

    public static ItemStack createRevolverBodyItem() {
        return buildModelItem(Material.IRON_NUGGET, "revolver_body", 1008, Component.text("Revolver Body"));
    }

    public static ItemStack createRevolverCylinderItem() {
        return buildModelItem(Material.IRON_NUGGET, "revolver_cylinder", 1009, Component.text("Revolver Cylinder"));
    }

    public static ItemStack createRevolverBulletItem() {
        return buildModelItem(Material.IRON_NUGGET, "revolver_bullet", 1022, Component.text("Bullet"));
    }

    public static ItemStack createTableGlassProp() {
        return buildModelItem(Material.GLASS_BOTTLE, "table_prop_glass", 1030, Component.text("Bar Glass"));
    }

    public static ItemStack createTableLampProp() {
        return buildModelItem(Material.LANTERN, "table_lamp", 1031, Component.text("Bar Lamp"));
    }


    public static ItemStack createCrownItem() {
        return buildModelItem(Material.IRON_NUGGET, "crown_gold", 1040, Component.text("Liar King Crown"));
    }

    public static ItemStack createDecorItem(String modelKey, int cmdId, String label) {
        return buildModelItem(Material.PAPER, modelKey, cmdId, Component.text(label));
    }

    private static ItemStack buildModelItem(Material baseMaterial, String modelKey, int cmdId, Component name) {
        ItemStack item = new ItemStack(baseMaterial);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            applyCustomModel(meta, modelKey, cmdId);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static void applyCustomModel(ItemMeta meta, String modelKey, int cmdId) {
        meta.setItemModel(new NamespacedKey(NAMESPACE, modelKey));
        CustomModelDataComponent cmdComp = meta.getCustomModelDataComponent();
        cmdComp.setFloats(List.of((float) cmdId));
        cmdComp.setStrings(List.of(modelKey));
        meta.setCustomModelDataComponent(cmdComp);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
    }
}
