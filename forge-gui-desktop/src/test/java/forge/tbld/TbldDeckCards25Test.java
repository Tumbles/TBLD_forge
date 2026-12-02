package forge.tbld;

import forge.ai.ComputerUtilMana;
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

/**
 * TBLD mechanics Reflex (cast at flash speed for the reflex cost), Journey (exile the top card of your library; whenever
 * a creature you control deals combat damage to an opponent, put a journeyed card into your hand) and Shift (cast face
 * down as a 1/2 for 2; turn face up for the shift cost if it isn't summoning sick), and the cards that use them.
 */
public class TbldDeckCards25Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Angel of Finality", "Bar the Way", "Bramblewood Elves", "Capture Soul", "Combat Reflexes", "Conclaves Call",
            "Dead Weight", "Deepwood Scout", "Diviner en-Kor", "Dustpaw Trader", "Flurry of Fists", "Hail of Daggers",
            "Harbinger of the Perfect", "Jadelight Voyager", "Keeper of Antiquities", "Kozileks Seeker", "Last of Us", "Massive Growth Spurt",
            "Metamorphic Alteration", "Minotaur Savant", "One on One", "Pilgrims Ward", "Ponyback Brigade", "Protean Mauler",
            "Ral Zarek Explosive Intellect", "Sanctums Light", "Slickshot Lockpicker", "The Road Ahead",
            "Timberwatch Captain", "Vastwood Archdruid", "Watering Hole");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    // ---------------------------------------------------------------- Reflex

    private SpellAbility reflex(final Card c) {
        return current(c).getSpellAbilities().stream().filter(SpellAbility::isReflex).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no reflex spell"));
    }

    /** The reflex spell costs exactly this and can be cast at flash speed; the normal spell can't. */
    private void assertReflex(final Card c, final String cost) {
        final SpellAbility r = reflex(c);
        r.setActivatingPlayer(me);
        AssertJUnit.assertEquals("reflex cost", new forge.game.cost.Cost(cost, false).getTotalMana().getShortString(),
                r.getPayCosts().getTotalMana().getShortString());
        AssertJUnit.assertTrue("reflex: flash speed", r.withFlash(current(c), me));
        final SpellAbility normal = current(c).getFirstSpellAbility();
        normal.setActivatingPlayer(me);
        AssertJUnit.assertFalse("normal cast: not flash speed", normal.withFlash(current(c), me));
    }

    /** Moves play to the opponent's upkeep, where only flash-speed spells can be cast. */
    private void toOpponentsTurn() {
        playUntil(opp, PhaseType.UPKEEP);
    }

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    @Test
    public void reflexCastAtFlashSpeed() {
        newGame();
        toOpponentsTurn();
        final Card ds = hand("Dead Weight", me);
        final SpellAbility normal = current(ds).getFirstSpellAbility();
        normal.setActivatingPlayer(me);
        AssertJUnit.assertFalse("normal spell: sorcery timing", normal.canCastTiming(me));
        final SpellAbility r = reflex(ds);
        r.setActivatingPlayer(me);
        AssertJUnit.assertTrue("reflex spell: flash timing", r.canCastTiming(me));
    }

    @Test
    public void captureSoul() {
        newGame();
        final Card mine = creature("Arbor Elf", me);
        final Card small = creature("Woolly Thoctar", opp);
        final Card big = creature("Deadbridge Goliath", opp);
        toOpponentsTurn();
        lands("Plains", 2, me);
        final Card cs = hand("Capture Soul", me);
        assertReflex(cs, "W W");
        choices(me).targets = List.of(small);
        cast(me, reflex(cs), targeting(mine));
        choices(me).targets = null;
        AssertJUnit.assertEquals("paid WW", 2, tapped(me));
        AssertJUnit.assertTrue(in(small, ZoneType.Exile));
        AssertJUnit.assertTrue(in(big, ZoneType.Battlefield));
        AssertJUnit.assertEquals("+1/+1 counter on enchanted creature", 1, p1p1(current(mine)));
        game.getAction().destroy(current(cs), null, false, null);
        resolve();
        AssertJUnit.assertTrue("returns when this leaves", in(small, ZoneType.Battlefield));

        // mana value 4 can't be targeted; enchant only a creature you control
        newGame();
        final Card mine2 = creature("Arbor Elf", me);
        final Card big2 = creature("Deadbridge Goliath", opp);
        lands("Plains", 1, me);
        final Card cs2 = hand("Capture Soul", me);
        cast(cs2, mine2);
        final Card theirs = creature("Arbor Elf", opp);
        AssertJUnit.assertTrue(in(big2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("nothing exiled, no counter", 0, p1p1(current(mine2)));
        final SpellAbility s = hand("Capture Soul", me).getFirstSpellAbility();
        s.setActivatingPlayer(me);
        AssertJUnit.assertFalse("enchant creature you control", s.canTarget(theirs));
    }

    @Test
    public void combatReflexes() {
        newGame();
        final Card c = creature("Arbor Elf", me);
        final int p = c.getNetPower();
        lands("Mountain", 3, me);
        final Card cr = hand("Combat Reflexes", me);
        assertReflex(cr, "R R");
        cast(cr, c);
        AssertJUnit.assertEquals(p + 2, current(c).getNetPower());
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.FIRST_STRIKE));
        activate(cr, "Return this");
        AssertJUnit.assertTrue(in(cr, ZoneType.Hand));
        AssertJUnit.assertEquals(p, current(c).getNetPower());
    }

    @Test
    public void conclavesCall() {
        newGame();
        final Card a = creature("Arbor Elf", me);
        a.setTapped(true);
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        final Card cc = hand("Conclaves Call", me);
        assertReflex(cc, "GW GW GW");
        cast(cc);
        AssertJUnit.assertFalse("untapped", current(a).isTapped());
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertTrue(t.getType().hasCreatureType("Centaur") && t.isGreen());
        AssertJUnit.assertEquals(3, t.getNetPower());
        AssertJUnit.assertEquals(2, t.getNetToughness());
    }

    @Test
    public void divinerEnKor() {
        newGame();
        assertReflex(hand("Diviner en-Kor", me), "2 W");
        final int[] scry = new int[1];
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onScry(final forge.game.event.GameEventScry e) {
                scry[0] += e.toTop() + e.toBottom();
            }
        });
        choices(me).modes.add("Scry 3");
        enter("Diviner en-Kor", me);
        AssertJUnit.assertEquals("scry 3", 3, scry[0]);

        newGame();
        final Card t = creature("Arbor Elf", opp);
        choices(me).modes.add("lifelink");
        choices(me).targets = List.of(t);
        enter("Diviner en-Kor", me);
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.LIFELINK));

        newGame();
        final Card died = creature("Arbor Elf", me);
        kill(died);
        grave("Woolly Thoctar", me);
        choices(me).modes.add("Return a creature");
        choices(me).prefer = x -> true;
        enter("Diviner en-Kor", me);
        AssertJUnit.assertTrue("died this turn: returned", me.getCardsIn(ZoneType.Battlefield).stream().anyMatch(x -> named(x, "Arbor Elf")));
        AssertJUnit.assertFalse("put in the graveyard without dying: not returned",
                me.getCardsIn(ZoneType.Battlefield).stream().anyMatch(x -> named(x, "Woolly Thoctar")));
    }

    @Test
    public void deadWeight() {
        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        final int p = t.getNetPower();
        final int d = t.getNetToughness();
        lands("Swamp", 1, me);
        final Card dw = hand("Dead Weight", me);
        assertReflex(dw, "B B");
        cast(dw, t);
        AssertJUnit.assertEquals(p - 2, current(t).getNetPower());
        AssertJUnit.assertEquals(d - 2, current(t).getNetToughness());
    }

    @Test
    public void flurryOfFists() {
        newGame();
        lands("Plains", 4, me);
        final Card f = hand("Flurry of Fists", me);
        assertReflex(f, "1 W W");
        cast(hand("Sanctums Light", me));
        cast(f);
        AssertJUnit.assertEquals("one token plus a storm copy", 2, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertTrue(t.getType().hasCreatureType("Monk") && t.isWhite() && t.hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertEquals(1, t.getNetPower());

        newGame();
        toOpponentsTurn();
        lands("Plains", 3, me);
        cast(me, reflex(hand("Flurry of Fists", me)), null);
        AssertJUnit.assertEquals("cast at flash speed for 1WW", 3, tapped(me));
        AssertJUnit.assertEquals(1, tokens(me).size());
    }

    @Test
    public void hailOfDaggers() {
        newGame();
        final Card mine = creature("Arbor Elf", me);
        final Card small = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        final int bp = big.getNetPower();
        toOpponentsTurn();
        lands("Swamp", 6, me);
        final Card h = hand("Hail of Daggers", me);
        assertReflex(h, "3 B B B");
        final int life = me.getLife();
        cast(me, reflex(h), null);
        AssertJUnit.assertEquals(6, tapped(me));
        AssertJUnit.assertTrue(in(small, ZoneType.Graveyard));
        AssertJUnit.assertEquals(bp - 3, current(big).getNetPower());
        AssertJUnit.assertTrue("mine unharmed", in(mine, ZoneType.Battlefield));
        AssertJUnit.assertEquals(life - 3, me.getLife());
    }

    @Test
    public void massiveGrowthSpurt() {
        newGame();
        final Card c = creature("Arbor Elf", me);
        final int p = c.getNetPower();
        lands("Forest", 1, me);
        final Card m = hand("Massive Growth Spurt", me);
        assertReflex(m, "G G");
        cast(m, c);
        AssertJUnit.assertEquals("+3/+3 this turn and +1/+1", p + 4, current(c).getNetPower());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("+1/+1 stays", p + 1, current(c).getNetPower());
    }

    @Test
    public void metamorphicAlteration() {
        newGame();
        final Card mine = creature("Arbor Elf", me);
        creature("Woolly Thoctar", opp);
        lands("Island", 3, me);
        final Card ma = hand("Metamorphic Alteration", me);
        assertReflex(ma, "U U");
        choices(me).prefer = x -> named(x, "Woolly Thoctar") || x == current(mine);
        cast(ma, mine);
        AssertJUnit.assertEquals("a copy of the chosen creature", "Woolly Thoctar", current(mine).getName());
        untapAll(me);
        lands("Island", 2, me);
        final Card mine2 = creature("Ornithopter", me);
        choices(me).prefer = x -> named(x, "Woolly Thoctar") || x == current(mine2);
        activate(ma, "Exile this");
        final Card back = me.getCardsIn(ZoneType.Battlefield).stream().filter(x -> named(x, "Metamorphic Alteration"))
                .findFirst().orElseThrow(() -> new AssertionError("returned to play"));
        AssertJUnit.assertNotNull("attached to a creature", back.getEnchantingCard());
    }

    @Test
    public void ralZarek() {
        newGame();
        final Card ral = creature("Ral Zarek Explosive Intellect", me);
        assertReflex(hand("Ral Zarek Explosive Intellect", me), "4 UR UR");
        final Card s = grave("Sanctums Light", me);
        resolve();
        AssertJUnit.assertFalse("not attacked: no flashback", current(s).hasKeyword(Keyword.FLASHBACK));
        attack(me, null, ral);
        resolve();
        AssertJUnit.assertTrue("attacked: flashback", current(s).getKeywords().stream().anyMatch(k -> k.getOriginal().startsWith("Flashback")));
        lands("Plains", 1, me);
        final int life = me.getLife();
        cast(me, alternative(s, SpellAbility::isFlashback), null);
        AssertJUnit.assertEquals("flashback cost W = its mana cost", life + 5, me.getLife());
        AssertJUnit.assertTrue(in(s, ZoneType.Exile));
    }

    @Test
    public void slickshotLockpicker() {
        newGame();
        lands("Island", 3, me);
        final Card s = grave("Sanctums Light", me);
        final Card sl = hand("Slickshot Lockpicker", me);
        assertReflex(sl, "1 U");
        choices(me).targets = List.of(s);
        cast(sl);
        AssertJUnit.assertTrue("normal cast: stays", in(sl, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(s).getKeywords().stream().anyMatch(k -> k.getOriginal().startsWith("Flashback")));

        newGame();
        final Card s2 = grave("Sanctums Light", me);
        toOpponentsTurn();
        lands("Island", 2, me);
        final Card sl2 = hand("Slickshot Lockpicker", me);
        choices(me).targets = List.of(s2);
        cast(me, reflex(sl2), null);
        AssertJUnit.assertEquals(2, tapped(me));
        AssertJUnit.assertTrue("cast for its reflex cost: sacrificed", in(sl2, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(s2).getKeywords().stream().anyMatch(k -> k.getOriginal().startsWith("Flashback")));

        newGame();
        lands("Island", 3, me);
        final Card sl3 = hand("Slickshot Lockpicker", me);
        cast(me, alternative(sl3, SpellAbility::isPlotting), null);
        AssertJUnit.assertTrue("plotted for 2U", in(sl3, ZoneType.Exile) && current(sl3).isPlotted());
    }

    // ---------------------------------------------------------------- Journey

    private List<Card> journeyed(final Player p) {
        final List<Card> out = new ArrayList<>();
        for (final Card c : game.getCardsIn(ZoneType.Exile)) {
            if (c.isJourneyed() && c.getOwner().equals(p)) {
                out.add(c);
            }
        }
        return out;
    }

    @Test
    public void sanctumsLightAndJourney() {
        newGame();
        library(me, "Ornithopter");
        lands("Plains", 1, me);
        final int life = me.getLife();
        cast(hand("Sanctums Light", me));
        AssertJUnit.assertEquals(life + 5, me.getLife());
        AssertJUnit.assertEquals("the top card journeyed", 1, journeyed(me).size());
        AssertJUnit.assertEquals("Ornithopter", journeyed(me).get(0).getName());
        AssertJUnit.assertTrue("the journey rule", me.isCardInCommand("Journey"));

        // a creature I control deals combat damage to an opponent: a journeyed card goes to my hand
        final Card a = creature("Arbor Elf", me);
        final int hand = count(me, ZoneType.Hand);
        attack(me, null, a);
        AssertJUnit.assertEquals(0, journeyed(me).size());
        AssertJUnit.assertEquals(hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(me.getCardsIn(ZoneType.Hand).stream().anyMatch(x -> named(x, "Ornithopter")));

        // non-combat damage doesn't count, nor does damage from the opponent's creature
        lands("Plains", 1, me);
        cast(hand("Sanctums Light", me));
        AssertJUnit.assertEquals(1, journeyed(me).size());
        damage(current(a), opp, 1, false);
        AssertJUnit.assertEquals("non-combat damage", 1, journeyed(me).size());
        final Card theirs = creature("Arbor Elf", opp);
        damage(theirs, me, 1, true);
        AssertJUnit.assertEquals("their creature", 1, journeyed(me).size());
        AssertJUnit.assertTrue("only one journey rule", me.getCardsIn(ZoneType.Command).stream().filter(x -> named(x, "Journey")).count() == 1);
    }

    @Test
    public void barTheWay() {
        newGame();
        lands("Island", 4, me);
        lands("Plains", 1, opp);
        final Card spell = hand("Sanctums Light", opp);
        final int life = opp.getLife();
        put(opp, spell.getFirstSpellAbility(), null);
        cast(hand("Bar the Way", me), game.getStack().peekAbility());
        AssertJUnit.assertEquals("countered", life, opp.getLife());
        AssertJUnit.assertTrue(in(spell, ZoneType.Graveyard));
        AssertJUnit.assertEquals("journey three times", 3, journeyed(me).size());
    }

    @Test
    public void dustpawTrader() {
        newGame();
        final Card d = creature("Dustpaw Trader", me);
        lands("Plains", 4, me);
        activate(d, "Journey");
        AssertJUnit.assertEquals(1, journeyed(me).size());
        final SpellAbility ab = ability(current(d), "Journey");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertFalse("once each turn", ab.canPlay());
        toOpponentsTurn();
        final SpellAbility ab2 = ability(current(d), "Journey");
        ab2.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not at flash speed", ab2.canPlay());
    }

    @Test
    public void jadelightVoyager() {
        newGame();
        creature("Jadelight Voyager", me);
        AssertJUnit.assertEquals(0, journeyed(me).size());
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("journey at my beginning of combat", 1, journeyed(me).size());
        playUntil(opp, PhaseType.MAIN2);
        AssertJUnit.assertEquals("not on the opponent's turn", 1, journeyed(me).size());
    }

    @Test
    public void keeperOfAntiquities() {
        newGame();
        final Card s = grave("Sanctums Light", me);
        choices(me).targets = List.of(s);
        final Card k = enter("Keeper of Antiquities", me);
        choices(me).targets = null;
        AssertJUnit.assertEquals("put on top, then journeyed", 1, journeyed(me).size());
        AssertJUnit.assertEquals("Sanctums Light", journeyed(me).get(0).getName());
        final int p = current(k).getNetPower();
        lands("Plains", 1, me);
        cast(hand("Sanctums Light", me));
        AssertJUnit.assertEquals("prowess", p + 1, current(k).getNetPower());
    }

    @Test
    public void lastOfUs() {
        newGame();
        final Card m1 = creature("Arbor Elf", me);
        final Card m2 = creature("Ornithopter", me);
        final Card o1 = creature("Woolly Thoctar", opp);
        final Card o2 = creature("Arbor Elf", opp);
        choices(me).prefer = x -> x == current(m2);
        choices(opp).prefer = x -> x == current(o1);
        lands("Plains", 3, me);
        cast(hand("Last of Us", me));
        AssertJUnit.assertTrue(in(m2, ZoneType.Battlefield) && in(o1, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(m1, ZoneType.Graveyard) && in(o2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, journeyed(me).size());
    }

    @Test
    public void oneOnOne() {
        newGame();
        enter("One on One", me);
        AssertJUnit.assertEquals("journey twice", 2, journeyed(me).size());
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Ornithopter", me);
        attack(me, null, a);
        AssertJUnit.assertEquals("attacked alone", 1, p1p1(current(a)));
        AssertJUnit.assertEquals("combat damage: a journeyed card to hand", 1, journeyed(me).size());
        playUntil(me, PhaseType.MAIN1);
        attack(me, null, current(a), current(b));
        AssertJUnit.assertEquals("not alone", 1, p1p1(current(a)));
        AssertJUnit.assertEquals(0, p1p1(current(b)));
    }

    @Test
    public void pilgrimsWard() {
        newGame();
        enter("Pilgrims Ward", me);
        AssertJUnit.assertEquals(1, journeyed(me).size());
        final List<Card> plains = lands("Plains", 1, me);
        final Card s = hand("Sanctums Light", me);
        final SpellAbility sa = s.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("noncreature spell costs 1 more", ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false));
        final Card d = hand("Dustpaw Trader", me);
        final SpellAbility dsa = d.getFirstSpellAbility();
        dsa.setActivatingPlayer(me);
        AssertJUnit.assertTrue("creature spells don't", ComputerUtilMana.canPayManaCost(dsa.getPayCosts(), dsa, me, 0, false));
        lands("Plains", 1, me);
        AssertJUnit.assertTrue(ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false));
        AssertJUnit.assertEquals(1, plains.size());
    }

    @Test
    public void theRoadAhead() {
        newGame();
        final int plays = me.getMaxLandPlays();
        enter("The Road Ahead", me);
        AssertJUnit.assertEquals("an additional land each turn", plays + 1, me.getMaxLandPlays());
        lands("Forest", 1, me);
        resolve();
        choices(me).payUnless = true;
        enter("Forest", me);
        AssertJUnit.assertEquals("paid 1: journey", 1, journeyed(me).size());
        untapAll(me);
        choices(me).payUnless = false;
        enter("Forest", me);
        AssertJUnit.assertEquals("didn't pay: no journey", 1, journeyed(me).size());
        final Card f = enter("Forest", opp);
        AssertJUnit.assertTrue(in(f, ZoneType.Battlefield));
        AssertJUnit.assertEquals("opponent's land: nothing", 1, journeyed(me).size());
    }

    @Test
    public void wateringHole() {
        newGame();
        final Card land = lands("Forest", 1, me).get(0);
        final Card spare = lands("Forest", 1, me).get(0);
        cast(hand("Watering Hole", me), land);
        AssertJUnit.assertEquals(1, journeyed(me).size());
        AssertJUnit.assertTrue(current(land).getManaAbilities().stream().anyMatch(m -> m.getManaPart().isAnyMana()));
        untapAll(me);
        activate(land, "Journey");
        AssertJUnit.assertTrue("sacrificed", in(land, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(spare).isTapped());
        AssertJUnit.assertEquals(2, journeyed(me).size());
    }

    // ---------------------------------------------------------------- Shift

    private SpellAbility faceDown(final Card c) {
        return current(c).getSpellAbilities().stream().filter(SpellAbility::isCastFaceDown).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no shift spell"));
    }

    private SpellAbility faceUp(final Card c) {
        return current(c).getAllSpellAbilities().stream().filter(sa -> sa.hasParam("MorphUp")).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no shift face-up ability"));
    }

    /** Casts the card face down (2 mana), checks it is a 1/2 colourless creature that can't turn face up while sick. */
    private Card shiftDown(final String name) {
        final Card c = hand(name, me);
        lands("Wastes", 2, me);
        cast(me, faceDown(c), null);
        final Card fd = current(c);
        AssertJUnit.assertTrue(fd.isInZone(ZoneType.Battlefield) && fd.isFaceDown());
        AssertJUnit.assertEquals(1, fd.getNetPower());
        AssertJUnit.assertEquals(2, fd.getNetToughness());
        AssertJUnit.assertTrue(fd.getColor().isColorless());
        final SpellAbility up = faceUp(fd);
        up.setActivatingPlayer(me);
        AssertJUnit.assertFalse("summoning sick: can't turn face up", up.canPlay());
        return fd;
    }

    /** Turns the face-down card face up, paying its shift cost with these lands. */
    private Card shiftUp(final Card c, final String land, final int n) {
        current(c).setSickness(false);
        lands(land, n, me);
        cast(me, faceUp(c), null);
        AssertJUnit.assertFalse(current(c).isFaceDown());
        return current(c);
    }

    @Test
    public void angelOfFinality() {
        newGame();
        grave("Ornithopter", opp);
        grave("Arbor Elf", opp);
        final Card fd = shiftDown("Angel of Finality");
        AssertJUnit.assertEquals("face down: no enters trigger", 2, count(opp, ZoneType.Graveyard));
        choices(me).targets = List.of(opp);
        shiftUp(fd, "Plains", 1);
        AssertJUnit.assertEquals("turned face up: graveyard exiled", 0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(fd).hasKeyword(Keyword.FLYING));

        newGame();
        grave("Ornithopter", opp);
        choices(me).targets = List.of(opp);
        enter("Angel of Finality", me);
        AssertJUnit.assertEquals("enters: graveyard exiled", 0, count(opp, ZoneType.Graveyard));
    }

    @Test
    public void bramblewoodElves() {
        newGame();
        final Card fd = shiftDown("Bramblewood Elves");
        current(fd).setSickness(false);
        cast(me, faceUp(fd), null);
        AssertJUnit.assertEquals("shift 0; turned up: one mana of any color", 1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        final Card e = creature("Bramblewood Elves", me);
        creature("Arbor Elf", me);
        mana(e, "Add G");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(forge.card.MagicColor.GREEN));
        AssertJUnit.assertEquals("tapped two Elves", 2, me.getCreaturesInPlay().stream().filter(Card::isTapped).count());
    }

    @Test
    public void deepwoodScout() {
        newGame();
        library(me, "Arbor Elf", "Plains");
        final Card fd = shiftDown("Deepwood Scout");
        choices(me).prefer = x -> named(x, "Arbor Elf") || named(x, "Plains");
        shiftUp(fd, "Forest", 2);
        final List<Card> downs = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isFaceDown).toList();
        AssertJUnit.assertEquals(1, downs.size());
        final Card d = downs.get(0);
        AssertJUnit.assertEquals("Arbor Elf", d.getState(forge.card.CardStateName.Original).getName());
        AssertJUnit.assertEquals(1, d.getNetPower());
        AssertJUnit.assertEquals(2, d.getNetToughness());
        AssertJUnit.assertTrue(d.getColor().isColorless());
    }

    @Test
    public void kozileksSeeker() {
        newGame();
        library(me, "Ornithopter", "Arbor Elf");
        final Card seeker = creature("Kozileks Seeker", me);
        AssertJUnit.assertTrue(current(seeker).hasKeyword("Shift:5"));
        // a card that is not a colorless creature card is only put into play face down
        choices(me).prefer = x -> named(x, "Arbor Elf");
        damage(current(seeker), opp, 5, false);
        final List<Card> downs = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isFaceDown).toList();
        AssertJUnit.assertEquals(1, downs.size());
        final Card elf = downs.get(0);
        AssertJUnit.assertEquals(1, elf.getNetPower());
        AssertJUnit.assertEquals(2, elf.getNetToughness());
        AssertJUnit.assertEquals("Arbor Elf", elf.getState(forge.card.CardStateName.Original).getName());
        AssertJUnit.assertTrue("a green creature card can't be cast from play",
                elf.getAllPossibleAbilities(me, false).stream().noneMatch(a -> a.getMayPlay() != null));

        // a colorless creature card can be cast from play while it is face down: it is put on the stack, face up
        choices(me).prefer = x -> named(x, "Ornithopter");
        damage(current(seeker), opp, 5, false);
        final Card orn = me.getCardsIn(ZoneType.Battlefield).stream()
                .filter(c -> c.isFaceDown() && c.getState(forge.card.CardStateName.Original).getName().equals("Ornithopter"))
                .findFirst().orElseThrow(() -> new AssertionError("no face-down Ornithopter"));
        final SpellAbility sa = orn.getAllPossibleAbilities(me, false).stream().filter(a -> a.getMayPlay() != null)
                .findFirst().orElseThrow(() -> new AssertionError("can't cast the face-down Ornithopter from play"));
        sa.setActivatingPlayer(me);
        cast(me, sa, x -> { });
        final long faceUp = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Ornithopter") && !c.isFaceDown()).count();
        AssertJUnit.assertEquals("cast face up", 1, faceUp);
        AssertJUnit.assertTrue("the face-down card is gone",
                me.getCardsIn(ZoneType.Battlefield).stream().noneMatch(c -> c.isFaceDown()
                        && c.getState(forge.card.CardStateName.Original).getName().equals("Ornithopter")));
    }

    @Test
    public void harbingerOfThePerfect() {
        newGame();
        final Card fd = shiftDown("Harbinger of the Perfect");
        shiftUp(fd, "Forest", 1);
        creature("Arbor Elf", me);
        damage(current(fd), opp, 2, false);
        AssertJUnit.assertEquals("an Elf Warrior for each creature you control (2)", 2, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).getType().hasCreatureType("Warrior") && tokens(me).get(0).isGreen());
        damage(current(fd), current(tokens(me).get(0)), 2, false);
        AssertJUnit.assertTrue("damage to a creature: nothing", tokens(me).size() <= 2);
    }

    @Test
    public void minotaurSavant() {
        newGame();
        final Card s = grave("Sanctums Light", me);
        final Card fd = shiftDown("Minotaur Savant");
        choices(me).targets = List.of(s);
        choices(me).confirm = true;
        lands("Plains", 1, me);
        final int life = me.getLife();
        shiftUp(fd, "Mountain", 1);
        AssertJUnit.assertEquals("cast the sorcery from the graveyard", life + 5, me.getLife());
    }

    @Test
    public void ponybackBrigade() {
        newGame();
        final Card fd = shiftDown("Ponyback Brigade");
        AssertJUnit.assertEquals(0, tokens(me).size());
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        shiftUp(fd, "Swamp", 1);
        AssertJUnit.assertEquals(3, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertTrue(t.getType().hasCreatureType("Goblin") && t.isBlack() && t.hasKeyword(Keyword.MENACE));

        newGame();
        enter("Ponyback Brigade", me);
        AssertJUnit.assertEquals("enters: three Goblins", 3, tokens(me).size());
    }

    @Test
    public void proteanMauler() {
        newGame();
        final Card fd = shiftDown("Protean Mauler");
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card m = shiftUp(fd, "Wastes", 3);
        AssertJUnit.assertEquals("turned face up: five energy", 5, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue(m.hasKeyword(Keyword.TRAMPLE) && m.hasKeyword(Keyword.HEXPROOF));
        final Card t = creature("Arbor Elf", me);
        activate(m, "+1/+1 counter", t);
        AssertJUnit.assertEquals(1, p1p1(current(t)));
        AssertJUnit.assertEquals(4, me.getCounters(CounterEnumType.ENERGY));

        newGame();
        enter("Protean Mauler", me);
        AssertJUnit.assertEquals("enters: five energy", 5, me.getCounters(CounterEnumType.ENERGY));
    }

    @Test
    public void timberwatchCaptain() {
        newGame();
        final Card fd = shiftDown("Timberwatch Captain");
        final Card cap = shiftUp(fd, "Forest", 1);
        creature("Arbor Elf", me);
        final Card t = creature("Ornithopter", me);
        final int p = t.getNetPower();
        cap.setSickness(false);
        activate(cap, "Another target", t);
        AssertJUnit.assertEquals("+X/+X, X = Elves you control (2)", p + 2, current(t).getNetPower());
    }

    @Test
    public void vastwoodArchdruid() {
        newGame();
        final Card fd = shiftDown("Vastwood Archdruid");
        final Card a = shiftUp(fd, "Forest", 2);
        creature("Arbor Elf", me);
        creature("Bramblewood Elves", me);
        a.setSickness(false);
        mana(a, "Add an amount");
        AssertJUnit.assertEquals("G for each Elf (3)", 3, me.getManaPool().getAmountOfColor(forge.card.MagicColor.GREEN));
    }

    @Test
    public void shiftNotWhileSick() {
        newGame();
        final Card fd = shiftDown("Harbinger of the Perfect");
        playUntil(me, PhaseType.MAIN1);
        lands("Forest", 1, me);
        final SpellAbility up = faceUp(fd);
        up.setActivatingPlayer(me);
        AssertJUnit.assertTrue("next turn: can turn face up", up.canPlay());
    }
}
