package forge.tbld;

import com.google.common.collect.Lists;
import forge.ai.AITest;
import forge.ai.LobbyPlayerAi;
import forge.card.MagicColor;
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
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.SpellAbility;
import forge.gamemodes.match.input.InputPayManaOfCostPayment;
import forge.gui.interfaces.IGuiGame;
import forge.player.LobbyPlayerHuman;
import forge.player.PlayerControllerHuman;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import javax.swing.SwingUtilities;
import java.lang.reflect.Proxy;

/**
 * Brett, 2027-01-01: paying Sen's {2/W}{2/U}{2/B}{2/R}{2/G} ability, a land that taps for U or R, tapped for blue with its
 * blue symbol, paid the red symbol.
 */
public class TbldHybridPaymentTest extends AITest {

    @Test(timeOut = 60000)
    public void theColourClickedOnATwoColourLandIsTheColourPaid() throws Exception {
        Thread.currentThread().setName("Game-test"); // payments run on the game thread, as on the server
        initAndCreateGame();
        final java.util.List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();
        final Player me = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) me.getController();
        controller.setGui((IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class },
                (proxy, method, args) -> {
                    if ("getAbilityToPlay".equals(method.getName()) && args != null && args[1] instanceof java.util.List<?> offered && !offered.isEmpty()) {
                        return offered.get(0);
                    }
                    final Class<?> type = method.getReturnType();
                    return type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : null;
                }));
        final Card sen = addCard("Sen Fist of the Five Suns", me);
        sen.setSickness(false);
        final Card academy = addCard("Archemages Academy", me);
        final SpellAbility search = sen.getSpellAbilities().stream().filter(sa -> sa.isActivatedAbility() && sa.getDescription().contains("Search")).findFirst().get();
        final forge.card.mana.ManaCost senCost = search.getPayCosts().getTotalMana();
        // the cost is Sen's, paid for a spell in hand (an ability of its own would not be played in a test without a turn)
        final SpellAbility paidFor = addCardToZone("Condescend", me, forge.game.zone.ZoneType.Hand).getFirstSpellAbility();
        paidFor.setActivatingPlayer(me);

        final ManaCostBeingPaid cost = new ManaCostBeingPaid(senCost);
        final InputPayManaOfCostPayment pay = new InputPayManaOfCostPayment(controller, cost, paidFor, me, null, false);
        pay.showMessageInitial();
        SwingUtilities.invokeAndWait(() -> { });
        controller.presetManaChoice(academy.getId(), (byte) MagicColor.RED);
        pay.selectAbility(academy.getManaAbilities().get(0));
        final long deadline = System.currentTimeMillis() + 8000;
        while (!academy.isTapped() && System.currentTimeMillis() < deadline) {
            SwingUtilities.invokeAndWait(() -> { });
            Thread.sleep(50);
        }
        Thread.sleep(300);
        SwingUtilities.invokeAndWait(() -> { });
        AssertJUnit.assertTrue("the land was tapped", academy.isTapped());
        final String left = cost.toString(false, me.getManaPool());
        AssertJUnit.assertEquals("red clicked on a U or R land pays the red symbol", "{2/W}{2/U}{2/B}{2/G}", left);
    }
}
