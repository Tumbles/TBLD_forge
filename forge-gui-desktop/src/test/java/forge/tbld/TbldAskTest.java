package forge.tbld;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.ability.AbilityFactory;
import forge.game.ability.AbilityUtils;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.player.DelayedReveal;
import forge.game.player.Player;
import forge.game.player.PlayerController;
import forge.game.spellability.SpellAbility;
import forge.game.tbld.TbldAsk;
import forge.game.trigger.Trigger;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.input.InputSelectCardsFromList;
import forge.gui.interfaces.IGuiGame;
import forge.player.PlayerControllerHuman;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** How a person is asked for choices (Brett, 2026-12-30): the buttons of a selection prompt, the wording, and coins that flip without a call. */
public class TbldAskTest extends AITest {

    /** A person whose client records the buttons it is sent, and who picks the first card offered. */
    private static final class Person extends PlayerControllerHuman {
        /** The latest buttons: the main one, the second one, and whether the main one is enabled. */
        String buttons;
        final List<String> offered = new ArrayList<>();
        int calls;

        Person(final Game game, final Player p) {
            super(game, p, p.getLobbyPlayer());
            setGui((IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class }, (proxy, method, args) -> {
                if (method.getName().equals("updateButtons") && args.length == 6) {
                    buttons = args[1] + "/" + args[2] + "/" + args[3];
                }
                final Class<?> type = method.getReturnType();
                return type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : null;
            }));
            p.dangerouslySetController(this);
        }

        @Override
        public boolean separatesAbilityText() {
            return true;
        }

        @Override
        public boolean chooseBinary(final SpellAbility sa, final String question, final PlayerController.BinaryChoiceType kind,
                final Boolean defaultVal) {
            calls++;
            return true;
        }

        @Override
        public Card chooseSingleCardForZoneChange(final ZoneType destination, final List<ZoneType> origin, final SpellAbility sa,
                final CardCollection fetchList, final DelayedReveal delayedReveal, final String selectPrompt, final boolean isOptional,
                final Player decider) {
            offered.add(fetchList.toString());
            return fetchList.getFirst();
        }
    }

    private InputSelectCardsFromList select(final Person person, final int min, final int max, final boolean optional, final Card... cards) {
        final InputSelectCardsFromList input = new InputSelectCardsFromList(person, min, max, new CardCollection(List.of(cards)), null);
        input.setCancelAllowed(optional);
        if (optional) {
            input.setDeclineLabel("Decline");
        }
        input.showMessage();
        return input;
    }

    @Test
    public void anOptionalSingleChoiceHasOnlyDecline() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = new Person(game, me);
        final InputSelectCardsFromList input = select(person, 0, 1, true, addCard("Ornithopter", me));
        AssertJUnit.assertEquals("Decline//true", person.buttons);
        AssertJUnit.assertNull("there is nothing to reset", input.resetButton());
        input.selectButtonOK();
        AssertJUnit.assertTrue("Decline chose something", input.getSelected().isEmpty());
    }

    @Test
    public void choosingUpToANumberTurnsDeclineIntoOk() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = new Person(game, me);
        final Card thopter = addCard("Ornithopter", me);
        final InputSelectCardsFromList input = select(person, 0, 3, true, thopter, addCard("Forest", me), addCard("Mountain", me));
        AssertJUnit.assertEquals("Decline//true", person.buttons);
        AssertJUnit.assertEquals("Reset is greyed out", Boolean.FALSE, input.resetButton());
        input.selectCard(thopter, null, null);
        AssertJUnit.assertEquals("OK//true", person.buttons);
        AssertJUnit.assertEquals(Boolean.TRUE, input.resetButton());
        input.reset();
        AssertJUnit.assertTrue(input.getSelected().isEmpty());
        AssertJUnit.assertEquals("Decline//true", person.buttons);
    }

    @Test
    public void aRequiredSingleChoiceHasNoButton() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = new Person(game, me);
        final InputSelectCardsFromList input = select(person, 1, 1, false, addCard("Forest", me), addCard("Mountain", me));
        AssertJUnit.assertEquals("//false", person.buttons);
        AssertJUnit.assertNull(input.resetButton());
    }

    @Test
    public void eachOfTwoTargetsSaysWhatItIsFor() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final SpellAbility glory = addCardToZone("Martial Glory", me, ZoneType.Hand).getFirstSpellAbility();
        glory.setActivatingPlayer(me);
        AssertJUnit.assertTrue(TbldAsk.asksForSeveralTargets(glory));
        AssertJUnit.assertEquals("to get +5/+0", TbldAsk.purpose(glory));
        AssertJUnit.assertEquals("to get +0/+5", TbldAsk.purpose(glory.getSubAbility()));
    }

    @Test
    public void youMayAbilitiesAskAboutTheAction() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Card bishop = addCard("Bishop of Rebirth", me);
        final Trigger trigger = bishop.getTriggers().get(0);
        final SpellAbility sa = trigger.ensureAbility().copy(bishop, me, false, true);
        sa.setActivatingPlayer(me);
        sa.setTrigger(trigger);
        sa.getTargets().add(addCardToZone("Goblin Deathraiders", me, ZoneType.Graveyard));
        final TbldAsk.Question question = TbldAsk.may(trigger.toString(), sa);
        AssertJUnit.assertEquals("Return Goblin Deathraiders to play?", question.text());
        AssertJUnit.assertEquals(List.of("Return it", "Don't return"), question.buttons());
    }

    @Test
    public void coinsFlipWithoutACallAndAreLogged() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = new Person(game, me);
        final SpellAbility sa = AbilityFactory.getAbility("DB$ FlipCoin", addCard("Ornithopter", me));
        sa.setActivatingPlayer(me);
        sa.resolve();
        AssertJUnit.assertEquals("heads or tails was asked for", 0, person.calls);
        AssertJUnit.assertTrue(game.getGameLog().getLogEntries(null).stream().map(e -> e.message()).anyMatch(m ->
                m.endsWith(" flipped heads and won the flip.") || m.endsWith(" flipped tails and lost the flip.")));
    }

    @Test
    public void eachPlayerChoosesTheirOwnLandForSeedMystic() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Player opponent = game.getPlayers().get(0);
        final Person mine = new Person(game, me);
        final Person theirs = new Person(game, opponent);
        for (final Player p : game.getPlayers()) {
            addCardToZone("Ornithopter", p, ZoneType.Library);
        }
        final Card forest = addCardToZone("Forest", me, ZoneType.Hand);
        final Card mountain = addCardToZone("Mountain", opponent, ZoneType.Hand);
        final Card mystic = addCard("Seed Mystic", me);
        final SpellAbility sa = mystic.getSpellAbilities().stream().filter(s -> s.toString().contains("draws a card")).findFirst().orElseThrow();
        sa.setActivatingPlayer(me);
        AbilityUtils.resolve(sa);
        AssertJUnit.assertEquals(List.of("[" + forest + "]"), mine.offered);
        AssertJUnit.assertEquals(List.of("[" + mountain + "]"), theirs.offered);
    }
}
