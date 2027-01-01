package forge.tbld;

import forge.ai.ComputerUtil;
import forge.ai.MyrPilotAi;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** Brett, 2027-01-01: Urtet's untap trigger, and Myr Winnower in a Myr Tribal decklist. */
public class TbldUrtetWinnowerTest extends TbldCardTest {

    private SpellAbility choose() {
        final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
        return chosen == null || chosen.isEmpty() ? null : chosen.get(0);
    }

    @Test
    public void myrTapBeforeUrtetUntapsThem() {
        newGame();
        enter("Urtet Remnant of Memnarch", me);
        final Card iron = creature("Iron Myr", me);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_BEGIN);
        game.getTriggerHandler().runWaitingTriggers();
        game.getStack().addAllTriggeredAbilitiesToStack();
        AssertJUnit.assertFalse("Urtet's trigger is on the stack", game.getStack().isEmpty());
        final SpellAbility tap = choose();
        AssertJUnit.assertNotNull("a mana tap, not a pass", tap);
        AssertJUnit.assertEquals(iron, tap.getHostCard());
        AssertJUnit.assertTrue(tap.isManaAbility());
    }

    @Test
    public void winnowerTapsAndSacrificesFromTheList() {
        newGame();
        MyrPilotAi.forceMyrTribalDecklist(me, true);
        final Card winnower = creature("Myr Winnower", me);
        final Card sire = creature("Myr Sire", me);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        game.getAction().checkStateEffects(true);
        final SpellAbility grow = choose();
        AssertJUnit.assertNotNull(grow);
        AssertJUnit.assertEquals(winnower, grow.getHostCard());
        ComputerUtil.handlePlayingSpellAbility(me, grow, null);
        resolve();
        AssertJUnit.assertTrue("the Sire was sacrificed", sire.isInZone(ZoneType.Graveyard)
                || me.getCardsIn(ZoneType.Graveyard).anyMatch(c -> "Myr Sire".equals(c.getName())));
        AssertJUnit.assertEquals(3, winnower.getNetPower());
    }

    @Test
    public void winnowerWaitsWithNothingFromTheList() {
        newGame();
        MyrPilotAi.forceMyrTribalDecklist(me, true);
        final Card winnower = creature("Myr Winnower", me);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        game.getAction().checkStateEffects(true);
        final SpellAbility sa = choose();
        AssertJUnit.assertFalse(sa != null && sa.getHostCard() == winnower);
    }

    /** A Dabblers ability that costs energy is not one it has to use before the untap. */
    @Test
    public void energyAbilitiesAreExemptFromTheUrtetRule() {
        newGame();
        enter("Urtet Remnant of Memnarch", me);
        final Card dabblers = creature("Myr Dabblers", me);
        me.setCounters(forge.game.card.CounterEnumType.ENERGY, 1, me, false);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_BEGIN);
        game.getTriggerHandler().runWaitingTriggers();
        game.getStack().addAllTriggeredAbilitiesToStack();
        final SpellAbility sa = choose();
        AssertJUnit.assertFalse(sa != null && sa.getHostCard() == dabblers
                && sa.getPayCosts().hasSpecificCostType(forge.game.cost.CostPayEnergy.class));
    }

    /** The sacrifice itself follows the list: the Food token goes before a Myr token. */
    @Test
    public void winnowerSacrificesTheFoodBeforeAMyrToken() {
        newGame();
        MyrPilotAi.forceMyrTribalDecklist(me, true);
        enter("Extravagant Patisserie", me);
        final Card sire = enter("Myr Sire", me);
        sire.setDamage(5);
        game.copyLastState();
        resolve();
        final Card winnower = creature("Myr Winnower", me);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertEquals("a Food and a Myr token to start", 2L,
                me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isToken).count());
        final SpellAbility grow = choose();
        AssertJUnit.assertEquals(winnower, grow.getHostCard());
        ComputerUtil.handlePlayingSpellAbility(me, grow, null);
        resolve();
        AssertJUnit.assertEquals("the Food went, the Myr token stayed", "[Myr Token]",
                me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isToken).map(c -> c.getName()).toList().toString());
    }
}
