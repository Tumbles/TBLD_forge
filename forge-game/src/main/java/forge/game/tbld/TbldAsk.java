package forge.game.tbld;

import forge.game.GameObject;
import forge.game.ability.AbilityKey;
import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.cost.Cost;
import forge.game.cost.CostDiscard;
import forge.game.cost.CostExile;
import forge.game.cost.CostGainControl;
import forge.game.cost.CostPart;
import forge.game.cost.CostPartMana;
import forge.game.cost.CostPutCardToLib;
import forge.game.cost.CostReturn;
import forge.game.cost.CostReveal;
import forge.game.cost.CostSacrifice;
import forge.game.cost.CostTapType;
import forge.game.player.Player;
import forge.game.spellability.OptionalCost;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.WrappedAbility;
import forge.game.zone.ZoneType;
import forge.util.Lang;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The wording of the questions a person answers (Brett, 2026-12-29): an instruction that starts with what happens to the chosen
 * object ("Sacrifice a creature", "Return a land to your hand", "Put up to 2 creature cards into your hand"), and nothing else.
 */
public final class TbldAsk {
    private TbldAsk() { }

    private static final Pattern POSTMODIFIER = Pattern.compile(
            " (with|without|you|that|an opponent|of|named|in|from|other than|not|each|exiled|attacking you)\\b");
    private static final Map<String, String> IRREGULAR = Map.of("elf", "elves", "dwarf", "dwarves", "wolf", "wolves",
            "myr", "myr", "treefolk", "treefolk", "merfolk", "merfolk", "eldrazi", "eldrazi", "plains", "Plains", "food", "food");
    private static final Pattern CONSONANT_Y = Pattern.compile(".*[^aeiou]y");
    /** Restrictions that say whose the object is or how it was found, which the prompt says elsewhere or needn't say. */
    private static final Pattern UNSAID = Pattern.compile("(?<=[.+])(YouOwn|YouCtrl|YouCtrls|TargetedPlayerOwn|TargetedPlayerCtrl|"
            + "ChosenCtrl|OppOwn|OppCtrl|!?IsRemembered|!?IsImprinted|!?ChosenCard|ExiledWithSource|inZone\\w+|!token|token)(?=\\+|$)");
    private static final Pattern OTHER = Pattern.compile("(?<=[.+])Other\\b\\+?");
    private static final Pattern PLAIN_WORDS = Pattern.compile("[\\w ,'/+\\-]+");

    /** "a creature", "an artifact", "another creature", "2 creatures", "2 other creatures you control". */
    public static String count(final int n, final String noun) {
        String what = singular(noun);
        final boolean other = what.startsWith("other ") || what.startsWith("another ");
        if (other) {
            what = what.substring(what.indexOf(' ') + 1);
        }
        if (n == 1) {
            return (other ? "another " : Lang.startsWithVowel(what) && !what.startsWith("uni") ? "an " : "a ") + what;
        }
        return n + " " + (other ? "other " : "") + plural(what);
    }

    /** The objects of a choice of {@code min} to {@code max}: "a creature", "2 creatures", "up to 2 creatures", "any number of creatures". */
    public static String range(final int min, final int max, final int available, final String noun) {
        if (max == 1 || min == max) {
            return count(max, noun);
        }
        if (min == 0 && max >= available && max > 4) {
            return anyNumber(noun);
        }
        return min == 0 ? "up to " + count(max, noun) : min + " to " + count(max, noun);
    }

    public static String anyNumber(final String noun) {
        final String what = singular(noun);
        return "any number of " + (what.startsWith("another ") ? "other " + plural(what.substring(8)) : plural(what));
    }

    /**
     * What a cost or effect makes the player do to {@code n} objects: "Sacrifice a creature", "Exile 2 cards from your graveyard (%d left)".
     * The %d, which only several objects have, is the number still to choose.
     */
    public static String act(final String verb, final int n, final String noun, final String where) {
        return verb + " " + count(n, noun) + (where.isEmpty() ? "" : " " + where) + (n > 1 ? " (%d left)" : "");
    }

