package forge.tbld;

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

/**
 * Batch 28: the split cards that need no new mechanic: aftermath (Claim // Fame, Consign // Oblivion, Cook // Perfection,
 * Dive // Bottom, Dusk // Dawn, Hand // Mouth, Render // Dust, Settle // Rest, Struggle // Survive), fuse (Down // Dirty,
 * Give // Take, Might // Magic, Unity // Strength) and plain halves. Each test casts the faces and checks the result
 * against the card's picture.
 */
public class TbldDeckCards28Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Bounty_Barren", "Claim_Fame", "Clubs_Spades", "Consign_Oblivion", "Cook_Perfection", "Curate_Activate",
            "Debug_Unplug", "Dive_Bottom", "Down_Dirty", "Dusk_Dawn", "Exterminate_Castigate", "Give_Take", "Hand_Mouth",
            "Instruct_Ignore", "Invert_Exchange", "Live Fast_Die Young", "Might_Magic", "Music_Muzzle",
            "Procure_Persevere", "Rabblerouse_Rubbleraise", "Rebuff_Relapse", "Render_Dust", "Retire_Restart",
            "Settle_Rest", "Struggle_Survive", "Unity_Strength", "Wind_Rain");

    // ---------------------------------------------------------------- helpers

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static Predicate<forge.game.GameEntity> called(final String name) {
        return e -> named(e, name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private static int untappedLands(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && !c.isTapped()).count();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    /** The spell of one face of the card (half of a split card). */
    private SpellAbility face(final Card c, final Player p, final String faceName) {
        return current(c).getAllPossibleAbilities(p, false).stream()
                .filter(sa -> sa.isSpell() && !sa.isKeyword(Keyword.FUSE) && sa.getCardState().getName().equals(faceName))
                .findFirst().orElseThrow(() -> new AssertionError(c + " has no spell " + faceName));
    }

    /** Whether the face can be cast now from where the card is (timing and zone; mana isn't looked at). */
    private boolean playable(final Card c, final Player p, final String faceName) {
        for (final SpellAbility sa : current(c).getAllPossibleAbilities(p, false)) {
            if (sa.isSpell() && !sa.isKeyword(Keyword.FUSE) && sa.getCardState().getName().equals(faceName)) {
                sa.setActivatingPlayer(p);
                if (sa.canPlay()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The fused spell of a fuse card (both halves at once). */
    private SpellAbility fused(final Card c, final Player p) {
        return current(c).getAllPossibleAbilities(p, false).stream().filter(sa -> sa.isKeyword(Keyword.FUSE)).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no fused spell"));
    }

    private static boolean cantCast(final Card c, final Player p) {
        final SpellAbility sa = c.getFirstSpellAbility();
        return !sa.checkRestrictions(c, p) || forge.game.staticability.StaticAbilityCantBeCast.cantBeCastAbility(sa, c, p);
    }

    private boolean flash(final Card c) {
        return current(c).getType().hasSupertype(forge.card.CardType.Supertype.Flash);
    }

    private boolean canTarget(final SpellAbility sa, final Player p, final forge.game.GameObject t) {
        sa.setActivatingPlayer(p);
        return sa.canTarget(t);
    }

    private boolean canTargetAny(final SpellAbility sa, final Player p, final forge.game.GameObject t) {
        sa.setActivatingPlayer(p);
        for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
            if (s.usesTargeting() && s.canTarget(t)) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- Bounty // Barren

    @Test
    public void bountyBarren() {
        newGame();
        lands("Forest", 4, me);
        final Card c = creature("Satyr Rambler", me);
        c.setTapped(true);
        final Card oppCreature = creature("Satyr Rambler", opp);
        oppCreature.setTapped(true);
        final Card idle = lands("Mountain", 1, me).get(0);
        idle.setTapped(true);
        final Card card = hand("Bounty // Barren", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        cast(me, face(card, me, "Bounty"), targeting());
        AssertJUnit.assertFalse("my creature untapped", current(c).isTapped());
        AssertJUnit.assertEquals("all my lands untapped, those that paid too", 5, untappedLands(me));
        AssertJUnit.assertTrue("not the opponent's creature", current(oppCreature).isTapped());

        newGame();
        lands("Island", 4, me);
        final Card mine = lands("Forest", 1, me).get(0);
        lands("Mountain", 2, opp);
        final Card oppCard = hand("Bounty // Barren", me);
        AssertJUnit.assertTrue(flash(oppCard));
        cast(me, face(oppCard, me, "Barren"), targeting());
        AssertJUnit.assertEquals("both of the opponent's lands tapped", 0, untappedLands(opp));
        AssertJUnit.assertFalse("my own land is not", current(mine).isTapped());
    }

    // ---------------------------------------------------------------- Claim // Fame

    @Test
    public void claimFame() {
        newGame();
        lands("Swamp", 1, me);
        final Card cheap = grave("Satyr Rambler", me);
        final Card dear = grave("Woolly Thoctar", me);
        final Card oppsCheap = grave("Satyr Rambler", opp);
        final Card card = hand("Claim // Fame", me);
        final SpellAbility claim = face(card, me, "Claim");
        AssertJUnit.assertFalse("mana value 3", canTarget(claim, me, current(dear)));
        AssertJUnit.assertFalse("not from an opponent's graveyard", canTarget(claim, me, current(oppsCheap)));
        AssertJUnit.assertFalse("Fame can't be cast from the hand", playable(card, me, "Fame"));
        cast(me, claim, targeting(cheap));
        AssertJUnit.assertTrue("returned to play", in(cheap, ZoneType.Battlefield));
        AssertJUnit.assertEquals("B", 0, untappedLands(me));

        newGame();
        lands("Mountain", 2, me);
        final Card man = creature("Satyr Rambler", me);
        final Card fame = grave("Claim // Fame", me);
        AssertJUnit.assertFalse("Claim can't be cast from the graveyard", playable(fame, me, "Claim"));
        AssertJUnit.assertTrue(playable(fame, me, "Fame"));
        cast(me, face(fame, me, "Fame"), targeting(man));
        AssertJUnit.assertEquals("+2/+0", 401, pt(current(man)));
        AssertJUnit.assertTrue(current(man).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("exiled", in(fame, ZoneType.Exile));
        AssertJUnit.assertEquals("1R", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Clubs // Spades

    @Test
    public void clubsSpades() {
        newGame();
        lands("Forest", 3, me);
        final Card mine = creature("Satyr Rambler", me);
        final Card other = creature("Healers Hawk", me);
        final Card theirs = creature("Healers Hawk", opp);
        final SpellAbility clubs = face(hand("Clubs // Spades", me), me, "Clubs");
        AssertJUnit.assertFalse("the creature that fights is not mine to choose from the opponent's side",
                canTarget(clubs, me, current(theirs)));
        cast(me, clubs, targeting(mine, theirs));
        AssertJUnit.assertEquals("+2/+2: 4/3", 403, pt(current(mine)));
        AssertJUnit.assertEquals("the Hawk took 4 damage", ZoneType.Graveyard, current(theirs).getZone().getZoneType());
        AssertJUnit.assertEquals("it dealt 1 damage back", 1, current(mine).getDamage());
        AssertJUnit.assertEquals("a Treasure", 1, tokens(me).stream().filter(t -> t.getName().startsWith("Treasure")).count());
        AssertJUnit.assertTrue(in(other, ZoneType.Battlefield));
        AssertJUnit.assertEquals("2G", 0, untappedLands(me));

        newGame();
        lands("Swamp", 2, me);
        final Card dead = grave("Woolly Thoctar", opp);
        final Card spades = hand("Clubs // Spades", me);
        cast(me, face(spades, me, "Spades"), targeting(dead));
        AssertJUnit.assertTrue("under my control", in(dead, ZoneType.Battlefield) && current(dead).getController().equals(me));
        AssertJUnit.assertEquals("lost life equal to its mana value", 17, me.getLife());
        AssertJUnit.assertEquals("1B", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Consign // Oblivion

    @Test
    public void consignOblivion() {
        newGame();
        lands("Island", 2, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card land = lands("Mountain", 1, opp).get(0);
        final Card card = hand("Consign // Oblivion", me);
        final SpellAbility consign = face(card, me, "Consign");
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        AssertJUnit.assertFalse("nonland", canTarget(consign, me, current(land)));
        AssertJUnit.assertFalse("Oblivion can't be cast from the hand", playable(card, me, "Oblivion"));
        cast(me, consign, targeting(big));
        AssertJUnit.assertTrue("returned to its owner's hand", in(big, ZoneType.Hand) && current(big).getController().equals(opp));

        newGame();
        lands("Swamp", 4, me);
        hand("Ornithopter", opp);
        hand("Woolly Thoctar", opp);
        hand("Satyr Rambler", opp);
        final Card oblivion = grave("Consign // Oblivion", me);
        cast(me, face(oblivion, me, "Oblivion"), targeting(opp));
        AssertJUnit.assertEquals("discarded two", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertTrue("exiled", in(oblivion, ZoneType.Exile));
        AssertJUnit.assertEquals("3B", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Cook // Perfection

    @Test
    public void cookPerfection() {
        newGame();
        lands("Mountain", 4, me);
        final Card card = hand("Cook // Perfection", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        cast(me, face(card, me, "Cook"), targeting());
        // a sorcery spell I control that deals damage: Magic deals 2, with Cook 4
        cast(me, face(hand("Might // Magic", me), me, "Magic"), targeting(opp));
        AssertJUnit.assertEquals("2 damage plus 2", 16, opp.getLife());
        final Card source = creature("Woolly Thoctar", me);
        damage(source, opp, 1, false);
        AssertJUnit.assertEquals("a creature's damage is not a sorcery spell's", 15, opp.getLife());

        // it lasts only this turn
        playUntil(me, PhaseType.MAIN1);
        lands("Mountain", 2, me);
        cast(me, face(hand("Might // Magic", me), me, "Magic"), targeting(opp));
        AssertJUnit.assertEquals("2 damage only next turn", 13, opp.getLife());

        // Perfection
        newGame();
        lands("Mountain", 1, me);
        opp.setLife(1, null);
        final Card perfection = grave("Cook // Perfection", me);
        AssertJUnit.assertFalse("Cook can't be cast from the graveyard", playable(perfection, me, "Cook"));
        cast(me, face(perfection, me, "Perfection"), targeting());
        AssertJUnit.assertTrue("an opponent with exactly 1 life loses", opp.hasLost());
        AssertJUnit.assertTrue("exiled", in(perfection, ZoneType.Exile));

        newGame();
        lands("Mountain", 1, me);
        opp.setLife(2, null);
        cast(me, face(grave("Cook // Perfection", me), me, "Perfection"), targeting());
        AssertJUnit.assertFalse("2 life is not 1", opp.hasLost());
    }

    // ---------------------------------------------------------------- Curate // Activate

    @Test
    public void curateActivate() {
        newGame();
        lands("Island", 2, me);
        final int before = count(me, ZoneType.Library);
        final Card card = hand("Curate // Activate", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        final int[] surveil = new int[2];
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onSurveil(final forge.game.event.GameEventSurveil e) {
                surveil[0] += e.toLibrary();
                surveil[1] += e.toGraveyard();
            }
        });
        cast(me, face(card, me, "Curate"), targeting());
        AssertJUnit.assertEquals("surveil 2 looked at two cards", 2, surveil[0] + surveil[1]);
        AssertJUnit.assertEquals("then drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("every card is somewhere (the spell is in the graveyard)", before, count(me, ZoneType.Library) + count(me, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 4, me);
        final Card gadget = grave("Ornithopter", me);
        final Card plain = grave("Satyr Rambler", me);
        final Card oppsGadget = grave("Ornithopter", opp);
        final SpellAbility activate = face(hand("Curate // Activate", me), me, "Activate");
        AssertJUnit.assertFalse("an artifact", canTarget(activate, me, current(plain)));
        AssertJUnit.assertFalse("my own graveyard", canTarget(activate, me, current(oppsGadget)));
        cast(me, activate, targeting(gadget));
        AssertJUnit.assertTrue(in(gadget, ZoneType.Battlefield));
        AssertJUnit.assertTrue("haste", current(gadget).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("3R", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Debug // Unplug

    @Test
    public void debugUnplug() {
        newGame();
        lands("Island", 4, me);
        final Card gadget = creature("Ornithopter", opp);
        final Card talisman = enter("Reapers Talisman", opp);
        final SpellAbility debug = face(hand("Debug // Unplug", me), me, "Debug");
        AssertJUnit.assertFalse("noncreature", canTarget(debug, me, current(gadget)));
        cast(me, debug, targeting(talisman));
        AssertJUnit.assertTrue("gained control", current(talisman).getController().equals(me));

        newGame();
        lands("Swamp", 1, me);
        final Card victim = creature("Ornithopter", opp);
        final Card equipment = enter("Reapers Talisman", opp);
        library(me, "Arbor Elf");
        final SpellAbility unplug = face(hand("Debug // Unplug", me), me, "Unplug");
        AssertJUnit.assertFalse("an artifact creature", canTarget(unplug, me, current(equipment)));
        cast(me, unplug, targeting(victim));
        AssertJUnit.assertTrue("exiled", in(victim, ZoneType.Exile));
        final Card up = me.getCardsIn(ZoneType.Exile).stream().filter(c -> named(c, "Arbor Elf")).findFirst().orElse(null);
        AssertJUnit.assertNotNull("the top card of my library was uploaded", up);
        AssertJUnit.assertTrue(up.isUploaded());
        AssertJUnit.assertEquals("B", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Dive // Bottom

    @Test
    public void diveBottom() {
        newGame();
        lands("Island", 1, me);
        final Card c = creature("Ornithopter", me);
        final Card card = hand("Dive // Bottom", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        cast(me, face(card, me, "Dive"), targeting(c));
        AssertJUnit.assertEquals("+0/+1", 3, current(c).getNetToughness());
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.HEXPROOF));

        newGame();
        lands("Island", 1, me);
        final Card att = creature("Satyr Rambler", me);
        final Card blocker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("can block it first", forge.game.combat.CombatUtil.canBlock(att, blocker));
        final Card bottom = grave("Dive // Bottom", me);
        AssertJUnit.assertFalse("Dive can't be cast from the graveyard", playable(bottom, me, "Dive"));
        cast(me, face(bottom, me, "Bottom"), targeting(att));
        AssertJUnit.assertEquals("+1/+0", 301, pt(current(att)));
        AssertJUnit.assertFalse("can't be blocked", forge.game.combat.CombatUtil.canBlock(current(att), blocker));
        AssertJUnit.assertTrue("exiled", in(bottom, ZoneType.Exile));
    }

    // ---------------------------------------------------------------- Down // Dirty

    @Test
    public void downDirty() {
        newGame();
        lands("Swamp", 4, me);
        for (int i = 0; i < 4; i++) {
            hand("Woolly Thoctar", opp);
        }
        cast(me, face(hand("Down // Dirty", me), me, "Down"), targeting(opp));
        AssertJUnit.assertEquals("two discarded", 2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2BB", 0, untappedLands(me));

        newGame();
        lands("Forest", 1, me);
        grave("Ornithopter", me);
        grave("Satyr Rambler", me);
        grave("Woolly Thoctar", opp);
        cast(me, face(hand("Down // Dirty", me), me, "Dirty"), targeting());
        AssertJUnit.assertEquals("one of my cards back", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the Dirty card itself and one left", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not the opponent's", 1, count(opp, ZoneType.Graveyard));

        // fused: both halves
        newGame();
        lands("Swamp", 4, me);
        lands("Forest", 1, me);
        for (int i = 0; i < 3; i++) {
            hand("Woolly Thoctar", opp);
        }
        grave("Ornithopter", me);
        final Card card = hand("Down // Dirty", me);
        cast(me, fused(card, me), targeting(opp));
        AssertJUnit.assertEquals("two discarded", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("the Ornithopter came back", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("2BB and G", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Dusk // Dawn

    @Test
    public void duskDawn() {
        newGame();
        lands("Plains", 4, me);
        final Card mineBig = creature("Woolly Thoctar", me);
        final Card oppThree = creature("Goblin Deathraiders", opp);
        final Card two = creature("Satyr Rambler", opp);
        final Card one = creature("Healers Hawk", me);
        cast(me, face(hand("Dusk // Dawn", me), me, "Dusk"), targeting());
        AssertJUnit.assertTrue("power 6", in(mineBig, ZoneType.Graveyard));
        AssertJUnit.assertTrue("power 3", in(oppThree, ZoneType.Graveyard));
        AssertJUnit.assertTrue("power 2 stays", in(two, ZoneType.Battlefield));
        AssertJUnit.assertTrue("power 1 stays", in(one, ZoneType.Battlefield));
        AssertJUnit.assertEquals("2WW", 0, untappedLands(me));

        newGame();
        lands("Plains", 5, me);
        final Card low = grave("Satyr Rambler", me);
        final Card lower = grave("Healers Hawk", me);
        final Card high = grave("Goblin Deathraiders", me);
        final Card other = grave("Reapers Talisman", me);
        final Card oppLow = grave("Satyr Rambler", opp);
        final Card dawn = grave("Dusk // Dawn", me);
        AssertJUnit.assertFalse("Dusk can't be cast from the graveyard", playable(dawn, me, "Dusk"));
        cast(me, face(dawn, me, "Dawn"), targeting());
        AssertJUnit.assertTrue(in(low, ZoneType.Hand) && in(lower, ZoneType.Hand));
        AssertJUnit.assertTrue("power 3 stays", in(high, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not a creature card", in(other, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not the opponent's", in(oppLow, ZoneType.Graveyard));
        AssertJUnit.assertTrue("exiled", in(dawn, ZoneType.Exile));
        AssertJUnit.assertEquals("3WW", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Exterminate // Castigate

    @Test
    public void exterminateCastigate() {
        newGame();
        lands("Swamp", 1, me);
        final Card one = creature("Healers Hawk", opp);
        final Card three = creature("Woolly Thoctar", opp);
        cast(me, face(hand("Exterminate // Castigate", me), me, "Exterminate"), targeting());
        AssertJUnit.assertTrue("the creature with mana value 1 is sacrificed", in(one, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not the one with mana value 3", in(three, ZoneType.Battlefield));
        AssertJUnit.assertEquals("hybrid W/B", 0, untappedLands(me));

        newGame();
        lands("Swamp", 1, me);
        final Card only = creature("Woolly Thoctar", opp);
        cast(me, face(hand("Exterminate // Castigate", me), me, "Exterminate"), targeting());
        AssertJUnit.assertTrue("nothing with mana value 1: nothing happens", in(only, ZoneType.Battlefield));

        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        final Card a = hand("Ornithopter", opp);
        hand("Woolly Thoctar", opp);
        hand("Satyr Rambler", opp);
        choices(me).prefer = called("Ornithopter");
        cast(me, face(hand("Exterminate // Castigate", me), me, "Castigate"), targeting(opp));
        AssertJUnit.assertTrue("the card I chose was discarded", in(a, ZoneType.Graveyard));
        AssertJUnit.assertEquals("only one", 2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("W B", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Give // Take

    @Test
    public void giveTake() {
        newGame();
        lands("Forest", 3, me);
        final Card c = creature("Satyr Rambler", me);
        cast(me, face(hand("Give // Take", me), me, "Give"), targeting(c));
        AssertJUnit.assertEquals(3, p1p1(current(c)));
        AssertJUnit.assertEquals("2G", 0, untappedLands(me));

        newGame();
        lands("Island", 1, me);
        final Card a = creature("Satyr Rambler", me);
        a.addCounterInternal(forge.game.card.CounterEnumType.P1P1, 2, me, false, null, null);
        game.copyLastState();
        choices(me).number = 2;
        cast(me, face(hand("Give // Take", me), me, "Take"), targeting());
        AssertJUnit.assertEquals("removed the counters", 0, p1p1(current(a)));
        AssertJUnit.assertEquals("drew that many", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("U", 0, untappedLands(me));

        // any number, not all
        newGame();
        lands("Island", 1, me);
        final Card d = creature("Satyr Rambler", me);
        d.addCounterInternal(forge.game.card.CounterEnumType.P1P1, 2, me, false, null, null);
        game.copyLastState();
        choices(me).number = 1;
        cast(me, face(hand("Give // Take", me), me, "Take"), targeting());
        AssertJUnit.assertEquals(1, p1p1(current(d)));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        // not the opponent's counters
        newGame();
        lands("Island", 1, me);
        final Card theirs = creature("Satyr Rambler", opp);
        theirs.addCounterInternal(forge.game.card.CounterEnumType.P1P1, 2, opp, false, null, null);
        game.copyLastState();
        choices(me).number = 2;
        cast(me, face(hand("Give // Take", me), me, "Take"), targeting());
        AssertJUnit.assertEquals(2, p1p1(current(theirs)));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));

        // fused: three counters, then take them off again
        newGame();
        lands("Forest", 3, me);
        lands("Island", 1, me);
        final Card e = creature("Satyr Rambler", me);
        choices(me).number = 2;
        cast(me, fused(hand("Give // Take", me), me), targeting(e));
        AssertJUnit.assertEquals("3 counters, 2 removed", 1, p1p1(current(e)));
        AssertJUnit.assertEquals("drew 2", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("2G and U", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Hand // Mouth

    @Test
    public void handMouth() {
        newGame();
        lands("Swamp", 3, me);
        final Card victim = creature("Woolly Thoctar", opp);
        final Card card = hand("Hand // Mouth", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        AssertJUnit.assertFalse("Mouth can't be cast from the hand", playable(card, me, "Mouth"));
        cast(me, face(card, me, "Hand"), targeting(victim));
        AssertJUnit.assertTrue("destroyed", in(victim, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2B", 0, untappedLands(me));

        newGame();
        lands("Swamp", 1, me);
        final Card creatureCard = grave("Woolly Thoctar", opp);
        final Card mouth = grave("Hand // Mouth", me);
        AssertJUnit.assertFalse("Hand can't be cast from the graveyard", playable(mouth, me, "Hand"));
        cast(me, face(mouth, me, "Mouth"), targeting(creatureCard));
        AssertJUnit.assertTrue("exiled", in(creatureCard, ZoneType.Exile));
        AssertJUnit.assertEquals("a Food token for a creature card", 1,
                tokens(me).stream().filter(t -> t.getName().startsWith("Food")).count());
        AssertJUnit.assertTrue("Mouth exiled too", in(mouth, ZoneType.Exile));

        newGame();
        lands("Swamp", 1, me);
        final Card notCreature = grave("Reapers Talisman", me);
        cast(me, face(grave("Hand // Mouth", me), me, "Mouth"), targeting(notCreature));
        AssertJUnit.assertTrue("exiled", in(notCreature, ZoneType.Exile));
        AssertJUnit.assertEquals("no Food for a noncreature card", 0, tokens(me).size());
    }

    // ---------------------------------------------------------------- Instruct // Ignore

    @Test
    public void instructIgnore() {
        newGame();
        lands("Swamp", 1, me);
        library(me, "Ornithopter", "Satyr Rambler", "Healers Hawk");
        choices(me).prefer = called("Ornithopter");
        final int size = count(me, ZoneType.Library);
        cast(me, face(hand("Instruct // Ignore", me), me, "Instruct"), targeting());
        AssertJUnit.assertEquals("put on top", "Ornithopter", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("the library is the same size", size, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("lost 5 life", 15, me.getLife());
        AssertJUnit.assertEquals("B", 0, untappedLands(me));

        newGame();
        lands("Plains", 2, me);
        final Card oppSpell = hand("Ornithopter", opp);
        final Card mySpell = hand("Ornithopter", me);
        cast(me, face(hand("Instruct // Ignore", me), me, "Ignore"), targeting(opp));
        AssertJUnit.assertTrue("the opponent can't cast spells", cantCast(oppSpell, opp));
        AssertJUnit.assertFalse("I can", cantCast(mySpell, me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("still on the opponent's turn", cantCast(oppSpell, opp));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("until my next turn", cantCast(oppSpell, opp));
    }

    // ---------------------------------------------------------------- Invert // Exchange

    @Test
    public void invertExchange() {
        newGame();
        lands("Island", 1, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card small = creature("Goblin Deathraiders", me);
        final Card card = hand("Invert // Exchange", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        cast(me, face(card, me, "Invert"), targeting(big, small));
        AssertJUnit.assertEquals("6/4 -> 4/6", 406, pt(current(big)));
        AssertJUnit.assertEquals("3/2 -> 2/3", 203, pt(current(small)));
        AssertJUnit.assertEquals("hybrid U/R", 0, untappedLands(me));

        newGame();
        lands("Island", 1, me);
        final Card one = creature("Woolly Thoctar", opp);
        cast(me, face(hand("Invert // Exchange", me), me, "Invert"), targeting());
        AssertJUnit.assertEquals("up to two: none is fine", 604, pt(current(one)));

        newGame();
        lands("Island", 2, me);
        lands("Mountain", 1, me);
        final Card mine = creature("Satyr Rambler", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final SpellAbility exchange = face(hand("Invert // Exchange", me), me, "Exchange");
        cast(me, exchange, targeting(mine, theirs));
        AssertJUnit.assertTrue("mine is theirs", current(mine).getController().equals(opp));
        AssertJUnit.assertTrue("theirs is mine", current(theirs).getController().equals(me));
        AssertJUnit.assertEquals("UUR", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Live Fast // Die Young

    @Test
    public void liveFastDieYoung() {
        newGame();
        lands("Swamp", 3, me);
        final Card card = hand("Live Fast // Die Young", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        cast(me, face(card, me, "Live Fast"), targeting());
        AssertJUnit.assertEquals("drew two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("lost 2 life", 18, me.getLife());
        AssertJUnit.assertEquals("two energy", 2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("2B", 0, untappedLands(me));

        newGame();
        lands("Swamp", 3, me);
        final Card target = creature("Woolly Thoctar", opp);
        choices(me).number = 2;
        cast(me, face(hand("Live Fast // Die Young", me), me, "Die Young"), targeting(target));
        AssertJUnit.assertEquals("paid 2: -2/-2", 402, pt(current(target)));
        AssertJUnit.assertEquals("no energy left", 0, me.getCounters(CounterEnumType.ENERGY));

        newGame();
        lands("Swamp", 3, me);
        final Card target2 = creature("Woolly Thoctar", opp);
        choices(me).number = 1;
        cast(me, face(hand("Live Fast // Die Young", me), me, "Die Young"), targeting(target2));
        AssertJUnit.assertEquals("paid 1", 503, pt(current(target2)));
        AssertJUnit.assertEquals(1, me.getCounters(CounterEnumType.ENERGY));

        newGame();
        lands("Swamp", 3, me);
        final Card target3 = creature("Woolly Thoctar", opp);
        choices(me).number = 0;
        cast(me, face(hand("Live Fast // Die Young", me), me, "Die Young"), targeting(target3));
        AssertJUnit.assertEquals("paid nothing", 604, pt(current(target3)));
        AssertJUnit.assertEquals(2, me.getCounters(CounterEnumType.ENERGY));
    }

    // ---------------------------------------------------------------- Might // Magic

    @Test
    public void mightMagic() {
        newGame();
        lands("Forest", 2, me);
        final Card land = lands("Plains", 1, me).get(0);
        final Card card = hand("Might // Magic", me);
        cast(me, face(card, me, "Might"), targeting(land));
        AssertJUnit.assertEquals("three +1/+1 counters on a 0/0", 303, pt(current(land)));
        AssertJUnit.assertTrue(current(land).isCreature() && current(land).isLand());
        AssertJUnit.assertTrue("Elemental", current(land).getType().hasSubtype("Elemental"));
        AssertJUnit.assertTrue(current(land).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("G paid of three lands", 2, untappedLands(me));

        newGame();
        lands("Mountain", 2, me);
        cast(me, face(hand("Might // Magic", me), me, "Magic"), targeting(opp));
        AssertJUnit.assertEquals("2 damage", 18, opp.getLife());
        AssertJUnit.assertEquals("two mana", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("1R", 0, untappedLands(me));

        newGame();
        lands("Forest", 1, me);
        lands("Mountain", 2, me);
        final Card forest = lands("Plains", 1, me).get(0);
        cast(me, fused(hand("Might // Magic", me), me), targeting(forest, opp));
        AssertJUnit.assertEquals("fused: the land is a creature", 303, pt(current(forest)));
        AssertJUnit.assertEquals("and 2 damage", 18, opp.getLife());
        AssertJUnit.assertEquals("and two mana", 2, me.getManaPool().totalMana());
    }

    // ---------------------------------------------------------------- Music // Muzzle

    @Test
    public void musicMuzzle() {
        newGame();
        lands("Forest", 3, me);
        final Card source = creature("Woolly Thoctar", me);
        final Card card = hand("Music // Muzzle", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        cast(me, face(card, me, "Music"), targeting());
        AssertJUnit.assertEquals("gained 3", 23, me.getLife());
        damage(source, opp, 6, true);
        AssertJUnit.assertEquals("combat damage prevented", 20, opp.getLife());
        damage(source, opp, 2, false);
        AssertJUnit.assertEquals("other damage isn't", 18, opp.getLife());

        newGame();
        lands("Mountain", 1, opp);
        final Card crash = hand("Crash Through", opp);
        final SpellAbility sorcery = put(opp, crash.getFirstSpellAbility(), targeting());
        lands("Island", 2, me);
        cast(me, face(hand("Music // Muzzle", me), me, "Muzzle"), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertNotNull(sorcery);
        AssertJUnit.assertEquals("the sorcery was countered", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertTrue("into the graveyard without drawing", in(crash, ZoneType.Graveyard));

        newGame();
        lands("Forest", 3, opp);
        final Card rootwalla = creature("Basking Rootwalla", opp);
        final SpellAbility pump = put(opp, ability(current(rootwalla), "+2/+2"), targeting());
        lands("Island", 2, me);
        cast(me, face(hand("Music // Muzzle", me), me, "Muzzle"), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertEquals("the ability was countered: not pumped", 101, pt(current(rootwalla)));
        AssertJUnit.assertNotNull(pump);

        newGame();
        lands("Forest", 3, opp);
        final Card control = creature("Basking Rootwalla", opp);
        put(opp, ability(current(control), "+2/+2"), targeting());
        resolve();
        AssertJUnit.assertEquals("without Muzzle the ability pumps", 303, pt(current(control)));

        newGame();
        lands("Forest", 1, opp);
        final SpellAbility creatureSpell = put(opp, hand("Ornithopter", opp).getFirstSpellAbility(), targeting());
        final SpellAbility muzzle = face(hand("Music // Muzzle", me), me, "Muzzle");
        AssertJUnit.assertFalse("a creature spell can't be targeted", canTargetAny(muzzle, me, game.getStack().peekAbility()));
        AssertJUnit.assertNotNull(creatureSpell);
    }

    // ---------------------------------------------------------------- Procure // Persevere

    @Test
    public void procurePersevere() {
        newGame();
        lands("Mountain", 1, me);
        final Card equipment = enter("Captains Cutlass", me);
        final Card c = creature("Satyr Rambler", me);
        final Card card = hand("Procure // Persevere", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        cast(me, face(card, me, "Procure"), targeting(equipment, c));
        AssertJUnit.assertTrue("attached", current(c).getEquippedBy().contains(current(equipment)));
        AssertJUnit.assertEquals("+2/+0", 401, pt(current(c)));

        newGame();
        lands("Mountain", 1, me);
        final Card theirs = enter("Captains Cutlass", opp);
        final Card mine = creature("Satyr Rambler", me);
        cast(me, face(hand("Procure // Persevere", me), me, "Procure"), targeting(theirs, mine));
        AssertJUnit.assertTrue("an opponent's Equipment too, and control doesn't change",
                current(mine).getEquippedBy().contains(current(theirs)) && current(theirs).getController().equals(opp));

        newGame();
        lands("Plains", 3, me);
        final Card guard = creature("Woolly Thoctar", me);
        final Card gem = enter("Reapers Talisman", me);
        final Card theirCreature = creature("Woolly Thoctar", opp);
        cast(me, face(hand("Procure // Persevere", me), me, "Persevere"), targeting());
        AssertJUnit.assertTrue("my creature", current(guard).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertTrue("my other permanents", current(gem).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertFalse("not theirs", current(theirCreature).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertEquals("2W", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Rabblerouse // Rubbleraise

    @Test
    public void rabblerouseRubbleraise() {
        newGame();
        lands("Mountain", 1, me);
        final Card sick = enter("Ornithopter", me);
        cast(me, face(hand("Rabblerouse // Rubbleraise", me), me, "Rabblerouse"), targeting());
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card goblin = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(current(goblin)));
        AssertJUnit.assertTrue("red Goblin", current(goblin).getType().hasSubtype("Goblin") && current(goblin).getColor().hasRed());
        AssertJUnit.assertTrue("haste for my creatures", current(sick).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("and the token", current(goblin).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("hybrid R/G", 0, untappedLands(me));

        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 2, me);
        final Card target = lands("Island", 1, opp).get(0);
        final Card back = grave("Ornithopter", me);
        final Card sorcery = grave("Crash Through", me);
        final SpellAbility raise = face(hand("Rabblerouse // Rubbleraise", me), me, "Rubbleraise");
        AssertJUnit.assertFalse("a sorcery can't come back", canTargetAny(raise, me, current(sorcery)));
        cast(me, raise, targeting(target, back));
        AssertJUnit.assertTrue("land destroyed", in(target, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the card came back", in(back, ZoneType.Hand));
        AssertJUnit.assertTrue("the sorcery stays", in(sorcery, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2RG", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Rebuff // Relapse

    @Test
    public void rebuffRelapse() {
        newGame();
        lands("Plains", 1, me);
        final Card one = enter("Reapers Talisman", opp);
        final Card three = creature("Woolly Thoctar", opp);
        final Card card = hand("Rebuff // Relapse", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        final SpellAbility rebuff = face(card, me, "Rebuff");
        AssertJUnit.assertFalse("mana value 3", canTarget(rebuff, me, current(three)));
        cast(me, rebuff, targeting(one));
        AssertJUnit.assertTrue("exiled", in(one, ZoneType.Exile));
        AssertJUnit.assertEquals("W", 0, untappedLands(me));

        newGame();
        lands("Island", 4, me);
        final Card g1 = grave("Ornithopter", me);
        final Card g2 = grave("Satyr Rambler", me);
        final Card g3 = grave("Healers Hawk", me);
        final Card g4 = grave("Woolly Thoctar", me);
        final Card g5 = grave("Arbor Elf", me);
        final Card relapse = hand("Rebuff // Relapse", me);
        final int lib = count(me, ZoneType.Library);
        cast(me, face(relapse, me, "Relapse"), targeting(g1, g2, g3, g4, g5));
        AssertJUnit.assertEquals("four shuffled in, then drew two", lib + 4 - 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("drew two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("one card left in the graveyard", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue("Relapse exiled itself", in(relapse, ZoneType.Exile));
        AssertJUnit.assertEquals("3U", 0, untappedLands(me));

        newGame();
        lands("Island", 4, me);
        final int lib2 = count(me, ZoneType.Library);
        cast(me, face(hand("Rebuff // Relapse", me), me, "Relapse"), targeting());
        AssertJUnit.assertEquals("up to four: none is fine", lib2 - 2, count(me, ZoneType.Library));
    }

    // ---------------------------------------------------------------- Render // Dust

    @Test
    public void renderDust() {
        newGame();
        lands("Island", 4, me);
        cast(me, face(hand("Render // Dust", me), me, "Render"), targeting(me));
        AssertJUnit.assertEquals("drew four, discarded two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("two discarded plus the spell", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("3U", 0, untappedLands(me));

        newGame();
        lands("Island", 4, me);
        cast(me, face(hand("Render // Dust", me), me, "Render"), targeting(opp));
        AssertJUnit.assertEquals("the opponent drew four and discarded two", 2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 1, me);
        final Card dust = grave("Render // Dust", me);
        AssertJUnit.assertFalse("Render can't be cast from the graveyard", playable(dust, me, "Render"));
        cast(me, face(dust, me, "Dust"), targeting());
        AssertJUnit.assertEquals("a Treasure", 1, tokens(me).stream().filter(t -> t.getName().startsWith("Treasure")).count());
        AssertJUnit.assertTrue("exiled", in(dust, ZoneType.Exile));
    }

    // ---------------------------------------------------------------- Retire // Restart

    @Test
    public void retireRestart() {
        newGame();
        lands("Swamp", 2, me);
        final Card plain = creature("Satyr Rambler", opp);
        cast(me, face(hand("Retire // Restart", me), me, "Retire"), targeting(plain));
        AssertJUnit.assertTrue("an unmodified creature is destroyed", in(plain, ZoneType.Graveyard));
        AssertJUnit.assertEquals("1B", 0, untappedLands(me));

        newGame();
        lands("Swamp", 2, me);
        final Card counters = creature("Satyr Rambler", opp);
        counters.addCounterInternal(CounterEnumType.P1P1, 1, opp, false, null, null);
        game.copyLastState();
        cast(me, face(hand("Retire // Restart", me), me, "Retire"), targeting(counters));
        AssertJUnit.assertTrue("a creature with a counter is modified", in(counters, ZoneType.Battlefield));

        newGame();
        lands("Swamp", 3, me);
        final Card equipped = creature("Satyr Rambler", opp);
        final Card gear = enter("Captains Cutlass", opp);
        gear.attachToEntity(equipped, null, true);
        game.copyLastState();
        cast(me, face(hand("Retire // Restart", me), me, "Retire"), targeting(equipped));
        AssertJUnit.assertTrue("an equipped creature is modified", in(equipped, ZoneType.Battlefield));

        newGame();
        lands("Island", 7, me);
        grave("Ornithopter", me);
        grave("Satyr Rambler", me);
        grave("Healers Hawk", me);
        final int lib = count(me, ZoneType.Library);
        final int turn = game.getPhaseHandler().getTurn();
        cast(me, face(hand("Retire // Restart", me), me, "Restart"), targeting(me));
        AssertJUnit.assertEquals("graveyard shuffled in (and the spell goes there)", lib + 3, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("5UU", 0, untappedLands(me));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my extra turn comes next", turn + 1, game.getPhaseHandler().getTurn());
    }

    // ---------------------------------------------------------------- Settle // Rest

    @Test
    public void settleRest() {
        newGame();
        lands("Forest", 3, me);
        library(me, "Woolly Thoctar", "Woolly Thoctar", "Mountain", "Island");
        final List<String> order = new java.util.ArrayList<>();
        me.getZone(ZoneType.Library).getCards().forEach(c -> order.add(c.getName()));
        order.remove("Mountain");
        choices(me).prefer = called("Mountain");
        final Card card = hand("Settle // Rest", me);
        AssertJUnit.assertFalse("Rest can't be cast from the hand", playable(card, me, "Rest"));
        final int lib = count(me, ZoneType.Library);
        cast(me, face(card, me, "Settle"), targeting());
        AssertJUnit.assertEquals("a land card into play", 1, countNamed(me, ZoneType.Battlefield, "Mountain"));
        AssertJUnit.assertEquals(lib - 1, count(me, ZoneType.Library));
        final List<String> after = new java.util.ArrayList<>();
        me.getZone(ZoneType.Library).getCards().forEach(c -> after.add(c.getName()));
        AssertJUnit.assertEquals("no shuffle: the order is unchanged", order, after);
        AssertJUnit.assertEquals("2G paid, the Mountain is untapped", 1, untappedLands(me));

        newGame();
        lands("Island", 6, me);
        final Card rest = grave("Settle // Rest", me);
        AssertJUnit.assertFalse("Settle can't be cast from the graveyard", playable(rest, me, "Settle"));
        AssertJUnit.assertTrue(playable(rest, me, "Rest"));
        cast(me, face(rest, me, "Rest"), targeting(me));
        AssertJUnit.assertEquals("drew two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("exiled", in(rest, ZoneType.Exile));
        AssertJUnit.assertEquals("3UUU", 0, untappedLands(me));

        newGame();
        lands("Island", 6, me);
        final Card rest2 = grave("Settle // Rest", me);
        cast(me, face(rest2, me, "Rest"), targeting(opp));
        AssertJUnit.assertEquals("target player: the opponent", 2, count(opp, ZoneType.Hand));
    }

    // ---------------------------------------------------------------- Struggle // Survive

    @Test
    public void struggleSurvive() {
        newGame();
        lands("Mountain", 4, me);
        final Card big = creature("Woolly Thoctar", opp);
        cast(me, face(hand("Struggle // Survive", me), me, "Struggle"), targeting(big));
        AssertJUnit.assertTrue("4 lands: 4 damage kills a 6/4", in(big, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 3, me);
        final Card big2 = creature("Woolly Thoctar", opp);
        cast(me, face(hand("Struggle // Survive", me), me, "Struggle"), targeting(big2));
        AssertJUnit.assertEquals("3 lands: 3 damage", 3, current(big2).getDamage());
        AssertJUnit.assertTrue(in(big2, ZoneType.Battlefield));

        newGame();
        lands("Forest", 2, me);
        grave("Ornithopter", opp);
        grave("Satyr Rambler", opp);
        grave("Healers Hawk", me);
        final int lib = count(opp, ZoneType.Library);
        final Card survive = grave("Struggle // Survive", me);
        AssertJUnit.assertFalse("Struggle can't be cast from the graveyard", playable(survive, me, "Struggle"));
        cast(me, face(survive, me, "Survive"), targeting(opp));
        AssertJUnit.assertEquals("the opponent's graveyard is in their library", lib + 2, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("mine is untouched", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue("exiled", in(survive, ZoneType.Exile));
        AssertJUnit.assertEquals("1G", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Unity // Strength

    @Test
    public void unityStrength() {
        newGame();
        lands("Plains", 3, me);
        final Card card = hand("Unity // Strength", me);
        AssertJUnit.assertTrue("a flash sorcery", flash(card));
        cast(me, face(card, me, "Unity"), targeting());
        final List<Card> birds = tokens(me);
        AssertJUnit.assertEquals("a Bird, populated into two", 2, birds.size());
        for (final Card b : birds) {
            AssertJUnit.assertEquals(102, pt(current(b)));
            AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.FLYING));
            AssertJUnit.assertTrue(current(b).getColor().hasWhite());
        }
        AssertJUnit.assertEquals("2W", 0, untappedLands(me));

        newGame();
        lands("Forest", 2, me);
        final Card chosen = creature("Satyr Rambler", me);
        creature("Healers Hawk", me);
        creature("Arbor Elf", opp);
        choices(me).prefer = called("Satyr Rambler");
        cast(me, face(hand("Unity // Strength", me), me, "Strength"), targeting());
        AssertJUnit.assertEquals("+2/+2 for my two creatures", 403, pt(current(chosen)));

        newGame();
        lands("Plains", 3, me);
        lands("Forest", 2, me);
        final Card c = creature("Satyr Rambler", me);
        choices(me).prefer = called("Satyr Rambler");
        cast(me, fused(hand("Unity // Strength", me), me), targeting());
        AssertJUnit.assertEquals("two Birds", 2, tokens(me).size());
        AssertJUnit.assertEquals("three creatures: +3/+3", 504, pt(current(c)));
        AssertJUnit.assertEquals("2W and 1G", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- Wind // Rain

    @Test
    public void windRain() {
        newGame();
        lands("Plains", 6, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Satyr Rambler", opp);
        final Card gem = enter("Reapers Talisman", opp);
        addToken("c_a_treasure_sac", me);
        final int myLib = count(me, ZoneType.Library);
        final int oppLib = count(opp, ZoneType.Library);
        cast(me, face(hand("Wind // Rain", me), me, "Wind"), targeting());
        AssertJUnit.assertTrue("on the bottom of its owner's library", in(mine, ZoneType.Library));
        AssertJUnit.assertTrue(in(theirs, ZoneType.Library));
        AssertJUnit.assertEquals(myLib + 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(oppLib + 1, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals("the bottom card is that creature", "Woolly Thoctar",
                me.getZone(ZoneType.Library).get(count(me, ZoneType.Library) - 1).getName());
        AssertJUnit.assertEquals("Satyr Rambler", opp.getZone(ZoneType.Library).get(count(opp, ZoneType.Library) - 1).getName());
        AssertJUnit.assertTrue("noncreature permanents stay", in(gem, ZoneType.Battlefield));
        AssertJUnit.assertEquals("4WW", 0, untappedLands(me));

        newGame();
        lands("Mountain", 4, me);
        final Card land = lands("Forest", 1, opp).get(0);
        final Card card = hand("Wind // Rain", me);
        AssertJUnit.assertTrue("Rain is a flash sorcery", current(card).getAllPossibleAbilities(me, false).stream()
                .filter(sa -> sa.isSpell() && sa.getCardState().getName().equals("Rain"))
                .allMatch(sa -> sa.getCardState().getType().hasSupertype(forge.card.CardType.Supertype.Flash)));
        cast(me, face(card, me, "Rain"), targeting(land));
        AssertJUnit.assertTrue("destroyed", in(land, ZoneType.Graveyard));
    }
}
