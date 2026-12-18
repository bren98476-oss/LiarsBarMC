package id.liarsbar;

import id.liarsbar.game.BalanceCalculator;
import id.liarsbar.game.BalanceCalculator.MatchBalanceProfile;
import id.liarsbar.game.BalanceCalculator.SimulationResult;
import id.liarsbar.game.GameModeType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BalanceCalculatorTest {

    @Test
    void smallTablePreservesClassicFeel() {
        MatchBalanceProfile p4 = BalanceCalculator.computeProfile(4, GameModeType.NORMAL, 6, true, true, 12);
        assertEquals(20, p4.deckSize());
        assertEquals(6, p4.chambers());
        assertEquals(1, p4.startingBullets());
        assertEquals(2, p4.jokerCount());
        assertEquals(6, p4.suitCountEach());
    }

    @Test
    void thirtyTwoPlayerTableFinishesWithinTargetWindow() {
        SimulationResult sim = BalanceCalculator.simulateMonteCarlo(
                32, 300, GameModeType.NORMAL, 6, true, true, 12, 777L
        );
        assertTrue(sim.averageRounds() >= 30 && sim.averageRounds() <= 80,
                "Rata-rata ronde 32 pemain harus wajar: " + sim.averageRounds());
        assertTrue(sim.estimatedMinutes() >= 15.0 && sim.estimatedMinutes() <= 35.0,
                "Estimasi durasi 32 pemain harus di kisaran 20-30 menit: " + sim.estimatedMinutes());
    }

    @Test
    void turboModeStartsWithTwoBulletsOnLargeTable() {
        MatchBalanceProfile p32 = BalanceCalculator.computeProfile(32, GameModeType.TURBO, 6, true, true, 12);
        assertEquals(3, p32.chambers());
        assertEquals(2, p32.startingBullets());
    }
}
