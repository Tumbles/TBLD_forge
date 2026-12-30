package forge.gamemodes.match.input;

import forge.card.mana.ManaAtom;
import forge.card.mana.ManaCostShard;
import forge.game.event.GameEventPlayerStatsChanged;
import forge.game.mana.Mana;
import forge.game.mana.ManaConversionMatrix;
import forge.game.mana.ManaCostBeingPaid;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.localinstance.properties.ForgePreferences;
import forge.model.FModel;
import forge.player.PlayerControllerHuman;
import forge.util.ITriggerEvent;
import forge.util.Localizer;

import java.util.ArrayList;
import java.util.List;

public class InputPayManaOfCostPayment extends InputPayMana {

    /**
     * TBLD (Brett, 2026-11-28): X is paid for as the mana goes in. The cost starts with more X than the player could pay for
     * ({@code xMost}); they pay the rest of the cost, then as much more mana as they want for X, and press OK, which takes
     * the mana they didn't pay out of X. X is what they paid. Auto pays only the rest of the cost. With XX (or more X
     * symbols, {@code xPer}) X goes up only for each whole X paid; on confirming, mana paid towards an X not completed goes
     * back to the mana pool (Brett, 2026-12-29: it must not be lost).
     */
    private final boolean xAsTheyPay;
    private final int xMost;
    private final int xPer;
    private final int xStart;
    private volatile boolean autoHolding;

    public InputPayManaOfCostPayment(final PlayerControllerHuman controller, ManaCostBeingPaid cost, SpellAbility spellAbility, Player payer, ManaConversionMatrix matrix, boolean effect) {
        super(controller, spellAbility, payer, effect);
        manaCost = cost;
        xMost = cost.getUnpaidXMana();
        xAsTheyPay = spellAbility.getXPaidAsTheyPay() >= 0 && xMost > 0;
        xPer = Math.max(1, spellAbility.getPayCosts() == null ? 1 : spellAbility.getPayCosts().getTotalMana().countX());
        xStart = spellAbility.getXManaCostPaid() == null ? 0 : spellAbility.getXManaCostPaid();
        extraMatrix = matrix;
        applyMatrix();

        // CR 118.3c forced cast must use pool mana
        // TODO this introduces a small risk for illegal payments if the human "wastes" enough mana for abilities like Doubling Cube
        if (spellAbility.getPayCosts().isMandatory()) {
            List<Mana> refund = new ArrayList<>();
            mandatory = payer.getManaPool().payManaCostFromPool(new ManaCostBeingPaid(cost), spellAbility, true, refund);
            payer.getManaPool().refundMana(refund);
        }

        // Set Mana cost being paid for SA to be able to reference it later
        player.pushPaidForSA(saPaidFor);
        saPaidFor.setManaCostBeingPaid(manaCost);

        // TBLD rule (Brett, 2026-12-14, after the sixth report): nothing is paid from the mana pool by itself where the player
        // has a choice to make. What is paid before any click, and what the Autopay switch adds, is in payBeforeAnyClick.
        payBeforeAnyClick(controller.autoPaysFromPool());
    }

    /** The cost without the mana for X. */
    private ManaCostBeingPaid withoutX() {
        final ManaCostBeingPaid fixed = new ManaCostBeingPaid(manaCost);
        fixed.removeUnpaidXMana();
        return fixed;
    }

    private boolean xMayBeConfirmed() {
        return xAsTheyPay && withoutX().isPaid();
    }

    /** X so far: the X the cost started with, less each X not wholly paid (a cost reduction such as Harness counts as paid). */
    private int xSoFar() {
        return xStart - (manaCost.getUnpaidXMana() + xPer - 1) / xPer;
    }

    /** How much of the mana paid for X makes no whole X (XX with three mana paid for X: one). */
    private int xPartial() {
        final int unpaid = manaCost.getUnpaidXMana();
        return unpaid % xPer == 0 ? 0 : xPer - unpaid % xPer;
    }

