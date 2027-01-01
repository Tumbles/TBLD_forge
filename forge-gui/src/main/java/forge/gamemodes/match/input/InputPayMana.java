package forge.gamemodes.match.input;

import com.google.common.collect.Lists;
import forge.gamemodes.match.Selection;
import forge.ai.ComputerUtilMana;
import forge.ai.PlayerControllerAi;
import forge.card.ColorSet;
import forge.card.MagicColor;
import forge.card.mana.ManaAtom;
import forge.game.Game;
import forge.game.GameActionUtil;
import forge.game.card.Card;
import forge.game.card.CardView;
import forge.game.card.CardCollection;
import forge.game.card.CardPredicates;
import forge.card.mana.ManaCostShard;
import forge.game.ability.AbilityKey;
import forge.game.keyword.Keyword;
import forge.game.trigger.TriggerType;
import forge.game.zone.ZoneType;
import forge.game.mana.Mana;
import forge.game.mana.ManaCostBeingPaid;
import forge.game.mana.ManaPool;
import forge.game.player.PlaySpellAbility;
import forge.game.player.Player;
import forge.game.player.PlayerController.FullControlFlag;
import forge.game.player.PlayerView;
import forge.game.player.actions.PayManaFromPoolAction;
import forge.game.spellability.AbilityManaPart;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityView;
import forge.gui.FThreads;
import forge.player.PlayerControllerHuman;
import forge.util.Evaluator;
import forge.util.ITriggerEvent;
import forge.util.Localizer;
import forge.util.TextUtil;

import java.util.*;
import java.util.function.Predicate;

public abstract class InputPayMana extends InputSyncronizedBase {
    private static final long serialVersionUID = 718128600948280315L;

    protected int phyLifeToLose = 0;

    protected final Player player;
    protected final Game game;
    protected ManaCostBeingPaid manaCost;
    protected final SpellAbility saPaidFor;
    protected boolean effect;
    protected boolean mandatory = false;
    private final boolean wasFloatingMana;
    private final Queue<Card> delaySelectCards = new LinkedList<>();

    private boolean bPaid = false;
    /** null = not yet evaluated, or not payable; otherwise cards Auto would tap */
    private CardCollection autoPayManaSources = null;
    private boolean autoPayManaSourcesKnown = false;

    private boolean locked = false;

    /** TBLD: creatures (convoke) and artifacts (improvise) the player may tap in this prompt to pay part of the cost. */
    private final boolean tapCreatures;
    private final boolean tapArtifacts;
    /** TBLD: what this prompt tapped that way, untapped again if the payment is cancelled. */
    protected final CardCollection tappedToPay = new CardCollection();

    /** TBLD (Brett, 2026-12-30): whether each card clicked in the player's graveyard pays {1} here (delve). */
    private final boolean delves;
    /** TBLD: the graveyard cards clicked so far; they are exiled when the cost is paid. */
    protected final CardCollection delved = new CardCollection();

    protected InputPayMana(final PlayerControllerHuman controller, final SpellAbility saPaidFor0, final Player player0, final boolean effect) {
        super(controller);
        player = player0;
        game = player.getGame();
        saPaidFor = saPaidFor0;
        this.effect = effect;

        // TBLD: convoke and improvise are paid here, beside the lands (PlayerControllerHuman.tapsToPayWhilePaying)
        final boolean tapping = !effect && controller.tapsToPayWhilePaying() && saPaidFor0 != null && saPaidFor0.getHostCard() != null;
        final Card host = tapping ? saPaidFor0.getHostCard() : null;
        tapCreatures = tapping && ((saPaidFor0.isSpell() && host.hasKeyword(Keyword.CONVOKE)) || saPaidFor0.hasParam("TapCreaturesForMana"));
        tapArtifacts = tapping && saPaidFor0.isSpell() && host.hasKeyword(Keyword.IMPROVISE);

        delves = tapping && saPaidFor0.isSpell() && host.hasKeyword(Keyword.DELVE);

        //if player is floating mana, show mana pool to make it easier to use that mana
        wasFloatingMana = !player.getManaPool().isEmpty();
        if (wasFloatingMana) {
            getController().getGui().showManaPool(PlayerView.get(player));
        }
    }

    @Override
    protected Selection.Spotlight spotlight() {
        return Selection.Spotlight.MANA;
    }

