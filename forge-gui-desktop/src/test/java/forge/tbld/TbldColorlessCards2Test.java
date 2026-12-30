package forge.tbld;

import forge.card.MagicColor;
import forge.card.mana.ManaAtom;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Colourless TBLD cards, second batch: each card's abilities played in an engine game and checked against its text. */
public class TbldColorlessCards2Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Frontier Bivouac", "Fungal Reaches", "Ghost Ark", "Ghoulcallers Bell", "Gilded Lotus", "Gilt-Leaf Palace",
            "Goblin Charbelcher", "Gold Myr", "Goldvein Pick", "Golgari Rot Farm", "Gruul Turf", "Guild Globe",
            "Hall of Tagsin", "Heap Doll", "Hedron Archive", "Hexplate Golem", "Idol of Oblivion", "Iron Myr",
            "Isochron Scepter", "Izzet Boilerworks", "Jungle Basin", "Jungle Shrine", "Karoo", "Lantern of Insight",
            "Leaden Myr", "Manifold Key", "Mycosynth Golem", "Myr Enforcer", "Myr Propagator", "Myr Retriever",
            "Myr Scrapling", "Myr Superion", "Nephalia Academy", "Ornithopter", "Orzhov Basilica", "Perilous Vault",
            "Perpetual Timepiece", "Prismatic Lens", "Rakdos Carnarium", "Roadside Reliquary", "Selesnya Sanctuary",
            "Sol Talisman", "Soulstone Sanctuary", "Soultether Golem", "Sundial of the Infinite", "Tarnished Citadel",
            "Temple Bell", "Thespians Stage", "Tower of Fortunes", "Urtet Remnant of Memnarch", "Victory Chimes",
            "Witchs Oven", "Zuran Orb");

    private static final byte COLORLESS = (byte) ManaAtom.COLORLESS;
    private static final byte WHITE = (byte) ManaAtom.WHITE;
    private static final byte BLUE = (byte) ManaAtom.BLUE;
    private static final byte BLACK = (byte) ManaAtom.BLACK;
    private static final byte RED = (byte) ManaAtom.RED;
    private static final byte GREEN = (byte) ManaAtom.GREEN;

    private List<Card> swamps(final int n) {
        return lands("Swamp", n, me);
    }

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static Predicate<GameEntity> called(final String name) {
        return e -> named(e, name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private int pool(final Player p, final byte color) {
        return p.getManaPool().getAmountOfColor(color);
    }

    private long tappedLands(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && current(c).isTapped()).count();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private boolean canPay(final SpellAbility sa) {
        sa.setActivatingPlayer(me);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false);
    }

    private boolean canPlay(final SpellAbility sa) {
        sa.setActivatingPlayer(sa.getHostCard().getController());
        return sa.canPlay();
    }

    private static boolean canTarget(final SpellAbility sa, final Player p, final forge.game.GameObject target) {
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    private static String produced(final Card c, final String text) {
        return c.getManaAbilities().stream().filter(m -> m.getDescription().contains(text)).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no mana ability " + text)).getManaPart().getOrigProduced();
    }

    private void tapFor(final Card c, final String text) {
        current(c).setTapped(false);
        mana(c, text);
    }

    /** The opponent's Stone Rain at the land with this many lands to spare for ward: true if it was stopped. */
    private boolean wardStops(final Card land, final int spare) {
        opp.getCardsIn(ZoneType.Battlefield).forEach(c -> c.setTapped(true));
        lands("Mountain", 3 + spare, opp);
        choices(opp).payUnless = true;
        put(opp, hand("Stone Rain", opp).getFirstSpellAbility(), targeting(current(land)));
        resolve();
        return in(land, ZoneType.Battlefield);
    }

    /** Puts the land into play with one Swamp to return; the Swamp must come back to the hand. */
    private Card bounceLand(final String name) {
        newGame();
        final Card swamp = swamps(1).get(0);
        choices(me).prefer = called("Swamp");
        final Card land = enter(name, me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertTrue("the Swamp returned to hand", in(swamp, ZoneType.Hand));
        AssertJUnit.assertTrue("not the new land", in(land, ZoneType.Battlefield));
        land.setTapped(false);
        return land;
    }

    /** A bounce land: it adds both colours, and returns a land when it enters. */
    private void bounce(final String name, final byte a, final byte b) {
        final Card land = bounceLand(name);
        mana(land, "Add");
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, pool(me, a));
        AssertJUnit.assertEquals(1, pool(me, b));
    }

    /** A Myr of this colour: costs one less with metalcraft, and gives every Myr I control "T: Add" that colour. */
    private void colourMyr(final String name, final byte colour) {
        newGame();
        final Card myr = hand(name, me);
        swamps(1);
        lands("Ornithopter", 2, me);
        AssertJUnit.assertFalse("two artifacts: costs 2", canPay(myr.getFirstSpellAbility()));
        lands("Ornithopter", 1, me);
        AssertJUnit.assertTrue("three artifacts: costs 1", canPay(myr.getFirstSpellAbility()));
        cast(myr);
        AssertJUnit.assertTrue(in(myr, ZoneType.Battlefield));
        AssertJUnit.assertEquals("paid 1", 1, tappedLands(me));
        AssertJUnit.assertEquals(101, pt(current(myr)));
        current(myr).setSickness(false);
        final Card mine = creature("Myr Enforcer", me);
        final Card theirs = creature("Myr Enforcer", opp);
        final Card elf = creature("Arbor Elf", me);
        // the grant applies only while this is tapped
        AssertJUnit.assertTrue("untapped: my Myr lacks it", current(mine).getManaAbilities().isEmpty());
        mana(current(myr), "Add");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, pool(me, colour));
        // Every Myr I control has it, an opponent's Myr and my other creatures have not
        AssertJUnit.assertEquals("tapped: my Myr has it", 1, current(mine).getManaAbilities().size());
        AssertJUnit.assertTrue("their Myr has not", current(theirs).getManaAbilities().isEmpty());
        AssertJUnit.assertTrue("a non-Myr has not", current(elf).getManaAbilities().isEmpty());
    }

    @Test
    public void frontierBivouac() {
        newGame();
        library(me, "Ornithopter", "Brass Squire");
        choices(me).prefer = called("Brass Squire");
        final Card land = enter("Frontier Bivouac", me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("scan: the chosen card is exiled", 1, countNamed(me, ZoneType.Exile, "Brass Squire"));
        AssertJUnit.assertEquals("the other stays on top", "Ornithopter", me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("Combo U R G", produced(current(land), "Add"));
        tapFor(land, "Add");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, pool(me, BLUE) + pool(me, RED) + pool(me, GREEN));
    }

    @Test
    public void fungalReaches() {
        newGame();
        swamps(1);
        final Card reaches = enter("Fungal Reaches", me);
        AssertJUnit.assertEquals("Combo R G", produced(current(reaches), "Remove X"));
        mana(reaches, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        me.getManaPool().clearPool(false);
        current(reaches).setTapped(false);
        activate(reaches, "Put a storage counter");
        AssertJUnit.assertEquals(1, current(reaches).getCounters(CounterEnumType.STORAGE));
        AssertJUnit.assertEquals("paid 1 with the Swamp", 2, tappedLands(me));
        me.getManaPool().clearPool(false);
        current(reaches).setTapped(false);
        current(reaches).addCounterInternal(CounterEnumType.STORAGE, 2, me, false, null, null);
        manaX(reaches, "Remove X", 3);
        AssertJUnit.assertEquals("three mana", 3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("R and/or G only", 3, pool(me, RED) + pool(me, GREEN));
        AssertJUnit.assertEquals("removed three", 0, current(reaches).getCounters(CounterEnumType.STORAGE));
        newGame();
        swamps(2);
        final Card cycled = hand("Fungal Reaches", me);
        activate(cycled, "Cycling");
        AssertJUnit.assertTrue(in(cycled, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tappedLands(me));
    }

    private void manaX(final Card c, final String text, final int x) {
        final SpellAbility sa = current(c).getManaAbilities().stream().filter(m -> m.getDescription().contains(text)).findFirst().get();
        sa.setActivatingPlayer(c.getController());
        sa.setXManaCostPaid(x);
        AssertJUnit.assertTrue("could not play " + sa, forge.ai.ComputerUtil.playNoStack(c.getController(), sa, game, true));
        resolve();
    }

    @Test
    public void ghostArk() {
        newGame();
        final Card ark = enter("Ghost Ark", me);
        AssertJUnit.assertFalse("a Vehicle is not a creature until crewed", current(ark).isCreature());
        AssertJUnit.assertTrue(current(ark).hasKeyword(Keyword.FLYING));
        final Card thoctar = creature("Woolly Thoctar", me);
        final Card dead = grave("Ornithopter", me);
        final Card dead2 = grave("Ornithopter", me);
        final Card theirs = grave("Ornithopter", opp);
        final Card plain = grave("Woolly Thoctar", me);
        activate(ark, "Crew");
        AssertJUnit.assertTrue("crewed by the 6-power creature", current(ark).isCreature());
        AssertJUnit.assertTrue(current(thoctar).isTapped());
        AssertJUnit.assertEquals(303, pt(current(ark)));
        AssertJUnit.assertTrue("my artifact creature card has unearth", current(dead).hasKeyword("Unearth:3"));
        AssertJUnit.assertTrue(current(dead2).hasKeyword("Unearth:3"));
        AssertJUnit.assertFalse("not the opponent's", current(theirs).hasKeyword("Unearth:3"));
        AssertJUnit.assertFalse("not a creature card that isn't an artifact", current(plain).hasKeyword("Unearth:3"));
        swamps(3);
        cast(me, alternative(dead, sa -> sa.isKeyword(Keyword.UNEARTH)), null);
        AssertJUnit.assertTrue("unearthed", in(dead, ZoneType.Battlefield));
        AssertJUnit.assertEquals("unearth 3", 3, tappedLands(me));
        AssertJUnit.assertTrue(current(dead).hasKeyword(Keyword.HASTE));
        // Until end of turn
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("the gift ended", current(dead2).hasKeyword("Unearth:3"));
    }

    @Test
    public void ghoulcallersBell() {
        newGame();
        final Card bell = enter("Ghoulcallers Bell", me);
        final int mine = count(me, ZoneType.Library);
        final int theirs = count(opp, ZoneType.Library);
        activate(bell, "Each player mills");
        AssertJUnit.assertEquals(mine - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(theirs - 1, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(bell).isTapped());
        AssertJUnit.assertTrue("no sacrifice ability", current(bell).getAllSpellAbilities().stream()
                .noneMatch(sa -> sa.getPayCosts() != null && sa.getPayCosts().hasSpecificCostType(forge.game.cost.CostSacrifice.class)));
    }

    @Test
    public void gildedLotus() {
        newGame();
        final Card lotus = enter("Gilded Lotus", me);
        mana(lotus, "three mana");
        AssertJUnit.assertEquals(3, me.getManaPool().totalMana());
        int colours = 0;
        for (final byte b : MagicColor.WUBRG) {
            colours += pool(me, b) > 0 ? 1 : 0;
        }
        AssertJUnit.assertEquals("all of one colour", 1, colours);
        AssertJUnit.assertEquals("no colourless", 0, pool(me, COLORLESS));
    }

    @Test
    public void giltLeafPalace() {
        newGame();
        AssertJUnit.assertEquals("Combo B G", produced(hand("Gilt-Leaf Palace", me), "Add"));
        // No Elf: enters tapped
        final Card tapped = enter("Gilt-Leaf Palace", me);
        AssertJUnit.assertTrue("no Elf to behold", current(tapped).isTapped());
        newGame();
        creature("Arbor Elf", me);
        choices(me).payUnless = true;
        final Card untapped = enter("Gilt-Leaf Palace", me);
        AssertJUnit.assertFalse("beheld an Elf I control", current(untapped).isTapped());
        newGame();
        hand("Arbor Elf", me);
        choices(me).payUnless = true;
        final Card byHand = enter("Gilt-Leaf Palace", me);
        AssertJUnit.assertFalse("revealed an Elf card", current(byHand).isTapped());
        newGame();
        creature("Arbor Elf", me);
        choices(me).payUnless = false;
        final Card declined = enter("Gilt-Leaf Palace", me);
        AssertJUnit.assertTrue("declined", current(declined).isTapped());
        newGame();
        creature("Ornithopter", me);
        hand("Ornithopter", me);
        choices(me).payUnless = true;
        final Card none = enter("Gilt-Leaf Palace", me);
        AssertJUnit.assertTrue("no Elf", current(none).isTapped());
        tapFor(none, "Add");
        AssertJUnit.assertEquals(1, pool(me, BLACK) + pool(me, GREEN));
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
    }

    /** Plays the Charbelcher with the revealed cards on top; returns the damage it dealt to the opponent. */
    private int belch(final String... top) {
        newGame();
        swamps(3);
        final Card belcher = enter("Goblin Charbelcher", me);
        library(me, top);
        final int life = opp.getLife();
        final List<Card> before = new ArrayList<>(me.getCardsIn(ZoneType.Library));
        int revealed = 0;
        while (!before.get(revealed++).isLand()) {
            // count the cards down to the first land
        }
        activate(belcher, "Reveal cards", opp);
        AssertJUnit.assertTrue(current(belcher).isTapped());
        AssertJUnit.assertEquals("paid 3", 3, tappedLands(me));
        final List<Card> lib = new ArrayList<>(me.getCardsIn(ZoneType.Library));
        AssertJUnit.assertEquals("the revealed cards went to the bottom of the library", before.size(), lib.size());
        AssertJUnit.assertEquals("the next card is on top", before.get(revealed).getName(), lib.get(0).getName());
        final List<String> bottom = new ArrayList<>();
        for (int i = lib.size() - revealed; i < lib.size(); i++) {
            bottom.add(lib.get(i).getName());
        }
        final List<String> expected = new ArrayList<>();
        for (int i = 0; i < revealed; i++) {
            expected.add(before.get(i).getName());
        }
        bottom.sort(null);
        expected.sort(null);
        AssertJUnit.assertEquals(expected, bottom);
        return life - opp.getLife();
    }

    @Test
    public void goblinCharbelcher() {
        // The top of the library is the last name: two nonlands, then a Mountain
        AssertJUnit.assertEquals("two nonland cards, a Mountain: double", 4, belch("Mountain", "Ornithopter", "Ornithopter"));
        AssertJUnit.assertEquals("two nonland cards, a Swamp", 2, belch("Swamp", "Ornithopter", "Ornithopter"));
        AssertJUnit.assertEquals("a land first: nothing", 0, belch("Ornithopter", "Mountain"));
        AssertJUnit.assertEquals("three nonland cards, a Mountain", 6, belch("Mountain", "Ornithopter", "Alloy Myr", "Ornithopter"));
        // Any target: a creature
        newGame();
        swamps(3);
        final Card belcher = enter("Goblin Charbelcher", me);
        final Card thoctar = creature("Woolly Thoctar", opp);
        library(me, "Swamp", "Ornithopter", "Ornithopter", "Ornithopter", "Ornithopter");
        activate(belcher, "Reveal cards", thoctar);
        AssertJUnit.assertEquals("4 damage to the creature", 4, current(thoctar).getDamage() + (in(thoctar, ZoneType.Graveyard) ? 4 : 0));
    }

    @Test
    public void goldMyr() {
        colourMyr("Gold Myr", WHITE);
    }

    @Test
    public void ironMyr() {
        colourMyr("Iron Myr", RED);
    }

    @Test
    public void leadenMyr() {
        colourMyr("Leaden Myr", BLACK);
    }

    @Test
    public void goldveinPick() {
        newGame();
        swamps(2);
        final Card pick = hand("Goldvein Pick", me);
        cast(pick);
        final Card elf = creature("Arbor Elf", me);
        activate(pick, "Equip", elf);
        AssertJUnit.assertEquals("equipped", elf, current(pick).getEquipping());
        AssertJUnit.assertEquals("paid 1 + 1", 2, tappedLands(me));
        AssertJUnit.assertEquals("+1/+1", 202, pt(current(elf)));
        final int life = opp.getLife();
        attack(me, null, elf);
        AssertJUnit.assertEquals(life - 2, opp.getLife());
        AssertJUnit.assertEquals("a Treasure", 1, tokens(me).stream().filter(t -> t.getType().hasSubtype("Treasure")).count());
        // Blocked: no damage to a player, no Treasure
        newGame();
        final Card pick2 = enter("Goldvein Pick", me);
        final Card elf2 = creature("Arbor Elf", me);
        lands("Swamp", 1, me);
        activate(pick2, "Equip", elf2);
        final Card blocker = creature("Ornithopter", opp);
        attack(me, Map.of(blocker, elf2), elf2);
        AssertJUnit.assertEquals("no Treasure", 0, tokens(me).size());
    }

    @Test
    public void golgariRotFarm() {
        bounce("Golgari Rot Farm", BLACK, GREEN);
    }

    @Test
    public void gruulTurf() {
        bounce("Gruul Turf", RED, GREEN);
    }

    @Test
    public void izzetBoilerworks() {
        bounce("Izzet Boilerworks", BLUE, RED);
    }

    @Test
    public void orzhovBasilica() {
        bounce("Orzhov Basilica", WHITE, BLACK);
    }

    @Test
    public void rakdosCarnarium() {
        bounce("Rakdos Carnarium", BLACK, RED);
    }

    @Test
    public void selesnyaSanctuary() {
        bounce("Selesnya Sanctuary", GREEN, WHITE);
    }

    @Test
    public void jungleBasin() {
        final Card land = bounceLand("Jungle Basin");
        mana(land, "Add");
        AssertJUnit.assertEquals("GG", 2, pool(me, GREEN));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        AssertJUnit.assertTrue("ward 2: stopped with one spare land", wardStops(land, 1));
        AssertJUnit.assertFalse("two spare lands: it resolves", wardStops(land, 2));
    }

    @Test
    public void karoo() {
        final Card land = bounceLand("Karoo");
        mana(land, "Add");
        AssertJUnit.assertEquals("WW", 2, pool(me, WHITE));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        AssertJUnit.assertTrue("ward 2: stopped with one spare land", wardStops(land, 1));
        AssertJUnit.assertFalse("two spare lands: it resolves", wardStops(land, 2));
    }

    @Test
    public void guildGlobe() {
        newGame();
        swamps(4);
        final Card globe = hand("Guild Globe", me);
        cast(globe);
        AssertJUnit.assertEquals("paid 2", 2, tappedLands(me));
        AssertJUnit.assertEquals("enters: draw a card", 1, count(me, ZoneType.Hand));
        mana(current(globe), "two mana of different");
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        int colours = 0;
        for (final byte b : MagicColor.WUBRG) {
            colours += pool(me, b) > 0 ? 1 : 0;
        }
        AssertJUnit.assertEquals("two different colours", 2, colours);
        AssertJUnit.assertTrue("sacrificed", in(globe, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 2 more", 4, tappedLands(me));
    }

    @Test
    public void hallOfTagsin() {
        newGame();
        swamps(4);
        final Card hall = enter("Hall of Tagsin", me);
        AssertJUnit.assertFalse("enters untapped", current(hall).isTapped());
        mana(hall, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        me.getManaPool().clearPool(false);
        current(hall).setTapped(false);
        mana(hall, "any color");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("paid 1", 1, tappedLands(me) - 1);
        me.getManaPool().clearPool(false);
        untapAll(me);
        activate(hall, "Powerstone");
        final List<Card> stones = tokens(me);
        AssertJUnit.assertEquals(1, stones.size());
        AssertJUnit.assertTrue("a Powerstone", stones.get(0).getName().contains("Powerstone"));
        AssertJUnit.assertTrue("an artifact", stones.get(0).isArtifact());
        AssertJUnit.assertTrue("tapped", current(stones.get(0)).isTapped());
        AssertJUnit.assertEquals("paid 3", 3, tappedLands(me) - 1);
    }

    @Test
    public void heapDoll() {
        newGame();
        final Card doll = creature("Heap Doll", me);
        final Card mine = grave("Ornithopter", me);
        final Card theirs = grave("Alchemists Vial", opp);
        activate(doll, "Exile target card", theirs);
        AssertJUnit.assertTrue("sacrificed", in(doll, ZoneType.Graveyard));
        AssertJUnit.assertTrue("exiled the card in their graveyard", in(theirs, ZoneType.Exile));
        AssertJUnit.assertTrue(in(mine, ZoneType.Graveyard));
        newGame();
        final Card doll2 = creature("Heap Doll", me);
        final Card mine2 = grave("Ornithopter", me);
        activate(doll2, "Exile target card", mine2);
        AssertJUnit.assertTrue("any graveyard", in(mine2, ZoneType.Exile));
        AssertJUnit.assertEquals(101, pt(creature("Heap Doll", me)));
    }

    @Test
    public void hedronArchive() {
        newGame();
        swamps(2);
        final Card archive = enter("Hedron Archive", me);
        mana(archive, "Add");
        AssertJUnit.assertEquals("CC", 2, pool(me, COLORLESS));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        current(archive).setTapped(false);
        activate(archive, "Draw two cards");
        AssertJUnit.assertEquals(2, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(archive, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 2", 2, tappedLands(me));
    }

    @Test
    public void hexplateGolem() {
        newGame();
        final Card golem = hand("Hexplate Golem", me);
        swamps(5);
        lands("Ornithopter", 7, me);
        AssertJUnit.assertFalse("seven artifacts: costs 6", canPay(golem.getFirstSpellAbility()));
        lands("Ornithopter", 1, me);
        AssertJUnit.assertTrue("eight artifacts: costs 5", canPay(golem.getFirstSpellAbility()));
        cast(golem);
        AssertJUnit.assertTrue(in(golem, ZoneType.Battlefield));
        AssertJUnit.assertEquals(5, tappedLands(me));
        AssertJUnit.assertEquals(808, pt(current(golem)));
        // Artifact landcycling 2
        newGame();
        swamps(2);
        final Card cycled = hand("Hexplate Golem", me);
        library(me, "Swamp", "Ornithopter");
        final Card artifactLand = me.getCardsIn(ZoneType.Library).get(1);
        AssertJUnit.assertEquals("Swamp", artifactLand.getName());
        artifactLand.addType("Artifact");
        resolve();
        choices(me).prefer = called("Swamp");
        activate(cycled, "landcycling");
        AssertJUnit.assertTrue("discarded", in(cycled, ZoneType.Graveyard));
        AssertJUnit.assertTrue("found the artifact land", in(artifactLand, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tappedLands(me));
        // A land that isn't an artifact is not found
        newGame();
        swamps(2);
        final Card cycled2 = hand("Hexplate Golem", me);
        library(me, "Swamp");
        final Card plain = me.getCardsIn(ZoneType.Library).get(0);
        choices(me).prefer = called("Swamp");
        activate(cycled2, "landcycling");
        AssertJUnit.assertTrue("a plain land is not found", in(plain, ZoneType.Library));
    }

    @Test
    public void idolOfOblivion() {
        newGame();
        swamps(3);
        final Card idol = enter("Idol of Oblivion", me);
        final Card propagator = creature("Myr Propagator", me);
        AssertJUnit.assertFalse("no token created this turn", canPlay(ability(current(idol), "Draw a card")));
        activate(propagator, "Create a token");
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue("a token was created this turn", canPlay(ability(current(idol), "Draw a card")));
        final int hand = count(me, ZoneType.Hand);
        activate(idol, "Draw a card");
        AssertJUnit.assertEquals(hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(current(idol).isTapped());
        // 8, T, sacrifice: a 10/10
        newGame();
        swamps(8);
        final Card idol2 = enter("Idol of Oblivion", me);
        activate(idol2, "10/10");
        AssertJUnit.assertTrue("sacrificed", in(idol2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(8, tappedLands(me));
        final List<Card> tokens = tokens(me);
        AssertJUnit.assertEquals(1, tokens.size());
        AssertJUnit.assertEquals(1010, pt(tokens.get(0)));
        AssertJUnit.assertTrue("an Eldrazi", tokens.get(0).getType().hasSubtype("Eldrazi"));
        AssertJUnit.assertTrue("colourless", tokens.get(0).getColor().isColorless());
    }

    @Test
    public void isochronScepter() {
        newGame();
        swamps(4);
        final Card touch = hand("Searing Touch", me);
        choices(me).confirm = true;
        final Card scepter = enter("Isochron Scepter", me);
        AssertJUnit.assertTrue("exiled the flash sorcery card with mana value 1", in(touch, ZoneType.Exile));
        choices(me).targets = List.of(opp);
        final int life = opp.getLife();
        activate(scepter, "copy the exiled card");
        AssertJUnit.assertEquals("cast the copy for free: 2 damage", life - 2, opp.getLife());
        AssertJUnit.assertEquals("paid only 2", 2, tappedLands(me));
        AssertJUnit.assertTrue("the original stays exiled", in(touch, ZoneType.Exile));
        AssertJUnit.assertTrue(current(scepter).isTapped());
        current(scepter).setTapped(false);
        activate(scepter, "copy the exiled card");
        AssertJUnit.assertEquals("again", life - 4, opp.getLife());
        // Mana value 3 is too much
        newGame();
        final Card volley = hand("Brimstone Volley", me);
        choices(me).confirm = true;
        enter("Isochron Scepter", me);
        AssertJUnit.assertTrue("not mana value 3", in(volley, ZoneType.Hand));
        // A sorcery without flash is not exiled
        newGame();
        final Card crime = hand("Ravens Crime", me);
        choices(me).confirm = true;
        enter("Isochron Scepter", me);
        AssertJUnit.assertTrue("not a sorcery without flash", in(crime, ZoneType.Hand));
        // Declining the imprint
        newGame();
        final Card touch2 = hand("Searing Touch", me);
        choices(me).confirm = false;
        enter("Isochron Scepter", me);
        AssertJUnit.assertTrue("declined", in(touch2, ZoneType.Hand));
        // A card in an opponent's hand is not exiled
        newGame();
        final Card theirs = hand("Searing Touch", opp);
        choices(me).confirm = true;
        enter("Isochron Scepter", me);
        AssertJUnit.assertTrue(in(theirs, ZoneType.Hand));
    }

    @Test
    public void jungleShrine() {
        newGame();
        library(me, "Ornithopter", "Brass Squire");
        choices(me).prefer = called("Brass Squire");
        final Card land = enter("Jungle Shrine", me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("scan: the chosen card is exiled", 1, countNamed(me, ZoneType.Exile, "Brass Squire"));
        AssertJUnit.assertEquals("the other stays on top", "Ornithopter", me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("Combo R G W", produced(current(land), "Add"));
        tapFor(land, "Add");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, pool(me, RED) + pool(me, GREEN) + pool(me, WHITE));
    }

    @Test
    public void lanternOfInsight() {
        newGame();
        AssertJUnit.assertFalse("without the Lantern the top card is hidden", me.getCardsIn(ZoneType.Library).get(0).mayPlayerLook(opp));
        final Card lantern = enter("Lantern of Insight", me);
        resolve();
        AssertJUnit.assertTrue("my top card is revealed to the opponent", me.getCardsIn(ZoneType.Library).get(0).mayPlayerLook(opp));
        AssertJUnit.assertTrue("their top card is revealed to me", opp.getCardsIn(ZoneType.Library).get(0).mayPlayerLook(me));
        AssertJUnit.assertFalse("only the top card", me.getCardsIn(ZoneType.Library).get(1).mayPlayerLook(opp));
        final String[] names = {"Ornithopter", "Alloy Myr", "Brass Squire", "Arbor Elf", "Swamp", "Mountain", "Island",
            "Forest", "Plains", "Gold Myr"};
        library(opp, names);
        final List<String> before = new ArrayList<>();
        for (final Card c : opp.getCardsIn(ZoneType.Library)) {
            before.add(c.getName());
        }
        activate(lantern, "shuffles", opp);
        AssertJUnit.assertTrue("sacrificed", in(lantern, ZoneType.Graveyard));
        final List<String> after = new ArrayList<>();
        for (final Card c : opp.getCardsIn(ZoneType.Library)) {
            after.add(c.getName());
        }
        AssertJUnit.assertEquals(before.size(), after.size());
        AssertJUnit.assertFalse("the opponent's library was shuffled", before.equals(after));
        AssertJUnit.assertFalse("no longer revealed", me.getCardsIn(ZoneType.Library).get(0).mayPlayerLook(opp));
    }

    @Test
    public void manifoldKey() {
        newGame();
        swamps(5);
        final Card key = enter("Manifold Key", me);
        final Card vial = enter("Alchemists Vial", me);
        vial.setTapped(true);
        AssertJUnit.assertFalse("another artifact", canTarget(ability(current(key), "Untap another"), me, key));
        activate(key, "Untap another", vial);
        AssertJUnit.assertFalse(current(vial).isTapped());
        AssertJUnit.assertTrue(current(key).isTapped());
        AssertJUnit.assertEquals("paid 1", 1, tappedLands(me));
        current(key).setTapped(false);
        final Card elf = creature("Arbor Elf", me);
        final Card other = creature("Arbor Elf", me);
        final Card blocker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue(forge.game.combat.CombatUtil.canBlock(elf, blocker));
        activate(key, "be blocked this turn", elf);
        AssertJUnit.assertEquals("paid 3 more", 4, tappedLands(me));
        AssertJUnit.assertFalse("can't be blocked", forge.game.combat.CombatUtil.canBlock(elf, blocker));
        AssertJUnit.assertTrue("only that creature", forge.game.combat.CombatUtil.canBlock(other, blocker));
        playUntil(opp, PhaseType.MAIN1);
        current(blocker).setTapped(false);
        AssertJUnit.assertTrue("this turn only", forge.game.combat.CombatUtil.canBlock(elf, blocker));
    }

    @Test
    public void mycosynthGolem() {
        newGame();
        final Card golem = hand("Mycosynth Golem", me);
        swamps(5);
        lands("Ornithopter", 5, me);
        AssertJUnit.assertFalse("five artifacts: costs 6", canPay(golem.getFirstSpellAbility()));
        lands("Ornithopter", 1, me);
        AssertJUnit.assertTrue("six artifacts: costs 5", canPay(golem.getFirstSpellAbility()));
        cast(golem);
        AssertJUnit.assertEquals(5, tappedLands(me));
        AssertJUnit.assertEquals(405, pt(current(golem)));
        // Artifact creature spells I cast have affinity for artifacts: Darksteel Juggernaut (5) costs 4 with the Golem
        newGame();
        creature("Mycosynth Golem", me);
        swamps(3);
        final Card tooDear = hand("Darksteel Juggernaut", me);
        tooDear.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertFalse("three lands can't pay 4", forge.ai.ComputerUtil.handlePlayingSpellAbility(me, tooDear.getFirstSpellAbility(), null));
        newGame();
        creature("Mycosynth Golem", me);
        swamps(4);
        final Card jugg = hand("Darksteel Juggernaut", me);
        cast(jugg);
        AssertJUnit.assertTrue(in(jugg, ZoneType.Battlefield));
        AssertJUnit.assertEquals("cost 5, 1 less for the Golem", 4, tappedLands(me));
        // Not for the opponent
        newGame();
        creature("Mycosynth Golem", me);
        lands("Mountain", 4, opp);
        lands("Ornithopter", 1, opp);
        final Card theirs = hand("Darksteel Juggernaut", opp);
        theirs.getFirstSpellAbility().setActivatingPlayer(opp);
        AssertJUnit.assertFalse("no discount for the opponent", forge.ai.ComputerUtil.handlePlayingSpellAbility(opp, theirs.getFirstSpellAbility(), null));
    }

    @Test
    public void myrEnforcer() {
        newGame();
        final Card enforcer = hand("Myr Enforcer", me);
        swamps(4);
        lands("Ornithopter", 2, me);
        AssertJUnit.assertFalse("two artifacts: costs 5", canPay(enforcer.getFirstSpellAbility()));
        lands("Ornithopter", 1, me);
        AssertJUnit.assertTrue("three artifacts: costs 4", canPay(enforcer.getFirstSpellAbility()));
        cast(enforcer);
        AssertJUnit.assertEquals(4, tappedLands(me));
        AssertJUnit.assertEquals(404, pt(current(enforcer)));
    }

    @Test
    public void myrPropagator() {
        newGame();
        swamps(3);
        final Card prop = creature("Myr Propagator", me);
        activate(prop, "Create a token");
        AssertJUnit.assertEquals("paid 3", 3, tappedLands(me));
        AssertJUnit.assertTrue(current(prop).isTapped());
        final List<Card> tokens = tokens(me);
        AssertJUnit.assertEquals(1, tokens.size());
        AssertJUnit.assertEquals("a copy of the Propagator", "Myr Propagator", tokens.get(0).getName());
        AssertJUnit.assertEquals(101, pt(tokens.get(0)));
        AssertJUnit.assertTrue(tokens.get(0).isArtifact());
        AssertJUnit.assertTrue(tokens.get(0).getType().hasSubtype("Myr"));
    }

    @Test
    public void myrRetriever() {
        newGame();
        final Card retriever = creature("Myr Retriever", me);
        final Card vial = grave("Alchemists Vial", me);
        final Card theirs = grave("Alchemists Vial", opp);
        final Card thoctar = grave("Woolly Thoctar", me);
        choices(me).targets = List.of(current(theirs), current(thoctar), current(vial));
        kill(retriever);
        AssertJUnit.assertTrue("died", in(retriever, ZoneType.Graveyard));
        AssertJUnit.assertTrue("returned my artifact card", in(vial, ZoneType.Hand));
        AssertJUnit.assertTrue("not the opponent's", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not a card that isn't an artifact", in(thoctar, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        // Another artifact card: not itself, and nothing else to return
        newGame();
        final Card r2 = creature("Myr Retriever", me);
        final Card thoctar2 = grave("Woolly Thoctar", me);
        choices(me).targets = List.of(current(thoctar2), current(r2));
        kill(r2);
        AssertJUnit.assertTrue("nothing to return: it stays", in(r2, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(thoctar2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
    }

    @Test
    public void myrScrapling() {
        newGame();
        final Card scrapling = creature("Myr Scrapling", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        activate(scrapling, "Arm target creature", theirs);
        AssertJUnit.assertTrue("sacrificed", in(scrapling, ZoneType.Graveyard));
        final Card armed = current(theirs);
        AssertJUnit.assertEquals("armed: an Equipment token attached", 1, armed.getEquippedBy().size());
        final Card weapon = armed.getEquippedBy().iterator().next();
        AssertJUnit.assertTrue("colourless Equipment token with equip 2",
                weapon.isToken() && weapon.getType().hasSubtype("Equipment") && weapon.getColor().isColorless());
        AssertJUnit.assertEquals("equipped creature gets +1/+1: 6/4 -> 7/5", 705, pt(armed));
    }

    @Test
    public void myrSuperion() {
        newGame();
        final Card superion = hand("Myr Superion", me);
        swamps(2);
        AssertJUnit.assertFalse("lands can't pay for it", canPay(superion.getFirstSpellAbility()));
        creature("Alloy Myr", me);
        AssertJUnit.assertFalse("one creature's mana is not enough, and lands can't help", canPay(superion.getFirstSpellAbility()));
        final Card squire = creature("Brass Squire", me);
        AssertJUnit.assertTrue("two creatures' mana", canPay(superion.getFirstSpellAbility()));
        cast(superion);
        AssertJUnit.assertTrue(in(superion, ZoneType.Battlefield));
        AssertJUnit.assertEquals("paid with the creatures", 0, tappedLands(me));
        AssertJUnit.assertTrue(current(squire).isTapped());
        AssertJUnit.assertEquals(506, pt(current(superion)));
    }

    @Test
    public void nephaliaAcademy() {
        newGame();
        final Card academy = enter("Nephalia Academy", me);
        mana(academy, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        // An opponent's discard effect: put the cards on top of the library instead
        final Card a = hand("Ornithopter", me);
        final Card b = hand("Alloy Myr", me);
        lands("Mountain", 2, opp);
        lands("Swamp", 1, opp);
        final int life = me.getLife();
        choices(me).replace = true;
        cast(opp, hand("Blightning", opp).getFirstSpellAbility(), targeting(me));
        AssertJUnit.assertEquals(life - 3, me.getLife());
        AssertJUnit.assertEquals("hand empty", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("not in the graveyard", 0, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(a, ZoneType.Library));
        AssertJUnit.assertTrue(in(b, ZoneType.Library));
        AssertJUnit.assertEquals("on top", 2, me.getCardsIn(ZoneType.Library).stream()
                .limit(2).filter(c -> c.getName().equals("Ornithopter") || c.getName().equals("Alloy Myr")).count());
        // Declined: the graveyard
        newGame();
        enter("Nephalia Academy", me);
        final Card c = hand("Ornithopter", me);
        final Card d = hand("Alloy Myr", me);
        lands("Mountain", 2, opp);
        lands("Swamp", 1, opp);
        choices(me).replace = false;
        cast(opp, hand("Blightning", opp).getFirstSpellAbility(), targeting(me));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(d, ZoneType.Graveyard));
        // Discarding for my own cost is not an opponent's effect
        newGame();
        swamps(2);
        enter("Nephalia Academy", me);
        choices(me).replace = true;
        final Card cycled = hand("Fungal Reaches", me);
        activate(cycled, "Cycling");
        AssertJUnit.assertTrue("my own discard goes to the graveyard", in(cycled, ZoneType.Graveyard));
        // Not for the opponent's cards
        newGame();
        enter("Nephalia Academy", me);
        lands("Mountain", 2, me);
        lands("Swamp", 1, me);
        final Card e = hand("Ornithopter", opp);
        final Card f = hand("Alloy Myr", opp);
        choices(opp).replace = true;
        cast(me, hand("Blightning", me).getFirstSpellAbility(), targeting(opp));
        AssertJUnit.assertTrue("the opponent's cards go to their graveyard", in(e, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(f, ZoneType.Graveyard));
    }

    @Test
    public void ornithopter() {
        newGame();
        final Card orni = creature("Ornithopter", me);
        AssertJUnit.assertEquals(2, pt(current(orni)));
        AssertJUnit.assertTrue(current(orni).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(orni).isArtifact());
        AssertJUnit.assertEquals(0, current(orni).getManaCost().getCMC());
        final Card blocker = creature("Arbor Elf", opp);
        AssertJUnit.assertFalse("a creature without flying or reach can't block it", forge.game.combat.CombatUtil.canBlock(orni, blocker));
    }

    @Test
    public void perilousVault() {
        newGame();
        swamps(5);
        final Card vault = enter("Perilous Vault", me);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card orni = enter("Ornithopter", opp);
        final Card theirLand = lands("Mountain", 1, opp).get(0);
        activate(vault, "Exile all nonland permanents");
        AssertJUnit.assertTrue("exiled itself as a cost", in(vault, ZoneType.Exile));
        AssertJUnit.assertTrue(in(mine, ZoneType.Exile));
        AssertJUnit.assertTrue(in(theirs, ZoneType.Exile));
        AssertJUnit.assertTrue(in(orni, ZoneType.Exile));
        AssertJUnit.assertTrue("lands stay", in(theirLand, ZoneType.Battlefield));
        AssertJUnit.assertEquals(5, countNamed(me, ZoneType.Battlefield, "Swamp"));
        AssertJUnit.assertEquals("paid 5", 5, tappedLands(me));
    }

    @Test
    public void perpetualTimepiece() {
        newGame();
        swamps(2);
        final Card piece = enter("Perpetual Timepiece", me);
        final int lib = count(me, ZoneType.Library);
        activate(piece, "Mill two cards");
        AssertJUnit.assertEquals(lib - 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("I milled, not the opponent", 10, count(opp, ZoneType.Library));
        AssertJUnit.assertTrue(current(piece).isTapped());
        final Card vial = grave("Alchemists Vial", me);
        final Card orni = grave("Ornithopter", me);
        final Card theirs = grave("Alloy Myr", opp);
        AssertJUnit.assertFalse("only my graveyard", canTarget(ability(current(piece), "Shuffle any number"), me, theirs));
        activate(piece, "Shuffle any number", vial, orni);
        AssertJUnit.assertTrue("exiled as a cost", in(piece, ZoneType.Exile));
        AssertJUnit.assertTrue(in(vial, ZoneType.Library));
        AssertJUnit.assertTrue(in(orni, ZoneType.Library));
        AssertJUnit.assertEquals("the milled cards stay", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 2", 2, tappedLands(me));
        // Any number: none
        newGame();
        swamps(2);
        final Card piece2 = enter("Perpetual Timepiece", me);
        final Card keep = grave("Ornithopter", me);
        activate(piece2, "Shuffle any number");
        AssertJUnit.assertTrue("exiled", in(piece2, ZoneType.Exile));
        AssertJUnit.assertTrue("no targets: the card stays", in(keep, ZoneType.Graveyard));
    }

    @Test
    public void prismaticLens() {
        newGame();
        swamps(1);
        final Card lens = enter("Prismatic Lens", me);
        mana(lens, "Add {C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        me.getManaPool().clearPool(false);
        current(lens).setTapped(false);
        mana(lens, "any color");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("paid 1", 1, tappedLands(me));
    }

    @Test
    public void roadsideReliquary() {
        // Nothing, an artifact, an enchantment, both
        AssertJUnit.assertEquals(0, reliquary(false, false));
        AssertJUnit.assertEquals(1, reliquary(true, false));
        AssertJUnit.assertEquals(1, reliquary(false, true));
        AssertJUnit.assertEquals(2, reliquary(true, true));
    }

    /** Cards drawn by the Reliquary's second ability with and without an artifact and an enchantment. */
    private int reliquary(final boolean artifact, final boolean enchantment) {
        newGame();
        swamps(2);
        final Card rel = enter("Roadside Reliquary", me);
        mana(rel, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        me.getManaPool().clearPool(false);
        current(rel).setTapped(false);
        if (artifact) {
            enter("Alchemists Vial", me);
        }
        if (enchantment) {
            enter("Aggressive Mining", me);
        }
        final int hand = count(me, ZoneType.Hand);
        activate(rel, "Draw a card if");
        AssertJUnit.assertTrue("sacrificed", in(rel, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 2", 2, tappedLands(me));
        return count(me, ZoneType.Hand) - hand;
    }

    @Test
    public void solTalisman() {
        newGame();
        final Card sol = hand("Sol Talisman", me);
        AssertJUnit.assertFalse("it has no mana cost", canPlay(sol.getFirstSpellAbility()));
        swamps(1);
        cast(me, alternative(sol, sa -> sa.getDescription().startsWith("Suspend")), null);
        AssertJUnit.assertTrue("exiled", in(sol, ZoneType.Exile));
        AssertJUnit.assertEquals("suspend 3: three time counters", 3, current(sol).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("paid 1", 1, tappedLands(me));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("not at their upkeep", 3, current(sol).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(2, current(sol).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(1, current(sol).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast when the last counter is removed", in(sol, ZoneType.Battlefield));
        mana(current(sol), "Add");
        AssertJUnit.assertEquals("CC", 2, pool(me, COLORLESS));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
    }

    @Test
    public void soulstoneSanctuary() {
        newGame();
        swamps(4);
        final Card land = enter("Soulstone Sanctuary", me);
        mana(land, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        me.getManaPool().clearPool(false);
        current(land).setTapped(false);
        AssertJUnit.assertFalse("a land until animated", current(land).isCreature());
        activate(land, "becomes a 3/3");
        AssertJUnit.assertEquals("paid 4", 4, tappedLands(me) - 0);
        AssertJUnit.assertTrue(current(land).isCreature());
        AssertJUnit.assertTrue("still a land", current(land).isLand());
        AssertJUnit.assertEquals(303, pt(current(land)));
        AssertJUnit.assertTrue(current(land).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue("all creature types", current(land).getType().hasCreatureType("Goblin"));
        AssertJUnit.assertTrue(current(land).getType().hasCreatureType("Elf"));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("it stays a creature", current(land).isCreature());
        AssertJUnit.assertEquals(303, pt(current(land)));
    }

    @Test
    public void soultetherGolem() {
        newGame();
        swamps(1);
        final Card golem = hand("Soultether Golem", me);
        cast(golem);
        AssertJUnit.assertEquals(303, pt(current(golem)));
        AssertJUnit.assertEquals("vanishing 1", 1, current(golem).getCounters(CounterEnumType.TIME));
        enter("Arbor Elf", me);
        AssertJUnit.assertEquals("another creature of mine entered", 2, current(golem).getCounters(CounterEnumType.TIME));
        enter("Arbor Elf", opp);
        AssertJUnit.assertEquals("an opponent's creature did not count", 2, current(golem).getCounters(CounterEnumType.TIME));
        enter("Ornithopter", me);
        AssertJUnit.assertEquals(3, current(golem).getCounters(CounterEnumType.TIME));
        // Vanishing: a counter off at each of my upkeeps, sacrificed when the last goes
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("not at their upkeep", 3, current(golem).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(2, current(golem).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(1, current(golem).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertTrue(in(golem, ZoneType.Battlefield));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("sacrificed when the last counter was removed", in(golem, ZoneType.Graveyard));
    }

    @Test
    public void sundialOfTheInfinite() {
        newGame();
        swamps(2);
        final Card sundial = enter("Sundial of the Infinite", me);
        final Card elf = creature("Arbor Elf", me);
        elf.setDamage(1);
        AssertJUnit.assertTrue(canPlay(ability(current(sundial), "End the turn")));
        final int turn = game.getPhaseHandler().getTurn();
        activate(sundial, "End the turn");
        AssertJUnit.assertEquals("paid 1", 1, tappedLands(me));
        AssertJUnit.assertTrue(current(sundial).isTapped());
        AssertJUnit.assertNotSame("the turn ended: no longer in main 1", PhaseType.MAIN1, game.getPhaseHandler().getPhase());
        AssertJUnit.assertTrue(game.getPhaseHandler().getTurn() == turn);
        AssertJUnit.assertEquals("damage wore off", 0, current(elf).getDamage());
        // Only during my turn
        playUntil(opp, PhaseType.MAIN1);
        untapAll(me);
        AssertJUnit.assertFalse("not on their turn", canPlay(ability(current(sundial), "End the turn")));
    }

    @Test
    public void tarnishedCitadel() {
        newGame();
        final Card citadel = enter("Tarnished Citadel", me);
        final int life = me.getLife();
        mana(citadel, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        AssertJUnit.assertEquals("no damage for colourless", life, me.getLife());
        me.getManaPool().clearPool(false);
        current(citadel).setTapped(false);
        mana(citadel, "any color");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("any colour: 3 damage to me", life - 3, me.getLife());
        AssertJUnit.assertEquals("a colour, not colourless", 0, pool(me, COLORLESS));
    }

    @Test
    public void templeBell() {
        newGame();
        final Card bell = enter("Temple Bell", me);
        activate(bell, "Each player draws a card");
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
        AssertJUnit.assertTrue(current(bell).isTapped());
    }

    @Test
    public void thespiansStage() {
        newGame();
        swamps(2);
        final Card stage = enter("Thespians Stage", me);
        final Card citadel = enter("Tarnished Citadel", me);
        final Card orni = enter("Ornithopter", me);
        mana(stage, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        me.getManaPool().clearPool(false);
        current(stage).setTapped(false);
        final SpellAbility copy = ability(current(stage), "becomes a copy");
        AssertJUnit.assertFalse("a land only", canTarget(copy, me, orni));
        AssertJUnit.assertTrue(canTarget(copy, me, current(citadel)));
        activate(stage, "becomes a copy", citadel);
        AssertJUnit.assertEquals("a copy of the land", "Tarnished Citadel", current(stage).getName());
        AssertJUnit.assertEquals("paid 2", 2, tappedLands(me) - 1);
        AssertJUnit.assertTrue("with its abilities", current(stage).getManaAbilities().stream()
                .anyMatch(m -> m.getDescription().contains("any color")));
        AssertJUnit.assertTrue("and the copy ability", current(stage).getAllSpellAbilities().stream()
                .anyMatch(sa -> sa.getDescription().contains("becomes a copy")));
    }

    @Test
    public void towerOfFortunes() {
        newGame();
        swamps(8);
        final Card tower = enter("Tower of Fortunes", me);
        activate(tower, "Draw four cards");
        AssertJUnit.assertEquals(4, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("paid 8", 8, tappedLands(me));
        AssertJUnit.assertTrue(current(tower).isTapped());
    }

    @Test
    public void urtetRemnantOfMemnarch() {
        newGame();
        final Card urtet = creature("Urtet Remnant of Memnarch", me);
        AssertJUnit.assertEquals(202, pt(current(urtet)));
        AssertJUnit.assertTrue(current(urtet).getType().isLegendary());
        // Whenever I cast a Myr spell: a 1/1 Myr token
        swamps(6);
        cast(hand("Gold Myr", me));
        List<Card> tokens = tokens(me);
        AssertJUnit.assertEquals("a Myr spell makes a token", 1, tokens.size());
        AssertJUnit.assertEquals(101, pt(tokens.get(0)));
        AssertJUnit.assertTrue(tokens.get(0).getType().hasSubtype("Myr"));
        AssertJUnit.assertTrue(tokens.get(0).isArtifact());
        AssertJUnit.assertTrue("colourless", tokens.get(0).getColor().isColorless());
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("not for a spell that isn't a Myr", 1, tokens(me).size());
        // Not for the opponent's Myr
        lands("Mountain", 3, opp);
        cast(opp, hand("Gold Myr", opp).getFirstSpellAbility(), null);
        AssertJUnit.assertEquals("not for their Myr", 1, tokens(me).size());
        // At the beginning of combat on my turn, untap each Myr I control
        final Card myr = creature("Myr Enforcer", me);
        final Card theirs = creature("Myr Enforcer", opp);
        final Card elf = creature("Arbor Elf", me);
        myr.setTapped(true);
        theirs.setTapped(true);
        elf.setTapped(true);
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertFalse("my Myr untapped", current(myr).isTapped());
        AssertJUnit.assertTrue("their Myr didn't", current(theirs).isTapped());
        AssertJUnit.assertTrue("a non-Myr didn't", current(elf).isTapped());
    }

    @Test
    public void urtetCounters() {
        newGame();
        final Card urtet = creature("Urtet Remnant of Memnarch", me);
        final Card myr = creature("Myr Enforcer", me);
        final Card theirs = creature("Myr Enforcer", opp);
        final Card elf = creature("Arbor Elf", me);
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        activate(urtet, "Put three +1/+1 counters");
        AssertJUnit.assertTrue(current(urtet).isTapped());
        AssertJUnit.assertEquals("each Myr I control, itself too", 3, p1p1(current(urtet)));
        AssertJUnit.assertEquals(3, p1p1(current(myr)));
        AssertJUnit.assertEquals("not the opponent's", 0, p1p1(current(theirs)));
        AssertJUnit.assertEquals("not a non-Myr", 0, p1p1(current(elf)));
        AssertJUnit.assertEquals("paid WUBRG", 5, tappedLands(me));
        // Only during my turn
        playUntil(opp, PhaseType.MAIN1);
        untapAll(me);
        AssertJUnit.assertFalse("not on their turn", canPlay(ability(current(urtet), "Put three +1/+1 counters")));
    }

    @Test
    public void victoryChimes() {
        newGame();
        final Card chimes = enter("Victory Chimes", me);
        activate(chimes, "A player of your choice adds");
        AssertJUnit.assertEquals("one colourless mana for some player", 1,
                pool(me, COLORLESS) + pool(opp, COLORLESS));
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana() + opp.getManaPool().totalMana());
        AssertJUnit.assertTrue(current(chimes).isTapped());
        // It untaps in each other player's untap step
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("untapped in their untap step", current(chimes).isTapped());
    }

    @Test
    public void witchsOven() {
        newGame();
        final Card oven = enter("Witchs Oven", me);
        final Card elf = creature("Arbor Elf", me);
        activate(oven, "Create a Food");
        AssertJUnit.assertTrue("sacrificed the creature", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("toughness 1: one Food", 1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).getName().contains("Food"));
        AssertJUnit.assertTrue(current(oven).isTapped());
        // Toughness 3: still one
        current(oven).setTapped(false);
        final Card golem = creature("Soultether Golem", me);
        activate(oven, "Create a Food");
        AssertJUnit.assertTrue(in(golem, ZoneType.Graveyard));
        AssertJUnit.assertEquals("toughness 3: one more Food", 2, tokens(me).size());
        // Toughness 4: two Food
        current(oven).setTapped(false);
        final Card thoctar = creature("Woolly Thoctar", me);
        activate(oven, "Create a Food");
        AssertJUnit.assertTrue(in(thoctar, ZoneType.Graveyard));
        AssertJUnit.assertEquals("toughness 4: two Food tokens", 4, tokens(me).size());
        // A creature is needed
        current(oven).setTapped(false);
        AssertJUnit.assertFalse("no creature to sacrifice", canPlay(ability(current(oven), "Create a Food")));
    }

    @Test
    public void zuranOrb() {
        newGame();
        swamps(2);
        final Card orb = hand("Zuran Orb", me);
        cast(orb);
        AssertJUnit.assertTrue(in(orb, ZoneType.Battlefield));
        AssertJUnit.assertEquals("costs nothing", 0, tappedLands(me));
        final int life = me.getLife();
        activate(orb, "gain 2 life");
        AssertJUnit.assertEquals(life + 2, me.getLife());
        AssertJUnit.assertEquals("sacrificed a land", 1, countNamed(me, ZoneType.Battlefield, "Swamp"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Swamp"));
        activate(orb, "gain 2 life");
        AssertJUnit.assertEquals(life + 4, me.getLife());
        AssertJUnit.assertTrue("it can be activated again: no tap", in(orb, ZoneType.Battlefield));
        AssertJUnit.assertFalse("no land to sacrifice", canPlay(ability(current(orb), "gain 2 life")));
    }
}
