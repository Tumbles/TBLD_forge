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
package forge.game.mana;

import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import forge.card.ColorSet;
import forge.card.MagicColor;
import forge.card.mana.IParserManaCost;
import forge.card.mana.ManaAtom;
import forge.card.mana.ManaCost;
import forge.card.mana.ManaCostShard;
import forge.util.IterableUtil;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.Map.Entry;
import java.util.function.Predicate;

/**
 * <p>
 * ManaCostBeingPaid class.
 * </p>
 * 
 * @author Forge
 * @version $Id$
 */
public class ManaCostBeingPaid {
    private class ManaCostBeingPaidIterator implements IParserManaCost {
        private Iterator<ManaCostShard> mch;
        private ManaCostShard nextShard = null;
        private int remainingShards = 0;
        private boolean hasSentX = false;

        public ManaCostBeingPaidIterator() {
            mch = unpaidShards.keySet().iterator();
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        @Override
        public ManaCostShard next() {
            if (remainingShards == 0) {
                throw new UnsupportedOperationException("All shards were depleted, call hasNext()");
            }
            remainingShards--;
            return nextShard;
        }

        @Override
        public boolean hasNext() {
            if (remainingShards > 0) { return true; }
            if (!hasSentX) {
                if (nextShard != ManaCostShard.X && cntX > 0) {
                    nextShard = ManaCostShard.X;
                    remainingShards = cntX;
                    return true;
                }
                else {
                    hasSentX = true;
                }
            }
            if (!mch.hasNext()) { return false; }

            nextShard = mch.next();
            if (nextShard == ManaCostShard.GENERIC) {
                return this.hasNext(); // skip generic
            }
            remainingShards = unpaidShards.get(nextShard).totalCount;
            return true;
        }

        @Override
        public int getTotalGenericCost() {
            ShardCount c = unpaidShards.get(ManaCostShard.GENERIC);
            if (c == null) {
                return unpaidShards.isEmpty() && cntX == 0 ? -1 : 0;
            }
            return c.totalCount;
        }
    }

    private class ShardCount {
        private int xCount;
        private int totalCount;

        private ShardCount() {
        }
        private ShardCount(ShardCount copy) {
            xCount = copy.xCount;
            totalCount = copy.totalCount;
        }

        @Override
        public String toString() {
            return "{x=" + xCount + " total=" + totalCount + "}";
        }
    }

    private final Map<ManaCostShard, ShardCount> unpaidShards = new EnumMap<>(ManaCostShard.class);
    private Map<String, Integer> xManaCostPaidByColor;
    private byte sunburstMap = 0;
    private int cntX = 0;
    // TBLD: {2/C} symbols that generic mana was paid into: one mana (1 more is owed, counted as generic) or both. Colored mana
    // that covers such a symbol by itself takes it back, and the generic mana goes to what is still unpaid
    private final List<ManaCostShard> halfPaid = new ArrayList<>();
    private final List<ManaCostShard> paidByGeneric = new ArrayList<>();

    /**
     * Copy constructor
     * @param manaCostBeingPaid
     */
    public ManaCostBeingPaid(ManaCostBeingPaid manaCostBeingPaid) {
        for (Entry<ManaCostShard, ShardCount> m : manaCostBeingPaid.unpaidShards.entrySet()) {
            unpaidShards.put(m.getKey(), new ShardCount(m.getValue()));
        }
        if (manaCostBeingPaid.xManaCostPaidByColor != null) {
            xManaCostPaidByColor = Maps.newHashMap(manaCostBeingPaid.xManaCostPaidByColor);
        }
        sunburstMap = manaCostBeingPaid.sunburstMap;
        cntX = manaCostBeingPaid.cntX;
        halfPaid.addAll(manaCostBeingPaid.halfPaid);
        paidByGeneric.addAll(manaCostBeingPaid.paidByGeneric);
    }

    public ManaCostBeingPaid(ManaCost manaCost) {
        if (manaCost == null) { return; }
        for (ManaCostShard shard : manaCost) {
            if (shard == ManaCostShard.X) {
                cntX++;
            } else {
                increaseShard(shard, 1, false);
            }
        }
        increaseGenericMana(manaCost.getGenericCost());
    }

