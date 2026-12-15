package forge.gamemodes.match.input;

import forge.card.mana.ManaAtom;
import forge.card.mana.ManaCostShard;
import forge.game.mana.Mana;
import forge.game.mana.ManaConversionMatrix;
import forge.game.mana.ManaCostBeingPaid;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.localinstance.properties.ForgePreferences;
import forge.model.FModel;
import forge.player.PlayerControllerHuman;
import forge.util.ITriggerEvent;
import forge.util.Localizer;

import java.util.ArrayList;
import java.util.List;

public class InputPayManaOfCostPayment extends InputPayMana {

    /**
     * TBLD (Brett, 2026-11-28): X is paid for as the mana goes in. The cost starts with as much X as the player could pay for
     * ({@code xMost}); they pay the rest of the cost, then as much more mana as they want for X, and press OK, which takes
     * the mana they didn't pay out of X. X is what they paid. Auto pays only the rest of the cost.
     */
    private final boolean xAsTheyPay;
    private final int xMost;
    private volatile boolean autoHolding;

    public InputPayManaOfCostPayment(final PlayerControllerHuman controller, ManaCostBeingPaid cost, SpellAbility spellAbility, Player payer, ManaConversionMatrix matrix, boolean effect) {
        super(controller, spellAbility, payer, effect);
        manaCost = cost;
        xMost = cost.getUnpaidXMana();
        xAsTheyPay = spellAbility.getXPaidAsTheyPay() >= 0 && xMost > 0;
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

        // TBLD rule (Brett, 2026-12-14, after the sixth report): nothing is paid from the mana pool until the player clicks,
        // unless the player has switched Autopay on (default off, Brett 2026-12-15): then the prompt
        // is answered by Auto (floating mana first, then lands and other sources). Not for a payment for an effect (extort, "you may pay", "unless you pay"), nor X as they pay, nor
        // Phyrexian mana (life or mana is their choice): those open the prompt. Mixed floating mana is paid with a best guess.
        if (controller.autoPaysFromPool() && !effect && !xAsTheyPay && !manaCost.isPaid() && !manaCost.containsPhyrexianMana()) {
            List<Mana> test = new ArrayList<>();
            // not a test payment: that one refunds the mana itself and reports nothing about what it spent
            boolean covered = !payer.getManaPool().isEmpty() && payer.getManaPool().payManaCostFromPool(new ManaCostBeingPaid(manaCost), spellAbility, false, test);
            payer.getManaPool().refundMana(test);
            if (!covered) {
                // Brett, 2026-12-15: Autopay is the Auto button pressed for him at every payment prompt: it taps sources too
                autoPayNow();
            } else {
                // Brett, 2026-12-15: with Autopay on, mixed floating mana is paid with the engine's best guess (the AI chooses
                // which floating mana to spend), never a prompt
                final ManaCostBeingPaid toPay = manaCost;
                final SpellAbility sa = spellAbility;
                payer.runWithController(() -> payer.getManaPool().payManaCostFromPool(toPay, sa, false, sa.getPayingMana()),
                        new forge.ai.PlayerControllerAi(payer.getGame(), payer, payer.getOriginalLobbyPlayer()));
            }
        } else if (!effect && !xAsTheyPay && !manaCost.isPaid() && !payer.getManaPool().isEmpty()) {
            payGenericWithFloatingColorless(payer, spellAbility);
        }
    }

    // Brett, 2026-12-15: with Autopay off, a cost of only generic mana that the floating colorless mana alone covers is paid
    // from it, since there is no choice to make. Anything else (a colored part, too little colorless) opens the prompt.
    private void payGenericWithFloatingColorless(final Player payer, final SpellAbility spellAbility) {
        for (final ManaCostShard shard : manaCost.getUnpaidShards()) {
            if (shard != ManaCostShard.GENERIC) {
                return;
            }
        }
        final List<Mana> spent = new ArrayList<>();
        final ManaCostBeingPaid trial = new ManaCostBeingPaid(manaCost);
        while (!trial.isPaid() && payer.getManaPool().tryPayCostWithColor((byte) ManaAtom.COLORLESS, spellAbility, trial, spent)) {
            continue;
        }
        payer.getManaPool().refundMana(spent);
        if (!trial.isPaid()) {
            return;
        }
        while (!manaCost.isPaid() && payer.getManaPool().tryPayCostWithColor((byte) ManaAtom.COLORLESS, spellAbility, manaCost, spellAbility.getPayingMana())) {
            continue;
        }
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

    private int xSoFar() {
        return xMost - manaCost.getUnpaidXMana();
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
                final int notPaid = manaCost.removeUnpaidXMana();
                saPaidFor.setXManaCostPaid(xMost - notPaid);
                onStateChanged();
            }
            return;
        }
        super.onOk();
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

            this.showMessage();
        }
    }

    @Override
    protected void done() {
        saPaidFor.setXPaidAsTheyPay(-1); // the ability keeps its X, but it isn't being paid for any more
        if (this.phyLifeToLose > 0) {
            player.payLife(this.phyLifeToLose, saPaidFor, this.effect);
        }
    }

    @Override
    protected void onCancel() {
        saPaidFor.setXPaidAsTheyPay(-1);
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
        final String x = "X = " + xSoFar();
        return fixed.isPaid() ? x + " (pay more mana to raise it; OK when it is right)" : fixed.toString(false, player.getManaPool()) + " and then more mana for X (" + x + ")";
    }

    private void applyMatrix() {
        if (extraMatrix == null) {
            return;
        }

        player.getManaPool().applyCardMatrix(extraMatrix);
    }
}
