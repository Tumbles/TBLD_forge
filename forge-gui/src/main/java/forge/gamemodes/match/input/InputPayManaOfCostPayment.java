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

        // TBLD: when the floating mana covers the whole cost of a spell or ability, it is spent without asking. Not for a payment
        // for an effect (extort, "you may pay", "unless you pay"): mana that was already floating isn't spent unless the player
        // pays; mana they add during the prompt pays as usual (Brett, 2026-11-28).
        // Not for a cost with Phyrexian mana either: the player chooses between life and mana (Brett, 2026-12-12, Twisted Myr
        // with five mana floating); Auto still pays it all with mana.
        if (!effect && !xAsTheyPay && !manaCost.isPaid() && !payer.getManaPool().isEmpty() && !manaCost.containsPhyrexianMana()) {
            List<Mana> test = new ArrayList<>();
            // not a test payment: that one refunds the mana itself and reports nothing about what it spent
            boolean covered = payer.getManaPool().payManaCostFromPool(new ManaCostBeingPaid(manaCost), spellAbility, false, test);
            // the pool now holds only what would be left over
            final boolean choiceMatters = covered && floatingChoiceMatters(payer, test);
            payer.getManaPool().refundMana(test);
            if (covered && !choiceMatters) {
                payer.getManaPool().payManaCostFromPool(manaCost, spellAbility, false, spellAbility.getPayingMana());
            }
        }
    }

    /**
     * TBLD: whether paying from the pool would have to pick which colored floating mana to spend: a generic or hybrid part of the
     * cost was paid with colored mana while floating mana of another color is left over. Then the player pays (pool click or Auto)
     * (Brett, 2026-12-12). Spending only colorless mana, or all of the pool, or mana the cost names exactly, needs no choice.
     */
    private boolean floatingChoiceMatters(final Player payer, final List<Mana> spent) {
        boolean flexible = false;
        for (final forge.card.mana.ManaCostShard shard : manaCost.getUnpaidShards()) {
            if (shard.isGeneric() || shard.isHybrid() || shard.isOr2Generic() || shard.isMultiColor()) {
                flexible = true;
            }
        }
        if (!flexible) {
            return false;
        }
        final List<Mana> left = new ArrayList<>();
        for (final Mana m : payer.getManaPool()) {
            left.add(m);
        }
        for (final Mana u : spent) {
            if (u.getColor() == forge.card.MagicColor.COLORLESS || u.getColor() == forge.card.mana.ManaAtom.COLORLESS) {
                continue;
            }
            for (final Mana m : left) {
                if (m.getColor() != u.getColor()) {
                    return true;
                }
            }
        }
        return false;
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
