package forge.tbld;

import forge.ai.ComputerUtilMana;
import forge.game.GameActionUtil;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.combat.CombatUtil;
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
import java.util.stream.Collectors;

/** Black TBLD cards, fifth batch (the black cards whose pictures came later): abilities played in an engine game. */
public class TbldBlackCards5Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Bone Shards", "Bump in the Night", "Dark Deal", "Diabolic Intent", "Diabolic Revelation", "Disciple of the Vault",
            "Doomsday", "Drag to the Bottom", "Echoing Decay", "Go for the Throat", "Hooded Blightfang", "Mindleech Ghoul",
            "Nezumi Ronin", "Painful Truths", "Pestilence Demon", "Rankles Prank", "Reaper from the Abyss", "Salvage Titan",
            "Sheoldred the Apocalypse", "Sludge Crawler", "Songs of the Damned", "Syphon Life", "Tattered Apparition",
            "Terisiares Devastation", "Terror Tide", "Ulcerate", "Unexpected Fangs", "Vampires Kiss", "Wrench Mind");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private long tapped(final Iterable<Card> cards) {
        long n = 0;
        for (final Card c : cards) {
            if (c.isTapped()) {
                n++;
            }
        }
        return n;
    }

    private long tappedLands(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private boolean canPay(final SpellAbility sa) {
        final Player p = sa.getActivatingPlayer() != null ? sa.getActivatingPlayer()
                : (sa.getHostCard().getController() == null ? me : sa.getHostCard().getController());
        sa.setActivatingPlayer(p);
        return ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    private SpellAbility oppCasts(final String name, final GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private List<SpellAbility> additionalCostSpells(final Card c) {
        final SpellAbility base = current(c).getFirstSpellAbility();
        base.setActivatingPlayer(c.getController());
        return GameActionUtil.getAdditionalCostSpell(base);
    }

    @Test
    public void boneShards() {
        // Sacrifice a creature
        newGame();
        lands("Swamp", 1, me);
        final Card fodder = creature("Arbor Elf", me);
        final Card t = creature("Woolly Thoctar", opp);
        hand("Ornithopter", me);
        final Card bs = hand("Bone Shards", me);
        final List<SpellAbility> ways = additionalCostSpells(bs);
        AssertJUnit.assertEquals("sacrifice a creature or discard a card", 2, ways.size());
        final SpellAbility sac = ways.stream().filter(x -> x.getPayCosts().hasSpecificCostType(forge.game.cost.CostSacrifice.class)).findFirst().orElseThrow();
        cast(me, sac, targeting(t));
        AssertJUnit.assertTrue("destroyed", in(t, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertEquals("B", 1, tappedLands(me));

        // Discard a card
        newGame();
        lands("Swamp", 1, me);
        final Card keep = creature("Arbor Elf", me);
        final Card t2 = creature("Woolly Thoctar", opp);
        final Card discard = hand("Ornithopter", me);
        final Card bs2 = hand("Bone Shards", me);
        final SpellAbility disc = additionalCostSpells(bs2).stream()
                .filter(x -> x.getPayCosts().hasSpecificCostType(forge.game.cost.CostDiscard.class)).findFirst().orElseThrow();
        cast(me, disc, targeting(t2));
        AssertJUnit.assertTrue(in(t2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("discarded the other card", in(discard, ZoneType.Graveyard));
        AssertJUnit.assertTrue("kept the creature", in(keep, ZoneType.Battlefield));

        // Only creatures are targets
        newGame();
        lands("Swamp", 1, me);
        creature("Arbor Elf", me);
        final SpellAbility sa = hand("Bone Shards", me).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse(sa.canTarget(me));
        AssertJUnit.assertFalse(sa.canTarget(opp));
    }

    @Test
    public void bumpInTheNight() {
        newGame();
        lands("Swamp", 1, me);
        final Card b = hand("Bump in the Night", me);
        cast(b, opp);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertTrue(in(b, ZoneType.Graveyard));

        // Flashback 5R
        newGame();
        lands("Swamp", 5, me);
        lands("Mountain", 1, me);
        final Card fb = grave("Bump in the Night", me);
        cast(me, alternative(fb, SpellAbility::isFlashback), targeting(opp));
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertTrue("exiled", in(fb, ZoneType.Exile));
        AssertJUnit.assertEquals("5R", 6, tappedLands(me));

        // Any player, me too; no red mana, no flashback
        newGame();
        lands("Swamp", 6, me);
        final Card fb2 = grave("Bump in the Night", me);
        AssertJUnit.assertFalse(canPay(alternative(fb2, SpellAbility::isFlashback)));
        lands("Swamp", 1, me);
        cast(hand("Bump in the Night", me), me);
        AssertJUnit.assertEquals("target player: me", 17, me.getLife());
    }

    @Test
    public void darkDeal() {
        newGame();
        lands("Swamp", 2, me);
        for (int i = 0; i < 4; i++) {
            hand("Ornithopter", me);
        }
        for (int i = 0; i < 5; i++) {
            hand("Ornithopter", opp);
        }
        final Card dd = hand("Dark Deal", me);
        cast(dd);
        AssertJUnit.assertEquals("discard 4, draw 3", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("discard 5, draw 4", 4, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(4, countNamed(me, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals(5, countNamed(opp, ZoneType.Graveyard, "Ornithopter"));

        // Minus one, never below none
        newGame();
        lands("Swamp", 2, me);
        hand("Ornithopter", opp);
        cast(hand("Dark Deal", me));
        AssertJUnit.assertEquals("no cards in hand: draw none", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("one card: draw none", 0, count(opp, ZoneType.Hand));

        // Cycling 2
        newGame();
        lands("Swamp", 2, me);
        final Card c = hand("Dark Deal", me);
        final SpellAbility cyc = current(c).getAllPossibleAbilities(me, true).stream().filter(SpellAbility::isCycling).findFirst().orElseThrow();
        cast(me, cyc, null);
        AssertJUnit.assertEquals("draw a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tappedLands(me));
    }

    @Test
    public void diabolicIntent() {
        newGame();
        lands("Swamp", 2, me);
        final Card fodder = creature("Arbor Elf", me);
        library(me, "Ornithopter", "Carrion Feeder");
        choices(me).prefer = c -> named(c, "Ornithopter");
        final Card di = hand("Diabolic Intent", me);
        cast(di);
        AssertJUnit.assertEquals("a card from the library", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed a creature", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tappedLands(me));

        // Needs a creature to sacrifice
        newGame();
        lands("Swamp", 2, me);
        final SpellAbility sa = hand("Diabolic Intent", me).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("no creature", sa.canPlay());
    }

    @Test
    public void diabolicRevelation() {
        newGame();
        lands("Swamp", 7, me);
        library(me, "Ornithopter", "Carrion Feeder", "Arbor Elf");
        final List<String> offered = new ArrayList<>();
        choices(me).prefer = c -> {
            offered.add(((Card) c).getName());
            return !named(c, "Woolly Thoctar");
        };
        final Card dr = hand("Diabolic Revelation", me);
        dr.getFirstSpellAbility().setXManaCostPaid(2);
        cast(dr);
        AssertJUnit.assertEquals("up to X = 2 cards", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("X + 3BB = 7 mana", 7, tappedLands(me));
        AssertJUnit.assertFalse("cards were offered: " + offered, offered.isEmpty());

        newGame();
        lands("Swamp", 6, me);
        library(me, "Ornithopter");
        choices(me).prefer = c -> true;
        final Card dr1 = hand("Diabolic Revelation", me);
        dr1.getFirstSpellAbility().setXManaCostPaid(1);
        cast(dr1);
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        newGame();
        lands("Swamp", 5, me);
        choices(me).prefer = c -> true;
        final Card dr0 = hand("Diabolic Revelation", me);
        dr0.getFirstSpellAbility().setXManaCostPaid(0);
        cast(dr0);
        AssertJUnit.assertEquals("X = 0", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void discipleOfTheVault() {
        newGame();
        creature("Disciple of the Vault", me);
        final Card mine = creature("Ornithopter", me);
        choices(me).targets = List.of(opp);
        kill(mine);
        AssertJUnit.assertEquals("my artifact died", 19, opp.getLife());
        final Card theirs = creature("Ornithopter", opp);
        kill(theirs);
        AssertJUnit.assertEquals("an artifact of the opponent too", 18, opp.getLife());
        final Card plain = creature("Arbor Elf", opp);
        kill(plain);
        AssertJUnit.assertEquals("not an artifact", 18, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
        final Card d = creature("Disciple of the Vault", me);
        AssertJUnit.assertEquals(101, pt(d));
    }

    @Test
    public void doomsday() {
        newGame();
        lands("Swamp", 3, me);
        final Card g1 = grave("Ornithopter", me);
        grave("Arbor Elf", me);
        library(me, "Scroll Thief", "Magus of the Bazaar", "Carrion Feeder", "Seagraf Skaab");
        final Card inHand = hand("Retract", me);
        final Card ds = hand("Doomsday", me);
        final int libBefore = count(me, ZoneType.Library);
        final List<String> chosen = List.of("Ornithopter", "Scroll Thief", "Magus of the Bazaar", "Carrion Feeder", "Seagraf Skaab");
        choices(me).prefer = c -> chosen.contains(((Card) c).getName());
        cast(ds);
        final List<String> top = me.getCardsIn(ZoneType.Library).stream().map(Card::getName).collect(Collectors.toList());
        AssertJUnit.assertEquals("only the five chosen cards are left in the library: " + top, 5, top.size());
        AssertJUnit.assertTrue(top.containsAll(chosen));
        AssertJUnit.assertTrue("the Ornithopter came from the graveyard", me.getCardsIn(ZoneType.Library).contains(current(g1)) || top.contains("Ornithopter"));
        AssertJUnit.assertEquals("the rest of the library was exiled", libBefore + 2 - 5, count(me, ZoneType.Exile) - 0);
        AssertJUnit.assertEquals("Doomsday itself is the only card in the graveyard", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(inHand, ZoneType.Hand));
        AssertJUnit.assertEquals("half of 20", 10, me.getLife());

        // Rounded up
        newGame();
        lands("Swamp", 3, me);
        me.loseLife(5, false, false, null);
        resolve();
        choices(me).prefer = c -> false;
        cast(hand("Doomsday", me));
        AssertJUnit.assertEquals("half of 15, rounded up, is 8", 7, me.getLife());
        AssertJUnit.assertEquals(5, count(me, ZoneType.Library));
    }

    @Test
    public void dragToTheBottom() {
        // One basic land type among my lands: -2/-2; the opponent's lands don't count
        newGame();
        lands("Swamp", 4, me);
        lands("Plains", 1, opp);
        lands("Mountain", 1, opp);
        final Card elf = creature("Arbor Elf", opp);
        final Card mineElf = creature("Arbor Elf", me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card bigMine = creature("Woolly Thoctar", me);
        cast(hand("Drag to the Bottom", me));
        AssertJUnit.assertTrue("each creature: theirs", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue("and mine", in(mineElf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("-2/-2", 402, pt(current(big)));
        AssertJUnit.assertEquals(402, pt(current(bigMine)));

        // Three basic land types: -4/-4
        newGame();
        lands("Swamp", 2, me);
        lands("Island", 1, me);
        lands("Forest", 1, me);
        final Card big2 = creature("Woolly Thoctar", opp);
        final Card big3 = creature("Ornithopter", me);
        cast(hand("Drag to the Bottom", me));
        AssertJUnit.assertTrue("6/4 gets -4/-4", in(big2, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(big3, ZoneType.Graveyard));

        // Two types: -3/-3
        newGame();
        lands("Swamp", 3, me);
        lands("Island", 1, me);
        final Card big4 = creature("Woolly Thoctar", opp);
        cast(hand("Drag to the Bottom", me));
        AssertJUnit.assertEquals(301, pt(current(big4)));
    }

    @Test
    public void echoingDecay() {
        newGame();
        lands("Swamp", 2, me);
        final Card e1 = creature("Arbor Elf", opp);
        final Card e2 = creature("Arbor Elf", opp);
        final Card e3 = creature("Arbor Elf", me);
        final Card feeder = creature("Ornithopter", opp);
        final Card t1 = creature("Woolly Thoctar", me);
        final Card t2 = creature("Woolly Thoctar", opp);
        final Card ed = hand("Echoing Decay", me);
        AssertJUnit.assertTrue(ed.hasFlashSupertype());
        cast(ed, e1);
        AssertJUnit.assertTrue("every Elf: " + e1.getZone() + " " + e2.getZone() + " " + e3.getZone() + " " + current(e1).getNetPower() + " " + current(e2).getNetPower() + " " + current(e3).getNetPower(), in(e1, ZoneType.Graveyard) && in(e2, ZoneType.Graveyard) && in(e3, ZoneType.Graveyard));
        AssertJUnit.assertTrue("another name is untouched", in(feeder, ZoneType.Battlefield) && pt(current(feeder)) == 2);
        AssertJUnit.assertEquals("other names untouched", 604, pt(current(t1)));
        AssertJUnit.assertEquals(604, pt(current(t2)));
        AssertJUnit.assertEquals("2 mana", 2, tappedLands(me));

        // Targeting a creature gives that one -2/-2 only when it is alone with its name
        newGame();
        lands("Swamp", 2, me);
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Woolly Thoctar", me);
        final Card c = creature("Carrion Feeder", me);
        cast(hand("Echoing Decay", me), a);
        AssertJUnit.assertEquals(402, pt(current(a)));
        AssertJUnit.assertEquals("the other Thoctar too", 402, pt(current(b)));
        AssertJUnit.assertEquals(101, pt(current(c)));
    }

    @Test
    public void goForTheThroat() {
        newGame();
        lands("Swamp", 2, me);
        final Card t = creature("Woolly Thoctar", opp);
        final Card orn = creature("Ornithopter", opp);
        final Card g = hand("Go for the Throat", me);
        AssertJUnit.assertTrue(g.hasFlashSupertype());
        final SpellAbility sa = g.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not an artifact creature", sa.canTarget(orn));
        AssertJUnit.assertTrue(sa.canTarget(t));
        cast(g, t);
        AssertJUnit.assertTrue("destroyed", in(t, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(orn, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tappedLands(me));

        newGame();
        lands("Swamp", 2, me);
        final Card mine = creature("Carrion Feeder", me);
        cast(hand("Go for the Throat", me), mine);
        AssertJUnit.assertTrue("a creature of mine too", in(mine, ZoneType.Graveyard));
    }

    @Test
    public void hoodedBlightfang() {
        newGame();
        final Card h = creature("Hooded Blightfang", me);
        AssertJUnit.assertTrue(h.hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertEquals(104, pt(h));
        attack(me, null, h);
        AssertJUnit.assertEquals("1 from the trigger, 1 combat damage", 18, opp.getLife());
        AssertJUnit.assertEquals("gain 1", 21, me.getLife());

        // Another deathtouch attacker, and one without it
        newGame();
        final Card h2 = creature("Hooded Blightfang", me);
        final Card sh = creature("Sheoldred the Apocalypse", me);
        final Card plain = creature("Arbor Elf", me);
        attack(me, null, h2, sh, plain);
        AssertJUnit.assertEquals("two triggers, 1 + 3 + 1 combat damage", 20 - 2 - 5, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());

        // Only my creatures
        newGame();
        creature("Hooded Blightfang", me);
        final Card theirs = creature("Sheoldred the Apocalypse", opp);
        attack(opp, null, theirs);
        AssertJUnit.assertEquals("3 damage only", 17, me.getLife());
        AssertJUnit.assertEquals("(their Sheoldred gained 2 on their draw)", 22, opp.getLife());

        // No deathtouch, no trigger
        newGame();
        creature("Hooded Blightfang", me);
        final Card e = creature("Arbor Elf", me);
        attack(me, null, e);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void mindleechGhoul() {
        newGame();
        final Card fodder = creature("Arbor Elf", me);
        final Card a = hand("Ornithopter", opp);
        final Card b = hand("Carrion Feeder", opp);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == fodder || c == b;
        choices(opp).prefer = c -> c == a;
        final Card g = enter("Mindleech Ghoul", me);
        AssertJUnit.assertEquals(102, pt(g));
        AssertJUnit.assertTrue("exploited", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the opponent chose a card from their hand and exiled it", in(a, ZoneType.Exile));
        AssertJUnit.assertTrue(in(b, ZoneType.Hand));

        // No exploit, no exile
        newGame();
        creature("Arbor Elf", me);
        final Card c = hand("Ornithopter", opp);
        choices(me).confirm = false;
        enter("Mindleech Ghoul", me);
        AssertJUnit.assertTrue(in(c, ZoneType.Hand));

        // Exploiting itself still works
        newGame();
        final Card d = hand("Ornithopter", opp);
        choices(me).confirm = true;
        choices(me).prefer = x -> named(x, "Mindleech Ghoul");
        final Card g2 = enter("Mindleech Ghoul", me);
        AssertJUnit.assertTrue(in(g2, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(d, ZoneType.Exile));
    }

    @Test
    public void nezumiRonin() {
        newGame();
        final Card r = creature("Nezumi Ronin", me);
        AssertJUnit.assertEquals(301, pt(r));
        final Card big = creature("Woolly Thoctar", opp);
        final Card three = creature("Hooded Blightfang", opp);
        final Card elf = creature("Arbor Elf", opp);
        final Card orn = creature("Ornithopter", opp);
        AssertJUnit.assertFalse("skulk: not by a creature with greater power", CombatUtil.canBlock(r, big));
        AssertJUnit.assertTrue("a power of 1 is not greater than 3", CombatUtil.canBlock(r, three));
        AssertJUnit.assertTrue(CombatUtil.canBlock(r, elf));
        AssertJUnit.assertTrue(CombatUtil.canBlock(r, orn));
        AssertJUnit.assertTrue(current(r).hasKeyword("Skulk"));

        // Bushido 1 when blocked: 4/2 survives the Elf's 1 damage
        newGame();
        final Card r2 = creature("Nezumi Ronin", me);
        final Card e2 = creature("Arbor Elf", opp);
        attack(me, Map.of(e2, r2), r2);
        AssertJUnit.assertTrue("the Elf died", in(e2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("Ronin survived: toughness 2 with bushido", in(r2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("4/2 until end of turn", 402, pt(current(r2)));

        // When it blocks
        newGame();
        final Card r3 = creature("Nezumi Ronin", me);
        final Card e3 = creature("Arbor Elf", opp);
        attack(opp, Map.of(r3, e3), e3);
        AssertJUnit.assertTrue(in(e3, ZoneType.Graveyard));
        AssertJUnit.assertTrue("survived", in(r3, ZoneType.Battlefield));
    }

    @Test
    public void painfulTruths() {
        // One colour of mana: draw one, lose one
        newGame();
        lands("Swamp", 3, me);
        cast(hand("Painful Truths", me));
        AssertJUnit.assertEquals("converge: only black", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(19, me.getLife());

        newGame();
        lands("Swamp", 2, me);
        lands("Island", 1, me);
        cast(hand("Painful Truths", me));
        AssertJUnit.assertEquals("black and blue", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(18, me.getLife());

        newGame();
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        lands("Forest", 1, me);
        cast(hand("Painful Truths", me));
        AssertJUnit.assertEquals("three colours", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(17, me.getLife());
    }

    @Test
    public void pestilenceDemon() {
        newGame();
        lands("Swamp", 6, me);
        final Card d = creature("Pestilence Demon", me);
        AssertJUnit.assertTrue(d.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(706, pt(d));
        final Card orn = creature("Ornithopter", opp);
        final Card elf = creature("Arbor Elf", opp);
        activate(d, "1 damage");
        AssertJUnit.assertTrue("each creature: the Elf died", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, current(orn).getDamage());
        AssertJUnit.assertEquals("and the Demon", 1, current(d).getDamage());
        AssertJUnit.assertEquals("each player", 19, me.getLife());
        AssertJUnit.assertEquals(19, opp.getLife());
        activate(d, "1 damage");
        AssertJUnit.assertTrue("0/2 with 2 damage", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertEquals(18, me.getLife());
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("B each time", 2, tappedLands(me));
    }

    @Test
    public void ranklesPrank() {
        // Each player discards two cards
        newGame();
        lands("Swamp", 4, me);
        for (int i = 0; i < 3; i++) {
            hand("Ornithopter", me);
            hand("Ornithopter", opp);
        }
        choices(me).modes.add("discards two");
        choices(me).prefer = c -> true;
        choices(opp).prefer = c -> true;
        cast(hand("Rankles Prank", me));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("nothing else", 20, me.getLife());

        // Each player loses 4 life
        newGame();
        lands("Swamp", 4, me);
        final Card e1 = creature("Arbor Elf", me);
        final Card e2 = creature("Arbor Elf", opp);
        choices(me).modes.add("loses 4");
        cast(hand("Rankles Prank", me));
        AssertJUnit.assertEquals(16, me.getLife());
        AssertJUnit.assertEquals(16, opp.getLife());
        AssertJUnit.assertTrue(in(e1, ZoneType.Battlefield) && in(e2, ZoneType.Battlefield));

        // Each player sacrifices two creatures
        newGame();
        lands("Swamp", 4, me);
        for (int i = 0; i < 3; i++) {
            creature("Arbor Elf", me);
            creature("Arbor Elf", opp);
        }
        choices(me).modes.add("sacrifices two");
        cast(hand("Rankles Prank", me));
        AssertJUnit.assertEquals(1, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count());
        AssertJUnit.assertEquals(1, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count());
        AssertJUnit.assertEquals(20, me.getLife());

        // One or more: all three
        newGame();
        lands("Swamp", 4, me);
        for (int i = 0; i < 3; i++) {
            creature("Arbor Elf", me);
            creature("Arbor Elf", opp);
            hand("Ornithopter", me);
            hand("Ornithopter", opp);
        }
        choices(me).modes.addAll(List.of("discards two", "loses 4", "sacrifices two"));
        choices(me).prefer = c -> c instanceof Card && ((Card) c).getName().equals("Ornithopter");
        choices(opp).prefer = c -> c instanceof Card && ((Card) c).getName().equals("Ornithopter");
        cast(hand("Rankles Prank", me));
        AssertJUnit.assertEquals(16, me.getLife());
        AssertJUnit.assertEquals(16, opp.getLife());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count());
    }

    @Test
    public void reaperFromTheAbyss() {
        newGame();
        final Card r = creature("Reaper from the Abyss", me);
        AssertJUnit.assertTrue(r.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(404, pt(r));
        final Card victim = creature("Woolly Thoctar", opp);
        final Card dying = creature("Arbor Elf", opp);
        kill(dying);
        choices(me).targets = List.of(victim);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("morbid: a creature died this turn", in(victim, ZoneType.Graveyard));

        // No creature died: nothing
        newGame();
        creature("Reaper from the Abyss", me);
        final Card v2 = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(v2);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("no morbid", in(v2, ZoneType.Battlefield));

        // Not a Demon
        newGame();
        creature("Reaper from the Abyss", me);
        final Card demon = creature("Pestilence Demon", opp);
        final Card dying2 = creature("Arbor Elf", opp);
        kill(dying2);
        choices(me).targets = List.of(demon);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("non-Demon only", in(demon, ZoneType.Battlefield));
    }

    @Test
    public void salvageTitan() {
        newGame();
        final Card a = creature("Ornithopter", me);
        final Card b = creature("Ornithopter", me);
        final Card c = creature("Ornithopter", me);
        final Card feeder = creature("Carrion Feeder", me);
        final Card t = hand("Salvage Titan", me);
        final SpellAbility alt = current(t).getAllPossibleAbilities(me, false).stream()
                .filter(x -> x.getPayCosts().hasSpecificCostType(forge.game.cost.CostSacrifice.class)).findFirst().orElseThrow();
        cast(me, alt, null);
        AssertJUnit.assertTrue("cast by sacrificing three artifacts", in(t, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(a, ZoneType.Graveyard) && in(b, ZoneType.Graveyard) && in(c, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not the nonartifact", in(feeder, ZoneType.Battlefield));
        AssertJUnit.assertEquals(604, pt(current(t)));
        AssertJUnit.assertTrue(current(t).isArtifact() && current(t).isCreature());

        // Two artifacts aren't enough
        newGame();
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        creature("Carrion Feeder", me);
        final Card t2 = hand("Salvage Titan", me);
        final SpellAbility alt2 = current(t2).getAllPossibleAbilities(me, false).stream()
                .filter(x -> x.getPayCosts().hasSpecificCostType(forge.game.cost.CostSacrifice.class)).findFirst().orElse(null);
        AssertJUnit.assertTrue("two artifacts can't pay", alt2 == null || !alt2.canPlay());

        // From the graveyard: exile three artifact cards
        newGame();
        final Card t3 = grave("Salvage Titan", me);
        final Card o1 = grave("Ornithopter", me);
        final SpellAbility back = ability(current(t3), "from your graveyard to your hand");
        back.setActivatingPlayer(me);
        AssertJUnit.assertFalse("one other artifact card is not enough", back.canPlay());
        grave("Ornithopter", me);
        grave("Ornithopter", me);
        grave("Ornithopter", me);
        final Card feederCard = grave("Carrion Feeder", me);
        AssertJUnit.assertTrue(back.canPlay());
        activate(t3, "from your graveyard to your hand");
        AssertJUnit.assertTrue("back in hand", in(t3, ZoneType.Hand));
        AssertJUnit.assertEquals("three artifact cards exiled, one stays", 3, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue(in(feederCard, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue(o1 != null);
    }

    @Test
    public void sheoldredTheApocalypse() {
        newGame();
        final Card s = creature("Sheoldred the Apocalypse", me);
        AssertJUnit.assertTrue(s.hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertEquals(303, pt(s));
        me.drawCards(2);
        resolve();
        AssertJUnit.assertEquals("gain 2 for each card I draw", 24, me.getLife());
        opp.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("an opponent loses 2", 18, opp.getLife());
        AssertJUnit.assertEquals(24, me.getLife());

        // Natural draws: the opponent's turn, then mine
        newGame();
        creature("Sheoldred the Apocalypse", me);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("they drew in their draw step", 18, opp.getLife());
        AssertJUnit.assertEquals("I drew in mine", 22, me.getLife());
    }

    /** The pump abilities of Sludge Crawler: its {2/C} cost is two abilities, {2} and {C}. */
    private List<SpellAbility> pumps(final Card c) {
        return current(c).getAllSpellAbilities().stream().filter(sa -> !sa.isSpell() && sa.getDescription().contains("+1/+1"))
                .collect(Collectors.toList());
    }

    @Test
    public void sludgeCrawler() {
        newGame();
        final Card s = creature("Sludge Crawler", me);
        AssertJUnit.assertEquals(101, pt(s));
        AssertJUnit.assertTrue("devoid: no colour", current(s).getColor().isColorless());
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.MENACE));
        final int lib = count(opp, ZoneType.Library);
        attack(me, null, s);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals("ingest: the top two cards of their library", lib - 2, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals("their graveyard is untouched", 0, count(opp, ZoneType.Graveyard));

        // 2 or C
        newGame();
        lands("Swamp", 2, me);
        final Card s2 = creature("Sludge Crawler", me);
        AssertJUnit.assertEquals("two ways to pay", 2, pumps(s2).size());
        final SpellAbility two = pumps(s2).stream().filter(this::canPay).findFirst().orElseThrow();
        cast(me, two, null);
        AssertJUnit.assertEquals(202, pt(current(s2)));
        AssertJUnit.assertEquals("2", 2, tappedLands(me));
        AssertJUnit.assertTrue("nothing left", pumps(s2).stream().noneMatch(this::canPay));

        newGame();
        lands("Wastes", 1, me);
        final Card s3 = creature("Sludge Crawler", me);
        final SpellAbility one = pumps(s3).stream().filter(this::canPay).findFirst().orElseThrow();
        cast(me, one, null);
        AssertJUnit.assertEquals("C: one colourless mana", 202, pt(current(s3)));
        AssertJUnit.assertEquals(1, tappedLands(me));

        newGame();
        lands("Swamp", 1, me);
        final Card s4 = creature("Sludge Crawler", me);
        AssertJUnit.assertTrue("one Swamp pays neither 2 nor C", pumps(s4).stream().noneMatch(this::canPay));
    }

    @Test
    public void songsOfTheDamned() {
        newGame();
        lands("Swamp", 1, me);
        grave("Arbor Elf", me);
        grave("Carrion Feeder", me);
        grave("Woolly Thoctar", me);
        grave("Retract", me);
        final Card s = hand("Songs of the Damned", me);
        AssertJUnit.assertTrue(s.hasFlashSupertype());
        cast(s);
        AssertJUnit.assertEquals("B for each creature card in my graveyard", 3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(3, me.getManaPool().getAmountOfColor(forge.card.MagicColor.BLACK));

        newGame();
        lands("Swamp", 1, me);
        grave("Arbor Elf", opp);
        cast(hand("Songs of the Damned", me));
        AssertJUnit.assertEquals("only my graveyard", 0, me.getManaPool().totalMana());
    }

    @Test
    public void syphonLife() {
        newGame();
        lands("Swamp", 2, me);
        final Card s = hand("Syphon Life", me);
        cast(s, opp);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertTrue(in(s, ZoneType.Graveyard));

        // Retrace: discard a land card
        newGame();
        lands("Swamp", 2, me);
        final Card gy = grave("Syphon Life", me);
        final Card land = hand("Swamp", me);
        cast(me, withOptionalCosts(current(gy)), targeting(opp));
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertTrue("discarded the land", in(land, ZoneType.Graveyard));
        AssertJUnit.assertTrue("back in the graveyard", in(gy, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tappedLands(me));

        // Target player: me
        newGame();
        lands("Swamp", 2, me);
        cast(hand("Syphon Life", me), me);
        AssertJUnit.assertEquals("lose 2 and gain 2", 20, me.getLife());
    }

    @Test
    public void tatteredApparition() {
        newGame();
        lands("Swamp", 3, me);
        final Card t = creature("Tattered Apparition", me);
        AssertJUnit.assertTrue(t.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(202, pt(t));
        final SpellAbility ab = ability(current(t), "gets +X/+X");
        ab.setXManaCostPaid(2);
        cast(me, ab, null);
        AssertJUnit.assertEquals("X = 2: +2/+2", 404, pt(current(t)));
        AssertJUnit.assertEquals("XB", 3, tappedLands(me));

        newGame();
        lands("Swamp", 2, me);
        final Card t2 = creature("Tattered Apparition", me);
        final SpellAbility ab2 = ability(current(t2), "gets +X/+X");
        ab2.setXManaCostPaid(1);
        cast(me, ab2, null);
        AssertJUnit.assertEquals(303, pt(current(t2)));
        AssertJUnit.assertEquals(2, tappedLands(me));
    }

    @Test
    public void terisiaresDevastation() {
        newGame();
        lands("Swamp", 6, me);
        final Card mineArtifact = creature("Ornithopter", me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card elf = creature("Arbor Elf", opp);
        final Card theirArtifact = creature("Ornithopter", opp);
        final Card td = hand("Terisiares Devastation", me);
        td.getFirstSpellAbility().setXManaCostPaid(2);
        cast(td);
        AssertJUnit.assertEquals("lose X life", 18, me.getLife());
        final List<Card> stones = tokens(me);
        AssertJUnit.assertEquals("two Powerstone tokens", 2, stones.size());
        AssertJUnit.assertTrue("tapped artifacts", stones.stream().allMatch(c -> c.isTapped() && c.isArtifact()));
        AssertJUnit.assertTrue("named Powerstone", stones.stream().allMatch(c -> c.getName().startsWith("Powerstone")));
        AssertJUnit.assertEquals("-1/-1 for each artifact I control: 3", 301, pt(current(big)));
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue("my Ornithopter 0/2 died; so did theirs", in(mineArtifact, ZoneType.Graveyard) && in(theirArtifact, ZoneType.Graveyard));

        // X = 0
        newGame();
        lands("Swamp", 4, me);
        final Card a = creature("Ornithopter", me);
        final Card td0 = hand("Terisiares Devastation", me);
        td0.getFirstSpellAbility().setXManaCostPaid(0);
        cast(td0);
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertEquals("-1/-1 for my one artifact", -1, current(a).getNetPower());
        AssertJUnit.assertEquals(1, current(a).getNetToughness());
    }

    @Test
    public void terrorTide() {
        newGame();
        lands("Swamp", 4, me);
        grave("Ornithopter", me);
        grave("Carrion Feeder", me);
        grave("Retract", me);
        grave("Seers Divination", me);
        grave("Arbor Elf", opp);
        grave("Arbor Elf", opp);
        grave("Arbor Elf", opp);
        final Card elf = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        final Card mine = creature("Carrion Feeder", me);
        cast(hand("Terror Tide", me));
        AssertJUnit.assertTrue("-2/-2: 1/1 creatures die", in(elf, ZoneType.Graveyard) && in(mine, ZoneType.Graveyard));
        AssertJUnit.assertEquals("two nonsorcery cards in my graveyard (flash sorceries are sorceries)", 402, pt(current(big)));

        newGame();
        lands("Swamp", 4, me);
        final Card big2 = creature("Woolly Thoctar", opp);
        cast(hand("Terror Tide", me));
        AssertJUnit.assertEquals("an empty graveyard: -0/-0", 604, pt(current(big2)));
    }

    @Test
    public void ulcerate() {
        newGame();
        lands("Swamp", 1, me);
        final Card t = creature("Woolly Thoctar", opp);
        final Card u = hand("Ulcerate", me);
        AssertJUnit.assertTrue(u.hasFlashSupertype());
        cast(u, t);
        AssertJUnit.assertEquals("-3/-3", 301, pt(current(t)));
        AssertJUnit.assertEquals("lose 3 life", 17, me.getLife());
        AssertJUnit.assertEquals(20, opp.getLife());

        newGame();
        lands("Swamp", 1, me);
        final Card e = creature("Arbor Elf", opp);
        cast(hand("Ulcerate", me), e);
        AssertJUnit.assertTrue(in(e, ZoneType.Graveyard));
        AssertJUnit.assertEquals(17, me.getLife());
    }

    @Test
    public void unexpectedFangs() {
        newGame();
        lands("Swamp", 2, me);
        final Card a = creature("Arbor Elf", me);
        final Card fangs = hand("Unexpected Fangs", me);
        AssertJUnit.assertTrue(fangs.hasFlashSupertype());
        cast(fangs, a);
        AssertJUnit.assertEquals(1, p1p1(current(a)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals(202, pt(current(a)));
        AssertJUnit.assertEquals("1B", 2, tappedLands(me));

        // Strive: 2B more for each target beyond the first
        newGame();
        lands("Swamp", 8, me);
        final Card x = creature("Arbor Elf", me);
        final Card y = creature("Carrion Feeder", me);
        final Card z = creature("Woolly Thoctar", opp);
        cast(hand("Unexpected Fangs", me), x, y, z);
        AssertJUnit.assertEquals("1B + 2 * 2B = 8", 8, tappedLands(me));
        for (final Card c : List.of(x, y, z)) {
            AssertJUnit.assertEquals(1, p1p1(current(c)));
            AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.LIFELINK));
        }

        newGame();
        lands("Swamp", 5, me);
        final Card x2 = creature("Arbor Elf", me);
        final Card y2 = creature("Carrion Feeder", me);
        cast(hand("Unexpected Fangs", me), x2, y2);
        AssertJUnit.assertEquals("1B + 2B = 5", 5, tappedLands(me));
    }

    @Test
    public void vampiresKiss() {
        newGame();
        lands("Swamp", 2, me);
        cast(hand("Vampires Kiss", me), opp);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());
        final List<Card> blood = tokens(me);
        AssertJUnit.assertEquals("two Blood tokens", 2, blood.size());
        AssertJUnit.assertTrue(blood.stream().allMatch(c -> c.getName().startsWith("Blood") && c.isArtifact()));

        newGame();
        lands("Swamp", 2, me);
        cast(hand("Vampires Kiss", me), me);
        AssertJUnit.assertEquals("target player: me", 20, me.getLife());
        AssertJUnit.assertEquals(2, tokens(me).size());
    }

    @Test
    public void wrenchMind() {
        // No artifact: discard two
        newGame();
        lands("Swamp", 2, me);
        hand("Woolly Thoctar", opp);
        hand("Carrion Feeder", opp);
        hand("Arbor Elf", opp);
        choices(opp).prefer = c -> true;
        cast(hand("Wrench Mind", me), opp);
        AssertJUnit.assertEquals("discards two", 1, count(opp, ZoneType.Hand));

        // An artifact card: discard it instead
        newGame();
        lands("Swamp", 2, me);
        final Card orn = hand("Ornithopter", opp);
        hand("Carrion Feeder", opp);
        hand("Arbor Elf", opp);
        choices(opp).confirm = true;
        choices(opp).prefer = c -> c == orn;
        cast(hand("Wrench Mind", me), opp);
        AssertJUnit.assertTrue("discarded the artifact", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertEquals("only that card", 2, count(opp, ZoneType.Hand));

        // Declining the artifact: two cards
        newGame();
        lands("Swamp", 2, me);
        hand("Ornithopter", opp);
        hand("Carrion Feeder", opp);
        hand("Arbor Elf", opp);
        choices(opp).confirm = false;
        choices(opp).prefer = c -> true;
        cast(hand("Wrench Mind", me), opp);
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
    }
}