    public Map<String, Integer> getXManaCostPaidByColor() {
        return xManaCostPaidByColor;
    }

    public final int getSunburst() {
        return ColorSet.fromMask(sunburstMap).countColors();
    }

    public final byte getColorsPaid() {
        return sunburstMap;
    }

    public final boolean containsPhyrexianMana() {
        for (ManaCostShard shard : unpaidShards.keySet()) {
            if (shard.isPhyrexian()) {
                return true;
            }
        }
        return false;
    }

    public final boolean containsOnlyPhyrexianMana() {
        for (ManaCostShard shard : unpaidShards.keySet()) {
            if (!shard.isPhyrexian()) {
                return false;
            }
        }
        return true;
    }

    public final boolean payPhyrexian() {
        ManaCostShard phy = null;
        for (ManaCostShard mcs : unpaidShards.keySet()) {
            if (mcs.isPhyrexian()) {
                phy = mcs;
                break;
            }
        }

        if (phy == null) {
            return false;
        }

        decreaseShard(phy, 1);
        return true;
    }

    // takes a Short Color and returns true if it exists in the mana cost.
    // Easier for split costs
    public final boolean needsColor(final byte colorMask, final ManaPool pool) {
        for (ManaCostShard shard : unpaidShards.keySet()) {
            if (shard == ManaCostShard.GENERIC) {
                continue;
            }
            if (shard.isOr2Generic()) {
                if ((shard.getColorMask() & colorMask) != 0) {
                    return true;
                }
            }
            else if (pool.canPayForShardWithColor(shard, colorMask)) {
                return true;
            }
        }
        return genericPaidSymbol(pool.getPossibleColorUses(colorMask)) != null;
    }

    // isNeeded(String) still used by the Computer, might have problems activating Snow abilities
    public final boolean isAnyPartPayableWith(byte colorMask, final ManaPool pool) {
        for (ManaCostShard shard : unpaidShards.keySet()) {
            if (pool.canPayForShardWithColor(shard, colorMask)) {
                return true;
            }
        }
        return genericPaidSymbol(pool.getPossibleColorUses(colorMask)) != null;
    }

    public final boolean isNeeded(final Mana paid, final ManaPool pool) {
        for (ManaCostShard shard : unpaidShards.keySet()) {
            if (canBePaidWith(shard, paid, pool, xManaCostPaidByColor)) {
                return true;
            }
        }
        final ManaCostShard covered = genericPaidSymbol(pool.getPossibleColorUses(paid.getColor()));
        return covered != null && canBePaidWith(covered, paid, pool, xManaCostPaidByColor);
    }

    public final boolean isPaid() {
        return unpaidShards.isEmpty();
    }

    public final void setXManaCostPaid(final int xPaid, final String xColor) {
        int xCost = xPaid * cntX;
        cntX = 0;

        ManaCostShard shard;
        if (StringUtils.isEmpty(xColor)) {
            shard = ManaCostShard.GENERIC;
        } else {
            shard = ManaCostShard.parseNonGeneric(xColor);
        }
        increaseShard(shard, xCost, true);
    }

    public final void increaseGenericMana(final int toAdd) {
        increaseShard(ManaCostShard.GENERIC, toAdd, false);
    }
    public final void increaseShard(final ManaCostShard shard, final int toAdd) {
        increaseShard(shard, toAdd, false);
    }
    private void increaseShard(final ManaCostShard shard, final int toAdd, final boolean forX) {
        if (toAdd <= 0) { return; }

        ShardCount sc = unpaidShards.computeIfAbsent(shard, k -> new ShardCount());
        if (forX) {
            sc.xCount += toAdd;
        }
        sc.totalCount += toAdd;
    }

    public final void decreaseGenericMana(final int manaToSubtract) {
        decreaseShard(ManaCostShard.GENERIC, manaToSubtract);
    }

