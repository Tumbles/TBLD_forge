package forge.tbld;

import forge.ai.ComputerUtil;
import forge.card.MagicColor;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.AlternativeCost;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** Red TBLD cards, third batch: each card's abilities played in an engine game and checked against its text. */
public class TbldRedCards3Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Hidetsugus Second Rite", "Highway Robbery", "Hijack", "Hordeling Outburst", "Howl of the Horde",
            "Impact Tremors", "Ingot Chewer", "Insolent Neonate", "Irencrag Feat", "Irreverent Revelers",
            "Kami of Celebration", "Kiki-Jiki Mirror Breaker", "Kiln Fiend", "Krark-Clan Stoker",
            "Krenko Tin Street Kingpin", "Kuldotha Rebirth", "Lathnu Hellion", "Lava Coil", "Lava Dart",
            "Lightning Axe", "Magic Missile", "Magma Spray", "Makeshift Munitions", "Mana Flare", "Mardu Scout",
            "Markov Blademaster", "Maximize Velocity", "Minotaur Skullcleaver", "Mirror March", "Mizzium Mortars",
            "Mudbutton Torchrunner", "Mutiny", "Nyxborn Rollicker", "Ordeal of Purphoros", "Outpost Siege",
            "Pardic Dragon", "Plasma Bolt", "Play with Fire", "Predator Dragon", "Prophetic Flamespeaker",
            "Pyretic Charge", "Radiant Flames", "Raging Redcap", "Rain of Riches", "Raze", "Reality Scramble",
            "Reckless Abandon", "Reckless Bushwhacker", "Reckless Impulse", "Renegade Tactics");

    private List<Card> mountains(final int n) {
        return lands("Mountain", n, me);
    }

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private long tappedLands(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && current(c).isTapped()).count();
    }

    private long landsInPlay(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count();
    }

    private long creaturesInPlay(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count();
    }

    /** The opponent casts the card from their hand, leaving it on the stack. */
    private SpellAbility oppCasts(final String name, final GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private boolean countered(final SpellAbility spell) {
        return in(spell.getHostCard(), ZoneType.Library) || in(spell.getHostCard(), ZoneType.Graveyard);
    }

    /** Whether the player can cast the card's first spell now: timing, additional costs and "can't be cast" effects (not mana). */
    private boolean canCast(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(current(spell), p);
    }

    /** Whether the player's lands can pay the card's mana cost. */
    private boolean canPay(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    /** Whether the player can play an ability (or the card's spell) with this text now, from where the card is. */
    private boolean canActivate(final Player p, final Card c, final String text) {
        return current(c).getAllPossibleAbilities(p, true).stream().anyMatch(sa -> sa.getDescription().contains(text));
    }

    /** Casts the card from the hand with exactly this many Mountains, which must all be tapped: the spell's whole cost. */
    private Card castPaying(final String name, final int mountains, final GameObject... targets) {
        mountains(mountains);
        final Card c = hand(name, me);
        cast(c, targets);
        AssertJUnit.assertEquals(name + " costs " + mountains, mountains, tappedLands(me));
        return current(c);
    }

    private boolean maybePlayable(final Card c) {
        return !current(c).mayPlay(me).isEmpty();
    }

    private Card top(final Player p) {
        return p.getCardsIn(ZoneType.Library).get(0);
    }

    private void addCounters(final Card c, final CounterEnumType type, final int n) {
        current(c).addCounterInternal(type, n, me, false, null, null);
    }

    private long treasures(final Player p) {
        return tokens(p).stream().filter(c -> c.getType().hasSubtype("Treasure")).count();
    }

    /** A card in my hand whose granted abilities are already in place: statics are refreshed. */
    private Card inHand(final String name) {
        final Card c = hand(name, me);
        resolve();
        return c;
    }

    private static boolean attackable(final Player attacker, final Player defender, final Card... cs) {
        final Combat combat = new Combat(attacker);
        for (final Card c : cs) {
            combat.addAttacker(c, defender);
        }
        return CombatUtil.validateAttackers(combat);
    }

    @Test
    public void hidetsugusSecondRite() {
        newGame();
        mountains(4);
        opp.setLife(10, null);
        final Card rite = hand("Hidetsugus Second Rite", me);
        AssertJUnit.assertTrue("flash", current(rite).hasFlashSupertype());
        cast(rite, opp);
        AssertJUnit.assertEquals("exactly 10 life: 10 damage", 0, opp.getLife());

        for (final int life : new int[] {9, 11}) {
            newGame();
            mountains(4);
            opp.setLife(life, null);
            cast(hand("Hidetsugus Second Rite", me), opp);
            AssertJUnit.assertEquals("not exactly 10: no damage", life, opp.getLife());
        }

        // Any target player: me, at 10
        newGame();
        mountains(4);
        me.setLife(10, null);
        cast(hand("Hidetsugus Second Rite", me), me);
        AssertJUnit.assertEquals("my own life, exactly 10", 0, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());

        // Can't be countered
        newGame();
        mountains(4);
        lands("Island", 4, opp);
        opp.setLife(10, null);
        final SpellAbility rite2 = put(me, hand("Hidetsugus Second Rite", me).getFirstSpellAbility(), targeting(opp));
        final SpellAbility lapse = oppCasts("Memory Lapse", rite2);
        resolve();
        AssertJUnit.assertTrue("Memory Lapse resolved", in(lapse.getHostCard(), ZoneType.Graveyard));
        AssertJUnit.assertEquals("the Rite resolved anyway", 0, opp.getLife());

        // The same counterspell does counter another flash sorcery
        newGame();
        mountains(2);
        lands("Island", 2, opp);
        final SpellAbility touch = put(me, hand("Lava Dart", me).getFirstSpellAbility(), targeting(opp));
        oppCasts("Memory Lapse", touch);
        resolve();
        AssertJUnit.assertEquals("countered", 20, opp.getLife());
        AssertJUnit.assertTrue("on top of my library", in(touch.getHostCard(), ZoneType.Library));
    }

    @Test
    public void highwayRobbery() {
        // Discard a card, draw two
        newGame();
        mountains(2);
        final Card junk = hand("Ornithopter", me);
        choices(me).modes.add("Discard a card");
        choices(me).payUnless = true;
        cast(hand("Highway Robbery", me));
        AssertJUnit.assertTrue("discarded", in(junk, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("1R", 2, tappedLands(me));

        // Sacrifice a land, draw two
        newGame();
        mountains(3);
        final Card keep = hand("Ornithopter", me);
        choices(me).modes.add("Sacrifice a land");
        choices(me).payUnless = true;
        cast(hand("Highway Robbery", me));
        AssertJUnit.assertEquals("sacrificed a land", 2, landsInPlay(me));
        AssertJUnit.assertTrue("no discard", in(keep, ZoneType.Hand));
        AssertJUnit.assertEquals("drew two", 3, count(me, ZoneType.Hand));

        // "You may": declined, nothing is discarded or drawn
        newGame();
        mountains(3);
        final Card keep2 = hand("Ornithopter", me);
        choices(me).modes.add("Discard a card");
        choices(me).payUnless = false;
        cast(hand("Highway Robbery", me));
        AssertJUnit.assertTrue(in(keep2, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(3, landsInPlay(me));

        // Plot 1R, then cast it free on a later turn
        newGame();
        mountains(2);
        final Card plotted = hand("Highway Robbery", me);
        cast(me, alternative(plotted, SpellAbility::isPlotting), null);
        AssertJUnit.assertTrue("plotted", in(plotted, ZoneType.Exile) && current(plotted).isPlotted());
        AssertJUnit.assertEquals("plot 1R", 2, tappedLands(me));
        playUntil(me, PhaseType.MAIN1);
        untapAll(me);
        me.getCardsIn(ZoneType.Battlefield).forEach(c -> c.setTapped(true));
        final Card fodder = hand("Ornithopter", me);
        choices(me).modes.add("Discard a card");
        choices(me).payUnless = true;
        final int before = count(me, ZoneType.Hand);
        cast(me, alternative(me, plotted, SpellAbility::isSpell), null);
        AssertJUnit.assertTrue("cast for free", in(plotted, ZoneType.Graveyard));
        AssertJUnit.assertNotNull(fodder);
        AssertJUnit.assertEquals("discarded a card", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("discard one, draw two", before + 1, count(me, ZoneType.Hand));
    }

    @Test
    public void hijack() {
        newGame();
        mountains(3);
        final Card elf = creature("Arbor Elf", opp);
        elf.setTapped(true);
        cast(hand("Hijack", me), elf);
        AssertJUnit.assertEquals("I control it", me, current(elf).getController());
        AssertJUnit.assertFalse("untapped", current(elf).isTapped());
        AssertJUnit.assertTrue("haste", current(elf).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("back this turn", opp, current(elf).getController());

        // An artifact that isn't a creature
        newGame();
        mountains(3);
        final Card treasure = addToken("c_a_treasure_sac", opp);
        cast(hand("Hijack", me), treasure);
        AssertJUnit.assertEquals(me, current(treasure).getController());
        AssertJUnit.assertFalse("not a creature", current(treasure).isCreature());

        // A Vehicle becomes a creature this turn
        newGame();
        mountains(3);
        final Card cart = enter("Careening Mine Cart", opp);
        AssertJUnit.assertFalse(current(cart).isCreature());
        cast(hand("Hijack", me), cart);
        AssertJUnit.assertEquals(me, current(cart).getController());
        AssertJUnit.assertTrue("a Vehicle is a creature too", current(cart).isCreature() && current(cart).isArtifact());
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals(opp, current(cart).getController());
        AssertJUnit.assertFalse("only this turn", current(cart).isCreature());

        // Not a land
        newGame();
        final Card hij = hand("Hijack", me);
        AssertJUnit.assertTrue("an artifact creature is a target", canTarget(hij, me, creature("Ornithopter", opp)));
        AssertJUnit.assertFalse("a land isn't", canTarget(hij, me, lands("Mountain", 1, opp).get(0)));
        AssertJUnit.assertFalse("a player isn't", canTarget(hij, me, opp));
    }

    private static boolean canTarget(final Card spell, final Player p, final GameObject target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    @Test
    public void hordelingOutburst() {
        newGame();
        mountains(3);
        final Card hb = hand("Hordeling Outburst", me);
        AssertJUnit.assertTrue("flash", current(hb).hasFlashSupertype());
        cast(hb);
        AssertJUnit.assertEquals("1RR", 3, tappedLands(me));
        AssertJUnit.assertEquals(3, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.getType().hasSubtype("Goblin"));
            AssertJUnit.assertTrue("red", t.getColor().hasAnyColor(MagicColor.RED));
            t.setSickness(false);
        }
        final Card one = tokens(me).get(0);
        final Card two = tokens(me).get(1);
        AssertJUnit.assertFalse("can't attack alone", attackable(me, opp, current(one)));
        AssertJUnit.assertTrue("with another creature", attackable(me, opp, current(one), current(two)));
        final Card attacker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertNotNull("can't block alone", CombatUtil.validateBlocks(blocking(attacker, me, one), me));
        AssertJUnit.assertNull("with another creature", CombatUtil.validateBlocks(blocking(attacker, me, one, two), me));
    }

    /** A combat in which the attacker (of the other player) attacks the defender and these creatures block it. */
    private Combat blocking(final Card attacker, final Player defender, final Card... blockers) {
        final Combat c = new Combat(attacker.getController());
        c.addAttacker(current(attacker), defender);
        for (final Card b : blockers) {
            c.addBlocker(current(attacker), current(b));
        }
        return c;
    }

    @Test
    public void howlOfTheHorde() {
        // The next sorcery is copied once
        newGame();
        mountains(7);
        cast(hand("Howl of the Horde", me));
        cast(hand("Flame Rift", me));
        AssertJUnit.assertEquals("Flame Rift and its copy: 4 + 4", 12, opp.getLife());
        AssertJUnit.assertEquals(12, me.getLife());
        cast(hand("Flame Rift", me));
        AssertJUnit.assertEquals("only the next sorcery", 8, opp.getLife());
        AssertJUnit.assertEquals(8, me.getLife());

        // A creature spell isn't a sorcery; an opposing sorcery isn't copied
        newGame();
        mountains(5);
        lands("Mountain", 2, opp);
        cast(hand("Howl of the Horde", me));
        cast(hand("Ornithopter", me));
        cast(hand("Lava Dart", opp), me);
        AssertJUnit.assertEquals("their Lava Dart isn't copied", 19, me.getLife());
        cast(hand("Flame Rift", me));
        AssertJUnit.assertEquals("mine is: 4 + 4 to each player", 11, me.getLife());
        AssertJUnit.assertEquals(12, opp.getLife());

        // Raid: two additional copies if I attacked this turn
        newGame();
        mountains(5);
        final Card orn = creature("Ornithopter", me);
        attack(me, null, orn);
        cast(hand("Howl of the Horde", me));
        cast(hand("Flame Rift", me));
        AssertJUnit.assertEquals("raid: the spell and three copies, 4 x 4", 4, opp.getLife());
        AssertJUnit.assertEquals(4, me.getLife());
    }

    @Test
    public void impactTremors() {
        newGame();
        mountains(5);
        cast(hand("Impact Tremors", me));
        AssertJUnit.assertEquals("1R", 2, tappedLands(me));
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals("a creature entered under my control", 19, opp.getLife());
        creature("Woolly Thoctar", opp);
        AssertJUnit.assertEquals("an opposing creature doesn't count", 19, opp.getLife());
        AssertJUnit.assertEquals("and it never hurts me", 20, me.getLife());
        cast(hand("Hordeling Outburst", me));
        AssertJUnit.assertEquals("three tokens: 1 damage each", 16, opp.getLife());
        enter("Impact Tremors", me);
        AssertJUnit.assertEquals("a noncreature permanent doesn't trigger it", 16, opp.getLife());
        creature("Ornithopter", me);
        AssertJUnit.assertEquals("two Tremors: 1 each", 14, opp.getLife());
    }

    @Test
    public void ingotChewer() {
        newGame();
        final Card orn = creature("Ornithopter", opp);
        choices(me).targets = List.of(orn);
        final Card chewer = castPaying("Ingot Chewer", 5);
        AssertJUnit.assertEquals(303, pt(chewer));
        AssertJUnit.assertTrue("an enchantment creature", chewer.isEnchantment() && chewer.isCreature());
        AssertJUnit.assertTrue(chewer.getType().hasSubtype("Elemental"));
        AssertJUnit.assertTrue("destroyed the artifact", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertTrue("and stays", in(chewer, ZoneType.Battlefield));

        // Flash
        newGame();
        mountains(5);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Ingot Chewer", me), me));

        // Evoke R: sacrificed, but the artifact is still destroyed
        newGame();
        mountains(2);
        final Card orn2 = creature("Ornithopter", opp);
        choices(me).targets = List.of(orn2);
        final Card e = hand("Ingot Chewer", me);
        cast(me, alternative(e, SpellAbility::isEvoke), null);
        AssertJUnit.assertEquals("evoke R", 1, tappedLands(me));
        AssertJUnit.assertTrue("sacrificed", in(e, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the artifact is destroyed", in(orn2, ZoneType.Graveyard));
    }

    @Test
    public void insolentNeonate() {
        newGame();
        final Card n = creature("Insolent Neonate", me);
        AssertJUnit.assertEquals(101, pt(n));
        AssertJUnit.assertTrue(n.hasKeyword(Keyword.MENACE));
        AssertJUnit.assertFalse("no card to discard", canActivate(me, n, "Draw a card"));
        final Card junk = hand("Ornithopter", me);
        AssertJUnit.assertTrue(canActivate(me, n, "Draw a card"));
        activate(n, "Draw a card");
        AssertJUnit.assertTrue("discarded", in(junk, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed itself", in(n, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));

        // Menace
        newGame();
        final Card m = creature("Insolent Neonate", me);
        final Card b1 = creature("Ornithopter", opp);
        final Card b2 = creature("Ornithopter", opp);
        AssertJUnit.assertNotNull("one blocker isn't enough", CombatUtil.validateBlocks(blocking(m, opp, b1), opp));
        AssertJUnit.assertNull("two are", CombatUtil.validateBlocks(blocking(m, opp, b1, b2), opp));
    }

    @Test
    public void irencragFeat() {
        newGame();
        mountains(4);
        cast(hand("Irencrag Feat", me));
        AssertJUnit.assertEquals("RRRRRRR", 7, me.getManaPool().getAmountOfColor(MagicColor.RED));
        AssertJUnit.assertEquals(7, me.getManaPool().totalMana());
        final Card r1 = hand("Flame Rift", me);
        final Card r2 = hand("Flame Rift", me);
        AssertJUnit.assertTrue("one more spell", canCast(r1, me));
        cast(r1);
        AssertJUnit.assertEquals("paid with the mana in my pool", 5, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(16, opp.getLife());
        AssertJUnit.assertFalse("no second spell", canCast(r2, me));
        AssertJUnit.assertTrue("the opponent may cast spells", canCast(hand("Lava Dart", opp), opp));

        // It lasts this turn only
        playUntil(opp, PhaseType.MAIN1);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("next turn", canCast(r2, me));

        // Without a spell cast, still one
        newGame();
        mountains(4);
        cast(hand("Irencrag Feat", me));
        final Card r3 = hand("Flame Rift", me);
        final Card r4 = hand("Flame Rift", me);
        AssertJUnit.assertTrue(canCast(r3, me));
        AssertJUnit.assertTrue(canCast(r4, me));
    }

    @Test
    public void irreverentRevelers() {
        newGame();
        mountains(3);
        final Card art = creature("Ornithopter", opp);
        choices(me).modes.add("Destroy target artifact");
        choices(me).targets = List.of(art);
        final Card rev = castPaying("Irreverent Revelers", 3);
        AssertJUnit.assertEquals(202, pt(rev));
        AssertJUnit.assertTrue(rev.hasKeyword(Keyword.MENACE));
        AssertJUnit.assertTrue("destroyed", in(art, ZoneType.Graveyard));
        AssertJUnit.assertFalse("no haste", current(rev).hasKeyword(Keyword.HASTE));

        newGame();
        mountains(3);
        final Card elf = enter("Arbor Elf", me);
        final Card theirs = enter("Arbor Elf", opp);
        choices(me).modes.add("gain haste");
        final Card rev2 = castPaying("Irreverent Revelers", 3);
        AssertJUnit.assertTrue("my creature has haste", current(elf).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("so does the Revelers", current(rev2).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse("theirs doesn't", current(theirs).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn only", current(elf).hasKeyword(Keyword.HASTE));
    }

    @Test
    public void kamiOfCelebration() {
        // A modified creature attacks: exile the top card, I may play it
        newGame();
        final Card kami = creature("Kami of Celebration", me);
        AssertJUnit.assertEquals(303, pt(kami));
        final Card atk = creature("Arbor Elf", me);
        addCounters(atk, CounterEnumType.P1P1, 1);
        final Card top = top(me);
        attack(me, null, atk);
        AssertJUnit.assertTrue("the top card is exiled", in(top, ZoneType.Exile));
        AssertJUnit.assertTrue("and I may play it", maybePlayable(top));
        AssertJUnit.assertEquals("only one card", 1, count(me, ZoneType.Exile));

        // An unmodified creature doesn't
        newGame();
        creature("Kami of Celebration", me);
        final Card plain = creature("Arbor Elf", me);
        final int library = count(me, ZoneType.Library);
        attack(me, null, plain);
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(library, count(me, ZoneType.Library));

        // An Aura counts as a modification
        newGame();
        lands("Island", 2, me);
        creature("Kami of Celebration", me);
        final Card aura = creature("Arbor Elf", me);
        cast(hand("Ghostly Wings", me), aura);
        AssertJUnit.assertTrue(aura.isEnchanted() || current(aura).isEnchanted());
        final Card top2 = top(me);
        attack(me, null, aura);
        AssertJUnit.assertTrue("exiled: enchanted is modified", in(top2, ZoneType.Exile));

        // The opponent's modified creature doesn't count
        newGame();
        creature("Kami of Celebration", opp);
        final Card mine = creature("Arbor Elf", me);
        addCounters(mine, CounterEnumType.P1P1, 1);
        final Card theirs = creature("Arbor Elf", opp);
        addCounters(theirs, CounterEnumType.P1P1, 1);
        final int lib = count(opp, ZoneType.Library);
        attack(me, null, mine);
        AssertJUnit.assertEquals("their Kami: not their creature that attacked", lib, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));

        // The Kami itself, with a counter
        newGame();
        final Card k2 = creature("Kami of Celebration", me);
        addCounters(k2, CounterEnumType.P1P1, 1);
        final Card top3 = top(me);
        attack(me, null, k2);
        AssertJUnit.assertTrue("a modified Kami", in(top3, ZoneType.Exile));

        // A spell cast from exile (plotted Pyretic Charge): +1/+1 counter on target creature I control
        newGame();
        mountains(4);
        creature("Kami of Celebration", me);
        final Card elf = creature("Arbor Elf", me);
        final Card plotted = hand("Pyretic Charge", me);
        cast(me, alternative(plotted, SpellAbility::isPlotting), null);
        AssertJUnit.assertEquals("plotting isn't casting", 0, p1p1(elf));
        playUntil(me, PhaseType.MAIN1);
        choices(me).targets = List.of(elf);
        cast(me, alternative(me, plotted, SpellAbility::isSpell), null);
        AssertJUnit.assertTrue("cast from exile", in(plotted, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a counter for a spell cast from exile", 1, p1p1(elf));

        // Cast from my hand: no counter
        newGame();
        mountains(5);
        creature("Kami of Celebration", me);
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf2);
        cast(hand("Pyretic Charge", me));
        AssertJUnit.assertEquals(0, p1p1(elf2));
    }

    @Test
    public void kikiJikiMirrorBreaker() {
        newGame();
        final Card kiki = creature("Kiki-Jiki Mirror Breaker", me);
        AssertJUnit.assertEquals(202, pt(kiki));
        AssertJUnit.assertTrue(kiki.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(kiki.getType().hasSupertype(forge.card.CardType.Supertype.Legendary));
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card legend = creature("Krenko Tin Street Kingpin", me);
        final SpellAbility ab = ability(current(kiki), "Create a token");
        AssertJUnit.assertFalse("not a legendary creature", canTargetAbility(ab, legend));
        AssertJUnit.assertFalse("not Kiki-Jiki itself", canTargetAbility(ab, kiki));
        AssertJUnit.assertFalse("not their creature", canTargetAbility(ab, theirs));
        AssertJUnit.assertTrue(canTargetAbility(ab, elf));
        activate(kiki, "Create a token", elf);
        AssertJUnit.assertTrue("tapped", current(kiki).isTapped());
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card copy = tokens(me).get(0);
        AssertJUnit.assertEquals("a copy of the Elf", "Arbor Elf", copy.getName());
        AssertJUnit.assertTrue("with haste", current(copy).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse("the real one has none", current(elf).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse("a tapped Kiki-Jiki can't do it again", canActivate(me, kiki, "Create a token"));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("sacrificed at the end step", in(copy, ZoneType.Graveyard) || tokens(me).isEmpty());
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertTrue("the real creature stays", in(elf, ZoneType.Battlefield));
    }

    private boolean canTargetAbility(final SpellAbility ab, final GameObject target) {
        ab.setActivatingPlayer(me);
        ab.resetTargets();
        return ab.canTarget(target);
    }

    @Test
    public void kilnFiend() {
        newGame();
        mountains(4);
        lands("Mountain", 1, opp);
        final Card kf = creature("Kiln Fiend", me);
        AssertJUnit.assertEquals(102, pt(kf));
        cast(hand("Flame Rift", me));
        AssertJUnit.assertEquals("a sorcery: +3/+0", 402, pt(current(kf)));
        cast(hand("Lava Dart", me), opp);
        AssertJUnit.assertEquals("another: +3/+0 more", 702, pt(current(kf)));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("a creature spell isn't a sorcery", 702, pt(current(kf)));
        cast(hand("Lava Dart", opp), me);
        AssertJUnit.assertEquals("their sorcery doesn't count", 702, pt(current(kf)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 102, pt(current(kf)));
    }

    @Test
    public void krarkClanStoker() {
        newGame();
        final Card stoker = creature("Krark-Clan Stoker", me);
        AssertJUnit.assertEquals(101, pt(stoker));
        AssertJUnit.assertTrue(stoker.hasKeyword(Keyword.HASTE));
        final Card gob = creature("Goblin Sledder", me);
        final Card orn = creature("Ornithopter", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirGoblin = creature("Goblin Sledder", opp);
        creature("Ornithopter", opp);
        AssertJUnit.assertTrue("another Goblin has it", canActivate(me, gob, "Sacrifice an artifact"));
        AssertJUnit.assertTrue("so does the Stoker", canActivate(me, stoker, "Sacrifice an artifact"));
        AssertJUnit.assertFalse("a non-Goblin doesn't", canActivate(me, elf, "Sacrifice an artifact"));
        AssertJUnit.assertFalse("neither do their Goblins", canActivate(opp, theirGoblin, "Sacrifice an artifact"));
        mana(gob, "Sacrifice an artifact");
        AssertJUnit.assertEquals("RR", 2, me.getManaPool().getAmountOfColor(MagicColor.RED));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        AssertJUnit.assertTrue("tapped", current(gob).isTapped());
        AssertJUnit.assertTrue("sacrificed the artifact", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertFalse("no artifact left", canActivate(me, stoker, "Sacrifice an artifact"));
        final Card orn2 = creature("Ornithopter", me);
        mana(stoker, "Sacrifice an artifact");
        AssertJUnit.assertEquals("RR more", 4, me.getManaPool().getAmountOfColor(MagicColor.RED));
        AssertJUnit.assertTrue(in(orn2, ZoneType.Graveyard));
    }

    @Test
    public void krenkoTinStreetKingpin() {
        newGame();
        final Card k = creature("Krenko Tin Street Kingpin", me);
        AssertJUnit.assertEquals(102, pt(k));
        AssertJUnit.assertTrue(k.getType().hasSupertype(forge.card.CardType.Supertype.Legendary));
        attack(me, null, k);
        AssertJUnit.assertEquals("a +1/+1 counter", 1, p1p1(k));
        AssertJUnit.assertEquals("1 token (X = 1)", 1, tokens(me).size());
        AssertJUnit.assertEquals("2 damage", 18, opp.getLife());
        attack(me, null, k);
        AssertJUnit.assertEquals(2, p1p1(k));
        AssertJUnit.assertEquals("2 more tokens (X = 2)", 3, tokens(me).size());
        playUntil(me, PhaseType.MAIN1);
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.getType().hasSubtype("Goblin"));
            AssertJUnit.assertTrue("red", t.getColor().hasAnyColor(MagicColor.RED));
            t.setSickness(false);
        }
        final Card t1 = tokens(me).get(0);
        final Card t2 = tokens(me).get(1);
        AssertJUnit.assertFalse("can't attack alone", attackable(me, opp, current(t1)));
        AssertJUnit.assertTrue("with another creature", attackable(me, opp, current(t1), current(t2)));
        final Card attacker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertNotNull("can't block alone", CombatUtil.validateBlocks(blocking(attacker, me, t1), me));

        // Counters already on it count
        newGame();
        final Card k2 = creature("Krenko Tin Street Kingpin", me);
        addCounters(k2, CounterEnumType.P1P1, 2);
        attack(me, null, k2);
        AssertJUnit.assertEquals(3, p1p1(k2));
        AssertJUnit.assertEquals("X = 3", 3, tokens(me).size());

        // Another creature's attack does nothing
        newGame();
        creature("Krenko Tin Street Kingpin", me);
        final Card elf = creature("Arbor Elf", me);
        attack(me, null, elf);
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void kuldothaRebirth() {
        newGame();
        mountains(1);
        final Card orn = creature("Ornithopter", me);
        cast(hand("Kuldotha Rebirth", me));
        AssertJUnit.assertEquals("R", 1, tappedLands(me));
        AssertJUnit.assertTrue("sacrificed an artifact", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertEquals(3, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.getType().hasSubtype("Goblin"));
            AssertJUnit.assertTrue("red", t.getColor().hasAnyColor(MagicColor.RED));
            t.setSickness(false);
        }
        AssertJUnit.assertFalse("can't attack alone", attackable(me, opp, current(tokens(me).get(0))));
        AssertJUnit.assertTrue(attackable(me, opp, current(tokens(me).get(0)), current(tokens(me).get(1))));

        // No artifact, no spell (a creature that isn't an artifact doesn't do)
        newGame();
        mountains(1);
        creature("Arbor Elf", me);
        AssertJUnit.assertFalse(canCast(hand("Kuldotha Rebirth", me), me));
        creature("Ornithopter", opp);
        AssertJUnit.assertFalse("their artifact isn't mine to sacrifice", canCast(hand("Kuldotha Rebirth", me), me));
    }

    @Test
    public void lathnuHellion() {
        newGame();
        mountains(3);
        choices(me).payUnless = true;
        final Card h = castPaying("Lathnu Hellion", 3);
        AssertJUnit.assertEquals(404, pt(h));
        AssertJUnit.assertTrue(h.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("EE", 2, me.getCounters(CounterEnumType.ENERGY));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("paid EE at my end step", in(h, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("no energy: sacrificed at my next end step", in(h, ZoneType.Graveyard));

        // Not paying
        newGame();
        mountains(3);
        choices(me).payUnless = false;
        final Card h2 = castPaying("Lathnu Hellion", 3);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("sacrificed", in(h2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("the energy is kept", 2, me.getCounters(CounterEnumType.ENERGY));

        // Not on the opponent's end step
        newGame();
        mountains(3);
        choices(me).payUnless = false;
        final Card h3 = castPaying("Lathnu Hellion", 3);
        AssertJUnit.assertTrue(in(h3, ZoneType.Battlefield));
    }

    @Test
    public void lavaCoil() {
        newGame();
        mountains(2);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Lava Coil", me), t);
        AssertJUnit.assertEquals("1R", 2, tappedLands(me));
        AssertJUnit.assertTrue("4 damage kills it: exiled instead", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));

        // It survives 4 damage, but if it would die this turn it is exiled
        newGame();
        mountains(2);
        final Card big = creature("Woolly Thoctar", opp);
        addCounters(big, CounterEnumType.P1P1, 1);
        cast(hand("Lava Coil", me), big);
        AssertJUnit.assertEquals(4, current(big).getDamage());
        AssertJUnit.assertTrue(in(big, ZoneType.Battlefield));
        kill(big);
        AssertJUnit.assertTrue("exiled when it would die later this turn", in(big, ZoneType.Exile));

        // Other creatures die normally
        newGame();
        mountains(2);
        final Card target = creature("Woolly Thoctar", opp);
        addCounters(target, CounterEnumType.P1P1, 1);
        final Card other = creature("Arbor Elf", opp);
        cast(hand("Lava Coil", me), target);
        kill(other);
        AssertJUnit.assertTrue("not exiled", in(other, ZoneType.Graveyard));

        // Creatures only
        newGame();
        final Card lc = hand("Lava Coil", me);
        AssertJUnit.assertFalse(canTarget(lc, me, opp));
    }

    @Test
    public void lavaDart() {
        newGame();
        mountains(3);
        final Card d = hand("Lava Dart", me);
        AssertJUnit.assertTrue("flash", current(d).hasFlashSupertype());
        cast(d, opp);
        AssertJUnit.assertEquals("R", 1, tappedLands(me));
        AssertJUnit.assertEquals(19, opp.getLife());

        // Flashback: sacrifice a Mountain, no mana
        final SpellAbility fb = alternative(d, SpellAbility::isFlashback);
        final Card elf = creature("Arbor Elf", opp);
        cast(me, fb, targeting(elf));
        AssertJUnit.assertTrue("1 damage kills the Elf", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("sacrificed a Mountain", 2, landsInPlay(me));
        AssertJUnit.assertEquals("no mana for flashback", 1, tappedLands(me));
        AssertJUnit.assertTrue("exiled", in(d, ZoneType.Exile));

        // No Mountain, no flashback
        newGame();
        lands("Forest", 2, me);
        final Card d2 = grave("Lava Dart", me);
        AssertJUnit.assertFalse(canFlashback(d2));
        lands("Mountain", 1, me);
        AssertJUnit.assertTrue(canFlashback(d2));
    }

    private boolean canFlashback(final Card c) {
        return current(c).getAllPossibleAbilities(me, true).stream().anyMatch(SpellAbility::isFlashback);
    }

    private List<SpellAbility> additionalCostSpells(final Card c) {
        final SpellAbility base = current(c).getFirstSpellAbility();
        base.setActivatingPlayer(c.getController());
        return forge.game.GameActionUtil.getAdditionalCostSpell(base);
    }

    private static boolean discards(final SpellAbility sa) {
        return sa.getPayCosts().hasSpecificCostType(forge.game.cost.CostDiscard.class);
    }

    @Test
    public void lightningAxe() {
        // Discard a card
        newGame();
        mountains(1);
        final Card junk = hand("Ornithopter", me);
        final Card t = creature("Woolly Thoctar", opp);
        final Card axe = hand("Lightning Axe", me);
        AssertJUnit.assertTrue("flash", current(axe).hasFlashSupertype());
        cast(me, additionalCostSpells(axe).stream().filter(TbldRedCards3Test::discards).findFirst().orElseThrow(), targeting(t));
        AssertJUnit.assertEquals("R", 1, tappedLands(me));
        AssertJUnit.assertTrue("discarded", in(junk, ZoneType.Graveyard));
        AssertJUnit.assertTrue("5 damage", in(t, ZoneType.Graveyard));

        // Pay 5
        newGame();
        mountains(6);
        final Card t2 = creature("Woolly Thoctar", opp);
        final Card axe2 = hand("Lightning Axe", me);
        cast(me, additionalCostSpells(axe2).stream().filter(x -> !discards(x)).findFirst().orElseThrow(), targeting(t2));
        AssertJUnit.assertEquals("R and 5", 6, tappedLands(me));
        AssertJUnit.assertTrue(in(t2, ZoneType.Graveyard));

        // Not enough: 5 Mountains and no card
        newGame();
        final List<Card> five = mountains(5);
        final Card t3 = creature("Woolly Thoctar", opp);
        final Card axe3 = hand("Lightning Axe", me);
        AssertJUnit.assertFalse(ComputerUtil.handlePlayingSpellAbility(me,
                additionalCostSpells(axe3).stream().filter(x -> !discards(x)).findFirst().orElseThrow(), targeting(t3)));
        AssertJUnit.assertEquals("nothing paid", 0, five.stream().filter(c -> current(c).isTapped()).count());

        // Creatures only: 5 damage, not 6
        newGame();
        mountains(1);
        final Card big = creature("Woolly Thoctar", opp);
        addCounters(big, CounterEnumType.P1P1, 2);
        hand("Ornithopter", me);
        cast(me, additionalCostSpells(hand("Lightning Axe", me)).stream().filter(TbldRedCards3Test::discards).findFirst().orElseThrow(), targeting(big));
        AssertJUnit.assertEquals("5 damage", 5, current(big).getDamage());
        AssertJUnit.assertFalse(canTarget(axe, me, opp));
    }

    @Test
    public void magicMissile() {
        // 3 damage to one target
        newGame();
        mountains(3);
        final Card mm = hand("Magic Missile", me);
        cast(me, mm.getFirstSpellAbility(), sa -> {
            sa.getTargets().add(opp);
            sa.addDividedAllocation(opp, 3);
        });
        AssertJUnit.assertEquals("1RR", 3, tappedLands(me));
        AssertJUnit.assertEquals(17, opp.getLife());

        // 1 + 1 + 1 among three targets
        newGame();
        mountains(3);
        final Card a = creature("Arbor Elf", opp);
        final Card b = creature("Arbor Elf", opp);
        final Card mm2 = hand("Magic Missile", me);
        AssertJUnit.assertEquals("up to three targets", 3, mm2.getFirstSpellAbility().getMaxTargets());
        AssertJUnit.assertEquals("3 damage to divide", "3", mm2.getFirstSpellAbility().getParam("DividedAsYouChoose"));
        cast(me, mm2.getFirstSpellAbility(), sa -> {
            sa.getTargets().add(opp);
            sa.getTargets().add(a);
            sa.getTargets().add(b);
            sa.addDividedAllocation(opp, 1);
            sa.addDividedAllocation(a, 1);
            sa.addDividedAllocation(b, 1);
        });
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertTrue(in(a, ZoneType.Graveyard) && in(b, ZoneType.Graveyard));

        // 2 + 1
        newGame();
        mountains(3);
        final Card t = creature("Woolly Thoctar", opp);
        final Card mm3 = hand("Magic Missile", me);
        cast(me, mm3.getFirstSpellAbility(), sa -> {
            sa.getTargets().add(t);
            sa.getTargets().add(opp);
            sa.addDividedAllocation(t, 2);
            sa.addDividedAllocation(opp, 1);
        });
        AssertJUnit.assertEquals(2, current(t).getDamage());
        AssertJUnit.assertEquals(19, opp.getLife());

        // Can't be countered
        newGame();
        mountains(3);
        lands("Island", 4, opp);
        final SpellAbility mmSa = put(me, hand("Magic Missile", me).getFirstSpellAbility(), sa -> {
            sa.getTargets().add(opp);
            sa.addDividedAllocation(opp, 3);
        });
        oppCasts("Memory Lapse", mmSa);
        resolve();
        AssertJUnit.assertEquals("resolved despite the counterspell", 17, opp.getLife());
    }

    @Test
    public void magmaSpray() {
        newGame();
        mountains(1);
        final Card elf = creature("Arbor Elf", opp);
        final Card ms = hand("Magma Spray", me);
        AssertJUnit.assertTrue("flash", current(ms).hasFlashSupertype());
        cast(ms, elf);
        AssertJUnit.assertTrue("2 damage kills it: exiled instead", in(elf, ZoneType.Exile));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));

        // 2 damage doesn't kill a 6/4, but it's exiled if it dies this turn
        newGame();
        mountains(1);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Magma Spray", me), t);
        AssertJUnit.assertEquals(2, current(t).getDamage());
        kill(t);
        AssertJUnit.assertTrue(in(t, ZoneType.Exile));

        // Cycling 2
        newGame();
        mountains(2);
        final Card cyc = hand("Magma Spray", me);
        activate(cyc, "Cycling");
        AssertJUnit.assertEquals("cycling 2", 2, tappedLands(me));
        AssertJUnit.assertTrue(in(cyc, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
    }

    @Test
    public void makeshiftMunitions() {
        // Sacrifice an artifact
        newGame();
        mountains(3);
        final Card mm = enter("Makeshift Munitions", me);
        final Card treasure = addToken("c_a_treasure_sac", me);
        activate(mm, "deals 1 damage", opp);
        AssertJUnit.assertEquals("1", 1, tappedLands(me));
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertTrue("the artifact is sacrificed", tokens(me).isEmpty() || !in(treasure, ZoneType.Battlefield));

        // Sacrifice a creature, target a creature
        newGame();
        mountains(3);
        final Card mm2 = enter("Makeshift Munitions", me);
        final Card fodder = creature("Arbor Elf", me);
        final Card victim = creature("Arbor Elf", opp);
        activate(mm2, "deals 1 damage", victim);
        AssertJUnit.assertTrue("sacrificed", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertTrue("1 damage kills it", in(victim, ZoneType.Graveyard));
        AssertJUnit.assertEquals(20, opp.getLife());

        // Only an artifact or a creature, and it costs 1
        newGame();
        mountains(2);
        final Card mm3 = enter("Makeshift Munitions", me);
        AssertJUnit.assertFalse("lands aren't artifacts or creatures", canActivate(me, mm3, "deals 1 damage"));
        creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("their creature isn't mine to sacrifice", canActivate(me, mm3, "deals 1 damage"));
        untapAll(me);
        creature("Arbor Elf", me);
        AssertJUnit.assertTrue(canActivate(me, mm3, "deals 1 damage"));
        final SpellAbility ab = ability(current(mm3), "deals 1 damage");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertTrue(forge.ai.ComputerUtilMana.canPayManaCost(ab.getPayCosts(), ab, me, 0, false));
        me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).forEach(c -> c.setTapped(true));
        AssertJUnit.assertFalse("1 mana needed", forge.ai.ComputerUtilMana.canPayManaCost(ab.getPayCosts(), ab, me, 0, false));
    }

    @Test
    public void manaFlare() {
        newGame();
        enter("Mana Flare", me);
        final Card mountain = lands("Mountain", 1, me).get(0);
        mana(mountain, null);
        AssertJUnit.assertEquals("R and the extra R", 2, me.getManaPool().getAmountOfColor(MagicColor.RED));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());

        // Any player's lands
        final Card forest = lands("Forest", 1, opp).get(0);
        mana(forest, null);
        AssertJUnit.assertEquals("G and the extra G for them", 2, opp.getManaPool().getAmountOfColor(MagicColor.GREEN));
        AssertJUnit.assertEquals(2, opp.getManaPool().totalMana());
        AssertJUnit.assertEquals("mine is unchanged", 2, me.getManaPool().totalMana());

        // Any type: colorless too
        final Card wastes = lands("Wastes", 1, me).get(0);
        mana(wastes, null);
        AssertJUnit.assertEquals("CC", 2, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.COLORLESS));

        // A land only
        newGame();
        enter("Mana Flare", me);
        final Card treasure = addToken("c_a_treasure_sac", me);
        mana(treasure, null);
        AssertJUnit.assertEquals("a Treasure gives one mana", 1, me.getManaPool().totalMana());
    }

    @Test
    public void marduScout() {
        // Dash 1R
        newGame();
        mountains(2);
        final Card scout = hand("Mardu Scout", me);
        cast(me, alternative(scout, SpellAbility::isDash), null);
        AssertJUnit.assertEquals("dash 1R", 2, tappedLands(me));
        AssertJUnit.assertEquals(301, pt(current(scout)));
        AssertJUnit.assertTrue("haste", current(scout).hasKeyword(Keyword.HASTE));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("returned to my hand", in(scout, ZoneType.Hand));

        // Another Scout makes dash cost 1 less
        newGame();
        mountains(2);
        creature("Mardu Scout", me);
        final Card s2 = hand("Mardu Scout", me);
        cast(me, alternative(s2, SpellAbility::isDash), null);
        AssertJUnit.assertEquals("dash R", 1, tappedLands(me));

        // Goblin Heelcutter: dash 2R, with a Scout 1R, without 2R
        newGame();
        mountains(3);
        creature("Mardu Scout", me);
        cast(me, alternative(hand("Goblin Heelcutter", me), SpellAbility::isDash), null);
        AssertJUnit.assertEquals("dash 1R", 2, tappedLands(me));

        newGame();
        mountains(3);
        cast(me, alternative(hand("Goblin Heelcutter", me), SpellAbility::isDash), null);
        AssertJUnit.assertEquals("dash 2R", 3, tappedLands(me));

        // Not for the opponent
        newGame();
        lands("Mountain", 3, opp);
        creature("Mardu Scout", me);
        playUntil(opp, PhaseType.MAIN1);
        final Card heel = hand("Goblin Heelcutter", opp);
        cast(opp, alternative(opp, heel, SpellAbility::isDash), null);
        AssertJUnit.assertEquals("their dash costs 2R", 3, tappedLands(opp));

        // Only dash costs: the regular cost is unchanged
        newGame();
        mountains(4);
        creature("Mardu Scout", me);
        cast(hand("Goblin Heelcutter", me));
        AssertJUnit.assertEquals("3R", 4, tappedLands(me));
    }

    @Test
    public void markovBlademaster() {
        newGame();
        final Card mb = creature("Markov Blademaster", me);
        AssertJUnit.assertEquals(101, pt(mb));
        AssertJUnit.assertTrue(mb.hasKeyword(Keyword.DOUBLE_STRIKE));
        AssertJUnit.assertTrue(mb.hasKeyword(Keyword.PROWESS));
        attack(me, null, mb);
        AssertJUnit.assertEquals("a counter for each damage step", 2, p1p1(mb));
        AssertJUnit.assertEquals("1 first-strike damage, then 2", 17, opp.getLife());

        // Blocked: no damage to a player, no counter
        newGame();
        final Card mb2 = creature("Markov Blademaster", me);
        final Card blocker = creature("Ornithopter", opp);
        attack(me, java.util.Map.of(blocker, mb2), mb2);
        AssertJUnit.assertEquals(0, p1p1(mb2));
        AssertJUnit.assertEquals(20, opp.getLife());

        // Prowess
        newGame();
        mountains(3);
        final Card mb3 = creature("Markov Blademaster", me);
        cast(hand("Lava Dart", me), opp);
        AssertJUnit.assertEquals("a noncreature spell: +1/+1", 202, pt(current(mb3)));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("a creature spell isn't", 202, pt(current(mb3)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(mb3)));
    }

    @Test
    public void maximizeVelocity() {
        newGame();
        mountains(2);
        final Card elf = enter("Arbor Elf", me);
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.HASTE));
        final Card mv = hand("Maximize Velocity", me);
        cast(mv, elf);
        AssertJUnit.assertEquals("R", 1, tappedLands(me));
        AssertJUnit.assertEquals("+2/+0", 301, pt(current(elf)));
        AssertJUnit.assertTrue("haste", current(elf).hasKeyword(Keyword.HASTE));

        // Jump-start
        hand("Woolly Thoctar", me);
        cast(me, withOptionalCosts(current(mv)), targeting(elf));
        AssertJUnit.assertEquals("+2/+0 more", 501, pt(current(elf)));
        AssertJUnit.assertTrue("exiled", in(mv, ZoneType.Exile));
        AssertJUnit.assertEquals("discarded a card", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("R again", 2, tappedLands(me));

        // This turn only
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals(101, pt(current(elf)));
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.HASTE));

        // Any creature
        newGame();
        mountains(1);
        final Card theirs = creature("Arbor Elf", opp);
        cast(hand("Maximize Velocity", me), theirs);
        AssertJUnit.assertEquals(301, pt(current(theirs)));
    }

    @Test
    public void minotaurSkullcleaver() {
        newGame();
        final Card s = castPaying("Minotaur Skullcleaver", 3);
        AssertJUnit.assertEquals("+2/+0 when it enters", 403, pt(s));
        AssertJUnit.assertTrue(s.hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 203, pt(current(s)));

        // Becomes blocked (on a later turn, so the enters bonus is gone)
        newGame();
        final Card s2 = creature("Minotaur Skullcleaver", me);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals(203, pt(current(s2)));
        final Card blocker = creature("Ornithopter", opp);
        attack(me, java.util.Map.of(blocker, s2), s2);
        AssertJUnit.assertTrue("the blocker died", in(blocker, ZoneType.Graveyard));
        AssertJUnit.assertEquals("blocked: +2/+0", 403, pt(current(s2)));

        // Unblocked: no bonus
        newGame();
        final Card s3 = creature("Minotaur Skullcleaver", me);
        playUntil(opp, PhaseType.MAIN1);
        attack(me, null, s3);
        AssertJUnit.assertEquals(203, pt(current(s3)));
        AssertJUnit.assertEquals("2 damage", 18, opp.getLife());
    }

    @Test
    public void mirrorMarch() {
        boolean some = false;
        boolean none = false;
        boolean several = false;
        for (int i = 0; i < 80 && !(some && none && several); i++) {
            newGame();
            enter("Mirror March", me);
            final Card elf = enter("Arbor Elf", me);
            final List<Card> copies = tokens(me);
            for (final Card t : copies) {
                AssertJUnit.assertEquals("a copy of the creature", "Arbor Elf", t.getName());
                AssertJUnit.assertTrue("with haste", current(t).hasKeyword(Keyword.HASTE));
                AssertJUnit.assertFalse("the real one has none", current(elf).hasKeyword(Keyword.HASTE));
            }
            if (copies.isEmpty()) {
                none = true;
            } else {
                some = true;
                several |= copies.size() >= 2;
                playUntil(me, PhaseType.END_OF_TURN);
                AssertJUnit.assertEquals("exiled at the end step", 0, tokens(me).size());
                AssertJUnit.assertTrue("the real creature stays", in(elf, ZoneType.Battlefield));
            }
        }
        AssertJUnit.assertTrue("a coin flip lost at once", none);
        AssertJUnit.assertTrue("a flip won", some);
        AssertJUnit.assertTrue("two or more flips won: two or more copies", several);

        // Their creatures and tokens don't count
        newGame();
        enter("Mirror March", me);
        for (int i = 0; i < 10; i++) {
            enter("Woolly Thoctar", opp);
        }
        AssertJUnit.assertEquals(0, tokens(me).size() + tokens(opp).size());
        newGame();
        enter("Mirror March", me);
        for (int i = 0; i < 10; i++) {
            addToken("w_0_1_goat", me);
        }
        AssertJUnit.assertEquals("a token entering isn't a nontoken creature", 10, tokens(me).size());
    }

    @Test
    public void mizziumMortars() {
        newGame();
        mountains(2);
        final Card t = creature("Woolly Thoctar", opp);
        final Card mine = creature("Arbor Elf", me);
        final Card mm = hand("Mizzium Mortars", me);
        AssertJUnit.assertFalse("only creatures you don't control", canTarget(mm, me, mine));
        cast(mm, t);
        AssertJUnit.assertEquals("1R", 2, tappedLands(me));
        AssertJUnit.assertTrue("4 damage", in(t, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(mine, ZoneType.Battlefield));

        // Overload 3RRR
        newGame();
        mountains(6);
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        addCounters(big, CounterEnumType.P1P1, 1);
        final Card mine2 = creature("Woolly Thoctar", me);
        cast(me, alternative(hand("Mizzium Mortars", me), sa -> sa.isAlternativeCost(AlternativeCost.Overload)), null);
        AssertJUnit.assertEquals("3RRR", 6, tappedLands(me));
        AssertJUnit.assertTrue(in(a, ZoneType.Graveyard) && in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("4 damage to each creature I don't control", 4, current(big).getDamage());
        AssertJUnit.assertEquals("mine is untouched", 0, current(mine2).getDamage());
    }

    @Test
    public void mudbuttonTorchrunner() {
        newGame();
        final Card m = creature("Mudbutton Torchrunner", me);
        AssertJUnit.assertEquals(101, pt(m));
        AssertJUnit.assertFalse("can't block", canBlock(m));
        choices(me).targets = List.of(opp);
        kill(m);
        AssertJUnit.assertEquals("3 damage to any target", 17, opp.getLife());

        newGame();
        final Card m2 = creature("Mudbutton Torchrunner", me);
        final Card t = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(t);
        kill(m2);
        AssertJUnit.assertEquals(3, current(t).getDamage());
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void mutiny() {
        newGame();
        mountains(2);
        final Card chosen = creature("Woolly Thoctar", opp);
        creature("Arbor Elf", opp);
        creature("Arbor Elf", opp);
        creature("Woolly Thoctar", me);
        final Card mu = hand("Mutiny", me);
        AssertJUnit.assertTrue("flash", current(mu).hasFlashSupertype());
        cast(mu, chosen);
        AssertJUnit.assertEquals("each other creature of theirs deals damage equal to its power: 1 + 1", 2, current(chosen).getDamage());

        // Power counts
        newGame();
        mountains(1);
        final Card c2 = creature("Woolly Thoctar", opp);
        creature("Goblin Heelcutter", opp);
        creature("Arbor Elf", opp);
        cast(hand("Mutiny", me), c2);
        AssertJUnit.assertTrue("3 + 1 = 4 damage", in(c2, ZoneType.Graveyard));

        // My own creatures deal it to my creature
        newGame();
        mountains(1);
        final Card mine = creature("Woolly Thoctar", me);
        creature("Goblin Heelcutter", me);
        creature("Woolly Thoctar", opp);
        cast(hand("Mutiny", me), mine);
        AssertJUnit.assertTrue("3 + their 6 doesn't count: only my Heelcutter, 3", in(mine, ZoneType.Battlefield));
        AssertJUnit.assertEquals(3, current(mine).getDamage());

        // Alone: nothing
        newGame();
        mountains(1);
        final Card alone = creature("Arbor Elf", opp);
        creature("Woolly Thoctar", me);
        cast(hand("Mutiny", me), alone);
        AssertJUnit.assertEquals(0, current(alone).getDamage());
    }

    @Test
    public void nyxbornRollicker() {
        newGame();
        final Card r = castPaying("Nyxborn Rollicker", 2);
        AssertJUnit.assertEquals(201, pt(r));
        AssertJUnit.assertTrue(r.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(r.isEnchantment() && r.isCreature());

        // Bestow 1R
        newGame();
        mountains(2);
        final Card host = creature("Arbor Elf", me);
        final Card rl = hand("Nyxborn Rollicker", me);
        cast(me, alternative(rl, SpellAbility::isBestow), targeting(host));
        AssertJUnit.assertEquals("bestow 1R", 2, tappedLands(me));
        AssertJUnit.assertEquals("+2/+1", 302, pt(current(host)));
        AssertJUnit.assertTrue("and haste", current(host).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("attached to it", current(host), current(rl).getEntityAttachedTo());
        AssertJUnit.assertFalse("an Aura, not a creature", current(rl).isCreature());

        // It becomes a creature again when the host dies
        kill(host);
        AssertJUnit.assertTrue(in(rl, ZoneType.Battlefield));
        AssertJUnit.assertTrue("a creature again", current(rl).isCreature());
        AssertJUnit.assertEquals(201, pt(current(rl)));
    }

    @Test
    public void ordealOfPurphoros() {
        newGame();
        mountains(2);
        final Card elf = creature("Arbor Elf", me);
        final Card ord = hand("Ordeal of Purphoros", me);
        cast(ord, elf);
        AssertJUnit.assertEquals("1R", 2, tappedLands(me));
        attack(me, null, elf);
        AssertJUnit.assertEquals("a +1/+1 counter", 1, p1p1(elf));
        AssertJUnit.assertTrue("not three yet", in(ord, ZoneType.Battlefield));
        AssertJUnit.assertEquals("2 damage", 18, opp.getLife());

        // Three counters: sacrificed, 4 damage to any target
        newGame();
        mountains(2);
        final Card elf2 = creature("Arbor Elf", me);
        addCounters(elf2, CounterEnumType.P1P1, 2);
        final Card ord2 = hand("Ordeal of Purphoros", me);
        cast(ord2, elf2);
        choices(me).targets = List.of(opp);
        attack(me, null, elf2);
        AssertJUnit.assertEquals("three counters", 3, p1p1(elf2));
        AssertJUnit.assertTrue("sacrificed", in(ord2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("4 from the Elf, 4 from the Ordeal", 12, opp.getLife());

        // The counter goes on the creature even if it has two already: only at three
        newGame();
        mountains(2);
        final Card elf3 = creature("Arbor Elf", me);
        addCounters(elf3, CounterEnumType.P1P1, 1);
        final Card ord3 = hand("Ordeal of Purphoros", me);
        cast(ord3, elf3);
        choices(me).targets = List.of(opp);
        attack(me, null, elf3);
        AssertJUnit.assertEquals(2, p1p1(elf3));
        AssertJUnit.assertTrue("two counters: stays", in(ord3, ZoneType.Battlefield));
        AssertJUnit.assertEquals("3 damage from the Elf only", 17, opp.getLife());

        // Another creature's attack does nothing
        newGame();
        mountains(2);
        final Card elf4 = creature("Arbor Elf", me);
        final Card other = creature("Arbor Elf", me);
        cast(hand("Ordeal of Purphoros", me), elf4);
        attack(me, null, other);
        AssertJUnit.assertEquals(0, p1p1(other));
        AssertJUnit.assertEquals(0, p1p1(elf4));
    }

    @Test
    public void outpostSiege() {
        // Khans: at my upkeep, exile the top card; I may play it this turn
        newGame();
        choices(me).modes.add("Khans");
        castPaying("Outpost Siege", 4);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("one card exiled", 1, count(me, ZoneType.Exile));
        final Card exiled = me.getCardsIn(ZoneType.Exile).get(0);
        AssertJUnit.assertTrue("I may play it", maybePlayable(exiled));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("not at their upkeep", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertFalse("this turn only", maybePlayable(exiled));

        // Khans: nothing when a creature leaves play
        newGame();
        choices(me).modes.add("Khans");
        castPaying("Outpost Siege", 4);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(opp, theirs);
        kill(elf);
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(0, current(theirs).getDamage());

        // Dragons: whenever a creature I control leaves play, 1 damage to target player and up to one creature they control
        newGame();
        choices(me).modes.add("Dragons");
        castPaying("Outpost Siege", 4);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("no exile in Dragons mode", 0, count(me, ZoneType.Exile));
        final Card mine = creature("Arbor Elf", me);
        final Card victim = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(opp, victim);
        kill(mine);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals("and 1 damage to the creature", 1, current(victim).getDamage());

        // Up to one: no creature is fine
        newGame();
        choices(me).modes.add("Dragons");
        castPaying("Outpost Siege", 4);
        final Card mine2 = creature("Arbor Elf", me);
        final Card victim2 = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(opp);
        kill(mine2);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals(0, current(victim2).getDamage());

        // Their creatures leaving play don't count
        newGame();
        choices(me).modes.add("Dragons");
        castPaying("Outpost Siege", 4);
        final Card theirs3 = creature("Arbor Elf", opp);
        choices(me).targets = List.of(opp);
        kill(theirs3);
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void pardicDragon() {
        newGame();
        final Card d = castPaying("Pardic Dragon", 6);
        AssertJUnit.assertEquals(404, pt(d));
        AssertJUnit.assertTrue(d.hasKeyword(Keyword.FLYING));
        mountains(2);
        activate(d, "+1/+0");
        AssertJUnit.assertEquals("R: +1/+0", 504, pt(current(d)));
        activate(d, "+1/+0");
        AssertJUnit.assertEquals(604, pt(current(d)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn", 404, pt(current(d)));

        // Suspend 1-RR; the opponent may add a time counter whenever they cast a spell
        newGame();
        mountains(2);
        final Card s = hand("Pardic Dragon", me);
        cast(me, alternative(s, sa -> sa.getDescription().startsWith("Suspend")), null);
        AssertJUnit.assertTrue("suspended", in(s, ZoneType.Exile));
        AssertJUnit.assertEquals("RR", 2, tappedLands(me));
        AssertJUnit.assertEquals(1, current(s).getCounters(CounterEnumType.TIME));
        lands("Mountain", 3, opp);
        choices(opp).confirm = true;
        cast(hand("Lava Dart", opp), me);
        AssertJUnit.assertEquals("they put a time counter", 2, current(s).getCounters(CounterEnumType.TIME));
        choices(opp).confirm = false;
        cast(hand("Lava Dart", opp), me);
        AssertJUnit.assertEquals("they may decline", 2, current(s).getCounters(CounterEnumType.TIME));
        lands("Mountain", 1, me);
        cast(hand("Lava Dart", me), opp);
        AssertJUnit.assertEquals("my own spell doesn't", 2, current(s).getCounters(CounterEnumType.TIME));
        choices(me).confirm = true;
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(1, current(s).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast when the last counter is removed", in(s, ZoneType.Battlefield));
        AssertJUnit.assertTrue("with haste", current(s).hasKeyword(Keyword.HASTE));

        // Not suspended: nothing happens
        newGame();
        final Card h = hand("Pardic Dragon", me);
        lands("Mountain", 1, opp);
        choices(opp).confirm = true;
        cast(hand("Lava Dart", opp), me);
        AssertJUnit.assertEquals(0, current(h).getCounters(CounterEnumType.TIME));
    }

    @Test
    public void plasmaBolt() {
        newGame();
        mountains(1);
        cast(hand("Plasma Bolt", me), opp);
        AssertJUnit.assertEquals("2 damage", 18, opp.getLife());

        // Void: a nonland permanent left play this turn
        newGame();
        mountains(1);
        final Card elf = creature("Arbor Elf", opp);
        kill(elf);
        cast(hand("Plasma Bolt", me), opp);
        AssertJUnit.assertEquals("void: 3 damage", 17, opp.getLife());

        // Mine too
        newGame();
        mountains(1);
        kill(creature("Arbor Elf", me));
        cast(hand("Plasma Bolt", me), opp);
        AssertJUnit.assertEquals(17, opp.getLife());

        // A land doesn't count
        newGame();
        mountains(1);
        final Card land = lands("Forest", 1, opp).get(0);
        game.getAction().moveToGraveyard(land, null);
        resolve();
        AssertJUnit.assertTrue(in(land, ZoneType.Graveyard));
        cast(hand("Plasma Bolt", me), opp);
        AssertJUnit.assertEquals("a land left play: 2 damage", 18, opp.getLife());

        // Any target
        newGame();
        mountains(1);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Plasma Bolt", me), t);
        AssertJUnit.assertEquals(2, current(t).getDamage());

        // This turn only
        newGame();
        mountains(1);
        kill(creature("Arbor Elf", opp));
        playUntil(opp, PhaseType.MAIN1);
        playUntil(me, PhaseType.MAIN1);
        cast(hand("Plasma Bolt", me), opp);
        AssertJUnit.assertEquals("a later turn: 2 damage", 18, opp.getLife());
    }

    @Test
    public void playWithFire() {
        newGame();
        mountains(1);
        library(me, "Ornithopter", "Mountain");
        choices(me).prefer = c -> named(c, "Ornithopter");
        final Card pwf = hand("Play with Fire", me);
        AssertJUnit.assertTrue("flash", current(pwf).hasFlashSupertype());
        cast(pwf, opp);
        AssertJUnit.assertEquals("2 damage", 18, opp.getLife());
        AssertJUnit.assertEquals("exiled one of the top two", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue("the one I chose", named(me.getCardsIn(ZoneType.Exile).get(0), "Ornithopter"));
        AssertJUnit.assertTrue("the other stays on top", named(top(me), "Mountain"));
        AssertJUnit.assertEquals(11, count(me, ZoneType.Library));

        // A creature isn't a player: no scan
        newGame();
        mountains(1);
        library(me, "Ornithopter", "Mountain");
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Play with Fire", me), t);
        AssertJUnit.assertEquals(2, current(t).getDamage());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(12, count(me, ZoneType.Library));

        // My own life counts as a player
        newGame();
        mountains(1);
        library(me, "Ornithopter", "Mountain");
        choices(me).prefer = c -> named(c, "Mountain");
        cast(hand("Play with Fire", me), me);
        AssertJUnit.assertEquals(18, me.getLife());
        AssertJUnit.assertTrue("the Mountain was exiled", named(me.getCardsIn(ZoneType.Exile).get(0), "Mountain"));
        AssertJUnit.assertTrue("the Ornithopter is on top", named(top(me), "Ornithopter"));
    }

    @Test
    public void predatorDragon() {
        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Ornithopter", me);
        final Card c = creature("Arbor Elf", opp);
        choices(me).prefer = x -> x == a || x == b;
        choices(me).confirm = true;
        final Card d = castPaying("Predator Dragon", 4);
        AssertJUnit.assertTrue("devoured two", in(a, ZoneType.Graveyard) && in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("two counters for each", 4, p1p1(d));
        AssertJUnit.assertEquals(707, pt(current(d)));
        AssertJUnit.assertTrue(d.hasKeyword(Keyword.FLYING) && d.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(in(c, ZoneType.Battlefield));

        // Any number, including none
        newGame();
        creature("Arbor Elf", me);
        choices(me).prefer = x -> false;
        choices(me).confirm = false;
        final Card d2 = castPaying("Predator Dragon", 4);
        AssertJUnit.assertEquals(0, p1p1(d2));
        AssertJUnit.assertEquals(303, pt(current(d2)));

        // One
        newGame();
        final Card one = creature("Arbor Elf", me);
        creature("Ornithopter", me);
        choices(me).prefer = x -> x == one;
        choices(me).confirm = true;
        final Card d3 = castPaying("Predator Dragon", 4);
        AssertJUnit.assertTrue(in(one, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, p1p1(d3));
        AssertJUnit.assertEquals(505, pt(current(d3)));
    }

    @Test
    public void propheticFlamespeaker() {
        newGame();
        final Card f = creature("Prophetic Flamespeaker", me);
        AssertJUnit.assertEquals(103, pt(f));
        AssertJUnit.assertTrue(f.hasKeyword(Keyword.DOUBLE_STRIKE) && f.hasKeyword(Keyword.TRAMPLE));
        attack(me, null, f);
        AssertJUnit.assertEquals("1 first-strike damage, 1 regular", 18, opp.getLife());
        AssertJUnit.assertEquals("a card for each time it dealt damage to a player", 2, count(me, ZoneType.Exile));
        for (final Card c : me.getCardsIn(ZoneType.Exile)) {
            AssertJUnit.assertTrue("I may play it", maybePlayable(c));
        }
        final Card first = me.getCardsIn(ZoneType.Exile).get(0);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn only", maybePlayable(first));

        // Blocked: no damage to a player
        newGame();
        final Card f2 = creature("Prophetic Flamespeaker", me);
        final Card blocker = creature("Ornithopter", opp);
        attack(me, java.util.Map.of(blocker, f2), f2);
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));

        // Damage to a creature isn't damage to a player; neither is the opponent's creature dealing it
        newGame();
        final Card f3 = creature("Prophetic Flamespeaker", opp);
        AssertJUnit.assertNotNull(f3);
        attack(me, null, creature("Arbor Elf", me));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));
    }

    @Test
    public void pyreticCharge() {
        newGame();
        mountains(5);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        hand("Ornithopter", me);
        hand("Ornithopter", me);
        hand("Ornithopter", me);
        cast(hand("Pyretic Charge", me));
        AssertJUnit.assertEquals("4R", 5, tappedLands(me));
        AssertJUnit.assertEquals("drew four", 4, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("discarded three, and the Charge", 4, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("+1/+0 for each of the three", 401, pt(current(elf)));
        AssertJUnit.assertEquals("their creature isn't pumped", 604, pt(current(theirs)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn", 101, pt(current(elf)));

        // No hand: +0
        newGame();
        mountains(5);
        final Card elf2 = creature("Arbor Elf", me);
        cast(hand("Pyretic Charge", me));
        AssertJUnit.assertEquals(4, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(101, pt(current(elf2)));

        // Plot 3R, then cast it for free on a later turn
        newGame();
        mountains(4);
        final Card elf3 = creature("Arbor Elf", me);
        final Card plotted = hand("Pyretic Charge", me);
        cast(me, alternative(plotted, SpellAbility::isPlotting), null);
        AssertJUnit.assertTrue("plotted", in(plotted, ZoneType.Exile) && current(plotted).isPlotted());
        AssertJUnit.assertEquals("plot 3R", 4, tappedLands(me));
        playUntil(me, PhaseType.MAIN1);
        hand("Ornithopter", me);
        final int inHand = count(me, ZoneType.Hand);
        AssertJUnit.assertEquals("the card I drew and the Ornithopter", 2, inHand);
        cast(me, alternative(me, plotted, SpellAbility::isSpell), null);
        AssertJUnit.assertTrue(in(plotted, ZoneType.Graveyard));
        AssertJUnit.assertEquals("+1/+0 for each card discarded", 101 + 100 * inHand, pt(current(elf3)));
        AssertJUnit.assertEquals(4, count(me, ZoneType.Hand));
    }

    @Test
    public void radiantFlames() {
        // One color of mana: 1 damage to each creature
        newGame();
        mountains(3);
        final Card mine = creature("Arbor Elf", me);
        final Card orn = creature("Ornithopter", opp);
        final Card thoc = creature("Woolly Thoctar", opp);
        cast(hand("Radiant Flames", me));
        AssertJUnit.assertEquals(3, tappedLands(me));
        AssertJUnit.assertTrue("mine too: 1 damage kills the Elf", in(mine, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, current(orn).getDamage());
        AssertJUnit.assertEquals(1, current(thoc).getDamage());
        AssertJUnit.assertEquals("creatures only", 20, opp.getLife());

        // Two colors
        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 1, me);
        final Card orn2 = creature("Ornithopter", opp);
        final Card thoc2 = creature("Woolly Thoctar", opp);
        cast(hand("Radiant Flames", me));
        AssertJUnit.assertEquals(3, tappedLands(me));
        AssertJUnit.assertTrue("2 damage", in(orn2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, current(thoc2).getDamage());

        // Three colors
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card thoc3 = creature("Woolly Thoctar", opp);
        cast(hand("Radiant Flames", me));
        AssertJUnit.assertEquals(3, tappedLands(me));
        AssertJUnit.assertEquals("X = 3", 3, current(thoc3).getDamage());
    }

    @Test
    public void ragingRedcap() {
        newGame();
        final Card r = creature("Raging Redcap", me);
        AssertJUnit.assertEquals(102, pt(r));
        AssertJUnit.assertTrue(r.hasKeyword(Keyword.DOUBLE_STRIKE));
        AssertJUnit.assertFalse("alone: no haste", current(r).hasKeyword(Keyword.HASTE));
        final Card other = creature("Arbor Elf", me);
        AssertJUnit.assertTrue("with another creature: haste", current(r).hasKeyword(Keyword.HASTE));
        kill(other);
        AssertJUnit.assertFalse("alone again", current(r).hasKeyword(Keyword.HASTE));

        // Their creature doesn't count
        newGame();
        final Card r2 = creature("Raging Redcap", me);
        creature("Arbor Elf", opp);
        AssertJUnit.assertFalse(current(r2).hasKeyword(Keyword.HASTE));

        // Cast with another creature in play
        newGame();
        creature("Arbor Elf", me);
        final Card r3 = castPaying("Raging Redcap", 2);
        AssertJUnit.assertTrue(current(r3).hasKeyword(Keyword.HASTE));
    }

    @Test
    public void rainOfRiches() {
        // Two Treasures
        newGame();
        mountains(5);
        cast(hand("Rain of Riches", me));
        AssertJUnit.assertEquals("3RR", 5, tappedLands(me));
        AssertJUnit.assertEquals("two Treasures", 2, treasures(me));

        // The first spell paid with Treasure mana: discover X = its mana value (2: skips the Thoctar, mana value 3)
        library(me, "Ornithopter", "Woolly Thoctar");
        final Card thoctar = top(me);
        choices(me).confirm = false;
        cast(hand("Flame Rift", me));
        AssertJUnit.assertEquals("paid with the Treasures", 0, treasures(me));
        AssertJUnit.assertEquals("discover 2: the Ornithopter into my hand", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("not the Thoctar", 0, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertTrue("it goes to the bottom", in(thoctar, ZoneType.Library));

        // Only the first time each turn
        addToken("c_a_treasure_sac", me);
        addToken("c_a_treasure_sac", me);
        library(me, "Ornithopter");
        cast(hand("Flame Rift", me));
        AssertJUnit.assertEquals("no second discover", 0, treasures(me));
        AssertJUnit.assertTrue("the Ornithopter is still on top", named(top(me), "Ornithopter"));

        // Mana value 3 finds the Thoctar
        newGame();
        enter("Rain of Riches", me);
        AssertJUnit.assertEquals(2, treasures(me));
        addToken("c_a_treasure_sac", me);
        library(me, "Ornithopter", "Woolly Thoctar");
        choices(me).confirm = false;
        cast(hand("Hordeling Outburst", me));
        AssertJUnit.assertEquals("discover 3: the Thoctar", 1, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));

        // Mana from lands doesn't
        newGame();
        addCardToZone("Rain of Riches", me, ZoneType.Battlefield);
        mountains(2);
        library(me, "Ornithopter");
        cast(hand("Flame Rift", me));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertTrue(named(top(me), "Ornithopter"));
    }

    @Test
    public void raze() {
        newGame();
        mountains(2);
        final Card forest = lands("Forest", 1, opp).get(0);
        final Card raze = hand("Raze", me);
        AssertJUnit.assertTrue("flash", current(raze).hasFlashSupertype());
        cast(raze, forest);
        AssertJUnit.assertTrue("destroyed the land", in(forest, ZoneType.Graveyard));
        AssertJUnit.assertEquals("sacrificed a land: one of my two left", 1, landsInPlay(me));

        // Lands only
        newGame();
        final Card r = hand("Raze", me);
        AssertJUnit.assertFalse("a creature isn't a target", canTarget(r, me, creature("Arbor Elf", opp)));

        // No land to sacrifice, no spell
        newGame();
        lands("Forest", 1, opp);
        AssertJUnit.assertFalse(canCast(hand("Raze", me), me));
    }

    @Test
    public void realityScramble() {
        newGame();
        mountains(4);
        final Card orn = creature("Ornithopter", me);
        library(me, "Arbor Elf", "Mountain", "Mountain");
        final Card rs = hand("Reality Scramble", me);
        AssertJUnit.assertFalse("only permanents I own", canTarget(rs, me, creature("Arbor Elf", opp)));
        cast(rs, orn);
        AssertJUnit.assertEquals("2RR", 4, tappedLands(me));
        AssertJUnit.assertTrue("the Ornithopter is in the library", in(orn, ZoneType.Library));
        AssertJUnit.assertEquals("the first card that shares a type (a creature) is in play", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals("the lands were skipped", 0, countNamed(me, ZoneType.Hand, "Mountain"));
        final List<Card> lib = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        final List<String> bottom = lib.subList(lib.size() - 3, lib.size()).stream().map(Card::getName).sorted().toList();
        AssertJUnit.assertEquals("the target and the revealed cards are on the bottom", List.of("Mountain", "Mountain", "Ornithopter"), bottom);

        // A land shares a type with a land
        newGame();
        final List<Card> five = mountains(5);
        library(me, "Mountain", "Ornithopter");
        cast(hand("Reality Scramble", me), five.get(0));
        AssertJUnit.assertEquals("a land card put into play", 5, landsInPlay(me));
        AssertJUnit.assertEquals("the Ornithopter was skipped", 0, countNamed(me, ZoneType.Battlefield, "Ornithopter"));
        AssertJUnit.assertTrue(in(five.get(0), ZoneType.Library));

        // Retrace: discard a land card
        newGame();
        mountains(4);
        final Card orn2 = creature("Ornithopter", me);
        final Card rs2 = grave("Reality Scramble", me);
        final Card land = hand("Mountain", me);
        cast(me, withOptionalCosts(current(rs2)), targeting(orn2));
        AssertJUnit.assertTrue("discarded the land", in(land, ZoneType.Graveyard));
        AssertJUnit.assertTrue("and back in the graveyard", in(rs2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("it worked", in(orn2, ZoneType.Library));
    }

    @Test
    public void recklessAbandon() {
        newGame();
        mountains(1);
        final Card elf = creature("Arbor Elf", me);
        cast(hand("Reckless Abandon", me), opp);
        AssertJUnit.assertEquals("R", 1, tappedLands(me));
        AssertJUnit.assertTrue("sacrificed a creature", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("4 damage", 16, opp.getLife());

        newGame();
        mountains(1);
        creature("Arbor Elf", me);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Reckless Abandon", me), t);
        AssertJUnit.assertTrue("any target: 4 damage kills it", in(t, ZoneType.Graveyard));

        // A creature is needed (theirs doesn't do)
        newGame();
        mountains(1);
        creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse(canCast(hand("Reckless Abandon", me), me));
    }

    @Test
    public void recklessBushwhacker() {
        // Surge 1R after another spell
        newGame();
        mountains(3);
        final Card elf = enter("Arbor Elf", me);
        final Card theirs = enter("Arbor Elf", opp);
        cast(hand("Lava Dart", me), opp);
        final Card rb = hand("Reckless Bushwhacker", me);
        cast(me, alternative(me, rb, SpellAbility::isSurged), null);
        AssertJUnit.assertEquals("R + 1R", 3, tappedLands(me));
        AssertJUnit.assertEquals(201, pt(current(rb)));
        AssertJUnit.assertTrue("haste", current(rb).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("other creatures get +1/+0", 201, pt(current(elf)));
        AssertJUnit.assertTrue("and haste", current(elf).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        AssertJUnit.assertFalse(current(theirs).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn only", 101, pt(current(elf)));

        // No other spell this turn: no surge
        newGame();
        mountains(3);
        final Card rb2 = hand("Reckless Bushwhacker", me);
        AssertJUnit.assertTrue("no surge before another spell",
                current(rb2).getAllPossibleAbilities(me, true).stream().noneMatch(SpellAbility::isSurged));
        final Card elf2 = enter("Arbor Elf", me);
        cast(rb2);
        AssertJUnit.assertEquals("2R", 3, tappedLands(me));
        AssertJUnit.assertEquals("cast normally: no bonus", 101, pt(current(elf2)));
        AssertJUnit.assertFalse(current(elf2).hasKeyword(Keyword.HASTE));

        // Surge shows up once a spell has been cast
        newGame();
        mountains(3);
        final Card rb3 = hand("Reckless Bushwhacker", me);
        cast(hand("Lava Dart", me), opp);
        AssertJUnit.assertTrue(current(rb3).getAllPossibleAbilities(me, true).stream().anyMatch(SpellAbility::isSurged));
    }

    @Test
    public void recklessImpulse() {
        newGame();
        mountains(2);
        final Card a = top(me);
        final Card b = me.getCardsIn(ZoneType.Library).get(1);
        cast(hand("Reckless Impulse", me));
        AssertJUnit.assertEquals("1R", 2, tappedLands(me));
        AssertJUnit.assertTrue("exiled the top two", in(a, ZoneType.Exile) && in(b, ZoneType.Exile));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue("I may play them", maybePlayable(a) && maybePlayable(b));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("still, on their turn", maybePlayable(a) && maybePlayable(b));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("until the end of my next turn", maybePlayable(a) && maybePlayable(b));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not after it", maybePlayable(a) || maybePlayable(b));
        AssertJUnit.assertTrue("they stay in exile", in(a, ZoneType.Exile) && in(b, ZoneType.Exile));
    }

    @Test
    public void renegadeTactics() {
        newGame();
        mountains(1);
        final Card t = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue(canBlock(t));
        choices(me).modes.add("can't block");
        cast(hand("Renegade Tactics", me), t);
        AssertJUnit.assertEquals("R", 1, tappedLands(me));
        AssertJUnit.assertFalse("can't block this turn", canBlock(current(t)));
        AssertJUnit.assertEquals(604, pt(current(t)));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("this turn only", canBlock(current(t)));

        newGame();
        mountains(1);
        final Card elf = creature("Arbor Elf", me);
        choices(me).modes.add("+1/+0");
        cast(hand("Renegade Tactics", me), elf);
        AssertJUnit.assertEquals("+1/+0", 201, pt(current(elf)));
        AssertJUnit.assertTrue(canBlock(current(elf)));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals(101, pt(current(elf)));
    }
}
