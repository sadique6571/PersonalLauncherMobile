package com.sadique.launcher.mobile;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class LunarPhaseTest {
    @Test public void phaseWrapsBeforeAndAfterReference() {
        for (int n = -16; n <= 16; n++) {
            long time = 1_767_438_000_000L + Math.round(n * 29.53059 * 86400000 / 8);
            assertEquals(n & 7, LunarPhase.index(time));
        }
    }
}