    public final void decreaseShard(final ManaCostShard shard, final int manaToSubtract) {
        if (manaToSubtract <= 0) {
            return;
        }

        ShardCount sc = unpaidShards.get(shard);
        if (sc == null) {
            // only special rules for Mono Color Shards and for Generic
            if (!shard.isMonoColor() && shard != ManaCostShard.GENERIC) {
                return;
            }
            int otherSubtract = manaToSubtract;
            List<ManaCostShard> toRemove = Lists.newArrayList();

            //TODO move that for parts into extra function if able

            // try to remove multicolored hybrid shards
            // for that, this shard need to be mono colored
            if (shard.isMonoColor()) {
                for (Entry<ManaCostShard, ShardCount> e : unpaidShards.entrySet()) {
                    final ManaCostShard eShard = e.getKey();
                    sc = e.getValue();
                    if (eShard != ManaCostShard.COLORED_X && eShard.isOfKind(shard.getShard()) && eShard.isMultiColor()) {
                        if (otherSubtract >= sc.totalCount) {
                            otherSubtract -= sc.totalCount;
                            sc.xCount = sc.totalCount = 0;
                            toRemove.add(eShard);
                        } else {
                            sc.totalCount -= otherSubtract;
                            if (sc.xCount > sc.totalCount) {
                                sc.xCount = sc.totalCount;
                            }
                            // nothing more left in otherSubtract
                            break;
                        }
                    }
                }

                // try to remove 2 generic hybrid shards with colored shard
                for (Entry<ManaCostShard, ShardCount> e : unpaidShards.entrySet()) {
                    final ManaCostShard eShard = e.getKey();
                    sc = e.getValue();
                    if (eShard.isOfKind(shard.getShard()) && eShard.isOr2Generic()) {
                        if (otherSubtract >= sc.totalCount) {
                            otherSubtract -= sc.totalCount;
                            sc.xCount = sc.totalCount = 0;
                            toRemove.add(eShard);
                        } else {
                            sc.totalCount -= otherSubtract;
                            if (sc.xCount > sc.totalCount) {
                                sc.xCount = sc.totalCount;
                            }
                            // nothing more left in otherSubtract
                            break;
                        }
                    }
                }

                // try to remove colorless hybrid shards with colored shard
                for (Entry<ManaCostShard, ShardCount> e : unpaidShards.entrySet()) {
                    final ManaCostShard eShard = e.getKey();
                    sc = e.getValue();
                    if (eShard.isOfKind(shard.getShard()) && eShard.isColorless()) {
                        if (otherSubtract >= sc.totalCount) {
                            otherSubtract -= sc.totalCount;
                            sc.xCount = sc.totalCount = 0;
                            toRemove.add(eShard);
                        } else {
                            sc.totalCount -= otherSubtract;
                            if (sc.xCount > sc.totalCount) {
                                sc.xCount = sc.totalCount;
                            }
                            // nothing more left in otherSubtract
                            break;
                        }
                    }
                }

                // try to remove phyrexian shards with colored shard
                for (Entry<ManaCostShard, ShardCount> e : unpaidShards.entrySet()) {
                    final ManaCostShard eShard = e.getKey();
                    sc = e.getValue();
                    if (eShard.isOfKind(shard.getShard()) && eShard.isPhyrexian()) {
                        if (otherSubtract >= sc.totalCount) {
                            otherSubtract -= sc.totalCount;
                            sc.xCount = sc.totalCount = 0;
                            toRemove.add(eShard);
                        } else {
                            sc.totalCount -= otherSubtract;
                            if (sc.xCount > sc.totalCount) {
                                sc.xCount = sc.totalCount;
                            }
                            // nothing more left in otherSubtract
                            break;
                        }
                    }
                }
            } else if (shard == ManaCostShard.GENERIC) {
                // try to remove 2 generic hybrid shards WITH generic shard
                int shardAmount = otherSubtract / 2;
                for (Entry<ManaCostShard, ShardCount> e : unpaidShards.entrySet()) {
                    final ManaCostShard eShard = e.getKey();
                    sc = e.getValue();
                    if (eShard.isOr2Generic()) {
                        if (shardAmount >= sc.totalCount) {
                            shardAmount -= sc.totalCount;
                            otherSubtract -= sc.totalCount * 2;
                            sc.xCount = sc.totalCount = 0;
                            toRemove.add(eShard);
                        } else {
                            sc.totalCount -= shardAmount;
                            if (sc.xCount > sc.totalCount) {
                                sc.xCount = sc.totalCount;
                            }
                            // nothing more left in otherSubtract
                            break;
                        }
                    } else if (sc.xCount > 0) { // X part that can only be paid by specific color
                        if (otherSubtract >= sc.xCount) {
                            otherSubtract -= sc.xCount;
                            sc.totalCount -= sc.xCount;
                            sc.xCount = 0;
                            if (sc.totalCount == 0) {
                                toRemove.add(eShard);
                            }
                        } else {
                            sc.totalCount -= otherSubtract;
                            sc.xCount -= otherSubtract;
                            // nothing more left in otherSubtract
                            break;
                        }
                    }
                }
            }

            unpaidShards.keySet().removeAll(toRemove);
            //System.out.println("Tried to subtract a " + shard.toString() + " shard that is not present in this ManaCostBeingPaid");
            return;
        }

        int difference = manaToSubtract - sc.totalCount;

        if (manaToSubtract >= sc.totalCount) {
            sc.xCount = 0;
            sc.totalCount = 0;
            unpaidShards.remove(shard);
            // try to remove difference from the rest
            this.decreaseShard(shard, difference);
            return;
        }

        sc.totalCount -= manaToSubtract;
        if (sc.xCount > sc.totalCount) {
            sc.xCount = sc.totalCount; //only decrease xCount if it would otherwise be greater than totalCount
        }
    }

