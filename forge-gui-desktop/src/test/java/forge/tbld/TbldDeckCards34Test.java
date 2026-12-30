package forge.tbld;

import forge.game.card.Card;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** The cards added by card patch 27 (2026-12-30): each card's abilities played in an engine game and checked against its text. */
public class TbldDeckCards34Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Extrapolate the Impossible", "Hovermyr", "Myr Landshaper", "Myr Welder");

    @Test
    public void hovermyr() {
        newGame();
        final Card myr = creature("Hovermyr", me);
        AssertJUnit.assertTrue(current(myr).hasKeyword(Keyword.FLYING) && current(myr).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals(1, current(myr).getNetPower());
        AssertJUnit.assertEquals(2, current(myr).getNetToughness());
    }

    @Test
    public void myrLandshaper() {
        newGame();
        final Card shaper = creature("Myr Landshaper", me);
        final Card land = lands("Forest", 1, opp).get(0);
        activate(shaper, "becomes an artifact", land);
        AssertJUnit.assertTrue("an artifact in addition to a land", current(land).isArtifact() && current(land).isLand());
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("only this turn", current(land).isArtifact());
    }

    @Test
    public void myrWelder() {
        newGame();
        final Card welder = creature("Myr Welder", me);
        final Card silver = grave("Silver Myr", opp);
        AssertJUnit.assertTrue("nothing exiled yet", current(welder).getManaAbilities().isEmpty());
        activate(welder, "Exile target artifact card", silver);
        AssertJUnit.assertTrue(in(silver, ZoneType.Exile));
        AssertJUnit.assertFalse("has the exiled card's ability", current(welder).getManaAbilities().isEmpty());
    }

    @Test
    public void extrapolateTheImpossible() {
        newGame();
        addCardToZone("Ornithopter", me, ZoneType.Sideboard);
        addCardToZone("Memnite", me, ZoneType.Sideboard);
        lands("Swamp", 2, me);
        choices(me).confirm = true;
        choices(me).prefer = x -> true;
        cast(hand("Extrapolate the Impossible", me));
        AssertJUnit.assertEquals("one of the two to hand", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the other stays", 1, count(me, ZoneType.Sideboard));
    }
}
