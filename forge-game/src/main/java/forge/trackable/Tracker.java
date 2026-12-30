package forge.trackable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Lists;
import com.google.common.collect.Table;

import forge.trackable.TrackableTypes.TrackableType;

/**
 * Per-game lookup + change-coalescing ledger for {@link TrackableObject}s. Owned by the
 * game thread; every TrackableObject in an active game's view holds a reference to one
 * instance.
 *
 * <p><b>Object lookup.</b> Stores ({@link TrackableTypes.TrackableType}, id) → instance.
 * Used by deserialization to resolve {@code IdRef} stand-ins back to canonical objects.
 *
 * <p><b>Freeze model.</b> {@link #freeze()}/{@link #unfreeze()} bracket a region during
 * which {@link TrackableObject#set} queues changes rather than applying them. When the
 * freeze counter reaches zero, queued changes replay through {@code set} and may cascade
 * into consumer dirty-bit updates. Used to bundle the state changes of a multi-step
 * engine effect into a single coherent post-effect snapshot. {@link #flush()} drains the
 * queue without leaving the frozen state.
 *
 * <p><b>Thread safety.</b> Not thread-safe — game thread only. The {@code unfreeze}
 * replay walks TrackableObjects and triggers consumer notifications; running it from
 * another thread corrupts consumer dirty-bit state.
 */
public class Tracker {
    private int freezeCounter = 0;
    /** For each open freeze, how many changes were already queued when it began: a speculative check that clears its own
     *  queued changes must keep those of the freeze it is nested in (TBLD, 2026-12-12: a stack item and a drawn card's face
     *  stayed stale in the web view after such a check wiped the outer queue). */
    private final java.util.ArrayDeque<Integer> freezeMarks = new java.util.ArrayDeque<>();
    private final List<DelayedPropChange> delayedPropChanges = Lists.newArrayList();

    private final Table<TrackableType<?>, Integer, Object> objLookups = HashBasedTable.create();

    public final boolean isFrozen() {
        return freezeCounter > 0;
    }

    /** The thread that opened the outermost freeze: the game thread. */
    private volatile Thread freezeOwner;

    public void freeze() {
        if (freezeCounter == 0) {
            freezeOwner = Thread.currentThread();
        }
        freezeCounter++;
        freezeMarks.push(delayedPropChanges.size());
    }

    // Note: objLookups exist on the tracker and not on the TrackableType because
    // TrackableType is global and Tracker is per game.
    @SuppressWarnings("unchecked")
    public <T> T getObj(TrackableType<T> type, Integer id) {
        return (T)objLookups.get(type, id);
    }

    public boolean hasObj(TrackableType<?> type, Integer id) {
        return objLookups.contains(type, id);
    }

    public <T> void putObj(TrackableType<T> type, Integer id, T val) {
        objLookups.put(type, id, val);
    }

    /** The freeze whose queued changes will be cleared, not applied, or 0; see {@link #discardChangesOfThisFreeze}. */
    private int discardedFreeze = 0;

    /**
     * Says that every change queued during the freeze just begun will be thrown away with {@link #clearDelayed}, so that
     * costly values that only the view uses need not be worked out ({@link #isDiscarding}). Ends with that freeze.
     */
    public void discardChangesOfThisFreeze() {
        if (discardedFreeze == 0) {
            discardedFreeze = freezeCounter;
        }
    }

    public boolean isDiscarding() {
        return discardedFreeze > 0 && freezeCounter >= discardedFreeze;
    }

    public void unfreeze() {
        if (!isFrozen()) {
            return;
        }
        if (freezeCounter <= discardedFreeze) {
            discardedFreeze = 0;
        }
        if (!freezeMarks.isEmpty()) {
            freezeMarks.pop();
        }
        if (--freezeCounter > 0 || delayedPropChanges.isEmpty()) {
            return;
        }
        //after being unfrozen, ensure all changes delayed during freeze are now applied
        // Replayed from a copy: a change can set off a view update that freezes again and queues more
        final List<DelayedPropChange> changes = Lists.newArrayList(delayedPropChanges);
        delayedPropChanges.clear();
        for (final DelayedPropChange change : changes) {
            change.object.set(change.prop, change.value);
        }
    }

    /**
     * Applies every queued change now, however deeply frozen the tracker is, and stays frozen. For a reader on the game
     * thread that must see the current state in the middle of an effect, such as the TBLD web seat building the snapshot
     * before it asks its player a question.
     */
    public void applyDelayedNow() {
        // Only on the thread that froze it. From another thread (a web seat sending its state after a click) setting the
        // counter to 0 and restoring it raced the game thread's own freeze and unfreeze: the tracker stayed frozen for
        // good, no view updated any more, and a player with cards to play was auto-passed through whole turns (Brett, 2026-12-13)
        if (delayedPropChanges.isEmpty() || freezeOwner != Thread.currentThread()) {
            return;
        }
        final int saved = freezeCounter;
        freezeCounter = 0;
        try {
            final List<DelayedPropChange> changes = Lists.newArrayList(delayedPropChanges);
            delayedPropChanges.clear();
            for (final DelayedPropChange change : changes) {
                change.object.set(change.prop, change.value);
            }
        } finally {
            freezeCounter = saved;
        }
    }

    public void flush() {
        // unfreeze and refreeze the tracker in order to flush current pending properties
        if (!isFrozen()) {
            return;
        }
        unfreeze();
        freeze();
    }

    public void addDelayedPropChange(final TrackableObject object, final TrackableProperty prop, final Object value) {
        delayedPropChanges.add(new DelayedPropChange(object, prop, value));
    }

    public void clearDelayed() {
        final int keep = freezeMarks.isEmpty() ? 0 : Math.min(freezeMarks.peek(), delayedPropChanges.size());
        delayedPropChanges.subList(keep, delayedPropChanges.size()).clear();
    }

    /**
     * Read-only peek at delayed property changes queued for a specific object.
     */
    public Map<TrackableProperty, Object> getDelayedPropsFor(TrackableObject obj) {
        if (delayedPropChanges.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<TrackableProperty, Object> result = new EnumMap<>(TrackableProperty.class);
        for (DelayedPropChange change : delayedPropChanges) {
            if (change.object == obj) {
                result.put(change.prop, change.value);
            }
        }
        return result;
    }

    private class DelayedPropChange {
        private final TrackableObject object;
        private final TrackableProperty prop;
        private final Object value;
        private DelayedPropChange(final TrackableObject object0, final TrackableProperty prop0, final Object value0) {
            object = object0;
            prop = prop0;
            value = value0;
        }
        @Override public String toString() {
            return "Set " + prop + " of " + object + " to " + value;
        }
    }
}
