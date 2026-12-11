package forge.tbld;

import forge.ai.AiCardMemory;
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

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Placeholder cards, sixteenth batch (unused cards of every colour, Ardent Ritual to Wrecking Ball):
 * each card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards16Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Ardent Ritual",
            "Box of Mysteries",
            "Cackling Corsair",
            "Compiled Knowledge",
            "Conrad the First Light",
            "Copper-Gobbler",
            "Coral Barrens",
            "Cosmic Break",
            "Devotional Fervor",
            "Distortion Barrier",
            "Dominion Charm",
            "Elesh Norn Supreme Despot",
            "Elspeth Selfless Paladin",
            "Exciting Opportunity",
            "Firenado",
            "Hogtie",
            "Istaus Favor",
            "Listening Post",
            "Mantle Stoker",
            "Mark of Clarity",
            "Markov Socialite",
            "Raise the Standard",
            "Ramari Hunt Captain",
            "Rampage of the Valkyries",
            "Reliquary Beholder",
            "Ride Down",
            "Righteous Purge",
            "Rotting Butcher",
            "Roughscale Poacher",
            "Sailfin Merfolk",
            "Samrish Crackshot",
            "Sawtooth Wanderer",
            "Search and Seizure",
            "Silver Plume Griffon",
            "Skirmish Rhino",
            "Smash to Pieces",
            "Smite the Insolent",
            "Snoop Around",
            "Strike Down",
            "Terminal Event",
            "Tigers Claw Apprentice",
            "Tinfeather Familiar",
            "Unstable Obelisk",
            "Walking Beanstalk",
            "Warleaders Helix",
            "Wide-Eyed Remnant",
            "Wrecking Ball");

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

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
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

    // ---- tests ----------------------------------------------------------------------------------------------

    @Test
    public void ardentRitual() {
        newGame();
        lands("Swamp", 2, me);
        final Card r = hand("Ardent Ritual", me);
        cast(r);
        AssertJUnit.assertEquals("BBB", 3, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals("lose 3 life", 17, me.getLife());
        AssertJUnit.assertEquals("five energy", 5, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void boxOfMysteries() {
        newGame();
        lands("Mountain", 2, me);
        final Card box = creature("Box of Mysteries", me);
        library(opp, "Woolly Thoctar", "Arbor Elf");
        final int before = count(opp, ZoneType.Library);
        activate(box, "Exile the top card", opp);
        AssertJUnit.assertEquals("their top card is exiled", 1, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(before - 1, count(opp, ZoneType.Library));
        final Card exiled = opp.getCardsIn(ZoneType.Exile).get(0);
        AssertJUnit.assertTrue("face down", current(exiled).isFaceDown());
        AssertJUnit.assertTrue("the box tapped", current(box).isTapped());
        library(me, "Woolly Thoctar", "Ornithopter");
        untapAll(me);
        activate(box, "Exile the top card", me);
        AssertJUnit.assertEquals("my own top card too", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));
        cast(hand("Smash to Pieces", me), box);
        AssertJUnit.assertTrue("the box went to the graveyard", in(box, ZoneType.Graveyard));
        AssertJUnit.assertEquals("their card went to their hand", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("Arbor Elf", opp.getCardsIn(ZoneType.Hand).get(0).getName());
        AssertJUnit.assertEquals("my card to mine", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));
    }

    @Test
    public void cacklingCorsair() {
        newGame();
        library(me, "Mountain");
        final Card c = creature("Cackling Corsair", me);
        final Card e = creature("Arbor Elf", me);
        attack(me, null, c, e);
        AssertJUnit.assertTrue("menace", current(c).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertEquals("exiled the top card", 1, count(me, ZoneType.Exile));
        final Card top = me.getCardsIn(ZoneType.Exile).get(0);
        AssertJUnit.assertFalse("and may play it", current(top).mayPlay(me).isEmpty());
        AssertJUnit.assertEquals(2, pt(current(c)) / 100);

        newGame();
        library(me, "Mountain");
        final Card c2 = creature("Cackling Corsair", me);
        attack(me, null, c2);
        AssertJUnit.assertFalse("one attacker: no menace", current(c2).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
    }

    @Test
    public void compiledKnowledge() {
        newGame();
        lands("Island", 2, me);
        final Card k = hand("Compiled Knowledge", me);
        cast(k);
        AssertJUnit.assertEquals("no others: draw one", 1, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 2, me);
        grave("Compiled Knowledge", me);
        grave("Compiled Knowledge", opp);
        grave("Woolly Thoctar", me);
        final Card k2 = hand("Compiled Knowledge", me);
        cast(k2);
        AssertJUnit.assertEquals("two in graveyards, plus one", 3, count(me, ZoneType.Hand));
    }

    @Test
    public void conradTheFirstLight() {
        newGame();
        lands("Plains", 5, me);
        final Card c = creature("Conrad the First Light", me);
        AssertJUnit.assertEquals(101, pt(current(c)));
        AssertJUnit.assertTrue(current(c).getType().isLegendary());
        activate(c, "Create a 3/3");
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card angel = tokens(me).get(0);
        AssertJUnit.assertEquals(303, pt(current(angel)));
        AssertJUnit.assertTrue(current(angel).hasKeyword(Keyword.FLYING) && current(angel).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals(5, tapped(me));

        newGame();
        lands("Plains", 1, me);
        final Card c2 = creature("Conrad the First Light", me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        activate(c2, "+1/+1");
        AssertJUnit.assertTrue("sacrificed", in(c2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(705, pt(current(mine)));
        AssertJUnit.assertEquals("only mine", 604, pt(current(theirs)));
    }

    @Test
    public void copperGobbler() {
        newGame();
        lands("Forest", 2, me);
        final Card g = hand("Copper-Gobbler", me);
        cast(g);
        AssertJUnit.assertTrue(in(g, ZoneType.Battlefield));
        AssertJUnit.assertEquals(102, pt(current(g)));
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.REACH));
        AssertJUnit.assertTrue(current(g).getType().hasSubtype("Frog"));
        AssertJUnit.assertEquals("no treasures yet", 0, tokens(me).size());
        kill(g);
        AssertJUnit.assertEquals("leaves play: two Treasures", 2, tokens(me).stream().filter(x -> named(x, "Treasure Token")).count());

        newGame();
        lands("Forest", 3, me);
        final Card g2 = hand("Copper-Gobbler", me);
        cast(me, alternative(g2, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue("evoked: sacrificed", in(g2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("and two Treasures", 2, tokens(me).stream().filter(x -> named(x, "Treasure Token")).count());
        AssertJUnit.assertEquals("2G", 3, tapped(me));
    }

    @Test
    public void coralBarrens() {
        newGame();
        lands("Forest", 3, me);
        final Card b = enter("Coral Barrens", me);
        final Card mesa = enter("Outback Mesa", opp);
        final Card basic = lands("Forest", 1, opp).get(0);
        mana(b, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        untapAll(me);
        activate(b, "Destroy target non-basic-typed land", mesa);
        AssertJUnit.assertTrue("destroyed", in(mesa, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed", in(b, ZoneType.Graveyard));
        AssertJUnit.assertTrue("a basic land is not a target", in(basic, ZoneType.Battlefield));

        newGame();
        lands("Forest", 2, me);
        final Card b2 = enter("Coral Barrens", me);
        final SpellAbility sa = ability(current(b2), "Destroy target non-basic-typed land");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("needs three basic-typed lands", sa.canPlay());
        lands("Island", 1, me);
        AssertJUnit.assertTrue(sa.canPlay());
    }

    @Test
    public void cosmicBreak() {
        newGame();
        lands("Mountain", 5, me);
        lands("Forest", 1, me);
        final Card brute = creature("Bridge Brute", me);
        final Card myr = creature("Darksteel Myr", me);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card big = creature("Zetalpa Primal Dawn", opp);
        activate(brute, "Regenerate");
        cast(hand("Cosmic Break", me));
        AssertJUnit.assertTrue("5 damage kills a Myr that is no longer indestructible", in(myr, ZoneType.Graveyard));
        AssertJUnit.assertTrue("and can't be regenerated", in(brute, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(mine, ZoneType.Graveyard));
        AssertJUnit.assertTrue("their Thoctar too", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue("an 8/8 survives 5 damage", in(big, ZoneType.Battlefield));
        AssertJUnit.assertEquals(5, current(big).getDamage());

        newGame();
        lands("Forest", 1, me);
        final Card brute2 = creature("Bridge Brute", me);
        final Card myr2 = creature("Darksteel Myr", me);
        activate(brute2, "Regenerate");
        kill(brute2);
        AssertJUnit.assertTrue("without Cosmic Break the shield works", in(brute2, ZoneType.Battlefield));
        kill(myr2);
        AssertJUnit.assertTrue("and the Myr is indestructible", in(myr2, ZoneType.Battlefield));
    }

    @Test
    public void devotionalFervor() {
        newGame();
        lands("Mountain", 5, me);
        creature("Mantle Stoker", me);
        final Card f = enter("Devotional Fervor", me);
        final Card elf = creature("Arbor Elf", me);
        final Card idle = creature("Arbor Elf", me);
        AssertJUnit.assertEquals("not attacking: no bonus", 101, pt(current(elf)));
        attack(me, null, elf);
        AssertJUnit.assertEquals("1 + devotion to red: Mantle Stoker RR and the enchantment R", 20 - 4, opp.getLife());
        AssertJUnit.assertEquals(101, pt(current(idle)));
        AssertJUnit.assertTrue(in(f, ZoneType.Battlefield));

        newGame();
        final Card f2 = enter("Devotional Fervor", me);
        final Card elf2 = creature("Arbor Elf", me);
        attack(me, null, elf2);
        AssertJUnit.assertEquals("devotion 1", 18, opp.getLife());
        AssertJUnit.assertTrue(in(f2, ZoneType.Battlefield));
    }

    @Test
    public void distortionBarrier() {
        newGame();
        final Card barrier = enter("Distortion Barrier", me);
        AssertJUnit.assertTrue("devoid", current(barrier).isColorless());
        final Card colored = creature("Arbor Elf", me);
        attack(me, null, colored);
        AssertJUnit.assertEquals("can't pay 3: no attack", 20, opp.getLife());

        newGame();
        enter("Distortion Barrier", me);
        lands("Forest", 3, me);
        final Card colored2 = creature("Arbor Elf", me);
        attack(me, null, colored2);
        AssertJUnit.assertEquals("paid 3 and attacked", 19, opp.getLife());
        AssertJUnit.assertEquals(3, tapped(me));

        newGame();
        enter("Distortion Barrier", me);
        final Card colorless = creature("Frogmite", me);
        attack(me, null, colorless);
        AssertJUnit.assertEquals("a colorless creature attacks free", 18, opp.getLife());
    }

    @Test
    public void dominionCharm() {
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card t = creature("Woolly Thoctar", opp);
        choices(me).modes.add("-5/-5");
        cast(hand("Dominion Charm", me), t);
        AssertJUnit.assertTrue("-5/-5 kills the 6/4", in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals(3, tapped(me));

        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card o = creature("Ornithopter", opp);
        choices(me).modes.add("Destroy target artifact or enchantment");
        cast(hand("Dominion Charm", me), o);
        AssertJUnit.assertTrue(in(o, ZoneType.Graveyard));

        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        lands("Island", 1, me);
        lands("Swamp", 2, opp);
        final SpellAbility ritual = oppCasts("Ardent Ritual");
        choices(me).modes.add("Counter target sorcery spell");
        cast(hand("Dominion Charm", me), ritual);
        AssertJUnit.assertTrue("countered", countered(ritual));
        AssertJUnit.assertEquals("its text didn't happen", 20, opp.getLife());
    }

    @Test
    public void eleshNornSupremeDespot() {
        newGame();
        final Card e = creature("Elesh Norn Supreme Despot", me);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        AssertJUnit.assertEquals(207, pt(current(e)));
        AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals("other creatures I control +2/+0", 301, pt(current(mine)));
        AssertJUnit.assertEquals("theirs get -2/-0", -2 + 1, current(theirs).getNetPower());
        AssertJUnit.assertEquals(1, current(theirs).getNetToughness());
    }

    @Test
    public void elspethSelflessPaladin() {
        newGame();
        lands("Plains", 5, me);
        creature("Woolly Thoctar", opp);
        choices(me).modes.add("Create two");
        final Card e = hand("Elspeth Selfless Paladin", me);
        cast(e);
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(tokens(me).get(0)));
        AssertJUnit.assertEquals(101, pt(tokens(me).get(1)));
        AssertJUnit.assertEquals(403, pt(current(e)));
        AssertJUnit.assertEquals("nothing destroyed", 1, countNamed(opp, ZoneType.Battlefield, "Woolly Thoctar"));

        newGame();
        lands("Plains", 5, me);
        final Card bigMine = creature("Woolly Thoctar", me);
        final Card bigTheirs = creature("Woolly Thoctar", opp);
        final Card smallTheirs = creature("Arbor Elf", opp);
        choices(me).modes.add("Destroy all other creatures");
        final Card e2 = hand("Elspeth Selfless Paladin", me);
        cast(e2);
        AssertJUnit.assertTrue(in(bigMine, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(bigTheirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue("power 1 stays", in(smallTheirs, ZoneType.Battlefield));
        AssertJUnit.assertTrue("Elspeth stays", in(e2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void excitingOpportunity() {
        newGame();
        lands("Island", 7, me);
        final int turn = game.getPhaseHandler().getTurn();
        choices(me).modes.add("draws four");
        cast(hand("Exciting Opportunity", me), me);
        AssertJUnit.assertEquals("draw four", 4, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, tokens(me).size());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("no extra turn", turn + 2, game.getPhaseHandler().getTurn());

        newGame();
        lands("Island", 7, me);
        final int turn2 = game.getPhaseHandler().getTurn();
        choices(me).modes.add("Treasure");
        cast(hand("Exciting Opportunity", me), me);
        AssertJUnit.assertEquals("two Treasures", 2, tokens(me).stream().filter(x -> named(x, "Treasure Token")).count());
        AssertJUnit.assertEquals("no draw", 0, count(me, ZoneType.Hand));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my extra turn comes next", turn2 + 1, game.getPhaseHandler().getTurn());

        newGame();
        lands("Island", 7, me);
        choices(me).modes.add("draws four");
        cast(hand("Exciting Opportunity", me), opp);
        AssertJUnit.assertEquals("target player: they draw", 4, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
    }

    @Test
    public void firenado() {
        newGame();
        lands("Mountain", 3, me);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Firenado", me), t);
        AssertJUnit.assertEquals("2 damage, no storm", 2, current(t).getDamage());
        AssertJUnit.assertTrue(in(t, ZoneType.Battlefield));

        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 2, me);
        final Card t2 = creature("Woolly Thoctar", opp);
        cast(hand("Arbor Elf", me));
        cast(hand("Firenado", me), t2);
        AssertJUnit.assertTrue("storm: the original and one copy make 4 damage", in(t2, ZoneType.Graveyard));
    }

    @Test
    public void hogtie() {
        newGame();
        lands("Plains", 1, me);
        final Card c = creature("Arbor Elf", me);
        cast(hand("Hogtie", me), c);
        AssertJUnit.assertTrue("only one creature: it can attack", CombatUtil.canAttack(current(c), opp));
        final Card attacker0 = creature("Arbor Elf", opp);
        AssertJUnit.assertTrue("and block", CombatUtil.canBlock(attacker0, current(c)));

        creature("Woolly Thoctar", me);
        resolve();
        AssertJUnit.assertFalse("two creatures: can't attack", CombatUtil.canAttack(current(c), opp));
        final Card attacker = creature("Arbor Elf", opp);
        AssertJUnit.assertFalse("or block", CombatUtil.canBlock(attacker, current(c)));
    }

    @Test
    public void istausFavor() {
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        final Card c = creature("Arbor Elf", me);
        cast(hand("Istaus Favor", me), c);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.HEXPROOF));
        attack(me, null, c);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals("combat damage to a player: draw a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));

        newGame();
        final Card c2 = creature("Arbor Elf", me);
        attack(me, null, c2);
        AssertJUnit.assertEquals("without the aura no draw", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void listeningPost() {
        newGame();
        lands("Island", 2, me);
        final Card p = enter("Listening Post", me);
        AssertJUnit.assertTrue(current(p).getType().hasSubtype("Station"));
        mana(p, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        untapAll(me);
        library(me, "Woolly Thoctar", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Arbor Elf");
        activate(p, "Scan");
        AssertJUnit.assertEquals("exiled one of the top two", 1, countNamed(me, ZoneType.Exile, "Arbor Elf"));
        AssertJUnit.assertEquals("the other stays on top", "Woolly Thoctar", me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("2 and tapping itself", 3, tapped(me));
    }

    @Test
    public void mantleStoker() {
        newGame();
        lands("Mountain", 2, me);
        lands("Swamp", 4, me);
        final Card m = hand("Mantle Stoker", me);
        cast(m);
        AssertJUnit.assertEquals(101, pt(current(m)));
        cast(hand("Ardent Ritual", me));
        AssertJUnit.assertEquals("original and copy: two lots of BBB", 6, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals(14, me.getLife());
        AssertJUnit.assertEquals(10, me.getCounters(CounterEnumType.ENERGY));
        me.getManaPool().clearPool(false);
        cast(hand("Ardent Ritual", me));
        AssertJUnit.assertEquals("only the next sorcery is copied", 3, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals(11, me.getLife());
        AssertJUnit.assertEquals(15, me.getCounters(CounterEnumType.ENERGY));

        newGame();
        lands("Mountain", 2, me);
        lands("Swamp", 2, me);
        cast(hand("Mantle Stoker", me));
        cast(hand("Ornithopter", me));
        cast(hand("Ardent Ritual", me));
        AssertJUnit.assertEquals("a creature spell isn't a sorcery; the next sorcery is copied", 6, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLACK));
    }

    @Test
    public void markOfClarity() {
        newGame();
        lands("Plains", 7, me);
        final Card o1 = creature("Ornithopter", opp);
        final Card o2 = creature("Ornithopter", opp);
        final Card spare = creature("Woolly Thoctar", opp);
        final Card mark = hand("Mark of Clarity", me);
        cast(mark, o1);
        AssertJUnit.assertTrue("exiled, not destroyed", in(o1, ZoneType.Exile));
        AssertJUnit.assertTrue(in(mark, ZoneType.Graveyard));
        AssertJUnit.assertEquals(3, tapped(me));
        cast(me, alternative(mark, SpellAbility::isFlashback), targeting(o2));
        AssertJUnit.assertTrue(in(o2, ZoneType.Exile));
        AssertJUnit.assertTrue("flashback: exiled after", in(mark, ZoneType.Exile));
        AssertJUnit.assertEquals("3W", 7, tapped(me));
        AssertJUnit.assertTrue(in(spare, ZoneType.Battlefield));
    }

    @Test
    public void markovSocialite() {
        newGame();
        final Card m = creature("Markov Socialite", me);
        AssertJUnit.assertEquals(301, pt(current(m)));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.LIFELINK));
        attack(me, null, m);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals("lifelink", 23, me.getLife());

        newGame();
        lands("Swamp", 2, me);
        final Card m2 = creature("Markov Socialite", me);
        creature("Arbor Elf", me);
        final int creatures = me.getCreaturesInPlay().size();
        activate(m2, "Gain 3 life");
        AssertJUnit.assertEquals(23, me.getLife());
        AssertJUnit.assertEquals("sacrificed a creature", creatures - 1, me.getCreaturesInPlay().size());
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void ramariHuntCaptain() {
        newGame();
        final Card c = creature("Ramari Hunt Captain", me);
        final Card m = creature("Sailfin Merfolk", me);
        final Card e = creature("Arbor Elf", me);
        final Card theirs = creature("Sailfin Merfolk", opp);
        AssertJUnit.assertEquals("itself isn't boosted", 202, pt(current(c)));
        AssertJUnit.assertTrue(current(c).hasFlashSupertype());
        AssertJUnit.assertEquals("other Merfolk +1/+0", 201, pt(current(m)));
        AssertJUnit.assertEquals("non-Merfolk", 101, pt(current(e)));
        AssertJUnit.assertEquals("their Merfolk", 101, pt(current(theirs)));
    }

    @Test
    public void rampageOfTheValkyries() {
        newGame();
        lands("Plains", 4, me);
        lands("Swamp", 1, me);
        creature("Arbor Elf", opp);
        creature("Arbor Elf", opp);
        final Card r = hand("Rampage of the Valkyries", me);
        cast(r);
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card angel = tokens(me).get(0);
        AssertJUnit.assertEquals(303, pt(current(angel)));
        AssertJUnit.assertTrue(current(angel).hasKeyword(Keyword.FLYING) && current(angel).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue(current(angel).getType().hasSubtype("Angel"));
        AssertJUnit.assertEquals(2, opp.getCreaturesInPlay().size());
        kill(angel);
        AssertJUnit.assertEquals("an Angel died: each other player sacrifices a creature", 1, opp.getCreaturesInPlay().size());

        newGame();
        enter("Rampage of the Valkyries", me);
        creature("Arbor Elf", opp);
        final Card mine = creature("Arbor Elf", me);
        kill(mine);
        AssertJUnit.assertEquals("a non-Angel dying does nothing", 1, opp.getCreaturesInPlay().size());
    }

    @Test
    public void raiseTheStandard() {
        newGame();
        lands("Plains", 3, me);
        creature("Arbor Elf", me);
        choices(me).modes.add("Create two");
        cast(hand("Raise the Standard", me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(tokens(me).get(0)));
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        lands("Plains", 3, me);
        creature("Arbor Elf", me);
        creature("Arbor Elf", me);
        choices(me).modes.add("Gain 1 life");
        cast(hand("Raise the Standard", me));
        AssertJUnit.assertEquals("one for each creature", 22, me.getLife());
        AssertJUnit.assertEquals(0, tokens(me).size());

        newGame();
        lands("Plains", 3, me);
        creature("Arbor Elf", me);
        cast(me, withOptionalCosts(hand("Raise the Standard", me)), null);
        AssertJUnit.assertEquals("entwine: both", 2, tokens(me).size());
        AssertJUnit.assertEquals("tokens first, then 3 creatures", 23, me.getLife());
        AssertJUnit.assertEquals("1W and W", 3, tapped(me));
    }

    @Test
    public void reliquaryBeholder() {
        newGame();
        lands("Island", 5, me);
        final Card b = hand("Reliquary Beholder", me);
        AssertJUnit.assertTrue("affinity for Islands: five Islands pay the 5", canPay(b.getFirstSpellAbility()));
        cast(b);
        AssertJUnit.assertTrue(in(b, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, tapped(me));
        AssertJUnit.assertEquals(204, pt(current(b)));
        AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.PROWESS));

        newGame();
        lands("Island", 1, me);
        lands("Swamp", 3, me);
        final Card b2 = hand("Reliquary Beholder", me);
        AssertJUnit.assertFalse("one Island: it costs 4U, which four lands can't pay", canPay(b2.getFirstSpellAbility()));
        lands("Island", 1, me);
        AssertJUnit.assertTrue("two Islands: it costs 3U, which five lands pay", canPay(b2.getFirstSpellAbility()));
    }

    @Test
    public void rideDown() {
        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card attacker = creature("Woolly Thoctar", me);
        final Card blocker = creature("Arbor Elf", opp);
        choices(me).attackers = List.of(attacker);
        choices(opp).blocks = Map.of(blocker, attacker);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        final int lib = count(me, ZoneType.Library);
        final Card rd = hand("Ride Down", me);
        cast(rd, blocker);
        AssertJUnit.assertTrue("the blocking creature is destroyed", in(blocker, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the attacker it blocked gains trample", current(attacker).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue("the attacker lives", in(attacker, ZoneType.Battlefield));
        AssertJUnit.assertEquals("draw a card", lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void righteousPurge() {
        newGame();
        lands("Plains", 2, me);
        creature("Arbor Elf", me);
        final Card t = creature("Woolly Thoctar", opp);
        final int permanents = me.getCardsIn(ZoneType.Battlefield).size();
        cast(hand("Righteous Purge", me), t);
        AssertJUnit.assertTrue("exiled", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals("I sacrificed a permanent", permanents - 1, me.getCardsIn(ZoneType.Battlefield).size());
        AssertJUnit.assertEquals(2, tapped(me) + (int) me.getCardsIn(ZoneType.Graveyard).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals("Plains tapped for WW", 1, count(me, ZoneType.Graveyard) - (int) me.getCardsIn(ZoneType.Graveyard).stream().filter(c -> named(c, "Righteous Purge")).count());
    }

    @Test
    public void rottingButcher() {
        newGame();
        final Card b = enter("Rotting Butcher", me);
        AssertJUnit.assertTrue("enters tapped", current(b).isTapped());
        AssertJUnit.assertEquals(301, pt(current(b)));
        AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertTrue(current(b).getType().hasSubtype("Zombie"));
    }

    @Test
    public void roughscalePoacher() {
        newGame();
        final Card theirs = creature("Sailfin Merfolk", opp);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).targets = List.of(theirs);
        final Card p = enter("Roughscale Poacher", me);
        AssertJUnit.assertTrue("the Merfolk is destroyed", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue("a non-Merfolk stays", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertEquals(202, pt(current(p)));
        AssertJUnit.assertTrue(current(p).hasKeyword(Keyword.MENACE));

        newGame();
        final Card mine = creature("Sailfin Merfolk", me);
        choices(me).targets = List.of(mine);
        enter("Roughscale Poacher", me);
        AssertJUnit.assertTrue("any Merfolk, mine too", in(mine, ZoneType.Graveyard));
    }

    @Test
    public void sailfinMerfolk() {
        newGame();
        final Card m = creature("Sailfin Merfolk", me);
        final Card elf = creature("Arbor Elf", me);
        elf.setTapped(true);
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.FLYING));
        choices(me).targets = List.of(elf);
        attack(me, null, m);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertFalse("untapped by the trigger", current(elf).isTapped());
    }

    @Test
    public void samrishCrackshot() {
        newGame();
        final Card other = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(other);
        final Card c = enter("Samrish Crackshot", me);
        AssertJUnit.assertEquals(102, pt(current(c)));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertTrue(current(c).hasFlashSupertype());
        AssertJUnit.assertEquals("+4/+0 for the other creature", 1004, pt(current(other)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", 604, pt(current(other)));
    }

    @Test
    public void sawtoothWanderer() {
        newGame();
        final Card src = creature("Arbor Elf", me);
        damage(src, opp, 1, false);
        final Card w = enter("Sawtooth Wanderer", me);
        AssertJUnit.assertEquals(202, pt(current(w)));
        AssertJUnit.assertEquals("an opponent lost life: draw a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("and lose 2 life", 18, me.getLife());

        newGame();
        enter("Sawtooth Wanderer", me);
        AssertJUnit.assertEquals("nobody lost life: nothing", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void searchAndSeizure() {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        hand("Woolly Thoctar", opp);
        hand("Mountain", opp);
        choices(me).prefer = x -> named(x, "Woolly Thoctar");
        cast(hand("Search and Seizure", me), opp);
        AssertJUnit.assertEquals("they discarded the nonland card", 1, countNamed(opp, ZoneType.Graveyard, "Woolly Thoctar"));
        AssertJUnit.assertEquals("the land stays", 1, countNamed(opp, ZoneType.Hand, "Mountain"));
        AssertJUnit.assertEquals("no draw", 0, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        hand("Woolly Thoctar", opp);
        choices(me).prefer = x -> false;
        cast(hand("Search and Seizure", me), opp);
        AssertJUnit.assertEquals("I chose nothing: they keep it", 1, countNamed(opp, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertEquals("and I draw a card", 1, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        hand("Mountain", opp);
        choices(me).prefer = x -> true;
        cast(hand("Search and Seizure", me), opp);
        AssertJUnit.assertEquals("only a land in hand: nothing to choose", 1, countNamed(opp, ZoneType.Hand, "Mountain"));
        AssertJUnit.assertEquals("so I draw", 1, count(me, ZoneType.Hand));
    }

    @Test
    public void silverPlumeGriffon() {
        newGame();
        final Card g = creature("Silver Plume Griffon", me);
        final Card elf = creature("Arbor Elf", me);
        elf.setTapped(true);
        AssertJUnit.assertEquals(303, pt(current(g)));
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("ward 2", 2, current(g).getKeywordMagnitude(Keyword.WARD));
        choices(me).targets = List.of(elf);
        attack(me, null, g);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertFalse("untapped by the attack trigger", current(elf).isTapped());
    }

    @Test
    public void skirmishRhino() {
        newGame();
        final Card r = enter("Skirmish Rhino", me);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertEquals(304, pt(current(r)));
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.TRAMPLE));
    }

    @Test
    public void smashToPieces() {
        newGame();
        lands("Mountain", 2, me);
        final Card o = creature("Ornithopter", opp);
        cast(hand("Smash to Pieces", me), o);
        AssertJUnit.assertTrue(in(o, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2 damage to its controller", 18, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());

        newGame();
        lands("Mountain", 2, me);
        final Card myr = creature("Darksteel Myr", opp);
        cast(hand("Smash to Pieces", me), myr);
        AssertJUnit.assertTrue("indestructible: not destroyed", in(myr, ZoneType.Battlefield));
        AssertJUnit.assertEquals("so no damage", 20, opp.getLife());
    }

    @Test
    public void smiteTheInsolent() {
        newGame();
        lands("Plains", 1, me);
        final Card big = creature("Woolly Thoctar", opp);
        choices(me).modes.add("power 3 or greater");
        cast(hand("Smite the Insolent", me), big);
        AssertJUnit.assertTrue(in(big, ZoneType.Graveyard));

        newGame();
        lands("Plains", 1, me);
        final Card black = creature("Rotting Butcher", opp);
        choices(me).modes.add("black creature");
        cast(hand("Smite the Insolent", me), black);
        AssertJUnit.assertTrue(in(black, ZoneType.Graveyard));
    }

    @Test
    public void snoopAround() {
        newGame();
        lands("Island", 1, me);
        scried = 0;
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onScry(final forge.game.event.GameEventScry e) {
                scried += e.toTop() + e.toBottom();
            }
        });
        choices(me).modes.add("Scry 1");
        cast(hand("Snoop Around", me));
        AssertJUnit.assertEquals("scry 1", 1, scried);
        AssertJUnit.assertEquals("draw a card", 1, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 1, me);
        final Card secret = hand("Ornithopter", opp);
        AssertJUnit.assertFalse(AiCardMemory.isRememberedCard(me, secret, AiCardMemory.MemorySet.REVEALED_CARDS));
        choices(me).modes.add("Look at target opponent");
        cast(hand("Snoop Around", me), opp);
        AssertJUnit.assertTrue("looked at their hand", AiCardMemory.isRememberedCard(me, secret, AiCardMemory.MemorySet.REVEALED_CARDS));
        AssertJUnit.assertEquals("draw a card", 1, count(me, ZoneType.Hand));
    }

    private int scried;

    @Test
    public void strikeDown() {
        newGame();
        lands("Forest", 1, me);
        final Card flyer = creature("Sailfin Merfolk", opp);
        cast(hand("Strike Down", me), flyer);
        AssertJUnit.assertTrue("destroyed", in(flyer, ZoneType.Graveyard));

        newGame();
        lands("Forest", 1, me);
        final Card ground = creature("Woolly Thoctar", opp);
        final SpellAbility sa = hand("Strike Down", me).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a creature without flying is no target", sa.canTarget(ground));
    }

    @Test
    public void tinfeatherFamiliar() {
        newGame();
        library(me, "Woolly Thoctar", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Arbor Elf");
        final Card f = enter("Tinfeather Familiar", me);
        AssertJUnit.assertEquals(101, pt(current(f)));
        AssertJUnit.assertTrue(current(f).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(f).getType().isArtifact() && current(f).getType().isCreature());
        AssertJUnit.assertEquals("scan exiled one of the top two", 1, countNamed(me, ZoneType.Exile, "Arbor Elf"));
        AssertJUnit.assertEquals("the other stays on top", "Woolly Thoctar", me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("no draw yet", 0, count(me, ZoneType.Hand));
        kill(f);
        AssertJUnit.assertEquals("dies: draw a card", 1, count(me, ZoneType.Hand));
    }

    @Test
    public void terminalEvent() {
        newGame();
        lands("Swamp", 5, me);
        final Card small = creature("Arbor Elf", me);
        final Card three = creature("Woolly Thoctar", opp);
        final Card big = creature("Resolute Archangel", me);
        final Card myr = creature("Darksteel Myr", opp);
        cast(hand("Terminal Event", me));
        AssertJUnit.assertTrue("mana value 1", in(small, ZoneType.Graveyard));
        AssertJUnit.assertTrue("mana value 3, theirs too", in(three, ZoneType.Graveyard));
        AssertJUnit.assertTrue("mana value 3 but indestructible", in(myr, ZoneType.Battlefield));
        AssertJUnit.assertTrue("a bigger creature stays", in(big, ZoneType.Battlefield));

        newGame();
        lands("Swamp", 1, me);
        library(me, "Woolly Thoctar");
        final Card t = hand("Terminal Event", me);
        activate(t, "Cycling");
        AssertJUnit.assertTrue(in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals("cycled: drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void wreckingBall() {
        newGame();
        lands("Swamp", 2, me);
        lands("Mountain", 2, me);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Wrecking Ball", me), t);
        AssertJUnit.assertTrue(in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a Treasure", 1, tokens(me).stream().filter(x -> named(x, "Treasure Token")).count());

        newGame();
        lands("Swamp", 2, me);
        lands("Mountain", 2, me);
        final Card land = lands("Forest", 1, opp).get(0);
        cast(hand("Wrecking Ball", me), land);
        AssertJUnit.assertTrue("or a land", in(land, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).stream().filter(x -> named(x, "Treasure Token")).count());
    }

    @Test
    public void wideEyedRemnant() {
        newGame();
        final Card r = creature("Wide-Eyed Remnant", me);
        AssertJUnit.assertEquals(101, pt(current(r)));
        AssertJUnit.assertTrue(current(r).getType().hasSubtype("Homunculus") && current(r).getType().hasSubtype("Spirit"));
        activate(r, "Draw a card");
        AssertJUnit.assertTrue("sacrificed", in(r, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
    }

    @Test
    public void tigersClawApprentice() {
        newGame();
        lands("Swamp", 1, me);
        final Card ritual = hand("Ardent Ritual", me);
        AssertJUnit.assertFalse("1B with one Swamp", canPay(ritual.getFirstSpellAbility()));

        newGame();
        lands("Swamp", 1, me);
        final Card t = creature("Tigers Claw Apprentice", me);
        AssertJUnit.assertEquals(202, pt(current(t)));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.HASTE));
        final Card ritual2 = hand("Ardent Ritual", me);
        resolve();
        AssertJUnit.assertTrue("sorcery spells cost 1 less", canPay(ritual2.getFirstSpellAbility()));
        cast(ritual2);
        AssertJUnit.assertEquals("cast for B", 3, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLACK));

        newGame();
        creature("Tigers Claw Apprentice", me);
        final Card opps = hand("Ardent Ritual", opp);
        lands("Swamp", 1, opp);
        resolve();
        AssertJUnit.assertFalse("only my sorceries", canPay(opps.getFirstSpellAbility()));
    }

    @Test
    public void walkingBeanstalk() {
        newGame();
        lands("Plains", 5, me);
        final Card w = creature("Walking Beanstalk", me);
        AssertJUnit.assertEquals(101, pt(current(w)));
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.REACH));
        cast(hand("Elspeth Selfless Paladin", me));
        AssertJUnit.assertEquals("mana value 5: two +1/+1 counters", 2, p1p1(current(w)));
        AssertJUnit.assertEquals("and a card", 1, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 1, me);
        final Card w2 = creature("Walking Beanstalk", me);
        cast(hand("Sailfin Merfolk", me));
        AssertJUnit.assertEquals("mana value 1: nothing", 0, p1p1(current(w2)));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
    }

    @Test
    public void unstableObelisk() {
        newGame();
        final Card o = creature("Unstable Obelisk", me);
        mana(o, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());

        newGame();
        lands("Plains", 4, me);
        final Card o2 = creature("Unstable Obelisk", me);
        final Card t = creature("Woolly Thoctar", opp);
        activate(o2, "Destroy target permanent", t);
        AssertJUnit.assertTrue("destroyed", in(t, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed", in(o2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("4 and tapping itself", 4, tapped(me));

        newGame();
        lands("Plains", 3, me);
        final Card o3 = creature("Unstable Obelisk", me);
        final SpellAbility sa = ability(current(o3), "Destroy target permanent");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("costs 4", canPay(sa));
    }

    @Test
    public void warleadersHelix() {
        newGame();
        lands("Mountain", 3, me);
        lands("Plains", 1, me);
        cast(hand("Warleaders Helix", me), opp);
        AssertJUnit.assertEquals(16, opp.getLife());
        AssertJUnit.assertEquals(24, me.getLife());

        newGame();
        lands("Mountain", 3, me);
        lands("Plains", 1, me);
        final Card h = grave("Warleaders Helix", me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", me);
        final Card c = creature("Arbor Elf", me);
        resolve();
        AssertJUnit.assertFalse("no attack yet", current(h).hasKeyword("Flashback:2 R W"));
        attack(me, null, a, b);
        resolve();
        AssertJUnit.assertFalse("two attackers: no battalion", current(h).hasKeyword("Flashback:2 R W"));

        newGame();
        lands("Mountain", 3, me);
        lands("Plains", 1, me);
        final Card h2 = grave("Warleaders Helix", me);
        final Card a2 = creature("Arbor Elf", me);
        final Card b2 = creature("Arbor Elf", me);
        final Card c2 = creature("Arbor Elf", me);
        attack(me, null, a2, b2, c2);
        resolve();
        AssertJUnit.assertTrue("three attackers: flashback", current(h2).hasKeyword("Flashback:2 R W"));
        cast(me, alternative(h2, SpellAbility::isFlashback), targeting(opp));
        AssertJUnit.assertEquals(17 - 4, opp.getLife());
        AssertJUnit.assertEquals(24, me.getLife());
        AssertJUnit.assertTrue("exiled after flashback", in(h2, ZoneType.Exile));
        AssertJUnit.assertEquals(4, tapped(me));
        AssertJUnit.assertTrue(in(c, ZoneType.Battlefield) && in(c2, ZoneType.Battlefield));
    }
}
