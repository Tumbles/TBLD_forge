package forge.tbld;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

public class TbldFirstLandTest extends AITest {

    /** The first land a player plays in their first turn enters tapped; later lands don't. */
    @Test
    public void firstLandOfTheFirstTurnEntersTapped() {
        final Game game = initAndCreateGame();
        game.getRules().setTbldFirstLandEntersTapped(true);
        final Player p = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, p);
        while (p.getTurn() < 1) {
            p.incrementTurn();
        }
        p.resetLandsPlayedThisTurn();
        AssertJUnit.assertTrue("first land of the first turn", play(p, "Mountain").isTapped());
        p.addMaxLandPlays(game.getNextTimestamp(), 1); // an extra land drop
        AssertJUnit.assertFalse("second land of the first turn", play(p, "Mountain").isTapped());
        p.incrementTurn();
        p.resetLandsPlayedThisTurn();
        AssertJUnit.assertFalse("first land of the second turn", play(p, "Mountain").isTapped());

        // Without the TBLD rule, the first land enters untapped
        final Game plain = initAndCreateGame();
        final Player q = plain.getPlayers().get(1);
        plain.getPhaseHandler().devModeSet(PhaseType.MAIN1, q);
        while (q.getTurn() < 1) {
            q.incrementTurn();
        }
        q.resetLandsPlayedThisTurn();
        AssertJUnit.assertFalse("first land without the TBLD rule", play(q, "Mountain").isTapped());
    }

    private Card play(final Player p, final String land) {
        final Card c = addCardToZone(land, p, ZoneType.Hand);
        final SpellAbility sa = c.getAllPossibleAbilities(p, false).stream()
                .filter(SpellAbility::isLandAbility).findFirst().orElseThrow();
        return p.playLand(c, sa);
    }
}
