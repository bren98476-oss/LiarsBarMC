package id.liarsbar.core;

import id.liarsbar.arena.ArenaManager;
import id.liarsbar.cinematic.CinematicDirector;
import id.liarsbar.cinematic.SpeechDirector;
import id.liarsbar.command.LiarsBarCommand;
import id.liarsbar.command.LiarsBarTabCompleter;
import id.liarsbar.game.GameManager;
import id.liarsbar.input.KeybindManager;
import id.liarsbar.listener.ArenaChatAndCommandListener;
import id.liarsbar.listener.PlayerInputListener;
import id.liarsbar.listener.SeatProtectionListener;
import id.liarsbar.listener.SpectatorListener;
import id.liarsbar.listener.VoiceChatHook;
import id.liarsbar.visual.ParticleFX;
import id.liarsbar.visual.SoundFX;
import id.liarsbar.visual.VisibilityService;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class LiarsBarPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private MessageManager messageManager;
    private PlayerStatsManager statsManager;
    private PlayerSnapshotStorage snapshotStorage;
    private ProtocolSupport protocolSupport;
    private VisibilityService visibilityService;
    private KeybindManager keybindManager;
    private SoundFX soundFX;
    private ParticleFX particleFX;
    private VoiceChatHook voiceChatHook;
    private CinematicDirector cinematicDirector;
    private SpeechDirector speechDirector;
    private ArenaManager arenaManager;
    private GameManager gameManager;

    @Override
    public void onEnable() {
        int purged = EntityCleanupUtil.purgeAllOrphanEntities(this);
        if (purged > 0) {
            getLogger().info("Fail-safe cleanup menghapus " + purged + " entitas visual lama.");
        }

        this.configManager = new ConfigManager(this);
        this.messageManager = new MessageManager(this);
        this.statsManager = new PlayerStatsManager(this);
        this.snapshotStorage = new PlayerSnapshotStorage(this);
        this.protocolSupport = new ProtocolSupport(this);
        this.visibilityService = new VisibilityService(this);
        this.keybindManager = new KeybindManager(this);

        this.soundFX = new SoundFX();
        this.particleFX = new ParticleFX();
        this.voiceChatHook = new VoiceChatHook(this);
        this.voiceChatHook.initialize();
        this.cinematicDirector = new CinematicDirector(this);
        this.speechDirector = new SpeechDirector(this);

        this.arenaManager = new ArenaManager(this, configManager);
        this.gameManager = new GameManager(this, arenaManager);
        this.gameManager.startCentralTicker();

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new PlayerInputListener(this, gameManager), this);
        pm.registerEvents(new SeatProtectionListener(this, gameManager), this);
        pm.registerEvents(new SpectatorListener(this, gameManager), this);
        pm.registerEvents(new ArenaChatAndCommandListener(this, gameManager), this);

        PluginCommand cmd = getCommand("liarsbar");
        if (cmd != null) {
            cmd.setExecutor(new LiarsBarCommand(this));
            cmd.setTabCompleter(new LiarsBarTabCompleter(this));
        }

        getLogger().info("Liar's Bar: Grand Table v" + getPluginMeta().getVersion()
                + " aktif di Purpur 1.21.11! (" + arenaManager.getArenaNames().size() + " arena termuat)");
    }

    @Override
    public void onDisable() {
        if (speechDirector != null) speechDirector.stopAll();
        if (gameManager != null) gameManager.shutdownAllGames();
        if (cinematicDirector != null) cinematicDirector.shutdownAll();
        if (arenaManager != null) {
            arenaManager.getVenueBuilder().shutdown();
            arenaManager.saveArenas();
        }
        if (keybindManager != null) keybindManager.saveAll();
        if (statsManager != null) statsManager.save();
        EntityCleanupUtil.purgeAllOrphanEntities(this);
        getLogger().info("Liar's Bar: Grand Table v2.1.0 dinonaktifkan dan seluruh entitas visual telah dibersihkan.");
    }

    public void reloadAllConfigurations() {
        configManager.reload();
        messageManager.reload();
        if (speechDirector != null) speechDirector.reloadSpeech();
        gameManager.syncArenas();
    }

    public void sendConfiguredResourcePack(Player player) {
        String url = configManager.getResourcePackUrl();
        if (player == null || url == null || url.isBlank()) return;
        try {
            URI uri = URI.create(url);
            String sha1Hex = configManager.getResourcePackSha1();
            UUID packUuid = UUID.nameUUIDFromBytes(("liarsbar:" + url).getBytes(StandardCharsets.UTF_8));
            ResourcePackInfo info = (sha1Hex != null && sha1Hex.length() == 40)
                    ? ResourcePackInfo.resourcePackInfo(packUuid, uri, sha1Hex)
                    : ResourcePackInfo.resourcePackInfo().id(packUuid).uri(uri).build();

            ResourcePackRequest request = ResourcePackRequest.resourcePackRequest()
                    .packs(info)
                    .prompt(configManager.getResourcePackPromptComponent())
                    .required(configManager.isResourcePackRequired())
                    .replace(false)
                    .build();
            player.sendResourcePacks(request);
        } catch (Exception ex) {
            getLogger().warning("URL Resource Pack di config.yml tidak valid: " + ex.getMessage());
        }
    }

    public ConfigManager getConfigManager() { return configManager; }
    public MessageManager getMessageManager() { return messageManager; }
    public PlayerStatsManager getStatsManager() { return statsManager; }
    public PlayerSnapshotStorage getSnapshotStorage() { return snapshotStorage; }
    public ProtocolSupport getProtocolSupport() { return protocolSupport; }
    public VisibilityService getVisibilityService() { return visibilityService; }
    public KeybindManager getKeybindManager() { return keybindManager; }
    public SoundFX getSoundFX() { return soundFX; }
    public ParticleFX getParticleFX() { return particleFX; }
    public VoiceChatHook getVoiceChatHook() { return voiceChatHook; }
    public CinematicDirector getCinematicDirector() { return cinematicDirector; }
    public SpeechDirector getSpeechDirector() { return speechDirector; }
    public ArenaManager getArenaManager() { return arenaManager; }
    public GameManager getGameManager() { return gameManager; }
}
