package forge.gamemodes.match.input;

import com.google.common.collect.Iterables;
import forge.game.GameEntity;
import forge.game.GameEntityView;
import forge.game.card.CardView;
import forge.game.spellability.SpellAbility;
import forge.gamemodes.match.Selection;
import forge.localinstance.properties.ForgePreferences;
import forge.model.FModel;
import forge.player.PlayerControllerHuman;
import forge.util.Localizer;

import java.util.Collection;

public abstract class InputSelectManyBase<T extends GameEntity> extends InputSyncronizedBase {
    private static final long serialVersionUID = -2305549394512889450L;

    protected boolean bCancelled = false;
    protected final int min;
    protected final int max;
    protected boolean allowCancel = false;
    /** TBLD: names what the Cancel button does for an optional choice ("Don't sacrifice"); null: see {@link #cancelLabel}. */
    protected String declineLabel = null;
    protected SpellAbility sa = null;
    protected CardView card;
    protected String tallyType;
    protected int tally;

    protected String message = "Source-Card-Name - Select %d more card(s)";

    protected InputSelectManyBase(final PlayerControllerHuman controller, final int min, final int max) {
        super(controller);
        if (min > max) {
            throw new IllegalArgumentException("Min must not be greater than Max");
        }
        this.min = min;
        this.max = max;
    }
    
    protected InputSelectManyBase(final PlayerControllerHuman controller, final int min, final int max, final SpellAbility sa0) {
    	this(controller,min,max);
    	this.sa = sa0;
        if (sa0 != null) {
            this.card = sa0.getView().getHostCard();
        }
    }

    protected InputSelectManyBase(final PlayerControllerHuman controller, final int min, final int max, final SpellAbility sa0, final String tallyType0, final int tally0) {
        this(controller,min,max);
        this.sa = sa0;
        if (sa0 != null) {
            this.card = sa0.getView().getHostCard();
        }
        this.tallyType = tallyType0;
        this.tally = tally0;
    }

    protected InputSelectManyBase(final PlayerControllerHuman controller, final int min, final int max, final CardView card0) {
    	this(controller,min,max);
    	this.sa = null;
    	this.card = card0;
    }

    private boolean forCost;
    private boolean forEffectCost;

    /** TBLD: {@link #showAndWait} for cards chosen to pay a cost (tapped, sacrificed, discarded...), which looks like paying mana. */
    public final void showAndWaitForCost() {
        showAndWaitForCost(false);
    }

    /** TBLD: with {@code forEffect}, the cost is one an effect asks for ("you may sacrifice", "unless you discard"). */
    public final void showAndWaitForCost(final boolean forEffect) {
        forCost = true;
        forEffectCost = forEffect;
        showAndWait();
    }

    /**
     * TBLD (Brett, 2026-12-29): "Cancel" only backs out of paying a cost. Declining an effect's cost is "Decline", and
     * the button of an optional choice says "Choose none". A disabled button keeps "Cancel", which the client hides.
     */
    private String cancelLabel() {
        if (!allowCancel || (forCost && !forEffectCost)) {
            return Localizer.getInstance().getMessage("lblCancel");
        }
        return forCost ? Localizer.getInstance().getMessage("lblDecline") : "Choose none";
    }

    @Override
    protected Selection.Spotlight spotlight() {
        return forCost ? Selection.Spotlight.CARDS : Selection.Spotlight.OFF;
    }

    protected void refresh() {
        if (hasAllTargets() && hasEnoughTargets()) {
            selectButtonOK();
        } else {
            this.showMessage();
        }
    }

    protected abstract boolean hasEnoughTargets();
    protected abstract boolean hasAllTargets();

    protected abstract String getMessage();

    @Override
    public void showMessage() {
        if (getController().separatesAbilityText() && card != null) {
            // TBLD: just the instruction; what the ability says is sent apart from it
            showMessage(getMessage(), card, aboutText(sa));
        } else if (FModel.getPreferences().getPrefBoolean(ForgePreferences.FPref.UI_DETAILED_SPELLDESC_IN_PROMPT) &&
                card != null) {
            final StringBuilder sb = new StringBuilder();
            sb.append(card.toString());
            if (sa != null) {
                if (sa.isSpell() && sa.getHostCard().isPermanent() && !sa.hasParam("SpellDescription") && !sa.getPayCosts().isOnlyManaCost()) {
                    sb.append(" - ").append(sa.getPayCosts().toString());
                } else if (!sa.toString().isEmpty()) { // some spell abilities have no useful string value
                    sb.append("\n - ").append(sa.toString());
                } else {
                    sb.append("\n");
                }
            }
            sb.append("\n").append(getMessage());
            showMessage(sb.toString(), card);
        } else if (card != null) {
            showMessage(getMessage(), card);
        } else {
            showMessage(getMessage());
        }
        updateSelectionButtons();
    }

