package forge.tbld.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import forge.game.card.Card;
import forge.game.tbld.TbldEmblems;
import forge.game.zone.ZoneType;
import forge.tbld.TbldCardTest;
import java.util.List;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * A card in exile that comes back or can still be used is marked, so the client can show it (Brett, 2026-11-28): a rebound card
 * says what will happen to it at the upkeep, a foretold card says it is foretold.
 */
public class TbldExileMarksTest extends TbldCardTest {

    private static boolean has(final JsonArray marks, final String kind, final String labelPart) {
        for (final JsonElement e : marks) {
            if (kind.equals(e.getAsJsonObject().get("kind").getAsString()) && e.getAsJsonObject().get("label").getAsString().contains(labelPart)) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void aReboundCardInExileSaysItIsCastAtTheUpkeep() {
        newGame();
        final Card target = creature("Woolly Thoctar", me);
        lands("Plains", 1, me);
        final Card maneuver = hand("Artful Maneuver", me); // Rebound
        cast(maneuver, target);
        final Card exiled = me.getCardsIn(ZoneType.Exile).getFirst();
        AssertJUnit.assertEquals("Artful Maneuver", exiled.getName());
        final JsonArray marks = ExileMarks.of(exiled);
        AssertJUnit.assertTrue("a rebound card in exile isn't marked: " + marks, has(marks, "rebound", "upkeep"));
        AssertJUnit.assertTrue("not held by Rebounding Cards: " + marks, marks.toString().contains("TBLD%20Rebounding%20Cards"));
    }

    @Test
    public void aForetoldCardIsMarkedAndAPlainExiledCardIsNot() {
        newGame();
        final Card foretold = addCardToZone("Augury Raven", me, ZoneType.Exile);
        foretold.setForetold(true);
        AssertJUnit.assertTrue(has(ExileMarks.of(foretold), "foretold", "foretell cost"));
        final Card plain = addCardToZone("Woolly Thoctar", opp, ZoneType.Exile);
        AssertJUnit.assertEquals("a card that is just gone was marked", 0, ExileMarks.of(plain).size());
    }

    /**
     * Hovering a foretold card of yours shows the real card, so its real face needs a picture; the face-down card has none
     * (Brett, 2026-11-28: "no image for Augury Raven").
     */
    @Test
    public void aForetoldCardsRealFaceHasItsPicture() {
        newGame();
        final Card raven = addCardToZone("Augury Raven", me, ZoneType.Exile);
        raven.setForetold(true);
        raven.turnFaceDown(true);
        final forge.game.card.CardView view = raven.getView();
        AssertJUnit.assertTrue("the card isn't face down", view.isFaceDown());
        AssertJUnit.assertNull("the face-down card has a picture", BrowserSeat.imageUrl(view, view.getCurrentState()));
        AssertJUnit.assertNotNull("a foretold card has no real face to show", view.getAlternateState());
        final String real = BrowserSeat.imageUrl(view, view.getAlternateState(), true);
        AssertJUnit.assertTrue("the real face has no picture: " + real, real != null && real.contains("Augury"));
    }

    /** The other player sees that a face-down card in exile is foretold, and nothing about what it is (Brett, 2026-11-28). */
    @Test
    public void theOpponentSeesThatAFaceDownCardIsForetoldButNotWhatItIs() {
        newGame();
        final Card raven = addCardToZone("Augury Raven", me, ZoneType.Exile);
        raven.setForetold(true);
        raven.turnFaceDown(true);
        final JsonArray marks = ExileMarks.publicOf(raven.getView());
        AssertJUnit.assertTrue("the foretold status isn't shown: " + marks, has(marks, "foretold", "foretell cost"));
        AssertJUnit.assertFalse("the card's name leaks: " + marks, marks.toString().contains("Augury"));
        final Card plain = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        plain.turnFaceDown(true);
        AssertJUnit.assertEquals("a face-down card that isn't foretold was marked", 0, ExileMarks.publicOf(plain.getView()).size());
    }

    /**
     * A card exiled with a permanent that is still on the battlefield (Lazav's) is linked to it, so the client can show it small
     * behind that permanent; when the permanent is gone it is exiled like any other card (Brett, 2026-11-28).
     */
    @Test
    public void aCardExiledWithAPermanentIsLinkedToItWhileItStaysOnTheBattlefield() {
        newGame();
        final Card lazav = creature("Lazav Wearer of Faces", me);
        final Card victim = grave("Woolly Thoctar", opp);
        choices(me).targets = List.of(victim);
        attack(me, null, lazav);
        final Card exiled = opp.getCardsIn(ZoneType.Exile).getFirst();
        AssertJUnit.assertEquals("Woolly Thoctar", exiled.getName());
        AssertJUnit.assertNotNull("not linked to Lazav", ExileMarks.host(exiled));
        AssertJUnit.assertEquals(lazav.getId(), ExileMarks.host(exiled).getId());
        AssertJUnit.assertTrue("not marked: " + ExileMarks.of(exiled), has(ExileMarks.of(exiled), "exiledwith", "Lazav"));
        kill(lazav);
        AssertJUnit.assertTrue("Lazav is still on the battlefield", in(lazav, ZoneType.Graveyard));
        AssertJUnit.assertNull("still linked to a permanent that is gone", ExileMarks.host(exiled));
        AssertJUnit.assertEquals("still marked", 0, ExileMarks.of(exiled).size());
    }

    /** A card the Player One emblem exiled isn't marked or linked: being exiled that way means nothing (Brett, 2026-11-28). */
    @Test
    public void aCardExiledByThePlayerOneEmblemIsNotMarked() {
        newGame();
        final Card emblem = TbldEmblems.give(game, me, 0);
        lands("Plains", 3, me);
        library(me, "Plains", "Plains");
        final Card kept = hand("Woolly Thoctar", me);
        choices(me).prefer = c -> c instanceof Card card && card.getName().equals("Woolly Thoctar");
        activate(emblem, "Draw two");
        final List<Card> exile = me.getCardsIn(ZoneType.Exile).stream().filter(c -> !c.isEmblem()).toList();
        AssertJUnit.assertEquals("what the emblem exiled: " + exile, 1, exile.size());
        AssertJUnit.assertEquals(kept.getName(), exile.get(0).getName());
        AssertJUnit.assertNotNull("the card wasn't exiled with the emblem, so this test says nothing", exile.get(0).getExiledWith());
        AssertJUnit.assertNull("linked to the emblem", ExileMarks.host(exile.get(0)));
        AssertJUnit.assertEquals("marked: " + ExileMarks.of(exile.get(0)), 0, ExileMarks.of(exile.get(0)).size());
    }

    /** Rosy Oldwood's exile has nothing to do with Rosy afterwards, so the exiled card isn't shown linked to her (Brett, 2026-12-01). */
    @Test
    public void aCardExiledByAPermanentThatNeverRefersToItIsNotLinked() {
        newGame();
        final Card rosy = addCardToZone("Rosy Oldwood", me, ZoneType.Battlefield);
        final Card victim = addCardToZone("Woolly Thoctar", opp, ZoneType.Exile);
        victim.setExiledWith(rosy);
        AssertJUnit.assertNull("linked to a permanent whose text never mentions the card", ExileMarks.host(victim));
        AssertJUnit.assertEquals(0, ExileMarks.of(victim).size());
    }

    /** A permanent that lets you cast a card from exile stands for it, although it didn't exile it (Emrakul's; Brett, 2026-12-01). */
    @Test
    public void aCardYouMayCastFromExileIsLinkedToThePermanentThatLetsYou() {
        newGame();
        final Card emrakul = addCardToZone("Emrakul Unfathomable Will", me, ZoneType.Battlefield);
        final Card spell = addCardToZone("Woolly Thoctar", opp, ZoneType.Exile);
        final Card land = addCardToZone("Plains", opp, ZoneType.Exile);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertNotNull("not linked to Emrakul", ExileMarks.host(spell));
        AssertJUnit.assertEquals(emrakul.getId(), ExileMarks.host(spell).getId());
        AssertJUnit.assertNull("a land that can't be cast floats", ExileMarks.host(land));
    }

    private static String holderOf(final JsonArray marks) {
        for (final JsonElement e : marks) {
            if (e.getAsJsonObject().has("holder")) {
                return e.getAsJsonObject().get("holder").getAsString()
                        + (e.getAsJsonObject().has("holderImg") ? " " + e.getAsJsonObject().get("holderImg").getAsString() : "");
            }
        }
        return null;
    }

    /**
     * Any exiled card that isn't simply gone is held in play by a holder card of its kind when no permanent holds it, with
     * Brett's picture for it where there is one (2026-12-11).
     */
    @Test
    public void exiledCardsThatArentGoneNameTheirHolderCard() {
        newGame();
        final Card uploaded = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        uploaded.setUploaded(true);
        AssertJUnit.assertEquals("Uploaded Cards /pics/TBLD%20Uploaded%20Cards.jpg", holderOf(ExileMarks.of(uploaded)));
        final Card journeyed = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        journeyed.setJourneyed(true);
        AssertJUnit.assertTrue(has(ExileMarks.of(journeyed), "journeyed", "combat damage"));
        AssertJUnit.assertEquals("Journeyed Cards /pics/TBLD%20Journeyed%20Cards.jpg", holderOf(ExileMarks.of(journeyed)));
        final Card foretold = addCardToZone("Augury Raven", me, ZoneType.Exile);
        foretold.setForetold(true);
        AssertJUnit.assertEquals("Foretell Cards /pics/TBLD%20Foretell%20Cards.jpg", holderOf(ExileMarks.of(foretold)));
        foretold.turnFaceDown(true);
        AssertJUnit.assertEquals("the opponent's view of a face-down foretold card has no holder", "Foretell Cards /pics/TBLD%20Foretell%20Cards.jpg",
                holderOf(ExileMarks.publicOf(foretold.getView())));
        final Card plain = addCardToZone("Woolly Thoctar", opp, ZoneType.Exile);
        AssertJUnit.assertNull("a card that is just gone has a holder", holderOf(ExileMarks.of(plain)));
    }

    /** What Tribunal Hierarch exiles is held by its own holder card, not by the Hierarch (Brett, 2026-12-12). */
    @Test
    public void whatTribunalHierarchExilesIsHeldByItsHolderCard() {
        newGame();
        final Card target = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(target);
        lands("Plains", 5, me);
        final Card hierarch = addCardToZone("Tribunal Hierarch", me, ZoneType.Hand);
        cast(hierarch);
        final Card exiled = opp.getCardsIn(ZoneType.Exile).getFirst();
        AssertJUnit.assertEquals("Woolly Thoctar", exiled.getName());
        AssertJUnit.assertNull("attached to the Hierarch", ExileMarks.host(exiled));
        AssertJUnit.assertEquals("Tribunal Hierarch Exile /pics/TBLD%20Tribunal%20Hierarch%20Exile.jpg", holderOf(ExileMarks.of(exiled)));
    }

    /** The Auto button never sacrifices Outpost Treefort for its mana (Brett, 2026-12-01). */
    @Test
    public void autoPaymentDoesNotUseTheTreeforttSacrificeAbility() {
        newGame();
        final Card fort = addCardToZone("Outpost Treefort", me, ZoneType.Battlefield);
        AssertJUnit.assertEquals(2, forge.ai.ComputerUtilMana.getAIPlayableMana(fort).size());
        final int under = forge.ai.ComputerUtilMana.sparingPersonsEmblems(() -> forge.ai.ComputerUtilMana.getAIPlayableMana(fort).size());
        AssertJUnit.assertEquals(1, under);
    }

    /** Any sacrifice mana ability is skipped by Auto, not only Treefort's; the card's plain mana ability stays. */
    @Test
    public void autoPaymentSkipsAnyOtherSacrificeManaAbility() {
        newGame();
        final Card hold = addCardToZone("Bleak Hold", me, ZoneType.Battlefield);
        AssertJUnit.assertEquals(2, forge.ai.ComputerUtilMana.getAIPlayableMana(hold).size());
        final java.util.List<forge.game.spellability.SpellAbility> kept = forge.ai.ComputerUtilMana.sparingPersonsEmblems(() -> forge.ai.ComputerUtilMana.getAIPlayableMana(hold));
        AssertJUnit.assertEquals(1, kept.size());
        AssertJUnit.assertTrue(kept.get(0).getPayCosts().getCostParts().stream().noneMatch(p -> p instanceof forge.game.cost.CostSacrifice));
    }

    /** The Auto button never discards or exiles cards from the hand for mana (Mox Bismuth, 2026-12-12). */
    @Test
    public void autoPaymentSkipsManaAbilitiesThatExileOrDiscardFromHand() {
        newGame();
        final Card mox = addCardToZone("Mox Bismuth", me, ZoneType.Battlefield);
        AssertJUnit.assertEquals(1, forge.ai.ComputerUtilMana.getAIPlayableMana(mox).size());
        AssertJUnit.assertTrue(forge.ai.ComputerUtilMana.sparingPersonsEmblems(() -> forge.ai.ComputerUtilMana.getAIPlayableMana(mox)).isEmpty());
    }
}
