package forge.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.google.common.collect.Lists;

import forge.game.Game;
import forge.game.GameActionUtil;
import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.card.CardLists;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.cost.Cost;
import forge.game.cost.CostPayEnergy;
import forge.game.cost.CostSacrifice;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.AbilitySub;
import forge.game.spellability.OptionalCost;
import forge.game.spellability.OptionalCostValue;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityStackInstance;
import forge.game.trigger.Trigger;
import forge.game.trigger.TriggerType;
import forge.game.zone.ZoneType;
import forge.item.PaperCard;
import forge.deck.DeckSection;
import forge.deck.Deck;

/**
 * TBLD (Brett, 2026-12-16, second list): how TumbleBot pilots the cards around a Myr combo deck. {@link MyrComboAi}
 * has the card choices and the Galvanizer loop; this class has the rest. The rules for specific cards (see
 * {@link #galvanizerComboDecklist}) apply to a player whose decisions TumbleBot's AI makes.
 * <ul>
 *   <li>{@link #forbids}: when a card may be cast or an ability activated at all (Industry Charm, Outplay
 *       and the Myr Dabblers' tap/untap only through {@link #priorityPlay} and {@link #dabblerPlay}; Myr
 *       Propagator in the end step before its own turn, outside the loop; Cryptic Lich, Sail into the West,
 *       Unbidden Recollection, Hardy Renewal, Jetsam Trove and the Dabblers' other abilities on their conditions;
 *       Bestial Uprising is never foretold).</li>
 *   <li>{@link #priorityPlay}: what is played before anything else (Industry Charm saving Myr or copying the
 *       Galvanizer, Outplay, Cryptic Lich, Recollection, Sail, Jetsam Trove, Ancestral Altar).</li>
 *   <li>Choices: the sacrifice order ({@link #sacrificeRank}), the cards returned by Hardy Renewal, Sail and
 *       Recollection ({@link #returnRank}), Industry Charm's and Outplay's modes and targets, Cryptic Lich's exploit,
 *       the Dabblers' Spirited ability, untap target and attacks, Depleted Weald kept for Hardy Renewal.</li>
 * </ul>
 * "The opponent to their right" is the player whose turn comes just before this player's.
 */
public final class MyrPilotAi {
    static final String INDUSTRY_CHARM = "Industry Charm";
    static final String CRYPTIC_LICH = "Cryptic Lich";
    static final String BURIED_RUIN = "Buried Ruin";
    static final String BESTIAL_UPRISING = "Bestial Uprising";
    static final String REPULSION_WAVE = "Repulsion Wave";
    static final String DEPLETED_WEALD = "Depleted Weald";
    static final String HARDY_RENEWAL = "Hardy Renewal";
    static final String SAIL = "Sail into the West";
    static final String RECOLLECTION = "Unbidden Recollection";
    static final String OUTPLAY = "Outplay";
    static final String DABBLERS = "Myr Dabblers";
    static final String JETSAM_TROVE = "Jetsam Trove";
    static final String ALTAR = "Ancestral Altar";
    static final String ASTRAL_EYE = "Astral Eye";
    static final String SCEPTER = "Isochron Scepter";
    static final String OVERSEER = "Brass Overseer";
    static final String UNIT = "Adaptability Unit";

    /** Industry Charm: the Myr each one returns to its owner's hand, by the Charm's id. */
    private static final Map<Integer, Set<Integer>> CHARM_RETURNS = new HashMap<>();
    /** A counterspell in the graveyard that Sail into the West returns, by the player's id. */
    private static final Map<Integer, Integer> SAIL_COUNTER = new HashMap<>();

    private MyrPilotAi() {
    }

    // ------------------------------------------------------------------ basics

    static boolean isAi(final Player ai) {
        return ai != null && ai.getController() instanceof PlayerControllerAi;
    }

    private static boolean named(final Card c, final String name) {
        return c != null && name.equals(c.getName());
    }

    /** The card name an ability belongs to (the face it is on: Hardy Renewal is Depleted Weald's other face). */
    private static String nameOf(final SpellAbility sa) {
        if (sa == null) {
            return "";
        }
        if (sa.getCardState() != null) {
            return sa.getCardState().getName();
        }
        return sa.getHostCard() == null ? "" : sa.getHostCard().getName();
    }

    private static boolean any(final Iterable<Card> cards, final Predicate<Card> p) {
        for (final Card c : cards) {
            if (p.test(c)) {
                return true;
            }
        }
        return false;
    }

    private static int count(final Iterable<Card> cards, final Predicate<Card> p) {
        int n = 0;
        for (final Card c : cards) {
            if (p.test(c)) {
                n++;
            }
        }
        return n;
    }

    private static CardCollectionView hand(final Player ai) {
        return ai.getCardsIn(ZoneType.Hand);
    }

    private static CardCollectionView yard(final Player ai) {
        return ai.getCardsIn(ZoneType.Graveyard);
    }

    private static CardCollectionView play(final Player ai) {
        return ai.getCardsIn(ZoneType.Battlefield);
    }

    private static final PlayerKeyed<Boolean> DECKLIST = new PlayerKeyed<>();
    private static final PlayerKeyed<Boolean> MYR_TRIBAL_DECKLIST = new PlayerKeyed<>();

    /**
     * Whether a decklist is a Myr Tribal decklist: at least thirteen Myr cards, main deck and sideboard together, a Changeling not
     * counting (Brett, 2027-01-01). A decklist can also be a Galvanizer Combo decklist.
     */
    public static boolean isMyrTribalDeck(final Deck deck) {
        return cardsMatching(deck, c -> c.getRules().getType().hasCreatureType("Myr") && !c.getRules().hasKeyword("Changeling")) >= 13;
    }

    /** Whether the player's decklist is a Myr Tribal decklist. The Sacrifice List asks this. */
    public static boolean myrTribalDecklist(final Player ai) {
        return decklist(ai, MYR_TRIBAL_DECKLIST, MyrPilotAi::isMyrTribalDeck);
    }

    /** Sets the answer of {@link #myrTribalDecklist} for a player (a test game has no decklist to read). */
    public static void forceMyrTribalDecklist(final Player ai, final boolean value) {
        synchronized (MYR_TRIBAL_DECKLIST) {
            MYR_TRIBAL_DECKLIST.put(ai, value);
        }
    }

    /**
     * The ways a decklist meets the second condition of the Galvanizer Combo decklist check, any one being enough
     * (Brett, 2026-12-31; he may add ways). Each counts the main deck and sideboard together.
     */
    private static final List<Predicate<Deck>> GALVANIZER_COMBO_WAYS = List.of(
            deck -> cardsNamed(deck, MyrComboAi.GALVANIZER) >= 4,
            deck -> cardsNamed(deck, "Isochron Scepter") >= 1);

    private static int cardsNamed(final Deck deck, final String name) {
        return cardsMatching(deck, c -> name.equals(c.getName()));
    }

    private static int cardsMatching(final Deck deck, final Predicate<PaperCard> wanted) {
        int count = 0;
        for (final DeckSection section : new DeckSection[] {DeckSection.Main, DeckSection.Sideboard}) {
            if (!deck.has(section)) {
                continue;
            }
            for (final Map.Entry<PaperCard, Integer> e : deck.get(section)) {
                if (wanted.test(e.getKey())) {
                    count += e.getValue();
                }
            }
        }
        return count;
    }

    /**
     * Whether a decklist is a Galvanizer Combo decklist: at least ten Myr creature cards (a Changeling does not count
     * here), at least two of them Myr Galvanizers (Brett, 2026-12-18), and one of {@link #GALVANIZER_COMBO_WAYS}
     * (Brett, 2026-12-31).
     */
    public static boolean isGalvanizerComboDeck(final Deck deck) {
        final int myr = cardsMatching(deck, c -> c.getRules().getType().isCreature()
                && c.getRules().getType().hasCreatureType("Myr") && !c.getRules().hasKeyword("Changeling"));
        return myr >= 10 && cardsNamed(deck, MyrComboAi.GALVANIZER) >= 2
                && GALVANIZER_COMBO_WAYS.stream().anyMatch(way -> way.test(deck));
    }

    /** Whether the player's decklist is a Galvanizer Combo decklist. The rules for specific cards ask this. */
    public static boolean galvanizerComboDecklist(final Player ai) {
        return decklist(ai, DECKLIST, MyrPilotAi::isGalvanizerComboDeck);
    }

    private static boolean decklist(final Player ai, final PlayerKeyed<Boolean> answers, final Predicate<Deck> check) {
        if (!isAi(ai)) {
            return false;
        }
        synchronized (answers) {
            final Boolean known = answers.get(ai);
            if (known != null) {
                return known;
            }
        }
        boolean result = false;
        try {
            result = check.test(ai.getRegisteredPlayer().getDeck());
        } catch (final RuntimeException e) {
            result = false; // no decklist to read
        }
        synchronized (answers) {
            answers.put(ai, result);
        }
        return result;
    }

    /** Sets the answer of {@link #galvanizerComboDecklist} for a player (a test game has no decklist to read). */
    public static void forceGalvanizerComboDecklist(final Player ai, final boolean value) {
        synchronized (DECKLIST) {
            DECKLIST.put(ai, value);
        }
    }

    private static boolean myrInHandOrPlay(final Player ai) {
        return any(hand(ai), MyrComboAi::isMyr) || any(play(ai), MyrComboAi::isMyr);
    }

    private static boolean myrInHandYardOrPlay(final Player ai) {
        return myrInHandOrPlay(ai) || any(yard(ai), MyrComboAi::isMyr);
    }

    /**
     * With a Myr in the graveyard, the hand or on the battlefield, an Emrakul in the hand is never discarded or exiled
     * from there while another valid card can go instead (Brett, 2026-12-16): the cheapest other valid card takes its place.
     */
    public static CardCollection spareEmrakul(final Player ai, final Iterable<Card> valid, final CardCollectionView chosen) {
        if (chosen == null || valid == null || !isAi(ai) || !any(chosen, MyrPilotAi::isEmrakul) || !myrInHandYardOrPlay(ai)) {
            return chosen == null ? null : new CardCollection(chosen);
        }
        final CardCollection out = new CardCollection(chosen);
        for (final Card c : chosen) {
            if (!isEmrakul(c)) {
                continue;
            }
            Card swap = null;
            for (final Card o : valid) {
                if (!isEmrakul(o) && !out.contains(o) && (swap == null || o.getCMC() < swap.getCMC())) {
                    swap = o;
                }
            }
            if (swap != null) {
                out.remove(c);
                out.add(swap);
            }
        }
        return out;
    }

    /**
     * Clockwork Portal fetches only while some spell in the hand or ability in play costs more than it can pay for want of
     * the right colours, with at least one mana more than that cost to make (Brett, 2026-12-17).
     */
    private static boolean portalWorthIt(final Player ai) {
        final int mana = forge.ai.ComputerUtilMana.getAvailableManaEstimate(ai) + ai.getManaPool().totalMana();
        final List<SpellAbility> options = new ArrayList<>();
        for (final Card c : hand(ai)) {
            for (final SpellAbility s : c.getSpellAbilities()) {
                if (s.isSpell()) {
                    options.add(s);
                }
            }
        }
        for (final Card c : play(ai)) {
            if (!named(c, "Clockwork Portal")) {
                for (final SpellAbility s : c.getSpellAbilities()) {
                    if (s.isActivatedAbility() && !s.isManaAbility()) {
                        options.add(s);
                    }
                }
            }
        }
        for (final SpellAbility s : options) {
            if (s.getPayCosts() == null || s.getPayCosts().getTotalMana() == null || s.getPayCosts().getTotalMana().getCMC() <= 0) {
                continue;
            }
            final int cost = s.getPayCosts().getTotalMana().getCMC();
            if (mana >= cost + 1 && !canPayWith(ai, s, 0)) {
                return true;
            }
        }
        return false;
    }

    /** The AI controls a Myr Galvanizer: a full hand is no reason to refuse a spell that puts cards into it (Brett, 2026-12-17). */
    public static boolean fullHandIgnored(final Player ai) {
        return isAi(ai) && any(play(ai), c -> named(c, MyrComboAi.GALVANIZER) && c.isCreature());
    }

    /**
     * With a Myr Galvanizer in play, the discard down to the hand size takes every land it can before any other card
     * (Brett, 2026-12-17). {@code chosen} is the AI's own choice.
     */
    public static CardCollection landsFirst(final Player ai, final int count, final CardCollectionView chosen) {
        final CardCollection out = new CardCollection();
        if (chosen != null) {
            out.addAll(chosen);
        }
        if (!fullHandIgnored(ai) || count <= 0) {
            return out;
        }
        final CardCollection lands = CardLists.filter(hand(ai), Card::isLand);
        final CardCollection result = new CardCollection();
        for (final Card c : chosen == null ? new CardCollection() : chosen) {
            if (c.isLand() && result.size() < count) {
                result.add(c);
            }
        }
        for (final Card c : lands) {
            if (result.size() < count && !result.contains(c)) {
                result.add(c);
            }
        }
        for (final Card c : chosen == null ? new CardCollection() : chosen) {
            if (result.size() < count && !result.contains(c)) {
                result.add(c);
            }
        }
        for (final Card c : hand(ai)) {
            if (result.size() < count && !result.contains(c)) {
                result.add(c);
            }
        }
        return result;
    }

    private static boolean isEmrakul(final Card c) {
        return c != null && c.getName().startsWith("Emrakul");
    }

    /** A sorcery card with the flash supertype (TumbledMTG has no flash keyword). */
    static boolean isFlashSorcery(final Card c) {
        return c.isSorcery() && c.getType().hasSupertype(forge.card.CardType.Supertype.Flash);
    }

    /** A card with X in its mana cost. */
    static boolean hasX(final Card c) {
        return c.getManaCost() != null && c.getManaCost().countX() > 0;
    }

    /** A flash sorcery card with mana value 2 or less and no X in its cost in the hand (Brett, 2026-12-18 and 12-19). */
    static boolean scepterAllowed(final Player ai) {
        return any(hand(ai), c -> isFlashSorcery(c) && c.getCMC() <= 2 && !hasX(c));
    }

    private static boolean isScepterImprint(final SpellAbility sa) {
        return sa != null && named(sa.getHostCard(), SCEPTER) && sa.getApi() == ApiType.ChangeZone;
    }

    /** Isochron Scepter never imprints a card with X in its cost (Brett, 2026-12-19): the cards it may choose from. */
    public static CardCollection imprintOptions(final SpellAbility sa, final Iterable<Card> options) {
        final CardCollection out = new CardCollection();
        for (final Card c : options) {
            if (!isScepterImprint(sa) || !hasX(c)) {
                out.add(c);
            }
        }
        return out;
    }

    /** A card the Scepter can imprint: a flash sorcery of mana value 2 or less without X in its cost. */
    static boolean imprintable(final Card c) {
        return isFlashSorcery(c) && c.getCMC() <= 2 && !hasX(c);
    }

    /** The Scepter's imprint is declined while no card in hand can be imprinted. */
    public static boolean declinesImprint(final Player ai, final SpellAbility sa) {
        return isAi(ai) && isScepterImprint(sa) && !any(hand(ai), MyrPilotAi::imprintable);
    }

