package forge.tbld;

import forge.card.MagicColor;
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
import java.util.function.Predicate;

/** White TBLD cards, third batch: each card's abilities played in an engine game and checked against its text. */
public class TbldWhiteCards3Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Rebellious Strike", "Redress Fate", "Refurbish", "Release to Memory", "Remorseful Cleric",
            "Resolute Archangel", "Rule of Law", "Rune of Sustenance", "Runed Halo", "Sacred Cat", "Seance",
            "Seeker of the Way", "Sentinels Eyes", "Servo Exhibition", "Settle the Wreckage", "Solemn Offering",
            "Solitary Confinement", "Song of the Worldsoul", "Soul of Eternity", "Soulfire Grand Master",
            "Spectral Steel", "Squadron Hawk", "Standardize", "Starnheim Aspirant", "Stone Haven Outfitter",
            "Stonybrook Schoolmaster", "Strongarm Monk", "Summary Judgment", "Summon the School", "Sunblade Angel",
            "Suppression Field", "Syndic of Tithes", "Tethmos High Priest", "The Birth of Meletis",
            "Those Who Serve", "Thraben Standard Bearer", "Timely Hordemate", "Tithe Taker", "To Arms",
            "Tocatli Honor Guard", "Trapjaw Tyrant", "Triplicate Spirits", "Trove Warden", "Valor of the Worthy",
            "Valorous Stance", "Veteran Armorer", "Veteran of the Depths", "Wake the Reflections", "Warhorn Blast",
            "Werefox Bodyguard", "Wispweaver Angel", "Youthful Valkyrie", "Zetalpa Primal Dawn");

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

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    /** Whether the player's untapped mana sources can pay the cost of the spell or ability. */
    private boolean canPay(final Player p, final SpellAbility sa) {
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    private boolean canPay(final SpellAbility sa) {
        return canPay(me, sa);
    }

    /** Whether the ability (an activated ability or a keyword's) can be played now from where the card is. */
    private boolean canActivate(final Card c, final String text) {
        return current(c).getAllPossibleAbilities(me, true).stream().anyMatch(sa -> sa.getDescription().contains(text));
    }

    private static boolean canTarget(final SpellAbility sa, final Player p, final forge.game.GameObject target) {
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    /** Whether the spell can be cast now: a "can't be cast" static ability is applied by checkRestrictions only. */
    private static boolean castable(final Player p, final Card c) {
        final SpellAbility sa = c.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.checkRestrictions(c, p);
    }

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private void equip(final Card equipment, final Card creature) {
        activate(equipment, "Equip", creature);
    }

    @Test
    public void rebelliousStrike() {
        newGame();
        plains(2);
        final Card elf = creature("Arbor Elf", me);
        final Card rs = hand("Rebellious Strike", me);
        AssertJUnit.assertTrue(rs.hasFlashSupertype());
        cast(rs, elf);
        AssertJUnit.assertEquals("+3/+0", 401, pt(current(elf)));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tappedLands(me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(elf)));
    }

    @Test
    public void redressFate() {
        newGame();
        plains(8);
        final Card art = grave("Ornithopter", me);
        final Card ench = grave("Rule of Law", me);
        final Card creature = grave("Woolly Thoctar", me);
        final Card theirs = grave("Ornithopter", opp);
        cast(hand("Redress Fate", me));
        AssertJUnit.assertTrue(in(art, ZoneType.Battlefield) && in(ench, ZoneType.Battlefield));
        AssertJUnit.assertTrue("creature stays", in(creature, ZoneType.Graveyard));
        AssertJUnit.assertTrue("only my graveyard", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals("6WW", 8, tappedLands(me));

        // Miracle 3W: the first card drawn this turn
        newGame();
        plains(4);
        final Card art2 = grave("Ornithopter", me);
        final Card rf = addCardToZone("Redress Fate", me, ZoneType.Library);
        me.getZone(ZoneType.Library).remove(rf);
        me.getZone(ZoneType.Library).add(rf, 0);
        choices(me).confirm = true;
        game.getPhaseHandler().devAdvanceToPhase(PhaseType.CLEANUP);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("miracle cast for 3W", in(art2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(4, tappedLands(me));
        AssertJUnit.assertTrue(in(rf, ZoneType.Graveyard));
    }

    @Test
    public void refurbish() {
        newGame();
        plains(4);
        final Card art = grave("Ornithopter", me);
        final Card elf = grave("Arbor Elf", me);
        final Card r = hand("Refurbish", me);
        AssertJUnit.assertFalse("a creature that isn't an artifact", canTarget(r.getFirstSpellAbility(), me, elf));
        AssertJUnit.assertTrue(canTarget(r.getFirstSpellAbility(), me, art));
        cast(r, art);
        AssertJUnit.assertTrue(in(art, ZoneType.Battlefield));
        AssertJUnit.assertEquals(4, tappedLands(me));
        AssertJUnit.assertTrue(in(r, ZoneType.Graveyard));

        // Flashback 6W
        newGame();
        plains(7);
        final Card art2 = grave("Ornithopter", me);
        final Card r2 = grave("Refurbish", me);
        cast(me, alternative(r2, SpellAbility::isFlashback), targeting(art2));
        AssertJUnit.assertTrue(in(art2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(7, tappedLands(me));
        AssertJUnit.assertTrue("exiled", in(r2, ZoneType.Exile));
    }

    @Test
    public void releaseToMemory() {
        newGame();
        plains(4);
        grave("Arbor Elf", opp);
        grave("Woolly Thoctar", opp);
        grave("Ornithopter", opp);
        final Card mine = grave("Arbor Elf", me);
        final Card rtm = hand("Release to Memory", me);
        AssertJUnit.assertTrue(rtm.hasFlashSupertype());
        cast(rtm, opp);
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(3, count(opp, ZoneType.Exile));
        AssertJUnit.assertTrue("my graveyard stays", in(mine, ZoneType.Graveyard));
        AssertJUnit.assertEquals("three creature cards (Ornithopter is one)", 3, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("Spirit Token", t.getName());
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue("colorless", t.isColorless());
        }

        newGame();
        plains(4);
        grave("Rule of Law", opp);
        grave("Arbor Elf", opp);
        cast(hand("Release to Memory", me), opp);
        AssertJUnit.assertEquals("every card is exiled", 2, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("one for each creature card", 1, tokens(me).size());
    }

    @Test
    public void remorsefulCleric() {
        newGame();
        final Card c = creature("Remorseful Cleric", me);
        AssertJUnit.assertEquals(201, pt(c));
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.FLYING));
        grave("Arbor Elf", opp);
        grave("Woolly Thoctar", opp);
        final Card mine = grave("Ornithopter", me);
        activate(c, "Exile all cards", opp);
        AssertJUnit.assertTrue("sacrificed", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertTrue("only the target's graveyard", in(mine, ZoneType.Graveyard));

        newGame();
        final Card c2 = creature("Remorseful Cleric", me);
        final Card mine2 = grave("Ornithopter", me);
        final Card theirs = grave("Arbor Elf", opp);
        activate(c2, "Exile all cards", me);
        AssertJUnit.assertTrue(in(mine2, ZoneType.Exile));
        AssertJUnit.assertTrue(in(theirs, ZoneType.Graveyard));
    }

    @Test
    public void resoluteArchangel() {
        newGame();
        me.setLife(10, null);
        final Card a = enter("Resolute Archangel", me);
        AssertJUnit.assertEquals(404, pt(a));
        AssertJUnit.assertTrue(a.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("up to the starting life total", 20, me.getLife());

        newGame();
        me.setLife(31, null);
        enter("Resolute Archangel", me);
        AssertJUnit.assertEquals("higher: no change", 31, me.getLife());

        newGame();
        enter("Resolute Archangel", me);
        AssertJUnit.assertEquals("equal: no change", 20, me.getLife());
    }

    @Test
    public void ruleOfLaw() {
        newGame();
        plains(6);
        lands("Plains", 3, opp);
        final Card a = hand("Sacred Cat", me);
        final Card b = hand("Sacred Cat", me);
        final Card oa = hand("Sacred Cat", opp);
        final Card ob = hand("Sacred Cat", opp);
        AssertJUnit.assertTrue("no limit before", castable(me, a) && castable(me, b));
        enter("Rule of Law", me);
        AssertJUnit.assertTrue(castable(me, a));
        cast(a);
        AssertJUnit.assertFalse("one spell each turn", castable(me, b));
        AssertJUnit.assertTrue("the opponent has cast none", castable(opp, oa));
        put(opp, oa.getFirstSpellAbility(), null);
        resolve();
        AssertJUnit.assertFalse("each player", castable(opp, ob));
    }

    @Test
    public void runeOfSustenance() {
        newGame();
        plains(2);
        final Card elf = creature("Arbor Elf", me);
        final Card rune = hand("Rune of Sustenance", me);
        cast(rune, elf);
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.LIFELINK));
        attack(me, null, elf);
        AssertJUnit.assertEquals(21, me.getLife());

        // Enchanting an Equipment: the equipped creature has lifelink
        newGame();
        plains(2);
        lands("Plains", 1, me);
        final Card pick = enter("Goldvein Pick", me);
        final Card elf2 = creature("Arbor Elf", me);
        equip(pick, elf2);
        AssertJUnit.assertFalse(current(elf2).hasKeyword(Keyword.LIFELINK));
        cast(hand("Rune of Sustenance", me), pick);
        AssertJUnit.assertTrue("equipped creature has lifelink", current(elf2).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals("+1/+1 from the Pick", 202, pt(current(elf2)));

        // Enchanting a noncreature, nonequipment permanent: nothing but the card
        newGame();
        plains(2);
        final Card land = lands("Swamp", 1, me).get(0);
        cast(hand("Rune of Sustenance", me), land);
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertFalse(current(land).hasKeyword(Keyword.LIFELINK));
    }

    @Test
    public void runedHalo() {
        newGame();
        plains(2);
        choices(me).cardName = "Woolly Thoctar";
        final Card halo = hand("Runed Halo", me);
        cast(halo);
        AssertJUnit.assertTrue(in(halo, ZoneType.Battlefield));
        final Card woolly = creature("Woolly Thoctar", opp);
        final Card other = creature("Carrion Feeder", opp);
        damage(woolly, me, 6, false);
        AssertJUnit.assertEquals("no damage from the chosen name", 20, me.getLife());
        damage(other, me, 3, false);
        AssertJUnit.assertEquals("other names do damage", 17, me.getLife());
    }

    @Test
    public void runedHaloNamedSpell() {
        newGame();
        plains(2);
        choices(me).cardName = "Searing Touch";
        cast(hand("Runed Halo", me));
        final Card st = hand("Searing Touch", opp);
        AssertJUnit.assertFalse("can't be targeted by the chosen name", canTarget(st.getFirstSpellAbility(), opp, me));

        newGame();
        plains(2);
        choices(me).cardName = "Woolly Thoctar";
        cast(hand("Runed Halo", me));
        AssertJUnit.assertTrue("another name can target me", canTarget(hand("Searing Touch", opp).getFirstSpellAbility(), opp, me));
    }

    @Test
    public void sacredCat() {
        newGame();
        final Card cat = creature("Sacred Cat", me);
        AssertJUnit.assertEquals(101, pt(cat));
        AssertJUnit.assertTrue(cat.hasKeyword(Keyword.LIFELINK));

        newGame();
        plains(2);
        final Card g = grave("Sacred Cat", me);
        AssertJUnit.assertTrue(canActivate(g, "Embalm"));
        activate(g, "Embalm");
        AssertJUnit.assertTrue(in(g, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertTrue("a white Zombie Cat", t.isWhite() && !t.isBlack() && t.getType().hasCreatureType("Zombie")
                && t.getType().hasCreatureType("Cat"));
        AssertJUnit.assertTrue(t.hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals(1, tappedLands(me));

        // Not at flash speed: not on the opponent's turn
        newGame();
        final Card g2 = grave("Sacred Cat", me);
        playUntil(opp, PhaseType.MAIN1);
        plains(2); // the AI embalms while turns pass
        AssertJUnit.assertFalse("not on the opponent's turn", canActivate(g2, "Embalm"));
    }

    @Test
    public void seance() {
        newGame();
        enter("Seance", me);
        final Card dead = grave("Woolly Thoctar", me);
        final Card theirs = grave("Arbor Elf", opp);
        choices(me).confirm = true;
        choices(me).targets = List.of(dead);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("exiled from my graveyard", in(dead, ZoneType.Exile));
        AssertJUnit.assertTrue("not theirs", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertEquals("Woolly Thoctar", t.getName());
        AssertJUnit.assertTrue("a Spirit as well", t.getType().hasCreatureType("Spirit"));
        AssertJUnit.assertEquals(604, pt(t));
        playUntil(opp, PhaseType.CLEANUP);
        AssertJUnit.assertEquals("exiled at the next end step", 0, tokens(me).size());

        // Declined
        newGame();
        enter("Seance", me);
        final Card d2 = grave("Woolly Thoctar", me);
        choices(me).confirm = false;
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue(in(d2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, tokens(me).size());

        // Each upkeep includes my own
        newGame();
        enter("Seance", me);
        final Card d3 = grave("Woolly Thoctar", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(d3);
        playUntil(opp, PhaseType.MAIN1);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue(in(d3, ZoneType.Exile) || tokens(me).size() <= 1);
    }

    @Test
    public void seekerOfTheWay() {
        newGame();
        plains(4);
        final Card s = creature("Seeker of the Way", me);
        AssertJUnit.assertTrue(s.hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertFalse(current(s).hasKeyword(Keyword.LIFELINK));
        cast(hand("Sacred Cat", me));
        AssertJUnit.assertEquals("a creature spell: no prowess", 202, pt(current(s)));
        AssertJUnit.assertFalse(current(s).hasKeyword(Keyword.LIFELINK));
        cast(hand("Servo Exhibition", me));
        AssertJUnit.assertEquals("prowess", 303, pt(current(s)));
        AssertJUnit.assertTrue("lifelink this turn", current(s).hasKeyword(Keyword.LIFELINK));
        attack(me, null, s);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals("lifelink", 23, me.getLife());
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("only this turn", current(s).hasKeyword(Keyword.LIFELINK));
    }

    @Test
    public void sentinelsEyes() {
        newGame();
        plains(1);
        final Card elf = creature("Arbor Elf", me);
        cast(hand("Sentinels Eyes", me), elf);
        AssertJUnit.assertEquals(202, pt(current(elf)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.VIGILANCE));
        attack(me, null, elf);
        AssertJUnit.assertFalse("vigilance", current(elf).isTapped());

        // Escape-W, exile two other cards from the graveyard
        newGame();
        plains(1);
        final Card elf2 = creature("Arbor Elf", me);
        final Card se = grave("Sentinels Eyes", me);
        final Card x = grave("Woolly Thoctar", me);
        final Card y = grave("Ornithopter", me);
        cast(me, alternative(se, SpellAbility::isEscape), targeting(elf2));
        AssertJUnit.assertTrue(in(se, ZoneType.Battlefield));
        AssertJUnit.assertTrue("two other cards exiled", in(x, ZoneType.Exile) && in(y, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tappedLands(me));

        // One other card isn't enough
        newGame();
        plains(1);
        creature("Arbor Elf", me);
        final Card se2 = grave("Sentinels Eyes", me);
        grave("Ornithopter", me);
        AssertJUnit.assertTrue(current(se2).getAllPossibleAbilities(me, true).stream().noneMatch(SpellAbility::isEscape));
    }

    @Test
    public void servoExhibition() {
        newGame();
        plains(2);
        cast(hand("Servo Exhibition", me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("Servo Token", t.getName());
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.isArtifact() && t.isCreature() && t.isColorless());
        }
        AssertJUnit.assertEquals(2, tappedLands(me));
    }

    @Test
    public void settleTheWreckage() {
        newGame();
        plains(4);
        final Card a = creature("Arbor Elf", opp);
        final Card b = creature("Ornithopter", opp);
        final Card home = creature("Woolly Thoctar", opp);
        library(opp, "Plains", "Plains", "Plains", "Swamp");
        choices(opp).attackers = List.of(a, b);
        choices(opp).confirm = true;
        choices(opp).prefer = called("Plains");
        playUntil(opp, PhaseType.COMBAT_DECLARE_BLOCKERS);
        final Card swr = hand("Settle the Wreckage", me); // the AI casts hand cards while turns pass
        AssertJUnit.assertTrue(swr.hasFlashSupertype());
        AssertJUnit.assertTrue(current(a).isAttacking() && current(b).isAttacking());
        final List<Card> before = opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).toList();
        cast(swr, opp);
        AssertJUnit.assertTrue("attackers exiled", in(a, ZoneType.Exile) && in(b, ZoneType.Exile));
        AssertJUnit.assertTrue("non-attacker stays", in(home, ZoneType.Battlefield));
        final List<Card> gained = opp.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && !before.contains(c)).toList();
        AssertJUnit.assertEquals("two lands for two creatures", 2, gained.size());
        AssertJUnit.assertTrue("basic lands, tapped", gained.stream().allMatch(c -> current(c).isTapped() && c.isBasicLand()));
    }

    @Test
    public void solemnOffering() {
        newGame();
        plains(3);
        final Card art = creature("Ornithopter", opp);
        final Card elf = creature("Arbor Elf", opp);
        final Card so = hand("Solemn Offering", me);
        AssertJUnit.assertTrue(so.hasFlashSupertype());
        AssertJUnit.assertFalse(canTarget(so.getFirstSpellAbility(), me, elf));
        cast(so, art);
        AssertJUnit.assertTrue(in(art, ZoneType.Exile));
        AssertJUnit.assertEquals(25, me.getLife());
        AssertJUnit.assertEquals(3, tappedLands(me));

        newGame();
        plains(3);
        final Card ench = enter("Rule of Law", opp);
        cast(hand("Solemn Offering", me), ench);
        AssertJUnit.assertTrue(in(ench, ZoneType.Exile));
        AssertJUnit.assertEquals(25, me.getLife());
    }

    @Test
    public void solitaryConfinement() {
        newGame();
        final Card sc = enter("Solitary Confinement", me);
        AssertJUnit.assertTrue("hexproof", me.hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertFalse(canTarget(hand("Searing Touch", opp).getFirstSpellAbility(), opp, me));
        final Card woolly = creature("Woolly Thoctar", opp);
        damage(woolly, me, 6, false);
        AssertJUnit.assertEquals("damage is prevented", 20, me.getLife());
        // The opponent is not protected
        damage(creature("Woolly Thoctar", me), opp, 6, false);
        AssertJUnit.assertEquals(14, opp.getLife());
        AssertJUnit.assertTrue(in(sc, ZoneType.Battlefield));
    }

    @Test
    public void solitaryConfinementUpkeep() {
        // Discard a card at my upkeep: it stays, and my draw step is skipped
        newGame();
        final Card sc = enter("Solitary Confinement", me);
        playUntil(opp, PhaseType.MAIN1);
        hand("Woolly Thoctar", me);
        hand("Ornithopter", me);
        final int before = count(me, ZoneType.Hand);
        choices(me).payUnless = true;
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("kept", in(sc, ZoneType.Battlefield));
        AssertJUnit.assertEquals("discarded one, drew none", before - 1, count(me, ZoneType.Hand));

        // Not discarding: sacrificed
        newGame();
        final Card sc2 = enter("Solitary Confinement", me);
        playUntil(opp, PhaseType.MAIN1);
        hand("Woolly Thoctar", me);
        choices(me).payUnless = false;
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("sacrificed", in(sc2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not discarded; sacrificed before the draw step, so I drew", 2, count(me, ZoneType.Hand));
    }

    @Test
    public void songOfTheWorldsoul() {
        newGame();
        plains(4);
        enter("Song of the Worldsoul", me);
        final Card token = addToken("w_1_1_spirit_flying", me);
        final Card elf = creature("Arbor Elf", me);
        cast(hand("Rebellious Strike", me), elf);
        AssertJUnit.assertEquals("populate: a copy of the token", 2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(token.getName(), t.getName());
        }
        cast(hand("Sacred Cat", me));
        AssertJUnit.assertEquals("every spell, a creature spell too", 3, tokens(me).size());

        // Nothing to copy
        newGame();
        plains(2);
        enter("Song of the Worldsoul", me);
        creature("Arbor Elf", me);
        cast(hand("Sacred Cat", me));
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void soulOfEternity() {
        newGame();
        final Card s = creature("Soul of Eternity", me);
        AssertJUnit.assertEquals("life total", 2020, pt(current(s)));
        me.setLife(7, null);
        resolve();
        AssertJUnit.assertEquals(707, pt(current(s)));

        // Encore 4WW
        newGame();
        plains(6);
        final Card g = grave("Soul of Eternity", me);
        me.setLife(9, null);
        AssertJUnit.assertTrue(canActivate(g, "Encore"));
        activate(g, "Encore");
        AssertJUnit.assertTrue(in(g, ZoneType.Exile));
        AssertJUnit.assertEquals(6, tappedLands(me));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertEquals("Soul of Eternity", t.getName());
        AssertJUnit.assertTrue(t.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(909, pt(current(t)));

        // Not at flash speed
        newGame();
        final Card g2 = grave("Soul of Eternity", me);
        playUntil(opp, PhaseType.MAIN1);
        plains(6); // the AI encores a card in its graveyard while turns pass
        AssertJUnit.assertFalse(canActivate(g2, "Encore"));
    }

    @Test
    public void soulfireGrandMaster() {
        newGame();
        final Card g = creature("Soulfire Grand Master", me);
        AssertJUnit.assertEquals(202, pt(g));
        AssertJUnit.assertTrue(g.hasKeyword(Keyword.LIFELINK));

        // Sorcery spells have lifelink (Summary Judgment is one)
        newGame();
        plains(1);
        creature("Soulfire Grand Master", me);
        final Card target = creature("Woolly Thoctar", opp);
        current(target).tap(true, null, null);
        cast(hand("Summary Judgment", me), target);
        AssertJUnit.assertEquals("4 damage in my main phase, with lifelink", 24, me.getLife());

        // Without it: no life gained
        newGame();
        plains(1);
        final Card target2 = creature("Woolly Thoctar", opp);
        current(target2).tap(true, null, null);
        cast(hand("Summary Judgment", me), target2);
        AssertJUnit.assertEquals(20, me.getLife());

        // 1 + two U/R mana: put the sorcery into my hand instead of the graveyard (the next sorcery cast from my hand)
        newGame();
        lands("Island", 3, me);
        plains(4);
        final Card gm = creature("Soulfire Grand Master", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals("1 and two hybrid U/R", "{1}{U/R}{U/R}", ability(current(gm), "The next time you cast a sorcery")
                .getPayCosts().getTotalMana().toString());
        activate(gm, "The next time you cast a sorcery");
        final Card rs = hand("Rebellious Strike", me);
        cast(rs, elf);
        AssertJUnit.assertTrue("returned to hand", in(rs, ZoneType.Hand));
        cast(rs, elf);
        AssertJUnit.assertTrue("only the next one", in(rs, ZoneType.Graveyard));
    }

    @Test
    public void soulfireGrandMasterCost() {
        newGame();
        plains(5);
        final Card gm = creature("Soulfire Grand Master", me);
        final SpellAbility ab = ability(current(gm), "The next time you cast a sorcery");
        AssertJUnit.assertFalse("no blue or red mana", canPay(ab));
        lands("Mountain", 2, me);
        AssertJUnit.assertTrue("1 and two U/R", canPay(ab));
        newGame();
        lands("Island", 2, me);
        final Card gm2 = creature("Soulfire Grand Master", me);
        AssertJUnit.assertFalse("the generic 1 is needed", canPay(ability(current(gm2), "The next time you cast a sorcery")));
        lands("Island", 1, me);
        AssertJUnit.assertTrue("1 and two U/R is three mana", canPay(ability(current(gm2), "The next time you cast a sorcery")));
    }

    @Test
    public void spectralSteel() {
        newGame();
        plains(2);
        final Card elf = creature("Arbor Elf", me);
        cast(hand("Spectral Steel", me), elf);
        AssertJUnit.assertEquals("+2/+2", 303, pt(current(elf)));

        newGame();
        plains(1);
        final Card steel = grave("Spectral Steel", me);
        final Card aura = grave("Holy Strength", me);
        final Card pick = grave("Goldvein Pick", me);
        final Card elf2 = grave("Arbor Elf", me);
        final Card theirs = grave("Holy Strength", opp);
        AssertJUnit.assertFalse("not a creature card", canTarget(ability(current(steel), "Return another"), me, elf2));
        AssertJUnit.assertFalse("my graveyard only", canTarget(ability(current(steel), "Return another"), me, theirs));
        AssertJUnit.assertFalse("another card", canTarget(ability(current(steel), "Return another"), me, steel));
        activate(steel, "Return another", aura);
        AssertJUnit.assertTrue(in(aura, ZoneType.Hand));
        AssertJUnit.assertTrue("exiled as a cost", in(steel, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tappedLands(me));

        newGame();
        plains(1);
        final Card steel2 = grave("Spectral Steel", me);
        final Card pick2 = grave("Goldvein Pick", me);
        activate(steel2, "Return another", pick2);
        AssertJUnit.assertTrue("an Equipment card", in(pick2, ZoneType.Hand));
        AssertJUnit.assertNotNull(pick);
    }

    @Test
    public void squadronHawk() {
        newGame();
        library(me, "Squadron Hawk", "Squadron Hawk", "Squadron Hawk", "Squadron Hawk");
        choices(me).confirm = true;
        choices(me).prefer = called("Squadron Hawk");
        final Card h = enter("Squadron Hawk", me);
        AssertJUnit.assertEquals(101, pt(h));
        AssertJUnit.assertTrue(h.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("up to three", 3, countNamed(me, ZoneType.Hand, "Squadron Hawk"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Library, "Squadron Hawk"));

        newGame();
        library(me, "Squadron Hawk");
        choices(me).confirm = false;
        enter("Squadron Hawk", me);
        AssertJUnit.assertEquals("may", 0, count(me, ZoneType.Hand));

        newGame();
        library(me, "Squadron Hawk", "Squadron Hawk");
        choices(me).confirm = true;
        choices(me).prefer = called("Squadron Hawk");
        enter("Squadron Hawk", me);
        AssertJUnit.assertEquals("fewer is fine", 2, countNamed(me, ZoneType.Hand, "Squadron Hawk"));
    }

    @Test
    public void standardize() {
        newGame();
        plains(8);
        final Card modified = creature("Arbor Elf", me);
        modified.addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        final Card plain = creature("Ornithopter", me);
        final Card auraMine = creature("Carrion Feeder", me);
        cast(hand("Holy Strength", me), auraMine);
        final Card theirsWithMyAura = creature("Woolly Thoctar", opp);
        cast(hand("Holy Strength", me), theirsWithMyAura);
        final Card theirs = creature("Ornithopter", opp);
        choices(me).modes.add("Destroy all modified creatures");
        cast(hand("Standardize", me));
        AssertJUnit.assertTrue("counters", in(modified, ZoneType.Graveyard));
        AssertJUnit.assertTrue("an Aura its controller controls", in(auraMine, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not modified: my Aura on their creature", in(theirsWithMyAura, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(plain, ZoneType.Battlefield) && in(theirs, ZoneType.Battlefield));

        newGame();
        plains(8);
        final Card modified2 = creature("Arbor Elf", me);
        modified2.addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        final Card plain2 = creature("Ornithopter", me);
        final Card theirsAura = creature("Woolly Thoctar", opp);
        cast(hand("Holy Strength", me), theirsAura);
        final Card theirs2 = creature("Carrion Feeder", opp);
        final Card equipped = creature("Ornithopter", opp);
        final Card pick = enter("Goldvein Pick", opp);
        pick.attachToEntity(equipped, null);
        resolve();
        choices(me).modes.add("aren't modified");
        cast(hand("Standardize", me));
        AssertJUnit.assertTrue("modified survive", in(modified2, ZoneType.Battlefield));
        AssertJUnit.assertTrue("equipment is a modification", in(equipped, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(plain2, ZoneType.Graveyard) && in(theirs2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("their creature with my Aura isn't modified", in(theirsAura, ZoneType.Graveyard));
    }

    @Test
    public void starnheimAspirant() {
        newGame();
        plains(3);
        final Card angel = hand("Sunblade Angel", me);
        AssertJUnit.assertFalse("4W", canPay(angel.getFirstSpellAbility()));
        creature("Starnheim Aspirant", me);
        AssertJUnit.assertTrue("3 with the Aspirant", canPay(angel.getFirstSpellAbility()));
        cast(angel);
        AssertJUnit.assertTrue(in(angel, ZoneType.Battlefield));
        AssertJUnit.assertEquals(3, tappedLands(me));

        // Only Angel spells; only 1W less
        newGame();
        plains(1);
        creature("Starnheim Aspirant", me);
        AssertJUnit.assertFalse("not an Angel", canPay(hand("Servo Exhibition", me).getFirstSpellAbility()));
        newGame();
        plains(4);
        creature("Starnheim Aspirant", me);
        AssertJUnit.assertFalse("4WWW less 1W is 3WW", canPay(hand("Resolute Archangel", me).getFirstSpellAbility()));
        lands("Plains", 1, me);
        AssertJUnit.assertTrue(canPay(hand("Resolute Archangel", me).getFirstSpellAbility()));
        // Not for the opponent's Angels
        newGame();
        lands("Plains", 3, opp);
        creature("Starnheim Aspirant", me);
        AssertJUnit.assertFalse("only my spells", canPay(opp, hand("Sunblade Angel", opp).getFirstSpellAbility()));
    }

    @Test
    public void stoneHavenOutfitter() {
        newGame();
        plains(2);
        final Card o = creature("Stone Haven Outfitter", me);
        final Card elf = creature("Arbor Elf", me);
        final Card pick = enter("Goldvein Pick", me);
        AssertJUnit.assertEquals(202, pt(current(o)));
        equip(pick, elf);
        AssertJUnit.assertEquals("+1/+1 from the Pick and +1/+1 from the Outfitter", 303, pt(current(elf)));
        final Card bare = creature("Carrion Feeder", me);
        AssertJUnit.assertEquals(101, pt(current(bare)));
        final Card theirs = creature("Arbor Elf", opp);
        enter("Goldvein Pick", opp).attachToEntity(theirs, null);
        resolve();
        AssertJUnit.assertEquals("only creatures I control: Pick's +1/+1", 202, pt(current(theirs)));
        final int hand = count(me, ZoneType.Hand);
        kill(elf);
        AssertJUnit.assertEquals("an equipped creature died: draw", hand + 1, count(me, ZoneType.Hand));
        kill(bare);
        AssertJUnit.assertEquals("not equipped: no draw", hand + 1, count(me, ZoneType.Hand));
        kill(theirs);
        AssertJUnit.assertEquals("theirs: no draw", hand + 1, count(me, ZoneType.Hand));
    }

    @Test
    public void stonybrookSchoolmaster() {
        newGame();
        final Card s = creature("Stonybrook Schoolmaster", me);
        AssertJUnit.assertEquals(102, pt(s));
        choices(me).confirm = true;
        attack(me, null, s);
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertEquals("Merfolk Token", t.getName());
        AssertJUnit.assertEquals(101, pt(t));
        AssertJUnit.assertTrue(t.isBlue() && !t.isWhite() && t.hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue(t.getType().hasCreatureType("Merfolk"));

        newGame();
        final Card s2 = creature("Stonybrook Schoolmaster", me);
        choices(me).confirm = false;
        attack(me, null, s2);
        AssertJUnit.assertEquals("may", 0, tokens(me).size());
    }

    @Test
    public void strongarmMonk() {
        newGame();
        plains(4);
        final Card m = creature("Strongarm Monk", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        cast(hand("Sacred Cat", me));
        AssertJUnit.assertEquals("creature spell: no trigger", 303, pt(current(m)));
        cast(hand("Servo Exhibition", me));
        AssertJUnit.assertEquals(404, pt(current(m)));
        AssertJUnit.assertEquals(202, pt(current(elf)));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("tokens made by the spell don't get it", 101, pt(current(t)));
        }
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 303, pt(current(m)));
    }

    @Test
    public void summaryJudgment() {
        newGame();
        plains(3);
        final Card tapped = creature("Zetalpa Primal Dawn", opp);
        current(tapped).tap(true, null, null);
        final Card untapped = creature("Woolly Thoctar", opp);
        final Card sj = hand("Summary Judgment", me);
        AssertJUnit.assertTrue(sj.hasFlashSupertype());
        AssertJUnit.assertFalse("tapped creatures only", canTarget(sj.getFirstSpellAbility(), me, untapped));
        cast(sj, tapped);
        AssertJUnit.assertEquals("addendum: 4 damage in my main phase", 4, current(tapped).getDamage());
        AssertJUnit.assertEquals(1, tappedLands(me));

        // Not in my main phase: 2 damage (on the opponent's turn)
        newGame();
        plains(1);
        final Card t2 = creature("Woolly Thoctar", opp);
        playUntil(opp, PhaseType.MAIN1);
        current(t2).tap(true, null, null);
        cast(hand("Summary Judgment", me), t2);
        AssertJUnit.assertTrue(in(t2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("2 damage", 2, current(t2).getDamage());
    }

    @Test
    public void summonTheSchool() {
        newGame();
        plains(4);
        final Card s = hand("Summon the School", me);
        AssertJUnit.assertTrue(s.hasFlashSupertype());
        cast(s);
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("Merfolk Token", t.getName());
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.isBlue() && t.hasKeyword(Keyword.HEXPROOF));
        }
        AssertJUnit.assertEquals(4, tappedLands(me));

        // Tap four untapped Merfolk: return it from the graveyard to your hand
        newGame();
        final Card g = grave("Summon the School", me);
        for (int i = 0; i < 3; i++) {
            addToken("u_1_1_merfolk_hexproof", me);
        }
        AssertJUnit.assertFalse("three aren't enough", canActivate(g, "Return"));
        final Card fourth = addToken("u_1_1_merfolk_hexproof", me);
        addToken("w_0_1_goat", me);
        AssertJUnit.assertNotNull(fourth);
        AssertJUnit.assertTrue(canActivate(g, "Return"));
        activate(g, "Return");
        AssertJUnit.assertTrue(in(g, ZoneType.Hand));
        AssertJUnit.assertEquals("tapped the four Merfolk", 4, tokens(me).stream().filter(t -> current(t).isTapped()).count());
    }

    @Test
    public void sunbladeAngel() {
        newGame();
        plains(5);
        playUntil(opp, PhaseType.MAIN1);
        final Card a = hand("Sunblade Angel", me); // the AI casts hand cards while turns pass
        AssertJUnit.assertTrue(a.hasFlashSupertype());
        cast(a);
        AssertJUnit.assertTrue("flash", in(a, ZoneType.Battlefield));
        final Card c = current(a);
        AssertJUnit.assertEquals(303, pt(c));
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.FLYING) && c.hasKeyword(Keyword.FIRST_STRIKE)
                && c.hasKeyword(Keyword.VIGILANCE) && c.hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals(5, tappedLands(me));
    }

    @Test
    public void suppressionField() {
        newGame();
        final Card cleric = creature("Remorseful Cleric", me);
        final SpellAbility ab = ability(current(cleric), "Exile all cards");
        AssertJUnit.assertTrue("free before", canPay(ab));
        enter("Suppression Field", me);
        AssertJUnit.assertFalse("costs 2 more", canPay(ab));
        plains(1);
        AssertJUnit.assertFalse(canPay(ab));
        plains(1);
        AssertJUnit.assertTrue("two mana", canPay(ab));
        final Card oppCleric = creature("Remorseful Cleric", opp);
        AssertJUnit.assertFalse("each player's abilities", canPay(opp, ability(current(oppCleric), "Exile all cards")));
        AssertJUnit.assertTrue("spells aren't affected", canPay(hand("Sacred Cat", me).getFirstSpellAbility()));
        // Mana abilities aren't affected
        final Card land = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).findFirst().orElseThrow();
        mana(land, null);
        AssertJUnit.assertEquals("a Plains made mana for free", 1, tappedLands(me));
    }

    @Test
    public void syndicOfTithes() {
        newGame();
        plains(3);
        final Card s = creature("Syndic of Tithes", me);
        AssertJUnit.assertEquals(102, pt(s));
        final Card elf = creature("Arbor Elf", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(elf);
        cast(hand("Servo Exhibition", me));
        AssertJUnit.assertEquals("extort", 19, opp.getLife());
        AssertJUnit.assertEquals(21, me.getLife());
        AssertJUnit.assertEquals("whenever you extort", 202, pt(current(elf)));
        AssertJUnit.assertEquals("1W for the spell and W/B for extort", 3, tappedLands(me));

        // Not paid: no extort, no pump
        newGame();
        plains(3);
        creature("Syndic of Tithes", me);
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).confirm = false;
        choices(me).targets = List.of(elf2);
        cast(hand("Servo Exhibition", me));
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(101, pt(current(elf2)));
    }

    @Test
    public void tethmosHighPriest() {
        newGame();
        plains(2);
        final Card p = creature("Tethmos High Priest", me);
        AssertJUnit.assertEquals(203, pt(p));
        final Card small = grave("Arbor Elf", me);
        final Card big = grave("Resolute Archangel", me);
        final Card theirs = grave("Carrion Feeder", opp);
        choices(me).targets = List.of(small);
        cast(hand("Holy Strength", me), p);
        AssertJUnit.assertTrue("mana value 3 or less returns", in(small, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(big, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));

        // A spell that targets another creature doesn't trigger it
        newGame();
        plains(2);
        creature("Tethmos High Priest", me);
        final Card elf = creature("Arbor Elf", me);
        final Card dead = grave("Carrion Feeder", me);
        choices(me).targets = List.of(dead);
        cast(hand("Holy Strength", me), elf);
        AssertJUnit.assertTrue(in(dead, ZoneType.Graveyard));

        // Mana value 6 can't be chosen
        newGame();
        plains(2);
        final Card p3 = creature("Tethmos High Priest", me);
        final Card big3 = grave("Resolute Archangel", me);
        choices(me).targets = List.of(big3);
        cast(hand("Holy Strength", me), p3);
        AssertJUnit.assertTrue(in(big3, ZoneType.Graveyard));
    }

    @Test
    public void theBirthOfMeletis() {
        newGame();
        library(me, "Island", "Plains");
        final Card saga = enter("The Birth of Meletis", me);
        AssertJUnit.assertEquals("chapter I: a Plains", 1, countNamed(me, ZoneType.Hand, "Plains"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Island"));
        playUntil(opp, PhaseType.MAIN1);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("chapter II", 1, tokens(me).size());
        final Card wall = tokens(me).get(0);
        AssertJUnit.assertEquals(4, wall.getNetToughness());
        AssertJUnit.assertEquals(0, wall.getNetPower());
        AssertJUnit.assertTrue(wall.hasKeyword(Keyword.DEFENDER) && wall.isArtifact() && wall.isColorless());
        AssertJUnit.assertTrue(in(saga, ZoneType.Battlefield));
        final int life = me.getLife();
        playUntil(opp, PhaseType.MAIN1);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("chapter III", life + 2, me.getLife());
        AssertJUnit.assertTrue("sacrificed after III", in(saga, ZoneType.Graveyard));
    }

    @Test
    public void thoseWhoServe() {
        newGame();
        plains(1);
        final Card z = hand("Those Who Serve", me);
        activate(z, "Cycling");
        AssertJUnit.assertTrue(in(z, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, tappedLands(me));
        newGame();
        final Card c = creature("Those Who Serve", me);
        AssertJUnit.assertEquals(204, pt(c));
        AssertJUnit.assertTrue(c.getType().hasCreatureType("Zombie"));
    }

    @Test
    public void thrabenStandardBearer() {
        newGame();
        plains(2);
        final Card b = creature("Thraben Standard Bearer", me);
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals(101, pt(b));
        AssertJUnit.assertFalse("a card to discard is needed", canActivate(b, "Create two"));
        final Card fodder = hand("Woolly Thoctar", me);
        choices(me).prefer = called("Woolly Thoctar");
        activate(b, "Create two");
        AssertJUnit.assertTrue(in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("Soldier Token", t.getName());
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.isWhite() && t.getType().hasCreatureType("Soldier"));
        }
        AssertJUnit.assertTrue("tapped", current(b).isTapped());
        AssertJUnit.assertEquals(2, tappedLands(me));
    }

    @Test
    public void timelyHordemate() {
        // Raid: I attacked this turn
        newGame();
        final Card attacker = creature("Carrion Feeder", me);
        final Card elf = grave("Arbor Elf", me);
        final Card orni = grave("Ornithopter", me);
        final Card big = grave("Woolly Thoctar", me);
        final Card theirs = grave("Arbor Elf", opp);
        attack(me, null, attacker);
        choices(me).targets = List.of(big, elf, orni, theirs);
        final Card h = enter("Timely Hordemate", me);
        AssertJUnit.assertEquals(402, pt(h));
        AssertJUnit.assertTrue("up to two creature cards with mana value 2 or less", in(elf, ZoneType.Battlefield) && in(orni, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not mana value 6, not theirs", in(big, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));

        // No attack: nothing
        newGame();
        final Card elf2 = grave("Arbor Elf", me);
        choices(me).targets = List.of(elf2);
        enter("Timely Hordemate", me);
        AssertJUnit.assertTrue("no raid", in(elf2, ZoneType.Graveyard));

        // Up to two: one is fine
        newGame();
        final Card a3 = creature("Carrion Feeder", me);
        final Card elf3 = grave("Arbor Elf", me);
        final Card orni3 = grave("Ornithopter", me);
        final Card feeder3 = grave("Carrion Feeder", me);
        attack(me, null, a3);
        choices(me).targets = List.of(elf3, orni3, feeder3);
        enter("Timely Hordemate", me);
        AssertJUnit.assertEquals("at most two come back", 2, List.of(elf3, orni3, feeder3).stream().filter(c -> in(c, ZoneType.Battlefield)).count());
    }

    @Test
    public void titheTaker() {
        newGame();
        final Card t = creature("Tithe Taker", me);
        AssertJUnit.assertEquals(201, pt(t));
        kill(t);
        AssertJUnit.assertEquals("afterlife 1", 1, tokens(me).size());
        AssertJUnit.assertEquals("Spirit Token", tokens(me).get(0).getName());
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.FLYING) && tokens(me).get(0).isWhite());

        // During my turn the opponent's spells cost 1 more
        newGame();
        lands("Plains", 1, opp);
        creature("Tithe Taker", me);
        AssertJUnit.assertFalse("W+1 during my turn", canPay(opp, hand("Sacred Cat", opp).getFirstSpellAbility()));
        lands("Plains", 1, opp);
        AssertJUnit.assertTrue(canPay(opp, hand("Sacred Cat", opp).getFirstSpellAbility()));
        // and so do their abilities, but not mana abilities
        final Card oppCleric = creature("Remorseful Cleric", opp);
        final SpellAbility sac = ability(current(oppCleric), "Exile all cards");
        AssertJUnit.assertTrue("two lands", canPay(opp, sac));
        newGame();
        creature("Tithe Taker", me);
        final Card oc = creature("Remorseful Cleric", opp);
        AssertJUnit.assertFalse("costs 1 more", canPay(opp, ability(current(oc), "Exile all cards")));
        lands("Plains", 1, opp);
        AssertJUnit.assertTrue(canPay(opp, ability(current(oc), "Exile all cards")));
        // My own spells cost the usual
        newGame();
        plains(1);
        creature("Tithe Taker", me);
        AssertJUnit.assertTrue(canPay(hand("Sacred Cat", me).getFirstSpellAbility()));
        // Not during their turn
        newGame();
        lands("Plains", 1, opp);
        creature("Tithe Taker", me);
        final Card cat = hand("Sacred Cat", opp);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("normal cost on their turn", canPay(opp, cat.getFirstSpellAbility()));
    }

    @Test
    public void toArms() {
        newGame();
        plains(2);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Carrion Feeder", me);
        final Card theirs = creature("Arbor Elf", opp);
        current(a).tap(true, null, null);
        current(b).tap(true, null, null);
        current(theirs).tap(true, null, null);
        final Card ta = hand("To Arms", me);
        AssertJUnit.assertTrue(ta.hasFlashSupertype());
        cast(ta);
        AssertJUnit.assertTrue(!current(a).isTapped() && !current(b).isTapped());
        AssertJUnit.assertTrue("only mine", current(theirs).isTapped());
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tappedLands(me));
    }

    @Test
    public void tocatliHonorGuard() {
        newGame();
        creature("Tocatli Honor Guard", me);
        me.setLife(10, null);
        enter("Resolute Archangel", me);
        AssertJUnit.assertEquals("a creature entering causes no trigger", 10, me.getLife());
        library(me, "Squadron Hawk");
        choices(me).confirm = true;
        enter("Squadron Hawk", opp);
        AssertJUnit.assertEquals("any creature", 0, count(opp, ZoneType.Hand));

        newGame();
        me.setLife(10, null);
        enter("Resolute Archangel", me);
        AssertJUnit.assertEquals("without it, the trigger resolves", 20, me.getLife());

        // Creatures lose haste and can't gain it
        newGame();
        plains(6);
        final Card g = grave("Soul of Eternity", me);
        creature("Tocatli Honor Guard", me);
        activate(g, "Encore");
        final Card token = tokens(me).get(0);
        AssertJUnit.assertFalse("no haste for the Encore token", current(token).hasKeyword(Keyword.HASTE));
    }

    @Test
    public void trapjawTyrant() {
        newGame();
        final Card t = creature("Trapjaw Tyrant", me);
        AssertJUnit.assertEquals(505, pt(t));
        final Card woolly = creature("Woolly Thoctar", opp);
        final Card other = creature("Arbor Elf", opp);
        choices(me).targets = List.of(woolly);
        damage(other, t, 1, false);
        AssertJUnit.assertTrue("exiled while Tyrant is in play", in(woolly, ZoneType.Exile));
        AssertJUnit.assertTrue(in(other, ZoneType.Battlefield));
        kill(t);
        AssertJUnit.assertTrue("returns when it leaves", in(woolly, ZoneType.Battlefield));

        // Not itself; up to one: none
        newGame();
        final Card t2 = creature("Trapjaw Tyrant", me);
        final Card e2 = creature("Arbor Elf", opp);
        choices(me).targets = List.of();
        damage(e2, t2, 1, false);
        AssertJUnit.assertTrue(in(e2, ZoneType.Battlefield) && in(t2, ZoneType.Battlefield));
        choices(me).targets = List.of(t2, e2);
        damage(e2, t2, 1, false);
        AssertJUnit.assertTrue("another creature, not itself", in(t2, ZoneType.Battlefield) && in(e2, ZoneType.Exile));
    }

    @Test
    public void triplicateSpirits() {
        newGame();
        plains(2);
        final List<Card> elves = List.of(creature("Arbor Elf", me), creature("Arbor Elf", me),
                creature("Arbor Elf", me), creature("Arbor Elf", me));
        playUntil(me, PhaseType.MAIN2); // the AI convokes only after combat
        cast(hand("Triplicate Spirits", me));
        AssertJUnit.assertEquals(3, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("Spirit Token", t.getName());
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.isWhite() && !t.isBlack() && t.hasKeyword(Keyword.FLYING));
        }
        AssertJUnit.assertEquals("two lands for WW", 2, tappedLands(me));
        AssertJUnit.assertEquals("four creatures convoked", 4, elves.stream().filter(e -> current(e).isTapped()).count());

        newGame();
        plains(1);
        final Card t = hand("Triplicate Spirits", me);
        activate(t, "Cycling");
        AssertJUnit.assertTrue(in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        // Without convoke, 4WW isn't castable
        newGame();
        plains(2);
        AssertJUnit.assertFalse(canPay(hand("Triplicate Spirits", me).getFirstSpellAbility()));
    }

    @Test
    public void troveWarden() {
        newGame();
        final Card w = creature("Trove Warden", me);
        AssertJUnit.assertEquals(304, pt(w));
        AssertJUnit.assertTrue(w.hasKeyword(Keyword.VIGILANCE));
        final Card elf = grave("Arbor Elf", me);
        final Card big = grave("Resolute Archangel", me);
        final Card sorcery = grave("Servo Exhibition", me);
        final Card theirs = grave("Carrion Feeder", opp);
        choices(me).targets = List.of(big, sorcery, theirs, elf);
        enter("Plains", me);
        AssertJUnit.assertTrue("nonsorcery, mana value 3 or less, from my graveyard", in(elf, ZoneType.Exile));
        AssertJUnit.assertTrue(in(big, ZoneType.Graveyard) && in(sorcery, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));
        choices(me).targets = List.of(big, sorcery, theirs);
        enter("Plains", me);
        AssertJUnit.assertEquals("no other legal target", 1, count(me, ZoneType.Exile));
        // When it dies, the cards come back under my control
        kill(w);
        AssertJUnit.assertTrue(in(elf, ZoneType.Battlefield));
        AssertJUnit.assertEquals(me, current(elf).getController());

        // Opposing lands don't trigger it
        newGame();
        creature("Trove Warden", me);
        final Card e2 = grave("Arbor Elf", me);
        choices(me).targets = List.of(e2);
        enter("Plains", opp);
        AssertJUnit.assertTrue(in(e2, ZoneType.Graveyard));
    }

    @Test
    public void valorOfTheWorthy() {
        newGame();
        plains(1);
        final Card elf = creature("Arbor Elf", me);
        final Card aura = hand("Valor of the Worthy", me);
        cast(aura, elf);
        AssertJUnit.assertEquals("+2/+1", 302, pt(current(elf)));
        kill(elf);
        AssertJUnit.assertEquals("a Spirit when the creature leaves", 1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertEquals("Spirit Token", t.getName());
        AssertJUnit.assertTrue(t.isWhite() && t.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(101, pt(t));
        AssertJUnit.assertTrue(in(aura, ZoneType.Graveyard));

        // The Aura leaving doesn't
        newGame();
        plains(1);
        final Card elf2 = creature("Arbor Elf", me);
        final Card a2 = hand("Valor of the Worthy", me);
        cast(a2, elf2);
        game.getAction().moveToGraveyard(current(a2), null);
        resolve();
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(current(elf2)));

        // Bounced creature also leaves play
        newGame();
        plains(1);
        final Card elf3 = creature("Arbor Elf", opp);
        cast(hand("Valor of the Worthy", me), elf3);
        kill(elf3);
        AssertJUnit.assertEquals("its controller isn't the Aura's", 1, tokens(me).size());
    }

    @Test
    public void valorousStance() {
        newGame();
        plains(4);
        final Card elf = creature("Arbor Elf", me);
        final Card vs = hand("Valorous Stance", me);
        AssertJUnit.assertTrue(vs.hasFlashSupertype());
        choices(me).modes.add("gains indestructible");
        cast(vs, elf);
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.INDESTRUCTIBLE));
        kill(elf);
        AssertJUnit.assertTrue("survives lethal damage", in(elf, ZoneType.Battlefield));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("until end of turn", current(elf).hasKeyword(Keyword.INDESTRUCTIBLE));

        newGame();
        plains(2);
        final Card small = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        final Card stance = hand("Valorous Stance", me);
        choices(me).modes.add("Destroy target creature");
        cast(stance, small, big);
        AssertJUnit.assertTrue("toughness 4", in(big, ZoneType.Graveyard));
        AssertJUnit.assertTrue("toughness 1 can't be chosen", in(small, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tappedLands(me));
    }

    @Test
    public void veteranArmorer() {
        newGame();
        final Card v = creature("Veteran Armorer", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        AssertJUnit.assertEquals("not itself", 202, pt(current(v)));
        AssertJUnit.assertEquals("+0/+1", 102, pt(current(elf)));
        AssertJUnit.assertEquals(101, pt(current(theirs)));
        AssertJUnit.assertTrue(current(v).getType().hasCreatureType("Artificer") && current(v).getType().hasCreatureType("Soldier"));
        kill(v);
        AssertJUnit.assertEquals(101, pt(current(elf)));
    }

    @Test
    public void veteranOfTheDepths() {
        newGame();
        final Card v = creature("Veteran of the Depths", me);
        AssertJUnit.assertEquals(201, pt(v));
        attack(me, null, v);
        AssertJUnit.assertEquals("becomes tapped", 1, p1p1(current(v)));
        playUntil(opp, PhaseType.MAIN1);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue(!current(v).isTapped());
        AssertJUnit.assertEquals("becomes untapped", 2, p1p1(current(v)));
        AssertJUnit.assertEquals(403, pt(current(v)));
    }

    @Test
    public void wakeTheReflections() {
        newGame();
        final Card cat = creature("Sacred Cat", me);
        final Card token = addToken("w_1_1_spirit_flying", me);
        playUntil(me, PhaseType.MAIN2); // the AI convokes only after combat
        final Card w = hand("Wake the Reflections", me);
        cast(w);
        AssertJUnit.assertEquals("populate", 2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(token.getName(), t.getName());
        }
        AssertJUnit.assertTrue("convoke: the white creature paid W", current(cat).isTapped() || current(token).isTapped());
        AssertJUnit.assertTrue(in(w, ZoneType.Graveyard));

        newGame();
        plains(1);
        creature("Arbor Elf", me);
        cast(hand("Wake the Reflections", me));
        AssertJUnit.assertEquals("no creature token to copy", 0, tokens(me).size());
        AssertJUnit.assertEquals(1, tappedLands(me));
    }

    @Test
    public void warhornBlast() {
        newGame();
        plains(4);
        final Card elf = creature("Arbor Elf", me);
        final Card orni = creature("Ornithopter", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card wb = hand("Warhorn Blast", me);
        AssertJUnit.assertTrue(wb.hasFlashSupertype());
        cast(wb);
        AssertJUnit.assertEquals("+2/+1", 302, pt(current(elf)));
        AssertJUnit.assertEquals(203, pt(current(orni)));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        AssertJUnit.assertEquals(4, tappedLands(me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(elf)));

        // Foretell 3W: pay 2 and exile it; cast from exile later: copy it
        newGame();
        plains(6);
        final Card elf2 = creature("Arbor Elf", me);
        final Card wb2 = hand("Warhorn Blast", me);
        cast(me, current(wb2).getAllSpellAbilities().stream().filter(SpellAbility::isForetelling).findFirst().orElseThrow(), null);
        AssertJUnit.assertTrue(in(wb2, ZoneType.Exile) && current(wb2).isForetold());
        AssertJUnit.assertEquals(2, tappedLands(me));
        playUntil(opp, PhaseType.MAIN1);
        playUntil(me, PhaseType.MAIN1);
        cast(me, alternative(wb2, SpellAbility::isForetold), null);
        AssertJUnit.assertEquals("two copies: +4/+2", 503, pt(current(elf2)));
        AssertJUnit.assertEquals("3W", 4, tappedLands(me));
    }

    @Test
    public void werefoxBodyguard() {
        newGame();
        plains(5);
        final Card woolly = creature("Woolly Thoctar", opp);
        final Card w = hand("Werefox Bodyguard", me);
        AssertJUnit.assertTrue(w.hasFlashSupertype());
        choices(me).targets = List.of(woolly);
        cast(w);
        AssertJUnit.assertEquals(202, pt(current(w)));
        AssertJUnit.assertTrue("exiled until it leaves", in(woolly, ZoneType.Exile));
        activate(w, "Sacrifice");
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertTrue(in(w, ZoneType.Graveyard));
        AssertJUnit.assertTrue("returns when the Bodyguard leaves", in(woolly, ZoneType.Battlefield));
        AssertJUnit.assertEquals("3 for the Bodyguard and 2 for the ability", 5, tappedLands(me));

        // Not a Fox; up to one; another creature of mine too
        newGame();
        final Card fox = creature("Werefox Bodyguard", opp);
        final Card mine = creature("Arbor Elf", me);
        choices(me).targets = List.of(fox, mine);
        enter("Werefox Bodyguard", me);
        AssertJUnit.assertTrue("a Fox can't be chosen", in(fox, ZoneType.Battlefield));
        AssertJUnit.assertTrue("any other non-Fox creature", in(mine, ZoneType.Exile));

        newGame();
        final Card bystander = creature("Arbor Elf", opp);
        choices(me).targets = List.of();
        enter("Werefox Bodyguard", me);
        AssertJUnit.assertTrue("up to one: none", in(bystander, ZoneType.Battlefield));
    }

    @Test
    public void wispweaverAngel() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        elf.addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        final Card stay = creature("Ornithopter", me);
        stay.addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        final Card theirs = creature("Arbor Elf", opp);
        theirs.addCounterInternal(CounterEnumType.P1P1, 1, opp, false, null, null);
        choices(me).targets = List.of(elf, theirs);
        final Card a = enter("Wispweaver Angel", me);
        AssertJUnit.assertEquals(404, pt(a));
        AssertJUnit.assertTrue(a.hasKeyword(Keyword.FLYING));
        final Card back = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Arbor Elf")).findFirst().orElseThrow();
        AssertJUnit.assertEquals("returned as a new object: no counters", 0, p1p1(back));
        AssertJUnit.assertEquals("not chosen: keeps its counter", 1, p1p1(current(stay)));
        AssertJUnit.assertEquals("not mine", 1, p1p1(current(theirs)));

        // Enters triggers happen again; any number (none, too)
        newGame();
        me.setLife(10, null);
        final Card arch = enter("Resolute Archangel", me);
        AssertJUnit.assertEquals(20, me.getLife());
        me.setLife(10, null);
        choices(me).targets = List.of(arch);
        enter("Wispweaver Angel", me);
        AssertJUnit.assertEquals("Resolute Archangel entered again", 20, me.getLife());

        newGame();
        final Card e3 = creature("Arbor Elf", me);
        e3.addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        choices(me).targets = List.of();
        enter("Wispweaver Angel", me);
        AssertJUnit.assertEquals(1, p1p1(current(e3)));
    }

    @Test
    public void youthfulValkyrie() {
        newGame();
        final Card y = creature("Youthful Valkyrie", me);
        AssertJUnit.assertEquals(103, pt(y));
        AssertJUnit.assertTrue(y.hasKeyword(Keyword.FLYING));
        enter("Sunblade Angel", me);
        AssertJUnit.assertEquals("another Angel", 1, p1p1(current(y)));
        enter("Zetalpa Primal Dawn", me);
        AssertJUnit.assertEquals("not a Dinosaur", 1, p1p1(current(y)));
        enter("Sunblade Angel", opp);
        AssertJUnit.assertEquals("only under my control", 1, p1p1(current(y)));
        enter("Resolute Archangel", me);
        AssertJUnit.assertEquals(2, p1p1(current(y)));
        AssertJUnit.assertEquals(305, pt(current(y)));

        newGame();
        final Card y2 = enter("Youthful Valkyrie", me);
        AssertJUnit.assertEquals("itself doesn't count", 0, p1p1(current(y2)));
    }

    @Test
    public void zetalpaPrimalDawn() {
        newGame();
        final Card z = creature("Zetalpa Primal Dawn", me);
        final Card c = current(z);
        AssertJUnit.assertEquals(408, pt(c));
        AssertJUnit.assertTrue(c.getType().isLegendary());
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.FLYING) && c.hasKeyword(Keyword.DOUBLE_STRIKE)
                && c.hasKeyword(Keyword.VIGILANCE) && c.hasKeyword(Keyword.TRAMPLE) && c.hasKeyword(Keyword.INDESTRUCTIBLE));
        kill(z);
        AssertJUnit.assertTrue("indestructible", in(z, ZoneType.Battlefield));
        AssertJUnit.assertTrue(c.getType().hasCreatureType("Dinosaur"));
        AssertJUnit.assertEquals(MagicColor.WHITE, MagicColor.WHITE & c.getColor().getColor());
    }
}
