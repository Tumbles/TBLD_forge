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
import forge.card.mana.ManaAtom;
import forge.game.card.Card;
import forge.game.mana.Mana;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The X of a spell is paid for as the mana goes in (Brett, 2026-11-28): after the rest of the cost the player puts in as much
 * mana as they want for X and confirms; X is what they paid. The button that declines a payment for an effect says "Decline".
 */
public class TbldPayForXTest extends AITest {

    /** A recording stand-in for the client: every {@code updateButtons} call as {label1, enable1, label2}. */
    private final List<Object[]> buttons = Collections.synchronizedList(new ArrayList<>());

    private IGuiGame recordingGui() {
        return (IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class }, (proxy, method, args) -> {
            if ("updateButtons".equals(method.getName()) && args != null && args.length >= 6) {
                buttons.add(new Object[] { args[1], args[3], args[2] });
            }
            if ("getAbilityToPlay".equals(method.getName()) && args != null && args[1] instanceof List<?> offered && !offered.isEmpty()) {
                return offered.get(0);
            }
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

    private static void flushEdt() throws Exception {
        SwingUtilities.invokeAndWait(() -> { });
    }

    private Object[] lastButtons() {
        synchronized (buttons) {
            return buttons.isEmpty() ? null : buttons.get(buttons.size() - 1);
        }
    }

    private Game newGame() {
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();
        return game;
    }

    private void waitFor(final java.util.function.BooleanSupplier condition, final String what) throws Exception {
        final long deadline = System.currentTimeMillis() + 8000;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < deadline) {
            flushEdt();
            Thread.sleep(50);
        }
        AssertJUnit.assertTrue(what, condition.getAsBoolean());
    }

    private String describe() {
        final StringBuilder sb = new StringBuilder();
        synchronized (buttons) {
            for (final Object[] b : buttons) {
                sb.append(b[0]).append('=').append(b[1]).append(' ');
            }
        }
        return sb.toString();
    }

    private boolean mainButtonIs(final String label, final boolean enabled) {
        final Object[] b = lastButtons();
        return b != null && label.equals(b[0]) && enabled == (Boolean) b[1];
    }

    @Test(timeOut = 60000)
    public void xGoesUpAsManaIsPaidAndOkConfirmsIt() throws Exception {
        final Game game = newGame();
        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        controller.setGui(recordingGui());
        controller.getYieldController().setPref(FPref.YIELD_X_WHILE_PAYING, "true");
        final List<Card> islands = addCards("Island", 5, person);
        final Card condescend = addCardToZone("Condescend", person, ZoneType.Hand); // {X}{U}
        final SpellAbility cast = condescend.getFirstSpellAbility();
        cast.setActivatingPlayer(person);

        // what the engine decides while casting: X isn't asked, the cost starts with all the X the player could pay for
        AssertJUnit.assertTrue("Condescend's X is not paid for as the mana goes in", controller.paysForXAsTheyPay(cast));
        final int most = controller.maxXToPayFor(cast);
        AssertJUnit.assertEquals("five Islands pay {U} and four X", 4, most);
        cast.setXManaCostPaid(most);
        cast.setXPaidAsTheyPay(0);
        final ManaCostBeingPaid cost = new ManaCostBeingPaid(condescend.getManaCost());
        cost.setXManaCostPaid(most, null);

        final InputPayManaOfCostPayment pay = new InputPayManaOfCostPayment(controller, cost, cast, person, null, false);
        pay.showMessageInitial();
        flushEdt();
        waitFor(() -> mainButtonIs("Auto", false) || mainButtonIs("Auto", true), "no main button: " + lastButtons());
        AssertJUnit.assertFalse("the cost is not paid before any mana is", cost.isPaid());

        pay.selectCard(islands.get(0), null, null);
        waitFor(() -> mainButtonIs("Confirm X = 0", true), "the rest of the cost was paid but the main button doesn't confirm X: " + describe());
        AssertJUnit.assertEquals("the first Island pays for {U}, so X is 0", 0, 4 - cost.getUnpaidXMana());

        pay.selectCard(islands.get(1), null, null);
        waitFor(() -> 4 - cost.getUnpaidXMana() == 1, "X did not go up to 1 with the second Island");
        waitFor(() -> mainButtonIs("Confirm X = 1", true), "the button doesn't say X = 1: " + describe());
        pay.selectCard(islands.get(2), null, null);
        waitFor(() -> 4 - cost.getUnpaidXMana() == 2, "X did not go up to 2 with the third Island");
        AssertJUnit.assertFalse("paying for X finished the payment by itself", pay.isPaid());

        pay.selectButtonOK();
        waitFor(pay::isPaid, "OK did not finish the payment");
        AssertJUnit.assertEquals("X is what was paid", Integer.valueOf(2), cast.getXManaCostPaid());
        AssertJUnit.assertTrue(cost.isPaid());
        AssertJUnit.assertEquals("the Islands that weren't used are untapped", 2, islands.stream().filter(c -> !c.isTapped()).count());
    }

    @Test(timeOut = 60000)
    public void aPaymentForAnEffectCanBeDeclinedAndOtherPaymentsCancelled() throws Exception {
        final Game game = newGame();
        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        controller.setGui(recordingGui());
        addCards("Island", 2, person);
        final Card cast = addCardToZone("Condescend", person, ZoneType.Hand);
        final SpellAbility sa = cast.getFirstSpellAbility();
        sa.setActivatingPlayer(person);

        final InputPayManaOfCostPayment effect = new InputPayManaOfCostPayment(controller, new ManaCostBeingPaid(forge.card.mana.ManaCost.get(2)), sa, person, null, true);
        effect.showMessageInitial();
        flushEdt();
        waitFor(() -> lastButtons() != null, "no buttons for the payment for an effect");
        AssertJUnit.assertEquals("a payment for an effect is declined", "Decline", lastButtons()[2]);
        effect.selectButtonCancel();

        buttons.clear();
        final InputPayManaOfCostPayment spell = new InputPayManaOfCostPayment(controller, new ManaCostBeingPaid(forge.card.mana.ManaCost.get(2)), sa, person, null, false);
        spell.showMessageInitial();
        flushEdt();
        waitFor(() -> lastButtons() != null, "no buttons for the payment for a spell");
        AssertJUnit.assertEquals("paying for a spell is cancelled", "Cancel", lastButtons()[2]);
        spell.selectButtonCancel();
    }

    /**
     * Floating mana that covers the cost of a spell is spent without asking, but not for a payment for an effect (extort, "you may
     * pay"): mana that was already floating isn't spent unless the player pays (Brett, 2026-11-28).
     */
    @Test(timeOut = 60000)
    public void floatingManaIsNotSpentOnAPaymentForAnEffect() throws Exception {
        final Game game = newGame();
        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        controller.setGui(recordingGui());
        final Card source = addCardToZone("Condescend", person, ZoneType.Hand);
        final SpellAbility sa = source.getFirstSpellAbility();
        sa.setActivatingPlayer(person);

        person.getManaPool().addMana(new Mana((byte) ManaAtom.BLUE, source, null, person));
        final ManaCostBeingPaid forEffect = new ManaCostBeingPaid(forge.card.mana.ManaCost.get(1));
        final InputPayManaOfCostPayment effect = new InputPayManaOfCostPayment(controller, forEffect, sa, person, null, true);
        effect.showMessageInitial();
        flushEdt();
        AssertJUnit.assertFalse("floating mana was spent on a payment for an effect", forEffect.isPaid());
        AssertJUnit.assertEquals("the floating mana is still in the pool", 1, person.getManaPool().totalMana());
        effect.selectButtonCancel();

        final ManaCostBeingPaid forSpell = new ManaCostBeingPaid(forge.card.mana.ManaCost.get(1));
        final InputPayManaOfCostPayment spell = new InputPayManaOfCostPayment(controller, forSpell, sa, person, null, false);
        AssertJUnit.assertTrue("floating mana that covers a spell's cost is still spent without asking", forSpell.isPaid());
        AssertJUnit.assertEquals(0, person.getManaPool().totalMana());
        spell.selectButtonCancel();
    }
}
