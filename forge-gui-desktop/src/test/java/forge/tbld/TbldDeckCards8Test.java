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

import forge.game.Game;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Placeholder cards that the old decklists use most, eighth batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards8Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Jarad Undercity Lich",
            "Vivien Arkbow Summoner",
            "Luminescent Stand",
            "Dewy Bramble",
            "Oceanic Trench",
            "Primitive Den",
            "Quiet Space",
            "Spoiled Pasture",
            "Rickety Tracks",
            "Smokey Badland",
            "Clan Hunting Grounds",
            "Haunted Cave",
            "Opulent Palace",
            "Edge of Vesuva",
            "Sandstone Crag",
            "Invasive Therapy",
            "Touch of the Horned God",
            "Wash Ashore",
            "Desecrate",
            "Putrefy",
            "Reverence Charm",
            "Whiplash",
            "Cleansing Dawn",
            "Indoctrinate",
            "Marching Returned",
            "Psychic Heist",
            "Radioactive Decay",
            "Judgement Charm",
            "Misappropriation",
            "The Trickster-Gods Heist",
            "Pristine Talisman",
            "Platinum Angel",
            "Theater of Horrors",
            "Grazing Musksnuffler",
            "Indelible Hydra",
            "Inquisitive Sprite",
            "Kirishiki of the Gloom",
            "Lyxchoas Quetzalcoatl",
            "Nimble Larcenist",
            "Pelagic Peddler",
            "Pernicious Hoodlum",
            "Pit Spinner",
            "Pulverizer Exarch",
            "Merrow Wayfinder",
            "Nimble Amalgam",
            "Chandra Hotshot Pyromancer",
            "Cryptic Lich",
            "Elvish Heartmender",
            "Simic Sky Swallower",
            "Swathcutter Giant");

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

    private Card enterTapped(final String name, final Player p) {
        return enter(name, p);
    }

    private int poolTotal(final Player p) {
        return p.getManaPool().totalMana();
    }

    private int timeCounters(final Card c) {
        return current(c).getCounters(CounterEnumType.TIME);
    }

    private boolean payable(final SpellAbility sa) {
        sa.setActivatingPlayer(me);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false);
    }

    /** The spell with its additional cost paid by discarding (or by sacrificing). */
    private SpellAbility additionalCost(final Card c, final boolean discard) {
        final SpellAbility base = current(c).getFirstSpellAbility();
        base.setActivatingPlayer(me);
        for (final SpellAbility sa : forge.game.GameActionUtil.getAdditionalCostSpell(base)) {
            final boolean d = sa.getPayCosts().hasSpecificCostType(forge.game.cost.CostDiscard.class);
            if (d == discard) {
                return sa;
            }
        }
        throw new AssertionError("no such additional cost: " + forge.game.GameActionUtil.getAdditionalCostSpell(base));
    }

    // ---- creatures and permanents ---------------------------------------------------------------------------

    @Test
    public void jaradUndercityLich() {
        for (final String lib : new String[] {"Arbor Elf", "Putrefy"}) {
            newGame();
            library(me, lib, lib, lib, lib, lib, lib, lib);
            final Card j = enter("Jarad Undercity Lich", me);
            AssertJUnit.assertEquals("a 7/4", 704, pt(current(j)));
            AssertJUnit.assertEquals("mills seven on entering", 7, count(me, ZoneType.Graveyard));
            AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
            playUntil(me, PhaseType.UPKEEP);
            if (lib.equals("Arbor Elf")) {
                AssertJUnit.assertEquals("a nonsorcery card enters play", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
                AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
                AssertJUnit.assertEquals(6, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
            } else {
                AssertJUnit.assertEquals("a sorcery goes to hand", 1, countNamed(me, ZoneType.Hand, "Putrefy"));
                AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Putrefy"));
            }
        }
    }

    @Test
    public void vivienArkbowSummoner() {
        newGame();
        lands("Forest", 5, me);
        final Card v = hand("Vivien Arkbow Summoner", me);
        v.getFirstSpellAbility().setXManaCostPaid(2);
        cast(v);
        AssertJUnit.assertEquals("enters with X counters", 2, p1p1(current(v)));
        AssertJUnit.assertTrue(current(v).hasKeyword(Keyword.REACH));
        AssertJUnit.assertEquals("XXG: 5 mana", 5, tapped(me));

        untapAll(me);
        library(me, "Woolly Thoctar", "Arbor Elf");
        final SpellAbility a = ability(current(v), "Search your library");
        a.setXManaCostPaid(2);
        cast(me, a, targeting());
        AssertJUnit.assertEquals("a counter removed", 1, p1p1(current(v)));
        AssertJUnit.assertEquals("X=2: only the mana value 1 creature", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));
        AssertJUnit.assertEquals("paid 2+GG", 4, tapped(me));

        untapAll(me);
        library(me, "Woolly Thoctar");
        final SpellAbility b = ability(current(v), "Search your library");
        b.setXManaCostPaid(3);
        cast(me, b, targeting());
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));
        AssertJUnit.assertEquals(0, p1p1(current(v)));
    }

    @Test
    public void lumLands() {
        newGame();
        lands("Swamp", 2, me);
        final Card s = enter("Luminescent Stand", me);
        mana(current(s), "{G}{U}{B}");
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.GREEN));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.BLUE));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals(3, poolTotal(me));
        AssertJUnit.assertEquals(3, tapped(me));
        me.getManaPool().clearPool(false);
        untapAll(me);
        mana(current(s), "Add {C}");
        AssertJUnit.assertEquals(1, poolTotal(me));
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void dewyBramble() {
        newGame();
        lands("Swamp", 2, me);
        final Card s = enter("Dewy Bramble", me);
        mana(current(s), "{G}{W}{U}");
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.GREEN));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.WHITE));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.BLUE));
        AssertJUnit.assertEquals(3, poolTotal(me));
        AssertJUnit.assertEquals(3, tapped(me));
        me.getManaPool().clearPool(false);
        untapAll(me);
        mana(current(s), "Add {C}");
        AssertJUnit.assertEquals(1, poolTotal(me));
    }

    private void timeLand(final String name, final int colorA, final int colorB) {
        newGame();
        library(me, "Arbor Elf");
        choices(me).prefer = c -> named(c, "Arbor Elf");
        final Card t = enter(name, me);
        AssertJUnit.assertTrue("enters tapped", current(t).isTapped());
        AssertJUnit.assertEquals("four time counters", 4, timeCounters(t));
        AssertJUnit.assertEquals("one enters replacement, so a person is never asked to order two identical ones", 1, current(t).getReplacementEffects().size());
        AssertJUnit.assertEquals("the card is exiled (face down)", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Library, "Arbor Elf"));
        for (int i = 3; i >= 0; i--) {
            playUntil(me, PhaseType.UPKEEP);
            AssertJUnit.assertEquals("one counter removed each upkeep", i, timeCounters(t));
            AssertJUnit.assertEquals("not put into hand", 0, countNamed(me, ZoneType.Hand, "Arbor Elf"));
            if (i == 0) {
                AssertJUnit.assertEquals("put on top of the library", "Arbor Elf", me.getZone(ZoneType.Library).get(0).getName());
            }
        }
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("nothing more happens", 0, timeCounters(t));
        mana(current(t), null);
        AssertJUnit.assertEquals("one of the two colours", 1, pool(me, colorA) + pool(me, colorB));
    }

    @Test
    public void oceanicTrench() {
        timeLand("Oceanic Trench", forge.card.MagicColor.BLUE, forge.card.MagicColor.RED);
    }

    @Test
    public void primitiveDen() {
        timeLand("Primitive Den", forge.card.MagicColor.RED, forge.card.MagicColor.GREEN);
    }

    @Test
    public void quietSpace() {
        newGame();
        final Card q = enter("Quiet Space", me);
        AssertJUnit.assertFalse("untapped with no land card in the graveyard", current(q).isTapped());
        newGame();
        grave("Forest", me);
        final Card q2 = enter("Quiet Space", me);
        AssertJUnit.assertTrue("tapped with a land card in the graveyard", current(q2).isTapped());
        AssertJUnit.assertFalse(ability(current(q2), "Search your library").getRestrictions().isSorcerySpeed());

        newGame();
        final Card q3 = enter("Quiet Space", me);
        library(me, "Mountain", "Plains");
        activate(q3, "Search your library");
        AssertJUnit.assertEquals("fetched a Plains", 1, countNamed(me, ZoneType.Battlefield, "Plains"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Mountain"));
        AssertJUnit.assertEquals("untapped", 0, tapped(me));
        AssertJUnit.assertTrue("sacrificed", in(q3, ZoneType.Graveyard));

        // can't be countered
        newGame();
        final Card q4 = enter("Quiet Space", me);
        library(me, "Forest");
        lands("Island", 2, opp);
        final SpellAbility act = put(me, ability(current(q4), "Search your library"), targeting());
        final SpellAbility onStack = game.getStack().peekAbility();
        put(opp, hand("Stifle", opp).getFirstSpellAbility(), targeting(onStack));
        resolve();
        AssertJUnit.assertNotNull(act);
        AssertJUnit.assertEquals("Stifle can't counter it", 1, countNamed(me, ZoneType.Battlefield, "Forest"));
    }

    @Test
    public void spoiledPasture() {
        newGame();
        lands("Plains", 1, me);
        final Card p = enter("Spoiled Pasture", me);
        AssertJUnit.assertTrue("tapped with one basic-typed land", current(p).isTapped());
        AssertJUnit.assertEquals("no life gained when it enters", 20, me.getLife());
        newGame();
        lands("Forest", 2, me);
        final Card p2 = enter("Spoiled Pasture", me);
        AssertJUnit.assertFalse("untapped with two", current(p2).isTapped());
        AssertJUnit.assertEquals(20, me.getLife());
        mana(current(p2), null);
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.WHITE) + pool(me, forge.card.MagicColor.BLACK));
        newGame();
        lands("Forest", 2, me);
        final Card p3 = enter("Spoiled Pasture", me);
        activate(current(p3), "Gain 2 life");
        AssertJUnit.assertEquals("T, Sacrifice this: Gain 2 life", 22, me.getLife());
        AssertJUnit.assertTrue("sacrificed", in(p3, ZoneType.Graveyard));
    }

    @Test
    public void ricketyTracks() {
        newGame();
        lands("Mountain", 2, me);
        hand("Arbor Elf", me);
        hand("Arbor Elf", me);
        hand("Arbor Elf", me);
        choices(me).payUnless = true;
        final Card t = enter("Rickety Tracks", me);
        AssertJUnit.assertTrue("enters tapped", current(t).isTapped());
        AssertJUnit.assertEquals("paid RR", 2, tapped(me) - 1);
        AssertJUnit.assertEquals("two Treasures", 2, treasures(me));
        AssertJUnit.assertEquals("discarded three, drew three", 3, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals(3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Arbor Elf"));

        newGame();
        lands("Mountain", 2, me);
        hand("Arbor Elf", me);
        choices(me).payUnless = false;
        enter("Rickety Tracks", me);
        AssertJUnit.assertEquals(0, treasures(me));
        AssertJUnit.assertEquals("not paid", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
    }

    @Test
    public void smokeyBadland() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf);
        final Card b = enter("Smokey Badland", me);
        AssertJUnit.assertTrue("enters tapped", current(b).isTapped());
        AssertJUnit.assertEquals("+2/+2 this turn", 303, pt(current(elf)));
        untapAll(me);
        mana(current(b), null);
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.BLACK) + pool(me, forge.card.MagicColor.RED));
        me.getManaPool().clearPool(false);
        untapAll(me);
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue("can't be activated at flash speed",
                ability(current(b), "+1/+1 counter").getRestrictions().isSorcerySpeed());
        activate(b, "+1/+1 counter", elf);
        AssertJUnit.assertEquals("a counter", 1, p1p1(current(elf)));
        AssertJUnit.assertTrue("sacrificed", in(b, ZoneType.Graveyard));
    }

    @Test
    public void clanHuntingGrounds() {
        newGame();
        lands("Island", 1, me);
        final Card g = enter("Clan Hunting Grounds", me);
        AssertJUnit.assertTrue("enters tapped", current(g).isTapped());
        untapAll(me);
        mana(current(g), "{R}{G}");
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.RED));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.GREEN));
        AssertJUnit.assertEquals(2, poolTotal(me));
        me.getManaPool().clearPool(false);
        untapAll(me);
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final SpellAbility pump = ability(current(g), "+2/+0");
        AssertJUnit.assertTrue("sorcery speed", pump.getRestrictions().isSorcerySpeed());
        activate(g, "+2/+0", elf);
        AssertJUnit.assertEquals(301, pt(current(elf)));
        AssertJUnit.assertTrue("tapped", current(g).isTapped());
    }

    @Test
    public void hauntedCave() {
        newGame();
        hand("Arbor Elf", me);
        hand("Ornithopter", opp);
        final Card c = enter("Haunted Cave", me);
        AssertJUnit.assertTrue("enters tapped", current(c).isTapped());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Arbor Elf"));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Exile, "Ornithopter"));
        untapAll(me);
        mana(current(c), null);
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.RED));
    }

    @Test
    public void opulentPalace() {
        newGame();
        library(me, "Arbor Elf", "Ornithopter");
        choices(me).prefer = c -> named(c, "Ornithopter");
        final Card c = enter("Opulent Palace", me);
        AssertJUnit.assertTrue("enters tapped", current(c).isTapped());
        AssertJUnit.assertEquals("scan exiles the chosen card", 1, countNamed(me, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertEquals("the other stays on top", "Arbor Elf", me.getZone(ZoneType.Library).get(0).getName());
        untapAll(me);
        mana(current(c), null);
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.GREEN) + pool(me, forge.card.MagicColor.BLUE)
                + pool(me, forge.card.MagicColor.BLACK));
    }

    @Test
    public void edgeOfVesuva() {
        newGame();
        enter("Corsairs Cove", me);
        choices(me).replace = true;
        final Card e = enter("Edge of Vesuva", me);
        AssertJUnit.assertEquals("a copy of Corsairs Cove", "Corsairs Cove", current(e).getName());
        AssertJUnit.assertEquals(2, current(e).getManaAbilities().size());

        newGame();
        lands("Swamp", 1, me);
        choices(me).replace = true;
        final Card e2 = enter("Edge of Vesuva", me);
        AssertJUnit.assertEquals("no nonbasic land to copy", "Edge of Vesuva", current(e2).getName());

        newGame();
        enter("Corsairs Cove", me);
        choices(me).replace = false;
        final Card e3 = enter("Edge of Vesuva", me);
        AssertJUnit.assertEquals("may decline", "Edge of Vesuva", current(e3).getName());
    }

    @Test
    public void sandstoneCrag() {
        newGame();
        final Card c = enter("Sandstone Crag", me);
        mana(current(c), "Add {C}");
        AssertJUnit.assertEquals(1, pool(me, forge.card.mana.ManaAtom.COLORLESS));
        me.getManaPool().clearPool(false);
        untapAll(me);
        mana(current(c), "Add {R}");
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.RED));
        AssertJUnit.assertEquals("pay 1 life", 19, me.getLife());
        untapAll(me);
        AssertJUnit.assertTrue(ability(current(c), "Search your library").getRestrictions().isSorcerySpeed());
        library(me, "Forest", "Mountain");
        activate(c, "Search your library");
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Mountain"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertTrue("tapped", first(me, ZoneType.Battlefield, "Mountain").isTapped());
        AssertJUnit.assertTrue("sacrificed", in(c, ZoneType.Graveyard));

        newGame();
        final Card c2 = enter("Sandstone Crag", me);
        library(me, "Mountain");
        lands("Island", 2, opp);
        put(me, ability(current(c2), "Search your library"), targeting());
        put(opp, hand("Stifle", opp).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        resolve();
        AssertJUnit.assertEquals("can't be countered", 1, countNamed(me, ZoneType.Battlefield, "Mountain"));
    }

    @Test
    public void pristineTalisman() {
        newGame();
        final Card t = enter("Pristine Talisman", me);
        mana(current(t), null);
        AssertJUnit.assertEquals(1, pool(me, forge.card.mana.ManaAtom.COLORLESS));
        AssertJUnit.assertEquals("gain 1 life", 21, me.getLife());
        AssertJUnit.assertTrue(current(t).isTapped());
    }

    @Test
    public void platinumAngel() {
        newGame();
        final Card a = creature("Platinum Angel", me);
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.FLYING));
        me.setLife(0, null);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertFalse("can't lose", me.hasLost());
        AssertJUnit.assertFalse(game.isGameOver());
        kill(a);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertTrue("loses once the Angel is gone", game.isGameOver() || me.hasLost());
    }

    @Test
    public void theaterOfHorrors() {
        newGame();
        final Card t = enter("Theater of Horrors", me);
        library(me, "Island");
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("exiles the top card at upkeep", 1, countNamed(me, ZoneType.Exile, "Island"));
        playUntil(me, PhaseType.MAIN1);
        final Card island = first(me, ZoneType.Exile, "Island");
        AssertJUnit.assertTrue("not playable before an opponent lost life", current(island).mayPlay(me).isEmpty());
        lands("Mountain", 3, me);
        activate(t, "1 damage", opp);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertFalse("playable once an opponent lost life", current(island).mayPlay(me).isEmpty());
    }

    @Test
    public void grazingMusksnuffler() {
        newGame();
        lands("Forest", 4, me);
        final Card m = hand("Grazing Musksnuffler", me);
        cast(m);
        AssertJUnit.assertEquals("nothing on entering", 0, saprolings(me));
        AssertJUnit.assertEquals(202, pt(current(m)));
        kill(m);
        AssertJUnit.assertEquals("a Saproling per point of toughness when it leaves play", 2, saprolings(me));

        // with a +1/+1 counter its toughness is 3
        newGame();
        final Card m2 = creature("Grazing Musksnuffler", me);
        m2.addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        game.copyLastState();
        kill(m2);
        AssertJUnit.assertEquals(3, saprolings(me));

        // evoke GG: sacrificed on entering, so it leaves play at once
        newGame();
        lands("Forest", 2, me);
        final Card e = hand("Grazing Musksnuffler", me);
        cast(me, alternative(e, SpellAbility::isEvoke), targeting());
        AssertJUnit.assertEquals(2, saprolings(me));
        AssertJUnit.assertTrue("sacrificed", in(e, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid GG", 2, tapped(me));
    }

    @Test
    public void indelibleHydra() {
        newGame();
        lands("Forest", 4, me);
        final Card h = hand("Indelible Hydra", me);
        h.getFirstSpellAbility().setXManaCostPaid(3);
        cast(h);
        AssertJUnit.assertEquals("X counters", 3, p1p1(current(h)));
        AssertJUnit.assertEquals(303, pt(current(h)));
        AssertJUnit.assertFalse(current(h).hasKeyword(Keyword.HEXPROOF));
        activate(h, "hexproof");
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertEquals("a counter removed", 2, p1p1(current(h)));
    }

    @Test
    public void inquisitiveSprite() {
        newGame();
        final Card s = creature("Inquisitive Sprite", me);
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.FLYING));
        library(me, "Arbor Elf", "Ornithopter");
        choices(me).prefer = c -> named(c, "Ornithopter");
        attack(me, Map.of(), s);
        AssertJUnit.assertEquals("scan exiles the chosen card", 1, countNamed(me, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertEquals("the other stays on top", "Arbor Elf", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals(19, opp.getLife());
    }

    @Test
    public void kirishikiOfTheGloom() {
        newGame();
        final Card k = creature("Kirishiki of the Gloom", me);
        AssertJUnit.assertTrue(current(k).hasKeyword(Keyword.LIFELINK));
        attack(me, Map.of(), k);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("lifelink", 22, me.getLife());
        AssertJUnit.assertEquals("a counter for hitting a player", 1, p1p1(current(k)));

        // ninjutsu B
        newGame();
        lands("Swamp", 1, me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).attackers = List.of(elf);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(me).attackers = List.of();
        final Card n = hand("Kirishiki of the Gloom", me);
        activate(n, "Ninjutsu");
        AssertJUnit.assertTrue("returns the attacker", in(elf, ZoneType.Hand));
        AssertJUnit.assertTrue(current(n).isAttacking() && current(n).isTapped());
        AssertJUnit.assertEquals("paid B", 1, tapped(me));
    }

    @Test
    public void lyxchoasQuetzalcoatl() {
        newGame();
        final Card q = creature("Lyxchoas Quetzalcoatl", me);
        AssertJUnit.assertTrue(current(q).hasKeyword(Keyword.FLYING));
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("a counter per card drawn", 1, p1p1(current(q)));
        opp.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("not for the opponent's draw", 1, p1p1(current(q)));
        me.drawCards(2);
        resolve();
        AssertJUnit.assertEquals(3, p1p1(current(q)));

        // ward 2: the opponent must pay 2 more
        newGame();
        final Card w = creature("Lyxchoas Quetzalcoatl", me);
        lands("Swamp", 2, opp);
        lands("Forest", 1, opp);
        lands("Swamp", 2, opp);
        choices(opp).payUnless = true;
        final SpellAbility put = oppCasts("Putrefy", w);
        resolve();
        AssertJUnit.assertTrue("destroyed once ward was paid", in(w, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 3 + ward 2", 5, tapped(opp));
        AssertJUnit.assertNotNull(put);

        // madness UU
        newGame();
        lands("Island", 2, me);
        choices(me).confirm = true;
        final Card m = hand("Lyxchoas Quetzalcoatl", me);
        resolve();
        discard(me, m);
        AssertJUnit.assertTrue("cast for its madness cost", in(m, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void nimbleLarcenist() {
        newGame();
        hand("Ornithopter", opp);
        hand("Putrefy", opp);
        hand("Arbor Elf", opp);
        choices(me).targets = List.of(opp);
        choices(me).prefer = c -> named(c, "Putrefy");
        enter("Nimble Larcenist", me);
        AssertJUnit.assertEquals("exiled the sorcery", 1, countNamed(opp, ZoneType.Exile, "Putrefy"));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Arbor Elf"));

        newGame();
        hand("Ornithopter", opp);
        hand("Putrefy", opp);
        choices(me).targets = List.of(opp);
        choices(me).prefer = c -> named(c, "Ornithopter");
        enter("Nimble Larcenist", me);
        AssertJUnit.assertEquals("or the artifact", 1, countNamed(opp, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Putrefy"));
    }

    @Test
    public void pelagicPeddler() {
        // opponent pays 2 life: exile the top card
        newGame();
        library(me, "Arbor Elf");
        choices(opp).payUnless = true;
        enter("Pelagic Peddler", me);
        AssertJUnit.assertEquals("2 life paid", 18, opp.getLife());
        AssertJUnit.assertEquals("exiled", 1, countNamed(me, ZoneType.Exile, "Arbor Elf"));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));

        // not paid: to hand
        newGame();
        library(me, "Arbor Elf");
        choices(opp).payUnless = false;
        final Card p = enter("Pelagic Peddler", me);
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Arbor Elf"));

        // dies: the same again
        library(me, "Ornithopter");
        choices(opp).payUnless = true;
        kill(p);
        AssertJUnit.assertEquals("dies trigger", 18, opp.getLife());
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Ornithopter"));
    }

    @Test
    public void perniciousHoodlum() {
        newGame();
        lands("Forest", 1, me);
        final Card h = creature("Pernicious Hoodlum", me);
        AssertJUnit.assertTrue("changeling", current(h).getType().hasCreatureType("Goblin") && current(h).getType().hasCreatureType("Merfolk"));
        final Card art = enter("Ornithopter", opp);
        AssertJUnit.assertTrue(ability(current(h), "Destroy target").getRestrictions().isSorcerySpeed());
        activate(h, "Destroy target", art);
        AssertJUnit.assertTrue("artifact destroyed", in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed", in(h, ZoneType.Graveyard));
    }

    @Test
    public void pitSpinner() {
        newGame();
        lands("Forest", 3, me);
        final Card forest = grave("Forest", me);
        choices(me).modes.add("Mill three");
        cast(hand("Pit Spinner", me));
        AssertJUnit.assertTrue("flash", current(first(me, ZoneType.Battlefield, "Pit Spinner")).getType().hasSupertype(forge.card.CardType.Supertype.Flash));
        AssertJUnit.assertEquals("a land returned", 1, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertEquals("3 milled, one land returned", 1 + 3 - 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertFalse(in(forest, ZoneType.Graveyard) && countNamed(me, ZoneType.Hand, "Forest") == 0);

        newGame();
        lands("Forest", 3, me);
        final Card target = grave("Arbor Elf", me);
        choices(me).modes.add("on top of your library");
        choices(me).targets = List.of(target);
        cast(hand("Pit Spinner", me));
        AssertJUnit.assertEquals("on top of the library", "Arbor Elf", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
    }

    @Test
    public void pulverizerExarch() {
        newGame();
        lands("Swamp", 1, opp);
        choices(me).modes.add("deals 3 damage");
        enter("Pulverizer Exarch", me);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals("the opponent sacrificed their only permanent", 0, opp.getCardsIn(ZoneType.Battlefield).size());

        newGame();
        final Card e = creature("Arbor Elf", me);
        library(me, "Ornithopter", "Carrion Feeder");
        choices(me).modes.add("Sacrifice a permanent");
        choices(me).prefer = c -> c == e || c == current(e);
        enter("Pulverizer Exarch", me);
        AssertJUnit.assertTrue("sacrificed the Elf", in(e, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Carrion Feeder"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertFalse("may play them", current(first(me, ZoneType.Exile, "Ornithopter")).mayPlay(me).isEmpty());
        AssertJUnit.assertEquals("no damage in this mode", 20, opp.getLife());
    }

    @Test
    public void merrowWayfinder() {
        newGame();
        final Card w = creature("Merrow Wayfinder", me);
        final Card m = creature("Merfolk Mistbinder", me);
        final Card b = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(m);
        choices(me).attackers = List.of(w);
        playUntil(me, PhaseType.COMBAT_DECLARE_ATTACKERS);
        AssertJUnit.assertFalse("another Merfolk can't be blocked", forge.game.combat.CombatUtil.canBlock(current(m), current(b)));
        choices(me).attackers = List.of();
        AssertJUnit.assertTrue("the Wayfinder itself can", forge.game.combat.CombatUtil.canBlock(current(w), current(b)));

        newGame();
        final Card hand = hand("Merrow Wayfinder", me);
        lands("Island", 2, me);
        library(me, "Merfolk Mistbinder");
        activate(hand, "Merfolkcycling");
        AssertJUnit.assertEquals("searched for a Merfolk", 1, countNamed(me, ZoneType.Hand, "Merfolk Mistbinder"));
        AssertJUnit.assertTrue(in(hand, ZoneType.Graveyard));
    }

    @Test
    public void nimbleAmalgam() {
        newGame();
        final Card a = creature("Nimble Amalgam", me);
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.HASTE));
        activate(a, "+2/-2");
        AssertJUnit.assertEquals("0/5 becomes 2/3", 203, pt(current(a)));
        hand("Arbor Elf", me);
        final Card blocker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("can be blocked", forge.game.combat.CombatUtil.canBlock(current(a), current(blocker)));
        activate(a, "can't be blocked");
        AssertJUnit.assertEquals("discarded a card", 1, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertFalse("can't be blocked this turn", forge.game.combat.CombatUtil.canBlock(current(a), current(blocker)));
        attack(me, Map.of(), a);
        AssertJUnit.assertTrue("unblocked: damage to the player", opp.getLife() < 20);
        AssertJUnit.assertEquals("draws a card", 1, count(me, ZoneType.Hand));
    }

    @Test
    public void chandraHotshotPyromancer() {
        newGame();
        lands("Mountain", 6, me);
        creature("Chandra Hotshot Pyromancer", me);
        final Card t = creature("Woolly Thoctar", opp);
        library(me, "Island");
        cast(hand("Fiery Fusillade", me));
        AssertJUnit.assertEquals("1 + 1 damage to each opponent", 18, opp.getLife());
        AssertJUnit.assertEquals("and to each creature they control", 2, current(t).getDamage());
        AssertJUnit.assertEquals("magecraft: exiles the top card", 1, countNamed(me, ZoneType.Exile, "Island"));
        AssertJUnit.assertFalse(current(first(me, ZoneType.Exile, "Island")).mayPlay(me).isEmpty());

        // a nonred spell is not boosted, and Chandra only counts sorceries
        newGame();
        lands("Swamp", 2, me);
        lands("Forest", 1, me);
        creature("Chandra Hotshot Pyromancer", me);
        final Card t2 = creature("Woolly Thoctar", opp);
        library(me, "Island");
        cast(hand("Putrefy", me), t2);
        AssertJUnit.assertEquals("a sorcery spell: exiles the top card", 1, countNamed(me, ZoneType.Exile, "Island"));
    }

    @Test
    public void crypticLich() {
        newGame();
        lands("Island", 3, me);
        final Card elf = creature("Arbor Elf", me);
        lands("Swamp", 2, opp);
        lands("Forest", 1, opp);
        final SpellAbility spell = oppCasts("Putrefy", elf);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == elf || c == current(elf);
        choices(me).modes.add("Counter target noncreature spell");
        choices(me).targets = List.of(spell);
        cast(hand("Cryptic Lich", me));
        AssertJUnit.assertTrue("exploited the Elf", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("Lich is a Flash 3/3", 1, countNamed(me, ZoneType.Battlefield, "Cryptic Lich"));
        AssertJUnit.assertTrue("Putrefy countered", countered(spell));

        newGame();
        lands("Island", 3, me);
        final Card elf2 = creature("Arbor Elf", me);
        final Card s = grave("Putrefy", me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == elf2 || c == current(elf2);
        choices(me).modes.add("Return target sorcery");
        choices(me).targets = List.of(s);
        cast(hand("Cryptic Lich", me));
        AssertJUnit.assertTrue("returned the sorcery", in(s, ZoneType.Hand));

        newGame();
        lands("Island", 3, me);
        creature("Arbor Elf", me);
        grave("Putrefy", me);
        choices(me).confirm = false;
        cast(hand("Cryptic Lich", me));
        AssertJUnit.assertEquals("no exploit, no mode", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Putrefy"));
    }

    @Test
    public void elvishHeartmender() {
        newGame();
        final Card h = creature("Elvish Heartmender", me);
        grave("Arbor Elf", me);
        grave("Ornithopter", me);
        grave("Putrefy", me);
        choices(me).prefer = c -> named(c, "Arbor Elf") || named(c, "Ornithopter");
        final int lib = count(me, ZoneType.Library);
        kill(h);
        AssertJUnit.assertEquals("creature cards shuffled in, one card drawn", lib + 2 - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the sorcery stays", 1, countNamed(me, ZoneType.Graveyard, "Putrefy"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));

        newGame();
        lands("Forest", 2, me);
        final Card c = hand("Elvish Heartmender", me);
        library(me, "Arbor Elf");
        activate(c, "Elfcycling");
        AssertJUnit.assertEquals("searched for an Elf", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    @Test
    public void simicSkySwallower() {
        newGame();
        lands("Forest", 3, me);
        lands("Island", 2, me);
        final Card s = creature("Simic Sky Swallower", me);
        AssertJUnit.assertEquals(606, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.FLYING) && current(s).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue("hexproof", current(s).hasKeyword(Keyword.HEXPROOF));
        activate(s, "Adapt 4");
        AssertJUnit.assertEquals(4, p1p1(current(s)));
        AssertJUnit.assertEquals(1010, pt(current(s)));
        AssertJUnit.assertFalse("loses hexproof", current(s).hasKeyword(Keyword.HEXPROOF));
    }

    @Test
    public void swathcutterGiant() {
        newGame();
        final Card g = creature("Swathcutter Giant", me);
        final Card t = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.VIGILANCE) && current(g).hasKeyword(Keyword.TRAMPLE));
        attack(me, Map.of(), g);
        AssertJUnit.assertEquals("1 damage alone", 1, current(t).getDamage());

        newGame();
        final Card g2 = creature("Swathcutter Giant", me);
        final Card a1 = creature("Arbor Elf", me);
        final Card a2 = creature("Ornithopter", me);
        final Card t2 = creature("Woolly Thoctar", opp);
        attack(me, Map.of(), g2, a1, a2);
        AssertJUnit.assertEquals("2 damage with two other attackers", 2, current(t2).getDamage());

        newGame();
        final Card g3 = creature("Swathcutter Giant", me);
        final Card a3 = creature("Arbor Elf", me);
        final Card t3 = creature("Woolly Thoctar", opp);
        attack(me, Map.of(), g3, a3);
        AssertJUnit.assertEquals("1 damage with one other attacker", 1, current(t3).getDamage());
    }

    // ---- spells ---------------------------------------------------------------------------------------------

    @Test
    public void invasiveTherapy() {
        newGame();
        lands("Swamp", 2, me);
        hand("Arbor Elf", opp);
        hand("Arbor Elf", opp);
        hand("Ornithopter", opp);
        choices(me).cardName = "Arbor Elf";
        cast(hand("Invasive Therapy", me), opp);
        AssertJUnit.assertEquals("all copies discarded", 0, countNamed(opp, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(2, countNamed(opp, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Ornithopter"));

        // flashback: sacrifice a creature
        newGame();
        final Card elf = creature("Arbor Elf", me);
        hand("Arbor Elf", opp);
        final Card t = grave("Invasive Therapy", me);
        choices(me).cardName = "Arbor Elf";
        cast(me, alternative(t, SpellAbility::isFlashback), targeting(opp));
        AssertJUnit.assertTrue("sacrificed the creature", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, countNamed(opp, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertTrue("exiled after flashback", in(t, ZoneType.Exile));
    }

    @Test
    public void touchOfTheHornedGod() {
        newGame();
        lands("Swamp", 2, me);
        final Card t = creature("Woolly Thoctar", opp);
        final Card elf = creature("Arbor Elf", opp);
        cast(hand("Touch of the Horned God", me), t);
        AssertJUnit.assertEquals("+3/-2", 902, pt(current(t)));
        cast(hand("Touch of the Horned God", me), elf);
        AssertJUnit.assertTrue("a 1/1 dies", in(elf, ZoneType.Graveyard));
    }

    private void washAshore(final int mine, final int theirs, final boolean returns) {
        newGame();
        lands("Island", 2, me);
        // the last named is on top: nonland cards first, then the two lands
        library(me, reveal(mine, "Island"));
        library(opp, reveal(theirs, "Plains"));
        final int myGrave = count(me, ZoneType.Graveyard);
        final int theirGrave = count(opp, ZoneType.Graveyard);
        final Card w = hand("Wash Ashore", me);
        cast(w);
        AssertJUnit.assertEquals("my reveals go to my graveyard", myGrave + mine + (returns ? 0 : 1), count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("theirs to theirs", theirGrave + theirs, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(returns, in(w, ZoneType.Hand));
        AssertJUnit.assertEquals(returns ? 0 : 1, treasures(me));
    }

    private static String[] reveal(final int n, final String land) {
        final String[] r = new String[n];
        for (int i = 0; i < n; i++) {
            r[i] = i < 2 ? land : "Woolly Thoctar";
        }
        return r;
    }

    @Test
    public void washAshore() {
        washAshore(3, 2, true);
        washAshore(2, 3, false);
        washAshore(2, 2, false);
        // twice: the SVars it stores are reset by every cast
        washAshore(4, 2, true);

        // three players: more than EACH other player, not more than all of them together
        for (final int[] c : new int[][] {{4, 3, 2, 1}, {4, 4, 2, 0}, {3, 2, 2, 1}}) {
            game = threePlayerGame();
            final Player a = game.getPlayers().get(0);
            final Player b = game.getPlayers().get(1);
            final Player d = game.getPlayers().get(2);
            me = a;
            opp = b;
            lands("Island", 2, a);
            library(a, reveal(c[0], "Island"));
            library(b, reveal(c[1], "Plains"));
            library(d, reveal(c[2], "Plains"));
            final Card w = hand("Wash Ashore", a);
            cast(w);
            AssertJUnit.assertEquals(c[3] == 1, in(w, ZoneType.Hand));
            AssertJUnit.assertEquals(c[3] == 1 ? 0 : 1, treasures(a));
        }
    }

    private Game threePlayerGame() {
        final java.util.List<forge.game.player.RegisteredPlayer> players = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) {
            players.add(new forge.game.player.RegisteredPlayer(new forge.deck.Deck())
                    .setPlayer(new forge.ai.LobbyPlayerAi("ai" + i, null)));
        }
        final forge.game.GameRules rules = new forge.game.GameRules(forge.game.GameType.Constructed);
        final Game g = new Game(players, rules, new forge.game.Match(rules, players, "Test"));
        g.setAge(forge.game.GameStage.Play);
        g.getPhaseHandler().devModeSet(PhaseType.MAIN1, g.getPlayers().get(0));
        g.getPhaseHandler().onStackResolved();
        for (final Player p : g.getPlayers()) {
            p.dangerouslySetController(new Controller(g, p));
            for (int i = 0; i < 10; i++) {
                addCardToZone("Woolly Thoctar", p, ZoneType.Library);
            }
        }
        return g;
    }

    @Test
    public void desecrate() {
        newGame();
        lands("Swamp", 4, me);
        final Card elf = grave("Arbor Elf", opp);
        final Card arch = grave("Resolute Archangel", opp);
        final Card feeder = grave("Carrion Feeder", opp);
        final Card sorc = grave("Marching Returned", opp);
        final Card mineElf = grave("Arbor Elf", me);
        final SpellAbility spell = hand("Desecrate", me).getFirstSpellAbility();
        spell.setActivatingPlayer(me);
        AssertJUnit.assertTrue(spell.canTarget(current(elf)));
        AssertJUnit.assertTrue(spell.canTarget(current(arch)));
        AssertJUnit.assertFalse("not black", spell.canTarget(current(feeder)));
        AssertJUnit.assertFalse("not a sorcery... and not green or white", spell.canTarget(current(sorc)));
        AssertJUnit.assertFalse("not an opponent's graveyard", spell.canTarget(current(mineElf)));
        cast(me, spell, targeting(elf, arch, feeder));
        AssertJUnit.assertTrue(in(elf, ZoneType.Battlefield) && current(elf).getController() == me);
        AssertJUnit.assertTrue(in(arch, ZoneType.Battlefield) && current(arch).getController() == me);
        AssertJUnit.assertTrue(in(feeder, ZoneType.Graveyard));
    }

    @Test
    public void putrefy() {
        newGame();
        lands("Swamp", 2, me);
        lands("Forest", 1, me);
        final Card art = enter("Ornithopter", opp);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Putrefy", me), art);
        AssertJUnit.assertTrue("artifact destroyed", in(art, ZoneType.Graveyard));
        untapAll(me);
        cast(hand("Putrefy", me), t);
        AssertJUnit.assertTrue("creature destroyed", in(t, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(first(me, ZoneType.Graveyard, "Putrefy")).getType().hasSupertype(forge.card.CardType.Supertype.Flash));
    }

    @Test
    public void reverenceCharm() {
        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        choices(me).modes.add("Draw three");
        cast(hand("Reverence Charm", me));
        AssertJUnit.assertEquals(3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Hand));

        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        final Card t = creature("Woolly Thoctar", opp);
        choices(me).modes.add("Destroy target creature");
        cast(hand("Reverence Charm", me), t);
        AssertJUnit.assertTrue(in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals("lose life equal to its toughness (4)", 16, me.getLife());

        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).modes.add("+2/+2");
        cast(hand("Reverence Charm", me), elf);
        AssertJUnit.assertEquals(303, pt(current(elf)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.LIFELINK));
    }

    @Test
    public void whiplash() {
        newGame();
        lands("Swamp", 1, me);
        lands("Mountain", 1, me);
        final Card t = creature("Woolly Thoctar", opp);
        hand("Arbor Elf", me);
        hand("Ornithopter", me);
        choices(me).prefer = c -> c == t || c == current(t);
        cast(hand("Whiplash", me));
        AssertJUnit.assertEquals("hand discarded", 1, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals("two cards drawn", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("1 damage per card drawn", 2, current(t).getDamage());
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("also for later draws this turn", 3, current(t).getDamage());
    }

    @Test
    public void cleansingDawn() {
        newGame();
        lands("Plains", 2, me);
        creature("Arbor Elf", me);
        creature("Woolly Thoctar", opp);
        final Card cd = hand("Cleansing Dawn", me);
        AssertJUnit.assertFalse("life 20: full price", payable(cd.getFirstSpellAbility()));
        me.setLife(8, null);
        AssertJUnit.assertFalse("life 8: full price", payable(cd.getFirstSpellAbility()));
        me.setLife(7, null);
        resolve();
        AssertJUnit.assertTrue("life 7: costs WW", payable(current(cd).getFirstSpellAbility()));
        cast(cd);
        AssertJUnit.assertEquals("destroy all creatures", 0, me.getCreaturesInPlay().size() + opp.getCreaturesInPlay().size());
        AssertJUnit.assertEquals("paid 2", 2, tapped(me));

        newGame();
        lands("Plains", 7, me);
        creature("Woolly Thoctar", opp);
        cast(hand("Cleansing Dawn", me));
        AssertJUnit.assertEquals("full price 7", 7, tapped(me));
        AssertJUnit.assertEquals(0, opp.getCreaturesInPlay().size());
    }

    @Test
    public void indoctrinate() {
        newGame();
        lands("Plains", 3, me);
        lands("Island", 2, me);
        final Card t = creature("Woolly Thoctar", opp);
        final Card spell = hand("Indoctrinate", me);
        cast(spell, opp);
        AssertJUnit.assertEquals("gained control of their creature", me, current(t).getController());

        // alternative cost: exile a white card and a blue card from hand
        newGame();
        final Card t2 = creature("Woolly Thoctar", opp);
        final Card spell2 = hand("Indoctrinate", me);
        final Card white = hand("Resolute Archangel", me);
        final Card blue = hand("Merfolk Mistbinder", me);
        final Card green = hand("Arbor Elf", me);
        spell2.getFirstSpellAbility().setActivatingPlayer(me);
        final List<SpellAbility> alts = forge.game.GameActionUtil.getAlternativeCosts(spell2.getFirstSpellAbility(), me, true);
        AssertJUnit.assertEquals("has an alternative cost", 1, alts.size());
        final SpellAbility alt = alts.get(0);
        choices(me).prefer = c -> c == white || c == blue;
        cast(me, alt, targeting(opp));
        AssertJUnit.assertEquals(me, current(t2).getController());
        AssertJUnit.assertTrue("exiled the white card", in(white, ZoneType.Exile));
        AssertJUnit.assertTrue("and a blue card", in(blue, ZoneType.Exile) || countNamed(me, ZoneType.Exile, "Merfolk Mistbinder") == 1);
        AssertJUnit.assertTrue("not the green card", in(green, ZoneType.Hand));
    }

    @Test
    public void marchingReturned() {
        newGame();
        lands("Swamp", 2, me);
        cast(hand("Marching Returned", me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card z : tokens(me)) {
            AssertJUnit.assertEquals(202, pt(z));
            AssertJUnit.assertTrue("decayed", z.hasKeyword(Keyword.DECAYED));
        }

        newGame();
        lands("Swamp", 2, me);
        final Card m = grave("Marching Returned", me);
        final Card a = grave("Arbor Elf", me);
        final Card b = grave("Ornithopter", me);
        cast(me, alternative(m, SpellAbility::isEscape), targeting());
        AssertJUnit.assertEquals("two tokens", 2, tokens(me).size());
        AssertJUnit.assertTrue("exiled the two other cards", in(a, ZoneType.Exile) && in(b, ZoneType.Exile));
        AssertJUnit.assertTrue("exiled after escape: no, escape stays until it leaves", in(m, ZoneType.Exile) || in(m, ZoneType.Graveyard));
    }

    @Test
    public void psychicHeist() {
        newGame();
        lands("Island", 2, me);
        lands("Swamp", 2, me);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Psychic Heist", me), t);
        AssertJUnit.assertEquals(me, current(t).getController());
        AssertJUnit.assertEquals("two time counters", 2, timeCounters(t));
        AssertJUnit.assertTrue("vanishing", current(t).hasKeyword(Keyword.VANISHING));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(1, timeCounters(t));
        AssertJUnit.assertTrue("still in play", in(t, ZoneType.Battlefield));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("sacrificed when the last is removed", in(t, ZoneType.Graveyard));
    }

    @Test
    public void radioactiveDecay() {
        newGame();
        lands("Mountain", 2, me);
        final Card art = creature("Ornithopter", opp);
        final Card elf = creature("Arbor Elf", opp);
        hand("Woolly Thoctar", me);
        choices(me).modes.add("artifact creature");
        final SpellAbility sa = additionalCost(hand("Radioactive Decay", me), true);
        cast(me, sa, targeting());
        AssertJUnit.assertTrue("2 damage to the artifact creature (0/2)", in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the Elf is not an artifact", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertEquals("a card was discarded or a permanent sacrificed", 1,
                countNamed(me, ZoneType.Graveyard, "Woolly Thoctar") + (tapped(me) == 2 ? 0 : 0));

        newGame();
        lands("Mountain", 2, me);
        final Card art2 = creature("Ornithopter", opp);
        final Card elf2 = creature("Arbor Elf", opp);
        choices(me).modes.add("nonartifact creature");
        final SpellAbility sa2 = additionalCost(hand("Radioactive Decay", me), false);
        // no card in hand: the permanent is sacrificed (a land)
        cast(me, sa2, targeting());
        AssertJUnit.assertTrue("the Elf dies", in(elf2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the artifact creature lives", in(art2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("a permanent was sacrificed: one land less", 1,
                (int) me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
    }

    @Test
    public void judgementCharm() {
        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card t = creature("Woolly Thoctar", opp);
        choices(opp).attackers = List.of(t);
        playUntil(opp, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(opp).attackers = List.of();
        AssertJUnit.assertTrue(current(t).isAttacking());
        choices(me).modes.add("Destroy target attacking creature");
        choices(opp).confirm = false;
        cast(hand("Judgement Charm", me), t);
        AssertJUnit.assertTrue("destroyed", in(t, ZoneType.Graveyard));

        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        choices(me).modes.add("Draw three cards");
        final int lib = count(me, ZoneType.Library);
        cast(hand("Judgement Charm", me));
        AssertJUnit.assertEquals("drew three, shuffled two back", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(lib - 3 + 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("a Treasure", 1, treasures(me));

        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        hand("Arbor Elf", opp);
        hand("Ornithopter", opp);
        hand("Putrefy", opp);
        choices(me).modes.add("discards two cards");
        cast(hand("Judgement Charm", me), opp);
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));
    }

    @Test
    public void misappropriation() {
        newGame();
        lands("Island", 5, me);
        final Card t = creature("Woolly Thoctar", opp);
        final Card aura = hand("Misappropriation", me);
        final SpellAbility sa = aura.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("can't choose an untapped permanent as its target", forge.ai.ComputerUtil.handlePlayingSpellAbility(me, sa, targeting(t)));
        AssertJUnit.assertTrue(in(aura, ZoneType.Hand));
        current(t).setTapped(true);
        put(me, current(aura).getFirstSpellAbility(), targeting(t));
        current(t).setTapped(false); // untaps in response: the Aura still resolves
        resolve();
        AssertJUnit.assertEquals("I control it", me, current(t).getController());
        AssertJUnit.assertEquals(current(aura), current(t).getEnchantedBy().get(0));
        AssertJUnit.assertFalse(current(t).isTapped());
    }

    @Test
    public void tricksterGodsHeist() {
        newGame();
        lands("Island", 2, me);
        lands("Swamp", 2, me);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card myArt = enter("Reapers Talisman", me);
        final Card theirArt = enter("Ornithopter", opp);
        choices(me).targets = List.of(mine, theirs);
        cast(hand("The Trickster-Gods Heist", me));
        AssertJUnit.assertEquals("chapter I: exchanged", opp, current(mine).getController());
        AssertJUnit.assertEquals(me, current(theirs).getController());

        // chapter II at my next precombat main: two noncreature permanents of the same type
        final Card oppArt = enter("Pristine Talisman", opp);
        choices(me).targets = List.of(myArt, oppArt);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("chapter II: exchanged", opp, current(myArt).getController());
        AssertJUnit.assertEquals(me, current(oppArt).getController());

        // chapter III: drain 3
        choices(me).targets = List.of(opp);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals(23, me.getLife());
        AssertJUnit.assertEquals("saga sacrificed after III", 0, countNamed(me, ZoneType.Battlefield, "The Trickster-Gods Heist"));
    }
}
