package id.liarsbar.visual;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pengelola audio terpusat Liar's Bar dengan dukungan penuh Custom Resource Pack Sounds (sounds.json)
 * serta Automatic Vanilla Fallback bagi pemain yang menolak/belum memuat Resource Pack.
 */
public class SoundFX {

    private final Set<UUID> packLoadedPlayers = ConcurrentHashMap.newKeySet();

    public void markResourcePackLoaded(UUID playerId, boolean loaded) {
        if (loaded) {
            packLoadedPlayers.add(playerId);
        } else {
            packLoadedPlayers.remove(playerId);
        }
    }

    public boolean hasResourcePack(UUID playerId) {
        return packLoadedPlayers.contains(playerId);
    }

    public boolean hasResourcePack(Player player) {
        return player != null && packLoadedPlayers.contains(player.getUniqueId());
    }

    /**
     * Suara membagikan kartu di awal ronde (card_deal).
     */
    public void playCardDeal(Collection<Player> viewers, Location loc, float pitchOffset) {
        float pitch = Math.max(0.7f, Math.min(1.6f, 0.95f + pitchOffset));
        for (Player p : viewers) {
            if (hasResourcePack(p)) {
                p.playSound(loc, "liarsbar:card_deal", SoundCategory.MASTER, 0.9f, pitch);
            } else {
                p.playSound(loc, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.85f, pitch);
            }
        }
    }

