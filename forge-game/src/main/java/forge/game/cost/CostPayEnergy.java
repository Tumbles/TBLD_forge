/*
 * Forge: Play Magic: the Gathering.
 * Copyright (C) 2011  Forge Team
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package forge.game.cost;

import com.google.common.base.Strings;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.card.CounterType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;


public class CostPayEnergy extends CostPart {
    /**
     * Serializables need a version ID.
     */
    private static final long serialVersionUID = 1L;
    
    int paidAmount = 0;

    /** The player counter paid: energy, or a TBLD luck counter ("Pay a luck counter", cost {@code PayLuck<N>}). */
    private final CounterType counterType;

    /**
     * Instantiates a new cost pay energy.
     *
     * @param amount
     *            the amount
     */
    public CostPayEnergy(final String amount) {
        this(amount, CounterEnumType.ENERGY);
    }

    public CostPayEnergy(final String amount, final CounterType counterType) {
        this.setAmount(amount);
        this.counterType = counterType;
    }

    public final CounterType getCounterType() {
        return counterType;
    }

    public final boolean isLuck() {
        return counterType.is(CounterEnumType.LUCK);
    }

    @Override
    public int paymentOrder() { return 7; }

    // Paid energy is given back by refund, so a mana ability that pays energy (Servant of the Conduit) can be undone like
    // tapping a land (TBLD, Brett, 2026-11-29)
    @Override
    public boolean isUndoable() { return true; }

    @Override
    public Integer getMaxAmountX(final SpellAbility ability, final Player payer, final boolean effect) {
        return payer.getCounters(counterType);
    }

    /*
     * (non-Javadoc)
     *
     * @see forge.card.cost.CostPart#toString()
     */
    @Override
    public final String toString() {
        final StringBuilder sb = new StringBuilder();
        sb.append("Pay ");
        if (isLuck()) {
            final int n = getAmount().equals("X") ? -1 : Integer.parseInt(getAmount());
            sb.append(n == 1 ? "a luck counter" : (n < 0 ? "X" : String.valueOf(n)) + " luck counters");
            return sb.toString();
        }
        if (getAmount().equals("X")) {
            sb.append("X {E}");
        } else {
            sb.append(Strings.repeat("{E}", Integer.parseInt(getAmount())));
        }
        return sb.toString();
    }

    /*
     * (non-Javadoc)
     *
     * @see forge.card.cost.CostPart#refund(forge.Card)
     */
    @Override
    public final void refund(final Card source) {
        // Really should be activating player
        if (isLuck()) {
            source.getController().addCounterInternal(counterType, this.paidAmount, source.getController(), true, null, null);
            return;
        }
        source.getController().loseEnergy(this.paidAmount * -1);
    }

    /*
     * (non-Javadoc)
     *
     * @see
     * forge.card.cost.CostPart#canPay(forge.card.spellability.SpellAbility,
     * forge.Card, forge.Player, forge.card.cost.Cost)
     */
    @Override
    public final boolean canPay(final SpellAbility ability, final Player payer, final boolean effect) {
        return payer.getCounters(counterType) >= this.getAbilityAmount(ability);
    }

    @Override
    public boolean payAsDecided(Player ai, PaymentDecision decision, SpellAbility ability, final boolean effect) {
        paidAmount = decision.c;
        if (isLuck()) {
            if (ai.getCounters(counterType) < paidAmount) {
                return false;
            }
            ai.subtractCounter(counterType, paidAmount, ai);
            return true;
        }
        return ai.payEnergy(paidAmount, null);
    }

    public <T> T accept(ICostVisitor<T> visitor) {
        return visitor.visit(this);
    }

}
