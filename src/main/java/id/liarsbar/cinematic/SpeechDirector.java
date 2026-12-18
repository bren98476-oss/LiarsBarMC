package id.liarsbar.cinematic;

import id.liarsbar.arena.ArenaData;
import id.liarsbar.cinematic.CinematicEngine.Easing;
import id.liarsbar.cinematic.CinematicEngine.Timeline;
import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.input.GameAction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Fase 3.2 — Sutradara Aula Pidato:
 * - Mendudukkan audiens pada kursi aula nyata (ArmorStand invisible) menghadap podium.
 * - Membaca naskah yang dapat diedit dari speech.yml.
 * - Menampilkan teks bertahap ala mesin ketik di atas kepala Owner (TextDisplay) + subtitle (ActionBar/Chat)
 *   dengan keybind terpersonal (<key:...>) bagi setiap audiens.
 * - Mengisolasi voice audiens selama pidato (opsional config), lalu otomatis memicu TutorialSimulation.
 */
public class SpeechDirector {

    private final LiarsBarPlugin plugin;
    private final TutorialSimulation tutorialSimulation;
    private final MiniMessage mm = MiniMessage.miniMessage();

    private YamlConfiguration speechConfig;
    private Timeline activeSpeechTimeline;
    private ArenaData activeArena;
    private List<Player> activeAudience = new ArrayList<>();
    private final List<ArmorStand> auditoriumChairs = new ArrayList<>();

    public SpeechDirector(LiarsBarPlugin plugin) {
        this.plugin = plugin;
        this.tutorialSimulation = new TutorialSimulation(plugin);
        reloadSpeech();
    }

    public final void reloadSpeech() {
        File file = new File(plugin.getDataFolder(), "speech.yml");
        if (!file.exists()) {
            plugin.saveResource("speech.yml", false);
        }
        this.speechConfig = YamlConfiguration.loadConfiguration(file);
    }

    public boolean isAnyActive() {
        return (activeSpeechTimeline != null && !activeSpeechTimeline.isFinished()) || tutorialSimulation.isRunning();
    }

