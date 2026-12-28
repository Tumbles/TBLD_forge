package forge.tbld;

import forge.ai.AITest;
import forge.ai.ComputerUtil;
import forge.ai.PlayerControllerAi;
import forge.game.Game;
import forge.game.GameEntity;
import forge.game.ability.ApiType;
import forge.game.ability.effects.CharmEffect;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.card.CardLists;
import forge.game.card.CounterEnumType;
import forge.game.phase.PhaseType;
import forge.game.player.DelayedReveal;
import forge.game.player.Player;
import forge.game.player.PlayerActionConfirmMode;
import forge.game.spellability.AbilitySub;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.WrappedAbility;
import forge.game.zone.ZoneType;
import forge.util.collect.FCollectionView;
import org.testng.AssertJUnit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Helpers for tests that play TBLD cards in an engine game between two AI players. A test can take
 * over the AI's choices ({@link Choices}): answers to "you may" questions, charm modes, the targets
 * of triggered abilities, and which cards it picks for an effect.
 */
public abstract class TbldCardTest extends AITest {

    protected Game game;
    /** The active player, in their first main phase. */
    protected Player me;
    protected Player opp;

    /** Choices a test makes for a player in place of the AI. Null fields leave the choice to the AI. */
    public static final class Choices {
        /** The answer to every "you may" question, optional trigger and optional cost. */
        public Boolean confirm;
        /** Run when a "you may" question is asked (to look at the game at that moment). */
        public Runnable onConfirm;
        /** The answer to an optional replacement effect ("you may have this enter as a copy"); the AI decides when null. */
        public Boolean replace;
        /** Charm modes, each named by a part of its description, used in order. */
        public final List<String> modes = new ArrayList<>();
        /** Targets for triggered abilities (cards, players or spells): each targeting part takes those it can target. */
        public List<? extends forge.game.GameObject> targets;
        /** Cards (or players) picked first for effects: choosing, sacrificing, discarding, searching. */
        public Predicate<GameEntity> prefer;
        /** The card name chosen for "choose a card name". */
        public String cardName;
        /** Names for effects that name several cards, used in order (before {@link #cardName}). */
        public final List<String> cardNames = new ArrayList<>();
        /** The type chosen for "choose a type" (a permanent type, a creature type); the AI chooses when null. */
        public String type;
        /** The types the last "choose a type" question offered. */
        public List<String> offeredTypes = List.of();
        /** The number chosen for "choose a number", and for how often a keyword cost is paid (replicate, multikicker). */
        public Integer number;
        /** The X paid for a spell cast by an effect (madness), instead of the AI's choice. */
        public Integer xValue;
        /** Whether the player pays an "unless" cost (ward, "counter unless", "do this unless"); null for the AI's choice. */
        public Boolean payUnless;
        /** The creatures that attack (the opponent), declared in place of the AI's attack; none unless set, null for the AI's. */
        public List<Card> attackers = List.of();
        /** Blocks, blocker to attacker, declared in place of the AI's blocks; none unless set, null for the AI's. */
        public Map<Card, Card> blocks = Map.of();
        /** The players for whom this player chose a vote (the AI chooses), in order. */
        public final List<Player> votedFor = new ArrayList<>();
        /** Votes this player casts, used in order: a player, or a word of the option's description ("Grace"); the AI's once used up. */
        public final List<Object> votes = new ArrayList<>();
        /** The title, the asking ability and what the browser is told of the ability that was resolving (as it was then) at the last choice of cards or players for an effect. */
        public String lastChoiceTitle;
        public SpellAbility lastChoiceAsker;
        public com.google.gson.JsonObject lastChoiceSource;
        /** New targets chosen for a spell or ability whose targets an effect changes (Pyrodominate). */
        public List<? extends forge.game.GameObject> newTargets;
        /** Cards put in an order of the player's choice (orderMoveToZoneList) are returned in the order of these names. */
        public List<String> order;
        /** The counter type chosen when an effect lets the player choose one (by its name, ignoring case). */
        public String counterType;
        /** The names of the counter types offered at the last such choice. */
        public List<String> offeredCounters = List.of();
        /** Results chosen by paying a luck counter, in order (coin: 1 win, 2 lose; die: the number); 0 declines; the AI's once used up. */
        public final List<Integer> luck = new ArrayList<>();
        /** Whether to ignore a flip or roll result (Beggars Ace); the AI decides when null. */
        public Boolean ignoreResult;
        /** The result this player chooses for another player's ignored flip or roll; the AI's when null. */
        public Integer resultForOther;
        /** The pile chosen (true: pile 1) when choosing between two piles; the AI's when null. */
        public Boolean pile1;
        /** The two piles offered at the last pile choice, and whether pile 1, pile 2 were face down. */
        public List<CardCollectionView> offeredPiles = List.of();
        public String offeredFaceDown;
    }