    /** TBLD: how much of what is still unpaid is for X (X is paid last, after the rest of the cost). */
    public final int getUnpaidXMana() {
        int unpaid = 0;
        for (final ShardCount sc : unpaidShards.values()) {
            unpaid += Math.min(sc.xCount, sc.totalCount);
        }
        return unpaid;
    }

    /** TBLD: takes the unpaid mana for X out of the cost, and says how much it was. */
    public final int removeUnpaidXMana() {
        int removed = 0;
        for (final Iterator<ShardCount> it = unpaidShards.values().iterator(); it.hasNext();) {
            final ShardCount sc = it.next();
            final int x = Math.min(sc.xCount, sc.totalCount);
            sc.totalCount -= x;
            sc.xCount = 0;
            removed += x;
            if (sc.totalCount <= 0) {
                it.remove();
            }
        }
        return removed;
    }

    /** TBLD: puts mana for X back into the cost (generic). */
    public final void addUnpaidXMana(final int toAdd) {
        increaseShard(ManaCostShard.GENERIC, toAdd, true);
    }

    public final int getGenericManaAmount() {
        ShardCount sc = unpaidShards.get(ManaCostShard.GENERIC);
        if (sc != null) {
            return sc.totalCount;
        }
        return 0;
    }

    /**
     * <p>
     * addMana.
     * </p>
     * 
     * @param mana
     *            a {@link java.lang.String} object.
     * @return a boolean.
     */
    public final boolean ai_payMana(final String mana, final ManaPool pool) {
        final byte colorMask = ManaAtom.fromName(mana);
        if (!this.isAnyPartPayableWith(colorMask, pool)) {
            //System.out.println("ManaCost : addMana() error, mana not needed - " + mana);
            return false;
            //throw new RuntimeException("ManaCost : addMana() error, mana not needed - " + mana);
        }

        Predicate<ManaCostShard> predCanBePaid = ms -> {
            // Check Colored X and see if the color is already used
            if (ms == ManaCostShard.COLORED_X && !canColoredXShardBePaidByColor(MagicColor.toShortString(colorMask), xManaCostPaidByColor)) {
                return false;
            }
            return pool.canPayForShardWithColor(ms, colorMask);
        };

        return tryPayMana(colorMask, IterableUtil.filter(unpaidShards.keySet(), predCanBePaid), pool.getPossibleColorUses(colorMask)) != null;
    }

    /**
     * <p>
     * addMana.
     * </p>
     * 
     * @param mana
     *            a {@link forge.game.mana.Mana} object.
     * @return a boolean.
     */
    public final boolean payMana(final Mana mana, final ManaPool pool) {
        if (!this.isNeeded(mana, pool)) {
            throw new RuntimeException("ManaCost : addMana() error, mana not needed - " + mana);
        }

        Predicate<ManaCostShard> predCanBePaid = ms -> canBePaidWith(ms, mana, pool, xManaCostPaidByColor);

        byte inColor = mana.getColor();
        byte outColor = pool.getPossibleColorUses(inColor);
        return tryPayMana(inColor, IterableUtil.filter(unpaidShards.keySet(), predCanBePaid), outColor) != null;
    }
    
