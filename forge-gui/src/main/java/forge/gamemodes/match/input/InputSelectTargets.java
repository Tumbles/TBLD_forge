package forge.gamemodes.match.input;

import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import com.google.common.collect.Sets;
import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CardView;
import forge.game.player.Player;
import forge.game.player.PlayerView;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityStackInstance;
import forge.game.spellability.TargetRestrictions;
import forge.game.tbld.TbldAsk;
import forge.gamemodes.match.Selection;
import forge.localinstance.properties.ForgeConstants;
import forge.localinstance.properties.ForgePreferences;
import forge.model.FModel;
import forge.player.PlayerControllerHuman;
import forge.trackable.TrackableObject;
import forge.util.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

public final class InputSelectTargets extends InputSyncronizedBase {
    /** An instruction that says how many targets there are. */
    private static final java.util.regex.Pattern COUNTED = java.util.regex.Pattern.compile("\\b(up to|any number|two|three|four|five|\\d+|X)\\b");

    /** What an instruction adds that the ability says anyway, or the purpose does: "(2 damage)", and a final period. */
    private static final java.util.regex.Pattern AMOUNT_NOTE = java.util.regex.Pattern.compile(" \\(\\d+ [\\w ]+\\)|\\.$");

    private final List<Card> choices;
    // some cards can be targeted several times (eg: distribute damage as you choose)
    private final Set<GameEntity> targets = Sets.newHashSet();
    private final TargetRestrictions tgt;
    private final SpellAbility sa;
    private final Integer numTargets;
    private final int initialMin;
    private final int initialMax;
    private final Collection<Integer> divisionValues;
    private Card lastTarget = null;
    private boolean bCancel = false;
    private boolean bOk = false;
    private final boolean mandatory;
    private Predicate<GameObject> filter;
    private boolean mustTargetFiltered;
    private static final long serialVersionUID = -1091595663541356356L;

    public boolean hasCancelled() { return bCancel; }
    public boolean hasPressedOk() { return bOk; }

    public InputSelectTargets(final PlayerControllerHuman controller, final List<Card> choices, final SpellAbility sa, final boolean mandatory, Integer numTargets, Collection<Integer> divisionValues, Predicate<GameObject> filter, boolean mustTargetFiltered) {
        super(controller);
        this.choices = choices;
        this.tgt = sa.getTargetRestrictions();
        this.sa = sa;
        this.mandatory = mandatory;
        this.numTargets = numTargets;
        this.divisionValues = divisionValues;
        this.filter = filter;

        this.mustTargetFiltered = mustTargetFiltered;
        for (final Card card : sa.getTargets().getTargetCards()) {
            targets.add(card);
            lastTarget = card;
        }

        initialMin = numTargets != null ? numTargets : sa.getMinTargets();
        initialMax = numTargets != null ? numTargets : sa.getMaxTargets();
    }

    /** The valid cards, the players that can still be picked, and what this spell's steps have chosen so far. */
    @Override
    protected Selection getSelection() {
        final List<Player> valid = new ArrayList<>();
        if (!mustTargetFiltered) { // same checks as onPlayerSelected
            for (final Player p : getController().getGame().getPlayers()) {
                if (targets.contains(p) || p.hasLost() || !sa.canTarget(p)) { continue; }
                if (sa.isSpell() && sa.getHostCard().isAura() && !p.canBeAttached(sa.getHostCard(), sa)) { continue; }
                if (filter != null && !filter.test(p)) { continue; }
                valid.add(p);
            }
        }
        final List<TrackableObject> offered = new ArrayList<>(PlayerView.getCollection(valid));
        final List<TrackableObject> chosen = TargetingProgress.chosenTargets(sa);
        // spells on the stack that are valid Card targets: make their stack entries tappable
        for (final SpellAbilityStackInstance si : getController().getGame().getStack()) {
            final SpellAbility onStack = si.getSpellAbility();
            final Card host = onStack.getHostCard();
            if (!onStack.isSpell() || host == null || !choices.contains(host)) { continue; }
            offered.add(si.getView());
            if (targets.contains(host)) {
                chosen.add(si.getView());
            }
        }
        return new Selection(new ArrayList<>(CardView.getCollection(choices)), initialMin, initialMax, offered, chosen, List.of());
    }