    /**
     * Muddle the Mixture is never transmuted (Brett, 2026-12-19) with two or more Myr Galvanizers in play, or with one and
     * less than four mana available (untapped sources and floating mana). Every deck.
     */
    public static boolean transmuteRuleForbids(final Player ai, final SpellAbility sa) {
        if (sa == null || !isAi(ai) || !named(sa.getHostCard(), "Muddle the Mixture") || !"Transmute".equals(sa.getParam("PrecostDesc"))) {
            return false;
        }
        final int galvanizers = count(play(ai), c -> named(c, MyrComboAi.GALVANIZER));
        if (galvanizers >= 2) {
            return true;
        }
        if (galvanizers < 1) {
            return false;
        }
        try {
            return ComputerUtilMana.getAvailableManaEstimate(ai) + ai.getManaPool().totalMana() < 4;
        } catch (final RuntimeException e) {
            return false;
        }
    }

    /**
     * The foretell rules (Brett, 2026-12-19). Every deck: a card is only foretold with an empty stack, and Repulsion Wave is
     * never foretold with exactly four mana available. A Galvanizer Combo decklist in the exception to never foretelling Bestial Uprising
     * (see {@link #bestialForetellException}) can't cast it from the hand.
     */
    public static boolean foretellRuleForbids(final Player ai, final SpellAbility sa) {
        if (sa == null || sa.getHostCard() == null || !isAi(ai)) {
            return false;
        }
        if (sa.isForetelling()) {
            if (!ai.getGame().getStack().isEmpty()) {
                return true;
            }
            if (named(sa.getHostCard(), REPULSION_WAVE)) {
                try {
                    return ComputerUtilMana.getAvailableManaEstimate(ai) + ai.getManaPool().totalMana() == 4;
                } catch (final RuntimeException e) {
                    return false;
                }
            }
            return false;
        }
        return sa.isSpell() && named(sa.getHostCard(), BESTIAL_UPRISING) && !bestialFromExile(sa) && galvanizerComboDecklist(ai)
                && bestialForetellException(ai);
    }

    /**
     * Galvanizer Combo decklist (Brett, 2026-12-19): with a counterspell in the hand, no extra turn banked and a Myr Galvanizer in play,
     * during its own main phases, TumbleBot saves the mana of the cheapest counterspell in its hand (by mana value): a spell or
     * ability that costs mana is ruled out when it would leave less than that available, unless it is an extra turn spell or
     * saving would stop an extra turn spell in the hand from being cast. With less than that available already, nothing is saved.
     */
    public static boolean counterReserveForbids(final Player ai, final SpellAbility sa) {
        if (sa == null || sa.getHostCard() == null || !isAi(ai) || sa.isManaAbility() || sa.getPayCosts() == null
                || sa.getPayCosts().getTotalMana() == null) {
            return false;
        }
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        if (!ph.isPlayerTurn(ai) || !ph.getPhase().isMain() || ph.getExtraTurnsBanked(ai) > 0
                || !any(play(ai), c -> named(c, MyrComboAi.GALVANIZER))) {
            return false;
        }
        Card cheapest = null;
        for (final Card c : hand(ai)) {
            if (cardHasApi(c, ApiType.Counter) && (cheapest == null || c.getCMC() < cheapest.getCMC())) {
                cheapest = c;
            }
        }
        final int cost = sa.getPayCosts().getTotalMana().getCMC();
        if (cheapest == null || cost <= 0 || isExtraTurnSpell(sa.getHostCard()) && sa.isSpell()
                || sa.isSpell() && cardHasApi(sa.getHostCard(), ApiType.Counter)) {
            return false;
        }
        try {
            final int saved = cheapest.getCMC();
            final int available = ComputerUtilMana.getAvailableManaEstimate(ai) + ai.getManaPool().totalMana();
            if (available < saved || available - cost >= saved) {
                return false;
            }
            for (final Card c : hand(ai)) {
                if (isExtraTurnSpell(c) && c.getCMC() <= available && available - saved < c.getCMC()) {
                    return false; // saving would stop an extra turn spell from being cast
                }
            }
            return true;
        } catch (final RuntimeException e) {
            return false;
        }
    }

    /**
     * Fewer than three creatures in play, no Myr card in the hand, and permanents that make at least seven mana together with
     * all of them untapped (each counted once, for the most mana one tap of it makes): Bestial Uprising may be foretold, with
     * a Galvanizer Combo decklist (Brett, 2026-12-19).
     */
    static boolean bestialForetellException(final Player ai) {
        if (smallLibrary(ai)) {
            return false; // the small library Wolf rule overrides it (Brett, 2026-12-19)
        }
        if (ai.getCreaturesInPlay().size() >= 3 || any(hand(ai), MyrComboAi::isMyr)) {
            return false;
        }
        int mana = 0;
        for (final Card c : play(ai)) {
            mana += mostManaFromTap(ai, c);
        }
        return mana >= 7;
    }

    /** No Isochron Scepter is cast without a flash sorcery card of mana value 2 or less in hand (Brett, 2026-12-18), for every deck. */
    public static boolean scepterRuleForbids(final Player ai, final SpellAbility sa) {
        return sa != null && sa.isSpell() && isAi(ai) && named(sa.getHostCard(), SCEPTER) && !scepterAllowed(ai);
    }

    /**
     * The options for a card put onto the battlefield without the ones the rules rule out (Brett, 2026-12-18): an Isochron
     * Scepter without a flash sorcery card of mana value 2 or less in hand (every deck); with a Galvanizer Combo decklist, no sorcery, and no
     * land unless nothing else is left. Without any rule-out left to choose from, all stay.
     */
    public static CardCollection optionFilter(final Player ai, final Iterable<Card> options, final ZoneType destination) {
        final CardCollection all = new CardCollection();
        if (options != null) {
            for (final Card c : options) {
                all.add(c);
            }
        }
        if (!isAi(ai) || all.isEmpty() || destination != ZoneType.Battlefield) {
            return all;
        }
        final boolean scepterOk = scepterAllowed(ai);
        final boolean deck = galvanizerComboDecklist(ai);
        boolean fromLibraryOrYard = true;
        for (final Card c : all) {
            fromLibraryOrYard &= c.isInZone(ZoneType.Library) || c.isInZone(ZoneType.Graveyard);
        }
        final CardCollection keep = new CardCollection();
        for (final Card c : all) {
            if (named(c, SCEPTER) && !scepterOk || deck && fromLibraryOrYard && c.isSorcery()) {
                continue;
            }
            keep.add(c);
        }
        if (keep.isEmpty()) {
            return all;
        }
        if (deck && fromLibraryOrYard) {
            final CardCollection nonlands = CardLists.filter(keep, c -> !c.isLand());
            if (!nonlands.isEmpty()) {
                return nonlands;
            }
        }
        return keep;
    }

    /**
     * (Brett, 2026-12-30) Any player's end step after which this player takes the next turn (an extra turn included, so
     * also their own end step before an extra turn). It was the end step of the opponent to their right.
     */
    public static boolean inRightOpponentsEndStep(final Player ai) {
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        return ph.is(PhaseType.END_OF_TURN) && ai.equals(ph.getNextTurn());
    }

    private static boolean inOwnMainPhase(final Player ai) {
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        return ph.isPlayerTurn(ai) && ph.getPhase() != null && ph.getPhase().isMain();
    }

    private static boolean canPayMana(final Player ai, final String cost, final SpellAbility context) {
        try {
            return ComputerUtilMana.canPayManaCost(new Cost(cost, false), context, ai, 0, false);
        } catch (final RuntimeException e) {
            return false;
        }
    }

    /** Whether the player can pay {@code sa}'s cost and {@code extra} more mana. */
    private static boolean canPayWith(final Player ai, final SpellAbility sa, final int extra) {
        try {
            sa.setActivatingPlayer(ai);
            return ComputerUtilMana.canPayManaCost(sa, ai, extra, false);
        } catch (final RuntimeException e) {
            return false;
        }
    }

