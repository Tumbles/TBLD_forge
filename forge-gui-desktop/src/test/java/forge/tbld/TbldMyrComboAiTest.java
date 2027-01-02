package forge.tbld;

import java.util.List;

import forge.ai.ComputerUtil;
import forge.ai.MyrComboAi;
import forge.ai.MyrPilotAi;
import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * TumbleBot's Myr combo rules (Brett, 2026-12-16): the card choices, and the Myr Galvanizer loop played by the AI's
 * own main-phase choice until the opponent's life plus their creatures plus seven Myr are in play, thirty mana floats and the Myr are untapped again.
 */
public class TbldMyrComboAiTest extends TbldCardTest {

    @Test
    public void tumbleBotPilotsTheMyrCombo() {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        // no mana Myr: one to the hand, but not over a mana value 5+ card onto the battlefield
        final Card silver = addCardToZone("Silver Myr", me, ZoneType.Library);
        final Card emrakul = addCardToZone("Emrakul Unfathomable Will", me, ZoneType.Library);
        final Card galvanizer = addCardToZone("Myr Galvanizer", me, ZoneType.Library);
        AssertJUnit.assertEquals(silver, MyrComboAi.pick(me, List.of(silver, emrakul, galvanizer), ZoneType.Hand));
        AssertJUnit.assertEquals(emrakul, MyrComboAi.pick(me, List.of(silver, emrakul, galvanizer), ZoneType.Battlefield)); // Emrakul, to play only, comes first
        // with a mana Myr in hand and no Galvanizer: a Galvanizer
        final Card inHand = hand("Palladium Myr", me);
        AssertJUnit.assertEquals(galvanizer, MyrComboAi.pick(me, List.of(silver, emrakul, galvanizer), ZoneType.Hand));
        me.getZone(ZoneType.Hand).remove(inHand);

        // the loop: two Galvanizers, Palladium Myr, Silver Myr and a Propagator, no lands
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        creature("Palladium Myr", me);
        creature("Silver Myr", me);
        creature("Myr Propagator", me);
        AssertJUnit.assertTrue(MyrComboAi.galvanizerPairReady(me));
        for (int i = 0; i < 3000; i++) {
            final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
            if (chosen == null || chosen.isEmpty()) {
                break;
            }
            for (final SpellAbility sa : chosen) {
                ComputerUtil.handlePlayingSpellAbility(me, sa, null);
            }
            resolve();
        }
        int myr = 0;
        for (final Card c : me.getCardsIn(ZoneType.Battlefield)) {
            if (MyrComboAi.isMyr(c)) {
                myr++;
                if (!MyrComboAi.GALVANIZER.equals(c.getName())) {
                    AssertJUnit.assertFalse("a Myr was left tapped: " + c, c.isTapped());
                }
            }
        }
        // the opponent's 20 life, no creatures, plus seven
        AssertJUnit.assertEquals("Myr in play", opp.getLife() + opp.getCreaturesInPlay().size() + 7, myr);
        AssertJUnit.assertTrue("mana floating: " + me.getManaPool().totalMana(), me.getManaPool().totalMana() >= 30);
        // Brett, 2026-12-21: with a Silver Myr in play the loop makes mana until 6 blue floats, whatever the cutoff
        AssertJUnit.assertTrue("blue floating", me.getManaPool().getAmountOfColor(forge.card.MagicColor.BLUE) >= 6);

        // the second list of rules: Myr Sire is sacrificed before the Propagator's tokens and the mana Myr; outside the
        // loop, the Propagator copies itself only in the opponent's end step; Cryptic Lich waits for its moment
        final Card sire = creature("Myr Sire", me);
        AssertJUnit.assertEquals(sire, MyrPilotAi.orderSacrifices(me, me.getCreaturesInPlay(), 1, null).getFirst());
        SpellAbility copy = null;
        for (final Card c : me.getCardsIn(ZoneType.Battlefield)) {
            for (final SpellAbility sa : c.getSpellAbilities()) {
                if (MyrComboAi.isPropagatorCopy(sa)) {
                    copy = sa;
                }
            }
        }
        AssertJUnit.assertTrue(MyrPilotAi.forbids(me, copy));
        // a Galvanizer's untap is left to the loop while another Myr is untapped
        SpellAbility untapAb = null;
        for (final Card c : me.getCardsIn(ZoneType.Battlefield)) {
            if (MyrComboAi.GALVANIZER.equals(c.getName())) {
                for (final SpellAbility sa : c.getSpellAbilities()) {
                    if (sa.isActivatedAbility() && sa.getApi() == forge.game.ability.ApiType.UntapAll) {
                        untapAb = sa;
                    }
                }
            }
        }
        AssertJUnit.assertTrue(MyrPilotAi.forbids(me, untapAb));
        final Card lich = hand("Cryptic Lich", me);
        AssertJUnit.assertTrue(MyrPilotAi.forbids(me, lich.getFirstSpellAbility()));
    }