    @Override
    public void showMessage() {
        // Display targeting card in cardDetailPane in case it's not obviously visible.
        getController().getGui().setCard(CardView.get(sa.getHostCard()));
        final StringBuilder sb = new StringBuilder();
        // TBLD: just the instruction; the chosen targets are shown as such and the ability's text apart from it
        final boolean separate = getController().separatesAbilityText();
        String about = aboutText(sa);
        if (separate) {
            final String instruction = AMOUNT_NOTE.matcher(tgt.getVTSelection()).replaceAll("");
            sb.append(instruction.startsWith("Select ") ? "Choose " + instruction.substring("Select ".length()) : instruction);
            if (TbldAsk.asksForSeveralTargets(sa) && !instruction.contains(" to ")) {
                final String purpose = TbldAsk.purpose(sa);
                if (purpose != null) {
                    sb.append(" ").append(purpose);
                } else {
                    about = sa.getDescription();
                }
            }
        } else if (FModel.getPreferences().getPrefBoolean(ForgePreferences.FPref.UI_DETAILED_SPELLDESC_IN_PROMPT)) {
            // sb.append(sa.getStackDescription().replace("(Targeting ERROR)", "")).append("\n").append(tgt.getVTSelection());
            // Apparently <b>...</b> tags do not work in mobile Forge, so don't include them (for now)
            sb.append(sa.getHostCard().toString()).append(" - ");
            String abilityDescript = sa.toString();
            if(abilityDescript.isEmpty()) //If this is a sub-ability with no description, inherit from the parent.
                abilityDescript = sa.getRootAbility().toString();
            sb.append(abilityDescript).append("\n");
            if(!ForgeConstants.isGdxPortLandscape)
                sb.append("\n");
            sb.append(tgt.getVTSelection());
        } else {
            sb.append(sa.getHostCard()).append(" - ").append(tgt.getVTSelection());
        }
        if (!separate && !targets.isEmpty()) {
            sb.append("\nTargeted: ");
        }
        for (final GameEntity o : separate ? List.<GameEntity>of() : targets) {
            //if it's not in gdx port landscape mode, append the linebreak
            if (!ForgeConstants.isGdxPortLandscape)
                sb.append("\n");
            sb.append(o);
            //if it's in gdx port landscape mode, instead append the comma with space...
            if (ForgeConstants.isGdxPortLandscape)
                sb.append(", ");
        }
        if (!separate && !sa.getUniqueTargets().isEmpty()) {
            sb.append("\nParent Targeted:");
            sb.append(sa.getUniqueTargets());
        }

        final int maxTargets = Objects.requireNonNullElse(numTargets, sa.getMaxTargets());
        final int targeted = sa.getTargets().size();
        if (maxTargets > 1 && !(separate && (COUNTED.matcher(sb).find() || maxTargets >= choices.size() + 2))) {
            sb.append(TextUtil.concatNoSpace("\n(", String.valueOf(maxTargets - targeted), " more can be targeted)"));
        }

        String name = sa.getHostCard().getTranslatedName();
        String message = TextUtil.fastReplace(TextUtil.fastReplace(sb.toString(),
                "CARDNAME", name), "(Targeting ERROR)", "");
        message = TextUtil.fastReplace(message, "NICKNAME", Lang.getInstance().getNickName(name));
        showMessage(message, sa.getView().getHostCard(), about);

        if (separate) {
            updateMainButton();
            return;
        }
        if (divisionValues != null && !divisionValues.isEmpty() && sa.getMinTargets() == 0 && sa.getTargets().size() == 0) {
            // extra logic for Divided with min targets = 0, should only work if num targets are 0 too
            buttons(true, true, false);
        } else if (!sa.isMinTargetChosen() || (numTargets != null && targets.size() != numTargets) || (divisionValues != null && !divisionValues.isEmpty())) {
            // If reached Minimum targets, enable OK button
            if (mandatory && tgt.hasCandidates(sa)) {
                // Player has to click on a target
                buttons(false, false, false);
            } else {
                buttons(false, true, false);
            }
        } else {
            if (mandatory && tgt.hasCandidates(sa)) {
                // Player has to click on a target or ok
                buttons(true, false, true);
            } else {
                buttons(true, true, true);
            }
        }
    }

    /** TBLD: OK, and the other button worded for what it does here (a disabled one stays "Cancel", which is hidden). */
    private void buttons(final boolean ok, final boolean cancel, final boolean focusOk) {
        final Localizer l = Localizer.getInstance();
        getController().getGui().updateButtons(getOwner(), l.getMessage("lblOK"),
                cancel ? getController().backOutLabel(sa) : l.getMessage("lblCancel"), ok, cancel, focusOk);
    }