    /** What a player who pays {@code part} does: "Sacrifice a creature", "Return 2 lands to your hand (%d left)". */
    public static String pay(final CostPart part, final int n) {
        final boolean cards = !(part instanceof CostSacrifice || part instanceof CostReturn || part instanceof CostTapType || part instanceof CostGainControl
                || part instanceof CostExile exile && exile.getFrom().contains(ZoneType.Battlefield));
        String noun = part.getTypeDescription() != null ? part.getTypeDescription() : noun(part.getType(), cards);
        if (cards && !noun.contains("card")) {
            noun += " card";
        }
        final String verb;
        String where = "";
        if (part instanceof CostDiscard) {
            verb = "Discard";
        } else if (part instanceof CostSacrifice) {
            verb = "Sacrifice";
        } else if (part instanceof CostReveal) {
            verb = "Reveal";
        } else if (part instanceof CostTapType) {
            verb = "Tap";
        } else if (part instanceof CostGainControl) {
            verb = "Gain control of";
        } else if (part instanceof CostReturn) {
            verb = "Return";
            where = "to your hand";
        } else if (part instanceof CostExile exile) {
            verb = "Exile";
            final ZoneType from = exile.getFrom().get(0);
            where = from == ZoneType.Battlefield ? "" : "from " + (exile.zoneRestriction == 1 ? "your " : "a ") + from.getTranslatedName().toLowerCase(Locale.ROOT);
        } else if (part instanceof CostPutCardToLib put) {
            verb = "Put";
            where = "from your " + put.getFrom().getTranslatedName().toLowerCase(Locale.ROOT)
                    + (put.getLibPos().equals("-1") ? " on the bottom of" : " on top of") + " your library";
        } else {
            return part.toString();
        }
        return act(verb, n, noun, where);
    }

    /** What paying this cost is, one of the additional costs to choose from: "Discard a card", "Pay {5}", "Pay 3 life". */
    public static String pay(final Cost cost) {
        final CostPart part = cost.getCostParts().get(0);
        return part instanceof CostPartMana mana ? "Pay " + mana.getMana() : pay(part, 1);
    }

    /** The choice of an additional cost: "Discard a card or sacrifice a permanent". */
    public static String payOneOf(final Collection<Cost> costs) {
        final StringBuilder sb = new StringBuilder();
        for (final Cost cost : costs) {
            final String pay = pay(cost);
            sb.append(sb.isEmpty() ? pay : " or " + pay.substring(0, 1).toLowerCase(Locale.ROOT) + pay.substring(1));
        }
        return sb.toString();
    }

    /** What a way to use a card from hand, graveyard or exile is called: "Cast", "Entwine", "Flashback", "Cycling", "Play land"; null when it has no name. */
    public static String useName(final SpellAbility sa) {
        final Card host = sa.getHostCard();
        final String face = sa.getCardState() != null && host.hasAlternateState() ? sa.getCardState().getName() : null;
        if (sa.isLandAbility()) {
            return "Play " + (face == null ? "land" : face);
        }
        if (!sa.isSpell()) {
            return abilityName(sa);
        }
        if (sa.isCastFaceDown()) {
            return "Cast face down";
        }
        final List<String> names = new ArrayList<>();
        if (sa.getAlternativeCost() != null) {
            names.add(sa.getAlternativeCost().name());
        }
        names.addAll(optionalCostNames(sa));
        return !names.isEmpty() ? String.join(" and ", names) : face == null ? "Cast" : "Cast " + face;
    }

    /** The optional costs this spell is cast with, by name: "Kicker", "Buyback". */
    public static Collection<String> optionalCostNames(final SpellAbility sa) {
        final Collection<String> names = new LinkedHashSet<>();
        for (final OptionalCost cost : sa.getOptionalCosts()) {
            names.add(cost == OptionalCost.Generic || cost.getName().isEmpty() || cost.getName().startsWith("(") ? "Extra cost" : cost.getName());
        }
        return names;
    }

    /** An ability used from hand, graveyard or exile: its keyword (Cycling), else the word before the dash in its text (Channel), else null. */
    public static String abilityName(final SpellAbility sa) {
        if (sa.getKeyword() != null && sa.getKeyword().getKeyword() != null) {
            return sa.getKeyword().getKeyword().toString();
        }
        final String text = sa.getDescription() == null ? "" : sa.getDescription();
        final int dash = text.indexOf(" \u2014 ");
        return dash > 0 && dash <= 24 ? text.substring(0, dash) : null;
    }