    /** Brett, 2026-12-22: the bans on tapping a Galvanizer for mana cover only the first two, so three Galvanizers and a Copper Myr go off. */
    @Test
    public void threeGalvanizersAndACopperMyrGoOff() {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        final Card third = creature("Myr Galvanizer", me);
        creature("Copper Myr", me);
        AssertJUnit.assertTrue(MyrComboAi.galvanizerPairReady(me));
        AssertJUnit.assertFalse(MyrComboAi.galvanizerKeepsUntapped(me, third));
        for (int i = 0; i < 3000; i++) {
            final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
            if (chosen == null || chosen.isEmpty()) {
                break;
            }
            for (final SpellAbility sa : chosen) {
                ComputerUtil.handlePlayingSpellAbility(me, sa, null);
            }
            resolve();
        }
        AssertJUnit.assertTrue("green floating: " + me.getManaPool().totalMana(),
                me.getManaPool().getAmountOfColor(forge.card.MagicColor.GREEN) >= 6);
    }

    /** Brett, 2026-12-30: Copper Myr gives its mana ability only while tapped; tapping it first lets another Myr add the second mana. */
    @Test
    public void aCopperMyrAndAnotherMyrQualifyForTheLoop() {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        creature("Myr Propagator", me);
        creature("Copper Myr", me);
        AssertJUnit.assertTrue(MyrComboAi.galvanizerPairReady(me));
    }

    /** Brett, 2026-12-30: with a Dabblers ability on the stack, no Dabblers taps the summoning sick Copper Myr again. */
    @Test
    public void oneDabblersTapAtATime() {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        creature("Palladium Myr", me);
        creature("Myr Dabblers", me);
        creature("Myr Dabblers", me);
        final Card copper = enter("Copper Myr", me);
        copper.setSickness(true);
        me.setCounters(forge.game.card.CounterEnumType.ENERGY, 3);
        for (int i = 0; i < 12; i++) {
            me.getManaPool().addMana(new forge.game.mana.Mana((byte) forge.card.mana.ManaAtom.WHITE, copper, null, me));
        }
        final List<SpellAbility> first = me.getController().chooseSpellAbilityToPlay();
        AssertJUnit.assertTrue("a Dabblers taps the Copper Myr first: " + first,
                first != null && first.size() == 1 && "Myr Dabblers".equals(first.get(0).getHostCard().getName()));
        ComputerUtil.handlePlayingSpellAbility(me, first.get(0), null);
        AssertJUnit.assertTrue(MyrComboAi.dabblerAbilityOnStack(me));
        // (Brett, 2026-12-30) and no mana loop while it waits
        AssertJUnit.assertNull(MyrComboAi.galvanizerPairNextStep(me, x -> true));
        final List<SpellAbility> next = me.getController().chooseSpellAbilityToPlay();
        AssertJUnit.assertFalse("a second Dabblers tap while the first is on the stack: " + next, next != null && !next.isEmpty()
                && "Myr Dabblers".equals(next.get(0).getHostCard().getName()));
    }

    /** Brett, 2026-12-30: abilities that can't be activated (Magus of Silent Stone) count like summoning sickness. */
    @Test
    public void magusOfSilentStoneStopsTheLoop() {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        final Card galvanizer = creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        creature("Palladium Myr", me);
        AssertJUnit.assertTrue(MyrComboAi.galvanizerPairReady(me));
        creature("Magus of Silent Stone", opp);
        AssertJUnit.assertTrue(MyrComboAi.cantAct(galvanizer));
        AssertJUnit.assertFalse(MyrComboAi.galvanizerPairReady(me));
    }

    /** Brett, 2026-12-31: after a Galvanizer's last untap before combat the loop can go on; only that untap isn't done again. */
    @Test
    public void aGalvanizerIsNotLockedAfterItsLastUntap() {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        final Card copper = creature("Copper Myr", me);
        creature("Silver Myr", me);
        for (int i = 0; i < 25; i++) {
            me.getManaPool().addMana(new forge.game.mana.Mana((byte) forge.card.mana.ManaAtom.GREEN, copper, null, me));
        }
        final SpellAbility last = MyrComboAi.galvanizerLastUntapBeforeCombat(me, x -> true);
        AssertJUnit.assertNotNull(last);
        AssertJUnit.assertNotNull("the loop stopped after the last untap", MyrComboAi.galvanizerPairNextStep(me, x -> true));
    }

    /** Brett, 2026-12-30: with no energy for the tap, the Dabblers that would tap the Copper Myr gets an energy instead. */
    @Test
    public void aDabblersWithoutEnergyGetsOneFirst() {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        creature("Palladium Myr", me);
        creature("Myr Dabblers", me);
        final Card copper = enter("Copper Myr", me);
        copper.setSickness(true);
        me.setCounters(forge.game.card.CounterEnumType.ENERGY, 0);
        for (int i = 0; i < 12; i++) {
            me.getManaPool().addMana(new forge.game.mana.Mana((byte) forge.card.mana.ManaAtom.WHITE, copper, null, me));
        }
        final SpellAbility step = MyrComboAi.galvanizerPairNextStep(me, x -> true);
        AssertJUnit.assertTrue("the Dabblers gets an energy: " + step, step != null && "Myr Dabblers".equals(step.getHostCard().getName())
                && step.getApi() == forge.game.ability.ApiType.PutCounter);
    }