    private static List<SpellAbility> chain(final SpellAbility sa) {
        final List<SpellAbility> out = new ArrayList<>();
        for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
            out.add(s);
        }
        return out;
    }

    private static boolean cardHasApi(final Card c, final ApiType api) {
        for (final SpellAbility sa : c.getSpellAbilities()) {
            for (final SpellAbility s : chain(sa)) {
                if (s.getApi() == api) {
                    return true;
                }
            }
        }
        return false;
    }

    private static SpellAbility firstSpell(final Card c) {
        for (final SpellAbility sa : c.getSpellAbilities()) {
            if (sa.isSpell()) {
                return sa;
            }
        }
        return null;
    }

    private static SpellAbility activated(final Card c, final ApiType api) {
        for (final SpellAbility sa : c.getSpellAbilities()) {
            if (sa.isActivatedAbility() && !sa.isManaAbility() && sa.getApi() == api) {
                return sa;
            }
        }
        return null;
    }

    private static boolean isSorceryOf(final Card c, final int minMv) {
        return c.isSorcery() && c.getCMC() >= minMv;
    }

    private static boolean isExtraTurnSpell(final Card c) {
        return cardHasApi(c, ApiType.AddTurn);
    }

    static boolean isFog(final Card c) {
        return cardHasApi(c, ApiType.Fog) || named(c, REPULSION_WAVE); // Repulsion Wave is a fog effect (Brett, 2026-12-19)
    }

    // ------------------------------------------------------------------ the stack

    private static List<SpellAbility> opponentsSorceries(final Player ai, final int minMv) {
        final List<SpellAbility> out = new ArrayList<>();
        for (final SpellAbilityStackInstance si : ai.getGame().getStack()) {
            final SpellAbility s = si.getSpellAbility();
            if (s != null && s.isSpell() && s.getHostCard() != null && s.getHostCard().isSorcery()
                    && si.getActivatingPlayer() != null && si.getActivatingPlayer().isOpponentOf(ai)
                    && s.getHostCard().getCMC() >= minMv) {
                out.add(s);
            }
        }
        return out;
    }

    /** A counterspell's spell that can target {@code target}, or null. */
    private static SpellAbility counterFor(final Player ai, final Card c, final SpellAbility target) {
        for (final SpellAbility sa : c.getSpellAbilities()) {
            if (!sa.isSpell() || sa.getApi() != ApiType.Counter || !sa.usesTargeting()) {
                continue;
            }
            sa.setActivatingPlayer(ai);
            try {
                if (sa.canTargetSpellAbility(target)) {
                    return sa;
                }
            } catch (final RuntimeException e) {
                // a target the restrictions can't judge: not this one
            }
        }
        return null;
    }

    /**
     * A flash counterspell (a flash sorcery, if {@code sorceryOnly}) in the graveyard that could counter one of the
     * opponents' sorceries of mana value 3 or more on the stack, and that the player could cast after paying
     * {@code extra} mana: the card, or null.
     */
    private static Card graveyardCounter(final Player ai, final int extra, final boolean sorceryOnly) {
        for (final SpellAbility target : opponentsSorceries(ai, 3)) {
            for (final Card c : yard(ai)) {
                if (!c.hasFlashSupertype() || (sorceryOnly && !c.isSorcery())) {
                    continue;
                }
                final SpellAbility counter = counterFor(ai, c, target);
                if (counter != null && canPayWith(ai, counter, extra)) {
                    return c;
                }
            }
        }
        return null;
    }

    private static boolean handCanCounter(final Player ai) {
        for (final SpellAbility target : opponentsSorceries(ai, 3)) {
            for (final Card c : hand(ai)) {
                final SpellAbility counter = counterFor(ai, c, target);
                if (counter != null && canPayWith(ai, counter, 0)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The Myr of {@code ai} that the spell or ability would destroy or exile. */
    private static CardCollection threatenedMyr(final Player ai, final SpellAbility top) {
        final CardCollection out = new CardCollection();
        if (top == null || top.getActivatingPlayer() == null || !top.getActivatingPlayer().isOpponentOf(ai)) {
            return out;
        }
        final Game game = ai.getGame();
        for (final SpellAbility s : chain(top)) {
            final ApiType api = s.getApi();
            if (api == null) {
                continue;
            }
            final String dest = s.getParamOrDefault("Destination", "");
            final boolean single = api == ApiType.Destroy || (api == ApiType.ChangeZone && "Exile".equals(dest));
            final boolean all = api == ApiType.DestroyAll || (api == ApiType.ChangeZoneAll && "Exile".equals(dest));
            if (single && s.usesTargeting()) {
                for (final Card c : s.getTargets().getTargetCards()) {
                    if (ai.equals(c.getController()) && MyrComboAi.isMyr(c) && !out.contains(c)) {
                        out.add(c);
                    }
                }
            } else if (all) {
                final String valid = s.hasParam("ValidCards") ? s.getParam("ValidCards") : s.getParam("ChangeType");
                if (valid == null) {
                    continue;
                }
                for (final Card c : CardLists.getValidCards(game.getCardsIn(ZoneType.Battlefield), valid,
                        s.getActivatingPlayer(), s.getHostCard(), s)) {
                    if (ai.equals(c.getController()) && MyrComboAi.isMyr(c) && !out.contains(c)) {
                        out.add(c);
                    }
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ what may be cast at all

    /** Whether the Myr rules forbid TumbleBot to cast or activate {@code sa} now (checked in AiController.canPlaySa). */
    public static boolean forbids(final Player ai, final SpellAbility sa) {
        if (foodRuleForbids(ai, sa)) {
            return true;
        }
        if (sa != null && isAi(ai) && ai.getGame().getPhaseHandler().getExtraTurnsBanked(ai) >= 7) {
            for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
                if (s.getApi() == ApiType.AddTurn) {
                    return true; // (Brett, 2026-12-17) seven extra turns banked: no more extra turn spells
                }
            }
        }
        if (sa != null && sa.isSpell() && sa.getHostCard() != null && BESTIAL_UPRISING.equals(nameOf(sa)) && isAi(ai)
                && smallLibrary(ai) && wolvesAtLimit(ai)) {
            return true; // no Wolves (enough of them) and no draw (short library): nothing to cast it for
        }
        if (tokenRuleForbids(ai, sa)) {
            return true; // the one token rule (Brett, 2026-12-18)
        }
        if (scepterRuleForbids(ai, sa)) {
            return true; // no Isochron Scepter without a flash sorcery of mana value 2 or less in hand (Brett, 2026-12-18)
        }
        if (foretellRuleForbids(ai, sa)) {
            return true; // the foretell rules (Brett, 2026-12-19)
        }
        if (transmuteRuleForbids(ai, sa)) {
            return true; // no transmuting Muddle the Mixture (Brett, 2026-12-19)
        }
        if (galvanizerComboDecklist(ai) && counterReserveForbids(ai, sa)) {
            return true; // mana saved for the cheapest counterspell in hand (Brett, 2026-12-19)
        }
        if (sa != null && sa.isSpell() && sa.getHostCard() != null && SAIL.equals(nameOf(sa)) && isAi(ai)
                && !ai.getGame().getStack().isEmpty()) {
            return true; // never with anything on the stack (Brett, 2026-12-16)
        }
        if (sa != null && sa.isSpell() && sa.getHostCard() != null && SAIL.equals(nameOf(sa)) && isAi(ai) && libraryRuleRefusesSail(ai)) {
            return true; // (Brett, 2026-12-16, every deck) a short library and opponents with plenty
        }
        if (sa != null && isAi(ai) && sa.isActivatedAbility() && sa.getApi() == ApiType.ChangeZone
                && named(sa.getHostCard(), "Clockwork Portal") && !portalWorthIt(ai)) {
            return true; // (Brett, 2026-12-17) only for a cost it can't pay by colour and has more than enough mana for
        }
        if (sa == null || sa.getHostCard() == null || !isAi(ai)) {
            return false;
        }
        final boolean deck = galvanizerComboDecklist(ai);
        final String name = nameOf(sa);
        if (MyrComboAi.isPropagatorCopy(sa)) {
            return !inRightOpponentsEndStep(ai); // the Galvanizer loop plays its copies itself
        }
        if (deck && sa.isForetelling()) {
            return BESTIAL_UPRISING.equals(name) && !bestialForetellException(ai);
        }
        if (ConcourseAi.CONCOURSE.equals(name) && sa.isActivatedAbility() && sa.getApi() == ApiType.Draw && smallLibrary(ai)) {
            return true; // (Brett, 2026-12-20) the same library size rule as Bestial Uprising's draw
        }
        if (BESTIAL_UPRISING.equals(name) && sa.isSpell() && smallLibrary(ai)) {
            return wolvesAtLimit(ai); // the Wolves, whatever else the Myr rules say, unless there are enough of them
        }
        if (name.equals("Clockwork Portal") && sa.isActivatedAbility() && sa.getApi() == ApiType.ChangeZone && myrSpellCastable(ai)) {
            return true; // a Myr spell comes before sacrificing the Portal for a land (Brett, 2026-12-16)
        }
        if ("Overclock".equals(name) && sa.isSpell() && sa.getPayCosts() != null && sa.getPayCosts().getTotalMana() != null
                && sa.getPayCosts().getTotalMana().getCMC() > 2 && myrSpellCastable(ai)) {
            return true; // a Myr spell comes before a costly Overclock (Brett, 2026-12-17)
        }
        if (BESTIAL_UPRISING.equals(name) && sa.isSpell() && !bestialFromExile(sa) && myrInHandYardOrPlay(ai)) {
            final int mode = bestialMode(ai, sa);
            return mode == 0 || mode == 1 && wolvesAtLimit(ai) || myrSpellCastable(ai); // Myr spells first, then only the allowed modes
        }
        if (named(sa.getHostCard(), MyrComboAi.GALVANIZER) && sa.isActivatedAbility() && sa.getApi() == ApiType.UntapAll) {
            return !galvanizerMayUntap(ai); // the loop in MyrComboAi.galvanizerPairNextStep untaps; the AI's own logic only after every Myr is tapped
        }
        if (isUnitClone(sa)) {
            return deck; // only the listed targets, chosen by priorityPlay
        }
        switch (name) {
            case INDUSTRY_CHARM:
                return deck && sa.isSpell(); // only the two ways of priorityPlay
            case OUTPLAY:
                return deck && sa.isSpell(); // only as priorityPlay decides
            case CRYPTIC_LICH:
                return deck && sa.isSpell() && !lichAllowed(ai);
            case SAIL:
                return deck && sa.isSpell() && !sailAllowed(ai, sa);
            case RECOLLECTION:
                return deck && sa.isSpell() && recollectionTarget(ai) == null;
            case JETSAM_TROVE:
                return deck && sa.getApi() == ApiType.Token && !jetsamAllowed(ai);
            case DABBLERS:
                if (sa.getApi() == ApiType.PutCounter) {
                    return !inRightOpponentsEndStep(ai);
                }
                if (sa.getApi() == ApiType.TapOrUntap) {
                    return true; // only dabblerPlay, with its own target
                }
                if (sa.getApi() == ApiType.Draw) {
                    return !(canPayMana(ai, "U U G G", sa) && any(hand(ai), Card::isArtifact));
                }
                return false;
            default:
                return false;
        }
    }

    private static boolean lowPowerFodder(final Player ai, final boolean toughnessForManaMyr, final boolean nonMyrPt2) {
        final CardCollectionView mine = play(ai);
        if (any(mine, c -> c.isCreature() && MyrComboAi.isMyr(c) && !c.getType().isLegendary()
                && !MyrComboAi.isManaMyr(c) && c.getNetPower() <= 1)) {
            return true;
        }
        final CardCollection manaMyr = CardLists.filter(mine, c -> c.isCreature() && MyrComboAi.isManaMyr(c));
        if (manaMyr.size() >= 2 && any(manaMyr, c -> toughnessForManaMyr ? c.getNetToughness() <= 1 : c.getNetPower() <= 1)) {
            return true;
        }
        return any(mine, c -> c.isCreature() && !MyrComboAi.isMyr(c)
                && (nonMyrPt2 ? (c.getNetPower() <= 2 || c.getNetToughness() <= 2) : c.getNetPower() <= 1));
    }

    /** Bestial Uprising's one allowed mode (a Myr in hand, graveyard or battlefield, not cast from exile), else null. */
    public static List<AbilitySub> bestialChoice(final Player ai, final SpellAbility sa, final List<AbilitySub> possible) {
        if (sa != null && named(sa.getHostCard(), BESTIAL_UPRISING) && possible != null && isAi(ai) && wolvesAtLimit(ai)) {
            // (Brett, 2026-12-16) as many Wolves as the Myr limit allows: never the Wolf mode again
            if (!myrInHandYardOrPlay(ai) || bestialFromExile(sa) || bestialMode(ai, sa) == 2) {
                for (final AbilitySub sub : possible) {
                    if (sub.getApi() == ApiType.Draw) {
                        return Lists.newArrayList(sub);
                    }
                }
            }
            return null;
        }
        if (sa != null && named(sa.getHostCard(), BESTIAL_UPRISING) && possible != null && isAi(ai) && smallLibrary(ai)) {
            for (final AbilitySub sub : possible) {
                if (sub.getApi() == ApiType.Token) {
                    return Lists.newArrayList(sub); // only the Wolves, from exile too (Brett, 2026-12-16)
                }
            }
        }
        if (sa != null && named(sa.getHostCard(), BESTIAL_UPRISING) && possible != null && isAi(ai) && myrInHandYardOrPlay(ai)
                && !bestialFromExile(sa)) {
            final int mode = bestialMode(ai, sa);
            for (final AbilitySub sub : possible) {
                if (mode == 1 && sub.getApi() == ApiType.Token || mode == 2 && sub.getApi() == ApiType.Draw) {
                    return Lists.newArrayList(sub);
                }
            }
        }
        return null;
    }

    /** The one cutoff for everything that makes tokens (Brett, 2026-12-18): as many creatures as {@link MyrComboAi#myrLimit}. */
    static boolean wolvesAtLimit(final Player ai) {
        return MyrComboAi.creaturesAtLimit(ai);
    }

    /** The token rule: with enough creatures, no spell or ability that makes tokens (Brett, 2026-12-18). */
    public static boolean tokenRuleForbids(final Player ai, final SpellAbility sa) {
        if (sa == null || !isAi(ai) || !MyrComboAi.creaturesAtLimit(ai)) {
            return false;
        }
        for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
            if (s.getApi() == ApiType.Token || s.getApi() == ApiType.CopyPermanent) {
                return true;
            }
        }
        return false;
    }

    /** The number of creatures plus 4 is more than the cards in the library: Bestial Uprising makes Wolves, never draws. */
    static boolean smallLibrary(final Player ai) {
        return ai.getCreaturesInPlay().size() + 4 > librarySize(ai);
    }

    /** With a small library, the Wolf mode of Bestial Uprising is cast whenever it can be (any deck). */
    public static SpellAbility wolvesFirst(final Player ai, final Iterable<SpellAbility> options, final Predicate<SpellAbility> approve) {
        if (!isAi(ai) || !smallLibrary(ai) || wolvesAtLimit(ai)) {
            return null;
        }
        for (final SpellAbility sa : options) {
            if (sa.isSpell() && named(sa.getHostCard(), BESTIAL_UPRISING) && !sa.isForetelling() && approve.test(sa)) {
                return sa;
            }
        }
        return null;
    }

    private static boolean bestialFromExile(final SpellAbility sa) {
        final Card host = sa.getHostCard();
        return host.isInZone(ZoneType.Exile) || host.getCastFrom() != null && host.getCastFrom().getZoneType() == ZoneType.Exile;
    }

    /**
     * Brett, 2026-12-16 (every deck; for any spell or effect that untaps all the AI's lands since 2026-12-28): with such a
     * spell or ability of the AI's own on top of the stack (the Wolf mode of Bestial Uprising, say), the AI taps every
     * untapped land for mana first; it untaps them, and the mana waits in the pool for the rest of the phase.
     */
    public static SpellAbility tapLandsBeforeUntapAll(final Player ai, final Predicate<SpellAbility> approve) {
        if (!isAi(ai) || ai.getGame().getStack().isEmpty()) {
            return null;
        }
        final SpellAbilityStackInstance top = ai.getGame().getStack().peek();
        final SpellAbility spell = top == null ? null : top.getSpellAbility();
        if (spell == null || !ai.equals(top.getActivatingPlayer())) {
            return null;
        }
        boolean untapsLands = false;
        for (SpellAbility s = spell; s != null; s = s.getSubAbility()) {
            final String valid = s.getParamOrDefault("ValidCards", "");
            untapsLands |= s.getApi() == ApiType.UntapAll && valid.contains("Land") && !valid.contains("OppCtrl");
        }
        if (!untapsLands) {
            return null;
        }
        for (final Card c : play(ai)) {
            if (c.isLand() && !c.isTapped()) {
                for (final SpellAbility m : c.getManaAbilities()) {
                    if (m.getPayCosts() != null && m.getPayCosts().hasTapCost() && m.getPayCosts().getTotalMana().getCMC() == 0) {
                        m.setActivatingPlayer(ai);
                        if (approve.test(m)) {
                            return m;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static int librarySize(final Player p) {
        return p.getCardsIn(ZoneType.Library).size();
    }

    /** Fewer than ten cards in the library while every opponent's library holds more than six: Sail into the West is refused. */
    private static boolean libraryRuleRefusesSail(final Player ai) {
        if (librarySize(ai) >= 10) {
            return false;
        }
        for (final Player opp : ai.getOpponents()) {
            if (!opp.hasLost() && librarySize(opp) < 7) {
                return false;
            }
        }
        return true;
    }

    /**
     * Brett, 2026-12-16 (every deck): with fewer than ten cards in its library and an opponent with fewer than seven in
     * theirs, the AI casts Sail into the West when it is about to lose: lethal combat damage after blockers, an upkeep with
     * no cards in its library, or a draw on the stack for more cards than its library holds.
     */
    public static SpellAbility sailToSurvive(final Player ai, final CardCollectionView hand, final Predicate<SpellAbility> approve) {
        if (!isAi(ai) || librarySize(ai) >= 10 || !ai.getGame().getStack().isEmpty()) {
            return null;
        }
        boolean shortOpponent = false;
        for (final Player opp : ai.getOpponents()) {
            shortOpponent |= !opp.hasLost() && librarySize(opp) < 7;
        }
        if (!shortOpponent || !aboutToLose(ai)) {
            return null;
        }
        for (final Card c : hand) {
            if (named(c, SAIL)) {
                for (final SpellAbility s : c.getSpellAbilities()) {
                    s.setActivatingPlayer(ai);
                    if (s.isSpell() && approve.test(s)) {
                        return s;
                    }
                }
            }
        }
        return null;
    }

    private static boolean aboutToLose(final Player ai) {
        final Game game = ai.getGame();
        final PhaseHandler ph = game.getPhaseHandler();
        if (ph.is(PhaseType.COMBAT_DECLARE_BLOCKERS) && game.getCombat() != null
                && ComputerUtilCombat.lifeThatWouldRemain(ai, game.getCombat()) <= 0) {
            return true;
        }
        if (ph.is(PhaseType.UPKEEP) && ph.isPlayerTurn(ai) && librarySize(ai) == 0) {
            return true;
        }
        final int library = librarySize(ai);
        for (final SpellAbilityStackInstance si : game.getStack()) {
            for (SpellAbility s = si.getSpellAbility(); s != null; s = s.getSubAbility()) {
                if (s.getApi() == ApiType.Draw && s.getHostCard() != null) {
                    try {
                        final int n = AbilityUtils.calculateAmount(s.getHostCard(), s.getParamOrDefault("NumCards", "1"), s);
                        final Iterable<Player> who = s.usesTargeting() ? s.getTargets().getTargetPlayers()
                                : AbilityUtils.getDefinedPlayers(s.getHostCard(), s.getParamOrDefault("Defined", "You"), s);
                        for (final Player p : who) {
                            if (p.equals(ai) && n > library) {
                                return true;
                            }
                        }
                    } catch (final RuntimeException e) {
                        // an amount that can't be read ahead of time
                    }
                }
            }
        }
        return false;
    }

    /** Whether the hand holds a Myr card the AI could cast now. */
    private static boolean myrSpellCastable(final Player ai) {
        for (final Card c : hand(ai)) {
            if (MyrComboAi.isMyr(c) && !c.isLand()) {
                for (final SpellAbility s : c.getSpellAbilities()) {
                    if (s.isSpell() && canPayWith(ai, s, 0)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Bestial Uprising (not cast from exile) with a Myr in hand, graveyard or battlefield: 1 = the Wolf mode (only to afford
     * Emrakul), 2 = the draw mode (two creatures, or an empty hand and a creature), 0 = neither.
     */
    static int bestialMode(final Player ai, final SpellAbility sa) {
        final CardCollectionView hand = hand(ai);
        if (any(hand, c -> named(c, MyrComboAi.EMRAKUL)) && wolfAffordsEmrakul(ai, sa.getHostCard().getCMC())) {
            return 1;
        }
        final int creatures = ai.getCreaturesInPlay().size();
        final boolean emptyHand = !any(hand, c -> !c.isLand() && !named(c, BESTIAL_UPRISING));
        return creatures >= 2 || emptyHand && creatures >= 1 ? 2 : 0;
    }

    /** Emrakul can't be paid now, but can after Bestial Uprising's cost and its untap of every land. */
    private static boolean wolfAffordsEmrakul(final Player ai, final int bestialCost) {
        try {
            final int floating = ai.getManaPool().totalMana();
            final int now = ComputerUtilMana.getAvailableManaEstimate(ai) + floating;
            if (now >= 14) {
                return false;
            }
            int lands = 0;
            int untappedLands = 0;
            for (final Card c : play(ai)) {
                if (c.isLand()) {
                    final int m = mostManaFromTap(ai, c);
                    lands += m;
                    untappedLands += c.isTapped() ? 0 : m;
                }
            }
            // every untapped land is tapped before the Wolves untap them again: that mana and the lands' mana twice over
            final int other = Math.max(0, now - floating - untappedLands);
            if (untappedLands + other + floating < bestialCost) {
                return false;
            }
            return untappedLands + other + floating - bestialCost + lands >= 14;
        } catch (final RuntimeException e) {
            return false;
        }
    }

    /** Cryptic Lich's conditions. */
    static boolean lichAllowed(final Player ai) {
        if (!opponentsSorceries(ai, 0).isEmpty()) {
            return true;
        }
        if (!inRightOpponentsEndStep(ai)) {
            return false;
        }
        if (any(yard(ai), c -> isSorceryOf(c, 4))) {
            return true;
        }
        boolean weakOpponent = false;
        for (final Player opp : ai.getOpponents()) {
            if (!opp.hasLost() && opp.getLife() < 16 && opp.getCreaturesInPlay().size() <= 1) {
                weakOpponent = true;
            }
        }
        if (weakOpponent && ai.getLife() > 14 && lowPowerFodder(ai, false, false)) {
            return true;
        }
        return ai.getLife() < 13 && lowPowerFodder(ai, true, true);
    }

    /** Sail into the West: what the hand holds, the graveyard, Recollection first, and when. */
    static boolean sailAllowed(final Player ai, final SpellAbility sail) {
        if (!ai.getGame().getStack().isEmpty()) {
            return false; // never with anything on the stack (Brett, 2026-12-16)
        }
        if (libraryRuleRefusesSail(ai)) {
            return false; // priorityPlay does not pass through forbids: a short library and opponents with plenty (Embark kills)
        }
        final CardCollectionView hand = hand(ai);
        if (any(hand, MyrComboAi::isMyr) || any(hand, c -> isSorceryOf(c, 4)) || any(hand, c -> named(c, DEPLETED_WEALD))) {
            return false;
        }
        if (any(hand, c -> named(c, MyrComboAi.EMRAKUL)) && ai.getCreaturesInPlay().size() > 4 && ai.getLife() < 15) {
            return false;
        }
        if (!returnListPresent(ai)) {
            return false;
        }
        // with a sorcery of mana value 4 or more in the graveyard, Unbidden Recollection first
        if (any(yard(ai), c -> isSorceryOf(c, 4))) {
            for (final Card c : hand) {
                if (named(c, RECOLLECTION)) {
                    final SpellAbility rec = firstSpell(c);
                    if (rec != null && canPayWith(ai, rec, 0) && recollectionTarget(ai) != null) {
                        return false;
                    }
                }
            }
        }
        SAIL_COUNTER.remove(ai.getId());
        if (inRightOpponentsEndStep(ai)) {
            return true;
        }
        if (inOwnMainPhase(ai) && canPayMana(ai, "1 U U U G G", sail)) {
            return true;
        }
        final Card counter = graveyardCounter(ai, sail.getPayCosts() == null ? 3 : sail.getPayCosts().getTotalMana().getCMC(), false);
        if (counter != null) {
            SAIL_COUNTER.put(ai.getId(), counter.getId());
            return true;
        }
        return false;
    }

    /** Unbidden Recollection's target when it may be cast now, or null. */
    static Card recollectionTarget(final Player ai) {
        if (inRightOpponentsEndStep(ai)) {
            Card best = null;
            for (final Card c : yard(ai)) {
                if (c.isSorcery() && (best == null || c.getCMC() > best.getCMC())) {
                    best = c;
                }
            }
            // (Brett, 2026-12-30) the choose list picks among the sorceries; otherwise the one of highest mana value
            final Card listed = MyrComboAi.pick(ai, CardLists.filter(yard(ai), Card::isSorcery), ZoneType.Hand);
            if (listed != null) {
                return listed;
            }
            if (best != null) {
                return best;
            }
        }
        if (!opponentsSorceries(ai, 3).isEmpty() && !handCanCounter(ai)) {
            final Card counter = graveyardCounter(ai, 2, true);
            if (counter != null) {
                return counter;
            }
        }
        for (final Card c : yard(ai)) {
            if (c.isSorcery() && isExtraTurnSpell(c)) {
                final SpellAbility spell = firstSpell(c);
                if (spell != null && canPayWith(ai, spell, 2)) {
                    return c;
                }
            }
        }
        return null;
    }

    /** Jetsam Trove: whenever able, unless the player's life is low and the opponent's board threatens it. */
    static boolean jetsamAllowed(final Player ai) {
        final int life = ai.getLife();
        if (life < 8) {
            return false;
        }
        if (life >= 15) {
            return true;
        }
        boolean threat1 = false;
        boolean threat2 = false;
        for (final Player opp : ai.getOpponents()) {
            final CardCollection creatures = opp.getCreaturesInPlay();
            int power = 0;
            for (final Card c : creatures) {
                power += Math.max(0, c.getNetPower());
                if (c.getNetPower() >= 4 && (c.hasKeyword(Keyword.FLYING) || c.getNetToughness() >= 3)) {
                    threat1 = true;
                }
                if (c.getNetPower() >= 2 && (c.hasKeyword(Keyword.MENACE) || c.hasKeyword(Keyword.FLYING)
                        || c.getNetToughness() >= 2)) {
                    threat2 = true;
                }
            }
            if (power >= 5) {
                threat1 = true;
            }
            if (creatures.size() >= 6) {
                threat2 = true;
            }
        }
        return !(threat1 && threat2);
    }

    // ------------------------------------------------------------------ the cards to return

    /**
     * The Sail into the West list (Brett, 2026-12-30: once the return list, now for Sail into the West only, Galvanizer Combo decklists only):
     * where a card in the player's graveyard stands in the order Sail returns cards (1 first), or {@link Integer#MAX_VALUE}
     * for a card not on the list.
     */
    static int returnRank(final Player ai, final Card c) {
        final CardCollectionView mine = play(ai);
        final CardCollectionView hand = hand(ai);
        if (named(c, MyrComboAi.GALVANIZER) && count(mine, x -> named(x, MyrComboAi.GALVANIZER)) == 1
                && !any(hand, x -> named(x, MyrComboAi.GALVANIZER))) {
            return 1;
        }
        if (isExtraTurnSpell(c) && (any(hand, x -> isSorceryOf(x, 4))
                || count(mine, x -> named(x, MyrComboAi.GALVANIZER)) >= 2
                || any(mine, x -> named(x, MyrComboAi.PROPAGATOR) || named(x, MyrComboAi.TWISTED)
                    || (x.isCreature() && x.getNetPower() >= 4)
                    || (x.isArtifact() && !x.isCreature() && !x.isToken() && x.getManaAbilities().isEmpty())
                    || named(x, "Myr Winnower") || named(x, "Shimmer Myr") || named(x, "Lodestone Myr")
                    || (MyrComboAi.isMyr(x) && x.getType().isLegendary())))) {
            return 2;
        }
        if (isSorceryOf(c, 4)) {
            return 3;
        }
        if (named(c, DEPLETED_WEALD)) {
            return 4;
        }
        if (named(c, ConcourseAi.CONCOURSE)) {
            return 5; // (Brett, 2026-12-18)
        }
        if (named(c, MyrComboAi.PROPAGATOR) && !any(hand, x -> named(x, MyrComboAi.PROPAGATOR))
                && !any(mine, x -> named(x, MyrComboAi.PROPAGATOR)) && !any(hand, x -> isSorceryOf(x, 5))
                && count(mine, MyrComboAi::isMyr) < 3) {
            return 6;
        }
        if (named(c, SAIL)) {
            return 7;
        }
        if (isFog(c)) {
            return 8;
        }
        final CardCollectionView yard = yard(ai);
        if (named(c, ASTRAL_EYE) && any(yard, MyrComboAi::isMyr)) {
            return 9;
        }
        if (MyrComboAi.isMyr(c) && any(yard, x -> named(x, ASTRAL_EYE))) {
            return 9;
        }
        if (named(c, RECOLLECTION)) {
            return 10;
        }
        // last: a card that puts cards into the hand, while Sail into the West is the only nonland card in the hand
        // (Brett, 2026-12-17)
        final CardCollection nonlands = CardLists.filter(hand, x -> !x.isLand());
        if (nonlands.size() == 1 && named(nonlands.getFirst(), SAIL) && putsCardsInHand(c)) {
            return 11;
        }
        return Integer.MAX_VALUE;
    }

    /** A card with a spell, ability or trigger that draws cards or puts cards into its controller's hand. */
    private static boolean putsCardsInHand(final Card c) {
        final List<SpellAbility> roots = new ArrayList<>(c.getSpellAbilities());
        for (final forge.game.trigger.Trigger t : c.getTriggers()) {
            final SpellAbility ex = t.ensureAbility();
            if (ex != null) {
                roots.add(ex);
            }
        }
        for (final SpellAbility root : roots) {
            for (SpellAbility s = root; s != null; s = s.getSubAbility()) {
                final ApiType api = s.getApi();
                if (api == ApiType.Draw) {
                    return true;
                }
                if ((api == ApiType.ChangeZone || api == ApiType.ChangeZoneAll)
                        && "Hand".equals(s.getParamOrDefault("Destination", ""))) {
                    return true;
                }
                if (api == ApiType.Dig && "Hand".equals(s.getParamOrDefault("DestinationZone", ""))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** One of the cards on the return list is in the player's graveyard (Hardy Renewal and Sail need one). */
    static boolean returnListPresent(final Player ai) {
        return any(yard(ai), c -> returnRank(ai, c) != Integer.MAX_VALUE);
    }

    private static boolean returnsCards(final SpellAbility sa) {
        final String name = nameOf(sa);
        return HARDY_RENEWAL.equals(name) || SAIL.equals(name) || RECOLLECTION.equals(name) || graveyardToHand(sa);
    }

    /** A zone change from the graveyard to the hand (a card put on top of the library counts as one to the hand). */
    private static boolean graveyardToHand(final SpellAbility sa) {
        if (sa == null || sa.getApi() != ApiType.ChangeZone) {
            return false;
        }
        final String origin = sa.getParamOrDefault("Origin", "");
        final String dest = sa.getParamOrDefault("Destination", "");
        return origin.contains("Graveyard") && !origin.contains("Library")
                && MyrComboAi.ruleZone(sa, ZoneType.smartValueOf(dest.split(",")[0].trim())) == ZoneType.Hand;
    }

    /** The card Hardy Renewal or Unbidden Recollection targets next among {@code options}, or null. */
    public static Card returnTarget(final Player ai, final SpellAbility sa, final Iterable<Card> options) {
        if (!returnsCards(sa) || !isAi(ai) || !galvanizerComboDecklist(ai)) {
            return null;
        }
        if (RECOLLECTION.equals(nameOf(sa))) {
            final Card planned = recollectionTarget(ai);
            if (planned != null) {
                for (final Card c : options) {
                    if (c.equals(planned)) {
                        return c;
                    }
                }
            }
        }
        return null; // (Brett, 2026-12-30) the return list is Sail into the West's only: the choose list picks the rest
    }

    /** Sail into the West's "up to two cards" to return, in the order of the list; null for another choice. */
    public static CardCollectionView returnChoices(final Player ai, final SpellAbility sa, final CardCollectionView options, final int max) {
        if (!SAIL.equals(nameOf(sa)) || sa.getApi() != ApiType.ChooseCard || !isAi(ai) || !galvanizerComboDecklist(ai)) {
            return null;
        }
        final CardCollection ranked = new CardCollection();
        final Integer counterId = SAIL_COUNTER.remove(ai.getId());
        if (counterId != null) {
            for (final Card c : options) {
                if (c.getId() == counterId) {
                    ranked.add(c);
                }
            }
        }
        final List<Card> rest = new ArrayList<>();
        for (final Card c : options) {
            if (!ranked.contains(c) && returnRank(ai, c) != Integer.MAX_VALUE) {
                rest.add(c);
            }
        }
        rest.sort(Comparator.comparingInt(c -> returnRank(ai, c)));
        ranked.addAll(rest);
        if (ranked.isEmpty()) {
            return null;
        }
        while (ranked.size() > max) {
            ranked.remove(ranked.size() - 1);
        }
        return ranked;
    }

    // ------------------------------------------------------------------ sacrifices

    private static boolean hasLeavesPlayTrigger(final Card c) {
        for (final Trigger t : c.getTriggers()) {
            if (t.getMode() != TriggerType.ChangesZone) {
                continue;
            }
            final String valid = t.getParamOrDefault("ValidCard", "");
            final String dest = t.getParamOrDefault("Destination", "");
            final String origin = t.getParamOrDefault("Origin", "Battlefield");
            if (valid.contains("Self") && dest.contains("Graveyard") && (origin.contains("Battlefield") || "Any".equals(origin))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Where a permanent stands on the Sacrifice List of a Myr Tribal decklist (1 first), or
     * {@link Integer#MAX_VALUE} for one not on it (Brett, 2027-01-01). The first entry that fits counts.
     */
    static int sacrificeRank(final Player ai, final Card c) {
        final boolean creature = c.isCreature();
        final boolean artifact = c.isArtifact();
        final boolean servitor = named(c, "Myr Servitor");
        final boolean manaMyr = any(play(ai), MyrComboAi::isManaMyr);
        if (servitor && count(play(ai), x -> named(x, "Myr Servitor")) >= 2) {
            return 1;
        }
        if (c.isToken() && c.getType().hasSubtype("Food")) {
            return 2;
        }
        if (named(c, "Myr Sire")) {
            return 3;
        }
        if (named(c, "Myr Retriever") && any(yard(ai), x -> x.isArtifact() && !x.isLand())) {
            return 4;
        }
        if (artifact && !creature && hasLeavesPlayTrigger(c)) {
            return 5;
        }
        if (named(c, "Perilous Myr")) {
            return 6;
        }
        if (!servitor && creature && hasLeavesPlayTrigger(c)) {
            return 7;
        }
        if (c.isToken() && c.getType().hasSubtype("Treasure")) {
            return 8;
        }
        if (c.isToken() && artifact && !creature) {
            return 9;
        }
        if (c.isLand() && c.isArtifact() && manaMyr) {
            return 10;
        }
        if (c.isToken() && creature && (!artifact && (c.getNetPower() <= 1 || c.getNetPower() + c.getNetToughness() <= 5)
                || MyrComboAi.isMyr(c) && c.getNetPower() <= 2)) {
            return 11;
        }
        if (artifact && !creature && c.getCMC() <= 1) {
            return 12;
        }
        if (MyrComboAi.isManaMyr(c) && c.getCMC() <= 2 && count(play(ai), MyrComboAi::isManaMyr) >= 2) {
            return 13;
        }
        if (servitor && !any(yard(ai), x -> named(x, "Myr Servitor"))) {
            return 14;
        }
        if (!servitor && creature && c.getCMC() == 1) {
            return 15;
        }
        if (c.isLand()) {
            return 16;
        }
        return Integer.MAX_VALUE;
    }

    private static final String WINNOWER = "Myr Winnower";

    private static boolean isFoodLifegain(final SpellAbility sa) {
        return sa != null && sa.isActivatedAbility() && sa.getApi() == ApiType.GainLife && sa.getHostCard() != null
                && sa.getHostCard().getType().hasSubtype("Food");
    }

    /** (Brett, 2027-01-02) A Myr Tribal decklist keeps its Food's lifegain for when it prevents a lethal hit. */
    static boolean foodRuleForbids(final Player ai, final SpellAbility sa) {
        return isFoodLifegain(sa) && isAi(ai) && myrTribalDecklist(ai) && !foodPreventsLethal(ai);
    }

    /**
     * Whether the combat after blocks, or an opponent's damage or life loss on the stack, would take this player to 0
     * or less, and their untapped Foods give enough life to stay above it.
     */
    private static boolean foodPreventsLethal(final Player ai) {
        final Game game = ai.getGame();
        int gain = 0;
        for (final Card c : play(ai)) {
            for (final SpellAbility sa : c.getSpellAbilities()) {
                if (isFoodLifegain(sa) && !c.isTapped()) {
                    gain += lifeAmount(sa);
                }
            }
        }
        int coming = 0;
        int eaten = 0;
        for (final SpellAbilityStackInstance si : game.getStack()) {
            for (SpellAbility s = si.getSpellAbility(); s != null; s = s.getSubAbility()) {
                if (ai.equals(si.getActivatingPlayer())) {
                    eaten += isFoodLifegain(s) ? lifeAmount(s) : 0;
                } else if ((s.getApi() == ApiType.DealDamage || s.getApi() == ApiType.LoseLife) && s.getHostCard() != null) {
                    try {
                        final String amount = s.getApi() == ApiType.DealDamage ? "NumDmg" : "LifeAmount";
                        final boolean hits = s.usesTargeting() ? Lists.newArrayList(s.getTargets().getTargetPlayers()).contains(ai)
                                : Lists.newArrayList(AbilityUtils.getDefinedPlayers(s.getHostCard(), s.getParamOrDefault("Defined", "You"), s)).contains(ai);
                        if (hits) {
                            coming += AbilityUtils.calculateAmount(s.getHostCard(), s.getParamOrDefault(amount, "0"), s);
                        }
                    } catch (final RuntimeException e) {
                        // an amount that can't be read ahead of time
                    }
                }
            }
        }
        int remain = ai.getLife() - coming;
        final PhaseHandler ph = game.getPhaseHandler();
        if (ph.is(PhaseType.COMBAT_DECLARE_BLOCKERS) && game.getCombat() != null) {
            remain = Math.min(remain, ComputerUtilCombat.lifeThatWouldRemain(ai, game.getCombat()) - coming);
        }
        remain += eaten;
        return remain <= 0 && remain + gain - eaten > 0;
    }

    private static int lifeAmount(final SpellAbility sa) {
        return AbilityUtils.calculateAmount(sa.getHostCard(), sa.getParamOrDefault("LifeAmount", "0"), sa);
    }

    /** The TumbleBot player's own Urtet untap trigger is the next thing to resolve (any deck; Brett, 2027-01-01). */
    static boolean urtetUntapNext(final Player ai) {
        if (!isAi(ai) || ai.getGame().getStack().isEmpty()) {
            return false;
        }
        final SpellAbility top = ai.getGame().getStack().peekAbility();
        return top != null && top.isTrigger() && ai.equals(top.getActivatingPlayer())
                && top.getApi() == ApiType.UntapAll && named(top.getHostCard(), "Urtet Remnant of Memnarch");
    }

    /**
     * (Brett, 2027-01-01, any deck) Before Urtet's untap resolves, every Myr that can uses a tap ability: mana first
     * (the other abilities can spend it), then Urtet's own, then the rest. A Galvanizer's untap and abilities that cost
     * energy are not ones it has to use.
     */
    private static SpellAbility urtetTap(final Player ai, final Predicate<SpellAbility> approve) {
        if (!urtetUntapNext(ai)) {
            return null;
        }
        final CardCollection myrs = new CardCollection();
        for (final Card c : play(ai)) {
            if (MyrComboAi.isMyr(c) && !c.isTapped()) {
                myrs.add(c);
            }
        }
        for (final Card c : myrs) {
            final SpellAbility mana = MyrComboAi.manaAbility(ai, c);
            if (mana != null && approve.test(mana)) {
                return mana;
            }
        }
        myrs.sort(Comparator.comparingInt(c -> named(c, "Urtet Remnant of Memnarch") ? 0 : 1));
        for (final Card c : myrs) {
            for (final SpellAbility sa : c.getSpellAbilities()) {
                if (sa.isActivatedAbility() && !sa.isManaAbility() && sa.getPayCosts() != null && sa.getPayCosts().hasTapCost()
                        && !sa.getPayCosts().hasSpecificCostType(CostPayEnergy.class)
                        && !(named(c, MyrComboAi.GALVANIZER) && sa.getApi() == ApiType.UntapAll) && approve.test(sa)) {
                    return sa;
                }
            }
        }
        return null;
    }

    /**
     * (Brett, 2027-01-01, Myr Tribal decklist) Myr Winnower taps for its +1/+1 counter in an end step before this
     * player's turn; and in their own turn while it has power 4 or less, a combat is left, no lethal attack is expected
     * and they control something tenth or higher on the Sacrifice List.
     */
    private static SpellAbility winnowerGrow(final Player ai, final Predicate<SpellAbility> approve) {
        if (!myrTribalDecklist(ai)) {
            return null;
        }
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        for (final Card c : play(ai)) {
            if (!named(c, WINNOWER) || c.isTapped()) {
                continue;
            }
            final SpellAbility grow = MyrComboAi.ability(c, ApiType.PutCounter);
            if (grow == null || !approve.test(grow)) {
                continue;
            }
            if (inRightOpponentsEndStep(ai) || c.getNetPower() <= 4 && ph.isPlayerTurn(ai)
                    && (ph.getPhase().isBefore(PhaseType.COMBAT_END) || ph.hasLaterCombatPhase())
                    && any(play(ai), x -> sacrificeRank(ai, x) <= 10) && !expectsLethalAttack(ai)) {
                return grow;
            }
        }
        return null;
    }

    /** Whether the attack declared, or the one the AI expects to declare, takes an opponent to 0 through its blocks. */
    private static boolean expectsLethalAttack(final Player ai) {
        Combat combat = ai.getGame().getCombat();
        if (combat == null || CardLists.filterControlledBy(combat.getAttackers(), ai).isEmpty()) {
            combat = new Combat(ai);
            new AiAttackController(ai).declareAttackers(combat);
        }
        for (final Player opp : ai.getOpponents()) {
            if (!opp.hasLost() && !combat.getAttackersOf(opp).isEmpty()
                    && ComputerUtilCombat.lifeThatWouldRemain(opp, expectedBlocks(ai, combat, opp, null)) <= 0) {
                return true;
            }
        }
        return false;
    }

    /** The artifact Myr Winnower's "becomes tapped" sacrifice takes: one tenth or higher on the Sacrifice List, or null. */
    static CardCollection winnowerFodder(final Player ai, final SpellAbility sa) {
        if (sa == null || sa.getHostCard() == null || !named(sa.getHostCard(), WINNOWER) || !isAi(ai) || !myrTribalDecklist(ai)
                || sa.getPayCosts() == null || !sa.getPayCosts().hasSpecificCostType(CostSacrifice.class)) {
            return null;
        }
        final CardCollection artifacts = CardLists.filter(play(ai), x -> x.isArtifact() && x.canBeSacrificedBy(sa, false));
        final CardCollection best = orderSacrifices(ai, artifacts, 1, null);
        return best.isEmpty() || sacrificeRank(ai, best.getFirst()) > 10 ? null : new CardCollection(best.getFirst());
    }

    /** What a sacrifice cost takes instead of the AI's own choice, for a Myr Tribal decklist; else the choice. */
    static CardCollection sacrificeForCost(final Player ai, final String type, final SpellAbility ability,
            final CardCollectionView exclude, final CardCollection chosen) {
        final CardCollection winnower = winnowerFodder(ai, ability);
        if (winnower != null) {
            return winnower;
        }
        if (chosen == null || chosen.isEmpty() || !isAi(ai) || !myrTribalDecklist(ai) || type.contains("CARDNAME")) {
            return chosen;
        }
        try {
            final CardCollection valid = CardLists.getValidCards(ai.getCardsIn(ZoneType.Battlefield), type.split(";"),
                    ai, ability.getHostCard(), ability);
            if (exclude != null) {
                valid.removeAll(exclude);
            }
            return valid.containsAll(chosen) ? orderSacrifices(ai, valid, chosen.size(), chosen) : chosen;
        } catch (final RuntimeException e) {
            return chosen; // a type the filter can't read: the AI's own choice
        }
    }

    /**
     * {@code amount} of {@code candidates} in the sacrifice order: the listed kinds first, in order (the worst of a
     * kind first), then the AI's own picks ({@code fallback}) for the rest.
     */
    public static CardCollection orderSacrifices(final Player ai, final Iterable<Card> candidates, final int amount, final Iterable<Card> fallback) {
        final List<Card> ranked = new ArrayList<>();
        for (final Card c : candidates) {
            if (sacrificeRank(ai, c) != Integer.MAX_VALUE) {
                ranked.add(c);
            }
        }
        ranked.sort(Comparator.<Card>comparingInt(c -> sacrificeRank(ai, c))
                .thenComparingInt(c -> c.isCreature() ? ComputerUtilCard.evaluateCreature(c) : c.getCMC() * 20));
        final CardCollection out = new CardCollection();
        final int servitors = count(play(ai), x -> named(x, "Myr Servitor"));
        int servitorsLeft = servitors >= 2 ? servitors - 1 : 1; // of two or more at least one stays in play
        for (final Card c : ranked) {
            if (out.size() >= amount) {
                break;
            }
            if (named(c, "Myr Servitor")) {
                if (servitorsLeft <= 0) {
                    continue;
                }
                servitorsLeft--;
            }
            out.add(c);
        }
        if (fallback != null) {
            for (final Card c : fallback) {
                if (out.size() >= amount) {
                    break;
                }
                if (!out.contains(c)) {
                    if (named(c, "Myr Servitor") && count(play(ai), x -> named(x, "Myr Servitor")) - count(out, x -> named(x, "Myr Servitor")) <= 1) {
                        continue; // the last Myr Servitor stays
                    }
                    out.add(c);
                }
            }
        }
        return out;
    }

    /** The sacrifice choices of an effect (exploit, edicts) in the Myr order; null to keep the AI's own. */
    public static CardCollectionView sacrificeForEffect(final Player ai, final SpellAbility sa, final int min, final int max,
            final CardCollectionView valid, final CardCollectionView aiChoice) {
        if (!isAi(ai) || !myrTribalDecklist(ai) || valid == null || valid.isEmpty()) {
            return null;
        }
        final Card host = sa == null ? null : sa.getHostCard();
        int amount = aiChoice == null ? min : aiChoice.size();
        if (named(host, CRYPTIC_LICH) && min == 0 && galvanizerComboDecklist(ai)) {
            amount = lichExploitUseful(ai) ? 1 : 0; // exploit only for a mode that does something
        }
        amount = Math.max(min, Math.min(max, amount));
        if (amount == 0) {
            return new CardCollection();
        }
        return orderSacrifices(ai, valid, amount, aiChoice);
    }

    private static boolean lichExploitUseful(final Player ai) {
        for (final SpellAbilityStackInstance si : ai.getGame().getStack()) {
            final SpellAbility s = si.getSpellAbility();
            if (s != null && s.isSpell() && s.getHostCard() != null && !s.getHostCard().isCreature()
                    && si.getActivatingPlayer() != null && si.getActivatingPlayer().isOpponentOf(ai)) {
                return true;
            }
        }
        return any(yard(ai), Card::isSorcery);
    }

    // ------------------------------------------------------------------ modes, choices, targets

    /**
     * Cryptic Lich's exploit mode: counter an opponent's sorcery (or other noncreature spell) on the stack, otherwise
     * return the sorcery of the highest mana value. Null for any other charm.
     */
    public static List<AbilitySub> chooseModes(final Player ai, final SpellAbility sa, final List<AbilitySub> possible) {
        final List<AbilitySub> bestial = bestialChoice(ai, sa, possible);
        if (bestial != null) {
            return bestial;
        }
        if (sa != null && named(sa.getHostCard(), INDUSTRY_CHARM) && isAi(ai) && galvanizerComboDecklist(ai) && possible != null && sa.getChosenList() == null) {
            final Card target = copyTarget(ai, sa, 0);
            if (target != null) {
                for (final AbilitySub sub : possible) {
                    if (sub.getApi() == ApiType.CopyPermanent) {
                        sub.resetTargets();
                        sub.getTargets().add(target);
                        return Lists.newArrayList(sub);
                    }
                }
            }
            return null;
        }
        if (sa == null || !named(sa.getHostCard(), CRYPTIC_LICH) || !isAi(ai) || !galvanizerComboDecklist(ai) || possible == null) {
            return null;
        }
        SpellAbility toCounter = null;
        for (final SpellAbilityStackInstance si : ai.getGame().getStack()) {
            final SpellAbility s = si.getSpellAbility();
            if (s != null && s.isSpell() && s.getHostCard() != null && !s.getHostCard().isCreature()
                    && si.getActivatingPlayer() != null && si.getActivatingPlayer().isOpponentOf(ai)) {
                if (toCounter == null || s.getHostCard().isSorcery() && !toCounter.getHostCard().isSorcery()) {
                    toCounter = s;
                }
            }
        }
        for (final AbilitySub sub : possible) {
            if (toCounter != null && sub.getApi() == ApiType.Counter) {
                sub.resetTargets();
                sub.getTargets().add(toCounter);
                return Lists.newArrayList(sub);
            }
        }
        Card best = null;
        for (final Card c : yard(ai)) {
            if (c.isSorcery() && (best == null || c.getCMC() > best.getCMC())) {
                best = c;
            }
        }
        for (final AbilitySub sub : possible) {
            if (best != null && sub.getApi() == ApiType.ChangeZone) {
                sub.resetTargets();
                sub.getTargets().add(best);
                return Lists.newArrayList(sub);
            }
        }
        return null;
    }

    /** Industry Charm's return mode (the Myr it saves) and Isochron Scepter's imprint (Industry Charm); else null. */
    public static Card hiddenChoice(final SpellAbility sa, final CardCollection fetchList) {
        if (sa == null || sa.getHostCard() == null) {
            return null;
        }
        if (named(sa.getHostCard(), SCEPTER)) {
            for (final Card c : fetchList) {
                if (named(c, INDUSTRY_CHARM)) {
                    return c;
                }
            }
            return null;
        }
        final Set<Integer> ids = CHARM_RETURNS.get(sa.getHostCard().getId());
        if (ids != null && named(sa.getHostCard(), INDUSTRY_CHARM) && sa.getApi() == ApiType.ChangeZone) {
            for (final Card c : fetchList) {
                if (ids.contains(c.getId())) {
                    return c;
                }
            }
        }
        return null;
    }

    /** The Myr Dabblers' Spirited trigger is never declined: its free energy ability is always an option. */
    public static boolean acceptsSpirited(final Player ai, final SpellAbility sa) {
        return isAi(ai) && sa != null && sa.getApi() == ApiType.ActivateAbility && sa.hasParam("Spirited")
                && named(sa.getHostCard(), DABBLERS);
    }

    /** Cryptic Lich's exploit is accepted when one of its modes would do something (Brett, 2026-12-16). */
    public static boolean acceptsLichExploit(final Player ai, final SpellAbility sa) {
        return isAi(ai) && galvanizerComboDecklist(ai) && sa != null && sa.getApi() == ApiType.Sacrifice && named(sa.getHostCard(), CRYPTIC_LICH)
                && sa.hasParam("Optional") && lichExploitUseful(ai);
    }

    /** Imprint Industry Charm when the Scepter enters with the Charm in hand. */
    public static boolean imprintsCharm(final Player ai, final SpellAbility sa) {
        return sa != null && named(sa.getHostCard(), SCEPTER) && any(hand(ai), c -> named(c, INDUSTRY_CHARM));
    }

    // ------------------------------------------------------------------ Brass Overseer and Adaptability Unit

    private static int artifactCreatures(final Player ai) {
        return count(play(ai), c -> c.isArtifact() && c.isCreature());
    }

    /**
     * A Galvanizer's untap outside the loop (Brett, 2026-12-16: the AI tapped one Myr to pay for it and untapped that
     * Myr again, for nothing): only once every other Myr that taps for mana is tapped and mana floats.
     */
    private static boolean galvanizerMayUntap(final Player ai) {
        if (ai.getManaPool().totalMana() < 1 || MyrComboAi.galvanizerPointlessUntap(ai)) {
            return false;
        }
        for (final Card c : play(ai)) {
            if (c.isCreature() && MyrComboAi.isMyr(c) && !MyrComboAi.isPairGalvanizer(ai, c) && !MyrComboAi.cantAct(c) && !c.isTapped()
                    && !c.getManaAbilities().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Brass Overseer's rule is on: it, a Myr, and three artifact creatures (the Overseer counts). */
    public static boolean overseerRule(final Player ai) {
        return isAi(ai) && galvanizerComboDecklist(ai) && any(play(ai), c -> named(c, OVERSEER)) && artifactCreatures(ai) >= 3;
    }

    public static boolean isOverseerCounters(final SpellAbility sa) {
        return sa != null && named(sa.getHostCard(), OVERSEER) && sa.isActivatedAbility() && sa.getApi() == ApiType.PutCounterAll;
    }

    /** Myr spells, then the Overseer's +1/+1 counters, then everything else: the first two groups out of {@code saList}. */
    public static SpellAbility overseerFirst(final Player ai, final List<SpellAbility> saList, final java.util.function.Function<List<SpellAbility>, SpellAbility> chooser,
            final Predicate<SpellAbility> approve) {
        if (!overseerRule(ai)) {
            return null;
        }
        final List<SpellAbility> myrSpells = new ArrayList<>();
        final List<SpellAbility> counters = new ArrayList<>();
        for (final SpellAbility sa : saList) {
            if (sa.isSpell() && sa.getHostCard() != null && MyrComboAi.isMyr(sa.getHostCard()) && !sa.getHostCard().isLand()) {
                myrSpells.add(sa);
            } else if (isOverseerCounters(sa)) {
                counters.add(sa);
            }
        }
        saList.removeAll(myrSpells);
        saList.removeAll(counters);
        final SpellAbility spell = myrSpells.isEmpty() ? null : chooser.apply(myrSpells);
        if (spell != null) {
            return spell;
        }
        for (final SpellAbility sa : counters) {
            if (approve.test(sa)) {
                return sa;
            }
        }
        return null;
    }

    /** With four artifact creatures, a tapped Overseer is untapped by the Dabblers as soon as it can be. */
    private static SpellAbility overseerUntap(final Player ai, final List<SpellAbility> all, final Predicate<SpellAbility> approve) {
        if (!isAi(ai) || artifactCreatures(ai) < 4) {
            return null;
        }
        Card overseer = null;
        for (final Card c : play(ai)) {
            if (named(c, OVERSEER) && c.isTapped()) {
                overseer = c;
            }
        }
        if (overseer == null) {
            return null;
        }
        for (final SpellAbility sa : all) {
            if (named(sa.getHostCard(), DABBLERS) && sa.getApi() == ApiType.TapOrUntap) {
                sa.setActivatingPlayer(ai);
                sa.resetTargets();
                sa.getTargets().add(overseer);
                if (approve.test(sa)) {
                    return sa;
                }
                sa.resetTargets();
            }
        }
        return null;
    }

    /** Where a creature stands in Brett's list of what the Adaptability Unit copies (1 first). */
    static int unitRank(final Player ai, final Card unit, final Card c) {
        if (c == unit || !ai.equals(c.getController()) || !c.isCreature()) {
            return Integer.MAX_VALUE;
        }
        if (named(c, MyrComboAi.GALVANIZER) && count(play(ai), x -> named(x, MyrComboAi.GALVANIZER)) == 1) {
            return 1;
        }
        if (MyrComboAi.isMyr(c) && c.getType().isLegendary()) {
            return 2;
        }
        if (named(c, OVERSEER)) {
            return 3;
        }
        if (c.getCurrentState().getBasePower() >= 5) {
            return 4;
        }
        if (c.getCMC() >= 7) {
            return 5;
        }
        return Integer.MAX_VALUE;
    }

    static Card unitTarget(final Player ai, final Card unit) {
        Card best = null;
        int bestRank = Integer.MAX_VALUE;
        for (final Card c : play(ai)) {
            final int rank = unitRank(ai, unit, c);
            if (rank < bestRank) {
                best = c;
                bestRank = rank;
            }
        }
        return best;
    }

    private static boolean isUnitClone(final SpellAbility sa) {
        return sa != null && named(sa.getHostCard(), UNIT) && sa.isActivatedAbility() && sa.getApi() == ApiType.Clone;
    }

    private static SpellAbility unitCopy(final Player ai, final List<SpellAbility> all, final Predicate<SpellAbility> approve) {
        for (final SpellAbility sa : all) {
            if (!isUnitClone(sa)) {
                continue;
            }
            final Card target = unitTarget(ai, sa.getHostCard());
            if (target != null) {
                sa.setActivatingPlayer(ai);
                sa.resetTargets();
                sa.getTargets().add(target);
                if (approve.test(sa)) {
                    return sa;
                }
                sa.resetTargets();
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ Industry Charm's copies

    /** Where a permanent stands in Brett's list of what Industry Charm copies (1 first), or MAX_VALUE for a card not on it. */
    static int copyRank(final Player ai, final Card c) {
        if (!ai.equals(c.getController()) || !c.isArtifact()) {
            return Integer.MAX_VALUE;
        }
        final CardCollectionView mine = play(ai);
        final String n = c.getName();
        final int galvanizers = count(mine, x -> named(x, MyrComboAi.GALVANIZER));
        final int retrievers = count(mine, x -> named(x, "Myr Retriever"));
        final int palladiums = count(mine, x -> named(x, "Palladium Myr"));
        final boolean myr = MyrComboAi.isMyr(c);
        if (named(c, MyrComboAi.GALVANIZER) && galvanizers == 1) {
            return 1;
        }
        if (myr && c.getType().isLegendary()) {
            return 2;
        }
        if (n.equals("Coretapper")) {
            return 3;
        }
        if (n.equals("Myr Superion")) {
            return 4;
        }
        if (n.equals("Myr Retriever") && retrievers == 1) {
            return 5;
        }
        if (n.equals("Palladium Myr") && palladiums <= 2) {
            return 6;
        }
        if (n.equals("Perilous Myr")) {
            return 7;
        }
        if (n.equals("Myr Retriever") && retrievers <= 2) {
            return 8;
        }
        if (n.equals("Shimmer Myr")) {
            return 9;
        }
        if (n.equals("Palladium Myr")) {
            return 10;
        }
        if (n.equals("Alpha Myr")) {
            return 11;
        }
        if (myr && c.getCMC() >= 2 && c.getCMC() <= 4) {
            boolean own = false;
            for (final SpellAbility a : c.getSpellAbilities()) {
                if (a.isActivatedAbility() && a.isIntrinsic()) {
                    own = true;
                }
            }
            if (!own) {
                return 12;
            }
        }
        if (n.equals("Lodestone Golem")) {
            return 13;
        }
        if (n.equals(DABBLERS)) {
            return 14;
        }
        return Integer.MAX_VALUE;
    }

    /** The permanent Industry Charm should copy now, affordable with {@code extra} mana besides, or null. */
    static Card copyTarget(final Player ai, final SpellAbility charmOrScepter, final int extra) {
        Card best = null;
        int bestRank = Integer.MAX_VALUE;
        for (final Card c : play(ai)) {
            final int rank = copyRank(ai, c);
            if (rank < bestRank && canPayWith(ai, charmOrScepter, extra + c.getCMC())) {
                best = c;
                bestRank = rank;
            }
        }
        return best;
    }

    private static Card imprinted(final Card scepter, final String name) {
        for (final Card c : scepter.getImprintedCards()) {
            if (named(c, name)) {
                return c;
            }
        }
        return null;
    }

    /**
     * Not Myr specific (Brett, 2026-12-16): Industry Charm's copy mode, cast or through an Isochron Scepter, is only
     * used when the mana to pay the copied artifact's cost is there too. True when the play should not be made.
     */
    public static boolean copyUnaffordable(final Player ai, final SpellAbility sa) {
        if (sa == null || sa.getHostCard() == null) {
            return false;
        }
        final Card host = sa.getHostCard();
        if (named(host, INDUSTRY_CHARM) && sa.getApi() == ApiType.Charm && sa.getChosenList() != null) {
            for (final AbilitySub sub : sa.getChosenList()) {
                if (sub.getApi() == ApiType.CopyPermanent && sub.usesTargeting()) {
                    for (final Card target : sub.getTargets().getTargetCards()) {
                        if (!canPayWith(ai, sa, target.getCMC())) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }
        if (named(host, SCEPTER) && sa.getApi() == ApiType.Play && imprinted(host, INDUSTRY_CHARM) != null) {
            boolean artifact = false;
            for (final Card c : ai.getGame().getCardsIn(ZoneType.Battlefield)) {
                if (c.isArtifact() && canPayWith(ai, sa, c.getCMC())) {
                    artifact = true;
                    break;
                }
            }
            return !artifact;
        }
        return false;
    }

    /** Scepter in hand with the Charm, and the mana Myr condition: the Scepter is cast first. */
    private static SpellAbility scepterCast(final Player ai, final List<SpellAbility> all, final Predicate<SpellAbility> approve) {
        if (!any(hand(ai), c -> named(c, SCEPTER)) || !any(hand(ai), c -> named(c, INDUSTRY_CHARM))) {
            return null;
        }
        if (!any(play(ai), MyrComboAi::isManaMyr) && any(hand(ai), MyrComboAi::isManaMyr)) {
            return null;
        }
        for (final SpellAbility sa : all) {
            if (sa.isSpell() && named(sa.getHostCard(), SCEPTER) && approve.test(sa)) {
                return sa;
            }
        }
        return null;
    }

    /** The Scepter that holds Industry Charm, activated to copy the best Myr; or null. */
    private static SpellAbility scepterCopy(final Player ai, final List<SpellAbility> all, final Predicate<SpellAbility> approve) {
        for (final SpellAbility sa : all) {
            if (named(sa.getHostCard(), SCEPTER) && sa.getApi() == ApiType.Play && imprinted(sa.getHostCard(), INDUSTRY_CHARM) != null
                    && !sa.getHostCard().isTapped() && copyTarget(ai, sa, 0) != null && approve.test(sa)) {
                return sa;
            }
        }
        return null;
    }

    /** Industry Charm's copy of a Galvanizer is always paid for when it can be. Null: the AI's own decision. */
    public static Boolean paysUnlessCost(final Player ai, final SpellAbility sa) {
        if (sa == null || !named(sa.getHostCard(), INDUSTRY_CHARM) || sa.getApi() != ApiType.CopyPermanent || !isAi(ai) || !galvanizerComboDecklist(ai)) {
            return null;
        }
        return any(sa.getTargets().getTargetCards(), c -> copyRank(ai, c) != Integer.MAX_VALUE) ? Boolean.TRUE : null;
    }

    /**
     * The Myr Dabblers' tap/untap untaps, except on the player's own untapped, summoning sick mana Myr, which the
     * Galvanizer loop has it tap (Brett, 2026-12-30; it resolved as an untap until 2026-12-31). Null: not the Dabblers.
     */
    public static Boolean tapOrUntap(final Player ai, final SpellAbility sa) {
        if (sa == null || !named(sa.getHostCard(), DABBLERS) || !isAi(ai)) {
            return null;
        }
        final Card target = sa.getTargetCard();
        return target != null && ai.equals(target.getController()) && !target.isTapped() && target.isSick()
                && MyrComboAi.isManaMyr(target);
    }

    private static boolean hasTapAbility(final Card c) {
        for (final SpellAbility a : c.getSpellAbilities()) {
            if (a.isActivatedAbility() && !a.isManaAbility() && a.getPayCosts() != null && a.getPayCosts().hasTapCost()) {
                return true;
            }
        }
        return false;
    }

    public static int mostManaFromTap(final Player ai, final Card c) {
        int most = 0;
        for (final SpellAbility m : c.getManaAbilities()) {
            if (m.getPayCosts() != null && m.getPayCosts().hasTapCost()) {
                m.setActivatingPlayer(ai);
                most = Math.max(most, m.amountOfManaGenerated(true));
            }
        }
        return most;
    }

    /** What the Dabblers' tap/untap may untap in the player's main phase (Brett's exclusions). */
    private static boolean untapAllowed(final Player ai, final Card c) {
        if (!c.isTapped() || !ai.equals(c.getController()) || !c.isArtifact()) {
            return false;
        }
        if (named(c, OVERSEER) && artifactCreatures(ai) >= 4) {
            return true;
        }
        if (named(c, MyrComboAi.GALVANIZER)
                && count(play(ai), g -> g.isCreature() && named(g, MyrComboAi.GALVANIZER) && !MyrComboAi.cantAct(g)) != 1) {
            return false; // (Brett, 2026-12-16) only while exactly one Galvanizer could use its ability (tapped counts)
        }
        if (c.isLand() && mostManaFromTap(ai, c) < 3) {
            return false;
        }
        if (!c.isCreature() && !c.isLand()) {
            if (!hasTapAbility(c)) {
                return false; // without a tap ability (only mana abilities counts as none)
            }
        }
        if (c.isCreature() && c.getNetToughness() < 4 && c.getCMC() < 6 && !named(c, MyrComboAi.GALVANIZER)) {
            return false;
        }
        return true;
    }

    private static boolean blueAvailable(final Player ai) {
        if (ai.getManaPool().getAmountOfColor(forge.card.MagicColor.BLUE) > 0) {
            return true;
        }
        for (final Card c : play(ai)) {
            if (c.isTapped()) {
                continue;
            }
            for (final SpellAbility m : c.getManaAbilities()) {
                if (m.canProduce("U")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The Dabblers' untap target in the player's main phase, or null: a tapped Altar first, then by mana value. */
    static Card untapTarget(final Player ai) {
        if (!inOwnMainPhase(ai)) {
            return null;
        }
        Card best = null;
        for (final Card c : play(ai)) {
            if (named(c, ALTAR) && c.isTapped() && blueAvailable(ai) && altarReady(ai, false)) {
                return c;
            }
            if (untapAllowed(ai, c) && !named(c, ALTAR) && (best == null || c.getCMC() > best.getCMC())) {
                best = c;
            }
        }
        return best;
    }

    /** The Spirited untap's target: a tapped noncreature artifact with an ability it can pay for, no mana abilities. */
    static Card spiritedTarget(final Player ai) {
        for (final Card c : play(ai)) {
            if (!c.isTapped() || !c.isArtifact() || c.isCreature() || !c.getManaAbilities().isEmpty()) {
                continue;
            }
            for (final SpellAbility a : c.getSpellAbilities()) {
                if (a.isActivatedAbility() && !a.isManaAbility() && canPayWith(ai, a, 0)) {
                    return c;
                }
            }
        }
        return null;
    }

    /** The Dabblers' Spirited ability: the untap with a target as above, otherwise the energy. Null: not the Dabblers. */
    public static SpellAbility spiritedChoice(final Player ai, final SpellAbility sa, final List<SpellAbility> options) {
        if (sa == null || !named(sa.getHostCard(), DABBLERS) || sa.getApi() != ApiType.ActivateAbility || !isAi(ai)) {
            return null;
        }
        final boolean untap = spiritedTarget(ai) != null;
        for (final SpellAbility o : options) {
            if (untap && o.getApi() == ApiType.TapOrUntap) {
                return o;
            }
        }
        for (final SpellAbility o : options) {
            if (o.getApi() == ApiType.PutCounter) {
                return o;
            }
        }
        return null;
    }

    /** Targets for the Dabblers' Spirited untap; false when not handled here. */
    public static boolean chooseTargets(final Player ai, final SpellAbility sa) {
        if (sa == null || !named(sa.getHostCard(), DABBLERS) || sa.getApi() != ApiType.TapOrUntap || !isAi(ai)) {
            return false;
        }
        final Card target = spiritedTarget(ai);
        if (target == null) {
            return false;
        }
        sa.resetTargets();
        sa.getTargets().add(target);
        return true;
    }

    /**
     * Galvanizer Combo decklist (Brett, 2026-12-19): TumbleBot never uses a counterspell to counter an ability, or a spell with mana value 2
     * or less, unless it would counter a spell TumbleBot controls, or destroy, exile, deal damage to or reduce the toughness of a
     * Myr TumbleBot controls.
     */
    public static boolean counterNotWorthIt(final Player ai, final SpellAbility top) {
        if (top == null || top.getHostCard() == null || !isAi(ai) || !galvanizerComboDecklist(ai)) {
            return false;
        }
        if (top.isSpell() && top.getHostCard().getCMC() > 2) {
            return false;
        }
        if (alwaysCounter(ai, top)) {
            return false;
        }
        try {
            for (SpellAbility s = top; s != null; s = s.getSubAbility()) {
                if (s.getApi() == ApiType.Counter && s.usesTargeting()) {
                    for (final SpellAbility target : s.getTargets().getTargetSpells()) {
                        if (ai.equals(target.getActivatingPlayer())) {
                            return false;
                        }
                    }
                }
                if (hurtsAMyr(ai, top, s)) {
                    return false;
                }
            }
        } catch (final RuntimeException e) {
            return false;
        }
        return true;
    }

    /**
     * Galvanizer Combo decklist (Brett, 2026-12-19): a black spell with mana value 2 or less that reveals or looks at TumbleBot's hand is
     * always countered, whatever the chance would be.
     */
    public static boolean alwaysCounter(final Player ai, final SpellAbility top) {
        if (top == null || !top.isSpell() || top.getHostCard() == null || !isAi(ai) || !galvanizerComboDecklist(ai)
                || top.getHostCard().getCMC() > 2 || !top.getHostCard().isBlack()) {
            return false;
        }
        try {
            for (SpellAbility s = top; s != null; s = s.getSubAbility()) {
                final boolean looks = s.getApi() == ApiType.RevealHand
                        || s.getApi() == ApiType.Discard && s.getParamOrDefault("Mode", "").startsWith("Reveal");
                if (!looks) {
                    continue;
                }
                final Iterable<Player> players = s.usesTargeting() ? s.getTargets().getTargetPlayers()
                        : AbilityUtils.getDefinedPlayers(s.getHostCard(), s.getParamOrDefault("Defined", "You"), s);
                for (final Player p : players) {
                    if (ai.equals(p)) {
                        return true;
                    }
                }
            }
        } catch (final RuntimeException e) {
            return false;
        }
        return false;
    }

    private static boolean hurtsAMyr(final Player ai, final SpellAbility top, final SpellAbility s) {
        final ApiType api = s.getApi();
        if (api == null) {
            return false;
        }
        final Card host = s.getHostCard();
        boolean harmful;
        switch (api) {
            case Destroy:
            case DestroyAll:
            case DealDamage:
            case DamageAll:
                harmful = true;
                break;
            case ChangeZone:
            case ChangeZoneAll:
                harmful = "Exile".equals(s.getParam("Destination"));
                break;
            case Pump:
            case PumpAll:
                harmful = s.hasParam("NumDef") && AbilityUtils.calculateAmount(host, s.getParam("NumDef"), s) < 0;
                break;
            case PutCounter:
            case PutCounterAll:
                harmful = "M1M1".equals(s.getParam("CounterType"));
                break;
            default:
                harmful = false;
                break;
        }
        if (!harmful) {
            return false;
        }
        final CardCollection affected = new CardCollection();
        if (s.usesTargeting()) {
            affected.addAll(s.getTargets().getTargetCards());
        } else if (s.hasParam("ValidCards")) {
            affected.addAll(CardLists.getValidCards(ai.getCardsIn(ZoneType.Battlefield), s.getParam("ValidCards"),
                    top.getActivatingPlayer(), host, s));
        } else if (s.hasParam("Defined")) {
            affected.addAll(AbilityUtils.getDefinedCards(host, s.getParam("Defined"), s));
        }
        return any(affected, c -> ai.equals(c.getController()) && MyrComboAi.isMyr(c));
    }

    /**
     * A Myr Superion stays home when TumbleBot has less life than an opponent and staying home reduces the damage the opponent's
     * next attack is expected to deal (Brett, 2026-12-19). The creatures attacking (without vigilance) can't block that attack.
     */
    public static void holdBackSuperion(final Player ai, final Combat combat) {
        if (combat == null || !isAi(ai) || AiAttackController.noCounterattackWorry(ai)) {
            return; // it stays home only to block, which does not matter then (Brett, 2026-12-31)
        }
        boolean behind = false;
        int life = Integer.MAX_VALUE;
        for (final Player opp : ai.getOpponents()) {
            behind |= !opp.hasLost() && opp.getLife() > ai.getLife();
            if (!opp.hasLost()) {
                life = Math.min(life, opp.getLife());
            }
        }
        int power = 0;
        for (final Card c : CardLists.filterControlledBy(combat.getAttackers(), ai)) {
            power += Math.max(0, c.getNetCombatDamage());
        }
        if (!behind || power >= life) {
            return; // an attack that is lethal always goes ahead (Brett, 2026-12-19)
        }
        for (final Card c : CardLists.filterControlledBy(combat.getAttackers(), ai)) {
            if (!named(c, "Myr Superion")) {
                continue;
            }
            final CardCollection tapped = new CardCollection();
            for (final Card a : CardLists.filterControlledBy(combat.getAttackers(), ai)) {
                if (!a.hasKeyword(Keyword.VIGILANCE)) {
                    tapped.add(a);
                }
            }
            final CardCollection stays = new CardCollection(tapped);
            stays.remove(c);
            if (ComputerUtil.predictNextCombatsLifeLoss(ai, stays) < ComputerUtil.predictNextCombatsLifeLoss(ai, tapped)) {
                combat.removeFromCombat(c);
            }
        }
    }

    /**
     * A Myr Superion always attacks when the attack is expected to deal the opponent more damage or make them block it with a
     * smaller creature, and TumbleBot controls an untapped Myr Galvanizer that can activate its untap (Brett, 2026-12-31).
     * This goes before every other reason to stay home.
     */
    public static void attackWithSuperion(final Player ai, final Combat combat) {
        if (combat == null || !isAi(ai) || !any(play(ai), c -> readyGalvanizer(ai, c, combat))) {
            return;
        }
        Player defender = null;
        for (final forge.game.GameEntity e : combat.getDefenders()) {
            if (e instanceof Player p && p.isOpponentOf(ai) && !p.hasLost() && (defender == null || !combat.getAttackersOf(p).isEmpty())) {
                defender = p;
            }
        }
        if (defender == null) {
            return;
        }
        for (final Card c : play(ai)) {
            if (named(c, "Myr Superion") && c.isCreature() && !combat.isAttacking(c) && CombatUtil.canAttack(c, defender)
                    && CombatUtil.getAttackCost(ai.getGame(), c, defender) == null && superionGains(ai, combat, defender, c)) {
                combat.addAttacker(c, defender);
            }
        }
    }

    private static boolean readyGalvanizer(final Player ai, final Card c, final Combat combat) {
        if (!named(c, MyrComboAi.GALVANIZER) || !c.isCreature() || c.isTapped() || MyrComboAi.cantAct(c)
                || combat.isAttacking(c) && !c.hasKeyword(Keyword.VIGILANCE)) {
            return false;
        }
        final SpellAbility untap = activated(c, ApiType.UntapAll);
        if (untap == null) {
            return false;
        }
        untap.setActivatingPlayer(ai);
        return ComputerUtilCost.canPayCost(untap, ai, false);
    }

    /** Whether the opponent's expected blocks lose them more life with the Superion, or put a smaller creature in its way. */
    private static boolean superionGains(final Player ai, final Combat combat, final Player defender, final Card superion) {
        final Combat without = expectedBlocks(ai, combat, defender, null);
        final Combat with = expectedBlocks(ai, combat, defender, superion);
        if (ComputerUtilCombat.lifeThatWouldRemain(defender, with) < ComputerUtilCombat.lifeThatWouldRemain(defender, without)) {
            return true;
        }
        final int size = superion.getNetPower() + superion.getNetToughness();
        final CardCollection blockers = with.getBlockers(superion);
        return !blockers.isEmpty() && blockers.stream().allMatch(b -> b.getNetPower() + b.getNetToughness() < size);
    }

    private static Combat expectedBlocks(final Player ai, final Combat combat, final Player defender, final Card extra) {
        final Combat guess = new Combat(ai);
        for (final Card a : combat.getAttackersOf(defender)) {
            guess.addAttacker(a, defender);
        }
        if (extra != null) {
            guess.addAttacker(extra, defender);
        }
        new AiBlockController(defender, true).assignBlockersForCombat(guess);
        return guess;
    }

    /** The Dabblers stay home unless the attack is lethal, the energy can't be made or they have 2 power. */
    public static void holdBackDabblers(final Player ai, final Combat combat) {
        if (combat == null || !isAi(ai)) {
            return;
        }
        final CardCollection attackers = CardLists.filterControlledBy(combat.getAttackers(), ai);
        int power = 0;
        for (final Card c : attackers) {
            power += Math.max(0, c.getNetCombatDamage());
        }
        int life = Integer.MAX_VALUE;
        for (final Player opp : ai.getOpponents()) {
            if (!opp.hasLost()) {
                life = Math.min(life, opp.getLife());
            }
        }
        if (power >= life) {
            return;
        }
        for (final Card c : attackers) {
            if (!named(c, DABBLERS) || c.getNetPower() >= 2) {
                continue;
            }
            final SpellAbility energy = activated(c, ApiType.PutCounter);
            if (energy == null) {
                continue;
            }
            energy.setActivatingPlayer(ai);
            if (ComputerUtilCost.canPayCost(energy, ai, false)) {
                combat.removeFromCombat(c);
            }
        }
    }

    /**
     * A Myr Galvanizer stays home when an opponent's creature can block it and kill it (trading and deathtouch included),
     * unless the attack is lethal (Brett, 2026-12-17).
     */
    public static void holdBackGalvanizers(final Player ai, final Combat combat) {
        if (combat == null || !isAi(ai)) {
            return;
        }
        final CardCollection attackers = CardLists.filterControlledBy(combat.getAttackers(), ai);
        int power = 0;
        for (final Card c : attackers) {
            power += Math.max(0, c.getNetCombatDamage());
        }
        int life = Integer.MAX_VALUE;
        for (final Player opp : ai.getOpponents()) {
            if (!opp.hasLost()) {
                life = Math.min(life, opp.getLife());
            }
        }
        if (power >= life) {
            return;
        }
        for (final Card g : attackers) {
            if (!named(g, MyrComboAi.GALVANIZER) && !named(g, "Palladium Myr")) { // Galvanizer, Palladium Myr
                continue;
            }
            if (named(g, "Palladium Myr") && ai.getCreaturesInPlay().size() >= 7) {
                continue; // (Brett, 2026-12-18) the hold-back only while TumbleBot controls fewer than seven creatures
            }
            final int toughness = g.getNetToughness() - g.getDamage();
            for (final Player opp : ai.getOpponents()) {
                boolean killed = false;
                int best = 0; // the two hardest-hitting blockers together (a double block) (Brett, 2026-12-17)
                int second = 0;
                for (final Card b : opp.getCreaturesInPlay()) {
                    if (!forge.game.combat.CombatUtil.canBlock(g, b)) {
                        continue;
                    }
                    final int dmg = Math.max(0, b.getNetCombatDamage());
                    if (dmg >= toughness || dmg > 0 && b.hasKeyword(forge.game.keyword.Keyword.DEATHTOUCH)) {
                        killed = true;
                        break;
                    }
                    if (dmg > best) {
                        second = best;
                        best = dmg;
                    } else if (dmg > second) {
                        second = dmg;
                    }
                }
                killed |= best > 0 && second > 0 && best + second >= toughness;
                if (killed && named(g, MyrComboAi.GALVANIZER)
                        && count(play(ai), x -> named(x, MyrComboAi.GALVANIZER) && x.isCreature() && !x.equals(g)
                                && !combat.isAttacking(x)) >= 2) {
                    break; // (Brett, 2026-12-18) two other Galvanizers stay home: this one may attack
                }
                if (killed) {
                    combat.removeFromCombat(g);
                    break;
                }
            }
        }
    }

    /** Depleted Weald is kept for Hardy Renewal while the player's permanents can make 1GG (tapped ones count). */
    public static CardCollection keepWeald(final Player ai, final CardCollection lands) {
        if (lands == null || lands.isEmpty() || !isAi(ai) || !galvanizerComboDecklist(ai) || !any(lands, c -> named(c, DEPLETED_WEALD))) {
            return lands;
        }
        int sources = 0;
        int green = 0;
        for (final Card c : play(ai)) {
            boolean source = false;
            boolean g = false;
            for (final SpellAbility m : c.getManaAbilities()) {
                source = true;
                if (m.canProduce("G")) {
                    g = true;
                }
            }
            if (source) {
                sources++;
            }
            if (g) {
                green++;
            }
        }
        if (sources < 3 || green < 2) {
            return lands;
        }
        return CardLists.filter(lands, c -> !named(c, DEPLETED_WEALD));
    }

    // ------------------------------------------------------------------ plays before anything else

    private static boolean altarReady(final Player ai, final boolean untapped) {
        if (ai.getCardsIn(ZoneType.Library).size() <= 12) {
            return false;
        }
        if (untapped && !any(play(ai), c -> named(c, ALTAR) && !c.isTapped())) {
            return false;
        }
        return any(play(ai), c -> c.isCreature() && sacrificeRank(ai, c) != Integer.MAX_VALUE);
    }

    /**
     * What TumbleBot plays before anything else (AiController.getSpellAbilityToPlay asks first), or null.
     * {@code approve} checks it can be played and paid for.
     */
    public static SpellAbility priorityPlay(final Player ai, final Iterable<SpellAbility> options, final Predicate<SpellAbility> approve) {
        if (!isAi(ai)) {
            return null;
        }
        final boolean deck = galvanizerComboDecklist(ai); // the rules for specific cards (Brett, 2026-12-18)
        final Game game = ai.getGame();
        final SpellAbility top = game.getStack().isEmpty() ? null : game.getStack().peekAbility();
        final List<SpellAbility> all = Lists.newArrayList(options);

        // (Brett, 2027-01-02, Myr Tribal decklist) a Food is eaten when that is what stops a lethal hit
        if (myrTribalDecklist(ai) && foodPreventsLethal(ai)) {
            for (final Card c : play(ai)) {
                for (final SpellAbility sa : c.getSpellAbilities()) {
                    if (isFoodLifegain(sa) && approve.test(sa)) {
                        return sa;
                    }
                }
            }
        }
        // (Brett, 2027-01-01) Urtet's untap next on the stack: the Myr use their tap abilities first; then Myr Winnower
        SpellAbility first = urtetTap(ai, approve);
        if (first == null) {
            first = winnowerGrow(ai, approve);
        }
        if (first != null) {
            return first;
        }
        // 0. Isochron Scepter imprinting Industry Charm, and its copies of the best Myr
        final SpellAbility scepter = deck ? scepterCast(ai, all, approve) : null;
        if (scepter != null) {
            return scepter;
        }
        // 1. Industry Charm returns the Myr an opponent's spell or ability would destroy or exile
        if (deck && top != null) {
            final CardCollection threatened = threatenedMyr(ai, top);
            if (threatened.size() >= 2) {
                for (final SpellAbility sa : all) {
                    if (named(sa.getHostCard(), INDUSTRY_CHARM) && sa.isSpell() && sa.getApi() == ApiType.Charm) {
                        final AbilitySub ret = choice(sa, ApiType.ChangeZone);
                        if (ret != null && approve.test(sa)) {
                            final Set<Integer> ids = new HashSet<>();
                            for (final Card c : threatened) {
                                if (!c.isToken()) {
                                    ids.add(c.getId());
                                }
                            }
                            CHARM_RETURNS.put(sa.getHostCard().getId(), ids);
                            sa.setChosenList(Lists.newArrayList(ret));
                            return sa;
                        }
                    }
                }
            }
        }
        // 2. Outplay
        if (deck && top != null && top.isSpell()) {
            for (final SpellAbility sa : all) {
                if (named(sa.getHostCard(), OUTPLAY) && sa.isSpell() && sa.getApi() == ApiType.Charm) {
                    final SpellAbility play = outplay(ai, sa, top, approve);
                    if (play != null) {
                        return play;
                    }
                }
            }
        }
        // 3. Cryptic Lich, Unbidden Recollection (before Sail), Sail into the West
        for (final SpellAbility sa : all) {
            if (deck && sa.isSpell() && named(sa.getHostCard(), CRYPTIC_LICH) && lichAllowed(ai)
                    && approve.test(sa)) {
                return sa;
            }
        }
        for (final SpellAbility sa : all) {
            if (deck && sa.isSpell() && RECOLLECTION.equals(nameOf(sa))) {
                final Card target = recollectionTarget(ai);
                if (target != null) {
                    sa.resetTargets();
                    sa.getTargets().add(target);
                    if (approve.test(sa)) {
                        return sa;
                    }
                    sa.resetTargets();
                }
            }
        }
        for (final SpellAbility sa : all) {
            if (deck && sa.isSpell() && SAIL.equals(nameOf(sa)) && sailAllowed(ai, sa) && approve.test(sa)) {
                return sa;
            }
        }
        // (Brett, 2027-01-01, any deck) Glowing Sunrise while no player has one in play
        if (!any(game.getCardsIn(ZoneType.Battlefield), c -> named(c, "Glowing Sunrise"))) {
            for (final SpellAbility sa : all) {
                if (sa.isSpell() && named(sa.getHostCard(), "Glowing Sunrise") && approve.test(sa)) {
                    return sa;
                }
            }
        }
        // 4. Industry Charm copies the only Galvanizer in the end step before TumbleBot's turn
        if (deck && inRightOpponentsEndStep(ai) && top == null) {
            final CardCollection galvanizers = CardLists.filter(play(ai), c -> named(c, MyrComboAi.GALVANIZER));
            if (galvanizers.size() == 1) {
                final Card galvanizer = galvanizers.getFirst();
                for (final SpellAbility sa : all) {
                    if (named(sa.getHostCard(), INDUSTRY_CHARM) && sa.isSpell() && sa.getApi() == ApiType.Charm
                            && canPayWith(ai, sa, Math.max(2, galvanizer.getCMC()))) {
                        final AbilitySub copy = choice(sa, ApiType.CopyPermanent);
                        if (copy != null && approve.test(sa)) {
                            copy.resetTargets();
                            copy.getTargets().add(galvanizer);
                            sa.setChosenList(Lists.newArrayList(copy));
                            return sa;
                        }
                    }
                }
            }
        }
        if (deck && top == null) {
            final SpellAbility copy = scepterCopy(ai, all, approve);
            if (copy != null) {
                return copy;
            }
        }
        if (top == null) {
            final SpellAbility untapOverseer = overseerUntap(ai, all, approve);
            if (untapOverseer != null) {
                return untapOverseer;
            }
        }
        // 5. Jetsam Trove, Ancestral Altar
        for (final SpellAbility sa : all) {
            if (deck && named(sa.getHostCard(), JETSAM_TROVE) && sa.getApi() == ApiType.Token && jetsamAllowed(ai) && approve.test(sa)) {
                return sa;
            }
        }
        if (deck && altarReady(ai, true)) {
            for (final SpellAbility sa : all) {
                if (named(sa.getHostCard(), ALTAR) && sa.getApi() == ApiType.Draw && approve.test(sa)) {
                    return sa;
                }
            }
        }
        if (deck && top == null) {
            final SpellAbility unit = unitCopy(ai, all, approve);
            if (unit != null) {
                return unit;
            }
        }
        // 7b. a full hand with a Galvanizer in play: extra turn spells first, then creatures (Brett, 2026-12-17)
        if (top == null && inOwnMainPhase(ai) && fullHandIgnored(ai) && hand(ai).size() >= ai.getMaxHandSize()) {
            for (final SpellAbility sa : all) {
                boolean extraTurn = false;
                for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
                    extraTurn |= s.getApi() == ApiType.AddTurn;
                }
                if (extraTurn && sa.isSpell() && sa.getHostCard().isInZone(ZoneType.Hand) && !forbids(ai, sa) && approve.test(sa)) {
                    return sa;
                }
            }
            for (final SpellAbility sa : all) {
                if (sa.isSpell() && sa.getHostCard().isCreature() && sa.getHostCard().isInZone(ZoneType.Hand)
                        && !forbids(ai, sa) && approve.test(sa)) {
                    return sa;
                }
            }
        }
        // 8. Palladium Myr before the other Myr cards (Brett, 2026-12-17)
        if (top == null && inOwnMainPhase(ai)) {
            for (final SpellAbility sa : all) {
                if (sa.isSpell() && named(sa.getHostCard(), "Palladium Myr") && sa.getHostCard().isInZone(ZoneType.Hand)
                        && approve.test(sa)) {
                    return sa;
                }
            }
        }
        return null;
    }

    private static AbilitySub choice(final SpellAbility charm, final ApiType api) {
        for (final AbilitySub sub : charm.getAdditionalAbilityList("Choices")) {
            if (sub.getApi() == api) {
                return sub;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ Outplay

    private static boolean damagesOrRemoves(final SpellAbility s) {
        final ApiType api = s.getApi();
        if (api == ApiType.Destroy || api == ApiType.DestroyAll || api == ApiType.DealDamage || api == ApiType.DamageAll) {
            return true;
        }
        return (api == ApiType.ChangeZone || api == ApiType.ChangeZoneAll) && "Exile".equals(s.getParam("Destination"))
                && s.getParamOrDefault("Origin", "Battlefield").contains("Battlefield");
    }

    /** Destroys, exiles or deals damage to two or more permanents. */
    private static boolean hitsTwoOrMore(final SpellAbility spell) {
        int hits = 0;
        for (final SpellAbility s : chain(spell)) {
            if (!damagesOrRemoves(s)) {
                continue;
            }
            if (s.getApi() == ApiType.DestroyAll || s.getApi() == ApiType.DamageAll || s.getApi() == ApiType.ChangeZoneAll) {
                return true;
            }
            hits += s.usesTargeting() ? s.getTargets().getTargetCards().size() : 1;
        }
        return hits >= 2;
    }

    /** A spell whose effects treat every player alike: copying or entwining it gains nothing. */
    private static boolean symmetrical(final SpellAbility spell) {
        boolean anyEffect = false;
        for (final SpellAbility s : chain(spell)) {
            if (s.getApi() == null) {
                continue;
            }
            anyEffect = true;
            final String apiName = s.getApi().name();
            final String defined = s.getParamOrDefault("Defined", "");
            final boolean everyone = apiName.endsWith("All") || "Player".equals(defined)
                    || "Player".equals(s.getParamOrDefault("ValidPlayers", ""));
            if (!everyone) {
                return false;
            }
        }
        return anyEffect;
    }

    private static boolean targetsPlayerOrTheirs(final SpellAbility spell, final Player ai) {
        for (final SpellAbility s : chain(spell)) {
            if (!s.usesTargeting()) {
                continue;
            }
            if (com.google.common.collect.Iterables.contains(s.getTargets().getTargetPlayers(), ai)) {
                return true;
            }
            for (final Card c : s.getTargets().getTargetCards()) {
                if (ai.equals(c.getController())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean copyWanted(final Player ai, final SpellAbility spell) {
        final Card c = spell.getHostCard();
        final boolean opponents = spell.getActivatingPlayer() != null && spell.getActivatingPlayer().isOpponentOf(ai);
        if (named(c, MyrComboAi.GALVANIZER)) {
            return opponents || !any(play(ai), x -> named(x, MyrComboAi.GALVANIZER));
        }
        if (c.isSorcery() && c.getCMC() >= 4) {
            boolean harmless = true;
            for (final SpellAbility s : chain(spell)) {
                if (damagesOrRemoves(s)) {
                    harmless = false;
                }
            }
            if (harmless && !targetsPlayerOrTheirs(spell, ai)) {
                return true;
            }
        }
        if (MyrComboAi.isMyr(c) && c.getCMC() >= 3) {
            final String text = c.getOracleText() == null ? "" : c.getOracleText().toLowerCase();
            if (!text.contains("metalcraft")) {
                return true;
            }
        }
        return opponents && c.isArtifact() && c.getCMC() >= 4;
    }

    private static boolean counterWanted(final Player ai, final SpellAbility spell) {
        final Card c = spell.getHostCard();
        if (spell.getActivatingPlayer() == null || !spell.getActivatingPlayer().isOpponentOf(ai) || c.getCMC() <= 2) {
            return false;
        }
        // a nonsorcery spell that becomes a permanent with its own mana ability is never countered
        return c.isSorcery() || !c.isPermanent() || c.getManaAbilities().isEmpty();
    }

    /** Outplay's play against the spell on top of the stack, with its modes and targets set; or null. */
    private static SpellAbility outplay(final Player ai, final SpellAbility outplay, final SpellAbility top, final Predicate<SpellAbility> approve) {
        if (top.getHostCard() == null || top.getHostCard().equals(outplay.getHostCard())) {
            return null;
        }
        final boolean symmetric = symmetrical(top);
        final boolean copy = copyWanted(ai, top) && !symmetric;
        final boolean counter = counterWanted(ai, top);
        final boolean opponents = top.getActivatingPlayer() != null && top.getActivatingPlayer().isOpponentOf(ai);
        boolean entwine = false;
        if (counter && !symmetric) {
            if (copy) {
                entwine = opponents && !hitsTwoOrMore(top);
            } else {
                entwine = !top.getHostCard().isSorcery(); // countering a nonsorcery spell: copy it too if affordable
            }
        }
        if (entwine) {
            final SpellAbility entwined = entwined(ai, outplay);
            if (entwined != null && targetAll(entwined, top) && approve.test(entwined)) {
                return entwined;
            }
        }
        final ApiType mode = copy ? ApiType.CopySpellAbility : counter ? ApiType.Counter : null;
        if (mode == null) {
            return null;
        }
        final AbilitySub sub = choice(outplay, mode);
        if (sub == null) {
            return null;
        }
        sub.setActivatingPlayer(ai);
        if (!sub.canTargetSpellAbility(top)) {
            return null;
        }
        sub.resetTargets();
        sub.getTargets().add(top);
        if (!approve.test(outplay)) {
            sub.resetTargets();
            return null;
        }
        outplay.setChosenList(Lists.newArrayList(sub));
        return outplay;
    }

    private static SpellAbility entwined(final Player ai, final SpellAbility sa) {
        sa.setActivatingPlayer(ai);
        final List<OptionalCostValue> entwine = new ArrayList<>();
        for (final OptionalCostValue v : GameActionUtil.getOptionalCostValues(sa)) {
            if (v.getType() == OptionalCost.Entwine) {
                entwine.add(v);
            }
        }
        if (entwine.isEmpty()) {
            return null;
        }
        final SpellAbility out = GameActionUtil.addOptionalCosts(sa, entwine);
        out.setActivatingPlayer(ai);
        return out;
    }

    private static boolean targetAll(final SpellAbility charm, final SpellAbility top) {
        final List<AbilitySub> subs = charm.getAdditionalAbilityList("Choices");
        if (subs.isEmpty()) {
            return false;
        }
        for (final AbilitySub sub : subs) {
            sub.setActivatingPlayer(charm.getActivatingPlayer());
            if (!sub.canTargetSpellAbility(top)) {
                return false;
            }
            sub.resetTargets();
            sub.getTargets().add(top);
        }
        return true;
    }

    // ------------------------------------------------------------------ the Dabblers' abilities

    /** Whether an ability is one of the Myr Dabblers' (they come after every spell). */
    public static boolean isDabblerAbility(final Player ai, final SpellAbility sa) {
        return sa != null && sa.isActivatedAbility() && named(sa.getHostCard(), DABBLERS) && isAi(ai);
    }

    /** The Dabblers' untap, with its target, in the player's main phase; or null. */
    public static SpellAbility dabblerPlay(final Player ai, final Iterable<SpellAbility> dabblers, final Predicate<SpellAbility> approve) {
        final Card target = untapTarget(ai);
        if (target == null || MyrComboAi.dabblerAbilityOnStack(ai)) { // (Brett, 2026-12-30)
            return null;
        }
        for (final SpellAbility sa : dabblers) {
            if (sa.getApi() == ApiType.TapOrUntap) {
                sa.setActivatingPlayer(ai);
                sa.resetTargets();
                sa.getTargets().add(target);
                if (approve.test(sa)) {
                    return sa;
                }
                sa.resetTargets();
            }
        }
        return null;
    }
}
