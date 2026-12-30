package forge.player;

import com.google.common.collect.*;
import forge.LobbyPlayer;
import forge.StaticData;
import forge.ai.AIOption;
import forge.ai.AvailableActions;
import forge.ai.ComputerUtilMana;
import forge.game.GameState;
import forge.ai.PlayerControllerAi;
import forge.game.undo.UndoManager;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.card.*;
import forge.card.mana.ManaCost;
import forge.card.mana.ManaCostShard;
import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.game.*;
import forge.game.ability.AbilityKey;
import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.ability.effects.RollDiceEffect;
import forge.game.card.*;
import forge.game.card.sticker.Sticker;
import forge.game.card.CardView.CardStateView;
import forge.game.card.token.TokenInfo;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.cost.*;
import forge.game.event.GameEventAddLog;
import forge.game.event.GameEventPlayerStatsChanged;
import forge.game.keyword.Keyword;
import forge.game.keyword.KeywordInterface;
import forge.game.mana.Mana;
import forge.game.mana.ManaConversionMatrix;
import forge.game.mana.ManaCostBeingPaid;
import forge.game.phase.PhaseType;
import forge.game.player.*;
import forge.game.player.actions.ActivateAbilityAction;
import forge.game.player.actions.ColorChoiceAction;
import forge.game.player.actions.ConfirmAction;
import forge.game.player.actions.ManaComboAction;
import forge.game.player.actions.ModeChoiceAction;
import forge.game.player.actions.PassPriorityAction;
import forge.game.player.actions.PayCostAction;
import forge.game.player.actions.SelectCardAction;
import forge.game.player.actions.SelectPlayerAction;
import forge.game.player.actions.ScryAction;
import forge.game.player.actions.StackOrderAction;
import forge.game.replacement.ReplacementEffect;
import forge.game.replacement.ReplacementEffectView;
import forge.game.replacement.ReplacementLayer;
import forge.game.spellability.*;
import forge.game.tbld.TbldAsk;
import forge.game.staticability.StaticAbility;
import forge.game.staticability.StaticAbilityMode;
import forge.game.staticability.StaticAbilityView;
import forge.game.trigger.Trigger;
import forge.game.trigger.TriggerType;
import forge.game.trigger.WrappedAbility;
import forge.game.zone.MagicStack;
import forge.game.zone.PlayerZone;
import forge.game.zone.Zone;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.DeclineScope;
import forge.gamemodes.match.DrawOfferCoordinator;
import forge.gamemodes.match.DrawOfferMessage;
import forge.gamemodes.match.NextGameDecision;
import forge.gamemodes.match.Selection;
import forge.gamemodes.match.YieldController;
import forge.gamemodes.match.YieldUpdate;
import forge.gamemodes.match.input.*;
import forge.util.IHasForgeLog;
import forge.gui.FThreads;
import forge.gui.GuiBase;
import forge.gui.control.FControlGamePlayback;
import forge.gui.events.UiEventNextGameDecision;
import forge.gui.interfaces.IGuiGame;
import forge.gui.util.SOptionPane;
import forge.interfaces.IDevModeCheats;
import forge.interfaces.IGameController;
import forge.interfaces.IMacroSystem;
import forge.item.IPaperCard;
import forge.item.PaperCard;
import forge.item.PaperToken;
import forge.token.TokenDb;
import forge.localinstance.achievements.AchievementCollection;
import forge.localinstance.properties.ForgeConstants;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.model.FModel;
import forge.trackable.TrackableCollection;
import forge.util.*;
import forge.util.collect.FCollection;
import forge.trackable.TrackableObject;
import forge.util.collect.FCollectionView;

import io.sentry.Sentry;
import org.apache.commons.lang3.Range;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.apache.commons.lang3.tuple.Pair;

import java.io.*;
import java.util.*;
import java.util.Map.Entry;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * A prototype for player controller class
 * <p>
 * Handles phase skips for now.
 */
public class PlayerControllerHuman extends PlayerController implements IGameController, IHasForgeLog {

    /**
     * Cards this player may look at right now, for example when searching a
     * library.
     */
    private boolean mayLookAtAllCards = false;

    private IGuiGame gui;
    // the hidden GUI recording a replay of this player's game, which keeps their reveals as their own GUI does
    private IGuiGame replayGui;

    private final YieldController yieldController = new YieldController(this);

    protected final InputQueue inputQueue;
    protected final InputProxy inputProxy;

    private final Localizer localizer = Localizer.getInstance();

    protected Map<SpellAbilityView, SpellAbility> spellViewCache = null;

    public PlayerControllerHuman(final Game game0, final Player p, final LobbyPlayer lp) {
        super(game0, p, lp);
        inputProxy = new InputProxy(this);
        inputQueue = new InputQueue(game0.getView(), inputProxy);
    }

    public PlayerControllerHuman(final Player p, final LobbyPlayer lp, final PlayerControllerHuman owner) {
        super(owner.getGame(), p, lp);
        gui = owner.gui;
        replayGui = owner.replayGui;
        inputProxy = owner.inputProxy;
        inputQueue = owner.getInputQueue();
    }

    public final IGuiGame getGui() {
        return gui;
    }
    public final void setGui(final IGuiGame gui) {
        this.gui = gui;
    }
    public final void setReplayGui(final IGuiGame replayGui) {
        this.replayGui = replayGui;
    }

    public YieldController getYieldController() {
        return yieldController;
    }

    public final InputQueue getInputQueue() {
        return inputQueue;
    }

    public InputProxy getInputProxy() {
        return inputProxy;
    }

    public PlayerView getLocalPlayerView() {
        return player == null ? null : player.getView();
    }

    @Override
    public boolean mayLookAtAllCards() {
        return mayLookAtAllCards;
    }

    private final ArrayList<Card> tempShownCards = new ArrayList<>();

    public <T> void tempShow(final Iterable<T> objects) {
        for (final T t : objects) {
            // assume you may see any card passed through here
            if (t instanceof Card c) {
                tempShowCard(c);
            } else if (t instanceof CardView c) {
                tempShowCard(getCard(c));
            }
        }
    }

    /** TBLD: the cards outside a library this player was shown while they couldn't otherwise see them (another player's hand,
     *  a face-down card). A card that changes zones is a new object, so it is new information again. */
    private final Set<Card> seenWhileHidden = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * TBLD (Brett, 2026-12-16): undo is lost whenever the player sees a card they couldn't see before: searching or looking at
     * a library (a library card always counts, its place being new too), scan, looking at another player's hand unless every
     * card shown was shown to them before, and so on. Called for every card shown to the player, before it is shown.
     */
    private void noteSeeing(final Card c) {
        if (c == null || c.getView().canBeShownTo(player.getView())) {
            return;
        }
        if (seenWhileHidden.add(c) || c.isInZone(ZoneType.Library)) {
            getGame().getUndoManager().barrier("Information revealed");
        }
    }

    private void tempShowCard(final Card c) {
        if (c == null) {
            return;
        }
        noteSeeing(c);
        tempShownCards.add(c);
        c.addMayLookTemp(player);
    }

    @Override
    public void tempShowCards(final Iterable<Card> cards) {
        for (final Card c : cards) {
            tempShowCard(c);
        }
    }

    @Override
    public void endTempShowCards() {
        if (tempShownCards.isEmpty()) {
            return;
        }

        for (final Card c : tempShownCards) {
            c.removeMayLookTemp(player);
        }
        tempShownCards.clear();
    }

    /**
     * Uses GUI to learn which spell the player (human in our case) would like
     * to play
     */
    @Override
    public SpellAbility getAbilityToPlay(final Card hostCard, List<SpellAbility> abilities,
                                         final ITriggerEvent triggerEvent) {
        for (SpellAbility sa : abilities) {
            // TBLD (Brett, 2026-12-20): only the rules (timing, restrictions) decide what is offered, never whether the mana can be
            // found: the player may always try, and paying backs out if it can't be done
            sa.getView().updateCanPlay(sa);
        }
        if (triggerEvent != null) {
            // TBLD: the web client's protocol drops the click, so the unplayable abilities are removed here; a lone one is then used
            // without asking (Brett, 2026-12-12, Fastwater Brook)
            if (!Iterables.any(abilities, sa -> sa.getView().canPlay())) {
                return null;
            }
            // Those a rule or effect forbids are listed too, striped, and those with a non-mana cost that can't be paid,
            // dashed, and those the timing rules out, faded (Brett, 2026-12-21); the ones only short of mana stay out
            abilities = Lists.newArrayList(Iterables.filter(abilities,
                    sa -> sa.getView().canPlay() || TbldBlockedOptions.belongs(sa, getPlayer())));
        }
        spellViewCache = SpellAbilityView.getMap(abilities);
        if (getPlayer().isControlled() && getPlayer().getControllingPlayer().getController() instanceof PlayerControllerHuman pch) {
            // need to transfer to original controller or menu selection fails
            pch.spellViewCache = spellViewCache;
        }
        // TBLD (Brett, 2026-12-12): each option names its face and shows its cost. Done after getMap, because SpellAbility.getView()
        // rewrites the view's description every time it is called (the earlier label was lost there).
        final Map<SpellAbility, String> names = separatesAbilityText() && !hostCard.isInPlay() ? useLabels(spellViewCache.values()) : Map.of();
        for (final Map.Entry<SpellAbilityView, SpellAbility> e : spellViewCache.entrySet()) {
            final SpellAbility sa = e.getValue();
            final String text = e.getKey().getDescription();
            final String label = names.containsKey(sa) ? names.get(sa) : optionLabel(sa, hostCard, text);
            if (text != null && !label.equals(text)) {
                e.getKey().setDescription(label);
            }
        }
        blockedViews.clear();
        shortViews.clear();
        markedOnlyViews.clear();
        untimelyViews.clear();
        for (final Map.Entry<SpellAbilityView, SpellAbility> e : spellViewCache.entrySet()) {
            if (TbldBlockedOptions.isBlocked(e.getValue(), getPlayer())) {
                blockedViews.add(e.getKey());
            }
            if (TbldBlockedOptions.isShort(e.getValue(), getPlayer())) {
                shortViews.add(e.getKey());
            }
            if (TbldBlockedOptions.isUntimely(e.getValue(), getPlayer())) {
                untimelyViews.add(e.getKey());
            }
            if (triggerEvent != null && !e.getKey().canPlay()) {
                markedOnlyViews.add(e.getKey());
            }
        }
        final SpellAbilityView resultView = getGui().getAbilityToPlay(CardView.get(hostCard),
                Lists.newArrayList(spellViewCache.keySet()), triggerEvent);
        final SpellAbility result = resultView == null ? null : spellViewCache.get(resultView);
        // A striped, dashed or faded option listed for a clicked card only to be seen does nothing: it can't be played
        return result != null && triggerEvent != null && !result.getView().canPlay() ? null : result;
    }

    private final Set<SpellAbilityView> blockedViews = new HashSet<>();
    private final Set<SpellAbilityView> shortViews = new HashSet<>();
    private final Set<SpellAbilityView> markedOnlyViews = new HashSet<>();
    private final Set<SpellAbilityView> untimelyViews = new HashSet<>();

    /** TBLD: whether timing or a used-up activation limit rules this option out right now. */
    public boolean isUntimelyOption(final SpellAbilityView view) {
        return untimelyViews.contains(view);
    }

    /** TBLD: whether a non-mana part of this option's cost can't be paid. */
    public boolean isShortOption(final SpellAbilityView view) {
        return shortViews.contains(view);
    }

    /** TBLD: whether this option of a clicked card can't be played and is listed only to be seen. */
    public boolean isMarkedOnlyOption(final SpellAbilityView view) {
        return markedOnlyViews.contains(view);
    }

    /** TBLD: whether a rule or effect forbids this option of the "which ability?" question now open. */
    public boolean isBlockedOption(final SpellAbilityView view) {
        return blockedViews.contains(view);
    }

    /** TBLD: the non-mana ability last activated from this permanent by this player, or null if none (or it left and came back). */
    /** TBLD: the ability behind an option of the "which ability?" question now open, or null. */
    public SpellAbility getSpellForView(final SpellAbilityView view) {
        final Map<SpellAbilityView, SpellAbility> cache = spellViewCache;
        return cache == null ? null : cache.get(view);
    }

    public SpellAbility getLastActivatedAbility(final Card card) {
        if (card == null) {
            return null;
        }
        final long[] last = lastActivated.get(card.getId());
        if (last == null || last[0] != card.getGameTimestamp()) {
            return null;
        }
        for (final SpellAbility sa : card.getAllSpellAbilities()) {
            // a copy's ability keeps the origin of the ability it was copied from (Myr Galvanizer copied by Adaptability Unit), so match on that
            if (sa.getOptionOrigin().getId() == last[1] && !sa.isManaAbility() && sa.isActivatedAbility()) {
                return sa;
            }
        }
        return null;
    }
    private final Map<Integer, long[]> lastActivated = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * TBLD (Brett, 2026-12-30): the ways to use a card from hand, graveyard or exile, by name and cost only: "Cast {R}", "Cycling {2}",
     * "Entwine {2}{B}{B}". Those without a name of their own, or that would read the same as another, are left out and keep their text.
     */
    private Map<SpellAbility, String> useLabels(final Collection<SpellAbility> uses) {
        final Map<SpellAbility, String> labels = new IdentityHashMap<>();
        for (final SpellAbility sa : uses) {
            final String name = TbldAsk.useName(sa);
            if (name != null) {
                final String cost = sa.isLandAbility() ? "" : costText(sa);
                labels.put(sa, cost.isEmpty() ? name : name + " " + cost);
            }
        }
        final List<String> all = new ArrayList<>(labels.values());
        labels.values().removeIf(label -> Collections.frequency(all, label) > 1);
        return labels;
    }

    /** TBLD: what casting or activating this costs now, reductions and taxes included, as the options and cost buttons show it. */
    private String costText(final SpellAbility sa) {
        String cost = "";
        try {
            final Cost adjusted = sa.getPayCosts() == null ? null : CostAdjustment.adjust(sa.getPayCosts(), sa, false);
            if (adjusted != null && adjusted.getCostMana() != null) {
                final ManaCostBeingPaid toPay = new ManaCostBeingPaid(adjusted.getTotalMana());
                CostAdjustment.adjustForPreview(toPay, sa);
                cost = toPay.toString();
                if (cost.equals("0")) {
                    cost = "{0}";
                }
            }
            if (adjusted != null) {
                for (final CostPart part : adjusted.getCostParts()) {
                    // "Discard this card" is what using an ability from the hand means
                    if (!(part instanceof CostPartMana) && (sa.isSpell() || !(part instanceof CostDiscard && part.payCostFromSource()))) {
                        cost += (cost.isEmpty() ? "" : ", ") + part;
                    }
                }
            }
        } catch (final RuntimeException ex) {
            return "";
        }
        return cost;
    }

    /** TBLD: the text of an option in the "choose an ability" prompt: the face's name, then the cost (the engine's, after reductions), then what it does. */
    private String optionLabel(final SpellAbility sa, final Card hostCard, final String text) {
        if (text == null || sa.isManaAbility() || sa.isLandAbility()) {
            return text;
        }
        final CardState face = sa.getCardState();
        final boolean named = face != null && hostCard.hasAlternateState();
        if (!sa.isSpell()) {
            // an activated ability already starts with its cost
            final String lead = named ? face.getName() + ": " : "";
            return named && !text.startsWith(lead) ? lead + text : text;
        }
        final String cost = costText(sa);
        final StringBuilder sb = new StringBuilder();
        if (named) {
            sb.append("Cast ").append(face.getName());
        } else if (sa.getAlternativeCost() == null) {
            sb.append("Cast");
        }
        if (!cost.isEmpty() && !text.contains(cost)) {
            sb.append(sb.length() > 0 ? " " : "").append(cost);
        }
        if (sb.length() == 0 || text.startsWith(sb.toString())) {
            return text;
        }
        return sb + ": " + text;
    }

    @Override
    public void playSpellAbilityNoStack(final SpellAbility effectSA, final boolean canSetupTargets) {
        PlaySpellAbility.playSpellAbilityNoStack(this, player, effectSA, !canSetupTargets);
    }

    @Override
    public List<PaperCard> sideboard(final Deck deck, final GameType gameType, String message) {
        CardPool sideboard = deck.get(DeckSection.Sideboard);
        if (sideboard == null) {
            // Use an empty cardpool instead of null for 75/0 sideboarding scenario.
            sideboard = new CardPool();
        }

        final CardPool main = deck.get(DeckSection.Main);

        final int mainSize = main.countAll();
        final int sbSize = sideboard.countAll();
        final int combinedDeckSize = mainSize + sbSize;

        final int deckMinSize = Math.min(mainSize, gameType.getDeckFormat().getMainRange().getMinimum());
        final Range<Integer> sbRange = gameType.getDeckFormat().getSideRange();
        // Limited doesn't have a sideboard max, so let the Main min take care of things.
        final int sbMax = sbRange == null ? combinedDeckSize : sbRange.getMaximum();

        List<PaperCard> newMain = null;

        // Skip sideboard loop if there are no sideboarding opportunities
        if (sbSize == 0 && mainSize == deckMinSize) {
            return null;
        }

        // conformance should not be checked here
        final boolean conform = FModel.getPreferences().getPrefBoolean(FPref.ENFORCE_DECK_LEGALITY);
        do {
            if (newMain != null) {
                String errMsg;
                if (newMain.size() < deckMinSize) {
                    errMsg = TextUtil.concatNoSpace(localizer.getMessage("lblTooFewCardsMainDeck", deckMinSize));
                } else {
                    errMsg = TextUtil.concatNoSpace(localizer.getMessage("lblTooManyCardsSideboard", sbMax));
                }
                getGui().showErrorDialog(errMsg, localizer.getMessage("lblInvalidDeck"));
            }
            // Sideboard rules have changed for M14, just need to consider min
            // maindeck and max sideboard sizes
            // No longer need 1:1 sideboarding in non-limited formats
            List<PaperCard> resp = getGui().sideboard(sideboard, main, message);
            newMain = Objects.requireNonNullElse(resp, main.toFlatList());
        } while (conform && (newMain.size() < deckMinSize || combinedDeckSize - newMain.size() > sbMax));

        return newMain;
    }

    @Override
    public Map<Card, Integer> assignCombatDamage(final Card attacker, final CardCollectionView blockers, final CardCollectionView remaining,
                                                 final int damageDealt, final GameEntity defender, final boolean overrideOrder) {
        // Attacker is a poor name here, since the creature assigning damage
        // could just as easily be the blocker.
        final Map<Card, Integer> map = Maps.newHashMap();

        if ((attacker.hasKeyword(Keyword.TRAMPLE) && defender != null) || (blockers.size() > 1)
                || ((attacker.hasKeyword("You may assign CARDNAME's combat damage divided as you choose among " +
                "defending player and/or any number of creatures they control.")) && overrideOrder &&
                blockers.size() > 0) || (attacker.hasKeyword("Trample:Planeswalker") && defender instanceof Card)) {
            GameEntityViewMap<Card, CardView> gameCacheBlockers = GameEntityView.getMap(blockers);
            final CardView vAttacker = CardView.get(attacker);
            final GameEntityView vDefender = GameEntityView.get(defender);
            boolean maySkip = false;
            if (remaining != null && remaining.size() > 1 && attacker.isAttacking()) {
                maySkip = true;
            }
            final Map<CardView, Integer> result = getGui().assignCombatDamage(vAttacker, gameCacheBlockers.getTrackableKeys(), damageDealt,
                    vDefender, overrideOrder, maySkip);
            if (result == null) {
                return null;
            }
            for (final Entry<CardView, Integer> e : result.entrySet()) {
                if (gameCacheBlockers.containsKey(e.getKey())) {
                    map.put(gameCacheBlockers.get(e.getKey()), e.getValue());
                } else if (e.getKey() == null || e.getKey().getId() == -1) {
                    // null key or key with -1 means defender
                    map.put(null, e.getValue());
                }
            }
        } else {
            map.put(blockers.isEmpty() ? null : blockers.get(0), damageDealt);
        }
        return map;
    }

    @Override
    public Map<GameEntity, Integer> divideShield(Card effectSource, Map<GameEntity, Integer> affected, int shieldAmount) {
        final CardView vSource = CardView.get(effectSource);
        final Map<Object, Integer> vAffected = new HashMap<>(affected.size());
        for (Map.Entry<GameEntity, Integer> e : affected.entrySet()) {
            vAffected.put(GameEntityView.get(e.getKey()), e.getValue());
        }
        final Map<Object, Integer> vResult = getGui().assignGenericAmount(vSource, vAffected, shieldAmount, false,
                localizer.getMessage("lblShield"));
        Map<GameEntity, Integer> result = new HashMap<>();
        if (vResult != null) { //fix for netplay
            for (Map.Entry<GameEntity, Integer> e : affected.entrySet()) {
                if (vResult.containsKey(GameEntityView.get(e.getKey()))) {
                    result.put(e.getKey(), vResult.get(GameEntityView.get(e.getKey())));
                }
            }
        }
        return result;
    }

    @Override
    public Map<Byte, Integer> specifyManaCombo(SpellAbility sa, ColorSet colorSet, int manaAmount, boolean different) {
        final List<MagicColor.Color> choices = Lists.newArrayList(colorSet.getOrderedColors());
        final Map<Byte, Integer> remembered = macros().consumeRememberedManaCombo(choices, manaAmount, different);
        if (remembered != null) {
            return remembered;
        }
        final CardView vSource = CardView.get(sa.getHostCard());
        final Map<Object, Integer> vAffected = new LinkedHashMap<>(manaAmount);
        Integer maxAmount = different ? 1 : manaAmount;
        for (MagicColor.Color color : choices) {
            if (color == MagicColor.Color.COLORLESS) {
                continue;
            }
            vAffected.put(color, maxAmount);
        }
        final Map<Object, Integer> vResult = getGui().assignGenericAmount(vSource, vAffected, manaAmount, false,
                localizer.getMessage("lblMana").toLowerCase());
        Map<Byte, Integer> result = new HashMap<>();
        if (vResult != null) { //fix for netplay
            for (MagicColor.Color color : colorSet) {
                if (vResult.containsKey(color)) {
                    result.put(color.getColorMask(), vResult.get(color));
                }
            }
        }
        macros().addRememberedAction(new ManaComboAction(result));
        return result;
    }

    @Override
    public Integer announceRequirements(final SpellAbility ability, int min, int max, final String announce) {
        final Card host = ability.getHostCard();
        Cost cost = ability.getPayCosts();

        if ("X".equals(announce) && cost != null) {
            Integer costX = cost.getMaxForNonManaX(ability, player, false);
            if (costX != null && !player.getController().isFullControl(FullControlFlag.AllowPaymentStartWithMissingResources)) {
                max = Math.min(max, costX);
            }
        }

        if (min > max) {
            return null;
        }

        // TBLD: a card can say what the choice is ("Remove how many +1/+1 counters?") instead of "Choose X for ..."
        if (ability.hasParam("AnnouncePrompt") && ("X".equals(announce) || announce.equals(ability.getParam("Announce")))) {
            final String prompt = ability.getParam("AnnouncePrompt").replace("CARDNAME", host.getTranslatedName());
            return min >= max ? Integer.valueOf(min) : getGui().getInteger(prompt, min, max, min + 9);
        }
        String announceTitle = "X".equals(announce) ? ability.getParamOrDefault("XAnnounceTitle", announce) :
                ability.getParamOrDefault("AnnounceTitle", announce);
        if (cost != null && cost.isMandatory()) {
            return chooseNumber(ability, localizer.getMessage("lblChooseAnnounceForCard", announceTitle,
                    host.getTranslatedName()), min, max);
        }
        if ("NumTimes".equals(announce)) {
            return getGui().getInteger(localizer.getMessage("lblHowManyTimesToPay", ability.getPayCosts().getTotalMana(),
                    host.getTranslatedName()), min, max, min + 9);
        }
        return getGui().getInteger(localizer.getMessage("lblChooseAnnounceForCard", announceTitle,
                host.getTranslatedName()), min, max, min + 9);
    }

    /**
     * TBLD (Brett, 2026-12-29: "There is no reason for me to declare how much mana I plan to pay and then pay it"): a person
     * is never asked for X first. It stays open (`SpellAbility.openX`) and is settled by the targets (Twisted Myr: X is what
     * makes the chosen target legal; Mob: X is how many were chosen), by a cost that chooses X things (Lodestone Myr: X is
     * how many artifacts were tapped; a storage land: how many counters were removed) or by the mana, which counts X up as
     * it goes in, one whole X at a time for XX, until they confirm. Not for X paid with one colour, a copy (it keeps its X)
     * or damage divided among targets, which is divided as the targets are chosen.
     */
    @Override
    public boolean paysForXAsTheyPay(final SpellAbility sa) {
        if (sa == null || sa.getPayCosts() == null || !yieldController.getBoolPref(FPref.YIELD_X_WHILE_PAYING)) {
            return false;
        }
        if (sa.hasParam("XColor") || sa.isCopied()) {
            return false;
        }
        for (SpellAbility part = sa; part != null; part = part.getSubAbility()) {
            if (part.usesTargeting() && part.hasParam("DividedAsYouChoose")) {
                return false;
            }
        }
        return true;
    }

    /**
     * The most X this player could pay for: the mana they could make, less the rest of the cost, in whole X (a cost with XX
     * needs two mana for each X). Harness may lower the cost by the power of a creature they could tap.
     */
    @Override
    public int maxXToPayFor(final SpellAbility sa) {
        final ManaCost mana = sa.getPayCosts().getTotalMana();
        int available = ComputerUtilMana.forPerson(() -> ComputerUtilMana.getAvailableManaEstimate(player)) - mana.getCMC();
        if (sa.isSpell() && sa.getHostCard().hasKeyword(forge.game.keyword.Keyword.HARNESS)) {
            int power = 0;
            for (final Card c : CardLists.filter(player.getCardsIn(ZoneType.Battlefield), CardPredicates.CAN_TAP, CardPredicates.CREATURES)) {
                power = Math.max(power, c.getNetPower());
            }
            available += power;
        }
        if (sa.isSpell() && tapsToPayWhilePaying() && sa.getHostCard().hasKeyword(forge.game.keyword.Keyword.DELVE)) {
            available += CardLists.count(player.getCardsIn(ZoneType.Graveyard), c -> !c.equals(sa.getHostCard()));
        }
        return Math.max(0, available / Math.max(1, mana.countX()));
    }

    /** TBLD: a person's prompt for the objects of an optional effect has a button for choosing none. */
    @Override
    public boolean choosingIncludesDeclining() {
        return true;
    }

