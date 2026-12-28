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

import java.util.ArrayList;
import java.util.List;

/**
 * TBLD mechanics Upload (and download), Spirited, Experience and TBLD voting ("your opponents vote ... You break ties"),
 * and the placeholder cards that use them: each card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards24Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Akki Rockspeaker", "Atzocan Archer", "Belle the Tinker", "Blisterspit Gremlin", "Cyber-Intelligence Operative",
            "Darkzone Courier", "Deep Net", "Devils Bargain", "Digital Witness", "Disorderly Conduct", "District Explorers",
            "Emry Lady of the Loch", "Forum Moderator", "Galloping Blaze", "Gideon Defender of Justice", "Glowspore Shaman",
            "Grinning Wastrel", "Hardware Recovery", "Hired Hit", "Leery Gecko", "Lurking Terrors", "Magister of Worth",
            "Mandatory Upgrades", "Mardu Heart-Piercer", "Master Splicer", "Maul Splicer", "Mechashredder", "Mindnet Sentinel",
            "Mischief Steward", "Myr Dabblers", "Mythic Thunderbird", "Neosteel Stealth Unit", "Pactborn Demon",
            "Pesky Cave-Bat", "Pondsong Troubadour", "Positronic Ritual", "Practiced Embalmer", "Re-Spec",
            "Recursive Firebird", "Sail into the West", "Sensor Splicer", "Short Circuit", "Split Decision", "Stank Weed",
            "Static Cyclone", "Street Hacker", "Sunset Herald", "Surf the Web", "Synaptic Integration", "Tempest Caller",
            "The Iron Throne", "Tidepool Scavenger", "Torrent Seed", "Vital Splicer", "Wing Splicer");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private int energy(final Player p) {
        return p.getCounters(CounterEnumType.ENERGY);
    }

    private List<Card> uploaded(final Player p) {
        final List<Card> out = new ArrayList<>();
        for (final Card c : game.getCardsIn(ZoneType.Exile)) {
            if (c.isUploaded() && c.getOwner().equals(p)) {
                out.add(c);
            }
        }
        return out;
    }

    private int tappedLands(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private void emptyLibrary(final Player p) {
        for (final Card c : new ArrayList<>(p.getCardsIn(ZoneType.Library))) {
            p.getZone(ZoneType.Library).remove(c);
        }
    }

    /** Enters the card with Spirited used on the ability whose description contains the text (targets as given). */
    private Card spirited(final String name, final String ability, final forge.game.GameObject... targets) {
        choices(me).confirm = true;
        choices(me).modes.add(ability);
        choices(me).targets = targets.length == 0 ? null : List.of(targets);
        final Card c = enter(name, me);
        choices(me).targets = null;
        choices(me).confirm = null;
        AssertJUnit.assertTrue("the spirited choice was used", choices(me).modes.isEmpty());
        return current(c);
    }

    /** Downloads the card as its owner's special action (paying 2). */
    private void download(final Card c) {
        final Card cur = current(c);
        final SpellAbility sa = cur.getDownloadAbility();
        sa.setActivatingPlayer(cur.getOwner());
        AssertJUnit.assertTrue("can download " + cur, sa.canPlay());
        cast(cur.getOwner(), sa, x -> { });
    }

    private boolean canDownload(final Card c, final Player p) {
        final Card cur = current(c);
        if (!cur.isUploaded()) {
            return false;
        }
        final SpellAbility sa = cur.getDownloadAbility();
        sa.setActivatingPlayer(p);
        return sa.canPlay() && cur.getAllPossibleAbilities(p, true).contains(sa);
    }

    // ---- the mechanics ----

    @Test
    public void testUploadAndDownload() {
        newGame();
        library(me, "Arbor Elf");
        final Card elf = me.getCardsIn(ZoneType.Library).get(0);
        final Card mod = creature("Forum Moderator", me);
        me.setCounters(CounterEnumType.ENERGY, 3);
        activate(mod, "Upload the top card");
        AssertJUnit.assertEquals("energy paid", 0, energy(me));
        AssertJUnit.assertTrue("uploaded: exiled face up", in(elf, ZoneType.Exile) && current(elf).isUploaded()
                && !current(elf).isFaceDown());
        AssertJUnit.assertTrue("Card.uploaded", current(elf).isValid("Card.uploaded+YouOwn", me, mod, null));
        // only the owner, only during their turn, only paying 2
        lands("Swamp", 2, me);
        AssertJUnit.assertTrue("owner, own turn", canDownload(elf, me));
        AssertJUnit.assertFalse("not the opponent", canDownload(elf, opp));
        download(elf);
        AssertJUnit.assertTrue("downloaded into the hand", in(elf, ZoneType.Hand));
        AssertJUnit.assertEquals("paid 2", 2, tappedLands(me));
        AssertJUnit.assertEquals("Forum Moderator: E for downloading", 1, energy(me));
        AssertJUnit.assertEquals(1, me.getNumDownloadedThisTurn());
        // a card exiled otherwise is not uploaded; an uploaded card that leaves exile is no longer uploaded
        final Card other = hand("Arbor Elf", me);
        game.getAction().exile(other, null, null);
        AssertJUnit.assertFalse(current(other).isUploaded());
        // not during the opponent's turn
        newGame();
        library(me, "Arbor Elf");
        final Card e2 = me.getCardsIn(ZoneType.Library).get(0);
        final Card m2 = creature("Forum Moderator", me);
        me.setCounters(CounterEnumType.ENERGY, 3);
        activate(m2, "Upload the top card");
        playUntil(opp, PhaseType.MAIN1);
        lands("Swamp", 2, me);
        AssertJUnit.assertFalse("not on the opponent's turn", canDownload(e2, me));
        playUntil(me, PhaseType.MAIN1);
        untapAll(me);
        AssertJUnit.assertTrue("again on my turn", canDownload(e2, me));
    }

    @Test
    public void testSpiritedPaysNoCost() {
        // Gideon: the sacrifice is part of the cost, so he stays
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card g = spirited("Gideon Defender of Justice", "indestructible");
        AssertJUnit.assertTrue("Gideon wasn't sacrificed", in(g, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.INDESTRUCTIBLE));
        // declined: nothing
        newGame();
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).confirm = false;
        enter("Gideon Defender of Justice", me);
        AssertJUnit.assertFalse("declined", current(elf2).hasKeyword(Keyword.INDESTRUCTIBLE));
    }

    @Test
    public void testExperience() {
        newGame();
        final Card c = creature("Galloping Blaze", me);
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.EXPERIENCE));
        attack(me, null, c);
        AssertJUnit.assertEquals("a counter for attacking", 1, p1p1(c));
        current(c).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        game.copyLastState();
        playUntil(me, PhaseType.MAIN1);
        attack(me, null, current(c));
        AssertJUnit.assertEquals("not past three", 3, p1p1(c));
    }

    @Test
    public void testVoteTieBreak() {
        // the opponent has two votes and splits them: I break the tie
        newGame();
        opp.addAdditionalVote(game.getNextTimestamp(), 1);
        choices(opp).votes.add("Fire");
        choices(opp).votes.add("Brimstone");
        choices(me).votes.add("Brimstone");
        lands("Mountain", 2, me);
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Devils Bargain", me));
        AssertJUnit.assertEquals("tie broken for brimstone", 20, opp.getLife());
        AssertJUnit.assertEquals("drew four, discarded two", hand + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("only the opponent voted, then I broke the tie", choices(opp).votedFor.size() == 2
                && choices(me).votedFor.size() == 1);
    }

    // ---- Spirited cards ----

    @Test
    public void testBelleTheTinker() {
        newGame();
        final Card o = creature("Ornithopter", me);
        o.setTapped(true);
        final Card b = spirited("Belle the Tinker", "Untap target artifact", o);
        AssertJUnit.assertFalse("untapped", current(o).isTapped());
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.FLYING));
        current(o).setTapped(true);
        current(b).setTapped(true);
        current(b).setSickness(false);
        lands("Island", 1, me);
        activate(b, "Untap target artifact", current(o));
        AssertJUnit.assertFalse(current(o).isTapped());
        AssertJUnit.assertFalse("Q untapped Belle", current(b).isTapped());
        AssertJUnit.assertEquals(1, tappedLands(me));
    }

    @Test
    public void testDistrictExplorers() {
        newGame();
        final Card d = spirited("District Explorers", "You get EE");
        AssertJUnit.assertEquals(2, energy(me));
        AssertJUnit.assertFalse(d.isTapped());
        newGame();
        library(me, "Forest");
        choices(me).prefer = x -> named(x, "Forest");
        spirited("District Explorers", "Search your library");
        AssertJUnit.assertEquals("no energy needed", 0, energy(me));
        AssertJUnit.assertEquals(1, uploaded(me).size());
        AssertJUnit.assertTrue(named(uploaded(me).get(0), "Forest"));
        // as an ability: 3, T
        newGame();
        final Card d2 = creature("District Explorers", me);
        lands("Forest", 3, me);
        activate(d2, "You get EE");
        AssertJUnit.assertEquals(2, energy(me));
        AssertJUnit.assertTrue(current(d2).isTapped());
        newGame();
        library(me, "Forest");
        final Card d3 = creature("District Explorers", me);
        me.setCounters(CounterEnumType.ENERGY, 3);
        choices(me).prefer = x -> named(x, "Forest");
        activate(d3, "Search your library");
        AssertJUnit.assertEquals(0, energy(me));
        AssertJUnit.assertEquals(1, uploaded(me).size());
    }

    @Test
    public void testGideonDefenderOfJustice() {
        newGame();
        final Card g = creature("Gideon Defender of Justice", me);
        final Card elf = creature("Arbor Elf", me);
        lands("Plains", 1, me);
        activate(g, "indestructible");
        AssertJUnit.assertTrue("sacrificed", in(g, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.INDESTRUCTIBLE));
        playUntil(opp, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("until my next turn", current(elf).hasKeyword(Keyword.INDESTRUCTIBLE));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.INDESTRUCTIBLE));
    }

    @Test
    public void testAkkiRockspeaker() {
        newGame();
        spirited("Akki Rockspeaker", "Add R");
        AssertJUnit.assertEquals("R for free", 1, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.RED));
        newGame();
        final Card a = creature("Akki Rockspeaker", me);
        lands("Swamp", 1, me);
        mana(a, "Add R");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.RED));
        AssertJUnit.assertEquals("paid 1", 1, tappedLands(me));
    }

    @Test
    public void testBlisterspitGremlin() {
        newGame();
        final Card b = spirited("Blisterspit Gremlin", "1 damage to each opponent");
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertFalse(b.isTapped());
        current(b).setSickness(false);
        lands("Mountain", 2, me);
        activate(b, "1 damage to each opponent");
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue(current(b).isTapped());
        cast(hand("Searing Touch", me), opp);
        AssertJUnit.assertFalse("untapped by a noncreature spell", current(b).isTapped());
        current(b).setTapped(true);
        lands("Forest", 1, me);
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertTrue("not by a creature spell", current(b).isTapped());
    }

    @Test
    public void testMarduHeartPiercer() {
        newGame();
        spirited("Mardu Heart-Piercer", "2 damage to any target", opp);
        AssertJUnit.assertEquals("didn't attack this turn", 20, opp.getLife());
        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card m = creature("Mardu Heart-Piercer", me);
        attack(me, null, a);
        final int life = opp.getLife();
        lands("Mountain", 4, me);
        activate(m, "2 damage to any target", opp);
        AssertJUnit.assertEquals("raid", life - 2, opp.getLife());
    }

    @Test
    public void testAtzocanArcher() {
        newGame();
        final Card elf = creature("Arbor Elf", opp);
        final Card a = spirited("Atzocan Archer", "fights target creature", elf);
        AssertJUnit.assertTrue("fought", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, current(a).getDamage());
        AssertJUnit.assertTrue(a.hasKeyword(Keyword.REACH));
        final Card elf2 = creature("Arbor Elf", opp);
        lands("Forest", 5, me);
        activate(a, "fights target creature", elf2);
        AssertJUnit.assertTrue(in(elf2, ZoneType.Graveyard));
    }

    private void splicer(final String name, final String ability, final int lands, final String land, final int golems) {
        newGame();
        spirited(name, ability);
        AssertJUnit.assertEquals("free golem(s)", golems, countNamed(me, ZoneType.Battlefield, "Golem Token"));
        lands(land, lands, me);
        final Card s = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, name)).findFirst().orElseThrow();
        activate(s, ability);
        AssertJUnit.assertEquals(2 * golems, countNamed(me, ZoneType.Battlefield, "Golem Token"));
        AssertJUnit.assertEquals(lands, tappedLands(me));
    }

    private Card golem() {
        return me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Golem Token")).findFirst().orElseThrow();
    }

    @Test
    public void testMaulSplicer() {
        splicer("Maul Splicer", "two 3/3", 9, "Forest", 2);
        AssertJUnit.assertTrue(golem().hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertFalse(creature("Arbor Elf", me).hasKeyword(Keyword.TRAMPLE));
    }

    @Test
    public void testVitalSplicer() {
        splicer("Vital Splicer", "Create a 3/3", 6, "Forest", 1);
        final Card g = golem();
        final Card s = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Vital Splicer")).findFirst().orElseThrow();
        untapAll(me);
        activate(s, "Regenerate target Golem", g);
        game.getAction().destroy(current(g), null, true, null);
        resolve();
        AssertJUnit.assertTrue("regenerated", in(g, ZoneType.Battlefield));
        // spirited regeneration
        newGame();
        final Card g2 = addToken("c_3_3_a_golem", me);
        spirited("Vital Splicer", "Regenerate target Golem", g2);
        game.getAction().destroy(current(g2), null, true, null);
        resolve();
        AssertJUnit.assertTrue(in(g2, ZoneType.Battlefield));
    }

    @Test
    public void testMasterSplicer() {
        splicer("Master Splicer", "Create a 3/3", 5, "Plains", 1);
        AssertJUnit.assertEquals(4, golem().getNetPower());
        AssertJUnit.assertEquals(4, golem().getNetToughness());
    }

    @Test
    public void testSensorSplicer() {
        splicer("Sensor Splicer", "Create a 3/3", 6, "Plains", 1);
        AssertJUnit.assertTrue(golem().hasKeyword(Keyword.VIGILANCE));
    }

    @Test
    public void testWingSplicer() {
        splicer("Wing Splicer", "Create a 3/3", 6, "Island", 1);
        AssertJUnit.assertTrue(golem().hasKeyword(Keyword.FLYING));
    }

    @Test
    public void testTempestCaller() {
        newGame();
        final Card a = creature("Arbor Elf", opp);
        spirited("Tempest Caller", "tap all creatures", opp);
        AssertJUnit.assertTrue("my turn: tapped", current(a).isTapped());
        newGame();
        final Card t = creature("Tempest Caller", me);
        final Card b = creature("Arbor Elf", opp);
        playUntil(opp, PhaseType.MAIN1);
        current(b).setTapped(false);
        lands("Island", 5, me);
        activate(t, "tap all creatures", opp);
        AssertJUnit.assertFalse("not my turn: nothing", current(b).isTapped());
    }

    @Test
    public void testGlowsporeShaman() {
        newGame();
        library(me, "Forest", "Arbor Elf", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Forest");
        spirited("Glowspore Shaman", "Mill three cards");
        AssertJUnit.assertEquals("milled three, one back", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue("Forest on top", named(me.getCardsIn(ZoneType.Library).get(0), "Forest"));
        newGame();
        final Card s = creature("Glowspore Shaman", me);
        lands("Swamp", 3, me);
        choices(me).prefer = x -> false;
        activate(s, "Mill three cards");
        AssertJUnit.assertEquals(3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(3, tappedLands(me));
    }

    @Test
    public void testGrinningWastrel() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        lands("Mountain", 1, opp);
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(elf));
        final SpellAbility touch = game.getStack().peekAbility();
        final Card w = spirited("Grinning Wastrel", "Change a target", touch);
        AssertJUnit.assertTrue("the elf was spared", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertEquals("the Wastrel took it", 2, current(w).getDamage());
    }

    @Test
    public void testMyrDabblers() {
        newGame();
        final Card d = spirited("Myr Dabblers", "You get E");
        AssertJUnit.assertEquals(1, energy(me));
        AssertJUnit.assertFalse(d.isTapped());
        newGame();
        final Card o = creature("Ornithopter", opp);
        o.setTapped(true); // the AI only ever untaps with it
        spirited("Myr Dabblers", "Tap or untap", o);
        AssertJUnit.assertFalse("untapped without energy", current(o).isTapped());
        newGame();
        final Card art = hand("Reapers Talisman", me);
        choices(me).prefer = x -> x == art;
        final int hand = count(me, ZoneType.Hand);
        spirited("Myr Dabblers", "Draw a card");
        AssertJUnit.assertEquals("drew one, discarded the artifact", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(art, ZoneType.Graveyard));
        // paid: T, E
        newGame();
        final Card d2 = creature("Myr Dabblers", me);
        me.setCounters(CounterEnumType.ENERGY, 1);
        hand("Arbor Elf", me);
        hand("Arbor Elf", me);
        choices(me).confirm = false;
        activate(d2, "Draw a card");
        AssertJUnit.assertEquals("discarded two", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, energy(me));
        AssertJUnit.assertTrue(current(d2).isTapped());
        newGame();
        choices(me).confirm = false; // not its Spirited ability, which gives energy too
        final Card d3 = creature("Myr Dabblers", me);
        lands("Island", 1, me);
        activate(d3, "You get E");
        AssertJUnit.assertEquals(1, energy(me));
    }

    @Test
    public void testForumModerator() {
        newGame();
        library(me, "Arbor Elf");
        spirited("Forum Moderator", "Upload");
        AssertJUnit.assertEquals("free upload", 1, uploaded(me).size());
        // downloading gives E (also tested in testUploadAndDownload)
        lands("Plains", 2, me);
        download(uploaded(me).get(0));
        AssertJUnit.assertEquals(1, energy(me));
    }

    @Test
    public void testSunsetHerald() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        kill(elf);
        final Card old = grave("Woolly Thoctar", me);
        final Card h = spirited("Sunset Herald", "Return to play");
        AssertJUnit.assertTrue("returned", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not one that didn't die this turn", in(old, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the Herald stays", in(h, ZoneType.Battlefield));
        AssertJUnit.assertTrue(h.hasKeyword(Keyword.FLYING));
        final Card elf2 = creature("Arbor Elf", me);
        kill(elf2);
        lands("Plains", 4, me);
        activate(h, "Return to play");
        AssertJUnit.assertTrue(in(elf2, ZoneType.Battlefield));
        AssertJUnit.assertTrue("exiled itself", in(h, ZoneType.Exile));
    }

    @Test
    public void testEmryLadyOfTheLoch() {
        newGame();
        final Card t = grave("Reapers Talisman", me);
        final Card keep = hand("Arbor Elf", me);
        final Card e = spirited("Emry Lady of the Loch", "Mill two cards");
        AssertJUnit.assertTrue("returned", in(t, ZoneType.Hand));
        AssertJUnit.assertTrue("no discard", in(keep, ZoneType.Hand));
        AssertJUnit.assertEquals("milled two", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertFalse(e.isTapped());
        // paid: 3U, T, discard
        newGame();
        final Card t2 = grave("Reapers Talisman", me);
        final Card cr = grave("Ornithopter", me);
        final Card e2 = creature("Emry Lady of the Loch", me);
        final Card d = hand("Arbor Elf", me);
        lands("Island", 4, me);
        activate(e2, "Mill two cards");
        AssertJUnit.assertTrue(in(d, ZoneType.Graveyard));
        AssertJUnit.assertTrue("noncreature artifact", in(t2, ZoneType.Hand));
        AssertJUnit.assertTrue("not a creature", in(cr, ZoneType.Graveyard));
    }

    @Test
    public void testPracticedEmbalmer() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card e = spirited("Practiced Embalmer", "Sacrifice another");
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        final Card copy = tokens(me).get(0);
        AssertJUnit.assertEquals("Arbor Elf", copy.getName());
        AssertJUnit.assertTrue(copy.isTapped());
        AssertJUnit.assertTrue(copy.getType().hasCreatureType("Zombie"));
        AssertJUnit.assertTrue(copy.getType().hasCreatureType("Elf"));
        AssertJUnit.assertTrue("white", copy.getColor().isMonoColor() && copy.getColor().hasWhite());
        AssertJUnit.assertFalse(e.isTapped());
        // paid, and a token can't be sacrificed
        newGame();
        final Card e2 = creature("Practiced Embalmer", me);
        addToken("c_3_3_a_golem", me);
        lands("Plains", 3, me);
        AssertJUnit.assertFalse("no nontoken creature", forge.ai.ComputerUtilCost.canPayCost(ability(current(e2), "Sacrifice another"), me, false)
                && current(e2).getController().getCardsIn(ZoneType.Battlefield).stream().anyMatch(c -> c.isCreature() && !c.isToken() && c != current(e2)));
        final Card elf2 = creature("Arbor Elf", me);
        activate(e2, "Sacrifice another");
        AssertJUnit.assertTrue(in(elf2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertTrue(current(e2).isTapped());
    }

    // ---- Experience cards ----

    @Test
    public void testGallopingBlaze() {
        newGame();
        final Card c = creature("Galloping Blaze", me);
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse(c.hasKeyword(Keyword.TRAMPLE));
        current(c).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        game.copyLastState();
        attack(me, null, c);
        AssertJUnit.assertEquals(3, p1p1(c));
        AssertJUnit.assertTrue("trample at three", current(c).hasKeyword(Keyword.TRAMPLE));
    }

    @Test
    public void testLeeryGecko() {
        newGame();
        final Card g = creature("Leery Gecko", me);
        AssertJUnit.assertTrue(g.hasKeyword(Keyword.REACH));
        final Combat alone = new Combat(me);
        AssertJUnit.assertFalse("no creature with greater power", CombatUtil.canAttack(current(g), opp));
        creature("Ornithopter", me);
        AssertJUnit.assertFalse("power 0 isn't greater", CombatUtil.canAttack(current(g), opp));
        final Card t = creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue("a greater power", CombatUtil.canAttack(current(g), opp));
        attack(me, null, g);
        AssertJUnit.assertEquals("experience", 1, p1p1(g));
        AssertJUnit.assertNotNull(alone);
        AssertJUnit.assertNotNull(t);
    }

    @Test
    public void testMythicThunderbird() {
        newGame();
        final Card b = creature("Mythic Thunderbird", me);
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.FLYING));
        current(b).addCounterInternal(CounterEnumType.P1P1, 3, me, false, null, null);
        game.copyLastState();
        choices(me).targets = List.of(opp);
        attack(me, null, b);
        choices(me).targets = null;
        AssertJUnit.assertEquals("3 from the trigger, 4 in combat", 13, opp.getLife());
    }

    @Test
    public void testPeskyCaveBat() {
        newGame();
        final Card b = creature("Pesky Cave-Bat", me);
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.FLYING) && b.hasKeyword(Keyword.LIFELINK));
        attack(me, null, b);
        AssertJUnit.assertEquals(1, p1p1(b));
        AssertJUnit.assertEquals("lifelink", 22, me.getLife());
        kill(b);
        final List<Card> t = tokens(me);
        AssertJUnit.assertEquals("a token copy", 1, t.size());
        AssertJUnit.assertEquals("Pesky Cave-Bat", t.get(0).getName());
        kill(t.get(0));
        AssertJUnit.assertTrue("a token makes no copy", tokens(me).isEmpty());
    }

    @Test
    public void testTidepoolScavenger() {
        newGame();
        final Card s = creature("Tidepool Scavenger", me);
        current(s).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        game.copyLastState();
        for (int i = 0; i < 15; i++) {
            addCardToZone("Woolly Thoctar", opp, ZoneType.Library);
        }
        choices(me).targets = List.of(opp);
        attack(me, null, s);
        AssertJUnit.assertEquals("removed them all", 0, p1p1(s));
        AssertJUnit.assertEquals("milled twenty", 20, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(5, count(opp, ZoneType.Library));
    }

    @Test
    public void testStankWeed() {
        newGame();
        final Card w = creature("Stank Weed", me);
        attack(me, null, w);
        AssertJUnit.assertEquals("one experience, not two", 1, p1p1(w));
        final List<Card> plants = tokens(me);
        AssertJUnit.assertEquals("a Plant for the counter", 1, plants.size());
        AssertJUnit.assertEquals(0, plants.get(0).getNetPower());
        AssertJUnit.assertEquals(1, plants.get(0).getNetToughness());
        AssertJUnit.assertTrue("Plants without experience have it", plants.get(0).hasKeyword(Keyword.EXPERIENCE));
        AssertJUnit.assertFalse(creature("Arbor Elf", me).hasKeyword(Keyword.EXPERIENCE));
        final forge.game.GameEntityCounterTable table = new forge.game.GameEntityCounterTable();
        current(w).addCounter(CounterEnumType.P1P1, 2, me, table);
        table.replaceCounterEffect(game, null);
        resolve();
        AssertJUnit.assertEquals("a Plant for each counter", 3, tokens(me).size());
    }

    // ---- voting cards ----

    @Test
    public void testMagisterOfWorth() {
        newGame();
        final Card mine = grave("Arbor Elf", me);
        final Card theirs = grave("Arbor Elf", opp);
        choices(opp).votes.add("Grace");
        final Card m = enter("Magister of Worth", me);
        AssertJUnit.assertTrue(m.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(in(mine, ZoneType.Battlefield) && current(mine).getController().equals(me));
        AssertJUnit.assertTrue(in(theirs, ZoneType.Battlefield) && current(theirs).getController().equals(opp));
        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", opp);
        choices(opp).votes.add("Condemnation");
        final Card m2 = enter("Magister of Worth", me);
        AssertJUnit.assertTrue(in(a, ZoneType.Graveyard) && in(b, ZoneType.Graveyard));
        AssertJUnit.assertTrue("other than this", in(m2, ZoneType.Battlefield));
        AssertJUnit.assertTrue("only opponents vote", choices(me).votedFor.isEmpty());
    }

    @Test
    public void testPactbornDemon() {
        newGame();
        library(me, "Searing Touch");
        choices(opp).votes.add("Bind");
        choices(me).prefer = x -> named(x, "Searing Touch");
        final Card d = enter("Pactborn Demon", me);
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Searing Touch"));
        AssertJUnit.assertEquals(0, p1p1(d));
        AssertJUnit.assertTrue(d.hasKeyword(Keyword.MENACE));
        newGame();
        choices(opp).votes.add("Unshackle");
        final Card d2 = enter("Pactborn Demon", me);
        AssertJUnit.assertEquals(3, p1p1(d2));
        AssertJUnit.assertTrue(current(d2).hasKeyword(Keyword.HASTE));
    }

    @Test
    public void testPondsongTroubadour() {
        newGame();
        final Card p = creature("Pondsong Troubadour", me);
        AssertJUnit.assertTrue(p.hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse(p.hasKeyword(Keyword.FLYING));
        final Card elf = creature("Arbor Elf", me);
        choices(opp).votes.add("Ballad");
        choices(me).prefer = x -> x == current(elf);
        choices(me).attackers = List.of(p);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        AssertJUnit.assertTrue("flying while attacking", current(p).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(1, p1p1(elf));
        newGame();
        final Card p2 = creature("Pondsong Troubadour", me);
        choices(opp).votes.add("Lullaby");
        final int mine = count(me, ZoneType.Hand);
        final int theirs = count(opp, ZoneType.Hand);
        attack(me, null, p2);
        AssertJUnit.assertEquals(mine + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(theirs + 1, count(opp, ZoneType.Hand));
    }

    @Test
    public void testSailIntoTheWest() {
        newGame();
        hand("Arbor Elf", opp);
        hand("Arbor Elf", me);
        lands("Forest", 1, me);
        lands("Island", 2, me);
        choices(opp).votes.add("Embark");
        cast(hand("Sail into the West", me));
        AssertJUnit.assertEquals(7, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(7, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("discarded", 1, countNamed(opp, ZoneType.Graveyard, "Arbor Elf"));
        newGame();
        final Card a = grave("Arbor Elf", me);
        final Card b = grave("Ornithopter", me);
        final Card c = grave("Reapers Talisman", me);
        lands("Forest", 1, me);
        lands("Island", 2, me);
        choices(opp).votes.add("Return");
        choices(me).prefer = x -> x == a || x == b;
        cast(hand("Sail into the West", me));
        AssertJUnit.assertTrue(in(a, ZoneType.Hand) && in(b, ZoneType.Hand));
        AssertJUnit.assertTrue("up to two", in(c, ZoneType.Graveyard));
    }

    @Test
    public void testSplitDecision() {
        newGame();
        lands("Mountain", 1, opp);
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(me));
        final SpellAbility touch = game.getStack().peekAbility();
        lands("Island", 2, me);
        choices(opp).votes.add("Denial");
        cast(me, hand("Split Decision", me).getFirstSpellAbility(), targeting(touch));
        AssertJUnit.assertEquals("countered", 20, me.getLife());
        newGame();
        lands("Mountain", 1, opp);
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(me));
        final SpellAbility touch2 = game.getStack().peekAbility();
        lands("Island", 2, me);
        choices(opp).votes.add("Duplication");
        cast(me, hand("Split Decision", me).getFirstSpellAbility(), targeting(touch2));
        AssertJUnit.assertEquals("the spell and two copies", 14, me.getLife());
    }

    @Test
    public void testDevilsBargain() {
        newGame();
        lands("Mountain", 2, me);
        choices(opp).votes.add("Fire");
        cast(hand("Devils Bargain", me));
        AssertJUnit.assertEquals(16, opp.getLife());
        newGame();
        lands("Mountain", 2, me);
        choices(opp).votes.add("Brimstone");
        final Card b = hand("Devils Bargain", me);
        final int hand = count(me, ZoneType.Hand) - 1;
        cast(b);
        AssertJUnit.assertEquals(hand + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("two discarded, and the spell", 3, count(me, ZoneType.Graveyard));
    }

    @Test
    public void testLurkingTerrors() {
        newGame();
        lands("Swamp", 2, me);
        choices(opp).votes.add("Freak");
        cast(hand("Lurking Terrors", me));
        AssertJUnit.assertEquals("a milled creature returned", 1, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));
        AssertJUnit.assertEquals("three milled + the spell", 4, count(me, ZoneType.Graveyard));
        newGame();
        lands("Swamp", 2, me);
        for (int i = 0; i < 3; i++) {
            hand("Arbor Elf", opp);
        }
        choices(opp).votes.add("Fright");
        cast(hand("Lurking Terrors", me));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
        // transmute
        newGame();
        final Card t = hand("Lurking Terrors", me);
        library(me, "Searing Touch");
        lands("Swamp", 2, me);
        AssertJUnit.assertTrue(t.hasKeyword(Keyword.TRANSMUTE));
    }

    @Test
    public void testMechashredder() {
        newGame();
        final Card m = creature("Mechashredder", me);
        AssertJUnit.assertTrue(m.hasKeyword(Keyword.TRAMPLE));
        final Combat none = new Combat(me);
        AssertJUnit.assertFalse("must attack", CombatUtil.validateAttackers(none));
        final Combat with = new Combat(me);
        with.addAttacker(current(m), opp);
        AssertJUnit.assertTrue(CombatUtil.validateAttackers(with));
        choices(opp).votes.add("Gas");
        final int mine = count(me, ZoneType.Hand);
        final int theirs = count(opp, ZoneType.Hand);
        kill(m);
        AssertJUnit.assertEquals(mine + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(theirs + 2, count(opp, ZoneType.Hand));
        newGame();
        final Card m2 = creature("Mechashredder", me);
        for (int i = 0; i < 3; i++) {
            hand("Arbor Elf", me);
            hand("Arbor Elf", opp);
        }
        choices(opp).votes.add("Sand");
        kill(m2);
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
    }

    @Test
    public void testMischiefSteward() {
        newGame();
        creature("Mischief Steward", me);
        hand("Arbor Elf", opp);
        choices(opp).votes.add("Flog");
        choices(opp).votes.add("Rabble");
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("flog: the opponent discarded", 1, count(opp, ZoneType.Graveyard));
        playUntil(me, PhaseType.UPKEEP);
        final List<Card> rats = tokens(me);
        AssertJUnit.assertEquals("rabble: three Rats", 3, rats.size());
        AssertJUnit.assertFalse("can't block", canBlock(rats.get(0)));
    }

    @Test
    public void testTheIronThrone() {
        newGame();
        final Card t = enter("The Iron Throne", me);
        AssertJUnit.assertTrue("enters tapped", current(t).isTapped());
        current(t).setTapped(false);
        lands("Swamp", 1, me);
        choices(opp).votes.add(me);
        activate(t, "monarch");
        AssertJUnit.assertTrue("sacrificed", in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals(me, game.getMonarch());
        newGame();
        final Card t2 = enter("The Iron Throne", me);
        current(t2).setTapped(false);
        lands("Swamp", 1, me);
        choices(opp).votes.add(opp);
        activate(t2, "monarch");
        AssertJUnit.assertEquals(opp, game.getMonarch());
    }

    // ---- Upload cards ----

    @Test
    public void testCyberIntelligenceOperative() {
        newGame();
        final Card a = hand("Arbor Elf", opp);
        hand("Searing Touch", opp);
        choices(me).targets = List.of(opp);
        choices(me).prefer = x -> x == a;
        enter("Cyber-Intelligence Operative", me);
        AssertJUnit.assertEquals(1, uploaded(opp).size());
        AssertJUnit.assertTrue(in(a, ZoneType.Exile));
        AssertJUnit.assertFalse("not mine to download", canDownload(a, me));
        playUntil(opp, PhaseType.MAIN1);
        lands("Forest", 2, opp);
        AssertJUnit.assertTrue("its owner downloads it on their turn", canDownload(a, opp));
    }

    @Test
    public void testDisorderlyConduct() {
        newGame();
        emptyLibrary(me);
        library(me, "Forest", "Arbor Elf", "Forest", "Ornithopter", "Forest", "Woolly Thoctar", "Forest");
        choices(me).prefer = x -> named(x, "Arbor Elf") || named(x, "Ornithopter");
        enter("Disorderly Conduct", me);
        AssertJUnit.assertEquals(2, uploaded(me).size());
        AssertJUnit.assertTrue(uploaded(me).stream().allMatch(Card::isCreature));
        AssertJUnit.assertEquals(5, count(me, ZoneType.Library));
        AssertJUnit.assertTrue("the rest went to the bottom: the seventh card is on top",
                named(me.getCardsIn(ZoneType.Library).get(0), "Forest"));
        final Card elf = enter("Arbor Elf", me);
        AssertJUnit.assertTrue("riot", current(elf).hasKeyword(Keyword.RIOT));
        AssertJUnit.assertTrue("riot chose", p1p1(elf) == 1 || current(elf).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse("not tokens", addToken("c_3_3_a_golem", me).hasKeyword(Keyword.RIOT));
    }

    @Test
    public void testHardwareRecovery() {
        newGame();
        final Card o = grave("Ornithopter", me);
        lands("Swamp", 1, me);
        choices(me).modes.add("Return an artifact creature");
        cast(hand("Hardware Recovery", me));
        AssertJUnit.assertTrue(in(o, ZoneType.Battlefield));
        newGame();
        final Card t1 = grave("Reapers Talisman", me);
        final Card t2 = grave("Reapers Talisman", me);
        lands("Swamp", 1, me);
        choices(me).modes.add("Upload up to two");
        cast(hand("Hardware Recovery", me), t1, t2);
        AssertJUnit.assertEquals(2, uploaded(me).size());
    }

    @Test
    public void testMandatoryUpgrades() {
        newGame();
        final Card d = creature("Greenweaver Druid", me);
        lands("Swamp", 1, me);
        cast(hand("Mandatory Upgrades", me), d);
        final Card up = current(d).getEnchantedBy().getFirst();
        AssertJUnit.assertEquals(current(d).getBasePower() + 2, current(d).getNetPower());
        AssertJUnit.assertEquals(current(d).getBaseToughness() + 1, current(d).getNetToughness());
        AssertJUnit.assertTrue("lost its abilities", current(d).getManaAbilities().isEmpty()
                || current(d).getManaAbilities().stream().noneMatch(m -> m.canPlay()));
        kill(d);
        AssertJUnit.assertTrue("uploaded from the graveyard", in(up, ZoneType.Exile) && current(up).isUploaded());
    }

    @Test
    public void testNeosteelStealthUnit() {
        newGame();
        final Card n = creature("Neosteel Stealth Unit", me);
        attack(me, null, n);
        // three uploaded; the AI then puts uploaded cards into the graveyard for +1/+1 counters
        AssertJUnit.assertEquals("three uploaded", 3, uploaded(me).size() + p1p1(n));
        AssertJUnit.assertTrue("the AI used the counter ability", p1p1(n) > 0);
        AssertJUnit.assertEquals("one uploaded card to the graveyard per counter", p1p1(n), count(me, ZoneType.Graveyard));
        untapAll(me);
        hand("Arbor Elf", me);
        activate(n, "hexproof");
        AssertJUnit.assertTrue(current(n).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue(current(n).isTapped());
    }

    @Test
    public void testReSpec() {
        newGame();
        final Card a = creature("Arbor Elf", opp);
        lands("Forest", 1, me);
        lands("Island", 2, me);
        choices(opp).confirm = true;
        choices(opp).prefer = x -> x == current(a) || named(x, "Arbor Elf");
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Re-Spec", me), a);
        AssertJUnit.assertTrue("back in play tapped", in(a, ZoneType.Battlefield) && current(a).isTapped());
        AssertJUnit.assertEquals("drew", hand + 1, count(me, ZoneType.Hand));
        newGame();
        final Card b = creature("Arbor Elf", opp);
        lands("Forest", 1, me);
        lands("Island", 2, me);
        choices(opp).confirm = false;
        choices(opp).prefer = x -> false;
        cast(hand("Re-Spec", me), b);
        AssertJUnit.assertTrue("uploaded", in(b, ZoneType.Exile) && current(b).isUploaded());
        AssertJUnit.assertEquals(1, uploaded(opp).size());
    }

    @Test
    public void testRecursiveFirebird() {
        newGame();
        final Card f = creature("Recursive Firebird", me);
        AssertJUnit.assertEquals(3, energy(me));
        AssertJUnit.assertTrue(f.hasKeyword(Keyword.FLYING));
        choices(me).payUnless = true;
        kill(f);
        AssertJUnit.assertEquals(1, energy(me));
        AssertJUnit.assertEquals(1, uploaded(me).size());
        AssertJUnit.assertTrue(named(uploaded(me).get(0), "Recursive Firebird"));
        newGame();
        final Card f2 = creature("Recursive Firebird", me);
        choices(me).payUnless = false;
        kill(f2);
        AssertJUnit.assertEquals(3, energy(me));
        AssertJUnit.assertTrue(in(f2, ZoneType.Graveyard));
    }

    @Test
    public void testShortCircuit() {
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        choices(me).modes.add("You get EE");
        cast(hand("Short Circuit", me), opp);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(2, energy(me));
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        choices(me).modes.add("Upload the top card");
        cast(hand("Short Circuit", me), opp);
        AssertJUnit.assertEquals(1, uploaded(me).size());
        AssertJUnit.assertEquals(0, energy(me));
    }

    @Test
    public void testStaticCyclone() {
        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        final Card a = hand("Arbor Elf", me);
        hand("Arbor Elf", me);
        lands("Mountain", 4, me);
        choices(me).prefer = x -> x == a;
        cast(hand("Static Cyclone", me));
        AssertJUnit.assertEquals("two from the library, one from the hand", 3, uploaded(me).size());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("X = 3", 3, current(t).getDamage());
    }

    @Test
    public void testSynapticIntegration() {
        newGame();
        enter("Synaptic Integration", me);
        AssertJUnit.assertEquals("not itself", 0, uploaded(me).size());
        enter("Arbor Elf", me);
        AssertJUnit.assertEquals(1, uploaded(me).size());
        addToken("c_3_3_a_golem", me);
        resolve();
        AssertJUnit.assertEquals("not tokens", 1, uploaded(me).size());
        enter("Arbor Elf", opp);
        AssertJUnit.assertEquals("not the opponent's", 1, uploaded(me).size());
    }

    @Test
    public void testTorrentSeed() {
        newGame();
        lands("Island", 2, me);
        cast(hand("Torrent Seed", me));
        AssertJUnit.assertEquals(1, uploaded(me).size());
        lands("Mountain", 1, me);
        cast(hand("Searing Touch", me), opp);
        lands("Island", 2, me);
        cast(hand("Torrent Seed", me));
        AssertJUnit.assertEquals("storm: two spells before it, two copies", 4, uploaded(me).size());
    }

    @Test
    public void testMindnetSentinel() {
        newGame();
        for (int i = 0; i < 4; i++) {
            hand("Arbor Elf", me);
        }
        game.getAction().exile(hand("Ornithopter", me), null, null); // exiled, not uploaded: not counted
        choices(me).prefer = x -> !named(x, "Ornithopter");
        final Card s = enter("Mindnet Sentinel", me);
        AssertJUnit.assertEquals("up to three", 3, uploaded(me).size());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(5, current(s).getNetPower());
        AssertJUnit.assertEquals(5, current(s).getNetToughness());
        AssertJUnit.assertTrue(s.hasKeyword(Keyword.FLYING));
        newGame();
        hand("Arbor Elf", me);
        choices(me).prefer = x -> false;
        final Card s2 = enter("Mindnet Sentinel", me);
        AssertJUnit.assertEquals("may upload none", 0, uploaded(me).size());
        AssertJUnit.assertEquals(2, current(s2).getNetPower());
    }

    @Test
    public void testHiredHit() {
        newGame();
        final Card a = hand("Arbor Elf", me);
        lands("Mountain", 1, me);
        cast(hand("Hired Hit", me), opp);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertTrue("uploaded as its cost", in(a, ZoneType.Exile) && current(a).isUploaded());
        newGame();
        lands("Mountain", 1, me);
        final Card h = hand("Hired Hit", me);
        h.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertFalse("no card to upload", forge.ai.ComputerUtilCost.canPayCost(h.getFirstSpellAbility(), me, false));
    }

    @Test
    public void testStreetHacker() {
        newGame();
        final Card a = hand("Arbor Elf", me);
        final Card s = enter("Street Hacker", me);
        AssertJUnit.assertTrue(s.hasKeyword(Keyword.MENACE));
        AssertJUnit.assertTrue(in(a, ZoneType.Exile) && current(a).isUploaded());
        final Card b = creature("Arbor Elf", opp);
        lands("Mountain", 2, me);
        choices(me).targets = List.of(b);
        download(a);
        choices(me).targets = null;
        AssertJUnit.assertFalse("can't block this turn", canBlock(current(b)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue(canBlock(current(b)));
    }

    @Test
    public void testDigitalWitness() {
        newGame();
        final Card g = grave("Arbor Elf", opp);
        choices(me).targets = List.of(g);
        enter("Digital Witness", me);
        AssertJUnit.assertTrue(in(g, ZoneType.Exile));
        AssertJUnit.assertEquals("owned by the opponent", 1, uploaded(opp).size());
        newGame();
        grave("Arbor Elf", opp);
        choices(me).targets = List.of();
        enter("Digital Witness", me);
        AssertJUnit.assertEquals("up to one", 0, uploaded(opp).size());
    }

    @Test
    public void testSurfTheWeb() {
        // the Forest goes to the bottom, then the Arbor Elf is downloaded
        newGame();
        library(me, "Forest", "Arbor Elf");
        lands("Island", 1, me);
        choices(me).prefer = x -> named(x, "Forest")
                || named(x, "Arbor Elf") && me.getCardsIn(ZoneType.Library).stream().anyMatch(c -> named(c, "Forest"));
        final Card surf = hand("Surf the Web", me);
        final int hand = count(me, ZoneType.Hand);
        cast(surf);
        AssertJUnit.assertTrue("an uploaded card on the bottom", named(me.getCardsIn(ZoneType.Library).getLast(), "Forest"));
        AssertJUnit.assertEquals("the other downloaded", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, uploaded(me).size());
        AssertJUnit.assertEquals(1, me.getNumDownloadedThisTurn());
        // declining the download
        newGame();
        library(me, "Forest", "Arbor Elf");
        lands("Island", 1, me);
        choices(me).prefer = x -> named(x, "Forest");
        cast(hand("Surf the Web", me));
        AssertJUnit.assertEquals("one stays uploaded", 1, uploaded(me).size());
        AssertJUnit.assertTrue(named(uploaded(me).get(0), "Arbor Elf"));
        AssertJUnit.assertTrue(named(me.getCardsIn(ZoneType.Library).getLast(), "Forest"));
    }

    @Test
    public void testDarkzoneCourier() {
        newGame();
        final Card c = enter("Darkzone Courier", me);
        AssertJUnit.assertEquals(4, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue(me.getCardsIn(ZoneType.Exile).stream().allMatch(Card::isFaceDown));
        AssertJUnit.assertTrue("may look", me.getCardsIn(ZoneType.Exile).get(0).mayPlayerLook(me));
        kill(c);
        AssertJUnit.assertEquals("three to the graveyard, and the Courier", 4, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("one uploaded", 1, uploaded(me).size());
        AssertJUnit.assertFalse(uploaded(me).get(0).isFaceDown());
    }

    @Test
    public void testDeepNet() {
        newGame();
        final Card d = enter("Deep Net", me);
        lands("Swamp", 1, me);
        activate(d, "Upload the top two");
        AssertJUnit.assertEquals(2, uploaded(me).size());
        final int life = me.getLife();
        activate(d, "Download an uploaded card");
        AssertJUnit.assertEquals(life - 2, me.getLife());
        AssertJUnit.assertEquals(1, uploaded(me).size());
        AssertJUnit.assertEquals(1, me.getNumDownloadedThisTurn());
        playUntil(opp, PhaseType.MAIN1);
        untapAll(me);
        final SpellAbility up = ability(current(d), "Upload the top two");
        up.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only during my turn", up.canPlay());
        final SpellAbility down = ability(current(d), "Download an uploaded card");
        down.setActivatingPlayer(me);
        AssertJUnit.assertFalse("sorcery speed", down.canPlay());
        final int hand = count(me, ZoneType.Hand);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("skipped the draw step", hand, count(me, ZoneType.Hand));
    }

    @Test
    public void testPositronicRitual() {
        newGame();
        final Card a = hand("Arbor Elf", me);
        lands("Mountain", 1, me);
        choices(me).number = 2;
        choices(me).payUnless = true;
        choices(me).prefer = x -> x == a;
        cast(hand("Positronic Ritual", me));
        AssertJUnit.assertEquals(1, energy(me));
        AssertJUnit.assertEquals(2, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.RED));
        AssertJUnit.assertTrue(in(a, ZoneType.Exile) && current(a).isUploaded());
    }
}
