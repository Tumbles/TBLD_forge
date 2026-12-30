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
import forge.game.mana.ManaCostBeingPaid;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.PlaySpellAbility;
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.input.Input;
import forge.gamemodes.match.input.InputPayManaOfCostPayment;
import forge.gamemodes.match.input.InputSelectCardsFromList;
import forge.gamemodes.match.input.InputSelectTargets;
import forge.gui.interfaces.IGuiGame;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.player.LobbyPlayerHuman;
import forge.player.PlayerControllerHuman;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * A person never declares X up front (Brett, 2026-12-29). The target settles X (Twisted Myr), X is how many things a cost
 * chooses (Lodestone Myr), or X counts up as the mana is paid, one whole X at a time for XX, and mana short of a whole X
 * goes back to the pool (Gelatinous Genesis).
 */
public class TbldOpenXTest extends AITest {

    private Player me;
    private PlayerControllerHuman person;

    private Game newGame() {
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        me = game.getPlayers().get(0);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        game.getPhaseHandler().onStackResolved();
        person = (PlayerControllerHuman) me.getController();
        person.setGui((IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class }, (proxy, method, args) -> {
            if ("awaitInput".equals(method.getName())) {
                ((CountDownLatch) args[0]).await();
                return null;
            }
            if ("getAbilityToPlay".equals(method.getName()) && args != null && args[1] instanceof List<?> offered && !offered.isEmpty()) {
                return offered.get(0);
            }
            final Class<?> type = method.getReturnType();
            return type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : null;
        }));
        person.getYieldController().setPref(FPref.YIELD_X_WHILE_PAYING, "true");
        return game;
    }

    /** Activates {@code sa} the way a click does, on its own thread (the inputs it opens wait for the test). */
    private Thread activate(final SpellAbility sa) {
        final Thread t = new Thread(() -> PlaySpellAbility.playSpellAbility(person, me, sa));
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static void waitUntil(final java.util.function.BooleanSupplier condition, final String what) throws Exception {
        final long deadline = System.currentTimeMillis() + 10000;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < deadline) {
            javax.swing.SwingUtilities.invokeAndWait(() -> { });
            Thread.sleep(20);
        }
        AssertJUnit.assertTrue(what, condition.getAsBoolean());
    }

    @SuppressWarnings("unchecked")
    private <T extends Input> T waitForInput(final Class<T> kind) throws Exception {
        final long deadline = System.currentTimeMillis() + 20000;
        while (System.currentTimeMillis() < deadline) {
            final Input in = person.getInputQueue().getInput();
            if (kind.isInstance(in)) {
                return (T) in;
            }
            Thread.sleep(20);
        }
        AssertJUnit.fail("never asked with " + kind.getSimpleName() + "; open: " + person.getInputQueue().getInput());
        return null;
    }

    @Test(timeOut = 60000)
    public void theTargetSettlesX() throws Exception {
        final Game game = newGame();
        final Card myr = addCard("Twisted Myr", me); // gets an X H H ability below
        final Card lodestone = addCardToZone("Lodestone Myr", me, ZoneType.Graveyard); // mana value 3
        final Card thoctar = addCardToZone("Woolly Thoctar", me, ZoneType.Graveyard); // not an artifact
        addCards("Swamp", 5, me);
        // no card in the set has this ability since card patch 27 changed Twisted Myr, so the test gives it one
        myr.setSVar("X", "Count$xPaid");
        final SpellAbility ability = forge.game.ability.AbilityFactory.getAbility("AB$ ChangeZone | Cost$ X 1P 1P | Origin$ Graveyard | Destination$ Battlefield"
                + " | ValidTgts$ Artifact.Creature+YouOwn+cmcEQX | TgtPrompt$ Select target artifact creature card", myr);
        ability.setActivatingPlayer(me);

        final Thread t = activate(ability);
        final InputSelectTargets targets = waitForInput(InputSelectTargets.class);
        AssertJUnit.assertTrue("X isn't open while the target is chosen", ability.isXOpen());
        AssertJUnit.assertTrue("Lodestone Myr (mana value 3) can't be targeted before X is known", ability.canTarget(lodestone));
        AssertJUnit.assertFalse("a non-artifact creature card is offered", ability.canTarget(thoctar));
        targets.selectCard(lodestone, null, null);
        Thread.sleep(300);
        if (person.getInputQueue().getInput() == targets) {
            targets.selectButtonOK();
        }

        final InputPayManaOfCostPayment pay = waitForInput(InputPayManaOfCostPayment.class);
        AssertJUnit.assertEquals("the target didn't settle X", Integer.valueOf(3), ability.getXManaCostPaid());
        AssertJUnit.assertFalse(ability.isXOpen());
        pay.selectButtonCancel();
        t.join(20000);
        AssertJUnit.assertTrue("cancelling left nothing on the stack", game.getStack().isEmpty());
        AssertJUnit.assertFalse("cancelling left X open", ability.isXOpen());
        AssertJUnit.assertEquals("cancelling left lands tapped", 0, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isTapped).count());
    }

    @Test(timeOut = 60000)
    public void xIsHowManyTheCostChooses() throws Exception {
        final Game game = newGame();
        final Card myr = addCard("Lodestone Myr", me); // 1, tap X other untapped artifacts: +X/+X
        final List<Card> thopters = addCards("Ornithopter", 3, me);
        addCard("Mountain", me);
        final SpellAbility ability = myr.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();

        final Thread t = activate(ability);
        final InputSelectCardsFromList tap = waitForInput(InputSelectCardsFromList.class);
        tap.selectCard(thopters.get(0), null, null);
        tap.selectCard(thopters.get(2), null, null);
        tap.selectButtonOK();

        final InputPayManaOfCostPayment pay = waitForInput(InputPayManaOfCostPayment.class);
        AssertJUnit.assertEquals("X is how many artifacts were tapped", Integer.valueOf(2), ability.getXManaCostPaid());
        pay.selectCard(me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getName().equals("Mountain")).findFirst().get(), null, null);
        t.join(20000);
        AssertJUnit.assertFalse("the activation never finished", t.isAlive());
        AssertJUnit.assertEquals("the ability isn't on the stack", 1, game.getStack().size());
        AssertJUnit.assertTrue(thopters.get(0).isTapped() && thopters.get(2).isTapped() && !thopters.get(1).isTapped());
        game.getAction().checkStateEffects(true);
        game.getStack().resolveStack();
        AssertJUnit.assertEquals("Lodestone Myr didn't get +2/+2", 4, myr.getNetPower());
    }

    @Test(timeOut = 60000)
    public void xxGoesUpOnlyForWholeXAndTheRestGoesBackToThePool() throws Exception {
        newGame();
        final List<Card> forests = addCards("Forest", 6, me);
        final Card genesis = addCardToZone("Gelatinous Genesis", me, ZoneType.Hand); // X X G
        final SpellAbility cast = genesis.getFirstSpellAbility();
        cast.setActivatingPlayer(me);
        // what the engine does as the mana payment starts (PlaySpellAbility.payManaCost)
        cast.setXManaCostPaid(2);
        cast.setXPaidAsTheyPay(0);
        final ManaCostBeingPaid cost = new ManaCostBeingPaid(genesis.getManaCost());
        cost.setXManaCostPaid(2, null);

        final InputPayManaOfCostPayment pay = new InputPayManaOfCostPayment(person, cost, cast, me, null, false);
        pay.showMessageInitial();
        for (int i = 0; i < 4; i++) { // G, then three mana for X
            pay.selectCard(forests.get(i), null, null);
            final int paidSoFar = i + 1;
            waitUntil(() -> cast.getPayingMana().size() == paidSoFar, "Forest " + paidSoFar + " didn't pay");
        }
        waitUntil(() -> cost.getUnpaidXMana() == 1, "three Forests for X should leave one of the four X mana unpaid");
        pay.selectButtonOK();
        waitUntil(pay::isPaid, "OK didn't finish the payment");
        AssertJUnit.assertEquals("three mana for XX is X = 1", Integer.valueOf(1), cast.getXManaCostPaid());
        AssertJUnit.assertEquals("the mana short of X = 2 wasn't put back in the pool", 1, me.getManaPool().totalMana());
    }

    @Test(timeOut = 60000)
    public void aCostReductionRaisesTheMostX() throws Exception {
        final Game game = newGame();
        addCard("Baral Chief of Compliance", me); // instants and sorceries cost {1} less
        final List<Card> forests = addCards("Forest", 4, me);
        final Card genesis = addCardToZone("Gelatinous Genesis", me, ZoneType.Hand); // X X G
        final SpellAbility cast = genesis.getFirstSpellAbility();
        cast.setActivatingPlayer(me);
        game.getAction().checkStateEffects(true);

        final Thread t = activate(cast);
        final InputPayManaOfCostPayment pay = waitForInput(InputPayManaOfCostPayment.class);
        for (int i = 0; i < 4; i++) {
            pay.selectCard(forests.get(i), null, null);
            final int paidSoFar = i + 1;
            waitUntil(() -> cast.getPayingMana().size() == paidSoFar || !t.isAlive(), "Forest " + paidSoFar + " didn't pay");
        }
        t.join(20000);
        AssertJUnit.assertFalse("with every Forest tapped there is nothing left to confirm", t.isAlive());
        AssertJUnit.assertEquals("four Forests and {1} less pay {G} and XX for X = 2", 2, game.getStack().peekAbility().getXManaCostPaid().intValue());
    }
}