    @Override
    protected void onStop() {
        if (!isFinished()) {
            // Clear current Mana cost being paid for SA
            saPaidFor.setManaCostBeingPaid(null);
            player.popPaidForSA();

            if (wasFloatingMana) { //hide mana pool if it was shown due to floating mana
                getController().getGui().hideManaPool(PlayerView.get(player));
            }
        }
    }

    @Override
    protected boolean onCardSelected(final Card card, final List<Card> otherCardsToSelect, final ITriggerEvent triggerEvent) {
        if (delved.contains(card) || canDelve(card)) {
            return delve(card);
        }
        if (getController().getGui().isLibgdxPort()) {
            // Mobile Forge allows to tap cards underneath the current card even if the current one is tapped
            if (otherCardsToSelect != null) {
                for (Card c : otherCardsToSelect) {
                    for (SpellAbility sa : getAllManaAbilities(c)) {
                        if (sa.canPlay()) {
                            delaySelectCards.add(c);
                            break;
                        }
                    }
                }
            }
            if (!getAllManaAbilities(card).isEmpty() && activateManaAbility(card)) {
                return true;
            }
            return activateDelayedCard();
        }

        List<SpellAbility> manaAbilities = getAllManaAbilities(card);
        if (canTapToPay(card)) {
            // TBLD: a creature (convoke) or artifact (improvise) pays part of the cost. Only when it could also tap for mana
            // is the player asked which they mean.
            if (manaAbilities.isEmpty()) {
                return tapToPay(card);
            }
            final String tapIt = tapToPayLabel();
            final String choice = getController().getGui().one(card.getName(), Lists.newArrayList(tapIt, "Tap for mana"));
            if (choice == null) {
                return false;
            }
            if (tapIt.equals(choice)) {
                return tapToPay(card);
            }
        }
        // Desktop Forge floating menu functionality
        if (manaAbilities.size() == 1) {
            return activateManaAbility(card, manaAbilities.get(0));
        }
        SpellAbility spellAbility = getController().getAbilityToPlay(card, manaAbilities, triggerEvent);
        if (spellAbility != null) {
            return activateManaAbility(card, spellAbility);
        }
        return true;
    }

    protected List<SpellAbility> getAllManaAbilities(Card card) {
        return getAllManaAbilities(card, player);
    }

    /** TBLD: whether this prompt pays part of its cost by tapping creatures or artifacts (convoke, improvise). */
    protected final boolean tapsToPay() {
        return tapCreatures || tapArtifacts;
    }

    private String tapToPayLabel() {
        return tapCreatures && saPaidFor.getHostCard().hasKeyword(Keyword.CONVOKE) ? "Convoke" : tapCreatures ? "Tap to pay" : "Improvise";
    }

    /** TBLD: whether clicking {@code card} now taps it to pay part of the cost. */
    protected boolean canTapToPay(final Card card) {
        if (!tapsToPay() || card == null || card.getController() != player || !card.isInPlay() || !CardPredicates.CAN_TAP.test(card)
                || tappedToPay.contains(card) || manaCost == null || manaCost.isPaid()) {
            return false;
        }
        if (!((tapCreatures && card.isCreature()) || (tapArtifacts && card.isArtifact()))) {
            return false;
        }
        final ManaCostBeingPaid test = new ManaCostBeingPaid(manaCost);
        return test.payManaViaConvoke(tapToPayColor(card, test, false)) != null;
    }

    /** TBLD: whether any creature or artifact could now be tapped to pay part of the cost. */
    protected final boolean mayTapToPay() {
        return tapsToPay() && player.getCardsIn(ZoneType.Battlefield).anyMatch(this::canTapToPay);
    }

    /** The mana a tapped card pays as: colorless for improvise, else its color (a choice among several only when {@code ask}). */
    private byte tapToPayColor(final Card card, final ManaCostBeingPaid cost, final boolean ask) {
        if (!(tapCreatures && card.isCreature())) {
            return ManaCostShard.COLORLESS.getColorMask();
        }
        ColorSet colors = card.getColor();
        if (colors.isMulticolor()) {
            final ColorSet useful = ColorSet.fromMask(colors.getColor() & cost.getUnpaidColors());
            colors = useful.isColorless() ? colors : useful;
        }
        if (colors.isMulticolor()) {
            if (ask) {
                return player.getController().chooseColorAllowColorless(tapToPayLabel() + " " + card.getName() + " for which color?", card, colors);
            }
            for (final byte c : ManaAtom.MANACOLORS) {
                if (colors.hasAnyColor(c)) {
                    return c;
                }
            }
        }
        return colors.getColor();
    }

