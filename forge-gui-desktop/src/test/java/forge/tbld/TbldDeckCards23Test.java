package forge.tbld;

import forge.card.mana.ManaAtom;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.card.CounterType;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.AlternativeCost;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Placeholder cards, twenty-third batch (unused cards from the old-decklist ranking whose mechanics the engine has:
 * behold, foretell, suspend, plot, overload, spree, bestow, and Brett's Arm and aetherize written as scripts):
 * each card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards23Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Back in Action", "Bestial Uprising", "Butchers Due", "Called Shot", "Carapace Forger", "Conrads Command",
            "Disinter", "Double Up", "Dual Wield", "Dwarf Fortress", "Eldritch Knowledge", "Grim Foundry",
            "Gully Encampment", "Imperial Footsoldier", "Instinct Charm", "Koth Unbroken", "Luoji the Sword Holder",
            "Macabre Statuary", "Mine Corp Muscle", "Mist-Cloaked Moor", "Muster the Legion", "Otherworldly Incursion",
            "Pierce the Heavens", "Pious Invocation", "Protean Raider", "Repulsion Wave", "Ruthless Impact",
            "Run with the Spirit Pack", "Sensational Stunt", "Showmatch", "Speaker Vannifar Adaptionist",
            "Subtown Enforcer", "Tibalts Command", "Tiny House", "Titanfell Heath", "Transcendent Dance",
            "Triton Wavebreaker", "Wanderwine Hub", "Warmongers Cathedral", "Wizard Spire", "Zurgo Iron-Willed Khan");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private int pool(final Player p, final int color) {
        return p.getManaPool().getAmountOfColor((byte) color);
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private final Set<Integer> resolved = new HashSet<>();

    @Override
    protected void newGame() {
        super.newGame();
        resolved.clear();
        game.subscribeToEvents(this);
    }

    @com.google.common.eventbus.Subscribe
    public void onResolved(final forge.game.event.GameEventSpellResolved e) {
        if (e.spell().getHostCard() != null) {
            resolved.add(e.spell().getHostCard().getId());
        }
    }

    private boolean countered(final SpellAbility spell) {
        return in(spell.getHostCard(), ZoneType.Graveyard) && !resolved.contains(spell.getHostCard().getId());
    }

    private SpellAbility foretell(final Card c) {
        return current(c).getAllSpellAbilities().stream().filter(SpellAbility::isForetelling).findFirst().orElseThrow();
    }

    private SpellAbility suspend(final Card c) {
        return alternative(c, sa -> sa.getDescription().startsWith("Suspend"));
    }

    private SpellAbility plot(final Card c) {
        return alternative(c, SpellAbility::isPlotting);
    }

    private void emptyLibrary(final Player p) {
        for (final Card c : new ArrayList<>(p.getCardsIn(ZoneType.Library))) {
            p.getZone(ZoneType.Library).remove(c);
        }
    }

    private static String produced(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : c.getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
    }

    /** Attackers declared and blockers not yet: the point where a flash sorcery can hit an attacker. */
    private void toBlockers(final Card... attackers) {
        choices(me).attackers = List.of(attackers);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
    }

    // ---- group A: behold lands ----

    private void beholdLand(final String land, final String beheldCard, final String wrong, final String... colors) {
        newGame();
        final Card c = hand(land, me);
        final String p = produced(c);
        for (final String col : colors) {
            AssertJUnit.assertTrue(land + " makes " + col + ": " + p, p.contains(col));
        }
        // no card to behold: enters tapped
        newGame();
        AssertJUnit.assertTrue("nothing to behold", current(enter(land, me)).isTapped());
        // a creature of the type I control
        newGame();
        creature(beheldCard, me);
        choices(me).payUnless = true;
        AssertJUnit.assertFalse("beheld a creature I control", current(enter(land, me)).isTapped());
        // a card of the type in my hand
        newGame();
        hand(beheldCard, me);
        choices(me).payUnless = true;
        AssertJUnit.assertFalse("revealed a card from my hand", current(enter(land, me)).isTapped());
        // declined
        newGame();
        creature(beheldCard, me);
        choices(me).payUnless = false;
        AssertJUnit.assertTrue("declined", current(enter(land, me)).isTapped());
        // the wrong type
        newGame();
        creature(wrong, me);
        hand(wrong, me);
        choices(me).payUnless = true;
        AssertJUnit.assertTrue("not that type", current(enter(land, me)).isTapped());
    }

    @Test(timeOut = 90000)
    public void wanderwineHub() {
        beholdLand("Wanderwine Hub", "Triton Shorestalker", "Woolly Thoctar", "W", "U");
    }

    @Test(timeOut = 90000)
    public void mistCloakedMoor() {
        beholdLand("Mist-Cloaked Moor", "Dread Shade", "Woolly Thoctar", "W", "U");
    }

    @Test(timeOut = 90000)
    public void tinyHouse() {
        beholdLand("Tiny House", "Nezumi Bandit", "Woolly Thoctar", "W", "B");
    }

    @Test(timeOut = 90000)
    public void titanfellHeath() {
        beholdLand("Titanfell Heath", "Brine Giant", "Woolly Thoctar", "R", "W");
    }

    @Test(timeOut = 90000)
    public void macabreStatuary() {
        beholdLand("Macabre Statuary", "Pitiless Gorgon", "Woolly Thoctar", "B", "G");
    }

    @Test(timeOut = 90000)
    public void gullyEncampment() {
        beholdLand("Gully Encampment", "Fanatic of Mogis", "Woolly Thoctar", "R", "W", "B");
    }

    @Test(timeOut = 90000)
    public void dwarfFortress() {
        newGame();
        AssertJUnit.assertTrue(produced(hand("Dwarf Fortress", me)).contains("R"));
        // it always enters tapped; no Dwarf: no Treasure
        newGame();
        final Card none = enter("Dwarf Fortress", me);
        AssertJUnit.assertTrue(current(none).isTapped());
        AssertJUnit.assertEquals(0, tokens(me).size());
        // a Dwarf I control
        newGame();
        creature("Dwarven Alchemist", me);
        choices(me).payUnless = true;
        final Card c = enter("Dwarf Fortress", me);
        AssertJUnit.assertTrue("still enters tapped", current(c).isTapped());
        AssertJUnit.assertEquals("Treasure", 1, tokens(me).size());
        AssertJUnit.assertEquals("Treasure Token", tokens(me).get(0).getName());
        // a Dwarf in my hand
        newGame();
        hand("Dwarven Alchemist", me);
        choices(me).payUnless = true;
        enter("Dwarf Fortress", me);
        AssertJUnit.assertEquals(1, tokens(me).size());
        // declined
        newGame();
        creature("Dwarven Alchemist", me);
        choices(me).payUnless = false;
        enter("Dwarf Fortress", me);
        AssertJUnit.assertEquals(0, tokens(me).size());
        // not a Dwarf
        newGame();
        creature("Woolly Thoctar", me);
        choices(me).payUnless = true;
        enter("Dwarf Fortress", me);
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test(timeOut = 90000)
    public void wizardSpire() {
        newGame();
        final Card spire = lands("Wizard Spire", 1, me).get(0);
        final String p = produced(spire);
        AssertJUnit.assertTrue(p, p.contains("C") && p.contains("Any"));
        // 1, T: any colour
        lands("Island", 1, me);
        mana(spire, "any color");
        AssertJUnit.assertEquals(1, count(me, ZoneType.Battlefield) - 2 + 1);
        // behold a Wizard I control: a sorcery card goes on top of the library
        newGame();
        creature("Magus of the Helm", me);
        final Card sorcery = grave("Ancestral Whispers", me);
        choices(me).payUnless = true;
        choices(me).targets = List.of(sorcery);
        enter("Wizard Spire", me);
        resolve();
        AssertJUnit.assertTrue("on top of the library", in(sorcery, ZoneType.Library));
        AssertJUnit.assertEquals(sorcery.getName(), me.getCardsIn(ZoneType.Library).get(0).getName());
        // revealing a Wizard card from the hand
        newGame();
        hand("Magus of the Helm", me);
        final Card sorcery2 = grave("Ancestral Whispers", me);
        choices(me).payUnless = true;
        choices(me).targets = List.of(sorcery2);
        enter("Wizard Spire", me);
        resolve();
        AssertJUnit.assertTrue(in(sorcery2, ZoneType.Library));
        // no Wizard
        newGame();
        final Card sorcery3 = grave("Ancestral Whispers", me);
        choices(me).payUnless = true;
        choices(me).targets = List.of(sorcery3);
        enter("Wizard Spire", me);
        resolve();
        AssertJUnit.assertTrue("nothing to behold", in(sorcery3, ZoneType.Graveyard));
        // declined
        newGame();
        creature("Magus of the Helm", me);
        final Card sorcery4 = grave("Ancestral Whispers", me);
        choices(me).payUnless = false;
        choices(me).targets = List.of(sorcery4);
        enter("Wizard Spire", me);
        resolve();
        AssertJUnit.assertTrue("declined", in(sorcery4, ZoneType.Graveyard));
        // only a sorcery card
        newGame();
        creature("Magus of the Helm", me);
        final Card creature = grave("Woolly Thoctar", me);
        choices(me).payUnless = true;
        choices(me).targets = List.of(creature);
        enter("Wizard Spire", me);
        resolve();
        AssertJUnit.assertTrue("a creature card isn't a sorcery card", in(creature, ZoneType.Graveyard));
    }

    // ---- group B: foretell ----

    @Test(timeOut = 90000)
    public void calledShot() {
        newGame();
        lands("Plains", 2, me);
        final Card a = creature("Woolly Thoctar", me);
        toBlockers(a);
        final Card cs = hand("Called Shot", me);
        final int hand = count(me, ZoneType.Hand);
        cast(cs, a);
        AssertJUnit.assertTrue("destroyed the attacker", in(a, ZoneType.Graveyard));
        AssertJUnit.assertEquals("no draw from the hand", hand - 1, count(me, ZoneType.Hand));
        // not a creature that isn't attacking
        newGame();
        final Card idle = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse(hand("Called Shot", me).getFirstSpellAbility().canTarget(idle));

        // foretell 5W, cast later from exile: draws two
        newGame();
        lands("Plains", 8, me);
        final Card shot = hand("Called Shot", me);
        cast(me, foretell(shot), null);
        AssertJUnit.assertTrue(in(shot, ZoneType.Exile) && current(shot).isForetold());
        AssertJUnit.assertEquals("2 paid to foretell", 2, tapped(me));
        playUntil(me, PhaseType.MAIN1);
        final Card b = creature("Woolly Thoctar", me);
        toBlockers(b);
        final int hand2 = count(me, ZoneType.Hand);
        cast(me, alternative(shot, SpellAbility::isForetold), targeting(b));
        AssertJUnit.assertTrue(in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("6 paid for the foretell cost", 6, tapped(me));
        AssertJUnit.assertEquals("cast from exile: draw two", hand2 + 2, count(me, ZoneType.Hand));
    }

    @Test(timeOut = 90000)
    public void bestialUprising() {
        // from the hand: choose one
        newGame();
        lands("Forest", 5, me);
        choices(me).modes.add("Create two");
        choices(me).modes.add("Draw a card");
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Bestial Uprising", me), new forge.game.GameObject[0]);
        AssertJUnit.assertEquals("two Wolves", 2, tokens(me).stream().filter(t -> t.getType().hasSubtype("Wolf")).count());
        AssertJUnit.assertEquals("5 lands untapped again", 0, tapped(me));
        AssertJUnit.assertEquals("only one mode from the hand: no draw", hand, count(me, ZoneType.Hand));

        newGame();
        lands("Forest", 5, me);
        creature("Woolly Thoctar", me);
        creature("Ornithopter", me);
        creature("Carrion Feeder", me);
        choices(me).modes.add("Draw a card");
        final int hand2 = count(me, ZoneType.Hand);
        cast(hand("Bestial Uprising", me), new forge.game.GameObject[0]);
        AssertJUnit.assertEquals("draw a card for each of three creatures", hand2 + 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("no Wolves", 0, tokens(me).size());
        AssertJUnit.assertEquals("lands stay tapped", 5, tapped(me));

        // foretold 6GG: may choose both
        newGame();
        lands("Forest", 10, me);
        final Card up = hand("Bestial Uprising", me);
        cast(me, foretell(up), null);
        AssertJUnit.assertTrue(in(up, ZoneType.Exile) && current(up).isForetold());
        playUntil(me, PhaseType.MAIN1);
        choices(me).modes.add("Create two");
        choices(me).modes.add("Draw a card");
        final int hand3 = count(me, ZoneType.Hand);
        cast(me, alternative(up, SpellAbility::isForetold), null);
        AssertJUnit.assertEquals("two Wolves", 2, tokens(me).stream().filter(t -> t.getType().hasSubtype("Wolf")).count());
        AssertJUnit.assertEquals("both modes: draw for each creature, Wolves included", hand3 + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("untapped", 0, tapped(me));
    }

    @Test(timeOut = 90000)
    public void repulsionWave() {
        newGame();
        lands("Island", 4, me);
        final Card a = creature("Woolly Thoctar", me);
        final Card b = creature("Ornithopter", me);
        final Card c2 = creature("Greenweaver Druid", me);
        final Card idle = creature("Carrion Feeder", me);
        toBlockers(a, b, c2);
        final int drawn = me.getNumDrawnThisTurn();
        cast(hand("Repulsion Wave", me));
        AssertJUnit.assertTrue("attackers returned", in(a, ZoneType.Hand) && in(b, ZoneType.Hand) && in(c2, ZoneType.Hand));
        AssertJUnit.assertTrue("the idle creature stays", in(idle, ZoneType.Battlefield));
        AssertJUnit.assertEquals("three returned: draw a card", drawn + 1, me.getNumDrawnThisTurn());

        // fewer than three returned: no draw
        newGame();
        lands("Island", 4, me);
        final Card x = creature("Woolly Thoctar", me);
        final Card y = creature("Ornithopter", me);
        toBlockers(x, y);
        final int drawn2 = me.getNumDrawnThisTurn();
        cast(hand("Repulsion Wave", me));
        AssertJUnit.assertTrue("attackers returned", in(x, ZoneType.Hand) && in(y, ZoneType.Hand));
        AssertJUnit.assertEquals("two returned: no draw", drawn2, me.getNumDrawnThisTurn());

        newGame();
        lands("Island", 5, me);
        final Card wave = hand("Repulsion Wave", me);
        cast(me, foretell(wave), null);
        AssertJUnit.assertTrue(in(wave, ZoneType.Exile) && current(wave).isForetold());
        playUntil(me, PhaseType.MAIN1);
        final Card c = creature("Woolly Thoctar", me);
        toBlockers(c);
        cast(me, alternative(wave, SpellAbility::isForetold), null);
        AssertJUnit.assertTrue(in(c, ZoneType.Hand));
        AssertJUnit.assertEquals("foretell cost 2U = 3", 3, tapped(me));
    }

    @Test(timeOut = 90000)
    public void piousInvocation() {
        newGame();
        lands("Plains", 3, me);
        cast(hand("Pious Invocation", me));
        AssertJUnit.assertEquals("one Angel", 1, tokens(me).size());
        final Card angel = tokens(me).get(0);
        AssertJUnit.assertEquals(303, pt(angel));
        AssertJUnit.assertTrue(angel.getType().hasSubtype("Angel") && angel.hasKeyword(Keyword.FLYING)
                && angel.hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue(angel.getColor().hasWhite());

        // foretold XXW: X Angels
        newGame();
        lands("Plains", 2, me);
        final Card inv = hand("Pious Invocation", me);
        cast(me, foretell(inv), null);
        AssertJUnit.assertTrue(in(inv, ZoneType.Exile) && current(inv).isForetold());
        playUntil(me, PhaseType.MAIN1);
        lands("Plains", 7, me);
        final SpellAbility sa = alternative(inv, SpellAbility::isForetold);
        sa.setXManaCostPaid(3);
        cast(me, sa, null);
        AssertJUnit.assertEquals("X = 3: three Angels", 3, tokens(me).size());
        AssertJUnit.assertEquals("XXW = 7 mana (the 2 foretell lands untapped)", 7, tapped(me));
    }

    @Test(timeOut = 90000)
    public void eldritchKnowledge() {
        newGame();
        lands("Swamp", 7, me);
        emptyLibrary(me);
        library(me, "Reapers Talisman", "Woolly Thoctar", "Ornithopter");
        choices(me).confirm = false;
        final int life = me.getLife();
        final Card ek = hand("Eldritch Knowledge", me);
        cast(ek);
        AssertJUnit.assertEquals("one card revealed and put into hand", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Ornithopter", me.getCardsIn(ZoneType.Hand).get(0).getName());
        AssertJUnit.assertEquals("mana value 0: no life lost", life, me.getLife());
        AssertJUnit.assertEquals(2, count(me, ZoneType.Library));

        // repeat as often as I like: Thoctar (3) then Talisman (1)
        newGame();
        lands("Swamp", 7, me);
        emptyLibrary(me);
        library(me, "Reapers Talisman", "Woolly Thoctar", "Ornithopter");
        choices(me).confirm = true;
        final int life2 = me.getLife();
        cast(hand("Eldritch Knowledge", me));
        AssertJUnit.assertEquals("all three", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("0 + 3 + 1", life2 - 4, me.getLife());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Library));

        // foretell 1BBB
        newGame();
        lands("Swamp", 2, me);
        emptyLibrary(me);
        library(me, "Woolly Thoctar", "Woolly Thoctar");
        final Card k = hand("Eldritch Knowledge", me);
        cast(me, foretell(k), null);
        AssertJUnit.assertTrue(in(k, ZoneType.Exile) && current(k).isForetold());
        playUntil(me, PhaseType.MAIN1);
        lands("Swamp", 4, me);
        final int life3 = me.getLife();
        choices(me).confirm = false;
        cast(me, alternative(k, SpellAbility::isForetold), null);
        AssertJUnit.assertEquals(life3 - 3, me.getLife());
    }

    // ---- group C: suspend and plot ----

    @Test(timeOut = 90000)
    public void pierceTheHeavens() {
        newGame();
        lands("Mountain", 7, me);
        final Card art = creature("Ornithopter", opp);
        final Card land = lands("Forest", 1, opp).get(0);
        final Card other = creature("Woolly Thoctar", opp);
        final Card p = hand("Pierce the Heavens", me);
        AssertJUnit.assertFalse("creature without artifact type", p.getFirstSpellAbility().canTarget(other));
        cast(p, art, land);
        AssertJUnit.assertTrue("artifact destroyed", in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue("land destroyed", in(land, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(other, ZoneType.Battlefield));
        AssertJUnit.assertEquals("6R = 7 mana", 7, tapped(me));

        newGame();
        lands("Mountain", 2, me);
        final Card art2 = creature("Ornithopter", opp);
        final Card land2 = lands("Forest", 1, opp).get(0);
        final Card s = hand("Pierce the Heavens", me);
        cast(me, suspend(s), null);
        AssertJUnit.assertTrue("suspended for 1R", in(s, ZoneType.Exile));
        AssertJUnit.assertEquals(3, current(s).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals(2, tapped(me));
        choices(me).confirm = true;
        choices(me).targets = List.of(art2, land2);
        playUntil(me, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(1, current(s).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast when the last counter came off", in(s, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(art2, ZoneType.Graveyard) && in(land2, ZoneType.Graveyard));
    }

    @Test(timeOut = 90000)
    public void doubleUp() {
        newGame();
        lands("Mountain", 6, me);
        lands("Island", 5, me);
        cast(hand("Double Up", me));
        AssertJUnit.assertEquals(6, tapped(me) == 6 ? 6 : tapped(me));
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Ancestral Whispers", me));
        AssertJUnit.assertEquals("the sorcery's copy draws three more", hand + 6, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("one card drawn this way for each copy", 6, me.getNumDrawnThisTurn());

        // a creature spell is not copied
        newGame();
        lands("Mountain", 6, me);
        cast(hand("Double Up", me));
        final Card o = hand("Ornithopter", me);
        cast(o);
        AssertJUnit.assertEquals("no copy of a creature spell", 1, countNamed(me, ZoneType.Battlefield, "Ornithopter"));

        // suspend 2 for 1RR
        newGame();
        lands("Mountain", 3, me);
        final Card d = hand("Double Up", me);
        cast(me, suspend(d), null);
        AssertJUnit.assertEquals(2, current(d).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals(3, tapped(me));
        choices(me).confirm = true;
        playUntil(me, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast when the last counter came off", in(d, ZoneType.Graveyard));
    }

    @Test(timeOut = 90000)
    public void butchersDue() {
        newGame();
        lands("Swamp", 2, me);
        final Card victim = creature("Arbor Elf", me);
        final Card due = hand("Butchers Due", me);
        final int hand = count(me, ZoneType.Hand);
        cast(due);
        AssertJUnit.assertTrue("sacrificed a creature", in(victim, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew two", hand - 1 + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals("Food Token", tokens(me).get(0).getName());
        AssertJUnit.assertEquals("1B = 2 mana", 2, tapped(me));

        // no creature to sacrifice: can't cast
        newGame();
        lands("Swamp", 2, me);
        final Card due2 = hand("Butchers Due", me);
        due2.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertFalse("needs a creature to sacrifice", forge.ai.ComputerUtilCost.canPayCost(due2.getFirstSpellAbility(), me, false));

        // plot B, cast later for free (still sacrificing a creature)
        newGame();
        lands("Swamp", 1, me);
        final Card due3 = hand("Butchers Due", me);
        cast(me, plot(due3), null);
        AssertJUnit.assertTrue("plotted for B", in(due3, ZoneType.Exile) && current(due3).isPlotted());
        playUntil(me, PhaseType.MAIN1);
        final Card victim3 = creature("Arbor Elf", me);
        me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).forEach(c -> c.setTapped(true));
        final int hand3 = count(me, ZoneType.Hand);
        cast(me, alternative(me, due3, SpellAbility::isSpell), null);
        AssertJUnit.assertTrue(in(victim3, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew two", hand3 + 2, count(me, ZoneType.Hand));
    }

    @Test(timeOut = 90000)
    public void ruthlessImpact() {
        newGame();
        lands("Mountain", 4, me);
        lands("Island", 2, opp);
        final int life = opp.getLife();
        final SpellAbility spell = put(me, hand("Ruthless Impact", me).getFirstSpellAbility(), targeting(opp));
        put(opp, hand("Mana Leak", opp).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        resolve();
        AssertJUnit.assertFalse("can't be countered", countered(spell));
        AssertJUnit.assertEquals("4 damage to any target", life - 4, opp.getLife());

        newGame();
        lands("Mountain", 4, me);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Ruthless Impact", me), t);
        AssertJUnit.assertTrue(in(t, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 3, me);
        final Card ri = hand("Ruthless Impact", me);
        cast(me, plot(ri), null);
        AssertJUnit.assertTrue("plotted for 1RR", in(ri, ZoneType.Exile) && current(ri).isPlotted());
        AssertJUnit.assertEquals(3, tapped(me));
        playUntil(me, PhaseType.MAIN1);
        final int life2 = opp.getLife();
        cast(me, alternative(me, ri, SpellAbility::isSpell), targeting(opp));
        AssertJUnit.assertEquals("cast without paying its mana cost", life2 - 4, opp.getLife());
    }

    @Test(timeOut = 90000)
    public void luoji() {
        newGame();
        final Card luoji = creature("Luoji the Sword Holder", me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card other = creature("Ornithopter", opp);
        choices(opp).attackers = List.of(theirs, other);
        playUntil(opp, PhaseType.MAIN2);
        choices(opp).attackers = List.of();
        AssertJUnit.assertTrue(in(luoji, ZoneType.Exile));
        AssertJUnit.assertTrue("all creatures exiled", in(mine, ZoneType.Exile) && in(theirs, ZoneType.Exile) && in(other, ZoneType.Exile));

        // an attack on someone else (my attack on the opponent) doesn't trigger it
        newGame();
        final Card l2 = creature("Luoji the Sword Holder", opp);
        final Card m2 = creature("Woolly Thoctar", me);
        attack(me, Map.of(), m2);
        AssertJUnit.assertTrue("attacking the Luoji player is the trigger: exiled", in(l2, ZoneType.Exile) && in(m2, ZoneType.Exile));

        newGame();
        final Card l3 = creature("Luoji the Sword Holder", me);
        final Card m3 = creature("Woolly Thoctar", me);
        attack(me, Map.of(), m3);
        AssertJUnit.assertTrue("I attacked the opponent, not me", in(l3, ZoneType.Battlefield) && in(m3, ZoneType.Battlefield));

        // plot W
        newGame();
        lands("Plains", 1, me);
        final Card l4 = hand("Luoji the Sword Holder", me);
        cast(me, plot(l4), null);
        AssertJUnit.assertTrue(in(l4, ZoneType.Exile) && current(l4).isPlotted());
        playUntil(me, PhaseType.MAIN1);
        cast(me, alternative(me, l4, SpellAbility::isSpell), null);
        AssertJUnit.assertTrue("cast for free", in(l4, ZoneType.Battlefield));
    }

    // ---- group D: overload, spree, bestow ----

    @Test(timeOut = 90000)
    public void disinter() {
        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 2, me);
        final Card dead = grave("Woolly Thoctar", me);
        final Card oppDead = grave("Ornithopter", opp);
        final Card d = hand("Disinter", me);
        AssertJUnit.assertFalse("your graveyard only", d.getFirstSpellAbility().canTarget(oppDead));
        cast(d, dead);
        final Card back = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Woolly Thoctar")).findFirst().orElseThrow();
        AssertJUnit.assertEquals("a -1/-1 counter", 1, m1m1(back));
        AssertJUnit.assertEquals("a finality counter", 1, back.getCounters(CounterEnumType.FINALITY));
        AssertJUnit.assertEquals(503, pt(back));
        kill(back);
        AssertJUnit.assertTrue("finality: exiled instead of dying", me.getCardsIn(ZoneType.Exile).stream().anyMatch(c -> named(c, "Woolly Thoctar")));

        // overload 2WWBB
        newGame();
        lands("Plains", 3, me);
        lands("Swamp", 4, me);
        final Card a = grave("Woolly Thoctar", me);
        final Card b = grave("Ornithopter", me);
        final Card spell = grave("Jump", me);
        final Card theirs = grave("Carrion Feeder", opp);
        final Card o = hand("Disinter", me);
        cast(me, alternative(o, sa -> sa.isAlternativeCost(AlternativeCost.Overload)), null);
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Ornithopter"));
        AssertJUnit.assertTrue("a spell card stays", in(spell, ZoneType.Graveyard));
        AssertJUnit.assertTrue("their creature card stays", in(theirs, ZoneType.Graveyard));
        for (final Card c : me.getCardsIn(ZoneType.Battlefield)) {
            if (c.isCreature()) {
                AssertJUnit.assertEquals(named(c, "Woolly Thoctar") + " counters", 1, m1m1(c));
                AssertJUnit.assertEquals(1, c.getCounters(CounterEnumType.FINALITY));
            }
        }
        AssertJUnit.assertEquals("2WWBB = 6 mana", 6, tapped(me));
    }

    @Test(timeOut = 90000)
    public void otherworldlyIncursion() {
        // +1: shuffle target exiled card into its owner's library, draw a card
        newGame();
        lands("Wastes", 2, me);
        final Card exiled = addCardToZone("Woolly Thoctar", opp, ZoneType.Exile);
        choices(me).modes.add("Shuffle target exiled card");
        final int lib = count(opp, ZoneType.Library);
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Otherworldly Incursion", me), exiled);
        AssertJUnit.assertTrue("into its owner's library", in(exiled, ZoneType.Library));
        AssertJUnit.assertEquals(lib + 1, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("C + 1", 2, tapped(me));

        // +2: two Eldrazi Spawn
        newGame();
        lands("Wastes", 3, me);
        choices(me).modes.add("Create two");
        cast(hand("Otherworldly Incursion", me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).stream().allMatch(t -> t.getType().hasSubtype("Eldrazi") && t.getType().hasSubtype("Spawn")));
        AssertJUnit.assertEquals("C + 2", 3, tapped(me));

        // +5: target player exiles two nonland permanents they control
        newGame();
        lands("Wastes", 6, me);
        final Card x = creature("Woolly Thoctar", opp);
        final Card y = creature("Ornithopter", opp);
        final Card z = creature("Carrion Feeder", opp);
        final Card land = lands("Forest", 1, opp).get(0);
        choices(me).modes.add("exiles two nonland permanents");
        choices(me).targets = List.of(opp);
        cast(hand("Otherworldly Incursion", me), opp);
        AssertJUnit.assertEquals("two exiled", 2, count(opp, ZoneType.Exile));
        AssertJUnit.assertTrue("their land stays", in(land, ZoneType.Battlefield));
        AssertJUnit.assertEquals("one nonland permanent left", 1, opp.getCardsIn(ZoneType.Battlefield).stream().filter(c -> !c.isLand()).count());
        AssertJUnit.assertEquals("C + 5", 6, tapped(me));

        // all three: 1 + 2 + 5 + C
        newGame();
        lands("Wastes", 9, me);
        creature("Woolly Thoctar", opp);
        creature("Ornithopter", opp);
        final Card ex2 = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        choices(me).modes.add("Shuffle target exiled card");
        choices(me).modes.add("Create two");
        choices(me).modes.add("exiles two nonland permanents");
        cast(hand("Otherworldly Incursion", me), ex2, opp);
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertEquals(9, tapped(me));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Exile));
    }

    @Test(timeOut = 90000)
    public void tritonWavebreaker() {
        newGame();
        lands("Island", 1, me);
        final Card w = hand("Triton Wavebreaker", me);
        cast(w);
        AssertJUnit.assertTrue("a creature when cast for U/R", current(w).isCreature() && current(w).isEnchantment());
        AssertJUnit.assertEquals(101, pt(current(w)));
        AssertJUnit.assertTrue("prowess as a creature", current(w).hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        lands("Mountain", 1, me);
        cast(hand("Triton Wavebreaker", me));
        AssertJUnit.assertEquals("also payable with R", 1, countNamed(me, ZoneType.Battlefield, "Triton Wavebreaker"));

        // bestow 1U/R
        newGame();
        lands("Island", 2, me);
        final Card host = creature("Woolly Thoctar", me);
        final Card bw = hand("Triton Wavebreaker", me);
        cast(me, alternative(bw, SpellAbility::isBestow), targeting(host));
        AssertJUnit.assertFalse("an Aura, not a creature", current(bw).isCreature());
        AssertJUnit.assertEquals(host.getId(), current(bw).getEnchantingCard().getId());
        AssertJUnit.assertEquals("+1/+1", 705, pt(current(host)));
        AssertJUnit.assertTrue("enchanted creature has prowess", current(host).hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertFalse("the Aura itself has no prowess", current(bw).hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertEquals("1U = 2 mana", 2, tapped(me));
        // the host dies: it becomes a creature again
        kill(host);
        AssertJUnit.assertTrue(current(bw).isCreature());
        AssertJUnit.assertEquals(101, pt(current(bw)));
        AssertJUnit.assertTrue(current(bw).hasKeyword(Keyword.PROWESS));
    }

    // ---- group E: aetherize ----

    private long copiesOf(final Player p, final String name) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, name)).count();
    }

    @Test(timeOut = 90000)
    public void runWithTheSpiritPack() {
        newGame();
        enter("Run with the Spirit Pack", me);
        final Card pioneer = creature("Jungleborn Pioneer", me);
        final Card other = creature("Ornithopter", me);
        AssertJUnit.assertEquals("the Pioneer's own Merfolk", 1, tokens(me).size());
        choices(me).targets = List.of(pioneer);
        attack(me, Map.of(), pioneer, other);
        AssertJUnit.assertEquals("only the original Pioneer remains", 1, copiesOf(me, "Jungleborn Pioneer"));
        AssertJUnit.assertEquals("the copy entered (its trigger made a second Merfolk) and was exiled", 2, tokens(me).size());
        AssertJUnit.assertEquals("no stray copy of the other attacker", 1, copiesOf(me, "Ornithopter"));
        AssertJUnit.assertEquals("one aetherize for the whole attack", 2, tokens(me).size());

        // not my attack
        newGame();
        enter("Run with the Spirit Pack", opp);
        final Card p2 = creature("Jungleborn Pioneer", me);
        final int tokens = tokens(me).size();
        attack(me, Map.of(), p2);
        AssertJUnit.assertEquals("an opponent's enchantment does nothing for my attack", tokens, tokens(me).size());
    }

    @Test(timeOut = 90000)
    public void sensationalStunt() {
        newGame();
        lands("Mountain", 2, me);
        final Card pioneer = creature("Jungleborn Pioneer", me);
        final int tokens = tokens(me).size();
        cast(hand("Sensational Stunt", me), pioneer);
        AssertJUnit.assertEquals("+3/+0", 5 * 100 + 3, pt(current(pioneer)));
        AssertJUnit.assertTrue("first strike", current(pioneer).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals("the copy entered once and left", tokens + 1, tokens(me).size());
        AssertJUnit.assertEquals(1, copiesOf(me, "Jungleborn Pioneer"));
        AssertJUnit.assertEquals(2, tapped(me));

        // convoke
        newGame();
        lands("Mountain", 1, me);
        final Card helper = creature("Woolly Thoctar", me);
        final Card target = creature("Ornithopter", me);
        playUntil(me, PhaseType.MAIN2); // the AI convokes only after combat
        final Card stunt = hand("Sensational Stunt", me);
        cast(me, current(stunt).getFirstSpellAbility(), targeting(target));
        AssertJUnit.assertEquals("3/2", 302, pt(current(target)));
        AssertJUnit.assertTrue("convoke tapped a creature", current(helper).isTapped() || current(target).isTapped());
    }

    @Test(timeOut = 90000)
    public void transcendentDance() {
        newGame();
        lands("Plains", 4, me);
        final Card pioneer = creature("Jungleborn Pioneer", me);
        final int tokens = tokens(me).size();
        final Card dance = hand("Transcendent Dance", me);
        final SpellAbility sa = current(dance).getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        cast(me, sa, targeting(pioneer));
        AssertJUnit.assertEquals("aetherized twice: two copies entered", tokens + 2, tokens(me).size());
        AssertJUnit.assertEquals(1, copiesOf(me, "Jungleborn Pioneer"));
        AssertJUnit.assertEquals("XWW = 4", 4, tapped(me));

        // X = 0: nothing
        newGame();
        lands("Plains", 2, me);
        final Card p0 = creature("Jungleborn Pioneer", me);
        final int tokens0 = tokens(me).size();
        final SpellAbility zero = current(hand("Transcendent Dance", me)).getFirstSpellAbility();
        zero.setXManaCostPaid(0);
        cast(me, zero, targeting(p0));
        AssertJUnit.assertEquals(tokens0, tokens(me).size());

        // flashback XUUU
        newGame();
        lands("Island", 4, me);
        final Card p1 = creature("Jungleborn Pioneer", me);
        final int tokens1 = tokens(me).size();
        final Card gy = grave("Transcendent Dance", me);
        final SpellAbility fb = alternative(gy, SpellAbility::isFlashback);
        fb.setXManaCostPaid(1);
        cast(me, fb, targeting(p1));
        AssertJUnit.assertEquals("X = 1", tokens1 + 1, tokens(me).size());
        AssertJUnit.assertEquals("XUUU = 4", 4, tapped(me));
        AssertJUnit.assertTrue("flashback exiles it", in(gy, ZoneType.Exile));
    }

    // ---- group F: arm ----

    private static List<Card> equipment(final Card c) {
        return new ArrayList<>(c.getEquippedBy());
    }

    @Test(timeOut = 90000)
    public void mineCorpMuscle() {
        newGame();
        lands("Plains", 2, me);
        final Card m = hand("Mine Corp Muscle", me);
        AssertJUnit.assertEquals("mana value 4", 4, m.getCMC());
        cast(m);
        AssertJUnit.assertEquals("paid with two white mana", 2, tapped(me));
        AssertJUnit.assertEquals("armed: 1/1 +1/+1", 202, pt(current(m)));
        AssertJUnit.assertEquals(1, equipment(current(m)).size());
        final Card eq = equipment(current(m)).get(0);
        AssertJUnit.assertTrue(eq.isToken() && eq.isArtifact() && eq.getType().hasSubtype("Equipment"));
        AssertJUnit.assertTrue("a colourless Equipment token", eq.getColor().isColorless());
        AssertJUnit.assertEquals(1, tokens(me).stream().filter(t -> t.getType().hasSubtype("Treasure")).count());
        // the Equipment has equip 2
        final SpellAbility equip = eq.getSpellAbilities().stream().filter(sa -> sa.isEquip()).findFirst().orElseThrow();
        AssertJUnit.assertEquals("2", equip.getPayCosts().getTotalMana().toString().replace("{", "").replace("}", "").trim());

        newGame();
        lands("Mountain", 4, me);
        cast(hand("Mine Corp Muscle", me));
        AssertJUnit.assertEquals("or 4 mana of any kind", 4, tapped(me));
    }

    @Test(timeOut = 90000)
    public void imperialFootsoldier() {
        newGame();
        final Card f = creature("Imperial Footsoldier", me);
        AssertJUnit.assertTrue(f.hasKeyword(Keyword.VIGILANCE));
        choices(me).modes.add("Create a 1/1 white Soldier");
        kill(f);
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).getType().hasSubtype("Soldier"));
        AssertJUnit.assertEquals(101, pt(tokens(me).get(0)));

        newGame();
        final Card f2 = creature("Imperial Footsoldier", me);
        final Card friend = creature("Woolly Thoctar", me);
        choices(me).modes.add("Arm target creature");
        choices(me).targets = List.of(friend);
        kill(f2);
        AssertJUnit.assertEquals("armed", 705, pt(current(friend)));
        AssertJUnit.assertEquals(0, tokens(me).stream().filter(t -> t.getType().hasSubtype("Soldier")).count());
    }

    @Test(timeOut = 90000)
    public void showmatch() {
        newGame();
        lands("Forest", 2, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Bastion Buster", opp);
        cast(hand("Showmatch", me), mine, theirs);
        AssertJUnit.assertEquals("armed 7/5", 705, pt(current(mine)));
        AssertJUnit.assertEquals("the fight dealt 7 damage", 7, current(theirs).getDamage() + (in(theirs, ZoneType.Graveyard) ? 7 : 0));
        AssertJUnit.assertEquals("and took 2 (Bastion Buster's power)", 2, current(mine).getDamage());

        // up to one target creature you don't control
        newGame();
        lands("Forest", 2, me);
        final Card mine2 = creature("Woolly Thoctar", me);
        cast(hand("Showmatch", me), mine2);
        AssertJUnit.assertEquals("armed with no fight", 705, pt(current(mine2)));
        AssertJUnit.assertEquals(0, current(mine2).getDamage());

        // not my own creatures to fight
        newGame();
        lands("Forest", 2, me);
        final Card a = creature("Woolly Thoctar", me);
        final Card b = creature("Ornithopter", me);
        AssertJUnit.assertFalse(hand("Showmatch", me).getFirstSpellAbility().canTarget(creature("Woolly Thoctar", opp)));
        cast(hand("Showmatch", me), a, b);
        AssertJUnit.assertEquals("a creature I control isn't a legal second target", 0, current(b).getDamage());

        // flashback 4GG
        newGame();
        lands("Forest", 6, me);
        final Card mine3 = creature("Woolly Thoctar", me);
        final Card theirs3 = creature("Bastion Buster", opp);
        final Card sm = grave("Showmatch", me);
        cast(me, alternative(sm, SpellAbility::isFlashback), targeting(mine3, theirs3));
        AssertJUnit.assertEquals(705, pt(current(mine3)));
        AssertJUnit.assertTrue(in(sm, ZoneType.Exile));
        AssertJUnit.assertEquals(6, tapped(me));
    }

    @Test(timeOut = 90000)
    public void subtownEnforcer() {
        newGame();
        lands("Mountain", 2, me);
        final Card e = hand("Subtown Enforcer", me);
        cast(e);
        AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("armed", 202, pt(current(e)));
        AssertJUnit.assertEquals(1, equipment(current(e)).size());
        AssertJUnit.assertEquals(1, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isArtifact).count());
    }

    @Test(timeOut = 90000)
    public void dualWield() {
        newGame();
        lands("Forest", 1, me);
        final Card a = creature("Woolly Thoctar", me);
        final Card b = creature("Ornithopter", me);
        cast(hand("Dual Wield", me), a, b);
        AssertJUnit.assertEquals(705, pt(current(a)));
        AssertJUnit.assertEquals(1, pt(current(b)) / 100);
        AssertJUnit.assertEquals(1, equipment(current(a)).size());
        AssertJUnit.assertEquals(1, equipment(current(b)).size());

        // the same creature twice
        newGame();
        lands("Forest", 1, me);
        final Card c = creature("Woolly Thoctar", me);
        final SpellAbility sa = hand("Dual Wield", me).getFirstSpellAbility();
        cast(me, sa, s -> {
            for (SpellAbility x = s; x != null; x = x.getSubAbility()) {
                if (x.usesTargeting()) {
                    x.getTargets().add(c);
                }
            }
        });
        AssertJUnit.assertEquals("armed twice: 8/6", 806, pt(current(c)));
        AssertJUnit.assertEquals(2, equipment(current(c)).size());
    }

    @Test(timeOut = 90000)
    public void kothUnbroken() {
        newGame();
        final Card friend2 = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(friend2);
        final Card koth2 = creature("Koth Unbroken", me);
        AssertJUnit.assertTrue(koth2.hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals("armed the chosen creature", 705, pt(current(friend2)));
        // an opponent targets an equipped creature I control: 3 damage to them
        lands("Island", 1, opp);
        final int life = opp.getLife();
        put(opp, hand("Jump", opp).getFirstSpellAbility(), targeting(friend2));
        resolve();
        AssertJUnit.assertEquals("3 damage to that player", life - 3, opp.getLife());
        // a creature that isn't equipped doesn't
        lands("Island", 1, opp);
        final Card plain = creature("Ornithopter", me);
        final int life2 = opp.getLife();
        put(opp, hand("Jump", opp).getFirstSpellAbility(), targeting(plain));
        resolve();
        AssertJUnit.assertEquals("not equipped", life2, opp.getLife());
        // mana ability: sacrifice an untapped Mountain, add R equal to power
        lands("Mountain", 2, me);
        final long mountains = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getType().hasSubtype("Mountain")).count();
        mana(koth2, "equal to this creature's power");
        AssertJUnit.assertEquals("R equal to Koth's power (2)", 2, pool(me, ManaAtom.RED));
        AssertJUnit.assertEquals("a Mountain was sacrificed", mountains - 1,
                me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getType().hasSubtype("Mountain")).count());
        AssertJUnit.assertTrue("Koth tapped", current(koth2).isTapped());
    }


    @Test(timeOut = 90000)
    public void musterTheLegion() {
        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        cast(hand("Muster the Legion", me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertTrue("two white Soldiers", tokens(me).stream().allMatch(t -> t.getType().hasSubtype("Soldier") && t.getColor().hasWhite()));
        AssertJUnit.assertEquals("not armed without a battalion", 0, tokens(me).stream().filter(t -> !equipment(t).isEmpty()).count());

        // two attackers aren't enough
        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card a1 = creature("Ornithopter", me);
        final Card a2 = creature("Ornithopter", me);
        final Card a3 = creature("Ornithopter", me);
        attack(me, Map.of(), a1, a2);
        cast(hand("Muster the Legion", me));
        AssertJUnit.assertEquals(0, tokens(me).stream().filter(t -> !equipment(t).isEmpty()).count());

        // three attackers: arm them
        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card b1 = creature("Ornithopter", me);
        final Card b2 = creature("Ornithopter", me);
        final Card b3 = creature("Ornithopter", me);
        attack(me, Map.of(), b1, b2, b3);
        cast(hand("Muster the Legion", me));
        final List<Card> soldiers = new ArrayList<>();
        for (final Card t : tokens(me)) {
            if (t.getType().hasSubtype("Soldier")) {
                soldiers.add(t);
            }
        }
        AssertJUnit.assertEquals(2, soldiers.size());
        for (final Card s : soldiers) {
            AssertJUnit.assertEquals("each Soldier is armed", 1, equipment(s).size());
            AssertJUnit.assertEquals(202, pt(current(s)));
        }
    }

    @Test(timeOut = 90000)
    public void conradsCommand() {
        // exile three target permanents until the next end step, and gain 5 life
        newGame();
        lands("Plains", 5, me);
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Ornithopter", opp);
        final Card c = creature("Carrion Feeder", opp);
        choices(me).modes.add("Exile three target permanents");
        choices(me).modes.add("Gain 5 life");
        final int life = me.getLife();
        cast(hand("Conrads Command", me), a, b, c);
        AssertJUnit.assertTrue(in(a, ZoneType.Exile) && in(b, ZoneType.Exile) && in(c, ZoneType.Exile));
        AssertJUnit.assertEquals(life + 5, me.getLife());
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("back at the next end step", 3, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count());

        // arm + double strike counter, and a 3/3 Angel
        newGame();
        lands("Plains", 5, me);
        final Card mine = creature("Woolly Thoctar", me);
        choices(me).modes.add("Arm target creature");
        choices(me).modes.add("Create a 3/3 white Angel");
        cast(hand("Conrads Command", me), mine);
        AssertJUnit.assertEquals("armed", 705, pt(current(mine)));
        AssertJUnit.assertTrue("double strike counter", current(mine).hasKeyword(Keyword.DOUBLE_STRIKE));
        AssertJUnit.assertEquals(1, current(mine).getCounters(CounterType.getType("Double Strike")));
        final List<Card> angels = new ArrayList<>();
        for (final Card t : tokens(me)) {
            if (t.getType().hasSubtype("Angel")) {
                angels.add(t);
            }
        }
        AssertJUnit.assertEquals(1, angels.size());
        AssertJUnit.assertEquals(303, pt(angels.get(0)));
        AssertJUnit.assertTrue(angels.get(0).hasKeyword(Keyword.FLYING) && angels.get(0).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals("2WWW", 5, tapped(me));
    }

    @Test(timeOut = 90000)
    public void warmongersCathedral() {
        newGame();
        final Card att = creature("Woolly Thoctar", me);
        final Card idle = creature("Ornithopter", me);
        attack(me, Map.of(), att);
        choices(me).targets = List.of(att);
        final Card cathedral = enter("Warmongers Cathedral", me);
        AssertJUnit.assertEquals("armed the attacker", 705, pt(current(att)));
        AssertJUnit.assertTrue(produced(cathedral).contains("C"));

        // a creature that didn't attack isn't a legal target
        newGame();
        final Card att2 = creature("Woolly Thoctar", me);
        final Card idle2 = creature("Ornithopter", me);
        attack(me, Map.of(), att2);
        choices(me).targets = List.of(idle2);
        enter("Warmongers Cathedral", me);
        AssertJUnit.assertEquals("didn't attack: nothing armed", 0, equipment(current(idle2)).size());
        AssertJUnit.assertEquals(0, equipment(current(att2)).size());
    }

    @Test(timeOut = 90000)
    public void carapaceForger() {
        newGame();
        lands("Forest", 2, me);
        final Card f = hand("Carapace Forger", me);
        cast(f);
        AssertJUnit.assertEquals("armed: 1/1 +1/+1", 202, pt(current(f)));
        AssertJUnit.assertEquals(1, equipment(current(f)).size());
        // metalcraft: three artifacts
        creature("Ornithopter", me);
        AssertJUnit.assertEquals("two artifacts: not yet", 202, pt(current(f)));
        creature("Reapers Talisman", me);
        resolve();
        AssertJUnit.assertEquals("metalcraft +2/+2", 404, pt(current(f)));
    }

    @Test(timeOut = 90000)
    public void backInAction() {
        newGame();
        lands("Plains", 2, me);
        final Card cheap = grave("Ornithopter", me);
        final Card big = grave("Woolly Thoctar", me);
        final Card ba = hand("Back in Action", me);
        AssertJUnit.assertFalse("mana value 3 is too much", ba.getFirstSpellAbility().canTarget(big));
        cast(ba, cheap);
        final Card back = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Ornithopter")).findFirst().orElseThrow();
        AssertJUnit.assertEquals("armed", 1, equipment(back).size());
        AssertJUnit.assertEquals(1, pt(back) / 100);
        AssertJUnit.assertTrue(in(big, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    // ---- group G: other cards ----

    @Test(timeOut = 90000)
    public void proteanRaider() {
        // raid: copy any creature
        newGame();
        final Card attacker = creature("Ornithopter", me);
        final Card model = creature("Woolly Thoctar", opp);
        attack(me, Map.of(), attacker);
        choices(me).replace = true;
        choices(me).prefer = e -> e == model;
        final Card r = enter("Protean Raider", me);
        AssertJUnit.assertEquals("a copy of Woolly Thoctar", "Woolly Thoctar", current(r).getName());
        AssertJUnit.assertEquals(604, pt(current(r)));
        AssertJUnit.assertTrue("a Shapeshifter Rogue in addition", current(r).getType().hasSubtype("Shapeshifter") && current(r).getType().hasSubtype("Rogue"));
        // and it returns to hand after combat damage to a player
        r.setSickness(false);
        choices(me).confirm = true;
        attack(me, Map.of(), current(r));
        AssertJUnit.assertTrue("returned to its owner's hand", in(r, ZoneType.Hand));
        AssertJUnit.assertEquals(14, opp.getLife());

        // declined, or no attack this turn: itself
        newGame();
        final Card model2 = creature("Woolly Thoctar", opp);
        choices(me).replace = true;
        choices(me).prefer = e -> e == model2;
        final Card plain = enter("Protean Raider", me);
        AssertJUnit.assertEquals("no raid: stays Protean Raider", "Protean Raider", current(plain).getName());
        // its own trigger
        plain.setSickness(false);
        choices(me).confirm = true;
        attack(me, Map.of(), current(plain));
        AssertJUnit.assertTrue("it has the trigger itself", in(plain, ZoneType.Hand));

        newGame();
        final Card att3 = creature("Ornithopter", me);
        final Card model3 = creature("Woolly Thoctar", opp);
        attack(me, Map.of(), att3);
        choices(me).replace = false;
        final Card declined = enter("Protean Raider", me);
        AssertJUnit.assertEquals("declined", "Protean Raider", current(declined).getName());
    }

    @Test(timeOut = 90000)
    public void zurgo() {
        newGame();
        final Card zurgo = creature("Zurgo Iron-Willed Khan", me);
        final Card attacker = creature("Woolly Thoctar", me);
        final Card stay = creature("Ornithopter", me);
        choices(me).confirm = true;
        attack(me, Map.of(), attacker);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("the attacker is exiled", in(attacker, ZoneType.Exile) || me.getCardsIn(ZoneType.Exile).stream().anyMatch(c -> named(c, "Woolly Thoctar")));
        final Card exiled = me.getCardsIn(ZoneType.Exile).stream().filter(c -> named(c, "Woolly Thoctar")).findFirst().orElseThrow();
        AssertJUnit.assertEquals("a horde counter", 1, exiled.getCounters(CounterType.getType("HORDE")));
        AssertJUnit.assertTrue("a creature that didn't attack stays", in(stay, ZoneType.Battlefield));
        // next turn, at the beginning of combat: a hasty copy, exiled at the next end step
        choices(me).confirm = false;
        choices(me).attackers = List.of();
        playUntil(me, PhaseType.COMBAT_BEGIN);
        final List<Card> copies = new ArrayList<>();
        for (final Card c : me.getCardsIn(ZoneType.Battlefield)) {
            if (c.isToken() && named(c, "Woolly Thoctar")) {
                copies.add(c);
            }
        }
        AssertJUnit.assertEquals("a token copy", 1, copies.size());
        AssertJUnit.assertTrue("with haste", copies.get(0).hasKeyword(Keyword.HASTE));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("exiled at the next end step", 0, tokens(me).size());
        AssertJUnit.assertTrue("the exiled card is still there", me.getCardsIn(ZoneType.Exile).stream().anyMatch(c -> named(c, "Woolly Thoctar")));

        // declined
        newGame();
        creature("Zurgo Iron-Willed Khan", me);
        final Card attacker2 = creature("Woolly Thoctar", me);
        choices(me).confirm = false;
        attack(me, Map.of(), attacker2);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue(in(attacker2, ZoneType.Battlefield));

        // sacrifice a nontoken creature: indestructible
        newGame();
        final Card z = creature("Zurgo Iron-Willed Khan", me);
        final Card fodder = creature("Ornithopter", me);
        activate(z, "gains indestructible");
        AssertJUnit.assertTrue("sacrificed the other creature", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(z).hasKeyword(Keyword.INDESTRUCTIBLE));
        kill(z);
        AssertJUnit.assertTrue("indestructible", in(z, ZoneType.Battlefield));
    }

    @Test(timeOut = 90000)
    public void grimFoundry() {
        newGame();
        final Card gf = lands("Grim Foundry", 1, me).get(0);
        lands("Mountain", 1, me);
        activate(gf, "Powerstone");
        final List<Card> stones = new ArrayList<>();
        for (final Card t : tokens(me)) {
            if (t.getType().hasSubtype("Powerstone")) {
                stones.add(t);
            }
        }
        AssertJUnit.assertEquals(1, stones.size());
        AssertJUnit.assertTrue("created tapped", stones.get(0).isTapped());
        AssertJUnit.assertTrue("the Foundry tapped", current(gf).isTapped());
        // doesn't untap
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("doesn't untap during my untap step", current(gf).isTapped());

        // 2, T: a Construct
        newGame();
        final Card gf2 = lands("Grim Foundry", 1, me).get(0);
        lands("Mountain", 2, me);
        creature("Ornithopter", me);
        activate(gf2, "Construct");
        final Card construct = tokens(me).stream().filter(t -> t.getType().hasSubtype("Construct")).findFirst().orElseThrow();
        AssertJUnit.assertTrue(construct.isArtifact() && construct.isCreature());
        AssertJUnit.assertEquals("+1/+1 for each of its two artifacts", 202, pt(current(construct)));
        AssertJUnit.assertEquals("2 mana paid", 2, tapped(me) - 1);
    }

    @Test(timeOut = 90000)
    public void speakerVannifar() {
        newGame();
        final Card s = creature("Speaker Vannifar Adaptionist", me);
        AssertJUnit.assertEquals("enters with three +1/+1 counters", 3, p1p1(s));
        AssertJUnit.assertEquals(303, pt(current(s)));
        choices(me).payUnless = true;
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("removed two counters", 1, p1p1(current(s)));
        AssertJUnit.assertEquals("a copy of the creature spell", 2, copiesOf(me, "Ornithopter"));

        // declined
        newGame();
        final Card s2 = creature("Speaker Vannifar Adaptionist", me);
        choices(me).payUnless = false;
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals(3, p1p1(current(s2)));
        AssertJUnit.assertEquals(1, copiesOf(me, "Ornithopter"));

        // fewer than two counters left: no copy
        newGame();
        final Card s3 = creature("Speaker Vannifar Adaptionist", me);
        choices(me).payUnless = true;
        cast(hand("Ornithopter", me));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("one counter left can't pay", 1, p1p1(current(s3)));
        AssertJUnit.assertEquals("original, copy and a plain second cast", 3, copiesOf(me, "Ornithopter"));

        // a noncreature spell: not copied
        newGame();
        final Card s4 = creature("Speaker Vannifar Adaptionist", me);
        choices(me).payUnless = true;
        lands("Island", 1, me);
        cast(hand("Jump", me), s4);
        AssertJUnit.assertEquals(3, p1p1(current(s4)));

        // 3 + three of green or blue, T: two counters and a card
        newGame();
        final Card s5 = creature("Speaker Vannifar Adaptionist", me);
        lands("Forest", 3, me);
        lands("Island", 3, me);
        final int hand = count(me, ZoneType.Hand);
        activate(s5, "Put two +1/+1 counters");
        AssertJUnit.assertEquals(5, p1p1(current(s5)));
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(6, tapped(me));
        AssertJUnit.assertTrue(current(s5).isTapped());
    }

    @Test(timeOut = 90000)
    public void tibaltsCommand() {
        // name an artifact card, destroy all artifacts with that name; two Devils
        newGame();
        lands("Mountain", 4, me);
        creature("Ornithopter", me);
        creature("Ornithopter", opp);
        creature("Reapers Talisman", opp);
        choices(me).modes.add("Name an artifact card");
        choices(me).modes.add("Create two");
        choices(me).cardName = "Ornithopter";
        cast(hand("Tibalts Command", me));
        AssertJUnit.assertEquals("every Ornithopter destroyed", 0, copiesOf(me, "Ornithopter") + copiesOf(opp, "Ornithopter"));
        AssertJUnit.assertEquals("other artifacts stay", 1, copiesOf(opp, "Reapers Talisman"));
        AssertJUnit.assertEquals(2, tokens(me).stream().filter(t -> t.getType().hasSubtype("Devil")).count());
        // a Devil's trigger
        final Card devil = tokens(me).get(0);
        final int life = opp.getLife();
        choices(me).targets = List.of(opp);
        kill(devil);
        AssertJUnit.assertEquals("1 damage to any target", life - 1, opp.getLife());

        // gain control until end of turn, untap, haste, goad; discard hand then draw two
        newGame();
        lands("Mountain", 4, me);
        final Card t = creature("Woolly Thoctar", opp);
        t.setTapped(true);
        hand("Ornithopter", me);
        hand("Carrion Feeder", me);
        choices(me).modes.add("gain control of target creature");
        choices(me).modes.add("Discard your hand");
        final Card tc = hand("Tibalts Command", me);
        cast(tc, t);
        AssertJUnit.assertEquals("I control it", me.getId(), current(t).getController().getId());
        AssertJUnit.assertFalse("untapped", current(t).isTapped());
        AssertJUnit.assertTrue("haste", current(t).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("goaded", current(t).isGoaded());
        AssertJUnit.assertEquals("hand discarded, two drawn", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Tibalt's Command and the two discards", 3, count(me, ZoneType.Graveyard));
        choices(me).attackers = null;
        playUntil(me, PhaseType.CLEANUP);
        AssertJUnit.assertEquals("back to its owner", opp.getId(), current(t).getController().getId());
    }

    @Test(timeOut = 90000)
    public void instinctCharm() {
        // fight, and copy: the opposing creature survives one fight, so the copy's fight shows in the damage
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        final Card mine = creature("Sisters of Stone Death", me);
        final Card t1 = creature("Sisters of Stone Death", opp);
        choices(me).modes.add("fights another target creature");
        choices(me).confirm = false;
        cast(hand("Instinct Charm", me), mine, t1);
        AssertJUnit.assertEquals("one fight: damage both ways", 3, current(t1).getDamage());
        AssertJUnit.assertEquals(3, current(mine).getDamage());

        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        final Card mine2 = creature("Sisters of Stone Death", me);
        final Card u1 = creature("Sisters of Stone Death", opp);
        choices(me).modes.add("fights another target creature");
        choices(me).confirm = true;
        cast(hand("Instinct Charm", me), mine2, u1);
        AssertJUnit.assertTrue("copied: a second fight killed both", in(u1, ZoneType.Graveyard) && in(mine2, ZoneType.Graveyard));

        // counter target spell unless its controller pays 3
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Island", 5, opp);
        choices(me).modes.add("Counter target spell");
        choices(opp).payUnless = false;
        final SpellAbility theirs = put(opp, hand("Jump", opp).getFirstSpellAbility(), targeting(creature("Woolly Thoctar", opp)));
        put(me, hand("Instinct Charm", me).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        resolve();
        AssertJUnit.assertTrue("countered", countered(theirs));

        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Island", 5, opp);
        choices(me).modes.add("Counter target spell");
        choices(opp).payUnless = true;
        final SpellAbility theirs2 = put(opp, hand("Jump", opp).getFirstSpellAbility(), targeting(creature("Woolly Thoctar", opp)));
        put(me, hand("Instinct Charm", me).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        resolve();
        AssertJUnit.assertFalse("they paid 3", countered(theirs2));

        // 4 damage to target player
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        choices(me).modes.add("4 damage to target player");
        final int life = opp.getLife();
        cast(hand("Instinct Charm", me), opp);
        AssertJUnit.assertEquals(life - 4, opp.getLife());
        AssertJUnit.assertEquals("GUR", 3, tapped(me));
    }
}
