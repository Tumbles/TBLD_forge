package forge.tbld;

import forge.card.mana.ManaAtom;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.card.CounterType;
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
 * Placeholder cards, twenty-second batch (unused cards from the old-decklist ranking that need no new mechanic):
 * each card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards22Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Ancestral Whispers", "Annihilator Pulse", "Circu the Lobotomist", "Contessa", "Dead World",
            "Duskmantle Wraith", "Dustpit", "Esper Ascendancy", "Fiendish Blessing", "Flatlines Run",
            "Goblin Blowhard", "Grixis Ascendancy", "Jade Fang Gorgon", "Jolt Chaser", "Kirishikis Command",
            "Koheino Chronicler", "Madcap Roulette", "Naya Ascendancy", "Replicate Form", "Rider King of Conquerors",
            "Rot-Tail Shaman", "Rubblehulk", "Search for New Territory", "Siege Troll", "Silent-Blade Oni",
            "Simmering Ritual", "Sporiagoyf", "Sultai Ascendancy", "Synaptic Overload", "Temur Ascendancy",
            "The Tipsy Kobold Inn", "Thrilling Finale", "Trove of Gemstones", "Turf Warfare",
            "Vainglorious Redeemer", "Villainous Wealth", "Worn Cobblestone");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private int pool(final Player p, final int color) {
        return p.getManaPool().getAmountOfColor((byte) color);
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private static boolean canPlay(final Player p, final SpellAbility sa) {
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(sa.getHostCard(), p);
    }

    private boolean canPay(final SpellAbility sa, final Player p) {
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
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

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private static boolean wastes(final Card c) {
        return c.getType().hasSubtype("Wastes");
    }

    // ---- group A: lands, spectacle, transmute ----

    @Test
    public void deadWorld() {
        newGame();
        final Card swamp = lands("Swamp", 1, me).get(0);
        final Card oppForest = lands("Forest", 1, opp).get(0);
        final Card handLand = hand("Mountain", me);
        final Card graveLand = grave("Island", opp);
        final Card spell = hand("Ornithopter", me);
        AssertJUnit.assertFalse(wastes(current(swamp)));
        final Card dw = lands("Dead World", 1, me).get(0);
        resolve();
        AssertJUnit.assertTrue("own land in play", wastes(current(swamp)));
        AssertJUnit.assertTrue("opposing land in play", wastes(current(oppForest)));
        AssertJUnit.assertTrue("land card in hand", wastes(current(handLand)));
        AssertJUnit.assertTrue("land card in a graveyard", wastes(current(graveLand)));
        AssertJUnit.assertTrue("itself", wastes(current(dw)));
        AssertJUnit.assertFalse("a spell is not a land", wastes(current(spell)));
        AssertJUnit.assertTrue("still a Swamp", current(swamp).getType().hasSubtype("Swamp"));
        // the opposing Forest now taps for C as well as G
        mana(oppForest, "Add {C}");
        AssertJUnit.assertEquals("colourless from the Forest", 1, pool(opp, ManaAtom.COLORLESS));
        // it stops when Dead World leaves
        game.getAction().moveToGraveyard(current(dw), null);
        resolve();
        AssertJUnit.assertFalse(wastes(current(swamp)));
        AssertJUnit.assertFalse(wastes(current(handLand)));
    }

    @Test
    public void dustpit() {
        newGame();
        final Card d = lands("Dustpit", 1, me).get(0);
        mana(d, "Add {C}");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.COLORLESS));

        // enters: exile up to one target card from a graveyard
        newGame();
        final Card target = grave("Woolly Thoctar", opp);
        choices(me).targets = List.of(target);
        enter("Dustpit", me);
        resolve();
        AssertJUnit.assertTrue("exiled from the opponent's graveyard", in(target, ZoneType.Exile));

        newGame();
        final Card mine = grave("Ornithopter", me);
        choices(me).targets = List.of();
        enter("Dustpit", me);
        resolve();
        AssertJUnit.assertTrue("up to one: none chosen", in(mine, ZoneType.Graveyard));

        // cycling 3: it is discarded, so the trigger exiles a card as well
        newGame();
        lands("Forest", 3, me);
        final Card victim = grave("Woolly Thoctar", opp);
        final Card c = hand("Dustpit", me);
        choices(me).targets = List.of(victim);
        final int lib = count(me, ZoneType.Library);
        activate(c, "Cycling");
        resolve();
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("3 mana", 3, tapped(me));
        AssertJUnit.assertTrue("exiled when discarded", in(victim, ZoneType.Exile));
    }

    @Test
    public void duskmantleWraith() {
        newGame();
        final Card w = creature("Duskmantle Wraith", me);
        final Card twoPower = creature("Bastion Buster", opp);
        final Card onePower = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("power 2 can't block", CombatUtil.canBlock(current(w), twoPower));
        AssertJUnit.assertFalse("power 1 can't block", CombatUtil.canBlock(current(w), onePower));
        AssertJUnit.assertTrue("power 6 can", CombatUtil.canBlock(current(w), big));
        kill(big);
        kill(twoPower);
        kill(onePower);

        // damage to a player: draw unless they discard
        newGame();
        final Card w2 = creature("Duskmantle Wraith", me);
        final Card held = hand("Ornithopter", opp);
        choices(opp).payUnless = true;
        final int hand1 = count(me, ZoneType.Hand);
        attack(me, Map.of(), w2);
        AssertJUnit.assertEquals("they discarded", ZoneType.Graveyard, held.getZone().getZoneType());
        AssertJUnit.assertEquals("no draw", hand1, count(me, ZoneType.Hand));

        newGame();
        final Card w3 = creature("Duskmantle Wraith", me);
        final Card held2 = hand("Ornithopter", opp);
        choices(opp).payUnless = false;
        final int hand2 = count(me, ZoneType.Hand);
        attack(me, Map.of(), w3);
        AssertJUnit.assertEquals("they kept the card", ZoneType.Hand, held2.getZone().getZoneType());
        AssertJUnit.assertEquals("I draw", hand2 + 1, count(me, ZoneType.Hand));

        // transmute UB
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        library(me, "Jump", "Mana Leak", "Concentrate");
        choices(me).prefer = x -> true;
        final Card t = hand("Duskmantle Wraith", me);
        activate(t, "Transmute");
        AssertJUnit.assertTrue("exiled from the hand", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("a card with mana value 2", 2, me.getCardsIn(ZoneType.Hand).get(0).getCMC());
    }

    @Test
    public void flatlinesRun() {
        newGame();
        lands("Island", 7, me);
        final SpellAbility sa = hand("Flatlines Run", me).getFirstSpellAbility();
        AssertJUnit.assertFalse("no spectacle without lost life", current(sa.getHostCard()).getAllPossibleAbilities(me, false)
                .stream().anyMatch(SpellAbility::isSpectacle));
        cast(me, sa, null);
        AssertJUnit.assertEquals("one extra turn", 1, game.getPhaseHandler().getExtraTurnForPlayer(me));
        AssertJUnit.assertEquals("seven mana", 7, tapped(me));

        newGame();
        lands("Island", 7, me);
        final Card f = hand("Flatlines Run", me);
        opp.loseLife(1, false, false, null);
        cast(me, alternative(f, SpellAbility::isSpectacle), null);
        AssertJUnit.assertEquals("two extra turns", 2, game.getPhaseHandler().getExtraTurnForPlayer(me));
    }

    @Test
    public void madcapRoulette() {
        newGame();
        lands("Mountain", 6, me);
        final Card a = hand("Ornithopter", me);
        final Card b = hand("Arbor Elf", opp);
        final Card c = hand("Ornithopter", opp);
        final Card m = hand("Madcap Roulette", me);
        cast(me, m.getFirstSpellAbility(), null);
        AssertJUnit.assertTrue("my card discarded", in(a, ZoneType.Graveyard));
        AssertJUnit.assertTrue("their cards discarded", in(b, ZoneType.Graveyard) && in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("I draw seven", 7, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("they draw seven", 7, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(6, tapped(me));

        newGame();
        lands("Mountain", 3, me);
        final Card r = hand("Madcap Roulette", me);
        AssertJUnit.assertFalse("costs 6", canPay(r.getFirstSpellAbility(), me));
        opp.loseLife(1, false, false, null);
        cast(me, alternative(r, SpellAbility::isSpectacle), null);
        AssertJUnit.assertEquals("spectacle 2R", 3, tapped(me));
        AssertJUnit.assertEquals(7, count(me, ZoneType.Hand));
    }

    @Test
    public void thrillingFinale() {
        newGame();
        lands("Mountain", 5, me);
        final Card mine = creature("Bastion Buster", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card dies = creature("Ornithopter", opp);
        final int life = opp.getLife();
        cast(hand("Thrilling Finale", me));
        AssertJUnit.assertEquals("3 damage to each creature", 3, mine.getDamage());
        AssertJUnit.assertEquals(3, theirs.getDamage());
        AssertJUnit.assertTrue("Ornithopter dies", in(dies, ZoneType.Graveyard));
        AssertJUnit.assertEquals("no spectacle: no ping", life, opp.getLife());
        AssertJUnit.assertEquals("five mana", 5, tapped(me));

        newGame();
        lands("Mountain", 3, me);
        creature("Ornithopter", me);
        creature("Ornithopter", opp);
        final Card big = creature("Woolly Thoctar", opp);
        final Card f = hand("Thrilling Finale", me);
        opp.loseLife(1, false, false, null);
        final int life2 = opp.getLife();
        choices(me).targets = List.of(opp);
        cast(me, alternative(f, SpellAbility::isSpectacle), null);
        resolve();
        AssertJUnit.assertEquals("spectacle 1RR", 3, tapped(me));
        AssertJUnit.assertEquals("two Ornithopters died: 2 damage", life2 - 2, opp.getLife());
        // later this turn another creature dies
        kill(big);
        resolve();
        AssertJUnit.assertEquals("one more", life2 - 3, opp.getLife());
    }

    @Test
    public void troveOfGemstones() {
        newGame();
        final Card s = lands("Trove of Gemstones", 1, me).get(0);
        mana(s, "Add {C}");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.COLORLESS));

        newGame();
        final Card s2 = lands("Trove of Gemstones", 1, me).get(0);
        lands("Mountain", 2, me);
        activate(s2, "storage counter");
        AssertJUnit.assertEquals(1, s2.getCounters(CounterType.getType("STORAGE")));
        AssertJUnit.assertEquals("1, T", 2, tapped(me));
        untapAll(me);
        activate(s2, "storage counter");
        AssertJUnit.assertEquals(2, s2.getCounters(CounterType.getType("STORAGE")));
        untapAll(me);
        final SpellAbility remove = current(s2).getManaAbilities().stream()
                .filter(m -> m.getDescription().contains("any combination")).findFirst().orElseThrow(() -> new AssertionError("no mana ability"));
        remove.setActivatingPlayer(me);
        remove.setXManaCostPaid(2);
        AssertJUnit.assertTrue(forge.ai.ComputerUtil.playNoStack(me, remove, game, true));
        resolve();
        AssertJUnit.assertEquals("X mana", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("blue and red only", 2, pool(me, ManaAtom.BLUE) + pool(me, ManaAtom.RED));
        AssertJUnit.assertEquals("the counters are gone", 0, s2.getCounters(CounterType.getType("STORAGE")));
        AssertJUnit.assertTrue("it taps", current(s2).isTapped());

        newGame();
        lands("Forest", 2, me);
        final Card c = hand("Trove of Gemstones", me);
        final int lib = count(me, ZoneType.Library);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void tipsyKoboldInn() {
        newGame();
        final Card inn = lands("The Tipsy Kobold Inn", 1, me).get(0);
        AssertJUnit.assertTrue("legendary", current(inn).getType().isLegendary());
        mana(inn, "Add {C}");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.COLORLESS));

        newGame();
        final Card inn2 = lands("The Tipsy Kobold Inn", 1, me).get(0);
        lands("Forest", 1, me);
        final SpellAbility any = current(inn2).getManaAbilities().stream()
                .filter(m -> m.getDescription().contains("any color")).findFirst().orElseThrow(() -> new AssertionError("no mana ability"));
        any.setActivatingPlayer(me);
        choices(me).prefer = x -> true;
        AssertJUnit.assertTrue(forge.ai.ComputerUtil.playNoStack(me, any, game, true));
        resolve();
        AssertJUnit.assertEquals("one mana", 1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("paid 1 and tapped", 2, tapped(me));

        // legendarycycling 2: finds a legendary card
        newGame();
        lands("Forest", 2, me);
        library(me, "Jump", "Curse-Blood Morrigan", "Concentrate");
        choices(me).prefer = x -> x instanceof Card && ((Card) x).getType().isLegendary();
        final Card c = hand("The Tipsy Kobold Inn", me);
        activate(c, "Legendarycycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("one card to hand", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("a legendary card", me.getCardsIn(ZoneType.Hand).get(0).getType().isLegendary());
        AssertJUnit.assertEquals(2, tapped(me));
    }

    // ---- group B: reveal, charms, ascendancies, search, energy, graveyards ----

    @Test
    public void contessa() {
        newGame();
        final Card oppHand = hand("Ornithopter", opp);
        final Card oppTop = opp.getCardsIn(ZoneType.Library).get(0);
        final Card myTop = me.getCardsIn(ZoneType.Library).get(0);
        AssertJUnit.assertFalse("hidden without Contessa", current(oppHand).mayPlayerLook(me));
        AssertJUnit.assertFalse(current(oppTop).mayPlayerLook(me));
        creature("Contessa", me);
        resolve();
        AssertJUnit.assertTrue("their hand is revealed", current(oppHand).mayPlayerLook(me));
        AssertJUnit.assertTrue("their top card is revealed", current(opp.getCardsIn(ZoneType.Library).get(0)).mayPlayerLook(me));
        AssertJUnit.assertFalse("my top card isn't", current(myTop).mayPlayerLook(opp));

        // draws become searches for that many cards
        newGame();
        creature("Contessa", me);
        library(me, "Mana Leak", "Jump", "Concentrate");
        choices(me).prefer = x -> x instanceof Card && (named(x, "Jump") || named(x, "Mana Leak"));
        final int lib = count(me, ZoneType.Library);
        me.drawCards(2);
        resolve();
        AssertJUnit.assertEquals("two cards", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(lib - 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("searched for Jump", 1, countNamed(me, ZoneType.Hand, "Jump"));
        AssertJUnit.assertEquals("searched for Mana Leak", 1, countNamed(me, ZoneType.Hand, "Mana Leak"));
        AssertJUnit.assertEquals("not the top card", 0, countNamed(me, ZoneType.Hand, "Concentrate"));
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("one search for one card", 3, count(me, ZoneType.Hand));

        // the opponent draws normally
        newGame();
        creature("Contessa", me);
        library(opp, "Mana Leak", "Jump");
        opp.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("Jump", 1, countNamed(opp, ZoneType.Hand, "Jump"));
    }

    @Test
    public void kirishikisCommand() {
        // two Vampires, then each player sacrifices a creature; target player discards two
        newGame();
        lands("Swamp", 6, me);
        creature("Woolly Thoctar", opp);
        hand("Ornithopter", opp);
        hand("Arbor Elf", opp);
        choices(me).modes.add("Create two 2/2");
        choices(me).modes.add("discards two");
        cast(hand("Kirishikis Command", me), opp);
        AssertJUnit.assertEquals("two tokens, one sacrificed", 1, tokens(me).size());
        AssertJUnit.assertEquals("2/2 flying Vampire", 202, pt(tokens(me).get(0)));
        AssertJUnit.assertTrue(current(tokens(me).get(0)).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("they sacrificed theirs", 0, opp.getCreaturesInPlay().size());
        AssertJUnit.assertEquals("they discarded two", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(2, countNamed(opp, ZoneType.Graveyard, "Ornithopter") + countNamed(opp, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals("six mana", 6, tapped(me));

        // two counters and lifelink; name a card
        newGame();
        lands("Swamp", 6, me);
        final Card elf = creature("Arbor Elf", me);
        library(opp, "Ornithopter");
        hand("Ornithopter", opp);
        grave("Ornithopter", opp);
        hand("Ornithopter", me);
        choices(me).modes.add("lifelink counter");
        choices(me).modes.add("Choose a nonland card name");
        choices(me).cardName = "Ornithopter";
        cast(hand("Kirishikis Command", me), elf, opp);
        AssertJUnit.assertEquals("two +1/+1 counters", 2, p1p1(current(elf)));
        AssertJUnit.assertEquals("a lifelink counter", 1, current(elf).getCounters(CounterType.getType("Lifelink")));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals("hand", 0, countNamed(opp, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("graveyard", 0, countNamed(opp, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals("library", 0, countNamed(opp, ZoneType.Library, "Ornithopter"));
        AssertJUnit.assertEquals("all three exiled", 3, countNamed(opp, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertEquals("mine is untouched", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
    }

    @Test
    public void nayaAscendancy() {
        newGame();
        enter("Naya Ascendancy", me);
        final Card a = creature("Bastion Buster", me);
        AssertJUnit.assertTrue("trample", current(a).hasKeyword(Keyword.TRAMPLE));
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("no opposing creature: doubled", 408, pt(current(a)));
        playUntil(opp, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("also at the opponent's beginning of combat", 408, pt(current(a)));

        newGame();
        enter("Naya Ascendancy", me);
        final Card b = creature("Bastion Buster", me);
        creature("Woolly Thoctar", opp);
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("a creature with greater power: not doubled", 204, pt(current(b)));

        newGame();
        enter("Naya Ascendancy", me);
        final Card c = creature("Bastion Buster", me);
        final Card d = creature("Ornithopter", me);
        creature("Bastion Buster", opp);
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("equal power: doubled", 408, pt(current(c)));
        AssertJUnit.assertEquals("0 power against 2: not doubled", 2, current(d).getNetToughness());
    }

    @Test
    public void temurAscendancy() {
        newGame();
        enter("Temur Ascendancy", me);
        final Card haste = enter("Arbor Elf", me);
        AssertJUnit.assertTrue("haste", current(haste).hasKeyword(Keyword.HASTE));
        final Card oppElf = enter("Arbor Elf", opp);
        AssertJUnit.assertFalse("only my creatures", current(oppElf).hasKeyword(Keyword.HASTE));
        final int hand0 = count(me, ZoneType.Hand);
        choices(me).confirm = true;
        enter("Woolly Thoctar", me);
        resolve();
        AssertJUnit.assertEquals("power 6 enters: draw", hand0 + 1, count(me, ZoneType.Hand));
        enter("Bastion Buster", me);
        resolve();
        AssertJUnit.assertEquals("power 2: no draw", hand0 + 1, count(me, ZoneType.Hand));
        enter("Woolly Thoctar", opp);
        resolve();
        AssertJUnit.assertEquals("an opposing creature: no draw", hand0 + 1, count(me, ZoneType.Hand));
        choices(me).confirm = false;
        enter("Woolly Thoctar", me);
        resolve();
        AssertJUnit.assertEquals("may: declined", hand0 + 1, count(me, ZoneType.Hand));

        // turned face up
        newGame();
        enter("Temur Ascendancy", me);
        choices(me).confirm = false;
        final Card face = creature("Woolly Thoctar", me);
        face.turnFaceDown(true);
        resolve();
        AssertJUnit.assertEquals("face down", 0, count(me, ZoneType.Hand));
        choices(me).confirm = true;
        face.turnFaceUp(true, null);
        resolve();
        AssertJUnit.assertEquals("turned face up with power 6: draw", 1, count(me, ZoneType.Hand));
    }

    @Test
    public void sultaiAscendancy() {
        newGame();
        enter("Sultai Ascendancy", me);
        playUntil(opp, PhaseType.UPKEEP);
        final int life = me.getLife();
        final int hand0 = count(me, ZoneType.Hand);
        choices(me).modes.add("Draw a card and lose 3 life");
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("lose 3", life - 3, me.getLife());
        AssertJUnit.assertEquals("draw a card", hand0 + 1, count(me, ZoneType.Hand));

        newGame();
        enter("Sultai Ascendancy", me);
        playUntil(opp, PhaseType.UPKEEP);
        final int life2 = me.getLife();
        final int hand1 = count(me, ZoneType.Hand);
        final Surveils sv = new Surveils();
        game.subscribeToEvents(sv);
        choices(me).modes.add("Gain 3 life and surveil 3");
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("gain 3", life2 + 3, me.getLife());
        AssertJUnit.assertEquals("surveil 3", 3, sv.total);
        AssertJUnit.assertEquals("no draw", hand1, count(me, ZoneType.Hand));
    }

    /** Counts the cards looked at by surveil. */
    public static final class Surveils {
        int total;

        @com.google.common.eventbus.Subscribe
        public void onSurveil(final forge.game.event.GameEventSurveil e) {
            total += e.toLibrary() + e.toGraveyard();
        }
    }

    @Test
    public void searchForNewTerritory() {
        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 1, me);
        library(me, "Mana Leak", "Jump", "Demanding Dragon", "Forest", "Woolly Thoctar", "Concentrate");
        // top five: Concentrate, Woolly Thoctar, Forest, Demanding Dragon, Jump; Mana Leak is sixth
        choices(me).prefer = x -> x instanceof Card && (named(x, "Forest") || named(x, "Demanding Dragon"));
        final int lib = count(me, ZoneType.Library);
        final int lands = me.getCardsIn(ZoneType.Battlefield).size();
        cast(hand("Search for New Territory", me));
        AssertJUnit.assertEquals("the land is in play, untapped", lands + 1, me.getCardsIn(ZoneType.Battlefield).size());
        AssertJUnit.assertEquals("the new Forest is untapped", 1, me.getCardsIn(ZoneType.Battlefield).stream()
                .filter(c -> named(c, "Forest") && !c.isTapped()).count());
        AssertJUnit.assertEquals("the Dragon is in hand", 1, countNamed(me, ZoneType.Hand, "Demanding Dragon"));
        AssertJUnit.assertEquals("three cards went to the bottom, two were taken", lib - 2, count(me, ZoneType.Library));
        final List<Card> libCards = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        final Set<String> bottom = new HashSet<>();
        for (int i = libCards.size() - 3; i < libCards.size(); i++) {
            bottom.add(libCards.get(i).getName());
        }
        AssertJUnit.assertEquals(Set.of("Woolly Thoctar", "Jump", "Concentrate"), bottom);
        AssertJUnit.assertEquals("the sixth card is untouched on top", "Mana Leak", libCards.get(0).getName());
        AssertJUnit.assertEquals("three mana", 3, tapped(me));

        // only five cards are looked at: a Dragon sixth down is not found
        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 1, me);
        library(me, "Demanding Dragon", "Jump", "Jump", "Jump", "Jump", "Jump");
        choices(me).prefer = x -> x instanceof Card && named(x, "Demanding Dragon");
        cast(hand("Search for New Territory", me));
        AssertJUnit.assertEquals("sixth card isn't reached", 0, countNamed(me, ZoneType.Hand, "Demanding Dragon"));

        // up to one of each: a Dragon with no land
        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 1, me);
        library(me, "Woolly Thoctar", "Jump", "Demanding Dragon", "Concentrate", "Mana Leak");
        choices(me).prefer = x -> x instanceof Card && named(x, "Demanding Dragon");
        cast(hand("Search for New Territory", me));
        AssertJUnit.assertEquals("Dragon found", 1, countNamed(me, ZoneType.Hand, "Demanding Dragon"));
    }

    @Test
    public void synapticOverload() {
        newGame();
        lands("Mountain", 1, me);
        final Card big = creature("Woolly Thoctar", opp);
        choices(me).number = 2;
        cast(hand("Synaptic Overload", me), big);
        AssertJUnit.assertEquals("pays 2 energy: 2 damage", 2, big.getDamage());
        AssertJUnit.assertEquals("3 - 2 energy left", 1, me.getCounters(CounterEnumType.ENERGY));

        newGame();
        lands("Mountain", 1, me);
        final Card big2 = creature("Woolly Thoctar", opp);
        choices(me).number = 3;
        cast(hand("Synaptic Overload", me), big2);
        AssertJUnit.assertEquals("pays all three", 3, big2.getDamage());
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));

        newGame();
        lands("Mountain", 1, me);
        final Card big3 = creature("Woolly Thoctar", opp);
        choices(me).number = 0;
        cast(hand("Synaptic Overload", me), big3);
        AssertJUnit.assertEquals("pays nothing", 0, big3.getDamage());
        AssertJUnit.assertEquals("keeps the energy", 3, me.getCounters(CounterEnumType.ENERGY));
    }

    @Test
    public void turfWarfare() {
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        lands("Island", 3, me);
        final Card a = grave("Ornithopter", me);
        final Card b = grave("Arbor Elf", me);
        final Card c = grave("Woolly Thoctar", me);
        final Card myHand = hand("Mana Leak", me);
        final List<Card> theirs = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) {
            theirs.add(grave("Jump", opp));
        }
        final Card theirHand = hand("Concentrate", opp);
        choices(me).prefer = x -> x instanceof Card && (x == a || x == b);
        choices(opp).prefer = x -> x instanceof Card;
        final Card tw = hand("Turf Warfare", me);
        cast(tw);
        AssertJUnit.assertTrue("chosen cards returned", in(a, ZoneType.Hand) && in(b, ZoneType.Hand));
        AssertJUnit.assertTrue("not chosen: stays", in(c, ZoneType.Graveyard));
        AssertJUnit.assertTrue("my old hand discarded", in(myHand, ZoneType.Graveyard));
        AssertJUnit.assertTrue("their old hand discarded", in(theirHand, ZoneType.Graveyard));
        AssertJUnit.assertEquals("up to seven for them", 7, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("two of mine", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("exiled", in(tw, ZoneType.Exile));
        AssertJUnit.assertEquals("five mana", 5, tapped(me));

        // choosing none
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        lands("Island", 3, me);
        final Card d = grave("Ornithopter", me);
        hand("Mana Leak", me);
        choices(me).prefer = x -> false;
        choices(opp).prefer = x -> false;
        cast(hand("Turf Warfare", me));
        AssertJUnit.assertEquals("up to: none", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(d, ZoneType.Graveyard));
    }

    // ---- group C: creatures with triggers and activated abilities ----

    private void destroy(final Card c) {
        game.copyLastState();
        final forge.game.card.CardZoneTable table = new forge.game.card.CardZoneTable(game.getLastStateBattlefield(),
                game.getLastStateGraveyard());
        final Map<forge.game.ability.AbilityKey, Object> params = forge.game.ability.AbilityKey.newMap();
        params.put(forge.game.ability.AbilityKey.InternalTriggerTable, table);
        game.getAction().destroy(current(c), null, true, params);
        table.triggerChangesZoneAll(game, null);
        resolve();
    }

    @Test
    public void vaingloriousRedeemer() {
        newGame();
        final Card r = creature("Vainglorious Redeemer", me);
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.FLYING));
        final Card victim = creature("Woolly Thoctar", opp);
        final Card bystander = creature("Bastion Buster", opp);
        lands("Swamp", 3, me);
        final SpellAbility boast = ability(r, "dies this turn");
        AssertJUnit.assertFalse("boast needs an attack first", canPlay(me, boast));
        attack(me, Map.of(), r);
        AssertJUnit.assertTrue("it attacked", canPlay(me, ability(current(r), "dies this turn")));
        AssertJUnit.assertFalse("another creature only", ability(current(r), "dies this turn").canTarget(current(r)));
        activate(current(r), "dies this turn", victim);
        resolve();
        AssertJUnit.assertEquals("B paid", 1, tapped(me));
        AssertJUnit.assertFalse("once each turn", canPlay(me, ability(current(r), "dies this turn")));
        kill(bystander);
        AssertJUnit.assertTrue("an untargeted creature stays dead", in(bystander, ZoneType.Graveyard));
        kill(victim);
        resolve();
        AssertJUnit.assertEquals("returned under my control", 1, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));
        AssertJUnit.assertEquals("not theirs", 0, countNamed(opp, ZoneType.Battlefield, "Woolly Thoctar"));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("only this turn: a later death isn't returned", canPlay(me, ability(current(r), "dies this turn")));
    }

    @Test
    public void riderKingOfConquerors() {
        newGame();
        final Card r = creature("Rider King of Conquerors", me);
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.TRAMPLE) && current(r).hasKeyword(Keyword.HASTE));
        library(opp, "Mana Leak", "Arbor Elf", "Mountain", "Forest", "Ornithopter", "Woolly Thoctar");
        choices(me).prefer = x -> x instanceof Card && (((Card) x).isLand() || named(x, "Ornithopter") || named(x, "Arbor Elf"));
        choices(me).confirm = true;
        final int life = opp.getLife();
        final int lib = count(opp, ZoneType.Library);
        attack(me, Map.of(), r);
        AssertJUnit.assertEquals("3 damage", life - 3, opp.getLife());
        AssertJUnit.assertEquals("exiled three: Woolly, Ornithopter, Forest", lib - 3, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals("the land is mine", 1, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals("cast for free", 1, countNamed(me, ZoneType.Battlefield, "Ornithopter"));
        AssertJUnit.assertEquals("a spell that wasn't chosen stays exiled", 1, countNamed(opp, ZoneType.Exile, "Woolly Thoctar"));
        AssertJUnit.assertEquals("the next cards were left in the library", 1, countNamed(opp, ZoneType.Library, "Mountain"));
        AssertJUnit.assertEquals(0, tapped(me));

        // +3/+0 for each other attacker; exile as many cards as the damage
        newGame();
        final Card r2 = creature("Rider King of Conquerors", me);
        final Card o1 = creature("Ornithopter", me);
        final Card o2 = creature("Ornithopter", me);
        library(opp, "Jump", "Jump", "Jump", "Jump", "Jump", "Jump", "Jump", "Jump", "Jump", "Jump");
        choices(me).prefer = x -> false;
        choices(me).confirm = false;
        final int life2 = opp.getLife();
        final int lib2 = count(opp, ZoneType.Library);
        choices(me).attackers = List.of(r2, o1, o2);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        AssertJUnit.assertEquals("+3/+0 for each of two others: 9/5", 905, pt(current(r2)));
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("9 damage", life2 - 9, opp.getLife());
        AssertJUnit.assertEquals("nine cards exiled", lib2 - 9, count(opp, ZoneType.Library));
    }

    @Test
    public void rubblehulk() {
        newGame();
        lands("Forest", 3, me);
        final Card h = creature("Rubblehulk", me);
        AssertJUnit.assertEquals("one for each land", 303, pt(current(h)));
        lands("Forest", 1, me);
        resolve();
        AssertJUnit.assertEquals(404, pt(current(h)));

        // bloodrush
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 3, me);
        final Card att = creature("Bastion Buster", me);
        choices(me).attackers = List.of(att);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        final Card hand = hand("Rubblehulk", me);
        activate(hand, "Bloodrush", att);
        AssertJUnit.assertEquals("+X/+X with four lands: 6/8", 608, pt(current(att)));
        AssertJUnit.assertTrue("discarded", in(hand, ZoneType.Graveyard));
        AssertJUnit.assertEquals("1RG", 3, tapped(me));
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("until end of turn", 608, pt(current(att)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(204, pt(current(att)));

        // from the graveyard: search for a land
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        final Card gy = grave("Rubblehulk", me);
        library(me, "Forest", "Ornithopter", "Mountain");
        choices(me).prefer = x -> x instanceof Card && ((Card) x).isLand();
        activate(gy, "Search your library for a land");
        AssertJUnit.assertTrue("exiled as a cost", in(gy, ZoneType.Exile));
        AssertJUnit.assertEquals("a land card is in play", 3, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals("RG", 2, tapped(me));
    }

    @Test
    public void joltChaser() {
        newGame();
        lands("Mountain", 6, me);
        final Card opponent = creature("Woolly Thoctar", opp);
        final Card c = hand("Jolt Chaser", me);
        final SpellAbility sa = c.getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        choices(me).targets = List.of(opp);
        cast(me, sa, null);
        resolve();
        AssertJUnit.assertEquals("X +1/+1 counters", 2, p1p1(current(c)));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.DOUBLE_STRIKE));
        AssertJUnit.assertEquals("2/2", 202, pt(current(c)));
        AssertJUnit.assertEquals("damage equal to its power", 18, opp.getLife());
        AssertJUnit.assertEquals("X + 2 + RR", 6, tapped(me));
        AssertJUnit.assertEquals("still there", 0, opponent.getDamage());

        // no targets: no damage
        newGame();
        lands("Mountain", 5, me);
        final Card c2 = hand("Jolt Chaser", me);
        final SpellAbility sa2 = c2.getFirstSpellAbility();
        sa2.setXManaCostPaid(1);
        choices(me).targets = List.of();
        cast(me, sa2, null);
        resolve();
        AssertJUnit.assertEquals(1, p1p1(current(c2)));
        AssertJUnit.assertEquals("up to any number: none", 20, opp.getLife());

        // evoke XRR: enters with X counters, deals damage, then is sacrificed
        newGame();
        lands("Mountain", 3, me);
        final Card c3 = hand("Jolt Chaser", me);
        final SpellAbility evoke = alternative(c3, SpellAbility::isEvoke);
        evoke.setXManaCostPaid(1);
        choices(me).targets = List.of(opp);
        cast(me, evoke, null);
        resolve();
        AssertJUnit.assertEquals("one damage from the 1/1", 19, opp.getLife());
        AssertJUnit.assertTrue("sacrificed", in(c3, ZoneType.Graveyard));
        AssertJUnit.assertEquals("X + RR", 3, tapped(me));
    }

    @Test
    public void circuTheLobotomist() {
        newGame();
        lands("Island", 3, me);
        library(opp, "Jump", "Mana Leak", "Concentrate", "Ornithopter");
        choices(me).targets = List.of(opp);
        choices(me).order = List.of("Concentrate", "Ornithopter", "Mana Leak");
        final Card c = hand("Circu the Lobotomist", me);
        cast(me, c.getFirstSpellAbility(), null);
        resolve();
        AssertJUnit.assertTrue("flash: cast", in(c, ZoneType.Battlefield));
        final List<Card> lib = new java.util.ArrayList<>(opp.getCardsIn(ZoneType.Library));
        AssertJUnit.assertEquals("top three put back in my order", List.of("Mana Leak", "Ornithopter", "Concentrate", "Jump"),
                List.of(lib.get(0).getName(), lib.get(1).getName(), lib.get(2).getName(), lib.get(3).getName()));

        // damage to a player mills that many
        newGame();
        final Card circu = creature("Circu the Lobotomist", me);
        final int lib2 = count(opp, ZoneType.Library);
        attack(me, Map.of(), circu);
        AssertJUnit.assertEquals("2 damage: mill 2", lib2 - 2, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));

        // casting a spell: may return it to hand
        newGame();
        lands("Island", 2, me);
        final Card circu2 = creature("Circu the Lobotomist", me);
        choices(me).confirm = true;
        cast(hand("Jump", me), circu2);
        resolve();
        AssertJUnit.assertTrue("returned to hand", in(circu2, ZoneType.Hand));

        newGame();
        lands("Island", 2, me);
        final Card circu3 = creature("Circu the Lobotomist", me);
        choices(me).confirm = false;
        cast(hand("Jump", me), circu3);
        resolve();
        AssertJUnit.assertTrue("may: stays", in(circu3, ZoneType.Battlefield));
    }

    @Test
    public void goblinBlowhard() {
        newGame();
        final Card b = creature("Goblin Blowhard", me);
        lands("Mountain", 1, me);
        final SpellAbility boast = ability(b, "Add RRR");
        AssertJUnit.assertFalse("boast needs an attack", canPlay(me, boast));
        attack(me, Map.of(), b);
        final Card cohort = hand("Boisterous Cohort", me);
        final Card spell = hand("Searing Touch", me);
        cast(me, ability(current(b), "Add RRR"), null);
        AssertJUnit.assertEquals("1 paid for RRR", 1, tapped(me));
        AssertJUnit.assertEquals("RRR", 3, pool(me, ManaAtom.RED));
        AssertJUnit.assertTrue("a Goblin spell can use it", canPay(cohort.getFirstSpellAbility(), me));
        cast(me, cohort.getFirstSpellAbility(), null);
        AssertJUnit.assertTrue(in(cohort, ZoneType.Battlefield));
        AssertJUnit.assertEquals("one of the three red mana was spent", 2, pool(me, ManaAtom.RED));
        AssertJUnit.assertFalse("a non-Goblin spell can't", canPay(spell.getFirstSpellAbility(), me));
        AssertJUnit.assertFalse("only once each turn", canPlay(me, ability(current(b), "Add RRR")));
    }

    @Test
    public void siegeTrollAttacks() {
        newGame();
        final Card t = creature("Siege Troll", me);
        AssertJUnit.assertEquals(603, pt(current(t)));
        choices(me).attackers = null;
        final int life = opp.getLife();
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("it had to attack", life - 6, opp.getLife());
    }

    @Test
    public void siegeTrollRegenerates() {
        newGame();
        final Card t = creature("Siege Troll", me);
        destroy(t);
        AssertJUnit.assertTrue("regenerated the first time", in(current(t), ZoneType.Battlefield));
        AssertJUnit.assertTrue("tapped", current(t).isTapped());
        destroy(t);
        AssertJUnit.assertTrue("not the second time this turn", in(t, ZoneType.Graveyard));

        newGame();
        final Card t2 = creature("Siege Troll", me);
        destroy(t2);
        AssertJUnit.assertTrue(in(current(t2), ZoneType.Battlefield));
        playUntil(opp, PhaseType.UPKEEP);
        destroy(t2);
        AssertJUnit.assertTrue("the first time each turn again", in(current(t2), ZoneType.Battlefield));
    }

    @Test
    public void jadeFangGorgon() {
        newGame();
        final Card j = creature("Jade Fang Gorgon", me);
        AssertJUnit.assertTrue(current(j).hasKeyword(Keyword.REACH));
        AssertJUnit.assertEquals(301, pt(current(j)));
        kill(j);
        lands("Forest", 5, me);
        final Card victim = creature("Arbor Elf", me);
        final Card back = grave("Ornithopter", me);
        choices(me).targets = List.of(back);
        activate(current(j), "Scavenge", victim);
        resolve();
        AssertJUnit.assertEquals("three +1/+1 counters", 3, p1p1(current(victim)));
        AssertJUnit.assertTrue("exiled", in(j, ZoneType.Exile));
        AssertJUnit.assertEquals("target card from my graveyard on top of my library", "Ornithopter",
                me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("4G", 5, tapped(me));
    }

    // ---- group D: graveyard counts, suspend, effects that last, alternative costs ----

    private SpellAbility suspend(final Card c) {
        return alternative(c, sa -> sa.getDescription().startsWith("Suspend"));
    }

    private SpellAbility mayPlayCast(final Player p, final Card c) {
        final SpellAbility base = c.getFirstSpellAbility();
        base.setActivatingPlayer(p);
        return forge.game.GameActionUtil.getAlternativeCosts(base, p, false).stream()
                .filter(a -> a.getMayPlay() != null).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no may-play cast for " + p));
    }

    private boolean castable(final Player p, final Card c) {
        final SpellAbility sa = c.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.checkRestrictions(c, p);
    }

    @Test
    public void sporiagoyf() {
        newGame();
        final Card s = creature("Sporiagoyf", me);
        AssertJUnit.assertEquals("empty graveyard: 0/1", 1, pt(current(s)));
        grave("Ornithopter", me);
        grave("Arbor Elf", me);
        resolve();
        AssertJUnit.assertEquals("two nonsorcery cards: 2/3", 203, pt(current(s)));
        grave("Thrilling Finale", me);
        resolve();
        AssertJUnit.assertEquals("a sorcery doesn't count", 203, pt(current(s)));
        grave("Ornithopter", opp);
        resolve();
        AssertJUnit.assertEquals("only my graveyard", 203, pt(current(s)));
        grave("Forest", me);
        resolve();
        AssertJUnit.assertEquals("a land card counts", 304, pt(current(s)));

        // scavenge 1BG: counters equal to its power
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 2, me);
        grave("Ornithopter", me);
        grave("Arbor Elf", me);
        grave("Ornithopter", me);
        final Card g = grave("Sporiagoyf", me);
        final Card target = creature("Woolly Thoctar", me);
        activate(g, "Scavenge", target);
        AssertJUnit.assertEquals("power 3 in the graveyard: three counters", 3, p1p1(current(target)));
        AssertJUnit.assertTrue("exiled", in(g, ZoneType.Exile));
        AssertJUnit.assertEquals("1BG", 3, tapped(me));
    }

    @Test
    public void simmeringRitual() {
        newGame();
        lands("Mountain", 2, me);
        final Card sr = hand("Simmering Ritual", me);
        cast(sr);
        AssertJUnit.assertEquals("RRR", 3, pool(me, ManaAtom.RED));
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("mana stays through steps and phases this turn", 3, pool(me, ManaAtom.RED));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("but not into the next turn", 0, me.getManaPool().totalMana());

        // suspend 2-2R
        newGame();
        lands("Mountain", 3, me);
        final Card s = hand("Simmering Ritual", me);
        cast(me, suspend(s), null);
        AssertJUnit.assertTrue("suspended", in(s, ZoneType.Exile));
        AssertJUnit.assertEquals(2, current(s).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("2R", 3, tapped(me));
        choices(me).confirm = true;
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(1, current(s).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast when the last counter is removed", in(s, ZoneType.Graveyard));
        AssertJUnit.assertEquals("RRR", 3, pool(me, ManaAtom.RED));
    }

    @Test
    public void ancestralWhispers() {
        newGame();
        lands("Island", 5, me);
        final int hand0 = count(me, ZoneType.Hand);
        cast(hand("Ancestral Whispers", me), me);
        AssertJUnit.assertEquals("I draw three", hand0 + 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(5, tapped(me));

        newGame();
        lands("Island", 5, me);
        final int oppHand = count(opp, ZoneType.Hand);
        cast(hand("Ancestral Whispers", me), opp);
        AssertJUnit.assertEquals("target player draws three", oppHand + 3, count(opp, ZoneType.Hand));

        newGame();
        lands("Island", 1, me);
        final Card a = hand("Ancestral Whispers", me);
        cast(me, suspend(a), null);
        AssertJUnit.assertEquals("suspend 5-U", 5, current(a).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals(1, tapped(me));
        choices(me).confirm = true;
        choices(me).targets = List.of(me);
        for (int i = 0; i < 4; i++) {
            playUntil(me, PhaseType.UPKEEP);
            AssertJUnit.assertTrue(in(a, ZoneType.Exile));
        }
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast from suspend", in(a, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew three", 3, me.getNumDrawnThisTurn());
    }

    @Test
    public void silentBladeOni() {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 4, me);
        final Card cohort = hand("Boisterous Cohort", opp);
        final Card land = hand("Mountain", opp);
        choices(me).confirm = true;
        final Card att = creature("Arbor Elf", me);
        choices(me).attackers = List.of(att);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(me).attackers = List.of();
        final Card oni = hand("Silent-Blade Oni", me);
        activate(oni, "Ninjutsu");
        AssertJUnit.assertTrue("ninjutsu returned the attacker", in(att, ZoneType.Hand));
        AssertJUnit.assertTrue("tapped and attacking", current(oni).isAttacking() && current(oni).isTapped());
        AssertJUnit.assertEquals("4UB", 6, tapped(me));
        final int life = opp.getLife();
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("6 damage", life - 6, opp.getLife());
        AssertJUnit.assertTrue("cast their spell for free", in(cohort, ZoneType.Battlefield) || countNamed(me, ZoneType.Battlefield, "Boisterous Cohort") == 1);
        AssertJUnit.assertEquals("it is mine", 1, countNamed(me, ZoneType.Battlefield, "Boisterous Cohort"));
        AssertJUnit.assertTrue("a land can't be cast", in(land, ZoneType.Hand));

        // may: declined
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 4, me);
        final Card cohort2 = hand("Boisterous Cohort", opp);
        choices(me).confirm = false;
        final Card att2 = creature("Arbor Elf", me);
        choices(me).attackers = List.of(att2);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(me).attackers = List.of();
        activate(hand("Silent-Blade Oni", me), "Ninjutsu");
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertTrue("declined", in(cohort2, ZoneType.Hand));
    }

    @Test
    public void villainousWealth() {
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        lands("Island", 3, me);
        library(opp, "Woolly Thoctar", "Boisterous Cohort");
        final Card cohort = opp.getCardsIn(ZoneType.Library).get(0);
        final Card woolly = opp.getCardsIn(ZoneType.Library).get(1);
        AssertJUnit.assertEquals("Boisterous Cohort on top", "Boisterous Cohort", cohort.getName());
        final Card vw = hand("Villainous Wealth", me);
        vw.getFirstSpellAbility().setXManaCostPaid(2);
        choices(me).targets = List.of(opp);
        cast(me, vw.getFirstSpellAbility(), targeting(opp));
        resolve();
        AssertJUnit.assertEquals("X B G U", 5, tapped(me));
        AssertJUnit.assertTrue("exiled the top two", in(cohort, ZoneType.Exile) && in(woolly, ZoneType.Exile));
        AssertJUnit.assertFalse("mana value 1: can be cast", current(cohort).mayPlay(me).isEmpty());
        AssertJUnit.assertTrue("mana value 3 is more than X", current(woolly).mayPlay(me).isEmpty());
        playUntil(opp, PhaseType.UPKEEP);
        resolve();
        game.getAction().checkStaticAbilities();
        AssertJUnit.assertEquals("for as long as it remains exiled (the AI cast it for free)", 1, countNamed(me, ZoneType.Battlefield, "Boisterous Cohort"));
        AssertJUnit.assertEquals("without paying its mana cost", 5, tapped(me));
        AssertJUnit.assertTrue("the other card stays exiled", in(woolly, ZoneType.Exile));

        // 2, discard: create a Treasure
        newGame();
        lands("Forest", 2, me);
        final Card d = hand("Villainous Wealth", me);
        activate(d, "Treasure");
        AssertJUnit.assertTrue("discarded", in(d, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a Treasure", 1, tokens(me).size());
        AssertJUnit.assertEquals("Treasure", "Treasure Token", tokens(me).get(0).getName());
    }

    @Test
    public void esperAscendancy() {
        newGame();
        enter("Esper Ascendancy", me);
        final Card plain = creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue("my creatures are artifacts", current(plain).isArtifact());
        AssertJUnit.assertTrue(current(plain).isCreature());
        AssertJUnit.assertFalse("not the opponent's", current(creature("Woolly Thoctar", opp)).isArtifact());
        choices(me).cardName = "Ornithopter";
        playUntil(me, PhaseType.END_OF_TURN);
        resolve();
        final Card mine = hand("Ornithopter", me);
        final Card theirs = hand("Ornithopter", opp);
        final Card other = hand("Arbor Elf", opp);
        AssertJUnit.assertFalse("the name is locked for me", castable(me, mine));
        AssertJUnit.assertFalse("and for the opponent", castable(opp, theirs));
        AssertJUnit.assertTrue("another name isn't", castable(opp, other));
        choices(me).cardName = "Jump";
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("through the opponent's turn", castable(opp, theirs));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("and my next turn", castable(me, mine));
        playUntil(me, PhaseType.END_OF_TURN);
        resolve();
        AssertJUnit.assertFalse("still until the end of that turn", castable(me, mine));
        final Card jump = hand("Jump", me);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("then it ends", castable(me, mine));
        AssertJUnit.assertFalse("and Jump is named now", castable(me, jump));

        // twenty artifacts at my upkeep win the game
        newGame();
        enter("Esper Ascendancy", me);
        for (int i = 0; i < 19; i++) {
            creature("Woolly Thoctar", me);
        }
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("nineteen artifacts: no", game.isGameOver());
        creature("Woolly Thoctar", me);
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("twenty artifacts: I win", game.isGameOver());
        AssertJUnit.assertTrue(opp.hasLost());
    }

    @Test
    public void grixisAscendancy() {
        newGame();
        enter("Grixis Ascendancy", me);
        library(opp, "Arbor Elf", "Forest", "Forest", "Forest");
        final Card elf = opp.getCardsIn(ZoneType.Library).get(3);
        AssertJUnit.assertEquals("Arbor Elf", elf.getName());
        choices(me).targets = List.of(opp);
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("exiled until a nonland card: the Elf", in(elf, ZoneType.Exile));
        AssertJUnit.assertEquals("two lands too (the first was drawn)", 3, count(opp, ZoneType.Exile));
        AssertJUnit.assertFalse("I may cast it", current(elf).mayPlay(me).isEmpty());
        for (final Card c : opp.getCardsIn(ZoneType.Exile)) {
            if (c.isLand()) {
                AssertJUnit.assertTrue("not a land", current(c).mayPlay(me).isEmpty());
            }
        }
        lands("Island", 1, me);
        final SpellAbility sa = mayPlayCast(me, current(elf));
        cast(me, sa, null);
        AssertJUnit.assertEquals("cast with blue mana", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals(1, tapped(me));
        AssertJUnit.assertEquals("it is mine", 0, countNamed(opp, ZoneType.Battlefield, "Arbor Elf"));
    }

    @Test
    public void koheinoChronicler() {
        newGame();
        final Card k = creature("Koheino Chronicler", me);
        AssertJUnit.assertEquals(103, pt(current(k)));
        me.setLife(100, null);
        resolve();
        final Card spell = hand("Boisterous Cohort", me);
        resolve();
        AssertJUnit.assertFalse("free while my life is above my library size", current(spell).mayPlay(me).isEmpty());
        AssertJUnit.assertTrue("not for the opponent's cards", current(hand("Boisterous Cohort", opp)).mayPlay(me).isEmpty());
        final SpellAbility free = mayPlayCast(me, current(spell));
        cast(me, free, null);
        AssertJUnit.assertEquals("cast with no lands", 1, countNamed(me, ZoneType.Battlefield, "Boisterous Cohort"));

        // life not greater than the library: no
        newGame();
        creature("Koheino Chronicler", me);
        final int lib = count(me, ZoneType.Library);
        me.setLife(lib, null);
        final Card spell2 = hand("Boisterous Cohort", me);
        resolve();
        AssertJUnit.assertTrue("equal isn't greater", current(spell2).mayPlay(me).isEmpty());
        me.setLife(lib + 1, null);
        resolve();
        AssertJUnit.assertFalse("one more is", current(spell2).mayPlay(me).isEmpty());

        // 1: put target card from the graveyard on the bottom
        newGame();
        lands("Island", 1, me);
        final Card kc = creature("Koheino Chronicler", me);
        final Card g = grave("Ornithopter", me);
        activate(kc, "bottom of your library", g);
        AssertJUnit.assertTrue(in(g, ZoneType.Library));
        final List<Card> libCards = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        AssertJUnit.assertEquals("on the bottom", "Ornithopter", libCards.get(libCards.size() - 1).getName());
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void annihilatorPulse() {
        newGame();
        lands("Mountain", 2, me);
        lands("Plains", 3, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card orn = creature("Ornithopter", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card land = lands("Forest", 1, opp).get(0);
        choices(me).number = 3;
        cast(hand("Annihilator Pulse", me));
        AssertJUnit.assertTrue("mana value 3: mine", in(mine, ZoneType.Exile));
        AssertJUnit.assertTrue("mana value 3: theirs", in(theirs, ZoneType.Exile));
        AssertJUnit.assertTrue("another mana value stays", in(orn, ZoneType.Battlefield));
        AssertJUnit.assertTrue("lands stay", in(land, ZoneType.Battlefield));
        AssertJUnit.assertEquals("1RRWW", 5, tapped(me));

        newGame();
        lands("Mountain", 2, me);
        lands("Plains", 3, me);
        final Card nonland0 = creature("Ornithopter", me);
        final Card land0 = lands("Forest", 1, me).get(0);
        choices(me).number = 0;
        cast(hand("Annihilator Pulse", me));
        AssertJUnit.assertTrue("mana value 0: the Ornithopter goes", in(nonland0, ZoneType.Exile));
        AssertJUnit.assertTrue("not lands", in(land0, ZoneType.Battlefield));

        // exile a red card and a white card from the hand instead of paying
        newGame();
        final Card red = hand("Boisterous Cohort", me);
        final Card white = hand("Ministrant of Obligation", me);
        final Card victim = creature("Woolly Thoctar", opp);
        final Card pulse = hand("Annihilator Pulse", me);
        pulse.getFirstSpellAbility().setActivatingPlayer(me);
        final List<SpellAbility> alts = forge.game.GameActionUtil.getAlternativeCosts(pulse.getFirstSpellAbility(), me, true);
        AssertJUnit.assertEquals(1, alts.size());
        choices(me).number = 3;
        put(me, alts.get(0), targeting());
        resolve();
        AssertJUnit.assertTrue("both exiled from the hand", in(red, ZoneType.Exile) && in(white, ZoneType.Exile));
        AssertJUnit.assertTrue("cast for no mana", in(victim, ZoneType.Exile));
        AssertJUnit.assertEquals(0, tapped(me));

        // two red cards are not enough
        newGame();
        hand("Boisterous Cohort", me);
        hand("Boisterous Cohort", me);
        final Card p2 = hand("Annihilator Pulse", me);
        p2.getFirstSpellAbility().setActivatingPlayer(me);
        for (final SpellAbility alt : forge.game.GameActionUtil.getAlternativeCosts(p2.getFirstSpellAbility(), me, true)) {
            AssertJUnit.assertFalse("needs a white card", forge.ai.ComputerUtilCost.canPayCost(alt, me, false));
        }
    }

    @Test
    public void wornCobblestone() {
        newGame();
        final Card mull = creature("Mulldrifter", me);
        resolve();
        final int hand0 = count(me, ZoneType.Hand);
        lands("Plains", 2, me);
        choices(me).payUnless = true;
        final Card w = enter("Worn Cobblestone", me);
        resolve();
        AssertJUnit.assertTrue("enters tapped", current(w).isTapped() || tapped(me) >= 2);
        AssertJUnit.assertEquals("WW paid", 2, me.getCardsIn(ZoneType.Battlefield).stream()
                .filter(c -> named(c, "Plains") && c.isTapped()).count());
        AssertJUnit.assertEquals("blinked three times: Mulldrifter drew 2 each time", hand0 + 6, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Mulldrifter"));

        // not paid: nothing happens
        newGame();
        creature("Mulldrifter", me);
        resolve();
        final int hand1 = count(me, ZoneType.Hand);
        lands("Plains", 2, me);
        choices(me).payUnless = false;
        final Card w2 = enter("Worn Cobblestone", me);
        resolve();
        AssertJUnit.assertEquals("nothing", hand1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("it entered tapped", current(w2).isTapped());

        // T: add W
        newGame();
        final Card w3 = lands("Worn Cobblestone", 1, me).get(0);
        untapAll(me);
        mana(w3, "Add W");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.WHITE));
    }

    @Test
    public void replicateForm() {
        newGame();
        final Card form = enter("Replicate Form", me);
        AssertJUnit.assertFalse(current(form).isCreature());
        creature("Woolly Thoctar", opp);
        resolve();
        AssertJUnit.assertFalse("only my creatures", current(form).isCreature());
        creature("Woolly Thoctar", me);
        resolve();
        AssertJUnit.assertTrue("it became a copy", current(form).isCreature());
        AssertJUnit.assertEquals("Woolly Thoctar", current(form).getName());
        AssertJUnit.assertEquals(604, pt(current(form)));
    }

    @Test
    public void rotTailShaman() {
        newGame();
        final Card a = creature("Rot-Tail Shaman", me);
        final Card b = creature("Rot-Tail Shaman", me);
        AssertJUnit.assertEquals(202, pt(current(a)));
        choices(me).attackers = List.of(b);
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("another Rat attacked: E", 1, me.getCounters(CounterEnumType.ENERGY));
        choices(me).attackers = List.of();
        // pay EEE and sacrifice a Rat that isn't attacking or blocking
        me.setCounters(CounterEnumType.ENERGY, 3);
        final Card victim = creature("Woolly Thoctar", opp);
        choices(me).modes.add("-1/-1 counter on each creature");
        activate(current(a), "Choose one");
        resolve();
        AssertJUnit.assertEquals("three energy paid", 0, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("a Rat was sacrificed", 1, me.getCreaturesInPlay().stream().filter(c -> c.getName().equals("Rot-Tail Shaman")).count());
        AssertJUnit.assertEquals("a -1/-1 counter on each of their creatures", 1, m1m1(current(victim)));
        AssertJUnit.assertEquals("not on mine", 0, m1m1(me.getCreaturesInPlay().get(0)));

        newGame();
        final Card c = creature("Rot-Tail Shaman", me);
        creature("Rot-Tail Shaman", me);
        me.setCounters(CounterEnumType.ENERGY, 3);
        choices(me).modes.add("loses 4 life");
        activate(current(c), "Choose one", opp);
        resolve();
        AssertJUnit.assertEquals("target player loses 4 life", 16, opp.getLife());

        // not enough energy
        newGame();
        final Card d = creature("Rot-Tail Shaman", me);
        creature("Rot-Tail Shaman", me);
        me.setCounters(CounterEnumType.ENERGY, 2);
        AssertJUnit.assertFalse(canPlay(me, ability(current(d), "Choose one")));
    }

    @Test
    public void fiendishBlessing() {
        newGame();
        lands("Swamp", 2, me);
        final Card wall = creature("Crop Watcher", me);
        AssertJUnit.assertTrue(current(wall).hasKeyword(Keyword.DEFENDER));
        final Card fb = hand("Fiendish Blessing", me);
        cast(fb, wall);
        AssertJUnit.assertFalse("loses defender", current(wall).hasKeyword(Keyword.DEFENDER));
        AssertJUnit.assertEquals("+3/+3: 3/7", 307, pt(current(wall)));
        AssertJUnit.assertEquals("1B", 2, tapped(me));
        final Card other = creature("Ornithopter", me);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("at my end step I sacrifice a creature", 1, me.getCreaturesInPlay().size());

        // when it goes to the graveyard, copy it onto a target creature
        newGame();
        lands("Swamp", 2, me);
        final Card victim = creature("Arbor Elf", me);
        final Card receiver = creature("Woolly Thoctar", me);
        cast(hand("Fiendish Blessing", me), victim);
        AssertJUnit.assertEquals("1/1 gets +3/+3", 404, pt(current(victim)));
        choices(me).confirm = true;
        choices(me).targets = List.of(receiver);
        kill(victim);
        resolve();
        AssertJUnit.assertEquals("a token copy of the Aura is on the target: 6/4 + 3/+3", 907, pt(current(receiver)));
        AssertJUnit.assertEquals("a token", 1, tokens(me).size());
    }

}