    /** TBLD: whether clicking {@code card} now exiles it from the graveyard to pay {1}. */
    private boolean canDelve(final Card card) {
        return delves && card != null && manaCost != null && manaCost.getUnpaidShards(ManaCostShard.GENERIC) > 0
                && !delved.contains(card) && player.getZone(ZoneType.Graveyard).contains(card);
    }

    /** TBLD: whether a graveyard card can still pay part of the cost. */
    protected final boolean mayDelve() {
        return delves && player.getZone(ZoneType.Graveyard).getCards().anyMatch(this::canDelve);
    }

    /** TBLD: {@code card} pays {1}, or no longer does if it was clicked before. */
    private boolean delve(final Card card) {
        if (locked) {
            return false;
        }
        locked = true;
        game.getAction().invoke(() -> {
            try {
                if (delved.remove(card)) {
                    if (delvedForX.remove(card)) {
                        manaCost.addUnpaidXMana(1);
                    } else {
                        manaCost.increaseGenericMana(1);
                    }
                } else if (canDelve(card)) {
                    final int unpaidX = manaCost.getUnpaidXMana();
                    manaCost.decreaseGenericMana(1);
                    delved.add(card);
                    if (manaCost.getUnpaidXMana() < unpaidX) {
                        delvedForX.add(card);
                    }
                }
                invalidateAutoPayManaSources();
            } finally {
                showMessage();
            }
        });
        return true;
    }
    /** The cards of {@link #delved} that paid for X. */
    private final CardCollection delvedForX = new CardCollection();

    @Override
    protected Selection getSelection() {
        if (!mayDelve()) {
            return super.getSelection();
        }
        final List<CardView> cards = new ArrayList<>();
        for (final Card c : player.getCardsIn(ZoneType.Graveyard)) {
            cards.add(c.getView());
        }
        return new Selection(cards, 0, cards.size(), List.of(), new ArrayList<>(CardView.getCollection(delved)), List.of());
    }

    /** TBLD: taps {@code card} to pay one mana of the cost (convoke or improvise), on the game thread. */
    protected boolean tapToPay(final Card card) {
        if (locked) {
            return false;
        }
        locked = true;
        game.getAction().invoke(() -> {
            try {
                tapNowToPay(card, true);
                invalidateAutoPayManaSources();
            } finally {
                showMessage();
            }
        });
        return true;
    }

    private boolean tapNowToPay(final Card card, final boolean ask) {
        if (!canTapToPay(card)) {
            return false;
        }
        final ManaCostShard shard = manaCost.payManaViaConvoke(tapToPayColor(card, manaCost, ask));
        if (shard == null) {
            return false;
        }
        tappedToPay.add(card);
        if (tapCreatures && card.isCreature()) {
            saPaidFor.addTappedForConvoke(card); // untapped again if the spell is cancelled; "the creatures that convoked it"
        }
        if (card.tap(saPaidFor, player)) {
            final Map<AbilityKey, Object> runParams = AbilityKey.newMap();
            runParams.put(AbilityKey.Cards, new CardCollection(card));
            game.getTriggerHandler().runTrigger(TriggerType.TapAll, runParams, false);
        }
        return true;
    }

    /** TBLD: a payment that was cancelled untaps what this prompt tapped to pay. */
    protected void untapTappedToPay() {
        for (final Card c : tappedToPay) {
            c.setTapped(false);
        }
        tappedToPay.clear();
    }

    /**
     * TBLD: what Auto taps to pay with convoke or improvise: nothing when the mana sources pay it all, else the fewest creatures
     * (or artifacts) without mana abilities, weakest first, until the mana sources pay the rest; null when even that can't.
     * {@code cost} is changed to what is left.
     */
    private List<Card> planTapToPay(final ManaCostBeingPaid cost) {
        final List<Card> picked = new ArrayList<>();
        if (!tapsToPay() || sourcesFor(cost) != null) {
            return picked;
        }
        final List<Card> candidates = new ArrayList<>();
        for (final Card c : player.getCardsIn(ZoneType.Battlefield)) {
            if (canTapToPay(c) && c.getManaAbilities().isEmpty()) {
                candidates.add(c);
            }
        }
        candidates.sort(Comparator.comparingInt(Card::getNetPower).thenComparingInt(Card::getNetToughness));
        for (final Card c : candidates) {
            if (cost.payManaViaConvoke(tapToPayColor(c, cost, false)) != null) {
                picked.add(c);
                if (cost.isPaid() || sourcesFor(cost) != null) {
                    return picked;
                }
            }
        }
        return null;
    }

