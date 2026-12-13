package forge.trackable;

import org.testng.Assert;
import org.testng.annotations.Test;

/** A speculative check inside a freeze clears only its own queued changes, not those of the freeze it is nested in. */
public class TrackerNestedFreezeTest {
    private static final class Thing extends TrackableObject {
        Thing(final Tracker t) {
            super(1, t);
        }
    }

    @Test
    public void clearDelayedKeepsTheOuterFreezesChanges() {
        final Tracker tracker = new Tracker();
        final Thing thing = new Thing(tracker);
        tracker.freeze();
        thing.set(TrackableProperty.Name, "outer");
        tracker.freeze();
        thing.set(TrackableProperty.Name, "speculative");
        tracker.clearDelayed();
        tracker.unfreeze();
        tracker.unfreeze();
        Assert.assertEquals(thing.get(TrackableProperty.Name), "outer");
    }

    @Test
    public void clearDelayedInAPlainFreezeClearsEverything() {
        final Tracker tracker = new Tracker();
        final Thing thing = new Thing(tracker);
        tracker.freeze();
        thing.set(TrackableProperty.Name, "speculative");
        tracker.clearDelayed();
        tracker.unfreeze();
        Assert.assertEquals(thing.get(TrackableProperty.Name), "");
    }

    /** Brett, 2026-12-13: a web seat sending its state from its own thread left the tracker frozen for good. */
    @Test
    public void applyDelayedNowFromAnotherThreadLeavesTheGameThreadsFreezeAlone() throws Exception {
        final Tracker tracker = new Tracker();
        final Thing thing = new Thing(tracker);
        tracker.freeze();
        thing.set(TrackableProperty.Name, "queued");
        final Thread other = new Thread(tracker::applyDelayedNow);
        other.start();
        other.join();
        Assert.assertEquals(thing.get(TrackableProperty.Name), "");
        tracker.applyDelayedNow();
        Assert.assertEquals(thing.get(TrackableProperty.Name), "queued");
        Assert.assertTrue(tracker.isFrozen());
        tracker.unfreeze();
        Assert.assertFalse(tracker.isFrozen());
    }
}
