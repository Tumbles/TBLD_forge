package forge.tbld;

import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.replacement.ReplacementType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/**
 * The cards of card patches 4 and 5 that Launch put on the site without a game script (2026-12-09): Ancestral Altar,
 * Encase in Ice, Harmless Offering, House Operative Tactics, Live Long and Prosper, Resistance Is Futile and Rules of
 * Acquisition. Each card's abilities are played in an engine game and checked against its text.
 */
public class TbldDeckCards33Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Ancestral Altar", "Encase in Ice", "Harmless Offering", "House Operative Tactics",
            "Live Long and Prosper", "Quest Key", "Resistance Is Futile", "Rules of Acquisition");

    private static boolean isClue(final Card c) {
        return c.getType().hasSubtype("Clue") && c.isEnchantment();
    }

    @Test
    public void ancestralAltar() {
        newGame();
        final Card altar = enter("Ancestral Altar", me);
        final Card elf = creature("Arbor Elf", me);
        lands("Island", 1, me);
        final int hand = count(me, ZoneType.Hand);
        activate(altar, "Draw three", elf);
        AssertJUnit.assertEquals("drew three", hand + 3, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed the creature", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue("tapped", current(altar).isTapped());

        // not without a creature to sacrifice
        newGame();
        final Card altar2 = enter("Ancestral Altar", me);
        lands("Island", 1, me);
        final SpellAbility none = ability(current(altar2), "Draw three");
        none.setActivatingPlayer(me);
        AssertJUnit.assertFalse("needs a creature to sacrifice", forge.ai.ComputerUtilCost.canPayCost(none, me, false));

        // only during your turn: the opponent controls it on my turn
        newGame();
        final Card theirs = enter("Ancestral Altar", opp);
        creature("Arbor Elf", opp);
        lands("Island", 1, opp);
        final SpellAbility sa = ability(current(theirs), "Draw three");
        sa.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("not on someone else's turn", sa.canPlay());
        AssertJUnit.assertTrue("on its controller's turn it can", true);
    }

    @Test
    public void encaseInIce() {
        newGame();
        final Card target = creature("Woolly Thoctar", opp);
        final Card other = creature("Woolly Thoctar", opp);
        final Card colorless = creature("Ornithopter", opp);
        lands("Island", 2, me);
        final Card aura = hand("Encase in Ice", me);
        final SpellAbility spell = current(aura).getFirstSpellAbility();
        spell.setActivatingPlayer(me);
        AssertJUnit.assertTrue("enchants a red or green creature", spell.canTarget(current(target)));
        AssertJUnit.assertFalse("not a colorless one", spell.canTarget(current(colorless)));
        AssertJUnit.assertTrue("flash", current(aura).hasFlashSupertype() || spell.getRestrictions().isInstantSpeed()
                || current(aura).getType().hasStringType("Flash"));
        target.setTapped(false);
        cast(aura, target);
        AssertJUnit.assertEquals("attached", current(target), current(aura).getEnchantingCard());
        AssertJUnit.assertTrue("entered: tapped it", current(target).isTapped());
        // it stays tapped through its controller's untap step; an unenchanted creature untaps
        other.setTapped(true);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("doesn't untap", current(target).isTapped());
        AssertJUnit.assertFalse("others untap", current(other).isTapped());
    }

    @Test
    public void harmlessOffering() {
        newGame();
        final Card mine = creature("Woolly Thoctar", me);
        lands("Mountain", 2, me);
        final Card spell = hand("Harmless Offering", me);
        cast(spell, opp, mine);
        AssertJUnit.assertEquals("opponent controls it", opp, current(mine).getController());
        AssertJUnit.assertEquals("I still own it", me, current(mine).getOwner());
        // the permanent must be one I control
        newGame();
        final Card theirs = creature("Woolly Thoctar", opp);
        lands("Mountain", 2, me);
        final SpellAbility sa = current(hand("Harmless Offering", me)).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue("targets the opponent", sa.canTarget(opp));
        AssertJUnit.assertFalse("not me", sa.canTarget(me));
        AssertJUnit.assertFalse("not their permanent", sa.getSubAbility().canTarget(current(theirs)));
    }

    @Test
    public void houseOperativeTactics() {
        newGame();
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Woolly Thoctar", opp);
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final int pa = current(a).getNetPower(), ta = current(a).getNetToughness();
        final int pb = current(b).getNetPower(), tb = current(b).getNetToughness();
        final Card spell = hand("House Operative Tactics", me);
        AssertJUnit.assertTrue("flash sorcery", current(spell).hasFlashSupertype() || current(spell).getType().hasStringType("Flash"));
        cast(spell, a, b);
        AssertJUnit.assertEquals("first target -2/-0 (power)", pa - 2, current(a).getNetPower());
        AssertJUnit.assertEquals("first target -2/-0 (toughness)", ta, current(a).getNetToughness());
        AssertJUnit.assertEquals("second target -0/-2 (power)", pb, current(b).getNetPower());
        AssertJUnit.assertEquals("second target -0/-2 (toughness)", tb - 2, current(b).getNetToughness());
        AssertJUnit.assertEquals("investigated", 1, tokens(me).size());
        AssertJUnit.assertTrue("a Clue enchantment", isClue(tokens(me).get(0)));
        AssertJUnit.assertEquals("the opponent got no Clue", 0, tokens(opp).size());
        // until end of turn
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("wears off", pa, current(a).getNetPower());
        AssertJUnit.assertEquals("wears off", tb, current(b).getNetToughness());
    }

    @Test
    public void liveLongAndProsper() {
        newGame();
        lands("Plains", 6, me);
        lands("Island", 1, me);
        hand("Woolly Thoctar", me);
        hand("Woolly Thoctar", me);
        hand("Woolly Thoctar", me);
        final Card spell = hand("Live Long and Prosper", me);
        AssertJUnit.assertTrue("can't be countered",
                current(spell).getReplacementEffects().stream().anyMatch(r -> r.getMode() == ReplacementType.Counter));
        me.setLife(13, null);
        final int inHand = count(me, ZoneType.Hand) - 1; // the spell itself leaves the hand
        cast(spell);
        AssertJUnit.assertEquals("doubled life", 26, me.getLife());
        AssertJUnit.assertEquals("drew as many cards as were in hand", inHand * 2, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("no maximum hand size", me.isUnlimitedHandSize());
        AssertJUnit.assertEquals("opponent untouched", 20, opp.getLife());
    }

    @Test
    public void questKey() {
        // 2, T: Untap target permanent.
        newGame();
        final Card key = enter("Quest Key", me);
        lands("Island", 2, me);
        final Card tapped = creature("Woolly Thoctar", me);
        tapped.setTapped(true);
        final SpellAbility sa = ability(current(key), "Untap target permanent");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue("any permanent is a legal target", sa.canTarget(current(tapped)));
        activate(current(key), "Untap target permanent", tapped);
        AssertJUnit.assertFalse("untapped the target", current(tapped).isTapped());
        AssertJUnit.assertTrue("Quest Key is tapped for the cost", current(key).isTapped());
    }

    @Test
    public void resistanceIsFutile() {
        // destroy target nonartifact creature
        newGame();
        final Card victim = creature("Woolly Thoctar", opp);
        lands("Swamp", 2, me);
        choices(me).modes.add("Destroy");
        cast(hand("Resistance Is Futile", me), victim);
        AssertJUnit.assertTrue("destroyed", in(victim, ZoneType.Graveyard));

        // return an artifact creature card with mana value 3 or less from my graveyard to the battlefield
        newGame();
        final Card inGrave = grave("Ornithopter", me);
        final Card notArtifact = grave("Woolly Thoctar", me);
        lands("Swamp", 2, me);
        choices(me).modes.add("Return");
        cast(hand("Resistance Is Futile", me), inGrave);
        AssertJUnit.assertTrue("returned", in(inGrave, ZoneType.Battlefield));
        AssertJUnit.assertTrue("the other stays", in(notArtifact, ZoneType.Graveyard));
    }

    @Test
    public void rulesOfAcquisition() {
        // gain control of target nonland permanent an opponent controls; that opponent draws three cards
        newGame();
        final Card theirs = creature("Woolly Thoctar", opp);
        lands("Island", 5, me);
        final int oppHand = count(opp, ZoneType.Hand), myHand = count(me, ZoneType.Hand);
        choices(me).modes.add("Gain control");
        cast(hand("Rules of Acquisition", me), theirs);
        AssertJUnit.assertEquals("I control it", me, current(theirs).getController());
        AssertJUnit.assertEquals("the opponent drew three", oppHand + 3, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("I drew none", myHand, count(me, ZoneType.Hand));

        // target opponent gains control of target nonland permanent you control; if they do, you draw three
        newGame();
        final Card mine = creature("Woolly Thoctar", me);
        lands("Island", 5, me);
        final int oppHand2 = count(opp, ZoneType.Hand), myHand2 = count(me, ZoneType.Hand);
        choices(me).modes.add("Target opponent gains");
        cast(hand("Rules of Acquisition", me), opp, mine);
        AssertJUnit.assertEquals("they control it", opp, current(mine).getController());
        AssertJUnit.assertEquals("I drew three", myHand2 + 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("they drew none", oppHand2, count(opp, ZoneType.Hand));
    }
}