    /** An AI player whose choices a test can override. */
    public static final class Controller extends PlayerControllerAi {
        final Choices choices = new Choices();

        Controller(final Game game, final Player p) {
            super(game, p, p.getLobbyPlayer());
        }

        @Override
        public boolean confirmAction(final SpellAbility sa, final PlayerActionConfirmMode mode, final String message,
                final List<String> options, final Card cardToShow, final Map<String, Object> params) {
            if (choices.onConfirm != null) {
                choices.onConfirm.run();
            }
            return choices.confirm != null ? choices.confirm : super.confirmAction(sa, mode, message, options, cardToShow, params);
        }

        @Override
        public boolean confirmReplacementEffect(final forge.game.replacement.ReplacementEffect replacementEffect,
                final SpellAbility effectSA, final GameEntity affected, final String question) {
            return choices.replace != null ? choices.replace : super.confirmReplacementEffect(replacementEffect, effectSA, affected, question);
        }

        @Override
        public boolean confirmTrigger(final WrappedAbility wrapper) {
            return choices.confirm != null && !wrapper.isMandatory() ? choices.confirm : super.confirmTrigger(wrapper);
        }

        @Override
        public boolean confirmPayment(final forge.game.cost.CostPart costPart, final String prompt, final SpellAbility sa) {
            return choices.confirm != null ? choices.confirm : super.confirmPayment(costPart, prompt, sa);
        }

        @Override
        public List<AbilitySub> chooseModeForAbility(final SpellAbility sa, final List<AbilitySub> possible, final int min,
                final int num, final boolean allowRepeat) {
            if (choices.modes.isEmpty()) {
                return super.chooseModeForAbility(sa, possible, min, num, allowRepeat);
            }
            final List<AbilitySub> out = new ArrayList<>();
            while (out.size() < num && !choices.modes.isEmpty()) {
                final String want = choices.modes.remove(0);
                final AbilitySub m = possible.stream().filter(p -> p.getDescription().contains(want)).findFirst()
                        .orElseThrow(() -> new AssertionError("no mode \"" + want + "\" among " + possible));
                out.add(m);
            }
            sa.setChosenList(out);
            return out;
        }

        @Override
        public Integer chooseLuckResult(final SpellAbility sa, final int sides, final String what) {
            if (choices.luck.isEmpty()) {
                return super.chooseLuckResult(sa, sides, what);
            }
            final int v = choices.luck.remove(0);
            return v == 0 ? null : v;
        }

        @Override
        public boolean confirmIgnoreResult(final SpellAbility sa, final Card source, final int sides, final int result) {
            return choices.ignoreResult != null ? choices.ignoreResult : super.confirmIgnoreResult(sa, source, sides, result);
        }

        @Override
        public int chooseResultForOther(final SpellAbility sa, final Player roller, final int sides, final String what) {
            return choices.resultForOther != null ? choices.resultForOther : super.chooseResultForOther(sa, roller, sides, what);
        }

        @Override
        public boolean chooseCardsPile(final SpellAbility sa, final CardCollectionView pile1, final CardCollectionView pile2,
                final String faceUp) {
            choices.offeredPiles = List.of(new CardCollection(pile1), new CardCollection(pile2));
            choices.offeredFaceDown = faceUp;
            return choices.pile1 != null ? choices.pile1 : super.chooseCardsPile(sa, pile1, pile2, faceUp);
        }

        /** A choice between abilities ("choose one" of GenericChoice, such as germinate): the next of the modes. */
        @Override
        public SpellAbility chooseSingleSpellForEffect(final List<SpellAbility> spells, final SpellAbility sa, final String title,
                final Map<String, Object> params) {
            if (choices.modes.isEmpty()) {
                return super.chooseSingleSpellForEffect(spells, sa, title, params);
            }
            final String want = choices.modes.remove(0);
            return spells.stream().filter(p -> p.getDescription().contains(want)).findFirst()
                    .orElseThrow(() -> new AssertionError("no choice \"" + want + "\" among " + spells));
        }