    private CardCollection sourcesFor(final ManaCostBeingPaid cost) {
        if (cost.isPaid()) {
            return new CardCollection();
        }
        final ManaCostBeingPaid copy = new ManaCostBeingPaid(cost);
        final Evaluator<CardCollection> proc = new Evaluator<>() {
            @Override
            public CardCollection evaluate() {
                return ComputerUtilMana.sparingPersonsEmblems(() -> ComputerUtilMana.getManaSourcesToPayCost(copy, saPaidFor, player, effect));
            }
        };
        runAsAi(proc);
        return proc.getResult();
    }

    /**
     * The playable mana abilities of {@code card} for {@code activator}. Only mana abilities (and
     * their alternative costs) are considered, never spells, so this does not reach the stack
     * look-ahead in {@link GameActionUtil#getAlternativeCosts} that rewrites layer state through
     * {@code checkStaticAbilities}. That makes it the right predicate for UI-thread callers
     * such as the payment highlights, which must not mutate the game while the game thread runs.
     */
    public static List<SpellAbility> getAllManaAbilities(Card card, Player activator) {
        List<SpellAbility> result = Lists.newArrayList();
        for (SpellAbility sa : card.getManaAbilities()) {
            result.add(sa);
            result.addAll(GameActionUtil.getAlternativeCosts(sa, activator, false));
        }
        final Collection<SpellAbility> toRemove = Lists.newArrayListWithCapacity(result.size());
        for (final SpellAbility sa : result) {
            sa.setActivatingPlayer(activator);
            if (sa.canPlay(true)) {
                continue;
            }
            toRemove.add(sa);
        }
        result.removeAll(toRemove);
        return result;
    }

    @Override
    public String getActivateAction(Card card) {
        if (canTapToPay(card)) {
            return tapToPayLabel();
        }
        for (SpellAbility sa : getAllManaAbilities(card)) {
            if (sa.canPlay()) {
                return Localizer.getInstance().getMessage("lblPayManaWithCard");
            }
        }
        return null;
    }

    private boolean activateDelayedCard() {
        if (delaySelectCards.isEmpty()) {
            return false;
        }
        if (manaCost.isPaid()) {
            delaySelectCards.clear(); //clear delayed cards if mana cost already paid
            return false;
        }
        if (activateManaAbility(delaySelectCards.poll())) {
            return true;
        }
        return activateDelayedCard();
    }

    @Override
    public boolean selectAbility(final SpellAbility ab) {
        if (ab != null && ab.isManaAbility()) {
            return activateManaAbility(ab.getHostCard(), ab);
        }
        return false;
    }

    @Deprecated
    public List<SpellAbility> getUsefulManaAbilities(Card card) {
        List<SpellAbility> abilities = new ArrayList<>();

        if (card.getController() != player) {
            return abilities;
        }

        byte colorCanUse = 0;
        for (final byte color : ManaAtom.MANATYPES) {
            if (manaCost.isAnyPartPayableWith(color, player.getManaPool())) {
                colorCanUse |= color;
            }
        }
        if (manaCost.isAnyPartPayableWith((byte) ManaAtom.GENERIC, player.getManaPool())) {
            colorCanUse |= ManaAtom.GENERIC;
        }
        if (colorCanUse == 0) { // no mana cost or something
            return abilities;
        }

        //        final String typeRes = manaCost.getSourceRestriction();
        //        if (StringUtils.isNotBlank(typeRes) && !card.getType().hasStringType(typeRes)) {
        //            return abilities;
        //        }

        for (SpellAbility ma : getAllManaAbilities(card)) {
            ma.setActivatingPlayer(player);
            if (ma.isManaAbilityFor(saPaidFor, colorCanUse))
                abilities.add(ma);
        }
        return abilities;
    }

    public void useManaFromPool(byte colorCode) {
        // find the matching mana in pool.
        if (player.getManaPool().tryPayCostWithColor(colorCode, saPaidFor, manaCost, saPaidFor.getPayingMana())) {
            // Record paying mana from pool here
            getController().macros().addRememberedAction(new PayManaFromPoolAction(colorCode));
            showMessage();
        }
    }

