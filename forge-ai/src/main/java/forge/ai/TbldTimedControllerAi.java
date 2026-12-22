package forge.ai;

import forge.LobbyPlayer;
import forge.game.Game;
import forge.game.player.Player;
import forge.game.tbld.TbldDecisionClock;

/**
 * The AI's controller with every call timed for {@link TbldDecisionClock}: a call is the AI deciding. Each method of
 * {@link PlayerControllerAi} is overridden the same way; TbldDecisionClockTest fails when one is missing.
 */
public class TbldTimedControllerAi extends PlayerControllerAi {
    /** Who decides: the player, or whoever controls them. */
    private final Player decider;

    public TbldTimedControllerAi(final Game game, final Player p, final LobbyPlayer lp, final Player decider) {
        super(game, p, lp);
        this.decider = decider;
    }

    private TbldDecisionClock clock() {
        return getGame().getTbldDecisionClock();
    }

    @Override
    public boolean acceptsDrawOffer() {
        clock().enter(decider);
        try {
            return super.acceptsDrawOffer();
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean addKeywordCost(final forge.game.spellability.SpellAbility a0, final forge.game.cost.Cost a1, final forge.game.keyword.KeywordInterface a2, final java.lang.String a3) {
        clock().enter(decider);
        try {
            return super.addKeywordCost(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.Integer announceRequirements(final forge.game.spellability.SpellAbility a0, final int a1, final int a2, final java.lang.String a3) {
        clock().enter(decider);
        try {
            return super.announceRequirements(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean applyManaToCost(final forge.game.mana.ManaCostBeingPaid a0, final forge.game.spellability.SpellAbility a1, final java.lang.String a2, final forge.game.mana.ManaConversionMatrix a3, final boolean a4) {
        clock().enter(decider);
        try {
            return super.applyManaToCost(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public org.apache.commons.lang3.tuple.ImmutablePair<forge.game.card.CardCollection, forge.game.card.CardCollection> arrangeForScry(final forge.game.card.CardCollection a0) {
        clock().enter(decider);
        try {
            return super.arrangeForScry(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public org.apache.commons.lang3.tuple.ImmutablePair<forge.game.card.CardCollection, forge.game.card.CardCollection> arrangeForSurveil(final forge.game.card.CardCollection a0) {
        clock().enter(decider);
        try {
            return super.arrangeForSurveil(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.Map<forge.game.card.Card, java.lang.Integer> assignCombatDamage(final forge.game.card.Card a0, final forge.game.card.CardCollectionView a1, final forge.game.card.CardCollectionView a2, final int a3, final forge.game.GameEntity a4, final boolean a5) {
        clock().enter(decider);
        try {
            return super.assignCombatDamage(a0, a1, a2, a3, a4, a5);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void autoPassCancel() {
        clock().enter(decider);
        try {
            super.autoPassCancel();
        } finally {
            clock().exit();
        }
    }

    @Override
    public void awaitNextInput() {
        clock().enter(decider);
        try {
            super.awaitNextInput();
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean canPlayUnlimitedLands() {
        clock().enter(decider);
        try {
            return super.canPlayUnlimitedLands();
        } finally {
            clock().exit();
        }
    }

    @Override
    public void cancelAwaitNextInput() {
        clock().enter(decider);
        try {
            super.cancelAwaitNextInput();
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView cheatShuffle(final forge.game.card.CardCollectionView a0) {
        clock().enter(decider);
        try {
            return super.cheatShuffle(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean chooseBinary(final forge.game.spellability.SpellAbility a0, final java.lang.String a1, final forge.game.player.PlayerController.BinaryChoiceType a2, final java.lang.Boolean a3) {
        clock().enter(decider);
        try {
            return super.chooseBinary(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean chooseBinary(final forge.game.spellability.SpellAbility a0, final java.lang.String a1, final forge.game.player.PlayerController.BinaryChoiceType a2, final java.util.Map<java.lang.String, java.lang.Object> a3) {
        clock().enter(decider);
        try {
            return super.chooseBinary(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.String chooseCardName(final forge.game.spellability.SpellAbility a0, final java.util.List<forge.card.ICardFace> a1, final java.lang.String a2) {
        clock().enter(decider);
        try {
            return super.chooseCardName(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.String chooseCardName(final forge.game.spellability.SpellAbility a0, final java.util.function.Predicate<forge.card.ICardFace> a1, final java.lang.String a2, final java.lang.String a3) {
        clock().enter(decider);
        try {
            return super.chooseCardName(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.Card chooseCardToKeepStickers(final forge.game.card.CardCollectionView a0) {
        clock().enter(decider);
        try {
            return super.chooseCardToKeepStickers(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.Map<forge.game.card.Card, forge.card.mana.ManaCostShard> chooseCardsForConvokeOrImprovise(final forge.game.spellability.SpellAbility a0, final forge.card.mana.ManaCost a1, final forge.game.card.CardCollectionView a2, final boolean a3, final boolean a4, final java.lang.Integer a5) {
        clock().enter(decider);
        try {
            return super.chooseCardsForConvokeOrImprovise(a0, a1, a2, a3, a4, a5);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView chooseCardsForCost(final forge.game.card.CardCollectionView a0, final forge.game.spellability.SpellAbility a1, final forge.game.cost.CostPartWithList a2, final int a3, final boolean a4, final java.lang.String a5) {
        clock().enter(decider);
        try {
            return super.chooseCardsForCost(a0, a1, a2, a3, a4, a5);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollection chooseCardsForEffectMultiple(final java.util.Map<java.lang.String, forge.game.card.CardCollection> a0, final forge.game.spellability.SpellAbility a1, final java.lang.String a2, final boolean a3) {
        clock().enter(decider);
        try {
            return super.chooseCardsForEffectMultiple(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView chooseCardsForEffect(final forge.game.card.CardCollectionView a0, final forge.game.spellability.SpellAbility a1, final java.lang.String a2, final int a3, final int a4, final boolean a5, final java.util.Map<java.lang.String, java.lang.Object> a6) {
        clock().enter(decider);
        try {
            return super.chooseCardsForEffect(a0, a1, a2, a3, a4, a5, a6);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.card.Card> chooseCardsForSplice(final forge.game.spellability.SpellAbility a0, final java.util.List<forge.game.card.Card> a1) {
        clock().enter(decider);
        try {
            return super.chooseCardsForSplice(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.card.Card> chooseCardsForZoneChange(final forge.game.zone.ZoneType a0, final java.util.List<forge.game.zone.ZoneType> a1, final forge.game.spellability.SpellAbility a2, final forge.game.card.CardCollection a3, final int a4, final int a5, final forge.game.player.DelayedReveal a6, final java.lang.String a7, final forge.game.player.Player a8) {
        clock().enter(decider);
        try {
            return super.chooseCardsForZoneChange(a0, a1, a2, a3, a4, a5, a6, a7, a8);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean chooseCardsPile(final forge.game.spellability.SpellAbility a0, final forge.game.card.CardCollectionView a1, final forge.game.card.CardCollectionView a2, final java.lang.String a3) {
        clock().enter(decider);
        try {
            return super.chooseCardsPile(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView chooseCardsToDelve(final int a0, final forge.game.card.CardCollection a1) {
        clock().enter(decider);
        try {
            return super.chooseCardsToDelve(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollection chooseCardsToDiscardFrom(final forge.game.player.Player a0, final forge.game.spellability.SpellAbility a1, final forge.game.card.CardCollection a2, final int a3, final int a4, final forge.game.player.DelayedReveal a5) {
        clock().enter(decider);
        try {
            return super.chooseCardsToDiscardFrom(a0, a1, a2, a3, a4, a5);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView chooseCardsToDiscardFrom(final forge.game.player.Player a0, final forge.game.spellability.SpellAbility a1, final forge.game.card.CardCollection a2, final int a3, final int a4) {
        clock().enter(decider);
        try {
            return super.chooseCardsToDiscardFrom(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView chooseCardsToDiscardToMaximumHandSize(final int a0) {
        clock().enter(decider);
        try {
            return super.chooseCardsToDiscardToMaximumHandSize(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView chooseCardsToDiscardUnlessType(final int a0, final forge.game.card.CardCollectionView a1, final java.lang.String[] a2, final forge.game.spellability.SpellAbility a3) {
        clock().enter(decider);
        try {
            return super.chooseCardsToDiscardUnlessType(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView chooseCardsToRevealFromHand(final int a0, final int a1, final forge.game.card.CardCollectionView a2) {
        clock().enter(decider);
        try {
            return super.chooseCardsToRevealFromHand(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.item.PaperCard> chooseCardsYouWonToAddToDeck(final java.util.List<forge.item.PaperCard> a0) {
        clock().enter(decider);
        try {
            return super.chooseCardsYouWonToAddToDeck(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public byte chooseColorAllowColorless(final java.lang.String a0, final forge.game.card.Card a1, final forge.card.ColorSet a2) {
        clock().enter(decider);
        try {
            return super.chooseColorAllowColorless(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public byte chooseColor(final java.lang.String a0, final forge.game.spellability.SpellAbility a1, final forge.card.ColorSet a2) {
        clock().enter(decider);
        try {
            return super.chooseColor(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.card.ColorSet chooseColors(final java.lang.String a0, final forge.game.spellability.SpellAbility a1, final int a2, final int a3, final forge.card.ColorSet a4) {
        clock().enter(decider);
        try {
            return super.chooseColors(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.card.Card> chooseContraptionsToCrank(final java.util.List<forge.game.card.Card> a0) {
        clock().enter(decider);
        try {
            return super.chooseContraptionsToCrank(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CounterType chooseCounterType(final java.util.List<forge.game.card.CounterType> a0, final forge.game.spellability.SpellAbility a1, final java.lang.String a2, final java.util.Map<java.lang.String, java.lang.Object> a3) {
        clock().enter(decider);
        try {
            return super.chooseCounterType(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<java.lang.Integer> chooseDiceToReroll(final java.util.List<java.lang.Integer> a0) {
        clock().enter(decider);
        try {
            return super.chooseDiceToReroll(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public <T extends forge.game.GameEntity> java.util.List<T> chooseEntitiesForEffect(final forge.util.collect.FCollectionView<T> a0, final int a1, final int a2, final forge.game.player.DelayedReveal a3, final forge.game.spellability.SpellAbility a4, final java.lang.String a5, final forge.game.player.Player a6, final java.util.Map<java.lang.String, java.lang.Object> a7) {
        clock().enter(decider);
        try {
            return super.chooseEntitiesForEffect(a0, a1, a2, a3, a4, a5, a6, a7);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean chooseFlipResult(final forge.game.spellability.SpellAbility a0, final forge.game.player.Player a1, final boolean a2) {
        clock().enter(decider);
        try {
            return super.chooseFlipResult(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.String chooseKeywordForPump(final java.util.List<java.lang.String> a0, final forge.game.spellability.SpellAbility a1, final java.lang.String a2, final forge.game.card.Card a3) {
        clock().enter(decider);
        try {
            return super.chooseKeywordForPump(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.Integer chooseLuckResult(final forge.game.spellability.SpellAbility a0, final int a1, final java.lang.String a2) {
        clock().enter(decider);
        try {
            return super.chooseLuckResult(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.mana.Mana chooseManaFromPool(final java.util.List<forge.game.mana.Mana> a0) {
        clock().enter(decider);
        try {
            return super.chooseManaFromPool(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.spellability.AbilitySub> chooseModeForAbility(final forge.game.spellability.SpellAbility a0, final java.util.List<forge.game.spellability.AbilitySub> a1, final int a2, final int a3, final boolean a4) {
        clock().enter(decider);
        try {
            return super.chooseModeForAbility(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.spellability.TargetChoices chooseNewTargetsFor(final forge.game.spellability.SpellAbility a0, final java.util.function.Predicate<forge.game.GameObject> a1, final boolean a2) {
        clock().enter(decider);
        try {
            return super.chooseNewTargetsFor(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public int chooseNumberForCostReduction(final forge.game.spellability.SpellAbility a0, final int a1, final int a2) {
        clock().enter(decider);
        try {
            return super.chooseNumberForCostReduction(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public int chooseNumberForKeywordCost(final forge.game.spellability.SpellAbility a0, final forge.game.cost.Cost a1, final forge.game.keyword.KeywordInterface a2, final java.lang.String a3, final int a4) {
        clock().enter(decider);
        try {
            return super.chooseNumberForKeywordCost(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public int chooseNumber(final forge.game.spellability.SpellAbility a0, final java.lang.String a1, final int a2, final int a3, final java.util.Map<java.lang.String, java.lang.Object> a4) {
        clock().enter(decider);
        try {
            return super.chooseNumber(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public int chooseNumber(final forge.game.spellability.SpellAbility a0, final java.lang.String a1, final int a2, final int a3) {
        clock().enter(decider);
        try {
            return super.chooseNumber(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public int chooseNumber(final forge.game.spellability.SpellAbility a0, final java.lang.String a1, final java.util.List<java.lang.Integer> a2, final forge.game.player.Player a3) {
        clock().enter(decider);
        try {
            return super.chooseNumber(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.spellability.OptionalCostValue> chooseOptionalCosts(final forge.game.spellability.SpellAbility a0, final java.util.List<forge.game.spellability.OptionalCostValue> a1) {
        clock().enter(decider);
        try {
            return super.chooseOptionalCosts(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.PlanarDice choosePDRollToIgnore(final java.util.List<forge.game.PlanarDice> a0) {
        clock().enter(decider);
        try {
            return super.choosePDRollToIgnore(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView choosePermanentsToDestroy(final forge.game.spellability.SpellAbility a0, final int a1, final int a2, final forge.game.card.CardCollectionView a3, final java.lang.String a4) {
        clock().enter(decider);
        try {
            return super.choosePermanentsToDestroy(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView choosePermanentsToSacrifice(final forge.game.spellability.SpellAbility a0, final int a1, final int a2, final forge.game.card.CardCollectionView a3, final java.lang.String a4) {
        clock().enter(decider);
        try {
            return super.choosePermanentsToSacrifice(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.player.Player choosePlayerToAssistPayment(final forge.util.collect.FCollectionView<forge.game.player.Player> a0, final forge.game.spellability.SpellAbility a1, final java.lang.String a2, final int a3) {
        clock().enter(decider);
        try {
            return super.choosePlayerToAssistPayment(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.String chooseProtectionType(final forge.game.spellability.SpellAbility a0, final java.util.List<java.lang.String> a1) {
        clock().enter(decider);
        try {
            return super.chooseProtectionType(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public int chooseResultForOther(final forge.game.spellability.SpellAbility a0, final forge.game.player.Player a1, final int a2, final java.lang.String a3) {
        clock().enter(decider);
        try {
            return super.chooseResultForOther(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.String chooseRollSwapValue(final java.util.List<java.lang.String> a0, final java.lang.Integer a1, final int a2, final int a3) {
        clock().enter(decider);
        try {
            return super.chooseRollSwapValue(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.Integer chooseRollToIgnore(final java.util.List<java.lang.Integer> a0) {
        clock().enter(decider);
        try {
            return super.chooseRollToIgnore(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.Integer chooseRollToModify(final java.util.List<java.lang.Integer> a0) {
        clock().enter(decider);
        try {
            return super.chooseRollToModify(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.ability.effects.RollDiceEffect.DieRollResult chooseRollToSwap(final java.util.List<forge.game.ability.effects.RollDiceEffect.DieRollResult> a0) {
        clock().enter(decider);
        try {
            return super.chooseRollToSwap(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.spellability.SpellAbility> chooseSaToActivateFromOpeningHand(final java.util.List<forge.game.spellability.SpellAbility> a0) {
        clock().enter(decider);
        try {
            return super.chooseSaToActivateFromOpeningHand(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.String chooseSector(final forge.game.card.Card a0, final java.lang.String a1, final java.util.List<java.lang.String> a2) {
        clock().enter(decider);
        try {
            return super.chooseSector(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.card.ICardFace chooseSingleCardFace(final forge.game.spellability.SpellAbility a0, final java.lang.String a1, final java.util.function.Predicate<forge.card.ICardFace> a2, final java.lang.String a3) {
        clock().enter(decider);
        try {
            return super.chooseSingleCardFace(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.card.ICardFace chooseSingleCardFace(final forge.game.spellability.SpellAbility a0, final java.util.List<forge.card.ICardFace> a1, final java.lang.String a2) {
        clock().enter(decider);
        try {
            return super.chooseSingleCardFace(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.Card chooseSingleCardForZoneChange(final forge.game.zone.ZoneType a0, final java.util.List<forge.game.zone.ZoneType> a1, final forge.game.spellability.SpellAbility a2, final forge.game.card.CardCollection a3, final forge.game.player.DelayedReveal a4, final java.lang.String a5, final boolean a6, final forge.game.player.Player a7) {
        clock().enter(decider);
        try {
            return super.chooseSingleCardForZoneChange(a0, a1, a2, a3, a4, a5, a6, a7);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardState chooseSingleCardState(final forge.game.spellability.SpellAbility a0, final java.util.List<forge.game.card.CardState> a1, final java.lang.String a2, final java.util.Map<java.lang.String, java.lang.Object> a3) {
        clock().enter(decider);
        try {
            return super.chooseSingleCardState(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public <T extends forge.game.GameEntity> T chooseSingleEntityForEffect(final forge.util.collect.FCollectionView<T> a0, final forge.game.player.DelayedReveal a1, final forge.game.spellability.SpellAbility a2, final java.lang.String a3, final boolean a4, final forge.game.player.Player a5, final java.util.Map<java.lang.String, java.lang.Object> a6) {
        clock().enter(decider);
        try {
            return super.chooseSingleEntityForEffect(a0, a1, a2, a3, a4, a5, a6);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.replacement.ReplacementEffect chooseSingleReplacementEffect(final java.util.List<forge.game.replacement.ReplacementEffect> a0) {
        clock().enter(decider);
        try {
            return super.chooseSingleReplacementEffect(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.spellability.SpellAbility chooseSingleSpellForEffect(final java.util.List<forge.game.spellability.SpellAbility> a0, final forge.game.spellability.SpellAbility a1, final java.lang.String a2, final java.util.Map<java.lang.String, java.lang.Object> a3) {
        clock().enter(decider);
        try {
            return super.chooseSingleSpellForEffect(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.staticability.StaticAbility chooseSingleStaticAbility(final java.util.List<forge.game.staticability.StaticAbility> a0) {
        clock().enter(decider);
        try {
            return super.chooseSingleStaticAbility(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.String chooseSomeType(final java.lang.String a0, final forge.game.spellability.SpellAbility a1, final java.util.Collection<java.lang.String> a2, final boolean a3) {
        clock().enter(decider);
        try {
            return super.chooseSomeType(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.spellability.SpellAbility> chooseSpellAbilitiesForEffect(final java.util.List<forge.game.spellability.SpellAbility> a0, final forge.game.spellability.SpellAbility a1, final java.lang.String a2, final int a3, final java.util.Map<java.lang.String, java.lang.Object> a4) {
        clock().enter(decider);
        try {
            return super.chooseSpellAbilitiesForEffect(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.spellability.SpellAbility> chooseSpellAbilityToPlay() {
        clock().enter(decider);
        try {
            return super.chooseSpellAbilityToPlay();
        } finally {
            clock().exit();
        }
    }

    @Override
    public int chooseSprocket(final forge.game.card.Card a0, final java.util.List<java.lang.Integer> a1) {
        clock().enter(decider);
        try {
            return super.chooseSprocket(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.zone.PlayerZone chooseStartingHand(final java.util.List<forge.game.zone.PlayerZone> a0) {
        clock().enter(decider);
        try {
            return super.chooseStartingHand(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.player.Player chooseStartingPlayer(final boolean a0) {
        clock().enter(decider);
        try {
            return super.chooseStartingPlayer(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public int chooseStickerNamePosition(final forge.game.card.sticker.Sticker a0, final forge.game.card.Card a1) {
        clock().enter(decider);
        try {
            return super.chooseStickerNamePosition(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.sticker.Sticker chooseSticker(final java.util.List<forge.game.card.sticker.Sticker> a0, final forge.game.card.Card a1, final forge.game.spellability.SpellAbility a2, final boolean a3) {
        clock().enter(decider);
        try {
            return super.chooseSticker(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public org.apache.commons.lang3.tuple.Pair<forge.game.spellability.SpellAbilityStackInstance, forge.game.GameObject> chooseTarget(final forge.game.spellability.SpellAbility a0, final java.util.List<org.apache.commons.lang3.tuple.Pair<forge.game.spellability.SpellAbilityStackInstance, forge.game.GameObject>> a1) {
        clock().enter(decider);
        try {
            return super.chooseTarget(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean chooseTargetsFor(final forge.game.spellability.SpellAbility a0) {
        clock().enter(decider);
        try {
            return super.chooseTargetsFor(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean choosingIncludesDeclining() {
        clock().enter(decider);
        try {
            return super.choosingIncludesDeclining();
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.Map<forge.deck.DeckSection, java.util.List<? extends forge.item.PaperCard>> complainCardsCantPlayWell(final forge.deck.Deck a0) {
        clock().enter(decider);
        try {
            return super.complainCardsCantPlayWell(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean confirmAction(final forge.game.spellability.SpellAbility a0, final forge.game.player.PlayerActionConfirmMode a1, final java.lang.String a2, final java.util.List<java.lang.String> a3, final forge.game.card.Card a4, final java.util.Map<java.lang.String, java.lang.Object> a5) {
        clock().enter(decider);
        try {
            return super.confirmAction(a0, a1, a2, a3, a4, a5);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean confirmBidAction(final forge.game.spellability.SpellAbility a0, final forge.game.player.PlayerActionConfirmMode a1, final java.lang.String a2, final int a3, final forge.game.player.Player a4) {
        clock().enter(decider);
        try {
            return super.confirmBidAction(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean confirmIgnoreResult(final forge.game.spellability.SpellAbility a0, final forge.game.card.Card a1, final int a2, final int a3) {
        clock().enter(decider);
        try {
            return super.confirmIgnoreResult(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean confirmPayment(final forge.game.cost.CostPart a0, final java.lang.String a1, final forge.game.spellability.SpellAbility a2) {
        clock().enter(decider);
        try {
            return super.confirmPayment(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean confirmReplacementEffect(final forge.game.replacement.ReplacementEffect a0, final forge.game.spellability.SpellAbility a1, final forge.game.GameEntity a2, final java.lang.String a3) {
        clock().enter(decider);
        try {
            return super.confirmReplacementEffect(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean confirmStaticApplication(final forge.game.card.Card a0, final forge.game.player.PlayerActionConfirmMode a1, final java.lang.String a2, final java.lang.String a3) {
        clock().enter(decider);
        try {
            return super.confirmStaticApplication(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean confirmTrigger(final forge.game.trigger.WrappedAbility a0) {
        clock().enter(decider);
        try {
            return super.confirmTrigger(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void declareAttackers(final forge.game.player.Player a0, final forge.game.combat.Combat a1) {
        clock().enter(decider);
        try {
            super.declareAttackers(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void declareBlockers(final forge.game.player.Player a0, final forge.game.combat.Combat a1) {
        clock().enter(decider);
        try {
            super.declareBlockers(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.Map<forge.game.GameEntity, java.lang.Integer> divideShield(final forge.game.card.Card a0, final java.util.Map<forge.game.GameEntity, java.lang.Integer> a1, final int a2) {
        clock().enter(decider);
        try {
            return super.divideShield(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void endTempShowCards() {
        clock().enter(decider);
        try {
            super.endTempShowCards();
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.card.Card> enlistAttackers(final java.util.List<forge.game.card.Card> a0) {
        clock().enter(decider);
        try {
            return super.enlistAttackers(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.card.Card> exertAttackers(final java.util.List<forge.game.card.Card> a0) {
        clock().enter(decider);
        try {
            return super.exertAttackers(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.spellability.SpellAbility getAbilityToPlay(final forge.game.card.Card a0, final java.util.List<forge.game.spellability.SpellAbility> a1, final forge.util.ITriggerEvent a2) {
        clock().enter(decider);
        try {
            return super.getAbilityToPlay(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.GameOutcome.AnteResult getAnteResult() {
        clock().enter(decider);
        try {
            return super.getAnteResult();
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.cost.CostDecisionMakerBase getCostDecisionMaker(final forge.game.player.Player a0, final forge.game.spellability.SpellAbility a1, final boolean a2, final java.lang.String a3) {
        clock().enter(decider);
        try {
            return super.getCostDecisionMaker(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.cost.CostDecisionMakerBase getCostDecisionMaker(final forge.game.player.Player a0, final forge.game.spellability.SpellAbility a1, final boolean a2) {
        clock().enter(decider);
        try {
            return super.getCostDecisionMaker(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.Set<forge.game.player.PlayerController.FullControlFlag> getFullControl() {
        clock().enter(decider);
        try {
            return super.getFullControl();
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.Match getMatch() {
        clock().enter(decider);
        try {
            return super.getMatch();
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<java.lang.String> getSideboardingReport() {
        clock().enter(decider);
        try {
            return super.getSideboardingReport();
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean helpPayForAssistSpell(final forge.game.mana.ManaCostBeingPaid a0, final forge.game.spellability.SpellAbility a1, final int a2, final int a3) {
        clock().enter(decider);
        try {
            return super.helpPayForAssistSpell(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean isFullControl(final forge.game.player.PlayerController.FullControlFlag a0) {
        clock().enter(decider);
        try {
            return super.isFullControl(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean isGuiPlayer() {
        clock().enter(decider);
        try {
            return super.isGuiPlayer();
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean isOrderedZone() {
        clock().enter(decider);
        try {
            return super.isOrderedZone();
        } finally {
            clock().exit();
        }
    }

    @Override
    public int maxXToPayFor(final forge.game.spellability.SpellAbility a0) {
        clock().enter(decider);
        try {
            return super.maxXToPayFor(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean mulliganKeepHand(final forge.game.player.Player a0, final int a1) {
        clock().enter(decider);
        try {
            return super.mulliganKeepHand(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void notifyOfValue(final forge.game.spellability.SpellAbility a0, final forge.game.GameObject a1, final java.lang.String a2) {
        clock().enter(decider);
        try {
            super.notifyOfValue(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void orderAndPlaySimultaneousSa(final java.util.List<forge.game.spellability.SpellAbility> a0) {
        clock().enter(decider);
        try {
            super.orderAndPlaySimultaneousSa(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollection orderAttackers(final forge.game.card.Card a0, final forge.game.card.CardCollection a1) {
        clock().enter(decider);
        try {
            return super.orderAttackers(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollection orderBlocker(final forge.game.card.Card a0, final forge.game.card.Card a1, final forge.game.card.CardCollection a2) {
        clock().enter(decider);
        try {
            return super.orderBlocker(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollection orderBlockers(final forge.game.card.Card a0, final forge.game.card.CardCollection a1) {
        clock().enter(decider);
        try {
            return super.orderBlockers(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.cost.CostPart> orderCosts(final java.util.List<forge.game.cost.CostPart> a0) {
        clock().enter(decider);
        try {
            return super.orderCosts(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView orderMoveToZoneList(final forge.game.card.CardCollectionView a0, final forge.game.zone.ZoneType a1, final forge.game.spellability.SpellAbility a2) {
        clock().enter(decider);
        try {
            return super.orderMoveToZoneList(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.game.spellability.SpellAbility> orderSimultaneousSa(final java.util.List<forge.game.spellability.SpellAbility> a0) {
        clock().enter(decider);
        try {
            return super.orderSimultaneousSa(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean payCombatCost(final forge.game.card.Card a0, final forge.game.cost.Cost a1, final forge.game.spellability.SpellAbility a2, final java.lang.String a3) {
        clock().enter(decider);
        try {
            return super.payCombatCost(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean payCostDuringRoll(final forge.game.cost.Cost a0, final forge.game.spellability.SpellAbility a1) {
        clock().enter(decider);
        try {
            return super.payCostDuringRoll(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean payCostToPreventEffect(final forge.game.cost.Cost a0, final forge.game.spellability.SpellAbility a1, final boolean a2, final forge.util.collect.FCollectionView<forge.game.player.Player> a3) {
        clock().enter(decider);
        try {
            return super.payCostToPreventEffect(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean payManaCost(final forge.card.mana.ManaCost a0, final forge.game.cost.CostPartMana a1, final forge.game.spellability.SpellAbility a2, final java.lang.String a3, final forge.game.mana.ManaConversionMatrix a4, final boolean a5) {
        clock().enter(decider);
        try {
            return super.payManaCost(a0, a1, a2, a3, a4, a5);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean paysForXAsTheyPay(final forge.game.spellability.SpellAbility a0) {
        clock().enter(decider);
        try {
            return super.paysForXAsTheyPay(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean pilotsNonAggroDeck() {
        clock().enter(decider);
        try {
            return super.pilotsNonAggroDeck();
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean playChosenSpellAbility(final forge.game.spellability.SpellAbility a0) {
        clock().enter(decider);
        try {
            return super.playChosenSpellAbility(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean playSaFromPlayEffect(final forge.game.spellability.SpellAbility a0) {
        clock().enter(decider);
        try {
            return super.playSaFromPlayEffect(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void playSpellAbilityNoStack(final forge.game.spellability.SpellAbility a0, final boolean a1) {
        clock().enter(decider);
        try {
            super.playSpellAbilityNoStack(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean playTrigger(final forge.game.card.Card a0, final forge.game.trigger.WrappedAbility a1, final boolean a2) {
        clock().enter(decider);
        try {
            return super.playTrigger(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean playWithRollback(final forge.game.spellability.SpellAbility a0, final java.util.function.Consumer<forge.game.spellability.SpellAbility> a1) {
        clock().enter(decider);
        try {
            return super.playWithRollback(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void resetAtEndOfTurn() {
        clock().enter(decider);
        try {
            super.resetAtEndOfTurn();
        } finally {
            clock().exit();
        }
    }

    @Override
    public void revealAISkipCards(final java.lang.String a0, final java.util.Map<forge.game.player.Player, java.util.Map<forge.deck.DeckSection, java.util.List<? extends forge.item.PaperCard>>> a1) {
        clock().enter(decider);
        try {
            super.revealAISkipCards(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void revealAnte(final java.lang.String a0, final com.google.common.collect.Multimap<forge.game.player.Player, forge.item.PaperCard> a1) {
        clock().enter(decider);
        try {
            super.revealAnte(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void revealUnsupported(final java.util.Map<forge.game.player.Player, java.util.List<forge.item.PaperCard>> a0) {
        clock().enter(decider);
        try {
            super.revealUnsupported(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void reveal(final forge.game.card.CardCollectionView a0, final forge.game.zone.ZoneType a1, final forge.game.player.Player a2, final java.lang.String a3, final boolean a4) {
        clock().enter(decider);
        try {
            super.reveal(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void reveal(final java.util.List<forge.game.card.CardView> a0, final forge.game.zone.ZoneType a1, final forge.game.player.PlayerView a2, final java.lang.String a3, final boolean a4) {
        clock().enter(decider);
        try {
            super.reveal(a0, a1, a2, a3, a4);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void runPayingShard(final forge.card.mana.ManaCostShard a0, final java.lang.Runnable a1) {
        clock().enter(decider);
        try {
            super.runPayingShard(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void setupAutoProfile(final forge.deck.Deck a0) {
        clock().enter(decider);
        try {
            super.setupAutoProfile(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.List<forge.item.PaperCard> sideboard(final forge.deck.Deck a0, final forge.game.GameType a1, final java.lang.String a2) {
        clock().enter(decider);
        try {
            return super.sideboard(a0, a1, a2);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean sideboardsByItself() {
        clock().enter(decider);
        try {
            return super.sideboardsByItself();
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.util.Map<java.lang.Byte, java.lang.Integer> specifyManaCombo(final forge.game.spellability.SpellAbility a0, final forge.card.ColorSet a1, final int a2, final boolean a3) {
        clock().enter(decider);
        try {
            return super.specifyManaCombo(a0, a1, a2, a3);
        } finally {
            clock().exit();
        }
    }

    @Override
    public void tempShowCards(final java.lang.Iterable<forge.game.card.Card> a0) {
        clock().enter(decider);
        try {
            super.tempShowCards(a0);
        } finally {
            clock().exit();
        }
    }

    @Override
    public forge.game.card.CardCollectionView tuckCardsViaMulligan(final forge.game.card.CardCollectionView a0, final int a1) {
        clock().enter(decider);
        try {
            return super.tuckCardsViaMulligan(a0, a1);
        } finally {
            clock().exit();
        }
    }

    @Override
    public java.lang.Object vote(final forge.game.spellability.SpellAbility a0, final java.lang.String a1, final java.util.List<java.lang.Object> a2, final com.google.common.collect.ListMultimap<java.lang.Object, forge.game.player.Player> a3, final forge.game.player.Player a4, final boolean a5) {
        clock().enter(decider);
        try {
            return super.vote(a0, a1, a2, a3, a4, a5);
        } finally {
            clock().exit();
        }
    }

    @Override
    public boolean willPutCardOnTop(final forge.game.card.Card a0) {
        clock().enter(decider);
        try {
            return super.willPutCardOnTop(a0);
        } finally {
            clock().exit();
        }
    }
}
