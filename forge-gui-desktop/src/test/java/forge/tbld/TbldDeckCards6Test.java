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
import java.util.Map;

/**
 * Placeholder cards that the old decklists use most, sixth batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards6Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Shrieking Chain Fiend", "Loxodon Militant", "Withering Wail", "Justicars Sentence", "Pelios Managorger",
            "Perish Song", "Battlemages Wand", "Crush to Bits", "Stubborn Specter", "Hang", "Chorus Summoner",
            "Crumble Away", "Emmara Advocate for Peace", "Spring Charm", "Aesqus Benthic Oracle",
            "Lavinia Azorius Paragon", "Death of a Champion", "Self-Assembler", "Disconcert", "Love Lost",
            "Nyxborn Slayer", "Pickpocket", "Bile Charm", "End Dispute", "Scrape By", "Speaker Zegana Utopian",
            "Starving Vorapede", "Conclave Guardian Grove", "Falling Stars", "Hexmuddle Changeling", "Slipwhorl",
            "Sootwing Phoenix", "Unwelcome Visitation", "Adaptive Blessing", "Arson", "Banish to the Shadows",
            "Barkmarrow Ghoul", "Conspiracy Charm", "Fiery Fusillade", "Grim Progress", "Hound of Ulamog",
            "Smokescreen", "Antimagic Flux", "Balga Sen Maneater", "Cannibals Supper", "Ignoble End",
            "Leap Through Time", "Legacy", "Lonely Atoll", "Sandstone Sentinel");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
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

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private boolean canPlay(final SpellAbility sa) {
        sa.setActivatingPlayer(sa.getHostCard().getController());
        return sa.canPlay();
    }

    private boolean canPay(final SpellAbility sa, final Player p) {
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private final java.util.Set<Integer> resolved = new java.util.HashSet<>();

    @Override
    protected void newGame() {
        super.newGame();
        resolved.clear();
        game.subscribeToEvents(this);
    }

    /** Records the spells that resolved, so a countered one can be told from a resolved one (both end in the graveyard). */
    @com.google.common.eventbus.Subscribe
    public void onResolved(final forge.game.event.GameEventSpellResolved e) {
        if (e.spell().getHostCard() != null) {
            resolved.add(e.spell().getHostCard().getId());
        }
    }

    private boolean countered(final SpellAbility spell) {
        return in(spell.getHostCard(), ZoneType.Graveyard) && !resolved.contains(spell.getHostCard().getId());
    }

    private boolean canTargetSpell(final Card spell, final Player p, final SpellAbility target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canTargetSpellAbility(target);
    }

    private long treasures(final Player p) {
        return tokens(p).stream().filter(c -> c.getType().hasSubtype("Treasure")).count();
    }

    private long foods(final Player p) {
        return tokens(p).stream().filter(c -> c.getType().hasSubtype("Food")).count();
    }

    private void emptyLibrary(final Player p) {
        new ArrayList<>(p.getZone(ZoneType.Library).getCards()).forEach(c -> p.getZone(ZoneType.Library).remove(c));
    }

    @Test
    public void shriekingChainFiend() {
        newGame();
        creature("Shrieking Chain Fiend", me);
        final int hand = count(me, ZoneType.Hand);
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("drew one, discarded one", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("lost 2 for the discard", 18, me.getLife());
        opp.drawCards(1);
        resolve();
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("the opponent lost 2", 18, opp.getLife());

        // The first card of a draw step doesn't trigger it
        newGame();
        creature("Shrieking Chain Fiend", me);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void loxodonMilitant() {
        newGame();
        lands("Forest", 2, me);
        final Card m = creature("Loxodon Militant", me);
        final Card myToken = addToken("g_4_4_rhino_trample", me);
        final Card theirToken = addToken("g_4_4_rhino_trample", opp);
        final Card theirCreature = creature("Woolly Thoctar", opp);
        final Card myCreature = creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue("me", me.hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue("my land", current(me.getLandsInPlay().get(0)).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue("my token", current(myToken).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse("their token", current(theirToken).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse("their creature", current(theirCreature).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse("my other creature", current(myCreature).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse("not the opponent", opp.hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertEquals(202, pt(current(m)));
        activate(m, "+2/+2");
        AssertJUnit.assertEquals(404, pt(current(m)));
        AssertJUnit.assertEquals(2, tapped(me));
        untapAll(me);
        AssertJUnit.assertFalse("only once each turn", canPlay(ability(current(m), "+2/+2")));
    }

    @Test
    public void witheringWail() {
        newGame();
        lands("Swamp", 3, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card myElf = creature("Arbor Elf", me);
        final Card big = creature("Woolly Thoctar", me);
        cast(hand("Withering Wail", me));
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(myElf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("-2/-2", 402, pt(current(big)));
        AssertJUnit.assertEquals("lose 2 life", 18, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());

        newGame();
        lands("Swamp", 2, me);
        final Card w = hand("Withering Wail", me);
        activate(w, "Transmute");
        AssertJUnit.assertTrue("exiled from the hand", in(w, ZoneType.Exile));
        AssertJUnit.assertEquals("a card with mana value 3", 1, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void justicarsSentence() {
        newGame();
        lands("Plains", 2, me);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).confirm = true;
        choices(me).targets = List.of(elf);
        final Card js = hand("Justicars Sentence", me);
        cast(js);
        AssertJUnit.assertTrue("exiled", in(elf, ZoneType.Exile));
        lands("Plains", 4, me);
        untapAll(me);
        activate(js, "Create a 3/3");
        AssertJUnit.assertTrue("sacrificed", in(js, ZoneType.Graveyard));
        AssertJUnit.assertEquals("it comes back", 1, countNamed(opp, ZoneType.Battlefield, "Arbor Elf"));
        final List<Card> angels = tokens(me);
        AssertJUnit.assertEquals(1, angels.size());
        AssertJUnit.assertEquals(303, pt(angels.get(0)));
        AssertJUnit.assertTrue(angels.get(0).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(angels.get(0).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue(angels.get(0).isWhite());

        // Not a land, not mana value above 3
        newGame();
        lands("Plains", 2, me);
        final Card big = creature("Pelios Managorger", opp); // mana value 4
        final Card land = lands("Swamp", 1, opp).get(0);
        choices(me).confirm = true;
        cast(hand("Justicars Sentence", me));
        AssertJUnit.assertTrue(in(big, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(land, ZoneType.Battlefield));
    }

    @Test
    public void peliosManagorger() {
        newGame();
        lands("Forest", 3, me);
        final Card p = creature("Pelios Managorger", me);
        AssertJUnit.assertTrue(current(p).hasKeyword(Keyword.TRAMPLE));
        final Card f1 = me.getLandsInPlay().get(0);
        final Card f2 = me.getLandsInPlay().get(1);
        mana(f1, null);
        AssertJUnit.assertEquals("one G before it has dealt damage", 1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        attack(me, Map.of(), p);
        AssertJUnit.assertEquals(17, opp.getLife());
        mana(f2, null);
        AssertJUnit.assertEquals("an additional G", 2, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        untapAll(me);
        activate(p, "Regenerate");
        kill(p);
        AssertJUnit.assertTrue("regenerated", in(p, ZoneType.Battlefield));
        AssertJUnit.assertEquals("the first land's extra G paid part of it", 2, tapped(me));
    }

    @Test
    public void perishSong() {
        newGame();
        lands("Plains", 1, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card song = hand("Perish Song", me);
        cast(song);
        AssertJUnit.assertEquals(3, current(song).getCounters(CounterEnumType.TIME));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("not at their upkeep", 3, current(song).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(2, current(song).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(1, current(song).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertTrue(in(mine, ZoneType.Battlefield));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("sacrificed", in(song, ZoneType.Graveyard));
        AssertJUnit.assertTrue("destroy all creatures: mine", in(mine, ZoneType.Graveyard));
        AssertJUnit.assertTrue("destroy all creatures: theirs", in(theirs, ZoneType.Graveyard));
    }

    @Test
    public void battlemagesWand() {
        newGame();
        final Card wand = enter("Battlemages Wand", me);
        activate(wand, "deals 2 damage", opp);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue("sacrificed", in(wand, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 2, me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card w2 = enter("Battlemages Wand", me);
        activate(w2, "+1/+0");
        AssertJUnit.assertEquals(201, pt(current(elf)));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        AssertJUnit.assertEquals(2, tapped(me));
        AssertJUnit.assertTrue("tapped for it", w2.isTapped());

        // Sorcery speed: not with something on the stack
        newGame();
        lands("Mountain", 2, me);
        lands("Island", 1, opp);
        final Card w3 = enter("Battlemages Wand", me);
        oppCasts("Soul Dowsing");
        AssertJUnit.assertFalse(canPlay(ability(current(w3), "+1/+0")));
        AssertJUnit.assertTrue(canPlay(ability(current(w3), "deals 2 damage")));
    }

    @Test
    public void crushToBits() {
        newGame();
        lands("Mountain", 2, me);
        final Card talisman = enter("Reapers Talisman", opp);
        final Card orni = creature("Ornithopter", opp);
        final Card crush = hand("Crush to Bits", me);
        AssertJUnit.assertTrue(crush.getFirstSpellAbility().canTarget(talisman));
        AssertJUnit.assertFalse("not a creature", crush.getFirstSpellAbility().canTarget(orni));
        final int hand = count(me, ZoneType.Hand);
        cast(crush, talisman);
        AssertJUnit.assertTrue(in(talisman, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void stubbornSpecter() {
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, opp);
        final Card spec = creature("Stubborn Specter", me);
        AssertJUnit.assertTrue(current(spec).hasKeyword(Keyword.FLYING));
        final Card orni = creature("Ornithopter", me);
        final SpellAbility touch = oppCasts("Searing Touch", current(orni));
        cast(me, ability(current(spec), "Counter"), targeting(touch));
        AssertJUnit.assertTrue("specter sacrificed", in(spec, ZoneType.Graveyard));
        AssertJUnit.assertTrue("countered", countered(touch));
        AssertJUnit.assertEquals(0, current(orni).getDamage());

        // A spell that targets neither me nor my creatures can't be countered
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, opp);
        final Card spec2 = creature("Stubborn Specter", me);
        final Card theirs = creature("Arbor Elf", opp);
        final SpellAbility touch2 = oppCasts("Searing Touch", current(theirs));
        AssertJUnit.assertFalse(ability(current(spec2), "Counter").canTargetSpellAbility(touch2));
    }

    @Test
    public void hang() {
        newGame();
        lands("Swamp", 2, me);
        final Card two = creature("Loxodon Militant", opp);
        final Card one = creature("Woolly Thoctar", opp);
        final Card hang = hand("Hang", me);
        AssertJUnit.assertTrue(hang.getFirstSpellAbility().canTarget(two));
        AssertJUnit.assertFalse("one creature type", hang.getFirstSpellAbility().canTarget(one));
        cast(hang, two);
        AssertJUnit.assertTrue(in(two, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        lands("Swamp", 1, me);
        final Card plotted = hand("Hang", me);
        cast(me, alternative(plotted, SpellAbility::isPlotting), null);
        AssertJUnit.assertTrue("plotted for B", in(plotted, ZoneType.Exile) && current(plotted).isPlotted());
        AssertJUnit.assertEquals(1, tapped(me));
        final Card target = creature("Arbor Elf", opp);
        playUntil(me, PhaseType.MAIN1);
        me.getCardsIn(ZoneType.Battlefield).forEach(c -> c.setTapped(true));
        cast(me, alternative(me, plotted, SpellAbility::isSpell), targeting(target));
        AssertJUnit.assertTrue("cast without paying its mana cost", in(target, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(plotted, ZoneType.Graveyard));
    }

    @Test
    public void chorusSummoner() {
        newGame();
        lands("Forest", 2, me);
        lands("Plains", 2, me);
        choices(me).modes.add("Rhino");
        cast(hand("Chorus Summoner", me));
        AssertJUnit.assertEquals(4, tapped(me));
        List<Card> t = tokens(me);
        AssertJUnit.assertEquals(1, t.size());
        AssertJUnit.assertEquals(404, pt(t.get(0)));
        AssertJUnit.assertTrue(t.get(0).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue(t.get(0).isGreen());

        newGame();
        lands("Forest", 2, me);
        lands("Plains", 2, me);
        choices(me).modes.add("Elf Knight");
        cast(hand("Chorus Summoner", me));
        t = tokens(me);
        AssertJUnit.assertEquals(2, t.size());
        for (final Card c : t) {
            AssertJUnit.assertEquals(202, pt(c));
            AssertJUnit.assertTrue(c.hasKeyword(Keyword.VIGILANCE));
            AssertJUnit.assertTrue(c.isWhite() && !c.isGreen());
            AssertJUnit.assertTrue(c.getType().hasSubtype("Knight") && c.getType().hasSubtype("Elf"));
        }
    }

    @Test
    public void crumbleAway() {
        newGame();
        lands("Forest", 4, me);
        final Card a = enter("Reapers Talisman", opp);
        final Card b = enter("Ornithopter", opp);
        final Card c = enter("Justicars Sentence", opp);
        final Card spell = hand("Crumble Away", me);
        cast(spell, a, b, c);
        AssertJUnit.assertTrue(in(a, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(b, ZoneType.Graveyard));
        AssertJUnit.assertTrue("up to two", in(c, ZoneType.Battlefield));
        AssertJUnit.assertTrue("no buyback: graveyard", in(spell, ZoneType.Graveyard));

        newGame();
        lands("Forest", 4, me);
        final Card d = enter("Justicars Sentence", opp);
        final Card e = enter("Reapers Talisman", opp);
        final Card kept = hand("Crumble Away", me);
        hand("Arbor Elf", me);
        hand("Carrion Feeder", me);
        cast(me, withOptionalCosts(kept), targeting(d, e));
        AssertJUnit.assertTrue(in(d, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(e, ZoneType.Graveyard));
        AssertJUnit.assertTrue("buyback: back in hand", in(kept, ZoneType.Hand));
        AssertJUnit.assertEquals("two cards discarded", 2, count(me, ZoneType.Graveyard));
    }

    @Test
    public void emmaraAdvocateForPeace() {
        newGame();
        final Card a = creature("Woolly Thoctar", me);
        final Card b = creature("Woolly Thoctar", me);
        playUntil(me, PhaseType.MAIN2); // the AI convokes only after combat
        final Card em = hand("Emmara Advocate for Peace", me);
        cast(em);
        AssertJUnit.assertTrue("convoke", in(em, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(a).isTapped() && current(b).isTapped());
        AssertJUnit.assertEquals("no land used", 0, tapped(me));
        AssertJUnit.assertTrue(current(em).hasKeyword("Ward:2"));

        // Ward 2
        newGame();
        final Card em2 = creature("Emmara Advocate for Peace", me);
        lands("Mountain", 1, opp);
        choices(opp).payUnless = false;
        final SpellAbility st = oppCasts("Searing Touch", current(em2));
        resolve();
        AssertJUnit.assertTrue("countered by ward", countered(st));
        AssertJUnit.assertEquals(0, current(em2).getDamage());

        // Prevent noncombat damage to other creatures I control, not to her and not combat damage
        newGame();
        final Card em3 = creature("Emmara Advocate for Peace", me);
        final Card other = creature("Woolly Thoctar", me);
        final Card src = creature("Woolly Thoctar", opp);
        damage(src, current(other), 3, false);
        AssertJUnit.assertEquals("prevented", 0, current(other).getDamage());
        damage(src, current(other), 3, true);
        AssertJUnit.assertEquals("combat damage is not", 3, current(other).getDamage());
        damage(src, current(em3), 2, false);
        AssertJUnit.assertTrue("not prevented for her", in(em3, ZoneType.Graveyard));
    }

    @Test
    public void springCharm() {
        newGame();
        lands("Forest", 2, me);
        library(me, "Forest");
        choices(me).modes.add("Search your library");
        final int oppHand = count(opp, ZoneType.Hand);
        cast(hand("Spring Charm", me), opp);
        AssertJUnit.assertEquals(3, me.getLandsInPlay().size());
        AssertJUnit.assertEquals("the new Forest is tapped", 3, tapped(me));
        AssertJUnit.assertEquals(oppHand + 1, count(opp, ZoneType.Hand));

        newGame();
        lands("Forest", 2, me);
        choices(me).modes.add("Gain life");
        cast(hand("Spring Charm", me));
        AssertJUnit.assertEquals("2 plus two lands", 24, me.getLife());

        newGame();
        lands("Forest", 2, me);
        library(me, "Arbor Elf", "Swamp", "Swamp", "Swamp"); // the fourth card from the top
        choices(me).modes.add("Look at the top X");
        cast(hand("Spring Charm", me));
        AssertJUnit.assertEquals("twice the lands: four cards", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));

        newGame();
        lands("Forest", 2, me);
        library(me, "Arbor Elf", "Swamp", "Swamp", "Swamp", "Swamp"); // the fifth: out of reach
        choices(me).modes.add("Look at the top X");
        cast(hand("Spring Charm", me));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Arbor Elf"));
    }

    @Test
    public void aesqusBenthicOracle() {
        newGame();
        final Card merfolk = addToken("u_1_1_merfolk", me);
        final Scries s = new Scries();
        game.subscribeToEvents(s);
        final Card a = enter("Aesqus Benthic Oracle", me);
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertEquals("two Merfolk: scry 2", 2, s.total);
        a.setSickness(false);

        // Each creature that deals combat damage to a player draws a card
        final Card w = creature("Woolly Thoctar", me);
        final int hand = count(me, ZoneType.Hand);
        attack(me, Map.of(), a, w);
        AssertJUnit.assertEquals("two creatures dealt damage", hand + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(12, opp.getLife());
    }

    @Test
    public void laviniaAzoriusParagon() {
        newGame();
        final Card lav = creature("Lavinia Azorius Paragon", me);
        final Card target = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(target);
        attack(me, Map.of(), lav);
        AssertJUnit.assertTrue("detained", current(target).isDetained());
        AssertJUnit.assertEquals(18, opp.getLife());

        newGame();
        lands("Mountain", 2, opp);
        final Card lav2 = creature("Lavinia Azorius Paragon", me);
        choices(opp).payUnless = true;
        final SpellAbility st = oppCasts("Searing Touch", me);
        cast(me, ability(current(lav2), "Counter"), targeting(st));
        AssertJUnit.assertTrue("sacrificed", in(lav2, ZoneType.Graveyard));
        AssertJUnit.assertFalse("paid 1", countered(st));

        newGame();
        lands("Mountain", 1, opp);
        final Card lav3 = creature("Lavinia Azorius Paragon", me);
        choices(opp).payUnless = false;
        final SpellAbility st3 = oppCasts("Searing Touch", me);
        cast(me, ability(current(lav3), "Counter"), targeting(st3));
        AssertJUnit.assertTrue("not paid: countered", countered(st3));
        AssertJUnit.assertEquals(20, me.getLife());

        // Not a creature spell
        newGame();
        lands("Forest", 1, opp);
        final Card lav4 = creature("Lavinia Azorius Paragon", me);
        final SpellAbility creatureSpell = oppCasts("Arbor Elf");
        AssertJUnit.assertFalse(ability(current(lav4), "Counter").canTargetSpellAbility(creatureSpell));
    }

    @Test
    public void deathOfAChampion() {
        newGame();
        lands("Swamp", 2, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card small = creature("Arbor Elf", opp);
        final Card two = creature("Emmara Advocate for Peace", opp); // power 2
        cast(hand("Death of a Champion", me), opp);
        AssertJUnit.assertTrue("power 3 or greater", in(big, ZoneType.Graveyard));
        AssertJUnit.assertTrue("a small one stays", in(small, ZoneType.Battlefield));
        AssertJUnit.assertTrue("power 2 stays", in(two, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        lands("Swamp", 2, me);
        final Card only = creature("Arbor Elf", opp);
        final Card only2 = creature("Emmara Advocate for Peace", opp);
        cast(hand("Death of a Champion", me), opp);
        AssertJUnit.assertTrue("nothing to sacrifice", in(only, ZoneType.Battlefield) && in(only2, ZoneType.Battlefield));
    }

    @Test
    public void selfAssembler() {
        newGame();
        lands("Swamp", 1, me);
        library(me, "Self-Assembler");
        choices(me).confirm = true;
        final Card a = creature("Self-Assembler", me);
        AssertJUnit.assertEquals("searched for an Assembly-Worker", 1, countNamed(me, ZoneType.Hand, "Self-Assembler"));
        final Card b = creature("Self-Assembler", me);
        final Card other = creature("Woolly Thoctar", me);
        final SpellAbility sa = ability(current(a), "gets +1/+1");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not an Assembly-Worker", sa.canTarget(other));
        AssertJUnit.assertFalse("not itself", sa.canTarget(a));
        AssertJUnit.assertTrue(sa.canTarget(b));
        activate(a, "gets +1/+1", b);
        AssertJUnit.assertEquals(505, pt(current(b)));
        AssertJUnit.assertEquals(404, pt(current(a)));
        AssertJUnit.assertTrue(current(a).isTapped());
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        library(me, "Self-Assembler");
        choices(me).confirm = false;
        creature("Self-Assembler", me);
        AssertJUnit.assertEquals("you may", 0, countNamed(me, ZoneType.Hand, "Self-Assembler"));
    }

    @Test
    public void disconcert() {
        // Kicked once: pay 4 or it is countered
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 5, opp);
        choices(opp).payUnless = true;
        SpellAbility touch = oppCasts("Searing Touch", me);
        hand("Arbor Elf", me);
        Card d = hand("Disconcert", me);
        cast(me, withOptionalCosts(d), targeting(touch));
        AssertJUnit.assertEquals("one discard for the kick", 1, count(me, ZoneType.Graveyard) - 1);
        AssertJUnit.assertEquals("paid 4", 5, tapped(opp));
        AssertJUnit.assertFalse(countered(touch));

        newGame();
        lands("Island", 1, me);
        lands("Mountain", 4, opp); // one for the spell, three left: not enough
        choices(opp).payUnless = true;
        touch = oppCasts("Searing Touch", me);
        hand("Arbor Elf", me);
        d = hand("Disconcert", me);
        cast(me, withOptionalCosts(d), targeting(touch));
        AssertJUnit.assertTrue("can't pay 4", countered(touch));

        newGame();
        lands("Island", 1, me);
        lands("Mountain", 5, opp);
        choices(opp).payUnless = false;
        touch = oppCasts("Searing Touch", me);
        d = hand("Disconcert", me);
        cast(d, touch);
        AssertJUnit.assertEquals("not kicked: nothing to pay", 0, count(me, ZoneType.Graveyard) - 1);
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void loveLost() {
        newGame();
        lands("Swamp", 3, me);
        hand("Justicars Sentence", opp);
        library(opp, "Justicars Sentence");
        grave("Justicars Sentence", opp);
        hand("Perish Song", opp);
        choices(me).cardName = "Justicars Sentence";
        cast(hand("Love Lost", me), opp);
        AssertJUnit.assertEquals("all three exiled", 3, countNamed(opp, ZoneType.Exile, "Justicars Sentence"));
        AssertJUnit.assertEquals("other cards stay", 1, countNamed(opp, ZoneType.Hand, "Perish Song"));
        AssertJUnit.assertEquals(0, countNamed(opp, ZoneType.Library, "Justicars Sentence"));
        AssertJUnit.assertEquals(3, tapped(me));
    }

    @Test
    public void nyxbornSlayer() {
        newGame();
        lands("Swamp", 2, me);
        final Card myElf = creature("Arbor Elf", me);
        final Card theirElf = creature("Arbor Elf", opp);
        final Card theirOther = creature("Woolly Thoctar", opp);
        choices(me).prefer = c -> c == myElf;
        choices(opp).prefer = c -> c == theirElf;
        final Card s = hand("Nyxborn Slayer", me);
        cast(s);
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.MENACE));
        final Card attacker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("can't block", CombatUtil.canBlock(current(attacker), current(s)));
        final Card other = creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue("others can", CombatUtil.canBlock(current(attacker), current(other)));
        other.setSickness(false);
        kill(other);
        AssertJUnit.assertTrue("entering: each player sacrifices", in(myElf, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(theirElf, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(theirOther, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(s, ZoneType.Battlefield));

        // Another enchantment of mine: again; theirs: no
        choices(opp).prefer = c -> c == theirOther;
        enter("Perish Song", opp);
        AssertJUnit.assertTrue("their enchantment doesn't count", in(theirOther, ZoneType.Battlefield));
        choices(me).prefer = c -> c == s;
        enter("Perish Song", me);
        AssertJUnit.assertTrue("another enchantment of mine", in(theirOther, ZoneType.Graveyard));
        AssertJUnit.assertTrue("I sacrificed too", in(s, ZoneType.Graveyard));
    }

    @Test
    public void pickpocket() {
        newGame();
        lands("Swamp", 2, me);
        final Card elf = hand("Arbor Elf", opp);
        hand("Swamp", opp);
        choices(me).prefer = c -> c == elf;
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Pickpocket", me), opp);
        AssertJUnit.assertTrue("discarded the nonland card", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("no draw", hand, count(me, ZoneType.Hand));

        // Nothing to discard (mana value 4 or more, or a land): draw
        newGame();
        lands("Swamp", 2, me);
        final Card big = hand("Pelios Managorger", opp); // mana value 4
        final Card land = hand("Swamp", opp);
        final int hand2 = count(me, ZoneType.Hand);
        cast(hand("Pickpocket", me), opp);
        AssertJUnit.assertTrue(in(big, ZoneType.Hand) && in(land, ZoneType.Hand));
        AssertJUnit.assertEquals("drew a card", hand2 + 1, count(me, ZoneType.Hand));

        // Declined
        newGame();
        lands("Swamp", 2, me);
        final Card elf2 = hand("Arbor Elf", opp);
        choices(me).prefer = c -> false;
        final int hand3 = count(me, ZoneType.Hand);
        cast(hand("Pickpocket", me), opp);
        AssertJUnit.assertTrue(in(elf2, ZoneType.Hand));
        AssertJUnit.assertEquals(hand3 + 1, count(me, ZoneType.Hand));
    }

    @Test
    public void bileCharm() {
        newGame();
        lands("Swamp", 1, me);
        final Card mine = addToken("w_0_1_goat", me);
        final Card theirs = addToken("w_0_1_goat", opp);
        final Card card = creature("Arbor Elf", opp);
        choices(me).modes.add("Destroy all tokens");
        cast(hand("Bile Charm", me));
        AssertJUnit.assertTrue(in(theirs, ZoneType.Graveyard) || !theirs.isInZone(ZoneType.Battlefield));
        AssertJUnit.assertTrue("mine stay", in(mine, ZoneType.Battlefield));
        AssertJUnit.assertTrue("cards stay", in(card, ZoneType.Battlefield));

        newGame();
        lands("Swamp", 1, me);
        lands("Mountain", 2, opp);
        final Card victim = creature("Woolly Thoctar", opp);
        oppCasts("Searing Touch", victim);
        resolve();
        oppCasts("Searing Touch", victim);
        resolve();
        choices(me).modes.add("loses 1 life");
        cast(hand("Bile Charm", me), opp);
        AssertJUnit.assertEquals("two spells cast", 18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());

        newGame();
        lands("Swamp", 1, me);
        final Card ench = enter("Justicars Sentence", opp);
        choices(me).modes.add("Destroy target enchantment");
        cast(hand("Bile Charm", me), ench);
        AssertJUnit.assertTrue(in(ench, ZoneType.Graveyard));
        AssertJUnit.assertEquals("its controller gets the Treasure", 1, treasures(opp));
        AssertJUnit.assertEquals(0, treasures(me));
    }

    @Test
    public void endDispute() {
        newGame();
        lands("Island", 2, me);
        lands("Island", 1, opp);
        final SpellAbility flash = oppCasts("Soul Dowsing");
        cast(hand("End Dispute", me), flash);
        AssertJUnit.assertTrue("countered", countered(flash));
        AssertJUnit.assertEquals(2, tapped(me));

        // Only flash spells
        newGame();
        lands("Island", 2, me);
        lands("Forest", 1, opp);
        final SpellAbility plain = oppCasts("Arbor Elf");
        AssertJUnit.assertFalse(canTargetSpell(hand("End Dispute", me), me, plain));

        // Free with three or more other spells this turn, not with two
        newGame();
        lands("Island", 2, opp);
        oppCasts("Soul Dowsing");
        resolve();
        final SpellAbility two = oppCasts("Soul Dowsing");
        final Card dispute = hand("End Dispute", me);
        AssertJUnit.assertTrue("two other spells: no free cast", freeCasts(dispute).isEmpty());

        newGame();
        lands("Island", 3, opp);
        oppCasts("Soul Dowsing");
        resolve();
        oppCasts("Soul Dowsing");
        resolve();
        final SpellAbility three = oppCasts("Soul Dowsing");
        final Card dispute2 = hand("End Dispute", me);
        final List<SpellAbility> free = freeCasts(dispute2);
        AssertJUnit.assertEquals("three other spells: free", 1, free.size());
        cast(me, free.get(0), targeting(three));
        AssertJUnit.assertTrue("countered without mana", countered(three));
        AssertJUnit.assertEquals(0, tapped(me));
    }

    /** The versions of the spell cast for an alternative cost (End Dispute's free cast), if any applies now. */
    private List<SpellAbility> freeCasts(final Card c) {
        final SpellAbility sa = c.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        return forge.game.GameActionUtil.getAlternativeCosts(sa, me, true);
    }

    @Test
    public void scrapeBy() {
        newGame();
        lands("Forest", 1, me);
        final Card c = creature("Arbor Elf", me);
        cast(hand("Scrape By", me), c);
        final List<Card> clues = tokens(me);
        AssertJUnit.assertEquals(1, clues.size());
        AssertJUnit.assertTrue("Clue enchantment", clues.get(0).getType().hasSubtype("Clue")
                && clues.get(0).getType().isEnchantment());
        kill(c);
        AssertJUnit.assertTrue("regenerated", in(c, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(c).isTapped());
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void speakerZeganaUtopian() {
        newGame();
        lands("Forest", 3, me);
        final Card z = creature("Speaker Zegana Utopian", me);
        AssertJUnit.assertTrue(current(z).hasKeyword(Keyword.TRAMPLE));
        final Card elf = creature("Arbor Elf", me);
        choices(me).modes.add("+1/+1 counter");
        choices(me).targets = List.of(elf);
        cast(hand("Legacy", me));
        AssertJUnit.assertEquals("one plus one counters", 2, p1p1(current(elf)));

        // A creature with the same name isn't affected
        final Card z2 = creature("Speaker Zegana Utopian", me);
        lands("Forest", 3, me);
        choices(me).targets = List.of(z2);
        cast(hand("Legacy", me));
        AssertJUnit.assertEquals("same name: just one", 1, p1p1(current(z2)));

        // Remove a counter from another creature: put one on her
        untapAll(me);
        final int before = p1p1(current(z));
        activate(z, "Put a +1/+1 counter");
        AssertJUnit.assertEquals(before + 1, p1p1(current(z)));
        AssertJUnit.assertEquals("one counter was removed from another creature", 2, p1p1(current(elf)) + p1p1(current(z2)));
    }

    @Test
    public void starvingVorapede() {
        newGame();
        final Card v = creature("Starving Vorapede", me);
        kill(v);
        AssertJUnit.assertTrue("undying", in(v, ZoneType.Battlefield));
        AssertJUnit.assertEquals(603, pt(current(v)));
        AssertJUnit.assertEquals(1, p1p1(current(v)));

        newGame();
        lands("Forest", 3, me);
        final Card m = hand("Starving Vorapede", me);
        choices(me).confirm = true;
        discard(me, m);
        AssertJUnit.assertTrue("cast for its madness cost", in(m, ZoneType.Battlefield));
        AssertJUnit.assertEquals(3, tapped(me));
    }

    @Test
    public void conclaveGuardianGrove() {
        newGame();
        final Card g = enter("Conclave Guardian Grove", me);
        AssertJUnit.assertTrue("enters tapped", current(g).isTapped());
        untapAll(me);
        lands("Island", 1, me);
        mana(g, "Add");
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("one G", 1, me.getManaPool().getAmountOfColor(forge.card.MagicColor.GREEN));
        AssertJUnit.assertEquals("one W", 1, me.getManaPool().getAmountOfColor(forge.card.MagicColor.WHITE));
        AssertJUnit.assertEquals("paid the 1, and the Grove tapped", 2, tapped(me));

        newGame();
        final Card g2 = enter("Conclave Guardian Grove", me);
        untapAll(me);
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        creature("Arbor Elf", me);
        creature("Arbor Elf", me);
        activate(g2, "Create a green and white");
        AssertJUnit.assertTrue("sacrificed", in(g2, ZoneType.Graveyard));
        final List<Card> t = tokens(me);
        AssertJUnit.assertEquals(1, t.size());
        AssertJUnit.assertEquals("as many as the creatures I control", 303, pt(t.get(0)));
        AssertJUnit.assertTrue(t.get(0).isGreen() && t.get(0).isWhite());
        creature("Arbor Elf", opp);
        AssertJUnit.assertEquals("only mine count", 303, pt(current(t.get(0))));
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals(404, pt(current(t.get(0))));
    }

    @Test
    public void fallingStars() {
        newGame();
        lands("Plains", 6, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        choices(me).payUnless = true;
        final Card fs = enter("Falling Stars", me);
        AssertJUnit.assertTrue("enters tapped", current(fs).isTapped());
        AssertJUnit.assertTrue("exile all creatures: mine", in(mine, ZoneType.Exile));
        AssertJUnit.assertTrue("exile all creatures: theirs", in(theirs, ZoneType.Exile));
        AssertJUnit.assertEquals(6, tapped(me) - 1);

        newGame();
        lands("Plains", 6, me);
        final Card mine2 = creature("Woolly Thoctar", me);
        choices(me).payUnless = false;
        enter("Falling Stars", me);
        AssertJUnit.assertTrue("not paid", in(mine2, ZoneType.Battlefield));

        newGame();
        final Card fs2 = enter("Falling Stars", me);
        untapAll(me);
        mana(fs2, "Add W");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(forge.card.MagicColor.WHITE));
    }

    @Test
    public void hexmuddleChangeling() {
        newGame();
        final Card h = creature("Hexmuddle Changeling", me);
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.CHANGELING));
        AssertJUnit.assertTrue(current(h).getType().hasCreatureType("Elf"));
        AssertJUnit.assertTrue(current(h).getType().hasCreatureType("Merfolk"));

        newGame();
        lands("Island", 1, opp);
        final Card h2 = creature("Hexmuddle Changeling", me);
        choices(opp).payUnless = false;
        final SpellAbility s = oppCasts("Soul Dowsing");
        cast(me, ability(current(h2), "Counter"), targeting(s));
        AssertJUnit.assertTrue("sacrificed", in(h2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("countered", countered(s));

        // Pays its power (1)
        newGame();
        lands("Island", 2, opp);
        final Card h3 = creature("Hexmuddle Changeling", me);
        choices(opp).payUnless = true;
        final SpellAbility s2 = oppCasts("Soul Dowsing");
        cast(me, ability(current(h3), "Counter"), targeting(s2));
        AssertJUnit.assertFalse("paid 1", countered(s2));
        AssertJUnit.assertEquals(2, tapped(opp));

        // Not a creature spell
        newGame();
        lands("Forest", 1, opp);
        final Card h4 = creature("Hexmuddle Changeling", me);
        final SpellAbility c = oppCasts("Arbor Elf");
        AssertJUnit.assertFalse(ability(current(h4), "Counter").canTargetSpellAbility(c));
    }

    @Test
    public void slipwhorl() {
        newGame();
        lands("Island", 4, me);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).targets = List.of(elf);
        final Card s = hand("Slipwhorl", me);
        cast(s);
        AssertJUnit.assertTrue(in(s, ZoneType.Battlefield));
        AssertJUnit.assertTrue("returned to its owner's hand", in(elf, ZoneType.Hand));
        s.setSickness(false);
        final Card blocker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("can't be blocked", CombatUtil.canBlock(current(s), current(blocker)));
        final Card other = creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue("others can be", CombatUtil.canBlock(current(other), current(blocker)));

        newGame();
        lands("Island", 2, me);
        final Card elf2 = creature("Arbor Elf", opp);
        choices(me).targets = List.of(elf2);
        final Card e = hand("Slipwhorl", me);
        cast(me, alternative(e, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue("evoked: sacrificed", in(e, ZoneType.Graveyard));
        AssertJUnit.assertTrue("but the trigger resolved", in(elf2, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void sootwingPhoenix() {
        newGame();
        lands("Mountain", 3, me);
        final Card p = hand("Sootwing Phoenix", me);
        cast(p);
        AssertJUnit.assertTrue(current(p).hasKeyword(Keyword.FLYING) && current(p).hasKeyword(Keyword.HASTE));
        final List<Card> blights = tokens(opp);
        AssertJUnit.assertEquals("each opponent creates a Blight token", 1, blights.size());
        AssertJUnit.assertTrue(blights.get(0).getType().hasSubtype("Blight"));
        AssertJUnit.assertEquals("not me", 0, tokens(me).size());

        // Cast from the graveyard while an opponent has a Blight token
        kill(p);
        resolve();
        AssertJUnit.assertTrue(in(p, ZoneType.Graveyard));
        untapAll(me);
        cast(me, alternative(me, p, SpellAbility::isSpell), null);
        AssertJUnit.assertTrue("cast from the graveyard", in(p, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tokens(opp).size());

        newGame();
        lands("Mountain", 3, me);
        final Card g = grave("Sootwing Phoenix", me);
        resolve();
        AssertJUnit.assertTrue("no Blight token: can't",
                current(g).getAllPossibleAbilities(me, true).stream().noneMatch(SpellAbility::isSpell));
        addToken("tbld_e_blight", me);
        resolve();
        AssertJUnit.assertTrue("my own Blight token doesn't count",
                current(g).getAllPossibleAbilities(me, true).stream().noneMatch(SpellAbility::isSpell));
        addToken("tbld_e_blight", opp);
        resolve();
        AssertJUnit.assertTrue(current(g).getAllPossibleAbilities(me, true).stream().anyMatch(SpellAbility::isSpell));
    }

    @Test
    public void unwelcomeVisitation() {
        newGame();
        lands("Plains", 1, me);
        final Card t = creature("Woolly Thoctar", opp);
        final Card u = hand("Unwelcome Visitation", me);
        cast(u, t);
        AssertJUnit.assertTrue(in(t, ZoneType.Exile));
        final List<Card> spirits = tokens(opp);
        AssertJUnit.assertEquals("its controller gets the Spirit", 1, spirits.size());
        AssertJUnit.assertEquals(101, pt(spirits.get(0)));
        AssertJUnit.assertTrue(spirits.get(0).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertTrue(in(u, ZoneType.Graveyard));

        lands("Plains", 6, me);
        untapAll(me);
        final Card t2 = creature("Arbor Elf", me);
        cast(me, alternative(u, SpellAbility::isFlashback), targeting(t2));
        AssertJUnit.assertTrue(in(t2, ZoneType.Exile));
        AssertJUnit.assertEquals("my Spirit", 1, tokens(me).size());
        AssertJUnit.assertTrue("flashback exiles it", in(u, ZoneType.Exile));
        AssertJUnit.assertEquals("5W", 6, tapped(me));
    }

    @Test
    public void adaptiveBlessing() {
        newGame();
        lands("Forest", 2, me);
        lands("Plains", 1, me);
        final Card c = creature("Arbor Elf", me);
        final Card a = hand("Adaptive Blessing", me);
        cast(a, c);
        AssertJUnit.assertTrue("attached", current(a).isEnchanting());
        choices(me).counterType = "P1P1";
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("twice: two counters", 2, p1p1(current(c)));
        AssertJUnit.assertEquals(6, choices(me).offeredCounters.size());
        AssertJUnit.assertTrue(choices(me).offeredCounters.toString(), choices(me).offeredCounters.contains("P1P1"));

        newGame();
        lands("Forest", 2, me);
        lands("Plains", 1, me);
        final Card c2 = creature("Arbor Elf", me);
        cast(hand("Adaptive Blessing", me), c2);
        choices(me).counterType = "Vigilance";
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("two vigilance counters", 2, current(c2).getCounters(forge.game.card.CounterType.getType("Vigilance")));
        AssertJUnit.assertTrue(current(c2).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals(0, p1p1(current(c2)));
    }

    @Test
    public void adaptiveBlessingAiChoice() {
        newGame();
        final Card c = creature("Arbor Elf", me);
        final List<forge.game.card.CounterType> all = new ArrayList<>();
        for (final String n : new String[] { "Hexproof", "Lifelink", "Reach", "Trample", "Vigilance", "P1P1" }) {
            all.add(forge.game.card.CounterType.getType(n));
        }
        final java.util.function.Supplier<String> pick = () ->
                forge.ai.ability.CountersPutAi.chooseAdaptiveBlessingCounter(all, current(c), me).toString();
        me.setLife(20, null);
        AssertJUnit.assertEquals("20 life: no lifelink, hexproof first", "Hexproof", pick.get());
        current(c).addCounterInternal(forge.game.card.CounterType.getType("Hexproof"), 1, me, false, null, null);
        AssertJUnit.assertEquals("already hexproof: only +1/+1 is left", "P1P1", pick.get());
        me.setLife(10, null);
        AssertJUnit.assertEquals("10 life: lifelink first", "Lifelink", pick.get());
    }

    @Test
    public void arson() {
        newGame();
        lands("Mountain", 2, me);
        final Card plains = lands("Plains", 1, opp).get(0);
        final Card swamp = lands("Swamp", 1, opp).get(0);
        final Card arson = hand("Arson", me);
        AssertJUnit.assertTrue(arson.getFirstSpellAbility().canTarget(plains));
        AssertJUnit.assertFalse("only a Plains", arson.getFirstSpellAbility().canTarget(swamp));
        cast(arson, plains);
        AssertJUnit.assertTrue(in(plains, ZoneType.Graveyard));
        AssertJUnit.assertEquals("3 damage to its controller", 17, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void banishToTheShadows() {
        newGame();
        lands("Swamp", 4, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card small = creature("Arbor Elf", opp);
        final Card spell = hand("Banish to the Shadows", me);
        AssertJUnit.assertFalse("power 3 or less", spell.getFirstSpellAbility().canTarget(big));
        cast(spell, small);
        AssertJUnit.assertTrue(in(small, ZoneType.Exile));
        AssertJUnit.assertEquals("no other black spell: no life", 20, me.getLife());

        newGame();
        lands("Swamp", 4, me);
        final Card small2 = creature("Arbor Elf", opp);
        cast(hand("Pickpocket", me), opp);
        cast(hand("Banish to the Shadows", me), small2);
        AssertJUnit.assertEquals("another black spell: gain 3", 23, me.getLife());

        newGame();
        lands("Swamp", 4, me);
        lands("Forest", 1, me);
        final Card small3 = creature("Arbor Elf", opp);
        cast(hand("Arbor Elf", me));
        cast(hand("Banish to the Shadows", me), small3);
        AssertJUnit.assertEquals("a green spell doesn't count", 20, me.getLife());
    }

    @Test
    public void barkmarrowGhoul() {
        newGame();
        final int hand = count(me, ZoneType.Hand);
        final Card g = enter("Barkmarrow Ghoul", me);
        AssertJUnit.assertEquals("milled two", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew one", hand + 1, count(me, ZoneType.Hand));

        newGame();
        lands("Forest", 1, me);
        final Card gh = grave("Barkmarrow Ghoul", me);
        final Card t = creature("Arbor Elf", me);
        activate(gh, "Scavenge", t);
        AssertJUnit.assertEquals("a counter for its power", 1, p1p1(current(t)));
        AssertJUnit.assertTrue("exiled", in(gh, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void conspiracyCharm() {
        newGame();
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        final Card t = creature("Woolly Thoctar", opp);
        final Scries s = new Scries();
        game.subscribeToEvents(s);
        choices(me).modes.add("Return target permanent");
        cast(hand("Conspiracy Charm", me), t);
        AssertJUnit.assertTrue(in(t, ZoneType.Hand));
        AssertJUnit.assertEquals("scry 3", 3, s.total);
        AssertJUnit.assertEquals(3, tapped(me));

        newGame();
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        final Card keep = hand("Arbor Elf", opp);
        final Card take = hand("Woolly Thoctar", opp);
        choices(me).modes.add("reveals their hand");
        choices(me).prefer = c -> c == take;
        cast(hand("Conspiracy Charm", me), opp);
        AssertJUnit.assertTrue("a card of my choice", in(take, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(keep, ZoneType.Hand));

        newGame();
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        choices(me).modes.add("Add");
        cast(hand("Conspiracy Charm", me));
        AssertJUnit.assertEquals("UUBBRR", 6, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(2, me.getManaPool().getAmountOfColor(forge.card.MagicColor.BLUE));
        AssertJUnit.assertEquals(2, me.getManaPool().getAmountOfColor(forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals(2, me.getManaPool().getAmountOfColor(forge.card.MagicColor.RED));
    }

    @Test
    public void fieryFusillade() {
        newGame();
        lands("Mountain", 2, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card f = hand("Fiery Fusillade", me);
        cast(f);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertEquals(1, current(theirs).getDamage());
        AssertJUnit.assertEquals(0, current(mine).getDamage());
        AssertJUnit.assertTrue(in(f, ZoneType.Graveyard));

        lands("Mountain", 3, me);
        untapAll(me);
        cast(me, alternative(f, SpellAbility::isFlashback), null);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue("flashback exiles it", in(f, ZoneType.Exile));
        AssertJUnit.assertEquals("2R", 3, tapped(me));
    }

    @Test
    public void grimProgress() {
        newGame();
        lands("Swamp", 1, me);
        final Card back = grave("Woolly Thoctar", me);
        grave("Ornithopter", me);
        final Card spell = hand("Grim Progress", me);
        cast(spell, back);
        AssertJUnit.assertTrue("returned to hand", in(back, ZoneType.Hand));
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        final Card back2 = grave("Woolly Thoctar", me);
        cast(hand("Grim Progress", me), back2);
        AssertJUnit.assertTrue("paid 2 life", in(back2, ZoneType.Hand));
        AssertJUnit.assertEquals(18, me.getLife());

        newGame();
        lands("Swamp", 1, me);
        final Card spellCard = grave("Arson", me);
        final Card creatureCard = grave("Woolly Thoctar", me);
        final Card gp = hand("Grim Progress", me);
        gp.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertTrue(gp.getFirstSpellAbility().canTarget(creatureCard));
        AssertJUnit.assertFalse("creature cards only", gp.getFirstSpellAbility().canTarget(spellCard));
    }

    @Test
    public void houndOfUlamog() {
        newGame();
        lands("Swamp", 9, me);
        lands("Swamp", 2, opp);
        hand("Arbor Elf", opp);
        hand("Ornithopter", opp);
        creature("Arbor Elf", opp);
        final int before = opp.getCardsIn(ZoneType.Battlefield).size() + count(opp, ZoneType.Hand);
        final Card h = hand("Hound of Ulamog", me);
        choices(me).targets = List.of(opp);
        cast(h);
        AssertJUnit.assertEquals("three exiled", 3, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(before - 3, opp.getCardsIn(ZoneType.Battlefield).size() + count(opp, ZoneType.Hand));
        AssertJUnit.assertTrue(in(h, ZoneType.Battlefield));
        h.setSickness(false);

        // Can't be blocked except by three or more creatures
        final Card b1 = creature("Ornithopter", opp);
        final Card b2 = creature("Ornithopter", opp);
        final Card b3 = creature("Ornithopter", opp);
        final Combat two = new Combat(me);
        two.addAttacker(current(h), opp);
        two.addBlocker(current(h), current(b1));
        two.addBlocker(current(h), current(b2));
        AssertJUnit.assertNotNull("two blockers", CombatUtil.validateBlocks(two, opp));
        final Combat three = new Combat(me);
        three.addAttacker(current(h), opp);
        three.addBlocker(current(h), current(b1));
        three.addBlocker(current(h), current(b2));
        three.addBlocker(current(h), current(b3));
        AssertJUnit.assertNull("three blockers", CombatUtil.validateBlocks(three, opp));
    }

    @Test
    public void smokescreen() {
        newGame();
        lands("Mountain", 1, me);
        final Card t = creature("Woolly Thoctar", opp);
        final Card mine = creature("Woolly Thoctar", me);
        final Card s = hand("Smokescreen", me);
        AssertJUnit.assertFalse("an opponent's creature", s.getFirstSpellAbility().canTarget(mine));
        cast(s, t);
        AssertJUnit.assertFalse("can't block", canBlock(t));
        AssertJUnit.assertEquals("3 damage to its controller", 17, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("only this turn", canBlock(t));
    }

    @Test
    public void antimagicFlux() {
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Island", 1, opp);
        final SpellAbility target = oppCasts("Soul Dowsing");
        final Card flux = hand("Antimagic Flux", me);
        cast(flux, target);
        AssertJUnit.assertTrue("countered", countered(target));
        AssertJUnit.assertEquals(2, tapped(me));

        // Only enchantment or sorcery spells
        newGame();
        lands("Forest", 1, opp);
        final SpellAbility creature = oppCasts("Arbor Elf");
        AssertJUnit.assertFalse(canTargetSpell(hand("Antimagic Flux", me), me, creature));

        // It can't be countered
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Island", 3, opp);
        final SpellAbility victim = oppCasts("Soul Dowsing");
        final Card flux2 = hand("Antimagic Flux", me);
        final SpellAbility fluxSa = put(me, flux2.getFirstSpellAbility(), targeting(victim));
        final SpellAbility muddle = oppCasts("Muddle the Mixture", fluxSa);
        resolve();
        AssertJUnit.assertTrue("Muddle did not counter it", countered(victim));
        AssertJUnit.assertTrue("Muddle did nothing to it, it resolved", in(flux2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, countNamed(opp, ZoneType.Graveyard, "Soul Dowsing") + countNamed(opp, ZoneType.Graveyard, "Muddle the Mixture"));
    }

    @Test
    public void balgaSenManeater() {
        newGame();
        final Card b = creature("Balga Sen Maneater", me);
        damage(creature("Woolly Thoctar", opp), current(b), 2, false);
        resolve();
        AssertJUnit.assertEquals("two counters", 2, p1p1(current(b)));
        AssertJUnit.assertEquals(305, pt(current(b)));

        newGame();
        final Card b2 = creature("Balga Sen Maneater", me);
        final Card x1 = creature("Ornithopter", opp);
        final Card x2 = creature("Ornithopter", opp);
        final Combat c2 = new Combat(me);
        c2.addAttacker(current(b2), opp);
        c2.addBlocker(current(b2), current(x1));
        c2.addBlocker(current(b2), current(x2));
        AssertJUnit.assertNotNull("not by more than one creature", CombatUtil.validateBlocks(c2, opp));
        final Combat c1 = new Combat(me);
        c1.addAttacker(current(b2), opp);
        c1.addBlocker(current(b2), current(x1));
        AssertJUnit.assertNull(CombatUtil.validateBlocks(c1, opp));
    }

    @Test
    public void cannibalsSupper() {
        newGame();
        lands("Swamp", 2, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card small = creature("Arbor Elf", opp);
        final Card s = hand("Cannibals Supper", me);
        cast(s, opp);
        AssertJUnit.assertEquals("one creature sacrificed", 1, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count()
                - tokens(opp).stream().filter(Card::isCreature).count());
        AssertJUnit.assertEquals("each player creates a Food: mine", 1, foods(me));
        AssertJUnit.assertEquals("each player creates a Food: theirs", 1, foods(opp));

        newGame();
        lands("Swamp", 2, me);
        cast(hand("Cannibals Supper", me), opp);
        AssertJUnit.assertEquals("nothing sacrificed: no Food", 0, foods(me) + foods(opp));

        newGame();
        lands("Swamp", 7, me);
        creature("Arbor Elf", opp);
        final Card fb = grave("Cannibals Supper", me);
        cast(me, alternative(fb, SpellAbility::isFlashback), targeting(opp));
        AssertJUnit.assertTrue("exiled", in(fb, ZoneType.Exile));
        AssertJUnit.assertEquals(7, tapped(me));
        AssertJUnit.assertEquals(1, foods(me));
    }

    @Test
    public void ignobleEnd() {
        newGame();
        lands("Swamp", 2, me);
        final Card angel = creature("Resolute Archangel", opp);
        final Card demon = creature("Shrieking Chain Fiend", opp);
        final Card cleric = creature("Emmara Advocate for Peace", opp);
        final Card knight = creature("Lavinia Azorius Paragon", opp);
        final Card ok = creature("Woolly Thoctar", opp);
        final Card end = hand("Ignoble End", me);
        final SpellAbility sa = end.getFirstSpellAbility();
        AssertJUnit.assertFalse("Angel", sa.canTarget(angel));
        AssertJUnit.assertFalse("Demon", sa.canTarget(demon));
        AssertJUnit.assertFalse("Cleric", sa.canTarget(cleric));
        AssertJUnit.assertFalse("Knight", sa.canTarget(knight));
        AssertJUnit.assertTrue(sa.canTarget(ok));
        cast(end, ok);
        AssertJUnit.assertTrue(in(ok, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void leapThroughTime() {
        newGame();
        lands("Island", 3, me);
        final Card e1 = creature("Arbor Elf", me);
        final Card e2 = creature("Carrion Feeder", me);
        final Card e3 = creature("Ornithopter", me);
        final Card theirs = creature("Arbor Elf", opp);
        choices(me).prefer = c -> c == e1 || c == e2;
        final int turn = game.getPhaseHandler().getTurn();
        final Card leap = hand("Leap Through Time", me);
        leap.getFirstSpellAbility().setXManaCostPaid(2);
        cast(leap);
        AssertJUnit.assertTrue(in(e1, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(e2, ZoneType.Battlefield));
        AssertJUnit.assertTrue("all but two sacrificed", in(e3, ZoneType.Graveyard));
        AssertJUnit.assertEquals("only X permanents left", 2, me.getCardsIn(ZoneType.Battlefield).size());
        AssertJUnit.assertTrue("the opponent's permanents are not sacrificed", in(theirs, ZoneType.Battlefield));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my extra turn comes next", turn + 1, game.getPhaseHandler().getTurn());

        // X = 0: everything goes
        newGame();
        lands("Island", 1, me);
        final Card e4 = creature("Arbor Elf", me);
        cast(hand("Leap Through Time", me));
        AssertJUnit.assertEquals(0, me.getCardsIn(ZoneType.Battlefield).size());

        // Delve
        newGame();
        lands("Island", 1, me);
        for (int i = 0; i < 4; i++) {
            grave("Woolly Thoctar", me);
        }
        final Card d = hand("Leap Through Time", me);
        d.getFirstSpellAbility().setXManaCostPaid(3);
        cast(d);
        AssertJUnit.assertTrue("delve paid X", in(d, ZoneType.Graveyard));
    }

    @Test
    public void legacy() {
        newGame();
        lands("Forest", 3, me);
        grave("Woolly Thoctar", me);
        grave("Ornithopter", me);
        choices(me).modes.add("shuffles their graveyard");
        choices(me).targets = List.of(me);
        final int lib = count(me, ZoneType.Library);
        final Card l = hand("Legacy", me);
        cast(l);
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(lib + 2, count(me, ZoneType.Library));
        AssertJUnit.assertTrue(current(l).isEnchantment() && current(l).isCreature());
        AssertJUnit.assertEquals(203, pt(current(l)));

        newGame();
        lands("Forest", 3, me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).modes.add("+1/+1 counter");
        choices(me).targets = List.of(elf);
        cast(hand("Legacy", me));
        AssertJUnit.assertEquals(1, p1p1(current(elf)));
        AssertJUnit.assertEquals(1, current(elf).getCounters(forge.game.card.CounterType.getType("Vigilance")));
        AssertJUnit.assertEquals(1, current(elf).getCounters(forge.game.card.CounterType.getType("Reach")));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.VIGILANCE) && current(elf).hasKeyword(Keyword.REACH));

        // Evoke: G, exile a nonland card from your hand
        newGame();
        lands("Forest", 1, me);
        final Card exiled = hand("Woolly Thoctar", me);
        final Card landCard = hand("Swamp", me);
        final Card target = creature("Arbor Elf", me);
        choices(me).modes.add("+1/+1 counter");
        choices(me).targets = List.of(target);
        final Card ev = hand("Legacy", me);
        cast(me, alternative(ev, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue("exiled a nonland card", in(exiled, ZoneType.Exile));
        AssertJUnit.assertTrue("not the land", in(landCard, ZoneType.Hand));
        AssertJUnit.assertTrue("evoked: sacrificed", in(ev, ZoneType.Graveyard));
        AssertJUnit.assertEquals("its ETB trigger resolved", 1, p1p1(current(target)));
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void lonelyAtoll() {
        newGame();
        final Card a = enter("Lonely Atoll", me);
        AssertJUnit.assertTrue("enters tapped", current(a).isTapped());
        AssertJUnit.assertEquals("gain 2 life", 22, me.getLife());
        untapAll(me);
        mana(a, null);
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(forge.card.MagicColor.BLUE));

        newGame();
        lands("Island", 2, me);
        final Card c = hand("Lonely Atoll", me);
        final int hand = count(me, ZoneType.Hand);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("gain 2 life when discarded", 22, me.getLife());

        newGame();
        final Card d = hand("Lonely Atoll", me);
        discard(me, d);
        AssertJUnit.assertEquals("any discard", 22, me.getLife());
    }

    @Test
    public void sandstoneSentinel() {
        newGame();
        final Card s = grave("Sandstone Sentinel", me);
        for (int i = 0; i < 6; i++) {
            grave("Woolly Thoctar", me);
        }
        emptyLibrary(me);
        final int hand = count(me, ZoneType.Hand);
        me.drawCards(1);
        resolve();
        AssertJUnit.assertTrue("returned to play instead of drawing", in(s, ZoneType.Battlefield));
        AssertJUnit.assertEquals("graveyard shuffled into the library, then drew four", hand + 4, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard));

        // With cards in the library nothing happens
        newGame();
        final Card s2 = grave("Sandstone Sentinel", me);
        final int hand2 = count(me, ZoneType.Hand);
        me.drawCards(1);
        resolve();
        AssertJUnit.assertTrue(in(s2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(hand2 + 1, count(me, ZoneType.Hand));

        // Only the card's owner's draws
        newGame();
        final Card s3 = grave("Sandstone Sentinel", me);
        emptyLibrary(opp);
        opp.drawCards(1);
        resolve();
        AssertJUnit.assertTrue(in(s3, ZoneType.Graveyard));
    }

    /** Counts the scries of a game. */
    public static final class Scries {
        int total;

        @com.google.common.eventbus.Subscribe
        public void onScry(final forge.game.event.GameEventScry e) {
            total += e.toTop() + e.toBottom();
        }
    }
}
