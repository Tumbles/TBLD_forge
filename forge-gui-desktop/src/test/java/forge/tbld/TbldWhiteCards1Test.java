package forge.tbld;

import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.function.Predicate;

/** White TBLD cards, first batch: each card's abilities played in an engine game and checked against its text. */
public class TbldWhiteCards1Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Adorned Pouncer", "Aethergeode Miner", "Akrasan Squire", "Akroan Skyguard", "All That Glitters",
            "Angelic Exaltation", "Angelic Gift", "Arrest", "Arresters Zeal", "Artful Maneuver", "Astral Slide",
            "Auriok Edgewright", "Avacyns Memorial", "Aven Squire", "Axis of Mortality", "Azorius Justiciar",
            "Banishing Light", "Battle Screech", "Battlegrace Angel", "Binding Mummy", "Bishop of Rebirth",
            "Blade Instructor", "Blade-Blizzard Kitsune", "Blind Obedience", "Bring Down", "Bronze Guardian",
            "Catastrophe", "Cathar Commando", "Citadel Siege", "Clever Lumimancer", "Conclave Equenaut",
            "Consulate Crackdown", "Cosmic Intervention", "Dawn to Dusk", "Dawnbringer Charioteers", "Dazzling Angel",
            "Deadeye Harpooner", "Disposal Mummy", "Divine Gambit", "Elite Arrester", "Enlightened Ascetic", "Erase",
            "Essence Infusion", "Fabled Hero", "Fall of the Thran", "Famished Paladin", "Feeling of Dread",
            "Felidar Sovereign", "Flourishing Fox", "Forerunner of the Legion");

    private List<Card> plains(final int n) {
        return lands("Plains", n, me);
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

    private long tappedLands(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && current(c).isTapped()).count();
    }

    private long landCount(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count();
    }

    /** Whether the player's untapped mana sources can pay the cost of the spell or ability. */
    private boolean canPay(final SpellAbility sa) {
        sa.setActivatingPlayer(me);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false);
    }

    /** Whether the ability (an activated ability or a keyword's) can be played now from where the card is. */
    private boolean canActivate(final Card c, final String text) {
        return current(c).getAllPossibleAbilities(me, true).stream().anyMatch(sa -> sa.getDescription().contains(text));
    }

    /** Whether the player can activate the ability: its own conditions and static abilities that forbid it. */
    private static boolean canPlay(final Player p, final SpellAbility sa) {
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(sa.getHostCard(), p);
    }

    /** Whether the card is offered with a flashback spell now (it isn't when its flashback cost can't be paid). */
    private boolean hasFlashback(final Card c) {
        return current(c).getAllPossibleAbilities(me, false).stream().anyMatch(SpellAbility::isFlashback);
    }

    private SpellAbility flashback(final Card c) {
        return alternative(c, SpellAbility::isFlashback);
    }

    private static boolean canTarget(final SpellAbility sa, final Player p, final GameObject target) {
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    /** The opponent casts the card from their hand, leaving it on the stack. */
    private SpellAbility oppCasts(final String name, final GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private boolean countered(final SpellAbility spell) {
        return in(spell.getHostCard(), ZoneType.Graveyard);
    }

    private SpellAbility foretell(final Card c) {
        return current(c).getAllSpellAbilities().stream().filter(SpellAbility::isForetelling).findFirst().orElseThrow();
    }

    private Card top(final Player p) {
        return p.getCardsIn(ZoneType.Library).get(0);
    }

    /** The opponent targets the permanent with Searing Touch and doesn't pay ward: true if it was countered. */
    private boolean wardCounters(final Card target) {
        lands("Mountain", 1, opp);
        choices(opp).payUnless = false;
        final SpellAbility st = oppCasts("Searing Touch", current(target));
        resolve();
        return countered(st) && in(target, ZoneType.Battlefield) && current(target).getDamage() == 0;
    }

    /** Attacks with the creature, then puts the ninja in at declare blockers by its ninjutsu. */
    private Card ninjutsu(final String ninja, final Card attacker) {
        choices(me).attackers = List.of(attacker);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(me).attackers = List.of();
        final Card n = hand(ninja, me); // not earlier: the AI would cast it
        activate(n, "Ninjutsu");
        AssertJUnit.assertTrue("ninjutsu returns the attacker", in(attacker, ZoneType.Hand));
        AssertJUnit.assertTrue("tapped and attacking", current(n).isAttacking() && current(n).isTapped());
        return current(n);
    }

    @Test
    public void adornedPouncer() {
        newGame();
        final Card c = creature("Adorned Pouncer", me);
        AssertJUnit.assertEquals(101, pt(c));
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.DOUBLE_STRIKE));
        attack(me, null, c);
        AssertJUnit.assertEquals("double strike: 1 and 1", 18, opp.getLife());

        // Eternalize 3WW
        newGame();
        plains(4);
        final Card g = grave("Adorned Pouncer", me);
        AssertJUnit.assertFalse("four lands are not enough", canPay(ability(current(g), "Eternalize")));
        plains(1);
        activate(g, "Eternalize");
        AssertJUnit.assertEquals("3WW", 5, tappedLands(me));
        AssertJUnit.assertTrue("exiled as a cost", in(g, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertEquals("Adorned Pouncer", t.getName());
        AssertJUnit.assertEquals("4/4", 404, pt(t));
        AssertJUnit.assertTrue("black Zombie Cat", t.getColor().hasBlack() && !t.getColor().hasWhite()
                && t.getType().hasSubtype("Zombie") && t.getType().hasSubtype("Cat"));
        AssertJUnit.assertTrue("it has double strike", t.hasKeyword(Keyword.DOUBLE_STRIKE));

        newGame();
        plains(5);
        final Card g2 = grave("Adorned Pouncer", me);
        AssertJUnit.assertTrue("at sorcery speed", canActivate(g2, "Eternalize"));

        newGame();
        playUntil(opp, PhaseType.MAIN1); // the AI would eternalize it while turns pass
        plains(5);
        final Card g3 = grave("Adorned Pouncer", me);
        AssertJUnit.assertFalse("not at flash speed", canActivate(g3, "Eternalize"));
    }

    @Test
    public void aethergeodeMiner() {
        newGame();
        final Card m = creature("Aethergeode Miner", me);
        AssertJUnit.assertEquals(301, pt(m));
        AssertJUnit.assertFalse("no energy", canPlay(me, ability(current(m), "Exile")));
        attack(me, null, m);
        AssertJUnit.assertEquals("two energy counters", 2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue(current(m).isTapped());
        activate(m, "Exile");
        AssertJUnit.assertEquals("paid EE", 0, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue("returned to play", in(m, ZoneType.Battlefield));
        AssertJUnit.assertFalse("a new object: untapped", current(m).isTapped());
        AssertJUnit.assertTrue("a new object: summoning sick", current(m).isSick());

        // Only the creature itself gives energy
        newGame();
        final Card m2 = creature("Aethergeode Miner", me);
        final Card other = creature("Arbor Elf", me);
        attack(me, null, other);
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));
        me.setCounters(CounterEnumType.ENERGY, 1);
        AssertJUnit.assertFalse("one energy is not enough", canPlay(me, ability(current(m2), "Exile")));
    }

    @Test
    public void akrasanSquire() {
        newGame();
        final Card s = creature("Akrasan Squire", me);
        final Card o = creature("Ornithopter", me);
        attack(me, null, s);
        AssertJUnit.assertEquals("exalted", 202, pt(current(s)));
        AssertJUnit.assertTrue("vanguard", current(s).hasKeyword(Keyword.FIRST_STRIKE));

        newGame();
        final Card s2 = creature("Akrasan Squire", me);
        final Card o2 = creature("Ornithopter", me);
        attack(me, null, o2);
        AssertJUnit.assertEquals("a creature attacking alone", 103, pt(current(o2)));
        AssertJUnit.assertTrue(current(o2).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals(101, pt(current(s2)));

        newGame();
        final Card s3 = creature("Akrasan Squire", me);
        final Card o3 = creature("Ornithopter", me);
        attack(me, null, s3, o3);
        AssertJUnit.assertEquals("not alone", 101, pt(current(s3)));
        AssertJUnit.assertFalse(current(s3).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals(2, pt(current(o3)));
        AssertJUnit.assertFalse(current(o3).hasKeyword(Keyword.FIRST_STRIKE));
    }

    @Test
    public void akroanSkyguard() {
        newGame();
        plains(3);
        lands("Island", 1, opp);
        final Card c = creature("Akroan Skyguard", me);
        final Card other = creature("Arbor Elf", me);
        AssertJUnit.assertEquals(201, pt(c));
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.FLYING));
        oppCasts("Jump", current(c));
        resolve();
        AssertJUnit.assertEquals("their spell", 0, p1p1(c));
        cast(hand("Arresters Zeal", me), other);
        AssertJUnit.assertEquals("a spell that targets another creature", 0, p1p1(c));
        cast(hand("Arresters Zeal", me), c);
        AssertJUnit.assertEquals("heroic", 1, p1p1(c));
        AssertJUnit.assertEquals("+3/+1 until end of turn, plus the counter", 603, pt(current(c)));
    }

    @Test
    public void allThatGlitters() {
        newGame();
        plains(2);
        creature("Ornithopter", opp);
        final Card c = creature("Arbor Elf", me);
        cast(hand("All That Glitters", me), c);
        AssertJUnit.assertEquals("itself is an enchantment I control", 202, pt(current(c)));
        creature("Ornithopter", me);
        AssertJUnit.assertEquals("and an artifact", 303, pt(current(c)));
        enter("Axis of Mortality", me);
        AssertJUnit.assertEquals("and another enchantment", 404, pt(current(c)));
        enter("Axis of Mortality", opp);
        AssertJUnit.assertEquals("their permanents don't count", 404, pt(current(c)));
    }

    @Test
    public void angelicExaltation() {
        newGame();
        enter("Angelic Exaltation", me);
        final Card a = creature("Arbor Elf", me);
        creature("Ornithopter", me);
        creature("Arbor Elf", me);
        creature("Arbor Elf", opp);
        attack(me, null, a);
        AssertJUnit.assertEquals("+3/+3 for three creatures", 404, pt(current(a)));

        newGame();
        enter("Angelic Exaltation", me);
        final Card b = creature("Arbor Elf", me);
        final Card c = creature("Arbor Elf", me);
        attack(me, null, b, c);
        AssertJUnit.assertEquals("not alone", 101, pt(current(b)));
        AssertJUnit.assertEquals(101, pt(current(c)));

        // Angelcycling 1
        newGame();
        plains(1);
        final Card ex = hand("Angelic Exaltation", me);
        library(me, "Dazzling Angel");
        activate(ex, "cycling");
        AssertJUnit.assertTrue(in(ex, ZoneType.Graveyard));
        AssertJUnit.assertEquals("searched for an Angel and nothing else", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(named(me.getCardsIn(ZoneType.Hand).get(0), "Dazzling Angel"));
        AssertJUnit.assertEquals("tapped one land", 1, tappedLands(me));

        newGame();
        plains(1);
        activate(hand("Angelic Exaltation", me), "cycling");
        AssertJUnit.assertEquals("no Angel in the library", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void angelicGift() {
        newGame();
        plains(2);
        final Card c = creature("Arbor Elf", me);
        final Card gift = hand("Angelic Gift", me);
        AssertJUnit.assertTrue(gift.hasFlashSupertype());
        AssertJUnit.assertFalse(c.hasKeyword(Keyword.FLYING));
        cast(gift, c);
        AssertJUnit.assertTrue("enchanted creature has flying", current(c).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("draw a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("gain 2 life", 22, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertFalse(current(creature("Arbor Elf", me)).hasKeyword(Keyword.FLYING));
    }

    @Test
    public void arrest() {
        newGame();
        plains(4);
        final Card mine = creature("Arbor Elf", me);
        lands("Forest", 1, me).get(0).setTapped(true);
        AssertJUnit.assertTrue(CombatUtil.canAttack(current(mine)));
        AssertJUnit.assertTrue(canPlay(me, ability(current(mine), "Untap")));
        final Card arrest = hand("Arrest", me);
        cast(arrest, mine);
        AssertJUnit.assertFalse("can't attack", CombatUtil.canAttack(current(mine)));
        AssertJUnit.assertFalse("abilities can't be activated", canPlay(me, ability(current(mine), "Untap")));
        activate(arrest, "Return");
        AssertJUnit.assertTrue("returned to its owner's hand", in(arrest, ZoneType.Hand));
        AssertJUnit.assertEquals("1W to cast it, 1W to return it", 4, plainsTapped());
        AssertJUnit.assertTrue("free again", CombatUtil.canAttack(current(mine)));
        AssertJUnit.assertTrue(canPlay(me, ability(current(mine), "Untap")));

        newGame();
        plains(2);
        final Card theirs = creature("Ornithopter", opp);
        AssertJUnit.assertTrue(canBlock(current(theirs)));
        cast(hand("Arrest", me), theirs);
        AssertJUnit.assertFalse("can't block", canBlock(current(theirs)));
    }

    private long plainsTapped() {
        return me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Plains") && current(c).isTapped()).count();
    }

    @Test
    public void arrestersZeal() {
        newGame();
        plains(1);
        final Card c = creature("Arbor Elf", me);
        final Card z = hand("Arresters Zeal", me);
        AssertJUnit.assertTrue(z.hasFlashSupertype());
        cast(z, c);
        AssertJUnit.assertEquals("+3/+1", 402, pt(current(c)));
        AssertJUnit.assertTrue("addendum: in my main phase", current(c).hasKeyword(Keyword.FLYING));

        newGame();
        final Card c2 = creature("Arbor Elf", me);
        playUntil(me, PhaseType.MAIN2);
        plains(1);
        cast(hand("Arresters Zeal", me), c2);
        AssertJUnit.assertTrue("my second main phase too", current(c2).hasKeyword(Keyword.FLYING));

        newGame();
        final Card c3 = creature("Arbor Elf", me);
        playUntil(me, PhaseType.END_OF_TURN);
        plains(1);
        cast(hand("Arresters Zeal", me), c3);
        AssertJUnit.assertEquals(402, pt(current(c3)));
        AssertJUnit.assertFalse("not in a main phase", current(c3).hasKeyword(Keyword.FLYING));

        newGame();
        final Card c4 = creature("Arbor Elf", me);
        playUntil(opp, PhaseType.MAIN1);
        plains(1);
        cast(hand("Arresters Zeal", me), c4);
        AssertJUnit.assertEquals(402, pt(current(c4)));
        AssertJUnit.assertFalse("their main phase isn't mine", current(c4).hasKeyword(Keyword.FLYING));
    }

    @Test
    public void artfulManeuver() {
        newGame();
        plains(1);
        final Card c = creature("Ornithopter", me);
        final Card am = hand("Artful Maneuver", me);
        AssertJUnit.assertTrue(am.hasFlashSupertype());
        cast(am, c);
        AssertJUnit.assertEquals("+2/+2", 204, pt(current(c)));
        AssertJUnit.assertTrue("rebound: exiled as it resolves", in(am, ZoneType.Exile));
        choices(me).confirm = true;
        choices(me).targets = List.of(c);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 2, pt(current(c)));
        AssertJUnit.assertTrue("not before my next upkeep", in(am, ZoneType.Exile));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("cast again from exile", 204, pt(current(c)));
        AssertJUnit.assertTrue(in(am, ZoneType.Graveyard));

        newGame();
        plains(1);
        final Card c2 = creature("Ornithopter", me);
        final Card am2 = hand("Artful Maneuver", me);
        cast(am2, c2);
        choices(me).confirm = false;
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("not cast: no bonus", 2, pt(current(c2)));
        AssertJUnit.assertTrue(in(am2, ZoneType.Exile));
    }

    @Test
    public void astralSlide() {
        newGame();
        enter("Astral Slide", me);
        final Card victim = creature("Woolly Thoctar", opp);
        final Card fox = hand("Flourishing Fox", me);
        plains(1);
        choices(me).targets = List.of(victim);
        activate(fox, "Cycling");
        AssertJUnit.assertTrue("exiled by the trigger", in(victim, ZoneType.Exile));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("back at the next end step", in(victim, ZoneType.Battlefield));
        AssertJUnit.assertEquals("under its owner's control", opp, current(victim).getController());

        // A trigger for the opponent's cycling too; my creature returns to me
        newGame();
        enter("Astral Slide", me);
        final Card mine = creature("Arbor Elf", me);
        final Card foxOpp = hand("Flourishing Fox", opp);
        lands("Plains", 1, opp);
        choices(me).targets = List.of(mine);
        activate(foxOpp, "Cycling");
        AssertJUnit.assertTrue("whenever a player cycles a card", in(mine, ZoneType.Exile));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue(in(mine, ZoneType.Battlefield));
        AssertJUnit.assertEquals(me, current(mine).getController());

        // Up to one target
        newGame();
        enter("Astral Slide", me);
        final Card stays = creature("Arbor Elf", opp);
        plains(1);
        choices(me).targets = List.of();
        activate(hand("Flourishing Fox", me), "Cycling");
        AssertJUnit.assertTrue(in(stays, ZoneType.Battlefield));

        // Cycling 3
        newGame();
        plains(3);
        activate(hand("Astral Slide", me), "Cycling");
        AssertJUnit.assertEquals("cycling 3 draws a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(3, tappedLands(me));
    }

    @Test
    public void auriokEdgewright() {
        newGame();
        final Card e = creature("Auriok Edgewright", me);
        AssertJUnit.assertEquals(202, pt(e));
        AssertJUnit.assertTrue(e.hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertFalse(e.hasKeyword(Keyword.DOUBLE_STRIKE));
        for (int i = 0; i < 3; i++) {
            creature("Ornithopter", opp);
        }
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        AssertJUnit.assertFalse("two artifacts; theirs don't count", current(e).hasKeyword(Keyword.DOUBLE_STRIKE));
        final Card third = creature("Ornithopter", me);
        AssertJUnit.assertTrue("metalcraft", current(e).hasKeyword(Keyword.DOUBLE_STRIKE));
        AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.FIRST_STRIKE));
        game.getAction().moveToGraveyard(third, null);
        resolve();
        AssertJUnit.assertFalse("only as long as I control three", current(e).hasKeyword(Keyword.DOUBLE_STRIKE));
    }

    @Test
    public void avacynsMemorial() {
        newGame();
        final Card l = creature("Captain Ripley Vance", me);
        final Card w = creature("Woolly Thoctar", me);
        final Card ol = creature("Captain Ripley Vance", opp);
        final Card mem = enter("Avacyns Memorial", me);
        AssertJUnit.assertTrue("legendary creature I control", current(l).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertTrue("itself", current(mem).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertFalse("not a legendary permanent", current(w).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertFalse("not mine", current(ol).hasKeyword(Keyword.INDESTRUCTIBLE));

        // This costs 5 less if a legendary creature you control died this turn
        newGame();
        plains(3);
        AssertJUnit.assertFalse("5WWW with three Plains", canPay(hand("Avacyns Memorial", me).getFirstSpellAbility()));
        newGame();
        plains(3);
        final Card dying = creature("Captain Ripley Vance", me);
        kill(dying);
        AssertJUnit.assertTrue(in(dying, ZoneType.Graveyard));
        final Card m2 = hand("Avacyns Memorial", me);
        AssertJUnit.assertTrue("WWW after a legendary creature died", canPay(m2.getFirstSpellAbility()));
        cast(m2);
        AssertJUnit.assertTrue(in(m2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(3, tappedLands(me));

        newGame();
        plains(3);
        final Card theirs = creature("Captain Ripley Vance", opp);
        kill(theirs);
        AssertJUnit.assertFalse("theirs doesn't count", canPay(hand("Avacyns Memorial", me).getFirstSpellAbility()));

        newGame();
        plains(3);
        kill(creature("Woolly Thoctar", me));
        AssertJUnit.assertFalse("not legendary", canPay(hand("Avacyns Memorial", me).getFirstSpellAbility()));

        newGame();
        plains(3);
        kill(creature("Captain Ripley Vance", me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("only this turn", canPay(hand("Avacyns Memorial", me).getFirstSpellAbility()));
    }

    @Test
    public void avenSquire() {
        newGame();
        final Card a = creature("Aven Squire", me);
        AssertJUnit.assertEquals(201, pt(a));
        AssertJUnit.assertTrue(a.hasKeyword(Keyword.FLYING));
        attack(me, null, a);
        AssertJUnit.assertEquals("exalted", 302, pt(current(a)));

        newGame();
        final Card a2 = creature("Aven Squire", me);
        final Card b = creature("Arbor Elf", me);
        attack(me, null, a2, b);
        AssertJUnit.assertEquals("not alone", 201, pt(current(a2)));
    }

    @Test
    public void axisOfMortality() {
        newGame();
        enter("Axis of Mortality", me);
        opp.setLife(5, null);
        choices(me).confirm = true;
        choices(me).targets = List.of(me, opp);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("not at their upkeep", 20, me.getLife());
        AssertJUnit.assertEquals(5, opp.getLife());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("exchanged", 5, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());

        newGame();
        enter("Axis of Mortality", me);
        opp.setLife(5, null);
        choices(me).confirm = false;
        choices(me).targets = List.of(me, opp);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("you may", 20, me.getLife());
        AssertJUnit.assertEquals(5, opp.getLife());
    }

    @Test
    public void azoriusJusticiar() {
        newGame();
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Ornithopter", opp);
        final Card c = creature("Arbor Elf", opp);
        final Card land = lands("Plains", 1, opp).get(0);
        final Card mine = creature("Arbor Elf", me);
        choices(me).targets = List.of(land, mine, a, b, c);
        enter("Azorius Justiciar", me);
        AssertJUnit.assertTrue("two nonland permanents my opponents control", current(a).isDetained() && current(b).isDetained());
        AssertJUnit.assertFalse("only two", current(c).isDetained());
        AssertJUnit.assertFalse("not a land", current(land).isDetained());
        AssertJUnit.assertFalse("not mine", current(mine).isDetained());
        AssertJUnit.assertFalse(canBlock(current(a)));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("until my next turn", current(a).isDetained());

        // W/U W/U, Sacrifice this: counter unless its controller pays 2
        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        final Card j = creature("Azorius Justiciar", me);
        final Card target = creature("Arbor Elf", me);
        lands("Mountain", 1, opp);
        choices(opp).payUnless = false;
        final SpellAbility st = oppCasts("Searing Touch", current(target));
        activate(j, "Counter target", st);
        AssertJUnit.assertTrue("countered", countered(st));
        AssertJUnit.assertTrue("sacrificed", in(j, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, current(target).getDamage());
        AssertJUnit.assertEquals("W/U W/U", 2, tappedLands(me));

        newGame();
        plains(2);
        final Card j2 = creature("Azorius Justiciar", me);
        final Card target2 = creature("Arbor Elf", me);
        lands("Mountain", 3, opp);
        choices(opp).payUnless = true;
        final SpellAbility st2 = oppCasts("Searing Touch", current(target2));
        activate(j2, "Counter target", st2);
        AssertJUnit.assertTrue("they paid 2, so the spell resolved", in(target2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("two Plains pay W/U W/U", 2, tappedLands(me));
        AssertJUnit.assertEquals("R and 2", 3, tappedLands(opp));

        // They have one spare land: they can't pay 2
        newGame();
        plains(2);
        final Card j4 = creature("Azorius Justiciar", me);
        final Card target4 = creature("Arbor Elf", me);
        lands("Mountain", 2, opp);
        choices(opp).payUnless = true;
        final SpellAbility st4 = oppCasts("Searing Touch", current(target4));
        activate(j4, "Counter target", st4);
        AssertJUnit.assertTrue("they can't pay 2", countered(st4) && in(target4, ZoneType.Battlefield) && current(target4).getDamage() == 0);

        newGame();
        plains(1);
        final Card j3 = creature("Azorius Justiciar", me);
        AssertJUnit.assertFalse("one land is not enough", canPay(ability(current(j3), "Counter target")));
        lands("Forest", 1, me);
        AssertJUnit.assertFalse("W/U W/U: a Forest pays for neither", canPay(ability(current(j3), "Counter target")));
        plains(1);
        lands("Forest", 1, opp);
        final SpellAbility elf = oppCasts("Arbor Elf");
        AssertJUnit.assertFalse("noncreature spells only", canTarget(ability(current(j3), "Counter target"), me, elf));
        lands("Mountain", 1, opp);
        final SpellAbility touch = oppCasts("Searing Touch", me);
        AssertJUnit.assertTrue(canTarget(ability(current(j3), "Counter target"), me, touch));
    }

    @Test
    public void banishingLight() {
        newGame();
        plains(3);
        final Card t = creature("Woolly Thoctar", opp);
        final Card land = lands("Forest", 1, opp).get(0);
        choices(me).targets = List.of(land, t);
        final Card bl = enter("Banishing Light", me);
        AssertJUnit.assertTrue("nonland permanent exiled", in(t, ZoneType.Exile));
        AssertJUnit.assertTrue("not a land", in(land, ZoneType.Battlefield));
        game.getAction().moveToGraveyard(bl, null);
        resolve();
        AssertJUnit.assertTrue("returns when this leaves play", in(t, ZoneType.Battlefield));
        AssertJUnit.assertEquals("under its owner's control", opp, current(t).getController());

        newGame();
        final Card own = creature("Arbor Elf", me);
        choices(me).targets = List.of();
        enter("Banishing Light", me);
        AssertJUnit.assertTrue("up to one", in(own, ZoneType.Battlefield));

        newGame();
        final Card own2 = creature("Arbor Elf", me);
        choices(me).targets = List.of(own2);
        enter("Banishing Light", me);
        AssertJUnit.assertTrue("any nonland permanent", in(own2, ZoneType.Exile));
    }

    @Test
    public void battleScreech() {
        newGame();
        plains(4);
        final Card bs = hand("Battle Screech", me);
        cast(bs);
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertTrue("1/2 white Bird with flying", pt(t) == 102 && t.getColor().hasWhite()
                    && t.getType().hasSubtype("Bird") && t.hasKeyword(Keyword.FLYING) && t.isCreature());
        }
        AssertJUnit.assertTrue(in(bs, ZoneType.Graveyard));
        creature("Ornithopter", me);
        AssertJUnit.assertFalse("two white creatures and a colourless one", hasFlashback(bs));
        final Card squire = creature("Akrasan Squire", me);
        AssertJUnit.assertTrue("three white creatures", hasFlashback(bs));
        final long tappedBefore = tappedLands(me);
        cast(me, flashback(bs), null);
        AssertJUnit.assertEquals("flashback: two more Birds", 4, tokens(me).size());
        AssertJUnit.assertEquals("no mana paid", tappedBefore, tappedLands(me));
        AssertJUnit.assertTrue("tapped the three white creatures", current(squire).isTapped()
                && tokens(me).stream().filter(Card::isTapped).count() == 2);
        AssertJUnit.assertTrue("exiled", in(bs, ZoneType.Exile));
    }

    @Test
    public void battlegraceAngel() {
        newGame();
        final Card a = creature("Battlegrace Angel", me);
        AssertJUnit.assertEquals(404, pt(a));
        AssertJUnit.assertTrue(a.hasKeyword(Keyword.FLYING) && a.hasKeyword(Keyword.FIRST_STRIKE));
        attack(me, null, a);
        AssertJUnit.assertEquals("two exalted", 606, pt(current(a)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals(14, opp.getLife());
        AssertJUnit.assertEquals(26, me.getLife());

        newGame();
        creature("Battlegrace Angel", me);
        final Card elf = creature("Arbor Elf", me);
        attack(me, null, elf);
        AssertJUnit.assertEquals("any creature attacking alone: +2/+2", 303, pt(current(elf)));
        AssertJUnit.assertEquals("and lifelink", 17, opp.getLife());
        AssertJUnit.assertEquals(23, me.getLife());

        newGame();
        final Card a3 = creature("Battlegrace Angel", me);
        final Card elf3 = creature("Arbor Elf", me);
        attack(me, null, a3, elf3);
        AssertJUnit.assertEquals("not alone", 404, pt(current(a3)));
        AssertJUnit.assertFalse(current(elf3).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals(15, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void bindingMummy() {
        newGame();
        creature("Binding Mummy", me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card art = creature("Ornithopter", opp);
        choices(me).confirm = true;
        choices(me).targets = List.of(big);
        enter("Carrion Feeder", me);
        AssertJUnit.assertTrue("another Zombie entered: tap target creature", current(big).isTapped());
        choices(me).targets = List.of(art);
        enter("Carrion Feeder", me);
        AssertJUnit.assertTrue("or artifact", current(art).isTapped());

        newGame();
        creature("Binding Mummy", me);
        final Card t2 = creature("Woolly Thoctar", opp);
        choices(me).confirm = true;
        choices(me).targets = List.of(t2);
        enter("Arbor Elf", me);
        AssertJUnit.assertFalse("not a Zombie", current(t2).isTapped());
        enter("Carrion Feeder", opp);
        AssertJUnit.assertFalse("not under my control", current(t2).isTapped());

        newGame();
        final Card bm = enter("Binding Mummy", me);
        AssertJUnit.assertEquals(202, pt(bm));
        final Card t3 = creature("Woolly Thoctar", opp);
        choices(me).confirm = false;
        choices(me).targets = List.of(t3);
        enter("Carrion Feeder", me);
        AssertJUnit.assertFalse("you may", current(t3).isTapped());
    }

    @Test
    public void bishopOfRebirth() {
        newGame();
        final Card b = creature("Bishop of Rebirth", me);
        AssertJUnit.assertEquals(303, pt(b));
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.VIGILANCE) && b.hasKeyword(Keyword.LIFELINK));
        final Card cheap = grave("Dazzling Angel", me);
        final Card pricey = grave("Conclave Equenaut", me);
        final Card theirs = grave("Arbor Elf", opp);
        choices(me).confirm = true;
        choices(me).targets = List.of(pricey, theirs, cheap);
        attack(me, null, b);
        AssertJUnit.assertTrue("mana value 3 or less, from my graveyard", in(cheap, ZoneType.Battlefield));
        AssertJUnit.assertTrue("mana value 4", in(pricey, ZoneType.Graveyard));
        AssertJUnit.assertTrue("their graveyard", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertFalse("vigilance", current(b).isTapped());
        AssertJUnit.assertEquals("lifelink", 23, me.getLife());
        AssertJUnit.assertEquals(17, opp.getLife());

        newGame();
        final Card b2 = creature("Bishop of Rebirth", me);
        final Card cheap2 = grave("Ornithopter", me);
        choices(me).confirm = false;
        choices(me).targets = List.of(cheap2);
        attack(me, null, b2);
        AssertJUnit.assertTrue("you may", in(cheap2, ZoneType.Graveyard));
    }

    @Test
    public void bladeInstructor() {
        newGame();
        final Card bi = creature("Blade Instructor", me);
        AssertJUnit.assertEquals(301, pt(bi));
        AssertJUnit.assertTrue(bi.hasKeyword(Keyword.MENTOR));
        final Card small = creature("Ornithopter", me);
        final Card equal = creature("Aethergeode Miner", me);
        final Card big = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(big, equal, small);
        attack(me, null, bi, small, equal, big);
        AssertJUnit.assertEquals("lesser power", 1, p1p1(small));
        AssertJUnit.assertEquals("equal power", 0, p1p1(equal));
        AssertJUnit.assertEquals("greater power", 0, p1p1(big));
        AssertJUnit.assertEquals(0, p1p1(bi));

        newGame();
        final Card bi2 = creature("Blade Instructor", me);
        final Card small2 = creature("Ornithopter", me);
        choices(me).targets = List.of(small2);
        attack(me, null, small2);
        AssertJUnit.assertEquals("only when it attacks", 0, p1p1(small2));
    }

    @Test
    public void bladeBlizzardKitsune() {
        newGame();
        plains(3);
        final Card a = creature("Ornithopter", me);
        final Card n = ninjutsu("Blade-Blizzard Kitsune", a);
        AssertJUnit.assertEquals(202, pt(n));
        AssertJUnit.assertTrue(n.hasKeyword(Keyword.DOUBLE_STRIKE));
        AssertJUnit.assertEquals("2W", 3, tappedLands(me));
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("double strike: 2 and 2", 16, opp.getLife());
    }

    @Test
    public void blindObedience() {
        newGame();
        enter("Blind Obedience", me);
        AssertJUnit.assertTrue("their creature enters tapped", enter("Woolly Thoctar", opp).isTapped());
        AssertJUnit.assertTrue("their artifact creature enters tapped", enter("Ornithopter", opp).isTapped());
        AssertJUnit.assertTrue("their artifact enters tapped", enter("Avacyns Memorial", opp).isTapped());
        final Card land = enter("Plains", opp);
        AssertJUnit.assertFalse("a land isn't an artifact or a creature", current(land).isTapped());
        AssertJUnit.assertFalse("mine enter untapped", enter("Woolly Thoctar", me).isTapped());
        AssertJUnit.assertFalse(enter("Ornithopter", me).isTapped());
        AssertJUnit.assertFalse("my artifact", enter("Avacyns Memorial", me).isTapped());

        // Extort
        newGame();
        enter("Blind Obedience", me);
        plains(2);
        final Card c = creature("Arbor Elf", me);
        choices(me).confirm = true;
        cast(hand("Arresters Zeal", me), c);
        AssertJUnit.assertEquals("extort", 19, opp.getLife());
        AssertJUnit.assertEquals(21, me.getLife());
        AssertJUnit.assertEquals("the spell and the extort payment", 2, tappedLands(me));

        newGame();
        enter("Blind Obedience", me);
        plains(2);
        final Card c2 = creature("Arbor Elf", me);
        choices(me).confirm = false;
        cast(hand("Arresters Zeal", me), c2);
        AssertJUnit.assertEquals("not paid", 20, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void bringDown() {
        newGame();
        plains(1);
        final Card big = creature("Woolly Thoctar", opp);
        final Card small = creature("Aethergeode Miner", opp);
        final Card bd = hand("Bring Down", me);
        AssertJUnit.assertFalse("a sorcery", bd.hasFlashSupertype());
        AssertJUnit.assertFalse("power 3 or less", canTarget(bd.getFirstSpellAbility(), me, small));
        AssertJUnit.assertTrue(canTarget(bd.getFirstSpellAbility(), me, big));
        choices(me).number = 0;
        cast(bd, big);
        AssertJUnit.assertTrue(in(big, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(small, ZoneType.Battlefield));

        // Replicate: tap two untapped creatures you control
        newGame();
        plains(1);
        final Card t1 = creature("Woolly Thoctar", opp);
        final Card t2 = creature("Woolly Thoctar", opp);
        final Card m1 = creature("Arbor Elf", me);
        final Card m2 = creature("Arbor Elf", me);
        choices(me).number = 1;
        cast(hand("Bring Down", me), t1);
        AssertJUnit.assertTrue("the original and its copy", in(t1, ZoneType.Graveyard) && in(t2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("tapped two creatures", current(m1).isTapped() && current(m2).isTapped());

        newGame();
        plains(1);
        final Card t3 = creature("Woolly Thoctar", opp);
        final Card t4 = creature("Woolly Thoctar", opp);
        creature("Arbor Elf", me);
        creature("Arbor Elf", me);
        choices(me).number = 0;
        cast(hand("Bring Down", me), t3);
        AssertJUnit.assertTrue("not replicated", in(t3, ZoneType.Graveyard) && in(t4, ZoneType.Battlefield));
    }

    @Test
    public void bronzeGuardian() {
        newGame();
        final Card g = creature("Bronze Guardian", me);
        AssertJUnit.assertEquals("its power is the number of artifacts I control: itself", 105, pt(g));
        AssertJUnit.assertTrue(g.hasKeyword(Keyword.DOUBLE_STRIKE));
        final Card o = creature("Ornithopter", me);
        AssertJUnit.assertEquals(205, pt(current(g)));
        creature("Ornithopter", opp);
        AssertJUnit.assertEquals("theirs don't count", 205, pt(current(g)));
        AssertJUnit.assertTrue("ward 2", wardCounters(g));
        AssertJUnit.assertTrue("other artifacts I control have ward 2", wardCounters(o));
        AssertJUnit.assertFalse("a creature that isn't an artifact", wardCounters(creature("Woolly Thoctar", me)));
        // The ward cost is 2: with one spare land they can't pay it, with two they can
        lands("Mountain", 2, opp);
        choices(opp).payUnless = true;
        final SpellAbility cantPay = oppCasts("Searing Touch", current(g));
        resolve();
        AssertJUnit.assertTrue("one spare land: countered", countered(cantPay) && current(g).getDamage() == 0);
        lands("Mountain", 1, opp);
        final SpellAbility cantPayO = oppCasts("Searing Touch", current(o));
        resolve();
        AssertJUnit.assertTrue("other artifacts too: one spare land, countered", countered(cantPayO) && in(o, ZoneType.Battlefield));
        lands("Mountain", 3, opp);
        oppCasts("Searing Touch", current(o));
        resolve();
        AssertJUnit.assertFalse("they paid 2: the spell resolved", in(o, ZoneType.Battlefield));

        newGame();
        final Card o2 = creature("Ornithopter", me);
        AssertJUnit.assertFalse("without the Guardian", wardCounters(o2));
    }

    @Test
    public void catastrophe() {
        newGame();
        plains(6);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        lands("Forest", 2, opp);
        choices(me).modes.add("Destroy all creatures");
        cast(hand("Catastrophe", me));
        AssertJUnit.assertTrue("all creatures", in(mine, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals("no lands", 6, landCount(me));
        AssertJUnit.assertEquals(2, landCount(opp));

        newGame();
        plains(6);
        final Card mine2 = creature("Arbor Elf", me);
        lands("Forest", 2, opp);
        choices(me).modes.add("Destroy all lands");
        cast(hand("Catastrophe", me));
        AssertJUnit.assertTrue("creatures stay", in(mine2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("all lands", 0, landCount(me));
        AssertJUnit.assertEquals(0, landCount(opp));

        // Foretell 3WW
        newGame();
        plains(5);
        final Card c = hand("Catastrophe", me);
        final Card victim = creature("Woolly Thoctar", opp);
        cast(me, foretell(c), null);
        AssertJUnit.assertTrue(in(c, ZoneType.Exile) && current(c).isForetold());
        AssertJUnit.assertEquals("pay 2", 2, tappedLands(me));
        playUntil(me, PhaseType.MAIN1);
        choices(me).modes.add("Destroy all creatures");
        cast(me, alternative(c, SpellAbility::isForetold), null);
        AssertJUnit.assertEquals("foretell cost 3WW", 5, tappedLands(me));
        AssertJUnit.assertTrue(in(victim, ZoneType.Graveyard));
    }

    @Test
    public void catharCommando() {
        newGame();
        plains(2);
        final Card cc = creature("Cathar Commando", me);
        AssertJUnit.assertTrue(cc.hasFlashSupertype());
        AssertJUnit.assertEquals(301, pt(cc));
        final Card art = creature("Ornithopter", opp);
        final Card ench = enter("Axis of Mortality", opp);
        final Card thoctar = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("not a creature that isn't an artifact", canTarget(ability(current(cc), "Destroy"), me, thoctar));
        activate(cc, "Destroy target", art);
        AssertJUnit.assertTrue(in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed", in(cc, ZoneType.Graveyard));
        AssertJUnit.assertEquals("1", 1, tappedLands(me));

        newGame();
        plains(2);
        final Card cc2 = creature("Cathar Commando", me);
        final Card ench2 = enter("Axis of Mortality", opp);
        activate(cc2, "Destroy target", ench2);
        AssertJUnit.assertTrue("enchantment", in(ench2, ZoneType.Graveyard));
    }

    @Test
    public void citadelSiege() {
        newGame();
        choices(me).modes.add("Khans");
        enter("Citadel Siege", me);
        final Card c = creature("Arbor Elf", me);
        final Card oc = creature("Arbor Elf", opp);
        choices(me).targets = List.of(oc, c);
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("Khans: two +1/+1 counters on a creature I control", 2, p1p1(c));
        AssertJUnit.assertEquals(0, p1p1(oc));
        AssertJUnit.assertFalse("it doesn't tap", current(oc).isTapped());
        playUntil(opp, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertFalse("not at their beginning of combat", current(oc).isTapped() || current(c).isTapped());
        AssertJUnit.assertEquals(2, p1p1(c));

        newGame();
        choices(me).modes.add("Dragons");
        enter("Citadel Siege", me);
        final Card c2 = creature("Arbor Elf", me);
        final Card oc2 = creature("Arbor Elf", opp);
        choices(me).targets = List.of(c2, oc2);
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("Dragons: nothing at my beginning of combat", 0, p1p1(c2));
        AssertJUnit.assertFalse(current(c2).isTapped() || current(oc2).isTapped());
        playUntil(opp, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertTrue("tap target creature that player controls", current(oc2).isTapped());
        AssertJUnit.assertFalse(current(c2).isTapped());
    }

    @Test
    public void cleverLumimancer() {
        newGame();
        plains(2);
        final Card c = creature("Clever Lumimancer", me);
        final Card target = creature("Arbor Elf", opp);
        AssertJUnit.assertEquals(1, pt(c));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("a creature spell", 1, pt(current(c)));
        cast(hand("Arresters Zeal", me), target);
        AssertJUnit.assertEquals("a sorcery spell", 203, pt(current(c)));
        cast(hand("Arresters Zeal", me), target);
        AssertJUnit.assertEquals("again", 405, pt(current(c)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn", 1, pt(current(c)));

        newGame();
        plains(2);
        lands("Mountain", 3, me);
        final Card c2 = creature("Clever Lumimancer", me);
        final Card target2 = creature("Arbor Elf", opp);
        cast(hand("Howl of the Horde", me));
        AssertJUnit.assertEquals("Howl of the Horde is a sorcery", 203, pt(current(c2)));
        cast(hand("Arresters Zeal", me), target2);
        AssertJUnit.assertEquals("cast and copied: +2/+2 twice more", 607, pt(current(c2)));
    }

    @Test
    public void conclaveEquenaut() {
        newGame();
        plains(2);
        final Card a = creature("Carrion Feeder", me);
        final Card b = creature("Carrion Feeder", me);
        playUntil(me, PhaseType.MAIN2); // the AI convokes only after combat
        final Card e = hand("Conclave Equenaut", me);
        AssertJUnit.assertTrue(e.hasFlashSupertype());
        AssertJUnit.assertTrue(e.hasKeyword(Keyword.CONVOKE));
        cast(e);
        AssertJUnit.assertTrue("convoke tapped both creatures", current(a).isTapped() && current(b).isTapped());
        AssertJUnit.assertEquals("2WW: two Plains and two creatures", 2, tappedLands(me));
        AssertJUnit.assertEquals(303, pt(current(e)));
        AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.FLYING));

        newGame();
        addToken("tbld_w_1_2_bird_flying", me);
        final Card e2 = creature("Conclave Equenaut", me);
        kill(e2);
        AssertJUnit.assertEquals("populate: a copy of the Bird token", 2, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).stream().allMatch(t -> t.getType().hasSubtype("Bird") && pt(t) == 102));

        newGame();
        final Card e3 = creature("Conclave Equenaut", me);
        kill(e3);
        AssertJUnit.assertEquals("no creature token to copy", 0, tokens(me).size());
    }

    @Test
    public void consulateCrackdown() {
        newGame();
        final Card oa = creature("Ornithopter", opp);
        final Card ob = creature("Ornithopter", opp);
        final Card mine = creature("Ornithopter", me);
        final Card oc = creature("Arbor Elf", opp);
        final Card cc = enter("Consulate Crackdown", me);
        AssertJUnit.assertTrue("all artifacts my opponents control", in(oa, ZoneType.Exile) && in(ob, ZoneType.Exile));
        AssertJUnit.assertTrue("mine and their other permanents stay", in(mine, ZoneType.Battlefield) && in(oc, ZoneType.Battlefield));
        game.getAction().moveToGraveyard(cc, null);
        resolve();
        AssertJUnit.assertTrue("until this leaves play", in(oa, ZoneType.Battlefield) && in(ob, ZoneType.Battlefield));
        AssertJUnit.assertEquals(opp, current(oa).getController());
    }

    @Test
    public void cosmicIntervention() {
        newGame();
        plains(4);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card ci = hand("Cosmic Intervention", me);
        AssertJUnit.assertTrue(ci.hasFlashSupertype());
        cast(ci);
        kill(mine);
        kill(theirs);
        AssertJUnit.assertTrue("exiled instead", in(mine, ZoneType.Exile));
        AssertJUnit.assertTrue("only my permanents", in(theirs, ZoneType.Graveyard));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("returned at the next end step", in(mine, ZoneType.Battlefield));
        AssertJUnit.assertEquals(me, current(mine).getController());
        playUntil(opp, PhaseType.MAIN1);
        kill(mine);
        AssertJUnit.assertTrue("only this turn", in(mine, ZoneType.Graveyard));

        // Foretell W
        newGame();
        plains(3);
        final Card c = hand("Cosmic Intervention", me);
        cast(me, foretell(c), null);
        AssertJUnit.assertTrue(in(c, ZoneType.Exile) && current(c).isForetold());
        AssertJUnit.assertEquals("pay 2", 2, tappedLands(me));
        playUntil(me, PhaseType.MAIN1);
        cast(me, alternative(c, SpellAbility::isForetold), null);
        AssertJUnit.assertEquals("foretell cost W", 1, tappedLands(me));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    @Test
    public void dawnToDusk() {
        newGame();
        plains(2);
        final Card old = grave("All That Glitters", me);
        final Card target = enter("Axis of Mortality", opp);
        choices(me).modes.add("Return target enchantment card");
        choices(me).modes.add("Destroy target enchantment");
        cast(hand("Dawn to Dusk", me), old, target);
        AssertJUnit.assertTrue("returned to my hand", in(old, ZoneType.Hand));
        AssertJUnit.assertTrue("destroyed", in(target, ZoneType.Graveyard));

        newGame();
        plains(2);
        final Card old2 = grave("All That Glitters", me);
        final Card target2 = enter("Axis of Mortality", opp);
        choices(me).modes.add("Destroy target enchantment");
        cast(hand("Dawn to Dusk", me), target2);
        AssertJUnit.assertTrue(in(target2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("only the chosen mode", in(old2, ZoneType.Graveyard));

        newGame();
        plains(2);
        final Card old3 = grave("All That Glitters", me);
        final Card theirsGrave = grave("All That Glitters", opp);
        final Card target3 = enter("Axis of Mortality", opp);
        final Card dd = hand("Dawn to Dusk", me);
        choices(me).modes.add("Return target enchantment card");
        cast(dd, theirsGrave, old3);
        AssertJUnit.assertTrue("from my graveyard", in(old3, ZoneType.Hand));
        AssertJUnit.assertTrue("not theirs", in(theirsGrave, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not destroyed", in(target3, ZoneType.Battlefield));
    }

    @Test
    public void dawnbringerCharioteers() {
        newGame();
        plains(3);
        final Card c = creature("Dawnbringer Charioteers", me);
        final Card other = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        AssertJUnit.assertEquals(304, pt(c));
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.FLYING) && c.hasKeyword(Keyword.LIFELINK));
        cast(hand("Arresters Zeal", me), other);
        AssertJUnit.assertEquals("a spell that targets another creature", 0, p1p1(c));
        cast(hand("Arresters Zeal", me), c);
        AssertJUnit.assertEquals("heroic: a counter on each creature I control", 1, p1p1(c));
        AssertJUnit.assertEquals(1, p1p1(other));
        AssertJUnit.assertEquals(0, p1p1(theirs));
    }

    @Test
    public void dazzlingAngel() {
        newGame();
        plains(4);
        final Card a = enter("Dazzling Angel", me);
        AssertJUnit.assertEquals(203, pt(a));
        AssertJUnit.assertTrue(a.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("not itself", 20, me.getLife());
        enter("Arbor Elf", me);
        AssertJUnit.assertEquals("another creature I control", 21, me.getLife());
        enter("Arbor Elf", opp);
        AssertJUnit.assertEquals("not theirs", 21, me.getLife());
        enter("Axis of Mortality", me);
        AssertJUnit.assertEquals("not a noncreature permanent", 21, me.getLife());
        cast(hand("Battle Screech", me));
        AssertJUnit.assertEquals("tokens too", 23, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void deadeyeHarpooner() {
        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        t.setTapped(true);
        final Card u = creature("Arbor Elf", opp);
        choices(me).targets = List.of(u, t);
        final Card h = enter("Deadeye Harpooner", me);
        AssertJUnit.assertEquals(202, pt(h));
        AssertJUnit.assertTrue("no revolt", in(t, ZoneType.Battlefield));

        newGame();
        final Card t2 = creature("Woolly Thoctar", opp);
        t2.setTapped(true);
        final Card u2 = creature("Arbor Elf", opp);
        kill(creature("Arbor Elf", me));
        choices(me).targets = List.of(u2, t2);
        enter("Deadeye Harpooner", me);
        AssertJUnit.assertTrue("revolt: a tapped creature an opponent controls", in(t2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("an untapped one is not a target", in(u2, ZoneType.Battlefield));

        newGame();
        final Card t3 = creature("Woolly Thoctar", opp);
        t3.setTapped(true);
        kill(creature("Arbor Elf", opp));
        choices(me).targets = List.of(t3);
        enter("Deadeye Harpooner", me);
        AssertJUnit.assertTrue("their permanent left play, not mine", in(t3, ZoneType.Battlefield));

        newGame();
        final Card t4 = creature("Woolly Thoctar", me);
        t4.setTapped(true);
        kill(creature("Arbor Elf", me));
        choices(me).targets = List.of(t4);
        enter("Deadeye Harpooner", me);
        AssertJUnit.assertTrue("an opponent's creature only", in(t4, ZoneType.Battlefield));
    }

    @Test
    public void disposalMummy() {
        newGame();
        final Card mine = grave("Arbor Elf", me);
        final Card theirs = grave("Arbor Elf", opp);
        choices(me).targets = List.of(theirs);
        final Card dm = enter("Disposal Mummy", me);
        AssertJUnit.assertEquals(201, pt(dm));
        AssertJUnit.assertTrue("exiled a card from a graveyard", in(theirs, ZoneType.Exile));
        AssertJUnit.assertTrue(in(mine, ZoneType.Graveyard));
        choices(me).targets = List.of(mine);
        enter("Carrion Feeder", me);
        AssertJUnit.assertTrue("another Zombie doesn't trigger it", in(mine, ZoneType.Graveyard));

        newGame();
        final Card mine2 = grave("Arbor Elf", me);
        choices(me).targets = List.of(mine2);
        enter("Disposal Mummy", me);
        AssertJUnit.assertTrue("from either graveyard", in(mine2, ZoneType.Exile));

        newGame();
        final Card mine3 = grave("Arbor Elf", me);
        choices(me).targets = List.of();
        enter("Disposal Mummy", me);
        AssertJUnit.assertTrue("up to one", in(mine3, ZoneType.Graveyard));
    }

    @Test
    public void divineGambit() {
        newGame();
        plains(1);
        final Card t = creature("Arbor Elf", opp);
        final Card mine = creature("Arbor Elf", me);
        final Card thoctar = hand("Woolly Thoctar", opp);
        final Card sorcery = hand("Essence Infusion", opp);
        final Card dg = hand("Divine Gambit", me);
        AssertJUnit.assertFalse("only an opponent's permanent", canTarget(dg.getFirstSpellAbility(), me, mine));
        choices(opp).prefer = c -> named(c, "Essence Infusion") || named(c, "Woolly Thoctar");
        cast(dg, t);
        AssertJUnit.assertTrue("exiled", in(t, ZoneType.Exile));
        AssertJUnit.assertTrue("that player put a nonsorcery card from their hand into play", in(thoctar, ZoneType.Battlefield));
        AssertJUnit.assertEquals(opp, current(thoctar).getController());
        AssertJUnit.assertTrue("not a sorcery", in(sorcery, ZoneType.Hand));

        newGame();
        plains(1);
        final Card t2 = creature("Arbor Elf", opp);
        final Card sorcery2 = hand("Essence Infusion", opp);
        final Card thoctar2 = hand("Woolly Thoctar", opp);
        choices(opp).prefer = c -> false;
        cast(hand("Divine Gambit", me), t2);
        AssertJUnit.assertTrue(in(t2, ZoneType.Exile));
        AssertJUnit.assertTrue("they may", in(thoctar2, ZoneType.Hand) && in(sorcery2, ZoneType.Hand));
    }

    @Test
    public void eliteArrester() {
        newGame();
        lands("Island", 1, me);
        plains(1);
        final Card ea = creature("Elite Arrester", me);
        AssertJUnit.assertEquals(4, pt(ea));
        final Card t = creature("Woolly Thoctar", opp);
        activate(ea, "Detain", t);
        AssertJUnit.assertTrue(current(t).isDetained());
        AssertJUnit.assertFalse("can't block", canBlock(current(t)));
        AssertJUnit.assertTrue(current(ea).isTapped());
        AssertJUnit.assertEquals("1U", 2, tappedLands(me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("until my next turn", current(t).isDetained());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse(current(t).isDetained());

        // W/U W/U, Sacrifice this: counter target noncreature spell unless its controller pays 2
        newGame();
        plains(2);
        final Card ea2 = creature("Elite Arrester", me);
        final Card target = creature("Arbor Elf", me);
        lands("Mountain", 1, opp);
        choices(opp).payUnless = false;
        final SpellAbility st = oppCasts("Searing Touch", current(target));
        activate(ea2, "Counter target", st);
        AssertJUnit.assertTrue("countered", countered(st));
        AssertJUnit.assertTrue("sacrificed", in(ea2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("W/U W/U", 2, tappedLands(me));
        AssertJUnit.assertEquals(0, current(target).getDamage());

        newGame();
        lands("Island", 2, me);
        final Card ea3 = creature("Elite Arrester", me);
        final Card target3 = creature("Arbor Elf", me);
        lands("Mountain", 3, opp);
        choices(opp).payUnless = true;
        final SpellAbility st3 = oppCasts("Searing Touch", current(target3));
        activate(ea3, "Counter target", st3);
        AssertJUnit.assertTrue("they paid 2, so the spell resolved", in(target3, ZoneType.Graveyard));
        AssertJUnit.assertEquals("R and 2", 3, tappedLands(opp));

        // They have one spare land: they can't pay 2
        newGame();
        plains(2);
        final Card ea5 = creature("Elite Arrester", me);
        final Card target5 = creature("Arbor Elf", me);
        lands("Mountain", 2, opp);
        choices(opp).payUnless = true;
        final SpellAbility st5 = oppCasts("Searing Touch", current(target5));
        activate(ea5, "Counter target", st5);
        AssertJUnit.assertTrue("they can't pay 2", countered(st5) && in(target5, ZoneType.Battlefield) && current(target5).getDamage() == 0);

        newGame();
        plains(1);
        final Card ea4 = creature("Elite Arrester", me);
        AssertJUnit.assertFalse("one land is not enough", canPay(ability(current(ea4), "Counter target")));
        lands("Forest", 1, me);
        AssertJUnit.assertFalse("W/U W/U: no generic mana, a Forest pays for neither", canPay(ability(current(ea4), "Counter target")));
        plains(1);
        lands("Forest", 1, opp);
        final SpellAbility elf = oppCasts("Arbor Elf");
        AssertJUnit.assertFalse("noncreature spells only", canTarget(ability(current(ea4), "Counter target"), me, elf));
    }

    @Test
    public void enlightenedAscetic() {
        newGame();
        final Card ench = enter("Axis of Mortality", opp);
        final Card t = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(t, ench);
        final Card ea = enter("Enlightened Ascetic", me);
        AssertJUnit.assertEquals(102, pt(ea));
        AssertJUnit.assertTrue("exiled the enchantment", in(ench, ZoneType.Exile));
        AssertJUnit.assertTrue("only an enchantment", in(t, ZoneType.Battlefield));

        newGame();
        final Card mine = enter("Axis of Mortality", me);
        choices(me).targets = List.of(mine);
        enter("Enlightened Ascetic", me);
        AssertJUnit.assertTrue("any enchantment", in(mine, ZoneType.Exile));

        newGame();
        final Card ench3 = enter("Axis of Mortality", opp);
        choices(me).targets = List.of();
        enter("Enlightened Ascetic", me);
        AssertJUnit.assertTrue("up to one", in(ench3, ZoneType.Battlefield));
    }

    @Test
    public void erase() {
        newGame();
        plains(1);
        final Card ench = enter("Axis of Mortality", opp);
        library(me, "Ornithopter", "Arbor Elf");
        choices(me).prefer = called("Ornithopter");
        final int lib = count(me, ZoneType.Library);
        final Card erase = hand("Erase", me);
        AssertJUnit.assertTrue(erase.hasFlashSupertype());
        cast(erase, ench);
        AssertJUnit.assertTrue("exiled the enchantment", in(ench, ZoneType.Exile));
        final Card exiledTop = me.getCardsIn(ZoneType.Exile).stream().filter(c -> named(c, "Ornithopter")).findFirst().orElse(null);
        AssertJUnit.assertNotNull("scan: exiled one of the top two", exiledTop);
        AssertJUnit.assertEquals("the other goes back on top", "Arbor Elf", top(me).getName());
        AssertJUnit.assertEquals(lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("no draw", 0, count(me, ZoneType.Hand));

        // Scan looks at two cards, not three
        newGame();
        plains(1);
        final Card ench2 = enter("Axis of Mortality", opp);
        library(me, "Dazzling Angel", "Ornithopter", "Arbor Elf");
        choices(me).prefer = called("Dazzling Angel");
        cast(hand("Erase", me), ench2);
        AssertJUnit.assertTrue(in(ench2, ZoneType.Exile));
        AssertJUnit.assertTrue("the third card wasn't offered", me.getCardsIn(ZoneType.Exile).stream().noneMatch(c -> named(c, "Dazzling Angel")));
        AssertJUnit.assertTrue("it is still in the library", me.getCardsIn(ZoneType.Library).stream().anyMatch(c -> named(c, "Dazzling Angel")));
        AssertJUnit.assertEquals("one of the top two was exiled", 1, me.getCardsIn(ZoneType.Exile).stream()
                .filter(c -> named(c, "Ornithopter") || named(c, "Arbor Elf")).count());

        newGame();
        plains(1);
        final Card creatureTarget = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("enchantments only", canTarget(hand("Erase", me).getFirstSpellAbility(), me, creatureTarget));
    }

    @Test
    public void essenceInfusion() {
        newGame();
        plains(2);
        final Card c = creature("Ornithopter", me);
        final Card ei = hand("Essence Infusion", me);
        AssertJUnit.assertFalse("a sorcery", ei.hasFlashSupertype());
        cast(ei, c);
        AssertJUnit.assertEquals("two +1/+1 counters", 2, p1p1(c));
        AssertJUnit.assertEquals(204, pt(current(c)));
        AssertJUnit.assertTrue("lifelink", current(c).hasKeyword(Keyword.LIFELINK));
        attack(me, null, c);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn only", current(c).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals("the counters stay", 2, p1p1(current(c)));
    }

    @Test
    public void fabledHero() {
        newGame();
        plains(3);
        lands("Island", 1, opp);
        final Card h = creature("Fabled Hero", me);
        final Card other = creature("Arbor Elf", me);
        AssertJUnit.assertEquals(202, pt(h));
        AssertJUnit.assertTrue(h.hasKeyword(Keyword.DOUBLE_STRIKE) && h.hasKeyword(Keyword.VIGILANCE));
        oppCasts("Jump", current(h));
        resolve();
        AssertJUnit.assertEquals("their spell", 0, p1p1(h));
        cast(hand("Arresters Zeal", me), other);
        AssertJUnit.assertEquals("a spell that targets another creature", 0, p1p1(h));
        cast(hand("Arresters Zeal", me), h);
        AssertJUnit.assertEquals("heroic", 1, p1p1(h));
        AssertJUnit.assertEquals(0, p1p1(other));

        newGame();
        final Card h2 = creature("Fabled Hero", me);
        attack(me, null, h2);
        AssertJUnit.assertEquals("double strike: 2 and 2", 16, opp.getLife());
        AssertJUnit.assertFalse("vigilance", current(h2).isTapped());
    }

    @Test
    public void fallOfTheThran() {
        newGame();
        plains(5);
        lands("Forest", 3, opp);
        final Card saga = hand("Fall of the Thran", me);
        cast(saga);
        AssertJUnit.assertEquals("I: destroy all lands", 0, landCount(me));
        AssertJUnit.assertEquals(0, landCount(opp));
        AssertJUnit.assertEquals(5, me.getCardsIn(ZoneType.Graveyard).stream().filter(Card::isLand).count());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("II: each player returns two land cards from their graveyard", 2, landCount(me));
        AssertJUnit.assertEquals(2, landCount(opp));
        AssertJUnit.assertTrue(in(saga, ZoneType.Battlefield));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("III: two more", 4, landCount(me));
        AssertJUnit.assertEquals("only one land card left in their graveyard", 3, landCount(opp));
        AssertJUnit.assertTrue("sacrificed after III", in(saga, ZoneType.Graveyard));
    }

    @Test
    public void famishedPaladin() {
        newGame();
        final Card p = creature("Famished Paladin", me);
        AssertJUnit.assertEquals(403, pt(p));
        attack(me, null, p);
        AssertJUnit.assertTrue(current(p).isTapped());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("doesn't untap during my untap step", current(p).isTapped());
        opp.gainLife(3, null, null);
        resolve();
        AssertJUnit.assertTrue("only when I gain life", current(p).isTapped());
        me.gainLife(1, null, null);
        resolve();
        AssertJUnit.assertFalse("whenever I gain life, untap it", current(p).isTapped());

        newGame();
        plains(2);
        final Card p2 = creature("Famished Paladin", me);
        final Card c = creature("Arbor Elf", me);
        p2.setTapped(true);
        cast(hand("Angelic Gift", me), c);
        AssertJUnit.assertFalse("gaining life with a spell untaps it", current(p2).isTapped());
    }

    @Test
    public void feelingOfDread() {
        newGame();
        plains(2);
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Ornithopter", opp);
        final Card c = creature("Arbor Elf", opp);
        final Card fd = hand("Feeling of Dread", me);
        AssertJUnit.assertTrue(fd.hasFlashSupertype());
        cast(fd, a, b);
        AssertJUnit.assertTrue("two target permanents", current(a).isTapped() && current(b).isTapped());
        AssertJUnit.assertFalse(current(c).isTapped());
        AssertJUnit.assertTrue(in(fd, ZoneType.Graveyard));
        AssertJUnit.assertEquals("1W", 2, tappedLands(me));

        // Flashback 1U
        lands("Island", 1, me);
        plains(1);
        cast(me, flashback(fd), targeting(c, creature("Arbor Elf", me)));
        AssertJUnit.assertTrue(current(c).isTapped());
        AssertJUnit.assertTrue("exiled", in(fd, ZoneType.Exile));
        AssertJUnit.assertEquals("1U more", 4, tappedLands(me));

        newGame();
        plains(2);
        final Card fd2 = grave("Feeling of Dread", me);
        AssertJUnit.assertFalse("flashback costs 1U", canPay(flashback(fd2)));
        lands("Island", 1, me);
        AssertJUnit.assertTrue(canPay(flashback(fd2)));
    }

    @Test
    public void felidarSovereign() {
        newGame();
        final Card f = creature("Felidar Sovereign", me);
        AssertJUnit.assertEquals(406, pt(f));
        AssertJUnit.assertTrue(f.hasKeyword(Keyword.VIGILANCE) && f.hasKeyword(Keyword.LIFELINK));
        me.setLife(39, null);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("39 life", game.isGameOver());

        newGame();
        creature("Felidar Sovereign", me);
        me.setLife(40, null);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("only at my upkeep", game.isGameOver());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("40 life: I win", game.isGameOver() && me.getOutcome().hasWon());

        newGame();
        creature("Felidar Sovereign", opp);
        me.setLife(45, null);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("their Sovereign counts their life", game.isGameOver());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("and my upkeep isn't theirs", game.isGameOver());

        newGame();
        creature("Felidar Sovereign", opp);
        opp.setLife(40, null);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("their Sovereign wins for them", game.isGameOver() && opp.getOutcome().hasWon());
    }

    @Test
    public void flourishingFox() {
        newGame();
        final Card fox = creature("Flourishing Fox", me);
        AssertJUnit.assertEquals(101, pt(fox));
        plains(3);
        activate(hand("Flourishing Fox", me), "Cycling");
        AssertJUnit.assertEquals("whenever I cycle a card", 1, p1p1(fox));
        AssertJUnit.assertEquals("cycling 1 draws a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, tappedLands(me));
        activate(hand("Angelic Exaltation", me), "cycling");
        AssertJUnit.assertEquals(2, p1p1(fox));
        lands("Plains", 1, opp);
        activate(hand("Flourishing Fox", opp), "Cycling");
        AssertJUnit.assertEquals("not when they cycle", 2, p1p1(fox));
    }

    @Test
    public void forerunnerOfTheLegion() {
        newGame();
        plains(3);
        final Card vamp = addCardToZone("Famished Paladin", me, ZoneType.Library);
        addCardToZone("Dazzling Angel", me, ZoneType.Library);
        choices(me).confirm = true;
        choices(me).prefer = called("Famished Paladin");
        final Card f = hand("Forerunner of the Legion", me);
        AssertJUnit.assertTrue(f.hasFlashSupertype());
        cast(f);
        AssertJUnit.assertEquals(202, pt(current(f)));
        AssertJUnit.assertEquals("a Vampire card on top of the library", "Famished Paladin", top(me).getName());

        newGame();
        plains(3);
        addCardToZone("Famished Paladin", me, ZoneType.Library);
        choices(me).confirm = false;
        cast(hand("Forerunner of the Legion", me));
        AssertJUnit.assertEquals("you may", "Woolly Thoctar", top(me).getName());

        newGame();
        plains(3);
        addCardToZone("Dazzling Angel", me, ZoneType.Library);
        choices(me).confirm = true;
        // the library is shuffled after the search, so the top card is random: check what the search offers
        final List<String> seen = new java.util.ArrayList<>();
        choices(me).prefer = e -> {
            if (e instanceof Card) {
                seen.add(((Card) e).getName());
            }
            return false;
        };
        cast(hand("Forerunner of the Legion", me));
        AssertJUnit.assertFalse("only a Vampire is offered " + seen, seen.contains("Dazzling Angel"));

        // Whenever another Vampire enters under your control, target creature gets +1/+1 this turn
        newGame();
        final Card fr = enter("Forerunner of the Legion", me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf);
        AssertJUnit.assertEquals(101, pt(current(elf)));
        enter("Famished Paladin", me);
        AssertJUnit.assertEquals("another Vampire entered", 202, pt(current(elf)));
        enter("Arbor Elf", me);
        AssertJUnit.assertEquals("not another type", 202, pt(current(elf)));
        enter("Famished Paladin", opp);
        AssertJUnit.assertEquals("not theirs", 202, pt(current(elf)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn", 101, pt(current(elf)));
    }
}