    /** TBLD: pays one unpaid {@code shard} with {@code mana}, whatever the other shards are; false when the mana can't pay it. */
    public final boolean payManaToShard(final ManaCostShard shard, final Mana mana, final ManaPool pool) {
        if (!unpaidShards.containsKey(shard) || !canBePaidWith(shard, mana, pool, xManaCostPaidByColor)) {
            return false;
        }
        return tryPayMana(mana.getColor(), Collections.singletonList(shard), pool.getPossibleColorUses(mana.getColor())) != null;
    }

    /** TBLD: takes the unpaid shards {@code which} accepts out of this cost (X parts too), to go back with {@link #putBack}. */
    public final ManaCostBeingPaid takeOut(final Predicate<ManaCostShard> which) {
        final ManaCostBeingPaid out = new ManaCostBeingPaid(ManaCost.ZERO);
        for (final Iterator<Entry<ManaCostShard, ShardCount>> it = unpaidShards.entrySet().iterator(); it.hasNext();) {
            final Entry<ManaCostShard, ShardCount> e = it.next();
            if (which.test(e.getKey())) {
                out.unpaidShards.put(e.getKey(), e.getValue());
                it.remove();
            }
        }
        return out;
    }

    /** TBLD: puts back what {@link #takeOut} took out. */
    public final void putBack(final ManaCostBeingPaid out) {
        for (final Entry<ManaCostShard, ShardCount> e : out.unpaidShards.entrySet()) {
            final ShardCount sc = unpaidShards.computeIfAbsent(e.getKey(), k -> new ShardCount());
            sc.totalCount += e.getValue().totalCount;
            sc.xCount += e.getValue().xCount;
        }
        out.unpaidShards.clear();
    }

    public final ManaCostShard payManaViaConvoke(final byte color) {
        Predicate<ManaCostShard> predCanBePaid = ms -> !ms.isSnow() && !ms.isColorless() && ms.canBePaidWithManaOfColor(color);
        return tryPayMana(color, IterableUtil.filter(unpaidShards.keySet(), predCanBePaid), (byte)0xFF);
    }

    public ManaCostShard getShardToPayByPriority(Iterable<ManaCostShard> payableShards, byte possibleUses) {
        List<ManaCostShard> choice = Lists.newArrayList();
        int priority = Integer.MIN_VALUE;
        for (ManaCostShard toPay : payableShards) {
            // if m is a better to pay than choice
            int toPayPriority = getPayPriority(toPay, possibleUses);
            if (toPayPriority > priority) {
                priority = toPayPriority;
                choice.clear();
            }
            if (toPayPriority == priority) {
                choice.add(toPay);
            }
        }
        if (choice.isEmpty()) {
            return null;
        }

        return Iterables.getFirst(choice, null);
    }

    private ManaCostShard tryPayMana(final byte colorMask, Iterable<ManaCostShard> payableShards, byte possibleUses) {
        ManaCostShard chosenShard = getShardToPayByPriority(payableShards, possibleUses);
        if (chosenShard == null || chosenShard == ManaCostShard.GENERIC
                || chosenShard.isOr2Generic() && (chosenShard.getColorMask() & possibleUses) == 0) {
            // This mana would only count as generic here, but may cover a whole symbol generic mana was paid into
            final ManaCostShard covered = genericPaidSymbol(possibleUses);
            if (covered != null) {
                takeBackGeneric(covered);
                this.sunburstMap |= colorMask;
                return covered;
            }
        }
        if (chosenShard == null) {
            return null;
        }
        ShardCount sc = unpaidShards.get(chosenShard);
        if (sc != null && sc.xCount > 0) {
            //if there's any X part of the cost for the chosen shard, pay it off first and track what color was spent to pay X
            sc.xCount--;
            String color = MagicColor.toShortString(colorMask);
            if (xManaCostPaidByColor == null) {
                xManaCostPaidByColor = Maps.newHashMap();
            }
            xManaCostPaidByColor.merge(color, 1, Integer::sum);
        }

        decreaseShard(chosenShard, 1);
        if (chosenShard.isOr2Generic() && ( 0 == (chosenShard.getColorMask() & possibleUses) )) {
            this.increaseGenericMana(1);
            halfPaid.add(chosenShard);
        } else if (chosenShard == ManaCostShard.GENERIC) {
            completeHalfPaid();
        }

        this.sunburstMap |= colorMask;
        return chosenShard;
    }

