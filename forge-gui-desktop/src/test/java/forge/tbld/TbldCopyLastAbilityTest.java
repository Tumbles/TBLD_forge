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
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.SpellAbility;
import forge.player.LobbyPlayerHuman;
import forge.player.PlayerControllerHuman;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/**
 * Brett, 2026-12-20: an Adaptability Unit that became a copy of Myr Galvanizer never got the "Ability" button for the untap
 * ability, however often it was used (the original did).
 */
public class TbldCopyLastAbilityTest extends AITest {

    @Test
    public void aCopyRemembersTheAbilityActivatedFromIt() {
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();
        final Player me = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) me.getController();

        final Card original = addCard("Myr Galvanizer", me);
        final Card unit = addCard("Adaptability Unit", me);
        original.setSickness(false);
        unit.setSickness(false);
        // make the unit a copy the way its own ability does
        final SpellAbility cloneAb = unit.getSpellAbilities().get(0);
        unit.addCloneState(forge.game.card.CardFactory.getCloneStates(original, unit, cloneAb), game.getNextTimestamp());
        unit.updateStateForView();
        game.getAction().checkStaticAbilities();
        AssertJUnit.assertEquals("Myr Galvanizer", unit.getName());
        addCards("Island", 2, me);

        SpellAbility ab = null;
        for (final SpellAbility sa : unit.getAllSpellAbilities()) {
            if (sa.isActivatedAbility() && !sa.isManaAbility()) {
                ab = sa;
            }
        }
        AssertJUnit.assertNotNull(ab);
        controller.setGui((forge.gui.interfaces.IGuiGame) java.lang.reflect.Proxy.newProxyInstance(forge.gui.interfaces.IGuiGame.class.getClassLoader(),
                new Class<?>[] { forge.gui.interfaces.IGuiGame.class }, (proxy, method, args) -> {
                    final Class<?> type = method.getReturnType();
                    return type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : null;
                }));
        try {
            controller.playChosenSpellAbility(ab); // the choice is recorded first; paying may need a screen this test lacks
        } catch (final RuntimeException e) {
            // ignored
        }
        AssertJUnit.assertNotNull("the copy should remember its ability", controller.getLastActivatedAbility(unit));
    }
}
