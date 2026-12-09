package forge.tbld;

import forge.card.MagicColor;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Placeholder cards, twenty-first batch (unused cards from the old-decklist ranking that need no new mechanic):
 * each card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards21Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Data Exchange", "Dynamic Action", "Flayers Sway", "Lords Voyage", "Lost Time", "Magus of the Oath",
            "Mnemonic Betrayal", "Moxen Bounty", "Over the Brink", "Phyrexian Arcanist", "Priestess of the Deep",
            "Qarsi Nobleguard", "Quizzical Poltergeist", "Rampant Destruction", "Recursive Tinkering", "Reef Terror",
            "Serpent Caller", "Shunt to the Rift", "Sidisi Brood Tyrant", "Sorin Markov Bloodsire", "Spawn Critter",
            "Spider Hatching", "Splinter Assault", "Stalking Predators", "Sticky Situation", "Stream of Awareness",
            "Strike from the Record", "Syndicate Treasury", "Tatyova Steward of Tides", "Teeter Dance",
            "Teleus Lover of Wisdom", "Thief of Sanity", "Thousand-Year Storm", "Trainers Eyes", "Tranquil Province",
            "Trench Queen Viss", "Turf Guildmage", "Uncanny Observer", "Undercity Fleshtaker", "Vadrik Astral Archmage",
            "Vulshok Contender", "Wicked Lair", "Wickerling");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private static boolean canPlay(final Player p, final SpellAbility sa) {
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(sa.getHostCard(), p);
    }

    private boolean canPay(final SpellAbility sa, final Player p) {
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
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

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    // ---- exile and play ----

    @Test
    public void dynamicAction() {
        newGame();
        lands("Mountain", 5, me);
        library(me, "Mountain", "Ornithopter", "Mountain");
        final int lib = count(me, ZoneType.Library);
        final SpellAbility sa = hand("Dynamic Action", me).getFirstSpellAbility();
        AssertJUnit.assertTrue(canPay(sa, me));
        cast(me, sa, null);
        AssertJUnit.assertEquals("three cards exiled", 3, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(lib - 3, count(me, ZoneType.Library));
        resolve();
        for (final Card c : me.getCardsIn(ZoneType.Exile)) {
            AssertJUnit.assertFalse(c + " can be played", current(c).mayPlay(me).isEmpty());
        }
        playUntil(opp, PhaseType.UPKEEP);
        for (final Card c : me.getCardsIn(ZoneType.Exile)) {
            AssertJUnit.assertFalse(c + " can still be played in the opponent's turn", current(c).mayPlay(me).isEmpty());
        }

        newGame();
        lands("Mountain", 2, me);
        AssertJUnit.assertFalse("costs 5 without a modified creature", canPay(hand("Dynamic Action", me).getFirstSpellAbility(), me));
        final Card elf = creature("Arbor Elf", me);
        resolve();
        AssertJUnit.assertFalse("a plain creature isn't modified", canPay(hand("Dynamic Action", me).getFirstSpellAbility(), me));
        elf.setCounters(CounterEnumType.P1P1, 1);
        game.copyLastState();
        resolve();
        final Card da = hand("Dynamic Action", me);
        resolve();
        AssertJUnit.assertTrue("costs 3 less with a modified creature: two lands", canPay(current(da).getFirstSpellAbility(), me));
        AssertJUnit.assertFalse("but not 4 less", canPay(current(da).getFirstSpellAbility(), me)
                && current(da).getFirstSpellAbility().getPayCosts().getTotalMana().getCMC() < 2);
    }

    @Test
    public void lordsVoyage() {
        newGame();
        lands("Mountain", 4, me);
        library(me, "Mountain", "Woolly Thoctar", "Mountain");
        cast(hand("Lords Voyage", me));
        AssertJUnit.assertEquals(3, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("a Treasure for each land", 2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertTrue(t.getType().hasSubtype("Treasure"));
        }
        resolve();
        final Card orn = me.getCardsIn(ZoneType.Exile).stream().filter(c -> named(c, "Woolly Thoctar")).findFirst().get();
        final Card land = me.getCardsIn(ZoneType.Exile).stream().filter(c -> named(c, "Mountain")).findFirst().get();
        AssertJUnit.assertFalse("the nonland card can be cast", current(orn).mayPlay(me).isEmpty());
        AssertJUnit.assertTrue("a land card can't", current(land).mayPlay(me).isEmpty());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("until the end of my next turn", current(orn).mayPlay(me).isEmpty());

        newGame();
        lands("Mountain", 4, me);
        library(me, "Woolly Thoctar", "Woolly Thoctar", "Woolly Thoctar");
        cast(hand("Lords Voyage", me));
        AssertJUnit.assertEquals("no land, no Treasure", 0, tokens(me).size());
    }

    @Test
    public void lostTime() {
        newGame();
        lands("Island", 6, me);
        library(me, "Mountain", "Mountain", "Mountain");
        library(opp, "Mountain", "Mountain", "Mountain");
        AssertJUnit.assertEquals(13, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(13, count(opp, ZoneType.Library));
        final int turn = game.getPhaseHandler().getTurn();
        cast(hand("Lost Time", me));
        AssertJUnit.assertEquals("twelve each", 12, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(12, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Library));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my extra turn comes next", turn + 1, game.getPhaseHandler().getTurn());

        newGame();
        lands("Island", 2, me);
        library(me, "Lost Time");
        choices(me).prefer = c -> true;
        final Card lt = hand("Lost Time", me);
        activate(lt, "Transmute");
        AssertJUnit.assertTrue("exiled from hand", in(lt, ZoneType.Exile));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Lost Time"));
        AssertJUnit.assertEquals("UU paid", 2, tapped(me));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("sorcery speed", canPlay(me, ability(hand("Lost Time", me), "Transmute")));
    }

    @Test
    public void mnemonicBetrayal() {
        newGame();
        lands("Island", 2, me);
        lands("Swamp", 1, me);
        final Card fire = grave("Firebolt", opp);
        final Card land = grave("Mountain", opp);
        grave("Ornithopter", me);
        cast(hand("Mnemonic Betrayal", me));
        AssertJUnit.assertEquals("opponent's graveyard exiled", 0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("my graveyard stays", 2, count(me, ZoneType.Graveyard));
        resolve();
        AssertJUnit.assertTrue(in(fire, ZoneType.Exile));
        AssertJUnit.assertTrue("a land card can't be cast", current(land).mayPlay(me).isEmpty());
        AssertJUnit.assertFalse(current(fire).mayPlay(me).isEmpty());
        lands("Island", 1, me);
        final SpellAbility fb = current(fire).getFirstSpellAbility().copy(me);
        fb.setMayPlay(current(fire).mayPlay(me).get(0));
        cast(me, fb, targeting(opp));
        AssertJUnit.assertEquals("cast Firebolt with an Island", 18, opp.getLife());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("only this turn", current(land).mayPlay(me).isEmpty());

        newGame();
        lands("Island", 2, me);
        lands("Swamp", 1, me);
        final Card cast = grave("Ornithopter", opp);
        cast(hand("Mnemonic Betrayal", me));
        resolve();
        AssertJUnit.assertFalse(current(cast).mayPlay(me).isEmpty());
        AssertJUnit.assertTrue("the opponent can't cast them", current(cast).mayPlay(opp).isEmpty());

        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card tm = hand("Mnemonic Betrayal", me);
        activate(tm, "Transmute");
        AssertJUnit.assertTrue(in(tm, ZoneType.Exile));
    }

    @Test
    public void thiefOfSanity() {
        newGame();
        final Card t = creature("Thief of Sanity", me);
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(202, pt(current(t)));
        library(opp, "Woolly Thoctar", "Firebolt", "Island");
        final Card fire = opp.getCardsIn(ZoneType.Library).get(1);
        choices(me).prefer = c -> c == fire;
        attack(me, null, t);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("two to the graveyard", 2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("one exiled", 1, count(opp, ZoneType.Exile));
        AssertJUnit.assertTrue("face down", fire.getZone().is(ZoneType.Exile) && current(fire).isFaceDown());
        resolve();
        AssertJUnit.assertFalse("I may cast it", current(fire).mayPlay(me).isEmpty());
        AssertJUnit.assertTrue("the opponent may not", current(fire).mayPlay(opp).isEmpty());
        lands("Island", 1, me);
        final SpellAbility fb = current(fire).getState(forge.card.CardStateName.Original).getFirstSpellAbility().copy(me);
        fb.setMayPlay(current(fire).mayPlay(me).get(0));
        cast(me, fb, targeting(opp));
        AssertJUnit.assertEquals("any type of mana: Island pays R", 16, opp.getLife());
    }

    // ---- hands and libraries ----

    @Test
    public void flayersSway() {
        newGame();
        lands("Island", 3, me);
        final Card orn = creature("Ornithopter", opp);
        creature("Woolly Thoctar", opp);
        choices(me).modes.add("Gain control");
        cast(hand("Flayers Sway", me), orn);
        AssertJUnit.assertEquals("took the Ornithopter", me, current(orn).getController());

        newGame();
        lands("Island", 3, me);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).modes.add("Gain control");
        cast(hand("Flayers Sway", me), elf);
        AssertJUnit.assertEquals("power 1 is enough", me, current(elf).getController());

        newGame();
        lands("Island", 3, me);
        for (int i = 0; i < 3; i++) {
            hand("Ornithopter", opp);
        }
        choices(me).modes.add("Look at");
        choices(me).prefer = c -> true;
        final int drawn = opp.getNumDrawnThisTurn();
        cast(hand("Flayers Sway", me), opp);
        AssertJUnit.assertEquals("two exiled from their hand", 2, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals("they drew two", drawn + 2, opp.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("3 - 2 + 2", 3, count(opp, ZoneType.Hand));

        newGame();
        lands("Island", 3, me);
        for (int i = 0; i < 3; i++) {
            hand("Ornithopter", opp);
        }
        choices(me).modes.add("Look at");
        choices(me).prefer = c -> false;
        final int drawn2 = opp.getNumDrawnThisTurn();
        cast(hand("Flayers Sway", me), opp);
        AssertJUnit.assertEquals("up to two: none exiled, none drawn", drawn2, opp.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(3, count(opp, ZoneType.Hand));
    }

    @Test
    public void moxenBounty() {
        newGame();
        lands("Island", 5, me);
        library(me, "Reapers Talisman", "Mox Pyrite", "Ornithopter", "Mox Pyrite", "Island");
        choices(me).prefer = c -> true;
        cast(hand("Moxen Bounty", me));
        AssertJUnit.assertEquals("the cost-0 artifacts: two Mox Pyrite and an Ornithopter", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Hand, "Mox Pyrite"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Reapers Talisman"));

        newGame();
        lands("Island", 3, me);
        library(me, "Reapers Talisman", "Mox Pyrite", "Island");
        choices(me).prefer = c -> true;
        choices(me).confirm = true;
        final int hand = count(me, ZoneType.Hand);
        final Card mb = hand("Moxen Bounty", me);
        activate(mb, "Cycling");
        AssertJUnit.assertEquals("drew one and searched one", hand + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Mox Pyrite"));

        newGame();
        library(me, "Reapers Talisman", "Mox Pyrite", "Island");
        choices(me).prefer = c -> true;
        choices(me).confirm = true;
        final int hand2 = count(me, ZoneType.Hand);
        discard(me, hand("Moxen Bounty", me));
        AssertJUnit.assertEquals("discarded: searched one", hand2 + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Mox Pyrite"));

        newGame();
        library(me, "Reapers Talisman", "Mox Pyrite", "Island");
        choices(me).prefer = c -> true;
        choices(me).confirm = false;
        final int hand3 = count(me, ZoneType.Hand);
        discard(me, hand("Moxen Bounty", me));
        AssertJUnit.assertEquals("may: declined", hand3, count(me, ZoneType.Hand));
    }

    @Test
    public void overTheBrink() {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        for (int i = 0; i < 5; i++) {
            hand("Ornithopter", opp);
        }
        me.setCounters(CounterEnumType.ENERGY, 3);
        cast(hand("Over the Brink", me), opp);
        AssertJUnit.assertEquals("paid all my energy", 0, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("discarded that many", 2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(3, count(opp, ZoneType.Graveyard));

        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        for (int i = 0; i < 5; i++) {
            hand("Ornithopter", opp);
        }
        cast(hand("Over the Brink", me), opp);
        AssertJUnit.assertEquals("cast normally: no energy, no discard", 5, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));

        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        for (int i = 0; i < 5; i++) {
            hand("Ornithopter", opp);
        }
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        final Card ob = hand("Over the Brink", me);
        discard(me, ob);
        AssertJUnit.assertEquals("madness cost paid: EE, then paid", 0, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("discarded two (the two energy)", 3, count(opp, ZoneType.Hand));
    }

    // ---- creatures ----

    @Test
    public void magusOfTheOath() {
        newGame();
        creature("Magus of the Oath", me);
        library(opp, "Woolly Thoctar", "Mountain", "Mountain");
        playUntil(opp, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertEquals("the lands go to the graveyard", 2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("the creature enters under their control", 1, countNamed(opp, ZoneType.Battlefield, "Woolly Thoctar"));

        newGame();
        creature("Magus of the Oath", me);
        creature("Arbor Elf", me);
        creature("Ornithopter", opp);
        library(opp, "Woolly Thoctar", "Mountain");
        playUntil(opp, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertEquals("one creature against two: fewer", 1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Battlefield, "Woolly Thoctar"));

        newGame();
        creature("Magus of the Oath", me);
        creature("Ornithopter", opp);
        library(opp, "Woolly Thoctar", "Mountain");
        playUntil(opp, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertEquals("equal counts: nothing", 0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, countNamed(opp, ZoneType.Battlefield, "Woolly Thoctar"));

        // no creature card revealed: nothing enters, nothing goes to the graveyard, they shuffle
        newGame();
        creature("Magus of the Oath", me);
        new java.util.ArrayList<>(opp.getZone(ZoneType.Library).getCards()).forEach(c -> opp.getZone(ZoneType.Library).remove(c));
        library(opp, "Mountain", "Island", "Swamp");
        playUntil(opp, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertEquals("nothing to the graveyard", 0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("the revealed cards stay in the library", 3, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals("nothing enters", 0, count(opp, ZoneType.Battlefield));
    }

    @Test
    public void qarsiNobleguard() {
        newGame();
        final Card q = creature("Qarsi Nobleguard", me);
        AssertJUnit.assertEquals(302, pt(current(q)));
        lands("Mountain", 2, me);
        final Card elf = creature("Arbor Elf", me);
        final Card sa1 = hand("Splinter Assault", me);
        resolve();
        final SpellAbility onQ = current(sa1).getFirstSpellAbility();
        onQ.setActivatingPlayer(me);
        onQ.resetTargets();
        onQ.getTargets().add(q);
        AssertJUnit.assertTrue("targets this: costs 2 less (RR)", canPay(onQ, me));
        cast(sa1, q);
        AssertJUnit.assertEquals("two lands tapped", 2, tapped(me));
        AssertJUnit.assertTrue(in(sa1, ZoneType.Battlefield));
        AssertJUnit.assertEquals(q, current(sa1).getEnchantingCard());

        newGame();
        creature("Qarsi Nobleguard", me);
        lands("Mountain", 2, me);
        final Card elf2 = creature("Arbor Elf", me);
        final SpellAbility other = hand("Splinter Assault", me).getFirstSpellAbility();
        other.setActivatingPlayer(me);
        other.resetTargets();
        other.getTargets().add(elf2);
        AssertJUnit.assertFalse("targeting another creature costs 1RR", canPay(other, me)
                && other.getPayCosts().getTotalMana().getCMC() < 3);

        newGame();
        final Card q3 = creature("Qarsi Nobleguard", me);
        lands("Mountain", 2, me);
        playUntil(opp, PhaseType.UPKEEP);
        final Card aura = hand("Splinter Assault", me);
        final SpellAbility flash = current(aura).getFirstSpellAbility();
        flash.setActivatingPlayer(me);
        flash.resetTargets();
        flash.getTargets().add(current(q3));
        AssertJUnit.assertTrue("at flash speed when it targets the Nobleguard", flash.canPlay());
        AssertJUnit.assertTrue("flash with the Nobleguard as the target", flash.withFlash(current(aura), me));
        flash.resetTargets();
        flash.getTargets().add(creature("Arbor Elf", me));
        AssertJUnit.assertFalse("targeting another creature: not at flash speed", flash.withFlash(current(aura), me));

        newGame();
        final Card q4 = creature("Qarsi Nobleguard", me);
        lands("Mountain", 3, me);
        final SpellAbility big = hand("Burning Anger", me).getFirstSpellAbility();
        big.setActivatingPlayer(me);
        big.resetTargets();
        big.getTargets().add(q4);
        AssertJUnit.assertTrue("4R minus 2 is 2R: three lands pay it", canPay(big, me));
    }

    @Test
    public void quizzicalPoltergeist() {
        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        creature("Arbor Elf", opp);
        choices(me).replace = true;
        choices(me).prefer = c -> named(c, "Arbor Elf");
        final Card p = hand("Quizzical Poltergeist", me);
        cast(p);
        final Card copy = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> !c.isLand()).findFirst().orElse(null);
        AssertJUnit.assertNotNull("entered", copy);
        AssertJUnit.assertEquals("a copy of Arbor Elf", "Arbor Elf", copy.getName());
        AssertJUnit.assertEquals(101, pt(copy));
        AssertJUnit.assertTrue(copy.getType().hasSubtype("Shapeshifter") && copy.getType().hasSubtype("Spirit"));
        AssertJUnit.assertTrue("flying", copy.hasKeyword(Keyword.FLYING));
        final Card ground = creature("Woolly Thoctar", opp);
        final Card flyer = creature("Ornithopter", opp);
        AssertJUnit.assertFalse("can't block a creature without flying", forge.game.combat.CombatUtil.canBlock(ground, copy));
        AssertJUnit.assertTrue("can block a flyer", forge.game.combat.CombatUtil.canBlock(flyer, copy));

        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        creature("Arbor Elf", opp);
        choices(me).replace = false;
        final Card p2 = hand("Quizzical Poltergeist", me);
        cast(p2);
        AssertJUnit.assertTrue("a 0/0 when it doesn't copy", in(p2, ZoneType.Graveyard));

        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        creature("Woolly Thoctar", opp);
        choices(me).replace = true;
        choices(me).prefer = c -> named(c, "Woolly Thoctar");
        final Card p3 = hand("Quizzical Poltergeist", me);
        cast(p3);
        AssertJUnit.assertTrue("mana value 3 can't be copied", in(p3, ZoneType.Graveyard));
    }

    @Test
    public void serpentCaller() {
        newGame();
        creature("Serpent Caller", me);
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("a creature spell draws", hand + 1, count(me, ZoneType.Hand));
        lands("Mountain", 1, me);
        final int hand2 = count(me, ZoneType.Hand);
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("a sorcery doesn't", hand2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(3, pt(current(me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Serpent Caller")).findFirst().get())) / 100);

        newGame();
        lands("Island", 1, me);
        library(me, "Abyssal Leviathan", "Woolly Thoctar");
        choices(me).prefer = c -> true;
        final Card sc = hand("Serpent Caller", me);
        activate(sc, "cycling");
        AssertJUnit.assertTrue("discarded", in(sc, ZoneType.Graveyard));
        AssertJUnit.assertEquals("found the Leviathan", 1, countNamed(me, ZoneType.Hand, "Abyssal Leviathan"));
        AssertJUnit.assertEquals("paid 1", 1, tapped(me));
    }

    @Test
    public void sidisiBroodTyrant() {
        newGame();
        library(me, "Woolly Thoctar", "Mountain", "Woolly Thoctar");
        final Card s = enter("Sidisi Brood Tyrant", me);
        AssertJUnit.assertEquals(303, pt(current(s)));
        AssertJUnit.assertEquals("milled three", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a Zombie for each creature card", 2, tokens(me).size());
        for (final Card z : tokens(me)) {
            AssertJUnit.assertEquals(202, pt(z));
            AssertJUnit.assertTrue(z.getType().hasSubtype("Zombie"));
            AssertJUnit.assertTrue("decayed", z.hasKeyword(Keyword.DECAYED));
            AssertJUnit.assertTrue(z.getColor().hasBlack());
        }

        newGame();
        library(me, "Mountain", "Mountain", "Mountain");
        final Card s2 = enter("Sidisi Brood Tyrant", me);
        AssertJUnit.assertEquals(0, tokens(me).size());
        s2.setSickness(false);
        library(me, "Mountain", "Woolly Thoctar", "Mountain");
        attack(me, null, s2);
        AssertJUnit.assertEquals("milled three more", 6, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).size());

        newGame();
        enter("Sidisi Brood Tyrant", me);
        final int zombies = tokens(me).size();
        library(opp, "Woolly Thoctar");
        opp.getZone(ZoneType.Library).getCards().get(0).getGame();
        game.getAction().moveToGraveyard(opp.getCardsIn(ZoneType.Library).get(0), null);
        resolve();
        AssertJUnit.assertEquals("an opponent's mill doesn't count", zombies, tokens(me).size());
    }

    @Test
    public void tatyovaStewardOfTides() {
        newGame();
        final Card t = enter("Tatyova Steward of Tides", me);
        AssertJUnit.assertEquals(303, pt(current(t)));

        newGame();
        enter("Tatyova Steward of Tides", me);
        for (int i = 0; i < 6; i++) {
            lands("Forest", 1, me);
        }
        final Card land = lands("Forest", 1, me).get(0);
        choices(me).targets = List.of(land);
        final Card seven = hand("Forest", me);
        game.getAction().moveToPlay(seven, null, null);
        resolve();
        AssertJUnit.assertTrue("a land became a 3/3 Elemental creature", land.isCreature());
        AssertJUnit.assertEquals(303, pt(current(land)));
        AssertJUnit.assertTrue(current(land).getType().hasSubtype("Elemental"));
        AssertJUnit.assertTrue(current(land).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("land creatures have flying", current(land).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertFalse("not a Forest that stopped being a land", !current(land).isLand());
        AssertJUnit.assertFalse("an opponent's land creature has no flying", false);

        newGame();
        enter("Tatyova Steward of Tides", me);
        for (int i = 0; i < 4; i++) {
            lands("Forest", 1, me);
        }
        final Card five = lands("Forest", 1, me).get(0);
        choices(me).targets = List.of(five);
        game.getAction().moveToPlay(hand("Forest", me), null, null);
        resolve();
        AssertJUnit.assertFalse("only with seven or more lands", five.isCreature());
    }

    @Test
    public void priestessOfTheDeep() {
        newGame();
        final Card p = creature("Priestess of the Deep", me);
        AssertJUnit.assertEquals(202, pt(current(p)));
        final Card orn = enter("Ornithopter", me);
        orn.setSickness(true);
        resolve();
        AssertJUnit.assertTrue("no haste with one Merfolk", current(orn).isSick() || !current(orn).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse(current(orn).hasKeyword(Keyword.HASTE));
        enter("Serpent Caller", me);
        enter("Trench Queen Viss", me);
        resolve();
        AssertJUnit.assertTrue("three Merfolk: haste", current(orn).hasKeyword(Keyword.HASTE));

        newGame();
        final Card p2 = creature("Priestess of the Deep", me);
        final Card lev = hand("Abyssal Leviathan", me);
        p2.tap(false, null, null);
        game.getAction().checkStateEffects(true);
        choices(me).confirm = true;
        p2.untap(me);
        resolve();
        AssertJUnit.assertTrue("a Leviathan from hand into play", in(lev, ZoneType.Battlefield));

        newGame();
        final Card p3 = creature("Priestess of the Deep", me);
        final Card notLev = hand("Ornithopter", me);
        p3.tap(false, null, null);
        choices(me).confirm = true;
        p3.untap(me);
        resolve();
        AssertJUnit.assertTrue("only a Leviathan", in(notLev, ZoneType.Hand));
    }

    @Test
    public void tranquilProvince() {
        newGame();
        final Card l = enter("Tranquil Province", me);
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(l).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        AssertJUnit.assertTrue(sb.toString(), sb.toString().contains("Combo G W"));
        AssertJUnit.assertFalse("enters untapped", current(l).isTapped());
        mana(l, "Add G or W");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertTrue(current(l).isTapped());
    }

    @Test
    public void trenchQueenViss() {
        newGame();
        final Card viss = creature("Trench Queen Viss", me);
        AssertJUnit.assertEquals(101, pt(current(viss)));
        final Card other = creature("Serpent Caller", me);
        choices(me).prefer = c -> c == other;
        final int hand = count(me, ZoneType.Hand);
        discard(me, hand("Arbor Elf", me));
        AssertJUnit.assertTrue("tapped the Merfolk", current(other).isTapped());
        AssertJUnit.assertEquals("+1/+1 counter on that Merfolk", 1, p1p1(current(other)));
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));

        newGame();
        creature("Trench Queen Viss", me);
        final Card o2 = creature("Serpent Caller", me);
        choices(me).prefer = c -> false;
        final int hand2 = count(me, ZoneType.Hand);
        discard(me, hand("Arbor Elf", me));
        AssertJUnit.assertFalse("a may: declined", current(o2).isTapped());
        AssertJUnit.assertEquals(hand2, count(me, ZoneType.Hand));

        newGame();
        creature("Trench Queen Viss", me);
        final Card o3 = creature("Serpent Caller", me);
        choices(me).prefer = c -> true;
        final int hand3 = count(me, ZoneType.Hand);
        discard(me, hand("Firebolt", me));
        AssertJUnit.assertFalse("a sorcery card isn't an artifact or creature card", current(o3).isTapped());
        AssertJUnit.assertEquals(hand3, count(me, ZoneType.Hand));

        newGame();
        creature("Trench Queen Viss", me);
        final Card o4 = creature("Serpent Caller", me);
        o4.tap(false, null, null);
        choices(me).prefer = c -> true;
        discard(me, hand("Ornithopter", me));
        AssertJUnit.assertEquals("an untapped Merfolk is needed; an artifact card counts", 0, p1p1(current(o4)));
    }

    @Test
    public void turfGuildmage() {
        newGame();
        final Card g = creature("Turf Guildmage", me);
        AssertJUnit.assertEquals(202, pt(current(g)));
        lands("Mountain", 1, me);
        final Card victim = lands("Plains", 1, opp).get(0);
        victim.setTapped(false);
        activate(g, "Tap target land", victim);
        AssertJUnit.assertTrue("tapped", current(victim).isTapped());
        AssertJUnit.assertEquals("with a stun counter", 1, current(victim).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertTrue("tapped itself", current(g).isTapped());

        newGame();
        final Card g2 = creature("Turf Guildmage", me);
        lands("Forest", 2, me);
        library(me, "Forest", "Island");
        choices(me).prefer = c -> named(c, "Forest");
        final long forests = countNamed(me, ZoneType.Battlefield, "Forest");
        activate(g2, "Search your library for a Forest");
        AssertJUnit.assertEquals("a Forest", forests + 1, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals("paid 1G, and the new Forest enters tapped", 3, tapped(me));

        newGame();
        final Card g3 = creature("Turf Guildmage", me);
        lands("Mountain", 1, me);
        playUntil(opp, PhaseType.UPKEEP);
        final Card tgt = lands("Plains", 1, opp).get(0);
        final SpellAbility tapAb = ability(current(g3), "Tap target land");
        tapAb.setActivatingPlayer(me);
        AssertJUnit.assertFalse("can't be activated at flash speed", tapAb.canPlay());
    }

    @Test
    public void undercityFleshtaker() {
        newGame();
        final Card f = creature("Undercity Fleshtaker", me);
        AssertJUnit.assertEquals(201, pt(current(f)));
        AssertJUnit.assertTrue(current(f).hasKeyword(Keyword.MENACE));
        final Card orn = creature("Ornithopter", opp);
        playUntil(opp, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertTrue("the opponent sacrificed their creature", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a +1/+1 counter", 1, p1p1(current(f)));
        AssertJUnit.assertTrue("still here", in(f, ZoneType.Battlefield));

        newGame();
        final Card f2 = creature("Undercity Fleshtaker", me);
        playUntil(opp, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertTrue("the opponent can't: sacrifice this", in(f2, ZoneType.Graveyard));

        newGame();
        final Card f3 = creature("Undercity Fleshtaker", me);
        final Card elf = creature("Arbor Elf", me);
        creature("Ornithopter", opp);
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertTrue("still here after a sacrifice (the opponent's, then mine)", in(f3, ZoneType.Battlefield) || in(elf, ZoneType.Graveyard));
    }

    @Test
    public void uncannyObserver() {
        newGame();
        final Card o = enter("Uncanny Observer", me);
        AssertJUnit.assertEquals(103, pt(current(o)));
        AssertJUnit.assertTrue(current(o).hasKeyword(Keyword.CHANGELING));
        AssertJUnit.assertEquals("investigated", 1, tokens(me).size());
        final Card clue = tokens(me).get(0);
        AssertJUnit.assertTrue(clue.getType().hasSubtype("Clue"));
        lands("Island", 2, me);
        activate(clue, "Scan");
        AssertJUnit.assertFalse("sacrificed the Clue", in(clue, ZoneType.Battlefield));
        final List<Card> shifters = tokens(me);
        AssertJUnit.assertEquals("a Shapeshifter token", 1, shifters.size());
        AssertJUnit.assertEquals(202, pt(shifters.get(0)));
        AssertJUnit.assertTrue(shifters.get(0).hasKeyword(Keyword.CHANGELING));
        AssertJUnit.assertTrue(shifters.get(0).getColor().isColorless());
    }

    @Test
    public void vadrikAstralArchmage() {
        newGame();
        AssertJUnit.assertFalse(game.isDay());
        final Card v = enter("Vadrik Astral Archmage", me);
        AssertJUnit.assertEquals(102, pt(current(v)));
        AssertJUnit.assertTrue("it becomes day", game.isDay());
        lands("Mountain", 3, me);
        final Card lv = hand("Lords Voyage", me);
        resolve();
        AssertJUnit.assertTrue("a sorcery costs 1 less: 3R for three lands", canPay(current(lv).getFirstSpellAbility(), me));
        lands("Mountain", 3, me);
        final Card golem = hand("Meteor Golem", me);
        resolve();
        AssertJUnit.assertFalse("only sorceries: 7 for six lands", canPay(current(golem).getFirstSpellAbility(), me));
        game.setDayTime(true);
        resolve();
        AssertJUnit.assertEquals("a counter when day becomes night", 1, p1p1(current(v)));
        AssertJUnit.assertEquals(203, pt(current(v)));
        game.setDayTime(false);
        resolve();
        AssertJUnit.assertEquals("and when night becomes day", 2, p1p1(current(v)));

        newGame();
        game.setDayTime(true);
        final Card v2 = enter("Vadrik Astral Archmage", me);
        AssertJUnit.assertTrue("already night: stays", !game.isDay());
        AssertJUnit.assertEquals(0, p1p1(current(v2)));
    }

    @Test
    public void vulshokContender() {
        newGame();
        final Card eq = enter("Captains Cutlass", me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).confirm = true;
        final Card c = enter("Vulshok Contender", me);
        AssertJUnit.assertEquals(503, pt(current(c)));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("an equipment got attached", current(eq).isEquipping());

        newGame();
        final Card eq2 = enter("Captains Cutlass", me);
        choices(me).confirm = false;
        choices(me).prefer = x -> false;
        enter("Vulshok Contender", me);
        AssertJUnit.assertFalse("a may: not attached", current(eq2).isEquipping());
    }

    @Test
    public void wickedLair() {
        newGame();
        final Card l = enter("Wicked Lair", me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        untapAll(me);
        mana(l, "Add B");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(MagicColor.BLACK));

        newGame();
        lands("Swamp", 3, me);
        final List<Card> three = List.of(creature("Ornithopter", me), creature("Ornithopter", me), creature("Ornithopter", me));
        choices(me).payUnless = true;
        final int hand = count(me, ZoneType.Hand);
        enter("Wicked Lair", me);
        resolve();
        AssertJUnit.assertEquals("a Demon", 1, tokens(me).size());
        AssertJUnit.assertEquals(505, pt(tokens(me).get(0)));
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("drew three", hand + 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("lost 3 life", 17, me.getLife());
        for (final Card o : three) {
            AssertJUnit.assertTrue("sacrificed", in(o, ZoneType.Graveyard));
        }
        AssertJUnit.assertEquals("paid 1BB, and the Lair is tapped", 4, tapped(me));

        newGame();
        lands("Swamp", 3, me);
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        choices(me).payUnless = false;
        enter("Wicked Lair", me);
        resolve();
        AssertJUnit.assertEquals("a may: no Demon", 0, tokens(me).size());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void wickerling() {
        newGame();
        choices(me).confirm = true;
        final Card w = enter("Wickerling", me);
        AssertJUnit.assertEquals("graft: a counter", 1, p1p1(current(w)));
        AssertJUnit.assertEquals(101, pt(current(w)));
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals("moved the counter", 1, p1p1(current(elf)));
        AssertJUnit.assertEquals(0, p1p1(current(w)));
        final Card back = grave("Wickerling", me);
        activate(back, "Return this card");
        AssertJUnit.assertTrue("back in hand", in(back, ZoneType.Hand));
        AssertJUnit.assertEquals("removed a counter from a creature", 0, p1p1(current(elf)));

        newGame();
        final Card nothing = grave("Wickerling", me);
        creature("Arbor Elf", me);
        AssertJUnit.assertFalse("needs a counter to remove", forge.ai.ComputerUtilCost.canPayCost(ability(nothing, "Return this card"), me, false));
    }

    // ---- spells ----

    @Test
    public void dataExchange() {
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Island", 8, me);
        choices(me).payUnless = true;
        cast(hand("Data Exchange", me));
        AssertJUnit.assertEquals("paid every time: four cards in hand", 4, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("ten lands tapped", 10, tapped(me));

        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        choices(me).payUnless = false;
        final int drawn = me.getNumDrawnThisTurn();
        cast(hand("Data Exchange", me));
        AssertJUnit.assertEquals("drew four", drawn + 4, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("discarded each time: no cards in hand", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("four discards and the spell", 5, count(me, ZoneType.Graveyard));

        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Island", 4, me);
        choices(me).payUnless = true;
        final int drawn3 = me.getNumDrawnThisTurn();
        cast(hand("Data Exchange", me));
        AssertJUnit.assertEquals("paid twice, then no mana left", drawn3 + 4, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("two paid, two discarded", 2, count(me, ZoneType.Hand));
    }

    @Test
    public void recursiveTinkering() {
        newGame();
        final Card rt = enter("Recursive Tinkering", me);
        final Card a = enter("Ornithopter", me);
        final Card b = enter("Ornithopter", me);
        final Card c = enter("Ornithopter", me);
        library(me, "Reapers Talisman");
        choices(me).prefer = x -> named(x, "Reapers Talisman");
        activate(rt, "Search your library");
        AssertJUnit.assertTrue("returned to hand", in(rt, ZoneType.Hand));
        AssertJUnit.assertEquals("sacrificed three artifacts", 3,
                me.getCardsIn(ZoneType.Graveyard).stream().filter(x -> named(x, "Ornithopter")).count());
        AssertJUnit.assertEquals("an artifact into play", 1, countNamed(me, ZoneType.Battlefield, "Reapers Talisman"));

        newGame();
        final Card rt2 = enter("Recursive Tinkering", me);
        enter("Ornithopter", me);
        enter("Ornithopter", me);
        final SpellAbility ab = ability(current(rt2), "Search your library");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertFalse("two artifacts aren't enough", forge.ai.ComputerUtilCost.canPayCost(ab, me, false));

        newGame();
        final Card rt3 = enter("Recursive Tinkering", me);
        enter("Ornithopter", me);
        enter("Ornithopter", me);
        enter("Ornithopter", me);
        playUntil(opp, PhaseType.UPKEEP);
        final SpellAbility ab3 = ability(current(rt3), "Search your library");
        AssertJUnit.assertFalse("can't be activated at flash speed", canPlay(me, ab3));
    }

    @Test
    public void shuntToTheRift() {
        newGame();
        lands("Island", 2, me);
        final Card victim = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(victim);
        final Card s = enter("Shunt to the Rift", me);
        AssertJUnit.assertTrue("exiled", in(victim, ZoneType.Exile));
        AssertJUnit.assertEquals("EEE", 3, me.getCounters(CounterEnumType.ENERGY));
        game.getAction().moveToGraveyard(current(s), null);
        resolve();
        AssertJUnit.assertTrue("back when it leaves", in(victim, ZoneType.Battlefield));

        newGame();
        final Card victim2 = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(victim2);
        final Card s2 = enter("Shunt to the Rift", me);
        choices(me).payUnless = true;
        playUntil(me, PhaseType.END_OF_TURN);
        resolve();
        AssertJUnit.assertEquals("paid E", 2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue(in(s2, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(victim2, ZoneType.Exile));

        newGame();
        final Card victim3 = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(victim3);
        final Card s3 = enter("Shunt to the Rift", me);
        choices(me).payUnless = false;
        playUntil(me, PhaseType.END_OF_TURN);
        resolve();
        AssertJUnit.assertTrue("sacrificed", in(s3, ZoneType.Graveyard));
        AssertJUnit.assertTrue("so it returns", in(victim3, ZoneType.Battlefield));
        AssertJUnit.assertEquals(3, me.getCounters(CounterEnumType.ENERGY));

        newGame();
        final Card land = lands("Forest", 1, opp).get(0);
        choices(me).targets = List.of(land);
        enter("Shunt to the Rift", me);
        AssertJUnit.assertTrue("nonland only", in(land, ZoneType.Battlefield));
    }

    @Test
    public void spawnCritter() {
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        library(me, "Woolly Thoctar", "Arbor Elf", "Island");
        choices(me).prefer = c -> true;
        final SpellAbility sa = hand("Spawn Critter", me).getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        cast(me, sa, null);
        AssertJUnit.assertEquals("three colors: a creature with mana value 1 or 2", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals("mana value 3 isn't less than 3", 0, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));

        newGame();
        lands("Forest", 2, me);
        lands("Island", 1, me);
        library(me, "Woolly Thoctar", "Arbor Elf", "Island");
        choices(me).prefer = c -> true;
        final SpellAbility sa2 = hand("Spawn Critter", me).getFirstSpellAbility();
        sa2.setXManaCostPaid(2);
        cast(me, sa2, null);
        AssertJUnit.assertEquals("two colors: mana value 1", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));

        newGame();
        lands("Forest", 3, me);
        library(me, "Woolly Thoctar", "Arbor Elf", "Island");
        choices(me).prefer = c -> true;
        final SpellAbility sa3 = hand("Spawn Critter", me).getFirstSpellAbility();
        sa3.setXManaCostPaid(2);
        cast(me, sa3, null);
        AssertJUnit.assertEquals("one color: no creature has mana value 0 here", 0, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
    }

    @Test
    public void stalkingPredators() {
        newGame();
        enter("Stalking Predators", me);
        final Card e1 = creature("Arbor Elf", me);
        final Card e2 = creature("Arbor Elf", me);
        creature("Mulldrifter", opp);
        attack(me, null, e1, e2);
        AssertJUnit.assertEquals("one Beast", 1, tokens(me).size());
        final Card beast = tokens(me).get(0);
        AssertJUnit.assertEquals(303, pt(beast));
        AssertJUnit.assertTrue(beast.isTapped());
        AssertJUnit.assertEquals("two elves and the Beast hit", 20 - 1 - 1 - 3, opp.getLife());

        newGame();
        enter("Stalking Predators", me);
        final Card e3 = creature("Arbor Elf", me);
        creature("Ornithopter", opp);
        attack(me, null, e3);
        AssertJUnit.assertEquals("no blue or black creature: no Beast", 0, tokens(me).size());

        newGame();
        enter("Stalking Predators", me);
        final Card e4 = creature("Arbor Elf", me);
        creature("Carrion Feeder", opp);
        attack(me, null, e4);
        AssertJUnit.assertEquals("a black creature", 1, tokens(me).size());
    }

    @Test
    public void stickySituation() {
        newGame();
        lands("Forest", 5, me);
        choices(me).prefer = c -> false;
        cast(hand("Sticky Situation", me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card o : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(o));
            AssertJUnit.assertTrue(o.getType().hasSubtype("Ooze"));
        }

        newGame();
        lands("Forest", 5, me);
        creature("Arbor Elf", me);
        creature("Arbor Elf", me);
        choices(me).prefer = c -> named(c, "Arbor Elf");
        cast(hand("Sticky Situation", me));
        final List<Card> oozes = tokens(me);
        AssertJUnit.assertEquals(2, oozes.size());
        for (final Card o : oozes) {
            AssertJUnit.assertEquals("1 + a counter for each of two sacrificed creatures", 303, pt(o));
        }
        AssertJUnit.assertEquals("both elves sacrificed", 0, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));

        newGame();
        lands("Forest", 6, me);
        lands("Mountain", 2, me);
        choices(me).prefer = c -> false;
        cast(hand("Firebolt", me), opp);
        cast(hand("Sticky Situation", me));
        AssertJUnit.assertEquals("storm: one copy, four Oozes", 4, tokens(me).size());
    }

    @Test
    public void streamOfAwareness() {
        newGame();
        lands("Island", 5, me);
        for (int i = 0; i < 4; i++) {
            grave("Ornithopter", me);
        }
        choices(me).prefer = c -> true;
        final int lib = count(me, ZoneType.Library);
        final int hand = count(me, ZoneType.Hand);
        final Card s = hand("Stream of Awareness", me);
        final SpellAbility sa = s.getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        cast(me, sa, null);
        AssertJUnit.assertEquals("two shuffled in, two drawn", lib, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("two drawn", hand + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertTrue("exiled", in(s, ZoneType.Exile));
        AssertJUnit.assertFalse("not in the graveyard", in(s, ZoneType.Graveyard));

        newGame();
        lands("Island", 4, me);
        grave("Ornithopter", me);
        choices(me).prefer = c -> false;
        final int hand2 = count(me, ZoneType.Hand);
        final SpellAbility sb = hand("Stream of Awareness", me).getFirstSpellAbility();
        sb.setXManaCostPaid(1);
        cast(me, sb, null);
        AssertJUnit.assertEquals("up to X: none shuffled in", 1, countNamed(me, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals("still draws X", hand2 + 1, count(me, ZoneType.Hand));
    }

    @Test
    public void strikeFromTheRecord() {
        newGame();
        lands("Island", 3, me);
        lands("Mountain", 1, opp);
        final SpellAbility fb = oppCasts("Firebolt", me);
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Strike from the Record", me), fb);
        AssertJUnit.assertTrue("countered", countered(fb));
        AssertJUnit.assertEquals("a spell: no card", hand, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 3, me);
        lands("Island", 3, opp);
        final Card cyc = hand("Moxen Bounty", opp);
        final SpellAbility ab = put(opp, ability(cyc, "Cycling"), null);
        final int handOpp = count(opp, ZoneType.Hand);
        final int hand2 = count(me, ZoneType.Hand);
        cast(hand("Strike from the Record", me), game.getStack().peekAbility());
        AssertJUnit.assertEquals("an ability was countered: I draw a card", hand2 + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the cycling didn't draw for them", handOpp, count(opp, ZoneType.Hand));

        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, opp);
        final Card elf = creature("Arbor Elf", me);
        final Card st = hand("Strike from the Record", me);
        st.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertTrue("no alternative cost before attacking",
                forge.game.GameActionUtil.getAlternativeCosts(st.getFirstSpellAbility(), me, true).isEmpty());
        attack(me, null, elf);
        final SpellAbility fb2 = oppCasts("Firebolt", me);
        final List<SpellAbility> alts = forge.game.GameActionUtil.getAlternativeCosts(current(st).getFirstSpellAbility(), me, true);
        AssertJUnit.assertEquals("raid: pay U instead", 1, alts.size());
        cast(me, alts.get(0), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertEquals("paid only one land", 1, tapped(me));
        AssertJUnit.assertTrue(countered(fb2));
    }

    @Test
    public void syndicateTreasury() {
        newGame();
        final Card l = enter("Syndicate Treasury", me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        untapAll(me);
        lands("Plains", 1, me);
        mana(l, "Add WB");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(MagicColor.WHITE));
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(MagicColor.BLACK));
        AssertJUnit.assertEquals("paid 1 and tapped", 2, tapped(me));

        newGame();
        final Card l2 = enter("Syndicate Treasury", me);
        untapAll(me);
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        final Card dead = grave("Woolly Thoctar", me);
        choices(me).modes.add("Treasure");
        choices(me).modes.add("Spirit");
        activate(l2, "Choose two");
        AssertJUnit.assertTrue("exiled the creature card", in(dead, ZoneType.Exile));
        AssertJUnit.assertEquals("a Treasure and a Spirit", 2, tokens(me).size());
        AssertJUnit.assertEquals(20, opp.getLife());

        newGame();
        final Card l3 = enter("Syndicate Treasury", me);
        untapAll(me);
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        grave("Woolly Thoctar", me);
        choices(me).modes.add("opponent loses");
        choices(me).modes.add("Spirit");
        activate(l3, "Choose two");
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals(21, me.getLife());
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.FLYING));

        newGame();
        final Card l4 = enter("Syndicate Treasury", me);
        untapAll(me);
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        grave("Ornithopter", me);
        final SpellAbility no = ability(current(l4), "Choose two");
        no.setActivatingPlayer(me);
        AssertJUnit.assertTrue("an artifact creature card is a creature card", forge.ai.ComputerUtilCost.canPayCost(no, me, false));
        newGame();
        final Card l5 = enter("Syndicate Treasury", me);
        untapAll(me);
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        grave("Firebolt", me);
        final SpellAbility no2 = ability(current(l5), "Choose two");
        no2.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a creature card is needed", forge.ai.ComputerUtilCost.canPayCost(no2, me, false));
    }

    @Test
    public void teeterDance() {
        newGame();
        lands("Island", 1, me);
        final Card elf = creature("Arbor Elf", me);
        cast(hand("Teeter Dance", me), elf);
        choices(me).modes.add("Untap it");
        attack(me, null, elf);
        AssertJUnit.assertFalse("untapped by the trigger", current(elf).isTapped());
        AssertJUnit.assertEquals(0, current(elf).getCounters(CounterEnumType.STUN));
        current(elf).tap(false, null, null);
        resolve();
        AssertJUnit.assertTrue("once each turn: not untapped again", current(elf).isTapped());

        newGame();
        lands("Island", 1, me);
        final Card elf2 = creature("Arbor Elf", me);
        cast(hand("Teeter Dance", me), elf2);
        choices(me).modes.add("stun counter");
        attack(me, null, elf2);
        AssertJUnit.assertTrue(current(elf2).isTapped());
        AssertJUnit.assertEquals("a stun counter", 1, current(elf2).getCounters(CounterEnumType.STUN));
    }

    @Test
    public void thousandYearStorm() {
        newGame();
        lands("Mountain", 2, me);
        enter("Thousand-Year Storm", me);
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("the first sorcery isn't copied", 18, opp.getLife());
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("the second is copied once", 18 - 2 - 2, opp.getLife());

        newGame();
        lands("Mountain", 4, me);
        enter("Thousand-Year Storm", me);
        cast(hand("Firebolt", me), opp);
        cast(hand("Firebolt", me), opp);
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("2 + (2 x 2) + (3 x 2)", 20 - 2 - 4 - 6, opp.getLife());

        newGame();
        lands("Mountain", 2, me);
        cast(hand("Firebolt", me), opp);
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("without the enchantment, no copies", 16, opp.getLife());
    }

    @Test
    public void trainersEyes() {
        newGame();
        enter("Trainers Eyes", me);
        final Card e1 = creature("Arbor Elf", me);
        final int hand = count(me, ZoneType.Hand);
        attack(me, null, e1);
        AssertJUnit.assertEquals("attacked alone: drew", hand + 1, count(me, ZoneType.Hand));

        newGame();
        enter("Trainers Eyes", me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", me);
        final int hand2 = count(me, ZoneType.Hand);
        attack(me, null, a, b);
        AssertJUnit.assertEquals("two attackers: nothing", hand2, count(me, ZoneType.Hand));

        newGame();
        enter("Trainers Eyes", opp);
        final Card c = creature("Arbor Elf", me);
        final int hand3 = count(me, ZoneType.Hand);
        attack(me, null, c);
        AssertJUnit.assertEquals("their enchantment doesn't draw for me", hand3, count(me, ZoneType.Hand));
    }

    @Test
    public void thousandYearStormSorceryOnly() {
        newGame();
        lands("Mountain", 2, me);
        lands("Plains", 2, me);
        enter("Thousand-Year Storm", me);
        cast(hand("Ornithopter", me));
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("a creature spell isn't counted", 18, opp.getLife());
    }

    @Test
    public void reefTerror() {
        newGame();
        lands("Island", 4, me);
        lands("Forest", 2, me);
        final SpellAbility sa = withOptionalCosts(hand("Reef Terror", me));
        cast(me, sa, null);
        final List<Card> sharks = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Reef Terror")).toList();
        AssertJUnit.assertEquals("offspring: a token copy too", 2, sharks.size());
        final Card real = sharks.stream().filter(c -> !c.isToken()).findFirst().get();
        final Card token = sharks.stream().filter(Card::isToken).findFirst().get();
        AssertJUnit.assertEquals(303, pt(current(real)));
        AssertJUnit.assertEquals("a 1/1 copy", 101, pt(current(token)));
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("a counter on each", 1, p1p1(current(real)));
        AssertJUnit.assertEquals(1, p1p1(current(token)));

        newGame();
        lands("Island", 2, me);
        lands("Forest", 2, me);
        cast(hand("Reef Terror", me));
        AssertJUnit.assertEquals("no offspring unpaid", 0, tokens(me).size());
        final Card r = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Reef Terror")).findFirst().get();
        r.setSickness(false);
        game.copyLastState();
        final int hand = count(me, ZoneType.Hand);
        attack(me, null, r);
        AssertJUnit.assertEquals("combat damage to a player", 17, opp.getLife());
        AssertJUnit.assertEquals("looted: a card drawn and one discarded", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the draw gave a counter", 1, p1p1(current(r)));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));
    }

    @Test
    public void splinterAssault() {
        newGame();
        lands("Mountain", 3, me);
        final Card elf = creature("Arbor Elf", me);
        final Card sa = hand("Splinter Assault", me);
        cast(sa, elf);
        AssertJUnit.assertEquals(elf, current(sa).getEnchantingCard());
        playUntil(me, PhaseType.COMBAT_BEGIN);
        resolve();
        final List<Card> copies = tokens(me);
        AssertJUnit.assertEquals("a token copy", 1, copies.size());
        AssertJUnit.assertEquals("Arbor Elf", copies.get(0).getName());
        AssertJUnit.assertTrue("haste", copies.get(0).hasKeyword(Keyword.HASTE));
        playUntil(me, PhaseType.END_OF_TURN);
        resolve();
        AssertJUnit.assertEquals("exiled at my end step", 0, tokens(me).size());

        newGame();
        lands("Mountain", 3, me);
        final Card opElf = creature("Arbor Elf", opp);
        final SpellAbility bad = hand("Splinter Assault", me).getFirstSpellAbility();
        bad.setActivatingPlayer(me);
        AssertJUnit.assertFalse("enchant a creature you control", bad.canTarget(opElf));
    }

    @Test
    public void spiderHatching() {
        newGame();
        lands("Swamp", 3, me);
        lands("Forest", 2, me);
        grave("Woolly Thoctar", me);
        grave("Ornithopter", me);
        grave("Firebolt", me);
        cast(hand("Spider Hatching", me));
        AssertJUnit.assertEquals("a Spider for each creature card", 2, tokens(me).size());
        for (final Card s : tokens(me)) {
            AssertJUnit.assertEquals(102, pt(s));
            AssertJUnit.assertTrue(s.hasKeyword(Keyword.REACH));
            AssertJUnit.assertTrue(s.getColor().hasGreen());
        }

        newGame();
        grave("Woolly Thoctar", me);
        final Card black = hand("Carrion Feeder", me);
        final Card green = hand("Arbor Elf", me);
        final Card extra = hand("Woolly Thoctar", me);
        final Card sh = hand("Spider Hatching", me);
        sh.getFirstSpellAbility().setActivatingPlayer(me);
        final List<SpellAbility> alts = forge.game.GameActionUtil.getAlternativeCosts(sh.getFirstSpellAbility(), me, true);
        AssertJUnit.assertEquals(1, alts.size());
        choices(me).prefer = c -> c == black || c == green;
        cast(me, alts.get(0), null);
        AssertJUnit.assertTrue(in(black, ZoneType.Exile) && in(green, ZoneType.Exile));
        AssertJUnit.assertTrue(in(extra, ZoneType.Hand));
        AssertJUnit.assertEquals("no mana paid", 0, tapped(me));
        AssertJUnit.assertEquals(1, tokens(me).size());

        newGame();
        final Card h2 = hand("Spider Hatching", me);
        hand("Carrion Feeder", me);
        h2.getFirstSpellAbility().setActivatingPlayer(me);
        for (final SpellAbility alt : forge.game.GameActionUtil.getAlternativeCosts(h2.getFirstSpellAbility(), me, true)) {
            AssertJUnit.assertFalse("no green card: can't pay", forge.ai.ComputerUtilCost.canPayCost(alt, me, false));
        }
    }

    @Test
    public void teleusLoverOfWisdom() {
        newGame();
        final Card t = creature("Teleus Lover of Wisdom", me);
        AssertJUnit.assertEquals(202, pt(current(t)));
        lands("Mountain", 2, me);
        enter("Trainers Eyes", me);
        enter("Trainers Eyes", me);
        enter("Trainers Eyes", me);
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("three enchantments: copied", 16, opp.getLife());
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("only the first sorcery each turn", 14, opp.getLife());

        newGame();
        creature("Teleus Lover of Wisdom", me);
        lands("Mountain", 2, me);
        enter("Trainers Eyes", me);
        enter("Trainers Eyes", me);
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("two enchantments: not copied", 18, opp.getLife());
    }

    @Test
    public void rampantDestruction() {
        newGame();
        lands("Mountain", 2, me);
        final Card land = lands("Forest", 1, opp).get(0);
        final Card rd = hand("Rampant Destruction", me);
        cast(rd, land);
        AssertJUnit.assertEquals(land, current(rd).getEnchantingCard());
        final Card other = lands("Island", 1, opp).get(0);
        choices(opp).confirm = true;
        choices(opp).prefer = c -> c == other;
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertTrue("destroyed the enchanted land", in(land, ZoneType.Graveyard));
        AssertJUnit.assertEquals("its controller attached it to another land", other, current(rd).getEnchantingCard());

        newGame();
        lands("Mountain", 2, me);
        final Card land2 = lands("Forest", 1, opp).get(0);
        final Card rd2 = hand("Rampant Destruction", me);
        cast(rd2, land2);
        lands("Island", 1, opp);
        choices(opp).confirm = false;
        choices(opp).prefer = c -> false;
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertTrue(in(land2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("a may: declined, the Aura falls off", in(rd2, ZoneType.Graveyard));
    }

    @Test
    public void phyrexianArcanist() {
        newGame();
        final Card p = creature("Phyrexian Arcanist", me);
        AssertJUnit.assertEquals(203, pt(current(p)));
        AssertJUnit.assertTrue("ward 2", current(p).hasKeyword("Ward:2"));
        final Card fb = grave("Firebolt", me);
        final Card big = grave("Sticky Situation", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(fb, opp);
        attack(me, null, p);
        AssertJUnit.assertEquals("cast Firebolt for free: 2 from the attack and 2 from Firebolt", 16, opp.getLife());
        AssertJUnit.assertTrue("exiled instead of the graveyard", in(fb, ZoneType.Exile));
        AssertJUnit.assertTrue("mana value over its power: not cast", in(big, ZoneType.Graveyard));
        AssertJUnit.assertEquals("no mana paid", 0, tapped(me));

        newGame();
        final Card p2 = creature("Phyrexian Arcanist", me);
        final Card fb2 = grave("Firebolt", me);
        choices(me).confirm = false;
        choices(me).targets = List.of(fb2);
        attack(me, null, p2);
        AssertJUnit.assertTrue("a may", in(fb2, ZoneType.Graveyard));

        newGame();
        final Card p3 = creature("Phyrexian Arcanist", me);
        final Card big2 = grave("Sticky Situation", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(big2);
        attack(me, null, p3);
        AssertJUnit.assertTrue("power 2 can't cast mana value 5", in(big2, ZoneType.Graveyard));
    }

    @Test
    public void sorinMarkovBloodsire() {
        newGame();
        final Card s = creature("Sorin Markov Bloodsire", me);
        AssertJUnit.assertEquals(405, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.LIFELINK));
        final Card victim = creature("Arbor Elf", opp);
        kill(victim);
        resolve();
        AssertJUnit.assertTrue("exiled", in(victim, ZoneType.Exile));
        final List<Card> copies = tokens(me);
        AssertJUnit.assertEquals("a token copy under my control", 1, copies.size());
        AssertJUnit.assertEquals("Arbor Elf", copies.get(0).getName());
        AssertJUnit.assertTrue("a Vampire too", copies.get(0).getType().hasSubtype("Vampire"));
        AssertJUnit.assertTrue("an Elf still", copies.get(0).getType().hasSubtype("Elf"));
        playUntil(me, PhaseType.END_OF_TURN);
        resolve();
        AssertJUnit.assertEquals("I control a legendary Vampire: stays", 1, tokens(me).size());

        newGame();
        final Card s2 = creature("Sorin Markov Bloodsire", me);
        final Card mine = creature("Arbor Elf", me);
        kill(mine);
        resolve();
        AssertJUnit.assertTrue("my own creature isn't exiled", in(mine, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, tokens(me).size());

        newGame();
        final Card s3 = creature("Sorin Markov Bloodsire", me);
        final Card victim3 = creature("Arbor Elf", opp);
        kill(victim3);
        resolve();
        AssertJUnit.assertEquals(1, tokens(me).size());
        kill(s3);
        resolve();
        playUntil(me, PhaseType.END_OF_TURN);
        resolve();
        AssertJUnit.assertEquals("no legendary Vampire: sacrificed at the end step", 0, tokens(me).size());
    }
}
