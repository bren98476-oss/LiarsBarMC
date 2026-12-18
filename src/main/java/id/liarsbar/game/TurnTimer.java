package id.liarsbar.game;

/**
 * Pengatur hitung mundur waktu giliran berbasis tick terpusat (tanpa BukkitRunnable terpisah).
 */
public class TurnTimer {

    private int totalSeconds = 15;
    private int remainingTicks = 0;
    private boolean active = false;
    private boolean paused = false;

    /**
     * Memulai timer baru untuk satu giliran pemain.
     */
    public void start(int seconds) {
        this.totalSeconds = Math.max(5, seconds);
        this.remainingTicks = this.totalSeconds * 20;
        this.active = true;
        this.paused = false;
    }

    public void stop() {
        this.active = false;
        this.paused = false;
        this.remainingTicks = 0;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public boolean isActive() {
        return active && !paused;
    }

    /**
     * Memajukan waktu 1 tick dari CentralTicker.
     *
     * @return true tepat ketika waktu giliran habis (mencapai 0 tick).
     */
    public boolean tick() {
        if (!active || paused) {
            return false;
        }
        if (remainingTicks > 0) {
            remainingTicks--;
        }
        if (remainingTicks <= 0) {
            active = false;
            return true;
        }
        return false;
    }

    /**
     * Mengecek apakah tick saat ini tepat berada pada detik peringatan (5..1 detik terakhir).
     */
    public boolean isWarningSecondBoundary() {
        if (!active || paused) {
            return false;
        }
        return remainingTicks > 0 && remainingTicks <= 100 && (remainingTicks % 20 == 0);
    }

    public int getRemainingSeconds() {
        return (int) Math.ceil(remainingTicks / 20.0);
    }

    public int getTotalSeconds() {
        return totalSeconds;
    }

    public float getProgressRatio() {
        if (totalSeconds <= 0) {
            return 1.0f;
        }
        float ratio = remainingTicks / (float) (totalSeconds * 20);
        return Math.max(0.0f, Math.min(1.0f, ratio));
    }
}