    /**
     * TBLD: the label of the button that chooses nothing in an optional choice for {@code sa} ("Don't sacrifice"), or
     * null when the effect has no particular wording and the button stays "Cancel".
     */
    public static String declineLabel(final SpellAbility sa) {
        if (sa == null || sa.getApi() == null) {
            return null;
        }
        final Localizer l = Localizer.getInstance();
        switch (sa.getApi()) {
            case Sacrifice:
                return l.getMessage("lblDontSacrifice");
            case Destroy:
                return l.getMessage("lblDontDestroy");
            case Discard:
                return l.getMessage("lblDontDiscard");
            case Clone:
                return l.getMessage("lblDontCopy");
            case ChangeZone:
            case ChangeZoneAll:
                final ZoneType destination = ZoneType.smartValueOf(sa.getParam("Destination"));
                if (destination == null) {
                    return null;
                }
                if (sa.hasParam("Upload")) {
                    return "Choose none";
                }
                switch (destination) {
                    case Battlefield:
                    case Hand:
                        final List<ZoneType> origin = ZoneType.listValueOf(sa.getParamOrDefault("Origin", "Library"));
                        return origin.equals(List.of(ZoneType.Graveyard)) || origin.equals(List.of(ZoneType.Battlefield)) ? "Don't return" : "Choose none";
                    case Graveyard:
                    case Library:
                        return "Choose none";
                    case Exile:
                        return l.getMessage("lblDontExile");
                    default:
                        return null;
                }
            default:
                return null;
        }
    }

    @Override
    public CardCollectionView choosePermanentsToSacrifice(final SpellAbility sa, final int min, final int max,
                                                          final CardCollectionView valid, final String message) {
        return choosePermanentsTo(min, max, valid, message, localizer.getMessage("lblSacrifice"), sa);
    }

    @Override
    public CardCollectionView choosePermanentsToDestroy(final SpellAbility sa, final int min, final int max,
                                                        final CardCollectionView valid, final String message) {
        return choosePermanentsTo(min, max, valid, message, localizer.getMessage("lblDestroy"), sa);
    }

    private CardCollectionView choosePermanentsTo(final int min, int max, final CardCollectionView valid,
                                                  final String message, final String action, final SpellAbility sa) {
        max = Math.min(max, valid.size());
        if (max <= 0) {
            return CardCollection.EMPTY;
        }

        final String inpMessage = min == max ? TbldAsk.act(action, max, message, "") : action + " " + TbldAsk.range(min, max, valid.size(), message);

        // TBLD: emerge's sacrifice is a cost, so choosing none is taking the spell back
        final boolean emerge = min == 0 && sa != null && sa.isEmerge();
        final InputSelectCardsFromList inp = new InputSelectCardsFromList(this, emerge ? 1 : min, max, valid, sa);
        inp.setMessage(inpMessage);
        inp.setCancelAllowed(min == 0);
        if (min == 0) {
            inp.setDeclineLabel(declineLabel(sa));
        }
        if (emerge) {
            inp.showAndWaitForCost();
        } else {
            inp.showAndWait();
        }
        return new CardCollection(inp.getSelected());
    }

    private boolean useSelectCardsInput(final FCollectionView<? extends GameEntity> sourceList, final SpellAbility sa) {
        // would reveal illegal zone information
        if (sa != null && ApiType.Heist.equals(sa.getApi())) return false;

        // can't use InputSelect from GUI thread (e.g., DevMode Tutor)
        if (FThreads.isGuiThread()) {
            return false;
        }

        // if UI_SELECT_FROM_CARD_DISPLAYS not set use InputSelect only for battlefield and player hand
        // if UI_SELECT_FROM_CARD_DISPLAYS set and using desktop GUI use InputSelect for any zone that can be shown
        for (final GameEntity ge : sourceList) {
            if (ge instanceof Player) {
                continue;
            }

            if (!(ge instanceof Card c)) {
                return false;
            }
            final Zone cz = c.getZone();
            // Don't try to draw the UI point of a card if it doesn't exist in any zone.
            if (cz == null) {
                return false;
            }

            final boolean useUiPointAtCard =
                    FModel.getPreferences().getPrefBoolean(FPref.UI_SELECT_FROM_CARD_DISPLAYS) && !getGui().isLibgdxPort() ?
                            (cz.is(ZoneType.Battlefield) || cz.is(ZoneType.Hand) || cz.is(ZoneType.Library) ||
                                    cz.is(ZoneType.Graveyard) || cz.is(ZoneType.Exile) || cz.is(ZoneType.Flashback) ||
                                    cz.is(ZoneType.Command) || cz.is(ZoneType.Sideboard)) :
                            (cz.is(ZoneType.Hand, player) || cz.is(ZoneType.Battlefield));
            if (!useUiPointAtCard) {
                return false;
            }
        }
        return true;
    }

    @Override
    public CardCollectionView chooseCardsForEffect(final CardCollectionView sourceList, final SpellAbility sa, final String title, final int min, final int max, final boolean isOptional, Map<String, Object> params) {
        final CardCollectionView chosen = chooseCardsForEffectRaw(sourceList, sa, title, min, max, isOptional, params);
        logChoice(sa, sourceList.size(), "chooseCardsForEffect", chosen);
        return chosen;
    }

    private CardCollectionView chooseCardsForEffectRaw(final CardCollectionView sourceList, final SpellAbility sa,
                                                   final String title, final int min, final int max, final boolean isOptional, Map<String, Object> params) {
        // If only one card to choose, use a dialog box.
        // Otherwise, use the order dialog to be able to grab multiple cards in one shot

        if (min == 1 && max == 1) {
            final Card singleChosen = chooseSingleEntityForEffect(sourceList, sa, title, isOptional, params);
            return singleChosen == null ? CardCollection.EMPTY : new CardCollection(singleChosen);
        }

        final CardCollection choices = new CardCollection();
        if (sourceList.isEmpty()) {
            return choices;
        }

        getGui().setPanelSelection(CardView.get(sa.getHostCard()));

        if (useSelectCardsInput(sourceList, sa)) {
            tempShowCards(sourceList);
            final InputSelectCardsFromList sc = new InputSelectCardsFromList(this, min, max, sourceList, sa);
            sc.setMessage(title);
            sc.setCancelAllowed(isOptional);
            if (isOptional) {
                sc.setDeclineLabel(declineLabel(sa));
            }
            sc.showAndWait();
            endTempShowCards();
            return new CardCollection(sc.getSelected());
        }

        tempShowCards(sourceList);
        GameEntityViewMap<Card, CardView> gameCachechoose = GameEntityView.getMap(sourceList);
        List<CardView> views = getGui().many(title, localizer.getMessage("lblChosenCards"), min, max,
                gameCachechoose.getTrackableKeys(), CardView.get(sa.getHostCard()));
        endTempShowCards();
        gameCachechoose.addToList(views, choices);
        return choices;
    }

    /**
     * IDs of Contraptions that have been cranked previously, and will default to the "cranked" column next time their
     * sprocket is cranked.
     */
    private final Set<Integer> savedCrankedIDs = new HashSet<>();

    @Override
    public List<Card> chooseContraptionsToCrank(List<Card> contraptions) {
        if(contraptions.isEmpty())
            return contraptions;

        tempShowCards(contraptions);
        GameEntityViewMap<Card, CardView> gameCacheChoose = GameEntityView.getMap(contraptions);
        TrackableCollection<CardView> viewList = gameCacheChoose.getTrackableKeys();

        //Contraptions that were cranked previously will start in the cranked column when the dialog is shown.
        List<CardView> cranked = new ArrayList<>(), uncranked = new ArrayList<>();
        for(CardView c : viewList) {
            int id = c.getId();
            (savedCrankedIDs.contains(id) ? cranked : uncranked).add(c);
        }

        List<CardView> views = getGui().many(localizer.getMessage("lblChooseCrank"),
                localizer.getMessage("lblCranked"), -1, -1, uncranked, cranked, null);
        endTempShowCards();

        //If any were on the saved cranked list before but aren't cranked now, remove them from the saved list.
        cranked.stream().filter(v -> !views.contains(v)).map(CardView::getId).forEach(savedCrankedIDs::remove);
        //Add any that were cranked this time to the saved list.
        views.stream().map(CardView::getId).forEach(savedCrankedIDs::add);

        List<Card> choices = new CardCollection();
        gameCacheChoose.addToList(views, choices);

        return choices;
    }

    @Override
    public boolean helpPayForAssistSpell(ManaCostBeingPaid cost, SpellAbility sa, int max, int requested) {
        // This is like a mini-announce X
        String title = String.format("%s trying to cast (%s) How much would you like to help pay for Assist? (Max: %s)", sa.getActivatingPlayer(), sa, max);
        int willPay = chooseNumber(sa, title, 0, max);

        if (willPay <= 0) {
            // Just because you choose not to help, doesn't mean we should cancel the spell
            return true;
        }

        ManaCost manaCost = ManaCost.get(willPay);
        ManaCostBeingPaid assistCost = new ManaCostBeingPaid(manaCost);

        InputPayMana inpPayment = new InputPayManaOfCostPayment(this, assistCost, sa, this.getPlayer(), null, true);
        inpPayment.setMessagePrefix("Paying for assist - ");
        inpPayment.showAndWait();

        if (inpPayment.isPaid()) {
            // Apply payments from assistCost to cost
            // If cost is canceled, how do we make sure mana gets undone?

            cost.decreaseGenericMana(willPay);
            return true;
        } else if (sa.getHostCard().getGame().EXPERIMENTAL_RESTORE_SNAPSHOT) {
            // Let's roll it back!
            return false;
        } else {
            System.out.println("Assist rollback may not work well without experimental restore snapshot enabled");
            return false;
        }
    }

    @Override
    public Player choosePlayerToAssistPayment(FCollectionView<Player> optionList, SpellAbility sa, String title, int max) {
        return chooseSingleEntityForEffect(optionList, null, sa, title, true, null, null);
    }

    private volatile SpellAbility asking;
    private volatile String promptAbout;

    /**
     * TBLD (Brett, 2026-11-28, from Essence Capture's cluttered prompt): whether this person's client shows what a spell or ability
     * says apart from the prompt's instruction (see {@link #takePromptAbout()}), which is then only the instruction.
     */
    public boolean separatesAbilityText() {
        return yieldController.getBoolPref(FPref.YIELD_SEPARATE_ABILITY_TEXT);
    }

    /**
     * TBLD: whether convoke, improvise and delve are paid in the payment prompt itself (Brett, 2026-12-13, from Conclave Stone-Seeder,
     * whose own "tap creatures" prompt came before the payment and left out the lands): {@link #chooseCardsForConvokeOrImprovise}
     * then chooses nothing, and {@code InputPayMana} lets the player click a creature (or artifact) to pay part of the cost.
     */
    public boolean tapsToPayWhilePaying() {
        return yieldController.getBoolPref(FPref.YIELD_TAP_TO_PAY_WHILE_PAYING);
    }

    /** TBLD: the Autopay switch: every payment prompt is first answered by Auto (default off); see InputPayMana.payBeforeAnyClick. */
    public boolean autoPaysFromPool() {
        return yieldController.getBoolPref(FPref.YIELD_AUTOPAY_FROM_POOL);
    }

    /** TBLD: what the spell or ability that the next prompt is for says, set by the input that shows the prompt. */
    public void setPromptAbout(final String about) {
        promptAbout = about;
    }

    /** TBLD: the text set for the prompt being shown, once. */
    public String takePromptAbout() {
        final String about = promptAbout;
        promptAbout = null;
        return about;
    }

    /**
     * TBLD: the spell or ability whose effect is asking this person to choose objects right now (a dialog the browser shows), or
     * null; the browser names it in the question and words its decline button after it.
     */
    public SpellAbility getAsking() {
        return asking;
    }

    private volatile boolean choiceNamesSource;
    private volatile boolean choiceCancels;
    private volatile boolean choicePaysCost;

    /** TBLD: whether the title of the question now being asked names its card, so that the browser shows nothing else about the source. */
    public boolean choiceNamesSource() {
        return choiceNamesSource;
    }

    /** TBLD: whether the question now being asked has a Cancel button, which takes back the spell or ability. An empty answer is that. */
    public boolean choiceCancels() {
        return choiceCancels;
    }

    /** TBLD: whether the cards of the question now being asked pay a cost: exactly that many, or none. */
    public boolean choicePaysCost() {
        return choicePaysCost;
    }

    /** TBLD: the cards that pay a cost of exiling {@code n} cards from a graveyard or another open zone; fewer than n when it isn't paid. */
    public List<Card> chooseCardsToExileForCost(final List<ZoneType> origin, final SpellAbility sa, final CardCollection cards, final int n,
                                                final boolean mandatory, final boolean forEffect, final String title) {
        choicePaysCost = !mandatory;
        choiceCancels = !mandatory && !forEffect;
        try {
            return chooseCardsForZoneChange(ZoneType.Exile, origin, sa, cards, mandatory ? n : 0, n, null, title, null);
        } finally {
            choicePaysCost = false;
            choiceCancels = false;
        }
    }

    /**
     * TBLD (Brett, 2026-12-29): the modes, or the options of a "choose one", in one list with nothing else: the title names the card
     * and says how many, and an option says "This" for the card's name.
     */
    private <T extends SpellAbility> List<T> chooseOptions(final Card host, final String title, final int min, final int max,
                                                           final Map<SpellAbilityView, T> options, final boolean cancels) {
        for (final SpellAbilityView view : options.keySet()) {
            view.setDescription(TbldAsk.option(view.getDescription(), host));
        }
        choiceNamesSource = true;
        choiceCancels = cancels;
        try {
            final List<T> chosen = Lists.newArrayList();
            for (final SpellAbilityView view : getGui().getChoices(title, min, max, Lists.newArrayList(options.keySet()))) {
                chosen.add(options.get(view));
            }
            return chosen;
        } finally {
            choiceNamesSource = false;
            choiceCancels = false;
        }
    }

    @Override
    public <T extends GameEntity> T chooseSingleEntityForEffect(final FCollectionView<T> optionList, final DelayedReveal delayedReveal, final SpellAbility sa, final String title, final boolean isOptional, final Player targetedPlayer, Map<String, Object> params) {
        final T chosen = chooseSingleEntityForEffectRaw(optionList, delayedReveal, sa, title, isOptional, targetedPlayer, params);
        logChoice(sa, optionList.size(), "chooseSingleEntityForEffect", chosen);
        return chosen;
    }

    private <T extends GameEntity> T chooseSingleEntityForEffectRaw(final FCollectionView<T> optionList,
                                                                final DelayedReveal delayedReveal, final SpellAbility sa, final String title, final boolean isOptional,
                                                                final Player targetedPlayer, Map<String, Object> params) {
        asking = sa;
        try {
            return chooseSingleEntityForEffectAsking(optionList, delayedReveal, sa, title, isOptional, targetedPlayer);
        } finally {
            asking = null;
        }
    }

    private <T extends GameEntity> T chooseSingleEntityForEffectAsking(final FCollectionView<T> optionList,
                                                                final DelayedReveal delayedReveal, final SpellAbility sa, final String title, final boolean isOptional,
                                                                final Player targetedPlayer) {
        // Human is supposed to read the message and understand from it what to choose
        if (optionList.isEmpty()) {
            if (delayedReveal != null) {
                reveal(delayedReveal);
            }
            return null;
        }
        if (!isOptional && optionList.size() == 1) {
            if (delayedReveal != null) {
                reveal(delayedReveal);
            }
            return Iterables.getFirst(optionList, null);
        }

        tempShow(optionList);
        if (delayedReveal != null) {
            tempShow(delayedReveal.getCards());
        }

        if (useSelectCardsInput(optionList, sa)) {
            final InputSelectEntitiesFromList<T> input = new InputSelectEntitiesFromList<>(this, 1, 1,
                    optionList, sa);
            input.setCancelAllowed(isOptional);
            if (isOptional) {
                input.setDeclineLabel(declineLabel(sa));
            }
            input.setMessage(MessageUtil.formatMessage(title, player, targetedPlayer));
            input.showAndWait();
            endTempShowCards();
            return Iterables.getFirst(input.getSelected(), null);
        }

        GameEntityViewMap<T, GameEntityView> gameCacheChoose = GameEntityView.getMap(optionList);
        final GameEntityView result = getGui().chooseSingleEntityForEffect(title,
                gameCacheChoose.getTrackableKeys(), delayedReveal, isOptional);
        endTempShowCards();

        if (result == null || !gameCacheChoose.containsKey(result)) {
            return null;
        }
        return gameCacheChoose.get(result);
    }

    @Override
    public <T extends GameEntity> List<T> chooseEntitiesForEffect(final FCollectionView<T> optionList, final int min, final int max, final DelayedReveal delayedReveal, final SpellAbility sa, final String title, final Player targetedPlayer, Map<String, Object> params) {
        final List<T> chosen = chooseEntitiesForEffectRaw(optionList, min, max, delayedReveal, sa, title, targetedPlayer, params);
        logChoice(sa, optionList.size(), "chooseEntitiesForEffect", chosen);
        return chosen;
    }

    private <T extends GameEntity> List<T> chooseEntitiesForEffectRaw(final FCollectionView<T> optionList, final int min, final int max,
                                                                  final DelayedReveal delayedReveal, final SpellAbility sa, final String title, final Player targetedPlayer, Map<String, Object> params) {
        asking = sa;
        try {
            return chooseEntitiesForEffectAsking(optionList, min, max, delayedReveal, sa, title, targetedPlayer);
        } finally {
            asking = null;
        }
    }

    private <T extends GameEntity> List<T> chooseEntitiesForEffectAsking(final FCollectionView<T> optionList, final int min, final int max,
                                                                  final DelayedReveal delayedReveal, final SpellAbility sa, final String title, final Player targetedPlayer) {
        // useful details for debugging problems with the mass select logic
        Sentry.setExtra("Card", sa.getCardView().toString());
        Sentry.setExtra("SpellAbility", sa.toString());

        // Human is supposed to read the message and understand from it what to choose
        if (optionList.isEmpty()) {
            if (delayedReveal != null) {
                reveal(delayedReveal);
            }
            return Lists.newArrayList();
        }

        if (delayedReveal != null) {
            tempShow(delayedReveal.getCards());
        }

        tempShow(optionList);
        if (useSelectCardsInput(optionList, sa)) {
            final InputSelectEntitiesFromList<T> input = new InputSelectEntitiesFromList<>(this, min, max, optionList, sa);
            input.setCancelAllowed(min == 0);
            if (min == 0) {
                input.setDeclineLabel(declineLabel(sa));
            }
            input.setMessage(MessageUtil.formatMessage(title, player, targetedPlayer));
            input.showAndWait();
            endTempShowCards();
            return (List<T>) input.getSelected();
        }

        GameEntityViewMap<T, GameEntityView> gameCacheEntity = GameEntityView.getMap(optionList);
        final List<GameEntityView> views = getGui().chooseEntitiesForEffect(title, gameCacheEntity.getTrackableKeys(), min, max, delayedReveal);
        endTempShowCards();

        List<T> results = Lists.newArrayList();
        if (views != null) {
            gameCacheEntity.addToList(views, results);
        }

        return results;
    }

    @Override
    public int chooseNumber(final SpellAbility sa, final String title, final int min, final int max) {
        final int chosen = chooseNumberRaw(sa, title, min, max);
        logChoice(sa, -1, "chooseNumber", chosen);
        return chosen;
    }

    private int chooseNumberRaw(final SpellAbility sa, final String title, final int min, final int max) {
        if (min >= max) {
            return min;
        }
        // todo check for X cost or any max value for optional costs like multikicker, etc to determine the correct max value,
        // fixes crash for word of command OutOfMemoryError when selecting a card with announce X or Multikicker since
        // it will build from 0 to Integer.MAX_VALUE...
        if (max == Integer.MAX_VALUE) {
            Integer choice = getGui().getInteger(title, min, max, 9);
            if (choice != null)
                return choice;
            else
                return 0;
        } else if (getGui() instanceof ProtocolGuiGame) {
            // TBLD (Brett, 2026-12-13): every "choose a number" uses the number picker (Wealthy Prelate showed a list of 0 to 20)
            final Integer choice = getGui().getInteger(title, min, max, 9);
            return choice == null ? min : choice;
        } else {
            final ImmutableList.Builder<Integer> choices = ImmutableList.builder();
            int size = max - min;
            for (int i = 0; i <= size; i++) {
                choices.add(i + min);
            }
            return getGui().one(title, choices.build());
        }
    }

    @Override
    public int chooseNumber(final SpellAbility sa, final String title, final List<Integer> choices, final Player relatedPlayer) {
        final int chosen = chooseNumberRaw(sa, title, choices, relatedPlayer);
        logChoice(sa, choices.size(), "chooseNumber", chosen);
        return chosen;
    }

    private int chooseNumberRaw(final SpellAbility sa, final String title, final List<Integer> choices,
                            final Player relatedPlayer) {
        // TBLD (Brett, 2026-12-13): consecutive numbers use the number picker in the browser
        if (getGui() instanceof ProtocolGuiGame && choices.size() > 1) {
            boolean consecutive = true;
            for (int i = 1; i < choices.size(); i++) {
                consecutive &= choices.get(i) == choices.get(i - 1) + 1;
            }
            if (consecutive) {
                final Integer picked = getGui().getInteger(title, choices.get(0), choices.get(choices.size() - 1), 9);
                return picked == null ? choices.get(0) : picked;
            }
        }
        return getGui().one(title, choices);
    }

    @Override
    public SpellAbility chooseSingleSpellForEffect(final List<SpellAbility> spells, final SpellAbility sa,
                                                   final String title, Map<String, Object> params) {
        // TBLD (Brett, 2026-12-12, Spirited): an optional choice lists the abilities with a button for choosing none
        final boolean optional = params != null && Boolean.TRUE.equals(params.get("Optional"));
        if (spells.isEmpty() || (spells.size() < 2 && !optional)) {
            return Iterables.getFirst(spells, null);
        }

        // Show the card that asked for this choice
        getGui().setCard(CardView.get(sa.getHostCard()));

        // create a mapping between a spell's view and the spell itself
        Map<SpellAbilityView, SpellAbility> spellViewCache = SpellAbilityView.getMap(spells);
        Object choice = optional ? getGui().oneOrNone(title, Lists.newArrayList(spellViewCache.keySet()))
                : getGui().one(title, Lists.newArrayList(spellViewCache.keySet()));
        if (choice == null) {
            return null;
        }

        // Human is supposed to read the message and understand from it what to choose
        return spellViewCache.get(choice);
    }

    @Override
    public List<SpellAbility> chooseSpellAbilitiesForEffect(List<SpellAbility> spells, SpellAbility sa, String title, int num, Map<String, Object> params) {
        List<SpellAbility> result = Lists.newArrayList();
        // create a mapping between a spell's view and the spell itself
        Map<SpellAbilityView, SpellAbility> spellViewCache = SpellAbilityView.getMap(spells);

        if(sa.hasParam("ShowCurrentCard"))
        {
            Card current = Iterables.getFirst(AbilityUtils.getDefinedCards(sa.getHostCard(), sa.getParam("ShowCurrentCard"), sa), null);
            if(current != null) {
                String promptCurrent = localizer.getMessage("lblCurrentCard") + ": " + current;
                title = title + "\n" + promptCurrent;
            }
        }

        if (separatesAbilityText() && sa.getApi() == ApiType.GenericChoice && !sa.hasParam("ShowCurrentCard")) {
            return chooseOptions(sa.getHostCard(), sa.hasParam("ChoicePrompt") ? title : TbldAsk.modesTitle(sa.getHostCard(), num, num, spells.size()),
                    num, num, spellViewCache, false);
        }

        //override generic
        List<SpellAbilityView> chosen = getGui().getChoices(title, num, num, Lists.newArrayList(spellViewCache.keySet()));

        for (SpellAbilityView view : chosen) {
            if (spellViewCache.containsKey(view)) {
                result.add(spellViewCache.get(view));
            }
        }
        return result;
    }

    /*
     * (non-Javadoc)
     *
     * @see
     * forge.game.player.PlayerController#confirmAction(forge.gui.card.spellability.
     * SpellAbility, java.lang.String, java.lang.String)
     */
    @Override
    public boolean confirmAction(final SpellAbility sa, final PlayerActionConfirmMode mode, final String message,
                                 List<String> options, Card cardToShow, Map<String, Object> params) {
        // Another card should be displayed in the prompt on mouse over rather than the SA source
        if (cardToShow != null) {
            tempShowCard(cardToShow);
            boolean result = options.isEmpty() ? InputConfirm.confirm(this, cardToShow.getView(), sa, message)
                    : InputConfirm.confirm(this, cardToShow.getView(), sa, message, true, options);
            endTempShowCards();
            recordConfirm(cardToShow.getView(), result);
            logConfirmation(sa, message, options, cardToShow, result);
            return result;
        }

        // The general case: display the source of the SA in the prompt on mouse over
        final boolean result = options.isEmpty() ? InputConfirm.confirm(this, sa, message) :
                InputConfirm.confirm(this, sa.getHostCard().getView(), sa, message, true, options);
        recordConfirm(sa, result);
        logConfirmation(sa, message, options, null, result);
        return result;
    }

    @Override
    public boolean confirmBidAction(final SpellAbility sa, final PlayerActionConfirmMode bidlife, final String string,
                                    final int bid, final Player winner) {
        final boolean result = InputConfirm.confirm(this, sa, string + " " + localizer.getMessage("lblHighestBidder") + " " + winner);
        recordConfirm(sa, result);
        return result;
    }

    @Override
    public boolean confirmStaticApplication(final Card hostCard, PlayerActionConfirmMode mode, final String message, final String logic) {
        final boolean result = InputConfirm.confirm(this, CardView.get(hostCard), message);
        recordConfirm(CardView.get(hostCard), result);
        return result;
    }

    private void recordConfirm(final SpellAbility sa, final boolean result) {
        recordConfirm(sa == null ? null : sa.getCardView(), result);
    }
    private void recordConfirm(final CardView cardView, final boolean result) {
        macros().addRememberedAction(new ConfirmAction(cardView, result));
    }