        /** A keyword chosen for a pump ("your choice of vigilance, lifelink, or haste"): the next of the modes. */
        @Override
        public String chooseKeywordForPump(final List<String> options, final SpellAbility sa, final String prompt, final Card tgtCard) {
            if (choices.modes.isEmpty()) {
                return super.chooseKeywordForPump(options, sa, prompt, tgtCard);
            }
            final String want = choices.modes.remove(0);
            return options.stream().filter(o -> o.contains(want)).findFirst()
                    .orElseThrow(() -> new AssertionError("no keyword \"" + want + "\" among " + options));
        }

        @Override
        public Object vote(final SpellAbility sa, final String prompt, final List<Object> options,
                final com.google.common.collect.ListMultimap<Object, Player> votes, final Player forPlayer, final boolean optional) {
            choices.votedFor.add(forPlayer);
            if (!choices.votes.isEmpty()) {
                final Object want = choices.votes.remove(0);
                for (final Object o : options) {
                    if (o.equals(want) || want instanceof String && (o instanceof SpellAbility
                            ? ((SpellAbility) o).getDescription() : o.toString()).contains((String) want)) {
                        return o;
                    }
                }
                throw new AssertionError("no vote option " + want + " among " + options);
            }
            return super.vote(sa, prompt, options, votes, forPlayer, optional);
        }

        @Override
        public String chooseSomeType(final String kindOfType, final SpellAbility sa, final java.util.Collection<String> validTypes,
                final boolean isOptional) {
            choices.offeredTypes = new ArrayList<>(validTypes);
            return choices.type != null ? choices.type : super.chooseSomeType(kindOfType, sa, validTypes, isOptional);
        }

        @Override
        public String chooseCardName(final SpellAbility sa, final Predicate<forge.card.ICardFace> cpp, final String valid, final String message) {
            if (!choices.cardNames.isEmpty()) {
                return choices.cardNames.remove(0);
            }
            return choices.cardName != null ? choices.cardName : super.chooseCardName(sa, cpp, valid, message);
        }

        @Override
        public int chooseNumber(final SpellAbility sa, final String title, final int min, final int max) {
            return choices.number != null ? choices.number : super.chooseNumber(sa, title, min, max);
        }

        @Override
        public int chooseNumber(final SpellAbility sa, final String title, final int min, final int max, final Map<String, Object> params) {
            return choices.number != null ? choices.number : super.chooseNumber(sa, title, min, max, params);
        }

        @Override
        public int chooseNumberForKeywordCost(final SpellAbility sa, final forge.game.cost.Cost cost,
                final forge.game.keyword.KeywordInterface keyword, final String prompt, final int max) {
            return choices.number != null ? Math.min(choices.number, max) : super.chooseNumberForKeywordCost(sa, cost, keyword, prompt, max);
        }

        @Override
        public boolean payCostToPreventEffect(final forge.game.cost.Cost cost, final SpellAbility sa, final boolean alreadyPaid,
                final FCollectionView<Player> allPayers) {
            if (choices.payUnless == null) {
                return super.payCostToPreventEffect(cost, sa, alreadyPaid, allPayers);
            }
            if (!choices.payUnless || !forge.ai.ComputerUtilCost.canPayCost(cost, sa, player, true)) {
                return false;
            }
            return new forge.game.cost.CostPayment(cost, sa).payComputerCosts(new forge.ai.AiCostDecision(player, sa, true));
        }

        private <T extends GameEntity> List<T> pick(final Iterable<T> options, final int min, final int max) {
            final List<T> out = new ArrayList<>();
            for (final T o : options) {
                if (out.size() < max && choices.prefer.test(o)) {
                    out.add(o);
                }
            }
            for (final T o : options) {
                if (out.size() < min && !out.contains(o)) {
                    out.add(o);
                }
            }
            return out;
        }

