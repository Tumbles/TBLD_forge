package forge.ai;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import com.google.common.collect.ImmutableSet;

import forge.card.MagicColor;
import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

/**
 * TBLD (Brett, 2026-12-16): how TumbleBot pilots a Myr combo deck. In TBLD the "mana Myr" give every Myr their
 * controller has their mana ability ("Myr you control have T: Add U"), Myr Galvanizer untaps each other Myr for
 * {1}, and Myr Propagator copies itself for {3}.
 * <ul>
 *   <li><b>Card choices</b> ({@link #pick}): when a card goes from the library or the graveyard to the hand or the
 *       battlefield, these rules, in this order, say which card is taken (a card put on top of the library counts as
 *       one put into the hand, Brett 2026-12-16; see {@link #ruleZone}):
 *       <ol>
 *         <li>no mana Myr and no Twisted Myr in hand or in play, but a mana Myr in the graveyard: Twisted Myr;</li>
 *         <li>no mana Myr in hand or in play: a mana Myr (onto the battlefield, not over a card of mana value 5 or
 *             more);</li>
 *         <li>a mana Myr, and at most one Myr Galvanizer in hand and in play together: Myr Galvanizer (onto the
 *             battlefield, not over a card of mana value 5 or more, unless exactly one Galvanizer is in play);</li>
 *         <li>to the hand, with a mana Myr and no Emrakul Unfathomable Will in hand or in play: Emrakul Unfathomable
 *             Will (mana value 3 or more);</li>
 *         <li>to the hand, with a mana Myr: a sorcery of mana value 3 or more.</li>
 *       </ol></li>
 *   <li><b>Infinite mana</b> ({@link #infiniteReady}, {@link #nextStep}): two Myr Galvanizers without summoning
 *       sickness, and other Myr without it that tap for two mana or more together. Then the Galvanizers are never
 *       tapped for mana; in the first main phase, while less than thirty mana floats, every other Myr is tapped for
 *       mana and a Galvanizer untaps them; with thirty or more, an untapped Myr Propagator copies itself (while fewer
 *       Myr are in play than the opponent's life plus their creatures plus seven: a hard limit, see {@link #atMyrLimit}) and a Galvanizer untaps it. A Galvanizer's untap is the last thing before combat.</li>
 *   <li><b>Spells before copies</b>: outside that loop, a Myr Propagator copies itself only when the AI casts
 *       nothing else (AiController leaves the copy out of the first choice).</li>
 *   <li><b>Lands</b> ({@link #artifactLandsFirst}): with a Myr in hand or in play, an artifact land is played before
 *       any other land.</li>
 * </ul>
 */
public final class MyrComboAi {
    public static final String GALVANIZER = "Myr Galvanizer";
    public static final String PROPAGATOR = "Myr Propagator";
    public static final String TWISTED = "Twisted Myr";
    public static final String EMRAKUL = "Emrakul Unfathomable Will";
    public static final Set<String> MANA_MYR = ImmutableSet.of("Copper Myr", "Gold Myr", "Iron Myr", "Leaden Myr",
            "Silver Myr", "Alloy Myr", "Palladium Myr");

    /** Mana floating before the loop stops making more. */
    static final int MANA_TARGET = 30;
    /** Activations of one ability in a turn before the loop gives up (a loop that does not go round as planned). */
    static final int SAFETY_LIMIT = 2000;
    /** A card of this mana value or more is not passed over for a Myr when a card is put onto the battlefield. */
    static final int HIGH_MANA_VALUE = 5;

    private MyrComboAi() {
    }

    /**
     * Whether TumbleBot's AI is deciding for the player: an AI opponent, or a person whose seat the TumbleBot button
     * handed to the AI (Brett, 2026-12-16: the same rules for both).
     */
    private static boolean isAi(final Player ai) {
        return ai != null && ai.getController() instanceof PlayerControllerAi;
    }

    public static boolean isManaMyr(final Card c) {
        return MANA_MYR.contains(c.getName());
    }

    public static boolean isMyr(final Card c) {
        return c.getType().hasCreatureType("Myr");
    }

    private static boolean named(final Card c, final String name) {
        return name.equals(c.getName());
    }

