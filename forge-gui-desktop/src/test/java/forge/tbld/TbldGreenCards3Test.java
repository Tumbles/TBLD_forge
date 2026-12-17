package forge.tbld;

import forge.card.MagicColor;
import forge.game.GameEntity;
import forge.game.GameObject;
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

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Green TBLD cards, third batch: each card's abilities played in an engine game and checked against its text. */
public class TbldGreenCards3Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Commune with the Gods", "Dramatic Entrance", "Druid of the Anima", "Ghalta Primal Hunger",
            "Gladecover Scout", "Heir of the Wilds", "Jaspera Sentinel", "Lys Alana Huntmaster", "Miming Slime",
            "Nishoba Brawler", "Ordeal of Nylea", "Orochi Merge-Keeper", "Outcaster Trailblazer", "Over the Edge",
            "Overgrowth", "Overwhelm", "Paleoloth", "Peema Aether-Seer", "Poison Dart Frog", "Pounce", "Prey Upon",
            "Primal Prayers", "Reap and Sow", "Return to Nature", "Rift Sower", "River Heralds Boon", "Root Out",
            "Root Snare", "Rot Shambler", "Sakura-Tribe Scout", "Satyr Wayfinder", "Scapeshift", "Scatter the Seeds",
            "Scattershot Archer", "Scurry Oak", "Seed of Hope", "Seeker of Skybreak", "Seeker of Sunlight",
            "Selesnya Eulogist", "Setessan Oathsworn", "Shared Summons", "Skarrg Goliath", "Skarrgan Pit-Skulk",
            "Skullwinder", "Skyshroud Claim", "Slaughterhorn", "Slime Molding", "Spider Umbra", "Splendid Reclamation",
            "Spore Frog", "Sporecrown Thallid", "Spring-Leaf Avenger", "Stalking Drone", "Strength of the Pack",
            "Summer Bloom", "Swift Warden", "Sylvan Anthem", "Sylvan Ranger", "Sylvan Scrying", "Tajuru Pathwarden");

    private static final byte COLORLESS = (byte) forge.card.mana.ManaAtom.COLORLESS;
    private static final byte GREEN = MagicColor.GREEN;

    private List<Card> forests(final int n) {
        return lands("Forest", n, me);
    }

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static Predicate<GameEntity> is(final Card... cards) {
        return e -> e instanceof Card && java.util.Arrays.stream(cards).anyMatch(c -> c.getId() == ((Card) e).getId());
    }

    private static Predicate<GameEntity> called(final String name) {
        return e -> named(e, name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private boolean owns(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().anyMatch(c -> named(c, name));
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private long tappedLands(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && current(c).isTapped()).count();
    }

    private static boolean canTarget(final Card spell, final Player p, final GameObject target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    private boolean canCast(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canPlay();
    }

    /** Whether the player's untapped mana sources can pay the spell's cost. */
    private boolean canPay(final SpellAbility sa) {
        sa.setActivatingPlayer(me);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false);
    }

    /** Whether the ability (an activated ability or a keyword's) can be played now from where the card is. */
    private boolean canActivate(final Card c, final String text) {
        return current(c).getAllPossibleAbilities(me, true).stream().anyMatch(sa -> sa.getDescription().contains(text));
    }

    /** Whether the card's mana ability with this text can be played now. */
    private boolean manaPlayable(final Card c, final String text) {
        final SpellAbility sa = current(c).getManaAbilities().stream().filter(m -> m.getDescription().contains(text)).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no mana ability " + text));
        sa.setActivatingPlayer(c.getController());
        return sa.canPlay();
    }

    /** The colours (of W, U, B, R, G) in which my untapped mana sources can pay for a one-mana spell. */
    private String payableColors() {
        final String[][] spells = {{"W", "Akrasan Squire"}, {"U", "Faerie Miscreant"}, {"B", "Carrion Feeder"},
                {"R", "Akroan Crusader"}, {"G", "Arbor Elf"}};
        final StringBuilder out = new StringBuilder();
        for (final String[] s : spells) {
            final Card c = hand(s[1], me);
            if (canPay(c.getFirstSpellAbility())) {
                out.append(s[0]);
            }
            game.getAction().exile(c, null, null);
        }
        return out.toString();
    }

    /** Casts the card from the hand with exactly this many Forests, which must all be tapped: the spell's whole cost. */
    private Card castPaying(final String name, final int forests, final GameObject... targets) {
        forests(forests);
        final Card c = hand(name, me);
        cast(c, targets);
        AssertJUnit.assertEquals(name + " costs " + forests, forests, tappedLands(me));
        return current(c);
    }

    /** The opponent casts the card from their hand, leaving it on the stack. */
    private SpellAbility oppCasts(final String name, final GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private Card top(final Player p) {
        return p.getCardsIn(ZoneType.Library).get(0);
    }

    /** The creature attacks and the others of mine are held back; the first main phase ends with the first attacker declared. */
    private void addCounters(final Card c, final CounterEnumType type, final int n) {
        current(c).addCounterInternal(type, n, me, false, null, null);
    }

    /** Attacks with the creature, then plays the card from the hand in the declare blockers step. */
    private void attackThen(final Card attacker) {
        choices(me).attackers = List.of(attacker);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(me).attackers = List.of();
    }

    /** Attacks with the creature, then puts the ninja in at declare blockers by its ninjutsu. */
    private Card ninjutsu(final String ninja, final Card attacker) {
        attackThen(attacker);
        final Card n = hand(ninja, me); // not earlier: the AI would cast it
        activate(n, "Ninjutsu");
        AssertJUnit.assertTrue("ninjutsu returns the attacker", in(attacker, ZoneType.Hand));
        AssertJUnit.assertTrue("tapped and attacking", current(n).isAttacking() && current(n).isTapped());
        return n;
    }

    private SpellAbility suspend(final Card c) {
        return alternative(c, sa -> sa.getDescription().startsWith("Suspend"));
    }

    @Test
    public void communeWithTheGods() {
        newGame();
        library(me, "Forest", "Forest", "Forest", "Sylvan Anthem", "Woolly Thoctar");
        choices(me).prefer = called("Sylvan Anthem");
        final Card c = castPaying("Commune with the Gods", 2);
        AssertJUnit.assertTrue("an enchantment card from among the top five", owns(me, ZoneType.Hand, "Sylvan Anthem"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the rest and the spell go to the graveyard", 5, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue(owns(me, ZoneType.Graveyard, "Woolly Thoctar") && in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("five cards left the library", 10, count(me, ZoneType.Library));

        newGame();
        library(me, "Forest", "Forest", "Forest", "Sylvan Anthem", "Woolly Thoctar");
        choices(me).prefer = called("Woolly Thoctar");
        castPaying("Commune with the Gods", 2);
        AssertJUnit.assertTrue("a creature card", owns(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(5, count(me, ZoneType.Graveyard));

        newGame();
        library(me, "Forest", "Forest", "Forest", "Forest", "Forest");
        choices(me).prefer = e -> true;
        castPaying("Commune with the Gods", 2);
        AssertJUnit.assertEquals("a land can't be chosen", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(6, count(me, ZoneType.Graveyard));

        newGame();
        library(me, "Forest", "Forest", "Forest", "Sylvan Anthem", "Woolly Thoctar");
        choices(me).prefer = e -> false;
        castPaying("Commune with the Gods", 2);
        AssertJUnit.assertEquals("you may put none", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(6, count(me, ZoneType.Graveyard));
    }

    @Test
    public void dramaticEntrance() {
        newGame();
        final Card elf = hand("Arbor Elf", me);
        final Card feeder = hand("Carrion Feeder", me);
        choices(me).prefer = is(elf, feeder);
        final Card de = castPaying("Dramatic Entrance", 5);
        AssertJUnit.assertTrue("a green creature card from the hand enters", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertTrue("a black one can't be chosen", in(feeder, ZoneType.Hand));
        AssertJUnit.assertTrue(de.hasFlashSupertype());

        newGame();
        final Card f2 = hand("Carrion Feeder", me);
        choices(me).prefer = is(f2);
        castPaying("Dramatic Entrance", 5);
        AssertJUnit.assertTrue(in(f2, ZoneType.Hand));

        newGame();
        final Card elf3 = hand("Arbor Elf", me);
        choices(me).prefer = e -> false;
        castPaying("Dramatic Entrance", 5);
        AssertJUnit.assertTrue("you may put none", in(elf3, ZoneType.Hand));

        newGame();
        forests(2);
        library(me, "Forest");
        final Card cyc = hand("Dramatic Entrance", me);
        activate(cyc, "Cycling");
        AssertJUnit.assertTrue(in(cyc, ZoneType.Graveyard));
        AssertJUnit.assertEquals("cycling 2 draws a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tappedLands(me));
    }

    @Test
    public void druidOfTheAnima() {
        newGame();
        final Card d = castPaying("Druid of the Anima", 2);
        AssertJUnit.assertEquals(101, pt(d));
        AssertJUnit.assertTrue(d.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("T: add R, G or W", "WRG", payableColors());
        attack(me, null, d);
        AssertJUnit.assertEquals("haste: it attacked", 19, opp.getLife());
        untapAll(me);
        mana(d, null);
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
    }

    @Test
    public void ghaltaPrimalHunger() {
        newGame();
        creature("Woolly Thoctar", me);
        forests(5);
        final Card g = hand("Ghalta Primal Hunger", me);
        AssertJUnit.assertEquals(1212, pt(g));
        AssertJUnit.assertTrue(g.hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertFalse("6 power makes it 4GG: 5 lands are not enough", canPay(g.getFirstSpellAbility()));
        forests(1);
        AssertJUnit.assertTrue("6 lands are", canPay(g.getFirstSpellAbility()));
        cast(g);
        AssertJUnit.assertEquals(6, tappedLands(me));
        AssertJUnit.assertTrue(in(g, ZoneType.Battlefield));

        newGame();
        creature("Woolly Thoctar", me);
        creature("Woolly Thoctar", me);
        final Card g2 = castPaying("Ghalta Primal Hunger", 2);
        AssertJUnit.assertTrue("12 power: GG", in(g2, ZoneType.Battlefield));

        newGame();
        creature("Woolly Thoctar", opp);
        creature("Arbor Elf", me);
        forests(10);
        final Card g3 = hand("Ghalta Primal Hunger", me);
        AssertJUnit.assertFalse("only my creatures count: 1 power leaves 9GG", canPay(g3.getFirstSpellAbility()));
        forests(1);
        AssertJUnit.assertTrue(canPay(g3.getFirstSpellAbility()));
    }

    @Test
    public void gladecoverScout() {
        newGame();
        final Card s = castPaying("Gladecover Scout", 1);
        AssertJUnit.assertEquals(101, pt(s));
        AssertJUnit.assertTrue(s.hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse("the opponent can't target it", canTarget(hand("Giant Growth", opp), opp, s));
        final Card mine = hand("Giant Growth", me);
        AssertJUnit.assertTrue("I can", canTarget(mine, me, s));
        game.getAction().exile(mine, null, null);
        forests(2);
        library(me, "Arbor Elf");
        final Card cyc = hand("Gladecover Scout", me);
        choices(me).prefer = called("Arbor Elf");
        activate(cyc, "cycling");
        AssertJUnit.assertTrue(in(cyc, ZoneType.Graveyard));
        AssertJUnit.assertTrue("Elfcycling finds an Elf", owns(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("cost 2 and the Scout's G", 3, tappedLands(me));

        newGame();
        forests(2);
        final Card c2 = hand("Gladecover Scout", me);
        choices(me).prefer = e -> true;
        activate(c2, "cycling");
        AssertJUnit.assertTrue(in(c2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("no Elf in the library", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void heirOfTheWilds() {
        newGame();
        creature("Woolly Thoctar", me);
        final Card heir = creature("Heir of the Wilds", me);
        AssertJUnit.assertTrue(heir.hasKeyword(Keyword.DEATHTOUCH));
        attack(me, null, heir);
        AssertJUnit.assertEquals("ferocious: +2/+2 this turn", 303, pt(current(heir)));

        newGame();
        final Card h2 = creature("Heir of the Wilds", me);
        creature("Lys Alana Huntmaster", me);
        attack(me, null, h2);
        AssertJUnit.assertEquals("a creature with power 3 isn't enough", 101, pt(current(h2)));

        newGame();
        final Card h4 = creature("Heir of the Wilds", me);
        creature("Outcaster Trailblazer", me);
        attack(me, null, h4);
        AssertJUnit.assertEquals("power exactly 4 is enough", 303, pt(current(h4)));

        newGame();
        final Card h3 = creature("Heir of the Wilds", me);
        final Card big = creature("Woolly Thoctar", opp);
        attack(me, Map.of(big, h3), h3);
        AssertJUnit.assertTrue("deathtouch", in(big, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(h3, ZoneType.Graveyard));
    }

    @Test
    public void jasperaSentinel() {
        newGame();
        final Card s = creature("Jaspera Sentinel", me);
        AssertJUnit.assertEquals(102, pt(s));
        AssertJUnit.assertTrue(s.hasKeyword(Keyword.REACH));
        AssertJUnit.assertFalse("needs another untapped creature to tap", canActivate(s, "Add one mana"));
        final Card o = creature("Ornithopter", me);
        AssertJUnit.assertTrue(canActivate(s, "Add one mana"));
        AssertJUnit.assertEquals("any colour", "WUBRG", payableColors());
        mana(s, null);
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertTrue("tapped itself and the creature", current(s).isTapped() && current(o).isTapped());
    }

    @Test
    public void lysAlanaHuntmaster() {
        newGame();
        final Card lys = creature("Lys Alana Huntmaster", me);
        AssertJUnit.assertEquals(303, pt(lys));
        forests(1);
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertEquals("an Elf spell makes a token", 1, tokens(me).size());
        final Card tok = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(tok));
        AssertJUnit.assertTrue(tok.getType().hasSubtype("Elf") && tok.getType().hasSubtype("Warrior") && tok.isGreen());
        lands("Swamp", 1, me);
        cast(hand("Carrion Feeder", me));
        AssertJUnit.assertEquals("not for a non-Elf", 1, tokens(me).size());
        lands("Forest", 1, opp);
        oppCasts("Arbor Elf");
        resolve();
        AssertJUnit.assertEquals("not for the opponent's Elf", 1, tokens(me).size());
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals("an Elf entering isn't casting", 1, tokens(me).size());
        elf.turnFaceDown(true);
        resolve();
        AssertJUnit.assertEquals("turned face down: nothing", 1, tokens(me).size());
        elf.turnFaceUp(true, null);
        resolve();
        AssertJUnit.assertEquals("an Elf turned face up makes a token", 2, tokens(me).size());

        newGame();
        final Card l2 = creature("Lys Alana Huntmaster", me);
        final Card other = creature("Carrion Feeder", me);
        final Card theirs = creature("Carrion Feeder", opp);
        forests(9);
        activate(l2, "Other creatures you control get +3/+3");
        AssertJUnit.assertEquals("7GG", 9, tappedLands(me));
        AssertJUnit.assertEquals(404, pt(current(other)));
        AssertJUnit.assertEquals("not itself", 303, pt(current(l2)));
        AssertJUnit.assertEquals("not the opponent's", 101, pt(current(theirs)));
    }

    @Test
    public void mimingSlime() {
        newGame();
        creature("Woolly Thoctar", me);
        creature("Arbor Elf", me);
        creature("Ornithopter", opp);
        final Card slime = castPaying("Miming Slime", 2);
        AssertJUnit.assertTrue(slime.hasFlashSupertype());
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card ooze = tokens(me).get(0);
        AssertJUnit.assertTrue(ooze.getType().hasSubtype("Ooze") && ooze.isGreen());
        AssertJUnit.assertEquals("the greatest power among my creatures", 6, p1p1(ooze));
        AssertJUnit.assertEquals(606, pt(ooze));

        newGame();
        creature("Arbor Elf", me);
        creature("Woolly Thoctar", opp);
        castPaying("Miming Slime", 2);
        AssertJUnit.assertEquals("the opponent's creatures don't count", 1, p1p1(tokens(me).get(0)));

        newGame();
        castPaying("Miming Slime", 2);
        AssertJUnit.assertTrue("no creatures: 0/0 dies", tokens(me).isEmpty());

        newGame();
        forests(2);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Miming Slime", me), me));
    }

    @Test
    public void nishobaBrawler() {
        newGame();
        final Card b = creature("Nishoba Brawler", me);
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("no lands: power 0, toughness 3", 3, current(b).getNetToughness());
        AssertJUnit.assertEquals(0, current(b).getNetPower());
        forests(2);
        resolve();
        AssertJUnit.assertEquals("Forests are one basic land type", 1, current(b).getNetPower());
        lands("Mountain", 1, me);
        resolve();
        AssertJUnit.assertEquals(2, current(b).getNetPower());
        lands("Island", 1, me);
        lands("Swamp", 1, opp);
        resolve();
        AssertJUnit.assertEquals("the opponent's lands don't count", 3, current(b).getNetPower());
        AssertJUnit.assertEquals(3, current(b).getNetToughness());
    }

    @Test
    public void ordealOfNylea() {
        newGame();
        for (int i = 0; i < 4; i++) {
            addCardToZone("Forest", me, ZoneType.Library);
        }
        addCardToZone("Wastes", me, ZoneType.Library);
        forests(2);
        final Card c = creature("Woolly Thoctar", me);
        final Card ordeal = hand("Ordeal of Nylea", me);
        cast(ordeal, c);
        AssertJUnit.assertEquals("enchant creature", current(c), current(ordeal).getAttachedTo());
        AssertJUnit.assertEquals("cost 1G", 2, tappedLands(me));
        attack(me, null, c);
        AssertJUnit.assertEquals(1, p1p1(c));
        AssertJUnit.assertTrue("fewer than three counters: stays", in(ordeal, ZoneType.Battlefield));
        attack(me, null, c);
        AssertJUnit.assertEquals(2, p1p1(c));
        AssertJUnit.assertTrue(in(ordeal, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        attack(me, null, c);
        AssertJUnit.assertEquals(3, p1p1(c));
        AssertJUnit.assertTrue("three counters: sacrificed", in(ordeal, ZoneType.Graveyard));
        final List<Card> lands = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).toList();
        AssertJUnit.assertEquals("three basic-typed lands entered", 5, lands.size());
        AssertJUnit.assertEquals("the new lands entered tapped", 3, tappedLands(me));
        AssertJUnit.assertTrue("Wastes isn't basic-typed", owns(me, ZoneType.Library, "Wastes"));
        AssertJUnit.assertEquals("up to three", 1, countNamed(me, ZoneType.Library, "Forest"));
    }

    @Test
    public void orochiMergeKeeper() {
        newGame();
        final Card k = creature("Orochi Merge-Keeper", me);
        AssertJUnit.assertEquals(101, pt(k));
        AssertJUnit.assertTrue(manaPlayable(k, "Add {C}"));
        AssertJUnit.assertFalse("not modified: no GG", manaPlayable(k, "{G}{G}"));
        mana(k, "Add {C}");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(COLORLESS));
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());

        newGame();
        final Card k2 = creature("Orochi Merge-Keeper", me);
        addCounters(k2, CounterEnumType.P1P1, 1);
        resolve();
        AssertJUnit.assertTrue("a counter is a modification", manaPlayable(k2, "{G}{G}"));
        mana(k2, "{G}{G}");
        AssertJUnit.assertEquals(2, me.getManaPool().getAmountOfColor(GREEN));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());

        newGame();
        final Card k3 = creature("Orochi Merge-Keeper", me);
        forests(1);
        cast(hand("Spider Umbra", me), k3);
        AssertJUnit.assertTrue("an Aura I control is a modification", manaPlayable(k3, "{G}{G}"));

        newGame();
        final Card k4 = creature("Orochi Merge-Keeper", me);
        lands("Island", 2, opp);
        put(opp, hand("Eel Umbra", opp).getFirstSpellAbility(), targeting(k4));
        resolve();
        AssertJUnit.assertEquals("the opponent's Aura is attached", 1, current(k4).getEnchantedBy().size());
        AssertJUnit.assertFalse("an Aura the opponent controls isn't", manaPlayable(k4, "{G}{G}"));
    }

    @Test
    public void outcasterTrailblazer() {
        newGame();
        final Card t = castPaying("Outcaster Trailblazer", 3);
        AssertJUnit.assertEquals(402, pt(t));
        AssertJUnit.assertEquals("when it enters, add one mana", 1, me.getManaPool().totalMana());
        final int hand = count(me, ZoneType.Hand);
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals("power 1: no card", hand, count(me, ZoneType.Hand));
        creature("Lys Alana Huntmaster", me);
        AssertJUnit.assertEquals("power 3: no card", hand, count(me, ZoneType.Hand));
        creature("Woolly Thoctar", me);
        AssertJUnit.assertEquals("another creature with power 4 or greater: a card", hand + 1, count(me, ZoneType.Hand));
        creature("Outcaster Trailblazer", me);
        AssertJUnit.assertEquals("power exactly 4 counts", hand + 2, count(me, ZoneType.Hand));
        creature("Woolly Thoctar", opp);
        AssertJUnit.assertEquals("the opponent's creature: no card", hand + 2, count(me, ZoneType.Hand));

        newGame();
        forests(3);
        final Card p = hand("Outcaster Trailblazer", me);
        cast(me, alternative(p, SpellAbility::isPlotting), null);
        AssertJUnit.assertTrue("plotted for 2G", in(p, ZoneType.Exile) && current(p).isPlotted());
        AssertJUnit.assertEquals(3, tappedLands(me));
        playUntil(me, PhaseType.MAIN1);
        me.getCardsIn(ZoneType.Battlefield).forEach(c -> c.setTapped(true));
        cast(me, alternative(me, p, SpellAbility::isSpell), null);
        AssertJUnit.assertTrue("cast without paying its mana cost", in(p, ZoneType.Battlefield));
    }

    @Test
    public void overTheEdge() {
        newGame();
        final Card orn = creature("Ornithopter", opp);
        choices(me).modes.add("Destroy target artifact");
        castPaying("Over the Edge", 2, orn);
        AssertJUnit.assertTrue("destroys an artifact", in(orn, ZoneType.Graveyard));

        newGame();
        final Card ench = enter("Sylvan Anthem", opp);
        choices(me).modes.add("Destroy target artifact");
        castPaying("Over the Edge", 2, ench);
        AssertJUnit.assertTrue("or an enchantment", in(ench, ZoneType.Graveyard));

        newGame();
        final Card elf = creature("Arbor Elf", me);
        library(me, "Woolly Thoctar", "Forest");
        choices(me).modes.add("explores");
        castPaying("Over the Edge", 2, elf);
        AssertJUnit.assertEquals("the first explore: a land to the hand", 1, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertEquals("then it explores again: a counter", 1, p1p1(elf));
        AssertJUnit.assertEquals(202, pt(current(elf)));

        newGame();
        final Card e2 = creature("Arbor Elf", me);
        library(me, "Woolly Thoctar", "Woolly Thoctar");
        choices(me).modes.add("explores");
        castPaying("Over the Edge", 2, e2);
        AssertJUnit.assertEquals("two nonlands: two counters", 2, p1p1(e2));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
    }

    @Test
    public void overgrowth() {
        newGame();
        final List<Card> fs = forests(5);
        final Card og = hand("Overgrowth", me);
        cast(og, fs.get(0));
        AssertJUnit.assertEquals("enchant land", current(fs.get(0)), current(og).getAttachedTo());
        AssertJUnit.assertEquals("cost 2G", 3, tappedLands(me));
        untapAll(me);
        mana(fs.get(0), null);
        AssertJUnit.assertEquals("the land adds an additional GG", 3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(3, me.getManaPool().getAmountOfColor(GREEN));
        mana(fs.get(1), null);
        AssertJUnit.assertEquals("another land just its own", 4, me.getManaPool().totalMana());

        newGame();
        forests(3);
        final Card theirs = lands("Forest", 1, opp).get(0);
        cast(hand("Overgrowth", me), theirs);
        mana(theirs, null);
        AssertJUnit.assertEquals("its controller adds the extra mana", 3, opp.getManaPool().totalMana());
        AssertJUnit.assertEquals(0, me.getManaPool().totalMana());
    }

    @Test
    public void overwhelm() {
        newGame();
        final Card a = creature("Carrion Feeder", me);
        final Card b = creature("Carrion Feeder", me);
        forests(3);
        playUntil(me, PhaseType.MAIN2); // the AI convokes only after combat
        cast(hand("Overwhelm", me));
        AssertJUnit.assertTrue("convoke tapped both creatures", current(a).isTapped() && current(b).isTapped());
        AssertJUnit.assertEquals("three lands and two creatures: 2GGG", 3, tappedLands(me));
        AssertJUnit.assertEquals(404, pt(current(a)));
        AssertJUnit.assertEquals(404, pt(current(b)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.TRAMPLE) && current(b).hasKeyword(Keyword.TRAMPLE));

        newGame();
        forests(4);
        AssertJUnit.assertFalse("2GGG: four Forests are not enough", canPay(hand("Overwhelm", me).getFirstSpellAbility()));
        newGame();
        final Card c = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card ov = castPaying("Overwhelm", 5);
        AssertJUnit.assertEquals(404, pt(current(c)));
        AssertJUnit.assertTrue(in(ov, ZoneType.Graveyard));
        AssertJUnit.assertEquals("the opponent's creatures don't", 101, pt(current(theirs)));
        AssertJUnit.assertFalse(current(theirs).hasKeyword(Keyword.TRAMPLE));
    }

    @Test
    public void paleoloth() {
        newGame();
        final Card dead = grave("Arbor Elf", me);
        final Card land = grave("Forest", me);
        final Card oppDead = grave("Carrion Feeder", opp);
        final Card pal = castPaying("Paleoloth", 5);
        AssertJUnit.assertEquals(505, pt(pal));
        choices(me).targets = List.of(oppDead, land, dead);
        creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue("return up to one target creature card from my graveyard", in(dead, ZoneType.Hand));
        AssertJUnit.assertTrue("not a land card", in(land, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not the opponent's graveyard", in(oppDead, ZoneType.Graveyard));
        final Card dead2 = grave("Carrion Feeder", me);
        choices(me).targets = List.of(dead2);
        creature("Arbor Elf", me);
        AssertJUnit.assertTrue("power 1: no trigger", in(dead2, ZoneType.Graveyard));
        creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("the opponent's creature: no trigger", in(dead2, ZoneType.Graveyard));
        creature("Outcaster Trailblazer", me);
        AssertJUnit.assertTrue("power 4: no trigger", in(dead2, ZoneType.Graveyard));
        creature("Paleoloth", me);
        AssertJUnit.assertTrue("power exactly 5 counts", in(dead2, ZoneType.Hand));

        // Ward: exile five cards from your graveyard
        newGame();
        final Card p2 = creature("Paleoloth", me);
        for (int i = 0; i < 5; i++) {
            grave("Forest", opp);
        }
        lands("Forest", 1, opp);
        choices(opp).payUnless = true;
        oppCasts("Giant Growth", current(p2));
        resolve();
        AssertJUnit.assertEquals("ward paid: Giant Growth resolved", 808, pt(current(p2)));
        AssertJUnit.assertEquals("five cards exiled from their graveyard", 5, count(opp, ZoneType.Exile));

        newGame();
        final Card p3 = creature("Paleoloth", me);
        for (int i = 0; i < 4; i++) {
            grave("Forest", opp);
        }
        lands("Forest", 1, opp);
        choices(opp).payUnless = true;
        oppCasts("Giant Growth", current(p3));
        resolve();
        AssertJUnit.assertEquals("four cards can't pay ward: countered", 505, pt(current(p3)));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));
    }

    @Test
    public void peemaAetherSeer() {
        newGame();
        creature("Woolly Thoctar", me);
        creature("Ornithopter", opp);
        final Card peema = castPaying("Peema Aether-Seer", 2);
        AssertJUnit.assertEquals(202, pt(peema));
        AssertJUnit.assertEquals("the greatest power among my creatures", 6, me.getCounters(CounterEnumType.ENERGY));
        final Card target = creature("Arbor Elf", opp);
        final Card attacker = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Woolly Thoctar")).findFirst().get();
        activate(peema, "blocks this turn", target);
        AssertJUnit.assertEquals("pay EEE", 3, me.getCounters(CounterEnumType.ENERGY));
        final Combat none = new Combat(me);
        none.addAttacker(current(attacker), opp);
        AssertJUnit.assertNotNull("the target must block if able", CombatUtil.validateBlocks(none, opp));
        final Combat blocked = new Combat(me);
        blocked.addAttacker(current(attacker), opp);
        blocked.addBlocker(current(attacker), current(target));
        AssertJUnit.assertNull(CombatUtil.validateBlocks(blocked, opp));
        me.setCounters(CounterEnumType.ENERGY, 2);
        AssertJUnit.assertFalse("EE is not enough", canActivate(peema, "blocks this turn"));

        newGame();
        creature("Woolly Thoctar", opp);
        castPaying("Peema Aether-Seer", 2);
        AssertJUnit.assertEquals("its own power 2; the opponent's creature doesn't count", 2, me.getCounters(CounterEnumType.ENERGY));
    }

    @Test
    public void poisonDartFrog() {
        newGame();
        final Card f = castPaying("Poison Dart Frog", 2);
        AssertJUnit.assertEquals(101, pt(f));
        AssertJUnit.assertTrue(f.hasKeyword(Keyword.REACH));
        f.setSickness(false);
        AssertJUnit.assertEquals("T: add one mana of any colour", "WUBRG", payableColors());
        untapAll(me);
        AssertJUnit.assertFalse(current(f).hasKeyword(Keyword.DEATHTOUCH));
        activate(f, "deathtouch");
        AssertJUnit.assertTrue("2: gains deathtouch this turn", current(f).hasKeyword(Keyword.DEATHTOUCH));
    }

    @Test
    public void pounce() {
        newGame();
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Carrion Feeder", opp);
        forests(1);
        final Card pounce = hand("Pounce", me);
        AssertJUnit.assertTrue(pounce.hasFlashSupertype() && pounce.hasKeyword(Keyword.SPLIT_SECOND));
        put(me, pounce.getFirstSpellAbility(), targeting(mine, theirs));
        lands("Island", 2, opp);
        final SpellAbility leak = hand("Mana Leak", opp).getFirstSpellAbility();
        leak.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("split second", leak.canPlay());
        resolve();
        AssertJUnit.assertEquals("cost G", 1, tappedLands(me));
        AssertJUnit.assertTrue("it entered this turn: 2/2 beats 1/1", in(theirs, ZoneType.Graveyard) && in(mine, ZoneType.Battlefield));
        AssertJUnit.assertEquals("+1/+1 this turn, 1 damage from the fight", 202, pt(current(mine)));
        AssertJUnit.assertEquals(1, current(mine).getDamage());
        AssertJUnit.assertTrue(in(pounce, ZoneType.Graveyard));

        newGame();
        final Card m2 = creature("Arbor Elf", me);
        playUntil(me, PhaseType.MAIN1);
        final Card t2 = creature("Carrion Feeder", opp);
        forests(1);
        cast(hand("Pounce", me), m2, t2);
        AssertJUnit.assertTrue("it didn't enter this turn: no bonus, so both die", in(m2, ZoneType.Graveyard) && in(t2, ZoneType.Graveyard));

        newGame();
        forests(1);
        creature("Arbor Elf", me);
        creature("Carrion Feeder", opp);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Pounce", me), me));
    }

    @Test
    public void preyUpon() {
        newGame();
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Ornithopter", opp);
        final Card prey = castPaying("Prey Upon", 1, mine, theirs);
        AssertJUnit.assertTrue(in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals("it dealt damage to the other", 0, current(mine).getDamage());
        AssertJUnit.assertTrue(in(prey, ZoneType.Graveyard));

        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card big = creature("Woolly Thoctar", opp);
        castPaying("Prey Upon", 1, elf, big);
        AssertJUnit.assertTrue("each deals damage equal to its power to the other", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, current(big).getDamage());

        newGame();
        forests(1);
        library(me, "Forest");
        final Card cyc = hand("Prey Upon", me);
        activate(cyc, "Cycling");
        AssertJUnit.assertTrue(in(cyc, ZoneType.Graveyard));
        AssertJUnit.assertEquals("cycling 1", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, tappedLands(me));
    }

    @Test
    public void primalPrayers() {
        newGame();
        final Card pp = castPaying("Primal Prayers", 4);
        AssertJUnit.assertTrue(in(pp, ZoneType.Battlefield));
        AssertJUnit.assertEquals("EEE", 3, me.getCounters(CounterEnumType.ENERGY));
        final Card thoctar = hand("Woolly Thoctar", me);
        resolve();
        final SpellAbility viaEnergy = alternative(thoctar, sa -> sa.getPayCosts().hasSpecificCostType(forge.game.cost.CostPayEnergy.class));
        cast(me, viaEnergy, null);
        AssertJUnit.assertTrue("a creature with mana value 3 for E", in(thoctar, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("no mana paid", 4, tappedLands(me));
        final Card big = hand("Skarrg Goliath", me);
        resolve();
        AssertJUnit.assertTrue("mana value 5: no", current(big).getAllPossibleAbilities(me, false).stream()
                .noneMatch(sa -> sa.getPayCosts().hasSpecificCostType(forge.game.cost.CostPayEnergy.class)));
        final Card spell = hand("Giant Growth", me);
        resolve();
        AssertJUnit.assertTrue("not a creature spell", current(spell).getAllPossibleAbilities(me, false).stream()
                .noneMatch(sa -> sa.getPayCosts().hasSpecificCostType(forge.game.cost.CostPayEnergy.class)));

        // At flash speed, only the spells cast this way
        newGame();
        playUntil(opp, PhaseType.MAIN1);
        final Card elf = hand("Arbor Elf", me);
        AssertJUnit.assertFalse("a creature spell can't be cast at the opponent's main phase", canCast(elf, me));
        castPaying("Primal Prayers", 4);
        final Card elf2 = hand("Arbor Elf", me);
        resolve();
        final SpellAbility viaE = alternative(elf2, sa -> sa.getPayCosts().hasSpecificCostType(forge.game.cost.CostPayEnergy.class));
        viaE.setActivatingPlayer(me);
        AssertJUnit.assertTrue("cast this way at flash speed", viaE.canPlay());
        cast(me, viaE, null);
        AssertJUnit.assertTrue(in(elf2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, me.getCounters(CounterEnumType.ENERGY));
    }

    @Test
    public void reapAndSow() {
        newGame();
        final Card theirs = lands("Forest", 1, opp).get(0);
        choices(me).modes.add("Destroy target land");
        castPaying("Reap and Sow", 4, theirs);
        AssertJUnit.assertTrue("destroys a land", in(theirs, ZoneType.Graveyard));

        newGame();
        library(me, "Mountain");
        choices(me).modes.add("Search your library");
        choices(me).prefer = called("Mountain");
        castPaying("Reap and Sow", 4);
        AssertJUnit.assertEquals("a land card put onto the battlefield", 1, countNamed(me, ZoneType.Battlefield, "Mountain"));
        AssertJUnit.assertEquals("untapped", 4, tappedLands(me));

        newGame();
        final Card theirs2 = lands("Forest", 1, opp).get(0);
        library(me, "Mountain");
        choices(me).prefer = called("Mountain");
        forests(5);
        cast(me, withOptionalCosts(hand("Reap and Sow", me)), targeting(theirs2));
        AssertJUnit.assertEquals("entwine G: 3G and G", 5, tappedLands(me));
        AssertJUnit.assertTrue("both modes: the land is destroyed", in(theirs2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("and a land is fetched", 1, countNamed(me, ZoneType.Battlefield, "Mountain"));
    }

    @Test
    public void returnToNature() {
        newGame();
        final Card orn = creature("Ornithopter", opp);
        choices(me).modes.add("Destroy target artifact");
        final Card rtn = castPaying("Return to Nature", 2, orn);
        AssertJUnit.assertTrue(rtn.hasFlashSupertype());
        AssertJUnit.assertTrue("destroy target artifact", in(orn, ZoneType.Graveyard));

        newGame();
        final Card ench = enter("Sylvan Anthem", opp);
        choices(me).modes.add("Destroy target enchantment");
        castPaying("Return to Nature", 2, ench);
        AssertJUnit.assertTrue("destroy target enchantment", in(ench, ZoneType.Graveyard));

        newGame();
        final Card ench2 = enter("Sylvan Anthem", opp);
        final Card orn2 = creature("Ornithopter", opp);
        choices(me).modes.add("Destroy target artifact");
        castPaying("Return to Nature", 2, ench2, orn2);
        AssertJUnit.assertTrue("an artifact mode can't take an enchantment", in(ench2, ZoneType.Battlefield) && in(orn2, ZoneType.Graveyard));

        newGame();
        final Card mine = grave("Arbor Elf", me);
        final Card theirs = grave("Carrion Feeder", opp);
        choices(me).modes.add("Exile target card");
        castPaying("Return to Nature", 2, theirs);
        AssertJUnit.assertTrue("exile target card from a graveyard (the opponent's)", in(theirs, ZoneType.Exile));
        AssertJUnit.assertTrue(in(mine, ZoneType.Graveyard));

        newGame();
        final Card mine2 = grave("Arbor Elf", me);
        choices(me).modes.add("Exile target card");
        castPaying("Return to Nature", 2, mine2);
        AssertJUnit.assertTrue("or mine", in(mine2, ZoneType.Exile));

        newGame();
        forests(2);
        creature("Ornithopter", opp);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Return to Nature", me), me));
    }

    @Test
    public void riftSower() {
        newGame();
        final Card r = castPaying("Rift Sower", 3);
        AssertJUnit.assertEquals(103, pt(r));
        r.setSickness(false);
        AssertJUnit.assertEquals("T: add one mana of any colour", "WUBRG", payableColors());
        mana(r, null);
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());

        newGame();
        forests(1);
        final Card s = hand("Rift Sower", me);
        cast(me, suspend(s), null);
        AssertJUnit.assertTrue("suspended for G", in(s, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tappedLands(me));
        AssertJUnit.assertEquals("two time counters", 2, current(s).getCounters(CounterEnumType.TIME));
        choices(me).confirm = true;
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(1, current(s).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast when the last counter is removed", in(s, ZoneType.Battlefield));
        AssertJUnit.assertTrue("it has haste", current(s).hasKeyword(Keyword.HASTE));
    }

    @Test
    public void riverHeraldsBoon() {
        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card m = creature("Seeker of Sunlight", me);
        final Card boon = castPaying("River Heralds Boon", 1, a, m);
        AssertJUnit.assertTrue(boon.hasFlashSupertype());
        AssertJUnit.assertEquals("a counter on target creature", 1, p1p1(current(a)));
        AssertJUnit.assertEquals("and one on up to one target Merfolk", 1, p1p1(current(m)));

        newGame();
        final Card a2 = creature("Arbor Elf", me);
        castPaying("River Heralds Boon", 1, a2);
        AssertJUnit.assertEquals("up to one: none is fine", 1, p1p1(current(a2)));

        newGame();
        final Card a3 = creature("Arbor Elf", me);
        final Card feeder = creature("Carrion Feeder", me);
        castPaying("River Heralds Boon", 1, a3, feeder);
        AssertJUnit.assertEquals(1, p1p1(current(a3)));
        AssertJUnit.assertEquals("a non-Merfolk isn't a second target", 0, p1p1(current(feeder)));

        newGame();
        final Card m4 = creature("Seeker of Sunlight", me);
        final Card theirs = creature("Seeker of Sunlight", opp);
        castPaying("River Heralds Boon", 1, m4, theirs);
        AssertJUnit.assertEquals(1, p1p1(current(m4)));
        AssertJUnit.assertEquals("any Merfolk", 1, p1p1(current(theirs)));
    }

    @Test
    public void rootOut() {
        newGame();
        final Card orn = creature("Ornithopter", opp);
        forests(3);
        final SpellAbility ro = put(me, hand("Root Out", me).getFirstSpellAbility(), targeting(orn));
        AssertJUnit.assertEquals("cost 1GG", 3, tappedLands(me));
        lands("Island", 2, opp);
        put(opp, hand("Mana Leak", opp).getFirstSpellAbility(), targeting(ro));
        resolve();
        AssertJUnit.assertTrue("this spell can't be countered: it destroyed the artifact", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertEquals("investigate", 1, tokens(me).size());
        final Card clue = tokens(me).get(0);
        AssertJUnit.assertTrue("a Clue enchantment token", clue.getType().hasSubtype("Clue") && clue.isEnchantment());

        // Another spell is countered by the same Mana Leak
        newGame();
        final Card c = creature("Arbor Elf", me);
        forests(1);
        final SpellAbility gg = put(me, hand("Giant Growth", me).getFirstSpellAbility(), targeting(c));
        lands("Island", 2, opp);
        put(opp, hand("Mana Leak", opp).getFirstSpellAbility(), targeting(gg));
        resolve();
        AssertJUnit.assertEquals("Giant Growth was countered", 101, pt(current(c)));

        // Destroys an enchantment; not a creature
        newGame();
        final Card ench = enter("Sylvan Anthem", opp);
        castPaying("Root Out", 3, ench);
        AssertJUnit.assertTrue(in(ench, ZoneType.Graveyard));
        newGame();
        final Card creat = creature("Carrion Feeder", opp);
        final Card spell = hand("Root Out", me);
        AssertJUnit.assertFalse("a creature that isn't an artifact", canTarget(spell, me, creat));
    }

    @Test
    public void rootSnare() {
        newGame();
        final Card t = creature("Woolly Thoctar", me);
        choices(me).modes.add("Prevent all combat damage");
        final Card rs = castPaying("Root Snare", 2);
        AssertJUnit.assertTrue(rs.hasFlashSupertype());
        attack(me, null, t);
        AssertJUnit.assertEquals("combat damage prevented", 20, opp.getLife());

        newGame();
        final Card t0 = creature("Woolly Thoctar", me);
        attack(me, null, t0);
        AssertJUnit.assertEquals("without it: 6 damage", 14, opp.getLife());

        newGame();
        final Card land = grave("Mountain", opp);
        choices(me).modes.add("Put target land card");
        castPaying("Root Snare", 2, land);
        AssertJUnit.assertTrue("a land card from a graveyard enters", in(land, ZoneType.Battlefield));
        AssertJUnit.assertEquals("under my control", me, current(land).getController());

        newGame();
        final Card land2 = grave("Mountain", me);
        final Card t2 = creature("Woolly Thoctar", me);
        forests(5);
        cast(me, withOptionalCosts(hand("Root Snare", me)), targeting(land2));
        AssertJUnit.assertEquals("entwine 2G: 1G and 2G", 5, tappedLands(me));
        AssertJUnit.assertTrue("both modes: the land", in(land2, ZoneType.Battlefield));
        attack(me, null, t2);
        AssertJUnit.assertEquals("and the combat damage", 20, opp.getLife());
    }

    @Test
    public void rotShambler() {
        newGame();
        final Card rot = creature("Rot Shambler", me);
        AssertJUnit.assertEquals(102, pt(rot));
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Carrion Feeder", opp);
        kill(a);
        AssertJUnit.assertEquals("another creature dies", 1, p1p1(current(rot)));
        kill(b);
        AssertJUnit.assertEquals("the opponent's too", 2, p1p1(current(rot)));
        AssertJUnit.assertEquals(304, pt(current(rot)));
        final int life = me.getLife();
        kill(rot);
        AssertJUnit.assertEquals("when it dies, gain life equal to its power", life + 3, me.getLife());

        newGame();
        final Card r2 = creature("Rot Shambler", me);
        final int l2 = me.getLife();
        kill(r2);
        AssertJUnit.assertEquals(l2 + 1, me.getLife());
        AssertJUnit.assertEquals("it doesn't count itself", 0, p1p1(current(r2)));
    }

    @Test
    public void sakuraTribeScout() {
        newGame();
        final Card s = creature("Sakura-Tribe Scout", me);
        AssertJUnit.assertEquals(101, pt(s));
        final Card land = hand("Forest", me);
        final Card feeder = hand("Carrion Feeder", me);
        choices(me).confirm = true;
        choices(me).prefer = is(land, feeder);
        activate(s, "land card from your hand");
        AssertJUnit.assertTrue("a land card from my hand enters", in(land, ZoneType.Battlefield));
        AssertJUnit.assertTrue("only a land card", in(feeder, ZoneType.Hand));
        AssertJUnit.assertTrue(current(s).isTapped());
        AssertJUnit.assertFalse("T: once", canActivate(s, "land card from your hand"));

        newGame();
        final Card s2 = creature("Sakura-Tribe Scout", me);
        final Card land2 = hand("Forest", me);
        choices(me).confirm = false;
        activate(s2, "land card from your hand");
        AssertJUnit.assertTrue("you may: none", in(land2, ZoneType.Hand));
    }

    @Test
    public void satyrWayfinder() {
        newGame();
        library(me, "Woolly Thoctar", "Woolly Thoctar", "Forest", "Woolly Thoctar");
        choices(me).confirm = true;
        choices(me).prefer = called("Forest");
        final Card w = castPaying("Satyr Wayfinder", 2);
        AssertJUnit.assertEquals(101, pt(w));
        AssertJUnit.assertEquals("a land card from among the top four", 1, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertEquals("the rest into the graveyard", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("four cards left the library", 10, count(me, ZoneType.Library));

        newGame();
        library(me, "Forest", "Woolly Thoctar", "Woolly Thoctar", "Woolly Thoctar", "Woolly Thoctar");
        choices(me).confirm = true;
        choices(me).prefer = called("Forest");
        castPaying("Satyr Wayfinder", 2);
        AssertJUnit.assertEquals("the fifth card isn't revealed", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(4, count(me, ZoneType.Graveyard));

        newGame();
        forests(1);
        library(me, "Setessan Oathsworn");
        choices(me).prefer = called("Setessan Oathsworn");
        final Card cyc = hand("Satyr Wayfinder", me);
        activate(cyc, "cycling");
        AssertJUnit.assertTrue(in(cyc, ZoneType.Graveyard));
        AssertJUnit.assertTrue("Satyrcycling finds a Satyr", owns(me, ZoneType.Hand, "Setessan Oathsworn"));
        AssertJUnit.assertEquals(1, tappedLands(me));
    }

    @Test
    public void scapeshift() {
        newGame();
        final List<Card> fs = forests(6);
        library(me, "Mountain", "Mountain", "Mountain", "Mountain", "Mountain");
        choices(me).confirm = true;
        choices(me).prefer = is(fs.get(0), fs.get(1), fs.get(2)).or(called("Mountain"));
        cast(hand("Scapeshift", me));
        AssertJUnit.assertEquals("three lands sacrificed", 3, countNamed(me, ZoneType.Graveyard, "Forest"));
        AssertJUnit.assertEquals("three land cards fetched", 3, countNamed(me, ZoneType.Battlefield, "Mountain"));
        AssertJUnit.assertTrue("tapped", me.getCardsIn(ZoneType.Battlefield).stream()
                .filter(c -> named(c, "Mountain")).allMatch(c -> current(c).isTapped()));
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Library, "Mountain"));

        newGame();
        forests(4);
        library(me, "Mountain", "Mountain");
        choices(me).confirm = true;
        choices(me).prefer = e -> false;
        cast(hand("Scapeshift", me));
        AssertJUnit.assertEquals("any number: none", 4, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Mountain"));

        newGame();
        final List<Card> all = forests(4);
        library(me, "Mountain", "Mountain", "Mountain");
        choices(me).confirm = true;
        choices(me).prefer = is(all.toArray(new Card[0])).or(called("Mountain"));
        cast(hand("Scapeshift", me));
        AssertJUnit.assertEquals("all four sacrificed: up to that many, only three to find", 3, countNamed(me, ZoneType.Battlefield, "Mountain"));
    }

    @Test
    public void scatterTheSeeds() {
        newGame();
        final int life = me.getLife();
        final Card s = castPaying("Scatter the Seeds", 5);
        AssertJUnit.assertTrue(s.hasFlashSupertype());
        AssertJUnit.assertEquals("three Saprolings", 3, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertTrue(t.getType().hasSubtype("Saproling") && t.isGreen());
            AssertJUnit.assertEquals(101, pt(t));
        }
        AssertJUnit.assertEquals("gain 3 life", life + 3, me.getLife());

        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Carrion Feeder", me);
        forests(3);
        playUntil(me, PhaseType.MAIN2); // the AI convokes only after combat
        cast(hand("Scatter the Seeds", me));
        AssertJUnit.assertTrue("convoke tapped both creatures", current(a).isTapped() && current(b).isTapped());
        AssertJUnit.assertEquals("3GG: three lands and two creatures", 3, tappedLands(me));
        AssertJUnit.assertEquals(3, tokens(me).size());

        newGame();
        forests(5);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Scatter the Seeds", me), me));
    }

    @Test
    public void scattershotArcher() {
        newGame();
        final Card archer = creature("Scattershot Archer", me);
        AssertJUnit.assertEquals(102, pt(archer));
        final Card orn = creature("Ornithopter", opp);
        final Card mineFlyer = creature("Ornithopter", me);
        final Card ground = creature("Carrion Feeder", opp);
        activate(archer, "damage to each creature with flying");
        AssertJUnit.assertEquals("each creature with flying", 1, current(orn).getDamage());
        AssertJUnit.assertEquals("mine too", 1, current(mineFlyer).getDamage());
        AssertJUnit.assertEquals(0, current(ground).getDamage());
        AssertJUnit.assertEquals("not itself", 0, current(archer).getDamage());
        AssertJUnit.assertTrue(current(archer).isTapped());
        untapAll(me);
        activate(archer, "damage to each creature with flying");
        AssertJUnit.assertTrue("2 damage kills a 0/2", in(orn, ZoneType.Graveyard) && in(mineFlyer, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(ground, ZoneType.Battlefield));
    }

    @Test
    public void scurryOak() {
        newGame();
        final Card oak = creature("Scurry Oak", me);
        AssertJUnit.assertEquals(102, pt(oak));
        AssertJUnit.assertTrue(oak.hasKeyword(Keyword.EVOLVE));
        creature("Skullwinder", me);
        AssertJUnit.assertEquals("greater toughness: evolve", 1, p1p1(current(oak)));
        AssertJUnit.assertEquals("a +1/+1 counter makes a Squirrel", 1, tokens(me).size());
        final Card sq = tokens(me).get(0);
        AssertJUnit.assertTrue(sq.getType().hasSubtype("Squirrel") && sq.isGreen());
        AssertJUnit.assertEquals(101, pt(sq));
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals("a smaller creature: no evolve", 1, p1p1(current(oak)));
        creature("Woolly Thoctar", opp);
        AssertJUnit.assertEquals("the opponent's: no", 1, p1p1(current(oak)));
        creature("Woolly Thoctar", me);
        AssertJUnit.assertEquals(2, p1p1(current(oak)));
        AssertJUnit.assertEquals(2, tokens(me).size());
        forests(1);
        cast(hand("River Heralds Boon", me), oak);
        AssertJUnit.assertEquals("a counter from another source", 3, p1p1(current(oak)));
        AssertJUnit.assertEquals(3, tokens(me).size());
    }

    @Test
    public void seedOfHope() {
        // Mill three, put a milled land into hand: gain 3 life. (Giant Growth, a sorcery, can't be chosen.)
        newGame();
        library(me, "Giant Growth", "Arbor Elf", "Forest");
        final Card land = top(me);
        choices(me).prefer = is(land);
        final int life = me.getLife();
        final Card seed = castPaying("Seed of Hope", 0);
        AssertJUnit.assertTrue(seed.hasFlashSupertype());
        AssertJUnit.assertEquals("no mana cost", 0, tappedLands(me));
        AssertJUnit.assertTrue("the land milled this way is put into hand", in(land, ZoneType.Hand));
        AssertJUnit.assertEquals("gain 3 life because the card was a land", life + 3, me.getLife());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("three milled: library 10 + 3 - 3", 10, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("the creature and the sorcery stay in the graveyard", 2, count(me, ZoneType.Graveyard));

        // A nonland nonsorcery card chosen: no life gain. The sorcery still can't be chosen.
        newGame();
        library(me, "Giant Growth", "Giant Growth", "Arbor Elf");
        choices(me).prefer = e -> true;
        final int life2 = me.getLife();
        castPaying("Seed of Hope", 0);
        AssertJUnit.assertTrue("the creature is put into hand", owns(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals("no life gained: the card wasn't a land", life2, me.getLife());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the two sorceries can't be chosen, plus the spell", 3, count(me, ZoneType.Graveyard));

        // All three milled are sorceries: nothing is put into hand and no life is gained.
        newGame();
        library(me, "Giant Growth", "Giant Growth", "Giant Growth");
        choices(me).prefer = e -> true;
        final int life3 = me.getLife();
        castPaying("Seed of Hope", 0);
        AssertJUnit.assertEquals("no nonsorcery card to put into hand", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("no life gained", life3, me.getLife());
        AssertJUnit.assertEquals("three milled plus the spell", 4, count(me, ZoneType.Graveyard));

        newGame();
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Seed of Hope", me), me));
    }

    @Test
    public void seekerOfSkybreak() {
        newGame();
        final Card s = creature("Seeker of Skybreak", me);
        AssertJUnit.assertEquals(202, pt(s));
        final Card other = creature("Arbor Elf", me);
        other.setTapped(true);
        activate(s, "Untap another target creature", other);
        AssertJUnit.assertFalse("untapped another creature", current(other).isTapped());
        AssertJUnit.assertTrue(current(s).isTapped());
        final SpellAbility ab = ability(current(s), "Untap another target creature");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertFalse("another: not itself", ab.canTarget(current(s)));
        AssertJUnit.assertTrue(ab.canTarget(current(other)));

        newGame();
        forests(1);
        final Card d = hand("Seeker of Skybreak", me);
        cast(me, alternative(d, SpellAbility::isDash), null);
        AssertJUnit.assertEquals("dash G", 1, tappedLands(me));
        AssertJUnit.assertTrue("dash: haste", current(d).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("returned at the end step", in(d, ZoneType.Hand));

        newGame();
        castPaying("Seeker of Skybreak", 2);
    }

    @Test
    public void seekerOfSunlight() {
        newGame();
        final Card s = castPaying("Seeker of Sunlight", 1);
        AssertJUnit.assertEquals(101, pt(s));
        forests(2);
        library(me, "Woolly Thoctar", "Forest");
        activate(s, "explores");
        AssertJUnit.assertEquals("a land to the hand", 1, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertEquals(0, p1p1(current(s)));
        AssertJUnit.assertEquals("1G", 3, tappedLands(me));
        forests(2);
        library(me, "Woolly Thoctar");
        activate(s, "explores");
        AssertJUnit.assertEquals("a nonland: a +1/+1 counter", 1, p1p1(current(s)));
        AssertJUnit.assertEquals(202, pt(current(s)));

        // Not at flash speed
        newGame();
        final Card s2 = creature("Seeker of Sunlight", me);
        final Card c = creature("Arbor Elf", me);
        forests(3);
        AssertJUnit.assertTrue("my main phase, empty stack", canActivate(s2, "explores"));
        put(me, hand("Giant Growth", me).getFirstSpellAbility(), targeting(c));
        AssertJUnit.assertFalse("not with a spell on the stack", canActivate(s2, "explores"));
        resolve();
        AssertJUnit.assertTrue(canActivate(s2, "explores"));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not on the opponent's turn", canActivate(s2, "explores"));
    }

    @Test
    public void selesnyaEulogist() {
        newGame();
        final Card tok = addToken("g_1_1_saproling", me);
        final Card dead = grave("Woolly Thoctar", opp);
        final Card eul = creature("Selesnya Eulogist", me);
        AssertJUnit.assertEquals(303, pt(eul));
        forests(3);
        activate(eul, "Exile target creature card", dead);
        AssertJUnit.assertEquals("2G", 3, tappedLands(me));
        AssertJUnit.assertTrue("exile target creature card from a graveyard", in(dead, ZoneType.Exile));
        AssertJUnit.assertEquals("then populate: a copy of the token", 2, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).stream().allMatch(t -> t.getType().hasSubtype("Saproling") && pt(t) == 101));
        AssertJUnit.assertTrue(in(tok, ZoneType.Battlefield));

        newGame();
        final Card dead2 = grave("Woolly Thoctar", me);
        final Card eul2 = creature("Selesnya Eulogist", me);
        forests(3);
        activate(eul2, "Exile target creature card", dead2);
        AssertJUnit.assertTrue(in(dead2, ZoneType.Exile));
        AssertJUnit.assertEquals("no creature token: nothing to populate", 0, tokens(me).size());

        newGame();
        final Card land = grave("Forest", opp);
        final Card eul3 = creature("Selesnya Eulogist", me);
        final SpellAbility ab = ability(current(eul3), "Exile target creature card");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a creature card only", ab.canTarget(land));
    }

    @Test
    public void setessanOathsworn() {
        newGame();
        final Card o = creature("Setessan Oathsworn", me);
        AssertJUnit.assertEquals(101, pt(o));
        forests(2);
        cast(hand("Giant Growth", me), o);
        AssertJUnit.assertEquals("heroic: two +1/+1 counters", 2, p1p1(current(o)));
        AssertJUnit.assertEquals("and Giant Growth", 606, pt(current(o)));
        cast(hand("Giant Growth", me), o);
        AssertJUnit.assertEquals(4, p1p1(current(o)));

        newGame();
        final Card o2 = creature("Setessan Oathsworn", me);
        final Card other = creature("Arbor Elf", me);
        forests(1);
        cast(hand("Giant Growth", me), other);
        AssertJUnit.assertEquals("a spell that doesn't target it", 0, p1p1(current(o2)));

        newGame();
        final Card o3 = creature("Setessan Oathsworn", me);
        lands("Forest", 1, opp);
        oppCasts("Giant Growth", current(o3));
        resolve();
        AssertJUnit.assertEquals("the opponent's spell isn't mine", 0, p1p1(current(o3)));
        AssertJUnit.assertEquals(404, pt(current(o3)));
    }

    @Test
    public void sharedSummons() {
        newGame();
        library(me, "Woolly Thoctar", "Woolly Thoctar", "Arbor Elf", "Forest");
        choices(me).prefer = e -> e instanceof Card && ((Card) e).isCreature();
        final Card s = castPaying("Shared Summons", 5);
        AssertJUnit.assertTrue(s.hasFlashSupertype());
        AssertJUnit.assertEquals("up to two creature cards", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("with different names", 2, me.getCardsIn(ZoneType.Hand).stream().map(Card::getName).distinct().count());
        AssertJUnit.assertEquals("not the land", 0, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertTrue(owns(me, ZoneType.Hand, "Arbor Elf"));

        newGame();
        choices(me).prefer = e -> e instanceof Card && ((Card) e).isCreature();
        castPaying("Shared Summons", 5);
        AssertJUnit.assertEquals("only one name in the library: one card", 1, count(me, ZoneType.Hand));

        newGame();
        forests(5);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Shared Summons", me), me));
    }

    @Test
    public void skarrgGoliath() {
        newGame();
        final Card g = castPaying("Skarrg Goliath", 5);
        AssertJUnit.assertEquals(909, pt(g));
        AssertJUnit.assertTrue(g.hasKeyword(Keyword.TRAMPLE));

        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card idle = creature("Carrion Feeder", me);
        attackThen(a);
        forests(5);
        final Card gol = hand("Skarrg Goliath", me);
        final SpellAbility br = ability(current(gol), "Target attacking creature");
        br.setActivatingPlayer(me);
        AssertJUnit.assertFalse("an attacking creature only", br.canTarget(current(idle)));
        activate(gol, "Target attacking creature", a);
        AssertJUnit.assertEquals("bloodrush 3GG", 5, tappedLands(me));
        AssertJUnit.assertTrue("discarded", in(gol, ZoneType.Graveyard));
        AssertJUnit.assertEquals("+9/+9", 1010, pt(current(a)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.TRAMPLE));
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("10 combat damage", 10, opp.getLife());
    }

    @Test
    public void skarrganPitSkulk() {
        newGame();
        damage(creature("Woolly Thoctar", me), opp, 1, false);
        final Card p = castPaying("Skarrgan Pit-Skulk", 1);
        AssertJUnit.assertEquals("an opponent was dealt damage: a counter", 1, p1p1(p));
        AssertJUnit.assertEquals(202, pt(p));

        newGame();
        final Card p2 = castPaying("Skarrgan Pit-Skulk", 1);
        AssertJUnit.assertEquals("no damage: no counter", 0, p1p1(p2));
        AssertJUnit.assertEquals(101, pt(p2));

        newGame();
        final Card p3 = creature("Skarrgan Pit-Skulk", me);
        final Card zero = creature("Ornithopter", opp);
        final Card one = creature("Arbor Elf", opp);
        AssertJUnit.assertFalse("power 0 < 1: can't block", CombatUtil.canBlock(current(p3), current(zero)));
        AssertJUnit.assertTrue("power 1: can block", CombatUtil.canBlock(current(p3), current(one)));
        addCounters(p3, CounterEnumType.P1P1, 1);
        resolve();
        AssertJUnit.assertFalse("power 2: now 1 < 2", CombatUtil.canBlock(current(p3), current(one)));
        final Card big = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("power 6 can", CombatUtil.canBlock(current(p3), current(big)));
    }

    @Test
    public void skullwinder() {
        newGame();
        final Card mine = grave("Forest", me);
        final Card theirs = grave("Arbor Elf", opp);
        final Card theirs2 = grave("Carrion Feeder", opp);
        choices(me).targets = List.of(mine);
        choices(opp).prefer = is(theirs);
        forests(3);
        final Card s = hand("Skullwinder", me);
        cast(s);
        AssertJUnit.assertEquals(103, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertTrue("return target card from my graveyard to my hand", in(mine, ZoneType.Hand));
        AssertJUnit.assertTrue("the opponent returns a card of their choice", in(theirs, ZoneType.Hand));
        AssertJUnit.assertTrue(in(theirs2, ZoneType.Graveyard));

        newGame();
        final Card theirs3 = grave("Arbor Elf", opp);
        choices(me).targets = List.of(theirs3);
        castPaying("Skullwinder", 3);
        AssertJUnit.assertTrue("no card in my graveyard: no target, nothing returns", in(theirs3, ZoneType.Graveyard));

        newGame();
        final Card mine4 = grave("Arbor Elf", me);
        choices(me).targets = List.of(mine4);
        castPaying("Skullwinder", 3);
        AssertJUnit.assertTrue("the opponent's graveyard is empty", in(mine4, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));
    }

    @Test
    public void skyshroudClaim() {
        newGame();
        library(me, "Mountain", "Forest", "Forest", "Forest");
        choices(me).prefer = called("Forest");
        castPaying("Skyshroud Claim", 4);
        AssertJUnit.assertEquals("up to two Forest cards: 4 + 2", 6, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals("untapped", 4, tappedLands(me));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Library, "Forest"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Library, "Mountain"));

        newGame();
        library(me, "Mountain", "Mountain");
        choices(me).prefer = e -> true;
        castPaying("Skyshroud Claim", 4);
        AssertJUnit.assertEquals("Forest cards only", 0, countNamed(me, ZoneType.Battlefield, "Mountain"));
    }

    @Test
    public void slaughterhorn() {
        newGame();
        final Card h = castPaying("Slaughterhorn", 3);
        AssertJUnit.assertEquals(303, pt(h));

        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card idle = creature("Carrion Feeder", me);
        attackThen(a);
        forests(1);
        final Card horn = hand("Slaughterhorn", me);
        final SpellAbility br = ability(current(horn), "Target attacking creature");
        br.setActivatingPlayer(me);
        AssertJUnit.assertFalse("an attacking creature only", br.canTarget(current(idle)));
        activate(horn, "Target attacking creature", a);
        AssertJUnit.assertEquals("bloodrush G", 1, tappedLands(me));
        AssertJUnit.assertTrue("discarded", in(horn, ZoneType.Graveyard));
        AssertJUnit.assertEquals("+3/+3", 404, pt(current(a)));
        AssertJUnit.assertFalse("no trample", current(a).hasKeyword(Keyword.TRAMPLE));
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals(16, opp.getLife());
    }

    @Test
    public void slimeMolding() {
        newGame();
        forests(4);
        library(me, "Forest");
        final Card sm = hand("Slime Molding", me);
        sm.getFirstSpellAbility().setXManaCostPaid(3);
        cast(sm);
        AssertJUnit.assertEquals("X = 3 and G", 4, tappedLands(me));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card ooze = tokens(me).get(0);
        AssertJUnit.assertTrue(ooze.getType().hasSubtype("Ooze") && ooze.isGreen());
        AssertJUnit.assertEquals("X +1/+1 counters", 3, p1p1(ooze));
        AssertJUnit.assertEquals(303, pt(ooze));
        AssertJUnit.assertEquals("draw a card", 1, count(me, ZoneType.Hand));

        newGame();
        forests(1);
        final Card sm0 = hand("Slime Molding", me);
        sm0.getFirstSpellAbility().setXManaCostPaid(0);
        cast(sm0);
        AssertJUnit.assertTrue("X = 0: a 0/0 dies", tokens(me).isEmpty());
        AssertJUnit.assertEquals("still draws", 1, count(me, ZoneType.Hand));
    }

    @Test
    public void spiderUmbra() {
        newGame();
        forests(2);
        final Card c = creature("Carrion Feeder", me);
        playUntil(opp, PhaseType.MAIN1);
        final Card sp = hand("Spider Umbra", me);
        AssertJUnit.assertTrue("flash", canCast(sp, me));
        cast(sp, c);
        AssertJUnit.assertEquals(1, tappedLands(me));
        AssertJUnit.assertEquals("+1/+1", 202, pt(current(c)));
        AssertJUnit.assertTrue("and reach", current(c).hasKeyword(Keyword.REACH));
        kill(c);
        AssertJUnit.assertTrue("umbra armor", in(c, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, current(c).getDamage());
        AssertJUnit.assertTrue(in(sp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(101, pt(current(c)));
    }

    @Test
    public void splendidReclamation() {
        newGame();
        final Card f = grave("Forest", me);
        final Card m = grave("Mountain", me);
        final Card elf = grave("Arbor Elf", me);
        final Card theirs = grave("Forest", opp);
        forests(4);
        cast(hand("Splendid Reclamation", me));
        AssertJUnit.assertEquals("3G and two land cards returned tapped", 6, tappedLands(me));
        AssertJUnit.assertTrue("all my land cards return tapped", in(f, ZoneType.Battlefield) && current(f).isTapped());
        AssertJUnit.assertTrue(in(m, ZoneType.Battlefield) && current(m).isTapped());
        AssertJUnit.assertTrue("not other cards", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not the opponent's", in(theirs, ZoneType.Graveyard));
    }

    @Test
    public void sporeFrog() {
        newGame();
        final Card frog = creature("Spore Frog", me);
        final Card t = creature("Woolly Thoctar", me);
        AssertJUnit.assertEquals(101, pt(frog));
        activate(frog, "Prevent all combat damage");
        AssertJUnit.assertTrue("sacrificed", in(frog, ZoneType.Graveyard));
        attack(me, null, t);
        AssertJUnit.assertEquals("no combat damage", 20, opp.getLife());

        newGame();
        final Card t2 = creature("Woolly Thoctar", me);
        attack(me, null, t2);
        AssertJUnit.assertEquals(14, opp.getLife());
    }

    @Test
    public void sporecrownThallid() {
        newGame();
        final Card rot = creature("Rot Shambler", me);
        final Card elf = creature("Arbor Elf", me);
        final Card oppRot = creature("Rot Shambler", opp);
        final Card sap = addToken("g_1_1_saproling", me);
        final Card oppSap = addToken("g_1_1_saproling", opp);
        final Card t = castPaying("Sporecrown Thallid", 2);
        AssertJUnit.assertEquals("itself isn't a Saproling", 202, pt(t));
        AssertJUnit.assertEquals("a counter on each other Fungus I control", 1, p1p1(current(rot)));
        AssertJUnit.assertEquals(0, p1p1(current(elf)));
        AssertJUnit.assertEquals("not the opponent's", 0, p1p1(current(oppRot)));
        AssertJUnit.assertEquals("Saprolings I control get +1/+1", 202, pt(current(sap)));
        AssertJUnit.assertEquals("not the opponent's", 101, pt(current(oppSap)));
        forests(2);
        creature("Sporecrown Thallid", me);
        AssertJUnit.assertEquals("another Thallid is another Fungus", 1, p1p1(current(t)));
        AssertJUnit.assertEquals("each Thallid gives +1/+1", 303, pt(current(sap)));
        kill(t);
        AssertJUnit.assertEquals(202, pt(current(sap)));
        kill(me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Sporecrown Thallid")).findFirst().get());
        AssertJUnit.assertEquals("without them", 101, pt(current(sap)));
    }

    @Test
    public void springLeafAvenger() {
        newGame();
        forests(4);
        final Card atk = creature("Carrion Feeder", me);
        final Card sorcery = grave("Prey Upon", me);
        final Card elf = grave("Arbor Elf", me);
        choices(me).targets = List.of(sorcery, elf);
        final Card av = ninjutsu("Spring-Leaf Avenger", atk);
        AssertJUnit.assertEquals("ninjutsu 3G", 4, tappedLands(me));
        AssertJUnit.assertEquals(605, pt(current(av)));
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("6 combat damage", 14, opp.getLife());
        AssertJUnit.assertTrue("returned a nonsorcery card", in(elf, ZoneType.Hand));
        AssertJUnit.assertTrue("not a sorcery card", in(sorcery, ZoneType.Graveyard));

        newGame();
        castPaying("Spring-Leaf Avenger", 5);
    }

    @Test
    public void stalkingDrone() {
        newGame();
        final Card d = castPaying("Stalking Drone", 1);
        AssertJUnit.assertEquals(102, pt(d));
        AssertJUnit.assertTrue("devoid", d.isColorless());
        AssertJUnit.assertTrue(d.hasKeyword(Keyword.INGEST));
        d.setSickness(false);
        lands("Wastes", 1, me);
        activate(d, "+2/+2");
        AssertJUnit.assertEquals("C: +2/+2", 304, pt(current(d)));
        lands("Wastes", 1, me);
        AssertJUnit.assertFalse("only once each turn", canActivate(d, "+2/+2"));
        attack(me, null, d);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals("ingest: the top two cards exiled", 2, count(opp, ZoneType.Exile));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 102, pt(current(d)));
        AssertJUnit.assertTrue("again on the next turn", canActivate(d, "+2/+2"));
    }

    @Test
    public void strengthOfThePack() {
        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Carrion Feeder", me);
        final Card theirs = creature("Ornithopter", opp);
        final Card sp = castPaying("Strength of the Pack", 4);
        AssertJUnit.assertTrue(sp.hasFlashSupertype());
        AssertJUnit.assertEquals("a counter on each creature I control", 1, p1p1(current(a)));
        AssertJUnit.assertEquals(1, p1p1(current(b)));
        AssertJUnit.assertEquals(0, p1p1(current(theirs)));
        AssertJUnit.assertTrue("rebound: exiled as it resolves", in(sp, ZoneType.Exile));
        final Card c = creature("Woolly Thoctar", me);
        choices(me).confirm = true;
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertEquals("cast again at the next upkeep", 2, p1p1(current(a)));
        AssertJUnit.assertEquals(1, p1p1(current(c)));
        AssertJUnit.assertTrue(in(sp, ZoneType.Graveyard));

        newGame();
        forests(4);
        creature("Arbor Elf", me);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Strength of the Pack", me), me));
    }

    @Test
    public void summerBloom() {
        newGame();
        final List<Card> ls = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ls.add(hand("Forest", me));
        }
        forests(2);
        cast(hand("Summer Bloom", me));
        AssertJUnit.assertEquals("cost 1G", 2, tappedLands(me));
        for (int i = 0; i < 4; i++) {
            AssertJUnit.assertTrue("land play " + (i + 1) + " of 4", me.canPlayLand(ls.get(i), false, null));
            me.playLand(ls.get(i), null);
        }
        AssertJUnit.assertFalse("up to three additional: the fifth can't be played", me.canPlayLand(ls.get(4), false, null));

        newGame();
        final Card l1 = hand("Forest", me);
        final Card l2 = hand("Forest", me);
        me.playLand(l1, null);
        AssertJUnit.assertFalse("without it, one land a turn", me.canPlayLand(l2, false, null));
    }

    @Test
    public void swiftWarden() {
        newGame();
        final Card merf = creature("Seeker of Sunlight", me);
        choices(me).targets = List.of(merf);
        forests(3);
        final Card w = hand("Swift Warden", me);
        AssertJUnit.assertTrue(w.hasFlashSupertype());
        cast(w);
        AssertJUnit.assertEquals("cost 1GG", 3, tappedLands(me));
        AssertJUnit.assertEquals(303, pt(current(w)));
        AssertJUnit.assertTrue("target Merfolk gains hexproof this turn", current(merf).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse("the opponent can't target it", canTarget(hand("Giant Growth", opp), opp, current(merf)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("only this turn", current(merf).hasKeyword(Keyword.HEXPROOF));

        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card w2 = enter("Swift Warden", me);
        AssertJUnit.assertFalse("a Merfolk only", current(elf).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue("it can target itself", current(w2).hasKeyword(Keyword.HEXPROOF));

        newGame();
        final Card theirs = creature("Seeker of Sunlight", opp);
        final Card w3 = enter("Swift Warden", me);
        AssertJUnit.assertFalse("a Merfolk I control", current(theirs).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue(current(w3).hasKeyword(Keyword.HEXPROOF));

        newGame();
        forests(3);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Swift Warden", me), me));
    }

    /** Counts the scries of a game. */
    public static final class Scries {
        int total;

        @com.google.common.eventbus.Subscribe
        public void onScry(final forge.game.event.GameEventScry e) {
            total += e.toTop() + e.toBottom();
        }
    }

    @Test
    public void sylvanAnthem() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card feeder = creature("Carrion Feeder", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card an = castPaying("Sylvan Anthem", 2);
        AssertJUnit.assertTrue(in(an, ZoneType.Battlefield));
        AssertJUnit.assertEquals("green creatures I control get +1/+1", 202, pt(current(elf)));
        AssertJUnit.assertEquals("not a black one", 101, pt(current(feeder)));
        AssertJUnit.assertEquals("not the opponent's", 101, pt(current(theirs)));

        final Scries s = new Scries();
        game.subscribeToEvents(s);
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals("a green creature enters: scry 1", 1, s.total);
        creature("Carrion Feeder", me);
        AssertJUnit.assertEquals("not a black creature", 1, s.total);
        creature("Arbor Elf", opp);
        AssertJUnit.assertEquals("not the opponent's", 1, s.total);
        creature("Woolly Thoctar", me);
        AssertJUnit.assertEquals("a multicolour creature that is green", 2, s.total);
    }

    @Test
    public void sylvanRanger() {
        newGame();
        library(me, "Wastes", "Forest");
        choices(me).confirm = true;
        choices(me).prefer = e -> true;
        final Card r = castPaying("Sylvan Ranger", 2);
        AssertJUnit.assertTrue(r.hasFlashSupertype());
        AssertJUnit.assertEquals(101, pt(r));
        AssertJUnit.assertEquals("a basic-typed land card to my hand", 1, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        newGame();
        library(me, "Wastes");
        choices(me).confirm = true;
        choices(me).prefer = e -> true;
        castPaying("Sylvan Ranger", 2);
        AssertJUnit.assertEquals("Wastes has no basic land type", 0, count(me, ZoneType.Hand));

        newGame();
        library(me, "Forest");
        choices(me).confirm = false;
        castPaying("Sylvan Ranger", 2);
        AssertJUnit.assertEquals("you may: none", 0, count(me, ZoneType.Hand));

        newGame();
        forests(2);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Sylvan Ranger", me), me));
    }

    @Test
    public void sylvanScrying() {
        newGame();
        library(me, "Woolly Thoctar", "Mountain", "Wastes");
        choices(me).prefer = called("Mountain");
        castPaying("Sylvan Scrying", 1);
        AssertJUnit.assertTrue("a land card to my hand", owns(me, ZoneType.Hand, "Mountain"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        newGame();
        library(me, "Wastes");
        choices(me).prefer = e -> true;
        castPaying("Sylvan Scrying", 1);
        AssertJUnit.assertTrue("any land card", owns(me, ZoneType.Hand, "Wastes"));

        newGame();
        choices(me).prefer = e -> true;
        castPaying("Sylvan Scrying", 1);
        AssertJUnit.assertEquals("a land card only", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void tajuruPathwarden() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card feeder = creature("Carrion Feeder", me);
        final Card theirs = creature("Arbor Elf", opp);
        forests(4);
        final Card t = hand("Tajuru Pathwarden", me);
        cast(t);
        AssertJUnit.assertEquals(504, pt(current(t)));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.TRAMPLE) && current(t).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals("return a land I control to my hand", 3, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertTrue("other Elves I control have vigilance", current(elf).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertFalse(current(feeder).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertFalse("not the opponent's", current(theirs).hasKeyword(Keyword.VIGILANCE));
        attack(me, null, elf);
        AssertJUnit.assertFalse("it attacked without tapping", current(elf).isTapped());
        AssertJUnit.assertEquals(19, opp.getLife());
    }
}