        @Override
        public <T extends GameEntity> T chooseSingleEntityForEffect(final FCollectionView<T> optionList, final DelayedReveal delayedReveal,
                final SpellAbility sa, final String title, final boolean isOptional, final Player targetedPlayer, final Map<String, Object> params) {
            choices.lastChoiceTitle = title;
            choices.lastChoiceAsker = sa;
            choices.lastChoiceSource = forge.tbld.server.BrowserSeat.promptSource(getGame().getStack().getResolvingAbility());
            if (choices.prefer == null && choices.confirm != null && sa != null && sa.getApi() == ApiType.Play) {
                // The card a "play it" effect (madness, rebound) offers: the AI may decline a spell it thinks is poor
                return choices.confirm && !optionList.isEmpty() ? optionList.iterator().next() : null;
            }
            if (choices.prefer == null) {
                return super.chooseSingleEntityForEffect(optionList, delayedReveal, sa, title, isOptional, targetedPlayer, params);
            }
            final List<T> p = pick(optionList, isOptional ? 0 : 1, 1);
            return p.isEmpty() ? null : p.get(0);
        }

        @Override
        public <T extends GameEntity> List<T> chooseEntitiesForEffect(final FCollectionView<T> optionList, final int min, final int max,
                final DelayedReveal delayedReveal, final SpellAbility sa, final String title, final Player targetedPlayer, final Map<String, Object> params) {
            if (choices.prefer == null) {
                return super.chooseEntitiesForEffect(optionList, min, max, delayedReveal, sa, title, targetedPlayer, params);
            }
            return pick(optionList, min, max);
        }

        @Override
        public CardCollectionView chooseCardsForEffect(final CardCollectionView sourceList, final SpellAbility sa, final String title,
                final int min, final int max, final boolean isOptional, final Map<String, Object> params) {
            if (choices.prefer == null) {
                return super.chooseCardsForEffect(sourceList, sa, title, min, max, isOptional, params);
            }
            return new CardCollection(pick(sourceList, isOptional ? 0 : min, max));
        }

        @Override
        public CardCollectionView choosePermanentsToSacrifice(final SpellAbility sa, final int min, final int max,
                final CardCollectionView validTargets, final String message) {
            if (choices.prefer == null) {
                return super.choosePermanentsToSacrifice(sa, min, max, validTargets, message);
            }
            return new CardCollection(pick(validTargets, min, max));
        }

        @Override
        public CardCollection chooseCardsToDiscardFrom(final Player p, final SpellAbility sa, final CardCollection validCards,
                final int min, final int max, final DelayedReveal delayedReveal) {
            if (choices.prefer == null) {
                return super.chooseCardsToDiscardFrom(p, sa, validCards, min, max, delayedReveal);
            }
            return new CardCollection(pick(validCards, min, max));
        }

        /** "Chooses X cards from their hand" (Extract Brain): the preferred cards, else the AI's. */
        @Override
        public CardCollectionView chooseCardsToRevealFromHand(final int min, final int max, final CardCollectionView valid) {
            if (choices.prefer == null) {
                return super.chooseCardsToRevealFromHand(min, max, valid);
            }
            return new CardCollection(pick(valid, min, max));
        }

        /** "Discards N cards unless they discard a card of the type" (Wrench Mind): confirm false declines the type. */
        @Override
        public CardCollectionView chooseCardsToDiscardUnlessType(final int num, final CardCollectionView hand, final String[] uTypes,
                final SpellAbility sa) {
            if (choices.confirm == null || choices.confirm) {
                return super.chooseCardsToDiscardUnlessType(num, hand, uTypes, sa);
            }
            return new CardCollection(choices.prefer == null ? new ArrayList<>(hand).subList(0, Math.min(num, hand.size()))
                    : pick(hand, num, num));
        }

        @Override
        public Card chooseSingleCardForZoneChange(final ZoneType destination, final List<ZoneType> origin, final SpellAbility sa,
                final CardCollection fetchList, final DelayedReveal delayedReveal, final String selectPrompt, final boolean isOptional,
                final Player decider) {
            if (choices.prefer == null) {
                return super.chooseSingleCardForZoneChange(destination, origin, sa, fetchList, delayedReveal, selectPrompt, isOptional, decider);
            }
            final List<Card> p = pick(fetchList, isOptional ? 0 : 1, 1);
            return p.isEmpty() ? null : p.get(0);
        }

