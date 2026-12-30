package forge.tbld;

import com.google.common.collect.Lists;
import forge.ai.AITest;
import forge.ai.LobbyPlayerAi;
import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.mana.ManaCostBeingPaid;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.input.InputPayManaOfCostPayment;
import forge.gui.interfaces.IGuiGame;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.player.LobbyPlayerHuman;
import forge.player.PlayerControllerHuman;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import javax.swing.SwingUtilities;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Brett, 2026-12-13: casting Conclave Stone-Seeder ({3}{G}, convoke) with creatures out opened a "tap creatures" prompt
 * before the payment, without the lands. Convoke is paid in the payment prompt: no prompt of its own, a creature click pays
 * one mana, and Auto taps lands and creatures.
 */
public class TbldConvokePaymentTest extends AITest {

    @Test(timeOut = 60000)
    public void convokeIsPaidInThePaymentPrompt() throws Exception {
        Thread.currentThread().setName("Game-test"); // payments run on the game thread, as on the server
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();
        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        final AtomicBoolean autoEnabled = new AtomicBoolean();
        controller.setGui((IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class }, (proxy, method, args) -> {
            if ("updateButtons".equals(method.getName()) && args != null && args.length >= 6 && "Auto".equals(args[1])) {
                autoEnabled.set((Boolean) args[3]);
            }
            final Class<?> type = method.getReturnType();
            return type == boolean.class ? false : type == int.class ? 0 : null;
        }));
        controller.getYieldController().setPref(FPref.YIELD_TAP_TO_PAY_WHILE_PAYING, "true");

        addCards("Forest", 2, person);
        final Card first = addCardToZone("Woolly Thoctar", person, ZoneType.Battlefield);
        final Card second = addCardToZone("Woolly Thoctar", person, ZoneType.Battlefield);
        final Card seeder = addCardToZone("Conclave Stone-Seeder", person, ZoneType.Hand);
        final SpellAbility cast = seeder.getFirstSpellAbility();
        cast.setActivatingPlayer(person);

        // No convoke prompt of its own (it would wait for an answer and time the test out)
        AssertJUnit.assertTrue(controller.chooseCardsForConvokeOrImprovise(cast, seeder.getManaCost(),
                new CardCollection(List.of(first, second)), false, true, null).isEmpty());

        final ManaCostBeingPaid cost = new ManaCostBeingPaid(seeder.getManaCost());
        final InputPayManaOfCostPayment pay = new InputPayManaOfCostPayment(controller, cost, cast, person, null, false);
        pay.showMessageInitial();
        SwingUtilities.invokeAndWait(() -> { });
        AssertJUnit.assertTrue("Auto can't pay with two Forests and two creatures", autoEnabled.get());

        pay.selectCard(first, null, null);
        waitFor(() -> first.isTapped());
        AssertJUnit.assertEquals("a creature click pays one mana", 3, cost.getConvertedManaCost());

