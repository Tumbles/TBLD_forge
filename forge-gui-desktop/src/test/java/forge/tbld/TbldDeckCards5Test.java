package forge.tbld;

import forge.game.GameEntity;
import forge.game.card.Card;
import forge.game.card.CardLists;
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

import java.util.List;
import java.util.function.Predicate;

/**
 * Placeholder cards that the old decklists use most, fifth batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards5Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Perilous Myr", "Arcbound Hydra", "Exotic Habitat", "Furnace Fodder", "Mox Pyrite", "Cult Revelroom",
            "Hunters Bidding", "Sisters of Stone Death", "Active Eruptions", "Grim Revenant", "Imperial Coliseum",
            "Gobe The Slug Mossbrow", "Frothy Surf", "Majestic Vale", "Frontier Rover", "Graceful Changeling",
            "Highborn Stalker", "Minotaur Younghorn", "Myr Sire", "Mystic Monastery", "Positronic Tower",
            "Slathering Grave-Troll", "Somber Pause", "Soul Dowsing", "Thrumming Core", "Volcanic Aftershock",
            "Aetheric Generator", "Arcane Perception", "Besieged Battlements", "Capricious Idol", "Churned Waves",
            "Fresh Water", "Glen Elendra Commando", "Hammer of MatSelesnya", "Sifara Sunborn", "Astral Eye",
            "Bant Ascendancy", "Devil-Dagger Belligerent", "Inception", "Knight of Nettlerun", "Mogg Tax Collector",
            "Parasitic Sprouts", "Teesh Fair Mousemaiden", "Assassin Squad Ambush", "Atlantean Reejery",
            "Blade Projection", "Magus of the Chalice", "Thalia Elite Cathar", "Wide Open Range", "Zeal Charm",
            "Cemetery Hillock", "Haunted Tomb", "Ice Barren Harvester", "Stitch Cadaver", "Stitched Thug");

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

    private Card first(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).findFirst().orElse(null);
    }

    private static int stun(final Card c) {
        return c.getCounters(CounterEnumType.STUN);
    }

    private String produces(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
    }

    private boolean canPlay(final SpellAbility sa) {
        sa.setActivatingPlayer(sa.getHostCard().getController());
        return sa.canPlay();
    }

    private boolean canPay(final SpellAbility sa, final Player p) {
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    @Test
    public void perilousMyr() {
        newGame();
        final Card m = creature("Perilous Myr", me);
        choices(me).targets = List.of(opp);
        kill(m);
        AssertJUnit.assertEquals("2 damage to the target", 18, opp.getLife());

        newGame();
        lands("Swamp", 4, me);
        final Card m2 = creature("Perilous Myr", me);
        choices(me).targets = List.of(opp);
        final int hand = count(me, ZoneType.Hand);
        activate(m2, "Draw a card");
        AssertJUnit.assertTrue("sacrificed", in(m2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("sacrificing it also kills it", 18, opp.getLife());
        AssertJUnit.assertEquals(4, tapped(me));
    }

    @Test
    public void arcboundHydra() {
        newGame();
        lands("Swamp", 4, me);
        final Card h1 = hand("Arcbound Hydra", me);
        h1.getFirstSpellAbility().setXManaCostPaid(2);
        h1.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertFalse("2+2+3 = 7 mana without artifacts", canPay(h1.getFirstSpellAbility(), me));

        newGame();
        lands("Swamp", 5, me);
        final Card orni1 = creature("Ornithopter", me);
        final Card orni2 = creature("Ornithopter", me);
        final Card h = hand("Arcbound Hydra", me);
        h.getFirstSpellAbility().setXManaCostPaid(2);
        cast(h);
        final Card hydra = first(me, ZoneType.Battlefield, "Arcbound Hydra");
        AssertJUnit.assertNotNull("affinity: two artifacts make X=2 cost 5", hydra);
        AssertJUnit.assertEquals("enters with X counters", 2, p1p1(hydra));
        AssertJUnit.assertEquals(202, pt(hydra));
        AssertJUnit.assertEquals(5, tapped(me));
        choices(me).confirm = true;
        choices(me).targets = List.of(current(orni1));
        kill(hydra);
        AssertJUnit.assertEquals("modular: its counters go onto the artifact creature", 2, p1p1(current(orni1)));
        AssertJUnit.assertEquals(0, p1p1(current(orni2)));
    }

    @Test
    public void exoticHabitat() {
        newGame();
        library(me, "Arbor Elf");
        choices(me).prefer = called("Arbor Elf");
        final Card land = enter("Exotic Habitat", me);
        choices(me).prefer = null;
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("four time counters", 4, current(land).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("a card exiled", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue(produces(land).contains("U") && produces(land).contains("G"));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("one counter removed at my upkeep", 3, current(land).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Exile));
        current(land).setCounters(CounterEnumType.TIME, 1);
        final int hand = count(me, ZoneType.Hand);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(0, current(land).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("the exiled card is in my hand", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
    }

    @Test
    public void furnaceFodder() {
        newGame();
        lands("Mountain", 2, me);
        choices(me).modes.add("Create two");
        cast(hand("Furnace Fodder", me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.getType().hasSubtype("Goblin"));
        }

        newGame();
        lands("Mountain", 2, me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).modes.add("Sacrifice a creature");
        choices(me).targets = List.of(opp);
        cast(hand("Furnace Fodder", me));
        AssertJUnit.assertTrue("sacrificed", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("3 damage", 17, opp.getLife());

        newGame();
        lands("Mountain", 2, me);
        choices(me).modes.add("Sacrifice a creature");
        choices(me).targets = List.of(opp);
        cast(hand("Furnace Fodder", me));
        AssertJUnit.assertEquals("no creature sacrificed, no damage", 20, opp.getLife());
    }

    @Test
    public void moxPyrite() {
        newGame();
        final Card mox = enter("Mox Pyrite", me);
        AssertJUnit.assertTrue(current(mox).getType().isLegendary() && current(mox).getType().isArtifact());
        AssertJUnit.assertTrue("any colour", produces(mox).contains("Any"));
        AssertJUnit.assertFalse("it can't pay for a spell", canPay(hand("Arbor Elf", me).getFirstSpellAbility(), me));
        newGame();
        lands("Forest", 1, me);
        AssertJUnit.assertTrue("a Forest can", canPay(hand("Arbor Elf", me).getFirstSpellAbility(), me));
        newGame();
        final Card mox2 = enter("Mox Pyrite", me);
        mana(mox2, null);
        AssertJUnit.assertEquals("one mana", 1, me.getManaPool().totalMana());
        AssertJUnit.assertTrue(current(mox2).isTapped());
    }

    @Test
    public void cultRevelroom() {
        newGame();
        final Card room = enter("Cult Revelroom", me);
        AssertJUnit.assertTrue("enters tapped", current(room).isTapped());
        untapAll(me);
        lands("Swamp", 1, me);
        activate(room, "Add");
        AssertJUnit.assertEquals("adds B and R", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("1 and T", 2, tapped(me));

        newGame();
        final Card room2 = enter("Cult Revelroom", me);
        untapAll(me);
        lands("Swamp", 1, me);
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        library(me, "Arbor Elf");
        final SpellAbility exile = ability(current(room2), "Exile the top card");
        AssertJUnit.assertFalse("an opponent hasn't lost life", canPlay(exile));
        damage(creature("Arbor Elf", me), opp, 1, false);
        AssertJUnit.assertTrue("an opponent lost life", canPlay(exile));
        activate(room2, "Exile the top card");
        final Card exiled = first(me, ZoneType.Exile, "Arbor Elf");
        AssertJUnit.assertNotNull("exiled the top card", exiled);
        AssertJUnit.assertTrue("may play it", current(exiled).mayPlay(me) != null && !current(exiled).mayPlay(me).isEmpty());
        AssertJUnit.assertFalse("the opponent may not", !current(exiled).mayPlay(opp).isEmpty());
    }

    @Test
    public void huntersBidding() {
        newGame();
        lands("Forest", 1, me);
        final Card bid = hand("Hunters Bidding", me);
        AssertJUnit.assertFalse("costs 3G without raid", canPay(bid.getFirstSpellAbility(), me));
        final Card attacker = creature("Arbor Elf", me);
        attack(me, null, attacker);
        AssertJUnit.assertTrue("raid: costs G", canPay(bid.getFirstSpellAbility(), me));
        library(me, "Woolly Thoctar", "Arbor Elf", "Swamp");
        choices(me).prefer = called("Arbor Elf");
        final int hand = count(me, ZoneType.Hand);
        cast(bid);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("Bidding left, a creature came", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Arbor Elf"));

        newGame();
        lands("Forest", 4, me);
        library(me, "Swamp", "Woolly Thoctar");
        choices(me).prefer = called("Woolly Thoctar");
        cast(hand("Hunters Bidding", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertEquals("paid 3G", 4, tapped(me));
    }

    @Test
    public void sistersOfStoneDeath() {
        newGame();
        lands("Swamp", 3, me);
        lands("Forest", 3, me);
        final Card sisters = creature("Sisters of Stone Death", me);
        final Card elf = creature("Arbor Elf", opp);
        activate(sisters, "blocks", elf);
        AssertJUnit.assertTrue("it must block", current(elf).getMustBlockCards() != null
                && current(elf).getMustBlockCards().contains(current(sisters)));

        final Combat combat = new Combat(me);
        combat.addAttacker(sisters, opp);
        combat.addBlocker(sisters, elf);
        game.getPhaseHandler().setCombat(combat);
        activate(sisters, "Exile a creature");
        AssertJUnit.assertTrue("exiled", in(elf, ZoneType.Exile));
        activate(sisters, "Put a creature card");
        final Card back = first(me, ZoneType.Battlefield, "Arbor Elf");
        AssertJUnit.assertNotNull("under my control", back);
        AssertJUnit.assertEquals(0, countNamed(opp, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals("G, BG and 2B", 6, tapped(me));
    }

    @Test
    public void activeEruptions() {
        newGame();
        lands("Mountain", 7, me);
        final Card a = creature("Arbor Elf", opp);
        final Card b = creature("Arbor Elf", me);
        choices(me).payUnless = true;
        choices(me).targets = List.of(current(a), opp, current(b));
        final Card land = enter("Active Eruptions", me);
        choices(me).payUnless = null;
        choices(me).targets = null;
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertTrue("8 damage to the first target", in(a, ZoneType.Graveyard));
        AssertJUnit.assertEquals("4 damage to the second", 16, opp.getLife());
        AssertJUnit.assertTrue("2 damage to the third", in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("seven Mountains paid and the land", 8, tapped(me));

        newGame();
        lands("Mountain", 7, me);
        choices(me).payUnless = false;
        choices(me).targets = List.of(opp);
        enter("Active Eruptions", me);
        AssertJUnit.assertEquals("not paid: nothing", 20, opp.getLife());
        newGame();
        lands("Mountain", 6, me);
        choices(me).payUnless = true;
        choices(me).targets = List.of(opp);
        enter("Active Eruptions", me);
        AssertJUnit.assertEquals("can't pay 5RR with six lands", 20, opp.getLife());
        AssertJUnit.assertTrue(produces(first(me, ZoneType.Battlefield, "Active Eruptions")).contains("R"));
    }

    @Test
    public void grimRevenant() {
        newGame();
        final Card g = creature("Grim Revenant", me);
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.FLYING) && current(g).hasKeyword(Keyword.DEATHTOUCH));
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(opp);
        final int hand = count(opp, ZoneType.Hand);
        kill(elf);
        AssertJUnit.assertEquals("target player loses 1", 19, opp.getLife());
        AssertJUnit.assertEquals("and draws a card", hand + 1, count(opp, ZoneType.Hand));
        final Card token = addToken("c_1_1_a_myr", me);
        kill(token);
        AssertJUnit.assertEquals("a token doesn't count", 19, opp.getLife());
        kill(creature("Arbor Elf", opp));
        AssertJUnit.assertEquals("an opponent's creature doesn't count", 19, opp.getLife());
        choices(me).targets = List.of(me);
        final int mine = count(me, ZoneType.Hand);
        kill(creature("Arbor Elf", me));
        AssertJUnit.assertEquals("it can target me", 19, me.getLife());
        AssertJUnit.assertEquals(mine + 1, count(me, ZoneType.Hand));
        kill(g);
        AssertJUnit.assertEquals("its own death doesn't count", 19, me.getLife());
    }

    @Test
    public void imperialColiseum() {
        newGame();
        choices(me).targets = List.of(opp);
        final Card land = enter("Imperial Coliseum", me);
        AssertJUnit.assertEquals("the opponent creates a Treasure", 1, tokens(opp).size());
        AssertJUnit.assertTrue(tokens(opp).get(0).getName().startsWith("Treasure"));
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertFalse("enters untapped", current(land).isTapped());
        AssertJUnit.assertTrue(produces(land).contains("Any"));
    }

    @Test
    public void gobeTheSlugMossbrow() {
        newGame();
        lands("Forest", 5, me);
        lands("Island", 2, opp);
        final Card gobe = hand("Gobe The Slug Mossbrow", me);
        final SpellAbility spell = put(me, gobe.getFirstSpellAbility(), null);
        oppCasts("Essence Scatter", spell);
        resolve();
        AssertJUnit.assertTrue("can't be countered", in(gobe, ZoneType.Battlefield));

        newGame();
        lands("Forest", 1, me);
        lands("Island", 2, opp);
        final Card control = hand("Arbor Elf", me);
        final SpellAbility elfSpell = put(me, control.getFirstSpellAbility(), null);
        oppCasts("Essence Scatter", elfSpell);
        resolve();
        AssertJUnit.assertTrue("a creature spell without that text is countered", in(control, ZoneType.Graveyard));

        newGame();
        final Card g = creature("Gobe The Slug Mossbrow", me);
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertEquals(503, pt(current(g)));
        kill(g);
        final Card back = first(me, ZoneType.Battlefield, "Gobe The Slug Mossbrow");
        AssertJUnit.assertNotNull("persist: returns", back);
        AssertJUnit.assertEquals(1, m1m1(back));
        AssertJUnit.assertEquals(402, pt(back));
        kill(back);
        AssertJUnit.assertEquals("persist only once", 0, countNamed(me, ZoneType.Battlefield, "Gobe The Slug Mossbrow"));
    }

    @Test
    public void frothySurf() {
        newGame();
        final Card surf = enter("Frothy Surf", me);
        AssertJUnit.assertEquals("lose 1 life when it enters", 19, me.getLife());
        lands("Island", 1, me);
        mana(surf, "Add");
        AssertJUnit.assertEquals("1, T: add UU", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("the Island and the Surf", 2, tapped(me));

        newGame();
        lands("Island", 2, me);
        lands("Swamp", 4, opp);
        final Card myr = creature("Perilous Myr", opp);
        final int theirHand = count(opp, ZoneType.Hand);
        put(opp, ability(current(myr), "Draw a card"), targeting());
        final SpellAbility theirs = game.getStack().peekAbility();
        final Card surf2 = hand("Frothy Surf", me);
        final SpellAbility counter = ability(current(surf2), "Counter target");
        choices(opp).targets = List.of(me);
        cast(me, counter, targeting(theirs));
        AssertJUnit.assertTrue("discarded", in(surf2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("their ability was countered: no card", theirHand, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("UU", 2, tapped(me));

        // A triggered ability
        newGame();
        lands("Island", 2, me);
        final Card myr3 = creature("Perilous Myr", opp);
        choices(opp).targets = List.of(me);
        current(myr3).setDamage(current(myr3).getNetToughness());
        game.getAction().checkStateEffects(true);
        game.getTriggerHandler().runWaitingTriggers();
        game.getStack().addAllTriggeredAbilitiesToStack();
        final SpellAbility trig = game.getStack().peekAbility();
        AssertJUnit.assertTrue(trig.isTrigger());
        final Card surf4 = hand("Frothy Surf", me);
        cast(me, ability(current(surf4), "Counter target"), targeting(trig));
        AssertJUnit.assertEquals("the trigger was countered: no damage", 20, me.getLife());

        newGame();
        lands("Island", 2, me);
        final Card elf2 = creature("Arbor Elf", me);
        final Card forest2 = lands("Forest", 1, me).get(0);
        forest2.setTapped(true);
        final SpellAbility mine = put(me, ability(current(elf2), "Untap"), targeting(forest2));
        final Card surf3 = hand("Frothy Surf", me);
        final SpellAbility counter3 = ability(current(surf3), "Counter target");
        counter3.setActivatingPlayer(me);
        AssertJUnit.assertFalse("an ability I control can't be targeted", counter3.canTargetSpellAbility(mine));
    }

    @Test
    public void majesticVale() {
        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = true;
        final Card land = enter("Majestic Vale", me);
        choices(me).targets = null;
        AssertJUnit.assertEquals("the opponent drew", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("exiled a card from their hand at the end step", 1, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));
        AssertJUnit.assertTrue(current(land).getType().hasSubtype("Mountain") && current(land).getType().hasSubtype("Forest"));

        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = false;
        enter("Majestic Vale", me);
        AssertJUnit.assertEquals("declined: no draw", 0, count(opp, ZoneType.Hand));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("declined: nothing exiled", 0, count(opp, ZoneType.Exile));

        newGame();
        final Card c = hand("Majestic Vale", me);
        final int[] scry = new int[1];
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onScry(final forge.game.event.GameEventScry e) {
                scry[0] += e.toTop() + e.toBottom();
            }
        });
        activate(c, "Scry");
        AssertJUnit.assertEquals("discard this: scry 2", 2, scry[0]);
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    @Test
    public void frontierRover() {
        newGame();
        choices(me).payUnless = true;
        lands("Forest", 3, me);
        cast(hand("Frontier Rover", me));
        final Card rover = first(me, ZoneType.Battlefield, "Frontier Rover");
        AssertJUnit.assertEquals("riot: a counter", 303, pt(current(rover)));
        AssertJUnit.assertFalse(current(rover).hasKeyword(Keyword.HASTE));
        library(me, "Swamp", "Forest", "Mountain");
        choices(me).prefer = called("Forest");
        damage(rover, opp, 3, true);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("searched for a basic-typed land and put it into play", 1,
                countNamed(me, ZoneType.Battlefield, "Forest") - 3);
        final long lands = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count();
        damage(rover, creature("Woolly Thoctar", opp), 1, true);
        AssertJUnit.assertEquals("damage to a creature does nothing", lands,
                me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());

        newGame();
        choices(me).payUnless = false;
        lands("Forest", 3, me);
        cast(hand("Frontier Rover", me));
        final Card haste = first(me, ZoneType.Battlefield, "Frontier Rover");
        AssertJUnit.assertEquals("riot: haste", 202, pt(current(haste)));
        AssertJUnit.assertTrue(current(haste).hasKeyword(Keyword.HASTE));
    }

    @Test
    public void gracefulChangeling() {
        newGame();
        final Card c = creature("Graceful Changeling", me);
        AssertJUnit.assertTrue("every creature type", current(c).getType().hasSubtype("Elf") && current(c).getType().hasSubtype("Goblin"));
        AssertJUnit.assertTrue("hexproof while untapped", current(c).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue(produces(c).contains("Any"));
        mana(c, null);
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertFalse("no hexproof while tapped", current(c).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertEquals(201, pt(current(c)));
    }

    @Test
    public void highbornStalker() {
        newGame();
        final Card s = creature("Highborn Stalker", me);
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertTrue(current(s).getType().hasSupertype(forge.card.CardType.Supertype.Flash));
        opp.setLife(10, null);
        attack(me, null, s);
        AssertJUnit.assertEquals("10 or less life: 3 damage", 7, opp.getLife());

        newGame();
        final Card s2 = creature("Highborn Stalker", me);
        opp.setLife(11, null);
        attack(me, null, s2);
        AssertJUnit.assertEquals("11 life: 2 damage", 9, opp.getLife());

        newGame();
        final Card s3 = creature("Highborn Stalker", me);
        final Card elf = creature("Arbor Elf", me);
        opp.setLife(10, null);
        attack(me, null, s3, elf);
        AssertJUnit.assertEquals("only Vampires get +1/+0: 3 + 1", 6, opp.getLife());
    }

    @Test
    public void minotaurYounghorn() {
        newGame();
        final Card m = creature("Minotaur Younghorn", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals(102, pt(current(m)));
        choices(me).attackers = List.of(m, elf);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        AssertJUnit.assertEquals("another attacking creature: +1/+1", 203, pt(current(m)));
        newGame();
        final Card m2 = creature("Minotaur Younghorn", me);
        creature("Arbor Elf", me);
        choices(me).attackers = List.of(m2);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        AssertJUnit.assertEquals("alone: no bonus", 102, pt(current(m2)));
    }

    @Test
    public void myrSire() {
        newGame();
        final Card m = creature("Myr Sire", me);
        AssertJUnit.assertEquals(0, tokens(me).size());
        kill(m);
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(t));
        AssertJUnit.assertTrue(t.getType().hasSubtype("Myr") && t.getType().isArtifact() && t.isCreature());
        AssertJUnit.assertTrue("colourless", t.getColor().isColorless());
    }

    @Test
    public void mysticMonastery() {
        newGame();
        library(me, "Plains", "Island");
        final Card land = enter("Mystic Monastery", me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("scan: one exiled", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("the other stays", 11, count(me, ZoneType.Library));
        final String p = produces(land);
        AssertJUnit.assertTrue(p.contains("R") && p.contains("W") && p.contains("U"));
    }

    @Test
    public void positronicTower() {
        newGame();
        final Card tower = enter("Positronic Tower", me);
        AssertJUnit.assertTrue(current(tower).getType().hasSubtype("Station"));
        final Card forest = lands("Forest", 1, me).get(0);
        forest.setTapped(true);
        activate(tower, "Untap", forest);
        AssertJUnit.assertFalse("untapped the land", current(forest).isTapped());
        AssertJUnit.assertEquals("a stun counter on the tower", 1, stun(current(tower)));
        AssertJUnit.assertTrue(current(tower).isTapped());
        newGame();
        final Card t2 = enter("Positronic Tower", me);
        mana(t2, null);
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
    }

    @Test
    public void slatheringGraveTroll() {
        newGame();
        final Card g = hand("Slathering Grave-Troll", me);
        lands("Swamp", 3, me);
        AssertJUnit.assertTrue("1 and two hybrid B/G: Swamps pay", canPay(g.getFirstSpellAbility(), me));
        newGame();
        lands("Mountain", 3, me);
        AssertJUnit.assertFalse("Mountains don't", canPay(hand("Slathering Grave-Troll", me).getFirstSpellAbility(), me));

        newGame();
        final Card troll = grave("Slathering Grave-Troll", me);
        choices(me).confirm = true;
        final int library = count(me, ZoneType.Library);
        me.drawCards(1);
        resolve();
        AssertJUnit.assertTrue("dredge 2 returned it", in(troll, ZoneType.Hand));
        AssertJUnit.assertEquals("milled two instead of drawing", library - 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Graveyard));

        newGame();
        lands("Swamp", 3, me);
        final Card t = creature("Slathering Grave-Troll", me);
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.TRAMPLE));
        final Card pitch = hand("Woolly Thoctar", me);
        activate(t, "Put two");
        AssertJUnit.assertEquals(2, p1p1(current(t)));
        AssertJUnit.assertEquals(404, pt(current(t)));
        AssertJUnit.assertTrue("discarded a card", in(pitch, ZoneType.Graveyard));
        AssertJUnit.assertEquals("regeneration shield", 1, current(t).getShieldCount());
        AssertJUnit.assertEquals("2 and one B/G", 3, tapped(me));
    }

    @Test
    public void somberPause() {
        newGame();
        lands("Plains", 2, me);
        final Card pause = hand("Somber Pause", me);
        final Card a = hand("Woolly Thoctar", me);
        final Card b = hand("Woolly Thoctar", me);
        cast(me, withOptionalCosts(pause), null);
        AssertJUnit.assertTrue("buyback: back in the hand", in(pause, ZoneType.Hand));
        AssertJUnit.assertTrue("discarded two cards", in(a, ZoneType.Graveyard) && in(b, ZoneType.Graveyard));
        final Card src = creature("Arbor Elf", opp);
        damage(src, me, 3, false);
        AssertJUnit.assertEquals("all damage prevented", 20, me.getLife());

        newGame();
        lands("Plains", 2, me);
        final Card pause2 = hand("Somber Pause", me);
        hand("Woolly Thoctar", me);
        cast(pause2);
        AssertJUnit.assertTrue("no buyback: graveyard", in(pause2, ZoneType.Graveyard));
        damage(creature("Arbor Elf", opp), me, 3, false);
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void soulDowsing() {
        newGame();
        lands("Island", 1, me);
        library(me, "Woolly Thoctar", "Arbor Elf");
        final int library = count(me, ZoneType.Library);
        choices(me).prefer = called("Arbor Elf");
        cast(hand("Soul Dowsing", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals("one into the hand", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals("the other into the graveyard", 1, countNamed(me, ZoneType.Graveyard, "Woolly Thoctar"));
        AssertJUnit.assertEquals(library - 2, count(me, ZoneType.Library));

        newGame();
        lands("Island", 1, me);
        library(me, "Woolly Thoctar", "Arbor Elf");
        choices(me).prefer = called("Woolly Thoctar");
        cast(hand("Soul Dowsing", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
    }

    @Test
    public void thrummingCore() {
        newGame();
        final Card core = enter("Thrumming Core", me);
        AssertJUnit.assertTrue("enters tapped", current(core).isTapped());
        untapAll(me);
        AssertJUnit.assertFalse("one Station: no", canTriple(core));
        enter("Positronic Tower", me);
        untapAll(me);
        AssertJUnit.assertFalse("two Stations: no", canTriple(core));
        enter("Thrumming Core", me);
        untapAll(me);
        AssertJUnit.assertFalse("two with the same name: no", canTriple(core));
        enter("Aetheric Generator", me);
        untapAll(me);
        AssertJUnit.assertTrue("three Stations with different names", canTriple(core));
        mana(core, "CCC");
        AssertJUnit.assertEquals(3, me.getManaPool().totalMana());
        newGame();
        final Card c2 = enter("Thrumming Core", me);
        untapAll(me);
        mana(c2, "Add {C}");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
    }

    private boolean canTriple(final Card core) {
        final SpellAbility triple = current(core).getManaAbilities().stream().filter(m -> m.getDescription().contains("CCC")).findFirst().get();
        triple.setActivatingPlayer(me);
        return triple.canPlay();
    }

    @Test
    public void volcanicAftershock() {
        newGame();
        lands("Mountain", 1, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card small = creature("Arbor Elf", opp);
        final Card src = creature("Arbor Elf", me);
        damage(src, big, 1, false);
        damage(src, opp, 1, false);
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Volcanic Aftershock", me));
        AssertJUnit.assertEquals("the damaged creature took 1 more", 2, current(big).getDamage());
        AssertJUnit.assertTrue("the undamaged one is untouched", in(small, ZoneType.Battlefield) && current(small).getDamage() == 0);
        AssertJUnit.assertEquals("the damaged player lost 1 more", 18, opp.getLife());
        AssertJUnit.assertEquals("I wasn't damaged", 20, me.getLife());
        AssertJUnit.assertEquals("draw a card", hand + 1, count(me, ZoneType.Hand));
    }

    @Test
    public void aethericGenerator() {
        newGame();
        final Card g = enter("Aetheric Generator", me);
        AssertJUnit.assertTrue("enters tapped", current(g).isTapped());
        AssertJUnit.assertEquals("two energy", 2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue(current(g).getType().hasSubtype("Station"));
        untapAll(me);
        mana(g, null);
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
    }

    @Test
    public void arcanePerception() {
        newGame();
        lands("Island", 1, me);
        library(me, "Woolly Thoctar", "Swamp", "Arbor Elf", "Ambitions Cost", "Ornithopter");
        final int library = count(me, ZoneType.Library);
        choices(me).prefer = called("Ambitions Cost");
        cast(hand("Arcane Perception", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Ambitions Cost"));
        AssertJUnit.assertEquals("the rest of the top four on the bottom", library - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("Woolly Thoctar was fifth: still on top", "Woolly Thoctar",
                me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Arbor Elf") + countNamed(me, ZoneType.Hand, "Swamp"));

        newGame();
        lands("Island", 1, me);
        library(me, "Ambitions Cost", "Swamp", "Arbor Elf", "Ornithopter");
        choices(me).prefer = called("Arbor Elf");
        cast(hand("Arcane Perception", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals("a creature can't be chosen", 0, countNamed(me, ZoneType.Hand, "Arbor Elf"));
    }

    @Test
    public void besiegedBattlements() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf);
        final Card land = enter("Besieged Battlements", me);
        choices(me).targets = null;
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("+2/+2 this turn", 303, pt(current(elf)));
        AssertJUnit.assertTrue(produces(land).contains("R") && produces(land).contains("W"));
        untapAll(me);
        activate(land, "Put a +1/+1", elf);
        AssertJUnit.assertEquals(1, p1p1(current(elf)));
        AssertJUnit.assertTrue("sacrificed", in(land, ZoneType.Graveyard));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("the +2/+2 ended, the counter stays", 202, pt(current(elf)));
    }

    @Test
    public void capriciousIdol() {
        newGame();
        final Card idol = enter("Capricious Idol", me);
        AssertJUnit.assertEquals(me, current(idol).getController());
        mana(idol, null);
        AssertJUnit.assertEquals("one mana", 1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("an opponent gained control", opp, current(idol).getController());

        newGame();
        lands("Forest", 4, me);
        final Card idol2 = enter("Capricious Idol", me);
        final Card theirs = creature("Arbor Elf", opp);
        activate(idol2, "Exchange", theirs);
        AssertJUnit.assertEquals("I control their permanent", me, current(theirs).getController());
        AssertJUnit.assertEquals("they control the Idol", opp, current(idol2).getController());
        AssertJUnit.assertFalse("untapped", current(idol2).isTapped());
        newGame();
        lands("Forest", 4, me);
        final Card idol3 = enter("Capricious Idol", me);
        final Card land = lands("Island", 1, opp).get(0);
        AssertJUnit.assertFalse("not a land", idol3.getFirstSpellAbility() != null && ability(current(idol3), "Exchange").canTarget(land));
    }

    @Test
    public void churnedWaves() {
        newGame();
        lands("Island", 2, me);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).payUnless = true;
        choices(me).targets = List.of(elf);
        final Card land = enter("Churned Waves", me);
        choices(me).payUnless = null;
        choices(me).targets = null;
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("put into the library", 0, countNamed(opp, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals("beneath the top three cards", "Arbor Elf", opp.getCardsIn(ZoneType.Library).get(3).getName());
        AssertJUnit.assertEquals("its controller investigates", 1, CardLists.filter(opp.getCardsIn(ZoneType.Battlefield),
                c -> c.getName().startsWith("Clue")).size());
        AssertJUnit.assertEquals(0, CardLists.filter(me.getCardsIn(ZoneType.Battlefield), c -> c.getName().startsWith("Clue")).size());

        newGame();
        lands("Island", 2, me);
        final Card elf2 = creature("Arbor Elf", opp);
        choices(me).payUnless = false;
        choices(me).targets = List.of(elf2);
        enter("Churned Waves", me);
        AssertJUnit.assertTrue("not paid", in(elf2, ZoneType.Battlefield));
    }

    @Test
    public void freshWater() {
        newGame();
        enter("Fresh Water", me);
        final int hand = count(me, ZoneType.Hand);
        final int grave = count(me, ZoneType.Graveyard);
        enter("Island", me);
        AssertJUnit.assertEquals("draw a card, then discard a card", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(grave + 1, count(me, ZoneType.Graveyard));
        enter("Swamp", me);
        AssertJUnit.assertEquals("a Swamp doesn't", grave + 1, count(me, ZoneType.Graveyard));
        enter("Island", opp);
        AssertJUnit.assertEquals("an opponent's Island doesn't", 0, count(opp, ZoneType.Graveyard));

        newGame();
        lands("Forest", 2, me);
        library(me, "Island");
        final Card fw = hand("Fresh Water", me);
        choices(me).prefer = called("Island");
        activate(fw, "Islandcycling");
        choices(me).prefer = null;
        AssertJUnit.assertTrue("discarded", in(fw, ZoneType.Graveyard));
        AssertJUnit.assertEquals("an Island into the hand", 1, countNamed(me, ZoneType.Hand, "Island"));
    }

    @Test
    public void glenElendraCommando() {
        newGame();
        lands("Island", 5, me);
        final Card c = creature("Glen Elendra Commando", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(c).getType().hasSupertype(forge.card.CardType.Supertype.Flash));
        final int hand = count(me, ZoneType.Hand);
        activate(c, "Draw a card");
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(t));
        AssertJUnit.assertTrue(t.hasKeyword(Keyword.FLYING) && t.getType().hasSubtype("Faerie") && t.getType().hasSubtype("Soldier"));
        AssertJUnit.assertTrue(t.getColor().hasBlue());
        AssertJUnit.assertEquals("4U", 5, tapped(me));
    }

    @Test
    public void hammerOfMatSelesnya() {
        newGame();
        lands("Forest", 5, me);
        lands("Plains", 1, me);
        final Card hammer = hand("Hammer of MatSelesnya", me);
        AssertJUnit.assertTrue(current(hammer).hasKeyword(Keyword.CONVOKE));
        final int hand = count(me, ZoneType.Hand);
        cast(hammer);
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card wurm = tokens(me).get(0);
        AssertJUnit.assertEquals(505, pt(wurm));
        AssertJUnit.assertTrue(wurm.getColor().hasGreen() && wurm.getType().hasSubtype("Wurm"));
        AssertJUnit.assertEquals("drew a card", hand - 1 + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertFalse("indomitable: a 2-power creature can't block it",
                CombatUtil.canBlock(current(wurm), current(creature("Arbor Elf", opp))));
        AssertJUnit.assertTrue("a 3-power creature can", CombatUtil.canBlock(current(wurm), current(creature("Woolly Thoctar", opp))));

        newGame();
        lands("Plains", 1, me);
        final List<Card> elves = List.of(creature("Arbor Elf", me), creature("Arbor Elf", me), creature("Arbor Elf", me),
                creature("Arbor Elf", me), creature("Arbor Elf", me));
        playUntil(me, PhaseType.MAIN2); // the AI convokes only after combat
        cast(hand("Hammer of MatSelesnya", me));
        AssertJUnit.assertEquals("convoked with creatures", 5, elves.stream().filter(e -> current(e).isTapped()).count());
        AssertJUnit.assertEquals(1, tokens(me).size());
    }

    @Test
    public void sifaraSunborn() {
        newGame();
        enter("Sifara Sunborn", me);
        lands("Forest", 2, me);
        lands("Plains", 1, me);
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertEquals("an Elf shares a type with Sifara: draw", hand + 1, count(me, ZoneType.Hand));
        final int h2 = count(me, ZoneType.Hand);
        lands("Forest", 3, me);
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("no shared type: no draw", h2, count(me, ZoneType.Hand));

        newGame();
        enter("Sifara Sunborn", me);
        lands("Forest", 2, opp);
        final int oh = count(me, ZoneType.Hand);
        cast(opp, hand("Arbor Elf", opp).getFirstSpellAbility(), null);
        AssertJUnit.assertEquals("an opponent's spell doesn't", oh, count(me, ZoneType.Hand));
    }

    @Test
    public void astralEye() {
        newGame();
        lands("Island", 2, me);
        library(me, "Ornithopter", "Swamp", "Swamp", "Swamp", "Swamp", "Swamp");
        choices(me).prefer = called("Ornithopter");
        cast(hand("Astral Eye", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals("main phase: look at six", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("the other five went to the bottom", "Woolly Thoctar", me.getCardsIn(ZoneType.Library).get(0).getName());

        newGame();
        lands("Island", 2, me);
        playUntil(me, PhaseType.UPKEEP);
        library(me, "Ornithopter", "Swamp", "Swamp", "Swamp", "Swamp", "Swamp");
        choices(me).prefer = called("Ornithopter");
        cast(hand("Astral Eye", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals("not in a main phase: look at three", 0, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("one card of the top three in the hand", 1, countNamed(me, ZoneType.Hand, "Swamp"));
    }

    @Test
    public void bantAscendancy() {
        newGame();
        enter("Bant Ascendancy", me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", me);
        AssertJUnit.assertTrue("ward 1", current(a).hasKeyword(Keyword.WARD));
        AssertJUnit.assertFalse("opponent's creatures don't", creature("Arbor Elf", opp).hasKeyword(Keyword.WARD));
        final int hand = count(me, ZoneType.Hand);
        attack(me, null, a);
        AssertJUnit.assertEquals("a +1/+1 counter", 1, p1p1(current(a)));
        AssertJUnit.assertEquals("draw a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("gain 3 life", 23, me.getLife());

        newGame();
        enter("Bant Ascendancy", me);
        final Card c = creature("Arbor Elf", me);
        final Card d = creature("Arbor Elf", me);
        attack(me, null, c, d);
        AssertJUnit.assertEquals("two attackers: nothing", 0, p1p1(current(c)) + p1p1(current(d)));
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void devilDaggerBelligerent() {
        newGame();
        final Card d = creature("Devil-Dagger Belligerent", me);
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.FIRST_STRIKE));
        final Card victim = creature("Arbor Elf", opp);
        final Card pitch = hand("Woolly Thoctar", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(victim);
        attack(me, null, d);
        AssertJUnit.assertTrue("discarded a card", in(pitch, ZoneType.Graveyard));
        AssertJUnit.assertTrue("2 damage to the target", in(victim, ZoneType.Graveyard));

        newGame();
        final Card d2 = creature("Devil-Dagger Belligerent", me);
        final Card victim2 = creature("Arbor Elf", opp);
        final Card keep = hand("Woolly Thoctar", me);
        choices(me).confirm = false;
        choices(me).targets = List.of(victim2);
        attack(me, null, d2);
        AssertJUnit.assertTrue("declined: no discard, no damage", in(keep, ZoneType.Hand) && in(victim2, ZoneType.Battlefield));

        newGame();
        lands("Mountain", 4, me);
        final Card e = grave("Devil-Dagger Belligerent", me);
        activate(e, "Encore");
        AssertJUnit.assertTrue(in(e, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("3R", 4, tapped(me));
    }

    @Test
    public void inception() {
        newGame();
        lands("Island", 3, me);
        lands("Swamp", 2, me);
        final Card sorcery = grave("Ambitions Cost", opp);
        choices(me).confirm = true;
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Inception", me), sorcery);
        choices(me).confirm = null;
        AssertJUnit.assertTrue("exiled", in(sorcery, ZoneType.Exile));
        AssertJUnit.assertEquals("cast the copy: draw three", hand + 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("and lose 3", 17, me.getLife());

        newGame();
        lands("Island", 3, me);
        lands("Swamp", 2, me);
        final Card creatureCard = grave("Arbor Elf", opp);
        final Card inception = hand("Inception", me);
        inception.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertFalse("only a sorcery card", inception.getFirstSpellAbility().canTarget(creatureCard));
        AssertJUnit.assertTrue("any graveyard", inception.getFirstSpellAbility().canTarget(grave("Ambitions Cost", me)));

        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card inc = hand("Inception", me);
        library(me, "Arbor Elf", "Gobe The Slug Mossbrow", "Swamp");
        choices(me).prefer = called("Gobe The Slug Mossbrow");
        activate(inc, "Transmute");
        choices(me).prefer = null;
        AssertJUnit.assertTrue("exiled from the hand", in(inc, ZoneType.Exile));
        AssertJUnit.assertEquals("a card with the same mana value, 5", 1, countNamed(me, ZoneType.Hand, "Gobe The Slug Mossbrow"));
    }

    @Test
    public void knightOfNettlerun() {
        newGame();
        final Card k = creature("Knight of Nettlerun", me);
        AssertJUnit.assertEquals(304, pt(current(k)));
        k.setTapped(true);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("doesn't untap during my untap step", current(k).isTapped());
        lands("Forest", 2, me);
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertFalse("a green spell untaps it", current(k).isTapped());
        k.setTapped(true);
        cast(hand("Ornithopter", me));
        AssertJUnit.assertTrue("a colourless spell doesn't", current(k).isTapped());
        lands("Plains", 2, opp);
        k.setTapped(true);
        lands("Forest", 2, opp);
        cast(opp, hand("Arbor Elf", opp).getFirstSpellAbility(), null);
        AssertJUnit.assertTrue("an opponent's green spell doesn't", current(k).isTapped());
    }

    @Test
    public void moggTaxCollector() {
        newGame();
        enter("Mogg Tax Collector", me);
        choices(me).payUnless = false;
        final int hand = count(me, ZoneType.Hand);
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("drew then discarded", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));

        newGame();
        enter("Mogg Tax Collector", me);
        lands("Forest", 2, me);
        choices(me).payUnless = true;
        final int h2 = count(me, ZoneType.Hand);
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("paid 2: kept the card", h2 + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        enter("Mogg Tax Collector", me);
        choices(opp).payUnless = false;
        opp.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("an opponent discards too", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));
    }

    @Test
    public void parasiticSprouts() {
        newGame();
        lands("Forest", 2, me);
        choices(me).payUnless = true;
        final Card land = enter("Parasitic Sprouts", me);
        choices(me).payUnless = null;
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("mill ten", 10, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue(produces(land).contains("G"));
        newGame();
        lands("Forest", 2, me);
        choices(me).payUnless = false;
        enter("Parasitic Sprouts", me);
        AssertJUnit.assertEquals("not paid: nothing milled", 0, count(me, ZoneType.Graveyard));
        newGame();
        lands("Forest", 1, me);
        choices(me).payUnless = true;
        enter("Parasitic Sprouts", me);
        AssertJUnit.assertEquals("can't pay GG", 0, count(me, ZoneType.Graveyard));
    }

    @Test
    public void teeshFairMousemaiden() {
        newGame();
        final Card t = creature("Teesh Fair Mousemaiden", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.EXALTED));
        attack(me, null, elf);
        AssertJUnit.assertEquals("exalted: 2 damage", 18, opp.getLife());

        newGame();
        lands("Plains", 1, me);
        final Card t2 = creature("Teesh Fair Mousemaiden", me);
        final int mine = count(me, ZoneType.Hand);
        final int theirs = count(opp, ZoneType.Hand);
        activate(t2, "Each player draws");
        AssertJUnit.assertEquals(mine + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(theirs + 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertTrue(current(t2).isTapped());

        newGame();
        final Card t3 = creature("Teesh Fair Mousemaiden", me);
        final Card elf3 = creature("Arbor Elf", me);
        activate(t3, "Regenerate", elf3);
        AssertJUnit.assertTrue("sacrificed", in(t3, ZoneType.Graveyard));
        AssertJUnit.assertEquals("regeneration shield", 1, current(elf3).getShieldCount());
    }

    @Test
    public void assassinSquadAmbush() {
        newGame();
        lands("Swamp", 2, me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Woolly Thoctar", me);
        final Card c = creature("Arbor Elf", me);
        final Card blocker = creature("Arbor Elf", opp);
        final Combat combat = new Combat(me);
        combat.addAttacker(a, opp);
        combat.addAttacker(b, opp);
        combat.addAttacker(c, opp);
        combat.addBlocker(c, blocker);
        combat.getBandOfAttacker(a).setBlocked(false);
        combat.getBandOfAttacker(b).setBlocked(false);
        game.getPhaseHandler().setCombat(combat);
        final Card ambush = hand("Assassin Squad Ambush", me);
        AssertJUnit.assertTrue(current(ambush).hasKeyword(Keyword.SPLIT_SECOND));
        choices(me).prefer = e -> e == a || e == b || e == c;
        cast(ambush);
        choices(me).prefer = null;
        AssertJUnit.assertTrue("unblocked attackers returned", in(a, ZoneType.Hand) && in(b, ZoneType.Hand));
        AssertJUnit.assertTrue("the blocked one isn't", in(c, ZoneType.Battlefield));
        AssertJUnit.assertEquals("two Rogues", 2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(202, pt(t));
            AssertJUnit.assertTrue(t.getType().hasSubtype("Rogue") && t.getColor().hasBlack());
            AssertJUnit.assertTrue("tapped", t.isTapped());
            AssertJUnit.assertTrue("attacking", game.getCombat().isAttacking(t));
        }

        newGame();
        lands("Swamp", 2, me);
        final Card x = creature("Arbor Elf", me);
        final Combat combat2 = new Combat(me);
        combat2.addAttacker(x, opp);
        combat2.getBandOfAttacker(x).setBlocked(false);
        game.getPhaseHandler().setCombat(combat2);
        choices(me).prefer = e -> false;
        cast(hand("Assassin Squad Ambush", me));
        choices(me).prefer = null;
        AssertJUnit.assertTrue("any number includes none", in(x, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void atlanteanReejery() {
        newGame();
        final Card land = lands("Forest", 1, me).get(0);
        land.setTapped(true);
        choices(me).targets = List.of(land);
        final Card r = enter("Atlantean Reejery", me);
        choices(me).targets = null;
        AssertJUnit.assertFalse("a Merfolk entered: untap target permanent", current(land).isTapped());
        AssertJUnit.assertEquals(202, pt(current(r)));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("a spell: Merfolk get +1/+1", 303, pt(current(r)));
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals(101, pt(current(elf)));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("only Merfolk", 101, pt(current(elf)));
        AssertJUnit.assertEquals("twice", 404, pt(current(r)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", 202, pt(current(r)));

        newGame();
        final Card r2 = creature("Atlantean Reejery", me);
        lands("Island", 1, opp);
        cast(opp, hand("Ornithopter", opp).getFirstSpellAbility(), null);
        AssertJUnit.assertEquals("only my spells", 202, pt(current(r2)));
    }

    @Test
    public void bladeProjection() {
        newGame();
        lands("Plains", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Blade Projection", me), elf);
        final Card aura = first(me, ZoneType.Battlefield, "Blade Projection");
        AssertJUnit.assertNotNull(aura);
        AssertJUnit.assertEquals("enchants the creature", elf.getId(), current(aura).getEnchantingCard().getId());
        AssertJUnit.assertEquals("draw a card when it enters", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("first strike", current(elf).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.DOUBLE_STRIKE));
        lands("Plains", 5, me);
        activate(aura, "This gains");
        AssertJUnit.assertTrue("double strike", current(elf).hasKeyword(Keyword.DOUBLE_STRIKE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("it lasts", current(elf).hasKeyword(Keyword.DOUBLE_STRIKE));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertFalse("others don't", creature("Arbor Elf", me).hasKeyword(Keyword.FIRST_STRIKE));
    }

    @Test
    public void magusOfTheChalice() {
        newGame();
        lands("Plains", 8, me);
        choices(me).number = 0;
        cast(hand("Magus of the Chalice", me));
        final Card m0 = first(me, ZoneType.Battlefield, "Magus of the Chalice");
        AssertJUnit.assertEquals("not kicked", 101, pt(current(m0)));
        lands("Forest", 2, opp);
        final Card one = hand("Arbor Elf", opp);
        cast(opp, one.getFirstSpellAbility(), null);
        AssertJUnit.assertTrue("a spell with mana value 1 is countered", in(one, ZoneType.Graveyard));
        final Card two = hand("Ornithopter", opp);
        cast(opp, two.getFirstSpellAbility(), null);
        AssertJUnit.assertTrue("mana value 0: not countered", in(two, ZoneType.Battlefield));

        newGame();
        lands("Plains", 8, me);
        choices(me).number = 2;
        cast(hand("Magus of the Chalice", me));
        final Card m2 = first(me, ZoneType.Battlefield, "Magus of the Chalice");
        AssertJUnit.assertEquals("kicked twice: two counters", 2, p1p1(current(m2)));
        AssertJUnit.assertEquals(303, pt(current(m2)));
        AssertJUnit.assertEquals("2 and two times 2", 6, tapped(me));
        lands("Forest", 2, opp);
        lands("Mountain", 1, opp);
        lands("Plains", 1, opp);
        final Card three = hand("Woolly Thoctar", opp);
        cast(opp, three.getFirstSpellAbility(), null);
        AssertJUnit.assertTrue("mana value 3 = power 3: countered", in(three, ZoneType.Graveyard));
        final Card elf = hand("Arbor Elf", opp);
        cast(opp, elf.getFirstSpellAbility(), null);
        AssertJUnit.assertTrue("mana value 1: not countered", in(elf, ZoneType.Battlefield));
    }

    @Test
    public void thaliaEliteCathar() {
        newGame();
        final Card t = creature("Thalia Elite Cathar", me);
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.FIRST_STRIKE));
        lands("Island", 1, me);
        lands("Island", 1, opp);
        final Card spell = hand("Fresh Water", me);
        final Card oppSpell = hand("Fresh Water", opp);
        AssertJUnit.assertTrue("not renowned: a noncreature spell costs U", canPay(spell.getFirstSpellAbility(), me));
        attack(me, null, t);
        AssertJUnit.assertEquals("renown 1", 1, p1p1(current(t)));
        AssertJUnit.assertTrue(current(t).isRenowned());
        AssertJUnit.assertEquals(302, pt(current(t)));
        AssertJUnit.assertFalse("renowned: noncreature spells cost 1 more", canPay(spell.getFirstSpellAbility(), me));
        AssertJUnit.assertFalse("for everyone", canPay(oppSpell.getFirstSpellAbility(), opp));
        lands("Forest", 1, me);
        AssertJUnit.assertTrue("creature spells aren't taxed", canPay(hand("Arbor Elf", me).getFirstSpellAbility(), me));
        AssertJUnit.assertTrue("two mana pay for the noncreature spell: it costs exactly 1 more", canPay(spell.getFirstSpellAbility(), me));
    }

    @Test
    public void wideOpenRange() {
        newGame();
        final Card range = enter("Wide Open Range", me);
        mana(range, "Add {C}");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        newGame();
        final Card r2 = enter("Wide Open Range", me);
        mana(r2, "Pay 1 life");
        AssertJUnit.assertEquals("pay 1 life", 19, me.getLife());
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        newGame();
        final Card r3 = enter("Wide Open Range", me);
        library(me, "Swamp", "Plains");
        choices(me).prefer = called("Plains");
        final SpellAbility search = ability(current(r3), "Search");
        AssertJUnit.assertTrue("can't be countered", search.hasParam("CantBeCountered"));
        AssertJUnit.assertTrue("sorcery speed", search.hasParam("SorcerySpeed"));
        activate(r3, "Search");
        choices(me).prefer = null;
        AssertJUnit.assertTrue("sacrificed", in(r3, ZoneType.Graveyard));
        final Card plains = first(me, ZoneType.Battlefield, "Plains");
        AssertJUnit.assertNotNull(plains);
        AssertJUnit.assertTrue("tapped", plains.isTapped());
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Swamp"));
    }

    @Test
    public void zealCharm() {
        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card a = creature("Arbor Elf", opp);
        final Card b = creature("Arbor Elf", opp);
        final Card flier = creature("Sunblade Angel", opp);
        choices(me).modes.add("can't block");
        cast(hand("Zeal Charm", me), a, b);
        AssertJUnit.assertFalse(canBlock(current(a)) || canBlock(current(b)));
        AssertJUnit.assertTrue("others can block", canBlock(current(flier)));

        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card e1 = grave("Arbor Elf", me);
        final Card e2 = grave("Arbor Elf", me);
        final Card big = grave("Woolly Thoctar", me);
        choices(me).modes.add("Return two");
        cast(hand("Zeal Charm", me), e1, e2);
        AssertJUnit.assertTrue("two creature cards with mana value 1 return", in(e1, ZoneType.Battlefield) && in(e2, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(big, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card x = creature("Arbor Elf", me);
        final Card y = creature("Arbor Elf", me);
        final Card z = creature("Arbor Elf", me);
        choices(me).modes.add("each get");
        cast(hand("Zeal Charm", me), x, y, z);
        AssertJUnit.assertEquals(301, pt(current(x)));
        AssertJUnit.assertEquals(301, pt(current(y)));
        AssertJUnit.assertEquals(301, pt(current(z)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(x)));
    }

    @Test
    public void cemeteryHillock() {
        newGame();
        final Card first = enter("Cemetery Hillock", me);
        AssertJUnit.assertTrue("no basic-typed lands: tapped", current(first).isTapped());
        AssertJUnit.assertEquals("gain 1 life when it enters", 21, me.getLife());
        AssertJUnit.assertTrue(produces(first).contains("B") && produces(first).contains("R"));
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue("one basic land: tapped", current(enter("Cemetery Hillock", me)).isTapped());
        lands("Forest", 1, me);
        AssertJUnit.assertFalse("two or more basic-typed lands: untapped", current(enter("Cemetery Hillock", me)).isTapped());
        AssertJUnit.assertEquals(23, me.getLife());
    }

    @Test
    public void hauntedTomb() {
        newGame();
        final Card mine = hand("Arbor Elf", me);
        final Card theirs = hand("Woolly Thoctar", opp);
        hand("Swamp", me);
        final Card tomb = enter("Haunted Tomb", me);
        AssertJUnit.assertTrue("enters tapped", current(tomb).isTapped());
        AssertJUnit.assertEquals("each player exiled a card from their hand", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Exile));
        AssertJUnit.assertTrue(in(theirs, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(produces(tomb).contains("B"));
    }

    @Test
    public void iceBarrenHarvester() {
        newGame();
        final Card h = enter("Ice Barren Harvester", me);
        AssertJUnit.assertTrue("enters tapped", current(h).isTapped());
        AssertJUnit.assertEquals(20, me.getLife());
        h.setSickness(false);
        current(h).untap();
        resolve();
        AssertJUnit.assertEquals("whenever this untaps, lose 2 life", 18, me.getLife());
        attack(me, null, h);
        AssertJUnit.assertEquals("each opponent loses 2 life, then 1 combat damage", 17, opp.getLife());
        AssertJUnit.assertEquals(18, me.getLife());
    }

    @Test
    public void stitchCadaver() {
        newGame();
        lands("Swamp", 1, me);
        lands("Swamp", 1, me);
        final int hand = count(me, ZoneType.Hand);
        final Card c = hand("Stitch Cadaver", me);
        cast(c);
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card z = tokens(me).get(0);
        AssertJUnit.assertEquals(202, pt(z));
        AssertJUnit.assertTrue(z.getColor().hasBlack() && z.getType().hasSubtype("Zombie") && z.hasKeyword(Keyword.DECAYED));
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("lost 1 life", 19, me.getLife());
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));

        newGame();
        lands("Swamp", 2, me);
        final Card st = grave("Stitch Cadaver", me);
        final Card pitch = hand("Woolly Thoctar", me);
        cast(me, withOptionalCosts(current(st)), null);
        AssertJUnit.assertTrue("jump-start exiles it", in(st, ZoneType.Exile));
        AssertJUnit.assertTrue("discarded a card", in(pitch, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).size());
    }

    @Test
    public void stitchedThug() {
        newGame();
        final Card myElf = creature("Arbor Elf", me);
        final Card theirElf = creature("Arbor Elf", opp);
        final Card myCard = hand("Woolly Thoctar", me);
        final Card theirCard = hand("Woolly Thoctar", opp);
        choices(me).prefer = e -> named(e, "Arbor Elf") || named(e, "Woolly Thoctar");
        choices(opp).prefer = e -> named(e, "Arbor Elf") || named(e, "Woolly Thoctar");
        final Card thug = enter("Stitched Thug", me);
        choices(me).prefer = null;
        choices(opp).prefer = null;
        AssertJUnit.assertEquals(302, pt(current(thug)));
        AssertJUnit.assertTrue("each player sacrificed a creature", in(myElf, ZoneType.Graveyard) && in(theirElf, ZoneType.Graveyard));
        AssertJUnit.assertTrue("each player discarded a card", in(myCard, ZoneType.Graveyard) && in(theirCard, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the Thug stays", in(thug, ZoneType.Battlefield));
    }
}
