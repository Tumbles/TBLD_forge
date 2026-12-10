package forge.tbld;

import forge.ai.ComputerUtilMana;
import forge.card.MagicColor;
import forge.card.mana.ManaAtom;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.combat.CombatUtil;
import forge.game.cost.Cost;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.tbld.TbldEmblems;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Batch 32: the cards that were blocked, once Brett answered the questions about them (2026-12-03). Data fixes
 * (Zada, Indebted Spirit, Eater of Virtue, Bludgeon, Shadow Guildmage, Steelarm Outfitter), rulings (Smugglers
 * Passage adds C, Vessel Drone needs two cards, Ancestral Communion draws three in all, Nahiri equips at any time for
 * the equip cost), cards that needed a custom script, and the engine additions: gaining every ability of another card
 * (Chromejunky, Assimilator Slime), "whenever you extort" (Tithe Drinker), ninjutsu from exile (Higure), mana that
 * can't pay generic costs (Nyxflare), mana for an emblem's ability (Pillar of the Paruns), random targets (Curse of
 * Uncertainty) and the sacrificed creature's power after a counter (Primordial Embrace).
 */
public class TbldDeckCards32Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Ancestral Communion", "Assimilator Slime", "Bludgeon", "Cast Through Time", "Chromejunky",
            "Complex Sprawl", "Cruel Entertainment", "Curse of Uncertainty", "Eater of Virtue", "Elvish Eulogist", "Gorger Wurm",
            "Grand Library of Paliano", "Higure the Still Wind", "Indebted Spirit", "Nahiri Furious Lithomancer",
            "Nix", "Nyxflare", "Pillar of the Paruns", "Primordial Embrace", "Sacred Excavation", "Shadow Guildmage", "Sifara Sunborn",
            "Smugglers Passage", "Steelarm Outfitter", "Stomping Slabs", "Tainted Pact", "Thieving Sprite",
            "Tithe Drinker", "Turn of the Glass", "Vessel Drone", "Warpspeed", "Watertrap Weaver",
            "Zada Hedron Grinder");

    // ---------------------------------------------------------------- helpers

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private Card first(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).findFirst().orElse(null);
    }

    private SpellAbility top() {
        return game.getStack().peekAbility();
    }

    private boolean affordable(final SpellAbility sa, final Player p) {
        sa.setActivatingPlayer(p);
        return ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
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

    private SpellAbility face(final Card c, final Player p, final String faceName) {
        return current(c).getAllPossibleAbilities(p, false).stream()
                .filter(sa -> sa.isSpell() && sa.getCardState().getName().equals(faceName)).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no spell " + faceName));
    }

    private SpellAbility faceDown(final Card c) {
        return current(c).getSpellAbilities().stream().filter(SpellAbility::isCastFaceDown).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no shift spell"));
    }

    private SpellAbility faceUp(final Card c) {
        return current(c).getAllSpellAbilities().stream().filter(sa -> sa.hasParam("MorphUp")).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no shift face-up ability"));
    }

    // ---------------------------------------------------------------- data fixes

    @Test
    public void zadaHedronGrinder() {
        newGame();
        final Card zada = creature("Zada Hedron Grinder", me);
        AssertJUnit.assertTrue(zada.getType().isLegendary());
        final Card a = creature("Woolly Thoctar", me);
        final Card b = creature("Arbor Elf", me);
        final Card o = creature("Woolly Thoctar", opp);
        final int pa = a.getNetPower(), pb = b.getNetPower(), po = o.getNetPower();
        lands("Forest", 1, me);
        cast(hand("Giant Growth", me), zada);
        AssertJUnit.assertEquals("Zada +3", 6, current(zada).getNetPower());
        AssertJUnit.assertEquals("a copy for the Thoctar", pa + 3, current(a).getNetPower());
        AssertJUnit.assertEquals("a copy for the Elf", pb + 3, current(b).getNetPower());
        AssertJUnit.assertEquals("not the opponent's creature", po, current(o).getNetPower());

        // a sorcery that targets another creature isn't copied
        newGame();
        creature("Zada Hedron Grinder", me);
        final Card c = creature("Arbor Elf", me);
        final Card d = creature("Woolly Thoctar", me);
        final int pd = d.getNetPower();
        lands("Forest", 1, me);
        cast(hand("Giant Growth", me), c);
        AssertJUnit.assertEquals(pd, current(d).getNetPower());
    }

    @Test
    public void indebtedSpirit() {
        newGame();
        final Card host = creature("Woolly Thoctar", me);
        final int p = host.getNetPower();
        final Card s = hand("Indebted Spirit", me);
        AssertJUnit.assertTrue(s.getType().isEnchantment() && s.getType().isCreature());
        lands("Plains", 3, me);
        cast(me, alternative(s, SpellAbility::isBestow), targeting(host));
        AssertJUnit.assertEquals("+1/+1", p + 1, current(host).getNetPower());
        kill(host);
        AssertJUnit.assertEquals("the enchanted creature's afterlife", 1, tokens(me).size());
        AssertJUnit.assertTrue("the Spirit is a creature again", current(s).isCreature() && in(s, ZoneType.Battlefield));
        kill(s);
        AssertJUnit.assertEquals("its own afterlife", 2, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword("Flying"));
    }

    @Test
    public void eaterOfVirtue() {
        newGame();
        final Card eater = enter("Eater of Virtue", me);
        AssertJUnit.assertTrue(eater.getType().isLegendary());
        final Card orni = creature("Ornithopter", me);
        final Card wurm = creature("Gorger Wurm", me);
        final Card thoctar = creature("Woolly Thoctar", me);
        final Card blocker = creature("Arbor Elf", opp);
        lands("Wastes", 3, me);
        activate(eater, "Equip", orni);
        AssertJUnit.assertEquals("+2/+0", 2, current(orni).getNetPower());
        kill(orni);
        AssertJUnit.assertTrue("exiled when it dies", in(orni, ZoneType.Exile));
        activate(eater, "Equip", wurm);
        kill(wurm);
        AssertJUnit.assertTrue(in(wurm, ZoneType.Exile));
        AssertJUnit.assertFalse(current(thoctar).hasKeyword("Flying"));
        AssertJUnit.assertTrue(CombatUtil.canBlock(current(thoctar), current(blocker)));
        activate(eater, "Equip", thoctar);
        AssertJUnit.assertTrue("flying, from the exiled Ornithopter", current(thoctar).hasKeyword("Flying"));
        AssertJUnit.assertEquals(8, current(thoctar).getNetPower());
        AssertJUnit.assertFalse("indomitable, from the exiled Gorger Wurm",
                CombatUtil.canBlock(current(thoctar), current(blocker)));
    }

    @Test
    public void bludgeon() {
        newGame();
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Ornithopter", opp);
        final int p = mine.getNetPower();
        lands("Mountain", 2, me);
        cast(hand("Bludgeon", me), mine, theirs);
        AssertJUnit.assertEquals(p + 2, current(mine).getNetPower());
        AssertJUnit.assertTrue(current(mine).hasKeyword("Trample"));
        AssertJUnit.assertTrue("they fought", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, current(mine).getDamage());

        // up to one: no fight
        newGame();
        final Card m2 = creature("Arbor Elf", me);
        creature("Woolly Thoctar", opp);
        lands("Mountain", 2, me);
        cast(hand("Bludgeon", me), m2);
        AssertJUnit.assertEquals(3, current(m2).getNetPower());
        AssertJUnit.assertTrue(in(m2, ZoneType.Battlefield));
    }

    @Test
    public void shadowGuildmage() {
        newGame();
        final Card g = creature("Shadow Guildmage", me);
        AssertJUnit.assertEquals("{U/B}{U/B}", 2, g.getCMC());
        final Card t = creature("Woolly Thoctar", me);
        lands("Island", 4, me);
        activate(g, "When target creature", t);
        final int life = opp.getLife();
        attack(me, null, t);
        AssertJUnit.assertEquals("a token copy attacked too", 1, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar") - 1);
        AssertJUnit.assertEquals(life - 12, opp.getLife());

        newGame();
        final Card g2 = creature("Shadow Guildmage", me);
        lands("Swamp", 1, me);
        choices(me).confirm = true;
        final int lib = count(opp, ZoneType.Library);
        activate(g2, "reveals the top card", opp);
        AssertJUnit.assertEquals("milled three", lib - 3, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(3, count(opp, ZoneType.Graveyard));

        newGame();
        final Card g3 = creature("Shadow Guildmage", me);
        lands("Swamp", 1, me);
        choices(me).confirm = false;
        activate(g3, "reveals the top card", opp);
        AssertJUnit.assertEquals("may: not milled", 0, count(opp, ZoneType.Graveyard));
    }

    @Test
    public void steelarmOutfitter() {
        newGame();
        final Card t = creature("Woolly Thoctar", me);
        final int p = t.getNetPower();
        choices(me).modes.add("Arm");
        choices(me).targets = List.of(t);
        final Card s = enter("Steelarm Outfitter", me);
        AssertJUnit.assertEquals("2/2", 2, s.getNetPower());
        AssertJUnit.assertEquals(2, s.getNetToughness());
        AssertJUnit.assertEquals("armed: +1/+1", p + 1, current(t).getNetPower());
        AssertJUnit.assertEquals(1, current(t).getEquippedBy().size());

        newGame();
        final Card t2 = creature("Woolly Thoctar", me);
        final Card c1 = enter("Captains Cutlass", me);
        final Card c2 = enter("Captains Cutlass", me);
        choices(me).modes.add("Attach any number");
        choices(me).targets = List.of(t2);
        choices(me).confirm = true;
        enter("Steelarm Outfitter", me);
        AssertJUnit.assertEquals("both Equipment attached", 2, current(t2).getEquippedBy().size());
        AssertJUnit.assertTrue(current(c1).isAttachedToEntity() && current(c2).isAttachedToEntity());
    }

    // ---------------------------------------------------------------- rulings

    @Test
    public void smugglersPassage() {
        newGame();
        final Card p = enter("Smugglers Passage", me);
        mana(p, "Add");
        AssertJUnit.assertEquals("T: Add C", 1, me.getManaPool().getAmountOfColor((byte) ManaAtom.COLORLESS));

        newGame();
        final Card p2 = enter("Smugglers Passage", me);
        final Card elf = creature("Arbor Elf", me);
        final Card big = creature("Woolly Thoctar", me);
        final Card blocker = creature("Woolly Thoctar", opp);
        lands("Wastes", 3, me);
        final SpellAbility sa = ability(p2, "can't be blocked");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("power 2 or less only", sa.canTarget(big));
        activate(p2, "can't be blocked", elf);
        AssertJUnit.assertTrue("sacrificed", in(p2, ZoneType.Graveyard));
        AssertJUnit.assertFalse(CombatUtil.canBlock(current(elf), current(blocker)));
        AssertJUnit.assertTrue(CombatUtil.canBlock(current(big), current(blocker)));
        final int hand = count(me, ZoneType.Hand);
        attack(me, null, elf);
        AssertJUnit.assertEquals("drew two", hand + 2, count(me, ZoneType.Hand));
    }

    @Test
    public void vesselDrone() {
        newGame();
        final Card d = creature("Vessel Drone", me);
        AssertJUnit.assertTrue("devoid", d.getColor().isColorless());
        attack(me, null, d);
        AssertJUnit.assertEquals("ingest: two cards", 2, count(opp, ZoneType.Exile));
        choices(me).confirm = true;
        choices(me).payUnless = true;
        kill(d);
        AssertJUnit.assertEquals("two cards to their graveyard", 2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals("a Spawn", 1, tokens(me).size());

        // only one card in exile: nothing happens
        newGame();
        final Card d2 = creature("Vessel Drone", me);
        addCardToZone("Woolly Thoctar", opp, ZoneType.Exile);
        choices(me).confirm = true;
        choices(me).payUnless = true;
        kill(d2);
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void ancestralCommunion() {
        newGame();
        enter("Ancestral Communion", me);
        final int hand = count(me, ZoneType.Hand);
        me.drawCards(1);
        AssertJUnit.assertEquals("one becomes three", hand + 3, count(me, ZoneType.Hand));
        me.drawCards(2);
        AssertJUnit.assertEquals("two become three", hand + 6, count(me, ZoneType.Hand));
        final int oh = count(opp, ZoneType.Hand);
        opp.drawCards(1);
        AssertJUnit.assertEquals("only you", oh + 1, count(opp, ZoneType.Hand));
    }

    @Test
    public void nahiriFuriousLithomancer() {
        newGame();
        creature("Nahiri Furious Lithomancer", me);
        final Card t = creature("Woolly Thoctar", me);
        final int power = t.getNetPower();
        lands("Wastes", 2, me);
        final Card cutlass = hand("Captains Cutlass", me);
        AssertJUnit.assertTrue("flash speed", cutlass.getFirstSpellAbility().withFlash(cutlass, me));
        choices(me).confirm = true;
        choices(me).targets = List.of(t);
        final int hand = count(me, ZoneType.Hand);
        cast(cutlass);
        AssertJUnit.assertEquals("drew a card (the Cutlass left the hand)", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("equipped for its equip cost", current(cutlass).isAttachedToEntity());
        AssertJUnit.assertEquals(power + 2, current(t).getNetPower());
        AssertJUnit.assertEquals("the equip cost was paid", 0, me.getCardsIn(ZoneType.Battlefield).stream()
                .filter(c -> c.isLand() && !c.isTapped()).count());

        // no mana for the equip cost: not equipped
        newGame();
        creature("Nahiri Furious Lithomancer", me);
        final Card t2 = creature("Woolly Thoctar", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(t2);
        final Card c2 = enter("Captains Cutlass", me);
        AssertJUnit.assertFalse(current(c2).isAttachedToEntity());
    }

    // ---------------------------------------------------------------- cards that needed a custom script

    @Test
    public void warpspeed() {
        newGame();
        library(me, "Forest", "Ornithopter", "Arbor Elf");
        lands("Forest", 3, me);
        choices(me).confirm = true;
        choices(me).prefer = e -> named(e, "Arbor Elf") || named(e, "Forest");
        final int lib = count(me, ZoneType.Library);
        cast(hand("Warpspeed", me));
        AssertJUnit.assertEquals("the Elf is uploaded", 1, uploaded(me).size());
        AssertJUnit.assertTrue(named(uploaded(me).get(0), "Arbor Elf"));
        AssertJUnit.assertEquals("the uploaded Forest is in play", 4, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals(lib - 2, count(me, ZoneType.Library));
        final List<Card> library = new ArrayList<>(me.getCardsIn(ZoneType.Library));
        AssertJUnit.assertTrue("the rest on the bottom", named(library.get(library.size() - 1), "Ornithopter"));
        AssertJUnit.assertTrue(named(library.get(0), "Woolly Thoctar"));
    }

    @Test
    public void complexSprawl() {
        newGame();
        final Card land = enter("Complex Sprawl", me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        current(land).setTapped(false);
        mana(current(land), "Add W");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) ManaAtom.WHITE));

        newGame();
        final Card c = hand("Complex Sprawl", me);
        lands("Plains", 1, me);
        library(me, "Ornithopter", "Arbor Elf", "Forest", "Giant Growth");
        choices(me).prefer = e -> named(e, "Arbor Elf");
        final int lib = count(me, ZoneType.Library);
        cast(me, face(c, me, "Unbounded Inquiry"), null);
        AssertJUnit.assertEquals(1, uploaded(me).size());
        AssertJUnit.assertTrue(named(uploaded(me).get(0), "Arbor Elf"));
        AssertJUnit.assertEquals(lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertTrue("the rest on the bottom", named(me.getCardsIn(ZoneType.Library).get(0), "Woolly Thoctar"));
    }

    @Test
    public void elvishEulogist() {
        newGame();
        grave("Arbor Elf", me);
        grave("Greenweaver Druid", me);
        grave("Arbor Elf", opp);
        final Card e = creature("Elvish Eulogist", me);
        final int life = me.getLife();
        activate(e, "Gain 1 life");
        AssertJUnit.assertEquals("two Elves and itself", life + 3, me.getLife());

        newGame();
        grave("Arbor Elf", me);
        grave("Arbor Elf", me);
        final Card c = hand("Elvish Eulogist", me);
        lands("Wastes", 2, me);
        cast(me, faceDown(c), null);
        AssertJUnit.assertTrue(current(c).isFaceDown());
        final int life2 = me.getLife();
        current(c).setSickness(false);
        cast(me, faceUp(c), null);
        AssertJUnit.assertFalse("shift 0", current(c).isFaceDown());
        AssertJUnit.assertEquals("turned face up: two Elves", life2 + 2, me.getLife());
    }

    @Test
    public void sifaraSunborn() {
        newGame();
        creature("Sifara Sunborn", me);
        lands("Forest", 1, me);
        int hand = count(me, ZoneType.Hand);
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertEquals("an Elf, like Sifara: drew", hand + 1, count(me, ZoneType.Hand));
        hand = count(me, ZoneType.Hand);
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("a Thopter: no draw", hand, count(me, ZoneType.Hand));
        final Card angel = hand("Angel of Finality", me);
        lands("Wastes", 2, me);
        hand = count(me, ZoneType.Hand);
        cast(me, faceDown(angel), null);
        AssertJUnit.assertEquals("a face-down creature spell: drew", hand, count(me, ZoneType.Hand));
    }

    @Test
    public void grandLibraryOfPaliano() {
        newGame();
        choices(opp).votes.add(me);
        final int mine = count(me, ZoneType.Hand), theirs = count(opp, ZoneType.Hand);
        final Card lib = enter("Grand Library of Paliano", me);
        AssertJUnit.assertEquals("I was voted for and drew", mine + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(theirs, count(opp, ZoneType.Hand));
        choices(me).prefer = e -> e == opp;
        mana(current(lib), null);
        AssertJUnit.assertEquals("the chosen player adds the mana", 1, opp.getManaPool().totalMana());
        AssertJUnit.assertEquals(0, me.getManaPool().totalMana());

        newGame();
        choices(opp).votes.add(opp);
        final int theirs2 = count(opp, ZoneType.Hand);
        enter("Grand Library of Paliano", me);
        AssertJUnit.assertEquals("the opponent was voted for", theirs2 + 1, count(opp, ZoneType.Hand));
    }

    @Test
    public void stompingSlabs() {
        newGame();
        library(me, "Stomping Slabs");
        lands("Mountain", 2, me);
        final Card s = hand("Stomping Slabs", me);
        final int life = opp.getLife();
        final int hand = count(me, ZoneType.Hand);
        cast(s, opp);
        AssertJUnit.assertEquals("revealed a Stomping Slabs: 7 damage", life - 7, opp.getLife());
        AssertJUnit.assertEquals("no draw", hand - 1, count(me, ZoneType.Hand));
        final List<Card> lib = new ArrayList<>(me.getCardsIn(ZoneType.Library));
        AssertJUnit.assertEquals("itself on the bottom", current(s), lib.get(lib.size() - 1));
        AssertJUnit.assertEquals(12, lib.size());

        newGame();
        lands("Mountain", 2, me);
        final Card s2 = hand("Stomping Slabs", me);
        final int life2 = opp.getLife();
        final int hand2 = count(me, ZoneType.Hand);
        put(me, current(s2).getFirstSpellAbility(), targeting(opp));
        resolve();
        AssertJUnit.assertEquals("none revealed: no damage", life2, opp.getLife());
        AssertJUnit.assertEquals("drew instead", hand2, count(me, ZoneType.Hand));
        final List<Card> lib2 = new ArrayList<>(me.getCardsIn(ZoneType.Library));
        AssertJUnit.assertEquals(current(s2), lib2.get(lib2.size() - 1));
    }

    @Test
    public void castThroughTime() {
        newGame();
        enter("Cast Through Time", me);
        lands("Mountain", 2, me);
        final Card a = hand("Searing Touch", me);
        final Card b = hand("Searing Touch", me);
        cast(a, opp);
        AssertJUnit.assertTrue("the first sorcery from the hand has rebound", in(a, ZoneType.Exile));
        cast(b, opp);
        AssertJUnit.assertTrue("not the second", in(b, ZoneType.Graveyard));
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        final int life = opp.getLife();
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast again at the upkeep", in(a, ZoneType.Graveyard));
        AssertJUnit.assertTrue(opp.getLife() < life);
    }

    @Test
    public void turnOfTheGlass() {
        newGame();
        lands("Island", 2, me);
        lands("Mountain", 2, me);
        final Card a = hand("Searing Touch", me);
        cast(me, hand("Turn of the Glass", me).getFirstSpellAbility(), null);
        cast(a, opp);
        AssertJUnit.assertTrue("a sorcery cast afterward gains rebound", in(a, ZoneType.Exile));
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        final int life = opp.getLife();
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast again from exile at the upkeep", in(a, ZoneType.Graveyard));
        AssertJUnit.assertTrue("it dealt damage again", opp.getLife() < life);
    }

    @Test
    public void nix() {
        // no mana spent
        newGame();
        lands("Island", 1, me);
        final SpellAbility orni = put(opp, hand("Ornithopter", opp).getFirstSpellAbility(), null);
        choices(me).modes.add("no mana");
        cast(me, hand("Nix", me).getFirstSpellAbility(), targeting(top()));
        AssertJUnit.assertEquals("countered", 0, countNamed(opp, ZoneType.Battlefield, "Ornithopter"));

        // mana spent: mode one doesn't counter
        newGame();
        lands("Island", 1, me);
        lands("Plains", 3, opp);
        lands("Mountain", 3, opp);
        lands("Forest", 3, opp);
        put(opp, hand("Woolly Thoctar", opp).getFirstSpellAbility(), null);
        choices(me).modes.add("no mana");
        cast(me, hand("Nix", me).getFirstSpellAbility(), targeting(top()));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Battlefield, "Woolly Thoctar"));

        // mode two: three mana for mana value three isn't less
        newGame();
        lands("Island", 1, me);
        lands("Plains", 1, opp);
        lands("Mountain", 1, opp);
        lands("Forest", 1, opp);
        put(opp, hand("Woolly Thoctar", opp).getFirstSpellAbility(), null);
        choices(me).modes.add("less than");
        cast(me, hand("Nix", me).getFirstSpellAbility(), targeting(top()));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Battlefield, "Woolly Thoctar"));

        // mode two: cast for nothing, so less than its mana value
        newGame();
        lands("Island", 1, me);
        final SpellAbility free = hand("Woolly Thoctar", opp).getFirstSpellAbility();
        free.setPayCosts(new Cost("0", false));
        put(opp, free, null);
        choices(me).modes.add("less than");
        cast(me, hand("Nix", me).getFirstSpellAbility(), targeting(top()));
        AssertJUnit.assertEquals("countered", 0, countNamed(opp, ZoneType.Battlefield, "Woolly Thoctar"));
        AssertJUnit.assertNotNull(orni);
    }

    @Test
    public void watertrapWeaver() {
        newGame();
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Arbor Elf", opp);
        final Card c = creature("Ornithopter", opp);
        lands("Island", 4, me);
        choices(me).payUnless = true;
        choices(me).targets = List.of(a, b);
        final Card w = enter("Watertrap Weaver", me);
        AssertJUnit.assertEquals("paid twice: two counters", 2, p1p1(current(w)));
        AssertJUnit.assertTrue(current(a).isTapped() && current(b).isTapped());
        AssertJUnit.assertEquals(1, current(a).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertEquals(1, current(b).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertFalse(current(c).isTapped());

        newGame();
        final Card d = creature("Woolly Thoctar", opp);
        lands("Island", 4, me);
        choices(me).payUnless = false;
        choices(me).targets = List.of(d);
        final Card w2 = enter("Watertrap Weaver", me);
        AssertJUnit.assertEquals("not paid", 0, p1p1(current(w2)));
        AssertJUnit.assertFalse(current(d).isTapped());
    }

    @Test
    public void taintedPact() {
        newGame();
        library(me, "Ornithopter", "Arbor Elf");
        lands("Swamp", 2, me);
        choices(me).confirm = true;
        final int hand = count(me, ZoneType.Hand);
        cast(hand("Tainted Pact", me));
        AssertJUnit.assertEquals("until two Woolly Thoctars", 4, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("none to the hand", hand, count(me, ZoneType.Hand));

        newGame();
        library(me, "Ornithopter", "Arbor Elf");
        lands("Swamp", 2, me);
        choices(me).confirm = false;
        choices(me).prefer = e -> named(e, "Arbor Elf");
        final int hand2 = count(me, ZoneType.Hand);
        cast(hand("Tainted Pact", me));
        AssertJUnit.assertEquals("stopped: one card exiled, then to the hand", 0, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(hand2 + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
    }

    @Test
    public void thievingSprite() {
        newGame();
        final Card touch = hand("Searing Touch", opp);
        hand("Woolly Thoctar", opp);
        creature("Faerie Miscreant", me);
        choices(me).targets = List.of(opp);
        choices(me).prefer = e -> named(e, "Searing Touch");
        final Card s = enter("Thieving Sprite", me);
        AssertJUnit.assertTrue("exiled", in(touch, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
        lands("Island", 1, me);
        AssertJUnit.assertTrue("castable with any mana", current(touch).mayPlay(me).size() > 0);
        final int life = opp.getLife();
        cast(me, alternative(me, touch, sa -> sa.isSpell()), targeting(opp));
        AssertJUnit.assertTrue(opp.getLife() < life);
        AssertJUnit.assertTrue(in(s, ZoneType.Battlefield));

        // until it leaves play
        newGame();
        final Card t = hand("Woolly Thoctar", opp);
        choices(me).targets = List.of(opp);
        final Card s2 = enter("Thieving Sprite", me);
        AssertJUnit.assertTrue(in(t, ZoneType.Exile));
        kill(s2);
        AssertJUnit.assertTrue("back to its owner's hand", in(t, ZoneType.Hand));
    }

    @Test
    public void gorgerWurm() {
        newGame();
        creature("Arbor Elf", me);
        lands("Forest", 2, me);
        lands("Mountain", 2, me);
        final Card w = hand("Gorger Wurm", me);
        choices(me).confirm = true;
        choices(me).prefer = e -> named(e, "Arbor Elf");
        current(w).getFirstSpellAbility().setXManaCostPaid(2);
        cast(w);
        AssertJUnit.assertEquals("devoured one: 2, plus X = 2", 4, p1p1(current(w)));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        final Card small = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("indomitable", CombatUtil.canBlock(current(w), current(small)));
        AssertJUnit.assertTrue(CombatUtil.canBlock(current(w), current(big)));
    }

    // ---------------------------------------------------------------- engine work

    @Test
    public void assimilatorSlime() {
        newGame();
        final Card s = creature("Assimilator Slime", me);
        final Card druid = grave("Greenweaver Druid", opp);
        final Card orni = grave("Ornithopter", me);
        lands("Swamp", 6, me);
        AssertJUnit.assertTrue(current(s).getManaAbilities().isEmpty());
        activate(s, "Exile target creature card", druid);
        AssertJUnit.assertTrue(in(druid, ZoneType.Exile));
        AssertJUnit.assertEquals(1, p1p1(current(s)));
        AssertJUnit.assertTrue("green and black", current(s).getColor().hasGreen() && current(s).getColor().hasBlack());
        AssertJUnit.assertTrue("an Elf Shaman Ooze", current(s).getType().hasCreatureType("Elf")
                && current(s).getType().hasCreatureType("Shaman") && current(s).getType().hasCreatureType("Ooze"));
        AssertJUnit.assertFalse("the Druid's mana ability", current(s).getManaAbilities().isEmpty());
        activate(s, "Exile target creature card", orni);
        AssertJUnit.assertEquals(2, p1p1(current(s)));
        AssertJUnit.assertTrue("the Ornithopter's flying", current(s).hasKeyword("Flying"));
        AssertJUnit.assertTrue("and the Thopter type", current(s).getType().hasCreatureType("Thopter"));
        AssertJUnit.assertTrue("still green", current(s).getColor().hasGreen());
        AssertJUnit.assertFalse("a creature type, not artifact", current(s).isArtifact());

        // can't be activated at flash speed
        newGame();
        final Card s2 = creature("Assimilator Slime", me);
        grave("Ornithopter", me);
        lands("Swamp", 3, me);
        playUntil(me, PhaseType.COMBAT_BEGIN);
        final SpellAbility ab = ability(current(s2), "Exile target creature card");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertFalse(ab.canPlay());
    }

    @Test
    public void chromejunky() {
        newGame();
        final Card orni = creature("Ornithopter", opp);
        choices(me).targets = List.of(orni);
        final Card c = enter("Chromejunky", me);
        AssertJUnit.assertTrue(in(orni, ZoneType.Exile));
        AssertJUnit.assertTrue("the Ornithopter's flying", current(c).hasKeyword("Flying"));
        kill(c);
        AssertJUnit.assertTrue("returns when it leaves play", in(orni, ZoneType.Battlefield));

        // an activated ability
        newGame();
        final Card bauble = enter("Aetherwrought Bauble", opp);
        current(bauble).setTapped(true); // so its controller can't use it in response
        choices(me).targets = List.of(bauble);
        final Card c2 = enter("Chromejunky", me);
        AssertJUnit.assertTrue(in(bauble, ZoneType.Exile));
        current(c2).setSickness(false);
        final int hand = count(me, ZoneType.Hand);
        activate(c2, "You draw a card");
        AssertJUnit.assertTrue("sacrificed itself", in(c2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("and got E", 1, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue("the Bauble returns", in(bauble, ZoneType.Battlefield));
    }

    @Test
    public void higureTheStillWind() {
        newGame();
        final Card h = creature("Higure the Still Wind", me);
        final Card blocker = creature("Woolly Thoctar", opp);
        lands("Wastes", 2, me);
        activate(h, "Target Rogue", h);
        AssertJUnit.assertFalse("can't be blocked", CombatUtil.canBlock(current(h), current(blocker)));

        newGame();
        final Card h2 = creature("Higure the Still Wind", me);
        library(me, "Ninja of the Deep Hours");
        choices(me).confirm = true;
        choices(me).prefer = e -> named(e, "Ninja of the Deep Hours");
        choices(me).attackers = List.of(h2);
        playUntil(me, PhaseType.COMBAT_END);
        choices(me).attackers = List.of();
        final List<Card> exiled = new ArrayList<>(me.getCardsIn(ZoneType.Exile));
        AssertJUnit.assertEquals("one card exiled", 1, exiled.size());
        final Card ninja = exiled.get(0);
        AssertJUnit.assertTrue("face down", ninja.isFaceDown());
        AssertJUnit.assertEquals("Ninja of the Deep Hours", ninja.getState(forge.card.CardStateName.Original).getName());
        lands("Island", 2, me);
        cast(me, alternative(me, ninja, SpellAbility::isNinjutsu), null);
        AssertJUnit.assertTrue("ninjutsu from exile", in(ninja, ZoneType.Battlefield));
        AssertJUnit.assertFalse(current(ninja).isFaceDown());
        AssertJUnit.assertTrue("Higure returned", in(h2, ZoneType.Hand));
    }

    @Test
    public void titheDrinker() {
        newGame();
        creature("Tithe Drinker", me);
        lands("Plains", 1, me);
        choices(me).confirm = true;
        final int mine = me.getLife(), theirs = opp.getLife();
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("extorted", theirs - 1, opp.getLife());
        AssertJUnit.assertEquals(mine + 1, me.getLife());
        AssertJUnit.assertEquals("a Blood token", 1, tokens(me).stream().filter(c -> c.getType().hasSubtype("Blood")).count());

        newGame();
        creature("Tithe Drinker", me);
        lands("Plains", 1, me);
        choices(me).confirm = false;
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("didn't extort: no Blood", 0, tokens(me).size());
    }

    @Test
    public void nyxflare() {
        newGame();
        lands("Mountain", 2, me);
        cast(hand("Nyxflare", me));
        AssertJUnit.assertEquals("WUBRG", 5, me.getManaPool().totalMana());
        for (final byte c : MagicColor.WUBRG) {
            AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(c));
        }
        AssertJUnit.assertFalse("can't pay a generic cost", affordable(hand("Captains Cutlass", me).getFirstSpellAbility(), me));
        final Card t = creature("Arbor Elf", me);
        cast(hand("Giant Growth", me), t);
        AssertJUnit.assertEquals("pays a coloured cost", 4, current(t).getNetPower());
    }

    @Test
    public void pillarOfTheParuns() {
        newGame();
        lands("Pillar of the Paruns", 3, me);
        AssertJUnit.assertFalse("a monocoloured spell", affordable(hand("Searing Touch", me).getFirstSpellAbility(), me));
        AssertJUnit.assertTrue("a multicoloured spell", affordable(hand("Woolly Thoctar", me).getFirstSpellAbility(), me));
        final Card emblem = TbldEmblems.give(game, me, 0);
        final int hand = count(me, ZoneType.Hand);
        choices(me).prefer = e -> named(e, "Searing Touch");
        activate(emblem, "Draw two cards");
        AssertJUnit.assertEquals("Player One's {3} paid with the Pillars: drew two, exiled one", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> !c.isTapped()).count());
    }

    @Test
    public void primordialEmbrace() {
        newGame();
        final Card t = creature("Woolly Thoctar", me);
        final int p = t.getNetPower();
        lands("Forest", 5, me);
        choices(me).prefer = e -> named(e, "Woolly Thoctar");
        final int hand = count(me, ZoneType.Hand);
        cast(me, withOptionalCosts(hand("Primordial Embrace", me)), null);
        AssertJUnit.assertTrue(in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals("entwined: drew its power with the counter", hand + p + 1, count(me, ZoneType.Hand));

        newGame();
        final Card a = creature("Woolly Thoctar", me);
        final Card b = creature("Arbor Elf", me);
        lands("Forest", 2, me);
        choices(me).modes.add("Put a +1/+1 counter");
        cast(hand("Primordial Embrace", me));
        AssertJUnit.assertEquals(1, p1p1(current(a)));
        AssertJUnit.assertEquals(1, p1p1(current(b)));
    }

    @Test
    public void curseOfUncertainty() {
        newGame();
        creature("Woolly Thoctar", me);
        creature("Arbor Elf", me);
        creature("Ornithopter", opp);
        lands("Mountain", 4, me);
        final Card curse = hand("Curse of Uncertainty", me);
        cast(curse, opp);
        AssertJUnit.assertEquals(opp, current(curse).getEntityAttachedTo());
        lands("Mountain", 8, opp);
        int moved = 0;
        for (int i = 0; i < 8; i++) {
            put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(me));
            final Object target = top().getTargets().getTargetEntities().iterator().next();
            AssertJUnit.assertNotNull("still has a target", target);
            if (target != me) {
                moved++;
            }
            resolve();
        }
        AssertJUnit.assertTrue("the targets are chosen at random: " + moved, moved > 0);

        // I'm not enchanted: my targets stay
        lands("Mountain", 1, me);
        put(me, hand("Searing Touch", me).getFirstSpellAbility(), targeting(opp));
        AssertJUnit.assertEquals(opp, top().getTargets().getTargetEntities().iterator().next());
        resolve();
    }

    @Test
    public void sacredExcavation() {
        newGame();
        lands("Island", 4, me);
        final Card a = grave("Ambitions Cost", me);
        final Card b = grave("Astral Slide", me);
        final Card c = grave("Alpha Myr", me);
        final Card d = grave("Aetherspec Goggles", me);
        final Card plain = grave("Woolly Thoctar", me);
        final Card theirs = grave("Astral Slide", opp);
        final Card spell = hand("Sacred Excavation", me);
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue("typecycling counts", sa.canTarget(c));
        AssertJUnit.assertFalse("a card without cycling", sa.canTarget(plain));
        AssertJUnit.assertFalse("from your graveyard only", sa.canTarget(theirs));
        AssertJUnit.assertEquals("up to four", 4, sa.getMaxTargets());
        AssertJUnit.assertEquals(0, sa.getMinTargets());
        cast(spell, a, b, c, d);
        for (final Card x : List.of(a, b, c, d)) {
            AssertJUnit.assertTrue(x + " returned", in(x, ZoneType.Hand));
        }
        AssertJUnit.assertTrue(in(plain, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(theirs, ZoneType.Graveyard));
    }

    @Test(timeOut = 120000)
    public void cruelEntertainment() {
        newGame();
        lands("Swamp", 3, me);
        cast(hand("Cruel Entertainment", me), me, opp);
        AssertJUnit.assertFalse(opp.isControlled());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("I control the second player during their next turn", me, opp.getControllingPlayer());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("only that turn", opp.isControlled());
        AssertJUnit.assertEquals("the second player controls me during my next turn", opp, me.getControllingPlayer());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse(me.isControlled());
    }
}