    /**
     * Suara memilih/membatalkan kartu di hotbar.
     */
    public void playCardSelect(Player player, boolean selected) {
        float pitch = selected ? 1.35f : 0.95f;
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.7f, pitch);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.35f, selected ? 1.5f : 1.1f);
    }

    /**
     * Suara melempar kartu ke tengah meja (card_throw).
     */
    public void playCardThrow(Collection<Player> viewers, Location loc) {
        for (Player p : viewers) {
            if (hasResourcePack(p)) {
                p.playSound(loc, "liarsbar:card_throw", SoundCategory.MASTER, 1.0f, 1.0f);
            } else {
                p.playSound(loc, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 1.0f, 0.8f);
                p.playSound(loc, Sound.ENTITY_SNOWBALL_THROW, SoundCategory.MASTER, 0.45f, 1.35f);
            }
        }
    }

    /**
     * Suara dramatis gong/sub-bass saat seseorang menekan Call a Liar (call_liar_dramatic).
     */
    public void playCallLiarDramatic(Collection<Player> viewers, Location center) {
        for (Player p : viewers) {
            if (hasResourcePack(p)) {
                p.playSound(center, "liarsbar:call_liar_dramatic", SoundCategory.MASTER, 1.1f, 1.0f);
            } else {
                p.playSound(center, Sound.ENTITY_WITHER_SPAWN, SoundCategory.MASTER, 0.45f, 1.55f);
                p.playSound(center, Sound.BLOCK_BELL_USE, SoundCategory.MASTER, 1.1f, 0.7f);
                p.playSound(center, Sound.ENTITY_WARDEN_SONIC_CHARGE, SoundCategory.MASTER, 0.7f, 0.85f);
            }
        }
    }

    /**
     * Suara saat kartu berputar flip 180 derajat sebelum hasil terlihat (card_flip).
     */
    public void playCardFlipStart(Collection<Player> viewers, Location cardLoc) {
        for (Player p : viewers) {
            if (hasResourcePack(p)) {
                p.playSound(cardLoc, "liarsbar:card_flip", SoundCategory.MASTER, 1.0f, 1.05f);
            } else {
                p.playSound(cardLoc, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 1.0f, 1.25f);
            }
        }
    }

    /**
     * Suara hasil flip kartu JUJUR / JOKER.
     */
    public void playCardRevealHonest(Collection<Player> viewers, Location cardLoc) {
        for (Player p : viewers) {
            p.playSound(cardLoc, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.MASTER, 0.95f, 1.3f);
            p.playSound(cardLoc, Sound.BLOCK_NOTE_BLOCK_CHIME, SoundCategory.MASTER, 1.0f, 1.4f);
        }
    }

    /**
     * Suara hasil flip kartu BOHONG!
     */
    public void playCardRevealLie(Collection<Player> viewers, Location cardLoc) {
        for (Player p : viewers) {
            p.playSound(cardLoc, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.MASTER, 0.55f, 1.15f);
            p.playSound(cardLoc, Sound.BLOCK_ANVIL_LAND, SoundCategory.MASTER, 0.55f, 0.75f);
        }
    }

    /**
     * Suara putaran silinder revolver (revolver_spin).
     */
    public void playRevolverSpinTick(Collection<Player> viewers, Location revolverLoc, float pitch) {
        for (Player p : viewers) {
            if (hasResourcePack(p)) {
                p.playSound(revolverLoc, "liarsbar:revolver_spin", SoundCategory.MASTER, 0.85f, pitch);
            } else {
                p.playSound(revolverLoc, Sound.BLOCK_LEVER_CLICK, SoundCategory.MASTER, 0.75f, pitch);
            }
        }
    }

    /**
     * Suara detak jantung semakin cepat menjelang tarik pelatuk (heartbeat).
     */
    public void playHeartbeat(Collection<Player> viewers, Location victimLoc, float pitch) {
        for (Player p : viewers) {
            if (hasResourcePack(p)) {
                p.playSound(victimLoc, "liarsbar:heartbeat", SoundCategory.MASTER, 1.1f, pitch);
            } else {
                p.playSound(victimLoc, Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.MASTER, 1.2f, pitch);
            }
        }
    }

    /**
     * Suara klik logam kering saat pemain SELAMAT dari Russian Roulette (revolver_click).
     */
    public void playRevolverClickSurvived(Collection<Player> viewers, Location revolverLoc) {
        for (Player p : viewers) {
            if (hasResourcePack(p)) {
                p.playSound(revolverLoc, "liarsbar:revolver_click", SoundCategory.MASTER, 1.2f, 1.0f);
            } else {
                p.playSound(revolverLoc, Sound.BLOCK_DISPENSER_FAIL, SoundCategory.MASTER, 1.3f, 1.45f);
                p.playSound(revolverLoc, Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.8f, 1.8f);
            }
        }
    }

    /**
     * Suara letusan tembakan saat peluru meledak di Russian Roulette (revolver_bang).
     */
    public void playRevolverBang(Collection<Player> viewers, Location revolverLoc) {
        for (Player p : viewers) {
            if (hasResourcePack(p)) {
                p.playSound(revolverLoc, "liarsbar:revolver_bang", SoundCategory.MASTER, 1.4f, 1.0f);
            } else {
                p.playSound(revolverLoc, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.MASTER, 1.2f, 1.25f);
                p.playSound(revolverLoc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.MASTER, 0.75f, 1.35f);
            }
        }
    }

    /**
     * Suara atmosfer intro ruang bar (bar_ambience).
     */
    public void playBarIntroAmbience(Collection<Player> viewers, Location center) {
        for (Player p : viewers) {
            if (hasResourcePack(p)) {
                p.playSound(center, "liarsbar:bar_ambience", SoundCategory.MASTER, 0.9f, 1.0f);
            } else {
                p.playSound(center, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 1.0f, 0.6f);
                p.playSound(center, Sound.BLOCK_CAMPFIRE_CRACKLE, SoundCategory.MASTER, 0.8f, 0.85f);
            }
        }
    }

    /**
     * Suara fanfare kemenangan juara terakhir (victory_fanfare).
     */
    public void playVictoryFanfare(Collection<Player> viewers, Location center) {
        for (Player p : viewers) {
            if (hasResourcePack(p)) {
                p.playSound(center, "liarsbar:victory_fanfare", SoundCategory.MASTER, 1.2f, 1.0f);
            } else {
                p.playSound(center, Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 1.1f, 1.0f);
            }
        }
    }

    public void playTurnAlert(Player activePlayer) {
        activePlayer.playSound(activePlayer.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, SoundCategory.MASTER, 1.0f, 1.5f);
    }

    public void playTimerTick(Player target, boolean urgent) {
        target.playSound(
                target.getLocation(),
                urgent ? Sound.BLOCK_NOTE_BLOCK_HAT : Sound.UI_BUTTON_CLICK,
                SoundCategory.MASTER,
                urgent ? 0.9f : 0.5f,
                urgent ? 1.75f : 1.3f
        );
    }
}
