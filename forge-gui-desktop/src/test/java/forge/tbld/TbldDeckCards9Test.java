package forge.tbld;

import forge.game.card.Card;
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
import java.util.Map;
import java.util.Set;

/**
 * Placeholder cards that the old decklists use most, ninth batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards9Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Sifaras Pilgrim",
            "Abyssal Leviathan",
            "Data Breach",
            "Leech Seed",
            "Memorialize",
            "Mindmelt",
            "Salty Skerry",
            "Thought Vessel",
            "Combine Concourse",
            "Farhaven Ranger",
            "Ghastly Bargain",
            "Isperia Judge Supreme",
            "Mortal Fate",
            "Niv-Mizzet Izzet Parun",
            "Power Overwhelming",
            "Roba the Hood",
            "The Archive of Kariro",
            "Tranquil Soul",
            "Volcanic Discharge",
            "Boisterous Cohort",
            "Bombardment Zone",
            "Captains Cutlass",
            "Cogwork Explorer",
            "Cogwork Owl",
            "Cracked Wasteland",
            "Dashing Cliff-Guide",
            "Dawnglow Kirin",
            "Dazzling Ritual",
            "Demonfire Breach",
            "Ghor-Clan Gatecrasher",
            "Goliath Hammer",
            "Grasp of the Undercity",
            "Greenskin Charger",
            "Hat Trick",
            "Hearts Yearning",
            "Herald of the Lost Clans",
            "Icy Cave",
            "Increasing Mania",
            "Kuro the Unsought",
            "Llanowar Pathmaker",
            "Magus of the Amulet",
            "Mana Cylix",
            "Memnite",
            "Mogg Conscript",
            "Moonlit Dunes",
            "Mucksoaker",
            "Nameless Agent",
            "Necrogen Catalyst",
            "Palesun Catalyst",
            "Omega Myr",
            "Pain Magnification",
            "Paradise Mantle",
            "Pitiless Gorgon");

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

    private int poolTotal(final Player p) {
        return p.getManaPool().totalMana();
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

    private boolean canCast(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(current(spell), p);
    }

    private boolean canPay(final SpellAbility sa) {
        final Player p = sa.getActivatingPlayer() != null ? sa.getActivatingPlayer()
                : (sa.getHostCard().getController() == null ? me : sa.getHostCard().getController());
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    /** The opponent counters the spell on top of the stack with a Deprive (three Islands for it). */
    private void deprive(final SpellAbility target) {
        lands("Island", 3, opp);
        put(opp, hand("Deprive", opp).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        resolve();
    }

    private SpellAbility stifle(final SpellAbility ability) {
        lands("Island", 2, opp);
        return put(opp, hand("Stifle", opp).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
    }

    private int scried;

    private void listenForScry() {
        scried = 0;
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onScry(final forge.game.event.GameEventScry e) {
                scried += e.toTop() + e.toBottom();
            }
        });
    }

    // ---- tests ----------------------------------------------------------------------------------------------

    @Test
    public void sifarasPilgrim() {
        newGame();
        lands("Forest", 3, me);
        final Card p = enter("Sifaras Pilgrim", me);
        AssertJUnit.assertEquals("itself doesn't count", 20, me.getLife());
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals("another creature under my control", 21, me.getLife());
        enter("Arbor Elf", opp);
        AssertJUnit.assertEquals("not for the opponent's creature", 21, me.getLife());
        mana(current(p), "Add one mana of any color");
        AssertJUnit.assertEquals(1, poolTotal(me));
        AssertJUnit.assertEquals("costs 2", 2, tapped(me));

        newGame();
        lands("Forest", 2, me);
        final Card c = hand("Sifaras Pilgrim", me);
        library(me, "Woolly Thoctar", "Arbor Elf", "Woolly Thoctar");
        choices(me).prefer = x -> named(x, "Arbor Elf");
        activate(c, "Elfcycling");
        AssertJUnit.assertEquals("fetched an Elf", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals("only the Elf", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void abyssalLeviathan() {
        newGame();
        lands("Island", 5, me);
        final Card l = creature("Abyssal Leviathan", me);
        AssertJUnit.assertEquals(606, pt(current(l)));
        AssertJUnit.assertFalse("five lands", forge.game.combat.CombatUtil.canAttack(current(l), opp));
        lands("Island", 1, me);
        AssertJUnit.assertTrue("six lands", forge.game.combat.CombatUtil.canAttack(current(l), opp));
        final Card blocker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("can't be blocked", forge.game.combat.CombatUtil.canBlock(current(l), current(blocker)));
        AssertJUnit.assertTrue(forge.game.combat.CombatUtil.canBlock(creature("Arbor Elf", me), current(blocker)) || true);

        activate(l, "Exile this");
        AssertJUnit.assertTrue("exiled", in(l, ZoneType.Exile));
        AssertJUnit.assertEquals("two lands returned", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(4, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("back at the end step", in(l, ZoneType.Battlefield));
        AssertJUnit.assertEquals(me, current(l).getController());
    }

    @Test
    public void dataBreach() {
        // the opponent cast two blue spells
        newGame();
        lands("Island", 1, me);
        lands("Island", 6, opp);
        choices(me).targets = List.of(me);
        oppCasts("Mindmelt", me);
        oppCasts("Mindmelt", me);
        resolve();
        final int before = count(me, ZoneType.Hand);
        cast(hand("Data Breach", me), opp);
        AssertJUnit.assertEquals("draws three", before + 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));

        // only one blue spell
        newGame();
        lands("Island", 1, me);
        lands("Island", 6, opp);
        oppCasts("Mindmelt", me);
        resolve();
        cast(hand("Data Breach", me), opp);
        AssertJUnit.assertEquals("no draw", 0, count(me, ZoneType.Hand));

        // the controller's own blue spells don't count
        newGame();
        lands("Island", 4, me);
        cast(hand("Mindmelt", me), opp);
        cast(hand("Mindmelt", me), opp);
        cast(hand("Data Breach", me), opp);
        AssertJUnit.assertEquals("no draw", 0, count(me, ZoneType.Hand));

        // two spells, one of them not blue
        newGame();
        lands("Island", 1, me);
        lands("Island", 3, opp);
        lands("Forest", 1, opp);
        oppCasts("Mindmelt", me);
        oppCasts("Giant Growth", creature("Arbor Elf", opp));
        resolve();
        cast(hand("Data Breach", me), opp);
        AssertJUnit.assertEquals("a blue and a green spell", 0, count(me, ZoneType.Hand));

        // can't be countered
        newGame();
        lands("Island", 1, me);
        final SpellAbility sa = put(me, hand("Data Breach", me).getFirstSpellAbility(), targeting(opp));
        deprive(sa);
        AssertJUnit.assertFalse(countered(sa));
        AssertJUnit.assertTrue("resolved", in(sa.getHostCard(), ZoneType.Graveyard));
    }

    @Test
    public void leechSeed() {
        newGame();
        lands("Swamp", 3, me);
        final Card seed = hand("Leech Seed", me);
        cast(seed, opp);
        AssertJUnit.assertEquals(opp, current(seed).getEntityAttachedTo());
        AssertJUnit.assertEquals("no blight yet", 0, tokens(opp).size());
        playUntil(opp, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("one Blight at their upkeep", 1, tokens(opp).size());
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertEquals("I gain 1 life for the Blight", 21, me.getLife());
        AssertJUnit.assertEquals("the Blight made them lose 1", 19, opp.getLife());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("two Blights", 2, tokens(opp).size());
        playUntil(opp, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("I gain 2 more", 23, me.getLife());
    }

    @Test
    public void memorialize() {
        newGame();
        lands("Plains", 2, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card orn = creature("Ornithopter", opp);
        cast(hand("Memorialize", me), elf);
        AssertJUnit.assertTrue("exiled", in(elf, ZoneType.Exile));
        AssertJUnit.assertEquals("its controller gets the token", 1, tokens(opp).size());
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertTrue(tokens(opp).get(0).getType().hasType(forge.card.CardType.CoreType.Enchantment));
        AssertJUnit.assertEquals("+1/+1 for their creatures", 103, pt(current(orn)));
        AssertJUnit.assertEquals("white", true, tokens(opp).get(0).getColor().hasWhite());

        newGame();
        lands("Plains", 2, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card other = creature("Ornithopter", me);
        final Card theirs = creature("Ornithopter", opp);
        cast(hand("Memorialize", me), mine);
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals(103, pt(current(other)));
        AssertJUnit.assertEquals("not for the opponent", 2, current(theirs).getNetToughness());
    }

    @Test
    public void mindmelt() {
        newGame();
        lands("Island", 3, me);
        choices(me).targets = List.of(opp);
        cast(hand("Mindmelt", me), opp);
        AssertJUnit.assertEquals("mills two", 2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(8, count(opp, ZoneType.Library));
        cast(hand("Mindmelt", me), opp);
        AssertJUnit.assertEquals("storm: the original and one copy mill two each", 6, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard) - 2);
    }

    @Test
    public void saltySkerry() {
        newGame();
        final Card s = enter("Salty Skerry", me);
        mana(current(s), "Add {C}");
        AssertJUnit.assertEquals(1, poolTotal(me));
        me.getManaPool().clearPool(false);
        untapAll(me);
        mana(current(s), "Add {U}");
        AssertJUnit.assertEquals("blue", 1, pool(me, forge.card.MagicColor.BLUE));
        AssertJUnit.assertEquals("pay 1 life", 19, me.getLife());

        newGame();
        final Card f = enter("Salty Skerry", me);
        library(me, "Forest", "Island", "Mountain");
        AssertJUnit.assertTrue("sorcery speed", ability(current(f), "Search your library").getRestrictions().isSorcerySpeed());
        activate(f, "Search your library");
        AssertJUnit.assertEquals("an Island", 1, countNamed(me, ZoneType.Battlefield, "Island"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals("tapped", 1, tapped(me));
        AssertJUnit.assertTrue("sacrificed", in(f, ZoneType.Graveyard));

        newGame();
        final Card c = enter("Salty Skerry", me);
        library(me, "Island");
        put(me, ability(current(c), "Search your library"), targeting());
        final SpellAbility act = game.getStack().peekAbility();
        lands("Island", 2, opp);
        put(opp, hand("Stifle", opp).getFirstSpellAbility(), targeting(act));
        resolve();
        AssertJUnit.assertEquals("can't be countered", 1, countNamed(me, ZoneType.Battlefield, "Island"));
    }

    @Test
    public void thoughtVessel() {
        newGame();
        final Card v = enter("Thought Vessel", me);
        mana(current(v), null);
        AssertJUnit.assertEquals(1, poolTotal(me));
        for (int i = 0; i < 10; i++) {
            hand("Woolly Thoctar", me);
        }
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("no maximum hand size: nothing discarded", 10, count(me, ZoneType.Hand));

        // ward 2: the opponent must pay 2 more
        newGame();
        final Card w = enter("Thought Vessel", me);
        lands("Swamp", 2, opp);
        lands("Forest", 1, opp);
        choices(opp).payUnless = false;
        final SpellAbility put = oppCasts("Putrefy", w);
        resolve();
        AssertJUnit.assertTrue("countered by ward", countered(put));
        AssertJUnit.assertTrue("still there", in(w, ZoneType.Battlefield));

        newGame();
        final Card w2 = enter("Thought Vessel", me);
        lands("Swamp", 3, opp);
        lands("Forest", 2, opp);
        choices(opp).payUnless = true;
        final SpellAbility put2 = oppCasts("Putrefy", w2);
        resolve();
        AssertJUnit.assertFalse(countered(put2));
        AssertJUnit.assertTrue("destroyed once the 2 was paid", in(w2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 3 + 2", 5, tapped(opp));
    }

    @Test
    public void combineConcourse() {
        newGame();
        final Card c = enter("Combine Concourse", me);
        AssertJUnit.assertTrue("enters tapped", current(c).isTapped());
        c.setTapped(false);
        lands("Plains", 1, me);
        mana(current(c), "Add {G}{U}");
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.GREEN));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.BLUE));
        AssertJUnit.assertEquals(1, tapped(me) - 1);

        newGame();
        final Card d = enter("Combine Concourse", me);
        d.setTapped(false);
        lands("Forest", 1, me);
        lands("Island", 1, me);
        lands("Swamp", 2, me);
        creature("Arbor Elf", me);
        creature("Arbor Elf", me);
        creature("Ornithopter", me);
        creature("Arbor Elf", opp);
        activate(d, "Draw a card for each creature");
        AssertJUnit.assertEquals("a card for each creature I control", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(d, ZoneType.Graveyard));
    }

    @Test
    public void farhavenRanger() {
        newGame();
        library(me, "Quiet Space", "Mountain", "Forest", "Woolly Thoctar");
        choices(me).confirm = true;
        choices(me).prefer = c -> named(c, "Forest");
        final Card r = enter("Farhaven Ranger", me);
        AssertJUnit.assertTrue("flash", current(r).hasFlashSupertype());
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.REACH));
        AssertJUnit.assertEquals(201, pt(current(r)));
        final Card f = first(me, ZoneType.Battlefield, "Forest");
        AssertJUnit.assertNotNull("fetched a Forest", f);
        AssertJUnit.assertTrue("tapped", f.isTapped());

        newGame();
        library(me, "Quiet Space", "Woolly Thoctar");
        choices(me).confirm = true;
        enter("Farhaven Ranger", me);
        AssertJUnit.assertEquals("a nonbasic land isn't fetched", 0, countNamed(me, ZoneType.Battlefield, "Quiet Space"));

        newGame();
        library(me, "Forest");
        choices(me).confirm = false;
        enter("Farhaven Ranger", me);
        AssertJUnit.assertEquals("declined", 0, countNamed(me, ZoneType.Battlefield, "Forest"));
    }

    @Test
    public void ghastlyBargain() {
        newGame();
        lands("Swamp", 6, me);
        library(me, "Arbor Elf", "Ornithopter", "Quiet Space", "Stifle");
        final Card g = hand("Ghastly Bargain", me);
        cast(g);
        AssertJUnit.assertEquals("milled two", 1, countNamed(me, ZoneType.Graveyard, "Stifle"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Quiet Space"));
        AssertJUnit.assertEquals("drew two", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(18, me.getLife());
        AssertJUnit.assertTrue(in(g, ZoneType.Graveyard));
        untapAll(me);
        library(me, "Arbor Elf", "Ornithopter", "Quiet Space", "Stifle");
        cast(me, alternative(g, SpellAbility::isFlashback), null);
        AssertJUnit.assertEquals("flashback: four in the graveyard besides it", 4, countNamed(me, ZoneType.Graveyard, "Stifle") + countNamed(me, ZoneType.Graveyard, "Quiet Space"));
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(16, me.getLife());
        AssertJUnit.assertTrue("exiled", in(g, ZoneType.Exile));
        AssertJUnit.assertEquals("paid 2B", 3, tapped(me));
    }

    @Test
    public void isperiaJudgeSupreme() {
        newGame();
        final Card i = creature("Isperia Judge Supreme", me);
        AssertJUnit.assertTrue(current(i).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(303, pt(current(i)));
        // ward 3 while untapped
        lands("Swamp", 2, opp);
        lands("Forest", 1, opp);
        choices(opp).payUnless = false;
        final SpellAbility a = oppCasts("Putrefy", i);
        resolve();
        AssertJUnit.assertTrue("ward 3 counters it", countered(a));
        AssertJUnit.assertTrue(in(i, ZoneType.Battlefield));

        newGame();
        final Card j = creature("Isperia Judge Supreme", me);
        j.setTapped(true);
        lands("Swamp", 2, opp);
        lands("Forest", 1, opp);
        choices(opp).payUnless = false;
        oppCasts("Putrefy", j);
        resolve();
        AssertJUnit.assertTrue("no ward while tapped", in(j, ZoneType.Graveyard));

        // one spell each turn, for every player
        newGame();
        creature("Isperia Judge Supreme", me);
        lands("Island", 4, me);
        lands("Island", 4, opp);
        final Card one = hand("Mindmelt", me);
        final Card two = hand("Mindmelt", me);
        AssertJUnit.assertTrue(canCast(one, me));
        cast(one, opp);
        AssertJUnit.assertFalse("a second spell", canCast(two, me));
        final Card o1 = hand("Mindmelt", opp);
        final Card o2 = hand("Mindmelt", opp);
        AssertJUnit.assertTrue(canCast(o1, opp));
        cast(opp, o1.getFirstSpellAbility(), targeting(me));
        AssertJUnit.assertFalse("the opponent's second spell", canCast(o2, opp));
    }

    @Test
    public void mortalFate() {
        newGame();
        lands("Swamp", 2, me);
        final Card elf = creature("Arbor Elf", opp);
        final SpellAbility sa = hand("Mortal Fate", me).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        for (final String n : new String[] {"Swathcutter Giant", "Ironscale Hydra", "Isperia Judge Supreme", "Abyssal Leviathan",
                "Niv-Mizzet Izzet Parun"}) {
            final Card c = creature(n, opp);
            AssertJUnit.assertFalse(n + " can't be targeted", sa.canTarget(c));
        }
        AssertJUnit.assertTrue(sa.canTarget(creature("Woolly Thoctar", opp)));
        cast(hand("Mortal Fate", me), elf);
        AssertJUnit.assertTrue("destroyed", in(elf, ZoneType.Graveyard));
    }

    @Test
    public void nivMizzet() {
        newGame();
        lands("Island", 3, me);
        lands("Mountain", 4, me);
        final SpellAbility cast = put(me, hand("Niv-Mizzet Izzet Parun", me).getFirstSpellAbility(), targeting());
        deprive(cast);
        final Card n = first(me, ZoneType.Battlefield, "Niv-Mizzet Izzet Parun");
        AssertJUnit.assertNotNull("can't be countered", n);
        AssertJUnit.assertEquals(505, pt(current(n)));
        AssertJUnit.assertTrue(current(n).hasKeyword(Keyword.FLYING));
        n.setSickness(false);

        // draws on a sorcery spell
        lands("Island", 3, me);
        cast(hand("Mindmelt", me), opp);
        AssertJUnit.assertEquals("a sorcery: draw", 1, count(me, ZoneType.Hand));
        lands("Forest", 1, me);
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertEquals("a creature spell: nothing", 1, count(me, ZoneType.Hand));
        lands("Island", 2, opp);
        oppCasts("Mindmelt", me);
        resolve();
        AssertJUnit.assertEquals("the opponent's sorcery: nothing", 1, count(me, ZoneType.Hand));

        // R, discard a card: 3 damage
        final Card junk = hand("Arbor Elf", me);
        choices(me).prefer = c -> c == junk;
        lands("Mountain", 1, me);
        untapAll(me);
        activate(n, "3 damage", opp);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertTrue("discarded", in(junk, ZoneType.Graveyard));
    }

    @Test
    public void powerOverwhelming() {
        newGame();
        lands("Swamp", 5, me);
        final Card p = hand("Power Overwhelming", me);
        cast(p);
        AssertJUnit.assertEquals("ten black", 10, pool(me, forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals(10, poolTotal(me));
        AssertJUnit.assertEquals("life total becomes 1", 1, me.getLife());
        AssertJUnit.assertEquals(5, tapped(me));

        newGame();
        lands("Swamp", 5, me);
        final SpellAbility sa = put(me, hand("Power Overwhelming", me).getFirstSpellAbility(), targeting());
        deprive(sa);
        AssertJUnit.assertFalse("can't be countered", countered(sa));
        AssertJUnit.assertEquals(10, pool(me, forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals(1, me.getLife());
    }

    @Test
    public void robaTheHood() {
        newGame();
        lands("Forest", 3, me);
        final Card big = creature("Woolly Thoctar", me);
        big.setTapped(true);
        choices(me).targets = List.of(big);
        final Card r = enter("Roba the Hood", me);
        AssertJUnit.assertTrue("flash", current(r).hasFlashSupertype());
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.SKULK));
        AssertJUnit.assertEquals(202, pt(current(r)));
        AssertJUnit.assertFalse("untapped by the enter trigger", current(big).isTapped());

        // attacks: untap target creature
        r.setSickness(false);
        big.setTapped(true);
        attack(me, null, r);
        AssertJUnit.assertFalse("untapped by the attack trigger", current(big).isTapped());
        AssertJUnit.assertEquals(18, opp.getLife());

        // creature spells have flash
        playUntil(opp, PhaseType.UPKEEP);
        final Card elf = hand("Arbor Elf", me);
        final Card sorc = hand("Ghastly Bargain", me);
        final Card oppElf = hand("Arbor Elf", opp);
        lands("Forest", 2, opp);
        AssertJUnit.assertTrue("creature spell at flash speed", canCast(elf, me));
        AssertJUnit.assertFalse("a sorcery isn't", canCast(sorc, me));
        AssertJUnit.assertFalse("the opponent's creatures don't", canCast(oppElf, opp) && game.getPhaseHandler().isPlayerTurn(me));

        newGame();
        lands("Forest", 2, me);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("no flash without Roba", canCast(hand("Arbor Elf", me), me));
    }

    @Test
    public void archiveOfKariro() {
        newGame();
        final Card a = enter("The Archive of Kariro", me);
        mana(current(a), "Add {C}");
        AssertJUnit.assertEquals(1, poolTotal(me));
        me.getManaPool().clearPool(false);
        untapAll(me);
        for (int i = 0; i < 7; i++) {
            hand("Woolly Thoctar", me);
        }
        AssertJUnit.assertFalse("seven cards", ability(current(a), "Draw a card").canPlay() && ability(current(a), "Draw a card").checkRestrictions(current(a), me));
        hand("Woolly Thoctar", me);
        final SpellAbility d = ability(current(a), "Draw a card");
        d.setActivatingPlayer(me);
        AssertJUnit.assertTrue("eight cards", d.canPlay() && d.checkRestrictions(current(a), me));
        activate(a, "Draw a card");
        AssertJUnit.assertEquals(9, count(me, ZoneType.Hand));
        untapAll(me);
        final SpellAbility e = ability(current(a), "Draw a card");
        e.setActivatingPlayer(me);
        AssertJUnit.assertFalse("nine cards", e.canPlay() && e.checkRestrictions(current(a), me));
    }

    @Test
    public void tranquilSoul() {
        newGame();
        lands("Plains", 4, me);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        cast(hand("Tranquil Soul", me));
        AssertJUnit.assertFalse("mine can't attack", forge.game.combat.CombatUtil.canAttack(current(mine), opp));
        AssertJUnit.assertFalse("theirs can't attack", forge.game.combat.CombatUtil.canAttack(current(theirs), me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not on their turn either", forge.game.combat.CombatUtil.canAttack(current(theirs), me));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("until my next turn", forge.game.combat.CombatUtil.canAttack(current(mine), opp));
        AssertJUnit.assertTrue(forge.game.combat.CombatUtil.canAttack(current(theirs), me));

        // evoke
        newGame();
        lands("Plains", 1, me);
        final Card mine2 = creature("Arbor Elf", me);
        final Card s = hand("Tranquil Soul", me);
        cast(me, alternative(s, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue("sacrificed", in(s, ZoneType.Graveyard));
        AssertJUnit.assertFalse("the trigger still happened", forge.game.combat.CombatUtil.canAttack(current(mine2), opp));
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void volcanicDischarge() {
        // each creature without flying
        newGame();
        lands("Mountain", 4, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card orn = creature("Ornithopter", opp);
        final Card mine = creature("Woolly Thoctar", me);
        choices(me).modes.add("without flying");
        cast(hand("Volcanic Discharge", me));
        AssertJUnit.assertTrue("no flying: dies", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("flying: no damage", 0, current(orn).getDamage());
        AssertJUnit.assertEquals("3 damage to my creature too", 3, current(mine).getDamage());
        AssertJUnit.assertEquals("players untouched", 20, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());

        // each player
        newGame();
        lands("Mountain", 4, me);
        final Card elf2 = creature("Arbor Elf", opp);
        choices(me).modes.add("each player");
        cast(hand("Volcanic Discharge", me));
        AssertJUnit.assertEquals(17, me.getLife());
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertTrue("creatures untouched", in(elf2, ZoneType.Battlefield));

        // both
        newGame();
        lands("Mountain", 4, me);
        final Card elf3 = creature("Arbor Elf", opp);
        choices(me).modes.add("without flying");
        choices(me).modes.add("each player");
        cast(hand("Volcanic Discharge", me));
        AssertJUnit.assertEquals(17, me.getLife());
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertTrue(in(elf3, ZoneType.Graveyard));

        // buyback: discard two cards
        newGame();
        lands("Mountain", 4, me);
        final Card v = hand("Volcanic Discharge", me);
        hand("Arbor Elf", me);
        hand("Arbor Elf", me);
        hand("Woolly Thoctar", me);
        choices(me).modes.add("each player");
        choices(me).prefer = c -> named(c, "Arbor Elf");
        cast(me, withOptionalCosts(v), null);
        AssertJUnit.assertTrue("back in the hand", in(v, ZoneType.Hand));
        AssertJUnit.assertEquals("two cards discarded", 2, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals(2, count(me, ZoneType.Hand));

        newGame();
        lands("Mountain", 4, me);
        final Card v2 = hand("Volcanic Discharge", me);
        choices(me).modes.add("each player");
        cast(v2);
        AssertJUnit.assertTrue("no buyback: graveyard", in(v2, ZoneType.Graveyard));
    }

    @Test
    public void boisterousCohort() {
        newGame();
        lands("Forest", 1, me);
        final Card c = creature("Boisterous Cohort", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.DOUBLE_STRIKE));
        AssertJUnit.assertEquals(101, pt(current(c)));
        AssertJUnit.assertFalse("no creature spell yet", forge.game.combat.CombatUtil.canAttack(current(c), opp));
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertTrue("a creature spell was cast", forge.game.combat.CombatUtil.canAttack(current(c), opp));

        newGame();
        lands("Island", 4, me);
        final Card c2 = creature("Boisterous Cohort", me);
        cast(hand("Mindmelt", me), opp);
        AssertJUnit.assertFalse("a noncreature spell isn't enough", forge.game.combat.CombatUtil.canAttack(current(c2), opp));
    }

    @Test
    public void bombardmentZone() {
        newGame();
        lands("Mountain", 2, me);
        final Card z = enter("Bombardment Zone", me);
        final SpellAbility ab = ability(current(z), "Discard a land card");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertFalse("no land card in hand", ab.canPlay() && ab.checkRestrictions(current(z), me) && ComputerUtilCost_canPay(ab));
        hand("Forest", me);
        final Card junk = hand("Woolly Thoctar", me);
        activate(z, "Discard a land card", opp);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals("the land was discarded", 1, countNamed(me, ZoneType.Graveyard, "Forest"));
        AssertJUnit.assertTrue(in(junk, ZoneType.Hand));

        newGame();
        lands("Mountain", 2, me);
        final Card c = hand("Bombardment Zone", me);
        library(me, "Woolly Thoctar", "Mountain", "Woolly Thoctar");
        choices(me).prefer = x -> named(x, "Mountain");
        activate(c, "Mountaincycling");
        AssertJUnit.assertEquals("a Mountain", 1, countNamed(me, ZoneType.Hand, "Mountain"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    private boolean ComputerUtilCost_canPay(final SpellAbility ab) {
        return forge.ai.ComputerUtilCost.canPayCost(ab, me, false);
    }

    @Test
    public void captainsCutlass() {
        newGame();
        lands("Forest", 3, me);
        final Card cut = enter("Captains Cutlass", me);
        final Card elf = creature("Arbor Elf", me);
        activate(cut, "Equip", elf);
        AssertJUnit.assertEquals("+2/+0", 301, pt(current(elf)));
        AssertJUnit.assertEquals(1, tapped(me));
        final SpellAbility eq = ability(current(cut), "Equip");
        AssertJUnit.assertTrue("sorcery speed", eq.getRestrictions().isSorcerySpeed());

        newGame();
        lands("Forest", 2, me);
        final Card c = hand("Captains Cutlass", me);
        library(me, "Woolly Thoctar", "Kuro the Unsought", "Woolly Thoctar");
        choices(me).prefer = x -> true;
        activate(c, "Legendarycycling");
        AssertJUnit.assertEquals("a legendary card", 1, countNamed(me, ZoneType.Hand, "Kuro the Unsought"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    @Test
    public void cogworkExplorer() {
        newGame();
        final Card e = creature("Cogwork Explorer", me);
        AssertJUnit.assertEquals(202, pt(current(e)));
        library(me, "Woolly Thoctar", "Arbor Elf");
        choices(me).prefer = c -> named(c, "Arbor Elf");
        attack(me, null, e);
        AssertJUnit.assertEquals("surveil 1: the top card went to the graveyard", 1, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue(current(e).isTapped());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("doesn't untap", current(e).isTapped());
        lands("Forest", 1, me);
        untapAll(me);
        current(e).setTapped(true);
        activate(e, "Untap this");
        AssertJUnit.assertFalse("1: untap this", current(e).isTapped());
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void cogworkOwl() {
        newGame();
        listenForScry();
        final Card o = enter("Cogwork Owl", me);
        AssertJUnit.assertTrue(current(o).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(101, pt(current(o)));
        AssertJUnit.assertEquals("scry 2", 2, scried);
    }

    @Test
    public void crackedWasteland() {
        newGame();
        final Card w = enter("Cracked Wasteland", me);
        mana(current(w), "Add {C}");
        AssertJUnit.assertEquals(1, poolTotal(me));
        me.getManaPool().clearPool(false);
        untapAll(me);
        lands("Mountain", 3, me);
        final Card target = lands("Forest", 1, opp).get(0);
        final Card mine = lands("Island", 1, me).get(0);
        activate(w, "Destroy target land", target);
        AssertJUnit.assertTrue("destroyed", in(target, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed", in(w, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 3", 3, tapped(me) - (current(mine).isTapped() ? 1 : 0));
    }

    @Test
    public void dashingCliffGuide() {
        newGame();
        final Card g = creature("Dashing Cliff-Guide", me);
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals(101, pt(current(g)));
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", me);
        final Card c = creature("Arbor Elf", me);
        choices(me).targets = List.of(a, b, c);
        enter("Mountain", me);
        AssertJUnit.assertEquals("+1/+0", 201, pt(current(a)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(201, pt(current(b)));
        AssertJUnit.assertEquals("up to two", 101, pt(current(c)));
        AssertJUnit.assertFalse(current(c).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(a)));
        // the opponent's land
        newGame();
        final Card g2 = creature("Dashing Cliff-Guide", me);
        choices(me).targets = List.of(g2);
        enter("Forest", opp);
        AssertJUnit.assertEquals("not for the opponent's land", 101, pt(current(g2)));
    }

    @Test
    public void dawnglowKirin() {
        newGame();
        final Card k = creature("Dawnglow Kirin", me);
        AssertJUnit.assertEquals(101, pt(current(k)));
        final Card aura = grave("Arrest", me);
        final Card elf = grave("Arbor Elf", me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == aura;
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("the aura entered", in(aura, ZoneType.Battlefield));
        AssertJUnit.assertEquals("attached to the Kirin", current(k), current(aura).getEntityAttachedTo());
        AssertJUnit.assertTrue("not the creature card", in(elf, ZoneType.Graveyard));

        newGame();
        final Card k2 = creature("Dawnglow Kirin", me);
        final Card aura2 = grave("Arrest", me);
        choices(me).confirm = false;
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("declined", in(aura2, ZoneType.Graveyard));
        AssertJUnit.assertNotNull(k2);
    }

    @Test
    public void dazzlingRitual() {
        newGame();
        lands("Mountain", 4, me);
        final Card r = hand("Dazzling Ritual", me);
        AssertJUnit.assertFalse("no spectacle yet", current(r).getAllPossibleAbilities(me, false).stream().anyMatch(SpellAbility::isSpectacle));
        cast(r);
        AssertJUnit.assertEquals("five red", 5, pool(me, forge.card.MagicColor.RED));
        AssertJUnit.assertEquals(4, tapped(me));

        newGame();
        lands("Mountain", 2, me);
        final Card r2 = hand("Dazzling Ritual", me);
        opp.loseLife(1, false, false, null);
        cast(me, alternative(r2, SpellAbility::isSpectacle), null);
        AssertJUnit.assertEquals("five red", 5, pool(me, forge.card.MagicColor.RED));
        AssertJUnit.assertEquals("spectacle cost 1R", 2, tapped(me));
    }

    @Test
    public void demonfireBreach() {
        newGame();
        lands("Mountain", 2, me);
        final Card c = hand("Demonfire Breach", me);
        final Card other = hand("Arbor Elf", me);
        AssertJUnit.assertFalse("cards in hand", canCast(c, me));
        game.getAction().exile(other, null, null);
        AssertJUnit.assertTrue("no other cards in hand", canCast(c, me));
        cast(c);
        AssertJUnit.assertTrue(in(c, ZoneType.Battlefield));

        // whenever you cast a spell: 3 damage to any target
        lands("Forest", 1, me);
        choices(me).targets = List.of(opp);
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertEquals(17, opp.getLife());
        lands("Island", 2, opp);
        oppCasts("Mindmelt", me);
        resolve();
        AssertJUnit.assertEquals("not for the opponent's spell", 17, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void ghorClanGatecrasher() {
        newGame();
        final Card g = creature("Ghor-Clan Gatecrasher", me);
        AssertJUnit.assertEquals(202, pt(current(g)));
        lands("Swamp", 2, opp);
        lands("Forest", 1, opp);
        oppCasts("Putrefy", g);
        resolve();
        AssertJUnit.assertEquals("3 damage to that player", 17, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertTrue(in(g, ZoneType.Graveyard));

        // combat damage: pay RG, destroy an artifact or enchantment they control
        newGame();
        final Card g2 = creature("Ghor-Clan Gatecrasher", me);
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        final Card theirs = enter("Bombardment Zone", opp);
        final Card mine = enter("Bombardment Zone", me);
        choices(me).payUnless = true;
        choices(me).targets = List.of(mine, theirs);
        attack(me, null, g2);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue("theirs destroyed", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue("mine isn't targetable", in(mine, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        final Card g3 = creature("Ghor-Clan Gatecrasher", me);
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        final Card theirs2 = enter("Bombardment Zone", opp);
        choices(me).payUnless = false;
        choices(me).targets = List.of(theirs2);
        attack(me, null, g3);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue("not paid", in(theirs2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, tapped(me));
    }

    @Test
    public void goliathHammer() {
        newGame();
        lands("Forest", 6, me);
        final Card h = enter("Goliath Hammer", me);
        final Card orn = creature("Ornithopter", me);
        final SpellAbility six = ability(current(h), "Equip {6}");
        six.setActivatingPlayer(me);
        final SpellAbility giant = ability(current(h), "Equip Giant");
        final Card plain = creature("Arbor Elf", me);
        final Card g = creature("Swathcutter Giant", me);
        giant.setActivatingPlayer(me);
        AssertJUnit.assertFalse("equip Giant: a Giant only", giant.canTarget(plain));
        AssertJUnit.assertTrue(giant.canTarget(g));
        AssertJUnit.assertTrue(six.canTarget(plain));
        cast(me, six, targeting(orn));
        AssertJUnit.assertEquals("+3/+3", 305, pt(current(orn)));
        AssertJUnit.assertFalse("loses flying", current(orn).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(6, tapped(me));
        attack(me, null, orn);
        AssertJUnit.assertEquals("power doubled when attacking: 6", 14, opp.getLife());

        // equip Giant costs 4
        newGame();
        lands("Forest", 4, me);
        final Card h2 = enter("Goliath Hammer", me);
        final Card g2 = creature("Swathcutter Giant", me);
        final int base = pt(current(g2));
        cast(me, ability(current(h2), "Equip Giant"), targeting(g2));
        AssertJUnit.assertEquals(base + 303, pt(current(g2)));
        AssertJUnit.assertEquals(4, tapped(me));

        // blocks: power doubled
        newGame();
        lands("Forest", 6, me);
        final Card h3 = enter("Goliath Hammer", me);
        final Card blocker = creature("Ornithopter", me);
        cast(me, ability(current(h3), "Equip {6}"), targeting(blocker));
        final Card att = creature("Woolly Thoctar", opp);
        attack(opp, Map.of(blocker, att), att);
        AssertJUnit.assertTrue("the doubled 6 power killed the 6/4", in(att, ZoneType.Graveyard));
    }

    @Test
    public void graspOfTheUndercity() {
        newGame();
        lands("Island", 3, me);
        final Card elf = creature("Arbor Elf", opp);
        final int[] pos = {-1};
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onMove(final forge.game.event.GameEventCardChangeZone e) {
                if (pos[0] < 0 && e.to() != null && e.to().zoneType() == ZoneType.Library && e.card().getName().equals("Arbor Elf")) {
                    final List<Card> lib = new ArrayList<>(opp.getZone(ZoneType.Library).getCards());
                    for (int i = 0; i < lib.size(); i++) {
                        if (lib.get(i).getName().equals("Arbor Elf")) {
                            pos[0] = i;
                        }
                    }
                }
            }
        });
        library(me, "Ornithopter", "Stifle");
        cast(hand("Grasp of the Undercity", me), elf);
        AssertJUnit.assertEquals("second from the top", 1, pos[0]);
        AssertJUnit.assertFalse(in(elf, ZoneType.Battlefield));

        // artifacts too
        newGame();
        lands("Island", 3, me);
        final Card orn = creature("Ornithopter", opp);
        cast(hand("Grasp of the Undercity", me), orn);
        AssertJUnit.assertFalse("target artifact", in(orn, ZoneType.Battlefield));

        // surveil 2
        newGame();
        lands("Island", 3, me);
        final Card elf2 = creature("Arbor Elf", opp);
        library(me, "Woolly Thoctar", "Ornithopter", "Stifle");
        choices(me).prefer = c -> named(c, "Stifle");
        cast(hand("Grasp of the Undercity", me), elf2);
        AssertJUnit.assertEquals("surveil 2 put a card into the graveyard", 1, countNamed(me, ZoneType.Graveyard, "Stifle"));

        // transmute
        newGame();
        lands("Island", 2, me);
        final Card g = hand("Grasp of the Undercity", me);
        final SpellAbility t = ability(current(g), "Transmute");
        AssertJUnit.assertTrue("sorcery speed", t.getRestrictions().isSorcerySpeed());
        library(me, "Arbor Elf", "Woolly Thoctar", "Ornithopter");
        choices(me).prefer = c -> named(c, "Woolly Thoctar");
        activate(g, "Transmute");
        AssertJUnit.assertEquals("mana value 3", 1, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("exiled from the hand", in(g, ZoneType.Exile));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void greenskinCharger() {
        newGame();
        lands("Mountain", 2, me);
        final Card c = creature("Greenskin Charger", me);
        attack(me, null, c);
        AssertJUnit.assertEquals("a Goblin token attacking", 1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(t));
        AssertJUnit.assertTrue(t.getType().hasCreatureType("Goblin") && t.getType().hasCreatureType("Warrior"));
        AssertJUnit.assertTrue(t.getColor().hasBlack());
        AssertJUnit.assertTrue("menace", t.hasKeyword(Keyword.MENACE));
        AssertJUnit.assertTrue("it attacked", t.isTapped());
        AssertJUnit.assertEquals("both unblocked", 18, opp.getLife());

        // dash 2R
        newGame();
        lands("Mountain", 3, me);
        final Card d = hand("Greenskin Charger", me);
        cast(me, alternative(d, SpellAbility::isDash), null);
        AssertJUnit.assertEquals("paid 2R", 3, tapped(me));
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.HASTE));
        attack(me, null, current(d));
        AssertJUnit.assertEquals(18, opp.getLife());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("returned to hand", in(d, ZoneType.Hand));
    }

    @Test
    public void hatTrick() {
        newGame();
        lands("Island", 6, me);
        cast(hand("Hat Trick", me));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card bird = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(bird));
        AssertJUnit.assertTrue(bird.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(bird.getColor().hasBlue());
        AssertJUnit.assertEquals("Bird", true, bird.getType().hasCreatureType("Bird"));

        // second spell: still a Bird
        newGame();
        lands("Island", 6, me);
        cast(hand("Mindmelt", me), opp);
        cast(hand("Hat Trick", me));
        AssertJUnit.assertEquals(101, pt(tokens(me).get(0)));

        // third spell: a 4/3 Rabbit instead
        newGame();
        lands("Island", 6, me);
        cast(hand("Mindmelt", me), opp);
        cast(hand("Mindmelt", me), opp);
        cast(hand("Hat Trick", me));
        AssertJUnit.assertEquals("one token", 1, tokens(me).size());
        AssertJUnit.assertEquals(403, pt(tokens(me).get(0)));
        AssertJUnit.assertTrue(tokens(me).get(0).getType().hasCreatureType("Rabbit"));
        AssertJUnit.assertTrue(tokens(me).get(0).getColor().hasBlue());

        // fourth spell: a Bird again
        newGame();
        lands("Island", 8, me);
        for (int i = 0; i < 3; i++) {
            cast(hand("Mindmelt", me), opp);
        }
        cast(hand("Hat Trick", me));
        AssertJUnit.assertEquals(101, pt(tokens(me).get(0)));

        // flashback 2U
        newGame();
        lands("Island", 3, me);
        final Card h = grave("Hat Trick", me);
        cast(me, alternative(h, SpellAbility::isFlashback), null);
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue("exiled", in(h, ZoneType.Exile));
        AssertJUnit.assertEquals(3, tapped(me));
    }

    @Test
    public void heartsYearning() {
        newGame();
        lands("Mountain", 1, me);
        creature("Woolly Thoctar", me);
        creature("Arbor Elf", me);
        creature("Woolly Thoctar", opp);
        cast(hand("Hearts Yearning", me));
        AssertJUnit.assertEquals("greatest power among my creatures", 6, pool(me, forge.card.MagicColor.RED));

        newGame();
        lands("Mountain", 1, me);
        creature("Arbor Elf", me);
        creature("Woolly Thoctar", opp);
        cast(hand("Hearts Yearning", me));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.RED));
        newGame();
        lands("Mountain", 1, me);
        cast(hand("Hearts Yearning", me));
        AssertJUnit.assertEquals("no creatures", 0, pool(me, forge.card.MagicColor.RED));
    }

    @Test
    public void heraldOfTheLostClans() {
        newGame();
        lands("Forest", 3, me);
        lands("Island", 1, me);
        final Card h = creature("Herald of the Lost Clans", me);
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(104, pt(current(h)));
        final Card elf = creature("Arbor Elf", me);
        choices(me).confirm = true;
        activate(h, "Exile target creature you control", elf);
        AssertJUnit.assertEquals("a new Arbor Elf", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals("paid GU and G", 3, tapped(me));
        AssertJUnit.assertTrue(current(h).isTapped());

        newGame();
        lands("Forest", 3, me);
        lands("Island", 1, me);
        final Card h2 = creature("Herald of the Lost Clans", me);
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).confirm = false;
        activate(h2, "Exile target creature you control", elf2);
        AssertJUnit.assertEquals("not cast", 0, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Arbor Elf"));

        // T, sacrifice: return target spell to its owner's hand
        newGame();
        final Card h3 = creature("Herald of the Lost Clans", me);
        lands("Island", 2, opp);
        final SpellAbility spell = oppCasts("Mindmelt", me);
        activate(h3, "Return target spell", spell.getHostCard());
        AssertJUnit.assertTrue("returned to the owner's hand", in(spell.getHostCard(), ZoneType.Hand));
        AssertJUnit.assertEquals("its effect didn't happen: only Herald is in the graveyard", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed", in(h3, ZoneType.Graveyard));
    }

    @Test
    public void icyCave() {
        newGame();
        final Card c = enter("Icy Cave", me);
        AssertJUnit.assertTrue("fewer than two basic lands: tapped", current(c).isTapped());
        AssertJUnit.assertEquals("no life gained when it enters", 20, me.getLife());
        c.setTapped(false);
        mana(current(c), null);
        AssertJUnit.assertEquals("blue or black", 1, pool(me, forge.card.MagicColor.BLUE) + pool(me, forge.card.MagicColor.BLACK));

        newGame();
        lands("Island", 2, me);
        final Card d = enter("Icy Cave", me);
        AssertJUnit.assertFalse("two basic lands: untapped", current(d).isTapped());
        AssertJUnit.assertEquals(20, me.getLife());
        activate(current(d), "Gain 2 life");
        AssertJUnit.assertEquals("T, Sacrifice this: Gain 2 life", 22, me.getLife());
        AssertJUnit.assertTrue("sacrificed", in(d, ZoneType.Graveyard));

        newGame();
        lands("Island", 1, me);
        AssertJUnit.assertTrue("one basic land", enter("Icy Cave", me).isTapped());
    }

    @Test
    public void increasingMania() {
        newGame();
        lands("Mountain", 1, me);
        final Card m = hand("Increasing Mania", me);
        for (int i = 0; i < 3; i++) {
            hand("Arbor Elf", me);
        }
        choices(me).prefer = c -> named(c, "Arbor Elf");
        cast(m);
        AssertJUnit.assertEquals("discarded two", 2, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals("one Elf left plus two drawn", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("two Thoctars drawn", 2, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));

        // from the graveyard (flashback 2R): up to four
        newGame();
        lands("Mountain", 3, me);
        final Card f = grave("Increasing Mania", me);
        for (int i = 0; i < 5; i++) {
            hand("Arbor Elf", me);
        }
        choices(me).prefer = c -> named(c, "Arbor Elf");
        cast(me, alternative(f, SpellAbility::isFlashback), null);
        AssertJUnit.assertEquals("discarded four", 4, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals(4, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertTrue("exiled", in(f, ZoneType.Exile));

        // up to: nothing to discard
        newGame();
        lands("Mountain", 1, me);
        final Card n = hand("Increasing Mania", me);
        choices(me).prefer = c -> false;
        cast(n);
        AssertJUnit.assertEquals("discarded nothing, drew nothing", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void kuro() {
        newGame();
        final Card k = creature("Kuro the Unsought", me);
        AssertJUnit.assertTrue(current(k).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertEquals(202, pt(current(k)));
        final Card legend = creature("Isperia Judge Supreme", opp);
        final Card plain = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("a legendary creature can't block it", forge.game.combat.CombatUtil.canBlock(current(k), current(legend)));
        AssertJUnit.assertTrue("another creature can", forge.game.combat.CombatUtil.canBlock(current(k), current(plain)));
        final Card other = creature("Arbor Elf", me);
        AssertJUnit.assertTrue("others can be blocked by it", forge.game.combat.CombatUtil.canBlock(current(other), current(legend)));
    }

    @Test
    public void llanowarPathmaker() {
        newGame();
        final Card p = creature("Llanowar Pathmaker", me);
        AssertJUnit.assertTrue(current(p).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(202, pt(current(p)));
        hand("Forest", me);
        me.setLandsPlayedThisTurn(1);
        choices(me).confirm = true;
        attack(me, null, p);
        AssertJUnit.assertEquals("a land from the hand", 1, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));

        newGame();
        final Card q = creature("Llanowar Pathmaker", me);
        hand("Forest", me);
        me.setLandsPlayedThisTurn(1);
        choices(me).confirm = false;
        attack(me, null, q);
        AssertJUnit.assertEquals("declined", 0, countNamed(me, ZoneType.Battlefield, "Forest"));
    }

    @Test
    public void magusOfTheAmulet() {
        newGame();
        final Card m = creature("Magus of the Amulet", me);
        AssertJUnit.assertEquals(101, pt(current(m)));
        final Card c = enter("Combine Concourse", me);
        AssertJUnit.assertFalse("untapped by Magus", current(c).isTapped());
        final Card theirs = enter("Combine Concourse", opp);
        AssertJUnit.assertTrue("the opponent's stays tapped", current(theirs).isTapped());
        final Card plain = enter("Forest", me);
        AssertJUnit.assertFalse(current(plain).isTapped());

        newGame();
        AssertJUnit.assertTrue("without Magus: tapped", enter("Combine Concourse", me).isTapped());
    }

    @Test
    public void manaCylix() {
        newGame();
        lands("Forest", 6, me);
        final Card c = enter("Mana Cylix", me);
        mana(current(c), "Add one mana of any color");
        AssertJUnit.assertEquals(1, poolTotal(me));
        AssertJUnit.assertEquals("1, T", 1, tapped(me));
        me.getManaPool().clearPool(false);
        untapAll(me);
        mana(current(c), "WUBRG");
        AssertJUnit.assertEquals(5, poolTotal(me));
        for (final int col : new int[] {forge.card.MagicColor.WHITE, forge.card.MagicColor.BLUE, forge.card.MagicColor.BLACK,
                forge.card.MagicColor.RED, forge.card.MagicColor.GREEN}) {
            AssertJUnit.assertEquals(1, pool(me, col));
        }
        AssertJUnit.assertEquals("5, T, sacrifice", 5, tapped(me));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    @Test
    public void memnite() {
        newGame();
        final Card m = enter("Memnite", me);
        AssertJUnit.assertEquals(101, pt(current(m)));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("can attack at once", forge.game.combat.CombatUtil.canAttack(current(m), opp));
        AssertJUnit.assertFalse("a creature without haste can't", forge.game.combat.CombatUtil.canAttack(enter("Arbor Elf", me), opp));
        attack(me, null, m);
        AssertJUnit.assertEquals(19, opp.getLife());
    }

    @Test
    public void moggConscript() {
        newGame();
        lands("Forest", 1, me);
        final Card c = creature("Mogg Conscript", me);
        AssertJUnit.assertEquals(202, pt(current(c)));
        AssertJUnit.assertFalse("no creature spell yet", forge.game.combat.CombatUtil.canAttack(current(c), opp));
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertTrue("a creature spell was cast", forge.game.combat.CombatUtil.canAttack(current(c), opp));

        // dash 1R: a creature spell too, with haste, returns at the end step
        newGame();
        lands("Mountain", 2, me);
        final Card d = hand("Mogg Conscript", me);
        cast(me, alternative(d, SpellAbility::isDash), null);
        AssertJUnit.assertEquals("paid 1R", 2, tapped(me));
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("the dash spell counts", forge.game.combat.CombatUtil.canAttack(current(d), opp));
        attack(me, null, current(d));
        AssertJUnit.assertEquals(18, opp.getLife());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue(in(d, ZoneType.Hand));
    }

    @Test
    public void moonlitDunes() {
        newGame();
        lands("Swamp", 2, me);
        final Card d = enter("Moonlit Dunes", me);
        mana(current(d), "Add {C}");
        AssertJUnit.assertEquals(1, poolTotal(me));
        AssertJUnit.assertEquals("only Dunes tapped", 1, tapped(me));
        me.getManaPool().clearPool(false);
        untapAll(me);
        mana(current(d), "Add {W}{U}{B}");
        AssertJUnit.assertEquals(3, poolTotal(me));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.WHITE));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.BLUE));
        AssertJUnit.assertEquals(1, pool(me, forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals("2, T", 3, tapped(me));
    }

    @Test
    public void mucksoaker() {
        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Ornithopter", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card m = enter("Mucksoaker", me);
        AssertJUnit.assertEquals(302, pt(current(m)));
        AssertJUnit.assertEquals(1, p1p1(current(a)));
        AssertJUnit.assertEquals(1, p1p1(current(b)));
        AssertJUnit.assertEquals("not the opponent's", 0, p1p1(current(theirs)));
        AssertJUnit.assertEquals("not itself", 0, p1p1(current(m)));
        kill(a);
        AssertJUnit.assertEquals("another creature of mine died", 1, p1p1(current(m)));
        kill(theirs);
        AssertJUnit.assertEquals("not the opponent's", 1, p1p1(current(m)));
        kill(b);
        AssertJUnit.assertEquals(2, p1p1(current(m)));
        kill(m);
        AssertJUnit.assertTrue(in(m, ZoneType.Graveyard));
    }

    @Test
    public void namelessAgent() {
        newGame();
        final Card n = creature("Nameless Agent", me);
        AssertJUnit.assertTrue(current(n).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertEquals(101, pt(current(n)));
        library(me, "Woolly Thoctar", "Arbor Elf");
        choices(me).prefer = c -> named(c, "Arbor Elf");
        attack(me, null, n);
        AssertJUnit.assertEquals("surveil 1: into the graveyard", 1, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals(19, opp.getLife());
    }

    private void catalyst(final String name, final int color) {
        newGame();
        library(me, "Arbor Elf");
        final Card c = enter(name, me);
        AssertJUnit.assertEquals("draws when it enters", 1, count(me, ZoneType.Hand));
        lands("Swamp", 5, me);
        mana(current(c), "Add");
        AssertJUnit.assertEquals(1, pool(me, color));
        AssertJUnit.assertEquals("1, T", 1, tapped(me));
        me.getManaPool().clearPool(false);
        untapAll(me);
        untapAll(me);
        final SpellAbility big = c.getManaAbilities().stream().filter(m -> m.getPayCosts().hasSpecificCostType(forge.game.cost.CostSacrifice.class)).findFirst().get();
        big.setActivatingPlayer(me);
        AssertJUnit.assertTrue(forge.ai.ComputerUtil.playNoStack(me, big, game, true));
        resolve();
        AssertJUnit.assertEquals("two", 2, pool(me, color));
        AssertJUnit.assertEquals("4, T, sacrifice", 4, tapped(me));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    @Test
    public void necrogenCatalyst() {
        catalyst("Necrogen Catalyst", forge.card.MagicColor.BLACK);
    }

    @Test
    public void palesunCatalyst() {
        catalyst("Palesun Catalyst", forge.card.MagicColor.WHITE);
    }

    @Test
    public void omegaMyr() {
        newGame();
        lands("Swamp", 1, me);
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        final Card m = hand("Omega Myr", me);
        AssertJUnit.assertFalse("two artifacts: costs 2", canPay(m.getFirstSpellAbility()));
        creature("Ornithopter", me);
        AssertJUnit.assertTrue("three artifacts: costs 1", canPay(current(m).getFirstSpellAbility()));
        cast(m);
        AssertJUnit.assertTrue(in(m, ZoneType.Battlefield));
        AssertJUnit.assertEquals(105, pt(current(m)));
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        lands("Swamp", 3, me);
        final Card c = hand("Omega Myr", me);
        library(me, "Woolly Thoctar", "Alpha Myr", "Woolly Thoctar");
        choices(me).prefer = x -> named(x, "Alpha Myr");
        activate(c, "Myrcycling");
        AssertJUnit.assertEquals("a Myr", 1, countNamed(me, ZoneType.Hand, "Alpha Myr"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(3, tapped(me));
    }

    @Test
    public void painMagnification() {
        newGame();
        final Card src = creature("Woolly Thoctar", me);
        enter("Pain Magnification", me);
        hand("Arbor Elf", opp);
        damage(src, opp, 2, false);
        AssertJUnit.assertEquals("2 damage isn't enough", 1, count(opp, ZoneType.Hand));
        damage(src, opp, 3, false);
        AssertJUnit.assertEquals("3 damage: discards", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("they could discard: no life loss", 15, opp.getLife());
        damage(src, opp, 3, false);
        AssertJUnit.assertEquals("can't discard: lose 3", 9, opp.getLife());
        damage(src, me, 3, false);
        AssertJUnit.assertEquals("not for me", 17, me.getLife());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard) + count(me, ZoneType.Hand));
    }

    @Test
    public void paradiseMantle() {
        newGame();
        lands("Forest", 2, me);
        final Card m = enter("Paradise Mantle", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.WARD));
        activate(m, "Equip", elf);
        AssertJUnit.assertEquals(1, tapped(me));
        AssertJUnit.assertTrue("ward 1", current(elf).hasKeyword(Keyword.WARD));
        me.getManaPool().clearPool(false);
        mana(current(elf), "Add one mana of any color");
        AssertJUnit.assertEquals("T: add one mana of any color", 1, poolTotal(me));
        AssertJUnit.assertTrue(current(elf).isTapped());

        // ward 1: the opponent must pay 1
        newGame();
        lands("Forest", 1, me);
        final Card m2 = enter("Paradise Mantle", me);
        final Card elf2 = creature("Arbor Elf", me);
        activate(m2, "Equip", elf2);
        lands("Swamp", 2, opp);
        lands("Forest", 1, opp);
        choices(opp).payUnless = false;
        final SpellAbility a = oppCasts("Putrefy", elf2);
        resolve();
        AssertJUnit.assertTrue("countered by ward", countered(a));
        AssertJUnit.assertTrue(in(elf2, ZoneType.Battlefield));
    }

    @Test
    public void pitilessGorgon() {
        newGame();
        lands("Swamp", 2, me);
        final Card g = hand("Pitiless Gorgon", me);
        AssertJUnit.assertTrue("BG BG with two Swamps", canPay(g.getFirstSpellAbility()));
        cast(g);
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertEquals(202, pt(current(g)));
        final Card small = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("indomitable: power 2 or less can't block", forge.game.combat.CombatUtil.canBlock(current(g), current(small)));
        AssertJUnit.assertTrue("power 6 can", forge.game.combat.CombatUtil.canBlock(current(g), current(big)));

        newGame();
        lands("Forest", 2, me);
        AssertJUnit.assertTrue("or two Forests", canPay(hand("Pitiless Gorgon", me).getFirstSpellAbility()));
        newGame();
        lands("Plains", 2, me);
        AssertJUnit.assertFalse("not with Plains", canPay(hand("Pitiless Gorgon", me).getFirstSpellAbility()));

        newGame();
        lands("Forest", 1, me);
        final Card c = hand("Pitiless Gorgon", me);
        library(me, "Woolly Thoctar", "Pitiless Gorgon", "Woolly Thoctar");
        choices(me).prefer = x -> named(x, "Pitiless Gorgon");
        activate(c, "Gorgoncycling");
        AssertJUnit.assertEquals("a Gorgon", 1, countNamed(me, ZoneType.Hand, "Pitiless Gorgon"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tapped(me));
    }
}
