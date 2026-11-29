package forge.tbld;

import forge.card.MagicColor;
import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.function.Predicate;

/** Green TBLD cards, fourth batch: each card's abilities played in an engine game and checked against its text. */
public class TbldGreenCards4Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Tapping at the Window", "Taunting Elf", "Thirsting Roots", "Thornado", "Thrashing Brontodon",
            "Tilling Treefolk", "Timeless Witness", "Tranquility", "Trumpeting Herd", "Unbridled Growth",
            "Unnatural Predation", "Veteran Explorer", "Viridian Acolyte", "Void Attendant",
            "Vorinclex Voice of Hunger", "Warriors Lesson", "Weaver of Harmony", "Whirlwind", "Wildheart Invoker",
            "Winding Way", "Wirewood Herald", "Withstand Death", "Wreath of Geists");

    private static final byte COLORLESS = (byte) forge.card.mana.ManaAtom.COLORLESS;

    private List<Card> forests(final int n) {
        return lands("Forest", n, me);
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

    private boolean owns(final forge.game.player.Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().anyMatch(c -> named(c, name));
    }

    private long countNamed(final forge.game.player.Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private long tappedLands(final forge.game.player.Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && current(c).isTapped()).count();
    }

    private static boolean canTarget(final Card spell, final forge.game.player.Player p, final GameObject target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    /** Whether the player's untapped mana sources can pay the spell's cost. */
    private boolean canPay(final SpellAbility sa) {
        sa.setActivatingPlayer(me);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false);
    }

    /** Whether the ability (an activated ability or a keyword's) can be played now from where the card is. */
    private boolean canActivate(final Card c, final String text) {
        return current(c).getAllPossibleAbilities(me, true).stream().anyMatch(sa -> sa.getDescription().contains(text));
    }

    /** The colours (of W, U, B, R, G) in which my untapped mana sources can pay for a one-mana spell. */
    private String payableColors() {
        final String[][] spells = {{"W", "Akrasan Squire"}, {"U", "Faerie Miscreant"}, {"B", "Carrion Feeder"},
                {"R", "Akroan Crusader"}, {"G", "Arbor Elf"}};
        final StringBuilder out = new StringBuilder();
        for (final String[] s : spells) {
            final Card c = hand(s[1], me);
            if (canPay(c.getFirstSpellAbility())) {
                out.append(s[0]);
            }
            game.getAction().exile(c, null, null);
        }
        return out.toString();
    }

    /** Casts the card from the hand with exactly this many Forests, which must all be tapped: the spell's whole cost. */
    private Card castPaying(final String name, final int forests, final GameObject... targets) {
        forests(forests);
        final Card c = hand(name, me);
        cast(c, targets);
        AssertJUnit.assertEquals(name + " costs " + forests, forests, tappedLands(me));
        return current(c);
    }

    /** The opponent casts the card from their hand, leaving it on the stack. */
    private SpellAbility oppCasts(final String name, final GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private Card top(final forge.game.player.Player p) {
        return p.getCardsIn(ZoneType.Library).get(0);
    }

    private void addCounters(final Card c, final CounterEnumType type, final int n) {
        current(c).addCounterInternal(type, n, me, false, null, null);
    }

    /** Attacks with the creature; play stops in the declare blockers step. */
    private void attackThen(final Card attacker) {
        choices(me).attackers = List.of(attacker);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(me).attackers = List.of();
    }

    @Test
    public void tappingAtTheWindow() {
        newGame();
        library(me, "Mountain", "Island", "Ornithopter", "Woolly Thoctar", "Forest");
        choices(me).prefer = called("Woolly Thoctar");
        final Card c = castPaying("Tapping at the Window", 1);
        AssertJUnit.assertTrue("a creature card from the top three", owns(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the other two and the spell go to the graveyard", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue(owns(me, ZoneType.Graveyard, "Forest") && owns(me, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals("three cards left the library", 12, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("only the top three: the fourth stays", "Island", top(me).getName());

        newGame();
        library(me, "Mountain", "Woolly Thoctar", "Island", "Forest", "Island");
        choices(me).prefer = e -> true;
        castPaying("Tapping at the Window", 1);
        AssertJUnit.assertEquals("no creature card: none to hand", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("all three revealed cards in the graveyard", 4, count(me, ZoneType.Graveyard));

        newGame();
        library(me, "Mountain", "Island", "Ornithopter", "Woolly Thoctar", "Forest");
        choices(me).prefer = e -> false;
        castPaying("Tapping at the Window", 1);
        AssertJUnit.assertEquals("you may put none", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(4, count(me, ZoneType.Graveyard));

        // Flashback 2G
        newGame();
        forests(2);
        final Card fb = grave("Tapping at the Window", me);
        library(me, "Mountain", "Island", "Ornithopter", "Woolly Thoctar", "Forest");
        choices(me).prefer = called("Ornithopter");
        AssertJUnit.assertFalse("two lands are not enough", canPay(alternative(fb, SpellAbility::isFlashback)));
        forests(1);
        AssertJUnit.assertTrue(canPay(alternative(fb, SpellAbility::isFlashback)));
        cast(me, alternative(fb, SpellAbility::isFlashback), null);
        AssertJUnit.assertEquals("flashback cost 2G", 3, tappedLands(me));
        AssertJUnit.assertTrue("exiled after flashback", in(fb, ZoneType.Exile));
        AssertJUnit.assertTrue(owns(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("Woolly Thoctar and Forest", 2, count(me, ZoneType.Graveyard));
    }

    @Test
    public void tauntingElf() {
        newGame();
        final Card hasty = creature("Taunting Elf", me);
        AssertJUnit.assertEquals(1, pt(hasty));
        final Card b1 = creature("Ornithopter", opp);
        final Card b2 = creature("Woolly Thoctar", opp);
        final Combat none = new Combat(me);
        none.addAttacker(current(hasty), opp);
        AssertJUnit.assertNotNull("all creatures able to block it must", CombatUtil.validateBlocks(none, opp));
        final Combat one = new Combat(me);
        one.addAttacker(current(hasty), opp);
        one.addBlocker(current(hasty), current(b1));
        AssertJUnit.assertNotNull("both must block it, not just one", CombatUtil.validateBlocks(one, opp));
        final Combat both = new Combat(me);
        both.addAttacker(current(hasty), opp);
        both.addBlocker(current(hasty), current(b1));
        both.addBlocker(current(hasty), current(b2));
        AssertJUnit.assertNull(CombatUtil.validateBlocks(both, opp));

        // Dash 2G
        newGame();
        forests(3);
        final Card e = hand("Taunting Elf", me);
        cast(me, alternative(e, SpellAbility::isDash), null);
        AssertJUnit.assertEquals("dash 2G", 3, tappedLands(me));
        AssertJUnit.assertTrue("dash: haste", current(e).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("returned to my hand at the end step", in(e, ZoneType.Hand));

        newGame();
        castPaying("Taunting Elf", 1);
    }

    @Test
    public void thirstingRoots() {
        newGame();
        final Card feeder = creature("Carrion Feeder", me);
        addCounters(feeder, CounterEnumType.P1P1, 1);
        library(me, "Woolly Thoctar", "Wastes", "Mountain", "Ornithopter");
        choices(me).prefer = e -> true;
        castPaying("Thirsting Roots", 1);
        AssertJUnit.assertEquals("a basic-typed land card to the hand", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Mountain, not Wastes or a creature", 1, countNamed(me, ZoneType.Hand, "Mountain"));
        AssertJUnit.assertEquals("proliferate: a counter on my creature", 2, p1p1(current(feeder)));

        newGame();
        library(me, "Woolly Thoctar", "Wastes", "Ornithopter");
        choices(me).prefer = e -> true;
        castPaying("Thirsting Roots", 1);
        AssertJUnit.assertEquals("Wastes has no basic land type", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void thornado() {
        newGame();
        forests(3);
        final Card fly = creature("Faerie Miscreant", opp);
        final Card ground = creature("Carrion Feeder", opp);
        final Card art = enter("Reapers Talisman", opp);
        final Card ench = enter("Sylvan Anthem", opp);
        final Card land = lands("Island", 1, opp).get(0);
        final Card t = hand("Thornado", me);
        AssertJUnit.assertTrue(t.hasFlashSupertype());
        AssertJUnit.assertTrue("creature with flying", canTarget(t, me, current(fly)));
        AssertJUnit.assertTrue("artifact", canTarget(t, me, current(art)));
        AssertJUnit.assertTrue("enchantment", canTarget(t, me, current(ench)));
        AssertJUnit.assertFalse("a creature without flying", canTarget(t, me, current(ground)));
        AssertJUnit.assertFalse("a land", canTarget(t, me, current(land)));
        cast(t, current(fly));
        AssertJUnit.assertTrue(in(fly, ZoneType.Graveyard));
        AssertJUnit.assertEquals("cost 2G", 3, tappedLands(me));

        newGame();
        final Card ench2 = enter("Sylvan Anthem", opp);
        final Card art2 = enter("Reapers Talisman", opp);
        castPaying("Thornado", 3, current(ench2));
        AssertJUnit.assertTrue(in(ench2, ZoneType.Graveyard) && in(art2, ZoneType.Battlefield));
        newGame();
        final Card art3 = enter("Reapers Talisman", opp);
        castPaying("Thornado", 3, current(art3));
        AssertJUnit.assertTrue(in(art3, ZoneType.Graveyard));

        newGame();
        forests(1);
        final Card cyc = hand("Thornado", me);
        activate(cyc, "ycling");
        AssertJUnit.assertEquals("cycling 1", 1, tappedLands(me));
        AssertJUnit.assertEquals("draw a card", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertTrue(in(cyc, ZoneType.Graveyard));

        newGame();
        forests(3);
        final Card fly3 = creature("Faerie Miscreant", opp);
        playUntil(opp, PhaseType.MAIN1);
        cast(hand("Thornado", me), current(fly3));
        AssertJUnit.assertTrue("flash: cast in the opponent's turn", in(fly3, ZoneType.Graveyard));
    }

    @Test
    public void thrashingBrontodon() {
        newGame();
        final Card b = castPaying("Thrashing Brontodon", 3);
        AssertJUnit.assertEquals(304, pt(b));
        final Card art = creature("Ornithopter", opp);
        final Card ench = enter("Sylvan Anthem", opp);
        final Card other = creature("Carrion Feeder", opp);
        final SpellAbility ab = ability(current(b), "Destroy target artifact or enchantment");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertTrue(ab.canTarget(current(art)) && ab.canTarget(current(ench)));
        AssertJUnit.assertFalse("a plain creature", ab.canTarget(current(other)));
        b.setSickness(false);
        untapAll(me);
        activate(b, "Destroy target artifact or enchantment", current(ench));
        AssertJUnit.assertEquals("cost 1", 1, tappedLands(me));
        AssertJUnit.assertTrue("sacrificed as a cost", in(b, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(ench, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(art, ZoneType.Battlefield));

        newGame();
        lands("Forest", 1, me);
        final Card b2 = creature("Thrashing Brontodon", me);
        final Card art2 = creature("Ornithopter", opp);
        activate(b2, "Destroy target artifact or enchantment", current(art2));
        AssertJUnit.assertTrue("artifact creature destroyed", in(art2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("cost 1", 1, tappedLands(me));
    }

    @Test
    public void tillingTreefolk() {
        newGame();
        grave("Mountain", me);
        grave("Woolly Thoctar", me);
        grave("Forest", opp);
        library(me, "Island", "Forest");
        choices(me).prefer = e -> e instanceof Card && ((Card) e).isLand();
        final Card t = castPaying("Tilling Treefolk", 3);
        AssertJUnit.assertEquals(103, pt(t));
        AssertJUnit.assertEquals("two cards milled", 10, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("up to two land cards returned to the hand", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(me.getCardsIn(ZoneType.Hand).stream().allMatch(Card::isLand));
        AssertJUnit.assertEquals("the creature card and the third land stay", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not the opponent's land", 1, count(opp, ZoneType.Graveyard));

        newGame();
        library(me, "Island", "Forest");
        choices(me).prefer = e -> false;
        castPaying("Tilling Treefolk", 3);
        AssertJUnit.assertEquals("up to: none", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("two milled", 2, count(me, ZoneType.Graveyard));

        newGame();
        library(me, "Woolly Thoctar", "Forest");
        choices(me).prefer = e -> true;
        castPaying("Tilling Treefolk", 3);
        AssertJUnit.assertEquals("a milled land can be returned, a creature can't", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Woolly Thoctar", 1, countNamed(me, ZoneType.Graveyard, "Woolly Thoctar"));
    }

    @Test
    public void timelessWitness() {
        newGame();
        final Card target = grave("Ornithopter", me);
        choices(me).confirm = false; // a mandatory trigger asks nothing
        choices(me).targets = List.of(target);
        final Card w = castPaying("Timeless Witness", 4);
        AssertJUnit.assertEquals(201, pt(w));
        AssertJUnit.assertTrue("returns the card whatever the answer to a may question", in(target, ZoneType.Hand));

        newGame();
        final Card creatureCard = grave("Woolly Thoctar", me);
        grave("Ornithopter", opp);
        choices(me).targets = List.of(creatureCard);
        castPaying("Timeless Witness", 4);
        AssertJUnit.assertTrue("any card in my graveyard", in(creatureCard, ZoneType.Hand));
        AssertJUnit.assertEquals("not the opponent's", 1, count(opp, ZoneType.Graveyard));

        // Eternalize 5GG
        newGame();
        forests(6);
        final Card gw = grave("Timeless Witness", me);
        final Card back = grave("Ornithopter", me);
        choices(me).targets = List.of(back);
        AssertJUnit.assertFalse("six lands are not enough", canPay(ability(current(gw), "Eternalize")));
        forests(1);
        activate(gw, "Eternalize");
        AssertJUnit.assertEquals("5GG", 7, tappedLands(me));
        AssertJUnit.assertTrue("exiled as a cost", in(gw, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card token = tokens(me).get(0);
        AssertJUnit.assertEquals("Timeless Witness", token.getName());
        AssertJUnit.assertEquals("4/4", 404, pt(token));
        AssertJUnit.assertTrue("black Zombie Human Shaman", token.getColor().hasBlack() && !token.getColor().hasGreen()
                && token.getType().hasSubtype("Zombie") && token.getType().hasSubtype("Human") && token.getType().hasSubtype("Shaman"));
        AssertJUnit.assertTrue("the token's enters trigger returns a card", in(back, ZoneType.Hand));

        newGame();
        forests(7);
        final Card gw2 = grave("Timeless Witness", me);
        AssertJUnit.assertTrue("at sorcery speed", canActivate(gw2, "Eternalize"));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not at flash speed", canActivate(gw2, "Eternalize"));
    }

    @Test
    public void tranquility() {
        newGame();
        lands("Forest", 1, me);
        lands("Island", 3, me);
        final Card mine = enter("Sylvan Anthem", me);
        final Card theirs = enter("Sylvan Anthem", opp);
        final Card c = creature("Carrion Feeder", me);
        final Card orn = creature("Ornithopter", opp);
        cast(hand("Tranquility", me));
        AssertJUnit.assertEquals("affinity for Forests: 3G costs 1 less with one Forest", 3, tappedLands(me));
        AssertJUnit.assertTrue("all enchantments", in(mine, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not creatures or artifacts", in(c, ZoneType.Battlefield) && in(orn, ZoneType.Battlefield));

        newGame();
        forests(5);
        cast(hand("Tranquility", me));
        AssertJUnit.assertEquals("five Forests: only the G is left", 1, tappedLands(me));
    }

    @Test
    public void trumpetingHerd() {
        newGame();
        final Card sp = castPaying("Trumpeting Herd", 4);
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card e = tokens(me).get(0);
        AssertJUnit.assertEquals(303, pt(e));
        AssertJUnit.assertTrue(e.getColor().hasGreen() && e.getType().hasSubtype("Elephant") && e.hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue("rebound: exiled as it resolves", in(sp, ZoneType.Exile));
        choices(me).confirm = true;
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertEquals("cast again at my next upkeep", 2, tokens(me).size());
        AssertJUnit.assertTrue("then to the graveyard", in(sp, ZoneType.Graveyard));
    }

    @Test
    public void unbridledGrowth() {
        newGame();
        final Card forest = lands("Forest", 1, me).get(0);
        final Card island = lands("Island", 1, me).get(0);
        final Card ug = hand("Unbridled Growth", me);
        AssertJUnit.assertFalse("enchants a land only", canTarget(ug, me, creature("Carrion Feeder", opp)));
        cast(ug, island);
        AssertJUnit.assertEquals("cost G", 1, tappedLands(me));
        AssertJUnit.assertTrue(current(forest).isTapped());
        AssertJUnit.assertEquals(current(island), current(ug).getEnchantingCard());
        untapAll(me);
        mana(current(island), "any color");
        AssertJUnit.assertEquals("T: add one mana of any color", 1, me.getManaPool().totalMana());
        AssertJUnit.assertTrue(current(island).isTapped());
        me.getManaPool().clearPool(false);
        untapAll(me);

        // 1, Sacrifice this: add one mana of any color, draw a card
        activate(ug, "Draw a card");
        AssertJUnit.assertTrue("sacrificed", in(ug, ZoneType.Graveyard));
        AssertJUnit.assertEquals("one mana", 1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("draw a card", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("paid 1", 1, tappedLands(me));
    }

    @Test
    public void unnaturalPredation() {
        newGame();
        final Card idle = creature("Arbor Elf", me);
        final Card a = creature("Carrion Feeder", me);
        forests(1);
        final Card up = hand("Unnatural Predation", me);
        AssertJUnit.assertTrue(up.hasFlashSupertype());
        AssertJUnit.assertFalse("an attacking creature only", canTarget(up, me, current(idle)));
        attackThen(a);
        AssertJUnit.assertTrue(canTarget(up, me, current(a)));
        cast(up, a);
        AssertJUnit.assertEquals("no counter yet: a +1/+1 counter", 1, p1p1(current(a)));
        AssertJUnit.assertEquals("and no pump", 202, pt(current(a)));
        AssertJUnit.assertFalse(current(a).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("paid with G, not life", 20, me.getLife());
        AssertJUnit.assertEquals(1, tappedLands(me));

        // It has a counter: +2/+2 and trample
        newGame();
        final Card b = creature("Carrion Feeder", me);
        addCounters(b, CounterEnumType.P1P1, 1);
        forests(1);
        attackThen(b);
        cast(hand("Unnatural Predation", me), b);
        AssertJUnit.assertEquals("no second counter", 1, p1p1(current(b)));
        AssertJUnit.assertEquals("+2/+2", 404, pt(current(b)));
        AssertJUnit.assertTrue("and trample", current(b).hasKeyword(Keyword.TRAMPLE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn only", 202, pt(current(b)));
        AssertJUnit.assertFalse(current(b).hasKeyword(Keyword.TRAMPLE));

        // H/G can be paid with 2 life
        newGame();
        final Card c = creature("Carrion Feeder", me);
        attackThen(c);
        cast(hand("Unnatural Predation", me), c);
        AssertJUnit.assertEquals("paid with 2 life", 18, me.getLife());
        AssertJUnit.assertEquals(1, p1p1(current(c)));
    }

    @Test
    public void veteranExplorer() {
        newGame();
        final Card v = castPaying("Veteran Explorer", 1);
        AssertJUnit.assertEquals(101, pt(v));
        library(me, "Wastes", "Forest", "Forest", "Island");
        library(opp, "Mountain", "Mountain", "Mountain");
        choices(me).confirm = true;
        choices(opp).confirm = true;
        kill(v);
        AssertJUnit.assertEquals("I put two basic-typed lands into play", 1 + 2, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals("not Wastes", 0, countNamed(me, ZoneType.Battlefield, "Wastes"));
        AssertJUnit.assertEquals("each player does", 2, countNamed(opp, ZoneType.Battlefield, "Mountain"));
        AssertJUnit.assertEquals("untapped", 1, tappedLands(me));
        AssertJUnit.assertEquals(0, tappedLands(opp));

        newGame();
        final Card v2 = creature("Veteran Explorer", me);
        library(me, "Forest", "Forest");
        library(opp, "Mountain", "Mountain");
        choices(me).confirm = false;
        choices(opp).confirm = true;
        kill(v2);
        AssertJUnit.assertEquals("I may decline", 0, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals("they search anyway", 2, countNamed(opp, ZoneType.Battlefield, "Mountain"));

        newGame();
        final Card v3 = creature("Veteran Explorer", me);
        library(me, "Forest");
        library(opp, "Mountain", "Mountain", "Mountain");
        choices(me).confirm = true;
        choices(opp).confirm = true;
        kill(v3);
        AssertJUnit.assertEquals("up to two: only one in the library", 1, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals("up to two, not three", 2, countNamed(opp, ZoneType.Battlefield, "Mountain"));
    }

    @Test
    public void viridianAcolyte() {
        newGame();
        final Card a = creature("Viridian Acolyte", me);
        AssertJUnit.assertEquals(101, pt(a));
        AssertJUnit.assertEquals("T: add C only", "", payableColors());
        mana(a, "Add {C}");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(COLORLESS));
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertTrue(current(a).isTapped());
        me.getManaPool().clearPool(false);

        newGame();
        final Card a2 = creature("Viridian Acolyte", me);
        final Card island = lands("Island", 1, me).get(0);
        AssertJUnit.assertEquals("1, T: one mana of any color", "WUBRG", payableColors());
        mana(a2, "any color");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertTrue("paid {1} with the Island", current(island).isTapped() && current(a2).isTapped());

        newGame();
        castPaying("Viridian Acolyte", 1);
    }

    @Test
    public void voidAttendant() {
        newGame();
        final Card v = creature("Void Attendant", me);
        AssertJUnit.assertEquals(203, pt(v));
        AssertJUnit.assertTrue("devoid", current(v).getColor().isColorless());
        AssertJUnit.assertTrue(current(v).hasKeyword(Keyword.INGEST));
        attack(me, null, v);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("ingest exiles the top two cards", 2, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(8, count(opp, ZoneType.Library));
        forests(1);
        activate(v, "Eldrazi Spawn");
        AssertJUnit.assertEquals("cost G", 1, tappedLands(me));
        AssertJUnit.assertEquals("two cards from exile into their graveyard", 0, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card spawn = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(spawn));
        AssertJUnit.assertTrue(spawn.getColor().isColorless() && spawn.getType().hasSubtype("Eldrazi") && spawn.getType().hasSubtype("Spawn"));
        mana(spawn, null);
        AssertJUnit.assertEquals("sacrifice: add C", 1, me.getManaPool().getAmountOfColor(COLORLESS));
        AssertJUnit.assertEquals("sacrificed", 0, tokens(me).size());

        newGame();
        final Card v2 = creature("Void Attendant", me);
        forests(1);
        addCardToZone("Woolly Thoctar", opp, ZoneType.Exile);
        addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        AssertJUnit.assertFalse("one card of theirs is not enough; mine don't count", canActivate(v2, "Eldrazi Spawn"));
        addCardToZone("Woolly Thoctar", opp, ZoneType.Exile);
        AssertJUnit.assertTrue(canActivate(v2, "Eldrazi Spawn"));
        activate(v2, "Eldrazi Spawn");
        AssertJUnit.assertEquals("their cards, not mine", 2, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));

        newGame();
        castPaying("Void Attendant", 2);
    }

    @Test
    public void vorinclexVoiceOfHunger() {
        newGame();
        final Card f1 = lands("Forest", 1, me).get(0);
        final Card w1 = lands("Wastes", 1, me).get(0);
        final Card v = creature("Vorinclex Voice of Hunger", me);
        AssertJUnit.assertEquals(706, pt(v));
        AssertJUnit.assertTrue(current(v).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue(current(v).getType().isLegendary());
        mana(current(f1), null);
        resolve();
        AssertJUnit.assertEquals("one more mana of the type it produced", 2, me.getManaPool().getAmountOfColor(MagicColor.GREEN));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("my land isn't stunned", 0, current(f1).getCounters(CounterEnumType.STUN));
        me.getManaPool().clearPool(false);
        mana(current(w1), null);
        resolve();
        AssertJUnit.assertEquals("colorless is a type too", 2, me.getManaPool().getAmountOfColor(COLORLESS));
        me.getManaPool().clearPool(false);

        final Card isl = lands("Island", 1, opp).get(0);
        mana(current(isl), null);
        resolve();
        AssertJUnit.assertEquals("an opponent's land gets a stun counter", 1, current(isl).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertEquals("and adds only its own mana", 1, opp.getManaPool().totalMana());
        AssertJUnit.assertEquals(0, me.getManaPool().totalMana());

        newGame();
        final Card isl2 = lands("Island", 1, opp).get(0);
        final Card f2 = lands("Forest", 1, me).get(0);
        mana(current(f2), null);
        AssertJUnit.assertEquals("without Vorinclex: one mana", 1, me.getManaPool().totalMana());
        mana(current(isl2), null);
        AssertJUnit.assertEquals("and no stun counter", 0, current(isl2).getCounters(CounterEnumType.STUN));

        newGame();
        final Card cast = castPaying("Vorinclex Voice of Hunger", 8);
        AssertJUnit.assertEquals("6GG", 706, pt(cast));
    }

    @Test
    public void warriorsLesson() {
        newGame();
        final Card a = creature("Carrion Feeder", me);
        final Card b = creature("Arbor Elf", me);
        final Card c = creature("Ornithopter", me);
        forests(1);
        final Card wl = hand("Warriors Lesson", me);
        AssertJUnit.assertTrue(wl.hasFlashSupertype());
        cast(wl, a, b, c);
        AssertJUnit.assertEquals("+1/+0", 201, pt(current(a)));
        AssertJUnit.assertEquals(201, pt(current(b)));
        AssertJUnit.assertEquals("up to two targets: not the third", 2, pt(current(c)));
        AssertJUnit.assertEquals("cost G", 1, tappedLands(me));
        choices(me).attackers = List.of(a, b, c);
        playUntil(me, PhaseType.MAIN2);
        choices(me).attackers = List.of();
        AssertJUnit.assertEquals("2 + 2 + 0 combat damage", 16, opp.getLife());
        AssertJUnit.assertEquals("two cards drawn", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, me.getNumDrawnThisTurn());

        // This turn only
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("+1/+0 is gone", 101, pt(current(a)));
        final int hand = count(me, ZoneType.Hand);
        attack(me, null, current(a), current(b));
        AssertJUnit.assertEquals("no draw from combat damage now", hand, count(me, ZoneType.Hand));

        newGame();
        forests(1);
        final Card theirs = creature("Ornithopter", opp);
        AssertJUnit.assertFalse("my creatures only", canTarget(hand("Warriors Lesson", me), me, current(theirs)));
    }

    @Test
    public void weaverOfHarmony() {
        newGame();
        final Card w1 = creature("Weaver of Harmony", me);
        AssertJUnit.assertEquals(202, pt(w1));
        final Card plain = creature("Carrion Feeder", me);
        final Card w2 = creature("Weaver of Harmony", me);
        final Card theirs = creature("Weaver of Harmony", opp);
        AssertJUnit.assertTrue(current(w1).isEnchantment() && current(w1).isCreature());
        AssertJUnit.assertEquals("other enchantment creatures I control get +1/+1", 303, pt(current(w1)));
        AssertJUnit.assertEquals(303, pt(current(w2)));
        AssertJUnit.assertEquals("not a creature that isn't an enchantment", 101, pt(current(plain)));
        AssertJUnit.assertEquals("not the opponent's", 202, pt(current(theirs)));

        // G, T: copy target activated or triggered ability from an enchantment source
        newGame();
        final Card weaver = creature("Weaver of Harmony", me);
        final Card mining = enter("Aggressive Mining", me);
        forests(2);
        put(me, ability(current(mining), "Draw two cards"), null);
        final SpellAbility onStack = game.getStack().peekAbility();
        activate(weaver, "Copy target", onStack);
        AssertJUnit.assertEquals("the copy draws two and so does the original", 4, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("a land sacrificed once; G paid", 1, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertTrue(current(weaver).isTapped());

        // An ability of a source that isn't an enchantment can't be copied
        newGame();
        final Card weaver2 = creature("Weaver of Harmony", me);
        final Card atog = creature("Atog", me);
        creature("Ornithopter", me);
        put(me, ability(current(atog), "+2/+2"), null);
        final SpellAbility atogOnStack = game.getStack().peekAbility();
        final SpellAbility copy = ability(current(weaver2), "Copy target");
        copy.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a creature's ability", copy.canTarget(atogOnStack));

        newGame();
        castPaying("Weaver of Harmony", 2);
    }

    @Test
    public void whirlwind() {
        newGame();
        final Card mineFly = creature("Faerie Miscreant", me);
        final Card theirFly = creature("Ornithopter", opp);
        final Card ground = creature("Carrion Feeder", me);
        final Card theirGround = creature("Woolly Thoctar", opp);
        final Card art = enter("Reapers Talisman", opp);
        castPaying("Whirlwind", 3);
        AssertJUnit.assertTrue("creatures with flying, mine and theirs",
                in(mineFly, ZoneType.Graveyard) && in(theirFly, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not the others", in(ground, ZoneType.Battlefield) && in(theirGround, ZoneType.Battlefield)
                && in(art, ZoneType.Battlefield));
    }

    @Test
    public void wildheartInvoker() {
        newGame();
        final Card inv = castPaying("Wildheart Invoker", 3);
        AssertJUnit.assertEquals(303, pt(inv));
        final Card c = creature("Carrion Feeder", opp);
        forests(6);
        activate(inv, "Target creature gets +6/+6", c);
        AssertJUnit.assertEquals("5G", 6, tappedLands(me) - 3);
        AssertJUnit.assertEquals("any creature: +6/+6", 707, pt(current(c)));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.TRAMPLE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn only", 101, pt(current(c)));
        AssertJUnit.assertFalse(current(c).hasKeyword(Keyword.TRAMPLE));

        newGame();
        forests(6);
        final Card own = creature("Wildheart Invoker", me);
        activate(own, "Target creature gets +6/+6", own);
        AssertJUnit.assertEquals(909, pt(current(own)));
    }

    @Test
    public void windingWay() {
        newGame();
        library(me, "Mountain", "Island", "Ornithopter", "Forest", "Woolly Thoctar");
        choices(me).type = "Creature";
        final Card w = castPaying("Winding Way", 2);
        AssertJUnit.assertTrue("creature or land is offered", choices(me).offeredTypes.contains("Creature") && choices(me).offeredTypes.contains("Land"));
        AssertJUnit.assertEquals("both creature cards to the hand", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(owns(me, ZoneType.Hand, "Woolly Thoctar") && owns(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("the rest and the spell to the graveyard", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue(owns(me, ZoneType.Graveyard, "Forest") && owns(me, ZoneType.Graveyard, "Island"));
        AssertJUnit.assertEquals("four cards revealed, the fifth stays", "Mountain", top(me).getName());
        AssertJUnit.assertEquals("four cards left the library", 11, count(me, ZoneType.Library));

        newGame();
        library(me, "Mountain", "Island", "Ornithopter", "Forest", "Woolly Thoctar");
        choices(me).type = "Land";
        castPaying("Winding Way", 2);
        AssertJUnit.assertEquals("both lands to the hand", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(owns(me, ZoneType.Hand, "Forest") && owns(me, ZoneType.Hand, "Island"));
        AssertJUnit.assertTrue(owns(me, ZoneType.Graveyard, "Woolly Thoctar") && owns(me, ZoneType.Graveyard, "Ornithopter"));
    }

    @Test
    public void wirewoodHerald() {
        newGame();
        final Card h = creature("Wirewood Herald", me);
        AssertJUnit.assertEquals(101, pt(h));
        library(me, "Woolly Thoctar", "Arbor Elf", "Island");
        choices(me).confirm = true;
        choices(me).prefer = e -> true;
        kill(h);
        AssertJUnit.assertEquals("one Elf card to the hand", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(owns(me, ZoneType.Hand, "Arbor Elf"));

        newGame();
        final Card h2 = creature("Wirewood Herald", me);
        library(me, "Woolly Thoctar", "Arbor Elf");
        choices(me).confirm = false;
        kill(h2);
        AssertJUnit.assertEquals("you may", 0, count(me, ZoneType.Hand));

        newGame();
        final Card h3 = creature("Wirewood Herald", me);
        library(me, "Woolly Thoctar", "Island");
        choices(me).confirm = true;
        choices(me).prefer = e -> true;
        kill(h3);
        AssertJUnit.assertEquals("no Elf in the library", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("the Herald itself is in the graveyard, not found", in(h3, ZoneType.Graveyard));

        newGame();
        castPaying("Wirewood Herald", 2);
    }

    @Test
    public void withstandDeath() {
        newGame();
        final Card c = creature("Carrion Feeder", me);
        final Card other = creature("Arbor Elf", me);
        lands("Mountain", 1, opp);
        final Card wd = hand("Withstand Death", me);
        AssertJUnit.assertTrue(wd.hasFlashSupertype());
        forests(1);
        cast(wd, c);
        AssertJUnit.assertEquals("cost G", 1, tappedLands(me));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.HEXPROOF) && current(c).hasKeyword(Keyword.INDESTRUCTIBLE));
        final Card st = hand("Searing Touch", opp);
        AssertJUnit.assertFalse("hexproof: the opponent can't target it", canTarget(st, opp, current(c)));
        AssertJUnit.assertTrue("another creature can be targeted", canTarget(st, opp, current(other)));
        kill(c);
        AssertJUnit.assertTrue("indestructible: lethal damage doesn't destroy it", in(c, ZoneType.Battlefield));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn only", current(c).hasKeyword(Keyword.HEXPROOF) || current(c).hasKeyword(Keyword.INDESTRUCTIBLE));

        // Any permanent
        newGame();
        final Card land = lands("Island", 1, opp).get(0);
        forests(1);
        cast(hand("Withstand Death", me), current(land));
        AssertJUnit.assertTrue("a land of the opponent's, too", current(land).hasKeyword(Keyword.HEXPROOF) && current(land).hasKeyword(Keyword.INDESTRUCTIBLE));
    }

    @Test
    public void wreathOfGeists() {
        newGame();
        grave("Ornithopter", me);
        grave("Woolly Thoctar", me);
        grave("Forest", me);
        grave("Woolly Thoctar", opp);
        final Card c = creature("Carrion Feeder", me);
        final Card aura = castPaying("Wreath of Geists", 1, c);
        AssertJUnit.assertEquals(current(c), aura.getEnchantingCard());
        AssertJUnit.assertEquals("+X/+X: two creature cards in my graveyard", 303, pt(current(c)));
        grave("Arbor Elf", me);
        resolve();
        AssertJUnit.assertEquals("X counts again", 404, pt(current(c)));
        AssertJUnit.assertFalse("enchants a creature only", canTarget(hand("Wreath of Geists", me), me, lands("Forest", 1, me).get(0)));
        AssertJUnit.assertTrue("ward", current(c).hasKeyword("Ward:2"));
        // The opponent pays ward 2
        lands("Forest", 3, opp);
        choices(opp).payUnless = true;
        oppCasts("Giant Growth", current(c));
        resolve();
        AssertJUnit.assertEquals("ward paid: Giant Growth resolved", 707, pt(current(c)));
        AssertJUnit.assertEquals("with the three lands", 3, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).filter(l -> current(l).isTapped()).count());

        newGame();
        grave("Ornithopter", me);
        final Card c2 = creature("Carrion Feeder", me);
        castPaying("Wreath of Geists", 1, c2);
        lands("Forest", 1, opp);
        choices(opp).payUnless = false;
        final SpellAbility gg = oppCasts("Giant Growth", current(c2));
        resolve();
        AssertJUnit.assertTrue("ward not paid: countered", in(gg.getHostCard(), ZoneType.Graveyard));
        AssertJUnit.assertEquals(202, pt(current(c2)));
    }
}