    /** Whether the number of targets is up to the player, who then has to say when they are done. */
    private boolean severalToChoose() {
        return initialMax > 1 && initialMin < initialMax && numTargets == null;
    }

    private boolean hasEnoughTargets() {
        return sa.isMinTargetChosen() && (numTargets == null || targets.size() == numTargets)
                && (divisionValues == null || divisionValues.isEmpty() || sa.getMinTargets() == 0 && targets.isEmpty());
    }

    /** The label of the button that abandons what is choosing targets, or null when the player has to choose. */
    private String leaveLabel() {
        return mandatory && tgt.hasCandidates(sa) ? null : getController().backOutLabel(sa);
    }

    /**
     * TBLD (Brett, 2026-12-29): one main button, never Decline and OK together. A choice that ends with a click has no OK, only the
     * button that chooses nothing, where there is one. Where the player decides how many to choose, that button turns into OK once
     * something is chosen, and Reset is beside it. "Cancel" takes back the whole spell or ability and is a second button.
     */
    private void updateMainButton() {
        final Localizer l = Localizer.getInstance();
        final String leave = leaveLabel();
        final boolean enough = hasEnoughTargets();
        final boolean declines = l.getMessage("lblDecline").equals(leave);
        final boolean cancels = leave != null && !declines;
        final String label;
        if (targets.isEmpty() && (enough || declines)) {
            label = l.getMessage("lblDecline");
        } else {
            label = severalToChoose() ? l.getMessage("lblOK") : "";
        }
        getController().getGui().updateButtons(getOwner(), label, cancels ? leave : "", enough || targets.isEmpty() && declines, cancels, true);
    }

    @Override
    public Boolean resetButton() {
        return severalToChoose() ? !targets.isEmpty() : null;
    }

    @Override
    public void reset() {
        for (final GameEntity target : List.copyOf(targets)) {
            if (!isFinished()) {
                removeTarget(target);
            }
        }
    }

    @Override
    protected void onCancel() {
        bCancel = true;
        this.done();
    }

    @Override
    protected void onOk() {
        if (getController().separatesAbilityText() && !hasEnoughTargets()) {
            // Nothing is chosen for an ability that needs a target: its Decline. Otherwise a press sent before the latest change
            if (targets.isEmpty() && Localizer.getInstance().getMessage("lblDecline").equals(leaveLabel())) {
                onCancel();
            }
            return;
        }
        bOk = true;
        this.done();
    }

    @Override
    protected boolean onCardSelected(final Card card, final List<Card> otherCardsToSelect, final ITriggerEvent triggerEvent) {
        if (targets.contains(card)) {
            removeTarget(card);
            return false;
        }

        // TODO should use sa.canTarget(card) instead?
        // it doesn't have messages

        final String reason = cannotTargetReason(card);
        if (reason != null) {
            showMessage(reason);
            return false;
        }
        if (!choices.contains(card)) {
            showMessage(sa.getHostCard() + " - The selected card is not " + Lang.nounWithAmount(1, tgt.getValidDesc()) + ".");
            return false;
        }

        if (divisionValues != null && !divisionValues.isEmpty()) {
            Boolean val = onDividedAsYouChoose(card);
            if (val != null) {
                return val;
            }
        }
        addTarget(card);
        if (otherCardsToSelect != null) {
            for (final Card other : otherCardsToSelect) {
                if (isFinished() || hasAllTargets()) break;
                onCardSelected(other, null, triggerEvent);
            }
        }
        return true;
    }