        @Override
        public List<Card> chooseCardsForZoneChange(final ZoneType destination, final List<ZoneType> origin, final SpellAbility sa,
                final CardCollection fetchList, final int min, final int max, final DelayedReveal delayedReveal, final String selectPrompt,
                final Player decider) {
            if (choices.prefer == null) {
                return super.chooseCardsForZoneChange(destination, origin, sa, fetchList, min, max, delayedReveal, selectPrompt, decider);
            }
            return pick(fetchList, min, max);
        }

        /** Targets of an ability an effect activates (Spirited): {@link Choices#targets} when set. */
        @Override
        public boolean chooseTargetsFor(final SpellAbility currentAbility) {
            if (choices.targets == null) {
                return super.chooseTargetsFor(currentAbility);
            }
            setTargets(currentAbility, choices.targets);
            return true;
        }

        /** A spell cast by an effect (rebound, madness, cascade): cast when confirm is true, with the given targets. */
        @Override
        public boolean playSaFromPlayEffect(final SpellAbility tgtSA) {
            if (choices.confirm == null) {
                return super.playSaFromPlayEffect(tgtSA);
            }
            if (!choices.confirm) {
                return false;
            }
            if (choices.xValue != null) {
                tgtSA.setXManaCostPaid(choices.xValue);
            }
            if (choices.targets != null) {
                tgtSA.setActivatingPlayer(player);
                setTargets(tgtSA, choices.targets);
            } else if (!getAi().doTrigger(tgtSA, true)) {
                return false; // the AI found no targets
            }
            return ComputerUtil.playStack(tgtSA, player, getGame());
        }

        @Override
        public forge.game.card.CounterType chooseCounterType(final List<forge.game.card.CounterType> options, final SpellAbility sa,
                final String prompt, final Map<String, Object> params) {
            choices.offeredCounters = options.stream().map(forge.game.card.CounterType::toString).collect(java.util.stream.Collectors.toList());
            if (choices.counterType != null) {
                for (final forge.game.card.CounterType t : options) {
                    if (t.toString().equalsIgnoreCase(choices.counterType)) {
                        return t;
                    }
                }
            }
            return super.chooseCounterType(options, sa, prompt, params);
        }

        @Override
        public void declareAttackers(final Player attacker, final forge.game.combat.Combat combat) {
            if (choices.attackers == null) {
                super.declareAttackers(attacker, combat);
                return;
            }
            for (final Card c : choices.attackers) {
                combat.addAttacker(getGame().getCardState(c), attacker.getWeakestOpponent());
            }
        }

        @Override
        public void declareBlockers(final Player defender, final forge.game.combat.Combat combat) {
            if (choices.blocks == null) {
                super.declareBlockers(defender, combat);
                return;
            }
            choices.blocks.forEach((b, a) -> combat.addBlocker(getGame().getCardState(a), getGame().getCardState(b)));
        }

        @Override
        public forge.game.spellability.TargetChoices chooseNewTargetsFor(final SpellAbility ability,
                final Predicate<forge.game.GameObject> filter, final boolean optional) {
            if (choices.newTargets == null) {
                return super.chooseNewTargetsFor(ability, filter, optional);
            }
            final SpellAbility sa = ability.isWrapper() ? ((WrappedAbility) ability).getWrappedAbility() : ability;
            sa.resetTargets();
            choices.newTargets.forEach(t -> sa.getTargets().add(t));
            return sa.getTargets();
        }

        @Override
        public CardCollectionView orderMoveToZoneList(final CardCollectionView cards, final ZoneType destinationZone,
                final SpellAbility source) {
            if (choices.order == null) {
                return super.orderMoveToZoneList(cards, destinationZone, source);
            }
            final List<Card> out = new ArrayList<>(cards);
            out.sort(java.util.Comparator.comparingInt(c -> choices.order.indexOf(c.getName())));
            return new CardCollection(out);
        }

        @Override
        public void orderAndPlaySimultaneousSa(final List<SpellAbility> activePlayerSAs) {
            if (choices.targets == null && choices.modes.isEmpty()) {
                super.orderAndPlaySimultaneousSa(activePlayerSAs);
                return;
            }
            final List<SpellAbility> rest = new ArrayList<>();
            for (final SpellAbility sa : activePlayerSAs) {
                if (!sa.isTrigger() || sa.isCopied()) {
                    rest.add(sa);
                    continue;
                }
                if (sa.getApi() == ApiType.Charm && !CharmEffect.makeChoices(sa)) {
                    continue;
                }
                if (choices.targets != null) {
                    setTargets(sa, choices.targets);
                }
                ComputerUtil.playStack(sa, player, getGame());
            }
            if (!rest.isEmpty()) {
                super.orderAndPlaySimultaneousSa(rest);
            }
        }
    }

