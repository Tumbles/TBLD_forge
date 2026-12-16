package forge.tbld;

import forge.ai.AiAttackController;
import forge.ai.AITest;
import forge.game.Game;
import forge.game.ability.AbilityFactory;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.mana.Mana;
import forge.game.mana.ManaCostBeingPaid;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.PlayerActionConfirmMode;
import forge.game.player.PlayerController;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityView;
import forge.game.trigger.Trigger;
import forge.game.trigger.WrappedAbility;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.input.InputPayManaOfCostPayment;
import forge.player.PlayerControllerHuman;
import forge.card.mana.ManaAtom;
import forge.tbld.server.BrowserSeat;
import forge.tbld.server.CardOptions;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import forge.gui.interfaces.IGuiGame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Brett's prompt fixes of 2026-12-12: Spirited lists the abilities with a button for choosing none (no "use Spirited?" first),
 * a library search is one prompt too, Tap or Untap highlights the option that changes the permanent, identical options are
 * offered once, a copy shows the picture of what it copies, the AI always attacks with Emrakul, and floating mana isn't spent
 * by itself on a cost with Phyrexian mana.
 */
public class TbldChoicePromptsTest extends AITest {

    /** A person who records what they were asked. */
    private static final class Person extends PlayerControllerHuman {
        final List<String> confirms = new ArrayList<>();
        final List<String> spellChoices = new ArrayList<>();
        Boolean binaryDefault;

        Person(final Game game, final Player p) {
            super(game, p, p.getLobbyPlayer());
        }

        @Override
        public boolean confirmAction(final SpellAbility sa, final PlayerActionConfirmMode mode, final String message,
                final List<String> options, final Card cardToShow, final Map<String, Object> params) {
            confirms.add(message);
            return true;
        }

        @Override
        public boolean confirmTrigger(final WrappedAbility wrapper) {
            confirms.add("trigger of " + wrapper.getHostCard());
            return true;
        }

        @Override
        public SpellAbility chooseSingleSpellForEffect(final List<SpellAbility> spells, final SpellAbility sa, final String title,
                final Map<String, Object> params) {
            spellChoices.add((params != null && Boolean.TRUE.equals(params.get("Optional")) ? "optional " : "required ") + spells.size());
            return null; // the button for choosing none
        }

        @Override
        public boolean chooseBinary(final SpellAbility sa, final String question, final PlayerController.BinaryChoiceType kind,
                final Boolean defaultVal) {
            binaryDefault = defaultVal;
            return defaultVal == null || defaultVal;
        }
    }