    /** Why {@code card} can't be chosen as the next target, or null when it can (apart from being among the offered cards). */
    private String cannotTargetReason(final Card card) {
        if (sa.isSpell() && sa.getHostCard().isAura()) {
            String msg = card.cantBeAttachedMsg(sa.getHostCard(), sa);
            if (msg != null) {
                return sa.getHostCard() + " - " + msg;
            }
        }
        //If the card is not a valid target
        if (!card.canBeTargetedBy(sa)) {
            return sa.getHostCard() + " - Cannot target this card (Shroud? Protection? Restrictions).";
        }

        // If the cards can't share a creature type
        if (tgt.isWithoutSameCreatureType() && lastTarget != null && card.sharesCreatureTypeWith(lastTarget)) {
            return sa.getHostCard() + " - Cannot target this card (should not share a creature type)";
        }
        // If the cards share a creature type
        if (tgt.isWithSameCreatureType() && lastTarget != null && !card.sharesCreatureTypeWith(lastTarget)) {
            return sa.getHostCard() + " - Cannot target this card (should share a creature type)";
        }

        // If the cards share a card type
        if (tgt.isWithSameCardType() && lastTarget != null && !card.sharesCardTypeWith(lastTarget)) {
            return sa.getHostCard() + " - Cannot target this card (should share a Card type)";
        }

        if (sa.hasParam("MaxTotalTargetCMC")) {
            int maxTotalCMC = tgt.getMaxTotalCMC(sa.getHostCard(), sa);
            if (maxTotalCMC > 0) {
                int soFar = Aggregates.sum(sa.getTargets().getTargetCards(), Card::getCMC);
                if (!sa.isTargeting(card)) {
                    soFar += card.getCMC();
                }
                if (soFar > maxTotalCMC) {
                    return sa.getHostCard() + " - Cannot target this card (mana value limit exceeded)";
                }
            }
        }

        if (sa.hasParam("MaxTotalTargetPower")) {
            int maxTotalPower = tgt.getMaxTotalPower(sa.getHostCard(), sa);
            if (maxTotalPower > 0) {
                int soFar = Aggregates.sum(sa.getTargets().getTargetCards(), Card::getNetPower);
                if (!sa.isTargeting(card)) {
                    soFar += card.getNetPower();
                }
                if (soFar > maxTotalPower) {
                    return sa.getHostCard() + " - Cannot target this card (power limit exceeded)";
                }
            }
        }

        // If all cards must have same controllers
        if (tgt.isSameController()) {
            final List<Player> targetedControllers = new ArrayList<>();
            for (final GameObject o : targets) {
                if (o instanceof Card) {
                    final Player p = ((Card) o).getController();
                    targetedControllers.add(p);
                }
            }
            if (!targetedControllers.isEmpty() && !targetedControllers.contains(card.getController())) {
                return sa.getHostCard() + " - Cannot target this card (must have same controller)";
            }
        }

        // If all cards must have different controllers
        if (tgt.isDifferentControllers() || tgt.isForEachPlayer()) {
            final List<Player> targetedControllers = new ArrayList<>();
            for (final GameObject o : targets) {
                if (o instanceof Card) {
                    final Player p = ((Card) o).getController();
                    targetedControllers.add(p);
                }
            }
            if (targetedControllers.contains(card.getController())) {
                return sa.getHostCard() + " - Cannot target this card (must have different controllers)";
            }
        }

        // If all cards must have equal toughness
        if (tgt.isEqualToughness()) {
            final List<Integer> tgtTs = new ArrayList<>();
            for (final GameObject o : targets) {
                if (o instanceof Card) {
                    final Integer cmc = ((Card) o).getNetToughness();
                    tgtTs.add(cmc);
                }
            }
            if (!tgtTs.isEmpty() && !tgtTs.contains(card.getNetToughness())) {
                return sa.getHostCard() + " - Cannot target this card (must have equal toughness)";
            }
        }

        // If all cards must have different mana values
        if (tgt.isDifferentCMC()) {
            final List<Integer> targetedCMCs = new ArrayList<>();
            for (final GameObject o : targets) {
                if (o instanceof Card) {
                    final Integer cmc = ((Card) o).getCMC();
                    targetedCMCs.add(cmc);
                }
            }
            if (targetedCMCs.contains(card.getCMC())) {
                return sa.getHostCard() + " - Cannot target this card (must have different mana values)";
            }
        }

        if (tgt.isDifferentNames()) {
            for (final GameObject o : targets) {
                if (o instanceof Card c && c.sharesNameWith(card)) {
                    return sa.getHostCard() + " - Cannot target this card (must have different names)";
                }
            }
        }

        return null;
    }

