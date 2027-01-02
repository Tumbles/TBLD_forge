package forge.tbld;

import forge.ai.AvailableActions;
import forge.game.card.Card;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * The cards the web client highlights as playable ({@link AvailableActions}) leave out spells and abilities
 * that have no legal target.
 */
public class TbldCastableHighlightTest extends TbldCardTest {

    private boolean highlighted(final Player p, final Card c) {
        return AvailableActions.collectActionable(p, 5000).contains(current(c).getView());
    }

    /** The opponent casts the card from their hand, leaving it on the stack. */
    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    @Test
    public void counterspellNeedsAFittingSpellOnTheStack() {
        newGame();
        lands("Island", 2, me);
        lands("Mountain", 4, opp);
        final Card confound = hand("Confound", me); // counter target spell that targets a permanent
        AssertJUnit.assertFalse("empty stack", highlighted(me, confound));

        oppCasts("Ornithopter");
        AssertJUnit.assertFalse("a spell that targets nothing", highlighted(me, confound));

        resolve();
        final Card feeder = creature("Carrion Feeder", me);
        oppCasts("Searing Touch", me);
        AssertJUnit.assertFalse("a spell that targets a player", highlighted(me, confound));

        resolve();
        oppCasts("Searing Touch", feeder);
        AssertJUnit.assertTrue("a spell that targets a permanent", highlighted(me, confound));
    }

    /** Split Decision was never highlighted against an artifact creature spell, though Mana Leak and Deprive were (Brett, 2027-01-02). */
    @Test
    public void everyCounterspellIsHighlightedAgainstAnyOpposingSpell() {
        newGame();
        lands("Island", 4, me);
        lands("Mountain", 4, opp);
        final Card leak = hand("Mana Leak", me);
        final Card deprive = hand("Deprive", me);
        final Card split = hand("Split Decision", me);
        oppCasts("Ornithopter");
        AssertJUnit.assertTrue("Mana Leak", highlighted(me, leak));
        AssertJUnit.assertTrue("Deprive", highlighted(me, deprive));
        AssertJUnit.assertTrue("Split Decision", highlighted(me, split));
    }

    /** Phyrexian mana can be paid with 2 life, so Broken Angel ({4}{W/P}{W/P}) is playable with four lands (Brett, 2026-12-11). */
    @Test
    public void phyrexianManaCountsLifeAsPayment() {
        newGame();
        lands("Mountain", 4, me);
        final Card angel = hand("Broken Angel", me);
        AssertJUnit.assertTrue("four lands and 20 life", highlighted(me, angel));
        me.setLife(5, null);
        AssertJUnit.assertTrue("5 life pays 4", highlighted(me, angel));
        me.setLife(4, null);
        AssertJUnit.assertFalse("4 life can't pay 4 and live", highlighted(me, angel));
    }

    /** White sources must not be spent on the Phyrexian shards when that leaves the generic part unpaid: four Plains cast Broken Angel with 4 life. */
    @Test
    public void phyrexianShardsTakeLifeWhenWhiteManaIsNeededForGeneric() {
        newGame();
        lands("Plains", 4, me);
        final Card angel = hand("Broken Angel", me);
        AssertJUnit.assertTrue("four Plains and 20 life", highlighted(me, angel));
    }

    /** Spells a "can't cast" static forbids aren't highlighted, others still are (Brett, 2026-12-11, Wealthy Prelate). */
    @Test
    public void spellsThatCantBeCastAreNotHighlighted() {
        newGame();
        lands("Mountain", 4, me);
        final Card touch = hand("Searing Touch", me); // mana value 1
        final Card bird = hand("Ornithopter", me); // mana value 0
        AssertJUnit.assertTrue("before the restriction", highlighted(me, touch));
        final Card prelate = creature("Wealthy Prelate", opp);
        prelate.setChosenNumber(1);
        game.getAction().checkStaticAbilities();
        AssertJUnit.assertFalse("mana value 1 can't be cast", highlighted(me, touch));
        AssertJUnit.assertTrue("mana value 0 still can", highlighted(me, bird));
    }

    @Test
    public void spellNeedsALegalTargetOnTheBattlefield() {
        newGame();
        lands("Island", 1, me);
        final Card inquiry = hand("Curious Inquiry", me); // target creature
        AssertJUnit.assertFalse("no creature to target", highlighted(me, inquiry));

        creature("Carrion Feeder", opp);
        AssertJUnit.assertTrue("a creature to target", highlighted(me, inquiry));
    }

    /** Cards the opponent owns in exile that Emrakul lets its controller cast are highlighted like castable hand cards (Brett, 2026-12-12). */
    @Test
    public void opponentsExiledCardsCastableThroughEmrakulAreHighlighted() {
        newGame();
        creature("Emrakul Unfathomable Will", me);
        final Card bird = addCardToZone("Ornithopter", opp, forge.game.zone.ZoneType.Exile);
        game.getAction().checkStaticAbilities();
        AssertJUnit.assertTrue("castable from exile for free", highlighted(me, bird));
    }
}
