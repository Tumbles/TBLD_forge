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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Placeholder cards that the old decklists use most, seventh batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards7Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Savagery Charm", "Silver Myr", "Field Researcher", "Veteran Roilsage", "Crop Watcher",
            "Dack Greatest Thief in the Multiverse", "Spiral into Madness", "Usurp", "Winter Charm", "Synethvalia",
            "Armageddons Arrival", "Blood Cult Ritualist", "Bloodshiv", "Corsairs Cove", "Den of Thraxes",
            "Doomsday Automaton", "Elvish Exemplar", "Goblin Packleader", "Gym Leader", "Master the Cosmos",
            "Midnight Errand", "Moonrise Envoy", "Navigators Bauble", "Nessian Wilds", "Nivix Cyclops", "Occlude",
            "Primeval Hydra", "Regal Comfort", "Seed Mystic", "Skull Skaab", "Smokestack", "Spellheart Chimera",
            "Stinky Bog", "Summoning Stone", "Temporal Contortion", "Terramystica", "The Rack", "Tranquil Ascetic",
            "Tumble Down", "Woopip Sage", "Flitting Sentry", "Heinous Offering", "Sporescatter Mycoid",
            "Unsettling Embrace", "Unyielding Formation", "Vastwood Awakening", "Woopip Scrounger",
            "Worldsoul Evangel", "Bog Rebirth", "Brainblast", "Burial Chamber", "Dazzling Zebracorn",
            "Diregraf Wrigglers", "Counterflagerate", "Backwood Cottage");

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

    private int pool(final Player p, final int color) {
        return p.getManaPool().getAmountOfColor((byte) color);
    }

    private boolean canPlay(final SpellAbility sa) {
        sa.setActivatingPlayer(sa.getHostCard().getController());
        return sa.canPlay();
    }

    private boolean canActivate(final SpellAbility sa) {
        final Player p = sa.getHostCard().getController();
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(sa.getHostCard(), p);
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

    private long foods(final Player p) {
        return tokens(p).stream().filter(c -> c.getType().hasSubtype("Food")).count();
    }

    private long treasures(final Player p) {
        return tokens(p).stream().filter(c -> c.getType().hasSubtype("Treasure")).count();
    }

    private long saprolings(final Player p) {
        return tokens(p).stream().filter(c -> c.getType().hasCreatureType("Saproling")).count();
    }

    // ------------------------------------------------------------------------------------------------------------

    @Test
    public void savageryCharm() {
        newGame();
        lands("Mountain", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).modes.add("sacrifices a creature");
        cast(hand("Savagery Charm", me), opp);
        AssertJUnit.assertTrue("target player sacrificed their creature", in(elf, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card theirs = creature("Arbor Elf", opp);
        final Card mine = creature("Arbor Elf", me);
        choices(me).modes.add("damage to each creature");
        cast(hand("Savagery Charm", me));
        AssertJUnit.assertTrue(in(theirs, ZoneType.Graveyard) && in(mine, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2 damage to each creature", 2, current(big).getDamage());
        AssertJUnit.assertTrue(in(big, ZoneType.Battlefield));

        newGame();
        lands("Mountain", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        choices(me).modes.add("Worm");
        cast(hand("Savagery Charm", me));
        final List<Card> worms = tokens(me);
        AssertJUnit.assertEquals(1, worms.size());
        AssertJUnit.assertTrue(worms.get(0).getType().hasCreatureType("Worm") && worms.get(0).isGreen());
        AssertJUnit.assertEquals(101, pt(worms.get(0)));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("a +1/+1 counter at my upkeep", 1, p1p1(current(worms.get(0))));
        AssertJUnit.assertEquals(202, pt(current(worms.get(0))));
    }

    @Test
    public void silverMyr() {
        newGame();
        final Card myr = creature("Silver Myr", me);
        final Card other = creature("Scrappy Myr", me);
        final Card thoctar = creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue("untapped: other Myr get nothing", current(other).getManaAbilities().stream()
                .noneMatch(m -> m.getDescription().contains("Add {U}")));
        mana(current(myr), "Add");
        AssertJUnit.assertEquals("Silver Myr taps for U", 1, pool(me, forge.card.MagicColor.BLUE));
        me.getManaPool().clearPool(false);
        mana(current(other), "{U}");
        AssertJUnit.assertEquals("every Myr taps for U", 1, pool(me, forge.card.MagicColor.BLUE));
        AssertJUnit.assertTrue("a Woolly Thoctar doesn't", current(thoctar).getManaAbilities().isEmpty());
        AssertJUnit.assertTrue("not the opponent's Myr", current(creature("Scrappy Myr", opp)).getManaAbilities().stream()
                .noneMatch(m -> m.getDescription().contains("Add {U}")));

        // Metalcraft: costs {1} less with three artifacts (the cost is {2})
        newGame();
        lands("Swamp", 1, me);
        final Card sm = hand("Silver Myr", me);
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        AssertJUnit.assertFalse("two artifacts, one land", forge.ai.ComputerUtilMana.canPayManaCost(
                cost(sm, me), sm.getFirstSpellAbility(), me, 0, false));
        creature("Ornithopter", me);
        cast(sm);
        AssertJUnit.assertTrue("cast for one mana", in(sm, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        lands("Swamp", 1, me);
        final Card plain = hand("Silver Myr", me);
        AssertJUnit.assertFalse("no artifacts: cost 2", forge.ai.ComputerUtilMana.canPayManaCost(
                cost(plain, me), plain.getFirstSpellAbility(), me, 0, false));
    }

    private forge.game.cost.Cost cost(final Card c, final Player p) {
        c.getFirstSpellAbility().setActivatingPlayer(p);
        return c.getFirstSpellAbility().getPayCosts();
    }

    @Test
    public void fieldResearcher() {
        newGame();
        final Card r = creature("Field Researcher", me);
        AssertJUnit.assertEquals(4, current(r).getNetToughness());
        final SpellAbility green = hand("Giant Growth", opp).getFirstSpellAbility();
        green.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("hexproof from green", current(r).canBeTargetedBy(green));
        final SpellAbility black = hand("Disfigure", opp).getFirstSpellAbility();
        black.setActivatingPlayer(opp);
        AssertJUnit.assertTrue("not from black", current(r).canBeTargetedBy(black));
        final SpellAbility mine = hand("Giant Growth", me).getFirstSpellAbility();
        mine.setActivatingPlayer(me);
        AssertJUnit.assertTrue("my own green spell can", current(r).canBeTargetedBy(mine));

        // Blocks a green creature: draws; a colourless one: no card
        newGame();
        final Card researcher = creature("Field Researcher", me);
        final Card elf = creature("Arbor Elf", opp);
        final int hand = count(me, ZoneType.Hand);
        attack(opp, java.util.Map.of(researcher, elf), elf);
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));

        newGame();
        final Card researcher2 = creature("Field Researcher", me);
        final Card orn = creature("Ornithopter", opp);
        final int hand2 = count(me, ZoneType.Hand);
        attack(opp, java.util.Map.of(researcher2, orn), orn);
        AssertJUnit.assertEquals("a colourless attacker: nothing", hand2, count(me, ZoneType.Hand));
    }

    @Test
    public void veteranRoilsage() {
        newGame();
        final Card r = creature("Veteran Roilsage", me);
        final Card thoctar = creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.EXALTED));
        // Exalted: attacking alone
        attack(me, null, thoctar);
        AssertJUnit.assertEquals("6 + 1 exalted", 13, opp.getLife());

        // Merfolk have "U, T: Draw a card, then discard a card"
        newGame();
        lands("Island", 2, me);
        final Card sage = creature("Veteran Roilsage", me);
        final Card merfolk = creature("Aesqus Benthic Oracle", me);
        final Card notMerfolk = creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue(current(notMerfolk).getAllSpellAbilities().stream().noneMatch(sa -> sa.getDescription().contains("then discard")));
        hand("Arbor Elf", me);
        final int handBefore = count(me, ZoneType.Hand);
        activate(merfolk, "then discard");
        AssertJUnit.assertEquals("drew one, discarded one", handBefore, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid U", 1, tapped(me));
        AssertJUnit.assertTrue("tapped", current(merfolk).isTapped());
        AssertJUnit.assertTrue(sage != null);

        // 1U: return target land you control to its owner's hand
        newGame();
        lands("Island", 3, me);
        final Card r2 = creature("Veteran Roilsage", me);
        final Card land = lands("Forest", 1, me).get(0);
        final Card theirLand = lands("Forest", 1, opp).get(0);
        activate(r2, "Return target land", land);
        AssertJUnit.assertTrue(in(land, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));
        AssertJUnit.assertTrue("not the opponent's land", in(theirLand, ZoneType.Battlefield));
        final SpellAbility bounce = ability(current(r2), "Return target land");
        bounce.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only my lands", bounce.canTarget(theirLand));
    }

    @Test
    public void cropWatcher() {
        newGame();
        final Card c = creature("Crop Watcher", me);
        AssertJUnit.assertEquals(4, current(c).getNetToughness());
        AssertJUnit.assertEquals(0, current(c).getNetPower());
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.DEFENDER));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.REACH));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.WARD));
        AssertJUnit.assertTrue(current(c).getType().isArtifact() && current(c).getType().hasCreatureType("Scarecrow"));
        final Card myLand = lands("Forest", 1, me).get(0);
        final Card theirLand = lands("Forest", 1, opp).get(0);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertTrue("my lands have hexproof", current(myLand).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse("not their lands", current(theirLand).hasKeyword(Keyword.HEXPROOF));
        final SpellAbility oppSpell = hand("Giant Growth", opp).getFirstSpellAbility();
        oppSpell.setActivatingPlayer(opp);
        AssertJUnit.assertFalse(current(myLand).canBeTargetedBy(oppSpell));
        kill(c);
        AssertJUnit.assertFalse("gone with it", current(myLand).hasKeyword(Keyword.HEXPROOF));

        // Ward 2: the opponent has no spare mana
        newGame();
        final Card watcher = creature("Crop Watcher", me);
        lands("Mountain", 3, opp);
        final SpellAbility lc = oppCasts("Lava Coil", watcher);
        choices(opp).payUnless = false;
        resolve();
        AssertJUnit.assertTrue("ward countered the spell", countered(lc));
        AssertJUnit.assertEquals(0, current(watcher).getDamage());
    }

    @Test
    public void dack() {
        newGame();
        choices(me).targets = List.of(opp);
        final Card dack = enter("Dack Greatest Thief in the Multiverse", me);
        choices(me).targets = null;
        AssertJUnit.assertTrue(current(dack).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(1, treasures(opp));
        AssertJUnit.assertEquals(0, treasures(me));
        AssertJUnit.assertTrue("tapped Treasure", tokens(opp).get(0).isTapped());

        // Damage to an opponent: gain control of a nonland artifact they control
        newGame();
        final Card d = creature("Dack Greatest Thief in the Multiverse", me);
        final Card art = creature("Ornithopter", opp);
        final Card land = lands("Forest", 1, opp).get(0);
        choices(me).prefer = c -> c == art;
        attack(me, null, d);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("took the artifact", me, current(art).getController());
        AssertJUnit.assertEquals("not the land", opp, current(land).getController());
    }

    @Test
    public void spiralIntoMadness() {
        newGame();
        lands("Mountain", 4, me);
        hand("Arbor Elf", me);
        hand("Arbor Elf", me);
        hand("Ornithopter", me);
        final Card s = hand("Spiral into Madness", me);
        final int drawn = me.getNumDrawnThisTurn();
        cast(s);
        AssertJUnit.assertEquals("discarded the hand", 3, count(me, ZoneType.Graveyard) - (in(s, ZoneType.Graveyard) ? 1 : 0));
        AssertJUnit.assertEquals("drew that many", drawn + 3, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(3, tapped(me));

        // Flashback R: the hand is now three Woolly Thoctars
        final SpellAbility fb = alternative(s, SpellAbility::isFlashback);
        cast(me, fb, null);
        AssertJUnit.assertTrue("exiled after flashback", in(s, ZoneType.Exile));
        AssertJUnit.assertEquals("discarded three, drew three", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(drawn + 6, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(6, count(me, ZoneType.Graveyard));

        // An empty hand: draws nothing
        newGame();
        lands("Mountain", 3, me);
        final Card empty = hand("Spiral into Madness", me);
        final int before = me.getNumDrawnThisTurn();
        cast(empty);
        AssertJUnit.assertEquals(before, me.getNumDrawnThisTurn());
    }

    @Test
    public void usurp() {
        // Alternative cost: exile a blue card and a black card from the hand
        newGame();
        lands("Island", 3, opp);
        final SpellAbility div = oppCasts("Seers Divination", opp);
        final Card usurp = hand("Usurp", me);
        final Card blue = hand("Faerie Miscreant", me);
        final Card black = hand("Carrion Feeder", me);
        final Card extra = hand("Arbor Elf", me);
        final SpellAbility sa = usurp.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        final List<SpellAbility> alts = forge.game.GameActionUtil.getAlternativeCosts(sa, me, true);
        AssertJUnit.assertEquals(1, alts.size());
        choices(me).prefer = c -> c == blue || c == black;
        choices(me).newTargets = List.of(me);
        choices(me).confirm = true;
        cast(me, alts.get(0), targeting(div));
        AssertJUnit.assertTrue("exiled the blue card", in(blue, ZoneType.Exile));
        AssertJUnit.assertTrue("exiled the black card", in(black, ZoneType.Exile));
        AssertJUnit.assertTrue("kept the other", in(extra, ZoneType.Hand));
        AssertJUnit.assertEquals("no mana paid", 0, tapped(me));
        AssertJUnit.assertTrue("Usurp resolved", resolved.contains(usurp.getId()));
        AssertJUnit.assertEquals("I got the spell and chose myself: I drew two", 2, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("they drew nothing", 0, count(opp, ZoneType.Hand));

        // No black card: no free cast
        newGame();
        final Card u2 = hand("Usurp", me);
        hand("Faerie Miscreant", me);
        u2.getFirstSpellAbility().setActivatingPlayer(me);
        for (final SpellAbility alt : forge.game.GameActionUtil.getAlternativeCosts(u2.getFirstSpellAbility(), me, true)) {
            AssertJUnit.assertFalse("can't pay", forge.ai.ComputerUtilCost.canPayCost(alt, me, false));
        }

        // Only noncreature spells
        newGame();
        lands("Forest", 1, opp);
        final SpellAbility creatureSpell = oppCasts("Arbor Elf");
        final Card u3 = hand("Usurp", me);
        u3.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertFalse(u3.getFirstSpellAbility().canTargetSpellAbility(creatureSpell));

        // Paid with mana: 1UUBB
        newGame();
        lands("Island", 2, me);
        lands("Swamp", 3, me);
        lands("Island", 3, opp);
        final SpellAbility div2 = oppCasts("Seers Divination", opp);
        cast(hand("Usurp", me), div2);
        AssertJUnit.assertEquals(5, tapped(me));
        AssertJUnit.assertEquals("their own Divination still draws for them", 2, count(opp, ZoneType.Hand));
    }

    @Test
    public void winterCharm() {
        newGame();
        lands("Island", 2, me);
        choices(me).modes.add("Elemental");
        cast(hand("Winter Charm", me));
        final List<Card> t = tokens(me);
        AssertJUnit.assertEquals(1, t.size());
        AssertJUnit.assertEquals(201, pt(t.get(0)));
        AssertJUnit.assertTrue(t.get(0).isBlue() && t.get(0).getType().hasCreatureType("Elemental"));
        AssertJUnit.assertTrue(t.get(0).hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertTrue(t.get(0).hasKeyword(Keyword.WARD));

        // Counter target ability, draw a card
        newGame();
        lands("Island", 2, me);
        lands("Island", 2, opp);
        final Card stone = hand("Summoning Stone", opp);
        put(opp, ability(stone, "Cycling"), null);
        final SpellAbility cyc = game.getStack().peekAbility();
        choices(me).modes.add("Counter target ability");
        final int h = count(me, ZoneType.Hand);
        cast(me, hand("Winter Charm", me).getFirstSpellAbility(), targeting(cyc));
        AssertJUnit.assertEquals("the cycling draw was countered", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("I drew a card", h + 1, count(me, ZoneType.Hand));

        // Tap target artifact or creature, stun counter
        newGame();
        lands("Island", 2, me);
        final Card big = creature("Woolly Thoctar", opp);
        choices(me).modes.add("Tap target");
        cast(hand("Winter Charm", me), big);
        AssertJUnit.assertTrue(current(big).isTapped());
        AssertJUnit.assertEquals(1, current(big).getCounters(CounterEnumType.STUN));
    }

    @Test
    public void synethvalia() {
        newGame();
        library(me, "Ornithopter", "Carrion Feeder", "Arbor Elf");
        final int hand = count(me, ZoneType.Hand);
        final int lib = count(me, ZoneType.Library);
        choices(me).prefer = c -> named(c, "Ornithopter") || named(c, "Carrion Feeder") || named(c, "Arbor Elf");
        final Card s = enter("Synethvalia", me);
        AssertJUnit.assertEquals(1, pt(current(s)) / 100);
        AssertJUnit.assertEquals("drew three", 3, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("put three back", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(lib, count(me, ZoneType.Library));
        final Set<String> top = new HashSet<>();
        for (int i = 0; i < 3; i++) {
            top.add(me.getZone(ZoneType.Library).get(i).getName());
        }
        AssertJUnit.assertEquals(Set.of("Ornithopter", "Carrion Feeder", "Arbor Elf"), top);
    }

    @Test
    public void armageddonsArrival() {
        newGame();
        lands("Plains", 3, me);
        lands("Mountain", 1, me);
        lands("Forest", 2, opp);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        cast(hand("Armageddons Arrival", me));
        AssertJUnit.assertEquals(0, me.getLandsInPlay().size());
        AssertJUnit.assertEquals(0, opp.getLandsInPlay().size());
        AssertJUnit.assertTrue(in(mine, ZoneType.Battlefield) && in(theirs, ZoneType.Battlefield));
    }

    @Test
    public void bloodCultRitualist() {
        newGame();
        final Card r = creature("Blood Cult Ritualist", me);
        final Card fodder = creature("Arbor Elf", me);
        choices(me).prefer = c -> c == fodder;
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("sacrificed a creature", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(r, ZoneType.Battlefield));
        AssertJUnit.assertEquals("each opponent loses 2", 18, opp.getLife());
        AssertJUnit.assertEquals("I gain 2", 22, me.getLife());

        // Alone: it sacrifices itself
        newGame();
        final Card alone = creature("Blood Cult Ritualist", me);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue(in(alone, ZoneType.Graveyard));
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());
    }

    @Test
    public void bloodshiv() {
        newGame();
        final Card shiv = enter("Bloodshiv", me);
        final Card elf = creature("Arbor Elf", me);
        activate(shiv, "Equip", elf);
        AssertJUnit.assertEquals("paid 2 life", 18, me.getLife());
        AssertJUnit.assertEquals(current(elf), current(shiv).getEquipping());
        AssertJUnit.assertEquals(101, pt(current(elf)));
        attack(me, null, elf);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals("a charge counter", 1, current(shiv).getCounters(CounterEnumType.CHARGE));
        AssertJUnit.assertEquals("+1/+0 for each", 201, pt(current(elf)));

        // Blocked: no damage to a player, no counter
        newGame();
        final Card shiv2 = enter("Bloodshiv", me);
        final Card elf2 = creature("Arbor Elf", me);
        final Card blocker = creature("Ornithopter", opp);
        activate(shiv2, "Equip", elf2);
        attack(me, java.util.Map.of(blocker, elf2), elf2);
        AssertJUnit.assertEquals(0, current(shiv2).getCounters(CounterEnumType.CHARGE));
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void corsairsCove() {
        newGame();
        lands("Swamp", 2, me);
        final Card cove = enter("Corsairs Cove", me);
        mana(current(cove), "{C}");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        untapAll(me);
        mana(current(cove), "{U}{B}{R}");
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.BLUE));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.RED));
        AssertJUnit.assertEquals(3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("paid 2 and the Cove tapped", 3, tapped(me));
    }

    private void auraLand(final String name, final String basic, final String otherBasic, final int color) {
        newGame();
        final Card b = lands(basic, 1, me).get(0);
        final Card den = enter(name, me);
        AssertJUnit.assertFalse("a nonland", current(den).isLand());
        AssertJUnit.assertTrue("an Aura", current(den).isAura() && current(den).isEnchantment());
        AssertJUnit.assertEquals("attached to the " + basic, current(b), current(den).getEnchantingCard());
        AssertJUnit.assertTrue(current(den).hasKeyword("Enchant land"));
        mana(current(b), "{" + (color == forge.card.MagicColor.RED ? "R" : "G") + "}{" + (color == forge.card.MagicColor.RED ? "R" : "G") + "}");
        AssertJUnit.assertEquals("enchanted land adds two", 2, pool(me, color));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());

        // No such land: sacrificed
        newGame();
        lands(otherBasic, 1, me);
        final Card lost = enter(name, me);
        AssertJUnit.assertTrue("sacrificed", in(lost, ZoneType.Graveyard));

        // Any such land will do, the opponent's too
        newGame();
        final Card theirs = lands(basic, 1, opp).get(0);
        final Card den2 = enter(name, me);
        AssertJUnit.assertEquals(current(theirs), current(den2).getEnchantingCard());
    }

    @Test
    public void denOfThraxes() {
        auraLand("Den of Thraxes", "Mountain", "Forest", forge.card.MagicColor.RED);
    }

    @Test
    public void nessianWilds() {
        auraLand("Nessian Wilds", "Forest", "Mountain", forge.card.MagicColor.GREEN);
    }

    @Test
    public void doomsdayAutomaton() {
        newGame();
        final Card a = creature("Doomsday Automaton", me);
        final Card fodder = lands("Swamp", 1, me).get(0);
        choices(me).prefer = c -> c == fodder;
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("a +1/+1 counter", 1, p1p1(current(a)));
        AssertJUnit.assertTrue("sacrificed the land", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(a, ZoneType.Battlefield));

        // Only at my beginning of combat
        newGame();
        final Card a2 = creature("Doomsday Automaton", me);
        lands("Swamp", 1, me);
        playUntil(opp, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals(0, p1p1(current(a2)));

        // Sacrifice an artifact, creature or land: your choice of four keywords
        newGame();
        final Card auto = creature("Doomsday Automaton", me);
        final List<Card> swamps = lands("Swamp", 4, me);
        choices(me).prefer = c -> swamps.contains(c);
        for (final String kw : List.of("Vigilance", "Trample", "Hexproof", "Indestructible")) {
            choices(me).modes.add(kw);
            activate(auto, "gains your choice");
        }
        AssertJUnit.assertTrue(current(auto).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue(current(auto).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue(current(auto).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue(current(auto).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertEquals("four sacrificed", 0, me.getLandsInPlay().size());
        AssertJUnit.assertEquals(4, count(me, ZoneType.Graveyard));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn only", current(auto).hasKeyword(Keyword.TRAMPLE));
    }

    @Test
    public void elvishExemplar() {
        newGame();
        final Card e = creature("Elvish Exemplar", me);
        AssertJUnit.assertEquals(301, pt(current(e)));
        mana(current(e), "{G}");
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.GREEN));

        // Elfcycling 2
        newGame();
        lands("Forest", 2, me);
        library(me, "Arbor Elf", "Ornithopter");
        final Card c = hand("Elvish Exemplar", me);
        activate(c, "ycling");
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("an Elf card into the hand", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void goblinPackleader() {
        newGame();
        final Card leader = creature("Goblin Packleader", me);
        final Card g1 = addToken("r_1_1_goblin", me);
        final Card g2 = addToken("r_1_1_goblin", me);
        g1.setSickness(false);
        g2.setSickness(false);
        final Card other = creature("Woolly Thoctar", me);
        final int gp = current(g1).getNetPower();
        attack(me, null, leader, g1, g2, other);
        final int expected = 1 + 2 * 2 + gp * 2 + 6;
        AssertJUnit.assertEquals("+2/+0 for each other attacking Goblin (not the Woolly Thoctar)", 20 - expected, opp.getLife());

        newGame();
        final Card alone = creature("Goblin Packleader", me);
        final Card notGoblin = creature("Woolly Thoctar", me);
        attack(me, null, alone, notGoblin);
        AssertJUnit.assertEquals("no other Goblin", 20 - 7, opp.getLife());
    }

    @Test
    public void gymLeader() {
        newGame();
        final Card c1 = creature("Ornithopter", me);
        final Card c2 = creature("Woolly Thoctar", me);
        final Combat control = new Combat(me);
        control.addAttacker(current(c1), opp);
        control.addAttacker(current(c2), opp);
        game.getPhaseHandler().setCombat(control);
        AssertJUnit.assertTrue("without Gym Leader two attackers are fine", CombatUtil.validateAttackers(control));

        newGame();
        final Card gym = creature("Gym Leader", me);
        AssertJUnit.assertEquals(303, pt(current(gym)));
        final Card a = creature("Ornithopter", me);
        final Card b = creature("Woolly Thoctar", me);
        final Combat one = new Combat(me);
        one.addAttacker(current(a), opp);
        game.getPhaseHandler().setCombat(one);
        AssertJUnit.assertTrue("one attacker", CombatUtil.validateAttackers(one));
        final Combat two = new Combat(me);
        two.addAttacker(current(a), opp);
        two.addAttacker(current(b), opp);
        game.getPhaseHandler().setCombat(two);
        AssertJUnit.assertFalse("two attackers", CombatUtil.validateAttackers(two));

        // One blocker only, whoever blocks
        final Card blocker1 = creature("Ornithopter", opp);
        final Card blocker2 = creature("Ornithopter", opp);
        final Combat blocks = new Combat(me);
        blocks.addAttacker(current(b), opp);
        blocks.addBlocker(current(b), current(blocker1));
        AssertJUnit.assertNull("one blocker", CombatUtil.validateBlocks(blocks, opp));
        blocks.addBlocker(current(b), current(blocker2));
        AssertJUnit.assertNotNull("two blockers", CombatUtil.validateBlocks(blocks, opp));

        // Gone: no limit
        kill(gym);
        AssertJUnit.assertTrue(in(gym, ZoneType.Graveyard));
        final Combat three = new Combat(me);
        three.addAttacker(current(a), opp);
        three.addAttacker(current(b), opp);
        game.getPhaseHandler().setCombat(three);
        AssertJUnit.assertTrue("Gym Leader gone: no limit", CombatUtil.validateAttackers(three));
    }

    @Test
    public void masterTheCosmos() {
        newGame();
        lands("Island", 7, me);
        final int turn = game.getPhaseHandler().getTurn();
        final Card m = hand("Master the Cosmos", me);
        m.getFirstSpellAbility().setXManaCostPaid(1);
        cast(m, me);
        AssertJUnit.assertEquals("XXXX + UUU", 7, tapped(me));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my extra turn comes next", turn + 1, game.getPhaseHandler().getTurn());

        // X = 2: two extra turns, for the opponent
        newGame();
        lands("Island", 11, me);
        final int turn2 = game.getPhaseHandler().getTurn();
        final Card m2 = hand("Master the Cosmos", me);
        m2.getFirstSpellAbility().setXManaCostPaid(2);
        cast(m2, opp);
        AssertJUnit.assertEquals(11, tapped(me));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("their first extra turn", turn2 + 1, game.getPhaseHandler().getTurn());
        playUntil(opp, PhaseType.CLEANUP);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("their second extra turn", turn2 + 2, game.getPhaseHandler().getTurn());
        AssertJUnit.assertTrue(game.getPhaseHandler().isPlayerTurn(opp));
    }

    @Test
    public void midnightErrand() {
        newGame();
        lands("Swamp", 3, me);
        library(me, "Arbor Elf", "Arbor Elf", "Carrion Feeder", "Ornithopter");
        cast(hand("Midnight Errand", me));
        final List<String> names = new ArrayList<>();
        for (final Card c : me.getCardsIn(ZoneType.Graveyard)) {
            if (c.isCreature()) {
                names.add(c.getName());
            }
        }
        AssertJUnit.assertEquals("three creature cards", 3, names.size());
        AssertJUnit.assertEquals("with different names", 3, new HashSet<>(names).size());
        final List<Card> clue = tokens(me);
        AssertJUnit.assertEquals(1, clue.size());
        AssertJUnit.assertTrue("Clue enchantment", clue.get(0).getType().hasSubtype("Clue") && clue.get(0).getType().isEnchantment());

        // Fewer than three different names: up to three
        newGame();
        lands("Swamp", 3, me);
        cast(hand("Midnight Errand", me));
        AssertJUnit.assertEquals("only Woolly Thoctars: one card", 1, me.getCardsIn(ZoneType.Graveyard).stream().filter(Card::isCreature).count());
    }

    @Test
    public void moonriseEnvoy() {
        newGame();
        lands("Island", 4, me);
        final Card envoy = creature("Moonrise Envoy", me);
        AssertJUnit.assertTrue(current(envoy).hasKeyword(Keyword.FLYING));
        playUntil(opp, PhaseType.MAIN1);
        final Card faerie = hand("Faerie Miscreant", me);
        final Card other = hand("Woolly Thoctar", me);
        resolve();
        AssertJUnit.assertTrue("a Faerie at flash speed", canPlay(faerie.getFirstSpellAbility()));
        AssertJUnit.assertFalse("another creature isn't", canPlay(other.getFirstSpellAbility()));

        newGame();
        lands("Island", 4, me);
        playUntil(opp, PhaseType.MAIN1);
        final Card f2 = hand("Faerie Miscreant", me);
        resolve();
        AssertJUnit.assertFalse("without it, no flash", canPlay(f2.getFirstSpellAbility()));

        // Another Faerie enters under my control: tap target permanent
        newGame();
        creature("Moonrise Envoy", me);
        final Card victim = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(victim);
        enter("Faerie Miscreant", me);
        AssertJUnit.assertTrue(current(victim).isTapped());

        // Not for the opponent's Faeries, nor for a creature that isn't one
        newGame();
        creature("Moonrise Envoy", me);
        final Card victim2 = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(victim2);
        enter("Faerie Miscreant", opp);
        enter("Arbor Elf", me);
        AssertJUnit.assertFalse(current(victim2).isTapped());

        // Itself isn't "another"
        newGame();
        final Card victim3 = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(victim3);
        enter("Moonrise Envoy", me);
        AssertJUnit.assertFalse(current(victim3).isTapped());
    }

    @Test
    public void navigatorsBauble() {
        newGame();
        lands("Swamp", 1, me);
        library(me, "Arbor Elf", "Ornithopter");
        final Card b = enter("Navigators Bauble", me);
        choices(me).prefer = c -> named(c, "Ornithopter");
        activate(b, "Scan");
        AssertJUnit.assertTrue("sacrificed", in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("scan exiled the chosen card", 1, countNamed(me, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertEquals("then drew the other", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("no mana", 0, tapped(me));
    }

    @Test
    public void nivixCyclops() {
        newGame();
        lands("Island", 3, me);
        lands("Forest", 1, me);
        final Card c = creature("Nivix Cyclops", me);
        AssertJUnit.assertEquals(104, pt(current(c)));
        AssertJUnit.assertFalse("defender", CombatUtil.canAttack(current(c), opp));
        // A flash sorcery is a sorcery
        final Card elf = creature("Arbor Elf", me);
        cast(hand("Giant Growth", me), elf);
        AssertJUnit.assertEquals("+3/+0", 404, pt(current(c)));
        AssertJUnit.assertTrue("can attack this turn", CombatUtil.canAttack(current(c), opp));
        lands("Forest", 1, me);
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertEquals("a creature spell doesn't count", 404, pt(current(c)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals(104, pt(current(c)));
        AssertJUnit.assertFalse(CombatUtil.canAttack(current(c), opp));
    }

    @Test
    public void occlude() {
        // From the hand: unless 2
        newGame();
        lands("Island", 2, me);
        lands("Forest", 1, opp);
        final SpellAbility elf = oppCasts("Arbor Elf");
        cast(hand("Occlude", me), elf);
        AssertJUnit.assertTrue("no spare mana: countered", countered(elf));
        AssertJUnit.assertEquals("no card drawn from hand", 0, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        lands("Island", 2, me);
        lands("Forest", 3, opp);
        choices(opp).payUnless = true;
        final SpellAbility elf2 = oppCasts("Arbor Elf");
        cast(hand("Occlude", me), elf2);
        AssertJUnit.assertFalse("they paid 2", countered(elf2));
        AssertJUnit.assertEquals(0, me.getNumDrawnThisTurn());

        // Foretold, cast from exile: unless 4, then draw if countered
        newGame();
        lands("Island", 6, me);
        final Card occ = hand("Occlude", me);
        cast(me, occ.getAllSpellAbilities().stream().filter(SpellAbility::isForetelling).findFirst().orElseThrow(), null);
        AssertJUnit.assertTrue(in(occ, ZoneType.Exile));
        AssertJUnit.assertEquals("foretell costs 2", 2, tapped(me));
        playUntil(me, PhaseType.MAIN1);
        lands("Forest", 4, opp);
        choices(opp).payUnless = true;
        final SpellAbility elf3 = oppCasts("Arbor Elf");
        final int drawn = me.getNumDrawnThisTurn();
        cast(me, alternative(occ, SpellAbility::isForetold), targeting(elf3));
        AssertJUnit.assertTrue("three spare lands can't pay 4", countered(elf3));
        AssertJUnit.assertEquals("drew a card", drawn + 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("foretell cost 2UU", 4, tapped(me));

        newGame();
        lands("Island", 6, me);
        final Card occ2 = hand("Occlude", me);
        cast(me, occ2.getAllSpellAbilities().stream().filter(SpellAbility::isForetelling).findFirst().orElseThrow(), null);
        playUntil(me, PhaseType.MAIN1);
        lands("Forest", 5, opp);
        choices(opp).payUnless = true;
        final SpellAbility elf4 = oppCasts("Arbor Elf");
        final int drawn2 = me.getNumDrawnThisTurn();
        cast(me, alternative(occ2, SpellAbility::isForetold), targeting(elf4));
        AssertJUnit.assertFalse("four spare lands pay 4", countered(elf4));
        AssertJUnit.assertEquals("no card", drawn2, me.getNumDrawnThisTurn());
    }

    @Test
    public void primevalHydra() {
        newGame();
        lands("Forest", 3, me);
        final Card h = hand("Primeval Hydra", me);
        cast(h);
        AssertJUnit.assertEquals("three +1/+1 counters", 3, p1p1(current(h)));
        AssertJUnit.assertEquals(303, pt(current(h)));
        AssertJUnit.assertEquals("{2/G}{2/G}{2/G} paid with G each", 3, tapped(me));
        AssertJUnit.assertEquals(6, current(h).getCMC());

        newGame();
        lands("Forest", 4, me);
        final Card hydra = creature("Primeval Hydra", me);
        final Card elf = creature("Arbor Elf", me);
        elf.addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        final Card theirs = creature("Arbor Elf", opp);
        theirs.addCounterInternal(CounterEnumType.P1P1, 2, opp, false, null, null);
        final Card plain = creature("Ornithopter", me);
        activate(hydra, "Double");
        AssertJUnit.assertEquals("3 -> 6", 6, p1p1(current(hydra)));
        AssertJUnit.assertEquals("2 -> 4", 4, p1p1(current(elf)));
        AssertJUnit.assertEquals("not theirs", 2, p1p1(current(theirs)));
        AssertJUnit.assertEquals("none stays none", 0, p1p1(current(plain)));
        AssertJUnit.assertEquals(4, tapped(me));

        // Sorcery speed
        newGame();
        lands("Forest", 4, me);
        final Card h2 = creature("Primeval Hydra", me);
        AssertJUnit.assertTrue("my main phase", canPlay(ability(current(h2), "Double")));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not at flash speed", canPlay(ability(current(h2), "Double")));
    }

    @Test
    public void regalComfort() {
        newGame();
        lands("Plains", 1, me);
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Regal Comfort", me));
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("one Food", 1, foods(me));

        newGame();
        lands("Plains", 1, me);
        creature("Adorned Pouncer", me);
        cast(hand("Regal Comfort", me));
        AssertJUnit.assertEquals("a Cat: two Foods", 2, foods(me));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());

        newGame();
        lands("Plains", 1, me);
        creature("Adorned Pouncer", opp);
        cast(hand("Regal Comfort", me));
        AssertJUnit.assertEquals("their Cat doesn't count", 1, foods(me));
    }

    @Test
    public void seedMystic() {
        newGame();
        final Card m = creature("Seed Mystic", me);
        enter("Forest", me);
        AssertJUnit.assertEquals("landfall: gain 2", 22, me.getLife());
        enter("Forest", opp);
        AssertJUnit.assertEquals("only my lands", 22, me.getLife());
        enter("Arbor Elf", me);
        AssertJUnit.assertEquals(22, me.getLife());

        // Each player draws a card, then puts up to one land card from their hand into play
        newGame();
        final Card sm = creature("Seed Mystic", me);
        hand("Forest", me);
        hand("Mountain", opp);
        final int myLands = me.getLandsInPlay().size();
        final int theirLands = opp.getLandsInPlay().size();
        activate(sm, "draws a card");
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(1, opp.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(myLands + 1, me.getLandsInPlay().size());
        AssertJUnit.assertEquals(theirLands + 1, opp.getLandsInPlay().size());
        AssertJUnit.assertEquals("my land entering was landfall", 22, me.getLife());
        AssertJUnit.assertTrue(current(sm).isTapped());
    }

    @Test
    public void skullSkaab() {
        newGame();
        final Card fodder = creature("Arbor Elf", me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == fodder;
        final Card s = enter("Skull Skaab", me);
        AssertJUnit.assertEquals(202, pt(current(s)));
        AssertJUnit.assertTrue("exploited", in(fodder, ZoneType.Graveyard));
        final List<Card> z = tokens(me);
        AssertJUnit.assertEquals("a Zombie for the nontoken creature", 1, z.size());
        AssertJUnit.assertEquals(202, pt(z.get(0)));
        AssertJUnit.assertTrue(z.get(0).isBlack() && z.get(0).getType().hasCreatureType("Zombie"));
        AssertJUnit.assertTrue("decayed", z.get(0).hasKeyword("Decayed"));

        // Sacrificing a token: nothing
        newGame();
        final Card token = addToken("g_1_1_saproling", me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == token;
        enter("Skull Skaab", me);
        AssertJUnit.assertTrue(in(token, ZoneType.Graveyard) || !in(token, ZoneType.Battlefield));
        AssertJUnit.assertEquals("no Zombie", 0, tokens(me).size());

        // Later sacrifices count too (Doomsday Automaton's beginning of combat)
        newGame();
        creature("Skull Skaab", me);
        final Card e = creature("Arbor Elf", me);
        creature("Doomsday Automaton", me);
        choices(me).prefer = c -> c == e;
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertTrue(in(e, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a nontoken creature sacrificed by an effect", 1, tokens(me).size());
    }

    @Test
    public void smokestack() {
        newGame();
        lands("Swamp", 4, me);
        final Card s = hand("Smokestack", me);
        cast(s);
        AssertJUnit.assertTrue(in(s, ZoneType.Battlefield));
        AssertJUnit.assertTrue("enters tapped", current(s).isTapped());
        current(s).setTapped(false);
        activate(s, "soot counter");
        AssertJUnit.assertEquals(1, current(s).getCounters(forge.game.card.CounterType.getType("SOOT")));
        AssertJUnit.assertTrue(current(s).isTapped());

        // At each player's upkeep that player sacrifices a permanent for each counter
        final Card myFodder = creature("Arbor Elf", me);
        final Card theirA = creature("Arbor Elf", opp);
        final Card theirB = creature("Ornithopter", opp);
        choices(me).prefer = c -> c == myFodder;
        choices(opp).prefer = c -> c == theirA;
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("the opponent sacrificed", in(theirA, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(theirB, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not me yet", in(myFodder, ZoneType.Battlefield));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("I sacrificed too", in(myFodder, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(s, ZoneType.Battlefield));
    }

    @Test
    public void smokestackTwoCounters() {
        newGame();
        final Card s = enter("Smokestack", me);
        s.addCounterInternal(forge.game.card.CounterType.getType("SOOT"), 2, me, false, null, null);
        final Card a = creature("Arbor Elf", opp);
        final Card b = creature("Arbor Elf", opp);
        final Card c = creature("Arbor Elf", opp);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("two permanents for two counters", 1,
                opp.getCardsIn(ZoneType.Battlefield).stream().filter(x -> x == a || x == b || x == c).count());
    }

    @Test
    public void spellheartChimera() {
        newGame();
        final Card c = creature("Spellheart Chimera", me);
        AssertJUnit.assertEquals(0, current(c).getNetPower());
        AssertJUnit.assertEquals(3, current(c).getNetToughness());
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.FLYING) && current(c).hasKeyword(Keyword.TRAMPLE));
        grave("Seers Divination", me);
        grave("Seers Divination", me);
        grave("Giant Growth", me);
        grave("Arbor Elf", me);
        resolve();
        AssertJUnit.assertEquals("two sorceries and a flash sorcery, not the creature", 3, current(c).getNetPower());
        grave("Seers Divination", opp);
        resolve();
        AssertJUnit.assertEquals("only mine", 3, current(c).getNetPower());

        // Can't be countered
        newGame();
        lands("Island", 3, me);
        lands("Island", 5, opp);
        final Card chimera = hand("Spellheart Chimera", me);
        lands("Mountain", 1, me);
        final SpellAbility spell = put(me, chimera.getFirstSpellAbility(), null);
        final Card counter = hand("Confirm Suspicions", opp);
        counter.getFirstSpellAbility().setActivatingPlayer(opp);
        AssertJUnit.assertTrue(counter.getFirstSpellAbility().canTargetSpellAbility(spell));
        put(opp, counter.getFirstSpellAbility(), targeting(spell));
        resolve();
        AssertJUnit.assertTrue("it resolved", in(chimera, ZoneType.Battlefield));
    }

    @Test
    public void stinkyBog() {
        newGame();
        final Card bog = enter("Stinky Bog", me);
        AssertJUnit.assertEquals("lose 1 life", 19, me.getLife());
        lands("Swamp", 1, me);
        mana(current(bog), "{B}{B}");
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(2, pool(me, forge.card.MagicColor.BLACK));

        // B, discard this: name up to two nonland cards; the target discards one of them
        newGame();
        lands("Swamp", 1, me);
        final Card b2 = hand("Stinky Bog", me);
        final Card named1 = hand("Giant Growth", opp);
        final Card named2 = hand("Seers Divination", opp);
        final Card other = hand("Arbor Elf", opp);
        choices(me).cardNames.add("Seers Divination");
        choices(me).cardNames.add("Giant Growth");
        choices(opp).prefer = c -> c == named2 || c == named1;
        AssertJUnit.assertTrue("can't be activated at flash speed",
                ability(current(b2), "Name up to two").getRestrictions().isSorcerySpeed());
        activate(b2, "Name up to two", opp);
        AssertJUnit.assertTrue("discarded the Stinky Bog", in(b2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("discarded one card with a chosen name", 1,
                (in(named1, ZoneType.Graveyard) ? 1 : 0) + (in(named2, ZoneType.Graveyard) ? 1 : 0));
        AssertJUnit.assertTrue("not the other card", in(other, ZoneType.Hand));
        AssertJUnit.assertEquals(1, tapped(me));

        // Naming the second card too: either may be chosen
        newGame();
        lands("Swamp", 1, me);
        final Card b3 = hand("Stinky Bog", me);
        final Card only = hand("Giant Growth", opp);
        choices(me).cardNames.add("Seers Divination");
        choices(me).cardNames.add("Giant Growth");
        activate(b3, "Name up to two", opp);
        AssertJUnit.assertTrue("the second name counts", in(only, ZoneType.Graveyard));

        // They can't: they reveal their hand
        newGame();
        lands("Swamp", 1, me);
        final Card b4 = hand("Stinky Bog", me);
        final Card secret = hand("Arbor Elf", opp);
        choices(me).cardNames.add("Seers Divination");
        choices(me).cardNames.add("Giant Growth");
        AssertJUnit.assertFalse(forge.ai.AiCardMemory.isRememberedCard(me, secret, forge.ai.AiCardMemory.MemorySet.REVEALED_CARDS));
        activate(b4, "Name up to two", opp);
        AssertJUnit.assertTrue("their hand was revealed", forge.ai.AiCardMemory.isRememberedCard(me, secret, forge.ai.AiCardMemory.MemorySet.REVEALED_CARDS));
        AssertJUnit.assertEquals("nothing discarded", 0, count(opp, ZoneType.Graveyard));
    }

    @Test
    public void summoningStone() {
        newGame();
        lands("Swamp", 2, me);
        final Card s = hand("Summoning Stone", me);
        cast(s);
        AssertJUnit.assertTrue("enters tapped", current(s).isTapped());
        current(s).setTapped(false);
        final Card small = hand("Woolly Thoctar", me);
        final Card big = hand("Resolute Archangel", me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == small || c == big;
        activate(s, "without paying");
        AssertJUnit.assertTrue("cast the creature with mana value 3 for free", in(small, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not the one with mana value 5", in(big, ZoneType.Hand));
        AssertJUnit.assertEquals("2 for the Stone only", 2, tapped(me));
        AssertJUnit.assertTrue(current(s).isTapped());

        // Cycling 2
        newGame();
        lands("Swamp", 2, me);
        final Card c = hand("Summoning Stone", me);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void temporalContortion() {
        newGame();
        lands("Island", 6, me);
        final int turn = game.getPhaseHandler().getTurn();
        cast(hand("Temporal Contortion", me));
        AssertJUnit.assertEquals(6, tapped(me));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my extra turn comes next", turn + 1, game.getPhaseHandler().getTurn());

        // Madness: U and return three lands you control to their owner's hand
        newGame();
        lands("Island", 3, me);
        final int turn2 = game.getPhaseHandler().getTurn();
        final Card t = hand("Temporal Contortion", me);
        choices(me).confirm = true;
        discard(me, t);
        AssertJUnit.assertTrue("cast for its madness cost", resolved.contains(t.getId()) || in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals("three lands returned", 0, me.getLandsInPlay().size());
        AssertJUnit.assertEquals(3, countNamed(me, ZoneType.Hand, "Island"));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("extra turn", turn2 + 1, game.getPhaseHandler().getTurn());
    }

    @Test
    public void terramystica() {
        newGame();
        lands("Forest", 4, me);
        library(me, "Island", "Island", "Island", "Island", "Island", "Island");
        cast(hand("Terramystica", me));
        AssertJUnit.assertEquals("X = the lands I control (4)", 4, countNamed(me, ZoneType.Hand, "Island"));
        AssertJUnit.assertEquals(4, tapped(me));

        newGame();
        lands("Forest", 4, me);
        lands("Forest", 6, opp);
        library(me, "Island", "Island", "Island", "Island", "Island", "Island", "Island", "Island", "Island");
        cast(hand("Terramystica", me));
        AssertJUnit.assertEquals(4, countNamed(me, ZoneType.Hand, "Island"));
        // Only land cards: fewer in the library than X
        newGame();
        lands("Forest", 4, me);
        library(me, "Island", "Island");
        cast(hand("Terramystica", me));
        AssertJUnit.assertEquals("only two in the library", 2, countNamed(me, ZoneType.Hand, "Island"));
    }

    @Test
    public void theRack() {
        newGame();
        lands("Swamp", 1, me);
        final Card rack = hand("The Rack", me);
        cast(rack);
        AssertJUnit.assertTrue("enters tapped", current(rack).isTapped());
        current(rack).setTapped(false);
        opp.getZone(ZoneType.Hand).getCards().forEach(c -> game.getAction().moveToLibrary(c, null));
        activate(rack, "damage to target opponent", opp);
        AssertJUnit.assertEquals("3 minus 0 cards", 17, opp.getLife());
        AssertJUnit.assertTrue(current(rack).isTapped());

        current(rack).setTapped(false);
        hand("Arbor Elf", opp);
        hand("Arbor Elf", opp);
        activate(rack, "damage to target opponent", opp);
        AssertJUnit.assertEquals("3 minus 2 cards", 16, opp.getLife());

        current(rack).setTapped(false);
        hand("Arbor Elf", opp);
        hand("Arbor Elf", opp);
        activate(rack, "damage to target opponent", opp);
        AssertJUnit.assertEquals("4 cards: nothing", 16, opp.getLife());

        // only an opponent can be targeted, not you
        current(rack).setTapped(false);
        final SpellAbility ping = ability(current(rack), "damage to target opponent");
        ping.setActivatingPlayer(me);
        AssertJUnit.assertFalse("can't target yourself", ping.canTarget(me));
        AssertJUnit.assertTrue("can target an opponent", ping.canTarget(opp));
    }

    @Test
    public void tranquilAscetic() {
        newGame();
        lands("Island", 3, me);
        final Card c = creature("Tranquil Ascetic", me);
        AssertJUnit.assertEquals(1, current(c).getNetToughness());
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.PROWESS));
        final SpellAbility oppSpell = hand("Giant Growth", opp).getFirstSpellAbility();
        oppSpell.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("hexproof", current(c).canBeTargetedBy(oppSpell));
        cast(hand("Seers Divination", me), me);
        AssertJUnit.assertEquals("prowess: a noncreature spell", 102, pt(current(c)));
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals("a creature spell isn't cast", 102, pt(current(c)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 1, pt(current(c)));
    }

    @Test
    public void tumbleDown() {
        newGame();
        lands("Island", 2, me);
        final int hand = count(me, ZoneType.Hand);
        final int lib = count(me, ZoneType.Library);
        final int oppLib = count(opp, ZoneType.Library);
        final Card t = hand("Tumble Down", me);
        cast(t);
        AssertJUnit.assertEquals("I milled 3 and drew 1", lib - 4, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("they milled 3", oppLib - 3, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(3, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("3 milled cards and the spell", 4, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("I drew one card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, opp.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void woopipSage() {
        newGame();
        final Card sage = creature("Woopip Sage", me);
        final Card fodder = creature("Arbor Elf", me);
        choices(me).prefer = c -> c == fodder;
        mana(current(sage), "any color");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertTrue("sacrificed a creature", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(sage).isTapped());

        // 1G, T, sacrifice a non-Saproling creature: germinate twice
        newGame();
        lands("Forest", 2, me);
        final Card s2 = creature("Woopip Sage", me);
        final Card dead = creature("Arbor Elf", me);
        final Card stays = creature("Woolly Thoctar", me);
        final Card sap = addToken("g_1_1_saproling", me);
        choices(me).prefer = c -> c == sap || c == dead;
        choices(me).modes.add("+1/+1 counter");
        choices(me).modes.add("Saproling");
        activate(s2, "Germinate twice");
        AssertJUnit.assertTrue("sacrificed the Elf", in(dead, ZoneType.Graveyard));
        AssertJUnit.assertTrue("a Saproling isn't a legal sacrifice", in(sap, ZoneType.Battlefield));
        AssertJUnit.assertEquals("a +1/+1 counter", 1, p1p1(current(stays)) + p1p1(current(s2)) + p1p1(current(sap)));
        AssertJUnit.assertEquals("and a new Saproling", 2, saprolings(me));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void flittingSentry() {
        newGame();
        final Card f = creature("Flitting Sentry", me);
        AssertJUnit.assertEquals(101, pt(current(f)));
        AssertJUnit.assertTrue(current(f).hasKeyword(Keyword.FLYING));
        final SpellAbility one = hand("Giant Growth", opp).getFirstSpellAbility();
        one.setActivatingPlayer(opp);
        AssertJUnit.assertTrue("mana value 1 can target", current(f).canBeTargetedBy(one));
        final SpellAbility two = hand("Lava Coil", opp).getFirstSpellAbility();
        two.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("mana value 2 can't", current(f).canBeTargetedBy(two));
        final SpellAbility mine = hand("Lava Coil", me).getFirstSpellAbility();
        mine.setActivatingPlayer(me);
        AssertJUnit.assertTrue("my own can", current(f).canBeTargetedBy(mine));

        // Flash: castable on the opponent's turn
        newGame();
        lands("Island", 1, me);
        playUntil(opp, PhaseType.MAIN1);
        final Card h = hand("Flitting Sentry", me);
        resolve();
        AssertJUnit.assertTrue(canPlay(h.getFirstSpellAbility()));
    }

    @Test
    public void heinousOffering() {
        newGame();
        lands("Swamp", 3, me);
        final Card fodder = creature("Woolly Thoctar", me);
        final Card dead = grave("Arbor Elf", opp);
        final Card h = hand("Heinous Offering", me);
        cast(h, dead);
        AssertJUnit.assertTrue("sacrificed a creature as an additional cost", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertTrue("put into play", in(dead, ZoneType.Battlefield));
        AssertJUnit.assertEquals("under my control", me, current(dead).getController());
        AssertJUnit.assertEquals(3, tapped(me));

        // Flashback BB (and the creature to sacrifice)
        final Card fodder2 = creature("Ornithopter", me);
        final Card dead2 = grave("Arbor Elf", me);
        choices(me).prefer = c -> c == fodder2;
        untapAll(me);
        final SpellAbility fbBase = alternative(h, SpellAbility::isFlashback);
        fbBase.setActivatingPlayer(me);
        cast(me, fbBase, targeting(dead2));
        AssertJUnit.assertTrue("exiled after", in(h, ZoneType.Exile));
        AssertJUnit.assertTrue(in(dead2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tapped(me));
        AssertJUnit.assertTrue("sacrificed again", in(fodder2, ZoneType.Graveyard));

        // No creature to sacrifice: can't cast
        newGame();
        lands("Swamp", 3, me);
        grave("Woolly Thoctar", opp);
        final Card nope = hand("Heinous Offering", me);
        nope.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertFalse(forge.ai.ComputerUtilCost.canPayCost(nope.getFirstSpellAbility(), me, false));
    }

    private List<SpellAbility> additionalCostSpells(final Card c) {
        final SpellAbility base = current(c).getFirstSpellAbility();
        base.setActivatingPlayer(c.getController());
        return forge.game.GameActionUtil.getAdditionalCostSpell(base);
    }

    @Test
    public void sporescatterMycoid() {
        newGame();
        final Card m = enter("Sporescatter Mycoid", me);
        AssertJUnit.assertEquals(102, pt(current(m)));
        AssertJUnit.assertEquals("a Saproling when it enters", 1, saprolings(me));
        final Card sap = tokens(me).get(0);
        AssertJUnit.assertTrue(sap.isGreen() && pt(sap) == 101);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("one for each Saproling I control", 2, saprolings(me));
        playUntil(me, PhaseType.CLEANUP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("2 -> 4", 4, saprolings(me));
        AssertJUnit.assertEquals("not the opponent's upkeep", 0, saprolings(opp));
    }

    @Test
    public void unsettlingEmbrace() {
        newGame();
        lands("Forest", 3, me);
        final Card elf = creature("Arbor Elf", me);
        final Card other = creature("Woolly Thoctar", me);
        cast(hand("Unsettling Embrace", me), elf);
        AssertJUnit.assertEquals("+3/+1", 402, pt(current(elf)));
        choices(me).modes.add("+1/+1 counter");
        choices(me).modes.add("+1/+1 counter");
        choices(me).modes.add("Saproling");
        choices(me).prefer = c -> c == other;
        kill(elf);
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("two +1/+1 counters", 2, p1p1(current(other)));
        AssertJUnit.assertEquals("and a Saproling: germinate three times", 1, saprolings(me));

        // Only when the enchanted creature dies
        newGame();
        lands("Forest", 3, me);
        final Card e2 = creature("Arbor Elf", me);
        final Card o2 = creature("Woolly Thoctar", me);
        cast(hand("Unsettling Embrace", me), e2);
        choices(me).prefer = c -> c == o2;
        kill(o2);
        AssertJUnit.assertEquals(0, saprolings(me));
    }

    @Test
    public void unyieldingFormation() {
        newGame();
        lands("Plains", 2, me);
        final Card a = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card f = hand("Unyielding Formation", me);
        cast(f);
        AssertJUnit.assertEquals("+1/+0", 201, pt(current(a)));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        kill(a);
        AssertJUnit.assertTrue("indestructible", in(a, ZoneType.Battlefield));
        AssertJUnit.assertTrue("rebound: exiled", in(f, ZoneType.Exile));

        // At my next upkeep: cast it again free
        final Card b = creature("Arbor Elf", me);
        choices(me).confirm = true;
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("still until my next turn", 201, pt(current(a)));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast from exile", in(f, ZoneType.Graveyard));
        AssertJUnit.assertEquals("again +1/+0, not +2/+0", 201, pt(current(a)));
        AssertJUnit.assertEquals("the new one too", 201, pt(current(b)));
        AssertJUnit.assertEquals(0, tapped(me));
    }

    @Test
    public void vastwoodAwakening() {
        newGame();
        lands("Forest", 1, me);
        cast(hand("Vastwood Awakening", me));
        final List<Card> t = tokens(me);
        AssertJUnit.assertEquals(3, t.size());
        for (final Card p : t) {
            AssertJUnit.assertEquals(1, pt(p));
            AssertJUnit.assertTrue(p.isGreen() && p.getType().hasCreatureType("Plant"));
        }
        AssertJUnit.assertEquals(0, tokens(opp).size());
    }

    @Test
    public void woopipScrounger() {
        newGame();
        final Card s = creature("Woopip Scrounger", me);
        final Card token = addToken("g_1_1_saproling", me);
        final Card nonToken = creature("Arbor Elf", me);
        choices(me).prefer = c -> c == token || c == nonToken;
        activate(s, "Gain 1 life");
        AssertJUnit.assertEquals(21, me.getLife());
        AssertJUnit.assertTrue("sacrificed the token", !in(token, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not the other creature", in(nonToken, ZoneType.Battlefield));

        // Dies: germinate; with a +1/+1 counter, germinate again
        newGame();
        final Card d = creature("Woopip Scrounger", me);
        choices(me).modes.add("Saproling");
        kill(d);
        AssertJUnit.assertEquals("germinate once", 1, saprolings(me));

        newGame();
        final Card d2 = creature("Woopip Scrounger", me);
        d2.addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        game.copyLastState();
        choices(me).modes.add("Saproling");
        choices(me).modes.add("Saproling");
        kill(d2);
        AssertJUnit.assertEquals("germinate again: it had a counter", 2, saprolings(me));
    }

    @Test
    public void worldsoulEvangel() {
        newGame();
        final Card e = creature("Worldsoul Evangel", me);
        AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.VIGILANCE));
        enter("Arbor Elf", me);
        AssertJUnit.assertEquals("another creature: gain 1", 21, me.getLife());
        enter("Arbor Elf", opp);
        AssertJUnit.assertEquals("not theirs", 21, me.getLife());
        enter("Forest", me);
        AssertJUnit.assertEquals("not a land", 21, me.getLife());
        kill(e);
        final List<Card> t = tokens(me);
        AssertJUnit.assertEquals(1, t.size());
        AssertJUnit.assertTrue(t.get(0).isGreen() && t.get(0).isWhite() && t.get(0).getType().hasCreatureType("Elemental"));
        AssertJUnit.assertEquals("one other creature, and itself", 202, pt(current(t.get(0))));
        creature("Ornithopter", me);
        AssertJUnit.assertEquals(303, pt(current(t.get(0))));
        AssertJUnit.assertEquals("it's gone: no more life", 21, me.getLife());
    }

    @Test
    public void bogRebirth() {
        newGame();
        lands("Swamp", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final Card other = creature("Woolly Thoctar", me);
        choices(me).modes.add("+1/+1 counter");
        choices(me).prefer = c -> c == other;
        cast(hand("Bog Rebirth", me), elf);
        kill(elf);
        final Card back = first(me, ZoneType.Battlefield, "Arbor Elf");
        AssertJUnit.assertNotNull("returned to play", back);
        AssertJUnit.assertEquals("germinate: a counter on the Woolly Thoctar", 1, p1p1(current(other)));
        AssertJUnit.assertEquals(0, saprolings(me));

        newGame();
        lands("Swamp", 1, me);
        final Card e2 = creature("Arbor Elf", me);
        choices(me).modes.add("Saproling");
        cast(hand("Bog Rebirth", me), e2);
        kill(e2);
        AssertJUnit.assertNotNull(first(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals("germinate: a Saproling", 1, saprolings(me));

        // Only the target, only this turn
        newGame();
        lands("Swamp", 1, me);
        final Card t = creature("Arbor Elf", me);
        final Card nt = creature("Arbor Elf", me);
        cast(hand("Bog Rebirth", me), t);
        kill(nt);
        AssertJUnit.assertTrue("not the other creature", in(nt, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));

        newGame();
        lands("Swamp", 1, me);
        final Card t2 = creature("Arbor Elf", me);
        cast(hand("Bog Rebirth", me), t2);
        playUntil(opp, PhaseType.MAIN1);
        kill(t2);
        AssertJUnit.assertTrue("next turn: it stays dead", in(t2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
    }

    @Test
    public void brainblast() {
        // A red target: costs 3 less
        newGame();
        lands("Swamp", 1, me);
        final Card red = creature("Woolly Thoctar", opp);
        cast(hand("Brainblast", me), red);
        AssertJUnit.assertTrue(in(red, ZoneType.Graveyard));
        AssertJUnit.assertEquals("B", 1, tapped(me));

        // A blue target
        newGame();
        lands("Swamp", 1, me);
        final Card blue = creature("Faerie Miscreant", opp);
        cast(hand("Brainblast", me), blue);
        AssertJUnit.assertTrue(in(blue, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tapped(me));

        // A green target: full cost
        newGame();
        lands("Swamp", 4, me);
        final Card green = creature("Arbor Elf", opp);
        cast(hand("Brainblast", me), green);
        AssertJUnit.assertTrue(in(green, ZoneType.Graveyard));
        AssertJUnit.assertEquals("3B", 4, tapped(me));

        newGame();
        lands("Swamp", 1, me);
        final Card green2 = creature("Arbor Elf", opp);
        final SpellAbility sa = hand("Brainblast", me).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a green target with one land", forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false));
        AssertJUnit.assertTrue(in(green2, ZoneType.Battlefield));
    }

    @Test
    public void burialChamber() {
        newGame();
        final Card c = enter("Burial Chamber", me);
        AssertJUnit.assertEquals("each player mills two", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));
        mana(current(c), "{C}");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
    }

    @Test
    public void dazzlingZebracorn() {
        newGame();
        final Card z = creature("Dazzling Zebracorn", me);
        final Card other = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertEquals(201, pt(current(z)));
        AssertJUnit.assertTrue("others I control have hexproof", current(other).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse("not itself", current(z).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse("not theirs", current(theirs).hasKeyword(Keyword.HEXPROOF));

        final Card b1 = creature("Ornithopter", opp);
        final Card b2 = creature("Ornithopter", opp);
        final Combat none = new Combat(me);
        none.addAttacker(current(z), opp);
        AssertJUnit.assertNotNull("all creatures able to block it must", CombatUtil.validateBlocks(none, opp));
        final Combat one = new Combat(me);
        one.addAttacker(current(z), opp);
        one.addBlocker(current(z), current(b1));
        AssertJUnit.assertNotNull("one of three isn't all", CombatUtil.validateBlocks(one, opp));
        final Combat all = new Combat(me);
        all.addAttacker(current(z), opp);
        all.addBlocker(current(z), current(b1));
        all.addBlocker(current(z), current(b2));
        all.addBlocker(current(z), current(theirs));
        AssertJUnit.assertNull("every creature blocks it", CombatUtil.validateBlocks(all, opp));

        // Another attacker has no such requirement
        final Combat plain = new Combat(me);
        plain.addAttacker(current(other), opp);
        AssertJUnit.assertNull(CombatUtil.validateBlocks(plain, opp));
        kill(z);
        AssertJUnit.assertFalse("gone with it", current(other).hasKeyword(Keyword.HEXPROOF));
    }

    @Test
    public void diregrafWrigglers() {
        newGame();
        final Card w = enter("Diregraf Wrigglers", me);
        AssertJUnit.assertTrue("enters tapped", current(w).isTapped());
        AssertJUnit.assertEquals("no other Zombie: no card", 0, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(20, me.getLife());

        newGame();
        creature("Barkmarrow Ghoul", me);
        final int d0 = me.getNumDrawnThisTurn();
        final int l0 = me.getLife();
        enter("Diregraf Wrigglers", me);
        AssertJUnit.assertEquals("another Zombie: draw", d0 + 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("and lose 1 life", l0 - 1, me.getLife());

        newGame();
        creature("Barkmarrow Ghoul", opp);
        final int d1 = me.getNumDrawnThisTurn();
        enter("Diregraf Wrigglers", me);
        AssertJUnit.assertEquals("their Zombie doesn't count", d1, me.getNumDrawnThisTurn());

        // Morbid: 3B, return it from the graveyard; only if a creature died this turn
        newGame();
        lands("Swamp", 4, me);
        final Card g = grave("Diregraf Wrigglers", me);
        resolve();
        final SpellAbility ab = ability(current(g), "Return");
        AssertJUnit.assertFalse("no creature died", canActivate(ab));
        kill(creature("Arbor Elf", opp));
        AssertJUnit.assertTrue("a creature died this turn", canActivate(ab));
        activate(g, "Return");
        AssertJUnit.assertTrue(in(g, ZoneType.Battlefield));
        AssertJUnit.assertEquals(4, tapped(me));
    }

    @Test
    public void counterflagerate() {
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Mountain", 1, opp);
        lands("Forest", 1, opp);
        lands("Plains", 1, opp);
        final SpellAbility thoctar = oppCasts("Woolly Thoctar");
        cast(hand("Counterflagerate", me), thoctar);
        AssertJUnit.assertTrue("countered", countered(thoctar));
        AssertJUnit.assertEquals("damage equal to its mana cost (3)", 17, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());

        // They pay: not countered, no damage
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Forest", 3, opp);
        choices(opp).payUnless = true;
        final SpellAbility elf = oppCasts("Arbor Elf");
        cast(hand("Counterflagerate", me), elf);
        AssertJUnit.assertFalse(countered(elf));
        AssertJUnit.assertEquals(20, opp.getLife());

        // A cheap spell: 1 damage
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Forest", 1, opp);
        final SpellAbility elf2 = oppCasts("Arbor Elf");
        cast(hand("Counterflagerate", me), elf2);
        AssertJUnit.assertTrue(countered(elf2));
        AssertJUnit.assertEquals(19, opp.getLife());
    }

    @Test
    public void backwoodCottage() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf);
        final Card cottage = enter("Backwood Cottage", me);
        choices(me).targets = null;
        AssertJUnit.assertTrue("enters tapped", current(cottage).isTapped());
        AssertJUnit.assertEquals("+2/+2 this turn", 303, pt(current(elf)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(elf)));

        newGame();
        final Card c2 = enter("Backwood Cottage", me);
        current(c2).setTapped(false);
        mana(current(c2), "{G}");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("G or W", 1, pool(me, forge.card.MagicColor.GREEN) + pool(me, forge.card.MagicColor.WHITE));

        newGame();
        final Card target = creature("Arbor Elf", me);
        final Card c3 = enter("Backwood Cottage", me);
        current(c3).setTapped(false);
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue("can't be activated at flash speed",
                ability(current(c3), "+1/+1 counter").getRestrictions().isSorcerySpeed());
        activate(c3, "+1/+1 counter", target);
        AssertJUnit.assertTrue("sacrificed", in(c3, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, p1p1(current(target)));
    }
}
