package forge.tbld;

import com.google.common.collect.Lists;
import forge.ai.AITest;
import forge.ai.LobbyPlayerAi;
import forge.ai.TumbleBotEmblemRules;
import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.SpellAbility;
import forge.game.tbld.TbldEmblems;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** TumbleBot activates the Player Three emblem only while a criterion of its list holds (Brett, 2026-12-31). */
public class TbldPlayerThreeBotTest extends AITest {

    private Game game() {
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("p1", null)),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("p2", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        rules.setTbldStartingEmblems(true);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();
        return game;
    }

    private static SpellAbility activation(final Card emblem, final Player p) {
        final SpellAbility sa = emblem.getSpellAbilities().getFirst();
        sa.setActivatingPlayer(p);
        return sa;
    }

    @Test
    public void onlyWithABankedExtraTurnOrALethalExtraTurnAtTheEndStep() {
        final Game game = game();
        final Player one = game.getPlayers().get(0);
        final Player two = game.getPlayers().get(1);
        final SpellAbility sa = activation(TbldEmblems.give(game, one, 2), one);
        AssertJUnit.assertTrue("no criterion holds", TumbleBotEmblemRules.forbids(one, sa));

        // criterion 1: an extra turn is banked
        game.getPhaseHandler().addExtraTurn(one);
        AssertJUnit.assertFalse(TumbleBotEmblemRules.forbids(one, sa));
    }

    @Test
    public void endStepNeedsTheAttackAnEmptyStackAndALethalExtraTurn() {
        final Game game = game();
        final Player one = game.getPlayers().get(0);
        final Player two = game.getPlayers().get(1);
        final SpellAbility sa = activation(TbldEmblems.give(game, one, 2), one);
        final Card attacker = addCardToZone("Woolly Thoctar", one, ZoneType.Battlefield);
        two.setLife(5, null);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, one);
        AssertJUnit.assertTrue("it did not attack this turn", TumbleBotEmblemRules.forbids(one, sa));
        one.addCreaturesAttackedThisTurn(attacker, two);
        AssertJUnit.assertFalse("a 5-power creature against 5 life and no blockers", TumbleBotEmblemRules.forbids(one, sa));
        final Card blocker = addCardToZone("Woolly Thoctar", two, ZoneType.Battlefield);
        AssertJUnit.assertTrue("the only attacker can be blocked", TumbleBotEmblemRules.forbids(one, sa));
        blocker.setTapped(true);
        AssertJUnit.assertFalse("a tapped blocker stays tapped", TumbleBotEmblemRules.forbids(one, sa));
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, one);
        AssertJUnit.assertTrue("not the end step", TumbleBotEmblemRules.forbids(one, sa));
    }
}
