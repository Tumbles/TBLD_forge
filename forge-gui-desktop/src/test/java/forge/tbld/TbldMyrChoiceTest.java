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
import forge.game.zone.ZoneType;
import forge.gui.interfaces.IGuiGame;
import forge.player.LobbyPlayerHuman;
import forge.player.PlayerControllerHuman;
import forge.util.ITriggerEvent;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * Brett, 2026-12-20: clicking Myr Propagator (which has "{3},{T}: copy" and, from Silver Myr, "{T}: Add {U}") only tapped it for
 * mana. With mana to pay for the other ability, a click must offer both.
 */
public class TbldMyrChoiceTest extends AITest {

    @Test
    public void clickOffersTheCopyAbilityNextToTheGrantedManaAbility() {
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
        final List<Integer> offeredCounts = new ArrayList<>();
        controller.setGui((IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class },
                (proxy, method, args) -> {
                    if ("getAbilityToPlay".equals(method.getName())) {
                        final List<?> offered = (List<?>) args[1];
                        offeredCounts.add(offered.size());
                        return offered.get(0);
                    }
                    final Class<?> type = method.getReturnType();
                    return type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : null;
                }));

        final Card silver = addCard("Silver Myr", me);
        final Card propagator = addCard("Myr Propagator", me);
        addCard("Myr Dabblers", me);
        addCard("Myr Galvanizer", me);
        addCard("Adaptability Unit", me);
        for (final Card c : addCards("Island", 3, me)) {
            c.setTapped(true);
        }
        for (final Card c : me.getCardsIn(ZoneType.Battlefield)) {
            if (c != silver) c.setSickness(false);
        }
        game.getAction().checkStaticAbilities();
        final ITriggerEvent click = (ITriggerEvent) Proxy.newProxyInstance(ITriggerEvent.class.getClassLoader(),
                new Class<?>[] { ITriggerEvent.class }, (proxy, method, args) -> method.getReturnType() == int.class ? (Object) 0 : null);
        final List<SpellAbility> abilities = propagator.getAllPossibleAbilities(me, false);
        controller.getAbilityToPlay(propagator, abilities, click);
        AssertJUnit.assertEquals("the click should ask which ability: " + abilities, List.of(2), offeredCounts);

        // Brett, 2026-12-20: a spell is always offered when clicked, even with no mana to cast it (the cost is checked as it is paid)
        offeredCounts.clear();
        final Card bolt = addCardToZone("Myr Dabblers", me, ZoneType.Hand);
        controller.getAbilityToPlay(bolt, bolt.getAllPossibleAbilities(me, false), click);
        AssertJUnit.assertEquals("a spell that can't be paid for is still offered", List.of(1), offeredCounts);
    }
}