    @Override
    protected boolean isAlreadyPaid() {
        return !autoHolding && super.isAlreadyPaid();
    }

    @Override
    protected String mainButtonLabel() {
        return xMayBeConfirmed() ? "Confirm X = " + xSoFar() : super.mainButtonLabel();
    }

    @Override
    protected boolean mainButtonEnabled(final boolean autoPayable) {
        return xMayBeConfirmed() ? xSoFar() >= spellAbilityMinX() : super.mainButtonEnabled(autoPayable);
    }

    private int spellAbilityMinX() {
        return Math.max(0, saPaidFor.getXPaidAsTheyPay());
    }

    @Override
    protected void onOk() {
        if (xMayBeConfirmed()) {
            if (xSoFar() >= spellAbilityMinX()) {
                confirmX();
                onStateChanged();
            }
            return;
        }
        super.onOk();
    }

    /** X is what has been paid for it. */
    private void confirmX() {
        final int x = xSoFar();
        refundPartialX(xPartial());
        manaCost.removeUnpaidXMana();
        saPaidFor.setXManaCostPaid(x);
    }

    /** With nothing left that could raise X, X is confirmed without a click. */
    @Override
    protected void onStateChanged() {
        if (!autoHolding && xMayBeConfirmed() && manaCost.getUnpaidXMana() > 0 && xPartial() == 0 && xSoFar() >= spellAbilityMinX()
                && nothingLeftToPayWith()) {
            confirmX();
        }
        super.onStateChanged();
    }

    private boolean nothingLeftToPayWith() {
        return player.getManaPool().isEmpty() && !mayDelve() && !mayTapToPay() && !getController().hasPlayableManaAbility();
    }

    /** Gives the last {@code n} mana paid (the mana for an X not completed: X is paid last) back to the mana pool. */
    private void refundPartialX(int n) {
        final List<Mana> paid = saPaidFor.getPayingMana();
        final List<Mana> back = new ArrayList<>();
        while (n-- > 0 && !paid.isEmpty()) {
            back.add(paid.remove(paid.size() - 1));
        }
        if (!back.isEmpty()) {
            player.getManaPool().addMana(back);
        }
    }

    @Override
    protected int holdBackFromAuto() {
        if (!xAsTheyPay) {
            return 0;
        }
        autoHolding = true;
        return manaCost.removeUnpaidXMana();
    }

    @Override
    protected void restoreAfterAuto(final int held) {
        if (xAsTheyPay) {
            manaCost.addUnpaidXMana(held);
            autoHolding = false;
        }
    }

    /** A cost already paid from the pool ends the input without showing its prompt and buttons. */
    @Override
    public void showMessage() {
        if (!isFinished() && manaCost.isPaid()) {
            onStateChanged();
            return;
        }
        super.showMessage();
    }

    private static final long serialVersionUID = 3467312982164195091L;
    private ManaConversionMatrix extraMatrix;

    @Override
    protected final void onPlayerSelected(Player selected, final ITriggerEvent triggerEvent) {
        if (player == selected) {
            if (player.canPayLife(this.phyLifeToLose + 2, this.effect, saPaidFor)) {
                if (manaCost.payPhyrexian()) {
                    saPaidFor.setSpendPhyrexianMana(true);
                    this.phyLifeToLose += 2;
                } else if (player.hasKeyword("PayLifeInsteadOf:B") && manaCost.hasAnyKind(ManaAtom.BLACK)) {
                    manaCost.decreaseShard(ManaCostShard.BLACK, 1);
                    this.phyLifeToLose += 2;
                }
            }
            showLifeBeingPaid();

            this.showMessage();
        }
    }

