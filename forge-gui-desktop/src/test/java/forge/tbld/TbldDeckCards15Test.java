package forge.tbld;

import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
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
 * Placeholder cards, fifteenth batch (unused cards of every colour, Mina and Denn Wildborn to Pall of Death):
 * each card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards15Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Mina and Denn Wildborn",
            "Mindcrank",
            "Mindscape",
            "Mistfire Disciple",
            "Mistress of Moonlight",
            "Mogiss Chosen",
            "Moira Agent of the Fates",
            "Moldering Corpus",
            "Moltensteel Hellkite",
            "Moss Diamond",
            "Mox Amber",
            "Myr Winnower",
            "Necropouncer",
            "Nezumi Bandit",
            "Night Call",
            "Nightveil Aristocrat",
            "Nightveil Transmutation",
            "Nippy Breeze",
            "Noxious River",
            "Nurturing Herbalist",
            "Official Bribe",
            "Oracles Wand",
            "Ordruun Mentor",
            "Oust from the Vault",
            "Outback Mesa",
            "Outplay",
            "Overclock",
            "Pall of Death",
            "Palladium Myr",
            "Parasitic Contortion",
            "Parched Coulee",
            "Patrol Walker",
            "Penetrator Tank",
            "Pernicious One",
            "Peruse",
            "Petrified Field",
            "Presence of Evil",
            "Prickly Gulch",
            "Primal Challenge",
            "Primeval Tar Pit",
            "Prismite",
            "Prodigious Hellcrab",
            "Psionic Ploy",
            "Psychic Assault",
            "Pump It Up",
            "Puncture",
            "Puresight Merrow",
            "Purge the Profane",
            "Putrid Crony",
            "Quell the Fierce");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private int landCount(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count();
    }

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private static boolean canTargetSpell(final Card spell, final Player p, final SpellAbility target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canTargetSpellAbility(target);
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

    private boolean canPay(final SpellAbility sa) {
        sa.setActivatingPlayer(sa.getHostCard().getController());
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, sa.getHostCard().getController(), 0, false);
    }

    private String produces(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
    }

    private int[] watchSurveil() {
        final int[] n = new int[2];
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onSurveil(final forge.game.event.GameEventSurveil e) {
                n[0]++;
                n[1] = e.toLibrary() + e.toGraveyard();
            }
        });
        return n;
    }

    // ---- tests ----------------------------------------------------------------------------------------------

    @Test
    public void minaAndDennWildborn() {
        newGame();
        me.setLandsPlayedThisTurn(1);
        AssertJUnit.assertFalse("one land a turn", me.canPlayLand(hand("Island", me), false, null));
        final Card m = creature("Mina and Denn Wildborn", me);
        AssertJUnit.assertEquals(404, pt(current(m)));
        AssertJUnit.assertTrue("an additional land", me.canPlayLand(hand("Island", me), false, null));
        me.setLandsPlayedThisTurn(2);
        AssertJUnit.assertFalse("only one additional land", me.canPlayLand(hand("Island", me), false, null));

        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card m2 = creature("Mina and Denn Wildborn", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.TRAMPLE));
        activate(m2, "gains trample", elf);
        AssertJUnit.assertTrue("target creature gains trample", current(elf).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertFalse(current(m2).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("returned a land to its owner's hand", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, landCount(me));

        // a creature that isn't attacking can be the target
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card m3 = creature("Mina and Denn Wildborn", me);
        final Card theirs = creature("Arbor Elf", opp);
        activate(m3, "gains trample", theirs);
        AssertJUnit.assertTrue("any creature", current(theirs).hasKeyword(Keyword.TRAMPLE));
    }

    @Test
    public void mindcrank() {
        newGame();
        final Card c = creature("Mindcrank", me);
        final Card src = creature("Woolly Thoctar", me);
        damage(src, opp, 2, false);
        AssertJUnit.assertEquals("not activated: nothing milled", 10, count(opp, ZoneType.Library));
        activate(c, "Whenever target opponent loses life", opp);
        damage(src, opp, 2, false);
        AssertJUnit.assertEquals("2 life lost: six cards", 4, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(6, count(opp, ZoneType.Graveyard));
        damage(src, me, 1, false);
        AssertJUnit.assertEquals("only the target opponent", 10, count(me, ZoneType.Library));
        damage(src, opp, 1, false);
        AssertJUnit.assertEquals("every time this turn", 1, count(opp, ZoneType.Library));
        playUntil(opp, PhaseType.MAIN1);
        final int lib = count(opp, ZoneType.Library);
        damage(src, opp, 1, false);
        AssertJUnit.assertEquals("only this turn", lib, count(opp, ZoneType.Library));
    }

    @Test
    public void mindscape() {
        newGame();
        final Card l = enter("Mindscape", me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        AssertJUnit.assertEquals("each player draws", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
        AssertJUnit.assertTrue("no maximum hand size", me.isUnlimitedHandSize());
        AssertJUnit.assertFalse(opp.isUnlimitedHandSize());
        AssertJUnit.assertTrue(produces(l), produces(l).contains("Any"));
        current(l).setTapped(false);
        mana(l, "Add one mana");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
    }

    @Test
    public void mistfireDisciple() {
        newGame();
        lands("Forest", 3, me);
        final Card d = creature("Mistfire Disciple", me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).modes.add("gets +1/+1");
        cast(hand("Giant Growth", me), elf);
        AssertJUnit.assertEquals("the Disciple gets +1/+1", 303, pt(current(d)));
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.FLYING));

        newGame();
        lands("Forest", 3, me);
        final Card d2 = creature("Mistfire Disciple", me);
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).modes.add("gains flying");
        choices(me).targets = List.of(elf2);
        cast(hand("Giant Growth", me), elf2);
        AssertJUnit.assertTrue("target creature gains flying", current(elf2).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(202, pt(current(d2)));

        // a creature spell doesn't trigger it
        newGame();
        lands("Forest", 3, me);
        final Card d3 = creature("Mistfire Disciple", me);
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertEquals(202, pt(current(d3)));
    }

    @Test
    public void mistressOfMoonlight() {
        newGame();
        lands("Swamp", 4, me);
        final Card m = creature("Mistress of Moonlight", me);
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.LIFELINK));
        activate(m, "loses 2 life", opp);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertEquals("3B", 4, tapped(me));
    }

    @Test
    public void mogissChosen() {
        newGame();
        final Card m = creature("Mogiss Chosen", me);
        AssertJUnit.assertEquals(505, pt(current(m)));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.HASTE));
        final Card blocker = creature("Ornithopter", opp);
        final Combat none = new Combat(me);
        none.addAttacker(current(m), opp);
        AssertJUnit.assertNotNull("must be blocked if able", CombatUtil.validateBlocks(none, opp));
        final Combat blocked = new Combat(me);
        blocked.addAttacker(current(m), opp);
        blocked.addBlocker(current(m), current(blocker));
        AssertJUnit.assertNull(CombatUtil.validateBlocks(blocked, opp));
    }

    @Test
    public void moiraAgentOfTheFates() {
        newGame();
        lands("Forest", 2, me);
        final Card moira = creature("Moira Agent of the Fates", me);
        final Card feeder = creature("Arbor Elf", opp);
        choices(me).modes.add("sacrifices a creature");
        cast(hand("Giant Growth", me), moira);
        AssertJUnit.assertTrue("each opponent sacrificed a creature", in(feeder, ZoneType.Graveyard));
        AssertJUnit.assertEquals(505, pt(current(moira)));

        newGame();
        lands("Forest", 2, me);
        final Card moira2 = creature("Moira Agent of the Fates", me);
        final Card elf = creature("Arbor Elf", opp);
        hand("Ornithopter", opp);
        choices(me).modes.add("discards a card");
        cast(hand("Giant Growth", me), moira2);
        AssertJUnit.assertEquals("each opponent discards a card", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(elf, ZoneType.Battlefield));

        // only a spell that targets her
        newGame();
        lands("Forest", 2, me);
        creature("Moira Agent of the Fates", me);
        final Card other = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        choices(me).modes.add("sacrifices a creature");
        cast(hand("Giant Growth", me), other);
        AssertJUnit.assertTrue("no trigger", in(theirs, ZoneType.Battlefield));
    }

    @Test
    public void molderingCorpus() {
        newGame();
        lands("Swamp", 1, me);
        final Card l = enter("Moldering Corpus", me);
        AssertJUnit.assertFalse("it doesn't enter tapped", current(l).isTapped());
        final long stun = me.getCardsIn(ZoneType.Battlefield).stream().mapToInt(c -> c.getCounters(CounterEnumType.STUN)).sum();
        AssertJUnit.assertEquals("a stun counter on a land I control", 1, stun);
        AssertJUnit.assertTrue(produces(l), produces(l).contains("B") && produces(l).contains("G"));
        AssertJUnit.assertTrue(current(l).getType().hasSubtype("Swamp") && current(l).getType().hasSubtype("Forest"));

        newGame();
        final Card c = hand("Moldering Corpus", me);
        hand("Arbor Elf", opp);
        activate(c, "Look at target", opp);
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
    }

    @Test
    public void moltensteelHellkite() {
        newGame();
        lands("Island", 4, me);
        final Card h = hand("Moltensteel Hellkite", me);
        cast(h);
        AssertJUnit.assertTrue(in(h, ZoneType.Battlefield));
        AssertJUnit.assertEquals("two Phyrexian shards paid with 2 life each", 16, me.getLife());
        AssertJUnit.assertEquals(403, pt(current(h)));
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(h).getType().hasSubtype("Phyrexian") && current(h).getType().hasSubtype("Dragon"));

        newGame();
        lands("Mountain", 1, me);
        lands("Island", 1, me);
        final Card h2 = creature("Moltensteel Hellkite", me);
        activate(h2, "+3/+0");
        AssertJUnit.assertEquals(703, pt(current(h2)));
        AssertJUnit.assertEquals("1 and R paid with mana, not life", 20, me.getLife());
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void mossDiamond() {
        newGame();
        lands("Forest", 2, me);
        final Card d = enter("Moss Diamond", me);
        AssertJUnit.assertTrue("enters tapped", current(d).isTapped());
        AssertJUnit.assertEquals("sacrificed a land", 1, landCount(me));
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.INDESTRUCTIBLE));
        current(d).setTapped(false);
        mana(d, "Add GG");
        AssertJUnit.assertEquals(2, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.GREEN));
    }

    @Test
    public void moxAmber() {
        newGame();
        final Card m = creature("Mox Amber", me);
        final SpellAbility sa = current(m).getManaAbilities().get(0);
        sa.setActivatingPlayer(me);
        forge.ai.ComputerUtil.playNoStack(me, sa, game, true);
        AssertJUnit.assertEquals("no legendary creature: no mana", 0, me.getManaPool().totalMana());
        untapAll(me);
        creature("Moira Agent of the Fates", me);
        creature("Woolly Thoctar", me);
        mana(m, null);
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("black, from Moira", 1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLACK));

        newGame();
        final Card m2 = creature("Mox Amber", me);
        creature("Arbor Elf", me);
        final SpellAbility s2 = current(m2).getManaAbilities().get(0);
        s2.setActivatingPlayer(me);
        final int before = me.getManaPool().totalMana();
        forge.ai.ComputerUtil.playNoStack(me, s2, game, true);
        AssertJUnit.assertEquals("a non-legendary creature gives nothing", before, me.getManaPool().totalMana());
    }

    @Test
    public void myrWinnower() {
        newGame();
        final Card w = creature("Myr Winnower", me);
        final Card orn = creature("Ornithopter", me);
        choices(me).confirm = true;
        activate(w, "Put a +1/+1");
        AssertJUnit.assertEquals("the ability, and the sacrifice", 2, p1p1(current(w)));
        AssertJUnit.assertTrue("sacrificed the other artifact", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(w, ZoneType.Battlefield));

        newGame();
        final Card w2 = creature("Myr Winnower", me);
        final Card orn2 = creature("Ornithopter", me);
        choices(me).confirm = false;
        activate(w2, "Put a +1/+1");
        AssertJUnit.assertEquals("declined the sacrifice", 1, p1p1(current(w2)));
        AssertJUnit.assertTrue(in(orn2, ZoneType.Battlefield));

        // activate only during your turn (unlike sorcery speed, usable with the stack not empty)
        newGame();
        final Card w3 = creature("Myr Winnower", me);
        SpellAbility ab = ability(current(w3), "Put a +1/+1");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertTrue("my turn", ab.canPlay());
        oppCasts("Ornithopter");
        AssertJUnit.assertTrue("still my turn, stack not empty", ab.canPlay());
        // not on the opponent's turn
        playUntil(opp, PhaseType.MAIN1);
        ab = ability(current(w3), "Put a +1/+1");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not on the opponent's turn", ab.canPlay());
    }

    @Test
    public void necropouncer() {
        newGame();
        final Card n = enter("Necropouncer", me);
        AssertJUnit.assertEquals("a Germ token", 1, tokens(me).size());
        final Card germ = tokens(me).get(0);
        AssertJUnit.assertEquals(0, germ.getBaseToughness());
        AssertJUnit.assertTrue("attached to the Germ", current(germ).getEquippedBy().contains(current(n)));
        AssertJUnit.assertEquals("0/0 Germ gets +3/+1", 301, pt(current(germ)));
        AssertJUnit.assertTrue(current(germ).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(current(germ).getType().hasSubtype("Germ"));
        AssertJUnit.assertTrue(current(germ).getColor().hasBlack());

        lands("Island", 1, me);
        final Card elf = creature("Arbor Elf", me);
        activate(n, "Equip", elf);
        AssertJUnit.assertEquals("equip 1", 1, tapped(me));
        AssertJUnit.assertEquals(402, pt(current(elf)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("the Germ is 0/0 again and died", tokens(me).isEmpty());
    }

    @Test
    public void nezumiBandit() {
        newGame();
        final Card b = creature("Nezumi Bandit", me);
        AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.SKULK));
        final Card big = creature("Woolly Thoctar", opp);
        final Card small = creature("Ornithopter", opp);
        AssertJUnit.assertFalse("greater power can't block", CombatUtil.canBlock(current(b), current(big)));
        AssertJUnit.assertTrue("lesser power can", CombatUtil.canBlock(current(b), current(small)));

        newGame();
        final Card b2 = creature("Nezumi Bandit", me);
        choices(me).modes.add("Draw a card");
        kill(b2);
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("and lost 1 life", 19, me.getLife());

        newGame();
        final Card b3 = creature("Nezumi Bandit", me);
        hand("Ornithopter", opp);
        choices(me).modes.add("discards a card");
        choices(me).targets = List.of(opp);
        kill(b3);
        AssertJUnit.assertEquals("target player discarded", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void nightCall() {
        newGame();
        lands("Swamp", 2, me);
        lands("Mountain", 1, me);
        final Card dead = grave("Woolly Thoctar", me);
        final Card other = grave("Arbor Elf", opp);
        cast(hand("Night Call", me), dead);
        AssertJUnit.assertTrue(in(dead, ZoneType.Battlefield));
        final Card back = current(dead);
        AssertJUnit.assertEquals("two time counters", 2, back.getCounters(CounterEnumType.TIME));
        AssertJUnit.assertTrue(back.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(back.hasKeyword(Keyword.VANISHING));
        AssertJUnit.assertTrue("not their graveyard card", in(other, ZoneType.Graveyard));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("at my upkeep a counter comes off", 1, current(dead).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertTrue(in(dead, ZoneType.Battlefield));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("the last one is removed: sacrificed", in(dead, ZoneType.Graveyard));
    }

    @Test
    public void nightveilAristocrat() {
        newGame();
        final Card a = creature("Nightveil Aristocrat", me);
        AssertJUnit.assertTrue(current(a).hasFlashSupertype());
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(202, pt(current(a)));
        final int[] sv = watchSurveil();
        choices(me).modes.add("Surveil 1");
        kill(creature("Arbor Elf", opp));
        AssertJUnit.assertEquals("surveil 1", 1, sv[0]);
        AssertJUnit.assertEquals(1, sv[1]);
        AssertJUnit.assertEquals(20, opp.getLife());

        newGame();
        creature("Nightveil Aristocrat", me);
        choices(me).modes.add("loses 1 life");
        kill(creature("Arbor Elf", me));
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals(21, me.getLife());

        // itself dying doesn't trigger it
        newGame();
        final Card a2 = creature("Nightveil Aristocrat", me);
        choices(me).modes.add("loses 1 life");
        kill(a2);
        AssertJUnit.assertEquals(20, opp.getLife());

        // transmute BB
        newGame();
        lands("Swamp", 2, me);
        library(me, "Nightveil Aristocrat");
        choices(me).prefer = c -> true;
        final Card h = hand("Nightveil Aristocrat", me);
        activate(h, "Transmute");
        AssertJUnit.assertTrue("exiled from the hand", in(h, ZoneType.Exile));
        AssertJUnit.assertEquals("found a card with mana value 4", 1, countNamed(me, ZoneType.Hand, "Nightveil Aristocrat"));
    }

    @Test
    public void nightveilTransmutation() {
        newGame();
        lands("Swamp", 1, me);
        final Card give = hand("Arbor Elf", me);
        library(me, "Woolly Thoctar", "Arbor Elf", "Ornithopter");
        choices(me).prefer = c -> c != give ? named(c, "Arbor Elf") : true;
        cast(hand("Nightveil Transmutation", me));
        AssertJUnit.assertTrue("exiled the card from my hand", in(give, ZoneType.Exile));
        AssertJUnit.assertEquals("found a card with the same mana value", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        // with an empty hand, nothing is found
        newGame();
        lands("Swamp", 1, me);
        library(me, "Arbor Elf");
        choices(me).prefer = c -> true;
        cast(hand("Nightveil Transmutation", me));
        AssertJUnit.assertEquals("no card exiled: no search", 0, count(me, ZoneType.Hand));

        // flashback UB
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card t = grave("Nightveil Transmutation", me);
        hand("Ornithopter", me);
        library(me, "Ornithopter");
        choices(me).prefer = c -> true;
        cast(me, alternative(t, SpellAbility::isFlashback), targeting());
        AssertJUnit.assertTrue("exiled after flashback", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals("found the other Ornithopter", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void nippyBreeze() {
        newGame();
        lands("Island", 1, me);
        lands("Forest", 3, opp);
        final SpellAbility elf = oppCasts("Arbor Elf");
        choices(opp).payUnless = false;
        cast(hand("Nippy Breeze", me), elf);
        AssertJUnit.assertTrue("countered unless it pays 1", countered(elf));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 1, me);
        lands("Forest", 3, opp);
        final SpellAbility elf2 = oppCasts("Arbor Elf");
        choices(opp).payUnless = true;
        cast(hand("Nippy Breeze", me), elf2);
        AssertJUnit.assertFalse("it paid", countered(elf2));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 1, me);
        lands("Forest", 3, opp);
        final SpellAbility orn = oppCasts("Ornithopter");
        AssertJUnit.assertFalse("red or green spells only", canTargetSpell(hand("Nippy Breeze", me), me, orn));
        resolve();
    }

    @Test
    public void noxiousRiver() {
        newGame();
        choices(me).modes.add("stun counters");
        final Card r = enter("Noxious River", me);
        AssertJUnit.assertEquals("two stun counters", 2, current(r).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertTrue(produces(r), produces(r).contains("U") && produces(r).contains("B"));
        AssertJUnit.assertTrue(current(r).getType().hasSubtype("Island") && current(r).getType().hasSubtype("Swamp"));

        newGame();
        choices(me).modes.add("Lose 5 life");
        final Card r2 = enter("Noxious River", me);
        AssertJUnit.assertEquals(0, current(r2).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertEquals(15, me.getLife());

        newGame();
        final Card c = hand("Noxious River", me);
        activate(c, "Gain 2 life");
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    @Test
    public void nurturingHerbalist() {
        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", opp);
        final Card c = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(a, b);
        final Card h = enter("Nurturing Herbalist", me);
        AssertJUnit.assertEquals(102, pt(current(h)));
        AssertJUnit.assertEquals(1, p1p1(current(a)));
        AssertJUnit.assertEquals("any other creature, an opponent's too", 1, p1p1(current(b)));
        AssertJUnit.assertEquals("up to two", 0, p1p1(current(c)));
        AssertJUnit.assertEquals("not itself", 0, p1p1(current(h)));

        newGame();
        final Card d = creature("Arbor Elf", me);
        choices(me).targets = List.of(d);
        final Card h2 = enter("Nurturing Herbalist", me);
        AssertJUnit.assertEquals("up to two: one is fine", 1, p1p1(current(d)));
        AssertJUnit.assertEquals(0, p1p1(current(h2)));
    }

    @Test
    public void officialBribe() {
        newGame();
        lands("Plains", 1, me);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Official Bribe", me), t);
        AssertJUnit.assertTrue("exiled", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals("its controller gets two Treasure tokens", 2,
                tokens(opp).stream().filter(x -> x.getType().hasSubtype("Treasure")).count());
        AssertJUnit.assertEquals(0, tokens(me).size());

        newGame();
        lands("Plains", 1, me);
        final Card mine = creature("Woolly Thoctar", me);
        cast(hand("Official Bribe", me), mine);
        AssertJUnit.assertEquals("my own creature: I get them", 2, tokens(me).size());
        AssertJUnit.assertEquals(0, tokens(opp).size());
    }

    @Test
    public void oraclesWand() {
        newGame();
        final Card w = creature("Oracles Wand", me);
        final Card elf = creature("Arbor Elf", opp);
        activate(w, "Return target", elf);
        AssertJUnit.assertTrue("returned to its owner's hand", in(elf, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(w, ZoneType.Graveyard));

        newGame();
        final Card w2 = creature("Oracles Wand", me);
        final Card land = lands("Island", 1, me).get(0);
        final SpellAbility ret = ability(current(w2), "Return target");
        ret.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a land can't be the target", ret.canTarget(land));

        newGame();
        lands("Island", 1, me);
        final Card w3 = creature("Oracles Wand", me);
        library(me, "Forest", "Island", "Swamp", "Plains");
        choices(me).order = List.of("Swamp", "Plains", "Island");
        choices(me).confirm = false;
        activate(w3, "Look at the top three");
        final List<Card> lib = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        AssertJUnit.assertTrue(lib.get(0) + " " + lib.get(1) + " " + lib.get(2),
                named(lib.get(0), "Island") && named(lib.get(1), "Plains") && named(lib.get(2), "Swamp") && named(lib.get(3), "Forest"));
        AssertJUnit.assertEquals("U", 1, tapped(me));
        AssertJUnit.assertTrue("the Wand stays", in(w3, ZoneType.Battlefield));

        newGame();
        lands("Island", 1, me);
        final Card w4 = creature("Oracles Wand", me);
        final SpellAbility look = ability(current(w4), "Look at the top three");
        look.setActivatingPlayer(me);
        AssertJUnit.assertTrue(look.canPlay());
        oppCasts("Ornithopter");
        AssertJUnit.assertFalse("not at flash speed", look.canPlay());
    }

    @Test
    public void ordruunMentor() {
        newGame();
        final Card m = creature("Ordruun Mentor", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals(302, pt(current(m)));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.MENTOR));
        choices(me).targets = List.of(elf);
        attack(me, null, m, elf);
        AssertJUnit.assertEquals("mentor: counter on the lesser power attacker", 1, p1p1(current(elf)));
        AssertJUnit.assertTrue("whenever you attack: first strike", current(elf).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertFalse(current(m).hasKeyword(Keyword.FIRST_STRIKE));

        newGame();
        final Card m2 = creature("Ordruun Mentor", me);
        choices(me).targets = List.of(m2);
        attack(me, null, m2);
        AssertJUnit.assertTrue("attacking alone: it can target itself", current(m2).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals(0, p1p1(current(m2)));
    }

    @Test
    public void oustFromTheVault() {
        newGame();
        lands("Island", 4, me);
        lands("Forest", 2, opp);
        final SpellAbility elf = oppCasts("Arbor Elf");
        cast(hand("Oust from the Vault", me), elf);
        AssertJUnit.assertTrue("countered", countered(elf));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("created a Treasure", 1, tokens(me).stream().filter(x -> x.getType().hasSubtype("Treasure")).count());

        // two Treasures instead of its mana cost
        newGame();
        addToken("c_a_treasure_sac", me);
        addToken("c_a_treasure_sac", me);
        lands("Forest", 2, opp);
        final SpellAbility elf2 = oppCasts("Arbor Elf");
        final Card oust = hand("Oust from the Vault", me);
        final SpellAbility spell = oust.getFirstSpellAbility();
        spell.setActivatingPlayer(me);
        final List<SpellAbility> alts = forge.game.GameActionUtil.getAlternativeCosts(spell, me, true);
        final SpellAbility treasures = alts.stream().filter(a -> a.getPayCosts().getTotalMana().isZero()).findFirst().get();
        cast(me, treasures, targeting(elf2));
        AssertJUnit.assertTrue("countered without mana", countered(elf2));
        AssertJUnit.assertEquals(0, tapped(me));
        AssertJUnit.assertEquals("two sacrificed, one created", 1, tokens(me).stream().filter(x -> x.getType().hasSubtype("Treasure")).count());

        // one Treasure isn't enough
        newGame();
        addToken("c_a_treasure_sac", me);
        final Card oust2 = hand("Oust from the Vault", me);
        oust2.getFirstSpellAbility().setActivatingPlayer(me);
        for (final SpellAbility alt : forge.game.GameActionUtil.getAlternativeCosts(oust2.getFirstSpellAbility(), me, true)) {
            if (alt.getPayCosts().getTotalMana().isZero()) {
                AssertJUnit.assertFalse("one Treasure isn't enough", forge.ai.ComputerUtilCost.canPayCost(alt, me, false));
            }
        }

        // nonartifact spells only
        newGame();
        lands("Island", 4, me);
        lands("Forest", 2, opp);
        final SpellAbility orn = oppCasts("Ornithopter");
        AssertJUnit.assertFalse(canTargetSpell(hand("Oust from the Vault", me), me, orn));
        resolve();
    }

    @Test
    public void outbackMesa() {
        newGame();
        lands("Island", 2, me);
        final Card l = creature("Outback Mesa", me);
        mana(l, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        untapAll(me);
        final SpellAbility sa = current(l).getManaAbilities().stream().filter(m -> m.getDescription().contains("RGW")).findFirst().get();
        sa.setActivatingPlayer(me);
        forge.ai.ComputerUtil.playNoStack(me, sa, game, true);
        AssertJUnit.assertEquals("R, G and W", 3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.RED));
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.GREEN));
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.WHITE));
        AssertJUnit.assertEquals("paid 2 and tapped itself", 3, tapped(me));
    }

    @Test
    public void outplay() {
        newGame();
        lands("Island", 3, me);
        lands("Forest", 1, opp);
        final SpellAbility elf = oppCasts("Arbor Elf");
        choices(me).modes.add("Counter target spell");
        cast(hand("Outplay", me), elf);
        AssertJUnit.assertTrue("countered", countered(elf));
        AssertJUnit.assertEquals(0, tokens(me).size());

        newGame();
        lands("Island", 3, me);
        lands("Forest", 1, opp);
        final SpellAbility elf2 = oppCasts("Arbor Elf");
        choices(me).modes.add("Copy target spell");
        cast(hand("Outplay", me), elf2);
        AssertJUnit.assertFalse("not countered", countered(elf2));
        AssertJUnit.assertEquals("I got a copy, which is a token", 1, tokens(me).stream().filter(x -> named(x, "Arbor Elf")).count());
        AssertJUnit.assertEquals("and they got theirs", 1, countNamed(opp, ZoneType.Battlefield, "Arbor Elf"));

        // entwine 3
        newGame();
        lands("Island", 6, me);
        lands("Forest", 1, opp);
        final SpellAbility elf3 = oppCasts("Arbor Elf");
        cast(me, withOptionalCosts(hand("Outplay", me)), targeting(elf3, elf3));
        AssertJUnit.assertTrue("countered", countered(elf3));
        AssertJUnit.assertEquals("and copied", 1, tokens(me).stream().filter(x -> named(x, "Arbor Elf")).count());
        AssertJUnit.assertEquals("1UU and 3", 6, tapped(me));
    }

    @Test
    public void overclock() {
        newGame();
        lands("Island", 6, me);
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        final int turn = game.getPhaseHandler().getTurn();
        final Card o = hand("Overclock", me);
        AssertJUnit.assertTrue("affinity for artifacts: 6UU less two", canPay(o.getFirstSpellAbility()));
        cast(o, me);
        AssertJUnit.assertTrue(in(o, ZoneType.Graveyard));
        AssertJUnit.assertEquals(6, tapped(me));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my extra turn comes next", turn + 1, game.getPhaseHandler().getTurn());

        newGame();
        lands("Island", 6, me);
        creature("Ornithopter", me);
        AssertJUnit.assertFalse("one artifact is not enough", canPay(hand("Overclock", me).getFirstSpellAbility()));

        newGame();
        lands("Island", 8, me);
        final int turn2 = game.getPhaseHandler().getTurn();
        cast(hand("Overclock", me), opp);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(turn2 + 1, game.getPhaseHandler().getTurn());
        AssertJUnit.assertTrue("the target player takes it", game.getPhaseHandler().isPlayerTurn(opp));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("a second turn in a row for them", turn2 + 2, game.getPhaseHandler().getTurn());
        AssertJUnit.assertTrue(game.getPhaseHandler().isPlayerTurn(opp));
    }

    @Test
    public void palladiumMyr() {
        newGame();
        final Card m = creature("Palladium Myr", me);
        mana(m, "Add CC");
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(202, pt(current(m)));

        newGame();
        lands("Island", 2, me);
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        AssertJUnit.assertFalse("two artifacts: costs 3", canPay(hand("Palladium Myr", me).getFirstSpellAbility()));
        creature("Ornithopter", me);
        final Card c = hand("Palladium Myr", me);
        AssertJUnit.assertTrue("metalcraft: costs 2", canPay(c.getFirstSpellAbility()));
        cast(c);
        AssertJUnit.assertTrue(in(c, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void parasiticContortion() {
        newGame();
        final Card p = creature("Parasitic Contortion", me);
        final Card src = creature("Woolly Thoctar", me);
        damage(src, opp, 3, false);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals("I gain that much", 23, me.getLife());
        damage(src, me, 2, false);
        AssertJUnit.assertEquals("only when an opponent loses life", 21, me.getLife());
        AssertJUnit.assertEquals(17, opp.getLife());

        newGame();
        lands("Swamp", 1, me);
        final Card p2 = creature("Parasitic Contortion", me);
        activate(p2, "Draw a card");
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("pay 2 life", 18, me.getLife());
        AssertJUnit.assertEquals("B", 1, tapped(me));
    }

    @Test
    public void parchedCoulee() {
        newGame();
        final Card l = enter("Parched Coulee", me);
        AssertJUnit.assertTrue("no basic-typed lands: tapped", current(l).isTapped());
        AssertJUnit.assertEquals("no life gained when it enters", 20, me.getLife());
        AssertJUnit.assertTrue(produces(l), produces(l).contains("U") && produces(l).contains("R"));

        newGame();
        lands("Island", 1, me);
        final Card l1 = enter("Parched Coulee", me);
        AssertJUnit.assertTrue("one basic-typed land: tapped", current(l1).isTapped());

        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        final Card l2 = enter("Parched Coulee", me);
        AssertJUnit.assertFalse("two basic-typed lands: untapped", current(l2).isTapped());
        AssertJUnit.assertEquals(20, me.getLife());
        activate(current(l2), "Gain 2 life");
        AssertJUnit.assertEquals("T, Sacrifice this: Gain 2 life", 22, me.getLife());
        AssertJUnit.assertTrue("sacrificed", in(l2, ZoneType.Graveyard));
    }

    @Test
    public void patrolWalker() {
        newGame();
        final Card w = enter("Patrol Walker", me);
        AssertJUnit.assertFalse("a Vehicle is no creature until crewed", current(w).isCreature());
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.VIGILANCE));
        final Card big = creature("Woolly Thoctar", me);
        activate(w, "Crew");
        AssertJUnit.assertTrue(current(w).isCreature());
        AssertJUnit.assertEquals(403, pt(current(w)));
        AssertJUnit.assertTrue("Woolly crewed it", current(big).isTapped());

        newGame();
        final Card w2 = enter("Patrol Walker", me);
        creature("Arbor Elf", me);
        creature("Arbor Elf", me);
        final SpellAbility crew = ability(current(w2), "Crew");
        crew.setActivatingPlayer(me);
        AssertJUnit.assertFalse("two power isn't crew 3", forge.ai.ComputerUtilCost.canPayCost(crew, me, false));

        // whenever this attacks or blocks, draw a card, then discard a card
        newGame();
        final Card wa = enter("Patrol Walker", me);
        creature("Woolly Thoctar", me);
        activate(wa, "Crew");
        current(wa).setSickness(false);
        library(me, "Ornithopter");
        choices(me).prefer = c -> named(c, "Ornithopter");
        final int drawn = me.getNumDrawnThisTurn();
        attack(me, null, current(wa));
        AssertJUnit.assertEquals("attacking looted: drew one", drawn + 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("then discarded the drawn card", 1, countNamed(me, ZoneType.Graveyard, "Ornithopter"));
    }

    @Test
    public void penetratorTank() {
        newGame();
        final Card t = creature("Penetrator Tank", me);
        creature("Woolly Thoctar", me);
        activate(t, "Crew");
        AssertJUnit.assertEquals(303, pt(current(t)));
        AssertJUnit.assertTrue("a creature with power 2 or less can't block it",
                !CombatUtil.canBlock(current(t), creature("Arbor Elf", opp)));
        AssertJUnit.assertFalse("power 2 can't block it either", CombatUtil.canBlock(current(t), creature("Mistfire Disciple", opp)));
        AssertJUnit.assertTrue("power 3 or more can", CombatUtil.canBlock(current(t), creature("Woolly Thoctar", opp)));
        final int life = 20;
        newGame();
        final Card t2 = creature("Penetrator Tank", me);
        creature("Woolly Thoctar", me);
        activate(t2, "Crew");
        attack(me, null, t2);
        AssertJUnit.assertEquals("two +1/+1 counters when it attacks", 2, p1p1(current(t2)));
        AssertJUnit.assertEquals("5/5, unblocked", life - 5, opp.getLife());
        AssertJUnit.assertEquals(505, pt(current(t2)));
    }

    @Test
    public void perniciousOne() {
        newGame();
        final Card p = creature("Pernicious One", me);
        AssertJUnit.assertEquals(503, pt(current(p)));
        hand("Woolly Thoctar", me);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("discarded the card", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Woolly Thoctar"));
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertFalse(current(p).isTapped());

        newGame();
        final Card p2 = creature("Pernicious One", me);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("couldn't discard: lose 1 life", 19, me.getLife());
        AssertJUnit.assertTrue("and tap it", current(p2).isTapped());
    }

    @Test
    public void peruse() {
        newGame();
        lands("Island", 2, me);
        library(me, "Swamp", "Mountain", "Forest", "Plains", "Island");
        choices(me).order = List.of("Forest", "Plains");
        choices(me).prefer = c -> named(c, "Forest") || named(c, "Plains");
        final Card p = hand("Peruse", me);
        cast(p);
        AssertJUnit.assertEquals("drew three, put two back", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(3, me.getNumDrawnThisTurn());
        AssertJUnit.assertTrue("Island, Plains and Forest... two put back on top", in(p, ZoneType.Graveyard));
        final List<Card> lib = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        AssertJUnit.assertEquals("15 minus three drawn plus two put back", 14, lib.size());
        AssertJUnit.assertTrue(lib.get(0) + " " + lib.get(1), named(lib.get(0), "Plains") && named(lib.get(1), "Forest"));

        newGame();
        lands("Island", 3, me);
        final Card f = grave("Peruse", me);
        cast(me, alternative(f, SpellAbility::isFlashback), targeting());
        AssertJUnit.assertEquals("flashback 2U", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(f, ZoneType.Exile));
    }

    @Test
    public void petrifiedField() {
        newGame();
        final Card f = creature("Petrified Field", me);
        mana(f, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());

        newGame();
        final Card f2 = creature("Petrified Field", me);
        final Card a = grave("Island", me);
        final Card b = grave("Swamp", me);
        final Card c = grave("Mountain", me);
        activate(f2, "Return up to two", a, b, c);
        AssertJUnit.assertTrue("Field exiled", in(f2, ZoneType.Exile));
        AssertJUnit.assertEquals("up to two land cards", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));

        newGame();
        final Card f3 = creature("Petrified Field", me);
        final Card d = grave("Island", me);
        final Card e = grave("Arbor Elf", me);
        final Card theirs = grave("Swamp", opp);
        activate(f3, "Return up to two", d, e, theirs);
        AssertJUnit.assertTrue("a land card in my graveyard", in(d, ZoneType.Hand));
        AssertJUnit.assertTrue("not a creature", in(e, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not theirs", in(theirs, ZoneType.Graveyard));

        newGame();
        final Card f4 = creature("Petrified Field", me);
        activate(f4, "Return up to two");
        AssertJUnit.assertTrue("up to two: zero is fine", in(f4, ZoneType.Exile));
    }

    @Test
    public void presenceOfEvil() {
        newGame();
        lands("Swamp", 5, me);
        cast(hand("Presence of Evil", me), opp);
        AssertJUnit.assertEquals(14, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());

        newGame();
        lands("Swamp", 5, me);
        cast(hand("Presence of Evil", me), me);
        AssertJUnit.assertEquals("any player", 14, me.getLife());

        newGame();
        lands("Swamp", 2, me);
        library(me, "Presence of Evil");
        choices(me).prefer = c -> true;
        final Card h = hand("Presence of Evil", me);
        activate(h, "Transmute");
        AssertJUnit.assertTrue(in(h, ZoneType.Exile));
        AssertJUnit.assertEquals("found a card with mana value 5", 1, countNamed(me, ZoneType.Hand, "Presence of Evil"));
    }

    @Test
    public void pricklyGulch() {
        newGame();
        final int[] sv = watchSurveil();
        final Card l = enter("Prickly Gulch", me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        AssertJUnit.assertEquals("surveil 1 on entering", 1, sv[0]);
        AssertJUnit.assertEquals(1, sv[1]);
        AssertJUnit.assertTrue(produces(l), produces(l).contains("B") && produces(l).contains("G"));
        current(l).setTapped(false);
        sv[0] = 0;
        lands("Swamp", 1, me);
        activate(l, "Surveil 2");
        AssertJUnit.assertTrue("sacrificed", in(l, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, sv[0]);
        AssertJUnit.assertEquals(2, sv[1]);
    }

    @Test
    public void primalChallenge() {
        newGame();
        lands("Forest", 1, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Arbor Elf", opp);
        cast(me, hand("Primal Challenge", me).getFirstSpellAbility(), targeting(mine, theirs));
        AssertJUnit.assertEquals("not kicked: power stays", 604, pt(current(mine)));
        AssertJUnit.assertEquals("it fought", 1, current(mine).getDamage());
        AssertJUnit.assertTrue(in(theirs, ZoneType.Graveyard));

        newGame();
        lands("Forest", 3, me);
        final Card mine2 = creature("Woolly Thoctar", me);
        final Card theirs2 = creature("Arbor Elf", opp);
        choices(me).number = 1;
        cast(me, hand("Primal Challenge", me).getFirstSpellAbility(), targeting(mine2, theirs2));
        AssertJUnit.assertEquals("kicked once: power doubled", 1204, pt(current(mine2)));
        AssertJUnit.assertEquals(3, tapped(me));
        AssertJUnit.assertTrue(in(theirs2, ZoneType.Graveyard));

        newGame();
        lands("Forest", 5, me);
        final Card mine3 = creature("Arbor Elf", me);
        choices(me).number = 2;
        cast(me, hand("Primal Challenge", me).getFirstSpellAbility(), targeting(mine3));
        AssertJUnit.assertEquals("kicked twice: power doubled twice (1 to 4); up to one: no fight needed", 401, pt(current(mine3)));
        AssertJUnit.assertEquals(5, tapped(me));
    }

    @Test
    public void primevalTarPit() {
        newGame();
        lands("Island", 2, me);
        final Card l = creature("Primeval Tar Pit", me);
        mana(l, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        untapAll(me);
        final SpellAbility sa = current(l).getManaAbilities().stream().filter(m -> m.getDescription().contains("BRG")).findFirst().get();
        sa.setActivatingPlayer(me);
        forge.ai.ComputerUtil.playNoStack(me, sa, game, true);
        AssertJUnit.assertEquals(3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.RED));
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.GREEN));
        AssertJUnit.assertEquals("paid 2 and tapped itself", 3, tapped(me));
    }

    @Test
    public void prismite() {
        newGame();
        final Card p = creature("Prismite", me);
        AssertJUnit.assertEquals(301, pt(current(p)));
        AssertJUnit.assertTrue(current(p).getType().hasSubtype("Golem"));
        lands("Island", 2, me);
        final SpellAbility sa = current(p).getManaAbilities().get(0);
        sa.setActivatingPlayer(me);
        sa.setXManaCostPaid(2);
        cast(me, sa, x -> { });
        AssertJUnit.assertEquals("X mana", 2, me.getManaPool().totalMana());
        final int colors = (int) java.util.stream.IntStream.range(0, 5)
                .filter(i -> me.getManaPool().getAmountOfColor((byte) (1 << i)) > 0).count();
        AssertJUnit.assertEquals("of one color", 1, colors);
        AssertJUnit.assertEquals("X paid from lands", 2, tapped(me));
        me.getManaPool().clearPool(false);
        untapAll(me);
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only once each turn", sa.canPlay());
    }

    @Test
    public void prodigiousHellcrab() {
        newGame();
        final Card h = creature("Prodigious Hellcrab", me);
        AssertJUnit.assertEquals(607, pt(current(h)));
        attack(me, null, h);
        AssertJUnit.assertEquals("each player mills seven", 3, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(3, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(7, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(7, count(opp, ZoneType.Graveyard));

        newGame();
        final Card h2 = creature("Prodigious Hellcrab", me);
        kill(h2);
        AssertJUnit.assertEquals("dies: draw a card", 1, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 2, me);
        final Card c = hand("Prodigious Hellcrab", me);
        activate(c, "Cycling");
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("cycled, not died: no second draw", 1, me.getNumDrawnThisTurn());
    }

    @Test
    public void psionicPloy() {
        newGame();
        lands("Island", 1, me);
        final int[] sv = watchSurveil();
        choices(me).modes.add("Surveil 1");
        cast(hand("Psionic Ploy", me));
        AssertJUnit.assertEquals(1, sv[0]);
        AssertJUnit.assertEquals("draw a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("no mill", 10, count(opp, ZoneType.Library));

        newGame();
        lands("Island", 1, me);
        choices(me).modes.add("mills two");
        cast(hand("Psionic Ploy", me));
        AssertJUnit.assertEquals(8, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(10 - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("draw a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("I don't mill: only the spell", 1, count(me, ZoneType.Graveyard));
    }

    @Test
    public void psychicAssault() {
        newGame();
        lands("Swamp", 1, me);
        hand("Ornithopter", opp);
        hand("Arbor Elf", opp);
        choices(opp).prefer = c -> named(c, "Arbor Elf");
        cast(hand("Psychic Assault", me), opp);
        AssertJUnit.assertEquals("they discard a card", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("of their choice", 1, countNamed(opp, ZoneType.Graveyard, "Arbor Elf"));

        newGame();
        lands("Swamp", 4, me);
        final Card p = grave("Psychic Assault", me);
        hand("Ornithopter", opp);
        hand("Ornithopter", opp);
        hand("Arbor Elf", opp);
        choices(me).cardName = "Ornithopter";
        activate(p, "Choose a card name", opp);
        AssertJUnit.assertTrue("exiled", in(p, ZoneType.Exile));
        AssertJUnit.assertEquals("all cards with that name", 0, countNamed(opp, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(2, countNamed(opp, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals(4, tapped(me));

        // only during my turn
        newGame();
        lands("Swamp", 4, me);
        final Card p2 = grave("Psychic Assault", me);
        playUntil(opp, PhaseType.MAIN1);
        final SpellAbility sa = ability(current(p2), "Choose a card name");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not on their turn", sa.canPlay());
    }

    @Test
    public void pumpItUp() {
        newGame();
        lands("Plains", 1, me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", me);
        final Card c = creature("Arbor Elf", opp);
        cast(me, hand("Pump It Up", me).getFirstSpellAbility(), targeting(a, b, c));
        AssertJUnit.assertEquals("the first spell: one target", 1, p1p1(current(a)) + p1p1(current(b)) + p1p1(current(c)));

        newGame();
        lands("Plains", 1, me);
        lands("Forest", 1, me);
        final Card a2 = creature("Arbor Elf", me);
        final Card b2 = creature("Arbor Elf", me);
        final Card c2 = creature("Arbor Elf", opp);
        cast(hand("Arbor Elf", me));
        cast(me, hand("Pump It Up", me).getFirstSpellAbility(), targeting(a2, b2, c2));
        AssertJUnit.assertEquals("the second spell: two targets", 2, p1p1(current(a2)) + p1p1(current(b2)) + p1p1(current(c2)));

        newGame();
        lands("Plains", 1, me);
        final Card a3 = creature("Arbor Elf", me);
        cast(me, hand("Pump It Up", me).getFirstSpellAbility(), targeting());
        AssertJUnit.assertEquals("up to X: zero is fine", 0, p1p1(current(a3)));
    }

    @Test
    public void puncture() {
        newGame();
        lands("Island", 4, me);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Puncture", me), t);
        AssertJUnit.assertTrue("4 damage to target creature", in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2/R 2/R paid with 4 generic", 4, tapped(me));

        newGame();
        lands("Mountain", 2, me);
        final Card t2 = creature("Woolly Thoctar", opp);
        cast(hand("Puncture", me), t2);
        AssertJUnit.assertTrue(in(t2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("or RR", 2, tapped(me));

        newGame();
        lands("Island", 3, me);
        AssertJUnit.assertFalse("three Islands can't pay 2/R 2/R", canPay(hand("Puncture", me).getFirstSpellAbility()));
    }

    @Test
    public void puresightMerrow() {
        newGame();
        lands("Plains", 2, me);
        lands("Island", 4, opp);
        final Card m = hand("Puresight Merrow", me);
        put(me, m.getFirstSpellAbility(), targeting());
        put(opp, hand("Deprive", opp).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        resolve();
        AssertJUnit.assertTrue("can't be countered", in(m, ZoneType.Battlefield));
        AssertJUnit.assertEquals(202, pt(current(m)));

        newGame();
        lands("Island", 1, me);
        lands("Plains", 1, me);
        final Card m2 = creature("Puresight Merrow", me);
        current(m2).setTapped(true);
        library(me, "Arbor Elf", "Ornithopter");
        choices(me).prefer = c -> named(c, "Ornithopter");
        activate(m2, "Scan");
        AssertJUnit.assertEquals("scan: exiled one of the top two", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertFalse("it untapped as part of the cost: Q", current(m2).isTapped());
        AssertJUnit.assertEquals("W/U", 1, tapped(me));
        AssertJUnit.assertEquals("the other went back on top", "Arbor Elf", me.getCardsIn(ZoneType.Library).get(0).getName());
    }

    @Test
    public void purgeTheProfane() {
        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        hand("Woolly Thoctar", opp);
        hand("Woolly Thoctar", opp);
        hand("Woolly Thoctar", opp);
        final Card p = hand("Purge the Profane", me);
        cast(p, opp);
        AssertJUnit.assertEquals("they discard a card", 2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("I gain 1 life", 21, me.getLife());
        AssertJUnit.assertTrue("rebound: exiled as it resolves", in(p, ZoneType.Exile));
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("they drew one, and discard one more when it is cast again at my next upkeep", 2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertTrue(in(p, ZoneType.Graveyard));

        // any player may be the target
        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        hand("Woolly Thoctar", me);
        cast(hand("Purge the Profane", me), me);
        AssertJUnit.assertEquals("I discarded", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(21, me.getLife());
    }

    @Test
    public void putridCrony() {
        newGame();
        final Card c = creature("Putrid Crony", me);
        AssertJUnit.assertEquals(102, pt(current(c)));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.DEATHTOUCH));

        newGame();
        lands("Swamp", 3, me);
        library(me, "Putrid Crony", "Woolly Thoctar");
        choices(me).prefer = x -> named(x, "Putrid Crony");
        final Card h = hand("Putrid Crony", me);
        activate(h, "cycling");
        AssertJUnit.assertTrue("discarded", in(h, ZoneType.Graveyard));
        AssertJUnit.assertEquals("fetched a Zombie card", 1, countNamed(me, ZoneType.Hand, "Putrid Crony"));
        AssertJUnit.assertEquals("and no other", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(3, tapped(me));
    }

    @Test
    public void quellTheFierce() {
        newGame();
        lands("Island", 1, me);
        lands("Forest", 4, opp);
        final SpellAbility elf = oppCasts("Arbor Elf");
        choices(opp).payUnless = false;
        cast(hand("Quell the Fierce", me), elf);
        AssertJUnit.assertTrue("countered unless it pays 2", countered(elf));

        newGame();
        lands("Island", 1, me);
        lands("Forest", 4, opp);
        final SpellAbility elf2 = oppCasts("Arbor Elf");
        choices(opp).payUnless = true;
        cast(hand("Quell the Fierce", me), elf2);
        AssertJUnit.assertFalse("it paid", countered(elf2));
        AssertJUnit.assertEquals("it paid 2 for Quell and 1 for the Elf", 3, tapped(opp));

        newGame();
        lands("Island", 1, me);
        lands("Forest", 4, opp);
        final SpellAbility orn = oppCasts("Ornithopter");
        AssertJUnit.assertFalse("red or green spells only", canTargetSpell(hand("Quell the Fierce", me), me, orn));
        resolve();
    }

    @Test
    public void pallOfDeath() {
        newGame();
        lands("Island", 2, me);
        creature("Pall of Death", me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        library(me, "Swamp", "Swamp");
        library(opp, "Woolly Thoctar", "Island");
        activate(hand("Prodigious Hellcrab", me), "Cycling");
        AssertJUnit.assertEquals("I milled two Swamps", 2, countNamed(me, ZoneType.Graveyard, "Swamp"));
        AssertJUnit.assertEquals("they milled two", 2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("-1/-1 for each of the three land cards: my creature isn't affected", 604, pt(current(mine)));
        AssertJUnit.assertEquals("an opposing creature gets -3/-3", 301, pt(current(theirs)));
    }
}