    /** A client that answers nothing (false, 0 or null to everything). */
    private static IGuiGame silentGui() {
        return (IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class }, (proxy, method, args) -> {
            final Class<?> type = method.getReturnType();
            if (type == boolean.class) {
                return false;
            }
            if (type == int.class) {
                return 0;
            }
            return null;
        });
    }

    private Person person(final Game game, final Player me) {
        final Person person = new Person(game, me);
        person.setGui(silentGui());
        me.dangerouslySetController(person);
        return person;
    }

    @Test
    public void spiritedListsTheAbilitiesWithoutAskingFirst() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        final Card akki = addCard("Akki Rockspeaker", me);
        final Trigger trigger = akki.getTriggers().stream().filter(t -> t.hasParam("OptionalDecider")).findFirst()
                .orElseThrow(() -> new AssertionError("Akki Rockspeaker has no Spirited trigger"));
        final SpellAbility sa = trigger.ensureAbility().copy(akki, me, false, true);
        sa.setActivatingPlayer(me);
        sa.setTrigger(trigger);
        new WrappedAbility(trigger, sa, me).resolve();
        AssertJUnit.assertTrue("a person was asked " + person.confirms, person.confirms.isEmpty());
        AssertJUnit.assertEquals("one choice of its abilities, with none allowed: " + person.spellChoices, List.of("optional 1"), person.spellChoices);
        AssertJUnit.assertTrue("mana was added although none was chosen", me.getManaPool().isEmpty());
    }

    @Test
    public void searchingALibraryIsOnePrompt() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        addCardToZone("Mountain", me, ZoneType.Library);
        final SpellAbility sa = AbilityFactory.getAbility("DB$ ChangeZone | Origin$ Library | Destination$ Hand"
                + " | ChangeType$ Land | ChangeNum$ 1 | Optional$ True | ShuffleNonMandatory$ True",
                addCard("Fell Stinger", me));
        sa.setActivatingPlayer(me);
        sa.resolve();
        AssertJUnit.assertTrue("a person was asked " + person.confirms, person.confirms.isEmpty());
    }

    @Test
    public void tapOrUntapHighlightsTheOptionThatChangesIt() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        final Card thoctar = addCard("Woolly Thoctar", me);
        final SpellAbility sa = AbilityFactory.getAbility("DB$ TapOrUntap | Defined$ Self", thoctar);
        sa.setActivatingPlayer(me);
        thoctar.setTapped(true);
        sa.resolve();
        AssertJUnit.assertEquals("untap is the default for a tapped permanent", Boolean.FALSE, person.binaryDefault);
        thoctar.setTapped(false);
        sa.resolve();
        AssertJUnit.assertEquals("tap is the default for an untapped permanent", Boolean.TRUE, person.binaryDefault);
    }

    /**
     * Brett, 2026-12-16: with two lands, Bestial Uprising's 3GG chip cast it for its foretell cost (the only thing the engine
     * could play). A chip that can't be paid is marked, foretell has its own chip, and a click on the 3GG chip plays nothing.
     */
    @Test
    public void aCostChipPlaysOnlyThatWayToCastIt() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        addCard("Forest", me);
        addCard("Forest", me);
        final Card uprising = addCardToZone("Bestial Uprising", me, ZoneType.Hand);
        final com.google.gson.JsonObject j = new com.google.gson.JsonObject();
        BrowserSeat.addCastCosts(j, uprising, me.getId());
        AssertJUnit.assertTrue("costs: " + j, j.has("costs"));
        com.google.gson.JsonObject normal = null;
        com.google.gson.JsonObject foretell = null;
        for (final com.google.gson.JsonElement e : j.getAsJsonArray("costs")) {
            final com.google.gson.JsonObject o = e.getAsJsonObject();
            if (!o.has("alt")) {
                normal = o;
            } else if (o.get("alt").getAsString().startsWith("Foretell")) {
                foretell = o;
            }
        }
        AssertJUnit.assertNotNull("the 3GG cost is listed: " + j, normal);
        AssertJUnit.assertNotNull("foretell has its own chip: " + j, foretell);
        AssertJUnit.assertTrue("3GG can't be paid with two Forests: " + normal, normal.has("off"));
        AssertJUnit.assertFalse("foretell's 2 can be paid: " + foretell, foretell.has("off"));
        // Each chip names exactly its own way: the 3GG chip finds the 3GG spell, which can't be paid (a click does nothing)
        final SpellAbility foretellSa = CardOptions.find(uprising, me, foretell.get("key").getAsString());
        AssertJUnit.assertNotNull("the foretell chip finds foretelling", foretellSa);
        AssertJUnit.assertTrue(foretellSa.isForetelling());
        final SpellAbility normalSa = CardOptions.find(uprising, me, normal.get("key").getAsString());
        AssertJUnit.assertNotNull("the 3GG chip finds the 3GG spell", normalSa);
        AssertJUnit.assertTrue(normalSa.isSpell() && normalSa.getAlternativeCost() == null);
        AssertJUnit.assertFalse(CardOptions.payable(normalSa, me));
        AssertJUnit.assertNull("a chip the card doesn't offer finds nothing", CardOptions.find(uprising, me, "nope"));
        // Once foretold, its owner sees its front in exile; the opponent sees a face-down card (Brett, 2026-12-16)
        // From the hand: one mode, counted as the person chooses them (before the card moves to the stack)
        final SpellAbility fromHand = uprising.getFirstSpellAbility();
        fromHand.setActivatingPlayer(me);
        AssertJUnit.assertEquals(1, forge.game.ability.AbilityUtils.calculateAmount(uprising, fromHand.getParam("CharmNum"), fromHand));
        foretellSa.setActivatingPlayer(me);
        foretellSa.resolve();
        final Card foretold = me.getCardsIn(ZoneType.Exile).getFirst();
        AssertJUnit.assertTrue("foretold face down", foretold.isFaceDown());
        AssertJUnit.assertTrue("its owner sees its front", BrowserSeat.ownFaceDownInExile(foretold.getView(), me.getView()));
        AssertJUnit.assertEquals("Bestial Uprising", foretold.getView().getAlternateState().getName());
        final Player opp = game.getPlayers().get(0);
        AssertJUnit.assertFalse("the opponent doesn't", BrowserSeat.ownFaceDownInExile(foretold.getView(), opp.getView()));
        AssertJUnit.assertFalse("the opponent can't look at it", foretold.getView().canBeShownTo(opp.getView()));
        // Cast from exile for its foretell cost: both modes may be chosen, counted the same way (Brett, 2026-12-16)
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me, 3);
        final SpellAbility fromExile = foretold.getAllPossibleAbilities(me, false).stream()
                .filter(SpellAbility::isForetold).findFirst().orElseThrow(() -> new AssertionError("no foretold cast"));
        fromExile.setActivatingPlayer(me);
        AssertJUnit.assertEquals(2, forge.game.ability.AbilityUtils.calculateAmount(foretold, fromExile.getParam("CharmNum"), fromExile));
        // Its chip finds the foretold cast (Brett, 2026-12-16: the chip did nothing). The engine makes that cast afresh, with a
        // new id, every time it is asked; the chip's key names it all the same.
        for (int i = 0; i < 6; i++) {
            addCard("Forest", me);
        }
        final com.google.gson.JsonObject fj = new com.google.gson.JsonObject();
        BrowserSeat.addCastCosts(fj, foretold, me.getId());
        final com.google.gson.JsonObject chip = onlyChip(fj, "Foretold");
        AssertJUnit.assertFalse("6GG can be paid with eight Forests: " + chip, chip.has("off"));
        final SpellAbility first = CardOptions.find(foretold, me, chip.get("key").getAsString());
        final SpellAbility again = CardOptions.find(foretold, me, chip.get("key").getAsString());
        AssertJUnit.assertNotNull("the foretold chip finds the foretold cast", first);
        AssertJUnit.assertTrue(first.isForetold());
        AssertJUnit.assertTrue("a new copy each time", first != again && first.getId() != again.getId());
        AssertJUnit.assertTrue(CardOptions.payable(first, me));
    }

    /** The only chip with this label (its "alt"), failing the test if there is none or several. */
    private static com.google.gson.JsonObject onlyChip(final com.google.gson.JsonObject j, final String label) {
        com.google.gson.JsonObject found = null;
        for (final com.google.gson.JsonElement e : j.has("costs") ? j.getAsJsonArray("costs") : new com.google.gson.JsonArray()) {
            final com.google.gson.JsonObject o = e.getAsJsonObject();
            if (o.has("alt") && o.get("alt").getAsString().startsWith(label)) {
                AssertJUnit.assertNull("two " + label + " chips: " + j, found);
                found = o;
            }
        }
        AssertJUnit.assertNotNull("no " + label + " chip: " + j, found);
        return found;
    }

    /**
     * Every button on a card names its option by a key made from what the option is, never by an engine id (Brett, 2026-12-16:
     * "take abilities like cycling into account"): cycling from the hand, flashback from the graveyard (made afresh each time,
     * like foretold), a land's mana symbols. The key is the same when the engine is asked again and differs between options.
     */
    @Test
    public void buttonsOnCardsFindTheirOption() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        for (int i = 0; i < 9; i++) {
            addCard("Forest", me);
        }
        // Cycling from the hand, beside the card's own cost
        final Card banners = addCardToZone("Banners Raised", me, ZoneType.Hand);
        addCard("Mountain", me);
        final com.google.gson.JsonObject bj = new com.google.gson.JsonObject();
        BrowserSeat.addCastCosts(bj, banners, me.getId());
        final com.google.gson.JsonObject cycling = onlyChip(bj, "Cycling");
        final SpellAbility cycle = CardOptions.find(banners, me, cycling.get("key").getAsString());
        AssertJUnit.assertNotNull("the cycling chip finds cycling", cycle);
        AssertJUnit.assertTrue("cycling: " + cycle, cycle.isCycling());
        com.google.gson.JsonObject cast = null;
        for (final com.google.gson.JsonElement e : bj.getAsJsonArray("costs")) {
            if (!e.getAsJsonObject().has("alt")) {
                cast = e.getAsJsonObject();
            }
        }
        AssertJUnit.assertNotNull("the R chip: " + bj, cast);
        AssertJUnit.assertFalse("cycling and casting have different keys", cast.get("key").getAsString().equals(cycling.get("key").getAsString()));
        AssertJUnit.assertTrue(CardOptions.find(banners, me, cast.get("key").getAsString()).isSpell());
        // Flashback from the graveyard: a new copy each time the engine is asked, the same key
        final Card renaissance = addCardToZone("Creeping Renaissance", me, ZoneType.Graveyard);
        final com.google.gson.JsonObject rj = new com.google.gson.JsonObject();
        BrowserSeat.addCastCosts(rj, renaissance, me.getId());
        final String flashback = onlyChip(rj, "Flashback").get("key").getAsString();
        final SpellAbility fb1 = CardOptions.find(renaissance, me, flashback);
        final SpellAbility fb2 = CardOptions.find(renaissance, me, flashback);
        AssertJUnit.assertNotNull("the flashback chip finds flashback", fb1);
        AssertJUnit.assertTrue(fb1.isFlashback() && fb2.isFlashback() && fb1.getId() != fb2.getId());
        AssertJUnit.assertEquals(flashback, CardOptions.key(fb2));
        // A land's mana symbol: its mana ability
        final Card forest = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getName().equals("Forest")).findFirst().orElseThrow();
        final SpellAbility tap = forest.getManaAbilities().getFirst();
        AssertJUnit.assertSame(tap, CardOptions.find(forest, me, CardOptions.key(tap)));
    }

    @Test
    public void identicalAbilitiesAreOfferedOnce() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Card myr = addCard("Gold Myr", me);
        addCard("Gold Myr", me);
        game.getAction().checkStaticAbilities();
        final List<SpellAbilityView> views = new ArrayList<>();
        for (final SpellAbility sa : myr.getManaAbilities()) {
            views.add(sa.getView());
        }
        AssertJUnit.assertEquals("two Gold Myrs give each Myr two identical mana abilities: " + views, 2, views.size());
        AssertJUnit.assertEquals(1, BrowserSeat.withoutDuplicates(views).size());
        final Card other = addCard("Woolly Thoctar", me);
        AssertJUnit.assertEquals("two cards are two choices", 2, BrowserSeat.withoutDuplicates(List.of(myr.getView(), other.getView())).size());
    }

    @Test
    public void copiesShowThePictureOfWhatTheyCopy() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Card thoctar = addCard("Woolly Thoctar", me);
        final Card stinger = addCard("Fell Stinger", me);
        stinger.addRemembered(thoctar);
        final SpellAbility clone = AbilityFactory.getAbility("DB$ Clone | Defined$ Remembered", stinger);
        clone.setActivatingPlayer(me);
        clone.resolve();
        final Card cloned = game.getCardState(stinger);
        AssertJUnit.assertEquals("Woolly Thoctar", cloned.getName());
        final String url = BrowserSeat.copiedImageUrl(cloned);
        AssertJUnit.assertTrue("the clone shows " + url, url != null && url.contains("Woolly"));

        final SpellAbility copy = AbilityFactory.getAbility("DB$ CopyPermanent | Defined$ Self", thoctar);
        copy.setActivatingPlayer(me);
        copy.resolve();
        final Card token = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isToken).findFirst()
                .orElseThrow(() -> new AssertionError("no token copy"));
        final String tokenUrl = BrowserSeat.copiedImageUrl(token);
        AssertJUnit.assertTrue("the token copy shows " + tokenUrl, tokenUrl != null && tokenUrl.contains("Woolly"));
        AssertJUnit.assertNull("a card that isn't a copy has no copied picture", BrowserSeat.copiedImageUrl(thoctar));
    }

    @Test
    public void theAiAlwaysAttacksWithEmrakul() {
        final Game game = initAndCreateGame();
        final Player ai = game.getPlayers().get(1);
        final Player opp = game.getPlayers().get(0);
        final Card emrakul = addCard("Emrakul Unfathomable Will", ai);
        emrakul.setSickness(false);
        addCard("Woolly Thoctar", opp).setSickness(false);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, ai);
        game.getAction().checkStateEffects(true);
        final Combat combat = new Combat(ai);
        new AiAttackController(ai).declareAttackers(combat);
        AssertJUnit.assertTrue("Emrakul (0/14) didn't attack", combat.isAttacking(emrakul));
    }

    /**
     * Brett, 2026-12-15: floating mana pays, by itself, the parts of a cost only one type of mana can pay, and colorless pays
     * the generic part it covers; Phyrexian mana is left to the player, also with Autopay on.
     */
    @Test
    public void floatingManaPaysOnlyThePartsWithoutAChoice() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final PlayerControllerHuman controller = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        controller.setGui(silentGui());
        me.dangerouslySetController(controller);
        final Card myr = addCardToZone("Twisted Myr", me, ZoneType.Hand); // {3}{H}{H}
        final SpellAbility cast = myr.getFirstSpellAbility();
        cast.setActivatingPlayer(me);
        for (final String autopay : new String[] { "false", "true" }) {
            controller.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_AUTOPAY_FROM_POOL, autopay);
            me.getManaPool().clearPool(false);
            for (int i = 0; i < 5; i++) {
                me.getManaPool().addMana(new Mana((byte) ManaAtom.COLORLESS, myr, null, me));
            }
            final ManaCostBeingPaid cost = new ManaCostBeingPaid(myr.getManaCost());
            new InputPayManaOfCostPayment(controller, cost, cast, me, null, false);
            AssertJUnit.assertEquals("Autopay " + autopay + ": left to pay", "[{1/P}, {1/P}]", cost.getUnpaidShards().toString());
            AssertJUnit.assertEquals("Autopay " + autopay + ": floating mana left", 2, me.getManaPool().totalMana());
        }
        controller.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_AUTOPAY_FROM_POOL, "false");

        // {R}{G}{W} with R, G and W floating: each part takes one type of mana only
        final Card thoctar = addCardToZone("Woolly Thoctar", me, ZoneType.Hand);
        me.getManaPool().clearPool(false);
        for (final byte c : new byte[] { (byte) ManaAtom.RED, (byte) ManaAtom.GREEN, (byte) ManaAtom.WHITE }) {
            me.getManaPool().addMana(new Mana(c, thoctar, null, me));
        }
        final SpellAbility cast2 = thoctar.getFirstSpellAbility();
        cast2.setActivatingPlayer(me);
        final ManaCostBeingPaid cost2 = new ManaCostBeingPaid(thoctar.getManaCost());
        new InputPayManaOfCostPayment(controller, cost2, cast2, me, null, false);
        AssertJUnit.assertTrue("Woolly Thoctar's cost was not paid from the pool", cost2.isPaid());
    }

    /** Hybrid mana is a choice: with Autopay off floating red waits for a click on {R/G}; with it on, it pays. */
    @Test
    public void autopaySwitchPaysHybridOnlyWhenOn() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final PlayerControllerHuman controller = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        controller.setGui(silentGui());
        me.dangerouslySetController(controller);
        final Card thoctar = addCardToZone("Woolly Thoctar", me, ZoneType.Hand);
        final SpellAbility cast = thoctar.getFirstSpellAbility();
        cast.setActivatingPlayer(me);
        final forge.card.mana.ManaCost hybrid = new forge.card.mana.ManaCost(new forge.card.mana.ManaCostParser("R/G"));
        me.getManaPool().addMana(new Mana((byte) ManaAtom.RED, thoctar, null, me));
        final ManaCostBeingPaid off = new ManaCostBeingPaid(hybrid);
        new InputPayManaOfCostPayment(controller, off, cast, me, null, false);
        AssertJUnit.assertFalse("paid by itself with Autopay off", off.isPaid());
        controller.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_AUTOPAY_FROM_POOL, "true");
        final ManaCostBeingPaid on = new ManaCostBeingPaid(hybrid);
        new InputPayManaOfCostPayment(controller, on, cast, me, null, false);
        AssertJUnit.assertTrue("Autopay on didn't pay from the pool", on.isPaid());
        AssertJUnit.assertEquals(0, me.getManaPool().totalMana());
    }

    /** Brett, 2026-12-15: mana a player applies goes to the generic part of {3}{H}{H} before the Phyrexian part. */
    @Test
    public void manaGoesToTheMoreRestrictivePartFirst() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Card myr = addCardToZone("Twisted Myr", me, ZoneType.Hand);
        final ManaCostBeingPaid cost = new ManaCostBeingPaid(myr.getManaCost());
        cost.payMana(new Mana((byte) ManaAtom.COLORLESS, myr, null, me), me.getManaPool());
        cost.payMana(new Mana((byte) ManaAtom.BLUE, myr, null, me), me.getManaPool());
        AssertJUnit.assertEquals("[{1}, {1/P}, {1/P}]", cost.getUnpaidShards().toString());
    }
}