    /** TBLD: both players see the life total drop as the life is chosen. */
    private void showLifeBeingPaid() {
        player.setLifeBeingPaid(phyLifeToLose);
        game.fireEvent(new GameEventPlayerStatsChanged(player));
        // Sent now: events would wait for the next change of input or priority, after the payment
        for (final Player p : game.getPlayers()) {
            if (p.getController() instanceof PlayerControllerHuman human && human.getGui() instanceof ProtocolGuiGame gui) {
                gui.updateGameView();
            }
        }
    }

    @Override
    protected void done() {
        saPaidFor.setDelvedWhilePaying(delved);
        saPaidFor.setXPaidAsTheyPay(-1); // the ability keeps its X, but it isn't being paid for any more
        if (this.phyLifeToLose > 0) {
            player.setLifeBeingPaid(0);
            player.payLife(this.phyLifeToLose, saPaidFor, this.effect);
        }
    }

    @Override
    protected void onCancel() {
        saPaidFor.setXPaidAsTheyPay(-1);
        if (phyLifeToLose > 0) {
            phyLifeToLose = 0;
            showLifeBeingPaid();
        }
        untapTappedToPay();
        stop();
    }

    @Override
    protected String getMessage() { 
        final String displayMana = xAsTheyPay ? xDisplay() : manaCost.toString(false, player.getManaPool());
        final StringBuilder msg = new StringBuilder();
        final Localizer localizer = Localizer.getInstance();

        applyMatrix();

        if (messagePrefix != null) {
            msg.append(messagePrefix).append("\n");
        }
        if (!getController().separatesAbilityText() && FModel.getPreferences().getPrefBoolean(ForgePreferences.FPref.UI_DETAILED_SPELLDESC_IN_PROMPT)) {
            if (saPaidFor.isSpell()) {
                msg.append(saPaidFor.getStackDescription().replace("(Targeting ERROR)", "")).append("\n\n");
            } else {
                msg.append(saPaidFor.getHostCard()).append(" - ").append(saPaidFor.toString()).append("\n\n");
            }
        }
        msg.append(localizer.getMessage("lblPayManaCost")).append(" ").append(displayMana);
        if (mayDelve()) {
            msg.append(", or exile cards from your graveyard");
        }
        if (this.phyLifeToLose > 0) {
            msg.append(" ").append(String.format(localizer.getMessage("lblLifePaidForPhyrexianMana"), this.phyLifeToLose));
        }

        boolean isLifeInsteadBlack = player.hasKeyword("PayLifeInsteadOf:B") && manaCost.hasAnyKind(ManaAtom.BLACK);

        if (manaCost.containsPhyrexianMana() || isLifeInsteadBlack) {
            StringBuilder sb = new StringBuilder();
            if (manaCost.containsPhyrexianMana() && !isLifeInsteadBlack) {
                sb.append(localizer.getMessage("lblClickOnYourLifeTotalToPayLifeForPhyrexianMana"));
            } else if (!manaCost.containsPhyrexianMana() && isLifeInsteadBlack) {
                sb.append(localizer.getMessage("lblClickOnYourLifeTotalToPayLifeForBlackMana"));
            } else if (manaCost.containsPhyrexianMana() && isLifeInsteadBlack) {
                sb.append(localizer.getMessage("lblClickOnYourLifeTotalToPayLifeForPhyrexianOrBlackMana"));
            }
            msg.append("\n(").append(sb).append(")");
        }

        return msg.toString();
    }

    /** What is left to pay while X is paid for as the mana goes in. */
    private String xDisplay() {
        final ManaCostBeingPaid fixed = withoutX();
        final int partial = xPartial();
        final String x = "X = " + xSoFar() + (partial > 0 ? " (" + (xPer - partial) + " more mana for X = " + (xSoFar() + 1) + ")" : "");
        return fixed.isPaid() ? x + " (pay more mana to raise it; OK when it is right)" : fixed.toString(false, player.getManaPool()) + " and then more mana for X (" + x + ")";
    }

    private void applyMatrix() {
        if (extraMatrix == null) {
            return;
        }

        player.getManaPool().applyCardMatrix(extraMatrix);
    }
}
