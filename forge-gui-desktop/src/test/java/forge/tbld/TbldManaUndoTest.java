package forge.tbld;

import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Tapping Servant of the Conduit for mana ("T, Pay E: Add one mana of any color") can be undone like tapping a
 * Forest: undoing it untaps the Servant, gives the energy back and takes the mana out of the pool.
 */
public class TbldManaUndoTest extends TbldCardTest {

    @Test
    public void tappingServantOfTheConduitForManaCanBeUndone() {
        newGame();
        final Card servant = enter("Servant of the Conduit", me);
        AssertJUnit.assertEquals("energy", 2, me.getCounters(CounterEnumType.ENERGY));
        servant.setSickness(false);
        mana(servant, null);
        AssertJUnit.assertTrue(current(servant).isTapped());
        AssertJUnit.assertEquals("energy paid", 1, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("mana added", 1, me.getManaPool().totalMana());

        final SpellAbility ability = current(servant).getManaAbilities().get(0);
        AssertJUnit.assertTrue("tapping the Servant for mana can't be undone", ability.isUndoable());
        AssertJUnit.assertTrue("the undo failed", ability.undo());
        AssertJUnit.assertFalse("the Servant is still tapped", current(servant).isTapped());
        AssertJUnit.assertEquals("the energy was not given back", 2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("the mana is still in the pool", 0, me.getManaPool().totalMana());
    }

    @Test
    public void tappingAForestForManaCanBeUndone() {
        newGame();
        final Card forest = lands("Forest", 1, me).get(0);
        mana(forest, null);
        final SpellAbility ability = current(forest).getManaAbilities().get(0);
        AssertJUnit.assertTrue(ability.isUndoable());
        AssertJUnit.assertTrue(ability.undo());
        AssertJUnit.assertFalse(current(forest).isTapped());
    }
}