    @Override
    public boolean confirmTrigger(final WrappedAbility wrapper) {
        final SpellAbility sa = wrapper.getWrappedAbility();
        final Trigger regtrig = wrapper.getTrigger();
        if (!isMacroActive()) {
            AutoYieldStore.TriggerDecision decision = getTriggerDecision(wrapper.yieldKey());
            if (decision == AutoYieldStore.TriggerDecision.ACCEPT) return true;
            if (decision == AutoYieldStore.TriggerDecision.DECLINE) return false;
        }

        // triggers with costs can always be declined by not paying the cost
        if (sa.hasParam("Cost") && !sa.getParam("Cost").equals("0")) {
            return true;
        }

        if (separatesAbilityText()) {
            // TBLD (Brett, 2026-12-29): the question is the ability's own "you may ...", with the card it is about in the panel
            TbldAsk.Question ask = TbldAsk.may(regtrig.toString(), sa);
            if (ask == null) {
                ask = TbldAsk.ask("Use " + Lang.getInstance().getPossesive(regtrig.getHostCard().getTranslatedName()) + " ability?", "use");
            }
            final boolean result = InputConfirm.confirm(this, regtrig.getHostCard().getView(), wrapper, ask.text(), true, ask.buttons());
            recordConfirm(wrapper.getCardView(), result);
            return result;
        }

        final StringBuilder buildQuestion = new StringBuilder(localizer.getMessage("lblUseTriggeredAbilityOf") + " ");
        buildQuestion.append(regtrig.getHostCard().toString()).append("?");
        if (!FModel.getPreferences().getPrefBoolean(FPref.UI_COMPACT_PROMPT)
                && !FModel.getPreferences().getPrefBoolean(FPref.UI_DETAILED_SPELLDESC_IN_PROMPT)) {
            // append trigger description unless prompt is compact or detailed descriptions are on
            buildQuestion.append("\n(");
            buildQuestion.append(regtrig.toString());
            buildQuestion.append(")");
        }
        final Map<AbilityKey, Object> tos = sa.getTriggeringObjects();
        if (tos.containsKey(AbilityKey.Attacker)) {
            buildQuestion.append("\n").append(localizer.getMessage("lblAttacker")).append(": ").append(tos.get(AbilityKey.Attacker));
        }
        if (tos.containsKey(AbilityKey.Card)) {
            final Card card = (Card) tos.get(AbilityKey.Card);
            if (card != null && (card.getController() == player || getGame().getZoneOf(card) == null
                    || getGame().getZoneOf(card).getZoneType().isKnown())) {
                buildQuestion.append("\n").append(localizer.getMessage("lblTriggeredby")).append(": ").append(tos.get(AbilityKey.Card));
            }
        }
        if (getGui().isLibgdxPort()) {
            CardView cardView;
            SpellAbilityView spellAbilityView = wrapper.getView();
            if (spellAbilityView != null) //updated view
                cardView = spellAbilityView.getHostCard();
            else
                cardView = wrapper.getCardView();
            final boolean result = this.getGui().confirm(cardView, buildQuestion.toString().replaceAll("\n", " "));
            recordConfirm(cardView, result);
            return result;
        }
        final boolean result = InputConfirm.confirm(this, wrapper, buildQuestion.toString());
        recordConfirm(wrapper.getCardView(), result);
        return result;
    }

    @Override
    public Player chooseStartingPlayer(final boolean isFirstGame) {
        String prompt;
        if (isFirstGame) {
            prompt = localizer.getMessage("lblYouHaveWonTheCoinToss", player.getName());
        } else {
            prompt = localizer.getMessage("lblYouLostTheLastGame", player.getName());
        }

        if (getGame().getPlayers().size() == 2) {
            prompt += "\n\n" + localizer.getMessage("lblWouldYouLiketoPlayorDraw");
            final InputConfirm inp = new InputConfirm(this, prompt, localizer.getMessage("lblPlay"), localizer.getMessage("lblDraw"), true);
            inp.showAndWait();
            return inp.getResult() ? this.player : this.player.getOpponents().get(0);
        }

        prompt += "\n\n" + localizer.getMessage("lblWhoWouldYouLiketoStartthisGame");
        final InputSelectEntitiesFromList<Player> input = new InputSelectEntitiesFromList<>(this, 1, 1, getGame().getPlayersInTurnOrder());
        input.setMessage(prompt);
        input.showAndWait();
        return input.getFirstSelected();
    }

    @Override
    public CardCollection orderBlockers(final Card attacker, final CardCollection blockers) {
        GameEntityViewMap<Card, CardView> gameCacheBlockers = GameEntityView.getMap(blockers);
        final CardView vAttacker = CardView.get(attacker);
        getGui().setPanelSelection(vAttacker);
        List<CardView> chosen = getGui().order(localizer.getMessage("lblChooseDamageOrderFor", CardTranslation.getTranslatedName(vAttacker.getName())), localizer.getMessage("lblDamagedFirst"),
                gameCacheBlockers.getTrackableKeys(), vAttacker);
        CardCollection chosenCards = new CardCollection();
        gameCacheBlockers.addToList(chosen, chosenCards);
        return chosenCards;
    }

    @Override
    public List<Card> exertAttackers(List<Card> attackers) {
        GameEntityViewMap<Card, CardView> gameCacheExert = GameEntityView.getMap(attackers);
        List<CardView> chosen = getGui().order(localizer.getMessage("lblExertAttackersConfirm"), localizer.getMessage("lblExerted"),
                0, gameCacheExert.size(), gameCacheExert.getTrackableKeys(), null, null, false);

        List<Card> chosenCards = new CardCollection();
        gameCacheExert.addToList(chosen, chosenCards);
        return chosenCards;
    }

    @Override
    public List<Card> enlistAttackers(List<Card> attackers) {
        GameEntityViewMap<Card, CardView> gameCacheExert = GameEntityView.getMap(attackers);
        List<CardView> chosen = getGui().order(localizer.getMessage("lblEnlistAttackersConfirm"), localizer.getMessage("lblEnlisted"),
                0, gameCacheExert.size(), gameCacheExert.getTrackableKeys(), null, null, false);

        List<Card> chosenCards = new CardCollection();
        gameCacheExert.addToList(chosen, chosenCards);
        return chosenCards;
    }

    @Override
    public List<CostPart> orderCosts(List<CostPart> costs) {
        if (!isFullControl(FullControlFlag.ChooseCostOrder) || costs.size() < 2) {
            return costs;
        }
        List<CostPart> chosen = getGui().order(localizer.getMessage("lblOrderCosts"), localizer.getMessage("lblPayFirst"),
                0, 0, costs, null, null, false);
        return chosen;
    }

    @Override
    public CardCollection orderBlocker(final Card attacker, final Card blocker, final CardCollection oldBlockers) {
        GameEntityViewMap<Card, CardView> gameCacheBlockers = GameEntityView.getMap(oldBlockers);
        final CardView vAttacker = CardView.get(attacker);
        getGui().setPanelSelection(vAttacker);
        List<CardView> chosen = getGui().insertInList(
                localizer.getMessage("lblChooseBlockerAfterWhichToPlaceAttackert", CardTranslation.getTranslatedName(vAttacker.getName())),
                CardView.get(blocker), CardView.getCollection(oldBlockers));
        CardCollection chosenCards = new CardCollection();
        gameCacheBlockers.addToList(chosen, chosenCards);
        return chosenCards;
    }

    @Override
    public CardCollection orderAttackers(final Card blocker, final CardCollection attackers) {
        GameEntityViewMap<Card, CardView> gameCacheAttackers = GameEntityView.getMap(attackers);
        final CardView vBlocker = CardView.get(blocker);
        getGui().setPanelSelection(vBlocker);
        List<CardView> chosen = getGui().order(localizer.getMessage("lblChooseDamageOrderFor", CardTranslation.getTranslatedName(vBlocker.getName())), localizer.getMessage("lblDamagedFirst"),
                CardView.getCollection(attackers), vBlocker);
        CardCollection chosenCards = new CardCollection();
        gameCacheAttackers.addToList(chosen, chosenCards);
        return chosenCards;
    }

    @Override
    public void reveal(final CardCollectionView cards, final ZoneType zone, final Player owner, String message, boolean addSuffix) {
        reveal(cards, zone, PlayerView.get(owner), message, addSuffix);
    }

    @Override
    public void reveal(final List<CardView> cards, final ZoneType zone, final PlayerView owner, String message, boolean addSuffix) {
        reveal(getCardList(cards), zone, owner, message, addSuffix);
    }

    protected void reveal(final CardCollectionView cards, final ZoneType zone, final PlayerView owner, String message, boolean addSuffix) {
        for (final Card c : cards) {
            noteSeeing(c);
        }
        yieldController.maybeInterruptOnReveal();
        if (StringUtils.isBlank(message)) {
            message = localizer.getMessage("lblLookCardInPlayerZone", "{player's}", zone.getTranslatedName().toLowerCase());
        } else if (addSuffix) {
            message += " " + localizer.getMessage("lblPlayerZone", "{player's}", zone.getTranslatedName().toLowerCase());
        }
        final String fm = MessageUtil.formatMessage(message, getLocalPlayerView(), owner);
        if (cards.isEmpty()) {
            final String none = MessageUtil.formatMessage(localizer.getMessage("lblThereNoCardInPlayerZone", "{player's}", zone.getTranslatedName().toLowerCase()),
                    getLocalPlayerView(), owner);
            if (getGui() instanceof ProtocolGuiGame) {
                // The browser client: nothing to look at is a log line, not an OK popup (Brett, 2026-12-12)
                final List<GameLogEntry> logged = getGame().getGameLog().getLogEntries(null);
                if (logged.isEmpty() || !none.equals(logged.get(0).message())) {
                    getGame().fireEvent(new GameEventAddLog(GameLogEntryType.STACK_RESOLVE, none));
                }
            } else {
                getGui().message(none, fm);
            }
        } else {
            tempShowCards(cards);
            TrackableCollection<CardView> collection = CardView.getCollection(cards);
            getGui().showRevealedCards(collection);
            if (replayGui != null) {
                replayGui.showRevealedCards(collection);
                replayGui.hideRevealedCards();
            }
            // State the revealed cards and let the GUI show them, instead of listing their names in a dialog
            final boolean revealInPrompt = zone == ZoneType.Hand
                    && owner != getLocalPlayerView()
                    && FModel.getPreferences().getPrefBoolean(FPref.UI_SELECT_FROM_CARD_DISPLAYS)
                    && !getGui().isLibgdxPort()
                    // The browser client shows revealed hand cards face up in the hand and puts the reveal in the log (Brett, 2026-12-12)
                    && !(getGui() instanceof ProtocolGuiGame);
            if (revealInPrompt) {
                final InputConfirm inp = new InputConfirm(this, fm,
                        localizer.getMessage("lblOK"), localizer.getMessage("lblEndTurn"), true);
                inp.showAndWait();
                if (!inp.getResult()) {
                    FThreads.invokeInEdtLater(this::autoPassUntilEndOfTurn);
                }
            } else {
                getGui().reveal(fm, collection);
            }
            getGui().hideRevealedCards();
            endTempShowCards();
        }
    }

    public List<Card> manipulateCardList(final String title, final Iterable<Card> cards, final Iterable<Card> manipulable, final ZoneType secondPile) {
        GameEntityViewMap<Card, CardView> gameCacheManipulate = GameEntityView.getMap(cards);
        gameCacheManipulate.putAll(manipulable);
        List<CardView> views = getGui().manipulateCardList(title, CardView.getCollection(cards), CardView.getCollection(manipulable), secondPile);
        return gameCacheManipulate.addToList(views, new CardCollection());
    }

    public ImmutablePair<CardCollection, CardCollection> arrangeForMove(final String title, final FCollectionView<Card> cards, final List<Card> manipulable, final ZoneType secondPile) {
        List<Card> result = manipulateCardList(title, cards, manipulable, secondPile);
        if (result.isEmpty()) { // the remote player disconnected
            return ImmutablePair.of(new CardCollection(manipulable), new CardCollection());
        }
        CardCollection toBottom = new CardCollection();
        CardCollection toTop = new CardCollection();
        for (int i = 0; i < cards.size() && manipulable.contains(result.get(i)); i++) {
            toTop.add(result.get(i));
        }
        for (int i = result.size() - 1; i >= 0 && manipulable.contains(result.get(i)); i--) {
            toBottom.add(0, result.get(i));
        }
        return ImmutablePair.of(toTop, toBottom);
    }

    // arrangeForMove tells the piles apart by the rest of the library between them
    private boolean canArrangeForMove(final CardCollection topN) {
        return FModel.getPreferences().getPrefBoolean(FPref.UI_SELECT_FROM_CARD_DISPLAYS) && !getGui().isLibgdxPort()
                && player.getCardsIn(ZoneType.Library).size() > topN.size();
    }

    @Override
    public ImmutablePair<CardCollection, CardCollection> arrangeForScry(final CardCollection topN) {
        getGame().getUndoManager().barrier("Scry");
        final ImmutablePair<CardCollection, CardCollection> remembered = macros().consumeRememberedScry(topN);
        if (remembered != null) {
            return remembered;
        }

        CardCollection toBottom = null;
        CardCollection toTop = null;

        tempShowCards(topN);
        if (canArrangeForMove(topN)) {
            CardCollectionView cardList = player.getCardsIn(ZoneType.Library);
            ImmutablePair<CardCollection, CardCollection> result =
                    arrangeForMove(localizer.getMessage("lblMoveCardstoToporBbottomofLibrary"), cardList, topN, ZoneType.Library);
            toTop = result.getLeft();
            toBottom = result.getRight();
        } else if (topN.size() == 1) {
            if (willPutCardOnTop(topN.get(0))) {
                toTop = topN;
            } else {
                toBottom = topN;
            }
        } else {
            GameEntityViewMap<Card, CardView> cardCacheScry = GameEntityView.getMap(topN);

            toBottom = new CardCollection();
            List<CardView> views = getGui().many(localizer.getMessage("lblSelectCardsToBeOutOnTheBottomOfYourLibrary"),
                    localizer.getMessage("lblCardsToPutOnTheBottom"), -1, cardCacheScry.getTrackableKeys(), null);
            cardCacheScry.addToList(views, toBottom);

            topN.removeAll(toBottom);
            if (topN.isEmpty()) {
                toTop = null;
            } else if (topN.size() == 1) {
                toTop = topN;
            } else {
                GameEntityViewMap<Card, CardView> cardCacheOrder = GameEntityView.getMap(topN);
                toTop = new CardCollection();
                views = getGui().order(localizer.getMessage("lblArrangeCardsToBePutOnTopOfYourLibrary"),
                        localizer.getMessage("lblTopOfLibrary"), cardCacheOrder.getTrackableKeys(), null);
                cardCacheOrder.addToList(views, toTop);
            }
        }
        endTempShowCards();
        macros().addRememberedAction(new ScryAction(toTop, toBottom));
        return ImmutablePair.of(toTop, toBottom);
    }

    @Override
    public ImmutablePair<CardCollection, CardCollection> arrangeForSurveil(final CardCollection topN) {
        getGame().getUndoManager().barrier("Surveil");
        CardCollection toGrave = null;
        CardCollection toTop = null;

        tempShowCards(topN);
        if (canArrangeForMove(topN)) {
            ImmutablePair<CardCollection, CardCollection> result =
                    arrangeForMove(localizer.getMessage("lblMoveCardsToTopOfLibraryOrGraveyard"), player.getCardsIn(ZoneType.Library), topN, ZoneType.Graveyard);
            toTop = result.getLeft();
            toGrave = result.getRight();
        } else if (topN.size() == 1) {
            final Card c = topN.getFirst();
            final CardView view = CardView.get(c);

            tempShowCard(c);
            getGui().setCard(view);
            boolean result = InputConfirm.confirm(this, view, localizer.getMessage("lblPutCardsOnTheTopLibraryOrGraveyard", CardTranslation.getTranslatedName(view.getName())),
                    true, List.of("Keep on top", "Put into graveyard"));
            if (result) {
                toTop = topN;
            } else {
                toGrave = topN;
            }
        } else {
            GameEntityViewMap<Card, CardView> gameCacheSurveil = GameEntityView.getMap(topN);
            toGrave = new CardCollection();
            List<CardView> views = getGui().many(localizer.getMessage("lblSelectCardsToBePutIntoTheGraveyard"),
                    localizer.getMessage("lblCardsToPutInTheGraveyard"), -1, gameCacheSurveil.getTrackableKeys(), null);
            gameCacheSurveil.addToList(views, toGrave);
            topN.removeAll(toGrave);
            if (topN.isEmpty()) {
                toTop = null;
            } else if (topN.size() == 1) {
                toTop = topN;
            } else {
                GameEntityViewMap<Card, CardView> cardCacheOrder = GameEntityView.getMap(topN);
                toTop = new CardCollection();
                views = getGui().order(localizer.getMessage("lblArrangeCardsToBePutOnTopOfYourLibrary"),
                        localizer.getMessage("lblTopOfLibrary"), cardCacheOrder.getTrackableKeys(), null);
                cardCacheOrder.addToList(views, toTop);
            }
        }
        endTempShowCards();
        return ImmutablePair.of(toTop, toGrave);
    }

    @Override
    public boolean willPutCardOnTop(final Card c) {
        final CardView view = CardView.get(c);

        tempShowCard(c);
        getGui().setCard(c.getView());

        boolean result = InputConfirm.confirm(this, view, localizer.getMessage("lblPutCardOnTopOrBottomLibrary", CardTranslation.getTranslatedName(view.getName())),
                true, List.of("Keep on top", "Put on the bottom"));

        endTempShowCards();
        return result;
    }

    /** TBLD: the library is the only zone whose order matters, so cards going anywhere else are never put in order (Brett, 2026-12-01). */
    static boolean tbldNoOrderOutsideLibrary(final ZoneType destinationZone, final SpellAbility source) {
        return destinationZone != ZoneType.Library && (source == null || source.getApi() != ApiType.ReorderZone);
    }

    @Override
    public CardCollectionView orderMoveToZoneList(final CardCollectionView cards, final ZoneType destinationZone, final SpellAbility source) {
        if (tbldNoOrderOutsideLibrary(destinationZone, source)) {
            return cards;
        }
        if (source == null || source.getApi() != ApiType.ReorderZone) {
            if (destinationZone == ZoneType.Graveyard) {
                switch (FModel.getPreferences().getPref(FPref.UI_ALLOW_ORDER_GRAVEYARD_WHEN_NEEDED)) {
                    case ForgeConstants.GRAVEYARD_ORDERING_NEVER:
                        // No ordering is ever performed by the player except when done by effect (AF ReorderZone)
                        return cards;
                    case ForgeConstants.GRAVEYARD_ORDERING_OWN_CARDS:
                        // Order only if the relevant cards controlled by the player determine the potential necessity for it
                        if (!getGame().isGraveyardOrdered(player)) {
                            return cards;
                        }
                        break;
                    case ForgeConstants.GRAVEYARD_ORDERING_ALWAYS:
                        // Always order cards, no matter if there is a determined case for it or not
                        break;
                    default:
                        // By default, assume no special ordering necessary (but should not get here unless the preference file is borked)
                        return cards;
                }
            }
        }

        tempShowCards(cards);
        GameEntityViewMap<Card, CardView> gameCacheMove = GameEntityView.getMap(cards);
        List<CardView> choices = gameCacheMove.getTrackableKeys();

        boolean topOfDeck = orderedMoveToTopOfLibrary(destinationZone, source);

        switch (destinationZone) {
            case Library:
                choices = getGui().order(localizer.getMessage("lblChooseOrderCardsPutIntoLibrary"), localizer.getMessage(topOfDeck ? "lblClosestToTop" : "lblClosestToBottom"), choices, null);
                break;
            case Battlefield:
                choices = getGui().order(localizer.getMessage("lblChooseOrderCardsPutOntoBattlefield"), localizer.getMessage("lblPutFirst"), choices, null);
                break;
            case Graveyard:
                choices = getGui().order(localizer.getMessage("lblChooseOrderCardsPutIntoGraveyard"), localizer.getMessage("lblClosestToBottom"), choices, null);
                break;
            case Exile:
                choices = getGui().order(localizer.getMessage("lblChooseOrderCardsPutIntoExile"), localizer.getMessage("lblPutFirst"), choices, null);
                break;
            case PlanarDeck:
                choices = getGui().order(localizer.getMessage("lblChooseOrderCardsPutIntoPlanarDeck"), localizer.getMessage(topOfDeck ? "lblClosestToTop" : "lblClosestToBottom"), choices, null);
                break;
            case SchemeDeck:
                choices = getGui().order(localizer.getMessage("lblChooseOrderCardsPutIntoSchemeDeck"), localizer.getMessage(topOfDeck ? "lblClosestToTop" : "lblClosestToBottom"), choices, null);
                break;
            case AttractionDeck:
            case ContraptionDeck:
                choices = getGui().order(localizer.getMessage("lblChooseOrderCardsPutIntoExtraDeck"), localizer.getMessage(topOfDeck ? "lblClosestToTop" : "lblClosestToBottom"), choices, null);
            case Stack:
                choices = getGui().order(localizer.getMessage("lblChooseOrderCopiesCast"), localizer.getMessage("lblPutFirst"), choices, null);
                break;
            case None: //for when we want to order but don't really want to move the cards
                choices = getGui().order(localizer.getMessage("lblChooseOrderCards"), localizer.getMessage("lblPutFirst"), choices, null);
                break;
            default:
                System.out.println("ZoneType " + destinationZone + " - Not Ordered");
                endTempShowCards();
                return cards;
        }
        endTempShowCards();
        // The card listed first goes nearest the chosen end of the deck, so it must be moved last
        if(destinationZone.isDeck())
            Collections.reverse(choices);
        CardCollection result = new CardCollection();
        gameCacheMove.addToList(choices, result);
        return result;
    }

    @Override
    public CardCollectionView chooseCardsToDiscardFrom(final Player p, final SpellAbility sa,
                                                       final CardCollection valid, final int min, final int max,
                                                       final DelayedReveal delayedReveal) {
        boolean optional = min == 0;

        if (p != player) {
            final boolean selectFromDisplay = useSelectCardsInput(valid, sa);
            if (delayedReveal != null) {
                if (selectFromDisplay) {
                    yieldController.maybeInterruptOnReveal();
                    tempShow(delayedReveal.getCards());
                } else {
                    // the list offers only the valid cards, so a revealed hand is shown first
                    reveal(delayedReveal);
                }
            }
            tempShowCards(valid);
            if (selectFromDisplay) {
                final InputSelectCardsFromList inp = new InputSelectCardsFromList(this, min, max, valid, sa);
                inp.setMessage(discardMessage(sa, valid, min, max));
                inp.setCancelAllowed(optional);
                inp.showAndWait();
                endTempShowCards();
                return new CardCollection(inp.getSelected());
            }
            GameEntityViewMap<Card, CardView> gameCacheDiscard = GameEntityView.getMap(valid);
            List<CardView> views = getGui().many(TbldAsk.range(min, max, valid.size(), "card").replaceFirst("^", "Discard "),
                    localizer.getMessage("lblDiscarded"), min, max, gameCacheDiscard.getTrackableKeys(), null);
            endTempShowCards();
            final CardCollection choices = new CardCollection();
            gameCacheDiscard.addToList(views, choices);
            return choices;
        }

        final InputSelectCardsFromList inp = new InputSelectCardsFromList(this, min, max, valid, sa);
        inp.setMessage(discardMessage(sa, valid, min, max));
        inp.showAndWait();
        return new CardCollection(inp.getSelected());
    }

    private static String discardMessage(final SpellAbility sa, final CardCollection valid, final int min, final int max) {
        final String type = sa == null ? null : sa.getParam("DiscardValid");
        final String noun = type == null ? "card" : TbldAsk.noun(type, true);
        return min == max ? TbldAsk.act("Discard", max, noun, "") : "Discard " + TbldAsk.range(min, max, valid.size(), noun);
    }

    @Override
    public CardCollectionView chooseCardsToDelve(final int genericAmount, final CardCollection grave) {
        if (tapsToPayWhilePaying()) {
            return CardCollection.EMPTY; // paid in the payment prompt (InputPayMana.delve)
        }
        final int cardsInGrave = Math.min(genericAmount, grave.size());
        if (cardsInGrave == 0) {
            return CardCollection.EMPTY;
        }

        final CardCollection toExile = new CardCollection();
        final ImmutableList.Builder<Integer> cntChoice = ImmutableList.builder();
        for (int i = 0; i <= cardsInGrave; i++) {
            cntChoice.add(i);
        }
        final int chosenAmount;
        if (getGui() instanceof ProtocolGuiGame) {
            final Integer picked = getGui().getInteger(localizer.getMessage("lblDelveHowManyCards"), 0, cardsInGrave, 9);
            chosenAmount = picked == null ? 0 : picked;
        } else {
            chosenAmount = getGui().one(localizer.getMessage("lblDelveHowManyCards"), cntChoice.build());
        }

        GameEntityViewMap<Card, CardView> gameCacheGrave = GameEntityView.getMap(grave);
        for (int i = 0; i < chosenAmount; i++) {
            String title = localizer.getMessage("lblExileWhichCard", String.valueOf(i + 1), chosenAmount);
            final CardView nowChosen = getGui().oneOrNone(title, gameCacheGrave.getTrackableKeys());

            if (nowChosen == null || !gameCacheGrave.containsKey(nowChosen)) {
                // User canceled,abort delving.
                toExile.clear();
                break;
            }

            toExile.add(gameCacheGrave.remove(nowChosen));
        }
        return toExile;
    }

    /*
     * (non-Javadoc)
     *
     * @see
     * forge.game.player.PlayerController#chooseCardsToDiscardUnlessType(int,
     * java.lang.String, forge.gui.card.spellability.SpellAbility)
     */
    @Override
    public CardCollectionView chooseCardsToDiscardUnlessType(final int num, final CardCollectionView hand,
                                                             final String[] uTypes, final SpellAbility sa) {
        final InputSelectEntitiesFromList<Card> target = new InputSelectEntitiesFromList<Card>(this, num, num, hand, sa) {
            private static final long serialVersionUID = -5774108410928795591L;

            @Override
            protected boolean hasEnoughTargets() {
                for (final Card c : selected) {
                    if (c.isValid(uTypes, sa.getActivatingPlayer(), sa.getHostCard(), sa)) {
                        return true;
                    }
                }
                return super.hasEnoughTargets();
            }
        };
        int n = 1;
        StringBuilder promptType = new StringBuilder();
        for (String part : uTypes) {
            if (n == 1) {
                promptType.append(part.toLowerCase());
            } else {
                promptType.append(" or ").append(part.toLowerCase());
            }
            n++;
        }
        target.setMessage("Discard " + TbldAsk.count(num, "card") + " or " + TbldAsk.count(1, promptType + " card") + (num > 1 ? " (%d left)" : ""));
        target.showAndWait();
        return new CardCollection(target.getSelected());
    }

