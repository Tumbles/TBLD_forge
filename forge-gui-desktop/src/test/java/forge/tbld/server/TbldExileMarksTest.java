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
                        + (e.getAsJsonObject().has("holderImg") ? " " + e.getAsJsonObject().get("holderImg").getAsString()
                        // Brett's cropped marker ("TBLD <holder> Marker_<Artist>.png") stands in for the holder's card picture, ".jpg"
                        .replaceAll("%20Marker(_.*)?\\.(png|jpg)$", "").replaceAll("\\.jpg$", "") : "");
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
        AssertJUnit.assertEquals("Uploaded Cards /pics/TBLD%20Uploaded%20Cards", holderOf(ExileMarks.of(uploaded)));
        final Card journeyed = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        journeyed.setJourneyed(true);
        AssertJUnit.assertTrue(has(ExileMarks.of(journeyed), "journeyed", "combat damage"));
        AssertJUnit.assertEquals("Journeyed Cards /pics/TBLD%20Journeyed%20Cards", holderOf(ExileMarks.of(journeyed)));
        final Card foretold = addCardToZone("Augury Raven", me, ZoneType.Exile);
        foretold.setForetold(true);
        AssertJUnit.assertEquals("Foretold Cards /pics/TBLD%20Foretold%20Cards", holderOf(ExileMarks.of(foretold)));
        foretold.turnFaceDown(true);
        AssertJUnit.assertEquals("the opponent's view of a face-down foretold card has no holder", "Foretold Cards /pics/TBLD%20Foretold%20Cards",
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
        AssertJUnit.assertEquals("Exiled Until No Creatures /pics/TBLD%20Exiled%20Until%20No%20Creatures", holderOf(ExileMarks.of(exiled)));
    }

    /**
     * Cards exiled until a permanent leaves play are shown with that permanent, like Emrakul's (Brett, 2026-12-12: Armistice
     * Angel). They go back when it leaves, so nothing is left to show.
     */
    @Test
    public void cardsExiledUntilAPermanentLeavesPlayAreAttachedToIt() {
        newGame();
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card angel = enter("Armistice Angel", me);
        AssertJUnit.assertTrue("not exiled: " + mine, mine.isInZone(ZoneType.Exile) || me.getCardsIn(ZoneType.Exile).size() == 1);
        final Card exiledMine = me.getCardsIn(ZoneType.Exile).getFirst();
        final Card exiledTheirs = opp.getCardsIn(ZoneType.Exile).getFirst();
        for (final Card c : List.of(exiledMine, exiledTheirs)) {
            AssertJUnit.assertNotNull(c + " is not attached to the Angel", ExileMarks.host(c));
            AssertJUnit.assertEquals(angel.getId(), ExileMarks.host(c).getId());
            AssertJUnit.assertTrue("not marked: " + ExileMarks.of(c), has(ExileMarks.of(c), "exiledwith", "returns when Armistice Angel leaves play"));
            AssertJUnit.assertNull("also held by a holder card", holderOf(ExileMarks.of(c)));
        }
        kill(angel);
        AssertJUnit.assertEquals("they didn't come back", 0, me.getCardsIn(ZoneType.Exile).size() + opp.getCardsIn(ZoneType.Exile).size());
    }

    @Test
    public void aCardBanishingLightHoldsIsAttachedToIt() {
        newGame();
        final Card target = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(target);
        final Card light = enter("Banishing Light", me);
        final Card exiled = opp.getCardsIn(ZoneType.Exile).getFirst();
        AssertJUnit.assertNotNull("not attached to Banishing Light", ExileMarks.host(exiled));
        AssertJUnit.assertEquals(light.getId(), ExileMarks.host(exiled).getId());
    }

    /** A card a permanent searched up face down and keeps for later (Blossoming Heath) is attached to it. */
    @Test
    public void aCardAPermanentKeepsFaceDownForLaterIsAttachedToIt() {
        newGame();
        library(me, "Plains", "Woolly Thoctar");
        final Card heath = enter("Blossoming Heath", me);
        final forge.game.card.CardCollectionView exile = me.getCardsIn(ZoneType.Exile);
        AssertJUnit.assertEquals("nothing was exiled: " + exile, 1, exile.size());
        AssertJUnit.assertNotNull("not attached to the Heath", ExileMarks.host(exile.getFirst()));
        AssertJUnit.assertEquals(heath.getId(), ExileMarks.host(exile.getFirst()).getId());
    }

    /** Cards exiled with a counter that a permanent looks for (Zurgo's horde counters, Karn's silver ones) are attached to it. */
    @Test
    public void cardsExiledWithACounterAPermanentLooksForAreAttachedToIt() {
        newGame();
        final Card zurgo = enter("Zurgo Iron-Willed Khan", me);
        final Card karn = enter("Karn Solemn Voyager", me);
        final Card horde = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        horde.addCounterInternal(forge.game.card.CounterType.getType("HORDE"), 1, me, false, null, null);
        final Card silver = addCardToZone("Plains", me, ZoneType.Exile);
        silver.addCounterInternal(forge.game.card.CounterType.getType("SILVER"), 1, me, false, null, null);
        final Card plain = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        AssertJUnit.assertEquals(zurgo.getId(), ExileMarks.host(horde).getId());
        AssertJUnit.assertEquals(karn.getId(), ExileMarks.host(silver).getId());
        AssertJUnit.assertNull(ExileMarks.host(plain));
    }

    /**
     * A card a permanent lets you play from exile for a limited time (Abbot of Keral Keep's "until end of turn", Glowing Sunrise's
     * "until the end of your next turn") is held by the Playable from Exile holder, not attached to the permanent, and the
     * effect has no tile of its own (Brett, 2026-12-31). One that lasts as long as it stays exiled (Thief of Sanity) still attaches.
     */
    @Test
    public void aCardPlayableFromExileForAWhileIsHeldByTheHolder() {
        newGame();
        library(me, "Plains");
        enter("Abbot of Keral Keep", me);
        final forge.game.card.CardCollectionView exile = me.getCardsIn(ZoneType.Exile);
        AssertJUnit.assertEquals("nothing was exiled: " + exile, 1, exile.size());
        AssertJUnit.assertNull("attached to the Abbot", ExileMarks.host(exile.getFirst()));
        AssertJUnit.assertTrue(holderOf(ExileMarks.of(exile.getFirst())).startsWith("Playable from Exile"));
        boolean covered = false;
        for (final Card c : me.getZone(ZoneType.Command).getCards()) {
            covered |= ExileMarks.holderCoversEffect(c);
        }
        AssertJUnit.assertTrue("the Abbot's effect tile is hidden", covered);

        newGame();
        library(me, "Plains");
        enter("Glowing Sunrise", me);
        final forge.game.card.CardCollectionView exile2 = me.getCardsIn(ZoneType.Exile);
        AssertJUnit.assertEquals("nothing was exiled: " + exile2, 1, exile2.size());
        AssertJUnit.assertNull("attached to Glowing Sunrise", ExileMarks.host(exile2.getFirst()));
        AssertJUnit.assertTrue(holderOf(ExileMarks.of(exile2.getFirst())).startsWith("Playable from Exile"));
    }

    /** Higure's face-down card stays usable when Higure is gone, so it is held by a holder then (Brett, 2026-12-12). */
    @Test
    public void aNinjutsuCardInExileIsHeldByHigureOrElseItsHolder() {
        newGame();
        final Card higure = enter("Higure the Still Wind", me);
        final Card ninja = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        ninja.setExiledWith(higure);
        ninja.setNinjutsuFromExile(true);
        AssertJUnit.assertEquals(higure.getId(), ExileMarks.host(ninja).getId());
        AssertJUnit.assertTrue(holderOf(ExileMarks.of(ninja)).startsWith("Higure Exile"));
        kill(higure);
        AssertJUnit.assertNull(ExileMarks.host(ninja));
        AssertJUnit.assertTrue(holderOf(ExileMarks.of(ninja)).startsWith("Higure Exile"));
    }

    /** Exiled Grails attach to a Grail in play, and with none in play they are plain exile (Brett, 2026-12-12). */
    @Test
    public void exiledGrailsAttachToAGrailInPlayElseStayInPlainExile() {
        newGame();
        final Card grail = addCardToZone("The Grail", me, ZoneType.Exile);
        AssertJUnit.assertNull(ExileMarks.host(grail));
        AssertJUnit.assertEquals(0, ExileMarks.of(grail).size());
        final Card inPlay = addCardToZone("The Grail", me, ZoneType.Battlefield);
        AssertJUnit.assertEquals(inPlay.getId(), ExileMarks.host(grail).getId());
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

    /** Auto keeps only mana abilities that just tap: not life, energy, counters (2026-12-12). */
    @Test
    public void autoPaymentKeepsOnlyTapOnlyManaAbilities() {
        newGame();
        for (final String name : new String[] { "Crumbling Copse", "Aether Hub", "Calciform Pools" }) {
            final Card c = addCardToZone(name, me, ZoneType.Battlefield);
            final java.util.List<forge.game.spellability.SpellAbility> kept = forge.ai.ComputerUtilMana.sparingPersonsEmblems(() -> forge.ai.ComputerUtilMana.getAIPlayableMana(c));
            AssertJUnit.assertFalse(name, kept.isEmpty() && name.equals("Aether Hub"));
            AssertJUnit.assertTrue(name, kept.size() < forge.ai.ComputerUtilMana.getAIPlayableMana(c).size());
            for (final forge.game.spellability.SpellAbility a : kept) {
                AssertJUnit.assertEquals(name, 1, a.getPayCosts().getCostParts().size());
            }
        }
    }
    @Test
    public void anAdventureCardIsAlwaysHeldByTheAdventureHolder() {
        newGame();
        lands("Swamp", 1, me);
        lands("Island", 1, opp);
        final Card angler = hand("Inkfathom Angler", me);
        final forge.game.spellability.SpellAbility adv = current(angler).getAllPossibleAbilities(me, false).stream()
                .filter(sa -> sa.isSpell() && sa.getCardState().getName().equals("Abyssal Light")).findFirst().orElseThrow();
        cast(me, adv, targeting(opp));
        final Card exiled = me.getCardsIn(ZoneType.Exile).getFirst();
        AssertJUnit.assertEquals("Inkfathom Angler", exiled.getName());
        final JsonArray marks = ExileMarks.of(exiled);
        AssertJUnit.assertEquals("only the adventure mark: " + marks, 1, marks.size());
        AssertJUnit.assertTrue("not held by On An Adventure: " + marks, has(marks, "adventure", "adventure"));
    }

    /**
     * Cards that grant additional land plays (Summer Bloom's effect) have no marker of their own in the Effects bar: the
     * "Additional lands" marker counts them with the normal land drop and The Road Ahead's (Brett, 2026-12-16).
     */
    @Test
    public void landPlayEffectsAreCountedNotShownAsEffects() {
        newGame();
        final int normal = me.getMaxLandPlays();
        lands("Forest", 2, me);
        cast(hand("Summer Bloom", me));
        AssertJUnit.assertEquals("up to three more, the normal drop kept", normal + 3, me.getMaxLandPlays());
        Card grant = null;
        for (final Card c : me.getZone(forge.game.zone.ZoneType.Command).getCards()) {
            if (BrowserSeat.grantsLandPlays(c)) {
                grant = c;
            }
        }
        AssertJUnit.assertNotNull("Summer Bloom leaves an effect that grants land plays", grant);
        AssertJUnit.assertEquals(normal + 3, me.getView().getMaxLandPlay());
    }

    /**
     * The "Combat phases" marker counts the active player's combat phases that have not begun, the normal one included, and
     * says how many an effect added (Brett, 2026-12-30).
     */
    @Test
    public void combatPhasesLeftCountTheNormalOneAndTheExtras() {
        newGame();
        final forge.game.phase.PhaseHandler ph = game.getPhaseHandler();
        AssertJUnit.assertEquals("before combat: the normal one", 1, me.getView().getCombatPhasesLeft());
        AssertJUnit.assertEquals(0, me.getView().getCombatPhasesExtra());
        ph.addExtraPhase(forge.game.phase.PhaseType.MAIN1, forge.game.phase.PhaseType.PHASE_GROUPS.get(2), forge.game.phase.PhaseType.COMBAT_BEGIN);
        ph.addExtraPhase(forge.game.phase.PhaseType.MAIN1, forge.game.phase.PhaseType.PHASE_GROUPS.get(2), forge.game.phase.PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals(3, me.getView().getCombatPhasesLeft());
        AssertJUnit.assertEquals(1, me.getView().getCombatPhasesExtra());
        AssertJUnit.assertEquals("an opponent has none", 0, opp.getView().getCombatPhasesLeft());
        choices(me).attackers = null;
        playUntil(me, forge.game.phase.PhaseType.COMBAT_DECLARE_ATTACKERS);
        AssertJUnit.assertEquals("one extra combat has begun, one extra and the normal one are left", 2, me.getView().getCombatPhasesLeft());
        AssertJUnit.assertEquals("still marked as granted", 1, me.getView().getCombatPhasesExtra());
    }

    /** With no extra combat granted, the marker's "granted" flag is never set, on any step of several turns, for either player. */
    @Test
    public void noExtraCombatMeansNoCombatPhasesMarkerOnAnyStep() {
        newGame();
        choices(me).attackers = null;
        choices(opp).attackers = null;
        final forge.game.phase.PhaseHandler ph = game.getPhaseHandler();
        final StringBuilder seen = new StringBuilder();
        final int startTurn = ph.getTurn();
        for (int i = 0; i < 6000 && ph.getTurn() < startTurn + 4; i++) {
            ph.mainLoopStep();
            for (final forge.game.player.Player p : game.getPlayers()) {
                if (p.getView().getCombatPhasesExtra() != 0 || p.getView().getCombatPhasesLeft() > 1) {
                    seen.append("turn ").append(ph.getTurn()).append(' ').append(ph.getPhase()).append(' ').append(p.getName())
                            .append(" left=").append(p.getView().getCombatPhasesLeft()).append(" extra=").append(p.getView().getCombatPhasesExtra()).append('\n');
                }
            }
        }
        AssertJUnit.assertEquals("no marker expected:\n" + seen, "", seen.toString());
    }

    /** Haste an effect gives is listed as granted only while the creature would be summoning sick without it (Brett, 2026-01-02). */
    @Test
    public void grantedHasteShowsOnlyOnACreatureThatWouldBeSick() {
        newGame();
        final Card sick = enter("Woolly Thoctar", me);
        final Card settled = creature("Woolly Thoctar", me);
        for (final Card c : new Card[] {sick, settled}) {
            c.addChangedCardKeywords(List.of("Haste"), null, false, game.getNextTimestamp(), null);
        }
        AssertJUnit.assertTrue(BrowserSeat.grantedKeywords(sick.getView()).toString().contains("Haste"));
        AssertJUnit.assertFalse(BrowserSeat.grantedKeywords(settled.getView()).toString().contains("Haste"));
    }

    /**
     * The rule effect that a holder-backed mechanic puts in the command zone (Journey) has no card to take art from, so its
     * trigger on the stack showed no picture (Brett, 2027-01-02). It shows the art of its holder, as the Effects area does.
     */
    @Test
    public void aHolderBackedRuleEffectShowsItsHoldersArt() {
        newGame();
        creature("Jadelight Voyager", me);
        playUntil(me, forge.game.phase.PhaseType.COMBAT_BEGIN);
        final Card rule = me.getCardsIn(ZoneType.Command).stream().filter(c -> "Journey".equals(c.getName())).findFirst().orElseThrow();
        final com.google.gson.JsonObject face = new com.google.gson.JsonObject();
        BrowserSeat.addFace(face, rule.getView());
        final Card journeyed = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        journeyed.setJourneyed(true);
        final String holderImg = ExileMarks.of(journeyed).get(0).getAsJsonObject().get("holderImg").getAsString();
        AssertJUnit.assertTrue("the rule effect has no art: " + face, face.has("img"));
        AssertJUnit.assertEquals("not the holder's art", holderImg, face.get("img").getAsString());
    }
}
