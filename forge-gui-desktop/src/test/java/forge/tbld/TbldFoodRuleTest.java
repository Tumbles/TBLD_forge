package forge.tbld;

import forge.ai.MyrPilotAi;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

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
}