    /*
     * (non-Javadoc)
     *
     * @see
     * forge.game.player.PlayerController#chooseManaFromPool(java.util.List)
     */
    @Override
    public Mana chooseManaFromPool(final List<Mana> manaChoices) {
        if (!isFullControl(FullControlFlag.ChooseManaPoolShard))
            return manaChoices.get(0);
        // TODO check if there are any special properties?
        final List<String> options = Lists.newArrayList();
        for (int i = 0; i < manaChoices.size(); i++) {
            final Mana m = manaChoices.get(i);
            options.add(localizer.getMessage("lblNColorManaFromCard", String.valueOf(1 + i), MagicColor.toLongString(m.getColor()), m.getSourceCard().getTranslatedName()));
        }
        final String chosen = getGui().one(localizer.getMessage("lblPayManaFromManaPool"), options);
        final String idx = TextUtil.split(chosen, '.')[0];
        return manaChoices.get(Integer.parseInt(idx) - 1);
    }

    /*
     * (non-Javadoc)
     *
     * @see forge.game.player.PlayerController#chooseSomeType(java.lang.String,
     * java.lang.String, java.util.List, java.util.List, java.lang.String)
     */
    @Override
    public String chooseSomeType(final String kindOfType, final SpellAbility sa, final Collection<String> validTypes, final boolean isOptional) {
        final String chosen = chooseSomeTypeRaw(kindOfType, sa, validTypes, isOptional);
        logChoice(sa, validTypes.size(), "chooseSomeType", chosen);
        return chosen;
    }

    private String chooseSomeTypeRaw(final String kindOfType, final SpellAbility sa, final Collection<String> validTypes, final boolean isOptional) {
        final List<String> types = Lists.newArrayList(validTypes);
        if (kindOfType.equals("Creature")) {
            sortCreatureTypes(types);
        }
        if (isOptional) {
            return getGui().oneOrNone(localizer.getMessage("lblChooseATargetType", kindOfType.toLowerCase()), types);
        }
        return getGui().one(localizer.getMessage("lblChooseATargetType", kindOfType.toLowerCase()), types);
    }

    // sort creature types such that those most prevalent in player's deck are
    // sorted to the top
    private void sortCreatureTypes(List<String> types) {
        // build map of creature types in player's main deck against the
        // occurrences of each
        Map<String, Integer> typesInDeck = Maps.newHashMap();

        for (Card c : player.getAllCards()) {
            // Changeling are all creature types, they are not interesting for
            // counting creature types
            if (c.hasKeyword(Keyword.CHANGELING)) {
                continue;
            }
            // same is true if it somehow has all creature types
            if (c.getType().hasAllCreatureTypes()) {
                continue;
            }
            // ignore cards that does enter the battlefield as clones
            boolean isClone = false;
            for (ReplacementEffect re : c.getReplacementEffects()) {
                if (re.getLayer() == ReplacementLayer.Copy) {
                    isClone = true;
                    break;
                }
            }
            if (isClone) {
                continue;
            }

            for (String type : c.getType().getCreatureTypes()) {
                typesInDeck.merge(type, 1, Integer::sum);
            }
            // also take into account abilities that generate tokens
            for (SpellAbility sa : c.getAllSpellAbilities()) {
                if (sa.getApi() != ApiType.Token) {
                    continue;
                }
                if (sa.hasParam("TokenScript")) {
                    sa.setActivatingPlayer(player);
                    for (String token : sa.getParam("TokenScript").split(",")) {
                        Card protoType = TokenInfo.getProtoType(token, sa, null);
                        for (String type : protoType.getType().getCreatureTypes()) {
                            typesInDeck.merge(type, 1, Integer::sum);
                        }
                    }
                }
            }
            // same for Trigger that does make Tokens
            for (Trigger t : c.getTriggers()) {
                SpellAbility sa = t.ensureAbility();
                if (sa != null) {
                    if (sa.hasParam("TokenScript")) {
                        sa.setActivatingPlayer(player);
                        for (String token : sa.getParam("TokenScript").split(",")) {
                            Card protoType = TokenInfo.getProtoType(token, sa, null);
                            for (String type : protoType.getType().getCreatureTypes()) {
                                typesInDeck.merge(type, 1, Integer::sum);
                            }
                        }
                    }
                }
            }
            // special rule for Fabricate and Servo
            if (c.hasKeyword(Keyword.FABRICATE)) {
                typesInDeck.merge("Servo", 1, Integer::sum);
            }
        }

        // pre sort
        Collections.sort(types);

        // create sorted list from map from least to most frequent
        List<Entry<String, Integer>> sortedList = Lists.newArrayList(typesInDeck.entrySet());
        sortedList.sort(Entry.comparingByValue());

        // loop through sorted list and move each type to the front of the
        // validTypes collection
        for (Entry<String, Integer> entry : sortedList) {
            String type = entry.getKey();
            if (types.remove(type)) { // ensure an invalid type isn't introduced
                types.add(0, type);
            }
        }
    }

    @Override
    public Sticker chooseSticker(List<Sticker> options, Card target, SpellAbility sa, boolean isOptional) {
        String title = localizer.getMessage("lblChooseSticker", CardTranslation.getTranslatedName(target.getName()));
        final List<String> labels = Lists.newArrayList();
        final List<Integer> indices = Lists.newArrayList();
        for (Sticker s : options) {
            labels.add(s.getTickets() == 0 ? s.getDescription()
                    : StringUtils.repeat("{TK}", s.getTickets()) + " - " + s.getDescription());
            indices.add(indices.size());
        }
        FSerializableFunction<Integer, String> display = labels::get;
        Integer chosen;
        if (isOptional) {
            List<Integer> picked = getGui().getChoices(title, 0, 1, indices, null, display);
            chosen = picked.isEmpty() ? null : picked.get(0);
        } else {
            chosen = getGui().one(title, indices, display);
        }
        return chosen == null ? null : options.get(chosen);
    }

    @Override
    public Card chooseCardToKeepStickers(CardCollectionView options) {
        return chooseSingleEntityForEffect(options, null, null,
                localizer.getMessage("lblChooseCardToKeepStickers"), false, null, null);
    }

    @Override
    public int chooseStickerNamePosition(Sticker sticker, Card target) {
        // CR 123.6a
        if (StringUtils.isBlank(target.getName()) || target.stickerWouldFillBlank()) {
            return 0;
        }
        int words = target.getName().split(" ").length;
        final List<Integer> positions = Lists.newArrayList();
        final List<String> names = Lists.newArrayList();
        for (int at = 0; at <= words; at++) {
            positions.add(at);
            names.add(Card.addStickerWord(target.getName(), sticker.getWord(), at));
        }
        FSerializableFunction<Integer, String> display = names::get;
        Integer chosen = getGui().one(localizer.getMessage("lblChooseStickerNamePosition"), positions, display);
        return chosen == null ? 0 : chosen;
    }

    @Override
    public String chooseSector(Card assignee, String ai, List<String> sectors) {
        String prompt;
        if (assignee != null) {
            String creature = assignee.getTranslatedName() + " (" + assignee.getId() + ")";
            prompt = Localizer.getInstance().getMessage("lblAssignSectorCreature", creature);
        } else {
            prompt = Localizer.getInstance().getMessage("lblChooseSectorEffect");
        }
        return getGui().one(prompt, sectors);
    }

    @Override
    public int chooseSprocket(Card assignee, List<Integer> sprockets) {
        String cardName = assignee.getTranslatedName() + " (" + assignee.getId() + ")";
        String prompt = Localizer.getInstance().getMessage("lblAssignSprocket", cardName);
        int crankedNextTurn = (player.getCrankCounter() % 3) + 1;
        getGui().setCard(assignee.getView());
        List<Integer> choices = getGui().getChoices(prompt, 1, 1, sprockets, null, (sprocket) -> {
            //Add some info about each sprocket.
            StringBuilder label = new StringBuilder();
            label.append(sprocket);
            int currentCount = CardLists.count(player.getCardsIn(ZoneType.Battlefield), CardPredicates.isContraptionOnSprocket(sprocket));
            if(currentCount > 0)
                label.append(' ').append(Localizer.getInstance().getMessage("lblAssignSprocketCurrentCount", currentCount));
            if(sprocket == crankedNextTurn)
                label.append(' ').append(Localizer.getInstance().getMessage("lblAssignSprocketNextTurn"));
            return label.toString();
        });
        assert choices.size() == 1;
        return choices.get(0);
    }

    @Override
    public PlanarDice choosePDRollToIgnore(List<PlanarDice> rolls) {
        return getGui().one(Localizer.getInstance().getMessage("lblChooseRollIgnore"), rolls);
    }

    @Override
    public Integer chooseRollToIgnore(List<Integer> rolls) {
        return getGui().one(Localizer.getInstance().getMessage("lblChooseRollIgnore"), rolls);
    }

    @Override
    public List<Integer> chooseDiceToReroll(List<Integer> rolls) {
        return getGui().many(Localizer.getInstance().getMessage("lblChooseDiceToRerollTitle"),
                Localizer.getInstance().getMessage("lblChooseDiceToRerollCaption"),0, rolls.size(), rolls, null);
    }

    @Override
    public Integer chooseRollToModify(List<Integer> rolls) {
        return getGui().oneOrNone(Localizer.getInstance().getMessage("lblChooseRollToModify"), rolls);
    }

    @Override
    public RollDiceEffect.DieRollResult chooseRollToSwap(List<RollDiceEffect.DieRollResult> rolls) {
        return getGui().oneOrNone(Localizer.getInstance().getMessage("lblChooseRollToSwap"), rolls);
    }

    @Override
    public String chooseRollSwapValue(List<String> swapChoices, Integer currentResult, int power, int toughness) {
        return getGui().oneOrNone(Localizer.getInstance().getMessage("lblChooseSwapPT", currentResult, power, toughness), swapChoices);
    }

    @Override
    public Object vote(final SpellAbility sa, final String prompt, final List<Object> options,
                       final ListMultimap<Object, Player> votes, Player forPlayer, boolean optional) {
        if (sa.hasParam("Choices")) {
            return chooseSpellAbilitiesForEffect(Lists.newArrayList(IterableUtil.filter(options, SpellAbility.class)), sa, prompt, 1, null).get(0);
        }
        return chooseSingleEntityForEffect(new FCollection<>(IterableUtil.filter(options, GameEntity.class)), sa, prompt, optional, null);
    }

    /*
     * (non-Javadoc)
     *
     * @see
     * forge.game.player.PlayerController#confirmReplacementEffect(forge.gui.card.
     * replacement.ReplacementEffect, forge.gui.card.spellability.SpellAbility,
     * java.lang.String)
     */
    @Override
    public boolean confirmReplacementEffect(final ReplacementEffect replacementEffect, final SpellAbility effectSA,
                                            GameEntity affected, final String question) {
        if (getGui().isLibgdxPort()) {
            CardView cardView;
            SpellAbilityView spellAbilityView = effectSA == null ? null : effectSA.getView();
            if (spellAbilityView != null) //updated view
                cardView = spellAbilityView.getHostCard();
            else //fallback
                cardView = effectSA == null ? null : effectSA.getCardView();
            return this.getGui().confirm(cardView, question.replaceAll("\n", " "));
        }
        final TbldAsk.Question ask = separatesAbilityText() ? TbldAsk.may(replacementEffect.getDescription(), effectSA) : null;
        if (ask != null) {
            return InputConfirm.confirm(this, replacementEffect.getHostCard().getView(), effectSA, ask.text(), true, ask.buttons());
        }
        return InputConfirm.confirm(this, effectSA, question);
    }

    @Override
    public boolean mulliganKeepHand(final Player mulliganingPlayer, int cardsToReturn) {
        // TODO we should be passing tuckCards into Confirmation Dialog
        while (true) {
            final InputConfirmMulligan inp = new InputConfirmMulligan(this, player, mulliganingPlayer, cardsToReturn);
            inp.showAndWait();
            if (!inp.hasUsedSerumPowder()) {
                return inp.isKeepHand();
            }
            final CardCollectionView hand = player.getCardsIn(ZoneType.Hand);
            final int handSize = hand.size();
            for (final Card c : hand.threadSafeIterable()) {
                getGame().getAction().exile(c, null, null);
            }
            player.drawCards(handSize);
        }
    }

    @Override
    public CardCollectionView tuckCardsViaMulligan(CardCollectionView hand, int cardsToReturn) {
        final InputLondonMulligan inp = new InputLondonMulligan(this, player, cardsToReturn);
        inp.showAndWait();
        return inp.getSelectedCards();
    }

    @Override
    public void declareAttackers(final Player attackingPlayer, final Combat combat) {
        // CombatUtil.canAttack ensures we only get here when the player has a legal attacker, so no auto-pass skips this.
        // TBLD (Brett, 2026-12-16): "Yield all" (pass until end of turn, End Turn) doesn't skip it either: the player is still
        // asked for attackers, and the yield goes on afterwards. Choosing attackers isn't priority.

        // This input should not modify combat object itself, but should return user choice
        final InputAttack inpAttack = new InputAttack(this, attackingPlayer, combat);
        inpAttack.showAndWait();
        // TBLD: TumbleBot took the player over during the input (InputAttack.handOver): it declares now
        if (inpAttack.wasHandedOver() && player.getController() != this) {
            player.getController().declareAttackers(attackingPlayer, combat);
        }
    }

    @Override
    public void declareBlockers(final Player defender, final Combat combat) {
        // This input should not modify combat object itself, but should return user choice
        final InputBlock inpBlock = new InputBlock(this, defender, combat);
        inpBlock.showAndWait();
        // TBLD: TumbleBot took the player over during the input (InputBlock.handOver): it declares now
        if (inpBlock.wasHandedOver() && player.getController() != this) {
            player.getController().declareBlockers(defender, combat);
        }
        getGui().updateAutoPassPrompt();
    }

    private static final ZoneType[] ACTIONABLE_PAYMENT_ZONES = new ZoneType[] {
        ZoneType.Hand, ZoneType.Battlefield, ZoneType.Graveyard, ZoneType.Exile, ZoneType.Command
    };

    /** Cache from {@link AvailableActions#collectActionable}, populated in
     *  {@link #chooseSpellAbilityToPlay} and reused by {@link #getActionableCards}. */
    private Set<CardView> cachedActionableCards;

    /** The actionable cards. Payment mode falls back to the "playable mana ability" predicate;
     *  non-payment reuses {@link #cachedActionableCards}. Actionable cards get strength 1;
     *  {@code emphasized} cards (the AI's auto-tap plan) are raised to strength 2 by adding them
     *  a second time, so the GUI can render them more prominently. Each pref layer is gated independently. */
    public List<CardView> getActionableCards(boolean paymentMode, Iterable<CardView> emphasized) {
        final boolean showActionable = yieldController.getBoolPref(FPref.UI_SHOW_ACTIONABLE_HIGHLIGHTS);
        final boolean showAutoTap = emphasized != null
                && yieldController.getBoolPref(FPref.UI_SHOW_AUTOTAP_PREVIEW);

        if (!showActionable && !showAutoTap) {
            return List.of();
        }

        final Set<CardView> actionable = Sets.newHashSet();
        if (showActionable) {
            if (paymentMode) {
                // Snapshot each zone: the payment prompt refreshes on the EDT while the
                // game thread can remove cards (e.g. Squandered Resources sacrificing a land).
                for (ZoneType zone : ACTIONABLE_PAYMENT_ZONES) {
                    for (Card c : player.getCardsIn(zone).threadSafeIterable()) {
                        if (cardHasPlayableManaAbility(c)) {
                            actionable.add(c.getView());
                        }
                    }
                }
            } else if (cachedActionableCards != null) {
                // Reuse the priority-time scan; recompute if neither APINA nor highlights triggered it.
                actionable.addAll(cachedActionableCards);
            } else {
                actionable.addAll(AvailableActions.collectActionable(getPlayer(), computeAvailableActionsBudgetMs(getPlayer())));
            }
        }

        final List<CardView> weighted = Lists.newArrayList(actionable);
        if (showAutoTap) {
            for (CardView cv : emphasized) {
                // Bring each auto-tap card to strength 2 regardless of the actionable layer.
                if (!actionable.contains(cv)) {
                    weighted.add(cv);
                }
                weighted.add(cv);
            }
        }
        return weighted;
    }

    /** Runs on the EDT while the game thread may be tapping sources, so it must stay read-only.
     *  Card#getAllPossibleAbilities is not: for spells it can run a full checkStaticAbilities
     *  (stack look-ahead in GameActionUtil#getAlternativeCosts), which walks the zone lists and
     *  rewrites layer state. Use the same mana-ability predicate the payment input uses for clicks. */
    /** This player's permanents and emblems with a mana ability they could activate now, by the rules payment uses. */
    public List<CardView> getManaSourceCards() {
        final List<CardView> result = Lists.newArrayList();
        if (!yieldController.getBoolPref(FPref.UI_SHOW_ACTIONABLE_HIGHLIGHTS)) {
            return result;
        }
        for (final ZoneType zone : new ZoneType[] { ZoneType.Battlefield, ZoneType.Command }) {
            for (final Card c : player.getCardsIn(zone).threadSafeIterable()) {
                if (cardHasPlayableManaAbility(c)) {
                    result.add(c.getView());
                }
            }
        }
        return result;
    }

    private boolean cardHasPlayableManaAbility(Card c) {
        return !InputPayMana.getAllManaAbilities(c, player).isEmpty();
    }

    /** Undeclared, legal attacker candidates. */
    public List<CardView> getAttackerCandidates(final Player attackingPlayer, final Combat combat) {
        if (!yieldController.getBoolPref(FPref.UI_SHOW_ACTIONABLE_HIGHLIGHTS)) {
            return List.of();
        }
        final List<CardView> result = Lists.newArrayList();
        for (final Card c : attackingPlayer.getCreaturesInPlay()) {
            if (!CombatUtil.canAttack(c)) continue;
            // Drop already-declared attackers.
            if (combat != null && combat.isAttacking(c)) continue;
            result.add(c.getView());
        }
        return result;
    }

    /** Defenders that could block at least one current attacker. */
    public List<CardView> getBlockerCandidates(final Player defendingPlayer, final Combat combat) {
        if (!yieldController.getBoolPref(FPref.UI_SHOW_ACTIONABLE_HIGHLIGHTS) || combat == null) {
            return List.of();
        }
        final List<CardView> result = Lists.newArrayList();
        final Iterable<Card> attackers = combat.getAttackers();
        for (final Card blocker : defendingPlayer.getCreaturesInPlay()) {
            if (!CombatUtil.canBlock(blocker)) continue;
            // Only highlight if the blocker can block at least one live attacker.
            boolean canBlockSomething = false;
            for (final Card atk : attackers) {
                if (CombatUtil.canBlock(atk, blocker, combat)) {
                    canBlockSomething = true;
                    break;
                }
            }
            if (canBlockSomething) {
                result.add(blocker.getView());
            }
        }
        return result;
    }

    @Override
    public List<SpellAbility> chooseSpellAbilityToPlay() {
        final MagicStack stack = getGame().getStack();

        // TBLD (Brett, 2026-12-16): without "hold priority", casting a spell or activating an ability passes priority once,
        // when that spell or ability is on top of the stack. Something it triggered on top of it is as if hold priority were
        // on (Crackling Cyclops's trigger): no pass. A trigger the player always yields to is passed over, and the pass
        // waits for their spell. Anybody casting or activating anything meanwhile drops the waiting pass.
        if (passAfterPlay >= 0) {
            final SpellAbilityStackInstance top = stack.peek();
            if (isMacroActive() || top == null || stack.getPlayedCount() != passAfterPlay) {
                passAfterPlay = -1;
            } else if (top.isTrigger()) {
                if (!shouldAutoYield(yieldNameKey(top.getSpellAbility().getHostCard().getName(), top.getActivatingPlayer(), top.getSpellAbility().yieldKey()))) {
                    passAfterPlay = -1;
                }
                // a trigger the player always yields to is passed over below (skipsPromptForStackOrPhase)
            } else {
                // nothing was played since, so this is the player's own spell or ability
                passAfterPlay = -1;
                getGui().awaitNextInput();
                return null;
            }
        }

        // Skip when already yielding — yield proceeds regardless of available-actions.
        // shouldAutoYield, not isYieldActive: it clears yields that have run their course, so an expiring one no longer skips the scan
        // Compute the actionable set when APINA / suggestions / highlights need it.
        boolean highlightsEnabled = yieldController.getBoolPref(FPref.UI_SHOW_ACTIONABLE_HIGHLIGHTS);
        if (!yieldController.shouldAutoYield() && (needsAvailableActions() || highlightsEnabled)) {
            long timeoutMs = computeAvailableActionsBudgetMs(getPlayer());
            if (highlightsEnabled) {
                // Highlights need the full set; APINA derives its boolean from the same scan.
                Set<CardView> actionable = AvailableActions.collectActionable(getPlayer(), timeoutMs);
                cachedActionableCards = actionable;
                getPlayer().getView().setHasAvailableActions(!actionable.isEmpty() || manaAbilityCountsAsAction());
            } else {
                // APINA only — early-exit boolean scan is cheaper than a full walk.
                cachedActionableCards = null;
                getPlayer().getView().setHasAvailableActions(manaAbilityCountsAsAction() || AvailableActions.compute(getPlayer(), timeoutMs));
            }
        } else {
            cachedActionableCards = null;
        }

        // yieldJustEndedFlag is read from the EDT (didYieldJustEnd); synchronized writer/reader pair handles visibility.
        // Only a real yield counts here: this tracks when one ends, and skipped phases happen every turn
        boolean autoPassing = mayAutoPass();
        yieldController.noteMayAutoPassResult(autoPassing);
        boolean nowMayAutoPass = autoPassing || skipsPromptForStackOrPhase();

        if (nowMayAutoPass) {
            // A skipped phase has no priority input to record its implicit pass.
            if (macros != null && macros.isRecording()) {
                macros.addRememberedAction(new PassPriorityAction(stack.isEmpty(), getGame().getPhaseHandler().getPhase()));
            }
            // avoid prompting for input if current phase is set to be
            // auto-passed instead posing a short delay if needed to
            // prevent the game jumping ahead too quick
            int delay = 0;
            if (stack.isEmpty()) {
                // make sure to briefly pause at phases you're not set up to skip
                if (!isUiSetToSkipPhase(getGame().getPhaseHandler().getPlayerTurn().getView(),
                        getGame().getPhaseHandler().getPhase())
                        && !yieldController.getBoolPref(FPref.YIELD_SKIP_PHASE_DELAY)) {
                    delay = FControlGamePlayback.phasesDelay;
                }
            } else if (!yieldController.getBoolPref(FPref.YIELD_SKIP_RESOLVE_DELAY)) {
                // pause slightly longer for spells and abilities on the stack resolving
                delay = getGame().getTbldStackPauses().pause(getGame()); // TBLD: longer only the first time in a turn
            }
            if (delay > 0) {
                try {
                    getGame().getTbldDecisionClock().pause(delay);
                } catch (final InterruptedException e) {
                    e.printStackTrace();
                }
            }
            getGui().awaitNextInput();
            return null;
        }
        getGame().getTbldStackPauses().noPause(getGame(), player);
        final UndoManager undo = getGame().getUndoManager();
        undo.setMode(undoModeFromPrefs());      // the host's setting decides, for every player in the game
        if (!isMacroActive()) {
            if (UndoManager.OWN_TURN_ONLY && !getGame().getPhaseHandler().isPlayerTurn(player)) {
                undo.barrier("Opponent's turn");
            } else {
                undo.checkpoint(getGame(), player);      // must come BEFORE the prompt is built
            }
        }
        final InputPassPriority defaultInput = new InputPassPriority(this);
        defaultInput.showAndWait();
        netLog.trace("InputPassPriority returned for player {}, chosenSa={}", player.getName(), defaultInput.getChosenSa());
        if (undo.consumeRequest()) {            // restore on the GAME thread, not the EDT
            undo.undo(getGame());
            return Collections.emptyList();     // mainLoopStep just prompts again
        }
        return defaultInput.getChosenSa();
    }

    /** When this player put a spell or ability on the stack without holding priority, the stack's played count right after it
     *  (-1: no pass waiting); see {@link #chooseSpellAbilityToPlay}. */
    private long passAfterPlay = -1;

    @Override
    public boolean playChosenSpellAbility(final SpellAbility chosenSa) {
        // TBLD (Brett, 2026-12-15): the last activated ability of a permanent that is not a mana ability, for the web client's
        // "Ability" hover button and the highlight in the ability list. Keyed by the card's id and its timestamp, so a card that
        // changed zones starts afresh. Recorded here, where every ability a person chose is played, however they chose it.
        final Card host = chosenSa.getHostCard();
        if (!chosenSa.isManaAbility() && chosenSa.isActivatedAbility() && !chosenSa.isSpell() && !chosenSa.isLandAbility()
                && host != null && host.isInZone(ZoneType.Battlefield)) {
            lastActivated.put(host.getId(), new long[] { host.getGameTimestamp(), chosenSa.getOptionOrigin().getId() });
        }
        // what targeting marks as chosen stays marked until the cost is paid or the cast is cancelled
        keepTargetsMarked = true;
        final int stackSize = getGame().getStack().size();
        try {
            final boolean played = PlaySpellAbility.playSpellAbility(this, player, chosenSa);
            if (played && getGame().getStack().size() > stackSize
                    && !yieldController.getBoolPref(FPref.YIELD_HOLD_PRIORITY)) {
                passAfterPlay = getGame().getStack().getPlayedCount();
            }
            return played;
        } finally {
            keepTargetsMarked = false;
            if (!keptMarks.isEmpty()) {
                keptMarks.clear();
                getGui().setSelection(Selection.NONE);
            }
        }
    }

    @Override
    public CardCollectionView chooseCardsToDiscardToMaximumHandSize(final int nDiscard) {
        final int max = player.getMaxHandSize();

        if (getGui().isLibgdxPort()) {
            tempShowCards(player.getCardsIn(ZoneType.Hand));
            GameEntityViewMap<Card, CardView> gameCacheDiscard = GameEntityView.getMap(player.getCardsIn(ZoneType.Hand));
            List<CardView> views = getGui().many(String.format(localizer.getMessage("lblChooseMinCardToDiscard"), nDiscard),
                    localizer.getMessage("lblDiscarded"), nDiscard, nDiscard, gameCacheDiscard.getTrackableKeys(), null);
            endTempShowCards();
            final CardCollection choices = new CardCollection();
            gameCacheDiscard.addToList(views, choices);
            return choices;
        }

        @SuppressWarnings("serial") final InputSelectCardsFromList inp = new InputSelectCardsFromList(this, nDiscard, nDiscard,
                player.getZone(ZoneType.Hand).getCards()) {
            @Override
            protected boolean allowAwaitNextInput() {
                return true; // prevent Cleanup message getting stuck during
                // opponent's next turn
            }
        };
        final String message = localizer.getMessage("lblCleanupPhase") + "\n"
                + localizer.getMessage("lblSelectCardsToDiscardHandDownMaximum", nDiscard, max);
        inp.setMessage(message);
        inp.setCancelAllowed(false);
        inp.showAndWait();
        return new CardCollection(inp.getSelected());
    }

