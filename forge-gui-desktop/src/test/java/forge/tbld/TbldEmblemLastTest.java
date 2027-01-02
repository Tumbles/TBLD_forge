package forge.tbld;

import forge.ai.ComputerUtil;
import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import forge.game.tbld.TbldEmblems;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Brett, 2027-01-02: TumbleBot keeps its one-use Player Two emblem while its lands can pay. */
public class TbldEmblemLastTest extends TbldCardTest {

    @Test
    public void landsPayBeforeThePlayerTwoEmblem() {
        newGame();
        final Card tower = lands("Submerged Tower", 1, me).get(0);
        final Card forest = lands("Forest", 1, me).get(0);
        final Card emblem = TbldEmblems.give(game, me, 1);
        final SpellAbility cast = hand("Myr Galvanizer", me).getFirstSpellAbility();
        cast.setActivatingPlayer(me);
        ComputerUtil.handlePlayingSpellAbility(me, cast, null);
        resolve();
        
        AssertJUnit.assertTrue("the emblem is kept", me.getCardsIn(ZoneType.Command).anyMatch(c -> "Player Two".equals(c.getName())));
        AssertJUnit.assertTrue(tower.isTapped() && forest.isTapped());
    }
}
