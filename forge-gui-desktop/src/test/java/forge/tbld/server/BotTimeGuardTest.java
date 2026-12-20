package forge.tbld.server;

import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

import org.testng.annotations.Test;

public class BotTimeGuardTest {
    @Test
    public void concedesAtFiveMinutesInSixAndNotBefore() {
        final BotTimeGuard g = new BotTimeGuard();
        long now = 0;
        // 4 minutes 59 seconds of TumbleBot time: not yet
        for (int i = 0; i < 299; i++) {
            now += 1000;
            assertFalse(g.add(now, 1000));
        }
        now += 1000;
        assertTrue(g.add(now, 1000));
    }
}