    @Override
    public CardCollectionView chooseCardsToRevealFromHand(int min, int max, final CardCollectionView valid) {
        max = Math.min(max, valid.size());
        min = Math.min(min, max);
        final InputSelectCardsFromList inp = new InputSelectCardsFromList(this, min, max, valid);
        inp.setMessage(localizer.getMessage("lblChooseWhichCardstoReveal"));
        inp.showAndWait();
        return new CardCollection(inp.getSelected());
    }

    @Override
    public boolean payCombatCost(final Card c, final Cost cost, final SpellAbility sa, final String prompt) {
        if (cost.isOnlyManaCost() && cost.getTotalMana().isZero() && isFullControl(FullControlFlag.NoFreeCombatCostHandling)) {
            return true;
        }
        return PlaySpellAbility.payCostDuringAbilityResolve(this, player, cost, sa, prompt);
    }

    @Override
    public List<SpellAbility> chooseSaToActivateFromOpeningHand(final List<SpellAbility> usableFromOpeningHand) {
        final CardCollection srcCards = new CardCollection();
        for (final SpellAbility sa : usableFromOpeningHand) {
            srcCards.add(sa.getHostCard());
        }
        final List<SpellAbility> result = Lists.newArrayList();
        if (srcCards.isEmpty()) {
            return result;
        }
        GameEntityViewMap<Card, CardView> gameCacheOpenHand = GameEntityView.getMap(srcCards);

        final List<CardView> chosen = getGui().many(localizer.getMessage("lblChooseCardsActivateOpeningHandandOrder"),
                localizer.getMessage("lblActivateFirst"), -1, CardView.getCollection(srcCards), null);
        for (final CardView view : chosen) {
            if (!gameCacheOpenHand.containsKey(view)) {
                continue;
            }
            final Card c = gameCacheOpenHand.get(view);
            for (final SpellAbility sa : usableFromOpeningHand) {
                if (sa.getHostCard() == c) {
                    result.add(sa);
                    break;
                }
            }
        }
        return result;
    }

    @Override
    public PlayerZone chooseStartingHand(List<PlayerZone> zones) {
        // Create new zone objects in the UI temporarily.
        // Spawn a new input dialog, it works by selecting a card in the zone you want and clicking OK
        // The card will then extract the PlayerZone via the card that is chosen and return it to this function
        // Which will then return the PlayerZone to the caller
        player.updateZoneForView(player.getZone(ZoneType.Hand));
        final InputChooseStartingHand inp = new InputChooseStartingHand(this, player);
        inp.showAndWait();
        return inp.getSelectedHand();
    }

    @Override
    public boolean chooseBinary(final SpellAbility sa, final String question, final BinaryChoiceType kindOfChoice,
                                final Boolean defaultVal) {
        final List<String> labels;
        switch (kindOfChoice) {
            case HeadsOrTails:
                labels = ImmutableList.of(localizer.getMessage("lblHeads"), localizer.getMessage("lblTails"));
                break;
            case TapOrUntap:
                labels = ImmutableList.of(StringUtils.capitalize(localizer.getMessage("lblTap")),
                        localizer.getMessage("lblUntap"));
                break;
            case OddsOrEvens:
                labels = ImmutableList.of(localizer.getMessage("lblOdds"), localizer.getMessage("lblEvens"));
                break;
            case UntapOrLeaveTapped:
                labels = ImmutableList.of(localizer.getMessage("lblUntap"), localizer.getMessage("lblLeaveTapped"));
                break;
            case PlayOrDraw:
                labels = ImmutableList.of(localizer.getMessage("lblPlay"), localizer.getMessage("lblDraw"));
                break;
            case LeftOrRight:
                labels = ImmutableList.of(localizer.getMessage("lblLeft"), localizer.getMessage("lblRight"));
                break;
            case AddOrRemove:
                labels = ImmutableList.of(localizer.getMessage("lblAddCounter"), localizer.getMessage("lblRemoveCounter"));
                break;
            case IncreaseOrDecrease:
                labels = ImmutableList.of(localizer.getMessage("lblIncrease"), localizer.getMessage("lblDecrease"));
                break;
            default:
                labels = ImmutableList.copyOf(kindOfChoice.toString().split("Or"));
        }

        if (Boolean.FALSE.equals(defaultVal) && labels.size() == 2) {
            // TBLD (Brett, 2026-12-12): the browser highlights the first button, so the default choice (Untap, for a tapped
            // permanent) goes first and the answer is turned back
            final boolean second = InputConfirm.confirm(this, sa, question, true, ImmutableList.of(labels.get(1), labels.get(0)));
            recordConfirm(sa, !second);
            return !second;
        }
        final boolean result = InputConfirm.confirm(this, sa, question, defaultVal == null || defaultVal, labels);
        recordConfirm(sa, result);
        return result;
    }

    @Override
    public boolean chooseFlipResult(final SpellAbility sa, final Player flipper, final boolean call) {
        final List<String> labelsSrc = call ? List.of(localizer.getMessage("lblHeads"), localizer.getMessage("lblTails"))
                : List.of(localizer.getMessage("lblWinTheFlip"), localizer.getMessage("lblLoseTheFlip"));
        return getGui().one(sa.getHostCard().getDisplayName() + " - " + localizer.getMessage("lblChooseAResult"), labelsSrc).equals(labelsSrc.get(0));
    }

    @Override
    public Pair<SpellAbilityStackInstance, GameObject> chooseTarget(final SpellAbility saSpellskite,
                                                                    final List<Pair<SpellAbilityStackInstance, GameObject>> allTargets) {
        if (allTargets.size() < 2) {
            return Iterables.getFirst(allTargets, null);
        }

        final List<Pair<SpellAbilityStackInstance, GameObject>> chosen = getGui()
                .getChoices(saSpellskite.getHostCard().getDisplayName(), 1, 1, allTargets, null, targ -> targ.getRight().toString() + " - " + targ.getLeft().getStackDescription());
        return Iterables.getFirst(chosen, null);
    }

    @Override
    public void notifyOfValue(final SpellAbility sa, final GameObject realtedTarget, final String value) {
        getGame().getUndoManager().barrier("Information revealed");
        yieldController.maybeInterruptOnReveal();
        final String message = MessageUtil.formatNotificationMessage(sa, player, realtedTarget, value);
        if (sa != null && sa.isManaAbility()) {
            getGame().fireEvent(new GameEventAddLog(GameLogEntryType.LAND, message));
        } else if (getGui() instanceof ProtocolGuiGame) {
            // The browser client: a choice somebody made ("Unbridled Growth picked {W}") goes in the game log, not a popup
            // (Brett, 2026-12-11). When every player is told, the identical line is logged once.
            final List<GameLogEntry> logged = getGame().getGameLog().getLogEntries(null);
            if (logged.isEmpty() || !message.equals(logged.get(0).message())) {
                getGame().fireEvent(new GameEventAddLog(GameLogEntryType.LAND, message));
            }
        } else if (sa != null && sa.getHostCard() != null && getGui().isLibgdxPort()) {
            CardView cardView;
            IPaperCard iPaperCard = sa.getHostCard().getPaperCard();
            if (iPaperCard != null)
                cardView = CardView.getCardForUi(iPaperCard);
            else
                cardView = sa.getHostCard().getView();
            getGui().confirm(cardView, message, true, ImmutableList.of(localizer.getMessage("lblOK")));
        } else {
            getGui().message(message, sa == null || sa.getHostCard() == null ? "" : CardView.get(sa.getHostCard()).toString());
        }
    }

    /*
     * (non-Javadoc)
     *
     * @see forge.game.player.PlayerController#chooseModeForAbility(forge.gui.card.
     * spellability.SpellAbility, java.util.List, int, int)
     */
    @Override
    public List<AbilitySub> chooseModeForAbility(final SpellAbility sa, List<AbilitySub> possible, final int min, final int num,
                                                 boolean allowRepeat) {
        if (!allowRepeat && min == num && num == possible.size()) {
            return possible;
        }
        boolean trackerFrozen = getGame().getTracker().isFrozen();
        if (trackerFrozen) {
            // The view tracker needs to be unfrozen to update the SpellAbilityViews at this point, or it may crash
            getGame().getTracker().unfreeze();
        }
        Map<SpellAbilityView, AbilitySub> spellViewCache = SpellAbilityView.getMap(possible);
        if (trackerFrozen) {
            getGame().getTracker().freeze(); // refreeze if the tracker was frozen prior to this update
        }
        final String modeTitle = localizer.getMessage("lblPlayerActivatedCardChooseMode", sa.getActivatingPlayer().toString(), sa.getHostCard().getTranslatedName());
        final List<String> choiceDescriptions = Lists.newArrayList();
        final Map<String, AbilitySub> modesByDescription = Maps.newLinkedHashMap();
        for (final AbilitySub sub : spellViewCache.values()) {
            final String description = sub.toUnsuppressedString();
            choiceDescriptions.add(description);
            modesByDescription.put(description, sub);
        }
        final List<String> remembered = macros().consumeRememberedModeChoice(choiceDescriptions, min, num, allowRepeat);
        if (remembered != null) {
            final List<AbilitySub> chosen = Lists.newArrayListWithCapacity(remembered.size());
            for (final String description : remembered) {
                chosen.add(modesByDescription.get(description));
            }
            return chosen;
        }
        final List<AbilitySub> chosen = Lists.newArrayListWithCapacity(num);
        final boolean atOnce = separatesAbilityText() && !allowRepeat && !sa.hasParam("Pawprint");
        if (atOnce) {
            // A spell or ability that this player is casting or activating can still be taken back
            final boolean cancels = min > 0 && !sa.isTrigger() && player.equals(sa.getActivatingPlayer());
            chosen.addAll(chooseOptions(sa.getHostCard(), TbldAsk.modesTitle(sa.getHostCard(), min, num, possible.size()), min, num, spellViewCache, cancels));
            if (cancels && chosen.isEmpty()) {
                return null;
            }
        }
        int chosenPawprint = 0;
        for (int i = 0; i < num && !atOnce; i++) {
            if (sa.hasParam("Pawprint")) {
                final int tmpPaw = chosenPawprint;
                spellViewCache.values().removeIf(ab -> Integer.parseInt(ab.getParam("Pawprint")) > num - tmpPaw);
            }
            final List<SpellAbilityView> choices = Lists.newArrayList(spellViewCache.keySet());

            SpellAbilityView a;
            if (i < min) {
                a = getGui().one(separatesAbilityText() ? sa.getHostCard().getTranslatedName() + ": choose a mode (" + (i + 1) + " of " + num + ")" : modeTitle, choices);
            } else {
                a = getGui().oneOrNone(modeTitle, choices);
            }
            if (a == null) {
                break;
            }

            AbilitySub sp = spellViewCache.get(a);
            if (!allowRepeat) {
                spellViewCache.remove(a);
            }
            if (sp.hasParam("Pawprint")) {
                chosenPawprint += AbilityUtils.calculateAmount(sp.getHostCard(), sp.getParam("Pawprint"), sp);
            }
            chosen.add(sp);
        }
        final List<String> chosenDescriptions = Lists.newArrayListWithCapacity(chosen.size());
        for (final AbilitySub sub : chosen) {
            chosenDescriptions.add(sub.toUnsuppressedString());
        }
        macros().addRememberedAction(new ModeChoiceAction(chosenDescriptions));
        return chosen;
    }

    @Override
    public ColorSet chooseColors(final String message, final SpellAbility sa, final int min, final int max, ColorSet options) {
        final ColorSet chosen = chooseColorsRaw(message, sa, min, max, options);
        logChoice(sa, options.countColors(), "chooseColors", chosen);
        return chosen;
    }

    private ColorSet chooseColorsRaw(final String message, final SpellAbility sa, final int min, final int max, ColorSet options) {
        return ColorSet.fromEnums(getGui().getChoices(message, min, max, Lists.newArrayList(options.getOrderedColors())));
    }

    @Override
    public byte chooseColor(final String message, final SpellAbility sa, final ColorSet colors) {
        final byte chosen = chooseColorRaw(message, sa, colors);
        logChoice(sa, colors.countColors(), "chooseColor", chosen);
        return chosen;
    }

    private byte chooseColorRaw(final String message, final SpellAbility sa, final ColorSet colors) {
        final int cntColors = colors.countColors();
        switch (cntColors) {
            case 0:
                return 0;
            case 1:
                return colors.getColor();
            default:
                return chooseColorCommon(message, sa == null ? null : sa.getHostCard(), colors, false);
        }
    }

    @Override
    public byte chooseColorAllowColorless(final String message, final Card c, final ColorSet colors) {
        final int cntColors = 1 + colors.countColors();
        switch (cntColors) {
            case 1:
                return 0;
            default:
                return chooseColorCommon(message, c, colors, true);
        }
    }

    private volatile int presetManaCard = -1;
    private volatile byte presetManaColor;

    /** The colour a player picked on a permanent's mana symbol: answers that permanent's colour question without asking. */
    public void presetManaChoice(final int cardId, final byte color) {
        presetManaColor = color;
        presetManaCard = cardId;
    }

    private byte chooseColorCommon(final String message, final Card c, final ColorSet colors,
                                   final boolean withColorless) {
        if (c != null && presetManaCard == c.getId() && presetManaColor != 0 && colors.hasAnyColor(presetManaColor)) {
            final byte picked = presetManaColor;
            presetManaColor = 0;
            presetManaCard = -1;
            return picked;
        }
        List<MagicColor.Color> choices = Lists.newArrayList(colors.getOrderedColors());
        if (withColorless && !colors.isColorless()) {
            choices.add(MagicColor.Color.COLORLESS);
        }
        final Byte remembered = macros().consumeRememberedColorChoice(choices);
        if (remembered != null) {
            return remembered;
        }
        final byte result;
        if (choices.size() > 2) {
            result = getGui().one(message, choices).getColorMask();
        } else {
            final int idxChosen = InputConfirm.confirm(this, CardView.get(c), message, true, choices.stream().map(MagicColor.Color::getTranslatedName).collect(Collectors.toList()))
                    ? 0 : 1;
            result = choices.get(idxChosen).getColorMask();
        }

        macros().addRememberedAction(new ColorChoiceAction(result));
        return result;
    }

    @Override
    public ICardFace chooseSingleCardFace(final SpellAbility sa, final String message, final Predicate<ICardFace> cpp,
                                          final String name) {
        FModel.getMagicDb().ensureAllCardsLoaded();
        List<CardFaceView> choices = FModel.getMagicDb().getCommonCards().streamAllFaces()
                .filter(cpp)
                .map(CardFaceView::new)
                .sorted()
                .collect(Collectors.toList());
        if (choices.isEmpty())
            return null;
        CardFaceView cardFaceView = getGui().one(message, choices);
        return StaticData.instance().getCommonCards().getFaceByName(cardFaceView.getName());
    }

    @Override
    public ICardFace chooseSingleCardFace(SpellAbility sa, List<ICardFace> faces, String message) {
        Map<CardFaceView, ICardFace> mapped = faces.stream().collect(Collectors.toMap(CardFaceView::new, Function.identity(), (a, b) -> a, TreeMap::new));
        if (mapped.isEmpty())
            return null;
        CardFaceView chosen = getGui().one(message, Lists.newArrayList(mapped.keySet()));
        return mapped.get(chosen);
    }

    @Override
    public CounterType chooseCounterType(final List<CounterType> options, final SpellAbility sa, final String prompt, Map<String, Object> params) {
        final CounterType chosen = chooseCounterTypeRaw(options, sa, prompt, params);
        logChoice(sa, options.size(), "chooseCounterType", chosen);
        return chosen;
    }

    private CounterType chooseCounterTypeRaw(final List<CounterType> options, final SpellAbility sa, final String prompt,
                                         Map<String, Object> params) {
        if (options.size() <= 1) {
            return Iterables.getFirst(options, null);
        }
        return getGui().one(prompt, options);
    }

    @Override
    public CardState chooseSingleCardState(SpellAbility sa, List<CardState> states, String message, Map<String, Object> params) {
        if (states.size() <= 1) {
            return Iterables.getFirst(states, null);
        }
        Map<CardStateView, CardState> cache = CardView.getStateMap(states);
        CardStateView chosen = getGui().one(message, Lists.newArrayList(cache.keySet()));
        return cache.get(chosen);
    }

    @Override
    public String chooseKeywordForPump(final List<String> options, final SpellAbility sa, final String prompt, final Card tgtCard) {
        final String chosen = chooseKeywordForPumpRaw(options, sa, prompt, tgtCard);
        logChoice(sa, options.size(), "chooseKeywordForPump", chosen);
        return chosen;
    }

    private String chooseKeywordForPumpRaw(final List<String> options, final SpellAbility sa, final String prompt, final Card tgtCard) {
        if (options.size() <= 1) {
            return Iterables.getFirst(options, null);
        }
        return getGui().one(prompt, options);
    }

    @Override
    public boolean confirmPayment(final CostPart costPart, final String question, SpellAbility sa) {
        if (getGui().isLibgdxPort()) {
            CardView cardView = sa.getCardView();
            try {
                //for cards like Sword-Point Diplomacy and others that uses imprinted as container for their ability
                if (cardView != null && cardView.getImprintedCards().size() == 1)
                    cardView = CardView.getCardForUi(ImageUtil.getPaperCardFromImageKey(cardView.getImprintedCards().get(0).getCurrentState().getTrackableImageKey()));
                else if (sa.getTargets() != null && sa.getTargets().isTargetingAnyCard() && sa.getTargets().size() == 1)
                    cardView = CardView.get(sa.getTargetCard());
                else if (cardView.getZone() == null || cardView.getZone().isHidden()) {
                    if (!cardView.hasAlternateState()) //don't override if it has alternatestate since it maybe showing alternate view
                        cardView = CardView.getCardForUi(ImageUtil.getPaperCardFromImageKey(cardView.getCurrentState().getTrackableImageKey()));
                }
            } catch (Exception e) {
                //prevent NPE when overriding the cardView, the getPaperCardFromImageKey can return null making the GUI freeze, reset the view if error happens
                cardView = sa.getCardView();
            }
            return getGui().confirm(cardView, question.replaceAll("\n", " "));
        }
        final boolean result = InputConfirm.confirm(this, sa, question);
        if (result) {
            macros().addRememberedAction(new PayCostAction(sa.getCardView()));
        }
        return result;
    }

    // Mutated from game thread on replacement prompts; cleared from Netty thread via YieldUpdate.ClearAbilityOrders.
    private final Map<String, List<Integer>> orderedReplacementLookup = Maps.newConcurrentMap();
    private final Set<String> rememberedReplacementKeys = Sets.newConcurrentHashSet();

    @Override
    public ReplacementEffect chooseSingleReplacementEffect(final List<ReplacementEffect> possibleReplacers) {
        final ReplacementEffect first = possibleReplacers.get(0);
        if (possibleReplacers.size() == 1) {
            return first;
        }
        String firstStr = first.toString();
        if (possibleReplacers.stream().allMatch(re -> re == first || re.toString().equals(firstStr))) {
            // return first option without prompting if all options are the same
            return first;
        }

        final String replacementLookupKey = describeReplacementOrder(possibleReplacers);
        List<Integer> savedOrder = orderedReplacementLookup.get(replacementLookupKey);
        if (savedOrder != null && !isValidReplacementOrder(savedOrder, possibleReplacers.size())) {
            orderedReplacementLookup.remove(replacementLookupKey);
            rememberedReplacementKeys.remove(replacementLookupKey);
            savedOrder = null;
        }
        if (savedOrder != null) {
            if (rememberedReplacementKeys.contains(replacementLookupKey)) {
                return possibleReplacers.get(savedOrder.get(0));
            }
            if (savedOrder.size() == 1) {
                orderedReplacementLookup.remove(replacementLookupKey);
                savedOrder = null;
            }
        }

        final Map<Integer, ReplacementEffect> replacementViewCache = Maps.uniqueIndex(possibleReplacers, ReplacementEffect::getId);

        final List<ReplacementEffectView> sourceREVs = Lists.newArrayList();
        final List<ReplacementEffectView> orderedREVs = Lists.newArrayList();
        if (savedOrder != null) {
            for (final int index : savedOrder) {
                orderedREVs.add(possibleReplacers.get(index).getView());
            }
            for (int i = 0; i < possibleReplacers.size(); i++) {
                if (!savedOrder.contains(i)) {
                    sourceREVs.add(possibleReplacers.get(i).getView());
                }
            }
        } else {
            for (final ReplacementEffect replacementEffect : possibleReplacers) {
                sourceREVs.add(replacementEffect.getView());
            }
        }

        final boolean reordering = savedOrder != null;
        final IGuiGame.OrderResult<ReplacementEffectView> orderResult = getGui().order(
                localizer.getMessage(reordering ? "lblReorderReplacementEffects" : "lblSelectOrderForReplacementEffects"),
                localizer.getMessage("lblApplyFirst"), 0, possibleReplacers.size() - 1,
                sourceREVs, orderedREVs, null, false, true);

        final List<ReplacementEffectView> chosen = orderResult == null ? null : orderResult.ordered();
        if (chosen == null || chosen.isEmpty()) {
            return possibleReplacers.get(0);
        }

        final List<ReplacementEffect> orderedREs = Lists.newArrayListWithCapacity(chosen.size());
        for (final ReplacementEffectView replacementEffectView : chosen) {
            final ReplacementEffect replacementEffect = replacementViewCache.get(replacementEffectView.getId());
            if (replacementEffect == null) {
                return possibleReplacers.get(0);
            }
            orderedREs.add(replacementEffect);
        }

        rememberReplacementOrders(possibleReplacers, orderedREs, orderResult.rememberDecision());
        return orderedREs.get(0);
    }

    private void rememberReplacementOrders(final List<ReplacementEffect> availableReplacements,
                                           final List<ReplacementEffect> orderedReplacements,
                                           final boolean rememberDecision) {
        if (!rememberDecision && orderedReplacements.size() == 1) {
            final String replacementLookupKey = describeReplacementOrder(availableReplacements);
            orderedReplacementLookup.remove(replacementLookupKey);
            rememberedReplacementKeys.remove(replacementLookupKey);
            return;
        }

        final List<ReplacementEffect> remainingAvailable = Lists.newArrayList(availableReplacements);
        for (int offset = 0; offset < orderedReplacements.size(); offset++) {
            final String suffixKey = describeReplacementOrder(remainingAvailable);
            final List<Integer> suffixOrder = Lists.newArrayListWithCapacity(remainingAvailable.size());
            for (int i = offset; i < orderedReplacements.size(); i++) {
                suffixOrder.add(remainingAvailable.indexOf(orderedReplacements.get(i)));
            }

            orderedReplacementLookup.put(suffixKey, suffixOrder);
            if (rememberDecision) {
                rememberedReplacementKeys.add(suffixKey);
            } else {
                rememberedReplacementKeys.remove(suffixKey);
            }
            remainingAvailable.remove(orderedReplacements.get(offset));
        }
    }

    private boolean isValidReplacementOrder(final List<Integer> savedOrder, final int size) {
        return !savedOrder.isEmpty() && savedOrder.size() <= size
                && Sets.newHashSet(savedOrder).size() == savedOrder.size()
                && savedOrder.stream().allMatch(i -> i >= 0 && i < size);
    }

    private String describeReplacementOrder(final List<ReplacementEffect> replacementEffects) {
        final char delim = (char) 5;
        return replacementEffects.stream()
                .map(ReplacementEffect::toString)
                .collect(Collectors.joining(String.valueOf(delim)));
    }

    @Override
    public StaticAbility chooseSingleStaticAbility(final List<StaticAbility> possibleStatics) {
        final StaticAbility first = possibleStatics.get(0);
        boolean isCostReduction = first.getMode().contains(StaticAbilityMode.ReduceCost);
        // return first option without prompting if all options are the same, or if they don't care about ordering costs
        if (possibleStatics.size() == 1 || (isCostReduction && !isFullControl(FullControlFlag.ChooseCostOrder))) {
            return first;
        }
        String prompt = Localizer.getInstance().getMessage(isCostReduction ? "lblChooseCostReduction" : "lblChooseAbilityToPlay");
        if (!GuiBase.isNetPlay(getGui())) //non network game don't need serialization
            return getGui().one(prompt, possibleStatics);
        StaticAbilityView stv = getGui().one(prompt, possibleStatics.stream().map(StaticAbility::getView).collect(Collectors.toList()));
        return possibleStatics.stream().filter(st -> st.getId() == stv.getId()).findAny().orElse(first);
    }

    @Override
    public String chooseProtectionType(final SpellAbility sa, final List<String> choices) {
        final String chosen = chooseProtectionTypeRaw(sa, choices);
        logChoice(sa, choices.size(), "chooseProtectionType", chosen);
        return chosen;
    }

    private String chooseProtectionTypeRaw(final SpellAbility sa, final List<String> choices) {
        return getGui().one(Localizer.getInstance().getMessage("lblChooseAProtection"), choices);
    }

    @Override
    public boolean payCostToPreventEffect(final Cost cost, final SpellAbility sa, final boolean alreadyPaid, final FCollectionView<Player> allPayers) {
        // if it's paid by the AI already the human can pay, but it won't change anything
        String prompt = null;
        if (sa.isKeyword(Keyword.ECHO)) {
            prompt = Localizer.getInstance().getMessage("lblPayEcho");
        } else if (sa.isKeyword(Keyword.CUMULATIVE_UPKEEP)) {
            prompt = "Cumulative upkeep for " + sa.getHostCard();
        }
        return PlaySpellAbility.payCostDuringAbilityResolve(this, player, cost, sa, prompt);
    }

    @Override
    public boolean payCostDuringRoll(final Cost cost, final SpellAbility sa) {
        // if it's paid by the AI already the human can pay, but it won't change anything
        return PlaySpellAbility.payCostDuringAbilityResolve(this, player, cost, sa, null);
    }

    // Mutated from game thread on order prompt; cleared from Netty thread via YieldUpdate.ClearAbilityOrders.
    private final Map<String, List<Integer>> orderedSALookup = Maps.newConcurrentMap();
    private final Set<String> rememberedKeys = Sets.newConcurrentHashSet();

