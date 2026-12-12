package forge.tbld;

import forge.card.MagicColor;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Random;

/**
 * Placeholder cards, eighteenth batch (unused cards from the old-decklist ranking that need no new mechanic,
 * Adaptability Unit to Wings of Thalmyda): each card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards18Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Adaptability Unit",
            "Aetherflux Engineer",
            "Arbiter of the Absolute",
            "Brass Overseer",
            "Easy Score",
            "Exotic Growth",
            "Extravagant Patisserie",
            "Gentle Hierophant",
            "Global Presence",
            "Gonpa Trekker",
            "Greater Pit Fiend",
            "Insatiable Curiosity",
            "Matlaxal the Devastator",
            "Minotaur Goreseeker",
            "Nebuthan Crook",
            "Paranoia Charm",
            "Quiet Reprieve",
            "Rakdos Patron of Carnage",
            "Rebel Anthem",
            "Resplendent Griffin",
            "Rokna the Primordial",
            "Rot Farm Skeleton",
            "Rotwidow Pack",
            "Roving Sandwurm",
            "Sad King Gilly",
            "Salvage Seeker",
            "Samson Vanguard Veteran",
            "Savageborn Hydra",
            "Savai Thundermane",
            "Seafoam Sage",
            "Seaside Beacon",
            "Seers Parlor",
            "Senate Courthouse",
            "Settled Precipice",
            "Shell Up",
            "Shriekhorn",
            "Shrine of the Forsaken Gods",
            "Shrouded Square",
            "Sierra Lake",
            "Sigil of the Circle",
            "Skeleton Ball",
            "Skittering Invasion",
            "Skophos Reformed",
            "Sky Diamond",
            "Slatedigger Spider",
            "Slum Block",
            "Smelt Soul",
            "Wings of Thalmyda");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private Card find(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).findFirst()
                .orElseThrow(() -> new AssertionError("no " + name + " in " + z));
    }

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private int pool(final int color) {
        return me.getManaPool().getAmountOfColor((byte) (color == MagicColor.COLORLESS ? forge.card.mana.ManaAtom.COLORLESS : color));
    }

    private String produces(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
    }

    private int energy(final Player p) {
        return p.getCounters(CounterEnumType.ENERGY);
    }

    /** Runs the action with the dice coming up as these results in turn. */
    private static void rolling(final Runnable action, final int... results) {
        final int[] i = new int[1];
        MyRandom.setRandom(new Random() {
            @Override
            public int nextInt() {
                return (results[Math.min(i[0]++, results.length - 1)] - 1) << 1;
            }
        });
        try {
            action.run();
        } finally {
            MyRandom.setRandom(new Random());
        }
    }

    private int scrying;

    private void countScry() {
        scrying = 0;
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onScry(final forge.game.event.GameEventScry e) {
                scrying += e.toTop() + e.toBottom();
            }

            @com.google.common.eventbus.Subscribe
            public void onSurveil(final forge.game.event.GameEventSurveil e) {
                scrying += 100 * (e.toLibrary() + e.toGraveyard());
            }
        });
    }

    // ---- tests ----------------------------------------------------------------------------------------------

    @Test
    public void adaptabilityUnit() {
        newGame();
        lands("Wastes", 4, me);
        final Card u = creature("Adaptability Unit", me);
        AssertJUnit.assertEquals(101, pt(current(u)));
        AssertJUnit.assertTrue("changeling", current(u).getType().hasCreatureType("Goblin"));
        final Card thoctar = creature("Woolly Thoctar", me);
        activate(u, "becomes a copy", thoctar);
        AssertJUnit.assertEquals("Woolly Thoctar", current(u).getName());
        AssertJUnit.assertEquals(604, pt(current(u)));
        AssertJUnit.assertTrue("an artifact in addition", current(u).isArtifact() && current(u).isCreature());
        AssertJUnit.assertTrue(current(u).getType().hasCreatureType("Beast"));
        AssertJUnit.assertEquals("costs 4", 4, tapped(me));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("a permanent copy", "Woolly Thoctar", current(u).getName());
    }

    @Test
    public void aetherfluxEngineer() {
        newGame();
        final Card e = creature("Aetherflux Engineer", me);
        AssertJUnit.assertEquals(102, pt(current(e)));
        current(e).tap(true, null, null);
        current(e).untap();
        resolve();
        AssertJUnit.assertEquals("inspired: EE", 2, energy(me));
        // pay E: haste
        final Card thoctar = creature("Arbor Elf", me);
        activate(e, "gains haste", thoctar);
        AssertJUnit.assertEquals("paid one energy", 1, energy(me));
        AssertJUnit.assertTrue(current(thoctar).hasKeyword(Keyword.HASTE));
        // pay EEEEE, T: two +1/+1 counters, sorcery speed
        me.setCounters(CounterEnumType.ENERGY, 5);
        untapAll(me);
        activate(e, "two +1/+1 counters", thoctar);
        AssertJUnit.assertEquals("paid five energy", 0, energy(me));
        AssertJUnit.assertEquals(2, p1p1(current(thoctar)));
        AssertJUnit.assertTrue("tapped", current(e).isTapped());
        me.setCounters(CounterEnumType.ENERGY, 5);
        untapAll(me);
        playUntil(opp, PhaseType.MAIN1);
        final SpellAbility sa = ability(current(e), "two +1/+1 counters");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("sorcery speed only", sa.canPlay());
    }

    @Test
    public void arbiterOfTheAbsolute() {
        newGame();
        lands("Plains", 2, me);
        lands("Island", 1, me);
        final Card a = creature("Arbiter of the Absolute", me);
        AssertJUnit.assertEquals(203, pt(current(a)));
        // my enchantment costs 1 less: Rebel Anthem {1}{W}{W} is paid with two Plains
        final Card anthem = hand("Rebel Anthem", me);
        cast(anthem);
        AssertJUnit.assertTrue("cast for WW", in(anthem, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tapped(me));
        // their sorcery costs 1 more
        lands("Wastes", 6, opp);
        final Card inv = hand("Skittering Invasion", opp);
        final SpellAbility sa = inv.getFirstSpellAbility();
        sa.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("{6} +1 is not payable with six lands",
                forge.ai.ComputerUtilMana.canPayManaCost(sa, opp, 0, false));
        lands("Wastes", 1, opp);
        AssertJUnit.assertTrue(forge.ai.ComputerUtilMana.canPayManaCost(sa, opp, 0, false));
        // a creature spell of theirs isn't taxed, and counter target noncreature spell unless they pay 2
        for (final boolean pay : new boolean[] { false, true }) {
            newGame();
            final Card arb = creature("Arbiter of the Absolute", me);
            lands("Plains", 1, me);
            lands("Wastes", 1, opp);
            lands("Wastes", 2, opp);
            final Card horn = hand("Shriekhorn", opp);
            final SpellAbility spell = put(opp, horn.getFirstSpellAbility(), targeting());
            choices(opp).payUnless = pay;
            untapAll(opp);
            cast(me, ability(current(arb), "Counter target noncreature"), targeting(game.getStack().peekAbility()));
            AssertJUnit.assertTrue("sacrificed", in(arb, ZoneType.Graveyard));
            AssertJUnit.assertEquals(pay ? "paid 2" : "countered", pay, in(horn, ZoneType.Battlefield));
            AssertJUnit.assertEquals(pay ? 0 : 1, countNamed(opp, ZoneType.Graveyard, "Shriekhorn"));
            AssertJUnit.assertNotNull(spell);
        }
    }

    @Test
    public void brassOverseer() {
        newGame();
        lands("Wastes", 1, me);
        final Card o = creature("Brass Overseer", me);
        final Card thopter = creature("Ornithopter", me);
        final Card thoctar = creature("Woolly Thoctar", me);
        activate(o, "each other artifact creature");
        AssertJUnit.assertEquals(1, p1p1(current(thopter)));
        AssertJUnit.assertEquals("not itself", 0, p1p1(current(o)));
        AssertJUnit.assertEquals("not a nonartifact creature", 0, p1p1(current(thoctar)));
        // {2/U}: one blue mana is enough
        untapAll(me);
        lands("Island", 1, me);
        final Card sigil = enter("Sigil of the Circle", me);
        final int before = tapped(me);
        activate(o, "noncreature artifact", sigil);
        AssertJUnit.assertTrue(current(sigil).isCreature() && current(sigil).isArtifact());
        AssertJUnit.assertEquals("mana value 4", 404, pt(current(sigil)));
        AssertJUnit.assertTrue("paid with the Island", tapped(me) > before);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("until end of turn", current(sigil).isCreature());
    }

    @Test
    public void easyScore() {
        for (final String mode : new String[] { "Create a Treasure", "Roll a d6" }) {
            for (final int[] dice : new int[][] { { 6, 1 }, { 1, 6 }, { 2, 3 }, { 6, 6 } }) {
                if (mode.startsWith("Create") && dice[0] != 6) {
                    continue;
                }
                newGame();
                lands("Mountain", 2, me);
                library(me, "Ornithopter");
                final Card c = hand("Easy Score", me);
                choices(me).modes.add(mode);
                rolling(() -> cast(c), dice);
                final boolean six = dice[0] == 6 || dice[1] == 6;
                AssertJUnit.assertEquals("drew a card", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
                final int expected = mode.startsWith("Create") ? 1 : (six ? 3 : 0);
                AssertJUnit.assertEquals(mode + " " + dice[0] + "," + dice[1], expected, tokens(me).size());
            }
        }
        newGame();
        lands("Mountain", 2, me);
        final Card c = hand("Easy Score", me);
        AssertJUnit.assertTrue("flash", current(c).hasFlashSupertype());
    }

    @Test
    public void exoticGrowth() {
        newGame();
        lands("Forest", 1, me);
        final Card land = lands("Mountain", 1, me).get(0);
        library(me, "Ornithopter");
        choices(me).type = "Island";
        final Card aura = hand("Exotic Growth", me);
        cast(aura, land);
        AssertJUnit.assertEquals("drew a card", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertTrue("an Island too", current(land).getType().hasSubtype("Island"));
        AssertJUnit.assertTrue("still a Mountain", current(land).getType().hasSubtype("Mountain"));
        AssertJUnit.assertTrue("Wastes is offered", choices(me).offeredTypes.contains("Wastes"));
        AssertJUnit.assertTrue("Plains is offered", choices(me).offeredTypes.contains("Plains"));
        AssertJUnit.assertFalse("creature types aren't", choices(me).offeredTypes.contains("Elf"));
        AssertJUnit.assertTrue("it taps for U now", current(land).getManaAbilities().stream()
                .anyMatch(m -> m.getManaPart().getOrigProduced().contains("U")));
    }

    @Test
    public void extravagantPatisserie() {
        newGame();
        choices(me).replace = true;
        final Card l = enter("Extravagant Patisserie", me);
        AssertJUnit.assertTrue("tapped", current(l).isTapped());
        AssertJUnit.assertEquals("a Food", 1, countNamed(me, ZoneType.Battlefield, "Food Token"));
        newGame();
        choices(me).replace = false;
        final Card l2 = enter("Extravagant Patisserie", me);
        AssertJUnit.assertFalse(current(l2).isTapped());
        AssertJUnit.assertEquals("no Food", 0, tokens(me).size());
        mana(l2, "Add {C}");
        AssertJUnit.assertEquals(1, pool(MagicColor.COLORLESS));
    }

    @Test
    public void gentleHierophant() {
        for (final String land : new String[] { "Forest", "Plains" }) {
            newGame();
            final Card g = creature("Gentle Hierophant", me);
            AssertJUnit.assertEquals(1, pt(current(g)) % 100);
            lands(land, 1, me);
            current(g).tap(true, null, null);
            choices(me).confirm = true;
            current(g).untap();
            resolve();
            final List<Card> knights = tokens(me);
            AssertJUnit.assertEquals(land, 1, knights.size());
            AssertJUnit.assertEquals(202, pt(knights.get(0)));
            AssertJUnit.assertTrue(knights.get(0).hasKeyword(Keyword.VIGILANCE));
            AssertJUnit.assertTrue(knights.get(0).getType().hasSubtype("Knight") && knights.get(0).getType().hasSubtype("Elf"));
            AssertJUnit.assertEquals("paid", 1, tapped(me));
        }
        newGame();
        final Card g = creature("Gentle Hierophant", me);
        lands("Forest", 1, me);
        current(g).tap(true, null, null);
        choices(me).confirm = false;
        current(g).untap();
        resolve();
        AssertJUnit.assertEquals("declined", 0, tokens(me).size());
        newGame();
        final Card g2 = creature("Gentle Hierophant", me);
        lands("Island", 1, me);
        current(g2).tap(true, null, null);
        choices(me).confirm = true;
        current(g2).untap();
        resolve();
        AssertJUnit.assertEquals("can't pay G/W with an Island", 0, tokens(me).size());
    }

    @Test
    public void globalPresence() {
        newGame();
        lands("Forest", 2, me);
        lands("Plains", 2, me);
        lands("Mountain", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final Card c = hand("Global Presence", me);
        AssertJUnit.assertTrue("flash", current(c).hasFlashSupertype());
        cast(c, elf);
        AssertJUnit.assertEquals("three differently named lands", 404, pt(current(elf)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(elf)));
    }

    @Test
    public void gonpaTrekker() {
        newGame();
        lands("Forest", 3, me);
        library(me, "Mountain", "Mountain", "Mountain");
        choices(me).confirm = true;
        final Card t = enter("Gonpa Trekker", me);
        AssertJUnit.assertEquals(303, pt(current(t)));
        AssertJUnit.assertEquals("two Mountains fetched for two lands", 2, countNamed(me, ZoneType.Battlefield, "Mountain"));
        AssertJUnit.assertEquals("two lands sacrificed", 1, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Graveyard, "Forest"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Library, "Mountain"));
        newGame();
        lands("Forest", 3, me);
        library(me, "Mountain", "Mountain", "Mountain");
        choices(me).confirm = false;
        enter("Gonpa Trekker", me);
        AssertJUnit.assertEquals("declined", 3, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Mountain"));
        // up to two: with one land, one Mountain
        newGame();
        lands("Forest", 1, me);
        library(me, "Mountain", "Mountain");
        choices(me).confirm = true;
        enter("Gonpa Trekker", me);
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Mountain"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Forest"));
    }

    @Test
    public void greaterPitFiend() {
        newGame();
        final Card g = hand("Greater Pit Fiend", me);
        AssertJUnit.assertEquals(403, pt(current(creature("Greater Pit Fiend", me))));
        newGame();
        library(me, "Ornithopter", "Ornithopter", "Ornithopter", "Arbor Elf", "Arbor Elf", "Arbor Elf");
        choices(me).prefer = e -> named(e, "Arbor Elf");
        final Card f = enter("Greater Pit Fiend", me);
        AssertJUnit.assertTrue(current(f).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertEquals("kept the three Elves", 3, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals("the others in the graveyard", 3, countNamed(me, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals("2 life each", 14, me.getLife());
        AssertJUnit.assertNotNull(g);
        // can't pay more life than there is
        newGame();
        me.setLife(5, null);
        library(me, "Ornithopter", "Ornithopter", "Ornithopter", "Arbor Elf", "Arbor Elf", "Arbor Elf");
        choices(me).prefer = e -> named(e, "Arbor Elf");
        enter("Greater Pit Fiend", me);
        AssertJUnit.assertEquals("two cards cost 4 life", 2, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(1, me.getLife());
        // keeping nothing
        newGame();
        library(me, "Ornithopter", "Ornithopter", "Ornithopter", "Arbor Elf", "Arbor Elf", "Arbor Elf");
        choices(me).prefer = e -> false;
        enter("Greater Pit Fiend", me);
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(6, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void insatiableCuriosity() {
        newGame();
        lands("Island", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final Card aura = hand("Insatiable Curiosity", me);
        cast(aura, elf);
        library(me, "Ornithopter", "Woolly Thoctar", "Arbor Elf");
        choices(me).prefer = e -> named(e, "Woolly Thoctar") && ((Card) e).getZone().is(ZoneType.Library);
        attack(me, null, elf);
        AssertJUnit.assertEquals("combat damage", 19, opp.getLife());
        AssertJUnit.assertEquals("scan exiled one", 1, countNamed(me, ZoneType.Exile, "Woolly Thoctar"));
        AssertJUnit.assertEquals("then drew the card on top", 1, count(me, ZoneType.Hand));
        // goes to the graveyard: a token copy on another creature
        newGame();
        lands("Island", 1, me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Ornithopter", me);
        final Card c = hand("Insatiable Curiosity", me);
        cast(c, a);
        choices(me).confirm = true;
        choices(me).targets = List.of(b);
        kill(a);
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a token copy", 1, tokens(me).stream().filter(t -> named(t, "Insatiable Curiosity")).count());
        AssertJUnit.assertTrue("attached to the other creature", current(b).getEnchantedBy().stream().anyMatch(t -> named(t, "Insatiable Curiosity")));
    }

    @Test
    public void matlaxalTheDevastator() {
        newGame();
        lands("Mountain", 5, me);
        final Card m = hand("Matlaxal the Devastator", me);
        final Card dashed = alternative(m, SpellAbility::isDash).getHostCard();
        AssertJUnit.assertNotNull(dashed);
        cast(me, alternative(m, SpellAbility::isDash), targeting());
        AssertJUnit.assertEquals("dash costs 1RR", 3, tapped(me));
        final Card mat = find(me, ZoneType.Battlefield, "Matlaxal the Devastator");
        AssertJUnit.assertEquals(503, pt(current(mat)));
        AssertJUnit.assertTrue("haste from dash", current(mat).hasKeyword(Keyword.HASTE));
        final Card elf = enter("Arbor Elf", me);
        AssertJUnit.assertTrue("other creatures have haste", current(elf).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse(current(mat).getController().getCardsIn(ZoneType.Hand).contains(mat));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("returned at the end step", 1, countNamed(me, ZoneType.Hand, "Matlaxal the Devastator"));
        AssertJUnit.assertFalse("no haste for others now", current(elf).hasKeyword(Keyword.HASTE));
        // 1R: 1 damage to each other creature without flying
        newGame();
        lands("Mountain", 2, me);
        final Card mat2 = creature("Matlaxal the Devastator", me);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card flyer = creature("Ornithopter", opp);
        final Card tough = creature("Woolly Thoctar", opp);
        activate(mat2, "deals 1 damage to each other creature without flying");
        AssertJUnit.assertTrue("mine died", in(mine, ZoneType.Graveyard));
        AssertJUnit.assertTrue("theirs died", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a flyer is unharmed", 0, current(flyer).getDamage());
        AssertJUnit.assertEquals("a big creature takes 1", 1, current(tough).getDamage());
        AssertJUnit.assertEquals("not itself", 0, current(mat2).getDamage());
        AssertJUnit.assertEquals("costs 1R", 2, tapped(me));
    }

    @Test
    public void minotaurGoreseeker() {
        newGame();
        final Card m = creature("Minotaur Goreseeker", me);
        AssertJUnit.assertEquals(203, pt(current(m)));
        attack(me, null, m);
        AssertJUnit.assertEquals("unblocked: 2 + 2", 16, opp.getLife());
        newGame();
        final Card m2 = creature("Minotaur Goreseeker", me);
        final Card blocker = creature("Arbor Elf", opp);
        attack(me, java.util.Map.of(blocker, m2), m2);
        AssertJUnit.assertEquals("blocked: no bonus", 20, opp.getLife());
        AssertJUnit.assertEquals(203, pt(current(m2)));
    }

    @Test
    public void nebuthanCrook() {
        newGame();
        final Card c = creature("Nebuthan Crook", me);
        final Card elf = creature("Arbor Elf", opp);
        final Card thopter = creature("Ornithopter", opp);
        AssertJUnit.assertFalse("toughness 1 can't block it", CombatUtil.canBlock(current(c), current(elf)));
        AssertJUnit.assertTrue("toughness 2 can", CombatUtil.canBlock(current(c), current(thopter)));
        for (final String pick : new String[] { "Woolly Thoctar", "Ornithopter" }) {
            newGame();
            final Card crook = creature("Nebuthan Crook", me);
            library(me, "Woolly Thoctar", "Ornithopter");
            if (pick.equals("Woolly Thoctar")) {
                library(me, "Ornithopter", "Woolly Thoctar");
            }
            choices(opp).prefer = e -> named(e, pick);
            attack(me, null, crook);
            AssertJUnit.assertEquals("hit", 19, opp.getLife());
            AssertJUnit.assertEquals("the chosen card is in my hand", 1, countNamed(me, ZoneType.Hand, pick));
            AssertJUnit.assertEquals("the other stays exiled", 1, count(me, ZoneType.Exile));
            AssertJUnit.assertEquals("lost life equal to its mana value", pick.equals("Woolly Thoctar") ? 17 : 20, me.getLife());
        }
    }

    @Test
    public void paranoiaCharm() {
        // mode 1: return target spell to its owner's hand
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Wastes", 1, opp);
        final Card horn = hand("Shriekhorn", opp);
        put(opp, horn.getFirstSpellAbility(), targeting());
        final Card charm = hand("Paranoia Charm", me);
        choices(me).modes.add("Return target spell");
        cast(me, current(charm).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("returned to its owner's hand", in(horn, ZoneType.Hand));
        // mode 2: combined power and toughness less than cards in my graveyard
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        final Card c2 = hand("Paranoia Charm", me);
        choices(me).modes.add("Destroy target creature");
        grave("Ornithopter", me);
        grave("Ornithopter", me);
        SpellAbility sa = current(c2).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        final SpellAbility destroy = destroyMode(sa);
        AssertJUnit.assertFalse("2 cards, total 2: not less", destroy.canTarget(current(elf)));
        grave("Ornithopter", me);
        AssertJUnit.assertTrue("3 cards, total 2", destroy.canTarget(current(elf)));
        AssertJUnit.assertFalse("total 10", destroy.canTarget(current(big)));
        cast(c2, elf);
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(big, ZoneType.Battlefield));
        // mode 3: skips their next draw step
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card c3 = hand("Paranoia Charm", me);
        choices(me).modes.add("skips their next draw step");
        cast(c3, opp);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("no draw", 0, count(opp, ZoneType.Hand));
        playUntil(me, PhaseType.MAIN1);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("only once", 1, count(opp, ZoneType.Hand));
    }

    private SpellAbility destroyMode(final SpellAbility charm) {
        for (SpellAbility s = charm; s != null; s = s.getSubAbility()) {
            if (s.getApi() == forge.game.ability.ApiType.Destroy) {
                return s;
            }
        }
        for (final String key : new String[] { "Choices" }) {
            final String[] names = charm.getParam(key).split(",");
            for (final String n : names) {
                final SpellAbility m = charm.getHostCard().getSVar(n).isEmpty() ? null
                        : forge.game.ability.AbilityFactory.getAbility(charm.getHostCard(), n);
                if (m != null && m.getApi() == forge.game.ability.ApiType.Destroy) {
                    m.setActivatingPlayer(charm.getActivatingPlayer());
                    return m;
                }
            }
        }
        throw new AssertionError("no destroy mode");
    }

    @Test
    public void quietReprieve() {
        newGame();
        final Card q = enter("Quiet Reprieve", me);
        AssertJUnit.assertEquals("three time counters", 3, current(q).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertTrue("hexproof", me.hasKeyword(Keyword.HEXPROOF));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("end step: 2 life", 22, me.getLife());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("upkeep removed one", 2, current(q).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals(1, current(q).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("sacrificed when the last is removed", in(q, ZoneType.Graveyard));
        AssertJUnit.assertFalse("no hexproof", me.hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertEquals("three end steps", 26, me.getLife());
    }

    @Test
    public void rakdosPatronOfCarnage() {
        newGame();
        final Card r = creature("Rakdos Patron of Carnage", me);
        AssertJUnit.assertEquals(606, pt(current(r)));
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.FLYING) && current(r).hasKeyword(Keyword.TRAMPLE));
        // hellbent: with a card in hand it can't attack or block
        hand("Ornithopter", me);
        resolve();
        AssertJUnit.assertFalse("can't attack with a card in hand", CombatUtil.canAttack(current(r), opp));
        AssertJUnit.assertFalse("can't block with a card in hand", CombatUtil.canBlock(current(r)));
        for (final Card h : new java.util.ArrayList<>(me.getCardsIn(ZoneType.Hand))) {
            me.getZone(ZoneType.Hand).remove(h);
        }
        resolve();
        AssertJUnit.assertTrue("can attack with an empty hand", CombatUtil.canAttack(current(r), opp));
        AssertJUnit.assertTrue("can block with an empty hand", CombatUtil.canBlock(current(r)));
        // players must attack with at least one creature
        AssertJUnit.assertFalse("must attack", CombatUtil.validateAttackers(new Combat(me)));
        final Combat c = new Combat(me);
        c.addAttacker(current(r), opp);
        AssertJUnit.assertTrue(CombatUtil.validateAttackers(c));
        // undying
        kill(r);
        final Card back = find(me, ZoneType.Battlefield, "Rakdos Patron of Carnage");
        AssertJUnit.assertEquals("returns with a +1/+1 counter", 707, pt(current(back)));
        kill(back);
        AssertJUnit.assertTrue("only once", in(back, ZoneType.Graveyard) || countNamed(me, ZoneType.Graveyard, "Rakdos Patron of Carnage") == 1);
    }

    @Test
    public void rebelAnthem() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card a = enter("Rebel Anthem", me);
        AssertJUnit.assertEquals(202, pt(current(elf)));
        final Card theirs = creature("Arbor Elf", opp);
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("no attack, nothing left play: no energy", 0, energy(me));
        // raid
        newGame();
        final Card e2 = creature("Arbor Elf", me);
        enter("Rebel Anthem", me);
        attack(me, null, e2);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("raid: E", 1, energy(me));
        // revolt
        newGame();
        final Card e3 = creature("Arbor Elf", me);
        enter("Rebel Anthem", me);
        kill(e3);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("revolt: E", 1, energy(me));
        // both
        newGame();
        final Card e4 = creature("Arbor Elf", me);
        final Card e5 = creature("Arbor Elf", me);
        enter("Rebel Anthem", me);
        attack(me, null, e4);
        kill(e5);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("both: EE", 2, energy(me));
        // pay EEEEE
        newGame();
        final Card e6 = creature("Arbor Elf", me);
        final Card anthem = enter("Rebel Anthem", me);
        me.setCounters(CounterEnumType.ENERGY, 5);
        activate(anthem, "Creatures you control get +1/+1 this turn");
        AssertJUnit.assertEquals(0, energy(me));
        AssertJUnit.assertEquals(303, pt(current(e6)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(202, pt(current(e6)));
    }

    @Test
    public void resplendentGriffin() {
        newGame();
        final Card g = creature("Resplendent Griffin", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals(203, pt(current(g)));
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.FLYING));
        choices(me).targets = List.of(elf);
        attack(me, null, g);
        AssertJUnit.assertEquals("fewer than ten permanents: nothing", 0, p1p1(current(elf)));
        newGame();
        final Card g2 = creature("Resplendent Griffin", me);
        final Card elf2 = creature("Arbor Elf", me);
        lands("Wastes", 8, me);
        resolve();
        AssertJUnit.assertTrue(me.hasBlessing());
        choices(me).targets = List.of(elf2);
        attack(me, null, g2);
        AssertJUnit.assertEquals("two counters on the target", 2, p1p1(current(elf2)));
        AssertJUnit.assertEquals("not on itself", 0, p1p1(current(g2)));
    }

    @Test
    public void roknaThePrimordial() {
        newGame();
        final Card r = creature("Rokna the Primordial", me);
        AssertJUnit.assertEquals(101, pt(current(r)));
        r.addCounterInternal(CounterEnumType.P1P1, 20, me, false, null, null);
        game.copyLastState();
        resolve();
        for (final String[] t : new String[][] { { "Woolly Thoctar", "3" }, { "Arbor Elf", "1" }, { "Ornithopter", "0" } }) {
            final Card sac = creature(t[0], me);
            final int before = p1p1(current(r));
            activate(r, "Put a number of +1/+1 counters");
            AssertJUnit.assertTrue(t[0] + " sacrificed", in(sac, ZoneType.Graveyard));
            AssertJUnit.assertEquals(t[0], Integer.parseInt(t[1]), p1p1(current(r)) - before);
        }
        newGame();
        final Card dead = grave("Rokna the Primordial", me);
        creature("Arbor Elf", me);
        final SpellAbility sa = ability(current(dead), "Return this from your graveyard");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("needs two creatures", ComputerUtilHelper.canPayCost(sa, me));
        creature("Ornithopter", me);
        activate(dead, "Return this from your graveyard");
        AssertJUnit.assertEquals("returned", 1, countNamed(me, ZoneType.Battlefield, "Rokna the Primordial"));
        AssertJUnit.assertEquals("two creatures sacrificed", 2, count(me, ZoneType.Graveyard));
    }

    @Test
    public void rotFarmSkeleton() {
        newGame();
        final Card s = creature("Rot Farm Skeleton", me);
        AssertJUnit.assertEquals(401, pt(current(s)));
        AssertJUnit.assertFalse("can't block", canBlock(current(s)));
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        lands("Wastes", 2, me);
        final Card g = grave("Rot Farm Skeleton", me);
        activate(g, "Return this from your graveyard");
        AssertJUnit.assertEquals("returned", 1, countNamed(me, ZoneType.Battlefield, "Rot Farm Skeleton"));
        AssertJUnit.assertEquals("milled four", 4, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(4, tapped(me));
        // only during my turn, but not only at sorcery speed
        newGame();
        final Card g2 = grave("Rot Farm Skeleton", me);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("still in the graveyard", in(g2, ZoneType.Graveyard));
        final SpellAbility sa = ability(current(g2), "Return this from your graveyard");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue("any phase of my turn", sa.canPlay());
        playUntil(opp, PhaseType.MAIN1);
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not on their turn", sa.canPlay());
    }

    @Test
    public void rotwidowPack() {
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        lands("Wastes", 6, me);
        final Card p = creature("Rotwidow Pack", me);
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals(204, pt(current(p)));
        AssertJUnit.assertTrue(current(p).hasKeyword(Keyword.REACH));
        final Card theirs = grave("Woolly Thoctar", opp);
        final Card mine = grave("Arbor Elf", me);
        final SpellAbility sa = ability(current(p), "Exile target creature card from a graveyard");
        sa.setActivatingPlayer(me);
        activate(p, "Exile target creature card from a graveyard", theirs);
        AssertJUnit.assertTrue("exiled from their graveyard", in(theirs, ZoneType.Exile));
        AssertJUnit.assertEquals("a Spider token", 1, tokens(me).size());
        AssertJUnit.assertEquals(102, pt(tokens(me).get(0)));
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.REACH));
        AssertJUnit.assertEquals("two Spiders: lose 2", 18, opp.getLife());
        untapAll(me);
        activate(p, "Exile target creature card from a graveyard", mine);
        AssertJUnit.assertTrue("from my own graveyard too", in(mine, ZoneType.Exile));
        AssertJUnit.assertEquals("three Spiders: lose 3", 15, opp.getLife());
    }

    @Test
    public void rovingSandwurm() {
        newGame();
        final Card w = creature("Roving Sandwurm", me);
        AssertJUnit.assertEquals(302, pt(current(w)));
        final Card thopter = creature("Ornithopter", opp);
        final Card elf = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("power 0 can't block", CombatUtil.canBlock(current(w), current(thopter)));
        AssertJUnit.assertFalse("power 1 can't block", CombatUtil.canBlock(current(w), current(elf)));
        AssertJUnit.assertTrue("power 6 can", CombatUtil.canBlock(current(w), current(big)));
        newGame();
        lands("Forest", 3, me);
        final Card h = hand("Roving Sandwurm", me);
        cast(me, alternative(h, SpellAbility::isDash), targeting());
        AssertJUnit.assertEquals("dash 2G", 3, tapped(me));
        final Card d = find(me, ZoneType.Battlefield, "Roving Sandwurm");
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("back in hand", 1, countNamed(me, ZoneType.Hand, "Roving Sandwurm"));
    }

    @Test
    public void sadKingGilly() {
        newGame();
        final Card g = creature("Sad King Gilly", me);
        AssertJUnit.assertEquals(201, pt(current(g)));
        final Card m1 = creature("Barbed Merfolk", me);
        resolve();
        AssertJUnit.assertEquals("one other Merfolk", 201, pt(current(g)));
        AssertJUnit.assertFalse(current(g).hasKeyword(Keyword.HEXPROOF));
        final Card m2 = creature("Barbed Merfolk", me);
        resolve();
        AssertJUnit.assertEquals("two other Merfolk", 302, pt(current(g)));
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.HEXPROOF));
        // sacrifice an Island: return another Merfolk
        lands("Island", 1, me);
        final int islands = (int) countNamed(me, ZoneType.Battlefield, "Island");
        final SpellAbility sa = ability(current(g), "Return another target Merfolk");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not itself", sa.canTarget(current(g)));
        final Card theirMerfolk = creature("Barbed Merfolk", opp);
        AssertJUnit.assertEquals("theirs: " + current(theirMerfolk).getController(), opp, current(theirMerfolk).getController());
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not an opponent's", sa.canTarget(current(theirMerfolk)));
        AssertJUnit.assertTrue("another of mine", sa.canTarget(current(m1)));
        activate(g, "Return another target Merfolk", m1);
        AssertJUnit.assertTrue("returned to hand", in(m1, ZoneType.Hand));
        AssertJUnit.assertEquals("sacrificed an Island", islands - 1, countNamed(me, ZoneType.Battlefield, "Island"));
        AssertJUnit.assertNotNull(m2);
    }

    @Test
    public void salvageSeeker() {
        newGame();
        final Card s = creature("Salvage Seeker", me);
        AssertJUnit.assertEquals(201, pt(current(s)));
        AssertJUnit.assertTrue(current(s).isArtifact() && current(s).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue("it can block a creature without flying",
                CombatUtil.canBlock(current(creature("Woolly Thoctar", opp)), current(s)));
        // when it dies you may pay {1}{H/U}: draw two
        for (final boolean pay : new boolean[] { true, false }) {
            newGame();
            lands("Island", 1, me);
            lands("Wastes", 1, me);
            final Card d = creature("Salvage Seeker", me);
            choices(me).payUnless = pay;
            choices(me).confirm = pay;
            kill(d);
            AssertJUnit.assertEquals(pay ? "drew two" : "declined", pay ? 2 : 0, count(me, ZoneType.Hand));
            AssertJUnit.assertEquals(pay ? 2 : 0, tapped(me));
            AssertJUnit.assertEquals("paid with mana", 20, me.getLife());
        }
        // paying the Phyrexian symbol with 2 life when there is no blue mana
        newGame();
        lands("Wastes", 2, me);
        final Card d2 = creature("Salvage Seeker", me);
        choices(me).payUnless = true;
        choices(me).confirm = true;
        kill(d2);
        AssertJUnit.assertEquals("drew two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("2 life", 18, me.getLife());
    }

    @Test
    public void samsonVanguardVeteran() {
        newGame();
        final Card s = creature("Samson Vanguard Veteran", me);
        AssertJUnit.assertEquals(203, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.HASTE));
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        current(s).tap(true, null, null);
        choices(me).modes.add("Tap target creature");
        choices(me).targets = List.of(theirs);
        current(s).untap();
        resolve();
        AssertJUnit.assertTrue("tapped their creature", current(theirs).isTapped());
        AssertJUnit.assertEquals(0, p1p1(current(elf)));
        current(s).tap(true, null, null);
        choices(me).modes.clear();
        choices(me).modes.add("Put a +1/+1 counter");
        choices(me).targets = List.of(elf);
        current(s).untap();
        resolve();
        AssertJUnit.assertEquals("a counter", 1, p1p1(current(elf)));
    }

    @Test
    public void savagebornHydra() {
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        lands("Wastes", 2, me);
        final Card h = hand("Savageborn Hydra", me);
        final SpellAbility spell = current(h).getFirstSpellAbility();
        spell.setXManaCostPaid(2);
        cast(h);
        final Card hydra = find(me, ZoneType.Battlefield, "Savageborn Hydra");
        AssertJUnit.assertEquals("X = 2", 2, p1p1(current(hydra)));
        AssertJUnit.assertEquals(202, pt(current(hydra)));
        AssertJUnit.assertTrue(current(hydra).hasKeyword(Keyword.DOUBLE_STRIKE));
        AssertJUnit.assertEquals(4, tapped(me));
        untapAll(me);
        activate(hydra, "Put a +1/+1 counter");
        AssertJUnit.assertEquals(3, p1p1(current(hydra)));
        AssertJUnit.assertEquals("1 and R/G", 2, tapped(me));
        playUntil(opp, PhaseType.MAIN1);
        untapAll(me);
        final SpellAbility sa = ability(current(hydra), "Put a +1/+1 counter");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("sorcery speed", sa.canPlay());
        // pays R/G with either colour
        newGame();
        lands("Mountain", 2, me);
        final Card h2 = creature("Savageborn Hydra", me);
        activate(h2, "Put a +1/+1 counter");
        AssertJUnit.assertEquals(1, p1p1(current(h2)));
    }

    @Test
    public void savaiThundermane() {
        newGame();
        lands("Wastes", 5, me);
        creature("Savai Thundermane", me);
        final Card cyc = hand("Banners Raised", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        activate(cyc, "Cycling");
        AssertJUnit.assertEquals("2 damage", 18, opp.getLife());
        AssertJUnit.assertEquals("2 life", 22, me.getLife());
        AssertJUnit.assertEquals("cycling 1 and the 2", 3, tapped(me));
        newGame();
        lands("Wastes", 5, me);
        creature("Savai Thundermane", me);
        final Card cyc2 = hand("Banners Raised", me);
        choices(me).confirm = false;
        choices(me).targets = List.of(opp);
        activate(cyc2, "Cycling");
        AssertJUnit.assertEquals("declined", 20, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
        // any target: a creature
        newGame();
        lands("Wastes", 5, me);
        creature("Savai Thundermane", me);
        final Card victim = creature("Arbor Elf", opp);
        final Card cyc3 = hand("Banners Raised", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(victim);
        activate(cyc3, "Cycling");
        AssertJUnit.assertTrue("killed", in(victim, ZoneType.Graveyard));
        AssertJUnit.assertEquals(22, me.getLife());
        // can't pay
        newGame();
        lands("Wastes", 2, me);
        creature("Savai Thundermane", me);
        final Card cyc4 = hand("Banners Raised", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        activate(cyc4, "Cycling");
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void seafoamSage() {
        newGame();
        final Card blue = creature("Augury Raven", me);
        final Card land = lands("Island", 1, me).get(0);
        land.setTapped(true);
        choices(me).targets = List.of(blue, land);
        final Card sage = enter("Seafoam Sage", me);
        AssertJUnit.assertEquals(101, pt(current(sage)));
        AssertJUnit.assertEquals("constellation: counter on the blue creature", 1, p1p1(current(blue)));
        AssertJUnit.assertFalse("the blue creature got a counter: untap the land", current(land).isTapped());
        // only once each turn
        land.setTapped(true);
        enter("Rebel Anthem", me);
        AssertJUnit.assertEquals("another enchantment: another counter", 2, p1p1(current(blue)));
        AssertJUnit.assertTrue("untap only once each turn", current(land).isTapped());
        // a creature that isn't blue
        newGame();
        final Card green = creature("Woolly Thoctar", me);
        final Card land2 = lands("Island", 1, me).get(0);
        land2.setTapped(true);
        choices(me).targets = List.of(green, land2);
        enter("Seafoam Sage", me);
        AssertJUnit.assertEquals(1, p1p1(current(green)));
        AssertJUnit.assertTrue("not blue: no untap", current(land2).isTapped());
        // an opponent's enchantment doesn't trigger
        final Card other = enter("Rebel Anthem", opp);
        AssertJUnit.assertEquals(1, p1p1(current(green)));
        AssertJUnit.assertNotNull(other);
    }

    private void stunLand(final String name, final String a, final String b) {
        newGame();
        final Card other = lands("Wastes", 1, me).get(0);
        final Card l = enter(name, me);
        AssertJUnit.assertEquals("a stun counter on a land I control", 1,
                current(l).getCounters(CounterEnumType.STUN) + current(other).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertTrue(a, current(l).getType().hasSubtype(a));
        AssertJUnit.assertTrue(b, current(l).getType().hasSubtype(b));
        newGame();
        final Card c = hand(name, me);
        hand("Ornithopter", opp);
        activate(c, "Look at target player", opp);
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
    }

    @Test
    public void seasideBeacon() {
        stunLand("Seaside Beacon", "Island", "Mountain");
    }

    @Test
    public void seersParlor() {
        opponentDrawLand("Seers Parlor", "U", "B");
    }

    @Test
    public void settledPrecipice() {
        opponentDrawLand("Settled Precipice", "R", "W");
    }

    @Test
    public void shroudedSquare() {
        opponentDrawLand("Shrouded Square", "W", "B");
    }

    @Test
    public void senateCourthouse() {
        newGame();
        final Card l = enter("Senate Courthouse", me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        newGame();
        final Card l2 = enter("Senate Courthouse", me);
        l2.setTapped(false);
        lands("Wastes", 1, me);
        mana(l2, "Add {W}{U}");
        AssertJUnit.assertEquals(1, pool(MagicColor.WHITE));
        AssertJUnit.assertEquals(1, pool(MagicColor.BLUE));
        AssertJUnit.assertEquals("paid 1", 1, tapped(me) - 1);
        // 4WU, T, sacrifice: each opponent skips their next combat phase, draw two
        newGame();
        final Card l3 = enter("Senate Courthouse", me);
        l3.setTapped(false);
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Wastes", 4, me);
        final Card theirs = creature("Arbor Elf", opp);
        activate(l3, "Each opponent skips");
        AssertJUnit.assertTrue("sacrificed", in(l3, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew two", 2, count(me, ZoneType.Hand));
        choices(opp).attackers = List.of(theirs);
        choices(me).blocks = java.util.Map.of();
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("their combat was skipped", 20, me.getLife());
        // without it they attack
        newGame();
        final Card theirs2 = creature("Arbor Elf", opp);
        choices(opp).attackers = List.of(theirs2);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("they hit me", 19, me.getLife());
        // only during my turn
        newGame();
        final Card l4 = enter("Senate Courthouse", me);
        l4.setTapped(false);
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Wastes", 4, me);
        playUntil(opp, PhaseType.MAIN1);
        final SpellAbility sa = ability(current(l4), "Each opponent skips");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse(sa.canPlay());
    }

    @Test
    public void shellUp() {
        newGame();
        lands("Forest", 1, me);
        final Card plain = creature("Arbor Elf", me);
        choices(me).targets = List.of(plain);
        final Card elf = creature("Seafoam Sage", me);
        final Card su = hand("Shell Up", me);
        AssertJUnit.assertTrue("flash", current(su).hasFlashSupertype());
        final SpellAbility spell = current(su).getFirstSpellAbility();
        spell.setActivatingPlayer(me);
        AssertJUnit.assertTrue("it can enchant any creature", spell.canTarget(current(elf)));
        AssertJUnit.assertTrue("an enchantment creature or not", spell.canTarget(current(plain)));
        choices(me).targets = null;
        cast(su, elf);
        final int counters = p1p1(current(elf));
        AssertJUnit.assertEquals("+0/+2", (1 + counters) * 100 + 3 + counters, pt(current(elf)));
        current(elf).setSickness(false);
        attack(me, null, elf);
        AssertJUnit.assertEquals("damage equal to toughness", 20 - (3 + counters), opp.getLife());
        // not only when toughness is greater: a 4/1 with +0/+2 is a 4/3 and assigns 3
        newGame();
        lands("Forest", 1, me);
        final Card skel = creature("Rot Farm Skeleton", me);
        skel.addType("Enchantment");
        resolve();
        cast(hand("Shell Up", me), skel);
        AssertJUnit.assertEquals(403, pt(current(skel)));
        attack(me, null, skel);
        AssertJUnit.assertEquals("3 damage, not 4", 17, opp.getLife());
    }

    @Test
    public void shriekhorn() {
        newGame();
        final Card h = enter("Shriekhorn", me);
        AssertJUnit.assertEquals(3, current(h).getCounters(CounterEnumType.CHARGE));
        for (int i = 1; i <= 3; i++) {
            untapAll(me);
            final int lib = count(opp, ZoneType.Library);
            activate(h, "mills two cards", opp);
            AssertJUnit.assertEquals("mills two", lib - 2, count(opp, ZoneType.Library));
            AssertJUnit.assertEquals(3 - i, current(h).getCounters(CounterEnumType.CHARGE));
        }
        untapAll(me);
        final SpellAbility sa = ability(current(h), "mills two cards");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("no counters left", sa.canPlay() && forge.ai.ComputerUtilCost.canPayCost(sa, me, false));
        // a player may be targeted: me
        newGame();
        final Card h2 = enter("Shriekhorn", me);
        final int lib2 = count(me, ZoneType.Library);
        activate(h2, "mills two cards", me);
        AssertJUnit.assertEquals(lib2 - 2, count(me, ZoneType.Library));
    }

    @Test
    public void shrineOfTheForsakenGods() {
        newGame();
        final Card s = enter("Shrine of the Forsaken Gods", me);
        lands("Wastes", 5, me);
        AssertJUnit.assertEquals("six lands: only C", 1, current(s).getManaAbilities().stream().filter(m -> m.canPlay()).count());
        mana(s, "Add {C}.");
        AssertJUnit.assertEquals(1, pool(MagicColor.COLORLESS));
        newGame();
        final Card s2 = enter("Shrine of the Forsaken Gods", me);
        lands("Wastes", 6, me);
        AssertJUnit.assertEquals("seven lands: both", 2, current(s2).getManaAbilities().stream().filter(m -> m.canPlay()).count());
        mana(s2, "Add {C}{C}");
        AssertJUnit.assertEquals(2, pool(MagicColor.COLORLESS));
        // can pay any spell, not only colourless ones
        newGame();
        final Card s3 = enter("Shrine of the Forsaken Gods", me);
        lands("Wastes", 6, me);
        final Card spell = hand("Skittering Invasion", me);
        lands("Wastes", 0, me);
        mana(s3, "Add {C}{C}");
        AssertJUnit.assertEquals(2, pool(MagicColor.COLORLESS));
        AssertJUnit.assertNotNull(spell);
    }

    @Test
    public void sierraLake() {
        newGame();
        countScry();
        final Card l = enter("Sierra Lake", me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        AssertJUnit.assertEquals("surveil 1", 100, scrying);
        AssertJUnit.assertTrue(produces(l).contains("U") && produces(l).contains("R"));
        newGame();
        final Card l2 = enter("Sierra Lake", me);
        l2.setTapped(false);
        countScry();
        lands("Swamp", 1, me);
        activate(l2, "Surveil 2");
        AssertJUnit.assertEquals("surveil 2", 200, scrying);
        AssertJUnit.assertTrue("sacrificed", in(l2, ZoneType.Graveyard));
    }

    @Test
    public void sigilOfTheCircle() {
        newGame();
        final Card s = enter("Sigil of the Circle", me);
        AssertJUnit.assertTrue("enters tapped", current(s).isTapped());
        AssertJUnit.assertTrue("hexproof", current(s).hasKeyword(Keyword.HEXPROOF));
        s.setTapped(false);
        mana(s, "Add two mana");
        AssertJUnit.assertEquals("two mana", 2, me.getManaPool().totalMana());
        int colours = 0;
        for (final byte c : new byte[] { MagicColor.WHITE, MagicColor.BLUE, MagicColor.BLACK, MagicColor.RED, MagicColor.GREEN }) {
            if (me.getManaPool().getAmountOfColor(c) > 0) {
                colours++;
                AssertJUnit.assertEquals("both of one colour", 2, me.getManaPool().getAmountOfColor(c));
            }
        }
        AssertJUnit.assertEquals("one colour", 1, colours);
    }

    @Test
    public void skeletonBall() {
        newGame();
        final Card b = creature("Skeleton Ball", me);
        AssertJUnit.assertEquals(606, pt(current(b)));
        AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertFalse("decayed: can't block", canBlock(current(b)));
        attack(me, null, b);
        AssertJUnit.assertEquals("hit for 6", 14, opp.getLife());
        AssertJUnit.assertTrue("sacrificed at end of combat", in(b, ZoneType.Graveyard));
        // three or more creatures died this turn: cast it from the graveyard at the end step
        final Card e1 = creature("Arbor Elf", me);
        final Card e2 = creature("Arbor Elf", me);
        kill(e1);
        kill(e2);
        lands("Swamp", 3, me);
        choices(me).confirm = true;
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("cast from the graveyard", 1, countNamed(me, ZoneType.Battlefield, "Skeleton Ball"));
        // only two died: no
        newGame();
        final Card b2 = creature("Skeleton Ball", me);
        attack(me, null, b2);
        final Card e3 = creature("Arbor Elf", me);
        kill(e3);
        lands("Swamp", 3, me);
        choices(me).confirm = true;
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("two died: stays", 0, countNamed(me, ZoneType.Battlefield, "Skeleton Ball"));
        AssertJUnit.assertTrue(in(b2, ZoneType.Graveyard));
    }

    @Test
    public void skitteringInvasion() {
        newGame();
        lands("Wastes", 6, me);
        final Card c = hand("Skittering Invasion", me);
        cast(c);
        AssertJUnit.assertEquals("three Spawn", 3, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(tokens(me).get(0)));
        AssertJUnit.assertTrue("rebound: exiled", in(c, ZoneType.Exile));
        final Card spawn = tokens(me).get(0);
        mana(spawn, "Add {C}");
        AssertJUnit.assertEquals("sacrifice for C", 1, pool(MagicColor.COLORLESS));
        AssertJUnit.assertEquals(2, tokens(me).size());
        choices(me).confirm = true;
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("cast again from exile at my next upkeep", 5, tokens(me).size());
    }

    @Test
    public void skophosReformed() {
        newGame();
        lands("Forest", 1, me);
        final Card s = creature("Skophos Reformed", me);
        AssertJUnit.assertEquals(102, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.VIGILANCE));
        cast(hand("Global Presence", me), s);
        AssertJUnit.assertEquals("heroic: a counter", 1, p1p1(current(s)));
        // a spell that doesn't target it
        lands("Forest", 1, me);
        final Card elf = creature("Arbor Elf", me);
        cast(hand("Global Presence", me), elf);
        AssertJUnit.assertEquals(1, p1p1(current(s)));
        // an opponent's spell that targets it
        lands("Forest", 1, opp);
        choices(opp).targets = List.of(s);
        cast(opp, hand("Global Presence", opp).getFirstSpellAbility(), targeting(s));
        AssertJUnit.assertEquals("not their spells", 1, p1p1(current(s)));
    }

    @Test
    public void slatediggerSpider() {
        newGame();
        final Card sp = creature("Slatedigger Spider", me);
        AssertJUnit.assertEquals(202, pt(current(sp)));
        final Card fodder = creature("Arbor Elf", me);
        library(me, "Swamp");
        choices(me).prefer = e -> e == fodder || named(e, "Swamp");
        activate(sp, "Search your library for a land card");
        AssertJUnit.assertTrue("sacrificed a creature", in(fodder, ZoneType.Graveyard) || count(me, ZoneType.Graveyard) == 1);
        AssertJUnit.assertEquals("land in hand", 1, countNamed(me, ZoneType.Hand, "Swamp"));
        AssertJUnit.assertTrue("tapped", current(sp).isTapped());
    }

    @Test
    public void slumBlock() {
        newGame();
        final Card l = enter("Slum Block", me);
        AssertJUnit.assertFalse("no land in my graveyard: untapped", current(l).isTapped());
        newGame();
        grave("Island", me);
        final Card l2 = enter("Slum Block", me);
        AssertJUnit.assertTrue("a land in my graveyard: tapped", current(l2).isTapped());
        newGame();
        grave("Island", opp);
        final Card l3 = enter("Slum Block", me);
        AssertJUnit.assertFalse("their graveyard doesn't count", current(l3).isTapped());
        // T, sacrifice: a Plains or Swamp card onto the battlefield, can't be countered
        newGame();
        final Card l4 = enter("Slum Block", me);
        library(me, "Island", "Plains", "Forest", "Swamp");
        choices(me).prefer = e -> named(e, "Island") || named(e, "Forest");
        activate(l4, "Search your library for a Plains or Swamp");
        AssertJUnit.assertTrue("sacrificed", in(l4, ZoneType.Graveyard));
        AssertJUnit.assertEquals("Island and Forest can't be found", 0,
                countNamed(me, ZoneType.Battlefield, "Island") + countNamed(me, ZoneType.Battlefield, "Forest"));
        for (final String land : new String[] { "Plains", "Swamp" }) {
            newGame();
            final Card sb = enter("Slum Block", me);
            library(me, "Island", "Plains", "Swamp", "Forest");
            choices(me).prefer = e -> named(e, land);
            activate(sb, "Search your library for a Plains or Swamp");
            AssertJUnit.assertEquals(land, 1, countNamed(me, ZoneType.Battlefield, land));
            AssertJUnit.assertFalse("untapped", find(me, ZoneType.Battlefield, land).isTapped());
        }
        newGame();
        final Card l5 = enter("Slum Block", me);
        library(me, "Plains");
        lands("Island", 1, opp);
        final Card stifle = hand("Stifle", opp);
        choices(me).prefer = e -> named(e, "Plains");
        final SpellAbility ab = ability(current(l5), "Search your library for a Plains or Swamp");
        put(me, ab, targeting());
        cast(opp, stifle.getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("Stifle resolved", in(stifle, ZoneType.Graveyard));
        AssertJUnit.assertEquals("the ability wasn't countered", 1, countNamed(me, ZoneType.Battlefield, "Plains"));
    }

    @Test
    public void smeltSoul() {
        newGame();
        lands("Mountain", 1, me);
        cast(hand("Smelt Soul", me));
        AssertJUnit.assertEquals("a Treasure", 1, countNamed(me, ZoneType.Battlefield, "Treasure Token"));
        AssertJUnit.assertEquals("paid with R", 20, me.getLife());
        AssertJUnit.assertEquals(1, tapped(me));
        newGame();
        cast(hand("Smelt Soul", me));
        AssertJUnit.assertEquals("or 2 life", 18, me.getLife());
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Treasure Token"));
    }

    @Test
    public void skyDiamond() {
        newGame();
        final Card land = lands("Wastes", 1, me).get(0);
        final Card d = enter("Sky Diamond", me);
        AssertJUnit.assertTrue("enters tapped", current(d).isTapped());
        AssertJUnit.assertTrue("indestructible", current(d).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertTrue("sacrificed the land", in(land, ZoneType.Graveyard));
        d.setTapped(false);
        mana(d, "Add {U}{U}");
        AssertJUnit.assertEquals("UU", 2, pool(MagicColor.BLUE));
        newGame();
        final Card d2 = enter("Sky Diamond", me);
        AssertJUnit.assertTrue("with no land to sacrifice it stays", in(d2, ZoneType.Battlefield));
    }

    @Test
    public void wingsOfThalmyda() {
        newGame();
        lands("Plains", 4, me);
        final Card elf = creature("Arbor Elf", me);
        final Card other = creature("Woolly Thoctar", me);
        final Card wings = hand("Wings of Thalmyda", me);
        cast(wings, elf);
        AssertJUnit.assertEquals("+4/+0", 501, pt(current(elf)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.FLYING));
        choices(me).confirm = true;
        choices(me).targets = List.of(other);
        kill(elf);
        AssertJUnit.assertTrue("the card is in the graveyard", in(wings, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a token copy attached to the other creature", 1,
                tokens(me).stream().filter(t -> named(t, "Wings of Thalmyda")).count());
        AssertJUnit.assertEquals(1004, pt(current(other)));
        AssertJUnit.assertTrue(current(other).hasKeyword(Keyword.FLYING));
        // the token doesn't copy itself
        final Card third = creature("Arbor Elf", me);
        choices(me).targets = List.of(third);
        kill(other);
        AssertJUnit.assertEquals("no token from a token", 0, tokens(me).stream().filter(t -> named(t, "Wings of Thalmyda")).count());
        AssertJUnit.assertEquals(101, pt(current(third)));
        // declined
        newGame();
        lands("Plains", 4, me);
        final Card elf2 = creature("Arbor Elf", me);
        final Card wings2 = hand("Wings of Thalmyda", me);
        cast(wings2, elf2);
        choices(me).confirm = false;
        kill(elf2);
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    /** Whether the ability's costs can be paid right now. */
    static final class ComputerUtilHelper {
        static boolean canPayCost(final SpellAbility sa, final Player p) {
            return forge.ai.ComputerUtilCost.canPayCost(sa, p, false);
        }
    }
}