    /**
     * TBLD: with a decline label the choice includes not choosing at all, so OK needs something chosen and the
     * labelled button is the way to choose nothing.
     */
    protected final void updateSelectionButtons() {
        if (getController().separatesAbilityText()) {
            updateMainButton();
            return;
        }
        if (declineLabel == null) {
            getController().getGui().updateButtons(getOwner(), Localizer.getInstance().getMessage("lblOK"), cancelLabel(),
                    hasEnoughTargets(), allowCancel, true);
            return;
        }
        getController().getGui().updateButtons(getOwner(), Localizer.getInstance().getMessage("lblOK"), declineLabel,
                hasEnoughTargets() && !getSelected().isEmpty(), allowCancel, true);
    }

    /** Whether the number of objects is up to the player, who then has to say when they are done. */
    private boolean severalToChoose() {
        return max > 1 && (min < max || hasEnoughTargets());
    }

    /** The label of the button that chooses nothing, or null when the player has to choose or can only back out of a cost. */
    protected String noneLabel() {
        if (allowCancel && (!forCost || forEffectCost)) {
            return declineLabel != null ? declineLabel : cancelLabel();
        }
        return hasEnoughTargets() && getSelected().isEmpty() ? "Choose none" : null;
    }

    /**
     * TBLD (Brett, 2026-12-29): one main button, never Decline and OK together. A choice that ends with a click has no OK, only the
     * button that chooses nothing, where there is one. Where the player decides how many to choose, that button turns into OK once
     * something is chosen, and Reset is beside it. "Cancel" only backs out of paying a cost.
     */
    private void updateMainButton() {
        final Localizer l = Localizer.getInstance();
        final boolean backsOut = allowCancel && forCost && !forEffectCost;
        final String none = noneLabel();
        final String label;
        final boolean enabled;
        if (severalToChoose() && (none == null || !getSelected().isEmpty())) {
            label = l.getMessage("lblOK");
            enabled = hasEnoughTargets();
        } else {
            label = none == null ? "" : none;
            enabled = none != null;
        }
        getController().getGui().updateButtons(getOwner(), label, backsOut ? l.getMessage("lblCancel") : "", enabled, backsOut, true);
    }

    @Override
    public Boolean resetButton() {
        return severalToChoose() ? !getSelected().isEmpty() : null;
    }

    @Override
    public void reset() {
        if (isFinished() || getSelected().isEmpty()) {
            return;
        }
        getSelected().clear();
        showSelection();
        showMessage();
    }

    @Override
    protected void onCancel() {
        bCancelled = true;
        this.getSelected().clear();
        this.stop();
    }

    /** The main button was pressed with nothing chosen. */
    protected void onNone() {
        onCancel();
    }

    public final boolean hasCancelled() {
        return bCancelled;
    }

    public abstract Collection<T> getSelected();
    public T getFirstSelected() { return Iterables.getFirst(getSelected(), null); }

    @Override
    protected final void onOk() {
        if (getController().separatesAbilityText() && getSelected().isEmpty() && allowCancel && noneLabel() != null) {
            onNone();
            return;
        }
        // The button is disabled until enough is chosen, but a remote client can still send the press
        if (!hasEnoughTargets() || (declineLabel != null && getSelected().isEmpty())) {
            return;
        }
        this.stop();
    }

    public void setMessage(String message0) {
        this.message = message0;
    }

    @Override
    protected Selection getSelection() {
        return Selection.ofChosen(GameEntityView.getEntityCollection(getSelected()));
    }

    public final void setCancelAllowed(boolean allow) {
        this.allowCancel = allow;
    }

    /** TBLD: the label of the button that chooses nothing, for an optional choice (null: "Choose none"). */
    public final void setDeclineLabel(String label) {
        this.declineLabel = label;
    }
}
