package id.liarsbar.input;

import java.util.EnumMap;
import java.util.Map;

/**
 * Preset pemetaan tombol bawaan Liar's Bar v2.1.0.
 */
public enum KeybindPreset {
    PEMULA("Pemula", "Ramah pemain baru: Klik Kanan / Slot 1-5, Lempar Shift/Slot 8, Tuduh F/Slot 9"),
    SATU_TANGAN("Satu Tangan", "Praktis 1 tangan: Pilih Klik Kanan, Lempar Shift, Tuduh F, Tembak Klik Kanan"),
    KEYBOARD_PENUH("Keyboard Penuh", "Fokus keyboard: Pilih 1-5, Lempar Shift, Tuduh F, Tembak Spasi, Frasa Q"),
    CUSTOM("Custom", "Konfigurasi tombol khusus buatanmu sendiri");

    private final String displayName;
    private final String description;

    KeybindPreset(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() { return displayName; }
    public String getDescription() { return description; }

    public Map<GameAction, InputTrigger> createDefaultMap() {
        Map<GameAction, InputTrigger> map = new EnumMap<>(GameAction.class);
        switch (this) {
            case SATU_TANGAN -> {
                map.put(GameAction.PILIH_KARTU, InputTrigger.RIGHT_CLICK);
                map.put(GameAction.LEMPAR_KARTU, InputTrigger.SNEAK);
                map.put(GameAction.TUDUH_BOHONG, InputTrigger.SWAP_HAND);
                map.put(GameAction.TARIK_PELATUK, InputTrigger.RIGHT_CLICK);
                map.put(GameAction.FRASA_CEPAT, InputTrigger.DROP);
            }
            case KEYBOARD_PENUH -> {
                map.put(GameAction.PILIH_KARTU, InputTrigger.HOTBAR_1_5);
                map.put(GameAction.LEMPAR_KARTU, InputTrigger.SNEAK);
                map.put(GameAction.TUDUH_BOHONG, InputTrigger.SWAP_HAND);
                map.put(GameAction.TARIK_PELATUK, InputTrigger.JUMP);
                map.put(GameAction.FRASA_CEPAT, InputTrigger.DROP);
            }
            default -> {
                // PEMULA & default fallback
                map.put(GameAction.PILIH_KARTU, InputTrigger.RIGHT_CLICK);
                map.put(GameAction.LEMPAR_KARTU, InputTrigger.HOTBAR_8);
                map.put(GameAction.TUDUH_BOHONG, InputTrigger.SWAP_HAND);
                map.put(GameAction.TARIK_PELATUK, InputTrigger.RIGHT_CLICK);
                map.put(GameAction.FRASA_CEPAT, InputTrigger.DROP);
            }
        }
        return map;
    }

    public static KeybindPreset fromString(String raw) {
        if (raw == null) return PEMULA;
        for (KeybindPreset p : values()) {
            if (p.name().equalsIgnoreCase(raw.trim())) return p;
        }
        return PEMULA;
    }
}
