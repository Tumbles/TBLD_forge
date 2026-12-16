package forge.tbld;

import com.google.gson.JsonObject;
import forge.ai.AvailableActions;
import forge.game.card.Card;
import forge.tbld.server.BrowserSeat;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;

/** Measures (prints, asserts nothing) what the engine does between a mana tap and the next prompt on a crowded board. */
public class TbldTapCostMeasureTest extends TbldCardTest {
    @Test
    public void measure() {
        newGame();
        lands("Mountain", 25, me);
        lands("Island", 15, me);
        for (int i = 0; i < 10; i++) creature("Greenweaver Druid", me);
        for (int i = 0; i < 10; i++) creature("Carrion Feeder", me);
        final List<Card> hand = new ArrayList<>();
        for (final String n : new String[] {"Searing Touch", "Ornithopter", "Confound", "Broken Angel", "Curious Inquiry", "Shock", "Lava Axe"}) {
            try { hand.add(hand(n, me)); } catch (final RuntimeException e) { System.out.println("skip " + n); }
        }
        for (int round = 0; round < 6; round++) {
            long t0 = System.nanoTime();
            final int n = AvailableActions.collectActionable(me, 5000).size();
            long t1 = System.nanoTime();
            final JsonObject j = new JsonObject();
            for (final Card c : hand) BrowserSeat.addCastCosts(j, current(c), me.getId());
            long t2 = System.nanoTime();
            int abil = 0;
            for (final Card c : me.getCardsIn(forge.game.zone.ZoneType.Battlefield)) {
                for (final forge.game.spellability.SpellAbility sa : c.getManaAbilities()) { if (sa.canPlay()) abil++; }
            }
            long t3 = System.nanoTime();
            System.out.println("MEASURE round " + round + ": actionable(" + n + ") " + (t1 - t0) / 1_000_000 + " ms; castCosts(hand " + hand.size() + ") "
                    + (t2 - t1) / 1_000_000 + " ms; manaAbilities.canPlay(" + abil + ") " + (t3 - t2) / 1_000_000 + " ms");
        }
    }
}
