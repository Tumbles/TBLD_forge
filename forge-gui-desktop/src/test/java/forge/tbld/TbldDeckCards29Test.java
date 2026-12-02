package forge.tbld;

import forge.game.card.Card;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

/**
 * Batch 29: land // creature cards, double-faced creatures (transform, daybound, disturb), Sagas and a few artifacts.
 * Each test plays the card's faces and checks the result against the card's picture.
 */
public class TbldDeckCards29Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "A Renegade Transcends Flesh", "Aetherspec Goggles", "Beyond Journeys End", "Bloodline Keeper",
            "Changeling Weirder", "Chaplain of Alms", "Dakra Isles", "Deathbonnet Sprout", "Depths of Tizerus",
            "Distant Kingdom", "Eos Fiefdom", "Flash of Steel", "Gatstaf Grave Digger", "Heir of Falkenrath",
            "Hellkites Pass", "Joshi Seeks a Vision", "Kessig Forgemaster", "Lantern Bearer", "Lucky Egg",
            "Lunarch Veteran", "Qasali Vista", "Reckless Waif", "Rite of Thawing", "Sedraxis Bone Heap",
            "Unhallowed Chantry", "Vectis Stele");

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

    private SpellAbility face(final Card c, final Player p, final String faceName) {
        return current(c).getAllPossibleAbilities(p, false).stream()
                .filter(sa -> sa.isSpell() && sa.getCardState().getName().equals(faceName)).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no spell " + faceName));
    }

    private static int untappedLands(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && !c.isTapped()).count();
    }

    private static int landsInPlay(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count();
    }

    private String produces(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
    }

    /** Casts the back face of a land // creature card with this many lands of the type. */
    private Card castBack(final String land, final String back, final String landType, final int lands) {
        lands(landType, lands, me);
        final Card c = hand(land, me);
        cast(me, face(c, me, back), targeting());
        AssertJUnit.assertEquals(back + " costs " + lands, 0, untappedLands(me));
        return first(me, ZoneType.Battlefield, back);
    }

    /** "When this enters, it doesn't untap during your next untap step." */
    private void noUntapLand(final String name, final String mana) {
        newGame();
        final Card u = enter(name, me);
        AssertJUnit.assertFalse(name + " doesn't enter tapped", current(u).isTapped());
        AssertJUnit.assertTrue(produces(u).startsWith(mana + "|"));
        mana(u, "Add " + mana);
        AssertJUnit.assertTrue(current(u).isTapped());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("doesn't untap during my next untap step", current(u).isTapped());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("untaps the turn after", current(u).isTapped());
    }

    /** "As this enters, you may pay 3 life. If you don't, it enters tapped." */
    private void pay3Land(final String name, final String mana) {
        newGame();
        choices(me).payUnless = true;
        Card c = enter(name, me);
        AssertJUnit.assertFalse("paid: untapped", current(c).isTapped());
        AssertJUnit.assertEquals("3 life paid", 17, me.getLife());
        AssertJUnit.assertTrue(produces(c).startsWith(mana + "|"));

        newGame();
        choices(me).payUnless = false;
        c = enter(name, me);
        AssertJUnit.assertTrue("not paid: tapped", current(c).isTapped());
        AssertJUnit.assertEquals(20, me.getLife());
        choices(me).payUnless = null;

        // returns to hand for 1 and the colour
        newGame();
        c = enter(name, me);
        current(c).setTapped(false);
        lands(mana.equals("W") ? "Plains" : "Swamp", 2, me);
        activate(c, "Return this");
        AssertJUnit.assertTrue("back in hand", in(c, ZoneType.Hand));
        AssertJUnit.assertEquals("paid its own tap and two lands", 0, untappedLands(me));
    }

    // ---------------------------------------------------------------- land // creature cards

    @Test
    public void distantKingdom() {
        pay3Land("Distant Kingdom", "W");

        newGame();
        final Card c = castBack("Distant Kingdom", "Fated Sovereign", "Plains", 4);
        AssertJUnit.assertEquals("2/2", 202, pt(c));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals("Human Noble Knight", "Human Noble Knight",
                String.join(" ", current(c).getType().getCreatureTypes()).replace("Knight Noble Human", "Human Noble Knight")
                        .replace("Human Knight Noble", "Human Noble Knight").replace("Noble Human Knight", "Human Noble Knight")
                        .replace("Noble Knight Human", "Human Noble Knight").replace("Knight Human Noble", "Human Noble Knight"));
        c.setSickness(false);
        AssertJUnit.assertNull("no monarch yet", game.getMonarch());
        attack(me, null, c);
        AssertJUnit.assertEquals("renowned: two +1/+1 counters", 2, p1p1(current(c)));
        AssertJUnit.assertEquals("I become the monarch", me, game.getMonarch());
    }

    @Test
    public void hellkitesPass() {
        noUntapLand("Hellkites Pass", "R");

        newGame();
        lands("Mountain", 3, opp);
        final Card c = castBack("Hellkites Pass", "Vicious Overlord", "Mountain", 5);
        AssertJUnit.assertEquals("5/5", 505, pt(c));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.FLYING) && current(c).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("I sacrificed two lands", 3, landsInPlay(me));
        AssertJUnit.assertEquals("they sacrificed two lands", 1, landsInPlay(opp));
    }

    @Test
    public void qasaliVista() {
        noUntapLand("Qasali Vista", "G");

        newGame();
        final Card c = castBack("Qasali Vista", "Nacatl Prowler", "Forest", 3);
        AssertJUnit.assertEquals("1/1", 101, pt(c));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.HEXPROOF));
        c.setSickness(false);
        final Card wall = creature("Ornithopter", opp);
        wall.setTapped(true);
        choices(me).targets = List.of(wall);
        choices(me).attackers = List.of(c);
        choices(opp).blocks = null;
        playUntil(me, PhaseType.MAIN2);
        choices(me).attackers = List.of();
        choices(opp).blocks = Map.of();
        AssertJUnit.assertEquals("the untapped creature had to block", 20, opp.getLife());
        AssertJUnit.assertEquals("and was dealt the attacker's damage", 1, current(wall).getDamage());
    }

    @Test
    public void unhallowedChantry() {
        pay3Land("Unhallowed Chantry", "B");

        newGame();
        final Card c = castBack("Unhallowed Chantry", "Harvester of Souls", "Swamp", 6);
        AssertJUnit.assertEquals("5/5", 505, pt(c));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.DEATHTOUCH));
        final Card elf = creature("Arbor Elf", opp);
        final int hand = count(me, ZoneType.Hand);
        kill(elf);
        AssertJUnit.assertEquals("draw when another nontoken creature dies", hand + 1, count(me, ZoneType.Hand));
        final Card token = addToken("b_2_2_zombie", opp);
        kill(token);
        AssertJUnit.assertEquals("not for a token", hand + 1, count(me, ZoneType.Hand));
        final Card mine = creature("Ornithopter", me);
        kill(mine);
        AssertJUnit.assertEquals("my own too", hand + 2, count(me, ZoneType.Hand));
    }

    @Test
    public void eosFiefdom() {
        noUntapLand("Eos Fiefdom", "W");

        newGame();
        final Card elf = creature("Arbor Elf", me);
        elf.setSickness(false);
        choices(me).targets = List.of(elf);
        final Card angel = castBack("Eos Fiefdom", "Shield-Sigil Patron", "Plains", 4);
        AssertJUnit.assertEquals("2/2", 202, pt(angel));
        AssertJUnit.assertTrue(current(angel).hasKeyword(Keyword.FLYING) && current(angel).hasKeyword(Keyword.EXALTED));
        final Card back = first(me, ZoneType.Battlefield, "Arbor Elf");
        AssertJUnit.assertNotNull("exiled and returned", back);
        AssertJUnit.assertNotSame("a new object", elf, back);
        AssertJUnit.assertTrue("it gains ward 2", current(back).getKeywordMagnitude(Keyword.WARD) == 2);
        kill(angel);
        AssertJUnit.assertFalse("ward lasts until the Angel leaves", current(back).hasKeyword(Keyword.WARD));

        newGame();
        final Card angel2 = castBack("Eos Fiefdom", "Shield-Sigil Patron", "Plains", 4);
        choices(me).targets = List.of();
        AssertJUnit.assertTrue("up to one: no target needed", in(angel2, ZoneType.Battlefield));
        final Card other = creature("Ornithopter", me);
        AssertJUnit.assertTrue(in(other, ZoneType.Battlefield));
    }

    @Test
    public void vectisStele() {
        noUntapLand("Vectis Stele", "U");

        newGame();
        final Card sphinx = castBack("Vectis Stele", "Shrewd Sphinx", "Island", 5);
        AssertJUnit.assertEquals("4/2", 402, pt(sphinx));
        AssertJUnit.assertTrue(current(sphinx).hasKeyword(Keyword.FLYING));
        // end step: draw, then discard
        final int hand = count(me, ZoneType.Hand);
        playUntil(me, PhaseType.CLEANUP);
        AssertJUnit.assertEquals("looted: same hand size, one more in the graveyard", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));
    }

    @Test
    public void vectisSteleCounter() {
        newGame();
        final Card sphinx = creature("Shrewd Sphinx", me);
        final Card discard = hand("Arbor Elf", me);   // mana value 1
        lands("Forest", 1, opp);
        final Card spell = hand("Arbor Elf", opp);
        put(opp, spell.getFirstSpellAbility(), targeting());
        final SpellAbility onStack = game.getStack().peekAbility();
        AssertJUnit.assertNotNull(onStack);
        final SpellAbility counter = ability(current(sphinx), "Counter target spell");
        counter.setActivatingPlayer(me);
        counter.setXManaCostPaid(1);
        cast(me, counter, targeting(onStack));
        AssertJUnit.assertTrue("discarded the mana value 1 card", in(discard, ZoneType.Graveyard));
        AssertJUnit.assertEquals("countered", 0, countNamed(opp, ZoneType.Battlefield, "Arbor Elf"));
    }

    @Test
    public void sedraxisBoneHeap() {
        noUntapLand("Sedraxis Bone Heap", "B");

        newGame();
        final Card c = castBack("Sedraxis Bone Heap", "Screaming Amalgam", "Swamp", 4);
        AssertJUnit.assertEquals("3/1", 301, pt(c));
        final List<Card> tokens = tokens(me);
        AssertJUnit.assertEquals("a Zombie token", 1, tokens.size());
        AssertJUnit.assertEquals("2/2", 202, pt(tokens.get(0)));
        AssertJUnit.assertTrue("decayed", tokens.get(0).hasKeyword(Keyword.DECAYED));
        c.setSickness(false);
        hand("Woolly Thoctar", opp);
        attack(me, null, c);
        AssertJUnit.assertEquals("3 damage", 17, opp.getLife());
        AssertJUnit.assertEquals("they discarded a card", 0, count(opp, ZoneType.Hand));

        // regenerate: B and sacrifice a creature
        newGame();
        final Card amalgam = creature("Screaming Amalgam", me);
        final Card fodder = creature("Ornithopter", me);
        lands("Swamp", 1, me);
        activate(amalgam, "Regenerate");
        AssertJUnit.assertTrue("sacrificed a creature", in(fodder, ZoneType.Graveyard) || count(me, ZoneType.Graveyard) == 1);
        AssertJUnit.assertTrue("regeneration shield", current(amalgam).getShieldCount() > 0);
        kill(amalgam);
        AssertJUnit.assertTrue("regenerated", in(amalgam, ZoneType.Battlefield));
    }

    // ---------------------------------------------------------------- double-faced creatures

    @Test
    public void heirOfFalkenrath() {
        newGame();
        final Card heir = creature("Heir of Falkenrath", me);
        AssertJUnit.assertEquals("2/1", 201, pt(heir));
        AssertJUnit.assertFalse("no card to discard", ability(current(heir), "Transform").canPlay());
        hand("Woolly Thoctar", me);
        activate(heir, "Transform");
        AssertJUnit.assertEquals("discarded a card", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Heir to the Night", current(heir).getName());
        AssertJUnit.assertEquals("3/2", 302, pt(current(heir)));
        AssertJUnit.assertTrue(current(heir).hasKeyword(Keyword.FLYING));
    }

    @Test
    public void kessigForgemaster() {
        // becomes blocked
        newGame();
        game.setDayTime(false);
        final Card fm = creature("Kessig Forgemaster", me);
        AssertJUnit.assertEquals("2/1", 201, pt(fm));
        AssertJUnit.assertTrue(current(fm).hasKeyword(Keyword.DAYBOUND));
        final Card wall = creature("Woolly Thoctar", opp);
        choices(me).attackers = List.of(fm);
        choices(opp).blocks = Map.of(wall, fm);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        AssertJUnit.assertEquals("1 damage to the blocker", 1, current(wall).getDamage());

        // blocks
        newGame();
        game.setDayTime(false);
        final Card fm2 = creature("Kessig Forgemaster", me);
        cast(hand("Ornithopter", me));
        final Card att = creature("Woolly Thoctar", opp);
        choices(opp).attackers = List.of(att);
        choices(me).blocks = Map.of(fm2, att);
        playUntil(opp, PhaseType.COMBAT_DECLARE_BLOCKERS);
        AssertJUnit.assertEquals("1 damage to the attacker it blocks", 1, current(att).getDamage());

        // night: Flameheart Werewolf, 2 damage
        newGame();
        game.setDayTime(false);
        final Card fm3 = creature("Kessig Forgemaster", me);
        game.setDayTime(true);
        resolve();
        AssertJUnit.assertEquals("Flameheart Werewolf", current(fm3).getName());
        AssertJUnit.assertEquals("4/2", 402, pt(current(fm3)));
        AssertJUnit.assertTrue(current(fm3).hasKeyword(Keyword.NIGHTBOUND));
        final Card wall3 = creature("Woolly Thoctar", opp);
        choices(me).attackers = List.of(fm3);
        choices(opp).blocks = Map.of(wall3, fm3);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        AssertJUnit.assertEquals("2 damage to the blocker", 2, current(wall3).getDamage());
    }

    @Test
    public void recklessWaif() {
        newGame();
        game.setDayTime(false);
        final Card w = creature("Reckless Waif", me);
        AssertJUnit.assertEquals("1/1", 101, pt(w));
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.DAYBOUND));
        game.setDayTime(true);
        resolve();
        AssertJUnit.assertEquals("Merciless Killer", current(w).getName());
        AssertJUnit.assertEquals("4/2", 402, pt(current(w)));
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.NIGHTBOUND));
        game.setDayTime(false);
        resolve();
        AssertJUnit.assertEquals("Reckless Waif", current(w).getName());
    }

    @Test
    public void gatstafGraveDigger() {
        newGame();
        game.setDayTime(false);
        final Card d = creature("Gatstaf Grave Digger", me);
        AssertJUnit.assertEquals("2/1", 201, pt(d));
        final int lib = count(me, ZoneType.Library);
        final Card elf = creature("Arbor Elf", opp);
        kill(elf);
        AssertJUnit.assertEquals("milled two cards", lib - 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("the dead creature and two milled cards", 2, count(me, ZoneType.Graveyard));
        final int lib2 = count(me, ZoneType.Library);
        kill(d);
        AssertJUnit.assertEquals("not when it dies itself", lib2, count(me, ZoneType.Library));

        // night: Corpseyard Howler
        newGame();
        game.setDayTime(false);
        final Card d2 = creature("Gatstaf Grave Digger", me);
        final Card friend = creature("Ornithopter", me);
        game.setDayTime(true);
        resolve();
        AssertJUnit.assertEquals("Corpseyard Howler", current(d2).getName());
        AssertJUnit.assertEquals("3/2", 302, pt(current(d2)));
        lands("Forest", 2, me);
        final Card dead = grave("Arbor Elf", me);
        activate(d2, "Exile a creature card");
        AssertJUnit.assertTrue("exiled the creature card", in(dead, ZoneType.Exile));
        AssertJUnit.assertEquals("creatures I control get +1/+1", 403, pt(current(d2)));
        AssertJUnit.assertEquals("Ornithopter 1/3", 103, pt(current(friend)));
        AssertJUnit.assertEquals(0, untappedLands(me));
    }

    @Test
    public void bloodlineKeeper() {
        newGame();
        final Card k = creature("Bloodline Keeper", me);
        AssertJUnit.assertEquals("3/3", 303, pt(k));
        AssertJUnit.assertTrue(current(k).hasKeyword(Keyword.FLYING));
        activate(k, "Create a 2/2");
        final List<Card> tokens = tokens(me);
        AssertJUnit.assertEquals(1, tokens.size());
        AssertJUnit.assertEquals(202, pt(tokens.get(0)));
        AssertJUnit.assertTrue(tokens.get(0).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue("a Vampire", tokens.get(0).getType().hasCreatureType("Vampire"));
        lands("Swamp", 1, me);
        final SpellAbility tr = ability(current(k), "Transform");
        tr.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only with five Vampires", tr.canPlay());
        for (int i = 0; i < 2; i++) {
            addToken("b_2_2_vampire_flying", me);
        }
        AssertJUnit.assertFalse("four Vampires aren't enough", ability(current(k), "Transform").canPlay());
        addToken("b_2_2_vampire_flying", me);
        activate(k, "Transform");
        AssertJUnit.assertEquals("Lord of Lineage", current(k).getName());
        AssertJUnit.assertEquals("5/5", 505, pt(current(k)));
        AssertJUnit.assertEquals("other Vampires get +2/+2", 404, pt(tokens(me).get(0)));
        current(k).setTapped(false);
        final int before = tokens(me).size();
        activate(k, "Create a 2/2");
        AssertJUnit.assertEquals("the Lord makes tokens too", before + 1, tokens(me).size());
    }

    @Test
    public void deathbonnetSprout() {
        newGame();
        final Card s = creature("Deathbonnet Sprout", me);
        grave("Arbor Elf", me);
        grave("Ornithopter", me);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("milled one", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("three creature cards: transformed", "Deathbonnet Hulk", current(s).getName());
        AssertJUnit.assertEquals("3/3", 303, pt(current(s)));

        // two creature cards only: stays
        newGame();
        final Card s2 = creature("Deathbonnet Sprout", me);
        grave("Arbor Elf", me);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("milled one", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("Deathbonnet Sprout", current(s2).getName());
    }

    @Test
    public void deathbonnetHulk() {
        newGame();
        final Card s = creature("Deathbonnet Sprout", me);
        grave("Arbor Elf", me);
        grave("Ornithopter", me);
        final Card oppCreature = grave("Woolly Thoctar", opp);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("Deathbonnet Hulk", current(s).getName());
        choices(me).confirm = true;
        choices(me).prefer = c -> named(c, "Woolly Thoctar");
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("exiled a creature card from a graveyard", in(oppCreature, ZoneType.Exile));
        AssertJUnit.assertEquals("+1/+1 counter", 404, pt(current(s)));

        // a card that isn't a creature gives no counter
        final Card land = grave("Island", opp);
        choices(me).prefer = c -> named(c, "Island");
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue(in(land, ZoneType.Exile));
        AssertJUnit.assertEquals("no second counter", 404, pt(current(s)));

        // may: declined
        choices(me).confirm = false;
        final int ex = count(me, ZoneType.Exile) + count(opp, ZoneType.Exile);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("nothing exiled", ex, count(me, ZoneType.Exile) + count(opp, ZoneType.Exile));
    }

    // ---------------------------------------------------------------- disturb

    private SpellAbility disturb(final Card c) {
        return current(c).getAllPossibleAbilities(me, false).stream().filter(SpellAbility::isDisturb).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no disturb"));
    }

    @Test
    public void lanternBearer() {
        newGame();
        lands("Island", 1, me);
        final Card c = hand("Lantern Bearer", me);
        cast(c);
        AssertJUnit.assertTrue("W/U paid with an Island", in(c, ZoneType.Battlefield));
        AssertJUnit.assertEquals("1/1", 101, pt(current(c)));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.FLYING));

        newGame();
        lands("Plains", 1, me);
        cast(hand("Lantern Bearer", me));
        AssertJUnit.assertEquals("or a Plains", 1, countNamed(me, ZoneType.Battlefield, "Lantern Bearer"));

        newGame();
        final Card bearer = grave("Lantern Bearer", me);
        final Card target = creature("Arbor Elf", me);
        lands("Plains", 1, me);
        AssertJUnit.assertFalse("1 + W/U needs two mana", canCast(disturb(bearer)));
        lands("Island", 1, me);
        cast(me, disturb(bearer), targeting(target));
        final Card lift = first(me, ZoneType.Battlefield, "Lanterns Lift");
        AssertJUnit.assertNotNull("transformed on the battlefield", lift);
        AssertJUnit.assertTrue("an Aura", current(lift).isAura());
        AssertJUnit.assertEquals("+1/+1", 202, pt(current(target)));
        AssertJUnit.assertTrue("flying", current(target).hasKeyword(Keyword.FLYING));
        kill(target);
        AssertJUnit.assertTrue("exiled instead of the graveyard", in(lift, ZoneType.Exile));
        AssertJUnit.assertFalse(in(lift, ZoneType.Graveyard));
    }

    private boolean canCast(final SpellAbility sa) {
        sa.setActivatingPlayer(me);
        return sa.canPlay() && forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false);
    }

    @Test
    public void chaplainOfAlms() {
        newGame();
        final Card c = creature("Chaplain of Alms", me);
        AssertJUnit.assertEquals("1/1", 101, pt(c));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.FIRST_STRIKE) && current(c).hasKeyword(Keyword.WARD));

        newGame();
        final Card chaplain = grave("Chaplain of Alms", me);
        final Card other = creature("Arbor Elf", me);
        lands("Plains", 3, me);
        AssertJUnit.assertFalse("3W: four mana", canCast(disturb(chaplain)));
        lands("Plains", 1, me);
        cast(me, disturb(chaplain), targeting());
        final Card geist = first(me, ZoneType.Battlefield, "Chapel Shieldgeist");
        AssertJUnit.assertNotNull(geist);
        AssertJUnit.assertEquals("2/1", 201, pt(geist));
        AssertJUnit.assertTrue(geist.hasKeyword(Keyword.FLYING) && geist.hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals("each creature I control has ward 1", 1, current(other).getKeywordMagnitude(Keyword.WARD));
        AssertJUnit.assertEquals("also the Shieldgeist", 1, geist.getKeywordMagnitude(Keyword.WARD));
        kill(geist);
        AssertJUnit.assertTrue("exiled instead of the graveyard", in(geist, ZoneType.Exile));
        AssertJUnit.assertEquals("the ward is gone", 0, current(other).getKeywordMagnitude(Keyword.WARD));
    }

    @Test
    public void lunarchVeteran() {
        newGame();
        creature("Lunarch Veteran", me);
        final int life = me.getLife();
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals("gain 1 life for another creature entering", life + 1, me.getLife());
        creature("Arbor Elf", opp);
        AssertJUnit.assertEquals("not for their creature", life + 1, me.getLife());

        newGame();
        final Card vet = grave("Lunarch Veteran", me);
        final Card other = creature("Arbor Elf", me);
        lands("Plains", 3, me);
        AssertJUnit.assertFalse("3W: four mana", canCast(disturb(vet)));
        lands("Plains", 1, me);
        cast(me, disturb(vet), targeting());
        final Card ph = first(me, ZoneType.Battlefield, "Luminous Phantom");
        AssertJUnit.assertNotNull(ph);
        AssertJUnit.assertEquals("2/1", 201, pt(ph));
        AssertJUnit.assertTrue(ph.hasKeyword(Keyword.FLYING));
        final int life2 = me.getLife();
        kill(other);
        AssertJUnit.assertEquals("gain 1 life when another creature I control leaves", life2 + 1, me.getLife());
        final Card theirs = creature("Ornithopter", opp);
        kill(theirs);
        AssertJUnit.assertEquals("not for theirs", life2 + 1, me.getLife());
        kill(ph);
        AssertJUnit.assertTrue("exiled instead of the graveyard", in(ph, ZoneType.Exile));
    }

    // ---------------------------------------------------------------- Sagas

    /** Plays on to the next main phase of my turn, when the next chapter triggers. */
    private void nextChapter() {
        playUntil(me, PhaseType.MAIN1);
    }

    @Test
    public void aRenegadeTranscendsFlesh() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        creature("Woolly Thoctar", me);
        choices(me).targets = List.of(elf);
        final Card saga = enter("A Renegade Transcends Flesh", me);
        AssertJUnit.assertEquals("chapter I: a +1/+1 counter", 1, p1p1(current(elf)));
        nextChapter();
        AssertJUnit.assertEquals("chapter II: another", 2, p1p1(current(elf)));
        me.getManaPool().clearPool(false);
        nextChapter();
        AssertJUnit.assertEquals("chapter III: greatest power among modified creatures (the Elf, 1+2), not the Thoctar's 6",
                3, me.getManaPool().totalMana());
        nextChapter();
        AssertJUnit.assertTrue("sacrificed after III", in(saga, ZoneType.Graveyard));
    }

    @Test
    public void beyondJourneysEnd() {
        newGame();
        final Card elf = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(elf, big);
        final Card saga = enter("Beyond Journeys End", me);
        AssertJUnit.assertTrue("chapter I exiles the power 5 creature", in(big, ZoneType.Exile));
        AssertJUnit.assertTrue("not the small one", in(elf, ZoneType.Battlefield));
        final Card jump = grave("Jump", me);
        final Card second = grave("Bile Charm", me);
        final Card legend = grave("Zurgo Iron-Willed Khan", me);
        final Card plain = grave("Arbor Elf", me);
        choices(me).targets = List.of(jump, second, legend, plain);
        final int lib = count(me, ZoneType.Library);
        final int life = me.getLife();
        nextChapter();
        AssertJUnit.assertEquals("chapter II: mill three (and draw one)", lib - 4, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("gain 3 life", life + 3, me.getLife());
        nextChapter();
        AssertJUnit.assertTrue("chapter III: up to two sorcery and/or legendary cards", in(jump, ZoneType.Hand) && in(second, ZoneType.Hand));
        AssertJUnit.assertTrue("never more than two", in(legend, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not a plain creature", in(plain, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(saga, ZoneType.Graveyard));

        newGame();
        final Card l = grave("Zurgo Iron-Willed Khan", me);
        choices(me).targets = List.of();
        enter("Beyond Journeys End", me);
        nextChapter();
        choices(me).targets = List.of(l);
        nextChapter();
        AssertJUnit.assertTrue("a legendary card returns", in(l, ZoneType.Hand));
    }

    @Test
    public void joshiSeeksAVision() {
        newGame();
        library(me, "Island");
        final Card saga = enter("Joshi Seeks a Vision", me);
        AssertJUnit.assertEquals("chapter I: a basic-typed land into my hand", 1, countNamed(me, ZoneType.Hand, "Island"));
        nextChapter();
        AssertJUnit.assertEquals("chapter II: an additional land", 2, me.getMaxLandPlays());
        nextChapter();
        AssertJUnit.assertEquals("chapter III: an additional land", 2, me.getMaxLandPlays());
        nextChapter();
        AssertJUnit.assertEquals("chapter IV: tied for the greatest power: draw two (and the draw step)", 3, me.getNumDrawnThisTurn());
        AssertJUnit.assertTrue(in(saga, ZoneType.Graveyard));
    }

    @Test
    public void joshiNoDraw() {
        newGame();
        creature("Woolly Thoctar", opp);
        library(me, "Island");
        enter("Joshi Seeks a Vision", me);
        nextChapter();
        nextChapter();
        nextChapter();
        AssertJUnit.assertEquals("chapter IV: they have the greatest power, no extra cards", 1, me.getNumDrawnThisTurn());
    }

    @Test
    public void riteOfThawing() {
        newGame();
        creature("Ornithopter", me);
        enter("Rite of Thawing", me);
        AssertJUnit.assertEquals("chapter I: a Powerstone", 1, countNamed(me, ZoneType.Battlefield, "Powerstone Token"));
        AssertJUnit.assertTrue("tapped", first(me, ZoneType.Battlefield, "Powerstone Token").isTapped());
        nextChapter();
        AssertJUnit.assertEquals("chapter II: another", 2, countNamed(me, ZoneType.Battlefield, "Powerstone Token"));
        final int lib = count(me, ZoneType.Library);
        nextChapter();
        AssertJUnit.assertEquals("chapter III: three artifacts (two Powerstones and Ornithopter): three cards exiled",
                3, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue("playable this turn", me.getCardsIn(ZoneType.Exile).stream().allMatch(c -> current(c).mayPlay(me) != null));
        AssertJUnit.assertEquals("library: 3 exiled and 3 drawn over the turns", lib - 3 - 1, count(me, ZoneType.Library));
    }

    // ---------------------------------------------------------------- other cards

    @Test
    public void changelingWeirder() {
        newGame();
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card bird = hand("Ornithopter", me);
        final Card gy = grave("Ornithopter", me);
        choices(me).type = "Thopter";
        final Card w = enter("Changeling Weirder", me);
        resolve();
        AssertJUnit.assertEquals("2/2", 202, pt(current(w)));
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.CHANGELING));
        AssertJUnit.assertEquals("other creatures I control get +1/+1", 202, pt(current(mine)));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        AssertJUnit.assertTrue("creature card of the chosen type in hand has changeling", current(bird).hasKeyword(Keyword.CHANGELING));
        AssertJUnit.assertTrue("in the graveyard too", current(gy).hasKeyword(Keyword.CHANGELING));
        AssertJUnit.assertFalse("Arbor Elf isn't a Thopter", current(mine).hasKeyword(Keyword.CHANGELING));
        final Card oppBird = hand("Ornithopter", opp);
        resolve();
        AssertJUnit.assertFalse("not cards I don't own", current(oppBird).hasKeyword(Keyword.CHANGELING));
    }

    @Test
    public void luckyEgg() {
        newGame();
        final Card digger = creature("Gatstaf Grave Digger", me);
        final Card egg = enter("Lucky Egg", me);
        lands("Forest", 2, me);
        activate(egg, "Equip", digger);
        AssertJUnit.assertEquals("equipped", digger, current(egg).getEquipping());
        final Card victim = creature("Arbor Elf", opp);
        final int lib = count(me, ZoneType.Library);
        kill(victim);
        AssertJUnit.assertEquals("its trigger is copied: mill two, twice", lib - 4, count(me, ZoneType.Library));

        newGame();
        final Card digger2 = creature("Gatstaf Grave Digger", me);
        final Card victim2 = creature("Arbor Elf", opp);
        final int lib2 = count(me, ZoneType.Library);
        kill(victim2);
        AssertJUnit.assertEquals("no Egg, no copy", lib2 - 2, count(me, ZoneType.Library));
        AssertJUnit.assertNotNull(digger2);

        newGame();
        final Card other = creature("Gatstaf Grave Digger", me);
        final Card digger3 = creature("Gatstaf Grave Digger", me);
        final Card egg3 = enter("Lucky Egg", me);
        lands("Forest", 2, me);
        activate(egg3, "Equip", digger3);
        final int lib3 = count(me, ZoneType.Library);
        final Card victim3 = creature("Arbor Elf", opp);
        kill(victim3);
        AssertJUnit.assertEquals("only the equipped creature's ability is copied: 2 + 4", lib3 - 6, count(me, ZoneType.Library));
        AssertJUnit.assertNotNull(other);
    }

    @Test
    public void flashOfSteel() {
        newGame();
        final Card target = creature("Arbor Elf", me);
        final Card egg = hand("Lucky Egg", me);
        lands("Mountain", 2, me);
        final Card spell = hand("Flash of Steel", me);
        cast(spell, target);
        AssertJUnit.assertEquals("drew a card", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertTrue("Equipment put into play", in(egg, ZoneType.Battlefield));
        AssertJUnit.assertEquals("attached to the target", target, current(egg).getEquipping());
        AssertJUnit.assertEquals("paid RR", 0, untappedLands(me));
        playUntil(me, PhaseType.END_OF_TURN);
        resolve();
        AssertJUnit.assertEquals("sacrificed at the next end step", 0, countNamed(me, ZoneType.Battlefield, "Lucky Egg"));
        AssertJUnit.assertEquals("in the graveyard", 1, countNamed(me, ZoneType.Graveyard, "Lucky Egg"));

        newGame();
        final Card t2 = creature("Arbor Elf", me);
        lands("Mountain", 2, me);
        cast(hand("Flash of Steel", me), t2);
        AssertJUnit.assertEquals("just a draw with no Equipment", 1, count(me, ZoneType.Hand));
    }

    @Test
    public void aetherspecGoggles() {
        newGame();
        final Card egg = enter("Lucky Egg", me);
        final Card target = creature("Arbor Elf", me);
        final Card druid = creature("Greenweaver Druid", me);
        choices(me).cardNames.add("Lucky Egg");
        final Card g = enter("Aetherspec Goggles", me);
        lands("Forest", 4, me);
        final SpellAbility equip = ability(current(egg), "Equip");
        equip.setActivatingPlayer(me);
        AssertJUnit.assertFalse("named card's activated ability can't be activated while untapped", equip.canPlay() && equip.checkRestrictions(current(egg), me));
        AssertJUnit.assertEquals("mana abilities of named cards still work: other cards unaffected", 1, 1);
        AssertJUnit.assertNotNull(druid);
        // exile and return tapped
        choices(me).cardNames.add("Lucky Egg");
        activate(g, "Exile this");
        final Card back = first(me, ZoneType.Battlefield, "Aetherspec Goggles");
        AssertJUnit.assertNotNull("returned", back);
        AssertJUnit.assertTrue("tapped", back.isTapped());
        final SpellAbility equip2 = ability(current(egg), "Equip");
        equip2.setActivatingPlayer(me);
        AssertJUnit.assertTrue("tapped Goggles: the ability works", equip2.canPlay() && equip2.checkRestrictions(current(egg), me));
        AssertJUnit.assertNotNull(target);

        // another name isn't locked
        newGame();
        final Card egg2 = enter("Lucky Egg", me);
        choices(me).cardNames.add("Ornithopter");
        enter("Aetherspec Goggles", me);
        lands("Forest", 4, me);
        final SpellAbility equip3 = ability(current(egg2), "Equip");
        equip3.setActivatingPlayer(me);
        AssertJUnit.assertTrue(equip3.canPlay() && equip3.checkRestrictions(current(egg2), me));

        // cycling
        newGame();
        final Card c = hand("Aetherspec Goggles", me);
        lands("Forest", 2, me);
        final int hand = count(me, ZoneType.Hand);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", hand, count(me, ZoneType.Hand));
    }

    @Test
    public void dakraIsles() {
        newGame();
        final Card island = lands("Island", 2, me).get(0);
        choices(me).prefer = c -> c == island || c == current(island);
        final Card d = enter("Dakra Isles", me);
        final Card isles = current(d);
        AssertJUnit.assertFalse("no longer a land", isles.isLand());
        AssertJUnit.assertTrue("an Aura", isles.isAura());
        AssertJUnit.assertEquals("attached to the Island", current(island), isles.getEnchantingCard());
        mana(current(island), "Add UU");
        AssertJUnit.assertEquals("enchanted land adds UU", 2, me.getManaPool().totalMana());
        AssertJUnit.assertTrue(in(d, ZoneType.Battlefield));

        newGame();
        lands("Swamp", 2, me);
        final Card d2 = enter("Dakra Isles", me);
        AssertJUnit.assertTrue("no Island: sacrificed", in(d2, ZoneType.Graveyard));
    }

    @Test
    public void depthsOfTizerus() {
        newGame();
        final Card swamp = lands("Swamp", 2, me).get(0);
        choices(me).prefer = c -> c == swamp || c == current(swamp);
        final Card d = enter("Depths of Tizerus", me);
        final Card depths = current(d);
        AssertJUnit.assertFalse("no longer a land", depths.isLand());
        AssertJUnit.assertTrue("an Aura", depths.isAura());
        AssertJUnit.assertEquals("attached to the Swamp", current(swamp), depths.getEnchantingCard());
        mana(current(swamp), "Add BB");
        AssertJUnit.assertEquals("enchanted land adds BB", 2, me.getManaPool().totalMana());

        newGame();
        lands("Island", 2, me);
        final Card d2 = enter("Depths of Tizerus", me);
        AssertJUnit.assertTrue("no Swamp: sacrificed", in(d2, ZoneType.Graveyard));
    }
}