    protected boolean activateManaAbility(final Card card) {
        return activateManaAbility(card, null);
    }
    protected boolean activateManaAbility(final Card card, SpellAbility chosenAbility) {
        if (locked) {
            System.err.print("Should wait till previous call to playAbility finishes.");
            return false;
        }

        // make sure computer's lands aren't selected

        byte colorCanUse = 0;
        byte colorNeeded = 0;

        for (final byte color : ManaAtom.MANATYPES) {
            if (manaCost.isAnyPartPayableWith(color, player.getManaPool())) { colorCanUse |= color; }
            if (manaCost.needsColor(color, player.getManaPool()))           { colorNeeded |= color; }
        }
        if (manaCost.isAnyPartPayableWith((byte) ManaAtom.GENERIC, player.getManaPool())) {
            colorCanUse |= ManaAtom.GENERIC;
        }

        if (colorCanUse == 0) { // no mana cost or something
            return false;
        }

        final SpellAbility chosen;

        if (chosenAbility == null) {
            HashMap<SpellAbilityView, SpellAbility> abilitiesMap = new HashMap<>();
            // you can't remove unneeded abilities inside a for (am:abilities) loop :(

            boolean guessAbilityWithRequiredColors = true;
            int amountOfMana = -1;
            for (SpellAbility ma : getAllManaAbilities(card)) {
                ma.setActivatingPlayer(player);

                if (!ma.isManaAbilityFor(saPaidFor, colorCanUse)) { continue; }

                // If Mana Abilities produce differing amounts of mana, let the player choose
                int maAmount = ma.totalAmountOfManaGenerated(saPaidFor, true);
                if (amountOfMana == -1) {
                    amountOfMana = maAmount;
                } else if (amountOfMana != maAmount) {
                    guessAbilityWithRequiredColors = false;
                }

                abilitiesMap.put(ma.getView(), ma);

                // skip express mana if the ability is not undoable or reusable
                if (!ma.isUndoable() || !ma.getPayCosts().isRenewableResource() || ma.getSubAbility() != null
                        || ma.isManaCannotCounter(saPaidFor)) {
                    guessAbilityWithRequiredColors = false;
                }
            }

            if (abilitiesMap.isEmpty()) {
                return false;
            }

            // Store some information about color costs to help with any mana choices
            if (colorNeeded == 0) { // only colorless left
                if (saPaidFor.getHostCard() != null && saPaidFor.getHostCard().hasSVar("ManaNeededToAvoidNegativeEffect")) {
                    String[] negEffects = saPaidFor.getHostCard().getSVar("ManaNeededToAvoidNegativeEffect").split(",");
                    for (String negColor : negEffects) {
                        byte col = ManaAtom.fromName(negColor);
                        colorCanUse |= col;
                    }
                }
            }

            // If the card has any ability that tracks mana spent, skip express Mana choice
            if (saPaidFor.tracksManaSpent()) {
                colorCanUse = ColorSet.WUBRG.getColor();
                guessAbilityWithRequiredColors = false;
            }

            boolean choice = true;
            if (guessAbilityWithRequiredColors) {
                // express Mana Choice
                if (colorNeeded == 0) {
                    choice = false;
                    //avoid unnecessary prompt by pretending we need White
                    //for the sake of "Add one mana of any color" effects
                    colorNeeded = MagicColor.WHITE;
                } else {
                    final HashMap<SpellAbilityView, SpellAbility> colorMatches = new HashMap<>();
                    for (SpellAbility sa : abilitiesMap.values()) {
                        if (sa.isManaAbilityFor(saPaidFor, colorNeeded)) {
                            colorMatches.put(sa.getView(), sa);
                        }
                    }

                    if (colorMatches.isEmpty()) {
                        // can only match colorless just grab the first and move on.
                        // This is wrong. Sometimes all abilities aren't created equal
                        choice = false;
                    }
                    else if (colorMatches.size() < abilitiesMap.size()) {
                        // leave behind only color matches
                        abilitiesMap = colorMatches;
                    }
                }
            }

            ArrayList<SpellAbilityView> choices = new ArrayList<>(abilitiesMap.keySet());
            chosen = abilitiesMap.size() > 1 && choice ? abilitiesMap.get(getController().getGui().one(Localizer.getInstance().getMessage("lblChooseManaAbility"),  choices)) : abilitiesMap.get(choices.get(0));
        } else {
            chosen = chosenAbility;
        }

        ColorSet colors = ColorSet.fromMask(0 == colorNeeded ? colorCanUse : colorNeeded);

        // Filter the colors for the express choice so that only actually producible colors can be chosen
        int producedColorMask = 0;
        for (final byte color : ManaAtom.MANATYPES) {
            if (chosen.canProduce(MagicColor.toShortString(color)) && colors.hasAnyColor(color)) {
                producedColorMask |= color;
            }
        }

        // TBLD: a colour the player clicked on the permanent's symbol is the colour paid, not the cost's own first guess
        if (chosenAbility != null && player.getController() instanceof forge.player.PlayerControllerHuman human) {
            final byte picked = human.takePresetManaChoice(chosen.getHostCard().getId());
            if (picked != 0 && (producedColorMask & picked) != 0) {
                producedColorMask = picked;
            }
        }
        chosen.setManaExpressChoice(ColorSet.fromMask(producedColorMask));

        // System.out.println("Chosen sa=" + chosen + " of " + chosen.getHostCard() + " to pay mana");

        locked = true;
        game.getAction().invoke(() -> {
            try {
                if (PlaySpellAbility.playSpellAbility(getController(), chosen.getActivatingPlayer(), chosen)) {
                    final List<AbilityManaPart> manaAbilities = chosen.getAllManaParts();
                    boolean restrictionsMet = true;

                    for (AbilityManaPart sa : manaAbilities) {
                        if (!sa.meetsManaRestrictions(saPaidFor)) {
                            restrictionsMet = false;
                            break;
                        }
                    }

                    if (restrictionsMet && !player.getController().isFullControl(FullControlFlag.NoPaymentFromManaAbility)) {
                        player.getManaPool().payManaFromAbility(saPaidFor, manaCost, chosen);
                    }
                    if (!restrictionsMet || chosen.getPayCosts().hasManaCost()) {
                        // force refresh in case too much mana got spent
                        invalidateAutoPayManaSources();
                    } else if (autoPayManaSources == null || chosen.getHostCard().isEmblem()) {
                        // TBLD: Auto was not payable because it never spends a person's emblem. Once the
                        // person has used the emblem's mana, what is left may be payable, so check again.
                        invalidateAutoPayManaSources();
                    }
                }
            } finally {
                // Need to call this to unlock, and to set the buttons if a render was skipped while busy
                showMessage();
            }
        });

        return true;
    }