    @Override
    public List<SpellAbility> orderSimultaneousSa(List<SpellAbility> activePlayerSAs) {
        if (activePlayerSAs.size() < 2)
            return activePlayerSAs;
        // TBLD: "Auto stack abilities": this player doesn't want to choose, so they go on the stack as they triggered
        if (yieldController.getBoolPref(FPref.YIELD_AUTO_STACK_ABILITIES)) {
            return activePlayerSAs;
        }
        boolean needPrompt = !activePlayerSAs.get(0).isTrigger();

        final String firstStr = activePlayerSAs.get(0).toString();
        final String firstLookup = trimStackContext(firstStr);
        final StringBuilder saLookupKey = new StringBuilder(firstLookup);

        final char delim = (char) 5;
        for (int i = 1; i < activePlayerSAs.size(); i++) {
            final SpellAbility currentSa = activePlayerSAs.get(i);
            final String saStr = currentSa.toString();
            final String saLookup = trimStackContext(saStr);

            if (currentSa.isTrigger()) {
                needPrompt |= currentSa.getTrigger().hasParam("OrderDuplicates");
            } else if (currentSa.usesTargeting()) {
                needPrompt = true;
            }
            if (!needPrompt && !saStr.equals(firstStr)) {
                needPrompt = true;
            }

            saLookupKey.append(delim).append(saLookup);
        }
        if (!needPrompt) {
            return activePlayerSAs;
        }

        final String saLookupKeyString = saLookupKey.toString();
        List<Integer> savedOrder = orderedSALookup.get(saLookupKeyString);
        if (savedOrder != null && savedOrder.size() != activePlayerSAs.size()) {
            orderedSALookup.remove(saLookupKeyString);
            rememberedKeys.remove(saLookupKeyString);
            savedOrder = null;
        }

        final List<String> availableOrderDescriptions = describeAbilityOrder(activePlayerSAs);
        final List<String> rememberedOrder = macros().consumeRememberedAbilityOrder(availableOrderDescriptions);
        if (rememberedOrder != null) {
            return orderSpellAbilitiesByDescription(activePlayerSAs, rememberedOrder);
        }

        if (savedOrder != null && rememberedKeys.contains(saLookupKeyString)) {
            final List<SpellAbility> orderedSAs = Lists.newArrayListWithCapacity(savedOrder.size());
            for (final int index : savedOrder) {
                orderedSAs.add(activePlayerSAs.get(index));
            }
            return orderedSAs;
        }

        final Map<SpellAbilityView, SpellAbility> spellViewCache = SpellAbilityView.getMap(activePlayerSAs);
        final List<SpellAbilityView> orderedSAVs = Lists.newArrayList();
        if (savedOrder != null) {
            for (final int index : savedOrder) {
                orderedSAVs.add(activePlayerSAs.get(index).getView());
            }
        } else {
            for (final SpellAbility spellAbility : activePlayerSAs) {
                orderedSAVs.add(spellAbility.getView());
            }
        }

        final IGuiGame.OrderResult<SpellAbilityView> orderResult;
        if (savedOrder != null) {
            orderResult = getGui().order(localizer.getMessage("lblReorderSimultaneousAbilities"),
                    localizer.getMessage("lblResolveFirst"), 0, 0,
                    Lists.newArrayList(), orderedSAVs, null, false, true);
        } else {
            orderResult = getGui().order(localizer.getMessage("lblSelectOrderForSimultaneousAbilities"),
                    localizer.getMessage("lblResolveFirst"), 0, 0,
                    orderedSAVs, Lists.newArrayList(), null, false, true);
        }
        final List<SpellAbilityView> chosen = orderResult.ordered();
        if (chosen == null) {
            return activePlayerSAs;
        }
        final List<SpellAbility> orderedSAs = Lists.newArrayList();
        for (final SpellAbilityView spellAbilityView : chosen) {
            orderedSAs.add(spellViewCache.get(spellAbilityView));
        }

        final List<Integer> newOrder = Lists.newArrayListWithCapacity(activePlayerSAs.size());
        for (final SpellAbility sa : orderedSAs) {
            newOrder.add(activePlayerSAs.indexOf(sa));
        }
        orderedSALookup.put(saLookupKeyString, newOrder);
        if (orderResult.rememberDecision()) {
            rememberedKeys.add(saLookupKeyString);
        } else {
            rememberedKeys.remove(saLookupKeyString);
        }
        macros().addRememberedAction(new StackOrderAction(describeAbilityOrder(orderedSAs)));
        return orderedSAs;
    }

    private String trimStackContext(final String description) {
        final int idxAdditionalInfo = description.indexOf(" [");
        return idxAdditionalInfo > 0 ? description.substring(0, idxAdditionalInfo) : description;
    }

    private List<String> describeAbilityOrder(final List<SpellAbility> abilities) {
        final List<String> descriptions = Lists.newArrayListWithCapacity(abilities.size());
        for (final SpellAbility ability : abilities) {
            descriptions.add(trimStackContext(ability.toString()));
        }
        return descriptions;
    }

    private List<SpellAbility> orderSpellAbilitiesByDescription(final List<SpellAbility> abilities,
                                                               final List<String> orderedDescriptions) {
        final List<SpellAbility> available = Lists.newArrayList(abilities);
        final List<SpellAbility> ordered = Lists.newArrayListWithCapacity(abilities.size());
        for (final String description : orderedDescriptions) {
            for (final SpellAbility ability : available) {
                if (trimStackContext(ability.toString()).equals(description)) {
                    ordered.add(ability);
                    available.remove(ability);
                    break;
                }
            }
        }
        return ordered;
    }

    @Override
    public void orderAndPlaySimultaneousSa(final List<SpellAbility> activePlayerSAs) {
        List<SpellAbility> orderedSAs = orderSimultaneousSa(activePlayerSAs);
        for (int i = orderedSAs.size() - 1; i >= 0; i--) {
            final SpellAbility next = orderedSAs.get(i);
            if (playedByTeammate(next)) {
                continue;
            }
            if (next.isTrigger() && !next.isCopied()) {
                PlaySpellAbility.playSpellAbility(this, player, next);
            } else {
                if (next.isCopied()) {
                    if (next.isSpell()) {
                        // copied spell always add to stack
                        if (!next.getHostCard().isInZone(ZoneType.Stack)) {
                            next.setHostCard(player.getGame().getAction().moveToStack(next.getHostCard(), next));
                        } else {
                            player.getGame().getStackZone().add(next.getHostCard());
                        }
                    }
                    // TODO check if static abilities needs to be run for things affecting the copy?
                    if (next.isMayChooseNewTargets()) {
                        next.setupNewTargets(player);
                    }
                }
                player.getGame().getStack().add(next);
            }
        }
    }

    @Override
    public boolean playTrigger(final Card host, final WrappedAbility wrapperAbility, final boolean isMandatory) {
        return PlaySpellAbility.playSpellAbilityNoStack(this, player, wrapperAbility, false);
    }

    @Override
    public boolean playSaFromPlayEffect(final SpellAbility tgtSA) {
        return PlaySpellAbility.playSpellAbility(this, player, tgtSA);
    }

    @Override
    public boolean chooseTargetsFor(final SpellAbility currentAbility) {
        final boolean result = chooseTargetsForStep(currentAbility);
        // what was chosen stays marked while later targeting steps follow, and goes away after the last one or a failure;
        // for a spell being cast it stays up through paying the cost instead (see playChosenSpellAbility)
        if (result && keepTargetsMarked && !TargetingProgress.hasLaterTargetingStep(currentAbility)) {
            final List<TrackableObject> marks = new ArrayList<>(TargetingProgress.chosenTargets(currentAbility));
            // a targeted spell is a Card target on the Stack, so its stack entry has to be marked separately
            for (final Card c : currentAbility.getTargets().getTargetCards()) {
                if (!c.isInZone(ZoneType.Stack)) { continue; }
                for (final SpellAbilityStackInstance si : getGame().getStack()) {
                    final SpellAbility onStack = si.getSpellAbility();
                    if (onStack.isSpell() && c.equals(onStack.getHostCard()) && !marks.contains(si.getView())) {
                        marks.add(si.getView());
                        break;
                    }
                }
            }
            keptMarks.addAll(marks);
            // the targeting input cleared its marks when it stopped, before they were kept
            getGui().setSelection(Selection.ofChosen(keptMarks));
        }
        return result;
    }

    /** True while a spell is being cast: what targeting marks as chosen then stays marked until its cost is paid. */
    private boolean keepTargetsMarked;
    private final List<TrackableObject> keptMarks = new ArrayList<>();

    public List<TrackableObject> getKeptMarks() {
        return keptMarks;
    }

    private boolean chooseTargetsForStep(final SpellAbility currentAbility) {
        final TargetSelection select = new TargetSelection(this, currentAbility);
        boolean canFilterMustTarget = true;

        // Can't filter MustTarget if any parent ability is also targeting
        SpellAbility checkSA = currentAbility.getParent();
        while (checkSA != null) {
            if (checkSA.usesTargeting()) {
                canFilterMustTarget = false;
                break;
            }
            checkSA = checkSA.getParent();
        }
        // Can't filter MustTarget is any SubAbility is also targeting
        checkSA = currentAbility.getSubAbility();
        while (checkSA != null) {
            if (checkSA.usesTargeting()) {
                canFilterMustTarget = false;
                break;
            }
            checkSA = checkSA.getSubAbility();
        }

        boolean result = select.chooseTargets(null, null, null, false, canFilterMustTarget);

        final Iterable<GameEntity> targets = currentAbility.getTargets().getTargetEntities();
        final int size = Iterables.size(targets);
        int amount = currentAbility.getStillToDivide();

        // assign divided as you choose values
        if (result && size > 0 && amount > 0) {
            if (currentAbility.hasParam("DividedUpTo")) {
                amount = chooseNumber(currentAbility, localizer.getMessage("lblHowMany"), size, amount);
            }
            if (size == 1) {
                currentAbility.addDividedAllocation(Iterables.get(targets, 0), amount);
            } else if (size == amount) {
                for (GameEntity e : targets) {
                    currentAbility.addDividedAllocation(e, 1);
                }
            } else if (amount == 0) {
                for (GameEntity e : targets) {
                    currentAbility.addDividedAllocation(e, 0);
                }
            } else if (size > amount) {
                return false;
            } else {
                String label = "lblDamage";
                if (currentAbility.getApi() == ApiType.PreventDamage) {
                    label = "lblShield";
                } else if (currentAbility.getApi() == ApiType.PutCounter) {
                    label = "lblCounters";
                }
                label = localizer.getMessage(label).toLowerCase();
                final CardView vSource = CardView.get(currentAbility.getHostCard());
                final Map<Object, Integer> vTargets = new HashMap<>(size);
                for (GameEntity e : targets) {
                    vTargets.put(GameEntityView.get(e), amount);
                }
                final Map<Object, Integer> vResult = getGui().assignGenericAmount(vSource, vTargets, amount, true, label);
                for (GameEntity e : targets) {
                    currentAbility.addDividedAllocation(e, vResult.get(GameEntityView.get(e)));
                }
                if (currentAbility.getStillToDivide() > 0) {
                    return false;
                }
            }
        }

        return result;
    }

    /*
     * (non-Javadoc)
     *
     * @see
     * forge.game.player.PlayerController#chooseTargets(forge.gui.card.spellability.
     * SpellAbility, forge.gui.card.spellability.SpellAbilityStackInstance)
     */
    @Override
    public TargetChoices chooseNewTargetsFor(final SpellAbility ability, Predicate<GameObject> filter, boolean optional) {
        final SpellAbility sa = ability.isWrapper() ? ((WrappedAbility) ability).getWrappedAbility() : ability;
        if (!sa.usesTargeting()) {
            return null;
        }
        final TargetChoices oldTarget = sa.getTargets();
        final TargetSelection select = new TargetSelection(this, sa);
        sa.clearTargets();
        choosingNewTargets = true;
        try {
            if (select.chooseTargets(oldTarget.size(), sa.isDividedAsYouChoose() ? Lists.newArrayList(oldTarget.getDividedValues()) : null, filter, optional, false)) {
                return sa.getTargets();
            } else {
                sa.setTargets(oldTarget);
                // Return old target, since we had to reset them above
                return null;
            }
        } finally {
            choosingNewTargets = false;
        }
    }

    /** TBLD: set while new targets are chosen for something that already has some (a copy, a redirect). */
    private boolean choosingNewTargets;

    /**
     * TBLD (Brett, 2026-12-29): the label of the button that backs out of choosing targets: "Cancel" only for something the
     * player is casting or activating.
     */
    public String backOutLabel(final SpellAbility sa) {
        if (choosingNewTargets) {
            return "Keep targets";
        }
        return localizer.getMessage(sa != null && sa.isTrigger() ? "lblDecline" : "lblCancel");
    }

    @Override
    public boolean chooseCardsPile(final SpellAbility sa, final CardCollectionView pile1, final CardCollectionView pile2, final String faceUp) {
        final boolean chosen = chooseCardsPileRaw(sa, pile1, pile2, faceUp);
        logChoice(sa, -1, "chooseCardsPile", chosen);
        return chosen;
    }

    private boolean chooseCardsPileRaw(final SpellAbility sa, final CardCollectionView pile1,
                                   final CardCollectionView pile2, final String faceUp) {
        // TBLD: the piles are offered as two options naming their cards, so every client (the browser too) shows them; a
        // face-down pile (FaceDown$ One: pile 1, True: both) names only how many cards it has
        final String p1 = pileLabel(1, pile1, !faceUp.equals("False"));
        final String p2 = pileLabel(2, pile2, faceUp.equals("True"));
        final String chosen = getGui().one(localizer.getMessage("lblChooseaPile"), ImmutableList.of(p1, p2));
        return !p2.equals(chosen);
    }

    private static String pileLabel(final int n, final CardCollectionView pile, final boolean faceDown) {
        final StringBuilder sb = new StringBuilder("Pile ").append(n).append(" (").append(pile.size())
                .append(pile.size() == 1 ? " card" : " cards").append(faceDown ? ", face down)" : ")");
        if (!faceDown && !pile.isEmpty()) {
            sb.append(": ").append(pile.stream().map(Card::getName).collect(Collectors.joining(", ")));
        }
        return sb.toString();
    }

    @Override
    public void revealAnte(final String message, final Multimap<Player, PaperCard> removedAnteCards) {
        for (final Player p : removedAnteCards.keySet()) {
            getGui().reveal(localizer.getMessage("lblActionFromPlayerDeck", message, Lang.getInstance().getPossessedObject(MessageUtil.mayBeYou(player, p), "")),
                    ImmutableList.copyOf(removedAnteCards.get(p)));
        }
    }

    @Override
    public void revealAISkipCards(final String message, final Map<Player, Map<DeckSection, List<? extends PaperCard>>> unplayable) {
        if (getGui().isLibgdxPort()) {
            //restore old functionality for mobile version since list of card names can't be zoomed to display the cards
            for (Player p : unplayable.keySet()) {
                final Map<DeckSection, List<? extends PaperCard>> removedUnplayableCards = unplayable.get(p);
                final List<PaperCard> labels = new ArrayList<>();
                for (final DeckSection s : new TreeSet<>(removedUnplayableCards.keySet())) {
                    if (DeckSection.Sideboard.equals(s))
                        continue;
                    labels.addAll(removedUnplayableCards.get(s));
                }
                if (!labels.isEmpty())
                    getGui().reveal(localizer.getMessage("lblActionFromPlayerDeck", message, Lang.getInstance().getPossessedObject(MessageUtil.mayBeYou(player, p), "")),
                            ImmutableList.copyOf(labels));
            }
            return;
        }
        for (Player p : unplayable.keySet()) {
            final Map<DeckSection, List<? extends PaperCard>> removedUnplayableCards = unplayable.get(p);
            final List<Object> labels = new ArrayList<>();
            for (final DeckSection s : new TreeSet<>(removedUnplayableCards.keySet())) {
                labels.add("=== " + s.getLocalizedName() + " ===");
                labels.addAll(removedUnplayableCards.get(s));
            }
            getGui().reveal(localizer.getMessage("lblActionFromPlayerDeck", message, Lang.getInstance().getPossessedObject(MessageUtil.mayBeYou(player, p), "")),
                    ImmutableList.copyOf(labels));
        }
    }

    @Override
    public void revealUnsupported(final Map<Player, List<PaperCard>> unsupported) {
        for (final Player p : unsupported.keySet()) {
            List<PaperCard> removed = unsupported.get(p);
            if (removed == null || removed.isEmpty())
                continue;
            getGui().getChoices(localizer.getMessage("lblActionFromPlayerDeck", localizer.getMessage("lblRemoved"), Lang.getInstance().getPossessedObject(MessageUtil.mayBeYou(player, p), "")), -1, -1, ImmutableList.copyOf(removed));
        }
    }

    @Override
    public List<PaperCard> chooseCardsYouWonToAddToDeck(final List<PaperCard> losses) {
        return getGui().many(localizer.getMessage("lblSelectCardstoAddtoYourDeck"), localizer.getMessage("lblAddTheseToMyDeck"), 0, losses.size(), losses, null);
    }

    @Override
    public boolean payManaCost(final ManaCost toPay, final CostPartMana costPartMana, final SpellAbility sa,
                               final String prompt, ManaConversionMatrix matrix, final boolean effect) {
        return PlaySpellAbility.payManaCost(this, toPay, costPartMana, sa, player, prompt, matrix, effect);
    }

    @Override
    public boolean applyManaToCost(ManaCostBeingPaid toPay, SpellAbility ability, String prompt, ManaConversionMatrix matrix, boolean effect) {
        InputPayMana inpPayment = new InputPayManaOfCostPayment(this, toPay, ability, player, matrix, effect);
        inpPayment.setMessagePrefix(prompt);
        inpPayment.showAndWait();
        return inpPayment.isPaid();
    }

    @Override
    public CardCollectionView chooseCardsForCost(CardCollectionView optionList, SpellAbility sa, CostPartWithList cpl, int amount, boolean isOptional, String prompt) {
        InputSelectCardsFromList inp = new InputSelectCardsFromList(this, amount, amount, optionList, sa);
        inp.setMessage(prompt);
        inp.setCancelAllowed(isOptional);

        inp.showAndWaitForCost(true);

        if(inp.hasCancelled() || inp.getSelected().size() != amount)
            return null;

        return new CardCollection(inp.getSelected());
    }

    @Override
    public CostDecisionMakerBase getCostDecisionMaker(Player player, SpellAbility ability, boolean effect, String prompt) {
        return new HumanCostDecision(this, player, ability, effect, prompt);
    }

    @Override
    public Map<Card, ManaCostShard> chooseCardsForConvokeOrImprovise(final SpellAbility sa, final ManaCost manaCost,
                                                                     final CardCollectionView untappedCards, boolean artifacts, boolean creatures, Integer maxReduction) {
        if (maxReduction == null && artifacts != creatures && tapsToPayWhilePaying()) {
            return new HashMap<>(); // paid in the payment prompt (InputPayMana.tapToPay)
        }
        final InputSelectCardsForConvokeOrImprovise inp = new InputSelectCardsForConvokeOrImprovise(this, player,
                sa, manaCost, untappedCards, artifacts, creatures, maxReduction);
        inp.showAndWait();
        return inp.getConvokeMap();
    }

    @Override
    public String chooseCardName(final SpellAbility sa, final Predicate<ICardFace> cpp, final String valid,
                                 final String message) {
        while (true) {
            final ICardFace cardFace = chooseSingleCardFace(sa, message, cpp, sa.getHostCard().getName());
            if (cardFace == null)
                return "";
            final PaperCard cp = FModel.getMagicDb().getCommonCards().getCard(cardFace.getName());
            // the Card instance for test needs a game to be tested
            final Card instanceForPlayer = Card.fromPaperCard(cp, player);
            CardUtil.turnToRightFace(cardFace.getName(), instanceForPlayer);
            // TODO need the valid check be done against the CardFace?
            if (instanceForPlayer.isValid(valid.split(","), sa.getHostCard().getController(), sa.getHostCard(), sa)) {
                // it need to return name for card face
                return cardFace.getName();
            }
        }
    }

    @Override
    public Card chooseSingleCardForZoneChange(final ZoneType destination, final List<ZoneType> origin,
                                              final SpellAbility sa, final CardCollection fetchList, final DelayedReveal delayedReveal,
                                              final String selectPrompt, final boolean isOptional, final Player decider) {
        return chooseSingleEntityForEffect(fetchList, delayedReveal, sa, selectPrompt, isOptional, decider, null);
    }

    public List<Card> chooseCardsForZoneChange(final ZoneType destination, final List<ZoneType> origin,
                                               final SpellAbility sa, final CardCollection fetchList, final int min, final int max, final DelayedReveal delayedReveal,
                                               final String selectPrompt, final Player decider) {
        return chooseEntitiesForEffect(fetchList, min, max, delayedReveal, sa, selectPrompt, decider, null);
    }

    @Override
    public boolean isGuiPlayer() {
        return lobbyPlayer == GamePlayerUtil.getGuiPlayer();
    }

    public void updateAchievements() {
        AchievementCollection.updateAll(this);
    }

    private static UndoManager.Mode undoModeFromPrefs() {
        final String v = FModel.getPreferences().getPref(FPref.UI_UNDO_MODE);
        if (ForgeConstants.UNDO_MODE_OFF.equals(v)) { return UndoManager.Mode.OFF; }
        if (ForgeConstants.UNDO_MODE_SINGLE.equals(v)) { return UndoManager.Mode.SINGLE_STEP; }
        return UndoManager.Mode.FREE;
    }

    public boolean canUndoLastAction() {
        if (getGame().getPhaseHandler().getPriorityPlayer() != player) return false;
        return getGame().getUndoManager().canUndo(player) && inputQueue.getInput() instanceof InputPassPriority;
    }

    @Override
    public void undoLastAction() {
        tryUndoLastAction();
    }

    /** Asks the game thread to rewind to the previous priority prompt; the actual restore happens in chooseSpellAbilityToPlay. */
    public boolean tryUndoLastAction() {
        if (!canUndoLastAction()) return false;
        if (!(inputQueue.getInput() instanceof InputPassPriority inp)) return false;
        getGame().getUndoManager().requestUndo();
        inp.restartPrompt();
        return true;
    }

    @Override
    public void selectButtonOk() {
        inputProxy.selectButtonOK();
    }

    @Override
    public void selectButtonCancel() {
        if (macros().isReplaying()) {
            macros().cancelPlayback();
            return;
        }
        final Input input = inputQueue.getInput();
        if (input instanceof InputConfirm || input instanceof InputPayMana) {
            recordConfirm((CardView) null, false);
        }
        inputProxy.selectButtonCancel();
    }

    @Override
    public void useMana(final byte mana) {
        if (inputQueue.getInput() instanceof InputPayMana ipm) {
            ipm.useManaFromPool(mana);
        }
    }

    @Override
    public void selectPlayer(final PlayerView playerView, final ITriggerEvent triggerEvent) {
        // TODO Also record input type and wait for that input to be present before sending select player
        macros().addRememberedAction(new SelectPlayerAction(playerView));

        inputProxy.selectPlayer(playerView, triggerEvent);
    }

    @Override
    public boolean selectCard(final CardView cardView, final List<CardView> otherCardViewsToSelect,
                              final ITriggerEvent triggerEvent) {
        final boolean selected = inputProxy.selectCard(cardView, otherCardViewsToSelect, triggerEvent);
        if (selected) {
            macros().addRememberedAction(new SelectCardAction(cardView));
        }
        return selected;
    }

    @Override
    public void selectStackItem(final StackItemView item) {
        // stack entries can be picked by the stack-only input, and by the normal targeting input when a spell
        // may target a spell or a permanent (Chaoslace and the like)
        final Input current = inputProxy.getInput();
        if (item == null
                || !(current instanceof InputSelectStackItems || current instanceof InputSelectTargets)) {
            return;
        }
        // a stack entry was picked while stack targets are chosen; it is identified by its stack instance, and the
        // input takes it as that instance's ability
        for (final SpellAbilityStackInstance si : getGame().getStack()) {
            if (si.getId() == item.getId()) {
                inputProxy.selectAbility(si.getSpellAbility());
                return;
            }
        }
    }

    @Override
    public void selectAbility(final SpellAbilityView sa) {
        if (spellViewCache == null || spellViewCache.isEmpty()) {
            return;
        }
        if (inputProxy.selectAbility(spellViewCache.get(sa))) {
            macros().addRememberedAction(new ActivateAbilityAction(sa.getHostCard(), sa.getDescription()));
        }
    }

    @Override
    public void alphaStrike() {
        inputProxy.alphaStrike();
    }

    // Dev Mode cheat functions
    private boolean canPlayUnlimitedLands;

    @Override
    public boolean canPlayUnlimitedLands() {
        return canPlayUnlimitedLands;
    }

    /** Sends a change made outside the game's loop, such as an undo or a cheat, which would otherwise wait in the forwarder's buffer for the next action. */
    private void sendToRemoteClients() {
        if (getGui().isNetGame()) {
            inputQueue.updateObservers();
        }
    }

    private IDevModeCheats cheats;

    @Override
    public IDevModeCheats cheat() {
        if (cheats == null) {
            cheats = new DevModeCheats();
            // TODO: In Network game, inform other players that this player is cheating
        }
        return cheats;
    }

    public boolean hasCheated() {
        return cheats != null;
    }

    /** Short label: Name (Color P/T) for creatures, just Name for non-creatures. */
    private static String tokenLabel(final CardRules rules) {
        final ICardFace face = rules.getMainPart();
        if (face.getPower() == null) {
            return rules.getName();
        }
        final StringBuilder sb = new StringBuilder(rules.getName()).append(" (");
        final ColorSet color = face.getColor();
        if (color != null && !color.isColorless()) {
            sb.append(color.name()).append(' ');
        }
        sb.append(face.getPower()).append('/').append(face.getToughness()).append(')');
        return sb.toString();
    }

    /** Full key including oracle text, used for deduplication. */
    private static String tokenKey(final CardRules rules) {
        final String label = tokenLabel(rules);
        final String oracle = rules.getMainPart().getOracleText();
        if (oracle == null || oracle.isEmpty()) {
            return label;
        }
        return label + "|" + oracle;
    }

    public class DevModeCheats implements IDevModeCheats {
        private CardFaceView lastAdded;
        private ZoneType lastAddedZone;
        private Player lastAddedPlayer;
        private SpellAbility lastAddedSA;
        private boolean lastTrigs;
        private boolean lastSummoningSickness;
        private boolean lastTopOfTheLibrary;

        private DevModeCheats() {
        }

