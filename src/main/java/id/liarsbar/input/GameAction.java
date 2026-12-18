package id.liarsbar.input;

/**
 * Daftar aksi gameplay yang dapat dipetakan ke input Minecraft bawaan per pemain.
 */
public enum GameAction {
    PILIH_KARTU("Pilih Kartu", ActionContext.TURN),
    LEMPAR_KARTU("Lempar Kartu", ActionContext.TURN),
    TUDUH_BOHONG("Tuduh Bohong", ActionContext.TURN),
    TARIK_PELATUK("Tarik Pelatuk", ActionContext.TRIGGER),
    FRASA_CEPAT("Frasa Cepat", ActionContext.GLOBAL);

    public enum ActionContext {
        TURN,
        TRIGGER,
        GLOBAL
    }

    private final String displayName;
    private final ActionContext context;

    GameAction(String displayName, ActionContext context) {
        this.displayName = displayName;
        this.context = context;
    }

    public String getDisplayName() { return displayName; }
    public ActionContext getContext() { return context; }

    /**
     * Mengecek apakah dua aksi bisa bertabrakan pada konteks yang sama.
     * Konteks GLOBAL (seperti FRASA_CEPAT) dapat bertabrakan dengan TURN maupun TRIGGER.
     */
    public boolean conflictsInContextWith(GameAction other) {
        if (other == null || other == this) return false;
        return this.context == other.context
                || this.context == ActionContext.GLOBAL
                || other.context == ActionContext.GLOBAL;
    }
}