    /** TBLD: a symbol generic mana was paid into that mana of {@code colorUses} covers by itself, or null. */
    private ManaCostShard genericPaidSymbol(final byte colorUses) {
        if (unpaidShards.isEmpty()) {
            return null;
        }
        for (final List<ManaCostShard> symbols : Arrays.asList(halfPaid, paidByGeneric)) {
            for (final ManaCostShard shard : symbols) {
                if ((shard.getColorMask() & colorUses) != 0) {
                    return shard;
                }
            }
        }
        return null;
    }

    /** TBLD: colored mana covers {@code shard}; the generic mana that was in it pays other parts of the cost. */
    private void takeBackGeneric(final ManaCostShard shard) {
        final int freed;
        if (halfPaid.remove(shard)) {
            decreaseShard(ManaCostShard.GENERIC, 1); // what was still owed for it
            freed = 1;
        } else {
            paidByGeneric.remove(shard);
            freed = 2;
        }
        for (int i = 0; i < freed; i++) {
            if (getGenericManaAmount() > 0) {
                decreaseShard(ManaCostShard.GENERIC, 1);
                completeHalfPaid();
                continue;
            }
            for (final ManaCostShard other : unpaidShards.keySet()) {
                if (other.isOr2Generic()) {
                    decreaseShard(other, 1);
                    increaseGenericMana(1);
                    halfPaid.add(other);
                    break;
                }
            }
        }
    }

    /** TBLD: generic mana just paid completes a half paid symbol first. */
    private void completeHalfPaid() {
        if (!halfPaid.isEmpty()) {
            paidByGeneric.add(halfPaid.remove(0));
        }
    }

    // A shard that fewer kinds of payment can pay goes first (Brett, 2026-12-15): {C} before {C/W}, generic before {1/P}
    private static int getPayPriority(final ManaCostShard bill, final byte paymentColor) {
        if (bill == ManaCostShard.GENERIC) {
            return 2;
        }
        if (bill == ManaCostShard.GENERIC_P) {
            return 0; // TBLD: one mana of any type or 2 life; generic mana accepts less
        }
        if (bill == ManaCostShard.COLORLESS) {
            return 10; // only colorless mana; ties go to the first shard declared, which is {C} ahead of the {C/W} kind
        }

        if (bill.isMonoColor()) {
            if (bill.isOr2Generic()) {
                // The generic portion of a 2/Colored mana, should be lower priority than generic mana
                return !ColorSet.fromMask(bill.getColorMask() & paymentColor).isColorless() ? 9 : 1;
            }
            if (bill.isPhyrexian()) {
                return 8;
            }
            return 10;
        }
        return 5;
    }

    public static boolean canColoredXShardBePaidByColor(String color, Map<String, Integer> xManaCostPaidByColor) {
        if (xManaCostPaidByColor != null && xManaCostPaidByColor.get(color) != null) {
            return false;
        }
        return true;
    }

    private static boolean canBePaidWith(final ManaCostShard shard, final Mana mana, final ManaPool pool, Map<String, Integer> xManaCostPaidByColor) {
        if (shard.isSnow() && !mana.isSnow()) {
            return false;
        }
        if (mana.isRestricted() && !mana.getManaAbility().meetsManaShardRestrictions(shard, mana.getColor())) {
        	return false;
        }

        // snow can be paid for any color
        if (shard.getColorMask() != 0 && mana.isSnow() && pool.isSnowForColor()) {
            return true;
        }

        // Check Colored X and see if the color is already used
        if (shard == ManaCostShard.COLORED_X && !canColoredXShardBePaidByColor(MagicColor.toShortString(mana.getColor()), xManaCostPaidByColor)) {
            return false;
        }

        byte color = mana.getColor();
        return pool.canPayForShardWithColor(shard, color);
    }

    public final void addManaCost(final ManaCost extra) {
        for (ManaCostShard shard : extra) {
            if (shard == ManaCostShard.X) {
                cntX++;
            } else {
                increaseShard(shard, 1, false);
            }
        }
        increaseGenericMana(extra.getGenericCost());
    }