    public void startSpeech(Player owner, ArenaData arena) {
        stopAll();
        reloadSpeech();

        Location podium = arena.getPodiumLocation();
        if (podium == null || podium.getWorld() == null) return;

        World world = podium.getWorld();
        this.activeArena = arena;

        // Kumpulkan seluruh pemain di sekitar/world arena sebagai audiens
        List<Player> audience = new ArrayList<>();
        for (Player p : world.getPlayers()) {
            if (!p.getUniqueId().equals(owner.getUniqueId())) audience.add(p);
        }
        this.activeAudience = audience;

        // Tempatkan owner di podium & dudukkan audiens di kursi aula
        owner.teleport(podium);
        List<Location> seatLocs = arena.getAuditoriumSeatLocations();
        for (int i = 0; i < audience.size(); i++) {
            Player guest = audience.get(i);
            Location seatLoc = (i < seatLocs.size())
                    ? seatLocs.get(i)
                    : podium.clone().add(-4.0 - (i / 5) * 1.6, -1.0, ((i % 5) - 2) * 1.5);
            seatLoc.setDirection(podium.toVector().subtract(seatLoc.toVector()).setY(0));

            ArmorStand chair = (ArmorStand) world.spawnEntity(seatLoc.clone().add(0, -0.55, 0), EntityType.ARMOR_STAND);
            chair.setInvisible(true);
            chair.setMarker(true);
            chair.setGravity(false);
            chair.setInvulnerable(true);
            chair.setSilent(true);
            EntityCleanupUtil.markTemporary(plugin, chair, arena.getName() + "_speech");
            auditoriumChairs.add(chair);

            guest.teleport(seatLoc);
            chair.addPassenger(guest);
        }

        if (plugin.getConfigManager().isMuteAudienceDuringSpeech()) {
            plugin.getVoiceChatHook().enterSpeechMode(owner, audience);
        }

        List<String> lines = speechConfig.getStringList("lines");
        if (lines.isEmpty()) {
            lines = List.of("<gold>Selamat datang di Liar's Bar: Grand Table!");
        }
        final List<String> finalLines = lines;
        boolean autoDemo = speechConfig.getBoolean("auto-start-demo-after-speech", true);

        int charsPerStep = plugin.getConfigManager().getSpeechTypewriterChars();
        int stepInterval = plugin.getConfigManager().getSpeechTypewriterIntervalTicks();
        int holdTicks = plugin.getConfigManager().getSpeechLineHoldTicks();

        // Hitung durasi total timeline
        int[] lineStartTicks = new int[finalLines.size()];
        int[] lineTypeTicks = new int[finalLines.size()];
        int cursor = 10;
        for (int i = 0; i < finalLines.size(); i++) {
            lineStartTicks[i] = cursor;
            String plainStripped = stripTagsForLength(finalLines.get(i));
            int steps = Math.max(8, (int) Math.ceil(plainStripped.length() / (double) charsPerStep));
            lineTypeTicks[i] = steps * stepInterval;
            cursor += lineTypeTicks[i] + holdTicks;
        }
        int totalTicks = cursor + 20;

        CinematicEngine engine = plugin.getCinematicDirector().getEngine();
        Timeline tl = engine.createTimeline("speech_" + arena.getName(), null, totalTicks, true, () -> {
            cleanupSpeechSeatsAndVoice();
            activeSpeechTimeline = null;
            if (autoDemo) {
                List<Player> demoPool = new ArrayList<>(audience);
                if (owner.isOnline()) demoPool.add(owner);
                tutorialSimulation.startDemo(arena, demoPool, null);
            }
        });
        this.activeSpeechTimeline = tl;

        // TextDisplay mesin ketik tepat di atas kepala owner
        TextDisplay headText = tl.track(world.spawn(podium.clone().add(0, 2.55, 0), TextDisplay.class, td -> {
            td.setBillboard(Display.Billboard.CENTER);
            td.setBrightness(new Display.Brightness(15, 15));
            td.setShadowed(true);
            td.setLineWidth(220);
            td.setBackgroundColor(Color.fromARGB(185, 22, 12, 10));
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.text(mm.deserialize(speechConfig.getString("title", "<gold><bold>PIDATO PEMBUKAAN</bold></gold>")));
        }));

        // Pergerakan kamera halus di depan panggung untuk audiens (jika tidak sedang TPS rendah)
        Location camStart = podium.clone().add(-3.8, 1.9, -2.5);
        camStart.setDirection(podium.clone().add(0, 1.5, 0).toVector().subtract(camStart.toVector()));
        Location camEnd = podium.clone().add(-3.8, 1.9, 2.5);
        camEnd.setDirection(podium.clone().add(0, 1.5, 0).toVector().subtract(camEnd.toVector()));
        if (!audience.isEmpty()) {
            tl.attachCameraRig(camStart, audience);
        }

        tl.onCleanup(this::cleanupSpeechSeatsAndVoice);

        tl.onTick(t -> {
            if (!audience.isEmpty()) {
                tl.moveCameraRig(CinematicEngine.lerpLocation(camStart, camEnd, t / (double) totalTicks, Easing.EASE_IN_OUT_CUBIC));
            }
            if (owner.isOnline() && !headText.isDead()) {
                headText.teleport(owner.getLocation().add(0, 2.55, 0));
            }

            // Cari baris pidato aktif
            for (int i = 0; i < finalLines.size(); i++) {
                int start = lineStartTicks[i];
                int end = start + lineTypeTicks[i] + holdTicks;
                if (t >= start && t < end) {
                    int local = t - start;
                    String rawLine = finalLines.get(i);
                    String plainLine = stripTagsForLength(rawLine);

                    if (local <= lineTypeTicks[i] && local % stepInterval == 0) {
                        int shownChars = Math.min(plainLine.length(), ((local / stepInterval) + 1) * charsPerStep);
                        String typedSlice = plainLine.substring(0, shownChars);
                        headText.text(Component.text(typedSlice));
                        if (owner.isOnline()) {
                            world.playSound(owner.getLocation(), Sound.UI_BUTTON_CLICK, 0.35f, 1.5f);
                        }
                    } else if (local == lineTypeTicks[i] + 1) {
                        // Tampilkan teks penuh terformat di atas kepala & subtitle ber-keybind ke tiap audiens
                        String displayForHead = resolveKeysForPlayer(owner, rawLine);
                        headText.text(mm.deserialize(displayForHead));
                        for (Player guest : audience) {
                            if (guest.isOnline()) {
                                Component personal = mm.deserialize(resolveKeysForPlayer(guest, rawLine));
                                guest.sendActionBar(personal);
                                guest.sendMessage(personal);
                            }
                        }
                    }
                    break;
                }
            }
        });

        engine.start(tl);
    }

    public boolean skipSpeech() {
        if (activeSpeechTimeline != null && !activeSpeechTimeline.isFinished()) {
            activeSpeechTimeline.skip();
            return true;
        }
        return false;
    }

    public boolean stopAll() {
        boolean wasActive = isAnyActive();
        if (activeSpeechTimeline != null) {
            activeSpeechTimeline.cancel();
            activeSpeechTimeline = null;
        }
        tutorialSimulation.stop();
        cleanupSpeechSeatsAndVoice();
        return wasActive;
    }

    private void cleanupSpeechSeatsAndVoice() {
        for (ArmorStand chair : auditoriumChairs) {
            if (chair != null && !chair.isDead()) {
                for (var pass : new ArrayList<>(chair.getPassengers())) {
                    chair.removePassenger(pass);
                }
                EntityCleanupUtil.safeRemove(chair);
            }
        }
        auditoriumChairs.clear();
        if (!activeAudience.isEmpty()) {
            plugin.getVoiceChatHook().exitSpeechMode(activeAudience);
            activeAudience.clear();
        }
    }

    private String resolveKeysForPlayer(Player player, String template) {
        return template
                .replace("<key_select>", plugin.getKeybindManager().formatPrompt(player, GameAction.PILIH_KARTU))
                .replace("<key_throw>", plugin.getKeybindManager().formatPrompt(player, GameAction.LEMPAR_KARTU))
                .replace("<key_call>", plugin.getKeybindManager().formatPrompt(player, GameAction.TUDUH_BOHONG))
                .replace("<key_trigger>", plugin.getKeybindManager().formatPrompt(player, GameAction.TARIK_PELATUK));
    }

    private String stripTagsForLength(String raw) {
        return raw.replaceAll("<[^>]+>", "");
    }
}
