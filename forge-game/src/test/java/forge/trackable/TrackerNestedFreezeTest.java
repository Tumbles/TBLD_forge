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
}