    /** "Choose an attacking creature to destroy": what an effect lets the player choose, and what the next part of it does to that. */
    public static String choose(final SpellAbility sa, final int min, final int max, final Collection<Card> choices) {
        final boolean cards = choices.stream().noneMatch(Card::isInPlay);
        final SpellAbility next = sa.getSubAbility();
        final String use = next != null && next.getParamOrDefault("Defined", "").startsWith("ChosenCard") ? purposeOf(next, true) : null;
        return "Choose " + range(min, max, choices.size(), noun(sa.getParam("Choices"), cards))
                + (use == null || use.endsWith(" on") ? "" : " " + (cards ? use.replace("its owner's", "your") : use));
    }

    private static final Pattern TYPE_FIRST = Pattern.compile("^(Artifact|Card|Creature|Enchantment|Land|Permanent|Planeswalker|Sorcery|Token)\\b");

    private static String singular(final String noun) {
        String what = noun.trim();
        for (final String article : new String[]{"a ", "an ", "up to one ", "one ", "any number of "}) {
            if (what.startsWith(article)) {
                what = what.substring(article.length());
            }
        }
        if (TYPE_FIRST.matcher(what).find()) {
            what = Character.toLowerCase(what.charAt(0)) + what.substring(1);
        }
        return what.equals("Flash card") ? "card with flash" : what;
    }

    /** The plural of a described object: the words before "with", "you control", ... become plural. */
    public static String plural(final String noun) {
        final Matcher m = POSTMODIFIER.matcher(noun);
        final int end = m.find() ? m.start() : noun.length();
        final String head = noun.substring(0, end);
        final String rest = noun.substring(end);
        if (head.endsWith("cards") || head.endsWith("s") && !head.endsWith("ss") && !head.endsWith("Plains")) {
            return noun;
        }
        if (head.endsWith(" card") || !head.contains(" or ")) {
            return pluralLastWord(head) + rest;
        }
        final StringBuilder sb = new StringBuilder();
        for (final String part : head.split("(?<=, )|(?<= or )|(?<=^or )")) {
            final String word = part.replaceAll("(, (or )?| or )$", "");
            sb.append(word.equals("or ") || word.isEmpty() ? part : pluralLastWord(word) + part.substring(word.length()));
        }
        return sb + rest;
    }

    private static String pluralLastWord(final String words) {
        final int at = words.lastIndexOf(' ') + 1;
        final String word = words.substring(at);
        final String irregular = IRREGULAR.get(word.toLowerCase(Locale.ROOT));
        if (irregular != null) {
            return words.substring(0, at) + word.charAt(0) + irregular.substring(1);
        }
        return words.substring(0, at) + (CONSONANT_Y.matcher(word).matches() ? word.substring(0, word.length() - 1) + "ies"
                : Lang.getPlural(word));
    }

    /**
     * A script's list of kinds of object in words, one of them: "creature", "instant or sorcery card", "Forest or Plains card".
     * Whose they are is left out. A restriction that has no words makes it just a "card" or a "permanent".
     */
    public static String noun(final String valid, final boolean asCards) {
        final String plain = asCards ? "card" : "permanent";
        if (valid == null || valid.isEmpty()) {
            return plain;
        }
        final List<String> kinds = new ArrayList<>();
        for (final String v : valid.split("[,;]")) {
            final boolean other = OTHER.matcher(v).find();
            final String said = UNSAID.matcher(OTHER.matcher(v.trim()).replaceAll("")).replaceAll("").replaceAll("\\+{2,}", "+").replaceAll("\\.\\+", ".").replaceAll("[.+]$", "");
            String words = Lang.getInstance().formatValidDesc(said, false, asCards);
            if (words.contains("&") || words.contains("_") || words.matches(".*\\w\\.\\w.*") || !PLAIN_WORDS.matcher(words).matches()) {
                return plain;
            }
            if (words.equals("Remembered") || words.equals("TargetedCard")) {
                words = plain;
            }
            if (asCards && !POSTMODIFIER.matcher(words).find() && !words.endsWith("card")) {
                words += " card";
            }
            if (other) {
                words = "other " + words;
            }
            if (!kinds.contains(words)) {
                kinds.add(words);
            }
        }
        if (kinds.size() > 1 && kinds.stream().allMatch(k -> k.endsWith(" card"))) {
            kinds.replaceAll(k -> k.substring(0, k.length() - 5));
            return orList(kinds) + " card";
        }
        return orList(kinds);
    }

