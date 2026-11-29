package forge.tbld;

import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.AlternativeCost;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Red TBLD cards, second batch: each card's abilities played in an engine game and checked against its text. */
public class TbldRedCards2Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Craters Claws", "Curse of Shaken Faith", "Cyclops Electromancer", "Dark-Dweller Oracle",
            "Demanding Dragon", "Direct Current", "Dragonlords Servant", "Drannith Stinger", "Dynacharge",
            "Electric Revelation", "Electrodominance", "Experimental Frenzy", "Falkenrath Gorger",
            "Falkenrath Marauders", "Falkenrath Perforator", "Fanatic of Mogis", "Fanatical Firebrand",
            "Faultgrinder", "Fiery Temper", "Fire Giants Fury", "Firedrinker Satyr", "Flame Jab", "Flame Rift",
            "Flame Wave", "Flamekin Brawler", "Flamewake Phoenix", "Flaring Pain", "Flayer of the Hatebound",
            "Fling", "Forked Bolt", "Full Throttle", "Gaze of Adamaro", "Ghitu Lavarunner", "Glorious End",
            "Go for Blood", "Goblin Arsonist", "Goblin Banneret", "Goblin Cratermaker", "Goblin Firebug",
            "Goblin Fireslinger", "Goblin Heelcutter", "Goblin Matron", "Goblin Rally", "Goblin Sledder",
            "Goblin Spymaster", "Goblin Tomb Raider", "Goblin War Party", "Granulate", "Gravitic Punch",
            "Hellspark Elemental");

    private List<Card> mountains(final int n) {
        return lands("Mountain", n, me);
    }

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static Predicate<GameEntity> called(final String name) {
        return e -> named(e, name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private long tappedLands(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && current(c).isTapped()).count();
    }

    private long landsInPlay(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count();
    }

    private long creaturesInPlay(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count();
    }

    private static boolean canTarget(final Card spell, final Player p, final GameObject target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    /** Whether the player can play the card's first spell now, timing only (not mana). */
    private boolean canCast(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canPlay();
    }

    /** Whether the player's lands can pay the card's mana cost. */
    private boolean canPay(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    /** Whether the player can play an ability (or the card's spell) with this text now, from where the card is. */
    private boolean canActivate(final Player p, final Card c, final String text) {
        return current(c).getAllPossibleAbilities(p, true).stream().anyMatch(sa -> sa.getDescription().contains(text));
    }

    /** Casts the card from the hand with exactly this many Mountains, which must all be tapped: the spell's whole cost. */
    private Card castPaying(final String name, final int mountains, final GameObject... targets) {
        mountains(mountains);
        final Card c = hand(name, me);
        cast(c, targets);
        AssertJUnit.assertEquals(name + " costs " + mountains, mountains, tappedLands(me));
        return current(c);
    }

    private boolean maybePlayable(final Card c) {
        return !current(c).mayPlay(me).isEmpty();
    }

    private Card top(final Player p) {
        return p.getCardsIn(ZoneType.Library).get(0);
    }

    private void addCounters(final Card c, final CounterEnumType type, final int n) {
        current(c).addCounterInternal(type, n, me, false, null, null);
    }

    private long treasures(final Player p) {
        return tokens(p).stream().filter(c -> c.getType().hasSubtype("Treasure")).count();
    }

    /** Whether static abilities (can't cast from the hand) let me cast the card's spell as if from that zone. */
    private boolean mayCastFrom(final Card c, final ZoneType from) {
        current(c).setCastFrom(me.getZone(from));
        final SpellAbility sa = current(c).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        return sa.checkRestrictions(current(c), me);
    }

    /** A card in my hand whose granted abilities (madness) are already in place: statics are refreshed. */
    private Card inHand(final String name) {
        final Card c = hand(name, me);
        resolve();
        return c;
    }

    /** X for the next cast of this card. */
    private Card handX(final String name, final int x) {
        final Card c = hand(name, me);
        c.getFirstSpellAbility().setXManaCostPaid(x);
        return c;
    }

    @Test
    public void cratersClaws() {
        newGame();
        mountains(4);
        cast(handX("Craters Claws", 3), opp);
        AssertJUnit.assertEquals("X = 3 and R", 4, tappedLands(me));
        AssertJUnit.assertEquals("3 damage", 17, opp.getLife());

        // Power 3 is not ferocious
        newGame();
        mountains(3);
        creature("Goblin Heelcutter", me);
        cast(handX("Craters Claws", 2), opp);
        AssertJUnit.assertEquals("X = 2, no ferocious", 18, opp.getLife());

        // Power 4 is, for X + 2
        newGame();
        mountains(3);
        creature("Demanding Dragon", me);
        cast(handX("Craters Claws", 2), opp);
        AssertJUnit.assertEquals("ferocious: 2 + 2", 16, opp.getLife());

        // Their creature doesn't count; the damage goes to a creature
        newGame();
        mountains(2);
        creature("Woolly Thoctar", opp);
        final Card target = creature("Woolly Thoctar", opp);
        cast(handX("Craters Claws", 1), target);
        AssertJUnit.assertEquals("an opposing power 6 isn't ferocious", 1, current(target).getDamage());

        newGame();
        mountains(2);
        creature("Woolly Thoctar", me);
        final Card target2 = creature("Woolly Thoctar", opp);
        cast(handX("Craters Claws", 1), target2);
        AssertJUnit.assertEquals("ferocious: 1 + 2", 3, current(target2).getDamage());
    }

    @Test
    public void curseOfShakenFaith() {
        newGame();
        mountains(1);
        lands("Mountain", 4, opp);
        final Card curse = hand("Curse of Shaken Faith", me);
        cast(curse, opp);
        AssertJUnit.assertEquals("enchants the player", opp, current(curse).getEntityAttachedTo());
        cast(hand("Ornithopter", opp));
        AssertJUnit.assertEquals("the first spell: no damage", 20, opp.getLife());
        cast(hand("Ornithopter", opp));
        AssertJUnit.assertEquals("the second: 2 damage", 18, opp.getLife());
        cast(hand("Ornithopter", opp));
        AssertJUnit.assertEquals("the third: 2 more", 16, opp.getLife());
        cast(hand("Ornithopter", me));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("my spells don't count", 16, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());

        // The count starts again each turn
        playUntil(opp, PhaseType.MAIN1);
        cast(hand("Ornithopter", opp));
        AssertJUnit.assertEquals("the first spell of a new turn", 16, opp.getLife());
        cast(hand("Ornithopter", opp));
        AssertJUnit.assertEquals(14, opp.getLife());

        // Copying a spell
        newGame();
        mountains(1);
        lands("Mountain", 5, opp);
        cast(hand("Curse of Shaken Faith", me), opp);
        cast(hand("Howl of the Horde", opp));
        AssertJUnit.assertEquals("the first spell", 20, opp.getLife());
        cast(hand("Flame Rift", opp));
        AssertJUnit.assertEquals("Flame Rift twice: 8; the second spell and its copy: 2 and 2", 8, opp.getLife());
        AssertJUnit.assertEquals("Flame Rift twice", 12, me.getLife());
    }

    @Test
    public void cyclopsElectromancer() {
        // X = 4 sorcery cards (flash sorceries are sorceries): 1 + 1 + 2 divided among three creatures
        newGame();
        grave("Searing Touch", me);
        grave("Searing Touch", me);
        grave("Flame Rift", me);
        grave("Flame Rift", me);
        grave("Woolly Thoctar", me);
        grave("Flame Rift", opp);
        final Card elf = creature("Arbor Elf", opp);
        final Card feeder = creature("Arbor Elf", opp);
        final Card orn = creature("Ornithopter", opp);
        final Card mine = creature("Arbor Elf", me);
        choices(me).confirm = true;
        castPaying("Cyclops Electromancer", 5);
        AssertJUnit.assertTrue("1 damage", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue("1 damage", in(feeder, ZoneType.Graveyard));
        AssertJUnit.assertTrue("2 damage", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not my own creature", in(mine, ZoneType.Battlefield));

        // X = 1: one sorcery card, not the creature card or their sorcery
        newGame();
        grave("Searing Touch", me);
        grave("Woolly Thoctar", me);
        grave("Searing Touch", opp);
        final Card e2 = creature("Arbor Elf", opp);
        final Card f2 = creature("Arbor Elf", opp);
        choices(me).confirm = true;
        final Card cy = castPaying("Cyclops Electromancer", 5);
        AssertJUnit.assertEquals(402, pt(cy));
        AssertJUnit.assertTrue("one damage: one dies", in(e2, ZoneType.Graveyard) != in(f2, ZoneType.Graveyard));

        // "You may": not
        newGame();
        grave("Searing Touch", me);
        final Card e3 = creature("Arbor Elf", opp);
        choices(me).confirm = false;
        castPaying("Cyclops Electromancer", 5);
        AssertJUnit.assertTrue(in(e3, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, current(e3).getDamage());
    }

    @Test
    public void darkDwellerOracle() {
        newGame();
        mountains(1);
        library(me, "Ornithopter");
        final Card orn = top(me);
        final Card oracle = creature("Dark-Dweller Oracle", me);
        AssertJUnit.assertEquals(202, pt(oracle));
        activate(oracle, "Exile the top card");
        AssertJUnit.assertEquals("1 for the ability", 1, tappedLands(me));
        AssertJUnit.assertTrue("sacrificed a creature (itself)", in(oracle, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the top card is exiled", in(orn, ZoneType.Exile));
        AssertJUnit.assertTrue("and I may play it", maybePlayable(orn));
        cast(me, current(orn).getAllPossibleAbilities(me, true).get(0), null);
        AssertJUnit.assertTrue("played from exile", in(orn, ZoneType.Battlefield));

        // Another creature may be the sacrifice; a land is played with the land drop
        newGame();
        mountains(1);
        library(me, "Mountain");
        final Card land = top(me);
        final Card o2 = creature("Dark-Dweller Oracle", me);
        creature("Arbor Elf", me);
        activate(o2, "Exile the top card");
        AssertJUnit.assertEquals("one creature sacrificed", 1, creaturesInPlay(me));
        final SpellAbility la = current(land).getAllPossibleAbilities(me, true).get(0);
        AssertJUnit.assertTrue(la.isLandAbility());
        me.playLand(current(land), la);
        AssertJUnit.assertTrue("a land played from exile", in(land, ZoneType.Battlefield));

        // This turn only
        newGame();
        mountains(1);
        library(me, "Woolly Thoctar");
        final Card wt = top(me);
        final Card o3 = creature("Dark-Dweller Oracle", me);
        activate(o3, "Exile the top card");
        AssertJUnit.assertTrue(maybePlayable(wt));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not after this turn", maybePlayable(wt));
        AssertJUnit.assertTrue("still in exile", in(wt, ZoneType.Exile));
    }

    @Test
    public void demandingDragon() {
        newGame();
        final Card d = castPaying("Demanding Dragon", 4);
        AssertJUnit.assertEquals(404, pt(d));
        AssertJUnit.assertTrue(d.hasKeyword(Keyword.FLYING) && d.hasKeyword(Keyword.HASTE));
        final Card myFodder = creature("Arbor Elf", me);
        final Card theirFodder = creature("Arbor Elf", opp);

        // Any player may activate it
        AssertJUnit.assertTrue("they may activate it", canActivate(opp, d, "Any player may activate"));
        AssertJUnit.assertTrue("and I may", canActivate(me, d, "Any player may activate"));
        cast(opp, ability(current(d), "Any player may activate"), null);
        AssertJUnit.assertTrue("they sacrificed a creature", in(theirFodder, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(d).isTapped());
        AssertJUnit.assertFalse("only while it is untapped (me)", canActivate(me, d, "Any player may activate"));
        creature("Arbor Elf", opp);
        AssertJUnit.assertFalse("only while it is untapped (them)", canActivate(opp, d, "Any player may activate"));

        untapAll(me);
        AssertJUnit.assertTrue(canActivate(me, d, "Any player may activate"));
        cast(me, ability(current(d), "Any player may activate"), null);
        AssertJUnit.assertTrue("the Dragon is tapped", current(d).isTapped());
        AssertJUnit.assertTrue("I sacrificed one of mine (the Elf, or the Dragon itself)",
                in(myFodder, ZoneType.Graveyard) || in(d, ZoneType.Graveyard));
    }

    @Test
    public void directCurrent() {
        newGame();
        mountains(2);
        cast(hand("Direct Current", me), opp);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(2, tappedLands(me));

        // Jump-start: 3 damage, discarding a card
        newGame();
        mountains(2);
        final Card dc = grave("Direct Current", me);
        final Card pitch = hand("Woolly Thoctar", me);
        cast(me, withOptionalCosts(current(dc)), targeting(opp));
        AssertJUnit.assertEquals("3 damage from the graveyard", 17, opp.getLife());
        AssertJUnit.assertEquals(2, tappedLands(me));
        AssertJUnit.assertTrue("exiled", in(dc, ZoneType.Exile));
        AssertJUnit.assertTrue("discarded a card", in(pitch, ZoneType.Graveyard));

        // Creatures: 2 from the hand, 3 from the graveyard
        newGame();
        mountains(2);
        final Card thoctar = creature("Woolly Thoctar", opp);
        cast(hand("Direct Current", me), thoctar);
        AssertJUnit.assertEquals(2, current(thoctar).getDamage());
        newGame();
        mountains(2);
        final Card thoctar2 = creature("Woolly Thoctar", opp);
        final Card dc2 = grave("Direct Current", me);
        hand("Ornithopter", me);
        cast(me, withOptionalCosts(current(dc2)), targeting(thoctar2));
        AssertJUnit.assertEquals(3, current(thoctar2).getDamage());
    }

    @Test
    public void dragonlordsServant() {
        newGame();
        final Card servant = creature("Dragonlords Servant", me);
        AssertJUnit.assertEquals(102, pt(servant));
        castPaying("Demanding Dragon", 3);

        // Only Dragon spells
        newGame();
        creature("Dragonlords Servant", me);
        castPaying("Goblin Heelcutter", 4);

        // Not the servant itself, nor Dragons the opponent casts
        newGame();
        creature("Dragonlords Servant", me);
        lands("Mountain", 3, opp);
        final Card theirs = hand("Demanding Dragon", opp);
        AssertJUnit.assertFalse("their Dragon costs 4", canPay(theirs, opp));
        mountains(2);
        final Card mine = hand("Demanding Dragon", me);
        AssertJUnit.assertFalse("2 lands are not enough: it costs 3", canPay(mine, me));
        mountains(1);
        AssertJUnit.assertTrue("3 lands are", canPay(mine, me));
    }

    @Test
    public void drannithStinger() {
        newGame();
        mountains(4);
        final Card stinger = creature("Drannith Stinger", me);
        AssertJUnit.assertEquals(202, pt(stinger));
        activate(hand("Triton Shorestalker", me), "Cycling");
        AssertJUnit.assertEquals("cycling 1: one damage", 19, opp.getLife());
        activate(hand("Triton Shorestalker", me), "Cycling");
        AssertJUnit.assertEquals(18, opp.getLife());

        // Cycling the Stinger itself, in the hand, is another card for the one in play
        final Card second = hand("Drannith Stinger", me);
        activate(second, "Cycling");
        AssertJUnit.assertEquals("two cards drawn before, and this one draws", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(17, opp.getLife());

        // Two Stingers in play, two damage
        newGame();
        mountains(2);
        creature("Drannith Stinger", me);
        creature("Drannith Stinger", me);
        activate(hand("Triton Shorestalker", me), "Cycling");
        AssertJUnit.assertEquals(18, opp.getLife());

        // Their cycling doesn't count; a Stinger alone in the hand does nothing
        newGame();
        mountains(1);
        lands("Mountain", 1, opp);
        creature("Drannith Stinger", me);
        activate(hand("Triton Shorestalker", opp), "Cycling");
        AssertJUnit.assertEquals(20, opp.getLife());
        newGame();
        mountains(1);
        activate(hand("Drannith Stinger", me), "Cycling");
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
    }

    @Test
    public void dynacharge() {
        newGame();
        mountains(1);
        final Card mine = creature("Carrion Feeder", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card d = hand("Dynacharge", me);
        AssertJUnit.assertFalse("a creature you control", canTarget(d, me, theirs));
        cast(d, mine);
        AssertJUnit.assertEquals("+3/+0", 401, pt(current(mine)));
        AssertJUnit.assertEquals(101, pt(current(theirs)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(mine)));

        // Flash
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue(canCast(hand("Dynacharge", me), me));

        // Overload 2RR: each creature you control
        newGame();
        mountains(4);
        final Card a = creature("Carrion Feeder", me);
        final Card b = creature("Arbor Elf", me);
        final Card c = creature("Arbor Elf", opp);
        final Card over = hand("Dynacharge", me);
        cast(me, alternative(over, sa -> sa.isAlternativeCost(AlternativeCost.Overload)), null);
        AssertJUnit.assertEquals(4, tappedLands(me));
        AssertJUnit.assertEquals(401, pt(current(a)));
        AssertJUnit.assertEquals(401, pt(current(b)));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(c)));
    }

    @Test
    public void electricRevelation() {
        newGame();
        mountains(3);
        final Card pitch = hand("Woolly Thoctar", me);
        final Card rev = hand("Electric Revelation", me);
        cast(rev);
        AssertJUnit.assertEquals(3, tappedLands(me));
        AssertJUnit.assertTrue("discarded", in(pitch, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, me.getNumDrawnThisTurn());
        AssertJUnit.assertTrue(in(rev, ZoneType.Graveyard));

        // Nothing to discard: can't be cast
        newGame();
        mountains(3);
        final Card lone = hand("Electric Revelation", me);
        AssertJUnit.assertFalse("no card to discard", canCast(lone, me));
        hand("Woolly Thoctar", me);
        AssertJUnit.assertTrue("a card to discard", canCast(lone, me));

        // Flashback 3R, and it still needs a discard
        newGame();
        mountains(4);
        final Card fb = grave("Electric Revelation", me);
        final Card pitch2 = hand("Woolly Thoctar", me);
        cast(me, alternative(fb, SpellAbility::isFlashback), null);
        AssertJUnit.assertEquals("flashback 3R", 4, tappedLands(me));
        AssertJUnit.assertTrue("discarded for the flashback too", in(pitch2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("exiled", in(fb, ZoneType.Exile));

        // Flash
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        hand("Woolly Thoctar", me);
        AssertJUnit.assertTrue(canCast(hand("Electric Revelation", me), me));
    }

    @Test
    public void electrodominance() {
        newGame();
        mountains(4);
        hand("Ornithopter", me);
        hand("Ornithopter", me);
        hand("Ornithopter", me);
        final Card thoctar = hand("Woolly Thoctar", me);
        choices(me).confirm = true;
        cast(handX("Electrodominance", 2), opp);
        AssertJUnit.assertEquals("X = 2 damage", 18, opp.getLife());
        AssertJUnit.assertEquals("2 + RR", 4, tappedLands(me));
        AssertJUnit.assertEquals("up to two spells, free", 2, countNamed(me, ZoneType.Battlefield, "Ornithopter"));
        AssertJUnit.assertEquals("a third stays", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertTrue("mana value 3 is more than X", in(thoctar, ZoneType.Hand));

        // Mana value equal to X
        newGame();
        mountains(5);
        final Card t2 = hand("Woolly Thoctar", me);
        choices(me).confirm = true;
        cast(handX("Electrodominance", 3), opp);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertTrue("mana value 3 with X = 3", in(t2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("it was free", 5, tappedLands(me));

        // "You may": not
        newGame();
        mountains(4);
        final Card o3 = hand("Ornithopter", me);
        choices(me).confirm = false;
        cast(handX("Electrodominance", 2), opp);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue(in(o3, ZoneType.Hand));
    }

    @Test
    public void experimentalFrenzy() {
        newGame();
        library(me, "Woolly Thoctar", "Ornithopter");
        final Card orn = top(me);
        final Card second = me.getCardsIn(ZoneType.Library).get(1);
        AssertJUnit.assertFalse("not before", current(orn).mayPlayerLook(me));
        final Card handOrn = hand("Ornithopter", me);
        final Card handLand = hand("Mountain", me);
        final SpellAbility handLandPlay = current(handLand).getAllPossibleAbilities(me, true).get(0);
        AssertJUnit.assertTrue(handLandPlay.isLandAbility());
        AssertJUnit.assertTrue(canCast(handOrn, me));
        AssertJUnit.assertTrue(me.canPlayLand(current(handLand), false, handLandPlay));
        final Card frenzy = castPaying("Experimental Frenzy", 4);
        AssertJUnit.assertTrue("I may look at the top card", current(orn).mayPlayerLook(me));
        AssertJUnit.assertFalse("only the top card", current(second).mayPlayerLook(me));
        AssertJUnit.assertFalse("only I", current(orn).mayPlayerLook(opp));
        AssertJUnit.assertTrue("and play it", maybePlayable(orn));
        AssertJUnit.assertFalse("the second card isn't playable", maybePlayable(second));
        cast(me, current(orn).getAllPossibleAbilities(me, true).get(0), null);
        AssertJUnit.assertTrue("cast from the library", in(orn, ZoneType.Battlefield));
        AssertJUnit.assertFalse("not from my hand: a land", me.canPlayLand(current(handLand), false, handLandPlay));
        AssertJUnit.assertFalse("not from my hand: a creature", mayCastFrom(handOrn, ZoneType.Hand));
        AssertJUnit.assertTrue("a spell cast from the library is fine", mayCastFrom(handOrn, ZoneType.Library));

        // A land from the top
        newGame();
        library(me, "Mountain");
        castPaying("Experimental Frenzy", 4);
        final Card land = top(me);
        final SpellAbility la = current(land).getAllPossibleAbilities(me, true).get(0);
        AssertJUnit.assertTrue(la.isLandAbility());
        me.playLand(current(land), la);
        AssertJUnit.assertTrue("a land played from the library", in(land, ZoneType.Battlefield));

        // 3R: destroy it, and everything is as before
        newGame();
        library(me, "Ornithopter");
        final Card o2 = top(me);
        final Card h2 = hand("Ornithopter", me);
        final Card f2 = castPaying("Experimental Frenzy", 4);
        mountains(4);
        activate(f2, "Destroy");
        AssertJUnit.assertEquals("3R", 8, tappedLands(me));
        AssertJUnit.assertTrue(in(f2, ZoneType.Graveyard));
        AssertJUnit.assertFalse("the top card isn't playable", maybePlayable(o2));
        AssertJUnit.assertFalse(current(o2).mayPlayerLook(me));
        AssertJUnit.assertTrue("the hand works again", mayCastFrom(h2, ZoneType.Hand));
    }

    @Test
    public void falkenrathGorger() {
        newGame();
        mountains(2);
        final Card gorger = creature("Falkenrath Gorger", me);
        AssertJUnit.assertEquals(201, pt(gorger));
        choices(me).confirm = true;
        final Card perf = inHand("Falkenrath Perforator");
        discard(me, perf);
        AssertJUnit.assertTrue("cast for its madness cost", in(perf, ZoneType.Battlefield));
        AssertJUnit.assertEquals("its mana cost, 1R", 2, tappedLands(me));

        // 2RR needs four lands
        newGame();
        mountains(3);
        creature("Falkenrath Gorger", me);
        choices(me).confirm = true;
        final Card mar = inHand("Falkenrath Marauders");
        discard(me, mar);
        AssertJUnit.assertTrue("three lands can't pay 2RR", in(mar, ZoneType.Graveyard));
        newGame();
        mountains(4);
        creature("Falkenrath Gorger", me);
        choices(me).confirm = true;
        final Card mar2 = inHand("Falkenrath Marauders");
        discard(me, mar2);
        AssertJUnit.assertTrue(in(mar2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(4, tappedLands(me));

        // Only Vampires, only with the Gorger in play
        newGame();
        mountains(4);
        creature("Falkenrath Gorger", me);
        choices(me).confirm = true;
        final Card other = inHand("Goblin Sledder");
        discard(me, other);
        AssertJUnit.assertTrue("not a Vampire", in(other, ZoneType.Graveyard));
        newGame();
        mountains(4);
        choices(me).confirm = true;
        final Card perf2 = inHand("Falkenrath Perforator");
        discard(me, perf2);
        AssertJUnit.assertTrue("no Gorger", in(perf2, ZoneType.Graveyard));
    }

    @Test
    public void falkenrathMarauders() {
        newGame();
        final Card m = castPaying("Falkenrath Marauders", 4);
        AssertJUnit.assertEquals(202, pt(m));
        AssertJUnit.assertTrue(m.hasKeyword(Keyword.FLYING) && m.hasKeyword(Keyword.HASTE));
        attack(me, null, m);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("two counters", 2, p1p1(current(m)));
        AssertJUnit.assertEquals(404, pt(current(m)));
        playUntil(me, PhaseType.MAIN1);
        attack(me, null, current(m));
        AssertJUnit.assertEquals("4 damage", 14, opp.getLife());
        AssertJUnit.assertEquals("two more", 4, p1p1(current(m)));

        // Damage to a creature: no counters
        newGame();
        final Card m2 = creature("Falkenrath Marauders", me);
        final Card blocker = creature("Ornithopter", opp);
        attack(me, Map.of(blocker, m2), m2);
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(0, p1p1(current(m2)));
        AssertJUnit.assertTrue("it dealt damage to the blocker", in(blocker, ZoneType.Graveyard));
    }

    @Test
    public void falkenrathPerforator() {
        newGame();
        final Card p = creature("Falkenrath Perforator", me);
        AssertJUnit.assertEquals(201, pt(p));
        attack(me, null, p);
        AssertJUnit.assertEquals("2 from the trigger, 2 combat damage", 16, opp.getLife());

        newGame();
        final Card p2 = creature("Falkenrath Perforator", me);
        final Card blocker = creature("Woolly Thoctar", opp);
        attack(me, Map.of(blocker, p2), p2);
        AssertJUnit.assertEquals("the trigger doesn't need an unblocked attacker", 18, opp.getLife());
    }

    @Test
    public void fanaticOfMogis() {
        // Devotion to red: Demanding Dragon RR, Goblin Sledder R, and its own R
        newGame();
        creature("Demanding Dragon", me);
        creature("Goblin Sledder", me);
        choices(me).targets = List.of(opp);
        final Card f = castPaying("Fanatic of Mogis", 4);
        AssertJUnit.assertEquals(402, pt(f));
        AssertJUnit.assertEquals("devotion 4", 16, opp.getLife());

        // Any target: a creature, with devotion 1 (its own R)
        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(t);
        castPaying("Fanatic of Mogis", 4);
        AssertJUnit.assertEquals(1, current(t).getDamage());
        AssertJUnit.assertEquals(20, opp.getLife());

        // This spell can't be countered; another creature spell can
        newGame();
        mountains(4);
        choices(me).targets = List.of(opp);
        final SpellAbility spell = put(me, hand("Fanatic of Mogis", me).getFirstSpellAbility(), targeting());
        lands("Island", 2, opp);
        put(opp, hand("Mana Leak", opp).getFirstSpellAbility(), targeting(spell));
        resolve();
        AssertJUnit.assertTrue("it can't be countered", in(spell.getHostCard(), ZoneType.Battlefield));
        AssertJUnit.assertEquals(19, opp.getLife());

        newGame();
        mountains(4);
        final SpellAbility other = put(me, hand("Goblin Heelcutter", me).getFirstSpellAbility(), targeting());
        lands("Island", 2, opp);
        put(opp, hand("Mana Leak", opp).getFirstSpellAbility(), targeting(other));
        resolve();
        AssertJUnit.assertTrue("a control: Mana Leak counters it", in(other.getHostCard(), ZoneType.Graveyard));
    }

    @Test
    public void fanaticalFirebrand() {
        newGame();
        final Card f = castPaying("Fanatical Firebrand", 1);
        AssertJUnit.assertEquals(101, pt(f));
        AssertJUnit.assertTrue(f.hasKeyword(Keyword.HASTE));
        activate(f, "1 damage", opp);
        AssertJUnit.assertTrue("sacrificed", in(f, ZoneType.Graveyard));
        AssertJUnit.assertEquals(19, opp.getLife());

        newGame();
        final Card f2 = creature("Fanatical Firebrand", me);
        final Card t = creature("Woolly Thoctar", opp);
        activate(f2, "1 damage", t);
        AssertJUnit.assertEquals(1, current(t).getDamage());
        AssertJUnit.assertEquals(20, opp.getLife());

        // It taps
        newGame();
        final Card f3 = creature("Fanatical Firebrand", me);
        f3.setTapped(true);
        AssertJUnit.assertFalse(canActivate(me, f3, "1 damage"));
    }

    @Test
    public void faultgrinder() {
        newGame();
        final Card theirLand = lands("Mountain", 1, opp).get(0);
        choices(me).targets = List.of(theirLand);
        final Card f = castPaying("Faultgrinder", 6);
        AssertJUnit.assertEquals(404, pt(f));
        AssertJUnit.assertTrue(f.hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue(f.getType().isCreature() && f.getType().isEnchantment());
        AssertJUnit.assertTrue("a land destroyed", in(theirLand, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(f, ZoneType.Battlefield));

        // Evoke 3R: sacrificed, but the land is destroyed
        newGame();
        final Card land2 = lands("Mountain", 1, opp).get(0);
        choices(me).targets = List.of(land2);
        mountains(4);
        final Card e = hand("Faultgrinder", me);
        cast(me, alternative(e, SpellAbility::isEvoke), null);
        AssertJUnit.assertEquals("evoke 3R", 4, tappedLands(me));
        AssertJUnit.assertTrue("sacrificed", in(e, ZoneType.Graveyard));
        AssertJUnit.assertTrue("its trigger still destroyed the land", in(land2, ZoneType.Graveyard));

        // Flash
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue(canCast(hand("Faultgrinder", me), me));
    }

    @Test
    public void fieryTemper() {
        newGame();
        castPaying("Fiery Temper", 3, opp);
        AssertJUnit.assertEquals(17, opp.getLife());

        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        castPaying("Fiery Temper", 3, t);
        AssertJUnit.assertEquals(3, current(t).getDamage());

        // Madness R
        newGame();
        mountains(1);
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        final Card temper = hand("Fiery Temper", me);
        discard(me, temper);
        AssertJUnit.assertEquals("cast for R: 3 damage", 17, opp.getLife());
        AssertJUnit.assertEquals(1, tappedLands(me));
        AssertJUnit.assertTrue(in(temper, ZoneType.Graveyard));

        // Flash
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue(canCast(hand("Fiery Temper", me), me));
    }

    @Test
    public void fireGiantsFury() {
        newGame();
        mountains(2);
        final Card giant = creature("Cyclops Electromancer", me);
        final Card feeder = creature("Carrion Feeder", me);
        final Card theirGiant = creature("Cyclops Electromancer", opp);
        final Card fury = hand("Fire Giants Fury", me);
        AssertJUnit.assertFalse("a Giant", canTarget(fury, me, feeder));
        AssertJUnit.assertFalse("you control", canTarget(fury, me, theirGiant));
        cast(fury, giant);
        AssertJUnit.assertEquals("+2/+2", 604, pt(current(giant)));
        AssertJUnit.assertTrue(current(giant).hasKeyword(Keyword.TRAMPLE));
        attack(me, null, giant);
        AssertJUnit.assertEquals("6 combat damage", 14, opp.getLife());
        AssertJUnit.assertEquals("exile that many cards", 6, count(me, ZoneType.Exile));
        final List<Card> exiled = List.copyOf(me.getCardsIn(ZoneType.Exile));
        AssertJUnit.assertTrue("playable now", exiled.stream().allMatch(this::maybePlayable));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("and through their turn", exiled.stream().allMatch(this::maybePlayable));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("and my next turn", exiled.stream().allMatch(this::maybePlayable));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("not after the end of my next turn", exiled.stream().noneMatch(this::maybePlayable));

        // That many: the damage dealt to the player, with a blocker
        newGame();
        mountains(2);
        final Card g2 = creature("Cyclops Electromancer", me);
        final Card blocker = creature("Woolly Thoctar", opp);
        cast(hand("Fire Giants Fury", me), g2);
        attack(me, Map.of(blocker, g2), g2);
        AssertJUnit.assertEquals("6 trample damage minus 4 toughness", 18, opp.getLife());
        AssertJUnit.assertEquals(2, count(me, ZoneType.Exile));

        // No damage to a player, no cards
        newGame();
        mountains(2);
        final Card g3 = creature("Cyclops Electromancer", me);
        final Card chump = creature("Woolly Thoctar", opp);
        cast(hand("Fire Giants Fury", me), g3);
        choices(me).attackers = List.of();
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("didn't attack", 0, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue(in(chump, ZoneType.Battlefield));
    }

    @Test
    public void firedrinkerSatyr() {
        newGame();
        final Card s = creature("Firedrinker Satyr", me);
        final Card src = creature("Woolly Thoctar", opp);
        AssertJUnit.assertEquals(201, pt(s));
        damage(src, current(s), 1, false);
        AssertJUnit.assertEquals("dealt 1: it deals 1 to me", 19, me.getLife());

        newGame();
        final Card s2 = creature("Firedrinker Satyr", me);
        final Card src2 = creature("Woolly Thoctar", opp);
        damage(src2, current(s2), 3, false);
        AssertJUnit.assertEquals("dealt 3: it deals 3 to me", 17, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());

        // 1R: +1/+0 and 1 damage to you
        newGame();
        mountains(4);
        final Card s3 = creature("Firedrinker Satyr", me);
        activate(s3, "deals 1 damage to you");
        AssertJUnit.assertEquals(301, pt(current(s3)));
        AssertJUnit.assertEquals("1 damage to me, and no more from being dealt damage", 19, me.getLife());
        activate(s3, "deals 1 damage to you");
        AssertJUnit.assertEquals(401, pt(current(s3)));
        AssertJUnit.assertEquals(18, me.getLife());
        AssertJUnit.assertEquals(4, tappedLands(me));
    }

    @Test
    public void flameJab() {
        newGame();
        final Card feeder = creature("Arbor Elf", opp);
        castPaying("Flame Jab", 1, feeder);
        AssertJUnit.assertTrue("exiled instead of dying", in(feeder, ZoneType.Exile));

        newGame();
        castPaying("Flame Jab", 1, opp);
        AssertJUnit.assertEquals(19, opp.getLife());

        // This turn: a creature dealt damage that dies later this turn is exiled
        newGame();
        mountains(1);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Flame Jab", me), t);
        AssertJUnit.assertEquals(1, current(t).getDamage());
        kill(t);
        AssertJUnit.assertTrue("exiled", in(t, ZoneType.Exile));

        // A control: another creature goes to the graveyard
        newGame();
        final Card c = creature("Woolly Thoctar", opp);
        kill(c);
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));

        // Not after this turn
        newGame();
        mountains(1);
        final Card t2 = creature("Woolly Thoctar", opp);
        cast(hand("Flame Jab", me), t2);
        playUntil(opp, PhaseType.MAIN1);
        kill(t2);
        AssertJUnit.assertTrue("next turn it dies normally", in(t2, ZoneType.Graveyard));

        // Retrace: discard a land card
        newGame();
        mountains(1);
        final Card jab = grave("Flame Jab", me);
        final Card land = hand("Mountain", me);
        cast(me, withOptionalCosts(current(jab)), targeting(opp));
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertTrue("discarded the land", in(land, ZoneType.Graveyard));
        AssertJUnit.assertTrue("Flame Jab is in the graveyard again", in(jab, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tappedLands(me));
    }

    @Test
    public void flameRift() {
        newGame();
        castPaying("Flame Rift", 2);
        AssertJUnit.assertEquals(16, opp.getLife());
        AssertJUnit.assertEquals(16, me.getLife());
    }

    @Test
    public void flameWave() {
        newGame();
        final Card mine = creature("Woolly Thoctar", me);
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Arbor Elf", opp);
        final Card huge = creature("Woolly Thoctar", opp);
        addCounters(huge, CounterEnumType.P1P1, 6);
        castPaying("Flame Wave", 7, opp);
        AssertJUnit.assertEquals("7 damage to a creature that survives", 7, current(huge).getDamage());
        AssertJUnit.assertEquals("7 damage to the player", 13, opp.getLife());
        AssertJUnit.assertTrue(in(a, ZoneType.Graveyard) && in(b, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not mine", in(mine, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, current(mine).getDamage());
        AssertJUnit.assertEquals(20, me.getLife());

        // Targeting me: my creatures and me
        newGame();
        final Card mine2 = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        castPaying("Flame Wave", 7, me);
        AssertJUnit.assertEquals(13, me.getLife());
        AssertJUnit.assertTrue(in(mine2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, current(theirs).getDamage());
    }

    @Test
    public void flamekinBrawler() {
        newGame();
        final Card b = castPaying("Flamekin Brawler", 1);
        AssertJUnit.assertEquals(2, pt(b));
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.MENACE) && b.hasKeyword(Keyword.HASTE));
        mountains(2);
        activate(b, "+1/+0");
        AssertJUnit.assertEquals(102, pt(current(b)));
        activate(b, "+1/+0");
        AssertJUnit.assertEquals(202, pt(current(b)));
        attack(me, null, current(b));
        AssertJUnit.assertEquals("haste and 2 power", 18, opp.getLife());

        // Menace
        newGame();
        final Card m = creature("Flamekin Brawler", me);
        final Card b1 = creature("Ornithopter", opp);
        final Card b2 = creature("Ornithopter", opp);
        final Combat one = new Combat(me);
        one.addAttacker(current(m), opp);
        one.addBlocker(current(m), current(b1));
        AssertJUnit.assertNotNull("one blocker", CombatUtil.validateBlocks(one, opp));
        final Combat two = new Combat(me);
        two.addAttacker(current(m), opp);
        two.addBlocker(current(m), current(b1));
        two.addBlocker(current(m), current(b2));
        AssertJUnit.assertNull("two blockers", CombatUtil.validateBlocks(two, opp));
    }

    @Test
    public void flamewakePhoenix() {
        newGame();
        final Card p = castPaying("Flamewake Phoenix", 3);
        AssertJUnit.assertEquals(202, pt(p));
        AssertJUnit.assertTrue(p.hasKeyword(Keyword.FLYING) && p.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse("it must attack", CombatUtil.validateAttackers(new Combat(me)));
        final Combat c = new Combat(me);
        c.addAttacker(current(p), opp);
        AssertJUnit.assertTrue(CombatUtil.validateAttackers(c));

        // Ferocious: back from the graveyard for R at my beginning of combat
        newGame();
        mountains(1);
        final Card gy = grave("Flamewake Phoenix", me);
        creature("Woolly Thoctar", me);
        choices(me).confirm = true;
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertTrue("returned", in(gy, ZoneType.Battlefield));
        AssertJUnit.assertEquals("paid R", 1, tappedLands(me));

        // No creature with power 4
        newGame();
        mountains(1);
        final Card gy2 = grave("Flamewake Phoenix", me);
        creature("Carrion Feeder", me);
        choices(me).confirm = true;
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertTrue("not ferocious", in(gy2, ZoneType.Graveyard));

        // Power 3 is not enough
        newGame();
        mountains(1);
        final Card gy6 = grave("Flamewake Phoenix", me);
        creature("Goblin Heelcutter", me);
        choices(me).confirm = true;
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertTrue("power 3 isn't 4", in(gy6, ZoneType.Graveyard));

        // Declined; and no mana
        newGame();
        mountains(1);
        final Card gy3 = grave("Flamewake Phoenix", me);
        creature("Woolly Thoctar", me);
        choices(me).confirm = false;
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertTrue("a may", in(gy3, ZoneType.Graveyard));
        newGame();
        final Card gy4 = grave("Flamewake Phoenix", me);
        creature("Woolly Thoctar", me);
        choices(me).confirm = true;
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertTrue("no R to pay", in(gy4, ZoneType.Graveyard));

        // Only on my turn
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        mountains(1);
        final Card gy5 = grave("Flamewake Phoenix", me);
        creature("Woolly Thoctar", me);
        choices(me).confirm = true;
        playUntil(opp, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertTrue("not on their turn", in(gy5, ZoneType.Graveyard));
    }

    @Test
    public void flaringPain() {
        // A control: the Hydra prevents combat damage dealt to it
        newGame();
        final Card hydra0 = creature("Ironscale Hydra", me);
        final Card src0 = creature("Woolly Thoctar", opp);
        damage(src0, current(hydra0), 2, true);
        AssertJUnit.assertEquals(0, current(hydra0).getDamage());
        AssertJUnit.assertEquals(1, p1p1(current(hydra0)));

        // Damage can't be prevented this turn
        newGame();
        mountains(2);
        final Card hydra = creature("Ironscale Hydra", me);
        final Card src = creature("Woolly Thoctar", opp);
        cast(hand("Flaring Pain", me));
        AssertJUnit.assertEquals(2, tappedLands(me));
        damage(src, current(hydra), 2, true);
        AssertJUnit.assertEquals("not prevented", 2, current(hydra).getDamage());
        playUntil(opp, PhaseType.MAIN1);
        damage(src, current(hydra), 2, true);
        AssertJUnit.assertEquals("only this turn: prevented again", 0, current(hydra).getDamage());

        // Flashback R, and Flaring Pain is exiled
        newGame();
        mountains(1);
        final Card fp = grave("Flaring Pain", me);
        final Card hydra2 = creature("Ironscale Hydra", me);
        final Card src2 = creature("Woolly Thoctar", opp);
        cast(me, alternative(fp, SpellAbility::isFlashback), null);
        AssertJUnit.assertEquals(1, tappedLands(me));
        AssertJUnit.assertTrue(in(fp, ZoneType.Exile));
        damage(src2, current(hydra2), 2, true);
        AssertJUnit.assertEquals(2, current(hydra2).getDamage());

        // Flash
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue(canCast(hand("Flaring Pain", me), me));
    }

    @Test
    public void flayerOfTheHatebound() {
        // Undying: back with a counter, 5 power
        newGame();
        final Card f = castPaying("Flayer of the Hatebound", 6);
        AssertJUnit.assertEquals(402, pt(f));
        choices(me).targets = List.of(opp);
        kill(f);
        AssertJUnit.assertTrue("undying", in(f, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, p1p1(current(f)));
        AssertJUnit.assertEquals("it entered from the graveyard: 5 damage", 15, opp.getLife());
        kill(f);
        AssertJUnit.assertTrue("with a counter it stays dead", in(f, ZoneType.Graveyard));
        AssertJUnit.assertEquals(15, opp.getLife());

        // Another creature of mine entering from my graveyard: its power in damage
        newGame();
        creature("Flayer of the Hatebound", me);
        choices(me).targets = List.of(opp);
        final Card w = grave("Woolly Thoctar", me);
        game.getAction().moveToPlay(current(w), null, null);
        resolve();
        AssertJUnit.assertTrue(in(w, ZoneType.Battlefield));
        AssertJUnit.assertEquals("6 damage", 14, opp.getLife());

        // From the hand, no
        enter("Woolly Thoctar", me);
        AssertJUnit.assertEquals(14, opp.getLife());

        // Their creature, from their graveyard, no
        final Card theirs = grave("Woolly Thoctar", opp);
        game.getAction().moveToPlay(current(theirs), null, null);
        resolve();
        AssertJUnit.assertEquals(14, opp.getLife());

        // Itself, from the graveyard
        newGame();
        choices(me).targets = List.of(opp);
        final Card f2 = grave("Flayer of the Hatebound", me);
        game.getAction().moveToPlay(current(f2), null, null);
        resolve();
        AssertJUnit.assertEquals("4 damage", 16, opp.getLife());
    }

    @Test
    public void fling() {
        newGame();
        mountains(2);
        final Card elf = creature("Arbor Elf", me);
        addCounters(elf, CounterEnumType.P1P1, 2);
        AssertJUnit.assertEquals(303, pt(current(elf)));
        cast(hand("Fling", me), opp);
        AssertJUnit.assertEquals(2, tappedLands(me));
        AssertJUnit.assertTrue("sacrificed", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("its power, 3", 17, opp.getLife());

        newGame();
        mountains(2);
        creature("Woolly Thoctar", me);
        cast(hand("Fling", me), opp);
        AssertJUnit.assertEquals("its power, 6", 14, opp.getLife());

        newGame();
        mountains(2);
        final Card elf2 = creature("Arbor Elf", me);
        addCounters(elf2, CounterEnumType.P1P1, 2);
        final Card target = creature("Woolly Thoctar", opp);
        cast(hand("Fling", me), target);
        AssertJUnit.assertEquals("3 damage to a creature", 3, current(target).getDamage());

        // No creature to sacrifice: it can't be cast
        newGame();
        mountains(2);
        final SpellAbility sa = hand("Fling", me).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse(forge.ai.ComputerUtil.handlePlayingSpellAbility(me, sa, null));

        // Flash
        newGame();
        creature("Arbor Elf", me);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue(canCast(hand("Fling", me), me));
    }

    @Test
    public void forkedBolt() {
        newGame();
        mountains(2);
        final Card a = creature("Arbor Elf", opp);
        final Card b = creature("Arbor Elf", opp);
        final Card fb = hand("Forked Bolt", me);
        AssertJUnit.assertEquals("one or two targets", 2, fb.getFirstSpellAbility().getMaxTargets());
        cast(me, fb.getFirstSpellAbility(), sa -> {
            sa.getTargets().add(a);
            sa.getTargets().add(b);
            sa.addDividedAllocation(a, 1);
            sa.addDividedAllocation(b, 1);
        });
        AssertJUnit.assertEquals("cost R", 1, tappedLands(me));
        AssertJUnit.assertTrue(in(a, ZoneType.Graveyard) && in(b, ZoneType.Graveyard));

        newGame();
        mountains(1);
        final Card fb2 = hand("Forked Bolt", me);
        cast(me, fb2.getFirstSpellAbility(), sa -> {
            sa.getTargets().add(opp);
            sa.addDividedAllocation(opp, 2);
        });
        AssertJUnit.assertEquals(18, opp.getLife());

        newGame();
        mountains(1);
        final Card t = creature("Woolly Thoctar", opp);
        final Card fb3 = hand("Forked Bolt", me);
        cast(me, fb3.getFirstSpellAbility(), sa -> {
            sa.getTargets().add(t);
            sa.getTargets().add(opp);
            sa.addDividedAllocation(t, 1);
            sa.addDividedAllocation(opp, 1);
        });
        AssertJUnit.assertEquals(1, current(t).getDamage());
        AssertJUnit.assertEquals(19, opp.getLife());
    }

    @Test
    public void fullThrottle() {
        // Cast in main 1: three extra combats, and the regular one: four attacks
        newGame();
        mountains(6);
        final Card feeder = creature("Carrion Feeder", me);
        cast(hand("Full Throttle", me));
        AssertJUnit.assertEquals(6, tappedLands(me));
        final Card sleeper = creature("Arbor Elf", me);
        sleeper.setTapped(true);
        choices(me).attackers = List.of(feeder);
        playUntil(me, PhaseType.MAIN2);
        choices(me).attackers = List.of();
        AssertJUnit.assertEquals("four combats, one damage each", 16, opp.getLife());
        AssertJUnit.assertTrue("only creatures that attacked are untapped", current(sleeper).isTapped());

        // Cast in main 2: three more combats after it
        newGame();
        mountains(6);
        final Card f2 = creature("Carrion Feeder", me);
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals(20, opp.getLife());
        cast(hand("Full Throttle", me));
        choices(me).attackers = List.of(f2);
        playUntil(me, PhaseType.END_OF_TURN);
        choices(me).attackers = List.of();
        AssertJUnit.assertEquals("three combats", 17, opp.getLife());
    }

    @Test
    public void gazeOfAdamaro() {
        newGame();
        mountains(4);
        hand("Woolly Thoctar", opp);
        hand("Woolly Thoctar", opp);
        hand("Woolly Thoctar", opp);
        AssertJUnit.assertEquals(3, count(opp, ZoneType.Hand));
        cast(hand("Gaze of Adamaro", me), opp);
        AssertJUnit.assertEquals(4, tappedLands(me));
        AssertJUnit.assertEquals("twice 3 cards", 14, opp.getLife());

        // Their hand, even when it's me
        newGame();
        mountains(4);
        hand("Woolly Thoctar", me);
        hand("Woolly Thoctar", me);
        hand("Woolly Thoctar", opp);
        cast(hand("Gaze of Adamaro", me), me);
        AssertJUnit.assertEquals("twice my 2 other cards", 16, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());

        // Flash
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue(canCast(hand("Gaze of Adamaro", me), me));
    }

    @Test
    public void ghituLavarunner() {
        newGame();
        final Card g = creature("Ghitu Lavarunner", me);
        AssertJUnit.assertEquals(102, pt(current(g)));
        AssertJUnit.assertFalse(current(g).hasKeyword(Keyword.HASTE));
        grave("Searing Touch", me);
        resolve();
        AssertJUnit.assertEquals("one sorcery card", 102, pt(current(g)));
        grave("Flame Rift", me);
        resolve();
        AssertJUnit.assertEquals("two: +1/+0", 202, pt(current(g)));
        AssertJUnit.assertTrue("and haste", current(g).hasKeyword(Keyword.HASTE));

        // Only my sorcery cards
        newGame();
        final Card g2 = creature("Ghitu Lavarunner", me);
        grave("Woolly Thoctar", me);
        grave("Woolly Thoctar", me);
        grave("Flame Rift", opp);
        grave("Flame Rift", opp);
        grave("Searing Touch", me);
        resolve();
        AssertJUnit.assertEquals("creature cards and their sorceries don't count", 102, pt(current(g2)));
        AssertJUnit.assertFalse(current(g2).hasKeyword(Keyword.HASTE));
    }

    @Test
    public void gloriousEnd() {
        newGame();
        mountains(2);
        final Card w = creature("Woolly Thoctar", me);
        current(w).setDamage(3);
        final int turn = game.getPhaseHandler().getTurn();
        cast(hand("Glorious End", me));
        AssertJUnit.assertEquals(2, tappedLands(me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("the turn ended", turn + 1, game.getPhaseHandler().getTurn());
        AssertJUnit.assertEquals("damage wore off", 0, current(w).getDamage());
        AssertJUnit.assertFalse("not yet", me.hasLost());
        AssertJUnit.assertFalse(opp.hasLost());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("their end step is not mine", me.hasLost());
        AssertJUnit.assertFalse(opp.hasLost());
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("at my next end step I lose", me.hasLost());
        AssertJUnit.assertFalse(opp.hasLost());

        // Flash
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue(canCast(hand("Glorious End", me), me));
    }

    @Test
    public void goForBlood() {
        newGame();
        mountains(2);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card spell = hand("Go for Blood", me);
        AssertJUnit.assertFalse("my creature first", canTarget(spell, me, theirs));
        final SpellAbility second = spell.getFirstSpellAbility().getSubAbility();
        second.setActivatingPlayer(me);
        AssertJUnit.assertTrue("then a creature I don't control", second.canTarget(theirs));
        AssertJUnit.assertFalse("not one I control", second.canTarget(mine));
        cast(spell, mine, theirs);
        AssertJUnit.assertEquals(2, tappedLands(me));
        AssertJUnit.assertTrue("6 damage", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals("it doesn't fight", 0, current(mine).getDamage());

        newGame();
        mountains(2);
        final Card small = creature("Carrion Feeder", me);
        final Card big = creature("Woolly Thoctar", opp);
        cast(hand("Go for Blood", me), small, big);
        AssertJUnit.assertEquals("its power, 1", 1, current(big).getDamage());
        AssertJUnit.assertEquals(0, current(small).getDamage());

        // Cycling 1
        newGame();
        mountains(1);
        activate(hand("Go for Blood", me), "Cycling");
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, tappedLands(me));
    }

    @Test
    public void goblinArsonist() {
        newGame();
        final Card a = creature("Goblin Arsonist", me);
        AssertJUnit.assertEquals(101, pt(a));
        AssertJUnit.assertTrue(a.getType().hasSubtype("Goblin") && a.getType().hasSubtype("Artificer"));
        AssertJUnit.assertFalse(a.getType().hasSubtype("Shaman"));
        choices(me).targets = List.of(opp);
        kill(a);
        AssertJUnit.assertEquals(19, opp.getLife());

        newGame();
        final Card a2 = creature("Goblin Arsonist", me);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).targets = List.of(elf);
        kill(a2);
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void goblinBanneret() {
        newGame();
        final Card ban = creature("Goblin Banneret", me);
        final Card orn = creature("Ornithopter", me);
        AssertJUnit.assertTrue(ban.hasKeyword(Keyword.MENTOR));
        choices(me).targets = List.of(orn);
        attack(me, null, ban, orn);
        AssertJUnit.assertEquals("mentor: a counter on the lesser attacker", 1, p1p1(current(orn)));
        AssertJUnit.assertEquals(0, p1p1(current(ban)));

        // Equal power is not lesser
        newGame();
        final Card ban2 = creature("Goblin Banneret", me);
        final Card feeder = creature("Carrion Feeder", me);
        choices(me).targets = List.of(feeder);
        attack(me, null, ban2, feeder);
        AssertJUnit.assertEquals(0, p1p1(current(feeder)));

        // 1R: +2/+0 and haste; a greater power makes the others lesser
        newGame();
        final Card ban3 = castPaying("Goblin Banneret", 1);
        mountains(2);
        activate(ban3, "+2/+0");
        AssertJUnit.assertEquals(301, pt(current(ban3)));
        AssertJUnit.assertTrue(current(ban3).hasKeyword(Keyword.HASTE));
        final Card feeder3 = creature("Carrion Feeder", me);
        choices(me).targets = List.of(feeder3);
        attack(me, null, current(ban3), feeder3);
        AssertJUnit.assertEquals("haste: 3 and 2 damage (the counter lands first)", 15, opp.getLife());
        AssertJUnit.assertEquals(1, p1p1(current(feeder3)));
    }

    @Test
    public void goblinCratermaker() {
        newGame();
        mountains(1);
        final Card c = creature("Goblin Cratermaker", me);
        final Card t = creature("Woolly Thoctar", opp);
        choices(me).modes.add("2 damage to target creature");
        activate(c, "", opp, t);
        AssertJUnit.assertEquals(1, tappedLands(me));
        AssertJUnit.assertTrue("sacrificed", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2 damage to the creature, not the player", 2, current(t).getDamage());
        AssertJUnit.assertEquals(20, opp.getLife());

        // Destroy target colorless nonland permanent
        newGame();
        mountains(1);
        final Card c2 = creature("Goblin Cratermaker", me);
        final Card colored = creature("Woolly Thoctar", opp);
        final Card orn = creature("Ornithopter", opp);
        choices(me).modes.add("Destroy target colorless nonland permanent");
        activate(c2, "", colored, orn);
        AssertJUnit.assertTrue("colorless", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not colored", in(colored, ZoneType.Battlefield));

        // Not a land
        newGame();
        mountains(1);
        final Card c3 = creature("Goblin Cratermaker", me);
        final Card wastes = lands("Wastes", 1, opp).get(0);
        final Card orn2 = creature("Ornithopter", opp);
        choices(me).modes.add("Destroy target colorless nonland permanent");
        activate(c3, "", wastes, orn2);
        AssertJUnit.assertTrue("a colorless land isn't a target", in(wastes, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(orn2, ZoneType.Graveyard));
    }

    @Test
    public void goblinFirebug() {
        newGame();
        final Card f = castPaying("Goblin Firebug", 1);
        mountains(1);
        lands("Mountain", 2, opp);
        AssertJUnit.assertEquals(202, pt(f));
        AssertJUnit.assertTrue(f.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(f.getType().hasSubtype("Goblin"));
        AssertJUnit.assertFalse(f.getType().hasSubtype("Warrior"));
        kill(f);
        AssertJUnit.assertEquals("I sacrificed a land", 1, landsInPlay(me));
        AssertJUnit.assertEquals("not theirs", 2, landsInPlay(opp));
    }

    @Test
    public void goblinFireslinger() {
        newGame();
        final Card f = castPaying("Goblin Fireslinger", 1);
        AssertJUnit.assertEquals(101, pt(f));
        AssertJUnit.assertTrue(f.hasKeyword(Keyword.HASTE));
        activate(f, "1 damage to target player", opp);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertFalse("it taps", canActivate(me, f, "1 damage to target player"));
        untapAll(me);
        activate(f, "1 damage to target player", me);
        AssertJUnit.assertEquals("any player", 19, me.getLife());
        AssertJUnit.assertEquals(19, opp.getLife());

        // Not a creature
        newGame();
        final Card f2 = creature("Goblin Fireslinger", me);
        final Card t = creature("Woolly Thoctar", opp);
        final SpellAbility ping = ability(f2, "1 damage");
        ping.setActivatingPlayer(me);
        AssertJUnit.assertFalse("players only", ping.canTarget(t));
    }

    @Test
    public void goblinHeelcutter() {
        newGame();
        final Card h = creature("Goblin Heelcutter", me);
        final Card blocker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertEquals(302, pt(h));
        choices(me).targets = List.of(blocker);
        choices(me).attackers = List.of(h);
        choices(opp).blocks = null;
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("unblocked", 17, opp.getLife());
        AssertJUnit.assertTrue(in(h, ZoneType.Battlefield));
        AssertJUnit.assertFalse("it can't block this turn", canBlock(current(blocker)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("only this turn", canBlock(current(blocker)));

        // A control: with no target, their Thoctar blocks and kills it
        newGame();
        final Card h2 = creature("Goblin Heelcutter", me);
        creature("Woolly Thoctar", opp);
        choices(me).targets = List.of();
        choices(me).attackers = List.of(h2);
        choices(opp).blocks = null;
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertTrue("blocked and killed", in(h2, ZoneType.Graveyard));

        // Dash 2R
        newGame();
        mountains(3);
        final Card d = hand("Goblin Heelcutter", me);
        cast(me, alternative(d, SpellAbility::isDash), null);
        AssertJUnit.assertEquals("dash 2R", 3, tappedLands(me));
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.HASTE));
        choices(me).targets = List.of();
        attack(me, null, current(d));
        AssertJUnit.assertEquals(17, opp.getLife());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("returned at the end step", in(d, ZoneType.Hand));
    }

    @Test
    public void goblinMatron() {
        newGame();
        library(me, "Goblin Sledder");
        choices(me).confirm = true;
        choices(me).prefer = called("Goblin Sledder");
        final Card m = castPaying("Goblin Matron", 3);
        AssertJUnit.assertEquals(101, pt(m));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Goblin Sledder"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        // "You may"
        newGame();
        library(me, "Goblin Sledder");
        choices(me).confirm = false;
        choices(me).prefer = called("Goblin Sledder");
        castPaying("Goblin Matron", 3);
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));

        // Only Goblin cards
        newGame();
        library(me, "Arbor Elf");
        choices(me).confirm = true;
        choices(me).prefer = called("Arbor Elf");
        castPaying("Goblin Matron", 3);
        AssertJUnit.assertEquals("no Goblin in the library", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void goblinRally() {
        newGame();
        mountains(4);
        cast(handX("Goblin Rally", 3));
        AssertJUnit.assertEquals("X = 3 and R", 4, tappedLands(me));
        AssertJUnit.assertEquals(3, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.getType().hasSubtype("Goblin"));
            AssertJUnit.assertTrue("red", t.getColor().hasAnyColor(forge.card.MagicColor.RED));
            t.setSickness(false);
        }
        final Card one = tokens(me).get(0);
        final Card two = tokens(me).get(1);
        final Combat alone = new Combat(me);
        alone.addAttacker(current(one), opp);
        AssertJUnit.assertFalse("can't attack alone", CombatUtil.validateAttackers(alone));
        final Combat together = new Combat(me);
        together.addAttacker(current(one), opp);
        together.addAttacker(current(two), opp);
        AssertJUnit.assertTrue("with another creature", CombatUtil.validateAttackers(together));

        // X = 0 is no tokens
        newGame();
        mountains(1);
        cast(handX("Goblin Rally", 0));
        AssertJUnit.assertEquals(0, tokens(me).size());

        // Flashback XRRR
        newGame();
        mountains(5);
        final Card rally = grave("Goblin Rally", me);
        final SpellAbility fb = alternative(rally, SpellAbility::isFlashback);
        fb.setXManaCostPaid(2);
        cast(me, fb, null);
        AssertJUnit.assertEquals("flashback 2RRR", 5, tappedLands(me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertTrue("exiled", in(rally, ZoneType.Exile));
    }

    @Test
    public void goblinSledder() {
        newGame();
        final Card s = creature("Goblin Sledder", me);
        final Card t = creature("Woolly Thoctar", opp);
        AssertJUnit.assertEquals(101, pt(s));
        activate(s, "gets +1/+1", t);
        AssertJUnit.assertTrue("sacrificed itself", in(s, ZoneType.Graveyard));
        AssertJUnit.assertEquals("+1/+1", 705, pt(current(t)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn", 604, pt(current(t)));

        // Another Goblin, and a creature of mine
        newGame();
        final Card s2 = creature("Goblin Sledder", me);
        final Card s3 = creature("Goblin Sledder", me);
        final Card big = creature("Woolly Thoctar", me);
        activate(s2, "gets +1/+1", big);
        AssertJUnit.assertEquals("one Goblin sacrificed", 2, creaturesInPlay(me));
        AssertJUnit.assertEquals(705, pt(current(big)));
        AssertJUnit.assertTrue(in(s2, ZoneType.Graveyard) != in(s3, ZoneType.Graveyard));
    }

    @Test
    public void goblinSpymaster() {
        newGame();
        final Card spy = creature("Goblin Spymaster", me);
        AssertJUnit.assertEquals(201, pt(spy));
        AssertJUnit.assertTrue(spy.hasKeyword(Keyword.FIRST_STRIKE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("they get a token", 1, tokens(opp).size());
        AssertJUnit.assertEquals(0, tokens(me).size());
        final Card tok = tokens(opp).get(0);
        AssertJUnit.assertEquals(101, pt(tok));
        AssertJUnit.assertTrue(tok.getType().hasSubtype("Goblin") && tok.getType().hasSubtype("Rogue"));
        AssertJUnit.assertTrue(tok.getColor().hasAnyColor(forge.card.MagicColor.RED));
        AssertJUnit.assertTrue(tok.hasKeyword(Keyword.HASTE));

        // Creatures they control attack each combat if able
        final Card other = creature("Woolly Thoctar", opp);
        final Combat one = new Combat(opp);
        one.addAttacker(current(tok), me);
        AssertJUnit.assertFalse("the Thoctar must attack too", CombatUtil.validateAttackers(one));
        final Combat both = new Combat(opp);
        both.addAttacker(current(tok), me);
        both.addAttacker(current(other), me);
        AssertJUnit.assertTrue(CombatUtil.validateAttackers(both));
        AssertJUnit.assertTrue("mine don't have to", CombatUtil.validateAttackers(new Combat(me)));

        // Not at my upkeep; one for each Spymaster
        choices(opp).attackers = null; // their creatures must attack: the AI declares them
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(0, tokens(me).size());
        newGame();
        creature("Goblin Spymaster", me);
        creature("Goblin Spymaster", me);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(2, tokens(opp).size());
    }

    @Test
    public void goblinTombRaider() {
        newGame();
        final Card g = creature("Goblin Tomb Raider", me);
        AssertJUnit.assertEquals(102, pt(current(g)));
        AssertJUnit.assertFalse(current(g).hasKeyword(Keyword.HASTE));
        creature("Ornithopter", opp);
        resolve();
        AssertJUnit.assertEquals("their artifact doesn't count", 102, pt(current(g)));
        creature("Ornithopter", me);
        resolve();
        AssertJUnit.assertEquals("an artifact: +1/+0", 202, pt(current(g)));
        AssertJUnit.assertTrue("and haste", current(g).hasKeyword(Keyword.HASTE));
        kill(g);
        AssertJUnit.assertEquals("a Treasure when it dies", 1, treasures(me));

        newGame();
        final Card g2 = creature("Goblin Tomb Raider", me);
        kill(g2);
        AssertJUnit.assertEquals(1, treasures(me));
        AssertJUnit.assertEquals(0, treasures(opp));
    }

    @Test
    public void goblinWarParty() {
        newGame();
        choices(me).modes.add("Create three");
        castPaying("Goblin War Party", 4);
        AssertJUnit.assertEquals(3, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(t));
        }

        newGame();
        final Card mine = creature("Carrion Feeder", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        choices(me).modes.add("Creatures you control get");
        castPaying("Goblin War Party", 4);
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertEquals("+3/+0", 401, pt(current(mine)));
        AssertJUnit.assertTrue("and haste", current(mine).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("not theirs", 604, pt(current(theirs)));

        // Entwine 2R: both
        newGame();
        mountains(7);
        final Card mine2 = creature("Carrion Feeder", me);
        cast(me, withOptionalCosts(hand("Goblin War Party", me)), null);
        AssertJUnit.assertEquals("3R and 2R", 7, tappedLands(me));
        AssertJUnit.assertEquals(3, tokens(me).size());
        AssertJUnit.assertEquals(401, pt(current(mine2)));
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("the new tokens get +3/+0 too", 401, pt(current(t)));
            AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.HASTE));
        }
    }

    @Test
    public void granulate() {
        newGame();
        mountains(4);
        final Card orn = creature("Ornithopter", me);
        final Card brain = enter("Brainstone", me);
        final Card tower = enter("Tower of Fortunes", opp);
        final Card bell = enter("Temple Bell", me);
        final Card archive = enter("Hedron Archive", opp);
        final Card land = lands("Mountain", 1, opp).get(0);
        choices(me).number = 3;
        cast(hand("Granulate", me));
        AssertJUnit.assertEquals(4, tappedLands(me));
        AssertJUnit.assertTrue("mana value 0", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertTrue("mana value 1", in(brain, ZoneType.Graveyard));
        AssertJUnit.assertTrue("mana value 2, theirs", in(tower, ZoneType.Graveyard));
        AssertJUnit.assertTrue("less than 3: not 3", in(bell, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not 4", in(archive, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not a nonland artifact", in(land, ZoneType.Battlefield));

        newGame();
        mountains(4);
        final Card bell2 = enter("Temple Bell", me);
        final Card archive2 = enter("Hedron Archive", opp);
        choices(me).number = 5;
        cast(hand("Granulate", me));
        AssertJUnit.assertTrue(in(bell2, ZoneType.Graveyard) && in(archive2, ZoneType.Graveyard));

        newGame();
        mountains(4);
        final Card orn3 = creature("Ornithopter", opp);
        choices(me).number = 0;
        cast(hand("Granulate", me));
        AssertJUnit.assertTrue("nothing is less than 0", in(orn3, ZoneType.Battlefield));
    }

    @Test
    public void graviticPunch() {
        newGame();
        mountains(3);
        final Card big = creature("Woolly Thoctar", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card punch = hand("Gravitic Punch", me);
        AssertJUnit.assertFalse("a creature you control", canTarget(punch, me, theirs));
        cast(punch, big, opp);
        AssertJUnit.assertEquals(3, tappedLands(me));
        AssertJUnit.assertEquals("its power, 6", 14, opp.getLife());
        AssertJUnit.assertEquals(0, current(big).getDamage());

        // Jump-start
        newGame();
        mountains(3);
        final Card small = creature("Carrion Feeder", me);
        final Card gp = grave("Gravitic Punch", me);
        final Card pitch = hand("Woolly Thoctar", me);
        cast(me, withOptionalCosts(current(gp)), targeting(small, opp));
        AssertJUnit.assertEquals("its power, 1", 19, opp.getLife());
        AssertJUnit.assertTrue(in(gp, ZoneType.Exile));
        AssertJUnit.assertTrue(in(pitch, ZoneType.Graveyard));
        AssertJUnit.assertEquals(3, tappedLands(me));
    }

    @Test
    public void hellsparkElemental() {
        newGame();
        final Card h = castPaying("Hellspark Elemental", 2);
        AssertJUnit.assertEquals(301, pt(h));
        AssertJUnit.assertTrue(h.hasKeyword(Keyword.TRAMPLE) && h.hasKeyword(Keyword.HASTE));
        attack(me, null, h);
        AssertJUnit.assertEquals(17, opp.getLife());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("sacrificed at the end step", in(h, ZoneType.Graveyard));

        // Encore 1R
        newGame();
        mountains(2);
        final Card e = grave("Hellspark Elemental", me);
        activate(e, "Encore");
        AssertJUnit.assertEquals(2, tappedLands(me));
        AssertJUnit.assertTrue(in(e, ZoneType.Exile));
        final Card copy = tokens(me).get(0);
        AssertJUnit.assertEquals("Hellspark Elemental", copy.getName());
        AssertJUnit.assertTrue(copy.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse("it must attack", CombatUtil.validateAttackers(new Combat(me)));
        choices(me).attackers = List.of(copy);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("it attacked", 17, opp.getLife());
        AssertJUnit.assertTrue("sacrificed at the end step", tokens(me).isEmpty());

        // Sorcery speed
        newGame();
        final Card e2 = grave("Hellspark Elemental", me);
        playUntil(opp, PhaseType.MAIN1);
        mountains(2);
        AssertJUnit.assertFalse("not on their turn", canActivate(me, e2, "Encore"));
    }
}
