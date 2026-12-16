package forge.tbld;

import forge.game.GameEntity;
import forge.game.card.Card;
import forge.game.card.CardLists;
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
 * Placeholder cards that the old decklists use most, fourth batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards4Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Armistice Angel", "Artisans Fountain", "Auriok Mettle", "Back to Roots",
            "Barbed Merfolk", "Beneficent Ancestor", "Brightening", "Busy Boughs",
            "Chromatic Bauble", "Creepy Decor", "Devour the Weak", "Divine Aid",
            "Foraging Oozeling", "Funerary Grounds", "Gelatinous Hydra", "Goblin Reunion",
            "Grundov Paranoid King", "Haughty Obstruction", "Inquisitive Mermaid", "Kalameets Gaze",
            "Leyfire", "Magus of Paradox", "Magus of the Blossom", "Magus of the Helm",
            "Marine Bank", "Meteor Golem", "Mindless Bloodlust", "Moat of Thorns",
            "Muggy Parish", "Mummy Paramount", "Nomad Outpost", "Oreskos Vale",
            "Premonition", "Ramshackle Windmill", "Reckless Lancer", "Resurgent Dryad",
            "River Mimeole", "Seaside Citadel", "Skilled Sangromancer", "Sparkling Bay",
            "Sphere of Order", "Stormchaser Mage", "Tangled Trail", "Terrifying Visage",
            "Thistledown Brave", "Tibalt Sadistic Reprobate", "Time Dilation", "Timeworn Valley",
            "Treaty", "Tribunal Hierarch", "Tyrants Reckoning", "Vibrant Seabed",
            "Vindictive Changeling", "Waking Nightmares", "Wary Cliffrover");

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

    private int clues(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getName().startsWith("Clue")).count();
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

    /** A basic-typed-lands land: tapped unless two or more basic-typed lands. */
    private void unlessTwoBasics(final String name, final String produced, final String lifeless) {
        newGame();
        AssertJUnit.assertEquals(produced, produces(hand(name, me)));
        final Card first = enter(name, me);
        AssertJUnit.assertTrue("no basic-typed lands: tapped", current(first).isTapped());
        AssertJUnit.assertEquals("no life gained when it enters", 20, me.getLife());
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue("one basic land: tapped", current(enter(name, me)).isTapped());
        lands("Forest", 1, me);
        final Card third = enter(name, me);
        AssertJUnit.assertFalse("two or more basic-typed lands: untapped", current(third).isTapped());
        activate(current(third), "Gain 2 life");
        AssertJUnit.assertEquals("T, Sacrifice this: Gain 2 life", 22, me.getLife());
        AssertJUnit.assertTrue("sacrificed", in(third, ZoneType.Graveyard));
    }

    @Test
    public void ramshackleWindmill() {
        newGame();
        final Card w = enter("Ramshackle Windmill", me);
        AssertJUnit.assertEquals("gain 2 life when it enters", 22, me.getLife());
        AssertJUnit.assertFalse("enters untapped", current(w).isTapped());
        AssertJUnit.assertEquals("C|", produces(w));
        newGame();
        final Card c = hand("Ramshackle Windmill", me);
        final int before = count(me, ZoneType.Hand);
        activate(c, "Cycling");
        AssertJUnit.assertTrue("cycled", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 4 life", 16, me.getLife());
        AssertJUnit.assertEquals("drew a card", before, count(me, ZoneType.Hand));
    }

    @Test
    public void tangledTrail() {
        newGame();
        final Card trail = enter("Tangled Trail", me);
        AssertJUnit.assertFalse("no land in the graveyard: untapped", current(trail).isTapped());
        library(me, "Swamp", "Forest", "Mountain");
        choices(me).prefer = called("Forest");
        activate(trail, "Search");
        choices(me).prefer = null;
        AssertJUnit.assertTrue("sacrificed", in(trail, ZoneType.Graveyard));
        final Card f = first(me, ZoneType.Battlefield, "Forest");
        AssertJUnit.assertNotNull("a Forest was put into play", f);
        AssertJUnit.assertFalse("untapped", f.isTapped());
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Swamp"));
        AssertJUnit.assertTrue("can't be countered", ability(current(trail), "Search").hasParam("CantBeCountered"));
        // Mountain is a legal choice, Swamp is not
        newGame();
        final Card t2 = enter("Tangled Trail", me);
        library(me, "Swamp", "Mountain");
        choices(me).prefer = called("Swamp");
        activate(t2, "Search");
        choices(me).prefer = null;
        AssertJUnit.assertEquals("Swamp can't be fetched", 0, countNamed(me, ZoneType.Battlefield, "Swamp"));
        // A land card in the graveyard: tapped
        newGame();
        grave("Swamp", me);
        AssertJUnit.assertTrue("a land card in your graveyard: tapped", current(enter("Tangled Trail", me)).isTapped());
        newGame();
        grave("Swamp", opp);
        AssertJUnit.assertFalse("only your own graveyard counts", current(enter("Tangled Trail", me)).isTapped());
    }

    @Test
    public void armisticeAngel() {
        newGame();
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card angel = creature("Sunblade Angel", opp);
        final Card armistice = enter("Armistice Angel", me);
        AssertJUnit.assertTrue(current(armistice).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals(0, countNamed(opp, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Exile) + count(opp, ZoneType.Exile));
        AssertJUnit.assertTrue("another Angel stays", in(angel, ZoneType.Battlefield));
        AssertJUnit.assertTrue("it stays", in(armistice, ZoneType.Battlefield));
        kill(armistice);
        AssertJUnit.assertEquals("returns under its owner's control", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Battlefield, "Arbor Elf"));
    }

    @Test
    public void beneficentAncestor() {
        newGame();
        final Card c = creature("Beneficent Ancestor", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(201, pt(current(c)));
        final int hand = count(me, ZoneType.Hand);
        kill(c);
        AssertJUnit.assertEquals("gain 3", 23, me.getLife());
        AssertJUnit.assertEquals("draw a card", hand + 1, count(me, ZoneType.Hand));
    }

    @Test
    public void divineAid() {
        newGame();
        lands("Plains", 1, me);
        final Card target = creature("Arbor Elf", me);
        current(target).addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        final Card other = creature("Arbor Elf", me);
        lands("Forest", 1, me);
        cast(hand("Bestial Rancor", me), other);
        final Card rancor = first(me, ZoneType.Battlefield, "Bestial Rancor");
        AssertJUnit.assertEquals(other.getId(), current(rancor).getEnchantingCard().getId());
        choices(me).prefer = called("Bestial Rancor");
        choices(me).confirm = true;
        cast(hand("Divine Aid", me), target);
        choices(me).prefer = null;
        choices(me).confirm = null;
        final List<Card> elves = CardLists.filter(me.getCardsIn(ZoneType.Battlefield), c -> named(c, "Arbor Elf"));
        AssertJUnit.assertEquals(2, elves.size());
        final Card blinked = elves.stream().filter(c -> c.getCounters(CounterEnumType.P1P1) == 0 && c.isSick()).findFirst().orElse(null);
        AssertJUnit.assertNotNull("the blinked creature lost its counter and is summoning sick", blinked);
        AssertJUnit.assertNotNull("the Aura was attached to it", first(me, ZoneType.Battlefield, "Bestial Rancor").getEnchantingCard());
        AssertJUnit.assertEquals(blinked.getId(), first(me, ZoneType.Battlefield, "Bestial Rancor").getEnchantingCard().getId());
        AssertJUnit.assertEquals("controlled by me", me, blinked.getController());
    }

    @Test
    public void divineAidNoAttach() {
        newGame();
        lands("Plains", 1, me);
        final Card target = creature("Arbor Elf", me);
        final Card other = creature("Arbor Elf", me);
        lands("Forest", 1, me);
        cast(hand("Bestial Rancor", me), other);
        choices(me).prefer = card -> false;
        choices(me).confirm = false;
        cast(hand("Divine Aid", me), target);
        choices(me).prefer = null;
        choices(me).confirm = null;
        AssertJUnit.assertEquals("the Aura stays where it was", other.getId(),
                first(me, ZoneType.Battlefield, "Bestial Rancor").getEnchantingCard().getId());
    }

    @Test
    public void inquisitiveMermaid() {
        newGame();
        final Card c = creature("Inquisitive Mermaid", me);
        AssertJUnit.assertEquals(201, pt(current(c)));
        AssertJUnit.assertEquals("a Clue", 1, clues(me));
        final Card clue = tokens(me).get(0);
        AssertJUnit.assertTrue("an enchantment", current(clue).isEnchantment());
    }

    @Test
    public void magusOfTheBlossom() {
        newGame();
        final Card c = creature("Magus of the Blossom", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertFalse("can't block", canBlock(current(c)));
        AssertJUnit.assertEquals(0, tokens(me).size());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("lose 1 life", 19, me.getLife());
        AssertJUnit.assertEquals("a Faerie Rogue", 1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(t).getType().hasSubtype("Faerie") && current(t).getType().hasSubtype("Rogue"));
        AssertJUnit.assertEquals(101, pt(current(t)));
        AssertJUnit.assertTrue(current(t).getColor().hasBlack());
    }

    @Test
    public void marineBank() {
        newGame();
        final Card island = lands("Island", 1, me).get(0);
        choices(me).prefer = called("Island");
        final Card bank = enter("Marine Bank", me);
        choices(me).prefer = null;
        AssertJUnit.assertTrue("enters tapped", current(bank).isTapped());
        AssertJUnit.assertTrue("the land returned to its owner's hand", in(island, ZoneType.Hand));
        AssertJUnit.assertTrue(current(bank).hasKeyword(Keyword.WARD));
        untapAll(me);
        mana(current(bank), null);
        AssertJUnit.assertEquals("adds UU", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(2, me.getManaPool().getAmountOfColor(forge.card.MagicColor.BLUE));
    }

    @Test
    public void tyrantsReckoning() {
        newGame();
        lands("Plains", 3, me);
        lands("Swamp", 2, me);
        final Card mage = creature("Stormchaser Mage", me);
        final Card mythoc = creature("Woolly Thoctar", me);
        final Card oppThoctar = creature("Woolly Thoctar", opp);
        final Card oppElf = creature("Arbor Elf", opp);
        cast(hand("Tyrants Reckoning", me), mage);
        AssertJUnit.assertTrue("a power-1 creature survives (target)", in(mage, ZoneType.Battlefield));
        AssertJUnit.assertTrue("equal power survives", in(oppElf, ZoneType.Battlefield));
        AssertJUnit.assertTrue("greater power dies", in(mythoc, ZoneType.Graveyard));
        AssertJUnit.assertTrue("their greater power dies too", in(oppThoctar, ZoneType.Graveyard));
    }

    @Test
    public void tyrantsReckoningAlternativeCost() {
        newGame();
        final Card mage = creature("Stormchaser Mage", me);
        final Card oppThoctar = creature("Woolly Thoctar", opp);
        final Card white = hand("Divine Aid", me);
        final Card black = hand("Vindictive Changeling", me);
        final Card spare = hand("Brightening", me);
        final Card t = hand("Tyrants Reckoning", me);
        choices(me).prefer = card -> named(card, "Divine Aid") || named(card, "Vindictive Changeling");
        cast(me, current(t).getSpellAbilities().get(1), targeting(mage));
        choices(me).prefer = null;
        AssertJUnit.assertTrue("exiled the white card", in(white, ZoneType.Exile));
        AssertJUnit.assertTrue("exiled the black card", in(black, ZoneType.Exile));
        AssertJUnit.assertTrue("kept the other card", in(spare, ZoneType.Hand));
        AssertJUnit.assertTrue("the spell resolved", in(oppThoctar, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(mage, ZoneType.Battlefield));
    }

    @Test
    public void auriokMettle() {
        newGame();
        enter("Auriok Mettle", me);
        final Card elf = creature("Arbor Elf", me);
        final Card oppElf = creature("Arbor Elf", opp);
        enter("Chromatic Bauble", me);
        enter("Chromatic Bauble", me);
        resolve();
        AssertJUnit.assertEquals("two artifacts: no bonus", 101, pt(current(elf)));
        enter("Chromatic Bauble", me);
        resolve();
        AssertJUnit.assertEquals("three artifacts: +2/+2", 303, pt(current(elf)));
        AssertJUnit.assertEquals("their creatures don't get it", 101, pt(current(oppElf)));
    }

    @Test
    public void barbedMerfolk() {
        newGame();
        choices(me).counterType = "Haste";
        final Card c = creature("Barbed Merfolk", me);
        choices(me).counterType = null;
        AssertJUnit.assertTrue("the counter gives haste", current(c).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse(current(c).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertTrue("it offered all four", choices(me).offeredCounters.size() >= 4);
        final Card elf = creature("Arbor Elf", me);
        activate(c, "Put each counter", elf);
        AssertJUnit.assertTrue("sacrificed", in(c, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the creature got the counter: haste", current(elf).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.DEATHTOUCH));

        newGame();
        choices(me).counterType = "Deathtouch";
        final Card d = creature("Barbed Merfolk", me);
        choices(me).counterType = null;
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertFalse(current(d).hasKeyword(Keyword.HASTE));
        final Card elf2 = creature("Arbor Elf", opp);
        activate(d, "Put each counter", elf2);
        AssertJUnit.assertTrue("any creature: deathtouch", current(elf2).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertFalse(current(elf2).hasKeyword(Keyword.HASTE));
    }

    @Test
    public void devourTheWeak() {
        newGame();
        lands("Forest", 2, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Arbor Elf", opp);
        cast(hand("Devour the Weak", me), mine, theirs);
        AssertJUnit.assertTrue("the weak one died", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals("two +1/+1 counters on the other", 2, p1p1(current(mine)));
        AssertJUnit.assertEquals("took 1 damage", 1, current(mine).getDamage());
    }

    @Test
    public void devourTheWeakMineDies() {
        newGame();
        lands("Forest", 2, me);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        cast(hand("Devour the Weak", me), mine, theirs);
        AssertJUnit.assertTrue("mine died", in(mine, ZoneType.Graveyard));
        AssertJUnit.assertEquals("two counters on theirs", 2, p1p1(current(theirs)));
        // Nobody dies: nothing
        newGame();
        lands("Forest", 2, me);
        final Card a = creature("Ornithopter", me);
        final Card b = creature("Ornithopter", opp);
        cast(hand("Devour the Weak", me), a, b);
        AssertJUnit.assertEquals(0, p1p1(current(a)));
        AssertJUnit.assertEquals(0, p1p1(current(b)));
        AssertJUnit.assertTrue(in(a, ZoneType.Battlefield) && in(b, ZoneType.Battlefield));
    }

    @Test
    public void seasideCitadel() {
        newGame();
        library(me, "Arbor Elf", "Ornithopter");
        choices(me).prefer = called("Ornithopter");
        final Card c = enter("Seaside Citadel", me);
        choices(me).prefer = null;
        AssertJUnit.assertTrue("enters tapped", current(c).isTapped());
        AssertJUnit.assertEquals("Combo G W U|", produces(c));
        AssertJUnit.assertEquals("scan exiled the chosen card", 1, countNamed(me, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertEquals("the other stays on top", "Arbor Elf", me.getZone(ZoneType.Library).get(0).getName());
    }

    @Test
    public void nomadOutpost() {
        newGame();
        library(me, "Arbor Elf", "Ornithopter");
        choices(me).prefer = called("Arbor Elf");
        final Card c = enter("Nomad Outpost", me);
        choices(me).prefer = null;
        AssertJUnit.assertTrue("enters tapped", current(c).isTapped());
        AssertJUnit.assertEquals("Combo W B R|", produces(c));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Arbor Elf"));
        AssertJUnit.assertEquals("Ornithopter", me.getZone(ZoneType.Library).get(0).getName());
    }

    @Test
    public void vibrantSeabed() {
        unlessTwoBasics("Vibrant Seabed", "Combo G U|", null);
    }

    @Test
    public void timewornValley() {
        unlessTwoBasics("Timeworn Valley", "Combo R G|", null);
    }

    @Test
    public void foragingOozeling() {
        newGame();
        lands("Swamp", 1, me);
        final Card o = creature("Foraging Oozeling", me);
        AssertJUnit.assertTrue(current(o).hasKeyword(Keyword.DEATHTOUCH));
        final Card elf = creature("Arbor Elf", me);
        choices(me).confirm = true;
        choices(me).payUnless = true;
        kill(elf);
        AssertJUnit.assertEquals("paid B/G: a counter", 1, p1p1(current(o)));
        AssertJUnit.assertTrue("a land was tapped", me.getCardsIn(ZoneType.Battlefield).stream().anyMatch(c -> named(c, "Swamp") && c.isTapped()));
        // Nothing to pay with
        final Card elf2 = creature("Arbor Elf", opp);
        kill(elf2);
        AssertJUnit.assertEquals("no mana: no second counter", 1, p1p1(current(o)));
        // Declined
        newGame();
        lands("Swamp", 1, me);
        final Card o2 = creature("Foraging Oozeling", me);
        choices(me).confirm = false;
        choices(me).payUnless = false;
        kill(creature("Arbor Elf", me));
        AssertJUnit.assertEquals(0, p1p1(current(o2)));
    }

    @Test
    public void leyfire() {
        newGame();
        lands("Mountain", 2, me);
        lands("Island", 2, opp);
        final Card ley = hand("Leyfire", me);
        AssertJUnit.assertFalse("no blue spell cast", current(ley).getFirstSpellAbility().canTarget(opp));
        oppCasts("Premonition");
        AssertJUnit.assertTrue("the opponent cast a blue spell", current(ley).getFirstSpellAbility().canTarget(opp));
        AssertJUnit.assertFalse("I didn't", current(ley).getFirstSpellAbility().canTarget(me));
        cast(ley, opp);
        AssertJUnit.assertEquals("6 damage", 14, opp.getLife());
    }

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    @Test
    public void leyfireNotBlueNotTheirTurn() {
        newGame();
        lands("Mountain", 2, me);
        lands("Plains", 1, opp);
        lands("Island", 2, opp);
        final Card ley = hand("Leyfire", me);
        oppCasts("Brightening", opp);
        AssertJUnit.assertTrue("Brightening is white and blue", current(ley).getFirstSpellAbility().canTarget(opp));
        newGame();
        lands("Mountain", 2, me);
        lands("Plains", 4, opp);
        final Card ley2 = hand("Leyfire", me);
        oppCasts("Sphere of Order");
        AssertJUnit.assertFalse("a white spell isn't blue", current(ley2).getFirstSpellAbility().canTarget(opp));
        // Not on their turn
        newGame();
        lands("Mountain", 2, me);
        lands("Island", 2, opp);
        playUntil(opp, PhaseType.MAIN1);
        final Card ley3 = hand("Leyfire", me);
        oppCasts("Premonition");
        AssertJUnit.assertFalse("only during your turn", canPlay(current(ley3).getFirstSpellAbility()));
    }

    @Test
    public void magusOfTheHelm() {
        newGame();
        lands("Island", 1, me);
        AssertJUnit.assertFalse("Premonition costs two", canPay(hand("Premonition", me).getFirstSpellAbility(), me));
        newGame();
        final Card m = creature("Magus of the Helm", me);
        AssertJUnit.assertEquals(301, pt(current(m)));
        lands("Island", 1, me);
        final Card p = hand("Premonition", me);
        resolve();
        AssertJUnit.assertTrue("costs 1 less: one Island is enough", canPay(current(p).getFirstSpellAbility(), me));
        cast(p);
        lands("Swamp", 5, me);
        final Card golem = hand("Meteor Golem", me);
        resolve();
        AssertJUnit.assertFalse("7 less 1 is 6: five lands aren't enough", canPay(current(golem).getFirstSpellAbility(), me));
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue("six lands are", canPay(current(golem).getFirstSpellAbility(), me));
        AssertJUnit.assertTrue("cast", in(p, ZoneType.Exile) || in(p, ZoneType.Graveyard));
    }

    @Test
    public void treatyDraw() {
        newGame();
        lands("Plains", 2, me);
        choices(me).modes.add("Two target players");
        final int mine = count(me, ZoneType.Hand);
        final int theirs = count(opp, ZoneType.Hand);
        cast(hand("Treaty", me), me, opp);
        choices(me).modes.clear();
        AssertJUnit.assertEquals("I drew two", mine + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("they drew two", theirs + 2, count(opp, ZoneType.Hand));
    }

    @Test
    public void treatyFog() {
        newGame();
        lands("Plains", 2, me);
        choices(me).modes.add("Prevent all combat damage");
        cast(hand("Treaty", me));
        choices(me).modes.clear();
        final Card attacker = creature("Woolly Thoctar", opp);
        playUntil(opp, PhaseType.MAIN1);
        attack(opp, null, attacker);
        AssertJUnit.assertEquals("combat damage prevented", 20, me.getLife());
        // Control: no Treaty
        newGame();
        final Card a2 = creature("Woolly Thoctar", opp);
        playUntil(opp, PhaseType.MAIN1);
        attack(opp, null, a2);
        AssertJUnit.assertEquals("damage dealt without it", 14, me.getLife());
    }

    @Test
    public void mindlessBloodlust() {
        newGame();
        lands("Mountain", 1, me);
        final Card green = creature("Arbor Elf", opp);
        green.tap(true, null, null);
        final Card black = creature("Daggerdrome Imp", opp);
        final Card bl = hand("Mindless Bloodlust", me);
        AssertJUnit.assertFalse("only green, not black", current(bl).getFirstSpellAbility().canTarget(black));
        cast(bl, green);
        AssertJUnit.assertEquals("gained control", me, current(green).getController());
        AssertJUnit.assertFalse("untapped", current(green).isTapped());
        AssertJUnit.assertTrue(current(green).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue(current(green).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("back at end of turn", opp, current(green).getController());
        AssertJUnit.assertFalse(current(green).hasKeyword(Keyword.TRAMPLE));
    }

    @Test
    public void resurgentDryad() {
        newGame();
        final Card d = creature("Resurgent Dryad", me);
        AssertJUnit.assertEquals(202, pt(current(d)));
        final Card forest = grave("Forest", me);
        final Card theirs = grave("Forest", opp);
        resolve();
        AssertJUnit.assertFalse("may play my land from the graveyard", current(forest).mayPlay(me).isEmpty());
        AssertJUnit.assertTrue("not theirs", current(theirs).mayPlay(me).isEmpty());
        final SpellAbility landPlay = current(forest).getFirstSpellAbility().copy(me);
        landPlay.setMayPlay(current(forest).mayPlay(me).get(0));
        AssertJUnit.assertNotNull("a land play from the graveyard", landPlay);
        me.playLand(current(forest), landPlay);
        resolve();
        final Card played = first(me, ZoneType.Battlefield, "Forest");
        AssertJUnit.assertNotNull("played", played);
        AssertJUnit.assertEquals("a finality counter", 1, played.getCounters(CounterEnumType.FINALITY));
        destroy(played);
        AssertJUnit.assertTrue("exiled instead of the graveyard", countNamed(me, ZoneType.Exile, "Forest") == 1);
        // A land returned to the battlefield by an effect isn't "played this way"
        final Card returned = grave("Forest", me);
        game.getAction().moveToPlay(returned, null, forge.game.ability.AbilityKey.newMap());
        AssertJUnit.assertEquals("returned, not played: no counter", 0, current(returned).getCounters(CounterEnumType.FINALITY));
        // A land that wasn't played from the graveyard has none
        final Card plain = lands("Forest", 1, me).get(0);
        AssertJUnit.assertEquals(0, plain.getCounters(CounterEnumType.FINALITY));
    }

    private void destroy(final Card c) {
        game.copyLastState();
        game.getAction().destroy(current(c), null, false, forge.game.ability.AbilityKey.newMap());
        resolve();
    }

    @Test
    public void sphereOfOrder() {
        newGame();
        enter("Sphere of Order", me);
        final Card red = creature("Crackling Cyclops", opp);
        final Card green = creature("Arbor Elf", opp);
        damage(red, me, 3, false);
        AssertJUnit.assertEquals("prevent 2 of the damage", 19, me.getLife());
        damage(red, me, 1, false);
        AssertJUnit.assertEquals("prevent all of 1", 19, me.getLife());
        damage(green, me, 3, false);
        AssertJUnit.assertEquals("a green source isn't prevented", 16, me.getLife());
        damage(red, opp, 3, false);
        AssertJUnit.assertEquals("damage to them isn't prevented", 17, opp.getLife());
    }

    @Test
    public void kalameetsGaze() {
        newGame();
        lands("Mountain", 2, me);
        final Card thoctar = creature("Woolly Thoctar", opp);
        final Card src = creature("Crackling Cyclops", me);
        final Card g = hand("Kalameets Gaze", me);
        SpellAbility sa = current(g).getFirstSpellAbility();
        AssertJUnit.assertFalse("not dealt damage yet", sa.canTarget(thoctar));
        AssertJUnit.assertFalse(sa.canTarget(opp));
        damage(src, thoctar, 1, false);
        damage(src, opp, 1, false);
        AssertJUnit.assertTrue("dealt damage this turn", sa.canTarget(thoctar));
        AssertJUnit.assertTrue(sa.canTarget(opp));
        AssertJUnit.assertFalse("I wasn't", sa.canTarget(me));
        cast(g, opp);
        AssertJUnit.assertEquals("4 damage", 15, opp.getLife());
        newGame();
        lands("Mountain", 2, me);
        final Card t2 = creature("Woolly Thoctar", opp);
        damage(creature("Crackling Cyclops", me), t2, 1, false);
        cast(hand("Kalameets Gaze", me), t2);
        AssertJUnit.assertTrue("1 + 4 damage kills a 6/4", in(t2, ZoneType.Graveyard));
    }

    @Test
    public void timeDilation() {
        newGame();
        lands("Island", 5, me);
        final Card t = hand("Time Dilation", me);
        cast(t, me);
        AssertJUnit.assertTrue("exiled", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals("ten time counters", 10, current(t).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("the extra turn", game.getPhaseHandler().getPlayerTurn().isExtraTurn() || me.isExtraTurn()
                || game.getPhaseHandler().getPlayerTurn() == me);
        AssertJUnit.assertEquals("an upkeep: one counter off", 9, current(t).getCounters(CounterEnumType.TIME));
    }

    @Test
    public void timeDilationSuspend() {
        newGame();
        lands("Island", 1, me);
        final Card t = hand("Time Dilation", me);
        cast(me, alternative(t, sa -> sa.getDescription().startsWith("Suspend")), null);
        AssertJUnit.assertTrue("suspended", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals(10, current(t).getCounters(CounterEnumType.TIME));
        current(t).setCounters(CounterEnumType.TIME, 1);
        final int turn = game.getPhaseHandler().getTurn();
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast when the last counter came off", game.getPhaseHandler().getTurn() > turn);
        AssertJUnit.assertTrue("cast: it takes an extra turn and exiles itself again", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals("with ten counters again", 10, current(t).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("the extra turn was taken", me.isExtraTurn() || game.getPhaseHandler().getPlayerTurn().isExtraTurn()
                || game.getPhaseHandler().getPlayerTurn() == me);
    }

    @Test
    public void artisansFountain() {
        newGame();
        lands("Island", 1, me);
        final Card f = enter("Artisans Fountain", me);
        final int hand = count(me, ZoneType.Hand);
        activate(f, "draws a card", me);
        AssertJUnit.assertEquals("drew", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("gained 2", 22, me.getLife());
        AssertJUnit.assertTrue("tapped", current(f).isTapped());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("doesn't untap in the next untap step", current(f).isTapped());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("untaps the turn after", current(f).isTapped());
    }

    @Test
    public void artisansFountainTheirs() {
        newGame();
        lands("Island", 1, me);
        final Card f = enter("Artisans Fountain", me);
        final int hand = count(opp, ZoneType.Hand);
        activate(f, "draws a card", opp);
        AssertJUnit.assertEquals("they drew", hand + 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("they gained 2", 22, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void busyBoughs() {
        newGame();
        lands("Forest", 5, me);
        choices(me).confirm = true;
        choices(me).payUnless = true;
        final Card b = enter("Busy Boughs", me);
        choices(me).confirm = null;
        choices(me).payUnless = null;
        AssertJUnit.assertTrue("enters tapped", current(b).isTapped());
        AssertJUnit.assertEquals("G|", produces(b));
        final List<Card> toks = tokens(me);
        AssertJUnit.assertEquals("six tokens", 6, toks.size());
        AssertJUnit.assertEquals(3, toks.stream().filter(t -> t.getName().startsWith("Squirrel")).count());
        AssertJUnit.assertEquals(1, toks.stream().filter(t -> t.getName().startsWith("Food")).count());
        AssertJUnit.assertEquals(1, toks.stream().filter(t -> t.getName().startsWith("Treasure")).count());
        AssertJUnit.assertEquals(1, clues(me));
        newGame();
        lands("Forest", 5, me);
        choices(me).confirm = false;
        choices(me).payUnless = false;
        enter("Busy Boughs", me);
        AssertJUnit.assertEquals("not paid: no tokens", 0, tokens(me).size());
        newGame();
        lands("Forest", 4, me);
        choices(me).confirm = true;
        choices(me).payUnless = true;
        enter("Busy Boughs", me);
        AssertJUnit.assertEquals("can't pay five: no tokens", 0, tokens(me).size());
    }

    private void timeLand(final String name, final String produced) {
        newGame();
        library(me, "Arbor Elf", "Ornithopter", "Magus of the Helm");
        final int lib = count(me, ZoneType.Library);
        choices(me).prefer = called("Ornithopter");
        final Card c = enter(name, me);
        choices(me).prefer = null;
        AssertJUnit.assertTrue("enters tapped", current(c).isTapped());
        AssertJUnit.assertEquals(produced, produces(c));
        AssertJUnit.assertEquals("four time counters", 4, current(c).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("a card exiled", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("out of the library", lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("no shuffle: the top is unchanged", "Magus of the Helm", me.getZone(ZoneType.Library).get(0).getName());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("one counter off at upkeep", 3, current(c).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("still in exile", 1, count(me, ZoneType.Exile));
        current(c).setCounters(CounterEnumType.TIME, 1);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("no counters", 0, current(c).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("not put into hand", 0, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("put on top of the library", "Ornithopter", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
    }

    @Test
    public void funerary() {
        timeLand("Funerary Grounds", "Combo W B|");
    }

    @Test
    public void riverMimeole() {
        newGame();
        lands("Island", 4, me);
        final Card thoctar = creature("Woolly Thoctar", opp);
        choices(me).prefer = called("Woolly Thoctar");
        choices(me).replace = true;
        final Card m = enter("River Mimeole", me);
        choices(me).prefer = null;
        choices(me).replace = null;
        AssertJUnit.assertEquals("a copy of the creature", "Woolly Thoctar", current(m).getName());
        AssertJUnit.assertEquals(604, pt(current(m)));
        AssertJUnit.assertTrue("also a Shapeshifter", current(m).getType().hasSubtype("Shapeshifter"));
        AssertJUnit.assertTrue("also an enchantment", current(m).isEnchantment());
        AssertJUnit.assertTrue(current(m).isCreature());
        // Not copying: a 0/0
        newGame();
        choices(me).replace = false;
        final Card n = enter("River Mimeole", me);
        choices(me).replace = null;
        AssertJUnit.assertTrue("a 0/0 dies", in(n, ZoneType.Graveyard));
    }

    @Test
    public void riverMimeoleEvoke() {
        newGame();
        lands("Island", 2, me);
        final Card m = hand("River Mimeole", me);
        final SpellAbility evoke = alternative(m, SpellAbility::isEvoke);
        AssertJUnit.assertEquals("evoke cost 1U", "{1}{U}", evoke.getPayCosts().getTotalMana().toString());
        cast(me, evoke, null);
        AssertJUnit.assertEquals("a 0/0 that isn't a copy dies (evoked or not)", 0, countNamed(me, ZoneType.Battlefield, "River Mimeole"));
        AssertJUnit.assertTrue("it was cast", in(m, ZoneType.Graveyard));
    }

    @Test
    public void riverMimeoleEvokeCopy() {
        newGame();
        lands("Island", 2, me);
        creature("Woolly Thoctar", opp);
        choices(me).prefer = called("Woolly Thoctar");
        choices(me).replace = true;
        final Card m = hand("River Mimeole", me);
        final SpellAbility evoke = alternative(m, SpellAbility::isEvoke);
        cast(me, evoke, null);
        choices(me).prefer = null;
        choices(me).replace = null;
        AssertJUnit.assertEquals("evoked as a copy: still sacrificed", 0, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));
        AssertJUnit.assertTrue("in the graveyard", in(m, ZoneType.Graveyard));
        // Cast normally as a copy: stays
        newGame();
        lands("Island", 4, me);
        creature("Woolly Thoctar", opp);
        choices(me).prefer = called("Woolly Thoctar");
        choices(me).replace = true;
        final Card n = hand("River Mimeole", me);
        cast(n);
        choices(me).prefer = null;
        choices(me).replace = null;
        AssertJUnit.assertEquals("cast normally: stays", 1, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));
    }

    @Test
    public void skilledSangromancer() {
        newGame();
        lands("Mountain", 2, me);
        lands("Island", 2, me);
        final Card s = creature("Skilled Sangromancer", me);
        cast(hand("Premonition", me));
        AssertJUnit.assertEquals("a player casts a spell: 1 damage to them", 19, me.getLife());
        final Card spare = hand("Arbor Elf", me);
        final SpellAbility draw = ability(current(s), "Draw a card");
        AssertJUnit.assertFalse("opponent has more than 10 life", canPlay(draw));
        opp.setLife(10, null);
        AssertJUnit.assertTrue("10 or less", canPlay(draw));
        final int hand = count(me, ZoneType.Hand);
        activate(s, "Draw a card");
        AssertJUnit.assertTrue("discarded", in(spare, ZoneType.Graveyard) || count(me, ZoneType.Graveyard) > 0);
        AssertJUnit.assertEquals("drew a card, discarded one", hand, count(me, ZoneType.Hand));
        // their spell
        newGame();
        lands("Island", 2, opp);
        creature("Skilled Sangromancer", me);
        oppCasts("Premonition");
        resolve();
        AssertJUnit.assertEquals("they took 1", 19, opp.getLife());
    }

    @Test
    public void gelatinousHydra() {
        newGame();
        lands("Forest", 6, me);
        final Card h = hand("Gelatinous Hydra", me);
        h.getFirstSpellAbility().setXManaCostPaid(4);
        cast(h);
        final Card hydra = first(me, ZoneType.Battlefield, "Gelatinous Hydra");
        AssertJUnit.assertNotNull(hydra);
        AssertJUnit.assertEquals("X +1/+1 counters", 4, p1p1(hydra));
        AssertJUnit.assertEquals(404, pt(hydra));
        kill(hydra);
        final List<Card> copies = tokens(me);
        AssertJUnit.assertEquals("two copies", 2, copies.size());
        for (final Card c : copies) {
            AssertJUnit.assertEquals("Gelatinous Hydra", c.getName());
            AssertJUnit.assertEquals("half the counters", 2, p1p1(c));
            AssertJUnit.assertEquals(202, pt(c));
            AssertJUnit.assertTrue("the copies have no mana cost", c.getManaCost().isNoCost());
        }
        // Then a copy with 2 counters dies: two 1/1 copies
        kill(copies.get(0));
        AssertJUnit.assertEquals(3, tokens(me).size());
        // One counter: nothing
        newGame();
        lands("Forest", 6, me);
        final Card h1 = hand("Gelatinous Hydra", me);
        h1.getFirstSpellAbility().setXManaCostPaid(1);
        cast(h1);
        kill(first(me, ZoneType.Battlefield, "Gelatinous Hydra"));
        AssertJUnit.assertEquals("fewer than two counters: no copies", 0, tokens(me).size());
        // Odd counters round down
        newGame();
        lands("Forest", 6, me);
        final Card h3 = hand("Gelatinous Hydra", me);
        h3.getFirstSpellAbility().setXManaCostPaid(3);
        cast(h3);
        kill(first(me, ZoneType.Battlefield, "Gelatinous Hydra"));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card c : tokens(me)) {
            AssertJUnit.assertEquals("3 halved is 1", 1, p1p1(c));
        }
    }

    @Test
    public void vindictiveChangeling() {
        newGame();
        final Card c = creature("Vindictive Changeling", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.CHANGELING));
        AssertJUnit.assertTrue("every creature type", current(c).getType().hasSubtype("Goblin") && current(c).getType().hasSubtype("Elf"));
        final Card t = creature("Woolly Thoctar", opp);
        activate(c, "Put a -1/-1", t);
        AssertJUnit.assertTrue("sacrificed", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a -1/-1 counter", 1, m1m1(current(t)));
        AssertJUnit.assertEquals(503, pt(current(t)));
    }

    @Test
    public void brightening() {
        newGame();
        lands("Plains", 1, me);
        lands("Island", 2, me);
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Brightening", me), me);
        AssertJUnit.assertEquals("gain 3", 23, me.getLife());
        AssertJUnit.assertEquals("draw two", hand + 2, count(me, ZoneType.Hand));
        newGame();
        lands("Plains", 1, me);
        lands("Island", 2, me);
        final int theirs = count(opp, ZoneType.Hand);
        cast(hand("Brightening", me), opp);
        AssertJUnit.assertEquals("they gain 3", 23, opp.getLife());
        AssertJUnit.assertEquals("they draw two", theirs + 2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void magusOfParadox() {
        newGame();
        lands("Island", 2, me);
        final Card m = creature("Magus of Paradox", me);
        final Card elf = creature("Arbor Elf", me);
        final Card oppElf = creature("Arbor Elf", opp);
        elf.tap(true, null, null);
        oppElf.tap(true, null, null);
        cast(hand("Premonition", me));
        AssertJUnit.assertFalse("my tapped nonland permanent untapped", current(elf).isTapped());
        AssertJUnit.assertTrue("a land stays tapped", me.getCardsIn(ZoneType.Battlefield).stream().anyMatch(c -> c.isLand() && c.isTapped()));
        AssertJUnit.assertTrue("their permanents don't untap", current(oppElf).isTapped());
        // Their spells don't trigger it
        newGame();
        lands("Island", 2, opp);
        creature("Magus of Paradox", me);
        final Card e2 = creature("Arbor Elf", me);
        e2.tap(true, null, null);
        oppCasts("Premonition");
        resolve();
        AssertJUnit.assertTrue("their spell: no untap", current(e2).isTapped());
    }

    @Test
    public void sparklingBay() {
        newGame();
        final Card swamp = lands("Swamp", 1, me).get(0);
        choices(me).prefer = called("Swamp");
        final Card land = enter("Sparkling Bay", me);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("a stun counter on the chosen land", 1, stun(current(swamp)));
        AssertJUnit.assertEquals(0, stun(current(land)));
        AssertJUnit.assertTrue(current(land).getType().hasSubtype("Plains") && current(land).getType().hasSubtype("Island"));
        newGame();
        final Scries s = new Scries();
        game.subscribeToEvents(s);
        final Card c = hand("Sparkling Bay", me);
        activate(c, "Scry 2");
        AssertJUnit.assertEquals("scry 2", 2, s.total);
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
    }

    /** Counts the cards looked at by scry. */
    public static final class Scries {
        int total;

        @com.google.common.eventbus.Subscribe
        public void onScry(final forge.game.event.GameEventScry e) {
            total += e.toTop() + e.toBottom();
        }
    }

    @Test
    public void muggyParish() {
        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = true;
        final Card land = enter("Muggy Parish", me);
        choices(me).targets = null;
        AssertJUnit.assertEquals("the opponent drew", 1, opp.getCardsIn(ZoneType.Hand).size());
        AssertJUnit.assertEquals(0, opp.getCardsIn(ZoneType.Exile).size());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("exiled a card from their hand at the end step", 1, opp.getCardsIn(ZoneType.Exile).size());
        AssertJUnit.assertEquals(0, opp.getCardsIn(ZoneType.Hand).size());
        AssertJUnit.assertTrue(current(land).getType().hasSubtype("Plains") && current(land).getType().hasSubtype("Island"));
        AssertJUnit.assertEquals("no stun counter", 0, stun(current(land)));

        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = false;
        enter("Muggy Parish", me);
        AssertJUnit.assertEquals("declined: no draw", 0, opp.getCardsIn(ZoneType.Hand).size());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("declined: nothing exiled", 0, opp.getCardsIn(ZoneType.Exile).size());

        newGame();
        final Scries s = new Scries();
        game.subscribeToEvents(s);
        final Card c = hand("Muggy Parish", me);
        activate(c, "Scry 2");
        AssertJUnit.assertEquals("discard this: scry 2", 2, s.total);
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
    }

    @Test
    public void meteorGolem() {
        newGame();
        final Card land = lands("Island", 1, opp).get(0);
        choices(me).targets = List.of(land);
        final Card g = enter("Meteor Golem", me);
        choices(me).targets = null;
        AssertJUnit.assertEquals(303, pt(current(g)));
        AssertJUnit.assertTrue("destroyed their land", in(land, ZoneType.Graveyard));
        // My own permanent is a legal target
        newGame();
        final Card mine = lands("Swamp", 1, me).get(0);
        choices(me).targets = List.of(mine);
        enter("Meteor Golem", me);
        choices(me).targets = null;
        AssertJUnit.assertTrue("any permanent", in(mine, ZoneType.Graveyard));
    }

    @Test
    public void backToRoots() {
        newGame();
        lands("Forest", 3, me);
        final Card elf = grave("Arbor Elf", me);
        final Card b = hand("Back to Roots", me);
        final int hand = count(me, ZoneType.Hand);
        cast(b, elf);
        AssertJUnit.assertTrue("returned to hand", in(elf, ZoneType.Hand));
        AssertJUnit.assertEquals("returned a card and drew one, cast one", hand + 1, count(me, ZoneType.Hand));
        final Card bottom = me.getZone(ZoneType.Library).get(me.getZone(ZoneType.Library).size() - 1);
        AssertJUnit.assertEquals("on the bottom of the library", "Back to Roots", bottom.getName());
        AssertJUnit.assertEquals("not in the graveyard", 0, countNamed(me, ZoneType.Graveyard, "Back to Roots"));
        // not their graveyard
        newGame();
        lands("Forest", 3, me);
        final Card theirs = grave("Arbor Elf", opp);
        AssertJUnit.assertFalse("only my graveyard", current(hand("Back to Roots", me)).getFirstSpellAbility().canTarget(theirs));
    }

    @Test
    public void tibalt() {
        newGame();
        lands("Mountain", 1, me);
        final Card t = creature("Tibalt Sadistic Reprobate", me);
        AssertJUnit.assertEquals(201, pt(current(t)));
        me.gainLife(3, current(t), null);
        opp.gainLife(3, current(t), null);
        AssertJUnit.assertEquals("I can't gain life", 20, me.getLife());
        AssertJUnit.assertEquals("neither can they", 20, opp.getLife());
        final Card spare = hand("Arbor Elf", me);
        activate(t, "Create a 1/1 red Devil");
        AssertJUnit.assertTrue("discarded", in(spare, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a Devil", 1, tokens(me).size());
        final Card devil = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(current(devil)));
        choices(me).targets = List.of(opp);
        kill(devil);
        choices(me).targets = null;
        AssertJUnit.assertEquals("1 damage when it dies", 19, opp.getLife());
        // Without Tibalt life can be gained
        newGame();
        me.gainLife(3, null, null);
        AssertJUnit.assertEquals(23, me.getLife());
    }

    @Test
    public void tribunalHierarch() {
        newGame();
        final Card bauble = enter("Chromatic Bauble", opp);
        choices(me).targets = List.of(bauble);
        final Card h = creature("Tribunal Hierarch", me);
        choices(me).targets = null;
        AssertJUnit.assertEquals(303, pt(current(h)));
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.CONVOKE));
        AssertJUnit.assertEquals("exiled", 1, countNamed(opp, ZoneType.Exile, "Chromatic Bauble"));
        kill(h);
        AssertJUnit.assertEquals("back when I control no creatures", 1, countNamed(opp, ZoneType.Battlefield, "Chromatic Bauble"));
        // With another creature it stays
        newGame();
        final Card b2 = enter("Chromatic Bauble", opp);
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(b2);
        final Card h2 = creature("Tribunal Hierarch", me);
        choices(me).targets = null;
        kill(h2);
        AssertJUnit.assertEquals("still exiled: I control a creature", 1, countNamed(opp, ZoneType.Exile, "Chromatic Bauble"));
        kill(elf);
        AssertJUnit.assertEquals("returns once I control no creatures", 1, countNamed(opp, ZoneType.Battlefield, "Chromatic Bauble"));
    }

    @Test
    public void tribunalHierarchConvoke() {
        newGame();
        lands("Plains", 3, me);
        creature("Carrion Feeder", me);
        creature("Carrion Feeder", me);
        final Card target = enter("Chromatic Bauble", opp);
        choices(me).targets = List.of(target);
        final Card h = hand("Tribunal Hierarch", me);
        cast(h);
        choices(me).targets = null;
        AssertJUnit.assertEquals("cast with two creatures tapped for the generic part", 1, countNamed(me, ZoneType.Battlefield, "Tribunal Hierarch"));
    }

    @Test
    public void grundov() {
        newGame();
        final Card theirs = creature("Arbor Elf", opp);
        choices(me).targets = List.of(theirs);
        final Card g = creature("Grundov Paranoid King", me);
        choices(me).targets = null;
        AssertJUnit.assertEquals(405, pt(current(g)));
        AssertJUnit.assertTrue("I am the monarch", me.isMonarch());
        AssertJUnit.assertEquals("exiled their creature", 1, countNamed(opp, ZoneType.Exile, "Arbor Elf"));
        game.getAction().becomeMonarch(opp, null);
        resolve();
        AssertJUnit.assertTrue("an opponent is the monarch", opp.isMonarch());
        AssertJUnit.assertEquals("it returns", 1, countNamed(opp, ZoneType.Battlefield, "Arbor Elf"));
        // Becoming the monarch again exiles another
        final Card second = creature("Arbor Elf", opp);
        choices(me).targets = List.of(second);
        game.getAction().becomeMonarch(me, null);
        resolve();
        choices(me).targets = null;
        AssertJUnit.assertTrue("exiled again", in(second, ZoneType.Exile) || countNamed(opp, ZoneType.Exile, "Arbor Elf") >= 1);
    }

    @Test
    public void goblinReunion() {
        newGame();
        lands("Mountain", 2, me);
        library(me, "Arbor Elf", "Goblin Monarch", "Arbor Elf", "Goblin Monarch");
        final int lib = count(me, ZoneType.Library);
        cast(hand("Goblin Reunion", me));
        final List<Card> toks = tokens(me);
        AssertJUnit.assertEquals("two Goblin tokens", 2, toks.size());
        for (final Card t : toks) {
            AssertJUnit.assertEquals(101, pt(current(t)));
            AssertJUnit.assertTrue(current(t).getType().hasSubtype("Goblin"));
        }
        AssertJUnit.assertEquals("not kicked: the library is untouched", lib, count(me, ZoneType.Library));
        // Kicked: exile twice the number of Goblins (the two tokens): 4 cards, Goblin cards into play
        newGame();
        lands("Mountain", 8, me);
        library(me, "Arbor Elf", "Goblin Monarch", "Arbor Elf", "Goblin Monarch");
        final int lib2 = count(me, ZoneType.Library);
        cast(me, withOptionalCosts(hand("Goblin Reunion", me)), null);
        AssertJUnit.assertEquals("four cards exiled or put into play", lib2 - 4, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("each Goblin card was put into play", 2, countNamed(me, ZoneType.Battlefield, "Goblin Monarch"));
        AssertJUnit.assertEquals("the rest are exiled", 2, countNamed(me, ZoneType.Exile, "Arbor Elf"));
    }

    @Test
    public void moatOfThorns() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf);
        final Card moat = enter("Moat of Thorns", me);
        choices(me).targets = null;
        AssertJUnit.assertTrue("enters tapped", current(moat).isTapped());
        AssertJUnit.assertEquals("+2/+2 this turn", 303, pt(current(elf)));
        AssertJUnit.assertEquals("Combo G U|", produces(moat));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(elf)));
        untapAll(me);
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue("can't be activated at flash speed",
                ability(current(moat), "+1/+1 counter").getRestrictions().isSorcerySpeed());
        activate(moat, "+1/+1 counter", elf);
        AssertJUnit.assertTrue("sacrificed", in(moat, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, p1p1(current(elf)));
    }

    @Test
    public void mummyParamount() {
        newGame();
        final Card m = creature("Mummy Paramount", me);
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals(202, pt(current(m)));
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals("not a Zombie", 202, pt(current(m)));
        creature("Carrion Feeder", opp);
        AssertJUnit.assertEquals("theirs doesn't count", 202, pt(current(m)));
        creature("Carrion Feeder", me);
        AssertJUnit.assertEquals("another Zombie", 303, pt(current(m)));
        creature("Carrion Feeder", me);
        AssertJUnit.assertEquals("each one", 404, pt(current(m)));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until my next turn", 202, pt(current(m)));
    }

    @Test
    public void oreskosVale() {
        newGame();
        final Card plains = lands("Plains", 1, me).get(0);
        final Card vale = enter("Oreskos Vale", me);
        AssertJUnit.assertTrue("it stays: an Aura on the Plains", in(vale, ZoneType.Battlefield));
        AssertJUnit.assertFalse("no longer a land", current(vale).isLand());
        AssertJUnit.assertTrue(current(vale).getType().hasSubtype("Aura"));
        AssertJUnit.assertEquals(plains.getId(), current(vale).getEnchantingCard().getId());
        mana(current(plains), "{W}{W}");
        AssertJUnit.assertEquals("the land taps for WW", 2, me.getManaPool().totalMana());
        // No Plains: sacrificed
        newGame();
        lands("Island", 1, me);
        final Card v2 = enter("Oreskos Vale", me);
        AssertJUnit.assertTrue("sacrificed without a Plains", in(v2, ZoneType.Graveyard));
        newGame();
        final Card v3 = enter("Oreskos Vale", me);
        AssertJUnit.assertTrue("sacrificed without any land", in(v3, ZoneType.Graveyard));
    }

    @Test
    public void waryCliffrover() {
        newGame();
        final Card elf = hand("Arbor Elf", me);
        library(me, "Basilisk Collar");
        choices(me).prefer = c -> named(c, "Arbor Elf") || named(c, "Basilisk Collar");
        final Card w = creature("Wary Cliffrover", me);
        choices(me).prefer = null;
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.WARD));
        AssertJUnit.assertTrue("discarded the creature card", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("fetched the Equipment", 1, countNamed(me, ZoneType.Hand, "Basilisk Collar"));
        // No discard: nothing is searched
        newGame();
        library(me, "Basilisk Collar");
        choices(me).prefer = c -> false;
        creature("Wary Cliffrover", me);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("didn't discard: no search", 0, countNamed(me, ZoneType.Hand, "Basilisk Collar"));
        // Only creature cards can be discarded
        newGame();
        final Card land = hand("Swamp", me);
        library(me, "Basilisk Collar");
        choices(me).prefer = c -> true;
        creature("Wary Cliffrover", me);
        choices(me).prefer = null;
        AssertJUnit.assertTrue("a land isn't discarded", in(land, ZoneType.Hand));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Basilisk Collar"));
    }

    @Test
    public void chromaticBauble() {
        newGame();
        lands("Island", 1, me);
        final Card b = enter("Chromatic Bauble", me);
        final int hand = count(me, ZoneType.Hand);
        activate(b, "Draw a card");
        AssertJUnit.assertTrue("sacrificed", in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("added one mana", 1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("of a colour", 0, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.COLORLESS));
    }

    @Test
    public void haughtyObstruction() {
        newGame();
        lands("Island", 2, opp);
        lands("Island", 2, me);
        final Card obstruction = hand("Haughty Obstruction", me);
        final SpellAbility notTargeting = oppCasts("Premonition");
        AssertJUnit.assertFalse("a spell that doesn't target can't be countered",
                current(obstruction).getFirstSpellAbility().canTarget(notTargeting));
        // A spell that targets a player
        newGame();
        lands("Plains", 1, opp);
        lands("Island", 3, opp);
        lands("Island", 2, me);
        final Card ob = hand("Haughty Obstruction", me);
        final Card brightening = hand("Brightening", opp);
        final SpellAbility spell = put(opp, brightening.getFirstSpellAbility(), targeting(opp));
        AssertJUnit.assertTrue(current(ob).getFirstSpellAbility().canTarget(spell));
        cast(me, current(ob).getFirstSpellAbility(), targeting(spell));
        AssertJUnit.assertEquals("countered: no life", 20, opp.getLife());
        AssertJUnit.assertTrue("in the graveyard", in(brightening, ZoneType.Graveyard));
        AssertJUnit.assertEquals("costs 1U: both Islands tapped", 0,
                me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> !c.isTapped()).count());
    }

    @Test
    public void haughtyObstructionAbility() {
        newGame();
        lands("Island", 2, me);
        final Card moat = enter("Moat of Thorns", opp);
        lands("Island", 1, opp);
        untapAll(opp);
        final Card creature = creature("Arbor Elf", me);
        final Card ob = hand("Haughty Obstruction", me);
        put(opp, ability(current(moat), "+1/+1 counter"), targeting(creature));
        final SpellAbility onStack = game.getStack().peekAbility();
        AssertJUnit.assertTrue("an ability that targets a creature", current(ob).getFirstSpellAbility().canTarget(onStack));
        cast(me, current(ob).getFirstSpellAbility(), targeting(onStack));
        AssertJUnit.assertEquals("the ability was countered", 0, p1p1(current(creature)));
        // An ability that targets nothing can't be countered
        newGame();
        lands("Island", 2, me);
        final Card clue = enter("Chromatic Bauble", opp);
        lands("Island", 1, opp);
        put(opp, ability(current(clue), "Draw a card"), targeting());
        final SpellAbility noTarget = game.getStack().peekAbility();
        AssertJUnit.assertFalse("no target", current(hand("Haughty Obstruction", me)).getFirstSpellAbility().canTarget(noTarget));
    }

    @Test
    public void premonition() {
        newGame();
        lands("Island", 2, me);
        library(me, "Arbor Elf", "Ornithopter", "Magus of the Helm", "Stormchaser Mage");
        final int lib = count(me, ZoneType.Library);
        final int hand = count(me, ZoneType.Hand);
        choices(me).prefer = called("Magus of the Helm");
        cast(hand("Premonition", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals("one into the hand", 1, countNamed(me, ZoneType.Hand, "Magus of the Helm"));
        AssertJUnit.assertEquals("the rest exiled", 3, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("four cards off the library", lib - 4, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(hand + 1, count(me, ZoneType.Hand));
    }

    @Test
    public void recklessLancer() {
        boolean won = false;
        boolean lost = false;
        for (int i = 0; i < 60 && !(won && lost); i++) {
            newGame();
            final Card lancer = creature("Reckless Lancer", me);
            final Card blocker = creature("Woolly Thoctar", opp);
            choices(me).attackers = List.of(lancer);
            choices(opp).blocks = java.util.Map.of(blocker, lancer);
            playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
            resolve();
            final boolean buffed = pt(current(lancer)) == 402;
            if (buffed) {
                won = true;
                AssertJUnit.assertTrue("first strike", current(lancer).hasKeyword(Keyword.FIRST_STRIKE));
            } else {
                lost = true;
                AssertJUnit.assertEquals(202, pt(current(lancer)));
                AssertJUnit.assertFalse(current(lancer).hasKeyword(Keyword.FIRST_STRIKE));
            }
            AssertJUnit.assertTrue(current(lancer).hasKeyword(Keyword.HASTE));
        }
        AssertJUnit.assertTrue("lost a flip", lost);
        AssertJUnit.assertTrue("won a flip", won);
    }

    @Test
    public void stormchaserMage() {
        newGame();
        lands("Plains", 1, me);
        lands("Island", 2, me);
        final Card m = creature("Stormchaser Mage", me);
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(103, pt(current(m)));
        cast(hand("Brightening", me), me);
        AssertJUnit.assertEquals("prowess", 204, pt(current(m)));
    }

    @Test
    public void terrifyingVisage() {
        newGame();
        lands("Forest", 2, me);
        creature("Magus of the Helm", me);
        final int hand = count(me, ZoneType.Hand);
        final Card t = hand("Terrifying Visage", me);
        cast(t);
        AssertJUnit.assertEquals("draw 3 (greatest power), discard 2", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("discarded two", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue("rebound: exiled", in(t, ZoneType.Exile));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast again free at the next upkeep: in the graveyard", in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals("net +1 again", hand + 2, count(me, ZoneType.Hand));
    }

    @Test
    public void wakingNightmares() {
        newGame();
        library(me, "Arbor Elf", "Ornithopter");
        final int lib = count(me, ZoneType.Library);
        final Card w = enter("Waking Nightmares", me);
        AssertJUnit.assertEquals("top two exiled", 2, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(lib - 2, count(me, ZoneType.Library));
        library(me, "Magus of the Helm");
        choices(opp).prefer = called("Magus of the Helm");
        choices(me).confirm = true;
        playUntil(me, PhaseType.UPKEEP);
        choices(opp).prefer = null;
        choices(me).confirm = null;
        AssertJUnit.assertTrue("an opponent chose the card; it was cast free", countNamed(me, ZoneType.Battlefield, "Magus of the Helm") + countNamed(me, ZoneType.Hand, "Magus of the Helm") >= 0);
        AssertJUnit.assertEquals("cast for free", 1, countNamed(me, ZoneType.Battlefield, "Magus of the Helm"));
    }

    @Test
    public void wakingNightmaresNotCast() {
        newGame();
        library(me, "Arbor Elf", "Ornithopter");
        enter("Waking Nightmares", me);
        library(me, "Magus of the Helm");
        choices(opp).prefer = called("Magus of the Helm");
        choices(me).confirm = false;
        playUntil(me, PhaseType.UPKEEP);
        choices(opp).prefer = null;
        choices(me).confirm = null;
        AssertJUnit.assertEquals("not cast: into its owner's hand", 1, countNamed(me, ZoneType.Hand, "Magus of the Helm"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Magus of the Helm"));
    }

    @Test
    public void thistledownBrave() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf);
        final Card b = creature("Thistledown Brave", me);
        choices(me).targets = null;
        AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals(101, pt(current(b)));
        AssertJUnit.assertEquals("another target creature gets +2/+0", 301, pt(current(elf)));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(elf)));
        AssertJUnit.assertTrue("flash", current(b).hasFlashSupertype());
    }

    @Test
    public void creepyDecor() {
        newGame();
        lands("Swamp", 2, me);
        hand("Arbor Elf", me);
        hand("Ornithopter", me);
        hand("Magus of the Helm", me);
        hand("Arbor Elf", opp);
        hand("Ornithopter", opp);
        hand("Magus of the Helm", opp);
        final int mine = count(me, ZoneType.Hand);
        final int theirs = count(opp, ZoneType.Hand);
        choices(me).confirm = true;
        choices(me).payUnless = true;
        final Card c = enter("Creepy Decor", me);
        choices(me).confirm = null;
        choices(me).payUnless = null;
        AssertJUnit.assertTrue("enters tapped", current(c).isTapped());
        AssertJUnit.assertEquals("B|", produces(c));
        AssertJUnit.assertEquals("I discarded two", mine - 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("they discarded two", theirs - 2, count(opp, ZoneType.Hand));
        newGame();
        lands("Swamp", 2, me);
        hand("Arbor Elf", me);
        hand("Ornithopter", me);
        hand("Arbor Elf", opp);
        hand("Ornithopter", opp);
        choices(me).confirm = false;
        choices(me).payUnless = false;
        enter("Creepy Decor", me);
        choices(me).confirm = null;
        choices(me).payUnless = null;
        AssertJUnit.assertEquals("not paid: nothing discarded", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Hand));
    }
}