    private static String orList(final List<String> words) {
        final int n = words.size();
        return n < 3 ? String.join(" or ", words) : String.join(", ", words.subList(0, n - 1)) + ", or " + words.get(n - 1);
    }

    /** The kinds of card a zone change chooses from, by the script's own words where it has them. */
    public static String changed(final SpellAbility sa, final String type, final boolean asCards) {
        final String own = sa.getParam("ChangeTypeDesc");
        if (own != null) {
            final String words = singular(own);
            return asCards && !words.contains("card") ? words + " card" : words;
        }
        return noun(type, asCards);
    }

    /**
     * What happens to the cards chosen for a change of zone: "Return a land to your hand", "Put up to 2 creature cards into your
     * hand", "Put a land card from your hand into play".
     *
     * @param what    the counted cards ("up to 2 creature cards")
     * @param owner   whose zones the cards are in
     * @param library the position in the library they go to: 0 is the top, -1 the bottom
     */
    public static String move(final String what, final List<ZoneType> origin, final ZoneType destination, final Player decider,
                              final Player owner, final int library, final boolean shuffled) {
        final String whose = owner == null ? "a" : owner == decider ? "your" : Lang.getInstance().getPossesive(owner.getName());
        final ZoneType from = origin.size() == 1 ? origin.get(0) : null;
        // "its owner's hand", "their owners' hands"
        final boolean one = what.startsWith("a ") || what.startsWith("an ") || what.startsWith("another ") || what.startsWith("up to 1 ");
        final String owners = one ? "its owner's " : "their owners' ";
        final String source = from == null || from == ZoneType.Battlefield || from == ZoneType.Exile ? ""
                : " from " + whose + " " + from.getTranslatedName().toLowerCase(Locale.ROOT);
        // An open library or hand of another player, and a graveyard that cards return from, need no mention
        final String shown = from == ZoneType.Hand || from == ZoneType.Graveyard && destination == ZoneType.Exile ? source : "";
        if (destination == null) {
            return "Choose " + what + source;
        }
        switch (destination) {
            case Hand:
                return (from == ZoneType.Battlefield || from == ZoneType.Graveyard ? "Return " + what + " to " : "Put " + what + " into ")
                        + (from == ZoneType.Battlefield && owner != decider ? owners + (one ? "hand" : "hands") : "your hand");
            case Battlefield:
                return (from == ZoneType.Graveyard ? "Return " + what + " to play" : "Put " + what + shown + " into play");
            case Exile:
                return "Exile " + what + shown;
            case Graveyard:
                return "Put " + what + shown + " into " + (owner == null ? owners + (one ? "graveyard" : "graveyards") : whose + " graveyard");
            case Library:
                final String deck = owner == null ? owners + (one ? "library" : "libraries") : whose + " library";
                return shuffled ? "Shuffle " + what + shown + " into " + deck
                        : library == 0 ? "Put " + what + shown + " on top of " + deck
                        : library == -1 ? "Put " + what + shown + " on the bottom of " + deck
                        : "Put " + what + shown + " into " + deck;
            default:
                return "Choose " + what + source;
        }
    }

    /** "Remove a +1/+1 counter from a creature you control", "Put 2 stun counters on this". */
    public static String counters(final String verb, final int n, final String kind, final String where) {
        return verb + " " + (n == 1 ? count(1, (kind.isEmpty() ? "" : kind + " ") + "counter") : n + (kind.isEmpty() ? "" : " " + kind) + " counters") + " " + where;
    }

    /** The question for a keyword's extra cost that is paid any number of times: "Replicate {1}{R}: how many times?". */
    public static String times(final String keyword, final String cost) {
        return keyword + (cost.startsWith("{") ? " " : ": ") + cost + (cost.startsWith("{") ? ": how many times?" : ", how many times?");
    }

    // ------------------------------------------------------------------------------------------------------------------ modes

