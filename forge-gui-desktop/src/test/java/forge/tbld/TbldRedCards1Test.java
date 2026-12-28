package forge.tbld;

import forge.card.MagicColor;
import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.function.Predicate;

/** Red TBLD cards, first batch: each card's abilities played in an engine game and checked against its text. */
public class TbldRedCards1Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Abbot of Keral Keep", "Aethertorch Renegade", "Aggressive Mining", "Akroan Conscriptor",
            "Akroan Crusader", "Apex of Power", "Apocalypse", "Arc Trail", "Arcbond", "Arena Athlete",
            "Ashling the Pilgrim", "Assault Strobe", "Atog", "Banners Raised", "Barbed Lightning", "Barrage Tyrant",
            "Battle Hymn", "Bearer of the Heavens", "Blaze", "Blood Aspirant", "Bomber Corps", "Breath of Fury",
            "Brimstone Volley", "Burning Anger", "Captain Ripley Vance", "Cathartic Pyre", "Cathartic Reunion",
            "Combust", "Count on Luck", "Crash Through");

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

    private boolean owns(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().anyMatch(c -> named(c, name));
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

    private static boolean canTarget(final Card spell, final Player p, final GameObject target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    /** Whether the ability (an activated ability or a keyword's) can be played now from where the card is. */
    private boolean canActivate(final Card c, final String text) {
        return current(c).getAllPossibleAbilities(me, true).stream().anyMatch(sa -> sa.getDescription().contains(text));
    }

    /** Casts the card from the hand with exactly this many Mountains, which must all be tapped: the spell's whole cost. */
    private Card castPaying(final String name, final int mountains, final GameObject... targets) {
        mountains(mountains);
        final Card c = hand(name, me);
        cast(c, targets);
        AssertJUnit.assertEquals(name + " costs " + mountains, mountains, tappedLands(me));
        return current(c);
    }

    /** Whether I may play (cast or play as a land) the card from where it is, by an effect, whatever it costs. */
    private boolean maybePlayable(final Card c) {
        return !current(c).mayPlay(me).isEmpty();
    }

    private Card top(final Player p) {
        return p.getCardsIn(ZoneType.Library).get(0);
    }

    private void addCounters(final Card c, final CounterEnumType type, final int n) {
        current(c).addCounterInternal(type, n, me, false, null, null);
    }

    @Test
    public void abbotOfKeralKeep() {
        newGame();
        library(me, "Ornithopter");
        final Card ornithopter = top(me);
        final Card abbot = castPaying("Abbot of Keral Keep", 2);
        AssertJUnit.assertEquals(201, pt(abbot));
        AssertJUnit.assertTrue(abbot.hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertTrue("the top card is exiled", in(ornithopter, ZoneType.Exile));
        AssertJUnit.assertTrue("and I may play it", maybePlayable(ornithopter));
        cast(me, current(ornithopter).getAllPossibleAbilities(me, true).get(0), null);
        AssertJUnit.assertTrue("played from exile", in(ornithopter, ZoneType.Battlefield));
        AssertJUnit.assertEquals("a creature spell: no prowess", 201, pt(current(abbot)));
        mountains(1);
        cast(hand("Searing Touch", me), opp);
        AssertJUnit.assertEquals("prowess", 302, pt(current(abbot)));

        // A land
        newGame();
        library(me, "Mountain");
        final Card land = top(me);
        final Card abbot2 = creature("Abbot of Keral Keep", me);
        AssertJUnit.assertTrue(in(land, ZoneType.Exile));
        final SpellAbility la = current(land).getAllPossibleAbilities(me, true).get(0);
        AssertJUnit.assertTrue(la.isLandAbility());
        AssertJUnit.assertTrue(me.canPlayLand(current(land), false, la));
        me.playLand(current(land), la);
        AssertJUnit.assertTrue("a land played from exile", in(land, ZoneType.Battlefield));

        // This turn only
        newGame();
        library(me, "Woolly Thoctar");
        final Card wt = top(me);
        creature("Abbot of Keral Keep", me);
        AssertJUnit.assertTrue(maybePlayable(wt));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not after this turn", maybePlayable(wt));
        AssertJUnit.assertTrue("still in exile", in(wt, ZoneType.Exile));
    }

    @Test
    public void aethertorchRenegade() {
        newGame();
        final Card r = castPaying("Aethertorch Renegade", 3);
        AssertJUnit.assertEquals(102, pt(r));
        AssertJUnit.assertEquals("four energy counters", 4, me.getCounters(CounterEnumType.ENERGY));
        r.setSickness(false);
        final Card target = creature("Woolly Thoctar", opp);
        activate(r, "1 damage to target creature", target);
        AssertJUnit.assertEquals("1 damage", 1, current(target).getDamage());
        AssertJUnit.assertEquals("pay EE", 2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue(current(r).isTapped());
        AssertJUnit.assertFalse("it's tapped", canActivate(r, "1 damage to target creature"));
        untapAll(me);
        activate(r, "1 damage to target creature", target);
        AssertJUnit.assertEquals(2, current(target).getDamage());
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));
        untapAll(me);
        AssertJUnit.assertFalse("no energy left", canActivate(r, "1 damage to target creature"));
        AssertJUnit.assertFalse(canActivate(r, "6 damage"));

        // T, pay eight E: 6 damage to target player
        me.setCounters(CounterEnumType.ENERGY, 7);
        AssertJUnit.assertFalse("seven is not eight", canActivate(r, "6 damage"));
        me.setCounters(CounterEnumType.ENERGY, 9);
        activate(r, "6 damage", opp);
        AssertJUnit.assertEquals("6 damage to the player", 14, opp.getLife());
        AssertJUnit.assertEquals("pay eight", 1, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("the creature was not hit", 2, current(target).getDamage());
    }

    @Test
    public void aggressiveMining() {
        newGame();
        final Card handLand = hand("Mountain", me);
        AssertJUnit.assertTrue("before: I can play a land", me.canPlayLand(handLand, false, null));
        final Card m = castPaying("Aggressive Mining", 4);
        AssertJUnit.assertFalse("you can't play lands", me.canPlayLand(handLand, false, null));
        AssertJUnit.assertTrue("the opponent can", opp.canPlayLand(hand("Mountain", opp), true, null));
        AssertJUnit.assertTrue(canActivate(m, "Draw two cards"));
        activate(m, "Draw two cards");
        AssertJUnit.assertEquals("a land sacrificed", 3, landsInPlay(me));
        AssertJUnit.assertEquals("draw two cards", 2, me.getNumDrawnThisTurn());
        AssertJUnit.assertFalse("once each turn", canActivate(m, "Draw two cards"));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("again next turn", canActivate(m, "Draw two cards"));
        activate(m, "Draw two cards");
        AssertJUnit.assertEquals(2, landsInPlay(me));
        AssertJUnit.assertEquals("one for the turn and two", 3, me.getNumDrawnThisTurn());

        newGame();
        final Card m2 = enter("Aggressive Mining", me);
        AssertJUnit.assertFalse("sacrifice a land: with none, it can't be activated", canActivate(m2, "Draw two cards"));
    }

    @Test
    public void akroanConscriptor() {
        newGame();
        final Card c = castPaying("Akroan Conscriptor", 4);
        AssertJUnit.assertEquals(303, pt(c));
        final Card theirs = creature("Woolly Thoctar", opp);
        theirs.setTapped(true);
        lands("Forest", 1, me);
        choices(me).targets = List.of(theirs);
        cast(hand("Giant Growth", me), c);
        AssertJUnit.assertEquals("heroic: I control it", me, current(theirs).getController());
        AssertJUnit.assertFalse("untapped", current(theirs).isTapped());
        AssertJUnit.assertTrue("haste", current(theirs).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("and Giant Growth", 606, pt(current(c)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", opp, current(theirs).getController());
        AssertJUnit.assertFalse(current(theirs).hasKeyword(Keyword.HASTE));

        // Only spells that target it
        newGame();
        final Card c2 = creature("Akroan Conscriptor", me);
        final Card other = creature("Carrion Feeder", me);
        final Card theirs2 = creature("Woolly Thoctar", opp);
        lands("Forest", 1, me);
        choices(me).targets = List.of(theirs2);
        cast(hand("Giant Growth", me), other);
        AssertJUnit.assertEquals("a spell that targets another creature: no trigger", opp, current(theirs2).getController());
    }

    @Test
    public void akroanCrusader() {
        newGame();
        final Card c = castPaying("Akroan Crusader", 1);
        AssertJUnit.assertEquals(101, pt(c));
        lands("Forest", 2, me);
        cast(hand("Giant Growth", me), c);
        AssertJUnit.assertEquals("heroic: a token copy", 1, tokens(me).size());
        final Card token = tokens(me).get(0);
        AssertJUnit.assertEquals("Akroan Crusader", token.getName());
        AssertJUnit.assertEquals("a copy, without Giant Growth", 101, pt(token));
        AssertJUnit.assertTrue("haste", token.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(404, pt(current(c)));
        cast(hand("Giant Growth", me), c);
        AssertJUnit.assertEquals("again", 2, tokens(me).size());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("haste only this turn", tokens(me).get(0).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("the tokens stay", 2, tokens(me).size());
    }

    @Test
    public void apexOfPower() {
        newGame();
        mountains(10);
        library(me, "Mountain", "Forest", "Woolly Thoctar", "Reapers Talisman", "Island", "Mountain", "Ornithopter");
        final Card orn = top(me);
        final Card land = me.getCardsIn(ZoneType.Library).get(1);
        final Card talisman = me.getCardsIn(ZoneType.Library).get(3);
        final Card apex = hand("Apex of Power", me);
        cast(apex);
        AssertJUnit.assertEquals("7RRR", 10, tappedLands(me));
        AssertJUnit.assertEquals("seven cards exiled", 7, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("the other ten stay", 10, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("ten mana of any one color", 10, me.getManaPool().totalMana());
        final int[] colours = {MagicColor.WHITE, MagicColor.BLUE, MagicColor.BLACK, MagicColor.RED, MagicColor.GREEN};
        int one = 0;
        for (final int col : colours) {
            if (me.getManaPool().getAmountOfColor((byte) col) == 10) {
                one++;
            }
        }
        AssertJUnit.assertEquals("all of one color", 1, one);
        AssertJUnit.assertTrue("I may cast a nonland card from among them", maybePlayable(orn) && maybePlayable(talisman));
        AssertJUnit.assertFalse("not a land", maybePlayable(land));
        cast(me, current(orn).getAllPossibleAbilities(me, true).get(0), null);
        AssertJUnit.assertTrue(in(orn, ZoneType.Battlefield));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn only", maybePlayable(talisman));
    }

    @Test
    public void apocalypse() {
        newGame();
        mountains(5);
        final Card mine = creature("Carrion Feeder", me);
        final Card theirs = creature("Ornithopter", opp);
        final Card ench = enter("Sylvan Anthem", opp);
        lands("Island", 2, opp);
        final Card h1 = hand("Giant Growth", me);
        final Card h2 = hand("Mountain", me);
        final Card oppHand = hand("Searing Touch", opp);
        final Card apo = hand("Apocalypse", me);
        cast(apo);
        AssertJUnit.assertEquals("all permanents exiled", 0, count(me, ZoneType.Battlefield) + count(opp, ZoneType.Battlefield));
        AssertJUnit.assertEquals("five Mountains and a creature", 6, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("a creature, an enchantment, two lands", 4, count(opp, ZoneType.Exile));
        AssertJUnit.assertTrue(in(mine, ZoneType.Exile) && in(theirs, ZoneType.Exile) && in(ench, ZoneType.Exile));
        AssertJUnit.assertEquals("I discard my hand", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(h1, ZoneType.Graveyard) && in(h2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("and the spell", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the opponent doesn't discard", in(oppHand, ZoneType.Hand));
    }

    @Test
    public void arcTrail() {
        newGame();
        mountains(4);
        final Card big = creature("Woolly Thoctar", opp);
        final Card arc = hand("Arc Trail", me);
        AssertJUnit.assertTrue(arc.hasFlashSupertype());
        cast(arc, opp, big);
        AssertJUnit.assertEquals("2 damage to the first target", 18, opp.getLife());
        AssertJUnit.assertEquals("1 damage to the other", 1, current(big).getDamage());
        AssertJUnit.assertEquals("cost 1R", 2, tappedLands(me));

        newGame();
        mountains(2);
        final Card big2 = creature("Woolly Thoctar", opp);
        cast(hand("Arc Trail", me), big2, opp);
        AssertJUnit.assertEquals("2 damage to the creature", 2, current(big2).getDamage());
        AssertJUnit.assertEquals("1 to the player", 19, opp.getLife());

        newGame();
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Woolly Thoctar", opp);
        final SpellAbility sa = hand("Arc Trail", me).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        sa.getTargets().add(a);
        AssertJUnit.assertFalse("another target", sa.getSubAbility().canTarget(a));
        AssertJUnit.assertTrue(sa.getSubAbility().canTarget(b));
    }

    @Test
    public void arcbond() {
        newGame();
        mountains(3);
        final Card t = creature("Woolly Thoctar", me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card arc = hand("Arcbond", me);
        AssertJUnit.assertTrue(arc.hasFlashSupertype());
        cast(arc, t);
        AssertJUnit.assertEquals("cost 2R", 3, tappedLands(me));
        damage(theirs, current(t), 2, false);
        AssertJUnit.assertEquals("2 damage to it", 2, current(t).getDamage());
        AssertJUnit.assertEquals("it deals 2 to each other creature", 2, current(mine).getDamage());
        AssertJUnit.assertEquals(2, current(theirs).getDamage());
        AssertJUnit.assertEquals("and each player", 18, me.getLife());
        AssertJUnit.assertEquals(18, opp.getLife());
        damage(theirs, current(t), 1, false);
        AssertJUnit.assertEquals("again for each damage", 3, current(mine).getDamage());
        AssertJUnit.assertEquals(17, me.getLife());
        AssertJUnit.assertEquals(17, opp.getLife());
        damage(theirs, current(mine), 1, false);
        AssertJUnit.assertEquals("damage to another creature does nothing", 3, current(t).getDamage());
        AssertJUnit.assertEquals(17, opp.getLife());
        playUntil(opp, PhaseType.MAIN1);
        damage(theirs, current(t), 1, false);
        AssertJUnit.assertEquals("this turn only", 17, opp.getLife());
    }

    @Test
    public void arenaAthlete() {
        newGame();
        final Card a = castPaying("Arena Athlete", 2);
        AssertJUnit.assertEquals(203, pt(a));
        AssertJUnit.assertTrue(a.hasKeyword(Keyword.HASTE));
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card theirs2 = creature("Woolly Thoctar", opp);
        lands("Forest", 1, me);
        choices(me).targets = List.of(theirs);
        cast(hand("Giant Growth", me), a);
        AssertJUnit.assertFalse("heroic: it can't block this turn", canBlock(current(theirs)));
        AssertJUnit.assertTrue("another can", canBlock(current(theirs2)));
        AssertJUnit.assertEquals(506, pt(current(a)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("this turn only", canBlock(current(theirs)));

        newGame();
        final Card a2 = creature("Arena Athlete", me);
        final Card mine = creature("Carrion Feeder", me);
        final Card theirs3 = creature("Woolly Thoctar", opp);
        lands("Forest", 1, me);
        choices(me).targets = List.of(theirs3);
        cast(hand("Giant Growth", me), mine);
        AssertJUnit.assertTrue("a spell that targets another creature: no trigger", canBlock(current(theirs3)));
    }

    @Test
    public void ashlingThePilgrim() {
        newGame();
        mountains(6);
        final Card a = creature("Ashling the Pilgrim", me);
        AssertJUnit.assertEquals(101, pt(a));
        final Card bear = creature("Woolly Thoctar", opp);
        final Card orn = creature("Ornithopter", me);
        activate(a, "+1/+1 counter");
        AssertJUnit.assertEquals("a counter", 1, p1p1(current(a)));
        AssertJUnit.assertEquals(202, pt(current(a)));
        AssertJUnit.assertEquals("nothing else yet", 20, opp.getLife());
        activate(a, "+1/+1 counter");
        AssertJUnit.assertEquals(2, p1p1(current(a)));
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertEquals(0, current(bear).getDamage());
        activate(a, "+1/+1 counter");
        AssertJUnit.assertEquals("third time: all counters removed", 0, p1p1(current(a)));
        AssertJUnit.assertEquals("3 damage to each creature", 3, current(bear).getDamage());
        AssertJUnit.assertTrue("Ornithopter dies, and so does it (1/1)", in(orn, ZoneType.Graveyard) && in(a, ZoneType.Graveyard));
        AssertJUnit.assertEquals("and each player", 17, me.getLife());
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals("cost 1R each time", 6, tappedLands(me));
    }

    @Test
    public void assaultStrobe() {
        newGame();
        final Card a = creature("Carrion Feeder", me);
        final Card b = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        mountains(3);
        cast(hand("Assault Strobe", me), a);
        AssertJUnit.assertEquals("one target costs R", 1, tappedLands(me));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.DOUBLE_STRIKE));
        AssertJUnit.assertFalse(current(b).hasKeyword(Keyword.DOUBLE_STRIKE));

        newGame();
        final Card c = creature("Carrion Feeder", me);
        final Card theirs2 = creature("Woolly Thoctar", opp);
        mountains(4);
        cast(hand("Assault Strobe", me), c, theirs2);
        AssertJUnit.assertEquals("a second target costs nothing more", 1, tappedLands(me));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.DOUBLE_STRIKE) && current(theirs2).hasKeyword(Keyword.DOUBLE_STRIKE));

        newGame();
        final Card d1 = creature("Carrion Feeder", me);
        final Card d2 = creature("Arbor Elf", me);
        final Card d3 = creature("Ornithopter", me);
        mountains(8);
        cast(hand("Assault Strobe", me), d1, d2, d3);
        AssertJUnit.assertEquals("three targets cost R", 1, tappedLands(me));
        AssertJUnit.assertTrue(current(d1).hasKeyword(Keyword.DOUBLE_STRIKE) && current(d2).hasKeyword(Keyword.DOUBLE_STRIKE)
                && current(d3).hasKeyword(Keyword.DOUBLE_STRIKE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn only", current(d1).hasKeyword(Keyword.DOUBLE_STRIKE));

        newGame();
        mountains(2);
        final Card cycled = hand("Assault Strobe", me);
        activate(cycled, "Draw a card");
        AssertJUnit.assertTrue("cycling 2", in(cycled, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tappedLands(me));
    }

    @Test
    public void atog() {
        newGame();
        final Card atog = castPaying("Atog", 2);
        AssertJUnit.assertEquals(102, pt(atog));
        final Card keep = creature("Carrion Feeder", me);
        AssertJUnit.assertFalse("no artifact to sacrifice", canActivate(atog, "+2/+2"));
        final Card orn = creature("Ornithopter", me);
        final Card talisman = enter("Reapers Talisman", me);
        activate(atog, "+2/+2");
        AssertJUnit.assertEquals("+2/+2", 304, pt(current(atog)));
        AssertJUnit.assertTrue("an artifact was sacrificed, not a creature that isn't one", in(keep, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isArtifact).count());
        activate(atog, "+2/+2");
        AssertJUnit.assertEquals("again", 506, pt(current(atog)));
        AssertJUnit.assertEquals(0, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isArtifact).count());
        AssertJUnit.assertTrue(in(orn, ZoneType.Graveyard) && in(talisman, ZoneType.Graveyard));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn only", 102, pt(current(atog)));
    }

    @Test
    public void bannersRaised() {
        newGame();
        final Card a = creature("Carrion Feeder", me);
        final Card b = creature("Ornithopter", me);
        final Card theirs = creature("Carrion Feeder", opp);
        final Card br = hand("Banners Raised", me);
        AssertJUnit.assertTrue(br.hasFlashSupertype());
        mountains(1);
        cast(br);
        AssertJUnit.assertEquals("cost R", 1, tappedLands(me));
        AssertJUnit.assertEquals("+1/+0", 201, pt(current(a)));
        AssertJUnit.assertEquals(102, pt(current(b)));
        AssertJUnit.assertEquals("not the opponent's", 101, pt(current(theirs)));
        final Card late = creature("Carrion Feeder", me);
        AssertJUnit.assertEquals("a creature that entered later isn't affected", 101, pt(current(late)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn only", 101, pt(current(a)));

        newGame();
        mountains(1);
        final Card cyc = hand("Banners Raised", me);
        activate(cyc, "ycling");
        AssertJUnit.assertEquals("cycling 1", 1, tappedLands(me));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());
        AssertJUnit.assertTrue(in(cyc, ZoneType.Graveyard));
    }

    @Test
    public void barbedLightning() {
        newGame();
        final Card big = creature("Woolly Thoctar", opp);
        choices(me).modes.add("target creature");
        castPaying("Barbed Lightning", 2, big);
        AssertJUnit.assertEquals("3 damage to target creature", 3, current(big).getDamage());
        AssertJUnit.assertEquals(20, opp.getLife());

        newGame();
        final Card big2 = creature("Woolly Thoctar", opp);
        choices(me).modes.add("target player");
        castPaying("Barbed Lightning", 2, opp);
        AssertJUnit.assertEquals("3 damage to target player", 17, opp.getLife());
        AssertJUnit.assertEquals(0, current(big2).getDamage());

        newGame();
        final Card big3 = creature("Woolly Thoctar", opp);
        mountains(3);
        cast(me, withOptionalCosts(hand("Barbed Lightning", me)), targeting(big3, opp));
        AssertJUnit.assertEquals("entwine R: 1R and R", 3, tappedLands(me));
        AssertJUnit.assertEquals("both modes", 3, current(big3).getDamage());
        AssertJUnit.assertEquals(17, opp.getLife());
    }

    @Test
    public void barrageTyrant() {
        newGame();
        final Card t = castPaying("Barrage Tyrant", 4);
        AssertJUnit.assertEquals(503, pt(t));
        AssertJUnit.assertTrue("devoid", current(t).getColor().isColorless());
        final Card feeder = creature("Carrion Feeder", me);
        untapAll(me);
        AssertJUnit.assertFalse("a black creature can't be sacrificed", canActivate(t, "damage equal to the sacrificed"));
        final Card other = enter("Barrage Tyrant", me);
        AssertJUnit.assertTrue(canActivate(t, "damage equal to the sacrificed"));
        activate(t, "damage equal to the sacrificed", opp);
        AssertJUnit.assertEquals("cost 2R", 3, tappedLands(me));
        AssertJUnit.assertTrue("the other colorless creature was sacrificed", in(other, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(feeder, ZoneType.Battlefield) && in(t, ZoneType.Battlefield));
        AssertJUnit.assertEquals("damage equal to its power", 15, opp.getLife());
        untapAll(me);
        AssertJUnit.assertFalse("not itself", canActivate(t, "damage equal to the sacrificed"));
        final Card orn = creature("Ornithopter", me);
        final Card victim = creature("Woolly Thoctar", opp);
        activate(t, "damage equal to the sacrificed", victim);
        AssertJUnit.assertTrue("a colorless artifact creature, 0 power", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertEquals("0 damage", 0, current(victim).getDamage());
    }

    @Test
    public void battleHymn() {
        newGame();
        creature("Carrion Feeder", me);
        creature("Ornithopter", me);
        creature("Arbor Elf", me);
        creature("Woolly Thoctar", opp);
        final Card bh = hand("Battle Hymn", me);
        AssertJUnit.assertTrue(bh.hasFlashSupertype());
        mountains(2);
        cast(bh);
        AssertJUnit.assertEquals("cost 1R", 2, tappedLands(me));
        AssertJUnit.assertEquals("R for each creature I control", 3, me.getManaPool().getAmountOfColor(MagicColor.RED));
        AssertJUnit.assertEquals(3, me.getManaPool().totalMana());
    }

    @Test
    public void bearerOfTheHeavens() {
        newGame();
        final Card b = castPaying("Bearer of the Heavens", 8);
        AssertJUnit.assertEquals(1010, pt(b));
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.TRAMPLE));
        creature("Carrion Feeder", opp);
        enter("Sylvan Anthem", opp);
        lands("Island", 2, opp);
        creature("Ornithopter", me);
        kill(b);
        AssertJUnit.assertTrue(in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("nothing is destroyed yet: eight Mountains and Ornithopter", 9, count(me, ZoneType.Battlefield));
        AssertJUnit.assertEquals("and theirs", 4, count(opp, ZoneType.Battlefield));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("at the next end step all permanents are destroyed: mine", 0, count(me, ZoneType.Battlefield));
        AssertJUnit.assertEquals("and theirs", 0, count(opp, ZoneType.Battlefield));
    }

    @Test
    public void blaze() {
        newGame();
        mountains(4);
        final SpellAbility sa = hand("Blaze", me).getFirstSpellAbility();
        AssertJUnit.assertTrue(sa.getHostCard().hasFlashSupertype());
        sa.setXManaCostPaid(3);
        cast(me, sa, targeting(opp));
        AssertJUnit.assertEquals("X = 3 and R", 4, tappedLands(me));
        AssertJUnit.assertEquals("X damage", 17, opp.getLife());

        newGame();
        mountains(3);
        final Card big = creature("Woolly Thoctar", opp);
        final SpellAbility sa2 = hand("Blaze", me).getFirstSpellAbility();
        sa2.setXManaCostPaid(2);
        cast(me, sa2, targeting(big));
        AssertJUnit.assertEquals("X = 2 and R", 3, tappedLands(me));
        AssertJUnit.assertEquals(2, current(big).getDamage());

        newGame();
        mountains(1);
        final Card cyc = hand("Blaze", me);
        activate(cyc, "ycling");
        AssertJUnit.assertEquals("cycling 1", 1, tappedLands(me));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());
    }

    @Test
    public void bloodAspirant() {
        newGame();
        final Card asp = castPaying("Blood Aspirant", 2);
        AssertJUnit.assertEquals(101, pt(asp));
        asp.setSickness(false);
        final Card fodder = creature("Arbor Elf", me);
        final Card victim = creature("Woolly Thoctar", opp);
        mountains(1);
        activate(asp, "1 damage to target creature", victim);
        AssertJUnit.assertEquals("cost R", 3, tappedLands(me));
        AssertJUnit.assertTrue("a creature was sacrificed", in(fodder, ZoneType.Graveyard) && in(asp, ZoneType.Battlefield));
        AssertJUnit.assertEquals("whenever you sacrifice a permanent: a counter", 1, p1p1(current(asp)));
        AssertJUnit.assertEquals(1, current(victim).getDamage());
        AssertJUnit.assertFalse("it can't block this turn", canBlock(victim));
        AssertJUnit.assertTrue(current(asp).isTapped());

        // Any sacrifice of mine
        newGame();
        final Card asp2 = creature("Blood Aspirant", me);
        final Card atog = creature("Atog", me);
        creature("Ornithopter", me);
        activate(atog, "+2/+2");
        AssertJUnit.assertEquals("an artifact sacrificed to another ability", 1, p1p1(current(asp2)));

        // The opponent's sacrifice doesn't count
        newGame();
        final Card asp3 = creature("Blood Aspirant", me);
        final Card oatog = creature("Atog", opp);
        creature("Ornithopter", opp);
        activate(oatog, "+2/+2");
        AssertJUnit.assertEquals(0, p1p1(current(asp3)));

        // An enchantment can be sacrificed to its ability
        newGame();
        final Card asp4 = creature("Blood Aspirant", me);
        lands("Forest", 1, me);
        final Card mountain = lands("Mountain", 2, me).get(0);
        final Card growth = hand("Unbridled Growth", me);
        cast(growth, mountain);
        final Card victim2 = creature("Woolly Thoctar", opp);
        activate(asp4, "1 damage to target creature", victim2);
        AssertJUnit.assertTrue("the enchantment was sacrificed", in(growth, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, p1p1(current(asp4)));
        AssertJUnit.assertEquals(1, current(victim2).getDamage());
    }

    @Test
    public void bomberCorps() {
        newGame();
        final Card b = castPaying("Bomber Corps", 1);
        AssertJUnit.assertEquals(102, pt(b));

        newGame();
        final Card bomber = creature("Bomber Corps", me);
        final Card o1 = creature("Ornithopter", me);
        final Card o2 = creature("Ornithopter", me);
        choices(me).targets = List.of(opp);
        attack(me, null, bomber, o1, o2);
        AssertJUnit.assertEquals("battalion: 2 damage to any target, and 1 combat damage", 17, opp.getLife());

        newGame();
        final Card bomber2 = creature("Bomber Corps", me);
        final Card o3 = creature("Ornithopter", me);
        choices(me).targets = List.of(opp);
        attack(me, null, bomber2, o3);
        AssertJUnit.assertEquals("only one other creature: no trigger", 19, opp.getLife());

        newGame();
        final Card bomber3 = creature("Bomber Corps", me);
        final Card o4 = creature("Ornithopter", me);
        final Card o5 = creature("Ornithopter", me);
        final Card big = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(big);
        attack(me, null, bomber3, o4, o5);
        AssertJUnit.assertEquals("any target: a creature", 2, current(big).getDamage());
    }

    @Test
    public void breathOfFury() {
        newGame();
        final Card a = creature("Carrion Feeder", me);
        final Card b = creature("Woolly Thoctar", me);
        final Card theirs = creature("Ornithopter", opp);
        AssertJUnit.assertFalse("a creature I control", canTarget(hand("Breath of Fury", me), me, current(theirs)));
        final Card aura = castPaying("Breath of Fury", 4, a);
        AssertJUnit.assertEquals(current(a), aura.getEnchantingCard());
        choices(me).attackers = List.of(a, b);
        playUntil(me, PhaseType.COMBAT_DAMAGE);
        AssertJUnit.assertEquals("combat damage from both: 1 + 6", 13, opp.getLife());
        AssertJUnit.assertTrue("the enchanted creature is sacrificed", in(a, ZoneType.Graveyard));
        AssertJUnit.assertEquals("and the aura is attached to a creature I control", current(b), current(aura).getEnchantingCard());
        AssertJUnit.assertFalse("all my creatures untap, the one that attacked too", current(b).isTapped());
        choices(me).attackers = List.of(b);
        playUntil(me, PhaseType.COMBAT_DAMAGE);
        choices(me).attackers = List.of();
        AssertJUnit.assertEquals("an additional combat phase: 6 more damage", 7, opp.getLife());
        AssertJUnit.assertTrue("the new enchanted creature dealt combat damage, so it was sacrificed", in(b, ZoneType.Graveyard));
        AssertJUnit.assertTrue("and the aura had nowhere to go", in(aura, ZoneType.Graveyard));
        playUntil(me, PhaseType.MAIN2);

        // Only creature: no creature to attach to, still an additional combat phase
        newGame();
        final Card only = creature("Carrion Feeder", me);
        castPaying("Breath of Fury", 4, only);
        choices(me).attackers = List.of(only);
        final int turn = game.getPhaseHandler().getTurn();
        playUntil(me, PhaseType.COMBAT_DAMAGE);
        AssertJUnit.assertTrue(in(only, ZoneType.Graveyard));
        choices(me).attackers = List.of();
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("after combat there is another combat phase", turn, game.getPhaseHandler().getTurn());
    }

    @Test
    public void brimstoneVolley() {
        newGame();
        final Card bv = hand("Brimstone Volley", me);
        AssertJUnit.assertTrue(bv.hasFlashSupertype());
        mountains(3);
        cast(bv, opp);
        AssertJUnit.assertEquals("3 damage", 17, opp.getLife());
        AssertJUnit.assertEquals("cost 2R", 3, tappedLands(me));

        newGame();
        final Card big = creature("Woolly Thoctar", opp);
        kill(addToken("w_0_1_goat", me));
        castPaying("Brimstone Volley", 3, big);
        AssertJUnit.assertTrue("morbid: 6 damage", in(big, ZoneType.Graveyard));

        newGame();
        kill(addToken("w_0_1_goat", opp));
        castPaying("Brimstone Volley", 3, opp);
        AssertJUnit.assertEquals("morbid: a creature of any player died: 6 damage", 14, opp.getLife());

        newGame();
        final Card big2 = creature("Woolly Thoctar", opp);
        castPaying("Brimstone Volley", 3, big2);
        AssertJUnit.assertEquals("no morbid: 3 damage", 3, current(big2).getDamage());
    }

    @Test
    public void burningAnger() {
        newGame();
        final Card w = creature("Woolly Thoctar", me);
        final Card elf = creature("Arbor Elf", me);
        final Card aura = castPaying("Burning Anger", 5, w);
        AssertJUnit.assertEquals(current(w), aura.getEnchantingCard());
        untapAll(me);
        activate(w, "damage equal to its power", opp);
        AssertJUnit.assertEquals("damage equal to its power: 6", 14, opp.getLife());
        AssertJUnit.assertTrue(current(w).isTapped());
        AssertJUnit.assertFalse("the Elf doesn't have it", canActivate(elf, "damage equal to its power"));

        // When it's put into a graveyard from play: a token copy on a target creature
        choices(me).confirm = true;
        choices(me).targets = List.of(elf);
        kill(w);
        AssertJUnit.assertTrue("the aura was put into the graveyard", in(aura, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a token copy", 1, tokens(me).size());
        final Card copy = tokens(me).get(0);
        AssertJUnit.assertEquals("Burning Anger", copy.getName());
        AssertJUnit.assertEquals("attached to the target", current(elf), current(copy).getEnchantingCard());
        elf.setSickness(false);
        activate(elf, "damage equal to its power", opp);
        AssertJUnit.assertEquals("1 damage: the Elf's power", 13, opp.getLife());
        final Card spare = creature("Carrion Feeder", me);
        choices(me).targets = List.of(spare);
        kill(elf);
        AssertJUnit.assertTrue("the token aura is gone", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a token isn't copied again", 0, tokens(me).size());

        newGame();
        final Card w2 = creature("Woolly Thoctar", me);
        final Card elf2 = creature("Arbor Elf", me);
        castPaying("Burning Anger", 5, w2);
        choices(me).confirm = false;
        choices(me).targets = List.of(elf2);
        kill(w2);
        AssertJUnit.assertEquals("you may", 0, tokens(me).size());
    }

    @Test
    public void captainRipleyVance() {
        newGame();
        final Card cast = castPaying("Captain Ripley Vance", 3);
        AssertJUnit.assertEquals(202, pt(cast));
        AssertJUnit.assertTrue(cast.getType().isLegendary());

        newGame();
        final Card r = creature("Captain Ripley Vance", me);
        AssertJUnit.assertFalse("no counter to remove", canActivate(r, "Exile the top card"));
        choices(me).targets = List.of(opp);
        final Card o1 = hand("Ornithopter", me);
        final Card o2 = hand("Ornithopter", me);
        final Card o3 = hand("Ornithopter", me);
        final Card o4 = hand("Ornithopter", me);
        cast(o1);
        cast(o2);
        AssertJUnit.assertEquals("two spells: nothing", 0, p1p1(current(r)));
        AssertJUnit.assertEquals(20, opp.getLife());
        cast(o3);
        AssertJUnit.assertEquals("the third spell: a counter", 1, p1p1(current(r)));
        AssertJUnit.assertEquals("then damage equal to its power, 3", 17, opp.getLife());
        cast(o4);
        AssertJUnit.assertEquals("not the fourth", 1, p1p1(current(r)));
        AssertJUnit.assertEquals(17, opp.getLife());

        // Remove a +1/+1 counter: exile the top card, you may play it this turn
        library(me, "Mountain");
        final Card land = top(me);
        activate(r, "Exile the top card");
        AssertJUnit.assertEquals("the counter was the cost", 0, p1p1(current(r)));
        AssertJUnit.assertEquals(202, pt(current(r)));
        AssertJUnit.assertTrue("the top card is exiled", in(land, ZoneType.Exile));
        AssertJUnit.assertTrue("and I may play it this turn", maybePlayable(land));
        final SpellAbility la = current(land).getAllPossibleAbilities(me, true).get(0);
        AssertJUnit.assertTrue(me.canPlayLand(current(land), false, la));
        me.playLand(current(land), la);
        AssertJUnit.assertTrue(in(land, ZoneType.Battlefield));
        AssertJUnit.assertFalse("no counter again", canActivate(r, "Exile the top card"));
    }

    @Test
    public void catharticPyre() {
        newGame();
        final Card big = creature("Woolly Thoctar", opp);
        choices(me).modes.add("3 damage to target creature");
        final Card pyre = hand("Cathartic Pyre", me);
        AssertJUnit.assertTrue(pyre.hasFlashSupertype());
        mountains(2);
        cast(pyre, big);
        AssertJUnit.assertEquals("3 damage to target creature", 3, current(big).getDamage());
        AssertJUnit.assertEquals("cost 1R", 2, tappedLands(me));

        newGame();
        hand("Island", me);
        hand("Forest", me);
        hand("Ornithopter", me);
        choices(me).modes.add("Discard up to three");
        choices(me).prefer = e -> named(e, "Island") || named(e, "Forest");
        mountains(2);
        cast(hand("Cathartic Pyre", me));
        AssertJUnit.assertEquals("two discarded", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue(owns(me, ZoneType.Graveyard, "Island") && owns(me, ZoneType.Graveyard, "Forest"));
        AssertJUnit.assertEquals("then draw that many", 2, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("one kept and two drawn", 3, count(me, ZoneType.Hand));

        newGame();
        hand("Island", me);
        choices(me).modes.add("Discard up to three");
        choices(me).prefer = e -> false;
        mountains(2);
        cast(hand("Cathartic Pyre", me));
        AssertJUnit.assertEquals("up to: none discarded, none drawn", 0, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        newGame();
        for (int i = 0; i < 4; i++) {
            hand("Island", me);
        }
        choices(me).modes.add("Discard up to three");
        choices(me).prefer = e -> true;
        mountains(2);
        cast(hand("Cathartic Pyre", me));
        AssertJUnit.assertEquals("at most three", 3, me.getNumDrawnThisTurn());
    }

    @Test
    public void catharticReunion() {
        newGame();
        hand("Island", me);
        hand("Forest", me);
        choices(me).payUnless = true;
        mountains(2);
        cast(hand("Cathartic Reunion", me));
        AssertJUnit.assertEquals("cost 1R", 2, tappedLands(me));
        AssertJUnit.assertEquals("discarded two cards and the spell", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew three", 3, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(3, count(me, ZoneType.Hand));

        newGame();
        hand("Island", me);
        hand("Forest", me);
        choices(me).payUnless = false;
        mountains(2);
        cast(hand("Cathartic Reunion", me));
        AssertJUnit.assertEquals("you may discard: not this time", 0, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));

        newGame();
        hand("Island", me);
        choices(me).payUnless = true;
        mountains(2);
        cast(hand("Cathartic Reunion", me));
        AssertJUnit.assertEquals("only one card: can't discard two, so no draw", 0, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
    }

    @Test
    public void combust() {
        newGame();
        final Card combust = hand("Combust", me);
        AssertJUnit.assertTrue(combust.hasFlashSupertype() && combust.hasKeyword(Keyword.SPLIT_SECOND));
        final Card plain = creature("Ornithopter", opp);
        castPaying("Combust", 2, plain);
        AssertJUnit.assertEquals("1 damage to a colorless creature", 1, current(plain).getDamage());
        AssertJUnit.assertTrue(in(plain, ZoneType.Battlefield));

        newGame();
        final Card blue = creature("Armored Skaab", opp);
        castPaying("Combust", 2, blue);
        AssertJUnit.assertTrue("5 damage to a blue creature", in(blue, ZoneType.Graveyard));

        newGame();
        final Card white = creature("Woolly Thoctar", opp);
        castPaying("Combust", 2, white);
        AssertJUnit.assertTrue("5 damage to a creature that is also white", in(white, ZoneType.Graveyard));

        newGame();
        final Card green = creature("Arbor Elf", opp);
        final Card tough = creature("Armored Skaab", me);
        castPaying("Combust", 2, tough);
        AssertJUnit.assertTrue("my own blue creature: 5 damage", in(tough, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(green, ZoneType.Battlefield));

        // Split second
        newGame();
        mountains(2);
        final Card target = creature("Ornithopter", opp);
        final SpellAbility on = put(me, hand("Combust", me).getFirstSpellAbility(), targeting(target));
        lands("Island", 2, opp);
        final SpellAbility leak = hand("Mana Leak", opp).getFirstSpellAbility();
        leak.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("split second", leak.canPlay());
        resolve();
        AssertJUnit.assertEquals(1, current(target).getDamage());
    }

    @Test
    public void countOnLuck() {
        newGame();
        castPaying("Count on Luck", 3);
        library(me, "Woolly Thoctar");
        final Card card = top(me);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("not at the opponent's upkeep", in(card, ZoneType.Library));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("at my upkeep, the top card is exiled", in(card, ZoneType.Exile));
        AssertJUnit.assertTrue("and I may play it this turn", maybePlayable(card));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn only", maybePlayable(card));
        AssertJUnit.assertTrue(in(card, ZoneType.Exile));
        AssertJUnit.assertTrue("the enchantment is still there", me.getCardsIn(ZoneType.Battlefield).stream().anyMatch(c -> named(c, "Count on Luck")));
    }

    @Test
    public void crashThrough() {
        newGame();
        final Card a = creature("Carrion Feeder", me);
        final Card b = creature("Ornithopter", me);
        final Card theirs = creature("Carrion Feeder", opp);
        mountains(1);
        final Card ct = hand("Crash Through", me);
        cast(ct);
        AssertJUnit.assertEquals("cost R", 1, tappedLands(me));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.TRAMPLE) && current(b).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertFalse("not the opponent's", current(theirs).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("draw a card", 1, me.getNumDrawnThisTurn());
        final Card late = creature("Carrion Feeder", me);
        AssertJUnit.assertFalse("a creature that entered later doesn't have it", current(late).hasKeyword(Keyword.TRAMPLE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn only", current(a).hasKeyword(Keyword.TRAMPLE));
    }
}