    @Override
    protected boolean isBusy() {
        return locked;
    }

    protected boolean isAlreadyPaid() {
        if (manaCost.isPaid()) {
            bPaid = true;
        }
        return bPaid;
    }

    protected boolean supportAutoPay() {
        return true;
    }

    protected void runAsAi(Runnable proc) {
        player.runWithController(proc, new PlayerControllerAi(game, player, player.getOriginalLobbyPlayer()));
    }

    @Override
    protected void onOk() {
        if (supportAutoPay() && !locked) { //prevent AI taking over from double-clicking Auto
            locked = true;
            //use AI utility to automatically pay mana cost if possible
            // a person's emblems are left for them to use (TBLD)
            final int held = holdBackFromAuto();
            //must run in game thread as certain payment actions can only be automated there
            game.getAction().invoke(() -> {
                payAsAuto();
                restoreAfterAuto(held);
                onStateChanged();
            });
        }
    }

    /**
     * Auto's payment, on the game thread: (TBLD) convoke or improvise for what the mana sources can't pay, then the AI pays
     * the rest, floating mana first. A person's emblems are left for them to use (TBLD).
     */
    private void payAsAuto() {
        final List<Card> toTap = planTapToPay(new ManaCostBeingPaid(manaCost));
        if (toTap != null) {
            for (final Card c : toTap) {
                tapNowToPay(c, false);
            }
        }
        runAsAi(() -> ComputerUtilMana.sparingPersonsEmblems(() -> ComputerUtilMana.payManaCost(manaCost, saPaidFor, player, effect)));
    }

    /** The mana types a part of a cost may need alone: {W} only takes white mana, and so on to {C}. */
    private static final ManaCostShard[] SINGLE_TYPE_SHARDS = { ManaCostShard.WHITE, ManaCostShard.BLUE, ManaCostShard.BLACK,
            ManaCostShard.RED, ManaCostShard.GREEN, ManaCostShard.COLORLESS };

