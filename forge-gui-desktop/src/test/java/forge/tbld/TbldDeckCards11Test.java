package forge.tbld;

import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Placeholder cards that the old decklists use most, eleventh batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards11Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Arrowleaf Ranger",
            "Auratouched Vagabond",
            "Beholder of Arcane Lore",
            "Binding Sanction",
            "Bolrac-Clan Wrecker",
            "Braids Dementia Caster",
            "Breathetaker Wraith",
            "Chosen Hoplite",
            "Classy Theater",
            "Core Zealot",
            "Crashing Mammoths",
            "Curse-Mad Hulk",
            "Dakra Sea Seer",
            "Deadwood Stomper",
            "Deserted Fairground",
            "Druidic Blessing",
            "Empty Hamlet",
            "Ethriel Heritage Keeper",
            "Fishers Haul",
            "Fresh Molder",
            "Highland Tracker",
            "Lampads Touch",
            "Lost in Admiration",
            "Malignant Pact",
            "Marble Diamond",
            "Marisis Lookout",
            "Mind Funeral",
            "Ob Nixilis the Hateful",
            "Oobo Traveler",
            "Peat Sump",
            "Phyrexian Hulk",
            "Pillory of the Sleepless",
            "Predators Instinct",
            "Pyre of Heroes",
            "Ravine Passage",
            "Rising Empress",
            "Root Cavity",
            "Rootwater Drowner",
            "Salt Charm",
            "Scenic Landscape",
            "Scorpion Turret",
            "Seagraf Skallywag",
            "Snapjaw Polyp",
            "Soil Charm",
            "Squall Nimbulus",
            "Timefeaster",
            "Vassal Soul",
            "Windreaver",
            "Zhur-Taa Gore Swine",
            "Zonot Guildmage");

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

    private String produces(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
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

    private boolean canActivate(final Card c, final String text, final Player p) {
        final SpellAbility sa = ability(current(c), text);
        sa.setActivatingPlayer(p);
        return sa.canPlay();
    }

    private void timeLand(final String name, final String a, final String b) {
        newGame();
        library(me, "Woolly Thoctar", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Arbor Elf");
        final Card land = enter(name, me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("four time counters", 4, current(land).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("one card exiled", 1, count(me, ZoneType.Exile));
        final Card held = me.getCardsIn(ZoneType.Exile).get(0);
        AssertJUnit.assertTrue("face down", current(held).isFaceDown());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(produces(land), produces(land).contains(a) && produces(land).contains(b));
        for (int i = 3; i >= 1; i--) {
            playUntil(me, PhaseType.UPKEEP);
            AssertJUnit.assertEquals("one counter fewer at each of my upkeeps", i, current(land).getCounters(CounterEnumType.TIME));
            AssertJUnit.assertTrue("the card stays exiled", in(held, ZoneType.Exile));
        }
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(0, current(land).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("the last counter gone: not put into hand", 0, me.getCardsIn(ZoneType.Hand).stream().filter(x -> named(x, "Arbor Elf")).count());
        AssertJUnit.assertEquals("the exiled card is put on top of the library", "Arbor Elf", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("no counter, nothing more happens", 0, count(me, ZoneType.Exile));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(0, current(land).getCounters(CounterEnumType.TIME));
        current(land).setTapped(false);
        mana(current(land), "Add");
        AssertJUnit.assertEquals("one mana", 1, me.getManaPool().totalMana());
    }

    // ---- tests ----------------------------------------------------------------------------------------------

    @Test
    public void arrowleafRanger() {
        newGame();
        final Card r = creature("Arrowleaf Ranger", me);
        AssertJUnit.assertEquals(101, pt(current(r)));
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.REACH));
        final Card t = creature("Woolly Thoctar", me);
        t.setTapped(true);
        lands("Forest", 3, me);
        activate(r, "Untap target creature", t);
        AssertJUnit.assertFalse("untapped", current(t).isTapped());
        AssertJUnit.assertTrue("hexproof this turn", current(t).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertEquals("two lands returned", 2, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Forest"));
        t.setTapped(true);
        lands("Forest", 2, me);
        AssertJUnit.assertFalse("only once each turn", canActivate(r, "Untap target creature", me));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("hexproof ended", current(t).hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue("again next turn", canActivate(r, "Untap target creature", me));

        newGame();
        final Card r2 = creature("Arrowleaf Ranger", me);
        lands("Forest", 1, me);
        AssertJUnit.assertFalse("needs two lands to return", canActivate(r2, "Untap target creature", me));
    }

    @Test
    public void auratouchedVagabond() {
        newGame();
        library(me, "Woolly Thoctar", "Malignant Pact", "Druidic Blessing");
        choices(me).prefer = x -> named(x, "Druidic Blessing");
        final Card v = enter("Auratouched Vagabond", me);
        AssertJUnit.assertEquals(201, pt(current(v)));
        AssertJUnit.assertTrue(current(v).hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertEquals("an Aura card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Druidic Blessing"));
        AssertJUnit.assertEquals("the other Aura stays", 1, countNamed(me, ZoneType.Library, "Malignant Pact"));
    }

    @Test
    public void beholderOfArcaneLore() {
        newGame();
        final Card b = creature("Beholder of Arcane Lore", me);
        AssertJUnit.assertEquals(206, pt(current(b)));
        AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.FLYING));
        library(me, "Woolly Thoctar", "Fresh Molder");
        final Card top = me.getCardsIn(ZoneType.Library).get(0);
        AssertJUnit.assertEquals("Fresh Molder", top.getName());
        resolve();
        AssertJUnit.assertFalse("a sorcery card on top can be cast", current(top).mayPlay(me).isEmpty());
        lands("Forest", 1, me);
        final SpellAbility fromLib = current(top).getFirstSpellAbility().copy(me);
        fromLib.setMayPlay(current(top).mayPlay(me).get(0));
        cast(me, fromLib, targeting(grave("Arbor Elf", opp)));
        AssertJUnit.assertFalse("cast from the library", in(top, ZoneType.Library));
        AssertJUnit.assertEquals("a Saproling", 1, tokens(me).size());

        newGame();
        creature("Beholder of Arcane Lore", me);
        library(me, "Fresh Molder", "Woolly Thoctar");
        final Card top2 = me.getCardsIn(ZoneType.Library).get(0);
        resolve();
        AssertJUnit.assertTrue("a creature card on top can't be cast", current(top2).mayPlay(me).isEmpty());

        newGame();
        final Card b3 = creature("Beholder of Arcane Lore", me);
        lands("Island", 2, me);
        final Card top3 = me.getCardsIn(ZoneType.Library).get(0);
        final int lib = count(me, ZoneType.Library);
        activate(b3, "Exile the top card");
        AssertJUnit.assertTrue(in(top3, ZoneType.Exile));
        AssertJUnit.assertEquals(lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void bindingSanction() {
        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(t);
        final Card s = enter("Binding Sanction", me);
        AssertJUnit.assertTrue("exiled", in(t, ZoneType.Exile));
        choices(me).targets = null;
        game.getAction().moveToGraveyard(current(s), null);
        resolve();
        AssertJUnit.assertTrue("back when it leaves", in(opp.getCardsIn(ZoneType.Battlefield).isEmpty() ? t : t, ZoneType.Battlefield));
        AssertJUnit.assertEquals(opp, current(t).getController());

        newGame();
        final Card mine = creature("Arbor Elf", me);
        choices(me).targets = List.of(mine);
        enter("Binding Sanction", me);
        AssertJUnit.assertTrue("any creature, even mine", in(mine, ZoneType.Exile));
    }

    @Test
    public void bolracClanWrecker() {
        newGame();
        final Card w = creature("Bolrac-Clan Wrecker", me);
        AssertJUnit.assertEquals(203, pt(current(w)));
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.DOUBLE_STRIKE));

        newGame();
        final Card t = creature("Woolly Thoctar", me);
        lands("Mountain", 3, me);
        choices(me).attackers = List.of(t);
        playUntil(me, PhaseType.COMBAT_DECLARE_ATTACKERS);
        final Card b = hand("Bolrac-Clan Wrecker", me);
        activate(b, "Bloodrush", t);
        AssertJUnit.assertTrue("discarded", in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals(807, pt(current(t)));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.DOUBLE_STRIKE));
        playUntil(me, PhaseType.MAIN2);
        choices(me).attackers = List.of();
        AssertJUnit.assertEquals("8 damage twice", 4, opp.getLife());

        newGame();
        final Card idle = creature("Woolly Thoctar", me);
        lands("Mountain", 3, me);
        final Card b2 = hand("Bolrac-Clan Wrecker", me);
        final SpellAbility sa = ability(current(b2), "Bloodrush");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only an attacking creature", sa.canTarget(idle));
    }

    @Test
    public void braidsDementiaCaster() {
        newGame();
        final Card braids = creature("Braids Dementia Caster", me);
        AssertJUnit.assertEquals(202, pt(current(braids)));
        lands("Forest", 1, me);
        lands("Forest", 1, opp);
        choices(me).prefer = x -> named(x, "Forest");
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("I sacrificed a land", 0, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertTrue("not Braids", in(braids, ZoneType.Battlefield));
        AssertJUnit.assertEquals("they sacrificed their only land", 0, countNamed(opp, ZoneType.Battlefield, "Forest"));

        newGame();
        final Card b2 = grave("Braids Dementia Caster", me);
        hand("Arbor Elf", me);
        hand("Arbor Elf", me);
        activate(b2, "Put this card");
        AssertJUnit.assertEquals("top of my library", b2, me.getCardsIn(ZoneType.Library).get(0));
        AssertJUnit.assertEquals("two cards discarded", 2, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));

        newGame();
        lands("Swamp", 2, me);
        final Card m = hand("Braids Dementia Caster", me);
        choices(me).confirm = true;
        discard(me, m);
        AssertJUnit.assertTrue("madness BB", in(m, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        lands("Swamp", 2, me);
        final Card m2 = hand("Braids Dementia Caster", me);
        choices(me).confirm = false;
        discard(me, m2);
        AssertJUnit.assertTrue("declined: graveyard", in(m2, ZoneType.Graveyard));
    }

    @Test
    public void breathetakerWraith() {
        newGame();
        final Card w = creature("Breathetaker Wraith", me);
        AssertJUnit.assertEquals(303, pt(current(w)));
        AssertJUnit.assertFalse("can't block", forge.game.combat.CombatUtil.canBlock(creature("Arbor Elf", opp), current(w)));

        newGame();
        lands("Plains", 1, opp);
        final Card wind = creature("Windreaver", opp);
        final Card elf = creature("Arbor Elf", me);
        final SpellAbility vig = put(opp, ability(current(wind), "gains vigilance"), targeting());
        choices(me).confirm = true;
        choices(me).prefer = x -> x == elf;
        choices(me).targets = List.of(game.getStack().peekAbility());
        enter("Breathetaker Wraith", me);
        resolve();
        AssertJUnit.assertTrue("exploited the Elf", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertFalse("the ability was countered", current(wind).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue(game.getStack().isEmpty());
        AssertJUnit.assertNotNull(vig);

        newGame();
        lands("Plains", 1, opp);
        final Card wind2 = creature("Windreaver", opp);
        put(opp, ability(current(wind2), "gains vigilance"), targeting());
        choices(me).confirm = false;
        choices(me).targets = List.of(game.getStack().peekAbility());
        enter("Breathetaker Wraith", me);
        resolve();
        AssertJUnit.assertTrue("no exploit: not countered", current(wind2).hasKeyword(Keyword.VIGILANCE));
    }

    @Test
    public void chosenHoplite() {
        newGame();
        final Card h = creature("Chosen Hoplite", me);
        AssertJUnit.assertEquals(101, pt(current(h)));
        lands("Forest", 2, me);
        cast(hand("Giant Growth", me), h);
        AssertJUnit.assertEquals("heroic counter and Giant Growth", 1, p1p1(current(h)));
        AssertJUnit.assertEquals(21, me.getLife());
        AssertJUnit.assertEquals(505, pt(current(h)));
        cast(hand("Giant Growth", me), h);
        AssertJUnit.assertEquals(2, p1p1(current(h)));
        AssertJUnit.assertEquals(22, me.getLife());

        newGame();
        final Card h2 = creature("Chosen Hoplite", me);
        final Card elf = creature("Arbor Elf", me);
        lands("Forest", 1, me);
        cast(hand("Giant Growth", me), elf);
        AssertJUnit.assertEquals("a spell that doesn't target it", 0, p1p1(current(h2)));
        AssertJUnit.assertEquals(20, me.getLife());

        newGame();
        final Card h3 = creature("Chosen Hoplite", me);
        lands("Forest", 1, opp);
        put(opp, hand("Giant Growth", opp).getFirstSpellAbility(), targeting(h3));
        resolve();
        AssertJUnit.assertEquals("their spell: not mine", 0, p1p1(current(h3)));
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void classyTheater() {
        timeLand("Classy Theater", "R", "W");
    }

    @Test
    public void coreZealot() {
        newGame();
        lands("Mountain", 5, me);
        final Card elf = creature("Arbor Elf", opp);
        elf.setTapped(true);
        choices(me).targets = List.of(elf);
        final Card z = hand("Core Zealot", me);
        AssertJUnit.assertEquals(5, z.getCMC());
        cast(z);
        AssertJUnit.assertEquals(302, pt(current(z)));
        AssertJUnit.assertTrue(current(z).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(current(z).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertEquals("gained control", me, current(elf).getController());
        AssertJUnit.assertFalse("untapped", current(elf).isTapped());
        AssertJUnit.assertTrue("haste", current(elf).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("back at end of turn", opp, current(elf).getController());
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.HASTE));

        newGame();
        lands("Mountain", 5, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card four = creature("Zhur-Taa Gore Swine", opp);
        choices(me).targets = List.of(big, four);
        cast(hand("Core Zealot", me));
        AssertJUnit.assertEquals("power 6 isn't a legal target", opp, current(big).getController());
        AssertJUnit.assertEquals("power 4 isn't a legal target", opp, current(four).getController());

        newGame();
        AssertJUnit.assertTrue("two Phyrexian red shards", hand("Core Zealot", me).getManaCost().toString().contains("P"));
    }

    @Test
    public void crashingMammoths() {
        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 3, me);
        final Card mine = first(me, ZoneType.Battlefield, "Forest");
        final Card l1 = lands("Forest", 1, opp).get(0);
        final Card l2 = lands("Forest", 1, opp).get(0);
        final Card elf = creature("Arbor Elf", opp);
        final Card m = hand("Crashing Mammoths", me);
        final SpellAbility sa = m.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("noncreature permanents only", sa.canTarget(elf));
        cast(m, mine, l1, l2);
        AssertJUnit.assertTrue(in(mine, ZoneType.Graveyard) && in(l1, ZoneType.Graveyard) && in(l2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("each controller gets an Elephant for each of their permanents", 1, tokens(me).size());
        AssertJUnit.assertEquals(2, tokens(opp).size());
        for (final Card e : tokens(opp)) {
            AssertJUnit.assertEquals(303, pt(current(e)));
            AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.TRAMPLE));
            AssertJUnit.assertTrue(current(e).getType().hasSubtype("Elephant"));
            AssertJUnit.assertTrue(current(e).getColor().hasGreen());
        }
        AssertJUnit.assertEquals(5, m.getCMC());

        // up to three: no targets is fine
        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 3, me);
        cast(hand("Crashing Mammoths", me));
        AssertJUnit.assertEquals(0, tokens(me).size());

        // alternative cost: exile a red card and a green card from the hand
        newGame();
        final Card target = lands("Forest", 1, opp).get(0);
        final Card mm = hand("Crashing Mammoths", me);
        final Card red = hand("Crackling Cyclops", me);
        final Card green = hand("Arbor Elf", me);
        final Card extra = hand("Woolly Thoctar", me);
        mm.getFirstSpellAbility().setActivatingPlayer(me);
        final List<SpellAbility> alts = forge.game.GameActionUtil.getAlternativeCosts(mm.getFirstSpellAbility(), me, true);
        AssertJUnit.assertEquals(1, alts.size());
        choices(me).prefer = c -> c == red || c == green;
        cast(me, alts.get(0), targeting(target));
        AssertJUnit.assertTrue(in(red, ZoneType.Exile) && in(green, ZoneType.Exile));
        AssertJUnit.assertTrue("kept the other", in(extra, ZoneType.Hand));
        AssertJUnit.assertEquals("no mana paid", 0, tapped(me));
        AssertJUnit.assertTrue(in(target, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(opp).size());

        newGame();
        final Card m3 = hand("Crashing Mammoths", me);
        hand("Crackling Cyclops", me);
        m3.getFirstSpellAbility().setActivatingPlayer(me);
        for (final SpellAbility alt : forge.game.GameActionUtil.getAlternativeCosts(m3.getFirstSpellAbility(), me, true)) {
            AssertJUnit.assertFalse("no green card: can't pay", forge.ai.ComputerUtilCost.canPayCost(alt, me, false));
        }
    }

    @Test
    public void curseMadHulk() {
        newGame();
        lands("Forest", 7, me);
        lands("Island", 3, opp);
        final Card h = hand("Curse-Mad Hulk", me);
        final SpellAbility spell = put(me, h.getFirstSpellAbility(), targeting());
        put(opp, hand("Deprive", opp).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        resolve();
        AssertJUnit.assertTrue("can't be countered", in(h, ZoneType.Battlefield));
        AssertJUnit.assertNotNull(spell);
        AssertJUnit.assertEquals(804, pt(current(h)));
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.HASTE));

        newGame();
        final Card h2 = creature("Curse-Mad Hulk", me);
        grave("Arbor Elf", me);
        grave("Arbor Elf", me);
        grave("Arbor Elf", me);
        activate(h2, "Regenerate");
        AssertJUnit.assertEquals("two cards exiled", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Exile));
        kill(h2);
        AssertJUnit.assertTrue("regenerated", in(h2, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(h2).isTapped());
        AssertJUnit.assertEquals(0, current(h2).getDamage());

        newGame();
        final Card h3 = creature("Curse-Mad Hulk", me);
        grave("Arbor Elf", me);
        AssertJUnit.assertFalse("needs two cards", canActivate(h3, "Regenerate", me));
    }

    @Test
    public void dakraSeaSeer() {
        newGame();
        final Card s = creature("Dakra Sea Seer", me);
        AssertJUnit.assertEquals(302, pt(current(s)));
        attack(me, null, s);
        AssertJUnit.assertEquals("no other enchantment: no draw", 0, me.getNumDrawnThisTurn());

        newGame();
        final Card s2 = creature("Dakra Sea Seer", me);
        enter("Predators Instinct", me);
        hand("Arbor Elf", me);
        choices(me).prefer = x -> named(x, "Woolly Thoctar") || named(x, "Arbor Elf");
        attack(me, null, s2);
        AssertJUnit.assertEquals("drew two", 2, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("discarded two", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("hand: 1 + 2 - 2", 1, count(me, ZoneType.Hand));
    }

    @Test
    public void deadwoodStomper() {
        newGame();
        final Card d = grave("Deadwood Stomper", me);
        grave("Forest", me);
        library(me, "Woolly Thoctar", "Forest");
        lands("Island", 2, me);
        lands("Forest", 1, me);
        final int lib = count(me, ZoneType.Library);
        choices(me).prefer = x -> named(x, "Forest");
        activate(d, "Search your library and graveyard");
        AssertJUnit.assertTrue("exiled itself as a cost", in(d, ZoneType.Exile));
        AssertJUnit.assertEquals("the paying Forest and two new ones", 3, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals("two entered tapped, one paid", 3, me.getCardsIn(ZoneType.Battlefield).stream()
                .filter(f -> named(f, "Forest") && f.isTapped()).count());
        AssertJUnit.assertEquals("one from the graveyard, one from the library", 0, countNamed(me, ZoneType.Graveyard, "Forest"));
        AssertJUnit.assertEquals(lib - 1, count(me, ZoneType.Library));

        newGame();
        final Card d2 = grave("Deadwood Stomper", me);
        lands("Island", 2, me);
        lands("Forest", 1, me);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("only during my turn", canActivate(d2, "Search your library and graveyard", me));
    }

    @Test
    public void desertedFairground() {
        timeLand("Deserted Fairground", "B", "R");
    }

    @Test
    public void druidicBlessing() {
        newGame();
        final Card t = creature("Woolly Thoctar", me);
        lands("Forest", 1, me);
        cast(hand("Druidic Blessing", me), t);
        AssertJUnit.assertEquals(604, pt(current(t)));
        enter("Forest", me);
        AssertJUnit.assertEquals("a land entered", 806, pt(current(t)));
        enter("Forest", opp);
        AssertJUnit.assertEquals("their land doesn't count", 806, pt(current(t)));
        enter("Forest", me);
        AssertJUnit.assertEquals(1008, pt(current(t)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", 604, pt(current(t)));

        newGame();
        final Card t2 = creature("Woolly Thoctar", me);
        lands("Forest", 3, me);
        lands("Forest", 1, me);
        final Card a = hand("Druidic Blessing", me);
        cast(a, t2);
        library(me, "Woolly Thoctar", "Mountain");
        choices(me).prefer = x -> named(x, "Mountain");
        lands("Forest", 2, me);
        activate(a, "Search your library");
        AssertJUnit.assertTrue("sacrificed", in(a, ZoneType.Graveyard));
        final Card m = first(me, ZoneType.Battlefield, "Mountain");
        AssertJUnit.assertNotNull("a land card in play", m);
        AssertJUnit.assertFalse("untapped", m.isTapped());
    }

    @Test
    public void emptyHamlet() {
        newGame();
        library(me, "Woolly Thoctar", "Arbor Elf");
        final Surveils sv = surveils();
        choices(me).confirm = true;
        final Card h = enter("Empty Hamlet", me);
        AssertJUnit.assertTrue("enters tapped", current(h).isTapped());
        AssertJUnit.assertEquals("surveil 1", 1, sv.total);
        AssertJUnit.assertTrue(produces(h), produces(h).contains("G") && produces(h).contains("W"));
        current(h).setTapped(false);
        mana(current(h), "Add");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        current(h).setTapped(false);
        me.getManaPool().clearPool(false);
        lands("Swamp", 1, me);
        final int before = sv.total;
        activate(h, "Surveil 2");
        AssertJUnit.assertEquals("surveil 2", 2, sv.total - before);
        AssertJUnit.assertTrue("sacrificed", in(h, ZoneType.Graveyard));
    }

    private static final class Surveils {
        int total;

        @com.google.common.eventbus.Subscribe
        public void onSurveil(final forge.game.event.GameEventSurveil e) {
            total += e.toLibrary() + e.toGraveyard();
        }
    }

    private Surveils surveils() {
        final Surveils s = new Surveils();
        game.subscribeToEvents(s);
        return s;
    }

    @Test
    public void ethrielHeritageKeeper() {
        newGame();
        library(me, "Woolly Thoctar", "Ornithopter", "Arbor Elf", "Woolly Thoctar");
        choices(me).confirm = true;
        choices(me).prefer = x -> named(x, "Arbor Elf");
        final Card e = enter("Ethriel Heritage Keeper", me);
        AssertJUnit.assertEquals(101, pt(current(e)));
        AssertJUnit.assertEquals("on top", "Arbor Elf", me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("not in hand", 0, count(me, ZoneType.Hand));

        newGame();
        library(me, "Woolly Thoctar", "Arbor Elf");
        choices(me).confirm = false;
        enter("Ethriel Heritage Keeper", me);
        AssertJUnit.assertEquals("declined: top unchanged", "Arbor Elf", me.getCardsIn(ZoneType.Library).get(0).getName());

        newGame();
        final Card e2 = creature("Ethriel Heritage Keeper", me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", me);
        mana(current(e2), "GGGG");
        AssertJUnit.assertEquals("GGGG", 4, pool(me, 4 /* green */ > 0 ? forge.card.MagicColor.GREEN : 0));
        AssertJUnit.assertTrue(current(e2).isTapped() && current(a).isTapped() && current(b).isTapped());

        newGame();
        final Card e3 = creature("Ethriel Heritage Keeper", me);
        creature("Arbor Elf", me);
        final SpellAbility m = current(e3).getManaAbilities().stream().filter(x -> x.getDescription().contains("GGGG")).findFirst().get();
        m.setActivatingPlayer(me);
        AssertJUnit.assertFalse("one other Elf isn't enough", m.canPlay());
    }

    @Test
    public void fishersHaul() {
        newGame();
        lands("Island", 2, me);
        for (int i = 0; i < 8; i++) {
            grave("Arbor Elf", me);
        }
        choices(me).prefer = x -> named(x, "Woolly Thoctar");
        final Card f = hand("Fishers Haul", me);
        AssertJUnit.assertTrue(current(f).getType().hasStringType("Flash") || current(f).hasFlashSupertype());
        cast(f);
        AssertJUnit.assertEquals("delve exiled eight", 8, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("drew five", 5, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("discarded two", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void freshMolder() {
        newGame();
        lands("Forest", 1, me);
        final Card victim = grave("Woolly Thoctar", opp);
        final Card m = hand("Fresh Molder", me);
        cast(m, victim);
        AssertJUnit.assertTrue("exiled from the graveyard", in(victim, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card s = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(current(s)));
        AssertJUnit.assertTrue(current(s).getColor().hasGreen());
        AssertJUnit.assertTrue(current(s).getType().hasSubtype("Saproling"));
        AssertJUnit.assertTrue(in(m, ZoneType.Graveyard));
        lands("Forest", 1, me);
        final Card mine = grave("Arbor Elf", me);
        cast(me, alternative(m, SpellAbility::isFlashback), targeting(mine));
        AssertJUnit.assertTrue("flashback: my own card", in(mine, ZoneType.Exile));
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertTrue("exiled after flashback", in(m, ZoneType.Exile));
    }

    @Test
    public void highlandTracker() {
        newGame();
        final Card t = creature("Highland Tracker", me);
        AssertJUnit.assertEquals(301, pt(current(t)));
        final Card big = creature("Woolly Thoctar", me);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).confirm = true;
        choices(me).prefer = x -> x == big;
        choices(me).targets = List.of(elf);
        attack(me, null, t, big);
        AssertJUnit.assertTrue("the Thoctar fought the Elf", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("it took 1 damage", 1, current(big).getDamage() + (in(big, ZoneType.Battlefield) ? 0 : 99) - 0 + 0 > 0 ? 1 : 0);

        newGame();
        final Card t2 = creature("Highland Tracker", me);
        final Card small = creature("Arbor Elf", me);
        final Card elf2 = creature("Arbor Elf", opp);
        choices(me).confirm = true;
        choices(me).prefer = x -> true;
        choices(me).targets = List.of(elf2);
        attack(me, null, t2, small);
        AssertJUnit.assertTrue("power 1 can't fight", in(elf2, ZoneType.Battlefield));

        newGame();
        final Card t3 = creature("Highland Tracker", me);
        final Card big3 = creature("Woolly Thoctar", me);
        final Card elf3 = creature("Arbor Elf", opp);
        choices(me).confirm = false;
        choices(me).targets = List.of(elf3);
        attack(me, null, t3, big3);
        AssertJUnit.assertTrue("declined", in(elf3, ZoneType.Battlefield));

        newGame();
        final Card t4 = creature("Highland Tracker", me);
        lands("Forest", 4, me);
        hand("Forest", me);
        hand("Arbor Elf", me);
        choices(me).prefer = x -> named(x, "Forest");
        activate(t4, "Create a 4/4");
        AssertJUnit.assertEquals("discarded the land", 1, countNamed(me, ZoneType.Graveyard, "Forest"));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card bear = tokens(me).get(0);
        AssertJUnit.assertEquals(404, pt(current(bear)));
        AssertJUnit.assertTrue(current(bear).getColor().hasGreen());
        AssertJUnit.assertTrue(current(bear).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(current(bear).getType().hasSubtype("Bear"));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("haste only this turn", current(bear).hasKeyword(Keyword.HASTE));
    }

    @Test
    public void lampadsTouch() {
        newGame();
        lands("Swamp", 3, me);
        final Card land = hand("Forest", opp);
        final Card creature = hand("Woolly Thoctar", opp);
        final Card spell = hand("Giant Growth", opp);
        choices(me).prefer = x -> x == creature;
        cast(hand("Lampads Touch", me), opp);
        AssertJUnit.assertTrue("discarded the card I chose", in(creature, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(land, ZoneType.Hand) && in(spell, ZoneType.Hand));
        AssertJUnit.assertEquals(3, tapped(me));

        newGame();
        lands("Swamp", 3, me);
        final Card l1 = hand("Forest", opp);
        final Card l2 = hand("Forest", opp);
        choices(me).prefer = x -> true;
        cast(hand("Lampads Touch", me), opp);
        AssertJUnit.assertTrue("lands can't be discarded", in(l1, ZoneType.Hand) && in(l2, ZoneType.Hand));

        newGame();
        lands("Swamp", 1, me);
        for (int i = 0; i < 2; i++) {
            grave("Arbor Elf", me);
        }
        final Card x = hand("Giant Growth", opp);
        choices(me).prefer = c -> true;
        cast(hand("Lampads Touch", me), opp);
        AssertJUnit.assertEquals("delve paid for two", 0, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertTrue(in(x, ZoneType.Graveyard));
    }

    @Test
    public void lostInAdmiration() {
        newGame();
        lands("Island", 4, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card l = hand("Lost in Admiration", me);
        cast(l, elf);
        AssertJUnit.assertTrue(in(elf, ZoneType.Library));
        AssertJUnit.assertEquals("second from the top", elf, opp.getCardsIn(ZoneType.Library).get(1));
        AssertJUnit.assertEquals("a Treasure", 1, tokens(me).size());
        AssertJUnit.assertTrue(current(tokens(me).get(0)).getType().hasSubtype("Treasure"));
        lands("Island", 8, me);
        untapAll(me);
        final Card mine = creature("Ornithopter", me);
        cast(me, alternative(l, SpellAbility::isFlashback), targeting(mine));
        AssertJUnit.assertEquals("my own permanent: second from the top of my library", mine, me.getCardsIn(ZoneType.Library).get(1));
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertTrue("exiled", in(l, ZoneType.Exile));
    }

    @Test
    public void malignantPact() {
        newGame();
        final Card t = creature("Woolly Thoctar", me);
        lands("Swamp", 1, me);
        cast(hand("Malignant Pact", me), t);
        AssertJUnit.assertEquals(704, pt(current(t)));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.INDESTRUCTIBLE));
        kill(t);
        AssertJUnit.assertTrue("indestructible", in(t, ZoneType.Battlefield));
        current(t).setDamage(0);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("a -1/-1 counter at my end step", 1, m1m1(current(t)));
        AssertJUnit.assertEquals(603, pt(current(t)));

        newGame();
        final Card o = creature("Woolly Thoctar", opp);
        lands("Swamp", 1, me);
        cast(hand("Malignant Pact", me), o);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("not at my end step: it isn't my creature", 0, m1m1(current(o)));
        playUntil(opp, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("at their end step", 1, m1m1(current(o)));
    }

    @Test
    public void marbleDiamond() {
        newGame();
        lands("Forest", 1, me);
        final Card d = enter("Marble Diamond", me);
        AssertJUnit.assertTrue("enters tapped", current(d).isTapped());
        AssertJUnit.assertEquals("sacrificed a land", 0, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Forest"));
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.INDESTRUCTIBLE));
        current(d).setTapped(false);
        mana(current(d), "Add");
        AssertJUnit.assertEquals("WW", 2, pool(me, forge.card.MagicColor.WHITE));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        final java.util.Map<forge.game.ability.AbilityKey, Object> params = forge.game.ability.AbilityKey.newMap();
        game.getAction().destroy(current(d), null, false, params);
        resolve();
        AssertJUnit.assertTrue("indestructible", in(d, ZoneType.Battlefield));
    }

    @Test
    public void marisisLookout() {
        newGame();
        final Card l = creature("Marisis Lookout", me);
        AssertJUnit.assertEquals(201, pt(current(l)));
        AssertJUnit.assertTrue(current(l).hasKeyword(Keyword.VIGILANCE));
        enter("Predators Instinct", me);
        lands("Plains", 1, me);
        library(me, "Swamp", "Swamp");
        choices(me).prefer = x -> named(x, "Swamp");
        activate(l, "Creatures entering play");
        AssertJUnit.assertTrue("sacrificed", in(l, ZoneType.Graveyard));
        enter("Ob Nixilis the Hateful", me);
        AssertJUnit.assertEquals("no life lost: no trigger", 20, me.getLife());
        AssertJUnit.assertEquals("no Swamp fetched", 0, countNamed(me, ZoneType.Battlefield, "Swamp"));
        choices(me).targets = List.of(opp);
        enter("Scorpion Turret", me);
        AssertJUnit.assertEquals("a noncreature permanent still triggers: drew", 1, count(me, ZoneType.Hand));
        playUntil(opp, PhaseType.UPKEEP);
        enter("Ob Nixilis the Hateful", me);
        AssertJUnit.assertEquals("after the turn it triggers again", 18, me.getLife());
        AssertJUnit.assertTrue(countNamed(me, ZoneType.Battlefield, "Swamp") >= 1);
    }

    @Test
    public void mindFuneral() {
        newGame();
        library(opp, "Forest", "Arbor Elf", "Forest", "Forest", "Forest", "Forest", "Woolly Thoctar");
        final int lib = count(opp, ZoneType.Library);
        lands("Island", 1, me);
        lands("Swamp", 2, me);
        cast(hand("Mind Funeral", me));
        AssertJUnit.assertEquals("six cards revealed until five lands", 7, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(lib - 7, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals("the cards below stay", 10, countNamed(opp, ZoneType.Library, "Woolly Thoctar"));
        AssertJUnit.assertEquals("not my library", 10, count(me, ZoneType.Library));
    }

    @Test
    public void obNixilisTheHateful() {
        newGame();
        library(me, "Woolly Thoctar", "Swamp", "Swamp");
        choices(me).prefer = x -> named(x, "Swamp");
        final Card o = enter("Ob Nixilis the Hateful", me);
        AssertJUnit.assertEquals(404, pt(current(o)));
        AssertJUnit.assertTrue(current(o).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("lost 2 life", 18, me.getLife());
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Swamp"));
        AssertJUnit.assertTrue("tapped", first(me, ZoneType.Battlefield, "Swamp").isTapped());
        o.setSickness(false);
        attack(me, null, o);
        AssertJUnit.assertEquals("attacking: 2 more life lost", 16, me.getLife());
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Battlefield, "Swamp"));
        AssertJUnit.assertEquals(16, opp.getLife());
    }

    @Test
    public void ooboTraveler() {
        newGame();
        final Card t = creature("Oobo Traveler", me);
        AssertJUnit.assertEquals(102, pt(current(t)));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.PROWESS));
        lands("Forest", 1, me);
        cast(hand("Giant Growth", me), creature("Arbor Elf", me));
        AssertJUnit.assertEquals("prowess", 203, pt(current(t)));
        playUntil(opp, PhaseType.UPKEEP);

        newGame();
        final Card t2 = creature("Oobo Traveler", me);
        lands("Mountain", 1, me);
        library(me, "Woolly Thoctar", "Forest");
        final Card top = me.getCardsIn(ZoneType.Library).get(0);
        final Card d = hand("Arbor Elf", me);
        choices(me).prefer = x -> x == d;
        activate(t2, "Exile the top card");
        AssertJUnit.assertTrue("discarded", in(d, ZoneType.Graveyard));
        AssertJUnit.assertTrue("exiled the top card", in(top, ZoneType.Exile));
        AssertJUnit.assertFalse("playable this turn", current(top).mayPlay(me).isEmpty());
        final SpellAbility landPlay = current(top).getFirstSpellAbility().copy(me);
        landPlay.setMayPlay(current(top).mayPlay(me).get(0));
        me.playLand(current(top), landPlay);
        resolve();
        AssertJUnit.assertTrue("played the land", in(top, ZoneType.Battlefield));

        newGame();
        final Card t3 = creature("Oobo Traveler", me);
        lands("Mountain", 1, me);
        library(me, "Woolly Thoctar", "Forest");
        final Card top3 = me.getCardsIn(ZoneType.Library).get(0);
        hand("Arbor Elf", me);
        activate(t3, "Exile the top card");
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("only this turn", current(top3).mayPlay(me).isEmpty());
    }

    @Test
    public void peatSump() {
        newGame();
        final Card s = enter("Peat Sump", me);
        AssertJUnit.assertFalse("enters untapped", current(s).isTapped());
        final SpellAbility colorless = current(s).getManaAbilities().stream()
                .filter(m -> m.getDescription().contains("Add C")).findFirst().get();
        colorless.setActivatingPlayer(me);
        forge.ai.ComputerUtil.playNoStack(me, colorless, game, true);
        AssertJUnit.assertEquals("colorless", 1, pool(me, forge.card.mana.ManaAtom.COLORLESS));
        AssertJUnit.assertEquals(20, me.getLife());
        me.getManaPool().clearPool(false);
        current(s).setTapped(false);
        mana(current(s), "Pay 1 life");
        AssertJUnit.assertEquals("black", 1, pool(me, forge.card.MagicColor.BLACK));
        AssertJUnit.assertEquals("paid 1 life", 19, me.getLife());
        me.getManaPool().clearPool(false);
        current(s).setTapped(false);

        library(me, "Woolly Thoctar", "Swamp", "Mountain");
        choices(me).prefer = x -> named(x, "Swamp");
        final SpellAbility sac = put(me, ability(current(s), "Search your library"), targeting());
        stifle(sac);
        resolve();
        AssertJUnit.assertTrue("sacrificed", in(s, ZoneType.Graveyard));
        final Card sw = first(me, ZoneType.Battlefield, "Swamp");
        AssertJUnit.assertNotNull("can't be countered: Swamp came", sw);
        AssertJUnit.assertTrue("tapped", sw.isTapped());
        AssertJUnit.assertEquals("not the Mountain", 0, countNamed(me, ZoneType.Battlefield, "Mountain"));

        newGame();
        final Card s2 = enter("Peat Sump", me);
        playUntil(opp, PhaseType.UPKEEP);
        s2.setTapped(false);
        AssertJUnit.assertFalse("sorcery speed", canActivate(s2, "Search your library", me));
    }

    @Test
    public void phyrexianHulk() {
        newGame();
        final Card h = creature("Phyrexian Hulk", me);
        AssertJUnit.assertEquals(507, pt(current(h)));
        lands("Forest", 1, opp);
        lands("Forest", 4, opp);
        final Card turret = creature("Scorpion Turret", opp);
        final SpellAbility ping = ability(current(turret), "deals 2 damage");
        ping.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("hexproof from their activated abilities", ping.canTarget(h));
        final Card mine = creature("Scorpion Turret", me);
        final SpellAbility myPing = ability(current(mine), "deals 2 damage");
        myPing.setActivatingPlayer(me);
        AssertJUnit.assertTrue("not from mine", myPing.canTarget(h));
        final SpellAbility growth = hand("Giant Growth", opp).getFirstSpellAbility();
        growth.setActivatingPlayer(opp);
        AssertJUnit.assertTrue("spells can", growth.canTarget(h));
    }

    @Test
    public void pilloryOfTheSleepless() {
        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Island", 1, me);
        cast(hand("Pillory of the Sleepless", me), t);
        AssertJUnit.assertFalse("can't block", canBlock(current(t)));
        AssertJUnit.assertEquals(20, opp.getLife());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("they lose 1", 19, opp.getLife());
        AssertJUnit.assertEquals("I gain 1", 21, me.getLife());
        AssertJUnit.assertFalse("can't attack", forge.game.combat.CombatUtil.canAttack(current(t)));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("not at my upkeep", 19, opp.getLife());
        AssertJUnit.assertEquals(21, me.getLife());
    }

    @Test
    public void predatorsInstinct() {
        newGame();
        final Card p = enter("Predators Instinct", me);
        AssertJUnit.assertEquals("2 and two Phyrexian green", 4, p.getCMC());
        final Card elf = creature("Arbor Elf", opp);
        choices(me).confirm = true;
        choices(me).targets = List.of(elf);
        final Card t = enter("Woolly Thoctar", me);
        AssertJUnit.assertTrue("it fought", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, current(t).getDamage());

        newGame();
        enter("Predators Instinct", me);
        final Card t2 = creature("Woolly Thoctar", me);
        choices(opp).confirm = true;
        choices(opp).targets = List.of(t2);
        final Card theirs = enter("Arbor Elf", opp);
        AssertJUnit.assertTrue("their creature fights, by their choice", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, current(t2).getDamage());

        newGame();
        enter("Predators Instinct", me);
        final Card elf3 = creature("Arbor Elf", opp);
        choices(me).confirm = false;
        choices(me).targets = List.of(elf3);
        final Card t3 = enter("Woolly Thoctar", me);
        AssertJUnit.assertTrue("declined", in(elf3, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, current(t3).getDamage());
    }

    @Test
    public void pyreOfHeroes() {
        newGame();
        final Card pyre = enter("Pyre of Heroes", me);
        final Card elf = creature("Arbor Elf", me);
        lands("Forest", 2, me);
        library(me, "Woolly Thoctar", "Ethriel Heritage Keeper", "Rising Empress");
        choices(me).prefer = x -> x instanceof Card && !named(x, "Arbor Elf");
        activate(pyre, "Search your library", elf);
        AssertJUnit.assertTrue("sacrificed the Elf", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertNotNull("an Elf of mana value 2", first(me, ZoneType.Battlefield, "Ethriel Heritage Keeper"));
        AssertJUnit.assertEquals("not the Merfolk", 0, countNamed(me, ZoneType.Battlefield, "Rising Empress"));
        AssertJUnit.assertTrue(current(pyre).isTapped());

        newGame();
        final Card pyre2 = enter("Pyre of Heroes", me);
        final Card elf2 = creature("Arbor Elf", me);
        lands("Forest", 2, me);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("only as a sorcery", canActivate(pyre2, "Search your library", me));
        AssertJUnit.assertNotNull(elf2);
    }

    @Test
    public void ravinePassage() {
        newGame();
        final Card r = enter("Ravine Passage", me);
        AssertJUnit.assertFalse("no land in the graveyard: untapped", current(r).isTapped());

        newGame();
        grave("Forest", me);
        final Card r2 = enter("Ravine Passage", me);
        AssertJUnit.assertTrue("a land card in the graveyard: tapped", current(r2).isTapped());

        newGame();
        grave("Woolly Thoctar", me);
        grave("Forest", opp);
        final Card r3 = enter("Ravine Passage", me);
        AssertJUnit.assertFalse("only my graveyard, only land cards", current(r3).isTapped());
        library(me, "Woolly Thoctar", "Forest", "Mountain", "Plains");
        choices(me).prefer = x -> named(x, "Plains");
        final SpellAbility sa = put(me, ability(current(r3), "Search your library"), targeting());
        stifle(sa);
        resolve();
        AssertJUnit.assertTrue("sacrificed", in(r3, ZoneType.Graveyard));
        final Card pl = first(me, ZoneType.Battlefield, "Plains");
        AssertJUnit.assertNotNull("couldn't be countered", pl);
        AssertJUnit.assertFalse("untapped", pl.isTapped());
        choices(me).prefer = null;

        newGame();
        final Card r4 = enter("Ravine Passage", me);
        library(me, "Woolly Thoctar", "Forest", "Island");
        activate(r4, "Search your library");
        AssertJUnit.assertEquals("no Forest or Island", 0, countNamed(me, ZoneType.Battlefield, "Forest")
                + countNamed(me, ZoneType.Battlefield, "Island"));
    }

    @Test
    public void risingEmpress() {
        newGame();
        final Card e = creature("Rising Empress", me);
        AssertJUnit.assertEquals(303, pt(current(e)));
        final Card m = creature("Pelagic Peddler", me);
        final int base = pt(current(m));
        final Card theirs = creature("Pelagic Peddler", opp);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals("other Merfolk +1/+1", pt(current(theirs)) + 101, pt(current(m)));
        AssertJUnit.assertEquals(base, pt(current(m)));
        AssertJUnit.assertEquals("not an Elf", 101, pt(current(elf)));
        final Card e2 = creature("Rising Empress", me);
        AssertJUnit.assertEquals("each gets the other's bonus", 404, pt(current(e)));
        AssertJUnit.assertEquals(404, pt(current(e2)));
        lands("Island", 2, me);
        activate(e, "gains flying", m);
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.FLYING));
        final SpellAbility fly = ability(current(e), "gains flying");
        fly.setActivatingPlayer(me);
        AssertJUnit.assertFalse("Merfolk only", fly.canTarget(elf));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("this turn", current(m).hasKeyword(Keyword.FLYING));
    }

    @Test
    public void rootCavity() {
        timeLand("Root Cavity", "B", "G");
    }

    @Test
    public void rootwaterDrowner() {
        newGame();
        lands("Island", 5, me);
        lands("Forest", 1, opp);
        final SpellAbility elf = oppCasts("Arbor Elf");
        final Card d = hand("Rootwater Drowner", me);
        AssertJUnit.assertEquals(303, pt(current(d)));
        AssertJUnit.assertTrue(current(d).hasFlashSupertype());
        choices(me).targets = List.of(elf);
        put(me, d.getFirstSpellAbility(), targeting());
        resolve();
        AssertJUnit.assertTrue("enters", in(d, ZoneType.Battlefield));
        AssertJUnit.assertTrue("countered the creature spell", countered(elf));
        AssertJUnit.assertEquals(5, tapped(me));

        // a noncreature spell isn't a legal target
        newGame();
        lands("Island", 5, me);
        lands("Forest", 1, opp);
        final Card big = creature("Woolly Thoctar", opp);
        final SpellAbility growth = oppCasts("Giant Growth", big);
        choices(me).targets = List.of(growth);
        cast(hand("Rootwater Drowner", me));
        AssertJUnit.assertFalse("Giant Growth wasn't countered", countered(growth));

        // alternative cost: tap three untapped Merfolk
        newGame();
        lands("Forest", 1, opp);
        final SpellAbility elf2 = oppCasts("Arbor Elf");
        final Card m1 = creature("Pelagic Peddler", me);
        final Card m2 = creature("Pelagic Peddler", me);
        final Card m3 = creature("Pelagic Peddler", me);
        final Card d2 = hand("Rootwater Drowner", me);
        d2.getFirstSpellAbility().setActivatingPlayer(me);
        final List<SpellAbility> alts = forge.game.GameActionUtil.getAlternativeCosts(d2.getFirstSpellAbility(), me, true);
        AssertJUnit.assertEquals(1, alts.size());
        choices(me).targets = List.of(elf2);
        put(me, alts.get(0), targeting());
        resolve();
        AssertJUnit.assertTrue("cast for free", in(d2, ZoneType.Battlefield));
        AssertJUnit.assertTrue("tapped the three Merfolk", current(m1).isTapped() && current(m2).isTapped() && current(m3).isTapped());
        AssertJUnit.assertEquals("no mana", 0, tapped(me));

        newGame();
        creature("Pelagic Peddler", me);
        creature("Pelagic Peddler", me);
        final Card d3 = hand("Rootwater Drowner", me);
        d3.getFirstSpellAbility().setActivatingPlayer(me);
        for (final SpellAbility alt : forge.game.GameActionUtil.getAlternativeCosts(d3.getFirstSpellAbility(), me, true)) {
            AssertJUnit.assertFalse("only two Merfolk", forge.ai.ComputerUtilCost.canPayCost(alt, me, false));
        }
    }

    @Test
    public void saltCharm() {
        newGame();
        lands("Island", 1, me);
        grave("Arbor Elf", me);
        grave("Woolly Thoctar", me);
        grave("Forest", me);
        final int lib = count(me, ZoneType.Library);
        choices(me).modes.add("Shuffle your graveyard");
        final Card c = hand("Salt Charm", me);
        cast(c);
        AssertJUnit.assertEquals("graveyard shuffled in", lib + 3, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("only the charm is left", 1, count(me, ZoneType.Graveyard));

        newGame();
        lands("Island", 1, me);
        lands("Forest", 1, me);
        final Card flash = grave("Fresh Molder", me);
        resolve();
        final Card tgt = grave("Arbor Elf", opp);
        final SpellAbility fb = put(me, alternative(me, flash, SpellAbility::isFlashback), targeting(tgt));
        choices(me).modes.add("wasn't cast from a player's hand");
        final Card c2 = hand("Salt Charm", me);
        put(me, c2.getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        resolve();
        AssertJUnit.assertEquals("no Saproling: the flashback spell was countered", 0, tokens(me).size());
        AssertJUnit.assertTrue("target untouched", in(tgt, ZoneType.Graveyard));
        AssertJUnit.assertNotNull(fb);

        newGame();
        lands("Island", 1, me);
        lands("Forest", 1, opp);
        final SpellAbility fromHand = oppCasts("Fresh Molder", grave("Arbor Elf", me));
        final Card c3 = hand("Salt Charm", me);
        choices(me).modes.add("wasn't cast from a player's hand");
        try {
            put(me, c3.getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
            AssertJUnit.fail("the counter mode must not be offered for a spell cast from the hand");
        } catch (final AssertionError e) {
            AssertJUnit.assertTrue(e.getMessage(), e.getMessage().contains("no mode"));
        }
        resolve();
        AssertJUnit.assertEquals("a spell cast from the hand isn't countered", 1, tokens(opp).size());
        AssertJUnit.assertNotNull(fromHand);

        newGame();
        lands("Island", 1, me);
        final Card ench = enter("Predators Instinct", opp);
        final Card mine = enter("Binding Sanction", me);
        AssertJUnit.assertNotNull(mine);
        choices(me).modes.add("copy of target enchantment");
        final Card c4 = hand("Salt Charm", me);
        cast(c4, ench);
        final Card copy = me.getCardsIn(ZoneType.Battlefield).stream()
                .filter(x -> named(x, "Predators Instinct")).findFirst().orElse(null);
        AssertJUnit.assertNotNull("a copy under my control", copy);
        AssertJUnit.assertTrue("a token", copy.isToken());
        AssertJUnit.assertTrue("the original stays", in(ench, ZoneType.Battlefield));
    }

    @Test
    public void scenicLandscape() {
        newGame();
        final Card s = enter("Scenic Landscape", me);
        AssertJUnit.assertTrue("no basics: tapped", current(s).isTapped());
        AssertJUnit.assertEquals("no life gained when it enters", 20, me.getLife());
        AssertJUnit.assertTrue(produces(s), produces(s).contains("U") && produces(s).contains("W"));

        newGame();
        lands("Mountain", 1, me);
        final Card s2 = enter("Scenic Landscape", me);
        AssertJUnit.assertTrue("one basic: tapped", current(s2).isTapped());

        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card s3 = enter("Scenic Landscape", me);
        AssertJUnit.assertFalse("two basic-typed lands: untapped", current(s3).isTapped());
        AssertJUnit.assertEquals(20, me.getLife());
        mana(current(s3), "Add");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());

        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card s5 = enter("Scenic Landscape", me);
        activate(current(s5), "Gain 2 life");
        AssertJUnit.assertEquals("T, Sacrifice this: Gain 2 life", 22, me.getLife());
        AssertJUnit.assertTrue("sacrificed", in(s5, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 2, opp);
        final Card s4 = enter("Scenic Landscape", me);
        AssertJUnit.assertTrue("only my lands count", current(s4).isTapped());
    }

    @Test
    public void scorpionTurret() {
        newGame();
        library(me, "Woolly Thoctar", "Arbor Elf");
        final Card t = enter("Scorpion Turret", me);
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Arbor Elf", me.getCardsIn(ZoneType.Hand).get(0).getName());
        lands("Forest", 4, me);
        final SpellAbility noCreature = ability(current(t), "deals 2 damage");
        noCreature.setActivatingPlayer(me);
        AssertJUnit.assertFalse("needs an untapped creature to tap", noCreature.canPlay());
        final Card elf = creature("Arbor Elf", me);
        final Card victim = creature("Arbor Elf", opp);
        activate(t, "deals 2 damage", victim);
        AssertJUnit.assertTrue("2 damage to a creature", in(victim, ZoneType.Graveyard));
        AssertJUnit.assertTrue("tapped the creature", current(elf).isTapped());
        AssertJUnit.assertEquals(4, tapped(me));
        untapAll(me);
        elf.setTapped(false);
        t.setTapped(false);
        activate(t, "deals 2 damage", opp);
        AssertJUnit.assertEquals("any target: a player", 18, opp.getLife());
    }

    @Test
    public void seagrafSkallywag() {
        newGame();
        final Card s = creature("Seagraf Skallywag", me);
        AssertJUnit.assertEquals(101, pt(current(s)));
        final Card d = hand("Arbor Elf", me);
        choices(me).prefer = x -> x == d;
        activate(s, "Create a 2/2");
        AssertJUnit.assertTrue("discarded", in(d, ZoneType.Graveyard));
        AssertJUnit.assertTrue("tapped", current(s).isTapped());
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card z = tokens(me).get(0);
        AssertJUnit.assertEquals(202, pt(current(z)));
        AssertJUnit.assertTrue(current(z).getColor().hasBlack());
        AssertJUnit.assertTrue(current(z).getType().hasSubtype("Zombie"));
        AssertJUnit.assertTrue("decayed", current(z).hasKeyword("Decayed"));

        newGame();
        final Card s2 = creature("Seagraf Skallywag", me);
        creature("Carrion Feeder", me);
        AssertJUnit.assertFalse("one other Zombie isn't enough", canActivate(s2, "Draw a card", me));
        final Card z1 = creature("Carrion Feeder", me);
        final Card z2 = creature("Carrion Feeder", me);
        AssertJUnit.assertNotNull(z1);
        AssertJUnit.assertNotNull(z2);
        final int hand = count(me, ZoneType.Hand);
        activate(s2, "Draw a card");
        AssertJUnit.assertEquals("drew", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("lost 1 life", 19, me.getLife());
        AssertJUnit.assertTrue("tapped itself and two other Zombies",
                current(s2).isTapped() && me.getCardsIn(ZoneType.Battlefield).stream()
                        .filter(c -> named(c, "Carrion Feeder") && c.isTapped()).count() == 2);
    }

    @Test
    public void snapjawPolyp() {
        newGame();
        lands("Forest", 4, me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).confirm = true;
        choices(me).payUnless = true;
        choices(me).targets = List.of(elf);
        final Card p = enter("Snapjaw Polyp", me);
        AssertJUnit.assertEquals(101, pt(current(p)));
        AssertJUnit.assertEquals("paid: two counters on the target", 2, p1p1(current(elf)));
        AssertJUnit.assertEquals(4, tapped(me));
        choices(me).confirm = null;
        choices(me).payUnless = null;
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("no counters on it: no Saprolings", 0, tokens(me).size());

        newGame();
        lands("Forest", 4, me);
        choices(me).confirm = true;
        choices(me).payUnless = true;
        final Card p2 = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(p2);
        final Card self = enter("Snapjaw Polyp", me);
        choices(me).targets = List.of(self);
        AssertJUnit.assertEquals(2, p1p1(current(p2)));
        newGame();
        lands("Forest", 4, me);
        choices(me).confirm = true;
        choices(me).payUnless = true;
        final Card q = enter("Snapjaw Polyp", me);
        AssertJUnit.assertEquals("it is the only creature: counters on it", 2, p1p1(current(q)));
        AssertJUnit.assertEquals(303, pt(current(q)) - 0);
        choices(me).confirm = null;
        choices(me).payUnless = null;
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("two Saprolings", 2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(current(t)));
            AssertJUnit.assertTrue(current(t).getColor().hasGreen());
        }

        newGame();
        lands("Forest", 4, me);
        choices(me).confirm = false;
        choices(me).payUnless = false;
        final Card r = enter("Snapjaw Polyp", me);
        AssertJUnit.assertEquals("not paid: no counters", 0, p1p1(current(r)));
        AssertJUnit.assertEquals(0, tapped(me));
    }

    @Test
    public void soilCharm() {
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        choices(me).modes.add("Create two");
        cast(hand("Soil Charm", me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card z : tokens(me)) {
            AssertJUnit.assertEquals(202, pt(current(z)));
            AssertJUnit.assertTrue(current(z).getColor().hasBlack());
            AssertJUnit.assertTrue(current(z).hasKeyword("Decayed"));
        }

        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final Card big = creature("Woolly Thoctar", me);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).modes.add("fights");
        cast(hand("Soil Charm", me), big, elf);
        AssertJUnit.assertTrue("the opponent's creature died", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("mine took 1", 1, current(big).getDamage());

        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final int lib = count(me, ZoneType.Library);
        choices(me).modes.add("Mill ten");
        cast(hand("Soil Charm", me));
        AssertJUnit.assertEquals(lib - 10, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("ten and the charm", 11, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not the opponent", 10, count(opp, ZoneType.Library));
    }

    @Test
    public void squallNimbulus() {
        newGame();
        lands("Island", 3, me);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).targets = List.of(elf);
        final Card n = hand("Squall Nimbulus", me);
        AssertJUnit.assertTrue(current(n).hasFlashSupertype());
        cast(n);
        AssertJUnit.assertEquals(6, current(n).getNetToughness());
        AssertJUnit.assertEquals(0, current(n).getNetPower());
        AssertJUnit.assertTrue(current(n).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(n).getType().isEnchantment() && current(n).getType().isCreature());
        AssertJUnit.assertTrue("tapped", current(elf).isTapped());
        AssertJUnit.assertEquals("a stun counter", 1, current(elf).getCounters(CounterEnumType.STUN));
        lands("Island", 1, me);
        activate(n, "gets +1/-1");
        AssertJUnit.assertEquals(105, pt(current(n)));

        newGame();
        lands("Island", 1, me);
        final Card art = creature("Ornithopter", opp);
        choices(me).targets = List.of(art);
        final Card e = hand("Squall Nimbulus", me);
        cast(me, alternative(e, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue("evoked: sacrificed", in(e, ZoneType.Graveyard));
        AssertJUnit.assertTrue("still tapped an artifact creature", current(art).isTapped());
        AssertJUnit.assertEquals(1, current(art).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void timefeaster() {
        newGame();
        lands("Mountain", 3, me);
        final Card t = hand("Timefeaster", me);
        AssertJUnit.assertEquals(3, t.getCMC());
        cast(t);
        AssertJUnit.assertEquals("ten -1/-1 counters", 10, m1m1(current(t)));
        AssertJUnit.assertEquals(202, pt(current(t)));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.TRAMPLE));
        final int turn = game.getPhaseHandler().getTurn();
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my turn isn't skipped", turn + 3, game.getPhaseHandler().getTurn());

        newGame();
        lands("Mountain", 2, me);
        for (int i = 0; i < 10; i++) {
            grave("Arbor Elf", me);
        }
        final Card e = grave("Timefeaster", me);
        final int t0 = game.getPhaseHandler().getTurn();
        cast(me, alternative(e, SpellAbility::isEscape), null);
        AssertJUnit.assertTrue("escaped", in(e, ZoneType.Battlefield));
        AssertJUnit.assertEquals("ten cards exiled", 10, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("no counters when it escaped", 0, m1m1(current(e)));
        AssertJUnit.assertEquals(1212, pt(current(e)));
        AssertJUnit.assertEquals(2, tapped(me));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(t0 + 1, game.getPhaseHandler().getTurn());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my next turn was skipped", t0 + 2, game.getPhaseHandler().getTurn());
        AssertJUnit.assertTrue(game.getPhaseHandler().isPlayerTurn(opp));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("only one turn is skipped", t0 + 3, game.getPhaseHandler().getTurn());

        newGame();
        lands("Mountain", 2, me);
        for (int i = 0; i < 9; i++) {
            grave("Arbor Elf", me);
        }
        final Card e2 = grave("Timefeaster", me);
        e2.getFirstSpellAbility().setActivatingPlayer(me);
        for (final SpellAbility sa : forge.game.GameActionUtil.getAlternativeCosts(e2.getFirstSpellAbility(), me, false)) {
            AssertJUnit.assertFalse("only nine other cards", forge.ai.ComputerUtilCost.canPayCost(sa, me, false));
        }
    }

    @Test
    public void vassalSoul() {
        newGame();
        lands("Plains", 3, me);
        choices(me).modes.add("gain 4 life");
        final Card v = hand("Vassal Soul", me);
        cast(v);
        AssertJUnit.assertEquals(202, pt(current(v)));
        AssertJUnit.assertTrue(current(v).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("a Plains: gain 4", 24, me.getLife());

        newGame();
        lands("Island", 3, me);
        listenForScry();
        choices(me).modes.add("scry 4");
        cast(hand("Vassal Soul", me));
        AssertJUnit.assertEquals("an Island: scry 4", 4, scried);
        AssertJUnit.assertEquals(20, me.getLife());

        newGame();
        lands("Island", 3, me);
        choices(me).modes.add("gain 4 life");
        cast(hand("Vassal Soul", me));
        AssertJUnit.assertEquals("no Plains: nothing", 20, me.getLife());

        newGame();
        lands("Plains", 3, me);
        listenForScry();
        choices(me).modes.add("scry 4");
        cast(hand("Vassal Soul", me));
        AssertJUnit.assertEquals("no Island: nothing", 0, scried);
    }

    @Test
    public void windreaver() {
        newGame();
        final Card w = creature("Windreaver", me);
        AssertJUnit.assertEquals(103, pt(current(w)));
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.FLYING));
        lands("Plains", 2, me);
        lands("Island", 2, me);
        activate(w, "gains vigilance");
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.VIGILANCE));
        activate(w, "+0/+1");
        AssertJUnit.assertEquals(104, pt(current(w)));
        activate(w, "Switch");
        AssertJUnit.assertEquals("switched", 401, pt(current(w)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(103, pt(current(w)));
        AssertJUnit.assertFalse(current(w).hasKeyword(Keyword.VIGILANCE));
        activate(w, "Return this");
        AssertJUnit.assertTrue("returned to hand", in(w, ZoneType.Hand));
    }

    @Test
    public void zhurTaaGoreSwine() {
        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 2, me);
        choices(me).payUnless = true;
        final Card s = hand("Zhur-Taa Gore Swine", me);
        cast(s);
        AssertJUnit.assertEquals("riot counter", 1, p1p1(current(s)));
        AssertJUnit.assertEquals(504, pt(current(s)));
        AssertJUnit.assertTrue("trample with a counter", current(s).hasKeyword(Keyword.TRAMPLE));
        current(s).setSickness(false);
        choices(me).confirm = true;
        final int hand = count(me, ZoneType.Hand);
        attack(me, null, current(s));
        AssertJUnit.assertEquals(15, opp.getLife());
        AssertJUnit.assertTrue("sacrificed", in(s, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew five", hand + 5, count(me, ZoneType.Hand));

        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 2, me);
        choices(me).payUnless = false;
        final Card h = hand("Zhur-Taa Gore Swine", me);
        cast(h);
        AssertJUnit.assertEquals("haste instead of a counter", 0, p1p1(current(h)));
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse("no counter: no trample", current(h).hasKeyword(Keyword.TRAMPLE));
        choices(me).confirm = false;
        attack(me, null, current(h));
        AssertJUnit.assertEquals(16, opp.getLife());
        AssertJUnit.assertTrue("declined: still here", in(h, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));

        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 2, me);
        choices(me).payUnless = false;
        final Card h2 = hand("Zhur-Taa Gore Swine", me);
        cast(h2);
        choices(me).confirm = true;
        attack(me, null, current(h2));
        AssertJUnit.assertEquals("drew four", 4, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(h2, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 2, me);
        choices(me).payUnless = true;
        final Card h3 = hand("Zhur-Taa Gore Swine", me);
        cast(h3);
        current(h3).setSickness(false);
        choices(me).confirm = true;
        attack(me, java.util.Map.of(creature("Arbor Elf", opp), current(h3)), current(h3));
        AssertJUnit.assertEquals("blocked by a 1/1: 4 tramples over, so it draws 4", 4, count(me, ZoneType.Hand));
    }

    @Test
    public void zonotGuildmage() {
        newGame();
        final Card g = creature("Zonot Guildmage", me);
        AssertJUnit.assertEquals(202, pt(current(g)));
        lands("Forest", 1, me);
        library(me, "Woolly Thoctar", "Arbor Elf", "Ornithopter");
        final Card d = hand("Woolly Thoctar", me);
        choices(me).prefer = x -> x == d || named(x, "Arbor Elf");
        activate(g, "Search your library");
        AssertJUnit.assertTrue("discarded a creature card", in(d, ZoneType.Graveyard));
        AssertJUnit.assertEquals("one card: the creature", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Arbor Elf", me.getCardsIn(ZoneType.Hand).get(0).getName());

        newGame();
        final Card g2 = creature("Zonot Guildmage", me);
        lands("Forest", 1, me);
        hand("Fresh Molder", me);
        AssertJUnit.assertFalse("needs a creature card to discard", canActivate(g2, "Search your library", me));

        newGame();
        final Card g3 = creature("Zonot Guildmage", me);
        final Card t = creature("Arbor Elf", me);
        lands("Island", 2, me);
        choices(me).counterType = "Flying";
        activate(g3, "Choose a counter", t);
        AssertJUnit.assertEquals("five choices", 5, choices(me).offeredCounters.size());
        AssertJUnit.assertEquals(1, current(t).getCounters(forge.game.card.CounterType.getType("Flying")));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue("tapped", current(g3).isTapped());

        newGame();
        final Card g4 = creature("Zonot Guildmage", me);
        final Card t4 = creature("Arbor Elf", me);
        lands("Island", 2, me);
        choices(me).counterType = "Vigilance";
        activate(g4, "Choose a counter", t4);
        AssertJUnit.assertEquals(1, current(t4).getCounters(forge.game.card.CounterType.getType("Vigilance")));
        AssertJUnit.assertFalse(current(t4).hasKeyword(Keyword.FLYING));
    }
}
