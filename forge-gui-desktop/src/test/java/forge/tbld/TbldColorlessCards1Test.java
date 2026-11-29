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

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Colourless TBLD cards, first batch: each card's abilities played in an engine game and checked against its text. */
public class TbldColorlessCards1Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Aether Hub", "Aetherflux Conduit", "Aetheric Amplifier", "Alchemists Vial", "Alloy Myr", "Alpha Myr",
            "Altar of the Brood", "Arcane Sanctum", "Arcbound Bruiser", "Arcbound Worker", "Astral Cornucopia",
            "Aunties Hovel", "Azorius Chancery", "Basilisk Collar", "Blinkmoth Well", "Bonders Enclave",
            "Boros Garrison", "Bountiful Promenade", "Brainstone", "Brass Squire", "Buried Ruin", "Calciform Pools",
            "Candelabra of Tawnos", "Captains Claws", "Careening Mine Cart", "Charcoal Diamond", "Chimeric Mass",
            "Clock of Omens", "Consulate Turret", "Copper Myr", "Coretapper", "Corrupted Crossroads",
            "Crumbling Necropolis", "Crystal Vein", "Darksteel Forge", "Darksteel Ingot", "Darksteel Juggernaut",
            "Darksteel Myr", "Darksteel Reactor", "Deathless Behemoth", "Desolation Twin", "Dimir Aqueduct",
            "Dormant Volcano", "Dreadship Reef", "Drownyard Temple", "Echoing Deeps", "Electrostatic Pummeler",
            "Everglades", "Exotic Orchard", "Field of Ruin", "Fire Diamond", "Fist of Suns", "Flayer Husk",
            "Fleetfeather Sandals", "Frogmite");

    private static final byte COLORLESS = (byte) ManaAtom.COLORLESS;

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

    private int energy() {
        return me.getCounters(CounterEnumType.ENERGY);
    }

    private int charge(final Card c) {
        return current(c).getCounters(CounterEnumType.CHARGE);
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

    /** What the mana ability of this card that matches the text can produce ("Combo W U B", "Any", "C"...). */
    private static String produced(final Card c, final String text) {
        return c.getManaAbilities().stream().filter(m -> m.getDescription().contains(text)).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no mana ability " + text)).getManaPart().getOrigProduced();
    }

    /** Whether the opponent's Searing Touch at the permanent was stopped by ward, with this many lands to spare for ward. */
    private boolean touchStopped(final Card target, final int spare) {
        final long before = tappedLands(opp);
        lands("Mountain", 1 + spare, opp);
        choices(opp).payUnless = true;
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(current(target)));
        resolve();
        // Paying ward taps the spare lands: only the Mountain for the spell is tapped when it was stopped
        return tappedLands(opp) - before == 1;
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

    /** Plays the mana ability with X (the storage counters to remove). */
    private void manaX(final Card c, final String text, final int x) {
        final SpellAbility sa = current(c).getManaAbilities().stream().filter(m -> m.getDescription().contains(text)).findFirst().get();
        sa.setActivatingPlayer(c.getController());
        sa.setXManaCostPaid(x);
        AssertJUnit.assertTrue("could not play " + sa, forge.ai.ComputerUtil.playNoStack(c.getController(), sa, game, true));
        resolve();
    }

    /** Destroys the permanent the way a destroy effect does. */
    private void destroy(final Card c) {
        game.copyLastState();
        final forge.game.card.CardZoneTable table = new forge.game.card.CardZoneTable(game.getLastStateBattlefield(),
                game.getLastStateGraveyard());
        final Map<forge.game.ability.AbilityKey, Object> params = forge.game.ability.AbilityKey.newMap();
        params.put(forge.game.ability.AbilityKey.InternalTriggerTable, table);
        game.getAction().destroy(current(c), null, false, params);
        table.triggerChangesZoneAll(game, null);
        resolve();
    }

    /** Taps the land for its first mana ability that says "Add" and returns the pool afterwards. */
    private void tapFor(final Card c, final String text) {
        current(c).setTapped(false);
        mana(c, text);
    }

    @Test
    public void aetherHub() {
        newGame();
        final Card hub = enter("Aether Hub", me);
        AssertJUnit.assertEquals("enters: E", 1, energy());
        mana(hub, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        AssertJUnit.assertEquals("no energy paid", 1, energy());
        tapFor(hub, "any color");
        AssertJUnit.assertEquals("paid E", 0, energy());
        AssertJUnit.assertEquals("two mana now", 2, me.getManaPool().totalMana());
        current(hub).setTapped(false);
        AssertJUnit.assertTrue("no energy left", current(hub).getManaAbilities().stream()
                .filter(m -> m.getDescription().contains("any color")).noneMatch(m -> canPlay(m)));
    }

    @Test
    public void aetherfluxConduit() {
        newGame();
        swamps(2);
        final Card conduit = enter("Aetherflux Conduit", me);
        cast(hand("Alchemists Vial", me));
        AssertJUnit.assertEquals("two mana spent: EE", 2, energy());
        me.setCounters(CounterEnumType.ENERGY, 49);
        AssertJUnit.assertFalse("49 is not enough", canPlay(ability(current(conduit), "Draw seven")));
        me.setCounters(CounterEnumType.ENERGY, 50);
        AssertJUnit.assertTrue(canPlay(ability(current(conduit), "Draw seven")));
        // Declining the free spells
        final Card squire = hand("Brass Squire", me);
        choices(me).confirm = false;
        final int before = count(me, ZoneType.Hand);
        activate(conduit, "Draw seven");
        AssertJUnit.assertEquals("paid fifty E", 0, energy());
        AssertJUnit.assertTrue(current(conduit).isTapped());
        AssertJUnit.assertEquals("drew seven", before + 7, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("nothing cast", in(squire, ZoneType.Hand));
        // Casting them all without paying
        newGame();
        final Card c2 = enter("Aetherflux Conduit", me);
        me.setCounters(CounterEnumType.ENERGY, 50);
        final Card sq2 = hand("Brass Squire", me);
        choices(me).confirm = true;
        activate(c2, "Draw seven");
        AssertJUnit.assertTrue("Brass Squire cast free", in(sq2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("the seven cards cast too", 7, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));
        AssertJUnit.assertEquals("hand empty", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("no mana paid", 0, tappedLands(me));
    }

    @Test
    public void aethericAmplifier() {
        newGame();
        swamps(8);
        final Card amp = enter("Aetheric Amplifier", me);
        mana(amp, "any color");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        current(amp).setTapped(false);
        final Card elf = creature("Arbor Elf", me);
        current(elf).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        current(elf).addCounterInternal(CounterEnumType.CHARGE, 1, me, false, null, null);
        choices(me).modes.add("target permanent");
        activate(amp, "Double the number", elf);
        AssertJUnit.assertEquals("+1/+1 doubled", 4, p1p1(current(elf)));
        AssertJUnit.assertEquals("charge doubled", 2, charge(elf));
        AssertJUnit.assertEquals("paid 4", 4, tappedLands(me));
        AssertJUnit.assertTrue(current(amp).isTapped());
        current(amp).setTapped(false);
        me.setCounters(CounterEnumType.ENERGY, 3);
        choices(me).modes.add("counter you have");
        activate(amp, "Double the number");
        AssertJUnit.assertEquals("my counters doubled", 6, energy());
        AssertJUnit.assertEquals("elf untouched", 4, p1p1(current(elf)));
        // Sorcery speed
        current(amp).setTapped(false);
        untapAll(me);
        AssertJUnit.assertTrue(canPlay(ability(current(amp), "Double the number")));
        playUntil(opp, PhaseType.MAIN1);
        untapAll(me);
        AssertJUnit.assertFalse("not on the opponent's turn", canPlay(ability(current(amp), "Double the number")));
    }

    @Test
    public void alchemistsVial() {
        newGame();
        swamps(3);
        final Card vial = hand("Alchemists Vial", me);
        cast(vial);
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        final Card elf = creature("Arbor Elf", opp);
        activate(vial, "Tap target permanent", elf);
        AssertJUnit.assertTrue("tapped", current(elf).isTapped());
        AssertJUnit.assertTrue("sacrificed", in(vial, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 1 for it, 2 for the spell", 3, tappedLands(me));
    }

    @Test
    public void alloyMyr() {
        newGame();
        final Card alloy = creature("Alloy Myr", me);
        final Card squire = creature("Brass Squire", me);
        final Card feeder = creature("Arbor Elf", me);
        mana(alloy, "any color");
        mana(squire, "any color");
        AssertJUnit.assertEquals("each Myr adds one mana", 2, me.getManaPool().totalMana());
        AssertJUnit.assertTrue("a non-Myr has none", current(feeder).getManaAbilities().isEmpty());
        AssertJUnit.assertEquals("any color", "Any", produced(current(squire), "any color"));
        // Ward 2
        AssertJUnit.assertTrue("one spare land: countered", touchStopped(alloy, 1));
        AssertJUnit.assertFalse("two spare lands: it resolves", touchStopped(alloy, 2));
    }

    @Test
    public void alphaMyr() {
        newGame();
        final Card alpha = hand("Alpha Myr", me);
        swamps(1);
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        AssertJUnit.assertFalse("two artifacts: costs 2", canPay(alpha.getFirstSpellAbility()));
        final Card third = creature("Ornithopter", me);
        AssertJUnit.assertTrue("three artifacts: costs 1", canPay(alpha.getFirstSpellAbility()));
        cast(alpha);
        AssertJUnit.assertTrue(in(alpha, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, tappedLands(me));
        AssertJUnit.assertEquals(302, pt(current(alpha)));
        // Myrcycling 3
        newGame();
        swamps(3);
        final Card a2 = hand("Alpha Myr", me);
        library(me, "Ornithopter", "Brass Squire");
        choices(me).prefer = called("Brass Squire");
        activate(a2, "Myrcycling");
        AssertJUnit.assertTrue("discarded", in(a2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("found a Myr", 1, countNamed(me, ZoneType.Hand, "Brass Squire"));
        AssertJUnit.assertEquals(3, tappedLands(me));
        AssertJUnit.assertNotNull(third);
    }

    @Test
    public void altarOfTheBrood() {
        newGame();
        final Card altar = enter("Altar of the Brood", me);
        final int lib = count(opp, ZoneType.Library);
        activate(altar, "mills a card");
        AssertJUnit.assertEquals("an opponent milled a card", lib - 1, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals("I didn't", 10, count(me, ZoneType.Library));
        AssertJUnit.assertTrue(current(altar).isTapped());
        enter("Arbor Elf", opp);
        AssertJUnit.assertTrue("an opponent's permanent doesn't untap it", current(altar).isTapped());
        enter("Arbor Elf", me);
        AssertJUnit.assertFalse("another permanent of mine entered", current(altar).isTapped());
        activate(altar, "mills a card");
        AssertJUnit.assertEquals(lib - 2, count(opp, ZoneType.Library));
        // It doesn't untap in my untap step
        playUntil(opp, PhaseType.MAIN1);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("stays tapped", current(altar).isTapped());
    }

    @Test
    public void arcaneSanctum() {
        newGame();
        library(me, "Ornithopter", "Brass Squire");
        choices(me).prefer = called("Brass Squire");
        final Card land = enter("Arcane Sanctum", me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("scan: the chosen card is exiled", 1, countNamed(me, ZoneType.Exile, "Brass Squire"));
        AssertJUnit.assertEquals("the other stays on top", "Ornithopter", me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("Combo W U B", produced(current(land), "Add"));
        tapFor(land, "Add");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, pool(me, (byte) ManaAtom.WHITE) + pool(me, (byte) ManaAtom.BLUE) + pool(me, (byte) ManaAtom.BLACK));
    }

    @Test
    public void arcboundBruiser() {
        newGame();
        swamps(6);
        final Card bruiser = hand("Arcbound Bruiser", me);
        cast(bruiser);
        AssertJUnit.assertEquals("Modular 3", 3, p1p1(current(bruiser)));
        AssertJUnit.assertEquals(303, pt(current(bruiser)));
        AssertJUnit.assertEquals(4, tappedLands(me));
        final Card orni = creature("Ornithopter", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(current(orni));
        kill(bruiser);
        AssertJUnit.assertEquals("its counters moved to the artifact creature", 3, p1p1(current(orni)));
        // Evoke 2: sacrificed when it enters, the counters still move
        final Card b2 = hand("Arcbound Bruiser", me);
        cast(me, alternative(b2, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue("sacrificed", in(b2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("evoked for 2", 6, tappedLands(me));
        AssertJUnit.assertEquals("counters moved again", 6, p1p1(current(orni)));
    }

    @Test
    public void arcboundWorker() {
        newGame();
        swamps(1);
        final Card worker = hand("Arcbound Worker", me);
        cast(worker);
        AssertJUnit.assertEquals("Modular 1: a 1/1", 101, pt(current(worker)));
        final Card orni = creature("Ornithopter", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(current(orni));
        kill(worker);
        AssertJUnit.assertTrue(in(worker, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, p1p1(current(orni)));
    }

    @Test
    public void astralCornucopia() {
        newGame();
        swamps(6);
        final Card cornu = hand("Astral Cornucopia", me);
        final SpellAbility sa = cornu.getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        cast(me, sa, null);
        AssertJUnit.assertEquals("XXX with X=2", 6, tappedLands(me));
        AssertJUnit.assertEquals("X charge counters", 2, charge(cornu));
        mana(current(cornu), "Choose a color");
        AssertJUnit.assertEquals("a mana for each counter", 2, me.getManaPool().totalMana());
        int colours = 0;
        for (final byte b : MagicColor.WUBRG) {
            colours += pool(me, b) > 0 ? 1 : 0;
        }
        AssertJUnit.assertEquals("all of one color", 1, colours);
        current(cornu).setTapped(false);
        final int hand = count(me, ZoneType.Hand);
        activate(cornu, "Draw a card for each");
        AssertJUnit.assertEquals("drew a card for each counter", hand + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(cornu, ZoneType.Graveyard));
    }

    @Test
    public void auntiesHovel() {
        newGame();
        AssertJUnit.assertEquals("Combo B R", produced(hand("Aunties Hovel", me), "Add"));
        // No Goblin: enters tapped
        final Card tapped = enter("Aunties Hovel", me);
        AssertJUnit.assertTrue("no Goblin to behold", current(tapped).isTapped());
        // A Goblin I control
        newGame();
        creature("Goblin Arsonist", me);
        choices(me).payUnless = true;
        final Card untapped = enter("Aunties Hovel", me);
        AssertJUnit.assertFalse("beheld a Goblin I control", current(untapped).isTapped());
        // A Goblin card in my hand
        newGame();
        hand("Goblin Arsonist", me);
        choices(me).payUnless = true;
        final Card byHand = enter("Aunties Hovel", me);
        AssertJUnit.assertFalse("revealed a Goblin card", current(byHand).isTapped());
        // A Goblin, but I decline
        newGame();
        creature("Goblin Arsonist", me);
        choices(me).payUnless = false;
        final Card declined = enter("Aunties Hovel", me);
        AssertJUnit.assertTrue("declined", current(declined).isTapped());
        // A card that is not a Goblin
        newGame();
        creature("Arbor Elf", me);
        hand("Arbor Elf", me);
        choices(me).payUnless = true;
        final Card elf = enter("Aunties Hovel", me);
        AssertJUnit.assertTrue("no Goblin", current(elf).isTapped());
        tapFor(elf, "Add");
        AssertJUnit.assertEquals(1, pool(me, (byte) ManaAtom.BLACK) + pool(me, (byte) ManaAtom.RED));
    }

    @Test
    public void azoriusChancery() {
        final Card land = bounceLand("Azorius Chancery");
        mana(land, "Add");
        AssertJUnit.assertEquals("W", 1, pool(me, (byte) ManaAtom.WHITE));
        AssertJUnit.assertEquals("U", 1, pool(me, (byte) ManaAtom.BLUE));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
    }

    @Test
    public void basiliskCollar() {
        newGame();
        swamps(3);
        final Card collar = hand("Basilisk Collar", me);
        cast(collar);
        final Card elf = creature("Arbor Elf", me);
        activate(collar, "Equip", elf);
        AssertJUnit.assertEquals("equipped", elf, current(collar).getEquipping());
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals("paid 1 + 2", 3, tappedLands(me));
        final Card blocker = creature("Woolly Thoctar", opp);
        final int life = me.getLife();
        attack(me, Map.of(blocker, elf), elf);
        AssertJUnit.assertTrue("deathtouch killed the 6/4", in(blocker, ZoneType.Graveyard));
        AssertJUnit.assertEquals("lifelink", life + 1, me.getLife());
    }

    @Test
    public void blinkmothWell() {
        newGame();
        final Card well = enter("Blinkmoth Well", me);
        final Card vial = enter("Alchemists Vial", me);
        final Card orni = enter("Ornithopter", me);
        final SpellAbility tap = ability(current(well), "Tap target noncreature artifact");
        AssertJUnit.assertTrue(canTarget(tap, me, current(vial)));
        AssertJUnit.assertFalse("not a creature artifact", canTarget(tap, me, current(orni)));
        AssertJUnit.assertFalse("not a land", canTarget(tap, me, well));
        mana(well, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        current(well).setTapped(false);
        activate(well, "Tap target noncreature artifact", vial);
        AssertJUnit.assertTrue(current(vial).isTapped());
        AssertJUnit.assertTrue(current(well).isTapped());
    }

    @Test
    public void bondersEnclave() {
        newGame();
        swamps(3);
        final Card enclave = enter("Bonders Enclave", me);
        mana(enclave, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        current(enclave).setTapped(false);
        creature("Arbor Elf", me);
        creature("Alpha Myr", me);
        AssertJUnit.assertFalse("power 1 and 3: none with power 4", canPlay(ability(current(enclave), "Draw a card")));
        creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue(canPlay(ability(current(enclave), "Draw a card")));
        activate(enclave, "Draw a card");
        AssertJUnit.assertEquals("drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("paid 3", 3, tappedLands(me));
    }

    @Test
    public void borosGarrison() {
        final Card land = bounceLand("Boros Garrison");
        mana(land, "Add");
        AssertJUnit.assertEquals("R", 1, pool(me, (byte) ManaAtom.RED));
        AssertJUnit.assertEquals("W", 1, pool(me, (byte) ManaAtom.WHITE));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
    }

    @Test
    public void bountifulPromenade() {
        newGame();
        final Card land = enter("Bountiful Promenade", me);
        AssertJUnit.assertTrue("one opponent: enters tapped", current(land).isTapped());
        land.setTapped(false);
        choices(me).prefer = e -> e == me;
        activate(land, "adds {G}");
        AssertJUnit.assertEquals("I add G", 1, pool(me, (byte) ManaAtom.GREEN));
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        current(land).setTapped(false);
        choices(me).prefer = e -> e == opp;
        activate(land, "adds {W}");
        AssertJUnit.assertEquals("the opponent adds W", 1, pool(opp, (byte) ManaAtom.WHITE));
        AssertJUnit.assertEquals("I get none", 0, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, opp.getManaPool().totalMana());
        current(land).setTapped(false);
        choices(me).prefer = e -> e == me;
        activate(land, "adds {W}");
        AssertJUnit.assertEquals("I add W", 1, pool(me, (byte) ManaAtom.WHITE));
        AssertJUnit.assertEquals("no G from it", 0, pool(me, (byte) ManaAtom.GREEN));
    }

    @Test
    public void brainstone() {
        newGame();
        swamps(2);
        final Card stone = enter("Brainstone", me);
        library(me, "Ornithopter", "Brass Squire", "Alloy Myr");
        choices(me).prefer = e -> named(e, "Brass Squire") || named(e, "Ornithopter");
        activate(stone, "Draw three cards");
        AssertJUnit.assertEquals("drew three", 3, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("two put back", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Alloy Myr stays", 1, countNamed(me, ZoneType.Hand, "Alloy Myr"));
        final forge.game.card.CardCollectionView lib = me.getCardsIn(ZoneType.Library);
        AssertJUnit.assertTrue("on top of the library",
                (named(lib.get(0), "Brass Squire") && named(lib.get(1), "Ornithopter"))
                        || (named(lib.get(1), "Brass Squire") && named(lib.get(0), "Ornithopter")));
        AssertJUnit.assertTrue("sacrificed", in(stone, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 2", 2, tappedLands(me));
    }

    @Test
    public void brassSquire() {
        newGame();
        final Card squire = creature("Brass Squire", me);
        final Card collar = enter("Basilisk Collar", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = enter("Basilisk Collar", opp);
        final SpellAbility attach = ability(current(squire), "Attach target Equipment");
        AssertJUnit.assertFalse("not an opponent's equipment", canTarget(attach, me, theirs));
        activate(squire, "Attach target Equipment", collar, elf);
        AssertJUnit.assertEquals("attached", elf, current(collar).getEquipping());
        AssertJUnit.assertTrue(current(squire).isTapped());
        AssertJUnit.assertTrue("it gives deathtouch", current(elf).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertEquals("no mana paid", 0, tappedLands(me));
        // Onto another creature of mine
        current(squire).setTapped(false);
        final Card feeder = creature("Ornithopter", me);
        final SpellAbility again = ability(current(squire), "Attach target Equipment");
        for (SpellAbility part = again; part != null; part = part.getSubAbility()) {
            part.resetTargets();
        }
        cast(me, again, targeting(collar, feeder));
        AssertJUnit.assertEquals(feeder, current(collar).getEquipping());
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.DEATHTOUCH));
    }

    @Test
    public void buriedRuin() {
        newGame();
        swamps(2);
        final Card ruin = enter("Buried Ruin", me);
        mana(ruin, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        me.getManaPool().clearPool(false);
        current(ruin).setTapped(false);
        final Card vial = grave("Alchemists Vial", me);
        final Card thoctar = grave("Woolly Thoctar", me);
        final Card theirs = grave("Alchemists Vial", opp);
        final SpellAbility sa = ability(current(ruin), "Return target artifact card");
        AssertJUnit.assertFalse("not a non-artifact", canTarget(sa, me, thoctar));
        AssertJUnit.assertFalse("not an opponent's graveyard", canTarget(sa, me, theirs));
        activate(ruin, "Return target artifact card", vial);
        AssertJUnit.assertTrue("returned", in(vial, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(ruin, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 2", 2, tappedLands(me));
    }

    @Test
    public void calciformPools() {
        newGame();
        swamps(1);
        final Card pools = enter("Calciform Pools", me);
        AssertJUnit.assertFalse("it enters untapped", current(pools).isTapped());
        AssertJUnit.assertEquals("Combo W U", produced(current(pools), "Remove X"));
        mana(pools, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        current(pools).setTapped(false);
        activate(pools, "Put a storage counter");
        AssertJUnit.assertEquals(1, current(pools).getCounters(CounterEnumType.STORAGE));
        AssertJUnit.assertEquals("paid 1", 1, tappedLands(me));
        me.getManaPool().clearPool(false);
        current(pools).setTapped(false);
        current(pools).addCounterInternal(CounterEnumType.STORAGE, 2, me, false, null, null);
        manaX(pools, "Remove X", 2);
        AssertJUnit.assertEquals("two mana", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("W and/or U only", 2, pool(me, (byte) ManaAtom.WHITE) + pool(me, (byte) ManaAtom.BLUE));
        AssertJUnit.assertEquals("removed two", 1, current(pools).getCounters(CounterEnumType.STORAGE));
        // Cycling 2
        newGame();
        swamps(2);
        final Card cycled = hand("Calciform Pools", me);
        activate(cycled, "Cycling");
        AssertJUnit.assertTrue(in(cycled, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tappedLands(me));
    }

    @Test
    public void candelabraOfTawnos() {
        newGame();
        final List<Card> sw = swamps(2);
        final Card candelabra = enter("Candelabra of Tawnos", me);
        final Card other = lands("Forest", 1, me).get(0);
        other.setTapped(true);
        final SpellAbility sa = ability(current(candelabra), "Untap X target lands");
        sa.setXManaCostPaid(2);
        cast(me, sa, targeting(sw.get(0), sw.get(1)));
        AssertJUnit.assertFalse(current(sw.get(0)).isTapped());
        AssertJUnit.assertFalse("both Swamps untapped again", current(sw.get(1)).isTapped());
        AssertJUnit.assertTrue("the Forest wasn't a target", current(other).isTapped());
        AssertJUnit.assertTrue("the Candelabra tapped", current(candelabra).isTapped());
    }

    @Test
    public void captainsClaws() {
        newGame();
        swamps(3);
        final Card claws = hand("Captains Claws", me);
        cast(claws);
        final Card elf = creature("Arbor Elf", me);
        activate(claws, "Equip", elf);
        AssertJUnit.assertEquals("+1/+0", 201, pt(current(elf)));
        AssertJUnit.assertEquals("2 + 1", 3, tappedLands(me));
        final int life = opp.getLife();
        attack(me, null, elf);
        AssertJUnit.assertEquals("a 1/1 Kor Ally token", 1, tokens(me).size());
        final Card ally = tokens(me).get(0);
        AssertJUnit.assertEquals("Kor Ally", true, ally.getType().hasSubtype("Kor"));
        AssertJUnit.assertEquals("white 1/1", 101, pt(ally));
        AssertJUnit.assertTrue("it attacked, and was tapped", current(ally).isTapped());
        AssertJUnit.assertEquals("2 from the elf, 1 from the token", life - 3, opp.getLife());
    }

    @Test
    public void careeningMineCart() {
        newGame();
        final Card cart = enter("Careening Mine Cart", me);
        AssertJUnit.assertFalse("not a creature", current(cart).isCreature());
        AssertJUnit.assertTrue(current(cart).hasKeyword(Keyword.HASTE));
        creature("Arbor Elf", me);
        activate(cart, "Crew");
        AssertJUnit.assertTrue("crewed", current(cart).isCreature());
        AssertJUnit.assertEquals(303, pt(current(cart)));
        final int life = opp.getLife();
        attack(me, null, cart);
        AssertJUnit.assertEquals("haste: it attacked", life - 3, opp.getLife());
        AssertJUnit.assertEquals("a Treasure token", 1, tokens(me).stream().filter(t -> t.getType().hasSubtype("Treasure")).count());
    }

    @Test
    public void charcoalDiamond() {
        newGame();
        swamps(2);
        final Card diamond = enter("Charcoal Diamond", me);
        AssertJUnit.assertTrue("enters tapped", current(diamond).isTapped());
        AssertJUnit.assertEquals("sacrificed a land", 1, countNamed(me, ZoneType.Battlefield, "Swamp"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Swamp"));
        current(diamond).setTapped(false);
        mana(diamond, "Add");
        AssertJUnit.assertEquals("BB", 2, pool(me, (byte) ManaAtom.BLACK));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        destroy(diamond);
        AssertJUnit.assertTrue("indestructible", in(diamond, ZoneType.Battlefield));
    }

    @Test
    public void chimericMass() {
        newGame();
        swamps(6);
        final Card mass = hand("Chimeric Mass", me);
        final SpellAbility sa = mass.getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        cast(me, sa, null);
        AssertJUnit.assertEquals(2, charge(mass));
        AssertJUnit.assertEquals("paid X", 2, tappedLands(me));
        activate(mass, "Put a charge counter");
        AssertJUnit.assertEquals("a third counter for 3", 3, charge(mass));
        AssertJUnit.assertEquals(5, tappedLands(me));
        activate(mass, "This turn");
        AssertJUnit.assertTrue("a creature", current(mass).isCreature() && current(mass).isArtifact());
        AssertJUnit.assertTrue("a Construct", current(mass).getType().hasSubtype("Construct"));
        AssertJUnit.assertEquals("P/T = charge counters", 303, pt(current(mass)));
        AssertJUnit.assertEquals(6, tappedLands(me));
        untapAll(me);
        AssertJUnit.assertFalse("can't put a counter while a creature", canPlay(ability(current(mass), "Put a charge counter")));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("just this turn", current(mass).isCreature());
        AssertJUnit.assertEquals(3, charge(mass));
    }

    @Test
    public void clockOfOmens() {
        newGame();
        final Card clock = enter("Clock of Omens", me);
        final Card a = enter("Alchemists Vial", me);
        final Card b = enter("Alchemists Vial", me);
        final Card target = enter("Alchemists Vial", me);
        target.setTapped(true);
        activate(clock, "Untap target artifact", current(target));
        AssertJUnit.assertFalse("untapped", current(target).isTapped());
        final long tapped = List.of(clock, a, b).stream().filter(c -> current(c).isTapped()).count();
        AssertJUnit.assertEquals("tapped two other artifacts", 2, tapped);
        // With a single untapped artifact it can't be paid
        final SpellAbility sa = ability(current(clock), "Untap target artifact");
        for (final Card c : List.of(clock, a, b, target)) {
            c.setTapped(true);
        }
        a.setTapped(false);
        AssertJUnit.assertFalse("one untapped artifact", canPlay(sa));
        b.setTapped(false);
        AssertJUnit.assertTrue("two untapped artifacts", canPlay(sa));
    }

    @Test
    public void consulateTurret() {
        newGame();
        final Card turret = enter("Consulate Turret", me);
        activate(turret, "an energy counter");
        AssertJUnit.assertEquals(1, energy());
        current(turret).setTapped(false);
        AssertJUnit.assertFalse("needs three", canPlay(ability(current(turret), "deals 2 damage")));
        me.setCounters(CounterEnumType.ENERGY, 3);
        final int life = opp.getLife();
        activate(turret, "deals 2 damage", opp);
        AssertJUnit.assertEquals("2 damage", life - 2, opp.getLife());
        AssertJUnit.assertEquals("paid EEE", 0, energy());
        final Card creature = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("only a player", canTarget(ability(current(turret), "deals 2 damage"), me, current(creature)));
    }

    @Test
    public void copperMyr() {
        newGame();
        final Card copper = creature("Copper Myr", me);
        final Card squire = creature("Brass Squire", me);
        mana(copper, "Add {G}");
        mana(squire, "Add {G}");
        AssertJUnit.assertEquals("each Myr adds G", 2, pool(me, (byte) ManaAtom.GREEN));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        // Metalcraft
        newGame();
        swamps(1);
        creature("Ornithopter", me);
        final Card c2 = hand("Copper Myr", me);
        AssertJUnit.assertFalse("one artifact: costs 2", canPay(c2.getFirstSpellAbility()));
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        AssertJUnit.assertTrue("three artifacts: costs 1", canPay(c2.getFirstSpellAbility()));
        cast(c2);
        AssertJUnit.assertTrue(in(c2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, tappedLands(me));
    }

    @Test
    public void coretapper() {
        newGame();
        final Card tapper = creature("Coretapper", me);
        final Card orni = enter("Ornithopter", me);
        activate(tapper, "Put a charge counter", orni);
        AssertJUnit.assertEquals(1, charge(orni));
        AssertJUnit.assertTrue(current(tapper).isTapped());
        AssertJUnit.assertTrue("still in play", in(tapper, ZoneType.Battlefield));
        activate(tapper, "Put two charge counters", orni);
        AssertJUnit.assertEquals("two more", 3, charge(orni));
        AssertJUnit.assertTrue("sacrificed", in(tapper, ZoneType.Graveyard));
    }

    @Test
    public void corruptedCrossroads() {
        newGame();
        final Card land = enter("Corrupted Crossroads", me);
        mana(land, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        me.getManaPool().clearPool(false);
        current(land).setTapped(false);
        AssertJUnit.assertEquals("Any", produced(current(land), "any color"));
        // Only a spell with devoid can use the colored mana
        final Card elf = hand("Arbor Elf", me);
        AssertJUnit.assertFalse("a G spell without devoid", canPay(elf.getFirstSpellAbility()));
        final Card pod = hand("Blisterpod", me);
        AssertJUnit.assertTrue("a G spell with devoid", canPay(pod.getFirstSpellAbility()));
        cast(pod);
        AssertJUnit.assertTrue(in(pod, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(land).isTapped());
    }

    @Test
    public void crumblingNecropolis() {
        newGame();
        library(me, "Ornithopter", "Brass Squire");
        choices(me).prefer = called("Brass Squire");
        final Card land = enter("Crumbling Necropolis", me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("scan exiles the chosen card", 1, countNamed(me, ZoneType.Exile, "Brass Squire"));
        AssertJUnit.assertEquals("Ornithopter", me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("Combo U B R", produced(current(land), "Add"));
        tapFor(land, "Add");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, pool(me, (byte) ManaAtom.BLUE) + pool(me, (byte) ManaAtom.BLACK) + pool(me, (byte) ManaAtom.RED));
    }

    @Test
    public void crystalVein() {
        newGame();
        final Card vein = enter("Crystal Vein", me);
        mana(vein, "Add {C}.");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        AssertJUnit.assertTrue("not sacrificed", in(vein, ZoneType.Battlefield));
        me.getManaPool().clearPool(false);
        current(vein).setTapped(false);
        mana(vein, "Sacrifice");
        AssertJUnit.assertEquals("CC", 2, pool(me, COLORLESS));
        AssertJUnit.assertTrue("sacrificed", in(vein, ZoneType.Graveyard));
    }

    @Test
    public void darksteelForge() {
        newGame();
        final Card forge = hand("Darksteel Forge", me);
        AssertJUnit.assertTrue(current(forge).hasKeyword(Keyword.IMPROVISE));
        swamps(5);
        final List<Card> arts = lands("Reapers Talisman", 4, me);
        cast(forge);
        AssertJUnit.assertTrue(in(forge, ZoneType.Battlefield));
        AssertJUnit.assertEquals("improvise: five lands", 5, tappedLands(me));
        AssertJUnit.assertTrue("and four artifacts tapped for 1 each", arts.stream().allMatch(c -> current(c).isTapped()));
        final Card orni = enter("Ornithopter", me);
        destroy(orni);
        AssertJUnit.assertTrue("artifacts I control are indestructible", in(orni, ZoneType.Battlefield));
        final Card theirs = enter("Ornithopter", opp);
        destroy(theirs);
        AssertJUnit.assertTrue("not the opponent's", in(theirs, ZoneType.Graveyard));
    }

    @Test
    public void darksteelIngot() {
        newGame();
        final Card ingot = hand("Darksteel Ingot", me);
        swamps(2);
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        AssertJUnit.assertFalse("two artifacts: costs 3", canPay(ingot.getFirstSpellAbility()));
        creature("Ornithopter", me);
        AssertJUnit.assertTrue("three: costs 2", canPay(ingot.getFirstSpellAbility()));
        cast(ingot);
        AssertJUnit.assertTrue(in(ingot, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tappedLands(me));
        AssertJUnit.assertTrue(current(ingot).hasKeyword(Keyword.INDESTRUCTIBLE));
        destroy(ingot);
        AssertJUnit.assertTrue("indestructible", in(ingot, ZoneType.Battlefield));
        AssertJUnit.assertEquals("Any", produced(current(ingot), "any color"));
        mana(ingot, "any color");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
    }

    @Test
    public void darksteelJuggernaut() {
        newGame();
        final Card jug = creature("Darksteel Juggernaut", me);
        AssertJUnit.assertEquals("one artifact: itself", 101, pt(current(jug)));
        AssertJUnit.assertTrue(current(jug).hasKeyword(Keyword.INDESTRUCTIBLE));
        final Card orni = enter("Ornithopter", me);
        AssertJUnit.assertEquals("two artifacts", 202, pt(current(jug)));
        enter("Ornithopter", opp);
        AssertJUnit.assertEquals("the opponent's don't count", 202, pt(current(jug)));
        enter("Alchemists Vial", me);
        AssertJUnit.assertEquals(303, pt(current(jug)));
        kill(jug);
        AssertJUnit.assertTrue("indestructible", in(jug, ZoneType.Battlefield));
        current(jug).setDamage(0);
        // It attacks each combat if able
        choices(me).attackers = null;
        final int life = opp.getLife();
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("it had to attack", life - 3, opp.getLife());
        AssertJUnit.assertNotNull(orni);
    }

    @Test
    public void darksteelMyr() {
        newGame();
        final Card myr = creature("Darksteel Myr", me);
        AssertJUnit.assertEquals(1, pt(current(myr)));
        AssertJUnit.assertTrue(current(myr).hasKeyword(Keyword.INDESTRUCTIBLE));
        kill(myr);
        AssertJUnit.assertTrue("lethal damage doesn't destroy it", in(myr, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(myr).getType().hasSubtype("Myr") && current(myr).isArtifact());
    }

    @Test
    public void darksteelReactor() {
        newGame();
        final Card reactor = enter("Darksteel Reactor", me);
        activate(reactor, "Put a charge counter");
        AssertJUnit.assertEquals(1, charge(reactor));
        current(reactor).setTapped(false);
        current(reactor).addCounterInternal(CounterEnumType.CHARGE, 17, me, false, null, null);
        activate(reactor, "Put a charge counter");
        AssertJUnit.assertEquals(19, charge(reactor));
        AssertJUnit.assertFalse("nineteen is not twenty", game.isGameOver());
        current(reactor).setTapped(false);
        activate(reactor, "Put a charge counter");
        AssertJUnit.assertEquals(20, charge(reactor));
        AssertJUnit.assertTrue("twenty: I win", game.isGameOver() && opp.hasLost() && !me.hasLost());
    }

    @Test
    public void deathlessBehemoth() {
        newGame();
        final Card behemoth = creature("Deathless Behemoth", me);
        AssertJUnit.assertTrue(current(behemoth).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals(606, pt(current(behemoth)));
        final int life = opp.getLife();
        attack(me, null, behemoth);
        AssertJUnit.assertEquals(life - 6, opp.getLife());
        AssertJUnit.assertFalse("vigilance", current(behemoth).isTapped());
        kill(behemoth);
        AssertJUnit.assertTrue(in(behemoth, ZoneType.Graveyard));
        final SpellAbility ret = ability(current(behemoth), "from your graveyard to your hand");
        final Card elf = creature("Arbor Elf", me);
        final Card twin = creature("Desolation Twin", me);
        AssertJUnit.assertFalse("one Eldrazi is not enough", canPlay(ret));
        final Card twin2 = creature("Desolation Twin", me);
        AssertJUnit.assertTrue(canPlay(ret));
        activate(behemoth, "from your graveyard to your hand");
        AssertJUnit.assertTrue("returned to hand", in(behemoth, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed both Eldrazi", in(twin, ZoneType.Graveyard) && in(twin2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not the elf", in(elf, ZoneType.Battlefield));
    }

    @Test
    public void deathlessBehemothSorcerySpeed() {
        newGame();
        final Card behemoth = grave("Deathless Behemoth", me);
        creature("Desolation Twin", me);
        creature("Desolation Twin", me);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("sorcery speed only", canPlay(ability(current(behemoth), "from your graveyard to your hand")));
    }

    @Test
    public void desolationTwin() {
        newGame();
        swamps(10);
        final Card twin = hand("Desolation Twin", me);
        final SpellAbility sa = put(me, twin.getFirstSpellAbility(), null);
        resolve();
        AssertJUnit.assertEquals("the cast trigger made a token", 1, tokens(me).size());
        AssertJUnit.assertTrue("Twin resolved too", in(twin, ZoneType.Battlefield));
        final Card token = tokens(me).get(0);
        AssertJUnit.assertEquals(1010, pt(token));
        AssertJUnit.assertTrue("Eldrazi, colorless", token.getType().hasSubtype("Eldrazi") && token.getColor().isColorless());
        AssertJUnit.assertEquals(1010, pt(current(twin)));
        AssertJUnit.assertEquals("paid 10", 10, tappedLands(me));
        AssertJUnit.assertNotNull(sa);
    }

    @Test
    public void dimirAqueduct() {
        final Card land = bounceLand("Dimir Aqueduct");
        mana(land, "Add");
        AssertJUnit.assertEquals("U", 1, pool(me, (byte) ManaAtom.BLUE));
        AssertJUnit.assertEquals("B", 1, pool(me, (byte) ManaAtom.BLACK));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
    }

    @Test
    public void dormantVolcano() {
        final Card land = bounceLand("Dormant Volcano");
        mana(land, "Add");
        AssertJUnit.assertEquals("RR", 2, pool(me, (byte) ManaAtom.RED));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        // Ward 2, tested with an opponent's Alchemists Vial
        newGame();
        swamps(1);
        choices(me).prefer = called("Swamp");
        final Card volcano = enter("Dormant Volcano", me);
        AssertJUnit.assertTrue(wardStops(volcano, 1));
        AssertJUnit.assertFalse(wardStops(volcano, 2));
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

    @Test
    public void dreadshipReef() {
        newGame();
        swamps(1);
        final Card reef = enter("Dreadship Reef", me);
        AssertJUnit.assertEquals("Combo U B", produced(current(reef), "Remove X"));
        mana(reef, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        current(reef).setTapped(false);
        activate(reef, "Put a storage counter");
        AssertJUnit.assertEquals(1, current(reef).getCounters(CounterEnumType.STORAGE));
        me.getManaPool().clearPool(false);
        current(reef).setTapped(false);
        current(reef).addCounterInternal(CounterEnumType.STORAGE, 2, me, false, null, null);
        manaX(reef, "Remove X", 3);
        AssertJUnit.assertEquals("three mana", 3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("U and/or B only", 3, pool(me, (byte) ManaAtom.BLUE) + pool(me, (byte) ManaAtom.BLACK));
        AssertJUnit.assertEquals("removed three", 0, current(reef).getCounters(CounterEnumType.STORAGE));
        newGame();
        swamps(2);
        final Card cycled = hand("Dreadship Reef", me);
        activate(cycled, "Cycling");
        AssertJUnit.assertTrue(in(cycled, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
    }

    @Test
    public void drownyardTemple() {
        newGame();
        swamps(3);
        final Card temple = grave("Drownyard Temple", me);
        activate(temple, "from your graveyard to the battlefield");
        AssertJUnit.assertTrue("returned to the battlefield", in(temple, ZoneType.Battlefield));
        AssertJUnit.assertTrue("tapped", current(temple).isTapped());
        AssertJUnit.assertEquals("paid 3", 3, tappedLands(me) - 1);
        current(temple).setTapped(false);
        mana(temple, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
    }

    @Test
    public void echoingDeeps() {
        newGame();
        final Card ruin = grave("Buried Ruin", me);
        grave("Alchemists Vial", me);
        choices(me).replace = true;
        choices(me).prefer = called("Buried Ruin");
        final Card copy = enter("Echoing Deeps", me);
        AssertJUnit.assertEquals("enters as a copy of Buried Ruin", "Buried Ruin", current(copy).getName());
        AssertJUnit.assertTrue("it has its abilities", current(copy).getAllSpellAbilities().stream()
                .anyMatch(sa -> sa.getDescription().contains("Return target artifact card")));
        AssertJUnit.assertNotNull(ruin);
        // Declined: it stays Echoing Deeps
        newGame();
        grave("Buried Ruin", me);
        choices(me).replace = false;
        final Card deeps = enter("Echoing Deeps", me);
        AssertJUnit.assertEquals("Echoing Deeps", current(deeps).getName());
        mana(deeps, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        // Only a land card: a creature card in the graveyard can't be copied
        newGame();
        grave("Woolly Thoctar", me);
        choices(me).replace = true;
        final Card none = enter("Echoing Deeps", me);
        AssertJUnit.assertEquals("Echoing Deeps", current(none).getName());
        // A land card in the opponent's graveyard
        newGame();
        grave("Buried Ruin", opp);
        choices(me).replace = true;
        choices(me).prefer = called("Buried Ruin");
        final Card theirs = enter("Echoing Deeps", me);
        AssertJUnit.assertEquals("any graveyard", "Buried Ruin", current(theirs).getName());
    }

    @Test
    public void electrostaticPummeler() {
        newGame();
        final Card pummeler = enter("Electrostatic Pummeler", me);
        AssertJUnit.assertEquals("EEE", 3, energy());
        AssertJUnit.assertEquals(101, pt(current(pummeler)));
        activate(pummeler, "gets +X/+X");
        AssertJUnit.assertEquals("paid EEE", 0, energy());
        AssertJUnit.assertEquals("+1/+1: X is its power", 202, pt(current(pummeler)));
        AssertJUnit.assertFalse("no energy left", canPlay(ability(current(pummeler), "gets +X/+X")));
        me.setCounters(CounterEnumType.ENERGY, 3);
        activate(pummeler, "gets +X/+X");
        AssertJUnit.assertEquals("+2/+2 now", 404, pt(current(pummeler)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(pummeler)));
    }

    @Test
    public void everglades() {
        final Card land = bounceLand("Everglades");
        mana(land, "Add");
        AssertJUnit.assertEquals("BB", 2, pool(me, (byte) ManaAtom.BLACK));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        newGame();
        swamps(1);
        choices(me).prefer = called("Swamp");
        final Card everglades = enter("Everglades", me);
        AssertJUnit.assertTrue(wardStops(everglades, 1));
        AssertJUnit.assertFalse(wardStops(everglades, 2));
    }

    @Test
    public void exoticOrchard() {
        newGame();
        final Card orchard = enter("Exotic Orchard", me);
        lands("Forest", 1, me);
        lands("Mountain", 1, opp);
        mana(orchard, "any color");
        AssertJUnit.assertEquals("a color an opponent's land could produce: R", 1, pool(me, (byte) ManaAtom.RED));
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        current(orchard).setTapped(false);
        lands("Swamp", 1, opp);
        for (int i = 0; i < 5; i++) {
            mana(orchard, "any color");
            current(orchard).setTapped(false);
        }
        AssertJUnit.assertEquals("five more mana", 5, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("only R or B", 5, pool(me, (byte) ManaAtom.RED) + pool(me, (byte) ManaAtom.BLACK));
        AssertJUnit.assertEquals("never G (my own Forest)", 0, pool(me, (byte) ManaAtom.GREEN));
    }

    @Test
    public void fieldOfRuin() {
        newGame();
        swamps(2);
        final Card field = enter("Field of Ruin", me);
        mana(field, "{C}");
        AssertJUnit.assertEquals(1, pool(me, COLORLESS));
        current(field).setTapped(false);
        final Card vein = enter("Crystal Vein", opp);
        final Card mountain = lands("Mountain", 1, opp).get(0);
        final SpellAbility sa = ability(current(field), "Destroy target non-basic-typed land");
        AssertJUnit.assertTrue(canTarget(sa, me, current(vein)));
        AssertJUnit.assertFalse("not a basic land", canTarget(sa, me, current(mountain)));
        AssertJUnit.assertFalse("not my own", canTarget(sa, me, current(field)));
        library(me, "Swamp");
        library(opp, "Forest");
        activate(field, "Destroy target non-basic-typed land", current(vein));
        AssertJUnit.assertTrue("destroyed", in(vein, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed", in(field, ZoneType.Graveyard));
        AssertJUnit.assertEquals("I found a basic land", 3, countNamed(me, ZoneType.Battlefield, "Swamp"));
        AssertJUnit.assertEquals("the opponent did too", 1, countNamed(opp, ZoneType.Battlefield, "Forest"));
    }

    @Test
    public void fireDiamond() {
        newGame();
        lands("Mountain", 2, me);
        final Card diamond = enter("Fire Diamond", me);
        AssertJUnit.assertTrue("enters tapped", current(diamond).isTapped());
        AssertJUnit.assertEquals("sacrificed a land", 1, countNamed(me, ZoneType.Battlefield, "Mountain"));
        current(diamond).setTapped(false);
        mana(diamond, "Add");
        AssertJUnit.assertEquals("RR", 2, pool(me, (byte) ManaAtom.RED));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        destroy(diamond);
        AssertJUnit.assertTrue("indestructible", in(diamond, ZoneType.Battlefield));
    }

    @Test
    public void fistOfSuns() {
        newGame();
        for (final String l : List.of("Plains", "Island", "Swamp", "Mountain", "Forest")) {
            lands(l, 1, me);
        }
        final Card fist = enter("Fist of Suns", me);
        final Card forge = hand("Darksteel Forge", me);
        final SpellAbility alt = current(forge).getAllPossibleAbilities(me, false).stream()
                .filter(sa -> sa.isSpell() && sa.getPayCosts().getTotalMana() != null && sa.getPayCosts().getTotalMana().getCMC() == 5
                        && sa.getPayCosts().getTotalMana().toString().contains("W"))
                .findFirst().orElseThrow(() -> new AssertionError("no WUBRG way to cast it"));
        cast(me, alt, null);
        AssertJUnit.assertTrue("cast for WUBRG instead of 9", in(forge, ZoneType.Battlefield));
        AssertJUnit.assertEquals(5, tappedLands(me));
        AssertJUnit.assertNotNull(fist);
        // Without all five colors the cost can't be paid
        newGame();
        lands("Plains", 5, me);
        enter("Fist of Suns", me);
        final Card forge2 = hand("Darksteel Forge", me);
        AssertJUnit.assertFalse("WUBRG needs every color", current(forge2).getAllPossibleAbilities(me, false).stream()
                .anyMatch(sa -> sa.isSpell() && canPay(sa)));
    }

    @Test
    public void flayerHusk() {
        newGame();
        swamps(5);
        final Card husk = hand("Flayer Husk", me);
        cast(husk);
        AssertJUnit.assertEquals("a Germ token", 1, tokens(me).size());
        final Card germ = tokens(me).get(0);
        AssertJUnit.assertEquals("attached to it", germ, current(husk).getEquipping());
        AssertJUnit.assertEquals("0/0 + 1/+1", 101, pt(current(germ)));
        AssertJUnit.assertTrue("a black Phyrexian Germ", germ.getType().hasSubtype("Germ") && germ.getColor().hasBlack());
        final Card elf = creature("Arbor Elf", me);
        activate(husk, "Equip", elf);
        AssertJUnit.assertEquals("moved to the elf: 2/2", 202, pt(current(elf)));
        AssertJUnit.assertEquals("paid 1 + 2", 3, tappedLands(me));
        // 2, Sacrifice: regenerate equipped creature
        activate(husk, "Regenerate equipped creature");
        AssertJUnit.assertTrue("sacrificed", in(husk, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 2 more", 5, tappedLands(me));
        kill(elf);
        AssertJUnit.assertTrue("the elf regenerated", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertTrue("tapped", current(elf).isTapped());
    }

    @Test
    public void fleetfeatherSandals() {
        newGame();
        swamps(4);
        final Card sandals = hand("Fleetfeather Sandals", me);
        cast(sandals);
        final Card thoctar = enter("Woolly Thoctar", me);
        AssertJUnit.assertFalse(current(thoctar).hasKeyword(Keyword.HASTE));
        activate(sandals, "Equip {1}", thoctar);
        AssertJUnit.assertEquals(2, tappedLands(me));
        AssertJUnit.assertTrue("haste", current(thoctar).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse("no flying yet", current(thoctar).hasKeyword(Keyword.FLYING));
        activate(sandals, "gains");
        AssertJUnit.assertTrue("flying", current(thoctar).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("paid 2", 4, tappedLands(me));
        // Ward 1: with no spare land the opponent's spell is countered, with one it resolves
        AssertJUnit.assertTrue("ward 1: no spare land", touchStopped(thoctar, 0));
        AssertJUnit.assertFalse("one spare land", touchStopped(thoctar, 1));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("flying lasts this turn only", current(thoctar).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue("haste stays", current(thoctar).hasKeyword(Keyword.HASTE));
    }

    @Test
    public void frogmite() {
        newGame();
        final Card frog = hand("Frogmite", me);
        swamps(2);
        AssertJUnit.assertFalse("no artifacts: costs 4", canPay(frog.getFirstSpellAbility()));
        creature("Ornithopter", me);
        AssertJUnit.assertFalse("one artifact: costs 3", canPay(frog.getFirstSpellAbility()));
        creature("Ornithopter", me);
        AssertJUnit.assertTrue("two artifacts: costs 2", canPay(frog.getFirstSpellAbility()));
        cast(frog);
        AssertJUnit.assertTrue(in(frog, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tappedLands(me));
        AssertJUnit.assertEquals(202, pt(current(frog)));
    }
}
