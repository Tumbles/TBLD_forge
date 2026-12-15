package forge.tbld;

import forge.game.card.Card;
import forge.game.undo.UndoManager;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Brett tapped Myr Galvanizer for mana (a Silver Myr gives every Myr "T: Add U") and was not offered Undo: the
 * snapshot taken before each priority prompt must let him take the tap back like any other mana tap.
 */
public class TbldMyrManaUndoTest extends TbldCardTest {

    @Test
    public void tappingAMyrForTheGrantedManaCanBeUndone() {
        newGame();
        final Card silver = creature("Silver Myr", me);
        final Card galvanizer = creature("Myr Galvanizer", me);
        final UndoManager undo = game.getUndoManager();
        undo.checkpoint(game, me);                       // the priority prompt before the tap

        mana(galvanizer, "Add {U}");
        AssertJUnit.assertTrue(current(galvanizer).isTapped());
        AssertJUnit.assertEquals("mana added", 1, me.getManaPool().totalMana());

        undo.checkpoint(game, me);                       // the priority prompt after it
        AssertJUnit.assertTrue("no undo offered after the tap: " + undo.whyNot(), undo.canUndo(me));
        AssertJUnit.assertTrue("undo failed", undo.undo(game));
        AssertJUnit.assertFalse("the Myr is still tapped", current(galvanizer).isTapped());
        AssertJUnit.assertEquals("the mana is still in the pool", 0, me.getManaPool().totalMana());
        AssertJUnit.assertNotNull(silver);
    }
}
