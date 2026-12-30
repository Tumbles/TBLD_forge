package forge.tbld.server;

import org.testng.Assert;
import org.testng.annotations.Test;

public class BotTurnLimitTest {
    /** First switched on in the opponent's turn: locks only once the player's extra and normal turns are over too. */
    @Test
    public void locksAfterBothTurnsWithExtraTurnsAsOne() {
        final Object me = new Object(), them = new Object();
        final BotTurnLimit limit = new BotTurnLimit();
        Assert.assertFalse(limit.turnOf(me, me));
        Assert.assertFalse(limit.turnOf(them, me));
        limit.switchedOn();
        Assert.assertFalse(limit.turnOf(me, me));   // an extra turn
        Assert.assertFalse(limit.turnOf(me, me));   // the normal turn
        Assert.assertTrue(limit.turnOf(them, me));
    }
}