    /** Brett, 2026-12-30: TumbleBot switched on forgets an Action Round it was in the middle of, so a Mana Round starts. */
    @Test
    public void switchedOnTumbleBotStartsAfresh() throws Exception {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        creature("Palladium Myr", me);
        creature("Silver Myr", me);
        final Card copper = enter("Copper Myr", me);
        copper.setSickness(true);
        copper.tap(true, null, null);
        for (int i = 0; i < 4; i++) {
            me.getManaPool().addMana(new forge.game.mana.Mana((byte) forge.card.mana.ManaAtom.GREEN, copper, null, me));
        }
        final java.lang.reflect.Field f = MyrComboAi.class.getDeclaredField("GALVANIZER_ACTION_ROUND");
        f.setAccessible(true);
        final Object keyed = f.get(null);
        final java.lang.reflect.Method put = keyed.getClass().getDeclaredMethod("put", forge.game.player.Player.class, Object.class);
        put.setAccessible(true);
        put.invoke(keyed, me, new int[] {game.getPhaseHandler().getTurn(), 4, 0, 0});
        MyrComboAi.startFresh(me);
        final SpellAbility step = MyrComboAi.galvanizerPairNextStep(me, x -> true);
        AssertJUnit.assertTrue("a Myr taps for mana first: " + step, step != null && step.isManaAbility());
    }

    /** Brett, 2026-12-30: a Galvanizer Combo decklist plays its first main phase as the second, so Back to Roots gets Overclock back before combat. */
    @Test
    public void myrTribalDecklistCastsBackToRootsInTheFirstMainPhase() {
        newGame();
        MyrPilotAi.forceMyrTribalDecklist(me, true);
        for (int i = 0; i < 4; i++) {
            creature("Forest", me);
        }
        creature("Copper Myr", me);
        final Card overclock = grave("Overclock", me);
        hand("Back to Roots", me);
        hand("Woolly Thoctar", me);
        AssertJUnit.assertTrue(MyrComboAi.spendsBeforeCombat(me));
        for (int i = 0; i < 5 && !me.getCardsIn(ZoneType.Hand).contains(overclock); i++) {
            final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
            if (chosen == null || chosen.isEmpty()) {
                break;
            }
            for (final SpellAbility sa : chosen) {
                ComputerUtil.handlePlayingSpellAbility(me, sa, null);
            }
            resolve();
        }
        AssertJUnit.assertTrue("Overclock came back", me.getCardsIn(ZoneType.Hand).anyMatch(c -> "Overclock".equals(c.getName())));
    }

    /** Brett, 2027-01-02: the Action Round starts by tapping each Myr Winnower under the opponent's life plus 4. */
    @Test
    public void theActionRoundGrowsMyrWinnower() {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        creature("Silver Myr", me);
        final Card winnower = creature("Myr Winnower", me);
        final Card forest = lands("Forest", 1, me).get(0);
        forest.setTapped(true);
        for (int i = 0; i < 30; i++) {
            me.getManaPool().addMana(new forge.game.mana.Mana(forge.card.MagicColor.BLUE, forest, null, me));
            me.getManaPool().addMana(new forge.game.mana.Mana(forge.card.MagicColor.GREEN, forest, null, me));
        }
        for (int i = 0; i < 3000 && winnower.getNetPower() < 3; i++) {
            final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
            if (chosen == null || chosen.isEmpty()) {
                break;
            }
            for (final SpellAbility sa : chosen) {
                ComputerUtil.handlePlayingSpellAbility(me, sa, null);
            }
            resolve();
        }
        AssertJUnit.assertTrue("the Winnower grew: " + winnower.getNetPower(), winnower.getNetPower() >= 3);
    }

    /** Brett, 2026-12-22: in the Action Round, with an untapped Dabblers, a non-Myr artifact taps for a colour short of 6 floating. */
    @Test
    public void anArtifactTapsForAColourShortOfSix() {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        creature("Silver Myr", me);
        creature("Myr Dabblers", me);
        final Card diamond = creature("Charcoal Diamond", me);
        diamond.setTapped(false);
        int tapsOfTheDiamond = 0;
        for (int i = 0; i < 3000; i++) {
            final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
            if (chosen == null || chosen.isEmpty()) {
                break;
            }
            for (final SpellAbility sa : chosen) {
                if (sa.getHostCard() == diamond && sa.isManaAbility()) {
                    tapsOfTheDiamond++;
                }
                ComputerUtil.handlePlayingSpellAbility(me, sa, null);
            }
            resolve();
        }
        AssertJUnit.assertTrue("the Diamond was tapped for black", tapsOfTheDiamond > 0);
    }
}