    /**
     * TBLD (Brett, 2026-12-15): what is paid as the prompt opens, before any click, on the game thread. Not for a payment for an
     * effect ("unless you pay"), which is the player's to make or decline.
     * <ol>
     * <li>Floating mana pays every part of the cost only one type of mana can pay: {R} from floating red, {C} from floating
     * colorless. Hybrid parts are not such parts.</li>
     * <li>Floating colorless mana pays as much of the generic part as it can, when nothing else in the cost could take
     * colorless mana (Brett, 2026-12-16: also when it can't pay all of it).</li>
     * <li>With {@code autopay} (the Autopay switch) Auto pays the rest, tapping sources too.</li>
     * </ol>
     * A part that something besides mana could pay (Phyrexian mana, convoke, improvise) is always left for the player, and so
     * is the mana for X while X is paid as the mana goes in. The Auto button itself may still pay those parts.
     */
    protected final void payBeforeAnyClick(final boolean autopay) {
        if (effect || manaCost.isPaid() || (player.getManaPool().isEmpty() && !autopay)) {
            return;
        }
        final int heldX = holdBackFromAuto();
        final ManaCostBeingPaid leftToPlayer = manaCost.takeOut(payableOtherThanByMana());
        try {
            final ManaPool pool = player.getManaPool();
            final List<Mana> paying = saPaidFor.getPayingMana();
            for (final ManaCostShard shard : SINGLE_TYPE_SHARDS) {
                while (pool.tryPayShardWithColor((byte) shard.getShard(), shard, saPaidFor, manaCost, paying)) {
                    continue;
                }
            }
            if (colorlessOnlyFitsGeneric()) {
                while (pool.tryPayShardWithColor((byte) ManaAtom.COLORLESS, ManaCostShard.GENERIC, saPaidFor, manaCost, paying)) {
                    continue;
                }
            }
            if (autopay && supportAutoPay() && !manaCost.isPaid()) {
                invalidateAutoPayManaSources();
                ensureAutoPayManaSources();
                if (autoPayManaSources != null) {
                    payAsAuto();
                }
            }
        } finally {
            manaCost.putBack(leftToPlayer);
            restoreAfterAuto(heldX);
            invalidateAutoPayManaSources();
        }
    }

    /** Whether no part of the cost but the generic part could take colorless mana. */
    private boolean colorlessOnlyFitsGeneric() {
        for (final ManaCostShard shard : manaCost.getDistinctShards()) {
            if (shard != ManaCostShard.GENERIC && player.getManaPool().canPayForShardWithColor(shard, (byte) ManaAtom.COLORLESS)) {
                return false;
            }
        }
        return true;
    }

    /**
     * TBLD (Brett, 2026-12-15): the parts of the cost something besides mana could pay: life (Phyrexian mana, or black mana
     * for a player who may pay life for it), a creature or artifact this prompt could tap (convoke, improvise), or a card in the
     * graveyard (delve).
     */
    private Predicate<ManaCostShard> payableOtherThanByMana() {
        final boolean lifeForBlack = player.hasKeyword("PayLifeInsteadOf:B");
        final boolean tapping = mayTapToPay();
        final boolean delving = mayDelve();
        return shard -> shard.isPhyrexian() || (delving && shard == ManaCostShard.GENERIC) || (lifeForBlack && shard.isColor((byte) ManaAtom.BLACK))
                || (tapping && !shard.isSnow() && !shard.isColorless()
                    && (tapCreatures || shard.canBePaidWithManaOfColor((byte) ManaAtom.COLORLESS)));
    }

    /** TBLD: what Auto must leave unpaid (the mana for X while X is paid for as the mana goes in); it is restored afterwards. */
    protected int holdBackFromAuto() {
        return 0;
    }

    protected void restoreAfterAuto(final int held) {
    }

    /** TBLD: the label of the main button: Auto, or OK once the player may confirm what they have paid. */
    protected String mainButtonLabel() {
        return Localizer.getInstance().getMessage("lblAuto");
    }

    /** TBLD: whether the main button is enabled; {@code autoPayable} says Auto could pay what is left. */
    protected boolean mainButtonEnabled(final boolean autoPayable) {
        return autoPayable;
    }

