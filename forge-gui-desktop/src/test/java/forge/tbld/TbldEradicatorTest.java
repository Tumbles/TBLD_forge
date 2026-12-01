package forge.tbld;

import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityStackInstance;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/**
 * The TBLD keyword Eradicator N ("Whenever this attacks, defending player exiles N permanents they control.")
 * and the cards that have it.
 */
public class TbldEradicatorTest extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Emrakul Unfathomable Will", "Ulamogs Crusher", "Spawn of Emrakul", "Kozilek Cosmic Distortion");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private long count(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    /** The spell (not an ability) of this card on the stack. */
    private SpellAbility spellOf(final Card c) {
        for (final SpellAbilityStackInstance si : game.getStack()) {
            if (si.isSpell() && si.getSourceCard().equals(c)) {
                return si.getSpellAbility();
            }
        }
        throw new AssertionError(c + " is not on the stack");
    }

    private long abilities(final Card c, final String text) {
        return current(c).getSpellAbilities().stream().filter(sa -> sa.getDescription().contains(text)).count();
    }

    private void cantBeCountered(final Card c) {
        lands("Island", 2, opp);
        put(opp, hand("Mana Leak", opp).getFirstSpellAbility(), targeting(spellOf(c)));
        resolve();
        AssertJUnit.assertTrue("can't be countered", in(c, ZoneType.Battlefield));
    }

    @Test
    public void eradicatorKeyword() {
        newGame();
        final Card crusher = creature("Ulamogs Crusher", me);
        AssertJUnit.assertTrue(crusher.hasKeyword(Keyword.ERADICATOR));
        final List<Card> forests = lands("Forest", 2, opp);
        final Card orn = creature("Ornithopter", opp);
        choices(opp).prefer = c -> named(c, "Forest");
        attack(me, null, crusher);
        AssertJUnit.assertEquals("the defender chose two Forests", 2, count(opp, ZoneType.Exile, "Forest"));
        AssertJUnit.assertTrue(in(orn, ZoneType.Battlefield));
        AssertJUnit.assertEquals(20 - 8, opp.getLife());
        AssertJUnit.assertTrue(forests.stream().noneMatch(f -> in(f, ZoneType.Graveyard)));

        // Eradicator 1 exiles one; a defender with fewer permanents exiles what they have
        newGame();
        final Card spawn = creature("Spawn of Emrakul", me);
        lands("Forest", 2, opp);
        attack(me, null, spawn);
        AssertJUnit.assertEquals(1, opp.getCardsIn(ZoneType.Exile).size());
        AssertJUnit.assertEquals(1, opp.getCardsIn(ZoneType.Battlefield).size());

        newGame();
        final Card crusher2 = creature("Ulamogs Crusher", me);
        lands("Forest", 1, opp);
        attack(me, null, crusher2);
        AssertJUnit.assertEquals(1, opp.getCardsIn(ZoneType.Exile).size());
        AssertJUnit.assertTrue(opp.getCardsIn(ZoneType.Battlefield).isEmpty());
    }

    @Test
    public void emrakulUnfathomableWill() {
        newGame();
        final Card touch = hand("Searing Touch", opp);
        final Card thoctar = hand("Woolly Thoctar", opp);
        final Card mountain = grave("Mountain", opp);
        final Card mine = grave("Ornithopter", me);
        lands("Wastes", 14, me);
        final Card emrakul = hand("Emrakul Unfathomable Will", me);
        put(me, emrakul.getFirstSpellAbility(), null);
        cantBeCountered(emrakul);
        AssertJUnit.assertTrue("opponent's hand exiled", in(touch, ZoneType.Exile) && in(thoctar, ZoneType.Exile));
        AssertJUnit.assertTrue("opponent's graveyard exiled", in(mountain, ZoneType.Exile));
        AssertJUnit.assertTrue(opp.getCardsIn(ZoneType.Hand).isEmpty());
        AssertJUnit.assertTrue("only the opponent's", in(mine, ZoneType.Graveyard));
        final Card e = current(emrakul);
        AssertJUnit.assertEquals(0, e.getNetPower());
        AssertJUnit.assertEquals(14, e.getNetToughness());
        AssertJUnit.assertTrue(e.hasKeyword(Keyword.FLYING) && e.hasKeyword(Keyword.ERADICATOR));

        // Cast the opponent's exiled cards for free (all my lands are tapped)
        AssertJUnit.assertFalse(current(thoctar).mayPlay(me).isEmpty());
        AssertJUnit.assertTrue("a land isn't cast", current(mountain).mayPlay(me).isEmpty());
        AssertJUnit.assertTrue("the opponent can't", current(thoctar).mayPlay(opp).isEmpty());
        cast(me, alternative(me, thoctar, SpellAbility::isSpell), null);
        AssertJUnit.assertTrue(in(thoctar, ZoneType.Battlefield));
        AssertJUnit.assertEquals(me, current(thoctar).getController());
        AssertJUnit.assertEquals(20, opp.getLife());
        cast(me, alternative(me, touch, SpellAbility::isSpell), targeting(opp));
        AssertJUnit.assertEquals(18, opp.getLife());

        // My own exiled card isn't castable this way
        final Card myExiled = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        resolve();
        AssertJUnit.assertTrue(current(myExiled).mayPlay(me).isEmpty());

        // Eradicator 2 when it attacks
        newGame();
        final Card em = creature("Emrakul Unfathomable Will", me);
        lands("Forest", 3, opp);
        attack(me, null, em);
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Exile, "Forest"));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Battlefield, "Forest"));
    }

    @Test
    public void ulamogsCrusher() {
        newGame();
        final Card crusher = creature("Ulamogs Crusher", me);
        AssertJUnit.assertEquals(8, crusher.getNetPower());
        AssertJUnit.assertFalse("it must attack", CombatUtil.validateAttackers(new Combat(me)));
        final Combat c = new Combat(me);
        c.addAttacker(current(crusher), opp);
        AssertJUnit.assertTrue(CombatUtil.validateAttackers(c));

        // Cast: two of the opponent's exiled cards to their graveyard, then a Crusher on top of my library
        newGame();
        final Card e1 = addCardToZone("Ornithopter", opp, ZoneType.Exile);
        final Card e2 = addCardToZone("Arbor Elf", opp, ZoneType.Exile);
        final Card e3 = addCardToZone("Woolly Thoctar", opp, ZoneType.Exile);
        final Card myExiled = addCardToZone("Ornithopter", me, ZoneType.Exile);
        library(me, "Ulamogs Crusher", "Ornithopter");
        lands("Wastes", 8, me);
        choices(me).confirm = true;
        choices(me).prefer = x -> named(x, "Ulamogs Crusher") || x == e1 || x == e3;
        cast(hand("Ulamogs Crusher", me));
        AssertJUnit.assertTrue(in(e1, ZoneType.Graveyard) && in(e3, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(e2, ZoneType.Exile));
        AssertJUnit.assertTrue("my own exile untouched", in(myExiled, ZoneType.Exile));
        AssertJUnit.assertEquals("Ulamogs Crusher", me.getCardsIn(ZoneType.Library).get(0).getName());

        // Declined: nothing happens
        newGame();
        addCardToZone("Ornithopter", opp, ZoneType.Exile);
        addCardToZone("Arbor Elf", opp, ZoneType.Exile);
        library(me, "Ulamogs Crusher", "Ornithopter");
        lands("Wastes", 8, me);
        choices(me).confirm = false;
        cast(hand("Ulamogs Crusher", me));
        AssertJUnit.assertEquals(2, opp.getCardsIn(ZoneType.Exile).size());
        AssertJUnit.assertEquals("Ornithopter", me.getCardsIn(ZoneType.Library).get(0).getName());

        // Only one card of the opponent's in exile: it can't put two, so no search
        newGame();
        final Card lone = addCardToZone("Ornithopter", opp, ZoneType.Exile);
        addCardToZone("Arbor Elf", me, ZoneType.Exile);
        library(me, "Ulamogs Crusher", "Ornithopter");
        lands("Wastes", 8, me);
        choices(me).confirm = true;
        cast(hand("Ulamogs Crusher", me));
        AssertJUnit.assertTrue(in(lone, ZoneType.Exile));
        AssertJUnit.assertEquals("Ornithopter", me.getCardsIn(ZoneType.Library).get(0).getName());
    }

    @Test
    public void spawnOfEmrakul() {
        newGame();
        library(opp, "Vicious Conquistador", "Arbor Elf", "Arbor Elf", "Woolly Thoctar");
        library(me, "Ornithopter", "Ornithopter", "Ornithopter", "Ornithopter");
        final int myLib = me.getCardsIn(ZoneType.Library).size();
        final int oppLib = opp.getCardsIn(ZoneType.Library).size();
        lands("Wastes", 7, me);
        final Card spawn = hand("Spawn of Emrakul", me);
        cast(spawn);
        AssertJUnit.assertEquals(myLib - 4, me.getCardsIn(ZoneType.Library).size());
        AssertJUnit.assertEquals(oppLib - 4, opp.getCardsIn(ZoneType.Library).size());
        AssertJUnit.assertEquals(4, count(me, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Exile, "Arbor Elf"));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Exile, "Vicious Conquistador"));
        final Card s = current(spawn);
        AssertJUnit.assertTrue(in(s, ZoneType.Battlefield));
        AssertJUnit.assertEquals("two Arbor Elves give one ability", 1, abilities(s, "Untap target Forest"));

        // An Eldrazi creature card in exile gives nothing; a non-creature card neither
        addCardToZone("Kozilek Cosmic Distortion", opp, ZoneType.Exile);
        resolve();
        AssertJUnit.assertEquals(0, abilities(s, "Exile target spell"));

        // The gained activated ability works
        s.setSickness(false);
        final Card forest = lands("Forest", 1, me).get(0);
        forest.setTapped(true);
        activate(s, "Untap target Forest", forest);
        AssertJUnit.assertFalse(current(forest).isTapped());

        // The gained triggered ability (Vicious Conquistador) and eradicator 1 when it attacks
        current(s).setTapped(false);
        lands("Plains", 1, opp);
        attack(me, null, s);
        AssertJUnit.assertEquals(20 - 4 - 1, opp.getLife());
        AssertJUnit.assertEquals(21, me.getLife());
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Exile, "Plains"));

        // Abilities go once their card leaves exile
        for (final Card c : opp.getCardsIn(ZoneType.Exile)) {
            if (named(c, "Arbor Elf")) {
                game.getAction().moveToGraveyard(c, null);
            }
        }
        resolve();
        AssertJUnit.assertEquals(0, abilities(s, "Untap target Forest"));
    }

    @Test
    public void kozilekCosmicDistortion() {
        newGame();
        lands("Wastes", 12, me);
        final Card k = hand("Kozilek Cosmic Distortion", me);
        AssertJUnit.assertTrue(k.hasFlashSupertype());
        put(me, k.getFirstSpellAbility(), null);
        cantBeCountered(k);
        AssertJUnit.assertEquals(5, count(me, ZoneType.Battlefield, "Eldrazi Spawn Token"));
        final Card kz = current(k);
        AssertJUnit.assertTrue(kz.hasKeyword(Keyword.MENACE) && kz.hasKeyword(Keyword.ERADICATOR));

        // Sacrifice two nonlegendary Eldrazi: exile target spell, draw a card
        lands("Mountain", 1, opp);
        final SpellAbility touch = put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(me));
        final Card touchCard = touch.getHostCard();
        final int hand = me.getCardsIn(ZoneType.Hand).size();
        activate(kz, "Exile target spell", game.getStack().peekAbility());
        AssertJUnit.assertTrue(in(touchCard, ZoneType.Exile));
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertEquals(hand + 1, me.getCardsIn(ZoneType.Hand).size());
        AssertJUnit.assertEquals(3, count(me, ZoneType.Battlefield, "Eldrazi Spawn Token"));
        AssertJUnit.assertTrue("Kozilek isn't sacrificed", in(kz, ZoneType.Battlefield));

        // Only nonlegendary Eldrazi pay: with one Spawn left, Kozilek can't be the second
        int left = 3;
        for (final Card t : me.getCardsIn(ZoneType.Battlefield)) {
            if (left > 1 && named(t, "Eldrazi Spawn Token")) {
                game.getAction().moveToGraveyard(t, null);
                left--;
            }
        }
        final SpellAbility exile = ability(current(kz), "Exile target spell");
        exile.setActivatingPlayer(me);
        AssertJUnit.assertFalse(forge.game.cost.CostPayment.canPayAdditionalCosts(exile.getPayCosts(), exile, false));
        addToken("tbld_c_1_1_eldrazi_spawn_sac", me);
        AssertJUnit.assertTrue(forge.game.cost.CostPayment.canPayAdditionalCosts(exile.getPayCosts(), exile, false));

        // Eradicator 1
        newGame();
        final Card k2 = creature("Kozilek Cosmic Distortion", me);
        lands("Forest", 2, opp);
        attack(me, null, k2);
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Exile, "Forest"));
    }
}
