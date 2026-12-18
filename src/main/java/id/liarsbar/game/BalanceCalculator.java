package id.liarsbar.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Kalkulator Balance & Simulator Monte Carlo untuk meja 2 hingga 40 pemain.
 */
public final class BalanceCalculator {

    public record MatchBalanceProfile(
            int playerCount,
            int cardsPerHand,
            int deckSize,
            int jokerCount,
            int suitCountEach,
            int chambers,
            int startingBullets,
            boolean suddenDeathEnabled,
            int suddenDeathStartRound,
            int estimatedSecondsPerRound
    ) {}

    public record SimulationResult(
            int playerCount,
            int gamesSimulated,
            double averageRounds,
            int minRounds,
            int maxRounds,
            double estimatedMinutes,
            MatchBalanceProfile profile
    ) {}

    private BalanceCalculator() {}

    public static MatchBalanceProfile computeProfile(
            int playerCount,
            GameModeType mode,
            int requestedChambers,
            boolean autoScaleLargeTables,
            boolean suddenDeathEnabled,
            int suddenDeathStartRound
    ) {
        int players = Math.max(2, Math.min(40, playerCount));
        int cardsPerHand = 5;
        int deckSize = players * cardsPerHand;

        int jokerCount = (players == 4) ? 2 : Math.max(2, (int) Math.round(deckSize * 0.10));
        int suitEach = (players == 4) ? 6 : (deckSize - jokerCount) / 3;

        int chambers = Math.max(2, Math.min(6, requestedChambers));
        int startingBullets = 1;
        int effectiveSdStart = suddenDeathStartRound;

        if (players <= 6) {
            startingBullets = (mode == GameModeType.TURBO && chambers >= 4) ? 2 : 1;
            effectiveSdStart = Math.max(10, suddenDeathStartRound);
        } else if (autoScaleLargeTables) {
            if (players >= 30) {
                chambers = Math.min(chambers, 3);
                startingBullets = (mode == GameModeType.TURBO) ? 2 : 1;
                effectiveSdStart = Math.min(suddenDeathStartRound, 10);
            } else if (players >= 20) {
                chambers = Math.min(chambers, 4);
                startingBullets = (mode == GameModeType.TURBO) ? 2 : 1;
                effectiveSdStart = Math.min(suddenDeathStartRound, 12);
            } else if (players >= 12) {
                chambers = Math.min(chambers, 5);
                startingBullets = (mode == GameModeType.TURBO) ? 2 : 1;
                effectiveSdStart = Math.min(suddenDeathStartRound, 14);
            }
        } else if (mode == GameModeType.TURBO && players >= 16 && chambers >= 3) {
            startingBullets = 2;
        }

        startingBullets = Math.max(1, Math.min(chambers - 1, startingBullets));

        double avgThrowsPerRound = Math.min(4.8, 2.2 + (players * 0.06));
        double secondsPerThrow = (players > 20 ? 4.2 : (players >= 12 ? 5.5 : 7.0)) * (mode == GameModeType.TURBO ? 0.8 : 1.0);
        int estSecPerRound = (int) Math.round(6.0 + (avgThrowsPerRound * secondsPerThrow) + 11.0);

        return new MatchBalanceProfile(
                players, cardsPerHand, deckSize, jokerCount, suitEach,
                chambers, startingBullets, suddenDeathEnabled, effectiveSdStart, estSecPerRound
        );
    }

    public static SimulationResult simulateMonteCarlo(
            int playerCount,
            int gamesCount,
            GameModeType mode,
            int requestedChambers,
            boolean autoScaleLargeTables,
            boolean suddenDeathEnabled,
            int suddenDeathStartRound,
            long seed
    ) {
        int games = Math.max(1, Math.min(5000, gamesCount));
        MatchBalanceProfile profile = computeProfile(
                playerCount, mode, requestedChambers, autoScaleLargeTables, suddenDeathEnabled, suddenDeathStartRound
        );
        Random rng = new Random(seed);

        long totalRounds = 0;
        int minRounds = Integer.MAX_VALUE;
        int maxRounds = 0;

        for (int g = 0; g < games; g++) {
            int rounds = runSingleSimulatedGame(profile, rng);
            totalRounds += rounds;
            if (rounds < minRounds) minRounds = rounds;
            if (rounds > maxRounds) maxRounds = rounds;
        }

        double avgRounds = totalRounds / (double) games;
        double estMinutes = (avgRounds * profile.estimatedSecondsPerRound() * 0.82) / 60.0;

        return new SimulationResult(profile.playerCount(), games, avgRounds, minRounds, maxRounds, estMinutes, profile);
    }

    private static int runSingleSimulatedGame(MatchBalanceProfile profile, Random rng) {
        int n = profile.playerCount();
        int chambers = profile.chambers();
        int[] shots = new int[n];
        boolean[][] bullets = new boolean[n][chambers];
        List<Integer> alive = new ArrayList<>(n);

        for (int i = 0; i < n; i++) {
            alive.add(i);
            placeRandomBullets(bullets[i], profile.startingBullets(), rng);
        }

        int round = 0;
        while (alive.size() > 1 && round < 2000) {
            round++;
            int loserIdx = rng.nextInt(alive.size());
            int loser = alive.get(loserIdx);
            if (profile.suddenDeathEnabled() && round >= profile.suddenDeathStartRound()) {
                addExtraBullet(bullets[loser], shots[loser], rng);
            }
            int slot = shots[loser];
            shots[loser]++;
            if (slot >= chambers || bullets[loser][slot]) {
                alive.remove(loserIdx);
            }
        }
        return round;
    }

    private static void placeRandomBullets(boolean[] cylinder, int count, Random rng) {
        int placed = 0;
        int target = Math.min(cylinder.length, count);
        while (placed < target) {
            int idx = rng.nextInt(cylinder.length);
            if (!cylinder[idx]) {
                cylinder[idx] = true;
                placed++;
            }
        }
    }

    private static void addExtraBullet(boolean[] cylinder, int startSlot, Random rng) {
        List<Integer> empty = new ArrayList<>();
        for (int i = startSlot; i < cylinder.length; i++) {
            if (!cylinder[i]) empty.add(i);
        }
        if (!empty.isEmpty()) {
            cylinder[empty.get(rng.nextInt(empty.size()))] = true;
        }
    }
}
