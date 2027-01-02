package forge.tbld;

import forge.ai.AiController;
import forge.ai.MyrPilotAi;
import forge.ai.PlayerControllerAi;
import forge.ai.simulation.FlatMonteCarloPicker;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Brett, 2027-01-02: a Myr Tribal decklist gains life from Food only to prevent a lethal hit. */
public class TbldFoodRuleTest extends TbldCardTest {

    @Test
    public void foodIsEatenOnlyToPreventLethal() {
        newGame();
        MyrPilotAi.forceMyrTribalDecklist(me, true);
        enter("Extravagant Patisserie", me);
        lands("Mountain", 2, me);
        final Card food = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isToken).findFirst().get();
        final SpellAbility eat = food.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
        eat.setActivatingPlayer(me);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, opp);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertTrue("no threat: the Food is kept", MyrPilotAi.forbids(me, eat));

        me.setLife(2, null);
        final SpellAbility blast = hand("Galvanic Blast", opp).getFirstSpellAbility();
        blast.setActivatingPlayer(opp);
        blast.getTargets().add(me);
        game.getStack().add(blast);
        AssertJUnit.assertFalse("lethal on the stack: the Food is allowed", MyrPilotAi.forbids(me, eat));
        final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
        AssertJUnit.assertEquals(food, chosen.get(0).getHostCard());
    }

    /** The plays the heuristics turn down are also shown to the Monte Carlo picker: a forbidden one must not stay there. */
    @Test
    public void aForbiddenFoodIsNotLeftForMonteCarlo() throws Exception {
        newGame();
        MyrPilotAi.forceMyrTribalDecklist(me, true);
        enter("Extravagant Patisserie", me);
        lands("Mountain", 2, me);
        final Card food = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isToken).findFirst().get();
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        game.getAction().checkStateEffects(true);
        final AiController ai = ((PlayerControllerAi) me.getController()).getAi();
        final List<SpellAbility> all = new ArrayList<>(food.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).toList());
        final List<SpellAbility> extras = new ArrayList<>();
        final Method collect = AiController.class.getDeclaredMethod("chooseSpellAbilitiesToPlayFromList", List.class, boolean.class, int.class, List.class);
        collect.setAccessible(true);
        final Object approved = collect.invoke(ai, all, true, 4, extras);
        System.out.println("FOODPROBE approved=" + approved + " extras=" + extras);
        final Method refine = AiController.class.getDeclaredMethod("refineWithFlatMonteCarlo", List.class, List.class,
                FlatMonteCarloPicker.Config.class, FlatMonteCarloPicker.Mode.class);
        refine.setAccessible(true);
        refine.invoke(ai, approved, extras, null, FlatMonteCarloPicker.Mode.MAIN);
        AssertJUnit.assertTrue("the Food is not left for the rollouts: " + extras, extras.isEmpty());
    }
}
