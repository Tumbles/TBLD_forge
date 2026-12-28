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
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.gamemodes.match.input.InputAttack;
import forge.player.GamePlayerUtil;
import forge.player.LobbyPlayerHuman;
import forge.player.PlayerControllerHuman;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * Brett, 2026-12-28: TumbleBot switched on while the person was declaring attackers didn't take over. It now takes back the
 * attackers declared so far and declares as it always would.
 */
public class TbldTumbleBotTakeoverTest extends AITest {

    @Test(timeOut = 60000)
    public void tumbleBotTakesOverDeclaringAttackers() throws Exception {
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        final Player me = game.getPlayers().get(0);
        final Player opp = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, me);
        final PlayerControllerHuman person = (PlayerControllerHuman) me.getController();
        person.setGui((forge.gui.interfaces.IGuiGame) java.lang.reflect.Proxy.newProxyInstance(forge.gui.interfaces.IGuiGame.class.getClassLoader(),
                new Class<?>[] { forge.gui.interfaces.IGuiGame.class }, (proxy, method, args) -> {
                    if ("awaitInput".equals(method.getName())) {
                        ((CountDownLatch) args[0]).await();
                        return null;
                    }
                    final Class<?> type = method.getReturnType();
                    return type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : null;
                }));

        // TumbleBot attacks with the 4/4 flyer, never with the 0/2 Ornithopter
        final Card thopter = addCard("Ornithopter", me);
        final Card gargoyle = addCard("Tower Gargoyle", me);
        thopter.setSickness(false);
        gargoyle.setSickness(false);
        addCard("Woolly Thoctar", opp);

        final Combat combat = new Combat(me);
        final Thread gameThread = new Thread(() -> person.declareAttackers(me, combat));
        gameThread.start();
        final long deadline = System.currentTimeMillis() + 20000;
        while (!(person.getInputQueue().getInput() instanceof InputAttack) && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        final InputAttack input = (InputAttack) person.getInputQueue().getInput();
        AssertJUnit.assertNotNull("the person was never asked for attackers", input);
        // The person has declared the Ornithopter, then switches TumbleBot on (as BrowserSeat.setBot does)
        combat.addAttacker(thopter, opp);
        final forge.game.player.PlayerController ai = ((LobbyPlayerAi) GamePlayerUtil.createAiPlayer("person", 0, 0)).createMindSlaveController(me, me);
        me.addController(game.getNextTimestamp(), me, ai, false);
        input.handOver();
        gameThread.join(30000);

        AssertJUnit.assertFalse("TumbleBot never finished declaring", gameThread.isAlive());
        AssertJUnit.assertEquals("TumbleBot should take the Ornithopter back and attack with the Gargoyle", List.of(gargoyle), List.copyOf(combat.getAttackers()));
    }
}