    /** TBLD: the other button declines a payment for an effect ("unless you pay"), which is not cancelling anything. */
    protected String cancelButtonLabel() {
        return Localizer.getInstance().getMessage(effect && !mandatory ? "lblDecline" : "lblCancel");
    }

    protected void updateButtons() {
        if (supportAutoPay()) {
            getController().getGui().updateButtons(getOwner(), mainButtonLabel(), cancelButtonLabel(), mainButtonEnabled(false), !mandatory, false);
        } else {
            getController().getGui().updateButtons(getOwner(), "", cancelButtonLabel(), false, !mandatory, false);
        }
    }

    protected final void updateMessage() {
        locked = false;
        if (activateDelayedCard()) {
            return;
        }
        if (supportAutoPay()) {
            ensureAutoPayManaSources();
            final boolean enabled = mainButtonEnabled(autoPayManaSources != null);
            if (autoPayManaSources != null || enabled) { //enabled Auto button if mana cost can be paid
                getController().getGui().updateButtons(getOwner(), mainButtonLabel(), cancelButtonLabel(), enabled, !mandatory, true);
            }
        }
        // Just-tapped sources leave the highlights, and the AI's auto-tap plan is emphasized
        showSelection();
        showMessage(getMessage(), saPaidFor.getView().getHostCard(), aboutText(saPaidFor));
    }

    @Override
    public void showMessage() {
        if (isFinished()) { return; }
        updateButtons();
        onStateChanged();
    }

    protected void onStateChanged() {
        if (isAlreadyPaid()) {
            done();
            stop();
        } else {
            FThreads.invokeInEdtNowOrLater(this::updateMessage);
        }
    }

    protected abstract void done();
    protected abstract String getMessage();

    private void invalidateAutoPayManaSources() {
        autoPayManaSourcesKnown = false;
        autoPayManaSources = null;
    }

    private void ensureAutoPayManaSources() {
        if (autoPayManaSourcesKnown) {
            return;
        }
        final ManaCostBeingPaid costCopy = new ManaCostBeingPaid(manaCost);
        costCopy.removeUnpaidXMana(); // TBLD: Auto leaves the mana for X to the player
        Evaluator<CardCollection> proc = new Evaluator<>() {
            @Override
            public CardCollection evaluate() {
                return ComputerUtilMana.sparingPersonsEmblems(() -> ComputerUtilMana.getManaSourcesToPayCost(costCopy, saPaidFor, player, effect));
            }
        };
        runAsAi(proc);
        autoPayManaSources = proc.getResult();
        if (autoPayManaSources == null && tapsToPay()) {
            // TBLD: Auto convokes (or improvises) for what the mana sources can't pay
            final ManaCostBeingPaid rest = new ManaCostBeingPaid(costCopy);
            final List<Card> toTap = planTapToPay(rest);
            if (toTap != null) {
                final CardCollection sources = sourcesFor(rest);
                if (sources != null) {
                    sources.addAll(toTap);
                    autoPayManaSources = sources;
                }
            }
        }
        autoPayManaSourcesKnown = true;
    }

    @Override
    protected List<CardView> getActionable() {
        final List<CardView> actionable = new ArrayList<>(getController().getActionableCards(true, getAutoTapPreviewViews()));
        if (tapsToPay()) {
            for (final Card c : player.getCardsIn(ZoneType.Battlefield).threadSafeIterable()) {
                if (canTapToPay(c) && !actionable.contains(c.getView())) {
                    actionable.add(c.getView());
                }
            }
        }
        return actionable;
    }

    /** Cards the Auto button would tap, for emphasized highlighting; null when unavailable. */
    private Iterable<CardView> getAutoTapPreviewViews() {
        if (!supportAutoPay() || manaCost == null || manaCost.isPaid()
                || !autoPayManaSourcesKnown || autoPayManaSources == null) {
            return null;
        }
        final Set<CardView> views = new HashSet<>();
        for (Card c : autoPayManaSources) {
            views.add(c.getView());
        }
        return views;
    }

    @Override
    public String toString() {
        return TextUtil.concatNoSpace("PayManaBase ", manaCost.toString(), " left");
    }

    public boolean isPaid() { return bPaid; }

    public boolean isActivatingManaAbility() { return locked; }

    protected String messagePrefix;
    public void setMessagePrefix(String prompt) {
        // TODO Auto-generated method stub
        messagePrefix = prompt;
    }
}
