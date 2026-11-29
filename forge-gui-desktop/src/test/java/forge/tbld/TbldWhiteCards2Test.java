package forge.tbld;

import forge.ai.AiCardMemory;
import forge.ai.ComputerUtil;
import forge.card.MagicColor;
import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CounterEnumType;
import forge.game.combat.CombatUtil;
import forge.game.cost.Cost;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.function.Predicate;

/** White TBLD cards, second batch: each card's abilities played in an engine game and checked against its text. */
public class TbldWhiteCards2Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Frantic Salvage", "Generous Gift", "Ghostly Prison", "Gift of Immortality", "Glint Hawk", "Grasp of Fate",
            "Harpoon Sniper", "Healers Hawk", "Holy Strength", "Idyllic Tutor", "In Oketras Name", "Increasing Devotion",
            "Indestructibility", "Inspiring Cleric", "Jolted Awake", "Judge of Currents", "Justice",
            "Knight of New Benalia", "Knight of Old Benalia", "Kor Skyfisher", "Ledev Guardian", "Leonin Arbiter",
            "Lifelink", "Light of Promise", "Magus of the Disk", "Magus of the Tabernacle", "Mammoth Umbra",
            "Mandibular Kite", "Martyr of Dusk", "Masters Call", "Mesa Enchantress", "Ministrant of Obligation",
            "Moon-Blessed Cleric", "Mortals Ardor", "Near-Death Experience", "Nearheath Chaplain", "Nevermore",
            "No Witnesses", "Nyxborn Shieldmate", "Ojutai Exemplars", "Ordeal of Heliod", "Paladin of Atonement",
            "Phalanx Leader", "Planar Outburst", "Plea for Guidance", "Porcelain Legionnaire", "Pressure Point",
            "Profound Journey", "Quilled Sliver", "Rally the Peasants");

    private List<Card> plains(final int n) {
        return lands("Plains", n, me);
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

    private long tappedLands(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && current(c).isTapped()).count();
    }

    /** Whether the player's untapped mana sources can pay the cost of the spell or ability. */
    private boolean canPay(final SpellAbility sa) {
        sa.setActivatingPlayer(me);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false);
    }

    /** Whether the ability (an activated ability or a keyword's) can be played now from where the card is. */
    private boolean canActivate(final Card c, final String text) {
        return current(c).getAllPossibleAbilities(me, true).stream().anyMatch(sa -> sa.getDescription().contains(text));
    }

    private SpellAbility flashback(final Card c) {
        return alternative(c, SpellAbility::isFlashback);
    }

    private SpellAbility suspend(final Card c) {
        return alternative(c, sa -> sa.getDescription().startsWith("Suspend"));
    }

    private static boolean canTarget(final SpellAbility sa, final Player p, final GameObject target) {
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    /** The opponent casts the card from their hand, leaving it on the stack. */
    private SpellAbility oppCasts(final String name, final GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private static boolean wasRevealed(final Player seer, final Card c) {
        return AiCardMemory.isRememberedCard(seer, c, AiCardMemory.MemorySet.REVEALED_CARDS);
    }

    /** Whether the spell can be cast now: a "can't be cast" static ability is applied by checkRestrictions only. */
    private static boolean castable(final Player p, final Card c) {
        final SpellAbility sa = c.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.checkRestrictions(c, p);
    }

    private Card handCard(final Player p, final int i) {
        return p.getCardsIn(ZoneType.Hand).get(i);
    }

    /** Picks nothing but records the names of the cards the effect offers (the search's candidates). */
    private static Predicate<GameEntity> offering(final List<String> seen) {
        return e -> {
            if (e instanceof Card) {
                seen.add(((Card) e).getName());
            }
            return false;
        };
    }

    private long clues(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getName().startsWith("Clue")).count();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    @Test
    public void franticSalvage() {
        newGame();
        plains(3);
        final Card o1 = grave("Ornithopter", me);
        final Card o2 = grave("Ornithopter", me);
        final Card elf = grave("Arbor Elf", me);
        final Card theirs = grave("Ornithopter", opp);
        final Card fs = hand("Frantic Salvage", me);
        AssertJUnit.assertTrue(fs.hasFlashSupertype());
        final SpellAbility sa = current(fs).getFirstSpellAbility();
        AssertJUnit.assertTrue("an artifact card of mine", canTarget(sa, me, o1));
        AssertJUnit.assertFalse("not a creature that isn't an artifact", canTarget(sa, me, elf));
        AssertJUnit.assertFalse("not the opponent's", canTarget(sa, me, theirs));
        cast(fs, o1, o2);
        AssertJUnit.assertEquals("drew a card", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("one artifact drawn", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertTrue("the other on top of the library",
                named(me.getCardsIn(ZoneType.Library).get(0), "Ornithopter"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(theirs, ZoneType.Graveyard));

        // One target is enough
        newGame();
        plains(3);
        final Card a = grave("Ornithopter", me);
        final Card b = grave("Ornithopter", me);
        cast(hand("Frantic Salvage", me), a);
        AssertJUnit.assertEquals("one of them left in the graveyard", 1, countNamed(me, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());
        AssertJUnit.assertTrue("the target is the card drawn (it was on top)", in(a, ZoneType.Hand));
        AssertJUnit.assertTrue(in(b, ZoneType.Graveyard));

        // No artifact card: no spell
        newGame();
        plains(3);
        grave("Arbor Elf", me);
        final SpellAbility none = hand("Frantic Salvage", me).getFirstSpellAbility();
        none.setActivatingPlayer(me);
        AssertJUnit.assertFalse("needs a target", ComputerUtil.handlePlayingSpellAbility(me, none, null));
    }

    @Test
    public void generousGift() {
        newGame();
        plains(6);
        final Card victim = creature("Woolly Thoctar", opp);
        final Card gift = hand("Generous Gift", me);
        AssertJUnit.assertTrue(gift.hasFlashSupertype());
        cast(gift, victim);
        AssertJUnit.assertTrue(in(victim, ZoneType.Graveyard));
        AssertJUnit.assertEquals("its controller gets the token", 1, tokens(opp).size());
        AssertJUnit.assertEquals(0, tokens(me).size());
        final Card e = tokens(opp).get(0);
        AssertJUnit.assertEquals("Elephant Token", e.getName());
        AssertJUnit.assertEquals(303, pt(e));
        AssertJUnit.assertTrue(e.getColor().hasAnyColor(MagicColor.GREEN) && e.getColor().isMonoColor());
        AssertJUnit.assertTrue(e.hasKeyword(Keyword.TRAMPLE));

        // Any permanent, mine too
        final Card land = lands("Swamp", 1, me).get(0);
        cast(hand("Generous Gift", me), land);
        AssertJUnit.assertFalse(in(land, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, tokens(me).size());

        // Its controller, not its owner
        newGame();
        plains(3);
        final Card stolen = creature("Arbor Elf", opp);
        stolen.setController(me, game.getNextTimestamp());
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertEquals(me, current(stolen).getController());
        cast(hand("Generous Gift", me), stolen);
        AssertJUnit.assertTrue(in(stolen, ZoneType.Graveyard));
        AssertJUnit.assertEquals("the controller gets the Elephant", 1, tokens(me).size());
        AssertJUnit.assertEquals(0, tokens(opp).size());
    }

    @Test
    public void ghostlyPrison() {
        newGame();
        plains(3);
        final Card a = creature("Arbor Elf", opp);
        final Card b = creature("Carrion Feeder", opp);
        final Card mine = creature("Arbor Elf", me);
        AssertJUnit.assertNull("no cost yet", CombatUtil.getAttackCost(game, current(a), me));
        cast(hand("Ghostly Prison", me));
        for (final Card c : List.of(a, b)) {
            final Cost cost = CombatUtil.getAttackCost(game, current(c), me);
            AssertJUnit.assertNotNull("each attacker pays", cost);
            AssertJUnit.assertEquals("2 for each", 2, cost.getTotalMana().getCMC());
        }
        AssertJUnit.assertNull("my creatures attack the opponent for free", CombatUtil.getAttackCost(game, current(mine), opp));
    }

    @Test
    public void giftOfImmortality() {
        newGame();
        lands("Plains", 3, me);
        lands("Plains", 1, opp);
        final Card elf = creature("Arbor Elf", me);
        final Card gift = hand("Gift of Immortality", me);
        cast(gift, elf);
        final Card ll = hand("Lifelink", me);
        cast(ll, elf);
        final Card theirs = hand("Lifelink", opp);
        put(opp, theirs.getFirstSpellAbility(), targeting(elf));
        resolve();
        AssertJUnit.assertEquals(3, current(elf).getEnchantedBy().size());
        kill(elf);
        AssertJUnit.assertTrue("returned at once", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertEquals("without its Auras", 0, current(elf).getEnchantedBy().size());
        AssertJUnit.assertTrue(in(gift, ZoneType.Graveyard) && in(ll, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("every Aura that was attached is back", in(gift, ZoneType.Battlefield)
                && in(ll, ZoneType.Battlefield) && in(theirs, ZoneType.Battlefield));
        AssertJUnit.assertEquals("attached to it", 3, current(elf).getEnchantedBy().size());
        AssertJUnit.assertEquals("under its owner's control", opp, current(theirs).getController());
        AssertJUnit.assertEquals(me, current(ll).getController());
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.LIFELINK));

        // An opponent's creature comes back under its owner's control, and the Aura only at the end step
        newGame();
        plains(2);
        final Card their = creature("Arbor Elf", opp);
        final Card g = hand("Gift of Immortality", me);
        cast(g, their);
        kill(their);
        AssertJUnit.assertTrue(in(their, ZoneType.Battlefield));
        AssertJUnit.assertEquals(opp, current(their).getController());
        AssertJUnit.assertTrue("not yet", in(g, ZoneType.Graveyard));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue(in(g, ZoneType.Battlefield));
        AssertJUnit.assertEquals("attached to it", current(their), current(g).getEnchantingCard());
    }

    @Test
    public void glintHawk() {
        newGame();
        plains(1);
        final Card art = creature("Ornithopter", me);
        final Card hawk = hand("Glint Hawk", me);
        choices(me).payUnless = true;
        cast(hawk);
        AssertJUnit.assertTrue(in(hawk, ZoneType.Battlefield));
        AssertJUnit.assertTrue("returned the artifact", in(art, ZoneType.Hand));
        AssertJUnit.assertEquals(202, pt(current(hawk)));
        AssertJUnit.assertTrue(current(hawk).hasKeyword(Keyword.FLYING));

        // No artifact: sacrificed
        newGame();
        plains(1);
        choices(me).payUnless = true;
        final Card h2 = hand("Glint Hawk", me);
        cast(h2);
        AssertJUnit.assertTrue(in(h2, ZoneType.Graveyard));

        // Declined
        newGame();
        plains(1);
        final Card art3 = creature("Ornithopter", me);
        choices(me).payUnless = false;
        final Card h3 = hand("Glint Hawk", me);
        cast(h3);
        AssertJUnit.assertTrue(in(h3, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the artifact stays", in(art3, ZoneType.Battlefield));
    }

    @Test
    public void graspOfFate() {
        newGame();
        plains(3);
        final Card theirCreature = creature("Woolly Thoctar", opp);
        final Card land = lands("Plains", 1, opp).get(0);
        final Card mine = creature("Arbor Elf", me);
        choices(me).targets = List.of(theirCreature);
        final Card g = hand("Grasp of Fate", me);
        cast(g);
        AssertJUnit.assertTrue("exiled", in(theirCreature, ZoneType.Exile));
        AssertJUnit.assertTrue(in(land, ZoneType.Battlefield) && in(mine, ZoneType.Battlefield));
        game.getAction().moveToGraveyard(current(g), null);
        resolve();
        AssertJUnit.assertTrue("back when it leaves", in(theirCreature, ZoneType.Battlefield));
        AssertJUnit.assertEquals(opp, current(theirCreature).getController());

        // Only a nonland permanent an opponent controls
        newGame();
        plains(3);
        final Card l2 = lands("Plains", 1, opp).get(0);
        final Card m2 = creature("Arbor Elf", me);
        choices(me).targets = List.of(l2, m2);
        cast(hand("Grasp of Fate", me));
        AssertJUnit.assertTrue(in(l2, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(m2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));

        // An artifact that isn't a creature
        newGame();
        plains(3);
        final Card sol = enter("Sol Talisman", opp);
        choices(me).targets = List.of(sol);
        final Card g3 = hand("Grasp of Fate", me);
        cast(g3);
        AssertJUnit.assertTrue(in(sol, ZoneType.Exile));
    }

    @Test
    public void harpoonSniper() {
        newGame();
        plains(1);
        final Card sniper = creature("Harpoon Sniper", me);
        final Card att = creature("Woolly Thoctar", me);
        final Card idle = creature("Arbor Elf", me);
        choices(me).attackers = List.of(att);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(me).attackers = List.of();
        AssertJUnit.assertTrue(current(att).isAttacking());
        final SpellAbility sa = ability(current(sniper), "damage");
        AssertJUnit.assertTrue(canTarget(sa, me, current(att)));
        AssertJUnit.assertFalse("not a creature that isn't attacking or blocking", canTarget(sa, me, current(idle)));
        activate(sniper, "damage", current(att));
        AssertJUnit.assertEquals("one Merfolk: itself", 1, current(att).getDamage());
        AssertJUnit.assertTrue("tapped for it", current(sniper).isTapped());
        AssertJUnit.assertEquals("W", 1, tappedLands(me));

        // X is the number of Merfolk you control
        newGame();
        plains(1);
        final Card s2 = creature("Harpoon Sniper", me);
        creature("Judge of Currents", me);
        creature("Judge of Currents", opp);
        final Card att2 = creature("Woolly Thoctar", me);
        choices(me).attackers = List.of(att2);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(me).attackers = List.of();
        activate(s2, "damage", current(att2));
        AssertJUnit.assertEquals("two Merfolk of mine", 2, current(att2).getDamage());
    }

    @Test
    public void healersHawk() {
        newGame();
        final Card h = creature("Healers Hawk", me);
        AssertJUnit.assertEquals(101, pt(h));
        AssertJUnit.assertTrue(h.hasKeyword(Keyword.FLYING) && h.hasKeyword(Keyword.LIFELINK));
        attack(me, null, h);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals("lifelink", 21, me.getLife());
    }

    @Test
    public void holyStrength() {
        newGame();
        plains(1);
        final Card elf = creature("Arbor Elf", me);
        final Card hs = hand("Holy Strength", me);
        AssertJUnit.assertTrue(hs.hasFlashSupertype());
        cast(hs, elf);
        AssertJUnit.assertEquals("+2/+2", 303, pt(current(elf)));
        AssertJUnit.assertEquals(elf, current(hs).getEnchantingCard());

        newGame();
        plains(2);
        final Card c = hand("Holy Strength", me);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("cycling draws", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("cycling 2", 2, tappedLands(me));
    }

    @Test
    public void idyllicTutor() {
        newGame();
        plains(2);
        library(me, "Ghostly Prison", "Lifelink", "Woolly Thoctar");
        choices(me).prefer = called("Lifelink");
        final Card tutor = hand("Idyllic Tutor", me);
        AssertJUnit.assertTrue(tutor.getType().isSorcery() && !tutor.hasFlashSupertype());
        cast(tutor);
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(named(handCard(me, 0), "Lifelink"));
        AssertJUnit.assertEquals("2 mana", 2, tappedLands(me));

        // Only an enchantment card can be found
        newGame();
        plains(2);
        library(me, "Ghostly Prison", "Ornithopter", "Lifelink", "Woolly Thoctar");
        final List<String> seen = new java.util.ArrayList<>();
        choices(me).prefer = offering(seen);
        cast(hand("Idyllic Tutor", me));
        AssertJUnit.assertTrue("the enchantments are offered", seen.contains("Ghostly Prison") && seen.contains("Lifelink"));
        AssertJUnit.assertFalse("an artifact and a creature aren't", seen.contains("Ornithopter") || seen.contains("Woolly Thoctar"));
    }

    @Test
    public void inOketrasName() {
        newGame();
        plains(2);
        final Card zombie = creature("Carrion Feeder", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card spell = hand("In Oketras Name", me);
        AssertJUnit.assertTrue(spell.hasFlashSupertype());
        cast(spell);
        AssertJUnit.assertEquals("Zombie +2/+1", 302, pt(current(zombie)));
        AssertJUnit.assertEquals("other creatures +1/+1", 202, pt(current(elf)));
        AssertJUnit.assertEquals("not the opponent's", 604, pt(current(theirs)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("this turn only", 101, pt(current(zombie)));
        AssertJUnit.assertEquals(101, pt(current(elf)));

        newGame();
        plains(2);
        final Card c = hand("In Oketras Name", me);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());
    }

    @Test
    public void increasingDevotion() {
        newGame();
        plains(5);
        cast(hand("Increasing Devotion", me));
        AssertJUnit.assertEquals("five tokens", 5, tokens(me).size());
        final Card p = tokens(me).get(0);
        AssertJUnit.assertEquals("Peasant Token", p.getName());
        AssertJUnit.assertEquals(101, pt(p));
        AssertJUnit.assertTrue(p.getColor().hasAnyColor(MagicColor.WHITE) && p.getColor().isMonoColor());

        newGame();
        plains(8);
        final Card id = grave("Increasing Devotion", me);
        AssertJUnit.assertFalse("flashback 7WW is nine mana", canPay(flashback(id)));
        newGame();
        plains(9);
        final Card id2 = grave("Increasing Devotion", me);
        cast(me, flashback(id2), null);
        AssertJUnit.assertEquals("ten tokens from the graveyard", 10, tokens(me).size());
        AssertJUnit.assertTrue("exiled", in(id2, ZoneType.Exile));
        AssertJUnit.assertEquals(9, tappedLands(me));
    }

    @Test
    public void indestructibility() {
        newGame();
        plains(9);
        final Card swamp = lands("Swamp", 1, me).get(0);
        cast(hand("Generous Gift", me), swamp);
        AssertJUnit.assertFalse("without the Aura it is destroyed", in(swamp, ZoneType.Battlefield));

        newGame();
        plains(9);
        final Card sw = lands("Swamp", 1, me).get(0);
        cast(hand("Indestructibility", me), sw);
        AssertJUnit.assertTrue(current(sw).hasKeyword(Keyword.INDESTRUCTIBLE));
        cast(hand("Generous Gift", me), sw);
        AssertJUnit.assertTrue("a destroy effect does nothing", in(sw, ZoneType.Battlefield));
        AssertJUnit.assertEquals("the Elephant is still made", 1, tokens(me).size());
        final Card elf = creature("Arbor Elf", me);
        cast(hand("Indestructibility", me), elf);
        kill(elf);
        AssertJUnit.assertTrue("lethal damage doesn't destroy it", in(elf, ZoneType.Battlefield));
    }

    @Test
    public void inspiringCleric() {
        newGame();
        final Card c = enter("Inspiring Cleric", me);
        AssertJUnit.assertEquals(302, pt(c));
        AssertJUnit.assertEquals(25, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void joltedAwake() {
        // 2 energy, pay 2 for a mana value 2 creature
        newGame();
        plains(1);
        final Card judge = grave("Judge of Currents", me);
        choices(me).payUnless = true;
        cast(hand("Jolted Awake", me), judge);
        AssertJUnit.assertTrue("returned to the battlefield", in(judge, ZoneType.Battlefield));
        AssertJUnit.assertEquals("paid EE", 0, me.getCounters(CounterEnumType.ENERGY));

        // Not paying
        newGame();
        plains(1);
        final Card j2 = grave("Judge of Currents", me);
        choices(me).payUnless = false;
        cast(hand("Jolted Awake", me), j2);
        AssertJUnit.assertTrue(in(j2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("kept the energy", 2, me.getCounters(CounterEnumType.ENERGY));

        // Mana value 3 is too much
        newGame();
        plains(1);
        final Card big = grave("Woolly Thoctar", me);
        choices(me).payUnless = true;
        cast(hand("Jolted Awake", me), big);
        AssertJUnit.assertTrue(in(big, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, me.getCounters(CounterEnumType.ENERGY));

        // An artifact card, mana value 0, costs no energy
        newGame();
        plains(1);
        final Card art = grave("Ornithopter", me);
        choices(me).payUnless = true;
        cast(hand("Jolted Awake", me), art);
        AssertJUnit.assertTrue(in(art, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, me.getCounters(CounterEnumType.ENERGY));

        // Up to one: no target, just the energy
        newGame();
        plains(1);
        cast(hand("Jolted Awake", me));
        AssertJUnit.assertEquals(2, me.getCounters(CounterEnumType.ENERGY));

        // Only my artifact or creature cards
        newGame();
        plains(1);
        final SpellAbility sa = hand("Jolted Awake", me).getFirstSpellAbility();
        AssertJUnit.assertFalse("not the opponent's", canTarget(sa, me, grave("Judge of Currents", opp)));
        AssertJUnit.assertFalse("not a land", canTarget(sa, me, grave("Plains", me)));

        newGame();
        plains(2);
        final Card c = hand("Jolted Awake", me);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());
    }

    @Test
    public void judgeOfCurrents() {
        newGame();
        final Card judge = creature("Judge of Currents", me);
        final Card sniper = creature("Harpoon Sniper", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Judge of Currents", opp);
        choices(me).confirm = true;
        current(sniper).tap(null, me);
        resolve();
        AssertJUnit.assertEquals("another Merfolk", 21, me.getLife());
        current(judge).tap(null, me);
        resolve();
        AssertJUnit.assertEquals("itself", 22, me.getLife());
        current(elf).tap(null, me);
        resolve();
        AssertJUnit.assertEquals("not a Merfolk", 22, me.getLife());
        current(theirs).tap(null, opp);
        resolve();
        AssertJUnit.assertEquals("not mine", 22, me.getLife());
        AssertJUnit.assertEquals(21, opp.getLife());
        choices(me).confirm = false;
        current(sniper).setTapped(false);
        current(sniper).tap(null, me);
        resolve();
        AssertJUnit.assertEquals("a may", 22, me.getLife());
    }

    @Test
    public void justice() {
        newGame();
        plains(7);
        final Card victim = creature("Woolly Thoctar", opp);
        final Card j = hand("Justice", me);
        AssertJUnit.assertTrue(j.hasFlashSupertype());
        choices(me).modes.add("Exile target creature");
        choices(me).targets = List.of(victim);
        cast(j);
        AssertJUnit.assertEquals(701, pt(current(j)));
        AssertJUnit.assertTrue(current(j).isEnchantment() && current(j).isCreature());
        AssertJUnit.assertTrue(in(j, ZoneType.Battlefield));
        AssertJUnit.assertTrue("exiled", in(victim, ZoneType.Exile));
        AssertJUnit.assertEquals("its controller gains life equal to its power", 26, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());

        // Counters
        newGame();
        plains(7);
        final Card elf = creature("Arbor Elf", me);
        choices(me).modes.add("first strike counter");
        choices(me).targets = List.of(elf);
        cast(hand("Justice", me));
        AssertJUnit.assertEquals("+1/+1 counter", 202, pt(current(elf)));
        AssertJUnit.assertEquals(1, p1p1(current(elf)));
        AssertJUnit.assertTrue("first strike counter", current(elf).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals(20, opp.getLife());

        // Evoke: W and exile a nonland card from hand; it enters and is sacrificed, the trigger still happens
        newGame();
        plains(1);
        final Card elf2 = creature("Arbor Elf", me);
        final Card pitch = hand("Woolly Thoctar", me);
        final Card j2 = hand("Justice", me);
        choices(me).modes.add("first strike counter");
        choices(me).targets = List.of(elf2);
        cast(me, alternative(j2, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue("sacrificed", in(j2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("exiled the nonland card", in(pitch, ZoneType.Exile));
        AssertJUnit.assertEquals("just W", 1, tappedLands(me));
        AssertJUnit.assertEquals(1, p1p1(current(elf2)));

        // Evoke needs another nonland card in hand
        newGame();
        plains(1);
        final Card j3 = hand("Justice", me);
        hand("Plains", me);
        AssertJUnit.assertTrue("a land isn't a nonland card to exile",
                current(j3).getAllPossibleAbilities(me, false).stream().noneMatch(SpellAbility::isEvoke));
    }

    @Test
    public void knightOfNewBenalia() {
        newGame();
        final Card k = creature("Knight of New Benalia", me);
        AssertJUnit.assertEquals(303, pt(k));
        AssertJUnit.assertFalse("alone", current(k).hasKeyword(Keyword.FIRST_STRIKE));
        enter("Knight of Old Benalia", opp);
        resolve();
        AssertJUnit.assertFalse("an opponent's Knight doesn't count", current(k).hasKeyword(Keyword.FIRST_STRIKE));
        enter("Arbor Elf", me);
        resolve();
        AssertJUnit.assertFalse("not a Knight", current(k).hasKeyword(Keyword.FIRST_STRIKE));
        final Card other = enter("Knight of Old Benalia", me);
        resolve();
        AssertJUnit.assertTrue("another Knight", current(k).hasKeyword(Keyword.FIRST_STRIKE));
        kill(other);
        AssertJUnit.assertFalse("when it leaves", current(k).hasKeyword(Keyword.FIRST_STRIKE));
    }

    @Test
    public void knightOfOldBenalia() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card k = enter("Knight of Old Benalia", me);
        AssertJUnit.assertEquals("itself isn't pumped", 303, pt(current(k)));
        AssertJUnit.assertEquals("other creatures you control +1/+1", 202, pt(current(elf)));
        AssertJUnit.assertEquals(604, pt(current(theirs)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("this turn", 101, pt(current(elf)));

        // Suspend 3-W
        newGame();
        plains(1);
        final Card s = hand("Knight of Old Benalia", me);
        cast(me, suspend(s), null);
        AssertJUnit.assertTrue("suspended for W", in(s, ZoneType.Exile));
        AssertJUnit.assertEquals(3, current(s).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals(1, tappedLands(me));
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).confirm = true;
        playUntil(me, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("not yet", in(s, ZoneType.Exile));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast when the last counter is removed", in(s, ZoneType.Battlefield));
        AssertJUnit.assertTrue("with haste", current(s).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("its trigger pumped the Elf", 202, pt(current(elf2)));
    }

    @Test
    public void korSkyfisher() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card land = lands("Plains", 1, me).get(0);
        choices(me).prefer = called("Arbor Elf");
        final Card sf = enter("Kor Skyfisher", me);
        AssertJUnit.assertEquals(203, pt(sf));
        AssertJUnit.assertTrue(sf.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue("returned a permanent", in(elf, ZoneType.Hand));
        AssertJUnit.assertTrue(in(sf, ZoneType.Battlefield) && in(land, ZoneType.Battlefield));

        newGame();
        final Card land2 = lands("Plains", 1, me).get(0);
        choices(me).prefer = called("Plains");
        final Card sf2 = enter("Kor Skyfisher", me);
        AssertJUnit.assertTrue("a land is a permanent", in(land2, ZoneType.Hand));
        AssertJUnit.assertTrue(in(sf2, ZoneType.Battlefield));

        // Mandatory: it returns itself when nothing else is there
        newGame();
        final Card sf3 = enter("Kor Skyfisher", me);
        AssertJUnit.assertTrue(in(sf3, ZoneType.Hand));

        // Only a permanent I control
        newGame();
        final Card theirs = creature("Arbor Elf", opp);
        choices(me).prefer = called("Arbor Elf");
        final Card sf4 = enter("Kor Skyfisher", me);
        AssertJUnit.assertTrue(in(theirs, ZoneType.Battlefield));
        AssertJUnit.assertTrue("so it bounced itself", in(sf4, ZoneType.Hand));
    }

    @Test
    public void ledevGuardian() {
        newGame();
        final Card g = creature("Ledev Guardian", me);
        AssertJUnit.assertEquals(305, pt(g));
        AssertJUnit.assertTrue(g.hasKeyword(Keyword.CONVOKE) && g.hasKeyword(Keyword.VIGILANCE));
        attack(me, null, g);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertFalse("vigilance", current(g).isTapped());

        // Convoke: 2W with one land and two creatures
        newGame();
        final Card a = creature("Carrion Feeder", me);
        final Card b = creature("Carrion Feeder", me);
        plains(1);
        playUntil(me, PhaseType.MAIN2); // the AI convokes only after combat
        final Card lg = hand("Ledev Guardian", me);
        cast(lg);
        AssertJUnit.assertTrue(in(lg, ZoneType.Battlefield));
        AssertJUnit.assertTrue("convoke tapped both creatures", current(a).isTapped() && current(b).isTapped());
        AssertJUnit.assertEquals(1, tappedLands(me));

        // Can block an additional creature: two attackers, but not three
        newGame();
        final Card guard = creature("Ledev Guardian", me);
        final Card a1 = creature("Woolly Thoctar", opp);
        final Card a2 = creature("Woolly Thoctar", opp);
        final Card a3 = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("blocking none", CombatUtil.canBlockMoreCreatures(current(guard), new CardCollection()));
        AssertJUnit.assertTrue("blocking one: one more", CombatUtil.canBlockMoreCreatures(current(guard), new CardCollection(current(a1))));
        AssertJUnit.assertFalse("blocking two: no more",
                CombatUtil.canBlockMoreCreatures(current(guard), new CardCollection(List.of(current(a1), current(a2)))));

        newGame();
        final Card plain = creature("Arbor Elf", me);
        final Card c1 = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue(CombatUtil.canBlockMoreCreatures(current(plain), new CardCollection()));
        AssertJUnit.assertFalse("an ordinary creature blocks one", CombatUtil.canBlockMoreCreatures(current(plain), new CardCollection(current(c1))));
    }

    @Test
    public void leoninArbiter() {
        newGame();
        plains(4);
        final Card arb = creature("Leonin Arbiter", me);
        AssertJUnit.assertEquals(202, pt(arb));
        library(me, "Ghostly Prison");
        choices(me).prefer = called("Ghostly Prison");
        cast(hand("Idyllic Tutor", me));
        AssertJUnit.assertEquals("can't search", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tappedLands(me));

        // Any player may pay 2 to ignore it this turn: its controller
        activate(arb, "Ignore the effect");
        AssertJUnit.assertEquals("paid 2", 4, tappedLands(me));
        untapAll(me);
        cast(hand("Idyllic Tutor", me));
        AssertJUnit.assertEquals("searched", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(named(handCard(me, 0), "Ghostly Prison"));

        // The opponent pays: only the opponent searches
        newGame();
        plains(2);
        lands("Plains", 6, opp);
        final Card arb2 = creature("Leonin Arbiter", me);
        library(opp, "Ghostly Prison");
        choices(opp).prefer = called("Ghostly Prison");
        cast(opp, hand("Idyllic Tutor", opp).getFirstSpellAbility(), null);
        AssertJUnit.assertEquals("players can't search libraries: the opponent either", 0, count(opp, ZoneType.Hand));
        cast(opp, ability(current(arb2), "Ignore the effect"), null);
        AssertJUnit.assertEquals("the opponent paid 2 more", 4, opp.getCardsIn(ZoneType.Battlefield).stream()
                .filter(c -> c.isLand() && current(c).isTapped()).count());
        cast(opp, hand("Idyllic Tutor", opp).getFirstSpellAbility(), null);
        AssertJUnit.assertEquals("the opponent searched", 1, count(opp, ZoneType.Hand));
        library(me, "Ghostly Prison");
        choices(me).prefer = called("Ghostly Prison");
        cast(hand("Idyllic Tutor", me));
        AssertJUnit.assertEquals("I still can't", 0, count(me, ZoneType.Hand));

        // It ends with the turn
        newGame();
        plains(2);
        final Card arb3 = creature("Leonin Arbiter", me);
        lands("Plains", 2, me);
        activate(arb3, "Ignore the effect");
        playUntil(me, PhaseType.MAIN1);
        library(me, "Ghostly Prison");
        choices(me).prefer = called("Ghostly Prison");
        plains(2);
        final int before = count(me, ZoneType.Hand);
        cast(hand("Idyllic Tutor", me));
        AssertJUnit.assertEquals("next turn it is back", before, count(me, ZoneType.Hand));
    }

    @Test
    public void lifelink() {
        newGame();
        plains(1);
        final Card elf = creature("Arbor Elf", me);
        final Card ll = hand("Lifelink", me);
        AssertJUnit.assertTrue(ll.hasFlashSupertype());
        cast(ll, elf);
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.LIFELINK));
        attack(me, null, elf);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals(21, me.getLife());
    }

    @Test
    public void lightOfPromise() {
        newGame();
        plains(1);
        final Card elf = creature("Arbor Elf", me);
        cast(hand("Light of Promise", me), elf);
        me.gainLife(3, elf, null);
        resolve();
        AssertJUnit.assertEquals("that many counters", 3, p1p1(current(elf)));
        AssertJUnit.assertEquals(404, pt(current(elf)));
        opp.gainLife(5, elf, null);
        resolve();
        AssertJUnit.assertEquals("only my life", 3, p1p1(current(elf)));
        me.gainLife(1, elf, null);
        resolve();
        AssertJUnit.assertEquals(4, p1p1(current(elf)));
        final Card other = creature("Arbor Elf", me);
        me.gainLife(2, elf, null);
        resolve();
        AssertJUnit.assertEquals("only the enchanted creature", 0, p1p1(current(other)));
        AssertJUnit.assertEquals(6, p1p1(current(elf)));
    }

    @Test
    public void magusOfTheDisk() {
        newGame();
        plains(2);
        final Card m = enter("Magus of the Disk", me);
        AssertJUnit.assertEquals(204, pt(current(m)));
        AssertJUnit.assertTrue("enters tapped", current(m).isTapped());
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card art = enter("Sol Talisman", opp);
        final Card ench = enter("Ghostly Prison", opp);
        final Card land = lands("Swamp", 1, opp).get(0);
        AssertJUnit.assertFalse("tapped", canPlay(m));
        current(m).setTapped(false);
        current(m).setSickness(false);
        activate(m, "Destroy all");
        AssertJUnit.assertEquals("1", 1, tappedLands(me));
        for (final Card c : List.of(m, elf, theirs, art, ench)) {
            AssertJUnit.assertTrue(c + " destroyed", in(c, ZoneType.Graveyard));
        }
        AssertJUnit.assertTrue("lands stay", in(land, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
    }

    private boolean canPlay(final Card m) {
        final SpellAbility sa = ability(current(m), "Destroy all");
        sa.setActivatingPlayer(me);
        return sa.canPlay() && sa.checkRestrictions(current(m), me);
    }

    @Test
    public void magusOfTheTabernacle() {
        newGame();
        plains(2);
        final Card magus = creature("Magus of the Tabernacle", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        AssertJUnit.assertEquals(206, pt(current(magus)));
        choices(me).payUnless = true;
        choices(opp).payUnless = false;
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("an opponent's creature too: not paid", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not at my opponent's upkeep", in(elf, ZoneType.Battlefield) && in(magus, ZoneType.Battlefield));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("paid 1 for each of my creatures", in(elf, ZoneType.Battlefield) && in(magus, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tappedLands(me));

        // Not paid
        newGame();
        plains(2);
        final Card magus2 = creature("Magus of the Tabernacle", me);
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).payUnless = false;
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue(in(magus2, ZoneType.Graveyard) && in(elf2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, tappedLands(me));

        // Only creatures (not other permanents)
        newGame();
        creature("Magus of the Tabernacle", me);
        final Card art = enter("Sol Talisman", me);
        choices(me).payUnless = false;
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue(in(art, ZoneType.Battlefield));
    }

    @Test
    public void mammothUmbra() {
        newGame();
        plains(2);
        final Card elf = creature("Arbor Elf", me);
        final Card umbra = hand("Mammoth Umbra", me);
        cast(umbra, elf);
        AssertJUnit.assertEquals("+2/+3", 304, pt(current(elf)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.VIGILANCE));
        kill(elf);
        AssertJUnit.assertTrue("umbra armor saves it", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertEquals("damage removed", 0, current(elf).getDamage());
        AssertJUnit.assertTrue("and the Aura is destroyed", in(umbra, ZoneType.Graveyard));
        AssertJUnit.assertEquals(101, pt(current(elf)));
        kill(elf);
        AssertJUnit.assertTrue("only once", in(elf, ZoneType.Graveyard));
    }

    @Test
    public void mandibularKite() {
        newGame();
        plains(5);
        final Card kite = hand("Mandibular Kite", me);
        cast(kite);
        AssertJUnit.assertEquals("a Germ", 1, tokens(me).size());
        final Card germ = tokens(me).get(0);
        AssertJUnit.assertEquals("Phyrexian Germ Token", germ.getName());
        AssertJUnit.assertEquals("0/0 +1/+1", 101, pt(germ));
        AssertJUnit.assertTrue(germ.getColor().hasAnyColor(MagicColor.BLACK));
        AssertJUnit.assertTrue("flying", germ.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(germ, current(kite).getEquipping());
        untapAll(me);
        final Card elf = creature("Arbor Elf", me);
        activate(kite, "Equip", elf);
        AssertJUnit.assertEquals("equip 3W", 4, tappedLands(me));
        AssertJUnit.assertEquals(202, pt(current(elf)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue("the Germ died", in(germ, ZoneType.Graveyard) || !in(germ, ZoneType.Battlefield));
    }

    @Test
    public void martyrOfDusk() {
        newGame();
        final Card m = creature("Martyr of Dusk", me);
        AssertJUnit.assertEquals(202, pt(m));
        kill(m);
        AssertJUnit.assertTrue(in(m, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertEquals("Vampire Soldier Token", t.getName());
        AssertJUnit.assertEquals(101, pt(t));
        AssertJUnit.assertTrue(t.getColor().hasAnyColor(MagicColor.WHITE) && t.getColor().isMonoColor());
        AssertJUnit.assertTrue(t.hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertTrue(t.getType().hasCreatureType("Vampire") && t.getType().hasCreatureType("Soldier"));
        kill(t);
        AssertJUnit.assertEquals("a token doesn't make another", 0, tokens(me).size());
    }

    @Test
    public void mastersCall() {
        newGame();
        plains(2);
        final Card myr = addToken("c_1_1_a_myr", me);
        final Card theirMyr = addToken("c_1_1_a_myr", opp);
        final Card elf = creature("Arbor Elf", me);
        current(myr).setTapped(true);
        current(theirMyr).setTapped(true);
        current(elf).setTapped(true);
        cast(hand("Masters Call", me));
        AssertJUnit.assertEquals("two new Myr", 3, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("Myr Token", t.getName());
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.isArtifact() && t.isCreature() && t.getColor().isColorless());
            AssertJUnit.assertFalse("untapped", current(t).isTapped());
        }
        AssertJUnit.assertTrue("the opponent's Myr stays tapped", current(theirMyr).isTapped());
        AssertJUnit.assertTrue("not a Myr: stays tapped", current(elf).isTapped());
    }

    @Test
    public void mesaEnchantress() {
        newGame();
        plains(3);
        final Card me1 = creature("Mesa Enchantress", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals(2, me1.getNetToughness());
        AssertJUnit.assertEquals(0, me1.getNetPower());
        cast(hand("Lifelink", me), elf);
        AssertJUnit.assertEquals("drew", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("and gained 1", 21, me.getLife());
        cast(hand("Healers Hawk", me));
        AssertJUnit.assertEquals("a creature spell doesn't", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(21, me.getLife());
        lands("Plains", 1, opp);
        oppCasts("Lifelink", elf);
        resolve();
        AssertJUnit.assertEquals("an opponent's enchantment doesn't", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(21, me.getLife());
        AssertJUnit.assertEquals(0, opp.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void ministrantOfObligation() {
        newGame();
        final Card m = creature("Ministrant of Obligation", me);
        AssertJUnit.assertEquals(201, pt(m));
        AssertJUnit.assertTrue(m.hasKeyword(Keyword.EXTORT) && m.hasKeyword("Afterlife:2"));
        kill(m);
        AssertJUnit.assertEquals("afterlife 2", 2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("Spirit Token", t.getName());
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.hasKeyword(Keyword.FLYING));
            AssertJUnit.assertTrue(t.getColor().hasAnyColor(MagicColor.WHITE) && t.getColor().isMonoColor());
        }

        // Extort: pay W/B when I cast a spell
        newGame();
        plains(2);
        creature("Ministrant of Obligation", me);
        choices(me).confirm = true;
        cast(hand("Healers Hawk", me));
        AssertJUnit.assertEquals("extort", 19, opp.getLife());
        AssertJUnit.assertEquals(21, me.getLife());
        AssertJUnit.assertEquals("W for the spell and W/B for extort", 2, tappedLands(me));

        newGame();
        plains(2);
        creature("Ministrant of Obligation", me);
        choices(me).confirm = false;
        cast(hand("Healers Hawk", me));
        AssertJUnit.assertEquals("not paid", 20, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void moonBlessedCleric() {
        newGame();
        library(me, "Ghostly Prison", "Woolly Thoctar", "Lifelink");
        choices(me).confirm = true;
        choices(me).prefer = called("Ghostly Prison");
        final Card c = enter("Moon-Blessed Cleric", me);
        AssertJUnit.assertEquals(202, pt(c));
        AssertJUnit.assertTrue("on top of the library", named(me.getCardsIn(ZoneType.Library).get(0), "Ghostly Prison"));
        AssertJUnit.assertEquals("not in hand", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("one card moved, none drawn", 0, me.getNumDrawnThisTurn());
        AssertJUnit.assertTrue("revealed", wasRevealed(opp, me.getCardsIn(ZoneType.Library).get(0)));

        // A may
        newGame();
        library(me, "Ghostly Prison", "Woolly Thoctar");
        choices(me).confirm = false;
        choices(me).prefer = called("Ghostly Prison");
        enter("Moon-Blessed Cleric", me);
        AssertJUnit.assertFalse(named(me.getCardsIn(ZoneType.Library).get(0), "Ghostly Prison"));

        // An enchantment card
        newGame();
        library(me, "Ghostly Prison", "Ornithopter", "Lifelink", "Woolly Thoctar");
        choices(me).confirm = true;
        final List<String> seen = new java.util.ArrayList<>();
        choices(me).prefer = offering(seen);
        enter("Moon-Blessed Cleric", me);
        AssertJUnit.assertTrue("the enchantments are offered", seen.contains("Ghostly Prison") && seen.contains("Lifelink"));
        AssertJUnit.assertFalse("an artifact and a creature aren't", seen.contains("Ornithopter") || seen.contains("Woolly Thoctar"));
    }

    @Test
    public void mortalsArdor() {
        newGame();
        plains(1);
        final Card elf = creature("Arbor Elf", me);
        final Card ma = hand("Mortals Ardor", me);
        AssertJUnit.assertTrue(ma.hasFlashSupertype());
        cast(ma, elf);
        AssertJUnit.assertEquals("+1/+1", 202, pt(current(elf)));
        AssertJUnit.assertTrue("lifelink", current(elf).hasKeyword(Keyword.LIFELINK));
        kill(elf);
        AssertJUnit.assertTrue("regenerated", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertTrue("tapped by it", current(elf).isTapped());
        AssertJUnit.assertEquals(0, current(elf).getDamage());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("this turn", 101, pt(current(elf)));
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.LIFELINK));
        kill(elf);
        AssertJUnit.assertTrue("the shield is gone", in(elf, ZoneType.Graveyard));

        // Not just mine
        newGame();
        plains(1);
        final Card theirs = creature("Arbor Elf", opp);
        cast(hand("Mortals Ardor", me), theirs);
        AssertJUnit.assertEquals(202, pt(current(theirs)));
        AssertJUnit.assertTrue(current(theirs).hasKeyword(Keyword.LIFELINK));
    }

    @Test
    public void nearDeathExperience() {
        newGame();
        plains(5);
        cast(hand("Near-Death Experience", me));
        me.setLife(1, null);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("only at my upkeep", game.isGameOver());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("exactly 1 life: win", game.isGameOver());
        AssertJUnit.assertTrue(me.getOutcome().hasWon());
        AssertJUnit.assertFalse(opp.getOutcome().hasWon());

        newGame();
        plains(5);
        cast(hand("Near-Death Experience", me));
        me.setLife(2, null);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("not exactly 1", game.isGameOver());

        newGame();
        plains(5);
        cast(hand("Near-Death Experience", me));
        opp.setLife(1, null);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("my life, not the opponent's", game.isGameOver());
    }

    @Test
    public void nearheathChaplain() {
        newGame();
        final Card c = creature("Nearheath Chaplain", me);
        AssertJUnit.assertEquals(302, pt(c));
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.LIFELINK));

        newGame();
        plains(2);
        final Card g = grave("Nearheath Chaplain", me);
        AssertJUnit.assertTrue(canActivate(g, "Create"));
        activate(g, "Create");
        AssertJUnit.assertTrue("exiled", in(g, ZoneType.Exile));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("Spirit Token", t.getName());
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.hasKeyword(Keyword.FLYING));
            AssertJUnit.assertTrue(t.getColor().hasAnyColor(MagicColor.WHITE));
        }
        AssertJUnit.assertEquals("1W", 2, tappedLands(me));

        // Only from the graveyard, and it needs 1W
        newGame();
        plains(2);
        final Card onField = creature("Nearheath Chaplain", me);
        AssertJUnit.assertFalse("not from the battlefield", canActivate(onField, "Create"));
        final Card inHand = hand("Nearheath Chaplain", me);
        AssertJUnit.assertFalse("not from the hand", canActivate(inHand, "Create"));
        newGame();
        plains(1);
        final Card poor = grave("Nearheath Chaplain", me);
        AssertJUnit.assertFalse("one land is not enough", canActivate(poor, "Create") && canPay(ability(current(poor), "Create")));
    }

    @Test
    public void nevermore() {
        // Superiority: the opponent has a lower life total, so reveals their hand
        newGame();
        plains(3);
        final Card st = hand("Searing Touch", opp);
        final Card wt = hand("Woolly Thoctar", opp);
        opp.setLife(10, null);
        choices(me).cardName = "Searing Touch";
        final Card nm = hand("Nevermore", me);
        cast(nm);
        AssertJUnit.assertTrue("revealed", wasRevealed(me, current(st)) && wasRevealed(me, current(wt)));
        AssertJUnit.assertTrue(in(nm, ZoneType.Battlefield));
        AssertJUnit.assertFalse("the chosen name can't be cast by the opponent", castable(opp, current(st)));
        AssertJUnit.assertTrue("other spells can", castable(opp, current(wt)));
        AssertJUnit.assertFalse("or by me", castable(me, hand("Searing Touch", me)));
        AssertJUnit.assertTrue(castable(me, hand("Woolly Thoctar", me)));

        // Equal life: not revealed
        newGame();
        plains(3);
        final Card st2 = hand("Searing Touch", opp);
        choices(me).cardName = "Searing Touch";
        cast(hand("Nevermore", me));
        AssertJUnit.assertFalse("same life total", wasRevealed(me, current(st2)));
        AssertJUnit.assertFalse(castable(opp, current(st2)));

        // Higher life: not revealed
        newGame();
        plains(3);
        final Card st3 = hand("Searing Touch", opp);
        opp.setLife(30, null);
        choices(me).cardName = "Searing Touch";
        cast(hand("Nevermore", me));
        AssertJUnit.assertFalse("higher life total", wasRevealed(me, current(st3)));
    }

    @Test
    public void noWitnesses() {
        // The opponent controls the most creatures
        newGame();
        plains(4);
        final Card mine = creature("Arbor Elf", me);
        final Card t1 = creature("Woolly Thoctar", opp);
        final Card t2 = creature("Woolly Thoctar", opp);
        cast(hand("No Witnesses", me));
        for (final Card c : List.of(mine, t1, t2)) {
            AssertJUnit.assertTrue(c + " destroyed", in(c, ZoneType.Graveyard));
        }
        AssertJUnit.assertEquals("opponent investigates", 1, clues(opp));
        AssertJUnit.assertEquals("I don't", 0, clues(me));
        AssertJUnit.assertTrue("a Clue is an enchantment", opp.getCardsIn(ZoneType.Battlefield).stream()
                .anyMatch(c -> c.getName().startsWith("Clue") && c.isEnchantment()));

        // I control the most
        newGame();
        plains(4);
        creature("Arbor Elf", me);
        creature("Arbor Elf", me);
        creature("Woolly Thoctar", opp);
        cast(hand("No Witnesses", me));
        AssertJUnit.assertEquals(1, clues(me));
        AssertJUnit.assertEquals(0, clues(opp));

        // A tie: both
        newGame();
        plains(4);
        creature("Arbor Elf", me);
        creature("Woolly Thoctar", opp);
        cast(hand("No Witnesses", me));
        AssertJUnit.assertEquals(1, clues(me));
        AssertJUnit.assertEquals(1, clues(opp));
    }

    @Test
    public void nyxbornShieldmate() {
        newGame();
        plains(1);
        final Card s = hand("Nyxborn Shieldmate", me);
        cast(s);
        AssertJUnit.assertTrue(current(s).isCreature() && current(s).isEnchantment());
        AssertJUnit.assertEquals(102, pt(current(s)));
        AssertJUnit.assertEquals("W", 1, tappedLands(me));

        // Bestow 2W
        newGame();
        plains(3);
        final Card elf = creature("Arbor Elf", me);
        final Card s2 = hand("Nyxborn Shieldmate", me);
        cast(me, alternative(s2, SpellAbility::isBestow), targeting(elf));
        AssertJUnit.assertEquals("bestow cost 2W", 3, tappedLands(me));
        AssertJUnit.assertEquals(elf, current(s2).getEnchantingCard());
        AssertJUnit.assertFalse("an Aura, not a creature", current(s2).isCreature());
        AssertJUnit.assertEquals("+1/+2", 203, pt(current(elf)));
        kill(elf);
        AssertJUnit.assertTrue("a creature again", in(s2, ZoneType.Battlefield) && current(s2).isCreature());
        AssertJUnit.assertEquals(102, pt(current(s2)));
    }

    @Test
    public void ojutaiExemplars() {
        // Tap target creature
        newGame();
        plains(3);
        final Card ex = enter("Ojutai Exemplars", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        AssertJUnit.assertEquals(404, pt(current(ex)));
        choices(me).modes.add("Tap target creature");
        choices(me).targets = List.of(theirs);
        cast(hand("Lifelink", me), elf);
        AssertJUnit.assertTrue("tapped", current(theirs).isTapped());
        AssertJUnit.assertFalse(current(ex).isTapped());

        // First strike and lifelink
        newGame();
        plains(3);
        final Card ex2 = enter("Ojutai Exemplars", me);
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).modes.add("first strike and lifelink");
        cast(hand("Lifelink", me), elf2);
        AssertJUnit.assertTrue(current(ex2).hasKeyword(Keyword.FIRST_STRIKE) && current(ex2).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertFalse(current(elf2).hasKeyword(Keyword.FIRST_STRIKE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("this turn", current(ex2).hasKeyword(Keyword.FIRST_STRIKE));

        // Exile and return tapped
        newGame();
        plains(3);
        final Card ex3 = enter("Ojutai Exemplars", me);
        final Card elf3 = creature("Arbor Elf", me);
        final long ts = current(ex3).getGameTimestamp();
        choices(me).modes.add("then return it");
        cast(hand("Lifelink", me), elf3);
        AssertJUnit.assertTrue(in(ex3, ZoneType.Battlefield));
        AssertJUnit.assertTrue("returned tapped", current(ex3).isTapped());
        AssertJUnit.assertTrue("a new object", current(ex3).getGameTimestamp() != ts);

        // Noncreature spells only, mine only
        newGame();
        plains(3);
        final Card ex4 = enter("Ojutai Exemplars", me);
        final Card elf4 = creature("Arbor Elf", me);
        final Card theirs4 = creature("Woolly Thoctar", opp);
        choices(me).modes.add("Tap target creature");
        choices(me).targets = List.of(theirs4);
        cast(hand("Healers Hawk", me));
        AssertJUnit.assertFalse("a creature spell doesn't trigger it", current(theirs4).isTapped());
        lands("Plains", 1, opp);
        oppCasts("Lifelink", elf4);
        resolve();
        AssertJUnit.assertFalse("nor does the opponent's spell", current(theirs4).isTapped());
        AssertJUnit.assertFalse(current(ex4).isTapped());
    }

    @Test
    public void ordealOfHeliod() {
        newGame();
        plains(2);
        final Card elf = creature("Arbor Elf", me);
        final Card ordeal = hand("Ordeal of Heliod", me);
        cast(ordeal, elf);
        attack(me, null, elf);
        AssertJUnit.assertEquals("a +1/+1 counter when it attacks", 1, p1p1(current(elf)));
        AssertJUnit.assertTrue("not sacrificed yet", in(ordeal, ZoneType.Battlefield));
        AssertJUnit.assertEquals(20, me.getLife());

        // The third counter
        newGame();
        plains(2);
        final Card elf2 = creature("Arbor Elf", me);
        current(elf2).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        final Card ordeal2 = hand("Ordeal of Heliod", me);
        cast(ordeal2, elf2);
        attack(me, null, elf2);
        AssertJUnit.assertEquals(3, p1p1(current(elf2)));
        AssertJUnit.assertTrue("sacrificed at three counters", in(ordeal2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("when you sacrifice it, gain 10", 30, me.getLife());

        // Two counters on it after the attack: not yet
        newGame();
        plains(2);
        final Card elf3 = creature("Arbor Elf", me);
        current(elf3).addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        final Card ordeal3 = hand("Ordeal of Heliod", me);
        cast(ordeal3, elf3);
        attack(me, null, elf3);
        AssertJUnit.assertEquals(2, p1p1(current(elf3)));
        AssertJUnit.assertTrue(in(ordeal3, ZoneType.Battlefield));
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void paladinOfAtonement() {
        newGame();
        final Card pal = creature("Paladin of Atonement", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        AssertJUnit.assertEquals(101, pt(pal));
        damage(theirs, me, 2, false);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("I lost life last turn: counter at each upkeep", 1, p1p1(current(pal)));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("I didn't lose life last turn", 1, p1p1(current(pal)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(1, p1p1(current(pal)));
        // Lost life during the opponent's turn: a counter at my upkeep
        damage(theirs, me, 1, false);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my own upkeep too", 2, p1p1(current(pal)));
        final int life = me.getLife();
        kill(pal);
        AssertJUnit.assertEquals("gain life equal to its toughness", life + 3, me.getLife());

        // Toughness, not power: +2/+0 makes it 3/1
        newGame();
        plains(3);
        final Card p4 = creature("Paladin of Atonement", me);
        cast(hand("Rally the Peasants", me));
        AssertJUnit.assertEquals(301, pt(current(p4)));
        me.setLife(10, null);
        kill(p4);
        AssertJUnit.assertEquals("its toughness as it died", 11, me.getLife());

        // Without a counter: 1
        newGame();
        final Card p2 = creature("Paladin of Atonement", me);
        kill(p2);
        AssertJUnit.assertEquals(21, me.getLife());

        // Never lost life: no counter
        newGame();
        final Card p3 = creature("Paladin of Atonement", me);
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(0, p1p1(current(p3)));
    }

    @Test
    public void phalanxLeader() {
        newGame();
        plains(2);
        final Card leader = creature("Phalanx Leader", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        AssertJUnit.assertEquals(101, pt(leader));
        cast(hand("Lifelink", me), elf);
        AssertJUnit.assertEquals("a spell that doesn't target it", 0, p1p1(current(leader)));
        AssertJUnit.assertEquals(0, p1p1(current(elf)));
        cast(hand("Lifelink", me), leader);
        AssertJUnit.assertEquals("a counter on each creature I control", 1, p1p1(current(leader)));
        AssertJUnit.assertEquals(1, p1p1(current(elf)));
        AssertJUnit.assertEquals("not theirs", 0, p1p1(current(theirs)));

        // An opponent's spell that targets it
        newGame();
        final Card l2 = creature("Phalanx Leader", me);
        final Card e2 = creature("Arbor Elf", me);
        lands("Plains", 1, opp);
        oppCasts("Lifelink", l2);
        resolve();
        AssertJUnit.assertEquals(0, p1p1(current(l2)));
        AssertJUnit.assertEquals(0, p1p1(current(e2)));
    }

    @Test
    public void planarOutburst() {
        newGame();
        plains(5);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card land = lands("Swamp", 1, me).get(0);
        cast(hand("Planar Outburst", me));
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(land, ZoneType.Battlefield));
        AssertJUnit.assertEquals("5 mana", 5, tappedLands(me));

        // Awaken 5-5WW: also five counters on a land, which becomes a 0/0 Elemental creature with haste
        newGame();
        plains(7);
        final Card elf2 = creature("Arbor Elf", me);
        final Card theirs2 = creature("Woolly Thoctar", opp);
        final Card target = lands("Swamp", 1, me).get(0);
        final Card po = hand("Planar Outburst", me);
        cast(me, alternative(po, sa -> sa.getDescription().startsWith("Awaken")), targeting(target));
        AssertJUnit.assertEquals("5WW", 7, tappedLands(me));
        AssertJUnit.assertTrue(in(elf2, ZoneType.Graveyard) && in(theirs2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the awakened land survives", in(target, ZoneType.Battlefield));
        AssertJUnit.assertEquals(5, current(target).getCounters(CounterEnumType.P1P1));
        AssertJUnit.assertTrue(current(target).isCreature() && current(target).isLand());
        AssertJUnit.assertTrue(current(target).getType().hasCreatureType("Elemental"));
        AssertJUnit.assertEquals(505, pt(current(target)));
        AssertJUnit.assertTrue(current(target).hasKeyword(Keyword.HASTE));

        // Nonland creatures only: the awakened land survives a second one
        untapAll(me);
        lands("Plains", 5, me);
        final Card elf3 = creature("Arbor Elf", me);
        cast(hand("Planar Outburst", me));
        AssertJUnit.assertTrue(in(elf3, ZoneType.Graveyard));
        AssertJUnit.assertTrue("a land creature isn't destroyed", in(target, ZoneType.Battlefield));
    }

    @Test
    public void pleaForGuidance() {
        newGame();
        plains(5);
        library(me, "Ghostly Prison", "Lifelink", "Holy Strength", "Woolly Thoctar");
        choices(me).prefer = e -> named(e, "Ghostly Prison") || named(e, "Lifelink");
        cast(hand("Plea for Guidance", me));
        AssertJUnit.assertEquals("two enchantments", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Ghostly Prison"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Lifelink"));
        AssertJUnit.assertEquals("5 mana", 5, tappedLands(me));

        // Only enchantment cards can be found, and up to two (one is fine)
        newGame();
        plains(5);
        library(me, "Ghostly Prison", "Ornithopter", "Woolly Thoctar");
        final List<String> seen = new java.util.ArrayList<>();
        choices(me).prefer = offering(seen);
        cast(hand("Plea for Guidance", me));
        AssertJUnit.assertTrue(seen.contains("Ghostly Prison"));
        AssertJUnit.assertFalse(seen.contains("Ornithopter") || seen.contains("Woolly Thoctar"));
        newGame();
        plains(5);
        library(me, "Ghostly Prison", "Woolly Thoctar");
        choices(me).prefer = called("Ghostly Prison");
        cast(hand("Plea for Guidance", me));
        AssertJUnit.assertEquals("up to two: one found", 1, countNamed(me, ZoneType.Hand, "Ghostly Prison"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        newGame();
        plains(2);
        final Card c = hand("Plea for Guidance", me);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());
    }

    @Test
    public void porcelainLegionnaire() {
        newGame();
        plains(3);
        final Card pl = hand("Porcelain Legionnaire", me);
        cast(pl);
        AssertJUnit.assertTrue(in(pl, ZoneType.Battlefield));
        AssertJUnit.assertEquals(301, pt(current(pl)));
        AssertJUnit.assertTrue(current(pl).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertTrue(current(pl).isArtifact() && current(pl).isCreature());
        AssertJUnit.assertTrue(current(pl).getType().hasCreatureType("Phyrexian") && current(pl).getType().hasCreatureType("Soldier"));
        AssertJUnit.assertEquals("2W", 3, tappedLands(me));
        AssertJUnit.assertEquals("no life paid", 20, me.getLife());

        // Pay 2 life for the white mana
        newGame();
        lands("Island", 2, me);
        final Card pl2 = hand("Porcelain Legionnaire", me);
        cast(pl2);
        AssertJUnit.assertTrue(in(pl2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("2 life for W", 18, me.getLife());
        AssertJUnit.assertEquals(2, tappedLands(me));

        // The 2 generic still has to be paid
        newGame();
        lands("Island", 1, me);
        AssertJUnit.assertFalse(canPay(hand("Porcelain Legionnaire", me).getFirstSpellAbility()));
    }

    @Test
    public void pressurePoint() {
        newGame();
        plains(1);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card pp = hand("Pressure Point", me);
        AssertJUnit.assertTrue(pp.hasFlashSupertype());
        cast(pp, theirs);
        AssertJUnit.assertTrue("tapped", current(theirs).isTapped());
        AssertJUnit.assertEquals("draw a card", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("W", 1, tappedLands(me));
    }

    @Test
    public void profoundJourney() {
        newGame();
        plains(7);
        final Card elf = grave("Arbor Elf", me);
        final Card orn = grave("Ornithopter", me);
        final Card theirs = grave("Arbor Elf", opp);
        final Card spell = hand("Profound Journey", me);
        final SpellAbility sa = spell.getFirstSpellAbility();
        AssertJUnit.assertTrue(canTarget(sa, me, elf));
        AssertJUnit.assertFalse("not the opponent's graveyard", canTarget(sa, me, theirs));
        cast(spell, elf);
        AssertJUnit.assertTrue("returned to the battlefield", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertEquals("gain 4", 24, me.getLife());
        AssertJUnit.assertTrue("rebound: exiled as it resolves", in(spell, ZoneType.Exile));
        AssertJUnit.assertTrue(in(orn, ZoneType.Graveyard));
        choices(me).confirm = true;
        choices(me).targets = List.of(orn);
        choices(me).prefer = c -> c == spell || c == orn;
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertTrue("cast again from exile at the next upkeep", in(orn, ZoneType.Battlefield));
        AssertJUnit.assertEquals("gain 4 again", 28, me.getLife());
        AssertJUnit.assertTrue(in(spell, ZoneType.Graveyard));
        AssertJUnit.assertEquals("without paying its mana cost: the lands untapped and none was tapped", 0, tappedLands(me));
    }

    @Test
    public void quilledSliver() {
        newGame();
        final Card s1 = creature("Quilled Sliver", me);
        final Card s2 = creature("Quilled Sliver", me);
        final Card elf = creature("Arbor Elf", me);
        final Card att = creature("Woolly Thoctar", me);
        AssertJUnit.assertEquals(101, pt(s1));
        choices(me).attackers = List.of(att);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(me).attackers = List.of();
        final SpellAbility sa = ability(current(s2), "damage");
        AssertJUnit.assertTrue(canTarget(sa, me, current(att)));
        AssertJUnit.assertFalse("not a creature that isn't attacking or blocking", canTarget(sa, me, current(elf)));
        AssertJUnit.assertTrue("a Sliver without it has no such ability",
                current(elf).getAllSpellAbilities().stream().noneMatch(x -> x.getDescription().contains("attacking or blocking")));
        activate(s1, "damage", current(att));
        AssertJUnit.assertEquals(1, current(att).getDamage());
        AssertJUnit.assertTrue(current(s1).isTapped());
        activate(s2, "damage", current(att));
        AssertJUnit.assertEquals("each Sliver I control has it", 2, current(att).getDamage());

        // The opponent's Slivers don't get mine
        newGame();
        final Card mySliver = creature("Quilled Sliver", me);
        final Card theirSliver = creature("Quilled Sliver", opp);
        AssertJUnit.assertEquals("each controller's own", 1, current(mySliver).getAllSpellAbilities().stream()
                .filter(x -> x.getDescription().contains("attacking or blocking")).count());
        AssertJUnit.assertEquals(1, current(theirSliver).getAllSpellAbilities().stream()
                .filter(x -> x.getDescription().contains("attacking or blocking")).count());
        kill(mySliver);
        AssertJUnit.assertEquals("still its own", 1, current(theirSliver).getAllSpellAbilities().stream()
                .filter(x -> x.getDescription().contains("attacking or blocking")).count());
    }

    @Test
    public void rallyThePeasants() {
        newGame();
        plains(6);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card spell = hand("Rally the Peasants", me);
        AssertJUnit.assertTrue(spell.hasFlashSupertype());
        cast(spell);
        AssertJUnit.assertEquals("+2/+0", 301, pt(current(elf)));
        AssertJUnit.assertEquals("not theirs", 604, pt(current(theirs)));
        AssertJUnit.assertTrue(in(spell, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2W", 3, tappedLands(me));
        AssertJUnit.assertFalse("flashback 2R needs red mana: three Plains aren't enough", canPay(flashback(spell)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("this turn", 101, pt(current(elf)));

        // Flashback 2R
        newGame();
        lands("Mountain", 1, me);
        plains(2);
        final Card elf2 = creature("Arbor Elf", me);
        final Card g = grave("Rally the Peasants", me);
        AssertJUnit.assertTrue(canPay(flashback(g)));
        cast(me, flashback(g), null);
        AssertJUnit.assertEquals(301, pt(current(elf2)));
        AssertJUnit.assertTrue("exiled", in(g, ZoneType.Exile));
        AssertJUnit.assertEquals(3, tappedLands(me));
    }
}
