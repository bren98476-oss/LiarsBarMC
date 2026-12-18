package id.liarsbar;

import id.liarsbar.cinematic.CinematicEngine.Easing;
import id.liarsbar.cinematic.EliminationCinematics;
import id.liarsbar.cinematic.WinnerCinematic;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CinematicAndVenueLogicTest {

    @Test
    void easingBoundariesStayAccurate() {
        for (Easing e : Easing.values()) {
            assertEquals(0.0, e.apply(0.0), 1e-6, "Easing " + e + " di t=0 harus 0");
            assertEquals(1.0, e.apply(1.0), 1e-6, "Easing " + e + " di t=1 harus 1");
        }
    }

    @Test
    void eliminationWeightedPickerRespectsZeroWeights() {
        Map<String, Integer> onlySoul = Map.of(
                "CLASSIC_BLAST", 0, "SLOW_MOTION_BURST", 0,
                "CHAIR_KNOCKBACK", 0, "BLACKOUT_LIGHTS", 0, "SOUL_ASCENSION", 100
        );
        for (int i = 0; i < 20; i++) {
            assertEquals(EliminationCinematics.Variation.SOUL_ASCENSION, EliminationCinematics.pickWeighted(onlySoul));
        }
    }

    @Test
    void winnerWeightedPickerRespectsZeroWeights() {
        Map<String, Integer> onlyThrone = Map.of(
                "CONFETTI_FIREWORKS", 0, "GOLDEN_RAIN", 0,
                "FLOATING_CROWN", 0, "ORBIT_GOLD_TEXT", 0, "LIAR_KING_THRONE", 100
        );
        for (int i = 0; i < 20; i++) {
            assertEquals(WinnerCinematic.Variation.LIAR_KING_THRONE, WinnerCinematic.pickWeighted(onlyThrone));
        }
    }
}
