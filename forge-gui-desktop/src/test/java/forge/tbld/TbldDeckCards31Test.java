package forge.tbld;

import forge.ai.ComputerUtilMana;
import forge.card.mana.ManaAtom;
import forge.game.GameEntity;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.card.CounterType;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Batch 31: the last placeholder cards. Number votes (Cynical Tutor), a charm's extra mode (Knack Charm), commander
 * colour identity (Commanders Palace), deck size (Fathom, The Grail), Upload cards, adventures and one-off cards.
 * Each test plays the card's abilities and checks the result against the card's picture.
 */
public class TbldDeckCards31Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Araragi Half-Blood Martyr", "City of Ruin", "Climactic Escalation", "Commanders Palace", "Corpse Enlistment",
            "Cynical Tutor", "E-Commerce", "Egotism", "Embodiment of Valor", "En Passant", "Enchanters Maze",
            "Encroach Upon Reality", "Enemies to Lovers Arc", "Fathom", "Full Speed Ahead", "Jesse Digital Outlaw",
            "Judgement", "Knack Charm", "Logistics", "Marrow Charm", "Mayael Young Anima", "Mecha Vengeant",
            "Mizzium Slugger", "Mun Wirewood Tactician", "Narset of the Jeskai Way", "Oseidan Surfsoother",
            "Out the Airlock", "Plucky Weed", "Riverside Park", "Scoundrels Wager", "Shimmering Strip", "Sojourn",
            "Spark Summoning", "Sword of Skinchanging", "The Grail", "The Morkrut Light", "Unload", "Wheel of Destiny",
            "Wild Encounter", "Wish Upon a Star", "Zelvika the Neuromancer");

    // ---------------------------------------------------------------- helpers

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static Predicate<GameEntity> called(final String... names) {
        return e -> {
            for (final String n : names) {
                if (named(e, n)) {
                    return true;
                }
            }
            return false;
        };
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

    private List<Card> uploaded(final Player p) {
        final List<Card> out = new ArrayList<>();
        for (final Card c : game.getCardsIn(ZoneType.Exile)) {
            if (c.isUploaded() && c.getOwner().equals(p)) {
                out.add(c);
            }
        }
        return out;
    }

    private void download(final Card c) {
        final Card cur = current(c);
        final SpellAbility sa = cur.getDownloadAbility();
        sa.setActivatingPlayer(cur.getOwner());
        AssertJUnit.assertTrue("can download " + cur, sa.canPlay());
        cast(cur.getOwner(), sa, x -> { });
    }

    private boolean affordable(final SpellAbility sa, final Player p) {
        sa.setActivatingPlayer(p);
        return ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    private SpellAbility face(final Card c, final Player p, final String faceName) {
        return current(c).getAllPossibleAbilities(p, false).stream()
                .filter(sa -> sa.isSpell() && sa.getCardState().getName().equals(faceName)).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no spell " + faceName));
    }

    private void emptyLibrary(final Player p) {
        for (final Card c : new ArrayList<>(p.getCardsIn(ZoneType.Library))) {
            p.getZone(ZoneType.Library).remove(c);
        }
    }

    private void deckSize(final int n) {
        final forge.item.PaperCard woolly = forge.model.FModel.getMagicDb().getCommonCards().getCard("Woolly Thoctar");
        me.getRegisteredPlayer().getDeck().getMain().clear();
        me.getRegisteredPlayer().getDeck().getMain().add(woolly, n);
    }

    private SpellAbility top() {
        return game.getStack().peekAbility();
    }

    private Card upload(final String name, final Player p) {
        final Card c = addCardToZone(name, p, ZoneType.Exile);
        c.setUploaded(true);
        return c;
    }

    // ---------------------------------------------------------------- the cards

    @Test
    public void testAraragi() {
        newGame();
        final Card a = creature("Araragi Half-Blood Martyr", me);
        final Card t = creature("Woolly Thoctar", me);
        lands("Mountain", 1, opp);
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(t));
        resolve();
        AssertJUnit.assertEquals("the target was changed: the Thoctar is unharmed", 0, current(t).getDamage());
        AssertJUnit.assertTrue("Araragi took it and died", in(a, ZoneType.Graveyard));

        // regenerate: 1, discard a card
        newGame();
        final Card b = creature("Araragi Half-Blood Martyr", me);
        lands("Plains", 1, me);
        hand("Woolly Thoctar", me);
        activate(b, "Regenerate");
        AssertJUnit.assertEquals("discarded", 1, count(me, ZoneType.Graveyard));
        kill(b);
        AssertJUnit.assertTrue("regenerated", in(b, ZoneType.Battlefield));
    }

    @Test
    public void testCityOfRuin() {
        newGame();
        lands("Mountain", 2, me);
        choices(me).prefer = called("Mountain");
        final Card city = enter("City of Ruin", me);
        AssertJUnit.assertEquals("both lands sacrificed", 2, countNamed(me, ZoneType.Graveyard, "Mountain"));
        AssertJUnit.assertFalse("both were untapped: untapped", current(city).isTapped());
        mana(city, null);
        AssertJUnit.assertEquals(5, me.getManaPool().getAmountOfColor((byte) ManaAtom.COLORLESS));

        newGame();
        final List<Card> ls = lands("Mountain", 2, me);
        ls.get(0).setTapped(true);
        choices(me).prefer = called("Mountain");
        final Card city2 = enter("City of Ruin", me);
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Graveyard, "Mountain"));
        AssertJUnit.assertTrue("one was tapped: stays tapped", current(city2).isTapped());
    }

    /** TumbleBot plays City of Ruin only with two untapped lands, and sacrifices untapped ones (Brett, 2026-12-13). */
    @Test
    public void testCityOfRuinAi() {
        newGame();
        final List<Card> ls = lands("Mountain", 3, me);
        ls.get(0).setTapped(true);
        enter("City of Ruin", me);
        AssertJUnit.assertTrue("the tapped Mountain was sacrificed", current(ls.get(0)).isInPlay());
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Graveyard, "Mountain"));

        newGame();
        lands("Mountain", 1, me);
        final Card city = hand("City of Ruin", me);
        playUntil(me, PhaseType.CLEANUP);
        AssertJUnit.assertTrue("played with one land", current(city).isInZone(ZoneType.Hand));
        lands("Mountain", 1, me);
        playUntil(me, PhaseType.CLEANUP);
        AssertJUnit.assertTrue("not played with two untapped lands", current(city).isInPlay());
        AssertJUnit.assertFalse("sacrificed tapped lands", current(city).isTapped());
    }

    @Test
    public void testClimacticEscalation() {
        newGame();
        lands("Mountain", 6, me);
        final Card sib = grave("Sign in Blood", opp);
        final Card ce = hand("Climactic Escalation", me);
        final SpellAbility sa = ce.getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        cast(me, sa, targeting(sib));
        AssertJUnit.assertTrue("exiled", in(sib, ZoneType.Exile));
        AssertJUnit.assertEquals("two copies: four cards", 4, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(16, opp.getLife());
    }

    @Test
    public void testCommandersPalace() {
        newGame();
        final Card p = enter("Commanders Palace", me);
        mana(p, null);
        AssertJUnit.assertEquals("no commander: colorless", 1, me.getManaPool().getAmountOfColor((byte) ManaAtom.COLORLESS));
    }

    @Test
    public void testCorpseEnlistment() {
        newGame();
        lands("Swamp", 8, me);
        final Card t = grave("Woolly Thoctar", me);
        final Card e = grave("Arbor Elf", me);
        final Card o = grave("Ornithopter", me);
        choices(me).prefer = x -> named(x, "Woolly Thoctar") || !in(t, ZoneType.Graveyard) && named(x, "Arbor Elf");
        cast(hand("Corpse Enlistment", me), t, e, o);
        AssertJUnit.assertTrue("one into play", in(t, ZoneType.Battlefield));
        AssertJUnit.assertTrue("one into the hand", in(e, ZoneType.Hand));
        AssertJUnit.assertTrue("the rest on top", named(me.getCardsIn(ZoneType.Library).get(0), "Ornithopter"));
    }

    @Test
    public void testCynicalTutor() {
        newGame();
        lands("Swamp", 2, me);
        library(me, "Sign in Blood", "Ornithopter");
        choices(opp).votes.add(2);
        choices(opp).votes.add(0);
        choices(me).prefer = x -> true;
        cast(hand("Cynical Tutor", me));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        final Card got = me.getCardsIn(ZoneType.Hand).get(0);
        AssertJUnit.assertTrue("mana value 2 and 0 excluded: a Thoctar", named(got, "Woolly Thoctar"));

        // plot 1B
        newGame();
        lands("Swamp", 2, me);
        final Card c = hand("Cynical Tutor", me);
        cast(me, alternative(c, SpellAbility::isPlotting), null);
        AssertJUnit.assertTrue(in(c, ZoneType.Exile) && current(c).isPlotted());
    }

    @Test
    public void testECommerce() {
        newGame();
        final Card ec = enter("E-Commerce", me);
        playUntil(opp, PhaseType.MAIN1);
        lands("Mountain", 2, me);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Searing Touch", me), t);
        AssertJUnit.assertEquals("first spell in an opponent's turn: upload", 1, uploaded(me).size());
        cast(hand("Searing Touch", me), opp);
        AssertJUnit.assertEquals("only the first", 1, uploaded(me).size());

        upload("Ornithopter", me);
        playUntil(me, PhaseType.MAIN1);
        untapAll(me);
        lands("Plains", 4, me);
        final List<Card> up = uploaded(me);
        download(up.get(0));
        AssertJUnit.assertEquals("first download: none", 0, tokens(me).size());
        download(up.get(1));
        AssertJUnit.assertEquals("second download: one Treasure", 1, tokens(me).size());
        AssertJUnit.assertTrue(in(ec, ZoneType.Battlefield));
    }

    @Test
    public void testEgotism() {
        newGame();
        final Card t = creature("Woolly Thoctar", me);
        choices(me).modes.add("+1/+1 counter");
        choices(me).targets = List.of(t);
        enter("Egotism", me);
        AssertJUnit.assertEquals(1, p1p1(current(t)));
        AssertJUnit.assertEquals(1, current(t).getCounters(CounterType.getType("Lifelink")));
        AssertJUnit.assertTrue(current(t).hasKeyword(forge.game.keyword.Keyword.LIFELINK));

        // cast a spell from their hand, mana of any type
        newGame();
        lands("Mountain", 2, me);
        hand("Sign in Blood", opp);
        choices(me).modes.add("reveals their hand");
        choices(me).targets = List.of(opp);
        choices(me).confirm = true;
        enter("Egotism", me);
        AssertJUnit.assertEquals("cast with red mana", 18, opp.getLife());
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Hand));

        // otherwise a discard of my choice
        newGame();
        hand("Woolly Thoctar", opp);
        hand("Ornithopter", opp);
        choices(me).modes.add("reveals their hand");
        choices(me).targets = List.of(opp);
        choices(me).confirm = false;
        choices(me).prefer = called("Ornithopter");
        enter("Egotism", me);
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));

        // evoke: B, exile a nonland card from the hand
        newGame();
        lands("Swamp", 1, me);
        final Card o = hand("Ornithopter", me);
        final Card ego = hand("Egotism", me);
        final Card c = creature("Woolly Thoctar", me);
        choices(me).modes.add("+1/+1 counter");
        choices(me).targets = List.of(c);
        cast(me, alternative(ego, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue("exiled for evoke", in(o, ZoneType.Exile));
        AssertJUnit.assertTrue("evoked: sacrificed", in(ego, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, p1p1(current(c)));
    }

    @Test
    public void testEmbodimentOfValor() {
        newGame();
        lands("Plains", 2, me);
        final Card t = creature("Woolly Thoctar", me);
        final Card e = enter("Embodiment of Valor", me);
        AssertJUnit.assertEquals("every other permanent exiled", 3, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Battlefield));
        AssertJUnit.assertEquals(303, pt(current(e)));
        AssertJUnit.assertTrue(current(e).hasKeyword(forge.game.keyword.Keyword.FLYING) && current(e).hasKeyword(forge.game.keyword.Keyword.VIGILANCE));
        kill(e);
        AssertJUnit.assertTrue("back when it leaves", in(t, ZoneType.Battlefield));
        AssertJUnit.assertEquals(3, count(me, ZoneType.Battlefield));
    }

    @Test
    public void testEnPassant() {
        newGame();
        lands("Island", 3, opp);
        put(opp, hand("Seers Divination", opp).getFirstSpellAbility(), targeting(opp));
        lands("Island", 2, me);
        choices(me).number = 1;
        choices(opp).payUnless = true;
        cast(me, hand("En Passant", me).getFirstSpellAbility(), targeting(top()));
        AssertJUnit.assertEquals("opponent had no mana: countered", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("upload when countered", 1, uploaded(me).size());
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));

        // paid: not countered, no upload, energy kept when none paid
        newGame();
        lands("Island", 4, opp);
        put(opp, hand("Seers Divination", opp).getFirstSpellAbility(), targeting(opp));
        lands("Island", 2, me);
        choices(me).number = 1;
        choices(opp).payUnless = true;
        cast(me, hand("En Passant", me).getFirstSpellAbility(), targeting(top()));
        AssertJUnit.assertEquals("paid 1: resolved", 2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(0, uploaded(me).size());
    }

    @Test
    public void testEnchantersMaze() {
        newGame();
        choices(me).modes.add("Choose colorless");
        enter("Enchanters Maze", me);
        final Card m = creature("Memnite", opp);
        playUntil(opp, PhaseType.MAIN1);
        choices(opp).attackers = List.of(m);
        playUntil(opp, PhaseType.MAIN2);
        AssertJUnit.assertEquals("no mana to pay: no attack", 20, me.getLife());

        newGame();
        choices(me).modes.add("Choose a color");
        final Card maze = enter("Enchanters Maze", me);
        AssertJUnit.assertNotNull("a color was chosen", current(maze).getChosenColor());
        final Card m2 = creature("Memnite", opp);
        playUntil(opp, PhaseType.MAIN1);
        choices(opp).attackers = List.of(m2);
        playUntil(opp, PhaseType.MAIN2);
        AssertJUnit.assertEquals("colorless creatures attack freely", 19, me.getLife());
    }

    @Test
    public void testEncroachUponReality() {
        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 2, me);
        library(me, "Ornithopter", "Woolly Thoctar");
        final int lib = count(me, ZoneType.Library);
        final Card c = hand("Encroach Upon Reality", me);
        final SpellAbility sa = c.getFirstSpellAbility();
        sa.setXManaCostPaid(1);
        choices(me).prefer = called("Ornithopter");
        cast(me, sa, null);
        final Card o = first(me, ZoneType.Battlefield, "Ornithopter");
        AssertJUnit.assertNotNull("the creature put into play", o);
        AssertJUnit.assertTrue("colorless: haste", o.hasKeyword(forge.game.keyword.Keyword.HASTE));
        AssertJUnit.assertEquals("the other two shuffled back", lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
        choices(me).prefer = null;
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("exiled at the end step", in(o, ZoneType.Exile));
        AssertJUnit.assertFalse("may cast it", current(o).mayPlay(me).isEmpty());

        // a coloured creature has no haste; emerge sacrificing a Thoctar (mana value 3): X=1 costs R G
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        final Card sac = creature("Woolly Thoctar", me);
        library(me, "Arbor Elf");
        final Card c2 = hand("Encroach Upon Reality", me);
        final SpellAbility em = alternative(c2, SpellAbility::isEmerge);
        em.setXManaCostPaid(1);
        choices(me).prefer = called("Woolly Thoctar", "Arbor Elf");
        cast(me, em, null);
        AssertJUnit.assertTrue("sacrificed for emerge", in(sac, ZoneType.Graveyard));
        final Card elf = first(me, ZoneType.Battlefield, "Arbor Elf");
        AssertJUnit.assertNotNull(elf);
        AssertJUnit.assertFalse(elf.hasKeyword(forge.game.keyword.Keyword.HASTE));
    }

    @Test
    public void testEnemiesToLoversArc() {
        newGame();
        lands("Island", 1, me);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Enemies to Lovers Arc", me), t);
        current(t).setTapped(true);
        kill(t);
        AssertJUnit.assertTrue("not destroyed", in(t, ZoneType.Battlefield));
        AssertJUnit.assertEquals("gained control", me, current(t).getController());
        AssertJUnit.assertFalse("untapped", current(t).isTapped());
        AssertJUnit.assertEquals("damage removed", 0, current(t).getDamage());
    }

    @Test
    public void testFathom() {
        newGame();
        deckSize(199);
        lands("Island", 1, me);
        final Card f = hand("Fathom", me);
        AssertJUnit.assertFalse("199 cards: full cost", affordable(f.getFirstSpellAbility(), me));
        deckSize(200);
        AssertJUnit.assertTrue("200 cards: costs U", affordable(f.getFirstSpellAbility(), me));
        final int lib = count(me, ZoneType.Library);
        choices(me).prefer = x -> true;
        cast(f);
        AssertJUnit.assertEquals("drew four, put three back", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(lib - 1, count(me, ZoneType.Library));
    }

    @Test
    public void testFullSpeedAhead() {
        newGame();
        lands("Mountain", 3, me);
        final Card t = creature("Woolly Thoctar", me);
        choices(me).number = 4;
        cast(hand("Full Speed Ahead", me));
        AssertJUnit.assertEquals("four energy paid", 0, me.getCounters(CounterEnumType.ENERGY));
        attack(me, null, t);
        AssertJUnit.assertEquals("attacked twice, untapped at the second combat", 8, opp.getLife());

        newGame();
        lands("Mountain", 3, me);
        final Card t2 = creature("Woolly Thoctar", me);
        choices(me).number = 0;
        cast(hand("Full Speed Ahead", me));
        AssertJUnit.assertEquals("kept the energy", 4, me.getCounters(CounterEnumType.ENERGY));
        attack(me, null, t2);
        AssertJUnit.assertEquals("one combat", 14, opp.getLife());
    }

    @Test
    public void testJesseDigitalOutlaw() {
        newGame();
        creature("Jesse Digital Outlaw", me);
        final Card t = creature("Woolly Thoctar", me);
        lands("Forest", 3, me);
        library(me, "Sign in Blood", "Ornithopter");
        cast(hand("Giant Growth", me), t);
        AssertJUnit.assertEquals(0, uploaded(me).size());
        cast(hand("Giant Growth", me), t);
        AssertJUnit.assertEquals("second spell: upload two", 2, uploaded(me).size());
        choices(me).confirm = true;
        choices(me).prefer = called("Ornithopter");
        cast(hand("Giant Growth", me), t);
        AssertJUnit.assertEquals("third spell: cast an uploaded card free", 1, countNamed(me, ZoneType.Battlefield, "Ornithopter"));
        AssertJUnit.assertEquals(1, uploaded(me).size());
    }

    @Test
    public void testJudgement() {
        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        final Card o = creature("Ornithopter", opp);
        lands("Plains", 2, me);
        choices(opp).votes.add(o);
        cast(hand("Judgement", me));
        AssertJUnit.assertTrue("the chosen permanent exiled", in(o, ZoneType.Exile));
        AssertJUnit.assertTrue(in(t, ZoneType.Battlefield));
    }

    @Test
    public void testKnackCharm() {
        newGame();
        lands("Island", 1, me);
        library(me, "Bile Charm");
        choices(me).modes.add("Search your library");
        cast(hand("Knack Charm", me));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Bile Charm"));

        // flashback: cast from the graveyard
        newGame();
        lands("Island", 1, me);
        final Card bile = grave("Bile Charm", me);
        choices(me).modes.add("gains flashback");
        cast(hand("Knack Charm", me), bile);
        lands("Swamp", 1, me);
        final Card tok = addToken("c_a_treasure_sac", opp);
        choices(me).modes.add("Destroy all tokens");
        cast(me, alternative(bile, SpellAbility::isFlashback), null);
        AssertJUnit.assertFalse("flashback cast", tok.isInPlay());
        AssertJUnit.assertTrue("exiled after flashback", in(bile, ZoneType.Exile));

        // an additional mode for the next Charm
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        choices(me).modes.add("additional mode");
        cast(hand("Knack Charm", me));
        final Card tok2 = addToken("c_a_treasure_sac", opp);
        final Card fr = enter("Fireminds Research", opp);
        choices(me).modes.add("Destroy all tokens");
        choices(me).modes.add("Destroy target enchantment");
        cast(hand("Bile Charm", me), fr);
        AssertJUnit.assertFalse("first mode", tok2.isInPlay());
        AssertJUnit.assertTrue("second mode", in(fr, ZoneType.Graveyard));
        AssertJUnit.assertEquals("its controller's Treasure", 1, tokens(opp).size());
    }

    @Test
    public void testLogistics() {
        newGame();
        lands("Island", 2, me);
        final Card t = creature("Woolly Thoctar", me);
        final Card e = creature("Arbor Elf", me);
        current(t).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        library(me, "Ornithopter");
        hand("Sign in Blood", me);
        choices(me).modes.add("Move any number");
        choices(me).modes.add("Draw a card");
        choices(me).prefer = called("Woolly Thoctar", "Arbor Elf", "Sign in Blood");
        choices(me).number = 2;
        cast(hand("Logistics", me));
        AssertJUnit.assertEquals("counters moved", 0, p1p1(current(t)));
        AssertJUnit.assertEquals(2, p1p1(current(e)));
        AssertJUnit.assertEquals("drew, then discarded", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Sign in Blood"));

        // three creatures: return two, then attach an Aura elsewhere (the same mode may be chosen again)
        newGame();
        lands("Island", 2, me);
        lands("Plains", 2, me);
        final Card t2 = creature("Woolly Thoctar", me);
        final Card e2 = creature("Arbor Elf", me);
        final Card o2 = creature("Ornithopter", me);
        final Card gift = hand("Angelic Gift", me);
        cast(gift, t2);
        choices(me).modes.add("Attach an aura");
        choices(me).modes.add("Return up to two");
        choices(me).modes.add("Return up to two");
        choices(me).prefer = x -> named(x, "Angelic Gift") || named(x, "Arbor Elf") && current((Card) x).getAttachedCards().isEmpty()
                || named(x, "Ornithopter");
        cast(hand("Logistics", me));
        AssertJUnit.assertTrue("the Aura was moved, then its new creature returned", in(e2, ZoneType.Hand) || current(gift).getEntityAttachedTo() == current(e2));
        AssertJUnit.assertTrue(in(o2, ZoneType.Hand));
    }

    @Test
    public void testMarrowCharm() {
        newGame();
        lands("Mountain", 1, opp);
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(me));
        lands("Plains", 1, me);
        choices(me).modes.add("Prevent all damage");
        cast(me, hand("Marrow Charm", me).getFirstSpellAbility(), targeting(top()));
        AssertJUnit.assertEquals("prevented", 20, me.getLife());

        newGame();
        lands("Plains", 1, me);
        choices(me).modes.add("nontoken creatures");
        cast(hand("Marrow Charm", me));
        final Card t = enter("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("not cast: exiled instead", in(t, ZoneType.Exile));
        final Card t2 = enter("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("only the next time", in(t2, ZoneType.Battlefield));

        newGame();
        lands("Plains", 3, me);
        final Card c = creature("Woolly Thoctar", opp);
        lands("Plains", 2, opp);
        final Card g = hand("Angelic Gift", opp);
        cast(g, c);
        lands("Plains", 1, me);
        choices(me).modes.add("Destroy all auras");
        cast(hand("Marrow Charm", me), c);
        AssertJUnit.assertTrue(in(g, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(c, ZoneType.Battlefield));
    }

    @Test
    public void testMayaelYoungAnima() {
        newGame();
        final Card m = creature("Mayael Young Anima", me);
        final Card t = creature("Woolly Thoctar", me);
        final Card e = creature("Arbor Elf", me);
        AssertJUnit.assertTrue("power 6: hexproof", current(t).hasKeyword(forge.game.keyword.Keyword.HEXPROOF));
        AssertJUnit.assertFalse(current(e).hasKeyword(forge.game.keyword.Keyword.HEXPROOF));
        AssertJUnit.assertFalse(current(m).hasKeyword(forge.game.keyword.Keyword.HEXPROOF));
        final Card h = hand("Woolly Thoctar", me);
        activate(m, "Exile a creature card");
        AssertJUnit.assertTrue("plotted", in(h, ZoneType.Exile) && current(h).isPlotted());
        playUntil(me, PhaseType.MAIN1);
        me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).forEach(c -> c.setTapped(true));
        cast(me, alternative(me, h, SpellAbility::isSpell), null);
        AssertJUnit.assertTrue("cast free on a later turn", in(h, ZoneType.Battlefield));
    }

    @Test
    public void testMechaVengeant() {
        newGame();
        lands("Island", 3, me);
        final Card mv = hand("Mecha Vengeant", me);
        cast(me, face(mv, me, "Get in the Robot!"), null);
        final Card pilot = tokens(me).get(0);
        AssertJUnit.assertEquals("1/1 with +1/+0 when not in combat", 201, pt(pilot));
        AssertJUnit.assertTrue("on an adventure", in(mv, ZoneType.Exile));
        lands("Wastes", 8, me);
        cast(me, alternative(mv, SpellAbility::isSpell), null);
        final Card v = current(mv);
        AssertJUnit.assertTrue(in(mv, ZoneType.Battlefield));
        AssertJUnit.assertTrue(v.hasKeyword(forge.game.keyword.Keyword.DOUBLE_STRIKE) && v.hasKeyword(forge.game.keyword.Keyword.TRAMPLE)
                && v.hasKeyword(forge.game.keyword.Keyword.HASTE));
        // hexproof from mana value 3 or less
        final SpellAbility touch = hand("Searing Touch", opp).getFirstSpellAbility();
        touch.setActivatingPlayer(opp);
        AssertJUnit.assertFalse(v.canBeTargetedBy(touch));
        // crew 1 with the Pilot (power 2 when not attacking)
        activate(v, "Crew");
        AssertJUnit.assertTrue(current(v).isCreature());
        AssertJUnit.assertTrue(current(pilot).isTapped());
    }

    @Test
    public void testMizziumSlugger() {
        newGame();
        creature("Mizzium Slugger", me);
        library(me, "Seers Divination", "Woolly Thoctar", "Ornithopter");
        final int lib = count(me, ZoneType.Library);
        lands("Swamp", 2, me);
        final Card sib = hand("Sign in Blood", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(me);
        cast(sib, me);
        AssertJUnit.assertTrue("countered", in(sib, ZoneType.Graveyard));
        AssertJUnit.assertEquals("Sign in Blood countered", 20, me.getLife());
        AssertJUnit.assertEquals("Divination (mana value 3) cast free: two cards", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Seers Divination"));
        AssertJUnit.assertEquals("the rest shuffled back", lib - 1 - 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
    }

    @Test
    public void testMunWirewoodTactician() {
        newGame();
        final Card mun = enter("Mun Wirewood Tactician", me);
        AssertJUnit.assertTrue("no green creatures to return: sacrificed", in(mun, ZoneType.Graveyard));

        newGame();
        final Card e1 = creature("Arbor Elf", me);
        final Card e2 = creature("Greenweaver Druid", me);
        choices(me).payUnless = true;
        final Card mun2 = enter("Mun Wirewood Tactician", me);
        AssertJUnit.assertTrue(in(mun2, ZoneType.Battlefield));
        AssertJUnit.assertTrue("returned", in(e1, ZoneType.Hand) && in(e2, ZoneType.Hand));
        choices(me).payUnless = null;

        // face-down creatures cost 1 less; turned face up: +2/+2
        final Card scout = hand("Deepwood Scout", me);
        lands("Forest", 1, me);
        final SpellAbility down = current(scout).getSpellAbilities().stream().filter(SpellAbility::isCastFaceDown).findFirst().orElseThrow();
        cast(me, down, null);
        AssertJUnit.assertTrue("cast face down for 1", current(scout).isFaceDown());
        current(scout).setSickness(false);
        lands("Forest", 2, me);
        cast(me, current(scout).getAllSpellAbilities().stream().filter(sa -> sa.hasParam("MorphUp")).findFirst().orElseThrow(), null);
        AssertJUnit.assertEquals("1/2 +2/+2", 304, pt(current(scout)));
    }

    @Test
    public void testNarset() {
        newGame();
        final Card n = creature("Narset of the Jeskai Way", me);
        AssertJUnit.assertTrue(current(n).hasKeyword(forge.game.keyword.Keyword.HEXPROOF));
        library(me, "Bump in the Night");
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        attack(me, null, n);
        AssertJUnit.assertEquals("Bump in the Night cast free (3), then combat (1 + prowess twice)", 14, opp.getLife());
    }

    @Test
    public void testOseidanSurfsoother() {
        newGame();
        final Card isl = lands("Island", 1, me).get(0);
        isl.setTapped(true);
        choices(opp).votes.add(me);
        enter("Oseidan Surfsoother", me);
        AssertJUnit.assertEquals("I take an extra turn", 1, game.getPhaseHandler().getExtraTurnForPlayer(me));
        AssertJUnit.assertFalse("I was chosen: no Shark", current(isl).isCreature());

        newGame();
        final Card isl2 = lands("Island", 1, me).get(0);
        isl2.setTapped(true);
        choices(opp).votes.add(opp);
        enter("Oseidan Surfsoother", me);
        AssertJUnit.assertEquals(1, game.getPhaseHandler().getExtraTurnForPlayer(opp));
        AssertJUnit.assertTrue("a 20/20 Shark", current(isl2).isCreature() && current(isl2).getType().hasCreatureType("Shark"));
        AssertJUnit.assertEquals(2020, pt(current(isl2)));
        AssertJUnit.assertTrue("still a land", current(isl2).isLand());
    }

    @Test
    public void testOutTheAirlock() {
        newGame();
        creature("Ornithopter", opp);
        creature("Arbor Elf", opp);
        final Card t = creature("Woolly Thoctar", opp);
        lands("Swamp", 3, me);
        final Card c = hand("Out the Airlock", me);
        c.getFirstSpellAbility().setXManaCostPaid(1);
        cast(me, c.getFirstSpellAbility(), targeting(opp));
        AssertJUnit.assertEquals("0 then 1: total 1", 2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(t, ZoneType.Battlefield));

        newGame();
        creature("Ornithopter", opp);
        creature("Arbor Elf", opp);
        creature("Woolly Thoctar", opp);
        addToken("c_a_treasure_sac", opp);
        lands("Swamp", 5, me);
        final Card c2 = hand("Out the Airlock", me);
        c2.getFirstSpellAbility().setXManaCostPaid(3);
        cast(me, c2.getFirstSpellAbility(), targeting(opp));
        AssertJUnit.assertEquals("all three nontoken creatures", 3, count(opp, ZoneType.Graveyard));
    }

    @Test
    public void testPluckyWeed() {
        newGame();
        lands("Plains", 2, me);
        library(me, "Barkmarrow Ghoul", "Woolly Thoctar");
        final Card w = hand("Plucky Weed", me);
        choices(me).prefer = called("Barkmarrow Ghoul");
        cast(me, face(w, me, "Call for Family"), null);
        AssertJUnit.assertEquals("found a Plant", 1, countNamed(me, ZoneType.Hand, "Barkmarrow Ghoul"));
        AssertJUnit.assertTrue(in(w, ZoneType.Exile));
        lands("Forest", 3, me);
        cast(me, alternative(w, SpellAbility::isSpell), null);
        final Card t = creature("Woolly Thoctar", me);
        current(t).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        resolve();
        AssertJUnit.assertEquals("+1/+1 for each counter on other creatures", 303, pt(current(w)));
        current(w).setSickness(false);
        attack(me, null, current(w));
        AssertJUnit.assertEquals("experience", 1, p1p1(current(w)));
    }

    @Test
    public void testRiversidePark() {
        newGame();
        library(me, "Ornithopter");
        choices(me).prefer = called("Ornithopter");
        final Card p = enter("Riverside Park", me);
        AssertJUnit.assertTrue("enters tapped", current(p).isTapped());
        AssertJUnit.assertEquals(4, current(p).getCounters(CounterEnumType.TIME));
        final Card o = me.getCardsIn(ZoneType.Exile).get(0);
        AssertJUnit.assertTrue("exiled face down", o.isFaceDown());
        choices(me).prefer = null;
        for (int i = 0; i < 4; i++) {
            playUntil(me, PhaseType.UPKEEP);
        }
        AssertJUnit.assertEquals(0, current(p).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("not put into hand", 0, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("put on top of the library", "Ornithopter", me.getZone(ZoneType.Library).get(0).getName());
        final StringBuilder produced = new StringBuilder();
        for (final SpellAbility m : current(p).getManaAbilities()) {
            produced.append(m.getManaPart().getOrigProduced());
        }
        AssertJUnit.assertTrue(produced.toString().contains("W") && produced.toString().contains("U"));
    }

    @Test
    public void testScoundrelsWager() {
        newGame();
        lands("Mountain", 2, me);
        lands("Island", 2, me);
        library(me, "Arbor Elf", "Ornithopter", "Memnite", "Bump in the Night");
        choices(me).prefer = called("Bump in the Night");
        choices(opp).votes.add("Fold");
        cast(hand("Scoundrels Wager", me));
        AssertJUnit.assertEquals("fold: the other three to my hand", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals("the chosen card to the graveyard", 1, countNamed(me, ZoneType.Graveyard, "Bump in the Night"));

        newGame();
        lands("Mountain", 2, me);
        lands("Island", 2, me);
        library(me, "Arbor Elf", "Ornithopter", "Memnite", "Bump in the Night");
        choices(me).prefer = called("Bump in the Night");
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        choices(opp).votes.add("Call");
        cast(hand("Scoundrels Wager", me));
        AssertJUnit.assertEquals("call: cast the chosen card free", 17, opp.getLife());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the rest to the graveyard", 5, count(me, ZoneType.Graveyard));
    }

    @Test
    public void testShimmeringStrip() {
        newGame();
        final Card s = enter("Shimmering Strip", me);
        AssertJUnit.assertEquals("vanishing 3", 3, current(s).getCounters(CounterEnumType.TIME));
        final SpellAbility up = ability(current(s), "Upload");
        up.setActivatingPlayer(me);
        AssertJUnit.assertTrue(up.canPlay());
        activate(s, "Upload");
        AssertJUnit.assertEquals(1, uploaded(me).size());
        untapAll(me);
        playUntil(opp, PhaseType.MAIN1);
        untapAll(me);
        final SpellAbility m = current(s).getManaAbilities().get(0);
        m.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not at flash speed", m.canPlay());
        final SpellAbility up2 = ability(current(s), "Upload");
        up2.setActivatingPlayer(me);
        AssertJUnit.assertFalse(up2.canPlay());
    }

    @Test
    public void testSojourn() {
        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        lands("Plains", 2, me);
        cast(hand("Sojourn", me), t);
        AssertJUnit.assertTrue(in(t, ZoneType.Exile));
        choices(opp).confirm = false;
        playUntil(opp, PhaseType.DRAW);
        AssertJUnit.assertTrue("stayed in exile", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals(1, p1p1(current(t)));
        choices(opp).confirm = true;
        playUntil(opp, PhaseType.MAIN1);
        playUntil(opp, PhaseType.DRAW);
        AssertJUnit.assertTrue("put into play", in(t, ZoneType.Battlefield));
        AssertJUnit.assertEquals("with both counters", 2, p1p1(current(t)));
        AssertJUnit.assertTrue(current(t).hasKeyword(forge.game.keyword.Keyword.HASTE));
    }

    @Test
    public void testSparkSummoning() {
        newGame();
        enter("Spark Summoning", me);
        me.addCounterInternal(CounterEnumType.LUCK, 1, me, true, null, null);
        choices(me).luck.add(5);
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("5: three Sparks", 3, tokens(me).size());
        AssertJUnit.assertEquals(301, pt(tokens(me).get(0)));
    }

    @Test
    public void testSwordOfSkinchanging() {
        newGame();
        lands("Forest", 3, me);
        final Card t = creature("Woolly Thoctar", me);
        final Card s = enter("Sword of Skinchanging", me);
        activate(s, "Equip", t);
        AssertJUnit.assertEquals(806, pt(current(t)));
        library(me, "Resolute Archangel", "Arbor Elf");
        choices(me).confirm = true;
        choices(me).prefer = called("Woolly Thoctar", "Arbor Elf");
        attack(me, null, t);
        AssertJUnit.assertEquals(12, opp.getLife());
        AssertJUnit.assertTrue("sacrificed", in(t, ZoneType.Graveyard));
        final Card e = first(me, ZoneType.Battlefield, "Arbor Elf");
        AssertJUnit.assertTrue("a revealed creature put into play tapped", e != null && e.isTapped());
        AssertJUnit.assertEquals("the Sword attached to it", e, current(s).getEntityAttachedTo());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
    }

    @Test
    public void testTheGrail() {
        newGame();
        deckSize(119);
        lands("Wastes", 1, me);
        final Card g = hand("The Grail", me);
        AssertJUnit.assertFalse(affordable(g.getFirstSpellAbility(), me));
        deckSize(120);
        AssertJUnit.assertTrue("120 cards: costs 1", affordable(g.getFirstSpellAbility(), me));
        cast(g);
        addCardToZone("Ornithopter", me, ZoneType.Sideboard);
        addCardToZone("The Grail", me, ZoneType.Sideboard);
        choices(me).prefer = x -> true;
        activate(g, "sideboard");
        AssertJUnit.assertEquals("not The Grail", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertTrue(in(g, ZoneType.Exile));

        newGame();
        addCardToZone("The Grail", me, ZoneType.Exile);
        addCardToZone("The Grail", me, ZoneType.Exile);
        enter("The Grail", me);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("two exiled: no win", game.isGameOver());
        addCardToZone("The Grail", me, ZoneType.Exile);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("three: I win", game.isGameOver() && me.getOutcome().hasWon());
    }

    @Test
    public void testTheMorkrutLight() {
        newGame();
        final Card ml = creature("The Morkrut Light", me);
        lands("Mountain", 1, opp);
        final SpellAbility touch = hand("Searing Touch", opp).getFirstSpellAbility();
        AssertJUnit.assertFalse("costs 1 more", affordable(touch, opp));
        final SpellAbility ignore = ability(current(ml), "investigate");
        ignore.setActivatingPlayer(opp);
        cast(opp, ignore, null);
        AssertJUnit.assertEquals("I investigate", 1, tokens(me).size());
        AssertJUnit.assertTrue("the opponent ignores it this turn", affordable(touch, opp));

        // sacrificing a Clue: counter target spell unless its controller pays 1
        put(opp, touch, targeting(me));
        lands("Island", 2, me);
        choices(me).targets = List.of(top());
        final Card clue = tokens(me).get(0);
        cast(me, ability(clue, "Scan"), null);
        AssertJUnit.assertEquals("countered", 20, me.getLife());
    }

    @Test
    public void testUnload() {
        newGame();
        lands("Mountain", 2, me);
        cast(hand("Unload", me));
        lands("Swamp", 4, me);
        choices(me).targets = List.of(opp);
        choices(me).newTargets = List.of(opp);
        cast(hand("Sign in Blood", me), opp);
        AssertJUnit.assertEquals("copied once", 16, opp.getLife());
        cast(hand("Sign in Blood", me), opp);
        AssertJUnit.assertEquals("only the next time", 14, opp.getLife());

        // from exile (foretold): two copies; a spell aimed at myself isn't copied
        newGame();
        lands("Mountain", 2, me);
        final Card u = hand("Unload", me);
        cast(me, current(u).getAllSpellAbilities().stream().filter(SpellAbility::isForetelling).findFirst().orElseThrow(), null);
        playUntil(me, PhaseType.MAIN1);
        untapAll(me);
        lands("Mountain", 1, me);
        cast(me, alternative(u, SpellAbility::isForetold), null);
        lands("Swamp", 2, me);
        choices(me).targets = List.of(opp);
        choices(me).newTargets = List.of(opp);
        cast(hand("Sign in Blood", me), opp);
        AssertJUnit.assertEquals("cast from exile: copied twice", 14, opp.getLife());
    }

    @Test
    public void testWheelOfDestiny() {
        newGame();
        lands("Mountain", 3, me);
        creature("Ornithopter", me);
        creature("Woolly Thoctar", opp);
        hand("Arbor Elf", me);
        choices(me).number = 2;
        choices(opp).number = 0;
        cast(hand("Wheel of Destiny", me));
        AssertJUnit.assertEquals("highest: sacrificed two", 2, count(me, ZoneType.Battlefield));
        AssertJUnit.assertEquals("not lowest: new hand of seven", 7, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));
    }

    @Test
    public void testWildEncounter() {
        newGame();
        lands("Mountain", 5, me);
        final Card r = hand("Basking Rootwalla", me);
        choices(me).prefer = called("Basking Rootwalla");
        cast(hand("Wild Encounter", me));
        AssertJUnit.assertTrue(in(r, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(r).hasKeyword(forge.game.keyword.Keyword.HASTE));
        untapAll(me);
        lands("Forest", 2, me);
        choices(me).confirm = true;
        choices(me).targets = List.of(current(r));
        activate(r, "+2/+2");
        AssertJUnit.assertEquals("copied: +4/+4", 505, pt(current(r)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("sacrificed at the end step", in(r, ZoneType.Graveyard));
    }

    @Test
    public void testWishUponAStar() {
        newGame();
        lands("Mountain", 3, me);
        lands("Plains", 1, me);
        emptyLibrary(me);
        library(me, "Woolly Thoctar", "Mountain", "Plains");
        cast(hand("Wish Upon a Star", me));
        final Card w = first(me, ZoneType.Exile, "Woolly Thoctar");
        AssertJUnit.assertTrue("the nonland card plotted", w != null && w.isPlotted());

        newGame();
        lands("Mountain", 5, me);
        lands("Plains", 1, me);
        final Card c = hand("Wish Upon a Star", me);
        cast(me, alternative(c, SpellAbility::isPlotting), null);
        AssertJUnit.assertTrue(current(c).isPlotted());
    }

    @Test
    public void testZelvika() {
        newGame();
        creature("Zelvika the Neuromancer", me);
        library(opp, "Sign in Blood", "Woolly Thoctar");
        playUntil(me, PhaseType.MAIN1);
        final List<Card> up = uploaded(opp);
        AssertJUnit.assertEquals("the opponent uploaded at my upkeep", 1, up.size());
        lands("Mountain", 2, me);
        final SpellAbility sa = alternative(me, up.get(0), SpellAbility::isSpell);
        cast(me, sa, targeting(opp));
        AssertJUnit.assertEquals("cast with red mana", 18, opp.getLife());
        final Card up2 = upload("Ornithopter", opp);
        game.getAction().checkStaticAbilities();
        AssertJUnit.assertFalse("during my turn", current(up2).mayPlay(me).isEmpty());
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("not during their turn", current(up2).mayPlay(me).isEmpty());
    }
}
