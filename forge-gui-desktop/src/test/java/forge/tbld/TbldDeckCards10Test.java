package forge.tbld;

import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.card.CounterType;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Placeholder cards that the old decklists use most, tenth batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards10Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Ajani Bane of Tyrants",
            "Axe of the Rime",
            "Beelzus Plaguetouched Maestro",
            "Bitterwhelk",
            "Brine Kelpie",
            "Curse-Blood Morrigan",
            "Garruk Savage Hunter",
            "Gilt-Leaf Curator",
            "Hateful Monolith",
            "Haunted Woodland",
            "Homesteader Tarantula",
            "Ilsun Keep Bonedragon",
            "Labast Empire Baron",
            "Liliana Master of the Veil",
            "Magus of the Stacks",
            "Mardu Ascendancy",
            "Mox Tantalite",
            "Myr Reprocessors",
            "Myr Servitor",
            "Nyx Channeler",
            "Oona Mother of all Fae",
            "Patience Charm",
            "Plaguepiercer",
            "Porous Aquifer",
            "Prairie Lodge",
            "Precarious Mineshaft",
            "Public Outburst",
            "Queen of the Hive",
            "Rageboiler of Mogis",
            "Rakdoss Return",
            "Ramari Thug",
            "Rubblebelt Runner",
            "Sandsteppe Citadel",
            "Scumshop Goon",
            "Sharuum the Hegemon",
            "Shockmaw Scourge",
            "Simic Growth Chamber",
            "Swarm Sluiceway",
            "Titanfall",
            "Triton Meddler",
            "Urban Planning",
            "Vernadi Caryatid",
            "Viziers Honor Guard",
            "Wartorn Field",
            "Wheeling Whispers",
            "Whirlportal Mage",
            "Wilted Lotus");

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

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private int pool(final Player p, final int color) {
        return p.getManaPool().getAmountOfColor((byte) color);
    }

    private int poolTotal(final Player p) {
        return p.getManaPool().totalMana();
    }

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private final Set<Integer> resolved = new HashSet<>();

    @Override
    protected void newGame() {
        super.newGame();
        resolved.clear();
        game.subscribeToEvents(this);
    }

    @com.google.common.eventbus.Subscribe
    public void onResolved(final forge.game.event.GameEventSpellResolved e) {
        if (e.spell().getHostCard() != null) {
            resolved.add(e.spell().getHostCard().getId());
        }
    }

    private boolean countered(final SpellAbility spell) {
        return in(spell.getHostCard(), ZoneType.Graveyard) && !resolved.contains(spell.getHostCard().getId());
    }

    private boolean canCast(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(current(spell), p);
    }

    private boolean canPay(final SpellAbility sa) {
        final Player p = sa.getActivatingPlayer() != null ? sa.getActivatingPlayer()
                : (sa.getHostCard().getController() == null ? me : sa.getHostCard().getController());
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    /** The opponent counters the spell on top of the stack with a Deprive (three Islands for it). */
    private void deprive(final SpellAbility target) {
        lands("Island", 3, opp);
        put(opp, hand("Deprive", opp).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        resolve();
    }

    private SpellAbility stifle(final SpellAbility ability) {
        lands("Island", 2, opp);
        return put(opp, hand("Stifle", opp).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
    }

    private int scried;

    private void listenForScry() {
        scried = 0;
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onScry(final forge.game.event.GameEventScry e) {
                scried += e.toTop() + e.toBottom();
            }
        });
    }

    // ---- tests ----------------------------------------------------------------------------------------------

    @Test
    public void ajaniBaneOfTyrants() {
        newGame();
        final Card a = creature("Ajani Bane of Tyrants", me);
        AssertJUnit.assertEquals(102, pt(current(a)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.DOUBLE_STRIKE));
        attack(me, null, a);
        AssertJUnit.assertEquals("equal life: nothing", 0, p1p1(current(a)));
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());

        newGame();
        me.setLife(25, null);
        final Card b = creature("Ajani Bane of Tyrants", me);
        attack(me, null, b);
        AssertJUnit.assertEquals("higher life: nothing", 0, p1p1(current(b)));
        AssertJUnit.assertEquals(25, me.getLife());

        newGame();
        me.setLife(10, null);
        final Card c = creature("Ajani Bane of Tyrants", me);
        attack(me, null, c);
        AssertJUnit.assertEquals("lower life: counter", 1, p1p1(current(c)));
        AssertJUnit.assertEquals("gained 2", 12, me.getLife());
        AssertJUnit.assertEquals("double strike with the counter: 2 + 2", 16, opp.getLife());
    }

    @Test
    public void axeOfTheRime() {
        newGame();
        lands("Forest", 3, me);
        final List<Card> theirLands = lands("Swamp", 3, opp);
        final Card axe = enter("Axe of the Rime", me);
        final Card c = creature("Ornithopter", me);
        activate(axe, "Equip", c);
        AssertJUnit.assertEquals(204, pt(current(c)));
        theirLands.get(0).setTapped(true);
        theirLands.get(1).setTapped(true);
        theirLands.get(2).setTapped(true);
        choices(me).targets = List.of(theirLands.get(0), theirLands.get(1));
        attack(me, null, c);
        AssertJUnit.assertEquals("2 combat damage", 18, opp.getLife());
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("stays tapped", current(theirLands.get(0)).isTapped());
        AssertJUnit.assertTrue("stays tapped", current(theirLands.get(1)).isTapped());
        AssertJUnit.assertFalse("the third untaps", current(theirLands.get(2)).isTapped());

        // an unequipped creature draws nothing
        newGame();
        final Card axe2 = enter("Axe of the Rime", me);
        final Card plain = creature("Arbor Elf", me);
        attack(me, null, plain);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
        AssertJUnit.assertNotNull(axe2);
    }

    @Test
    public void beelzusPlaguetouchedMaestro() {
        newGame();
        lands("Swamp", 1, me);
        final Card b = creature("Beelzus Plaguetouched Maestro", me);
        final Card z = addToken("b_2_2_zombie_decayed", me);
        resolve();
        AssertJUnit.assertTrue("Zombie has deathtouch", current(z).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertFalse("Beelzus is no Zombie", current(b).hasKeyword(Keyword.DEATHTOUCH));
        final Card oz = addToken("b_2_2_zombie_decayed", opp);
        resolve();
        AssertJUnit.assertFalse("only mine", current(oz).hasKeyword(Keyword.DEATHTOUCH));

        // a non-Zombie dies, I pay B
        final Card elf = creature("Arbor Elf", me);
        choices(me).payUnless = true;
        kill(elf);
        AssertJUnit.assertEquals("a new Zombie", 2, tokens(me).stream().filter(t -> t.getName().equals("Zombie Token")).count());
        AssertJUnit.assertEquals("paid B", 1, tapped(me));

        // a Zombie dying does nothing
        newGame();
        lands("Swamp", 1, me);
        creature("Beelzus Plaguetouched Maestro", me);
        final Card z2 = addToken("b_2_2_zombie_decayed", me);
        resolve();
        choices(me).payUnless = true;
        kill(z2);
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertEquals(0, tapped(me));

        // not paying
        newGame();
        lands("Swamp", 1, me);
        creature("Beelzus Plaguetouched Maestro", me);
        final Card e2 = creature("Arbor Elf", me);
        choices(me).payUnless = false;
        kill(e2);
        AssertJUnit.assertEquals("declined", 0, tokens(me).size());
        AssertJUnit.assertEquals(0, tapped(me));

        // an opponent's creature too
        newGame();
        lands("Swamp", 1, me);
        creature("Beelzus Plaguetouched Maestro", me);
        final Card e3 = creature("Arbor Elf", opp);
        choices(me).payUnless = true;
        kill(e3);
        AssertJUnit.assertEquals(1, tokens(me).size());
    }

    @Test
    public void bitterwhelk() {
        newGame();
        lands("Swamp", 4, me);
        for (int i = 0; i < 3; i++) {
            hand("Woolly Thoctar", opp);
        }
        choices(me).targets = List.of(opp);
        cast(hand("Bitterwhelk", me));
        final Card w = first(me, ZoneType.Battlefield, "Bitterwhelk");
        AssertJUnit.assertNotNull(w);
        AssertJUnit.assertEquals(103, pt(current(w)));
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertEquals(4, tapped(me));
        AssertJUnit.assertEquals(3, count(opp, ZoneType.Hand));
        kill(w);
        AssertJUnit.assertEquals("two discarded", 1, count(opp, ZoneType.Hand));

        // evoke
        newGame();
        lands("Swamp", 3, me);
        for (int i = 0; i < 3; i++) {
            hand("Woolly Thoctar", opp);
        }
        choices(me).targets = List.of(opp);
        final Card c = hand("Bitterwhelk", me);
        cast(me, alternative(c, SpellAbility::isEvoke), null);
        AssertJUnit.assertEquals("evoke cost 2B", 3, tapped(me));
        AssertJUnit.assertTrue("sacrificed", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("leaves-play trigger", 1, count(opp, ZoneType.Hand));
    }

    @Test
    public void brineKelpie() {
        newGame();
        final Card k = creature("Brine Kelpie", me);
        AssertJUnit.assertEquals(101, pt(current(k)));
        AssertJUnit.assertTrue(k.hasFlashSupertype() || current(k).hasFlashSupertype());
        // ward 4: the opponent can't pay
        lands("Forest", 1, opp);
        final SpellAbility sa = oppCasts("Giant Growth", k);
        choices(opp).payUnless = false;
        resolve();
        AssertJUnit.assertTrue("countered", countered(sa));
        AssertJUnit.assertEquals(101, pt(current(k)));

        // ward 4 paid
        newGame();
        final Card k2 = creature("Brine Kelpie", me);
        lands("Forest", 5, opp);
        choices(opp).payUnless = true;
        final SpellAbility sa2 = oppCasts("Giant Growth", k2);
        resolve();
        AssertJUnit.assertFalse(countered(sa2));
        AssertJUnit.assertEquals(404, pt(current(k2)));
        AssertJUnit.assertEquals("paid 4 ward and 1 for the spell", 5, tapped(opp));

        // attack: target creature can't be blocked
        newGame();
        final Card k3 = creature("Brine Kelpie", me);
        final Card elf = creature("Arbor Elf", me);
        final Card blocker = creature("Ornithopter", opp);
        choices(me).targets = List.of(elf);
        choices(me).attackers = List.of(k3, elf);
        playUntil(me, PhaseType.COMBAT_DECLARE_ATTACKERS);
        AssertJUnit.assertFalse("the target can't be blocked", forge.game.combat.CombatUtil.canBlock(current(elf), current(blocker)));
        AssertJUnit.assertTrue("the Kelpie can", forge.game.combat.CombatUtil.canBlock(current(k3), current(blocker)));
    }

    @Test
    public void curseBloodMorrigan() {
        newGame();
        final Card m = creature("Curse-Blood Morrigan", me);
        AssertJUnit.assertEquals(202, pt(current(m)));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertTrue(current(m).getType().isLegendary());
        kill(creature("Arbor Elf", opp));
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());
        kill(creature("Arbor Elf", me));
        AssertJUnit.assertEquals("my own creature: nothing", 18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());
    }

    @Test
    public void garrukSavageHunter() {
        newGame();
        lands("Forest", 4, me);
        final Card g = creature("Garruk Savage Hunter", me);
        AssertJUnit.assertEquals(404, pt(current(g)));
        choices(me).payUnless = true;
        choices(me).modes.add("Beast");
        attack(me, null, g);
        AssertJUnit.assertEquals("paid 3G", 4, tapped(me));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card beast = tokens(me).get(0);
        AssertJUnit.assertEquals(303, pt(current(beast)));
        AssertJUnit.assertEquals("Garruk 4 + Beast 3", 13, opp.getLife());

        newGame();
        lands("Forest", 4, me);
        final Card g2 = creature("Garruk Savage Hunter", me);
        final Card big = hand("Woolly Thoctar", me);
        choices(me).payUnless = true;
        choices(me).modes.add("creature card from your hand");
        attack(me, null, g2);
        AssertJUnit.assertTrue("put into play", in(big, ZoneType.Battlefield));
        AssertJUnit.assertTrue("tapped", current(big).isTapped());
        AssertJUnit.assertEquals("Garruk 4 + Thoctar 6", 10, opp.getLife());
        AssertJUnit.assertEquals(0, tokens(me).size());

        newGame();
        lands("Forest", 4, me);
        final Card g3 = creature("Garruk Savage Hunter", me);
        choices(me).payUnless = false;
        attack(me, null, g3);
        AssertJUnit.assertEquals("not paid", 0, tapped(me));
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertEquals(16, opp.getLife());
    }

    @Test
    public void giltLeafCurator() {
        newGame();
        final Card c = creature("Gilt-Leaf Curator", me);
        mana(current(c), "Add");
        AssertJUnit.assertEquals(1, poolTotal(me));
        AssertJUnit.assertEquals("colorless", 1, pool(me, (byte) forge.card.mana.ManaAtom.COLORLESS));
        AssertJUnit.assertTrue(c.isTapped());

        newGame();
        lands("Forest", 4, me);
        final Card d = creature("Gilt-Leaf Curator", me);
        activate(d, "Create two");
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertEquals(303 - 202, pt(current(tokens(me).get(0))));
        AssertJUnit.assertEquals("sacrificed a land", 3, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertTrue(current(d).isTapped());
    }

    @Test
    public void hatefulMonolith() {
        newGame();
        final Card m = enter("Hateful Monolith", me);
        AssertJUnit.assertTrue("enters tapped", current(m).isTapped());
        final Card o = creature("Ornithopter", me);
        final Card theirs = creature("Ornithopter", opp);
        AssertJUnit.assertEquals("entered this turn", 102, pt(current(o)));
        AssertJUnit.assertEquals("not for the opponent", 2, current(theirs).getNetToughness());
        AssertJUnit.assertEquals(0, current(theirs).getNetPower());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("entered earlier", 2, current(o).getNetToughness());
        AssertJUnit.assertEquals(0, current(o).getNetPower());
        final Card o2 = creature("Ornithopter", me);
        AssertJUnit.assertEquals("a new one", 1, current(o2).getNetPower());
        AssertJUnit.assertEquals(0, current(o).getNetPower());
        untapAll(me);
        mana(current(m), "Add");
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.MagicColor.RED));
    }

    @Test
    public void hauntedWoodland() {
        newGame();
        hand("Woolly Thoctar", me);
        hand("Arbor Elf", me);
        hand("Woolly Thoctar", opp);
        hand("Arbor Elf", opp);
        final Card w = enter("Haunted Woodland", me);
        AssertJUnit.assertTrue("enters tapped", current(w).isTapped());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Exile));
        untapAll(me);
        mana(current(w), "Add");
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.MagicColor.GREEN));
    }

    @Test
    public void homesteaderTarantula() {
        newGame();
        lands("Forest", 3, me);
        final Card t = enter("Homesteader Tarantula", me);
        AssertJUnit.assertEquals(404, pt(current(t)));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.REACH));
        AssertJUnit.assertEquals("sacrificed a land", 2, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));

        newGame();
        final Card g = grave("Homesteader Tarantula", me);
        grave("Forest", me);
        grave("Forest", me);
        grave("Woolly Thoctar", me);
        activate(g, "Return");
        AssertJUnit.assertTrue("back in hand", in(g, ZoneType.Hand));
        AssertJUnit.assertEquals("two lands exiled", 2, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("the creature stays", 1, count(me, ZoneType.Graveyard));
    }

    @Test
    public void ilsunKeepBonedragon() {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Mountain", 2, me);
        final SpellAbility sa = put(me, hand("Ilsun Keep Bonedragon", me).getFirstSpellAbility(), null);
        deprive(sa);
        AssertJUnit.assertFalse("can't be countered", countered(sa));
        resolve();
        final Card d = first(me, ZoneType.Battlefield, "Ilsun Keep Bonedragon");
        AssertJUnit.assertNotNull(d);
        AssertJUnit.assertEquals(606, pt(current(d)));
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.HEXPROOF));

        // sorcery spells add a counter, other spells don't
        newGame();
        lands("Island", 3, me);
        lands("Forest", 1, me);
        final Card e = enter("Ilsun Keep Bonedragon", me);
        AssertJUnit.assertEquals(6, p1p1(current(e)));
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertEquals("creature spell: nothing", 6, p1p1(current(e)));
        choices(me).targets = List.of(opp);
        cast(hand("Mindmelt", me), opp);
        AssertJUnit.assertEquals("sorcery spell", 7, p1p1(current(e)));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("two removed at my upkeep", 5, p1p1(current(e)));
    }

    @Test
    public void labastEmpireBaron() {
        // the opponent casts a nonwhite spell and doesn't pay: I draw
        newGame();
        lands("Island", 1, opp);
        creature("Labast Empire Baron", me);
        choices(opp).payUnless = false;
        choices(opp).targets = List.of(me);
        oppCasts("Mindmelt", me);
        resolve();
        AssertJUnit.assertEquals("I drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));

        // they pay 1
        newGame();
        lands("Island", 4, opp);
        creature("Labast Empire Baron", me);
        choices(opp).payUnless = true;
        oppCasts("Mindmelt", me);
        resolve();
        AssertJUnit.assertEquals("paid: no draw", 0, count(me, ZoneType.Hand));

        // my own nonwhite spell, not paid: each other player draws
        newGame();
        lands("Island", 3, me);
        creature("Labast Empire Baron", me);
        choices(me).payUnless = false;
        cast(hand("Mindmelt", me), opp);
        AssertJUnit.assertEquals("the opponent drew", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("I didn't", 0, count(me, ZoneType.Hand));

        // a white spell does nothing
        newGame();
        lands("Plains", 3, me);
        creature("Labast Empire Baron", me);
        choices(me).payUnless = false;
        cast(hand("Ministrant of Obligation", me));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));

        // second card each turn: a Treasure
        newGame();
        creature("Labast Empire Baron", me);
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("first draw", 0, tokens(me).size());
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("second draw", 1, tokens(me).size());
        AssertJUnit.assertEquals("Treasure Token", tokens(me).get(0).getName());
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("third draw", 1, tokens(me).size());
        newGame();
        creature("Labast Empire Baron", me);
        opp.drawCards(2);
        resolve();
        AssertJUnit.assertEquals("the opponent's draws", 0, tokens(me).size());
    }

    @Test
    public void lilianaMasterOfTheVeil() {
        newGame();
        final Card l = enter("Liliana Master of the Veil", me);
        AssertJUnit.assertEquals(301, pt(current(l)));
        AssertJUnit.assertEquals("a Zombie when she enters", 1, tokens(me).size());
        AssertJUnit.assertEquals(202, pt(current(tokens(me).get(0))));
        AssertJUnit.assertTrue(current(tokens(me).get(0)).hasKeyword(Keyword.DECAYED));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("and one at my upkeep", 2, tokens(me).size());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("not at their upkeep", 2, tokens(me).size());

        // ward: discard a card
        newGame();
        final Card l2 = creature("Liliana Master of the Veil", me);
        lands("Forest", 1, opp);
        hand("Woolly Thoctar", opp);
        choices(opp).payUnless = false;
        final SpellAbility sa = oppCasts("Giant Growth", l2);
        resolve();
        AssertJUnit.assertTrue("countered", countered(sa));
        AssertJUnit.assertEquals(301, pt(current(l2)));

        newGame();
        final Card l3 = creature("Liliana Master of the Veil", me);
        lands("Forest", 1, opp);
        hand("Woolly Thoctar", opp);
        choices(opp).payUnless = true;
        final SpellAbility sa3 = oppCasts("Giant Growth", l3);
        resolve();
        AssertJUnit.assertFalse(countered(sa3));
        AssertJUnit.assertEquals("discarded to ward", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Graveyard, "Woolly Thoctar"));
        AssertJUnit.assertEquals(604, pt(current(l3)));

        // sacrifice X other creatures: -X/-X
        newGame();
        lands("Swamp", 3, me);
        final Card l4 = creature("Liliana Master of the Veil", me);
        creature("Arbor Elf", me);
        creature("Arbor Elf", me);
        final Card big = creature("Woolly Thoctar", opp);
        final SpellAbility shrink = ability(current(l4), "gets -X/-X");
        shrink.setXManaCostPaid(2);
        cast(me, shrink, targeting(big));
        AssertJUnit.assertEquals("-2/-2", 402, pt(current(big)));
        AssertJUnit.assertEquals("two of my three other creatures sacrificed", 1,
                me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isCreature() && c != l4).count());
        AssertJUnit.assertTrue("Liliana stays", in(l4, ZoneType.Battlefield));
        AssertJUnit.assertEquals(3, tapped(me));
    }

    @Test
    public void magusOfTheStacks() {
        newGame();
        lands("Forest", 4, me);
        lands("Swamp", 4, opp);
        final Card m = creature("Magus of the Stacks", me);
        AssertJUnit.assertEquals(304, pt(current(m)));
        activate(m, "Put a +1/+1");
        AssertJUnit.assertEquals(1, p1p1(current(m)));
        untapAll(me);
        activate(m, "Put a +1/+1");
        AssertJUnit.assertEquals(2, p1p1(current(m)));
        choices(me).prefer = x -> named(x, "Forest");
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("the opponent sacrificed two", 2, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals("my turn hasn't come", 4, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("I sacrificed two Forests", 2, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertTrue("not Magus", in(m, ZoneType.Battlefield));
    }

    @Test
    public void marduAscendancy() {
        newGame();
        final Card a = enter("Mardu Ascendancy", me);
        AssertJUnit.assertEquals("horde counter", 1, current(a).getCounters(CounterType.getType("HORDE")));
        final Card elf = creature("Arbor Elf", me);
        activate(a, "indestructible");
        AssertJUnit.assertEquals(0, current(a).getCounters(CounterType.getType("HORDE")));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.INDESTRUCTIBLE));
        final SpellAbility again = ability(current(a), "indestructible");
        again.setActivatingPlayer(me);
        AssertJUnit.assertFalse("no counter left", again.canPlay());

        newGame();
        enter("Mardu Ascendancy", me);
        final Card e2 = creature("Arbor Elf", me);
        attack(me, null, e2);
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card g = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(current(g)));
        AssertJUnit.assertTrue(current(g).getType().hasSubtype("Goblin"));
        AssertJUnit.assertTrue(current(g).getType().hasSubtype("Warrior"));
        AssertJUnit.assertTrue(current(g).getColor().hasBlack());
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertEquals("Elf 1 and the Goblin 1", 18, opp.getLife());

        // a token attacking doesn't trigger it
        newGame();
        enter("Mardu Ascendancy", me);
        final Card t = addToken("r_1_1_goblin", me);
        t.setSickness(false);
        attack(me, null, t);
        AssertJUnit.assertEquals(1, tokens(me).size());
    }

    @Test
    public void moxTantalite() {
        newGame();
        final Card m = enter("Mox Tantalite", me);
        AssertJUnit.assertTrue(current(m).getType().isLegendary());
        AssertJUnit.assertTrue("enters tapped", current(m).isTapped());
        AssertJUnit.assertEquals(3, current(m).getCounters(CounterEnumType.STUN));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("still tapped", current(m).isTapped());
        AssertJUnit.assertEquals("one stun counter removed instead", 2, current(m).getCounters(CounterEnumType.STUN));
        current(m).setTapped(false);
        mana(current(m), "Add");
        AssertJUnit.assertEquals(1, poolTotal(me));
    }

    @Test
    public void myrReprocessors() {
        newGame();
        final Card r = creature("Myr Reprocessors", me);
        final Card orn = creature("Ornithopter", me);
        choices(me).prefer = x -> named(x, "Ornithopter");
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("sacrificed the Ornithopter", in(orn, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(r, ZoneType.Battlefield));
        AssertJUnit.assertEquals("an energy counter", 1, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals("Treasure Token", tokens(me).get(0).getName());

        // alone, it sacrifices itself, and a Treasure is not a valid sacrifice
        newGame();
        final Card r2 = creature("Myr Reprocessors", me);
        final Card tr = addToken("c_a_treasure_sac", me);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("sacrificed itself", in(r2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the Treasure stays", in(tr, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("a new Treasure", 2, tokens(me).size());
    }

    @Test
    public void myrServitor() {
        newGame();
        creature("Myr Servitor", me);
        final Card back = grave("Myr Reprocessors", me);
        final Card orn = grave("Memnite", me);
        grave("Myr Reprocessors", opp);
        choices(me).targets = List.of(orn);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("not a Myr", in(orn, ZoneType.Graveyard));
        newGame();
        creature("Myr Servitor", me);
        final Card back2 = grave("Myr Reprocessors", me);
        final Card theirs = grave("Myr Reprocessors", opp);
        choices(me).targets = List.of(theirs, back2);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("returned", in(back2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(me, current(back2).getController());
        AssertJUnit.assertTrue("not the opponent's", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertNotNull(back);
    }

    @Test
    public void nyxChanneler() {
        newGame();
        enter("Mardu Ascendancy", me);
        enter("Mardu Ascendancy", me);
        enter("Mardu Ascendancy", opp);
        final Card n = enter("Nyx Channeler", me);
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("two enchantments of mine", 202, pt(current(n)));
        enter("Mardu Ascendancy", me);
        AssertJUnit.assertEquals(303, pt(current(n)));
        game.getAction().exile(first(me, ZoneType.Battlefield, "Mardu Ascendancy"), null, forge.game.ability.AbilityKey.newMap());
        resolve();
        AssertJUnit.assertEquals(202, pt(current(n)));
    }

    @Test
    public void oonaMotherOfAllFae() {
        newGame();
        final Card o = creature("Oona Mother of all Fae", me);
        AssertJUnit.assertEquals(303, pt(current(o)));
        AssertJUnit.assertTrue(current(o).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(o).hasFlashSupertype());
        // ward X with one Faerie: 1
        lands("Forest", 1, opp);
        choices(opp).payUnless = false;
        final SpellAbility sa = oppCasts("Giant Growth", o);
        resolve();
        AssertJUnit.assertTrue("countered", countered(sa));

        newGame();
        final Card o2 = creature("Oona Mother of all Fae", me);
        lands("Forest", 2, opp);
        choices(opp).payUnless = true;
        final SpellAbility sa2 = oppCasts("Giant Growth", o2);
        resolve();
        AssertJUnit.assertFalse(countered(sa2));
        AssertJUnit.assertEquals("spell 1 + ward 1", 2, tapped(opp));

        // a second Faerie: ward 2
        newGame();
        final Card o3 = creature("Oona Mother of all Fae", me);
        addToken("b_1_1_faerie_rogue_flying", me);
        lands("Forest", 2, opp);
        choices(opp).payUnless = true;
        final SpellAbility sa3 = oppCasts("Giant Growth", o3);
        resolve();
        AssertJUnit.assertTrue("two lands can't pay spell and ward 2", countered(sa3));
        newGame();
        final Card o4 = creature("Oona Mother of all Fae", me);
        addToken("b_1_1_faerie_rogue_flying", me);
        lands("Forest", 3, opp);
        choices(opp).payUnless = true;
        final SpellAbility sa4 = oppCasts("Giant Growth", o4);
        resolve();
        AssertJUnit.assertFalse(countered(sa4));
        AssertJUnit.assertEquals(3, tapped(opp));

        // a spell during the opponent's turn: a Faerie Rogue
        newGame();
        creature("Oona Mother of all Fae", me);
        lands("Forest", 2, me);
        final Card elf = creature("Arbor Elf", me);
        playUntil(opp, PhaseType.MAIN1);
        cast(hand("Giant Growth", me), elf);
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(current(tokens(me).get(0))));
        AssertJUnit.assertTrue(current(tokens(me).get(0)).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(tokens(me).get(0)).getType().hasSubtype("Rogue"));
        // my own turn: nothing
        playUntil(me, PhaseType.MAIN1);
        cast(hand("Giant Growth", me), elf);
        AssertJUnit.assertEquals(1, tokens(me).size());
    }

    @Test
    public void patienceCharm() {
        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        listenForScry();
        choices(me).modes.add("Scry 5");
        cast(hand("Patience Charm", me));
        AssertJUnit.assertEquals("scry 5", 5, scried);
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Forest", 1, opp);
        final SpellAbility spell = oppCasts("Giant Growth", creature("Arbor Elf", opp));
        choices(me).modes.add("Counter target spell");
        choices(me).payUnless = null;
        choices(opp).payUnless = false;
        cast(me, hand("Patience Charm", me).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("countered", countered(spell));

        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Forest", 2, opp);
        final SpellAbility spell2 = oppCasts("Giant Growth", creature("Arbor Elf", opp));
        choices(me).modes.add("Counter target spell");
        choices(opp).payUnless = true;
        cast(me, hand("Patience Charm", me).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertFalse("they paid 1", countered(spell2));

        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        choices(me).modes.add("0/5 white Wall");
        cast(hand("Patience Charm", me));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card w = tokens(me).get(0);
        AssertJUnit.assertEquals(5, current(w).getNetToughness());
        AssertJUnit.assertEquals(0, current(w).getNetPower());
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.DEFENDER));
        AssertJUnit.assertTrue(current(w).getColor().hasWhite());
        AssertJUnit.assertTrue(current(w).getType().hasSubtype("Wall"));
        AssertJUnit.assertTrue(current(hand("Patience Charm", me)).hasFlashSupertype());
    }

    @Test
    public void plaguepiercer() {
        newGame();
        final Card p = creature("Plaguepiercer", me);
        choices(me).confirm = true;
        attack(me, null, p);
        AssertJUnit.assertEquals("stun counter", 1, current(p).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertTrue("menace this turn", current(p).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertEquals("a Blight token instead of damage", 20, opp.getLife());
        AssertJUnit.assertEquals(1, tokens(opp).size());
        AssertJUnit.assertTrue(tokens(opp).get(0).getType().hasSubtype("Blight"));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("doesn't untap", current(p).isTapped());
        AssertJUnit.assertEquals(0, current(p).getCounters(CounterEnumType.STUN));

        newGame();
        final Card q = creature("Plaguepiercer", me);
        choices(me).confirm = false;
        attack(me, null, q);
        AssertJUnit.assertEquals("declined", 0, current(q).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertFalse(current(q).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertEquals(1, tokens(opp).size());
        AssertJUnit.assertEquals(20, opp.getLife());

        // damage to a creature is normal
        newGame();
        final Card r = creature("Plaguepiercer", me);
        final Card orn = creature("Ornithopter", opp);
        choices(me).confirm = false;
        attack(me, Map.of(orn, r), r);
        AssertJUnit.assertEquals("combat damage to the blocker", 1, current(orn).getDamage());
        AssertJUnit.assertEquals(0, tokens(opp).stream().filter(t -> t.getType().hasSubtype("Blight")).count());
    }

    @Test
    public void porousAquifer() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf);
        final Card a = enter("Porous Aquifer", me);
        AssertJUnit.assertTrue("enters tapped", current(a).isTapped());
        AssertJUnit.assertEquals("+2/+2", 303, pt(current(elf)));
        final StringBuilder produced = new StringBuilder();
        for (final SpellAbility m : current(a).getManaAbilities()) {
            produced.append(m.getManaPart().getOrigProduced()).append('|');
        }
        AssertJUnit.assertTrue(produced.toString().contains("U") && produced.toString().contains("B"));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("wears off", 101, pt(current(elf)));
        current(a).setTapped(false);
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue("can't be activated at flash speed",
                ability(current(a), "Put a +1/+1 counter").getRestrictions().isSorcerySpeed());
        activate(a, "Put a +1/+1 counter", elf);
        AssertJUnit.assertEquals(1, p1p1(current(elf)));
        AssertJUnit.assertTrue("sacrificed", in(a, ZoneType.Graveyard));
    }

    @Test
    public void prairieLodge() {
        newGame();
        final Card l = enter("Prairie Lodge", me);
        AssertJUnit.assertEquals("lose 1 life", 19, me.getLife());
        AssertJUnit.assertFalse("enters untapped", current(l).isTapped());
        lands("Forest", 1, me);
        mana(current(l), "Add");
        AssertJUnit.assertEquals("WW", 2, pool(me, (byte) forge.card.MagicColor.WHITE));
        AssertJUnit.assertEquals(2, poolTotal(me));
        AssertJUnit.assertEquals("the Forest paid the 1", 1, tapped(me) - 1);

        newGame();
        lands("Plains", 1, me);
        final Card h = hand("Prairie Lodge", me);
        activate(h, "Create a 1/1");
        AssertJUnit.assertTrue("discarded", in(h, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card k = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(current(k)));
        AssertJUnit.assertTrue(current(k).getColor().hasWhite());
        AssertJUnit.assertTrue(current(k).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue(current(k).getType().hasSubtype("Kithkin"));
        AssertJUnit.assertTrue(current(k).getType().hasSubtype("Soldier"));
        AssertJUnit.assertEquals(1, tapped(me));
        AssertJUnit.assertEquals("no life lost from the discard ability", 20, me.getLife());
    }

    @Test
    public void precariousMineshaft() {
        newGame();
        final Card m = enter("Precarious Mineshaft", me);
        lands("Forest", 1, me);
        mana(current(m), "Add");
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.mana.ManaAtom.COLORLESS));

        newGame();
        final Card ms = enter("Precarious Mineshaft", me);
        lands("Forest", 1, me);
        final Card target = lands("Swamp", 1, opp).get(0);
        library(opp, "Forest");
        library(me, "Island");
        activate(ms, "Destroy target land", target);
        AssertJUnit.assertTrue("destroyed", in(target, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed", in(ms, ZoneType.Graveyard));
        final Card f = first(opp, ZoneType.Battlefield, "Forest");
        AssertJUnit.assertNotNull("the opponent searched for a basic-typed land", f);
        AssertJUnit.assertTrue("tapped", current(f).isTapped());
        AssertJUnit.assertEquals("I didn't search", 0, countNamed(me, ZoneType.Battlefield, "Island"));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals("Treasure Token", tokens(me).get(0).getName());
        AssertJUnit.assertTrue("tapped Treasure", current(tokens(me).get(0)).isTapped());
        AssertJUnit.assertEquals("the 1 was paid", 1, tapped(me));

        // a land with a basic land type counts, one without doesn't
        newGame();
        final Card ms2 = enter("Precarious Mineshaft", me);
        lands("Forest", 1, me);
        final Card t2 = lands("Swamp", 1, opp).get(0);
        library(opp, "Wartorn Field");
        library(opp, "Arbor Loft");
        activate(ms2, "Destroy target land", t2);
        AssertJUnit.assertEquals("Arbor Loft is a Forest Plains", 1, countNamed(opp, ZoneType.Battlefield, "Arbor Loft"));
        AssertJUnit.assertEquals(0, countNamed(opp, ZoneType.Battlefield, "Wartorn Field"));

        newGame();
        final Card ms3 = enter("Precarious Mineshaft", me);
        lands("Forest", 1, me);
        final Card t3 = lands("Swamp", 1, opp).get(0);
        library(opp, "Wartorn Field");
        activate(ms3, "Destroy target land", t3);
        AssertJUnit.assertEquals("no basic-typed land to fetch", 0, countNamed(opp, ZoneType.Battlefield, "Wartorn Field"));
        AssertJUnit.assertEquals(0, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
    }

    @Test
    public void publicOutburst() {
        newGame();
        lands("Mountain", 5, me);
        cast(hand("Public Outburst", me), opp);
        AssertJUnit.assertEquals(15, opp.getLife());
        AssertJUnit.assertEquals(5, tapped(me));
        final Card creature = creature("Carrion Feeder", opp);
        newGame();
        lands("Mountain", 5, me);
        final Card c = creature("Arbor Elf", opp);
        cast(hand("Public Outburst", me), c);
        AssertJUnit.assertTrue("5 damage to a creature", in(c, ZoneType.Graveyard));
        AssertJUnit.assertNotNull(creature);

        // convoke
        newGame();
        final Card a = creature("Carrion Feeder", me);
        final Card b = creature("Carrion Feeder", me);
        lands("Mountain", 3, me);
        playUntil(me, PhaseType.MAIN2); // the AI convokes only after combat
        cast(hand("Public Outburst", me), opp);
        AssertJUnit.assertTrue("convoke tapped both creatures", current(a).isTapped() && current(b).isTapped());
        AssertJUnit.assertEquals("three lands and two creatures: 2RRR", 3, tapped(me));
        AssertJUnit.assertEquals(15, opp.getLife());

        // jump-start
        newGame();
        lands("Mountain", 5, me);
        final Card jo = grave("Public Outburst", me);
        final Card pitch = hand("Woolly Thoctar", me);
        cast(me, withOptionalCosts(current(jo)), targeting(opp));
        AssertJUnit.assertEquals(15, opp.getLife());
        AssertJUnit.assertTrue("exiled", in(jo, ZoneType.Exile));
        AssertJUnit.assertTrue("discarded a card", in(pitch, ZoneType.Graveyard));
        AssertJUnit.assertEquals(5, tapped(me));
    }

    @Test
    public void queenOfTheHive() {
        newGame();
        final Card q = creature("Queen of the Hive", me);
        AssertJUnit.assertEquals(203, pt(current(q)));
        AssertJUnit.assertTrue(current(q).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(q).hasKeyword(Keyword.DEATHTOUCH));
        attack(me, null, q);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("one Insect: one token", 1, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(current(tokens(me).get(0))));
        AssertJUnit.assertTrue(current(tokens(me).get(0)).getColor().hasGreen());

        newGame();
        final Card q2 = creature("Queen of the Hive", me);
        addToken("g_1_1_insect", me);
        addToken("g_1_1_insect", me);
        addToken("g_1_1_insect", opp);
        attack(me, null, q2);
        AssertJUnit.assertEquals("three Insects of mine (not the opponent's): three more", 5, tokens(me).size());

        // damage that isn't combat damage, and damage to a creature
        newGame();
        final Card q3 = creature("Queen of the Hive", me);
        damage(q3, opp, 1, false);
        AssertJUnit.assertEquals(1, tokens(me).size());
        damage(q3, creature("Ornithopter", opp), 1, false);
        AssertJUnit.assertEquals("not to a creature", 1, tokens(me).size());
    }

    @Test
    public void rageboilerOfMogis() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf);
        final Card r = enter("Rageboiler of Mogis", me);
        AssertJUnit.assertEquals(203, pt(current(r)));
        AssertJUnit.assertTrue("it is an enchantment too: its own entry", current(elf).hasKeyword(Keyword.DOUBLE_STRIKE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn only", current(elf).hasKeyword(Keyword.DOUBLE_STRIKE));
        choices(me).targets = List.of(r);
        enter("Mardu Ascendancy", me);
        AssertJUnit.assertTrue("another enchantment", current(r).hasKeyword(Keyword.DOUBLE_STRIKE));
        newGame();
        final Card orn = creature("Ornithopter", opp);
        choices(me).targets = List.of(orn);
        creature("Rageboiler of Mogis", me);
        AssertJUnit.assertTrue("its own entry", current(orn).hasKeyword(Keyword.DOUBLE_STRIKE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse(current(orn).hasKeyword(Keyword.DOUBLE_STRIKE));
        enter("Arbor Elf", me);
        AssertJUnit.assertFalse("a creature that isn't an enchantment", current(orn).hasKeyword(Keyword.DOUBLE_STRIKE));
        enter("Mardu Ascendancy", opp);
        AssertJUnit.assertFalse("the opponent's enchantment", current(orn).hasKeyword(Keyword.DOUBLE_STRIKE));
        enter("Mardu Ascendancy", me);
        AssertJUnit.assertTrue("mine", current(orn).hasKeyword(Keyword.DOUBLE_STRIKE));
    }

    @Test
    public void rakdossReturn() {
        newGame();
        lands("Swamp", 3, me);
        lands("Mountain", 2, me);
        for (int i = 0; i < 5; i++) {
            hand("Woolly Thoctar", opp);
        }
        final Card c = hand("Rakdoss Return", me);
        c.getFirstSpellAbility().setXManaCostPaid(3);
        cast(c, opp);
        AssertJUnit.assertEquals("3 damage", 17, opp.getLife());
        AssertJUnit.assertEquals("3 discarded", 2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(5, tapped(me));

        newGame();
        lands("Swamp", 1, me);
        lands("Mountain", 1, me);
        hand("Woolly Thoctar", opp);
        final Card d = hand("Rakdoss Return", me);
        d.getFirstSpellAbility().setXManaCostPaid(0);
        cast(d, opp);
        AssertJUnit.assertEquals("X = 0", 20, opp.getLife());
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
    }

    @Test
    public void ramariThug() {
        newGame();
        final Card t = creature("Ramari Thug", me);
        AssertJUnit.assertEquals(102, pt(current(t)));
        damage(t, opp, 2, false);
        AssertJUnit.assertEquals(18, opp.getLife());
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("lost 1", 17, opp.getLife());
        AssertJUnit.assertEquals("I gain 1", 21, me.getLife());

        // nobody lost life
        newGame();
        creature("Ramari Thug", me);
        playUntil(me, PhaseType.END_OF_TURN);
        playUntil(opp, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());

        // at their end step too
        newGame();
        final Card t2 = creature("Ramari Thug", me);
        playUntil(opp, PhaseType.MAIN1);
        damage(t2, opp, 1, false);
        playUntil(opp, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(21, me.getLife());
    }

    @Test
    public void rubblebeltRunner() {
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 2, me);
        choices(me).payUnless = true; // Riot: the +1/+1 counter
        cast(hand("Rubblebelt Runner", me));
        final Card r = first(me, ZoneType.Battlefield, "Rubblebelt Runner");
        AssertJUnit.assertEquals("3/3 with a counter", 404, pt(current(r)));
        AssertJUnit.assertEquals(1, p1p1(current(r)));
        AssertJUnit.assertFalse(current(r).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(current(r).isSick());

        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 2, me);
        choices(me).payUnless = false; // haste
        cast(hand("Rubblebelt Runner", me));
        final Card h = first(me, ZoneType.Battlefield, "Rubblebelt Runner");
        AssertJUnit.assertEquals(303, pt(current(h)));
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.HASTE));

        // can't be blocked by tokens
        newGame();
        final Card x = creature("Rubblebelt Runner", me);
        final Card token = addToken("g_1_1_insect", opp);
        final Card real = creature("Ornithopter", opp);
        resolve();
        AssertJUnit.assertFalse("tokens can't block it", forge.game.combat.CombatUtil.canBlock(current(x), current(token)));
        AssertJUnit.assertTrue("others can", forge.game.combat.CombatUtil.canBlock(current(x), current(real)));
        final Card y = creature("Woolly Thoctar", me);
        AssertJUnit.assertTrue("another attacker can be blocked by the token", forge.game.combat.CombatUtil.canBlock(current(y), current(token)));
    }

    @Test
    public void sandsteppeCitadel() {
        newGame();
        library(me, "Woolly Thoctar", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Arbor Elf");
        final Card c = enter("Sandsteppe Citadel", me);
        AssertJUnit.assertTrue("enters tapped", current(c).isTapped());
        AssertJUnit.assertEquals("scan exiles one of the top two", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("the one chosen", 1, countNamed(me, ZoneType.Exile, "Arbor Elf"));
        AssertJUnit.assertEquals("the other goes back on top", "Woolly Thoctar", me.getCardsIn(ZoneType.Library).get(0).getName());
        final StringBuilder produced = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            produced.append(m.getManaPart().getOrigProduced()).append('|');
        }
        AssertJUnit.assertTrue(produced.toString().contains("B") && produced.toString().contains("G") && produced.toString().contains("W"));
        current(c).setTapped(false);
        mana(current(c), "Add");
        AssertJUnit.assertEquals("one mana", 1, poolTotal(me));
    }

    @Test
    public void scumshopGoon() {
        newGame();
        final Card g = creature("Scumshop Goon", me);
        AssertJUnit.assertEquals(102, pt(current(g)));
        activate(g, "loses life");
        AssertJUnit.assertTrue(in(g, ZoneType.Graveyard));
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());

        newGame();
        lands("Forest", 1, me);
        final Card g2 = creature("Scumshop Goon", me);
        cast(hand("Giant Growth", me), g2);
        activate(g2, "loses life");
        AssertJUnit.assertEquals("power 4", 16, opp.getLife());
    }

    @Test
    public void sharuumTheHegemon() {
        newGame();
        grave("Ornithopter", me);
        final Card s = enter("Sharuum the Hegemon", me);
        AssertJUnit.assertEquals(505, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("a token copy", 1, tokens(me).size());
        AssertJUnit.assertEquals("Ornithopter", tokens(me).get(0).getName().replace(" Token", ""));
        AssertJUnit.assertEquals("the card stays in the graveyard", 1, countNamed(me, ZoneType.Graveyard, "Ornithopter"));

        // from the battlefield or the graveyard, my choice
        newGame();
        creature("Ornithopter", me);
        grave("Memnite", me);
        choices(me).prefer = x -> named(x, "Memnite");
        enter("Sharuum the Hegemon", me);
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(current(tokens(me).get(0))));
        newGame();
        creature("Ornithopter", me);
        grave("Memnite", me);
        choices(me).prefer = x -> named(x, "Ornithopter") && ((Card) x).isInPlay();
        enter("Sharuum the Hegemon", me);
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals(2, current(tokens(me).get(0)).getNetToughness());

        // not legendary artifacts, not the opponent's
        newGame();
        grave("Mox Tantalite", me);
        creature("Ornithopter", opp);
        grave("Memnite", opp);
        enter("Sharuum the Hegemon", me);
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void shockmawScourge() {
        newGame();
        choices(me).targets = List.of(opp);
        final Card s = creature("Shockmaw Scourge", me);
        AssertJUnit.assertEquals(402, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("enters: 2 damage", 18, opp.getLife());
        attack(me, null, s);
        AssertJUnit.assertEquals("attacks: 2, then 4 combat damage", 12, opp.getLife());

        newGame();
        choices(me).targets = List.of(opp);
        final Card s2 = creature("Shockmaw Scourge", me);
        AssertJUnit.assertEquals(18, opp.getLife());
        lands("Forest", 1, opp);
        oppCasts("Giant Growth", s2);
        resolve();
        AssertJUnit.assertEquals("targeted by an opponent's spell: 2 more damage", 16, opp.getLife());

        // my own spell targeting it doesn't trigger
        newGame();
        choices(me).targets = List.of(opp);
        final Card s3 = creature("Shockmaw Scourge", me);
        lands("Forest", 1, me);
        cast(hand("Giant Growth", me), s3);
        AssertJUnit.assertEquals("my own spell: nothing more", 18, opp.getLife());
    }

    @Test
    public void simicGrowthChamber() {
        newGame();
        final Card forest = lands("Forest", 1, me).get(0);
        choices(me).prefer = x -> named(x, "Forest");
        final Card c = enter("Simic Growth Chamber", me);
        AssertJUnit.assertTrue("enters tapped", current(c).isTapped());
        AssertJUnit.assertTrue("returned a land", in(forest, ZoneType.Hand));
        AssertJUnit.assertTrue(in(c, ZoneType.Battlefield));
        current(c).setTapped(false);
        mana(current(c), "Add");
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.MagicColor.BLUE));
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.MagicColor.GREEN));
        AssertJUnit.assertEquals(2, poolTotal(me));

        // it can return itself
        newGame();
        choices(me).prefer = x -> named(x, "Simic Growth Chamber");
        final Card c2 = enter("Simic Growth Chamber", me);
        AssertJUnit.assertTrue(in(c2, ZoneType.Hand));
    }

    @Test
    public void swarmSluiceway() {
        newGame();
        final Card s = enter("Swarm Sluiceway", me);
        AssertJUnit.assertTrue("enters tapped", current(s).isTapped());
        current(s).setTapped(false);
        lands("Swamp", 1, me);
        mana(current(s), "Add");
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.MagicColor.GREEN));

        newGame();
        final Card s2 = enter("Swarm Sluiceway", me);
        current(s2).setTapped(false);
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final Card big = creature("Woolly Thoctar", me);
        final int hand = count(me, ZoneType.Hand);
        activate(s2, "Draw X cards");
        AssertJUnit.assertEquals("drew 6", hand + 6, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("gained 6", 26, me.getLife());
        AssertJUnit.assertTrue(in(big, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(s2, ZoneType.Graveyard));

        // sorcery speed
        newGame();
        final Card s3 = enter("Swarm Sluiceway", me);
        current(s3).setTapped(false);
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        creature("Woolly Thoctar", me);
        playUntil(opp, PhaseType.MAIN1);
        final SpellAbility sa = ability(current(s3), "Draw X cards");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not at flash speed", sa.canPlay());
    }

    @Test
    public void titanfall() {
        newGame();
        lands("Swamp", 4, me);
        library(me, "Avenger of Zendikar", "Avenger of Zendikar", "Bearer of the Heavens", "Apex Altisaur", "Brine Giant");
        choices(me).prefer = x -> x instanceof Card;
        cast(hand("Titanfall", me));
        AssertJUnit.assertEquals("three cards", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("different names", 1, countNamed(me, ZoneType.Hand, "Avenger of Zendikar"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Bearer of the Heavens"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Apex Altisaur"));
        AssertJUnit.assertEquals("mana value 6 stays", 0, countNamed(me, ZoneType.Hand, "Brine Giant"));
        AssertJUnit.assertEquals(4, tapped(me));

        newGame();
        lands("Swamp", 4, me);
        library(me, "Avenger of Zendikar", "Brine Giant");
        choices(me).prefer = x -> x instanceof Card;
        cast(hand("Titanfall", me));
        AssertJUnit.assertEquals("up to three", 1, count(me, ZoneType.Hand));
    }

    @Test
    public void tritonMeddler() {
        newGame();
        choices(me).cardName = "Giant Growth";
        lands("Forest", 1, me);
        lands("Forest", 1, opp);
        final Card growth = hand("Giant Growth", me);
        final Card theirs = hand("Giant Growth", opp);
        AssertJUnit.assertTrue("castable before", canCast(growth, me));
        final Card t = enter("Triton Meddler", me);
        AssertJUnit.assertEquals(202, pt(current(t)));
        AssertJUnit.assertFalse("can't be cast by me", canCast(growth, me));
        AssertJUnit.assertFalse("or by the opponent", canCast(theirs, opp));
        AssertJUnit.assertTrue("other cards can", canCast(hand("Arbor Elf", me), me));
        kill(t);
        AssertJUnit.assertTrue("only while it's in play", canCast(growth, me));
    }

    @Test
    public void urbanPlanning() {
        newGame();
        lands("Forest", 4, me);
        library(me, "Forest");
        final Card fetched = me.getCardsIn(ZoneType.Library).get(0);
        choices(me).prefer = x -> named(x, "Forest");
        final Card up = hand("Urban Planning", me);
        AssertJUnit.assertTrue(current(up).hasFlashSupertype());
        cast(up);
        AssertJUnit.assertEquals("put it into play tapped", 5, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertTrue("the fetched Forest is in play", in(fetched, ZoneType.Battlefield));
        AssertJUnit.assertTrue("and tapped", current(fetched).isTapped());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));

        // {2/G}{2/G}: GG, or four generic
        newGame();
        lands("Forest", 2, me);
        AssertJUnit.assertTrue(canPay(hand("Urban Planning", me).getFirstSpellAbility()));
        newGame();
        lands("Island", 3, me);
        AssertJUnit.assertFalse("three generic isn't enough", canPay(hand("Urban Planning", me).getFirstSpellAbility()));
        newGame();
        lands("Island", 4, me);
        AssertJUnit.assertTrue(canPay(hand("Urban Planning", me).getFirstSpellAbility()));
        newGame();
        lands("Forest", 4, me);
        library(me, "Arbor Loft");
        choices(me).prefer = x -> x instanceof Card && named(x, "Arbor Loft") && ((Card) x).isInZone(ZoneType.Library);
        cast(hand("Urban Planning", me));
        AssertJUnit.assertEquals("a basic-typed land card", 1, countNamed(me, ZoneType.Hand, "Arbor Loft"));
        AssertJUnit.assertEquals("declined", 4, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());

        newGame();
        lands("Forest", 4, me);
        library(me, "Wartorn Field");
        choices(me).prefer = x -> x instanceof Card;
        cast(hand("Urban Planning", me));
        AssertJUnit.assertEquals("not basic-typed", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(4, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
    }

    @Test
    public void vernadiCaryatid() {
        newGame();
        final Card v = creature("Vernadi Caryatid", me);
        AssertJUnit.assertEquals(3, current(v).getNetToughness());
        AssertJUnit.assertTrue(current(v).hasKeyword(Keyword.DEFENDER));
        final Card tok = addToken("g_1_1_insect", me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", me);
        tok.setSickness(false);
        activate(v, "Populate");
        AssertJUnit.assertEquals("a copy of the token", 2, tokens(me).size());
        AssertJUnit.assertEquals("Insect Token", tokens(me).get(1).getName());
        AssertJUnit.assertTrue(current(v).isTapped());
        final long tappedOthers = List.of(tok, a, b).stream().filter(c -> current(c).isTapped()).count();
        AssertJUnit.assertEquals("two other creatures tapped", 2, tappedOthers);

        // one other creature isn't enough
        newGame();
        final Card v2 = creature("Vernadi Caryatid", me);
        addToken("g_1_1_insect", me);
        final SpellAbility sa = ability(current(v2), "Populate");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse(forge.ai.ComputerUtilCost.canPayCost(sa, me, false));
    }

    @Test
    public void viziersHonorGuard() {
        newGame();
        final Card g = creature("Viziers Honor Guard", me);
        AssertJUnit.assertEquals(101, pt(current(g)));
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.FIRST_STRIKE));
        final Card z = addToken("b_2_2_zombie_decayed", me);
        resolve();
        choices(me).targets = List.of(z);
        playUntil(me, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("+1/+0 at my beginning of combat", 302, pt(current(z)));
        AssertJUnit.assertEquals("a non-Zombie can't be targeted", 101, pt(current(g)));
        playUntil(opp, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("and at theirs", 302, pt(current(z)));

        // embalm
        newGame();
        lands("Plains", 3, me);
        final Card dead = grave("Viziers Honor Guard", me);
        activate(dead, "Embalm");
        AssertJUnit.assertTrue("exiled", in(dead, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card tok = tokens(me).get(0);
        AssertJUnit.assertEquals("Viziers Honor Guard", tok.getName().replace(" Token", ""));
        AssertJUnit.assertTrue(current(tok).getType().hasSubtype("Zombie"));
        AssertJUnit.assertTrue(current(tok).getColor().hasWhite());
        AssertJUnit.assertTrue(current(tok).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals(3, tapped(me));
    }

    @Test
    public void wartornField() {
        newGame();
        final Card f = enter("Wartorn Field", me);
        mana(current(f), "Add C");
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.mana.ManaAtom.COLORLESS));
        AssertJUnit.assertEquals(1, poolTotal(me));

        newGame();
        final Card f2 = enter("Wartorn Field", me);
        lands("Plains", 2, me);
        mana(current(f2), "WBR");
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.MagicColor.WHITE));
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals(1, pool(me, (byte) forge.card.MagicColor.RED));
        AssertJUnit.assertEquals("the two lands paid, the Field tapped", 3, tapped(me));
    }

    @Test
    public void wheelingWhispers() {
        newGame();
        lands("Island", 4, me);
        hand("Arbor Elf", me);
        hand("Woolly Thoctar", me);
        grave("Ornithopter", me);
        hand("Arbor Elf", opp);
        grave("Ornithopter", opp);
        grave("Memnite", opp);
        final Card w = hand("Wheeling Whispers", me);
        cast(w);
        AssertJUnit.assertEquals("seven cards", 7, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("seven cards", 7, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("graveyards shuffled away", 0, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertTrue("exiled itself", in(w, ZoneType.Exile));
        AssertJUnit.assertEquals(4, tapped(me));

        // transmute
        newGame();
        lands("Island", 2, me);
        final Card c = hand("Wheeling Whispers", me);
        library(me, "Woolly Thoctar", "Garruk Savage Hunter", "Ornithopter");
        choices(me).prefer = x -> named(x, "Garruk Savage Hunter");
        activate(c, "Transmute");
        AssertJUnit.assertTrue("exiled from the hand", in(c, ZoneType.Exile));
        AssertJUnit.assertEquals("a card with mana value 4", 1, countNamed(me, ZoneType.Hand, "Garruk Savage Hunter"));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void whirlportalMage() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card orn = creature("Ornithopter", me);
        final Card theirs = creature("Arbor Elf", opp);
        choices(me).prefer = x -> named(x, "Arbor Elf") && ((Card) x).getController() == me;
        final Card w = enter("Whirlportal Mage", me);
        AssertJUnit.assertEquals(202, pt(current(w)));
        AssertJUnit.assertTrue(current(w).hasFlashSupertype());
        AssertJUnit.assertTrue("returned the Elf", in(elf, ZoneType.Hand));
        AssertJUnit.assertTrue("chose not to return the Ornithopter", in(orn, ZoneType.Battlefield));
        AssertJUnit.assertTrue("the opponent's stays", in(theirs, ZoneType.Battlefield));
        AssertJUnit.assertTrue("itself stays", in(w, ZoneType.Battlefield));

        newGame();
        final Card e2 = creature("Arbor Elf", me);
        final Card o2 = creature("Ornithopter", me);
        choices(me).prefer = x -> false;
        final Card w2 = enter("Whirlportal Mage", me);
        AssertJUnit.assertTrue("any number includes none", in(e2, ZoneType.Battlefield) && in(o2, ZoneType.Battlefield));
        newGame();
        final Card e3 = creature("Arbor Elf", me);
        final Card o3 = creature("Ornithopter", me);
        choices(me).prefer = x -> x instanceof Card && ((Card) x).getController() == me;
        enter("Whirlportal Mage", me);
        AssertJUnit.assertTrue("or all of them", in(e3, ZoneType.Hand) && in(o3, ZoneType.Hand));
        AssertJUnit.assertNotNull(w2);

        // 2U: target Merfolk can't be blocked
        newGame();
        lands("Island", 3, me);
        final Card m = creature("Whirlportal Mage", me);
        final Card blocker = creature("Ornithopter", opp);
        final Card other = creature("Arbor Elf", me);
        final SpellAbility ab = ability(current(m), "can't be blocked");
        AssertJUnit.assertFalse("only Merfolk", ab.canTarget(current(other)));
        activate(m, "can't be blocked", m);
        AssertJUnit.assertFalse(forge.game.combat.CombatUtil.canBlock(current(m), current(blocker)));
        AssertJUnit.assertTrue(forge.game.combat.CombatUtil.canBlock(current(other), current(blocker)));
        AssertJUnit.assertEquals(3, tapped(me));
    }

    @Test
    public void wiltedLotus() {
        newGame();
        final Card l = enter("Wilted Lotus", me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        current(l).setTapped(false);
        lands("Forest", 1, me);
        mana(current(l), "Add");
        AssertJUnit.assertEquals("three mana", 3, poolTotal(me));
        int most = 0;
        for (final byte color : new byte[] {1, 2, 4, 8, 16}) {
            most = Math.max(most, pool(me, color));
        }
        AssertJUnit.assertEquals("of one color", 3, most);
        AssertJUnit.assertTrue("sacrificed", in(l, ZoneType.Graveyard));
        AssertJUnit.assertEquals("the 1", 1, tapped(me));
    }

}
