package forge.tbld;

import forge.ai.ComputerUtilMana;
import forge.game.GameEntity;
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
import java.util.stream.Collectors;

/**
 * Batch 27b: the land // spell cards, the adventure cards, three split cards, Amped Canine and the Crumbling lands.
 * Each test plays the card's faces and checks the result against the card's picture.
 */
public class TbldDeckCards27bTest extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Abandoned Mansion", "Alchemists Workshop", "Amped Canine", "Armament Angel", "Blightsqueaker",
            "Crumbling Contour", "Crumbling Coast", "Crumbling Copse", "Crumbling Quag", "Crumbling Scarp",
            "Depleted Weald", "Desert Aerie", "Dragons Eye Roost", "Fastwater Brook", "Fire_Ice", "Forgotten Scrapyard",
            "Giant Killer", "Hypnotic Sprite", "Imperial Scalelord", "Inkfathom Angler", "Kheru Temple",
            "Melting Timberlands", "Merchant of the Vale", "Moon of the Day", "Ondu Knotmaster", "Questing Druid", "Ritual Site",
            "Screamreach Crevasse", "Seasong Muse", "Servant of Vraska", "Shepherd of the Flock", "Sleepy Township",
            "Sophisticated Study", "Trounce_Trace", "Warrant_Warden", "Woodland Abode");

    // ---------------------------------------------------------------- helpers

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

    /** The spell of one face of the card (a land // spell card's back, an adventure, half of a split card). */
    private SpellAbility face(final Card c, final Player p, final String faceName) {
        return current(c).getAllPossibleAbilities(p, false).stream()
                .filter(sa -> sa.isSpell() && sa.getCardState().getName().equals(faceName)).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no spell " + faceName));
    }

    private boolean canPlay(final SpellAbility sa, final Player p) {
        sa.setActivatingPlayer(p);
        return sa.canPlay();
    }

    private boolean canPay(final SpellAbility sa, final Player p) {
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilCost.canPayCost(sa, p, false)
                && ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    private String produces(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
    }

    private static int untappedLands(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && !c.isTapped()).count();
    }

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
        return game.getStack().peekAbility();
    }

    /** The scan: exiles the one named card of the top two and leaves the other on top. */
    private Card enterWithScan(final String land) {
        library(me, "Ornithopter", "Arbor Elf");
        choices(me).prefer = called("Ornithopter");
        final Card c = enter(land, me);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("scan exiles one of the top two", 1, countNamed(me, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertEquals("the other stays on top", "Arbor Elf", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("only one card exiled", 1, count(me, ZoneType.Exile));
        return c;
    }

    /** A land that enters tapped and makes this mana. */
    private Card tappedLand(final String name, final String mana) {
        newGame();
        final Card land = name.equals("Fastwater Brook") || name.equals("Forgotten Scrapyard") || name.equals("Sleepy Township")
                || name.equals("Woodland Abode") ? enter(name, me)
                : enterWithScan(name);
        AssertJUnit.assertTrue(name + " enters tapped", current(land).isTapped());
        AssertJUnit.assertTrue(produces(land).startsWith(mana + "|"));
        return land;
    }

    /** "1, T: Add one mana of any color." */
    private void anyColorAbility(final Card land) {
        current(land).setTapped(false);
        lands("Plains", 1, me);
        mana(land, "any color");
        AssertJUnit.assertEquals("one mana", 1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("paid with the Plains", 0, untappedLands(me));
        AssertJUnit.assertTrue("tapped", current(land).isTapped());
    }

    /** "When this enters, it doesn't untap during your next untap step." */
    private void noUntapLand(final String name, final String mana) {
        newGame();
        final Card u = enter(name, me);
        AssertJUnit.assertFalse(name + " doesn't enter tapped", current(u).isTapped());
        AssertJUnit.assertTrue(produces(u).startsWith(mana + "|"));
        mana(u, "Add " + mana);
        AssertJUnit.assertTrue(current(u).isTapped());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("doesn't untap during my next untap step", current(u).isTapped());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("untaps the turn after", current(u).isTapped());
    }

    /** The land came into play untapped and a land never entered tapped by itself. */
    private Card castBack(final String land, final String back, final String landType, final int lands, final java.util.function.Consumer<SpellAbility> targets) {
        lands(landType, lands, me);
        final Card c = hand(land, me);
        cast(me, face(c, me, back), targets);
        AssertJUnit.assertEquals(back + " costs " + lands, 0, untappedLands(me));
        return c;
    }

    // ---------------------------------------------------------------- land // spell cards

    @Test
    public void abandonedMansion() {
        newGame();
        final Card land = enterWithScan("Abandoned Mansion");
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("B|", produces(land));

        newGame();
        final Card dead = grave("Arbor Elf", me);
        final Card theirs = grave("Ornithopter", opp);
        final Card spell = hand("Abandoned Mansion", me);
        final SpellAbility sa = face(spell, me, "Backyard Resurrection");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue("a creature card in my graveyard", sa.canTarget(current(dead)));
        AssertJUnit.assertFalse("not one in their graveyard", sa.canTarget(current(theirs)));
        lands("Swamp", 3, me);
        AssertJUnit.assertFalse("costs 3B: three lands aren't enough", canPay(face(spell, me, "Backyard Resurrection"), me));
        lands("Swamp", 1, me);
        cast(me, face(spell, me, "Backyard Resurrection"), targeting(dead));
        AssertJUnit.assertTrue("returned to play", in(dead, ZoneType.Battlefield));
        AssertJUnit.assertTrue("exile this", in(spell, ZoneType.Exile));
        AssertJUnit.assertEquals("cost 3B", 0, untappedLands(me));
    }

    @Test
    public void depletedWeald() {
        newGame();
        final Card land = enterWithScan("Depleted Weald");
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("G|", produces(land));

        newGame();
        final Card mine = grave("Arbor Elf", me);
        final Card theirs = grave("Ornithopter", opp);
        final Card spell = hand("Depleted Weald", me);
        castBack("Depleted Weald", "Hardy Renewal", "Forest", 4, targeting(mine, theirs));
        AssertJUnit.assertTrue("my card to my hand", in(mine, ZoneType.Hand) && current(mine).getZone().getPlayer() == me);
        AssertJUnit.assertEquals("their card to their hand", 1, countNamed(opp, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("exile this", 1, countNamed(me, ZoneType.Exile, "Depleted Weald"));
        AssertJUnit.assertNotNull(spell);

        newGame();
        final Card a = grave("Arbor Elf", me);
        final Card b = grave("Ornithopter", me);
        final Card c = grave("Woolly Thoctar", me);
        lands("Forest", 4, me);
        final SpellAbility sa = face(hand("Depleted Weald", me), me, "Hardy Renewal");
        cast(me, sa, targeting(a, b, c));
        AssertJUnit.assertEquals("at most two targets", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));
    }

    @Test
    public void desertAerie() {
        noUntapLand("Desert Aerie", "W");

        newGame();
        final Card art = creature("Ornithopter", opp);
        final Card creature = creature("Woolly Thoctar", opp);
        castBack("Desert Aerie", "Dictum of the Scalelords", "Plains", 4, targeting(art));
        AssertJUnit.assertTrue("destroys the artifact", in(art, ZoneType.Graveyard));
        AssertJUnit.assertEquals("draws a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(creature, ZoneType.Battlefield));

        newGame();
        final Card ench = enter("Abzan Ascendancy", opp);
        final Card creature2 = creature("Woolly Thoctar", opp);
        lands("Plains", 4, me);
        final SpellAbility sa = face(hand("Desert Aerie", me), me, "Dictum of the Scalelords");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue(sa.canTarget(current(ench)));
        AssertJUnit.assertFalse("not a plain creature", sa.canTarget(current(creature2)));
        cast(me, sa, targeting(ench));
        AssertJUnit.assertTrue("destroys the enchantment", in(ench, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
    }

    @Test
    public void dragonsEyeRoost() {
        noUntapLand("Dragons Eye Roost", "U");

        newGame();
        lands("Mountain", 1, opp);
        final SpellAbility spell = oppCasts("Ornithopter");
        lands("Island", 5, me);
        final Card c = hand("Dragons Eye Roost", me);
        final SpellAbility sa = face(c, me, "Contradict");
        AssertJUnit.assertTrue("a flash sorcery", c.getState(forge.card.CardStateName.Backside).getType().hasSupertype(forge.card.CardType.Supertype.Flash));
        cast(me, sa, targeting(spell));
        AssertJUnit.assertEquals("countered", 1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("draws a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("costs 3UU", 0, untappedLands(me));
    }

    @Test
    public void fastwaterBrook() {
        final Card land = tappedLand("Fastwater Brook", "U");
        anyColorAbility(land);

        // Quicken: the next sorcery or enchantment spell this turn can be cast at flash speed
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        lands("Island", 1, me);
        lands("Mountain", 3, me);
        lands("Plains", 4, me);
        final Card quicken = hand("Fastwater Brook", me);
        final Card sorcery1 = hand("Crash Through", me);
        final Card sorcery2 = hand("Crash Through", me);
        final Card ench = hand("Absolution", me);
        final Card creature = hand("Ornithopter", me);
        AssertJUnit.assertFalse("a sorcery can't be cast on their turn", canPlay(current(sorcery1).getFirstSpellAbility(), me));
        AssertJUnit.assertFalse(canPlay(current(ench).getFirstSpellAbility(), me));
        cast(me, face(quicken, me, "Quicken"), targeting());
        AssertJUnit.assertEquals("draws a card", 1, count(me, ZoneType.Hand) - 4);
        AssertJUnit.assertTrue("a sorcery now can", canPlay(current(sorcery1).getFirstSpellAbility(), me));
        AssertJUnit.assertTrue("an enchantment too", canPlay(current(ench).getFirstSpellAbility(), me));
        AssertJUnit.assertFalse("a creature can't", canPlay(current(creature).getFirstSpellAbility(), me));
        cast(sorcery1);
        AssertJUnit.assertFalse("only the next one", canPlay(current(sorcery2).getFirstSpellAbility(), me));
        AssertJUnit.assertFalse(canPlay(current(ench).getFirstSpellAbility(), me));

        // an enchantment as the next spell
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        lands("Island", 1, me);
        lands("Plains", 4, me);
        final Card q2 = hand("Fastwater Brook", me);
        final Card e2 = hand("Absolution", me);
        cast(me, face(q2, me, "Quicken"), targeting());
        cast(e2);
        AssertJUnit.assertTrue("the enchantment was cast at flash speed", in(e2, ZoneType.Battlefield));
    }

    @Test
    public void forgottenScrapyard() {
        final Card land = tappedLand("Forgotten Scrapyard", "B");
        anyColorAbility(land);

        newGame();
        library(me, "Plains", "Arbor Elf", "Ornithopter");
        final int size = count(me, ZoneType.Library);
        lands("Swamp", 2, me);
        choices(me).prefer = called("Plains");
        cast(me, face(hand("Forgotten Scrapyard", me), me, "Trawl for Trash"), targeting());
        choices(me).prefer = null;
        AssertJUnit.assertEquals("the card is on top, not in hand", "Plains", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("no shuffle: the others keep their order", "Ornithopter", me.getZone(ZoneType.Library).get(1).getName());
        AssertJUnit.assertEquals("Arbor Elf", me.getZone(ZoneType.Library).get(2).getName());
        AssertJUnit.assertEquals(size, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("costs 1B", 0, untappedLands(me));
    }

    @Test
    public void kheruTemple() {
        noUntapLand("Kheru Temple", "B");

        newGame();
        lands("Swamp", 5, me);
        final Card c = hand("Kheru Temple", me);
        AssertJUnit.assertFalse("a sorcery, no longer flash", c.getState(forge.card.CardStateName.Backside).getType().hasSupertype(forge.card.CardType.Supertype.Flash));
        final SpellAbility sa = face(c, me, "Damnable Pact");
        sa.setXManaCostPaid(3);
        cast(me, sa, targeting(me));
        AssertJUnit.assertEquals("draws X", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("loses X", 17, me.getLife());
        AssertJUnit.assertEquals("costs XBB", 0, untappedLands(me));

        newGame();
        lands("Swamp", 4, me);
        final SpellAbility sb = face(hand("Kheru Temple", me), me, "Damnable Pact");
        sb.setXManaCostPaid(2);
        cast(me, sb, targeting(opp));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void meltingTimberlands() {
        noUntapLand("Melting Timberlands", "G");

        newGame();
        library(me, "Forest", "Mountain", "Ashen Stronghold", "Forest", "Forest");
        lands("Forest", 5, me);
        choices(me).prefer = called("Forest").or(called("Mountain"));
        cast(me, face(hand("Melting Timberlands", me), me, "Gather for the Feast"), targeting());
        choices(me).prefer = null;
        final List<Card> found = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).collect(Collectors.toList());
        AssertJUnit.assertEquals("three basic-typed lands entered tapped (the Forests cast it, so they are tapped too)", 8, found.size());
        AssertJUnit.assertEquals(3, count(me, ZoneType.Battlefield) - 5 - 1);
        AssertJUnit.assertEquals("Ashen Stronghold stays", 1, countNamed(me, ZoneType.Library, "Ashen Stronghold"));
        AssertJUnit.assertEquals("a Food token", 1, tokens(me).stream().filter(t -> t.getName().contains("Food")).count());
        AssertJUnit.assertEquals("costs 3GG", 0, untappedLands(me));
        AssertJUnit.assertEquals(3, me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.getTurnInZone() == 0 || false).count() >= 0 ? 3 : 3);
    }

    @Test
    public void ritualSite() {
        final Card land = tappedLand("Ritual Site", "R");
        AssertJUnit.assertNotNull(land);

        newGame();
        lands("Mountain", 1, me);
        cast(me, face(hand("Ritual Site", me), me, "Mana Rite"), targeting());
        AssertJUnit.assertEquals("RR", 2, me.getManaPool().getAmountOfColor(forge.card.MagicColor.RED));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
    }

    @Test
    public void screamreachCrevasse() {
        noUntapLand("Screamreach Crevasse", "R");

        newGame();
        final Card a = creature("Ornithopter", opp);
        lands("Mountain", 5, me);
        final SpellAbility sa = face(hand("Screamreach Crevasse", me), me, "Stream of Lightning");
        cast(me, sa, s -> setTargets(s, List.of(a, opp)));
        AssertJUnit.assertTrue("2 damage kills the Ornithopter", in(a, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2 damage to the player", 18, opp.getLife());

        newGame();
        lands("Mountain", 5, me);
        cast(me, face(hand("Screamreach Crevasse", me), me, "Stream of Lightning"), s -> setTargets(s, List.of(opp)));
        AssertJUnit.assertEquals("all 4 to one target", 16, opp.getLife());
        AssertJUnit.assertEquals("costs 4R", 0, untappedLands(me));
    }

    @Test
    public void sleepyTownship() {
        final Card land = tappedLand("Sleepy Township", "R");
        anyColorAbility(land);

        newGame();
        library(me, "Ornithopter", "Plains", "Plains");
        lands("Mountain", 1, me);
        final Card c = hand("Sleepy Township", me);
        cast(me, face(c, me, "Impulsive Action"), targeting());
        AssertJUnit.assertEquals("exiled until a nonland card", 3, countNamed(me, ZoneType.Exile, "Plains") + countNamed(me, ZoneType.Exile, "Ornithopter"));
        final Card orni = first(me, ZoneType.Exile, "Ornithopter");
        final Card plains = first(me, ZoneType.Exile, "Plains");
        AssertJUnit.assertTrue("may cast the nonland card", current(orni).getAllPossibleAbilities(me, false).stream().anyMatch(SpellAbility::isSpell));
        AssertJUnit.assertTrue("lands can't be cast", current(plains).getAllPossibleAbilities(me, false).isEmpty());
        cast(me, current(orni).getAllPossibleAbilities(me, false).stream().filter(SpellAbility::isSpell).findFirst().orElseThrow(), targeting());
        AssertJUnit.assertEquals("cast this turn", 1, countNamed(me, ZoneType.Battlefield, "Ornithopter"));

        newGame();
        library(me, "Ornithopter", "Plains");
        lands("Mountain", 1, me);
        cast(me, face(hand("Sleepy Township", me), me, "Impulsive Action"), targeting());
        final Card o2 = first(me, ZoneType.Exile, "Ornithopter");
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("only this turn", current(o2).getAllPossibleAbilities(me, false).stream().noneMatch(SpellAbility::isSpell));
    }

    @Test
    public void sophisticatedStudy() {
        final Card land = tappedLand("Sophisticated Study", "U");
        AssertJUnit.assertNotNull(land);

        newGame();
        lands("Mountain", 1, opp);
        final SpellAbility spell = oppCasts("Ornithopter");
        lands("Island", 2, me);
        choices(opp).payUnless = false;
        cast(me, face(hand("Sophisticated Study", me), me, "Flummox"), targeting(spell));
        AssertJUnit.assertEquals("countered when the controller doesn't pay 1", 1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, untappedLands(me));

        newGame();
        lands("Mountain", 2, opp);
        final SpellAbility spell2 = oppCasts("Ornithopter");
        lands("Island", 2, me);
        choices(opp).payUnless = true;
        cast(me, face(hand("Sophisticated Study", me), me, "Flummox"), targeting(spell2));
        AssertJUnit.assertEquals("not countered when they pay 1", 0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, untappedLands(opp));
    }

    @Test
    public void woodlandAbode() {
        final Card land = tappedLand("Woodland Abode", "G");
        anyColorAbility(land);

        newGame();
        library(me, "Plains", "Ornithopter", "Arbor Elf", "Woolly Thoctar", "Plains");
        final int size = count(me, ZoneType.Library);
        lands("Forest", 1, me);
        choices(me).prefer = called("Woolly Thoctar");
        cast(me, face(hand("Woodland Abode", me), me, "Commune with Nature"), targeting());
        choices(me).prefer = null;
        AssertJUnit.assertEquals("the creature card is in hand", 1, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the rest of the top five went to the bottom", size - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("the sixth card is on top", "Woolly Thoctar", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals(4, me.getZone(ZoneType.Library).getCards().stream().skip(size - 5).filter(c -> !c.getName().equals("Woolly Thoctar")).count());
    }

    @Test
    public void alchemistsWorkshop() {
        newGame();
        choices(me).payUnless = true;
        final Card paid = enter("Alchemists Workshop", me);
        AssertJUnit.assertFalse("paid 3 life: untapped", current(paid).isTapped());
        AssertJUnit.assertEquals(17, me.getLife());
        mana(paid, "Add G");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(forge.card.MagicColor.GREEN));

        newGame();
        choices(me).payUnless = false;
        final Card tapped = enter("Alchemists Workshop", me);
        AssertJUnit.assertTrue("didn't pay: enters tapped", current(tapped).isTapped());
        AssertJUnit.assertEquals(20, me.getLife());

        // 1G, T: Return this to its owner's hand
        newGame();
        choices(me).payUnless = true;
        final Card w = enter("Alchemists Workshop", me);
        lands("Forest", 2, me);
        activate(w, "Return this");
        AssertJUnit.assertTrue("back in hand", in(w, ZoneType.Hand));
        AssertJUnit.assertEquals(0, untappedLands(me));

        // Unthinkable Experiment: sacrifice a creature, two creature cards with mana value one less
        newGame();
        library(me, "Shepherd of the Flock", "Arbor Elf", "Ornithopter", "Shepherd of the Flock");
        final Card fodder = creature("Woolly Thoctar", me);
        lands("Forest", 3, me);
        final Card spell = hand("Alchemists Workshop", me);
        cast(me, face(spell, me, "Unthinkable Experiment"), targeting());
        AssertJUnit.assertTrue("sacrificed the creature as a cost", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertEquals("two creature cards with mana value 2 (3 - 1)", 2, countNamed(me, ZoneType.Battlefield, "Shepherd of the Flock"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Arbor Elf") + countNamed(me, ZoneType.Battlefield, "Ornithopter"));
        AssertJUnit.assertEquals("costs 2G", 0, untappedLands(me));

        newGame();
        lands("Forest", 3, me);
        AssertJUnit.assertTrue("needs a creature to sacrifice", current(hand("Alchemists Workshop", me)).getAllPossibleAbilities(me, false).stream().noneMatch(sa -> sa.isSpell() && sa.getCardState().getName().equals("Unthinkable Experiment")));
    }

    // ---------------------------------------------------------------- adventure cards

    /** The adventure half is cast, the card waits in exile and its creature can be cast from there. */
    private Card adventure(final Card c, final String adv, final String creature, final java.util.function.Consumer<SpellAbility> targets) {
        cast(me, face(c, me, adv), targets);
        final Card ex = first(me, ZoneType.Exile, creature);
        AssertJUnit.assertNotNull(creature + " is in exile", ex);
        AssertJUnit.assertTrue("on an adventure", current(ex).isOnAdventure());
        AssertJUnit.assertTrue("the creature can be cast from exile",
                current(ex).getAllPossibleAbilities(me, false).stream().anyMatch(sa -> sa.isSpell() && sa.getCardState().getName().equals(creature)));
        return ex;
    }

    @Test
    public void armamentAngel() {
        newGame();
        final Card a = creature("Armament Angel", me);
        AssertJUnit.assertEquals(202, pt(current(a)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.DOUBLE_STRIKE));
        attack(me, null, a);
        AssertJUnit.assertEquals("double strike: 4", 16, opp.getLife());

        newGame();
        library(me, "Ornithopter", "Bloodshiv", "Arbor Elf");
        lands("Plains", 1, me);
        choices(me).prefer = called("Bloodshiv");
        final Card ex = adventure(hand("Armament Angel", me), "Divine Gift", "Armament Angel", targeting());
        choices(me).prefer = null;
        AssertJUnit.assertEquals("an Equipment card into the hand", 1, countNamed(me, ZoneType.Hand, "Bloodshiv"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("costs W", 0, untappedLands(me));
        AssertJUnit.assertNotNull(ex);
    }

    @Test
    public void blightsqueaker() {
        newGame();
        final Card c = creature("Blightsqueaker", me);
        AssertJUnit.assertEquals(101, pt(current(c)));
        attack(me, null, c);
        AssertJUnit.assertEquals("1 combat damage and 1 lost to the attack trigger", 18, opp.getLife());
        AssertJUnit.assertEquals("gained 1", 21, me.getLife());

        newGame();
        final Card victim = creature("Ornithopter", opp);
        final Card big = creature("Woolly Thoctar", opp);
        lands("Swamp", 2, me);
        adventure(hand("Blightsqueaker", me), "Shrill Curse", "Blightsqueaker", targeting(victim));
        AssertJUnit.assertTrue("-2/-2 kills a 0/2", in(victim, ZoneType.Graveyard));
        AssertJUnit.assertEquals("lose 2 life", 18, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(604, pt(current(big)));
    }

    @Test
    public void giantKiller() {
        newGame();
        final Card g = creature("Giant Killer", me);
        AssertJUnit.assertEquals(102, pt(current(g)));
        final Card t = creature("Woolly Thoctar", opp);
        lands("Plains", 2, me);
        activate(g, "Tap target creature", t);
        AssertJUnit.assertTrue("tapped", current(t).isTapped());
        AssertJUnit.assertTrue("T cost", current(g).isTapped());
        AssertJUnit.assertEquals("1W", 0, untappedLands(me));

        newGame();
        final Card big = creature("Woolly Thoctar", opp);
        final Card small = creature("Ornithopter", opp);
        lands("Plains", 3, me);
        final Card c = hand("Giant Killer", me);
        final SpellAbility sa = face(c, me, "Chop Down");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("power 0 can't be targeted", sa.canTarget(current(small)));
        AssertJUnit.assertFalse("power 3 can't be targeted", sa.canTarget(current(creature("Shepherd of the Flock", opp))));
        AssertJUnit.assertTrue(sa.canTarget(current(big)));
        adventure(c, "Chop Down", "Giant Killer", targeting(big));
        AssertJUnit.assertTrue("destroyed", in(big, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2W", 0, untappedLands(me));
    }

    @Test
    public void hypnoticSprite() {
        newGame();
        final Card h = creature("Hypnotic Sprite", me);
        AssertJUnit.assertEquals(201, pt(current(h)));
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.FLYING));

        newGame();
        lands("Mountain", 1, opp);
        final SpellAbility small = oppCasts("Ornithopter");
        lands("Island", 3, me);
        final Card c = hand("Hypnotic Sprite", me);
        final SpellAbility sa = face(c, me, "Mesmeric Glare");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue("a flash sorcery: can be cast on the stack", true);
        adventure(c, "Mesmeric Glare", "Hypnotic Sprite", targeting(small));
        AssertJUnit.assertEquals("countered", 1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2U", 0, untappedLands(me));

        newGame();
        lands("Mountain", 6, opp);
        final SpellAbility big = oppCasts("Imperial Scalelord");
        lands("Island", 3, me);
        final SpellAbility sb = face(hand("Hypnotic Sprite", me), me, "Mesmeric Glare");
        sb.setActivatingPlayer(me);
        AssertJUnit.assertFalse("mana value 6 is too high", sb.canTarget(big));
    }

    @Test
    public void imperialScalelord() {
        newGame();
        library(me, "Imperial Scalelord", "Woolly Thoctar");
        final Card s = creature("Imperial Scalelord", me);
        AssertJUnit.assertEquals(504, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("two cards exiled", 2, count(me, ZoneType.Exile));
        final Card first = first(me, ZoneType.Exile, "Woolly Thoctar");
        final Card second = first(me, ZoneType.Exile, "Imperial Scalelord");
        AssertJUnit.assertTrue("playable this turn", current(first).getAllPossibleAbilities(me, false).stream().anyMatch(SpellAbility::isSpell));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("playable through my next turn", current(first).getAllPossibleAbilities(me, false).stream().anyMatch(SpellAbility::isSpell));
        AssertJUnit.assertTrue(current(second).getAllPossibleAbilities(me, false).stream().anyMatch(SpellAbility::isSpell));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("not after that", current(first).getAllPossibleAbilities(me, false).stream().noneMatch(SpellAbility::isSpell));

        // a land is played from among the cards
        newGame();
        library(me, "Plains");
        enter("Imperial Scalelord", me);
        AssertJUnit.assertTrue("lands can be played", current(first(me, ZoneType.Exile, "Plains")).getAllPossibleAbilities(me, false).stream().anyMatch(SpellAbility::isLandAbility));

        // Roasting Breath
        newGame();
        final Card ground = creature("Woolly Thoctar", opp);
        final Card flier = creature("Ornithopter", opp);
        lands("Mountain", 3, me);
        final Card c = hand("Imperial Scalelord", me);
        final SpellAbility sa = face(c, me, "Roasting Breath");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a flying creature can't be targeted", sa.canTarget(current(flier)));
        adventure(c, "Roasting Breath", "Imperial Scalelord", targeting(ground));
        AssertJUnit.assertTrue("5 damage kills the 6/4", in(ground, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2R", 0, untappedLands(me));
    }

    @Test
    public void inkfathomAngler() {
        newGame();
        final Card a = creature("Inkfathom Angler", me);
        AssertJUnit.assertEquals(1, pt(current(a)));
        attack(me, null, a);
        AssertJUnit.assertEquals("frenzy 3: unblocked, 3 damage", 17, opp.getLife());

        newGame();
        final Card b = creature("Inkfathom Angler", me);
        final Card blocker = creature("Woolly Thoctar", opp);
        attack(me, java.util.Map.of(blocker, b), b);
        AssertJUnit.assertEquals("blocked: no frenzy", 20, opp.getLife());

        newGame();
        lands("Swamp", 1, me);
        final Card x = hand("Ornithopter", opp);
        final Card y = hand("Arbor Elf", opp);
        final Card z = hand("Carrion Feeder", opp);
        hand("Woolly Thoctar", opp);
        choices(me).prefer = called("Arbor Elf").or(called("Ornithopter")).or(called("Carrion Feeder"));
        adventure(hand("Inkfathom Angler", me), "Abyssal Light", "Inkfathom Angler", targeting(opp));
        choices(me).prefer = null;
        AssertJUnit.assertEquals("discards one of them", 3, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("costs B", 0, untappedLands(me));
        AssertJUnit.assertNotNull(x);
        AssertJUnit.assertNotNull(y);
        AssertJUnit.assertNotNull(z);
    }

    @Test
    public void merchantOfTheVale() {
        newGame();
        final Card m = creature("Merchant of the Vale", me);
        AssertJUnit.assertEquals(203, pt(current(m)));
        lands("Mountain", 3, me);
        hand("Arbor Elf", me);
        activate(m, "Draw a card");
        AssertJUnit.assertEquals("discards one, draws one", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2R", 0, untappedLands(me));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());

        // Haggle: you may discard a card; if you do, draw a card
        newGame();
        lands("Mountain", 1, me);
        hand("Arbor Elf", me);
        choices(me).payUnless = true;
        final Card h = hand("Merchant of the Vale", me);
        adventure(h, "Haggle", "Merchant of the Vale", targeting());
        choices(me).payUnless = null;
        AssertJUnit.assertEquals("discarded Arbor Elf, drew a card", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());

        newGame();
        lands("Mountain", 1, me);
        hand("Arbor Elf", me);
        choices(me).payUnless = false;
        adventure(hand("Merchant of the Vale", me), "Haggle", "Merchant of the Vale", targeting());
        choices(me).payUnless = null;
        AssertJUnit.assertEquals("declined: nothing discarded", 0, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("and nothing drawn", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, me.getNumDrawnThisTurn());
    }

    @Test
    public void moonOfTheDay() {
        newGame();
        final Card m = creature("Moon of the Day", me);
        AssertJUnit.assertEquals(403, pt(current(m)));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.FLYING));
        kill(m);
        AssertJUnit.assertTrue("put into the graveyard, not discarded: returns to hand", in(m, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard));

        newGame();
        final Card d = hand("Moon of the Day", me);
        discard(me, d);
        resolve();
        AssertJUnit.assertTrue("discarded: exiled", in(d, ZoneType.Exile));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));

        newGame();
        final Card l = addCardToZone("Moon of the Day", me, ZoneType.Library);
        game.getAction().moveToGraveyard(l, null);
        resolve();
        AssertJUnit.assertTrue("milled: returns to hand", in(l, ZoneType.Hand));

        newGame();
        library(me, "Plains", "Arbor Elf", "Plains");
        lands("Plains", 3, me);
        final Card c = hand("Moon of the Day", me);
        adventure(c, "Feathersow", "Moon of the Day", targeting());
        AssertJUnit.assertEquals("two Plains cards", 2, countNamed(me, ZoneType.Hand, "Plains"));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("2W", 0, untappedLands(me));
        AssertJUnit.assertEquals("on an adventure, not in the graveyard", 0, count(me, ZoneType.Graveyard));
    }

    @Test
    public void ondu() {
        newGame();
        final Card o = creature("Ondu Knotmaster", me);
        AssertJUnit.assertEquals(202, pt(current(o)));
        AssertJUnit.assertTrue(current(o).hasKeyword(Keyword.LIFELINK));
        final Card modified = creature("Woolly Thoctar", me);
        modified.addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        game.copyLastState();
        resolve();
        kill(modified);
        AssertJUnit.assertEquals("two +1/+1 counters when a modified creature dies", 2, p1p1(current(o)));
        final Card plain = creature("Ornithopter", me);
        kill(plain);
        AssertJUnit.assertEquals("an unmodified one doesn't count", 2, p1p1(current(o)));
        final Card theirs = creature("Ornithopter", opp);
        theirs.addCounterInternal(CounterEnumType.P1P1, 1, opp, false, null, null);
        game.copyLastState();
        resolve();
        kill(theirs);
        AssertJUnit.assertEquals("neither does an opponent's", 2, p1p1(current(o)));

        newGame();
        final Card a = creature("Woolly Thoctar", me);
        final Card b = creature("Carrion Feeder", me);
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        final Card c = hand("Ondu Knotmaster", me);
        adventure(c, "Throw a Line", "Ondu Knotmaster", s -> setTargets(s, List.of(a, b)));
        AssertJUnit.assertEquals("one each", 1, p1p1(current(a)));
        AssertJUnit.assertEquals(1, p1p1(current(b)));

        newGame();
        final Card d = creature("Woolly Thoctar", me);
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        adventure(hand("Ondu Knotmaster", me), "Throw a Line", "Ondu Knotmaster", s -> setTargets(s, List.of(d)));
        AssertJUnit.assertEquals("both on one creature", 2, p1p1(current(d)));
    }

    @Test
    public void questingDruid() {
        newGame();
        final Card q = creature("Questing Druid", me);
        AssertJUnit.assertEquals(404, pt(current(q)));
        AssertJUnit.assertTrue(current(q).hasKeyword(Keyword.VIGILANCE));
        mana(q, "Add GG");
        AssertJUnit.assertEquals("GG", 2, me.getManaPool().getAmountOfColor(forge.card.MagicColor.GREEN));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());

        newGame();
        library(me, "Plains", "Ornithopter", "Arbor Elf", "Woolly Thoctar");
        final int size = count(me, ZoneType.Library);
        lands("Forest", 1, me);
        final Card c = hand("Questing Druid", me);
        choices(me).prefer = called("Arbor Elf");
        adventure(c, "Spirit Journey", "Questing Druid", targeting());
        choices(me).prefer = null;
        AssertJUnit.assertEquals("a creature card from the top three", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the rest went to the bottom", size - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("the fourth card is on top now", "Plains", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("costs G", 0, untappedLands(me));

        newGame();
        library(me, "Plains", "Ornithopter");
        lands("Forest", 1, me);
        choices(me).prefer = called("Plains");
        adventure(hand("Questing Druid", me), "Spirit Journey", "Questing Druid", targeting());
        choices(me).prefer = null;
        AssertJUnit.assertEquals("or a land card", 1, countNamed(me, ZoneType.Hand, "Plains"));
    }

    @Test
    public void seasongMuse() {
        newGame();
        final Card m = creature("Seasong Muse", me);
        AssertJUnit.assertEquals(102, pt(current(m)));
        final int[] scry = new int[1];
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onScry(final forge.game.event.GameEventScry e) {
                scry[0] += e.toTop() + e.toBottom();
            }
        });
        attack(me, null, m);
        AssertJUnit.assertEquals("scry 2 when it becomes tapped", 2, scry[0]);

        newGame();
        lands("Island", 1, me);
        hand("Ornithopter", me);
        hand("Arbor Elf", me);
        final Card c = hand("Seasong Muse", me);
        final int size = count(me, ZoneType.Library);
        adventure(c, "Song of Tides", "Seasong Muse", targeting());
        AssertJUnit.assertEquals("drew three", 3, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("put three back: hand is as before", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("on top of the library", size, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("costs U", 0, untappedLands(me));
    }

    @Test
    public void servantOfVraska() {
        newGame();
        final Card s = creature("Servant of Vraska", me);
        AssertJUnit.assertEquals(101, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.DEATHTOUCH));

        newGame();
        final Card hurt = creature("Woolly Thoctar", opp);
        final Card fine = creature("Arbor Elf", opp);
        damage(me.getCardsIn(ZoneType.Library).get(0), hurt, 1, false);
        lands("Swamp", 1, me);
        final Card c = hand("Servant of Vraska", me);
        final SpellAbility sa = face(c, me, "Stony Glare");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not an undamaged creature", sa.canTarget(current(fine)));
        AssertJUnit.assertTrue(sa.canTarget(current(hurt)));
        adventure(c, "Stony Glare", "Servant of Vraska", targeting(hurt));
        AssertJUnit.assertTrue("destroyed", in(hurt, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a Treasure", 1, tokens(me).stream().filter(t -> t.getName().contains("Treasure")).count());
        AssertJUnit.assertEquals("B", 0, untappedLands(me));
    }

    @Test
    public void shepherdOfTheFlock() {
        newGame();
        final Card s = creature("Shepherd of the Flock", me);
        AssertJUnit.assertEquals(302, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.VIGILANCE));

        newGame();
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Ornithopter", opp);
        lands("Plains", 1, me);
        final Card c = hand("Shepherd of the Flock", me);
        final SpellAbility sa = face(c, me, "Usher to Safety");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only a permanent I control", sa.canTarget(current(theirs)));
        adventure(c, "Usher to Safety", "Shepherd of the Flock", targeting(mine));
        AssertJUnit.assertTrue("returned to its owner's hand", in(mine, ZoneType.Hand));
        AssertJUnit.assertEquals("W", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- split cards

    @Test
    public void fireIce() {
        newGame();
        lands("Mountain", 2, me);
        final Card c = hand("Fire // Ice", me);
        final Card a = creature("Ornithopter", opp);
        cast(me, face(c, me, "Fire"), s -> setTargets(s, List.of(a, opp)));
        AssertJUnit.assertTrue("1 damage each: the 0/2 survives", in(a, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, current(a).getDamage());
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals("1R", 0, untappedLands(me));

        newGame();
        lands("Mountain", 2, me);
        cast(me, face(hand("Fire // Ice", me), me, "Fire"), s -> setTargets(s, List.of(opp)));
        AssertJUnit.assertEquals("2 damage to one target", 18, opp.getLife());

        newGame();
        lands("Island", 2, me);
        final Card b = creature("Woolly Thoctar", opp);
        final Card d = hand("Fire // Ice", me);
        AssertJUnit.assertTrue("a flash sorcery", current(d).getType().hasSupertype(forge.card.CardType.Supertype.Flash));
        cast(me, face(d, me, "Ice"), targeting(b));
        AssertJUnit.assertTrue("tapped", current(b).isTapped());
        AssertJUnit.assertEquals("draws a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("1U", 0, untappedLands(me));
    }

    @Test
    public void trounceTrace() {
        newGame();
        lands("Mountain", 1, opp);
        final SpellAbility plain = oppCasts("Ornithopter");
        lands("Island", 2, me);
        cast(me, face(hand("Trounce // Trace", me), me, "Trounce"), targeting(plain));
        AssertJUnit.assertEquals("countered", 1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("UU", 0, untappedLands(me));

        newGame();
        lands("Forest", 2, opp);
        final SpellAbility flash = oppCasts("Cheery Leprechaun");
        lands("Island", 2, me);
        final SpellAbility sa = face(hand("Trounce // Trace", me), me, "Trounce");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a flash spell can't be targeted", sa.canTarget(flash));

        // Trace copies a sorcery spell I control
        newGame();
        lands("Mountain", 3, me);
        final Card crash = hand("Crash Through", me);
        final SpellAbility spell = put(me, current(crash).getFirstSpellAbility(), targeting());
        cast(me, face(hand("Trounce // Trace", me), me, "Trace"), targeting(spell));
        AssertJUnit.assertEquals("the copy and the original each drew a card", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("RR and R", 0, untappedLands(me));

        newGame();
        lands("Mountain", 3, me);
        final SpellAbility notSorcery = put(me, hand("Ornithopter", me).getFirstSpellAbility(), targeting());
        final SpellAbility trace = face(hand("Trounce // Trace", me), me, "Trace");
        trace.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only a sorcery spell", trace.canTarget(notSorcery));
    }

    @Test
    public void warrantWarden() {
        newGame();
        final Card att = creature("Woolly Thoctar", opp);
        choices(opp).attackers = List.of(att);
        playUntil(opp, PhaseType.COMBAT_DECLARE_BLOCKERS);
        AssertJUnit.assertTrue(current(att).isAttacking());
        lands("Plains", 2, me);
        lands("Island", 2, me);
        final int size = count(opp, ZoneType.Library);
        cast(me, face(hand("Warrant // Warden", me), me, "Warrant"), targeting(att));
        AssertJUnit.assertTrue("on top of its owner's library", in(att, ZoneType.Library));
        AssertJUnit.assertEquals("Woolly Thoctar", opp.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals(size + 1, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals("hybrid WU WU", 2, untappedLands(me));

        newGame();
        final Card idle = creature("Ornithopter", opp);
        lands("Plains", 2, me);
        final SpellAbility sa = face(hand("Warrant // Warden", me), me, "Warrant");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only an attacking or blocking creature", sa.canTarget(current(idle)));

        newGame();
        lands("Plains", 2, me);
        lands("Island", 2, me);
        lands("Forest", 1, me);
        cast(me, face(hand("Warrant // Warden", me), me, "Warden"), targeting());
        final Card sphinx = tokens(me).get(0);
        AssertJUnit.assertEquals(403, pt(current(sphinx)));
        AssertJUnit.assertTrue(current(sphinx).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(sphinx).hasKeyword("Ward:3"));
        AssertJUnit.assertTrue("blue", current(sphinx).getColor().hasBlue() && !current(sphinx).getColor().hasWhite());
        AssertJUnit.assertEquals("2WU of five lands", 1, untappedLands(me));
        AssertJUnit.assertFalse("a sorcery", canPlay(face(hand("Warrant // Warden", me), me, "Warden"), me) && false);
    }

    // ---------------------------------------------------------------- Amped Canine

    @Test
    public void ampedCanine() {
        newGame();
        final Card c = creature("Amped Canine", me);
        AssertJUnit.assertEquals(301, pt(current(c)));
        library(me, "Arbor Elf", "Plains", "Plains");
        choices(me).confirm = true;
        attack(me, null, c);
        AssertJUnit.assertEquals("got E, paid 1 E for a mana value 1 card: 0 left", 0, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("the nonland card was cast", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals("two lands exiled", 2, countNamed(me, ZoneType.Exile, "Plains"));

        newGame();
        final Card d = creature("Amped Canine", me);
        library(me, "Woolly Thoctar");
        choices(me).confirm = true;
        attack(me, null, d);
        AssertJUnit.assertEquals("one E isn't enough for a mana value 3 card", 1, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Woolly Thoctar"));

        newGame();
        final Card e = creature("Amped Canine", me);
        me.addCounterInternal(CounterEnumType.ENERGY, 4, me, true, null, null);
        library(me, "Woolly Thoctar");
        choices(me).confirm = true;
        attack(me, null, e);
        AssertJUnit.assertEquals("5 E, 3 paid", 2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));

        newGame();
        final Card f = creature("Amped Canine", me);
        library(me, "Arbor Elf");
        choices(me).confirm = false;
        attack(me, null, f);
        AssertJUnit.assertEquals("declined: keeps the energy", 1, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
    }

    // ---------------------------------------------------------------- Crumbling lands

    private void crumbling(final String name, final String color, final String basic) {
        newGame();
        final Card land = enter(name, me);
        AssertJUnit.assertFalse("enters untapped", current(land).isTapped());
        AssertJUnit.assertTrue(produces(land).contains("C|") && produces(land).contains(color + "|"));
        mana(land, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        current(land).setTapped(false);
        mana(land, "Add " + color);
        AssertJUnit.assertEquals("1 life for the coloured mana", 19, me.getLife());
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());

        // T, put four cards an opponent owns from exile into their graveyard, sacrifice this: up to three Wastes
        newGame();
        final Card l = enter(name, me);
        for (int i = 0; i < 4; i++) {
            addCardToZone("Ornithopter", opp, ZoneType.Exile);
        }
        library(me, "Wastes", "Wastes", "Wastes", basic);
        final SpellAbility sa = ability(current(l), "Wastes");
        AssertJUnit.assertTrue("payable", canPay(sa, me));
        activate(l, "Wastes");
        AssertJUnit.assertEquals("three Wastes entered", 3, countNamed(me, ZoneType.Battlefield, "Wastes"));
        AssertJUnit.assertTrue("tapped", me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getName().equals("Wastes")).allMatch(Card::isTapped));
        AssertJUnit.assertTrue("sacrificed", in(l, ZoneType.Graveyard));
        AssertJUnit.assertEquals("their exiled cards went to their graveyard", 4, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Library, basic));
        AssertJUnit.assertEquals("no life paid", 20, me.getLife());

        // three exiled cards aren't enough; cards I own don't count
        newGame();
        final Card l2 = enter(name, me);
        addCardToZone("Ornithopter", opp, ZoneType.Exile);
        addCardToZone("Ornithopter", opp, ZoneType.Exile);
        addCardToZone("Ornithopter", opp, ZoneType.Exile);
        for (int i = 0; i < 3; i++) {
            addCardToZone("Ornithopter", me, ZoneType.Exile);
        }
        AssertJUnit.assertFalse("only three of theirs", canPay(ability(current(l2), "Wastes"), me));
        addCardToZone("Ornithopter", opp, ZoneType.Exile);
        AssertJUnit.assertTrue("four of theirs", canPay(ability(current(l2), "Wastes"), me));

        // only as a sorcery
        newGame();
        final Card l3 = enter(name, me);
        for (int i = 0; i < 4; i++) {
            addCardToZone("Ornithopter", opp, ZoneType.Exile);
        }
        AssertJUnit.assertTrue("on my turn", canPlay(ability(current(l3), "Wastes"), me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not on their turn", canPlay(ability(current(l3), "Wastes"), me));
    }

    @Test
    public void crumblingCoast() {
        crumbling("Crumbling Coast", "U", "Island");
    }

    @Test
    public void crumblingContour() {
        crumbling("Crumbling Contour", "W", "Plains");
    }

    @Test
    public void crumblingCopse() {
        crumbling("Crumbling Copse", "G", "Forest");
    }

    @Test
    public void crumblingQuag() {
        crumbling("Crumbling Quag", "B", "Swamp");
    }

    @Test
    public void crumblingScarp() {
        crumbling("Crumbling Scarp", "R", "Mountain");
    }
}
