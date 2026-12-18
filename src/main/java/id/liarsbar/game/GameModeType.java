package id.liarsbar.game;

/**
 * Jenis tempo dan aturan permainan untuk meja Liar's Bar.
 */
public enum GameModeType {
    /**
     * Mode standar: 1 peluru di silinder sekuensial, timer dinamis normal.
     */
    NORMAL("Normal"),

    /**
     * Mode cepat untuk meja skala besar (>20 pemain):
     * Timer giliran lebih singkat serta opsi Double-Barrel (2 peluru di silinder).
     */
    TURBO("Turbo Chaos");

    private final String displayName;

    GameModeType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static GameModeType fromString(String input) {
        if (input == null) {
            return NORMAL;
        }
        for (GameModeType type : values()) {
            if (type.name().equalsIgnoreCase(input.trim())) {
                return type;
            }
        }
        return NORMAL;
    }
}
