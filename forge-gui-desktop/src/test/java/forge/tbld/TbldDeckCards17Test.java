package forge.tbld;

import forge.card.MagicColor;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.combat.CombatUtil;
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
 * Placeholder cards, seventeenth batch (unused cards of every colour, Addled Thoughts to Satyr Enchanter):
 * each card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards17Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Addled Thoughts",
            "Archival Analysis",
            "Aurelia Inspiring Commander",
            "Bayou Revival",
            "Brutal Subjugation",
            "Burgeoning Weedbeast",
            "Chittering Vermin",
            "Clacking Scarecrow",
            "Cloven Geomancer",
            "Conclave Stone-Seeder",
            "Consecrated Armory",
            "Court Huntsman",
            "Curse of Tithes",
            "Darksteel Replica",
            "Defrag",
            "Diregraf Monstrosity",
            "Diviner of Calamity",
            "Dustrier",
            "Empathetic Changeling",
            "Enchanters Wand",
            "Enlist an Underdog",
            "Entropic Changeling",
            "Fiery Fervor",
            "Forgotten Sands",
            "Garruks Command",
            "Glademaker",
            "Lotus Garden",
            "Mucky Clutch",
            "Pondpad Basin",
            "Powder Keg",
            "Rabid Frenzy",
            "Radiant Anthem",
            "Ranger Tactics",
            "Rhudai Pathfinder",
            "Royal Vault",
            "Ruined Brushland",
            "Ruined Morass",
            "Ruined Sea",
            "Ruined Summit",
            "Ruined Woodland",
            "Rushwood Ancient",
            "Sages Wand",
            "Saltcrusted Steppe",
            "Sandstone Monolith",
            "Sandstorm Squall",
            "Satyr Enchanter",
            "Savage Lands",
            "Savage Twister",
            "Scrappy Calf");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static java.util.function.Predicate<forge.game.GameEntity> called(final String name) {
        return e -> named(e, name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private int tappedArtifacts(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isArtifact() && c.isTapped()).count();
    }

    private int pool(final int color) {
        return me.getManaPool().getAmountOfColor((byte) (color == MagicColor.COLORLESS ? forge.card.mana.ManaAtom.COLORLESS : color));
    }

    private String produces(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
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

    // ---- tests ----------------------------------------------------------------------------------------------

    /** T: Add C; 1, T: a storage counter; T, remove X: X mana of the two colours; cycling 2. */
    private void storageLand(final String name, final int a, final int b) {
        newGame();
        final Card land = enter(name, me);
        final Card fuel = lands("Wastes", 2, me).get(0);
        AssertJUnit.assertTrue(produces(land).contains("C"));
        mana(land, "Add {C}");
        AssertJUnit.assertEquals("one colourless", 1, pool(MagicColor.COLORLESS));
        me.getManaPool().clearPool(false);
        untapAll(me);
        activate(land, "storage counter");
        AssertJUnit.assertEquals(1, current(land).getCounters(forge.game.card.CounterType.getType("STORAGE")));
        AssertJUnit.assertTrue("the land tapped", current(land).isTapped());
        untapAll(me);
        activate(land, "storage counter");
        AssertJUnit.assertEquals(2, current(land).getCounters(forge.game.card.CounterType.getType("STORAGE")));
        untapAll(me);
        me.getManaPool().clearPool(false);
        final SpellAbility sa = ability(current(land), "Remove X storage counters");
        sa.setXManaCostPaid(2);
        sa.setActivatingPlayer(me);
        cast(me, sa, targeting());
        AssertJUnit.assertEquals("X mana", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("of the two colours", 2, pool(a) + pool(b));
        AssertJUnit.assertEquals("the counters are gone", 0, current(land).getCounters(forge.game.card.CounterType.getType("STORAGE")));

        newGame();
        lands("Wastes", 2, me);
        final Card c = hand(name, me);
        activate(c, "Cycling");
        AssertJUnit.assertTrue("cycled", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("cycling costs 2", 2, tapped(me));
    }

    @Test
    public void consecratedArmory() {
        storageLand("Consecrated Armory", MagicColor.WHITE, MagicColor.RED);
    }

    @Test
    public void muckyClutch() {
        storageLand("Mucky Clutch", MagicColor.BLACK, MagicColor.GREEN);
    }

    @Test
    public void pondpadBasin() {
        storageLand("Pondpad Basin", MagicColor.GREEN, MagicColor.BLUE);
    }

    @Test
    public void royalVault() {
        storageLand("Royal Vault", MagicColor.WHITE, MagicColor.BLACK);
    }

    @Test
    public void saltcrustedSteppe() {
        storageLand("Saltcrusted Steppe", MagicColor.GREEN, MagicColor.WHITE);
    }

    /** Enters tapped; adds the basic type's colour or C; cycling 1. */
    private void ruinedLand(final String name, final String type, final String colour) {
        newGame();
        final Card land = enter(name, me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertTrue(current(land).getType().hasSubtype(type));
        AssertJUnit.assertTrue(current(land).getType().hasSubtype("Wastes"));
        AssertJUnit.assertTrue(produces(land), produces(land).contains(colour) && produces(land).contains("C"));
        untapAll(me);
        mana(land, "Add {" + colour + "}");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());

        newGame();
        lands("Wastes", 1, me);
        final Card c = hand(name, me);
        activate(c, "Cycling");
        AssertJUnit.assertTrue("cycled", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("cycling costs 1", 1, tapped(me));
    }

    @Test
    public void ruinedBrushland() {
        ruinedLand("Ruined Brushland", "Plains", "W");
    }

    @Test
    public void ruinedMorass() {
        ruinedLand("Ruined Morass", "Swamp", "B");
    }

    @Test
    public void ruinedSea() {
        ruinedLand("Ruined Sea", "Island", "U");
    }

    @Test
    public void ruinedSummit() {
        ruinedLand("Ruined Summit", "Mountain", "R");
    }

    @Test
    public void ruinedWoodland() {
        ruinedLand("Ruined Woodland", "Forest", "G");
    }

    @Test
    public void forgottenSands() {
        newGame();
        final Card swamp = lands("Swamp", 1, me).get(0);
        choices(me).prefer = called("Swamp");
        final Card land = enter("Forgotten Sands", me);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("a stun counter on the chosen land", 1, current(swamp).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertEquals(0, current(land).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertFalse("it doesn't enter tapped", current(land).isTapped());
        AssertJUnit.assertTrue(produces(land), produces(land).contains("W") && produces(land).contains("B"));
        AssertJUnit.assertTrue(current(land).getType().hasSubtype("Plains") && current(land).getType().hasSubtype("Swamp"));

        newGame();
        final Card secret = hand("Ornithopter", opp);
        final Card c = hand("Forgotten Sands", me);
        AssertJUnit.assertFalse(forge.ai.AiCardMemory.isRememberedCard(me, secret, forge.ai.AiCardMemory.MemorySet.REVEALED_CARDS));
        activate(c, "Look at target player", opp);
        AssertJUnit.assertTrue("looked at the hand", forge.ai.AiCardMemory.isRememberedCard(me, secret, forge.ai.AiCardMemory.MemorySet.REVEALED_CARDS));
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
    }

    @Test
    public void savageLands() {
        newGame();
        library(me, "Mountain", "Woolly Thoctar");
        choices(me).prefer = called("Mountain");
        final Card land = enter("Savage Lands", me);
        choices(me).prefer = null;
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        final String p = produces(land);
        AssertJUnit.assertTrue(p, p.contains("B") && p.contains("R") && p.contains("G") && !p.contains("W"));
        AssertJUnit.assertEquals("scan exiled one", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("the chosen card", "Mountain", me.getCardsIn(ZoneType.Exile).get(0).getName());
        AssertJUnit.assertEquals("the other stays on top", "Woolly Thoctar", me.getCardsIn(ZoneType.Library).get(0).getName());
        untapAll(me);
        mana(land, null);
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
    }

    @Test
    public void dustrier() {
        newGame();
        final Card d = creature("Dustrier", me);
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(current(d).isLand() && current(d).isCreature());
        AssertJUnit.assertTrue(current(d).getType().hasSubtype("Desert") && current(d).getType().hasSubtype("Horse"));
        AssertJUnit.assertEquals(101, pt(current(d)));
        final Card other = lands("Mountain", 1, me).get(0);
        other.addType("Desert");
        attack(me, null, d);
        AssertJUnit.assertEquals("+1/+1 for each Desert (itself and the Mountain)", 303, pt(current(d)));
        AssertJUnit.assertEquals("unblocked: 3 damage", 17, opp.getLife());
        newGame();
        final Card d2 = creature("Dustrier", me);
        d2.setTapped(false);
        mana(d2, "Add {C}");
        AssertJUnit.assertEquals(1, pool(MagicColor.COLORLESS));
    }

    @Test
    public void sandstoneMonolith() {
        newGame();
        grave("Arbor Elf", me);
        grave("Ornithopter", me);
        final int lib = count(me, ZoneType.Library);
        choices(me).confirm = true;
        final Card m = enter("Sandstone Monolith", me);
        AssertJUnit.assertEquals("graveyard shuffled in", 0, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(lib + 2, count(me, ZoneType.Library));
        mana(m, "Add");
        AssertJUnit.assertEquals("CC", 2, pool(MagicColor.COLORLESS));
        AssertJUnit.assertTrue(current(m).isTapped());
        me.getManaPool().clearPool(false);
        lands("Wastes", 4, me);
        activate(m, "Untap");
        AssertJUnit.assertFalse("untapped for 4", current(m).isTapped());
        AssertJUnit.assertEquals(4, tapped(me));

        newGame();
        grave("Arbor Elf", me);
        choices(me).confirm = false;
        final Card m2 = enter("Sandstone Monolith", me);
        AssertJUnit.assertEquals("declined", 1, count(me, ZoneType.Graveyard));
        m2.setTapped(true);
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("doesn't untap in my untap step", current(m2).isTapped());
    }

    @Test
    public void addledThoughts() {
        newGame();
        lands("Swamp", 2, me);
        final Card elf = hand("Arbor Elf", opp);
        final Card frenzy = hand("Rabid Frenzy", opp);
        final Card land = hand("Mountain", opp);
        choices(me).modes.add("creature card");
        cast(hand("Addled Thoughts", me), opp);
        AssertJUnit.assertTrue("the creature", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(frenzy, ZoneType.Hand) && in(land, ZoneType.Hand));

        newGame();
        lands("Swamp", 2, me);
        final Card elf2 = hand("Arbor Elf", opp);
        final Card frenzy2 = hand("Rabid Frenzy", opp);
        final Card land2 = hand("Mountain", opp);
        choices(me).modes.add("noncreature, nonland");
        cast(hand("Addled Thoughts", me), opp);
        AssertJUnit.assertTrue("the noncreature, nonland card", in(frenzy2, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(elf2, ZoneType.Hand) && in(land2, ZoneType.Hand));

        newGame();
        lands("Swamp", 4, me);
        final Card elf3 = hand("Arbor Elf", opp);
        final Card frenzy3 = hand("Rabid Frenzy", opp);
        final Card land3 = hand("Mountain", opp);
        cast(me, withOptionalCosts(hand("Addled Thoughts", me)), targeting(opp, opp));
        AssertJUnit.assertEquals("entwine 1B: 1B and 1B", 4, tapped(me));
        AssertJUnit.assertTrue(in(elf3, ZoneType.Graveyard) && in(frenzy3, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the land stays", in(land3, ZoneType.Hand));
    }

    @Test
    public void archivalAnalysis() {
        newGame();
        lands("Island", 2, me);
        grave("Arbor Elf", me);
        grave("Mountain", me);
        final int lib = count(me, ZoneType.Library);
        final Card spell = hand("Archival Analysis", me);
        AssertJUnit.assertTrue("flash", current(spell).hasFlashSupertype());
        choices(me).modes.add("Shuffle your graveyard");
        cast(spell);
        AssertJUnit.assertEquals("only the spell is in the graveyard", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(lib + 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(0, me.getNumDrawnThisTurn());

        newGame();
        lands("Island", 2, me);
        hand("Mountain", me);
        hand("Mountain", me);
        final int lib2 = count(me, ZoneType.Library);
        choices(me).modes.add("Draw three cards");
        cast(hand("Archival Analysis", me));
        AssertJUnit.assertEquals(3, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("drew three, discarded three", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(lib2 - 3, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("three discards and the spell", 4, count(me, ZoneType.Graveyard));

        newGame();
        lands("Island", 3, me);
        grave("Arbor Elf", me);
        final int lib3 = count(me, ZoneType.Library);
        cast(me, withOptionalCosts(hand("Archival Analysis", me)), targeting());
        AssertJUnit.assertEquals("entwine U: 1U and U", 3, tapped(me));
        AssertJUnit.assertEquals("the graveyard went in, three cards came out", lib3 + 1 - 3, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(3, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("three discards and the spell", 4, count(me, ZoneType.Graveyard));
    }

    @Test
    public void defrag() {
        newGame();
        lands("Plains", 1, me);
        final Card orn = grave("Ornithopter", me);
        final Card tal = grave("Reapers Talisman", me);
        AssertJUnit.assertTrue(current(hand("Defrag", me)).hasFlashSupertype());
        choices(me).modes.add("artifact creature card");
        cast(hand("Defrag", me), orn);
        AssertJUnit.assertTrue("the artifact creature card", in(orn, ZoneType.Hand));
        AssertJUnit.assertTrue(in(tal, ZoneType.Graveyard));

        newGame();
        lands("Plains", 1, me);
        final Card orn2 = grave("Ornithopter", me);
        final Card tal2 = grave("Reapers Talisman", me);
        choices(me).modes.add("noncreature artifact card");
        cast(hand("Defrag", me), orn2, tal2);
        AssertJUnit.assertTrue("the noncreature artifact card", in(tal2, ZoneType.Hand));
        AssertJUnit.assertTrue(in(orn2, ZoneType.Graveyard));

        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        final Card orn3 = grave("Ornithopter", me);
        final Card tal3 = grave("Reapers Talisman", me);
        cast(me, withOptionalCosts(hand("Defrag", me)), targeting(orn3, tal3));
        AssertJUnit.assertEquals("entwine U", 2, tapped(me));
        AssertJUnit.assertTrue(in(orn3, ZoneType.Hand) && in(tal3, ZoneType.Hand));
    }

    @Test
    public void aureliaInspiringCommander() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card plain = creature("Ornithopter", me);
        choices(me).targets = List.of(current(elf));
        final Card a = enter("Aurelia Inspiring Commander", me);
        choices(me).targets = null;
        AssertJUnit.assertEquals(403, pt(current(a)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.FLYING) && current(a).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.MENTOR));
        AssertJUnit.assertEquals("+1/+1 counter on the target", 1, p1p1(current(elf)));
        AssertJUnit.assertTrue("a creature with a counter has mentor", current(elf).hasKeyword(Keyword.MENTOR));
        AssertJUnit.assertFalse("one without doesn't", current(plain).hasKeyword(Keyword.MENTOR));
        // Mentor: Aurelia attacks with the Elf (power 2): the Elf gets a counter
        elf.setSickness(false);
        a.setSickness(false);
        choices(me).targets = List.of(current(elf));
        attack(me, null, a, elf);
        choices(me).targets = null;
        AssertJUnit.assertEquals("mentor put a second counter on the attacking Elf", 2, p1p1(current(elf)));

        // power 3 or less only
        newGame();
        final Card big = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(current(big));
        enter("Aurelia Inspiring Commander", me);
        choices(me).targets = null;
        AssertJUnit.assertEquals("power 6: no target", 0, p1p1(current(big)));
        AssertJUnit.assertFalse(current(big).hasKeyword(Keyword.MENTOR));
    }

    @Test
    public void bayouRevival() {
        newGame();
        lands("Swamp", 3, me);
        lands("Forest", 1, me);
        final Card other = creature("Woolly Thoctar", me);
        final Card elf = grave("Arbor Elf", me);
        cast(hand("Bayou Revival", me), elf);
        AssertJUnit.assertTrue("returned to play", in(elf, ZoneType.Battlefield));
        kill(elf);
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("germinate three times", 3, p1p1(current(other)) + tokens(me).size());

        newGame();
        final Card other2 = creature("Woolly Thoctar", me);
        final Card elf2 = creature("Arbor Elf", me);
        kill(elf2);
        AssertJUnit.assertEquals("a creature that wasn't revived doesn't germinate", 0, p1p1(current(other2)) + tokens(me).size());
    }

    @Test
    public void brutalSubjugation() {
        newGame();
        lands("Swamp", 8, me);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final Card art = enter("Reapers Talisman", opp);
        cast(hand("Brutal Subjugation", me));
        AssertJUnit.assertEquals("4BBBB", 8, tapped(me));
        AssertJUnit.assertTrue(in(mine, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue("noncreatures stay", in(art, ZoneType.Battlefield));
        AssertJUnit.assertTrue("I am the monarch", me.isMonarch());
    }

    @Test
    public void burgeoningWeedbeast() {
        newGame();
        lands("Forest", 4, me);
        lands("Plains", 1, me);
        final Card w = hand("Burgeoning Weedbeast", me);
        w.getFirstSpellAbility().setXManaCostPaid(2);
        cast(w);
        final Card b = current(w);
        AssertJUnit.assertEquals("X=2", 2, p1p1(b));
        AssertJUnit.assertEquals(202, pt(b));
        AssertJUnit.assertEquals("XGGW", 5, tapped(me));
        b.setSickness(false);
        final Card elf = creature("Arbor Elf", me);
        activate(b, "Put a +1+1 counter");
        AssertJUnit.assertEquals("tap two creatures: a counter", 3, p1p1(current(b)));
        AssertJUnit.assertTrue(current(b).isTapped() && current(elf).isTapped());
        kill(b);
        AssertJUnit.assertEquals("a Saproling for each counter", 3, tokens(me).stream().filter(t -> t.getName().contains("Saproling")).count());
    }

    @Test
    public void chitteringVermin() {
        newGame();
        hand("Mountain", me);
        hand("Mountain", opp);
        choices(me).modes.add("Each player discards");
        enter("Chittering Vermin", me);
        AssertJUnit.assertEquals("each player discards a card", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));

        newGame();
        final Card target = grave("Arbor Elf", opp);
        final Card mine = grave("Ornithopter", me);
        choices(me).modes.add("Exile target card");
        choices(me).targets = List.of(target);
        enter("Chittering Vermin", me);
        AssertJUnit.assertTrue("exiled from a graveyard", in(target, ZoneType.Exile));
        AssertJUnit.assertTrue(in(mine, ZoneType.Graveyard));

        newGame();
        library(me, "Woolly Thoctar", "Chittering Vermin", "Arbor Elf", "Ornithopter");
        choices(me).modes.add("Search your library");
        enter("Chittering Vermin", me);
        final List<Card> lib = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        AssertJUnit.assertEquals("the Rat is on top", "Chittering Vermin", lib.get(0).getName());
        AssertJUnit.assertEquals("no shuffle", "Ornithopter", lib.get(1).getName());
        AssertJUnit.assertEquals("Arbor Elf", lib.get(2).getName());
        AssertJUnit.assertEquals("Woolly Thoctar", lib.get(3).getName());
    }

    @Test
    public void clackingScarecrow() {
        newGame();
        final Card s = creature("Clacking Scarecrow", me);
        AssertJUnit.assertEquals(301, pt(current(s)));
        AssertJUnit.assertFalse("no land entered yet", current(s).hasKeyword(Keyword.FIRST_STRIKE));
        final Card g = creature("Glademaker", me);
        library(me, "Mountain", "Woolly Thoctar");
        enter("Savage Lands", me);
        AssertJUnit.assertEquals("no scan trigger", 0, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("no landfall trigger", 1, current(g).getNetToughness());
        AssertJUnit.assertTrue("first strike once a land entered", current(s).hasKeyword(Keyword.FIRST_STRIKE));
        final Card landCard = grave("Mountain", me);
        game.getAction().moveToPlay(landCard, null, null);
        resolve();
        AssertJUnit.assertTrue("land cards can't enter from graveyards", in(landCard, ZoneType.Graveyard));
        final Card oppLand = grave("Mountain", opp);
        game.getAction().moveToPlay(oppLand, null, null);
        resolve();
        AssertJUnit.assertTrue("nor an opponent's", in(oppLand, ZoneType.Graveyard));

        newGame();
        final Card g2 = creature("Glademaker", me);
        library(me, "Mountain", "Woolly Thoctar");
        enter("Savage Lands", me);
        AssertJUnit.assertEquals("without the Scarecrow the scan happens", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("and landfall", 3, current(g2).getNetToughness());
        final Card landCard2 = grave("Mountain", me);
        game.getAction().moveToPlay(landCard2, null, null);
        resolve();
        AssertJUnit.assertTrue("without it a land can enter from the graveyard", in(landCard2, ZoneType.Battlefield));
    }

    @Test
    public void clovenGeomancer() {
        newGame();
        lands("Mountain", 2, me);
        final Card g = creature("Cloven Geomancer", me);
        final Card land = hand("Mountain", me);
        activate(g, "deals 2 damage", opp);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue("discarded the land", in(land, ZoneType.Graveyard));
        AssertJUnit.assertEquals("1R", 2, tapped(me));

        newGame();
        lands("Forest", 2, me);
        lands("Mountain", 1, me);
        final Card g2 = creature("Cloven Geomancer", me);
        final Card target = lands("Forest", 1, opp).get(0);
        final SpellAbility sa = ability(current(g2), "X +1/+1 counters");
        sa.setXManaCostPaid(2);
        cast(me, sa, targeting(target));
        final Card t = current(target);
        AssertJUnit.assertEquals(2, p1p1(t));
        AssertJUnit.assertTrue(t.isCreature() && t.isLand() && t.getType().hasSubtype("Elemental"));
        AssertJUnit.assertEquals("0/0 plus two counters", 202, pt(t));
        AssertJUnit.assertTrue(t.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("XG", 3, tapped(me));
        final SpellAbility again = ability(current(g2), "X +1/+1 counters");
        again.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a creature land is no longer a noncreature land", again.canTarget(t));
    }

    @Test
    public void conclaveStoneSeeder() {
        newGame();
        lands("Forest", 1, me);
        final Card e1 = creature("Arbor Elf", me);
        final Card e2 = creature("Arbor Elf", me);
        final Card e3 = creature("Arbor Elf", me);
        final Card c = hand("Conclave Stone-Seeder", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.CONVOKE));
        cast(c);
        AssertJUnit.assertTrue("cast with convoke", in(c, ZoneType.Battlefield));
        AssertJUnit.assertEquals("three creatures tapped for 3G", 3, (int) me.getCardsIn(ZoneType.Battlefield).stream().filter(x -> x.isCreature() && x.isTapped()).count() - (current(c).isTapped() ? 1 : 0));
        newGame();
        final List<Card> lands = lands("Mountain", 4, me);
        lands.forEach(l -> l.setTapped(true));
        final Card s = creature("Conclave Stone-Seeder", me);
        activate(s, "Untap up to three", lands.get(0), lands.get(1), lands.get(2), lands.get(3));
        AssertJUnit.assertEquals("three untapped, the fourth not", 1, tapped(me));
        AssertJUnit.assertTrue(current(s).isTapped());
    }

    @Test
    public void courtHuntsman() {
        newGame();
        lands("Mountain", 6, me);
        final Card h = hand("Court Huntsman", me);
        AssertJUnit.assertEquals(6, current(h).getCMC());
        choices(me).modes.add("Dog tokens");
        cast(h);
        AssertJUnit.assertEquals("six Mountains pay {2/W}{2/W}{2/W}", 6, tapped(me));
        AssertJUnit.assertEquals("two Dogs", 2, tokens(me).size());
        final Card dog = tokens(me).get(0);
        AssertJUnit.assertEquals("Dog Token", dog.getName());
        AssertJUnit.assertEquals(101, pt(dog));
        AssertJUnit.assertTrue(dog.getColor().hasWhite());
        dog.setSickness(false);
        AssertJUnit.assertTrue("can attack while I control a nontoken creature", CombatUtil.canAttack(dog, opp));
        kill(h);
        AssertJUnit.assertFalse("can't attack without one", CombatUtil.canAttack(current(dog), opp));
        creature("Arbor Elf", me);
        AssertJUnit.assertTrue("a different nontoken creature will do", CombatUtil.canAttack(current(dog), opp));

        newGame();
        lands("Plains", 3, me);
        choices(me).modes.add("Bird token");
        cast(hand("Court Huntsman", me));
        AssertJUnit.assertEquals("W for each hybrid", 3, tapped(me));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card bird = tokens(me).get(0);
        AssertJUnit.assertEquals("Bird Token", bird.getName());
        AssertJUnit.assertEquals(102, pt(bird));
        AssertJUnit.assertTrue(bird.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(bird.getColor().hasWhite());
    }

    @Test
    public void curseOfTithes() {
        newGame();
        lands("Plains", 4, me);
        final Card curse = hand("Curse of Tithes", me);
        cast(curse, opp);
        AssertJUnit.assertTrue(in(curse, ZoneType.Battlefield));
        AssertJUnit.assertEquals(opp, current(curse).getEntityAttachedTo());
        lands("Mountain", 2, opp);
        choices(opp).payUnless = false;
        opp.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("didn't pay: I get a Treasure", 1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).getType().hasSubtype("Treasure"));
        AssertJUnit.assertEquals(0, tapped(opp));
        choices(opp).payUnless = true;
        opp.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("paid 2: no Treasure", 1, tokens(me).size());
        AssertJUnit.assertEquals(2, tapped(opp));
        // my own draws don't count
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals(1, tokens(me).size());
    }

    @Test
    public void darksteelReplica() {
        newGame();
        lands("Wastes", 2, me);
        final Card a1 = enter("Reapers Talisman", me);
        final Card a2 = enter("Reapers Talisman", me);
        final Card a3 = enter("Reapers Talisman", me);
        choices(me).replace = false;
        final Card r = hand("Darksteel Replica", me);
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.IMPROVISE));
        cast(r);
        AssertJUnit.assertTrue(in(r, ZoneType.Battlefield));
        AssertJUnit.assertEquals("improvise: three artifacts tapped", 3, tappedArtifacts(me) - (current(r).isTapped() ? 1 : 0));
        AssertJUnit.assertEquals("and two lands", 2, tapped(me));
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertEquals("declined: stays itself", "Darksteel Replica", current(r).getName());

        newGame();
        final Card orn = enter("Ornithopter", opp);
        choices(me).replace = true;
        final Card c = enter("Darksteel Replica", me);
        AssertJUnit.assertEquals("a copy of the artifact in play", "Ornithopter", current(c).getName());
        AssertJUnit.assertTrue("except indestructible", current(c).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertFalse(current(orn).hasKeyword(Keyword.INDESTRUCTIBLE));
    }

    @Test
    public void diregrafMonstrosity() {
        newGame();
        final Card m = creature("Diregraf Monstrosity", me);
        AssertJUnit.assertEquals(404, pt(current(m)));
        attack(me, null, m);
        AssertJUnit.assertEquals("unblocked", 16, opp.getLife());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("attacked: a -1/-1 counter at the end step", 1, m1m1(current(m)));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card z : tokens(me)) {
            AssertJUnit.assertEquals(202, pt(z));
            AssertJUnit.assertTrue(z.getColor().hasBlack());
            AssertJUnit.assertTrue("decayed", z.hasKeyword("Decayed"));
        }

        newGame();
        final Card quiet = creature("Diregraf Monstrosity", me);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("no attack, no block: nothing", 0, m1m1(current(quiet)));
        AssertJUnit.assertEquals(0, tokens(me).size());

        newGame();
        final Card blocker = creature("Diregraf Monstrosity", me);
        playUntil(opp, PhaseType.UPKEEP);
        final Card attacker = creature("Arbor Elf", opp);
        attack(opp, Map.of(blocker, attacker), attacker);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("blocked: a counter at the end step, which is also the opponent's", 1, m1m1(current(blocker)));
        AssertJUnit.assertEquals(2, tokens(me).size());
    }

    @Test
    public void divinerOfCalamity() {
        newGame();
        final Card d = creature("Diviner of Calamity", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals(203, pt(current(d)));
        AssertJUnit.assertEquals("no enchantment: no bonus", 101, pt(current(elf)));
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.HASTE));
        library(me, "Mountain", "Ornithopter");
        lands("Wastes", 1, me);
        final Card pitch = hand("Arbor Elf", me);
        activate(d, "Exile the top card");
        AssertJUnit.assertTrue("discarded a card", in(pitch, ZoneType.Graveyard));
        AssertJUnit.assertEquals("exiled the top card", 1, count(me, ZoneType.Exile));
        final Card top = me.getCardsIn(ZoneType.Exile).get(0);
        AssertJUnit.assertEquals("Ornithopter", top.getName());
        AssertJUnit.assertFalse("and I may play it", current(top).mayPlay(me).isEmpty());
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        final Card d2 = creature("Diviner of Calamity", me);
        final Card elf2 = creature("Arbor Elf", me);
        final Card anthem = enter("Radiant Anthem", me);
        AssertJUnit.assertEquals("other creatures: +1/+0 (and the Anthem's +1/+1)", 302, pt(current(elf2)));
        AssertJUnit.assertTrue(current(elf2).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("not itself: only the Anthem's +1/+1", 304, pt(current(d2)));
    }

    @Test
    public void empatheticChangeling() {
        newGame();
        lands("Plains", 1, me);
        final Card c = creature("Empathetic Changeling", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.CHANGELING));
        AssertJUnit.assertTrue("every creature type", current(c).getType().hasCreatureType("Goblin") && current(c).getType().hasCreatureType("Elf"));
        final SpellAbility sa = ability(current(c), "Regenerate another");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("another creature", sa.canTarget(current(c)));
        activate(c, "Regenerate another", elf);
        AssertJUnit.assertEquals("a regeneration shield", 1, current(elf).getShieldCount());
        AssertJUnit.assertTrue(current(c).isTapped());
        AssertJUnit.assertEquals("1", 1, tapped(me));

        // Ward 1
        newGame();
        final Card w = creature("Empathetic Changeling", me);
        lands("Swamp", 1, opp);
        final SpellAbility spell = oppCasts("Rabid Frenzy", w);
        choices(opp).payUnless = false;
        resolve();
        AssertJUnit.assertEquals("warded and not paid: countered", 101, pt(current(w)));

        newGame();
        final Card w2 = creature("Empathetic Changeling", me);
        lands("Swamp", 2, opp);
        oppCasts("Rabid Frenzy", w2);
        choices(opp).payUnless = true;
        resolve();
        AssertJUnit.assertEquals("paid 1: it resolves", 401, pt(current(w2)));
        AssertJUnit.assertEquals(2, tapped(opp));
    }

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    @Test
    public void enchantersWand() {
        newGame();
        final Card wand = creature("Enchanters Wand", me);
        final Card art = enter("Reapers Talisman", opp);
        final Card ench = enter("Radiant Anthem", opp);
        wand.setSickness(false);
        activate(wand, "Destroy target", art);
        AssertJUnit.assertTrue(in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue("sacrificed", in(wand, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(ench, ZoneType.Battlefield));
        final Card wand2 = enter("Enchanters Wand", me);
        activate(wand2, "Destroy target", ench);
        AssertJUnit.assertTrue("an enchantment too", in(ench, ZoneType.Graveyard));

        newGame();
        lands("Plains", 3, me);
        final Card w = creature("Enchanters Wand", me);
        final Card elf = creature("Arbor Elf", me);
        elf.addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        game.copyLastState();
        final Card anthem = enter("Radiant Anthem", me);
        final SpellAbility blink = ability(current(w), "Exile up to two");
        blink.setActivatingPlayer(me);
        AssertJUnit.assertTrue("sorcery speed", blink.getRestrictions().isSorcerySpeed());
        cast(me, blink, targeting(elf, anthem));
        AssertJUnit.assertEquals("2W", 3, tapped(me) - 0);
        AssertJUnit.assertEquals("returned: no counter", 0, p1p1(current(elf)));
        AssertJUnit.assertTrue(in(elf, ZoneType.Battlefield) && in(anthem, ZoneType.Battlefield));
        AssertJUnit.assertEquals("they came back under my control", me, current(elf).getController());
        AssertJUnit.assertTrue("the Wand tapped", current(w).isTapped());
        // no Auras, no other players' permanents
        newGame();
        lands("Forest", 5, me);
        final Card w3 = creature("Enchanters Wand", me);
        final Card land = lands("Forest", 1, me).get(0);
        final Card aura = hand("Lotus Garden", me);
        cast(aura, land);
        final Card theirs = creature("Arbor Elf", opp);
        final SpellAbility blink2 = ability(current(w3), "Exile up to two");
        blink2.setActivatingPlayer(me);
        AssertJUnit.assertTrue("not an Aura", !blink2.canTarget(current(aura)));
        AssertJUnit.assertTrue("not their creature", !blink2.canTarget(current(theirs)));
        AssertJUnit.assertTrue("my creature or enchantment", blink2.canTarget(current(w3)) == false);
    }

    @Test
    public void entropicChangeling() {
        newGame();
        final Card c = creature("Entropic Changeling", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.CHANGELING) && current(c).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(current(c).getType().hasCreatureType("Elf"));
        mana(c, "Add {R}");
        AssertJUnit.assertEquals("R", 1, pool(MagicColor.RED));
        AssertJUnit.assertTrue("sacrificed", in(c, ZoneType.Graveyard));
        newGame();
        final Card c2 = creature("Entropic Changeling", me);
        attack(me, null, c2);
        AssertJUnit.assertEquals("haste: attacked", 19, opp.getLife());
    }

    @Test
    public void enlistAnUnderdog() {
        newGame();
        library(me, "Swamp", "Mountain", "Woolly Thoctar", "Rabid Frenzy", "Arbor Elf", "Ornithopter", "Brutal Subjugation", "Radiant Anthem");
        lands("Forest", 1, me);
        choices(me).prefer = called("Arbor Elf");
        cast(hand("Enlist an Underdog", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals("the rest went to the bottom", "Swamp", me.getCardsIn(ZoneType.Library).get(0).getName());
        final List<Card> lib = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        final Set<String> bottom = new HashSet<>();
        for (int i = lib.size() - 6; i < lib.size(); i++) {
            bottom.add(lib.get(i).getName());
        }
        AssertJUnit.assertEquals(Set.of("Mountain", "Woolly Thoctar", "Rabid Frenzy", "Ornithopter", "Brutal Subjugation", "Radiant Anthem"), bottom);

        // only a nonsorcery card with mana value 2 or less may be taken
        newGame();
        library(me, "Swamp", "Brutal Subjugation", "Woolly Thoctar", "Rabid Frenzy", "Woolly Thoctar", "Rabid Frenzy", "Woolly Thoctar", "Brutal Subjugation");
        lands("Forest", 1, me);
        choices(me).prefer = e -> e instanceof Card;
        cast(hand("Enlist an Underdog", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals("nothing to take", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("all seven to the bottom", "Swamp", me.getCardsIn(ZoneType.Library).get(0).getName());
    }

    @Test
    public void fieryFervor() {
        newGame();
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        choices(me).confirm = true;
        final Card f = enter("Fiery Fervor", me);
        AssertJUnit.assertTrue("I sacrificed a creature", in(mine, ZoneType.Graveyard));
        AssertJUnit.assertTrue("so each opponent does", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals("and my creature's death pinged them", 19, opp.getLife());
        final Card next = creature("Arbor Elf", me);
        kill(next);
        AssertJUnit.assertEquals("whenever a creature I control dies", 18, opp.getLife());
        final Card theirs2 = creature("Arbor Elf", opp);
        kill(theirs2);
        AssertJUnit.assertEquals("their creatures dying don't count", 18, opp.getLife());

        newGame();
        final Card mine2 = creature("Arbor Elf", me);
        final Card theirs3 = creature("Woolly Thoctar", opp);
        choices(me).confirm = false;
        enter("Fiery Fervor", me);
        AssertJUnit.assertTrue("declined", in(mine2, ZoneType.Battlefield) && in(theirs3, ZoneType.Battlefield));

        newGame();
        final Card theirs4 = creature("Woolly Thoctar", opp);
        choices(me).confirm = true;
        enter("Fiery Fervor", me);
        AssertJUnit.assertTrue("nothing to sacrifice: they keep theirs", in(theirs4, ZoneType.Battlefield));
    }

    @Test
    public void garruksCommand() {
        newGame();
        lands("Forest", 7, me);
        final Card art = enter("Reapers Talisman", opp);
        final Card ench = enter("Radiant Anthem", opp);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).modes.add("Destroy up to two");
        choices(me).modes.add("three 2/1");
        final Card spell = hand("Garruks Command", me);
        spell.getFirstSpellAbility().setActivatingPlayer(me);
        cast(me, spell.getFirstSpellAbility(), targeting(art, ench, elf));
        AssertJUnit.assertEquals("2GGGGG", 7, tapped(me));
        AssertJUnit.assertTrue(in(art, ZoneType.Graveyard) && in(ench, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not a creature", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertEquals("three Wolves", 3, tokens(me).size());
        for (final Card w : tokens(me)) {
            AssertJUnit.assertEquals(201, pt(w));
            AssertJUnit.assertTrue(w.getColor().hasGreen() && w.getType().hasCreatureType("Wolf"));
        }

        newGame();
        lands("Forest", 7, me);
        final Card e = creature("Arbor Elf", me);
        final Card c1 = grave("Ornithopter", me);
        final Card c2 = grave("Mountain", me);
        final Card sorcery = grave("Rabid Frenzy", me);
        choices(me).modes.add("+1/+1 and gain trample");
        choices(me).modes.add("Return up to two");
        final Card spell2 = hand("Garruks Command", me);
        cast(me, spell2.getFirstSpellAbility(), targeting(c1, c2, sorcery));
        AssertJUnit.assertEquals("1/1 and +1/+1", 202, pt(current(e)));
        AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.TRAMPLE) && current(e).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("two nonsorcery cards", in(c1, ZoneType.Hand) && in(c2, ZoneType.Hand));
        AssertJUnit.assertTrue("not a sorcery", in(sorcery, ZoneType.Graveyard));
    }

    @Test
    public void glademaker() {
        newGame();
        final Card g = creature("Glademaker", me);
        AssertJUnit.assertEquals(1, g.getNetToughness());
        enter("Mountain", me);
        AssertJUnit.assertEquals("landfall: +2/+2", 203, pt(current(g)));
        enter("Mountain", opp);
        AssertJUnit.assertEquals("an opponent's land doesn't", 203, pt(current(g)));

        newGame();
        lands("Forest", 1, me);
        final Card g2 = creature("Glademaker", me);
        final Card land = hand("Mountain", me);
        final SpellAbility untapped = ability(current(g2), "Put a land card from your hand");
        untapped.setActivatingPlayer(me);
        AssertJUnit.assertFalse("Q needs it tapped", untapped.canPlay());
        g2.setTapped(true);
        activate(g2, "Put a land card from your hand");
        AssertJUnit.assertTrue("put into play", in(land, ZoneType.Battlefield));
        AssertJUnit.assertFalse("untapped for Q", current(g2).isTapped());
        AssertJUnit.assertEquals("landfall too", 203, pt(current(g2)));
        AssertJUnit.assertEquals("1", 1, tapped(me));

        newGame();
        lands("Forest", 1, me);
        final Card sick = enter("Glademaker", me);
        hand("Mountain", me);
        final SpellAbility sa = ability(current(sick), "Put a land card from your hand");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("can't be activated if summoning sick", sa.canPlay());
    }

    @Test
    public void lotusGarden() {
        newGame();
        lands("Forest", 4, me);
        final Card target = lands("Forest", 1, me).get(0);
        final Card other = lands("Forest", 1, me).get(0);
        final Card garden = hand("Lotus Garden", me);
        cast(garden, target);
        AssertJUnit.assertEquals(target, current(garden).getEnchantingCard());
        untapAll(me);
        me.getManaPool().clearPool(false);
        mana(target, null);
        AssertJUnit.assertEquals("G and three more", 4, me.getManaPool().totalMana());
        int most = 0;
        for (final int col : new int[] {MagicColor.WHITE, MagicColor.BLUE, MagicColor.BLACK, MagicColor.RED, MagicColor.GREEN}) {
            most = Math.max(most, pool(col));
        }
        AssertJUnit.assertTrue("three of one colour", most >= 3);
        me.getManaPool().clearPool(false);
        mana(other, null);
        AssertJUnit.assertEquals("an unenchanted land makes one", 1, me.getManaPool().totalMana());
    }

    @Test
    public void rabidFrenzy() {
        newGame();
        lands("Swamp", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final Card spell = hand("Rabid Frenzy", me);
        cast(spell, elf);
        AssertJUnit.assertEquals("+3/+0", 401, pt(current(elf)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertTrue("rebound: exiled", in(spell, ZoneType.Exile));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("the effect ended with the turn", 101, pt(current(elf)));
        choices(me).confirm = true;
        choices(me).targets = List.of(current(elf));
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertEquals("rebound at my next upkeep", 401, pt(current(elf)));
        AssertJUnit.assertTrue("then it goes to the graveyard", in(spell, ZoneType.Graveyard));
    }

    @Test
    public void radiantAnthem() {
        newGame();
        lands("Plains", 3, me);
        lands("Mountain", 2, me);
        final Card a = hand("Radiant Anthem", me);
        AssertJUnit.assertTrue("flash", current(a).hasFlashSupertype());
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        cast(a);
        AssertJUnit.assertEquals("affinity for Plains: 4W costs 2", 2, tapped(me));
        AssertJUnit.assertEquals("+1/+1 for mine", 202, pt(current(mine)));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
    }

    @Test
    public void rangerTactics() {
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card a = creature("Arbor Elf", me);
        final Card must = creature("Arbor Elf", me);
        final Card b = creature("Woolly Thoctar", opp);
        final int hand = count(me, ZoneType.Hand);
        library(me, "Mountain", "Mountain", "Mountain", "Mountain");
        final int[] scry = new int[1];
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onScry(final forge.game.event.GameEventScry e) {
                scry[0] += e.toTop() + e.toBottom();
            }
        });
        final SpellAbility sa = hand("Ranger Tactics", me).getFirstSpellAbility();
        cast(me, sa, targeting(must, a));
        AssertJUnit.assertFalse("can't be blocked", CombatUtil.canBlock(current(a), current(b)));
        AssertJUnit.assertTrue("the other can be", CombatUtil.canBlock(current(must), current(b)));
        final forge.game.combat.Combat none = new forge.game.combat.Combat(me);
        none.addAttacker(current(must), opp);
        AssertJUnit.assertNotNull("must be blocked if able", CombatUtil.validateBlocks(none, opp));
        final forge.game.combat.Combat blocked = new forge.game.combat.Combat(me);
        blocked.addAttacker(current(must), opp);
        blocked.addBlocker(current(must), current(b));
        AssertJUnit.assertNull(CombatUtil.validateBlocks(blocked, opp));
        AssertJUnit.assertEquals("scry 3", 3, scry[0]);
        AssertJUnit.assertEquals("then draw a card", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(hand + 1, count(me, ZoneType.Hand));
        // it ends at the end of the turn
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue(CombatUtil.canBlock(current(a), current(b)));

        // "up to one": no targets at all
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        cast(hand("Ranger Tactics", me));
        AssertJUnit.assertEquals(1, me.getNumDrawnThisTurn());
    }

    @Test
    public void rushwoodAncient() {
        newGame();
        lands("Forest", 3, me);
        final Card r = creature("Rushwood Ancient", me);
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.HASTE));
        me.setLandsPlayedThisTurn(1);
        AssertJUnit.assertTrue("an additional land", me.canPlayLand(hand("Forest", me), false, null));
        me.setLandsPlayedThisTurn(2);
        AssertJUnit.assertFalse("but only one", me.canPlayLand(hand("Forest", me), false, null));
        me.setLandsPlayedThisTurn(0);
        final long lands = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count();
        activate(r, "gets +3/+3");
        AssertJUnit.assertEquals("+3/+3", 505, pt(current(r)));
        AssertJUnit.assertEquals("sacrificed a land", lands - 1, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());

        newGame();
        final Card r2 = creature("Woolly Thoctar", me);
        me.setLandsPlayedThisTurn(1);
        AssertJUnit.assertFalse("without it only one", me.canPlayLand(hand("Forest", me), false, null));
    }

    @Test
    public void sandstormSquall() {
        newGame();
        lands("Mountain", 4, me);
        grave("Arbor Elf", me);
        grave("Arbor Elf", me);
        grave("Ornithopter", me);
        grave("Ornithopter", me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card mine = creature("Woolly Thoctar", me);
        final Card sq = hand("Sandstorm Squall", me);
        AssertJUnit.assertTrue(current(sq).hasKeyword(Keyword.DELVE));
        cast(sq);
        AssertJUnit.assertEquals("delve 4: 7R costs 4 lands", 4, tapped(me));
        AssertJUnit.assertEquals("four cards exiled", 4, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue("4 damage to each creature, mine too", in(big, ZoneType.Graveyard) && in(mine, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 2, me);
        final Card c = hand("Sandstorm Squall", me);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void savageTwister() {
        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 1, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        final Card spell = hand("Savage Twister", me);
        AssertJUnit.assertTrue("flash", current(spell).hasFlashSupertype());
        spell.getFirstSpellAbility().setXManaCostPaid(1);
        cast(spell);
        AssertJUnit.assertEquals("X+1 = 2", 2, current(big).getDamage());
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("XRG", 3, tapped(me));

        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 1, me);
        final Card big2 = creature("Woolly Thoctar", opp);
        final Card spell2 = hand("Savage Twister", me);
        spell2.getFirstSpellAbility().setXManaCostPaid(1);
        final SpellAbility put = put(me, spell2.getFirstSpellAbility(), targeting());
        lands("Island", 2, opp);
        put(opp, hand("Mana Leak", opp).getFirstSpellAbility(), targeting(put));
        resolve();
        AssertJUnit.assertEquals("can't be countered", 2, current(big2).getDamage());
    }

    @Test
    public void satyrEnchanter() {
        newGame();
        final Card s = creature("Satyr Enchanter", me);
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.SHROUD));
        final SpellAbility frenzy = hand("Rabid Frenzy", opp).getFirstSpellAbility();
        frenzy.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("can't be targeted", frenzy.canTarget(current(s)));
        AssertJUnit.assertTrue(frenzy.canTarget(creature("Arbor Elf", me)));
        lands("Plains", 3, me);
        lands("Swamp", 1, me);
        cast(hand("Radiant Anthem", me));
        AssertJUnit.assertEquals("an enchantment spell draws", 1, me.getNumDrawnThisTurn());
        cast(hand("Rabid Frenzy", me), me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getName().equals("Arbor Elf")).findFirst().get());
        AssertJUnit.assertEquals("a sorcery doesn't", 1, me.getNumDrawnThisTurn());
    }

    @Test
    public void rhudaiPathfinder() {
        newGame();
        lands("Forest", 2, me);
        lands("Mountain", 1, me);
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card r = creature("Rhudai Pathfinder", me);
        AssertJUnit.assertEquals(101, pt(current(r)));
        activate(r, "gets +X/+X");
        AssertJUnit.assertEquals("Forest, Mountain, Island, Swamp: +4/+4", 505, pt(current(r)));
        AssertJUnit.assertEquals("1G", 2, tapped(me));
        untapAll(me);
        final SpellAbility again = ability(current(r), "gets +X/+X");
        again.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only once each turn", again.canPlay());
    }

    @Test
    public void scrappyCalf() {
        newGame();
        lands("Plains", 2, me);
        final Card calf = grave("Scrappy Calf", me);
        library(me, "Woolly Thoctar", "Scrappy Calf", "Arbor Elf");
        final List<Card> before = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        cast(me, ability(current(calf), "Search your library"), targeting());
        AssertJUnit.assertTrue("exiled from the graveyard", in(calf, ZoneType.Exile));
        AssertJUnit.assertEquals("a Minotaur card into my hand", 1, countNamed(me, ZoneType.Hand, "Scrappy Calf"));
        AssertJUnit.assertEquals("1W", 2, tapped(me));
        final List<Card> after = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        AssertJUnit.assertEquals(before.size() - 1, after.size());
        AssertJUnit.assertEquals("the library wasn't shuffled", "Arbor Elf", after.get(0).getName());
        AssertJUnit.assertEquals("Woolly Thoctar", after.get(1).getName());
    }

    @Test
    public void sagesWand() {
        newGame();
        final Card wand = creature("Sages Wand", me);
        final Card elf = creature("Arbor Elf", me);
        activate(wand, "Target creature gets +3/+3", elf);
        AssertJUnit.assertEquals(404, pt(current(elf)));
        AssertJUnit.assertTrue("sacrificed", in(wand, ZoneType.Graveyard));

        newGame();
        lands("Forest", 3, me);
        final Card w = creature("Sages Wand", me);
        library(me, "Swamp", "Brutal Subjugation", "Rabid Frenzy", "Mountain", "Radiant Anthem", "Savage Twister");
        final SpellAbility sa = ability(current(w), "Look at the top five");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue("sorcery speed", sa.getRestrictions().isSorcerySpeed());
        choices(me).prefer = called("Mountain");
        cast(me, sa, targeting());
        choices(me).prefer = null;
        AssertJUnit.assertEquals("a land card from among them", 1, countNamed(me, ZoneType.Hand, "Mountain"));
        AssertJUnit.assertEquals("the sixth card is now on top", "Swamp", me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("2G", 3, tapped(me));
        AssertJUnit.assertTrue(current(w).isTapped());
        final Set<String> bottom = new HashSet<>();
        final List<Card> lib = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        for (int i = lib.size() - 4; i < lib.size(); i++) {
            bottom.add(lib.get(i).getName());
        }
        AssertJUnit.assertEquals(Set.of("Brutal Subjugation", "Rabid Frenzy", "Radiant Anthem", "Savage Twister"), bottom);

        // a creature or land card only
        newGame();
        lands("Forest", 3, me);
        final Card w2 = creature("Sages Wand", me);
        library(me, "Brutal Subjugation", "Rabid Frenzy", "Radiant Anthem", "Savage Twister", "Rabid Frenzy");
        choices(me).prefer = e -> e instanceof Card;
        activate(w2, "Look at the top five");
        choices(me).prefer = null;
        AssertJUnit.assertEquals("no creature or land among them", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void powderKeg() {
        newGame();
        final Card keg = creature("Powder Keg", me);
        choices(me).confirm = true;
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("a fuse counter at my upkeep", 1, current(keg).getCounters(forge.game.card.CounterType.getType("FUSE")));
        keg.setTapped(false);
        final Card orn = creature("Ornithopter", opp);
        final Card elf = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        final Card tal = enter("Darksteel Replica", opp);
        final Card mineElf = creature("Arbor Elf", me);
        activate(keg, "Destroy each artifact");
        AssertJUnit.assertTrue("sacrificed", in(keg, ZoneType.Graveyard));
        AssertJUnit.assertTrue("mana value 1: the Elf dies, mine too", in(elf, ZoneType.Graveyard) && in(mineElf, ZoneType.Graveyard));
        AssertJUnit.assertTrue("other mana values stay", in(orn, ZoneType.Battlefield) && in(big, ZoneType.Battlefield) && in(tal, ZoneType.Battlefield));

        newGame();
        final Card keg2 = creature("Powder Keg", me);
        choices(me).confirm = false;
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("may: declined", 0, current(keg2).getCounters(forge.game.card.CounterType.getType("FUSE")));
        keg2.setTapped(false);
        final Card orn2 = creature("Ornithopter", opp);
        final Card elf2 = creature("Arbor Elf", opp);
        activate(keg2, "Destroy each artifact");
        AssertJUnit.assertTrue("no counters: mana value 0", in(orn2, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(elf2, ZoneType.Battlefield));
    }
}
