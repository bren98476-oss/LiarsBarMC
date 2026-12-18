package id.liarsbar;

import id.liarsbar.game.CardType;
import id.liarsbar.game.DeckManager;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class DeckManagerTest {

    @Test
    void fourPlayersMatchesOriginalLiarsBarDeck() {
        List<CardType> deck = DeckManager.createRoundDeck(4, new Random(42L));
        assertEquals(20, deck.size());

        Map<CardType, Integer> counts = new EnumMap<>(CardType.class);
        for (CardType c : deck) counts.merge(c, 1, Integer::sum);

        assertEquals(6, counts.get(CardType.KING));
        assertEquals(6, counts.get(CardType.QUEEN));
        assertEquals(6, counts.get(CardType.ACE));
        assertEquals(2, counts.get(CardType.JOKER));
    }

    @Test
    void largeTablesScaleDeckSizeAndKeepBalancedSuits() {
        for (int players : new int[]{2, 6, 8, 16, 24, 32, 40}) {
            List<CardType> deck = DeckManager.createRoundDeck(players, new Random(123L + players));
            assertEquals(players * 5, deck.size(), "Ukuran dek harus tepat players * 5 untuk " + players + " pemain");

            long kings = deck.stream().filter(c -> c == CardType.KING).count();
            long queens = deck.stream().filter(c -> c == CardType.QUEEN).count();
            long aces = deck.stream().filter(c -> c == CardType.ACE).count();
            long jokers = deck.stream().filter(c -> c == CardType.JOKER).count();

            assertTrue(jokers >= 2, "Minimal 2 Joker");
            long maxSuit = Math.max(kings, Math.max(queens, aces));
            long minSuit = Math.min(kings, Math.min(queens, aces));
            assertTrue((maxSuit - minSuit) <= 1, "Selisih antar suit maksimal 1 kartu");
        }
    }
}
