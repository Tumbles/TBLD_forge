package forge.tbld;

import forge.ai.PlayerControllerAi;
import forge.ai.TbldTimedControllerAi;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;

/** A timer runs for the player making a decision, whoever has priority (Brett, 2026-12-21). */
public class TbldDecisionClockTest extends TbldCardTest {

    /** A method added to the AI's controller and not to the timed one would be a decision that takes nobody's time. */
    @Test
    public void everyAiCallIsTimed() {
        final Set<String> notDecisions = Set.of("getGame", "getPlayer", "getLobbyPlayer", "isAI", "getAi", "equals", "hashCode", "toString");
        for (Class<?> c = PlayerControllerAi.class; c != Object.class; c = c.getSuperclass()) {
            for (final Method m : c.getDeclaredMethods()) {
                final int mod = m.getModifiers();
                if (!Modifier.isPublic(mod) || Modifier.isStatic(mod) || Modifier.isFinal(mod) || m.isSynthetic()
                        || notDecisions.contains(m.getName())) {
                    continue;
                }
                AssertJUnit.assertTrue("TbldTimedControllerAi lacks " + m, Arrays.stream(TbldTimedControllerAi.class.getDeclaredMethods())
                        .anyMatch(t -> t.getName().equals(m.getName()) && Arrays.equals(t.getParameterTypes(), m.getParameterTypes())));
            }
        }
    }

    /** A forced sacrifice and blocks on the other player's turn are the chooser's time. */
    @Test
    public void choosingOnTheOtherPlayersTurnIsTheChoosersTime() {
        newGame();
        for (final Player p : game.getPlayers()) {
            p.dangerouslySetController(new TbldTimedControllerAi(game, p, p.getLobbyPlayer(), p));
        }
        lands("Swamp", 2, me);
        creature("Arbor Elf", opp);
        creature("Arbor Elf", opp);
        final Card attacker = creature("Woolly Thoctar", me);
        game.getTbldDecisionClock().drain();

        cast(me, hand("Cannibals Supper", me).getFirstSpellAbility(), targeting(opp));
        AssertJUnit.assertTrue(spent(opp) > 0);

        playUntil(me, PhaseType.COMBAT_DECLARE_ATTACKERS);
        game.getTbldDecisionClock().drain();
        game.getPhaseHandler().mainLoopStep();
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertTrue("attacked with " + attacker, spent(opp) > 0);
    }

    private long spent(final Player p) {
        final Map<Player, Long> spent = game.getTbldDecisionClock().drain();
        return spent.getOrDefault(p, 0L);
    }
}
