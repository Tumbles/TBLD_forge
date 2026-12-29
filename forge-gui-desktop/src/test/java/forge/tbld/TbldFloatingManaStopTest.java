package forge.tbld;

import forge.ai.AITest;
import forge.card.mana.ManaAtom;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.mana.Mana;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.player.PlayerControllerHuman;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Mana in a player's pool is a stop in the current step: no auto-pass or yield skips the player's priority while it floats
 * (Brett, 2026-12-14), and passing resumes once the pool is empty.
 */
public class TbldFloatingManaStopTest extends AITest {

    @Test
    public void floatingManaStopsAutoPass() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_HOLD_PRIORITY, "false");
        person.getYieldController().setAutoPassUntilEndOfTurn(true);
        AssertJUnit.assertTrue("yielding with an empty pool passes", person.mayAutoPass());

        final Card src = addCardToZone("Plains", me, ZoneType.Battlefield);
        me.getManaPool().addMana(new Mana((byte) ManaAtom.WHITE, src, null, me));
        AssertJUnit.assertTrue(person.stopsInThisStep());
        AssertJUnit.assertFalse("a yield passed priority with mana floating", person.mayAutoPass());

        me.getManaPool().clearPool(false);
        AssertJUnit.assertFalse(person.stopsInThisStep());
        AssertJUnit.assertTrue("passing did not resume once the pool was empty", person.mayAutoPass());
    }

    /**
     * With a spell on the stack, floating mana is no stop: passing only resolves it (Brett, 2026-12-29: Myr Servitor on the
     * stack, one Desert Cache mana floating, nothing to do but mana abilities, and they were given priority).
     */
    @Test
    public void floatingManaDoesNotStopWithSomethingOnTheStack() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_HOLD_PRIORITY, "false");
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_AUTO_PASS_NO_ACTIONS, "true");
        game.getPhaseHandler().devModeSet(forge.game.phase.PhaseType.MAIN1, me);
        final Card urtet = addCard("Urtet Remnant of Memnarch", me);
        addCard("Aether Hub", me).setTapped(true);
        addCardToZone("Full Speed Ahead", me, ZoneType.Hand);
        final Card servitor = addCardToZone("Myr Servitor", me, ZoneType.Hand);
        final forge.game.spellability.SpellAbility spell = servitor.getFirstSpellAbility();
        spell.setActivatingPlayer(me);
        spell.setHostCard(game.getAction().moveToStack(servitor, spell));
        game.getStack().add(spell);
        me.getManaPool().addMana(new Mana((byte) ManaAtom.COLORLESS, urtet, null, me));
        me.getView().setHasAvailableActions(forge.ai.AvailableActions.compute(me, 5000));
        AssertJUnit.assertTrue("auto-pass stopped with only mana abilities to use", person.mayAutoPass());
    }

    @Test
    public void holdPriorityStopsLikeFloatingMana() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        person.getYieldController().setAutoPassUntilEndOfTurn(true);
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_HOLD_PRIORITY, "true");
        AssertJUnit.assertFalse("a yield passed priority with Hold priority on", person.mayAutoPass());
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_HOLD_PRIORITY, "false");
        AssertJUnit.assertTrue(person.mayAutoPass());
    }

    /**
     * Yield all switched on at a priority prompt with mana floating doesn't pass it (the stop), so the prompt stays up: it was
     * replaced by "Waiting for opponent" with no buttons and the game sat on the player's hidden prompt (Brett, 2026-12-23).
     */
    @Test
    public void yieldAllWithManaFloatingKeepsThePrompt() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        final java.util.List<String> calls = new java.util.concurrent.CopyOnWriteArrayList<>();
        person.setGui((forge.gui.interfaces.IGuiGame) java.lang.reflect.Proxy.newProxyInstance(
                forge.gui.interfaces.IGuiGame.class.getClassLoader(), new Class<?>[] { forge.gui.interfaces.IGuiGame.class },
                (proxy, method, args) -> {
                    calls.add(method.getName());
                    final Class<?> r = method.getReturnType();
                    if (r == boolean.class) {
                        return Boolean.FALSE;
                    }
                    if (r == int.class) {
                        return Integer.valueOf(0);
                    }
                    return r == long.class ? (Object) Long.valueOf(0) : null;
                }));
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_HOLD_PRIORITY, "false");
        final Card src = addCardToZone("Plains", me, ZoneType.Battlefield);
        me.getManaPool().addMana(new Mana((byte) ManaAtom.WHITE, src, null, me));
        final forge.gamemodes.match.input.InputPassPriority prompt = new forge.gamemodes.match.input.InputPassPriority(person);
        person.getInputQueue().setInput(prompt);
        calls.clear();

        person.applyYieldUpdate(new forge.gamemodes.match.YieldUpdate.SetAutoPassUntilEndOfTurn(me.getView(), true));
        AssertJUnit.assertTrue(person.getYieldController().autoPassUntilEndOfTurn());
        AssertJUnit.assertSame("the prompt passed with mana floating", prompt, person.getInputQueue().getInput());
        AssertJUnit.assertFalse("the prompt was hidden although it stays open: " + calls, calls.contains("updateAutoPassPrompt"));
    }

    /** Yield all ends with the turn even when a stop (Hold priority, floating mana) was in force at cleanup (Brett, 2026-12-16). */
    @Test
    public void yieldAllEndsWithTheTurnDespiteAStop() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_HOLD_PRIORITY, "true");
        person.getYieldController().setAutoPassUntilEndOfTurn(true);
        person.autoPassCancel();
        AssertJUnit.assertFalse("Yield all stayed on into the next turn", person.getYieldController().autoPassUntilEndOfTurn());
    }
}
