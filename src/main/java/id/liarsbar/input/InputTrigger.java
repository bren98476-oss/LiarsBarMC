package id.liarsbar.input;

/**
 * Input klien bawaan yang dapat dideteksi dan dibatalkan oleh server Purpur/Paper 1.21.11.
 * Setiap trigger menyediakan tag MiniMessage <key:...> agar klien menampilkan tombol asli
 * sesuai pengaturan Controls pemain, plus teks fallback jika klien lama tidak merender <key:...>.
 */
public enum InputTrigger {
    RIGHT_CLICK("Klik Kanan", "<key:key.use>", "[Klik Kanan]"),
    LEFT_CLICK("Klik Kiri", "<key:key.attack>", "[Klik Kiri]"),
    SWAP_HAND("Tukar Tangan (F)", "<key:key.swapOffhand>", "[F]"),
    DROP("Buang Item (Q)", "<key:key.drop>", "[Q]"),
    SNEAK("Jongkok (Shift)", "<key:key.sneak>", "[Shift]"),
    JUMP("Lompat (Spasi)", "<key:key.jump>", "[Spasi]"),
    HOTBAR_1_5("Slot 1-5", "<key:key.hotbar.1>-<key:key.hotbar.5>", "[1-5]"),
    HOTBAR_8("Slot 8", "<key:key.hotbar.8>", "[Slot 8]"),
    HOTBAR_9("Slot 9", "<key:key.hotbar.9>", "[Slot 9]");

    private final String label;
    private final String keybindMiniTag;
    private final String fallbackLabel;

    InputTrigger(String label, String keybindMiniTag, String fallbackLabel) {
        this.label = label;
        this.keybindMiniTag = keybindMiniTag;
        this.fallbackLabel = fallbackLabel;
    }

    public String getLabel() { return label; }
    public String getKeybindMiniTag() { return keybindMiniTag; }
    public String getFallbackLabel() { return fallbackLabel; }

    public String formatPrompt(boolean supportsKeyTag) {
        return supportsKeyTag ? keybindMiniTag : fallbackLabel;
    }

    public static InputTrigger fromString(String raw) {
        if (raw == null) return null;
        for (InputTrigger t : values()) {
            if (t.name().equalsIgnoreCase(raw.trim())) return t;
        }
        return null;
    }
}
