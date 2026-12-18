package id.liarsbar.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class DeckManager {

    private static final CardType[] TARGET_POOL = {CardType.KING, CardType.QUEEN, CardType.ACE};

    private DeckManager() {}

    public static CardType pickRandomTarget(Random random) {
        return TARGET_POOL[random.nextInt(TARGET_POOL.length)];
    }

    public static List<CardType> createRoundDeck(int alivePlayers, Random random) {
        return createRoundDeck(alivePlayers, 5, random);
    }

    public static List<CardType> createRoundDeck(int alivePlayers, int cardsPerHand, Random random) {
        int players = Math.max(2, alivePlayers);
        int handSize = Math.max(1, cardsPerHand);
        int neededCards = players * handSize;

        List<CardType> deck = new ArrayList<>(neededCards);
        if (players == 4 && handSize == 5) {
            for (int i = 0; i < 6; i++) deck.add(CardType.KING);
            for (int i = 0; i < 6; i++) deck.add(CardType.QUEEN);
            for (int i = 0; i < 6; i++) deck.add(CardType.ACE);
            for (int i = 0; i < 2; i++) deck.add(CardType.JOKER);
            Collections.shuffle(deck, random);
            return deck;
        }

        int jokerCount = Math.max(2, (int) Math.round(neededCards * 0.10));
        if (jokerCount >= neededCards - 3) {
            jokerCount = Math.max(1, neededCards / 5);
        }
        int remaining = neededCards - jokerCount;
        int baseSuitCount = remaining / 3;
        int remainder = remaining % 3;

        List<CardType> suits = new ArrayList<>(List.of(CardType.KING, CardType.QUEEN, CardType.ACE));
        Collections.shuffle(suits, random);
        for (int s = 0; s < 3; s++) {
            int count = baseSuitCount + (s < remainder ? 1 : 0);
            CardType suit = suits.get(s);
            for (int i = 0; i < count; i++) deck.add(suit);
        }
        for (int i = 0; i < jokerCount; i++) deck.add(CardType.JOKER);

        Collections.shuffle(deck, random);
        return deck;
    }
}
