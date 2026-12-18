package id.liarsbar.visual;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

/**
 * Pusat efek partikel sinematik & atmosfer Liar's Bar.
 * Disesuaikan penuh dengan tipe data Particle Purpur/Paper 1.21.11 (termasuk Particle.FLASH ber-Color)
 * serta dilengkapi penghematan kepadatan otomatis untuk meja >20 pemain.
 */
public class ParticleFX {

    private final Particle.DustOptions redDust = new Particle.DustOptions(Color.fromRGB(220, 20, 35), 1.45f);
    private final Particle.DustOptions goldDust = new Particle.DustOptions(Color.fromRGB(255, 205, 55), 1.25f);
    private final Particle.DustTransition crimsonTransition = new Particle.DustTransition(
            Color.fromRGB(255, 30, 30),
            Color.fromRGB(45, 0, 0),
            1.6f
    );
    private final Particle.DustTransition spotlightTransition = new Particle.DustTransition(
            Color.fromRGB(255, 225, 130),
            Color.fromRGB(180, 110, 30),
            1.15f
    );
    private final BlockData redstoneBloodBlock = Material.REDSTONE_BLOCK.createBlockData();

    /**
     * Atmosfer ruang bar: asap tipis di bawah lampu gantung & cahaya lentera meja (hemat klien di 20+ pemain).
     */
    public void spawnBarAmbience(Location tableCenter, double tableRadius, boolean highPlayerOptimization) {
        World world = tableCenter.getWorld();
        if (world == null) return;

        // Asap tipis melayang perlahan di bawah lampu gantung tengah
        world.spawnParticle(
                Particle.CAMPFIRE_COSY_SMOKE,
                tableCenter.getX(),
                tableCenter.getY() + 2.35,
                tableCenter.getZ(),
                1,
                0.35, 0.15, 0.35,
                0.003
        );

        if (!highPlayerOptimization) {
            world.spawnParticle(
                    Particle.END_ROD,
                    tableCenter.getX(),
                    tableCenter.getY() + 2.75,
                    tableCenter.getZ(),
                    1,
                    tableRadius * 0.35, 0.25, tableRadius * 0.35,
                    0.005
            );
            world.spawnParticle(
                    Particle.SMALL_FLAME,
                    tableCenter.getX(),
                    tableCenter.getY() + 2.9,
                    tableCenter.getZ(),
                    1,
                    0.25, 0.1, 0.25,
                    0.001
            );
        }
    }

    /**
     * Efek halus ketika kartu mendarat di atas karpet meja.
     */
    public void spawnCardLand(Location landLocation) {
        World world = landLocation.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.CRIT, landLocation.clone().add(0, 0.08, 0), 6, 0.12, 0.04, 0.12, 0.03);
    }

    /**
     * Cincin gelombang kejut partikel DUST merah meluas dari tengah meja saat Call a Liar.
     */
    public void spawnCallLiarShockwaveRing(Location center, double radius, boolean highScale) {
        World world = center.getWorld();
        if (world == null) return;

        int points = highScale ? 24 : 36;
        double y = center.getY() + 0.18;
        for (int i = 0; i < points; i++) {
            double angle = (2.0 * Math.PI * i) / points;
            double x = center.getX() + radius * Math.cos(angle);
            double z = center.getZ() + radius * Math.sin(angle);
            world.spawnParticle(Particle.DUST, x, y, z, 1, 0.04, 0.02, 0.04, 0.0, redDust);
        }
    }

    /**
     * Efek kartu terbuka dan terbukti JUJUR / JOKER.
     */
    public void spawnCardRevealHonest(Location cardLoc) {
        World world = cardLoc.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.HAPPY_VILLAGER, cardLoc, 12, 0.22, 0.22, 0.22, 0.02);
        world.spawnParticle(Particle.WAX_ON, cardLoc, 10, 0.18, 0.25, 0.18, 0.03);
        world.spawnParticle(Particle.DUST, cardLoc, 8, 0.18, 0.18, 0.18, 0.0, goldDust);
    }

    /**
     * Efek kartu terbuka dan ketahuan BOHONG.
     */
    public void spawnCardRevealLie(Location cardLoc) {
        World world = cardLoc.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.CRIMSON_SPORE, cardLoc, 22, 0.25, 0.3, 0.25, 0.05);
        world.spawnParticle(Particle.DUST_COLOR_TRANSITION, cardLoc, 16, 0.22, 0.22, 0.22, 0.0, crimsonTransition);
        world.spawnParticle(Particle.SONIC_BOOM, cardLoc, 1, 0, 0, 0, 0);
    }

    /**
     * Sorotan vertikal cahaya dramatis dari langit-langit ke kepala pemain yang dihukum Russian Roulette.
     */
    public void spawnPunishmentSpotlightBeam(Location headLoc, boolean crimsonTone) {
        World world = headLoc.getWorld();
        if (world == null) return;
        Particle.DustTransition transition = crimsonTone ? crimsonTransition : spotlightTransition;
        for (double dy = 0.4; dy <= 2.8; dy += 0.45) {
            world.spawnParticle(
                    Particle.DUST_COLOR_TRANSITION,
                    headLoc.getX(),
                    headLoc.getY() + dy,
                    headLoc.getZ(),
                    2,
                    0.12, 0.08, 0.12,
                    0.0,
                    transition
            );
        }
    }

    /**
     * Efek pemain SELAMAT saat menarik pelatuk revolver (asap tipis & percikan totem).
     */
    public void spawnRouletteSurvived(Location muzzleLoc) {
        World world = muzzleLoc.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.SMOKE, muzzleLoc, 10, 0.08, 0.08, 0.08, 0.02);
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, muzzleLoc, 8, 0.18, 0.2, 0.18, 0.08);
    }

    /**
     * Efek pemain TERTEMBAK saat Russian Roulette (FLASH 1.21.11 ber-Color + Explosion + Redstone Shatter).
     */
    public void spawnEliminationBurst(Location targetHeadLoc) {
        World world = targetHeadLoc.getWorld();
        if (world == null) return;

        // Di Paper/Purpur 1.21.11, Particle.FLASH wajib menerima objek org.bukkit.Color sebagai data
        world.spawnParticle(Particle.FLASH, targetHeadLoc, 1, 0, 0, 0, 0, Color.fromRGB(255, 210, 130));
        world.spawnParticle(Particle.EXPLOSION, targetHeadLoc, 2, 0.15, 0.15, 0.15, 0.01);
        world.spawnParticle(Particle.SMOKE, targetHeadLoc, 25, 0.25, 0.25, 0.25, 0.05);
        world.spawnParticle(Particle.BLOCK, targetHeadLoc, 32, 0.25, 0.3, 0.25, 0.08, redstoneBloodBlock);
        world.spawnParticle(Particle.DUST_COLOR_TRANSITION, targetHeadLoc, 20, 0.3, 0.3, 0.3, 0.0, crimsonTransition);
    }

    /**
     * Efek kilau emas di sekitar juara utama meja Liar's Bar.
     */
    public void spawnWinnerGoldenAura(Location winnerLoc) {
        World world = winnerLoc.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, winnerLoc.clone().add(0, 1.2, 0), 14, 0.45, 0.6, 0.45, 0.12);
        world.spawnParticle(Particle.WAX_ON, winnerLoc.clone().add(0, 1.0, 0), 8, 0.4, 0.5, 0.4, 0.03);
        world.spawnParticle(Particle.DUST, winnerLoc.clone().add(0, 1.8, 0), 6, 0.35, 0.3, 0.35, 0.0, goldDust);
    }
}