    /** Adds the card, and updates the game's last known state so effects counting the zone see it. */
    @Override
    protected Card addCardToZone(final String name, final Player p, final ZoneType zone) {
        final Card c = super.addCardToZone(name, p, zone);
        p.getGame().copyLastState();
        return c;
    }

    @Override
    protected Card addToken(final String name, final Player p) {
        final Card c = super.addToken(name, p);
        p.getGame().copyLastState();
        return c;
    }

    /** Prints the game log of a failed test. */
    @org.testng.annotations.AfterMethod
    public void printLogOnFailure(final org.testng.ITestResult result) {
        if (!result.isSuccess() && game != null) {
            System.out.println("---- game log of " + result.getName());
            game.getGameLog().getAllEntries().forEach(e -> System.out.println("  " + e.type() + ": " + e.message()));
        }
    }

    /** Each targeting part of the spell ability takes those of the targets it can target. */
    static void setTargets(final SpellAbility sa, final List<? extends forge.game.GameObject> targets) {
        for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
            if (s.usesTargeting()) {
                s.resetTargets();
                for (final forge.game.GameObject e : targets) {
                    if (s.canTarget(e) && s.getTargets().size() < s.getMaxTargets()) {
                        s.getTargets().add(e);
                    }
                }
                if (s.isDividedAsYouChoose() && !s.getTargets().isEmpty()) {
                    // divided as the player chooses: the whole amount split evenly, the rest to the first target
                    final int total = forge.game.ability.AbilityUtils.calculateAmount(s.getHostCard(), s.getParam("DividedAsYouChoose"), s);
                    final int n = s.getTargets().size();
                    int i = 0;
                    for (final forge.game.GameObject t : s.getTargets().getTargetEntities()) {
                        s.addDividedAllocation(t, total / n + (i++ == 0 ? total % n : 0));
                    }
                }
            }
        }
    }

    protected void newGame() {
        game = initAndCreateGame();
        for (final Player p : game.getPlayers()) {
            p.dangerouslySetController(new Controller(game, p));
        }
        me = game.getPlayers().get(1);
        opp = game.getPlayers().get(0);
        // Enough to draw from while turns pass
        for (final Player p : game.getPlayers()) {
            for (int i = 0; i < 10; i++) {
                addCardToZone("Woolly Thoctar", p, ZoneType.Library);
            }
        }
    }

    /** The choices the test makes for this player (in place of the AI). */
    protected static Choices choices(final Player p) {
        return ((Controller) p.getController()).choices;
    }

    protected List<Card> lands(final String name, final int n, final Player p) {
        return addCards(name, n, p);
    }

    /** A creature that entered the battlefield (its triggers resolved) and can attack or tap. */
    protected Card creature(final String name, final Player p) {
        final Card c = enter(name, p);
        c.setSickness(false);
        return c;
    }

    /** Puts a card from the hand into play as if it resolved, then resolves its triggers. */
    protected Card enter(final String name, final Player p) {
        final Card c = addCardToZone(name, p, ZoneType.Hand);
        final Card inPlay = game.getAction().moveToPlay(c, null, null);
        game.copyLastState(); // so leaving play later is seen (dies triggers use the last known state)
        resolve();
        return inPlay;
    }

    protected Card hand(final String name, final Player p) {
        return addCardToZone(name, p, ZoneType.Hand);
    }

    protected Card grave(final String name, final Player p) {
        return addCardToZone(name, p, ZoneType.Graveyard);
    }

    /** Puts cards on top of the library, so the last one named is drawn first. */
    protected void library(final Player p, final String... names) {
        for (final String n : names) {
            final Card c = createCard(n, p);
            c.setGameTimestamp(game.getNextTimestamp());
            p.getZone(ZoneType.Library).add(c, 0);
        }
        game.copyLastState();
    }

    /**
     * Resolves everything on the stack, triggered abilities included, without leaving the step;
     * state-based actions (creatures with lethal damage dying) and static abilities are checked first.
     */
    protected void resolve() {
        for (int i = 0; i < 100 && !game.isGameOver(); i++) {
            game.getTriggerHandler().collectTriggerForWaiting();
            game.getTriggerHandler().runWaitingTriggers();
            game.getAction().checkStateEffects(true);
            game.getTriggerHandler().runWaitingTriggers();
            game.getStack().addAllTriggeredAbilitiesToStack();
            if (game.getStack().isEmpty()) {
                return;
            }
            game.getPhaseHandler().mainLoopStep();
        }
    }

    /** Casts or activates the spell ability, paying with the player's mana sources, then resolves the stack. */
    protected void cast(final Player p, final SpellAbility sa, final Consumer<SpellAbility> targets) {
        sa.setActivatingPlayer(p);
        AssertJUnit.assertTrue("could not cast " + sa, ComputerUtil.handlePlayingSpellAbility(p, sa, targets));
        resolve();
    }

    /** Casts the card's first spell ability with these targets (on the first part of it that targets). */
    protected void cast(final Card c, final forge.game.GameObject... targets) {
        cast(c.getController(), current(c).getFirstSpellAbility(), targeting(targets));
    }

    /** Activates the card's ability whose description contains the text, with these targets. */
    protected void activate(final Card c, final String text, final forge.game.GameObject... targets) {
        cast(c.getController(), ability(current(c), text), targeting(targets));
    }

    /** The card's activated (or other non-spell) ability whose description contains the text. */
    protected static SpellAbility ability(final Card c, final String text) {
        return c.getAllSpellAbilities().stream().filter(sa -> !sa.isSpell() && sa.getDescription().contains(text)).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no ability \"" + text + "\": " + c.getAllSpellAbilities()));
    }

    /** Puts each target on the first part of the spell ability that can target it. */
    protected static Consumer<SpellAbility> targeting(final forge.game.GameObject... targets) {
        return sa -> {
            for (final forge.game.GameObject t : targets) {
                for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
                    if (s.usesTargeting() && s.canTarget(t) && s.getTargets().size() < s.getMaxTargets()) {
                        s.getTargets().add(t);
                        break;
                    }
                }
            }
        };
    }

    /** Puts the spell ability on the stack (paid, with these targets) without resolving it. */
    protected SpellAbility put(final Player p, final SpellAbility sa, final Consumer<SpellAbility> targets) {
        sa.setActivatingPlayer(p);
        AssertJUnit.assertTrue("could not cast " + sa, ComputerUtil.handlePlayingSpellAbility(p, sa, targets));
        return sa;
    }

    /** Plays a mana ability (no stack). */
    protected void mana(final Card c, final String text) {
        final SpellAbility sa = c.getManaAbilities().stream().filter(m -> text == null || m.getDescription().contains(text)).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no mana ability " + text));
        sa.setActivatingPlayer(c.getController());
        AssertJUnit.assertTrue("could not play " + sa, ComputerUtil.playNoStack(c.getController(), sa, game, true));
        resolve();
    }

    /** The card's spell with this alternative cost (flashback, escape, spectacle, ...) from where it is now. */
    protected SpellAbility alternative(final Card c, final Predicate<SpellAbility> which) {
        return alternative(c.getOwner(), c, which);
    }

    /** The spell or ability of the card, for this player, that matches (casting another player's card, say). */
    protected SpellAbility alternative(final Player p, final Card c, final Predicate<SpellAbility> which) {
        return current(c).getAllPossibleAbilities(p, false).stream().filter(which).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no such spell or ability for " + p));
    }

    /** The card's first spell with all its optional costs (kicker, buyback, ...) paid. */
    protected static SpellAbility withOptionalCosts(final Card c) {
        return forge.game.GameActionUtil.addOptionalCosts(c.getFirstSpellAbility(),
                forge.game.GameActionUtil.getOptionalCostValues(c.getFirstSpellAbility()));
    }

    protected static void untapAll(final Player p) {
        p.getCardsIn(ZoneType.Battlefield).forEach(c -> c.setTapped(false));
    }

    /** Deals damage from the source to the target, as combat damage or not, then resolves triggers. */
    protected void damage(final Card source, final GameEntity target, final int n, final boolean combat) {
        final forge.game.card.CardDamageTable table = new forge.game.card.CardDamageTable();
        table.put(source, target, n);
        game.getAction().dealDamage(combat, table, new forge.game.card.CardDamageTable(), new forge.game.GameEntityCounterTable(), null);
        resolve();
    }

    /** These creatures of the active player attack the opponent, unblocked unless blocks are given; play stops in main 2. */
    protected void attack(final Player p, final Map<Card, Card> blocks, final Card... attackers) {
        choices(p).attackers = List.of(attackers);
        for (final Player o : p.getOpponents()) {
            choices(o).blocks = blocks == null ? Map.of() : blocks;
        }
        playUntil(p, PhaseType.MAIN2);
        choices(p).attackers = List.of();
        for (final Player o : p.getOpponents()) {
            choices(o).blocks = Map.of();
        }
    }

    protected static boolean canBlock(final Card c) {
        return forge.game.combat.CombatUtil.canBlock(c);
    }

    protected void discard(final Player p, final Card c) {
        p.discard(c, null, true, forge.game.ability.AbilityKey.newMap());
        resolve();
    }

    protected static int p1p1(final Card c) {
        return c.getCounters(CounterEnumType.P1P1);
    }

    protected static int m1m1(final Card c) {
        return c.getCounters(CounterEnumType.M1M1);
    }

    protected Card current(final Card c) {
        return game.getCardState(c);
    }

    protected boolean in(final Card c, final ZoneType z) {
        return current(c).isInZone(z);
    }

    protected List<Card> tokens(final Player p) {
        return CardLists.filter(p.getCardsIn(ZoneType.Battlefield), Card::isToken);
    }

    protected int count(final Player p, final ZoneType z) {
        return p.getCardsIn(z).size();
    }

    /** Plays (both players' AI acting) until the phase of this player's turn, then resolves its triggers. */
    protected void playUntil(final Player p, final PhaseType phase) {
        final forge.game.phase.PhaseHandler ph = game.getPhaseHandler();
        final PhaseType from = ph.getPhase();
        final int turn = ph.getTurn();
        int i = 0;
        // Leave the current step first
        while (!game.isGameOver() && ++i < 2000 && ph.getPhase() == from && ph.getTurn() == turn) {
            ph.mainLoopStep();
        }
        while (!game.isGameOver() && ++i < 4000 && !(ph.is(phase) && ph.isPlayerTurn(p))) {
            ph.mainLoopStep();
        }
        resolve();
    }

    /** Destroys the creature the way state-based actions do (lethal damage), so its dies triggers run. */
    protected void kill(final Card c) {
        current(c).setDamage(current(c).getNetToughness());
        resolve();
    }

    /** A dual land that lets the opponent draw (then exile a card at the next end step) and has "discard this: scry 2". */
    protected void opponentDrawLand(final String name, final String a, final String b) {
        opponentDrawLand(name, a, b, false);
    }

    /** As above; {@code looks}: discarding it looks at a player's hand instead of scrying. */
    protected void opponentDrawLand(final String name, final String a, final String b, final boolean looks) {
        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = true;
        final Card land = enter(name, me);
        choices(me).targets = null;
        AssertJUnit.assertEquals("the opponent drew", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("exiled a card from their hand at the end step", 1, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));
        final StringBuilder produced = new StringBuilder();
        for (final SpellAbility m : current(land).getManaAbilities()) {
            produced.append(m.getManaPart().getOrigProduced()).append('|');
        }
        AssertJUnit.assertTrue(produced.toString().contains(a) && produced.toString().contains(b));

        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = false;
        enter(name, me);
        AssertJUnit.assertEquals("declined: no draw", 0, count(opp, ZoneType.Hand));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("declined: nothing exiled", 0, count(opp, ZoneType.Exile));

        newGame();
        if (looks) {
            final Card secret = hand("Ornithopter", opp);
            final Card seen = hand(name, me);
            activate(seen, "Look at target player", opp);
            AssertJUnit.assertTrue("looked at the hand", forge.ai.AiCardMemory.isRememberedCard(me, secret, forge.ai.AiCardMemory.MemorySet.REVEALED_CARDS));
            AssertJUnit.assertTrue(in(seen, ZoneType.Graveyard));
            return;
        }
        final int[] scry = new int[1];
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onScry(final forge.game.event.GameEventScry e) {
                scry[0] += e.toTop() + e.toBottom();
            }
        });
        final Card c = hand(name, me);
        activate(c, "Scry");
        AssertJUnit.assertEquals("discard this: scry 2", 2, scry[0]);
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }
}
