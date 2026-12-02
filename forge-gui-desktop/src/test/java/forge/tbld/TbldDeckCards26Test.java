package forge.tbld;

import forge.game.card.Card;
import forge.game.card.CardCollectionView;
import forge.game.card.CounterEnumType;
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
 * TBLD luck counters ("Before you flip a coin or roll a die, you may pay a luck counter to choose the result."), the
 * Weather rule ("As a Weather enters, players sacrifice each Weather that doesn't share a color with it.") and
 * pile-splitting, and the cards that use them.
 */
public class TbldDeckCards26Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Beggars Ace", "Boiling Storm", "Charmed Domain", "Cheery Leprechaun", "Gamblers Bauble", "Glowing Sunrise",
            "Hack the Planet", "Heavy Rain", "Lucky Tomcat", "Rashida the Discerning", "Steam Augury", "Stickup", "Swindlers Wile", "Tall Tales",
            "Weather Elemental", "Wishing Well of Whimsy");

    private static int luck(final Player p) {
        return p.getCounters(CounterEnumType.LUCK);
    }

    private static void giveLuck(final Player p, final int n) {
        p.addCounterInternal(CounterEnumType.LUCK, n, p, true, null, null);
    }

    /** The natural results of the die rolls made while the action runs. */
    private List<Integer> rolls(final Runnable action) {
        final List<Integer> out = new ArrayList<>();
        final Object listener = new Object() {
            @com.google.common.eventbus.Subscribe
            public void onRoll(final forge.game.event.GameEventRollDie e) {
                out.add(e.result());
            }
        };
        game.subscribeToEvents(listener);
        action.run();
        return out;
    }

    private void destroy(final Card c) {
        game.copyLastState();
        final forge.game.card.CardZoneTable table = new forge.game.card.CardZoneTable(game.getLastStateBattlefield(),
                game.getLastStateGraveyard());
        final java.util.Map<forge.game.ability.AbilityKey, Object> params = forge.game.ability.AbilityKey.newMap();
        params.put(forge.game.ability.AbilityKey.InternalTriggerTable, table);
        game.getAction().destroy(current(c), null, false, params);
        table.triggerChangesZoneAll(game, null);
        resolve();
    }

    private long logged(final String text) {
        return game.getGameLog().getAllEntries().stream().filter(e -> e.message().contains(text)).count();
    }

    // ---------------------------------------------------------------- luck

    @Test
    public void testGamblersBaubleAndLuckOnAFlip() {
        newGame();
        final Card bauble = enter("Gamblers Bauble", me);
        giveLuck(me, 1);
        choices(me).modes.add("Flip a coin");
        choices(me).luck.add(1); // pay the luck counter: win
        activate(bauble, "Draw a card");
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(bauble, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid one luck counter, won the flip, got one", 1, luck(me));
        AssertJUnit.assertEquals(1, logged("pays a luck counter"));

        newGame();
        final Card b2 = enter("Gamblers Bauble", me);
        giveLuck(me, 1);
        choices(me).modes.add("Flip a coin");
        choices(me).luck.add(2); // pay it to lose
        activate(b2, "Draw a card");
        AssertJUnit.assertEquals("lost the flip: no luck counter", 0, luck(me));

        newGame();
        final Card b3 = enter("Gamblers Bauble", me);
        giveLuck(me, 1);
        choices(me).modes.add("Flip a coin");
        choices(me).luck.add(0); // decline: the flip is random
        activate(b3, "Draw a card");
        AssertJUnit.assertEquals("declined: the luck counter stays", 0, logged("pays a luck counter"));
        AssertJUnit.assertTrue(luck(me) >= 1);

        newGame();
        final Card b4 = enter("Gamblers Bauble", me);
        final int life = me.getLife();
        choices(me).modes.add("Gain 1 life");
        activate(b4, "Draw a card");
        AssertJUnit.assertEquals(life + 1, me.getLife());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, luck(me));
    }

    @Test
    public void testCheeryLeprechaun() {
        newGame();
        Card c = creature("Cheery Leprechaun", me);
        AssertJUnit.assertTrue(current(c).getType().hasSupertype(forge.card.CardType.Supertype.Flash));
        giveLuck(me, 2);
        choices(me).modes.add("Roll a d6 twice");
        choices(me).luck.addAll(List.of(5, 3));
        kill(c);
        AssertJUnit.assertEquals("lower of 5 and 3", 3, tokens(me).size());
        AssertJUnit.assertEquals("both luck counters paid", 0, luck(me));

        newGame();
        final Card c2 = creature("Cheery Leprechaun", me);
        giveLuck(me, 1);
        choices(me).modes.add("Roll a d6 twice");
        choices(me).luck.addAll(List.of(0, 0)); // declined twice
        final List<Integer> r = rolls(() -> kill(c2));
        AssertJUnit.assertEquals("two dice", 2, r.size());
        AssertJUnit.assertEquals("the lower result", (int) java.util.Collections.min(r), tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).getType().hasSubtype("Treasure"));
        AssertJUnit.assertEquals("declined: kept", 1, luck(me));

        newGame();
        c = creature("Cheery Leprechaun", me);
        choices(me).modes.add("Draw a card");
        kill(c);
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("you get a luck counter", 1, luck(me));
    }

    @Test
    public void testBeggarsAce() {
        newGame();
        final Card ace = enter("Beggars Ace", me);
        final Card bauble = enter("Gamblers Bauble", me);
        choices(me).modes.add("Flip a coin");
        choices(me).ignoreResult = true;
        choices(opp).resultForOther = 1; // the opponent chooses a win
        activate(bauble, "Draw a card");
        AssertJUnit.assertEquals("ignored the flip (a luck counter) and the opponent chose a win (another)", 2, luck(me));
        AssertJUnit.assertEquals(1, logged("ignores the coin flip"));

        // once each turn: a second flip can't be ignored
        final Card b2 = enter("Gamblers Bauble", me);
        choices(me).modes.add("Flip a coin");
        choices(me).luck.add(2); // pay a luck counter to lose
        activate(b2, "Draw a card");
        AssertJUnit.assertEquals("paid one, lost, no Beggars Ace counter", 1, luck(me));
        AssertJUnit.assertEquals(1, logged("ignores the coin flip"));

        // the opponent chooses the result it likes (the AI: a loss)
        newGame();
        enter("Beggars Ace", me);
        final Card b3 = enter("Gamblers Bauble", me);
        choices(me).modes.add("Flip a coin");
        choices(me).ignoreResult = true;
        activate(b3, "Draw a card");
        AssertJUnit.assertEquals("only the Beggars Ace luck counter", 1, luck(me));

        // 1, T: Shuffle
        newGame();
        final Card a2 = enter("Beggars Ace", me);
        me.getZone(ZoneType.Library).removeAllCards(true);
        for (int i = 0; i < 12; i++) {
            library(me, "Woolly Thoctar");
        }
        lands("Swamp", 1, me);
        final List<Integer> before = new ArrayList<>();
        me.getCardsIn(ZoneType.Library).forEach(x -> before.add(x.getId()));
        activate(a2, "Shuffle");
        final List<Integer> after = new ArrayList<>();
        me.getCardsIn(ZoneType.Library).forEach(x -> after.add(x.getId()));
        AssertJUnit.assertTrue(current(a2).isTapped());
        AssertJUnit.assertFalse("shuffled", before.equals(after));

        // leaves play: flip, win: draw three
        newGame();
        final Card a3 = enter("Beggars Ace", me);
        giveLuck(me, 1);
        choices(me).luck.add(1);
        destroy(a3);
        AssertJUnit.assertEquals("won: drew three", 3, count(me, ZoneType.Hand));

        newGame();
        final Card a4 = enter("Beggars Ace", me);
        giveLuck(me, 1);
        choices(me).luck.add(2);
        destroy(a4);
        AssertJUnit.assertEquals("lost: no draw", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void testBeggarsAceOnADieRoll() {
        newGame();
        enter("Beggars Ace", me);
        final Card c = creature("Cheery Leprechaun", me);
        choices(me).modes.add("Roll a d6 twice");
        choices(me).ignoreResult = true;
        choices(opp).resultForOther = 1;
        choices(me).luck.add(0); // the second die: the new luck counter isn't paid
        kill(c);
        AssertJUnit.assertEquals("the first die ignored, the opponent chose 1", 1, tokens(me).size());
        AssertJUnit.assertEquals(1, luck(me));
    }

    @Test
    public void testCharmedDomain() {
        newGame();
        lands("Island", 2, me);
        final List<Card> swamps = lands("Swamp", 2, me);
        swamps.get(1).setTapped(true);
        choices(me).prefer = x -> x instanceof Card && ((Card) x).getName().equals("Island");
        choices(me).confirm = true;
        final Card d = enter("Charmed Domain", me);
        AssertJUnit.assertEquals("sacrificed both Islands", 0, me.getCardsIn(ZoneType.Battlefield).stream()
                .filter(x -> x.getName().equals("Island")).count());
        AssertJUnit.assertEquals("two luck counters", 2, luck(me));
        choices(me).prefer = null;

        mana(d, "three");
        AssertJUnit.assertEquals("three mana", 3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("paid a luck counter", 1, luck(me));
        me.getManaPool().clearPool(false);
        current(d).setTapped(false);
        mana(d, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, luck(me));

        // up to three: at most three, untapped only
        newGame();
        lands("Island", 4, me);
        final Card tapped = lands("Swamp", 1, me).get(0);
        tapped.setTapped(true);
        choices(me).prefer = x -> x instanceof Card && ((Card) x).isLand();
        choices(me).confirm = true;
        enter("Charmed Domain", me);
        AssertJUnit.assertEquals("three luck counters", 3, luck(me));
        AssertJUnit.assertTrue("a tapped land isn't sacrificed", in(tapped, ZoneType.Battlefield));

        // no luck counter: the three-mana ability can't be paid
        newGame();
        choices(me).prefer = x -> false;
        final Card d2 = enter("Charmed Domain", me);
        AssertJUnit.assertEquals(0, luck(me));
        final SpellAbility three = current(d2).getManaAbilities().stream().filter(m -> m.getDescription().contains("three"))
                .findFirst().orElseThrow();
        three.setActivatingPlayer(me);
        AssertJUnit.assertFalse(three.getPayCosts().canPay(three, me, false));
    }

    @Test
    public void testWishingWellOfWhimsy() {
        newGame();
        final Card well = enter("Wishing Well of Whimsy", me);
        AssertJUnit.assertTrue(current(well).getType().isLegendary());
        mana(well, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        current(well).setTapped(false);

        library(me, "Deadbridge Goliath", "Woolly Thoctar");
        lands("Swamp", 2, me);
        giveLuck(me, 3);
        final int life = me.getLife();
        final List<Card> offered = new ArrayList<>();
        choices(me).luck.add(1); // pay one to win, get one back
        choices(me).payUnless = true;
        choices(me).confirm = true;
        choices(me).prefer = x -> {
            if (x instanceof Card) {
                offered.add((Card) x);
            }
            return x instanceof Card && ((Card) x).getName().equals("Woolly Thoctar");
        };
        activate(well, "Gain 1 life");
        AssertJUnit.assertEquals(life + 1, me.getLife());
        AssertJUnit.assertTrue("sacrificed", in(well, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid three luck counters", 0, luck(me));
        AssertJUnit.assertEquals("cast for free", 1, me.getCardsIn(ZoneType.Battlefield).stream()
                .filter(x -> x.getName().equals("Woolly Thoctar")).count());
        AssertJUnit.assertTrue("only odd mana values", offered.stream().allMatch(x -> x.getCMC() % 2 == 1));
        AssertJUnit.assertFalse(offered.isEmpty());

        // declined: nothing paid, the land stays
        newGame();
        final Card w2 = enter("Wishing Well of Whimsy", me);
        lands("Swamp", 2, me);
        giveLuck(me, 3);
        choices(me).luck.add(2); // lose the flip
        choices(me).payUnless = false;
        activate(w2, "Gain 1 life");
        AssertJUnit.assertTrue(in(w2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("paid one to lose", 2, luck(me));
        AssertJUnit.assertEquals(0, me.getCardsIn(ZoneType.Battlefield).stream().filter(x -> x.getName().equals("Woolly Thoctar")).count());
    }

    @Test
    public void testLuckyTomcat() {
        newGame();
        final Card cat = creature("Lucky Tomcat", me);
        AssertJUnit.assertTrue(current(cat).hasFirstStrike());
        AssertJUnit.assertTrue(current(cat).hasKeyword(Keyword.EXPERIENCE));
        final Card other = creature("Woolly Thoctar", me);
        current(cat).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        resolve();
        AssertJUnit.assertEquals("two counters: nothing", 2, p1p1(cat));
        final int life = me.getLife();
        // 1, 4, 6, and the 6 rolls again: 2 (chosen with luck counters)
        giveLuck(me, 4);
        choices(me).luck.addAll(List.of(1, 4, 6, 2));
        current(cat).addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        game.copyLastState();
        resolve();
        AssertJUnit.assertEquals("four dice: the 6 rolled again", 0, luck(me));
        AssertJUnit.assertEquals("removed them all", 0, p1p1(cat));
        AssertJUnit.assertEquals("1: drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("1: gained 3", life + 3, me.getLife());
        AssertJUnit.assertEquals("4-5: three Treasures", 3, tokens(me).size());
        AssertJUnit.assertEquals("6: a counter on each other creature", 1, p1p1(other));
        AssertJUnit.assertEquals("2-3 (the roll again): +3/+0", 4, current(cat).getNetPower());
        AssertJUnit.assertEquals(1, current(cat).getNetToughness());
    }

    // ---------------------------------------------------------------- Weather

    @Test
    public void testWeatherRuleAndGlowingSunrise() {
        newGame();
        library(me, "Searing Touch");
        final Card sun = enter("Glowing Sunrise", me);
        final Card exiled = me.getCardsIn(ZoneType.Exile).get(0);
        AssertJUnit.assertEquals("Searing Touch", exiled.getName());
        AssertJUnit.assertTrue("may play it", exiled.mayPlay(me).size() > 0 || !exiled.mayPlay(me).isEmpty());
        final Card sick = enter("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("all creatures have haste", current(sick).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("until the end of my next turn: still playable on the opponent's turn", current(exiled).mayPlay(me).isEmpty());
        playUntil(me, PhaseType.MAIN2);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("not after my next turn", current(exiled).mayPlay(me).isEmpty());

        // a second red Weather shares a color: both stay
        newGame();
        final Card s1 = enter("Glowing Sunrise", me);
        final Card s2 = enter("Glowing Sunrise", opp);
        AssertJUnit.assertTrue(in(s1, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(s2, ZoneType.Battlefield));
        // a blue Weather: every red Weather is sacrificed, whoever controls it
        final Card rain = enter("Heavy Rain", me);
        AssertJUnit.assertTrue(in(s1, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(s2, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(rain, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(sun) == null || !in(sun, ZoneType.Battlefield));
    }

    @Test
    public void testHeavyRain() {
        newGame();
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        enter("Heavy Rain", me);
        AssertJUnit.assertEquals(1, p1p1(mine));
        AssertJUnit.assertEquals("only creatures you control", 0, p1p1(theirs));
        final int lib = count(opp, ZoneType.Library);
        opp.drawCards(2);
        resolve();
        AssertJUnit.assertEquals("drew two, milled two", lib - 4, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("any player", 1, count(me, ZoneType.Graveyard));
    }

    @Test
    public void testBoilingStorm() {
        newGame();
        lands("Mountain", 3, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card elf = creature("Arbor Elf", opp);
        final Card storm = hand("Boiling Storm", me);
        choices(me).modes.addAll(List.of("Creatures you control", "damage"));
        cast(storm);
        AssertJUnit.assertEquals("no Weather: one mode", 8, current(mine).getNetPower());
        AssertJUnit.assertTrue("no damage", in(elf, ZoneType.Battlefield));

        newGame();
        lands("Mountain", 3, me);
        enter("Glowing Sunrise", me);
        final Card m2 = creature("Woolly Thoctar", me);
        final Card e2 = creature("Arbor Elf", opp);
        final Card s2 = hand("Boiling Storm", me);
        choices(me).modes.addAll(List.of("Creatures you control", "damage"));
        cast(s2);
        AssertJUnit.assertEquals("with a Weather: both", 8, current(m2).getNetPower());
        AssertJUnit.assertEquals(2, current(m2).getDamage());
        AssertJUnit.assertTrue(in(e2, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 3, me);
        final Card e3 = creature("Arbor Elf", opp);
        final Card s3 = hand("Boiling Storm", me);
        choices(me).modes.add("damage");
        cast(s3);
        AssertJUnit.assertTrue("the damage mode alone", in(e3, ZoneType.Graveyard));
    }

    @Test
    public void testWeatherElemental() {
        newGame();
        final Card rain = addCardToZone("Heavy Rain", me, ZoneType.Sideboard);
        choices(me).modes.add("Weather card");
        choices(me).prefer = x -> x instanceof Card && ((Card) x).getName().equals("Heavy Rain");
        final Card el = creature("Weather Elemental", me);
        AssertJUnit.assertTrue(current(el).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue("from the sideboard", in(rain, ZoneType.Hand));
        choices(me).prefer = null;

        final Card dead = grave("Glowing Sunrise", me);
        choices(me).modes.add("Weather card");
        choices(me).prefer = x -> x instanceof Card && ((Card) x).getName().equals("Glowing Sunrise");
        attack(me, null, el);
        AssertJUnit.assertTrue("attacks: from the graveyard", in(dead, ZoneType.Hand));

        choices(me).modes.add("+1/+1 counter");
        playUntil(me, PhaseType.MAIN1);
        attack(me, null, el);
        AssertJUnit.assertEquals("or a counter", 1, p1p1(el));

        // a Weather's own enters trigger triggers twice
        final Card mine = creature("Woolly Thoctar", me);
        enter("Heavy Rain", me);
        AssertJUnit.assertEquals("Heavy Rain's trigger twice", 2, p1p1(mine));
        AssertJUnit.assertEquals(3, p1p1(el));

        newGame();
        final Card m2 = creature("Woolly Thoctar", me);
        enter("Heavy Rain", me);
        AssertJUnit.assertEquals("without the Elemental: once", 1, p1p1(m2));
    }

    private List<Card> uploadedBy(final Player p) {
        final List<Card> out = new ArrayList<>();
        for (final Card c : game.getCardsIn(ZoneType.Exile)) {
            if (c.isUploaded() && c.getOwner().equals(p)) {
                out.add(c);
            }
        }
        return out;
    }

    @Test
    public void testHackThePlanet() {
        newGame();
        final Card hack = addCardToZone("Hack the Planet", me, ZoneType.Hand);
        AssertJUnit.assertTrue("an Enchantment, not a Sorcery", hack.getType().isEnchantment() && !hack.getType().isSorcery());
        final Card ritual = grave("Positronic Ritual", me);
        final Card elf = grave("Arbor Elf", me);
        final Card theirs = grave("Arbor Elf", opp);
        enter("Hack the Planet", me);
        AssertJUnit.assertTrue("my graveyard is uploaded", in(ritual, ZoneType.Exile) && current(ritual).isUploaded());
        AssertJUnit.assertTrue(in(elf, ZoneType.Exile) && current(elf).isUploaded());
        AssertJUnit.assertTrue("theirs is not", in(theirs, ZoneType.Graveyard));

        // uploaded sorcery cards can be cast from exile; other cards cannot
        lands("Mountain", 1, me);
        final SpellAbility base = current(ritual).getFirstSpellAbility();
        base.setActivatingPlayer(me);
        final SpellAbility sa = forge.game.GameActionUtil.getAlternativeCosts(base, me, false).stream()
                .filter(a -> a.getMayPlay() != null).findFirst().orElse(null);
        AssertJUnit.assertNotNull("the sorcery can be cast from exile", sa);
        cast(me, sa, x -> { });
        AssertJUnit.assertTrue("it resolved", in(ritual, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(elf).getAllPossibleAbilities(me, true).stream().noneMatch(a -> a.getMayPlay() != null));

        // at my end step, five uploaded cards go to the graveyard; two remain, so I do not lose
        newGame();
        for (int i = 0; i < 7; i++) {
            grave("Arbor Elf", me);
        }
        enter("Hack the Planet", me);
        AssertJUnit.assertEquals(7, uploadedBy(me).size());
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("five went to the graveyard", 5, me.getCardsIn(ZoneType.Graveyard).size());
        AssertJUnit.assertEquals(2, uploadedBy(me).size());
        AssertJUnit.assertFalse("I still own an uploaded card", me.hasLost());

        // with five or fewer, none is left: I lose the game
        newGame();
        for (int i = 0; i < 5; i++) {
            grave("Arbor Elf", me);
        }
        enter("Hack the Planet", me);
        AssertJUnit.assertEquals(5, uploadedBy(me).size());
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(0, uploadedBy(me).size());
        AssertJUnit.assertTrue("no uploaded card: I lose the game", me.hasLost());
    }

    // ---------------------------------------------------------------- piles

    private void topOfLibrary(final Player p, final String... names) {
        p.getZone(ZoneType.Library).removeAllCards(true);
        for (int i = 0; i < 4; i++) {
            library(p, "Woolly Thoctar");
        }
        library(p, names);
    }

    private static Predicate1 named(final String... names) {
        final List<String> n = List.of(names);
        return x -> x instanceof Card && n.contains(((Card) x).getName());
    }

    private interface Predicate1 extends java.util.function.Predicate<forge.game.GameEntity> {
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> c.getName().equals(name)).count();
    }

    @Test
    public void testRashidaTheDiscerning() {
        newGame();
        topOfLibrary(me, "Arbor Elf", "Searing Touch", "Swamp", "Island", "Mountain");
        choices(me).targets = List.of(opp);
        choices(opp).prefer = named("Mountain", "Island"); // the face-down pile
        choices(me).pile1 = false;
        final Card r = enter("Rashida the Discerning", me);
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("the opponent separated, a face-down pile 1", "One", choices(me).offeredFaceDown);
        AssertJUnit.assertEquals(2, choices(me).offeredPiles.get(0).size());
        AssertJUnit.assertEquals(3, choices(me).offeredPiles.get(1).size());
        AssertJUnit.assertEquals("pile 2 to the hand", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals("pile 1 to the graveyard", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Mountain"));
        AssertJUnit.assertEquals(4, count(me, ZoneType.Library));
    }

    @Test
    public void testSteamAugury() {
        newGame();
        lands("Island", 2, me);
        lands("Mountain", 2, me);
        topOfLibrary(me, "Arbor Elf", "Searing Touch", "Swamp", "Island", "Mountain", "Forest");
        choices(me).prefer = named("Forest");
        choices(opp).pile1 = true;
        cast(hand("Steam Augury", me));
        AssertJUnit.assertEquals("six cards, you separated: 1 and 5", 1, choices(opp).offeredPiles.get(0).size());
        AssertJUnit.assertEquals(5, choices(opp).offeredPiles.get(1).size());
        AssertJUnit.assertEquals("both face up", "False", choices(opp).offeredFaceDown);
        AssertJUnit.assertEquals("the opponent's pile to the hand", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertEquals("the other into the graveyard (and the spell)", 6, count(me, ZoneType.Graveyard));
    }

    @Test
    public void testSwindlersWile() {
        newGame();
        lands("Island", 2, me);
        lands("Swamp", 1, me);
        topOfLibrary(me, "Arbor Elf", "Searing Touch", "Swamp", "Island");
        choices(me).prefer = named("Island", "Swamp"); // face-down pile
        choices(opp).pile1 = true;
        cast(hand("Swindlers Wile", me), opp);
        AssertJUnit.assertEquals("face-down pile 1", "One", choices(opp).offeredFaceDown);
        AssertJUnit.assertEquals(2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Island"));
        AssertJUnit.assertEquals("the other two and the spell", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
    }

    @Test
    public void testStickup() {
        newGame();
        lands("Swamp", 2, me);
        lands("Mountain", 2, me);
        hand("Island", opp);
        hand("Arbor Elf", opp);
        hand("Searing Touch", opp);
        choices(opp).prefer = named("Searing Touch"); // face-down pile
        choices(me).pile1 = false;
        cast(hand("Stickup", me), opp);
        AssertJUnit.assertEquals("face-down pile 1", "One", choices(me).offeredFaceDown);
        AssertJUnit.assertEquals("discarded the face-up pile", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Searing Touch"));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));

        newGame();
        lands("Swamp", 2, me);
        lands("Mountain", 2, me);
        hand("Island", opp);
        hand("Arbor Elf", opp);
        choices(opp).prefer = named("Island");
        choices(me).pile1 = true;
        cast(hand("Stickup", me), opp);
        AssertJUnit.assertEquals("discarded the face-down pile", 1, countNamed(opp, ZoneType.Graveyard, "Island"));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Arbor Elf"));
    }

    @Test
    public void testTallTales() {
        newGame();
        lands("Island", 5, me);
        topOfLibrary(me, "Arbor Elf", "Searing Touch", "Swamp", "Island");
        choices(opp).prefer = named("Tall Tales", "Island");
        choices(me).pile1 = true;
        final Card t = hand("Tall Tales", me);
        cast(t);
        final CardCollectionView p1 = choices(me).offeredPiles.get(0);
        AssertJUnit.assertTrue("the spell is in a pile", p1.stream().anyMatch(c -> c.getName().equals("Tall Tales")));
        AssertJUnit.assertEquals("four cards and the spell", 5, p1.size() + choices(me).offeredPiles.get(1).size());
        AssertJUnit.assertEquals("its pile went to the hand, the spell too", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Tall Tales"));
        AssertJUnit.assertEquals(3, count(me, ZoneType.Graveyard));

        newGame();
        lands("Island", 5, me);
        topOfLibrary(me, "Arbor Elf", "Searing Touch", "Swamp", "Island");
        choices(opp).prefer = named("Tall Tales", "Island");
        choices(me).pile1 = false;
        cast(hand("Tall Tales", me));
        AssertJUnit.assertEquals("the other pile", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Tall Tales"));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Graveyard));
    }
}