        private void invokeThenSend(final Runnable change) {
            getGame().getAction().invoke(() -> {
                change.run();
                sendToRemoteClients();
            });
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#setCanPlayUnlimitedLands(boolean)
         */
        @Override
        public void setCanPlayUnlimitedLands(final boolean canPlayUnlimitedLands0) {
            canPlayUnlimitedLands = canPlayUnlimitedLands0;
            getGame().fireEvent(new GameEventPlayerStatsChanged(player));
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#setViewAllCards(boolean)
         */
        @Override
        public void setViewAllCards(final boolean canViewAll) {
            mayLookAtAllCards = canViewAll;
            for (final Player p : getGame().getPlayers()) {
                getGui().updateCards(CardView.getCollection(p.getAllCards()));
            }
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#generateMana()
         */
        @Override
        public void generateMana() {
            final Player pPriority = getGame().getPhaseHandler().getPriorityPlayer();
            if (pPriority == null) {
                getGui().message(localizer.getMessage("lblNoPlayerHasPriorityCannotAddedManaToPool"));
                return;
            }

            final Card dummy = new Card(-777777, getGame());
            dummy.setOwner(pPriority);
            final Map<String, String> produced = Maps.newHashMap();
            produced.put("Produced", "W W W W W W W U U U U U U U B B B B B B B G G G G G G G R R R R R R R 7");
            final AbilityManaPart abMana = new AbilityManaPart(dummy, produced);
            invokeThenSend(() -> abMana.produceMana(null));
        }

        private GameState createGameStateObject() {
            return new GameState();
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#dumpGameState()
         */
        @Override
        public void dumpGameState() {
            final GameState state = createGameStateObject();
            try {
                state.initFromGame(getGame());
                final File f = GuiBase.getInterface().getSaveFile(new File(ForgeConstants.USER_GAMES_DIR, "state.txt"));
                if (f != null
                        && (!f.exists() || getGui().showConfirmDialog(localizer.getMessage("lblOverwriteExistFileConfirm"), localizer.getMessage("lblFileExists")))) {
                    try (BufferedWriter bw = new BufferedWriter(new FileWriter(f))) {
                        bw.write(state.toString());
                    }
                }
            } catch (final Exception e) {
                String err = e.getClass().getName();
                if (e.getMessage() != null) {
                    err += ": " + e.getMessage();
                }
                getGui().showErrorDialog(err);
                e.printStackTrace();
            }
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#setupGameState()
         */
        @Override
        public void setupGameState() {
            final File gamesDir = new File(ForgeConstants.USER_GAMES_DIR);
            if (!gamesDir.exists()) {
                // if the directory does not exist, try to create it
                gamesDir.mkdir();
            }

            final String filename = GuiBase.getInterface().showFileDialog(localizer.getMessage("lblSelectGameStateFile"),
                    ForgeConstants.USER_GAMES_DIR);
            if (filename == null) {
                return;
            }

            final GameState state = createGameStateObject();
            try {
                final FileInputStream fstream = new FileInputStream(filename);
                state.parse(fstream);
                fstream.close();
            } catch (final FileNotFoundException fnfe) {
                SOptionPane.showErrorDialog(localizer.getMessage("lblFileNotFound") + ": " + filename);
                return;
            } catch (final Exception e) {
                SOptionPane.showErrorDialog(localizer.getMessage("lblErrorLoadingBattleSetupFile"));
                return;
            }

            final Player pPriority = getGame().getPhaseHandler().getPriorityPlayer();
            if (pPriority == null) {
                getGui().message(localizer.getMessage("lblNoPlayerPriorityGameStateCannotBeSetup"));
                return;
            }
            state.applyToGame(getGame());
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#tutorForCard()
         */
        @Override
        public void tutorForCard() {
            final Player pPriority = getGame().getPhaseHandler().getPriorityPlayer();
            if (pPriority == null) {
                getGui().message(localizer.getMessage("lblNoPlayerPriorityDeckCantBeTutoredFrom"));
                return;
            }

            final CardCollection lib = (CardCollection) pPriority.getCardsIn(ZoneType.Library);
            final List<ZoneType> origin = Lists.newArrayList();
            origin.add(ZoneType.Library);
            final SpellAbility sa = new SpellAbility.EmptySa(new Card(-1, getGame()));
            final Card card = chooseSingleCardForZoneChange(ZoneType.Hand, origin, sa, lib, null, localizer.getMessage("lblChooseaCard"), true,
                    pPriority);
            if (card == null) {
                return;
            }

            invokeThenSend(() -> getGame().getAction().moveToHand(card, null));
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#addCountersToPermanent()
         */
        @Override
        public void addCountersToPermanent() {
            modifyCountersOnPermanent(false);
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#removeCountersToPermanent()
         */
        @Override
        public void removeCountersFromPermanent() {
            modifyCountersOnPermanent(true);
        }

        public void modifyCountersOnPermanent(boolean subtract) {
            final String titleMsg = subtract ? localizer.getMessage("lblRemoveCountersFromWhichCard") : localizer.getMessage("lblAddCountersToWhichCard");

            GameEntityViewMap<Card, CardView> gameCacheCounters = GameEntityView.getMap(getGame().getCardsIn(ZoneType.Battlefield));

            final CardView cv = getGui().oneOrNone(titleMsg, gameCacheCounters.getTrackableKeys());
            if (cv == null || !gameCacheCounters.containsKey(cv)) {
                return;
            }
            final Card card = gameCacheCounters.get(cv);

            final List<CounterType> counters = subtract ? ImmutableList.copyOf(card.getCounters().elementSet())
                    : CounterType.getValues();

            final CounterType counter = getGui().oneOrNone(localizer.getMessage("lblWhichTypeofCounter"), counters);
            if (counter == null) {
                return;
            }

            final Integer count = getGui().getInteger(localizer.getMessage("lblHowManyCounters"), 1, Integer.MAX_VALUE, 10);
            if (count == null) {
                return;
            }

            if (subtract) {
                card.subtractCounter(counter, count, null);
            } else {
                card.addCounterInternal(counter, count, card.getController(), false, null, null);
            }
            sendToRemoteClients();
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#tapPermanents()
         */
        @Override
        public void tapPermanents() {
            invokeThenSend(() -> {
                final CardCollectionView untapped = CardLists.filter(getGame().getCardsIn(ZoneType.Battlefield),
                        CardPredicates.UNTAPPED);
                final InputSelectCardsFromList inp = new InputSelectCardsFromList(PlayerControllerHuman.this, 0,
                        Integer.MAX_VALUE, untapped);
                inp.setCancelAllowed(true);
                inp.setMessage(localizer.getMessage("lblChoosePermanentstoTap"));
                inp.showAndWait();
                if (!inp.hasCancelled()) {
                    CardCollection tapped = new CardCollection();
                    for (final Card c : inp.getSelected()) {
                        if (c.tap(null, null)) tapped.add(c);
                    }
                    if (!tapped.isEmpty()) {
                        final Map<AbilityKey, Object> runParams = AbilityKey.newMap();
                        runParams.put(AbilityKey.Cards, tapped);
                        getGame().getTriggerHandler().runTrigger(TriggerType.TapAll, runParams, false);
                    }
                }
            });
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#untapPermanents()
         */
        @Override
        public void untapPermanents() {
            invokeThenSend(() -> {
                final CardCollectionView tapped = CardLists.filter(getGame().getCardsIn(ZoneType.Battlefield),
                        CardPredicates.TAPPED);
                final InputSelectCardsFromList inp = new InputSelectCardsFromList(PlayerControllerHuman.this, 0,
                        Integer.MAX_VALUE, tapped);
                inp.setCancelAllowed(true);
                inp.setMessage(localizer.getMessage("lblChoosePermanentstoUntap"));
                inp.showAndWait();
                if (!inp.hasCancelled()) {
                    CardCollection untapped = new CardCollection();
                    for (final Card c : inp.getSelected()) {
                        if (c.untap()) untapped.add(c);
                    }
                    if (!untapped.isEmpty()) {
                        final Map<AbilityKey, Object> runParams = AbilityKey.newMap();
                        final Map<Player, CardCollection> map = Maps.newHashMap();
                        map.put(getPlayer(), untapped);
                        runParams.put(AbilityKey.Map, map);
                        getGame().getTriggerHandler().runTrigger(TriggerType.UntapAll, runParams, false);
                    }
                }
            });
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#setPlayerLife()
         */
        @Override
        public void setPlayerLife() {
            GameEntityViewMap<Player, PlayerView> gameCachePlayer = GameEntityView.getMap(getGame().getPlayers());

            final PlayerView pv = getGui().oneOrNone(localizer.getMessage("lblSetLifeforWhichPlayer"), gameCachePlayer.getTrackableKeys());
            if (pv == null || !gameCachePlayer.containsKey(pv)) {
                return;
            }
            final Player player = gameCachePlayer.get(pv);

            final Integer life = getGui().getInteger(localizer.getMessage("lblSetLifetoWhat"), 0, Integer.MAX_VALUE, false);
            if (life == null) {
                return;
            }

            player.setLife(life, null);
            sendToRemoteClients();
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#winGame()
         */
        @Override
        public void winGame() {
            final Input input = inputQueue.getInput();
            if (!(input instanceof InputPassPriority priorityInput)) {
                getGui().message(localizer.getMessage("lblYouMustHavePrioritytoUseThisFeature"), localizer.getMessage("lblWinGame"));
                return;
            }

            // set life of all other players to 0
            final LobbyPlayer guiPlayer = getLobbyPlayer();
            final FCollectionView<Player> players = getGame().getPlayers();
            for (final Player player : players) {
                if (player.getLobbyPlayer() != guiPlayer) {
                    player.setLife(0, null);
                }
            }

            // pass priority so that causes gui player to win
            priorityInput.passPriority();
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#addCardToHand()
         */
        @Override
        public void addCardToHand() {
            addCardToZone(ZoneType.Hand, false, false);
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#addCardToBattlefield()
         */
        @Override
        public void addCardToBattlefield() {
            addCardToZone(ZoneType.Battlefield, false, true);
        }

        @Override
        public void addTokenToBattlefield() {
            String message = localizer.getMessage("lblPutTokenInWhichPlayerBattlefield");
            GameEntityViewMap<Player, PlayerView> gameCachePlayer = GameEntityView.getMap(getGame().getPlayers());
            PlayerView pv = getGui().oneOrNone(message, gameCachePlayer.getTrackableKeys());
            if (pv == null || !gameCachePlayer.containsKey(pv)) {
                return;
            }
            final Player p = gameCachePlayer.get(pv);

            final TokenDb tokenDb = FModel.getMagicDb().getAllTokens();
            // Use rulesByName — the comprehensive, edition-agnostic token list
            final Map<String, CardRules> uniqueTokens = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            final Map<CardRules, String> scriptNames = new IdentityHashMap<>();
            for (final Map.Entry<String, CardRules> entry : tokenDb.getRules().entrySet()) {
                final CardRules rules = entry.getValue();
                if (rules.getType().isDungeon()) {
                    continue;
                }
                if (uniqueTokens.putIfAbsent(tokenKey(rules), rules) == null) {
                    scriptNames.put(rules, entry.getKey());
                }
            }
            final List<CardRules> choices = new ArrayList<>(uniqueTokens.values());

            // Only generic tokens (name ends with " Token") can have ambiguous labels;
            // named tokens (e.g. "Marit Lage") are unique by definition
            final Map<String, Integer> labelCounts = new HashMap<>();
            for (final CardRules rules : choices) {
                if (rules.getName().endsWith(" Token")) {
                    labelCounts.merge(tokenLabel(rules), 1, Integer::sum);
                }
            }
            final FSerializableFunction<CardRules, String> displayFn = r -> {
                final String label = tokenLabel(r);
                if (labelCounts.getOrDefault(label, 1) <= 1) {
                    return label;
                }
                // Ambiguous — append oracle text to disambiguate
                final String oracle = r.getMainPart().getOracleText();
                if (oracle == null || oracle.isEmpty()) {
                    return label;
                }
                return label + " — " + oracle.replace("\\n", ", ");
            };

            final List<CardRules> selection = getGui().getChoices(
                    localizer.getMessage("lblNameTheToken"), 0, 1, choices, null, displayFn);
            final CardRules chosen = selection.isEmpty() ? null : selection.get(0);
            if (chosen == null) {
                return;
            }

            final Integer q = getGui().getInteger(localizer.getMessage("lblHowMany"), 1, 99, 10);
            final int qty = q != null ? q : 1;
            final PaperToken paperToken = tokenDb.getToken(scriptNames.get(chosen));

            invokeThenSend(() -> {
                boolean summoningSickness = true;
                for (int i = 0; i < qty; i++) {
                    final Card token = CardFactory.getCard(paperToken, p, getGame());
                    token.setGameTimestamp(getGame().getNextTimestamp());
                    if (i == 0 && token.isCreature() && !token.hasKeyword(Keyword.HASTE)) {
                        summoningSickness = getGui().confirm(token.getView(),
                                localizer.getMessage("lblCardShouldBeSummoningSicknessConfirm", token.getTranslatedName()));
                    }
                    getGame().getAction().moveTo(ZoneType.Battlefield, token, null, AbilityKey.newMap());
                    if (token.isCreature()) {
                        token.setSickness(summoningSickness);
                    }
                }
            });
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#addCardToLibrary()
         */
        @Override
        public void addCardToLibrary() {
            addCardToZone(ZoneType.Library, false, false);
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#addCardToGraveyard()
         */
        @Override
        public void addCardToGraveyard() {
            addCardToZone(ZoneType.Graveyard, false, false);
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#addCardToExile()
         */
        @Override
        public void addCardToExile() {
            addCardToZone(ZoneType.Exile, false, false);
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#addCardToExile()
         */
        @Override
        public void castASpell() {
            addCardToZone(ZoneType.Battlefield, false, false);
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#repeatLastAddition()
         */
        @Override
        public void repeatLastAddition() {
            if (lastAdded == null) {
                return;
            }
            addCardToZone(null, true, lastTrigs);
        }

        private void addCardToZone(ZoneType zone, final boolean repeatLast, final boolean noTriggers) {
            final ZoneType targetZone = repeatLast ? lastAddedZone : zone;
            String message;
            if (targetZone != ZoneType.Battlefield) {
                message = localizer.getMessage("lblPutCardInWhichPlayerZone", targetZone.getTranslatedName().toLowerCase());
            } else if (noTriggers) {
                message = localizer.getMessage("lblPutCardInWhichPlayerBattlefield");
            } else {
                message = localizer.getMessage("lblPutCardInWhichPlayerPlayOrStack");
            }

            Player pOld = lastAddedPlayer;
            if (repeatLast) {
                if (pOld == null) {
                    return;
                }
            } else {
                GameEntityViewMap<Player, PlayerView> gameCachePlayer = GameEntityView.getMap(getGame().getPlayers());
                PlayerView pv = getGui().oneOrNone(message, gameCachePlayer.getTrackableKeys());
                if (pv == null || !gameCachePlayer.containsKey(pv)) {
                    return;
                }
                pOld = gameCachePlayer.get(pv);
            }
            final Player p = pOld;

            final CardDb carddb = FModel.getMagicDb().getCommonCards();

            final CardFaceView f;
            final int quantity;
            if (repeatLast) {
                f = lastAdded;
                quantity = 1;
            } else {
                FModel.getMagicDb().ensureAllCardsLoaded();
                List<CardFaceView> choices = carddb.streamAllFaces().map(CardFaceView::new).collect(Collectors.toList());
                Collections.sort(choices);
                f = getGui().oneOrNone(localizer.getMessage("lblNameTheCard"), choices);
                if (f != null) {
                    Integer qty = getGui().getInteger(localizer.getMessage("lblHowMany"), 1, 99, 10);
                    quantity = qty != null ? qty : 1;
                } else {
                    quantity = 1;
                }
            }
            if (f == null) {
                return;
            }

            invokeThenSend(() -> {
                boolean askPrompts = !repeatLast;
                for (int q = 0; q < quantity; q++) {
                    PaperCard c = carddb.getUniqueByName(f.displayName());
                    final Card forgeCard = Card.fromPaperCard(c, p);
                    forgeCard.setGameTimestamp(getGame().getNextTimestamp());

                    if (targetZone == ZoneType.Battlefield) {
                        CardUtil.turnToRightFace(f.getName(), forgeCard);

                        if (noTriggers) {
                            if (forgeCard.isPermanent() && !forgeCard.isAura()) {
                                if (forgeCard.isCreature()) {
                                    if (askPrompts) {
                                        if (forgeCard.hasKeyword(Keyword.HASTE)) {
                                            lastSummoningSickness = true;
                                        } else {
                                            lastSummoningSickness = getGui().confirm(forgeCard.getView(),
                                                    localizer.getMessage("lblCardShouldBeSummoningSicknessConfirm", forgeCard.getTranslatedName()));
                                        }
                                    }
                                }
                                getGame().getAction().moveTo(targetZone, forgeCard, null, AbilityKey.newMap());
                                if (forgeCard.isCreature()) {
                                    forgeCard.setSickness(lastSummoningSickness);
                                }
                            } else {
                                getGui().message(localizer.getMessage("lblChosenCardNotPermanentorCantExistIndependentlyontheBattleground"), localizer.getMessage("lblError"));
                                return;
                            }
                        } else {
                            if (c.getRules().getType().isLand()) {
                                // this is needed to ensure land abilities fire
                                getGame().getAction().moveToHand(forgeCard, null);
                                getGame().getAction().moveToPlay(forgeCard, null, null);
                                // ensure triggered abilities fire
                                getGame().getTriggerHandler().runWaitingTriggers();
                            } else {
                                // this is really needed (for rollbacks at least)
                                getGame().getAction().moveToHand(forgeCard, null);
                                final List<SpellAbility> choices1 = forgeCard.getAllPossibleAbilities(p, false);
                                if (choices1.isEmpty()) {
                                    return; // when would it happen?
                                }

                                final SpellAbility sa;
                                if (choices1.size() == 1) {
                                    sa = choices1.iterator().next();
                                } else {
                                    sa = repeatLast ? lastAddedSA : getGui().oneOrNone(localizer.getMessage("lblChoose"), choices1);
                                }
                                if (sa == null) {
                                    return; // happens if cancelled
                                }

                                lastAddedSA = sa;

                                // Human player is choosing targets for an ability
                                // controlled by chosen player.
                                sa.setActivatingPlayer(p);
                                sa.setCastFromPlayEffect(true);
                                final int stackSize = getGame().getStack().size();
                                PlaySpellAbility.playSaWithoutPayingManaCost(PlayerControllerHuman.this, sa, true);
                                if (getGame().getStack().size() > stackSize) {
                                    // as if p had just cast it: everyone gets to respond before it resolves (CR 117.3c)
                                    getGame().getPhaseHandler().setPriority(p);
                                }
                            }
                            // playSa could fire some triggers
                            getGame().getStack().addAllTriggeredAbilitiesToStack();
                        }
                    } else if (targetZone == ZoneType.Library) {
                        if (askPrompts) {
                            lastTopOfTheLibrary = getGui().confirm(forgeCard.getView(), localizer.getMessage("lblCardShouldBeAddedToLibraryTopOrBottom", forgeCard.getTranslatedName()),
                                    true, Arrays.asList(localizer.getMessage("lblTop"), localizer.getMessage("lblBottom")));
                        }
                        if (lastTopOfTheLibrary) {
                            getGame().getAction().moveToLibrary(forgeCard, null);
                        } else {
                            getGame().getAction().moveToBottomOfLibrary(forgeCard, null);
                        }
                    } else {
                        getGame().getAction().moveTo(targetZone, forgeCard, null, AbilityKey.newMap());
                    }

                    lastAdded = f;
                    lastAddedZone = targetZone;
                    lastAddedPlayer = p;
                    lastTrigs = noTriggers;
                    askPrompts = false;
                }
            });
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#exileCardsFromHand()
         */
        @Override
        public void exileCardsFromHand() {
            GameEntityViewMap<Player, PlayerView> gameCachePlayer = GameEntityView.getMap(getGame().getPlayers());

            final PlayerView pv = getGui().oneOrNone(localizer.getMessage("lblExileCardsFromPlayerHandConfirm"),
                    gameCachePlayer.getTrackableKeys());
            if (pv == null || !gameCachePlayer.containsKey(pv)) {
                return;
            }
            Player p = gameCachePlayer.get(pv);

            CardCollectionView inHand = p.getCardsIn(ZoneType.Hand);
            GameEntityViewMap<Card, CardView> gameCacheExile = GameEntityView.getMap(inHand);

            List<CardView> views = getGui().many(localizer.getMessage("lblChooseCardsExile"), localizer.getMessage("lblDiscarded"), 0, inHand.size(),
                    gameCacheExile.getTrackableKeys(), null);

            final CardCollection selection = new CardCollection();
            gameCacheExile.addToList(views, selection);

            for (Card c : selection) {
                if (c == null) {
                    continue;
                }
                if (getGame().getAction().moveTo(ZoneType.Exile, c, null, AbilityKey.newMap()) != null) {
                    StringBuilder sb = new StringBuilder();
                    sb.append(p).append(" exiles ").append(c).append(" due to Dev Cheats.");
                    getGame().getGameLog().add(GameLogEntryType.DISCARD, sb.toString());
                } else {
                    getGame().getGameLog().add(GameLogEntryType.INFORMATION, "DISCARD CHEAT ERROR");
                }
            }
            sendToRemoteClients();
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#exileCardsFromBattlefield()
         */
        @Override
        public void exileCardsFromBattlefield() {
            GameEntityViewMap<Player, PlayerView> gameCachePlayer = GameEntityView.getMap(getGame().getPlayers());

            final PlayerView pv = getGui().oneOrNone(localizer.getMessage("lblExileCardsFromPlayerBattlefieldConfirm"),
                    gameCachePlayer.getTrackableKeys());
            if (pv == null || !gameCachePlayer.containsKey(pv)) {
                return;
            }
            Player p = gameCachePlayer.get(pv);

            CardCollectionView otb = p.getCardsIn(ZoneType.Battlefield);
            GameEntityViewMap<Card, CardView> gameCacheExile = GameEntityView.getMap(otb);

            List<CardView> views = getGui().many(localizer.getMessage("lblChooseCardsExile"), localizer.getMessage("lblDiscarded"), 0, otb.size(),
                    gameCacheExile.getTrackableKeys(), null);

            final CardCollection selection = new CardCollection();
            gameCacheExile.addToList(views, selection);

            for (Card c : selection) {
                if (c == null) {
                    continue;
                }
                if (getGame().getAction().moveTo(ZoneType.Exile, c, null, AbilityKey.newMap()) != null) {
                    StringBuilder sb = new StringBuilder();
                    sb.append(p).append(" exiles ").append(c).append(" due to Dev Cheats.");
                    getGame().getGameLog().add(GameLogEntryType.ZONE_CHANGE, sb.toString());
                } else {
                    getGame().getGameLog().add(GameLogEntryType.INFORMATION, "EXILE FROM PLAY CHEAT ERROR");
                }
            }
            sendToRemoteClients();
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#removeCardsFromGame()
         */
        @Override
        public void removeCardsFromGame() {
            GameEntityViewMap<Player, PlayerView> gameCachePlayer = GameEntityView.getMap(getGame().getPlayers());

            final PlayerView pv = getGui().oneOrNone(localizer.getMessage("lblRemoveCardBelongingWitchPlayer"),
                    gameCachePlayer.getTrackableKeys());
            if (pv == null || !gameCachePlayer.containsKey(pv)) {
                return;
            }
            Player p = gameCachePlayer.get(pv);

            final String zone = getGui().one(localizer.getMessage("lblRemoveCardFromWhichZone"),
                    Arrays.asList("Hand", "Battlefield", "Library", "Graveyard", "Exile"));

            CardCollectionView cards = p.getCardsIn(ZoneType.smartValueOf(zone));
            GameEntityViewMap<Card, CardView> gameCacheExile = GameEntityView.getMap(cards);
            List<CardView> views = getGui().many(localizer.getMessage("lblChooseCardsRemoveFromGame"), localizer.getMessage("lblRemoved"), 0, cards.size(),
                    gameCacheExile.getTrackableKeys(), null);

            final CardCollection selection = new CardCollection();
            gameCacheExile.addToList(views, selection);

            for (Card c : selection) {
                if (c == null) {
                    continue;
                }
                c.getGame().getAction().ceaseToExist(c, true);

                StringBuilder sb = new StringBuilder();
                sb.append(p).append(" removes ").append(c).append(" from game due to Dev Cheats.");
                getGame().getGameLog().add(GameLogEntryType.ZONE_CHANGE, sb.toString());
            }
            sendToRemoteClients();
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#riggedPlanarRoll()
         */
        @Override
        public void riggedPlanarRoll() {
            GameEntityViewMap<Player, PlayerView> gameCachePlayer = GameEntityView.getMap(getGame().getPlayers());

            final PlayerView pv = getGui().oneOrNone(localizer.getMessage("lblWhichPlayerShouldRoll"), gameCachePlayer.getTrackableKeys());
            if (pv == null || !gameCachePlayer.containsKey(pv)) {
                return;
            }
            final Player player = gameCachePlayer.get(pv);

            final PlanarDice res = getGui().oneOrNone(localizer.getMessage("lblChooseResult"), PlanarDice.values);
            if (res == null) {
                return;
            }

            System.out.println("Rigging planar dice roll: " + res.toString());

            invokeThenSend(() -> PlanarDice.roll(player, res));
        }

        /*
         * (non-Javadoc)
         *
         * @see forge.player.IDevModeCheats#planeswalkTo()
         */
        @Override
        public void planeswalkTo() {
            if (!getGame().getRules().hasAppliedVariant(GameType.Planechase)) {
                return;
            }
            final Player p = getGame().getPhaseHandler().getPlayerTurn();

            final List<PaperCard> allPlanars = Lists.newArrayList();
            for (final PaperCard c : FModel.getMagicDb().getVariantCards().getAllCards()) {
                if (c.getRules().getType().isPlane() || c.getRules().getType().isPhenomenon()) {
                    allPlanars.add(c);
                }
            }
            Collections.sort(allPlanars);

            // use standard forge's list selection dialog
            final IPaperCard c = getGui().oneOrNone(localizer.getMessage("lblNameTheCard"), allPlanars);
            if (c == null) {
                return;
            }
            final Card forgeCard = Card.fromPaperCard(c, p);

            invokeThenSend(() -> {
                getGame().getAction().changeZone(null, p.getZone(ZoneType.PlanarDeck), forgeCard, 0, null);
                PlanarDice.roll(p, PlanarDice.Planeswalk);
            });
        }

        public void askAI(boolean useSimulation) {
            PlayerControllerAi ai = new PlayerControllerAi(player.getGame(), player, player.getOriginalLobbyPlayer());
            ai.getAi().setUseSimulation(AIOption.USE_FULL_SIMULATION);
            player.runWithController(() -> {
                List<SpellAbility> sas = ai.chooseSpellAbilityToPlay();
                SpellAbility chosen = sas == null ? null : sas.get(0);
                getGui().message(chosen == null ? "AI doesn't want to play anything right now" : chosen.getHostCard().toString(), "AI Play Suggestion");
            }, ai);
        }
    }

    private IMacroSystem macros;

    @Override
    public IMacroSystem macros() {
        if (macros == null) {
            //macros = new BasicMacroSystem(this);
            macros = new RecordActionsMacroSystem(this);
        }
        return macros;
    }

    public boolean isMacroActive() {
        return macros != null && (macros.isRecording() || macros.isReplaying());
    }

    @Override
    public void concede() {
        if (player != null) {
            player.concede();
            getGame().getAction().checkGameOverCondition();
            DrawOfferCoordinator.releaseInputQueues(getGame());
        }
    }

    @Override
    public void drawOfferAction(final DrawOfferMessage.Action action) {
        switch (action) {
            case OFFER -> DrawOfferCoordinator.offer(getGame(), player);
            case ACCEPT -> DrawOfferCoordinator.respond(getGame(), player, true);
            case DECLINE -> DrawOfferCoordinator.respond(getGame(), player, false);
        }
    }

    @Override
    public void awaitNextInput() {
        getGui().awaitNextInput();
    }
    @Override
    public void cancelAwaitNextInput() {
        getGui().cancelAwaitNextInput();
    }

    @Override
    public void nextGameDecision(final NextGameDecision decision) {
        gameView.getMatch().fireEvent(new UiEventNextGameDecision(this, decision));
    }

    @Override
    public String getActivateDescription(final CardView card) {
        return getInputProxy().getActivateAction(card);
    }

    @Override
    public void reorderHand(final CardView card, final int index) {
        final PlayerZone hand = player.getZone(ZoneType.Hand);
        hand.reorder(getCard(card), index);
        player.updateZoneForView(hand);
    }

    @Override
    public String chooseCardName(SpellAbility sa, List<ICardFace> faces, String message) {
        ICardFace face = chooseSingleCardFace(sa, faces, message);
        return face == null ? "" : face.getName();
    }

    @Override
    public List<Card> chooseCardsForSplice(SpellAbility sa, List<Card> cards) {
        GameEntityViewMap<Card, CardView> gameCacheSplice = GameEntityView.getMap(cards);

        List<CardView> chosen = getGui().many(
                localizer.getMessage("lblChooseCardstoSpliceonto"),
                localizer.getMessage("lblChosenCards"),
                0,
                gameCacheSplice.size(),
                gameCacheSplice.getTrackableKeys(),
                sa.getHostCard().getView()
        );

        List<Card> chosenCards = new CardCollection();
        gameCacheSplice.addToList(chosen, chosenCards);
        return chosenCards;
    }

    /*
     * (non-Javadoc)
     *
     * @see forge.game.player.PlayerController#chooseOptionalCosts(forge.game.
     * spellability.SpellAbility, java.util.List)
     */
    @Override
    public List<OptionalCostValue> chooseOptionalCosts(SpellAbility choosen, List<OptionalCostValue> optionalCost) {
        // TBLD: only the optional costs the player can pay are offered, and with none there is no question
        final List<OptionalCostValue> affordable = new ArrayList<>();
        for (final OptionalCostValue v : optionalCost) {
            if (canPayWithOptionalCosts(choosen, List.of(v))) {
                affordable.add(v);
            }
        }
        if (affordable.isEmpty()) {
            return affordable;
        }
        if (affordable.size() > 3) {
            return getGui().many(localizer.getMessage("lblChooseOptionalCosts"), localizer.getMessage("lblOptionalCosts"), 0, affordable.size(),
                    affordable, choosen.getHostCard().getView());
        }
        // One choice from a list: each affordable combination of the optional costs, and paying none of them
        final List<List<OptionalCostValue>> combinations = new ArrayList<>(GameActionUtil.optionalCostCombinations(affordable));
        combinations.removeIf(combination -> combination.size() > 1 && !canPayWithOptionalCosts(choosen, combination));
        if (separatesAbilityText()) {
            final Map<String, List<OptionalCostValue>> ways = new LinkedHashMap<>();
            combinations.add(0, List.of());
            for (final List<OptionalCostValue> combination : combinations) {
                final SpellAbility way = GameActionUtil.decideOptionalCosts(choosen, combination);
                ways.put((TbldAsk.useName(way) + " " + costText(way)).trim(), combination);
            }
            final List<OptionalCostValue> way = ways.get(getGui().one(choosen.getHostCard().getName(), new ArrayList<>(ways.keySet())));
            return way == null ? new ArrayList<>() : way;
        }
        final List<String> labels = new ArrayList<>();
        for (final List<OptionalCostValue> combination : combinations) {
            labels.add(combination.stream().map(OptionalCostValue::toString).collect(Collectors.joining(" and ")));
        }
        labels.add(noOptionalCostLabel(affordable));
        final String chosen = getGui().one(localizer.getMessage("lblChooseOptionalCosts") + ": " + choosen.getHostCard().getName(), labels);
        final int index = chosen == null ? -1 : labels.indexOf(chosen);
        return index >= 0 && index < combinations.size() ? combinations.get(index) : new ArrayList<>();
    }

    /**
     * TBLD (Brett, 2026-12-30): the ways to use a card, with a spell that has optional costs listed once without them and once with each
     * combination that the player can pay, so one menu asks everything ("Cast {1}{B}", "Entwine {2}{B}{B}"). A spell that can only be
     * cast with such a cost (jump-start) is listed only with it.
     */
    public List<SpellAbility> withOptionalCosts(final List<SpellAbility> uses) {
        if (!separatesAbilityText()) {
            return uses;
        }
        final List<SpellAbility> all = new ArrayList<>();
        for (final SpellAbility sa : uses) {
            final List<OptionalCostValue> costs = sa.isSpell() && !sa.areOptionalCostsDecided() ? GameActionUtil.getOptionalCostValues(sa) : List.of();
            final boolean without = costs.isEmpty() || sa.canPlay();
            final List<SpellAbility> with = new ArrayList<>();
            for (final List<OptionalCostValue> combination : GameActionUtil.optionalCostCombinations(costs)) {
                final SpellAbility way = GameActionUtil.decideOptionalCosts(sa, combination);
                if (way.canPlay() && (!without || canPayWithOptionalCosts(sa, combination))) {
                    with.add(way);
                }
            }
            if (with.isEmpty()) {
                all.add(sa);
                continue;
            }
            if (without) {
                all.add(GameActionUtil.decideOptionalCosts(sa, List.of()));
            }
            all.addAll(with);
        }
        return all;
    }

    /** TBLD: the card clicked to choose an additional cost, which then pays it. */
    private record CostCard(Card host, Class<? extends CostPart> cost, Card card) {
    }
    private CostCard costCard;

    /**
     * TBLD (Brett, 2026-12-30, from Radioactive Decay): a spell with a choice of additional costs asks for the payment itself, not first
     * for which one: clicking a card in hand discards it, clicking a permanent sacrifices it. A cost paid without a card is a button.
     */
    @Override
    public SpellAbility chooseAdditionalCost(final SpellAbility original, final List<SpellAbility> versions) {
        costCard = null;
        final Map<Card, SpellAbility> payments = new LinkedHashMap<>();
        final List<Cost> costs = new ArrayList<>();
        SpellAbility other = null;
        boolean clickable = versions.size() == 2 && separatesAbilityText();
        for (final SpellAbility version : versions) {
            final Cost cost = version.getAdditionalCost();
            if (!clickable || cost == null || cost.getCostParts().size() != 1) {
                clickable = false;
                break;
            }
            costs.add(cost);
            final CostPart part = cost.getCostParts().get(0);
            if (part instanceof CostDiscard || part instanceof CostSacrifice || part instanceof CostReveal) {
                clickable = part.getAmount().equals("1") && !part.payCostFromSource();
                for (final Card c : cardsFor(part, version)) {
                    clickable &= payments.put(c, version) == null;
                }
            } else {
                clickable &= other == null;
                other = version;
            }
        }
        if (!clickable || payments.isEmpty()) {
            return getAbilityToPlay(original.getHostCard(), versions);
        }
        final String button = other == null ? null : TbldAsk.pay(other.getAdditionalCost());
        final boolean[] pressed = new boolean[1];
        final InputSelectCardsFromList input = new InputSelectCardsFromList(this, 1, 1, new CardCollection(payments.keySet()), original) {
            private static final long serialVersionUID = 1L;

            @Override
            protected String noneLabel() {
                return button;
            }

            @Override
            protected void onNone() {
                pressed[0] = true;
                stop();
            }
        };
        input.setMessage(TbldAsk.payOneOf(costs));
        input.setCancelAllowed(true);
        input.showAndWaitForCost();
        if (pressed[0]) {
            return other;
        }
        final Card card = input.hasCancelled() ? null : input.getFirstSelected();
        final SpellAbility chosen = card == null ? null : payments.get(card);
        if (chosen != null) {
            costCard = new CostCard(original.getHostCard(), chosen.getAdditionalCost().getCostParts().get(0).getClass(), card);
        }
        return chosen;
    }

    /** The cards that can pay this cost of discarding, sacrificing or revealing one card. */
    private List<Card> cardsFor(final CostPart part, final SpellAbility sa) {
        final List<Card> cards = new ArrayList<>();
        for (final Card c : player.getCardsIn(part instanceof CostSacrifice ? ZoneType.Battlefield : ZoneType.Hand)) {
            if (!c.equals(sa.getHostCard()) && c.isValid(part.getType().split(";"), player, sa.getHostCard(), sa)
                    && (!(part instanceof CostSacrifice) || c.canBeSacrificedBy(sa, false))
                    && (!(part instanceof CostDiscard) || c.canBeDiscardedBy(sa, false))) {
                cards.add(c);
            }
        }
        return cards;
    }

    /** The card the player already clicked to pay this cost, if it still can, or null. */
    Card takeCostCard(final SpellAbility sa, final CostPart part) {
        final CostCard clicked = costCard;
        if (clicked == null || clicked.cost() != part.getClass() || !clicked.host().equals(sa.getHostCard())) {
            return null;
        }
        costCard = null;
        final Card card = getGame().getCardState(clicked.card());
        return cardsFor(part, sa).contains(card) ? card : null;
    }

    /** "No buyback" when every optional cost on offer is of one kind, otherwise "No optional costs". */
    private static String noOptionalCostLabel(final List<OptionalCostValue> costs) {
        final String name = costs.get(0).getType().getName();
        final boolean oneKind = costs.stream().allMatch(v -> v.getType().getName().equals(name));
        if (oneKind && !name.isEmpty() && !name.startsWith("(") && costs.get(0).getType() != OptionalCost.Generic) {
            return "No " + name.toLowerCase();
        }
        return "No optional costs";
    }

    /**
     * Whether the player could cast {@code sa} with these optional costs added, counting floating mana
     * and the mana sources they could tap. Checked as Forge's AI would pay, so nothing is asked.
     */
    private boolean canPayWithOptionalCosts(final SpellAbility sa, final List<OptionalCostValue> costs) {
        final SpellAbility withCosts = GameActionUtil.addOptionalCosts(sa, costs);
        withCosts.setActivatingPlayer(player);
        final boolean[] result = new boolean[1];
        player.runWithController(() -> result[0] = withCosts.getPayCosts().canPay(withCosts, player, false)
                        && (!withCosts.getPayCosts().hasManaCost() || ComputerUtilMana.canPayManaCostAsPerson(withCosts, player, 0, false)),
                new PlayerControllerAi(getGame(), player, player.getOriginalLobbyPlayer()));
        return result[0];
    }

    @Override
    public int chooseNumberForKeywordCost(SpellAbility sa, Cost cost, KeywordInterface keyword, String prompt, int max) {
        if (max <= 0) {
            return 0;
        }
        if (max == 1) {
            return InputConfirm.confirm(this, sa, prompt) ? 1 : 0;
        }

        Integer v = getGui().getInteger(prompt, 0, max, 9);
        return v == null ? 0 : v;
    }

    @Override
    public int chooseNumberForCostReduction(final SpellAbility sa, final int min, final int max) {
        if (isFullControl(FullControlFlag.ChooseCostReductionOrderAndVariableAmount)) {
            return chooseNumber(sa, localizer.getMessage("lblChooseAmountCostReduction"), min, max);
        }
        return max;
    }

    @Override
    public CardCollection chooseCardsForEffectMultiple(Map<String, CardCollection> validMap, SpellAbility sa, String title, boolean isOptional) {
        CardCollection result = new CardCollection();
        for (Map.Entry<String, CardCollection> e : validMap.entrySet()) {
            result.addAll(chooseCardsForEffect(e.getValue(), sa, title + " (" + e.getKey() + ")", 0, 1, isOptional, null));
        }
        return result;
    }

    public Card getCard(final CardView cardView) {
        return getGame().findByView(cardView);
    }

    public CardCollection getCardList(Iterable<CardView> cardViews) {
        CardCollection result = new CardCollection();
        for (CardView cardView : cardViews) {
            final Card c = this.getCard(cardView);
            if (c != null) {
                result.add(c);
            }
        }
        return result;
    }

    @Override
    public boolean isOrderedZone() {
        return FModel.getPreferences().getPrefBoolean(FPref.UI_ORDER_HAND);
    }

    @Override
    public void requestResync() {
        // No-op for local games - resync is only used for network play
    }

    public boolean isRemoteClient() {
        return gui instanceof ProtocolGuiGame;
    }

    /** True while the player is auto-passing. Deliberately does not cover a skipped phase or an auto-yielded
     *  stack top: {@link #autoPassCancel} runs every cleanup, and cleanup is a skipped phase for most players. */
    public boolean mayAutoPass() {
        return !isMacroActive() && !stopsInThisStep()
                && (yieldController.shouldAutoYield()
                || yieldController.isAutoPassingNoActions(getLocalPlayerView()));
    }

    /** TBLD: with an empty stack, mana in the pool (or Hold priority on) counts as a stop in the current step, on either player's turn,
     *  over every auto-pass, yield and skipped phase, so floating mana is never passed away unseen: the pool empties when the step ends.
     *  With something on the stack passing only resolves it and the pool stays, so neither is a stop (Brett, 2026-12-29). */
    public boolean stopsInThisStep() {
        final forge.game.player.Player p = player;
        if (p == null || !getGame().getStack().isEmpty()) return false;
        return !p.getManaPool().isEmpty() || yieldController.getBoolPref(FPref.YIELD_HOLD_PRIORITY);
    }

    /** An auto-yielded ability on top of the stack, or a phase set to be skipped with the stack empty.
     *  Reads the view, not the engine, because this also runs on network threads. */
    private boolean skipsPromptForStackOrPhase() {
        if (macros != null && macros.isReplaying()) return false;
        final GameView gameView = getGui().getGameView();
        if (gameView == null) return false;
        final StackItemView top = gameView.peekStack();
        if (top != null) {
            // An ability set to Always yield passes even with mana floating: the pool stays for the step
            return !isMacroActive() && top.isAbility() && top.getSourceCard() != null
                    && shouldAutoYield(yieldNameKey(top.getSourceCard().getName(), top.getActivatingPlayer(), top.getKey()));
        }
        if (stopsInThisStep()) return false;
        final PlayerView turnPlayer = gameView.getPlayerTurn();
        final PhaseType phase = gameView.getPhase();
        return turnPlayer != null && phase != null && isUiSetToSkipPhase(turnPlayer, phase);
    }

    /** TBLD "Always yield" key: a source's name, the player controlling the ability and the ability, so it covers every card of
     *  that name of that player and no other player's (Brett, 2026-12-16; Forge's own keys name one card). Never contains
     *  "): ", which AutoYieldStore.abilitySuffix would cut at, dropping the name and player. */
    public static String yieldNameKey(final String sourceName, final int controllerId, final String yieldKey) {
        return sourceName + " [player " + controllerId + "]: " + AutoYieldStore.abilitySuffix(yieldKey);
    }
    public static String yieldNameKey(final String sourceName, final Player controller, final String yieldKey) {
        return yieldNameKey(sourceName, controller == null ? -1 : controller.getId(), yieldKey);
    }
    public static String yieldNameKey(final String sourceName, final PlayerView controller, final String yieldKey) {
        return yieldNameKey(sourceName, controller == null ? -1 : controller.getId(), yieldKey);
    }

    public void autoPassUntilEndOfTurn() {
        yieldController.setAutoPassUntilEndOfTurn(true);
        if (isRemoteClient()) getGui().applyYieldUpdate(new YieldUpdate.SetAutoPassUntilEndOfTurn(getLocalPlayerView(), true));
        getGui().updateAutoPassPrompt();
    }

    @Override
    public void autoPassCancel() {
        final boolean passing = mayAutoPass();
        // Yield all ends with the turn even with mana floating or Hold priority on (they make mayAutoPass false): left on, it
        // skipped the player's whole next turn (Brett, 2026-12-16)
        if (!isMacroActive()) {
            yieldController.clearEndOfTurnYieldAndDispatch();
        }
        if (!passing) {
            return;
        }
        PlayerView playerView = getLocalPlayerView();
        getGui().showPromptMessage(playerView, "");
        getGui().updateButtons(playerView, false, false, false);
        getGui().awaitNextInput();
    }

    @Override
    public void setShouldAutoYield(final String key, final boolean autoYield, final boolean isAbilityScope) {
        yieldController.setShouldAutoYield(key, autoYield, isAbilityScope);
        tryAutoPassNow();
    }

    @Override
    public void setDisableAutoYields(final boolean disable) {
        yieldController.setDisableAutoYields(disable);
        tryAutoPassNow();
    }

    @Override
    public void setTriggerDecision(final String key, final AutoYieldStore.TriggerDecision decision, final boolean isAbilityScope) {
        yieldController.setTriggerDecision(key, decision, isAbilityScope);

        if (isMacroActive()) return;
        if (!(inputQueue.getInput() instanceof InputConfirm)) return;
        final SpellAbilityStackInstance top = getGame().getStack().peek();
        if (top == null || !top.isTrigger()) return;
        final String topKey = top.getSpellAbility().yieldKey();
        if (key.equals(topKey) || key.equals(forge.player.AutoYieldStore.abilitySuffix(topKey))) {
            if (decision == AutoYieldStore.TriggerDecision.ACCEPT) selectButtonOk();
            else if (decision == AutoYieldStore.TriggerDecision.DECLINE) selectButtonCancel();
        }
    }

    @Override
    public void setDisableAutoTriggers(final boolean disable) {
        yieldController.setDisableAutoTriggers(disable);
    }

    public boolean isUiSetToSkipPhase(final PlayerView turnPlayer, final PhaseType phase) {
        if (macros != null && macros.isReplaying()) {
            return false;
        }
        // a team that shares its turns stops where any of its players has a stop
        if (getGui().getGameView() != null) {
            return getGui().getGameView().getPlayers().stream().filter(turnPlayer::sharesTeamWith).allMatch(p -> playerSkipsPhase(p, phase));
        }
        return playerSkipsPhase(turnPlayer, phase);
    }

    private boolean playerSkipsPhase(final PlayerView turnPlayer, final PhaseType phase) {
        if (isRemoteClient()) {
            return yieldController.isSkippingPhase(turnPlayer, phase);
        }
        return getGui().isUiSetToSkipPhase(turnPlayer, phase);
    }

    @Override
    public void applyYieldUpdate(final YieldUpdate update) {
        if (update instanceof YieldUpdate.ClearAbilityOrders) {
            orderedSALookup.clear();
            rememberedKeys.clear();
            orderedReplacementLookup.clear();
            rememberedReplacementKeys.clear();
            return;
        }
        if (yieldController.apply(update)) {
            // Switch the cancel button + prompt to "Yielding until X" so the user can disarm.
            // Otherwise the previous InputPassPriority "End Turn" label would persist and ESC
            // would skip the click on the client.
            // Skip when a forced input is active: it deliberately disables Cancel, and repainting
            // would re-enable it as a "cancel yield" button that actually drops the input.
            // TBLD: an open priority prompt stays up when the yield doesn't pass it now (floating mana or Hold priority stop the
            // player in this step). Hidden, it left the player looking at "Waiting for opponent" with their own prompt open and
            // no button to answer it (Brett, 2026-12-23: Yield all switched on with mana TumbleBot had left floating).
            Input currentInput = inputProxy.getInput();
            if (currentInput == null
                    || currentInput instanceof InputPassPriority && passesPriorityByItself()
                    || currentInput instanceof InputLockUI) {
                getGui().updateAutoPassPrompt();
            }
        }
        if (update instanceof YieldUpdate.SeedFromClient
                || (update instanceof YieldUpdate.SetYieldPref u
                        && (u.pref() == FPref.YIELD_AUTO_PASS_NO_ACTIONS && Boolean.parseBoolean(u.value())
                            || u.pref() == FPref.YIELD_AUTO_PASS_COUNTS_MANA_ABILITIES))) {
            refreshAvailableActionsForPrompt();
        }
        tryAutoPassNow();
    }

    @Override
    public void setYieldPref(final FPref pref, final String value) {
        // Dialog already wrote to FModel; switching APINA on is the only change that can flip mayAutoPass
        // for a sitting prompt, and the budget field saves on every keystroke, so sweeping else is waste
        if (pref != FPref.YIELD_AUTO_PASS_NO_ACTIONS || !Boolean.parseBoolean(value)) return;
        refreshAvailableActionsForPrompt();
        tryAutoPassNow();
    }

    /** Holds the input it tested so a replacement cannot be answered in its place. isFinished narrows that
     *  window but does not close it: the flag is set on the EDT, after the input has already been removed. */
    private void tryAutoPassNow() {
        if (inputProxy.getInput() instanceof InputPassPriority inp && passesPriorityByItself()) {
            inp.passPriority();
        }
    }

    /** Whether an open priority prompt passes without the player: a yield or auto-pass with no stop in this step, an Always
     *  yield ability on top of the stack, or a skipped phase. Game thread (it ends a yield that has run its course). */
    private boolean passesPriorityByItself() {
        return mayAutoPass() || skipsPromptForStackOrPhase();
    }

    /** This sweep mutates the game graph, so it runs only when a preference that reads its result changes.
     *  Otherwise the value computed when the prompt was built still stands. */
    private void refreshAvailableActionsForPrompt() {
        if (yieldController.isYieldActive() || !needsAvailableActions()) return;
        if (!(inputProxy.getInput() instanceof InputPassPriority)) return;
        long timeoutMs = computeAvailableActionsBudgetMs(getPlayer());
        getPlayer().getView().setHasAvailableActions(manaAbilityCountsAsAction() || AvailableActions.compute(getPlayer(), timeoutMs));
    }

    /**
     * TBLD: with {@link FPref#YIELD_AUTO_PASS_COUNTS_MANA_ABILITIES} on, a mana ability the player can
     * activate (an untapped land, say) is something to do, so "auto-pass if no actions" does not pass.
     */
    private boolean manaAbilityCountsAsAction() {
        // Hold priority on: "If only mana abilities" acts as "If no actions" (Brett, 2026-12-15)
        if (!yieldController.getBoolPref(FPref.YIELD_AUTO_PASS_COUNTS_MANA_ABILITIES) && !yieldController.getBoolPref(FPref.YIELD_HOLD_PRIORITY)) {
            return false;
        }
        for (final ZoneType zone : ACTIONABLE_PAYMENT_ZONES) {
            for (final Card c : player.getCardsIn(zone).threadSafeIterable()) {
                if (cardHasPlayableManaAbility(c)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True if yield consumer needs the synced wire field. */
    private boolean needsAvailableActions() {
        if (yieldController.getBoolPref(FPref.YIELD_AUTO_PASS_NO_ACTIONS)) return true;
        if (yieldController.getDeclineScope(FPref.YIELD_DECLINE_SCOPE_NO_ACTIONS) != DeclineScope.NEVER) return true;
        if (yieldController.getDeclineScope(FPref.YIELD_DECLINE_SCOPE_STACK_YIELD) != DeclineScope.NEVER) return true;
        return false;
    }

    /** Pref &gt; 0 = explicit override; 0 = Dynamic = 50ms × playable cards, clamped to [50, 1500]. */
    private long computeAvailableActionsBudgetMs(Player p) {
        String prefStr = yieldController.getStringPref(FPref.YIELD_AVAILABLE_ACTIONS_BUDGET_MS);
        int prefMs;
        try { prefMs = Integer.parseInt(prefStr); } catch (NumberFormatException e) { prefMs = 0; }
        if (prefMs > 0) return prefMs;
        int cardCount = p.getCardsIn(ZoneType.Hand).size()
                + p.getCardsIn(ZoneType.Battlefield).size()
                + p.getCardsIn(ZoneType.Flashback).size();
        return Math.min(1500L, Math.max(50L, 50L * cardCount));
    }

    /** TBLD luck: asks whether to pay a luck counter, then for the result. */
    @Override
    public Integer chooseLuckResult(final SpellAbility sa, final int sides, final String what) {
        final int luck = player.getCounters(forge.game.card.CounterEnumType.LUCK);
        if (!getGui().confirm(sa == null ? null : CardView.get(sa.getHostCard()),
                "Pay a luck counter to choose the result of the " + what + "? (You have " + luck + ")")) {
            return null;
        }
        return chooseResult("Choose the result of the " + what, sides);
    }

    @Override
    public boolean confirmIgnoreResult(final SpellAbility sa, final Card source, final int sides, final int result) {
        return getGui().confirm(CardView.get(source), (sides != 2 ? "You rolled " + result : result == 1 ? "You won the flip" : "You lost the flip")
                + ". Let an opponent choose the result instead and get a luck counter?");
    }

    @Override
    public int chooseResultForOther(final SpellAbility sa, final Player roller, final int sides, final String what) {
        return chooseResult("Choose the result of " + roller + "'s " + what, sides);
    }

    private int chooseResult(final String title, final int sides) {
        final List<String> options = new ArrayList<>();
        if (sides == 2) {
            options.add("Win (heads)");
            options.add("Lose (tails)");
        } else {
            for (int i = 1; i <= sides; i++) {
                options.add(String.valueOf(i));
            }
        }
        final String c = getGui().one(title, options);
        return c == null ? 1 : options.indexOf(c) + 1;
    }
}