    public final void subtractManaCost(final ManaCost subThisManaCost) {
        for (ManaCostShard shard : subThisManaCost) {
            if (shard == ManaCostShard.X) {
                cntX--;
            }
            else if (unpaidShards.containsKey(shard)) {
                decreaseShard(shard, 1);
            }
            else {
                decreaseGenericMana(shard.getCmc());
            }
        }
        decreaseGenericMana(subThisManaCost.getGenericCost());
    }

    /**
     * To string.
     * 
     * @param addX
     *            the add x
     * @return the string
     */
    public final String toString(final boolean addX, final ManaPool pool) {
        // Boolean addX used to add Xs into the returned value
        final StringBuilder sb = new StringBuilder();

        // TODO Prepend a line about paying with any type/color if available
        if (addX) {
            for (int i = 0; i < this.getXcounter(); i++) {
                sb.append("{X}");
            }
        }

        int nGeneric = getGenericManaAmount();
        List<ManaCostShard> shards = Lists.newArrayList(unpaidShards.keySet());

        if (nGeneric > 0) {
            if (nGeneric <= 20) {
                sb.append("{").append(nGeneric).append("}");
            }
            else { //if no mana symbol exists for generic amount, use combination of symbols for each digit
                String genericStr = String.valueOf(nGeneric);
                for (int i = 0; i < genericStr.length(); i++) {
                    sb.append("{").append(genericStr.charAt(i)).append("}");
                }
            }
        }

        // Sort the keys to get a deterministic ordering.
        Collections.sort(shards);
        for (ManaCostShard shard : shards) {
            if (shard == ManaCostShard.GENERIC) {
                continue;
            }
            
            final String str = shard.toString();
            final int count = unpaidShards.get(shard).totalCount;
            for (int i = 0; i < count; i++) {
                sb.append(str);
            }
        }

        return sb.length() == 0 ? "0" : sb.toString();
    }

    /** {@inheritDoc} */
    @Override
    public final String toString() {
        return this.toString(true, null);
    }

    /**
     * <p>
     * getConvertedManaCost.
     * </p>
     * 
     * @return a int.
     */
    public final int getConvertedManaCost() {
        int cmc = 0;

        for (final Entry<ManaCostShard, ShardCount> s : this.unpaidShards.entrySet()) {
            cmc += s.getKey().getCmc() * s.getValue().totalCount;
        }
        return cmc;
    }

    public ManaCost toManaCost() {
        return new ManaCost(new ManaCostBeingPaidIterator());
    }

    public final int getXcounter() {
        return cntX;
    }

    public final List<ManaCostShard> getUnpaidShards() {
        List<ManaCostShard> result = new ArrayList<>();
        for (Entry<ManaCostShard, ShardCount> kv : unpaidShards.entrySet()) {
           for (int i = kv.getValue().totalCount; i > 0; i--) {
               result.add(kv.getKey());
           }
        }
        for (int i = cntX; i > 0; i--) {
            result.add(ManaCostShard.X);
        }
        return result;
    }

    public final void removeGenericMana() {
        unpaidShards.remove(ManaCostShard.GENERIC);
    }

    public Iterable<ManaCostShard> getDistinctShards() {
        return unpaidShards.keySet();
    }

    public int getUnpaidShards(ManaCostShard key) {
        ShardCount sc = unpaidShards.get(key);
        if (sc != null) {
            return sc.totalCount;
        }
        return 0;
    }

    public final byte getUnpaidColors() {
        byte result = 0;
        for (ManaCostShard s : unpaidShards.keySet()) {
            result |= s.getColorMask();
        }
        if (!unpaidShards.isEmpty()) {
            for (final ManaCostShard s : halfPaid) { result |= s.getColorMask(); }
            for (final ManaCostShard s : paidByGeneric) { result |= s.getColorMask(); }
        }
        return result;
    }

    public boolean hasAnyKind(int kind) {
        for (Map.Entry<ManaCostShard, ShardCount> e : unpaidShards.entrySet()) {
            if (e.getKey().isOfKind(kind) && e.getValue().totalCount > e.getValue().xCount) {
                return true;
            }
        }
        return false;
    }
}