    /** "Radioactive Decay: choose one", "Casualties of War: choose one or more". */
    public static String modesTitle(final Card host, final int min, final int max, final int options) {
        final String many;
        if (min == max) {
            many = Lang.getNumeral(min);
        } else if (min == 0) {
            many = max >= options ? "any number" : "up to " + Lang.getNumeral(max);
        } else if (max >= options) {
            many = Lang.getNumeral(min) + (options == 2 ? " or both" : " or more");
        } else {
            many = Lang.getNumeral(min) + (max == min + 1 ? " or " : " to ") + Lang.getNumeral(max);
        }
        return host.getTranslatedName() + ": choose " + many;
    }

    /**
     * One mode or option as the list shows it: "This" for the card's name, and for an option that is only a name ("Khans") what the
     * card says it does.
     */
    public static String option(final String text, final Card host) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        if (text.length() < 25 && host.getRules() != null && host.getRules().getOracleText() != null) {
            for (final String line : host.getRules().getOracleText().split("\\\\n|\n")) {
                final Matcher m = NAMED_LINE.matcher(line);
                if (m.matches() && m.group(1).equalsIgnoreCase(text.trim())) {
                    return m.group(1) + ": " + m.group(2);
                }
            }
        }
        final String name = Pattern.quote(host.getTranslatedName());
        return text.replaceAll("(^|[.:]\\s+|\\n)" + name + "\\b", "$1This").replaceAll("\\b" + name + "\\b", "this");
    }

    private static final Pattern NAMED_LINE = Pattern.compile("[^\\w]*([\\w' ]+?) ?[\u2014:] (.+)");

    // -------------------------------------------------------------------------------------------------------------------- may

    /** A yes or no question with the words of its two buttons. */
    public record Question(String text, String yes, String no) {
        public List<String> buttons() {
            return List.of(yes, no);
        }
    }

    private static final Pattern LEAD_VERB = Pattern.compile("^(?:Play|Cast|Draw|Pay|Discard|Sacrifice|Exile|Return|Copy|Put|Mill|Create|Destroy|Search|"
            + "Shuffle|Reveal|Remove|Lose|Spend|Repeat|Tap|Untap|Attach|Investigate|Scry|Surveil|Move|Flip|Roll|End|Unattach|Keep|Deal|Add|Exert)\\b");

    /** The words of the two buttons of a yes or no question that starts with what the player would do ("Pay 3 life?"), or null. */
    public static List<String> buttons(final String question) {
        if (question.startsWith("Put ") && question.endsWith(" into your graveyard?")) {
            return List.of("Put into graveyard", "Keep on top");
        }
        final Matcher m = LEAD_VERB.matcher(question);
        return m.find() && question.endsWith("?") && !question.contains(" or ") ? ask(question, m.group().toLowerCase(Locale.ROOT)).buttons() : null;
    }

    /**
     * Whether {@code player} chose to cast this spell or activate this ability, so that what it says is known to them and isn't
     * repeated under its questions. A triggered ability's text stays with its questions.
     */
    public static boolean isOwnDoing(final SpellAbility sa, final Player player) {
        final SpellAbility root = sa == null ? null : sa.getRootAbility();
        return root != null && !(sa instanceof WrappedAbility) && !root.isTrigger() && !root.isReplacementAbility()
                && (root.isSpell() || root.isActivatedAbility()) && player != null && player.equals(root.getActivatingPlayer());
    }

    private static final Pattern MAY = Pattern.compile("(?i)\\bmay ([^.(\\n]*)");
    private static final List<ZoneType> OPEN_ZONES = List.of(ZoneType.Battlefield, ZoneType.Graveyard, ZoneType.Exile, ZoneType.Stack);
    /** "target creature", with what describes it: "target artifact, creature, or enchantment card from your graveyard". */
    private static final Pattern TARGET = Pattern.compile("(?i)\\bany (other )?target\\b|(up to one )?(another |other )?\\btarget ((?:[\\w-]+, )+(?:or|and/or) )?"
            + "(?:[^,]*? (?:less|greater) than or equal to [^,]*?|[^,]*?)"
            + "(?= to |,| without paying | equal to | except | gets? | gains? | loses? | draws? | discards? | mills? | sacrifices? | becomes? | deals? | fights? | until | unless "
            + "| and | then | for | where | can't | this turn| on top | on the bottom | into |$)");
    private static final Pattern SEVERAL_TARGETS = Pattern.compile("(?i)\\b(two|three|four|x|any number of|up to (?!one\\b)\\w+) (other )?target");
    private static final Pattern LEAD = Pattern.compile("^([a-zA-Z]+)\\b.*");

    /**
     * The question for an optional ability, made from its own "you may ...": "you may return target creature card from your
     * graveyard to play" becomes "Return Goblin Deathraiders to play?". Null when the text says no such thing.
     */
    public static Question may(final String text, final SpellAbility sa) {
        if (text == null) {
            return null;
        }
        final Matcher m = MAY.matcher(text);
        if (!m.find()) {
            return null;
        }
        String clause = m.group(1).trim().replaceAll("(?i)\\bthe battlefield\\b", "play").replaceAll("(?i)\\bonto play\\b", "into play");
        final String names = sa == null ? "" : targetNames(sa);
        if (!names.isEmpty() && !SEVERAL_TARGETS.matcher(clause).find()) {
            clause = TARGET.matcher(clause).replaceFirst(Matcher.quoteReplacement(names));
        }
        final Object triggered = sa == null ? null : sa.getTriggeringObject(AbilityKey.Card);
        if (triggered instanceof Card c && !c.equals(sa.getHostCard()) && !c.isFaceDown() && c.isInZones(OPEN_ZONES)) {
            clause = clause.replaceFirst("\\bthat (creature|card|permanent|artifact|land|enchantment|spell)\\b", Matcher.quoteReplacement(c.getTranslatedName()));
        }
        final Matcher lead = LEAD.matcher(clause);
        if (clause.isEmpty() || !lead.matches()) {
            return null;
        }
        final String verb = lead.group(1).toLowerCase(Locale.ROOT);
        final String question = StringUtils.capitalize(clause.replaceAll("[,;:]\\s*$", "")) + "?";
        return ask(question, verb);
    }

    /** {@code question} with buttons named after its verb: "Return it" and "Don't return", "Draw" and "Don't draw". */
    public static Question ask(final String question, final String verb) {
        if (question.startsWith("Tap or untap ") || verb.equals("have") || verb.equals("choose") || verb.equals("be") || verb.equals("do")) {
            return new Question(question, "Yes", "No");
        }
        return new Question(question, StringUtils.capitalize(verb) + (verb.equals("return") ? " it" : ""), "Don't " + verb);
    }

    private static String targetNames(final SpellAbility sa) {
        final List<String> names = new ArrayList<>();
        for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
            if (s.usesTargeting()) {
                for (final GameObject o : s.getTargets()) {
                    names.add(o instanceof Card c ? c.getTranslatedName() : o instanceof Player p ? p.getName()
                            : o instanceof SpellAbility t && t.getHostCard() != null ? t.getHostCard().getTranslatedName() : o.toString());
                }
                break;
            }
        }
        return names.size() < 3 ? String.join(" and ", names) : String.join(", ", names.subList(0, names.size() - 1)) + ", and " + names.get(names.size() - 1);
    }

    // ---------------------------------------------------------------------------------------------------------------- targets

    /** Whether the spell or ability asks for targets more than once, so that each question has to say what its target is for. */
    public static boolean asksForSeveralTargets(final SpellAbility sa) {
        int asking = 0;
        for (SpellAbility s = sa.getRootAbility(); s != null; s = s.getSubAbility()) {
            if (s.usesTargeting()) {
                asking++;
            }
        }
        return asking > 1;
    }

    /**
     * What a spell or ability does to the target it is asking for, to follow the target in the question: "to destroy", "to deal 2
     * damage to", "to get +2/+2". Null when the effect has no short name.
     */
    public static String purpose(final SpellAbility sa) {
        for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
            if (s != sa && s.usesTargeting() && s.getApi() != ApiType.Fight) {
                return null;
            }
            final String said = purposeOf(s, s != sa);
            if (said != null) {
                return said;
            }
            if (s.getApi() != ApiType.Pump && s.getApi() != ApiType.TargetOnly && s.getApi() != ApiType.StoreSVar) {
                return null;
            }
        }
        return null;
    }

    private static String amount(final SpellAbility sa, final String param, final String otherwise) {
        final String raw = sa.getParamOrDefault(param, otherwise);
        if (StringUtils.isNumeric(raw)) {
            return raw;
        }
        // X may not be chosen yet
        final int n = sa.isXOpen() ? 0 : AbilityUtils.calculateAmount(sa.getHostCard(), raw, sa);
        return n > 0 ? String.valueOf(n) : "X";
    }

    private static String cards(final String n) {
        return n.equals("1") ? "a card" : n + " cards";
    }

    private static String purposeOf(final SpellAbility sa, final boolean later) {
        if (sa.getApi() == null) {
            return null;
        }
        switch (sa.getApi()) {
            case DealDamage:
                return "to deal " + amount(sa, "NumDmg", "X") + " damage to";
            case Destroy:
                return "to destroy";
            case Counter:
                return "to counter";
            case Tap:
                return "to tap";
            case Untap:
                return "to untap";
            case TapOrUntap:
                return "to tap or untap";
            case GainControl:
                return "to gain control of";
            case CopyPermanent:
            case CopySpellAbility:
                return "to copy";
            case AddTurn:
                return "to take an extra turn";
            case Draw:
                return "to draw " + cards(amount(sa, "NumCards", "1"));
            case Discard:
                return "to discard " + cards(amount(sa, "NumCards", "1"));
            case Mill:
                return "to mill " + cards(amount(sa, "NumCards", "1"));
            case LoseLife:
                return "to lose " + amount(sa, "LifeAmount", "1") + " life";
            case GainLife:
                return "to gain " + amount(sa, "LifeAmount", "1") + " life";
            case Sacrifice:
                return "to sacrifice " + count(1, noun(sa.getParam("SacValid"), false));
            case Attach:
                return later ? null : "to attach " + sa.getHostCard().getTranslatedName() + " to";
            case Fight: {
                final SpellAbility parent = sa.getParent();
                final String other = parent != null && parent.usesTargeting() && !parent.getTargets().isEmpty() && !later ? targetNames(parent) : "";
                return other.isEmpty() ? "to fight" : "to fight " + other;
            }
            case PutCounter: {
                final String type = sa.getParamOrDefault("CounterType", "P1P1");
                final String kind = type.equals("P1P1") ? "+1/+1" : type.equals("M1M1") ? "-1/-1" : type.toLowerCase(Locale.ROOT);
                final String n = amount(sa, "CounterNum", "1");
                return "to put " + (n.equals("1") ? "a " + kind + " counter" : n + " " + kind + " counters") + " on";
            }
            case Pump: {
                final String keywords = sa.hasParam("KW") ? sa.getParam("KW").toLowerCase(Locale.ROOT).replace("hidden ", "").replace(" & ", " and ") : "";
                final boolean stats = sa.hasParam("NumAtt") || sa.hasParam("NumDef");
                if (keywords.length() > 40 || keywords.contains("$") || !stats && keywords.isEmpty()) {
                    return stats ? "to get " + stat(sa, "NumAtt") + "/" + stat(sa, "NumDef") : null;
                }
                return (stats ? "to get " + stat(sa, "NumAtt") + "/" + stat(sa, "NumDef") + (keywords.isEmpty() ? "" : " and " + keywords)
                        : "to gain " + keywords);
            }
            case ChangeZone: {
                final ZoneType destination = ZoneType.smartValueOf(sa.getParam("Destination"));
                if (destination == null || sa.isHidden() && !later) {
                    return null;
                }
                final boolean fromPlay = sa.getParamOrDefault("Origin", "Battlefield").contains("Battlefield");
                switch (destination) {
                    case Exile:
                        return "to exile";
                    case Hand:
                        return fromPlay ? "to return to its owner's hand" : "to return to your hand";
                    case Battlefield:
                        return "to put into play";
                    case Library:
                        return sa.hasParam("Shuffle") && !"False".equals(sa.getParam("Shuffle")) ? "to shuffle into its owner's library" : "to put into its owner's library";
                    default:
                        return null;
                }
            }
            default:
                return null;
        }
    }

    private static String stat(final SpellAbility sa, final String param) {
        final String raw = sa.getParamOrDefault(param, "+0");
        if (raw.matches("[+-]?\\d+")) {
            return raw.startsWith("-") || raw.startsWith("+") ? raw : "+" + raw;
        }
        return raw.startsWith("-") ? "-X" : "+X";
    }
}