        waitFor(() -> !pay.isActivatingManaAbility()); // the prompt takes the next click once it has been redrawn
        SwingUtilities.invokeAndWait(() -> { });
        pay.selectButtonOK(); // Auto
        waitFor(cost::isPaid);
        AssertJUnit.assertTrue(second.isTapped());
        AssertJUnit.assertEquals(2, person.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count());
    }

    /** Brett, 2026-12-30: delve is paid in the payment prompt too; each graveyard card clicked pays {1}, and a second click takes it back. */
    @Test(timeOut = 60000)
    public void delveIsPaidInThePaymentPrompt() throws Exception {
        Thread.currentThread().setName("Game-test"); // payments run on the game thread, as on the server
        final Game game = initAndCreateGame();
        final Player person = game.getPlayers().get(1);
        final PlayerControllerHuman controller = new PlayerControllerHuman(game, person, person.getLobbyPlayer());
        person.dangerouslySetController(controller);
        controller.setGui((IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class }, (proxy, method, args) -> {
            final Class<?> type = method.getReturnType();
            return type == boolean.class ? false : type == int.class ? 0 : null;
        }));
        controller.getYieldController().setPref(FPref.YIELD_TAP_TO_PAY_WHILE_PAYING, "true");
        final Card first = addCardToZone("Forest", person, ZoneType.Graveyard);
        final Card second = addCardToZone("Ornithopter", person, ZoneType.Graveyard);
        final Card immense = addCardToZone("Become Immense", person, ZoneType.Hand);
        AssertJUnit.assertTrue("asked before the payment", controller.chooseCardsToDelve(5, new CardCollection(List.of(first, second))).isEmpty());

        final SpellAbility cast = immense.getFirstSpellAbility();
        cast.setActivatingPlayer(person);
        final ManaCostBeingPaid cost = new ManaCostBeingPaid(immense.getManaCost());
        final InputPayManaOfCostPayment pay = new InputPayManaOfCostPayment(controller, cost, cast, person, null, false);
        pay.showMessageInitial();
        SwingUtilities.invokeAndWait(() -> { });
        final Card[] clicks = { first, second, second };
        final int[] left = { 5, 4, 5 };
        for (int i = 0; i < clicks.length; i++) {
            pay.selectCard(clicks[i], null, null);
            final int expected = left[i];
            waitFor(() -> cost.getConvertedManaCost() == expected && !pay.isActivatingManaAbility());
            AssertJUnit.assertEquals("after click " + (i + 1), expected, cost.getConvertedManaCost());
            SwingUtilities.invokeAndWait(() -> { });
        }
        AssertJUnit.assertTrue("exiled before the cost is paid", first.isInZone(ZoneType.Graveyard));
        for (int i = 0; i < 5; i++) {
            person.getManaPool().addMana(new forge.game.mana.Mana((byte) forge.card.mana.ManaAtom.GREEN, immense, null, person));
            pay.useManaFromPool((byte) forge.card.mana.ManaAtom.GREEN);
        }
        waitFor(cost::isPaid);
        AssertJUnit.assertEquals("the clicked card is exiled once the cost is paid", List.of(first), List.copyOf(cast.takeDelvedWhilePaying()));
    }

    /**
     * Brett, 2026-12-14 (the sixth report): casting Conclave Stone-Seeder with GGGG floating and creatures out spent the pool by
     * itself. Floating mana waits for a click: the prompt opens with the pool untouched, and a pool click pays.
     */
    @Test(timeOut = 60000)
    public void floatingManaWaitsForAClick() throws Exception {
        Thread.currentThread().setName("Game-test"); // payments run on the game thread, as on the server
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();
        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        controller.setGui((IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class }, (proxy, method, args) -> {
            final Class<?> type = method.getReturnType();
            return type == boolean.class ? false : type == int.class ? 0 : null;
        }));
        controller.getYieldController().setPref(FPref.YIELD_TAP_TO_PAY_WHILE_PAYING, "true");

        addCardToZone("Woolly Thoctar", person, ZoneType.Battlefield);
        addCardToZone("Woolly Thoctar", person, ZoneType.Battlefield);
        final Card seeder = addCardToZone("Conclave Stone-Seeder", person, ZoneType.Hand);
        for (int i = 0; i < 4; i++) {
            person.getManaPool().addMana(new forge.game.mana.Mana((byte) forge.card.mana.ManaAtom.GREEN, seeder, null, person));
        }
        final SpellAbility cast = seeder.getFirstSpellAbility();
        cast.setActivatingPlayer(person);
        final ManaCostBeingPaid cost = new ManaCostBeingPaid(seeder.getManaCost());
        final InputPayManaOfCostPayment pay = new InputPayManaOfCostPayment(controller, cost, cast, person, null, false);
        pay.showMessageInitial();
        SwingUtilities.invokeAndWait(() -> { });
        AssertJUnit.assertFalse("the floating mana paid the cost by itself", cost.isPaid());
        AssertJUnit.assertEquals("floating mana was spent without a click", 4, person.getManaPool().totalMana());

        pay.useManaFromPool((byte) forge.card.mana.ManaAtom.GREEN);
        AssertJUnit.assertEquals("a pool click pays one mana", 3, person.getManaPool().totalMana());
        AssertJUnit.assertEquals(3, cost.getConvertedManaCost());
        pay.selectButtonCancel();
    }

    private static void waitFor(final java.util.function.BooleanSupplier done) throws Exception {
        final long deadline = System.currentTimeMillis() + 8000;
        while (!done.getAsBoolean() && System.currentTimeMillis() < deadline) {
            SwingUtilities.invokeAndWait(() -> { });
            Thread.sleep(50);
        }
        AssertJUnit.assertTrue("timed out", done.getAsBoolean());
    }
}
