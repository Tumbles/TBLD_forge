package forge.ai;

import java.util.HashSet;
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
 *         <li>no mana Myr in hand or in play: a mana Myr (onto the battlefield, not over a card of mana value 5 or
 *             more);</li>
 *         <li>a mana Myr, and at most one Myr Galvanizer in hand and in play together: Myr Galvanizer (onto the
 *             battlefield, not over a card of mana value 5 or more, unless exactly one Galvanizer is in play);</li>
 *         <li>to the hand, with a mana Myr and no Emrakul Unfathomable Will in hand or in play: Emrakul Unfathomable
 *             Will (mana value 3 or more);</li>
 *         <li>to the hand, with a mana Myr: a sorcery of mana value 3 or more.</li>
 *       </ol>
 *       (The list in {@link #ranked} is the current one, for a Galvanizer Combo decklist only: Brett, 2026-12-18 and 2026-12-30.)</li>
 *   <li><b>Infinite mana with a pair of Myr Galvanizers</b> (Mana Round and Action Round; {@link #galvanizerPairReady}, {@link #galvanizerPairNextStep}): two Myr Galvanizers without summoning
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
    static final int GALVANIZER_PAIR_MANA_TARGET = 30;
    /** Mana of each colour a Copper, Leaden, Gold, Silver, Iron or Alloy Myr makes the loop wait for (Brett, 2026-12-21). */
    static final int GALVANIZER_PAIR_COLOUR_TARGET = 6;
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

    /** A Myr card; Changelings count (Brett, 2026-12-18). */
    public static boolean isMyr(final Card c) {
        return c.getType().hasCreatureType("Myr");
    }

    /**
     * (Brett, 2026-12-30) A permanent whose abilities can't be activated now: summoning sick, or under something like Arrest
     * or Magus of Silent Stone. Every rule that cares about summoning sickness cares about this.
     */
    public static boolean cantAct(final Card c) {
        if (c.isSick()) {
            return true;
        }
        final Player owner = c.getController();
        if (owner == null) {
            return false;
        }
        boolean any = false;
        for (final SpellAbility sa : com.google.common.collect.Iterables.concat(c.getSpellAbilities(), c.getManaAbilities())) {
            if (sa.isActivatedAbility() || sa.isManaAbility()) {
                any = true;
                if (forge.game.staticability.StaticAbilityCantBeCast.cantBeActivatedAbility(sa, c, owner)) {
                    return true;
                }
            }
        }
        if (!any) { // no ability of its own: one it could be given (a mana Myr's) is checked instead
            final SpellAbility probe = forge.game.ability.AbilityFactory.getAbility("AB$ Mana | Cost$ T | Produced$ C", c);
            return probe != null && forge.game.staticability.StaticAbilityCantBeCast.cantBeActivatedAbility(probe, c, owner);
        }
        return false;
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
        if (!isAi(ai) || options == null || (destination != ZoneType.Hand && destination != ZoneType.Battlefield)
                || !MyrPilotAi.galvanizerComboDecklist(ai)) {
            return null; // the list is for a Galvanizer Combo decklist (Brett, 2026-12-18)
        }
        final CardCollection candidates = new CardCollection();
        for (final Card c : MyrPilotAi.optionFilter(ai, options, destination)) {
            if (c != null && (c.isInZone(ZoneType.Library) || c.isInZone(ZoneType.Graveyard))) {
                candidates.add(c);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        return ranked(ai, candidates, destination == ZoneType.Hand, Integer.MAX_VALUE);
    }

    /**
     * The choose list itself (Brett, 2026-12-18; 2026-12-30: Unbidden Recollection, fog effects and the second Galvanizer
     * moved here from the return list). Only rules numbered {@code limit} or less are tried.
     */
    private static Card ranked(final Player ai, final CardCollection candidates, final boolean toHand, final int limit) {
        final boolean hasManaMyr = countInHandOrPlay(ai, MyrComboAi::isManaMyr) > 0;
        final int lands = countLandsInHandOrPlay(ai);
        final boolean controlsManaMyr = countInPlay(ai, MyrComboAi::isManaMyr) > 0;
        final int creatures = countCreaturesInHandOrPlay(ai);

        // 1. Emrakul Unfathomable Will, to play only
        if (!toHand) {
            final Card emrakul = best(candidates, c -> named(c, EMRAKUL));
            if (emrakul != null) {
                return emrakul;
            }
        }
        // 2. a Galvanizer, with exactly one in play and none in hand (Brett, 2026-12-30, from the return list)
        if (limit >= 2 && countInPlay(ai, c -> named(c, GALVANIZER)) == 1 && countInHand(ai, c -> named(c, GALVANIZER)) == 0) {
            final Card galvanizer = best(candidates, c -> named(c, GALVANIZER));
            if (galvanizer != null) {
                return galvanizer;
            }
        }
        // 3. an Isochron Scepter, with a flash sorcery card of mana value 2 or less in hand, while none is in hand or in play (no X in its cost)
        if (limit >= 3 && countInHandOrPlay(ai, c -> named(c, MyrPilotAi.SCEPTER)) == 0
                && any(ai.getCardsIn(ZoneType.Hand), c -> MyrPilotAi.isFlashSorcery(c) && c.getCMC() <= 2 && !MyrPilotAi.hasX(c))) {
            final Card scepter = best(candidates, c -> named(c, MyrPilotAi.SCEPTER));
            if (scepter != null) {
                return scepter;
            }
        }
        // 4. a flash sorcery of mana value 2 without X in its cost, with a Scepter in hand and fewer than two cards in hand to imprint
        if (limit >= 4 && countInHand(ai, c -> named(c, MyrPilotAi.SCEPTER)) > 0 && countInHand(ai, MyrPilotAi::imprintable) < 2) {
            final Card flash = best(candidates, c -> MyrPilotAi.isFlashSorcery(c) && c.getCMC() == 2 && !MyrPilotAi.hasX(c));
            if (flash != null) {
                return flash;
            }
        }
        // 5. no mana Myr: one
        if (limit >= 5 && !hasManaMyr) {
            final Card myr = best(candidates, MyrComboAi::isManaMyr);
            if (myr != null) {
                return toHand || !highOther(candidates, MyrComboAi::isManaMyr) ? myr : null;
            }
        }
        // 6. a mana Myr and at most one Galvanizer: a Galvanizer
        if (limit >= 6 && hasManaMyr && countInHandOrPlay(ai, c -> named(c, GALVANIZER)) <= 1) {
            final Card galvanizer = best(candidates, c -> named(c, GALVANIZER));
            if (galvanizer != null && (toHand || !highOther(candidates, c -> named(c, GALVANIZER))
                    || countInPlay(ai, c -> named(c, GALVANIZER)) == 1)) {
                return galvanizer;
            }
        }
        // 7. Emrakul Unfathomable Will
        if (limit >= 7 && hasManaMyr && countInHandOrPlay(ai, c -> named(c, EMRAKUL)) == 0) {
            final Card emrakul = best(candidates, c -> named(c, EMRAKUL) && c.getCMC() >= 3);
            if (emrakul != null) {
                return emrakul;
            }
        }
        // 8. a sorcery of mana value 3 or more
        if (limit >= 8 && hasManaMyr) {
            final Card sorcery = best(candidates, c -> c.isSorcery() && c.getCMC() >= 3);
            if (sorcery != null) {
                return sorcery;
            }
        }
        // 9. a land, with no mana Myr in play and fewer than three lands in hand and in play
        final Card fewLands = limit >= 9 && !controlsManaMyr && lands < 3 ? best(candidates, Card::isLand) : null;
        if (fewLands != null) {
            return fewLands;
        }
        // 10. a creature card with power 3 or more, or a legendary card
        final Card big = limit >= 10 ? best(candidates, c -> c.isCreature() && c.getNetPower() >= 3 || c.getType().isLegendary()) : null;
        if (big != null) {
            return big;
        }
        // 11. a land, with no mana Myr in play and fewer than five lands in hand and in play
        final Card someLands = limit >= 11 && !controlsManaMyr && lands < 5 ? best(candidates, Card::isLand) : null;
        if (someLands != null) {
            return someLands;
        }
        // 12. Depleted Weald
        final Card weald = limit >= 12 ? best(candidates, c -> named(c, MyrPilotAi.DEPLETED_WEALD)) : null;
        if (weald != null) {
            return weald;
        }
        // 13. a fog effect (Brett, 2026-12-30, from the return list)
        final Card fog = limit >= 13 ? best(candidates, MyrPilotAi::isFog) : null;
        if (fog != null) {
            return fog;
        }
        // 14. a creature card, with fewer than three creature cards in hand and creatures in play
        final Card creature = limit >= 14 && creatures < 3 ? best(candidates, Card::isCreature) : null;
        if (creature != null) {
            return creature;
        }
        if (limit < 15) {
            return null;
        }
        // 15. Unbidden Recollection, only while a card in the graveyard is taken by one of the rules above (Brett, 2026-12-30)
        final Card recollection = best(candidates, c -> named(c, MyrPilotAi.RECOLLECTION));
        if (recollection != null) {
            final CardCollection yard = new CardCollection();
            for (final Card c : ai.getCardsIn(ZoneType.Graveyard)) {
                if (c != recollection && !named(c, MyrPilotAi.RECOLLECTION)) {
                    yard.add(c);
                }
            }
            if (!yard.isEmpty() && ranked(ai, yard, true, 14) != null) {
                return recollection;
            }
        }
        // 16. Combine Concourse, with two or more creature cards in hand and creatures in play
        final Card concourse = best(candidates, c -> named(c, ConcourseAi.CONCOURSE));
        if (creatures >= 2 && concourse != null) {
            return concourse;
        }
        // 17. a sorcery
        final Card anySorcery = best(candidates, Card::isSorcery);
        if (anySorcery != null) {
            return anySorcery;
        }
        // 18. Combine Concourse
        if (concourse != null) {
            return concourse;
        }
        // 19. a double-faced card
        final Card dfc = best(candidates, c -> c.isTransformable() || c.isModal());
        if (dfc != null) {
            return dfc;
        }
        // 20. a nonland card
        return best(candidates, c -> !c.isLand());
    }

    private static int countInHand(final Player ai, final Predicate<Card> p) {
        int n = 0;
        for (final Card c : ai.getCardsIn(ZoneType.Hand)) {
            if (p.test(c)) {
                n++;
            }
        }
        return n;
    }

    private static int countLandsInHandOrPlay(final Player ai) {
        return countInHandOrPlay(ai, Card::isLand);
    }

    /** Creature cards in the hand plus creatures the player controls. */
    private static int countCreaturesInHandOrPlay(final Player ai) {
        return countInHandOrPlay(ai, Card::isCreature);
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
        if (!isAi(ai) || lands == null || lands.size() < 2) {
            return lands;
        }
        // (Brett, 2026-12-21, Galvanizer Combo decklists) with a Myr Galvanizer or a Palladium Myr, or an extra turn banked, Combine Concourse comes first
        if (MyrPilotAi.galvanizerComboDecklist(ai) && (countInPlay(ai, c -> named(c, GALVANIZER) || named(c, "Palladium Myr")) > 0
                || ai.getGame().getPhaseHandler().getExtraTurnsBanked(ai) >= 1)) {
            final CardCollection concourse = new CardCollection();
            for (final Card land : lands) {
                if (named(land, ConcourseAi.CONCOURSE)) {
                    concourse.add(land);
                }
            }
            if (!concourse.isEmpty()) {
                return concourse;
            }
        }
        if (countInHandOrPlay(ai, MyrComboAi::isMyr) == 0) {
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

    /** The Myr other than the Galvanizers that can be tapped for mana this turn, the mana Myr first (Brett, 2026-12-30). */
    private static CardCollection otherManaMyr(final Player ai) {
        final CardCollection out = new CardCollection();
        final CardCollection rest = new CardCollection();
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (c.isCreature() && isMyr(c) && !isPairGalvanizer(ai, c) && !cantAct(c) && !tapManaAbilities(c).isEmpty()) {
                (isManaMyr(c) ? out : rest).add(c);
            }
        }
        out.addAll(rest);
        return out;
    }

    /** A mana Myr that gives the other Myr its mana ability while it is tapped: every one but Palladium Myr (Brett, 2026-12-30). */
    private static boolean grantsWhileTapped(final Card c) {
        return isManaMyr(c) && !named(c, "Palladium Myr");
    }

    /**
     * (Brett, 2026-12-30) The mana the Myr other than the first two Galvanizers make in one round, counting the mana
     * abilities a mana Myr gives them once it is tapped: a Myr without summoning sickness and without a mana ability of
     * its own counts 1 while a mana Myr is tapped or can tap itself (untapped, without summoning sickness).
     */
    private static int roundMana(final Player ai) {
        boolean granted = false;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (c.isCreature() && grantsWhileTapped(c) && (c.isTapped() || !cantAct(c))) {
                granted = true;
                break;
            }
        }
        int mana = 0;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (!c.isCreature() || !isMyr(c) || isPairGalvanizer(ai, c) || cantAct(c)) {
                continue;
            }
            if (!tapManaAbilities(c).isEmpty()) {
                mana += manaFromTap(c, ai);
            } else if (granted) {
                mana += 1;
            }
        }
        return mana;
    }

    /**
     * (Brett, 2026-12-30) Before a round of tapping Myr for mana: a summoning sick, untapped mana Myr other than Palladium
     * Myr is tapped by a Myr Dabblers first, with 12 or more mana floating and fewer than 6 floating of a colour it makes.
     */
    private static SpellAbility dabblerTapsSickManaMyr(final Player ai, final Predicate<SpellAbility> approve) {
        if (ai.getManaPool().totalMana() < 12 || dabblerAbilityOnStack(ai)) {
            return null;
        }
        final String letters = "WUBRG";
        for (final Card myr : ai.getCardsIn(ZoneType.Battlefield)) {
            if (!myr.isCreature() || !grantsWhileTapped(myr) || !cantAct(myr) || myr.isTapped()) {
                continue;
            }
            boolean short6 = false;
            for (final SpellAbility m : myr.getManaAbilities()) {
                final String produced = producedOf(m);
                for (int i = 0; i < letters.length(); i++) {
                    if ((produced.indexOf(letters.charAt(i)) >= 0 || produced.contains("Any"))
                            && ai.getManaPool().getAmountOfColor(MagicColor.WUBRG[i]) < GALVANIZER_PAIR_COLOUR_TARGET) {
                        short6 = true;
                    }
                }
            }
            if (!short6) {
                continue;
            }
            for (final Card d : ai.getCardsIn(ZoneType.Battlefield)) {
                if (named(d, "Myr Dabblers") && d.isCreature() && !cantAct(d) && !d.isTapped() && d != myr) {
                    if (ai.getCounters(forge.game.card.CounterEnumType.ENERGY) <= 0) {
                        // (Brett, 2026-12-30) no energy to pay for the tap: this Dabblers gets an energy instead
                        final SpellAbility energy = ability(d, ApiType.PutCounter);
                        if (energy != null) {
                            energy.setActivatingPlayer(ai);
                            if (!RunawayLoop.exceeded(energy, SAFETY_LIMIT) && approve.test(energy)) {
                                return energy;
                            }
                        }
                        continue;
                    }
                    final SpellAbility sa = ability(d, ApiType.TapOrUntap);
                    if (sa == null) {
                        continue;
                    }
                    sa.setActivatingPlayer(ai);
                    sa.resetTargets();
                    sa.getTargets().add(myr);
                    if (!RunawayLoop.exceeded(sa, SAFETY_LIMIT) && approve.test(sa)) {
                        return sa;
                    }
                    sa.resetTargets();
                }
            }
        }
        return null;
    }

    static SpellAbility ability(final Card c, final ApiType api) {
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
    public static boolean galvanizerPairReady(final Player ai) {
        if (!isAi(ai)) {
            return false;
        }
        int galvanizers = 0;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, GALVANIZER) && c.isCreature() && !cantAct(c) && ability(c, ApiType.UntapAll) != null) {
                galvanizers++;
            }
        }
        if (galvanizers < 2) {
            return false;
        }
        return roundMana(ai) >= 2; // (Brett, 2026-12-30) counting the mana abilities a tapped mana Myr gives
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
        // (Brett, 2026-12-17) four Propagators (clones included) and two banked extra turns also count as enough
        final int banked = ai.getGame().getPhaseHandler().getExtraTurnsBanked(ai);
        if (banked >= 2 && banked <= 6 && countInPlay(ai, c -> named(c, PROPAGATOR)) >= 4) { // 2 to 6 banked turns (Brett, 2026-12-17)
            return true;
        }
        return creaturesAtLimit(ai);
    }

    /** The creatures of any kind number {@link #myrLimit}: the cutoff of the Propagator and of the Wolves (Brett, 2026-12-17). */
    public static boolean creaturesAtLimit(final Player ai) {
        return ai.getCreaturesInPlay().size() >= myrLimit(ai);
    }

    /** Thirteen energy counters, or five with two banked extra turns (Brett, 2026-12-17). */
    public static boolean energyEnough(final Player ai) {
        final int energy = ai.getCounters(forge.game.card.CounterEnumType.ENERGY);
        return energy >= 13 || energy >= 5 && ai.getGame().getPhaseHandler().getExtraTurnsBanked(ai) >= 2;
    }

    /** Myr Propagator's "create a token that's a copy of this". */
    public static boolean isPropagatorCopy(final SpellAbility sa) {
        return sa != null && sa.getHostCard() != null && named(sa.getHostCard(), PROPAGATOR)
                && sa.getApi() == ApiType.CopyPermanent && sa.isActivatedAbility();
    }

    /**
     * One of the first two Myr Galvanizers without summoning sickness the player controls, by card id (Brett, 2026-12-22):
     * the only Galvanizers the bans on tapping for mana apply to, so a third can tap for mana in the loop.
     */
    public static boolean isPairGalvanizer(final Player ai, final Card c) {
        if (c == null || !named(c, GALVANIZER) || !c.isInZone(ZoneType.Battlefield) || cantAct(c)) {
            return false;
        }
        int before = 0;
        for (final Card other : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(other, GALVANIZER) && !cantAct(other) && other.getId() < c.getId()) {
                before++;
            }
        }
        return before < 2;
    }

    /** One of the first two Myr Galvanizers is never tapped for mana while the loop is on the table. */
    public static boolean galvanizerKeepsUntapped(final Player ai, final Card source) {
        return isPairGalvanizer(ai, source)
                && (galvanizerPairReady(ai) || countInPlay(ai, c -> c.isCreature() && isMyr(c) && !cantAct(c)) >= 3); // (Brett, 2026-12-17) three Myr without summoning sickness
    }

    /**
     * Per player: {turn, 1 while the last untap of a main phase has tapped Myr and not untapped them yet, which main phase of
     * the turn}, and the ids of the Galvanizers that did their last untap in this main phase.
     */
    private static final PlayerKeyed<int[]> GALVANIZER_PRE_COMBAT_TURN = new PlayerKeyed<>();
    private static final PlayerKeyed<java.util.Set<Integer>> GALVANIZER_PRE_COMBAT_USED = new PlayerKeyed<>();

    private static java.util.Set<Integer> galvanizerPreCombatUsed(final Player ai) {
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        final int[] t = GALVANIZER_PRE_COMBAT_TURN.get(ai);
        if (t == null || t[0] != ph.getTurn() || t[2] != ph.getNumMain()) {
            GALVANIZER_PRE_COMBAT_TURN.put(ai, new int[] {ph.getTurn(), 0, ph.getNumMain()});
            GALVANIZER_PRE_COMBAT_USED.put(ai, new java.util.HashSet<>());
        }
        return GALVANIZER_PRE_COMBAT_USED.get(ai);
    }


    /**
     * The next step of the Galvanizer loop in the AI's first main phase, or null: a Myr tapped for mana, a
     * Galvanizer's untap, or the Propagator's copy. {@code approve} is the AI's own check that it can be played.
     */
    public static SpellAbility galvanizerPairNextStep(final Player ai, final Predicate<SpellAbility> approve) {
        return galvanizerPairNextStep(ai, approve, false);
    }

    /** {@code force}: the AI has nothing else to play, so the loop goes on whatever floats. */
    public static SpellAbility galvanizerPairNextStep(final Player ai, final Predicate<SpellAbility> approve, final boolean force) {
        if (!isAi(ai) || ownDabblerAbilityOnStack(ai)) { // (Brett, 2026-12-30) no mana loop while their Dabblers ability waits
            return null;
        }
        final Game game = ai.getGame();
        final PhaseHandler ph = game.getPhaseHandler();
        // (Brett, 2026-12-16: not dependent on an empty stack; only the loop's own untap or copy waiting on it holds it back)
        if (galvanizerPairLoopOnStack(ai) || !ph.isPlayerTurn(ai) || !ph.is(PhaseType.MAIN1) || !galvanizerPairReady(ai)) {
            return null;
        }
        final int[] last = GALVANIZER_PRE_COMBAT_TURN.get(ai);
        if (last != null && last[0] == ph.getTurn() && last[1] == 1) {
            // the last untap before combat has begun to tap the Myr and ends with its own untap. The Action Round's untap came
            // in between instead, so no Galvanizer ever had its last untap and it began again, for ever (Brett, 2026-12-31)
            return null;
        }
        final int floating = ai.getManaPool().totalMana();
        final CardCollection others = otherManaMyr(ai);
        final Integer roundTurn = GALVANIZER_PAIR_MANA_ROUND.get(ai);
        final boolean inRound = roundTurn != null && roundTurn == ph.getTurn();
        final int[] action = GALVANIZER_ACTION_ROUND.get(ai);
        final boolean actionActive = action != null && action[0] == ph.getTurn();
        final boolean coloursMade = galvanizerPairColourTargetsMet(ai); // (Brett, 2026-12-21) whichever cutoff is in use
        final boolean enoughMana = (floating >= GALVANIZER_PAIR_MANA_TARGET
                || floating >= 15 && ph.getExtraTurnsBanked(ai) >= 1) && coloursMade; // (Brett, 2026-12-17) fifteen with an extra turn banked
        if (!force && floating >= 21 && coloursMade && !actionActive && !inRound) {
            return null; // (Brett, 2026-12-17) with 21 floating the spells and abilities come before a new round of the loop
        }
        if (!enoughMana && !actionActive || inRound) {
            // the Mana Round: a mana round (it starts with less than thirty floating and is finished however much floats by then):
            // tap every other Myr for mana, then untap them all
            if (others.stream().noneMatch(Card::isTapped)) {
                final SpellAbility dab = dabblerTapsSickManaMyr(ai, approve);
                if (dab != null) {
                    return dab;
                }
            }
            for (final Card c : others) {
                if (!c.isTapped()) {
                    final SpellAbility tap = manaAbility(ai, c);
                    if (tap != null && !RunawayLoop.exceeded(tap, SAFETY_LIMIT) && approve.test(tap)) {
                        GALVANIZER_PAIR_MANA_ROUND.put(ai, ph.getTurn());
                        return tap;
                    }
                }
            }
            GALVANIZER_PAIR_MANA_ROUND.remove(ai);
            return untap(ai, approve);
        }
        // the cutoff met at the start of a round: one Action Round (Brett, 2026-12-21; the Fused Round before): a Dabblers
        // untaps a tapped artifact (then only the last step follows), else one Dabblers draw when it passes, up to two
        // Propagator copies, every untapped Dabblers tapped for energy while it is under 13, then the Galvanizer untaps
        // every Myr. The Mana Round above stays apart.
        final SpellAbility actionStep = galvanizerActionRound(ai, approve);
        if (actionStep != null) {
            return actionStep;
        }
        // the last thing before combat: the Myr are untapped. With an empty stack the Action Round above has already decided
        // that with its own untap (Brett, 2026-12-31)
        if (game.getStack().isEmpty()) {
            return null;
        }
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (c.isTapped() && isMyr(c) && !isPairGalvanizer(ai, c)) {
                return untap(ai, approve);
            }
        }
        return null;
    }

    /**
     * Per player: {turn, stage, copies made, 1 once the round has tapped something} of the Action Round in progress. Stages: 0 a Dabblers untaps a tapped artifact,
     * 1 the Dabblers draw, 2 Propagator copies, 3 Dabblers energy, 4 the Galvanizer untaps every Myr.
     */
    private static final PlayerKeyed<int[]> GALVANIZER_ACTION_ROUND = new PlayerKeyed<>();

    private static SpellAbility taps(final int[] round, final SpellAbility step) {
        if (step.getPayCosts() != null && step.getPayCosts().hasTapCost()) {
            round[3] = 1;
        }
        return step;
    }

    /** An untapped Myr Winnower with power less than an opponent's life total plus 4 taps for its counter, or null. */
    private static SpellAbility galvanizerActionWinnower(final Player ai, final Predicate<SpellAbility> approve) {
        int life = 0;
        for (final Player opp : ai.getOpponents()) {
            life = Math.max(life, opp.getLife());
        }
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, "Myr Winnower") && c.isCreature() && !cantAct(c) && !c.isTapped() && c.getNetPower() < life + 4) {
                final SpellAbility grow = ability(c, ApiType.PutCounter);
                if (grow != null) {
                    grow.setActivatingPlayer(ai);
                    if (!RunawayLoop.exceeded(grow, SAFETY_LIMIT) && approve.test(grow)) {
                        return grow;
                    }
                }
            }
        }
        return null;
    }

    private static SpellAbility galvanizerActionRound(final Player ai, final Predicate<SpellAbility> approve) {
        if (!ai.getGame().getStack().isEmpty()) {
            return null; // (Brett, 2026-12-17) only with an empty stack
        }
        final int turn = ai.getGame().getPhaseHandler().getTurn();
        int[] st = GALVANIZER_ACTION_ROUND.get(ai);
        if (st == null || st[0] != turn) {
            st = new int[] {turn, 0, 0, 0};
            GALVANIZER_ACTION_ROUND.put(ai, st);
        }
        if (st[1] == 0) {
            // (Brett, 2027-01-02) before anything else: each Myr Winnower under the opponent's life plus 4 in power grows
            final SpellAbility grow = galvanizerActionWinnower(ai, approve);
            if (grow != null) {
                return taps(st, grow);
            }
            // (Brett, 2026-12-21) first: a Dabblers untaps a tapped artifact; if it does, only the Galvanizer's untap follows
            // (Brett, 2026-12-22) immediately before that: with an untapped Dabblers, non-Myr artifacts tap for the colours short of 6
            final SpellAbility artifactMana = galvanizerActionArtifactMana(ai, approve);
            if (artifactMana != null) {
                return taps(st, artifactMana);
            }
            final SpellAbility untapArtifact = galvanizerActionDabblerUntapsArtifact(ai, approve);
            if (untapArtifact != null) {
                st[1] = 4;
                return taps(st, untapArtifact);
            }
            st[1] = 1;
        }
        if (st[1] == 1) {
            st[1] = 2;
            if (drawWanted(ai)) {
                final SpellAbility draw = dabblerAbility(ai, ApiType.Draw, approve);
                if (draw != null) {
                    return taps(st, draw);
                }
            }
        }
        if (st[1] == 2) {
            if (st[2] < 2 && !atMyrLimit(ai)) {
                for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
                    if (named(c, PROPAGATOR) && c.isCreature() && !cantAct(c) && !c.isTapped()) {
                        final SpellAbility copy = ability(c, ApiType.CopyPermanent);
                        if (copy != null) {
                            copy.setActivatingPlayer(ai);
                            if (!RunawayLoop.exceeded(copy, SAFETY_LIMIT) && approve.test(copy)) {
                                st[2]++;
                                return taps(st, copy);
                            }
                        }
                    }
                }
            }
            st[1] = 3;
        }
        if (st[1] == 3) {
            if (!energyEnough(ai)) {
                final SpellAbility energy = dabblerAbility(ai, ApiType.PutCounter, approve);
                if (energy != null) {
                    return taps(st, energy);
                }
            }
            st[1] = 4;
        }
        // the untap of every Myr ends the round, and is skipped if the round tapped nothing (Brett, 2026-12-31)
        GALVANIZER_ACTION_ROUND.remove(ai);
        if (st[3] == 1 && any(ai.getCardsIn(ZoneType.Battlefield), c -> c.isCreature() && isMyr(c) && !isPairGalvanizer(ai, c) && c.isTapped())) {
            return untap(ai, approve, false);
        }
        return null;
    }

    /**
     * With an untapped Myr Dabblers without summoning sickness: for a colour of which fewer than 6 mana float, an untapped
     * artifact that is not a Myr taps for mana of that colour, if one can; one tap at a time, the pool looked at again after each.
     */
    private static SpellAbility galvanizerActionArtifactMana(final Player ai, final Predicate<SpellAbility> approve) {
        if (!any(ai.getCardsIn(ZoneType.Battlefield), c -> named(c, "Myr Dabblers") && c.isCreature() && !cantAct(c) && !c.isTapped())) {
            return null;
        }
        final String letters = "WUBRG";
        for (int i = 0; i < MagicColor.WUBRG.length; i++) {
            if (ai.getManaPool().getAmountOfColor(MagicColor.WUBRG[i]) >= GALVANIZER_PAIR_COLOUR_TARGET) {
                continue;
            }
            for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
                if (!c.isArtifact() || isMyr(c) || c.isTapped() || cantAct(c) && c.isCreature()) {
                    continue;
                }
                for (final SpellAbility m : c.getManaAbilities()) {
                    if (m.getPayCosts() == null || !m.getPayCosts().hasTapCost() || m.getPayCosts().getCostParts().size() != 1
                            || m.getManaPart() == null) {
                        continue; // only a plain "T: Add" counts
                    }
                    final String produced = producedOf(m);
                    if (produced.indexOf(letters.charAt(i)) < 0 && !produced.contains("Any")) {
                        continue;
                    }
                    m.setActivatingPlayer(ai);
                    if (!RunawayLoop.exceeded(m, SAFETY_LIMIT) && approve.test(m)) {
                        return m;
                    }
                }
            }
        }
        return null;
    }

    /** A Myr Dabblers ability is on the stack: no Dabblers taps or untaps anything until it resolves (Brett, 2026-12-30). */
    public static boolean dabblerAbilityOnStack(final Player ai) {
        for (final forge.game.spellability.SpellAbilityStackInstance si : ai.getGame().getStack()) {
            final SpellAbility sa = si.getSpellAbility();
            if (sa != null && sa.getHostCard() != null && named(sa.getHostCard(), "Myr Dabblers")) {
                return true;
            }
        }
        return false;
    }

    /** A Myr Dabblers ability this player activated is on the stack. */
    public static boolean ownDabblerAbilityOnStack(final Player ai) {
        for (final forge.game.spellability.SpellAbilityStackInstance si : ai.getGame().getStack()) {
            final SpellAbility sa = si.getSpellAbility();
            if (sa != null && ai.equals(si.getActivatingPlayer()) && sa.getHostCard() != null && named(sa.getHostCard(), "Myr Dabblers")) {
                return true;
            }
        }
        return false;
    }

    /** A Dabblers that can pay for it untaps a tapped artifact that is not a Myr and that the AI controls (the best one by the AI's own rating), or null. */
    private static SpellAbility galvanizerActionDabblerUntapsArtifact(final Player ai, final Predicate<SpellAbility> approve) {
        final CardCollection tapped = new CardCollection();
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (c.isArtifact() && c.isTapped() && !isMyr(c)) { // (Brett, 2026-12-22) no Myr is a target
                tapped.add(c);
            }
        }
        if (tapped.isEmpty() || dabblerAbilityOnStack(ai)) {
            return null;
        }
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, "Myr Dabblers") && c.isCreature() && !cantAct(c) && !c.isTapped()) {
                final SpellAbility sa = ability(c, ApiType.TapOrUntap);
                if (sa == null) {
                    continue;
                }
                sa.setActivatingPlayer(ai);
                final CardCollection targets = new CardCollection();
                for (final Card t : tapped) {
                    if (t != c) {
                        targets.add(t);
                    }
                }
                if (targets.isEmpty()) {
                    continue;
                }
                sa.resetTargets();
                sa.getTargets().add(targets.size() == 1 ? targets.getFirst() : ComputerUtilCard.getBestAI(targets));
                if (!RunawayLoop.exceeded(sa, SAFETY_LIMIT) && approve.test(sa)) {
                    return sa;
                }
                sa.resetTargets();
            }
        }
        return null;
    }

    /**
     * (Brett, 2026-12-21) The colours the Mana Round keeps making mana for, whichever cutoff is in use: 6 of a colour for
     * each Copper (green), Leaden (black), Gold (white), Silver (blue) and Iron Myr (red) the AI controls, 6 of every colour
     * with an Alloy Myr. (Brett, 2026-12-30) Only for a mana Myr that can tap for mana (no summoning sickness), or any of
     * them while there is a Myr Dabblers without summoning sickness, tapped or not (Brett, 2026-12-31).
     */
    private static boolean galvanizerPairColourTargetsMet(final Player ai) {
        final boolean dabbler = any(ai.getCardsIn(ZoneType.Battlefield), c -> named(c, "Myr Dabblers") && c.isCreature() && !cantAct(c)); // tapped or not (Brett, 2026-12-31)
        final java.util.Map<String, Byte> colours = java.util.Map.of("Copper Myr", MagicColor.GREEN, "Leaden Myr", MagicColor.BLACK,
                "Gold Myr", MagicColor.WHITE, "Silver Myr", MagicColor.BLUE, "Iron Myr", MagicColor.RED);
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (!dabbler && cantAct(c)) {
                continue;
            }
            if (named(c, "Alloy Myr")) {
                for (final byte color : MagicColor.WUBRG) {
                    if (ai.getManaPool().getAmountOfColor(color) < GALVANIZER_PAIR_COLOUR_TARGET) {
                        return false;
                    }
                }
            }
            final Byte color = colours.get(c.getName());
            if (color != null && ai.getManaPool().getAmountOfColor(color) < GALVANIZER_PAIR_COLOUR_TARGET) {
                return false;
            }
        }
        return true;
    }

    private static SpellAbility dabblerAbility(final Player ai, final ApiType api, final Predicate<SpellAbility> approve) {
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, "Myr Dabblers") && c.isCreature() && !cantAct(c) && !c.isTapped()) {
                final SpellAbility sa = ability(c, api);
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

    /** The Dabblers' draw: 13 or more energy, more than 12 cards in the library, an artifact land or two lands in hand. */
    private static boolean drawWanted(final Player ai) {
        if (!energyEnough(ai) || ai.getCardsIn(ZoneType.Library).size() <= 12) {
            return false; // a draw needs more than 12 cards in the library (Brett, 2026-12-16)
        }
        boolean artifactLand = false;
        int lands = 0;
        for (final Card c : ai.getCardsIn(ZoneType.Hand)) {
            if (c.isTransformable() || c.isModal()) {
                continue; // (Brett, 2026-12-21) a double-faced land is not counted as a land
            }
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

    /** The turn in which a player's AI is in the middle of a round of tapping every other Myr for mana. */
    private static final PlayerKeyed<Integer> GALVANIZER_PAIR_MANA_ROUND = new PlayerKeyed<>();

    /**
     * Whether this player's AI chooses its first main phase plays as if in the second: always with a Myr Tribal decklist
     * (Brett, 2026-12-30), otherwise with an empty stack while it controls a Myr Galvanizer (2026-12-16).
     */
    public static boolean spendsBeforeCombat(final Player ai) {
        if (!isAi(ai) || !ai.getGame().getPhaseHandler().isPlayerTurn(ai)
                || ai.getGame().getPhaseHandler().getPhase() != PhaseType.MAIN1) {
            return false;
        }
        if (MyrPilotAi.myrTribalDecklist(ai)) {
            return true;
        }
        return ai.getGame().getStack().isEmpty() && countInPlay(ai, c -> named(c, GALVANIZER) && c.isCreature()) > 0;
    }

    /**
     * Before ending any main phase (Brett, 2026-12-31; before combat only since 2026-12-17): every Myr that can taps for mana, then a Galvanizer that has not yet done so
     * untaps them, again and again until every Galvanizer has had its one untap of the phase. (Brett, 2026-12-31) A
     * Galvanizer that has done it only can't do this last untap again; it can still be used for anything else.
     */
    public static SpellAbility galvanizerLastUntapBeforeCombat(final Player ai, final Predicate<SpellAbility> approve) {
        if (!isAi(ai) || ownDabblerAbilityOnStack(ai)) { // (Brett, 2026-12-30) no mana loop while their Dabblers ability waits
            return null;
        }
        final Game game = ai.getGame();
        final PhaseHandler ph = game.getPhaseHandler();
        if (!game.getStack().isEmpty() || !ph.isPlayerTurn(ai) || !ph.getRealPhase().isMain()) {
            return null;
        }
        // (Brett, 2026-12-17) with 22 or more floating the Myr are not tapped for mana first; the untaps still happen
        final boolean tapFirst = ai.getManaPool().totalMana() < 22;
        final java.util.Set<Integer> used = galvanizerPreCombatUsed(ai);
        Card galvanizer = null;
        SpellAbility untap = null;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, GALVANIZER) && c.isCreature() && !cantAct(c) && !c.isTapped() && !used.contains(c.getId())) {
                final SpellAbility sa = ability(c, ApiType.UntapAll);
                if (sa != null) {
                    sa.setActivatingPlayer(ai);
                    if (!RunawayLoop.exceeded(sa, SAFETY_LIMIT) && approve.test(sa)) {
                        galvanizer = c;
                        untap = sa;
                        break;
                    }
                }
            }
        }
        final CardCollection mana = otherManaMyr(ai);
        if (galvanizer == null || tapFirst && mana.isEmpty()) {
            return null;
        }
        if (tapFirst && mana.stream().noneMatch(Card::isTapped)) {
            final SpellAbility dab = dabblerTapsSickManaMyr(ai, approve);
            if (dab != null) {
                GALVANIZER_PRE_COMBAT_TURN.get(ai)[1] = 1;
                return dab;
            }
        }
        for (final Card c : tapFirst ? mana : new CardCollection()) {
            if (!c.isTapped()) {
                final SpellAbility tap = manaAbility(ai, c);
                if (tap != null && approve.test(tap)) {
                    GALVANIZER_PRE_COMBAT_TURN.get(ai)[1] = 1;
                    return tap;
                }
            }
        }
        GALVANIZER_PRE_COMBAT_TURN.get(ai)[1] = 0;
        used.add(galvanizer.getId());
        return untap;
    }

    /**
     * A Galvanizer's untap is pointless when the only tapped Myr (Galvanizers not counted) cannot tap for two mana
     * (Brett, 2026-12-16): the {1} it costs is all the untap gives back.
     */
    public static boolean galvanizerPointlessUntap(final Player ai) {
        Card only = null;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (c.isCreature() && isMyr(c) && !isPairGalvanizer(ai, c) && c.isTapped()) {
                if (only != null) {
                    return false;
                }
                only = c;
            }
        }
        return only != null && manaFromTap(only, ai) < 2;
    }

    /** The AI's own Galvanizer untap or Propagator copy is on the stack: its result is waited for. */
    private static boolean galvanizerPairLoopOnStack(final Player ai) {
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
        if (banPointless && galvanizerPointlessUntap(ai)) {
            return null;
        }
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, GALVANIZER) && c.isCreature() && !cantAct(c) && !c.isTapped()) {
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

    /**
     * (Brett, 2026-12-18) With an untapped Galvanizer that can untap, and other Myr that tap for two mana or more
     * together (tapped or not, but not summoning sick), a play that would cost all of the AI's available mana is
     * preceded by tapping those Myr for mana and a Galvanizer's untap, as often as it applies: each round nets at least
     * one mana more than the {1} it costs, so it ends.
     */
    public static SpellAbility spendAllGuard(final Player ai, final SpellAbility chosen, final Predicate<SpellAbility> approve) {
        if (!isAi(ai) || ownDabblerAbilityOnStack(ai) || chosen == null || chosen.isManaAbility() || chosen.getHostCard() == null
                || chosen.getPayCosts() == null || chosen.getPayCosts().getTotalMana() == null) {
            return null;
        }
        final Card host = chosen.getHostCard();
        if (isMyr(host) && host.isCreature() && !chosen.isSpell()) {
            return null; // the Myr's own abilities (untap, copy, ...) are the loop itself
        }
        final int cost = chosen.getPayCosts().getTotalMana().getCMC();
        if (cost <= 0) {
            return null;
        }
        final CardCollection others = otherManaMyr(ai);
        if (roundMana(ai) < 2) { // (Brett, 2026-12-30) counting the mana a tapped mana Myr gives
            return null;
        }
        Card galvanizer = null;
        SpellAbility untap = null;
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, GALVANIZER) && c.isCreature() && !cantAct(c) && !c.isTapped()) {
                final SpellAbility sa = ability(c, ApiType.UntapAll);
                if (sa != null) {
                    sa.setActivatingPlayer(ai);
                    if (!RunawayLoop.exceeded(sa, SAFETY_LIMIT) && approve.test(sa)) {
                        galvanizer = c;
                        untap = sa;
                        break;
                    }
                }
            }
        }
        if (galvanizer == null) {
            return null;
        }
        // (Brett, 2026-12-19) the Galvanizer's own mana can't pay for its untap ({T} is part of the cost): it doesn't count
        // as available, so a play that leaves nothing else for the {1} is preceded by the tapping and untapping too
        final int available = ComputerUtilMana.getAvailableManaEstimate(ai) + ai.getManaPool().totalMana() - manaFromTap(galvanizer, ai);
        if (cost < available) {
            return null;
        }
        if (others.stream().noneMatch(Card::isTapped)) {
            final SpellAbility dab = dabblerTapsSickManaMyr(ai, approve);
            if (dab != null) {
                return dab;
            }
        }
        for (final Card c : others) {
            if (!c.isTapped()) {
                final SpellAbility tap = manaAbility(ai, c);
                if (tap != null && approve.test(tap)) {
                    return tap;
                }
            }
        }
        return untap;
    }

    private static final PlayerKeyed<int[]> GALVANIZER_START_TURN = new PlayerKeyed<>();

    /**
     * (Brett, 2026-12-30) TumbleBot switched on starts from a blank slate: it forgets every task it was in the middle of this
     * turn (the Mana and Action Rounds, the untaps before combat, the start-of-main taps, the Scepter activation and the counts
     * of the safety limit).
     */
    public static void startFresh(final Player ai) {
        GALVANIZER_PRE_COMBAT_TURN.remove(ai);
        GALVANIZER_PRE_COMBAT_USED.remove(ai);
        GALVANIZER_ACTION_ROUND.remove(ai);
        GALVANIZER_PAIR_MANA_ROUND.remove(ai);
        GALVANIZER_START_TURN.remove(ai);
        ScepterAi.forget(ai);
        RunawayLoop.forget(ai);
    }

    /** The mana Myr the start-of-main taps have tapped this turn. */
    private static final PlayerKeyed<Set<Integer>> GALVANIZER_START_TAPPED = new PlayerKeyed<>();

    /**
     * (Brett, 2026-12-18) At the start of the precombat main phase, with a Galvanizer and a mana Myr both untapped and
     * without summoning sickness: every non-Galvanizer Myr that can add mana does, then, with at least two mana
     * floating, a Galvanizer untaps them. Once each turn.
     */
    public static SpellAbility galvanizerStartOfMainTaps(final Player ai, final Predicate<SpellAbility> approve) {
        if (!isAi(ai) || ownDabblerAbilityOnStack(ai)) { // (Brett, 2026-12-30) no mana loop while their Dabblers ability waits
            return null;
        }
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        if (!ai.getGame().getStack().isEmpty() || !ph.isPlayerTurn(ai) || ph.getRealPhase() != PhaseType.MAIN1) {
            return null;
        }
        int[] st = GALVANIZER_START_TURN.get(ai);
        if (st == null || st[0] != ph.getTurn()) {
            st = new int[] {ph.getTurn(), 0}; // 0: not looked at yet, 1: done or not applicable, 2: running
            GALVANIZER_START_TURN.put(ai, st);
            GALVANIZER_START_TAPPED.put(ai, new HashSet<>());
        }
        if (st[1] == 1) {
            return null;
        }
        if (st[1] == 0) {
            boolean galvanizer = false;
            boolean manaMyr = false;
            for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
                if (c.isCreature() && !cantAct(c) && !c.isTapped()) {
                    galvanizer |= named(c, GALVANIZER) && ability(c, ApiType.UntapAll) != null;
                    manaMyr |= isManaMyr(c);
                }
            }
            st[1] = galvanizer && manaMyr ? 2 : 1;
            if (st[1] == 1) {
                return null;
            }
        }
        if (otherManaMyr(ai).stream().noneMatch(Card::isTapped)) {
            final SpellAbility dab = dabblerTapsSickManaMyr(ai, approve);
            if (dab != null) {
                return dab;
            }
        }
        final Set<Integer> tapped = GALVANIZER_START_TAPPED.get(ai);
        for (final Card c : otherManaMyr(ai)) {
            if (!c.isTapped()) {
                if (tapped.contains(c.getId())) {
                    // untapped again: a Galvanizer untap came in between (in answer to Myr Winnower's trigger), so these
                    // taps are over; going on with them tapped the same Myr for ever
                    st[1] = 1;
                    return null;
                }
                final SpellAbility tap = manaAbility(ai, c);
                if (tap != null && approve.test(tap)) {
                    tapped.add(c.getId());
                    return tap;
                }
            }
        }
        st[1] = 1;
        if (ai.getManaPool().totalMana() < 2) {
            return null; // the untap needs at least two floating mana (Brett, 2026-12-18)
        }
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (named(c, GALVANIZER) && c.isCreature() && !cantAct(c) && !c.isTapped()) {
                final SpellAbility untap = ability(c, ApiType.UntapAll);
                if (untap != null) {
                    untap.setActivatingPlayer(ai);
                    if (!RunawayLoop.exceeded(untap, SAFETY_LIMIT) && approve.test(untap)) {
                        return untap;
                    }
                }
            }
        }
        return null;
    }

    private static String producedOf(final SpellAbility m) {
        return m.getManaPart() == null ? "" : m.getManaPart().getOrigProduced();
    }

    /** The Myr's mana ability for the colour the pool has least of (with several mana Myr, each grants one). */
    static SpellAbility manaAbility(final Player ai, final Card c) {
        SpellAbility chosen = null;
        int fewest = Integer.MAX_VALUE;
        // (Brett, 2026-12-21) with 30 or more floating, a Palladium Myr that can tap for coloured mana does, not for CC
        final boolean colouredOnly = named(c, "Palladium Myr") && ai.getManaPool().totalMana() >= 30
                && tapManaAbilities(c).stream().anyMatch(m -> !"C".equals(producedOf(m)));
        for (final SpellAbility m : tapManaAbilities(c)) {
            if (colouredOnly && "C".equals(producedOf(m))) {
                continue;
            }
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