    /** Cards in the player's hand and on the battlefield under their control that match. */
    private static int countInHandOrPlay(final Player ai, final Predicate<Card> p) {
        int n = 0;
        for (final Card c : ai.getCardsIn(ZoneType.Hand)) {
            if (p.test(c)) {
                n++;
            }
        }
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (p.test(c)) {
                n++;
            }
        }
        return n;
    }

    private static int countInPlay(final Player ai, final Predicate<Card> p) {
        int n = 0;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (p.test(c)) {
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ card choices

    /**
     * The card the Myr rules take from {@code options} for a card that goes to {@code destination}, or null when no
     * rule applies (the AI then chooses as it would anyway). Only cards in the library or the graveyard count.
     */
    public static Card pick(final Player ai, final Iterable<Card> options, final ZoneType destination) {
        if (!isAi(ai) || options == null || (destination != ZoneType.Hand && destination != ZoneType.Battlefield)) {
            return null;
        }
        final CardCollection candidates = new CardCollection();
        for (final Card c : options) {
            if (c != null && (c.isInZone(ZoneType.Library) || c.isInZone(ZoneType.Graveyard))) {
                candidates.add(c);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        final boolean toHand = destination == ZoneType.Hand;
        final boolean hasManaMyr = countInHandOrPlay(ai, MyrComboAi::isManaMyr) > 0;

        // 1. a mana Myr only in the graveyard: Twisted Myr brings it back
        if (!hasManaMyr && countInHandOrPlay(ai, c -> named(c, TWISTED)) == 0) {
            boolean inGraveyard = false;
            for (final Card c : ai.getCardsIn(ZoneType.Graveyard)) {
                if (isManaMyr(c)) {
                    inGraveyard = true;
                    break;
                }
            }
            if (inGraveyard) {
                final Card twisted = best(candidates, c -> named(c, TWISTED));
                if (twisted != null) {
                    return twisted;
                }
            }
        }
        // 2. no mana Myr: one
        if (!hasManaMyr) {
            final Card myr = best(candidates, MyrComboAi::isManaMyr);
            if (myr != null && (toHand || !highOther(candidates, MyrComboAi::isManaMyr))) {
                return myr;
            }
            return null;
        }
        // 3. a mana Myr and at most one Galvanizer: a Galvanizer
        if (countInHandOrPlay(ai, c -> named(c, GALVANIZER)) <= 1) {
            final Card galvanizer = best(candidates, c -> named(c, GALVANIZER));
            if (galvanizer != null && (toHand || !highOther(candidates, c -> named(c, GALVANIZER))
                    || countInPlay(ai, c -> named(c, GALVANIZER)) == 1)) {
                return galvanizer;
            }
        }
        if (!toHand) {
            return null;
        }
        // 4. Emrakul Unfathomable Will
        if (countInHandOrPlay(ai, c -> named(c, EMRAKUL)) == 0) {
            final Card emrakul = best(candidates, c -> named(c, EMRAKUL) && c.getCMC() >= 3);
            if (emrakul != null) {
                return emrakul;
            }
        }
        // 5. a sorcery of mana value 3 or more
        return best(candidates, c -> c.isSorcery() && c.getCMC() >= 3);
    }

    /** Whether a card the rule does not ask for has mana value 5 or more. */
    private static boolean highOther(final CardCollection candidates, final Predicate<Card> asked) {
        for (final Card c : candidates) {
            if (!asked.test(c) && c.getCMC() >= HIGH_MANA_VALUE) {
                return true;
            }
        }
        return false;
    }

    private static Card best(final CardCollection candidates, final Predicate<Card> p) {
        final CardCollection matches = new CardCollection();
        for (final Card c : candidates) {
            if (p.test(c)) {
                matches.add(c);
            }
        }
        if (matches.isEmpty()) {
            return null;
        }
        return matches.size() == 1 ? matches.getFirst() : ComputerUtilCard.getBestAI(matches);
    }

    /**
     * The destination the card-choice rules go by: a card put on top of the library is chosen as if it went to the
     * hand (Brett, 2026-12-16). ChangeZone puts a card on top unless told otherwise; Dig puts it at the bottom.
     */
    public static ZoneType ruleZone(final SpellAbility sa, final ZoneType destination) {
        if (destination != ZoneType.Library || sa == null) {
            return destination;
        }
        final String pos = sa.getParam("LibraryPosition");
        final boolean top = pos == null ? sa.getApi() != ApiType.Dig : "0".equals(pos.trim());
        return top ? ZoneType.Hand : destination;
    }

    // ------------------------------------------------------------------ lands

    /** With a Myr in hand or in play, only the artifact lands of {@code lands}, when there is one. */
    public static CardCollection artifactLandsFirst(final Player ai, final CardCollection lands) {
        if (!isAi(ai) || lands == null || lands.size() < 2 || countInHandOrPlay(ai, MyrComboAi::isMyr) == 0) {
            return lands;
        }
        final CardCollection artifacts = new CardCollection();
        for (final Card land : lands) {
            if (land.isArtifact()) {
                artifacts.add(land);
            }
        }
        return artifacts.isEmpty() ? lands : artifacts;
    }

    // ------------------------------------------------------------------ infinite mana

    /** A Myr's mana ability that only taps it, or null. */
    private static List<SpellAbility> tapManaAbilities(final Card c) {
        final List<SpellAbility> out = new java.util.ArrayList<>();
        for (final SpellAbility m : c.getManaAbilities()) {
            if (m.getPayCosts() != null && m.getPayCosts().hasTapCost() && m.getPayCosts().getTotalMana().getCMC() == 0) {
                out.add(m);
            }
        }
        return out;
    }

    private static int manaFromTap(final Card c, final Player ai) {
        int most = 0;
        for (final SpellAbility m : tapManaAbilities(c)) {
            m.setActivatingPlayer(ai);
            most = Math.max(most, m.amountOfManaGenerated(true));
        }
        return most;
    }

    /** The Myr other than the Galvanizers that can be tapped for mana this turn. */
    private static CardCollection otherManaMyr(final Player ai) {
        final CardCollection out = new CardCollection();
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (c.isCreature() && isMyr(c) && !named(c, GALVANIZER) && !c.isSick() && !tapManaAbilities(c).isEmpty()) {
                out.add(c);
            }
        }
        return out;
    }

    private static SpellAbility ability(final Card c, final ApiType api) {
        for (final SpellAbility sa : c.getSpellAbilities()) {
            if (sa.isActivatedAbility() && !sa.isManaAbility() && sa.getApi() == api) {
                return sa;
            }
        }
        return null;
    }

    /**
     * Two Myr Galvanizers without summoning sickness, and other Myr without it that together tap for two mana or
     * more: each round of untapping makes more mana than the {1} it costs.
     */
    public static boolean infiniteReady(final Player ai) {
        if (!isAi(ai)) {
            return false;
        }
        int galvanizers = 0;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, GALVANIZER) && c.isCreature() && !c.isSick() && ability(c, ApiType.UntapAll) != null) {
                galvanizers++;
            }
        }
        if (galvanizers < 2) {
            return false;
        }
        int mana = 0;
        for (final Card c : otherManaMyr(ai)) {
            mana += manaFromTap(c, ai);
            if (mana >= 2) {
                return true;
            }
        }
        return false;
    }

    /**
     * Myr in play at which a Myr Propagator never copies itself again (Brett, 2026-12-16): the opponent's life total
     * plus the creatures they control plus seven (with several opponents, the largest of those numbers).
     */
    public static int myrLimit(final Player ai) {
        int most = 0;
        for (final Player opp : ai.getOpponents()) {
            if (opp.hasLost()) {
                continue;
            }
            most = Math.max(most, Math.max(0, opp.getLife()) + opp.getCreaturesInPlay().size());
        }
        return most + 7;
    }

    /** Whether the AI controls as many Myr as {@link #myrLimit}. */
    public static boolean atMyrLimit(final Player ai) {
        return countInPlay(ai, MyrComboAi::isMyr) >= myrLimit(ai);
    }

    /** Myr Propagator's "create a token that's a copy of this". */
    public static boolean isPropagatorCopy(final SpellAbility sa) {
        return sa != null && sa.getHostCard() != null && named(sa.getHostCard(), PROPAGATOR)
                && sa.getApi() == ApiType.CopyPermanent && sa.isActivatedAbility();
    }

    /** A Myr Galvanizer is never tapped for mana while the loop is on the table. */
    public static boolean keepsUntapped(final Player ai, final Card source) {
        if (source != null && !named(source, GALVANIZER) && isMyr(source) && source.isCreature()
                && source.isInZone(ZoneType.Battlefield) && tapLocked(ai)) {
            return true; // after the untap before combat no other Myr is tapped (Brett, 2026-12-16)
        }
        return source != null && named(source, GALVANIZER) && source.isInZone(ZoneType.Battlefield)
                && infiniteReady(ai);
    }

    /** Per player: {turn, 0 chosen / 1 on the stack or resolved} for the untap before combat. */
    private static final java.util.Map<Player, int[]> FINAL_LOCK = new java.util.WeakHashMap<>();

    /** From the moment the untap before combat is paid until the phase changes, no Myr but the Galvanizers taps. */
    public static boolean tapLocked(final Player ai) {
        final int[] lock = FINAL_LOCK.get(ai);
        if (lock == null) {
            return false;
        }
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        if (lock[0] != ph.getTurn() || ph.getRealPhase() != PhaseType.MAIN1) {
            FINAL_LOCK.remove(ai);
            return false;
        }
        if (lock[1] == 0 && ownLoopOnStack(ai)) {
            lock[1] = 1;
        }
        return lock[1] == 1;
    }

    /** Whether the Myr rules forbid {@code sa}: a tap ability of a Myr (not a Galvanizer) while the lock holds. */
    public static boolean tapLockForbids(final Player ai, final SpellAbility sa) {
        return sa != null && sa.isActivatedAbility() && sa.getHostCard() != null && keepsUntappedByLock(ai, sa.getHostCard())
                && sa.getPayCosts() != null && sa.getPayCosts().hasTapCost();
    }

    private static boolean keepsUntappedByLock(final Player ai, final Card c) {
        return !named(c, GALVANIZER) && isMyr(c) && c.isCreature() && c.isInZone(ZoneType.Battlefield) && tapLocked(ai);
    }

    /**
     * The next step of the Galvanizer loop in the AI's first main phase, or null: a Myr tapped for mana, a
     * Galvanizer's untap, or the Propagator's copy. {@code approve} is the AI's own check that it can be played.
     */
    public static SpellAbility nextStep(final Player ai, final Predicate<SpellAbility> approve) {
        if (!isAi(ai)) {
            return null;
        }
        final Game game = ai.getGame();
        final PhaseHandler ph = game.getPhaseHandler();
        // (Brett, 2026-12-16: not dependent on an empty stack; only the loop's own untap or copy waiting on it holds it back)
        if (ownLoopOnStack(ai) || !ph.isPlayerTurn(ai) || !ph.is(PhaseType.MAIN1) || !infiniteReady(ai) || tapLocked(ai)) {
            return null;
        }
        final int floating = ai.getManaPool().totalMana();
        final CardCollection others = otherManaMyr(ai);
        final Integer roundTurn = MANA_ROUND.get(ai);
        final boolean inRound = roundTurn != null && roundTurn == ph.getTurn();
        if (floating < MANA_TARGET || inRound) {
            // a mana round (it starts with less than thirty floating and is finished however much floats by then):
            // tap every other Myr for mana, then untap them all
            for (final Card c : others) {
                if (!c.isTapped()) {
                    final SpellAbility tap = manaAbility(ai, c);
                    if (tap != null && !RunawayLoop.exceeded(tap, SAFETY_LIMIT) && approve.test(tap)) {
                        MANA_ROUND.put(ai, ph.getTurn());
                        return tap;
                    }
                }
            }
            MANA_ROUND.remove(ai);
            return untap(ai, approve);
        }
        // thirty or more floating: the Dabblers make energy (under 22), or draw and discard an artifact land (22 or more)
        if (DABBLER_DREW.remove(ai) != null) {
            final SpellAbility afterDraw = untap(ai, approve, false); // a Galvanizer untaps the drawing Dabbler at once
            if (afterDraw != null) {
                return afterDraw;
            }
        }
        final SpellAbility dabbler = dabblerStep(ai, approve);
        if (dabbler != null) {
            if (dabbler.getApi() == ApiType.Draw) {
                DABBLER_DREW.put(ai, Boolean.TRUE);
            }
            return dabbler;
        }
        if (dabblerWanted(ai) && any(ai.getCardsIn(ZoneType.Battlefield), c -> named(c, "Myr Dabblers") && c.isTapped())) {
            final SpellAbility untapDabblers = untap(ai, approve, false); // the Galvanizer untaps them at once (Brett, 2026-12-16)
            if (untapDabblers != null) {
                return untapDabblers;
            }
        }
        // thirty or more floating at the start of a round: the Propagator copies itself, then it is untapped (no Myr is
        // tapped for mana in these rounds: the two sections of the combo are separate, Brett 2026-12-16)
        if (!atMyrLimit(ai)) {
            for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
                if (named(c, PROPAGATOR) && c.isCreature() && !c.isSick() && !c.isTapped()) {
                    final SpellAbility copy = ability(c, ApiType.CopyPermanent);
                    if (copy != null) {
                        copy.setActivatingPlayer(ai);
                        if (!RunawayLoop.exceeded(copy, SAFETY_LIMIT) && approve.test(copy)) {
                            return copy;
                        }
                    }
                }
            }
        }
        // the last thing before combat: the Myr are untapped
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (c.isTapped() && isMyr(c) && !named(c, GALVANIZER)) {
                return untap(ai, approve);
            }
        }
        return null;
    }

    /** The Dabblers' part of the loop (Brett, 2026-12-16), or null. */
    /** Players whose AI just drew with a Dabblers in the loop: the next step is the Galvanizer's untap. */
    private static final java.util.Map<Player, Boolean> DABBLER_DREW = new java.util.WeakHashMap<>();

    /** Per player: the turn in which the energy toggle was switched on (Brett, 2026-12-16); a new turn switches it off. */
    private static final java.util.Map<Player, Integer> ENERGY_TOGGLE = new java.util.WeakHashMap<>();

    /** On below 20 energy, off above 23, and off at the end of the turn it was switched on in. */
    private static boolean energyToggle(final Player ai) {
        final int energy = ai.getCounters(forge.game.card.CounterEnumType.ENERGY);
        final int turn = ai.getGame().getPhaseHandler().getTurn();
        final Integer on = ENERGY_TOGGLE.get(ai);
        if (on != null && on != turn) {
            ENERGY_TOGGLE.remove(ai);
        }
        if (energy > 23) {
            ENERGY_TOGGLE.remove(ai);
        } else if (energy < 20) {
            ENERGY_TOGGLE.put(ai, turn);
        }
        return ENERGY_TOGGLE.containsKey(ai);
    }

    private static boolean dabblerWanted(final Player ai) {
        if (energyToggle(ai)) {
            return true; // make energy
        }
        if (ai.getCounters(forge.game.card.CounterEnumType.ENERGY) < 22) {
            return false;
        }
        boolean artifactLand = false;
        int lands = 0;
        for (final Card c : ai.getCardsIn(ZoneType.Hand)) {
            artifactLand |= c.isLand() && c.isArtifact();
            lands += c.isLand() ? 1 : 0;
        }
        return artifactLand || lands >= 2; // (Brett, 2026-12-16: an artifact land or two lands in hand)
    }

    private static boolean any(final Iterable<Card> cards, final Predicate<Card> p) {
        for (final Card c : cards) {
            if (p.test(c)) {
                return true;
            }
        }
        return false;
    }

    private static SpellAbility dabblerStep(final Player ai, final Predicate<SpellAbility> approve) {
        if (!dabblerWanted(ai)) {
            return null;
        }
        final boolean draw = !energyToggle(ai);
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, "Myr Dabblers") && c.isCreature() && !c.isSick() && !c.isTapped()) {
                final SpellAbility sa = ability(c, draw ? ApiType.Draw : ApiType.PutCounter);
                if (sa != null) {
                    sa.setActivatingPlayer(ai);
                    if (!RunawayLoop.exceeded(sa, SAFETY_LIMIT) && approve.test(sa)) {
                        return sa;
                    }
                }
            }
        }
        return null;
    }

    /** The turn in which a player's AI is in the middle of a round of tapping every other Myr for mana. */
    private static final java.util.Map<Player, Integer> MANA_ROUND = new java.util.WeakHashMap<>();

    /** Whether this player's AI chooses its first main phase plays as if in the second: it controls a Myr Galvanizer. */
    public static boolean spendsBeforeCombat(final Player ai) {
        if (!isAi(ai) || !ai.getGame().getStack().isEmpty() || !ai.getGame().getPhaseHandler().isPlayerTurn(ai)
                || ai.getGame().getPhaseHandler().getPhase() != PhaseType.MAIN1) {
            return false;
        }
        return countInPlay(ai, c -> named(c, GALVANIZER) && c.isCreature()) > 0;
    }

    /**
     * The last thing before combat (Brett, 2026-12-16): with an untapped Galvanizer that can pay for its untap and a
     * tapped Myr, the Galvanizer untaps them once, whatever the combo's state.
     */
    public static SpellAbility lastUntapBeforeCombat(final Player ai, final Predicate<SpellAbility> approve) {
        if (!isAi(ai)) {
            return null;
        }
        final Game game = ai.getGame();
        final PhaseHandler ph = game.getPhaseHandler();
        if (!game.getStack().isEmpty() || !ph.isPlayerTurn(ai) || ph.getPhase() != PhaseType.MAIN1) {
            return null;
        }
        if (tapLocked(ai)) {
            return null;
        }
        boolean tappedMyr = false;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (c.isCreature() && isMyr(c) && !named(c, GALVANIZER) && c.isTapped()) {
                tappedMyr = true;
            }
        }
        if (!tappedMyr) {
            return null; // (Brett, 2026-12-16: this untap is exempt from the one-tapped-Myr ban)
        }
        final SpellAbility last = untap(ai, approve, false);
        if (last != null) {
            FINAL_LOCK.put(ai, new int[] {ph.getTurn(), 0});
        }
        return last;
    }

    /**
     * A Galvanizer's untap is pointless when the only tapped Myr (Galvanizers not counted) cannot tap for two mana
     * (Brett, 2026-12-16): the {1} it costs is all the untap gives back.
     */
    public static boolean pointlessUntap(final Player ai) {
        Card only = null;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (c.isCreature() && isMyr(c) && !named(c, GALVANIZER) && c.isTapped()) {
                if (only != null) {
                    return false;
                }
                only = c;
            }
        }
        return only != null && manaFromTap(only, ai) < 2;
    }

    /** The AI's own Galvanizer untap or Propagator copy is on the stack: its result is waited for. */
    private static boolean ownLoopOnStack(final Player ai) {
        for (final forge.game.spellability.SpellAbilityStackInstance si : ai.getGame().getStack()) {
            final SpellAbility sa = si.getSpellAbility();
            if (sa != null && ai.equals(si.getActivatingPlayer()) && sa.getHostCard() != null
                    && ((named(sa.getHostCard(), GALVANIZER) && sa.getApi() == ApiType.UntapAll) || isPropagatorCopy(sa))) {
                return true;
            }
        }
        return false;
    }

    /** An untapped Galvanizer's untap, or null. */
    private static SpellAbility untap(final Player ai, final Predicate<SpellAbility> approve) {
        return untap(ai, approve, true);
    }

    private static SpellAbility untap(final Player ai, final Predicate<SpellAbility> approve, final boolean banPointless) {
        if (banPointless && pointlessUntap(ai)) {
            return null;
        }
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, GALVANIZER) && c.isCreature() && !c.isSick() && !c.isTapped()) {
                final SpellAbility sa = ability(c, ApiType.UntapAll);
                if (sa != null) {
                    sa.setActivatingPlayer(ai);
                    if (!RunawayLoop.exceeded(sa, SAFETY_LIMIT) && approve.test(sa)) {
                        return sa;
                    }
                }
            }
        }
        return null;
    }

    /** The Myr's mana ability for the colour the pool has least of (with several mana Myr, each grants one). */
    private static SpellAbility manaAbility(final Player ai, final Card c) {
        SpellAbility chosen = null;
        int fewest = Integer.MAX_VALUE;
        for (final SpellAbility m : tapManaAbilities(c)) {
            m.setActivatingPlayer(ai);
            int have = 0;
            final String produced = m.getManaPart() == null ? "" : m.getManaPart().getOrigProduced();
            if (produced.length() == 1 && "WUBRG".contains(produced)) {
                have = ai.getManaPool().getAmountOfColor(MagicColor.fromName(produced.charAt(0)));
            } else if (!"C".equals(produced)) {
                have = Integer.MAX_VALUE - 1; // a choice of colours: when nothing else is offered
            }
            if (have < fewest) {
                fewest = have;
                chosen = m;
            }
        }
        return chosen;
    }
}
