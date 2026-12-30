package forge.tbld;

import forge.card.mana.ManaAtom;
import forge.game.GameActionUtil;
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

import java.util.List;

/**
 * Batch 30: cards unlocked by "a player of your choice adds" mana abilities and generic Phyrexian mana (H), the
 * Experience double-faced cards, and one-off cards (Root Charm, Domri, Teysa, Kinsey, Mox Crystal, Dueling Zone, ...).
 * Each test plays the card's abilities and checks the result against the card's picture.
 */
public class TbldDeckCards30Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Arcane Whorl", "Budding Chick", "Clachan Unity", "Domri Rade Wild Anarch", "Dueling Zone",
            "Elvish Nightblade", "Exava Witch of the Stage", "Feisty Runt", "Gentle Dustmouse", "Happy Paddler",
            "Hissing Ambusher", "Illicit Knowledge", "Kinsey Heart Wide Open", "Leyline Whomper", "Luxury Suite",
            "Morphic Pool", "Mox Crystal", "Negumas Creativity", "Nibbling Whelp", "Phyrexian Bauble",
            "Phyrexian Factory", "Praetors Crony", "Rejuvenating Springs", "Rock On", "Root Charm", "Sea of Clouds",
            "Shared Nightmare", "Slinking Spectre", "Spectator Seating", "Spire Garden", "Stinging Floater",
            "Sycophants Graft", "Teysa Syndicate Usurper", "Training Center", "Twisted Myr", "Undergrowth Stadium", "Vault of Champions");

    // ---------------------------------------------------------------- helpers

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

    private int pool(final Player p, final byte color) {
        return p.getManaPool().getAmountOfColor(color);
    }

    private static int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private SpellAbility stackSpell(final String name) {
        for (final forge.game.spellability.SpellAbilityStackInstance si : game.getStack()) {
            if (si.getSourceCard().getName().equals(name)) {
                return si.getSpellAbility();
            }
        }
        throw new AssertionError(name + " is not on the stack");
    }

    private void counters(final Card c, final int n) {
        current(c).addCounterInternal(CounterEnumType.P1P1, n, me, false, null, null);
        game.copyLastState();
    }

    /** Experience: an attack adds a +1/+1 counter; with three the counters are removed and the card transforms. */
    private Card growAndTransform(final Card c, final String back) {
        current(c).setSickness(false);
        attack(me, null, current(c));
        AssertJUnit.assertEquals("experience: a counter for attacking", 1, p1p1(current(c)));
        counters(c, 1);
        resolve();
        AssertJUnit.assertFalse("two counters: not yet", current(c).isTransformed());
        counters(c, 1);
        resolve();
        AssertJUnit.assertTrue("three counters: transformed", current(c).isTransformed());
        AssertJUnit.assertEquals(back, current(c).getName());
        AssertJUnit.assertEquals("counters removed", 0, p1p1(current(c)));
        return current(c);
    }

    // ---------------------------------------------------------------- "a player of your choice adds"

    private void choiceLand(final String name, final String a, final String b) {
        newGame();
        final Card land = enter(name, me);
        AssertJUnit.assertTrue(name + ": one opponent, enters tapped", current(land).isTapped());
        current(land).setTapped(false);
        for (final SpellAbility m : current(land).getManaAbilities()) {
            AssertJUnit.assertTrue("a mana ability (no stack)", m.isManaAbility());
        }
        choices(me).prefer = e -> e == opp;
        mana(current(land), "adds {" + a + "}");
        AssertJUnit.assertEquals(name + ": the opponent adds " + a, 1, pool(opp, ManaAtom.fromName(a.charAt(0))));
        AssertJUnit.assertEquals(0, me.getManaPool().totalMana());
        opp.getManaPool().clearPool(false);
        current(land).setTapped(false);
        choices(me).prefer = e -> e == me;
        mana(current(land), "adds {" + b + "}");
        AssertJUnit.assertEquals(name + ": I add " + b, 1, pool(me, ManaAtom.fromName(b.charAt(0))));
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(0, opp.getManaPool().totalMana());
    }

    @Test
    public void playerOfYourChoiceLands() {
        choiceLand("Luxury Suite", "B", "R");
        choiceLand("Rejuvenating Springs", "G", "U");
        choiceLand("Sea of Clouds", "W", "U");
        choiceLand("Spectator Seating", "R", "W");
        choiceLand("Spire Garden", "R", "G");
        choiceLand("Training Center", "U", "R");
        choiceLand("Undergrowth Stadium", "B", "G");
        choiceLand("Vault of Champions", "W", "B");
        choiceLand("Morphic Pool", "U", "B");
        // the mana pays a spell's cost while it is cast
        newGame();
        final Card suite = enter("Luxury Suite", me);
        current(suite).setTapped(false);
        final Card bolt = hand("Firebolt", me);
        cast(bolt, opp);
        AssertJUnit.assertEquals("Firebolt paid with Luxury Suite's R", 18, opp.getLife());
        AssertJUnit.assertTrue(current(suite).isTapped());
    }

    // ---------------------------------------------------------------- generic Phyrexian mana (H)

    @Test
    public void phyrexianBauble() {
        newGame();
        final Card bauble = enter("Phyrexian Bauble", me);
        final Card thopter = creature("Ornithopter", me);
        library(me, "Memnite");
        choices(me).confirm = true;
        choices(me).prefer = e -> e == current(thopter);
        final int hand = count(me, ZoneType.Hand);
        activate(bauble, "Draw a card");
        AssertJUnit.assertEquals("H paid with 2 life (no mana)", 18, me.getLife());
        AssertJUnit.assertTrue(in(bauble, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed Ornithopter", in(thopter, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, me.getPoisonCounters());
        AssertJUnit.assertEquals(1, opp.getPoisonCounters());
        // declined: no poison; H paid with one mana of any type when life can't pay
        newGame();
        final Card b2 = enter("Phyrexian Bauble", me);
        final Card swamp = lands("Swamp", 1, me).get(0);
        me.setLife(1, null);
        choices(me).confirm = false;
        activate(b2, "Draw a card");
        AssertJUnit.assertEquals("life 1: H paid with the Swamp", 1, me.getLife());
        AssertJUnit.assertTrue(current(swamp).isTapped());
        AssertJUnit.assertEquals(0, me.getPoisonCounters());
        AssertJUnit.assertEquals(0, opp.getPoisonCounters());
    }

    @Test
    public void praetorsCrony() {
        newGame();
        final Card c = hand("Praetors Crony", me);
        AssertJUnit.assertEquals(1, c.getCMC());
        AssertJUnit.assertTrue(c.hasFlashSupertype());
        cast(c);
        AssertJUnit.assertEquals("H paid with 2 life", 18, me.getLife());
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.VIGILANCE));
        newGame();
        lands("Mountain", 1, me);
        me.setLife(1, null);
        final Card c2 = hand("Praetors Crony", me);
        cast(c2);
        AssertJUnit.assertTrue("H paid with R", in(c2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, me.getLife());
    }

    @Test
    public void twistedMyr() {
        newGame();
        final Card myr = creature("Twisted Myr", me);
        AssertJUnit.assertEquals(4, myr.getCMC());
        final Card alloy = grave("Alloy Myr", me);
        lands("Swamp", 3, me);
        creature("Ornithopter", me);
        final SpellAbility cast = current(alloy).getFirstSpellAbility();
        cast.setActivatingPlayer(me);
        AssertJUnit.assertTrue("artifact creature cards in my graveyard can be cast", current(alloy).mayPlay(me).size() > 0);
        final Card theirs = grave("Alloy Myr", opp);
        AssertJUnit.assertTrue("not the opponent's", current(theirs).mayPlay(me).isEmpty());
        final SpellAbility may = forge.game.GameActionUtil.getAlternativeCosts(cast, me, false).stream().findFirst().orElse(null);
        AssertJUnit.assertNotNull("offered from the graveyard", may);
        may.setActivatingPlayer(me);
        cast(me, may, targeting());
        AssertJUnit.assertTrue(in(alloy, ZoneType.Battlefield));
        AssertJUnit.assertEquals("two artifacts sacrificed", 2, count(me, ZoneType.Graveyard));
    }

    @Test
    public void phyrexianFactory() {
        newGame();
        final Card f = enter("Phyrexian Factory", me);
        mana(current(f), "Add {C}");
        AssertJUnit.assertEquals(1, pool(me, (byte) ManaAtom.COLORLESS));
        me.getManaPool().clearPool(false);
        current(f).setTapped(false);
        AssertJUnit.assertFalse(current(f).isCreature());
        activate(f, "becomes a 2/2");
        AssertJUnit.assertEquals("HH paid with 4 life", 16, me.getLife());
        AssertJUnit.assertTrue(current(f).isCreature() && current(f).isArtifact() && current(f).isLand());
        AssertJUnit.assertTrue(current(f).getType().hasCreatureType("Phyrexian"));
        AssertJUnit.assertEquals(202, pt(current(f)));
        current(f).setSickness(false);
        attack(me, null, current(f));
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("toxic 2", 2, opp.getPoisonCounters());
    }

    // ---------------------------------------------------------------- one-off cards

    @Test
    public void rockOn() {
        newGame();
        final Card lazav = grave("Lazav Wearer of Faces", me);
        lands("Forest", 1, me);
        final Card r = hand("Rock On", me);
        AssertJUnit.assertTrue(r.hasFlashSupertype());
        cast(r, lazav);
        AssertJUnit.assertTrue(in(lazav, ZoneType.Hand));
        AssertJUnit.assertEquals("legendary: build hype", 1, tokens(me).size());
        final Card fan = tokens(me).get(0);
        AssertJUnit.assertTrue(fan.isTapped() && fan.getColor().hasRed() && fan.getType().hasCreatureType("Fan"));
        AssertJUnit.assertEquals(302, pt(fan));
        AssertJUnit.assertEquals(2, fan.getCounters(CounterEnumType.STUN));
        // not legendary: no hype
        newGame();
        final Card m = grave("Memnite", me);
        lands("Swamp", 1, me);
        cast(hand("Rock On", me), m);
        AssertJUnit.assertTrue(in(m, ZoneType.Hand));
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void elvishNightblade() {
        newGame();
        final Card c = hand("Elvish Nightblade", me);
        lands("Wastes", 2, me);
        cast(me, current(c).getSpellAbilities().stream().filter(SpellAbility::isCastFaceDown).findFirst().orElseThrow(), null);
        AssertJUnit.assertTrue(current(c).isFaceDown());
        current(c).setSickness(false);
        current(c).setTapped(true);
        lands("Swamp", 1, me);
        cast(me, current(c).getAllSpellAbilities().stream().filter(sa -> sa.hasParam("MorphUp")).findFirst().orElseThrow(), null);
        AssertJUnit.assertFalse(current(c).isFaceDown());
        AssertJUnit.assertFalse("untapped", current(c).isTapped());
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertEquals("regeneration shield", 1, current(c).getShieldCount());
        game.getAction().destroy(current(c), null, true, null);
        AssertJUnit.assertTrue("regenerated", in(c, ZoneType.Battlefield));
    }

    @Test
    public void kinseyHeartWideOpen() {
        newGame();
        final Card k = creature("Kinsey Heart Wide Open", me);
        AssertJUnit.assertEquals("constellation: itself", 1, tokens(me).size());
        enter("Cryptolith Rite", me);
        AssertJUnit.assertEquals("another enchantment", 2, tokens(me).size());
        enter("Cryptolith Rite", opp);
        AssertJUnit.assertEquals("not an opponent's", 2, tokens(me).size());
        enter("Cryptolith Rite", me);
        AssertJUnit.assertEquals(3, tokens(me).size());
        library(me, "Mardu Ascendancy", "Cryptolith Rite", "Memnite");
        choices(me).prefer = e -> named(e, "Cryptolith Rite") || named(e, "Mardu Ascendancy");
        final SpellAbility sa = ability(current(k), "Search your library");
        sa.setActivatingPlayer(me);
        sa.setXManaCostPaid(3);
        cast(me, sa, null);
        AssertJUnit.assertEquals("mana value 3: Mardu Ascendancy, not the Rite", 1, countNamed(me, ZoneType.Battlefield, "Mardu Ascendancy"));
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Battlefield, "Cryptolith Rite"));
        AssertJUnit.assertEquals("three Treasures sacrificed, a new one for the Ascendancy", 1,
                tokens(me).stream().filter(t -> t.getType().hasSubtype("Treasure")).count());
        AssertJUnit.assertTrue(current(k).isTapped());
    }

    @Test
    public void exavaWitchOfTheStage() {
        newGame();
        final Card t = creature("Woolly Thoctar", me);
        creature("Sisters of Stone Death", me);
        choices(me).targets = List.of(opp);
        final Card e = enter("Exava Witch of the Stage", me);
        AssertJUnit.assertTrue("nonlegendary sacrificed", in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals("its power, 6", 14, opp.getLife());
        AssertJUnit.assertTrue(in(e, ZoneType.Battlefield));
        // only legendary creatures: nothing sacrificed, no damage
        newGame();
        final Card s = creature("Sisters of Stone Death", me);
        choices(me).targets = List.of(opp);
        enter("Exava Witch of the Stage", me);
        AssertJUnit.assertTrue(in(s, ZoneType.Battlefield));
        AssertJUnit.assertEquals(20, opp.getLife());
        // encore: a token copy with haste
        newGame();
        final Card g = grave("Exava Witch of the Stage", me);
        creature("Memnite", me);
        lands("Swamp", 4, me);
        choices(me).targets = List.of(opp);
        choices(me).attackers = null;
        final SpellAbility enc = current(g).getAllSpellAbilities().stream().filter(sa -> sa.isKeyword(Keyword.ENCORE)).findFirst().orElseThrow();
        cast(me, enc, null);
        AssertJUnit.assertTrue(in(g, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("its enter trigger sacrificed Memnite", 0, countNamed(me, ZoneType.Battlefield, "Memnite"));
        AssertJUnit.assertEquals(19, opp.getLife());
    }

    @Test
    public void moxCrystal() {
        newGame();
        lands("Plains", 2, me);
        final Card mox = hand("Mox Crystal", me);
        final SpellAbility fromHand = mox.getFirstSpellAbility();
        fromHand.setActivatingPlayer(me);
        mox.setCastFrom(me.getZone(ZoneType.Hand));
        AssertJUnit.assertFalse("can't cast it from the hand", fromHand.checkRestrictions(mox, me));
        mox.setCastFrom(null);
        cast(me, current(mox).getAllSpellAbilities().stream().filter(SpellAbility::isForetelling).findFirst().orElseThrow(), null);
        AssertJUnit.assertTrue(in(mox, ZoneType.Exile) && current(mox).isForetold());
        AssertJUnit.assertEquals("2 paid to foretell", 2, tapped(me));
        playUntil(me, PhaseType.MAIN1);
        untapAll(me);
        cast(me, alternative(mox, SpellAbility::isForetold), null);
        AssertJUnit.assertTrue("cast from exile for 0", in(mox, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, tapped(me));
        // one mana ability: a color a land an opponent controls could produce
        AssertJUnit.assertEquals(1, current(mox).getManaAbilities().size());
        lands("Forest", 1, opp);
        lands("Island", 1, me);
        resolve();
        mana(current(mox), null);
        AssertJUnit.assertEquals("green, from the opponent's Forest", 1, pool(me, (byte) ManaAtom.GREEN));
        AssertJUnit.assertEquals("not blue from my own Island", 0, pool(me, (byte) ManaAtom.BLUE));
        AssertJUnit.assertTrue(current(mox).isTapped());
    }

    @Test
    public void leylineWhomper() {
        newGame();
        final Card w = creature("Leyline Whomper", me);
        AssertJUnit.assertEquals(4, current(w).getNetToughness());
        AssertJUnit.assertEquals(0, current(w).getNetPower());
        mana(lands("Mountain", 1, me).get(0), null);
        mana(lands("Forest", 1, me).get(0), null);
        mana(lands("Swamp", 1, me).get(0), null);
        game.getAction().checkStaticAbilities();
        AssertJUnit.assertEquals("red and green mana only", 2, current(w).getNetPower());
        me.getManaPool().clearPool(true);
        AssertJUnit.assertEquals("R kept", 1, pool(me, (byte) ManaAtom.RED));
        AssertJUnit.assertEquals("G kept", 1, pool(me, (byte) ManaAtom.GREEN));
        AssertJUnit.assertEquals("B lost", 0, pool(me, (byte) ManaAtom.BLACK));
        lands("Plains", 3, me);
        activate(w, "Regenerate");
        AssertJUnit.assertEquals("three lands sacrificed", 3, me.getCardsIn(ZoneType.Graveyard).stream().filter(Card::isLand).count());
        game.getAction().destroy(current(w), null, true, null);
        AssertJUnit.assertTrue("regenerated", in(w, ZoneType.Battlefield));
    }

    @Test
    public void rootCharm() {
        // a creature spell that can't be countered
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 2, me);
        lands("Plains", 1, me);
        lands("Island", 2, opp);
        final Card t = hand("Woolly Thoctar", me);
        put(me, t.getFirstSpellAbility(), null);
        final SpellAbility tsa = stackSpell("Woolly Thoctar");
        put(opp, hand("Essence Scatter", opp).getFirstSpellAbility(), targeting(tsa));
        choices(me).modes.add("can't be countered");
        cast(me, hand("Root Charm", me).getFirstSpellAbility(), targeting(tsa));
        AssertJUnit.assertTrue("not countered", in(t, ZoneType.Battlefield));
        // without it: countered
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        lands("Island", 2, opp);
        final Card t2 = hand("Woolly Thoctar", me);
        put(me, t2.getFirstSpellAbility(), null);
        cast(opp, hand("Essence Scatter", opp).getFirstSpellAbility(), targeting(stackSpell("Woolly Thoctar")));
        AssertJUnit.assertTrue("countered", in(t2, ZoneType.Graveyard));

        // the next time lands are destroyed by an opponent's spell: draw three
        newGame();
        lands("Forest", 1, me);
        lands("Mountain", 3, me);
        final List<Card> mine = lands("Island", 3, me);
        lands("Mountain", 6, opp);
        choices(me).modes.add("lands you control are destroyed");
        cast(hand("Root Charm", me));
        int hand = count(me, ZoneType.Hand);
        cast(hand("Stone Rain", me), mine.get(0));
        AssertJUnit.assertEquals("my own spell: no draw", hand, count(me, ZoneType.Hand));
        hand = count(me, ZoneType.Hand);
        cast(opp, hand("Stone Rain", opp).getFirstSpellAbility(), targeting(current(mine.get(1))));
        AssertJUnit.assertTrue(in(mine.get(1), ZoneType.Graveyard));
        AssertJUnit.assertEquals("an opponent's spell: draw three", hand + 3, count(me, ZoneType.Hand));
        cast(opp, hand("Stone Rain", opp).getFirstSpellAbility(), targeting(current(mine.get(2))));
        AssertJUnit.assertEquals("only the next time", hand + 3, count(me, ZoneType.Hand));

        // target creature with flying gets -3/-3 and loses flying
        newGame();
        lands("Forest", 1, me);
        final Card bird = creature("Ornithopter", opp);
        counters(bird, 3);
        final Card elf = creature("Arbor Elf", opp);
        final SpellAbility rc = hand("Root Charm", me).getFirstSpellAbility();
        choices(me).modes.add("loses flying");
        cast(me, rc, targeting(current(bird)));
        AssertJUnit.assertEquals(2, current(bird).getNetToughness());
        AssertJUnit.assertEquals(0, current(bird).getNetPower());
        AssertJUnit.assertFalse(current(bird).hasKeyword(Keyword.FLYING));
        final SpellAbility mode = hand("Root Charm", me).getFirstSpellAbility().getAdditionalAbilityList("Choices").get(2);
        mode.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not a creature without flying", mode.canTarget(current(elf)));
    }

    @Test
    public void arcaneWhorl() {
        newGame();
        lands("Mountain", 1, me);
        lands("Island", 5, me);
        choices(me).targets = List.of(opp);
        put(me, hand("Firebolt", me).getFirstSpellAbility(), targeting(opp));
        cast(me, hand("Arcane Whorl", me).getFirstSpellAbility(), targeting(stackSpell("Firebolt")));
        AssertJUnit.assertEquals("Firebolt and two copies", 14, opp.getLife());
        // replicate once: the copy of Arcane Whorl copies it twice more
        newGame();
        lands("Mountain", 1, me);
        lands("Island", 8, me);
        choices(me).targets = List.of(opp);
        choices(me).number = 1;
        put(me, hand("Firebolt", me).getFirstSpellAbility(), targeting(opp));
        cast(me, hand("Arcane Whorl", me).getFirstSpellAbility(), targeting(stackSpell("Firebolt")));
        AssertJUnit.assertEquals("Firebolt and four copies", 10, opp.getLife());
        // can't copy a spell with replicate
        newGame();
        lands("Island", 5, opp);
        lands("Mountain", 1, me);
        put(me, hand("Firebolt", me).getFirstSpellAbility(), targeting(opp));
        put(opp, hand("Arcane Whorl", opp).getFirstSpellAbility(), targeting(stackSpell("Firebolt")));
        final SpellAbility w = hand("Arcane Whorl", me).getFirstSpellAbility();
        w.setActivatingPlayer(me);
        AssertJUnit.assertFalse(w.canTarget(game.getStack().peekAbility()));
    }

    @Test
    public void teysaSyndicateUsurper() {
        newGame();
        final Card teysa = creature("Teysa Syndicate Usurper", me);
        final Card m1 = creature("Memnite", me);
        choices(me).modes.add("return that card");
        kill(m1);
        AssertJUnit.assertTrue("exiled", in(m1, ZoneType.Exile));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("returned at the end step", in(m1, ZoneType.Hand));
        // second mode: a Treasure and a Spirit
        playUntil(me, PhaseType.MAIN1);
        choices(me).modes.clear();
        choices(me).modes.addAll(List.of("Treasure", "Treasure", "Treasure"));
        final Card m2 = creature("Memnite", opp);
        kill(m2);
        AssertJUnit.assertTrue("an opponent's creature too", in(m2, ZoneType.Exile));
        final Card m3 = creature("Alloy Myr", me);
        kill(m3);
        AssertJUnit.assertTrue(in(m3, ZoneType.Exile));
        AssertJUnit.assertEquals(tokens(me).toString(), 4, tokens(me).size());
        AssertJUnit.assertEquals(2, tokens(me).stream().filter(t -> t.getType().hasCreatureType("Spirit")).count());
        AssertJUnit.assertEquals(2, tokens(me).stream().filter(t -> t.getType().hasSubtype("Treasure")).count());
        // a token dying doesn't trigger
        final int exiled = count(me, ZoneType.Exile);
        kill(tokens(me).stream().filter(t -> t.getType().hasCreatureType("Spirit")).findFirst().orElseThrow());
        AssertJUnit.assertEquals(exiled, count(me, ZoneType.Exile));
        kill(creature("Memnite", me));
        // sacrifice two Spirits: exile Teysa, back at the end step
        choices(me).confirm = true;
        activate(teysa, "You may exile this");
        AssertJUnit.assertTrue(in(teysa, ZoneType.Exile));
        AssertJUnit.assertEquals(0, tokens(me).stream().filter(t -> t.getType().hasCreatureType("Spirit")).count());
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("back in play", in(teysa, ZoneType.Battlefield));
        AssertJUnit.assertEquals(me, current(teysa).getController());
    }

    @Test
    public void domriRadeWildAnarch() {
        newGame();
        choices(me).payUnless = true;
        final Card d = enter("Domri Rade Wild Anarch", me);
        AssertJUnit.assertEquals("riot's counter plus one", 2, p1p1(current(d)));
        choices(me).payUnless = null;
        final Card thoctar = creature("Woolly Thoctar", me);
        final Card memnite = creature("Memnite", opp);
        current(d).setSickness(false);
        choices(me).targets = List.of(opp);
        choices(me).prefer = e -> e == current(thoctar);
        attack(me, null, current(d));
        AssertJUnit.assertTrue("fought Thoctar", in(memnite, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, current(thoctar).getDamage());
        AssertJUnit.assertEquals("Domri didn't fight", 0, current(d).getDamage());
        // haste instead of a counter
        newGame();
        choices(me).payUnless = false;
        final Card d2 = enter("Domri Rade Wild Anarch", me);
        AssertJUnit.assertEquals(0, p1p1(current(d2)));
        AssertJUnit.assertTrue(current(d2).hasKeyword(Keyword.HASTE));
        final forge.game.GameEntityCounterTable table = new forge.game.GameEntityCounterTable();
        current(d2).addCounter(CounterEnumType.P1P1, 2, me, table);
        table.replaceCounterEffect(game, null);
        resolve();
        AssertJUnit.assertEquals("two plus one", 3, p1p1(current(d2)));
    }

    @Test
    public void clachanUnity() {
        newGame();
        final Card a = creature("Memnite", me);
        counters(a, 2);
        final Card b = creature("Arbor Elf", me);
        final Card c = creature("Ornithopter", me);
        final Card o = creature("Memnite", opp);
        lands("Forest", 2, me);
        cast(hand("Clachan Unity", me), current(a));
        AssertJUnit.assertEquals(2, p1p1(current(a)));
        AssertJUnit.assertEquals(2, p1p1(current(b)));
        AssertJUnit.assertEquals(2, p1p1(current(c)));
        AssertJUnit.assertEquals("not an opponent's", 0, p1p1(current(o)));
        // reinforce X: X counters from the hand
        newGame();
        final Card t = creature("Arbor Elf", me);
        lands("Plains", 5, me);
        final Card cu = hand("Clachan Unity", me);
        final SpellAbility r = current(cu).getAllSpellAbilities().stream().filter(sa -> !sa.isSpell()).findFirst().orElseThrow();
        r.setActivatingPlayer(me);
        r.setXManaCostPaid(3);
        cast(me, r, targeting(current(t)));
        AssertJUnit.assertEquals(3, p1p1(current(t)));
        AssertJUnit.assertTrue("discarded", in(cu, ZoneType.Graveyard));
        AssertJUnit.assertEquals("X + two G/W", 5, tapped(me));
    }

    @Test
    public void negumasCreativity() {
        newGame();
        final Card nc = hand("Negumas Creativity", me);
        hand("Essence Scatter", me);
        hand("Firebolt", me);
        final Card m = creature("Memnite", opp);
        lands("Plains", 3, me);
        choices(me).payUnless = true;
        final SpellAbility alt = GameActionUtil.getAlternativeCosts(current(nc).getFirstSpellAbility(), me, false).get(0);
        final int turn = game.getPhaseHandler().getTurn();
        cast(me, alt, targeting(current(m), me));
        AssertJUnit.assertEquals("a blue and a red card exiled", 2, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("2 damage", in(m, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).stream().filter(t -> t.getName().contains("Crab")).count());
        AssertJUnit.assertEquals(1, tokens(me).stream().filter(t -> t.getType().hasSubtype("Treasure")).count());
        AssertJUnit.assertEquals("three lands sacrificed", 0, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertFalse(game.isGameOver());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my extra turn", turn + 1, game.getPhaseHandler().getTurn());
        // no three lands: you lose
        newGame();
        lands("Island", 2, me);
        lands("Mountain", 2, me);
        lands("Plains", 1, me);
        choices(me).payUnless = false;
        cast(hand("Negumas Creativity", me), opp);
        AssertJUnit.assertTrue(game.isGameOver());
        AssertJUnit.assertTrue(me.hasLost());
    }

    @Test
    public void illicitKnowledge() {
        newGame();
        grave("Arbor Elf", opp);
        library(opp, "Memnite", "Arbor Elf", "Woolly Thoctar");
        lands("Swamp", 3, me);
        choices(me).prefer = e -> named(e, "Arbor Elf");
        cast(hand("Illicit Knowledge", me), opp);
        final Card elf = first(opp, ZoneType.Exile, "Arbor Elf");
        AssertJUnit.assertNotNull("exiled from their library", elf);
        AssertJUnit.assertEquals("only the named card", 1, countNamed(opp, ZoneType.Library, "Memnite"));
        choices(me).prefer = null;
        cast(me, alternative(me, elf, SpellAbility::isSpell), null);
        AssertJUnit.assertTrue("cast with B", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertEquals(me, current(elf).getController());
    }

    @Test
    public void sharedNightmare() {
        newGame();
        grave("Woolly Thoctar", opp);
        lands("Swamp", 1, me);
        choices(opp).payUnless = true;
        cast(hand("Shared Nightmare", me));
        AssertJUnit.assertEquals("paid 5 life", 15, opp.getLife());
        AssertJUnit.assertEquals("my token", 1, tokens(me).stream().filter(t -> named(t, "Woolly Thoctar")).count());
        AssertJUnit.assertEquals("their copy's token", 1, tokens(opp).stream().filter(t -> named(t, "Woolly Thoctar")).count());
        newGame();
        grave("Memnite", me);
        lands("Swamp", 1, me);
        choices(opp).payUnless = false;
        cast(hand("Shared Nightmare", me));
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals(0, tokens(opp).size());
    }

    @Test
    public void duelingZone() {
        newGame();
        enter("Dueling Zone", me);
        lands("Mountain", 2, me);
        choices(me).targets = List.of(opp);
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("first spell this turn: copied", 16, opp.getLife());
        cast(hand("Firebolt", me), opp);
        AssertJUnit.assertEquals("second: not copied", 14, opp.getLife());
        // the opponent's draw step: they may exile the top two instead and play them this turn
        library(opp, "Woolly Thoctar", "Stone Rain", "Lazav Wearer of Faces");
        choices(opp).replace = true;
        final int hand = count(opp, ZoneType.Hand);
        playUntil(opp, PhaseType.DRAW);
        AssertJUnit.assertEquals("no draw", hand, count(opp, ZoneType.Hand));
        final Card lazav = first(opp, ZoneType.Exile, "Lazav Wearer of Faces");
        final Card rain = first(opp, ZoneType.Exile, "Stone Rain");
        AssertJUnit.assertNotNull(lazav);
        AssertJUnit.assertNotNull(rain);
        AssertJUnit.assertFalse("they may play it", current(lazav).mayPlay(opp).isEmpty());
        // the opponent's first spell in their turn: they copy it
        playUntil(opp, PhaseType.MAIN1);
        lands("Mountain", 1, opp);
        choices(opp).targets = List.of(me);
        cast(opp, hand("Firebolt", opp).getFirstSpellAbility(), targeting(me));
        AssertJUnit.assertEquals(16, me.getLife());
        // declined: they draw
        playUntil(me, PhaseType.MAIN1);
        choices(opp).replace = false;
        final int hand2 = count(opp, ZoneType.Hand);
        final int exile = count(opp, ZoneType.Exile);
        playUntil(opp, PhaseType.DRAW);
        AssertJUnit.assertEquals(hand2 + 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(exile, count(opp, ZoneType.Exile));
    }

    @Test
    public void sycophantsGraft() {
        newGame();
        final Card a = creature("Memnite", me);
        final Card b = creature("Arbor Elf", me);
        final Card g = enter("Sycophants Graft", me);
        lands("Swamp", 2, me);
        activate(g, "Equip", current(a));
        AssertJUnit.assertEquals(current(a), current(g).getAttachedTo());
        AssertJUnit.assertEquals("+3/+0", 401, pt(current(a)));
        final int hand = count(me, ZoneType.Hand);
        activate(g, "Equip", current(b));
        AssertJUnit.assertTrue("unattached: Memnite sacrificed", in(a, ZoneType.Graveyard));
        AssertJUnit.assertEquals("still in play: draw", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(401, pt(current(b)));
        AssertJUnit.assertEquals("equip H paid with one Swamp each", 2, tapped(me));
        game.getAction().destroy(current(g), null, false, null);
        resolve();
        AssertJUnit.assertTrue("the Graft left: Arbor Elf sacrificed", in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not in play: no draw", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(4, hand("Sycophants Graft", me).getCMC());
    }

    // ---------------------------------------------------------------- Experience double-faced cards

    @Test
    public void feistyRunt() {
        newGame();
        final Card c = creature("Feisty Runt", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.MENACE));
        choices(me).targets = List.of(opp);
        current(c).setTapped(true);
        current(c).untap();
        resolve();
        AssertJUnit.assertEquals("untaps: 1 damage", 19, opp.getLife());
        choices(me).targets = List.of();
        final Card b = growAndTransform(c, "Fiery Brute");
        AssertJUnit.assertEquals(303, pt(b));
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.MENACE));
        lands("Mountain", 4, me);
        activate(b, "+3/+0");
        AssertJUnit.assertEquals(603, pt(current(b)));
        final int life = opp.getLife();
        choices(me).targets = List.of(opp);
        current(b).setTapped(true);
        current(b).untap();
        resolve();
        AssertJUnit.assertEquals("untaps: 3 damage", life - 3, opp.getLife());
    }

    @Test
    public void gentleDustmouse() {
        newGame();
        final Card c = creature("Gentle Dustmouse", me);
        AssertJUnit.assertEquals(-1, current(c).getNetPower());
        final Card b = growAndTransform(c, "Bristling Dunerunner");
        AssertJUnit.assertEquals(503, pt(b));
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.FIRST_STRIKE));
        current(b).setTapped(true);
        playUntil(opp, PhaseType.MAIN1);
        current(b).setTapped(true);
        final Card x = creature("Memnite", opp);
        final Card y = creature("Ornithopter", opp);
        attack(opp, null, current(x), current(y));
        AssertJUnit.assertFalse("two attackers: untapped", current(b).isTapped());
    }

    @Test
    public void hissingAmbusher() {
        newGame();
        final Card c = hand("Hissing Ambusher", me);
        AssertJUnit.assertTrue(c.hasFlashSupertype());
        lands("Forest", 2, me);
        cast(c);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.DEATHTOUCH));
        current(c).setSickness(false);
        attack(me, null, current(c));
        lands("Forest", 1, me);
        counters(c, 1);
        current(c).setTapped(true);
        counters(c, 1);
        resolve();
        final Card b = current(c);
        AssertJUnit.assertEquals("Hissing Caretaker", b.getName());
        AssertJUnit.assertFalse("untapped as it transforms", b.isTapped());
        AssertJUnit.assertEquals(304, pt(b));
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.VIGILANCE) && b.hasKeyword(Keyword.DEATHTOUCH));
        untapAll(me);
        activate(b, "Regenerate");
        AssertJUnit.assertEquals("2G", 3, tapped(me));
        game.getAction().destroy(current(b), null, true, null);
        AssertJUnit.assertTrue(in(b, ZoneType.Battlefield));
    }

    @Test
    public void slinkingSpectre() {
        newGame();
        final Card c = creature("Slinking Spectre", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.SKULK));
        damage(current(c), opp, 1, true);
        AssertJUnit.assertEquals("damage to players prevented", 20, opp.getLife());
        final Card b = growAndTransform(c, "Brazen Poltergeist");
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(107, pt(b));
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.MENACE));
        hand("Memnite", opp);
        final int hand = count(opp, ZoneType.Hand);
        damage(current(b), opp, 1, true);
        AssertJUnit.assertEquals("discards instead", hand - 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("then loses 3 life", 17, opp.getLife());
        discard(me, hand("Memnite", me));
        AssertJUnit.assertEquals("I'm not an opponent", 20, me.getLife());
    }

    @Test
    public void stingingFloater() {
        newGame();
        final int hand = count(me, ZoneType.Hand);
        final Card c = creature("Stinging Floater", me);
        AssertJUnit.assertEquals("draws a card", hand + 1, count(me, ZoneType.Hand));
        final Card m = creature("Memnite", opp);
        final Card keep = creature("Ornithopter", me);
        counters(keep, 1);
        final Card bounce = creature("Arbor Elf", me);
        final Card land = lands("Forest", 1, opp).get(0);
        final Card b = growAndTransform(c, "Tentacled Kraken");
        AssertJUnit.assertEquals(405, pt(b));
        AssertJUnit.assertTrue(in(m, ZoneType.Hand));
        AssertJUnit.assertTrue(in(bounce, ZoneType.Hand));
        AssertJUnit.assertTrue("with a +1/+1 counter: stays", in(keep, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(land, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(b, ZoneType.Battlefield));
    }

    @Test
    public void happyPaddler() {
        newGame();
        final Card land = lands("Island", 1, me).get(0);
        current(land).setTapped(true);
        choices(me).targets = List.of(current(land));
        final Card c = creature("Happy Paddler", me);
        AssertJUnit.assertFalse("enters: untap", current(land).isTapped());
        current(land).setTapped(true);
        choices(me).confirm = true;
        final Card b = growAndTransform(c, "Turbulent Grappler");
        AssertJUnit.assertFalse("attacks: untap", current(land).isTapped());
        choices(me).targets = List.of();
        AssertJUnit.assertEquals("transformed: may switch", 603, pt(b));
        final Card x = creature("Arbor Elf", opp);
        final Card y = creature("Ornithopter", opp);
        final Combat one = new Combat(me);
        one.addAttacker(current(b), opp);
        one.addBlocker(current(b), current(x));
        AssertJUnit.assertNull(CombatUtil.validateBlocks(one, opp));
        final Combat two = new Combat(me);
        two.addAttacker(current(b), opp);
        two.addBlocker(current(b), current(x));
        two.addBlocker(current(b), current(y));
        AssertJUnit.assertNotNull("not more than one blocker", CombatUtil.validateBlocks(two, opp));
        // declined
        newGame();
        final Card c2 = creature("Happy Paddler", me);
        choices(me).confirm = false;
        AssertJUnit.assertEquals(306, pt(growAndTransform(c2, "Turbulent Grappler")));
    }

    @Test
    public void buddingChick() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(current(elf));
        final Card c = hand("Budding Chick", me);
        AssertJUnit.assertTrue(c.hasFlashSupertype());
        lands("Forest", 2, me);
        cast(c);
        AssertJUnit.assertEquals("enters: a counter", 1, p1p1(current(elf)));
        final Card b = growAndTransform(c, "Blooming Titan");
        AssertJUnit.assertEquals(206, pt(b));
        playUntil(opp, PhaseType.MAIN1);
        final Card forest = first(me, ZoneType.Battlefield, "Forest");
        current(forest).setTapped(true);
        current(elf).setTapped(true);
        playUntil(me, PhaseType.UPKEEP);
        playUntil(opp, PhaseType.UPKEEP);
        current(forest).setTapped(true);
        current(elf).setTapped(true);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse(current(forest).isTapped());
        current(forest).setTapped(true);
        current(elf).setTapped(true);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("untaps in the opponent's untap step", current(forest).isTapped());
        AssertJUnit.assertFalse(current(elf).isTapped());
    }

    @Test
    public void nibblingWhelp() {
        newGame();
        final Card c = creature("Nibbling Whelp", me);
        final Card other = creature("Arbor Elf", me);
        final Combat alone = new Combat(me);
        alone.addAttacker(current(c), opp);
        AssertJUnit.assertFalse("can't attack alone", CombatUtil.validateAttackers(alone));
        final Combat together = new Combat(me);
        together.addAttacker(current(c), opp);
        together.addAttacker(current(other), opp);
        AssertJUnit.assertTrue(CombatUtil.validateAttackers(together));
        // grow (attacking with the elf), then transform
        current(c).setSickness(false);
        attack(me, null, current(c), current(other));
        AssertJUnit.assertEquals(1, p1p1(current(c)));
        final Card m = creature("Memnite", opp);
        final Card o = creature("Ornithopter", opp);
        counters(c, 2);
        resolve();
        final Card b = current(c);
        AssertJUnit.assertEquals("Earthshaker Hulk", b.getName());
        AssertJUnit.assertEquals(605, pt(b));
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertFalse("without flying: can't block", CombatUtil.canBlock(current(m)));
        AssertJUnit.assertTrue("flying: can block", CombatUtil.canBlock(current(o)));
    }
}