    /** True when another card or player could still be chosen as a target. */
    private boolean hasFurtherChoice() {
        for (final Card c : choices) {
            if (!targets.contains(c) && cannotTargetReason(c) == null) { return true; }
        }
        if (!mustTargetFiltered) {
            for (final Player p : getController().getGame().getPlayers()) {
                if (targets.contains(p) || p.hasLost() || !sa.canTarget(p)) { continue; }
                if (sa.isSpell() && sa.getHostCard().isAura() && !p.canBeAttached(sa.getHostCard(), sa)) { continue; }
                if (filter != null && !filter.test(p)) { continue; }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean selectAbility(final SpellAbility ab) {
        final Card host = ab == null ? null : ab.getHostCard();
        if (isFinished() || ab == null || !ab.isSpell()) { return false; }
        if (host == null || !choices.contains(host)) { return false; }
        return onCardSelected(host, null, null);
    }

    @Override
    public String getActivateAction(final Card card) {
        if (!tgt.isUniqueTargets() && targets.contains(card)) {
            return null;
        }
        if (choices.contains(card)) {
            return "select card as target";
        }
        return null;
    }

    @Override
    protected void onPlayerSelected(final Player player, final ITriggerEvent triggerEvent) {
        if (targets.contains(player)) {
            removeTarget(player);
            return;
        }

        if (player.hasLost()) {
            showMessage(sa.getHostCard() + " - Cannot target this player - already lost.");
            return;
        }

        //TODO return the correct reason to display
        if (sa.isSpell() && sa.getHostCard().isAura() && !player.canBeAttached(sa.getHostCard(), sa)) {
            showMessage(sa.getHostCard() + " - Cannot enchant this player (Hexproof? Protection? Restrictions?).");
            return;
        }
        if (!sa.canTarget(player) || mustTargetFiltered) {
            showMessage(sa.getHostCard() + " - Cannot target this player (Hexproof? Protection? Restrictions?).");
            return;
        }
        if (filter != null && !filter.test(player)) {
            showMessage(sa.getHostCard() + " - Cannot target this player (Hexproof? Protection? Restrictions?).");
            return;
        }

        if (divisionValues != null && !divisionValues.isEmpty()) {
            Boolean val = onDividedAsYouChoose(player);
            if (val != null) {
                return;
            }
        }
        addTarget(player);
    }

    public boolean selectPlayerForMacro(final Player player, final ITriggerEvent triggerEvent) {
        final int oldTargetCount = targets.size();
        onPlayerSelected(player, triggerEvent);
        return targets.contains(player) && targets.size() > oldTargetCount;
    }

    public boolean selectCardForMacro(final Card card, final ITriggerEvent triggerEvent) {
        final int oldTargetCount = targets.size();
        onCardSelected(card, null, triggerEvent);
        return targets.contains(card) && targets.size() > oldTargetCount;
    }

    protected Boolean onDividedAsYouChoose(GameObject go) {
        String apiBasedMessage = "Distribute how much to ";
        if (sa.getApi() == ApiType.DealDamage) {
            apiBasedMessage = "Select how much damage to deal to ";
        }
        else if (sa.getApi() == ApiType.PreventDamage) {
            apiBasedMessage = "Select how much damage to prevent to ";
        }
        else if (sa.getApi() == ApiType.PutCounter) {
            apiBasedMessage = "Select how many counters to distribute to ";
        }
        final StringBuilder sb = new StringBuilder();
        sb.append(apiBasedMessage);
        sb.append(go.toString());
        final Integer chosen = getController().getGui().oneOrNone(sb.toString(), Lists.newArrayList(divisionValues));
        if (chosen == null) {
            return true; //still return true since there was a valid choice
        }
        divisionValues.remove(chosen);
        sa.addDividedAllocation(go, chosen);
        return null;
    }

    private void addTarget(final GameEntity ge) {
        sa.getTargets().add(ge);
        targets.add(ge);
        if (ge instanceof Card c) {
            lastTarget = c;
        }
        showSelection();

        if (hasAllTargets()) {
            bOk = true;
            this.done();
        } else if (divisionValues == null && sa.isMinTargetChosen() && !hasFurtherChoice()) {
            // TBLD: nothing else can be chosen, so there is nothing left to confirm
            bOk = true;
            this.done();
        } else {
            // If selected one card that is must target, finish this selection, then populate target list again from caller.
            if (ge instanceof Card && mustTargetFiltered) {
                this.done();
            } else {
                this.showMessage();
            }
        }
    }

    private void removeTarget(final GameEntity ge) {
        if (divisionValues != null) {
            divisionValues.add(sa.getDividedValue(ge));
        }
        targets.remove(ge);
        sa.getTargets().remove(ge);
        if (ge instanceof Card) {
            // try to get last selected card
            lastTarget = Iterables.getLast(IterableUtil.filter(targets, Card.class), null);
        }
        showSelection();

        this.showMessage();
    }

    private void done() {
        this.stop();
    }

    private boolean hasAllTargets() {
        return sa.isMaxTargetChosen() || (numTargets != null && numTargets == targets.size()) || (divisionValues != null && sa.getStillToDivide() <= 0)
            || (divisionValues == null && sa.isDividedAsYouChoose() && targets.size() == sa.getStillToDivide());
    }

}
